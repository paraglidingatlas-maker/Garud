# Wave 3: online (design note)

Written 24 Dec 2026, chat 6. Implements S2 (live tracking), S3 (crash detection) and T1 (tour mode) in
`docs/ROADMAP.md`. Needs D1: a Supabase project on the owner's account, EU region. Builds on Waves 0 to 2 (see
`docs/specs/wave2.md` for the shared pieces: `Prefs` in `data/Settings.kt`, router `ui/Router.kt` + `ui/Screens.kt`,
`FlightRecorder.state` / `.events`, `Speech.say`, `SafetyFeed` as the model for a feed started with the recording,
`ui/FlightMap.kt` osmdroid pieces, `ui/SosScreen.kt` and `data/Sos.kt`).

Rules for every agent (same as Waves 1 and 2): own your new files; touch shared files (`HomeScreen`, `DebriefScreen`,
`LiveScreen`, `SettingsScreen`, `Screens.kt`, `Router.kt`, `Settings.kt`, `Speech.kt`, `RecordingService.kt`,
`AndroidManifest.xml`) only with small, clearly separated additions marked `// Wave 3, S2` (or S3, T1). New `Prefs`
fields go at the end with defaults. Pure logic in plain Kotlin with JUnit tests. Network and file work off the main
thread, never in composition. Bento look, light and dark, heavy weights, British spelling, no em-dashes. Rule 5: in
the air only short facts and simple alerts. S2, S3 and T1 show "Beta: do not rely on it" wherever they show. Never
block or slow a flight because the network is missing: queue, retry quietly, say "no signal" once.

## The live service (shared, contract fixed by the lead)

**No Supabase SDK, no Google Play Services.** Plain HTTPS to Supabase's REST endpoint (`/rest/v1/rpc/<fn>`) with
`HttpURLConnection` and `org.json`, headers `apikey: <publishable key>` and `Authorization: Bearer <publishable key>`.
The key is public by design (it ships in the app and the web page); safety comes from the database: every table has
row level security on with **no** policies, so the public key can only call the `SECURITY DEFINER` functions below.

**Who may do what.** No accounts. Each phone makes, once, a random track id (12 chars, a-z0-9, the share link) and a
random write token (32 chars) stored in `SharedPreferences`. The server stores only the token's SHA-256. Anyone with
the track id can read that track (that is the share link); only the phone with the token can write. "Stop sharing"
deletes the track on the server and makes a new id and token, so old links die. A tour group has a 6-char join code
(no 0, O, 1, I) and a guide token; only the guide token can read the whole group. Pilots in a group are readable by
the guide; their own track id stays their public link only if they shared it.

**Retention.** Positions older than 3 days are deleted (each `push_positions` call deletes that track's old rows;
`cleanup()` deletes everything older, run by pg_cron hourly if the extension is on, otherwise by the pushes). Groups
idle for 14 days are deleted. Written in the privacy note on the settings screen.

**Schema and functions:** `backend/supabase/schema.sql` (Agent A writes it, idempotent: `create ... if not exists`,
`create or replace function`), one file the owner pastes into the Supabase SQL editor once. Tables:

- `tracks(id text pk, token_hash text not null, name text, created_at timestamptz, last_at timestamptz,
  group_code text null references groups on delete set null, state text, battery int)`
- `positions(track_id text references tracks on delete cascade, t timestamptz, lat double precision,
  lon double precision, alt real, vario real, speed real, primary key (track_id, t))`
- `groups(code text pk, guide_hash text not null, name text, created_at timestamptz, last_at timestamptz)`
- `alerts(id bigserial pk, track_id text references tracks on delete cascade, kind text check in ('crash','sos'),
  t timestamptz, lat, lon, alt, cancelled_at timestamptz null)`
- `statuses` is not a table: pilot state is `tracks.state`, one of `ground`, `flying`, `landed_ok`, `need_pickup`,
  `picked_up`, `sos`, `crash`.

Functions (all `security definer`, `set search_path = public`, inputs checked: lengths, lat -90..90, lon -180..180,
at most 500 points a call, times not more than 10 min in the future; raise `exception` with a short code on failure):

