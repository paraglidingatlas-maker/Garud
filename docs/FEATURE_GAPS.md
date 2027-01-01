# What others have that Garud does not

31 December 2026, chat 26. Asked for by the owner: identify features in apps and devices on the market that Garud
lacks, with XCTrack weighed heavily. XCTrack was read from its own manual today (version 1.0.10 of 21 December
2026; "XCTrack 1.0" came out on 15 December). Garud was read from its code. Sources are at the end.

## Recount, 1 January 2027 (chat 31)

The list below is as written on 31 December 2026. Since then (builds 0.1.119 to 0.1.136, none checked on a phone):

- **Built (17):** airspace switch-off, own file and "goes active soon"; cables and power lines; kk7 hotspots; rain
  radar; a wider saved map (60 km); 13 more boxes (40 now); automatic actions; vario sounds and the near-thermal
  tone; last thermals on the map; FAI sectors and "close the triangle"; remote buttons; tandem flag; live wind
  stations, also spoken; landing fields in reach; sites from OpenStreetMap with "flyable for you" and the alert;
  "landed safe / need a ride"; photos on the track.
- **Racing (0.1.140, chat 31):** WGS84 or FAI sphere, the start timing and speed-section boxes, the elevated goal
  and task sharing by cloud code are built, which closes the "Tasks" row and four of the small boxes.
- **Left to build (3):** the faster vario (needs real flights); about 4 small boxes (air pressure setting, triangle
  potential, free text, camera and call buttons); a
  site database beyond OpenStreetMap (Paragliding Earth, when it is back).
- **Waiting on others or large (10):** signed flight file, pilots nearby and messages, 3D replay and video, an assistant, compare with others, watch, hike and fly, iPhone, valley winds
  and lee zones.
- **Left out on purpose (about 10):** free-form layout, e-ink, more map styles and SkySight, tone editor, USB and
  network connections, other aircraft, social feed, voice chat, FLARM and FANET, own hardware (now the long aim).
- **Dropped:** the two XCTrack links (owner, 1 January 2027).
- **Still the real gap:** maturity. XCTrack has ten years of flights; Garud has none.

## The short answer

**You are right: there are still real gaps, about 40 of them.** Roughly a third are things a pilot coming from
XCTrack would miss in the air. Another third belong to hardware or to a network of users, and code cannot give
them to us. The rest are things I would leave out on purpose.

**XCTrack itself is the strongest instrument app there is, and it reached version 1.0 two weeks ago after more than
ten years.** Garud should not try to match it box for box. Two better moves: close the dozen gaps pilots feel
most, and make Garud work *with* XCTrack so a pilot can keep it and still get Garud's side.

Marks used below: [add] worth adding, [later] bigger or depends on others, [skip] not for Garud.

## XCTrack against Garud

### Where XCTrack is ahead

