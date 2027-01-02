# Garud live service (Supabase)

The small online part of Garud: live positions for the share link (S2), crash and SOS alerts (S3), tour groups
(T1), crash reports (R8), flight pages on the web (8.1), and optional accounts with the logbook in the cloud (8.4). One file, `schema.sql`, holds everything. The app and the web viewer talk to it with plain HTTPS calls to
`https://<project>.supabase.co/rest/v1/rpc/<function>`; no Supabase SDK.

## How to apply it

1. In the Supabase dashboard open the project, then **SQL Editor**, **New query**.
2. Paste the whole of `schema.sql` and press **Run**. It is safe to run again after an update: tables are only
   created when missing and every function is replaced.
3. Optional: **Database, Extensions**, turn on `pg_cron`, then run `schema.sql` once more. It then schedules
   `cleanup()` every hour. Without pg_cron, about one push in 50 runs a small slice of the cleanup (at most 500
   rows of each kind, and only one such slice at a time), which is enough.
4. Put the **Project URL** and the **publishable key** (Project Settings, API) in `gradle.properties`
   (`garud.supabaseUrl`, `garud.supabaseKey`) and in `web/live/config.js`. Both are public by design.

## Who can do what

The publishable key acts as the database role `anon`. Every table has row level security on and **no policies**,
and all table rights are revoked from `anon` and `authenticated`, so the key cannot read or write a table directly.
It can only call the functions below. They run as the owner (`security definer`), check every input and check the
caller's token. Tokens are never stored, only their SHA-256.

- A phone makes, once, a random **track id** (12 characters, a-z and 0-9: the share link) and a **write token**
  (32 characters). Anyone with the id can read that track; only the phone with the token can write to it.
- "Stop sharing" deletes the track and the phone makes a new id and token, so old links stop working.
- A tour group has a 6-character **join code** (no 0, O, 1 or I) and a **guide token**. Only the guide token reads
  the whole group or changes a pilot's state. The guide never sees a pilot's track id (their private share link):
  each pilot has a **handle** in the group, the first 16 hex characters of SHA-256 of `code:track id`.
- **Abuse limits:** `register_track` refuses a new track with `busy` when 300 tracks were made in the last hour across
  the whole service, and `create_group` refuses with `busy` after 50 new groups in an hour. The app treats `busy`
  like no signal and tries again later.

## Tables

| Table | What it holds |
|---|---|
| `tracks` | One row per phone: id, token hash, pilot name (at most 40 characters, control and bidirectional override characters removed), when it joined its group, state (`ground`, `flying`, `landed_ok`, `need_pickup`, `picked_up`, `sos`, `crash`), battery %, group code, when it was made and last used. |
| `positions` | Live points: track id, time, latitude, longitude, height, climb, speed. |
| `groups` | Tour groups: join code, guide token hash, name, when made and last used. |
| `flights` | Wave 8, 8.1: flights a pilot put on the web (the flight page, `web/flight/`): id (the link), token hash, the page's content as JSON (track of at most 1500 points, heights, climb, and the pulse level and moments if the pilot left them on; name and site cleaned), when made and when last shared. |
| `alerts` | Crash and SOS alerts: track, kind, time, position, when cancelled, and the state before it (kept for reference). |

## Functions

