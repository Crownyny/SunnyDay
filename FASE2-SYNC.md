# Fase 2 — Orden total y borrado durable (diseño)

> Documento de diseño para revisar **antes** de tocar código o ejecutar SQL en Supabase.
> Complementa el `README.md` y respeta las reglas de [`VERSIONAMIENTO.md`](VERSIONAMIENTO.md).

## 1. Contexto y objetivo

La Fase 1 extrajo la lógica de convergencia a `MergeEngine` (puro y testeado) sin cambiar el comportamiento. Quedan abiertos los defectos que causan el síntoma reportado (solapamiento / sobrescritura):

| Bug | Causa | Efecto visible |
|---|---|---|
| **B1** | Orden por `createdAt` (reloj del cliente) | z-order erróneo; en el cambio de día un trazo de las 00:05 se clasifica como «ayer» y se pierde |
| **B2** | `mergePeerState` solo-añade (`sync_state`) | un trazo borrado «resucita» al reconectar |
| **B3** | `mergeHistory` limpia el lienzo ante «sala vacía» sin confirmación de borrado | *Re-evaluado*: con lápidas duraderas y SQL atómico no existe «vacío transitorio»; el wipe es correcto |
| **B6** | `clear` y `add` no están secuenciados entre sí | un `clear` puede borrar un trazo recién dibujado por el otro teléfono |

**Objetivo**: que los dos teléfonos **converjan de forma determinista** al mismo estado, sin perder ni resucitar trazos, y con un orden de dibujo estable.

## 2. Principio de diseño

El servidor (Supabase/Postgres) pasa a ser la **única fuente de verdad ordenada**. El cliente deja de ordenar por su reloj y deja de hacer merge «solo-añadir»; en su lugar **reproduce** el estado del servidor. Realtime queda como canal de **notificación optimista** (mostrar el trazo al instante), y el orden definitivo lo impone una secuencia monotónica asignada por Postgres.

Se divide en dos niveles para poder avanzar con riesgo controlado:

- **Tier A** — solo cliente, sin cambio de esquema. Elimina B2. Riesgo bajo.
- **Tier B** — cambio de esquema (columnas + RPC nuevas). Elimina B1, B3 y B6. Riesgo medio.

## 3. Tier A — quitar el estado-completo entre pares (sin esquema)

El canal `sync_request` → `sync_state` → `mergePeerState` es la vía por la que un trazo borrado reaparece (B2). El estado completo **ya** se obtiene por REST en cada conexión (`SyncManager.connect` lanza `fetchStrokes` → `applyHistory`); el camino peer-to-peer es redundante y solo añade riesgo.

Cambios:

1. `SyncManager`: eliminar `sendState()` y la emisión de `sync_request`; el `Listener.onPeerState`/`onSyncRequested` dejan de usarse.
2. `SupabaseRealtime`: no emitir `sync_request` al unirse; ignorar (o quitar) `sync_state`.
3. `PaoViewModel`: borrar `mergePeerState()`; quitar los callbacks `onSyncRequested`/`onPeerState` del listener.
4. `SyncMessageType`: quitar `SyncRequest` y `SyncState` (o marcarlos como reservados).

**Efecto**: al reconectar solo manda la REST. Los trazos borrados ya no vuelven por el estado del par. Sin pérdida de funcionalidad en vivo: los trazos nuevos siguen llegando por broadcast (`stroke`).

## 4. Tier B — secuencia del servidor + borrado durable (esquema)

### 4.1 Modelo

- `seq bigint` monotónico asignado por Postgres (identidad/secuencia global). Es el **orden definitivo** de dibujo.
- `deleted boolean` = lápida (tombstone). Borrar deja de ser `DELETE` y pasa a marcar `deleted = true`.
- `pao_get_strokes_seq(p_room)` devuelve los trazos vivos ordenados por `seq` (junto con su `seq`).
- `clear` y `start_day` pasan a ser **marcado lógico atómico** (un solo `UPDATE`), no `DELETE`.
- El día es **global**: `dayKey` y el `createdAt` del marcador usan la medianoche de Colombia (`America/Bogota`), la misma para los dos teléfonos.

