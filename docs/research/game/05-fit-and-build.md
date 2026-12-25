# Game layer: how it fits Garud, and what it takes to build

Committee report 5 of 5 (fit and build). 24 Dec 2026, chat 11. Read-only study of `main` at commit 931cf03 (build
0.1.50, 655 unit tests): `docs/PROJECT_BRIEF.md`, `docs/ROADMAP.md`, `docs/MARKET_REVIEW.md`, `docs/specs/wave0.md`
to `docs/specs/wave6-7.md`, and the code. Code paths are relative to `app/src/main/java/com/paraglidingatlas/garud/`
unless they start with `app/`, `web/`, `backend/` or `docs/`.

The other four reports cover products, psychology, pilot safety and learning science. This one says what Garud's
existing data can honestly support, where a game layer plugs into the code, and what it costs. Where a choice is
really a safety or psychology question, it is flagged and left to those reports.

Effort sizes used below: **S** is part of one builder's wave (up to a few hundred lines with tests), **M** is one
builder for a wave, **L** is more than one builder, or a wave of its own.

## Summary

1. **The fit is good.** Almost every fact a game needs is already kept, per flight in the flight folder (flight file
   v2) or in a few small app files. The game needs no new sensors. It needs four small enablers that do not exist
   yet: a go or no-go verdict stored with each flight, a mock-location flag, a log of ground habits (pre-flight check,
   breathing), and a tour tag on flights. Plus a filter for recordings that ran on into a drive.
2. **Several obvious "trophy numbers" are not trustworthy as computed today:** the cross-country score is worked out
   over the whole recording, track length counts every circle, recording length is not airtime, maximum altitude is
   GPS height, best climb is one sample, and airtime adds up every take-off and landing pair, a car drive included.
   Section 1.6 lists each with its file and the version the game must use instead.
3. **Imported flights are the main data for most pilots** (the committee found most keep their own vario). So the
   owner's rule "red go/no-go days earn nothing" cannot rest on a verdict the pilot happened to open. Proposal: judge
   every flight after the fact from Open-Meteo (`past_days` reaches 92 days back), as well as recording what the
   pilot saw.
4. **Engine:** pure Kotlin in its own package, idempotent: facts in, earned set out, compared with a stored state.
   Hooks only decide *when* it runs, never *what* is awarded, so a missed or doubled hook cannot lose or double an
   award.
5. **Rules as data**, bundled and updated from GitHub Pages exactly as the Atlas site guide is (`data/Sites.kt`,
   `SiteStore`), over a closed vocabulary of metrics written in Kotlin. A remote file can add or reword trophies but
   cannot add code, and a safety lint in the unit tests refuses any rule built on a metric marked "never reward".
6. **Nothing in the air**, by structure and by test: the game has no feed in `record/Speech.kt`, never speaks,
   vibrates or posts a notification, and shows results only on the debrief (after "How did it feel?") and on home.
7. **Discovery introduces; it never locks.** Safety features and the site guide's hazards are visible from day one.
   Analysis features are introduced when the pilot's own data first makes them meaningful (first thermal, first strap
   flight, five rated flights). It builds on the Wave 5 calm home (`ui/HomeTiles.kt`), which already hides tiles with
   no data.
8. **The Atlas fits naturally:** a passport of stamps for flying Atlas sites (from `atlas.json` coordinates), each with
   its episodes and tour link, learning cards drawn from episodes, and tour groups sharing a goal through the existing
   Supabase service with numbers only and no free text.
9. **No global leaderboards:** the service has no accounts, its key is public, and flights cannot be verified, so a
   public table could be filled with invented numbers; and a market of about 127,000 pilots is too thin for friend
   feeds. Social play stays inside tour groups and goes outside the app as share images.
10. **Effort: four waves.** G0 foundations (one builder, L), G1 trophies, passport and discovery (three builders, M
    each), G2 learning cards (three builders, M each; instructor review of the content is the long pole), G3 tour
    goals and the end-of-tour recap (two builders, M to L). A small Kenya-ready subset is possible before 18 Jan 2027.

---

## 1. What the app already knows

### 1.1 How to read the tables

**Trust:** *high* (measured by Garud and checked in tests), *medium* (measured but noisy, or an estimate the app
already labels as one), *low* (typed by the pilot, or imported and not verifiable). **Use:** *yes* (safe to count),
*care* (only through the rule given), *never* (not as a reward, with the reason).

### 1.2 Flights

| Source and file | What it can measure | Trust | Cheating or accidental awards | Use |
|---|---|---|---|---|
| Flight folder: `data/FlightStore.kt`, `data/FlightFiles.kt` (v1 files plus `meta.json`, `events.csv`, `accel.csv`, `wind.csv`, `notes.json`, `task.json`, `xc.json`, `split.json`, `live.json`, the manoeuvres file) | One folder per flight; the whole game can be rebuilt from these | High for Garud recordings | A restore adds any flight not already there (`data/Backup.kt`), including another pilot's zip | Yes, as the evidence base |
| Logbook index: `data/LogbookIndex.kt`, `LogbookEntry` in `data/Logbook.kt` | Flights, airtime (take-off to landing), date, site name, wing, sample and imported flags, first fix | High; cached by file stamps | `site` is text the pilot edits (`ui/EditFlightScreen.kt`) | Yes, base of the facts builder; places from coordinates, never from the name |
| Summary: `FlightSummary` in `data/Model.kt`, made by `Stats.summarise` (`data/Stats.kt`) | Count, date, recording length, track length, maximum altitude, best climb, pulse, RMSSD | Mixed, see 1.6 | Forgotten Stop, GPS spikes | Care: count and date only |
| Samples: `samples.csv` (and `flight.igc`) | Everything derived: segments, height gained, speeds | GPS once a second; barometric height from the phone or a Bluetooth vario (6.1) | Mock GPS (no check today), car drives | Yes, read once into a facts cache |
| Events: `events.csv`, `EventDetector` in `data/FlightEvents.kt` | Take-off, landing, each thermal with gain, time and average climb, glides, markers | Medium to high: tuned on simulated flights; take-off fires at 15 km/h for 10 s | A car "takes off"; a drive after landing becomes a second take-off and landing pair | Yes, after the plausibility filter (1.7) |
| Airtime: `Gear.airtimeS` in `data/Gear.kt` | Hours | High where events exist | Sums every take-off and landing pair, drives included | Yes, per plausible segment |
| Meta: `meta.json`, `FlightMeta` | App version, wing snapshot, demo flag, source (`garud` or `import`), file name, glider type | High | None | Yes: trust level, wing milestones |
| Accelerometer: `accel.csv`, `AccelPeak` (highest and, from Wave 7, lowest g each second) | g load | Medium: the phone is in the harness, about 5 Hz unless crash detection is on | Noise | Never as a reward |
| Notes: `notes.json`, `FlightNotes`; `rating-skipped` | "How did it feel?" ratings, voice notes, annotations, logbook text | Low: self-report | Inflated ratings, if ratings were rewarded | Never reward the values (1.4) |

### 1.3 What Garud works out from a flight

