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
select pg_temp.expect_fail('select public._garud_hash(''x'')', 'permission denied for function _garud_hash');
select pg_temp.expect_fail('select public._garud_track(''aaaaaaaaaaa1'', ''x'')', 'permission denied for function _garud_track');
reset role;
set role authenticated;
select pg_temp.expect_fail('select public.get_track(''aaaaaaaaaaa1'', 0)', 'permission denied');
select pg_temp.expect_fail('select * from public.tracks', 'permission denied');
reset role;
do $$ begin
    assert (select bool_and(relrowsecurity) from pg_class
            where relname in ('tracks', 'positions', 'groups', 'alerts') and relnamespace = 'public'::regnamespace),
           'row level security must be on for every table';
    assert not exists (select 1 from pg_policies where schemaname = 'public'), 'there must be no policies';
end $$;
-- Every table: no right at all for anon or authenticated. Every public function: anon may call it, authenticated
-- and PUBLIC may not. Every helper: nobody but the owner.
do $$
declare
    t text;
    f regprocedure;
    pub text[] := array['register_track', 'push_positions', 'set_state', 'delete_track', 'get_track', 'raise_alert',
                        'cancel_alert', 'create_group', 'join_group', 'leave_group', 'set_pilot_state', 'get_group',
                        'delete_group', 'cleanup'];
    seen int := 0;
begin
    foreach t in array array['tracks', 'positions', 'groups', 'alerts'] loop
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
do $$ declare j jsonb; begin
    j := public.get_track('aaaaaaaaaaa1', 0);
    assert j->>'name' = 'Anna K', 'renamed';
    assert j->>'state' = 'ground', 'new track is on the ground';
    assert jsonb_array_length(j->'points') = 0, 'no points yet';
    assert j->'alert' = 'null'::jsonb, 'no alert';
    j := public.get_track('bbbbbbbbbbb2', 0);
    assert length(j->>'name') = 40 and position(E'\n' in j->>'name') = 0, 'name cleaned: ' || (j->>'name');
end $$;
select pg_temp.expect_fail('select public.get_track(''zzzzzzzzzzz9'', 0)', 'no_track');
select pg_temp.expect_fail('select public.get_track(''bad id'', 0)', 'bad_input');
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
    -- I'm OK: back to flying (the state before the alert). A second cancel is fine.
    perform public.cancel_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', a);
    perform public.cancel_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', a);
    j := public.get_track('aaaaaaaaaaa1', 0);
    assert j->>'state' = 'flying', 'cancel restores flying, got ' || (j->>'state');
    assert j->'alert' = 'null'::jsonb, 'no active alert';
    -- SOS on the ground without a position; cancel goes back to ground.
    perform public.set_state('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'ground');
    a := public.raise_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', 'sos', null, null, null);
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'sos', 'state sos';
    perform public.cancel_alert('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', a);
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'ground', 'cancel restores ground';
end $$;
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
    assert (select count(*) from jsonb_array_elements(g->'pilots') p where p->>'id' = 'aaaaaaaaaaa1' and p->>'lat' is not null
            and p->>'state' = 'ground' and p->'alert' = 'null'::jsonb) = 1, 'pilot A with last position';
    assert (select count(*) from jsonb_array_elements(g->'pilots') p where p->>'id' = 'bbbbbbbbbbb2' and p->'alert'->>'kind' = 'sos') = 1,
           'pilot B with active sos';
    -- Guide marks A picked up.
    perform public.set_pilot_state('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', 'aaaaaaaaaaa1', 'picked_up');
    assert public.get_track('aaaaaaaaaaa1', 0)->>'state' = 'picked_up', 'guide set picked_up';
    -- A leaves; the guide no longer sees A and cannot set A's state.
    perform public.leave_group('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA');
    g := public.get_group('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG');
    assert jsonb_array_length(g->'pilots') = 1, 'one pilot after leaving';
    perform pg_temp.expect_fail($q$select public.set_pilot_state('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', 'aaaaaaaaaaa1', 'ground')$q$, 'not_in_group');
end $$;
select pg_temp.expect_fail($q$select public.join_group('ZZZZ22', 'aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA')$q$, 'no_group');
select pg_temp.expect_fail($q$select public.join_group('KENYA2', 'aaaaaaaaaaa1', 'tokenBBBBBBBBBBBBBBBBBBBBBBBBBBB')$q$, 'bad_token');
select pg_temp.expect_fail($q$select public.get_group('KENYA2', 'guideHHHHHHHHHHHHHHHHHHHHHHHHHHH')$q$, 'bad_token');
select pg_temp.expect_fail($q$select public.get_group('ZZZZ22', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG')$q$, 'no_group');
select pg_temp.expect_fail($q$select public.set_pilot_state('KENYA2', 'guideHHHHHHHHHHHHHHHHHHHHHHHHHHH', 'bbbbbbbbbbb2', 'picked_up')$q$, 'bad_token');
select pg_temp.expect_fail($q$select public.set_pilot_state('KENYA2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG', 'bbbbbbbbbbb2', 'gone')$q$, 'bad_input');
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
end $$;
set role anon;
do $$ declare n int; before int; begin
    -- A push removes that track's own old points.
    n := public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', '[]', 'flying', 60);
    assert jsonb_array_length(public.get_track('aaaaaaaaaaa1', 0)->'points') = 5, 'old points of A removed, left '
        || jsonb_array_length(public.get_track('aaaaaaaaaaa1', 0)->'points');
    -- A point already older than three days is not stored.
    n := public.push_positions('aaaaaaaaaaa1', 'tokenAAAAAAAAAAAAAAAAAAAAAAAAAAA', jsonb_build_array(pg_temp.pt(4 * 86400)), 'flying', 60);
    assert n = 0, 'old point refused quietly';
    -- cleanup() does the rest.
    perform public.cleanup();
    perform pg_temp.expect_fail($q$select public.get_track('cccccccccc33', 0)$q$, 'no_track');
    perform pg_temp.expect_fail($q$select public.get_group('STALE2', 'guideGGGGGGGGGGGGGGGGGGGGGGGGGGG')$q$, 'no_group');
    assert public.get_track('bbbbbbbbbbb2', 0)->'alert' = 'null'::jsonb, 'old alert removed';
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

-- ------------------------------------------------------------- tidy up
delete from public.tracks where id in ('aaaaaaaaaaa1', 'bbbbbbbbbbb2', 'cccccccccc33');
delete from public.groups where code in ('KENYA2', 'STALE2');
\echo 'ALL GARUD TESTS PASSED'
