# Garud: what to add next for the market (committee review)

24 Dec 2026, chat 7. The owner asked the committee of agents "what else can we add in the app to increase its
usability in the market". Four agents worked separately: competitors and market standards, pilot types and their
jobs, market fit and money, and a fresh-eyes usability audit of the code. This file merges their reports. Nothing
here is built until the owner picks it; picked items move into `docs/ROADMAP.md` as Waves 5 onwards.

## What the committee agreed on

1. **Most pilots already own a recorder** (XCTrack, a Bluetooth vario, Flymaster). They will not swap it for a new
   one. Garud wins as the brain before and after the flight: readiness, judgement, debrief, progress, body data.
   Nobody else combines the track with pulse and variability; the plain AI debrief alone is already being copied
   (Skyvarg, Dec 2026).
2. **Importing past flights (IGC files) is the biggest unlock.** Three of the four reports put it first: pilots keep
   their instrument, Garud fills the logbook, baselines and gear hours from day one.
3. **The first real flight must not fail.** Demo mode is on by default, so a new pilot who taps Start gets a
   simulated flight; there is no Start tile before 11:00; Samsung battery saving can kill recording with no restart;
   nothing reports crashes. Any of these makes a one-star review.
4. **Safety stays free** (SOS, crash alert, live tracking, airspace). Money, if any, comes from coaching history,
   cloud backup and guide or school licences. For the owner, Garud's main value is selling tours and building the
   Atlas brand; subscription income in a market of about 127,000 pilots is small (1% reach, 10% paying at EUR 30 is
   about EUR 4,000 a year).

## Proposed waves (ranked inside each)

### Wave 5: ready for real pilots (before the closed test)

| # | Addition | What | Effort |
|---|---|---|---|
| 5.1 | First run done right | Demo mode off by default; three welcome cards (what Garud does, permissions with reasons, SOS contact and wing); "Try a simulated flight" as a choice; button to open phone settings when a permission was refused | S |
| 5.2 | Start always there | Start in every home layout (today the morning layout has none) | S |
| 5.3 | Recording that survives | Battery-optimisation guide (Samsung), service restarts and resumes the flight file after a kill, visible error when GPS or the service fails, pre-flight check (GPS accuracy, barometer, strap, battery) | M |
| 5.4 | Auto start and stop | "Armed" mode: recording starts at take-off and stops after landing, from the detector that already exists | M |
| 5.5 | Import flights | One IGC file or a whole folder (XCTrack, SeeYou, Flymaster exports); full debrief, stats and gear hours on them | M |
| 5.6 | Backup and export | Turn on Android backup for flights; "Export all" as one zip (IGC, CSV); restore from the zip | M |
| 5.7 | Better logbook | Site name filled from the nearest place, wing, notes, search and filter, edit; units in the list; pilot name and wing in the IGC header | M |
| 5.8 | Crash reports and feedback | Opt-in crash reports to the Supabase project (no Play Services), "Send feedback with log" | S |
| 5.9 | Calmer home | Hide tiles with no data when demo mode is off (sleep, variability bars, focus); logbook higher; one way to each screen | S |
| 5.10 | Glove and sunlight mode | Lock the flight screen (unlock by hold), bigger SOS and mute, volume keys change page, high-contrast theme, Stop action in the notification | M |

### Wave 6: what serious pilots expect in the air

| # | Addition | What | Effort |
|---|---|---|---|
| 6.1 | Bluetooth vario input | Pressure and climb from XC Tracer, BlueFly, Skytraxx and others (LK8EX1, LXWP0 sentences) | M |
| 6.2 | Thermal assistant | In flight: lift drawn around the circle with the core marked, opens by itself when circling | M |
| 6.3 | Choose your flight pages | Pick and arrange the boxes; a vario-only minimal page | M |
| 6.4 | Altimeter setting | QNH or take-off height, so altitude does not jump with GPS noise | S |
| 6.5 | Battery planner | "Battery lasts about 4 h 20 at this rate"; low-power mode for long or multi-day flights | S |
| 6.6 | Send to PureTrack | Live position also on PureTrack, the map retrieve teams already watch | S |
| 6.7 | Readiness from the watch or ring | Overnight variability, sleep and resting pulse from Health Connect (Samsung, Garmin, Oura), so readiness works without a strap | M |

### Wave 7: judgement and progress (the part no one else has)

