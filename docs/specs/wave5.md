# Wave 5: ready for real pilots (design note)

Written 24 Dec 2026, chat 8. Implements R1 to R10 in `docs/ROADMAP.md` (from `docs/MARKET_REVIEW.md`, Wave 5). The
owner said "start wave 5" (24 Dec 2026); that approves demo mode off by default for new installs. Builds on Waves 0
to 4 (see `docs/specs/wave2.md` to `wave4.md` for the shared pieces: `Prefs` in `data/Settings.kt`, router
`ui/Router.kt` + `ui/Screens.kt`, `FlightRecorder.state` / `.events`, `EventDetector` in `data/FlightEvents.kt`,
`FlightJournal`, `FlightStore` / `FlightFiles`, `IgcRead`, `Igc`, `Speech`, `SupabaseLiveApi`, `Sites`, `Places`).

## Lead pre-work (already on main before the builders start)

So the four builders do not collide in the shared files, the lead has already added:

- **Prefs fields** (end of `Prefs`, with keys and reading): `welcomeDone`, `preflightCheck` (true), `autoStop` (true),
  `reportsChoice` (0 ask, 1 send, -1 never), `gloveMode`, `volumeKeysPage`, `contrastInFlight` (all false).
  `demo` now defaults to **false**. Migration: an install from before Wave 5 (its prefs hold `samplesOffered`) keeps
  demo on unless changed and skips the welcome; `Settings.load` writes `demoMode` and `set.welcomeDone` on the first
  load so later writes cannot flip a new install into an old one. `DemoMode.on` starts false.
- **Routes** (`Screen.Welcome`, `Preflight`, `BatteryGuide`, `Import`, `Backup`, `Logbook`, `EditFlight(id)`,
  `Feedback`) with their lines in `ScreenHost`, pointing at **stub composables** in the files each builder owns
  (replace the stub, keep the signature; adding parameters with defaults is fine, tell the lead).
- **HomeScreen parameters** `onWelcome`, `onPreflight`, `onLogbook`, `onImport`; **SettingsScreen parameters**
  `onBattery`, `onImport`, `onBackup`, `onFeedback`, `onWelcome`. All wired in `ScreenHost`.
- **`ui/Permissions.kt`**: `Perms.flight()`, `Perms.strap()`, `Perms.has`, `Perms.openAppSettings`,
  `Perms.refusedForGood`, and `rememberPermissionAsk(perms) { ok -> }` whose `ask()` shows Android's dialog or,
  once Android will no longer show it, opens the phone's settings (`refusedForGood` says which, for the button text:
  "Allow location" vs "Open phone settings"). Use it for every permission ask in this wave.

## Rules for every agent (same as Waves 1 to 4)

Own your new files; touch shared files (`HomeScreen`, `Bento.kt`, `LiveScreen`, `SettingsScreen`, `Screens.kt`,
`Router.kt`, `Settings.kt`, `FlightRecorder`, `RecordingService`, `FlightFiles`, `FlightStore`, `MainActivity`,
`AndroidManifest.xml`, `app/build.gradle.kts`) only with small, clearly separated additions marked `// Wave 5, Rn`.
Do not add new `Prefs` fields without need; if you must, put them at the very end and say so in your report. Pure
logic in plain Kotlin with JUnit tests. File work off the main thread, never in composition. Bento look, light and
dark, heavy weights, orange actions, red for SOS only, British spelling, no em-dashes, short factual text. Rule 5: in
the air only short facts and simple alerts. Never slow the recorder. Settings additions go in their own `Section`
(own composable in your own file where possible, called with one line from `SettingsScreen`).

Build in the worktree: copy `/home/user/Garud/local.properties` in first, then
`gradle --no-daemon -Dorg.gradle.jvmargs=-Xmx1536m -Pkotlin.compiler.execution.strategy=in-process testDebugUnitTest
lintDebug` (four agents share 4 cores and 15 GB: never run two gradle builds at once yourself). All tests and lint must
pass before you finish. Commit on your branch (never `git add -A` without checking `git status`; never commit
`local.properties`). Report: files changed, choices you made, anything the lead must wire or check.

