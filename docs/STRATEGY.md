# Garud strategy overview

Last updated: 1 January 2027, chat 34 (packs C and B built). This is the standing overview. Every chat reads it at the start and
updates it at the end (rule in `CLAUDE.md`). The owner's page of it: https://claude.ai/artifact/B4zQ9C4YgFwuusMWptQFtg

## The aim

**One app a pilot can use for everything, so they do not need the others.** Before the flight: should I fly. In the
air: a full instrument. After: the debrief, the logbook and progress. Free.

**Not a copy of XCTrack** (owner, 1 January 2027). Garud takes the best and most useful features of every app on the
market and joins them in one, so it is the only flight instrument worth downloading. A feature is built because
pilots use it, not because a rival lists it.

**The long aim: Garud on its own instrument** (owner, 1 January 2027). Like SeeYou Navigator on the Oudie: a
dedicated device pilots can buy, with the free app for those who want it free. What this asks of the app from now
on: it must work sideways, with buttons instead of touch, and be readable in full sun. Such devices run Android, so
the same app can run on them.

## How we get there

1. **New pilots first.** They have no habit yet. The simple "starter" Garud must be the easiest instrument there is.
2. **Experienced pilots by being better.** They switch when Garud has what they use every flight, looks better and
   gives them what no other app does (pulse, debrief, progress). Their old flights come over through "Import flights".
3. **Close the gaps in the order pilots feel them,** not in the order rivals list them.
4. **Proof alongside, never after.** Each build is checked on the owner's phone; real flights as soon as weather
   allows. An untested feature counts as not done.

## Where Garud stands today

| Area | State |
|---|---|
| Latest build | 0.1.148: flight form (step 19): the morning check in three words, how sharp from airtime, a flight journal, a morning report. 0.1.147: after the flight (step 18): your own photo with the flight's figures on it, your bests, the Year in the Air, sites as a collection. 0.1.145: a forecast a new pilot can read (step 16) and trust in the air (step 17), from the study of the top apps. 0.1.142: aircraft nearby from a carried FLARM or FANET device (on every map, a "Nearest aircraft" box, the device's collision alarm spoken). 0.1.140: racing. Tasks measured on WGS84 as competitions score, five racing boxes (early or late at the start, speed needed to the start, height at end of speed, speed section flown, task summary), height needed over the goal, a task loaded and shared by XContest's task code. 0.1.136: "Tell me when it turns good" for a site, wind against the take-off, Health Connect's stable version. 0.1.135: take-offs and landings from OpenStreetMap. 0.1.133: live wind stations, rain radar, a wider saved map. 0.1.132: cables and power lines on the map and "Cable ahead". 0.1.130: built for Android 16, no new features. 0.1.129: tandem flag, "landed safe / need a ride" on the live link, photos on the track, remote buttons. 0.1.128: FAI triangle helper on the map. 0.1.127: landing fields in reach on the map. 0.1.126: airspace you can switch off for today, your own airspace file, "goes active soon". 0.1.124: kk7 thermal hotspots. 0.1.123: thermals on the map and automatic actions. 0.1.122: three vario sounds and the near-a-thermal tone. 0.1.121: eleven more boxes (sunset, highest point, thermal gain, flight level, track, XC speed, turnpoint arrival and glide, wind by height, height graph, side view) |
| Features against XCTrack | Recounted 1 January 2027 (chat 31): of the about 40 gaps, 17 are built (none checked on the phone), 3 are left to build (faster vario, about 8 small boxes, sites beyond OpenStreetMap), 10 wait on others or are large, about 10 are left out on purpose. List in `docs/FEATURE_GAPS.md` |
| Real flights with Garud | None |
| Tested on the owner's phone | Almost nothing since 0.1.84. From 0.1.136 the build server starts every build on a virtual phone (Android 15) and checks that it opens and survives a screen rebuild: that catches a build that does not start, nothing more |
| Play Store readiness | About half: built for Android 16 (0.1.130); privacy policy and store page drafted in `docs/release/`. Still open: Play account, release key, screenshots, email sender, the forms (list in `docs/STRATEGY_REVIEW.md`) |
| Pilots using it | None |
| Study of the top apps | Done 1 January 2027 (chat 33): five packs of ideas, ranked, in `docs/research/top-apps/README.md`; the owner's page: https://claude.ai/artifact/9i12pTWkaR8suXhioNpHdF. Packs A and D are built (0.1.145, steps 16 and 17) C (0.1.147, step 18) and B (0.1.148, step 19). Left: forecast against what was flown, possible distance for the day, and pack E, which needs pilots |

