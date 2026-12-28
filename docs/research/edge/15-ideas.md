# The big ideas: final shortlist and record (concept team, 27 to 28 Dec 2026)

This is the record of the concept round that followed the edge research (`00-brief.md`, `SUMMARY.md`, lanes 01 to 14).
Fifteen candidates were written, five judges scored them, a selector proposed four, three sceptics attacked the four,
and the lead settled the list below. Nothing here has been shown to a pilot or to the owner yet.

**Read this first.**

- **Three ideas, not four.** The selector's fourth, Leave Your Shadow, was withdrawn after the attacks (section 2).
  The letters A, B and D are kept so that every attack can be traced; there is no C.
- **The air stays quiet by rule.** Only idea A changes what the flight screen looks like. B and D leave it plain on
  purpose and put their edge on the ground: before take-off, after landing and in what gets posted. The boards should
  be read in that order: posted picture, after landing, then the flight screen.
- **How sure, in order:** A, then D, then B. A is the lead. D is a different kind of thing (a ritual, not a picture).
  B is a look that is strong at one of the owner's sites and plain at another (both were drawn from real ground).
- **One invented example flight is used throughout** so that the pictures agree with each other and with the board
  brief: Kerio Valley, take-off Kerio View at Iten (2,340 m in the app's own site data), 14 January 2027, take-off
  13:36, landed 15:48, 2 h 12 in the air. The moment shown in the air is 14:21, climbing 2.4 m/s at 2,960 m, about
  3 km north of take-off. The flight runs about 5.5 km north along the rim and back, then out to a landing on the
  valley floor about 5.6 km east of take-off at about 1,180 m. Wind measured from the east between 2,400 and 3,150 m.
  The ground is real (elevation tiles, 38 m grid); the flight, the landing spot and the wind are invented. Every board
  should carry the words "invented flight" until the January tours give a real one.
- **Each board also carries one plain day:** eight minutes from top to bottom (09:12 to 09:20), no full circle, no
  terrain saved, flight started by itself. If an idea is empty on that day, the board must show it.

## 1. The shortlist

### Idea A: Seen From Below

**The sentence.** Every other flying app looks down at a map; Garud looks up: the eagle on its screen opens its wings
when the air lifts you, and after you land the same eagle draws the line you flew, on your own photo.

**Built from.** C8 (Wings Open) for the flight page. C1 (Look Up) for the flown line, its one-drag fit and the words
"fitted by hand". C1's side-on flight line, which the selector had dropped, is restored as the form that is whole for
every flight. After the sceptics' projection, and the lead's own from real Kerio ground, the photo of the flight hanging
over the real hill is no longer the lead: it is a second stage that must be proved first.

**The owned shape.** The icon's eagle, seen from below, at the head of the line the pilot flew.

1. The eagle. Body, notched tail and the curved wing edges stay as in the icon (this also keeps it clear of a
   mountain-sport eagle made of two straight plates). No outline, no gradients, no eyes, no feather strokes, no
   flapping. The postures are defined by silhouette, measured on the icon's real path (span E = 62 units, height
   0.63 E), not by hinge angles:
   - LEVEL: the icon exactly. Wingtips forward, level with the head. Width 1.00 E.
   - OPEN: wings straight out to the sides (each wing about 30 degrees back from the icon about the shoulder). This
     is the widest shape the icon can make: 1.14 E. Three square slots in each wingtip (each 0.05 E wide, 0.12 E deep).
   - DRAWN: an arrowhead. Wings swept about 60 degrees back and shortened by about a quarter, about 0.78 E wide,
     tips near the tail. This is new art: it cannot be made by turning the icon's wings.
   - FOLDED, on the ground only: wings down against the body, about 0.30 E wide. New art, used only at large size.
   A person must draw the four as stills before any page is built. Two small fixed white ticks sit on the screen
   where the LEVEL wingtips are, so the shape is read against something: in OPEN the tips are outside and below the
   ticks, in DRAWN well inside them.
2. What drives it. Climb averaged over 3 s. OPEN at or above +0.1 m/s, DRAWN at or below -2.5 m/s (the vario's own
   thresholds), LEVEL between, with 0.2 m/s of hysteresis. Changes are cuts. A posture is entered at most once in
   5 s; leaving OPEN is never delayed. There is no bigger posture for stronger lift. A setting keeps the eagle level
   all flight.
3. The flown line. One continuous heavy stroke, round ends, the same weight everywhere, a flat ground tick three
   stroke-widths long under take-off and under landing. Garud orange with a dark casing a quarter of the stroke wide.
   Never red. Two forms:
   - The flight line (always available): the whole flight side-on in a box 2 wide by 1 high. Left to right is time,
     bottom to top is height between that flight's own lowest and highest point, so a sled ride and a six-hour flight
     are the same size. At most 24 corners at sticker size. The eagle sits at the chosen moment, just clear of the
     line (a gap of half a stroke), in the posture it had then.
   - The line in true place (Look up, second stage): the same stroke placed by the phone's position, compass, tilt
     and lens angle in the pilot's own photo of the hill, corrected by one drag. It is drawn only where the track is
     more than 1 km from the camera; nearer than that it stops, and the picture says what is left out.
   No dashes and no other pilots' lines until the hiding function and the tour service exist.

**In the air.** One page, black. The eagle fills the upper half, solid orange, level span about 280 pt of the 412 pt
width, with the two fixed ticks. Under it CLIMB (about 120 sp) and ALTITUDE (about 72 sp) in white Inter Tight
ExtraBold and one small numeral of the pilot's choice (airtime by default).

- Before take-off (armed): the eagle is FOLDED, with the site name, ARMED and one line from the checks Garud already
  has ("YOU 4 OF 5 · DAY: GO, FORECAST").
- Take-off: when recording begins the eagle is simply shown LEVEL. No haptic and no tone, because take-off is
  detected 10 to 35 s after the feet leave the ground.
- Climbing: OPEN (wide, straight, slotted tips). Example: CLIMB +2.4, ALTITUDE 2,960.
- Gliding: LEVEL, which is the icon. In sink stronger than 2.5 m/s: DRAWN.
- Landing: on the pilot's own hold to land (1.2 s) the wings fold and two falling notes play. A flight that saved
  itself shows the folded eagle silently, and the closing moment plays when the debrief is first opened.

Warnings stay as they are today: the banner in the status row, with "no terrain saved" and "outside saved airspace
area" shown on this page too. The eagle never means that all is well. Pulse never touches it. Absent: map, compass,
speed, glide number, boxes, dial, ring, any sentence or advice. Competition pilots add it as one page or one box.

**After landing.** The debrief opens on the flight line. It draws itself left to right in about six seconds with the
flight's vario tones played fast (skipped with animations off); the eagle rides the head of the stroke in the posture
it had at each moment and folds on the right-hand ground tick. Heavy type: place, date, airtime. The pilot sees the
rhythm of the flight at a glance: where the eagle was open, where it was drawn, how the last glide came in. A
top-to-bottom flight is one slope between two ticks, and it is complete.

Two buttons. "Put it on a photo" opens the gallery: any photo, flight photos included. "Look up" is the second stage
and is offered only when all three are true: two minutes have passed since landing, the pilot is 150 m or more from
the landing point ("Move off the landing area first"), and at least a third of the flight lies between 1 and 10 km
from where the pilot stands. Otherwise it says "Your flight is out of sight from here". In Look up the pilot first
slides a thin outline of the expected skyline onto the real ridge (or, where there is no skyline or no saved terrain,
drags the take-off tick onto the real launch); no shutter until that is done. The saved photo has the line burnt in
and the words "fitted by hand". The one tag is a time and one word ("13:52 · climbing"); a figure appears only by a
switch for that post, and the eagle keeps away from the highest point and the strongest climb unless the pilot moves
it there by hand.

A day not flown shows the eagle resting on its ground tick with "Not today." and the reason.

**The share.** Chosen each time, nothing automatic. Lead: the pilot's own photo with the flight line, the eagle and
one tag, and one line of heavy words (place if chosen, date, airtime). Where Look up was possible: that photo, or the
front-camera portrait, with the line in true place (no promise that the line passes behind the body; the pilot frames
it beside the head). No photo: the flight line on a deep navy card. Never three figures in a row, never a small
plan-view track, no finding line until the findings are rewritten (today they are best climb, pulse peak and longest
glide, which are maxima). Never by default: maximum height, distance, G, pulse.