### 4.2 SQL (aditivo e idempotente — se añade a `supabase/schema.sql`)

```sql
-- ── Fase 2: orden total + borrado durable ────────────────────────────────

-- Columnas aditivas (con default: no rompen a los clientes antiguos).
alter table public.pao_strokes
    add column if not exists seq bigint,
    add column if not exists deleted boolean not null default false;

-- Backfill determinista SOLO de filas sin seq. Idempotente y seguro de
-- re-ejecutar (no reasigna los seq ya existentes).
with base as (
    select coalesce(max(seq), 0) as max_seq from public.pao_strokes
),
numbered as (
    select id, row_number() over (order by created_at, id) as rn
    from public.pao_strokes
    where seq is null
)
update public.pao_strokes p
set seq = base.max_seq + numbered.rn
from base, numbered
where p.id = numbered.id;

alter table public.pao_strokes alter column seq set not null;

-- Secuencia para los trazos nuevos (arranca en max(seq)+1; 1 si está vacía).
create sequence if not exists public.pao_strokes_seq;
select setval('public.pao_strokes_seq',
    coalesce((select max(seq) from public.pao_strokes), 0) + 1,
    false);
alter table public.pao_strokes
    alter column seq set default nextval('public.pao_strokes_seq');

create index if not exists pao_strokes_room_seq_idx
    on public.pao_strokes (room, seq);

-- ── Funciones nuevas / reemplazadas ───────────────────────────────────────

-- Estado ordenado con seq (solo trazos vivos). La antigua `pao_get_strokes`
-- se conserva intacta para los clientes con versión anterior.
create or replace function public.pao_get_strokes_seq(p_room text)
returns table(seq bigint, payload jsonb)
language sql
security definer
set search_path = public
as $$
    select seq, payload
    from public.pao_strokes
    where room = p_room and not deleted
    order by seq;
$$;

-- add: cambia el tipo de retorno (void -> bigint). CREATE OR REPLACE no puede
-- cambiar el tipo de retorno, así que hay que DROP primero.
drop function if exists public.pao_add_stroke(text, text, text, jsonb, bigint);

create function public.pao_add_stroke(
    p_room text, p_id text, p_sender text, p_payload jsonb, p_created_at bigint
)
returns bigint
language sql
security definer
set search_path = public
as $$
    insert into public.pao_strokes (id, room, sender, payload, created_at, deleted)
    values (p_id, p_room, p_sender, p_payload, p_created_at, false)
    on conflict (id) do update
        set deleted = false,
            payload = excluded.payload,
            sender = excluded.sender,
            created_at = excluded.created_at
    returning seq;
$$;

-- Al recrear la función se pierden los permisos; se vuelven a conceder.
revoke all on function public.pao_add_stroke(text, text, text, jsonb, bigint) from public;
grant execute on function public.pao_add_stroke(text, text, text, jsonb, bigint) to anon, authenticated;

-- delete: lápida en lugar de borrado físico.
create or replace function public.pao_delete_stroke(p_room text, p_id text)
returns void
language sql
security definer
set search_path = public
as $$
    update public.pao_strokes
    set deleted = true
    where room = p_room and id = p_id;
$$;

-- clear: marcado lógico atómico.
create or replace function public.pao_clear_room(p_room text)
returns void
language sql
security definer
set search_path = public
as $$
    update public.pao_strokes
    set deleted = true
    where room = p_room and not deleted;
$$;

-- start_day: marcado lógico atómico (mismo advisory lock) + purga de lápidas viejas.
create or replace function public.pao_start_day(p_room text, p_marker jsonb)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
    v_day text := p_marker->>'dayKey';
    v_id text := p_marker->>'id';
    v_sender text := coalesce(p_marker->>'sender', '');
    v_created bigint := coalesce((p_marker->>'createdAt')::bigint, 0);
    v_expected bigint;
    v_date date;
begin
    if v_day is null or v_id is null
       or v_day !~ '^[0-9]{4}-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$' then
        return;
    end if;
    begin
        v_date := to_date(v_day, 'YYYY-MM-DD');
    exception when others then
        return;
    end;
    if to_char(v_date, 'YYYY-MM-DD') <> v_day then
        return;
    end if;
    -- El reloj del servidor es la autoridad: un teléfono con la fecha
    -- adelantada no puede cortar el día antes de tiempo.
    if v_date > (now() at time zone 'America/Bogota')::date then
        return;
    end if;

    -- El reinicio global es a medianoche de Colombia (America/Bogota).
    v_expected := (
        extract(epoch from (
            v_date::timestamp at time zone 'America/Bogota'
        )) * 1000
    )::bigint;
    if v_created <> v_expected then
        return;
    end if;

    perform pg_advisory_xact_lock(hashtext('pao-day-' || p_room)::bigint);

    if exists (
        select 1 from public.pao_strokes
        where room = p_room and not deleted
          and payload->>'tool' = 'day_marker'
          and payload->>'dayKey' = v_day
    ) then
        return;
    end if;

    -- El día nunca retrocede: con husos distintos un cliente atrasado podía
    -- reiniciar al día anterior y limpiar trazos recién dibujados.
    if exists (
        select 1 from public.pao_strokes
        where room = p_room and not deleted
          and payload->>'tool' = 'day_marker'
          and payload->>'dayKey' > v_day
    ) then
        return;
    end if;

    -- Solo se cierra lo anterior al inicio del día anunciado. Los trazos del
    -- otro teléfono posteriores a ese instante se conservan.
    update public.pao_strokes
    set deleted = true
    where room = p_room and not deleted
      and (
          (payload->>'tool' = 'day_marker' and payload->>'dayKey' < v_day)
          or (coalesce(payload->>'tool', '') <> 'day_marker' and created_at < v_created)
      );

    insert into public.pao_strokes (id, room, sender, payload, created_at, deleted)
    values (v_id, p_room, v_sender, p_marker, v_created, false)
    on conflict (id) do update
        set deleted = false,
            payload = excluded.payload,
            sender = excluded.sender,
            created_at = excluded.created_at;

    -- Purga lápidas de días anteriores para no crecer indefinidamente.
    delete from public.pao_strokes
    where room = p_room and deleted and seq < (
        select seq from public.pao_strokes where room = p_room and id = v_id
    );
end;
$$;

revoke all on function public.pao_get_strokes_seq(text) from public;
grant execute on function public.pao_get_strokes_seq(text) to anon, authenticated;

-- Hace que PostgREST vea de inmediato las firmas nuevas.
notify pgrst, 'reload schema';
```

