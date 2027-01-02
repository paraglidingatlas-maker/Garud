-- Tests for schema.sql on a plain PostgreSQL 16 (no Supabase needed). Run on an EMPTY scratch database only:
--
--   createdb garud_test
--   psql -v ON_ERROR_STOP=1 -d garud_test -f backend/supabase/test.sql
--
-- It creates the anon and authenticated roles if they are missing (Supabase has them), applies schema.sql twice
-- (it must be safe to run again), then calls every function as anon: good calls, wrong tokens, bad input, the
-- state rules, retention and the table lock-down. Any failed check stops the run with an error; the last line
-- printed is "ALL GARUD TESTS PASSED".

\set ON_ERROR_STOP on
\set QUIET on
\pset tuples_only on
\pset format unaligned

do $$ begin
    if not exists (select 1 from pg_roles where rolname = 'anon') then create role anon nologin; end if;
    if not exists (select 1 from pg_roles where rolname = 'authenticated') then create role authenticated nologin; end if;
end $$;
-- Like a Supabase project with automatic API grants off: nothing is open to PUBLIC, so schema.sql must grant it.
revoke usage on schema public from public;

-- Wave 8, 8.4: small stand-ins for Supabase's auth and storage schemas, enough for the account part of schema.sql.
create schema if not exists auth;
create table if not exists auth.users (id uuid primary key, email text);
create or replace function auth.uid() returns uuid language sql stable
as $$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
create schema if not exists storage;
create table if not exists storage.buckets (id text primary key, name text, public boolean, file_size_limit bigint, allowed_mime_types text[]);
create table if not exists storage.objects (id uuid primary key default gen_random_uuid(), bucket_id text references storage.buckets (id),
    name text, metadata jsonb, unique (bucket_id, name));
alter table storage.objects enable row level security;
create or replace function storage.foldername(name text) returns text[] language sql immutable
as $$ select (string_to_array(name, '/'))[1 : array_length(string_to_array(name, '/'), 1) - 1] $$;
grant usage on schema auth, storage to anon, authenticated;
-- Step 28: the whole token as Supabase's auth.jwt() gives it.
create or replace function auth.jwt() returns jsonb language sql stable
as $$ select coalesce(nullif(current_setting('request.jwt.claims', true), ''), '{}')::jsonb $$;
grant execute on function auth.uid(), auth.jwt() to anon, authenticated;
grant select, insert, update, delete on storage.objects to anon, authenticated;

-- Step 25: small stand-ins for pg_net and Supabase Vault, so the overdue mail can be followed to the door.
create schema if not exists net;
create table if not exists net.sent (id bigserial primary key, url text, headers jsonb, body jsonb);
create table if not exists net._http_response (id bigint primary key, status_code int, timed_out boolean, error_msg text);
create or replace function net.http_post(url text, body jsonb default '{}', params jsonb default '{}', headers jsonb default '{}',
    timeout_milliseconds int default 5000) returns bigint language plpgsql
as $$ declare i bigint; begin insert into net.sent (url, headers, body) values (url, headers, body) returning id into i; return i; end $$;
create schema if not exists vault;
create table if not exists vault.decrypted_secrets (name text primary key, decrypted_secret text);

\ir schema.sql
\ir schema.sql

-- expect_fail(sql, code): the statement must fail with exactly this message (code 'permission denied': any such).
create or replace function pg_temp.expect_fail(p_sql text, p_code text) returns void language plpgsql as $$
begin
    begin
        execute p_sql;
    exception when others then
        if sqlerrm <> p_code and not (p_code = 'permission denied' and sqlerrm like 'permission denied%') then
            raise exception 'expected % but got "%" from: %', p_code, sqlerrm, p_sql;
        end if;
        return;
    end;
    raise exception 'expected % but it worked: %', p_code, p_sql;
end $$;

-- A pilot's handle as get_group shows it (computed here the same way, without the private helper).
create or replace function pg_temp.handle(p_code text, p_id text) returns text language sql as $$
    select left(encode(sha256(convert_to(p_code || ':' || p_id, 'UTF8')), 'hex'), 16)
$$;

-- A point at "now plus s seconds" with a given speed: the newest point decides flying or ground after an alert.
create or replace function pg_temp.at(s int, speed real) returns jsonb language sql as $$
    select jsonb_build_object('t', (extract(epoch from now() + make_interval(secs => s)) * 1000)::bigint,
                              'lat', 0.5, 'lon', 35.5, 'speed', speed)
$$;

-- A point at "now minus s seconds", as the app sends it.
create or replace function pg_temp.pt(s int, lat double precision default 0.5, lon double precision default 35.5)
returns jsonb language sql as $$
    select jsonb_build_object('t', (extract(epoch from now() - make_interval(secs => s)) * 1000)::bigint,
                              'lat', lat, 'lon', lon, 'alt', 2100.5, 'vario', 1.2, 'speed', 9.5)
$$;

\echo 'schema applied twice'

-- ------------------------------------------------------------- lock-down: anon reaches functions only
set role anon;
select pg_temp.expect_fail('select * from public.tracks', 'permission denied for table tracks');
select pg_temp.expect_fail('select * from public.positions', 'permission denied for table positions');
select pg_temp.expect_fail('insert into public.groups(code, guide_hash) values (''ABCDEF'', ''x'')', 'permission denied for table groups');
select pg_temp.expect_fail('select * from public.alerts', 'permission denied for table alerts');
select pg_temp.expect_fail('select * from public.reports', 'permission denied for table reports'); -- Wave 5, R8
select pg_temp.expect_fail('select public._garud_hash(''x'')', 'permission denied for function _garud_hash');
select pg_temp.expect_fail('select public._garud_track(''aaaaaaaaaaa1'', ''x'')', 'permission denied for function _garud_track');
-- cleanup is for pg_cron and the owner only.
select pg_temp.expect_fail('select public.cleanup()', 'permission denied for function cleanup');
select pg_temp.expect_fail('select public._garud_cleanup(10)', 'permission denied for function _garud_cleanup');
reset role;
set role authenticated;
select pg_temp.expect_fail('select public.get_track(''aaaaaaaaaaa1'', 0)', 'permission denied');
select pg_temp.expect_fail('select * from public.tracks', 'permission denied');
reset role;
do $$ begin
    assert (select bool_and(relrowsecurity) from pg_class
            where relname in ('tracks', 'positions', 'groups', 'alerts', 'reports') and relnamespace = 'public'::regnamespace),
           'row level security must be on for every table';
    assert not exists (select 1 from pg_policies where schemaname = 'public'), 'there must be no policies';
    assert (select count(*) from pg_policies where schemaname = 'storage' and tablename = 'objects') = 4, 'four storage policies'; -- 8.4
end $$;
-- Every table: no right at all for anon or authenticated. Every public function: anon may call it, authenticated
-- and PUBLIC may not. Every helper: nobody but the owner.
do $$
declare
    t text;
    f regprocedure;
    pub text[] := array['register_track', 'push_positions', 'set_state', 'delete_track', 'get_track', 'raise_alert',
                        'cancel_alert', 'cancel_alerts', 'create_group', 'join_group', 'leave_group',
                        'set_pilot_state', 'remove_pilot', 'get_group', 'delete_group', 'report_problem',
                        'share_flight', 'get_flight', 'delete_flight', -- Wave 8, 8.1
                        'group_share_flight', 'group_unshare_flight', 'group_set_ready', 'group_my', 'group_pilot',
                        'group_flight', 'group_add_note', 'group_delete_note', 'group_sign', 'group_unsign', -- 8.3
                        'set_due', 'check_in', 'send_help']; -- steps 25 and 26
    acct text[] := array['cloud_room', 'cloud_list', 'cloud_put', 'cloud_remove', 'claim_flight', 'my_flight_pages',
                         'delete_my_flight', 'delete_my_account', -- Wave 8, 8.4: for a signed-in user only
                         'claude_state', 'claude_set', 'cloud_summaries', 'claude_read']; -- step 28
    seen int := 0;
    seen_acct int := 0;
begin
    foreach t in array array['tracks', 'positions', 'groups', 'alerts', 'reports', 'flights', 'cloud_flights',
                                  'group_flights', 'group_notes', 'group_signoffs', 'due_back', 'due_mail', 'claude_access'] loop
        assert not has_table_privilege('anon', 'public.' || t, 'SELECT,INSERT,UPDATE,DELETE,TRUNCATE,REFERENCES,TRIGGER'),
               'anon has a right on ' || t;
        assert not has_table_privilege('authenticated', 'public.' || t, 'SELECT,INSERT,UPDATE,DELETE,TRUNCATE,REFERENCES,TRIGGER'),
               'authenticated has a right on ' || t;
    end loop;
    for f in select p.oid::regprocedure from pg_proc p where p.pronamespace = 'public'::regnamespace loop
        if split_part(f::text, '(', 1) = any(pub) then
            seen := seen + 1;
            assert has_function_privilege('anon', f, 'EXECUTE'), 'anon cannot call ' || f;
            assert not has_function_privilege('authenticated', f, 'EXECUTE'), 'authenticated can call ' || f;
            assert (select prosecdef from pg_proc where oid = f), f || ' must be security definer';
        elsif split_part(f::text, '(', 1) = any(acct) then
            seen_acct := seen_acct + 1;
            assert has_function_privilege('authenticated', f, 'EXECUTE'), 'authenticated cannot call ' || f;
            assert not has_function_privilege('anon', f, 'EXECUTE'), 'anon can call ' || f;
            assert (select prosecdef from pg_proc where oid = f), f || ' must be security definer';
        else
            assert not has_function_privilege('anon', f, 'EXECUTE'), 'anon can call helper ' || f;
            assert not has_function_privilege('authenticated', f, 'EXECUTE'), 'authenticated can call helper ' || f;
        end if;
        -- No function is executable by PUBLIC.
        assert not exists (select 1 from pg_proc p, aclexplode(coalesce(p.proacl, acldefault('f', p.proowner))) a
                           where p.oid = f and a.grantee = 0 and a.privilege_type = 'EXECUTE'), 'PUBLIC can call ' || f;
    end loop;
    assert seen = array_length(pub, 1), 'expected ' || array_length(pub, 1) || ' public functions, found ' || seen;
    assert has_schema_privilege('anon', 'public', 'USAGE'), 'anon needs usage on schema public';
    assert not has_function_privilege('anon', 'public.cleanup()', 'EXECUTE'), 'anon must not call cleanup';
end $$;
\echo 'lock-down ok'

