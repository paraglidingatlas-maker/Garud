# Wave 2: analysis and the air (design note)

Written 24 Dec 2026, chat 5. Implements A1 to A4, I2, I3, I5 and P1 in `docs/ROADMAP.md`. Builds on Wave 0 and
Wave 1 (`docs/specs/wave0.md`, `docs/specs/wave1.md`): settings `data/Settings.kt` (`Prefs`, `polar()`), polar maths
`data/Polar.kt` (`sink`, `speedToFly(mc, airmassSink, headwindKmh)`), router (`ui/Router.kt` + one line per screen in
`ui/Screens.kt`), flight files (`data/FlightFiles.kt`, `FlightStore`), events (`FlightRecorder.events`,
`data/FlightEvents.kt`: TakeOff, Landing, ThermalEntered/Left, GlideStarted), wind (`data/Wind.kt`), speech
(`Speech.say(text, priority, key)`, `record/VoiceFeed.kt`), map (`ui/FlightMap.kt`, osmdroid, OpenTopoMap),
offline map download on the Goal screen, units (`ui/Units.kt`, `LocalUnits`).

Rules for every agent (same as Wave 1): own your new files; touch shared files (`HomeScreen`, `DebriefScreen`,
`LiveScreen`, `FlightMap`, `GoalScreen`, `Screens.kt`, `Router.kt`, `Settings.kt`) only with small, clearly separated
additions. New `Prefs` fields go at the end with defaults. Pure logic in plain Kotlin with JUnit tests. Network and
file work off the main thread. Bento look, light and dark, heavy weights, British spelling, no em-dashes. Rule 5: in
the air only short facts and simple alerts, no coaching. Safety layers (I2, I3) carry a "Beta: do not rely on it"
label wherever they show. Never block a flight because data is missing: say what is missing and carry on.

## Agent A: what the flight was made of (A1, A2)

**A1 Thermal centring replay.** `data/Circles.kt` (pure): split each thermal (ThermalEntered to ThermalLeft, or turning
segments found from heading change when a flight has no events) into full 360 degree turns. Per circle: centre and
radius (least-squares circle fit on positions in a local metric frame, with the wind drift removed using the
flight's wind estimate so circles do not smear downwind), average climb, and climb per sector (8 sectors around the
centre). Likely core: the position, drift-corrected, where climb was strongest, averaged over the thermal's circles
(climb-weighted centroid of the best sector of each circle); also "core offset" per circle = distance from circle
centre to core, and the direction to shift ("Core was 40 m to the NE of your circles"). Screen
`ui/ThermalScreen.kt` (`Screen.Thermal(id, index)`), opened from a new "Thermals" tile on the debrief listing each
thermal (start time, gain, average climb, circles, how well centred): map of the circles, each track segment
coloured by climb (sink red to strong lift green), core marked; step through circles; a small number line of
average climb per circle. Centring score per thermal 0 to 100 from mean core offset relative to radius (estimator replaced, see review fixes 2) (documented,
low confidence note). Tests: invented circles round a known core with a known wind drift recover the core within
10 m; sector climb; a thermal shorter than one turn gives no circles.

**A2 Time split.** `data/TimeSplit.kt` (pure): each second of airtime (take-off to landing) classed as climbing (in a
thermal, events or circling with average climb > 0), gliding (straight, heading change under 60 degrees in 20 s),
or searching (the rest: turning without gain, short turns, S-turns). Debrief tile: a bar in three colours with
minutes and percentages, and the glide ratio and average climb for those parts. Monthly view `ui/StatsScreen.kt`
(`Screen.Stats`), opened from the 30-day panel or logbook on home: per month airtime and the three shares as stacked
bars, the last 12 months, real flights only (samples shown only when there are no real flights, labelled sample).
Results cached per flight in the flight's folder (`split.json`, recomputed if missing or older version). Tests: an
invented flight with known climbing, gliding and searching seconds; monthly grouping across a month boundary.

## Agent B: replay and share (A3, P1)

**A3 Animated replay.** `ui/ReplayScreen.kt` (`Screen.Replay(id)`), opened from a "Replay" button on the debrief.
Map (reuse `FlightMap` pieces) with the full track faint and the flown part bright, the glider marker with heading;
below, altitude, climb and pulse readouts plus a small altitude chart with a moving cursor. Controls: play / pause,
speed 1x, 10x, 30x, 60x (default 30x), a scrub bar (drag to any second), step to next or previous event (take-off,
thermals, landing, findings). Map follows the glider unless dragged. Playback clock in a testable class
(`data/ReplayClock.kt`: position from wall time and speed, clamps at the ends, pause keeps position). Smooth at 60x:
interpolate between samples, draw at most 30 frames a second. Tests: clock maths, sample lookup by time
(binary search), event stepping.

