# Lane 10: an honest audit of Garud itself (27 Dec 2026)

Method: read the Compose code under `app/src/main/java/com/paraglidingatlas/garud/` and the brief; rendered the four
chat-14 mockup boards to PNG with a small template shim and looked at them: `/tmp/claude-0/s/147559306459/scratchpad/edge/10-garud-audit/{Main,CompassMain,Palettes,SportStyle}.png`.
The app's own screens are described from code, not from a phone: there is no emulator in this box and Paparazzi is not
in the repository (`docs/PROJECT_BRIEF.md` section 7). Paths below are relative to that source folder unless they start
with `docs/` or `app/`.

## 1. Headline finding

Garud's one real difference, the pilot's body laid over the flight, is almost invisible in everything a stranger would
see. In flight it is an 88 dp tile at the bottom of one page with a drawn (not measured) heartbeat line. After the
flight the stress map sits a dozen or more items down the debrief. It is absent from the replay, absent from the share
card (which shows airtime, distance, maximum altitude and best climb, the same four numbers as any flight recorder) and
absent from all four chat-14 mockups. The eagle exists only as the launcher icon and a 72 px square on shared images.

So "fairly good but no edge" is literal: every visible surface is a well-made version of a thing that already exists
(big number in a rounded tile, arc dial, compass rose, track on a topo map), while what only Garud has is shown as
small print. The edge does not need new data. It needs one of the under-played assets promoted to
the hero of the three surfaces that matter for publicity: the share image, the replay and the first screen after
landing. The code makes that cheap: the share card is 222 lines of plain Canvas and the stress colours for every track
point already come out of one function.

## 2. Product-by-product notes: what each surface looks like today

**Frame of every flight page** (`ui/LiveScreen.kt:277-388`): a status row (recording time, red SOS chip, battery,
lock, "Sound on"), a horizontal pager, a row of text tabs, and a full-width "Hold to land and save" button. Background near-black `#0A0B0D` or light grey `#ECEEF1`, tiles with 22 dp corners, Inter Tight
in bold and extra-bold (`ui/Bento.kt:76-103`).

**Thermal page** (`LiveScreen.kt:443-510`): one hero tile that cross-fades over 400 ms to green `#0E9F7E` from +0.3 m/s
and to orange below -2.5 m/s. Inside: a 270 degree white arc from -4 to +4 filled from zero (18 dp stroke, nine ticks),
the climb at 100 sp, "30 s average" under it. Below: Altitude and Ground speed half tiles (40 sp numbers, a wind line
"Wind 11 km/h from W" or "Wind: circle once"), then the pulse tile: "Pulse · calm / working / high · breathe out",
bpm at 36 sp, a sparkline and a looping ECG shape.

**Thermal assistant** (`ui/ThermalAssistUi.kt`): while circling, the ring gives way to a near-black panel: the last 60 s
of fixes as dots coloured sink-red through yellow to lift-green, growing with recency, a faint 50 m scale ring, a north
tick, a yellow glider triangle in the middle, and a dashed white line to a white ring marking the likely core. Drift is
taken out with the wind estimate. Climb number shrinks to 76 sp above it; one text line gives the core.

**Glide page** (`LiveScreen.kt:600-693`): dark hero with the glide ratio at up to 110 sp ("8.4 : 1"), a to-scale side
view (white line dropping against a dashed level line, small yellow wing arc) and "Each km forward costs 119 m of
height". With a goal the side view becomes the "goal horizon": glider, glide line, terrain profile (beta) and a flag,
"Arrive 180 m above X". Then Sink and Ground speed half tiles, a "Fly 46 km/h · Faster · MC 0" tile and "Back to
take-off · Within glide".

**Map page** (`LiveScreen.kt:873-919`, `ui/FlightMap.kt`): an OpenTopoMap raster (beige topographic style, light even
when the app is dark) in a 22 dp rounded box; track as a 4 dp orange line with white casing, blue dot with a blue
arrow for the glider, white triangle for take-off, green flag and dashed green line for the goal, airspace outlines,
task cylinders; stacked chips top-left (goal, wind, XC score).

