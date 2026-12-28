# How to build one idea board (Garud big ideas canvas)

One board shows ONE big idea to the owner so that he can pick. He is not a developer. He has already
said of well-made mockups: "fairly good, but missing a whole new edge". A board that looks like a tidy
instrument panel fails. The board must make him feel the idea in five seconds.

His taste, in his words and picks: Strava, the Suunto / Sports Tracker interface, the Orca sailing display,
a Bento-style home (rounded tiles, heavy Inter Tight, solid orange); "sci-fi and futuristic, not AI-looking";
"pure eye candy for adventure sports". He rejected thin type and anything that looks like a stock dashboard.

## What the board contains (fixed)

Root: one `<div>` of exactly **1600 x 1500 px**, background `#0B0B0D`, text white, padding 44px,
font-family 'Inter Tight' (weights 600 to 900 only; nothing thin). Inside, top to bottom:

1. **Header.** A small label (the idea letter, for example "IDEA A"), the idea name as `<h1>` (about 46px,
   weight 800) and the one sentence (about 21px, colour `#C7C7CC`, max two lines). At the far right of the
   header, small: "invented flight · Kerio Valley, 14 Jan 2027".
2. **Three moments side by side** (the main row, about 900 px tall), each in its own container with these
   exact ids, each with a small uppercase label above it and a caption of at most two short lines below it
   (plain words, 15px, `#A1A1A6`):
   - `id="m-air"`   label "In the air"        : a phone screen, 360 x 780 px, radius 36px, in flight.
   - `id="m-after"` label "After landing"     : a phone screen, 360 x 780 px, radius 36px.
   - `id="m-share"` label "What gets posted"  : the posted picture, 4:5 (432 x 540 px, or larger up to
     520 x 650 if the idea's strength is the posted picture) or story 9:16 (360 x 640 px), as a pilot would
     post it. If the idea's share sits on the pilot's own photo, use a photo.
   If the idea leaves the flight screen plain on purpose, draw it plain and honest and say so in its caption
   in one line; do not dress it up. Then make the after-landing and posted pictures carry the board.
3. **The mark at coin size**, `id="m-mark"`, beside or under the share picture: the idea's owned shape drawn
   at 48 px and at 24 px in one colour (white on black), and once on a rounded app-icon tile (96 px).
   If it is not recognisable at 48 px, say so in its caption; do not cheat the test by drawing it larger.
4. **A lower row**, `id="m-more"`, label "Also", about 380 px tall: three or four small pictures the idea's
   record asks for (each with a label of two to four words and nothing else): always the **plain day**
   (the eight-minute flight, 09:12 to 09:20, no full circle), plus the idea's other states (for example the
   armed screen, the day not flown, a second site, the tour version). Small phones here are 170 x 368 px,
   radius 18px; small posts 200 x 250 px.

The ids matter: the pictures for the owner's short page are cut out by id. Each `m-*` container must hold
its label, its picture and its caption, with its own dark background (so a cut-out looks finished).

**One example flight, the same on every board and in every moment** (invented, on real ground):
Kerio Valley, Kenya; take-off "Kerio View, Iten" at 2,340 m; 14 January 2027; take-off 13:36, landed 15:48,
2 h 12 in the air; landing on the valley floor at about 1,180 m, about 5.6 km east of take-off. The moment
shown in the air is 14:21: climbing 2.4 m/s at 2,960 m, airtime 0:45. Wind measured from the east, E 15 km/h.
Flight shape side-on (time left to right): starts at 59% of the height, nearly level for the first 8%,
climbs to 95%, dips to 77%, climbs to the top at 36% of the width, then five smaller saw-teeth between 67%
and 95% as far as 83% of the width, then one long descent to the bottom right. The plain day: 09:12 to 09:20,
8 min, one straight slope down.

**Garud's eagle** (the app icon, an eagle seen from below, wings forward; use this path, never a redrawn
guess, wherever the icon eagle appears). In a 108 x 108 box; the eagle spans x 23 to 85, y 30 to 69:

`M54,30 C55.6,32.5 56.6,35.5 56.8,39 C60,40.5 63,41 67,40 C73,38.5 79,36 85,32 C83,38 79,43.5 73,47.5 C68,51 62,53.5 58.5,57 L62,67 L58,65 L54,69 L50,65 L46,67 L49.5,57 C46,53.5 40,51 35,47.5 C29,43.5 25,38 23,32 C29,36 35,38.5 41,40 C45,41 48,40.5 51.2,39 C51.4,35.5 52.4,32.5 54,30 Z`

Use `viewBox="20 27 68 45"` to frame it tightly. Garud orange in the app is `#FF6A10`. The app icon tile is
deep navy `#0A1428` with the orange eagle.

## Rules for what is drawn

- **In the air**: black ground, the owned shape large, two or three numerals at most (heavy, at least 64px
  for the main one), nothing that needs reading. Read by position, size and shape before colour. No
  decorative detail, no fake status bar, no thin strokes (3px minimum), no soft gradients as information.