-- ------------------------------------------------------------- tracks
set role anon;
select public.register_track('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'Anna');
select public.register_track('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'Anna K');          -- rename
select pg_temp.expect_fail('select public.register_track(''aaaaaaaaaaa1'', ''tokenBBBBBBBBBBBBBBBBBBBBBBBBBBB'', ''Thief'')', 'bad_token');
select pg_temp.expect_fail('select public.register_track(''AAAA'', ''tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA'', ''x'')', 'bad_input');
select pg_temp.expect_fail('select public.register_track(''aaaaaaaaaaa2'', ''short'', ''x'')', 'bad_input');
select pg_temp.expect_fail('select public.register_track(null, ''tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA'', ''x'')', 'bad_input');
-- A long name with control characters is cleaned and cut to 40 characters.
select public.register_track('bbbbbbbbbbb2', 'tokenBBBBBBBBBBBBBBBBBBBBBBBBBBB', E'Bo\nb ' || repeat('x', 100));
-- Bidirectional override characters are removed (they could make a name read backwards).
select public.register_track('dddddddddd44', 'tokenDDDDDDDDDDDDDDDDDDDDDDDDDDD', E'\u202EDan\u2066a\u2069\u202A');
do $$ declare j jsonb; begin
    j := public.get_track('aaaaaaaaaaa1', 0);
    assert j->>'name' = 'Anna K', 'renamed';
    assert j->>'state' = 'ground', 'new track is on the ground';
    assert jsonb_array_length(j->'points') = 0, 'no points yet';
    assert j->'alert' = 'null'::jsonb, 'no alert';
    j := public.get_track('bbbbbbbbbbb2', 0);
    assert length(j->>'name') = 40 and position(E'\n' in j->>'name') = 0, 'name cleaned: ' || (j->>'name');
    j := public.get_track('dddddddddd44', 0);
    assert j->>'name' = 'Dana', 'bidi characters removed: ' || (j->>'name');
end $$;
select pg_temp.expect_fail('select public.get_track(''zzzzzzzzzzz9'', 0)', 'no_track');
select pg_temp.expect_fail('select public.get_track(''bad id'', 0)', 'bad_input');
-- A since time far in the future is refused, not an overflow; a negative one reads from the start.
select pg_temp.expect_fail('select public.get_track(''aaaaaaaaaaa1'', 9223372036854775807)', 'bad_input');
select pg_temp.expect_fail('select public.get_track(''aaaaaaaaaaa1'', 4102444800001)', 'bad_input');
do $$ begin assert jsonb_typeof(public.get_track('aaaaaaaaaaa1', -5)->'points') = 'array', 'negative since'; end $$;
\echo 'register_track and get_track ok'

-- ------------------------------------------------------------- push_positions
do $$ declare n int; j jsonb; begin
    n := public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA',
        jsonb_build_array(pg_temp.pt(90), pg_temp.pt(60), pg_temp.pt(30)), 'flying', 87);
    assert n = 3, 'three accepted, got ' || n;
end $$;
do $$ declare n int; j jsonb; pts jsonb; begin
    j := public.get_track('aaaaaaaaaaa1', 0);
    assert jsonb_array_length(j->'points') = 3, 'three points stored';
    assert j->>'state' = 'flying', 'state flying';
    assert (j->>'battery')::int = 87, 'battery kept';
    assert (j->'points'->0->>'t')::bigint < (j->'points'->2->>'t')::bigint, 'points oldest first';
    assert (j->'points'->0->>'alt')::real = 2100.5, 'alt kept';
    -- Resend the stored points and one more.
    pts := (j->'points') || jsonb_build_array(pg_temp.pt(0));
    n := public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', pts, 'flying', 85);
    assert n = 1, 'only the new point counts on a retry, got ' || n;
    -- since_ms returns only newer points.
    j := public.get_track('aaaaaaaaaaa1', (j->'points'->2->>'t')::bigint);
    assert jsonb_array_length(j->'points') = 1, 'since filter, got ' || jsonb_array_length(j->'points');
    -- Optional fields may be missing; an empty array is fine.
    n := public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA',
        jsonb_build_array(jsonb_build_object('t', (extract(epoch from now()) * 1000)::bigint + 500, 'lat', 0.6, 'lon', 35.6)), null, null);
    assert n = 1, 'bare point';
    n := public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', '[]'::jsonb, 'flying', null);
    assert n = 0, 'empty push';
    j := public.get_track('aaaaaaaaaaa1', 0);
    assert (j->>'battery')::int = 85, 'null battery keeps the last value';
end $$;
-- Wrong token, unknown track, bad input.
select pg_temp.expect_fail($q$select public.push_positions('aaaaaaaaaaa1', 'tokenBBBBBBBBBBBBBBBBBBBBBBBBBBB', '[]', 'flying', 50)$q$, 'bad_token');
select pg_temp.expect_fail($q$select public.push_positions('zzzzzzzzzzz9', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', '[]', 'flying', 50)$q$, 'no_track');
select pg_temp.expect_fail($q$select public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', '[]', 'soaring', 50)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', '[]', 'flying', 101)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', '{"t":1}', 'flying', 50)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', null, 'flying', 50)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', jsonb_build_array(pg_temp.pt(5, 91, 0)), 'flying', 50)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', jsonb_build_array(pg_temp.pt(5, 0, -181)), 'flying', 50)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', jsonb_build_array(pg_temp.pt(-700)), 'flying', 50)$q$, 'bad_input'); -- 11+ min ahead
select pg_temp.expect_fail($q$select public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', '[{"t":"soon","lat":0,"lon":0}]', 'flying', 50)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', '[{"t":1700000000000,"lat":0}]', 'flying', 50)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', '[5]', 'flying', 50)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', (select jsonb_agg(pg_temp.pt(g)) from generate_series(1, 501) g), 'flying', 50)$q$, 'bad_input');
do $$ declare n int; begin
    -- 500 is allowed (the batch size the app uses).
    n := public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA',
        (select jsonb_agg(pg_temp.pt(1000 + g)) from generate_series(1, 500) g), 'flying', 80);
    assert n = 500, '500 accepted, got ' || n;
    -- A bad call stored nothing: still 505 points.
    assert jsonb_array_length(public.get_track('aaaaaaaaaaa1', 0)->'points') = 505, 'nothing half stored';
end $$;
\echo 'push_positions ok'

-- ------------------------------------------------------------- get_track keeps the newest 2000
do $$ declare n int; j jsonb; begin
    for k in 0..4 loop
        n := public.push_positions('bbbbbbbbbbb2', 'tokenBBBBBBBBBBBBBBBBBBBBBBBBBBB',
            (select jsonb_agg(pg_temp.pt(5000 + k * 500 + g)) from generate_series(1, 500) g), 'flying', 70);
    end loop;
    j := public.get_track('bbbbbbbbbbb2', 0);
    assert jsonb_array_length(j->'points') = 2000, 'at most 2000, got ' || jsonb_array_length(j->'points');
    -- The newest point (5001 s ago) is the last one returned.
    assert (j->'points'->1999->>'t')::bigint > (extract(epoch from now() - interval '5002 seconds') * 1000)::bigint, 'newest kept';
end $$;
\echo 'get_track limit ok'

