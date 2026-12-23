# Wave 0: foundations (design note)

Written 23 Dec 2026, chat 4. Implements F1 to F6 in `docs/ROADMAP.md`. One agent, in this order, because every item
touches shared files. Later waves plug into the hooks made here and should not need to edit `MainActivity`.

Owner decisions on 23 Dec 2026: D1 to D3 use the defaults. D4 (his wing) is still to come: use a generic EN-B polar,
shown as "Generic EN-B (until you enter your wing)", and make it a one-screen change when he sends the details.

General rules: Kotlin, Compose, no Play Services, no new heavy libraries. Bento look (`ui/BentoParts.kt`,
`LocalBento`), light and dark, heavy weights, orange actions. App text: short, factual, British spelling, no
em-dashes. Pure maths and parsing in plain Kotlin classes with JUnit tests (no Android types), so tests run on the JVM.

## F1 Settings and pilot profile

**Store** `data/Settings.kt`: `object Settings` with `val state: StateFlow<Prefs>`, `load(context)`,
`update(context) { it.copy(...) }`. Backed by the existing `garud` SharedPreferences. Existing keys keep working:
`DemoMode`, `VarioSound` sound switch and `Look` stay as they are but read and write through this store (or the store
wraps them), so nothing the owner already set is lost.

`Prefs` holds:
- Units: altitude m or ft, climb m/s or ft/min (x100), speed km/h or mph or knots, distance km or mi. Default metric.
  One formatting helper (`ui/Units.kt`) used by every screen that shows these from now on; convert existing
  screens where it is a small change (live, debrief, goal), the rest in later waves.
- Wing: make, model, size (free text), certification (EN-A to EN-D, CCC), `generic: Boolean`, hours offset (for P2).
- Polar: three points (speed km/h, sink m/s): min sink, trim, full speed bar. Generic EN-B default:
  min sink 32 km/h 1.0 m/s, trim 38 km/h 1.15 m/s, full bar 52 km/h 2.1 m/s. Body weight kg (default 80),
  wing load range not needed yet.
- Body: resting pulse (bpm, optional), max pulse (optional), birth year (optional).
- Sound and voice: vario sound on/off (existing), voice announcements on/off (default off), interval (1, 2, 5 min),
  what to say (altitude, climb, goal, wind; each on/off), quiet while climbing strongly (default on), volume boost
  over vario (on/off).
- Reminders (for B6, store only now): drink every N min (default 45, off), fatigue after N h (default 2, off).
- Retrieve contact (for S1, store only now): name and number, can copy the SOS contact.
- Demo mode switch (moved here from the bottom of home; home keeps a small "Demo mode on" chip that opens settings).

**Polar maths** `data/Polar.kt` (pure): fit a quadratic sink(v) = a v^2 + b v + c through the three points;
`sink(vKmh)`, `minSink`, `bestGlide` (speed and ratio, tangent from origin), `speedToFly(mc, airmassSink, headwind)`
(MacCready tangent from (headwind, -mc - airmass)), clamped to the polar's speed range. Wing load correction:
speeds scale by sqrt(weight / reference weight) if a reference weight is given (reference default = body weight + 20 kg,
so no change by default). Tests: generic polar best glide is about 9 to 10 at about 36 to 40 km/h; MC 0 gives best
glide speed; higher MC gives higher speed; headwind raises speed; sinking air raises speed; clamping.
`Glide.TRIM_SINK` then comes from the polar.

**Screen** `ui/SettingsScreen.kt`: Bento sections: Wing and polar (with a small polar curve drawing and the
best-glide number it gives), Pilot, Units, Sound and voice, Reminders, Retrieve, Demo. Opened from a gear button on
home. Wing card shows "Generic EN-B" badge while `generic`.

## F2 Screen router

`ui/Router.kt`: `sealed interface Screen` (Home, Debrief(id), Finding(id, index), Strap, Goal, Map, Sos, Settings, and
room for more), a `Router` holding a back stack as `StateFlow<List<Screen>>`, `open(screen)`, `back(): Boolean`,
`replace`, `home()`. Saved across configuration change (rememberSaveable or a saver). `MainActivity` keeps only:
the recording check (Live screen always wins while recording; back is ignored then), flight recovery, the
just-saved flight opening its debrief, theming, and one `when (screen)` in a `ui/Screens.kt` file that maps each
Screen to its composable. Back behaviour stays as today (map goes back to goal, everything else back one step).
Adding a screen later = one new Screen case + one line in `Screens.kt`. Unit test for the back stack.

## F3 Flight file v2

Keep every v1 file as it is (summary.json, flight.igc, samples.csv, rr.csv). Add, all optional when loading:
- `meta.json`: `{"version": 2, "app": versionName, "wing": {...snapshot...}, "demo": bool}`.
- `events.csv`: `t_ms,type,value` (types from F4, plus `marker`).
- `accel.csv`: `t_ms,peak_g` once a second: the largest acceleration magnitude in g seen in that second
  (accelerometer listener in `RecordingService` at a normal rate; skipped if no sensor).
