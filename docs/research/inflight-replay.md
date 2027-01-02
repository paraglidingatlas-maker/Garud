# The owner's flights replayed through the in-flight logic (chat 41, 2 Jan 2027)

The private library (`garud-flight-library`) was fed, a fix a second, through what runs live in the air: the event
detector (take-off, landing, thermals), the wind estimate, the armed recording, the thermal marks, the glide numbers,
the page switch and the call-outs. Each was measured against what the whole track shows afterwards. 347 flights with
a fix a second, 470 hours. Nothing from the library is in this repository; this note holds only counts.

## How to run it again

    python3 tools/demo/build_demo.py <library> /somewhere/full1s.zip 1
    GARUD_LIBRARY_ZIP=/somewhere/full1s.zip gradle cleanTestDebugUnitTest :app:testDebugUnitTest --tests '*InFlightReplayTest*' -i

`InFlightReplayTest` is skipped when `GARUD_LIBRARY_ZIP` is not set. It prints lines starting `RPL`; one line per
flight goes to `GARUD_REPLAY_OUT` when set. The reference is the test's own reading of the finished track (circling:
240 degrees of turn in the 30 s around a fix; a thermal: such circling for 30 s with 30 m gained; the wind: the
drift of whole circles; landing: the first minute within 20 m and 6 m of height). About a minute for the library.

## What was wrong, and is fixed

1. **Thermal marks moved with the wind, away from the next climb.** Of 1,122 marks made in a wind over 2 m/s, a
   later climb began within 300 m of the mark left in place for 127, moved half as far for 37, moved all the way
   (as the app did) for 13. The next thermal comes off the same ground. Marks now stay where they were circled
   (`ThermalSpots.at`).
2. **The wind was "measured" every second, not once a circle.** After a circle was fitted only the fixes before it
   were dropped, so the next fix closed a new circle: 214,000 estimates where 17,000 circles were flown, each
   halving the weight of the one before, so the average over circles was no average, and the wind log of a flight
   had a line a second. Fixed in `WindEstimator` (all the circle's fixes are dropped). Against the drift of whole
   circles the estimate is now off by 1.5 m/s at the median (was 1.8) and 21 degrees (was 25).
3. **A thermal ended late, or only when the glider sank.** "Still turning" added up every fix's change of track
   whichever way, so the wobble of a straight track passed for turning. The end was told 30 s late at the median and
   168 s late for one in ten, and the height of the glide after it was counted into the thermal (281 m too much for
   one in ten). Now the net turn of each 10 s half counts (60 degrees or more is turning): 20 s and 67 s, 103 m.
   The price: 82 of 2,258 thermals are found in two pieces (was 52).
4. **A glider held near still by the wind "circled".** From one fix to the next its track swings at random, which
   added up to 300 degrees. The detector now takes its own heading over the last 3 s of positions, and only once
   the glider has moved 6 m in them. Thermals said where the track never turned 270 degrees: 130 of 4,444.
5. **Take-off from a position that wanders.** Speed over 15 km/h for 10 s now also needs 25 m covered in them.
   Seven files still take off minutes early (the logger's position drifts steadily while it settles); a phone's
   own speed reading does not do this.

## What was right

- Take-off: found in every flight; placed 8 s late at the median and told 18 s after it (the rule waits 10 s).
- No landing found in the air in 470 hours; an armed recording never stopped before the landing and never dropped
  a real flight as a ride. The one "flight" it dropped twice was 47 minutes on the ground.
- Thermals: 4 of 2,258 missed, none of the 1,238 with 100 m or more. Told 20 s after the circling began, 24 m up.
- Call-outs (voice every 5 minutes, wind on): 14 lines an hour, never more than 2 in a minute.

## Known and left

- **Landing, live:** of 134 files that go on for a minute after the landing, the live rule found it in 71. The rest
  fail on "speed": a standing logger's position wanders by a metre or two a second, which the test reads as
  walking. A phone gives its own speed, so this says little about the phone; it needs a real landing (owner step C).
  A rule "a minute in one place is a landing" was tried and taken out again: a glider parked over a ridge does the
  same, and a wait of five minutes found nothing more in these files.
- **Glide:** the height guessed for a point 4 minutes ahead is off by 55 m for each km at the median, and errs low
  (35 m/km): he lost 83 m/km at the median, the guess says 111. Planning with the wing's trim sink alone, or without
  the wind, is as good to within 6 m/km: the air ahead decides, not the sum. Left as it is, on the safe side.
- **Thermal told 20 s in:** the rule wants 300 degrees of turn, nearly a full circle. Quicker would mean more false
  starts; not changed.
- **The page switch:** 18 switches an hour at the median, 51 in the busiest flight. Four in ten live "thermals"
  gain under 30 m. Whether that is too restless is for the phone to say.
- **Not in the files:** the crash alert (needs the accelerometer), terrain and cable warnings (need saved ground
  data for each place), the vario's speed and sound, GPS, battery, Android.