**P1 Share card.** `data/ShareCard.kt` (layout maths, pure where possible) and `ui/ShareCardScreen.kt`
(`Screen.ShareCard(id)`) from a "Share card" button on the debrief. Renders a 1080 x 1350 (Instagram portrait) and a
1080 x 1920 (story) image with Android Canvas: the track drawn to scale on a plain background (no map tiles, so no
licence issue), take-off and landing marks, big airtime, distance, max altitude, best climb, date and site name
(nearest saved place, else take-off coordinates rounded), optional pulse line ("Average pulse 112") switch, Garud
mark and the eagle icon small. Bento colours, light or dark following the app. Preview on screen, then share through
the share sheet (FileProvider, PNG in cache). Second button "Share IGC for XContest": checks the IGC first with
`data/IgcCheck.kt` (pure: A record, HFDTE date, at least one B record, B records in time order, valid lat/lon format,
no gaps over 60 s flagged as a warning) and says plainly "XContest has no upload from apps: save this file and
upload it at xcontest.org". Tests: IGC check on a good file and on broken ones; track scaling keeps aspect ratio and
fits the box.

## Agent C: safety layers (I2, I3)

**I2 Airspace (beta).** `data/Airspace.kt` (pure: model, parsing, geometry), `data/AirspaceStore.kt` (download and
cache). Source: OpenAIP core API `https://api.core.openaip.net/api/airspaces`, header `x-openaip-api-key`, key from
`BuildConfig.OPENAIP_API_KEY`, or a key typed in Settings (new field `openAipKey` at the end of `Prefs`; the typed key
wins when set). Query by position and radius (`pos=lat,lon&dist=metres`, paged, `limit` up to 1000), area 60 km
around the goal or the current position. Cache as JSON in `files/airspace/` with download date; offline copy used
when there is no signal; older than 28 days shown as "Airspace data is N days old". Download: a "Save airspace for
this area" button next to "Save map for this area" on the Goal screen, plus an automatic refresh when the app opens
with signal and the cache for the current area is older than 7 days. Model: name, type, ICAO class, polygon,
lower and upper limit with unit (metres, feet, flight level) and reference (GND, MSL, STD). Heights: MSL as given; FL
as pressure altitude (FL x 100 ft, standard atmosphere; compare with GPS altitude and say so); GND limits use terrain
height from I3 when available, else treated as unknown and the warning says "base above ground". Geometry in a local
metric frame: inside test, horizontal distance to the boundary, vertical margin to floor and ceiling. Warnings while
recording: an airspace counts when horizontal distance < 2 km (or inside) and the pilot's altitude is within 300 m of
its band or inside it. Spoken (EVENT priority, through `record/VoiceFeed.kt` or the same `Speech.say` path, spoken
even if routine voice is off but not when the sound switch is muted) once per airspace per approach: "Airspace
ahead: Gardermoen TMA, 1.5 kilometres, base 1500"; "Inside airspace: ..." at most every 60 s while inside. Live screen:
a small banner in the status-row slot (as the reminder banner does, never moving the vario). Map: airspace polygons
drawn on the flight map and ground map (outline coloured by type: restricted/danger/prohibited red, CTR/TMA blue,
others grey), tap for name and limits. Settings: "Airspace warnings" on/off (default on when a key exists) and a switch
"Include class E, F and G" (default off). Types warned on: CTR, TMA, CTA, restricted, danger, prohibited, TMZ, RMZ;
others drawn on the map only. Beta label on the map legend, the Goal
screen button and the banner the first time. Tests: parse a saved OpenAIP sample (put a small real response in
test resources), point-in-polygon, distance to edge, FL conversion, warning rules with a fake track entering a
polygon, once-per-approach.