- `wind.csv`: `t_ms,speed_ms,from_deg` each time the estimate changes.
- `notes.json`: self-rating (stress, confidence, fatigue 1 to 5, free text), voice notes (file name, t_ms, length),
  annotations (t_ms, text). Written and read through `FlightStore.saveNotes / loadNotes`.
`Flight` gains `events`, `accel`, `wind`, `notes`, with empty defaults so all current callers compile. Journal
(`FlightJournal`) also journals events and accel so a recovered flight keeps them. Loader reads v1 flights (sample
flights included) without error. Sample and simulated flights get events too. Tests: write v2 then read; read a v1
folder; missing and damaged optional files give empty lists.

## F4 Event bus in the recorder

`data/FlightEvents.kt` (pure): `sealed class FlightEvent(t)`: TakeOff, Landing, ThermalEntered(avgClimb),
ThermalLeft(gainM, durationS, avgClimb), GlideStarted, Marker(text). `EventDetector.add(sample, trackDeg)` returns
new events. Rules (tune on the simulated flight):
- Take-off: ground speed above 15 km/h for 10 s or height change more than 15 m from the first fix within 30 s.
- Landing: after take-off, ground speed below 3 km/h and climb between -0.3 and +0.3 m/s for 30 s.
- Thermal entered: turning (heading change more than 300 degrees over the last 45 s) with 20 s average climb above
  +0.3 m/s. Left: not turning for 20 s or 20 s average below -0.5 m/s. Glide started: 30 s after leaving a thermal
  while not turning.
`FlightRecorder` runs the detector on each fix, publishes `events: SharedFlow<FlightEvent>` (replay 0, buffer 16) and
keeps the list for saving and the live state (`phase`: on ground, climbing, gliding). Test on the simulated flight:
one take-off, the expected number of thermals (count them in `DemoFlight`), one landing at the end; no events from
a stationary phone with GPS noise.

## F5 Speech and alert engine

`record/SpeechQueue.kt` (pure, testable with a fake clock): items have text, priority (ALERT, EVENT, ROUTINE), a key
(so a newer "altitude" replaces an older queued one) and an expiry. Rules: ALERT goes first and may cut ROUTINE; at
most one ROUTINE per 20 s; nothing ROUTINE while the 10 s climb is above +1.5 m/s if the quiet-in-climb option is on;
expired items are dropped. `record/Speech.kt`: Android `TextToSpeech` wrapper, started with recording, stopped at
landing; uses the alarm or navigation audio attributes so it plays with the screen off; lowers (ducks) the vario
while speaking; does nothing if voice is off or the sound switch is muted (ALERT still speaks when muted? No: muted
means silent, except SOS-related alerts later). Plain English voice, rate 1.0, British locale if available.
Expose `Speech.say(text, priority, key)` for later features. In Wave 0 nothing speaks by default except a test
button in settings ("Test voice") and, when voice is on, "Take-off" and "Landed" from F4 so it can be heard on a
simulated flight. Tests for the queue rules.

## F6 Single-finding view

