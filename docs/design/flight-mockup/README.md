# Flight screen design mockups (chat 14, 25 to 27 Dec 2026)

Live canvas: https://claude.ai/artifact/PU8TUe8ZSifwiyA7YBqwNv (owner's, private). These files are copies of its
boards, kept here so a later chat can change them and send them back with `publish_files` (slug
`b5f2ba3f-d3bb-4c16-b207-42b667d0d10f`, paths `project/<file>`). Read the canvas's live files first: the owner may have
edited it by hand.

Boards, top to bottom:
1. `Main.dc.html` - speed dial on the Glide page (today's Glide page beside the proposed one), from the owner's
   "Speed Tile Proto" (https://claude.ai/artifact/7oWyMKTbaRucpuLRtcb7uL). Dial component: `Dial.dc.html`.
2. `CompassMain.dc.html` - wind and direction ring (idea from Orca's sailing display): track-up compass, wind marker,
   T (take-off) and G (goal) markers, vario in the centre with the disc filled in lift / strong sink. Ring component:
   `Compass.dc.html`. Shown on a custom page above the speed dial.
3. `Palettes.dc.html` - six "eye candy" looks: Golden hour, Aurora, Lava, Stratos, Canopy, Dune (gradient tiles,
   glowing disc, two-colour speed blocks). Palette table lives in both `Compass.dc.html` and `Dial.dc.html` (`P`).
4. `SportStyle.dc.html` - sport-watch style (inspired by Suunto / Sports Tracker, not copied): black, condensed
   numbers, hairline data grid, five climb zones like heart-rate zones; thermal, glide (heading tape) and an
   after-flight summary with the track coloured by climb zone and time in each zone.