| Function | Who | What |
|---|---|---|
| `register_track(p_id, p_token, p_name)` | phone | Creates the track, or renames it with the right token. |
| `push_positions(p_id, p_token, p_points, p_state, p_battery)` | phone | Up to 500 points `[{t (epoch ms), lat, lon, alt, vario, speed}]`; returns how many were new. Duplicates are ignored, so a retry is safe. One bad point refuses the whole call. |
| `set_state(p_id, p_token, p_state)` | phone | E.g. `landed_ok`, `need_pickup`. |
| `delete_track(p_id, p_token)` | phone | Stop sharing: the track, its points and alerts are deleted. |
| `get_track(p_id, p_since_ms)` | anyone with the id | Name, state, battery, last update, points newer than `p_since_ms` (at most 2000, newest kept), active alert. |
| `raise_alert(p_id, p_token, p_kind, p_lat, p_lon, p_alt)` | phone | `crash` or `sos`; returns the alert id and sets the state. A repeat within 10 minutes returns the same alert. |
| `cancel_alert(p_id, p_token, p_alert)` | phone | "I'm OK" for one alert. If another alert is still open the state is that one's; when the last closes the state becomes `flying` if the newest position is under 2 minutes old and faster than 3 m/s, else `ground`. |
| `cancel_alerts(p_id, p_token)` | phone | "I'm OK" for every open alert of the track (also clears a stuck `crash` or `sos` state); safe with none open. |
| `create_group(p_code, p_guide_token, p_name)` | guide | Error `code_taken` if the code is in use. |
| `join_group(p_code, p_id, p_token)` | pilot | Returns `{name}`; error `no_group`. |
| `leave_group(p_id, p_token)` | pilot | |
| `set_pilot_state(p_code, p_guide_token, p_id, p_state)` | guide | `p_id` is the pilot's handle. E.g. `picked_up`; error `not_in_group`. |
| `remove_pilot(p_code, p_guide_token, p_pilot)` | guide | Takes a pilot (by handle) out of the group; error `not_in_group`. |
| `get_group(p_code, p_guide_token)` | guide | Every pilot's handle (as `id`), name, state, battery, when they joined (`joined_at`), last position and active alert. |
| `delete_group(p_code, p_guide_token)` | guide | Ends the group; the pilots stay, without a group. |
| `report_problem(p_install, p_kind, p_app, p_os, p_device, p_text)` | anyone (Wave 5, R8) | Stores a crash report or feedback (`kind` crash or feedback, text up to 20 000 characters) in `reports`. At most 10 an hour per install, 1000 an hour and 5000 a day in all, and none while `reports` holds 50 000 rows or more (`busy`). The app removes positions, numbers and names first; `install` is a random id, not the live identity. |
| `share_flight(p_id, p_token, p_flight)` | phone (Wave 8, 8.1) | Puts a flight page on the web, or with the right token replaces it and starts its 12 months again. `p_flight` needs equal-length arrays `lat` and `lon` (2 to 1500 real positions); `t`, `alt`, `v`, `s`, when present, the same length; at most 200 000 characters. At most 200 new pages an hour and 5000 in all (`busy`). |
| `get_flight(p_id)` | anyone with the id | The page's content plus `shared_at` and `until` (epoch ms); error `no_flight`. |
| `delete_flight(p_id, p_token)` | phone | "Remove from the web"; error `no_flight` when already gone. |
| `cleanup()` | owner only (pg_cron, SQL editor) | Retention, see below. Not callable with the publishable key. |

State rules: a push does not overwrite `crash` or `sos` while the alert is active, and a push saying `ground` does
not overwrite `landed_ok`, `need_pickup` or `picked_up` (a push saying `flying`, a new take-off, does).

Errors come back from the REST endpoint as HTTP 400 with JSON `{"code": "P0001", "message": "<code>"}`. Codes:
`bad_input`, `bad_token`, `no_track`, `no_group`, `code_taken`, `not_in_group`, `no_alert`, `no_flight`, `busy`.

## The overdue alert, "Back by" (step 25)

| Function | Who | What |
|---|---|---|
| `set_due(p_id, p_token, p_due_ms, p_grace_min, p_email, p_contact, p_lang, p_tz_min, p_sos, p_lat, p_lon)` | phone | Sets or moves the time to be back by (2 minutes to 36 hours ahead; grace 15 to 120 minutes). Returns `{mail, at, tell}`: `mail` says whether the service can send e-mail at all. |
| `check_in(p_id, p_token)` | phone | "I'm down safe". Returns `{alerted}`. Safe to repeat. |
| `get_track` | anyone with the id | Now also returns `due`: `{at, tell, checked, alerted, mail}` or null. |

Tables `due_back` (one plan a track: time, grace, the contact's name and e-mail, language, clock offset, emergency
number, where it was set, checked / alerted times, state of the mail) and `due_mail` (one row a mail sent, the
address only as its SHA-256; for the limits). Both closed like every other table.

`_garud_due_tick()` runs every minute (pg_cron job `garud-due`). A plan is overdue at its time plus the grace, unless
the newest position faster than 4 m/s is under 15 minutes old (still flying), and never later than 3 hours after.
It then sets `alerted_at` and sends the e-mail; a check-in after that sends the all-clear.

**E-mail** goes out through Resend with `pg_net`, and only when Supabase Vault holds two secrets: `garud_mail_key`
(a Resend API key with sending access) and `garud_mail_from` (e.g. `Garud <alerts@paraglidingatlas.com>`, on a domain
verified at Resend). Without them nothing is sent, `mail_state` is `off` and `set_due` answers `mail: false`. Limits:
4 mails a day for one track, 4 a day to one address, 80 a day in all. A refused mail is tried three times.
Plans and mail records are removed three days after the time (and with the track). pg_cron's own log is trimmed to
two days (job `garud-cron-log`).