Tapping a finding on the debrief opens `Screen.Finding(id, index)`: `ui/FindingScreen.kt`. Shows the finding title and
detail, a 4-minute window of altitude, climb and pulse around the moment with the moment marked, a small map
(`FlightMap` components, track with the moment's point marked, centred on it, offline tiles as cached), the numbers at
that moment (time into flight, altitude, climb, speed, pulse), previous and next finding buttons, back to the debrief.
No strap: pulse row says "No strap on this flight".

## Gates

Unit tests for every pure file above. Paparazzi screenshots (temporary, as in brief section 7) of: settings (light,
dark, generic wing and an entered wing), finding view (with and without pulse), home with the gear button, debrief
with tappable findings. Lint with no errors. Remove Paparazzi before the commit. A review agent reads the code cold.

## Decisions made while building

Wave 0 engineer, 23 Dec 2026.

**F1 Settings**
- `Settings` is the only writer. `DemoMode`, `Look` and `VarioSound` keep their public `StateFlow`s and their old keys
  (`demoMode`, `bentoDark`, `varioSound`); their `set` calls go through `Settings.update`, which mirrors the value
  back into them. New options use keys starting `set.`; decimals are stored as text so they come back exactly.
  Anything missing or damaged falls back to the default.
- Polar points that do not make sense (speeds not rising, sinks outside 0.3 to 6 m/s) are kept as typed but the
  generic polar is used, with a note on screen.
- Wing load: speeds and sinks both scale by sqrt(weight / reference), so the glide ratio is unchanged (the spec
  mentioned speeds only). The reference is optional on the wing ("blank: my weight"); flying weight is body + 20 kg.
- Typing make, model, size, class or any polar value makes the wing non-generic; "Use generic EN-B again" resets it
  (hours before Garud are kept). Generic wing title reads "No wing entered yet" with the "Generic EN-B" badge.
- Climb in imperial is shown as hundreds of ft/min with one decimal ("+3.9", unit "×100 ft/min").
- `Glide.TRIM_SINK` is now the generic polar's trim sink (1.15 m/s, was 1.1); the live screen passes the pilot's
  own polar trim sink. `Glide.TRIM_AIRSPEED` is unchanged (used only as a fallback for airspeed).
- Units are converted on live, debrief, goal distance and the new screens. Not converted: the home tiles (sample
  data), the text of the existing findings, and the place dialog (heights typed in metres).
- Home: the demo switch and "sample flights" moved to Settings; home keeps "Demo mode on" (opens Settings), a gear
  button and a "Settings" pill under the strap button.
- Voice options "every N min" and "what to say" are stored for I1; in Wave 0 voice says only take-off and landing.

**F2 Router**
- A plain back stack with Home always at the bottom. "Map goes back to goal" now means one step back: the map
  opened from the Goal screen returns to it, the map opened from home returns home (before, it always went to Goal).
- The stack is saved as text lines (`debrief/<id>`, `finding/<n>/<id>`); unknown lines are dropped on restore.
- A saved or recovered flight opens as Home then its debrief. Back while recording is swallowed.
- Moving between findings replaces the top of the stack, so back from any finding goes to the debrief.

**F3 Flight file v2**
- File reading and writing moved to `data/FlightFiles.kt` (plain JVM, tested with temporary folders); `FlightStore`
  is a thin Android wrapper. `org.json:json` added as a test-only dependency so JSON can be tested on the JVM.
- `events.csv` value column: a number for `thermal_in`, `gain;duration;avg` for `thermal_out`, the text for
  `marker` (the rest of the line, so commas are fine; new lines become spaces).
- The journal also keeps `wind.csv`. Beat intervals and accelerometer peaks are flushed with each GPS fix.
- The simulated flight has no accelerometer data (the phone is not moving); `accel.csv` is then empty.

**F4 Events**
- Height take-off rule: the 5 s mean height against the 5 s mean 30 s earlier, more than 15 m apart.
- "Not turning" = under 90° of track change (absolute) in 20 s. Thermal entry counts turning only since the last
  thermal exit, so one thermal is not found twice. Entry and exit times are put back 20 s to where they began.
- Glide started is only after a thermal (as specified), not after take-off.
- Tested on 12 simulated flights (seeds 1 to 12): every simulated thermal of 20 s or more is found once, within
  10 s of its start, with one take-off and one landing. A still phone with GPS noise for 3 h gives no events.

**F5 Speech**
- Navigation audio usage (`USAGE_ASSISTANCE_NAVIGATION_GUIDANCE`). The vario drops to 35 % while speaking, or 10 %
  with "Voice over the vario".
- The engine starts with the recording only if voice is on, otherwise on first use; it is released after "Landed"
  has been spoken and when the recording ends.
- "Test voice" speaks whatever the voice and sound switches say (it is a deliberate tap on the ground) and frees
  the engine afterwards.

**F6 Finding view**
- The climb shown at the moment is the average over 10 s either side. The map is at zoom 15, centred on the moment,
  with the whole track and take-off.

**Review fixes (23 Dec 2026)**
- Speech: the manifest now declares the text-to-speech service query (needed from Android 11). If the engine will
  not start, Settings says "Voice not available on this phone" under Test voice. A line counts as spoken only when
  the engine accepts it; a line still running after 15 s is stopped and the vario gets its volume back. The 250 ms
  speech loop runs only while voice is on in a recording, a line is waiting or being spoken, or a test is playing.
- Crash recovery: a left-over `in-flight` journal is renamed to `in-flight-recovering-<time>` before it is read
  (also when a new flight starts first), deleted only after the flight is saved, and tried again at the next start
  if saving fails. A journal with under 10 fixes is dropped.
- Saving at landing runs on its own thread; the debrief opens once it is saved. If saving fails the journal stays
  for recovery. A new start during those moments is ignored.
- Landing now needs 60 s: average ground speed under 3 km/h with no fix over 8 km/h, the 30 s average climb within
  ±0.3 m/s, and a still phone (climb standard deviation under 0.15 m/s, or accelerometer peaks within 0.08 g of
  1 g). With GPS height only, the climb is too noisy for the first test (about 0.45 m/s), so a GPS-only landing is
  found through the accelerometer; a phone with neither barometer nor accelerometer will not report landings.
- Take-off by height change needs a barometer, or GPS height with ground speed over 8 km/h.
- A fix without a height carries the last GPS height (or the barometer's); with neither yet, the fix is skipped.
  It is never stored as 0 m.
- Accelerometer peaks are timed on the GPS clock (phone time plus the offset from the latest fix), like the samples.

