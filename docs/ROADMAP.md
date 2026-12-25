# Garud: feature programme

Written 23 Dec 2026 (chat 3). The owner asked to add **every** feature on the list below, "in the most professional
way possible, as an agency would", and approved using a swarm of agents ("I don't mind deploying a swarm of agents").
This file is the single checklist: nothing is built that is not here, and nothing here is dropped without the owner
saying so. Update the **Status** column as work lands. `docs/PROJECT_BRIEF.md` stays the source of truth for decisions.

Not in scope unless the owner asks again: the Record page (removed from the 0.1.16 build at his request).

## How the work runs

1. **Spec first.** Specs: `docs/specs/wave0.md` to `docs/specs/wave4.md`. Each feature has an id, what it does, what "done" means, what it depends on. Before a wave starts,
   the lead (the chat) expands that wave's items into a short design note in `docs/specs/<id>.md`: screens, data,
   maths, edge cases, tests. Owner decisions that block a feature are asked once, together, before the wave.
2. **Foundations before features.** Wave 0 builds the shared pieces every later feature needs, by one agent, in order,
   because they touch the shared files (`MainActivity`, `HomeScreen`, `LiveScreen`, the flight file format).
3. **Waves of parallel agents.** Each feature agent works in its own git worktree, owns its own new files, and touches
   shared files only through the hooks Wave 0 provides. 3 to 6 agents a wave. The lead merges, resolves overlaps and
   integrates.
4. **Quality gates, every feature:** unit tests for all maths and parsing; Paparazzi screenshots in light and dark,
   looked at by the lead (Paparazzi added only temporarily); an independent review agent that reads the code cold
   (correctness, safety, battery, permissions); Android lint with no errors; CI build green.
5. **One build per wave.** The owner installs it and runs a short test checklist written for that wave. His report
   opens the next wave; fixes go first.
6. **Safety features are labelled.** Airspace, terrain, crash detection and live tracking show "beta, do not rely on it"
   until tested on real flights. Rule 5 stands: no coaching in the air beyond a few simple alerts.
7. **Look:** Bento, light and dark, heavy weights, orange actions, red for SOS only. Writing in the app: short,
   factual, British spelling, no em-dashes.

## Owner decisions needed (ask before the wave that needs them)

| # | Question | Needed for | Default if he has no view |
|---|---|---|---|
| D1 | A small online service for live positions (tour mode, live tracking, crash alerts). Accept a hosted backend on his own account (Supabase free tier suggested; no Google Play Services) | Wave 3 | Supabase, his account, EU region |
| D2 | OpenAIP account (done 24 Dec 2026: key in CI secret / local.properties, never in the repo) for airspace data (free, needs an API key he creates) | Wave 2 | Ask; nothing else gives Europe-wide airspace freely |
| D3 | Which Atlas sites for the site guide, and whether to link podcast episodes | Wave 4 | Start with Kerio Valley and the tour destinations on paraglidingatlas.com |
| D4 | His wing (make, model, size) for speed-to-fly and glide | Wave 0 profile | Generic EN-B polar, marked "generic" (in use; details to come) |
| D5 | Watch model (Wear OS) | Later | Not in this programme |

Weather uses Open-Meteo (free, no key). XContest has no public upload interface: Garud exports a correct IGC for the
pilot to upload, and says so.

**Decided 23 Dec 2026:** D1, D2 and D3 use the defaults above. D4: wing details to come; until then the generic
EN-B polar, marked generic.

## Wave 0: foundations (one agent, in order)

| Id | Feature | Done means | Status |
|---|---|---|---|
| F1 | **Settings and pilot profile** screen: units, wing and polar (trim speed, sink, best glide), body weight, resting pulse, sound and voice options, demo mode moved here | Every later feature reads its options from one settings store; unit tests for polar maths | Done (0.1.20) |
| F2 | **Screen router**: one place for all screens and back behaviour, replacing the `page` strings in `MainActivity` | New screens are added without editing several files | Done (0.1.20) |
| F3 | **Flight file v2**: extra channels (accelerometer peaks, events, annotations, self-rating, voice notes, wind estimates) stored with each flight, old flights still open | Loader reads v1 and v2; tests | Done (0.1.20) |
| F4 | **Event bus in the recorder**: thermal entered and left, glide started, take-off and landing detected, used by voice, alerts, replay | Detection tested on the simulated flight | Done (0.1.20) |
| F5 | **Speech and alert engine**: text-to-speech queue with priorities, quiet periods, works with the screen off, respects the sound switch | Tested with the simulated flight | Done (0.1.20) |
| F6 | **Single-finding view** (open from the brief): tap a debrief finding to see that moment on the chart and map | Done on debrief | Done (0.1.20) |

## Wave 1: before the Kenya tours (target: build in the owner's hands by 10 Jan 2027)