**Stranded mode (step 26):** `send_help(p_id, p_token, p_lat, p_lon, p_alt, p_fix_ms, p_email, p_contact, p_lang, p_tz_min, p_hourly)`
raises an SOS alert (a repeat within 10 minutes returns the same one) and mails the contact once for it, within the
same limits; returns `{alert, mail}`. Words in `_garud_help_words`. Migration `garud_send_help`.

Migrations on the live project (1 Jan 2027): `garud_due_back_tables`, `garud_due_back_words`,
`garud_due_back_functions`. `test.sql` has stand-ins for pg_net and the vault and follows a mail to the door.

## Accounts and the logbook in the cloud (Wave 8, 8.4)

Optional sign-in with an email code (Supabase Auth), and a second copy of a pilot's logbook. Spec: `docs/specs/8.4.md`.
This part of `schema.sql` needs Supabase's `auth` and `storage` schemas.

- A signed-in caller acts as the role `authenticated`; `auth.uid()` is their user id. The functions below are granted
  to `authenticated` only and use nothing but `auth.uid()` to decide whose data they touch. Everything above stays
  granted to `anon` only, so the app and the pages call it with the publishable key as before.
- Files live in the private storage bucket `flights` (25 MB a file, zip only): `<user id>/f/<flight id>.zip` and
  `<user id>/settings.zip`. Four policies on `storage.objects` (the only policies in the project) let a signed-in
  user read, add, change and remove names under their own user id only, and add only those two forms of name.
- Limits: 100 MB and 1500 files a user (room ends 25 MB before the cap), 800 MB for the whole bucket (the free plan
  has 1 GB), 5000 listed flights. **The caps are soft:** the check runs before an upload, so uploads started at the
  same moment can pass them. Turn on the usage alert in the Supabase dashboard.
- Auth settings this relies on: "Confirm email" ON and "Allow anonymous sign-ins" OFF (both are the defaults and were
  so on 31 Dec 2026); otherwise accounts could be made without a mailbox.
- Files without an account (an upload that finished in the same second as an account deletion, or a user removed in
  the dashboard): find them with
  `select name from storage.objects o where bucket_id = 'flights' and not exists (select 1 from auth.users u where u.id::text = split_part(o.name, '/', 1));`
  and remove them in the dashboard's Storage page (never by SQL).
- A deleted account's sign-in token (good for up to an hour more) is refused: every function and the upload rule
  check that the user still exists.

| Table | What it holds |
|---|---|
| `cloud_flights` | One row per user and flight: start, duration, distance, bytes, the phone's stamp of the folder, when updated, and `removed_at` when the pilot deleted it (so no phone brings it back or copies it up again). No policies; reached through the functions. |
| `flights.owner` | New column: the account a flight page on the web belongs to, when its pilot was signed in. |

| Function | What |
|---|---|
| `cloud_list()` | `{bytes, max_bytes, flights: [{id, start, dur, dist, bytes, stamp, at, removed}]}`. `bytes` is the real size of the user's files. |
| `cloud_put(p_flight, p_start_ms, p_duration_s, p_distance_km, p_bytes, p_stamp)` | Lists a flight after its zip was uploaded; `no_file` when the zip is not there, `full` at 5000. |
| `cloud_remove(p_flight)` | Marks a flight removed (the phone removes the zip itself). Safe to repeat. |
| `cloud_room()` | True when there is room for one more file; used by the upload policy. |
| `claim_flight(p_id, p_token)` | Ties a flight page to the account; needs the page's write token. |
| `my_flight_pages()` | The account's flight pages: `[{id, site, date, shared_at, until}]`. |
| `delete_my_flight(p_id)` | Removes one of the account's pages; `no_flight` otherwise. |
| `delete_my_account()` | Removes the account's pages, its list and the account. Refuses with `files_left` while a file remains: files must be removed through the storage API first (Supabase blocks removing them by SQL), which the app and `web/account/` do. |

New error codes: `not_signed_in`, `no_file`, `full`, `files_left`.

**Owner set-up in the dashboard, once:** (1) Authentication, Email templates: put `{{ .Token }}` into the "Magic link"
and "Confirm sign up" templates, or the email carries a link and no code. (2) Before pilots other than the project's
own team sign in: connect an email sender (Authentication, SMTP settings); Supabase's own sender writes only to team
members and only a few emails an hour.

