# Waves 6 and 7: in the air, judgement and progress (design note)

Written 24 Dec 2026, chat 10. The owner picked "Waves 6 and 7 together" (24 Dec 2026) from `docs/MARKET_REVIEW.md`.
Builds on Waves 0 to 5 (see `docs/specs/wave2.md` to `wave5.md` for the shared pieces: `Prefs` in
`data/Settings.kt`, router `ui/Router.kt` + `ui/Screens.kt`, `FlightRecorder.state` / `.events`, `EventDetector` in
`data/FlightEvents.kt`, `FlightJournal`, `FlightStore` / `FlightFiles`, `IgcRead`, `Igc`, `Speech`, `Readiness`,
`Weather` / `WeatherStore`, `Sites`, `Places`, `Gear`, `Circles`, `Stress`, `Moments`, `Permissions`).

Ids follow the review: 6.1 to 6.7 and 7.1 to 7.7. Six builders, A to F.

## Lead pre-work (already on main before the builders start)

- **Routes** with their lines in `ScreenHost`, pointing at **stub composables** in the files each builder owns
  (replace the stub, keep the signature; adding parameters with defaults is fine, tell the lead):
  `Screen.ExtVario` (`ui/ExtVarioScreen.kt`, A), `Altimeter` (`ui/AltimeterScreen.kt`, A), `FlightPages`
  (`ui/FlightPagesScreen.kt`, B), `HealthLink` (`ui/HealthLinkScreen.kt`, C), `GoNoGo` (`ui/GoNoGoScreen.kt`, D),
  `Limits` (`ui/LimitsScreen.kt`, D), `Flyable` (`ui/FlyableScreen.kt`, D), `Confidence` (`ui/ConfidenceScreen.kt`, F),
  `Licence` (`ui/LicenceScreen.kt`, F), `Manoeuvres(id)` (`ui/ManoeuvresScreen.kt`, E), `SivLog`
  (`ui/SivLogScreen.kt`, E). The stubs call `StubScreen` in `ui/Wave67Stub.kt`, which the lead deletes at merge.
- **HomeScreen parameters** `onGoNoGo`, `onFlyable`, `onConfidence`, `onSivLog`, `onLicence`; **SettingsScreen
  parameters** `onExtVario`, `onAltimeter`, `onFlightPages`, `onHealthLink`, `onLimits`, `onLicence`;
  **DebriefScreen parameter** `onManoeuvres`. All wired in `ScreenHost`; nothing calls them yet.
- **`data/BatteryNow.kt`**: `BatteryNow(percent, charging, hoursLeft, lowPower)` and `BatteryWatch.state`. Agent C
  publishes it; Agent B's "Battery" box and anyone else only read it.
- **`/home/user/gbuild.sh`**: runs gradle with the right memory settings, at most three builds at once on the box.

## Rules for every agent (same as Waves 1 to 5)

Own your new files; touch shared files (`HomeScreen`, `Bento.kt`, `LiveScreen`, `SettingsScreen`, `DebriefScreen`,
`PreflightScreen`, `Screens.kt`, `Router.kt`, `Settings.kt`, `FlightRecorder`, `RecordingService`, `FlightFiles`,
`FlightStore`, `Readiness`, `Backup`, `MainActivity`, `AndroidManifest.xml`, `app/build.gradle.kts`) only with small,
clearly separated additions marked `// Wave 6, 6.n` or `// Wave 7, 7.n`. New `Prefs` fields go at the **very end** of
`Prefs`, in your own block with a comment naming your agent, with their keys in `toMap` and reading in `fromMap` in
the same order (the lead merges the blocks); list them in your report. Pure logic in plain Kotlin with JUnit tests.
File work off the main thread, never in composition. Bento look, light and dark, heavy weights, orange actions, red
for SOS only, British spelling, no em-dashes, short factual text. **Rule 5:** in the air only short facts and simple
alerts, never coaching. Never slow the recorder (no allocation-heavy work per sample; anything over the whole track
runs at most every few seconds off the main thread). Settings additions go in their own `Section` composable in
your own file, called with one line from `SettingsScreen`. No Google Play Services. Anything that judges safety or
the pilot's state says **"beta"** and **"a guide, you decide"**, and shows its confidence.