---

## Agent A: first run and home (R1, R2, R9)

**R1 First run** (`ui/WelcomeScreen.kt`, `HomeScreen`):
- `HomeScreen` opens `onWelcome()` once when `!Settings.state.value.welcomeDone` (LaunchedEffect, not on every
  recomposition). New installs no longer get sample flights added by themselves (old installs keep theirs; keep the
  `samplesOffered` marker writing so the migration still recognises old installs).
- Three cards, swiped or "Next", with "Skip" on each (skip sets `welcomeDone`):
  1. **What Garud does**: records your flight, measures your body with a chest strap, and turns both into a
     debrief. Your flights stay on your phone. One line: works with your existing vario; import its IGC files (R5).
  2. **Permissions, with the reason for each**, each with its own button using `rememberPermissionAsk`: precise
     location ("to record your track and climb; only while recording"), notifications ("shows that recording is on;
     Android needs it to keep recording with the screen off"). Bluetooth is asked later, on the strap screen. A
     refused permission shows "Open phone settings" (from `refusedForGood`). Allowed ones show a green tick.
  3. **Before your first flight**: SOS contact (opens `onSos`), wing (opens `onSettings`), and two choices: "Try a
     simulated flight" (turns demo mode on and starts `DemoFlight.start`; say it is invented and how to turn demo
     off) and "Add sample flights to look around" (`DemoFlights.addSamples` on IO). "Done" sets `welcomeDone` and
     goes back.
- Settings > Demo gets "Show the welcome cards again" (`onWelcome`).
- The home "Location is switched off" and permission notices: when location is refused for good, the notice gets an
  "Open phone settings" button.

**R2 Start in every layout**: add `TileId.START` to the MORNING and LANDED defaults (M size, near the top). For a
saved layout without START (a pilot removed it, or a layout saved before this build), show a full-width orange
"Start flight" button under the moment switch when not editing. In demo mode it reads "Start simulated flight".
Tapping Start: demo on → `DemoFlight.start` as now; demo off → `onPreflight()` when `prefs.preflightCheck`, else
the current permission and `startFlight()` path (keep the permission ask through `rememberPermissionAsk`). Agent B
builds the pre-flight screen; do not build it.

**R9 Calmer home**: when demo mode is off and not editing, hide tiles that have no data: SLEEP (always, no source),
HRV and READY when there is no readiness baseline yet, FOCUS when there are no real flights, WIND and WINDOW while no
forecast is saved, PULSE when no strap is connected (the STRAP tile stays, it is the way in). Write the rule as a pure
function `HomeTiles.visible(layout, facts): Layout` in a new file with unit tests. Edit mode shows everything.
Logbook higher: right after the grid, the five latest flights with "All flights (N) ›" (`onLogbook`) and
"Import" (`onImport`). Then goal/SOS, sites, gear/retrieve. Remove pills that duplicate a visible tile ("Check
readiness" when READY shows, "Monthly stats" when MONTH shows); keep Map. Keep `FlightRow` as it is (Agent D builds a
new row with units; the lead swaps it in). Move the logbook read off composition (`FlightStore.list` on IO with
`produceState`; known follow-up from Wave 1).

Tests: `HomeTilesTest` (each hiding rule, edit mode shows all, START added for layouts without one if you do it in
the pure function), Settings migration (`Prefs.fromMap` old install vs new install, demo and welcome).

## Agent B: recording that survives and armed mode (R3, R4, Stop in the notification)

