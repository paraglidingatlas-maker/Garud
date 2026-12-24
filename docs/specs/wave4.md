# Wave 4: cross-country and the Atlas (design note)

Written 24 Dec 2026, chat 7. Implements I4 (tasks and turnpoints, final glide, live cross-country score) and P3 (site
guide) in `docs/ROADMAP.md`. D3 uses its default: Kerio Valley and the tour destinations on paraglidingatlas.com,
linked to podcast episodes, offline. Builds on Waves 0 to 3 (see `docs/specs/wave2.md` and `wave3.md` for the shared
pieces: `Prefs` in `data/Settings.kt`, router `ui/Router.kt` + `ui/Screens.kt`, `FlightRecorder.state` / `.events`,
`Speech.say` and the start/stop list in `Speech.start/stop`, `data/Glide.kt` (`Glide.leg`, `groundSpeedAlong`),
`data/SpeedToFly.kt` and `data/Polar.kt`, `data/Places.kt` (`Place`, `Places`, `Coords`), `ui/FlightMap.kt` osmdroid
pieces and the offline "Save map for this area" download on the Goal screen, `data/FlightFiles.kt`).

Rules for every agent (same as Waves 1 to 3): own your new files; touch shared files (`HomeScreen`, `DebriefScreen`,
`LiveScreen`, `GoalScreen`, `SettingsScreen`, `StatsScreen`, `Screens.kt`, `Router.kt`, `Settings.kt`, `Speech.kt`,
`FlightFiles.kt`, `app/build.gradle.kts`, `AndroidManifest.xml`) only with small, clearly separated additions marked
`// Wave 4, I4-score` (or I4-task, P3). New `Prefs` fields go at the end with defaults. Pure logic in plain Kotlin with
JUnit tests. Heavy maths and file work off the main thread, never in composition. Bento look, light and dark, heavy
weights, orange actions, British spelling, no em-dashes. Rule 5: in the air only short facts and simple alerts (no
tactics). Never slow the recorder: scoring and task work run on their own coroutine and read snapshots.

## Agent A: cross-country score (I4-score)

**Rules.** XContest World rules, kept as constants in one place (`XcRules`) so a league can be added later:

| Type | Points per km | Shape |
|---|---|---|
| Free flight | 1.0 | start, up to 3 turnpoints, finish (5 points of the track, in time order) |
| Flat triangle | 1.2 | 3 turnpoints, closed: gap between start and finish of at most 20% of the triangle's perimeter |
| FAI triangle | 1.4 | as flat, and the shortest side at least 28% of the perimeter |

Triangle score = (perimeter minus closing gap) times the factor. The best of the three is the flight's score. Distances
on the WGS84 ellipsoid would differ from haversine by up to 0.5%; use the same formula XContest uses for its
optimiser display (Vincenty or the FAI sphere, R = 6371 km): pick the FAI sphere and say so in the code. The app always
says "Estimated. XContest decides the official score."

**Optimiser** (`data/XcScore.kt`, pure):

```kotlin
enum class XcType { FREE, FLAT, FAI }
data class XcPoint(val t: Long, val lat: Double, val lon: Double)
data class XcResult(
    val type: XcType, val km: Double, val points: Double,
    val turnpoints: List<XcPoint>,     // the chosen track points, in time order (free: up to 5; triangles: 3)
    val start: XcPoint?, val finish: XcPoint?, // triangles: the closing pair
    val closingKm: Double?             // triangles only
)
data class XcScore(val best: XcResult?, val free: XcResult?, val flat: XcResult?, val fai: XcResult?)
object XcScorer { fun score(track: List<XcPoint>, budget: Budget = Budget.DEBRIEF): XcScore }
```

- Thin the track first (drop points within 50 m of the last kept; keep time order). Free flight: exact dynamic
  programme over the thinned track (O(n² × 4)). Triangles: coarse search on at most 200 points, then refine each of
  the best 10 candidates at full resolution in a window around each turnpoint; closing pair found by a sweep over
  start/finish pairs for the chosen turnpoints (earliest start before TP1, latest finish after TP3, gap at most the
  limit). `Budget.LIVE` caps the work at about 150 ms on a phone (smaller coarse grid); `Budget.DEBRIEF` up to 2 s.