| Source and file | What it can measure | Trust | Cheating or accidental awards | Use |
|---|---|---|---|---|
| XC score: `data/XcScore.kt`, cache `xc.json` through `data/XcStore.kt`; season `XcSeasons` (best 6 real flights in 365 days) | Free distance, flat and FAI triangles, points | High as maths (within 0.02% of igc-xc-score), but `XcStore.points` scores every sample of the recording | A drive home in the same recording is scored as cross-country | Care: score only the flown segments; always "estimated" |
| Thermals and centring: `data/Circles.kt` (`Circles.of`, score 0 to 100) | Thermals, circles, how well centred | Medium: shown as rough | None | Care (with a confidence floor), and discovery |
| Time split: `data/TimeSplit.kt`, `split.json` | Climbing, gliding, searching; by month | Medium | None | Discovery; care |
| Speed to fly: `data/SpeedToFly.kt` (`StfFlight`) | Share of glide time on speed | Medium to low: generic EN-B polar until the owner's wing is entered (D4) | None | Discovery only |
| Findings: `data/Findings.kt` | Best climb minute, pulse peak, longest glide | Low (says so on screen) | None | Discovery only |
| Tasks: `task.json`, `data/Task.kt`, `TaskProgress.replay` in `data/TaskGeo.kt` | Turnpoints tagged, goal made, optimised distance | High as maths; the pilot makes the task | A one-turnpoint task 50 m from take-off | Care: goal only above a minimum optimised distance |
| Stress: `data/Stress.kt`, `data/Moments.kt` | Stress from pulse against the pilot's own baseline, tensest moments | Medium, strap only | None | Never the values; discovery on the first strap flight |
| Collapse-like moments: `data/Collapses.kt` | Unloading, time to straighten, pulse reaction | Low (beta: "the phone feels the harness, not the wing") | False detections; a "clean flight" count would reward not recording | Never, neither reward nor penalty |
| Manoeuvres: per-flight file `ManoeuvreStore.FILE`, `data/Manoeuvres.kt` | Big ears, spiral, stalls, spin, reserve throw; `found` for confirmed suggestions; `sivCourse` flag | Low: confirmed by the pilot | Counting them would push dangerous manoeuvres | Never count; at most "SIV course logged" |

### 1.4 Judgement, body and self-report

| Source and file | What it can measure | Trust | Cheating or accidental awards | Use |
|---|---|---|---|---|
| Go or no-go: `data/GoNoGo.kt`, `data/Limits.kt`; forecast cache `files/weather/` (`data/WeatherStore.kt`) | Green, yellow or red per hour, with reasons (`Reason.kind` for a limit, `note` for readiness and currency) | Forecast only; limits set by the pilot within `PersonalLimits.RANGES` | The verdict is never stored with the flight; the cache is per place and overwritten; limits can be loosened after a red day | The gate for every award, through enabler E1 (3.8) |
| Currency: `data/Currency.kt` | First flight in 60 days, a new wing under 5 h, a new site beyond 5 km | High (from the logbook) | None | Context for quests and cards; the safety report decides what the flagged flight itself earns |
| Readiness: `files/readiness.json`, `data/Readiness.kt` | Time of each check, sleep, reaction, pulse, variability, score; `sampleBody` marks invented demo values | Reaction test measured; sleep typed; body from a strap or a watch | Rewarding the score would reward gaming the reaction test | Yes for the act (a check on a flying morning); never the score |
| Health Connect: `data/HealthLink.kt` | Last night's sleep, overnight HRV, resting pulse | Medium | None | Never: the Play declaration gives readiness as the purpose (`docs/specs/wave6-7.md`), and the game should not widen it |
| Fear and confidence: `data/Confidence.kt` | Rating trends (5 flights minimum), launch pulse | Low to medium | Rewarded ratings would drift, and the self-awareness gap (B4) needs honest ones | Never the values; discovery at 5 rated flights |
| Scare plan: `files/scare-plan.json`, `data/ScarePlan.kt` | Five steps ticked with dates | Self-report | A trophy for finishing could hurry a pilot back into the air | Never: keep it out of the game entirely |

### 1.5 Gear, licence, sites, online, import, demo

| Source and file | What it can measure | Trust | Cheating or accidental awards | Use |
|---|---|---|---|---|
| Gear log: `files/gear.json`, `GearLog` in `data/Gear.kt` | Reserve packed date and interval, line check, harness check, wing hours | Typed dates; hours from the logbook | Backdating a repack | Yes as a habit ("reserve in date") |
| Licence logbook: `data/Licence.kt`, `data/LicencePdf.kt`; federation, level, number, school and skill dates in `Prefs` | A short skill checklist per federation, with dates; totals | Typed by the pilot; the PDF has an instructor signature line | Self-dating a skill | Care: a progression ladder for students; recognise the signed PDF rather than the tick |
| Atlas site guide: `app/src/main/assets/sites/atlas.json` and `web/sites/atlas.json` (version 2), `data/Sites.kt` (`SiteGeo.distanceTo`, `SiteGeo.atSite` at 15 km) | 5 regions (2 "coming soon"), 8 sites, take-offs, landings, hazards, 4 episodes, tour and enquiry links | Only four points have two agreeing sources (Kerio View take-off, Billing take-off, Bir landing, Harrison's Folly); five Kenya sites have only an area centre; every site `checked: false` | None, if stamps use coordinates | Yes: the Atlas passport (4.1) |
| Saved places: `data/Places.kt` | The pilot's own take-offs and goals | Typed | None | Yes, as site clusters (as `data/Flyable.kt` groups take-offs within 1 km) |
| Tour mode: `data/Tour.kt` (`TourSession`), `backend/supabase/schema.sql` | Role, group code and name | Server data is short-lived (positions 3 days, groups 14 days idle) | A flight is not tagged with the group it was flown in | Yes, once flights carry a tour tag (E5) |
| Live tracking: `live.json` (`data/LiveSession.kt`); PureTrack (6.6) | Flights with tracking on, points sent, battery | High | None | Yes as a safety habit |
| IGC import: `data/FlightImport.kt` | Flights from other varios, the file kept byte for byte, events found again, duplicates by take-off within 30 s and 1 km | Medium for the track; authenticity not verifiable (Garud does not check G records) | Importing invented or another pilot's files | Yes for personal awards (3.10); never for group numbers |
| Sample and simulated flights: `data/DemoFlights.kt` (`demo-` prefix, `isDemo`), `record/DemoFlight.kt` (saved with `demo = true`) | Nothing | Invented | That is what they are | Never |
| Other invented data: `ReadinessCheck.sampleBody`, `GoNoGo.sample`, the sample tour group, `ConfidenceTrend.sampleFeels`, "Simulate a crash" | Nothing | Invented | | Never |
| Settings and contacts: `Prefs` (`data/Settings.kt`), `data/Sos.kt` | SOS and retrieve contacts set, limits set by the pilot (`Limits.setByMe`), wing entered | High | None | Yes: onboarding habits |

Two helpful facts about demo mode: in demo mode, Start always plays the simulated flight (`ui/HomeScreen.kt`
`onStart`, `ui/PreflightScreen.kt`), so a real recording only happens with demo off; and the simulated flight never
writes a recovery journal, so `FlightJournal.recover` only ever saves real flights. Imports and readiness checks can
happen with demo on, which is why the rule is per item ("is this flight or check real?"), not "is demo on?".

### 1.6 Traps in today's numbers

| # | Trap | Where | What the game must do |
|---|---|---|---|
| 1 | XC score over the whole recording | `XcStore.points(f)` maps every sample | Score each plausible take-off to landing segment for the game; leave `xc.json` for the debrief as it is |
| 2 | Track length counts every circle | `FlightSummary.distanceKm` is `Stats.trackDistanceM` | Never a game number; use XC free distance |
| 3 | Recording length is not airtime | `FlightSummary.durationS` runs first to last sample | Use `LogbookEntry.airtimeS` |
| 4 | Altitude and best climb spike | `Sample.baroAltOrGps()` returns the GPS height; `maxClimb` is the single highest sample | Not rewarded (the safety report will likely say never for altitude anyway) |
| 5 | Airtime adds every pair | `Gear.airtimeS` | Plausibility filter (1.7). This already inflates logbook and gear hours today, so it is worth fixing for the logbook too (E4) |
| 6 | No mock-location check | `locationListener` in `record/RecordingService.kt` passes every fix | Count mock fixes (E2); a flight with any is never counted |
| 7 | No verdict with the flight | Go or no-go is worked out only on screen (`ui/GoNoGoScreen.kt`, `ui/GoNoGoParts.kt`, `ui/FlyableScreen.kt`) | E1 |
| 8 | Safety warnings are not in the file | Airspace and terrain warnings are spoken and shown, not saved; the only marker written is "Recording resumed" (`record/FlightRecorder.kt`) | Optional E6, a post-flight airspace check |
| 9 | Ground habits leave no trace | The pre-flight check saves nothing; breathing keeps only its options (`breath.*` in `ui/BreathingScreen.kt`) | E3 |
| 10 | Two clocks | Flight times are GPS times (`loc.time`); readiness and gear dates are the phone's | Order flights by GPS time; count calendar days with `Currency.calendarDays`, so changing the phone's date cannot make a streak |
| 11 | Limits can be loosened after a red day | `PersonalLimits.set` | Keep the limits in force with the verdict (E1) |
| 12 | Editable site names | `ui/EditFlightScreen.kt` | Stamps and "new site" from coordinates only |

### 1.7 Trust levels and the plausibility filter

One function in the game package gives each flight a trust level:

- **Sample:** `DemoFlights.isDemo(id)` or `meta.demo`. Never counts.
- **Mock:** any mock fix (E2). Never counts.
- **History:** imported, and flown more than 92 days before it was imported. Counts for logbook totals and the
  passport only, marked "from your history".
- **Fresh import:** imported within 92 days of the flight. Counts like a recording for personal awards, once judged
  after the fact (E1).
- **Recorded:** a Garud recording. Counts for everything, with `baro` and `pulse` flags for the facts that need them.

92 days because Open-Meteo's forecast API returns up to 92 past days (`past_days`, checked on its documentation page on
24 Dec 2026), so every fresh flight can be judged with the same request the app already makes.