## The steps

One step at a time. Each step ends with a build sent to the owner as a file and a short checklist for his phone.
A step may be changed, added or dropped as we learn; note it in the change log below.

| # | Step | What the pilot gets | State |
|---|---|---|---|
| 1 | ~~Work with XCTrack~~ | Dropped as a step (owner, 1 January 2027). Flights from XCTrack or any other app or vario come in through "Import flights", which already takes files or a whole folder. No tool for one app only | Dropped |
| 2 | **Sound** | A "near a thermal" tone, and a choice of three vario sounds | Built (0.1.122): Classic, Soft, Sharp with a sample when picked; near-a-thermal ticks, off until switched on. Not yet heard on the phone |
| 3 | **More boxes** (now first) | The owner's own two instruments: the wind and direction ring (compass, wind, take-off, goal, climb in the middle) and the speed dial. Then the plain ones: sunset, highest point, thermal gain, wind by height, height graph, side view, turnpoint arrival time and height, and the rest | Built: ring and dial (0.1.119), eleven plain boxes (0.1.121). None seen on the phone yet. Left out: air pressure box, triangle potential, task summary, free text, camera and call buttons |
| 4 | **Thermal and automatic actions** | The last thermals marked on the map and moving with the wind. Screen dims on glide, page changes at the start gate, low-battery warning | Built (0.1.123): last eight thermals on the in-flight map, drifting; "Dim the screen on a glide"; taking the start opens the Task page. The low-battery warning existed already (spoken at set levels). Not yet seen on the phone |
| 5 | **Airspace you can trust** | Switch one airspace off for today, load your own airspace file, notice before an airspace goes active (where the data exists) | Built (0.1.126): tap an airspace on the map, "Switch off for today" (dashed, no warning, back on by itself the next day); Settings, Airspace and terrain, "Load your own airspace file" (OpenAir); published hours shown when the data has them, and a notice 30 minutes before an airspace nearby goes active. Hours never silence a warning. Not yet seen on the phone |
| 6 | **Cables and power lines** | A warning when one is ahead | Built (0.1.132): power lines, cable cars, lifts and goods cableways from OpenStreetMap, saved with the map for an area (60 km; small power lines 30 km) and refreshed monthly. Drawn on every map (power lines magenta, cableways black dashes). In flight: "Power line ahead" or "Cable ahead", spoken and as a banner, when one is within 30 seconds ahead and the height over it would be under 80 m. Cable height is a guess from the ground at its ends plus a usual mast height. Needs saved terrain; says nothing where OpenStreetMap has no cable. Switch in Settings, Airspace and terrain; on from the start. Not yet seen on the phone |
| 7 | **The air around you** | Live wind stations (also spoken), rain radar, a larger saved map area | Built (0.1.133): wind stations from winds.mobi on every map, an arrow with "wind/gust" (green, amber from a 25 km/h gust, red from 35, grey when older than half an hour); on from the start, needs signal. "Say the nearest wind station" in flight about every ten minutes (off until switched on). Rain radar from RainViewer as a layer (off until switched on; coarse, about 1 km a dot). Goal screen: "Save a wider map: 60 km" (full detail 10 km, less to 30 and 60 km, about 600 tiles). Credits on the map. Not yet seen on the phone |
| 8 | **Where can I land** | Landing fields in reach shown on the map | Built (0.1.127): on the in-flight map, saved places and the site guide's landing fields get a green "L" with the height to spare, amber when tight, a grey ring when out of reach or when saved terrain is in the glide line. Switch in Settings, Airspace and terrain; on from the start. Not yet seen on the phone |
| 9 | **Cross-country helper** | FAI triangle sectors on the map, "close the triangle" | Built (0.1.128): once the longest stretch flown is 3 km or more, the two violet sectors show where a third turnpoint makes an FAI triangle; when a triangle is flown but not closed, it is drawn with the circle to fly into to close it and a smaller one for the closed bonus. From the live score, so it moves once a minute. Not while a task is flown. Switch in Settings. Not yet seen on the phone |
| 10 | **Small things** | "Landed safe / need a ride" status, tandem flag, photos on the track, Bluetooth remote buttons | Built (0.1.129): with live tracking on, two buttons after landing put "Landed OK" or "Needs pickup" on the live link (no change to the live service was needed); "Tandem flight" in Edit flight, shown in the logbook and debrief; "Add photos" in the debrief places each photo on the track by its time; a remote that sends next and previous changes page like the volume keys. Not yet tried on the phone, and not with a real remote |
| 11 | **Thermal hotspots** | The kk7 hotspot map as a layer | Built (0.1.124): a switch in Settings, Airspace and terrain; shown on every map with kk7's credit. Off until switched on. Not yet seen on the phone: check it first |
| 12 | **Sites everywhere** | A large site database, "flyable for you" for any site, an alert when a saved site turns good | Built from OpenStreetMap (0.1.135, 0.1.136), on the owner's word, as Paragliding Earth is down for maintenance. Take-offs (orange triangle) and landings (green square) on every map, saved for 100 km with the map for an area; the nearest take-offs join "Flyable for you"; landings join "landing fields in reach". "Tell me when it turns good" on each row of "Flyable for you" (up to 8 places): Garud looks at the forecast about every six hours and sends one notification when a place has a window of two hours or more inside the pilot's limits today or tomorrow, with the wind onto the take-off where its facing is known. A row also says when the wind is not onto the take-off. Good in the Alps, thin elsewhere; no rules or hazards, and the app says so. Not built: a page for an OpenStreetMap site; Paragliding Earth when it is back. Not yet seen on the phone |
| 14 | **Racing** (added 1 January 2027) | Tasks measured as competitions score them, start timing, speed-section figures, a task by its code | Built (0.1.140): distances and cylinders on the WGS84 ellipsoid (FAI sphere as a choice in the task; an old task becomes WGS84); boxes "Start: early or late", "Speed needed to the start", "Height at end of speed", "Speed section flown", "Task summary"; "Height needed over the goal" (read from task files too) raises the final glide target; Task screen: "Load by code" and "Share by code" through XContest's open task service, and the task is written as an .xctsk file for it. The task-code service was tried from the build box with a sample task. Not yet seen on the phone; no task flown. Still missing for racers: the signed flight file (step F), other pilots on the map |
| 15 | **Seen by others, and seeing them** (added 1 January 2027) | Other aircraft on the map from the FLARM or FANET device the pilot carries; the pilot's own position on the Open Glider Network | Part built (0.1.142). *Seeing:* Garud reads the traffic sentences a FLARM or FANET device sends over the Bluetooth link it already uses for a vario (Skytraxx, XC Tracer Maxx, SoftRF and others): each aircraft as an arrow on every map with its height above or below, a "Nearest aircraft" box (distance, kind, clock direction, height), and the device's own collision alarm spoken and shown ("Traffic, 2 o'clock, above"). Garud forecasts no collisions itself and the app says the device does the radio work. Two switches in Settings, Airspace and terrain; on from the start. Written against FLARM's data port specification, 15 tests. Not tried with a real device. *Being seen on OGN:* PureTrack, which Garud can feed, passes positions on to OGN when the pilot switches that on in his PureTrack account (map marker, "Forward data"); apps that read OGN, SafeSky among them, then see him. The PureTrack section in Settings now says so. This waits on the PureTrack key for Garud (owner step I). A feed of Garud's own to OGN is not built: OGN asks for a written protocol by pull request, a password by email, and some days of real flights on its test server first |
| 16 | **A forecast a new pilot can read** (added 1 January 2027, pack A of the study) | Go or no-go says the one thing in the way and whose limit it is; the day's thermal air in one word with how many forecasts agree; how high the lift goes, cloud base, the risk of overdevelopment and from when; the wind by height as coloured rows | Built (0.1.145): in Go or no-go, under the day's line, "Wait until 13:00" or "Not today", "In the way: gusts 32 km/h, your limit 25", and whether the limit is his own or the starting value for his wing class. A new tile "The air" for today or tomorrow: Poor, Weak, Fair, Good or Very good (from the usable height above take-off, marked down for a high risk of overdevelopment, strong wind higher up or likely rain), "2 of 3 forecasts agree" (ICON, GFS and ECMWF asked the same plain question), lift with marks at 1,000 and 1,500 m, cloud base, overdevelopment low, medium or high with a start time. A tile "Wind by height": up to five heights and the take-off, an hour a cell, green, yellow or red against his wind limits, tap for direction. The forecast now asks for six heights and the lifted index, and fills the boundary layer from the global models where the regional one has none. Not yet seen on the phone. Not tried against the live forecast service from the build box (its daily limit was used up): check first that "The air" fills in. Left for later: forecast against what was flown, possible distance for the day |
| 17 | **Trust in the air** (added 1 January 2027, pack D of the study) | A warning before take-off when the vario cannot be heard; a wind figure that says when it is too much; why Android stopped the app; the drive to launch is not a flight; the airspace straight above and below; climb by height | Built (0.1.145): before take-off a red card "Vario sound is low" (or off, or volume at zero) with "Turn it up" and "Keep it quiet", and a row in the pre-flight check; the wind turns orange from 8 m/s with "strong" and red with "over trim speed" when it is as fast as the wing; after Android stops Garud the message says why (memory, battery saving, closed by hand, or a fault in Garud) and points to the battery guide; an armed recording that never got 50 m above the saved ground and was driven faster than 60 km/h is dropped as a drive (only where terrain is saved); a new box "Airspace above and below" (a strip with what starts above and ends below); an airspace warning at the pilot's own height now ends with "descend below 1500 m to pass under" or "turn away"; the "Wind by height" box also shows the climb found in each band; switching "Near a thermal" on plays it. Not yet seen or heard on the phone |
| 18 | **After the flight** (added 1 January 2027, pack C of the study) | Something worth showing: his own photo with the flight on it, his bests, his year, his sites | Built (0.1.147): on the share screen "Your photo" lays the site, airtime, distance, highest point, the track and the height line over a photo of his own, and "Sticker" gives the same see-through, to paste into another app; "Bests and sites" (Progress, Logbook): longest, furthest and highest, of all time and by year, and every site flown with badges for coming back (first flight, 5, 10, 25 flights, an hour here, three years running); the debrief says "A best today" when a flight is one, and opens on a picture of the track or his first photo; "Year in the Air": hours, flights, flying days and sites with last year beside them, a timeline of the year, one aim for next year, a picture to share as a post or a story, free; two new trophies, "First 50 km" and "First triangle". No best climb on purpose. Not yet seen on the phone: the photo picker and the share sheet first |
| 19 | **Flight form** (added 1 January 2027, pack B of the study) | His own state in three words, honest about what it knows, and only ever a caution | Built (0.1.148): after a readiness check the answer is "Steady", "One sign off" or "Below your usual" with a colour (never green); a tap shows the number and the two or three things that moved it; for the first seven mornings it says "Learning you: morning 3 of 7" and judges nothing; a flag only when two signs agree, with possible causes listed; "How sharp" from airtime alone: "Current", "Getting back" or "Rusty", and a caution after a very big week; a journal on the debrief (six yes or no tags) that shows a pattern only after five yes and five no days, "a pattern, not a cause"; a "Morning report" on home: today's weather answer, flight form, how sharp, one aim for the day. Changed: a low readiness no longer turns an hour yellow in go or no-go, it is shown beside the weather answer and never inside it; nothing says "good to go". Can be hidden in Settings. Never a notification. The thresholds for "how sharp" are starting values. Not yet seen on the phone |
| 13 | **Faster vario** | Climb from pressure and the motion sensor together | To do; needs real flights to tune |

