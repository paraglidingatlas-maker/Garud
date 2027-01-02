-- Garud live service (Wave 3: S2 live tracking, S3 crash alerts, T1 tour groups; Wave 5: R8 crash reports).
--
-- Paste this whole file into the Supabase SQL editor and press Run. It is safe to run again: tables are created
-- only if missing and every function is replaced. Tested on plain PostgreSQL 16 with backend/supabase/test.sql.
--
-- Security model: the app and the web page hold only the public (publishable) key, which acts as the role `anon`.
-- Every table has row level security on and NO policies, and all table rights are revoked from anon and
-- authenticated, so the key cannot read or write any table directly. It can only call the functions below,
-- which are SECURITY DEFINER and check their own inputs and tokens. Tokens are never stored: only their SHA-256.
--
-- Errors are raised as plain exceptions whose message is a short code the app understands:
--   bad_input, bad_token, no_track, no_group, code_taken, not_in_group, no_alert, no_flight, busy, full
--
-- busy: too many new tracks or groups in the last hour across the whole service (a simple abuse limit); try later.

-- The project may have "Grant API access to new tables automatically" off, so nothing below relies on default
-- grants: the schema is opened to anon explicitly, every function's default EXECUTE for PUBLIC is revoked, and only
-- the public functions are granted to anon.
grant usage on schema public to anon;

-- ---------------------------------------------------------------------------------------------------------------
-- Tables
-- ---------------------------------------------------------------------------------------------------------------

create table if not exists public.groups (
    code        text primary key,
    guide_hash  text not null,
    name        text not null default '',
    created_at  timestamptz not null default now(),
    last_at     timestamptz not null default now()
);

create table if not exists public.tracks (
    id          text primary key,
    token_hash  text not null,
    name        text not null default '',
    created_at  timestamptz not null default now(),
    last_at     timestamptz not null default now(),
    group_code  text null references public.groups (code) on delete set null,
    state       text not null default 'ground',
    battery     int null
);

create table if not exists public.positions (
    track_id    text not null references public.tracks (id) on delete cascade,
    t           timestamptz not null,
    lat         double precision not null,
    lon         double precision not null,
    alt         real null,
    vario       real null,
    speed       real null,
    primary key (track_id, t)
);

create table if not exists public.alerts (
    id            bigserial primary key,
    track_id      text not null references public.tracks (id) on delete cascade,
    kind          text not null check (kind in ('crash', 'sos')),
    t             timestamptz not null default now(),
    lat           double precision null,
    lon           double precision null,
    alt           real null,
    cancelled_at  timestamptz null,
    -- The state the track had before the alert, so a cancel puts it back (flying or ground).
    prev_state    text null
);

-- When a pilot joined their current group (shown to the guide). Added after the first release, so also on an
-- existing table.
alter table public.tracks add column if not exists joined_at timestamptz null;

-- Wave 5, R8: crash reports and feedback from the app. Nothing in them says where or who the pilot is: the app
-- removes positions, numbers and names before sending, and `install` is a random id of the app install, not the
-- live tracking identity. Kept 90 days.
create table if not exists public.reports (
    id          bigserial primary key,
    install     text not null,
    kind        text not null check (kind in ('crash', 'feedback')),
    app         text not null default '',
    os          text not null default '',
    device      text not null default '',
    body        text not null,
    created_at  timestamptz not null default now()
);
create index if not exists reports_install_idx on public.reports (install, created_at desc);
create index if not exists reports_created_idx on public.reports (created_at);
alter table public.reports enable row level security;
revoke all on table public.reports from public;
revoke all on table public.reports from anon, authenticated;
revoke all on sequence public.reports_id_seq from public;
revoke all on sequence public.reports_id_seq from anon, authenticated;

-- Wave 8, 8.1: flights a pilot chose to put on the web (the flight page, web/flight/). One row per shared flight:
-- a random 12-character id (the link), the SHA-256 of the phone's write token, and the page's content as the phone
-- built it (track thinned to at most 1500 points, heights, climb, and the pulse colours if the pilot left them on).
-- Removed by the pilot at any time, and by cleanup 12 months after it was last shared.
create table if not exists public.flights (
    id          text primary key,
    token_hash  text not null,
    body        jsonb not null,
    created_at  timestamptz not null default now(),
    shared_at   timestamptz not null default now()
);
create index if not exists flights_created_idx on public.flights (created_at);
create index if not exists flights_shared_idx on public.flights (shared_at);
alter table public.flights enable row level security;
revoke all on table public.flights from public;
revoke all on table public.flights from anon, authenticated;

-- Wave 8, 8.3: the guide and school dashboard. Everything here belongs to a group and goes when the group goes
-- (ended by the guide, or unused for 14 days), and a pilot's rows go when the pilot leaves the group.
--   group_flights: flights a pilot chose to show the guide (the same content as a flight page, never public).
--   group_notes: the guide's comments on such a flight, each pinned to a moment (t seconds from the start) or to none.
--   group_signoffs: skills the guide signed off for a pilot (a note in a personal log, not a licence).
--   tracks.ready: the pilot's readiness check of today, if the pilot shares it.
create table if not exists public.group_flights (
    id          bigserial primary key,
    group_code  text not null references public.groups (code) on delete cascade,
    track_id    text not null references public.tracks (id) on delete cascade,
    fid         text not null,
    body        jsonb not null,
    created_at  timestamptz not null default now(),
    unique (group_code, track_id, fid)
);
create table if not exists public.group_notes (
    id          bigserial primary key,
    flight_id   bigint not null references public.group_flights (id) on delete cascade,
    t           int null,
    body        text not null,
    created_at  timestamptz not null default now()
);
create table if not exists public.group_signoffs (
    group_code  text not null references public.groups (code) on delete cascade,
    track_id    text not null references public.tracks (id) on delete cascade,
    skill       text not null,
    note        text not null default '',
    signed_by   text not null default '',
    signed_at   timestamptz not null default now(),
    primary key (group_code, track_id, skill)
);
alter table public.tracks add column if not exists ready jsonb null;
alter table public.tracks add column if not exists ready_at timestamptz null;
create index if not exists group_flights_track_idx on public.group_flights (track_id);
create index if not exists group_notes_flight_idx on public.group_notes (flight_id);
create index if not exists group_signoffs_track_idx on public.group_signoffs (track_id);
alter table public.group_flights enable row level security;
alter table public.group_notes enable row level security;
alter table public.group_signoffs enable row level security;
revoke all on table public.group_flights, public.group_notes, public.group_signoffs from public;
revoke all on table public.group_flights, public.group_notes, public.group_signoffs from anon, authenticated;
revoke all on sequence public.group_flights_id_seq, public.group_notes_id_seq from public;
revoke all on sequence public.group_flights_id_seq, public.group_notes_id_seq from anon, authenticated;

create index if not exists positions_t_idx on public.positions (t);
create index if not exists tracks_created_idx on public.tracks (created_at);
create index if not exists groups_created_idx on public.groups (created_at);
create index if not exists tracks_group_idx on public.tracks (group_code);
create index if not exists tracks_last_idx on public.tracks (last_at);
create index if not exists groups_last_idx on public.groups (last_at);
create index if not exists alerts_track_idx on public.alerts (track_id, t desc);

alter table public.groups enable row level security;
alter table public.tracks enable row level security;
alter table public.positions enable row level security;
alter table public.alerts enable row level security;

revoke all on table public.groups, public.tracks, public.positions, public.alerts from public;
revoke all on table public.groups, public.tracks, public.positions, public.alerts from anon, authenticated;
revoke all on sequence public.alerts_id_seq from public;
revoke all on sequence public.alerts_id_seq from anon, authenticated;

-- ---------------------------------------------------------------------------------------------------------------
-- Private helpers (not callable with the public key)
-- ---------------------------------------------------------------------------------------------------------------

-- Hex SHA-256 of a token. sha256() is built into PostgreSQL 11 and later, so no extension is needed.
create or replace function public._garud_hash(p text) returns text
language sql immutable strict
set search_path = public
as $$ select encode(sha256(convert_to(p, 'UTF8')), 'hex') $$;

create or replace function public._garud_fail(p_code text) returns void
language plpgsql
set search_path = public
as $$ begin raise exception '%', p_code using errcode = 'P0001'; end $$;

-- How long positions and alerts are kept, and when idle groups and tracks are removed.
create or replace function public._garud_keep() returns interval
language sql immutable as $$ select interval '3 days' $$;

create or replace function public._garud_idle() returns interval
language sql immutable as $$ select interval '14 days' $$;

create or replace function public._garud_check_id(p_id text) returns void
language plpgsql
set search_path = public
as $$ begin
    if p_id is null or p_id !~ '^[a-z0-9]{12}$' then perform public._garud_fail('bad_input'); end if;
end $$;

create or replace function public._garud_check_token(p_token text) returns void
language plpgsql
set search_path = public
as $$ begin
    if p_token is null or p_token !~ '^[A-Za-z0-9_-]{32,64}$' then perform public._garud_fail('bad_input'); end if;
end $$;

create or replace function public._garud_check_code(p_code text) returns void
language plpgsql
set search_path = public
as $$ begin
    if p_code is null or p_code !~ '^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}$' then perform public._garud_fail('bad_input'); end if;
end $$;

create or replace function public._garud_check_state(p_state text) returns void
language plpgsql
set search_path = public
as $$ begin
    if p_state is null or p_state not in ('ground', 'flying', 'landed_ok', 'need_pickup', 'picked_up', 'sos', 'crash') then
        perform public._garud_fail('bad_input');
    end if;
end $$;

-- A display name: control characters made spaces, bidirectional override characters (U+202A to U+202E,
-- U+2066 to U+2069, which can make a name read backwards) removed, trimmed, at most 40 characters.
create or replace function public._garud_clean_name(p_name text) returns text
language sql immutable
set search_path = public
as $$ select left(btrim(regexp_replace(regexp_replace(coalesce(p_name, ''), '[\u202A-\u202E\u2066-\u2069]', '', 'g'),
                                       '[[:cntrl:]]', ' ', 'g')), 40) $$;

create or replace function public._garud_ms(p timestamptz) returns bigint
language sql immutable strict
as $$ select (extract(epoch from p) * 1000)::bigint $$;

create or replace function public._garud_ts(p_ms bigint) returns timestamptz
language sql immutable strict
as $$ select timestamptz 'epoch' + p_ms * interval '1 millisecond' $$;

-- Checks a track's write token and returns the track row (locked for the rest of the call).
create or replace function public._garud_track(p_id text, p_token text) returns public.tracks
language plpgsql
set search_path = public
as $$
declare r public.tracks;
begin
    perform public._garud_check_id(p_id);
    perform public._garud_check_token(p_token);
    select * into r from public.tracks where id = p_id for update;
    if not found then perform public._garud_fail('no_track'); end if;
    if r.token_hash <> public._garud_hash(p_token) then perform public._garud_fail('bad_token'); end if;
    return r;
end $$;

-- Checks a group's guide token and returns the group row.
create or replace function public._garud_group(p_code text, p_guide_token text) returns public.groups
language plpgsql
set search_path = public
as $$
declare g public.groups;
begin
    perform public._garud_check_code(p_code);
    perform public._garud_check_token(p_guide_token);
    select * into g from public.groups where code = p_code for update;
    if not found then perform public._garud_fail('no_group'); end if;
    if g.guide_hash <> public._garud_hash(p_guide_token) then perform public._garud_fail('bad_token'); end if;
    return g;
end $$;

-- A pilot's handle in a group: what the guide sees instead of the track id (which is the pilot's share link and
-- stays private). 16 hex characters, the same every time for this pilot in this group.
create or replace function public._garud_handle(p_code text, p_id text) returns text
language sql immutable strict
set search_path = public
as $$ select left(encode(sha256(convert_to(p_code || ':' || p_id, 'UTF8')), 'hex'), 16) $$;

-- A pilot handle from get_group: 16 lower-case hex characters.
create or replace function public._garud_check_handle(p_pilot text) returns void
language plpgsql
set search_path = public
as $$ begin
    if p_pilot is null or p_pilot !~ '^[0-9a-f]{16}$' then perform public._garud_fail('bad_input'); end if;
end $$;

-- The state a track goes back to when its last open alert closes: flying if its newest position came in the last
-- 2 minutes with more than 3 m/s, else ground.
create or replace function public._garud_settled_state(p_id text) returns text
language sql stable
set search_path = public
as $$
    select case when coalesce((
        select p.t > now() - interval '2 minutes' and p.speed > 3
        from public.positions p where p.track_id = p_id order by p.t desc limit 1
    ), false) then 'flying' else 'ground' end
$$;

-- After an alert closed: if another alert of the track is still open, the state is that one's kind (the newest);
-- with none open, a track still in crash or sos goes to flying or ground (never a stale earlier state).
create or replace function public._garud_after_cancel(p_id text) returns void
language plpgsql
set search_path = public
as $$
declare k text;
begin
    select kind into k from public.alerts
    where track_id = p_id and cancelled_at is null
    order by t desc, id desc limit 1;
    if k is not null then
        update public.tracks set state = k, last_at = now() where id = p_id;
    else
        update public.tracks set state = public._garud_settled_state(p_id), last_at = now()
        where id = p_id and state in ('crash', 'sos');
    end if;
end $$;

-- Abuse limit: refuses with busy when p_max or more rows were created in the last hour.
create or replace function public._garud_check_rate(p_table text, p_max int) returns void
language plpgsql
set search_path = public
as $$
declare n int;
begin
    if p_table = 'tracks' then
        select count(*) into n from public.tracks where created_at > now() - interval '1 hour';
    elsif p_table = 'flights' then -- Wave 8, 8.1
        select count(*) into n from public.flights where created_at > now() - interval '1 hour';
    elsif p_table = 'reports' then -- Wave 5, R8
        select count(*) into n from public.reports where created_at > now() - interval '1 hour';
    else
        select count(*) into n from public.groups where created_at > now() - interval '1 hour';
    end if;
    if n >= p_max then perform public._garud_fail('busy'); end if;
end $$;

-- The latest alert of a track that is not cancelled, as {id, kind, t, lat, lon}, or null.
create or replace function public._garud_alert(p_id text) returns jsonb
language sql stable
set search_path = public
as $$
    select jsonb_build_object('id', a.id, 'kind', a.kind, 't', public._garud_ms(a.t), 'lat', a.lat, 'lon', a.lon)
    from public.alerts a
    where a.track_id = p_id and a.cancelled_at is null
    order by a.t desc, a.id desc
    limit 1
$$;

-- ---------------------------------------------------------------------------------------------------------------
-- Public functions (the only things the publishable key can call)
-- ---------------------------------------------------------------------------------------------------------------

-- Creates a track, or with the right token renames it (and marks it as used, so it is not removed as idle).
create or replace function public.register_track(p_id text, p_token text, p_name text) returns void
language plpgsql security definer
set search_path = public
as $$
declare h text;
begin
    perform public._garud_check_id(p_id);
    perform public._garud_check_token(p_token);
    h := public._garud_hash(p_token);
    -- Only a new track counts against the limit; renaming your own never does.
    if not exists (select 1 from public.tracks where id = p_id) then
        perform public._garud_check_rate('tracks', 300);
    end if;
    insert into public.tracks (id, token_hash, name) values (p_id, h, public._garud_clean_name(p_name))
    on conflict (id) do nothing;
    if not found then
        update public.tracks set name = public._garud_clean_name(p_name), last_at = now()
        where id = p_id and token_hash = h;
        if not found then perform public._garud_fail('bad_token'); end if;
    end if;