| Id | Feature | Done means | Status |
|---|---|---|---|
| B1 | **Stress map**: the track coloured by pulse (relative to his own baseline), on the debrief map and the 2D chart, with the five tensest moments listed | Works on sample flights and on a flight with no strap (says so) | Done (0.1.23) |
| B2 | **Readiness check** before launch: 60-second reaction test, resting pulse and variability against his own baseline, sleep self-report, one focus point | Baseline builds over mornings; shows confidence | Done (0.1.23) |
| B3 | **Breathing routine**: guided 4-4-6 breathing with a timer, before launch | From home and from the readiness check | Done (0.1.23) |
| B4 | **Self-rating after landing**: how it felt (stress, confidence, fatigue), compared with the data in the debrief ("self-awareness gap") | Stored with the flight (F3) | Done (0.1.23) |
| B5 | **Voice note on landing**: 20-second recording pinned to a moment of the track; played back in the debrief | Microphone permission asked only when used | Done (0.1.23) |
| B6 | **Fatigue and drinking reminders**: spoken and shown, after set airtime and on long climbs at altitude | Configurable in F1, off-able | Done (0.1.23) |
| I1 | **Voice announcements**: altitude, average climb, goal distance and arrival, wind, at chosen intervals and on events | Uses F5; tested with screen off | Done (0.1.23) |
| S1 | **Retrieve mode**: after landing, one tap sends landing spot, map link and time to the retrieve driver (messaging app or share) | Uses saved retrieve contact | Done (0.1.23) |
| P2 | **Gear log**: wing and harness hours from the logbook, reserve repack and line check reminders | Hours add up from flights | Done (0.1.23) |

## Wave 2: analysis and the air

| Id | Feature | Done means | Status |
|---|---|---|---|
| A1 | **Thermal centring replay**: each circle drawn and coloured by climb, with the likely core marked | Tested on invented circles with a known core | Built, reviewed (Wave 2 build) |
| A2 | **Time split**: climbing, gliding, searching, per flight and per month | Trend chart over months | Built, reviewed (Wave 2 build) |
| A3 | **Animated replay** of the flight on the map with altitude, climb and pulse playing alongside | Play, pause, speed, scrub | Built, reviewed (Wave 2 build) |
| A4 | **Speed-to-fly**: MacCready speed from the polar (F1) and the sink around; in flight and in the debrief (how often he flew it) | Polar maths unit-tested | Built, reviewed (Wave 2 build) |
| I2 | **Airspace warnings** from OpenAIP: map layer, distance and height to the next airspace, spoken warning | Needs D2; offline copy for the area; beta label | Built, reviewed (Wave 2 build) |
| I3 | **Terrain clearance**: height above ground from elevation data (offline tiles for the area), warning when low and close | Beta label; tested on known terrain | Built, reviewed (Wave 2 build) |
| I5 | **Weather**: forecast for the site (wind by height, thermal strength, cloud base, rain) from Open-Meteo, on home and the goal screen | Works offline with the last download | Built, reviewed (Wave 2 build) |
| P1 | **Share card**: a good-looking flight summary image for Instagram, and IGC export ready for XContest | Share sheet; IGC validated | Built, reviewed (Wave 2 build) |

## Wave 3: online (needs D1)

| Id | Feature | Done means | Status |
|---|---|---|---|
| S2 | **Live tracking**: share a link; position every 30 s when there is signal, stored and sent later when there is not | Battery use measured; privacy switch | Built, reviewed (Wave 3 build; live service needs the owner setup) |
| S3 | **Crash detection**: hard impact then no movement starts a countdown; if not cancelled, alerts the contact through the live service and opens SOS | Beta label; tested with drops and the simulated flight | Built, reviewed (Wave 3 build; live service needs the owner setup) |
| T1 | **Tour mode**: the guide sees the group live on the map, their height and state (flying, landed, SOS), and coordinates retrieve | Guide and pilot roles; join by code | Built, reviewed (Wave 3 build; live service needs the owner setup) |

## Wave 4: cross-country and the Atlas

| Id | Feature | Done means | Status |
|---|---|---|---|
| I4 | **Tasks and turnpoints, final glide, live cross-country score** (free distance, flat and FAI triangles) | Scoring tested against known flights | Built, reviewed (Wave 4 build) |
| P3 | **Site guide**: Atlas destinations with take-offs, landings and hazards, linked to podcast episodes | Needs D3; offline | Built, reviewed (Wave 4 build; owner to check `docs/sites-review.md`) |

## Wave 5: ready for real pilots (owner said "start wave 5", 24 Dec 2026)

From the committee review (`docs/MARKET_REVIEW.md`, Wave 5). Spec: `docs/specs/wave5.md` (chat 8; four builders A: R1 R2 R9, B: R3 R4, C: R5 R6, D: R7 R8 R10).

