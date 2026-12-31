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
        'points', pts, 'alert', public._garud_alert(p_id)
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
