# Edge research 04: games and live sport broadcast graphics

Lane: how games and sports broadcasts make an invisible medium, an invisible race or an invisible body state
readable and thrilling, and what of that could become Garud's flight screen, replay or share language.
Researcher run: 27 December 2026. Screenshots and contact sheets I looked at are in
`/tmp/claude-0/s/147559306459/scratchpad/edge/04-games-broadcast/` (files `sheet-*.png`, `xalps-features.png`,
`flymaster-live.png`, `puretrack.png`, `airtribune-civl.png`, `gameuidb-home.png`).

## 1. Headline finding

**In both fields the breakthrough was never a better dashboard. It was drawing the invisible thing onto the world
itself, and pinning the few numbers that matter onto the thing they describe.**

- Sailing became watchable when the wind was painted on the water and the gaps were painted as lines across the
  course ([SVG on the America's Cup, Oct 2024](https://www.sportsvideo.org/2024/10/18/live-from-the-37th-americas-cup-how-this-years-coverage-found-the-holy-grail-of-seeing-the-wind/),
  [TVBEurope on SailGP, May 2024](https://www.tvbeurope.com/live-production/sailgps-livelinefx-charts-a-new-course-in-on-screen-graphics)).
- American football got its yellow first-down line in 1998; "the reviews were phenomenal" and other networks asked
  for it at once ([Sports Illustrated](https://www.si.com/nfl/2013/07/18/nfl-birth-yellow-line), older source).
  Golf got the ball tracer, described as golf's version of that line ([Golf.com](https://golf.com/news/toptracer-every-shot-nbc-broadcasts/)).
- Formula 1 explains a 0.012 second gap with a ghost car, because, in the words of its broadcast director, showing
  such margins "visually and pictorially is incredibly difficult" ([Autosport, Sept 2025](https://www.autosport.com/f1/news/how-the-incredibly-tight-f1-2025-is-told-through-ghost-cars/10759038/)).
- The most admired game interfaces do the same in play: wind you follow instead of an arrow (Ghost of Tsushima),
  energy you wear instead of a bar (Journey, Sky, Dead Space), a gauge that only exists while you need it (Zelda).

Free flight has not done this. The live viewers I opened today are a map and a table, and even the best one, the
Red Bull X-Alps 3D tracker, falls back on a card with eight numbers in two columns for each athlete
([feature page, June 2025](https://www.redbullxalps.com/int-en/3d-live-tracking-features)). Paragliding is the purest
"invisible medium" sport there is, and nobody draws the air.

Three things follow for Garud, in order of how strongly the evidence supports them:

1. **Replay and share language: give an ordinary pilot's flight the live-broadcast treatment** (tracer, flag tags,
   reference lines, a ghost, one plain-words "why" caption). This is the best fit with "publicity is the highest
   priority", the easiest to build, and the safest.
2. **Flight screen language: show the air, not a grid.** One picture of the wing in moving air, with numbers pinned
   to things. High desire, but it has real traps (sunlight, attention, honesty) listed in section 5.
3. **A screen that goes quiet when the flying gets loud, and a pilot state you "wear" on the Garud mark instead of
   reading in a box.** This is where Garud's body data meets the games principle, and I found nobody doing it.

## 2. Product-by-product notes (what I saw)

### Broadcast

**America's Cup, WindSight IQ (2024).** In the frames I looked at, the racecourse is drawn as a walled rectangle
with sponsor boards on the walls, and the water inside is covered by a fine dot matrix in teal with darker and
lighter patches: that is the wind. Boats carry a small pole with a flag, a position number and the speed
("38.0kn"); behind each is a dotted wake trail. A box bottom left says "LEADER" and "301 m" for the gap, and in one
frame "SIMULATION, NEXT CROSS". In another frame wind speeds float in the field itself ("15.1kn", "17.8kn").
Viewers were told the blue areas are where the wind gives an advantage; three lidar units scan the course in
10 by 10 metre cells and the field refreshes every second
([SVG](https://www.sportsvideo.org/2024/10/18/live-from-the-37th-americas-cup-how-this-years-coverage-found-the-holy-grail-of-seeing-the-wind/)).
The same wind data drives a "ghost boat" that sails the ideal path
([Sailing World](https://www.sailingworld.com/racing/how-windsight-iq-paints-the-picture/)). Capgemini's own
headline for it is "make the invisible visible"
([Capgemini](https://www.capgemini.com/news/inside-stories/make-the-invisible-visible/)).

**SailGP, LiveLine (2019 to 2025).** In the press image every boat has a tag above the mast: flag, three-letter code
and speed ("GBR 66.3 km/h"). White lines are painted across the water. The official explanation: ladder lines are
drawn at right angles to the wind, 100 m apart, so anyone can see who is ahead
([SailGP](https://sailgp.com/news/23/watch-liveline-graphics-boundaries-ladder-lines-sail-racing/)). SailGP's chief
content officer calls them "our storytelling graphics" and says they give "immediate clarity" to the casual
viewer, while speed tags are "the cherry on top"
([TVBEurope](https://www.tvbeurope.com/live-production/sailgps-livelinefx-charts-a-new-course-in-on-screen-graphics)).
A second image shows the "Insights" lower box: two teams side by side, average wind speed 28 against 23, boat speed
60.1 against 57.3, next to one sentence in plain words ("Sailing faster relative GBR, more pressure here on the
right"). In the 2025 season the overlay moved from helicopter shots onto chase-boat cameras
([SVG Europe](https://www.svgeurope.org/blog/headlines/sailgp-season-5-enhanced-liveline-graphics-bring-augmented-reality-to-chase-boats/)),
and the same data now feeds a tabletop 3D viewer in the phone app
([SVG, June 2025](https://www.sportsvideo.org/2025/06/09/sailgp-launches-real-time-3d-tabletop-racing-with-new-ar-technology/))
and a headset app with ghost boats and a 3D mini-map showing wind direction
([SVG, Aug 2025](https://www.sportsvideo.org/2025/08/13/sailgp-launches-racescape-xp-app-for-apple-vision-pro/)).

**Formula 1.** The halo graphic (first used 2018) is a glowing blue arc laid along the car's halo bar in the onboard
view, with a large speed ("273") and the gear in the middle; it shows speed, gear, revs, throttle and brake
([Autosport, 2018, older](https://www.autosport.com/f1/news/formula-1-to-experiment-more-with-new-halo-tv-graphics-5319054/5319054/)).
Autosport says it "looks lifted straight out of the F1 video game". The ghost car (2025) is a translucent second
car placed into the onboard replay; it is built from GPS and timing data, mostly by hand, and is used "regularly on
F1 TV and the series' social media channels"
([Autosport, Sept 2025](https://www.autosport.com/f1/news/how-the-incredibly-tight-f1-2025-is-told-through-ghost-cars/10759038/)).
In July 2026 F1 added a "Strategy Insight" graphic whose whole job is to explain why a team might make a call
([Formula1.com](https://www.formula1.com/en/latest/article/f1-to-launch-new-strategy-insight-graphic-powered-by-aws-at-hungarian-grand-prix.3h211Yy2IaW04biHGRY4EM),
[SVG](https://www.sportsvideo.org/2026/07/24/f1-launches-strategy-insight-graphic-powered-by-aws-at-hungarian-grand-prix/)).
The insight graphics I saw on the [AWS page](https://aws.amazon.com/sports/f1/) are small: two cars, one score each
("9.4" against "9.1" in medium-speed corners). Fox copied the driver's-eye display for IndyCar in 2026
([SVG, Feb 2026](https://www.sportsvideo.org/2026/02/27/back-on-the-grid-fox-sports-waves-green-flag-on-2026-indycar-season-with-drivers-eye-heads-up-display-live-drones/)).

**Golf, Toptracer.** A single blue ribbon curves up from the ball; three labels with pointer wedges sit on the curve
itself ("APEX 103 ft", "CURVE 33 ft", "BALL SPEED 140 mph"). A split screen puts the same trace over a 3D model of
the hole ([Toptracer TV](https://www.toptracer.com/tv)). It began because its inventor was annoyed he could not
see tee shots on television ([Golf.com](https://golf.com/news/toptracer-every-shot-nbc-broadcasts/)). Older
(broadcast debut 2008) but still the clearest "one line tells the story" example.

**Red Bull X-Alps 3D tracker (2025).** The press picture shows 3D terrain with two oversized white wing models; a
thick vertical pole drops from each wing to the ground with a label on it (the pilot's height made visible);
coloured track lines trail behind; a 2D mini-map sits bottom left and a race clock top centre. The right panel has
a leaderboard with coloured progress bars, a replay scrubber drawn like a ruler with day tabs and a "LIVE" button,
and race news. Selecting an athlete locks the camera for "a more immersive, cinematic experience". The athlete card
is a grid: status "Flying", distance covered, distance to goal, altitude, height above ground, vertical speed,
wind "23 km/h 20°", ground speed, night pass, plus a yellow penalty banner with a countdown
([feature page](https://www.redbullxalps.com/int-en/3d-live-tracking-features)). Earlier versions were built on
CesiumJS ([Cesium, 2023](https://cesium.com/blog/2023/06/14/red-bull-x-alps-2023/)). I found no heart rate or other
body data in it.

**Ordinary free-flight viewers.** [Flymaster live tracking](https://lt.flymaster.net/) today: a flat map and a
table headed "Pilots on livetracking", with "3D (Preview)" as a menu item. [PureTrack](https://puretrack.io/): a
flat map and a list. [Airtribune](https://airtribune.com/civl2026/): result lists and a task map of grey circles
joined by black arrows. A search result for a Paragliding World Cup news post described its live app as offering written
thermal-by-thermal commentary for newcomers, but that post returned "not found" when I re-checked and the live page
would not load, so treat this as unverified ([PWCA news index](https://pwca.org/news)).

**Others, briefly.** Tour de France coverage uses a 3D map with live GPS to show gaps, terrain and wind
([SVG, July 2025](https://www.sportsvideo.org/2025/07/23/how-nbc-sports-tells-the-story-of-logistically-complex-tour-de-france/)).
MotoGP added a 2D tracker of every rider in 2026 so that "nobody is missing from the map"
([MotoGP](https://www.motogp.com/en/news/2026/02/03/see-everyone-everywhere-discover-2d-tracking/1100693)). The 2026
Winter Olympics added first-person drones and a replay that breaks one athlete's movement into successive frozen
frames ([IOC](https://www.olympics.com/ioc/news/innovative-broadcast-coverage-bringing-fans-closer-to-action-than-ever-before-at-milano-cortina-2026);
the page would not load for me, so this is from the search summary of it and I saw no image). Drone racing made identical drones followable by covering them in
bright lights ([Wikipedia](https://en.wikipedia.org/wiki/Drone_Racing_League)) and by building lit gates
([Atomic Design](https://www.atomicdesign.tv/?p=3887)). An esports overlay guide states the rule best: graphics
"should support what the observer is showing instead of competing with the camera", and when a fight starts the
overlay "should leave enough visual space"
([LHM](https://lhm.gg/blog/what-makes-a-good-lol-broadcast-overlay)).

### Games

**Ghost of Tsushima (2020) and Ghost of Yōtei (2025).** In the frame I looked at, red leaves and grass stream in one
direction across the whole picture; there is no arrow and no mini-map. The studio says the wind points from the
hero to the goal as a single vector and that volume matters more than accuracy
([Game Developer](https://gamedeveloper.com/design/using-vorticles-to-simulate-wind-in-i-ghost-of-tsushima-i-)); the
lead effects artist says "everything needed to move"
([PlayStation Blog](https://blog.playstation.com/2021/01/12/how-stunning-visual-effects-bring-ghost-of-tsushima-to-life/)).
The 2025 sequel kept the idea ([GamesRadar](https://www.gamesradar.com/games/open-world/ghost-of-yoteis-art-director-wanted-the-rpg-to-look-like-a-living-painting-but-the-detail-required-stresses-even-me-out-when-the-wind-blows-the-trees-know-how-strong-the-wind-is)).

**Zelda: Breath of the Wild and Tears of the Kingdom.** The play screen I looked at has hearts top left, a small
stack of icons, a round mini-map bottom right, and nothing else: most of the picture is world
([Game Developer analysis](https://www.gamedeveloper.com/art/a-ui-ux-analysis-of-zelda-breath-of-the-wilds)). The
stamina wheel measures climbing, swimming and gliding ([Zelda Wiki](https://zeldawiki.wiki/wiki/Stamina_Wheel)); it
is a small green ring that appears beside the hero only while stamina is being spent (my own knowledge of the game,
not re-checked today). A "Pro" setting removes the mini-map, temperature gauge and noise meter and leaves only the
hearts; cold is then shown by the hero shivering
([Wccftech](https://wccftech.com/zelda-breath-of-the-wild-pro-hud/)). Rising air can be ridden with the paraglider
([Zelda Wiki](https://zeldawiki.wiki/wiki/Updraft)); it is drawn as pale streaks rising in a column (my own
knowledge, not re-checked).

**Journey (2012) and Sky (2019).** Flight energy is the scarf: its length is the tank, glowing marks on it are the
charge ([Wikipedia](https://en.wikipedia.org/wiki/Journey_(2012_video_game))). In Sky the cape shows the charge and
other players can read it too, for example to see that a friend needs a recharge
([Sky wiki](https://sky-children-of-the-light.fandom.com/wiki/Cape), read via search summary; the site blocked my
browser).

**Dead Space (2008).** Health is a lit bar on the hero's spine that steps through four colours; the lead interface
designer put every reading onto the suit ([Wikipedia](https://en.wikipedia.org/wiki/Isaac_Clarke),
[Game Developer talk](https://gamedeveloper.com/design/video-designing-i-dead-space-i-s-immersive-user-interface)).

**Death Stranding (2019, sequel 2025).** A blue arc with a glowing edge and fine scan lines sweeps out from the
player and leaves small marks on the ground. The in-game legend I read: blue dot safe, yellow dot steep, yellow
triangle dangerous, red cross impassable; blue, yellow and red squares for water depth
([80 Level](https://80.lv/articles/recreating-death-stranding-odradek-terrain-scanner-in-unity)). The pilot asks
the question with one press; the world answers in four symbols.

**Racing games.** The driving line is drawn on the road and changes colour from green through yellow to red
according to your speed against the ideal; it exists to make hard games approachable
([Giant Bomb](https://giantbomb.com/wiki/Concepts/Driving_Line)).

**Steep (2016).** In play: a short white arc beside the rider with "G-Force 5.8", a score with multiplier bottom
left, the trick name, and a laurel "Gold Medal won!" stamped over the action. The map is the mountain itself in 3D
with flags planted on it and the run drawn as a dashed line
([Interface In Game](https://interfaceingame.com/games/steep/)). Reviewers still called the menus the opposite of
the beautiful world ([Medium case study](https://medium.com/@fibrouspaper/game-ux-case-study-steeps-onboarding-14c35e890331)).

**Marathon (2026).** Flat blocks of acid green, electric blue and white, barcode-like marks on equipment, many
typefaces. The art director describes "strong graphic design and color statements"
([Creative Bloq](https://www.creativebloq.com/3d/video-game-design/bungies-art-director-explains-marathons-controversial-art-style)).
Players coined "fontslop" and called the interface an eyesore
([PC Gamer](https://www.pcgamer.com/games/fps/marathon-ui-designer-declares-himself-the-fontslop-merchant-and-promises-bungie-will-never-remove-the-sauce-from-the-ui),
[GamesRadar](https://www.gamesradar.com/games/fps/the-first-ever-fontslop-game-marathon-players-are-already-sick-of-looking-at-the-upcoming-bungie-shooters-eye-sore-ui)).
Its ancestor is Wipeout, whose whole package was designed "like a dance record"
([BFI](https://www.bfi.org.uk/features/wipeout-psygnosis-sony-playstation)).

**Flight Simulator.** Lift can be shown as grey 3D spirals; players argue about it because the picture is not the
real air ([forum](https://forums.flightsimulator.com/t/thermals-up-downdrafts-missing-implementation/377306?page=2)).

**Game UI Database.** The reference site (2,048 games, 80,980 screens) sorts in-play screens into types such as
Player Vitals, Compass, Waypoints and Markers, Spectral Vision, Photo and Camera Mode and Results Screen, and has a
layout tag "Diegetic" ([site](https://www.gameuidatabase.com/)). It blocked my browser after the first page, so I
could not browse inside it. Not covered for lack of good evidence: Ace Combat, Gran Turismo 7, Hades, Destiny.

## 3. Signature elements catalogue

Each entry: what it is, where seen, why it creates desire, transfer to Garud, risks. "FS" flight screen, "RP"
replay, "SH" share.

**1. The painted medium.** The invisible field drawn as a texture on the world (America's Cup wind on water).
Desire: it turns expert knowledge into something a newcomer sees at once; the makers call it the "holy grail".
Garud (RP, SH, possibly FS): paint the air Garud measured along the track: wind as a streaming texture, lift as
warm patches where the vario climbed. Risk: Garud knows the air only where the pilot flew, see trap 1.

**2. Reference lines on the world.** Ladder lines, first-down line. Desire: one line answers "who is ahead" or "how
far to go" with no number. Garud (RP, SH): lines across the replay at right angles to the task leg or the wind, so a
viewer sees progress; a single "reach" line for the glide home. Risk: SailGP's system is patented
([SVG Europe](https://www.svgeurope.org/blog/headlines/sailgp-season-5-enhanced-liveline-graphics-bring-augmented-reality-to-chase-boats/)),
so take the principle, not the look or the name.

**3. Flag tags.** Numbers pinned to the object on a small pole (SailGP, America's Cup, X-Alps height pole). Desire:
the eye never leaves the action; it also looks unmistakably like "live sport". Garud (FS, RP, SH): climb rate pinned
to the wing mark, wind speed pinned to the wind, height shown as a pole to the ground in replay. This is the direct
replacement for the grid of boxes. Risk: more than two or three tags becomes clutter.

**4. The tracer.** One ribbon for the path with labels at its key points (Toptracer; X-Alps track lines). Desire:
it is the entire visual identity of golf clips. Garud (RP, SH): the flight as one glowing ribbon over terrain with
three pinned labels (top of best climb, furthest point, landing). Risk: low; Garud's share card may already be close
to this, so the gain is in motion and labelling.

**5. The ghost.** A translucent second self for comparison (F1 ghost car, America's Cup ghost boat, SailGP headset
app). Desire: makes tiny differences visible and is made for social clips. Garud (RP only): ghost of the pilot's own
earlier flight at the same site, or of the plan. Risk: a ghost invites racing; it must never appear in the air and
never be framed as "beat it" (rule 2).

**6. Advice drawn in the world.** The driving line that changes colour. Desire: beginners feel capable at once.
Garud (RP, ground training): replay could colour the track by how well the turn was centred. Risk: in the air this
is coaching, which Garud forbids; drivers also tend to stare at the line instead of the road (my judgement, widely
held, not sourced).

**7. The scan pulse.** One press, a sweeping arc, the world answers in graded symbols (Death Stranding). Desire: it
feels like a superpower and is honest because the player asked. Garud (ground, RP): a pre-flight "scan" of the site
(wind by height, cloud base, the pilot's readiness) that sweeps and leaves four-level marks. Risk: every such
system uses red for the worst level; Garud cannot (rule 6), so use shape and amber.

**8. The vital you wear.** Energy or health on the character's body (Journey, Sky, Dead Space). Desire: no gauge to
read; in Sky others can read it too, which makes it social. Garud (FS, SH): the Garud wing mark at the centre of the
screen carries the pilot's state (calm, working, high) as a glow or a change in the wing shape, instead of a pulse
box. Risk: must be readable by shape alone in sunlight; no red.

**9. The gauge that appears only when needed.** Zelda's stamina ring, the Pro setting. Desire: the screen stays a
view, and when something appears it means something. Garud (FS): default screen shows very little; elements arrive
when relevant (airspace near, glide home in doubt, strong climb) and leave. Risk: competition pilots want fixed
positions; keep the configurable pages as the expert mode.

**10. Direction as flow, not an arrow.** Tsushima's wind. Desire: praised because players look at the world, not at
a pointer. Garud (FS): wind shown as streaks drifting across the screen behind the wing mark; speed is length and
density, direction is the drift. Readable in peripheral vision. Risk: thin particles vanish in sun and under
polarised glasses; continuous motion can pull the eye.

**11. The arc on the frame.** A curved gauge hugging the hero object (F1 halo arc, Steep G-force arc). Desire: reads
as "instrument" and "game" at once; F1 took it from games. Garud (FS, SH): Garud's existing ring and dial ideas fit
here; the lesson is to wrap them round the wing mark and overlay them on shared video. Risk: already the direction
of the chat 14 mockups, so not the missing edge by itself.

**12. The "why" caption.** One plain sentence beside the data (SailGP insight box, F1 Strategy Insight). Desire:
turns data into story for outsiders. Garud (RP, SH): each of the three debrief findings as a broadcast-style caption
pinned to its moment. Risk: none in replay; never in flight (trap 4).

**13. Quiet when loud.** The overlay recedes when the action peaks (esports rule; Zelda Pro). Garud (FS): the
screen sheds detail when the pilot's pulse is high or the air is rough, down to climb, height and the alert, then
returns. Risk: must be predictable; a pilot must never hunt for a moved number.

**14. The whole package.** One graphic identity across interface, marks, team badges and packaging (Wipeout, drone
racing, Marathon). Desire: people wear it and designers imitate it. Garud (SH, brand): one broadcast "package" for
app, share clips, YouTube and tour graphics. Risk: Marathon shows that style ahead of legibility gets punished.

**15. Frozen-frames replay.** One movement split into successive frames in one picture (2026 Olympics). Garud (RP,
SH): a thermal entry or a landing as a fan of wing positions along the track. Risk: needs heading and bank, which a
phone estimates only roughly (rule 4).

**16. The stamp.** A medal or grade stamped over the live picture at the moment it is earned (Steep). Garud (SH,
game layer): "Good Call" stamped on the replay at the moment of the decision. Risk: stamps must reward judgement
only.

## 4. Whitespace: what nobody in free flight does (as far as I could find in this lane)

1. **Nobody draws the air as a continuous picture.** Viewers show positions, tracks and tables; the X-Alps card
   gives wind as "23 km/h 20°". I found no pilot or spectator product that paints measured wind and lift as a field
   the way sailing does. Confidence medium: I checked trackers and viewers, not every instrument app (other lanes
   cover those).
2. **Nobody gives an ordinary pilot's flight the broadcast treatment.** Ghost, reference lines, flag tags and a
   "why" caption exist in sailing, F1 and golf, not in any flight replay I saw. Confidence medium.
3. **Nobody puts the pilot's body into the picture.** No heart rate or stress in the X-Alps tracker or the other
   viewers. Garud's stress map is already unique; shown in broadcast form it would have no equivalent. Confidence
   medium to high for trackers.
4. **Nobody makes the screen respond to the pilot's state.** Games and esports quieten the overlay when action
   peaks; I found no flight screen that does so from pulse. Confidence medium.
5. **Nobody lets you wear your state.** The Journey and Sky idea, a mark that carries your condition and that
   friends on a tour can read at a glance, is unused. Confidence medium.

## 5. Constraints and traps

1. **Honesty of the painted air.** The America's Cup needed three lidars and a refresh every second. Garud knows
   only the air it flew through. Draw only measured air, fade it with age, and leave the rest blank. Flight
   Simulator's invented spirals show how quickly users distrust a picture that is not the real air.
2. **Sun, gloves, polarised glasses.** Tsushima-style thin particles and Death Stranding's hairline cyan will not
   survive a cockpit in full sun. A tournament overlay guide lists thin type and low-contrast icons as the common
   failures on small screens ([LHM](https://lhm.gg/blog/how-to-design-cs2-tournament-hud)). Heavy strokes only.
3. **Attention.** Anything that moves pulls the eye. Flow must be slow and sit behind the wing mark, and a still
   mode must exist. This needs a test in the air before any promise.
4. **No explaining in the air.** At the 2025 X Games the broadcast cut away from a live run to show an AI recap of
   the previous one and viewers missed the action
   ([Yardbarker](https://www.yardbarker.com/snowboarding/articles/x_games_turning_ai_judge_platform_into_its_own_business/s1_17377_42379581)).
   Captions, ghosts and coloured lines belong on the ground.
5. **Ghosts and lines reward speed by default.** Every racing device has to be re-aimed at judgement.
6. **Red.** Driving lines, hazard scans and health bars all use red for the worst state. Garud keeps red for SOS,
   so danger needs shape, motion and amber.
7. **Style over legibility.** Marathon's 2026 "fontslop" backlash and Steep's reviews are the warning for "sci-fi
   and futuristic". One heavy typeface, few colours.
8. **In-world interfaces cost efficiency.** Designers note it is often very hard to make them as efficient as a
   plain readout ([A Good Interface, Mar 2025](https://indieklem.substack.com/p/19-the-diegetic-dilemma-benefits)).
   Keep the numbers one tap away and keep expert pages.
9. **3D terrain viewers are heavy.** X-Alps used a full globe engine. A small Compose team should plan a tilted
   map with drawn overlays for replay (my judgement), not a 3D engine.
10. **Inspired, not copied.** LiveLine is patented and named; the first-down line and the tracer are trademarks of
    their sports. Use the principles only.

## 6. Sources

Broadcast
- https://www.sportsvideo.org/2024/10/18/live-from-the-37th-americas-cup-how-this-years-coverage-found-the-holy-grail-of-seeing-the-wind/
- https://www.sailingworld.com/racing/how-windsight-iq-paints-the-picture/
- https://www.capgemini.com/news/inside-stories/make-the-invisible-visible/
- https://www.tvbeurope.com/live-production/sailgps-livelinefx-charts-a-new-course-in-on-screen-graphics
- https://sailgp.com/news/23/watch-liveline-graphics-boundaries-ladder-lines-sail-racing/
- https://www.svgeurope.org/blog/headlines/sailgp-season-5-enhanced-liveline-graphics-bring-augmented-reality-to-chase-boats/
- https://www.sportsvideo.org/2025/06/09/sailgp-launches-real-time-3d-tabletop-racing-with-new-ar-technology/
- https://www.sportsvideo.org/2025/08/13/sailgp-launches-racescape-xp-app-for-apple-vision-pro/
- https://www.autosport.com/f1/news/how-the-incredibly-tight-f1-2025-is-told-through-ghost-cars/10759038/
- https://www.autosport.com/f1/news/formula-1-to-experiment-more-with-new-halo-tv-graphics-5319054/5319054/
- https://www.formula1.com/en/latest/article/f1-to-launch-new-strategy-insight-graphic-powered-by-aws-at-hungarian-grand-prix.3h211Yy2IaW04biHGRY4EM
- https://www.sportsvideo.org/2026/07/24/f1-launches-strategy-insight-graphic-powered-by-aws-at-hungarian-grand-prix/
- https://aws.amazon.com/sports/f1/
- https://www.sportsvideo.org/2026/02/27/back-on-the-grid-fox-sports-waves-green-flag-on-2026-indycar-season-with-drivers-eye-heads-up-display-live-drones/
- https://www.toptracer.com/tv
- https://golf.com/news/toptracer-every-shot-nbc-broadcasts/
- https://www.si.com/nfl/2013/07/18/nfl-birth-yellow-line
- https://www.sportsvideo.org/2025/07/23/how-nbc-sports-tells-the-story-of-logistically-complex-tour-de-france/
- https://www.motogp.com/en/news/2026/02/03/see-everyone-everywhere-discover-2d-tracking/1100693
- https://www.olympics.com/ioc/news/innovative-broadcast-coverage-bringing-fans-closer-to-action-than-ever-before-at-milano-cortina-2026
- https://www.yardbarker.com/snowboarding/articles/x_games_turning_ai_judge_platform_into_its_own_business/s1_17377_42379581
- https://en.wikipedia.org/wiki/Drone_Racing_League
- https://www.atomicdesign.tv/?p=3887
- https://lhm.gg/blog/what-makes-a-good-lol-broadcast-overlay
- https://lhm.gg/blog/how-to-design-cs2-tournament-hud

Free flight
- https://www.redbullxalps.com/int-en/3d-live-tracking-features
- https://cesium.com/blog/2023/06/14/red-bull-x-alps-2023/
- https://lt.flymaster.net/
- https://puretrack.io/
- https://airtribune.com/civl2026/
- https://pwca.org/news

Games
- https://gamedeveloper.com/design/using-vorticles-to-simulate-wind-in-i-ghost-of-tsushima-i-
- https://blog.playstation.com/2021/01/12/how-stunning-visual-effects-bring-ghost-of-tsushima-to-life/
- https://www.gamesradar.com/games/open-world/ghost-of-yoteis-art-director-wanted-the-rpg-to-look-like-a-living-painting-but-the-detail-required-stresses-even-me-out-when-the-wind-blows-the-trees-know-how-strong-the-wind-is
- https://www.gamedeveloper.com/art/a-ui-ux-analysis-of-zelda-breath-of-the-wilds
- https://zeldawiki.wiki/wiki/Stamina_Wheel
- https://zeldawiki.wiki/wiki/Updraft
- https://wccftech.com/zelda-breath-of-the-wild-pro-hud/
- https://en.wikipedia.org/wiki/Journey_(2012_video_game)
- https://sky-children-of-the-light.fandom.com/wiki/Cape
- https://en.wikipedia.org/wiki/Isaac_Clarke
- https://gamedeveloper.com/design/video-designing-i-dead-space-i-s-immersive-user-interface
- https://80.lv/articles/recreating-death-stranding-odradek-terrain-scanner-in-unity
- https://giantbomb.com/wiki/Concepts/Driving_Line
- https://interfaceingame.com/games/steep/
- https://medium.com/@fibrouspaper/game-ux-case-study-steeps-onboarding-14c35e890331
- https://www.creativebloq.com/3d/video-game-design/bungies-art-director-explains-marathons-controversial-art-style
- https://www.pcgamer.com/games/fps/marathon-ui-designer-declares-himself-the-fontslop-merchant-and-promises-bungie-will-never-remove-the-sauce-from-the-ui
- https://www.gamesradar.com/games/fps/the-first-ever-fontslop-game-marathon-players-are-already-sick-of-looking-at-the-upcoming-bungie-shooters-eye-sore-ui
- https://www.bfi.org.uk/features/wipeout-psygnosis-sony-playstation
- https://forums.flightsimulator.com/t/thermals-up-downdrafts-missing-implementation/377306?page=2
- https://www.gameuidatabase.com/
- https://indieklem.substack.com/p/19-the-diegetic-dilemma-benefits
