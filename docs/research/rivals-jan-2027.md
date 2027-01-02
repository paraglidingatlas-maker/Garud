# Six sites the owner sent, against Garud (chat 41, 2 Jan 2027)

Read on 2 January 2027 from each site's own pages: xctrack.org, volario.app, xcviewer.org, xcbrain.com,
xcanalytics.fr, airspace.xcontest.org. Details per site are in the brief, Chat 41 part.

| Who | What it is | In the air | Price |
|---|---|---|---|
| XCTrack 1.0.10 (21 Dec 2026) | Android flight computer since 2012, "millions of flights"; 70+ widgets, 30+ devices (vario, FLARM, FANET, ADS-L), airspace for 60+ countries with daily activations, live tracking with messages, tasks by QR | Yes | Free; XC Pro adds premium maps, SkySight weather, rain radar, seasonal thermal map, spoken alerts, own airspace limits |
| Volario | One pilot's iPhone, Android and web app: vario, tasks, airspace, planner, 3D replay, comparison, 11 languages | Yes | Free; Pro subscription |
| XCviewer | Web: 3D replay and video, 10 pilots side by side, route planner and optimiser, forecast models for the Alps | No | Free with limits; 5.90 CHF a month |
| XCBrain | Web: AI writes a debrief of an uploaded flight | No | Free in beta; CHF 39 a year |
| XC Analytics | Android: 79 statistics and 37 charts of a flight, rule-based coaches | No | Not stated |
| airspace.xcontest.org | Not a rival: the airspace, activation and obstacle data XCTrack and XContest use, with a documented service for other apps | n/a | Terms to be agreed with the operator |

## Where Garud stands

| Area | Garud against them | What to do |
|---|---|---|
| Free throughout (warnings, tasks, thermal assistant, voice) | Ahead: XCTrack and Volario keep part behind Pro | Keep; say it loudly |
| Safety: crash alert, overdue alert, Emergency page, stranded mode | Ahead: none of the six shows it | Keep; prove on the phone |
| Schools and guides, logbook, progress, trophies | Ahead | Keep |
| Claude reading your flights (connector) | Ahead: only XCBrain does anything like it | Finish owner step K |
| Own instrument (Griffin, Garud) | Ahead as a plan; XCTrack runs on others' devices | Later |
| Proven in real flights | Far behind: XCTrack millions, Volario in the stores, Garud none | First: the phone test and a real flight |
| Planner on phone and web | Behind Volario and XCviewer | Build (owner's decision) |
| Airspace active today (NOTAM, daily plans) | Behind XCTrack: Garud says it "cannot know" | Build on the XContest service, after agreeing terms |
| Debrief written in plain words | Behind XCBrain | Build; the readings are there |
| A few telling measures (left against right, time low, searching) | Behind XC Analytics | Add to the debrief |
| Forecast along the route (wind by height, cloud base, lift) | Behind XCTrack Pro (SkySight, rain radar) and XCviewer | Build from existing sources |
| Another pilot beside you, same day | Behind XCviewer, Volario, XC Analytics | Build after the debrief |
| 3D replay and video | Behind XCviewer and Volario | Later (owner's decision) |
| iPhone | Behind Volario | Owner's decision, after Garud has flown |
| Devices supported, boxes to choose from, languages (6 against 11) | Behind XCTrack and Volario | Grow as pilots ask, not ahead of them |
| Own thermal, valley-wind and foehn models | Behind XCviewer | Ignore for now: years of work, Alps only, needs many pilots' data |
| Flight simulator, camera-path editor, 4K export | Behind XCviewer | Ignore |
| 79 statistics and 37 charts | Behind XC Analytics | Ignore: a wall of charts is not a coach |
| Smart glasses, remote controls, home-built sensors | Behind XCTrack | Ignore until the own instrument |
| A paid tier | They have one | Ignore: free is the edge |

## The XContest airspace service

Its own description (in the site's script): a versioned service (v6) with airspace data and, separately,
activations (time windows, with changed height limits) for about 65 countries, plus an obstacle service
(power lines, cable cars) as GeoJSON. Rules: apps must not call it from the phone; each integrator runs its own
server that polls at a low rate and serves its own apps; every request names the software and a contact; and
"Permission to use the data in a third-party product is not implied by technical access. Agree on terms with
the operator before production use." Contact: airspace@xcontest.org. Garud has the server for this (Supabase).
Nothing was downloaded from the service; only its description was read.