**R3a Pre-flight check** (`ui/PreflightScreen.kt`, keep the stub's signature): live rows, each green, amber or red
with one line: location permission and GPS on; **GPS accuracy** (start the location provider here, show "± N m",
green under 10 m, amber under 30 m, red otherwise or no fix after 60 s); **barometer** (present and reading; "none:
climb from GPS, slower"); **strap** (connected with pulse, or "not connected: no body data", a button to the strap
screen; amber not red); **battery** (percent, charging; red under 20%); **battery saving** (green when
`PowerManager.isIgnoringBatteryOptimizations`, else amber with "Fix" to `onBattery`); notifications allowed. Big
orange **Start flight** (allowed whatever the rows say, never blocked) and **Arm: start at take-off** (R4). Ask
permissions with `rememberPermissionAsk(Perms.flight())`. Stop the location listener when leaving. Pure grading in
`data/Preflight.kt` with tests.

**R3b Battery guide** (`ui/BatteryGuideScreen.kt`): plain steps for Samsung (Settings > Battery > Background usage
limits > Never sleeping apps > add Garud; and App info > Battery > Unrestricted), and for other phones (App info >
Battery > Unrestricted / Don't optimise). Buttons: "Open battery settings" (`ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`,
falling back to app details), "Open Garud's app info". Shows the current state (`isIgnoringBatteryOptimizations`).
Do NOT use `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (Play policy). A Settings section "Recording" (own composable in
your file) with the battery state and button, "Pre-flight check before a flight" (`preflightCheck`) and "Stop by
itself after landing when armed" (`autoStop`).

**R3c Restart and resume after a kill** (`RecordingService`, `FlightRecorder`, `FlightJournal`, `MainActivity`):
- The journal gets a small `active.json` (start time, demo flag, armed state, take-off time if any) written at start
  and removed at a normal finish.
- `onStartCommand` returns `START_STICKY` for real recordings (not for the simulated flight). When Android restarts
  the service (null intent) and a journal is active with its last fix under 15 minutes old, the service **resumes**:
  `FlightRecorder.resume(contents)` loads the journal's samples, beats and extras back (state, path, event detector
  phase, take-off point) and appends to the same journal, so one flight is saved with a gap, not two. Older than 15
  minutes: recover it as today and stay stopped.
- On app open (`MainActivity` recover step): if a journal is active and fresh and the service is not running, restart
  the service in resume mode (if location is still allowed) instead of saving it; otherwise recover as now. A toast
  says "Recording resumed after Android stopped it". Record a `FlightEvent.Marker` "Recording resumed" at the gap.
- Tests: journal round trip with `active.json`; resume puts samples, events and take-off back; a resumed flight saves
  as one flight whose samples are in time order; stale journal goes to recovery; recovery skips an active fresh one.

**R3d Visible errors**: `LiveState` gets `problem: String?`. Set it when GPS is switched off mid-flight
("Location is off: turn it on to keep recording"), when no fix for 30 s after having one ("No GPS fix for 40 s"),
when the barometer stops sending, and clear it when fixed. The notification text shows it too. `LiveScreen` shows it
as an orange line in the status row area (one small addition; Agent D also edits LiveScreen, keep yours separate and
marked). If `startForeground` fails, the service records why and the home screen shows "Could not start recording:
…" (via a `StateFlow` in `RecordingService` companion or `FlightRecorder`).

**R4 Armed mode** ("start at take-off"):
- "Arm" from the pre-flight screen starts the service in armed mode: GPS, barometer and the event detector run, the
  notification says "Garud is armed: recording starts at take-off", nothing is kept beyond a rolling 2-minute
  buffer. `LiveState` gets `armed: Boolean` (`recording` stays true so the in-flight screen shows; voice, vario sound,
  live tracking, crash watch and reminders stay off while armed: check every place that keys off `recording` and gate
  it on `recording && !armed` where it matters; list them in your report).
- While armed the in-flight screen shows a simple armed card instead of the pages: "Armed. Recording starts at
  take-off", GPS state, a big "Start now" and "Disarm" (hold). Build it as `ArmedCard(live, onStartNow, onDisarm)` in
  your own file; `LiveScreen` shows it when `live.armed` (one marked line).
- Take-off detected (`FlightEvent.TakeOff` from the existing detector) → recording proper begins, keeping the last
  60 s before take-off, vario sound and voice start, `armed` false, a short sound or "Take-off" voice line as today.
- With `autoStop` on: after `FlightEvent.Landing`, 60 s more on the ground (speed under 2 m/s, no climb) → finish and
  save as a normal landing; the debrief opens as now. A flight started by hand never stops by itself.
- Armed for 4 h without take-off → disarm, notification "Armed for 4 h without take-off: stopped".
- Pure logic in `data/Armed.kt` (state machine: ARMED → FLYING → LANDED_WAIT → STOP, buffer trimming, timeouts) with
  tests, including the simulated flight data (`DemoFlight`/`DemoFlights` samples run through it: take-off found,
  pre-take-off buffer kept, stop after landing).
- The simulated flight can be started armed too (demo mode): useful to test on the phone.

**Stop in the notification (R10 part)**: the recording notification gets a "Land and save" action. First tap
changes the notification to "Tap Land and save again within 5 s to save"; a second tap within 5 s finishes. Armed
notification gets "Disarm".

## Agent C: import, backup and export (R5, R6)

**R5 Import flights** (`ui/ImportScreen.kt`, `data/FlightImport.kt`):
- "Choose IGC files" (`ACTION_OPEN_DOCUMENT`, multiple) and "Choose a folder" (`ACTION_OPEN_DOCUMENT_TREE`, walks
  sub-folders for `.igc`, case-insensitive). Runs on IO with progress "12 of 40", then a result list: imported,
  already in the logbook (same take-off time within 30 s and same place), not readable (with the reason).
- Parsing in pure Kotlin on top of `IgcRead`: dates from `HFDTE` in both forms (`HFDTE170525` and
  `HFDTEDATE:170525,01`), flights over midnight UTC, B records with and without pressure altitude (pressure wins
  for altitude when present and plausible), extension fields (I record) ignored, invalid fixes (`V`) skipped, pilot
  (`HFPLTPILOTINCHARGE`) and glider (`HFGTYGLIDERTYPE`) read from the header. Ground speed from positions, vario from
  altitude (smoothed the same way the recorder does), heart rate null. Events from `EventDetector.run` so airtime,
  thermals, XC score, stats and gear hours work.
- Saved through `FlightStore` as a normal flight folder; `FlightMeta` gets `source` ("garud" default, "import") and
  `sourceName` (file name), read back with defaults for old flights. The **original IGC file is kept byte for byte**
  as `flight.igc` (its security record stays valid for XContest); Garud's own derived CSVs as for recorded flights.
  Flight id from the take-off time like recorded flights, so a duplicate cannot be written twice.
- Wing: if the IGC glider type matches the current wing name (loose match), the flight counts for it; otherwise the
  import screen asks once per import "Count these flights for <wing>?" (default no), stored in meta (`wing` set or
  null). Gear hours must add imported flights only when counted.
- The debrief must say "Imported from <file>" and hide what an import cannot have (pulse, voice notes) without
  errors; check `DebriefScreen`, `StatsScreen`, `GearScreen`, XC score cache with an imported flight.
- Test files in `app/src/test/resources/igc/`: write realistic samples in the styles of XCTrack (I record with
  extensions, `HFDTEDATE:`), SeeYou Navigator, Flymaster (`HFDTE` short form, pressure altitude), one crossing
  midnight UTC, one with invalid fixes, one broken file. Tests: each parses, times and dates right, duplicate found,
  original bytes kept, events found, a round trip through `FlightFiles.read`.

**R6 Backup and export** (`ui/BackupScreen.kt`, `data/Backup.kt`):
- **Android backup**: `allowBackup="true"` with `android:dataExtractionRules` (Android 12+) and
  `android:fullBackupContent` (older) XML: include `files/flights/` and the `garud` shared prefs; exclude
  `files/in-flight/`, caches, map tiles, terrain and airspace downloads, voice note audio over the size limit if
  needed, and any live-service identity or tokens (find where `LiveIdentity` keeps them; if they are in the `garud`
  prefs, move them to their own prefs file with a migration, or exclude by domain). Note: Android caps app backup at
  25 MB; say on the screen that Android backup is best effort and the zip is the sure way.
- **Export all**: one zip (`ACTION_CREATE_DOCUMENT`, "garud-flights-2026-12-24.zip") with every flight folder as is,
  plus `settings.json` (Prefs without the OpenAIP key and live tokens) and a `README.txt` (what is inside). Progress,
  off the main thread, streamed (no whole-zip in memory).
- **Restore from a zip**: `ACTION_OPEN_DOCUMENT`; validates every entry (no `..`, no absolute paths, only known
  flight file names under `flights/<id>/`, size caps), adds flights not already in the logbook, never overwrites one;
  optional "Restore settings too" (default off). Result: "Added 31 flights, 9 already here".
- Sample flights are left out of the export unless "Include sample flights" is ticked.
- Settings gets a "Your flights" section (own composable in your file): Import flights (`onImport`), Backup and
  export (`onBackup`).
- Tests: export then restore into an empty folder gives the same files byte for byte; zip-slip entries refused;
  duplicates skipped; settings without secrets.

## Agent D: logbook, crash reports, glove and sunlight mode (R7, R8, R10)

**R7 Better logbook** (`ui/LogbookScreen.kt`, `ui/EditFlightScreen.kt`, `ui/LogbookRow.kt`, `data/Logbook.kt`):
- `FlightNotes` gets `site: String?`, `wingName: String?`, `text: String` (default empty), read with defaults from
  older notes. Site name filled when missing: nearest Atlas site take-off (`Sites`) within 2 km of the first fix, else
  nearest saved `Place` within 2 km, else blank; computed on IO when the logbook loads and stored so it is done once.
  Wing: `FlightMeta.wing` name unless edited.
- `LogbookRow(entry)`: public composable, date, site, wing, airtime, distance and max height **in the pilot's units**
  (`LocalUnits`), pulse if any, "Sample" and "Imported" badges. The lead will swap the home list to it.
- `LogbookScreen`: search box (site, notes, wing, date text), filter chips (year, site, wing, with pulse, samples
  hidden or shown), totals for the filtered set (flights, hours, distance). Tap opens the debrief; long-press or "Edit"
  opens `EditFlightScreen`. "Import" button (`onImport`). Large lists: index built on IO once, filtering in memory.
- `EditFlightScreen`: site (with "nearest" suggestions), wing (current wing, past wings from flights, or typed), notes;
  saved with `FlightStore.updateNotes`. A small "Edit" button on the debrief opens it (one marked line in
  `DebriefScreen`; add `onEdit` to its parameters with a default and wire it in `ScreenHost`).
- IGC header: `Igc.write` gains `pilot` and `glider` (and `HFGIDGLIDERID` blank), filled from `Prefs.pilotName`
  (or "Pilot" when blank) and the wing name at save and share time. Recorded flights only; imported IGC files are
  never rewritten. `IgcCheck` must still pass.
- Pure filter and search in `data/Logbook.kt` with tests (search matches, filters combine, totals, site lookup).

**R8 Crash reports and feedback** (`data/Reports.kt`, `ui/FeedbackScreen.kt`, `MainActivity` one line):
- An uncaught exception handler (installed first thing in `MainActivity.onCreate` and in `RecordingService.onCreate`,
  chaining to the previous handler) writes `files/reports/crash-<time>.txt`: stack trace, thread, app version, Android
  version, phone model, whether recording; **no location, no names, no numbers** (scrub anything that looks like a
  coordinate or phone number from the message).
- Next app open with a crash file: if `reportsChoice == 0`, a Bento card on home (Agent A owns home: put the card in
  your own file as `CrashReportCard()` and the lead adds one line) "Garud closed unexpectedly last time. Send the
  report to the developer?" Send once / Always send / Don't send. `1` sends quietly; `-1` deletes.
- Sending: Supabase RPC `report_problem(p_install text, p_kind text, p_app text, p_os text, p_device text, p_text
  text)` through the same plain HTTPS client as `SupabaseLiveApi` (reuse its URL, key and HTTP helper; do not add an
  SDK). `p_install` is a random id kept in its own prefs (not the live identity). Kinds `crash` and `feedback`. Text
  capped at 20 000 characters. Failed sends stay in the folder and are tried on the next open, at most 20 files kept.
- **SQL**: write the table and function into `backend/supabase/schema.sql` (section "Wave 5, R8") in the style of the
  existing functions: table `public.reports` (id bigserial, install text, kind text, app text, os text, device text,
  body text, created_at timestamptz default now()), RLS on with no policies, a security-definer function with input
  checks and a rate limit (`_garud_check_rate`, at most 10 an hour per install), granted to `anon`; cleanup removes
  reports older than 90 days (extend `_garud_cleanup`; was 180, shortened at review). Test it on local Postgres 16 if it is in the box (the Wave 3
  notes say how); the lead applies it to the live project.
- `FeedbackScreen`: a text box, "Include the app log" (own process `logcat -d` last 500 lines, scrubbed the same way;
  shown before sending), Send. Opened from Settings ("Send feedback", one line, `onFeedback`) with a Settings section
  "Crash reports" (the choice as a toggle).

**R10 Glove and sunlight mode** (`LiveScreen` with marked additions, `ui/GloveUi.kt`, `MainActivity`):
- **Lock**: a lock button in the in-flight status row. Locked: page swipes and taps do nothing except a large
  "Hold to unlock" (1 s) and SOS (SOS always works, locked or not). The lock is off at each start.
- **Glove mode** (`gloveMode`): SOS, mute and the page tabs at least 64 dp tall with large text; hold to land stays.
- **Volume keys change page** (`volumeKeysPage`): while recording (not armed), volume up/down go to the next and
  previous page (works while locked too). `MainActivity.onKeyDown` sends to a `SharedFlow` in your file that
  `LiveScreen`'s pager listens to; when the setting is off the keys change the volume as normal.
- **High contrast in flight** (`contrastInFlight`): pure black on white (light) or white on black (dark) for the
  in-flight screen, no grey text, heavier weights, stronger green and orange. A `bentoContrast(dark)` colour set
  in your file, used by `LiveScreen` only.
- Settings section "In flight" (own composable): the three switches.
- Tests: the page-change logic (wrap or stop at ends, ignored when armed or setting off) and the contrast colours
  meet 7:1 for text on tiles (compute contrast ratio in a test).

---

## Lead merge plan

Merge order A, B, C, D into branch `wave5`. Expected clashes: `HomeScreen` (A's layout and Start against B's
`onPreflight`; D's `CrashReportCard` and `LogbookRow`), `LiveScreen` (B's problem line and armed card against D's
lock, glove and contrast), `RecordingService` (B only), `FlightFiles` (C's meta source against D's notes fields),
`SettingsScreen` (one section line each), `MainActivity` (B's resume, D's handler and volume keys). Then: full tests and
lint, cold review agent, fix agents, Paparazzi check of every new screen in light and dark (welcome cards, pre-flight
check, battery guide, armed card, import result, backup, logbook, edit flight, feedback, crash card, locked flight
screen, glove and contrast), apply the R8 SQL to the live project with the Supabase tools and test it with curl,
merge to `main`, build, send the file to the owner with the checklist below.

## What happened at merge and review (chat 8)

- Lead merge: logbook rows (`LogbookRow`, the pilot's units) and `CrashReportCard` on home; volume keys off while
  armed; coarse location asked with fine; permission refusal markers in their own prefs file (`garud.perms`).
- Two cold reviews (recording side, data side). Recording fixes: an armed "flight" that is really the lift or the
  drive up (under 3 min, under 50 m from the take-off point and under 1 km, or a ride that ends 100 m+ above take-off
  without dropping 50 m) goes back to armed instead of saving and stopping; SOS on the armed card; after a restart by
  Android with no GPS for 60 s the service stands down and posts "Recording stopped by Android: open Garud to
  continue"; slow accelerometer while armed; no-barometer warning under Arm; the service loads settings itself
  (`RecordingService.onCreate`); orphaned resume and dropped-start fixes; "saved" marker so a flight is never saved
  twice; one clock for beats and samples; lock reachable under a banner.
- Data fixes: live tokens moved out of the backed-up prefs at every app start (deleted on a restored phone); reports
  dropped only on bad input, feedback says "Sent" only when accepted; **Android backup now holds settings, places,
  tasks, gear log and readiness only, not flights** (25 MB cap; the zip keeps flights); a flight without samples.csv
  opens from its IGC; zip carries gear, places, readiness and tasks; imported IGC shared byte for byte; gear hours
  for imports follow the pilot's answer; stricter wing match; broken notes never overwritten; better scrubbing;
  atomic restore; logbook search precomputed.
- Live Supabase: migration `garud_reports` applied (owner approved, 24 Dec 2026): table `reports` (RLS on, no
  policies), `report_problem` granted to anon, limits 10/h per install, 1000/h and 5000/day overall, refuse at 50 000
  rows, kept 90 days. Checked with curl (accepted, bad input refused, table closed); test row deleted. The live
  function counts rows with `count(*) >= 50000`; schema.sql uses `offset 49999`: same result.
- Paparazzi check of every new screen in light and dark (welcome cards, pre-flight, battery guide, armed card,
  problem line, locked, glove, contrast, import, backup, logbook, edit flight, feedback, crash card): all fine.
- 486 unit tests, lint no errors.

## Owner checklist (build after 0.1.39)

1. **Demo mode:** your phone keeps its demo setting and does not show the welcome. Settings > Demo > "Show the
   welcome cards again": swipe the three cards, allow location and notifications, try "Add sample flights".
2. **Home:** Start is there in Morning, At launch and Just landed. With demo off, empty tiles (sleep etc.) are gone.
   Logbook sits under the tiles with "All flights" and "Import".
3. **Pre-flight check** (demo off, Start): GPS accuracy turns green outdoors, barometer, strap, battery, battery
   saving ("Fix" opens the Samsung guide: do the two steps it lists).
4. **Armed mode** (best tested with demo on: Settings > Recording > "Simulated flight, armed"): armed card with SOS,
   recording starts at take-off, stops by itself after landing. Real test later: arm on launch, not before the lift.
5. **Notification:** during a flight pull down the shade, "Land and save" twice within 5 s saves.
6. **Restart test (important):** start a real recording outdoors, then swipe Garud away from recent apps. Wait a
   minute, open Garud: the recording should carry on ("Recording resumed…") and save as one flight.
7. **Import:** Logbook > Import > choose an IGC file from XCTrack or your old vario (or a folder). Open its debrief.
8. **Backup:** Settings > Your flights > Backup and export > Export all flights; save the zip to Drive. Restore it
   (nothing should be added twice).
9. **Logbook:** All flights: search, filters, Edit (site, wing, notes). Share an IGC and check the pilot name.
10. **In flight:** Settings > In flight: glove mode, volume keys change page, high contrast; in a simulated flight
    lock the screen (padlock), unlock by holding.
11. **Feedback:** Settings > Send feedback: send one line (I will see it in the database).