Plausibility, for every take-off to landing pair in a recording:

- Reuse `Armed.isFlight` (`data/Armed.kt`): at least 3 minutes; at least 50 m of height or 1 km of track; not a ride
  that ends 100 m or more above take-off without a 50 m dip. Today it only guards armed recordings.
- Add a road test for the drive down, which `isFlight` passes: a pair with more than a minute above 110 km/h, or one
  whose height above the terrain stays under 30 m when terrain tiles are saved (`data/Terrain.kt`), does not count.
  Ground speed alone cannot tell a mountain road from a downwind glide, so the terrain test matters.
- Tune it on real recordings, as the event detector was tuned. The owner can record one drive and one cable-car ride.
- Offer "Cut the recording here" on the edit-flight screen, so a forgotten Stop can be fixed for the logbook, gear
  hours and XC as well as the game. Armed mode with auto-stop (Wave 5, R4) already avoids most of these.

---

## 2. Discovery: what a new pilot sees, and what is introduced later

### 2.1 Principle

Discovery introduces; it never locks. Every feature stays reachable from Settings, the logbook and an "Everything
Garud can do" list (2.4). What changes is what home and the debrief put in front of the pilot, and when. This extends
the calm home of Wave 5: `HomeTiles.visible` (`ui/HomeTiles.kt`) already hides tiles with no data and shows
everything in demo and edit mode. Discovery adds the moment of introduction: a "New" mark, and two lines saying what
the feature does with the pilot's own numbers.

Two rules that follow from the code:

- **Demo mode shows everything at once,** as R9 does. There is nothing to discover in invented data. (The owner's
  phone keeps demo on from before Wave 5, so he will only see introductions with demo off.)