> El esquema incluye además una migración idempotente que alinea las marcas de día vivas con la medianoche de Colombia (`America/Bogota`), la hora global de reinicio de la sala.
>
> Nota: `pao_add_stroke` cambia su retorno de `void` a `bigint`. Los clientes antiguos lo ignoran (no leen el cuerpo), así que es compatible.

### 4.3 Cambios de cliente (Tier B)

1. **Modelo** — añadir `seq: Long = 0` a `Stroke` (aditivo, con default; cumple `VERSIONAMIENTO.md` §1). `0` = «todavía sin secuencia del servidor».
2. **`SupabaseApi`** — `fetchStrokesSeq()` llama a `pao_get_strokes_seq`, decodifica `SequencedStroke(seq, payload)` y devuelve `List<Stroke>` con `seq` ya estampado. Si la función no existe (404), cae a `fetchStrokes()` (rollout seguro).
3. **`MergeEngine`** — comparador público `StrokeDrawOrder`: `seq != 0` ordena por `seq` ascendente; `seq == 0` (recién dibujado/pendiente) va al final (arriba), con `createdAt` de desempate.
4. **`PaoViewModel`** — aplica el orden por `seq`. El wipe ante «sala vacía» se mantiene: con lápidas duraderas, «vacío» = limpieza real (B3 re-evaluado).
5. **`SyncManager`** — usa `fetchStrokesSeq` al conectar.

### 4.4 Storage para las imágenes (egress)