end $$;

-- Adds up to 500 points. Duplicates (same track and time) are ignored, so a retry is safe. Returns rows accepted.
-- The state is not overwritten by a push while an alert is active (crash, sos), and "ground" does not overwrite
-- a state the pilot or guide set after landing (landed_ok, need_pickup, picked_up). "flying" does: a new flight.
create or replace function public.push_positions(p_id text, p_token text, p_points jsonb, p_state text, p_battery int)
returns int
language plpgsql security definer
set search_path = public
as $$
declare
    r public.tracks;
    n int := 0;
    bad boolean;
begin
    r := public._garud_track(p_id, p_token);
    if p_state is not null then perform public._garud_check_state(p_state); end if;
    if p_battery is not null and (p_battery < 0 or p_battery > 100) then perform public._garud_fail('bad_input'); end if;
    if p_points is null or jsonb_typeof(p_points) <> 'array' or jsonb_array_length(p_points) > 500 then
        perform public._garud_fail('bad_input');
    end if;

    -- Read and check every point first: one bad point refuses the whole call, so nothing is half stored.
    begin
        select exists (
            select 1 from jsonb_to_recordset(p_points)
                as x(t bigint, lat double precision, lon double precision, alt real, vario real, speed real)
            where x.t is null or x.lat is null or x.lon is null
               or x.lat < -90 or x.lat > 90 or x.lon < -180 or x.lon > 180
               or x.t < 0 or x.t > public._garud_ms(now() + interval '10 minutes')
               or (x.alt is not null and (x.alt < -1000 or x.alt > 15000))
               or (x.vario is not null and (x.vario < -100 or x.vario > 100))
               or (x.speed is not null and (x.speed < 0 or x.speed > 300))
        ) into bad;
    exception when others then
        bad := true; -- not numbers, wrong shape
    end;
    if bad then perform public._garud_fail('bad_input'); end if;

    -- Points already older than the retention time are dropped, not stored.
    insert into public.positions (track_id, t, lat, lon, alt, vario, speed)
    select p_id, public._garud_ts(x.t), x.lat, x.lon, x.alt, x.vario, x.speed
    from jsonb_to_recordset(p_points)
        as x(t bigint, lat double precision, lon double precision, alt real, vario real, speed real)
    where public._garud_ts(x.t) >= now() - public._garud_keep()
    on conflict (track_id, t) do nothing;
    get diagnostics n = row_count;

    update public.tracks set
        last_at = now(),
        battery = coalesce(p_battery, battery),
        state = case
            when p_state is null then state
            when state in ('crash', 'sos') then state
            when p_state = 'ground' and state in ('landed_ok', 'need_pickup', 'picked_up') then state
            else p_state
        end
    where id = p_id;

    -- Retention: this track's old points every time; everything else now and then.
    delete from public.positions where track_id = p_id and t < now() - public._garud_keep();
    -- Without pg_cron, about one push in 50 does a small slice of the general cleanup (only one at a time).
    if random() < 0.02 and not exists (select 1 from pg_extension where extname = 'pg_cron') then
        perform public._garud_cleanup(500);
    end if;
    return n;
end $$;

create or replace function public.set_state(p_id text, p_token text, p_state text) returns void
language plpgsql security definer
set search_path = public
as $$
begin
    perform public._garud_track(p_id, p_token);
    perform public._garud_check_state(p_state);
    update public.tracks set state = p_state, last_at = now() where id = p_id;
end $$;

-- "Stop sharing": removes the track, its positions and its alerts.
create or replace function public.delete_track(p_id text, p_token text) returns void
language plpgsql security definer
set search_path = public
as $$
begin
    perform public._garud_track(p_id, p_token);
    delete from public.tracks where id = p_id;
end $$;

-- What the share link shows. No token: knowing the 12-character id is the permission to read.
create or replace function public.get_track(p_id text, p_since_ms bigint) returns jsonb
language plpgsql security definer stable
set search_path = public
as $$
declare
    r public.tracks;
    pts jsonb;
begin
    perform public._garud_check_id(p_id);
    -- A time past the year 2100 is a mistake, not a request (and would overflow).
    if p_since_ms is not null and p_since_ms > 4102444800000 then perform public._garud_fail('bad_input'); end if;
    select * into r from public.tracks where id = p_id;
    if not found then perform public._garud_fail('no_track'); end if;
    select coalesce(jsonb_agg(jsonb_build_object(
               't', public._garud_ms(q.t), 'lat', q.lat, 'lon', q.lon, 'alt', q.alt, 'vario', q.vario, 'speed', q.speed
           ) order by q.t), '[]'::jsonb)
    into pts
    from (
        select * from public.positions
        where track_id = p_id and t > public._garud_ts(greatest(coalesce(p_since_ms, 0), 0))
        order by t desc
        limit 2000
    ) q;
    return jsonb_build_object(
        'name', r.name, 'state', r.state, 'battery', r.battery, 'last_at', public._garud_ms(r.last_at),
        'points', pts, 'alert', public._garud_alert(p_id), 'due', public._garud_due(p_id)
    );
end $$;

-- Raises a crash or SOS alert and sets the track's state to it. A repeat within 10 minutes (a retry from the
-- phone's queue) returns the same alert instead of making a new one.
create or replace function public.raise_alert(p_id text, p_token text, p_kind text, p_lat double precision,
                                              p_lon double precision, p_alt double precision) returns bigint
language plpgsql security definer
set search_path = public
as $$
declare
    r public.tracks;
    a bigint;
begin
    r := public._garud_track(p_id, p_token);
    if p_kind is null or p_kind not in ('crash', 'sos') then perform public._garud_fail('bad_input'); end if;
    if (p_lat is null) <> (p_lon is null) then perform public._garud_fail('bad_input'); end if;
    if p_lat is not null and (p_lat < -90 or p_lat > 90 or p_lon < -180 or p_lon > 180) then
        perform public._garud_fail('bad_input');
    end if;
    if p_alt is not null and (p_alt < -1000 or p_alt > 15000) then perform public._garud_fail('bad_input'); end if;

    select id into a from public.alerts
    where track_id = p_id and kind = p_kind and cancelled_at is null and t > now() - interval '10 minutes'
    order by t desc limit 1;
    if a is not null then return a; end if;

    insert into public.alerts (track_id, kind, lat, lon, alt, prev_state)
    values (p_id, p_kind, p_lat, p_lon, p_alt, r.state)
    returning id into a;
    update public.tracks set state = p_kind, last_at = now() where id = p_id;
    return a;
end $$;

-- "I'm OK": cancels an alert (a repeat is fine). If another alert is still open the state stays that one's;
-- when the last one closes the state goes to flying or ground (see _garud_settled_state).
create or replace function public.cancel_alert(p_id text, p_token text, p_alert bigint) returns void
language plpgsql security definer
set search_path = public
as $$
declare
    al public.alerts;
begin
    perform public._garud_track(p_id, p_token);
    select * into al from public.alerts where id = p_alert and track_id = p_id;
    if not found then perform public._garud_fail('no_alert'); end if;
    if al.cancelled_at is null then
        update public.alerts set cancelled_at = now() where id = p_alert;
    end if;
    perform public._garud_after_cancel(p_id);
end $$;

-- "I'm OK" for everything: closes every open alert of the track (an SOS, or a crash alert whose id the phone lost)
-- and puts a crash or sos state back to flying or ground. Safe to call when none is open.
create or replace function public.cancel_alerts(p_id text, p_token text) returns void
language plpgsql security definer
set search_path = public
as $$
begin
    perform public._garud_track(p_id, p_token);
    update public.alerts set cancelled_at = now() where track_id = p_id and cancelled_at is null;
    perform public._garud_after_cancel(p_id);
end $$;

create or replace function public.create_group(p_code text, p_guide_token text, p_name text) returns void
language plpgsql security definer
set search_path = public
as $$
begin
    perform public._garud_check_code(p_code);
    perform public._garud_check_token(p_guide_token);
    if exists (select 1 from public.groups where code = p_code) then perform public._garud_fail('code_taken'); end if;
    perform public._garud_check_rate('groups', 50);
    insert into public.groups (code, guide_hash, name)
    values (p_code, public._garud_hash(p_guide_token), public._garud_clean_name(p_name))
    on conflict (code) do nothing;
    if not found then perform public._garud_fail('code_taken'); end if;
end $$;

create or replace function public.join_group(p_code text, p_id text, p_token text) returns jsonb
language plpgsql security definer
set search_path = public
as $$
declare g public.groups;
begin
    perform public._garud_track(p_id, p_token);
    perform public._garud_check_code(p_code);
    select * into g from public.groups where code = p_code;
    if not found then perform public._garud_fail('no_group'); end if;
    -- 8.3: what the pilot showed an earlier group does not follow to a new one.
    delete from public.group_flights where track_id = p_id and group_code <> p_code;
    delete from public.group_signoffs where track_id = p_id and group_code <> p_code;
    update public.tracks set ready = null, ready_at = null where id = p_id and group_code is distinct from p_code;
    update public.tracks set
        joined_at = case when group_code is distinct from p_code or joined_at is null then now() else joined_at end,
        group_code = p_code, last_at = now()
    where id = p_id;
    update public.groups set last_at = now() where code = p_code;
    return jsonb_build_object('name', g.name);
end $$;

create or replace function public.leave_group(p_id text, p_token text) returns void
language plpgsql security definer
set search_path = public
as $$
begin
    perform public._garud_track(p_id, p_token);
    perform public._garud_forget_pilot(p_id); -- 8.3
    update public.tracks set group_code = null, joined_at = null where id = p_id;
end $$;

-- Guide only: set one pilot's state, e.g. picked_up. p_id is the pilot's handle from get_group, not a track id.
create or replace function public.set_pilot_state(p_code text, p_guide_token text, p_id text, p_state text) returns void
language plpgsql security definer
set search_path = public
as $$
begin
    perform public._garud_group(p_code, p_guide_token);
    perform public._garud_check_handle(p_id);
    perform public._garud_check_state(p_state);
    update public.tracks set state = p_state
    where group_code = p_code and public._garud_handle(p_code, id) = p_id;
    if not found then perform public._garud_fail('not_in_group'); end if;
    update public.groups set last_at = now() where code = p_code;
end $$;

-- Guide only: takes a pilot (by handle) out of the group, e.g. someone who joined with the wrong code.
create or replace function public.remove_pilot(p_code text, p_guide_token text, p_pilot text) returns void
language plpgsql security definer
set search_path = public
as $$
begin
    perform public._garud_group(p_code, p_guide_token);
    perform public._garud_check_handle(p_pilot);
    perform public._garud_forget_pilot(id) from public.tracks
    where group_code = p_code and public._garud_handle(p_code, id) = p_pilot; -- 8.3
    update public.tracks set group_code = null, joined_at = null
    where group_code = p_code and public._garud_handle(p_code, id) = p_pilot;
    if not found then perform public._garud_fail('not_in_group'); end if;
    update public.groups set last_at = now() where code = p_code;
end $$;

-- Guide only: every pilot in the group with the last position, state and any active alert.
create or replace function public.get_group(p_code text, p_guide_token text) returns jsonb
language plpgsql security definer
set search_path = public
as $$
declare
    g public.groups;
    pilots jsonb;
begin
    g := public._garud_group(p_code, p_guide_token);
    update public.groups set last_at = now() where code = p_code;
    select coalesce(jsonb_agg(jsonb_build_object(
               'id', public._garud_handle(p_code, t.id), 'name', t.name, 'state', t.state, 'battery', t.battery,
               'last_at', public._garud_ms(t.last_at), 'joined_at', public._garud_ms(t.joined_at),
               't', public._garud_ms(p.t), 'lat', p.lat, 'lon', p.lon, 'alt', p.alt, 'vario', p.vario, 'speed', p.speed,
               'alert', public._garud_alert(t.id),
               -- 8.3: today's readiness if the pilot shares it, and how much the pilot has shown the guide.
               'ready', t.ready, 'ready_at', public._garud_ms(t.ready_at),
               'flights', (select count(*) from public.group_flights f where f.group_code = p_code and f.track_id = t.id),
               'signed', (select count(*) from public.group_signoffs s where s.group_code = p_code and s.track_id = t.id)
           ) order by t.name, t.id), '[]'::jsonb)
    into pilots
    from public.tracks t
    left join lateral (
        select * from public.positions where track_id = t.id order by t desc limit 1
    ) p on true
    where t.group_code = p_code;
    return jsonb_build_object('name', g.name, 'pilots', pilots);
end $$;

-- ---------------------------------------------------------------------------------------------------------------
-- Wave 5, R8: crash reports and feedback
-- ---------------------------------------------------------------------------------------------------------------

-- Stores one crash report or feedback message. At most 10 an hour from one install, 1000 an hour and 5000 a day
-- across the service, and none while the table holds 50 000 rows or more (busy: the app keeps the report and tries
-- again later). Text at most 20 000 characters.
create or replace function public.report_problem(p_install text, p_kind text, p_app text, p_os text, p_device text, p_text text)
returns void
language plpgsql security definer
set search_path = public
as $$
declare n int;
begin
    if p_install is null or p_install !~ '^[A-Za-z0-9_-]{8,64}$' then perform public._garud_fail('bad_input'); end if;
    if p_kind is null or p_kind not in ('crash', 'feedback') then perform public._garud_fail('bad_input'); end if;
    if p_text is null or length(btrim(p_text)) = 0 or length(p_text) > 20000 then perform public._garud_fail('bad_input'); end if;
    if length(coalesce(p_app, '')) > 40 or length(coalesce(p_os, '')) > 80 or length(coalesce(p_device, '')) > 120 then
        perform public._garud_fail('bad_input');
    end if;
    select count(*) into n from public.reports where install = p_install and created_at > now() - interval '1 hour';
    if n >= 10 then perform public._garud_fail('busy'); end if;
    perform public._garud_check_rate('reports', 1000);
    select count(*) into n from public.reports where created_at > now() - interval '1 day';
    if n >= 5000 then perform public._garud_fail('busy'); end if;
    if exists (select 1 from public.reports offset 49999 limit 1) then perform public._garud_fail('busy'); end if;
    insert into public.reports (install, kind, app, os, device, body)
    values (p_install, p_kind, coalesce(p_app, ''), coalesce(p_os, ''), coalesce(p_device, ''), p_text);
    -- Without pg_cron, about one report in 50 does a small slice of the general cleanup.
    if random() < 0.02 and not exists (select 1 from pg_extension where extname = 'pg_cron') then
        perform public._garud_cleanup(500);
    end if;
end $$;

-- ---------------------------------------------------------------------------------------------------------------
-- Wave 8, 8.1: the flight page on the web
-- ---------------------------------------------------------------------------------------------------------------

-- How long a shared flight stays on the web after it was last shared.
create or replace function public._garud_flight_keep() returns interval
language sql immutable
set search_path = public
as $$ select interval '365 days' $$;

-- Checks a flight page's content and returns it with its names cleaned: an object with equal-length arrays lat and
-- lon (2 to 1500 points, real positions) and, when present, t, alt, v and s of the same length; at most 200 000
-- characters as text. Used for the public flight page (8.1) and for flights shown to a guide (8.3).
create or replace function public._garud_flight_body(p_flight jsonb) returns jsonb
language plpgsql
set search_path = public
as $$
declare
    n int;
    k text;
    bad boolean;