**Vario and custom pages** (`ui/FlightPagesUi.kt:186-311`, `data/FlightPagesSetup.kt:32-51`): a black page with the
climb at up to 220 sp; up to three "Boxes" pages from 19 box types, each a label and a number.

**Replay** (`ui/ReplayScreen.kt`): 300 dp map (whole track pale orange, flown part bright orange, glider dot), three
readouts (Altitude, Climb, Pulse), an altitude chart with a cursor, an orange scrub bar with stop ticks, "previous
stop / play / next stop", speeds 1x, 10x, 30x, 60x. Flat, north-up, 30 frames a second at most.

**Debrief** (`ui/DebriefScreen.kt:155-300`), in order: "How did it feel?" card (if unrated), dark hero (airtime at
60 sp, distance, max altitude, best climb), verdict row, logbook line, retrieve, Replay and Share card buttons, game
tile, findings (three numbered rows), time split, thermals list, task, XC score, altitude chart (line coloured by
stress when there is pulse), pulse chart, **then** the stress map: a 260 dp topo map with the track coloured calm blue
`#2B8FD6` through violet to tense red `#E5484D`, titled "Where you tensed up", and five "Tensest moments" rows
(`ui/StressUi.kt:217-286`). After that manoeuvres, pulse averages, variability, speed to fly, voice notes.

**Share card** (`ui/ShareCardRender.kt`, `data/ShareCard.kt`): 1080 x 1350 or 1080 x 1920 PNG in the app's light or dark
colours. Orange square with the eagle, "Garud", date; site name at 64 px; a plain tile with the track as an orange
line with a soft orange under-stroke, take-off triangle, landing ring, scale bar; a dark tile with "Airtime" at 170 px;
three rows (Distance, Max altitude, Best climb); optional "Average pulse 112 bpm". The screen itself says "No map tiles
on the card: the track is drawn to scale on a plain background" (`ui/ShareCardScreen.kt:151`).

**Home** (`ui/Bento.kt:157-177, 325-560`, `ui/HomeScreen.kt`): "Garud" wordmark, then a 4-column Bento grid in three
layouts (Morning, At launch, Just landed). Morning: a dark "Body and air · Ready when you are" tile with a lime ring,
orange "Start flight" tile, readiness ring, go or no-go, thermal window, wind, pulse with ECG, variability, focus,
sleep, 30-day airtime, last flight; logbook list below. With demo mode off and no strap or history several tiles show
a dash.

**Game layer** (`ui/TrophyUi.kt:86-124`, `ui/PassportScreen.kt`, `ui/GoodCallScreen.kt`): a trophy is a thin ring in the
shelf colour with a stick glyph (glider, tick, peak); passport stamps are rings in rows; a Good Call is a form (where,
what I saw, what I decided) plus a "forecast at the time / looking back" table. Trophy and season images are drawn like the share card.

### The chat-14 mockups (seen rendered)

- **Speed dial** (`Main.dc.html`, `Dial.dc.html`): a square tile with a 250 degree arc of 20 blue blocks filled by
  ground speed, "23 km/h ground" in the middle, a white pointer, a hollow yellow pointer for the airspeed estimate with
  a yellow arc between them (the wind), a trim tick, a full-bar band, a green diamond for speed to fly, "Fly 46 · air
  38" beneath. Whole tile orange with "SLOW" below 24 km/h estimated airspeed.
- **Wind and direction ring** (`CompassMain.dc.html`, `Compass.dc.html`): a track-up compass rose with 72 ticks and
  N/E/S/W, a yellow wedge for the wind with "15 from left" in the corner, T and G discs on the rim, and in the centre a
  glowing disc with "Climbing +2.2" that fills gold in lift and magenta in strong sink. It reads as a marine or
  watch compass with a vario in it.