**Running beside the steps (release work):** build for Android 16 (done, 0.1.130, not yet run on a phone), privacy
policy and store page (drafts in `docs/release/`, three blanks and one decision for the owner), tests on a virtual
phone with every change (started: a start-up test, workflow "Virtual phone"), release signing key (the owner's).

**Later, bigger or not ours alone:** accepted (signed) flight file, pilots nearby and messages, 3D replay and video,
iPhone, watch app, an assistant you can ask.

**Left out on purpose:** XCTrack's free-form layout, e-ink, smart glasses, USB and network connections, hang gliders
and paramotors, a social feed, voice chat, SafeSky as a direct link (not decided).

## The owner's own steps

| # | What | State |
|---|---|---|
| A | Install 0.1.148 and go through the ground checklist (six points each for 0.1.148 and 0.1.147 and the eight for 0.1.145 in the brief, seven points for 0.1.130 in the brief, the six for steps 6 and 7, the five for racing, and the three for traffic, 0.1.142) | Open |
| B | Buy a chest strap (Polar H10 or H9) | Open |
| C | A walk and a car drive with Garud recording, then the first real flight beside the MipFly | Open |
| D | Choose the Play account: through the ENK or personal | Open |
| E | Email templates and first sign-in for the account feature | Open |
| F | Send the CIVL letter for the signed flight file | Open |
| G | Data sources: answered 1 January 2027 (yes to all, he has the permissions). Still open: the readiness-in-the-cloud question and the three blanks of the privacy policy | Part done |
| I | Ask PureTrack for the key that lets Garud send positions (it has been open since Wave 6). With it, PureTrack and through it OGN work | Open |
| H | Ask Paragliding Earth when their data service is back, or for a full copy of the sites as a file (it would widen step 12 beyond OpenStreetMap) | Open |

## Decisions that stand

- Everything stays free for now (31 December 2026).
- FLARM and FANET traffic from a carried device, and OGN, are in (1 January 2027, reversing 31 December). A phone cannot transmit either radio: the device does. SafeSky as a direct link is not decided.
- Speedflying and paramotor are out.
- Desirability first: real flights are not the gate for new work (1 January 2027). A study of the top sports and paragliding apps decides what comes in next.
- Replies to the owner: a few short lines.
- One chat at a time, medium effort, no multi-agent runs unless the owner asks.
- Builds are sent as a file in the chat.
- Garud replaces XCTrack; it does not serve it. No pulse or other Garud data shown inside XCTrack (1 January 2027).
- Supabase: the owner's go-ahead for changes that only add (1 January 2027); the connector may still ask him to confirm, then that piece waits for him.
- The owner's own designs (ring, speed dial, colour looks, sport-watch style: `docs/design/flight-mockup/`) come before plain copies of other apps' boxes.

## Change log

| Date | Chat | Change |
|---|---|---|
| 31 Dec 2026 | 26 | Overview started. Aim set by the owner: one app that replaces the others. Review had advised a feature freeze; the owner chose to start closing the gaps, with phone checks alongside. Steps 1 to 13 set |
| 1 Jan 2027 | 27 | Owner: the aim is to replace XCTrack with the best of every app, not to copy it or work beside it; long aim is Garud on its own device plus the free app. Step 1 changed to "move over from XCTrack" and parked (pulse inside XCTrack dropped). Step 3, boxes, moved to the front and started with his ring and speed dial, which had only been mockups since chat 14 |
| 1 Jan 2027 | 27 | Owner: no tool for XCTrack alone; bringing flights in stays a general option in "Import flights" for every app and vario. Step 1 dropped |
| 1 Jan 2027 | 28 | Step 3: eleven plain boxes built (0.1.121). Owner: he has kk7's permission, so step 11 is open to build; Supabase changes that only add have his go-ahead. He asked for work through the night without waiting: order is boxes, sound (2), thermals and automatic actions (4), hotspots (11) |
| 1 Jan 2027 | 28 | Step 2, sound, built (0.1.122) |
| 1 Jan 2027 | 28 | Step 4 built (0.1.123) |
| 1 Jan 2027 | 28 | Step 11, kk7 hotspot layer, built (0.1.124) on the owner's word that he has kk7's permission |
| 1 Jan 2027 | 29 | Step 5, airspace you can trust, built (0.1.126). Chat 29 works through the night on the owner's word: next 8, 9, 10, then release work |
| 1 Jan 2027 | 29 | Step 8, landing fields in reach, built (0.1.127) |
| 1 Jan 2027 | 29 | Step 9, FAI triangle helper, built (0.1.128) |
| 1 Jan 2027 | 29 | Step 10, small things, built (0.1.129). The live status needed no Supabase change: the service already had the states from the tours |
| 1 Jan 2027 | 29 | Release work: Garud is built for Android 16 (0.1.130); drafts of the privacy policy and the store page with the Play forms. One decision raised for the owner: whether readiness checks (with Health Connect values) may go into the cloud copy |
| 1 Jan 2027 | 29 | Data-source options written for steps 6, 7 and 12. Owner step G added. Hand-over to chat 30 |
| 1 Jan 2027 | 30 | Owner: yes to steps 6, 7 and 12; he has the permission of the data providers, credit to be shown. Step 6, cables and power lines, built (0.1.132) |
| 1 Jan 2027 | 30 | Step 7, the air around you, built (0.1.133): wind stations, spoken station, rain radar, wider saved map |
| 1 Jan 2027 | 30 | Step 12 not started: Paragliding Earth's site and data service are down for maintenance. Owner step H added |
| 1 Jan 2027 | 30 | Owner: use OpenStreetMap now for step 12. Built in part (0.1.135): sites on the map, in "Flyable for you" and as landing fields. The saved-site alert is left for later |
| 1 Jan 2027 | 30 | Owner: build the saved-site alert and whatever else needs no input. Built (0.1.136): the alert, wind against the take-off in "Flyable for you", Health Connect 1.1.0, and a start-up test on a virtual phone with every change |
| 1 Jan 2027 | 31 | Owner asked for the XCTrack comparison to be checked. Recount: 17 gaps built, 3 left to build, 10 waiting or large, about 10 left out. No step changed |
| 1 Jan 2027 | 31 | Owner asked what racing pilots miss and said yes to building it. Step 14, racing, added and built (0.1.140). He also asked how FLARM, FANET, OGN and SafeSky could be switched on; answers given, nothing built, the decision to leave them out stands until he says go |
| 1 Jan 2027 | 31 | Owner: "Go FLARM and OGN". The 31 December decision is reversed for FLARM / FANET traffic from a carried device and for OGN; SafeSky not decided. Chat 32 starts it; a step 15 will be added there |
| 1 Jan 2027 | 32 | Step 15 added, "Seen by others, and seeing them". Traffic from a carried FLARM or FANET device built (0.1.142). Checked: PureTrack forwards to OGN on the pilot's own switch, and SafeSky reads OGN, so no feed of Garud's own to OGN is built for now. Owner step I added (the PureTrack key). FLARM and FANET taken out of "Left out on purpose" |
| 1 Jan 2027 | 32 | Owner: the aim now is desirability, not waiting on real flights. He asked for a study of the top sports and paragliding apps, to bring their best features in. Chat 33 runs it; steps will follow from his pick |
| 1 Jan 2027 | 33 | Study of the top sports and paragliding apps done: a ranked list in five packs (A forecast, B flight form, C after the flight, D trust in the air, E shared knowledge). Found: every paragliding app now charges; two new apps copied "should I fly for my limits" in 2026. No step added yet: steps follow from the owner's pick |
| 1 Jan 2027 | 33 | Owner: "go for A and D". Steps 16 (a forecast a new pilot can read) and 17 (trust in the air) added and built (0.1.145). Packs C, B and E of the study wait for his pick |
| 1 Jan 2027 | 34 | Owner: "build C then B". Step 18, after the flight (pack C), added and built (0.1.147). Left out of it: best climb as a best (a rate to chase), a globe (the ground map already shows where he has flown). Pack B is next |
| 1 Jan 2027 | 34 | Step 19, flight form (pack B), added and built (0.1.148). A low readiness no longer changes the go or no-go hours: the research found no study linking such a score to piloting, so it is shown beside the weather answer. Of the study, A5, A6 and pack E are left |
