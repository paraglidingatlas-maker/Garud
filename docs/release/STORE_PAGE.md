# Google Play store page (draft)

Draft of 1 January 2027, for build 0.1.130. Text is in English; the five other languages can follow once this is
settled. Everything here can be pasted into Play Console when the developer account exists. Nothing is submitted.

## Name and lines

- **App name (30 characters at most):** Garud: Paragliding Flight App (29)
- **Short description (80 at most):** Vario, maps, airspace and a logbook that shows how you fly. Free. (65)
- **Category:** Sports. **Tags:** paragliding, flight instrument, vario, logbook.
- **Contact email:** [to fill in]. **Privacy policy link:** [to fill in, the published page].

## Full description (4,000 characters at most)

Garud is a free flight instrument for paraglider pilots. One app before, during and after the flight.

BEFORE YOU FLY
• Should I fly today? Weather for your site, a go or no-go check against your own limits, and a readiness check.
• Site guide with take-offs, landing fields, hazards and local rules.
• Airspace for the area, saved on the phone for flying without signal.

IN THE AIR
• Vario with three sounds, climb, height, speed, glide and wind.
• A simple screen for new pilots. Pages you build yourself when you want more.
• Map with your track, airspace, the last thermals drifting with the wind, and thermal hotspots.
• Landing fields in reach, with the height you would arrive with.
• Airspace and terrain warnings, spoken and shown.
• Tasks with turnpoints, start gates and final glide. Reads XCTrack task codes and SeeYou waypoints.
• Live cross-country score, FAI triangle sectors and the circle to close your triangle.
• Live tracking with a link to share, SOS, and crash detection.
• Works with a Bluetooth chest strap and external varios.

AFTER YOU LAND
• A debrief that shows what the flight was made of: thermals, glides, time split, and the cross-country score.
• With a chest strap: where you tensed up, on the map.
• Logbook with search, totals, your photos on the track, and a licence logbook as a PDF.
• Import your old flights from any app or vario (IGC files). Export everything as a zip.
• Progress: fear and confidence over time, currency, trophies.

YOURS
• No account needed. Your flights stay on your phone unless you choose to share them.
• Optional account to keep a copy in the cloud and move to a new phone.
• No adverts.
• English, German, French, Italian, Spanish and Norwegian.

Airspace and terrain warnings, live tracking and crash detection are aids. They do not replace official charts,
NOTAMs, your own judgement or a proper emergency device.

## What's new (500 at most), first release

First public test version. Please tell me what works and what does not: Settings, Send feedback.

## Pictures needed (not made yet)

Play asks for at least 2 phone screenshots; 6 to 8 is usual. From a real phone, in this order:
1. The simple in-flight screen (light). 2. The map page with airspace and landing fields. 3. A custom page with the
ring and the speed dial. 4. The debrief with the stress map. 5. The logbook. 6. Go or no-go. 7. The site guide.
8. Live tracking link in a browser.
Also: the icon at 512 x 512 (exists as the launcher icon) and a feature graphic 1024 x 500 (to make in Canva).

## Data safety form (draft answers, from what build 0.1.130 does)

"Collected" means it leaves the phone to my server. "Shared" means passed to another company for its own use:
nothing is. All sending is encrypted in transit. Users can ask for deletion (in the app and on the web page).

| Data type | Collected? | Optional? | Why |
|---|---|---|---|
| Precise location | Yes, only with live tracking, a group, a shared flight page or an account | Yes | App functionality |
| Email address | Yes, only with an account | Yes | Account management |
| Name (display name you type) | Yes, with live tracking or a shared page | Yes | App functionality |
| Health info: heart rate from a strap (inside flights) | Yes, only with an account or a shared page (as stress colours) | Yes | App functionality |
| Health info: sleep, variability, resting pulse (Health Connect) | **Today yes, inside readiness checks, with an account and "settings" on. See the note in the privacy draft: decide first** | Yes | App functionality |
| Fitness info (flights as an activity) | Yes, only with an account | Yes | App functionality |
| Voice or sound recordings (voice notes) | Yes, only with an account | Yes | App functionality |
| Photos and videos | No (they stay on the phone, also those found by themselves, step 22) | | |
| Crash logs, diagnostics | Yes, only when the pilot agrees to send | Yes | Analytics (app stability) |
| Other user-generated content (notes, ratings, feedback) | Yes, with an account or when feedback is sent | Yes | App functionality |
| Device or other IDs | A random install number with a report; no advertising ID | Yes | Analytics (app stability) |
| Contacts (the emergency contact you type) | Yes, only with an account and "settings" on | Yes | App functionality |

No data is used for advertising. No data is sold.

## Other declarations Play will ask for

- **Photo and video permissions declaration (step 22, looked up 1 Jan 2027):** Play lets an app ask for
  `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` only when a system picker "is not sufficient" for a core function, and
  wants a declaration in Play Console saying why. Garud's reason: "A flight's photos and videos are found by the
  time they were taken, without the pilot picking them one by one; a picker cannot search by time. The pilot
  switches it on himself; the photo picker stays as the other way." Gallery apps are Play's own example, so this
  may be refused. If it is: remove the four media lines from the manifest; the tile then offers the picker only
  (the code handles "no access" already).
- **Health apps declaration:** Garud reads Health Connect (sleep, heart rate variability, resting heart rate) and
  heart rate from a Bluetooth strap. Category: fitness and wellness, "activity and fitness" and "stress management,
  relaxation, mental acuity". Not a medical device; the store text makes no medical claim. Health Connect access
  needs its own request form with a short reason for each of the three data types: "shown to the pilot as a
  readiness score before a flight; read only; not used for anything else".
- **Foreground service (location):** the recording service runs with a notification while a flight is recorded or
  armed. Garud does not ask for background location. Play asks for a short video of the feature: record one from
  the phone (start a recording, lock the screen, show the notification).
- **Target audience:** 18 and over is the simplest answer (no children's rules apply). 16 and over also fits.
- **Content rating questionnaire:** no violence, no user-to-user chat, location shared only by the user's choice.
  Expect "Everyone" or the local equal.
- **Ads:** none. **In-app purchases:** none. **Government app, news app, financial features:** no.
- **Account deletion link:** https://paraglidingatlas-maker.github.io/Garud/account/
- **Target API:** Android 16 (API 36) from build 0.1.130.

## Still needed before a closed test

1. The Play developer account (your decision D: through the ENK or personal).
2. A release signing key (today's builds carry a public test key; Play will not take it). I can prepare the
   build set-up; the key itself must be made and kept by you.
3. The privacy policy published on a page.
4. Screenshots from a real phone and the feature graphic.
5. The email sender for sign-in codes.
6. For a personal account opened after November 2023, Play wants 12 testers for 14 days before public release.
   An organisation account does not have that rule. Check the current rule when you open the account.