| Area | What XCTrack has | What Garud has | Verdict |
|---|---|---|---|
| Accepted flight file | A signed file, and the flight is claimed on XContest by itself a minute after landing | Unsigned file, one-tap hand-off to XContest | [later] Needs outside approval (the CIVL letter) |
| Other pilots | Everyone within 15 km on the map, follow a pilot, fly to a pilot, messages and quick messages, a note when a friend lands | Own live link, tour group, send to PureTrack. No general "pilots near me", no messages | [later] Only works with many users; XContest has them |
| Airspace: active or not | Activation times, a notice 15, 10 and 5 minutes before one goes active, switch one airspace off for today, load your own airspace file | Warnings and nearest airspace from OpenAIP; no activation, no switch-off, no own file | [add] The switch-off and own file are small; activation needs a data source |
| Cables and power lines | Obstacles in 11 countries with a 16-second look-ahead | Nothing (Garud warns of terrain only) | [add] Real safety value; data is the work |
| Thermal hotspots | The kk7 hotspot map as a layer | Nothing | [add] Needs kk7's permission |
| Rain and forecast maps | Rain radar; SkySight layers for subscribers | Forecast in numbers for a place, no map layers, no radar | [add] Rain radar; SkySight skip |
| Maps | Offline road maps for whole countries, about ten styles, cities and take-offs marked | One map style, saved for 10 to 20 km around the goal | [add] Save a larger area; more styles skip |
| Boxes to choose from | About 63 to 70 | 27, plus the fixed pages | [add] See the list below |
| Layout freedom | Any number of pages, boxes placed and overlapped freely, own set for sideways, each box its own look | Three custom pages on a six-column grid, sideways, save and share | [skip] Garud's is enough; simpler is its point |
| Things that happen by themselves | On take-off, landing, circling, airspace near, start open, battery low, message: change page, brightness, play a sound | Only: open the Thermal page when circling | [add] A few: dim on glide, page on start gate, low battery |
| Vario sound | A weak-lift "you are near a thermal" tone, beeps that count the average climb, a full tone editor, own sounds for events | Fixed tones with a mute switch | [add] Near-thermal tone and two or three tone choices; editor skip |
| Thermal page | The last 8 climbs marked on the map and moved with the wind | Thermal assistant with the core marked; last thermal as a box | [add] Small |
| Cross-country helper | FAI triangle sectors drawn on the map with the km each gives, a "closing the triangle" mode, league rules you can edit | Live score and triangle type; no sectors on the map | [add] Medium |
| Tasks | Elevated goal, share by a cloud code, sphere or ellipsoid choice | Race, elapsed time and gates, cylinders, goal line, QR and file | [later] Only competition pilots notice |
| Connections | Bluetooth, USB, network; several devices at once with fallback; about 35 named devices; airspeed probe, temperature; traffic receivers; handlebar remotes; smart glasses | Bluetooth vario (six sentence types), volume keys | [add] Bluetooth remote buttons. The rest skip |
| Screens | White, black, high contrast, e-ink | Light, dark, high contrast | [skip] E-ink is for tablets Garud does not target |
| Aircraft | Paraglider, hang glider, paramotor, microlight, tandem flag | Paraglider | [add] Tandem flag in the logbook. Others skip (your earlier decision) |
| Maturity | Ten years of pilots finding faults | No flight yet | This is the real gap |

### Boxes XCTrack offers that Garud lacks

Small ones, each an hour or two once the first is done: compass or bearing, flight level, sunset time, highest
point today, height gained in this thermal, wind by height, air pressure setting, a small height graph, a side view
with terrain and airspace, average cross-country speed, FAI triangle potential, arrival time and arrival height at
the next turnpoint, glide needed to the next turnpoint, height over the end of the speed section, speed needed to
reach the start on time, how much of the speed section is done, a task summary, free text, and buttons for camera
and phone call.

### Where Garud is ahead of XCTrack

Speed to fly from the wing's polar, SOS and crash detection, pulse, the readiness check, go or no-go with the
forecast, the debrief with findings, a logbook with statistics, spoken announcements for free (speech is paid in
XCTrack), cloud backup, the guide and school tools. XCTrack has none of these. Neither has an iPhone version.

### The idea worth more than any single gap: work with XCTrack

XCTrack can show data sent to it by another app, start other apps on events, and it writes a flight file after
every landing. So Garud could:

1. **Pick up XCTrack's flight by itself after landing** and open the debrief. The pilot changes nothing in the air.
2. **Show Garud's pulse inside XCTrack** as one more box.

This makes "keep XCTrack, add Garud" a real offer for the pilots who will never switch, which is most serious
pilots. I have not yet tested either link; that is the first thing to check.

## Other apps and instruments