**I3 Terrain clearance (beta).** `data/Terrain.kt` (pure decoding and lookup), `data/TerrainStore.kt` (download and
cache). Source: Terrarium elevation tiles (AWS open data, `https://s3.amazonaws.com/elevation-tiles-prod/terrarium/
{z}/{x}/{y}.png`, free, no key; height = R*256 + G + B/256 - 32768 metres). Zoom 12 (about 30 m per pixel at the
equator, finer at higher latitude). Downloaded with the "Save map for this area" button (same 10 km radius; widen to
20 km for terrain if the tile count stays under 200) and cached in `files/terrain/`; tiles fetched lazily around the
pilot when there is signal. Bilinear lookup. Height above ground = GPS altitude minus terrain height (minus a 10 m
margin for GPS error, documented). Live: an "AGL" readout on the Thermal and Glide pages (dash when no tile), and a
warning when below 150 m above ground and the terrain ahead (along the ground track, sampled every 50 m for the next
30 s at current ground speed) rises to within 100 m of the projected altitude: banner and spoken "Terrain close"
(EVENT, at most every 30 s). Not during the first 2 minutes after take-off nor within the last 2 minutes before a
detected landing approach (avoid nagging on launch and landing). Glide page: the side view gets the terrain profile
along the line to the goal when tiles exist. Tests: Terrarium decode on a tiny generated PNG (use raw RGB arrays to
keep tests on the JVM), bilinear lookup, tile maths (lat/lon to tile and pixel), warning rules with a fake ridge.

## Agent D: speed and weather (A4, I5)

**A4 Speed-to-fly.** Uses `Polar.speedToFly(mc, airmassSink, headwindKmh)`. Live, on the Glide page: "Fly N km/h"
(airspeed) with the MacCready setting (default: 0 for best glide; the pilot can pick 0, 0.5, 1, 1.5, 2 m/s on the
Glide page and in Settings, new field `mcSetting` at the end of `Prefs`, or "Auto" = the average climb of the last
thermal, rounded to 0.5), using the air-mass sink estimated as netto = measured vario minus the polar sink at the
estimated airspeed (airspeed from ground speed and the wind estimate; 20 s average), and the headwind component
along the track. Show "faster" / "slower" / "on speed" against the estimated airspeed (band 3 km/h). No sound, no
voice (rule 5). Debrief tile "Speed to fly": share of glide time within 5 km/h of the speed-to-fly for MC 0 and for
the average climb of the flight, and the estimated height that faster or slower gliding cost (sum over glides of
the difference between actual and ideal sink, clearly labelled estimate, generic polar noted when the wing is
generic). `data/SpeedToFly.kt` (pure). Tests: speed-to-fly rises with MC and with sink, falls with tailwind (check
against hand-computed values for the generic polar), netto estimate, share-of-time maths.

**I5 Weather.** `data/Weather.kt` (pure parsing and derived values), `data/WeatherStore.kt` (fetch and cache). Source:
Open-Meteo forecast API (free, no key), for the goal or the current position (else the last take-off): hourly
`wind_speed_10m, wind_direction_10m, wind_gusts_10m`, winds at 925, 850 and 700 hPa
(`wind_speed_925hPa` etc. and `geopotential_height_925hPa` etc. to give heights), `temperature_2m, dew_point_2m,
cape, boundary_layer_height, cloud_cover_low, precipitation_probability, precipitation`, plus daily sunrise/sunset;
`timezone=auto`, 3 days. Derived: cloud base (m above ground) = 125 x (temperature - dew point), as MSL add site
elevation; thermal strength guess from boundary layer height and CAPE (weak / moderate / strong, documented as a
rough guess); flyable hint per hour: wind 10 m under 20 km/h, gusts under 25, rain probability under 30% (labels only:
"Looks flyable" / "Windy" / "Gusty" / "Rain likely"; never "safe"). Home: the existing wind and thermal-window tiles
show real data when demo mode is off (now: wind and gusts, best hours today), and open `ui/WeatherScreen.kt`
(`Screen.Weather`): hour by hour for today and the next two days, wind by height (10 m, ~800 m, ~1500 m, ~3000 m),
cloud base, thermal guess, rain; the place name and "Updated 07:40". Goal screen: a short weather line for the goal.
Cache in `files/weather/` (last download per place); offline shows the last one with its age; older than 24 h marked
stale. Refresh when opened with signal and older than 1 h. Source credit "Weather data by Open-Meteo.com" (CC BY 4.0)
on the weather screen. Tests: parse a saved Open-Meteo response from test resources, cloud base, flyable labels,
height levels mapping, stale age.

## Gates