- **Six looks** (`Palettes.dc.html`): the same ring and dial on six gradient grounds (violet with gold, teal with mint,
  charcoal with yellow, navy with ice blue, black with lime, brown with turquoise), blurred glow behind the disc.
- **Sport-watch style** (`SportStyle.dc.html`): pure black, Barlow Condensed numbers, a thin five-zone climb ring
  ("CLIMB · ZONE 4 +2.4"), hairline 2 x 2 data grid, zone bar and two-minute bars; a Glide screen with a heading tape
  and a thin speed arc; an after-flight summary with the track coloured by climb zone, six numbers (one is "Avg pulse
  112"), "Time in climb zones" bars and an orange "Share flight" button.

### Frank critique: why it reads as "fairly good but no edge"

1. **The hero of every page is a number.** Climb at 100 sp, glide at 110 sp, vario at 220 sp, airtime at 60 sp on the
   debrief and 170 px on the share card. Bento is the grid of numbers with rounder corners. The mockups keep the model
   and swap the number's frame (ring, arc, tape).
2. **Every mockup is a known instrument archetype.** Segmented speed arcs, compass roses with wind wedges, zone rings
   and heading tapes are what sailing displays, watches and varios already draw. Climb-coloured thermal views are in
   rival apps too: Gaggle's thermal assist is "from above, the triangle represents you, colours show the lift and sink
   pattern" ([Gaggle help](https://gaggle-marketing.pages.dev/help/items/instruments-thermal-assist)), and Parafly, new
   on the store this month, lists vario, thermal assistant, 3D replay, "a 3D video to share" and heart rate from the
   watch ([listing, updated 23 Dec 2026](https://iphoneaddict.fr/apps/sports/parafly-paragliding-app-596.html)).
   Raw pulse on an instrument dates from 2012 ([Flymaster HEART-G manual](https://manuals.online/flymaster/accessories/heart-g/user-manual/159m4)).
3. **None of the four boards uses anything only Garud has.** No stress, no body state, no eagle, no judgement. The
   sport-style summary colours the track by climb zone, which removes the one map nobody else can draw.
4. **The body is a footnote in flight and not honest to the product's own rule.** The pulse tile uses fixed thresholds
   (above 115 "working", above 140 "high", `LiveScreen.kt:553-558`), not the pilot's baseline, although
   `Stress.raw()` exists. The ECG line is a fixed shape looped at the pulse rate (`Bento.kt:594-624`), while real
   beat-to-beat intervals arrive in `FlightRecorder.beats`.
5. **The world is flat and borrowed.** Paragliding is the sport of height, and every track in Garud is drawn from
   above on someone else's beige raster. Nothing shows the air, the terrain or the third dimension, although a terrain
   height grid is already on the phone.
6. **The share card is a receipt.** It could carry any logo. It also leads with outcome numbers, the exact thing the
   game layer refuses to reward (the trophy image "shows the trophy and its date, never the flight's numbers",
   `ui/TrophyScreen.kt:144`).
7. **No colour or motion language.** Lift is flat green on the Thermal tile, a red-yellow-green ramp in the assistant,
   green in the time split; stress is blue-violet-red; the track is orange. Red appears for tense, sink and airspace
   although the rule says red is for SOS only. Motion is a 300 ms ring tween and a 400 ms colour fade; nothing moves in
   a way one would recognise as Garud.
8. **The eagle is a sticker.** A mythic bird that sees from above is the name of an app that never shows a view from
   above with any character, and whose trophies are stick glyphs in rings.

## 3. Signature elements catalogue: distinctive assets already built, and under-played

**A. The stress map ("Where you tensed up").** Track coloured point by point by pulse against the pilot's own calm
pulse, with a small altitude correction (`data/Stress.kt`, `ui/StressUi.kt:207-244`). Seen only deep in the debrief.
Desire: it is a picture of the pilot, not of the flight; it answers "where was I scared?", which every pilot asks and
no logbook shows. Nearest things elsewhere are running maps coloured by heart rate
([Garmin Connect, 2020](https://gadgetsandwearables.com/2020/09/17/garmin-colors-pace/),
[Strava StatMaps](https://dcrainmaker.com/2020/10/strava-statmaps-subscribers.html)), not flying, and raw pulse not a
baseline-relative state. Transfer: make it the default colouring of the debrief hero, replay and share image. Risks:
needs a strap; brief notes real flights may come out "mostly blue" (`docs/PROJECT_BRIEF.md:352`); red clashes with the
SOS rule; a public "tense" picture must be the pilot's choice.

**B. Felt versus measured.** After landing the pilot rates stress 1 to 5; the app puts it beside the measured 1 to 5
and keeps the history (`ui/FeelCard.kt:94-103`, `StressUi.kt:63-91`). Today two sentences. Desire: a personal truth
that changes over months (the "self-awareness gap" in the brief). Transfer: a single two-mark visual that becomes the
after-landing ritual and a season line. Risk: low confidence on few flights must stay visible.

**C. The shape of a thermal.** Every thermal is stored drift-corrected: positions, lag-corrected climb per fix, per
circle centre, radius, eight sector climbs, strongest side, core estimate, centring score (`data/Circles.kt:17-75`).
Shown as a list and a step-through. Desire: turns invisible air into an object with a shape; a pilot can keep "my best
thermal of the day". Transfer: one drawing per thermal or per flight for the debrief hero and share image. Risk: 1 Hz
GPS and vario lag; rough core figure must be labelled rough.

**D. Wind you measured yourself.** Wind is fitted from each full circle and logged through the flight as time, speed,
direction (`data/Wind.kt`, `FlightFiles.kt:15`), and the forecast holds wind by pressure level (`data/Weather.kt:8`).
Shown only as one text line. Desire: "what the air really did" against what was forecast. Risk: only exists after
circling.

**E. Good Calls.** A logged no-go with place, reason and a later look-back at the forecast
(`ui/GoodCallScreen.kt:115-245`). Desire: the only reward in the sport for the decision that keeps pilots alive, and a
story the owner can tell on the podcast. Today a form and a counter. Transfer: give it a mark and a shareable image as
strong as a flight's. Risk: must never read as a streak.

**F. The eagle and the name.** Fixed, liked shape (`res/drawable/ic_launcher_foreground.xml`); used only on the icon and
as a small square on share images. Transfer: the glider marker on every map, replay and thermal view; the trophy
emblem; the wordmark's companion on the card. Risk: the owner rejected gradients and lighting effects on the eagle
(`docs/PROJECT_BRIEF.md:187`), so flat shapes only.

**G. Body response to an event.** Collapse-like moments carry lowest g, time until straight again, pulse at the start
and pulse rise over 30 s (`data/Collapses.kt:13-28`); launch pulse 60 s either side of take-off is kept per flight
(`data/Confidence.kt:14-29`). Desire: "how fast did I recover?" is a skill no instrument scores. Risk: beta detection,
always "collapse-like".

**H. Terrain on the phone.** Decoded elevation tiles as float grids for saved areas (`data/Terrain.kt:11-60`), used only
for height above ground, a warning and the goal profile. Transfer: Garud can draw its own ground (relief, contours, a
side or tilted view) with no map provider's look and no tile licence on shared images.

**I. Hold to land.** The flight ends only by holding a button for 1.2 s (`ui/BentoParts.kt`, `LiveScreen.kt:384-385`).
A physical ritual already in place; the moment after it is the natural home for spectacle.

## 4. Inventory of data channels

| Channel | Rate | Reliability | Where |
|---|---|---|---|
| Climb (vario) | barometer at game rate (about 50 Hz), two-stage filter, pushed to state per reading | good with barometer or Bluetooth vario; GPS fallback is coarse | `record/VarioFilter.kt`, `FlightRecorder.onBaro` (`FlightRecorder.kt:222-228`) |
| Position, ground speed, track | GPS 1 Hz (2 s in low power) | good; track null when slow | `RecordingService.kt:306-411`, `LiveState` |
| Altitude (altimeter, GPS, QNH), height over take-off | with each fix | good | `LiveState.altM/gpsAltM/qnhHpa`, `data/Altimeter.kt` |
| Height above ground, terrain ahead | per fix | beta; 30 m grid, saved areas only | `data/Terrain.kt`, `record/SafetyFeed.kt` |
| Pulse | about 1 Hz | needs chest strap; none on imports | `FlightRecorder.onHeartRate`, `Sample.hr` |
| Beat-to-beat intervals | per beat | strap dependent; whole-flight RMSSD only | `FlightRecorder.beats`, `rr.csv`, `data/Stats.kt` |
| Stress index 0 to 1, tensest moments, measured 1 to 5 | computed after the flight; smoothed 15 s | low to medium confidence; not live today, but `Stress.raw()` could run per reading | `data/Stress.kt` |
| G-force | accelerometer 50 Hz with crash detection on (about 5 Hz off); stored as highest and lowest g per second | phone feels the harness; not in `LiveState`, never drawn in flight | `data/Accel.kt`, `accel.csv`, `data/CrashDetector.kt` |
| Wind speed and direction | once per full circle, 90 s window; logged | only after circling; good in steady turns | `data/Wind.kt`, `wind.csv` |
| Airspeed estimate | 30 s window | estimate only (ground speed with wind removed) | `data/Glide.kt` |
| Flight phase and events | per fix | take-off, landing, thermal entered/left (gain, duration, average), glide started, markers | `data/FlightEvents.kt` |
| Thermal assistant | last 90 fixes, redrawn every 2 fixes | core after one full circle | `data/ThermalAssist.kt` |
| Thermal analysis | after flight | centring score estimator still unproven on real flights | `data/Circles.kt` |
| Glide ratio, goal and take-off legs, speed to fly | 30 s windows | polar is a generic EN-B until wing details arrive | `data/Glide.kt`, `data/SpeedToFly.kt` |
| Task, turnpoints, final glide; live XC score | per fix; score every 60 s | tested against known flights | `record/TaskWatch.kt`, `record/XcWatch.kt` |
| Airspace polygons and warnings | on download; checks per fix | beta; OpenAIP | `data/Airspace.kt` |
| Other pilots (tour) | poll every 30 s | needs signal | `record/TourWatch.kt`, `data/Tour.kt` |
| Forecast | hourly: surface wind and gusts, wind by pressure level, CAPE, boundary layer height, low cloud, rain, sun times | model data | `data/Weather.kt` |
| Go or no-go verdict saved with each flight, judged afterwards | per flight | uses frozen limits | `game/Judgement.kt`, `ui/TakeoffVerdict.kt` |
| Readiness (reaction test, resting pulse, variability, sleep from Health Connect) | per morning | needs habit | `data/Readiness.kt`, `data/HealthLink.kt` |
| Self-rating, voice notes and written notes pinned to a time | per flight | pilot-entered | `FlightFiles.kt:18-36` |
| Time split, findings, collapse-like moments, manoeuvres | after flight | findings are "confidence low" | `data/TimeSplit.kt`, `Findings.kt`, `Collapses.kt`, `Manoeuvres.kt` |
| Good Calls, ground log, passport stamps, trophies | per event | rules as data | `game/`, `assets/game/rules.json` |
| Battery, live-tracking state | 5 s tick; send every 15, 30 or 60 s | | `record/BatteryTracker.kt`, `record/LiveFeed.kt` |

## 5. Technical base: what limits and what enables new visuals

- **Platform:** minSdk 26 (Android 8), target 35, Compose BOM 2024.12.01, no Play Services
  (`app/build.gradle.kts`). The test phone is far newer, so effects can assume a modern device if they fall back.
- **Drawing:** everything custom is Compose `Canvas` with lines, arcs, circles and paths. No shader, blur, blend mode
  or render effect anywhere; the only gradients are two legend bars (grep over `ui/`). AGSL `RuntimeShader` needs
  Android 13 ([reference](https://developer.android.com/reference/kotlin/android/graphics/RuntimeShader)), so any
  shader needs a plain fallback below that. Compose at this version has `GraphicsLayer.toImageBitmap`
  ([discussion](https://slack-chats.kotlinlang.org/t/18809650/compose-1-7-0-introduces-remembergraphicslayer-which-looks-l?t=v2)),
  so a composable can be captured as a share image.
- **Map:** osmdroid 6.1.20 in an `AndroidView`, OpenTopoMap raster tiles, flat and north-up, overlays painted with
  `android.graphics.Canvas` in `MarksOverlay.draw`. The style cannot be changed, the credit line must stay visible
  (`FlightMap.kt:48-55`), tiles are CC-BY-SA and larger projects are asked to contact the operators
  ([OSM wiki](https://wiki.openstreetmap.org/wiki/OpenTopoMap)). osmdroid's repository was archived on 20 Nov 2024
  ([OSM wiki](https://wiki.openstreetmap.org/wiki/Osmdroid)). MapLibre Native on Android still lists 3D terrain as not
  supported ([style spec table](https://maplibre.org/maplibre-style-spec/terrain/),
  [roadmap](https://maplibre.org/roadmap/maplibre-native/terrain3d)). So a tilted or 3D view means Garud's own
  projection.
- **Terrain:** Terrarium elevation tiles (AWS open data, no key) at zoom 12, about 30 m a pixel, decoded to
  `FloatArray` grids and cached for a 10 or 20 km radius (`data/Terrain.kt`, `data/TerrainStore.kt`). This is enough
  to draw own relief on a Canvas.
- **Share images:** `renderShareCard()` paints an `ARGB_8888` bitmap with `android.graphics.Canvas`, off the main
  thread, from a pure, unit-tested layout (`data/ShareCard.kt`); PNG to the cache folder, shared through a
  `FileProvider`. Trophy and season images use the same route. There is no video export anywhere.
- **Replay engine:** `ReplayClock` (speeds 1, 10, 30, 60; 33 ms frame cap), `ReplayTrack.at()` interpolating one
  sample, the track projected once per zoom and drawn as two cached paths; `MapMarks.flownTo` switches `pathColors`
  off, which is why the replay cannot show stress today.
- **Live state:** one `StateFlow<LiveState>`; the screen keeps the last 120 fixes for trends and 90 for the assistant.
  Vario changes re-emit state at sensor rate. Stress and g are not in it.
- **Checking visuals:** Paparazzi stills only, added and removed per wave. Nobody on the build side can watch motion;
  only the owner's phone shows it. Whether Paparazzi renders shaders is unknown (guess: not reliably).

## 6. The quickest high-impact places to land a signature idea

1. **`ui/ShareCardRender.kt` (one function).** Highest publicity for the least risk, nothing in the air. `stressPath()`
   (`StressUi.kt:208`) already returns a colour per track point; samples carry altitude, climb and time; the terrain
   grid can supply ground. The trophy, season and a new Good Call image share the route.
2. **The debrief's first screen** (`DebriefScreen.kt:163-178`). Replace the four-number hero with the signature
   picture; today the stress section is a function call that can simply move up.
3. **Replay** (`MarksOverlay.drawReplayTrack`, `ReplayScreen.kt:157-175`). Colour the flown path, add the body to the
   moving marker, and this becomes the source for a future video.
4. **Thermal page hero** (`LiveScreen.kt:455-487`): one `Box` holding `VarioRing`, with a tile colour already animated
   by air state. A glanceable signature can live here, and the same piece can register as a box for custom pages
   (`BoxValue` enum plus `boxText()`), as the mockups proposed.
5. **A live body channel:** add a baseline-relative stress value to `LiveState` from `onHeartRate` using
   `Stress.raw()`, and replace the fixed 115 and 140 thresholds. About ten lines; makes the in-flight body honest.
6. **Before and after the air:** `ui/ArmedCard.kt` (waiting for take-off), `ui/AfterLanding.kt` and `ui/FeelCard.kt`
   (the first minute after landing) and the home `HERO` and `FLIGHT` tiles. Spectacle is allowed here.
7. **`Emblem()` and the map's glider marker** (`TrophyUi.kt:99`, `FlightMap.kt:275-286`): two small functions where
   the eagle can replace a ring glyph and a blue dot everywhere at once.
8. **`web/live/index.html`:** the live viewer is the one Garud surface non-pilots open; it is plain today.

## 7. Whitespace: what Garud has the data for and does not show

- **The body in the public picture.** No share image, replay or summary carries the stress colouring, though it is one
  function call away. In the few rivals checked, heart rate is a stored number at most (Parafly, HEART-G).
- **A live, baseline-relative body state.** Pulse, baseline and the formula exist; the flight screen shows bpm with
  fixed thresholds.
- **Height.** No screen draws the flight in three dimensions or even as a side view against terrain, although
  altitude, the track and a terrain grid are all on the phone.
- **Thermals as objects.** Per-thermal geometry is stored and never drawn as a whole-flight picture.
- **Wind history against forecast.** Measured wind by time (and so by height) and forecast wind by level are both
  present; nothing compares them. Likewise forecast boundary-layer height against the day's highest climb.
- **G and unloading.** Recorded each second, shown only inside the manoeuvre screen; never beside pulse, never in the
  replay.
- **A real heartbeat.** Beat intervals stream in; the screen loops a fixed shape. No rolling variability in flight.
- **Felt versus measured over time.** Stored per flight; shown as a sentence.
- **Voice notes and notes on the track.** Each has a timestamp; none is a pin on the map or a stop in the replay
  (stops come from events and findings, `ReplayScreen.kt:74`).
- **The group.** Tour positions arrive every 30 s; there is no after-flight picture of a group day.
- **A Good Call as a picture.** A decision not to fly has a form and a counter, no image.

Confidence that rivals lack these is medium at best from this lane: only a handful of comparisons were made; lanes 01
to 06 should confirm.

## 8. Constraints and traps

- **The strap problem.** The owner has no chest strap yet and no real flight with pulse has been seen
  (`docs/PROJECT_BRIEF.md:14, 322`). Imported flights have no pulse. A signature that only exists with a strap will be
  empty for most new pilots and in most store pictures, so it needs a form that is still striking from flight data
  alone and richer with the body.
- **Unproven colours.** Stress may read almost all blue with an age-based maximum pulse (`PROJECT_BRIEF.md:352`).
  Tune on real data before building the brand on it.
- **Red.** Tense is red, sink is red-pink, airspace is red; the rule reserves red for SOS.
- **Honesty and regulation.** Stress from pulse is low or medium confidence and "not a health measure"
  (`Stress.kt:38-45`); health claims invite medical-device rules (brief section 5). A shared image must not look like
  a diagnosis, and sample flights' invented pulse must stay labelled.
- **Safety.** A public card built on distance, height and best climb feeds the comparison loop the game concept
  avoids. A live stress display could itself distract or worry; in flight it must be ambient and never a score.
  Showing "I was tense" in public must be opt-in, as the pulse line already is.
- **Borrowed map.** The topo raster's look, licence and credit cannot be designed away, the library is archived, and
  there is no 3D map SDK to lean on. Anything beautiful on a map must be Garud's own drawing.
- **No video path.** Instagram reach favours motion; nothing in the code encodes video. That is a new component.
- **Sun, gloves, battery.** Glow and gradients (the six looks) cost contrast in sunlight; the high-contrast mode must
  still work (`LiveScreen.kt:181`); continuous animation on a screen-on phone for hours costs battery; state already
  re-emits at sensor rate.
- **Data limits.** 1 Hz GPS, vario lag, wind only after a full circle, airspeed only an estimate, generic polar.
- **Taste already tested.** Thin type, the icy look, rule-based palettes and six prettier palettes were turned down;
  the eagle's shape is fixed, with no gradients on it.
- **Motion cannot be reviewed here.** Stills only; a motion signature can be judged only on the owner's phone.

## 9. Sources

Repository (read 27 Dec 2026):
- `docs/research/edge/00-brief.md`; `docs/PROJECT_BRIEF.md` (sections 1, 4, 5, 6, 7, 11); `docs/design/flight-mockup/README.md`
- `docs/design/flight-mockup/Main.dc.html`, `Dial.dc.html`, `CompassMain.dc.html`, `Compass.dc.html`, `Palettes.dc.html`, `SportStyle.dc.html`
- `ui/LiveScreen.kt`, `ui/LiveUi.kt`, `ui/ThermalUi.kt`, `ui/ThermalAssistUi.kt`, `ui/FlightPagesUi.kt`, `ui/FlightMap.kt`,
  `ui/AirspaceMap.kt`, `ui/ReplayScreen.kt`, `ui/ShareCardRender.kt`, `ui/ShareCardScreen.kt`, `ui/StressUi.kt`, `ui/Bento.kt`,
  `ui/BentoParts.kt`, `ui/Theme.kt`, `ui/TrophyUi.kt`, `ui/TrophyScreen.kt`, `ui/PassportScreen.kt`, `ui/GoodCallScreen.kt`,
  `ui/DebriefScreen.kt`, `ui/FeelCard.kt`, `ui/HomeScreen.kt`
- `data/Look.kt`, `data/Model.kt`, `data/FlightFiles.kt`, `data/FlightEvents.kt`, `data/Stress.kt`, `data/Wind.kt`,
  `data/Circles.kt`, `data/ThermalAssist.kt`, `data/Collapses.kt`, `data/Manoeuvres.kt`, `data/Terrain.kt`, `data/Weather.kt`,
  `data/ShareCard.kt`, `data/ReplayClock.kt`, `data/FlightPagesSetup.kt`, `data/Confidence.kt`, `data/Findings.kt`
- `record/FlightRecorder.kt`, `record/RecordingService.kt`, `record/VarioFilter.kt`, `record/TourWatch.kt`,
  `record/LiveFeed.kt`, `record/XcWatch.kt`; `app/build.gradle.kts`; `app/src/main/assets/game/rules.json`

Web (comparisons and technical checks):
- Gaggle thermal assist help: https://gaggle-marketing.pages.dev/help/items/instruments-thermal-assist
- Parafly listing, v1.0.81, updated 23 Dec 2026: https://iphoneaddict.fr/apps/sports/parafly-paragliding-app-596.html
- Flymaster HEART-G manual (2012): https://manuals.online/flymaster/accessories/heart-g/user-manual/159m4
- Garmin colour overlays for pace, heart rate, elevation (2020): https://gadgetsandwearables.com/2020/09/17/garmin-colors-pace/
- Strava StatMaps (2020): https://dcrainmaker.com/2020/10/strava-statmaps-subscribers.html
- RuntimeShader, added in API 33: https://developer.android.com/reference/kotlin/android/graphics/RuntimeShader
- AGSL overview: https://developer.android.com/develop/ui/views/graphics/agsl
- Compose `rememberGraphicsLayer` capture: https://slack-chats.kotlinlang.org/t/18809650/compose-1-7-0-introduces-remembergraphicslayer-which-looks-l?t=v2
- osmdroid archived 20 Nov 2024: https://wiki.openstreetmap.org/wiki/Osmdroid
- OpenTopoMap licence and use: https://wiki.openstreetmap.org/wiki/OpenTopoMap
- MapLibre terrain support table: https://maplibre.org/maplibre-style-spec/terrain/
- MapLibre Native Terrain3D roadmap: https://maplibre.org/roadmap/maplibre-native/terrain3d
- MapLibre Android HillshadeLayer: https://maplibre.org/maplibre-native/android/api/-map-libre%20-native%20-android/org.maplibre.android.style.layers/-hillshade-layer/index.html

Not checked: the app on a phone; rivals' screens beyond the pages above; whether XCTrack shows pulse.
