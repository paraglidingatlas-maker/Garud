# Garud

A flight companion for paraglider pilots. It records a flight together with the pilot's
heart rate, so the two can be read side by side afterwards.

This is the first test version for Android phones. The Wear OS watch app and the coaching
layer come later.

## What this version does

- Records a flight in the background: GPS track once a second, climb rate from the phone's
  barometer (from GPS when the phone has none), ground speed.
- Connects to any standard Bluetooth heart rate chest strap and records beats per minute
  and beat-to-beat intervals.
- Shows climb, altitude, speed and pulse while flying.
- Saves each flight to a logbook and opens a debrief: headline numbers, altitude and heart
  rate over the flight, and whole-flight heart rate variability (RMSSD).
- Shares the flight as an IGC track or as a CSV with every recorded value.

## What it does not do yet

- No vario sound, map, airspace or live tracking. Fly with your normal instrument.
- No findings or coaching. This version collects the data those will be built on.
- The IGC file has no security record, so contest servers treat it as unvalidated.
- A flight is held in memory until you land and save. If Android stops the app mid-flight,
  that flight is lost.

## Installing a test build

Every change pushed to `main` is built automatically and published under **Releases**.
Open the newest release on your phone, download the `.apk` file and tap it. Android asks
once for permission to install from your browser.

Test builds are signed with the shared key in `keys/test.keystore`, so each build installs
over the last and keeps your flights. That key is for testing only and must not be used
for a Play Store release.

## Building it yourself

Needs JDK 17 or later, Gradle 8.9 or later and the Android SDK (platform 35).

    gradle testDebugUnitTest assembleDebug

The app file lands in `app/build/outputs/apk/debug/`.

## Layout

- `app/src/main/java/com/paraglidingatlas/garud/record/` records the flight: the
  foreground service, the strap connection, the climb-rate filter.
- `.../data/` stores flights and writes IGC.
- `.../ui/` holds the three screens: home and logbook, live, debrief.
- `app/src/test/` has unit tests for the IGC writer, the strap decoder, the climb-rate
  filter and the variability calculation.