- **After landing and the share**: this is where the spectacle goes. Make it eye candy for adventure sport:
  bold, confident, colourful where it helps, never timid. Not "AI-looking": no gradient-wash backgrounds,
  no glass cards with left borders, no emoji, no stock dashboard look.
- **Honest**: draw only what the phone can know (see docs/research/edge/SUMMARY.md section 4). No smooth wind
  fields, no thermals ahead, no 3D terrain, no video. Say "pulse", never "stress" or "fear".
- **Whole with no pulse sensor**: the main version of every moment has NO pulse data. If a strap adds
  something, show it as one small secondary note, not in the hero.
- **Never**: red (reserved for SOS), anything that brags about maximum height, G or peak pulse, counters
  that grow with hours or distance, another company's look, name or logo, the Garuda deity or myth art.
- **Garud's present colours** (may be kept or challenged if your idea brief says so): deep navy `#0A1428`,
  orange `#FF6A10`. Heavy type. If the idea has its own colour rule, follow the idea brief.
- Text contrast: at least 4.5:1 (3:1 for text of 24px and above). Colours that must be told apart also
  differ in lightness.

## Format rules (the canvas is strict, and it fails silently)

Write ONE fragment file `src/<Name>.html`:

```html
<helmet>
<link href="https://fonts.googleapis.com/css2?family=Inter+Tight:wght@600;700;800;900&amp;display=swap" rel="stylesheet">
<style>
body{margin:0}
.photo-legs{background-image:url(@@photo:legs@@);background-size:cover;background-position:center}
</style>
</helmet>
<div style="width: 1600px; height: 1500px; box-sizing: border-box; padding: 44px; background: #0B0B0D; color: #FFFFFF; font-family: 'Inter Tight', sans-serif; ...">
  ...
</div>
```

- Static markup only: HTML with inline `style="..."` and inline `<svg>`. No `<script>`, no `<iframe>`.
- **Never write double curly braces** anywhere (they are template holes on the canvas).
- **Close every element explicitly**: `<path d="..."></path>`, `<circle ...></circle>`, `<stop ...></stop>`.
  No self-closing `/>` (only `<img>`, `<br>`, `<link>` stay unclosed). Quote every attribute.
- Fonts: Google Fonts `css2` links in `<helmet>` only (write `&amp;` between parameters). One extra display
  or numeral family is allowed if the idea needs it; it must have heavy weights.
- `<helmet><style>` is for `body{margin:0}`, a few helper classes, and any `url(...)`. Never put `url(...)`
  in an inline style. Everything else goes inline.
- Lay out siblings with flex or grid and `gap`. Give SVGs a `viewBox`, `role="img"` and an `aria-label`
  (or `aria-hidden="true"` if decorative). SVG ids must be unique in the file: prefix them with your board
  name. Gradients, `clipPath`, `mask`, blur filters, `mix-blend-mode` and `backdrop-filter` all work.
- No data: URIs, no remote images. Photos: three are available, by token.
  `<img src="@@photo:legs@@" alt="...">` or a helmet class with `url(@@photo:legs@@)`.
  - `legs`   1080x1350: the pilot's own view in flight, knees and boots in the harness, high above a golden
    escarpment and a dry river on the valley floor, late afternoon. Warm ochre and gold; sky in the top 15%.
  - `wing`   1080x1350: a white and teal paraglider above a long escarpment, big blue sky with small clouds
    in the top 40%, seen from another glider.
  - `launch` 1080x1920: a pilot from behind on a grassy take-off at sunrise, white wing laid out on the
    grass, misty valley and river below; calm pale sky fills the top 40%.
  - `field`  1080x1350: a smiling pilot (helmet, sunglasses) standing in a dry grassy landing field on the
    valley floor, bunched white and teal wing over one shoulder; the pilot fills the left third from the
    middle down. Behind, the escarpment is a low red-brown band right across the picture between 39% and
    45% of the height; pale blue sky with a few small clouds fills the top 39%.
  Look at them before you use them: docs/design/big-ideas/photos/<name>.jpg

## Build, look, fix (do this several times)

From docs/design/big-ideas :

```
python3 tools/wrap.py <Name> 1600 1500 "<Board title>"      # checks the format, writes project/ and preview/
node tools/shoot.js <Name> 1600 1500 1                       # whole board  -> shots/<Name>.png
node tools/shoot.js <Name> 1600 1500 2 '#m-air' <Name>-air   # one moment at double size -> shots/<Name>-air.png
```

Open the pictures with the Read tool and judge them as a hard art director would: is anything cut off,
overlapping, faint, cramped, or simply dull? Is the in-air screen readable in under a second? Does the mark
survive at 48 px (shoot `#m-mark` at scale 4 and look)? Does the share picture look like something a pilot
would post and a stranger would stop for? Fix and shoot again. At least three rounds. The page content
size printed by shoot.js must not exceed 1600x1500.

Only write `src/<Name>.html` (the tools write `project/<Name>.dc.html`, `preview/<Name>.html` and
`shots/<Name>*.png`). Do not touch other boards' files, the tools, or anything in the repository. Do not
publish anything and do not call artifact, Canva or vidIQ tools.
