# Edge research, lane 03: instrument and cockpit design from other fields

27 December 2026. I read about 60 sources and opened about 70 product
images and store screenshots (saved under `/tmp/claude-0/s/147559306459/scratchpad/edge/03-instruments/`). Where I
only read about a screen and did not see it, I say so.

## 1. Headline finding

Every instrument in this lane that people praise, photograph or pay a premium for does the same three things. The two
paragliding apps whose store pages I opened do none of them (gliding software such as XCSoar does the first).

1. **It draws the gap, not the numbers.** The picture puts "what I have" and "what I want" in one frame so the
   difference is a visible shape: Orca's laylines fanning from the boat, the fighter flight-path marker sitting above
   or below the runway, XCSoar's green or red final-glide arrow, the racing dash's gain or loss bar, Beeline's single
   arrow. The pilot reads a direction and a size, not a value.
2. **It keeps two or three huge numerals, each with a fixed place and its own colour,** and hides everything else
   until it matters (Shearwater, Vakaros, Velocitek, Orca tiles).
3. **It has a quiet state.** Airbus calls it the dark cockpit, McLaren folds its screen down to a strip, BMW Motorrad
   calls it Pure Ride, Porsche calls it reduced mode. Nothing lit means nothing wrong.

Desire is created somewhere else: by a **silhouette you can recognise at thumbnail size** (Orca's ring with flags,
Beeline's arrow in a black disc, Vakaros's giant inverted digits, Shearwater's white and cyan on black, Rivian's
cel-shaded scenes) and by a **moment of transformation** people film (McLaren's folding display, Rivian's scene
changing with the drive mode, Apple Watch Ultra turning red with one twist).

What would be new in free flight: one picture of the pilot's situation in the pilot's own terms (height as fuel,
where the glide ends, what is rising or sinking, how the body is doing), with the numbers demoted to two or three,
and a calm state that is nearly empty when all is well. The rivals' store screenshots I opened (XCTrack, SeeYou
Navigator) are a map plus a grid of boxes.

## 2. Product-by-product notes (what I saw)

### Marine