begin
    if p_flight is null or jsonb_typeof(p_flight) <> 'object' or length(p_flight::text) > 200000 then
        perform public._garud_fail('bad_input');
    end if;
    if jsonb_typeof(p_flight -> 'lat') is distinct from 'array' or jsonb_typeof(p_flight -> 'lon') is distinct from 'array' then
        perform public._garud_fail('bad_input');
    end if;
    n := jsonb_array_length(p_flight -> 'lat');
    if n < 2 or n > 1500 or jsonb_array_length(p_flight -> 'lon') <> n then perform public._garud_fail('bad_input'); end if;
    foreach k in array array['t', 'alt', 'v', 's'] loop
        if p_flight ? k and (jsonb_typeof(p_flight -> k) <> 'array' or jsonb_array_length(p_flight -> k) <> n) then
            perform public._garud_fail('bad_input');
        end if;
    end loop;
    begin
        select exists (select 1 from jsonb_array_elements_text(p_flight -> 'lat') x where x is null or x::double precision not between -90 and 90)
            or exists (select 1 from jsonb_array_elements_text(p_flight -> 'lon') x where x is null or x::double precision not between -180 and 180)
        into bad;
    exception when others then
        bad := true; -- not numbers
    end;
    if bad then perform public._garud_fail('bad_input'); end if;
    return p_flight
        || jsonb_build_object('name', public._garud_clean_name(p_flight ->> 'name'))
        || jsonb_build_object('site', public._garud_clean_name(p_flight ->> 'site'));
end $$;

-- Puts a flight on the web, or with the right token replaces it (and starts its 12 months again). p_flight is the
-- page's content: an object with equal-length arrays lat and lon (2 to 1500 points, real positions) and, when
-- present, t, alt, v and s of the same length; at most 200 000 characters as text. The pilot and site names are
-- cleaned like every other name. At most 200 new flights an hour and 5000 in all across the service (busy).
create or replace function public.share_flight(p_id text, p_token text, p_flight jsonb) returns void
language plpgsql security definer
set search_path = public
as $$
declare
    h text;
    b jsonb;
begin
    perform public._garud_check_id(p_id);
    perform public._garud_check_token(p_token);
    b := public._garud_flight_body(p_flight);
    h := public._garud_hash(p_token);
    if not exists (select 1 from public.flights where id = p_id) then
        perform public._garud_check_rate('flights', 200);
        if exists (select 1 from public.flights offset 4999 limit 1) then perform public._garud_fail('busy'); end if;
    end if;
    insert into public.flights (id, token_hash, body) values (p_id, h, b)
    on conflict (id) do nothing;
    if not found then
        update public.flights set body = b, shared_at = now() where id = p_id and token_hash = h;
        if not found then perform public._garud_fail('bad_token'); end if;
    end if;
end $$;

-- What the flight page shows. No token: knowing the 12-character id is the permission to read.
create or replace function public.get_flight(p_id text) returns jsonb
language plpgsql security definer stable
set search_path = public
as $$
declare r public.flights;
begin
    perform public._garud_check_id(p_id);
    select * into r from public.flights where id = p_id;
    if not found then perform public._garud_fail('no_flight'); end if;
    return r.body || jsonb_build_object('shared_at', public._garud_ms(r.shared_at),
                                        'until', public._garud_ms(r.shared_at + public._garud_flight_keep()));
end $$;

-- "Remove from the web": the page stops working at once. no_flight when it is already gone.
create or replace function public.delete_flight(p_id text, p_token text) returns void
language plpgsql security definer
set search_path = public
as $$
declare r public.flights;
begin
    perform public._garud_check_id(p_id);
    perform public._garud_check_token(p_token);
    select * into r from public.flights where id = p_id for update;
    if not found then perform public._garud_fail('no_flight'); end if;
    if r.token_hash <> public._garud_hash(p_token) then perform public._garud_fail('bad_token'); end if;
    delete from public.flights where id = p_id;
end $$;

-- ---------------------------------------------------------------------------------------------------------------
-- Wave 8, 8.3: the guide and school dashboard
-- ---------------------------------------------------------------------------------------------------------------

-- Free text from a guide or pilot: like a name, but up to p_max characters.
create or replace function public._garud_clean_text(p text, p_max int) returns text
language sql immutable
set search_path = public
as $$ select left(btrim(regexp_replace(regexp_replace(coalesce(p, ''), '[\u202A-\u202E\u2066-\u2069]', '', 'g'),
                                       '[[:cntrl:]]', ' ', 'g')), p_max) $$;

