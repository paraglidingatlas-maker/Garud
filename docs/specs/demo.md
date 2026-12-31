# Demo flights: the owner's own logbook in every build

Owner, 31 Dec 2026: "from now on all builds will come with demo data and you can use my user as the first one".
His answers: publish his real flights (yes), name shown **Aninder Singh**, places to hide: none, which flights: all,
wing: blank, licence **IPPI 5**, invented pulse only on the demo flights and marked so, how it opens: "you decide".
Built in chat 24 (31 Dec 2026).

## What a pilot sees

- From the first start the logbook holds **367 real flights, 2020 to 2026, about 476 hours**, each marked **Sample**.
  They are added in the background (newest first) in a few seconds; the logbook fills while it is open.
- A demo flight opens like any other: map, thermals, cross-country score, stress map. Under its summary:
  "Demo flight: a real flight by Aninder Singh (IPPI 5). The heart rate is invented…".
- The logbook says whose they are and has the chip "Samples shown / hidden", as before.
- Settings, Demo: **Remove demo flights** / **Add demo flights**, with what they are and their size (about 40 MB on
  the phone). Removed, they never come back by themselves.
- The welcome card no longer has "Add sample flights"; it says the demo flights are already there.

## Rules (decided here)

1. **Still "Sample", never counted.** Demo flights keep ids starting `demo-`, so every rule for samples holds with
   no new code: no trophies, currency, gear hours, passport, licence logbook, XC season or stress comparison; the
   monthly stats show them only while the pilot has no flight of their own; never copied to the cloud; left out
   of a backup unless "include samples" is ticked.
2. **They replace the three invented flights.** `DemoFlights.addSamples` is gone. On a phone updated from an older
   build, the old sample flights (and simulated flights saved in demo mode) are removed once, when the library is
   first added. The simulated flight ("Try a simulated flight", demo mode) is unchanged and still saves a sample.
3. **Real track, invented pulse.** `DemoPulse` makes a pulse from the flight itself (high at take-off, up in
   thermals and strong sink, up before landing), the same every time for the same flight. No invented motion,
   collapses or beat intervals: the manoeuvre screen is empty on a demo flight. `DemoMotion` is kept for tests only.
4. **Wing blank, pilot named.** No wing on any demo flight. A demo flight put on the web carries "Aninder Singh",
   not the phone owner's name, and says it is a sample, as before.
5. **No IGC file to share or upload.** A thinned track is not the signed original, so a demo flight keeps no
   `flight.igc`: "Share IGC" and the XContest upload do nothing for it. The CSV export works.
6. **Never in the air.** The adding stops when a recording is armed or running and goes on the next time the app
   opens. It is safe to close the app half way: only whole flights are in the logbook, and a second run adds the rest.

## How it is made

- **Source:** the private repository `paraglidingatlas-maker/garud-flight-library` (388 IGC files from a MipFly
  vario). Nothing from it is in this repository except the asset below.
- **Tool:** `python3 tools/demo/build_demo.py <library folder> app/src/main/assets/demo/flights.zip`. Per file:
  fixes without a position are dropped; the recording is trimmed to its moving part with one minute before and two
  after (nine files ran 19 to 24 hours with the vario left on); one fix every **3 seconds**; header reduced to
  date, pilot name and logger; the security record dropped. 21 files hold no flight (the vario never moved) and
  are left out: **367 of 388** remain, 486 h of recording against his own count of about 500 h.
- **Why 3 seconds:** when this was built the landing rule wanted 20 fixes in the last minute, so 4 seconds or more
  never landed (fixed in chat 25, `docs/research/library-run.md`; 3 s is kept for the thermals). At 3 s
  the thermal count matches the full 1 s tracks (684 against 685 on a sixth of the library); the height gained in
  thermals reads about 12 % lower. Asset: 6.4 MB in the app (the plan said about 10).
- **Asset format:** thinned IGC in one zip, not ready-made flight folders: the phone works out speed, climb,
  events and wind with its own code (`FlightImport.prepare`), so the demo always matches the app's current rules.
- **On the phone:** `data/DemoLibrary.kt`. `ensure` from `MainActivity`; state in the preferences file
  `demo_library` (new, started, done, removed). Each flight is written through a temporary folder and renamed.
  Measured on the build machine: 3.5 s to add all 367, 36 MB of files, first logbook read 1.2 s, then 7 ms.
  A phone is a few times slower. `meta.json` has `demo: true`, `source: import`, `sourceName: demo-library`
  (`DemoLibrary.isLibrary`).
- **Texts:** seven new ones, in English and the five language files (written by Claude, not read by a native pilot).
- **Tests:** `DemoLibraryTest` reads the real asset: every file becomes a flight with a pulse, take-off found in
  all but 5, 380 to 500 logbook hours, a second run changes nothing, stopping half way leaves whole flights.

## Known limits

- About 220 demo flights have no landing event: the vario stopped recording at touch-down, so there is no minute
  of standing still. Their airtime is the whole trimmed recording, which is right to within a minute or two.
- Site names come from the nearest Atlas take-off or saved place; flights around Oslo and other places not in the
  Atlas show no site.
- An imported IGC from any logger that writes a fix every 4 seconds or slower never gets a landing event either. **Fixed in chat 25**, with a landing for files that stop at touch-down; a phone that has the demo flights reads them in again once.
  That is the import's rule, not the demo's; worth fixing in the event detector (count time covered, not fixes).

## For the owner to check on the phone

1. Install the build over the old one, open Garud, open the logbook: flights appear within some seconds, newest
   (November 2026, Mexico) first, each marked Sample. Totals at the top: about 367 flights, about 476 h.
2. Open one of the long Bir flights: map, thermals, the line "Demo flight: a real flight by Aninder Singh (IPPI 5)".
3. Settings, Demo: "Remove demo flights", then "Add demo flights" (the button counts up).
4. Anything he would rather not show (a place, a day): say which, the tool leaves it out.