| Function | Args | Returns |
|---|---|---|
| `register_track` | `p_id text, p_token text, p_name text` | `void`; creates or, with the right token, renames |
| `push_positions` | `p_id, p_token, p_points jsonb` (array of `{t (epoch ms), lat, lon, alt, vario, speed}`), `p_state text, p_battery int` | `int` rows accepted; duplicates ignored |
| `set_state` | `p_id, p_token, p_state` | `void` |
| `delete_track` | `p_id, p_token` | `void` |
| `get_track` | `p_id, p_since_ms bigint` | `jsonb {name, state, battery, last_at, points:[...], alert:{kind,t,lat,lon}|null}`; points since `p_since_ms` (at most 2000, newest kept) |
| `raise_alert` | `p_id, p_token, p_kind, p_lat, p_lon, p_alt` | `bigint` alert id; also sets `tracks.state` |
| `cancel_alert` | `p_id, p_token, p_alert bigint` | `void`; state back to `flying` or `ground` |
| `create_group` | `p_code text, p_guide_token text, p_name text` | `void`; error `code_taken` if it exists |
| `join_group` | `p_code, p_id, p_token` | `jsonb {name}`; error `no_group` |
| `leave_group` | `p_id, p_token` | `void` |
| `set_pilot_state` | `p_code, p_guide_token, p_id, p_state` | `void`; guide sets a pilot in the group (e.g. `picked_up`) |
| `get_group` | `p_code, p_guide_token` | `jsonb {name, pilots:[{id, name, state, battery, last_at, lat, lon, alt, vario, speed, alert}]}`; last position only |
| `delete_group` | `p_code, p_guide_token` | `void`; pilots' `group_code` set null |
| `cleanup` | none | `void` |

Grant `execute` on these to `anon` only; revoke all on tables from `anon, authenticated`.

**Kotlin contract** (lead writes it before the agents start, `data/LiveApi.kt`): `interface LiveApi` with one
`suspend` function per row above, model classes (`LivePoint`, `LiveTrack`, `LivePilot`, `LiveGroup`, `LiveAlert`,
`LiveState` enum named `PilotState`), `sealed class LiveResult<T>` (`Ok`, `Failed(code, offline: Boolean)`), and
`object Live { var api: LiveApi?; val configured }` that is null until the URL and key are in the build. Agent A
writes `SupabaseLiveApi`. Agents B and C code against the interface and test with a fake.

**Configuration.** The project URL and publishable key are public and are committed in `gradle.properties` as
`garud.supabaseUrl` and `garud.supabaseKey` (empty until the owner sends them), read in `app/build.gradle.kts` into
`BuildConfig.SUPABASE_URL` / `SUPABASE_KEY`, and in the web page. Empty means every live feature says "Live service
not set up yet" and stays off.

## Agent A: live tracking and the service (S2)

- `backend/supabase/schema.sql` as above, and `backend/supabase/README.md` (what each table holds, how to apply it,
  how to wipe it). **Test it** on a local PostgreSQL 16 (installed in the box: `/usr/lib/postgresql/16`; create an
  `anon` role and stub `auth` bits as needed) with `backend/supabase/test.sql` that exercises every function,
  including wrong tokens, bad input and retention. Note in the README that it was tested on plain Postgres 16.
- `data/SupabaseLiveApi.kt`: the HTTP client. Timeouts 10 s connect, 15 s read. Errors: no network or timeout =
  `Failed(offline = true)`; HTTP 4xx with the Postgres error code/message = `Failed(code)`. JSON building and parsing in
  pure functions (`LiveJson`) with tests.
- `data/LiveIdentity.kt`: makes and keeps the track id and token (`SecureRandom`), "new link" resets them.
- `data/LiveQueue.kt` (pure core + file): positions queued in `files/live-queue.jsonl` (append, crash safe, survives
  restarts, at most 20,000 points, oldest dropped first). Sender takes up to 500 at a time, removes them only after
  `Ok`. Backoff 30 s, 60 s, 2 min, 5 min cap while offline; reset on success. Tests: queue order, partial failure,
  restart, cap.