Each agent: unit tests, `gradle -q testDebugUnitTest assembleDebug lintDebug` clean, Paparazzi screenshots (light and
dark) of each new or changed screen copied to the scratchpad folder the lead names, then Paparazzi removed. Then a
cold review agent over the merged wave; must-fix items fixed before the build goes to the owner.

## Owner checklist for the Wave 2 build

Debrief of a sample flight: Thermals tile (open one, step through circles, core marked), time split bar, Speed to fly
tile, Replay (play at 30x, scrub, next event), Share card (both sizes, share to Instagram or yourself), Share IGC.
Home: Stats from the 30-day panel; weather tiles and the weather screen (real data when demo mode is off). Goal screen:
"Save map for this area" also saves terrain and airspace; airspace drawn on the map (try a goal near Oslo Gardermoen).
Simulated flight: Glide page shows "Fly N km/h" and AGL. Real ground test near an airport: airspace banner and voice
when walking or driving towards a boundary only if recording (start a flight, it will not detect take-off on the
ground, so it is a check of the banner only).

## Decisions made while building (24 Dec 2026)

### Agent B (A3, P1), branch wave2-b
- Replay starts paused at take-off (first fix when the flight has no events), 30x. Stops: take-off, each thermal entry ("Thermal N"), landing, the debrief findings; stops within 5 s merged. "Previous" within 3 s of a stop goes one further back. Step buttons are labelled with the stop they go to.
- Map: `FlightMap` left untouched. The track is thinned to about 1 500 points and coloured per point (bright orange flown, opaque pale orange to come) through `pathColors`; heading from the positions 2 s either side. A "Follow" chip appears once the map is dragged. Chart and scrub bar both take tap and drag.
- Clock reads `System.nanoTime`; the frame loop redraws at most every 33 ms. Pulse is the last fix's (not interpolated); position, altitude and climb are interpolated.
- Share card: header (eagle in an orange square, "Garud", date), site name, track tile with take-off triangle, landing ring, legend and a round scale bar in the pilot's distance unit, dark airtime tile, three stat tiles, optional pulse line. Story keeps 200 px clear top and bottom for Instagram's buttons. Sample flights say "Sample flight" by the date.
- Site name: nearest saved place within 10 km of take-off, else take-off rounded to two decimals (about 1 km). Pulse line off by default; the switch shows only when the flight has pulse. Airtime as on the debrief (whole recording).
- Files shared from `cache/share/` through the existing FileProvider (`cache-path` added to `file_paths.xml`). The IGC check runs on the saved `flight.igc` (written on the fly if missing); problems still allow "Share it anyway". The card notes the missing G record (not validated on XContest).

