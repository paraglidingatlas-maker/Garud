# Big ideas: boards and the owner's short page (chat 16, 27 to 28 Dec 2026)

The owner said the chat-14 mockups were "fairly good" but "missing a whole new edge". Chat 15 did the research
(`docs/research/edge/`). Chat 16 turned it into three big ideas (record: `docs/research/edge/15-ideas.md`) and drew
one board per idea. **He has not picked yet.**

- **Short page he picks from:** https://claude.ai/artifact/NyC5ZSQejVhoJxoD2zg7GQ (slug
  `b1e863f2-3727-49d5-bb11-b36489f4c39d`; a plain page published from the files in `page/`).
- **Canvas with the three boards:** https://claude.ai/artifact/UoTBsA3jJe7FYVQe8FPPYx (slug
  `e1231883-260e-4309-9992-a73b25f928c5`, a Design canvas; files `project/canvas.json`, `project/Main.dc.html`
  = idea A, `project/IdeaB.dc.html`, `project/IdeaD.dc.html`). Link to one board: `<url>#artboard-<file>`.
  Both are the owner's and private. Read the live files first (`list_files`): he may have edited the canvas by hand.

## The three ideas (letters kept from the concept round; there is no C)

- **A, Seen From Below.** The icon's eagle is the flight instrument (four postures: folded, drawn, level, open, driven by
  climb averaged over 3 s) and it draws the flown line, side-on, on the pilot's own photo. The only idea that changes
  the flight screen. "Look up" (the line placed over the real hill in a photo) is an unproven second stage.
- **B, Printed By The Wind.** After landing the ground is printed in three flat tones by the measured wind (facing,
  lee side, neither; stripes where only the model wind is known). Striking at Bir, plain at Kerio. Flight screen plain.
- **D, The Carabiner Click.** A ritual: hold "I have checked" (you, day, kit) and a carabiner clicks shut; on landing
  it opens; a landing plate, a mark on the pilot's photo and a tour rack. Flight screen plain.
- Order of confidence from the concept round: A, then D, then B. D's holds and click can sit under A without the carabiner.

## How the boards are made

`BOARD_BRIEF.md` is the instruction sheet the builders followed (board 1600 x 1500, ids `m-air`, `m-after`, `m-share`,
`m-mark`, `m-more`, the example flight, the real eagle path, the canvas's strict format rules). The work folder was a
scratch folder with this layout; to work on a board again, copy this folder to a scratch folder and run from there
(the tools write `project/`, `preview/` and `shots/` beside `src/`):

```
python3 tools/wrap.py IdeaB 1600 1500 "Idea B: Printed By The Wind"   # checks format, writes project/ and preview/
node tools/shoot.js IdeaB 1600 1500 1                                  # shots/IdeaB.png (Playwright is pre-installed)
node tools/shoot.js IdeaB 1600 1500 2 '#m-share' IdeaB-share           # one moment at double size
```

- `src/IdeaA.html`, `src/IdeaB.html`, `src/IdeaD.html` are the sources (idea A is wrapped as `Main` for the canvas,
  because the first artboard must be `Main.dc.html`: copy `src/IdeaA.html` to `src/Main.html` before wrapping).
- `photos/photos.json` maps each `@@photo:key@@` to a local file (preview) and an uploaded canvas asset (`/_blob/...`,
  uploaded with `upload_asset` to the canvas slug). The four photographs are stand-ins made with Canva (never vidIQ);
  in the app they would be the pilot's own. The nine `print_*.png` are idea B's prints.
- Idea B's prints come from real elevation tiles (terrarium PNG tiles, zoom 12, the tile indices are in
  `tools/print_b.py`; the tiles themselves are not kept here, fetch them again into `lead/tiles` and `lead/tiles_bir`
  beside the work folder). `tools/print_b.py` renders the prints, `tools/build_b.py` builds `src/IdeaB.html`
  (`--kerio-first` swaps the poster order), `tools/lead/` holds the concept lead's rough proofs (eagle postures cut
  from the icon path, the Kerio projection for "Look up", the first print).
- Send boards with `publish_files` (slug above, `base_version` from `list_files`, mode `patch`, paths `project/<file>`),
  one publish at a time, then look at the result on the canvas.
- The short page: `page/index.html` plus nine pictures cut from the boards by id at double size (`tools/shoot.js`),
  published with `publish_files` to the page's slug.

## Known weak points (from the builders, critics and finishers)

- A: the FOLDED and DRAWN eagles want a proper illustrator; OPEN has two slots per wingtip, not the record's three;
  the mark is untested beside other bird marks and a real Strava sticker; "Look up" is drawn by eye, not projected.
- B: poster order puts Bir (second site) first; hollow "near lee-side ground" stretches are placed by eye; the novelty
  gate (XCSoar's wind shading beside this print) has not been done.
- D: at 48 px the open carabiner is nearer a letter C; untested beside the two real carabiner app icons; the names on
  the tour rack and some tag texts are invented.
- All: every flight is invented, on real ground; nothing has been shown to a pilot.