| Id | Feature | Done means | Status |
|---|---|---|---|
| R1 | **First run**: demo mode off for new installs, three welcome cards, permissions explained before asking, "open settings" after a refusal, "Try a simulated flight" as a choice | A new install never starts a simulated flight by accident | Built, reviewed (Wave 5 build) |
| R2 | **Start in every home layout** | Start reachable at any time of day | Built, reviewed (Wave 5 build) |
| R3 | **Recording that survives**: battery-optimisation guide, restart and resume after a kill, visible errors, pre-flight check (GPS accuracy, barometer, strap, battery) | Tested by killing the service mid-flight | Built, reviewed (Wave 5 build) |
| R4 | **Auto start and stop** ("armed" mode) from take-off and landing detection | Tested on the simulated flight | Built, reviewed (Wave 5 build) |
| R5 | **Import flights**: one IGC file or a folder; full debrief, stats, gear hours | Tested with XCTrack, SeeYou and Flymaster IGC samples | Built, reviewed (Wave 5 build) |
| R6 | **Backup and export**: Android backup for flights, "Export all" zip, restore | Round trip tested | Built, reviewed (Wave 5 build) |
| R7 | **Better logbook**: site name, wing, notes, search and filter, edit; units in the list; pilot and wing in the IGC header | | Built, reviewed (Wave 5 build) |
| R8 | **Crash reports and feedback** without Play Services (opt-in, to the Supabase project) | | Built, reviewed (Wave 5 build) |
| R9 | **Calmer home**: hide no-data tiles when demo is off, logbook higher | | Built, reviewed (Wave 5 build) |
| R10 | **Glove and sunlight mode**: lock the flight screen, bigger SOS and mute, volume keys change page, high contrast, Stop in the notification | | Built, reviewed (Wave 5 build) |

## Waves 6 and 7: in the air, judgement and progress (owner picked "Waves 6 and 7 together", 24 Dec 2026)

From the committee review (`docs/MARKET_REVIEW.md`). Spec: `docs/specs/wave6-7.md` (chat 10; six builders A: 6.1 6.4,
B: 6.2 6.3, C: 6.5 6.6 6.7, D: 7.1 7.2 7.7, E: 7.5 7.6, F: 7.3 7.4).

| Id | Feature | Status |
|---|---|---|
| 6.1 | **Bluetooth vario input** (XC Tracer, BlueFly, Skytraxx and others; LK8EX1, LXWP0 and more) | Built, reviewed (Waves 6 and 7 build) |
| 6.2 | **Thermal assistant**: lift drawn around the circle, core marked, opens when circling | Built, reviewed (Waves 6 and 7 build) |
| 6.3 | **Choose your flight pages**: pick and order pages, custom box pages, a minimal Vario page | Built, reviewed (Waves 6 and 7 build) |
| 6.4 | **Altimeter setting**: Auto, QNH or take-off height; IGC stays on the standard setting | Built, reviewed (Waves 6 and 7 build) |
| 6.5 | **Battery planner** and low-power mode | Built, reviewed (Waves 6 and 7 build) |
| 6.6 | **Send to PureTrack** | Built, reviewed (Waves 6 and 7 build) |
| 6.7 | **Readiness from the watch or ring** through Health Connect | Built, reviewed (Waves 6 and 7 build) |
| 7.1 | **Go or no-go** from personal limits, forecast, readiness and currency | Built, reviewed (Waves 6 and 7 build) |
| 7.2 | **Currency check** (season, days since last flight, new wing, new site) | Built, reviewed (Waves 6 and 7 build) |
| 7.3 | **Fear and confidence trend**, return-after-a-scare plan | Built, reviewed (Waves 6 and 7 build) |
| 7.4 | **Licence logbook** per federation, PDF for the instructor | Built, reviewed (Waves 6 and 7 build) |
| 7.5 | **SIV and manoeuvre log** | Built, reviewed (Waves 6 and 7 build) |
| 7.6 | **Active piloting debrief**: collapse-like moments and recovery | Built, reviewed (Waves 6 and 7 build) |
| 7.7 | **Flyable for you** per site | Built, reviewed (Waves 6 and 7 build) |

## Proposed later (committee, 24 Dec 2026, waiting for the owner)

The owner asked a committee of agents what else would make Garud more usable in the market. The merged, ranked
answer is `docs/MARKET_REVIEW.md`: Wave 5 ready for real pilots (first run, reliable recording, IGC import, backup,
better logbook), Wave 6 in the air (Bluetooth varios, thermal assistant, custom pages), Wave 7 judgement and progress
(go/no-go, currency, fear trend, licence logbook), Wave 8 growth and business. Nothing moves into this file until
the owner picks.

## Release

After each wave: version bump, release notes in plain words, owner test checklist, then the brief updated. After
Wave 2, prepare the Play Store closed test (release key, listing, privacy policy, data safety form) if the owner has
chosen the developer account type.


## Game layer (approved 25 Dec 2026)

The owner approved `docs/GAME_CONCEPT.md` and the order G0 (foundations and number fixes), then G1 (trophies,
passport, discovery). G2 (learning cards) and G3 (tours) follow when he picks them. Safety rules in section 4 of the
concept are binding for every game wave.
