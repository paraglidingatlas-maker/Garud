# The reach map: pictures for the owner (chat 35, 1 January 2027)

The idea: the flight map lights only the ground the pilot can reach now; the rest is veiled. Pictures only, nothing
is in the app. The owner found the first version (black, fat lime edge) "too loud", asked for a calmer one, then
for alternatives: "Night", "Paper" and "Height bands" were sent on one sheet, beside the calm one.

How the pictures are made (run in a scratch folder; the pictures are not kept here):

1. `python3 reach.py`: fetches terrarium height tiles (zoom 12) around Interlaken and works out the height to spare
   on every glide line from the pilot (7.842 E, 46.7155 N, 2180 m; glide 8, trim 38 km/h, wind 14 km/h from 290;
   a line stops where it comes within 30 m of the ground). Writes `sp.npy` and `reach.json`.
2. `python3 over.py`: turns it into see-through overlays (`o_night.png`, `o_paper.png`, `o_bands.png`): a veil
   outside 100 m to spare, a glow or bands inside, a fine line on the edge.
3. `node shot.js night|paper|bands`: draws a phone screen (412 x 892 at three times) with MapLibre in the pre-installed
   Chromium: OpenFreeMap's liberty style repainted, hill shading from the same height tiles, the overlay, and
   Garud-style cards in Inter Tight from the app's fonts. Writes `v_<name>.png`.

The calm version is "bands" without the bands: in `over.py`, `make("o_calm", (14,17,21,165), (236,244,214))`.
The flight figures on the cards are invented. The reach area is real for that spot, height and wind.