### Agent C (I2, I3), branch wave2-c
- OpenAIP from the build box: `pos=`/`bbox=` queries get a Cloudflare 403 web page (plain list and `country=` queries work). The app tries `pos=lat,lon&dist=60000` first; on any failure other than the API's own JSON 401/403 it falls back to `country=XX` (phone geocoder) and keeps only airspaces within 60 km. Downloads are always cut to the area client-side, max 8 pages of 1000. Test resource `openaip_oslo_sample.json` is 8 real items from the `country=NO` response (no key in it). To check on the phone: that the `pos` query works there.
- Warned types: CTR, TMA, CTA in classes A to D (E to G with the switch); restricted, danger, prohibited, RMZ and TMZ in any class (Oslo RMZ/TMZ is class G and still needs a radio/transponder). Activation times, NOTAMs and "by NOTAM" areas are ignored: always treated as active (conservative). FIR, UIR, ACC and FIS sectors are not drawn.
- Approach rule: counts under 2 km (or over/under it) and within 300 m of the band; one warning per approach, re-armed beyond 2.5 km or more than 400 m above/below. "Inside airspace" at entry, then every 60 s. Words: "Airspace ahead/above/below/here: NAME, 1.5 kilometres, base 1500 | top 2000 | at your height | from ground". Heights spoken in the pilot's unit (10 m / 100 ft), flight levels as "flight level 95", above-ground limits as "300 above ground".
- Unknown GND limit (no terrain) counts as inside the band (warns), words say "above ground". GND 0 floors are always below the pilot.
- GPS altitude is ellipsoidal: on Android 14+ it is turned into height above sea level with Android's `AltitudeConverter` (geoid, about +40 m in Oslo) before comparing with terrain and airspace; older phones compare uncorrected. The 10 m GPS margin is taken off AGL.
- Voice: safety lines use `Speech.say` keys starting `safety.`; spoken with routine voice off, never when muted, only after take-off. Banners (orange for warnings, sky for notes, "BETA" chip on the first of each recording) show while recording, also on the ground, and take the status-row slot before reminders. Once per recording a note if no airspace is saved for the area or it is over 28 days old.
- Terrain: AWS Terrarium host reachable. "Terrain close" needs AGL < 150 m, a track, and ground ahead higher than under the pilot (+10 m) with clearance < 100 m; projected altitude uses sink only (climb never hides a ridge). "Landing approach" (no warning) = within 1 km of the goal and under 300 m AGL. Quiet before take-off, 2 min after it, after landing. Very slow ground speed (< 1.7 m/s) has no look-ahead points, so no warning.
- Terrain saved with "Save map for this area" at 20 km (always under 200 tiles up to high latitudes); 3 km around the pilot fetched lazily in flight with signal (retry after 2 min). Memory cache 24 tiles.
- "Save map for this area" also saves terrain and (with a key) airspace; a separate "Save airspace for this area" tile (BETA) shows the copy's age. Automatic refresh on app open when the area's copy is missing or 7+ days old, around the goal or last known position.
- New Prefs at the end: `openAipKey` (typed key wins), `airspaceWarn` (on; effective only with a key), `airspaceEfg` (off), `terrainWarn` (on, extra: lets the pilot silence terrain while AGL still shows).
- Map: tap an airspace for name, type, class and limits (up to three); legend with "Airspace beta: do not rely on it" bottom left on both maps.
### Agent D (A4, I5), branch wave2-d
- Speed to fly: `data/SpeedToFly.kt` (`StfMaths`, `StfNow`, `StfFlight`, `StfVerdict`). Live values from the last 20 fixes; airspeed per fix = |ground velocity − wind| (ground speed when no wind yet); netto = 20 s climb + polar sink at that airspeed; headwind = wind against the ground track.
- Glide page: a full-width "Speed to fly · airspeed" tile under the climb and ground-speed tiles: "Fly N" in the speed unit, a Faster / Slower / On speed chip (band 3 km/h) and the MC chip. Tapping the tile steps MC 0, 0.5, 1, 1.5, 2, Auto. Shows "Circling" while the detector says climbing, "Fly straight" with too few moving fixes. No sound, no voice.
- `Prefs.mcSetting` (key `set.mc`, text): 0 to 2 or −1 for Auto; anything else reads as 0. Auto = last thermal's average climb (ThermalLeft event this flight) rounded to 0.5, 0 to 3, and 0 before the first thermal. Also a Choice in Settings under the polar.
- Debrief "Speed to fly" tile: straight-glide seconds = airborne, outside thermal events, turn under 60° over the 20 s around the fix, ground speed over 3 m/s; at least 30 such seconds or the tile says there is not enough. Shares within 5 km/h for MC 0 and for the flight's average climb (duration-weighted over thermals of 30 s or more). Height cost is measured against the MC 0 speed only (the best-glide speed for the air at that moment), per second: actual sink − ideal sink × (actual ground speed / ideal ground speed), never negative. Polar: the wing saved with the flight, else the current one; generic polar and "no wind measured" are noted on the tile. Wind: the flight's saved wind points; when it has none (older flights, samples), the wind is worked out again from its circles with `WindEstimator`; glide seconds before the first estimate use the first one.
- Weather: `data/Weather.kt` (pure) and `data/WeatherStore.kt`. Open-Meteo variable names as in the spec work as written; we also pass `wind_speed_unit=kmh`. Levels 925, 850, 700 hPa shown at their geopotential height (above sea level); levels less than 100 m above the ground are dropped (Kerio's 925 hPa is under the ground). Columns on the weather screen: 10 m, then the level nearest 800, 1500 and 3000 m (within 700 m, else a dash).
- Ground heights: cloud base above sea level = the forecast's own ground height (`elevation` in the response, which the 2 m temperature and dew point are for) + 125 x spread, not the goal's height (a launch 1300 m above the valley floor would otherwise add 1300 m). Wind levels are hidden when under the place's own height (goal, GPS or take-off height) + 100 m, else under the forecast's ground height; height columns with no level on that day are left out.
- Thermal guess: boundary layer < 500 m none, < 1200 weak, < 2200 moderate, else strong; CAPE ≥ 300 J/kg lifts one step; none outside sunrise hour to sunset hour. Flyable label order: rain (≥ 30%), windy (10 m ≥ 20 km/h), gusty (≥ 25 km/h), else "Looks flyable". Best window = longest run of daylight hours that look flyable with at least weak thermals.
- Place: goal, else last known phone position ("Near <saved place>" within 3 km, else "Where you are"), else the last real take-off. Cache file per place in `files/weather/<lat 2 dp>_<lon 2 dp>.json` (raw response + download time). Refresh when shown and older than 1 h; failed download keeps the cached copy with "No signal: showing the last forecast". Stale after 24 h (shown on the screen, tiles and goal line).
- Home: Wind and Thermal window tiles show the real forecast when demo mode is off (samples stay in demo mode); tapping either opens `Screen.Weather` in both modes; the weather screen always shows the real forecast.
- Goal screen: one line under the goal's coordinates: wind now, gusts, label, best window.
### Agent A (A1, A2), branch wave2-a
- Thermals: ThermalEntered to ThermalLeft (or Landing); without thermal events, turning runs (heading change over 120° in the 20 s around a fix, gaps up to 8 s joined, at least 25 s and 300° one way) with height gain. Same ranges feed the time split.
- Drift: wind from the flight's wind log (nearest point in time), else `WindEstimator` run over the flight's circling (sample flights have no wind log), else none. Drifting frame anchored at the thermal's first fix.
- A turn closes at 360° of heading change in the drifting frame; turns under 8 fixes or with a fitted radius outside 5 to 400 m are dropped. Climb per fix is the recorded vario, shifted back by the vario lag (review fixes 2); gain uses barometric height when present, else GPS.
- Core (replaced in review fixes 2, below): per circle a least squares fit climb(θ) = m + A cos(θ − φ); score = 100 × (1 − mean A / max(mean m, 0.5)), clamped 0 to 100; words: 75+ "Well centred", 50+ "Fairly centred", else "Off the core".
- Thermal screen: a drawn plan view (metres, north arrow, scale bar) for the circles, because map tiles stop at zoom 17 and cannot show a 30 m circle; the osmdroid map below shows the ground track coloured by climb with the core (as a "Core" place) where it was half-way through the picked circle. Plus a sector rose and the climb-per-circle bars (tap to pick a circle).
- Debrief: "Time split" and "Thermals" tiles sit after the findings, before the altitude chart (`FlightMadeOfSection` in `ui/ThermalUi.kt`); the thermals list shows 6 with "Show all N".
- Time split: gliding = heading change under 60° (total, either way) in the 20 s around the fix; gaps between fixes count at most 5 s; airtime from the first TakeOff to the last Landing, else the whole recording. Cache `split.json` (version 1) written atomically; the monthly view reads only caches and loads a flight only when its cache is missing.
- Stats: opened from the 30-day tile on home and a new "Monthly stats" button under "Check readiness". Calendar months in the phone's time zone; empty months shown as flat bars. Sample flights only when there are no real flights in the last ~13 months, with a "Sample" badge.
- Sample flights: since review fixes 2 their lift is a core the pilot works into (see below).

### Review fixes 2 (24 Dec 2026)
- Centring estimator replaced (`data/Circles.kt`). The old per-circle "core" was the centroid of fixes in the best sector, which lie on the circle, so the offset was about 0.95 × radius whatever the pilot did. Now each circle fits climb(θ) = m + A cos(θ − φ) by least squares over each fix's bearing θ from the fitted centre (drift-corrected frame; the closing fix left out so no bearing counts twice). φ is the stronger side ("Lift was stronger to the NE, roughly 15 m off your circles"); A is the swing.
- Score per thermal = 100 × (1 − mean A / max(mean m, 0.5)), clamped 0 to 100. On the core the climb is the same all round (A near 0, score near 100).
- Rough core offset per circle = R × A / max(m, 0.5), at most R: it assumes climb falls by about the mean climb across one radius (gradient ≈ m / R). Shown as "Off the core, roughly". The "Likely core (rough)" mark = each circle's centre moved towards φ by that offset, averaged over circles, in the drifting frame (so drift-corrected); the map's "Core" place is the same point.
- Thermal text: score 85+ or mean offset under 5 m: "Climb was about even all round your circles."; strong side wandering between circles (amp-weighted direction resultant under 0.4): "The stronger side moved round from circle to circle."; else the NE/roughly line. The sector rose outlines the wedge holding φ.
- Vario lag taken out before climb is put on bearings: the vario reading at t + lag goes to the fix at t, linearly between fixes. Lag from the flight's source: fixes with a barometric height 1.6 s (`VarioFilter` 0.4 s + 1.2 s, RecordingService), without 4.5 s (the recorder's GPS vario, 1.5 s + 3.0 s). Every saved flight says which (the barometric height is null without a barometer), so no "unknown" case remains and the 2 s fallback was not needed. The plan view's climb colours use the shifted climb too.
- Sample and live simulated flights (`DemoFlights.Generator`, also used by `record/DemoFlight.kt`): lift in a thermal is now −0.5 + W × exp(−d² / (2 × 30²)) with d the glider's distance from a core fixed in the air (so it drifts with the wind), W set so a centred 34 m circle climbs about climbTarget + 0.3. The pilot starts circling 40 m off the core (random side, from a separate random stream so everything else in the flight draws the same numbers) and turns up to 70 % less while heading towards the core, which halves the gap about every circle. Same durations, wind, pulse, events; all existing tests pass unchanged. Scores now: long thermals (9 to 23 circles) 55 to 75, short ones (2 to 5 circles, mostly flown off the core) 10 to 50; per flight, seeds 11 / 23 / 37 median about 42 / 42 / 42.
- Stored sample flights are files written on first run and are not regenerated: old ones keep the old lift (and score about 0 to 15) until the owner uses Settings, "Remove sample flights" and then adds them again. No automatic migration (it would touch the logbook without being asked).
- Replay map drawing (`ui/FlightMap.kt`, `MapMarks.flownTo`, used by `ui/ReplayScreen.kt` in place of per-point colours): the track is projected once per track and zoom, relative to its first point (a pure shift while the zoom is unchanged), into a whole-track path; the flown path is rebuilt from those floats only when the cut moves. Each frame draws three paths after one translate, with no per-point allocation. The per-point coloured track used elsewhere no longer allocates a GeoPoint and array per point.

