# How to show the map: research (chat 35, 1 January 2027)

Owner: "I don't like the clarity we get from OpenStreetMap", then "what would be the best way to show the map in
this use case, do some research". Pictures of four options were sent in the chat (not kept in the repo: the
satellite picture is Esri's).

## What Garud does today

Every map is OpenTopoMap picture tiles (256 px) drawn by osmdroid with `isTilesScaledToDpi = true`. On his phone
each map dot is stretched about three times: that is the blur. The style is also a hiking map: many thin lines and
small names, made for paper and for standing still.

## What others do

| App | Map in use | Source |
|---|---|---|
| XCTrack | Two layers drawn on the phone: "terrain" from height data (colours and contours) and "road maps" drawn by the VTM library from mapsforge files downloaded per country. Themes "optimized for flying". Whole UK about 1 to 1.5 GB | xctrack.org/AboutMaps.html; AIR3 manual |
| SeeYou Navigator | Drawn maps in three looks: terrain (default), a high-contrast "outdoor" look, and a light look. Satellite only with signal. The XC Mag reviewer switched from terrain to the light map "which lets you see the screen better" | xcmag.com review; Naviter pages |
| XCSoar, LK8000 | Terrain colour by height with slope shading, few map features on top, labels thinned so they do not cover the screen; LK8000 has an inverted high-contrast mode | XCSoar manual; LK8000 manual |
| Flyskyhy | Choice of satellite, road map or terrain; offline through a paid "Preload" add-on | flyskyhy.com/features.html |
| Gaggle | 3D replay on a satellite map | flygaggle.com |
| Strava, AllTrails | Drawn maps by Mapbox on OpenStreetMap data, with a satellite switch | Strava and AllTrails help pages |
| Komoot | Its own drawn map on OpenStreetMap data, rendered with MapLibre | maplibre.org news, April 2023 |

## What the sources agree on

1. **In the air the map is drawn on the device, from data kept on it.** No flight instrument found uses stretched
   picture tiles as its flying map.
2. **The flying map is plain.** Terrain by colour and shading, water, a few roads and towns, then the app's own
   things on top (airspace, track, thermals, landing fields). Detail is for the ground.
3. **Bright sun decides.** Naviter ships a high-contrast look and a light look for it; a reviewer preferred light.
4. **Satellite is an extra, with signal.** Nobody makes it the flying map. Esri's terms do not allow keeping its
   imagery for offline use outside Esri software (secondary sources; read the terms before using it).
5. **Drawn maps are sharper and far smaller to keep** (several sources; one puts it at about a tenth of pictures).
   They cost more processor work while the map moves; no source gives battery figures.

## Options for Garud

| | What | Sharp | Offline | Work | Cost and terms |
|---|---|---|---|---|---|
| A | Today: OpenTopoMap stretched | No | Small areas only (their server asks for no bulk download) | none | free, credit |
| B | The same tiles drawn finer (one zoom step deeper) | Yes, names small | as A, and four times the tiles for an area | small | as A |
| C1 | Drawn map through **mapsforge files on the present osmdroid map** (osmdroid has a mapsforge module). The way XCTrack works | Yes | Whole countries as one file | medium: the map view and every Garud layer stay | data free (OpenStreetMap); check the terms of the file source (mapsforge server, OpenAndroMaps) |
| C2 | Drawn map through **MapLibre** (as Komoot) with Protomaps or OpenFreeMap data and Mapterhorn terrain | Yes, smoothest | PMTiles files (MapLibre Android reads them since 11.7) | large: every map screen and every layer is written again | library free; confirm each data source's terms |
| D | Satellite as a layer | Yes | No | small | terms to read first |
| E | Paid tiles (MapTiler, Mapbox, Thunderforest) at double size | Yes | By their terms | small | free up to a limit, then money |

## Recommendation

**Two maps for two jobs, both drawn on the phone (C1), with a Garud look of its own.**

- **In flight: a plain, light, high-contrast map.** Terrain by colour and shading (Garud already keeps height data
  for an area), water, main roads, towns and big names only. Cables, airspace, landing fields, thermals and the
  track are Garud's own layers and stay. A dark and a sun version. This is also what the long aim (Garud on its own
  instrument, readable in full sun) asks for.
- **On the ground (planning, debrief, site pages): the detailed look,** with paths, cliffs, lifts and height lines,
  and satellite as a switch when there is signal.
- **B now as a stopgap** if he wants sharper maps in the next build: a few lines of change.

Not tried: mapsforge on osmdroid inside Garud; file sizes for Norway and the Alps; battery use against today.
First step if he says yes: one test build with the flight map on the in-flight page only.

## Sources

- https://xctrack.org/AboutMaps.html
- https://www.fly-air3.com/en/support/air3-xctrack-manual/xctrack-manual/preferences2/
- https://xcmag.com/paraglider-reviews/technology-reviews/naviter-seeyou-navigator-app-review/
- https://naviter.com/oudie-n/
- https://download.xcsoar.org/releases/7.43/XCSoar-manual.pdf
- https://flyskyhy.com/features.html
- https://flygaggle.com/
- https://support.strava.com/hc/en-us/articles/216917717-About-Strava-Maps
- https://support.alltrails.com/hc/en-us/articles/37228180990228-AllTrails-map-types-overlays-and-extras
- https://maplibre.org/news/2023-04-06-komoot-becomes-a-maplibre-silver-sponsor/
- https://maplibre.org/maplibre-native/android/examples/data/PMTiles/
- https://makewithmaplibre.com/basemaps/
- https://www.thunderforest.com/articles/vector-vs-raster-maps/
- https://stadiamaps.com/learn/vector-versus-raster-map-tiles/
- https://wiki.openstreetmap.org/wiki/Esri