- **Tested against known flights:** (1) brute force on small tracks (up to 40 points) equals the optimiser exactly;
  (2) synthetic flights with a known answer (an exact FAI triangle with a 1 km gap, a flat triangle that fails 28%, an
  out-and-return, a straight line, a zigzag); (3) a reference check: generate IGC files of the synthetic flights and
  of the three demo flights (`DemoFlights`), score them once with the open-source `igc-xc-score` (npm, run with node in
  the box, `xcontest` rules) and keep its numbers in the tests; Garud must agree within 0.5% of distance and choose
  the same type. Note in the test file how the reference numbers were made. Do not add igc-xc-score to the app.
- `data/IgcRead.kt` (pure): reads B records from an IGC file into `Sample`s (time, lat, lon, GPS and pressure
  altitude), tolerant of other record types and a day rollover past midnight UTC. Used by the tests and later for
  importing flights. Tests with a written-then-read round trip through `Igc.write`.

**Live score in the air:** `record/XcWatch.kt`, started and stopped in `Speech.start/stop` (one line each). After
TakeOff, every 60 s, on `Dispatchers.Default`, scores a snapshot of the track with `Budget.LIVE` and publishes
`XcWatch.live: StateFlow<XcLive?>` (best type, km, points, and for an open triangle: "close within N km to make it a
FAI triangle of X km", i.e. distance from the current position to the nearest point that would close the best
triangle candidate). Map page (`ui/LiveScreen.kt`, `MapPage`): one chip "XC 23.4 km free" / "FAI 31.2 km, close 2.1 km"
next to the existing chips; it may also draw the best triangle faintly on the map. Voice: optional line in the timed
announcements ("Score 23 kilometres") behind a new `Prefs.sayScore` (default false), added in the voice section of
Settings.

**Debrief:** a "Cross-country" tile in `DebriefScreen` (computed on IO/Default when the debrief opens, cached in the
flight folder as `xc.json`, recomputed if `XcRules.VERSION` changes): best score big, the three types small, the route
drawn on a small osmdroid map (turnpoints numbered, closing gap dashed), "Estimated. XContest decides the official
score.", and a button "Upload to XContest" that shares the IGC (existing share) and opens
`https://www.xcontest.org/world/en/flights/add/` in the browser. **Stats:** `StatsScreen` gains "Season score" (best
6 flights of the last 12 months, XContest-style, sum of points) and "Best flight" lines. Sample flights are scored but
marked "sample" and left out of the season.

## Agent B: tasks, turnpoints and final glide (I4-task)

**Model** (`data/Task.kt`, pure + store):

```kotlin
enum class TpKind { TAKEOFF, SSS, TURN, ESS, GOAL }
enum class StartDir { EXIT, ENTER }
enum class GoalKind { CYLINDER, LINE }
data class Turnpoint(val place: Place, val radiusM: Double, val kind: TpKind)
data class FlightTask(
    val name: String, val points: List<Turnpoint>,
    val startDir: StartDir = StartDir.EXIT, val startGatesUtc: List<String> = emptyList(), // "12:00"
    val goal: GoalKind = GoalKind.CYLINDER, val deadlineUtc: String? = null
)
```

- `TaskStore`: the active task (one at a time) and saved tasks in `SharedPreferences` JSON, like `Places`.
- **Optimised route** (`TaskGeo`): shortest path touching each cylinder in order (iterative: each touch point moved to
  the point on its circle that minimises the path through its neighbours, repeat to 1 m); goal line treated as its
  centre point for distance. Tests: a straight line through three cylinders, a dog-leg, nested cylinders, a known
  competition task whose optimised length is published (pick one public task with its published optimised distance;
  within 0.3%).
- **Progress** (`TaskProgress`, pure, fed fixes): tags a turnpoint when a fix is inside its cylinder (or, for SSS
  EXIT, the first exit after the gate time); start gates; ESS; goal cylinder or a crossing of the goal line
  (perpendicular to the last leg, length 2 × radius). Survives a fix gap (a jump from outside to past the cylinder
  counts only if the straight segment between the two fixes crosses it). Outputs next turnpoint, distance to its edge,
  bearing, distance left along the optimised route, tagged times, made goal. Tests on synthetic tracks: tags in
  order, a missed turnpoint is not skipped, early start before the gate does not count, exit vs enter start, line
  crossing.