- `record/LiveFeed.kt`: started and stopped next to `SafetyFeed` in `Speech.start/stop` (one line each). While a
  recording runs and live tracking is on: one point every 30 s (configurable 15/30/60 s in settings), state `flying`
  after TakeOff; after Landing it becomes `ground` until the pilot or T1 says otherwise; battery
  % from `BatteryManager`. Sends at most every 30 s (batching), never on the main thread. Simulated flights send too,
  with the track name prefixed "TEST" so a viewer knows. Exposes `status: StateFlow<LiveStatus>` (off, not set up,
  sending, queued N, last sent at) for the live screen chip and settings.
- **Battery measured:** each flight stores battery % at start and end, and the number of live points sent, in the
  flight extras (or a small `live.json` in the flight folder); the debrief shows "Live tracking: N points sent,
  battery X% to Y%" when tracking was on.
- **Settings:** a "Live tracking (beta)" section: switch (off by default), pilot name (new `Prefs.pilotName`, also
  used by T1), interval, "Share link" (Android share sheet with the link and one line of text), "Stop sharing and make
  a new link", the privacy note (who can see it, what is stored, 3 days, nothing else sent). Live screen: a small chip
  "Live" / "Live: no signal, 12 queued" in the status row, tap does nothing in the air.
- **Web viewer:** `web/live/index.html` (one self-contained page, no build step, Leaflet from a CDN with SRI,
  OpenTopoMap tiles with the credit line): reads `#<trackId>` from the URL, calls `get_track` every 15 s, draws the
  track, the last position, height, climb, speed, battery, "last update N min ago", state, and a big red banner when
  there is an alert (crash or SOS) with the position and a Google Maps link. Bento look (Inter Tight from Google Fonts
  is fine), light and dark from the system. Mobile first. The link the app shares is
  `https://paraglidingatlas-maker.github.io/Garud/live/#<id>`. Add `.github/workflows/pages.yml` that publishes
  `web/` to GitHub Pages on pushes that change `web/**` (the owner turns Pages on once: Settings, Pages, Source
  "GitHub Actions"). Page shows "Beta: do not rely on it" and "Not an emergency service".
- Tests: JSON round trips, queue, backoff schedule, identity format, the interval logic in `LiveFeed`'s pure part.

## Agent B: crash detection (S3)

- `data/CrashDetector.kt` (pure): fed raw accelerometer readings (m/s², at the rate the service gives, about 5 to 50
  Hz), GPS speed and the recorder's phase and vario. **Armed** only after TakeOff and while recording (never on the
  ground before take-off, never in a simulated flight unless "simulate a crash" was pressed). **Impact:** a reading
  above 4 g (settable 3 to 6 g in settings; default 4). **Then still:** within 60 s after the impact, 45 s of
  stillness: ground speed under 1.5 m/s on every fix, accel magnitude within 0.15 g of 1 g on 90% of readings, and
  vario between -0.5 and +0.5 m/s. Impact followed by flying again (speed or climb) disarms the candidate. Output:
  `CrashSignal(atMs, peakG, lat, lon, alt)` once; re-arms after cancel or when flying again. A normal landing (no
  impact over the threshold) never triggers. Tests: drop then still triggers; drop then walking does not; hard
  turbulence in flight (spikes but moving) does not; normal landing does not; before take-off does not; threshold
  setting respected.
- The service needs raw readings: `RecordingService` already listens to the accelerometer at `SENSOR_DELAY_NORMAL`;
  add a tap (one line calling `CrashWatch.onAccel(x, y, z, tMs)`) next to `FlightRecorder.onAccel`, and switch the
  rate to `SENSOR_DELAY_UI` (about 15 Hz) only while crash detection is on. Note the battery cost in the review.