| What | Who has it | Verdict |
|---|---|---|
| Live wind from ground stations, spoken in flight | burnair, Skytraxx, Syride, OutDare, pgpilot | [add] Several station networks are open |
| Landing fields you can reach, shown on the map | FlySkyHy, pgpilot, burnair (with landing patterns) | [add] Garud has the maths (glide, wind, terrain); only for one goal today |
| A faster vario by mixing the motion sensor with pressure | XC Tracer, Stodeus, theFlightVario | [add] The phone has the sensor; needs field tuning |
| A large site database with "flyable today" and an alert when a site turns good | OutDare (13,900 sites), Gaggle, Paragliding Map | [add] Garud judges flyability but knows only the Atlas sites |
| Valley winds, lee zones, wildlife zones | burnair | [later] Their own data |
| "Landed safe", "need a ride", "need help" status to others | burnair, Paragliding Map | [add] Small, on the live link Garud has |
| 3D replay and a video of the flight to post | Gaggle, Wingman, Aeromigo, Parafly, OutDare, XC Fly | [later] Large. Now ordinary, so its absence shows |
| Photos taken in the air shown on the track | Aeromigo, pgpilot | [add] Small |
| Groups, chats, leaderboards, a feed, friends' logbooks | Gaggle, XC Fly, Wingman | [skip] Needs a crowd and moderation |
| Voice chat between pilots in the air | Aeromigo, pgpilot | [skip] |
| An AI you can ask questions | Gaggle, OutDare, Skyvarg | [later] Garud's findings are rules; an assistant costs money per use |
| Your flight compared with others on the same day | Skyvarg | [later] Needs other pilots' tracks |
| Watch app with vario and wrist buzz | Wingman, Vario One, pgpilot, Gaggle | [later] Already parked |
| Hike and fly mode | Skytraxx mini, pgpilot, Vario One | [later] |
| Satellite messenger link | Garmin inReach through PureTrack | Covered: Garud sends to PureTrack |
| Radio traffic (FLARM, FANET, ADS-L) and aircraft warnings | Every instrument; XCTrack and Aeromigo with a module; Gaggle through SafeSky | You dropped this on 31 December. Listed for completeness: it is the largest single difference from instruments |
| A screen readable in full sun, glove buttons, 30 to 70 hours of battery, solar | Flymaster, Skytraxx, Naviter, XC Tracer, Stodeus | [skip] Hardware. Garud's answer is to read these devices over Bluetooth, which it does |
| iPhone | Most rivals | [later] Already parked |

## What I would do with this list

It does not change the review's advice: prove first. But it gives the order for when building starts again.

**First, after the first real flights (about two to three weeks of work together):**

1. The two XCTrack links (pick up its flight; pulse shown in XCTrack).
2. Airspace: switch one off for today, load your own file.
3. The near-thermal tone and a choice of tones.
4. The missing boxes.
5. Last thermals on the map, drifting with the wind.
6. Status messages on the live link, and the tandem flag.

**Second (each a week or more, some need a yes from someone else):** cables and power lines, live wind stations,
reachable landing fields on the map, rain radar, thermal hotspots (ask kk7), FAI sectors on the map, a site
database with alerts, the faster vario.

**Not now:** signed flight file, pilots nearby, 3D replay, watch, iPhone, an AI assistant.

**Not at all:** XCTrack's free-form layout, e-ink, smart glasses, USB and network connections, hang gliders and
paramotors, a social feed, voice chat.

## Sources

- XCTrack manual, features, devices, changelog and Pro pages: https://xctrack.org/
- Flymaster Live DS (XC Mag): https://xcmag.com/paraglider-reviews/flymaster-live-ds-review/
- Skytraxx 5 (Flybubble): https://flybubble.com/products/skytraxx-5-including-fanet-flarm-and-ads-l
- Naviter Oudie N: https://naviter.com/oudie-n/
- XC Tracer Maxx II (XC Mag): https://xcmag.com/gear-guide/paraglider-reviews/xc-tracer-maxx-ii-review/
- Stodeus UltraBip (XC Mag): https://xcmag.com/paraglider-reviews/stodeus-ultrabip-review/
- SeeYou Navigator: https://naviter.com/seeyou-navigator/
- Gaggle: https://apps.apple.com/us/app/id1556694314
- burnair: https://apps.apple.com/app/id1666354109
- OutDare: https://apps.apple.com/app/id6768607246
- Aeromigo: https://apps.apple.com/app/id6833548210
- PureTrack: https://puretrack.io/help
- kk7 thermal maps: https://thermal.kk7.ch/

Not confirmed today: XCTrack's Pro price (shown only inside the app), whether XCTrack shows other pilots inside its
thermal page, and the exact form of XCTrack's link for outside data.
