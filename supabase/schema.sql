-- SunnyDay · Esquema de sincronización (canónico)
-- Ejecutar en Supabase → SQL Editor → New query → Run.
-- Es IDEMPOTENTE: sirve para una instalación nueva y para actualizar una
-- existente (re-ejecutarlo es seguro). La tabla queda protegida por RLS; el
-- acceso pasa solo por estas funciones.

-- ═══════════════════════════════════════════════════════════════════════════
-- Trazos
-- ═══════════════════════════════════════════════════════════════════════════
create table if not exists public.pao_strokes (
    id text primary key,
    room text not null,
    sender text not null,
    payload jsonb not null,
    created_at bigint not null
);

-- Fase 2: orden total (seq) + borrado durable (lápida).
alter table public.pao_strokes
    add column if not exists seq bigint,
    add column if not exists deleted boolean not null default false;

-- Backfill determinista SOLO de filas sin seq (idempotente: no reasigna).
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

create sequence if not exists public.pao_strokes_seq;
select setval('public.pao_strokes_seq',
    coalesce((select max(seq) from public.pao_strokes), 0) + 1, false);
alter table public.pao_strokes
    alter column seq set default nextval('public.pao_strokes_seq');

create index if not exists pao_strokes_room_seq_idx
    on public.pao_strokes (room, seq);

alter table public.pao_strokes enable row level security;
-- Sin políticas directas: la tabla solo se usa a través de las funciones.

-- Estado ordenado con seq (solo vivos). Lo usa el cliente nuevo.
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

-- LEGADO: estado actual en el orden antiguo. Lo usan clientes con versión
-- anterior; se conserva intacto salvo el filtro `not deleted`.
create or replace function public.pao_get_strokes(p_room text)
returns setof jsonb
language sql
security definer
set search_path = public
as $$
    select payload
    from public.pao_strokes
    where room = p_room and not deleted
    order by created_at, id;
$$;

-- add: upsert que quita la lápida (necesario para el redo) y devuelve el seq.
-- Cambia el tipo de retorno (void -> bigint): CREATE OR REPLACE no puede, hay
-- que DROP primero.
drop function if exists public.pao_add_stroke(text, text, text, jsonb, bigint);

create function public.pao_add_stroke(
    p_room text,
    p_id text,
    p_sender text,
    p_payload jsonb,
    p_created_at bigint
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

-- Reinicio diario atómico: solo el primer teléfono que lo pide limpia la sala;
-- el segundo ya encuentra el marcador del día y no borra nada. Marca lápida en
-- vez de borrar y purga las lápidas de días anteriores.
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

    -- El reinicio global es a medianoche de Colombia (America/Bogota). Una
    -- versión vieja con otra hora local manda un createdAt distinto: se
    -- rechaza para que no corte el día antes de tiempo.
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
        select 1
        from public.pao_strokes
        where room = p_room and not deleted
          and payload->>'tool' = 'day_marker'
          and payload->>'dayKey' = v_day
    ) then
        return;
    end if;

    -- El día de la sala nunca retrocede. Con husos horarios distintos un
    -- cliente atrasado podía "reiniciar" al día anterior y limpiar trazos
    -- recién dibujados por el otro; esa marca se ignora.
    if exists (
        select 1
        from public.pao_strokes
        where room = p_room and not deleted
          and payload->>'tool' = 'day_marker'
          and payload->>'dayKey' > v_day
    ) then
        return;
    end if;

    -- Solo se cierra lo anterior al inicio del día que anuncia el marcador.
    -- Los trazos del otro teléfono posteriores a ese instante (su día todavía
    -- en curso) se conservan; el cliente los reenvía si hace falta.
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

    delete from public.pao_strokes
    where room = p_room and deleted and seq < (
        select seq from public.pao_strokes where room = p_room and id = v_id
    );
end;
$$;

-- Alinea las marcas de día vivas con la hora global de Colombia (medianoche
-- de America/Bogota). Idempotente: se puede re-ejecutar sin efectos extra.
do $$
declare
    r record;
    v_date date;
    v_ms bigint;
begin
    for r in
        select id, payload
        from public.pao_strokes
        where deleted = false
          and payload->>'tool' = 'day_marker'
          and payload->>'dayKey' ~ '^[0-9]{4}-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$'
    loop
        begin
            v_date := to_date(r.payload->>'dayKey', 'YYYY-MM-DD');
            if to_char(v_date, 'YYYY-MM-DD') <> r.payload->>'dayKey' then
                continue;
            end if;
            v_ms := (
                extract(epoch from (
                    v_date::timestamp at time zone 'America/Bogota'
                )) * 1000
            )::bigint;
            update public.pao_strokes
            set payload = jsonb_set(
                r.payload,
                '{createdAt}',
                to_jsonb(v_ms)
            )
            where id = r.id;
        exception when others then
            -- Una marca corrupta no debe abortar la migración completa.
            raise notice 'Marca de día inválida en %: %', r.id, r.payload->>'dayKey';
        end;
    end loop;
end;
$$;

revoke all on function public.pao_get_strokes(text) from public;
revoke all on function public.pao_get_strokes_seq(text) from public;
revoke all on function public.pao_add_stroke(text, text, text, jsonb, bigint) from public;
revoke all on function public.pao_delete_stroke(text, text) from public;
revoke all on function public.pao_clear_room(text) from public;
revoke all on function public.pao_start_day(text, jsonb) from public;