- Sample flights score low on centring (about 0 to 15): their invented lift is stronger on one side of every circle, which is what the score is meant to catch.

### Review fixes 1 (24 Dec 2026), branch wave2-fix1
- Glide page with a goal: the speed-to-fly tile is gone; "Fly N km/h", the Faster / Slower chip and the MC chip sit in the hero's header (tap still steps MC), the ratio carries a small "glide · last 30 s". The take-off tile folds into the goal tile as one line ("Take-off 3.0 km · Within glide · +120 m"). Ratio size, goal horizon and side view shrink to the room left, so nothing clips on a 360 x 740 dp phone (checked with Paparazzi at 360 x 740 and 412 x 891, light and dark, with and without goal and banner). Without a goal the page is as before. On the Glide page AGL moved to the climb tile's third line (it squeezed the label on small phones); the "Now" climb line went.
- Airspace in flight keeps its own copy (`AirspaceSession` in `data/Airspace.kt`), filled from what `AirspaceStore.loadNear(..., publish = false)` returns; the shared `near` flow (maps, goal screen, app-open refresh) no longer changes what the flight warns about. The live Map page draws the flight's copy (`SafetyFeed.airspaces`), else the shared one. Read again after 20 km, and every 2 min while outside every saved area. "Outside saved airspace area" (banner, and voice once flying) once each time the pilot leaves the saved areas (5 km inside the edge), re-armed on coming back. The "No airspace saved" note stays for the start.
- Take-off resets the airspace approaches, so ground-test banners do not use up the spoken warning.
- "Terrain close" is also quiet under 40 m above ground, and under 300 m above ground within 1 km of the goal, any saved place or the take-off point (`TerrainWarner.landingApproach`).
- Android below 14 (no `AltitudeConverter`): AGL reads "AGL ~" and Settings says it is uncorrected. The goal-horizon terrain uses the goal's height turned to sea level with the geoid; without the geoid the ground at the goal is the base (`Terrain.aboveGoal`), never a raw GPS height against sea-level terrain.
- Beta marks: AGL readouts carry a small "beta"; the goal-horizon terrain says "terrain beta"; the first warning banner of a recording carries the BETA tag as well as the first note.
- Live Map page: the airspace legend starts as a small "Airspace BETA" chip that opens on tap (`LocalCompactAirspaceLegend`); a tapped airspace shows in full. Other maps unchanged.
- Auto MC: the last thermal's average climb is kept in `LiveState.lastThermalClimb` by `FlightRecorder` (from ThermalLeft), not collected by the live screen.