| # | Addition | What | Effort |
|---|---|---|---|
| 7.1 | Go or no-go | Pilot sets personal limits (wind, gusts, thermals); forecast plus readiness plus currency give green, yellow or red with the reasons | M |
| 7.2 | Currency check | First flight of the season, days since last flight, new wing, new site: "ground handle first" | S |
| 7.3 | Fear and confidence trend | Self-ratings over months against pulse at launch and in turbulence; a step-by-step "return after a scare" plan | S to M |
| 7.4 | Licence logbook | Flights, hours, sites and skills per federation (APPI, BHPA, DHV), PDF for the instructor | M |
| 7.5 | SIV and manoeuvre log | Tag big ears, spirals, collapses, reserve throws; pulse and G for each | M |
| 7.6 | Active piloting debrief | Finds collapse-like moments from the motion sensors and how fast he recovered, with pulse (collapses are the top accident cause) | M to L |
| 7.7 | Flyable for you | Per site forecast that also weighs today's readiness and the pilot's record there | M |

### Wave 8: growth and business (needs owner decisions)

| # | Addition | What | Effort |
|---|---|---|---|
| 8.1 | Flight page on the web (built 31 Dec 2026) | A shared flight with its stress map, opened in any browser, with "Get Garud"; same button on the live and tour viewers | M |
| 8.2 | End-of-tour report (built 31 Dec 2026) | For each tour client: flights, stress progress, best moment, and a request for a testimonial (fixes the missing testimonials) | S to M |
| 8.3 | Guide and school dashboard (built 31 Dec 2026, `docs/specs/8.3.md`) | Roster, students' flights and readiness, instructor sign-off and comments pinned to the track | L |
| 8.4 | Accounts and cloud sync (built 31 Dec 2026, `docs/specs/8.4.md`) | Email sign-in on Supabase, logbook in the cloud (EU), delete in the app and on the web (Play requires both) | M |
| 8.5 | Garud Pro and codes (not built: owner, 31 Dec 2026, "everything remains free for now") | Free core and safety; Pro (about EUR 30 a year) for coaching history and cloud; founder code for newsletter listeners; tour clients free | M |
| 8.6 | Languages (mechanism and German built 31 Dec 2026, `docs/specs/8.6.md`) | French, German, Italian, Spanish first (needs every text moved into resource files first) | L |
| 8.7 | Accessibility (first pass built 31 Dec 2026) | Colour-blind-safe stress map, large fonts that do not clip, screen reader labels | S to M |
| 8.8 | iPhone path (shared module built 31 Dec 2026, `docs/specs/8.8.md`) | Move the maths and file code into a shared Kotlin Multiplatform module now; iPhone app in the second half of 2027 | M, then L |

### Later or not at all

Later: traffic from other pilots (OGN, FANET modules), the Wear OS watch app (D5), 3D replay with pulse, comparing
with other pilots on the same day, thermal hotspot maps (kk7, licence to ask), hike-and-fly segments, tandem
quick-log, competition recovery week. Not at all: speedflying and paramotor (small overlap, would dilute it).

Already planned in Wave 4 and confirmed by the committee: task and waypoint import (XCTrack QR and files, SeeYou
waypoints), one-tap XContest hand-off, site briefings tied to the episodes.

## Owner decisions this raises

1. Which waves, in what order (the committee's order: 5, then 6 and 7, then 8).
2. Demo mode off by default for new installs (recommended).
3. Play developer account: an organisation account through the ENK with a D-U-N-S number skips the rule of 12
   testers for 14 days; a personal account needs those testers (newsletter and Kenya tour clients).
4. Money: stay free, or Pro later. Play Billing works without the Play Services libraries but is Google software:
   allow it as the one exception, or sell only guide licences and codes from paraglidingatlas.com.
5. Whether tour clients get Pro free.
6. When to start on iPhone.

## Sources

Competitors: xctrack.org, SeeYou Navigator and Flyskyhy App Store listings, gaggle, wingman, vario one, burnair,
PureTrack, Skyvarg, XC Mag reviews, paragliding.earth API. Pilots: DHV accident study (BJSM 2002), USHPA 1998
summary and 3x3 tool, CIVL risk zones, Flybubble, XC Mag "Head Game", APPI FlightLog, BHPA and DHV visiting-pilot
pages. Business: Play testing, billing, foreground service and location policy pages; Meteo-Parapente, burnair and
Gaggle pricing. Full reports with links are in this chat's agent results (summarised here).