New files kept inside a flight's folder must be added to the restore allow-list in `data/Backup.kt` (Wave 5, R6
validates every zip entry against known names). New app-wide files that should survive a phone change go in the
Android backup rules (`res/xml/` data extraction and backup rules) like settings, places and the gear log.

Build in your worktree with `/home/user/gbuild.sh testDebugUnitTest lintDebug` (it copies `local.properties` in,
and waits for a free slot; never call gradle directly). All tests and lint must pass before you finish.
`XcScoreTest.liveBudgetIsFastOnAFourHourTrack` is a timing test that can fail when several builds share the box:
rerun it alone before treating it as yours. Commit on your branch (check `git status`; never `git add -A` without
looking; never commit `local.properties`). Report: files changed, Prefs fields added, choices you made, anything
the lead must wire, check or ask the owner.

---

## Agent A: Bluetooth vario and altimeter setting (6.1, 6.4)

**6.1 Bluetooth vario input** (`record/ExtVario.kt`, `record/NmeaVario.kt` (pure parsing), `ui/ExtVarioScreen.kt`):
- Connect to a Bluetooth vario and use its pressure and climb instead of the phone's barometer: XC Tracer, BlueFly,
  Skytraxx, Flytec/Bräuniger style, Openvario, and anything else that sends the common sentences.
- Transports: **BLE** with the Nordic UART service (6E400001-B5A3-F393-E0A9-E50E24DCCA9E, notify on
  6E400003) and the HM-10 style serial service (FFE0 / FFE1), and **classic Bluetooth serial** (SPP, UUID
  00001101-0000-1000-8000-00805F9B34FB) for older BlueFly and others. Reconnect when the link drops, as the strap
  does (`record/HeartRateMonitor.kt` is the pattern; do not change the strap code).
- Sentences (`NmeaVario.parse(line): VarioReading?`, checksum checked when present): `$LK8EX1` (pressure in Pa,
  altitude, vario in cm/s, temperature, battery), `$LXWP0` (barometric altitude, vario m/s), BlueFly `PRS` (pressure
  in hex Pa), XC Tracer `$XCTRC`, Openvario `$POV` (P pressure hPa, E vario), `$PTAS1` if simple. Lines can arrive
  split across BLE packets: buffer to the newline. Pressure, when present, wins over the device's own altitude.
- Feed `FlightRecorder.onBaro(altitude, vario)` from the device while it is connected and fresh (a reading in the
  last 3 s); the phone's barometer listener skips its own calls while the external one is fresh, and takes over again
  if it goes quiet (say so in the status line: "Vario lost, using phone"). Keep the phone barometer's filter for the
  phone; the device's vario is used as it comes (it is already filtered), the altitude from its pressure goes through
  the altimeter setting (6.4).
- `ExtVarioScreen`: off / searching / connected with live climb and pressure / problem, a list of found devices with
  names, one tap to connect, "Forget", what it does in two lines. Uses `rememberPermissionAsk(Perms.strap())` for
  Bluetooth. Remembered device: Prefs. A Settings section "Bluetooth vario" (own composable) with the state and a
  button (`onExtVario`). A pre-flight row ("Vario: XC Tracer connected" / "not connected, phone barometer") as one
  line in `PreflightScreen` and grading in `data/Preflight.kt` (add a case, keep the others).
- Demo mode: no fake device. Tests: every sentence type, bad checksums, split lines, garbage, pressure to altitude.