- **Final glide** (`FinalGlide`, pure): from the current position and height over the rest of the optimised route to
  the goal (goal height from its `Place`, plus a safety margin `Prefs.finalGlideMarginM`, default 200 m): per leg the
  ground speed with the wind (`Glide.groundSpeedAlong`) at the MacCready speed from the polar (`SpeedToFly`, using
  `Prefs.mcSetting`), sink from the polar at that speed; result: arrival height above goal plus margin, glide ratio
  needed, glide ratio expected, time to goal, and Reach (reuse `Glide.Reach`). Without a task, the same maths serves the
  single goal (keep the Glide page's goal horizon as it is). Tests: still air equals the polar glide; head and tail
  wind; two legs with different wind angles; margin applied.
- **Import:** XCTrack task files (`.xctsk`, the open XCTrack task format v1 JSON) and the `XCTSK:` QR code text (v1
  JSON and v2 with polyline-encoded points); SeeYou `.cup` waypoint files (name, code, lat, lon, elevation) into saved
  places. Files picked with the system file picker (`ACTION_OPEN_DOCUMENT`, no storage permission). QR scanning with
  `com.journeyapps:zxing-android-embedded:4.3.0` (Apache 2.0, no Play Services; camera permission asked only when
  scanning). Tests: parse a sample `.xctsk` v1, a v2 QR string, a `.cup` file with quoted names and minutes format.
- **Screens:** `ui/TaskScreen.kt` (`Screen.Task`), opened from a "Task" button on the Goal screen and a "Task" tile
  on home (only shows the tile when a task is active or in the tile picker): list of turnpoints (kind, name, radius),
  add from saved places, map pick, or import; reorder; start type and gates; goal type; total distance and optimised
  distance; "Make active" / "Clear". Map preview with cylinders drawn (osmdroid `Polygon` circles) and the optimised
  line. "Save map for this task" downloads tiles around the route (reuse the Goal screen's downloader).
- **In the air:** when a task is active, the in-flight pager gets a **Task** page between Glide and Map (tabs:
  Thermal, Glide, Task, Map; three tabs as now when no task): next turnpoint name and kind, distance to its edge,
  turn arrow as on the goal tile, "TP 2 of 5", start gate countdown before the start ("Start opens in 12:30", then
  "Start open"), distance left on the optimised route, final glide box (arrive N m above / N m short, glide needed vs
  expected, In reach / Tight / Out of reach), and a small strip of the task with tagged points filled. The Map page
  draws the cylinders and the optimised line. `record/TaskWatch.kt` (started/stopped with `Speech`) runs
  `TaskProgress` on each fix and speaks events: "Turnpoint 2 reached", "Start open", "Start: you are in the
  cylinder" for an EXIT start, "Final glide" once when arrival first goes positive with margin, "Goal". Short facts
  only. Vibrate once on a turnpoint tag.
- **Debrief:** the task is saved with the flight (`task.json` in the flight folder, new optional file in
  `FlightFiles`); a "Task" tile shows tagged times per turnpoint, speed section time and speed, made goal or the
  distance short, on the map with cylinders.

## Agent C: site guide (P3)

**Data.** `app/src/main/assets/sites/atlas.json` (bundled, works offline) and the same file at
`web/sites/atlas.json` (published to GitHub Pages by the existing pages workflow). The app reads the bundled copy,
and at most once a day, when online, fetches
`https://paraglidingatlas-maker.github.io/Garud/sites/atlas.json`, keeps it in `files/sites/atlas.json` and uses it
if its `version` is higher. So the owner can correct sites without a new build.

Schema (one JSON, `version` int, `updated` date, `regions[]`): region (id, name, country, season, tour link on
paraglidingatlas.com, episodes[]), sites[] (id, name, summary, best wind directions as compass sectors, season, rating
needed, rules and local contacts as text, hazards[] (kind: power lines, rotor, turbulence, cloud suck, wildlife,
restricted area, crops, other; text; optional position), takeoffs[] (name, lat, lon, alt, facing, notes), landings[]
(name, lat, lon, alt, notes), episodes[] (title, guest, url), `checked` bool and `source` text per site.

**Content** (from paraglidingatlas.com, read 24 Dec 2026; facts only where the site says them):

- Kenya, "Explore The Cradle" (https://paraglidingatlas.com/destinations/kenya.html): Kerio Valley (base; Iten on
  the lip of the Elgeyo escarpment at about 2,400 m, the Kerio about 1,000 m below; launches above the valley; can be
  rough, "a little bit turbulent"; popular for out-and-return; moderate easterlies), Rift Valley National Park,
  Mount Longonot Crater, Kijabe Hill (about 600 m above the lowland; cloud suck; afternoon north-easterlies are a
  back wind), Machakos Hills (can be rough), Chyulu Hills. Season December to March. Thermals 1 to 2 m/s early and
  late, 4 to 6 m/s at midday. Hazards: dust devils, buffalo outside the parks, stay near roads and out of the parks.
  Episode: "Pre PWC Kenya" with Nikolay Yotov
  (https://paraglidingatlas.com/episodes/pre-pwc-kenya-nikolay-yotov.html).
- India, Bir Billing (https://paraglidingatlas.com/destinations/india.html): launch Billing about 2,400 m, landing
  at Bir at the edge of town; Dhauladhar front range; cloud base 3 to 3.6 km; October to November peak, spring also;
  launches usually nil-wind; hazards: traffic (about 800 visiting pilots in autumn), overdevelopment (a pilot carried
  to above 7,000 m in a storm cloud, 17 Oct 2024), terraces and power lines when landing out, the back ranges.
  Episodes: "Navigating India" with Eddie Colfox, "Navigating India (Bonus Ep)" with Jigish Gohil.
- India, Panchgani (https://paraglidingatlas.com/destinations/panchgani.html): take-off Harrison's Folly, about 1,100
  to 1,200 m, climbs to 3,000 to 4,000 m; November to March; top landing on the tableland forgiving late afternoon; in
  the valleys land near a road in a cut field, never standing crops or sugarcane; power lines; local rule: below
  1,800 m start looking for a safe landing. Episode: "Navigating Panchgani" with Vistasp Kharas.

Episode URLs: read each episode page once to confirm the URL and title. **Coordinates** of take-offs and landings are
not on the Atlas site: find them from at least two public sources (e.g. ParaglidingEarth, published XContest
flights' launch points, OpenStreetMap), record the sources in `source`, round to 4 decimals, and set
`checked: false` on every site. The app shows "Not yet checked by the Atlas guide" for unchecked sites and never
shows an unchecked landing as a recommendation, only as "reported landing". Do not invent a site or a landing: if no
two sources agree within 300 m, leave that point out and say so in the notes. Kazakhstan and Peru have no site
details yet: list them as regions with "Coming soon" and the tour enquiry link only. Write
`docs/sites-review.md`: a table per site of every fact and coordinate with its source, for the owner to tick.

**Screens.** `ui/SitesScreen.kt` (`Screen.Sites`), from a new "Sites" tile on home: regions with their sites,
nearest first when the position is known (distance shown), offline. `ui/SiteScreen.kt` (`Screen.Site(id)`): name and
region, checked state, summary, best wind sectors as a small compass rose, season, rating, map (osmdroid, same tiles)
with take-offs (triangles), landings (squares) and hazard markers, hazards list (each with an icon and the text),
rules, episodes (tap opens the episode page in the browser; "needs internet" when offline), tour link. Buttons: "Set
landing as goal" (picks a landing, `Places.add(makeGoal = true)`), "Add take-offs and landings to my places", "Save
map for this area" (reuse the Goal screen downloader, also terrain and airspace as it does), "Weather here" (opens the
weather screen for the site's main take-off: add a small optional location argument to `Screen.Weather` without
changing its default behaviour). Home: when the phone is within 15 km of a site's take-off, the Sites tile says
"You are at Kerio Valley" and opens that site directly.

Tests: JSON parse (bundled file parses, every site has a name, region, at least one take-off or a "no coordinates"
note, every URL is https), version choice (newer remote wins, broken remote ignored), nearest-site sort, wind sector
maths.

## Integration (lead)

Merge order A, B, C into `wave4`. Expected clashes: `LiveScreen.kt` (A's Map chip, B's Task page and tabs),
`DebriefScreen.kt` (two tiles), `Speech.kt` (two start/stop lines), `Settings.kt` (A `sayScore`, B
`finalGlideMarginM`), `Screens.kt` / `Router.kt` (Task, Sites, Site), `HomeScreen.kt` (Task and Sites tiles),
`FlightFiles.kt` (`xc.json`, `task.json`), `GoalScreen.kt` (Task button), `app/build.gradle.kts` (zxing). Paparazzi
shots of every new screen in light and dark, then removed. Cold review agent over the merged wave (scoring
correctness, task tagging edge cases, final glide safety wording, site data honesty, battery of the live scorer),
then fixes, then merge to `main`.

## Owner checklist for the Wave 4 build

Debrief of a sample flight: Cross-country tile (score, type, route on the map), "Upload to XContest". Stats: season
score. Goal screen, Task: build a task from saved places (take-off, a turnpoint, goal), set a start gate a few minutes
ahead, make it active; simulated flight: Task page, start countdown, "Turnpoint reached", final glide box; Map page
shows the cylinders and the XC chip. Import: open an `.xctsk` file or scan an XCTrack task QR code. Home, Sites:
Kerio Valley, Bir Billing, Panchgani; open one, "Set landing as goal", "Save map for this area", tap an episode.
Review `docs/sites-review.md` and tick what is right.

## What was built and changed in review (24 Dec 2026, chat 7)

Builders A (I4-score), B (I4-task), C (P3) in worktrees, lead merge into `wave4` (clashes only in Router, Screens,
HomeScreen, Settings, Speech, FlightFiles; both sides kept). 371 tests after merge.

Builder choices worth knowing: XC closing pair is the closest start/finish pair (as igc-xc-score); out-and-return
scores as a flat triangle; reference check against igc-xc-score 1.8.0 on 5 synthetic and the 3 demo flights, all
within 0.5% (FAI sphere vs WGS84 explains the gaps; near the equator a north-south flight can differ up to about
0.6%). Live score 16 to 33 ms on a 4 h track here. In-flight pages have fixed ids (0 Thermal, 1 Glide, 2 Map, 3 Task;
order Thermal, Glide, Task, Map with a task). XCTSK v2 QR decoding written from knowledge of the format and checked
only by round trip: try a real XCTrack QR code. Site guide: only four points have two agreeing public sources (Kerio
View take-off, Billing take-off, Bir landing, Harrison's Folly); the other Kenya sites have no positions yet;
ParaglidingEarth was down, so none of its data is used. `Screen.WeatherAt(place)` added for "Weather here".

Cold review: 1 must-fix (task gate and deadline times pinned to the UTC day of each fix, wrong in the Americas and
New Zealand), 9 should-fix, 8 nits; screenshot check (72 images) found em-dashes, red for "Out of reach", truncated
licence credit and small layout issues. Two fix agents fixed all of them: times resolved once per flight nearest
the first fix; unknown goal height kept unknown ("Goal height unknown", nothing spoken); GPS height corrected to sea
level for final glide; "Final glide" spoken only with a wind estimate; radius at least 50 m; v1 JSON in a QR read;
imports off the main thread with a 2 MB cap and batch add of places; race start time from the last gate; pager keeps
its page when the Task page appears; one offline save function; task saved only with the flight it was flown on;
season score shown as it is worked out and cancellable; site labels follow `checked`; 1 MB cap on the guide
download; "You are at" only from a fix under an hour old; live score starts without a take-off event after 2
minutes; Out of reach in orange; Map page chip with the next turnpoint; guide v2 with space thousands. 389 tests,
lint clean.

Owner to check: real XCTrack QR code; `docs/sites-review.md`; whether Kerio needs Kenyan association (PAK) membership
and AMREF cover, and a reported 2021 fence on the Kerio View launch plot (another directory says so; not in the app).

**After the merge (24 Dec 2026, owner asked to make the score exact):** XC distances now on the WGS84 ellipsoid (FCC
formula, as XContest and igc-xc-score), rules version 2 (cached scores worked out again). The search still prunes on
the sphere, but the coarse ranking, the refinement, the closing pair and the reported distances all use the
ellipsoid; FAI and closing rules have 1% slack in the coarse pass and are checked exactly after. Every reference
flight now agrees with igc-xc-score within 0.02% (its rounding); test tolerance 0.05%. Brute-force parity holds.