**With no pulse sensor.** Whole in all three places: barometer, position and the photo. A strap or broadcasting watch
adds, after landing only and off until chosen for that share: the stroke drawn 1.5 times heavier where pulse was raised
for this pilot (scaled to this flight, left plain when the flight's range is under about 15 bpm) and one tag such as
"pulse settled 4 min after take-off". The live eagle never reacts to pulse.

**Why (for the owner).** It is the only idea that changes the flight screen itself into something no other app has,
your own eagle, alive, and then lets that eagle sign every picture a pilot posts.

**Risk (for the owner).** The eagle will look like a toy unless it is drawn hard and mechanical; and the picture of a
flight hanging over the real hill came out smaller and stranger than hoped when we drew it from the real ground at
Kerio, so that part must be proved on your phone before anyone is promised it.

**Nearest rival, and how it stays clear.** Checked 27 Dec 2026 by the novelty judge and the prior-art sceptic.

- On the flight page: Parafly's ring that lights on the side of stronger lift
  (https://apps.apple.com/gb/app/id6832191236) and XC Fly's coloured climb arc on the watch
  (https://apps.apple.com/gb/app/id6778536818). No flying app found with its own emblem acting as the gauge. Living
  gauges have a history of reading as toys: the first Fitbit's flower (https://spectrum.ieee.org/fitbit), Ford's
  growing leaves (https://www.autoblog.com/2009/10/29/ford-smart-gauge-engineer/). Claim only "the icon is the
  instrument"; climb itself is old information.
- The eagle's drawing: Salewa's mark is an abstract eagle of two flat wing plates
  (https://wildsnow.com/14172/salewa-logo-design-new/, registration
  https://trademarks.justia.com/790/99/salewa-79099858.html) and Salewa sells a hike-and-fly line
  (https://salewa.com/hike-fly). An eagle built from bars is Emporio Armani's
  (https://www.pixartprinting.co.uk/blog/emporio-armani-logo/). An airline and an air-force unit sit near the name
  (https://en.wikipedia.org/wiki/Garuda_Indonesia, https://en.wikipedia.org/wiki/Garud_Commando_Force). Stay clear
  by keeping the body, the notched tail and the curved wing edges, no bars, no feathers; put Salewa's mark in the
  48 px comparison row and in the trade-mark look (software, clothing, sports goods). Not legal advice.
- On the share: a mark on the pilot's own photo is a shipped format in free flight (SkyViz, https://skyviz.io/features;
  Volario's share card with a height profile, https://apps.apple.com/gb/app/id6760786982) and it is Strava's recipe:
  an orange line and white words on the athlete's photo
  (https://support.strava.com/en-us/articles/17718841-how-do-i-share-my-strava-activity-to-instagram-stories-as-a-transparent-sticker).
  Strava's orange is #FC5200 (https://developers.strava.com/guidelines/); Garud's is #FF5F00. Stay clear by what
  Strava lacks: the eagle at 120 px or more, the side-on line, the dark casing, the ground ticks. Test the share at
  160 px beside a real Strava sticker and a flat stat overlay before any board is believed.
- For Look up: plane and star apps label the sky (Flightradar24,
  https://support.fr24.com/support/solutions/articles/3000137971-how-to-use-ar-view-in-the-flightradar24-mobile-app;
  SkyView, https://apps.apple.com/us/app/skyview/id404990064), DJI draws the return route in the camera
  (https://heliguy.com/blogs/knowledge-base/how-to-use-smart-rth-on-the-dji-mini-4-pro-drone), PeakFinder has the
  drag-the-skyline fit (https://www.peakfinder.com/mobile/camera), PeakVisor draws trails in the camera
  (https://apps.apple.com/app/id1187259191), golf has the shot tracer
  (https://apps.apple.com/us/app/shot-tracer/id1140451547) and Sun Seeker draws the sun's path across the sky
  (https://apps.apple.com/us/app/sun-seeker-sunlight-tracker/id330247123). No flying app was found that places the
  pilot's own flown track in a photo from where they stand. Claim only that, never "the first line in the sky", and
  never the words AR, tracer, sky paths, skyline or overlay. "Look Up" is also the name of a photo action on every
  iPhone (https://support.apple.com/HT213088): choose the iPhone label before the port.

**What it stands on, and rough size.** Stands on: climb at sensor rate, the vario's thresholds, take-off and landing
events, the 1.2 s hold button, tone synthesis, 1 Hz samples, the share bitmap route. Missing: the eagle redrawn as a
body and wings in four postures; a posture state machine; the flight line renderer; a photo picker and photo
compositing (none exists, three to five days, useful to every idea); and for Look up everything: no camera code beyond
the QR scanner, no orientation-sensor code, no lens-angle read, activity locked to portrait.

- Cheap form (eagle page, sounds, flight line, photo share): about three to four weeks.
- Full form (Look up): first a two-week proof of the projection on photos with known position and bearing, front lens
  and zoom included; then about a month more, and only if the line lands within a few degrees after one drag.
- If the proof fails, the owner still has the cheap form whole: the living eagle and its line on any photo.

Proofs already made (lead, 28 Dec, rough): the postures cut from the real icon path confirm the widths above (8 degrees
forward is narrower than the icon, 0.92 E; 30 degrees back is the widest, 1.14 E; 0.71 E needs 85 degrees). A flight
projected on real Kerio ground from the valley floor, 5.8 km from take-off: at the main lens the escarpment is a band
about 11 to 13 degrees high, a 630 m climb is about 100 px tall in a 1350 px picture, 45% of the flight is in the frame,
the take-off sits behind the edge of the bench below the rim, and the glide out to the landing rises straight up and out
of the top of the picture. From the launch looking out, 21 to 25% of the same flight is in the frame.

**Picture in the air (brief for the designer).** One phone screen, 412 by 915 pt, portrait, pure black, drawn as seen
in hard sun (no glow, no gradients). Moment: 14:21, climbing.

1. Status row, y 0 to 40: "14:21" left; right: battery, a white recording dot, the SOS chip (the only red).
2. The eagle: Garud's icon eagle seen from below, flat solid orange, OPEN posture: wings straight out to the sides,
   tips level with the shoulders, three square slots in each tip; body, head and notched tail exactly as the icon.
   Centre x 206. Head top at y 182, tail tip at y 358, wingtips at about x 46 and x 366, y 262. Width 319 pt (LEVEL
   would be 280).
3. Two fixed reference ticks, white, 4 by 20 pt, centred at x 66 and x 346, y 176 (where the LEVEL wingtips would be).
4. CLIMB: "+2.4" white Inter Tight ExtraBold 120 sp, left edge x 24, baseline y 600. Label "CLIMB m/s", heavy small
   capitals 14 sp, 60% white, at y 482.
5. ALTITUDE: "2,960" white ExtraBold 72 sp, left edge x 24, baseline y 706, unit "m" at 28 sp. Label at y 630.
6. Small third numeral: "0:45" bold 34 sp, right-aligned to x 388, baseline y 706, label "AIRTIME".
7. Hold to land: an outlined pill 364 by 64 pt at y 812 to 876, white 3 pt stroke, "HOLD TO LAND" heavy 18 sp.

Nothing else on the screen. Beside the phone on the board: a strip of the four postures at 96 pt with the two ticks and
captions (FOLDED: on the ground. DRAWN: sinking faster than 2.5 m/s, 3 s average. LEVEL: the icon. OPEN: climbing,
3 s average), and the icon eagle at 48 px in one colour.

**Picture after landing (brief).** Main phone, 412 by 915 pt, black: the first screen of the debrief.

1. Top bar: "FLIGHT" heavy small capitals 14 sp top left.
2. The flight line in a box 364 by 182 pt (x 24 to 388, y 150 to 332). Orange stroke 8 pt, dark casing 2 pt, round
   ends. It starts on a flat ground tick at the left edge at 59% of the box height (take-off, 2,340 m), runs nearly
   level for the first 8% of the width, climbs to 95%, dips to 77%, climbs to the top of the box at 36% of the width,
   then five smaller saw-teeth between 67% and 95% as far as 83% of the width, then one long descent to the bottom
   right corner, ending on a second ground tick (landing, 1,180 m).
3. The eagle: flat orange, 56 pt across, OPEN, just above the line at 34% of the width (the 14:21 climb), with a
   clear gap. One tag to its right: a black rounded block, white ExtraBold 16 sp, "14:21 · CLIMBING".
4. Under the box, white ExtraBold: "KERIO VALLEY" 40 sp at baseline y 420; "14 JAN 2027 · 2 H 12" 24 sp at y 462.
5. Buttons: a solid orange button "PUT IT ON A PHOTO" at y 640 to 704; an outlined button "LOOK UP" at y 720 to 784;
   a plain text button "Replay" at y 820.

Inset one, a second phone at half size: the Look up photo after the fit, on a real photograph taken from the valley
floor looking west-north-west at two times zoom (use the share brief's second picture, same geometry). Top left
"LOOK UP"; bottom: a solid orange shutter disc, a chip "fitted by hand", a switch-camera glyph.
Inset two, the plain day, at half size: the same debrief screen for the eight-minute flight: the line is one straight
slope from a tick at the top left to a tick at the bottom right, the LEVEL eagle at its middle, "KERIO VALLEY",
"14 JAN 2027 · 8 MIN", and only the "PUT IT ON A PHOTO" button.

**What gets posted (brief).** A feed picture, 1080 by 1350 px (also a 1080 by 1920 story crop). Base: the pilot's own
photo taken in flight: knees and boots in the harness, the golden escarpment and the valley floor below, late afternoon.

1. The flight line, lower left, in a box 520 by 260 px (x 60 to 580, y 900 to 1160): the same shape as on the debrief,
   orange 12 px with a dark casing 3 px, ground ticks at both ends.
2. The eagle: flat orange, 120 px across, OPEN, just above the line at 34% of its width. One tag: black rounded block,
   white ExtraBold 30 px, "14:21 · CLIMBING".
3. Under the box, white Inter Tight ExtraBold with a soft dark backing: "KERIO VALLEY" 68 px at baseline y 1240;
   "14 JAN 2027 · 2 H 12" 40 px at y 1295.
4. Bottom right, 22 px: "line measured in flight".

No maximum height, no distance, no pulse, no map.
Second, smaller picture on the board (1080 by 1350), the Look up photo, drawn from the real projection: a photograph
from the valley floor. Near ground (red earth, acacia scrub) fills everything below y 915. The escarpment is a band
from y 915 up to a skyline at about y 470 to 520. Sky above. The orange line (12 px, dark casing) starts on a ground
tick at x 210, y 579 on the hill face below the skyline, runs right in two shallow beats along the face between y 520
and y 580 as far as x 670, climbs in one tight leaning stack from x 590, y 520 to x 545, y 390, runs right and
slightly down to x 1030, y 440, then turns and rises straight up, leaving the top of the frame at about x 1045. The
eagle, 110 px, OPEN, sits beside the top of the stack with the tag "13:52 · CLIMBING". Bottom left: "KERIO VALLEY",
"14 JAN 2027"; small: "line measured in flight · fitted by hand · last 12 min overhead, not drawn". Place a 160 px
thumbnail of the lead picture beside a real Strava sticker and a flat stat-overlay share, to check they cannot be
confused.

**The mark at coin size.** In a 48 px box, one colour, the mark is the app icon's eagle as it is, 34 px across. The
flight line appears only from about 96 px (smaller, it reads as a zigzag or as a kite on a string). Day not flown: the
same eagle resting on a flat ground tick 20 px wide. Untested: draw both in a row with wing-arc, ring and coil icons
and Salewa's mark before believing them.

**Colour and type.** In the air: black, one orange shape, two white ticks, white numerals in Inter Tight ExtraBold;
meaning is carried by shape and position, never by hue. On photos: the orange line with a dark casing so it holds on
bright sky and dark hill alike; one black tag with white heavy type. Cards: deep navy. Red only on the SOS chip. No
pale gold, no thin strokes, no glow.

### Idea B: Printed By The Wind

**The sentence.** When you land, Garud prints the ground you flew over the way the wind you measured met it: pale on
the slopes that faced it, black on the lee side, your flight the only colour.

**Built from.** C13 (Wind Shadow), repaired twice. From the safety judge: no lit ground in the air; a fixed frame per
site, so flying further prints nothing more. From the sceptics: no ground at all on the flight page; solid tone only
for ground within 300 m in height of where wind was measured, each height band by its own estimate, the rest in stripes
from the model wind at equal weight; the height band printed on the picture; direction only in public, never the speed;
no bar on the poster; "lee side", not "shelter", with a fixed line "lee side: not a calm place"; the forecast view moved
off the armed screen; the shelter rule named as the published index it is; the sentence rewritten because the old one
was close to another product's manual. From C2: the wind bar empties after five minutes. From C3: keep each circle's
raw wind.

**The owned shape.** One drawing rule for ground: flat tones, hard edges, as a print.

- FACING (off-white): ground steeper than 8 degrees that faces within 70 degrees of the wind's bearing and is not in
  the lee.
- LEE SIDE (black): ground from which a line traced upwind, rising 1 m in every 10 m, meets higher ground within
  3 km. This is the published "maximum upwind slope" index with a threshold of about 5.7 degrees, and the small print
  says so. It is a drawing rule, not a simulation.
- PLAIN (35% grey): everything else.
- Edges are smoothed so no patch is narrower than about one sixtieth of the frame.
- SOLID tone = ground within 300 m in height of where this flight measured wind, drawn with the estimate for that
  height. COARSE DIAGONAL STRIPES in place of the off-white and the black = the same rule from the model wind,
  everywhere else, at the same visual weight, so nothing looks unfinished. A coarse dot grid = no terrain data.
- A plain grey disc 300 m across covers every take-off and landing, so no tone is ever drawn on the spot a pilot
  stands on.
- The frame is fixed per site by the site guide, north up, the same for every flight there (Kerio: 10 km wide by
  12.5 km tall, take-off 3 km from the left edge, half way up).
- One fixed arrowhead on the frame edge the wind came from. Its size never changes.
- The flight: one heavy orange line with a dark casing; drawn as an outline where the pilot was less than 300 m above
  lee-side ground. The pilot is the icon eagle at the landing end.

In the air the only part of this is the wind bar: a solid bar 14 pt thick in an outline rail along the top edge,
length = measured wind on a fixed scale (full at 40 km/h, in steps of 5 km/h), solid when measured, empty rail when the
measurement is older than five minutes.

**In the air.** This idea's picture is on the ground, and the board should say so in one line. The flight page is plain
black with the wind bar and three numerals.

- Before take-off (armed): the bar is striped with "MODEL WIND E 10 · 700 hPa, ABOUT 3,100 m". No ground is drawn.
- Take-off: nothing changes; the bar empties to its rail.
- Climbing: after the first full circle the bar turns solid. Numerals: CLIMB +2.4, ALTITUDE 2,960, WIND "E 15" with
  its age ("2 MIN"). Garud never prompts the pilot to circle.
- Gliding: the bar holds the last measured wind with its age growing; after five minutes it empties and shows the age
  only. It never shows forecast in the air.
- Landing: the pilot's own hold to land ends the page. The print appears in the debrief, not across the save.

Absent: any ground, map, contours, place names, lift colours, arrows, streaks, 3D, and the words lift, rotor and
turbulence. The wind-facing view of a launch from the model wind lives on the site and weather screens for the evening
before, never on the armed screen.

**After landing.** The debrief opens on the fixed frame in plain grey; then, in one cut, the tones come on (ground
only). The replay runs at 30 or 60 times speed and the tones swing as the wind turned with height and through the
afternoon (a flat picture re-toned a few dozen times, no terrain engine). Under it, facts only:

- "Wind from E between 2,400 and 3,150 m, measured in 6 circles. The model said E at 3,100 m."
- "You were within 300 m of lee-side ground for 4 of 132 minutes."
- The fixed lines: "Pale: slopes that faced the wind. Black: lee side, by the 1 in 10 rule. Lee side: not a calm place.
  Solid: measured in this flight. Striped: model wind. A drawing rule, not a forecast."

Nothing pairs sink with lee ground, and nothing is said about landing fields. The measured speed by height ("E 15 at
2,400 to 2,800 m, E 20 above") is shown here, in private. The plain day (no full circle) is printed entirely in
stripes and says "no wind measured: model wind shown". A day not flown keeps the striped print with "Not today." and
the reason.

**The share.** A poster that stands alone (4:5 or 9:16): the print full bleed, the flight as one heavy orange line, the
arrowhead on the windward edge, and the words: place (only if chosen), date, "wind from E, measured in flight between
2,400 and 3,150 m", and the rule in small type. No speed, height, distance, G or pulse. Because the ground gives a site
away, a second version carries no ground: the eagle with the arrowhead and "wind from E, measured" as a small stamp on
the pilot's own photo. Stills only, nothing automatic. For tours: one print per flying day makes a matching set for the
group.

**With no pulse sensor.** No pulse is used anywhere, so the page, the print and the poster are identical with or
without a sensor. A strap adds, after landing only and never on the poster by default: small solid dots on the track
where pulse was raised for this pilot.

**Why (for the owner).** It would give Garud's ground a look of its own: a bold black and white print of your mountains
with your flight as the only colour. Drawn from the real ground at Bir it comes out striking.

**Risk (for the owner).** It is strong only where the mountains are complicated: drawn from the real ground at Kerio it
is a grey sheet with one pale band. Nothing changes in the air. And pilots may read "pale" as "good air" when it is
only a drawing rule.

**Nearest rival, and how it stays clear.**

- XCSoar, the open-source glide computer, shades terrain from the wind bearing by default: "brighter areas are on the
  upwind side of hills and dark areas in the lee of the hill" (manual:
  https://download.xcsoar.org/releases/7.45/XCSoar-manual.pdf; default in the source:
  https://raw.githubusercontent.com/XCSoar/XCSoar/master/src/Terrain/TerrainSettings.cpp). It is soft shading, live,
  everywhere at once. So Garud does not claim to be first to light terrain by the wind, and never "a look no flying
  app has".
- A gliding club publishes ridge-wind maps that hatch slopes in the shelter of bigger ground upwind
  (https://aerodrome-gruyere.ch/windmap, known from search summaries only). burnair Go marks hand-drawn lee zones
  (https://apps.apple.com/gb/app/id1666354109).
- The lee rule is a published terrain index: Winstral's maximum upwind slope
  (https://smrf.readthedocs.io/en/latest/user_guide/wind_models.html), also in RSAGA
  (https://search.r-project.org/CRAN/refmans/RSAGA/html/wind.shelter.html) and Whitebox
  (https://jblindsay.github.io/ghrg/Whitebox/Help/HorizonAngle.html). Garud names it instead of presenting it as its
  own.
- Hard cast shadows on a map are a known picture from sun tools (https://shademap.app/help/); ski apps colour slopes
  by aspect (https://www.onxmaps.com/backcountry/app/features/slope-aspect-map).
- What is left to own is narrow: the hard three-tone print, solid for measured against stripes for model, the height
  band printed on the picture, the moment the tones come on, the replay, the poster. Avoid the words slope shading,
  lee zones, windshade, turbulence risk, wind shadow, "See the invisible" and "Read the air".
- A gate before any board: XCSoar on the test phone with its default wind shading, and one of the club's maps, beside
  Garud's print of the same ground. If they look alike, drop the idea.

**What it stands on, and rough size.** Stands on: the terrain grid (38 m cells), the wind log, altitude per sample,
the model wind, the track, the share bitmap route. Missing: the print renderer (classify cells by slope and aspect,
trace the lee upwind, smooth the edges, draw flat tones and stripes); each circle's raw wind kept (data/Wind.kt
averages estimates under ten minutes apart; about ten lines); more model levels (today 925, 850 and 700 hPa); real
flights to check the picture. The Kerio frame needs about six tiles, inside the present cache of 24. Order: the print
as a still first, rendered off the main thread (two to three weeks); then the replay and the wind bar. About a month,
testable as stills in the build box.

Proof already made (lead, 28 Dec, rough, real elevation tiles, about 80 lines of code): Kerio with wind from the east,
10 by 12.5 km frame: 64% plain, 33% pale (one broad band, the escarpment face, with the bench as a grey strip inside
it), 3% black. Kerio, 20 by 25 km: 80% plain, 17% pale, 3% black. Bir Billing with wind from the south-south-west,
20 by 25 km: 45% black, 34% pale, 22% plain, a bold print of ridges. The hills across the Kerio valley are more than
20 km from the take-off and are outside either frame.

**Picture in the air (brief).** One phone screen, 412 by 915 pt, portrait, pure black, as seen in hard sun. Moment:
14:21, climbing.

1. Status row, y 0 to 40, with the SOS chip (the only red).
2. Wind bar: at y 48 to 62, a rail the full width with a 2 pt off-white outline; solid off-white fill from the left
   edge to 37.5% of the width (15 on a scale where the full width is 40 km/h). Under it at y 70, heavy small capitals
   14 sp: "WIND FROM E · MEASURED 2 MIN AGO".
3. CLIMB: "+2.4" white Inter Tight ExtraBold 120 sp, left edge x 24, baseline y 330; label "CLIMB m/s" above.
4. ALTITUDE: "2,960" ExtraBold 72 sp, left edge x 24, baseline y 470, unit "m" 28 sp; label above.
5. WIND: "E 15" ExtraBold 72 sp, left edge x 24, baseline y 610, with "km/h · 2 MIN" 16 sp; label above.
6. Hold to land pill at y 812 to 876.
7. Between y 640 and y 800: empty black. One line for the board caption, not on the screen: "The picture comes when
   you land."

Inset at half size, the armed screen: the same page with the bar drawn in coarse diagonal stripes at 25% of the width
and the label "MODEL WIND E 10 · 700 hPa, ABOUT 3,100 m"; numerals show dashes; the word ARMED and the site name.

**Picture after landing (brief).** One phone screen, 412 by 915 pt, the first screen of the debrief. North up. The
fixed frame (10 km wide by 12.5 km tall) fills x 0 to 412, y 60 to 575. Positions below are given as a share of the
frame's width (W) and height (H), taken from the real render.

1. Ground in flat tones, hard edges. A pale band runs from top to bottom: its left edge wavers between 31% and 37% W,
   its right edge between 72% and 88% W. Inside it a long grey strip (the bench) from 39% to 57% W, between 15% and
   80% H. Left of the band the plateau is 35% grey with black lee patches at the upper left (23% to 43% W, 1% to 15% H)
   and the lower left (12% to 30% W, 61% to 99% H). Two small black ovals sit in the band at 73% W, 20% H and 72% W,
   50% H. Right of the band the valley floor is 35% grey.
2. Solid and striped: the left-hand strip of the pale band, about 10% W wide (the top step under the rim), is solid
   off-white, and the black patches on the plateau are solid black. The rest of the pale band is drawn in coarse
   diagonal off-white stripes on grey.
3. Grey discs, 12 pt across, at the take-off (30% W, 50% H) and the landing (86% W, 53% H).
4. The flight: orange line 6 pt with dark casing, from a ground tick at the take-off, north along the left edge of the
   band to 29% W, 6% H, back to the take-off, then out east in one straight line to a ground tick at the landing. A
   short stretch at the north end is outline only. The icon eagle, orange, 28 pt, sits at the landing.
5. A solid off-white arrowhead, 20 pt, on the right-hand edge of the frame at half height, pointing in.
6. Bottom sheet, y 575 to 915, black: white Inter Tight ExtraBold 24 sp, two lines: "WIND FROM E, MEASURED 2,400 TO
   3,150 m." "MODEL SAID E AT 3,100 m."; 18 sp: "Within 300 m of lee-side ground for 4 of 132 minutes."; a replay scrub
   bar with a solid orange knob; smallest lines, 12 sp, 60% white: "Pale: slopes that faced the wind. Black: lee side,
   1 in 10 rule. Lee side: not a calm place. Solid: measured in this flight. Striped: model wind. A drawing rule, not
   a forecast."

Inset one, at half size: the same frame for the plain day, every pale and black area in stripes, a short orange line
from the take-off straight out to the landing, and "NO WIND MEASURED: MODEL WIND SHOWN".
Inset two, at half size, for honesty about sites: the same rule on the real ground at Bir Billing, wind from the
south-south-west: about half the frame black, a third pale, in long slanting ridges.

**What gets posted (brief).** A poster, 1080 by 1350 px, north up, no photo.

1. The same fixed frame, full bleed over the whole 1080 by 1350 px, with the geometry of the after-landing brief:
   the pale band from about x 335 to x 400 on its left to about x 780 to x 950 on its right, the grey bench strip
   inside it, grey plateau with black patches at the upper and lower left, grey valley floor on the right. Flat
   tones, hard edges, coarse stripes where the tone comes from the model wind. No place names on the ground.
2. The flight: orange line 12 px with dark casing 3 px, from the take-off (x 324, y 675) north to about x 313, y 81,
   back, and out to the landing (x 929, y 718). Ground ticks at both ends. The icon eagle, orange, 90 px, at the
   landing end.
3. A solid off-white arrowhead, 44 px, on the right-hand edge at half height, pointing in.
4. Words on a black band laid over the bottom of the print (y 1130 to 1350), white Inter Tight ExtraBold:
   "KERIO VALLEY · 14 JAN 2027" 60 px; "WIND FROM E, MEASURED IN FLIGHT BETWEEN 2,400 AND 3,150 m" 30 px; smallest,
   20 px: "Pale: slopes that faced the wind. Black: lee side, 1 in 10 rule. Solid: measured. Striped: model wind. A
   drawing rule, not a forecast." Small eagle wordmark bottom right.

No speed, no height reached, no distance, no pulse.
Second, smaller picture on the board: the Bir Billing print as a poster with an orange line across it, to show the
look where the ground is complicated. Third, small: a pilot's own photo with only a stamp in the corner: the eagle at
120 px with the arrowhead and "WIND FROM E, MEASURED".

**The mark at coin size.** This idea has no mark of its own. At 48 px it is the icon eagle, 34 px across, with one
solid arrowhead 8 px on the box edge the wind came from. It is the weakest coin mark of the three and would be known
by its poster, not by a small mark.

**Colour and type.** Black, off-white and one grey for the ground, with orange kept for the flight line and the eagle
only. Meaning by tone and pattern, never hue: one coarse stripe for model wind, one dot grid for no data. Heavy Inter
Tight throughout. Red only on the SOS chip. It must look like a bold print, not a survey sheet: few large shapes, no
fine texture.

### Idea D: The Carabiner Click

**The sentence.** Garud is the flying app with the carabiner: it clicks shut when you say you have checked yourself,
the day and your kit, steps aside while you fly, and clicks open when you are down.

**Built from.** C14 (Clipped In), repaired. From the safety judge: the gate shuts only on the pilot's own "I have
checked", and one tap reopens it. From the sceptics: no carabiner is drawn in flight at all, because the phone cannot
know that anyone is attached; the mark on shares is given to every saved flight and means only "flown and down", so
nobody holds the button to earn a picture; the check is stamped with its time and reopens by itself; the words
"Clipped in", "Unclipped" and "Inside my limits" are not printed in public; the tour picture is a rack, not a chain of
linked rings, with no state shown and names only by consent; the carabiner is redrawn as a paraglider's own, to move
it away from two existing app icons. From C15: the landing moment, with the camera offered once and a private "Tell
them" send. From C1: the flight line that sits inside the mark. The owner must knowingly accept a second symbol beside
the eagle; the eagle stays the app icon.

**The owned shape.** A paraglider's locking carabiner drawn as one heavy flat stroke, one colour, no fill.

- Grid 10 wide by 15 tall, stroke 1.6, round joins. A straight spine on the left. Top and bottom are short flats with
  rounded corners of radius about 3, so the body is squarer than a climber's offset D. The right side is the gate: a
  separate straight bar leaning in about 6 degrees, parted from the body by two gaps of 0.6 at the hinge (lower right)
  and the nose (upper right), with a small square hook at the nose.
- On the gate sits the twist lock: a solid block 2.4 wide and 3.5 tall, centred on the gate. Spine, hook and lock
  barrel make it flying hardware, not a ring, a padlock or a climbing-shop icon. This is a new drawing and must be
  tested at 48 px before it is believed.
- Two states. OPEN: gate turned 28 degrees inward about the hinge. CLOSED: gate in line.
- What the states mean. On the armed screen: closed = the pilot has said "I have checked", with the time; it is the
  pilot's statement, never Garud's. On shares and in the logbook: closed with the flight's line inside = a flight,
  flown and down, for every saved flight however it was started; open = a day not flown. Nothing counts closed marks
  and there is no streak.
- Inside the closed mark, from about 96 px: the flight's own line (idea A's flight line: a box 2 by 1, time left to
  right, height between that flight's own lowest and highest point).

**In the air.** No carabiner. The idea steps aside, and the flight page is Garud's plain page.

- Before take-off (armed): the carabiner stands open, 62% of the screen width, with three plain lines inside. YOU: the
  existing pilot check, or a one-tap "how do you feel, 1 to 5". DAY: go or no-go against the pilot's own limits,
  marked "forecast". KIT: "yours to check". The button "HOLD: I HAVE CHECKED" (1.2 s) swings the gate shut in about
  180 ms with one mechanical click and a two-beat buzz, and the screen shows "CHECKED 13:31". One tap reopens it; it
  reopens by itself after five minutes without a take-off, or when the pilot disarms. A line under the button says
  "Before you pick up the brakes." "Start now" stays, so the ritual never blocks a launch, and the gate can shut on any
  day. The three lines follow the habit powered pilots are taught (pilot, aircraft, environment), and Garud says so.
- In flight: when recording begins the carabiner leaves the screen. Black. Two fat bars in fixed places: left = climb,
  growing up from a centre tick in lift and down in sink, plus or minus 4 m/s per half; right = estimated height in
  hand on arrival at home, full at 300 m. The right bar is hatched whenever the wind is unmeasured or older than ten
  minutes, or the straight line home crosses ground Garud holds or does not know. Numerals: CLIMB +2.4, ALTITUDE 2,960,
  HOME · EST. +1,250 (rounded to 50 m).
- Landing: the bottom bar reads "Hold to land". On the pilot's own hold the open carabiner returns with the same click
  and buzz. A flight that saved itself shows the open mark silently; the moment plays when the debrief is first opened.

Absent in flight: the carabiner, map, compass, wind wedge, speed dial, thermal dots, pulse tile, tabs, colour washes,
red. Competition pages are untouched.

**After landing.** The open carabiner rises to the top of the screen and three tags drop from it and settle (the one
piece of motion, ground only). YOU: felt before against felt now. THE DAY: the limits fixed at the check against
forecast and measured, in private ("Wind measured E 15 to 20. Your line is 25."). THE FLIGHT: the debrief findings, in
private. Each tag opens the existing debrief section. Nothing is said about how high or how far.

Garud then offers the camera once, for the landing-field photo, and a private "Tell them" send to people the pilot
picks each time (never after a crash alarm or SOS). One more tap gives the landing plate: a full screen of solid Garud
orange with the black closed carabiner holding the flight's line, the site and the two times in heavy black type at
full brightness. It is something to hold up in the landing field and at the tour dinner, not the post.

A day stood down: the open carabiner with "Not today." and the reason, without the limit figure ("Gusts 38 forecast.
Over my line."). The next evening's look-back gives values only and never marks the decision wrong.

**The share.** Chosen each time, nothing automatic.

1. On the pilot's photo: the closed carabiner with the flight's line inside, at about 16% of the photo's width in a
   corner, white or black, beside two heavy lines: the site (optional) and the span, "13:36 to 15:48". No third line.
   No maximum height, distance or pulse.
2. Not flown: the open carabiner, "Not today.", the site and one reason line over the pilot's photo of the sky, for
   the group chat first.
3. Tours, the rack: every pilot's carabiner hanging side by side from one drawn sling (up to eight), all identical,
   the guide's first, place and dates, the operator's name. First names or initials appear only for guests who agree.
   On each guest's copy their own carabiner is orange. Handed over on the last evening.

The click can open every podcast episode and reel.

**With no pulse sensor.** Whole: the mark runs on the pilot's hold, the take-off and landing events, the barometer and
position; the flight page is identical with a strap. The YOU tag is the one-tap feeling before against after. A strap
or broadcasting watch adds, none of it in the air: one line on the check screen ("pulse raised for you: normal before
take-off"), and on the YOU tag "pulse settled 3 min 40 after take-off", compared only with the pilot's own earlier
flights.

**Why (for the owner).** It gives Garud an object, a sound and a ritual that no flying app has and that your podcast,
channel and tours can use from the first fortnight, and it is the only idea built on checking the pilot, not only the
weather.

**Risk (for the owner).** It is a ritual, not a picture: the flight screen does not change at all, the carabiner is a
second symbol beside your eagle with a gear-shop look and not a futuristic one, and two apps outside flying already
use an outline carabiner as their icon.

**Nearest rival, and how it stays clear.** Checked 27 Dec 2026.

- Pre-flight screens with a one-tap start (OutDare, https://apps.apple.com/gb/app/id6768607246; Flyskyhy's "Ready to
  Fly", https://apps.apple.com/gb/app/id516879039; XC Fly, https://apps.apple.com/gb/app/id6778536818), Parafly's
  "Hold to end" and "Landed OK" (https://apps.apple.com/gb/app/id6832191236), closing rings on a fitness watch
  (https://www.apple.com/watch/close-your-rings/). None checks the pilot, and none has a mark for a day stood down.
- Checking the pilot before a flight is taught in powered aviation (the FAA's PAVE list,
  https://www.faa.gov/sites/faa.gov/files/2022-11/PAVE_0.pdf) and scored by apps there (PilotGuard,
  https://apps.apple.com/us/app/pilotguard/id6762247709; Pilot Minima, https://apps.apple.com/us/app/id6756037844).
  So the claim is "no free-flight app", and Garud says where the habit comes from.
- A carabiner is already an app icon outside flying: a camping community app with a cream outline carabiner and an
  orange gate (https://apps.apple.com/gb/app/id6811021145) and a climbing gear tracker with a white carabiner on black
  (https://apps.apple.com/gb/app/id6820446525). Stay clear by the squarer paragliding shape with its lock barrel, one
  colour always, never an outline carabiner on a dark app-icon tile, and a 48 px test beside those two icons, a
  padlock and a paperclip before any board.
- Linked loops in a row belong to protective owners (https://en.wikipedia.org/wiki/Audi,
  https://en.wikipedia.org/wiki/Nairobi_Treaty_on_the_Protection_of_the_Olympic_Symbol), hence the rack.
- The words: "clipped in" is cycling's phrase (a fan show is called "Clipping In",
  https://podcasts.apple.com/ci/podcast/clipping-in/id1692570684; a cancelled US mark CLIPPED IN,
  https://trademark.justia.com/861/86/clipped-86186993.html; a live apparel mark,
  https://trademarks.justia.com/902/18/clipt-90218076.html), and in free flight "not clipped in" names a launch error
  that kills (https://www.aol.com/news/terrifying-footage-shows-man-clinging-162238912.html,
  https://issuu.com/nzhgpa/docs/airfeb_2021_issuu/20). So "Clipped in" is only ever spoken, on the armed screen and
  the podcast; "Unclipped" is never used. Also avoid: "Ready to fly", "Hold to end", "Landed OK", "Landed safely",
  "Close your rings", "the Link", locked, secured, safe.
- No trade-mark register has been searched for carabiner marks. Needed before relying on it. Not legal advice.

**What it stands on, and rough size.** Stands on: armed, take-off and landing states, the 1.2 s hold button, climb, the
glide leg with arrival height, go or no-go, readiness, the saved verdict, the feel card, findings, tour roles, sound
playback, haptics. Missing, all small: the carabiner as a path with one turning segment; the open state and three
lines on the armed card; the hold, its time stamp and its timeout; one click (record a real carabiner and play it as a
sample); a feeling tap before take-off; one home model, with the existing terrain profile run along the line home; the
tags, plate, photo mark and rack in the share renderer; the photo picker (none exists, three to five days); a "Not
today" image. One to two weeks without the tour pieces. The rack can be made from names the guide's phone already
has; nothing new is needed on the live service for the first build. Motion and sound can only be tuned on the owner's
phone.

**Picture in the air (brief).** One phone screen, 412 by 915 pt, portrait, pure black, as seen in hard sun. Moment:
14:21, climbing. There is no carabiner on this screen.

1. Status row, y 0 to 40, with the SOS chip (the only red).
2. Two solid off-white bars, each 40 pt wide and 300 pt tall, at x 126 to 166 and x 246 to 286, y 90 to 390.
   Left bar (climb): a thin outline track with a centre tick at y 240; solid fill from the centre tick upward for 60%
   of the upper half (to y 150). Small label under it: "CLIMB".
   Right bar (home): solid fill for its full height. Small label under it: "HOME · EST.".
3. CLIMB: "+2.4" white Inter Tight ExtraBold 120 sp, centred, baseline y 590; label "CLIMB m/s" above at y 470.
4. Lower row, baseline y 706: left "ALTITUDE" label with "2,960" ExtraBold 56 sp at x 24; right "HOME · EST." label
   with "+1,250" ExtraBold 56 sp right-aligned to x 388.
5. Bottom: outlined pill at y 812 to 876, "HOLD TO LAND".

Inset at half size, one minute before take-off, the armed screen: the open carabiner in off-white, 255 pt wide by
382 pt tall, top edge at y 82, gate swung 28 degrees inward, the lock barrel on the gate; three lines inside in heavy
type: "YOU  4 of 5", "DAY  go · forecast", "KIT  yours to check"; a solid orange button "HOLD: I HAVE CHECKED"; under
it, small, "Before you pick up the brakes." A second small frame of the same screen after the hold: gate shut and
"CHECKED 13:31". Also on the board: the closed and open marks at 48 px in one colour.

**Picture after landing (brief).** Main phone, 412 by 915 pt: the landing plate. The whole screen solid Garud orange,
full brightness.

1. The carabiner: closed, solid black stroke 34 pt thick, 230 by 345 pt, centred on x 206, top edge at y 90, with the
   lock barrel on the gate.
2. Inside it, the flight's line: a heavy black stroke 14 pt thick in a box 150 by 75 pt centred in the opening: the
   same shape as idea A's flight line (a tick at the left at 59% height, two climbs to the top, saw-teeth, one long
   slope down to a second tick at the lower right).
3. Under it, black Inter Tight ExtraBold, centred: "KERIO VALLEY" 44 sp at baseline y 540; "13:36 to 15:48" 64 sp at
   y 630; "14 JAN 2027" 24 sp at y 680.
4. Bottom: two black outline buttons side by side at y 800 to 860: "TAKE THE PHOTO" and "TELL THEM".

No figures of height or distance.
Inset one, at half size, the moment before, on black: the open off-white carabiner small at the top (120 pt wide) and
three off-white tags with black heavy type hanging beneath it in a column: "YOU  Before 3 · Now 4", "THE DAY  Wind
measured E 15 to 20. Your line is 25.", "THE FLIGHT  3 findings".
Inset two, the plain day, at half size: the debrief of the flight that started and saved itself: the open carabiner at
the top, "09:12 to 09:20", the three tags with YOU reading "Now: tap to say", and no "CHECKED" line anywhere.

**What gets posted (brief).** A feed picture, 1080 by 1350 px. Base: the pilot's own photo in the landing field on the
valley floor, wing bunched over one shoulder, the escarpment a low band behind.

1. Top left corner mark: the closed carabiner, white, stroke 22 px, 170 px wide by 255 px tall, lock barrel on the
   gate, with the flight's line inside in white (10 px stroke); soft dark backing.
2. Right of the mark, white Inter Tight ExtraBold with soft dark backing: "KERIO VALLEY" 60 px; "13:36 to 15:48"
   76 px. No third line.
3. Small eagle wordmark bottom right, 40 px.

No height, distance or pulse.
Second picture on the board, the tour rack (1080 by 1350, black): one heavy off-white sling drawn as a shallow curve
across the upper middle; seven identical closed carabiners hanging from it side by side, each 110 px wide, off-white,
not touching; the fourth in orange (this guest's copy); first names in 24 px heavy type under four of them, the
others unnamed; above, "KERIO VALLEY" 72 px; below, "18 TO 29 JAN 2027" 36 px and the operator's name.
Third, small, the not-flown card: the pilot's photo of a hazy sky, the open carabiner in white, "Not today." 76 px,
"Gusts 38 forecast. Over my line." 34 px.

**The mark at coin size.** In a 48 px box, one colour: the carabiner about 31 px wide and 46 px tall, stroke about
4.5 px, gaps about 2 px at hinge and nose, straight spine left, square hook at the nose, the lock barrel about 8 by
11 px on the gate. Closed: gate in line. Open: gate swung in so the nose shows a gap of about 9 px. No line inside at
this size. The climber's version of this mark was the most legible coin mark of all fifteen candidates in a judge's
rough drawing; the squarer version with the lock barrel is new and untested, and the barrel may make it read as a
padlock. Test beside a padlock, a paperclip and the two existing carabiner icons. The gate is never a second colour.

**Colour and type.** In the air: nothing of this idea. On the armed screen and in the debrief: one off-white stroke on
black. In the landing field: solid Garud orange with heavy black type. Because a solid orange block is also a running
app's icon, test the plate beside it, and in a real photo in sun; the fallback is deep navy with the carabiner in
orange. Inter Tight ExtraBold for every word. Red only on the SOS chip.

## 2. How they were chosen

**The lenses.** Eight writers each wrote under one lens (publicity first, new pilot first, competition and
cross-country pilot first, the Garuda identity, the body and judgement, the air, the contrarian, and merges of these),
giving fifteen candidates, C1 to C15. Five judges then scored every candidate from 1 to 10 on one question each:

- Desire: would a stranger stop for it, and would a pilot post it?
- Safe: is it flyable, safe and honest under the six rules of the brief?
- Build: can it be built in the present code by a small team?
- Taste: does it fit what the owner has chosen and refused so far?
- Novelty: how much is new after a prior-art search on 27 Dec 2026?

A selector proposed four ideas from the scores. Three sceptics then attacked the four: "shrug" (will the owner shrug
again, and can the product make the picture?), "rules" (the six rules, checked against the source code) and "prior"
(prior art and names). The lead answered every fatal or serious attack by repairing, withdrawing or rejecting it.

**The score table.** "F" marks a judge who called the candidate fatal as a lead.

| Id | Candidate | Desire | Safe | Build | Taste | Novelty | Total |
|---|---|---|---|---|---|---|---|
| C8 | Wings Open | 6 | 6 | 7 | 6 | 7 | 32 |
| C1 | Look Up | 7 | 7 | 2 | 8 | 7 | 31 |
| C14 | Clipped In | 5 | 6 | 8 | 5 | 7 | 31 |
| C4 | Leave Your Shadow | 5 | 5 | 7 | 6 | 6 | 29 |
| C2 | Your Own Windsock | 5 F | 4 | 8 | 5 | 6 | 28 |
| C15 | In Hand | 4 F | 8 | 9 | 2 F | 5 | 28 |
| C6 | Call the Sky (the plume) | 5 | 4 | 6 | 4 | 7 | 26 |
| C9 | Every Beep A Bird | 3 F | 5 | 10 | 2 F | 6 | 26 |
| C3 | The Wind Stack | 4 F | 5 | 7 | 4 | 5 | 25 |
| C7 | Inside Your Brackets | 4 F | 6 | 6 | 3 F | 6 | 25 |
| C5 | The Home Cone | 3 F | 6 | 8 | 3 F | 4 | 24 |
| C10 | Call It (said, then measured) | 4 F | 4 | 6 | 3 F | 7 | 24 |
| C13 | Wind Shadow | 5 | 3 | 3 | 7 | 6 | 24 |
| C11 | The Mirror Line | 3 | 6 | 5 | 3 F | 5 | 22 |
| C12 | Level-Headed | 3 F | 3 F | 4 | 2 F | 6 | 18 |

**What the selector proposed.** A, Seen From Below (C1 with C8's flight page). B, Lit By The Wind (C13). C, Leave Your
Shadow (C4). D, Clipped In (C14).

**What the sceptics changed.**

1. *The hero picture of A cannot be made as it was drawn (shrug, fatal for the board).* Accepted. The sceptic projected
   a synthetic flight; the lead repeated it on real Kerio ground and got the same answer (figures under idea A). Seen
   from a landing field, what flies towards you rises in the frame, the far part is small, and a ridge run leaves the
   picture. Repair: the photo of the flight over the real hill is no longer A's lead. A now leads with the living
   eagle and the side-on flight line, which is whole for every flight; Look up is a second stage with a 1 km near
   rule, a rule for when it is offered, and a proof before any promise. The picture briefs are written from the real
   projection.
2. *A is empty for cross-country pilots, and has no mark for the photo a pilot wants to post (shrug).* Accepted. The
   side-on flight line with the eagle at its head is restored: it works for a 100 km flight, on any photo in the
   gallery, and as the no-photo card.
3. *The eagle's postures cannot be made as specified, and "wide means lift" came out reversed (rules).* Accepted and
   checked on the icon's real path. Postures are now defined by silhouette (the icon, straight out, arrowhead), with
   two fixed ticks to read them against; the swept and folded shapes are declared as new art.
4. *"Eye and ear agree" is untrue; the whole-screen warning does not exist; "at your feet" contradicts "clear of the
   landing field"; the portrait promises a cut-out that is not in the build; the default tag carries a climb figure;
   the dashed stretch and five ridges are not yet true (rules).* All accepted and repaired in idea A as written above.
5. *B's flight screen is the usual map, only darker (shrug, rules).* Accepted. B now draws no ground in flight and
   says plainly that its picture is on the ground.
6. *B lights 500 square kilometres from one number and prints "measured" on it (shrug, rules).* Accepted. Solid tone
   only within 300 m in height of a measurement, stripes elsewhere at equal weight, the height band on the picture,
   each band by its own estimate.
7. *B's armed screen shows "facing" and "shelter" at the moment of decision, from a model level that is not the one on
   the label; "shelter" sounds safe (rules).* Accepted. The view moved to the site and weather screens, the level is
   named truthfully, the word is "lee side" with a fixed warning line, and launches and landings are covered by a
   plain disc.
8. *B's only public number is the wind flown in, and solid tone needs a 360 (rules).* Accepted. Direction only in
   public, no bar on the poster, stripes and solid at equal weight, no prompt to circle.
9. *B's debrief sentences claim causes (rules).* Accepted. Time near lee ground counts only within 300 m above it; the
   sink pairing and the landing-field claim are gone.
10. *B's sentence is in a rival's manual, its shelter rule is a published index, and "only Garud can make" is false
    (prior, shrug).* Accepted. New sentence and name, the index is named, the false claims are removed, and a
    side-by-side with XCSoar is a gate before any board.
11. *B's poster is the same for everyone and flat at Kerio (shrug).* Accepted in part, and not fully repairable. The
    lead rendered both sites from real ground: Kerio is a grey sheet with one pale band, Bir is a bold print. The
    solid-against-striped pattern is now personal, the frame is tighter, and the board shows both sites. B stays on
    the list as a look that depends on the site, and is ranked last of the three.
12. *C (Leave Your Shadow): the safe version switches the picture off near slopes, the take-off moment cannot be on
    time, the live scale cannot be drawn as specified, height above ground is the phone's weakest number and is
    uncorrected below Android 14, the picture is empty without saved terrain, it is still a height chart, the share is
    the same picture every time, and "Shadow" has owners in aviation (shrug, rules, prior).* Accepted, and the idea
    withdrawn. After every repair the flight page shows "near the ground" for the whole of a new pilot's ridge flight,
    the take-off moment is gone, and the after-landing picture is a height line over ground that two rivals already
    draw (Sidekik, https://apps.apple.com/gb/app/id6738481976; pgpilot, https://apps.apple.com/gb/app/id6759820116).
    With the flight line restored to A, C is no longer a different choice. Its sentence and its replay moment are kept
    as supporting layers.
13. *D ties the public mark to the ritual, so pilots will hold the button to earn the picture (rules); the closed mark
    has two meanings (shrug).* Accepted, taking the rules sceptic's repair: every flight gets the same mark, meaning
    only "flown and down"; the hold changes private things only. The other sceptic's repair (a carabiner only for
    pilots who held) was rejected because it keeps the incentive.
14. *A shut carabiner 408 pt tall all flight says "attached" from one press that may be minutes old (rules); in the
    air it is a frame round two bars (shrug).* Accepted. No carabiner is drawn in flight. The check carries its time
    and reopens by itself. The guide's count is left out of the first build.
15. *"Unclipped" is the sport's word for a fatal error; "Inside my limits" is compliance; "Clipped in" is cycling's
    (shrug, prior).* Accepted. Public words changed; working name changed.
16. *D's outline carabiner collides with two existing icons, and the chain with linked-ring marks (shrug, prior).*
    Accepted in part. The carabiner is redrawn as a paraglider's own and the chain becomes a rack; whether the new
    drawing clears the icons is untested and is a gate. The suggestion to put the eagle on the plate instead was
    rejected for this idea, because then D is only a ritual that any idea can carry (it is offered that way under
    supporting layers).
17. *The tour chain shows who stood down and prints other people's names (rules).* Accepted. No state, names by
    consent.
18. *"Home in hand" is a straight line through whatever is in the way (rules, set).* Accepted for D's plain page:
    hatched when blocked, unknown or stale, rounded to 50 m, always "EST.".
19. *The closing ritual hangs on a hold that most flights never get, and take-off is detected late (rules, set).*
    Accepted as one rule for all ideas: sound, haptics and closing motion only on the pilot's own hold; nothing at
    detected take-off.
20. *The "findings" a share can carry are maxima today (rules, set).* Accepted: no finding line on any share until
    they are rewritten.
21. *Every board shows the best case (rules, set).* Accepted: each board carries the plain day, ground comes from real
    tiles, feature names the phone cannot know are gone, and boards are marked "invented flight".
22. *All four concede the flight screen (shrug, set).* Accepted as a fact to state, not hide: see "Read this first".
23. *These are not four choices (shrug, set).* Accepted: three, with their order of confidence.
24. *Three of four use nothing only Garud has (shrug, set).* Accepted in part. A's armed screen now carries a line
    from the pilot check Garud already has, and every idea has its "Not today." card and a tour form. The lead did not
    copy D's hold ritual onto A and B, because that would erase the choice between them.
25. *Garud's orange is almost Strava's, and the eagle cut into flat plates moves towards Salewa's (prior, set).*
    Accepted: tests and drawing rules are in ideas A and D.
26. *The example flights disagreed (shrug, minor).* Accepted: one flight, matching the board brief.

Minor attacks on the "Look up" name on iPhone, the eagle-on-a-column reading and the plate as an advert are answered
in the idea texts.

## 3. All candidates

Scores are desire, safe, build, taste, novelty, then the total.

- **C1 Look Up.** "Land, lift your phone, and the line you just flew is hanging in the real sky above the hill: every
  other flying app looks down at a map, Garud looks up." 7, 7, 2, 8, 7 = 31. Chosen in part: its line, its fit and its
  viewpoint are in idea A; its photo became a second stage after the projection.
- **C2 Your Own Windsock.** "Garud's windsock does not show the wind, it shows the day against you: hanging means
  there is plenty left, level means the air has reached the limit you set yourself, and on the ground it is the sock
  that says 'Not today'." 5, 4, 8, 5, 6 = 28. Not chosen: its public face is caution, it never shows the flight, a
  hanging sock could comfort a pilot while the wind rises, and the most used Android flying app added a windsock wind
  style this month (https://xctrack.org/Change_Log.html). Its "Not today." card is used by all three ideas.
- **C3 The Wind Stack.** "Every Garud flight is a weather balloon: it measures the wind at each height you climb
  through, shows it beside the forecast, and hands it to the next pilot." 4, 5, 7, 4, 5 = 25. Not chosen: wind by
  height band has been in the leading rival since 2021
  (https://gitlab.com/xcontest-public/xctrack-public/-/issues/1250), it fills only when the pilot circles, and in the
  air it becomes a collecting game. The air report and the raw-wind fix are kept.
- **C4 Leave Your Shadow.** "Garud draws you and your shadow: you leave it at take-off, the gap between you is the air
  you have, and the flight is complete when you meet it again." 5, 5, 7, 6, 6 = 29. Shortlisted by the selector,
  withdrawn after the attacks (section 2, point 12). "The Gap" is also the name of the competition scoring formula
  (https://www.fai.org/sites/default/files/civl/documents/sporting_code_s7_f_-_xc_scoring_2024.pdf) and Shadow is a
  registered aircraft name (https://en.wikipedia.org/wiki/AAI_RQ-7_Shadow).
- **C5 The Home Cone.** "Garud draws the cone above your landing field, and while your dot is inside it you can glide
  home." 3, 6, 8, 3, 4 = 24. Not chosen: a rival shipped its substance in four releases this month
  (https://apps.apple.com/gb/app/id6832191236), it is the family of the ring and dial the owner already called fairly
  good, and it is empty for pilots who leave the hill.
- **C6 Call the Sky (the plume).** "You call the sky before you fly, and Garud draws the sky you called as an outline
  and the sky you found as solid." 5, 4, 6, 4, 7 = 26. Not chosen: the safety repairs remove the verdict that is its
  pull, the flight page is a bar chart known from glider computers
  (https://download.xcsoar.org/releases/7.43/XCSoar-manual.pdf), and the mark is a feather with owners near the name
  (https://niviuk.com/en/p-series-products-by-niviuk-paragliders-light-as-a-feather).
- **C7 Inside Your Brackets.** "You set your own limits on the ground, and Garud draws your flight as one line between
  those brackets, so the black space around the line is the room you have left." 4, 6, 6, 3, 6 = 25. Not chosen: a
  height graph with brackets, a public line about compliance, limits drawn as a budget, and a bare pair of brackets is
  a fitness chain's mark (https://trademarks.justia.com/862/63/solidcore-86263977.html).
- **C8 Wings Open.** "The eagle on Garud's screen is alive: its wings open when the air lifts you, draw in when it
  drops you, and fold when you land." 6, 6, 7, 6, 7 = 32. Chosen: it is the flight page of idea A, with three flying
  postures instead of five and without the barred plate.
- **C9 Every Beep A Bird.** "Wherever your vario beeped, Garud draws a bird, so every bird on the page is a place where
  the air was really rising." 3, 5, 10, 2, 6 = 26. Not chosen: in the air it is the thermal-dot picture with a new
  glyph, a rival took "read by size, without colour" on 24 Dec (https://apps.apple.com/gb/app/id6760786982), and two
  judges read it as a child's drawing.
- **C10 Call It (said, then measured).** "Before you fly you call the day, and Garud shows how close you were: it
  judges your call, not your flight." 4, 4, 6, 3, 7 = 24. Not chosen: a caption and a ritual with nothing to look at,
  and a commitment before take-off that only flying can answer. Its outline-for-said, solid-for-measured rule is kept
  for ground screens.
- **C11 The Mirror Line.** "Above the line is the flight; below it, like a hill reflected in water, is how it was for
  you: still where it was easy, rippled where it was not." 3, 6, 5, 3, 5 = 22. Not chosen: it reads as an audio
  waveform or a stock mountain logo, a rival shipped a live roughness bar this month (https://xccore.uk/features/),
  and its lower half rests on motion data nobody has checked.
- **C12 Level-Headed.** "Garud is a spirit level for the pilot: ten still seconds before take-off, level in the air,
  level again after landing." 3, 3, 4, 2, 6 = 18. Not chosen: the phone cannot measure what the idea is named for, and
  "Level" belongs to a wing brand (https://trademark.justia.com/792/59/level-79259670.html). The ten still seconds,
  with no reading, are worth trying on the January tours.
- **C13 Wind Shadow.** "Garud lights the mountains with the wind you measured instead of the sun: bright where the wind
  strikes, dark where it cannot reach." 5, 3, 3, 7, 6 = 24. Chosen, much repaired, as idea B, and ranked last of the
  three.
- **C14 Clipped In.** "Garud is the flying app with the carabiner: it clicks shut when you commit to a flight, stays
  shut and quiet while you fly, and clicks open when you are down." 5, 6, 8, 5, 7 = 31. Chosen, repaired, as idea D.
- **C15 In Hand.** "Other flying apps show how high and how far; Garud shows what you still have in hand, and ends
  every flight on one mark and one word: Home." 4, 8, 9, 2, 5 = 28. Not chosen: a ball over a bar is nobody's shape
  (a ring and a bar the other way up is a registered mark, https://trademarks.justia.com/799/76/o-79976018.html), the
  share is the same word every time, and "Home." is untrue after landing out. Its landing moment is in idea D.

## 4. Supporting layers and open risks

### Supporting layers

Whichever idea he picks, these parts of the others can sit underneath it. One at a time: the research warns "one
device, not eight".

Rituals and moments

- The two holds and one recorded click (from D): hold to say "I have checked", hold to land. Under A or B they work
  with the eagle on the screen and no carabiner. This is D without its object.
- The landing moment (C15): the camera offered once in the landing field, and a private "Tell them" send. Never after
  a crash alarm or SOS.
- The shadow falling away (C4): in the replay only, where the true take-off time is known.
- Ten still seconds at launch as a pause with no reading (C12), and a small sticker handed over by the guide, to try
  on the January tours.

Words and captions

- "Left my shadow 13:36. Met it again 15:48." (C4) as an optional caption, always in the past tense and never as the
  name of a page or feature.
- "Not today." with the reason and a next-evening look-back (C2, C7, C14) as the day-not-flown card for the group
  chat. Never print the pilot's limit figure in public.
- "Called it." (C6, C10) only as a caption the pilot chooses on the ground.
- "Every flight is a weather balloon" (C3) for the owner's own voice on the podcast.

Pictures for pilots, after landing

- The air report for the site chat (C3): three lines such as "E 15 below 2,800. E 20 above. Climbs to 3,150."
- Felt beside measured (C10, C11), side by side with no sentence comparing them, private.
- Margins in the private debrief (C5, C15), worded as estimates: "Home in reach by Garud's estimate for 104 of 132
  minutes". No season figure, never a score.
- The wind print (idea B) as Garud's way of drawing ground on the site and weather screens, even if B is not picked.

House rules worth adopting anyway

- One rule for closing moments: sound, haptics and motion only on the pilot's own hold; nothing at detected take-off.
- Outline for said or forecast, solid for measured, stripes for model or borrowed: on ground screens only until
  outline digits are tested in sun.
- Shares never headline maximum height, distance, G, pulse or wind speed; nothing is sent automatically.
- Every design is shown with its plain day beside its best day.

Shared building blocks (each built once)

- A photo picker and photo compositing: none exists today; three to five days; every "mark on your own photo" needs it.
- Findings rewritten around timing and margin instead of maxima (today: best climb, pulse peak, longest glide).
- One "home" setting (site landing, else take-off, else one map tap), with the existing terrain profile run along the
  line home and the wind's age shown.
- Keep each circle's raw wind: data/Wind.kt averages estimates under ten minutes apart; about ten lines, and old
  flights can be re-estimated.
- Save ground height with every fix, and the take-off hour's model values with the flight.

### Open risks, to tell the owner

1. Nothing has been drawn properly and nobody outside the team has seen any of it. He judges with his eyes; the boards
   are the first real test. No pilot and no non-pilot has been asked, and no lane saw Instagram.
2. Idea A rests on a drawing. If the four eagle postures read as a mascot, A is dead; the still sheet comes before
   anything else. The lead's rough cut from the icon path shows three clearly different shapes and ugly joints: it
   needs a person.
3. Idea A's photo of the flight over the real hill is unproven and, from real ground at Kerio, modest: a low band of
   hill, a small line above it, and a stroke rising out of the top. Whether pilots will lift a phone after landing is
   untested. Ask three pilots on the January tours, and build one real picture from one of his own tracks and photos.
4. Idea B depends on the site and has the heaviest prior art. It should not get a board until it has been put beside
   XCSoar's default shading on the test phone. Pilots may still read pale as good air.
5. Idea D depends on a new drawing of the carabiner that nobody has seen at 48 px, on a trade-mark search that has
   not been done, and on the owner accepting a second symbol.
6. Colour: Garud's orange is close to a running app's, and the eagle sits near a mountain brand's and an airline's.
   A trade-mark look at the eagle, the carabiner and the names is needed before anything public. Nothing here is
   legal advice.
7. The example flight, the landing spot and the wind are invented; the app holds no landing for Kerio. The lead's
   renders are rough, use an invented 71-minute track, and are kept only in a temporary folder
   (`/tmp/claude-0/s/455334488526/scratchpad/lead/`: `eagle_postures.png`, `lookup_1x.png`, `lookup_2x.png`,
   `launch_1x.png`, `poster_kerio_tight.png`, `poster_90.png`, `poster_bir_200.png`). They should be redone from a
   real flight. The Bir take-off position was taken from general knowledge, not from the app.
8. All build times are guesses by the judges and the lead. Motion, sound and anything with the camera can only be
   tuned on the owner's phone.
9. The working names (Seen From Below, Printed By The Wind, The Carabiner Click) were checked only against the lists
   in the research; no register or store was searched for them.
10. With C withdrawn the list is thinner than the selector's. If B fails its gate, two ideas remain, A and D, and they
    can be combined (the two holds under the eagle) instead of chosen between.
