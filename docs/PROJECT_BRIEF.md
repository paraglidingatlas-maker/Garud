# Garud: project brief

Handover for continuing this project in a new chat. Written 2 December 2026.
Everything below reflects decisions and work up to that date.

## 1. Who and what

- **Owner:** Aninder Singh, host of Paragliding Atlas (podcast, YouTube channel,
  paraglidingatlas.com, guided tours). Based in Oslo. Works alone. Has a Norwegian
  sole proprietorship (ENK).
- **Project:** Garud, a flight companion app for paraglider pilots. It measures the
  pilot's body alongside the flight and turns the two into advice for flying better.
- **Repository:** https://github.com/paraglidingatlas-maker/Garud (branch `main`).
- **Test device:** Samsung Galaxy S26 Ultra. He owns no smartwatch and no chest strap yet.

## 2. How he wants to work

- Short text replies. Lead with what changed and what to check.
- No narration of steps mid-task. Run multi-step work through; stop only at real
  decision points. Never ask permission to use a tool.
- No downloadable files or screenshots unless asked.
- **Builds (owner, 31 Dec 2026): the GitHub download does not work for him. Send every new build as a file in
  the chat** (fetch the release's app file with `gh api`, then send it), not as a link.
- Illustrations and generated images go to a dedicated image tool, not hand-drawn.
- Anything written as him: first person singular, British spelling, no em-dashes.
- vidIQ credits (150 a month) are for channel work. Do not spend them on this project.
  Canva is the image generator to use.

## 3. How the idea developed

1. He asked what makes Paragliding Atlas competitive. Answer: the podcast guests build
   trust that later sells tours; he is the guide and the brand; the guest archive is hard
   to copy; uncrowded destinations; a 1:3 guide ratio; media access; speed. Gaps: no client
   testimonials, weak search visibility, everything depends on him.
2. He widened it to what makes humans competitive against AI: having something at stake,
   wanting things, lived experience, trust and relationships, judgement under novelty,
   cooperation.
3. He asked which brain systems do that. Summary given: prefrontal cortex (judgement),
   dopamine pathway (wanting), amygdala and hippocampus (emotional weight and memory),
   insula and anterior cingulate (stakes), cerebellum and basal ganglia (skill), social
   network (trust), language areas (cooperation).
4. He asked what drives high-adrenaline racing: the reward system outvoting the fear
   system, adrenaline from the adrenal glands, the prefrontal cortex as the brake, and the
   trait called sensation seeking.
5. From there came the product idea: a wearable for paragliding that reads vitals like a
   sports watch and turns them into performance analytics.

## 4. Decisions he has made

| Decision | Detail |
|---|---|
| Form | A smartwatch app that logs flights, with an optional extra band or sensor |
| Platform | Google Play Store: a Wear OS watch app plus an Android phone app |
| Purpose | Scientifically help pilots understand their flight, body and brain; a training companion and personal AI for better flying |
| Look | Sci-fi and futuristic, up to modern standards, not AI-looking. Then (Dec 2026) chose the **Bento** look for the home screen: rounded tiles, Inter Tight, light or dark, solid orange actions (https://claude.ai/artifact/2JzxbXxQcPr4KAU4RtBsM7). He rejected thin type: keep heavy weights as in the mockup |
| App icon | **Night flight** (24 Dec 2026, chat 11: owner asked to change back): orange eagle soaring, seen from below, on deep navy with a soft blue glow behind it (from commit 5b984a4). Replaces the white eagle with blue tail on orange (22 Dec 2026). Keep the eagle's shape and position |
| Chats | From 22 Dec 2026 the app is built only in **Garud Flight Companion 2** and its successors. "Garud Flight Companion" (1) and the design chat "Paragliding App UI" are retired for app work |
| Design method | Real screens built in the design canvas, with generated renders setting the visual direction |
| Starting point | Phone app first, since he has only the phone; watch and strap later |
| Feature programme | 23 Dec 2026: add every feature on the list in `docs/ROADMAP.md`, "in the most professional way possible, as an agency would". He approved a swarm of agents for it. Run in waves with quality gates as that file says |
| Owner decisions D1 to D4 | 23 Dec 2026: defaults for D1 (Supabase on his account, EU), D2 (OpenAIP, key when Wave 2 starts), D3 (Kerio Valley and the Atlas tour destinations, link episodes). D4 wing details to come; generic EN-B polar until then |
| Name | The repo is called Garud and the app uses that name. He has not confirmed it as the final product name |

## 5. Research findings to keep

- **Flying is mentally demanding, not physically.** A physiology study of paraglider
  pilots (Wilkes et al., High Altitude Medicine and Biology, 2017) measured about
  1.7 metabolic equivalents at moderate altitude and attributes fatigue to cognitive or
  environmental causes. Heart rate was higher at extreme altitude than moderate. So the
  useful signals are stress, attention and altitude effects.
- **Raw vitals have been tried.** Flymaster's HEART-G chest strap (2012) sends pulse and
  G-force to Flymaster instruments but offers no interpretation.
- **Market is small.** The same study cites an estimate of 127,000 active pilots worldwide.
- **Flight logging on watches is crowded:** Wingman and Vario One (standalone Apple Watch),
  Gaggle (Apple Watch and Wear OS companion), My Vario (open source, Garmin). None found
  that combine the track with body data. That combination is the gap.
- **Garmin risk:** one developer reported Garmin pulling his paragliding apps as a
  "high risk" sport. Single forum post, unverified.
- **Wear OS:** the standard health feed gives heart rate once a second during an exercise.
  Heart rate variability was not found in the standard data types, so a Bluetooth chest
  strap is needed for it. Whether blood oxygen and skin temperature are available to apps
  is unverified.
- **Play Store:** new personal developer accounts must run a closed test with at least
  12 testers opted in for 14 continuous days before public release. Organisation accounts
  are exempt but need a D-U-N-S number. Developer registration costs about $25 once.
- **Regulation:** health claims can bring medical-device rules. Position the app as
  performance analytics.

## 6. What the app should measure

Full list is in the parameters spreadsheet (link in section 8). Three groups:

- **Flight skill (7):** thermal centring efficiency, climb versus nearby pilots, glide
  efficiency and line choice, speed-to-fly adherence, time split, control input smoothness
  (wrist motion, needs validating), launch and landing quality.
- **Body (6):** heart rate and variability, breathing rate, blood oxygen, skin
  temperature, G exposure, sleep and readiness.
- **Brain, inferred (6):** decision latency, decision quality under stress, mental fatigue
  onset, alertness (a 60-second reaction test), risk pattern, self-awareness gap (own
  rating versus the data).

**Companion functions:** before flight, a readiness check and one focus point; after
flight, three findings each tied to a moment in the track; over months, trends, a personal
profile and ground drills.

**Rules that keep it scientific:**

1. Compare each pilot to their own baseline, never to an average.
2. Correct for confounders: heart rate rises with altitude and cold as well as stress.
3. Tie body data to objective flight outcomes.
4. Report signal quality and a confidence level on every insight.
5. Coach on the ground, never mid-flight (a few simple alerts excepted).

## 7. What is built in code

The repository holds the first test version of the **phone app** (Kotlin, Jetpack
Compose, no Play Services dependency). Package `com.paraglidingatlas.garud`, minimum
Android 8, target Android 15.

It does:

- Record a flight in a foreground service: GPS once a second, climb rate from the
  barometer through a two-stage filter (GPS fallback), ground speed.
- Find and connect to any standard Bluetooth heart rate strap; record beats per minute and
  beat-to-beat intervals; reconnect if the link drops.
- Live screen: climb, altitude, speed, pulse, timer. Screen stays on.
- Save each flight (summary, IGC, per-second CSV, intervals CSV) to a logbook.
- Debrief: airtime, distance, max altitude, best climb, altitude and heart rate charts,
  average and max pulse, whole-flight RMSSD.
- Share the IGC or the CSV. Delete a flight.
- Sample data (added 2 Dec 2026, build 0.1.3): on first run the logbook gets three invented
  flights over the Kerio Valley, Kenya, marked "Sample". "Simulate a flight" on the home
  screen plays an invented flight live through the real recorder; ending it saves it as a
  sample flight and opens its debrief. "Remove sample flights" clears them. Sample ids
  start with `demo-` (`data/DemoFlights.kt`, `record/DemoFlight.kt`).
- Demo mode (build 0.1.5, on by default, switch at the bottom of the home screen): invented
  readiness check with a focus point, a live "Sensors" panel (demo strap pulse with trend,
  GPS, altitude, pressure, climb) updating every second, and "Start simulated flight".
  Turned off, the app uses the real sensors and strap. Not demo-only: a 30-day totals panel,
  climb and pulse trend lines on the live screen, and three findings on every debrief (best
  climb, pulse peak, longest glide) marked on the charts with a low-confidence note
  (`data/Findings.kt`).

- Bento home screen (21 Dec 2026, from the "Paragliding App UI" chat in the Misc repo; owner chose the
  Bento direction from https://claude.ai/artifact/2JzxbXxQcPr4KAU4RtBsM7): rounded tiles on a 4-column grid,
  Inter Tight font, light or dark (moon/sun button, saved). Three layouts: Morning, At launch, Just landed
  (picked by time of day, or Just landed within 3 h of a real flight). Long-press or "Edit" to move, resize,
  remove or add tiles; saved per layout. Tiles use real data where it exists (strap pulse, logbook, 30-day
  airtime, last flight, start flight, strap); readiness, sleep, wind and thermal window are marked "sample"
  in demo mode and show a dash when it is off, because no data source exists yet. Code: `ui/Bento.kt`,
  `ui/HomeScreen.kt`, `data/Look.kt`.
- Bento everywhere (22 Dec 2026, build 0.1.12, chat 2): every screen now follows the home screen's light or
  dark choice; the old hairline dark look is gone (`ui/Theme.kt` keeps only the trend line).
  - **In-flight** (`ui/LiveScreen.kt`): tweaked for the air, not a copy of home. One huge climb number in a
    tile that turns green in lift (from +0.3 m/s) and orange in strong sink (below -2.5 m/s), neutral between;
    30-second average and a two-minute climb trace; altitude and ground speed tiles; pulse tile (warns above
    140 bpm); no editing; the flight ends only by **holding** "Hold to land and save" for 1.2 s (no dialog).
  - **Debrief** (`ui/DebriefScreen.kt`): dark summary tile (airtime, distance, max altitude, best climb),
    findings tile numbered 1 to 3 with the same numbers on the altitude and pulse charts, pulse smoothed over
    30 s, average and highest pulse, variability, share and delete buttons; Bento confirm card for delete.
  - **Strap pairing** (new, `ui/StrapScreen.kt`): opened from the Strap tile, the pulse tile when no strap,
    or the strap button under the logbook. Shows off / searching / connected with live pulse / problem, one
    button, how to wear the strap, and what it records. In demo mode it says the pulse is invented and offers
    to turn demo mode off.
  - Shared pieces in `ui/BentoParts.kt` (tile, header, wide button, hold button, chart, confirm card).
- Flight display combined (22 Dec 2026, build 0.1.14, chat 2). The owner asked to merge the earlier flight-display
  designs (Misc repo `flight-display/`: Thermal ring, Glide "goal horizon", Record ghost race, Map, SOS) into the app.
  Agreed plan: Thermal page, vario sound and a first Glide page now; Record (needs his record and PB speeds and the
  course), Map (needs map data), goal horizon (needs a "set goal" step) and SOS (only once it really sends a position
  and is tested) later. Advice in the air stays short and factual, no tactics (rule 5).
  - In-flight screen is now two pages, swiped or picked from tabs, with the sound switch at the top and hold to land
    at the bottom. **Thermal:** the ring vario dial from the Dec 8 Glacier mockup (−4 to +4 m/s, filled from zero),
    big climb number, 30 s average, tile green in lift / orange in strong sink; altitude with m/min, ground speed,
    pulse with calm / working / high. **Glide:** glide ratio over the ground (30 s), a to-scale side view (one km
    forward against 250 m), "each km costs N m", sink and speed averages, and **back to take-off**: distance, height
    above or below, glide needed, verdict (within glide / tight / out of glide; anything needing better than 12:1
    is out). Still air only. Code `ui/LiveScreen.kt`, maths `data/Glide.kt`.
  - **Vario sound** (`record/VarioSound.kt`): silent from −2.5 to +0.1 m/s; beeps rising from 600 Hz and speeding up
    with climb; low continuous tone below −2.5 m/s. Own thread reading the recorder, so it plays with the screen off;
    runs only while recording (real or simulated). On by default; "Sound on / Muted" switch is saved.
  - **Crash-safe recording** (`data/FlightJournal.kt`): each fix is written to `files/in-flight/` as it arrives; a
    normal landing deletes it; if Android killed the app mid-flight, the next launch saves the flight to the logbook,
    says "Recovered a flight that was cut short" and opens its debrief.
  - 6 new unit tests (`FlightToolsTest`): tone rules, glide maths, journal recovery with a cut-off last line.
  - Checked with Paparazzi screenshots (light and dark, lift, glide, sink, no GPS, every strap state); Paparazzi
    removed again before committing.
- App icon (22 Dec 2026, owner's pick after three rounds of options in `flight-display/garud-logos*.html`
  in the Misc repo): "Sky belly" with a solid blue tail. A white eagle soaring, seen from below, on an orange
  gradient; its tail is solid sky blue (#2B8FD6). Shape and position are fixed; the owner rejected gradients on
  the eagle and the extra lighting effects. Files `res/drawable/ic_launcher_*`; themed (monochrome) layer included.

- Goal, wind, Map and SOS (22 Dec 2026, chat 3; owner said "go ahead with all of them", then "remove pt 3 entirely
  from this build", so the **Record page is not in this build**).
  - **Goal** (`ui/GoalScreen.kt`, `data/Places.kt`): opened from the new "Goal" tile on home. Add a goal or landing field
    by "Use where I am now", "Pick on the map" (long-press), "Type coordinates" (decimal, N/S/E/W, degrees-minutes and
    degrees-minutes-seconds all read, `Coords.parse`), or a past flight's landing point. Each place needs a name and its
    height above sea level. Saved places list; one is the goal. Saved on the phone.
  - **Goal horizon** on the Glide page: side view with the glider at its height above the goal, the expected glide line
    and the goal flag (line ends above the flag = reachable, otherwise it meets the ground short of it); "Arrive N m
    above" or "N m short"; a goal tile with distance, a turn arrow ("Turn 30° left") and In reach / Tight (0 to 150 m
    spare) / Out of reach. Uses the 30 s sink when gliding, else 1.1 m/s at trim ("at trim" shown).
  - **Wind from circling** (`data/Wind.kt`): a circle is fitted to the ground velocities over the last full turn; its
    centre is the wind. Shown as "Wind 11 km/h from W" on Thermal and Glide ("Wind: circle once" before). Used in the goal
    and back-to-take-off maths (headwind, tailwind and crosswind along the line; airspeed estimated with the wind
    removed). The simulated flight now has a set wind (from the west, about 11 km/h) and reports ground speed.
  - **Map page** (third in-flight page, `ui/FlightMap.kt`): OpenTopoMap tiles through osmdroid 6.1.20; track flown, take-off
    triangle, goal flag with a dashed line to it, saved places, the glider with its direction; follows the glider until
    dragged ("Follow me" brings it back); chips with goal distance and arrival, and wind. Credit line shown as OpenTopoMap
    requires (CC-BY-SA). Ground map from home ("Map") for looking around and long-press to add places.
  - **Offline map:** tiles looked at stay on the phone (kept usable for 30 days without signal). "Save map for this area"
    on the Goal screen downloads 10 km around the goal (zoom 8 to 14, a couple of hundred tiles). OpenTopoMap's terms
    allow app use with the credit and ask only that the server is not loaded by mass downloads, so keep it small.
  - **SOS** (`ui/SosScreen.kt`, `data/Sos.kt`): red "SOS" button at the top of the in-flight screen opens a card: hold to
    open the messaging app with a text to the saved contact (position, Google Maps link, altitude, UTC time), share the
    position with any app, or "Call 112" (opens the dialler). Garud never sends anything itself (Play restricts SMS
    permission) and says so on screen. Contact set on home ("SOS contact" tile): type or pick from contacts, and
    "Test: open the text now" sends a "TEST ONLY" text. In a simulated flight the text also starts "TEST ONLY".
  - 8 new unit tests (`NavigationTest`): wind from a clean and a noisy circle, no wind without a full turn, wind found
    in the simulated flight, goal arrival in still air, headwind, tailwind and crosswind, turns and airspeed, coordinate
    reading, SOS text and phone numbers. Checked with Paparazzi (removed again).

It does not yet do: airspace, live tracking, the Record page (removed from this build by the owner), coaching, the
watch app. The IGC has no security record.

**Verified:** it compiles, 29 unit tests pass (22 Dec 2026, chat 3; earlier 21) (IGC writer, strap decoder, climb filter,
RMSSD, distance), and Android lint reports no errors. **Not verified:** it has never run
on a real phone. GPS, barometer, Bluetooth, background recording and every screen are
untested on a device.

**Builds:** every push to `main` runs `.github/workflows/build.yml`, which tests, builds
and publishes the app file as a pre-release under Releases. The workflow works: runs 6 to 9 succeeded
(22 Dec 2026). **Latest build: see the Releases page; chat 22 made the builds after 0.1.100** (8.8 shared module, 8.6 languages with German). Before them 0.1.99 (`test-99`, chat 21: 8.3 guide and school dashboard; the docs push after it makes 0.1.100, same app). Before it 0.1.98 (`test-98`, chat 20: accounts and cloud sync, 8.4, with the security review's fixes; 0.1.96 was 8.4 before the review, 0.1.97 a docs push). Before it 0.1.93 (`test-93`, chat 19: flight page on the web, 8.1; before it 0.1.91, Wave 8 tour report and accessibility, and 0.1.88, build 3). Older: **0.1.86** (`test-86`, commit 732a1ee, competition setup and sample task, chat 17; sent as a file in chat 17). Before it **0.1.84** (`test-84`, commit e0048ff, starter Garud, chat 17). Before it **0.1.74** (`test-74`, commit d986f39, G1: trophies, passport, discovery, Good Calls, ground log; sent as a file in chat 13). Before it **0.1.69** (`test-69`, commit 1d6c933, G0 with review and screen fixes; sent as a file in chat 12). Before it **0.1.53** (`test-53`, commit 39231fa): same as 0.1.50 with the Night flight icon back (owner, chat 11). Before it **0.1.50** (`test-50`, commit aedae7a, Waves 6 and 7): Bluetooth vario, altimeter setting (Auto/QNH/take-off height), thermal assistant, choose your flight pages, battery planner and low-power mode, PureTrack (needs a key), readiness from a watch or ring (Health Connect), go or no-go with personal limits, currency check, flyable for you, fear and confidence trend with a return-after-a-scare plan, licence logbook PDF, SIV and manoeuvre log, collapse-like moments; 655 unit tests. Before it 0.1.45 (`test-45`, commit fbf8291, Wave 5): first run with demo off for new installs, Start in every layout, calmer home, pre-flight check, battery guide, recording that resumes after Android kills it, armed mode (start at take-off, stop after landing), IGC import, zip export and restore, better logbook, crash reports and feedback, glove and sunlight mode; 486 unit tests. Before it 0.1.39 (`test-39`, commit 59c88d3, Wave 4): cross-country score (free, flat and FAI triangles, live in the air and in the debrief, season score), tasks with turnpoints, start gates and final glide (XCTrack task files and QR codes, SeeYou waypoints), Atlas site guide (Kenya, Bir Billing, Panchgani); 389 unit tests. Before it 0.1.33 (Wave 3 with the live service on). Before it 0.1.26 (`test-26`, commit 4a8ff9f, Wave 2, OpenAIP key confirmed inside): thermal replay, time split, animated replay, share card, airspace and terrain (beta), speed to fly, weather; 238 unit tests. Before it 0.1.23 (`test-23`, commit 48da921): Wave 1 (see section 11). Before it 0.1.21 (`test-21`, commit a5b56f4): Wave 0 foundations (settings and pilot profile with polar, screen router, flight file v2, take-off/landing/thermal events, voice engine, single-finding view), 72 unit tests. Before it 0.1.16 (`test-16`, commit b1ed499): goal and goal horizon, wind, Map page, SOS. Before that 0.1.14 (`test-14`): Thermal and Glide pages, vario sound, crash-safe recording. Before that
0.1.12 (`test-12`): Bento in-flight, debrief and strap pairing screens. A push that changes only docs still makes a
new build number with the same app. Before it, 0.1.9 (`test-9`, commit cc31ec8): Bento home screen, bold font fix, new icon. He said on 22 Dec 2026 that usage and cost are not a concern: do whatever it takes. He had trouble downloading from the Releases page on his phone; sending the .apk
file straight into the chat (SendUserFile) worked as a fallback. Test builds are signed with `keys/test.keystore`
(password `android`) so each installs over the last. That key is not for the Play Store.

**Checking screens without a phone:** there is no emulator in the cloud container (no KVM). To see
Compose screens, temporarily add the Paparazzi plugin (`app.cash.paparazzi` 1.3.5) and a snapshot test,
run `gradle recordPaparazziDebug`, look at `app/src/test/snapshots/images/`, then remove both before
committing (not kept in the repo so CI stays simple). Variable fonts render thin on phones: use one
static font file per weight (made with `fontTools.varLib.instancer`).

**Build environment notes for a cloud session:** the Android SDK installs from
dl.google.com (`sdkmanager "platforms;android-35" "build-tools;35.0.0"`). Maven Central
returned HTTP 429 repeatedly; a local Gradle init script (`~/.gradle/init.d/`) that removes
`repo.maven.apache.org` and puts `https://maven-central.storage-download.googleapis.com/maven2/`
first in both plugin and dependency repositories fixed it (the plugin portal also redirects
to Maven Central, so the mirror must come first). There is no
Gradle wrapper in the repo; use Gradle 8.9 or later. `gh api` (REST) reads Actions runs and releases.

## 8. Other things made

- **Parameters spreadsheet:** https://claude.ai/artifact/R8TcYcv8jhBAWcVQsKmjFF
  (three tabs: Parameters, Companion, Rules). The "How it's measured" and "What it tells
  the pilot" columns were partly filled in by Claude and need his review.
- **Design canvas:** https://claude.ai/artifact/TAWoAtnXUmzebumYc3Wjz3
  Three watch screens (ready, in flight, landed) and two phone screens (debrief,
  companion). Near-black ground, hairline panels with corner brackets, monospace readouts,
  orange accent, green for good, blue for altitude; Chakra Petch and IBM Plex Mono. Sample
  data only. Never checked rendered. The code's styling follows this palette.
- **Project map (whiteboard mind map):** https://claude.ai/artifact/DTYAXAFbzytN2ThLsxSPgg
  Eight branches: Purpose, Measures, Product, AI companion, Science rules, Design, Build
  path, Open questions. This is his working reference; keep it updated.
- **Three concept renders (Canva):**
  - Watch in flight on a gloved wrist: https://www.canva.com/M/MAHbgK7SqXs
  - Phone debrief: https://www.canva.com/M/MAHbgIxTKCQ
  - Watch and phone together: https://www.canva.com/M/MAHbgH5A9hA
  Expect garbled small text. He has not yet said which he prefers.
- **Sample charts** of the measurables were shown inline in the chat (altitude and heart
  rate with events, blood oxygen against altitude, variability drift). Invented data.

## 9. Related earlier chats

- **Paragliding App UI (Claude Code chat, 2 to 22 Dec 2026, Misc repo, `flight-display/`):**
  in-flight display prototypes (Record tab https://claude.ai/artifact/T6kpGmhxvoCuaBGNGRi4he), the Garud
  restyle studies (Glacier https://claude.ai/artifact/D9hN9d8TrpvCok3N25B16T, seven looks
  https://claude.ai/artifact/JzTg8ZL65Lva8ofe21cvki, Bento https://claude.ai/artifact/2JzxbXxQcPr4KAU4RtBsM7),
  icon rounds (https://claude.ai/artifact/8dJrnXGmATzWKun1g1hQAC, https://claude.ai/artifact/6KjErX8fq4f5AXcT1AqNb8),
  and builds 0.1.7 to 0.1.9. Its notes: `flight-display/HANDOVER.md` in the Misc repo. Retired for app work.
- **Paragliding app UI design (30 Oct 2026):**
  https://claude.ai/chat/6212b52f-8ad4-4941-b721-f4f6c59a258f
  He designed an in-flight display there: the "Ring" layout with colour-block cards, the
  "Glacier" palette (near-black, cyan lift, orange sink), a segmented-arc speed dial, a
  goal-horizon glide page and a Record tab idea for speed-record attempts. Those choices
  differ from the orange sci-fi look here and have not been reconciled.
- **Flight tracklogs and heatmaps (22 Oct):** where open tracklogs live and their licences.
- **Task visualisation with pilot tracks, and Task Animation Google Earth (4 Sep):** IGC
  parsing and multi-pilot replay.
- Chats inside Projects were not searchable and may hold more.

## 10. Plan from here

1. **Prove the idea on one flight.** Record a real flight with a strap, then judge whether
   the overlay tells him anything new. If not, rethink before building more.
2. **Lock the design.** Home, in-flight, debrief and strap pairing are in Bento (0.1.12).
   Thermal and Glide pages and vario sound are in (0.1.14). Goal and goal horizon, wind from circling,
   Map page and SOS are in (build after 0.1.14, chat 3). Record page: removed from that build at his
   request; only if he asks again. Still missing elsewhere: a single-finding view and settings.
3. **Harden the phone app** from his test reports, then add the watch app.
4. **Closed test** with 12 or more pilots from his newsletter for 14 days. Their flights
   are also the data the insight engine needs.
5. **Public release**, then the coaching layer once measurements have been checked against
   real flights.

His Kenya tours (January and February 2027) are not happening (owner, 31 Dec 2026), so they are no source of test
flights. The first real test is his own phone on the ground and then a flight near home.

## 11. Immediate next steps

**Done in chat 3 (22 Dec 2026):** goal and goal horizon, wind from circling, Map page with offline tiles, SOS (see
section 7). The Record page was dropped from this build on his instruction ("remove pt 3 entirely from this build");
the old design and plan stay in the Misc repo (`flight-display/record.html`) if he wants it later.

To check on the phone with this build:
- Home: set a goal (try "Type coordinates" and a sample landing), set an SOS contact and use "Test: open the text now".
- Simulated flight: after the first thermal the wind should read about 11 km/h from W; Glide page shows the goal
  horizon; Map page shows the track (tiles need signal; Kerio Valley tiles load over mobile data).
- Real ground test: "Use where I am now" on the Goal screen, open the Map, "Save map for this area".

- He installs the first build on the S26 Ultra and reports what works and what breaks.
  First check on the ground: GPS fix, climb rate reacting when the phone is lifted,
  recording with the screen off for ten minutes, save and debrief, share IGC.
- He needs a Bluetooth heart rate chest strap to test the body side.
- He installs 0.1.9 and reports how the Bento home screen and the icon look on the phone.
- He installs 0.1.14 and reports on the Thermal and Glide pages and the vario sound (simulated flight, then a
  real ground test: lift the phone and listen for beeps).

**Chat 4, 23 Dec 2026:**
- Wave 0 done (build 0.1.21, spec `docs/specs/wave0.md`): settings and pilot profile with polar (generic EN-B until his
  wing details arrive), screen router, flight file v2, take-off/landing/thermal events, voice engine, single-finding view.
- Wave 1 done and merged (build 0.1.23, commit 48da921, spec and all builder choices and review fixes in
  `docs/specs/wave1.md`): stress map and tensest moments, "How did it feel?" rating vs pulse, readiness check,
  breathing routine, voice announcements, drinking/fatigue reminders, voice note on landing, Send to retrieve, gear log.
  146 unit tests, lint clean, reviewed cold, review fixes in, integrated screens checked with Paparazzi.
- How the waves ran: lead writes `docs/specs/waveN.md`; 4 agents in git worktrees (`isolation: worktree`, each copies
  `local.properties`, runs gradle with `--no-daemon -Xmx1536m` and in-process Kotlin because the box has 4 cores and
  15 GB); lead merges into a `waveN` branch, fixes clashes (expect Router.kt/Screens.kt/DebriefScreen/HomeScreen
  conflicts and duplicate top-level type names in package `data`), cold review agent, fix agent, then merge to main.
  `.claude/worktrees/` is now in .gitignore (it got committed once by `git add -A`; never use `git add -A` while
  agent worktrees exist without that ignore).
- Owner has not yet sent a test report on 0.1.16, 0.1.21 or 0.1.23. Wave 1 owner checklist is below.

**Wave 1 checklist for the owner (0.1.23 or later):** readiness check from home (all four steps, result and focus
point); breathing routine from the Calm down tile; Settings: voice on, then a simulated flight: "Take-off", a
spoken update every 2 min, reminders if switched on (banner at the top, vario must not move); land the simulated
flight (it lands after about 90 min, or hold to land): "How did it feel?" card, stress map and tensest moments, record
a 20 s voice note and play it, Send to retrieve opens messaging with a TEST ONLY text; Gear log from Settings or home:
set reserve pack date, rename the wing and answer the "new wing?" question.

**Next (chat 5):** fix anything from his reports first. Then Wave 2 (`docs/ROADMAP.md`: A1 to A4, I2, I3, I5, P1):
write `docs/specs/wave2.md`, ask him for D2 (OpenAIP API key: give him the direct sign-up link and numbered steps)
before I2, then run it like Wave 1. Known follow-ups: HomeScreen reads the logbook during composition (move to IO);
stress colours look mostly blue with age-based max pulse (check on his first strap flight); plain routine voice lines
are held during long strong climbs by design.

**Chat 5, 24 Dec 2026:**
- D2 done: owner made an OpenAIP API client "Garud". Key is in the GitHub Actions secret `OPENAIP_API_KEY` (owner added it) and
  in `local.properties` as `openaip.key=` for local builds; `app/build.gradle.kts` turns it into `BuildConfig.OPENAIP_API_KEY`.
  The repository is PUBLIC: never commit the key. It is extractable from the public test APK; accepted (free key; can be
  deleted and replaced on openaip.net). `gh api` cannot write Actions secrets through the session proxy.
- Build environment: the Gradle init script must name its mirror repo (`name = 'gcsMirror'`) or Gradle refuses a second
  repo called "maven".
- Wave 2 built and merged (spec, choices and both review-fix lists in `docs/specs/wave2.md`): 4 builder agents (A: A1+A2,
  B: A3+P1, C: I2+I3, D: A4+I5), lead merge, cold review (3 must-fix: Glide page overflow, centring score estimator,
  airspace warnings stopping silently), two fix agents. 238 tests, lint clean.
- OpenAIP `pos=`/`bbox=` queries were refused by Cloudflare from the cloud box (403); the app falls back to `country=`.
  Check on the phone whether `pos` works.
- Owner has still sent no test report on 0.1.16 to 0.1.23.

**Wave 2 checklist for the owner:** Settings: "Remove sample flights", then add them again (old samples have no thermal
core; new ones do). Debrief of a sample flight: Thermals tile (open one, step through circles), time split bar, Speed to
fly tile, Replay (30x, scrub, next stop), Share card (post and story), Share IGC. Home: Monthly stats; with demo mode off,
the wind and thermal-window tiles and the weather screen. Goal screen: "Save map for this area" (also terrain and
airspace); airspace on the map (goal near Gardermoen). Simulated flight: Glide page shows "Fly N km/h", AGL on the
sink tile.

**Open for 0.1.26 (owner, 24 Dec 2026):** he has NOT yet checked airspace. Keep on the to-do list for this build: airspace
outlines on the map near Gardermoen, "Save map for this area" saving airspace, and whether OpenAIP's `pos` query works
from the phone (it was refused from the cloud box). Build 0.1.26 was also sent to him as a file in chat 5.

**Next (chat 6):** his reports first. Then Wave 3 (needs D1: Supabase on his account, EU region; ask him to create
the project with a direct link and numbered steps). Known follow-ups: HomeScreen logbook read during composition;
stress colours on real strap flights; OpenAIP `pos` query on the phone; centring scores on real flights.

**Chat 6, 24 Dec 2026:**
- Wave 3 built, reviewed, fixed and merged (spec, all builder choices and review fixes in `docs/specs/wave3.md`): S2 live
  tracking (share link, queue while offline, battery on the debrief, web viewer `web/live/`), S3 crash detection
  (alarm, countdown, "I'm OK", alert through the service, SOS card), T1 tour mode (guide map and urgency list, join by
  code, Landed OK / Need pickup, guide alerts in the air, sample group in demo mode). 326 tests, lint clean.
- Live service: Supabase without SDK, plain HTTPS to security-definer SQL functions (`backend/supabase/schema.sql`,
  tested on local Postgres 16), RLS on with no policies. Owner made the project "Garud" (org "paraglidingatlas-maker's
  Org", free, West EU Ireland), URL `https://iwkmnclwmyhbbgifigvv.supabase.co` (in `gradle.properties` and
  `web/live/config.js`). Created with auto-grant to new tables OFF and auto-RLS ON.
- Live service ON from build 0.1.33: Supabase connector connected (Claude can run SQL with the Supabase MCP tools);
  schema applied as migrations `garud_live_service`, `garud_cleanup_cron` (pg_cron hourly cleanup), `garud_hardening`;
  publishable key `sb_publishable_IzilUftvtPDMPTfPDd4dLw_cpziYyMV` (public) in `gradle.properties` and
  `web/live/config.js`; checked from outside with curl (register, push, read, wrong token refused, tables closed).
  GitHub Pages ON (owner, 24 Dec 2026), viewer checked end to end with a test track. Was: Source "GitHub Actions" (https://github.com/paraglidingatlas-maker/Garud/settings/pages). Until
  then the app says "Live service not set up yet"; crash alarm, SOS card and the sample tour group work without it.
- Still open from 0.1.26: airspace check on the phone (see "Open for 0.1.26").

**Wave 3 checklist for the owner:** see the end of `docs/specs/wave3.md`. Without the live service: Settings, Crash
detection on, "Test the alarm", "Simulate a crash" (alarm, countdown, "I'm OK"; let it run out once: SOS card with a
TEST ONLY text); Tour tile, "See the sample group" (demo mode on).

**Next (chat 7):** owner said "start wave 4" (24 Dec 2026). Wave 4 in `docs/ROADMAP.md`: I4 tasks and turnpoints,
final glide, live cross-country score (free distance, flat and FAI triangles, tested against known flights); P3 site
guide (D3 default: Kerio Valley and the tour destinations on paraglidingatlas.com, linked to podcast episodes,
offline). Write `docs/specs/wave4.md`, run it like Waves 1 to 3 (builders in worktrees, lead merge, cold review, fix
agents, Paparazzi check, build, file sent to the owner). Owner has not yet tested 0.1.33 or reported on any build;
open checks: Wave 3 checklist (live link, simulated crash, tour group) and airspace near Gardermoen. Supabase connector
is connected to his account (project `iwkmnclwmyhbbgifigvv`): schema changes go through the Supabase MCP tools and
are mirrored in `backend/supabase/schema.sql`. Known follow-ups: HomeScreen logbook read during composition; battery
cost of crash detection at 50 Hz; stress colours and centring scores on real flights; OpenAIP `pos` on the phone.

**Chat 7, 24 Dec 2026:**
- Wave 4 built, reviewed, fixed and merged (spec, builder choices and review fixes in `docs/specs/wave4.md`): I4 XC
  score (XContest World rules, checked against igc-xc-score within 0.5%), tasks and final glide (Task screen, Task
  page in flight, voice events, debrief Task tile, imports), P3 site guide (bundled `assets/sites/atlas.json`, also
  `web/sites/atlas.json` on GitHub Pages so sites can be corrected without a build; every site "not yet checked").
  389 tests, lint clean. Build **0.1.39** sent to the owner as a file.
- Committee review at the owner's request ("go back to the committee of agents... what else can we add... usability
  in the market"): four agents (competitors, pilot types, business, fresh-eyes audit); merged ranked list in
  `docs/MARKET_REVIEW.md` (Waves 5 to 8). Owner has not yet picked.
- Build environment this chat: SDK in `/root/android-sdk` (`local.properties` sdk.dir), no OpenAIP key locally
  (airspace downloads need the CI build). Releases download only through REST: `gh api .../releases/tags/test-N`
  then the asset id with `Accept: application/octet-stream` (`gh release download` uses GraphQL and is refused).

**Wave 4 checklist for the owner:** end of `docs/specs/wave4.md`. Also: review `docs/sites-review.md`; try a real
XCTrack task QR code; decide whether Kerio needs PAK membership and AMREF cover shown, and whether a 2021 fence on the
Kerio View launch plot (reported by another directory) should be in the guide.

- XC score made exact at the owner's request: distances on the WGS84 ellipsoid (FCC formula, as XContest and
  igc-xc-score), rules version 2; agrees with igc-xc-score within 0.02% on every reference flight (commit 6039526).
  Not yet in a released build to the owner: the next CI build after 0.1.39 has it.
- The owner asked mid-chat whether he had asked the committee to improve the app further: yes, his request and the
  reply are in `docs/MARKET_REVIEW.md` (the four-agent review, Waves 5 to 8).
- Owner said "start wave 5" (24 Dec 2026). Wave 5 (R1 to R10) is now in `docs/ROADMAP.md`. That approves demo mode
  off by default for new installs (R1), as the committee recommended.

**Next (chat 8):** run Wave 5 like Waves 1 to 4: write `docs/specs/wave5.md` from the ROADMAP Wave 5 table and
`docs/MARKET_REVIEW.md`, builders in worktrees (expect clashes in HomeScreen, RecordingService, Settings, Router),
lead merge, cold review, fix agents, Paparazzi check, build, file sent to the owner. Owner decisions still open
(not needed for Wave 5): Play account type (organisation with D-U-N-S vs personal), money (free vs Pro, Play Billing
exception), tour clients Pro free, iPhone timing. His test reports on 0.1.33 and 0.1.39 first if they come.

**Chat 8, 24 Dec 2026:**
- Wave 5 built, reviewed, fixed and merged (spec, merge notes, review fixes and the owner checklist in
  `docs/specs/wave5.md`): R1 to R10. Four builders (A: R1 R2 R9, B: R3 R4, C: R5 R6, D: R7 R8 R10), lead merge, two
  cold reviews (recording side, data side), two fix agents, Paparazzi check of every new screen (fine). 486 tests,
  lint no errors. Build **0.1.45** sent to the owner as a file.
- Decisions taken in this wave (tell the owner if he asks): Android backup keeps settings, places, tasks, gear log and
  readiness, **not flights** (Android's 25 MB cap would stop all backup after 20 to 40 flights); the "Export all" zip
  is the way to keep flights. An armed "flight" shorter than 3 min, or that never gets 50 m from the take-off point or
  1 km, or a ride ending 100 m+ above take-off, goes back to armed (protects against arming before the lift).
- Live Supabase: migration `garud_reports` applied with the owner's approval (crash reports and feedback table,
  `report_problem` RPC, limits 10/h per install, 1000/h and 5000/day overall, 50 000 rows max, kept 90 days); checked
  with curl. The Supabase connector's tools are now named `mcp__Supabase__*` and ask the owner to confirm migrations:
  apply them while he is there.
- Build environment: the Gradle init script must create the mirror repo once (`findByName('gcsMirror')` guard, then
  move it first), otherwise Gradle says the name already exists. `XcScoreTest.liveBudgetIsFastOnAFourHourTrack` is a
  timing test that fails when several builds share the box; rerun.
- Paparazzi for this wave: plugin `app.cash.paparazzi` 1.3.5 in `app/build.gradle.kts`, a test in
  `app/src/test/.../shots/`, `recordPaparazziDebug --tests '*Shots*'`; screens that ask permissions need
  `LocalActivityResultRegistryOwner` provided. Removed again before committing.

- Chat chain limit: a chain of chats started by `create_session` stops at depth 8 (`get_session` shows `lineage`
  depth and limit). Chat 9 was depth 8, so on 24 Dec 2026 the owner asked for chat 10 and started it himself; it is
  a new chain at depth 1. Chats 11 to 17 can then start each other automatically. Chat 17 (depth 8) cannot: it
  updates the brief and asks the owner to start "Garud Flight Companion 18" himself, which opens another 7 automatic
  hand-overs. Every chat checks its depth with `get_session` before handing over.
- Chat 9 (24 Dec 2026): read in, no owner reports yet, no code changes. Handed over at the owner's request.

**Chat 10, 24 Dec 2026:**
- Owner picked "Waves 6 and 7 together". Built by six builders (A: 6.1 6.4, B: 6.2 6.3, C: 6.5 6.6 6.7, D: 7.1 7.2 7.7,
  E: 7.5 7.6, F: 7.3 7.4), lead merge, two cold reviews (4 must-fix, 19 smaller), two fix agents, Paparazzi check (the
  battery chip had pushed Sound off the flight top row; fixed and rechecked). Spec, merge notes, decisions and the owner
  checklist: `docs/specs/wave6-7.md`. Build **0.1.50** sent to the owner as a file.
- Build environment this chat: SDK in `/root/android-sdk`; the Gradle init script must NOT touch project repositories
  (settings prefer settings repositories): only `pluginManagement` and `dependencyResolutionManagement` in
  `settingsEvaluated`. `/home/user/gbuild.sh` (not in the repo) limited builders to three gradle builds at once.
  Builders worked in plain `git worktree`s under `/home/user/wt/` (the Agent tool's own worktree isolation would use the
  session's first repository, Misc).
- Lead decisions: Health Connect `connect-client 1.1.0-alpha12` (stable needs compileSdk 36 / AGP 8.9.1: raise later);
  shown altitude is now height above sea level from the altimeter (IGC unchanged).
- Waiting on the owner: PureTrack insert key (CI secret `PURETRACK_KEY`); default go/no-go limits; generic federation
  skill lists; Auto altitude as default; faster accelerometer in flight for collapse detection (battery cost). Health
  Connect needs a Play declaration form before release (sleep, HRV, resting pulse; read only).

**Waves 6 and 7 checklist for the owner:** end of `docs/specs/wave6-7.md` (12 steps).

**Next (chat 11): the owner's new request (24 Dec 2026), research first, nothing built until he approves.** His words:
"I want to add some game like features in this app which entices /rewards people to fly and over a period of time they
not only discover new features like Pokémon go did but also live where you unlock trophies or something as you progress
in the game, but before you proceed I want you to deploy agents at their highest strength to understand this concept and
make it the most addictive and fun for the pilots to make them want to explore these and maybe later on we can even add
some cards like Duolingo or similar to facilitate learning wherein a user enters their flying level/experience at the time
or registration and the learning cards are stacked accordingly. But I want this to be really high quality so act
accordingly."
Plan agreed in chat 10 (for chat 11 to run once he says go): a committee of research agents at the highest effort
(he asked for "highest strength", so pass `effort: "max"`), working separately, then merged into one concept document
`docs/GAME_CONCEPT.md` for his approval, like `docs/MARKET_REVIEW.md`. Suggested angles: (1) how Pokémon Go, Duolingo,
Strava, Zwift, Apple Fitness and similar hook and reward users, what made them work and what backfired; (2) the
psychology of motivation and progression (self-determination theory, variable rewards, streaks, feature unlocking as
discovery), and its ethics; (3) paragliding-specific: what pilots would find rewarding, and above all **safety**: no
reward may push a pilot to fly in bad conditions, beyond his level or currency, or to take risks for a trophy (tie to go
or no-go, currency, rule 5); weather-dependent streaks must not punish grounded days; (4) a learning-card system
(Duolingo-style) stacked by the level and experience entered at sign-up, with real content quality (sources, review by
an instructor); (5) how it fits Garud's existing features and data (logbook, XC score, sites, manoeuvres, readiness,
tour mode, Atlas episodes) and the build plan. The document ends with a ranked feature list in waves and the decisions he
must make. Then ask him to pick.
His reports on 0.1.50 (and earlier) still come first if they arrive; Wave 8 waits.

**Chat 11, 25 Dec 2026:**
- Icon changed back to **Night flight** at the owner's request (build 0.1.53, sent as a file).
- Game research done: five agents at max effort, reports in `docs/research/game/01` to `05`, merged into
  `docs/GAME_CONCEPT.md` (principle: reward judgement, learning, places and memories, never flying outcomes as targets,
  no flying streaks, nothing in the air; three-shelf cabinet; Atlas passport; discovery without locks; learning cards
  with FSRS-6; waves G0 to G3 and a Kenya subset; 19 owner decisions, two needed before G0).
- Fit report found number traps worth fixing anyway: airtime adds every take-off/landing pair (car drives inflate
  logbook and gear hours), XC score covers the whole recording.
- **Owner approved (25 Dec 2026, "Yes, do it")**: the principle in `docs/GAME_CONCEPT.md` and the order **G0 then G1**
  (not the Kenya subset first). Use the suggested defaults in brackets for decisions 3 to 19 unless he says otherwise;
  ask him only for the newsletter URL (decision 12) and to confirm reviewer names (14) when G1/G2 need them.
- Handed over to chat 12 because this chat had been summarised once and G0/G1 is a new piece of work.

**Next (chat 12): run G0, then G1,** like Waves 1 to 7: write `docs/specs/g0.md` from `docs/GAME_CONCEPT.md` and
`docs/research/game/05-fit-and-build.md` (sections 1.6, 1.7, 3, 5) and `03-pilots-safety.md` (rules section 3, graded
trophies section 4). G0 is one builder in order (shared recording and file code): E1 verdict saved with each flight and
judged afterwards (Open-Meteo past_days for imports), E2 mock-location flag, E3 ground-habit log, E4 plausible segments
(fixes airtime and XC over car drives, also logbook and gear hours), E5 tour tag, G0.1 to G0.3 engine (rules as data,
safety lint, no game code reachable while armed or recording, silent list in Settings). Then G1 with three builders
(G1.1 Progress hub and cabinet, G1.2 discovery, G1.3 Atlas passport), lead writes rules v1. Cold review, fix agents,
Paparazzi check, build, file sent to the owner after each wave. His test reports still come first if they arrive.

**Chat 12, 25 Dec 2026:**
- G0 built, reviewed, fixed and screen-checked (spec, builder notes, all 20 review fixes and the owner checklist in
  `docs/specs/g0.md`): verdict with every flight (debrief line, judged after the fact with Open-Meteo `past_days`, 72 h
  limits freeze, stage ceiling P2/P3, stricter of frozen and take-off limits), plausible segments, "Cut the recording
  here", mock-location count, ground-habit log, tour tag, the silent engine with rules v0, "Trophies (in testing)" and
  "Game check" in Settings. 757 unit tests, lint clean.
- Lead rule from the review: logbook, gear hours and licence PDF lose airtime only for a clear road drive (60 s in a row
  above 110 km/h, or low over saved terrain at road speed, never with a thermal); ride-ups, short hops and other tests
  count for the game only. Short training hops keep their logbook time.
- A real crash alarm now writes a "Crash alarm" marker in the flight (no change in the air); such flights are held.
- G1 spec drafted in `docs/specs/g1.md` (four builders: A hub and cabinet, B discovery, C passport and memories, D Good
  Call, ground log, active weeks, season goals; lead writes rules v1).

**Chat 13, 25 Dec 2026:**
- G1 built and sent as build **0.1.74**: lead pre-work (rules v1, 35 rules on Craft, Judgement and Journeys shelves; new
  metrics; routes and slots), four builders (A Progress hub, cabinet, trophy screen; B discovery and "Everything Garud
  can do"; C Atlas passport, "Where you have flown", On this day, season story; D Good Calls, ground log, Landed by
  choice, active weeks, season goals), two cold reviews (27 defects, all fixed), a Paparazzi check of every new screen in
  light and dark at 360 dp (8 problems, 7 fixed). 841 unit tests, lint clean. Everything in `docs/specs/g1.md` (merge
  notes, fixes, owner checklist) and `docs/specs/g1-notes-a.md` to `-d.md`.
- Lead decisions: the home "Progress" link and tile never show in "At launch"; with Show trophies off the records stay
  (ground log, Good Calls with the go or no-go button, Landed by choice, "Everything Garud can do", also in Settings).
- Small leftovers: rules.json says "Good calls" (title case elsewhere: "Good Calls"); the share note mentions "the
  flight's numbers" on ground trophies; the home Breathe tile (S) clips its second line (older than G1).
- Build helpers this chat: `/home/user/gbuild.sh` (two gradle builds at once), worktrees under `/home/user/wt/`;
  builders must report through their final answer (one sent to "@parent", which reaches the previous chat).

**Chat 14, 25 to 27 Dec 2026 (design only, no app code changed):** the owner asked for flight-screen design ideas
while 0.1.74 is with him. All on one canvas, https://claude.ai/artifact/PU8TUe8ZSifwiyA7YBqwNv, copies and a guide in
`docs/design/flight-mockup/`:
- **Speed dial** (from his "Speed Tile Proto"): segmented arc of ground speed, airspeed estimate pointer, wind arc,
  trim mark and full-bar band from his polar, speed-to-fly diamond, "SLOW" orange tile below 24 km/h airspeed estimate
  (a cue only: no sound, never the word stall; airspeed is estimated from the wind). Proposed home: Glide page, replacing
  the ground speed and speed-to-fly tiles, and a "Speed dial" box for custom pages.
- **Wind and direction ring** (idea from Orca sailing displays he sent): track-up compass, yellow wind marker with
  speed in the corner, T for take-off, G for goal or next turnpoint, **vario in the centre** (his request) with the
  disc filled in lift from +0.3 and in strong sink below -2.5 (same rule as the Thermal page). Box for custom pages,
  maybe a small one on the Map page; does not replace the thermal assistant.
- **Colours:** he rejected rule-based options (colour blindness, sunlight, Glacier) as "shit options" and asked for
  pure eye candy for adventure sports. Six looks made: Golden hour, Aurora, Lava, Stratos, Canopy, Dune. He has not
  picked one yet. Then he asked what a Suunto / Sports Tracker inspired version would look like: "Sport-watch style"
  board (black, condensed numbers, hairline grid, five climb zones, after-flight summary with track coloured by zone).
- Other ideas offered from Orca, not mocked up: faint trend line behind big numbers in custom boxes; a sub-second
  "dial draws itself" start animation (off with reduce motion); one colour per value; instruments beside the map on a
  sideways phone (asked whether he flies with the phone sideways: no answer yet).
- Rule kept: inspired by other apps, never copied (no other company's look or names in the app).

**Chat 15, 27 Dec 2026 (research only, no app code changed):** the owner said the chat-14 mockups are "fairly good"
but "missing a whole new edge", "the killer thing that will make it look more desirable to the audiences". Agreed way
forward, three steps: (1) research, then one short page with 3 or 4 big ideas, each with a picture, and he picks one;
(2) design only that one properly, with movement and the share picture; (3) spec on paper, then build.
- **His answers:** the audience is everyone (simple enough for new pilots to want it, configurable enough for
  competition pilots, Instagram for publicity). Desirable everywhere, publicity matters most, and "if the product is
  good then it will sell itself". Products that give him the feeling: Strava (market leader), the Sports Tracker
  interface, the Orca marine computer. He is happy to drop the usual grid of numbers if the new idea is clearly better.
- **Strength he chose for this work:** Fable at extra effort with ultracode on (multi-agent workflows). The web-reading
  agents ran one step lower (high); thinking steps (gap check, summary, and later ideas and judging) at his full setting.
- **Research done** (16 agents, 68 minutes, none failed), all in `docs/research/edge/`: `00-brief.md` (his question,
  his answers, the rules any idea must respect), ten lanes `01` to `10` (free-flight apps, sport apps, instruments from
  other fields, games and TV sport graphics, showing the air, what gets shared, brand identity, pilots and the limits of
  the air, data art and what Compose can draw, an audit of Garud itself), four gap lanes `11` to `14`, and
  **`SUMMARY.md`: read this first**. Lane 11 checked the "nobody does this" claims against about 500 release notes from
  26 apps and overrules lanes 01 to 10 where they differ. Screenshots were working files and were not kept.
- **What it found, short:** every flying app is the same picture (map, climb-coloured track, thermal dots, boxes of
  numbers), and navy or black with orange is the genre's default colour. The chat-14 boards were well-made versions of
  known instruments where only the paint changed, and none used what only Garud has (the body, judgement, the eagle).
  Features are not an edge: 3D replay, share cards, photo stickers, year recaps, badges, raw pulse in flight all shipped
  at rivals, most in the seven weeks to 25 Dec 2026. Loved products own ONE shape used in three places: live, after, and
  in the share. Free flight has none. In the air it must stay quiet (sound plus one glance, no decorative motion); the
  spectacle belongs after landing and in what is posted. Open ground: the pilot rather than the flight (state against
  their own normal, a check of the pilot before take-off, pride in a good decision), the air this pilot measured as one
  honest picture, and Garud's own mark on the pilot's own photo.
- **Nine territories for the idea team** (summary section 5, unranked): A the air you flew; B the flyer, not the flight;
  C calm under visible pressure; D the flight as a broadcast; E one mark that travels; F the situation in one picture;
  G the quiet instrument; H judgement as status; I the guided group.
- **Limits any idea must meet** (summary section 4): it must work with no pulse sensor (most flights will have none,
  the owner has no chest strap, and no real flight with pulse has been recorded yet); say "pulse" and "raised for you",
  never "stress" or "fear" in public; nothing rewards more height, distance, hours or risk; no 3D terrain engine and no
  video export exist today; red stays for SOS.
- **Flagged in today's app, not acted on (owner to decide):** the icon's orange on navy is the genre default, so it does
  not stand out in a row of flying apps; the app uses red for tense, sink and airspace although red is meant for SOS
  only; the "high · breathe out" tile above 140 bpm would fire for every pilot at every take-off (lanes 10 and 12).
- Not done here: the owner's reports on 0.1.74 and 0.1.69 did not come; no look picked; speed dial and direction ring
  not decided (the research suggests they are not the edge, so hold them until he has picked a big idea).

**Chat 16, 27 to 28 Dec 2026 (ideas and pictures, no app code changed):** the owner wrote "go ultracode", so steps
1b and 1c ran.
- **1b, ideas (one workflow, record in `docs/research/edge/15-ideas.md`):** seven idea writers (publicity, new pilot,
  competition pilot, the Garuda identity, the body, the air, a contrarian) wrote 21 ideas; merged into 15 candidates;
  judged on desire, flyable and safe, buildable, the owner's taste, and a fresh web check of rivals; a selector kept
  four; three sceptics attacked them (would he shrug, does it break a rule, does it exist already); the lead kept
  **three** and withdrew the fourth (Leave Your Shadow: it leans on height above ground, the phone's weakest number).
  Letters kept from the round, there is no C:
  - **A, Seen From Below:** the icon's eagle is the flight instrument (folded, drawn, level, open, driven by climb
    averaged over 3 s) and draws the flown line, side-on, on the pilot's own photo. The only idea that changes the
    flight screen. "Look up" (the line over the real hill in a photo) is an unproven second stage. About 3 to 4 weeks.
  - **B, Printed By The Wind:** after landing the ground is printed in three flat tones by the measured wind. Bold at
    Bir, plain at Kerio (both rendered from real elevation tiles). Flight screen plain. About a month. Must be put
    beside XCSoar's wind shading before anything is promised.
  - **D, The Carabiner Click:** hold "I have checked" (you, day, kit), a carabiner clicks shut, opens on landing; a
    landing plate, a mark on the photo, a tour rack. A ritual, not a picture; flight screen plain. 1 to 2 weeks.
  - The round's order of confidence: A, then D, then B. D's two holds and its click can sit under A without the
    carabiner. The record also lists "supporting layers" worth adopting whichever idea wins (one rule for closing
    moments, "Not today." card, photo picker, findings rewritten around timing and margin instead of maxima).
- **1c, pictures:** one board per idea (1600 x 1500: in the air, after landing, what gets posted, the mark at coin
  size, and a lower row with the plain day and other states), each built, looked at by an art director and a rules
  checker with fresh eyes, then finished. Canvas "Garud big ideas": https://claude.ai/artifact/UoTBsA3jJe7FYVQe8FPPYx.
  **The owner's short page: https://claude.ai/artifact/NyC5ZSQejVhoJxoD2zg7GQ** (three ideas, three pictures each, one
  line on why and one on the risk, and my view that A answers what he asked for). Copies, tools and a guide:
  `docs/design/big-ideas/` (its README lists the known weak points of each board).
- Four stand-in flying photos were made with Canva (no vidIQ credits spent); making them left four throwaway one-photo
  designs in his Canva account. The owner said to use the Canva photos for now; he may send his own later.
- A usage limit stopped the first workflow once; it was resumed with nothing lost.
- **He has not picked yet.** His reports on 0.1.74 and 0.1.69 did not come.

**Chat 17, 28 Dec 2026 (owner's decision, overrides the "Next (chat 17)" list below):** he asked why he got three
options when the aim was a product that stands out "in all aspects", and was unhappy that the research and idea
rounds used about 70% of his weekly Fable limit. Decisions:
- **A, B and D are parked, not picked.** They stay saved (`docs/design/big-ideas/`, the two artifact links above).
  Instagram and publicity come **last**.
- **Focus now: point 1 (simple enough that a new pilot wants it) and point 2 (configurable enough for competition
  pilots).** Read of the code (28 Dec 2026), which corrects what chat 17 first told him:
  - Point 1 is the real gap. `Prefs.pilotLevel` (student, new, club, cross-country, competition) exists but only
    drives the game and discovery; it is asked in Settings, not at welcome. Every pilot gets the same home (12 tiles in
    Morning, including Variability, Sleep and Thermal window that show a dash without data) and the same flight pages.
    57 features, about 50 screens, one long Settings page with polar and MacCready beside the basics.
  - Point 2 is mostly built: tasks (start gate, ESS, cylinders, goal line, optimised route, QR and xctsk import,
    waypoint files), live XC score, speed to fly, airspace warnings, page order, three custom pages of boxes,
    external vario, live tracking, volume keys, glove mode. Missing: Garud's own IGC has no security record (so
    competitions and XContest will not accept it; needs outside approval), only 19 box values and a fixed 2-column
    grid, no automatic thermal/glide page switch, no sideways screen, no one-tap competition setup, no way to save or
    share a setup.
  - **Plan given to him (waiting for his yes):** build 1, "starter Garud": ask "Your flying" on the welcome cards; a
    short starter home and one simple flight page for student and new pilots; body tiles only when a strap gives
    data; Settings split into basics and advanced. Build 2, competition setup: one-tap preset, more boxes (time to
    start, distance to ESS, glide needed to goal, task speed, last thermal, nearest airspace). Build 3: free layout,
    auto page switch, sideways, save and share a setup. Alongside: the signed IGC, which depends on outside approval.
- **Build 1, "starter Garud", done (28 Dec 2026, owner said "Go ahead with starter Garud"; build 0.1.84, commit e0048ff;
  the docs push after it makes 0.1.85 with the same app).** One chat, no workflow, medium effort.
  - Rule in `data/Starter.kt`: `pilotLevel` "student" or "new" is a starter; "" (Auto) and the rest keep the full app,
    so installs from before look the same. Nothing is locked; anything the pilot arranged by hand is kept.
  - Welcome is now 4 cards; the third, "Your flying" (`YourFlyingCard` in `ui/WelcomeScreen.kt`), sets the level.
  - Home: `BentoLayouts.starter` (Start flight, Go or no-go, Wind, Checklist, Last flight; landed: Your flight, Start,
    This month, Last flight). `withPulse` adds the Pulse tile once a strap is connected. Used only when no layout is saved.
  - Flight: new page `FlightPage.SIMPLE` (tab "Flight", fixed boxes: Climb, Altitude, Ground speed, Way back, Flight
    time, Wind), then Map; `FlightPagesSetup.decode(text, pilotLevel)` gives it when nothing is saved. New box
    `BoxValue.WAY_BACK` (goal or landing field if set, else take-off: distance and within glide / tight / out of
    glide), also offered on custom pages.
  - Settings: "Your flying" is the first section (moved out of Trophies and learning). For starters wing and polar,
    external vario and altimeter, low-power mode, airspace and terrain, live tracking, watch or ring, in-flight
    controls and flight pages sit behind "More settings".
  - 847 unit tests pass (6 new, `StarterTest`), lint clean, screens checked with Paparazzi (removed again).
  - Known, left as is: the starter checklist still lists "Strap on" and the Start tile says "strap" without one.
  - To see it on a phone that already has Garud: Settings, Your flying, pick Student or New; then on home, Edit,
    "Reset this layout" for each moment, and Settings, More settings, Flight pages, "Reset to the standard pages".
  - **Next:** his report on it; then build 2 (competition setup and more boxes), build 3, and the signed IGC.
- **Build 2, competition setup, done (28 Dec 2026, owner: "Go ahead with build 2 and add mockup data for everything
  like you've had in previous builds"; build 0.1.86, commit 732a1ee; the docs push after it makes 0.1.87, same app).**
  - Seven new `BoxValue`s for custom pages: Time to start (counts down to the gate, then up since the start), Distance
    to end of speed (`routeTo` over the optimised route), Task distance left, Glide needed to goal, Task speed (route
    covered since the start over time; `TaskLive.startLeftM` is recorded by `record/TaskWatch.kt`), Last thermal,
    Nearest airspace (`nearestAirspace`, sideways distance only, from `SafetyFeed.airspaces`).
  - `FlightPagesSetup.COMPETITION`: Task, Custom 1 with eight race boxes, Thermal, Glide, Map. One tap in Settings,
    Flight pages, "Competition setup" (with a confirm), and the starting pages for `pilotLevel` "comp" when nothing is
    saved. The custom page's tab still reads "Boxes 1".
  - Mock data (`data/DemoTask.kt`): a simulated flight with no task of the pilot's own flies "Sample task" (2 km exit
    start round the Kerio launch with a gate two to three minutes after the start, TP1 7 km east, end of speed and
    goal 13 km east); with no goal set the flight screen uses "Sample goal"; "Sample airspace" is drawn north-east
    of the line and feeds the box, never a warning. The sample task is saved with the sample flight.
  - 852 unit tests pass (5 more, `CompetitionSetupTest` in `StarterTest.kt`), lint clean, page checked with Paparazzi.
  - Not done: he has not tested 0.1.84 or 0.1.86 on the phone. Build 3 (free layout beyond the 2-column grid,
    automatic thermal/glide page switch, sideways screen, save and share a setup, own names for custom page tabs)
    and the signed IGC application are next, after his report.
  - Build tools in a cloud chat: Android SDK via cmdline-tools into `/opt/android` (`platforms;android-35`,
    `build-tools;35.0.0`), `ANDROID_HOME=/opt/android`, and the Maven mirror init script from section 7 (remove
    `repo.maven.apache.org`, mirror first). About ten minutes to set up; tests then run in about a minute.
- **Build 3, own layouts, done (31 Dec 2026, chat 18; owner: "I want to proceed with the build"; build 0.1.88, commit 3f580be; the docs push after it makes 0.1.89, same app; one chat, no workflow).**
  - **Free box layout:** a row of a custom page is six columns; a box is a third, half, two thirds or the whole row
    (`PageBox.span` 2, 3, 4, 6) and short, normal or tall (`PageBox.units` 1, 2, 4). Boxes fill rows in order; the page
    holds eight half rows (`PageGrid.MAX_UNITS`), so every older layout reads and looks as before. Stored text: `@2`
    and `@4` after a box, then `_` short or `^` tall. A box too low for label over value (under 46 dp) shows a one-word
    label and the value on one line (`BoxSizing.shortLabel`, `lineValue`). Editor: Width and Height rows per box; a
    size with no room is greyed.
  - **Own names for custom page tabs:** `FlightPagesSetup.names` (12 characters, section `names:a|b|c`), a field at the
    top of the box editor; `tabOf` and `labelOf` are used by the tabs and the page list.
  - **Automatic page:** `Prefs.autoPage` (off by default; Settings, Flight pages, "Switch pages by itself"). Circling
    (`FlightPhase.CLIMBING`) opens Thermal; 20 s after the last circling fix the pilot is back on the page they came
    from, or Glide. Only the change of phase moves the page, so a page swiped to by hand is left. Pure rule in
    `AutoPage` (data/FlightPagesSetup.kt), wiring in `LiveContent`.
  - **Sideways:** `Prefs.sideways` (off by default, "Phone held sideways"). Only the flight screen turns
    (`SCREEN_ORIENTATION_SENSOR_LANDSCAPE`, set in `LiveScreen`, upright again on leaving; `MainActivity` now handles
    the turn itself through `configChanges`, so nothing restarts). Sideways the tabs and the hold button share one
    row; custom, Simple and competition pages stand as two columns of rows (`SidewaysLayout`); Thermal, Glide and Task
    put the big tile left and the rest right (`PageSplit`), the right side scrolling when it is higher than the screen;
    Vario and Map fill the room.
  - **Save and share:** `SetupShare`: up to six named setups in `Prefs.savedSetups` (Save, Use, Remove), "Send these
    pages to another pilot" (share sheet, a line starting `garud-setup:`), "Load a setup someone sent" (paste the
    whole message).
  - 858 unit tests pass (6 new, `Build3Test`), lint clean. Checked as pictures with Paparazzi (removed again): free
    layout upright and sideways, competition page, Thermal, Glide, Vario and Simple sideways, the box editor, a small
    phone. **Not checked as pictures:** the Save and share tile, the Task and Map pages sideways, the armed card
    (it stays upright). **Not checked at all without a phone:** the turn itself, and the notch or camera hole sideways.
  - Known, left as is: sideways the Glide page's right side scrolls (take-off tile below the fold); the automatic page
    also leaves the Map page when circling starts; the competition preset does not switch the automatic page on.
- **Cost rule:** no multi-agent workflows unless he asks, and tell him first roughly how heavy a run is. Work in one
  chat, one piece at a time, at a normal effort setting.

**Wave 8 started (31 Dec 2026, chat 18; owner put the CIVL letter off and said yes to "end-of-tour report with
accessibility"; one chat, medium effort, no workflow):**
- **8.2 End-of-tour report.** Tour, "My tour report" (`ui/TourReportScreen.kt`, `Screen.TourReport`, logic in
  `data/TourReport.kt`). Made on the pilot's phone from the flights that carry a tour tag (`FlightFiles.readTour`);
  no service, no signal. Shows totals (flights, days, airtime, distance, highest), the best flight (furthest from
  10 km, else longest from 20 min, else highest), progress (stress from pulse, first half of the tour's flights against
  the second, half a step on the 1 to 5 scale counts; the pilot's own confidence rating first to last), the flight
  list (tap opens the debrief), "Share my tour report" (text), and "How was the tour?": words for the guide, a switch
  "They may publish this" (first name only), sent through the share sheet, so no address is stored in the app. A guide
  also gets "Ask the group for their reports". In demo mode with no tour flown it shows an invented Kerio tour
  (`TourReports.sample`), marked "Sample tour". Several tours: chips for the newest three.
- **8.7 Accessibility.** (a) Settings, In flight, "Colour-blind-safe colours" (`Prefs.colourSafe`, `SafeColours` in
  `ui/GloveUi.kt`): lift blue and sink orange on the flight pages, and the stress and climb colour scales run blue,
  grey, orange. (b) Font size: the app follows the phone's font size up to 1.3 times (`MainActivity`); the flight
  screen keeps its own sizes (`LiveScreen`), since it fits text to the room. (c) Screen reader: each flight box and
  the Thermal page's big tile are read as one thing with name, value and unit; the page switches say their page.
  **Not done:** a screen reader pass over every screen (about 55 labels existed before; home tiles, maps and charts
  were not audited), and no check with TalkBack on a phone.
- 866 unit tests pass (8 new, `TourReportTest`), lint clean. The report was checked as pictures at normal and 1.3
  font size, light and dark. Not checked as pictures: the colour-blind colours, the Tour screen's new button.

**Signed IGC application prepared (31 Dec 2026, chat 18): `docs/IGC_SIGNING.md`.** Route: ask CIVL for a three-letter
code (ask for XGR), then build the G record and a `vali-xxx.exe` checker for the CIVL Open Validation Server, which
XContest uses. The request text for the owner to send is in section 4 of that file. **Fault found:** Garud writes
`AXGDGARUD`, and XGD belongs to GPSDump; change `Igc.A_RECORD` when CIVL allocates a code, not before. fai.org and
vali.fai-civl.org could not be read from the cloud box, so the official pages are unconfirmed (marked in the file).
Waiting on: the owner sending the request, and CIVL's answer.

**Chat 19, 31 Dec 2026: 8.1 flight page on the web, built (build 0.1.93; one chat, medium effort, no workflow).**
- **What it is.** From a flight's debrief (or its Share card screen), "Flight page on the web" opens a new screen
  (`ui/WebShareScreen.kt`, `Screen.WebShare`). The pilot presses "Put this flight on the web" and gets a link,
  `https://paraglidingatlas-maker.github.io/Garud/flight/#<12 characters>`, to share, copy or open. Anyone with the
  link sees the page in a browser: the track on a map, the height line, four numbers (airtime, distance, highest,
  best climb), and a "Get Garud" button. With pulse on the flight the track and the line are coloured by pulse
  (the app's blue, violet, red; blue, grey, orange if the pilot uses colour-blind-safe colours) with up to five
  numbered "where the pulse rose most" moments; a Pulse / Climb switch changes the colours. With no pulse the
  page colours by climb, so it works without a strap. A sample flight's page says "Sample flight".
- **Where a shared flight is stored (decided here):** in the owner's Supabase project, new table `flights`, as the
  page's content built on the phone (track thinned to at most 1200 points, heights, climb, pulse level 0 to 100,
  moments). Nothing is sent until the pilot presses the button. Two switches: "Show my name" and "Show where my
  pulse rose" (both on when there is a name and a pulse; "Update the page" changes them later and keeps the link).
  **Removing:** "Remove from the web" on the same screen (the link stops at once); deleting the flight removes its
  page too; without signal the removal waits and runs when the app next opens (`WebShareStore.flush`); and the
  service removes a page by itself 12 months after it was last put up. The phone keeps each page's id and write
  token in the "garud.webshare" preferences file, which is in no backup and not in the export zip, so a page made
  on a phone that is then lost or reset can only run out after its 12 months (or be deleted by the owner in Supabase).
- **Public words:** the page says "pulse", "calm" and "raised", never "stress", "tense" or "fear" (the limit from the
  edge research), and "not a health measure".
- **Service:** migration `garud_flight_pages` applied to the live project (the owner's "build" was the go-ahead;
  it only adds): `share_flight`, `get_flight`, `delete_flight`, limits 200 new pages an hour, 5000 in all, 200 000
  characters a page, error `no_flight`. Mirrored in `backend/supabase/schema.sql`, tested in `test.sql` on local
  PostgreSQL 16, and checked from outside with curl on the live project (share, read, wrong token refused, delete,
  table closed).
- **Web:** `web/flight/index.html` (the page), `web/garud.css` (shared look), `web/get/` ("Get Garud": what Garud
  is, "being tested, not on Google Play yet", a link to paraglidingatlas.com; `web/get/config.js` has `playUrl` and
  `testUrl`, both empty, which turn on a Google Play button or an "Android test version" button). The live viewer has
  the same "Get Garud" tile. There is **no tour viewer on the web** (the guide's view is in the app), so no button
  there. `web/index.html` now opens `get/` instead of `live/`.
- 876 unit tests pass (10 new, `WebShareTest`), lint clean. The pages were looked at in a browser with invented data
  (phone width light and dark, wide, the "no longer shared" state); the share screen with Paparazzi (removed again).
  **Not checked:** a real phone putting a real flight up end to end (the phone-to-service call is the same code path
  as live tracking, and the service was checked with curl); link previews in WhatsApp and similar show a fixed title
  and no picture.
- **A sample page is on the web** for him to look at (made by chat 19 with invented data, no name, marked Sample):
  https://paraglidingatlas-maker.github.io/Garud/flight/#samplerj296i . Its write token was not kept; it runs out on
  31 Dec 2027, or delete it with the Supabase tools: `delete from public.flights where id = 'samplerj296i';`.
  The public page and `get/` were opened in a browser after the publish and work.
- **Open for the owner:** (1) whether "Get Garud" may offer the Android test version to anyone with a link
  (fill `testUrl`), or stays as it is until Google Play; (2) the 12 months; (3) pulse shown by default.
- Build tools this chat: as in "Build tools in a cloud chat"; PostgreSQL 16 was already in the box
  (`service postgresql start`, then `test.sql` as user postgres).

**Chat 20, 31 Dec 2026: 8.4 accounts and cloud sync, built (owner: "Go ahead with 8.4 accounts and cloud sync"; one
chat, medium effort, no workflow). Spec with every rule: `docs/specs/8.4.md`.**
- **What it is.** Settings, "Account and cloud" (`ui/AccountScreen.kt`, `Screen.Account`). Optional: Garud works
  fully without it and nothing leaves the phone before sign-in. Sign-in is the email and a one-time code (no password,
  no link). Signed in, every real flight (never samples) is copied as one zip, in the export zip's form, to a private
  storage bucket in his Supabase project (EU), plus the settings bundle (switch, on). The phone stays the master copy.
- **Rules decided here:** sync runs only with Garud open, on the ground (never recording or armed), and on Wi-Fi unless
  "Only on Wi-Fi" is off or the pilot presses "Sync now". A flight deleted on a signed-in phone is removed from the
  cloud and marked, so no other phone brings it back; nothing in the cloud ever deletes or changes a flight on a
  phone. A flight in the cloud that is not on the phone comes down (new phone). Edits on two phones are not merged.
  Settings come down only on "Get my settings from the cloud" and merge like "Restore settings too".
  Limits: 25 MB a flight zip (made again without voice notes and accelerometer peaks if larger), 100 MB a pilot
  (lowered from 300 after the review), 800 MB for everyone together (the free plan has 1 GB).
- **Delete, both ways (Google Play's rule):** in the app, "Delete my account and cloud data"; on the web,
  https://paraglidingatlas-maker.github.io/Garud/account/ (`web/account/`: sign in with a code, see what is kept,
  download a flight, delete everything by typing DELETE). Flights on the phone stay.
- **Flight pages (8.1) and the account:** signed in, pages put on the web are tied to the account, earlier ones at the
  next sync; the Account screen and the web page list them with "Remove", so a page can be removed from a new phone.
- **Service:** migrations `garud_accounts_cloud` and `garud_accounts_deleted_token` applied to the live project
  (additive): table `cloud_flights`, column `flights.owner`, bucket `flights`, four storage policies (the first
  policies in the project), functions `cloud_list`, `cloud_put`, `cloud_remove`, `cloud_room`, `claim_flight`,
  `my_flight_pages`, `delete_my_flight`, `delete_my_account` for signed-in users only. Mirrored in
  `backend/supabase/schema.sql`, tested in `test.sql` (which now makes stand-ins for Supabase's auth and storage), and
  checked on the live project from outside with curl and two throwaway users made by SQL: own files only, another
  user refused, wrong names and types refused, token renewal, deletion. A gap found and closed: a deleted account's
  token could still upload for an hour. The test users were deleted again; the project has no users.
- **App code:** `data/Account.kt` (session, `AccountApi`, `SupabaseAccountApi` over plain HTTPS, `AccountStore` in the
  preferences file `garud.account`, which is in no backup), `data/CloudSync.kt` (`Cloud.plan` is the pure rule;
  `CloudSync.run` the run; started from `MainActivity`), hooks in `FlightStore.delete`, `WebShareStore`
  (`all`, `forgetPage`) and `ui/BackupScreen.kt` (`settingsBundle`, `restoreSettingsZip`).
- Build **0.1.98** (`test-98`; 0.1.96 was the same before the review's fixes). 891 unit tests pass (15 new, `AccountTest`), lint clean. The Account screen was checked as pictures in six states,
  light and dark (Paparazzi, removed again); the web page in a browser against the live service, including a download
  and a full delete.
- **Not checked:** sign-in by emailed code end to end (no test inbox: the test users signed in with a password set by
  SQL, which the app does not offer), and the sync on a real phone. Sync logic is covered by the pure plan's tests and
  the live service checks, not by a run of the two together.
- **Owner set-up before he can sign in (asked in chat 20):** in Supabase, Authentication, Email templates, add
  `{{ .Token }}` to "Magic link" and "Confirm sign up" (without it the email carries a link and no code). Until an
  email sender (custom SMTP) is connected, only the email address of his own Supabase login can receive a code, a few
  an hour: fine for his tests, needed before other pilots.
- **Open for the owner:** the email sender before release; a privacy policy page (Play asks for one; the account page
  is the deletion link); the limits above; whether mobile data should be allowed by default.
- **Security review done (owner said yes):** one second agent, cold. No way found to reach another pilot's data.
  Its fixes are in (migration `garud_accounts_review_fixes`; list and what was knowingly left at the end of
  `docs/specs/8.4.md`).

**Chat 21, 31 Dec 2026: 8.3 guide and school dashboard, built (owner: "Continue with the build", then picked 8.3 from
the four pieces left; one chat, medium effort, no workflow). Everything in `docs/specs/8.3.md`.**
- **What it is.** On top of tour mode. Guide view, a pilot, "Readiness, flights and sign-offs": the pilot's readiness
  of today, the flights the pilot shows, a flight review where the guide pins comments to moments (touch the height
  line), and skills to sign off. Pilot: Tour, "What your guide sees", two switches (flights, readiness), both off
  until switched on, per group; the guide's comments show on the flight's debrief and sign-offs in the licence
  logbook. The sample group (demo mode) has invented flights, comments and sign-offs to try.
- **Service:** migration `garud_school_dashboard` applied to the live project and checked from outside with curl.
  The guide's copy of a flight goes when the pilot switches off, leaves, or the group ends; what the guide wrote
  stays on the pilot's phone (`files/school.json`).
- 903 unit tests (12 new), lint clean, screens checked as pictures. **Not checked:** two real phones end to end; the
  touch on the height line; no second-agent security review (offer it: about the size of the 8.4 one).
- **Owner asked mid-build (not built, answer given in chat):** how to add FLARM / FANET or similar so a pilot is
  more visible to nearby aircraft and controllers. Short answer given: a phone cannot transmit FLARM or FANET (they
  are radio on 868 MHz, FLARM is licensed); the routes are (1) position to the Open Glider Network and SafeSky over
  the internet from the live tracking Garud already has (other aircraft with SafeSky or an OGN display see the
  pilot; needs signal; SafeSky and OGN each need an agreement or registration), (2) reading a FANET+/FLARM device
  the pilot carries (Skytraxx, XC Tracer Maxx, SoftRF, Stratux-like) over Bluetooth to show nearby traffic and to
  let the device do the transmitting, (3) nothing reaches controllers except a real transponder or ADS-B out, which
  a paraglider app cannot be. He has not decided; if he says go, start with (1) OGN/SafeSky upload and (2) traffic
  from a Bluetooth FANET/FLARM device (Garud already reads Bluetooth varios in `record/ExtVario.kt`).

**Chat 22, 31 Dec 2026 (owner: "kenya tour isnt happening, everything remains free for now, build as much as you can wave 8 by yourself without asking me again").**
- **Owner decisions:** FLARM / FANET, OGN and SafeSky are dropped ("forget flarm and fanet thing"): do not raise them
  again. The Kenya tours of January and February 2027 are **not happening**: no test flights from them. **Everything
  stays free for now**: 8.5 Pro is not built and is not to be offered again until he raises money. He does not want to
  be asked before each Wave 8 piece: build, then report.
- **8.8 iPhone groundwork, built** (`docs/specs/8.8.md`): new `:shared` Kotlin Multiplatform module with the flight
  model, the flying maths, the IGC code and the translation table, about 5,500 lines, compiled for Java (the app),
  native Linux (run in CI as the proof that it needs no Java) and declared for iPhone. Java calendar and formatting
  classes replaced with plain Kotlin (`UtcTime`, `zeroPad`).
- **8.6 languages, mechanism and German built** (`docs/specs/8.6.md`, read it before touching texts): every text goes
  through `tr("English")`; a language is one file in `app/src/main/assets/lang/`; Settings has a Language section
  ("Phone" or a language; the app restarts to change, never during a recording); plurals are two texts (`trn`);
  dates and the voice follow the language. **German is complete** (3,017 texts, by Claude, not yet read by a
  German-speaking pilot). A phone set to German now opens Garud in German.
- **Rule for new code from now on:** write texts as `tr("...")` with `{0}` for values (or run
  `python3 tools/l10n/wrap.py wrap`, which marks them), never glue a sentence from pieces, and use `trn` for counts.
- 910 unit tests (7 new in `LanguageTest`), 6 shared tests on Java and native, lint 0 errors. Checked as pictures in
  German: Thermal, Glide, strap, welcome. **Not checked:** any other screen in German, the language switch and restart
  on a phone, the German voice.
- Build tools this chat: as before (`/opt/android`, the mirror init script). The first native build downloads the
  Kotlin/Native compiler to `~/.konan` (a few minutes); `gradle.properties` has
  `kotlin.native.ignoreDisabledTargets=true` so the iPhone targets do not fail the build on Linux.

**Chat 23, 31 Dec 2026 (ran by itself from the handover, then the owner wrote in).**
- **8.6 languages finished:** French (3,006 texts, build 0.1.106), Italian (3,012, build 0.1.107), Spanish (3,034)
  and Norwegian bokmål (3,015) are in `app/src/main/assets/lang/`, each written by Claude, none yet read by a native
  pilot. Terms per language are listed in `docs/specs/8.6.md`. No code changed. The Android SDK was not installed in
  this chat's cloud box: the `LanguageTest` rules were run in Python (`holes`, number formats, spaces, em-dash, the
  three sentence starts) and CI ran the real tests on each push (green for French and Italian; check the runs for
  Spanish and Norwegian first thing).
- **Owner, new decision (31 Dec 2026): "from now on all builds will come with demo data and you can use my user as
  the first one".** He sent his whole flight library and answered the questions:
  1. Publishing his real flights in the public app: yes. 2. Name shown: **Aninder Singh**. 3. Places to hide: none.
  4. Which flights: **all of them**. 5. Wing: leave blank. 6. Licence: **IPPI 5**. 7. Invented pulse: only on the
  demo flights (marked as invented, as today's samples are). 8. How the demo opens: "you decide". 9. Library storage:
  he thought private repositories cost money and said public; told him private is free, made it private, he can
  switch it.
- **The library:** private repository `paraglidingatlas-maker/garud-flight-library` (attach it with `add_repo`, read
  access is enough). 388 IGC files, 2020 to 2026, one folder per year, all from a MipFly vario (Aeromigo export of
  31 Dec 2026, with its `flights.json` index: start, end, fixes, max height, take-off position per flight). No pulse
  and no wing name in any file ("not recorded"). 121 files have a G record. Take-offs: about 75 at Bir, about 140
  around Oslo (several sites), Bassano, Krushevo, Sopot, Mexico (19.9, -103.7), Interlaken, Tenerife, Granada,
  Mallorca and others. Raw recording time is 735 h because nine files run 19 to 24 h (vario left on): trim those to
  the flight. 28 files start at 0,0 (no fix yet): skip the leading points. He counts about 500 h and 400 flights.
- **Plan told to the owner for the demo (not built yet, chat 24 builds it):** all 388 flights appear in the demo
  logbook under "Aninder Singh", IPPI 5, tracks thinned (a point every few seconds) so the app grows by about
  10 MB, not 40; the left-on recordings trimmed; invented pulse only on these demo flights and marked so; present
  from the first start, removable in Settings (Demo), replacing the three invented sample flights. Still to settle
  in a short spec (`docs/specs/demo.md`) before building: whether demo flights stay marked "Sample" and never count
  for trophies (today's rule; keep it unless he says otherwise), how the existing sample-flight code
  (`Add sample flights`, demo mode, the simulated flight) changes, the asset format (thinned IGC against a compact
  binary), start-up time with 388 flights in the logbook, and that cloud sync never copies them.
- **Use of the full library outside the app:** a test set for thermal finding, the XC score, trophies and the
  season story against 500 real hours. Nothing from it goes into the public repository except the thinned demo
  tracks.

**Chat 24, 31 Dec 2026 (ran by itself from the handover): the demo flights, built. Spec: `docs/specs/demo.md`.**
- CI for Spanish and Norwegian was green (builds 0.1.108 and 0.1.109).
- **What it is:** every build now comes with the owner's own logbook as demo data: **367 real flights, 2020 to 2026,
  about 476 h**, under "Aninder Singh (IPPI 5)", wing blank. Added by itself on the first start, in the background,
  newest first; marked Sample; removed and brought back in Settings, Demo. They replace the three invented sample
  flights (`DemoFlights.addSamples` is gone; the simulated flight stays).
- **Rules:** still ids `demo-`, so every sample rule holds (no trophies, currency, gear, passport, cloud). Real
  track, invented pulse (`DemoPulse`), said so on the debrief. No IGC file kept, so no IGC share or XContest upload
  of a demo flight. A demo flight's web page carries his name, not the phone owner's. Never added while recording.
- **How:** `tools/demo/build_demo.py <library> app/src/main/assets/demo/flights.zip` trims each recording to its
  moving part and keeps a fix every 3 s (the landing rule needs 20 fixes a minute, so not 4). 21 of the 388 files
  hold no flight and are left out. Asset 6.4 MB in the app; about 36 MB on the phone once read in
  (`data/DemoLibrary.kt`, state in preferences `demo_library`). Seven new texts, in all five language files.
  `DemoLibraryTest` reads the real asset. 913 tests pass.
- **Found on the way, not fixed:** an imported IGC with a fix every 4 s or slower never gets a landing event
  (`EventDetector.landed` wants 20 fixes in the last minute; should count time covered). About 220 of his files end
  at touch-down, so they have no landing event either; their airtime is the whole trimmed recording.
- **The library** stays private (`garud-flight-library`, attach with `add_repo`). Not yet used as a test set for
  thermals, XC score, trophies and the season story against his 480 real hours: a good next use.
- Build tools this chat: SDK via cmdline-tools into `/opt/android` and the mirror init script, as before; about
  five minutes.

- Build **0.1.110** is the demo flights build (green); sent to the owner as a file in the chat (his rule now, section 2).
  0.1.111 is a docs push, same app.

**Next (chat 25), the owner's word, 31 Dec 2026: "finish points 1 and 2 and then we'll re-evaluate our strategy and take
a good look on how we stand according to industry standards". Do not ask again; build, then report.**
- **Point 1, landing for slow loggers:** `EventDetector.landed` (shared `FlightEvents.kt`) refuses a landing with
  fewer than 20 fixes in the last 60 s, so an IGC with a fix every 4 s or slower never lands. Count time covered
  instead (for example at least 6 fixes and no gap over 15 s in the window), keep live recording at 1 s behaving as
  now, add tests (`EventsTest`, `FlightImportTest`). Also think about a recording that simply ends in the air or at
  touch-down (about 220 of his files): no landing event today, the airtime is the whole recording.
- **Point 2, his 480 hours as a test set:** attach `garud-flight-library` (`add_repo`, read), build the full 1 s
  tracks with `tools/demo/build_demo.py <library> <zip outside the repo> 1`, and run thermal finding, the XC score,
  trophies (game engine) and the season story over them from a test kept out of the repo or reading a path given by
  an environment variable. Look for wrong take-offs, thermals missed or invented, odd scores, crashes, slow spots;
  fix what is wrong; write what was found in `docs/specs/demo.md` or a short `docs/research/` note. Nothing from the
  library goes into this public repository except the thinned demo asset.
- **Then stop and report**, and prepare for his strategy review: where Garud stands against industry standards
  (rival apps, release readiness, quality, testing). Offer it; he will say how he wants it.
- Send any new build as a file in the chat.

**Chat 25, 31 Dec 2026 (ran by itself from the handover): points 1 and 2 done. Note: `docs/research/library-run.md`.**
- **Point 1, slow loggers:** the landing rule (`EventDetector.landed`) now wants the last minute covered: 20 fixes, or
  at least 4 with no gap over 15 s and the height within 3 m. On import a fix every 6 to 8 s or slower read as no
  climb and standing still; fixed in `FlightImport.derive`. A file that stops at touch-down or in the air gets its
  landing at the last moving fix (`FlightImport.landedAtEnd`). Live recording at 1 s is unchanged.
- **Point 2, his 367 flights as a test set** (`LibraryRunTest`, skipped unless `GARUD_LIBRARY_ZIP` is set; references:
  Aeromigo's own figures in the library and igc-xc-score with full XContest rules, both outside the repo). Right:
  airtime 477 h against Aeromigo's 478 h, take-offs, trophies in a believable order, season stories, no crash, fast.
  **Wrong and fixed:** (a) the cross-country score had no closed-triangle factors (flat 1.4, FAI 1.6 when the gap is
  at most 5%): his total was 92.5% of the reference, now 99.8% (`XcRules` version 3; the debrief shows the factor);
  (b) five files start with a stale position, giving scores up to 6,730 km: short runs of wrong-place fixes are
  dropped on import (`withoutJumps`); (c) 277 of 367 files had no landing (above). Demo flights already on a phone
  are read in again once (`DemoLibrary.DATA_REV`).
- **Known and left:** the triangle search is under the reference by more than 2% on 14 of 362 flights (small
  triangles near a limit; needs a branch-and-bound search); one ridge flight counts as a "ride" for the game;
  top-landings inside a 1 s IGC file are often missed (whole-metre heights). All in the note.
- Build **0.1.113** (green), sent to the owner as a file in the chat. 919 tests pass (8 new). Build tools as before (`/opt/android`, mirror init script).
- **Next (chat 26): the strategy review. The owner said "Start strategy review" on 31 Dec 2026, so do not ask again:
  start it.** His words: "re-evaluate our strategy and take a good look on how we stand according to industry
  standards". Cover: (1) rival apps today (XCTrack, SeeYou Navigator, Flyskyhy, FlySkyHy-class iOS apps, Gaggle,
  XContest, Aeromigo, Burnair, PureTrack and others; look up their current state, do not rely on memory; the earlier
  research is in `docs/research/edge/` and section 5); (2) what Garud has that they lack and what they have that
  Garud lacks; (3) release readiness against store and industry norms (Play account, privacy policy, Health Connect
  form, crash reporting, accessibility, battery, phone testing: he has tested almost nothing since 0.1.84);
  (4) quality and testing (919 unit tests, no on-device or field tests, the open items in
  `docs/research/library-run.md`); (5) the strategy itself: who it is for, what to cut, what to do first, with a
  plain recommendation. Give him a short reply in the chat and the full review as one page he can read (he is not a
  developer; short, plain, honest about weak spots). One chat, medium effort, no multi-agent workflow unless he asks.
**Chat 26, 31 Dec 2026 (ran by itself from the handover): the strategy review, done. `docs/STRATEGY_REVIEW.md`;
his page: https://claude.ai/artifact/KaKrdvksmm9HddcqPpRHTg (rebuild from the file; tables stack on a phone).**
- **Verdict given to him:** not behind on features, behind on proof. About 69,000 lines, 919 tests, six languages,
  no real flight, no phone report, no other pilot. Recommendation: stop adding features; January to April for
  proving and releasing (ground check, chest strap, first flights, closed test in March or April, public in May 2027).
- **New finding:** Play has required target Android 16 (API 36) for new apps since 31 Aug 2026; Garud targets 35.
  Also missing for release: a release signing key, privacy policy page, Play forms (data safety, health apps
  declaration for the Health Connect reads, foreground location), store page, battery measurement.
- **Rivals looked up today:** XC Core (free; iPhone and Apple Watch live, Android and Wear OS "coming soon"),
  Aeromigo (Android in testing), OutDare (free, flyable verdicts with personal limits, both stores), Skyvarg (AI
  debrief now paid, about 9 to 16 euros a year), Gaggle and SeeYou prices. Burnair and PureTrack not re-checked.
- README rewritten (it still described build 0.1.3). No app code changed; no new app build needed.
- **Feature gaps (owner asked after the review: "identify features others have that we don't, XCTrack heavily"):**
  `docs/FEATURE_GAPS.md`. XCTrack read from its manual (1.0.10, 21 Dec 2026) and Garud from its code; instruments
  and other apps from makers' pages. About 40 gaps, each marked add, later or skip, with an order for when building
  resumes. Main idea: work WITH XCTrack (pick up its IGC after landing; show Garud's pulse in XCTrack through its
  outside-data box): both links untested, check first. FLARM / FANET listed once for completeness only; his
  decision to drop it stands. The page is rebuilt with `build_gaps.py` logic (markdown to one HTML page; lost with
  the scratchpad, simple to redo).
- **Owner's direction after the review (31 Dec 2026):** the aim is one app that combines everything so pilots switch
  to it. He chose to start closing the gaps now instead of the freeze the review advised; phone checks run alongside.
  He asked for a standing strategy overview updated in every chat: **`docs/STRATEGY.md`** (rule in `CLAUDE.md`; his
  page https://claude.ai/artifact/B4zQ9C4YgFwuusMWptQFtg, built by `tools/strategy_page.py`). Steps 1 to 13 are there.
  Told him honestly: full switch is realistic for new Android pilots, possible for club pilots over one to two years,
  unlikely for competition pilots for years.
- **Next (chat 27): step 1, work with XCTrack. Do not ask again; start.** First find out from XCTrack's own manual
  (xctrack.org/manual: tracklogs, connections, the "External data display" widget and `$XCTOD`, intents on events)
  (a) where XCTrack writes its IGC files and whether another app may read that folder on Android 11+ (likely needs
  the pilot to pick the folder once through the system picker; Garud's import already takes a folder), and
  (b) how `$XCTOD` data gets into XCTrack (Bluetooth, UDP or TCP sensor connection) and whether Garud can serve
  its pulse that way on the same phone. Build what is possible (auto pick-up after landing: new files in the chosen
  folder are imported and the debrief offered; pulse out if the link allows), tests, build, send the file, checklist.
  Tell him plainly if (b) is not possible. Then step 2. Chat 27 sits at the chain limit (depth 8 of 8): for chat 28
  give him the link and steps as `CLAUDE.md` says.
**Chat 27, 31 Dec 2026 to 1 Jan 2027 (one chat, medium effort):**
- **Step 1 as planned was built, then stopped by the owner.** XCTrack's manual (1.0.10) says: its Tracklogs folder is
  offered to other apps through the phone's file picker (pick once, read for good); a "UDP server" sensor on port
  10110 takes `$XCTOD,value` lines for its "External data display" box; it cannot start another app on landing.
  Built on that: folder pick-up with the pulse joined to the flight, pulse out over UDP, a small companion service,
  a "Fly with XCTrack" screen, five languages, 9 tests. **Parked on branch `claude/xctrack-link`, not on main.**
- **Owner, 1 Jan 2027: "we're replacing XCTrack".** Not a copy and not a helper: the best and most useful features
  of every app in one instrument. Long aim: Garud on dedicated hardware pilots can buy (like SeeYou Navigator on the
  Oudie), with the free app beside it. So: nothing that shows Garud's data inside XCTrack. My advice, not yet
  answered by him: keep only the flight pick-up from that branch as a "move over from XCTrack" tool (drop
  `XctPulse`, `XctLinkService`, parts 2 and 3 of the screen). Ask once; do not merge the branch without his word.
- **He pointed out that the compass existed already** in the design made from the Orca sailing display he sent
  (chat 14). It had stayed a mockup and the gap list counted "compass" as missing. **Lesson: before listing a gap,
  check `docs/design/` for his own designs.** Still only mockups: the six colour looks (he had not picked), the
  sport-watch style, the smaller Orca ideas (trend line behind big numbers, start animation, instruments beside the
  map sideways). Ideas A, B, D stay parked.
- **Built, build 0.1.119: the wind and direction ring and the speed dial as boxes** for the custom flight pages
  (`BoxValue.RING`, `BoxValue.SPEED_DIAL`; drawing in `ui/InstrumentBoxes.kt`, rules in `data/Instruments.kt`,
  `InstrumentsTest`). His word: "keep them applicable to current design and apply the visual appeal accordingly", so
  they use today's look (dark hero tile, Inter Tight, the app's green, orange, sky, pink; a soft glow on the disc in
  lift and strong sink), not the six palettes. Ring: track up, N in pink, yellow wind marker with speed and
  head / tail / from left / from right in the corner, track in degrees in the other corner, T take-off, G goal or next
  turnpoint, climb and 30 s average in the middle. Dial: 20 blocks of ground speed to 70 km/h, airspeed estimate
  pointer, wind arc between the two, trim tick and trim-to-full-bar band from the polar, speed-to-fly diamond,
  "Fly N · air N"; the tile turns orange with "SLOW" when the airspeed estimate is under 24 km/h in the air (a cue
  only, never on the ground, never from ground speed alone). Added as a whole row two rows high when the page has
  room; they shrink to half a row. Checked as pictures in light and dark. **Not checked on a phone or in flight.**
  Not done: the dial on the Glide page in place of the two tiles (the chat-14 proposal); say so when he asks.
- Build tools this chat: SDK into `/opt/android`; the mirror init script must put the mirror **first**
  (`r.remove(m); r.addFirst(m)`) or Maven Central answers 429.
- **Owner's answer on the parked work (1 Jan 2027): no tool for one app.** "We'll just have that option in import
  flights." Bringing flights in stays general, in Import flights (files or a folder, any app or vario). Step 1 is
  dropped. Branch `claude/xctrack-link` is kept only as reference: if he later wants Import flights to remember a
  folder and look there by itself, `XctPickup` and `XctLink.fresh` are the parts to reuse, named for no single app.
  Do not raise XCTrack pick-up or pulse-in-XCTrack again.
- **Next (chat 28, which the owner must start: chain limit):** his phone report on 0.1.119; then the plain boxes of step 3 (sunset, highest point, thermal gain, wind by height, height
  graph, side view, turnpoint arrival), then step 2 sound.

**Chat 28, 1 Jan 2027 (started by the owner; one chat, medium effort). His word: work through the night without
waiting for a go-ahead; he has kk7's permission (step 11 may be built); Supabase changes that only add are approved
(the connector may still ask him to confirm: then leave that piece and carry on).**
- **Step 3, the plain boxes, build 0.1.121:** eleven new `BoxValue`s. Numbers: Sunset (time, "in 2 h 10", warns in
  the last half hour), Highest point, Gain in this thermal (else the last thermal's), Flight level (needs a pressure
  setting), Track, Average XC speed, Turnpoint arrival (height over the point and clock time), Glide needed to
  turnpoint. Small drawings (`BoxValue.chart`, added as a whole row; `ui/ChartBoxes.kt`): Wind by height (200 m bands,
  arrow, bar, speed), Height graph (15 min, rising parts green), Side view (5 km ahead along the track: saved terrain,
  the glide line, airspace in the way, least height over the ground). New `data/FlightTally.kt` (fed per fix by the
  recorder, `LiveState.tally`; nothing while armed) and `SideView`. `PlainBoxesTest` (6 tests); checked as pictures,
  light and dark. Translations added in all five languages. **Not on a phone.** Left out: air pressure setting box,
  triangle potential, task summary, free text, camera and call buttons.
- **Step 2, sound, build 0.1.122:** `VarioTone.Style` (Classic as before, Soft lower with longer beeps, Sharp higher
  and quicker; strong sink is the same in all), `Prefs.varioStyle`; Settings, Sound and voice, "Vario tone", picking
  one plays a 3.5 s sample (`VarioSound.preview`, never during a recording). "Near a thermal" (`Prefs.nearThermal`,
  off by default): two quiet low ticks a second while gliding with the climb between -0.5 and +0.1 m/s
  (`VarioTone.near`). `VarioSoundsTest`. **Not heard on a phone**: pitches and loudness are a first guess.
- **Step 4, build 0.1.123:** `ThermalSpot` / `ThermalSpots` (data/FlightTally.kt): a thermal left with 50 m or more
  gained is kept (last eight, 30 min), at the middle of its fixes, and drawn on the in-flight map as a green ring with
  its climb, moved with the wind of that moment (at most 4 km) and fading (`MapMarks.thermals`, `LiveState.thermals`).
  Settings, Flight pages: "Dim the screen on a glide" (`Prefs.dimOnGlide`, off by default; half brightness after 60 s
  of gliding through the low-power dimmer, full again when circling). "Switch pages by itself" now also opens the
  Task page at the moment the start is taken (`AutoPage.onStart`). Low-battery warnings existed (BatteryPlan.ALERTS).
  `Step4Test`. **Not on a phone.** Thermals are not rebuilt after a resume, and not shown in the replay.
- **Step 11, kk7 hotspots, build 0.1.124:** `data/Hotspots.kt` (tiles `thermal.kk7.ch/tiles/thermals_all_all/z/x/y.png?src=garud`,
  rows counted from the south, zoom 0 to 12; checked against the live service from the cloud box), an osmdroid
  `TilesOverlay` under the marks in `FlightMap` (so every map), `Prefs.hotspots` (off by default; Settings, Airspace
  and terrain, "Thermal hotspots on the map"), credit "Thermals © thermal.kk7.ch" drawn bottom left, no download in
  low-power mode while recording. Tiles seen once stay in the map cache. **The layer has never been seen drawn**
  (no map in the picture tests): on the phone check that it shows, that it still shows closer in than zoom 12, and
  where the credit sits. kk7 also has a "skyways" layer (`skyways_all_all`) and month/hour variants: not added.
- Known: `gradle lintDebug` reports one error in `LogbookScreen.kt` (`produceState`, a false alarm from older work);
  CI does not run lint. A flight resumed after Android killed the app starts its tally afresh.
- Build tools: as chat 27 (`/opt/android`, mirror first). Paparazzi needs `LocalBento provides bentoColors(dark)` only.
- Builds 0.1.122 and 0.1.124 were sent to the owner as files in chat 28. Owner checklist for 0.1.124 is in the chat-28
  reply (boxes, sounds, thermals on the map in a simulated flight, dim on glide, hotspots).
- **Next (chat 29, started by chat 28; the owner is asleep and asked for work through the night: do not wait for him,
  build, then report).** In this order, one build each, sent as a file, overview updated each time:
  step 5 airspace you can trust (switch one airspace off for today; load your own OpenAir file; the "active soon"
  notice only if the data has times), step 8 landing fields in reach on the map (saved places and the site guide's
  landing fields; reach from `Glide.leg`), step 9 FAI triangle sectors and "close the triangle" (XC code in
  `:shared`), step 10 small things (tandem flag, photos on the track; the "landed safe / need a ride" status on the
  live link needs a Supabase change: he approved additions, but if the connector asks him to confirm, leave it).
  Then release work he does not need to approve: target Android 16, privacy policy and store page drafts in `docs/`.
  Not tonight: steps 6, 7, 12 (prepare the data-source options for him instead), 13, signing key, Play forms.

**Chat 29, 1 Jan 2027 (started by chat 28; the owner asleep, his word: work through the night, build, then report).**
- **Step 5, airspace you can trust, build 0.1.126** (0.1.125 was chat 28's notes push, same app as 0.1.124):
  - *Off for today:* tap an airspace on any map, "Switch off for today" in the legend (`AirspaceOff`, `Prefs.airspaceOff`
    = "date|id|id", empties itself when the local date changes). Off means: dashed thin outline, no warning, not in
    the side view. Settings, Airspace and terrain shows how many are off and switches them back on.
  - *Own file:* Settings, "Load your own airspace file": an OpenAir text file (`data/OpenAir.kt`: AC, AY, AN, AL, AH,
    DP, V X=, V D=, DC, DA, DB; airways DY left out; a block with no outline or an unreadable height is skipped and
    counted). Kept in `files/airspace/own/`, merged into `AirspaceStore.loadNear`, counts as covering its whole
    extent, works with no OpenAIP key. Ids are `own:<file>:<n>`. Classes A to G become "CTA" of that class.
  - *Hours:* OpenAIP's `hoursOfOperation` is read (`AirspaceHours`; day 0 is Monday, checked against OpenAIP's
    schema; times taken as UTC, which the schema does not state). "Always" (every day 00:00 to 00:00), sunrise,
    sunset and NOTAM entries give no hours. With hours: the legend shows them and "active now / not active now", a
    warning for a cold airspace ends "not active now by its hours" (hours never silence a warning), and
    `AirspaceSession.soon` gives a banner and a spoken line 30 minutes before an airspace within 10 km goes active,
    once per start. By NOTAM, on demand, on request: the legend says Garud cannot know.
  - `Step5Test` (12 tests). 951 tests pass. **Not on a phone, and the legend button was not checked as a picture.**
    The airspace already saved on a phone has the hours in it (the raw OpenAIP items are kept), so no new download
    is needed.
- **Step 8, landing fields in reach, build 0.1.127:** `data/LandingReach.kt` (pure): fields are every landing of the
  site guide plus the saved places that are not turnpoints of the task being flown; for each within 25 km,
  `Glide.leg` from the pilot (planning sink, airspeed, wind) gives the height left on arrival; saved terrain is sampled
  every 300 m along the straight glide line and a field behind higher ground counts as out of reach; a field with no
  height takes the terrain's. At most 14 drawn, in reach first. In-flight map only (`MapMarks.landings`,
  `LandingMark`): green disc "L" with "+320" under it, amber under 150 m to spare, grey ring otherwise.
  `Prefs.landingsOnMap` (on by default; Settings, Airspace and terrain). `Step8Test` (6 tests), 957 pass.
  **Never seen drawn** (no map in the picture tests). Known: the pilot's height is the one the app shows (GPS or
  the altimeter), compared with terrain above sea level, as the terrain warning does without the geoid step; no
  box or voice for it; not on the ground map or the replay.
- **Step 9, FAI triangle helper, build 0.1.128:** `shared/.../data/FaiSector.kt`: `isFai`, `flat` (one sector of a
  leg, traced along 60 rays from the tip of the equilateral triangle; each sector kept to its own side of the leg),
  `sectors` (both, as lat/lon), `baseLeg` (the two track points furthest apart, 3 km or more). `XcLive` gained
  `leg` (only while the best score is a free flight or nothing) and `open` (`XcOpen`: the corners of the open FAI
  triangle the scorer already found, the early track point nearest the glider, and the 20% and 5% closing
  distances); the scoring itself is unchanged (`XcScoreTest` and the library figures still pass). Map:
  `MapMarks.fai` / `FaiMarks`, violet, under the track; `faiMarks()` in `XcUi.kt`. `Prefs.faiHelper` (on; Settings,
  Airspace and terrain). `Step9Test` (6 tests), 963 pass, shared tests pass on JVM and Linux.
  **Never seen drawn.** Known: updates once a minute with the live score; the open triangle's corners come from
  the coarse search (a few hundred metres off); the sectors are for the longest stretch, which is not always the
  leg a pilot has in mind; no sectors for a flat triangle; nothing on the replay.
- **Step 10, small things, build 0.1.129:**
  - *Landed safe / need a ride:* `data/LandedStatus.kt` and `SoloLandedButtons` (ui/AfterLanding.kt): for a pilot
    with live tracking on and no tour group, two buttons on the debrief of the newest flight send `landed_ok` or
    `need_pickup` with the existing `set_state` (**no Supabase change**: the states and the viewer's words "Landed
    OK", "Needs pickup" exist since the tours). Saved at once, retried 30 min with no signal, never over an open
    crash or SOS alert, dropped when the next recording starts (`LiveFeed.start`). A tour pilot keeps the guide's
    buttons. Known: a recording still running after landing goes on sending "ground" and would write over it.
  - *Tandem:* `FlightNotes.tandem` ("tandem": true in notes.json only when set), a tile in Edit flight,
    "Tandem" in the debrief line and the logbook search. No filter chip, not in the licence PDF.
  - *Remote buttons:* `PageKeys.step` also takes media next/previous, fast-forward/rewind, D-pad left/right and
    page up/down, under the same setting as the volume keys. **Not tried with a remote**: whether Android hands
    media keys to Garud while music plays is not known.
  - *Photos on the track:* `data/FlightPhotos.kt` (`PhotoTime`, `PhotoPlace` pure; copies of at most 1,600 px in
    `<flight>/photos/` with `photos.json`; at most 40), `ui/PhotosUi.kt` (`PhotosSection` in the debrief after the
    XC score: Android's photo picker, no permission; a strip with time and height; tap to see or remove), white
    dots on the debrief map (`MapMarks.photos`, `PhotoMarks`). A photo counts when taken between 10 min before
    the first fix and 10 min after the last. The time is the camera's, with its own offset when written, else
    the phone's present time zone. Photos are **not** in the backup zip or the cloud copy.
  - `Step10Test` (5 tests), 968 pass. **Nothing of step 10 has been on a phone.**
- **Release work, build 0.1.130 (no new features):**
  - *Android 16:* `compileSdk` and `targetSdk` 36, Android Gradle plugin 8.9.1 (was 8.7.3; Gradle 8.14 as before).
    968 tests pass, `lintDebug` has no errors (the old `produceState` false alarm is gone with the newer lint).
    The app was already edge to edge with `systemBarsPadding`, uses Compose back handling, and asks for no body
    sensor permission, so nothing in the code changed. **Not run on a phone**: on his S26 check that the recording
    notification, Bluetooth, the back gesture and the screen edges behave as before. On tablets Android 16 no
    longer honours the portrait lock (phones are unaffected). Health Connect can now move to 1.1.0 stable (its
    comment in `app/build.gradle.kts` said it waited for this); not done.
  - *Drafts:* `docs/release/PRIVACY_POLICY.md` (as him, first person; three blanks: date, legal name and address,
    contact email; data is in Supabase `eu-west-1`, Ireland, read from the project) and `docs/release/STORE_PAGE.md`
    (name, short and full description, pictures needed, data safety answers, health and foreground-service
    declarations, what is still needed before a closed test). Nothing submitted anywhere.
  - **Raised for him, not changed:** with an account and "settings" on, `readiness.json` goes to the cloud; it holds
    values read from Health Connect. Play's Health Connect rules are strict about that. Safe choice: leave readiness
    out of the cloud copy. His decision.
- **Data-source options for steps 6, 7 and 12:** `docs/research/data-sources.md` (a half-hour web look; each "to
  check" is unconfirmed). Suggestions: step 6 OpenStreetMap power lines and aerialways (no permission, credit
  only; Swiss official data later; Norway's NRL is restricted to aviation actors); step 7 winds.mobi first, Holfuy
  second (both need an email), RainViewer for radar (free for small community use, zoom 7 at most since Jan 2026,
  email advised); step 12 Paragliding Earth as the base (CC BY-SA 3.0, keep it marked apart from the Atlas guide).
  Three questions for him at the end of that file.
- Builds 0.1.126 to 0.1.130 were each sent to the owner as a file in chat 29. **0.1.130 is the one to install**
  (0.1.131 is the hand-over notes push, same app).
- **Owner checklist for 0.1.130 (given in the chat-29 reply):** (1) it installs and opens on Android 16, recording
  notification and back gesture as before; (2) map: tap an airspace, "Switch off for today", it goes dashed;
  (3) Settings, Airspace and terrain: the three new switches and "Load your own airspace file"; (4) a simulated
  flight: green "L" marks with heights on the map, and after a few minutes the violet FAI sectors; (5) Edit
  flight: "Tandem flight"; (6) debrief of a real flight: "Add photos"; (7) with live tracking on: the two
  buttons after landing, then the live link shows "Landed OK".
- **Next (chat 30, started by chat 29):** wait for the owner. First his phone report on 0.1.130 (fixes before
  anything new) and his answers: the three data-source questions (`docs/research/data-sources.md`), readiness in
  the cloud copy (`docs/release/PRIVACY_POLICY.md`, note 2), the three blanks of the privacy policy, and the older
  three (feature freeze, chest strap, Play account). Work he could ask for next: step 6 from OpenStreetMap, the
  emails for steps 7 and 12, a `web/privacy/` page from the draft, Health Connect 1.1.0, tests on a virtual phone
  in CI, the release build set-up (he makes and keeps the key). Not to start without him: steps 6, 7, 12, 13,
  the signing key, the Play forms.
- Build tools this chat: as chat 27. New-text translations: a TSV (English, de, fr, it, es, nb) appended to the five
  files in `app/src/main/assets/lang/` after `python3 tools/l10n/wrap.py catalog`; `wrap.py check` shows what is missing.

**Chat 30, 1 Jan 2027 (started by chat 29). Owner: "Yes to 6, 7 & 12. I have their permission, just mention credit."**
So steps 6, 7 and 12 are open to build, no emails needed; show each source's credit.
- **Step 6, cables and power lines, build 0.1.132** (0.1.131 was chat 29's notes push):
  - `data/Cables.kt` (pure): `CableKind` POWER (mast 60 m), MINOR (15), LIFT (30), DRAG (10); `Cables.fromOverpass`
    (ways with `power=line`, `power=minor_line`, `aerialway=*` but not station, pylon, magic_carpet, or anything
    underground or in a tunnel), the saved form (`toJson` / `fromJson`, positions as whole numbers of 1e-5 degrees),
    `CableIndex` (a grid of 0.01 degrees), `CableWatch.ahead` and `CableWarner`.
  - The rule: look 30 s ahead along the track (250 to 900 m); a cable crossed, or passed within 40 m, counts. Its top
    is guessed as the ground at the two ends of that stretch, joined by a straight line, plus the mast height (so a
    cable car across a valley is high over the valley floor); the pilot's height there counts present sink, never
    climb. Under 80 m to spare: "Power line ahead" or "Cable ahead" (`SafetyFeed`, `Kind.CABLE`, spoken like the
    other safety lines). The same cable again after 2 min, any cable after 20 s. Not quiet on a landing approach.
    **No saved terrain at the cable means no warning.** Not in a simulated flight.
  - `data/CableStore.kt`: two Overpass questions per area (lines and cableways 60 km, small lines 30 km), servers
    tried in turn (overpass-api.de, private.coffee, kumi.systems), files in `files/cables/`, refreshed after 30
    days when the app opens (`AirspaceRefresh`), and saved with "Save map for this area" (`saveCablesFor`).
    From this cloud box the public servers answered "too busy" (504) more often than not: on a phone this may
    also happen; the message says so and the old copy stays.
  - Map: `MarksOverlay.drawCables`, on every `FlightMap`, from zoom 10.5 (small lines and drag lifts from 13).
    The OpenStreetMap credit is already in the map's credit line. `Prefs.cables` (on; Settings, Airspace and terrain).
  - `Step6Test` (11 tests, with a real Overpass answer for Interlaken in `test/resources`). 979 pass, lint clean.
    **Never seen drawn, never on a phone, never flown.**
- **Step 7, the air around you, build 0.1.133:**
  - *Wind stations:* `data/WindStations.kt`: `WindStations.parse` (winds.mobi API 2.3, `stations/?near-lat&near-lon&
    near-distance&limit&keys=`; speeds are km/h, `last._id` is the reading's Unix time; status "red" is left out),
    `level` by the gust (25 and 35 km/h), `shown` (up to 3 h old), `toSpeak` (nearest within 15 km, reading under
    30 min, within 1,200 m of the pilot's height). `WindStationStore`: 50 km, 80 stations, asked again after 5 min or
    15 km, last answer kept in `files/windstations.json`. Map: `MarksOverlay.drawStations` from zoom 8.5, names from
    12; every `FlightMap` asks once a minute for its centre while open. In flight `SafetyFeed` asks once a minute
    (the store decides) and, with `Prefs.windStationVoice`, says "Wind at X: 19 from west, gusts 23" at most every
    10 min as a routine line (so only with voice on). Not in low-power mode, not in a simulated flight.
    `Prefs.windStations` on, `windStationVoice` off. No tap on a station, no list on another screen yet.
  - *Rain radar:* `data/RainRadar.kt`: the index `api.rainviewer.com/public/weather-maps.json`, newest of
    `radar.past`, tiles `{host}{path}/256/z/x/y/2/1_1.png`, zoom 7 at most (the map stretches it closer in). One
    osmdroid tile source per picture (`RadarSource`, named by its time), 2/3 see-through, replaced when a newer
    picture comes (asked every 5 min). `Prefs.rainRadar`, off. No animation, no forecast (RainViewer has none now).
  - *Credits:* `MarksOverlay.credits`, one small line each bottom left above the map's own: kk7, winds.mobi,
    RainViewer with the picture's time.
  - *Wider saved map:* `Maps.saveWide` after the usual 10 km: 30 km to zoom 13 and 60 km to zoom 11
    (`WIDE_RINGS`), a second button on the Goal screen. Terrain and airspace radius unchanged.
  - `Step7Test` (8 tests, real winds.mobi and RainViewer answers in `test/resources`). 987 pass, lint clean.
    **Nothing of step 7 has been seen drawn or been on a phone.** To check first on the phone: that the radar
    layer and the arrows appear at all, and how the credits sit over the map's credit line.
- **Step 12 not started, blocked:** on 1 Jan 2027 `paragliding.earth` (and `www.`, and `paraglidingearth.com`)
  answered HTTP 503 with the host's page "Site en maintenance" for the site and for every API address tried
  (`/api/geojson/getAroundLatLngSites.php`, `/api/getAroundLatLngSites.php`); the page's own date is late October
  2026. So the answer's form could not be seen and nothing can be tested. Do not build the reader from memory.
  Asked the owner (his step H): when is it back, or can they send a full copy of the sites as a file. If he
  wants something meanwhile: OpenStreetMap `sport=free_flying` through the same Overpass code as the cables is a
  thin filler. Plan once data is there: a `SiteSource` beside the Atlas guide, kept marked apart (share-alike),
  sites within a radius saved per area, then "flyable for you" and the saved-site alert from the weather code
  that exists (`FlyableStore`, `GoNoGo`).
- **Step 12 from OpenStreetMap, build 0.1.135** (owner, 1 Jan 2027: "Use OpenStreetMap now for step 12"; 0.1.134
  was the notes push):
  - `data/OsmSites.kt`: `OsmSites.fromOverpass` (`nwr["sport"~"free_flying"]`, `out center tags`; kept when
    `free_flying:site` is takeoff or landing, or `free_flying:takeoff` / `:landing` is yes; left out: no name,
    `free_flying:paragliding=no`, a take-off with hang gliding yes and no paragliding tag, status closed, access no
    or private; facing from `free_flying:site_orientation`, else `direction:ideal`, else `direction`; height from
    `ele`). Round Interlaken 40 km gave 55 take-offs and 21 landings. `Overpass.ask` (now shared with the cables),
    `OsmSiteStore` (100 km, `files/osmsites/`, a month), saved with "Save map for this area", at app open, and by
    the Flyable screen when the pilot's area has none.
  - Uses: `MarksOverlay.drawOsmSites` on every map from zoom 9.5 (names and facing from 12);
    `Flyable.withOsm` (the pilot's own places first, at most 30, then the nearest OpenStreetMap take-offs within
    60 km that are not within 1 km of an own place, 40 in all; `FlyKind.OSM`, `FlyPlace.note` "faces S");
    `LandingReach.fields(..., osm)` adds the landings. `Prefs.osmSites` (on; Settings, Airspace and terrain).
  - **Not built:** the alert when a saved site turns good (the app has no background job or notification for it:
    WorkManager, the notification permission and a "watch this site" choice are a piece of its own); a page for an
    OpenStreetMap site (a row in Flyable does not open anything); the site's facing is not yet weighed against
    the forecast wind (the verdict is the pilot's limits only, as for every place).
  - `Step12Test` (7 tests, real Overpass answer in `test/resources`). 994 pass, lint clean. **Never on a phone.**
- **Saved-site alert and more, build 0.1.136** (owner, 1 Jan 2027: "Build the saved site alert and whatever else
  you can build without my input"):
  - *The alert:* `data/SiteWatch.kt` (pure): `WatchedSite` (name, place, height, facing), the list in
    `Prefs.watchedSites` (one place a line, tab between fields, at most 8), `due` (for today and tomorrow: best
    window green and 2 h or more by `GoNoGo.days` with the pilot's limits and no readiness, wind onto the take-off
    for half the window or more when the facing is known; "key@date" in the set `watch.told` so a day is told
    once), `onTakeOff` (inside a named sector plus 22.5 degrees, or under 6 km/h). `record/SiteWatchWorker.kt`:
    WorkManager 2.10.0, every 6 h with signal, and once right after a place is marked; one Open-Meteo request
    (`FlyableStore.fetch`); channel "Site alerts"; never while recording; nothing is marked told when
    notifications are not allowed. `SiteWatchJob.sync` from `MainActivity` and from the toggle.
    UI: "Tell me when it turns good" on each row of Flyable for you (not in demo mode); asks for the notification
    permission when missing. Tapping the notification opens Garud, not the Flyable screen.
  - *Wind against the take-off:* `FlyPlace.facing` (Atlas sites: their good wind sectors; OpenStreetMap: the
    facing), `Flyable.windNote`, an amber line on the row. The verdict itself is unchanged.
  - *Health Connect 1.1.0* (stable; was 1.1.0-alpha12). It compiled with no change to the code. **Not run on a
    phone: check that Readiness still reads sleep and resting pulse.**
  - *Virtual phone:* `app/src/androidTest/.../StartUpTest.kt` (4 tests: starts and stays up 6 s, survives
    `recreate` and a trip to the background, the watch job can be set) and `.github/workflows/phone.yml`
    ("Virtual phone", Android 15 image, its own workflow so a failure never blocks the app file). First run
    green on commit d569def. It does not look at any screen; adding Compose UI tests that open each screen is the
    next step there.
  - `SiteWatchTest` (8 tests). 1,002 pass, lint clean. **The notification itself has never been seen.**
- **Still open to build without the owner:** a page for an OpenStreetMap site; tap a wind station for its details;
  the notification opening the Flyable screen; Compose UI tests that open every screen on the virtual phone;
  release build set-up (he makes and keeps the key); `web/privacy/` once he has filled the three blanks.
- **Owner checklist for 0.1.133, steps 6 and 7 (given in the chat-30 reply):** (1) Goal screen, "Save map for this
  area": a line "Cables saved: N known to OpenStreetMap"; (2) the map zoomed in: magenta power lines, black dashed
  cableways; (3) the map with signal: wind arrows with two numbers, "Wind stations: winds.mobi" bottom left;
  (4) Settings, Airspace and terrain: switch on "Rain radar on the map", rain shows where it rains, with its credit
  and time; (5) Goal screen: "Save a wider map: 60 km" counts up and ends with "Map saved for 60 km"; (6) Settings:
  "Say the nearest wind station" is there under the wind-station switch.
- **Next (chat 31):** his phone report on 0.1.136 (fixes first; checklists: seven points for 0.1.130, six for steps 6
  and 7, three for step 12, and for the alert: mark a place in Flyable for you, allow notifications, a note comes
  when it has a good window), his word on Paragliding Earth, and the older open answers
  (readiness in the cloud copy, the three blanks of the privacy policy, feature freeze, chest strap, Play account).
- Build tools this chat: as chat 27, with `platforms;android-36`.

**Chat 31, 1 Jan 2027 (started by chat 30).** The owner asked questions first, then said yes to a racing build.
- **XCTrack comparison recounted** (`docs/FEATURE_GAPS.md`, top): 17 of the about 40 gaps built, 3 left to build,
  10 waiting on others or large, about 10 left out. Told him the "gold standard" is three things (XCTrack as the
  app, XC Tracer / Flymaster / Skytraxx as the vario and screen, FLARM / FANET for being seen) and that Garud's gap
  is proof, the signed file and the faster vario.
- **Step 14, racing, build 0.1.140** (owner: "Yes", then "Build gaps 2-5 as well"):
  - *Earth model:* `Earth` (WGS84, SPHERE) on `FlightTask.earth`, default WGS84. `TaskGeo.wgs84` (Vincenty, checked
    against the published Flinders Peak example to a centimetre), `TaskGeo.dist(..., earth)`, `TaskGeo.edge` (a point
    on a cylinder's edge at the radius measured on that earth). The optimiser, `TaskProgress` (cylinder in or out,
    crossings) and the centre distance all use the task's earth. `along` and the goal line stay on the sphere (a
    few hundred metres: no visible difference). A task saved before this reads as WGS84. At 46° N a 20 km cylinder's
    edge differs by about 7 m north and more east-west; `RacingTest` has a fix that counts on one earth only.
  - *Boxes* (`BoxValue` START_ARRIVAL, START_SPEED, ESS_ARRIVAL, SPEED_DONE, TASK_SUMMARY; worked out in
    `rememberBoxInputs`): early or late = time to the gate minus distance to the start edge over the 30 s ground
    speed (so circling near the line reads "late" only when too slow overall: it is a straight-line figure);
    speed needed = distance to the edge over the time to the gate; height at end of speed = `FinalGlide` over the
    route to the ESS point with no margin; speed section flown = 1 minus route left to ESS over
    `RaceMaths.speedSectionM`; summary = optimised distance, name, points, first gate, deadline
    (`TaskLive.gatesMs`, `deadlineMs`). Not added to the one-tap competition setup: he picks them in Flight pages.
  - *Elevated goal:* `FlightTask.finishAltM` ("Height needed over the goal" on the Task screen; `goal.finishAltitude`
    in a task file, `g.fa` in a QR code). It raises the final glide target (`TaskWatch.glideFor`); goal is still
    tagged by position only.
  - *Task files:* the reader now takes `earthModel` / `e`, `finishAltitude` / `fa`, and elapsed time from a QR code
    (`s.t` 2, which was missed before). `TaskImport.toXctsk` writes version 1 (a task without a start or end of
    speed gets them, as the format demands).
  - *Task by code:* `data/TaskCloud.kt`, XContest's open service (`tools.xcontest.org/api/xctsk/save` and
    `/load/<code>`; described on tools.xcontest.org/xctsk as a REST API for other software; XCTrack's format page
    says it stays stable "so that other apps and devices can use it"). Task screen: "Task code" field with "Load by
    code", and "Share by code" (sends only the task, `Author: Garud`; code good for a month), result shown beside
    the buttons (`codeNote`). Tried from the cloud box with curl: save gave a code, load gave the task back, an
    unknown code gives 404.
  - `RacingTest` (10 tests). 1,012 pass, lint clean. Task screen and the boxes checked as pictures, light and dark.
    **Not on a phone, no task flown.**
  - **Paparazzi after Android 16:** 1.3.5 fails on compileSdk 36. For one run: install `platforms;android-35`, set
    `compileSdk = 35`, add `-x checkDebugAarMetadata`, one Paparazzi rule per test class; restore the file after.
    Its pictures are at most 1,000 px high, so a long screen is shot in parts (a `layout` modifier that places the
    content shifted up).
- **Owner asked how to activate FLARM and FANET, and what OGN and SafeSky need from him.** Told him (from memory,
  to be verified before he acts): a phone cannot transmit either; route 1 is reading a FANET / FLARM device over
  Bluetooth (about one build), route 2 is sending positions over the internet to OGN (a request in his name for an
  identifier; I draft it) and SafeSky (a partnership request, their terms, an API key in the build secrets); check
  first whether PureTrack, which Garud already feeds, passes positions on to both. **He has not said go.** The
  31 December decision to leave them out stands until he does ("go FLARM", "go OGN").
- **Owner checklist for 0.1.140, racing:** (1) Task screen, a task with a start: under Goal there is "Height needed
  over the goal" and "Distances measured on" with WGS84 chosen; (2) "Share by code" gives a code beside the button;
  (3) type that code, "Load by code": the task comes back; (4) Settings, Flight pages, a custom page, add a box: the
  five racing boxes are in the list; (5) a simulated flight: "Start: early or late" counts, "Task summary" shows the
  distance.
- **Owner, after the racing build: "Go FLARM and OGN".** This reverses the 31 December decision for FLARM / FANET
  and OGN (SafeSky: he asked what it needs, he did not say go; do not build it, mention it once if PureTrack turns
  out to cover it). Nothing of it is built. Chat 31 handed over here because it was long.
- **Next (chat 32): start on FLARM and OGN without waiting for him**, one chat, medium effort, no workflow:
  1. *Check first, from current sources, and tell him in a few lines:* (a) whether PureTrack, which Garud already
     feeds (`record/PureTrackFeed.kt`), passes positions on to OGN and to SafeSky: if yes, that is the shortcut and
     may need only a setting or a line of text; (b) OGN's present rules for an app that sends positions over the
     internet (how an identifier is asked for, what must be sent, the opt-out and device database rules). What I
     told him was from memory: a request in his name, which I draft and he sends. Correct it if the sources differ.
  2. *Build route 1, traffic from a device the pilot carries:* Garud reads Bluetooth varios in `record/ExtVario.kt`
     (NMEA sentences). FLARM and FANET devices (Skytraxx, XC Tracer Maxx, SoftRF) send traffic as FLARM sentences
     (`$PFLAA` for each aircraft, `$PFLAU` for the nearest and the alarm level): check the FLARM data port
     specification before writing the reader, do not write it from memory. Then: a traffic list that ages out,
     gliders and pilots on every map, the nearest one as a box, a spoken warning by alarm level, a switch in
     Settings. Say plainly in the app that the device does the transmitting, not the phone. Tests with real
     sentence samples from the specification.
  3. *OGN upload (route 2)* only after step 1 shows what OGN wants: if it needs his request, draft it as him (first
     person, British spelling, no em-dashes), give it to him with the link and steps, and build the sender so it
     switches on once the identifier is there. Never send test positions to the real OGN network without his word.
  4. Update `docs/STRATEGY.md` (a new step 15, "Seen by others"; move FLARM and FANET out of "Left out on purpose"
     and out of "Decisions that stand"), refresh his page, send the build as a file, end with step done and next.
**Chat 32, 1 Jan 2027 (started by chat 31, on the owner's "Go FLARM and OGN").**
- **Checked first (sources read 1 Jan 2027, by a research agent; its copies were in the scratch folder, not kept):**
  - *PureTrack to OGN: yes, on the pilot's own switch.* PureTrack dashboard, the map marker, tab "Forward data", OGN or
    FFVL; the pilot picks a hex id (his FLARM or ICAO id, or one he registers at ddb.glidernet.org). Garud cannot
    switch it on through the insert API. PureTrack is a listed OGN feeder (`OGNPUR`). Not found: whether it needs
    PureTrack Pro.
  - *PureTrack to SafeSky: no direct feed.* SafeSky reads OGN, so a pilot forwarded to OGN is seen there too.
  - *Garud's PureTrack key is still not issued* (CI secret `PURETRACK_KEY` empty since Wave 6), so today Garud sends
    nothing to PureTrack. This is the blocker for "seen on OGN": owner step I in the strategy.
  - *OGN's rules for a feeder of our own* (`github.com/glidernet/ogn-aprs-protocol`, `Publishing_to_OGN.md`, rewritten
    Dec 2026). What chat 31 told him from memory was wrong in part: there is no "request for an identifier". A feeder
    writes its protocol document and adds its TOCALL by pull request, asks contact@glidernet.org for the login
    password, runs "some days" of real flights on the test server (port 15580; test data never on 14580), then asks
    OGN to validate. At most one position every 20 s in flight; only aircraft; a pilot with a FLARM or ICAO id uses it,
    else a random id (type 0); a central server is needed above about 100 devices at once. Receivers must not show
    no-track aircraft. **Not built, and not started:** it cannot go live before real flights, and PureTrack covers it.
- **Step 15, build 0.1.142: traffic from a carried FLARM or FANET device.**
  - `data/Traffic.kt` (pure): `FlarmNmea.parse` reads `$PFLAA` (one aircraft), `$PFLAU` (the device's state and its
    most urgent alarm) and the device's `$..GGA` (its own position), against FLARM's data port specification FTD-012
    (7.18; the document is marked NDA though public: fields are used, its text is not copied). Tolerant as the
    specification asks: empty fields, identity type 3 and `HEX!CALLSIGN` (SoftRF), the later NoTrack, Source and
    RSSI fields. AlarmType is hex (0x10 and above is an alert zone). `TrafficList` keeps each aircraft 30 s, turns
    north and east metres into a place from the device's position (else the phone's fix while recording), drops
    obstacles. `TrafficWarner`: said when the level rises, again every 8 s; only alarm types 2 and 3, never the
    plain advisory (type 4) or an alert zone.
  - `record/TrafficFeed.kt`: fed by `ExtVario.onBytes` with every line before the vario reader; nothing stored or sent
    on (the specification forbids keeping no-track aircraft). Cleared when the link stops.
  - Map: `MarksOverlay.drawTraffic`, an arrow along the track (a dot without one), red with an alarm, grey after
    10 s, the height above or below beside it. Box `BoxValue.TRAFFIC` "Nearest aircraft". `SafetyFeed`: banner
    (`Kind.TRAFFIC`) and speech from `$PFLAU`, not quiet on a landing approach, not in a simulated flight.
    Settings, Airspace and terrain: "Aircraft nearby, from your FLARM or FANET device" and "Say the device's
    collision alarm" (both on). Bluetooth vario screen: a "Traffic from this device" card (count, whether the device
    transmits) and "Connected · traffic only" for a device with no vario data. PureTrack section: how to forward to OGN.
  - `TrafficTest` (15 tests, with the specification's examples and SoftRF's). 1,028 pass, lint clean. 37 new texts in
    the five languages. **Not seen as pictures, not on a phone, no real device**: the owner has none (MipFly? ask).
  - Known limits: an aircraft without a position (transponder only) is in the box, not on the map; the Skytraxx
    FANET modem's own `#FNF` lines are not read (only `$PFLAA`); XC Tracer Maxx must have BLE forwarding on.
- **Owner checklist for 0.1.142, traffic:** (1) Settings, Airspace and terrain: the two new switches are there and
  on; (2) Settings, Flight pages, a custom page, add a box: "Nearest aircraft" is in the list and reads "no FLARM or
  FANET device"; (3) only with such a device: connect it under Bluetooth vario, the card "Traffic from this device"
  appears and aircraft show on the map.
- **Next:** his phone report; his answer whether he has or will borrow a FLARM or FANET device; the PureTrack key.
  Open to build without him as before (four small boxes, a page for an OpenStreetMap site, tap a wind station,
  Compose UI tests on the virtual phone, release build set-up), plus: read `#FNF`, an alert-zone notice.

- **Owner, after 0.1.142 (1 Jan 2027, afternoon):** he asked how Garud stands against the sports industry and against
  paragliding apps. Told him: upper tier on paper in paragliding, unranked in practice, far behind sports apps in
  how they work (reliability, one clear score, data from their own users, a calm first week, the after-activity
  summary). **His decisions:** (1) "The point is not to get hung up on real flights. The point is to make something
  worth desiring": do not make real flights the gate for the next work; (2) **yes to a study of the top apps**, so
  their good features can be brought in; (3) the "flight form" score is not decided: he asked what it means
  (answer given: one number before flying, from sleep, pulse and recent flying, like Whoop's readiness; it is not
  a measure of Garud against the market). (4) **He finds the answers far too long: reply in a few short lines.**
- **Next (chat 33): the study, without waiting for him.** From current sources, not memory: the five or six leading
  sports apps (Strava, Garmin Connect, Whoop, Oura, Komoot, and one of Zwift / TrainingPeaks / Apple Fitness) and
  the top paragliding apps (XCTrack, SeeYou Navigator, Flyskyhy, Gaggle, XContest, Burnair, and the soaring
  forecasts). For each: what makes it desirable (look, technology, algorithms, where its data comes from). Result:
  a ranked list of what Garud should adopt, each with what the pilot gets and a rough size, in
  `docs/research/top-apps/`, and a short page for him with pictures where they help. One chat; research agents
  are fine for the reading. Then his pick, then build. Keep the reply to him short.
- **Also still open:** his phone report (0.1.140 holds everything since 0.1.136; five-point racing checklist above),
  Paragliding Earth, readiness in the cloud copy, the privacy blanks, chest strap, Play account, CIVL letter. Open
  to build without him: the four small boxes left, a page for an OpenStreetMap site, tap a wind station, Compose UI
  tests on the virtual phone, release build set-up.

**Chat 33, 1 Jan 2027 (started by chat 32 for the study of the top apps).**
- **Study done, no app change (latest app still 0.1.142).** Four research readers read current sources on 1 Jan 2027;
  their notes with a link per claim are in `docs/research/top-apps/sources/` (four files). The ranked list, checked
  against Garud's code so it holds only what is new, is `docs/research/top-apps/README.md`. The owner's short page
  with four mock screens: https://claude.ai/artifact/9i12pTWkaR8suXhioNpHdF (copy in `owner-page.html`; slug
  `46829f88-050b-4d6f-bbc6-c6954471871e`).
- **Five packs, in the advised order:** A, a forecast a new pilot can read (verdict names the one limiting thing and
  whose limit, day word with "2 of 3 forecasts agree", cloud base, top of lift, overdevelopment risk, wind by height
  as coloured rows; later forecast against flown and possible distance); D, trust in the air (silent-vario guard,
  wind honesty, "Android stopped the app" and no car-ride flights, airspace strip, thermal drift by height); C, after
  the flight (photo stickers, bests by year, free Year in the Air, site badges); B, flight form (three words and a
  colour, "learning you: morning 3 of 7", currency "rusty", journal tags, morning report); E, shared knowledge (later).
- **Findings to keep:** every paragliding app now charges (XCTrack 1.0 has a paid XC Pro; SeeYou 59 EUR a year;
  Gaggle 59 or 89 USD); OutDare (May 2026) and ParaSpots (Dec 2026) do "should I fly for my limits"; no study links a
  readiness score to piloting, so flight form may only add caution, beside the weather verdict, hideable, versioned,
  no medical wording; Open-Meteo lacks boundary layer height in ICON-D2 and AROME (mix models) and its free tier and
  kk7 are non-commercial; not to copy: always-on machine comments, paywalls on free things, daily streaks, rankings.
- **Gaps:** Reddit and whoop.com could not be read; XC Pro and XC Therm prices not confirmed; EU and Indian rules on
  wellness claims not read.
- **Owner (1 Jan 2027, evening): asked for A to E in simple words, then "go for A and D, do not stop until complete".**
- **Pack A, build 0.1.145 (strategy step 16): a forecast a new pilot can read.**
  - `data/DayAir.kt` (pure): `DayAirs.of` (the day's air: deepest boundary layer 10:00 to 17:00 is the top of the lift,
    cloud base at that hour, the usable height is the lower; the word Poor to Very good from it at 400, 1000, 1500 and
    2000 m, one step down each for a high overdevelopment risk, wind of 30 km/h or more near 1500 m, rain chance of 60%
    or more), `odRisk` (CAPE 400 / 1000 J/kg or lifted index -2 / -4), `blocker` (the one thing in the way: the reason
    kind that comes up most at the worst verdict in the hours before the best window, or in all hours left),
    `whose` (his own limit or the starting value for the wing class), `windRows` (up to five pressure levels above
    the ground and the take-off, each cell judged against the wind-aloft or wind limit), `parseModels`, `fill`,
    `agreement` (each model asked: is there a window of two hours inside the wind and gust limits without rain).
  - `Weather.kt`: six pressure levels (925, 900, 850, 800, 700, 600 hPa) and `lifted_index` in the request;
    `WeatherHour.liftedIndex`. `WeatherStore`: a second small request (`models=icon_seamless,gfs_seamless,ecmwf_ifs`),
    kept in the same saved file under "models"; its failure never loses the forecast. The boundary layer, CAPE and
    lifted index missing from the main forecast are filled from the first model that has them.
  - `ui/DayAirUi.kt`: `BlockerLines` in the answer tile of Go or no-go, `AirSection` (Today / Tomorrow switch, "The air"
    tile, "Wind by height" tile; tap it for direction). When the air is Fair or better but the day is not green it says
    "This is about the thermals only. Your limits decide".
  - **Not tried against the live Open-Meteo service**: the build box's address had used up the daily limit. The
    several-model answer is read as `name_model` columns, as Open-Meteo documents; `ecmwf_ifs` is the name the research
    reader's live call used. If "The air" says "Not known" on the phone, look here first.
  - Left for later from pack A: forecast against what was flown (A5), possible distance for the day (A6).
- **Pack D, same build (strategy step 17): trust in the air.**
  - `data/Trust.kt` (pure): `SoundGuard` (Garud's sound off, media volume zero, or under half), `WindTrust` (strong from
    8 m/s, too strong at the wing's trim speed), `ExitWhy` (Android's own exit reason in a sentence), `AirColumn`
    (airspaces whose outline holds the pilot's position, and `advice`: "descend below X to pass under" when the base is
    within 300 m below and at least 300 m above the ground, else "turn away").
  - `ui/TrustUi.kt`: `SoundGuardCard` on the flight screen before take-off and a "Vario sound" row in the pre-flight
    check, each with one tap to put it right (do-not-disturb can refuse the volume change). `LiveScreen.WindLine` and
    the Wind box colour the wind (new `BoxTone.ALARM`). `MainActivity.lastExitReason` (Android 11 and later).
  - `Armed.isDrive`: 60 fixes or more, ground height known for 80% of them, never 50 m above it, 30 s or more faster
    than 60 km/h: the armed recording is dropped and armed again. Nothing is said without saved terrain. A low, fast
    dune flight in strong wind could be taken for a drive: watch for reports.
  - New box `BoxValue.AIR_STRIP` "Airspace above and below" (`ChartBoxes.airStrip`). `FlightTally.climbs`: the climb
    found circling in each 200 m band, shown in the "Wind by height" box. `AirspaceWarner`: the advice is added only
    for an airspace ahead at the pilot's own height. `VarioSound.previewNear`: switching "Near a thermal" on plays it.
  - `PackATest` (14) and `PackDTest` (7); 1,051 pass, lint clean. 70 new texts in the five languages. Go or no-go, the
    two new tiles and the two boxes were looked at as pictures (Paparazzi with compileSdk 35, removed again).
    **Not on a phone, not heard, not flown.**
- **Owner checklist for 0.1.145:** (1) Go or no-go: under today's line it says what is in the way and whose limit;
  (2) below the hour strips a tile "The air" with a word, "n of 3 forecasts agree", lift, cloud base and
  overdevelopment; (3) a tile "Wind by height" with coloured cells, tap it for arrows; (4) turn the media volume down,
  open Fly, Pre-flight check: the row "Vario sound" is amber with "Turn it up"; (5) start a simulated flight with the
  volume down: a red card at the top, "Turn it up" works; (6) Settings, Flight pages, a custom page, add a box:
  "Airspace above and below" is in the list; (7) Settings, Sound: switching "Near a thermal" on plays two quiet
  ticks a second; (8) the Wind box after a circle in the simulated flight shows "from W".
- **Owner (1 Jan 2027, after 0.1.145): "build C then B".** No phone report yet. Chat 33 hands over to chat 34 here.
- **Next (chat 34): build pack C, then pack B, without waiting for him**, each as its own build sent as a file with a
  short checklist. Read `docs/research/top-apps/README.md` (packs C and B) and, for detail, the two sports source files
  in `docs/research/top-apps/sources/`. First check what exists, so nothing is built twice: the share card
  (`ShareCard.kt`, `ShareCardScreen.kt`), trophies and weeks (`game/`, `TrophyScreen.kt`, `ProgressScreen.kt`),
  stats and season score (`StatsScreen.kt`), readiness with its baseline (`Readiness.kt`, `ReadinessScreen.kt`),
  currency (`Currency.kt`), Health Connect (`HealthLink.kt`), the home tiles.
  - C: C1 stickers (see-through figures and the height line over his own photo), C2 bests by year and "a best today"
    on the debrief, C3 Year in the Air, free, C4 the flight page order and a map of places flown, C5 site badges.
  - B: B1 three words and a colour with the number on a tap and the two or three things that moved it, B2 "learning
    you: morning 3 of 7", B3 a flag only when two signs agree, B4 currency from airtime (6-week against 1-week) in
    plain words, B5 journal tags with a pattern only after 5 yes and 5 no days, B6 a morning flying report. The rules
    stand: the score only ever adds caution, beside the weather verdict and never inside it, can be hidden, is never a
    notification, no medical wording, and carries a version number.
  - Build tools as this chat: SDK into `/opt/android` (`platforms;android-36`, `build-tools;36.0.0`, and
    `platforms;android-35` for a Paparazzi run), the mirror init script first. New texts: `wrap.py catalog`, then add
    the lines to the five files in `app/src/main/assets/lang/` and run `LanguageTest`.
  - Still open from him: the phone report on 0.1.145 (eight points above), and whether "The air" fills in on the phone.
- Build tools this chat: as chat 27, with `platforms;android-36` and `build-tools;36.0.0`; about ten minutes.

**Chat 34, 1 Jan 2027 (started by chat 33; the owner's word: "build C then B").**
- **Pack C, build 0.1.147 (strategy step 18): after the flight.** Checked first what existed: the share card, the
  season story with its picture, the Atlas stamps, "Where you have flown" on the ground map and the trophies were
  there, so only the missing pieces were built.
  - **C1, stickers.** Share card screen: a picker "Card / Your photo / Sticker". Your photo: the flight's own first
    photo is offered, or the phone's photo picker; the site, date, airtime, distance, highest point, the small track
    and the height line are drawn over it with a dark fade (`ui/StickerRender.kt`, layout in `data/Sticker.kt`).
    Sticker: the same on nothing, a see-through PNG. Post and Story sizes.
  - **C2, bests.** `data/LookBack.kt`, `Bests`: longest, furthest (free distance; worked out for as few flights as
    possible, longest track first) and highest, of all time and by year. Screen "Bests and sites"
    (`ui/LookBackScreen.kt`, `Screen.Bests`). Debrief: a tile "A best today" when the flight is a clear best of all
    time or of its year, with three or more flights to compare. **No best climb on purpose** (the trophy rules keep
    rates out, and the raw figure is noisy).
  - **C3, Year in the Air** (`Screen.Year`): hours, flights, flying days, sites; last year beside them with "more is
    not better by itself"; a timeline (first flight, new sites, flight number 10 / 25 / 50..., hours 10 / 25 / 50...,
    the year's bests, the busiest month); one aim for next year (own words, or one of three offered, none of them a
    height, speed or distance; kept on the phone, `year_aim_<year>`); a picture to share as a post or a story. Free,
    and not behind "Show trophies". The season story stays as it is and links to it.
  - **C4, flight page.** The debrief opens on a picture: the flight's first photo with the track in its corner, or
    the track to scale (`ui/FlightPicture.kt`); a tap opens the share screen. No globe: the ground map's "Where you
    have flown" layer is linked from "Bests and sites".
  - **C5, site badges.** Every site flown as a card (first flown, flights, airtime) with badges for coming back and
    for time in the air only: first flight, 5, 10, 25 flights, an hour here, three years running. Two new trophies in
    rules version 3 (app and `web/game/rules.json`): "First 50 km" and "First triangle" (a closed triangle of 10 km,
    new metric `triangle_km`, `FlightCore.xcTriKm`; `FACTS_VERSION` 3, so flights are read once again). An older
    Garud rejects the web file for the unknown metric and keeps its own rules: intended.
  - With no real flight the sample flights stand in on both screens, as on the stats page, and the screen says so.
  - Entry points: Progress (two rows), Logbook (two pills), the season story, the debrief tile.
  - `PackCTest` (13). 78 new texts in the five languages. Bests, Year in the Air, the year picture, the photo
    sticker in both sizes and the share screen were looked at as pictures (Paparazzi, removed again).
    **Not on a phone. The photo picker and the share sheet are not tried.**
- **Owner checklist for 0.1.147:** (1) open a flight: a picture of the track is on top, tap it; (2) on the share
  screen tap "Your photo", choose a photo: the figures and the height line are on it, "Share image" works;
  (3) tap "Sticker": figures on blue, share it into Instagram or WhatsApp; (4) Home, Progress, "Bests and sites":
  three bests, the year chips, the sites with badges; (5) "Year in the Air": the timeline, type an aim, "Share as a
  post"; (6) the flight that is the longest shows "A best today" on its debrief.
- **Pack B, build 0.1.148 (strategy step 19): flight form.** Built on the readiness check, which stays as it is
  (sleep, reaction test, resting pulse; Health Connect). Rules in `data/FlightForm.kt`, screens in
  `ui/FlightFormUi.kt` and `ui/MorningScreen.kt`.
  - **B1, three words and a colour.** "Steady" (calm blue, never green), "One sign off" (amber), "Below your usual"
    (orange). A tap opens the tile: the number ("58 of 100, 70 is your usual"), the two or three signs that moved
    ("Sleep 5.5 h, your usual 7 h"), and "Flight form v1". Six signs: sleep hours, sleep quality, reaction time,
    lapses, resting pulse, variability; a sign is off from 0.7 units below the pilot's median (about an hour of
    sleep, 8% slower, 4 bpm, 17% less variability).
  - **B2, learning first.** Until seven mornings with a check: "Learning you: morning 3 of 7", grey, nothing judged.
  - **B3, a flag only when two signs agree.** One sign off is said without a flag; two or more give the flag with
    six possible causes listed in plain words. A better morning than usual is still only "Steady".
  - **B4, how sharp from airtime** (`Sharpnesses`): "Current" (a flight in the last 21 days and 2 h in six weeks),
    "Getting back", "Rusty" (no flight in six weeks); "A big week" as a caution when seven days hold 6 h or more and
    over three times the six-week habit. **The thresholds are starting values of mine, not measured ones.**
  - **B5, journal.** On the debrief of a real flight: six yes or no tags (slept badly, new site, flew alone, rushed
    to launch, long drive before, tired before take-off), kept in the flight's notes (`FlightNotes.journal`, null
    until filled in, so "no" is a real answer). A pattern shows only after five yes days and five no days, from the
    pilot's own stress and confidence ratings and the airtime, and always with "a pattern, not a cause".
  - **B6, morning report** (`Screen.Morning`, a pill on home): today's weather answer at the usual place with the
    one thing in the way, flight form, how sharp, one aim for the day (own words or three cautious ones offered).
    Opened by the pilot; never a notification. It shows the usual forecast place only, not each saved site.
  - **The rules, and one change of behaviour:** a low readiness used to turn a green hour yellow in go or no-go.
    It no longer does (`GoNoGo.judge`): flight form sits beside the weather answer and never inside it. The result
    screen no longer says "Good to go". "Show flight form" in Settings, Your limits hides the tile, the home words,
    the journal and the morning tiles; the readiness check still works. No notification anywhere. No medical words
    (a test checks the wording).
  - Home readiness tile: the words in place of the number when there is a check today.
  - `PackBTest` (15); `GoNoGoTest` changed for the rule above. 1,077 pass, lint clean. 86 new texts in the five
    languages. The tiles in every state, the morning report and the journal were looked at as pictures.
    **Not on a phone. The journal is not in the cloud copy check: `notes.json` travels as before, so it should be.**
- **Owner checklist for 0.1.148:** (1) Home, "Morning report": today's weather line, flight form, how sharp, an aim;
  (2) do a readiness check: the result says "Learning you: morning 1 of 7" (words come after seven mornings);
  (3) tap the flight form tile: the number and what moved; (4) Go or no-go: the flight form and "How sharp" tiles
  are under the hours; (5) a real flight's debrief: "Journal", tap a tag, it says "Saved"; (6) Settings, Your
  limits, "Show flight form" off: the tiles are gone.
- **Left from the study:** A5 (forecast against what was flown), A6 (possible distance for the day), pack E (needs
  pilots). Not built in C and B, on purpose: best climb as a best, a globe, the forecast of each saved site in the
  morning report.
**Chat 35, 1 Jan 2027 (started by chat 34; the owner's word: "GO" on A5 then A6).**
- **A5 and A6, build 0.1.149 (strategy step 20).** Pack A of the study is now complete.
  - **A5, forecast against what was flown.** `data/DayCheck.kt` (pure): `DayChecks.flown` (the flight in local time:
    take-off, highest and middle height, the wind from the in-flight log or from the circles of an imported track,
    the average climb in thermals of 50 m and 30 s or more; a thermal averaging over 6 m/s is a height fault and is
    left out), `of` (three lines over the hours of the flight and the hour before: HEIGHT = take-off + the deepest
    usable lift, as forecast within 250 m or 15%; WIND = the pressure level nearest the flight's middle height, as
    forecast within 8 km/h or 30%, shown but not judged when only the 10 m wind is there; CLIMB = the thermal word
    against bands 0.5 / 1.2 / 2.5 m/s), `habit` and `habitText` (from three tested days: the middle difference),
    JSON for the kept result. A flight under 30 min, 300 m of gain and two thermals does not test the lift.
    **The climb bands and tolerances are starting values of mine.**
  - `data/DayCheckStore.kt`: results in `files/daycheck/<flight id>.json` (not in the flight folder, so not in the
    cloud copy or the backup: they can be made again). `fromKept` uses the forecast of the morning; `download` asks
    Open-Meteo. `WeatherStore` now also writes each download to `files/weather/days/<date>_<place key>.json`: the
    last one before 10:00 local time, or the first of the day; kept 21 days; matched to a flight within 30 km.
  - **What Open-Meteo gives for a past day (tried live, 1 Jan 2027):** `historical-forecast-api.open-meteo.com`
    (from 2022) has wind, gusts, CAPE, pressure levels, but **no boundary layer height in any model**;
    `archive-api.open-meteo.com` (the ERA5 record) has the boundary layer height for any year, no CAPE. So a past
    check is the kept forecast with the top of lift filled from the record (`DayChecks.fillLift`, said on the
    screen), and before 2022 the record alone (said on the screen). Whether the record takes pressure-level winds
    was not found out (the box hit the daily limit after three calls): the code asks with them and, on HTTP 400,
    again without. **The download path is untested end to end: first thing to check on the phone.**
  - `ui/DayCheckUi.kt`: `ForecastCheckTile` in the debrief, under the journal (real flights and the demo library
    flights, not the invented samples). With a kept forecast it fills in by itself; else a button "Compare with the
    forecast" (sends the take-off place and date to Open-Meteo, as the forecast does; said under the button).
  - **A6, possible distance.** `data/DayReach.kt` (pure): usable hours = the longest run of hours that are not a
    no-go for this pilot, in daylight, with 600 m of usable lift; climb = 0.6 + 0.8 per km of lift (max 3.5 m/s);
    pace = 0.6 x the MacCready pace of his polar + half the wind aloft (max 25 km/h); one hour lost; then his
    share: own pace (the 75th percentile of free distance over airtime of his flights of 45 min or more, from five
    flights) over 20 km/h, and hours capped at 1.25 x his longest flight; with no flights EN-A 0.3 and 2 h, EN-B
    0.5 and 4 h, EN-C 0.75 and 6 h, EN-D / CCC 0.9 and 8 h. Rounded to 5 km; under 10 km "A day for flying near
    the hill"; under two usable hours "Not a day for distance". `ReachTile` under "The air" in Go or no-go (tap for
    the sum), one line in the morning report. **Every constant is a starting value of mine.** Set against the
    owner's demo library in `PackA56Test`: 211 flights of 45 min or more, pace 17.5 km/h (middle 10.8), longest
    6.7 h; wind measured on 210 of them, climbs on 186. **Not tuned against real forecasts of those days** (that
    needs a few hundred calls to Open-Meteo from a box that is not over the limit).
  - `PackA56Test` (14). 1,091 pass, lint clean. 64 new texts in the five languages. The check tile in three states
    and the distance tile in three states were looked at as pictures (Paparazzi, removed again). **Not on a phone.**
- **Owner checklist for 0.1.149:** (1) open a real flight, scroll to "Forecast against your flight", tap "Compare
  with the forecast": three lines appear, each with "Forecast" and "You found"; (2) do the same on two more flights:
  "Your own days so far" appears; (3) Home, Go or no-go: under "The air" a tile "Possible distance", tap it: the sum;
  (4) Morning report: a line "Possible distance" under the weather answer.
- **Owner, same day: "for maps is there a better alternative, I don't like the clarity we get from OpenStreetMap".**
  Found: every map is OpenTopoMap picture tiles (256 px) drawn by osmdroid with `isTilesScaledToDpi = true`, so on
  his phone each map dot is stretched about three times: that is the blur. Told him the choices (sharp drawn maps
  with MapLibre, a satellite layer, or double-size tiles from a paid-tier service) and that it is a large change
  touching every map screen and the saved maps. **Waiting for his pick; not started.**
  He then asked for pictures (sent: today's map, the same drawn finer, a drawn map, satellite) and for research on
  the best way to show a map for flying: `docs/research/maps.md`. Finding: flight instruments draw a plain,
  high-contrast map on the device from data kept on it (XCTrack: mapsforge files through VTM; SeeYou: terrain,
  outdoor and light looks); detail and satellite are for the ground. Advice given: two looks, flight and ground,
  drawn through mapsforge on the present osmdroid map; "drawn finer" as a stopgap.
  He then asked how Apple would do it (a sketch was sent: pale 3D map, glass cards) and said it is "missing the
  edge", "just another brick in the wall", SeeYou's stands out, and that this is getting frustrating. **Do not send
  him more option lists or research rounds on this.** Answer given, one idea with one picture: **the reach map**:
  the map lights only the ground he can reach now (glide 8, wind, ridges in the way, 100 m to spare; orange band
  where the height to spare is under 350 m; a lime edge), the rest is dark, in Garud's own black, lime and orange.
  The picture was worked out from real height tiles (scratch script, not in the repo). It follows idea F of the
  edge research ("the situation in one picture"). Not checked: whether another app already lights the map this
  way (XCSoar and XCTrack draw a glide-range line). He found it "too loud": a calmer version was sent (grey veil,
  fine pale edge, soft amber glow, slim dark cards), then, on his word "gimme some alternatives", three more looks
  on one sheet: Night, Paper, Height bands. Scripts and how to run them: `docs/design/reach-map/`.
  **His pick (1 Jan 2027, evening): "Height bands but keep Paper as backup, maybe it can be used somewhere as
  well."** Strategy step 21. Nothing of it is in the app. Building it needs the map drawn on the phone first.
- **Owner, same message: "add a functionality that photos or videos, if taken during the flight even by the phone's
  native camera outside the flight app, are automatically added to the flight's media gallery."** Strategy step 22,
  **for chat 36 to build.** What is there: `data/FlightPhotos.kt` and `ui/PhotosUi.kt` (step 10): "Add photos" in
  the debrief opens Android's photo picker and places each photo on the track by its time; no videos; nothing
  automatic. What it needs: read the phone's media store for pictures and videos whose time taken lies between
  take-off and landing (`READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, and on Android 14 and later the "selected photos
  only" answer must be handled), show them in a gallery on the debrief and on the track, and keep links, not
  copies, unless he wants copies in the backup. **Settle before building and tell him plainly:** Google Play's
  photo and video permission rule lets an app hold wide access only when that is core to the app; others must use
  the picker. Look the rule up as it stands now (do not go by memory), then choose: ask for the access and declare
  it, or a one-tap "Add this flight's photos" that opens the picker. On the test builds he installs as a file the
  access works either way. Also decide with him: do photos go to the cloud copy and the web flight page (privacy).
- **Next (chat 36, started by chat 35): build step 22,** photos and videos that join the flight by themselves,
  then send the build as a file with a short checklist. After it: his phone report on 0.1.149 (checklist above),
  then step 21, the reach map, starting with one test build of a drawn map on the in-flight page. Still open to
  build without him: the four small boxes left, a page for an OpenStreetMap site, Compose UI tests on the virtual
  phone, release build set-up, tuning A6 against the forecasts of his flight days. **He was frustrated in chat 35
  by option lists and a bland sketch: give him one thing with one picture, in a few short lines.**
  Build tools as chat 35: SDK into `/opt/android` with `sdkmanager` (`platforms;android-36`, `build-tools;36.0.0`;
  `platforms;android-35` for Paparazzi), `~/.gradle/init.d/mirror.gradle` with the mirror first, `gradle` 8.14 is
  in the box. Open-Meteo's daily limit is used up from the box most days: its past-weather calls stay untested.
  **Chat 36 is at the chain limit (depth 8 of 8): chat 37 must be started by the owner.**

**Chat 36, 1 Jan 2027 (started by chat 35; at the chain limit, so chat 37 is started by the owner).**
- **Step 22, photos and videos join the flight by themselves, build 0.1.154.**
  - **Google Play's rule, looked up 1 Jan 2027** (support.google.com/googleplay/android-developer, answers 14115180
    and 9888170): apps may ask for `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` only when system pickers "are not
    sufficient" for core functionality; gallery apps are the example given; others must use a picker and remove the
    permissions; a Play Console declaration is needed; in force for all apps since 28 May 2025. **Choice made:** ask
    for the access (a picker cannot find "everything from this flight" by time), only when the pilot taps a button,
    with the picker kept as the other way; declare it (draft reason in `docs/release/STORE_PAGE.md`). **Play may
    refuse.** Then: take the four media lines out of the manifest; the tile falls back to the picker by itself.
    On the owner's test builds (installed as a file) it works either way.
  - `data/FlightMedia.kt`. `MediaMatch` (pure): `time` (the camera's time; without one only the DCIM folder counts,
    by the file's time, so a picture that arrived in a chat is not taken for one shot in the air; screenshots and
    screen recordings never), `during` (10 min before the first fix to 10 min after the last; a video may be filed
    under its end, so up to its own length later, at most an hour), `spread` (too many: evenly over the flight),
    the index as JSON. `FlightMedia`: `access` (ALL / SOME / NONE; SOME is Android 14's "selected photos only"),
    `gallery` (one MediaStore query each for images and videos), `sync` (what is new is added: photos through the
    step-10 path `FlightPhotos.add`, now with the gallery's time as a hint when the camera wrote no offset; videos
    as links), `removeVideo`, `thumb`. Index: `<flight>/photos/media.json` with `seen` (every gallery link already
    handled, so nothing is added twice and what was removed stays removed) and `videos` (link, time, length).
    With full access a video whose link no longer opens is dropped. Limits: 40 photos (as before), 30 videos.
  - **Links, not copies, for videos; small copies for photos** (as step 10: they then also feed the share card,
    the flight picture and the stickers). Nothing goes to the backup zip, the cloud copy or the web page.
    **Still to decide with him:** whether photos should ever go to the cloud copy or the web flight page.
  - `ui/PhotosUi.kt`: the tile is "Photos and videos"; "Find them by themselves" asks for the access; with it the
    search runs each time a debrief opens (also for old and demo flights: his own photos of those days join them);
    videos show a play mark, a tap opens "Play" (the phone's player), "Remove", "Close"; dots on the debrief map
    for both. With "selected photos only" a line says so.
  - Tests: `Step22Test` (5, pure). **`MediaTest` on the virtual phone** (`app/src/androidTest`, run by
    `.github/workflows/phone.yml`): a photo and a video put into the gallery are found once, not doubled, stay
    removed; a photo with a 2025 time in it joins only the flight of that day; a deleted video leaves the flight.
    1,096 unit tests pass, lint has no errors. 14 new texts in the five languages.
    The virtual phone run passed (run 9, 1 Jan 2027). The docs push after it makes 0.1.155, the same app.
    **Not seen as a picture (the tile hides itself in preview tools) and not on his phone.** Not known: under
    which time Samsung's camera files a video (start or end); the code accepts both.
- **Step 23, safety notice, same build. Owner sent Suunto's "Maps and navigation" notice: "Something similar might
  be meaningful for us as well".** `ui/SafetyNotice.kt`: "Before you fly with Garud", four paragraphs (an aid, not a
  replacement for training and judgement; map, airspace, terrain, cables, landing fields, forecasts, traffic and
  advice are unchecked and can be wrong or missing, a phone can fail; check official sources, trust your eyes; own
  risk and full responsibility), button "I understand". Shown once on Home after the welcome cards (flag
  `safety_notice_seen` in the `garud` preferences, with `SafetyNotice.VERSION` to show it again after a change of
  substance); "Safety notice" in Settings under Language to read it again. Eight texts in the five languages.
  **The wording is mine, not read by a lawyer.** The privacy and store drafts were brought up to date for step 22.
- **Owner checklist for 0.1.154:** (1) on opening, "Before you fly with Garud" appears once: read, "I understand";
  (2) open a real flight (or a demo flight of a day he took photos), scroll to "Photos and videos", tap "Find them
  by themselves", allow all; photos and videos of that flight appear; (3) tap a video, "Play"; (4) remove one, leave
  and come back: it stays away; (5) next flight: take a photo and a short video with the phone's camera in the air,
  land, open the debrief: they are there.
- **Owner's notes for a later step, "Take notes" (1 Jan 2027, three screens of another app's Emergency page; not
  built, step 24 in the strategy file).** What that page has and Garud's SOS page lacks:
  (1) **My location, made to be read out:** big decimal degrees ("read these to the dispatcher"), country, region
  and place under it, the same in degrees, minutes, seconds, height, accuracy (±13 m), a "GPS lock" badge, and
  three buttons: Copy, Share, Read aloud. (2) Battery per cent and time to sunrise or sunset in one row.
  (3) **Call for help by country:** a country picker, one big "Call 112" button, then the direct lines of that
  country (Norway: 112 police and joint rescue "best for backcountry incidents", 110 fire, 113 ambulance), with a
  line on how fast helicopter rescue is and how good mobile cover is there. (4) **Nearest shelters:** huts, camps
  and service points with distance, direction, height difference, walking time and a phone where there is one.
  (5) **Tell someone:** a trusted contact gets a prefilled text with the live position and status (Garud has this:
  the SOS text and the live link). (6) **No signal?** Go higher, save battery, satellite SOS on newer phones, carry
  a beacon; the whistle code (6 blasts, a minute's pause; answer 3) and helicopter signals (both arms up: need
  help; one arm up: no help needed). What Garud has today: emergency contact, hold-to-text with position, "Share
  position", "Call 112", crash alert on the live link. For a pilot the list would add: nearest road or landing
  field instead of only huts, "hanging in a tree" advice, and the national air rescue numbers. Emergency numbers
  per country and shelter data need a source checked before anything is shown (wrong numbers are worse than none).
- **Owner, later the same evening: a screen video of a mountain app's map (a tilted 3D view: satellite picture laid
  over real terrain, peak names with heights on small flags, a sky at the horizon; it looks like PeakVisor) and
  "Can we have maps like this?"** Answer given: yes, for the ground (looking at a site, planning, playing a flight
  back); in the air the reach map stays, since a satellite picture is hard to read in sun and heavy on battery and
  data. It needs the same first job as step 21: a map drawn on the phone by a new map engine in place of osmdroid.
  **Not checked, do first:** which engine draws 3D terrain on Android today (MapLibre Native's state is not known
  to me; Mapbox does it but is paid past a free tier and not open), and a satellite picture source Garud may use
  for free (Sentinel-2 cloudless by EOX is open at about 10 m a dot, so soft close up; sharper pictures cost
  money or have terms to read). Peak names and heights come from OpenStreetMap. Noted under step 21, not started.
- **Next (chat 37, started by the owner):** his phone reports on 0.1.149 and 0.1.154, then step 21, the reach map
  ("Height bands"), starting with one test build of a drawn map on the in-flight page. Build tools as before (this
  chat: cmdline-tools 11076708 into `/opt/android`, `platforms;android-36`, `build-tools;36.0.0`, the mirror init
  script; about five minutes).

- **Waiting for his three answers:** (1) freeze features until the first real flights, (2) buy a chest strap,
  (3) Play account: ENK organisation if it has a D-U-N-S number, else personal; closed test either way.
- **Next, on his word:** give him the ten-point ground checklist for 0.1.113 and fix what he reports. Offered to do
  without him: target Android 16, tests on a virtual phone in CI (GitHub's Linux runners can run an emulator),
  privacy policy and store page drafts, release signing. Do not start new features unless he overrules the review.

- Still waiting for him: his phone report on 0.1.113 (checklist in the chat-25 reply: demo flights reload once, 6 Feb
  2025 shows "Flat triangle ×1.4" about 277 points, 6 Jun 2020 a few km, every demo flight ends with a landing).

**Older list for chat 25, after the above:**
1. His phone report on the demo build (checklist at the end of `docs/specs/demo.md`), and on 0.1.84 onwards.
2. Small fix offered: landing detection for slow loggers (above).
3. Use the library as a test set (thermal finding, XC score, trophies, season story on real flights).
4. The rest of the old list: picture check of more screens in the longest languages, the Atlas site guide and web
   pages in other languages (say first whether it is worth it), more of the app into `:shared`.
5. Still his: the two email templates and first sign-in, the CIVL letter, a second-agent security review of 8.3
   (offer once), the release steps (Play account, privacy policy page, email sender, Health Connect form), a native
   reader for each language.

**Older next line (chat 24), done or carried over above:**
1. Check the CI runs for Spanish and Norwegian; fix if red.
2. Build the demo data from the owner's library as above: spec first, then the build, then tell him in a few lines.
3. Then the rest of the old list below: the picture check of more screens in the longest language (now also
   French and Spanish, which run long), the Atlas site guide and web pages in other languages (say first whether
   it is worth it), more of the app into `:shared`.
4. Still his: phone report (0.1.84 onwards), the two email templates and first sign-in, the CIVL letter, a
   second-agent security review of 8.3 (offer once), the release steps (Play account, privacy policy page, email
   sender, Health Connect form). A native reader for each language when he has one.

**Older next line (chat 23), done or carried over above: carry on with Wave 8 without waiting for the owner** (his standing word, above), then report to
him in a few lines:
1. **French, Italian, Spanish, then Norwegian** language files. Read `tools/l10n/numbered.txt` (3,146 numbered
   English texts), write "N|translation" lines in batches of about 600 into scratch files, build each file with
   `python3 tools/l10n/merge.py tools/l10n/numbered.txt fr <files>`, run `LanguageTest`. Leave out the lines 8.6.md
   lists as left in English (in German these were 16, 44, 212 to 224, 229, 231, 386 to 392, 447 to 457, 620 to 635,
   702 to 718, 789, 1241, 1242, 1338 to 1341, 1853 and a few names). Keep the sentence starts that `LanguageTest`
   checks. Informal address, the terms pilots of that country use. One language is about 45,000 words of output: do
   one, commit, then the next; hand over again when the chat gets long.
2. A picture check of more screens in the longest language (German): debrief, logbook, settings sections, the
   custom boxes, tour. Fix what clips.
3. Then, smaller: the Atlas site guide and the web pages in other languages (say first whether it is worth it), more
   of the app into `:shared`.
4. Still his: phone report (0.1.84 onwards), the two email templates and first sign-in, the CIVL letter, a
   second-agent security review of 8.3 (offer once), the release steps (Play account, privacy policy page, email
   sender, Health Connect form).

**Older next line (chat 22), replaced above:** wait for the owner. His phone report on 0.1.84 to the 8.3 build, fixes first; the two email
templates and first sign-in (8.4) are still open; his answer on the FLARM / FANET routes; then by his word 8.5 Pro
(needs free against paid), the CIVL letter, 8.6 languages, 8.8 iPhone groundwork. Work as before: one chat, medium
effort, no workflow unless he asks.

**Older next line (chat 21), done or carried over above:** wait for the owner. His set-up of the two email templates (steps were given in chat 20: Supabase,
Authentication, Email templates, add `{{ .Token }}` to "Magic link" and "Confirm sign up") and a first real sign-in
with the email of his Supabase login; his phone report on 0.1.84 to 0.1.98, fixes first. If sign-in fails, read the
Auth logs with the Supabase tools. Work as before: one chat, medium effort, no workflow unless he asks. Then by his word: 8.5 Pro (needs his decision on free against paid), the CIVL letter, 8.6
languages and 8.8 iPhone groundwork after release.

**Done in chat 20, kept for the record. The plan was: build 8.4, accounts and cloud sync. The owner said "go ahead, phone report will come later"
(31 Dec 2026), so do not ask again; start when he writes.** One chat at a time, Fable at medium effort, no workflow
(he asked whether that is good enough: yes; offer one security review of the account rules at the end and say what
it costs first). Latest app: build 0.1.93 (0.1.94 and 0.1.95 are docs pushes, same app).
What 8.4 must do (`docs/MARKET_REVIEW.md`): email sign-in on Supabase, the logbook in the cloud (EU), delete in the
app and on the web (Google Play requires both before release). Starting points from chat 19, **to check, not
decided**:
- Write `docs/specs/8.4.md` first, short. Sign-in is optional: Garud stays fully usable with no account, and the
  phone stays the master copy.
- Sign-in without the Supabase SDK, like the rest: plain HTTPS to the project's auth endpoints. A code sent by
  email avoids app links. Check Supabase's current docs for the email limit of the built-in sender on the free plan;
  if it is a few an hour, real use needs the owner to connect an email sender (ask him once, with a link and steps).
- Flights: one file per flight in a private storage bucket, plus a small index table, both readable and writable
  only by their owner (row level security by user id; this is the first use of policies in this project, the rest
  is functions only). Watch the free plan's storage size. Keep refresh tokens out of Android backup.
- Sync rules to settle in the spec: what is uploaded (flight files as the export zip writes them; voice notes or
  not), when (Wi-Fi only switch), restore on a new phone, and what a delete on one side does on the other.
- Delete: "Delete my account and cloud data" in the app, and a page `web/account/` that does the same after
  sign-in (Play's rule is a web way to ask for deletion without the app).
- Tie flight pages on the web (8.1) to the account when signed in, so a pilot can remove them from a new phone.
- Schema changes go through the Supabase tools while he is there (they ask him to confirm), mirrored in
  `backend/supabase/schema.sql` and tested in `test.sql`.
- Open with him: his answer on "Get Garud" (test version for anyone with a link, or as it is), the 12 months, pulse
  shown by default.

**Older next line (after 8.1):** his phone report on 0.1.84 to 0.1.93, fixes first. Then by his word, in the order offered: 8.4 accounts and cloud
sync (high effort; would also let a pilot remove web pages from a new phone), 8.5 Pro (needs his decision on free against paid). The CIVL letter waits for him.

**Done in chat 19, kept for the record. The plan was (chat 19 was started by the owner, chat 18 being at the chain limit):** the owner has already
said "Build web flight page" (Wave 8, 8.1 in `docs/MARKET_REVIEW.md`): a shared flight opened in any browser with its
stress map and a "Get Garud" button, and the same button on the live and tour viewers. Tell him in one line how heavy
it is, then build it; do not ask again. One chat, medium effort, no workflow. Starting points: `web/` holds the live
viewer published by `.github/workflows/pages.yml` to GitHub Pages; the live service is the Supabase project (`backend/`);
the app's share paths are `ui/ShareCardScreen.kt` and `ui/IgcShare.kt`; stress colours are in `ui/StressUi.kt`. Decide
and tell him where a shared flight is stored (it leaves the phone, so the pilot must choose to share, and must be able
to delete it). Latest app build: 0.1.91 (commit 0c6618b); the docs pushes after it make 0.1.92, same app. He has still
not tested 0.1.84 to 0.1.91 on the phone. Build tools: see "Build tools in a cloud chat" above; add `git fetch origin main`
and `git checkout main` first, the fresh clone can sit on an old commit.

**Next (after the first Wave 8 build, 31 Dec 2026):** his phone report, fixes first. He wants to keep building: next
in Wave 8 by his word, in the order offered: 8.1 flight page on the web, 8.4 accounts and cloud sync (high effort),
8.5 Pro (needs his decision on free against paid); 8.6 languages and 8.8 iPhone groundwork after release. The CIVL
letter (`docs/IGC_SIGNING.md`) waits for him. Older line, still true apart from build 3:

**Next (chat 18):** wait for the owner. He works cost-aware now: medium effort, no workflows unless he asks, say how
heavy a run is first. If he reports on 0.1.84 or 0.1.86 (or 0.1.74, 0.1.69), fixes come first. Otherwise build 3 on his
word, and prepare the signed IGC application. Ideas A, B and D stay parked until he raises publicity again.

**Next (chat 17), superseded by the decision above except for test reports and the open items:** wait for the owner. If he sends test reports on 0.1.74 or 0.1.69, fixes come first. Otherwise:
- **His pick of A, B or D** (he may also ask to combine, for example A with D's holds, or reject all three: then go
  back to the fifteen candidates and the supporting layers in `15-ideas.md` before writing new ones).
- **Step 2, design only the picked idea, with movement.** For A the first job is the eagle: the four postures as
  stills drawn hard and precise (the record says a person, an illustrator, should draw them; say so to the owner),
  then the flight page, the line drawing itself, the photo share. Use the canvas and `docs/design/big-ideas/`.
- **Step 3:** spec in `docs/specs/`, then build. Workflows need him to turn ultracode on or write the word.
- Before anything public: a trade-mark look at the eagle, the carabiner and the names (the record lists near marks:
  Salewa's eagle, Strava's orange); nothing in the record is legal advice.
- Still open from before: his choice of look, the phone-sideways question, reviewer names for G2 (decision 14), the
  newsletter URL (decision 12).

**Next (chat 16), now done (see "Chat 16" above):** wait for the owner. If he sends test reports on 0.1.74 or 0.1.69, fixes come first. Otherwise his
standing request is step 1b and 1c below, at the strength he chose (Fable, extra effort, ultracode: he must turn
ultracode on in the new chat, or write the word in his message, before workflows may run):
- **1b, ideas.** One workflow: about six idea writers with different lenses (for example publicity first, new pilot
  first, competition pilot first, the Garuda identity, the body and judgement, the air), each reading
  `docs/research/edge/SUMMARY.md` and the lanes behind their lens, each proposing two or three big ideas. Every idea
  states: one sentence a stranger could repeat; the owned shape; how it shows in the air, after landing and in the
  share; what it looks like with no pulse sensor; why it is new against the "taken" list in summary section 3. Then
  merge duplicates, and judge by lens: desire and publicity, flyable and safe, new (with a fresh web check of rivals,
  because the field moves weekly), buildable in the present code, fit with the owner's taste (heavy type, eye candy,
  Strava, Sports Tracker, Orca; he rejected thin type and rule-based colours). Keep 3 or 4.
- **1c, pictures.** One board per idea on a design canvas as in chat 14 (`docs/design/flight-mockup/README.md` says
  how), each showing three moments: in the air, after landing, what gets posted. Canva may make direction renders;
  never spend vidIQ credits. Check each mark still reads at coin size. Then give him ONE short page: 3 or 4 ideas, a
  picture each, one line on why and one on the risk. He picks one.
- **2 and 3:** design only the one he picks (with movement), then a spec, then build.
- Still open from before: his choice of look, the phone-sideways question, reviewer names for G2 (decision 14), the
  newsletter URL (decision 12).

**Next (chat 15), now replaced by the lines above:** first the owner's report on 0.1.74 (G1 checklist at the end of `docs/specs/g1.md`) and on 0.1.69,
fixes before anything new. Then his choice of look (six palettes or sport-watch style) and whether to build the speed
dial and the direction ring; if yes, write a spec first. Older next line, still true:

**Next (chat 13 or 14):** the owner's report on 0.1.74 (G1 checklist at the end of `docs/specs/g1.md`) and on 0.1.69
first, fixes before anything new. Then G2 (learning cards) needs the reviewer names (decision 14). Owner still to give:
the newsletter URL (decision 12; the field in atlas.json is empty and its link hidden until set).

**Wave 5 checklist for the owner:** end of `docs/specs/wave5.md` (11 steps; most important: the restart test,
swipe Garud away during a real recording and reopen it; import an IGC; export the zip).

**Next (chat 10, same as planned for chat 9):** his reports on 0.1.45 (and 0.1.33/0.1.39 if they come) first, fixes before anything new. Then ask
him which wave next from `docs/MARKET_REVIEW.md` (committee order: Wave 6 in the air and Wave 7 judgement and
progress, then Wave 8 growth and business). Owner decisions still open: Play account type (organisation with D-U-N-S
vs personal), money (free vs Pro, Play Billing exception), tour clients Pro free, iPhone timing. Known follow-ups:
stand-down flow after a restart by Android on Android 11 and 14 (check on his S26), battery cost of crash detection,
stress colours and centring scores on real flights, OpenAIP `pos` on the phone, airspace near Gardermoen.

**From 23 Dec 2026 the work is the feature programme in `docs/ROADMAP.md`** (Wave 0 foundations, then Waves 1 to 4).
Chat 4 runs it. First: ask the owner his test report on 0.1.16 and decisions D1 to D4 in one message (D4 is
needed for Wave 0), fix anything his report shows, then start Wave 0. Target: Wave 1 build on his phone by 10 Jan 2027,
before the Kenya tours (18 Jan).

### Chat 37 (1 Jan 2027): the Emergency page (step 24) and the second part of the safety notice (step 23), build 0.1.157

The owner asked what to do with his two photo sets from chat 36 (Suunto's notice; another app's Emergency page), then
said "do all parts of both points and send me screenshots". Built in one go:

- **Emergency page** (`ui/EmergencyScreen.kt`, `data/Emergency.kt`, `data/EmergencyStore.kt`,
  `data/EmergencyNumbers.kt`; route `emergency`). Opened from the home tile (now "Emergency"; the contact is set from
  the page, the old SOS page is still behind "Set an emergency contact"), from the in-flight SOS card (button
  "Position to read out, numbers, what to do", laid over the flight screen), and after a crash countdown runs out.
  Position in big figures with Copy / Share / Read aloud (own TextToSpeech, digits one by one); battery; daylight
  (NOAA sunrise formula); numbers by country (country from the phone network, else SIM, else language; can be changed;
  kept in prefs `emergency_country`); hold to text the contact; nearest road, track, landing fields, huts and shelters;
  eight advice cards, two with drawn arm signals.
- **Numbers:** 34 countries, each read on an official page on 1 Jan 2027 by a research agent; the list and the sources
  are in `docs/research/emergency-numbers.md`. Numbers that could not be read on a page were left out. Other countries
  get 112 and a line that says so. **Check again yearly.** Slovakia's mountain rescue got a new number, 153, in Dec 2026.
- **Roads and huts:** two Overpass questions (roads and tracks within 6 km, huts and shelters within 40 km), saved per
  area in `files/emergency/`, fetched with "save the map for an area" (`saveCablesFor`) and quietly by the page itself
  when nothing is saved and there is signal. Refreshed after 30 days. Roadside emergency phones were tried and dropped:
  round Interlaken they were 39 of 57 answers and belong to road tunnels.
- **Age of saved data** (`ui/Caution.kt`): `SavedDataTile` on the goal page and at the top of "Airspace and terrain"
  in settings; "Saved ..." on the airspace legend; caution lines on the forecast page, on a tapped airspace and under
  "Landing fields in reach". Old means more than 28 days.
- **Wording for review:** `docs/release/SAFETY_WORDING_FOR_REVIEW.md` holds the notice, the cautions and the advice
  cards. Nobody outside has read it. The owner should give parts 1 and 2 to a lawyer and part 3 to an instructor or a
  rescue professional before a public release.
- **Checks:** 1,107 unit tests pass (11 new, `Step24Test`, with real Overpass answers for Beatenberg in the test
  resources), lint clean, 134 new texts in the five languages, pictures of every new screen with Paparazzi (removed
  again) sent to the owner. **Not checked:** on a phone (Read aloud, the country found from the network, the silent
  look-up, the page over a running flight); the privacy policy draft does not yet mention that the page asks
  OpenStreetMap's server for roads near the position and the phone's Geocoder for the place name.
- **Owner's checklist for 0.1.157:** open "Emergency" on the home page; is the position right and does Read aloud
  speak it; is the country right; do road, landing field and hut make sense where he stands; in a simulated flight,
  SOS, then the new button.

### Chat 37, second part (1 Jan 2027): Emergency page second round, build 0.1.158; the owner's new rule; steps 25 and 26

- **The owner's rule (now in `CLAUDE.md`):** he wants Claude's own thinking, not plain execution. He said the chat
  was "just doing what I'm asking without applying your own intelligence". When he floats an idea, come back with a
  better one and a recommendation, briefly; once he says go, carry on by own judgement.
- **Built, 0.1.158:** Call bar fixed at the bottom; "What to say" block; two direct lines, then "More numbers"; tap a
  place to open it in the map app (`geo:` link); "Be seen and heard" (`DistressSignal` in `EmergencyScreen.kt`: torch
  through CameraManager, a 3 kHz tone on the alarm channel at full volume, the pilot's volume restored on leaving);
  "Low power mode" (`EmergencySaverContent`: black, window brightness 0.03, GPS every two minutes, a button to the
  phone's battery saver). 1,108 tests, lint clean, 26 more texts in five languages. **Not tried on a phone: the torch,
  the tone, the dimming.**
- **Claude's own view, which the owner approved ("yes proceed according to your own intelligent brain"):**
  monochrome saves nothing (black pixels and a locked screen do); an app cannot close other apps; with no coverage the
  radio hunting for signal is the big drain; and a remote pilot is saved by someone knowing he is overdue, not by a
  longer-lasting phone. Hence:
  1. **Step 25, overdue alert, next to build.** "Back by 18:00" set before take-off; no check-in by then, and the
     contact gets the last known position from the live service. Design points to settle while building: the contact
     must need no app (e-mail through a Supabase function is free; SMS costs and needs his word); a grace time and one
     reminder to the pilot before the contact is told; landing with signal checks in by itself; the time can be pushed
     back in one tap; honest wording that it needs live tracking on and that the last position is only as fresh as the
     last signal. Supabase changes that only add are approved; the connector may ask him to confirm.
  2. **Step 26, stranded mode**, replacing the first low-power page: see `docs/STRATEGY.md`. With it, the Emergency
     page's first screen is cut to three big choices.
- **Asked, not answered:** in Kenya or the Himalaya, when he lands out, is there usually no signal at all, or a weak
  one that comes and goes? It decides how much weight the hourly phone-on plan and satellite SOS get.
- Step 21, the reach map, comes after these two.

### Chat 38 (1 Jan 2027): step 25, the overdue alert "Back by"; the owner's three map looks

- **0.1.158 sent** to the owner as a file at the start (Emergency page, second round).
- **Step 25 built, build 0.1.159, sent to the owner as a file.** Server: `backend/supabase/schema.sql`, last section (tables `due_back`, `due_mail`; `set_due`,
  `check_in`, `_garud_due_tick` every minute by pg_cron; e-mail through Resend with `pg_net`, key and sender read from
  Supabase Vault: `garud_mail_key`, `garud_mail_from`; wording in six languages in `_garud_due_words`). Live as
  migrations `garud_due_back_tables`, `_words`, `_functions`; pg_net switched on. The live functions are byte-equal
  to the file (hash compared). `test.sql` covers it with stand-ins for pg_net and the vault; tried from outside with
  curl. App: `data/DueBack.kt` (plan, logic, sync with a WorkManager retry), `record/DueAlarm.kt` (two inexact alarms,
  the notification with "I'm down safe" and "+1 hour", boot receiver), `ui/DueBackScreen.kt` (page, home card,
  `DueBackWords`), route `dueback`, `Sos.email`, `LiveFeed.wanted` also true while a plan runs, link page
  `web/live/index.html` shows the plan. `Step25Test` (9). 55 texts in five languages.
- **Claude's own design calls (tell him if he asks why):** landing never checks in by itself; the check-in is one
  tap and Garud asks at the right moments (15 minutes before, at the time, when a recording ends). The server holds
  the e-mail while it still sees the pilot moving faster than 4 m/s in the last 15 minutes, three hours at most. A
  set time sends positions for that flight even with live tracking off. The page says in orange when nobody is
  watching. The SMS plan ("Send Anna the plan") is the part that needs no server at all.
- **Not switched on: the e-mail.** Owner step J: (1) account at https://resend.com/signup ; (2)
  https://resend.com/domains , "Add domain", a subdomain of paraglidingatlas.com, add the DNS records it shows where
  his domain is managed, "Verify"; (3) https://resend.com/api-keys , "Create API key", sending access; (4) Supabase,
  project Garud, Integrations, Vault, "Add new secret": name `garud_mail_key`, value the key; a second one
  `garud_mail_from`, value `Garud <alerts@the-verified-domain>`. Then set a plan ten minutes ahead with his own
  address as the contact and wait. The same Resend account can be the SMTP sender for the account sign-in (step E).
- **Not tried:** anything on a phone (alarms in Doze, the notification buttons, the boot receiver), a real e-mail,
  pg_net's response table on the live project (the retry reads `net._http_response`).
- **Ideas not built:** an e-mail to the contact when a crash alert runs out (the pipe is there now); SMS (costs
  money, needs his word); the guide's tour list showing "overdue".
- **Maps (owner, chat 38): "the biggest pain point in this build".** He sent three pictures, saved in
  `docs/design/reach-map/owner-refs/`: `dark-glow.webp` (dark base, bright spots for thermal hotspots and skyways,
  for dark mode), `light-relief.webp` (shaded relief with height tints, for light mode), `route-poster.webp` (one
  route as a poster: muted relief, red line, peak names, height profile). Claude answered: one engine, three jobs;
  the relief must go pale under the height bands in flight; the dark map is for the ground, not full sun; the poster
  look is for the debrief and the share picture. **He wants to talk about maps openly next, before step 26.** Do not
  build; think with him (rule in `CLAUDE.md`). Read `docs/research/maps.md` first.
- **Step 26, stranded mode, built, build 0.1.161, sent to the owner as a file (2 Jan 2027; owner: "build the stranded mode and let's talk about the maps").**
  `data/Stranded.kt` (state, `StrandedLogic`, send with a WorkManager retry), `ui/StrandedScreen.kt`, the hourly buzz
  in `record/DueAlarm.kt` (`ACTION_HOUR`), server `send_help` (migration `garud_send_help`, live, equal to the file).
  `EmergencyContent` has `startFull` (true for pictures and old callers) and opens on three choices from the app.
  `EmergencySaverContent` and its advice are gone. `Step26Test` (6), 40 texts in five languages. Not tried on a phone.
- **Maps talk, so far (nothing built).** Claude's view given: the engine is the problem (stretched hiking pictures);
  his three pictures are all height data drawn on the device; MapLibre fits them better than mapsforge (soft shading,
  glow, tilt) at the price of rewriting every map screen; prove it first on the debrief map only, in-flight last.
  Moving around: in flight the map follows and zooms by itself, big buttons and volume keys, "look around" that snaps
  back; on the ground fingers, tilt, tap for a card, a look and layers button, search, an hour slider for the glow
  map. **Asked him, not answered:** what hurts most (blurry, cluttered, or shows nothing a pilot needs), and where he
  looks at a map more (air or ground). A voice call runs beside this chat; its assistant told him the e-mails work:
  corrected in chat (they wait for step J).
- **The owner's worry (2 Jan 2027, late): "This is going to be an endless build... giving me a lot of anxiety."** He
  fears idle nights and sees maps, connector and competition all open and nothing refined. Claude's answer: the
  feeling comes from steps being added faster than they are tested (27 steps built, almost none seen on his phone);
  the cure is a finish line, not more speed. Agreed for the night: **steps 27, 28, 29 in that order, without
  waiting for him** (details in `docs/STRATEGY.md`). Advice given: after these three, no new step until he has done
  one phone session; then refinement from his reports. Hold to that and say so if he floats new features.
- **Maps talk, where it ended:** he said XCTrack is all about the map and competitions are flown on it; Garud misses
  that. Checked: the in-flight map already draws cylinders, the optimised line and the goal line (`ui/FlightMap.kt`,
  `TaskMarks`), but the task figures sit in boxes on other pages. His answer on which numbers: "the most important
  ones that are task related". Claude's set by phase is in step 27.
- **Claude connector:** he wants it for any pilot. Supabase has the OAuth 2.1 server for MCP (checked in its docs).
  Scope in step 28. A voice call runs beside the chat; treat what its assistant says as unconfirmed.
- **Next (chat 39, started by chat 38): build step 27, then 28, then 29, through the night.** Send each build as a
  file with a short checklist. Build tools: SDK in `/opt/android` via `sdkmanager` (`platforms;android-36`,
  `build-tools;36.0.0`), `~/.gradle/init.d/mirror.gradle` with the mirror first; local Postgres 16 for
  `backend/supabase/test.sql` (`pg_ctlcluster 16 main start`, copy the folder to `/var/tmp` so user postgres can read).

### Chat 39 (2 Jan 2027): the overnight run. Step 27, the task map, build 0.1.164

- **Started by chat 38 with the owner asleep; he agreed to the overnight run (27, 28, 29, no waiting).** After the
  three: no new step, refinement from his phone test (say so if he floats features).
- **Step 27 built, build 0.1.164, sent as a file.** New page `FlightPage.RACE_MAP` (id `racemap`, code 9, tab "Race",
  `taskOnly` like Task). `data/RaceMap.kt` (pure: `RacePhase`, `phase`, `aim`, `startHint`, `frame`, `zoom`),
  `ui/RaceMapUi.kt` (`RaceMapPage`, `raceFigures`, `raceHeader`), `FlightMap` got `fit` and `zoomBias` (the map
  zooms to a frame) and `TaskMarks.aimFrom/aim` (the solid line and ring). A setup saved before the page existed
  gets it after Task with Task's on or off (`FlightPagesCodec.decode`). `AutoPage.onStart` opens it. `Step27Test`
  (6); four old page tests updated for the extra page. 30 texts in five languages. Looked at as pictures (Paparazzi,
  needs `-x checkDebugAarMetadata` with compileSdk 35 now that Health Connect asks for 36; removed again).
- **Claude's own design calls:** a flight page, not a screen of its own, so SOS, lock, sound and land stay; north up
  (a turning map is a later refinement if he asks); the zoom moves in half steps; final glide holds through a 100 m
  dip; the start is said in words, not only drawn.
- **Not tried:** anything on a phone (the zoom to a frame uses osmdroid's own sum; the 12 s snap back; the buttons
  under the lock). Phone checklist given to him with the build.
- **The owner asked (mid-build): "what things got missing, that we started and then forgot?"** Answer given: the
  original body-and-brain idea has never been seen working (no strap), the watch app, the game after G1, the reach
  map, faster vario, the CIVL letter, sign-in (step E), the e-mail sender (J), the PureTrack key (I), more sites (H),
  the Play Store half done, ideas A, B, D and Pro shelved on his word. Biggest: nothing tested on his phone since
  0.1.84. Promised him one short "your clicks" list with direct links after the night's three pieces.
- **The night lost six and a half hours.** A Supabase call hung from about 00:40 to 07:13 UTC and the chat stood
  still; nothing was damaged. Told him plainly. Step 29 was therefore not reached in the night.
- **Step 28, the Claude connector, built on both sides, build 0.1.166, sent as a file. Closed until owner step K.**
  *Server* (`backend/supabase/schema.sql`, section "Step 28"; README section): `cloud_flights.summary` and
  `summary_stamp`, table `claude_access`, `claude_state`, `claude_set`, `cloud_summaries`, `claude_read` (profile,
  flights, flight, stats, compare). Live as migrations `garud_claude_tables_and_switches` and `garud_claude_read`;
  the live functions are equal to the file (hashes compared). Edge Function `claude`
  (`backend/supabase/functions/claude/index.ts`, verify_jwt off, version 1): the docs' own pattern
  (`@supabase/server` `withOAuthProtectedResource` + `withSupabase({auth:'user'})`, `@modelcontextprotocol/server`
  `createMcpHandler`), five read-only tools. Tried with curl: 401 with the sign-in challenge, and the metadata
  document. `test.sql` has the cases (stand-in `auth.jwt()`), all pass on local Postgres 16.
  *The lock* (end of `schema.sql`, "Step 28, the lock"): `_garud_uid()` and the four storage rules refuse a token
  with a `client_id` claim, so a token given to Claude reaches `claude_read` only. Tested locally. **Not applied
  live: it changes existing functions, and his standing yes covers additions only. Ask him; apply it (one
  migration, text in the file) before he flips the switch.**
  *Website:* `web/claude/index.html` (supabase-js from a CDN: sign-in by code for existing accounts, the question,
  grants with Disconnect). Opened in a browser here; the OAuth calls cannot be tried until the switch is on.
  *App:* `data/ClaudeLink.kt` (summary, profile, due list), `AccountApi.claudeState/claudeSet/putSummaries/
  claudeOpen`, `CloudSync.syncClaude` and `setClaude`, `AccountState.claude`, the tile in `ui/AccountScreen.kt`.
  `Step28Test` (6), 16 texts in five languages. Privacy policy paragraph in `docs/release/PRIVACY_POLICY.md`.
- **Owner step K, the exact clicks (given to him):** (1) say "yes, apply the lock"; (2)
  https://supabase.com/dashboard/project/iwkmnclwmyhbbgifigvv/auth/url-configuration , Site URL
  `https://paraglidingatlas-maker.github.io/Garud`, Save; (3) same project, Authentication, OAuth Server: switch
  on, Authorization Path `/claude/`, "Allow dynamic client registration" on, Save; (4) in the app: Account, sign in,
  switch on "Let Claude read my flights", "Sync now"; (5) in Claude: Settings, Connectors, Add custom connector,
  name Garud, address `https://iwkmnclwmyhbbgifigvv.supabase.co/functions/v1/claude`. The project already signs
  with ES256. Sign-in by e-mail needs step E or J to be dependable (Supabase's own sender is limited to a few
  mails an hour).
- **Unknowns to check at the first real try:** whether Supabase joins a Site URL that has a path with the
  authorization path as hoped (else the consent page must move to a domain root, e.g. a subdomain of
  paraglidingatlas.com); the grant list's exact shape (`getUserGrants`); Claude's dynamic registration against it.
- **Next: step 29,** the map engine proved on the debrief map only (MapLibre, light relief look). Then no new step:
  refinement from his phone test.
- **Handed over to chat 40 (2 Jan 2027, about 07:30 UTC).** Chat 40 builds step 29 without waiting for him (it
  is the third piece of the agreed run): MapLibre on the debrief map only, light relief look
  (`docs/design/reach-map/owner-refs/light-relief.webp`), read `docs/research/maps.md` first; the old map stays
  everywhere else and as the fallback. Send the build as a file with a short checklist. After it: add no step.
  **Open with the owner, asked in chat 39's last message:** "Apply the lock for the Claude connector?" If he says
  yes in chat 40: apply the section "Step 28, the lock" from the end of `backend/supabase/schema.sql` as one
  migration (`garud_claude_lock`), compare the live `_garud_uid` with the file, then give him the clicks of step K.
  Also promised to him: one short "your clicks" list with direct links for steps E, J, I, F and K.

### Chat 40 (2 Jan 2027): step 29, the new map engine on the debrief map, build 0.1.169

- **Started by chat 39; the owner had agreed to the run of three without waiting. This was the third. After it: no
  new step; refinement from his phone test (say so if he floats features).**
- **Step 29 built, build 0.1.169, sent as a file.** `data/ReliefStyle.kt` (pure: the whole map as one MapLibre style
  document: `range` fits the colours to the flight's heights, `stops`, `bounds`, `zoom`, `flight` makes the track
  and marks as map data, `json`), `ui/ReliefMap.kt` (`ReliefEngine.view` makes the map view, null if the engine
  cannot start; `DebriefMap` picks new or old, the two buttons, "Full screen" as a dialog), called from
  `StressSection` in `ui/StressUi.kt` (the tile is 300 dp tall now). Setting `newMap` (on). `Step29Test` (6),
  5 texts in five languages. MapLibre Android 13.9.0 (`org.maplibre.gl:android-sdk`); it is built with Kotlin 2.2,
  so **the project moved from Kotlin 2.0.21 to 2.1.21** (one fix: `nowMs` in `shared/src/nativeMain`). 32-bit x86
  is left out of the app file (`abiFilters`). App file about 62 MB, from 25 (engine: about 13 MB a processor kind).
- **Data sources, both new, free, no key, credit on the map, in the privacy policy:** height data
  `tiles.mapterhorn.com` (Terrarium, 512, webp), water, roads, names and fonts `tiles.openfreemap.org`
  (OpenMapTiles layout; OpenFreeMap's page says commercial use is allowed and there are no limits, no guarantee
  either). Mapterhorn's page states no usage terms beyond attribution: ask or self-host before a public release.
- **Claude's own design calls:** colours fitted to the flight (lowest point minus 50 m to highest point, at least
  600 m of span); multidirectional shading, kept light; no paths, no contours, few names; track with a white edge;
  the old map one tap away, and the fallback offline or if the engine fails; texture mode so the map sits in the
  scrolling page with rounded corners; north up, no tilt (the engine has no 3D ground in use yet).
- **How the look was tuned:** the style document is plain MapLibre, so it opens in a browser too.
  `Step29Test.theStyleIsAWholeDocument` leaves `app/build/relief-style.json`; it was drawn with maplibre-gl 5 in
  headless Chromium here. The Android engine shades harder than the browser one: judge shading on the virtual
  phone's picture, not in the browser.
- **Proof so far:** `ReliefMapTest` (androidTest) draws the debrief style on the build server's virtual phone over
  the network, checks that ground colours and the flight arrived, and keeps `new-map.png` (in the artifact
  `virtual-phone-report`, folder `outputs/connected_android_test_additional_output`; `gh api
  repos/.../actions/artifacts/ID/zip` fetches it). First picture: `docs/design/reach-map/step29-virtual-phone.jpg`.
  If the virtual phone has no network that test fails; the app file is still built.
- **Not tried:** his phone (sharpness, speed, the touch inside the scrolling page, full screen, the switch),
  the fallback without signal, a flight with stress colours on a real pulse.
- **Known limits to tell him if he asks:** the new map needs signal for an area it has not shown before; nothing is
  saved ahead for flying (that belongs to step 21); only the track map in the debrief uses it; the Replay, moment,
  thermal and XC route maps are still the old one.
- **The lock for the Claude connector is applied** (the owner answered "Ok" in chat 39, which applied migration
  `garud_claude_lock` and compared the live `_garud_uid` with the file; chat 40 saw the migration in the live list).
  Step K is now only clicks 2 to 5 of the Chat 39 part. The "your clicks" list (E, J, I, F, K) was given to him
  with build 0.1.169. Build 0.1.170 is this notes push, the same app.
- **Next:** his phone report on 0.1.169 and the older builds. No new step.
- **Owner asked (2 Jan 2027): the Seeed "X1", does its chip do all the tracking, can it serve a standalone
  device later, and "save the costs".** Looked up, nothing built, no step added.
  *What it is:* Seeed SenseCAP MeshTracker X1, a card (90 x 57 x 8 mm, 45 g, IP66, no screen): Nordic nRF52840,
  Semtech LR2021 radio (863 to 928 MHz, 22 dBm), two-band GNSS (L1 + L5), barometer, buzzer, Bluetooth 5,
  1100 mAh, CE and FCC. Sold with Meshtastic firmware, which does no aviation tracking.
  *Tracking:* with the free SoftRF firmware ("Card Edition Mk III", its wiki, July 2026: no critical hardware
  issues) the table lists FANET+, OGN tracker, ADS-L, FLARM (air protocol V7), P3I, and receiving ADS-B and UAT.
  It never sends ADS-B. SoftRF says it implements "a reasonable minimum" of each protocol. The FLARM part is
  not FLARM's own and not licensed: for a product of ours use FANET, ADS-L and OGN only. Not tried by us.
  *For Garud now:* SoftRF devices are among those step 15 reads over Bluetooth, so one X1 is the cheapest way to
  try step 15 for real.
  *For an own device:* the chip can be used; the X1 has no screen, so it is the radio part, not the instrument.
  SoftRF is GPL v3: firmware built on it must be published. Seeed's product page has a "Customization" link
  (its Fusion service); what it offers for this board was not checked.
  *Costs saved here.* Known: X1 USD 49.90 at seeedstudio.com (SKU 100093876) plus shipping and Norwegian import
  VAT of 25 %. **Claude's rough estimates, not quotes:** route 1, Garud app plus an X1 sold or recommended as it
  is: no development cost beyond our time. Route 2, X1 with our own SoftRF settings or branding through Seeed:
  a minimum order, price to be asked. Route 3, an own Android instrument with this radio inside: electronics and
  case design, radio approval for Europe (CE RED) in the range of EUR 5 000 to 15 000 per model, tooling for a
  case of several thousand, and a first batch paid up front; in all tens of thousands of euros before the first
  sale. Get real quotes before relying on any of these.
- **Owner asked (2 Jan 2027) about a Swiss ADS-L law for 2027 or 2028, and what else is coming.** Web search
  only, secondary sources, no official text read; check with the authority before a design is fixed.
  *Switzerland:* FOCA (BAZL) plans a duty to be electronically visible in class E and G airspace, by ADS-B Out or
  ADS-L; for paragliders and hang gliders ADS-L Out, sending only. Dates moved: 1 Jan 2027 in the May 2025 white
  paper, then publication mid-2027 and in force mid-2028; FlyVisible reports the Swiss free-flight association
  saying on 13 Nov 2026 that the ordinance is put back, so free flight about 2029. Nothing is in force.
  *EU:* EASA says no ADS-L mandate is foreseen; ADS-L is one accepted way to be visible inside U-space
  (SERA.6005(c)). *UK:* the CAA consulted until 22 Sep 2026 on ADS-B Out for most aircraft below FL100 (ADS-B,
  not ADS-L); the gliding and free-flight bodies oppose it. *France, Germany, Austria, Netherlands:* nothing
  found. *Makers:* Naviter (Oudie N, Omni), Skytraxx, XC Tracer, Flymaster and Syride are adding ADS-L.
  *For an own device:* ADS-L Out and FANET are the must-haves, ADS-B receiving a bonus, licensed FLARM optional;
  a phone cannot send ADS-L, so the app alone needs a carried device. No step added.
- **Owner asked (2 Jan 2027): is FLARM still needed beside FANET and ADS-L?** Yes, today. Found (FLARM's shop,
  Helipaddy, flieger.news; secondary for the receiving part): FLARM sells "ADS-L Out" as a paid licence for
  PowerFLARM Core, Fusion and Portable (firmware 7.24 or later): that is sending. Receiving ADS-L on those is
  limited (FLARM says it keeps FLARM performance first); Classic FLARM, which most gliders carry, cannot do ADS-L
  at all; a new FLARM module that hears both is announced. So a device with only FANET and ADS-L is not seen by
  most gliders and helicopters today, and sees a glider only if its owner bought ADS-L Out. "FANET+" itself means
  FANET with licensed FLARM. FLARM is not only gliders: rescue helicopters and many light aircraft carry it.
  Outside Europe (USA, Australia, New Zealand, Canada): one search found nothing solid; still to look up.
  To do when the device becomes real: ask FLARM for the licence terms and price.
- **Europe, country by country (2 Jan 2027, searches in English, German, French, Norwegian, Italian; secondary
  sources).** Only Switzerland has a dated plan that touches free flight. Nothing found for Germany (DHV, DFS),
  France (FFVL, DGAC), Austria, Italy, Norway, Spain, Slovenia, Netherlands, Czechia, Poland: "nothing found" is
  not "no rule"; ask the national free-flight body before selling there. UK: ADS-B proposal, outcome not found.
  EU: ADS-L accepted in U-space only. *ADS-L itself is still moving:* Issue 2 published 1 Dec 2025; Issue 3 is
  in work (first draft to makers early 2027, reported as not backwards compatible with Issue 2), and "ADS-L
  Mobile" (over the phone network) is being specified by EASA, not in use. So a device must take firmware
  updates, and ADS-L Mobile could one day let the phone app alone count in U-space: watch it. FOCA's own advice:
  keep FLARM and add ADS-L until ADS-L users are the large majority. Cheap ADS-L senders exist (skyBlip Go from
  EUR 68, a vendor's own article). *Hardware (Claude's view, from what makers already sell):* all of it fits a
  pocket instrument. FANET, FLARM and ADS-L share one low-power 868 MHz radio; receiving ADS-B needs a small
  second receiver (the X1's radio does it under SoftRF). Only sending ADS-B or Mode S is sailplane territory
  (certified transponder, watts of power, four-figure price): leave it out. Skytraxx 5 already ships
  FANET, FLARM and ADS-L in a paraglider instrument.

### The instrument's radio and tracking: the plan of record (owner, 2 Jan 2027: "has to be worked upon without fail, in the app as well")

Aim: a paragliding instrument that leads on tracking today and stays current. Europe first. The research behind
it is in the Chat 40 part above (secondary sources; confirm before a design is fixed).

**In the instrument**
1. FANET, sending and receiving: how paragliders see each other.
2. ADS-L, sending and receiving: where Europe is heading (Swiss duty planned, about 2029 for free flight).
3. Licensed FLARM, sending and receiving: gliders, rescue helicopters and many light aircraft still depend on it.
   Never the unlicensed SoftRF kind in a product of ours.
4. ADS-B, receiving only: to see larger aircraft.
5. OGN comes with 1 to 3: its ground stations hear them.

**Left out:** sending ADS-B or Mode S (certified transponder, heavy, costly: sailplane equipment).

**What keeps it current**
- Firmware that the app can update: ADS-L Issue 3 is in work and reported as not compatible with Issue 2.
- The app and the instrument as one thing: set up, shown and updated from Garud. Most rivals do not have this.
- Watch ADS-L Mobile (ADS-L over the phone network, being specified by EASA): it could let the phone app alone
  count in U-space.

**What this asks of the app (none of it built; no step yet, see below)**
- Show ADS-L and ADS-B traffic as well as FLARM and FANET. Step 15 already reads a device's traffic sentences
  over Bluetooth; check that ADS-L and ADS-B aircraft arrive through the same sentences and are named rightly
  (kind of aircraft, source) on the map and in "Nearest aircraft".
- Say plainly what the pilot is sending and what he can hear ("You send FANET and ADS-L. You hear FLARM"), since
  sending and hearing differ by device. ADS-L Issue 3 plans a label for exactly this.
- Set up the device from Garud (aircraft kind, identity, which systems are on) and update its firmware from Garud.
- A check before take-off that the device is linked and sending.
- By country: tell the pilot what is required where he flies, once rules exist (Switzerland first).
- A first real try with one Seeed MeshTracker X1 on SoftRF (USD 49.90): the cheapest test of step 15.

**Open, in this order**
1. FLARM's licence terms and price (decides point 3). The owner asks FLARM; Claude drafts the message.
2. The rules confirmed with the national free-flight associations (Switzerland, then Germany, France, Austria,
   Italy, Norway).
3. Battery and weight targets for the instrument.
4. Satellite SOS as a paid extra: a different job (help without coverage, no collision warning). Not decided.

**Costs:** kept in the Chat 40 part above (X1 price known; the rest are Claude's rough estimates, not quotes).

**Standing of this work:** recorded, not a step. The agreed order holds: the owner's phone test of 0.1.169
first, then refinement. When the tracking work starts it becomes a numbered step in `docs/STRATEGY.md`, beginning
with the app points above, which need no new hardware beyond one X1.

### Handed over to chat 41 (2 Jan 2027, about 11:00 UTC): replay his 367 flights through the in-flight logic

- **The owner's worry:** rivals' in-flight logic has been refined over years; Garud's has never flown. He said
  **yes** to replaying his library through the in-flight logic, in a new chat, at medium effort. He watches the
  cost ("are we just burning credits"): the replay must run as a program (a test), with the model only reading
  results and fixing. Report in a few plain lines what was wrong and what was fixed; no long tables.
- **What chat 25 already did** (do not repeat): after-the-flight logic over the 367 flights (`LibraryRunTest`,
  skipped unless `GARUD_LIBRARY_ZIP` is set; note `docs/research/library-run.md`): airtime, take-offs, landings,
  XC score, trophies.
- **What chat 41 does:** feed each flight second by second through what runs live in the air, and measure against
  what the whole track shows afterwards. In this order, stop when the returns fall off:
  1. take-off and landing found live: how many seconds late, how many missed or invented;
  2. circling and thermals: start found how late, thermals missed or invented, the core against the best climb
     of the finished circle, the "last thermals" marks and their drift;
  3. the wind estimate against the drift of whole circles, and how it jumps;
  4. glide, height on arrival and final glide against what then happened;
  5. false alarms: the crash alert, "dropped as a drive", terrain and cable warnings where saved data allows;
  6. automatic page changes and spoken call-outs: how often they fire in a flight.
  Fix what is wrong, replay, and keep the replay as a test that is skipped without the library.
- **How:** attach the private `paraglidingatlas-maker/garud-flight-library` (`add_repo`, read); build the full 1 s
  tracks with `tools/demo/build_demo.py <library> <zip outside the repo> 1`; nothing from the library goes into
  this public repository. Build tools: SDK to `/opt/android` (`platforms;android-36`, `build-tools;36.0.0`), the
  mirror init script, Kotlin is 2.1.21 now.
- **What the files cannot fix, say so if he asks:** the vario's speed and sound (files hold one height a second),
  GPS, battery and Android on his phone. Those need his step C.
- **His first phone evidence since 0.1.84 (2 Jan 2027):** a 33-minute simulated flight on his phone; he sent the
  samples CSV: 1,989 samples in 1,991 s, one a second, no gap over 1.013 s, all columns filled. The recorder
  survives half an hour on his phone. Asked, not answered: which build, battery at start and end, the sound, his
  three biggest annoyances.
- **Still waiting for him:** his look at the new map in 0.1.169 (checklist in the Chat 40 part); the clicks for
  the Claude connector (step K, clicks 2 to 5) and the e-mail sender (step J): he asked to be reminded; whether
  Claude drafts the message to FLARM. No new step: the replay is refinement.

### Chat 41 (2 Jan 2027): the 367 flights replayed through the in-flight logic, build 0.1.178

- **Done, as a test:** `InFlightReplayTest` (skipped without `GARUD_LIBRARY_ZIP`), note
  `docs/research/inflight-replay.md` with every number. 347 flights at a fix a second, 470 h, about a minute a run.
- **Fixed:** (1) thermal marks no longer move with the wind (the next climb is 10 times more often at the mark left
  in place); (2) the wind was estimated every second instead of once a circle (`WindEstimator`); (3) a thermal
  ended late, often only when the glider sank (`EventDetector.turning`, net turn of two 10 s halves, 60 degrees);
  (4) a glider held still by the wind "circled": the detector takes its own heading over 3 s of positions;
  (5) take-off by speed needs 25 m covered. Tests: `InFlightFixTest` (3), all 1,144 pass. Build 0.1.177 has the fixes; 0.1.178 (the naming note) is the same app and was sent as a file.
- **Right as it was:** take-off in every flight (told 18 s in), no landing in the air, the armed recording never
  stopped early or dropped a real flight, 4 of 2,258 thermals missed, call-outs 14 an hour.
- **Left, and why:** landing found live in 71 of 134 (the logger's wandering position reads as walking; a phone's
  own speed does not; needs his step C); the glide guess is off 55 m a km and errs low, no sum does better; the
  page switch is busy (18 an hour) and only the phone can say if that annoys. Not in the files: crash alert,
  terrain, cables, vario sound.
- **After-flight numbers moved a little:** more, shorter thermals in old flights when they are read in again
  (about 4,400 against 3,800 over the library); airtime 476 h (was 477). Nothing is re-read on the phone by itself.
- **Names, the owner's thinking so far (2 Jan 2027, "for your information, note this in the brief"; not final,
  nothing renamed):** **Atlas Flight Agent** is the platform and probably the app, named **AFA** in the Play Store.
  The instruments to come are **Griffin**, the beginner-friendly, smaller one, the size of a mobile phone, and
  **Garud**, the tablet one. "That is how we're going to launch this product." So "Garud" moves from the app's
  name to the larger instrument's. Do not rename the app, the package, the repository or the pages until he says so.
- **XCviewer (xcviewer.org) looked at for him (2 Jan 2027):** a Swiss one-man web app for after the flight and
  planning only (nothing in the air): 3D replay with 4K video export, up to 10 pilots side by side, route planner
  with FAI triangles, route optimiser, hike-and-fly planner, forecast models for the Alps (thermal model, valley
  breeze, foehn, flyability), a simulator. Free plan with limits, Pro 5.90 CHF a month; keeps a copy of uploads to
  train its models unless switched off. **Owner's decision:** 3D replay comes later; **planning tools and forecast
  models are to be built, he had planned them anyway and sees them as a necessity for an instrument in
  competition.** Not yet a numbered step: order and scope to be agreed with him after the phone test. Chat 41's
  advice: planning first (route and triangle planner on the task map, then an optimiser), forecasts from existing
  sources (wind by height, cloud base, lift along the route) before any model of our own.
- **Owner's decision (2 Jan 2027): "phone and web has to go hand in hand, like Strava does."** The planner, and
  what follows it, is built for both: plan at a desk on the web, fly it on the phone, see it again on the web. The
  shared module (8.8) and accounts with cloud sync (8.4) are the base for this.
- **XCBrain (xcbrain.com) looked at for him (2 Jan 2027):** a browser-only app for after the flight, maker not
  named on the pages read. Upload an IGC, get a written AI debrief built on computed thermals, glides between
  climbs, score and past weather; thermal coach (entry, centring, drift, exit height), progression across flights,
  private library. English, French, German. Free in beta, then Pro at CHF 39 a year. Nothing in the air, no
  planning, no airspace, no tasks. Garud already computes the same things in the debrief; what it lacks is the
  written debrief in plain words. Chat 41's advice: that is the natural use of the Claude connector (step 28) and
  later a debrief written in the app; candidate after the phone test, not a step yet.
- **XC Analytics (xcanalytics.fr) looked at for him (2 Jan 2027):** a French company's Android app for after the
  flight; reads IGC files on the device, nothing uploaded (privacy page of 2019). Splits a flight into phases
  (lift, gliding, floating, prospecting), "79 statistics and 37 charts" (left/right ratio, turning radius, time
  below 300 m above ground, efficiency spider chart), a Thermal Coach (9 measures) and Gliding Coach (6), by fixed
  rules, no AI; comparison with other pilots' tracks and group flights; FAI circuit found. No in-flight use, map,
  planning, weather or airspace on the pages read; price not stated. Worth taking: a few telling measures Garud
  may lack (turning left against right, time low above ground, prospecting as its own phase) and the comparison
  with another pilot on the same day. Not its count of charts. Candidate with the written debrief, not a step.
- **Volario (volario.app) looked at for him (2 Jan 2027): the closest rival of the four, the same idea as Garud.**
  One pilot in Munich (Maurus Kienmoser). Native iPhone and Android apps plus a browser version (sign-in, logbook,
  route planner): phone and web hand in hand already. In the air: vario (with a sensor-fusion "IMU vario"),
  cockpit, recording, navigation, all without signal; Bluetooth varios (XC Tracer, BlueFly, Flytec and others);
  race tasks with start gates, airspace with warnings and shortest way out, kk7 hotspots, thermal assistant,
  offline maps by region or route corridor, live tracking with groups. After: 3D replay, "Re-Play in Cockpit",
  flights compared side by side in 3D, logbook, season overview, photos and videos on the track, share images, 3D
  videos, signed IGC export, QR codes for routes and tasks. 11 languages. Free without ads; Pro by subscription in
  the stores (satellite map, offline maps, airspace warnings, task navigation, thermal assistant, sharing one's
  position). No AI, no written debrief, no forecast, no safety alerts (crash, overdue, emergency), no school side,
  no FLARM / FANET traffic on the pages read. What it has and Garud lacks: iPhone, the web planner, 3D replay and
  comparison, offline maps by route, 11 languages, a store listing and real pilots. Chat 41's advice: do not race
  it feature for feature; Garud's edge is what it keeps behind Pro being free, the safety side, the school side,
  the own instrument, and the co-pilot that speaks (written debrief, advice in the air). Not read: its plan,
  instruments and vario pages, the store pages, prices.
- **XCTrack's new site and the XContest airspace service looked at, and all six sites set against Garud in one
  table (2 Jan 2027): `docs/research/rivals-jan-2027.md`.** XCTrack is at 1.0.10 (21 Dec 2026): 70+ widgets, 30+
  devices incl. ADS-L receivers, airspace for 60+ countries with daily activations, XC Pro (premium maps, SkySight,
  rain radar, seasonal thermal map, spoken alerts). **airspace.xcontest.org has a documented service for other
  apps** (airspace data, activations, obstacles): only from one's own server, at a low rate, named in every
  request, and terms must be agreed with the operator first (airspace@xcontest.org). It would fill Garud's gap
  "by NOTAM: Garud cannot know". Nothing downloaded from it. **Open with the owner:** whether Claude drafts the
  message to XContest asking for terms (he sends it). Candidates after the phone test, in chat 41's order: planner
  on phone and web, airspace active today, written debrief with a few new measures, forecast along the route,
  another pilot beside you, 3D replay, iPhone. Ignore: own forecast models, simulator, walls of charts, paid tier.
- **Still waiting for him:** his look at the new map (0.1.169), steps K (clicks 2 to 5) and J, reminded with the
  replay report; whether Claude drafts the message to FLARM. No new step.

## 12. Open questions for him

- Which concept render is closest, and what to change.
- Adopt the October in-flight designs, or keep the new direction.
- Final app name and whether it sits under the Paragliding Atlas brand. His thinking on 2 Jan 2027: app and platform "Atlas Flight Agent" (AFA in the Play Store), instruments "Griffin" (phone size, beginners) and "Garud" (tablet); see the Chat 41 part.
- Play developer account: personal, or organisation through the ENK.
- Which watch he will buy (decides the Wear OS target).
- Whether blood oxygen and skin temperature are worth pursuing given the uncertainty.