-- ------------------------------------------------------------- states
do $$ declare j jsonb; begin
    perform public.set_state('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'need_pickup');
    -- A push saying "ground" does not hide "need pickup"...
    perform public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', '[]', 'ground', 80);
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'need_pickup', 'ground keeps need_pickup';
    -- ...but a new take-off does.
    perform public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', '[]', 'flying', 80);
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'flying', 'flying replaces need_pickup';
end $$;
select pg_temp.expect_fail($q$select public.set_state('aaaaaaaaaaa1', 'tokenBBBBBBBBBBBBBBBBBBBBBBBBBBB', 'ground')$q$, 'bad_token');
select pg_temp.expect_fail($q$select public.set_state('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'lost')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.set_state('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', null)$q$, 'bad_input');
\echo 'set_state ok'

-- ------------------------------------------------------------- alerts
do $$ declare a bigint; a2 bigint; j jsonb; begin
    -- The newest point is fast and fresh: after the alert the pilot counts as flying.
    perform public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', jsonb_build_array(pg_temp.at(2, 9.5)), 'flying', 80);
    a := public.raise_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'crash', 0.51, 35.51, 1800);
    assert a > 0, 'alert id';
    -- A retry returns the same alert.
    a2 := public.raise_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'crash', 0.51, 35.51, 1800);
    assert a2 = a, 'retry gives the same alert';
    j := public.get_track('aaaaaaaaaaa1', 0);
    assert j->>'state' = 'crash', 'state crash';
    assert (j->'alert'->>'id')::bigint = a and j->'alert'->>'kind' = 'crash', 'alert shown';
    assert (j->'alert'->>'lat')::float = 0.51, 'alert position';
    -- Pushes while the alert is active do not overwrite the state.
    perform public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', '[]', 'flying', 79);
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'crash', 'push keeps crash';
    -- I'm OK: flying again (newest point fast and fresh). A second cancel is fine.
    perform public.cancel_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', a);
    perform public.cancel_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', a);
    j := public.get_track('aaaaaaaaaaa1', 0);
    assert j->>'state' = 'flying', 'cancel restores flying, got ' || (j->>'state');
    assert j->'alert' = 'null'::jsonb, 'no active alert';
    -- SOS on the ground without a position; the newest point is slow, so cancel goes back to ground.
    perform public.set_state('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'ground');
    perform public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', jsonb_build_array(pg_temp.at(3, 0.2)), 'ground', 80);
    a := public.raise_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'sos', null, null, null);
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'sos', 'state sos';
    perform public.cancel_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', a);
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'ground', 'cancel restores ground';
end $$;
-- Two alerts open: cancelling one keeps the other's state; the last one closing settles the state.
do $$ declare c bigint; o bigint; j jsonb; begin
    c := public.raise_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'crash', 0.5, 35.5, null);
    o := public.raise_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'sos', 0.5, 35.5, null);
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'sos', 'newest alert sets the state';
    perform public.cancel_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', o);
    j := public.get_track('aaaaaaaaaaa1', 0);
    assert j->>'state' = 'crash', 'the crash alert is still open, got ' || (j->>'state');
    assert (j->'alert'->>'id')::bigint = c, 'crash alert shown';
    -- The other order: the sos (raised again) stays when the crash is cancelled.
    o := public.raise_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'sos', 0.5, 35.5, null);
    perform public.cancel_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', c);
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'sos', 'sos still open';
    perform public.cancel_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', o);
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'ground', 'last alert closed: ground (newest point slow)';
end $$;
-- cancel_alerts closes everything, whatever ids the phone lost; safe with none open.
do $$ declare j jsonb; begin
    perform public.raise_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'crash', 0.5, 35.5, null);
    perform public.raise_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'sos', null, null, null);
    -- A fresh fast point: the pilot is flying again.
    perform public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', jsonb_build_array(pg_temp.at(4, 8)), 'flying', 80);
    perform public.cancel_alerts('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA');
    j := public.get_track('aaaaaaaaaaa1', 0);
    assert j->>'state' = 'flying', 'cancel_alerts settles to flying, got ' || (j->>'state');
    assert j->'alert' = 'null'::jsonb, 'no alert left open';
    perform public.cancel_alerts('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA');
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'flying', 'with none open nothing changes';
    -- A crash state with no alert at all (stuck) is cleared too.
    perform public.set_state('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'crash');
    perform public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', jsonb_build_array(pg_temp.at(5, 0)), 'ground', 80);
    perform public.cancel_alerts('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA');
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'ground', 'stuck crash cleared';
    -- It does not touch a state the pilot set after landing.
    perform public.set_state('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'need_pickup');
    perform public.cancel_alerts('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA');
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'need_pickup', 'need_pickup kept';
    perform public.set_state('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'ground');
end $$;
select pg_temp.expect_fail($q$select public.cancel_alerts('aaaaaaaaaaa1', 'tokenBBBBBBBBBBBBBBBBBBBBBBBBBBB')$q$, 'bad_token');
select pg_temp.expect_fail($q$select public.cancel_alerts('zzzzzzzzzzz9', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA')$q$, 'no_track');
select pg_temp.expect_fail($q$select public.raise_alert('aaaaaaaaaaa1', 'tokenBBBBBBBBBBBBBBBBBBBBBBBBBBB', 'crash', 0, 0, 0)$q$, 'bad_token');
select pg_temp.expect_fail($q$select public.raise_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'fire', 0, 0, 0)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.raise_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'crash', 95, 0, 0)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.raise_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'crash', 1, null, 0)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.cancel_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 987654321)$q$, 'no_alert');
-- Someone else's alert cannot be cancelled with your own token.
do $$ declare a bigint; begin
    a := public.raise_alert('bbbbbbbbbbb2', 'tokenBBBBBBBBBBBBBBBBBBBBBBBBBBB', 'sos', 1, 1, null);
    perform pg_temp.expect_fail(format($q$select public.cancel_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', %s)$q$, a), 'no_alert');
    perform pg_temp.expect_fail(format($q$select public.cancel_alert('bbbbbbbbbbb2', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', %s)$q$, a), 'bad_token');
end $$;
\echo 'alerts ok'

-- ------------------------------------------------------------- groups
select public.create_group('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', 'Kerio Valley, Jan 2027');
select pg_temp.expect_fail($q$select public.create_group('KENYA2', 'guideHHHHHHHHHHHHHHHHHHHHHHHHHHH', 'Again')$q$, 'code_taken');
select pg_temp.expect_fail($q$select public.create_group('KENYA0', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', 'Zero')$q$, 'bad_input');   -- 0 not allowed
select pg_temp.expect_fail($q$select public.create_group('kenya2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', 'Lower')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.create_group('KENYA3', 'short', 'x')$q$, 'bad_input');
do $$ declare j jsonb; g jsonb; begin
    j := public.join_group('KENYA2', 'aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA');
    assert j->>'name' = 'Kerio Valley, Jan 2027', 'join returns the name';
    j := public.join_group('KENYA2', 'bbbbbbbbbbb2', 'tokenBBBBBBBBBBBBBBBBBBBBBBBBBBB');
    g := public.get_group('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG');
    assert g->>'name' = 'Kerio Valley, Jan 2027', 'group name';
    assert jsonb_array_length(g->'pilots') = 2, 'two pilots';
    -- The guide sees a handle per pilot, never the track id (the pilot's private share link).
    assert not exists (select 1 from jsonb_array_elements(g->'pilots') p
                       where p->>'id' in ('aaaaaaaaaaa1', 'bbbbbbbbbbb2') or p::text like '%aaaaaaaaaaa1%'
                          or p::text like '%bbbbbbbbbbb2%'), 'no track id in get_group';
    assert (select bool_and(p->>'id' ~ '^[0-9a-f]{16}$') from jsonb_array_elements(g->'pilots') p), 'handles are 16 hex';
    assert (select count(*) from jsonb_array_elements(g->'pilots') p where p->>'id' = pg_temp.handle('KENYA2', 'aaaaaaaaaaa1')
            and p->>'lat' is not null and p->>'state' = 'ground' and p->'alert' = 'null'::jsonb) = 1, 'pilot A with last position';
    assert (select count(*) from jsonb_array_elements(g->'pilots') p where p->>'id' = pg_temp.handle('KENYA2', 'bbbbbbbbbbb2')
            and p->'alert'->>'kind' = 'sos') = 1, 'pilot B with active sos';
    assert (select bool_and((p->>'joined_at')::bigint > (extract(epoch from now() - interval '1 minute') * 1000)::bigint)
            from jsonb_array_elements(g->'pilots') p), 'joined_at for every pilot';
    -- Joining the same group again keeps the first joined_at.
    perform public.join_group('KENYA2', 'aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA');
    -- Guide marks A picked up, by handle; a track id is not accepted.
    perform public.set_pilot_state('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', pg_temp.handle('KENYA2', 'aaaaaaaaaaa1'), 'picked_up');
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'picked_up', 'guide set picked_up';
    perform pg_temp.expect_fail($q$select public.set_pilot_state('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', 'aaaaaaaaaaa1', 'ground')$q$, 'bad_input');
    -- A handle from another group does not reach this one.
    perform pg_temp.expect_fail(format($q$select public.set_pilot_state('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', %L, 'ground')$q$,
        pg_temp.handle('OTHER2', 'aaaaaaaaaaa1')), 'not_in_group');
    -- A leaves; the guide no longer sees A and cannot set A's state.
    perform public.leave_group('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA');
    g := public.get_group('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG');
    assert jsonb_array_length(g->'pilots') = 1, 'one pilot after leaving';
    perform pg_temp.expect_fail(format($q$select public.set_pilot_state('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', %L, 'ground')$q$,
        pg_temp.handle('KENYA2', 'aaaaaaaaaaa1')), 'not_in_group');
    -- The guide removes D (joined by mistake).
    perform public.join_group('KENYA2', 'dddddddddd44', 'tokenDDDDDDDDDDDDDDDDDDDDDDDDDDD');
    assert jsonb_array_length(public.get_group('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG')->'pilots') = 2, 'D joined';
    perform pg_temp.expect_fail(format($q$select public.remove_pilot('KENYA2', 'guideHHHHHHHHHHHHHHHHHHHHHHHHHHH', %L)$q$,
        pg_temp.handle('KENYA2', 'dddddddddd44')), 'bad_token');
    perform pg_temp.expect_fail($q$select public.remove_pilot('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', 'dddddddddd44')$q$, 'bad_input');
    perform public.remove_pilot('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', pg_temp.handle('KENYA2', 'dddddddddd44'));
    g := public.get_group('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG');
    assert jsonb_array_length(g->'pilots') = 1, 'D removed';
    perform pg_temp.expect_fail(format($q$select public.remove_pilot('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', %L)$q$,
        pg_temp.handle('KENYA2', 'dddddddddd44')), 'not_in_group');
end $$;
select pg_temp.expect_fail($q$select public.join_group('ZZZZ22', 'aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA')$q$, 'no_group');
select pg_temp.expect_fail($q$select public.join_group('KENYA2', 'aaaaaaaaaaa1', 'tokenBBBBBBBBBBBBBBBBBBBBBBBBBBB')$q$, 'bad_token');
select pg_temp.expect_fail($q$select public.get_group('KENYA2', 'guideHHHHHHHHHHHHHHHHHHHHHHHHHHH')$q$, 'bad_token');
select pg_temp.expect_fail($q$select public.get_group('ZZZZ22', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG')$q$, 'no_group');
select pg_temp.expect_fail(format($q$select public.set_pilot_state('KENYA2', 'guideHHHHHHHHHHHHHHHHHHHHHHHHHHH', %L, 'picked_up')$q$, pg_temp.handle('KENYA2', 'bbbbbbbbbbb2')), 'bad_token');
select pg_temp.expect_fail(format($q$select public.set_pilot_state('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', %L, 'gone')$q$, pg_temp.handle('KENYA2', 'bbbbbbbbbbb2')), 'bad_input');
select pg_temp.expect_fail($q$select public.delete_group('KENYA2', 'guideHHHHHHHHHHHHHHHHHHHHHHHHHHH')$q$, 'bad_token');
select pg_temp.expect_fail($q$select public.leave_group('aaaaaaaaaaa1', 'tokenBBBBBBBBBBBBBBBBBBBBBBBBBBB')$q$, 'bad_token');
do $$ begin
    perform public.delete_group('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG');
    perform pg_temp.expect_fail($q$select public.get_group('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG')$q$, 'no_group');
    -- Pilot B is still there, just with no group.
    assert public.get_track('bbbbbbbbbbb2', 0)->>'name' like 'Bo b%', 'pilot kept after the group ends';
end $$;
\echo 'groups ok'

-- ------------------------------------------------------------- retention
reset role;
do $$ declare n int; begin
    -- Age some of A's points and an alert past three days, and B and a group past the idle limit.
    update public.positions set t = t - interval '4 days' where track_id = 'aaaaaaaaaaa1' and t < now() - interval '1000 seconds';
    perform public.create_group('STALE2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', 'Old');
    update public.groups set last_at = now() - interval '15 days' where code = 'STALE2';
    insert into public.tracks (id, token_hash, name, last_at) values ('cccccccccc33', 'x', 'Idle', now() - interval '15 days');
    insert into public.positions (track_id, t, lat, lon) values ('bbbbbbbbbbb2', now() - interval '5 days', 1, 1);
    update public.alerts set t = now() - interval '4 days' where track_id = 'bbbbbbbbbbb2';
    -- B is in sos; once its alert ages out, cleanup sets B back to ground. D is stuck in crash with no alert.
    assert (select state from public.tracks where id = 'bbbbbbbbbbb2') = 'sos', 'B in sos before cleanup';
    update public.tracks set state = 'crash' where id = 'dddddddddd44';
end $$;
set role anon;
do $$ declare n int; before int; begin
    -- A push removes that track's own old points.
    n := public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', '[]', 'flying', 60);
    -- Left: the 505 recent ones minus those aged, i.e. the 5 newest of the first pushes and the 4 alert-test points.
    assert jsonb_array_length(public.get_track('aaaaaaaaaaa1', 0)->'points') = 9, 'old points of A removed, left '
        || jsonb_array_length(public.get_track('aaaaaaaaaaa1', 0)->'points');
    -- A point already older than three days is not stored.
    n := public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', jsonb_build_array(pg_temp.pt(4 * 86400)), 'flying', 60);
    assert n = 0, 'old point refused quietly';
end $$;
-- cleanup() does the rest (as the owner: pg_cron or the SQL editor).
reset role;
select public.cleanup();
set role anon;
do $$ begin
    perform pg_temp.expect_fail($q$select public.get_track('cccccccccc33', 0)$q$, 'no_track');
    perform pg_temp.expect_fail($q$select public.get_group('STALE2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG')$q$, 'no_group');
    assert public.get_track('bbbbbbbbbbb2', 0)->'alert' = 'null'::jsonb, 'old alert removed';
    assert public.get_track('bbbbbbbbbbb2', 0)->>'state' = 'ground', 'sos with no open alert set back to ground';
    assert public.get_track('dddddddddd44', 0)->>'state' = 'ground', 'stuck crash set back to ground';
end $$;
reset role;
-- Small batches: a limit of 1 removes one old row of each kind at a time.
do $$ begin
    insert into public.positions (track_id, t, lat, lon)
    select 'bbbbbbbbbbb2', now() - interval '5 days' - make_interval(secs => g), 1, 1 from generate_series(1, 3) g;
    perform public._garud_cleanup(1);
    assert (select count(*) from public.positions where t < now() - interval '3 days') = 2, 'one old row removed';
    perform public._garud_cleanup(1000);
end $$;
reset role;
do $$ begin
    assert not exists (select 1 from public.positions where t < now() - interval '3 days'), 'no position older than 3 days';
end $$;
\echo 'retention ok'

-- ------------------------------------------------------------- stop sharing
set role anon;
select pg_temp.expect_fail($q$select public.delete_track('aaaaaaaaaaa1', 'tokenBBBBBBBBBBBBBBBBBBBBBBBBBBB')$q$, 'bad_token');
select public.delete_track('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA');
select pg_temp.expect_fail($q$select public.get_track('aaaaaaaaaaa1', 0)$q$, 'no_track');
select pg_temp.expect_fail($q$select public.delete_track('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA')$q$, 'no_track');
-- The id can be registered again (by anyone: the old link is dead).
select public.register_track('aaaaaaaaaaa1', 'tokenCCCCCCCCCCCCCCCCCCCCCCCCCCC', 'New');
reset role;
do $$ begin
    assert not exists (select 1 from public.positions where track_id = 'aaaaaaaaaaa1'), 'positions went with the track';
    assert not exists (select 1 from public.alerts where track_id = 'aaaaaaaaaaa1'), 'alerts went with the track';
    assert (select token_hash from public.tracks where id = 'aaaaaaaaaaa1') = encode(sha256('tokenCCCCCCCCCCCCCCCCCCCCCCCCCCC'::bytea), 'hex'),
           'only the SHA-256 of the token is stored';
end $$;
\echo 'delete_track ok'

-- ------------------------------------------------------------- abuse limits
reset role;
insert into public.tracks (id, token_hash, name)
select 'cap' || lpad(g::text, 9, '0'), 'x', 'cap' from generate_series(1, 300) g;
insert into public.groups (code, guide_hash, name)
select 'CAP' || substr('ABCDEFGHJKLMNPQRSTUVWXYZ', 1 + g / 24, 1) || substr('ABCDEFGHJKLMNPQRSTUVWXYZ', 1 + g % 24, 1) || 'Z', 'x', 'cap'
from generate_series(0, 49) g;
set role anon;
select pg_temp.expect_fail($q$select public.register_track('eeeeeeeeeee5', 'tokenEEEEEEEEEEEEEEEEEEEEEEEEEEE', 'Eve')$q$, 'busy');
-- Renaming your own track is never limited.
select public.register_track('bbbbbbbbbbb2', 'tokenBBBBBBBBBBBBBBBBBBBBBBBBBBB', 'Bob');
select pg_temp.expect_fail($q$select public.create_group('NEWGR2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', 'New')$q$, 'busy');
select pg_temp.expect_fail($q$select public.create_group('CAPAAZ', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', 'Taken')$q$, 'code_taken');
reset role;
-- Older than an hour no longer counts.
update public.tracks set created_at = now() - interval '2 hours' where id like 'cap%';
update public.groups set created_at = now() - interval '2 hours' where code like 'CAP%';
set role anon;
select public.register_track('eeeeeeeeeee5', 'tokenEEEEEEEEEEEEEEEEEEEEEEEEEEE', 'Eve');
select public.create_group('NEWGR2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', 'New');
reset role;
delete from public.tracks where id like 'cap%' or id = 'eeeeeeeeeee5';
delete from public.groups where code like 'CAP%' or code = 'NEWGR2';
\echo 'abuse limits ok'

-- ------------------------------------------------------------- Wave 5, R8: crash reports and feedback
set role anon;
select public.report_problem('install0001aa', 'crash', '0.1.40', '14 (API 34)', 'samsung SM-G991B', 'java.lang.IllegalStateException: boom');
select public.report_problem('install0001aa', 'feedback', '0.1.40', '14 (API 34)', 'samsung SM-G991B', 'The map is great');
-- Missing app, os and device are stored as blank.
select public.report_problem('install0002bb', 'feedback', null, null, null, 'Hello');
select pg_temp.expect_fail($q$select public.report_problem('short', 'crash', '', '', '', 'x')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.report_problem(null, 'crash', '', '', '', 'x')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.report_problem('bad id with spaces', 'crash', '', '', '', 'x')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.report_problem('install0001aa', 'spam', '', '', '', 'x')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.report_problem('install0001aa', 'crash', '', '', '', '   ')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.report_problem('install0001aa', 'crash', '', '', '', repeat('x', 20001))$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.report_problem('install0001aa', 'crash', repeat('1', 41), '', '', 'x')$q$, 'bad_input');
select public.report_problem('install0001aa', 'crash', '', '', '', repeat('x', 20000));
reset role;
do $$ begin
    assert (select count(*) from public.reports where install = 'install0001aa') = 3, 'three reports stored';
    assert (select app || '|' || os || '|' || device from public.reports where install = 'install0002bb') = '||', 'blanks stored';
    assert (select length(body) from public.reports where install = 'install0001aa' order by id desc limit 1) = 20000, 'full text kept';
end $$;
-- At most 10 an hour from one install; another install is not held back.
set role anon;
select public.report_problem('install0001aa', 'crash', '', '', '', 'n' || g) from generate_series(4, 10) g;
select pg_temp.expect_fail($q$select public.report_problem('install0001aa', 'crash', '', '', '', 'eleven')$q$, 'busy');
select public.report_problem('install0002bb', 'crash', '', '', '', 'other install');
reset role;
update public.reports set created_at = now() - interval '2 hours' where install = 'install0001aa';
set role anon;
select public.report_problem('install0001aa', 'crash', '', '', '', 'an hour later');
reset role;
-- At most 1000 an hour across the service.
insert into public.reports (install, kind, body) select 'flood' || g, 'crash', 'x' from generate_series(1, 1000) g;
set role anon;
select pg_temp.expect_fail($q$select public.report_problem('install0003cc', 'crash', '', '', '', 'x')$q$, 'busy');
reset role;
delete from public.reports where install like 'flood%';
-- At most 5000 a day across the service.
insert into public.reports (install, kind, body, created_at)
    select 'flood' || g, 'crash', 'x', now() - interval '3 hours' from generate_series(1, 5000) g;
set role anon;
select pg_temp.expect_fail($q$select public.report_problem('install0003cc', 'crash', '', '', '', 'x')$q$, 'busy');
reset role;
update public.reports set created_at = now() - interval '25 hours' where install like 'flood%';
set role anon;
select public.report_problem('install0003cc', 'crash', '', '', '', 'a day later');
reset role;
delete from public.reports where install like 'flood%';
-- None while the table holds 50 000 rows or more, however old.
insert into public.reports (install, kind, body, created_at)
    select 'flood' || g, 'crash', 'x', now() - interval '30 days' from generate_series(1, 50000 - (select count(*) from public.reports)) g;
set role anon;
select pg_temp.expect_fail($q$select public.report_problem('install0003cc', 'crash', '', '', '', 'full')$q$, 'busy');
reset role;
delete from public.reports where id = (select min(id) from public.reports where install like 'flood%');
set role anon;
select public.report_problem('install0003cc', 'crash', '', '', '', 'one place free');
reset role;
delete from public.reports where install like 'flood%';
-- Kept 90 days.
update public.reports set created_at = now() - interval '91 days' where install = 'install0002bb';
update public.reports set created_at = now() - interval '89 days' where install = 'install0003cc';
select public.cleanup();
do $$ begin
    assert not exists (select 1 from public.reports where install = 'install0002bb'), 'old reports removed';
    assert exists (select 1 from public.reports where install = 'install0001aa'), 'recent reports kept';
    assert (select count(*) from public.reports where install = 'install0003cc') = 2, 'reports of 89 days kept';
end $$;
delete from public.reports;
\echo 'reports ok'

-- ------------------------------------------------------------- Wave 8, 8.1: the flight page on the web
set role anon;
select pg_temp.expect_fail('select * from public.flights', 'permission denied for table flights');
select pg_temp.expect_fail('select public._garud_flight_keep()', 'permission denied for function _garud_flight_keep');
select public.share_flight('flight000001', repeat('t', 32),
    '{"ver":1,"name":"  Aninder\u202E  ","site":"Kerio View","lat":[0.5,0.51,0.52],"lon":[35.5,35.51,35.52],"alt":[2100,2150,2200],"s":[10,50,-1]}'::jsonb);
do $$ declare j jsonb := public.get_flight('flight000001'); begin
    assert j ->> 'name' = 'Aninder', 'name cleaned: ' || (j ->> 'name');
    assert j ->> 'site' = 'Kerio View', 'site kept';
    assert jsonb_array_length(j -> 'lat') = 3, 'points kept';
    assert (j ->> 'until')::bigint > (j ->> 'shared_at')::bigint, 'until after shared';
end $$;
-- The right token replaces it; a wrong one does not.
select public.share_flight('flight000001', repeat('t', 32), '{"name":"","site":"Bir","lat":[1,2],"lon":[3,4]}'::jsonb);
do $$ begin assert public.get_flight('flight000001') ->> 'site' = 'Bir', 'replaced'; end $$;
select pg_temp.expect_fail($q$select public.share_flight('flight000001', repeat('x', 32), '{"lat":[1,2],"lon":[3,4]}'::jsonb)$q$, 'bad_token');
select pg_temp.expect_fail($q$select public.delete_flight('flight000001', repeat('x', 32))$q$, 'bad_token');
-- Bad input.
select pg_temp.expect_fail($q$select public.share_flight('BAD', repeat('t', 32), '{"lat":[1,2],"lon":[3,4]}'::jsonb)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.share_flight('flight000002', 'short', '{"lat":[1,2],"lon":[3,4]}'::jsonb)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.share_flight('flight000002', repeat('t', 32), null)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.share_flight('flight000002', repeat('t', 32), '[1,2]'::jsonb)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.share_flight('flight000002', repeat('t', 32), '{"lat":[1,2]}'::jsonb)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.share_flight('flight000002', repeat('t', 32), '{"lat":[1],"lon":[3]}'::jsonb)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.share_flight('flight000002', repeat('t', 32), '{"lat":[1,2],"lon":[3]}'::jsonb)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.share_flight('flight000002', repeat('t', 32), '{"lat":[1,91],"lon":[3,4]}'::jsonb)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.share_flight('flight000002', repeat('t', 32), '{"lat":[1,"x"],"lon":[3,4]}'::jsonb)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.share_flight('flight000002', repeat('t', 32), '{"lat":[1,null],"lon":[3,4]}'::jsonb)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.share_flight('flight000002', repeat('t', 32), '{"lat":[1,2],"lon":[3,4],"alt":[5]}'::jsonb)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.share_flight('flight000002', repeat('t', 32), '{"lat":[1,2],"lon":[3,4],"s":7}'::jsonb)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.share_flight('flight000002', repeat('t', 32),
    jsonb_build_object('lat', '[1,2]'::jsonb, 'lon', '[3,4]'::jsonb, 'pad', repeat('x', 200000)))$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.share_flight('flight000002', repeat('t', 32),
    jsonb_build_object('lat', (select jsonb_agg(1) from generate_series(1, 1501)), 'lon', (select jsonb_agg(1) from generate_series(1, 1501))))$q$, 'bad_input');
select public.share_flight('flight000002', repeat('t', 32),
    jsonb_build_object('lat', (select jsonb_agg(1) from generate_series(1, 1500)), 'lon', (select jsonb_agg(1) from generate_series(1, 1500))));
select pg_temp.expect_fail($q$select public.get_flight('flight000009')$q$, 'no_flight');
select pg_temp.expect_fail($q$select public.get_flight('nope')$q$, 'bad_input');
reset role;
-- At most 200 new an hour; replacing your own is never held back.
insert into public.flights (id, token_hash, body) select 'flood' || lpad(g::text, 7, '0'), 'x', '{}' from generate_series(1, 198) g;
set role anon;
select pg_temp.expect_fail($q$select public.share_flight('flight000003', repeat('t', 32), '{"lat":[1,2],"lon":[3,4]}'::jsonb)$q$, 'busy');
select public.share_flight('flight000001', repeat('t', 32), '{"site":"Again","lat":[1,2],"lon":[3,4]}'::jsonb);
reset role;
update public.flights set created_at = now() - interval '2 hours' where id like 'flood%';
set role anon;
select public.share_flight('flight000003', repeat('t', 32), '{"lat":[1,2],"lon":[3,4]}'::jsonb);
reset role;
-- At most 5000 in all.
insert into public.flights (id, token_hash, body, created_at)
    select 'fill' || lpad(g::text, 8, '0'), 'x', '{}', now() - interval '30 days' from generate_series(1, 5000 - (select count(*) from public.flights)) g;
set role anon;
select pg_temp.expect_fail($q$select public.share_flight('flight000004', repeat('t', 32), '{"lat":[1,2],"lon":[3,4]}'::jsonb)$q$, 'busy');
reset role;
delete from public.flights where id like 'fill%' or id like 'flood%';
-- Removed by the pilot.
set role anon;
select public.delete_flight('flight000003', repeat('t', 32));
select pg_temp.expect_fail($q$select public.get_flight('flight000003')$q$, 'no_flight');
select pg_temp.expect_fail($q$select public.delete_flight('flight000003', repeat('t', 32))$q$, 'no_flight');
reset role;
-- Kept 12 months from the last share.
update public.flights set shared_at = now() - interval '366 days', created_at = now() - interval '400 days' where id = 'flight000001';
update public.flights set shared_at = now() - interval '364 days', created_at = now() - interval '400 days' where id = 'flight000002';
select public.cleanup();
do $$ begin
    assert not exists (select 1 from public.flights where id = 'flight000001'), 'old flight removed';
    assert exists (select 1 from public.flights where id = 'flight000002'), 'flight of 364 days kept';
end $$;
-- Sharing again starts the 12 months again.
update public.flights set shared_at = now() - interval '300 days' where id = 'flight000002';
set role anon;
select public.share_flight('flight000002', repeat('t', 32), '{"lat":[1,2],"lon":[3,4]}'::jsonb);
reset role;
do $$ begin assert (select shared_at > now() - interval '1 minute' from public.flights where id = 'flight000002'), 'renewed'; end $$;
delete from public.flights;
\echo 'flight pages ok'

-- ------------------------------------------------------------- Wave 8, 8.4: accounts and the logbook in the cloud
insert into auth.users (id, email) values
    ('11111111-1111-1111-1111-111111111111', 'a@example.com'), ('22222222-2222-2222-2222-222222222222', 'b@example.com');
-- Not signed in: anon may not call them at all; authenticated with no user id is told so.
set role anon;
select pg_temp.expect_fail('select public.cloud_list()', 'permission denied');
select pg_temp.expect_fail('select public.delete_my_account()', 'permission denied');
select pg_temp.expect_fail('select * from public.cloud_flights', 'permission denied for table cloud_flights');
reset role;
set role authenticated;
select pg_temp.expect_fail('select public.cloud_list()', 'not_signed_in');
select pg_temp.expect_fail('select public.delete_my_account()', 'not_signed_in');
select pg_temp.expect_fail('select * from public.cloud_flights', 'permission denied for table cloud_flights');
select pg_temp.expect_fail('select public._garud_uid()', 'permission denied for function _garud_uid');
select pg_temp.expect_fail($q$select public._garud_cloud_used('11111111-1111-1111-1111-111111111111')$q$, 'permission denied for function _garud_cloud_used');
do $$ begin assert public.cloud_room() = false, 'no room without a user'; end $$;

-- User A.
set request.jwt.claim.sub = '11111111-1111-1111-1111-111111111111';
do $$ declare j jsonb := public.cloud_list(); begin
    assert j -> 'flights' = '[]'::jsonb and (j ->> 'bytes')::bigint = 0 and (j ->> 'max_bytes')::bigint = 104857600, 'empty list';
    assert public.cloud_room(), 'room at the start';
end $$;
-- Files: only under the own id, only the two forms of name.
insert into storage.objects (bucket_id, name, metadata) values
    ('flights', '11111111-1111-1111-1111-111111111111/f/20261231-101500.zip', '{"size": 400000}'),
    ('flights', '11111111-1111-1111-1111-111111111111/settings.zip', '{"size": 9000}');
select pg_temp.expect_fail($q$insert into storage.objects (bucket_id, name) values ('flights', '22222222-2222-2222-2222-222222222222/f/x.zip')$q$,
    'new row violates row-level security policy for table "objects"');
select pg_temp.expect_fail($q$insert into storage.objects (bucket_id, name) values ('flights', '11111111-1111-1111-1111-111111111111/other.zip')$q$,
    'new row violates row-level security policy for table "objects"');
select pg_temp.expect_fail($q$insert into storage.objects (bucket_id, name) values ('flights', '11111111-1111-1111-1111-111111111111/f/a/b.zip')$q$,
    'new row violates row-level security policy for table "objects"');
select pg_temp.expect_fail($q$insert into storage.objects (bucket_id, name) values ('flights', '11111111-1111-1111-1111-111111111111/f/x.exe')$q$,
    'new row violates row-level security policy for table "objects"');
select pg_temp.expect_fail($q$insert into storage.objects (bucket_id, name) values ('other', '11111111-1111-1111-1111-111111111111/f/x.zip')$q$,
    'new row violates row-level security policy for table "objects"');
-- Listing a flight needs its file.
select pg_temp.expect_fail($q$select public.cloud_put('20270101-090000', 1, 1, 1, 1, 'abcdef0123')$q$, 'no_file');
select public.cloud_put('20261231-101500', 1798712100000, 5400, 23.4, 400000, 'abcdef0123');
select pg_temp.expect_fail($q$select public.cloud_put('bad id', 1, 1, 1, 1, 'abcdef0123')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.cloud_put('20261231-101500', -1, 1, 1, 1, 'abcdef0123')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.cloud_put('20261231-101500', 1, 1, 1, 0, 'abcdef0123')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.cloud_put('20261231-101500', 1, 1, 1, 27000000, 'abcdef0123')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.cloud_put('20261231-101500', 1, 1, 'NaN', 1, 'abcdef0123')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.cloud_put('20261231-101500', 1, 1, 1, 1, 'NOT HEX')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.cloud_put('20261231-101500', 1, 1, 1, 1, null)$q$, 'bad_input');
do $$ declare j jsonb := public.cloud_list(); begin
    assert jsonb_array_length(j -> 'flights') = 1, 'one flight';
    assert j #>> '{flights,0,id}' = '20261231-101500' and (j #>> '{flights,0,dur}')::int = 5400
       and j #>> '{flights,0,stamp}' = 'abcdef0123' and (j #>> '{flights,0,removed}')::boolean = false, 'listed as sent';
    assert (j ->> 'bytes')::bigint = 409000, 'bytes are the real file sizes, not what the phone said';
end $$;

-- User B sees nothing of A's, and cannot touch A's files.
set request.jwt.claim.sub = '22222222-2222-2222-2222-222222222222';
do $$ declare n int; begin
    assert public.cloud_list() -> 'flights' = '[]'::jsonb, 'B sees none of A';
    assert (select count(*) from storage.objects) = 0, 'B reads none of A''s files';
    update storage.objects set name = '22222222-2222-2222-2222-222222222222/f/stolen.zip';
    get diagnostics n = row_count; assert n = 0, 'B changes none';
    delete from storage.objects; get diagnostics n = row_count; assert n = 0, 'B removes none';
end $$;
select pg_temp.expect_fail($q$select public.cloud_put('20261231-101500', 1, 1, 1, 1, 'abcdef0123')$q$, 'no_file');
select public.cloud_remove('20261231-101500'); -- B's own mark, nothing of A's
set request.jwt.claim.sub = '11111111-1111-1111-1111-111111111111';
do $$ begin
    assert (public.cloud_list() #>> '{flights,0,removed}')::boolean = false, 'A''s flight untouched by B';
    assert (select count(*) from storage.objects) = 2, 'A still has two files';
end $$;
-- A may not move a file out of its folder or to an odd name.
select pg_temp.expect_fail($q$update storage.objects set name = '22222222-2222-2222-2222-222222222222/settings.zip' where name like '%settings.zip'$q$,
    'new row violates row-level security policy for table "objects"');
select pg_temp.expect_fail($q$update storage.objects set name = '11111111-1111-1111-1111-111111111111/x.txt' where name like '%settings.zip'$q$,
    'new row violates row-level security policy for table "objects"');

-- Removing: marked, stays marked, and uploading it again lists it again.
select public.cloud_remove('20261231-101500');
select public.cloud_remove('20261231-101500');
select public.cloud_remove('never-uploaded');
do $$ declare j jsonb := public.cloud_list(); begin
    assert jsonb_array_length(j -> 'flights') = 2, 'two rows';
    assert not exists (select 1 from jsonb_array_elements(j -> 'flights') f where not (f ->> 'removed')::boolean), 'both removed';
end $$;
select public.cloud_put('20261231-101500', 1798712100000, 5400, 23.4, 400000, 'ffff0000');
do $$ begin
    assert exists (select 1 from jsonb_array_elements(public.cloud_list() -> 'flights') f
                   where f ->> 'id' = '20261231-101500' and not (f ->> 'removed')::boolean and f ->> 'stamp' = 'ffff0000'), 'listed again';
end $$;
reset role;

-- Room: 100 MB a user (ending 25 MB before it), 800 MB in all.
update storage.objects set metadata = '{"size": 78000000}' where name like '%settings.zip';
set role authenticated;
do $$ begin assert public.cloud_room(), 'room at 78 MB'; end $$;
reset role;
update storage.objects set metadata = '{"size": 79000000}' where name like '%settings.zip';
set role authenticated;
do $$ begin assert not public.cloud_room(), 'A is full'; end $$;
select pg_temp.expect_fail($q$insert into storage.objects (bucket_id, name) values ('flights', '11111111-1111-1111-1111-111111111111/f/more.zip')$q$,
    'new row violates row-level security policy for table "objects"');
set request.jwt.claim.sub = '22222222-2222-2222-2222-222222222222';
do $$ begin assert public.cloud_room(), 'B still has room'; end $$;
reset role;
update storage.objects set metadata = '{"size": 838860800}' where name like '%settings.zip';
set role authenticated;
do $$ begin assert not public.cloud_room(), 'the bucket is full for everyone'; end $$;
reset role;
update storage.objects set metadata = '{"size": 9000}' where name like '%settings.zip';

-- Flight pages and the account.
set role anon;
select public.share_flight('page00000001', repeat('p', 32), '{"site":"Kerio","date":"31 Dec 2026","lat":[1,2],"lon":[3,4]}'::jsonb);
select public.share_flight('page00000002', repeat('q', 32), '{"site":"Bir","lat":[1,2],"lon":[3,4]}'::jsonb);
select pg_temp.expect_fail($q$select public.claim_flight('page00000001', repeat('p', 32))$q$, 'permission denied');
reset role;
set role authenticated;
set request.jwt.claim.sub = '11111111-1111-1111-1111-111111111111';
select pg_temp.expect_fail($q$select public.claim_flight('page00000001', repeat('x', 32))$q$, 'bad_token');
select pg_temp.expect_fail($q$select public.claim_flight('page00000009', repeat('p', 32))$q$, 'no_flight');
select public.claim_flight('page00000001', repeat('p', 32));
do $$ declare j jsonb := public.my_flight_pages(); begin
    assert jsonb_array_length(j) = 1 and j #>> '{0,id}' = 'page00000001' and j #>> '{0,site}' = 'Kerio'
       and (j #>> '{0,until}')::bigint > (j #>> '{0,shared_at}')::bigint, 'A''s page listed';
end $$;
set request.jwt.claim.sub = '22222222-2222-2222-2222-222222222222';
do $$ begin assert public.my_flight_pages() = '[]'::jsonb, 'B has no pages'; end $$;
-- B, on the same phone (it has the token), does not take A's page.
select public.claim_flight('page00000001', repeat('p', 32));
do $$ begin assert public.my_flight_pages() = '[]'::jsonb, 'A''s page stays A''s'; end $$;
select pg_temp.expect_fail($q$select public.delete_my_flight('page00000001')$q$, 'no_flight');
select public.claim_flight('page00000002', repeat('q', 32));
select public.delete_my_flight('page00000002');
select pg_temp.expect_fail($q$select public.delete_my_flight('page00000002')$q$, 'no_flight');
reset role;
-- The page still works for readers, and its phone can still update it; the account stays tied.
set role anon;
do $$ begin assert public.get_flight('page00000001') ->> 'site' = 'Kerio', 'page readable'; end $$;
select public.share_flight('page00000001', repeat('p', 32), '{"site":"Kerio 2","lat":[1,2],"lon":[3,4]}'::jsonb);
reset role;
do $$ begin assert (select owner from public.flights where id = 'page00000001') = '11111111-1111-1111-1111-111111111111', 'still A''s'; end $$;

-- Deleting the account: refused while a file remains; then pages, list and user go, and B is untouched.
set role authenticated;
set request.jwt.claim.sub = '11111111-1111-1111-1111-111111111111';
select pg_temp.expect_fail('select public.delete_my_account()', 'files_left');
delete from storage.objects;
select public.delete_my_account();
-- The token of a deleted account is worth nothing: no list, no room, so no upload.
select pg_temp.expect_fail('select public.cloud_list()', 'not_signed_in');
do $$ begin assert not public.cloud_room(), 'no room for a deleted account'; end $$;
select pg_temp.expect_fail($q$insert into storage.objects (bucket_id, name) values ('flights', '11111111-1111-1111-1111-111111111111/f/late.zip')$q$,
    'new row violates row-level security policy for table "objects"');
reset role;
do $$ begin
    assert not exists (select 1 from auth.users where id = '11111111-1111-1111-1111-111111111111'), 'A is gone';
    assert not exists (select 1 from public.cloud_flights where user_id = '11111111-1111-1111-1111-111111111111'), 'A''s list is gone';
    assert not exists (select 1 from public.flights where id = 'page00000001'), 'A''s page is gone';
    assert exists (select 1 from auth.users where id = '22222222-2222-2222-2222-222222222222'), 'B is still there';
    assert (select count(*) from public.cloud_flights where user_id = '22222222-2222-2222-2222-222222222222') = 1, 'B''s mark is still there';
end $$;
-- A user removed by the owner (dashboard): the list and pages follow.
delete from auth.users where id = '22222222-2222-2222-2222-222222222222';
do $$ begin assert not exists (select 1 from public.cloud_flights), 'list follows the user'; end $$;
reset request.jwt.claim.sub;
\echo 'accounts and cloud ok'

-- ------------------------------------------------------------- Wave 8, 8.3: the guide and school dashboard
set role anon;
select pg_temp.expect_fail('select * from public.group_flights', 'permission denied for table group_flights');
select pg_temp.expect_fail('select * from public.group_notes', 'permission denied for table group_notes');
select pg_temp.expect_fail('select * from public.group_signoffs', 'permission denied for table group_signoffs');
select pg_temp.expect_fail($q$select public._garud_forget_pilot('schoolpilot1')$q$, 'permission denied for function _garud_forget_pilot');
select public.create_group('SCHLAA', repeat('g', 32), 'School A');
select public.create_group('SCHLBB', repeat('h', 32), 'School B');
select public.register_track('schoolpilot1', repeat('p', 32), 'Asha');
select public.register_track('schoolpilot2', repeat('q', 32), 'Ben');
-- Not in a group yet: nothing to share with.
select pg_temp.expect_fail($q$select public.group_share_flight('schoolpilot1', repeat('p', 32), '20270119-101500', '{"lat":[1,2],"lon":[3,4]}'::jsonb)$q$, 'not_in_group');
do $$ begin assert public.group_my('schoolpilot1', repeat('p', 32)) = '{"code": null}'::jsonb, 'no group: empty answer'; end $$;
select public.join_group('SCHLAA', 'schoolpilot1', repeat('p', 32));
select public.join_group('SCHLAA', 'schoolpilot2', repeat('q', 32));
select public.group_share_flight('schoolpilot1', repeat('p', 32), '20270119-101500',
    '{"name":"Asha","site":"Kerio View","date":"19 Jan 2027","start":1800000000000,"dur":3600,"dist":12.5,"maxAlt":2900,"maxClimb":3.1,"lat":[0.5,0.51,0.52],"lon":[35.5,35.51,35.52],"alt":[2100,2150,2200],"s":[10,50,-1]}'::jsonb);
select public.group_share_flight('schoolpilot1', repeat('p', 32), '20270120-090000',
    '{"site":"Kerio View","start":1800086400000,"dur":1200,"lat":[0.5,0.51],"lon":[35.5,35.51]}'::jsonb);
-- Sharing the same flight again replaces it.
select public.group_share_flight('schoolpilot1', repeat('p', 32), '20270120-090000',
    '{"site":"Kerio View","start":1800086400000,"dur":1300,"lat":[0.5,0.51],"lon":[35.5,35.51]}'::jsonb);
select pg_temp.expect_fail($q$select public.group_share_flight('schoolpilot1', repeat('x', 32), 'f1', '{"lat":[1,2],"lon":[3,4]}'::jsonb)$q$, 'bad_token');
select pg_temp.expect_fail($q$select public.group_share_flight('schoolpilot1', repeat('p', 32), 'bad id!', '{"lat":[1,2],"lon":[3,4]}'::jsonb)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.group_share_flight('schoolpilot1', repeat('p', 32), 'f1', '{"lat":[1,2],"lon":[3]}'::jsonb)$q$, 'bad_input');
-- Readiness: shared, then seen by the guide.
select public.group_set_ready('schoolpilot1', repeat('p', 32), '{"score":72,"word":"Usual","focus":"Short on sleep: keep the first flight simple."}'::jsonb);
select pg_temp.expect_fail($q$select public.group_set_ready('schoolpilot1', repeat('p', 32), '{"score":140}'::jsonb)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.group_set_ready('schoolpilot1', repeat('p', 32), '{"score":"x"}'::jsonb)$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.group_set_ready('schoolpilot1', repeat('p', 32), '[1]'::jsonb)$q$, 'bad_input');
do $$
declare g jsonb := public.get_group('SCHLAA', repeat('g', 32));
        a jsonb; b jsonb; pl jsonb; fl jsonb; fid bigint; n1 bigint; n2 bigint; mine jsonb;
        h1 text := pg_temp.handle('SCHLAA', 'schoolpilot1');
        h2 text := pg_temp.handle('SCHLAA', 'schoolpilot2');
begin
    select x into a from jsonb_array_elements(g -> 'pilots') x where x ->> 'name' = 'Asha';
    select x into b from jsonb_array_elements(g -> 'pilots') x where x ->> 'name' = 'Ben';
    assert (a ->> 'flights')::int = 2, 'two flights shown: ' || a::text;
    assert (a -> 'ready' ->> 'score')::int = 72 and a ->> 'ready_at' is not null, 'readiness seen';
    assert (b ->> 'flights')::int = 0 and b -> 'ready' = 'null'::jsonb, 'Ben shared nothing';
    pl := public.group_pilot('SCHLAA', repeat('g', 32), h1);
    assert jsonb_array_length(pl -> 'flights') = 2, 'list of two';
    assert pl -> 'flights' -> 0 ->> 'fid' = '20270120-090000', 'newest first';
    assert (pl -> 'flights' -> 0 ->> 'dur')::int = 1300, 'replaced, not doubled';
    assert (pl -> 'flights' -> 1 ->> 'pulse')::boolean and not (pl -> 'flights' -> 0 ->> 'pulse')::boolean, 'pulse flag';
    assert not (pl -> 'flights' -> 0) ? 'lat', 'the list carries no track';
    fid := (pl -> 'flights' -> 1 ->> 'id')::bigint;
    fl := public.group_flight('SCHLAA', repeat('g', 32), fid);
    assert jsonb_array_length(fl -> 'lat') = 3 and fl ->> 'pilot' = h1 and fl -> 'notes' = '[]'::jsonb, 'flight with track';
    n1 := public.group_add_note('SCHLAA', repeat('g', 32), fid, 1250, E'  Good entry to the thermal\u202E  ');
    n2 := public.group_add_note('SCHLAA', repeat('g', 32), fid, null, 'Nice flight overall.');
    fl := public.group_flight('SCHLAA', repeat('g', 32), fid);
    assert jsonb_array_length(fl -> 'notes') = 2 and fl -> 'notes' -> 0 ->> 'text' = 'Good entry to the thermal'
           and (fl -> 'notes' -> 0 ->> 't')::int = 1250 and fl -> 'notes' -> 1 -> 't' = 'null'::jsonb, 'notes kept and cleaned';
    perform public.group_sign('SCHLAA', repeat('g', 32), h1, 'big_ears', 'Clean, held 20 s', 'Aninder');
    perform public.group_sign('SCHLAA', repeat('g', 32), h1, 'big_ears', 'Clean, held 30 s', 'Aninder');
    perform public.group_sign('SCHLAA', repeat('g', 32), h1, 'top_landing', '', 'Aninder');
    mine := public.group_my('schoolpilot1', repeat('p', 32));
    assert mine ->> 'code' = 'SCHLAA' and jsonb_array_length(mine -> 'flights') = 2, 'pilot sees own flights';
    assert (select jsonb_array_length(x -> 'notes') from jsonb_array_elements(mine -> 'flights') x where x ->> 'fid' = '20270119-101500') = 2, 'pilot sees the comments';
    assert jsonb_array_length(mine -> 'signoffs') = 2, 'two sign-offs';
    assert (select x ->> 'note' from jsonb_array_elements(mine -> 'signoffs') x where x ->> 'skill' = 'big_ears') = 'Clean, held 30 s', 'note replaced';
    assert (select x ->> 'by' from jsonb_array_elements(mine -> 'signoffs') x where x ->> 'skill' = 'big_ears') = 'Aninder', 'signed by';
    -- Ben sees nothing of Asha's.
    mine := public.group_my('schoolpilot2', repeat('q', 32));
    assert mine -> 'flights' = '[]'::jsonb and mine -> 'signoffs' = '[]'::jsonb, 'another pilot sees nothing';
    -- Another guide cannot reach this group's flight, notes or pilots.
    begin perform public.group_flight('SCHLBB', repeat('h', 32), fid); raise exception 'other guide read a flight';
    exception when others then if sqlerrm <> 'no_flight' then raise; end if; end;
    begin perform public.group_add_note('SCHLBB', repeat('h', 32), fid, 1, 'x'); raise exception 'other guide wrote a note';
    exception when others then if sqlerrm <> 'no_flight' then raise; end if; end;
    begin perform public.group_pilot('SCHLBB', repeat('h', 32), h1); raise exception 'other guide read a pilot';
    exception when others then if sqlerrm <> 'not_in_group' then raise; end if; end;
    begin perform public.group_sign('SCHLBB', repeat('h', 32), h1, 'soaring', '', 'X'); raise exception 'other guide signed';
    exception when others then if sqlerrm <> 'not_in_group' then raise; end if; end;
    perform public.group_delete_note('SCHLBB', repeat('h', 32), n1); -- no error, and no effect
    assert (select count(*) from jsonb_array_elements(public.group_flight('SCHLAA', repeat('g', 32), fid) -> 'notes')) = 2, 'other guide deleted nothing';
    begin perform public.group_flight('SCHLAA', repeat('x', 32), fid); raise exception 'wrong guide token worked';
    exception when others then if sqlerrm <> 'bad_token' then raise; end if; end;
    -- Bad input.
    begin perform public.group_add_note('SCHLAA', repeat('g', 32), fid, 5, '   '); raise exception 'empty note';
    exception when others then if sqlerrm <> 'bad_input' then raise; end if; end;
    begin perform public.group_add_note('SCHLAA', repeat('g', 32), fid, -5, 'x'); raise exception 'negative time';
    exception when others then if sqlerrm <> 'bad_input' then raise; end if; end;
    begin perform public.group_sign('SCHLAA', repeat('g', 32), h1, 'Big Ears', '', 'X'); raise exception 'bad skill';
    exception when others then if sqlerrm <> 'bad_input' then raise; end if; end;
    assert length(public.group_flight('SCHLAA', repeat('g', 32), fid) -> 'notes' -> 0 ->> 'text') <= 500, 'note length';
    -- The guide takes things back.
    perform public.group_delete_note('SCHLAA', repeat('g', 32), n2);
    perform public.group_delete_note('SCHLAA', repeat('g', 32), n2);
    perform public.group_unsign('SCHLAA', repeat('g', 32), h1, 'top_landing');
    mine := public.group_my('schoolpilot1', repeat('p', 32));
    assert jsonb_array_length(mine -> 'signoffs') = 1, 'one sign-off left';
    assert (select jsonb_array_length(x -> 'notes') from jsonb_array_elements(mine -> 'flights') x where x ->> 'fid' = '20270119-101500') = 1, 'one comment left';
    -- At most 40 comments a flight.
    for i in 1..39 loop perform public.group_add_note('SCHLAA', repeat('g', 32), fid, i, 'n' || i); end loop;
    begin perform public.group_add_note('SCHLAA', repeat('g', 32), fid, 1, 'too many'); raise exception 'more than 40 notes';
    exception when others then if sqlerrm <> 'full' then raise; end if; end;
end $$;
-- The pilot takes one flight back: its comments go with it.
select public.group_unshare_flight('schoolpilot1', repeat('p', 32), '20270119-101500');
reset role;
do $$ begin
    assert (select count(*) from public.group_flights where track_id = 'schoolpilot1') = 1, 'one flight left';
    assert (select count(*) from public.group_notes) = 0, 'comments went with the flight';
end $$;
-- At most 40 flights a pilot.
insert into public.group_flights (group_code, track_id, fid, body)
    select 'SCHLAA', 'schoolpilot1', 'fill' || g, '{}' from generate_series(1, 39) g;
set role anon;
select pg_temp.expect_fail($q$select public.group_share_flight('schoolpilot1', repeat('p', 32), 'onemore', '{"lat":[1,2],"lon":[3,4]}'::jsonb)$q$, 'full');
select public.group_share_flight('schoolpilot1', repeat('p', 32), 'fill1', '{"lat":[1,2],"lon":[3,4]}'::jsonb); -- replacing is fine
-- Readiness taken back.
select public.group_set_ready('schoolpilot1', repeat('p', 32), null);
do $$ declare a jsonb; begin
    select x into a from jsonb_array_elements(public.get_group('SCHLAA', repeat('g', 32)) -> 'pilots') x where x ->> 'name' = 'Asha';
    assert a -> 'ready' = 'null'::jsonb, 'readiness taken back';
end $$;
-- Leaving takes everything back; so does joining another group, and being removed by the guide.
select public.group_set_ready('schoolpilot1', repeat('p', 32), '{"score":50}'::jsonb);
select public.leave_group('schoolpilot1', repeat('p', 32));
reset role;
do $$ begin
    assert not exists (select 1 from public.group_flights where track_id = 'schoolpilot1'), 'flights gone on leave';
    assert not exists (select 1 from public.group_signoffs where track_id = 'schoolpilot1'), 'sign-offs gone on leave';
    assert (select ready is null from public.tracks where id = 'schoolpilot1'), 'readiness gone on leave';
end $$;
set role anon;
select public.group_share_flight('schoolpilot2', repeat('q', 32), 'b1', '{"lat":[1,2],"lon":[3,4]}'::jsonb);
select public.group_sign('SCHLAA', repeat('g', 32), pg_temp.handle('SCHLAA', 'schoolpilot2'), 'soaring', '', 'G');
select public.join_group('SCHLBB', 'schoolpilot2', repeat('q', 32));
do $$ begin
    assert public.group_my('schoolpilot2', repeat('q', 32)) = '{"code":"SCHLBB","flights":[],"signoffs":[]}'::jsonb, 'nothing follows to a new group';
end $$;
select public.group_share_flight('schoolpilot2', repeat('q', 32), 'b2', '{"lat":[1,2],"lon":[3,4]}'::jsonb);
select public.remove_pilot('SCHLBB', repeat('h', 32), pg_temp.handle('SCHLBB', 'schoolpilot2'));
reset role;
do $$ begin assert not exists (select 1 from public.group_flights where track_id = 'schoolpilot2'), 'flights gone when removed'; end $$;
-- Ending the group removes what was shared with it.
set role anon;
select public.join_group('SCHLBB', 'schoolpilot2', repeat('q', 32));
select public.group_share_flight('schoolpilot2', repeat('q', 32), 'b3', '{"lat":[1,2],"lon":[3,4]}'::jsonb);
select public.group_set_ready('schoolpilot2', repeat('q', 32), '{"score":80}'::jsonb);
select public.delete_group('SCHLBB', repeat('h', 32));
reset role;
do $$ begin
    assert not exists (select 1 from public.group_flights where group_code = 'SCHLBB'), 'flights gone with the group';
    assert (select ready is null and group_code is null from public.tracks where id = 'schoolpilot2'), 'readiness gone with the group';
end $$;
delete from public.tracks where id in ('schoolpilot1', 'schoolpilot2');
delete from public.groups where code = 'SCHLAA';
\echo 'guide and school dashboard ok'

-- ------------------------------------------------------------- step 25: the overdue alert
create function pg_temp.ms(p interval) returns bigint language sql as $$ select (extract(epoch from now() + p) * 1000)::bigint $$;
select public.register_track('duepilot0001', repeat('d', 32), 'Paul');
set role anon;
do $$
declare r jsonb; ok boolean;
begin
    -- No e-mail set up yet: the plan is taken and the answer says so.
    r := public.set_due('duepilot0001', repeat('d', 32), pg_temp.ms('3 hours'), 30,
                        'anna@example.org', 'Anna', 'en', 60, '112', 46.68512, 7.8632);
    assert (r->>'mail')::boolean = false, 'mail not set up';
    assert (public.get_track('duepilot0001', 0)->'due'->>'at') is not null, 'the link shows the plan';
    assert (public.get_track('duepilot0001', 0)->'due'->>'alerted') is null, 'not alerted';
    -- Bad input and the wrong token.
    foreach r in array array[
        jsonb_build_object('due', pg_temp.ms('1 minute'), 'g', 30, 'm', 'a@b.cd', 'l', 'en', 'tz', 0, 's', '112'),
        jsonb_build_object('due', pg_temp.ms('40 hours'), 'g', 30, 'm', 'a@b.cd', 'l', 'en', 'tz', 0, 's', '112'),
        jsonb_build_object('due', pg_temp.ms('1 hour'), 'g', 5, 'm', 'a@b.cd', 'l', 'en', 'tz', 0, 's', '112'),
        jsonb_build_object('due', pg_temp.ms('1 hour'), 'g', 30, 'm', 'not an address', 'l', 'en', 'tz', 0, 's', '112'),
        jsonb_build_object('due', pg_temp.ms('1 hour'), 'g', 30, 'm', 'a@b.cd, c@d.ef', 'l', 'en', 'tz', 0, 's', '112'),
        jsonb_build_object('due', pg_temp.ms('1 hour'), 'g', 30, 'm', 'a@b.cd', 'l', 'EN', 'tz', 0, 's', '112'),
        jsonb_build_object('due', pg_temp.ms('1 hour'), 'g', 30, 'm', 'a@b.cd', 'l', 'en', 'tz', 900, 's', '112'),
        jsonb_build_object('due', pg_temp.ms('1 hour'), 'g', 30, 'm', 'a@b.cd', 'l', 'en', 'tz', 0, 's', '+41 1414')]
    loop
        ok := false;
        begin
            perform public.set_due('duepilot0001', repeat('d', 32), (r->>'due')::bigint, (r->>'g')::int, r->>'m', 'Anna',
                                   r->>'l', (r->>'tz')::int, r->>'s', null, null);
        exception when others then ok := sqlerrm = 'bad_input'; end;
        assert ok, 'set_due must refuse ' || r::text;
    end loop;
    ok := false;
    begin perform public.check_in('duepilot0001', repeat('x', 32)); exception when others then ok := sqlerrm = 'bad_token'; end;
    assert ok, 'check_in needs the token';
    ok := false;
    begin perform public._garud_due_tick(); exception when others then ok := true; end;
    assert ok, 'the tick is not for the public key';
    ok := false;
    begin perform 1 from public.due_back; exception when others then ok := true; end;
    assert ok, 'the table is closed';
end $$;
reset role;

-- Not yet time: nothing happens. Time passed, nobody checked in: alerted, and with no mail set up the state says off.
do $$ begin
    assert public._garud_due_tick() = 0, 'not yet due';
    update public.due_back set due_at = now() - interval '31 minutes' where track_id = 'duepilot0001';
    assert public._garud_due_tick() = 1, 'overdue found';
    assert (select mail_state = 'off' and alerted_at is not null from public.due_back where track_id = 'duepilot0001'), 'off without a key';
    assert public._garud_due_tick() = 0, 'told once only';
    assert not exists (select 1 from net.sent), 'nothing sent without a key';
end $$;

-- With the key in the vault: the mail goes to the contact, with the position the plan was set at.
insert into vault.decrypted_secrets values ('garud_mail_key', 're_test'), ('garud_mail_from', 'Garud <alerts@example.org>');
set role anon;
do $$
declare r jsonb;
begin
    r := public.set_due('duepilot0001', repeat('d', 32), pg_temp.ms('3 hours'), 30,
                        'Anna@Example.org', 'Anna', 'de', 60, '1414', 46.68512, 7.8632);
    assert (r->>'mail')::boolean, 'mail set up';
end $$;
reset role;
do $$
declare m jsonb; t text;
begin
    assert (select alerted_at is null and checked_at is null from public.due_back where track_id = 'duepilot0001'), 'a new plan is open again';
    assert not exists (select 1 from net.sent), 'no all-clear when no mail had gone';
    update public.due_back set due_at = now() - interval '31 minutes' where track_id = 'duepilot0001';
    assert public._garud_due_tick() = 1, 'overdue found';
    select body into m from net.sent order by id desc limit 1;
    t := m->>'text';
    assert m->'to' = '["Anna@Example.org"]'::jsonb and m->>'from' = 'Garud <alerts@example.org>', 'to and from';
    assert m->>'subject' = 'Paul hat sich nach einem Flug nicht zurückgemeldet', 'subject in German: ' || (m->>'subject');
    assert t like 'Hallo Anna,%' and t like '%46.68512, 7.86320%' and t like '%maps.google.com/?q=46.68512,7.86320%'
       and t like '%live/#duepilot0001%' and t like '%ist 1414.%' and t not like '%{%', 'the mail: ' || t;
    assert (select headers->>'Authorization' = 'Bearer re_test' from net.sent order by id desc limit 1), 'the key goes in the header';
    assert (select mail_state = 'queued' and mail_tries = 1 from public.due_back where track_id = 'duepilot0001'), 'queued';
    -- The provider answered 200: sent.
    update public.due_back set alerted_at = now() - interval '1 minute' where track_id = 'duepilot0001';
    insert into net._http_response (id, status_code) select mail_req, 200 from public.due_back where track_id = 'duepilot0001';
    perform public._garud_due_tick();
    assert (select mail_state = 'sent' from public.due_back where track_id = 'duepilot0001'), 'sent';
    assert (public.get_track('duepilot0001', 0)->'due'->>'mail') = 'sent', 'the link says sent';
end $$;

-- The pilot checks in after the contact was told: the all-clear goes out, once.
set role anon;
do $$ begin
    assert (public.check_in('duepilot0001', repeat('d', 32))->>'alerted')::boolean, 'was alerted';
    assert not (public.check_in('duepilot0001', repeat('d', 32))->>'alerted')::boolean, 'a repeat does nothing';
end $$;
reset role;
do $$
declare m jsonb;
begin
    assert (select count(*) = 2 from net.sent), 'overdue and all-clear';
    select body into m from net.sent order by id desc limit 1;
    assert m->>'subject' = 'Paul hat sich zurückgemeldet' and (m->>'text') like 'Hallo Anna,%' and (m->>'text') not like '%{%', 'all-clear';
end $$;

-- Still seen flying at the time: the alert waits; when the positions stop it goes out with the last one.
set role anon;
select public.set_due('duepilot0001', repeat('d', 32), pg_temp.ms('1 hour'), 15, 'anna@example.org', 'Anna', 'en', -300, null, null, null);
select public.push_positions('duepilot0001', repeat('d', 32),
    jsonb_build_array(jsonb_build_object('t', pg_temp.ms('-2 minutes'), 'lat', 0.5, 'lon', 35.5, 'alt', 2210, 'vario', 1.2, 'speed', 9.5)),
    'flying', 60);
reset role;
do $$
declare txt text;
begin
    update public.due_back set due_at = now() - interval '16 minutes', set_at = now() - interval '2 hours' where track_id = 'duepilot0001';
    assert public._garud_due_tick() = 0, 'waits while flying';
    update public.positions set t = t - interval '20 minutes' where track_id = 'duepilot0001';
    assert public._garud_due_tick() = 1, 'alerts when the positions stop';
    select body->>'text' into txt from net.sent order by id desc limit 1;
    assert txt like '%Last known position, at %(22 min ago):%' and txt like '%0.50000, 35.50000, 2210 m%' and txt not like '%emergency number where%', txt;
    -- A flight still seen moving three hours past the time is told anyway.
    update public.due_back set alerted_at = null, mail_state = 'none', due_at = now() - interval '3 hours 16 minutes' where track_id = 'duepilot0001';
    update public.positions set t = now() - interval '1 minute' where track_id = 'duepilot0001';
    assert public._garud_due_tick() = 1, 'never waits longer than three hours';
    -- The provider refuses: tried again, three times in all, then failed.
    update public.due_back set alerted_at = now() - interval '1 minute' where track_id = 'duepilot0001';
    insert into net._http_response (id, status_code) select mail_req, 500 from public.due_back where track_id = 'duepilot0001';
    perform public._garud_due_tick();
    assert (select mail_state = 'limit' or mail_tries >= 2 from public.due_back where track_id = 'duepilot0001'), 'tried again or at the limit';
end $$;

-- The day's limit for one track: the fifth mail is not sent.
do $$ begin
    assert (select count(*) from public.due_mail where track_id = 'duepilot0001') = 4, 'four mails so far: ' || (select count(*) from public.due_mail where track_id = 'duepilot0001');
    update public.due_back set alerted_at = null, checked_at = null, mail_state = 'none', due_at = now() - interval '4 hours' where track_id = 'duepilot0001';
    assert public._garud_due_tick() = 1, 'still marked overdue';
    assert (select mail_state = 'limit' from public.due_back where track_id = 'duepilot0001'), 'limit';
    assert (public.get_track('duepilot0001', 0)->'due'->>'alerted') is not null, 'the link still shows overdue';
end $$;

-- Every language has every text, and none leaves a mark unfilled.
do $$
declare l text; k text; w text;
begin
    foreach l in array array['en', 'de', 'fr', 'it', 'es', 'nb', 'xx'] loop
        foreach k in array array['overdue.subject', 'overdue.body', 'overdue.pos', 'overdue.start', 'overdue.nopos', 'overdue.sos', 'clear.subject', 'clear.body'] loop
            w := public._garud_due_words(l, split_part(k, '.', 1), split_part(k, '.', 2));
            assert w is not null and length(w) > 10, 'missing ' || k || ' in ' || l;
            assert public._garud_fill(w, 'a', 'b', 'c', 'd', 'e', 'f') !~ '\{[0-9]\}', 'unfilled mark in ' || k || ' ' || l;
        end loop;
    end loop;
end $$;

-- Retention: the plan goes three days after its time, and with its track.
do $$ begin
    update public.due_back set due_at = now() - interval '4 days' where track_id = 'duepilot0001';
    update public.due_mail set t = now() - interval '4 days';
    perform public.cleanup();
    assert not exists (select 1 from public.due_back) and not exists (select 1 from public.due_mail), 'old plans and mail records removed';
    assert (public.get_track('duepilot0001', 0)->'due') = 'null'::jsonb, 'no plan on the link';
end $$;
-- Step 26: "I need help, here".
delete from net.sent;
set role anon;
do $$
declare r jsonb; ok boolean;
begin
    r := public.send_help('duepilot0001', repeat('d', 32), 0.51234, 35.5, 2210, pg_temp.ms('-5 minutes'), 'anna@example.org', 'Anna', 'nb', 180, true);
    assert r->>'mail' = 'queued' and (r->>'alert') is not null, r::text;
    assert public.send_help('duepilot0001', repeat('d', 32), 0.51234, 35.5, 2210, pg_temp.ms('-5 minutes'), 'anna@example.org', 'Anna', 'nb', 180, true)->>'mail' = 'repeat', 'a retry mails nobody twice';
    assert public.get_track('duepilot0001', 0)->>'state' = 'sos' and (public.get_track('duepilot0001', 0)->'alert'->>'kind') = 'sos', 'the link shows the SOS';
    ok := false;
    begin perform public.send_help('duepilot0001', repeat('d', 32), null, 35.5, null, pg_temp.ms('0'), null, '', 'en', 0, false);
    exception when others then ok := sqlerrm = 'bad_input'; end;
    assert ok, 'a position is needed';
    ok := false;
    begin perform public.send_help('duepilot0001', repeat('x', 32), 0.5, 35.5, null, pg_temp.ms('0'), null, '', 'en', 0, false);
    exception when others then ok := sqlerrm = 'bad_token'; end;
    assert ok, 'the token is needed';
end $$;
reset role;
do $$
declare m jsonb; l text; k text; w text;
begin
    assert (select count(*) = 1 from net.sent), 'one mail';
    select body into m from net.sent limit 1;
    assert m->>'subject' = 'Paul trenger hjelp' and (m->>'text') like 'Hei Anna,%' and (m->>'text') like '%0.51234, 35.50000, 2210 m%'
       and (m->>'text') like '%hver hele time%' and (m->>'text') not like '%{%', m->>'text';
    foreach l in array array['en', 'de', 'fr', 'it', 'es', 'nb'] loop
        foreach k in array array['subject', 'body', 'hourly'] loop
            w := public._garud_help_words(l, k);
            assert w is not null and public._garud_fill(w, 'a', 'b', 'c', 'd', 'e', 'f', 'g') !~ '\{[0-9]\}', 'help words ' || k || ' ' || l;
        end loop;
    end loop;
end $$;
delete from public.due_mail;
delete from public.tracks where id = 'duepilot0001';
delete from vault.decrypted_secrets;
\echo 'overdue alert and help message ok'

-- ------------------------------------------------------------- Step 28: the Claude connector
insert into auth.users (id, email) values ('33333333-3333-3333-3333-333333333333', 'c@example.org'), ('44444444-4444-4444-4444-444444444444', 'd@example.org');
set role anon;
select pg_temp.expect_fail($q$select public.claude_read('profile', '{}')$q$, 'permission denied');
reset role;
set role authenticated;
select pg_temp.expect_fail($q$select public.claude_read('profile', '{}')$q$, 'not_signed_in');
select pg_temp.expect_fail('select * from public.claude_access', 'permission denied for table claude_access');
set request.jwt.claim.sub = '33333333-3333-3333-3333-333333333333';
select pg_temp.expect_fail($q$select public.claude_read('profile', '{}')$q$, 'claude_off');
insert into storage.objects (bucket_id, name, metadata) values
    ('flights', '33333333-3333-3333-3333-333333333333/f/f1.zip', '{"size": 1000}'),
    ('flights', '33333333-3333-3333-3333-333333333333/f/f2.zip', '{"size": 1000}'),
    ('flights', '33333333-3333-3333-3333-333333333333/f/f3.zip', '{"size": 1000}');
select public.cloud_put('f1', 1782900000000, 7200, 45.2, 1000, 'abcdef12');
select public.cloud_put('f2', 1751360000000, 1800, 6.0, 1000, 'abcdef13');
select public.cloud_put('f3', 1783000000000, 600, 1.0, 1000, 'abcdef14');
select pg_temp.expect_fail($q$select public.cloud_summaries('[{"id":"f1","stamp":"abcdef12","summary":{}}]')$q$, 'claude_off');
do $$
declare j jsonb;
begin
    j := public.claude_state(true);
    assert (j->>'flights')::boolean = false and (j->>'listed')::int = 3 and (j->>'have')::int = 0 and jsonb_array_length(j->'stamps') = 3, j::text;
    -- On, without body data: body is taken out of the profile and of every summary.
    j := public.claude_set(true, false, '{"level":"xc","body":{"rest_hr":52}}');
    assert (j->>'flights')::boolean and not (j->>'body')::boolean and j->'stamps' = 'null'::jsonb, j::text;
    assert public.cloud_summaries('[
        {"id":"f1","stamp":"abcdef12","summary":{"date":"2026-07-01T12:40","site":"Fiesch","max_alt_m":3100,"xc":{"km":45.2,"type":"free"},"body":{"avg_hr":120}}},
        {"id":"f2","stamp":"abcdef13","summary":{"date":"2025-07-01T11:00","site":"Kerio View","max_alt_m":2600}},
        {"id":"nope","stamp":"abcdef13","summary":{"site":"x"}}]') = 2, 'two of three are listed flights';
    j := public.claude_state(true);
    assert (j->>'have')::int = 2 and j->'stamps' @> '[["f1","abcdef12"]]' and j->'stamps' @> '[["f3",null]]', j::text;
    j := public.claude_read('profile', null);
    assert (j->>'flights')::int = 2 and j->'profile' = '{"level":"xc"}' and (j->>'hours')::numeric = 2.5 and (j->>'not_shared')::int = 1
       and j->>'first_flight' = '2025-07-01' and j->>'last_flight' = '2026-07-01' and not (j->>'body_data_shared')::boolean, j::text;
    j := public.claude_read('flights', '{}');
    assert (j->>'total')::int = 2 and j->'flights'->0->>'id' = 'f1' and j->'flights'->0->>'site' = 'Fiesch'
       and (j->'flights'->0->'xc'->>'km')::numeric = 45.2 and j->'flights'->1->'xc' is null, j::text;
    assert (public.claude_read('flights', '{"site":"kerio"}')->>'total')::int = 1, 'by site';
    assert (public.claude_read('flights', '{"year":"2025"}')->'flights'->0->>'id') = 'f2', 'by year';
    assert (public.claude_read('flights', '{"min_km":10}')->>'total')::int = 1, 'by distance';
    assert (public.claude_read('flights', '{"sort":"duration","limit":1,"offset":1}')->'flights'->0->>'id') = 'f2', 'sorted, paged';
    j := public.claude_read('flight', '{"id":"f1"}');
    assert j->>'site' = 'Fiesch' and (j->>'duration_s')::int = 7200 and j->'body' is null, j::text;
    j := public.claude_read('stats', '{"by":"year"}');
    assert jsonb_array_length(j->'groups') = 2 and j->'groups'->0->>'year' = '2026' and (j->'groups'->0->>'best_xc_km')::numeric = 45.2, j::text;
    j := public.claude_read('stats', '{"by":"site"}');
    assert j->'groups' @> '[{"site":"Fiesch","flights":1}]', j::text;
    assert jsonb_array_length(public.claude_read('stats', '{"by":"month"}')->'groups') = 2, 'by month';
    j := public.claude_read('compare', '{"ids":["f2","f1","f3","zz"]}');
    assert jsonb_array_length(j->'flights') = 2 and j->'flights'->0->>'id' = 'f2', j::text;
end $$;
select pg_temp.expect_fail($q$select public.claude_read('flight', '{"id":"f3"}')$q$, 'no_flight');
select pg_temp.expect_fail($q$select public.claude_read('flight', '{"id":"../x"}')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.claude_read('flights', '{"limit":"many"}')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.claude_read('flights', '{"sort":"height"}')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.claude_read('everything', '{}')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.claude_read('compare', '{"ids":[]}')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.claude_read('flights', '[1]')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.cloud_summaries('[{"id":"f1","stamp":"abcdef12","summary":"text"}]')$q$, 'bad_input');
select pg_temp.expect_fail($q$select public.cloud_summaries(jsonb_build_array(jsonb_build_object('id', 'f1', 'stamp', 'abcdef12', 'summary', jsonb_build_object('x', repeat('a', 9000)))))$q$, 'bad_input');
do $$
declare j jsonb;
begin
    -- Body data on: kept. Off again: stripped from what is there.
    perform public.claude_set(true, true, '{"level":"xc","body":{"rest_hr":52}}');
    perform public.cloud_summaries('[{"id":"f1","stamp":"abcdef12","summary":{"site":"Fiesch","body":{"avg_hr":120}}}]');
    assert (public.claude_read('flight', '{"id":"f1"}')->'body'->>'avg_hr')::int = 120, 'body kept';
    assert public.claude_read('profile', '{}')->'profile'->'body'->>'rest_hr' = '52', 'profile body kept';
    perform public.claude_set(true, false, '{"level":"xc","body":{"rest_hr":52}}');
    assert public.claude_read('flight', '{"id":"f1"}')->'body' is null, 'body stripped';
end $$;
-- A token issued to an outside program (Claude): it reads through claude_read and can do nothing else.
set request.jwt.claims = '{"client_id":"9a8b7c6d"}';
do $$ begin
    assert (public.claude_read('profile', '{}')->>'flights')::int = 2, 'the connector reads';
    assert (select count(*) from storage.objects) = 0, 'the connector sees no files';
end $$;
select pg_temp.expect_fail('select public.cloud_list()', 'not_signed_in');
select pg_temp.expect_fail('select public.claude_set(true, true, null)', 'not_signed_in');
select pg_temp.expect_fail('select public.claude_state(true)', 'not_signed_in');
select pg_temp.expect_fail($q$select public.cloud_summaries('[]')$q$, 'not_signed_in');
select pg_temp.expect_fail('select public.delete_my_account()', 'not_signed_in');
select pg_temp.expect_fail($q$select public.cloud_remove('f1')$q$, 'not_signed_in');
select pg_temp.expect_fail($q$insert into storage.objects (bucket_id, name) values ('flights', '33333333-3333-3333-3333-333333333333/f/f9.zip')$q$,
    'new row violates row-level security policy for table "objects"');
do $$ declare n int; begin
    delete from storage.objects where name like '33333333%'; get diagnostics n = row_count; assert n = 0, 'the connector removes no files';
end $$;
reset request.jwt.claims;
-- Another pilot sees nothing of it.
set request.jwt.claim.sub = '44444444-4444-4444-4444-444444444444';
select pg_temp.expect_fail($q$select public.claude_read('flights', '{}')$q$, 'claude_off');
do $$ begin
    perform public.claude_set(true, false, null);
    assert (public.claude_read('flights', '{}')->>'total')::int = 0 and (public.claude_read('profile', '{}')->>'flights')::int = 0, 'nothing of another pilot';
    assert public.cloud_summaries('[{"id":"f1","stamp":"abcdef12","summary":{"site":"mine now"}}]') = 0, 'cannot write another pilot''s summary';
end $$;
select pg_temp.expect_fail($q$select public.claude_read('flight', '{"id":"f1"}')$q$, 'no_flight');
-- Off: every summary and the profile leave the server.
set request.jwt.claim.sub = '33333333-3333-3333-3333-333333333333';
do $$ declare j jsonb; begin
    j := public.claude_set(false, true, '{"level":"xc"}');
    assert not (j->>'flights')::boolean and not (j->>'body')::boolean and (j->>'have')::int = 0 and (j->>'listed')::int = 3, j::text;
end $$;
select pg_temp.expect_fail($q$select public.claude_read('profile', '{}')$q$, 'claude_off');
reset role;
do $$ begin
    assert not exists (select 1 from public.cloud_flights where summary is not null or summary_stamp is not null), 'summaries gone';
    assert (select profile is null from public.claude_access where user_id = '33333333-3333-3333-3333-333333333333'), 'profile gone';
    delete from storage.objects where name like '33333333%';
    delete from auth.users where id in ('33333333-3333-3333-3333-333333333333', '44444444-4444-4444-4444-444444444444');
    assert not exists (select 1 from public.claude_access), 'the switches follow the user';
end $$;
reset request.jwt.claim.sub;
\echo 'claude connector ok'

-- ------------------------------------------------------------- tidy up
delete from public.tracks where id in ('aaaaaaaaaaa1', 'bbbbbbbbbbb2', 'cccccccccc33', 'dddddddddd44');
delete from public.groups where code in ('KENYA2', 'STALE2');
\echo 'ALL GARUD TESTS PASSED'
