# Garud

A flight companion for paraglider pilots. It records a flight together with the pilot's
heart rate, so the two can be read side by side afterwards.

This is a test version for Android phones, not yet on the Play Store. It has been checked by
automatic tests and on the owner's past flights, but not yet flown. Do not rely on it in the air:
fly with your normal instrument.

## What this version does

- Records a flight in the background with vario sound, thermal, glide and map pages, wind from
  circling, tasks, airspace warnings, live tracking and an SOS card.
- Connects to a standard Bluetooth heart rate chest strap, or reads sleep and resting pulse from
  a watch or ring through Health Connect.
- Before the flight: a readiness check, a currency check and a go or no-go with its reasons.
- After the flight: a debrief with findings, a stress map, a cross-country score and a logbook.
  Imports IGC files from other instruments.
- Optional account with cloud backup (EU). Works fully without one.
- English, German, French, Italian, Spanish and Norwegian.

## What it does not do yet

- The IGC file has no security record, so contest servers treat it as unvalidated.
- No iPhone app and no watch app.
- Where it stands and what comes next: `docs/STRATEGY_REVIEW.md`.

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

- `app/` is the Android app (`record/` records the flight, `data/` holds the logic and files,
  `ui/` the screens). `shared/` holds the maths and file code that does not depend on Android.
- `web/` holds the live viewer, the shared flight page and the account page.
- `backend/supabase/` holds the service's database and functions.
- `docs/PROJECT_BRIEF.md` is the full record of the project.
