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