A user removed in the dashboard loses their list and pages (foreign keys), but their files stay in the bucket:
empty their folder in Storage first.

## Retention

- Positions and alerts older than **3 days** are deleted (each push deletes that track's old points; `cleanup()`
  deletes everything older).
- A track left in `crash` or `sos` with no open alert (for example its alert aged out) is set back to `ground`.
- Crash reports and feedback older than **90 days** are deleted (Wave 5, R8).
- Flight pages (Wave 8, 8.1) are deleted **365 days** after they were last shared, or at once by the pilot.
- Groups and tracks not used for **14 days** are deleted. A phone whose track was removed registers it again with
  the same id the next time it sends, so its link keeps working.

## Tested

Tested on plain **PostgreSQL 16** (not on Supabase itself) with `test.sql`, which creates the `anon` and
`authenticated` roles, takes away the default schema access (like a project with "Grant API access to new tables
automatically" off), applies `schema.sql` twice, checks that anon has no right on any table and may call each public
function and no helper, then calls every function as `anon`: good calls, wrong tokens, bad input, state rules, the
2000-point limit, cancelling one or all alerts, guide handles (never the track id), removing a pilot, the hourly
limits, retention (including the state reset and small batches), that anon cannot call `cleanup`, and stop
sharing. For the account part it makes small stand-ins for Supabase's `auth` and `storage` schemas and checks, as two
users: own files only, the two forms of name, room limits, the list, removal marks, flight pages, and deleting the
account (refused with files left; a deleted account's token is worth nothing). The same was then checked on the live
project from outside with curl and two throwaway users (31 Dec 2026), who were deleted again. Applying the new `schema.sql` over the first release's was also checked (the new column is added and
anon loses `cleanup`). The schema does not rely on Supabase's automatic grants: it grants
schema usage and each function to anon itself, and revokes the default EXECUTE from PUBLIC. To run it yourself on an empty
scratch database:

```sh
createdb garud_test
psql -v ON_ERROR_STOP=1 -d garud_test -f backend/supabase/test.sql   # last line: ALL GARUD TESTS PASSED
```

Do not run `test.sql` on the real project.

## How to wipe it

Everything (in the SQL editor):

```sql
select cron.unschedule('garud-cleanup');  -- only if pg_cron is on
drop table if exists public.alerts, public.positions, public.tracks, public.groups, public.reports, public.flights, public.cloud_flights cascade;
```

Then run `schema.sql` again for a clean start. To delete only the data and keep the setup:

```sql
truncate public.alerts, public.positions, public.tracks, public.groups, public.flights;
```

## The Claude connector (step 28)

A signed-in pilot may let Claude read his flying. The phone sends a small summary of each flight (at most 8000 bytes)
into `cloud_flights.summary`; the Edge Function `claude` (`functions/claude/index.ts`, deployed with `verify_jwt`
off) is a Model Context Protocol server at `https://<project>.supabase.co/functions/v1/claude` that calls
`claude_read` as the pilot. Its five tools only read: `get_profile`, `list_flights`, `get_flight`, `get_stats`,
`compare_flights`.

| Function | Who | What |
|---|---|---|
| `claude_state(p_stamps)` | signed-in phone | The two switches, flights listed and flights with a summary; with `p_stamps`, each flight's summary stamp. |
| `claude_set(p_flights, p_body, p_profile)` | signed-in phone | Sets the switches and the profile. Off removes every summary and the profile; body off strips `body` from what is there. |
| `cloud_summaries(p_items)` | signed-in phone | Up to 50 `{id, stamp, summary}`; only for listed flights, only while switched on (`claude_off`). |
| `claude_read(p_what, p_args)` | the pilot's token, also one issued to Claude | `profile`, `flights`, `flight`, `stats`, `compare`. `claude_off` until switched on. |

**To open it (the owner, in the dashboard), in this order:**

1. Apply "Step 28, the lock" from the end of `schema.sql` (a token issued to an outside program then reaches
   `claude_read` and nothing else).
2. Nothing to do: the project already signs with an asymmetric key (ES256, checked 2 Jan 2027), which the function needs.
3. Authentication, URL Configuration: Site URL `https://paraglidingatlas-maker.github.io/Garud`.
4. Authentication, OAuth Server: enable it, Authorization Path `/claude/`, allow dynamic client registration.

The consent page is `web/claude/index.html`: sign-in by e-mail code (existing accounts only), the question, and a
list of what is connected with "Disconnect".

