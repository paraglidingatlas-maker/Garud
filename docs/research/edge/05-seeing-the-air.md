# Lane 05: Seeing the air

Research for the "edge" question, 27 December 2026. Screenshots I took are in
`/tmp/claude-0/s/147559306459/scratchpad/edge/05-seeing-the-air/` (folders `shots` and `dl`). Where I say
"seen", I looked at the picture myself. Guesses are marked as guesses.

## 1. Headline finding

The air is the one thing every pilot wants to see and cannot, and free flight has only ever shown it in three
plain ways: a small widget of coloured dots while circling, a rainbow heat-map of where other people climbed in
other years, and a forecast grid of arrows. Outside free flight, the products that turned invisible flow into
something people stare at and share all made the same move: they stopped drawing symbols and drew **one
continuous moving field in a restrained palette**. The Viégas and Wattenberg wind map did it in white streaks on
black and is now shown at the Museum of Modern Art ([hint.fm/wind](http://hint.fm/wind/)); the America's Cup
called seeing the wind "the holy grail" of its coverage
([SVG Europe, 2024](https://www.sportsvideo.org/2024/10/18/live-from-the-37th-americas-cup-how-this-years-coverage-found-the-holy-grail-of-seeing-the-wind/)).

The gap for Garud is not "draw thermals in 3D". That ground is being taken right now: pgpilot (version of
19 December 2026) replays flights in 3D with a glowing column under the pilot and shows other pilots' recent
thermals ([App Store](https://apps.apple.com/app/id6759820116), [pgpilot.app](https://pgpilot.app/)); kk7 has a
3D thermal layer ([thermal.kk7.ch](https://thermal.kk7.ch/#help)); XCMania advertises an "In Flight 3D Thermal"
([App Store](https://apps.apple.com/app/id1494610953)); and a head-up display called AeroHUD already uses the
line "See the Invisible" ([aerohud.com](https://www.aerohud.com/)).

What nobody does is make **the air this pilot actually flew through** into a single living picture that is
beautiful, honest about what was measured and what was guessed, and tied to the pilot. Every existing display is
either utilitarian, or borrowed from other people's flights, or a forecast. Garud can own "the air you flew":
a quiet, one-glance mark in flight, and a spectacular render after landing, built from the wind, climbs and
drift the phone really measured.

## 2. Product-by-product notes

### (a) Weather and flow visualisation

**Wind map, Viégas and Wattenberg (2012).** Seen: a monochrome map of the United States, black land, fine white
streaks whose density and length show speed, a legend of six grey swatches from 1 to 30 mph, nothing else. A
notice on the page says more than 100 scientific papers cite it and that it is on view at MoMA
([hint.fm/wind](http://hint.fm/wind/)). The lesson is restraint: no colour at all, and it is the most admired of
the family.

**earth.nullschool (Beccario, 2013).** Seen: a dark blue globe, wind as thousands of short pale streaks, speed as
a blue to green glow, coastlines as thin white lines, and almost no interface (one "earth" button). It was
inspired by the hint.fm map and the code is public
([PBS](https://www.pbs.org/newshour/nation/an-interactive-globe-shows-wind-flows-around-the-world)). Press at
launch called it "mesmerizing" and "hypnotic"
([Slate](https://www.slate.com/blogs/future_tense/2013/12/18/global_wind_map_cameron_baccario_s_visualization_of_world_weather_patterns.html),
[Smithsonian](https://www.smithsonianmag.com/smart-news/watch-how-the-wind-moves-around-the-earthits-hypnotic-180948166/)).

**Windy (2014).** Seen (centred on Himachal): the same moving streaks over a purple, blue and green speed field,
but buried under place labels, a layer menu of twelve items, a premium table and a timeline. The model picker
shows grid sizes of 9, 13 and 22 km ([windy.com](https://www.windy.com/)). Windy's animation is based on
Beccario's open project, and it was started by a founder who flies and kites
([Wikipedia](https://wikipedia.com/wiki/Windytv),
[Apple story](https://apps.apple.com/ca/story/id1490374489)). It added a "Thermals" layer (colour for top of
lift, small cloud icons); pilots called it an "epic layer" and also asked for finer height bands and for thermal
strength ([Windy community](https://community.windy.com/topic/16458/windy-com-introduces-soaring-forecast/4)).

**Ventusky.** Seen: longer, softer white streaks over a pastel field with a hard-stepped legend from 0 to
140 km/h and a left rail of fourteen layer buttons ([ventusky.com](https://www.ventusky.com/)). Same idea,
more chrome.

**Meteo-Parapente.** Seen: the "windgram", the most pilot-native forecast picture I found. Hours run left to
right, height runs bottom to top (0 to 4,000 m), and every cell holds a wind arrow with a number, coloured from
green through yellow and orange to purple by speed. A pale yellow block rising from the ground marks the hours
and heights where thermals work. Beside it sits a map of boundary layer height in rainbow colours
([meteo-parapente.com](https://meteo-parapente.com/#/)). It is dense but answers the real question: what is the
air doing at each height, at each hour, here.

**pgpilot "Airgram" (2026).** Seen in the store pictures: the same time by height grid, cleaned up. Green arrows
with a single number, golden bars for the "thermal column (darker = stronger)", an orange strip for sun, grey
strips for cloud layers, and a legend that says "Arrow fill = wind, border = gust"
([App Store](https://apps.apple.com/app/id6759820116)). Its site adds that station measurements and forecast
share one screen so you can "judge for yourself whether the model has understood the day"
([pgpilot.app](https://pgpilot.app/)).

**XC Therm, SkySight, TIM/RASP, meteoblue.** Seen: XC Therm shows regions of the Alps as red-tinted polygons with
a number in each ([xctherm.com](https://www.xctherm.com/)); SkySight shows a rainbow thermal map of the Alps and
a satellite picture with wind barbs, and advertises Skew-T and cross-section tools
([skysight.io](https://skysight.io/)); the Thermal Information Map shows RASP output as flat yellow and green
fields with a long layer list ([thermalmap.info](https://thermalmap.info/)). meteoblue's thermal diagram warns
that a small forecast miss "can alter the picture considerably"
([meteoblue help](https://content.meteoblue.com/en/private-customers/website-help/aviation/thermal-forecast/)).
All are tools for people who already know how to read them. None is alive.

### (b) Thermal and lift mapping in free flight

**XCTrack** (100K+ installs, updated 21 December 2026, per
[Google Play](https://play.google.com/store/apps/details?id=org.xcontest.XCTrack&hl=en)). Seen: the thermal
assistant is a small white box holding the recent track as a tangle of loops coloured green, yellow, orange and
red by climb, a grey arrow for the pilot and a scale bar ("150 m"). The loops are drawn in the frame of the
moving air, so a climb looks like circles and not a stretched spiral
([forum, Flux Vario developer, Feb 2024](https://www.paraglidingforum.com/viewtopic.php?t=112144)).

**SeeYou Navigator.** Seen: the same idea full screen. Old loops in grey, the current climb in a blue, cyan,
yellow, orange and red rainbow, a blue arrowhead for the pilot
([App Store](https://apps.apple.com/us/app/seeyou-navigator/id1485383554)). One pilot rates the Oudie version
above others because it "offers you a clear picture of how the thermal is drifting and how it is drifting
compared to the wind" ([forum, Mar 2024](https://www.paraglidingforum.com/viewtopic.php?t=112239)).

**FlySkyHy.** Its manual describes "a visual image... of the current thermal, in vivid colours": green weak,
yellow stronger, red core above 4 m/s, with circles for the estimated centre, all shifted to where they should be
at the pilot's present height, and an automatic switch to this page on entering a climb
([flyskyhy.com](https://flyskyhy.com/xcInstruments.html)).

**XCSoar.** A rotating polar plot of climb rate around the circle (a perfect circle means centred). It also has
a "thermal locator" that remembers the last 20 thermals as a source on the ground and redraws each one where it
should be at the pilot's current height, a "thermal band" graph of climb rate against height, a snail trail that
can be drifted with the wind, and terrain shading lit from the wind direction ("brighter areas are on the upwind
side of hills and dark areas in the lee") or from the real sun position
([XCSoar manual 7.45](https://download.xcsoar.org/releases/7.45/XCSoar-manual.pdf)).

**LXNAV.** Thermal assistant as dots around the circle: dot size shows strength, blue below average, yellow
average, red above, white for the strongest point
([LX80xx manual](https://www.manualslib.com/manual/1255645/Lxnav-Lx80xx.html?page=81)). The HAWK option claims
"instantaneous wind readings on all 3 axes" from sensor fusion. Seen on its page: a round instrument with two
arrows on a black disc, one grey and one violet, each with its own direction and speed (my reading: average wind
against wind right now). A customer quote on the page says "Feels almost like being a bird!"
([LXNAV](https://gliding.lxnav.com/news/hawk-wind-calculation/)). User-group reports are mixed, from "very fast
real time updates" to no visible difference on a flatland day
([LXNAV user group](https://groups.google.com/g/lxnav-user-group/c/1IhAulKv3R8)).

**XCMania.** Seen: "Never lose thermal, fly in 3D". A split screen: on top the climb as a pale ribbon in a
dark teal 3D space, below it the same climb as loops seen from above, with large numbers in cyan and lime. The
listing claims "the first flight computer [that] shows real time 3D thermal shape" and "Wind Layers by altitude"
([App Store](https://apps.apple.com/app/id1494610953)). It reads as a tech demo: seven ratings.

**pgpilot (2026).** Seen: a grey disc laid over the map with the last circles as dots (green to amber, larger
where stronger), a yellow ring for the core, and in 3D replay a green translucent beam of light standing under
the wing with other pilots labelled around it. Toggle chips read "Wall, Gliders, Airspace, Glide, Thermals,
Wind". On glide it shows "where other pilots got recent thermals, with enter and exit heights"
([App Store](https://apps.apple.com/app/id6759820116), [pgpilot.app](https://pgpilot.app/)). Its home page
leads with a five-day flight from Bir to the Nepal border, so it is already present in the owner's home market.

**SkyTrackPro (2026).** "Chevrons on the glider and a lift ring drawn around your circle, colored by predicted
lift" ([App Store](https://apps.apple.com/app/id6756193792)). Garud's own lift ring is now a common pattern.

**kk7.** Seen: rainbow blobs (blue through cyan and yellow to red) over a topographic map of the Bernese
Oberland, with layers for Skyways, Thermals, Hotspots, Spotlight and a new "3D Thermals" layer with sliders for
maximum altitude and minimum probability. The help text explains the 3D layer: the air is cut into blocks of
about 100 m, and colour shows the share of pilots passing through who were climbing, so it shows "how the
thermals lean with the wind, at which height they work and where they end". The author is frank: "very good
pilots who are familiar with a certain flight area barely benefit", and if you can see a cumulus or a climbing
bird you should not follow the map ([thermal.kk7.ch](https://thermal.kk7.ch/#help)).

**WeGlide Copilot.** Seen: small green, yellow and red dots on a pale grey relief map, a time slider (for
example "12-14 h") and a wind chip. Built from "over ten million thermals", 25 maps for five times of day and
five winds, brighter meaning more reliable. A tester: "Every time I approached a colored dot... the vario went
up" ([WeGlide, 2024](https://magazine.weglide.org/thermal-hotspots-gliding-copilot-weglide/)). It also has live
thermals that appear when a glider starts circling, and the 2026 update adds hotspots in flat country
([WeGlide, 2026](https://magazine.weglide.org/weglide-copilot-logger-news-2026-en/)).

**FANET and buddies.** Skytraxx and XC Tracer show height and climb rate for pilots set up as buddies, with
colour for climbing or sinking ([XCMag](https://xcmag.com/news/skytraxx-fanet-to-become-fanet/),
[XCMag, Maxx](https://xcmag.com/?p=64969)).

### (c) Augmented, 3D and bird attempts

**AeroHUD / VariScope (pre-order, 350 euros).** Seen: headline "See the Invisible", and a small monochrome green
display with a compass strip, a dashed horizon, a dotted flight trail and block arrows for thermals ("Larger
arrows = stronger lift"), plus "Thermal Memory" ([aerohud.com](https://www.aerohud.com/)). The claim is big, the
picture is a 1980s fighter display.

**ActiveLook and Everysight glasses.** XCTrack drives both
([xctrack.org](https://xctrack.org/)). Cross Country's 2023 review: large clear numbers for vario, speed and
altitude, but "not quite the augmented reality that some have predicted", and the reviewer still looked down for
wind and the thermal assistant
([XCMag](https://xcmag.com/gear-guide/paraglider-reviews/syride-activelook-glasses-review/)). A 2019 HoloLens
study with paraglider pilots (Köhler, Weidner and Broll) found AR most promising for training, with pilots
insisting on an unrestricted field of view ([IEEE](https://ieeexplore.ieee.org/document/8921158/)).

**Condor (simulator).** "Thermal helpers" make the lift visible as a training aid. They are on for beginners,
penalised for intermediates and "simply disabled completely" for competitions
([Virtual Gliding](https://virtualgliding.github.io/Training.html)). The makers of the best soaring simulator
treat a visible thermal as stabilisers on a bicycle.

**Birds.** The best-looking thermal picture I found is not from aviation. A Swansea University graphic of one
griffon vulture's climb, printed in the book *Where the Animals Go*, draws the spiral with equal-width loops and
colour for air temperature; wiggles show where the bird struggled to stay in the lift
([Audubon](https://audubon.org/news/a-closer-look-how-vultures-lazily-circle-air-1)). Scientists use circling
birds as wind sensors, recovering wind from the drift of a single 18 second loop
([Weinzierl et al., 2016](https://pmc.ncbi.nlm.nih.gov/articles/PMC5192804)). Falcons, storks and paragliders
circle at a similar radius, about 20 to 26 m
([Ákos, Nagy and Vicsek, 2008](https://pmc.ncbi.nlm.nih.gov/articles/PMC2393768)), and Max Planck tracked young
golden eagles in the Alps learning to use thermals
([MPG, 2024](https://www.mpg.de/23464667/flying-like-an-eagle)). For an app named after an eagle this is a ready
source of imagery and of honest method.

**Broadcast.** America's Cup 2024 "WindSight IQ" painted the wind on the water as blue areas, in 10 m cells
refreshed every second from three lidars, and added a "ghost boat" on the ideal line. "Everyone I've spoken to
says it made a huge difference"
([SVG Europe](https://www.sportsvideo.org/2024/10/18/live-from-the-37th-americas-cup-how-this-years-coverage-found-the-holy-grail-of-seeing-the-wind/)).
Red Bull X-Alps 2025 tracking opens in 3D with first-person views, but I found no wind or thermal layer on it
([Angelbird](https://www.angelbird.com/Red-Bull-X-Alps/red-bull-x-alps-2025-52)).

### How pilots received all this

- Thermal assistants are used to **find a lost climb, not to centre one**. "I use thermal assistant to mainly get
  back to a lost thermal"; the picture updates once a second, lags, and "if you are in a thermal with fellow
  pilots you tend to look left/right/up/down to avoid collisions, not so much time left to study the screen"
  ([forum, Feb 2024](https://www.paraglidingforum.com/viewtopic.php?t=112144)).
- What they ask for is **drift and height**: project the thermal down to my height, show how it moves against
  the wind (same thread, and [Mar 2024](https://www.paraglidingforum.com/viewtopic.php?t=112239)).
- Crowd maps help in **unknown country**: "very useful when flying new routes"
  ([forum, 2023](https://www.paraglidingforum.com/viewtopic.php?t=109181)). Glider pilots found Naviter's layer
  cluttered: "too many, too close together", with "no way of knowing the conditions at the time"
  ([Naviter group, Apr 2025](https://groups.google.com/g/naviter-gliding-discussion-group/c/16KPMrqcFaY)).

## 3. Signature elements catalogue

**1. The living field.** Thousands of short streaks that drift along the flow; speed is streak length and
brightness. Seen at hint.fm, earth.nullschool, Windy, Ventusky. *Desire:* motion makes people feel they are
looking at the thing itself, and it is readable with no legend. *Transfer:* Garud's measured wind as a slow drift
of streaks across the flight screen background or inside the wind ring, direction and pace only. After landing,
streaks at each height band of the replay. *Risks:* a field implies knowledge everywhere; Garud knows the wind
at one point. Keep it a uniform drift, never eddies round terrain. Motion can distract in the air.

**2. The time by height column (windgram, airgram).** Seen at Meteo-Parapente and pgpilot. *Desire:* it matches
how pilots think (what happens as I go up, and later in the day). *Transfer:* a "column of air" for the site
before take-off, and then the same column filled in with what the flight measured. *Risks:* the grid of arrows
and numbers is exactly the look the owner wants to leave. Draw it as a banded column, not a table.

**3. The lift-coloured circle.** XCTrack, SeeYou, FlySkyHy, LXNAV, SkyTrackPro, Garud today. *Desire:* small,
because every app has it and pilots mostly ignore it while circling. *Transfer:* keep, but do not build the edge
on it. *Risks:* nearly everyone colours the core red; Garud keeps red for SOS.

**4. The air track (drift-corrected trail).** XCSoar, XCTrack, Flux. A climb drawn as a clean column instead of a
smeared spiral. *Desire:* it shows the truth of the climb and reveals wind shear ("thermals... cranked due to
wind shear", XCSoar manual). *Transfer:* the base geometry of Garud's after-landing render. *Risks:* needs a good
wind estimate; say so when it is weak.

**5. Thermal memory with height projection.** XCSoar thermal locator, FlySkyHy, AeroHUD, pgpilot enter and exit
heights. *Desire:* this is the function pilots say they use. *Transfer:* one dot on Garud's ring, "last climb,
at your height, this way", fading with age. *Risks:* thermals die; fade it honestly.

**6. The crowd heat-map.** kk7, WeGlide, SeeYou. *Desire:* confidence in new places; strong testimonial value.
*Transfer:* ground use only, in site guides. *Risks:* licence (see section 5), clutter, and it shows history, not
today.

**7. Other pilots' live climbs.** WeGlide live thermals, FANET buddies, pgpilot. *Desire:* the oldest trick in
soaring (watch who is going up) made visible beyond eyesight. *Transfer:* Garud already has live positions on a
tour; a guide's or friend's climb can show as a pulsing dot with climb rate and heights. *Risks:* can pull weaker
pilots towards air they cannot reach; keep it to named tour groups.

**8. The 3D column in replay.** pgpilot's light beam, XCMania's ribbon, kk7 3D, the vulture graphic. *Desire:*
this is the frame that gets screenshotted. *Transfer:* the centre of Garud's after-landing spectacle, but built
from the measured, drift-corrected loops so that the column **leans and twists as the real air did**. *Risks:*
already done crudely by others; Garud must win on beauty and truth, not on being first.

**9. Two arrows: usual wind against wind now.** LXNAV HAWK. *Desire:* the gap between the arrows is the news
("it just changed"). *Transfer:* Garud can show wind from this climb against wind earlier in the flight or the
forecast. *Risks:* Garud has no airspeed sensor, so there is no instant wind; only climb-by-climb.

**10. Terrain lit by wind or by the sun.** XCSoar slope shading. *Desire:* latent; nobody markets it. Lee sides
going dark and sunlit faces glowing is instantly understood. *Transfer:* the site preview and the replay
backdrop, using the forecast wind and the true sun position for that hour. *Risks:* it is geometry, not a lift
forecast; label it "sun on the slopes", never "thermals here".

**11. Painted wind for spectators.** WindSight IQ. *Desire:* it explained an invisible sport to outsiders.
*Transfer:* the share video for Instagram should explain the flight to non-pilots the same way. *Risks:* they had
lidar; Garud has one track.

## 4. Whitespace: what nobody in free flight does

1. **Wind as a living thing on the flight screen.** Every app I looked at shows wind as an arrow and a number
   (seen: XCTrack, SeeYou Navigator, pgpilot, XCMania, FlySkyHy store and site pictures). Moving flow exists only
   in forecast tools used on the ground.
2. **Measured against forecast, in one picture.** pgpilot compares ground stations with the model; XCMania lists
   "Wind Layers by altitude"; an XCTrack request asks for wind by altitude from flight history
   ([GitLab #384](https://gitlab.com/xcontest-public/xctrack-public/issues/384)). I found nobody who draws the
   column of air the pilot measured while climbing next to the column that was forecast, in flight or after.
3. **A visual grammar for honesty.** kk7 states its limits in a help page and WeGlide uses brightness for
   reliability, but no app distinguishes on screen "I measured this", "another pilot found this" and "a model
   predicts this". Garud's rule 4 could become its look: solid for measured, outlined for borrowed, soft and
   grainy for forecast.
4. **The air made beautiful enough to post.** The existing 3D replays are tool screens with chips and sliders
   (seen: pgpilot, XCMania). The only thermal picture I found with real graphic quality is the vulture spiral in
   a book.
5. **The air and the body together.** Garud's pulse and stress data laid on the air render (was the rough air
   where the pilot was tense, or not?) is something no flight recorder can copy. I did not find heart data on any
   competitor's air display, though I did not audit every app for it.
6. **The true lean of one's own climbs.** kk7 shows the average lean from thousands of flights. A single flight's
   stacked, drift-corrected circles show how that day's thermal bent with height. pgpilot's beam looks vertical
   in its pictures.
7. **The eagle link.** No flying app uses bird tracks, although the science treats soaring birds and paragliders
   as the same kind of flier.

## 5. Constraints and traps

**What one phone can honestly know.**
- *Wind where the pilot circled:* yes, from drift over a full circle; research does it from an 18 second loop
  ([Weinzierl](https://pmc.ncbi.nlm.nih.gov/articles/PMC5192804)). By height: yes, one value per height band
  climbed through, growing through the day. Not between climbs, and not instantly: HAWK needs airspeed and
  inertial sensors for that ([LXNAV](https://gliding.lxnav.com/news/hawk-wind-calculation/)).
- *Thermal core position, strength and drift:* yes, as an estimate that lags by seconds. ArduSoar fits a simple
  bell-shaped thermal (centre, radius, strength) to the aircraft's own position and vertical air speed readings
  ([arXiv](https://arxiv.org/pdf/1802.08215)). Garud's version is rougher because it has no airspeed.
- *Thermal tilt and shape:* not live. The Flux Vario developer tried it: "You don't collect data quickly enough
  for this estimated tilt to be meaningful"
  ([forum](https://www.paraglidingforum.com/viewtopic.php?t=112144)). After landing, with the whole climb, the
  lean can be drawn.
- *Lift and sink along a glide:* only relative to the expected sink from the wing's polar at an assumed speed.
  Without airspeed it is an estimate and must look like one.
- *The air mass crossed so far:* yes, as a ribbon along the track only. Nothing either side of it is known.
- *Forecast:* wind by height, cloud base and thermal strength are model output on grids of several kilometres
  ([windy.com](https://www.windy.com/)). Draw them coarse.
- *Terrain:* sun angle on a slope is exact geometry. "Ridge lift here" from wind against relief is a model.
- *Other pilots:* a live climb is a fact about that pilot at that moment and height.

**What would be dishonest:** thermals drawn ahead of the pilot as if known; flow bending round ridges at a
detail no model has; a smooth field between two measured points; a strength number for a thermal nobody is in;
any glide colouring presented as true air movement. Users notice: a Windy thread points out that the particles
flow straight through weather fronts, which "makes no meteorological sense"
([Windy community](https://community.windy.com/topic/19660/basic-wind-forecast-different-from-animation/5)).

**Other traps.**
- **The words are taken.** "See the Invisible" is AeroHUD's headline and "make the invisible visible" is
  Capgemini's for the America's Cup ([Capgemini](https://www.capgemini.com/gb-en/news/inside-stories/make-the-invisible-visible/)).
  Garud needs its own sentence.
- **Pilots do not look down while circling.** Any in-flight air display must work in a glance or by sound, and
  must not ask for study in traffic (forum evidence above).
- **Visible lift is a training aid.** Condor switches it off for competition. This fits Garud's rule: coach on
  the ground, stay quiet in the air.
- **Safety.** Showing where lift "is" can lure a pilot low, into the lee or towards a crowd. Garud must never
  reward chasing it.
- **Red.** The whole category paints the strongest lift red. Garud cannot, which forces a palette of its own
  (a distinct look for free).
- **kk7 data.** The site carries a Creative Commons non-commercial, share-alike licence notice and a list of
  partner apps (seen in the page text at [thermal.kk7.ch](https://thermal.kk7.ch/)); a paid app should ask
  before using it.
- **Not first.** pgpilot ships 3D replay with thermals, live thermal markers and an airgram, and markets itself
  with a flight out of Bir. "We show thermals in 3D" is a feature, not an edge.
- **Buildable, with care.** A million particles at 60 frames a second is a GPU technique
  ([Mapbox](https://blog.mapbox.com/how-i-built-a-wind-map-with-webgl-b63022b5537f)); Garud needs a few hundred
  streaks, which a Compose canvas or an Android shader can draw
  ([Android AGSL](https://developer.android.com/develop/ui/views/graphics/agsl/using-agsl)). Shaders need
  Android 13 or later, and constant animation costs battery in a long flight.

**Most promising directions (my judgement, not yet concepts).**
- *In flight, one glance:* (1) wind shown as a slow drift of streaks whose pace is the measured wind, so
  direction and strength are read without a number; (2) one fading dot for the last climb, moved to the pilot's
  present height; (3) a thin "air column" on the screen edge that fills in, band by band, as the pilot climbs and
  measures the day, against a faint forecast.
- *After landing, spectacular:* "the air you flew". The track recedes and the air comes forward: each climb a
  glowing column built from the real drift-corrected circles, leaning as the wind leaned; each glide a ribbon;
  wind streaks at each measured height; terrain lit by the true sun of that hour; pulse laid over it; everything
  measured drawn solid and everything forecast drawn soft. A ten second loop of this is the share.
- *Before take-off:* the site's column of air and sunlit slopes for the planned hour, clearly marked forecast.

## 6. Sources

Flow and forecast:
- http://hint.fm/wind/
- https://earth.nullschool.net/
- https://www.pbs.org/newshour/nation/an-interactive-globe-shows-wind-flows-around-the-world
- https://www.slate.com/blogs/future_tense/2013/12/18/global_wind_map_cameron_baccario_s_visualization_of_world_weather_patterns.html
- https://www.smithsonianmag.com/smart-news/watch-how-the-wind-moves-around-the-earthits-hypnotic-180948166/
- https://www.windy.com/ and https://wikipedia.com/wiki/Windytv and https://apps.apple.com/ca/story/id1490374489
- https://community.windy.com/topic/16458/windy-com-introduces-soaring-forecast/4
- https://community.windy.com/topic/19660/basic-wind-forecast-different-from-animation/5
- https://www.ventusky.com/
- https://meteo-parapente.com/#/
- https://www.xctherm.com/
- https://skysight.io/
- https://thermalmap.info/
- https://content.meteoblue.com/en/private-customers/website-help/aviation/thermal-forecast/
- https://blog.mapbox.com/how-i-built-a-wind-map-with-webgl-b63022b5537f
- https://developer.android.com/develop/ui/views/graphics/agsl/using-agsl

Free-flight apps and instruments:
- https://xctrack.org/ and https://play.google.com/store/apps/details?id=org.xcontest.XCTrack&hl=en
- https://gitlab.com/xcontest-public/xctrack-public/issues/384
- https://apps.apple.com/us/app/seeyou-navigator/id1485383554
- https://groups.google.com/g/naviter-gliding-discussion-group/c/16KPMrqcFaY (April 2025)
- https://flyskyhy.com/xcInstruments.html
- https://download.xcsoar.org/releases/7.45/XCSoar-manual.pdf
- https://www.manualslib.com/manual/1255645/Lxnav-Lx80xx.html?page=81
- https://gliding.lxnav.com/news/hawk-wind-calculation/
- https://groups.google.com/g/lxnav-user-group/c/1IhAulKv3R8
- https://apps.apple.com/app/id1494610953 (XCMania)
- https://apps.apple.com/app/id6759820116 and https://pgpilot.app/ (pgpilot, December 2026)
- https://apps.apple.com/app/id6756193792 (SkyTrackPro, 2026)
- https://thermal.kk7.ch/#help
- https://magazine.weglide.org/thermal-hotspots-gliding-copilot-weglide/ (2024)
- https://magazine.weglide.org/weglide-copilot-logger-news-2026-en/ (May 2026)
- https://xcmag.com/news/skytraxx-fanet-to-become-fanet/ and https://xcmag.com/?p=64969
- https://www.paraglidingforum.com/viewtopic.php?t=112144 (February 2024)
- https://www.paraglidingforum.com/viewtopic.php?t=112239 (March 2024)
- https://www.paraglidingforum.com/viewtopic.php?t=109181 (2023)

Augmented, simulated, birds, broadcast, research:
- https://www.aerohud.com/
- https://xcmag.com/gear-guide/paraglider-reviews/syride-activelook-glasses-review/ (October 2023)
- https://ieeexplore.ieee.org/document/8921158/ (2019; abstract seen only through a search summary)
- https://virtualgliding.github.io/Training.html
- https://audubon.org/news/a-closer-look-how-vultures-lazily-circle-air-1 (2017)
- https://pmc.ncbi.nlm.nih.gov/articles/PMC5192804 (2016)
- https://pmc.ncbi.nlm.nih.gov/articles/PMC2393768 (2008)
- https://www.mpg.de/23464667/flying-like-an-eagle (2024)
- https://arxiv.org/pdf/1802.08215 (2018)
- https://www.sportsvideo.org/2024/10/18/live-from-the-37th-americas-cup-how-this-years-coverage-found-the-holy-grail-of-seeing-the-wind/
- https://www.capgemini.com/gb-en/news/inside-stories/make-the-invisible-visible/
- https://www.angelbird.com/Red-Bull-X-Alps/red-bull-x-alps-2025-52 (2025)

Could not be checked: the Naviter site and knowledge base returned errors on the day; the burnair map did not
finish loading; the hang gliding forum thread on thermal sensing was blocked; Condor's thermal helpers were not
seen as a picture, only described.