grant execute on function public.pao_get_strokes(text) to anon, authenticated;
grant execute on function public.pao_get_strokes_seq(text) to anon, authenticated;
grant execute on function public.pao_add_stroke(text, text, text, jsonb, bigint) to anon, authenticated;
grant execute on function public.pao_delete_stroke(text, text) to anon, authenticated;
grant execute on function public.pao_clear_room(text) to anon, authenticated;
grant execute on function public.pao_start_day(text, jsonb) to anon, authenticated;

-- ═══════════════════════════════════════════════════════════════════════════
-- Mensajes de título compartidos
-- ═══════════════════════════════════════════════════════════════════════════
create table if not exists public.pao_messages (
    id text primary key,
    room text not null,
    author text not null,
    text text not null,
    created_at bigint not null,
    updated_at bigint not null
);

create index if not exists pao_messages_room_idx
    on public.pao_messages (room, created_at);

alter table public.pao_messages enable row level security;

create or replace function public.pao_get_messages(p_room text)
returns setof jsonb
language sql
security definer
set search_path = public
as $$
    select jsonb_build_object(
        'id', id,
        'author', author,
        'text', text,
        'createdAt', created_at,
        'updatedAt', updated_at
    )
    from public.pao_messages
    where room = p_room
    order by created_at;
$$;

create or replace function public.pao_add_message(
    p_room text,
    p_id text,
    p_author text,
    p_text text,
    p_created_at bigint,
    p_updated_at bigint
)
returns void
language sql
security definer
set search_path = public
as $$
    insert into public.pao_messages (id, room, author, text, created_at, updated_at)
    values (p_id, p_room, p_author, p_text, p_created_at, p_updated_at)
    on conflict (id) do nothing;
$$;

-- Firmas antiguas sin autor (se eliminan para que no queden expuestas)
drop function if exists public.pao_update_message(text, text, text, bigint);
drop function if exists public.pao_delete_message(text, text);

create or replace function public.pao_update_message(
    p_room text,
    p_id text,
    p_author text,
    p_text text,
    p_updated_at bigint
)
returns void
language sql
security definer
set search_path = public
as $$
    update public.pao_messages
    set text = p_text, updated_at = p_updated_at
    where room = p_room and id = p_id and author = p_author;
$$;

create or replace function public.pao_delete_message(
    p_room text,
    p_id text,
    p_author text
)
returns void
language sql
security definer
set search_path = public
as $$
    delete from public.pao_messages
    where room = p_room and id = p_id and author = p_author;
$$;

revoke all on function public.pao_get_messages(text) from public;
revoke all on function public.pao_add_message(text, text, text, text, bigint, bigint) from public;
revoke all on function public.pao_update_message(text, text, text, text, bigint) from public;
revoke all on function public.pao_delete_message(text, text, text) from public;

grant execute on function public.pao_get_messages(text) to anon, authenticated;
grant execute on function public.pao_add_message(text, text, text, text, bigint, bigint) to anon, authenticated;
grant execute on function public.pao_update_message(text, text, text, text, bigint) to anon, authenticated;
grant execute on function public.pao_delete_message(text, text, text) to anon, authenticated;

-- ═══════════════════════════════════════════════════════════════════════════
-- Historial diario compartido
-- ═══════════════════════════════════════════════════════════════════════════
create table if not exists public.pao_history (
    room text not null,
    day text not null,
    author text not null,
    payload jsonb not null,
    created_at bigint not null,
    primary key (room, day)
);

alter table public.pao_history enable row level security;

create or replace function public.pao_get_history(p_room text)
returns setof jsonb
language sql
security definer
set search_path = public
as $$
    select jsonb_build_object(
        'day', day,
        'author', author,
        'payload', payload,
        'createdAt', created_at
    )
    from public.pao_history
    where room = p_room
    order by day desc;
$$;

create or replace function public.pao_save_history(
    p_room text,
    p_day text,
    p_author text,
    p_payload jsonb,
    p_created_at bigint
)
returns void
language sql
security definer
set search_path = public
as $$
    insert into public.pao_history (room, day, author, payload, created_at)
    values (p_room, p_day, p_author, p_payload, p_created_at)
    on conflict (room, day) do nothing;
$$;

create or replace function public.pao_get_history_days(p_room text)
returns setof text
language sql
security definer
set search_path = public
as $$
    select day from public.pao_history where room = p_room order by day desc;
$$;

revoke all on function public.pao_get_history(text) from public;
revoke all on function public.pao_get_history_days(text) from public;
revoke all on function public.pao_save_history(text, text, text, jsonb, bigint) from public;

grant execute on function public.pao_get_history(text) to anon, authenticated;
grant execute on function public.pao_get_history_days(text) to anon, authenticated;
grant execute on function public.pao_save_history(text, text, text, jsonb, bigint) to anon, authenticated;

-- ═══════════════════════════════════════════════════════════════════════════
-- Storage de imágenes (Fase 2 · egress)
-- Las fotos se suben a este bucket y el trazo guarda solo la URL.
-- ═══════════════════════════════════════════════════════════════════════════
insert into storage.buckets (id, name, public)
values ('pao-images', 'pao-images', true)
on conflict (id) do update set public = true;

-- Lectura pública (bucket public=true). Escritura para la app (anon/authenticated).
drop policy if exists "pao_images_insert" on storage.objects;
create policy "pao_images_insert" on storage.objects
  for insert to anon, authenticated
  with check (bucket_id = 'pao-images');

drop policy if exists "pao_images_update" on storage.objects;
create policy "pao_images_update" on storage.objects
  for update to anon, authenticated
  using (bucket_id = 'pao-images');

-- Hace que PostgREST vea de inmediato las firmas nuevas.
notify pgrst, 'reload schema';
