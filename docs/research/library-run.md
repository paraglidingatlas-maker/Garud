# The owner's 367 flights as a test set (chat 25, 31 Dec 2026)

The private library (`garud-flight-library`, 388 IGC files from a MipFly vario, 2020 to 2026) was run through the
app's own code: import, take-off and landing, thermals, plausibility, the cross-country score, the game engine and
the season story. Nothing from the library is in this repository; this note holds only counts.

## How to run it again

    python3 tools/demo/build_demo.py <library> /somewhere/full1s.zip 1      # full tracks, a fix a second
    GARUD_LIBRARY_ZIP=/somewhere/full1s.zip GARUD_LIBRARY_OUT=/somewhere/run.csv \
      gradle cleanTestDebugUnitTest :app:testDebugUnitTest --tests '*LibraryRunTest*' -i

`LibraryRunTest` is skipped when `GARUD_LIBRARY_ZIP` is not set (so CI skips it). It prints lines starting `LIB`
(awards by date, each season's story, gates) and writes one CSV line per flight. Two outside references were used,
both kept out of the repository: the library's own `flights.json` (Aeromigo's take-off, landing, airtime and route
for every flight) and igc-xc-score 1.8 (npm) with its full XContest rule set, run on all 367 files.

## What was right

- All 367 files read; none crashed. Slowest flight (6 h, 22,000 fixes): 1.6 s for import and score on the build
  machine; the median score takes 30 ms. The engine over all flights: 30 ms.
- Airtime: 477 h against Aeromigo's 478 h. Take-off found in 364 of 367 (the other three are hops under 3 minutes).
  Where the two differ by more than a minute (22 flights), Garud is usually the later and the better one: Aeromigo
  starts the flight when the pilot walks to launch.
- Trophies, as if every flight had been recorded and judged "go": 20 awards, in a believable order (first hour and
  first 100 m thermal on the first flight, 10 h after three weeks, 100 h in April 2022, 250 h in July 2024, 250
  flying days in May 2026). No trophy from a hop: 11 flights earn nothing (too short, or the one below).
- Season story 2020 to 2026: flights, hours and sites per year add up to the logbook; longest and furthest are
  the flights he would name (200 km closed triangle on 6 Feb 2025).
- Thermals: 3,788 found, none with a negative best gain, none longer than 20 minutes. Aeromigo counts 1,998
  "climbs" with more height in total (643 km against 519 km): it counts any climb, Garud only circling, and Garud
  ends a thermal when the circling stops. Different things, not an error.

## What was wrong, and is fixed

1. **Cross-country score: the closed-triangle factors were missing.** XContest gives 1.4 for a flat and 1.6 for an
   FAI triangle whose gap is at most 5% of its perimeter. Wave 4 left these out on purpose and compared with
   igc-xc-score limited to three types. On his flights 95 of 362 are closed triangles: Garud's total was 92.5% of
   the reference, with 94 flights more than 2% low. Fixed (`XcRules` version 3, cached scores are worked out
   again): now 99.8% of the reference, 311 of 362 within 0.5%. The 200 km triangle: Aeromigo 276.86 points,
   Garud 276.87. The debrief shows the factor after the type ("FAI triangle ×1.6").
2. **Fixes in the wrong place.** Five files start with the vario's last known position (four of them thousands of
   km away), which made scores of 4,224 to 6,730 km and wrong take-off places. `FlightImport.withoutJumps` drops a
   short run of fixes that is over 1 km from its neighbours at more than 100 m/s; long pieces are never dropped.
3. **No landing in 277 of 367 files.** The vario stops recording at touch-down, before the minute of standing still
   the landing rule needs. `FlightImport.landedAtEnd` puts the landing at the last fix that was clearly moving
   (the last fix when the file ends in the air) and closes an open thermal.
4. **Slow loggers** (point 1 of the owner's list): the landing rule wanted 20 fixes in the last minute, so a file
   with a fix every 4 s or slower never landed. It now wants the minute covered: 20 fixes, or at least 4 with no
   gap over 15 s and the height within 3 m. Found on the way: on import, a fix every 8 s or slower read as
   standing still and a fix every 6 s or slower as zero climb (no thermals, false landings). Both fixed in
   `FlightImport.derive`. The library thinned to 5 s and to 10 s now gives 474 h and 473 h with a landing in every
   flight. Live recording at a fix a second behaves as before.
5. **Demo flights on a phone that already has them** are read in again once (`DemoLibrary.DATA_REV` 2), so the
   four absurd scores and the missing landings go without the pilot doing anything.

## Known and left

- **Triangle search is not always the best one.** 14 of 362 flights still score more than 2% under the reference
  (worst: 14% on a 3 km triangle, 5% on a 37 km FAI triangle), nearly all small triangles near the FAI or the 5%
  limit. The refiner moves one turnpoint at a time and cannot follow a limit that needs two to move. A finer
  coarse grid (400 points) was tried: three times slower and hardly better. A proper fix is a branch-and-bound
  search as igc-xc-score does; the note "Estimated. XContest decides the official score." stays true meanwhile.
- **A soaring flight judged a ride.** One 15-minute ridge flight that only climbed and top-landed 120 m above
  take-off counts as "RIDE" for the game (the rule against cable cars). It still counts in the logbook. 1 of 367.
- **Top-landings inside a 1 s IGC file are often missed.** The MipFly writes whole metres, which makes the worked-out
  climb jump, so "standing still" fails. The same flights at 5 s show the stops. Only imports; a phone's barometer
  does not do this.
- igc-xc-score's free-flight figure was lower than Garud's and Aeromigo's on about a dozen files (Garud 9.81 km,
  Aeromigo 9.81, igc-xc-score 9.05 on one); a brute-force check agreed with Garud.