-- Takes back everything a pilot showed the group they are in: flights (with the guide's comments), sign-offs, readiness.
create or replace function public._garud_forget_pilot(p_id text) returns void
language plpgsql
set search_path = public
as $$ begin
    delete from public.group_flights where track_id = p_id;
    delete from public.group_signoffs where track_id = p_id;
    update public.tracks set ready = null, ready_at = null where id = p_id;
end $$;

-- The pilot (by handle) in a guide's group: the track id, or not_in_group.
create or replace function public._garud_pilot(p_code text, p_pilot text) returns text
language plpgsql
set search_path = public
as $$
declare v text;
begin
    perform public._garud_check_handle(p_pilot);
    select id into v from public.tracks where group_code = p_code and public._garud_handle(p_code, id) = p_pilot;
    if not found then perform public._garud_fail('not_in_group'); end if;
    return v;
end $$;

-- A group's notes on one shared flight, oldest first.
create or replace function public._garud_notes(p_flight bigint) returns jsonb
language sql stable
set search_path = public
as $$ select coalesce(jsonb_agg(jsonb_build_object('id', n.id, 't', n.t, 'text', n.body, 'at', public._garud_ms(n.created_at))
                                order by n.created_at, n.id), '[]'::jsonb)
      from public.group_notes n where n.flight_id = p_flight $$;

create or replace function public._garud_signoffs(p_code text, p_id text) returns jsonb
language sql stable
set search_path = public
as $$ select coalesce(jsonb_agg(jsonb_build_object('skill', s.skill, 'note', s.note, 'by', s.signed_by,
                                                   'at', public._garud_ms(s.signed_at)) order by s.signed_at, s.skill), '[]'::jsonb)
      from public.group_signoffs s where s.group_code = p_code and s.track_id = p_id $$;

-- Pilot: shows one flight to the guide of the group the pilot is in (or replaces it). p_fid is the flight's name on
-- the phone. At most 40 flights a pilot, 600 a group and 5000 across the service (full, busy).
create or replace function public.group_share_flight(p_id text, p_token text, p_fid text, p_flight jsonb) returns void
language plpgsql security definer
set search_path = public
as $$
declare
    r public.tracks;
    b jsonb;
begin
    r := public._garud_track(p_id, p_token);
    if r.group_code is null then perform public._garud_fail('not_in_group'); end if;
    if p_fid is null or p_fid !~ '^[A-Za-z0-9_-]{1,64}$' then perform public._garud_fail('bad_input'); end if;
    b := public._garud_flight_body(p_flight);
    if not exists (select 1 from public.group_flights where group_code = r.group_code and track_id = p_id and fid = p_fid) then
        if (select count(*) from public.group_flights where group_code = r.group_code and track_id = p_id) >= 40
           or (select count(*) from public.group_flights where group_code = r.group_code) >= 600 then
            perform public._garud_fail('full');
        end if;
        if exists (select 1 from public.group_flights offset 4999 limit 1) then perform public._garud_fail('busy'); end if;
    end if;
    insert into public.group_flights (group_code, track_id, fid, body) values (r.group_code, p_id, p_fid, b)
    on conflict (group_code, track_id, fid) do update set body = excluded.body;
    update public.groups set last_at = now() where code = r.group_code;
    update public.tracks set last_at = now() where id = p_id;
end $$;

-- Pilot: takes one flight back from the guide, or with p_fid null all of them. The guide's comments on it go too.
create or replace function public.group_unshare_flight(p_id text, p_token text, p_fid text) returns void
language plpgsql security definer
set search_path = public
as $$
declare r public.tracks;
begin
    r := public._garud_track(p_id, p_token);
    if p_fid is not null and p_fid !~ '^[A-Za-z0-9_-]{1,64}$' then perform public._garud_fail('bad_input'); end if;
    delete from public.group_flights where track_id = p_id and (p_fid is null or fid = p_fid);
end $$;

-- Pilot: today's readiness check for the guide to see ({score 0 to 100, word, focus}), or null to take it back.
create or replace function public.group_set_ready(p_id text, p_token text, p_ready jsonb) returns void
language plpgsql security definer
set search_path = public
as $$
declare
    r public.tracks;
    sc int;
begin
    r := public._garud_track(p_id, p_token);
    if p_ready is null or jsonb_typeof(p_ready) = 'null' then
        update public.tracks set ready = null, ready_at = null where id = p_id;
        return;
    end if;
    if r.group_code is null then perform public._garud_fail('not_in_group'); end if;
    if jsonb_typeof(p_ready) <> 'object' or length(p_ready::text) > 1000 then perform public._garud_fail('bad_input'); end if;
    begin
        sc := (p_ready ->> 'score')::int;
    exception when others then perform public._garud_fail('bad_input');
    end;
    if sc is not null and sc not between 0 and 100 then perform public._garud_fail('bad_input'); end if;
    update public.tracks set
        ready = jsonb_build_object('score', sc, 'word', public._garud_clean_text(p_ready ->> 'word', 30),
                                   'focus', public._garud_clean_text(p_ready ->> 'focus', 160)),
        ready_at = now(), last_at = now()
    where id = p_id;
end $$;

-- Pilot: what the guide wrote for this pilot: comments by flight, and sign-offs. {code: null} when in no group.
create or replace function public.group_my(p_id text, p_token text) returns jsonb
language plpgsql security definer
set search_path = public
as $$
declare
    r public.tracks;
    fl jsonb;
begin
    r := public._garud_track(p_id, p_token);
    if r.group_code is null then return jsonb_build_object('code', null); end if;
    select coalesce(jsonb_agg(jsonb_build_object('fid', f.fid, 'notes', public._garud_notes(f.id)) order by f.id), '[]'::jsonb)
    into fl from public.group_flights f where f.group_code = r.group_code and f.track_id = p_id;
    return jsonb_build_object('code', r.group_code, 'flights', fl,
                              'signoffs', public._garud_signoffs(r.group_code, p_id));
end $$;

-- Guide: one pilot's shared flights (newest first, without the tracks) and sign-offs.
create or replace function public.group_pilot(p_code text, p_guide_token text, p_pilot text) returns jsonb
language plpgsql security definer
set search_path = public
as $$
declare
    v text;
    fl jsonb;
begin
    perform public._garud_group(p_code, p_guide_token);
    v := public._garud_pilot(p_code, p_pilot);
    select coalesce(jsonb_agg(jsonb_build_object(
               'id', f.id, 'fid', f.fid, 'start', f.body -> 'start', 'dur', f.body -> 'dur', 'dist', f.body -> 'dist',
               'maxAlt', f.body -> 'maxAlt', 'maxClimb', f.body -> 'maxClimb', 'site', f.body -> 'site',
               'date', f.body -> 'date', 'pulse', f.body ? 's', 'sample', coalesce(f.body -> 'sample', 'false'::jsonb),
               'notes', (select count(*) from public.group_notes n where n.flight_id = f.id)
           ) order by f.body -> 'start' desc nulls last, f.id desc), '[]'::jsonb)
    into fl from public.group_flights f where f.group_code = p_code and f.track_id = v;
    return jsonb_build_object('flights', fl, 'signoffs', public._garud_signoffs(p_code, v));
end $$;

-- Guide: one shared flight with its track and the comments on it.
create or replace function public.group_flight(p_code text, p_guide_token text, p_flight bigint) returns jsonb
language plpgsql security definer
set search_path = public
as $$
declare f public.group_flights;
begin
    perform public._garud_group(p_code, p_guide_token);
    select * into f from public.group_flights where id = p_flight and group_code = p_code;
    if not found then perform public._garud_fail('no_flight'); end if;
    return f.body || jsonb_build_object('id', f.id, 'fid', f.fid, 'pilot', public._garud_handle(p_code, f.track_id),
                                        'notes', public._garud_notes(f.id));
end $$;

-- Guide: a comment on a shared flight, pinned to p_t seconds from its start (or to no moment with null). 1 to 500
-- characters, at most 40 a flight (full). Returns the comment's id.
create or replace function public.group_add_note(p_code text, p_guide_token text, p_flight bigint, p_t int, p_text text) returns bigint
language plpgsql security definer
set search_path = public
as $$
declare
    txt text := public._garud_clean_text(p_text, 500);
    v bigint;
begin
    perform public._garud_group(p_code, p_guide_token);
    if txt = '' or (p_t is not null and p_t not between 0 and 200000) then perform public._garud_fail('bad_input'); end if;
    perform 1 from public.group_flights where id = p_flight and group_code = p_code for update;
    if not found then perform public._garud_fail('no_flight'); end if;
    if (select count(*) from public.group_notes where flight_id = p_flight) >= 40 then perform public._garud_fail('full'); end if;
    insert into public.group_notes (flight_id, t, body) values (p_flight, p_t, txt) returning id into v;
    update public.groups set last_at = now() where code = p_code;
    return v;
end $$;

-- Guide: removes one comment (a repeat is fine).
create or replace function public.group_delete_note(p_code text, p_guide_token text, p_note bigint) returns void
language plpgsql security definer
set search_path = public
as $$
begin
    perform public._garud_group(p_code, p_guide_token);
    delete from public.group_notes n using public.group_flights f
    where n.id = p_note and f.id = n.flight_id and f.group_code = p_code;
end $$;

-- Guide: signs a skill off for a pilot (or changes the note). The skill is a short key such as big_ears; at most
-- 60 a pilot (full). p_by is the guide's name as the pilot will see it.
create or replace function public.group_sign(p_code text, p_guide_token text, p_pilot text, p_skill text, p_note text, p_by text) returns void
language plpgsql security definer
set search_path = public
as $$
declare v text;
begin
    perform public._garud_group(p_code, p_guide_token);
    v := public._garud_pilot(p_code, p_pilot);
    if p_skill is null or p_skill !~ '^[a-z0-9_]{1,40}$' then perform public._garud_fail('bad_input'); end if;
    if not exists (select 1 from public.group_signoffs where group_code = p_code and track_id = v and skill = p_skill)
       and (select count(*) from public.group_signoffs where group_code = p_code and track_id = v) >= 60 then
        perform public._garud_fail('full');
    end if;
    insert into public.group_signoffs (group_code, track_id, skill, note, signed_by)
    values (p_code, v, p_skill, public._garud_clean_text(p_note, 200), public._garud_clean_name(p_by))
    on conflict (group_code, track_id, skill) do update set note = excluded.note, signed_by = excluded.signed_by;
    update public.groups set last_at = now() where code = p_code;
end $$;

-- Guide: takes a sign-off back (a repeat is fine).
create or replace function public.group_unsign(p_code text, p_guide_token text, p_pilot text, p_skill text) returns void
language plpgsql security definer
set search_path = public
as $$
declare v text;
begin
    perform public._garud_group(p_code, p_guide_token);
    v := public._garud_pilot(p_code, p_pilot);
    delete from public.group_signoffs where group_code = p_code and track_id = v and skill = p_skill;
end $$;

-- Guide only: ends the group. Pilots stay, with no group.
create or replace function public.delete_group(p_code text, p_guide_token text) returns void
language plpgsql security definer
set search_path = public
as $$
begin
    perform public._garud_group(p_code, p_guide_token);
    update public.tracks set group_code = null, joined_at = null, ready = null, ready_at = null where group_code = p_code;
    delete from public.groups where code = p_code;
end $$;

-- Retention: positions and alerts older than 3 days, groups and tracks idle for 14 days, reports older than 90 days
-- (Wave 5, R8), and a crash or sos state with no open alert left (e.g. its alert aged out) set back to ground. At most p_limit rows of each kind a call,
-- and only one call at a time (others return at once), so a push that runs it stays quick.
create or replace function public._garud_cleanup(p_limit int) returns void
language plpgsql
set search_path = public
as $$
declare cut timestamptz := now() - public._garud_keep();
        idle timestamptz := now() - public._garud_idle();
begin
    if not pg_try_advisory_xact_lock(hashtext('garud-cleanup')) then return; end if;
    delete from public.positions where ctid = any(array(
        select ctid from public.positions where t < cut limit p_limit));
    delete from public.alerts where id = any(array(
        select id from public.alerts where t < cut limit p_limit));
    delete from public.groups where code = any(array(
        select code from public.groups where last_at < idle limit p_limit));
    delete from public.tracks where id = any(array(
        select id from public.tracks where last_at < idle limit p_limit));
    delete from public.reports where id = any(array( -- Wave 5, R8
        select id from public.reports where created_at < now() - interval '90 days' limit p_limit));
    delete from public.flights where id = any(array( -- Wave 8, 8.1
        select id from public.flights where shared_at < now() - public._garud_flight_keep() limit p_limit));
    -- Step 25: a back-by plan three days after its time, and the record of mails sent.
    delete from public.due_back where track_id = any(array(
        select track_id from public.due_back where due_at < cut limit p_limit));
    delete from public.due_mail where id = any(array(
        select id from public.due_mail where t < cut limit p_limit));
    update public.tracks set state = 'ground' where id = any(array(
        select tr.id from public.tracks tr
        where tr.state in ('crash', 'sos')
          and not exists (select 1 from public.alerts a where a.track_id = tr.id and a.cancelled_at is null)
        limit p_limit));
end $$;

-- The full hourly cleanup (pg_cron, or by hand in the SQL editor). Not callable with the public key.
create or replace function public.cleanup() returns void
language plpgsql security definer
set search_path = public
as $$ begin perform public._garud_cleanup(1000000); end $$;

-- ---------------------------------------------------------------------------------------------------------------
-- Who may call what: the public functions to anon only, the helpers to nobody but the owner.
-- ---------------------------------------------------------------------------------------------------------------

revoke all on function
    public._garud_hash(text), public._garud_fail(text), public._garud_keep(), public._garud_idle(),
    public._garud_check_id(text), public._garud_check_token(text), public._garud_check_code(text),
    public._garud_check_state(text), public._garud_clean_name(text), public._garud_ms(timestamptz),
    public._garud_ts(bigint), public._garud_track(text, text), public._garud_group(text, text),
    public._garud_alert(text), public._garud_handle(text, text), public._garud_settled_state(text),
    public._garud_after_cancel(text), public._garud_check_rate(text, int), public._garud_check_handle(text),
    public._garud_cleanup(int), public._garud_flight_keep(),
    public._garud_flight_body(jsonb), public._garud_clean_text(text, int), public._garud_forget_pilot(text), -- Wave 8, 8.3
    public._garud_pilot(text, text), public._garud_notes(bigint), public._garud_signoffs(text, text),
    public.group_share_flight(text, text, text, jsonb), public.group_unshare_flight(text, text, text), -- Wave 8, 8.3
    public.group_set_ready(text, text, jsonb), public.group_my(text, text), public.group_pilot(text, text, text),
    public.group_flight(text, text, bigint), public.group_add_note(text, text, bigint, int, text),
    public.group_delete_note(text, text, bigint), public.group_sign(text, text, text, text, text, text),
    public.group_unsign(text, text, text, text),
    public.share_flight(text, text, jsonb), public.get_flight(text), public.delete_flight(text, text), -- Wave 8, 8.1
    public.register_track(text, text, text),
    public.push_positions(text, text, jsonb, text, int),
    public.set_state(text, text, text),
    public.delete_track(text, text),
    public.get_track(text, bigint),
    public.raise_alert(text, text, text, double precision, double precision, double precision),
    public.cancel_alert(text, text, bigint),
    public.cancel_alerts(text, text),
    public.create_group(text, text, text),
    public.join_group(text, text, text),
    public.leave_group(text, text),
    public.set_pilot_state(text, text, text, text),
    public.remove_pilot(text, text, text),
    public.get_group(text, text),
    public.delete_group(text, text),
    public.report_problem(text, text, text, text, text, text), -- Wave 5, R8
    public.cleanup()
from public, anon, authenticated;

grant execute on function
    public.register_track(text, text, text),
    public.push_positions(text, text, jsonb, text, int),
    public.set_state(text, text, text),
    public.delete_track(text, text),
    public.get_track(text, bigint),
    public.raise_alert(text, text, text, double precision, double precision, double precision),
    public.cancel_alert(text, text, bigint),
    public.cancel_alerts(text, text),
    public.create_group(text, text, text),
    public.join_group(text, text, text),
    public.leave_group(text, text),
    public.set_pilot_state(text, text, text, text),
    public.remove_pilot(text, text, text),
    public.get_group(text, text),
    public.delete_group(text, text),
    public.report_problem(text, text, text, text, text, text), -- Wave 5, R8
    public.group_share_flight(text, text, text, jsonb), public.group_unshare_flight(text, text, text), -- Wave 8, 8.3
    public.group_set_ready(text, text, jsonb), public.group_my(text, text), public.group_pilot(text, text, text),
    public.group_flight(text, text, bigint), public.group_add_note(text, text, bigint, int, text),
    public.group_delete_note(text, text, bigint), public.group_sign(text, text, text, text, text, text),
    public.group_unsign(text, text, text, text),
    public.share_flight(text, text, jsonb), public.get_flight(text), public.delete_flight(text, text) -- Wave 8, 8.1
to anon;
-- cleanup() is for pg_cron and the owner only (an earlier version granted it to anon: the revoke above takes it back).

-- ---------------------------------------------------------------------------------------------------------------
-- Hourly cleanup with pg_cron, only if the extension is turned on (Supabase: Database, Extensions, pg_cron).
-- Without it, the pushes do the cleanup now and then.
-- ---------------------------------------------------------------------------------------------------------------

do $$
begin
    if exists (select 1 from pg_extension where extname = 'pg_cron') then
        execute $cron$ select cron.schedule('garud-cleanup', '17 * * * *', 'select public.cleanup()') $cron$;
    end if;
end $$;

-- Hardening (applied 24 Dec 2026 on the live project): fixed search_path on the small helpers, and Supabase's own
-- rls_auto_enable() (made by the "auto RLS" option) not callable with the public key.
alter function public._garud_keep() set search_path = public;
alter function public._garud_idle() set search_path = public;
alter function public._garud_ms(timestamptz) set search_path = public;
alter function public._garud_ts(bigint) set search_path = public;
do $$
begin
    if exists (select 1 from pg_proc p join pg_namespace n on n.oid = p.pronamespace
               where n.nspname = 'public' and p.proname = 'rls_auto_enable') then
        execute 'revoke execute on function public.rls_auto_enable() from public, anon, authenticated';
    end if;
end $$;

-- ===============================================================================================================
-- Wave 8, 8.4: accounts and the logbook in the cloud.
--
-- A pilot may sign in with an email code (Supabase Auth). A signed-in phone copies each flight as one zip into the
-- private storage bucket "flights", under <user id>/f/<flight id>.zip, and its settings as <user id>/settings.zip.
-- This part needs Supabase's auth and storage schemas (test.sql makes small stand-ins for them).
--
-- Security model here: a signed-in caller acts as the role `authenticated`, and auth.uid() is their user id.
--   * The list of a user's flights (cloud_flights) has row level security on and NO policies, like every other
--     table: it is reached only through the functions below, which use auth.uid() and nothing the caller sends.
--   * The files are guarded by four policies on storage.objects (the first policies in this project): a signed-in
--     user reads, writes and removes only names under their own user id, and only the two forms of name above.
--   * Everything before this part stays granted to anon only, so the app calls it with the publishable key.
--
-- New error codes: not_signed_in, no_file, full, files_left.
-- ===============================================================================================================

grant usage on schema public to authenticated;

create table if not exists public.cloud_flights (
    user_id      uuid not null references auth.users (id) on delete cascade,
    flight_id    text not null,
    start_ms     bigint not null default 0,
    duration_s   int not null default 0,
    distance_km  real not null default 0,
    bytes        int not null default 0,
    -- What the phone uploaded: a stamp of the flight folder, so a phone knows its own upload again.
    stamp        text not null default '',
    updated_at   timestamptz not null default now(),
    -- Set when the pilot deleted the flight: no phone brings it back or copies it up again.
    removed_at   timestamptz null,
    primary key (user_id, flight_id)
);
alter table public.cloud_flights enable row level security;
revoke all on table public.cloud_flights from public;
revoke all on table public.cloud_flights from anon, authenticated;

-- A flight page on the web (8.1) may belong to an account, so its pilot can remove it from another phone.
alter table public.flights add column if not exists owner uuid null references auth.users (id) on delete cascade;
create index if not exists flights_owner_idx on public.flights (owner) where owner is not null;

-- The bucket: private, 25 MB a file, zip only.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('flights', 'flights', false, 26214400, array['application/zip'])
on conflict (id) do update set public = false, file_size_limit = 26214400, allowed_mime_types = array['application/zip'];

-- The caller's user id, or not_signed_in.
create or replace function public._garud_uid() returns uuid
language plpgsql stable security definer
set search_path = public
as $$
declare u uuid := auth.uid();
begin
    -- A sign-in token outlives a deleted account by up to an hour: the account must still exist.
    if u is null or not exists (select 1 from auth.users where id = u) then perform public._garud_fail('not_signed_in'); end if;
    return u;
end $$;

create or replace function public._garud_check_flight_id(p_flight text) returns void
language plpgsql
set search_path = public
as $$ begin
    if p_flight is null or p_flight !~ '^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$' then perform public._garud_fail('bad_input'); end if;
end $$;

-- Bytes one user may keep, and the whole bucket (the free plan has 1 GB). A flight zip is well under 1 MB.
create or replace function public._garud_cloud_user_max() returns bigint
language sql immutable set search_path = public as $$ select 100::bigint * 1024 * 1024 $$;
create or replace function public._garud_cloud_all_max() returns bigint
language sql immutable set search_path = public as $$ select 800::bigint * 1024 * 1024 $$;

-- Bytes and files the user has in the bucket. Names under one user id sort between '<id>/' and '<id>0'.
create or replace function public._garud_cloud_used(p_uid uuid, out bytes bigint, out files int)
language sql stable
set search_path = public
as $$
    select coalesce(sum((o.metadata ->> 'size')::bigint), 0)::bigint, count(*)::int
    from storage.objects o
    where o.bucket_id = 'flights'
      and o.name collate "C" >= p_uid::text || '/' and o.name collate "C" < p_uid::text || '0'
$$;

-- Used by the upload policy: is there room for one more file? False when the user is within 25 MB of 100 MB, has 1500 files, or
-- the bucket holds 800 MB. Callable by a signed-in user (the policy runs as them); tells them nothing but yes or no.
create or replace function public.cloud_room() returns boolean
language plpgsql security definer stable
set search_path = public
as $$
declare u uuid := auth.uid();
        mine record;
        total bigint;
begin
    if u is null or not exists (select 1 from auth.users where id = u) then return false; end if;
    select * into mine from public._garud_cloud_used(u);
    -- One file may be 25 MB, so room ends 25 MB before the cap: used one after another, a user stays under it.
    -- (Uploads started at the same moment can still pass it: the caps are soft. See the README.)
    if mine.bytes > public._garud_cloud_user_max() - 26214400 or mine.files >= 1500 then return false; end if;
    select coalesce(sum((o.metadata ->> 'size')::bigint), 0) into total from storage.objects o where o.bucket_id = 'flights';
    return total < public._garud_cloud_all_max();
end $$;

-- The user's flights in the cloud, removed ones included (marked), with how much room is used.
create or replace function public.cloud_list() returns jsonb
language plpgsql security definer stable
set search_path = public
as $$
declare u uuid := public._garud_uid();
        used record;
begin
    select * into used from public._garud_cloud_used(u);
    return jsonb_build_object(
        'bytes', used.bytes,
        'max_bytes', public._garud_cloud_user_max(),
        'flights', coalesce((
            select jsonb_agg(jsonb_build_object(
                'id', c.flight_id, 'start', c.start_ms, 'dur', c.duration_s, 'dist', c.distance_km,
                'bytes', c.bytes, 'stamp', c.stamp, 'at', public._garud_ms(c.updated_at),
                'removed', c.removed_at is not null) order by c.start_ms desc, c.flight_id)
            from public.cloud_flights c where c.user_id = u), '[]'::jsonb));
end $$;

-- Lists a flight whose zip the phone has just uploaded (or uploaded again). no_file when the zip is not there;
-- full at 5000 listed flights.
create or replace function public.cloud_put(p_flight text, p_start_ms bigint, p_duration_s int, p_distance_km real,
                                            p_bytes int, p_stamp text) returns void
language plpgsql security definer
set search_path = public
as $$
declare u uuid := public._garud_uid();
begin
    perform public._garud_check_flight_id(p_flight);
    if p_start_ms is null or p_start_ms < 0 or p_start_ms > 32503680000000
       or p_duration_s is null or p_duration_s < 0 or p_duration_s > 7 * 86400
       or p_distance_km is null or p_distance_km <> p_distance_km or p_distance_km < 0 or p_distance_km > 5000
       or p_bytes is null or p_bytes < 1 or p_bytes > 26214400
       or p_stamp is null or p_stamp !~ '^[0-9a-f]{8,64}$' then
        perform public._garud_fail('bad_input');
    end if;
    if not exists (select 1 from storage.objects o
                   where o.bucket_id = 'flights' and o.name = u::text || '/f/' || p_flight || '.zip') then
        perform public._garud_fail('no_file');
    end if;
    if not exists (select 1 from public.cloud_flights where user_id = u and flight_id = p_flight)
       and (select count(*) from public.cloud_flights where user_id = u) >= 5000 then
        perform public._garud_fail('full');
    end if;
    insert into public.cloud_flights (user_id, flight_id, start_ms, duration_s, distance_km, bytes, stamp)
    values (u, p_flight, p_start_ms, p_duration_s, p_distance_km, p_bytes, p_stamp)
    on conflict (user_id, flight_id) do update
        set start_ms = excluded.start_ms, duration_s = excluded.duration_s, distance_km = excluded.distance_km,
            bytes = excluded.bytes, stamp = excluded.stamp, updated_at = now(), removed_at = null;
end $$;

-- The pilot deleted this flight: marked removed (the phone removes the zip itself, through the storage API).
-- Safe to repeat, and for a flight that was never listed (so another phone does not copy it up).
create or replace function public.cloud_remove(p_flight text) returns void
language plpgsql security definer
set search_path = public
as $$
declare u uuid := public._garud_uid();
begin
    perform public._garud_check_flight_id(p_flight);
    if not exists (select 1 from public.cloud_flights where user_id = u and flight_id = p_flight)
       and (select count(*) from public.cloud_flights where user_id = u) >= 5000 then
        perform public._garud_fail('full');
    end if;
    insert into public.cloud_flights (user_id, flight_id, removed_at) values (u, p_flight, now())
    on conflict (user_id, flight_id) do update set removed_at = coalesce(public.cloud_flights.removed_at, now()), bytes = 0, updated_at = now();
end $$;

-- Ties a flight page on the web to the caller's account. Needs the page's write token (so only its phone can).
create or replace function public.claim_flight(p_id text, p_token text) returns void
language plpgsql security definer
set search_path = public
as $$
declare u uuid := public._garud_uid();
        r public.flights;
begin
    perform public._garud_check_id(p_id);
    perform public._garud_check_token(p_token);
    select * into r from public.flights where id = p_id for update;
    if not found then perform public._garud_fail('no_flight'); end if;
    if r.token_hash <> public._garud_hash(p_token) then perform public._garud_fail('bad_token'); end if;
    -- A page that already belongs to another account stays theirs (a second account on the same phone).
    if r.owner is null or r.owner = u then update public.flights set owner = u where id = p_id; end if;
end $$;

-- The caller's flight pages on the web.
create or replace function public.my_flight_pages() returns jsonb
language plpgsql security definer stable
set search_path = public
as $$
declare u uuid := public._garud_uid();
begin
    return coalesce((
        select jsonb_agg(jsonb_build_object(
            'id', f.id, 'site', coalesce(f.body ->> 'site', ''), 'date', coalesce(f.body ->> 'date', ''),
            'shared_at', public._garud_ms(f.shared_at),
            'until', public._garud_ms(f.shared_at + public._garud_flight_keep())) order by f.shared_at desc)
        from public.flights f where f.owner = u), '[]'::jsonb);
end $$;

-- Removes one of the caller's flight pages (no token needed: the account is the permission).
create or replace function public.delete_my_flight(p_id text) returns void
language plpgsql security definer
set search_path = public
as $$
declare u uuid := public._garud_uid();
begin
    perform public._garud_check_id(p_id);
    delete from public.flights where id = p_id and owner = u;
    if not found then perform public._garud_fail('no_flight'); end if;
end $$;

-- "Delete my account and cloud data". The caller removes their files first, through the storage API (Supabase does
-- not allow removing files by SQL); while one remains this refuses with files_left, so no file is left without an
-- owner. Then: their flight pages, their list, and the account itself.
create or replace function public.delete_my_account() returns void
language plpgsql security definer
set search_path = public
as $$
declare u uuid := public._garud_uid();
        used record;
begin
    select * into used from public._garud_cloud_used(u);
    if used.files > 0 then perform public._garud_fail('files_left'); end if;
    delete from public.flights where owner = u;
    delete from public.cloud_flights where user_id = u;
    delete from auth.users where id = u;
end $$;

-- The files: only under the caller's own user id, and only "<id>/settings.zip" or "<id>/f/<flight id>.zip".
drop policy if exists "garud cloud read own" on storage.objects;
drop policy if exists "garud cloud add own" on storage.objects;
drop policy if exists "garud cloud change own" on storage.objects;
drop policy if exists "garud cloud remove own" on storage.objects;

create policy "garud cloud read own" on storage.objects for select to authenticated
using (bucket_id = 'flights' and (storage.foldername(name))[1] = (select auth.uid())::text);

create policy "garud cloud add own" on storage.objects for insert to authenticated
with check (bucket_id = 'flights'
            and (storage.foldername(name))[1] = (select auth.uid())::text
            and name ~ '^[0-9a-f-]{36}/(settings\.zip|f/[A-Za-z0-9][A-Za-z0-9_-]{0,63}\.zip)$'
            and (select public.cloud_room()));

create policy "garud cloud change own" on storage.objects for update to authenticated
using (bucket_id = 'flights' and (storage.foldername(name))[1] = (select auth.uid())::text)
with check (bucket_id = 'flights'
            and (storage.foldername(name))[1] = (select auth.uid())::text
            and name ~ '^[0-9a-f-]{36}/(settings\.zip|f/[A-Za-z0-9][A-Za-z0-9_-]{0,63}\.zip)$');

create policy "garud cloud remove own" on storage.objects for delete to authenticated
using (bucket_id = 'flights' and (storage.foldername(name))[1] = (select auth.uid())::text);

revoke all on function
    public._garud_uid(), public._garud_check_flight_id(text), public._garud_cloud_user_max(),
    public._garud_cloud_all_max(), public._garud_cloud_used(uuid),
    public.cloud_room(), public.cloud_list(), public.cloud_put(text, bigint, int, real, int, text),
    public.cloud_remove(text), public.claim_flight(text, text), public.my_flight_pages(),
    public.delete_my_flight(text), public.delete_my_account()
from public, anon, authenticated;

grant execute on function
    public.cloud_room(), public.cloud_list(), public.cloud_put(text, bigint, int, real, int, text),
    public.cloud_remove(text), public.claim_flight(text, text), public.my_flight_pages(),
    public.delete_my_flight(text), public.delete_my_account()
to authenticated;


-- ===============================================================================================================
-- Step 25: the overdue alert ("Back by").
--
-- Before a flight the pilot sets a time to be back by. If the phone has not checked in by then plus a grace time,
-- the server tells the pilot's contact by e-mail, with the last position it has. It is the server that does it, so
-- it works with a dead phone, no signal or a pilot who cannot act. The link page shows the plan too.
--
-- The e-mail goes out through Resend (resend.com) with pg_net, and only when both are set up:
--   * extension pg_net turned on, and
--   * two secrets in Supabase Vault: `garud_mail_key` (the Resend API key) and `garud_mail_from`
--     (the sender, e.g. "Garud <alerts@paraglidingatlas.com>", on a domain verified at Resend).
-- Until then everything else works and set_due answers {"mail": false}, so the app can say so honestly.
--
-- While the newest moving position (faster than 4 m/s) is under 15 minutes old the alert waits: a pilot Garud still
-- sees flying is not missing. It never waits longer than 3 hours past the time the contact was to be told.
--
-- Abuse limits: a mail only ever goes to the address the phone gave for its own plan, with fixed wording; at most
-- 4 mails a day for one track, 4 a day to one address and 80 a day in all.
-- ===============================================================================================================

create table if not exists public.due_back (
    track_id    text primary key references public.tracks (id) on delete cascade,
    due_at      timestamptz not null,
    grace_min   int not null default 30,
    set_at      timestamptz not null default now(),
    email       text null,               -- the contact's address; goes with the row, three days after the time
    contact     text not null default '',-- the contact's name, for the greeting
    lang        text not null default 'en',
    tz_min      int not null default 0,  -- the pilot's clock against UTC, to write times as the pilot said them
    sos         text null,               -- the emergency number of the country the pilot flies in
    lat         double precision null,   -- where the plan was set: used when no live position came
    lon         double precision null,
    checked_at  timestamptz null,
    alerted_at  timestamptz null,
    mail_state  text not null default 'none', -- none, queued, sent, failed, off (not set up), limit, no_address
    mail_req    bigint null,
    mail_tries  int not null default 0
);
create index if not exists due_back_open_idx on public.due_back (due_at) where checked_at is null and alerted_at is null;

-- One row per mail sent, for the limits. The address is kept only as its SHA-256.
create table if not exists public.due_mail (
    id        bigserial primary key,
    track_id  text not null,
    to_hash   text not null,
    kind      text not null check (kind in ('overdue', 'clear')),
    t         timestamptz not null default now()
);
create index if not exists due_mail_t_idx on public.due_mail (t);

alter table public.due_back enable row level security;
alter table public.due_mail enable row level security;
revoke all on table public.due_back, public.due_mail from public;
revoke all on table public.due_back, public.due_mail from anon, authenticated;
revoke all on sequence public.due_mail_id_seq from public;
revoke all on sequence public.due_mail_id_seq from anon, authenticated;

-- The sender and key from the vault, or nulls when e-mail is not set up (no pg_net, no vault, or no secrets).
create or replace function public._garud_mail_conf(out api_key text, out sender text)
language plpgsql stable
set search_path = public
as $$
begin
    if not exists (select 1 from pg_namespace where nspname = 'net')
       or to_regclass('vault.decrypted_secrets') is null then return; end if;
    execute 'select (select decrypted_secret from vault.decrypted_secrets where name = ''garud_mail_key'' limit 1),
                    (select decrypted_secret from vault.decrypted_secrets where name = ''garud_mail_from'' limit 1)'
        into api_key, sender;
    if api_key is null or btrim(api_key) = '' or sender is null or btrim(sender) = '' then
        api_key := null; sender := null;
    end if;
end $$;

create or replace function public._garud_mail_ready() returns boolean
language plpgsql stable
set search_path = public
as $$ begin return (select c.api_key is not null from public._garud_mail_conf() c); end $$;

-- Hands one plain-text mail to Resend. Returns pg_net's request id, or null when e-mail is not set up.
create or replace function public._garud_mail(p_to text, p_subject text, p_text text) returns bigint
language plpgsql
set search_path = public
as $$
declare c record; req bigint;
begin
    select * into c from public._garud_mail_conf();
    if c.api_key is null then return null; end if;
    execute 'select net.http_post(url := $1, headers := $2, body := $3, timeout_milliseconds := 10000)'
        into req
        using 'https://api.resend.com/emails',
              jsonb_build_object('Authorization', 'Bearer ' || c.api_key, 'Content-Type', 'application/json'),
              jsonb_build_object('from', c.sender, 'to', jsonb_build_array(p_to), 'subject', p_subject, 'text', p_text);
    return req;
end $$;

-- 'ok', or 'limit' when this track, this address or the whole service has had its mails for the day.
create or replace function public._garud_mail_room(p_id text, p_to text) returns text
language plpgsql stable
set search_path = public
as $$
declare day timestamptz := now() - interval '1 day';
begin
    if (select count(*) from public.due_mail where t > day and track_id = p_id) >= 4
       or (select count(*) from public.due_mail where t > day and to_hash = public._garud_hash(lower(p_to))) >= 4
       or (select count(*) from public.due_mail where t > day) >= 80 then
        return 'limit';
    end if;
    return 'ok';
end $$;

-- A clock time as the pilot's watch shows it.
create or replace function public._garud_clock(p timestamptz, p_tz_min int) returns text
language sql immutable
set search_path = public
as $$ select to_char((p at time zone 'UTC') + make_interval(mins => coalesce(p_tz_min, 0)), 'HH24:MI') $$;

-- The words of the two mails, in the pilot's language. No pronouns: the name is repeated instead.
-- overdue.body: {0} pilot, {1} contact, {2} back-by time, {3} time now, {4} position block, {5} emergency number.
-- overdue.pos / start / nopos: {0} time, {1} age, {2} position, {3} map link, {4} track link.
-- clear.body: {0} pilot, {1} contact, {2} time of the check-in.
create or replace function public._garud_due_words(p_lang text, p_kind text, p_part text) returns text
language sql immutable
set search_path = public
as $$
select case p_kind || '.' || p_part || '.' || (case when p_lang in ('de', 'fr', 'it', 'es', 'nb') then p_lang else 'en' end)
when 'overdue.subject.en' then '{0} has not checked in after a flight'
when 'overdue.subject.de' then '{0} hat sich nach einem Flug nicht zurückgemeldet'
when 'overdue.subject.fr' then '{0} n''a pas donné de nouvelles après un vol'
when 'overdue.subject.it' then '{0} non si è fatto vivo dopo un volo'
when 'overdue.subject.es' then '{0} no ha dado señales tras un vuelo'
when 'overdue.subject.nb' then '{0} har ikke meldt seg etter en flytur'
when 'overdue.body.en' then
'Hello {1},

{0} went paragliding and set a time to be back by: {2}. It is now {3} and {0} has not checked in.

This does not have to mean an accident. Most often it is a landing in a place with no signal, or a flat battery.

{4}

What to do now:
1. Call {0}.
2. No answer? Call the people {0} flies with, if you know them.
3. If nobody can reach {0}, call the emergency services. Say "a paraglider pilot is overdue" and give them the position above.{5}

You will get a second e-mail as soon as {0} checks in.

You get this because {0} named you as emergency contact in Garud, a flight app for paraglider pilots. Times are on the pilot''s clock. Garud is an aid, not a rescue service.'
when 'overdue.body.de' then
'Hallo {1},

{0} ist Gleitschirm fliegen gegangen und wollte bis {2} zurück sein. Jetzt ist es {3} und {0} hat sich nicht zurückgemeldet.

Das muss kein Unfall sein. Meist ist es eine Landung ohne Netz oder ein leerer Akku.

{4}

Was jetzt zu tun ist:
1. {0} anrufen.
2. Keine Antwort? Die Leute anrufen, mit denen {0} fliegt, falls du sie kennst.
3. Wenn niemand {0} erreicht, den Notruf wählen. Sagen: „Ein Gleitschirmpilot ist überfällig“ und die Position oben durchgeben.{5}

Du bekommst eine zweite E-Mail, sobald {0} sich zurückmeldet.

Du bekommst diese Nachricht, weil {0} dich in Garud, einer Flug-App für Gleitschirmpiloten, als Notfallkontakt eingetragen hat. Die Zeiten sind die auf der Uhr des Piloten. Garud ist eine Hilfe, kein Rettungsdienst.'
when 'overdue.body.fr' then
'Bonjour {1},

{0} vole en parapente aujourd''hui, avec un retour prévu pour {2}. Il est {3} et {0} n''a pas donné de nouvelles.

Ce n''est pas forcément un accident. Le plus souvent, c''est un atterrissage sans réseau ou une batterie vide.

{4}

Que faire maintenant :
1. Appeler {0}.
2. Pas de réponse ? Appeler les personnes qui volent avec {0}, si vous les connaissez.
3. Si personne ne peut joindre {0}, appeler les secours. Dire « un pilote de parapente est en retard » et donner la position ci-dessus.{5}

Vous recevrez un second e-mail dès que {0} aura donné de ses nouvelles.

Vous recevez ce message parce que {0} vous a indiqué comme contact d''urgence dans Garud, une application de vol pour parapentistes. Les heures sont celles de la montre du pilote. Garud est une aide, pas un service de secours.'
when 'overdue.body.it' then
'Ciao {1},

{0} oggi vola in parapendio, con rientro previsto entro le {2}. Ora sono le {3} e da {0} non è arrivata nessuna notizia.

Non è detto che sia un incidente. Il più delle volte è un atterraggio senza campo o una batteria scarica.

{4}

Che cosa fare adesso:
1. Chiama {0}.
2. Nessuna risposta? Chiama le persone con cui vola {0}, se le conosci.
3. Se nessuno riesce a raggiungere {0}, chiama i soccorsi. Di'' «un pilota di parapendio è in ritardo» e comunica la posizione qui sopra.{5}

Riceverai una seconda e-mail appena {0} darà notizie.

Ricevi questo messaggio perché {0} ti ha indicato come contatto di emergenza in Garud, un''app di volo per piloti di parapendio. Gli orari sono quelli dell''orologio del pilota. Garud è un aiuto, non un servizio di soccorso.'
when 'overdue.body.es' then
'Hola {1}:

{0} vuela hoy en parapente, con la vuelta prevista antes de las {2}. Son las {3} y {0} no ha dado señales.

No tiene por qué ser un accidente. Lo más frecuente es un aterrizaje sin cobertura o una batería agotada.

{4}

Qué hacer ahora:
1. Llama a {0}.
2. ¿No contesta? Llama a las personas con las que vuela {0}, si las conoces.
3. Si nadie consigue hablar con {0}, llama a emergencias. Di «un piloto de parapente no ha vuelto» y dales la posición de arriba.{5}

Recibirás un segundo correo en cuanto {0} dé señales.

Recibes este mensaje porque {0} te ha puesto como contacto de emergencia en Garud, una aplicación de vuelo para pilotos de parapente. Las horas son las del reloj del piloto. Garud es una ayuda, no un servicio de rescate.'
when 'overdue.body.nb' then
'Hei {1},

{0} dro ut for å fly paraglider og skulle være tilbake innen {2}. Nå er klokka {3}, og {0} har ikke meldt seg.

Det trenger ikke være en ulykke. Oftest er det en landing uten dekning eller et tomt batteri.

{4}

Dette gjør du nå:
1. Ring {0}.
2. Ikke svar? Ring dem {0} flyr sammen med, hvis du kjenner dem.
3. Hvis ingen får tak i {0}, ring nødetatene. Si «en paragliderpilot er savnet» og gi dem posisjonen over.{5}

Du får en ny e-post så snart {0} melder seg.

Du får denne meldingen fordi {0} har ført deg opp som nødkontakt i Garud, en flyapp for paragliderpiloter. Klokkeslettene er etter pilotens klokke. Garud er et hjelpemiddel, ikke en redningstjeneste.'
when 'overdue.pos.en' then 'Last known position, at {0} ({1} ago):
{2}
Map: {3}
Track: {4}'
when 'overdue.pos.de' then 'Letzte bekannte Position, um {0} (vor {1}):
{2}
Karte: {3}
Flugweg: {4}'
when 'overdue.pos.fr' then 'Dernière position connue, à {0} (il y a {1}) :
{2}
Carte : {3}
Trace : {4}'
when 'overdue.pos.it' then 'Ultima posizione nota, alle {0} ({1} fa):
{2}
Mappa: {3}
Traccia: {4}'
when 'overdue.pos.es' then 'Última posición conocida, a las {0} (hace {1}):
{2}
Mapa: {3}
Traza: {4}'
when 'overdue.pos.nb' then 'Siste kjente posisjon, kl. {0} (for {1} siden):
{2}
Kart: {3}
Spor: {4}'
when 'overdue.start.en' then 'Garud got no position during this flight. The plan was set here, at {0}:
{2}
Map: {3}
Track: {4}'
when 'overdue.start.de' then 'Garud hat während dieses Flugs keine Position erhalten. Der Plan wurde hier gesetzt, um {0}:
{2}
Karte: {3}
Flugweg: {4}'
when 'overdue.start.fr' then 'Garud n''a reçu aucune position pendant ce vol. Le plan a été enregistré ici, à {0} :
{2}
Carte : {3}
Trace : {4}'
when 'overdue.start.it' then 'Garud non ha ricevuto nessuna posizione durante questo volo. Il piano è stato impostato qui, alle {0}:
{2}
Mappa: {3}
Traccia: {4}'
when 'overdue.start.es' then 'Garud no ha recibido ninguna posición durante este vuelo. El plan se fijó aquí, a las {0}:
{2}
Mapa: {3}
Traza: {4}'
when 'overdue.start.nb' then 'Garud fikk ingen posisjon under denne turen. Planen ble satt her, kl. {0}:
{2}
Kart: {3}
Spor: {4}'
when 'overdue.nopos.en' then 'Garud has no position for this flight.
Track: {4}'
when 'overdue.nopos.de' then 'Garud hat für diesen Flug keine Position.
Flugweg: {4}'
when 'overdue.nopos.fr' then 'Garud n''a aucune position pour ce vol.
Trace : {4}'
when 'overdue.nopos.it' then 'Garud non ha nessuna posizione per questo volo.
Traccia: {4}'
when 'overdue.nopos.es' then 'Garud no tiene ninguna posición de este vuelo.
Traza: {4}'
when 'overdue.nopos.nb' then 'Garud har ingen posisjon for denne turen.
Spor: {4}'
when 'overdue.sos.en' then ' The emergency number where {0} is flying is {1}. From another country, call your own emergency number and explain.'
when 'overdue.sos.de' then ' Die Notrufnummer dort, wo {0} fliegt, ist {1}. Aus einem anderen Land: die eigene Notrufnummer wählen und die Lage erklären.'
when 'overdue.sos.fr' then ' Le numéro d''urgence là où vole {0} est le {1}. Depuis un autre pays, appelez votre propre numéro d''urgence et expliquez.'
when 'overdue.sos.it' then ' Il numero di emergenza dove vola {0} è il {1}. Da un altro paese, chiama il tuo numero di emergenza e spiega.'
when 'overdue.sos.es' then ' El número de emergencias donde vuela {0} es el {1}. Desde otro país, llama a tu propio número de emergencias y explícalo.'
when 'overdue.sos.nb' then ' Nødnummeret der {0} flyr, er {1}. Fra et annet land: ring ditt eget nødnummer og forklar.'
when 'clear.subject.en' then '{0} has checked in'
when 'clear.subject.de' then '{0} hat sich zurückgemeldet'
when 'clear.subject.fr' then '{0} a donné de ses nouvelles'
when 'clear.subject.it' then 'Notizie da {0}: tutto a posto'
when 'clear.subject.es' then '{0} ha dado señales'
when 'clear.subject.nb' then '{0} har meldt seg'
when 'clear.body.en' then 'Hello {1},

{0} checked in with Garud at {2}. The earlier message no longer stands.

If you have already called the emergency services, call them again and tell them.'
when 'clear.body.de' then 'Hallo {1},

{0} hat sich um {2} bei Garud zurückgemeldet. Die frühere Nachricht gilt nicht mehr.

Falls du schon den Notruf gewählt hast: noch einmal anrufen und Bescheid geben.'
when 'clear.body.fr' then 'Bonjour {1},

{0} a donné de ses nouvelles à Garud à {2}. Le message précédent n''est plus valable.

Si vous avez déjà appelé les secours, rappelez-les pour les prévenir.'
when 'clear.body.it' then 'Ciao {1},

alle {2} {0} ha dato notizie a Garud. Il messaggio di prima non vale più.

Se hai già chiamato i soccorsi, richiamali e avvisali.'
when 'clear.body.es' then 'Hola {1}:

{0} ha dado señales a Garud a las {2}. El mensaje anterior ya no vale.

Si ya has llamado a emergencias, vuelve a llamar y avísales.'
when 'clear.body.nb' then 'Hei {1},

{0} meldte seg til Garud kl. {2}. Den forrige meldingen gjelder ikke lenger.

Hvis du allerede har ringt nødetatene, ring dem igjen og si fra.'
end
$$;

-- Fills {0}..{5} in a text.
create or replace function public._garud_fill(p_text text, variadic p_args text[]) returns text
language plpgsql immutable
set search_path = public
as $$
declare res text := p_text; i int;
begin
    for i in 1 .. coalesce(array_length(p_args, 1), 0) loop
        res := replace(res, '{' || (i - 1) || '}', coalesce(p_args[i], ''));
    end loop;
    return res;
end $$;

-- Sends the overdue mail (p_kind 'overdue') or the all-clear ('clear') for one plan. Returns the new mail_state.
create or replace function public._garud_due_send(p_id text, p_kind text) returns text
language plpgsql
set search_path = public
as $$
declare
    d public.due_back;
    tr public.tracks;
    p public.positions;
    who text; whom text; sos text := ''; subj text; body text; req bigint;
    link text; la text; lo text; age_min int; age text; block text;
begin
    select * into d from public.due_back where track_id = p_id;
    if not found then return 'none'; end if;
    if d.email is null then return 'no_address'; end if;
    if not public._garud_mail_ready() then return 'off'; end if;
    if public._garud_mail_room(p_id, d.email) <> 'ok' then return 'limit'; end if;
    select * into tr from public.tracks where id = p_id;
    who := coalesce(nullif(tr.name, ''), 'The pilot');
    whom := d.contact;
    link := 'https://paraglidingatlas-maker.github.io/Garud/live/#' || p_id;
    if p_kind = 'clear' then
        subj := public._garud_fill(public._garud_due_words(d.lang, 'clear', 'subject'), who);
        body := public._garud_fill(public._garud_due_words(d.lang, 'clear', 'body'), who, whom,
                                   public._garud_clock(coalesce(d.checked_at, now()), d.tz_min));
    else
        -- The newest position of this flight (not one from days before).
        select * into p from public.positions
        where track_id = p_id and t > d.set_at - interval '10 minutes' order by t desc limit 1;
        if found then
            la := to_char(p.lat, 'FM990.00000'); lo := to_char(p.lon, 'FM9990.00000');
            age_min := greatest(0, (extract(epoch from now() - p.t) / 60)::int);
            age := case when age_min >= 60 then (age_min / 60) || ' h ' || (age_min % 60) || ' min' else age_min || ' min' end;
            block := public._garud_fill(public._garud_due_words(d.lang, 'overdue', 'pos'),
                public._garud_clock(p.t, d.tz_min), age,
                la || ', ' || lo || case when p.alt is not null then ', ' || round(p.alt) || ' m' else '' end,
                'https://maps.google.com/?q=' || la || ',' || lo, link);
        elsif d.lat is not null and d.lon is not null then
            la := to_char(d.lat, 'FM990.00000'); lo := to_char(d.lon, 'FM9990.00000');
            block := public._garud_fill(public._garud_due_words(d.lang, 'overdue', 'start'),
                public._garud_clock(d.set_at, d.tz_min), '', la || ', ' || lo,
                'https://maps.google.com/?q=' || la || ',' || lo, link);
        else
            block := public._garud_fill(public._garud_due_words(d.lang, 'overdue', 'nopos'), '', '', '', '', link);
        end if;
        if d.sos is not null then
            sos := public._garud_fill(public._garud_due_words(d.lang, 'overdue', 'sos'), who, d.sos);
        end if;
        subj := public._garud_fill(public._garud_due_words(d.lang, 'overdue', 'subject'), who);
        body := public._garud_fill(public._garud_due_words(d.lang, 'overdue', 'body'), who, whom,
                                   public._garud_clock(d.due_at, d.tz_min), public._garud_clock(now(), d.tz_min), block, sos);
    end if;
    req := public._garud_mail(d.email, subj, body);
    if req is null then return 'off'; end if;
    insert into public.due_mail (track_id, to_hash, kind) values (p_id, public._garud_hash(lower(d.email)), p_kind);
    if p_kind = 'overdue' then
        update public.due_back set mail_req = req, mail_tries = mail_tries + 1 where track_id = p_id;
    end if;
    return 'queued';
end $$;

-- The plan as the link page and the phone see it, or null: {at, tell, checked, alerted, mail}.
create or replace function public._garud_due(p_id text) returns jsonb
language plpgsql stable
set search_path = public
as $$
declare d public.due_back;
begin
    select * into d from public.due_back where track_id = p_id;
    if not found then return null; end if;
    return jsonb_build_object(
        'at', public._garud_ms(d.due_at),
        'tell', public._garud_ms(d.due_at + make_interval(mins => d.grace_min)),
        'checked', public._garud_ms(d.checked_at),
        'alerted', public._garud_ms(d.alerted_at),
        'mail', d.mail_state);
end $$;

-- Phone: sets the back-by time, or moves it (a repeat is fine). p_due_ms is epoch ms, from 2 minutes to 36 hours
-- ahead. p_grace_min 15 to 120. p_email and p_sos may be null. Moving the time after the contact was told counts
-- as a check-in first: the contact gets the all-clear. Returns {mail: is e-mail set up, at, tell}.
create or replace function public.set_due(p_id text, p_token text, p_due_ms bigint, p_grace_min int, p_email text,
                                          p_contact text, p_lang text, p_tz_min int, p_sos text,
                                          p_lat double precision, p_lon double precision) returns jsonb
language plpgsql security definer
set search_path = public
as $$
declare
    d public.due_back;
    due timestamptz;
    mail text := nullif(btrim(coalesce(p_email, '')), '');
begin
    perform public._garud_track(p_id, p_token);
    if p_due_ms is null or p_due_ms < 0 or p_due_ms > 4102444800000 then perform public._garud_fail('bad_input'); end if;
    due := public._garud_ts(p_due_ms);
    if due < now() + interval '2 minutes' or due > now() + interval '36 hours' then perform public._garud_fail('bad_input'); end if;
    if p_grace_min is null or p_grace_min < 15 or p_grace_min > 120 then perform public._garud_fail('bad_input'); end if;
    if mail is not null and (length(mail) > 120 or mail !~ '^[^@[:space:],;<>"]+@[^@[:space:],;<>"]+\.[^@[:space:],;<>".]+$') then
        perform public._garud_fail('bad_input');
    end if;
    if p_lang is null or p_lang !~ '^[a-z]{2}$' then perform public._garud_fail('bad_input'); end if;
    if p_tz_min is null or p_tz_min < -840 or p_tz_min > 840 then perform public._garud_fail('bad_input'); end if;
    if p_sos is not null and p_sos !~ '^[0-9]{2,6}$' then perform public._garud_fail('bad_input'); end if;
    if (p_lat is null) <> (p_lon is null) then perform public._garud_fail('bad_input'); end if;
    if p_lat is not null and (p_lat < -90 or p_lat > 90 or p_lon < -180 or p_lon > 180) then
        perform public._garud_fail('bad_input');
    end if;

    select * into d from public.due_back where track_id = p_id;
    if found and d.alerted_at is not null and d.checked_at is null then
        update public.due_back set checked_at = now() where track_id = p_id;
        if d.mail_state in ('queued', 'sent') then perform public._garud_due_send(p_id, 'clear'); end if;
    end if;

    insert into public.due_back as b (track_id, due_at, grace_min, email, contact, lang, tz_min, sos, lat, lon)
    values (p_id, due, p_grace_min, mail, public._garud_clean_name(p_contact), p_lang, p_tz_min, p_sos, p_lat, p_lon)
    on conflict (track_id) do update set
        due_at = excluded.due_at, grace_min = excluded.grace_min, email = excluded.email, contact = excluded.contact,
        lang = excluded.lang, tz_min = excluded.tz_min, sos = excluded.sos,
        -- Moving the time keeps where and when the plan was first set, unless the old plan was already closed.
        lat = case when b.checked_at is null and b.alerted_at is null then coalesce(b.lat, excluded.lat) else excluded.lat end,
        lon = case when b.checked_at is null and b.alerted_at is null then coalesce(b.lon, excluded.lon) else excluded.lon end,
        set_at = case when b.checked_at is null and b.alerted_at is null then b.set_at else now() end,
        checked_at = null, alerted_at = null, mail_state = 'none', mail_req = null, mail_tries = 0;
    update public.tracks set last_at = now() where id = p_id;
    return jsonb_build_object('mail', public._garud_mail_ready(), 'at', p_due_ms,
                              'tell', public._garud_ms(due + make_interval(mins => p_grace_min)));
end $$;

-- Phone: "I'm down safe", or the watch is called off. Safe to repeat and with no plan. When the contact had been
-- told, the all-clear goes out. Returns {alerted: had the contact been told}.
create or replace function public.check_in(p_id text, p_token text) returns jsonb
language plpgsql security definer
set search_path = public
as $$
declare d public.due_back;
begin
    perform public._garud_track(p_id, p_token);
    select * into d from public.due_back where track_id = p_id for update;
    if not found or d.checked_at is not null then return jsonb_build_object('alerted', false); end if;
    update public.due_back set checked_at = now() where track_id = p_id;
    -- The all-clear only follows a mail that went out.
    if d.alerted_at is not null and d.mail_state in ('queued', 'sent') then perform public._garud_due_send(p_id, 'clear'); end if;
    update public.tracks set last_at = now() where id = p_id;
    return jsonb_build_object('alerted', d.alerted_at is not null);
end $$;

-- Every minute (pg_cron): finds the plans whose time has come and tells the contact; then looks at what became of
-- the mails handed over earlier and tries a failed one again, three times at most. Returns the plans found overdue.
create or replace function public._garud_due_tick() returns int
language plpgsql security definer
set search_path = public
as $$
declare
    d record;
    n int := 0;
    st text;
    code int;
    failed boolean;
    has_log boolean := to_regclass('net._http_response') is not null;
begin
    if not pg_try_advisory_xact_lock(hashtext('garud-due')) then return 0; end if;
    for d in
        select b.track_id, b.due_at, b.grace_min,
               (select max(p.t) from public.positions p
                where p.track_id = b.track_id and p.speed > 4 and p.t > b.due_at - interval '6 hours') as moved
        from public.due_back b
        where b.checked_at is null and b.alerted_at is null
          and b.due_at + make_interval(mins => b.grace_min) <= now()
        limit 200
    loop
        -- Still seen flying: wait, but never more than 3 hours past the time the contact was to be told.
        if d.moved is not null and d.moved > now() - interval '15 minutes'
           and now() < d.due_at + make_interval(mins => d.grace_min) + interval '3 hours' then
            continue;
        end if;
        update public.due_back set alerted_at = now() where track_id = d.track_id;
        st := public._garud_due_send(d.track_id, 'overdue');
        update public.due_back set mail_state = st where track_id = d.track_id;
        n := n + 1;
    end loop;

    if has_log then
        for d in
            select b.track_id, b.mail_req, b.mail_tries from public.due_back b
            where b.mail_state = 'queued' and b.mail_req is not null and b.checked_at is null
              and b.alerted_at > now() - interval '2 hours' and b.alerted_at < now() - interval '45 seconds'
            limit 50
        loop
            code := null; failed := null;
            execute 'select status_code, (timed_out is true or error_msg is not null) from net._http_response where id = $1'
                into code, failed using d.mail_req;
            if code between 200 and 299 then
                update public.due_back set mail_state = 'sent' where track_id = d.track_id;
            elsif code is not null or failed then
                if d.mail_tries >= 3 then
                    update public.due_back set mail_state = 'failed' where track_id = d.track_id;
                else
                    st := public._garud_due_send(d.track_id, 'overdue');
                    update public.due_back set mail_state = case when st = 'queued' then 'queued' else 'failed' end
                    where track_id = d.track_id;
                end if;
            end if;
        end loop;
    end if;
    return n;
end $$;

revoke all on function
    public._garud_mail_conf(), public._garud_mail_ready(), public._garud_mail(text, text, text),
    public._garud_mail_room(text, text), public._garud_clock(timestamptz, int),
    public._garud_due_words(text, text, text), public._garud_fill(text, text[]),
    public._garud_due_send(text, text), public._garud_due(text), public._garud_due_tick(),
    public.set_due(text, text, bigint, int, text, text, text, int, text, double precision, double precision),
    public.check_in(text, text)
from public, anon, authenticated;

grant execute on function
    public.set_due(text, text, bigint, int, text, text, text, int, text, double precision, double precision),
    public.check_in(text, text)
to anon;

do $$
begin
    if exists (select 1 from pg_extension where extname = 'pg_cron') then
        execute $cron$ select cron.schedule('garud-due', '* * * * *', 'select public._garud_due_tick()') $cron$;
        -- A job every minute leaves a row a minute in pg_cron's own log: keep two days of it.
        execute $cron$ select cron.schedule('garud-cron-log', '41 3 * * *',
            'delete from cron.job_run_details where end_time < now() - interval ''2 days''') $cron$;
    end if;
end $$;

-- ===============================================================================================================
-- Step 26: stranded mode. "I need help, here", sent by the phone the moment it has data again.
--
-- send_help raises an SOS alert on the track (the link page turns red) and, when e-mail is set up and the phone gave
-- an address, mails the contact the position once. It shares the day's mail limits with the overdue alert.
-- ===============================================================================================================

alter table public.due_mail drop constraint if exists due_mail_kind_check;
alter table public.due_mail add constraint due_mail_kind_check check (kind in ('overdue', 'clear', 'help'));

-- {0} pilot, {1} contact, {2} time of the position, {3} position, {4} map link, {5} track link, {6} the hourly line.
create or replace function public._garud_help_words(p_lang text, p_part text) returns text
language sql immutable
set search_path = public
as $$
select case p_part || '.' || (case when p_lang in ('de', 'fr', 'it', 'es', 'nb') then p_lang else 'en' end)
when 'subject.en' then '{0} needs help'
when 'subject.de' then '{0} braucht Hilfe'
when 'subject.fr' then '{0} a besoin d''aide'
when 'subject.it' then '{0} ha bisogno di aiuto'
when 'subject.es' then '{0} necesita ayuda'
when 'subject.nb' then '{0} trenger hjelp'
when 'body.en' then 'Hello {1},

{0} has landed out while paragliding and asks for help. This message was sent by {0}''s phone through Garud.

Position at {2}:
{3}
Map: {4}
Track: {5}
{6}
What to do now:
1. Try to call {0}.
2. Call the emergency services, say "a paraglider pilot needs help" and give them the position above.

Times are on the pilot''s clock. Garud is an aid, not a rescue service.'
when 'body.de' then 'Hallo {1},

{0} ist beim Gleitschirmfliegen außengelandet und bittet um Hilfe. Diese Nachricht kam vom Handy von {0} über Garud.

Position um {2}:
{3}
Karte: {4}
Flugweg: {5}
{6}
Was jetzt zu tun ist:
1. Versuchen, {0} anzurufen.
2. Den Notruf wählen, sagen: „Ein Gleitschirmpilot braucht Hilfe“ und die Position oben durchgeben.

Die Zeiten sind die auf der Uhr des Piloten. Garud ist eine Hilfe, kein Rettungsdienst.'
when 'body.fr' then 'Bonjour {1},

{0} s''est posé loin de tout en parapente et demande de l''aide. Ce message a été envoyé par le téléphone de {0} via Garud.

Position à {2} :
{3}
Carte : {4}
Trace : {5}
{6}
Que faire maintenant :
1. Essayer d''appeler {0}.
2. Appeler les secours, dire « un pilote de parapente a besoin d''aide » et donner la position ci-dessus.

Les heures sont celles de la montre du pilote. Garud est une aide, pas un service de secours.'
when 'body.it' then 'Ciao {1},

{0} è atterrato fuori campo in parapendio e chiede aiuto. Questo messaggio è stato inviato dal telefono di {0} tramite Garud.

Posizione alle {2}:
{3}
Mappa: {4}
Traccia: {5}
{6}
Che cosa fare adesso:
1. Prova a chiamare {0}.
2. Chiama i soccorsi, di'' «un pilota di parapendio ha bisogno di aiuto» e comunica la posizione qui sopra.

Gli orari sono quelli dell''orologio del pilota. Garud è un aiuto, non un servizio di soccorso.'
when 'body.es' then 'Hola {1}:

{0} ha aterrizado fuera de campo en parapente y pide ayuda. Este mensaje lo ha enviado el teléfono de {0} a través de Garud.

Posición a las {2}:
{3}
Mapa: {4}
Traza: {5}
{6}
Qué hacer ahora:
1. Intenta llamar a {0}.
2. Llama a emergencias, di «un piloto de parapente necesita ayuda» y dales la posición de arriba.

Las horas son las del reloj del piloto. Garud es una ayuda, no un servicio de rescate.'
when 'body.nb' then 'Hei {1},

{0} har landet ute med paraglider og ber om hjelp. Denne meldingen ble sendt fra telefonen til {0} gjennom Garud.

Posisjon kl. {2}:
{3}
Kart: {4}
Spor: {5}
{6}
Dette gjør du nå:
1. Prøv å ringe {0}.
2. Ring nødetatene, si «en paragliderpilot trenger hjelp» og gi dem posisjonen over.

Klokkeslettene er etter pilotens klokke. Garud er et hjelpemiddel, ikke en redningstjeneste.'
when 'hourly.en' then '
To save battery the phone is switched on only at every full hour, for a few minutes. Call then.
'
when 'hourly.de' then '
Um Akku zu sparen, ist das Handy nur zu jeder vollen Stunde für ein paar Minuten an. Dann anrufen.
'
when 'hourly.fr' then '
Pour économiser la batterie, le téléphone n''est allumé qu''à chaque heure pile, quelques minutes. Appelez à ce moment-là.
'
when 'hourly.it' then '
Per risparmiare batteria il telefono è acceso solo a ogni ora in punto, per qualche minuto. Chiama allora.
'
when 'hourly.es' then '
Para ahorrar batería, el teléfono solo está encendido a cada hora en punto, unos minutos. Llama entonces.
'
when 'hourly.nb' then '
For å spare batteri er telefonen bare på hver hele time, i noen minutter. Ring da.
'
end
$$;

-- Phone: "I need help, here". Raises an SOS alert (a repeat within 10 minutes returns the same one) and mails the
-- contact once for that alert. p_fix_ms is when the position was taken. Returns {alert, mail}: mail is the state of
-- the e-mail (queued, off, limit, no_address, or repeat for an alert already mailed).
create or replace function public.send_help(p_id text, p_token text, p_lat double precision, p_lon double precision,
                                            p_alt double precision, p_fix_ms bigint, p_email text, p_contact text,
                                            p_lang text, p_tz_min int, p_hourly boolean) returns jsonb
language plpgsql security definer
set search_path = public
as $$
declare
    r public.tracks;
    a bigint;
    fresh boolean := false;
    mail text := nullif(btrim(coalesce(p_email, '')), '');
    st text;
    who text; la text; lo text; req bigint;
begin
    r := public._garud_track(p_id, p_token);
    if p_lat is null or p_lon is null or p_lat < -90 or p_lat > 90 or p_lon < -180 or p_lon > 180 then perform public._garud_fail('bad_input'); end if;
    if p_alt is not null and (p_alt < -1000 or p_alt > 15000) then perform public._garud_fail('bad_input'); end if;
    if p_fix_ms is null or p_fix_ms < 0 or p_fix_ms > public._garud_ms(now() + interval '10 minutes') then perform public._garud_fail('bad_input'); end if;
    if mail is not null and (length(mail) > 120 or mail !~ '^[^@[:space:],;<>"]+@[^@[:space:],;<>"]+\.[^@[:space:],;<>".]+$') then
        perform public._garud_fail('bad_input');
    end if;
    if p_lang is null or p_lang !~ '^[a-z]{2}$' then perform public._garud_fail('bad_input'); end if;
    if p_tz_min is null or p_tz_min < -840 or p_tz_min > 840 then perform public._garud_fail('bad_input'); end if;

    select id into a from public.alerts
    where track_id = p_id and kind = 'sos' and cancelled_at is null and t > now() - interval '10 minutes'
    order by t desc limit 1;
    if a is null then
        insert into public.alerts (track_id, kind, lat, lon, alt, prev_state)
        values (p_id, 'sos', p_lat, p_lon, p_alt, r.state) returning id into a;
        update public.tracks set state = 'sos', last_at = now() where id = p_id;
        fresh := true;
    end if;

    if not fresh then st := 'repeat';
    elsif mail is null then st := 'no_address';
    elsif not public._garud_mail_ready() then st := 'off';
    elsif public._garud_mail_room(p_id, mail) <> 'ok' then st := 'limit';
    else
        who := coalesce(nullif(r.name, ''), 'The pilot');
        la := to_char(p_lat, 'FM990.00000'); lo := to_char(p_lon, 'FM9990.00000');
        req := public._garud_mail(mail,
            public._garud_fill(public._garud_help_words(p_lang, 'subject'), who),
            public._garud_fill(public._garud_help_words(p_lang, 'body'), who, public._garud_clean_name(p_contact),
                public._garud_clock(public._garud_ts(p_fix_ms), p_tz_min),
                la || ', ' || lo || case when p_alt is not null then ', ' || round(p_alt) || ' m' else '' end,
                'https://maps.google.com/?q=' || la || ',' || lo,
                'https://paraglidingatlas-maker.github.io/Garud/live/#' || p_id,
                case when p_hourly then public._garud_help_words(p_lang, 'hourly') else '' end));
        if req is null then st := 'off';
        else
            insert into public.due_mail (track_id, to_hash, kind) values (p_id, public._garud_hash(lower(mail)), 'help');
            st := 'queued';
        end if;
    end if;
    return jsonb_build_object('alert', a, 'mail', st);
end $$;

revoke all on function public._garud_help_words(text, text),
    public.send_help(text, text, double precision, double precision, double precision, bigint, text, text, text, int, boolean)
from public, anon, authenticated;
grant execute on function
    public.send_help(text, text, double precision, double precision, double precision, bigint, text, text, text, int, boolean)
to anon;


-- ===============================================================================================================
-- Step 28: the Claude connector.
--
-- A pilot who is signed in may let Claude read his flying: history, progress, one flight, sites. Nothing is read
-- unless he switches it on in the app, and there is a second switch for body data (pulse, stress).
--
-- What Claude reads is not the flight files. With the first switch on, the phone sends a small summary of each
-- flight (figures, findings, key moments, scores; at most 8000 bytes) that is kept beside the flight's row in
-- cloud_flights. Switching off removes every summary from the server at once; switching body data off strips it
-- from the summaries already here.
--
-- The connector itself is the Edge Function `claude` (backend/supabase/functions/claude). It speaks the Model
-- Context Protocol, takes the pilot's own token from Supabase Auth's OAuth 2.1 server and calls one function here,
-- claude_read, as that pilot. It can read, never write.
--
-- A token that Supabase Auth issued to an outside program (an "OAuth client", such as Claude) carries a client_id
-- claim. Such a token may call claude_read and nothing else: _garud_uid(), through which every account function
-- goes, refuses it, and so do the storage rules (see "Step 28, the lock" at the very end of this file).
--
-- New error codes: claude_off (the pilot has not switched the connector on), no_flight.
-- ===============================================================================================================

alter table public.cloud_flights add column if not exists summary jsonb null;
-- The stamp of the flight folder the summary was made from, so the phone knows which summaries are out of date.
alter table public.cloud_flights add column if not exists summary_stamp text null;

create table if not exists public.claude_access (
    user_id     uuid primary key references auth.users (id) on delete cascade,
    flights     boolean not null default false,
    body        boolean not null default false,
    -- A few facts about the pilot from the app's settings: level, wing, units, language. Never a name or address.
    profile     jsonb null,
    updated_at  timestamptz not null default now()
);
alter table public.claude_access enable row level security;
revoke all on table public.claude_access from public;
revoke all on table public.claude_access from anon, authenticated;

-- A summary or profile as it is kept: a JSON object within [p_max] bytes, with "body" taken out unless allowed.
create or replace function public._garud_claude_clean(p jsonb, p_body boolean, p_max int) returns jsonb
language plpgsql
set search_path = public
as $$ begin
    if p is null or jsonb_typeof(p) <> 'object' or octet_length(p::text) > p_max then perform public._garud_fail('bad_input'); end if;
    return case when p_body then p else p - 'body' end;
end $$;

-- The two switches, how many flights are listed and how many have a summary; with [p_stamps], each listed flight's
-- id and the stamp its summary was made from (null without one), so the phone can send what is missing.
create or replace function public.claude_state(p_stamps boolean) returns jsonb
language plpgsql security definer stable
set search_path = public
as $$
declare u uuid := public._garud_uid();
        a public.claude_access;
begin
    select * into a from public.claude_access where user_id = u;
    return jsonb_build_object(
        'flights', coalesce(a.flights, false), 'body', coalesce(a.body, false),
        'listed', (select count(*) from public.cloud_flights where user_id = u and removed_at is null),
        'have', (select count(*) from public.cloud_flights where user_id = u and removed_at is null and summary is not null),
        'stamps', case when coalesce(p_stamps, false) then coalesce((
            select jsonb_agg(jsonb_build_array(c.flight_id, c.summary_stamp) order by c.start_ms desc, c.flight_id)
            from public.cloud_flights c where c.user_id = u and c.removed_at is null), '[]'::jsonb) else null end);
end $$;

-- Sets the two switches and the pilot's profile. Off removes every summary and the profile from the server; body
-- data off strips it from what is here.
create or replace function public.claude_set(p_flights boolean, p_body boolean, p_profile jsonb) returns jsonb
language plpgsql security definer
set search_path = public
as $$
declare u uuid := public._garud_uid();
        f boolean := coalesce(p_flights, false);
        b boolean := coalesce(p_flights, false) and coalesce(p_body, false);
        prof jsonb := null;
begin
    if f and p_profile is not null then prof := public._garud_claude_clean(p_profile, b, 2000); end if;
    insert into public.claude_access (user_id, flights, body, profile) values (u, f, b, prof)
    on conflict (user_id) do update set flights = excluded.flights, body = excluded.body, profile = excluded.profile, updated_at = now();
    if not f then
        update public.cloud_flights set summary = null, summary_stamp = null where user_id = u and summary is not null;
    elsif not b then
        update public.cloud_flights set summary = summary - 'body' where user_id = u and summary ? 'body';
    end if;
    return public.claude_state(false);
end $$;

-- Keeps the summaries of up to 50 flights: [{id, stamp, summary}]. Only for flights listed in the cloud, and only
-- while the pilot has the connector switched on. Returns how many were kept.
create or replace function public.cloud_summaries(p_items jsonb) returns int
language plpgsql security definer
set search_path = public
as $$
declare u uuid := public._garud_uid();
        a public.claude_access;
        it jsonb;
        n int := 0;
        k int;
begin
    select * into a from public.claude_access where user_id = u;
    if not coalesce(a.flights, false) then perform public._garud_fail('claude_off'); end if;
    if p_items is null or jsonb_typeof(p_items) <> 'array' or jsonb_array_length(p_items) > 50 then perform public._garud_fail('bad_input'); end if;
    for it in select * from jsonb_array_elements(p_items) loop
        perform public._garud_check_flight_id(it ->> 'id');
        if (it ->> 'stamp') is null or (it ->> 'stamp') !~ '^[0-9a-f]{8,64}$' then perform public._garud_fail('bad_input'); end if;
        update public.cloud_flights
            set summary = public._garud_claude_clean(it -> 'summary', a.body, 8000), summary_stamp = it ->> 'stamp'
            where user_id = u and flight_id = it ->> 'id' and removed_at is null;
        get diagnostics k = row_count;
        n := n + k;
    end loop;
    return n;
end $$;

-- One flight as Claude sees it: the figures of the list and the summary.
create or replace function public._garud_claude_flight(c public.cloud_flights) returns jsonb
language sql stable
set search_path = public
as $$
    select jsonb_build_object('id', c.flight_id, 'start_ms', c.start_ms, 'duration_s', c.duration_s, 'distance_km', round(c.distance_km::numeric, 1))
           || coalesce(c.summary, '{}'::jsonb)
$$;

-- The day a flight was flown, as the phone wrote it (the pilot's own time), else from the start time in UTC.
create or replace function public._garud_claude_day(c public.cloud_flights) returns text
language sql stable
set search_path = public
as $$
    select case when c.summary ->> 'date' ~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}' then left(c.summary ->> 'date', 10)
                else to_char(public._garud_ts(c.start_ms) at time zone 'UTC', 'YYYY-MM-DD') end
$$;

-- What the connector reads, as the signed-in pilot. [p_what]:
--   profile   the pilot's profile, totals, how much he flew lately
--   flights   a list, newest first. Args: year, site (part of the name), from_ms, to_ms, min_km, sort
--             (date, distance or duration), limit (50, at most 200), offset
--   flight    one flight in full. Args: id
--   stats     totals grouped. Args: by (year, month or site)
--   compare   up to 5 flights in full. Args: ids
-- Only flights that have a summary are seen. claude_off until the pilot switches the connector on in the app.
create or replace function public.claude_read(p_what text, p_args jsonb) returns jsonb
language plpgsql security definer stable
set search_path = public
as $$
declare u uuid := auth.uid();
        a public.claude_access;
        args jsonb := coalesce(p_args, '{}'::jsonb);
        lim int; skip int; srt text; grp text; ids jsonb; one jsonb;
        now_ms bigint := public._garud_ms(now());
begin
    if u is null or not exists (select 1 from auth.users where id = u) then perform public._garud_fail('not_signed_in'); end if;
    select * into a from public.claude_access where user_id = u;
    if not coalesce(a.flights, false) then perform public._garud_fail('claude_off'); end if;
    if jsonb_typeof(args) <> 'object' then perform public._garud_fail('bad_input'); end if;

    if p_what = 'profile' then
        return (
            with f as (select * from public.cloud_flights c where c.user_id = u and c.removed_at is null and c.summary is not null)
            select jsonb_build_object(
                'profile', coalesce(a.profile, '{}'::jsonb),
                'body_data_shared', a.body,
                'flights', count(*),
                'hours', round(coalesce(sum(duration_s), 0) / 3600.0, 1),
                'km', round(coalesce(sum(distance_km), 0)::numeric, 0),
                'first_flight', min(public._garud_claude_day(f)),
                'last_flight', max(public._garud_claude_day(f)),
                'days_since_last_flight', case when count(*) > 0 then floor((now_ms - max(start_ms)) / 86400000.0) end,
                'last_30_days', jsonb_build_object('flights', count(*) filter (where start_ms > now_ms - 30 * 86400000::bigint),
                    'hours', round(coalesce(sum(duration_s) filter (where start_ms > now_ms - 30 * 86400000::bigint), 0) / 3600.0, 1)),
                'last_90_days', jsonb_build_object('flights', count(*) filter (where start_ms > now_ms - 90 * 86400000::bigint),
                    'hours', round(coalesce(sum(duration_s) filter (where start_ms > now_ms - 90 * 86400000::bigint), 0) / 3600.0, 1)),
                'last_365_days', jsonb_build_object('flights', count(*) filter (where start_ms > now_ms - 365 * 86400000::bigint),
                    'hours', round(coalesce(sum(duration_s) filter (where start_ms > now_ms - 365 * 86400000::bigint), 0) / 3600.0, 1)),
                'not_shared', (select count(*) from public.cloud_flights c where c.user_id = u and c.removed_at is null and c.summary is null))
            from f);

    elsif p_what = 'flights' then
        lim := least(greatest(coalesce((args ->> 'limit')::int, 50), 1), 200);
        skip := greatest(coalesce((args ->> 'offset')::int, 0), 0);
        srt := coalesce(args ->> 'sort', 'date');
        if srt not in ('date', 'distance', 'duration') then perform public._garud_fail('bad_input'); end if;
        return (
            with f as (
                select c.*, public._garud_claude_day(c) as day from public.cloud_flights c
                where c.user_id = u and c.removed_at is null and c.summary is not null
                  and (args ->> 'year' is null or left(public._garud_claude_day(c), 4) = args ->> 'year')
                  and (args ->> 'site' is null or position(lower(args ->> 'site') in lower(coalesce(c.summary ->> 'site', ''))) > 0)
                  and (args ->> 'from_ms' is null or c.start_ms >= (args ->> 'from_ms')::bigint)
                  and (args ->> 'to_ms' is null or c.start_ms <= (args ->> 'to_ms')::bigint)
                  and (args ->> 'min_km' is null or c.distance_km >= (args ->> 'min_km')::real)),
            page as (
                select * from f order by case srt when 'distance' then -f.distance_km when 'duration' then -f.duration_s else 0 end,
                                         f.start_ms desc, f.flight_id
                limit lim offset skip)
            select jsonb_build_object('total', (select count(*) from f), 'offset', skip, 'flights', coalesce((
                select jsonb_agg(jsonb_strip_nulls(jsonb_build_object(
                    'id', p.flight_id, 'date', p.day, 'duration_s', p.duration_s, 'distance_km', round(p.distance_km::numeric, 1),
                    'site', p.summary -> 'site', 'max_alt_m', p.summary -> 'max_alt_m', 'xc', p.summary -> 'xc',
                    'tandem', p.summary -> 'tandem'))
                    order by case srt when 'distance' then -p.distance_km when 'duration' then -p.duration_s else 0 end,
                             p.start_ms desc, p.flight_id)
                from page p), '[]'::jsonb)));

    elsif p_what = 'flight' then
        perform public._garud_check_flight_id(args ->> 'id');
        select public._garud_claude_flight(c) into one from public.cloud_flights c
            where c.user_id = u and c.flight_id = args ->> 'id' and c.removed_at is null and c.summary is not null;
        if one is null then perform public._garud_fail('no_flight'); end if;
        return one;

    elsif p_what = 'stats' then
        grp := coalesce(args ->> 'by', 'year');
        if grp not in ('year', 'month', 'site') then perform public._garud_fail('bad_input'); end if;
        return (
            with f as (
                select c.*, public._garud_claude_day(c) as day,
                       case grp when 'year' then left(public._garud_claude_day(c), 4)
                                    when 'month' then left(public._garud_claude_day(c), 7)
                                    else coalesce(nullif(c.summary ->> 'site', ''), '(no site)') end as k
                from public.cloud_flights c where c.user_id = u and c.removed_at is null and c.summary is not null),
            g as (
                select k, count(*) as n, sum(duration_s) as secs, sum(distance_km) as km, max(distance_km) as far,
                       max(duration_s) as long, max((summary ->> 'max_alt_m')::numeric) as high,
                       max((summary -> 'xc' ->> 'km')::numeric) as xc, min(f.day) as first, max(f.day) as last
                from f group by k)
            select jsonb_build_object('by', grp, 'groups', coalesce((
                select jsonb_agg(jsonb_strip_nulls(jsonb_build_object(grp, g.k, 'flights', g.n, 'hours', round(g.secs / 3600.0, 1),
                    'km', round(g.km::numeric, 0), 'furthest_km', round(g.far::numeric, 1), 'longest_s', g.long,
                    'highest_m', g.high, 'best_xc_km', g.xc, 'first', g.first, 'last', g.last))
                    order by case when grp = 'site' then -g.n else 0 end, g.k desc)
                from (select * from g order by case when grp = 'site' then -g.n else 0 end, g.k desc limit 200) g), '[]'::jsonb)));

    elsif p_what = 'compare' then
        ids := args -> 'ids';
        if ids is null or jsonb_typeof(ids) <> 'array' or jsonb_array_length(ids) < 1 or jsonb_array_length(ids) > 5 then
            perform public._garud_fail('bad_input');
        end if;
        return jsonb_build_object('flights', coalesce((
            select jsonb_agg(public._garud_claude_flight(c) order by c.start_ms)
            from public.cloud_flights c
            where c.user_id = u and c.removed_at is null and c.summary is not null
              and c.flight_id in (select jsonb_array_elements_text(ids))), '[]'::jsonb));
    end if;
    perform public._garud_fail('bad_input');
    return null;
exception when invalid_text_representation or numeric_value_out_of_range then
    perform public._garud_fail('bad_input');
    return null;
end $$;

revoke all on function
    public._garud_claude_clean(jsonb, boolean, int), public._garud_claude_flight(public.cloud_flights),
    public._garud_claude_day(public.cloud_flights), public.claude_state(boolean), public.claude_set(boolean, boolean, jsonb),
    public.cloud_summaries(jsonb), public.claude_read(text, jsonb)
from public, anon, authenticated;
grant execute on function
    public.claude_state(boolean), public.claude_set(boolean, boolean, jsonb), public.cloud_summaries(jsonb),
    public.claude_read(text, jsonb)
to authenticated;


-- ===============================================================================================================
-- Step 28, the lock. Apply BEFORE the OAuth 2.1 server is switched on in the dashboard.
--
-- A token issued to an outside program carries a client_id claim and is otherwise a full sign-in. These two changes
-- make such a token good for claude_read only: _garud_uid() (every account function) refuses it, and the storage
-- rules for the flight files refuse it. A phone's own token has no client_id, so nothing changes for the app.
-- ===============================================================================================================

create or replace function public._garud_uid() returns uuid
language plpgsql stable security definer
set search_path = public
as $$
declare u uuid := auth.uid();
begin
    -- Step 28: a token issued to an outside program (OAuth client) is not the pilot's own app.
    if auth.jwt() ->> 'client_id' is not null then
        perform public._garud_fail('not_signed_in');
    end if;
    -- A sign-in token outlives a deleted account by up to an hour: the account must still exist.
    if u is null or not exists (select 1 from auth.users where id = u) then perform public._garud_fail('not_signed_in'); end if;
    return u;
end $$;
revoke all on function public._garud_uid() from public, anon, authenticated;

drop policy if exists "garud cloud read own" on storage.objects;
drop policy if exists "garud cloud add own" on storage.objects;
drop policy if exists "garud cloud change own" on storage.objects;
drop policy if exists "garud cloud remove own" on storage.objects;

create policy "garud cloud read own" on storage.objects for select to authenticated
using (bucket_id = 'flights' and (storage.foldername(name))[1] = (select auth.uid())::text and (select auth.jwt() ->> 'client_id') is null);

create policy "garud cloud add own" on storage.objects for insert to authenticated
with check (bucket_id = 'flights'
            and (storage.foldername(name))[1] = (select auth.uid())::text
            and name ~ '^[0-9a-f-]{36}/(settings\.zip|f/[A-Za-z0-9][A-Za-z0-9_-]{0,63}\.zip)$'
            and (select auth.jwt() ->> 'client_id') is null
            and (select public.cloud_room()));

create policy "garud cloud change own" on storage.objects for update to authenticated
using (bucket_id = 'flights' and (storage.foldername(name))[1] = (select auth.uid())::text and (select auth.jwt() ->> 'client_id') is null)
with check (bucket_id = 'flights'
            and (storage.foldername(name))[1] = (select auth.uid())::text
            and name ~ '^[0-9a-f-]{36}/(settings\.zip|f/[A-Za-z0-9][A-Za-z0-9_-]{0,63}\.zip)$');

create policy "garud cloud remove own" on storage.objects for delete to authenticated
using (bucket_id = 'flights' and (storage.foldername(name))[1] = (select auth.uid())::text and (select auth.jwt() ->> 'client_id') is null);