- **Nothing in the air changes because of discovery.** In-flight pages are the pilot's choice (6.3). Discovery is
  instead used to prepare the pilot, on the ground, for something that will appear in the air. Example: the thermal
  assistant opens by itself when circling (`Prefs.thermalAssist` defaults to `"circling"`), so today its first
  appearance is a surprise inside a thermal. One line after the first flight ("On your next flight, the Thermal page
  shows where the lift was while you circle") removes that surprise.

### 2.2 Day one: never hidden, never marked "new"

| Feature | Where it is | Why it is never hidden |
|---|---|---|
| Start, pre-flight check, armed mode | START tile, `Screen.Preflight`, `ui/ArmedCard.kt` | The first flight must not fail (MARKET_REVIEW) |
| SOS and the SOS contact | In-flight SOS button, home SOS contact tile, `Screen.Sos` | Safety |
| Crash detection (beta) | Settings section in `ui/CrashScreen.kt` | Safety; off by default, so it must be easy to find |
| Airspace and terrain (beta) | Settings; Goal screen "Save map for this area" | Safety |
| Go or no-go, your limits, flyable for you | GONOGO tile, `Screen.GoNoGo`, `Screen.Limits`, `Screen.Flyable` | Judgement before flight is what the game's gate rests on |
| Currency check | Pre-flight row, home card | Safety |
| Live tracking, retrieve, PureTrack | Settings; debrief "Send to retrieve" | Safety |
| Weather | WIND and WINDOW tiles, `Screen.Weather` | Judgement |
| Site guide with its hazards | Home Sites tile ("You are at ..."), `Screen.Sites`, `Screen.Site` | Hazards are safety information; the passport (4.1) is the part that is collected |
| Readiness and breathing | READY and BREATHE tiles | The before-flight routine |
| Gear log (reserve repack) | Home gear row, `Screen.Gear` | Safety |
| Logbook, import, backup | Home logbook, `Screen.Logbook`, `Screen.Import`, `Screen.Backup` | Most pilots arrive with a vario and its files |
| Return after a scare | Debrief "I had a scare" (`ScareLine` in `ui/ConfidenceScreen.kt`) | Support must not wait for a trigger |
| Tour mode | TOUR tile, `Screen.Tour` | Joining is an instruction from a guide |

A unit test should pin this list: no discovery rule may name one of these features.

### 2.3 Introduced through use

| Feature (screen) | Introduced when (the pilot's data) | Where | Trigger in the code |
|---|---|---|---|
| Findings and the single-finding view (`Screen.Finding`) | First real flight with at least 3 minutes of fixes | Debrief game tile | `Findings.of` needs 180 samples |
| Replay and share card (`Screen.Replay`, `Screen.ShareCard`) | First real flight | Debrief | Logbook |
| Thermals and thermal replay (`Screen.Thermal`), centring | First flight with a thermal left | Debrief; "New" on the Thermals tile | `ThermalLeft` in `events.csv` |
| Thermal assistant (in the air) | After the first flight, before the first thermal flight | Debrief, "on your next flight" | `Prefs.thermalAssist` |
| Time split | First flight with a thermal and a glide | Debrief | `split.json` |
| Monthly stats (`Screen.Stats`) | Real flights in two calendar months | Home card | Logbook |
| Stress map and tensest moments (`Screen.Moment`) | First flight with pulse on most samples | Debrief | `data/Stress.kt` confidence rule |
| "Your ratings match your pulse" | Three rated flights with pulse | Debrief | Wave 1, B4 rule |
| Fear and confidence trend (`Screen.Confidence`) | Five rated real flights | Home card | `ConfidenceTrend.MIN_FLIGHTS` |
| Speed to fly (debrief tile; Glide page) | First flight with 30 s of straight glide and a wind estimate | Debrief; Glide page "next flight" | `StfFlight` |
| Cross-country score, season score, Upload to XContest | First flight with more than 3 km free distance on a flown segment | Debrief | Facts (XC of flown segments) |
| Tasks and final glide (`Screen.Task`) | First cross-country flight, or level "XC" or "competition" | Home card | Facts, level |
| Choose your flight pages (`Screen.FlightPages`) | After three real flights | Home card | Logbook |
| Voice announcements; drink and fatigue reminders | After the first flight; reminders after the first flight over 2 h | Debrief | Airtime |
| Low-power mode | First flight whose drain would empty a full battery in under 4 h | Debrief | `BatteryFlight.perHour` in `battery-history.json` (6.5) |
| Bluetooth vario (`Screen.ExtVario`) | First import from a vario's IGC (logger in the header) | Import result | `IgcHeader.logger` |
| Watch or ring (`Screen.HealthLink`) | Three readiness checks without a strap | Readiness result | `readiness.json` |
| Manoeuvres and SIV log (`Screen.Manoeuvres`, `Screen.SivLog`) | First manoeuvre suggestion, or an SIV course marked | Debrief | Manoeuvres file |
| Licence logbook (`Screen.Licence`) | Day one for "student" and "new pilot"; after 10 flights for others | Home card | Level, logbook |
| Glove and sunlight mode | No data can tell (no temperature); Settings and the feature list only | | |
| Trophies, passport, learning cards | Day one, small | Home | The game itself |

### 2.4 How it shows on home

- **"New" mark on a tile.** `BentoGrid` (`ui/Bento.kt`) draws its edit dots in the top-right corner, only in edit
  mode. A `badge: (TileId) -> String?` parameter drawn in the same corner outside edit mode adds the mark without
  touching `packBento` or any saved layout. Style it like the existing "Sample" and "Demo mode on" chips, in green
  (`c.ok`): orange means an action and red is for SOS only (ROADMAP, rule 7).
- **One discovery card at a time** under the grid, next to `CrashReportCard()` and `GoNoGoHomeCards(...)` in
  `ui/HomeScreen.kt` (one line; the card in its own file), on the soft colour of the findings tile: "New for you", a
  title, one line with the pilot's own number ("Your last flight had 4 thermals"), "Show me" and "Later". A dismissed
  card does not come back. Introductions wait in a queue in the order of 2.3 and come at most one a day, so a big
  import never floods home.
- **New tiles:** `TileId.TROPHIES` ("Progress") and `TileId.LEARN`. Saved layouts drop unknown ids and never gain new
  ones (`BentoLayouts.decode`), so: put them in the defaults for new installs (Progress in "Just landed", Learn in
  "Morning"); they appear in "Add a tile" by themselves (edit mode lists every missing id); and append Progress for
  saved layouts when the first trophy arrives, as an active task appends `TileId.TASK` today. `HomeTiles.visible`
  hides both until they have content, with two new `HomeFacts` fields. Each needs a line in `explain(id, demo)`.
- **Keep "At launch" free of game tiles.** That layout is for flying.
- **A Progress hub.** `ui/ProgressPills.kt` already puts Confidence, SIV log and Licence under the grid. Replace the
  three pills with one Progress entry that opens a hub: trophies, passport, cards, confidence, SIV log, licence,
  monthly stats and the season score. Fewer buttons on home, one place for everything that grows over months.
- **"Everything Garud can do":** one list grouped "Before you fly", "In the air", "After landing", "Over months", each
  row with its state (on, new, used) and a link. It makes "never locked" true, and gives the owner a single page to
  point testers to.

### 2.5 Level-aware order

The level asked at sign-up (3.13) changes the order, never the safety set: a student or new pilot meets the licence
logbook on day one and tasks late; an XC pilot meets tasks, the season score and flight pages after the first flight.

---

## 3. Architecture

### 3.1 Shape

```
flight folders + app files + Prefs + atlas.json
      |   read on IO, off the main thread, never while recording
      v
GameFacts builder  ---->  facts cache   files/game/facts.json   (rebuilt when missing)
      |
      v
Engine.evaluate(rules, facts)        pure Kotlin, JVM tests
      |   earned set, each with its evidence
      v
Engine.diff(state, earned)           pure Kotlin
      |   new, kept, held, revoked; features to introduce
      v
GameStore   files/game/state.json   ---->  debrief tile, home card and tile, cabinet
```

### 3.2 Package and files

A new package `com.paraglidingatlas.garud.game` for the pure logic and the stores. The `data` package is flat and the
brief notes duplicate top-level names there as a known merge clash; a separate package avoids it and makes the
"nothing in the air" test (3.7) a simple scan of one folder.

| File | Holds |
|---|---|
| `game/GameFacts.kt` | `FlightFacts`, `GroundFacts`, `Trust`, the builder |
| `game/Plausible.kt` | Take-off to landing segments and the plausibility filter (1.7) |
| `game/Judgement.kt` | The verdict with each flight (E1) |
| `game/Rules.kt` | Rule model, metric vocabulary, parser, validation, safety lint |
| `game/Engine.kt` | `evaluate` and `diff` |
| `game/GameStore.kt` | State file, facts cache, atomic writes, backup extras |
| `game/GameSync.kt` | When to run: debounce, one run at a time |
| `game/Discovery.kt` | Feature ids, the always-visible set, introductions |
| `game/Activity.kt` | The ground-habit log (E3) |
| `game/Cards.kt`, `game/CardStore.kt`, `game/Srs.kt` | Learning cards (3.13) |
| `game/VersionedAsset.kt` | Bundled JSON with a newer remote copy, after `SiteStore` |
| `ui/TrophiesScreen.kt`, `ui/TrophyUi.kt` | Hub and cabinet; debrief tile, home tile and card |
| `ui/PassportScreen.kt`, `ui/FeaturesScreen.kt`, `ui/CardsScreen.kt`, `ui/GameSettings.kt` | The other screens and the Settings section |
| `app/src/main/assets/game/rules.json`, `app/src/main/assets/cards/cards.json` | Bundled content |
| `web/game/rules.json`, `web/cards/cards.json` | Published copies (the Pages workflow already publishes `web/**`) |

### 3.3 Facts

`FlightFacts`, one per flight: id; take-off time (GPS); airtime over plausible segments; trust; `baro`; `pulse`;
take-off position; a site key (1 km cluster); the Atlas site id if any; XC free distance and best type over flown
segments (estimated); thermals and the best gain in one; rated (yes or no only); verdict (go, close, no-go, unknown,
pending); a readiness check the same morning; ground habits before take-off (E3); live tracking on; tour code; SIV
course; task goal made with its optimised distance; segments dropped.

`GroundFacts`: SOS and retrieve contacts set; limits set by the pilot; reserve packed date and interval; line check
date; licence skill dates; cards done; level; install time (`PackageInfo.firstInstallTime`, which separates "from your
history" from "earned with Garud").

Built from `LogbookIndex.load` (cheap, cached), then from each flight's cached files. Only three parts are heavy:
plausibility over the samples, XC of the flown segments and the thermals. They run once per flight and are kept in
`files/game/facts.json` with a `FACTS_VERSION` and the flight's file stamps, the same idea as `LogbookIndex`'s cache
and `xc.json`. The game scores XC with `Budget.LIVE` (16 to 33 ms on a 4 h track on the build box,
`docs/specs/wave4.md`). A phone is slower and each flight's samples must be read, so a 500-flight import may take a few
minutes: in the background, with progress shown, done once, and never while recording.

### 3.4 Rules as data

```json
{
  "version": 1,
  "updated": "2027-01-10",
  "groups": [
    {"id": "milestones", "title": {"en": "Milestones"}},
    {"id": "logbook", "title": {"en": "Your logbook"}},
    {"id": "passport", "title": {"en": "Atlas passport"}},
    {"id": "habits", "title": {"en": "Good habits"}}
  ],
  "rules": [
    {"id": "first-garud-flight", "rev": 1, "group": "milestones", "metric": "flights", "scope": "recorded",
     "atLeast": 1, "title": {"en": "First flight with Garud"}, "text": {"en": "Recorded, saved and debriefed."}},
    {"id": "hours", "rev": 1, "group": "logbook", "metric": "airtime_h", "scope": "any",
     "tiers": [10, 25, 50, 100, 250, 500], "title": {"en": "{n} hours in the air"},
     "text": {"en": "Take-off to landing, every logged flight."}},
    {"id": "atlas-site", "rev": 1, "group": "passport", "metric": "atlas_site_flown", "scope": "any", "each": "site",
     "title": {"en": "{site}"}, "text": {"en": "Flown from {site}."}},
    {"id": "reserve-in-date", "rev": 1, "group": "habits", "metric": "reserve_packed_within_interval",
     "title": {"en": "Reserve in date"}, "text": {"en": "Repacked within your interval."}}
  ]
}
```

- **A closed vocabulary.** Metric names are a Kotlin enum, each with its own tests. A rule names a metric, a threshold
  or tiers, a scope (`recorded`, `fresh` or `any`) and its text. A remote file can add a trophy, a tier or new words;
  it cannot add a metric, so it cannot add code, and cannot reward anything the app does not already count safely.
- **Safety lint,** run in the unit tests and on every downloaded file before use: no rule may use a metric on the deny
  list (Appendix B); every rule goes through the gate (3.7); no em-dashes in the text (as `SitesTest` checks for
  `atlas.json`); every link is https.
- **Text ready for languages:** `{"en": "..."}` objects now cost nothing and let Wave 8.6 translate in the JSON.
- **Features in the same file:** each introduction (2.3) can be an entry with a feature id from a Kotlin enum, its
  trigger metric and its words, so the owner can reword or reorder introductions without a build. Adding a feature
  still needs code.

### 3.5 Engine and evidence

- **evaluate:** the gate first (3.7), then each rule. The evidence is the flight at which a running total crossed the
  threshold (flights in take-off order), the first flight that qualified, or the date of a ground fact. That gives the
  cabinet true dates.
- **Idempotent:** run any number of times, the same facts give the same set. Input order must not matter (a test
  shuffles it).
- **diff:** *new* (shown, or summed up as "from your history"); *kept*; *held* (the evidence flight is waiting for its
  verdict, so nothing is shown and later taken back); *revoked* only when the pilot deletes the evidence flight in the
  app (a tombstone of the id is kept in the state). Flights that are merely absent never revoke anything: Android
  backup keeps settings but not flights (Wave 5 decision), so a new phone without the zip must not lose its trophies.
- **Versioning:** the file's `version` picks bundled or remote; each rule's `rev` marks changes. A raised threshold
  keeps earlier awards; a retired rule keeps its awards, marked retired; `"revoke": true` is only for a rule that
  awarded wrongly.

### 3.6 When it runs

| Moment | Hook | Note |
|---|---|---|
| App open | `MainActivity`, next to `Reports.onAppOpen` | |
| A flight saved, deleted, edited, imported or restored | A new `FlightStore.changes: StateFlow<Int>`, bumped by `FlightStore.save`, `delete`, `updateNotes`, the import and the restore | `FlightRecorder.lastSavedId` is not enough: `MainActivity` sets it back to null as soon as the debrief opens |
| Readiness check saved | Bump in `ReadinessStore.add` | |
| Gear, limits, contacts, licence skills changed | On return to home | Cheap with the facts cache |
| Rules or cards downloaded | `VersionedAsset` refresh | |
| Import finished | `ui/ImportScreen.kt` result | Reveals summed up as one "Found in your history" card |
| Never | While `FlightRecorder.state.value.recording` (armed counts as recording) | |

Every run is debounced (about 2 s), one at a time (a mutex), with atomic writes (temporary file and rename, as
`XcStore.write` and `FlightFiles.writeNotes` do).

### 3.7 No prompts in the air, and nothing for red hours

**In the air.** The game has no feed in `Speech.start` (`record/Speech.kt` is where every in-flight feed is started
and stopped, one line each), never calls `Speech.say`, `VarioSound`, vibration or `NotificationManager`, and shows results only on the
debrief and home, which `MainActivity` never shows while recording (the live screen always wins). A JVM test reads
`src/main/java/com/paraglidingatlas/garud/game/` and fails if any of those names appear. Tests already read files in
the repository this way (`SitesTest` reads `../web/sites/atlas.json`). The game also posts no notifications on the
ground: a nudge such as "flyable today, go and fly" would be the app telling a pilot to launch.

**After landing.** The debrief opens by itself. The game tile sits below "How did it feel?", "Send to retrieve" and the
tour "Landed OK" and "Need pickup" buttons (`RetrieveButton` in `ui/AfterLanding.kt`), and appears only once the
rating is saved or skipped. `ui/FeelCard.kt` asks the pilot to "Rate it before you look at the numbers"; a trophy is a
number. This needs an `onSettled` callback from `FeelCard` (one small change).

**Red hours.** Every game count goes through one gate: real (not sample, not mock), a plausible segment, and a verdict
that is not no-go. A no-go flight earns nothing: no trophy, no stamp, no part of a game total. The logbook, the licence
logbook and currency still count it, since those are records, not rewards. Policies the data supports, for the safety
report to choose:

- *Pending:* a flight not yet judged (offline, no forecast) holds its awards until judged, or until a retry window
  (say 7 days) ends.
- *Unknown* after that window: if it earned nothing, a pilot without signal for a week loses out; if it earned
  normally, not looking at the forecast would slip past the gate. Judging after the fact (3.8) is what keeps this case
  rare.
- *Yellow:* the reasons are typed (`Reason.kind` for a limit near, `note` for readiness or currency), so the rule can
  differ by reason.

### 3.8 Enabler E1: a verdict with every flight

- At save, write `judgement.json` into the flight folder: take-off time and place, the hour judged, the verdict and its
  reasons (`GoNoGo.judge`), the limits in force, readiness and currency at the time (both pure to work out for any
  date), the forecast's fetch time, and a `source`: `seen` (a cached forecast within 10 km fetched before take-off) or
  `after`. Nothing runs in the air: at save time the cache is normally still the one from before take-off, since the
  weather is only refreshed by screens that do not show while recording.
- `after`: the same request as `Weather.url` (`data/Weather.kt`) with `&past_days=N` (Open-Meteo allows 0 to 92), read
  by the same parser; imports batched with the many-place request `data/FlyableStore.kt` already makes. Older history:
  Open-Meteo's Historical Forecast API (`historical-forecast-api.open-meteo.com`, coverage from about 2022; whether it
  carries the pressure-level winds go or no-go uses must be checked), or unknown.
- Useful without the game: one debrief line, "Take-off 13:10: yellow, gusts 23 km/h, your limit 25."
- `judgement.json` joins the known file names in `data/Backup.kt`: the export zip only takes, and a restore only
  accepts, file names `Backup` knows, and quietly leaves the rest out.

### 3.9 Storage, backup and restore

- `files/game/state.json`: awards (rule id, rev, evidence ids and time, awarded time, history mark), introductions
  (introduced, opened, dismissed), tombstones of deleted flights, the last rules version. Tens of kilobytes.
- `files/cards/progress.json`: card progress (3.13).
- `files/game/facts.json`: a cache, never backed up.
- Android backup: add the state and card progress to `app/src/main/res/xml/data_extraction_rules.xml` and
  `backup_rules.xml`, as `scare-plan.json` was added in Wave 7.
- Export zip: carry both as extras like `gear.json` (`Backup.EXTRAS`), merged on restore (the union of awards,
  earliest dates kept).
- New per-flight files from the enablers (`judgement.json`, `tour.json`) go into `Backup`'s known names, or the zip
  would leave them out without a word.

### 3.10 Imported history

- Imports are first-class: the committee found most pilots keep their vario and will feed Garud its files.
- *Fresh imports* (within 92 days): judged after the fact; earn like recordings for personal awards.
- *History* (older): logbook totals and the passport, marked "from your history" with the real date. Firsts that mean
  "your Garud journey" (first Garud recording, first strap flight) never come from history.
- After an import: one summary in the import result and on home ("Found in your history: 214 h, 31 sites, Kerio Valley
  stamp"), not one reveal per trophy.
- Never for group numbers: an IGC file cannot be verified.
- Test with the files already in `app/src/test/resources/igc/` (`xctrack_kerio.igc` should stamp Kerio Valley as
  history).

### 3.11 Remote updates

- `VersionedAsset` generalises `SiteStore`: the bundled asset, a copy on GitHub Pages, the higher version wins, at most
  one download a day (`SiteChoice.shouldFetch`), a size cap (`SiteStore.readCapped`), parse and validate or ignore,
  https links only. Use it for rules and cards. Leave `SiteStore` as it is for now: its tests pin its behaviour.
- The same "published copy matches the bundled one" test as `SitesTest.publishedCopyMatchesTheBundledOne`.
- Pages publishes on every push to `web/**` (`.github/workflows/pages.yml`). Everything there is public, which is fine
  for rules and cards.

### 3.12 Screens

| Screen | What it shows |
|---|---|
| `Screen.Trophies` (the Progress hub) | Groups of trophies; the next one or two in each group with progress; history marks; links to confidence, SIV log, licence, stats |
| `Screen.Trophy(id)` | One trophy: words, date, the flight it came from (opens its debrief), share image |
| `Screen.Passport` | Atlas regions and stamps, episodes, tour and enquiry links (may be a tab of the hub) |
| `Screen.Features` | Everything Garud can do (2.4) |
| `Screen.Cards`, `Screen.Card(id)` | The deck and one card (G2) |
| Debrief `GameDebriefTile(f)` | Earned on this flight, introduced by it; after the rating |
| Home | Progress and Learn tiles, "New" marks, the discovery card |
| Settings "Trophies and learning" | Show trophies, introduce features as I go, level, reset introductions |

Each route is one `Screen` case with its `key` and `parse` line in `ui/Router.kt` and one line in `ui/Screens.kt`.
The share image reuses the share-card renderer (`data/ShareCard.kt`, `ui/ShareCardRender.kt`). Emblems: plain shapes
drawn in Compose (ring and glyph, like `Ring` in `ui/Bento.kt`), solid colours, no gradients, never red; if the owner
wants artwork for passport stamps, one illustration per destination from Canva, bundled as images.

### 3.13 Learning cards

```json
{
  "version": 1,
  "levels": ["student", "new", "club", "xc", "comp"],
  "topics": [{"id": "weather", "title": {"en": "Weather"}}],
  "cards": [
    {"id": "gust-spread", "rev": 1, "topic": "weather", "levels": ["student", "new", "club"],
     "title": {"en": "Gust spread"},
     "body": [{"en": "..."}],
     "quiz": {"q": {"en": "..."}, "options": [{"en": "..."}, {"en": "..."}], "answer": 0, "why": {"en": "..."}},
     "triggers": [{"limit": "SPREAD"}, {"limit": "GUST"}],
     "sources": [{"title": "...", "url": "https://..."}],
     "episode": {"title": "...", "url": "https://paraglidingatlas.com/episodes/..."},
     "reviewed": {"by": "...", "on": "2027-01-05"}}
  ]
}
```

- **Level at sign-up:** there are no accounts, so "registration" is the welcome cards (`ui/WelcomeScreen.kt`, three
  today). Add a fourth, "Your flying": student, new pilot, club pilot, XC pilot, competition, with tandem and
  instructor as extra roles; federation shared with the licence logbook (`Prefs.licenceFederation`). Stored in one
  `Prefs` field, `pilotLevel`: the only new `Prefs` field the game needs. Everything else lives in the game's own
  files, because `Prefs` is the busiest merge point of every wave. The logbook can suggest a change ("214 h logged:
  move to club pilot cards?"), never make one.
- **Triggers,** a closed vocabulary in Kotlin: currency kinds (`CurrencyKind`), go or no-go limit kinds (`LimitKind`),
  first thermal, first strap flight, a collapse-like moment found, a manoeuvre type logged (theory only, "with an
  instructor"), a new Atlas site (site id), a licence skill, the start of a season. Cards answer "why did this matter
  on my flight?" on the ground.
- **Progress and repetition:** `files/cards/progress.json` (box, next due day, seen, right, wrong, the card's rev);
  Leitner boxes with a fake clock in tests. The cards screen cannot open in the air (the live screen wins).
- **Content pipeline:** cards written in a spreadsheet, one row each, so the owner and an instructor can review
  without touching JSON; a small script makes both JSON copies. Tests require a source, a reviewer and a date on every
  card, known levels and topics, https links and no em-dashes. Unreviewed cards are dropped when the deck loads.
- **Report a problem with this card:** sends the card id through the existing feedback channel (`data/Reports.kt`,
  Supabase `report_problem`).
- **From the episodes:** the owner's episode transcripts can give draft cards, credited to the guest and linking the
  episode, reviewed like any other card.

### 3.14 Code to reuse

| Piece | Path | Reused for |
|---|---|---|
| Logbook index and entries | `data/LogbookIndex.kt`, `data/Logbook.kt` | Base of the facts |
| Flight files and atomic notes writes | `data/FlightFiles.kt` | Reading flights; the write pattern |
| XC scorer with budgets | `data/XcScore.kt` (`Budget.LIVE`) | XC of flown segments |
| Not-a-flight test | `Armed.isFlight` in `data/Armed.kt` | Plausibility |
| Airtime | `Gear.airtimeS` in `data/Gear.kt` | Per segment |
| Currency and calendar days | `data/Currency.kt` | Day counting, "new site" |
| Verdict maths, limits | `data/GoNoGo.kt`, `data/Limits.kt` | E1 |
| Forecast request and parser, many places | `data/Weather.kt`, `data/FlyableStore.kt` | E1 after the fact |
| Bundled plus remote JSON | `SiteStore`, `SiteChoice`, `readCapped` in `data/Sites.kt` | Rules and cards |
| Distance to a site | `SiteGeo.distanceTo` in `data/Sites.kt` | Stamps |
| Steps with ticked dates | `data/ScarePlan.kt` pattern | Onboarding quests (not the scare plan itself) |
| Share image | `data/ShareCard.kt`, `ui/ShareCardRender.kt` | Trophy and recap images |
| Bento parts | `ui/BentoParts.kt`, `ui/Bento.kt` (`BTile`, `Pill`, `WidePill`, `Kicker`, `Ring`) | Every screen |
| Newest flight of its kind | `rememberIsLatest` in `ui/AfterLanding.kt` | Debrief tile on the newest flight only |
| Seeded invented flights | `DemoFlights.Generator` | Tests |
| IGC test files | `app/src/test/resources/igc/` | Import tests |
| Feedback sender | `data/Reports.kt` | Card problem reports |
| SQL helpers and rate limits | `_garud_*` functions in `backend/supabase/schema.sql` | Group goals |

### 3.15 Files that change, and the merge clashes to expect

| Shared file | Change | Clash risk |
|---|---|---|
| `ui/Router.kt`, `ui/Screens.kt` | New routes | High (every wave) |
| `ui/HomeScreen.kt` | Discovery card line, Progress entry, tile taps, badges | High |
| `ui/Bento.kt` | Two tile ids, the badge parameter, tile content | High |
| `ui/HomeTiles.kt` | Two visibility cases and `HomeFacts` fields | Medium |
| `ui/ProgressPills.kt` | Becomes the Progress entry | Low |
| `ui/DebriefScreen.kt`, `ui/FeelCard.kt` | Game tile; `onSettled` | High (the debrief) |
| `ui/WelcomeScreen.kt` | Level card | Low |
| `ui/SettingsScreen.kt` | One section line | Medium |
| `ui/ImportScreen.kt` | History summary | Low |
| `data/Settings.kt` | `pilotLevel` | High |
| `data/FlightStore.kt` | `changes` flow | Medium |
| `data/FlightFiles.kt`, `data/Backup.kt`, `res/xml/` backup rules | New file names | Medium |
| `record/RecordingService.kt`, `record/FlightRecorder.kt` | Mock-fix count (E2) | Medium |
| `data/Weather.kt` | `past_days` request (E1) | Low |
| `ui/EditFlightScreen.kt` | Cut the recording (E4) | Low |
| `ui/PreflightScreen.kt`, `ui/BreathingScreen.kt`, `ui/GoNoGoScreen.kt`, `ui/SiteScreen.kt` | One activity-log line each (E3) | Low |
| `ui/TourScreen.kt`, `ui/TourGuideScreen.kt`, `backend/supabase/schema.sql`, `test.sql` | Group goals (G3) | Medium; high if Wave 8.2 or 8.4 run at the same time |
| `MainActivity.kt` | Run on app open | Low |

Lead pre-work, as in Waves 5 to 7: routes with stub composables in each builder's files; the new parameters on
`HomeScreen`, `DebriefScreen`, `FeelCard` and `SettingsScreen`; the `BentoGrid` badge parameter; the `Prefs` field;
`FlightStore.changes`; the new file names in `FlightFiles`, `Backup` and the backup rules. Builders then own their
files and touch shared ones only with marked one-line additions.

### 3.16 Tests

- **Engine (pure):** each metric; tiers; "each" rules; evidence dates; idempotence; shuffled input; revocation only on
  deletion; grandfathering on a new rev; retired rules; bundled against remote version; broken or unknown-metric files
  refused.
- **Properties that protect the owner's rules:** adding any sample, simulated or mock flight never changes the earned
  set; adding a no-go flight never adds an award; a pending flight is held, not shown; the 92-day line between fresh
  imports and history; calendar days across time zones (as the currency tests do).
- **Safety lint and structure:** no rule on a denied metric; no discovery rule on an always-visible feature; the game
  folder never names `Speech`, `VarioSound`, vibration or notifications.
- **Facts builder:** temporary flight folders written with `FlightFiles.write` (as `FlightFilesTest` does), seeded
  `DemoFlights.Generator` flights, and the IGC files in test resources.
- **Plausibility:** a drive after landing; a ride up (the `Armed.isFlight` cases); a top-landing and relaunch that
  counts; a downwind glide at 75 km/h that counts.
- **Judgement:** a verdict from the saved Open-Meteo responses in `app/src/test/resources/weather/` at a take-off hour;
  no forecast within 10 km gives unknown; a `past_days` response parses.
- **Cards:** the bundled deck validates; the published copy matches; level stacking; repetition with a fake clock;
  triggers.
- **Server (G3):** `backend/supabase/test.sql` on local Postgres 16, as Waves 3 and 5 did: wrong tokens, ranges, rate
  limits, cleanup with the group.
- **Screens:** Paparazzi added for the check and removed before committing (brief, section 7): hub, trophy, passport,
  debrief tile, home with a "New" mark and the discovery card, feature list, cards and quiz, the level welcome card;
  light and dark; 360 dp wide.
- **Timing:** no wall-clock assertions in game tests; `XcScoreTest.liveBudgetIsFastOnAFourHourTrack` already shows
  timing tests fail when builds share the box.
- Rough size: 100 to 150 new unit tests across G0 to G3.

---

## 4. The owner's business

### 4.1 The Atlas passport

- **A stamp per Atlas site,** earned by a real flight whose take-off lies within 5 km of one of the site's take-offs
  (the same distance as currency's "new site", `Currency.NEW_SITE_M`), or within a wider radius of the area centre for
  sites that have no take-off point yet (five of the six Kenya sites today). Coordinates only, never the editable site
  name.
- **Regions:** "Kenya: 2 of 6 sites". Kazakhstan and Peru are "coming soon" in `atlas.json` and show only their enquiry
  link, so the passport points at the next trip without hard selling.
- **Each stamp** carries the site's episodes (already in `atlas.json`), "Fly it with the Atlas" (the region's tour
  link) and the site briefing (which is always reachable anyway).
- **From history:** old IGC files from earlier Kenya or Bir trips stamp the passport the day they are imported. Tour
  alumni see their trip in the app at once.
- **No build needed for new destinations:** a site added to `web/sites/atlas.json` extends the passport. The owner's
  site work (`docs/sites-review.md`) becomes game content as well.
- **A map of where you have flown:** the ground map (`Screen.Map`, `ui/FlightMap.kt`) can show the pilot's take-offs
  (first fix of every flight, already in `LogbookEntry`) and the Atlas stamps. This is the "explore" part of the
  Pokémon Go idea, with real places. S to M.

### 4.2 Episodes and the newsletter

- **Do not "unlock" episodes.** They are public pages and the owner's marketing; locking them would only annoy
  listeners. Frame them instead as part of each stamp and each card: "Listen to the episode about this site".
- **Episode-derived cards** (3.13) send pilots to episodes at the moment the subject matters to them.
- **Newsletter:** one link on the passport screen to the sign-up page on paraglidingatlas.com; Garud collects no email.
  The URL is not in the repository yet. Put it in `atlas.json` as a top-level `newsletter` field (https, checked like
  the other links) so it can change without a build. Keep tour dates out of the app: `SitesTest` already checks that
  the guide names no departure year.

### 4.3 Tour groups

- **Tour tag (E5):** a flight saved while the pilot is in a group gets `tour.json` (code, group name, role). Needed for
  group goals and for the end-of-tour report the committee proposed (MARKET_REVIEW 8.2).
- **A group goal, numbers only:** the guide picks from a fixed list (group hours, everyone flies N sites, everyone
  flies N times); no free text. A new table with security-definer functions, in the same style as the live service:

```sql
create table if not exists public.group_flights (
    group_code  text not null references public.groups (code) on delete cascade,
    handle      text not null,  -- _garud_handle(code, track id): never the track id itself
    flight_key  text not null,  -- take-off time in ms: one row per flight, so a retry is safe
    airtime_s   int  not null check (airtime_s between 0 and 43200),
    site_key    text null,      -- a hash of the 1 km cell, no coordinates
    at          timestamptz not null default now(),
    primary key (group_code, handle, flight_key)
);
alter table public.group_flights enable row level security;  -- and no policies, as every other table
-- push_group_flight(p_code, p_id, p_token, p_flight_key, p_airtime_s, p_site_key): pilot in the group only
-- get_group_board(p_code, p_id, p_token): totals and each pilot's numbers by handle; a name only if that pilot shares it
-- set_group_goal(p_code, p_guide_token, p_kind, p_target): kind from a fixed list
```

  Only Garud recordings are pushed (not imports). Rows go with the group (14 days idle). Rate limits per track, as
  `_garud_check_rate` does per table. The live-tracking privacy note in Settings gains one line.
- **Atlas tours:** a `groups.atlas` flag that the owner sets in Supabase for his own groups (no app screen), so an
  "Atlas tour" stamp cannot be made by anyone who starts a group.
- **End-of-tour recap:** made on each pilot's phone from the flights tagged with the tour: flights, hours, sites,
  stamps, the best moment; group totals when online; a share image through the share-card renderer; and a link for a
  testimonial, which fixes the missing testimonials the brief noted.

### 4.4 Social play in a small market

Feasible without moderation:

- Group goals and the group board above: people who know each other, numbers only, a guide who can already remove a
  pilot (`remove_pilot`), data deleted with the group.
- Share images of a trophy, a stamp or the recap, through the share sheet, as the share card already works. This puts
  Garud and the Atlas name on Instagram at no cost and needs no social graph.

Not advised:

- **Global or season leaderboards:** the service has no accounts and its publishable key is public by design
  (`docs/specs/wave3.md`), and flights cannot be verified on the server, so any public table could be filled with
  invented numbers. XContest already runs the leaderboard pilots trust.
- **Friends, follows, feeds, kudos, comments, public profiles:** they need accounts (8.4), moderation and a privacy
  review, and reach. At 1% of about 127,000 pilots, a user's friends are rarely on Garud; tour groups are the one place
  where the people are together.
- **Cloud sync of game state on its own:** without accounts there is nothing to sync to. The state travels in Android
  backup and the export zip; sync it with the logbook when 8.4 arrives.

### 4.5 Money

The committee advised keeping safety free and charging, if at all, for coaching history, cloud backup and guide or
school licences (MARKET_REVIEW). From the fit angle, trophies, passport and the core deck should stay free: they bring
pilots back and point them at tours and episodes. Instructor-written courses or school decks could later be a paid or
school item, which is an owner decision.

---

## 5. Effort and waves

### 5.1 Components

| Id | Component | Effort | Notes |
|---|---|---|---|
| E1 | Verdict with each flight (`judgement.json`), after-the-fact check, debrief line | M | Useful on its own |
| E2 | Mock-location count in `meta.json` | S | `Location.isMock` from Android 12, `isFromMockProvider` before |
| E3 | Ground-habit log (pre-flight check, breathing, go or no-go opened, site guide opened) | S | One line per screen |
| E4 | Plausible segments, and "Cut the recording here" | M | Also fixes logbook and gear hours |
| E5 | Tour tag on flights | S | |
| E6 | Post-flight airspace check over the track (optional) | M | `AirspaceGeo` and `AirspaceWarner` replayed over the track, where airspace is saved |
| G0.1 | Game package, facts builder, trust, facts cache | M | |
| G0.2 | Rules model, vocabulary, parser, safety lint, bundled and remote files | M | |
| G0.3 | Engine, state store, backup and restore, hooks | M | |
| G1.1 | Progress hub, cabinet, trophy screen, debrief tile, home tile, share image | M to L | |
| G1.2 | Discovery: feature list, introductions, "New" marks, discovery card, Settings section | M | |
| G1.3 | Atlas passport, map of where you have flown, history summary after import | M | |
| G1.4 | Rules content v1 (owner with the safety report) | S | Content, not code |
| G2.1 | Card model, store, remote copy, validation, spreadsheet pipeline | M | |
| G2.2 | Deck and quiz screens, repetition, Learn tile | M | |
| G2.3 | Level at sign-up, stacking, triggers, level suggestions | M | |
| G2.4 | First deck written and reviewed by an instructor | L | People's time; the long pole |
| G3.1 | Tour group goal and board (Supabase and app) | L | Migration applied with the owner present |
| G3.2 | End-of-tour recap, Atlas-verified groups | M | Overlaps MARKET_REVIEW 8.2 |

### 5.2 Waves

- **G0, foundations** (one builder, in order, like Wave 0, because it touches the shared recording and file code): E1,
  E2, E3, E4, E5, G0.1 to G0.3, after the lead's pre-work. The engine runs silently; a plain list in Settings shows
  what it found, for checking. Owner check: import old IGC files, look at the list, turn demo on and off.
- **G1, trophies, passport and discovery** (three builders): A G1.1, B G1.2, C G1.3; the lead writes rules v1 with the
  safety report's list. Cold review focused on rule 5, red hours, demo and imports.
- **G2, learning cards** (three builders): A G2.1, B G2.2, C G2.3; content written and reviewed alongside, so the deck
  is ready when the code is.
- **G3, tour goals and recap** (two builders): A G3.1, B G3.2, tested on local Postgres 16 first.

**A Kenya-ready subset** (tours from 18 Jan 2027), if the owner wants one: E1 (the verdict line on the debrief), E5,
the passport and the recap, without discovery or cards. Two cautions. The brief's plan still starts with "prove the
idea on one flight", and no owner test report has arrived since 0.1.16; his reports and fixes come first. And the game
reads data not yet checked on real flights (event detection, collapse-like moments, the new altimeter heights), so its
thresholds should be tuned after the first real flights. None of it runs in the air, which keeps the risk on the
ground.

### 5.3 Owner decisions this raises

1. Do imported flights count, and is 92 days the right line between fresh imports and history?
2. A flight whose verdict stays unknown: does it earn? (safety report)
3. Yellow hours: do they earn, and for which reasons? (safety report)
4. The newsletter link in the app, and its URL (into `atlas.json`).
5. Passport stamps: plain emblems first, or one Canva illustration per destination?
6. Tour board: may pilots in a group see each other's names (opt-in proposed)?
7. Atlas tours: he sets the flag in Supabase for his own groups.
8. Cards: who reviews them (named on each card), which sources may be quoted, and whether episode transcripts may be
   used for drafts.
9. Trophies, passport and the core deck free (recommended), or part of a later Pro?

---

## Appendix A. Candidates the data supports today

For the safety and psychology reports to choose from. "Ready" means the data exists now; otherwise the enabler is named.

| Candidate | Metric and source | Ready | Scope | Note |
|---|---|---|---|---|
| First flight with Garud | flights, logbook | Ready | Recorded | |
| First flight with a strap | pulse on most samples | Ready | Recorded | |
| Flights 10, 25, 50, 100, 250, 500 | flights | Ready | Any | Gate applies |
| Hours 10 to 500 | airtime over plausible segments | E4 | Any | |
| Days flown | calendar days of take-off | Ready | Any | Not consecutive days |
| Sites flown | 1 km take-off clusters | Ready | Any | |
| Atlas site stamps, regions | `SiteGeo.distanceTo` against `atlas.json` | Ready | Any | Coordinates only |
| First thermal climb | `ThermalLeft` with 100 m or more gained | Ready | Recorded or fresh | |
| First cross-country (3 km, 10 km free distance) | XC of flown segments | E4 | Recorded or fresh | Estimated; safety report on further tiers |
| Task goal made | `TaskProgress.replay`, optimised distance over a floor | Ready | Recorded | |
| Readiness check on flying mornings | `readiness.json` before take-off | Ready | Recorded or fresh | The act, never the score |
| Pre-flight check before the flight | activity log | E3 | Recorded | |
| Go or no-go looked at before the flight | activity log | E3 | Recorded | |
| Site guide read before a new site | activity log and currency SITE flag | E3 | Recorded | |
| Live tracking on | `live.json` | Ready | Recorded | |
| SOS contact, retrieve contact, own limits set | `data/Sos.kt`, `Prefs`, `Limits.setByMe` | Ready | Ground | Onboarding |
| Reserve and line check in date | `gear.json` | Ready | Ground | Typed dates |
| SIV course logged | `sivCourse` in the manoeuvres file | Ready | Any | Never the manoeuvres |
| Licence PDF made, skills signed | licence store | Ready | Ground | Typed |
| Cards done by topic | card progress | G2 | Ground | |
| Flew with an Atlas tour | tour tag and the `atlas` flag | E5, G3 | Recorded | |

## Appendix B. Never reward, from the data side

Each is either untrustworthy as measured, or a push towards risk, or would spoil a measurement other features need.

- Maximum altitude and best climb (GPS height and single samples; and a push to go higher).
- Longest single flight (recording length is not airtime; and fatigue).
- Track length (counts every circle).
- Collapse-like moments, in either direction, and every manoeuvre count (spiral, stalls, spin, reserve throw).
- Pulse, stress, variability, readiness score, sleep and anything from Health Connect.
- "How did it feel?" values, the confidence trend and the self-awareness gap (ratings must stay honest).
- The scare plan.
- Consecutive flying days (weather decides them; the psychology and safety reports will cover streaks).
- Anything from sample, simulated or mock flights, from the sample forecast, the sample tour group or the sample
  readiness values.
- Flights on a no-go verdict, and (once E6 exists) flights through warned airspace.
- Anything shown, spoken or felt in the air.