Las fotos dejan de viajar como base64 dentro del trazo. Se suben al bucket
`pao-images` y el trazo guarda solo `imageUrl`; el base64 se recupera una vez
por teléfono y se cachea en local (`Stroke.forSync()` lo omite al sincronizar).

Ejecutar además en **SQL Editor**:

```sql
-- Bucket público de solo lectura para las imágenes.
insert into storage.buckets (id, name, public)
values ('pao-images', 'pao-images', true)
on conflict (id) do update set public = true;

-- Escritura permitida a la app (anon/authenticated). La lectura es pública.
drop policy if exists "pao_images_insert" on storage.objects;
create policy "pao_images_insert" on storage.objects
  for insert to anon, authenticated
  with check (bucket_id = 'pao-images');

drop policy if exists "pao_images_update" on storage.objects;
create policy "pao_images_update" on storage.objects
  for update to anon, authenticated
  using (bucket_id = 'pao-images');
```

Si el bucket no existe o la subida falla, el cliente cae al envío por base64
(respaldo), así que la sincronización no se rompe.

## 5. Compatibilidad y migración

- **Rollout mixto**: un teléfono con versión vieja y otro con la nueva deben seguir sincronizando. Como el cambio de esquema es **aditivo** (columnas nuevas con default) y las funciones antiguas se conservan, el teléfono viejo sigue funcionando igual (ordena por su reloj, borra con la lápida del servidor sin enterarse). El teléfono nuevo ordena por `seq`.
- **`pao_add_stroke` devuelve `bigint`**: compatible (los clientes no leen el cuerpo).
- **`pao_delete_stroke`/`pao_clear_room`/`pao_start_day` pasan de `DELETE` a `UPDATE`**: transparente para el cliente viejo (el siguiente fetch devuelve lo mismo que antes).
- **Nuevo campo `Stroke.seq`**: aditivo con default; `ignoreUnknownKeys = true` hace que el viejo lo ignore y el nuevo lo lea con `0`.
- **Versionado**: es un cambio de comportamiento de sincronización (no aditivo en el *protocolo de orden*). Según `VERSIONAMIENTO.md`, se publica como **MINOR** con sufijo `(BREAKING)` en changelog/commit. `versionCode` +1.
- **Migración de datos**: el backfill de `seq` (paso 4.2) se ejecuta **una vez** en Supabase antes de publicar la versión nueva. Es idempotente.

## 6. Riesgos y mitigaciones

| Riesgo | Mitigación |
|---|---|
| Redo tras undo con lápidas | `pao_add_stroke` hace `on conflict ... set deleted = false` (upsert). |
| Crecimiento de lápidas | Purga en `pao_start_day` + tabla pequeña (2 dispositivos). |
| Orden de `seq == 0` (recién dibujado) inconsistente hasta el próximo fetch | Aceptable: se corrige en el siguiente `fetchStrokesSeq`; el broadcast es solo optimista. |
| B3: fetch «vacío» transitorio | No aplica con el esquema del Tier B: `UPDATE`/`DELETE` son atómicos y `start_day` transaccional; un fetch vacío significa limpieza real. |
| Realtime desordenado (clear antes que add) | Con `seq`, el orden lo da el servidor; el cliente reordena al recibir el estado secuenciado. |

## 7. Plan de ejecución propuesto

1. **Tier A** (cliente, PATCH, sin `(BREAKING)`): quitar `sync_state`/`mergePeerState`. Cierra B2. Publicar y verificar en los dos teléfonos.
2. **Tier B** (esquema + cliente, MINOR `(BREAKING)`): SQL del §4.2 en Supabase → `Stroke.seq` → `fetchStrokesSeq` → orden por `seq` en `MergeEngine` → revisar B3 con confirmación explícita → tests nuevos → release.
3. Seguimiento opcional: limpieza de `SyncMessageType.SyncRequest/SyncState` y revisión del wipe de B3 con un test que lo fije.

## 8. Decisión pendiente para el usuario

- ¿Ejecuto primero el **Tier A** (rápido, sin esquema) y luego el **Tier B** (con esquema y migración)?
- ¿O prefieres revisar/aprobar el SQL del §4.2 antes de cualquier cambio?