- `record/CrashWatch.kt`: runs the detector during a recording (started/stopped with `Speech`, one line each).
  On a signal: **countdown 60 s** (settable 30 to 120 s): alarm sound at full alarm volume (`AudioAttributes.USAGE_ALARM`,
  `ToneGenerator` or a generated tone, plus vibration pattern), spoken "Crash detected. Cancel within one minute",
  a high-priority notification with a "I'm OK" action that cancels from the lock screen, and the app brought forward
  if visible: `ui/CrashScreen.kt` (full screen, huge countdown, one huge "I'm OK" button, red only here and SOS).
  If not cancelled: (1) `Live.api.raiseAlert(kind = crash, last position)` with retries through the queue rules if
  offline (keep trying every 30 s for 30 min); (2) open the SOS screen (`Screen.Sos`) with the contact's text ready
  (the pilot or a passer-by taps send: Garud cannot send texts itself; say so); (3) keep a softer beep every 10 s so
  rescuers can find the phone, until "I'm OK". "I'm OK" after an alert was raised calls `cancelAlert` and says
  "Alert cancelled" (and sets state back). Works with live tracking off too: then the alert goes to the service only
  if the service is set up (it registers the track quietly, with no public link shared), otherwise only steps 2 and 3.
- Settings: "Crash detection (beta)" switch (off by default), threshold, countdown, "Test the alarm" (plays 3 s), and
  a line on what it does and does not do. Simulated flight: a "Simulate a crash" button on the settings section
  that, during a simulated flight, injects an impact and stillness so the whole chain can be seen (alert sent as
  TEST, SOS text starts TEST ONLY).
- Permissions: `VIBRATE` (normal). No full-screen intent permission (Play restricts it): use a high-priority alarm
  channel notification instead, and the screen when the app is in front.
- Tests: detector cases above, countdown state machine (`data/CrashCountdown.kt`, pure: start, tick, cancel, expire,
  alert raised, cancel after alert) with a fake `LiveApi`.

## Agent C: tour mode (T1)

- Roles: **guide** and **pilot**. `data/Tour.kt` (store + pure helpers): join codes (6 chars from
  `ABCDEFGHJKLMNPQRSTUVWXYZ23456789`), saved role, group code, guide token (guide only), group name.
- **Guide:** `ui/TourScreen.kt` (`Screen.Tour`), opened from a new "Tour" tile on home (and Settings). "Start a tour
  group": name (e.g. "Kerio Valley, Jan 2027"), makes the code (retry on `code_taken`), shows it big with a share
  button ("Join my Garud group: CODE"). Guide view `ui/TourGuideScreen.kt` (`Screen.TourGuide`): map (osmdroid, same
  tiles as `FlightMap`) with every pilot as a labelled dot coloured by state, plus a list sorted by urgency (crash,
  SOS, need pickup, no update for 5 min while flying, flying, landed OK, picked up, on the ground): name, height,
  climb, last update age, battery, distance and bearing from the guide's phone. Polls `get_group` every 15 s while
  open (and every 30 s from `TourWatch` below). Tap a pilot: centre the map, buttons "Navigate" (opens a maps app at
  the position with a `geo:` intent), "Call" if the pilot added a number (optional, local only, not sent), "Mark
  picked up" (guide sets that pilot's state: through `set_pilot_state`, which Agent A writes). "Retrieve
  list": pilots who need pickup, in order of distance, with "Navigate". "End the group" deletes it.
- **Guide in the air:** if the guide records a flight while a group is active, `record/TourWatch.kt` (started with
  `Speech`, one line) polls the group every 30 s and, on a new crash or SOS alert or a "need pickup", posts a
  high-priority notification and says it ("Alert: Anna, crash detected"). Safety alerts only in the air (rule 5).