**Orca (the owner's reference).** I opened the home page, the instrument-panel article and the polar-instrument
article, and rendered their device images.

- *Phone, day mode:* a white chart; the boat is a black arrowhead inside a white oval; a thick blue route line and a
  hairline heading line. Under the chart, one row of four white rounded cards, each a label, one big numeral and a
  unit, and **each quantity has its own colour**: Heading red, SOG orange, ETA black, Depth cyan. Page dots under the
  row; Orca says you swipe the instrument bar sideways to change pages
  ([Orca instruments article](https://getorca.com/blog/new_instruments_boat_navigation),
  [Orca home](https://getorca.com/)).
- *Display, sailing panel:* a **compass ring with the boat fixed in the centre**, ring rotated so heading is up,
  boat speed printed over the boat. Small **pennant flags ride the ring** carrying their own number (wind), plus a
  triangular marker outside the ring joined to the centre by a dotted line (my reading: course or waypoint bearing;
  Orca does not label it in the image). Below, a 2 by 2 of tiles: "Polar performance 71 %" in magenta, "Target run
  angle 156°" in cyan, wind speed and boat speed in red. **Behind each number sits a filled wave of its recent
  history**, so the tile shows value and trend at once.
- *Chart with laylines:* a red and a green line fan forward from the boat. Orca says the laylines adapt to how the
  boat is really sailing, not a theoretical ideal
  ([polar instruments article](https://getorca.com/blog/polar_performance_instruments/)).
- *Night mode:* the whole interface goes red on black. A June 2026 test called it "one of the clearest I have seen"
  ([Practical Boat Owner](https://www.pbo.co.uk/reviews/gear/is-the-upgraded-orca-navigation-system-better-than-a-traditional-chartplotter-we-test-it-over-450-miles-to-find-out)).
- Reviewers praise "an attractive and intuitive user interface"
  ([Yachting Monthly, 2023](https://www.yachtingmonthly.com/reviews/gear-reviews/oraca-app-and-display-2-review))
  and a bright screen readable in direct sun
  ([Panbo, 2023](https://panbo.com/orca-offers-smart-navigation-with-your-tablet-or-theirs/)). The PBO tester scored
  intuitiveness only 3 of 5 because the route planning flow "tries to 'help' too much".
- Caution for Garud: Orca's numerals are fairly light in weight. The owner has rejected thin type, so borrow the
  structure, not the typography.

**B&G SailSteer.** Not seen (both image sources returned 403), so this is from reviews. One screen with the boat
fixed in the centre, heading up, a compass rose that turns around it, markers for apparent and true wind and course
over ground, and red and green laylines forming a parallelogram to the waypoint, corrected for tide
([boats.com](https://www.boats.com/reviews/bg-sailsteer-software-brings-racing-level-data-to-cruisers/),
[Cruising World](https://www.cruisingworld.com/meet-your-electronic-tactician/),
[SAIL](https://sailmagazine.com/gear/bg-zeus-touch-with-sailsteer/)). This is the ancestor of Orca's ring.

**Vakaros Atlas 2.** Seen on [vakaros.com](https://vakaros.com/). A monochrome transflective screen filled edge to
edge by **two enormous numerals**: heading as black digits on a white block, speed as white digits on black. A small
**staircase graphic** beside the heading shows, in my reading of the image, the recent wind-shift trend. Heel and trim get a bar each. A **row of
LEDs along the top bezel** (green in one image, blue in another) is a second channel that needs no reading. Layouts
change by race phase: start, upwind, downwind
([YACHT](https://www.yacht.de/en/equipment/electronics/navigation-electronics-vakaros-for-the-perfect-start/)).
Retailers claim readability through polarised sunglasses; I found no independent test
([Practical Sailor profile](https://www.practical-sailor.com/marine-electronics/vakaros-atlas-2-sailing-instrument-profile/)).

**Velocitek ProStart.** Seen on [velocitek.com](https://www.velocitek.com/products/prostart). Two rows only: the
countdown and distance to the start line ("-15 m"). A whole product built on one gap.

**SailGP F50.** In the cockpit photos I opened, the crew have a few small screens with coloured bar gauges and,
taped beside them, **printed colour-coded tables**. SailGP is giving the strategist a dedicated display of boat
speed, ride height, course axis and time to start, because strategists could not read the existing display over
the driver ([SailGP](https://sailgp.com/news/23/changing-strategist-role-technical-f50-developments/)). Lesson: at the top
level the person steering gets very little on screen; the rest comes by voice. Garud's voice announcements are that
strategist.

### Aviation

**Garmin G3X Touch.** Seen on [garmin.com](https://www.garmin.com/en-US/p/682215). The primary flight display is a
**synthetic landscape** (terrain, sky, runway) with speed and altitude tapes on either side, and a row of **magenta
rectangles receding into the distance**, the pathway to fly through. It is the most "futuristic" image in the
lane and it is information-dense.

**ForeFlight Synthetic Vision.** Seen on
[foreflight.com](https://www.foreflight.com/products/foreflight-mobile/synthetic-vision/). On a tablet, the same
picture with one very transferable trick: **terrain is coloured by its height relative to you**, red where it is
above you, yellow near your level, green below. Tapes carry one boxed current value each. ForeFlight's Glide Advisor
draws a **glide-range ring** on the map shaped by terrain and wind
([ForeFlight](https://blog.foreflight.com/2017/03/28/new-in-foreflight-checklist-glide-advisor-siriusxm-audio/));
Garmin's Smart Glide adds **chevrons from the aircraft to the best reachable airport**
([Garmin manual](https://www8.garmin.com/manuals/webhelp/GUID-7317DC85-4516-4684-BBAF-FD7BE84D5E86/EN-US/GUID-E2D5F383-F580-45B0-B750-B3F05A97B82F.html)).

**SkyDemon.** Seen on [skydemon.aero](https://www.skydemon.aero/inflight/). Its signature is a **side-view strip
along the bottom** ("Virtual Radar"): your aircraft at the left at its height, the ground as a green profile ahead,
airspace as blocks above.

**Fighter head-up display.** Wikimedia was rate-limited, so I looked at a flight-simulator recreation of the F-16
display ([FlightGear F-16 wiki](https://github.com/NikolaiVChr/f16/wiki/HUD)); treat the look as indicative. One
colour (green) line art over the outside world. The **flight-path marker**, a small circle with wings and a fin,
shows where the aircraft is actually going, not where it points. A pitch ladder, boxed values on a speed tape and an
altitude tape. When terrain collision is imminent, the word "FLYUP" and a **large X across the whole display**: an
alert you cannot misread. Research displays add an **acceleration caret** beside the marker (above it you are gaining
energy, below it losing) and a **potential flight-path** symbol showing the climb you could hold without losing
speed ([NASA](https://ntrs.nasa.gov/api/citations/20200002718/downloads/20200002718.pdf),
[patent US6262674](https://patents.google.com/patent/US6262674)).

**Energy displays.** TU Delft and Wright State built a "total energy" tunnel display and found pilots could fly
approaches using the energy cues alone
([Amelink et al.](https://corescholar.libraries.wright.edu/psychology/410)). An FAA study put energy bars beside the
speed and altitude tapes for general-aviation pilots. A pilot's comment is the key lesson: "New concept to
understand. I don't usually think of kinetic and potential energy while flying", yet it "makes small transitions
easier to see. Too high and too slow or too low and too fast"
([DOT/FAA/TC-19/13, 2019](https://rosap.ntl.bts.gov/view/dot/57784/dot_57784_DS1.pdf)).

**OZ.** A research display that replaced the whole panel with one symbolic picture and no numbers. Its inventors
claim it reads in under 200 ms, even in peripheral vision
([Aviation Today, 2003](https://www.aviationtoday.com/2003/10/01/oz-a-revolution-in-cockpit-display/),
[patent](https://patents.google.com/patent/US6486799)). In a thesis with 58 pilots who had never seen it,
performance against a conventional display was "not operationally remarkable" in difference, with no training
([Embry-Riddle](https://commons.erau.edu/edt/352)). I found no sign it ever shipped: a picture can replace a panel, but one with no numbers did not
sell.

**Glider instruments.** LXNAV S100, seen on [lxnav.com](https://gliding.lxnav.com/products/s100/): a round dial
whose white scale ring carries a needle, with **small coloured markers parked on the same scale** and an orange arc
along it (my reading: target, average and recent range), so "am I beating my average" is one glance; the black centre holds two
numbers. Its thermal page is a **ring of dots sized by lift**. XCSoar
([manual](https://download.xcsoar.org/releases/7.45/XCSoar-manual.pdf)) has the purest gap display in soaring: a
**green arrow growing upward when you are above final glide, red downward when below, amber when below the task but
with a landing in reach**, scaled to plus or minus 500 m. It also has a "thermal band meter" (height on the vertical
axis, climb achieved at each height on the horizontal, an arrow for where you are now) that tells you how urgent the
next climb is.

### Automotive and motorbike

**Rivian.** Seen via [GamesBeat](https://gamesbeat.com/rivian-launches-2nd-gen-r1-electric-vehicles-using-unreal-engine-for-dashboard/)
and [The Drive via Yahoo](https://autos.yahoo.com/rivian-cel-shaded-infotainment-cool-215000373.html). Each drive
mode is a **flat-shaded, hand-illustrated scene**: the truck on a desert track at sunset, beside a tent and campfire
under a huge moon, on a racetrack kerb. It is built in a game engine and was redone in about six months
([Unreal Engine, page blocked, via search summary](https://www.unrealengine.com/en-US/spotlights/rivian-brings-adventurous-spirit-to-new-display-ui-powered-by-unreal-engine)).
The scene itself carries almost no data. It is pure brand character, and The Drive's headline calls it "cool". This is the clearest proof
that an adventure brand can own an illustration style on a screen.

**BMW Panoramic Vision (2025).** Seen via
[InsideEVs](https://insideevs.com/reviews/793425/bmw-ix3-screens-infotainment-panoramic/) and
[Auto Express](https://www.autoexpress.co.uk/bmw/365522/new-bmw-panoramic-idrive-revealed-latest-iteration-tech-changed-motoring).
A shallow black strip across the base of the windscreen, about 43 inches wide; the left end replaces the cluster
(speed, range), then six widget slots. The reviewer's "highlight, hands down", and he liked a mode that **switches
everything off except the driver's section**. It is not a true head-up display; it sits on a blacked-out band
([J.D. Power](https://www.jdpower.com/cars/shopping-guides/what-is-the-bmw-3d-head-up-display),
[Top Gear](https://www.topgear.com/car-reviews/bmw/ix3-prototype/first-drive)).

**McLaren 720S Folding Driver Display.** Full mode seen; slim mode read only. The screen physically folds flat to
leave a strip with only essentials (it can be tied to Track mode), to reduce driver distraction
([The Drive](https://www.thedrive.com/tech/7993/mclaren-720s-will-have-a-fancy-new-folding-digital-gauge-display),
[Paul Tan](https://paultan.org/2017/03/03/second-gen-mclaren-super-series-model-to-feature-folding-driver-display-two-modes-available-to-driver/)).

**Porsche Taycan.** A curved, free-standing cluster with a reduced mode limited to speed, road signs and "a
minimised arrow" for navigation
([Porsche media kit](https://media.porsche.com/mediakit/taycan-cross-turismo/zh_hant_tw/taycan-cross-turismo/interior-design),
[Porsche Newsroom](https://newsroom.porsche.com/en/products/taycan/interior-design-18552.html)).

**BMW Motorrad S 1000 RR.** Seen on
[BMW Motorrad support](https://support.bmw-motorrad.com/s/article/S-1000-RR-2023-TFT-Display-Core-Ride-Screens-EgOQq).
The Pure Ride screen is three things: speed, a **rising ramp that fills and turns red** (revs as a shape, not a
dial), and a **giant green gear letter**. The Core screens add lean angle and lap data for the track. DesignWorks
says it kept "only the information the rider absolutely needs"
([DesignWorks](https://www.bmwgroupdesignworks.com/case-studies/bmw-motorrad/)).

**MoTeC race dash.** Seen on [motec.com.au](https://www.motec.com.au/products/C1212). Reference lap, running lap, and
between them a **gain or loss number with a bar that grows green one way and red the other**. Racing's version of
the final-glide arrow.

### Cycling and navigation minimalists

**Beeline Velo 2.** Seen on [beeline.co](https://beeline.co/pages/beeline-velo-2). A black disc; a white line
drawing of the junction ahead with a fat arrow and "100 m"; small coloured ticks on the rim. Its hill screen stacks
**coloured blocks** (yellow to red) under a profile with "12/16" and metres left. The original idea was one arrow
pointing at the destination plus the distance, and the rider chooses the road; the founder's line is that the device
"shouldn't distract you from the ride itself"
([road.cc, July 2025, sponsored](https://road.cc/content/feature/how-beeline-doing-bike-navigation-differently-315015)).
Reviews split from 2 of 5 ([BikeRadar](https://www.bikeradar.com/reviews/training/gps-computers/cycle-computers/beeline-velo-2))
to 4 of 5 ([Science Focus](https://www.sciencefocus.com/reviews/beeline-velo-2-review/)): loved as an object and an
idea, marked down for depending on the phone.

**Hammerhead Karoo and Garmin Edge.** Karoo's Climber is a drawer over any page: the climb profile in gradient
colours, distance and metres to the top
([DC Rainmaker](https://dcrainmaker.com/2021/06/hammerhead-climber-feature.html),
[road.cc comparison](https://road.cc/content/feature/garmin-vs-hammerhead-vs-bryton-climbing-features-291163)). Seen
only small ([Hammerhead](https://www.hammerhead.io/pages/karoo)).

**Wahoo.** LEDs on the bezel show heart-rate or power zone and blink toward the next turn
([Wahoo support](https://support.wahoofitness.com/hc/en-us/articles/115000134024)). One reviewer could not see them
on sunny rides ([road.cc](https://road.cc/index.php/review/264803-wahoo-elemnt-roam/)).

### Dive computers

**Shearwater Perdix 2.** Seen on [shearwater.com](https://shearwater.com/products/perdix-2). Black screen, **white
numerals, cyan labels and rules**, three fixed zones. Depth and time top left, never moving. The no-decompression
limit has a small bar that fills green to yellow. "SAFETY STOP 3:00" appears only when it applies (my reading of the
product image). ScubaLab's test divers scored the sister model, the Peregrine TX, excellent for readability in all
conditions ([ScubaLab](https://www.scubadiving.com/best-dive-computers-reviewed-2024)). The Teric watch has a "Big Layout" and
adds a vibration alarm; Shearwater's own list of rules it broke includes "any colour as long as it's black" (it now
sells a hot pink strap) ([Shearwater](https://shearwater.com/blogs/community/5rules)).
Lesson: in a life-support instrument, colour is only ever state, and position never changes.

### Watches and eyewear

**Apple Watch Ultra.** Twist the crown and the Wayfinder face turns red on black for night, and it can be set to do
so automatically after dark ([Apple](https://support.apple.com/en-ae/guide/watch-ultra/apdcde57a739/watchos)). One
gesture, whole-instrument change.

**Head-up eyewear.** Engo's marketing shows a small floating arc gauge and number in the corner of view
([Engo](https://engoeyewear.com/)). In free flight this already exists: Syride and XCTrack drive ActiveLook glasses
with vario, speed and altitude as plain text; the reviewer found Syride's figures clear, XCTrack's layout small, and
no wind shown ([Cross Country, 2023](https://xcmag.com/?p=76409),
[Engo](https://engoeyewear.com/blogs/news/engo-for-paragliding)). Swiss Vario now supports Even Realities G2 glasses
([App Store](https://apps.apple.com/app/id324021792)). The 2025 Oakley Meta Vanguard has no display at all, just
**one LED at the edge of vision that turns red when you leave your target zone**, plus spoken stats
([Android Central](https://www.androidcentral.com/wearables/i-tested-garmin-integration-on-oakley-meta-vanguard-glasses-heres-good-bad-and-ugly)).
A reviewer of the earlier Engo 2 found the optics blocked central vision
([Android Central](https://www.androidcentral.com/wearables/ar-running-glasses-arent-ready-yet-but-future-is-almost-here)).

### The free-flight baseline (for contrast)

XCTrack's store screenshots: a map with task sectors and number boxes in the corners; its glasses layout is white
numbers in black boxes ([Google Play](https://play.google.com/store/apps/details?id=org.xcontest.XCTrack)). SeeYou
Navigator: a relief map with two rows of four number boxes along the bottom and a yellow airspace banner
([Google Play](https://play.google.com/store/apps/details?id=com.naviter.SeeYouNavigator)). Skytraxx's classic
screen is a compass rose with wind and task arrow
([Cross Country](https://xcmag.com/gear-guide/paraglider-reviews/skytraxx-2-1-review/)). Flyskyhy marks which
landing spots are reachable ([App Store](https://apps.apple.com/gb/app/id516879039)).

## 3. Signature elements catalogue

**A. The gap display.** *Seen:* XCSoar final-glide arrow, MoTeC gain or loss bar, Velocitek distance to line,
laylines, flight-path marker. *What:* one signed quantity drawn as a bar or arrow growing from a fixed zero, green
one way and a warning colour the other. *Why wanted:* it answers "am I making it?" without arithmetic; it is the
part of every racing screen people point at. *Garud:* back to take-off, next turnpoint, goal and speed-to-fly are
all gaps Garud already computes. *Risk:* Garud's rule keeps red for SOS, so the "below" colour must be something
else; a bar implies precision the glide estimate does not have (rule 4), so it needs a soft or banded end.

**B. Me-centred ring with flags.** *Seen:* Orca, B&G SailSteer (read), Skytraxx. *What:* pilot fixed in the middle,
heading up, world turning around; wind, goal and thermal ride the rim as flags carrying their own number.
*Why wanted:* it looks like an instrument, not an app, and it is recognisable in a tiny picture. *Garud:* wind, goal,
last thermal, take-off, other pilots. *Risk:* the chat 14 mockups already had a wind and direction ring and the owner
found no edge in it; and a ring is common in gliding. On its own this is not the killer idea.

**C. Height as fuel: the band.** *Seen:* XCSoar thermal band meter, altitude tapes, FAA energy bars, potential
flight-path symbol. *What:* one vertical picture: ground rising from below, ceiling (cloud base or airspace) coming
down from above, the pilot's marker between, with marks for "enough to get home" and "top of today's climbs".
*Why wanted:* it turns four numbers (altitude, height above ground, airspace distance, glide margin) into a position
in a column; new pilots understand "how much room have I got". *Garud:* all inputs exist. *Risk:* the FAA pilots
found "energy" an alien word; use height, room, reach.

**D. Relative colouring of the world.** *Seen:* ForeFlight synthetic vision, SkyDemon TerrainSafe. *What:* terrain
coloured only by its relation to you. *Why wanted:* instant, and it makes beautiful screenshots. *Garud:* colour
terrain and landing fields by "above my glide", "marginal", "easily reached". *Risk:* needs terrain data on the
phone; confidence must be honest.

**E. Reach on the map.** *Seen:* ForeFlight glide ring, Garmin chevrons to best airport, Flyskyhy reachable
landings. *What:* a ring or chevron trail showing where the glide ends. *Why wanted:* "Could save lives" was the
press line for ForeFlight's version
([EAA](https://eaa.org/eaa/news-and-publications/eaa-news-and-aviation-news/bits-and-pieces-newsletter/05-17-2017-glide-advisor-in-foreflight-9-could-save-lives)).
*Garud:* the take-off verdict drawn as chevrons home. *Risk:* exists in gliding software; not unique.

**F. Side view ahead.** *Seen:* SkyDemon Virtual Radar. *What:* a strip showing you, your glide line, the ground and
airspace ahead in profile. *Why wanted:* airspace and terrain are vertical problems and maps are flat. *Garud:* one
strip replaces airspace distance boxes. *Risk:* small on a phone; needs terrain.

**G. Number with a living background.** *Seen:* Orca tiles. *What:* a big numeral over a filled wave of its last
minutes, one colour per quantity. *Why wanted:* it is the detail that makes Orca look modern; it gives trend for
free. *Garud:* climb, pulse, speed. Cheap in Compose. *Risk:* low contrast behind digits in sun; keep the wave dim
and low in the tile.

**H. Shape instead of dial.** *Seen:* BMW Motorrad ramp, Vakaros staircase, Beeline hill blocks, LXNAV ring of
dots. *What:* a quantity drawn as a distinctive silhouette that fills. *Why wanted:* each is the product's
fingerprint. *Garud:* a climb shape, a thermal shape. *Risk:* novelty shapes read slower than plain bars (see
section 5).

**I. Edge light.** *Seen:* Vakaros LED row, Wahoo LEDs, racing shift lights, Oakley Meta Vanguard LED. *What:* a
band at the edge of the screen that carries one state by colour or fill. *Why wanted:* readable without looking at
it. *Garud:* climb or sink, or pulse state, as a thick band on the phone edge. *Risk:* Wahoo's point LEDs vanished
in sun; it must be a wide area; red is taken.

**J. The quiet state.** *Seen:* McLaren slim mode, BMW Pure Ride, Porsche reduced mode, BMW driver-only strip,
Airbus dark cockpit ([Airbus via ICAO](https://www2023.icao.int/ESAF/Documents/meetings/2017/AFI%20FOSAS%202017/Day%201%20Docs/Day_1_2_Airbuspihlo.pdf)).
*What:* when all is normal, almost nothing shows; items appear when they need you. *Why wanted:* it signals
confidence and is the opposite of every rival's screen. *Garud:* fits "the brain before and after the flight" and
"coaches on the ground, never in the air". *Risk:* comp pilots will want the dense page too; it must be a mode, not
the only mode.

**K. The transformation moment.** *Seen:* McLaren fold, Rivian scene change, Apple Watch red twist. *What:* the
instrument visibly changes character at a meaningful moment. *Why wanted:* it is what owners film. *Garud:* the
screen changing shape at take-off and again at landing (guess: this is the most filmable moment Garud has).
*Risk:* take-off detection must be reliable; nothing may animate for long in the air.

**L. Illustrated scenes.** *Seen:* Rivian. *What:* a consistent flat-shaded illustration style showing the vehicle in
its world, changing with mode. *Why wanted:* brand warmth; "adventure" without a single number. *Garud:* ground only:
readiness, the day's conditions, the share card, the eagle. *Risk:* the owner wants "not AI-looking"; this style
must be directed by a real illustrator or it will read as generated.

**M. Alert as a whole-screen symbol.** *Seen:* the HUD break X, Shearwater's appearing safety stop, SeeYou's yellow
banner. *What:* an alert changes the whole picture, not a line of text. *Garud:* airspace and terrain. *Risk:*
overuse kills the quiet state.

**N. One arrow.** *Seen:* Beeline, Porsche's minimised arrow. *What:* a single arrow and one distance. *Why
wanted:* a newcomer can use it in ten seconds; Beeline reports over five million rides (company figure, sponsored
article). *Garud:* a beginner page: arrow home, plus the verdict. *Risk:* too little for cross-country pilots.

## 4. Whitespace: what nobody in free flight does (as far as I could find)

1. **No free-flight app shows the pilot's situation as one integrated picture.** XCTrack and SeeYou Navigator store
   pages are map plus boxes. Confidence medium: I checked two apps' listings and reviews of four instruments, not
   every product.
2. **No side-view of the glide ahead.** It was still being requested for SeeYou Navigator in July 2025
   ([Naviter forum](https://groups.google.com/g/naviter-gliding-discussion-group/c/H3ncaf9TzuY)) and for XCTrack
   ([issue 60](https://gitlab.com/xcontest-public/xctrack-public/issues/60)). Confidence medium; either may have
   shipped since.
3. **Nobody puts the body in the flight picture.** Heart rate has been logged by Flymaster instruments (a study
   used 224 such flights, per a search summary of [this paper](https://core.ac.uk/download/141205008.pdf), not
   opened), but I found no free-flight display of stress against the pilot's own baseline. Confidence medium to high.
4. **No quiet state.** Every rival sells "customise your boxes". None sells "shows you nothing when you are fine".
   Confidence medium.
5. **No transformation moment and no illustration language.** Free-flight software has no equivalent of Rivian's
   scenes or the McLaren fold. Confidence medium (absence in what I saw, not proof).
6. **Head-up glasses in free flight show plain text** (Syride, XCTrack). A symbolic picture designed for glasses
   first (one arrow, one gap, one edge light) would be new, and would port to the watch. Confidence medium.

## 5. Constraints and traps

- **Glance budget.** Road-safety guidance caps a single glance at 2 seconds and a task at 12 seconds, and crash risk
  rises beyond both ([NHTSA guidelines](https://regulations.justia.com/regulations/fedreg/2013/04/26/2013-09883.html),
  [National Academies](https://nap.nationalacademies.org/read/26550/chapter/4)). Garud's own rule (under one second)
  is stricter.
- **Bars and arcs beat rings of bars.** On a watch, people compared values in about 285 ms with a bar chart and
  216 ms with a donut, but needed about 1,770 ms with a radial bar chart
  ([Blascheck et al., 2018](https://www.microsoft.com/en-us/research/uploads/prod/2018/08/GlanceableVis-InfoVis2018.pdf));
  older adults were slower in the same order ([2024 replication](https://arxiv.org/abs/2403.12343)). That study is
  about comparing values, not reading one, but it warns against clever radial encodings. A speed dial is decoration
  unless it reads as fast as a bar.
- **"Futuristic" type costs legibility.** A square, sci-fi style face (Eurostile) produced 60% more errors and 18%
  slower responses than a humanist face in a driving simulator
  ([UCF](https://www.ucf.edu/news/typeface-choice-affects-how-quickly-accurately-drivers-read-in-car-screens/));
  MIT found a humanist face cut glance time 10.6% for men
  ([MIT AgeLab](https://dspace.mit.edu/handle/1721.1/96509)). Both were Monotype-funded. Inter Tight was not tested;
  the point is to get the sci-fi feeling from the picture and motion, not from squared letterforms.
- **Pointers for trend, digits for values.** Standard guidance: digital readouts for a precise value, a moving
  pointer when direction and rate of change matter
  ([Cornell ergonomics notes](https://ergo.human.cornell.edu/DEA3250Flipbook/DEA3250notes/dyndisplay.html)). Climb
  is a trend; altitude is a value.
- **Sunlight.** What matters is contrast after reflected sunlight is added, not brightness alone
  ([UCF CREOL](https://api.creol.ucf.edu/Publications/12305.pdf)). The Galaxy S26 Ultra is rated at 2,600 nits, was
  measured between about 1,800 and 2,400, and its anti-reflective glass cuts reflections by up to 75%
  ([PhoneArena](https://www.phonearena.com/news/the-galaxy-s26-ultra-is-ahead-of-the-competition-in-our-outdoor-visibility-test_id180746),
  [Tom's Guide](https://www.tomsguide.com/phones/samsung-phones/galaxy-s26-ultra-lab-tests-show-that-its-dimmer-than-s25-ultra-even-with-privacy-display-turned-off),
  [GSMArena](https://m.gsmarena.com/samsung_galaxy_s26_ultra-review-2939p3.php)). Reviewers disagree, but two of the three found that **its Privacy
  Display cuts brightness by half or more when on** (586 nits in one test): Garud should tell pilots to switch it off.
- **Polarised glasses.** Screens can dim or go black at some angles, and the effect can differ between portrait and
  landscape ([Honor support](https://www.honor.com/global/support/content/en-us00410310/),
  [All About Vision](https://www.allaboutvision.com/eyewear/sunglasses/lenses/polarized-lenses-and-lcd-screens/)).
  Test both orientations; never let meaning depend on a subtle brightness step.
- **Do not copy the symbols.** HUD line art is thin by nature; Garud needs heavy strokes. Orca's ring, Beeline's
  arrow-in-a-disc and Rivian's style are those brands' signatures (rule 3).
- **Synthetic vision is a trap in the air.** It needs terrain data, a 3D renderer and the phone's attitude, and a
  phone on a leg is not aligned with the pilot's view. It belongs in replay and sharing (guess: a replay with a
  flight-path marker and reach colouring would be strong Instagram material).
- **Colour.** Every safety instrument here uses red for "act now". Garud reserves red for SOS, so its state scale
  must be built from other colours and from shape and position. The owner rejected rule-based palettes; colour as
  state is a different thing, but it will need explaining.
- **Pictures without numbers do not sell to experts.** OZ seems never to have shipped. Keep two or three numerals in fixed places.
- **Peripheral cues must be areas, not dots** (the Wahoo lesson).
- **What I could not check:** real HUD photographs, B&G screens, Sailmon, Raymarine, Garmin marine, Polestar,
  Ferrari, Mercedes, Lucid, Garmin Descent, ski goggles, Garmin Varia Vision, mountaineering watches beyond Apple's. ISO 15008's character
  size and contrast values are behind a paywall ([ISO](https://www.iso.org/standard/62784.html)).

## 6. Sources

Marine: [Orca](https://getorca.com/) ·
[Orca instrument panels](https://getorca.com/blog/new_instruments_boat_navigation) ·
[Orca polar instruments](https://getorca.com/blog/polar_performance_instruments/) ·
[Yachting Monthly](https://www.yachtingmonthly.com/reviews/gear-reviews/oraca-app-and-display-2-review) ·
[PBO, June 2026](https://www.pbo.co.uk/reviews/gear/is-the-upgraded-orca-navigation-system-better-than-a-traditional-chartplotter-we-test-it-over-450-miles-to-find-out) ·
[Panbo](https://panbo.com/orca-offers-smart-navigation-with-your-tablet-or-theirs/) ·
[boats.com on SailSteer](https://www.boats.com/reviews/bg-sailsteer-software-brings-racing-level-data-to-cruisers/) ·
[Cruising World](https://www.cruisingworld.com/meet-your-electronic-tactician/) ·
[SAIL](https://sailmagazine.com/gear/bg-zeus-touch-with-sailsteer/) ·
[Vakaros](https://vakaros.com/) ·
[YACHT on Vakaros](https://www.yacht.de/en/equipment/electronics/navigation-electronics-vakaros-for-the-perfect-start/) ·
[Practical Sailor](https://www.practical-sailor.com/marine-electronics/vakaros-atlas-2-sailing-instrument-profile/) ·
[Velocitek ProStart](https://www.velocitek.com/products/prostart) ·
[SailGP](https://sailgp.com/news/23/changing-strategist-role-technical-f50-developments/)

Aviation: [Garmin G3X Touch](https://www.garmin.com/en-US/p/682215) ·
[ForeFlight Synthetic Vision](https://www.foreflight.com/products/foreflight-mobile/synthetic-vision/) ·
[ForeFlight Glide Advisor](https://blog.foreflight.com/2017/03/28/new-in-foreflight-checklist-glide-advisor-siriusxm-audio/) ·
[EAA on Glide Advisor](https://eaa.org/eaa/news-and-publications/eaa-news-and-aviation-news/bits-and-pieces-newsletter/05-17-2017-glide-advisor-in-foreflight-9-could-save-lives) ·
[Garmin glide range ring](https://www8.garmin.com/manuals/webhelp/GUID-7317DC85-4516-4684-BBAF-FD7BE84D5E86/EN-US/GUID-E2D5F383-F580-45B0-B750-B3F05A97B82F.html) ·
[SkyDemon](https://www.skydemon.aero/inflight/) ·
[F-16 HUD (simulator wiki)](https://github.com/NikolaiVChr/f16/wiki/HUD) ·
[NASA flight-deck study](https://ntrs.nasa.gov/api/citations/20200002718/downloads/20200002718.pdf) ·
[Patent US6262674](https://patents.google.com/patent/US6262674) ·
[FAA energy display report](https://rosap.ntl.bts.gov/view/dot/57784/dot_57784_DS1.pdf) ·
[Amelink et al.](https://corescholar.libraries.wright.edu/psychology/410) ·
[OZ, Aviation Today](https://www.aviationtoday.com/2003/10/01/oz-a-revolution-in-cockpit-display/) ·
[OZ patent](https://patents.google.com/patent/US6486799) ·
[OZ thesis](https://commons.erau.edu/edt/352) ·
[LXNAV S100](https://gliding.lxnav.com/products/s100/) ·
[XCSoar manual](https://download.xcsoar.org/releases/7.45/XCSoar-manual.pdf) ·
[Airbus philosophy (ICAO)](https://www2023.icao.int/ESAF/Documents/meetings/2017/AFI%20FOSAS%202017/Day%201%20Docs/Day_1_2_Airbuspihlo.pdf)

Automotive: [GamesBeat on Rivian](https://gamesbeat.com/rivian-launches-2nd-gen-r1-electric-vehicles-using-unreal-engine-for-dashboard/) ·
[The Drive on Rivian](https://autos.yahoo.com/rivian-cel-shaded-infotainment-cool-215000373.html) ·
[Unreal Engine on Rivian](https://www.unrealengine.com/en-US/spotlights/rivian-brings-adventurous-spirit-to-new-display-ui-powered-by-unreal-engine) ·
[InsideEVs on BMW iX3](https://insideevs.com/reviews/793425/bmw-ix3-screens-infotainment-panoramic/) ·
[Auto Express](https://www.autoexpress.co.uk/bmw/365522/new-bmw-panoramic-idrive-revealed-latest-iteration-tech-changed-motoring) ·
[Top Gear](https://www.topgear.com/car-reviews/bmw/ix3-prototype/first-drive) ·
[J.D. Power](https://www.jdpower.com/cars/shopping-guides/what-is-the-bmw-3d-head-up-display) ·
[The Drive on McLaren](https://www.thedrive.com/tech/7993/mclaren-720s-will-have-a-fancy-new-folding-digital-gauge-display) ·
[Paul Tan](https://paultan.org/2017/03/03/second-gen-mclaren-super-series-model-to-feature-folding-driver-display-two-modes-available-to-driver/) ·
[Porsche Newsroom](https://newsroom.porsche.com/en/products/taycan/interior-design-18552.html) ·
[Porsche media kit](https://media.porsche.com/mediakit/taycan-cross-turismo/zh_hant_tw/taycan-cross-turismo/interior-design) ·
[BMW Motorrad](https://support.bmw-motorrad.com/s/article/S-1000-RR-2023-TFT-Display-Core-Ride-Screens-EgOQq) ·
[DesignWorks](https://www.bmwgroupdesignworks.com/case-studies/bmw-motorrad/) ·
[MoTeC C1212](https://www.motec.com.au/products/C1212)

Cycling, dive, watches, eyewear: [Beeline Velo 2](https://beeline.co/pages/beeline-velo-2) ·
[road.cc on Beeline](https://road.cc/content/feature/how-beeline-doing-bike-navigation-differently-315015) ·
[BikeRadar](https://www.bikeradar.com/reviews/training/gps-computers/cycle-computers/beeline-velo-2) ·
[Science Focus](https://www.sciencefocus.com/reviews/beeline-velo-2-review/) ·
[Hammerhead Karoo](https://www.hammerhead.io/pages/karoo) ·
[DC Rainmaker on Climber](https://dcrainmaker.com/2021/06/hammerhead-climber-feature.html) ·
[road.cc climbing comparison](https://road.cc/content/feature/garmin-vs-hammerhead-vs-bryton-climbing-features-291163) ·
[Wahoo LEDs](https://support.wahoofitness.com/hc/en-us/articles/115000134024) ·
[road.cc Roam review](https://road.cc/index.php/review/264803-wahoo-elemnt-roam/) ·
[Shearwater Perdix 2](https://shearwater.com/products/perdix-2) ·
[Shearwater five rules](https://shearwater.com/blogs/community/5rules) ·
[ScubaLab](https://www.scubadiving.com/best-dive-computers-reviewed-2024) ·
[Apple Watch Ultra night mode](https://support.apple.com/en-ae/guide/watch-ultra/apdcde57a739/watchos) ·
[Engo](https://engoeyewear.com/) ·
[Engo for paragliding](https://engoeyewear.com/blogs/news/engo-for-paragliding) ·
[Cross Country on Syride glasses](https://xcmag.com/?p=76409) ·
[Android Central on Oakley Meta Vanguard](https://www.androidcentral.com/wearables/i-tested-garmin-integration-on-oakley-meta-vanguard-glasses-heres-good-bad-and-ugly) ·
[Android Central on running glasses](https://www.androidcentral.com/wearables/ar-running-glasses-arent-ready-yet-but-future-is-almost-here) ·
[Swiss Vario](https://apps.apple.com/app/id324021792)

Free-flight baseline: [XCTrack](https://play.google.com/store/apps/details?id=org.xcontest.XCTrack) ·
[SeeYou Navigator](https://play.google.com/store/apps/details?id=com.naviter.SeeYouNavigator) ·
[Naviter forum](https://groups.google.com/g/naviter-gliding-discussion-group/c/H3ncaf9TzuY) ·
[XCTrack side-view request](https://gitlab.com/xcontest-public/xctrack-public/issues/60) ·
[Skytraxx 2.1 review](https://xcmag.com/gear-guide/paraglider-reviews/skytraxx-2-1-review/) ·
[Flyskyhy](https://apps.apple.com/gb/app/id516879039) ·
[heart-rate study](https://core.ac.uk/download/141205008.pdf)

Human factors: [NHTSA guidelines](https://regulations.justia.com/regulations/fedreg/2013/04/26/2013-09883.html) ·
[National Academies](https://nap.nationalacademies.org/read/26550/chapter/4) ·
[Blascheck et al.](https://www.microsoft.com/en-us/research/uploads/prod/2018/08/GlanceableVis-InfoVis2018.pdf) ·
[older-adult replication](https://arxiv.org/abs/2403.12343) ·
[MIT typeface study](https://dspace.mit.edu/handle/1721.1/96509) ·
[MIT AgeLab](https://agelab.mit.edu/transportation-and-livable-communities/projects/glance-based-legibility) ·
[UCF typeface study](https://www.ucf.edu/news/typeface-choice-affects-how-quickly-accurately-drivers-read-in-car-screens/) ·
[Cornell display notes](https://ergo.human.cornell.edu/DEA3250Flipbook/DEA3250notes/dyndisplay.html) ·
[UCF CREOL ambient contrast](https://api.creol.ucf.edu/Publications/12305.pdf) ·
[PhoneArena](https://www.phonearena.com/news/the-galaxy-s26-ultra-is-ahead-of-the-competition-in-our-outdoor-visibility-test_id180746) ·
[Tom's Guide](https://www.tomsguide.com/phones/samsung-phones/galaxy-s26-ultra-lab-tests-show-that-its-dimmer-than-s25-ultra-even-with-privacy-display-turned-off) ·
[GSMArena](https://m.gsmarena.com/samsung_galaxy_s26_ultra-review-2939p3.php) ·
[Honor on polarised glasses](https://www.honor.com/global/support/content/en-us00410310/) ·
[All About Vision](https://www.allaboutvision.com/eyewear/sunglasses/lenses/polarized-lenses-and-lcd-screens/) ·
[ISO 15008](https://www.iso.org/standard/62784.html)
