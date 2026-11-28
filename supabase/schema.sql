-- Pao · Esquema de sincronización
-- Ejecutar en Supabase → SQL Editor → New query → Run.
-- La tabla queda protegida por RLS; el acceso pasa solo por estas funciones.

create table if not exists public.pao_strokes (
    id text primary key,
    room text not null,
    sender text not null,
    payload jsonb not null,
    created_at bigint not null
);

create index if not exists pao_strokes_room_created_idx
    on public.pao_strokes (room, created_at);

alter table public.pao_strokes enable row level security;
-- Sin políticas directas: la tabla solo se usa a través de las funciones.

create or replace function public.pao_get_strokes(p_room text)
returns setof jsonb
language sql
security definer
set search_path = public
as $$
    select payload
    from public.pao_strokes
    where room = p_room
    order by created_at, id;
$$;

create or replace function public.pao_add_stroke(
    p_room text,
    p_id text,
    p_sender text,
    p_payload jsonb,
    p_created_at bigint
)
returns void
language sql
security definer
set search_path = public
as $$
    insert into public.pao_strokes (id, room, sender, payload, created_at)
    values (p_id, p_room, p_sender, p_payload, p_created_at)
    on conflict (id) do nothing;
$$;

create or replace function public.pao_delete_stroke(p_room text, p_id text)
returns void
language sql
security definer
set search_path = public
as $$
    delete from public.pao_strokes
    where room = p_room and id = p_id;
$$;

create or replace function public.pao_clear_room(p_room text)
returns void
language sql
security definer
set search_path = public
as $$
    delete from public.pao_strokes
    where room = p_room;
$$;

-- Reinicio diario atómico: solo el primer teléfono que lo pide limpia la
-- sala; el segundo ya encuentra el marcador del día y no borra nada.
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
begin
    if v_day is null or v_id is null then
        return;
    end if;

    perform pg_advisory_xact_lock(hashtext('pao-day-' || p_room)::bigint);

    if exists (
        select 1
        from public.pao_strokes
        where room = p_room
          and payload->>'tool' = 'day_marker'
          and payload->>'dayKey' = v_day
    ) then
        return;
    end if;

    delete from public.pao_strokes where room = p_room;
    insert into public.pao_strokes (id, room, sender, payload, created_at)
    values (v_id, p_room, v_sender, p_marker, v_created)
    on conflict (id) do nothing;
end;
$$;

revoke all on function public.pao_get_strokes(text) from public;
revoke all on function public.pao_add_stroke(text, text, text, jsonb, bigint) from public;
revoke all on function public.pao_delete_stroke(text, text) from public;
revoke all on function public.pao_clear_room(text) from public;
revoke all on function public.pao_start_day(text, jsonb) from public;

grant execute on function public.pao_get_strokes(text) to anon, authenticated;
grant execute on function public.pao_add_stroke(text, text, text, jsonb, bigint) to anon, authenticated;
grant execute on function public.pao_delete_stroke(text, text) to anon, authenticated;
grant execute on function public.pao_clear_room(text) to anon, authenticated;
grant execute on function public.pao_start_day(text, jsonb) to anon, authenticated;

-- Mensajes de título compartidos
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

-- Historial diario compartido: se guardan los trazos de cada día y se
-- renderizan en cada teléfono, así no se pierde si el otro reinicia la sala.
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

-- Hace que PostgREST vea de inmediato las firmas nuevas.
notify pgrst, 'reload schema';