**6.4 Altimeter setting** (`data/Altimeter.kt` (pure), `ui/AltimeterScreen.kt`):
- First find out and write down in your report exactly which height the app shows and saves today (GPS height,
  barometric height on the standard atmosphere, or a blend), and keep the IGC correct: the IGC pressure altitude
  stays on the **standard atmosphere (1013.25 hPa)** as the IGC rules require; only what the pilot sees and the
  maths that need a true height (glide to goal, back to take-off, terrain, airspace) use the setting.
- Choices: **Auto** (default: barometric height anchored to the averaged GPS height over the first 60 s of fixes with
  good accuracy, re-anchored only on the ground; so altitude does not jump with GPS noise), **QNH** (hPa, typed, or
  "Get QNH here" from Open-Meteo `pressure_msl` for the current place, saved with the time it was fetched; older than
  6 h shows "old"), **Take-off height** (the take-off's height above sea level: typed, or from the nearest Atlas site
  or saved place within 500 m, or from the terrain tiles if saved). Airspace with flight levels always uses the
  standard setting. Pure maths with tests (pressure to height for a QNH, anchoring, take-off height).
- `AltimeterScreen` from Settings ("Altimeter", own section) and as one line on the pre-flight check ("Altimeter:
  QNH 1009, 2 h old"). Shown in the in-flight altitude tile as a small "QNH" / "TO" / "Auto" label; ask the lead to
  wire anything in `LiveScreen` you cannot keep to one line.

## Agent B: thermal assistant and flight pages (6.2, 6.3)

You own the in-flight page layout. Keep the existing pages working exactly as now when the pilot has not changed
anything. The page code is `ui/LiveScreen.kt` (`LiveContent`, `livePages`, `PAGE_*`); move what you need into new
files (`ui/FlightPagesUi.kt`, `ui/ThermalAssistUi.kt`, `data/FlightPagesSetup.kt`).

**6.2 Thermal assistant** (`data/ThermalAssist.kt` (pure), `ui/ThermalAssistUi.kt`):
- The last full circle or two (about 60 s of fixes) drawn around the glider, as seen from above, with the wind drift
  taken out (`LiveState.wind`), each point coloured by its climb (the Wave 2 thermal colours), the likely core marked
  (reuse or share the core estimator in `data/Circles.kt`; do not change its results for the debrief), and an
  arrow or "Core 40 m north-west" line. North up or track up (setting; default track up).
- Opens by itself when circling: on the Thermal page the assistant takes the place of the vario ring while the event
  detector says THERMAL (`LiveState.phase`) and the ring comes back after 20 s of gliding. Setting "Thermal assistant:
  opens when circling / always on the Thermal page / off". It must never cover the climb number.
- Rule 5: it shows where the lift was, nothing more. Tests: known circles with a known core and wind, a drift
  correction case, too few points.

**6.3 Choose your flight pages** (`data/FlightPagesSetup.kt` (pure, encode and decode), `ui/FlightPagesScreen.kt`):
- The pilot picks which pages show and in what order: Thermal, Glide, Task (only while a task is set), Map, and new:
  **Vario** (minimal: one huge climb number, the 30 s average, altitude; nothing else, high contrast) and up to
  three **Custom** pages of boxes.
- A custom page is a grid of 2 columns by up to 4 rows; each box picks one value from a catalogue: altitude, height
  above ground, climb, 30 s average, ground speed, airspeed estimate, glide ratio, wind, pulse, flight time, clock,
  distance and height to take-off, goal distance and arrival, XC score, next turnpoint, **battery** (from
  `BatteryWatch.state`, Agent C fills it; show "--" while null), altimeter label. Boxes can be made wide (both
  columns). Values use the pilot's units (`ui/Units.kt`).
- `FlightPagesScreen`: list of pages with on/off and move up/down, "Edit" on a custom page opens its grid, tap a box
  to choose its value, a live preview with sample numbers, "Reset to the standard pages". At least one page stays on.
  From Settings ("Flight pages", own section, `onFlightPages`). Saved in one Prefs string (encode and decode tested,
  unknown values from a later version ignored).
- `LiveContent` builds its pages from the setup; the start-page and volume-key behaviour (Wave 5, R10) and the locked
  mode keep working. Glove mode makes boxes' text bigger.
- Tests: encode and decode, defaults, Task page only with a task, one page always left, unknown box ids.

## Agent C: battery planner, PureTrack, readiness from a watch or ring (6.5, 6.6, 6.7)

**6.5 Battery planner and low-power mode** (`data/BatteryPlan.kt` (pure), `record/BatteryTracker.kt`):
- While recording, read the battery (`ACTION_BATTERY_CHANGED` sticky intent, every minute, no wake locks of your
  own), work out the drain rate over the last 15 to 30 min (ignore charging periods; at least 10 min of data), and
  publish `BatteryWatch` with hours left. Also keep the drain rate of past flights (per flight, in the flight's
  extras or a small app file) so the pre-flight check can say "At your usual rate: about 5 h 40" before take-off.
- Show it: the in-flight status row gets the battery percent and hours left (one small addition in `LiveScreen`;
  agree the place with Agent B's layout: put it in the status row, which B does not change), and a spoken and shown
  alert once at 20% and once at 10% (through the existing reminder banner and `Speech`). Pre-flight row (one line in
  `PreflightScreen`, a grading case in `data/Preflight.kt`).
- **Low-power mode** (Prefs, a Settings section "Battery" in your file, also a switch on the pre-flight check):
  GPS every 2 s instead of 1 s (IGC stays valid; say so), live tracking every 60 s at least, accelerometer at the
  slower rate (crash detection keeps working but say it reacts a little slower), map page tiles not downloaded in the
  air, screen brightness lowered on the flight screen. Offered by itself once per flight when the estimate says the
  battery ends before 2 h or before sunset ("Battery may run out in 1 h 50. Low-power mode?"). The recorder and the
  service read the setting; changes there are small and marked.
- Tests: drain rate with charging gaps, too little data, estimate, the offer rule.

**6.6 Send to PureTrack** (`data/PureTrack.kt`, a Settings section in your file):
- PureTrack (puretrack.io) is the live map that retrieve teams and competitions watch. Find out from PureTrack's
  public documentation how an app sends positions (their insert API, what key or app registration it needs, the
  fields and rate limits) and write it down in your report with the source links. Build the sender to that: it rides
  on the existing live-tracking queue (`data/LiveQueue.kt`, `record/LiveFeed.kt`), so points are queued without
  signal and sent later, at the live-tracking interval, only while recording and only when the pilot has switched it
  on. Pilot settings: on/off and whatever PureTrack needs from the pilot (for example their PureTrack email or device
  id), with one line saying what is shared and with whom.
- If PureTrack needs a key for the app, read it from a gradle property `garud.puretrackKey` into `BuildConfig` (empty
  by default, like the OpenAIP key) and show "PureTrack is not set up in this build yet" when empty. Never commit a
  key. The lead asks the owner for it.
- Tests: the request body for a few points, the queue hand-off, off when switched off.

**6.7 Readiness from the watch or ring** (`data/HealthLink.kt`, `ui/HealthLinkScreen.kt`):
- Read overnight variability (HRV RMSSD), sleep sessions and resting pulse from **Health Connect** (AndroidX
  `androidx.health.connect:connect-client`, not Play Services; Samsung Health, Garmin Connect, Oura, Fitbit and others
  write to it). Use the latest stable version the mirror has (check with a one-off dependency resolve).
- Permissions: read only, asked from `HealthLinkScreen` with the Health Connect permission contract; the manifest
  gets the read permissions and the rationale activity alias Health Connect requires (an activity that shows why,
  can reuse a small screen of yours). If Health Connect is not installed or needs an update, say so with a button to
  get it (`HealthConnectClient.getSdkStatus`; on Android 14+ it is built in).
- Feed readiness: `data/Readiness.kt` takes the overnight values as another source next to the strap's morning
  reading (small, marked additions; keep its public results and their meaning, Agent D reads them). Mark the source
  in the readiness result ("from Samsung Health, last night"). The pilot's own baseline still rules (rule 1), built
  over mornings from whichever source he uses; do not mix strap RMSSD and watch RMSSD in one baseline (different
  devices measure differently): keep a baseline per source.
- Sleep: the home SLEEP tile (Wave 5 hid it for lack of a source) now shows last night's sleep from Health Connect
  when linked (one small change in the home tile rule `ui/HomeTiles.kt` and the tile; mark it).
- `HealthLinkScreen`: state (not installed / not linked / linked with the last values and their app), link button,
  what is read and why, unlink (opens Health Connect's own settings). Settings section "Watch or ring" in your file.
- Note for the lead: Google Play requires a Health Connect declaration form for apps that read health data; write the
  exact data types and the reason for the owner's Play listing work.
- Tests: picking last night's session, RMSSD per source baselines, missing data.

## Agent D: go or no-go, currency, flyable for you (7.1, 7.2, 7.7)

**7.1 Go or no-go** (`data/Limits.kt`, `data/GoNoGo.kt` (pure), `ui/GoNoGoScreen.kt`, `ui/LimitsScreen.kt`):
- **Personal limits** (`LimitsScreen`, from Settings "Your limits" and from GoNoGo): mean wind at take-off, gusts,
  gust spread (gust minus mean), wind at 1500 m (or the highest level the forecast gives near it), thermal strength
  (the Wave 2 weather thermal figure), lowest cloud base above take-off, rain chance; each with a sensible default
  for the wing class (EN-A lower than EN-C) and a "set by me" mark. Stored in Prefs (your block) or a small file.
- **Judgement**: for the chosen place (the goal's take-off, a site, or where he is) and each hour from 09:00 to
  18:00 of today and tomorrow: green (inside all limits), yellow (within 15% of a limit, or readiness low, or a
  currency flag), red (any limit broken). Each verdict lists its reasons in plain words with the number and the limit:
  "Gusts 28 km/h, your limit 25". Readiness (from `Readiness`, today only) and currency (7.2) add yellow reasons, never
  red on their own. Pure `GoNoGo.judge(hour, limits, readiness, currency)` with tests.
- `GoNoGoScreen`: place picker, a strip of hours coloured by verdict, the best window, tap an hour for its reasons,
  readiness and currency lines with links (`onReadiness`, `onWeather`), "beta: a guide, you decide" and the forecast's
  time. Works offline with the last saved forecast and says how old it is. A home tile or card "Go or no-go" (the
  smallest change to `HomeScreen` / `Bento.kt` that adds a tile id with its default place in the Morning and At
  launch layouts; hidden by the calm-home rule when demo is off and no forecast is saved). Demo mode: sample data
  marked "sample".

**7.2 Currency check** (`data/Currency.kt` (pure)):
- From the logbook and gear log: days since the last flight, flights and hours in the last 90 days, first flight of
  the season (gap of 60 days or more), a new wing (fewer than 5 h on it, or the wing changed since the last flight),
  a new site (no flight from a take-off within 5 km). Each flag gives one short advice line: "First flight in 74
  days: ground handle first and pick a calm hour", "New wing: 2 h on it so far", "First time at this site: get the
  site briefing" (with a link to the site guide when it is an Atlas site).
- Shown on GoNoGo, as one row on the pre-flight check (one line in `PreflightScreen`, a grading case in
  `data/Preflight.kt`), and as a home card when a flag applies. Sample flights do not count. Tests for each flag.

**7.7 Flyable for you** (`data/Flyable.kt` (pure ranking), `data/FlyableStore.kt` (download and cache),
`ui/FlyableScreen.kt`):
- A list of the pilot's places: Atlas sites (`Sites`), saved places with a take-off, and take-offs from his logbook
  grouped within 1 km (named by the flight's site name, R7). For each, today, tomorrow and the day after: the best
  window and its verdict from `GoNoGo` with his limits, today's readiness (today only), and his record there ("6
  flights, best 2 h 10, last in March"). Sorted by verdict, then by distance from him.
- One Open-Meteo request for many places (it accepts lists of latitudes and longitudes), cached on the phone, works
  offline with the last download and says how old it is; refresh by hand and at most once an hour by itself.
- From home (a pill or tile, `onFlyable`) and from GoNoGo. Tests: ranking, grouping take-offs, record lines.

## Agent E: SIV and manoeuvre log, active piloting debrief (7.5, 7.6)

You own motion analysis. First read what motion data a flight keeps now (Wave 0 F3 "accelerometer peaks", Wave 3
crash detection's `CrashDetector`, `data/Accel.kt`, the flight file v2 channels) and say in your report what is
stored per second. If collapse detection needs more (for example the lowest and highest g each second, or the turn
rate from the gyroscope), add it to the recorder and flight file as a small, marked change that old flights without
it still open with, and that costs the recorder nothing measurable (no allocation per sensor event).

**7.5 SIV and manoeuvre log** (`data/Manoeuvres.kt` (pure detection and the tag model), `data/ManoeuvreStore.kt`,
`ui/ManoeuvresScreen.kt`, `ui/SivLogScreen.kt`):
- Tags: big ears, B-stall, spiral dive, wingover, asymmetric collapse, frontal collapse, full stall, spin,
  accelerated collapse, reserve throw, other (with a note). Each tag has a time in the flight and, worked out from the
  data, peak and average g, sink, duration, pulse at the start, its peak and how long it took to come back to within
  10 bpm of the start.
- Found by itself where the data is clear, offered as **suggestions** the pilot confirms or removes: spiral dive
  (sustained turn with high sink, for example 8 m/s or more, and raised g for 10 s or more), big ears (steady sink of
  2.5 to 5 m/s at normal speed, no turning, for 20 s or more), reserve throw (a sharp event then a long steady
  descent at 4 to 6 m/s with almost no forward speed). The pilot adds others by picking a moment on the chart.
- Stored per flight in a small file in the flight's folder (add it to the restore allow-list). `ManoeuvresScreen`:
  the flight's altitude and g chart with the tags marked, the list with their numbers, suggestions to confirm, add a
  tag at a moment. `SivLogScreen` (from home, `onSivLog`, and Settings if it fits): counts by type, last done, each
  entry opens its flight's manoeuvres (`onOpen(id)`), "SIV course" marker for flights flagged as part of one.

**7.6 Active piloting debrief** (`data/Collapses.kt` (pure)):
- Finds **collapse-like moments**: a sudden unloading (g well under 1 for a moment) followed by a surge or a sharp
  turn the pilot did not start (track turn rate jump without a circle in progress), with a sink spike. For each: when,
  how deep (lowest g), how fast he got straight again (turn rate and g back to normal), and his pulse reaction. Always
  worded as "collapse-like moment", with a confidence level, and "beta". A short, factual debrief line per moment:
  "12:41: unloaded to 0.3 g, straight again in 2.8 s, pulse +22". No coaching tips beyond pointing at the moment.
- On the debrief: one tile (one call from `DebriefScreen` to your composable) "Manoeuvres and collapse-like moments"
  with counts, opening `onManoeuvres`. Sample flights get one or two such moments in the invented data so it can be
  seen (marked sample; change `DemoFlights` only in a small marked addition).
- Tests: invented accelerometer series with known collapses, turbulence that is not a collapse, a spiral that is
  not a collapse, missing motion data (says "not recorded on this flight").

## Agent F: fear and confidence trend, licence logbook (7.3, 7.4)

**7.3 Fear and confidence trend** (`data/Confidence.kt` (pure), `data/ScarePlan.kt`, `ui/ConfidenceScreen.kt`):
- Over months, per flight: the "How did it feel?" ratings (Wave 1, B4: stress, confidence, fatigue), the pulse at
  launch (the 60 s before and after take-off, against his resting baseline), and his pulse in rough air (the tensest
  moments, Wave 1, B1). A chart with the three lines over time and a plain trend line ("Confidence up over the last
  10 flights"; "Pulse at launch down 12 bpm since October"), each with its confidence (number of flights) and nothing
  said from fewer than 5 flights. Sample flights do not count.
- **Return after a scare**: the pilot can mark a flight "I had a scare" (one line on the debrief or the edit-flight
  screen, his choice of place: the smallest change). It opens a step-by-step plan he can tick off: talk it through
  with an instructor or a pilot you trust; ground handling session; calm-air flights on a familiar site; short local
  flights in light thermals; back to normal flying when confidence rates are back near his usual. Each step can be
  ticked with a date; the screen shows progress and, once the steps are done, his ratings before and after. Neutral,
  supportive wording; never medical; suggests an instructor. Stored in one small app file (add it to the Android
  backup rules).
- `ConfidenceScreen` from home (`onConfidence`), with flights in the chart opening their debrief (`onOpen(id)`).
  Tests: trends, too few flights, launch pulse window, plan progress.

**7.4 Licence logbook** (`data/Licence.kt` (pure), `data/LicencePdf.kt`, `ui/LicenceScreen.kt`):
- Pilot details (name from `Prefs.pilotName`, federation: APPI, BHPA, DHV, FFVL, USHPA, other; licence level and
  number; instructor or school) and per federation a skills checklist (forward launch, reverse launch, top landing,
  slope landing, soaring, thermalling, big ears, speed bar, B-line stall or spiral as the federation lists, cross-country
  flight, flights in a new site, SIV). Keep the lists short and generic where you cannot confirm the federation's
  exact wording; say in the PDF that it is a personal log.
- Totals from the logbook (sample flights excluded): flights, hours, take-offs per site, longest flight, highest
  altitude, cross-country distance, first and last flight; manoeuvres from Agent E's store when present (read through
  its public API; if it is not there yet, leave a clear one-line hook and tell the lead).
- **PDF** with `android.graphics.pdf.PdfDocument` (no new libraries): cover with pilot and federation, totals, the
  flight list (date, site, wing, airtime, distance, notes), skills with dates and a signature line for the instructor
  on each, page numbers. Shared through the app's existing `FileProvider` setup. "This is a personal logbook made by
  Garud; check with your federation whether they accept it."
- `LicenceScreen` (from home `onLicence` and Settings `onLicence`): details, skills with dates (tap to set the date it
  was first done), totals, "Make PDF". Tests: totals, per-federation skill lists, the PDF's page layout maths (rows per
  page) as pure functions.

---

## Lead merge plan

Merge order A, B, C, D, E, F into branch `wave6-7`. Expected clashes: `Prefs` blocks (keep all, in order),
`LiveScreen` (B's page setup against A's altitude label and C's status-row battery), `PreflightScreen` and
`data/Preflight.kt` (A, C, D each add a row), `HomeScreen` / `Bento.kt` / `HomeTiles.kt` (C sleep, D go/no-go and
currency, E and F entry points), `DebriefScreen` (E tile, F scare mark), `SettingsScreen` (one line each),
`Readiness.kt` (C), `RecordingService` (A vario, C battery and low power), `AndroidManifest.xml` (A Bluetooth, C
Health Connect), `Backup.kt` allow-list (E), backup rules (F, C). Then delete `ui/Wave67Stub.kt`, wire the home
entry points the builders left to the lead, full build, two cold reviews (in the air: A, B, C; on the ground: D, E,
F), fix agents, Paparazzi check of every new screen, merge to `main`, CI build, file sent to the owner, owner
checklist below.

## What happened at merge and review (chat 10)

- Six builders (A to F) in worktrees, lead merge into `wave6-7` (only "both added a line" clashes: Prefs blocks,
  SettingsContent parameters, pre-flight rows, backup rules). Lead wiring: home pills Confidence / SIV log / Licence
  (`ui/ProgressPills.kt`), the licence logbook reads Agent E's `ManoeuvreStore.allTags`, the altimeter label reaches the
  custom flight pages (`LocalAltimeterLabel`), PureTrack key passed to CI as secret `PURETRACK_KEY`, stub removed.
- Two cold reviews. In the air, must-fix: PureTrack kept sending after switching off mid-flight; a typed take-off height
  applied at every site; Auto altitude jumped about 45 m at each geoid cell on Android 14+. On the ground, must-fix: a
  missing forecast value was skipped, so the hour could be green. Plus 19 smaller fixes (low-power 2 s fixes doubling the
  "30 s" windows and the manoeuvre windows, sunset in the Americas, brightness never raised, one Health Connect app per
  baseline, QNH older than 6 h falls back to Auto (judged on the ground, frozen at take-off), wind at 1500 m level choice,
  calendar days, launch pulse against resting pulse with a confounder line, and more). All fixed with tests.
- Paparazzi check of every new screen, light and dark. Worst find: the battery chip pushed "Sound" off the in-flight status
  row (no mute in the air). Fixed: SOS, lock and Sound are measured first; narrow phones get short forms. Rechecked at
  360 dp, normal and glove. Also fixed: thermal assistant on a near-black panel (strong lift was green on green), box
  sizing, cut-off safety notes, flat buttons, dates as "21 Dec 2026".
- Decisions taken by the lead: Health Connect `connect-client 1.1.0-alpha12` (stable 1.1.0 needs compileSdk 36 and AGP
  8.9.1; raise the toolchain later). Shown altitude is now the altimeter's height above sea level (Auto: barometer anchored
  to GPS), usually 10 to 40 m different from earlier builds; IGC files unchanged. 655 unit tests, lint no errors.

## Owner checklist (build after 0.1.45)

1. **Altimeter:** Settings > Altimeter. Try "Get QNH here", then a simulated flight: the altitude tile says "Auto" or "QNH".
2. **Flight pages:** Settings > Flight pages. Turn on the Vario page, make a custom page with a few boxes, reorder, then a
   simulated flight: the pages and tabs follow. The top row must always show SOS, the lock and Sound.
3. **Thermal assistant:** in the simulated flight, once it circles, the Thermal page shows the circle with the core marked.
4. **Bluetooth vario** (only if you have one): Settings > Bluetooth vario, connect, check climb and pressure move.
5. **Battery:** the battery percent in the flight top row; Settings > Battery > low-power mode; the pre-flight check's
   battery plan row.
6. **Watch or ring:** Settings > Watch or ring. Link Health Connect; with Samsung Health sleep data, readiness shows last
   night's values and the Sleep tile on home fills in.
7. **Go or no-go:** home tile or card. Set Your limits (Settings), check the hour strip and the reasons; Flyable for you.
8. **Currency:** the pre-flight check shows a Currency row (days since last flight, new wing, new site).
9. **Manoeuvres:** add the sample flights again (Settings > Remove sample flights, then add them), open a sample debrief:
   Manoeuvres tile, the collapse-like moments, tag a manoeuvre; home > SIV log.
10. **Confidence:** home > Confidence; on a debrief, "I had a scare" opens the plan.
11. **Licence:** home > Licence: choose your federation, tick skills, "Make PDF" and share it to yourself.
12. **PureTrack:** Settings shows "not set up in this build yet" until PureTrack issues a key.

Questions for the owner: PureTrack insert key (request on puretrack.io); the default go/no-go limits (EN-B: wind 20,
gusts 25, spread 10, 25 km/h at 1500 m, thermals up to strong, base 800 m over take-off, rain 30%); the generic
federation skill lists; whether "Auto" altitude is the default he wants; a faster accelerometer rate in flight for better
collapse detection (costs battery; today about 5 Hz with crash detection off).