- **Pilot:** "Join a group" on the Tour screen: type the code, shows the group name, "Leave". While in a group, live
  tracking is on for every flight (the pilot is told, and can leave the group to stop). After landing, the after-landing
  card (`ui/AfterLanding.kt`) gets two big buttons "Landed OK" and "Need pickup" (sets state; works offline through
  the queue's retry). A pilot's "SOS" in the SOS screen also sets state `sos` and raises an `sos` alert when in a
  group or tracking (one small hook in `SosScreen`: call `Live.api.raiseAlert(sos)` when the hold-to-send fires).
- Demo: with demo mode on and no service, the guide view can show a sample group of four invented pilots (Kerio
  Valley) moving on the map, marked "sample", so the screen can be checked without anyone flying.
- Tests: code generation and check, urgency sort, distance and bearing, state transitions, "no update" detection,
  sample group motion.

## Integration (lead)

Merge order A, B, C into `wave3`. Expected clashes: `Settings.kt` (new prefs), `SettingsScreen.kt` (three new
sections), `Speech.kt` (three start/stop lines), `RecordingService.kt`, `Screens.kt` / `Router.kt`, `HomeScreen.kt`
(Tour tile), `AndroidManifest.xml`. Paparazzi shots of every new screen in light and dark, then removed. Cold review
agent over the merged wave (privacy, security of the SQL functions, battery, false crash alarms, offline
behaviour), then fixes, then merge to `main`.

## What the owner does

1. Create the Supabase project (D1) and send the Project URL and publishable key.
2. Paste `backend/supabase/schema.sql` into the SQL editor and press Run (link and steps sent when ready).
3. Turn on GitHub Pages for the viewer page (link and steps sent when ready).

## Owner checklist for the Wave 3 build

Settings: Live tracking on, pilot name, Share link to yourself, open it in the phone's browser. Simulated flight: the
link shows the track moving (refresh every 15 s), state flying, then landed. Airplane mode for two minutes in a
simulated flight: chip shows queued points, then they arrive. Crash detection on, during a simulated flight press
"Simulate a crash": alarm, countdown, "I'm OK" cancels; let it run out once: the link shows a red crash banner and
the SOS screen opens with a TEST ONLY text. Tour: start a group on the phone, join it from a second phone if
possible (or see the sample group in demo mode).

## What was built and changed in review (24 Dec 2026, chat 6)

Builders A (S2), B (S3), C (T1) in worktrees, lead merge (one live identity `LiveIdentity` for all three; tour pilots
always tracked through `LiveFeed.forceOn`; SOS raises an alert when tracking is on or in a group). 306 tests after
merge. Cold review: 1 must-fix (an SOS or crash alert could stay stuck on the track for good), 13 should-fix. Two fix
agents:

- Server and live feed: `cancel_alerts`, state reset in cleanup, sane cancel order; `cleanup()` no longer callable by
  anon, advisory lock, batches; caps (300 new tracks / 50 groups an hour, error `busy`); guide-only `remove_pilot`;
  `get_group` returns a per-group handle (16 hex of SHA-256 of code:id) instead of the pilot's track id, plus
  `joined_at`; queue drops 10% at its cap and confirms by value; one mutex for all sends; "new link" clears the queue
  and fires `LiveIdentity.onNewIdentity` (wired to `Tour.onIdentityChanged`, which re-joins the group); privacy note
  covers crash and SOS alerts; web page pauses while hidden. SQL tested on local Postgres 16.
- Crash, tour, SOS: open alert ids kept on the phone (`data/OpenAlerts.kt`) and closed with `cancelAlerts` at "I'm OK",
  on the new "I'm OK: cancel the alert" button and quietly at the next recording; no real SOS alert from a simulated
  flight. Detector: impact counts only with sink over 1 m/s or speed over 4 m/s in the 5 s before; still window allows
  20% restless fixes or 30 m spread, needs height steady (range under 5 m), searched for up to 3 minutes; accelerometer
  at SENSOR_DELAY_GAME (about 50 Hz) while crash detection is on, re-registered when the setting changes. Guide view and
  crash screen loops run only while visible. Notification permission asked when crash detection is switched on.
  Alarm volume restored at next start. Leave retried offline.
- Screenshot check (Paparazzi, 64 shots, removed again): live chip moved to its own line under the in-flight status
  row; solid red hold-to-send button; map labels no longer overlap; titles wrap to two lines.

326 tests, lint clean. Not yet run against the real Supabase project: needs the publishable key and the schema pasted
in. Known: crash detection at 50 Hz costs some battery (not measured); `register_track` cap can delay a crash alert's
quiet registration during an abuse flood.
