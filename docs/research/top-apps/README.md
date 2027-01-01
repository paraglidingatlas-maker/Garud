# Study of the top apps: what Garud should adopt

1 January 2027, chat 33. Asked for by the owner: study the leading sports apps and the leading paragliding apps, so
their good features can be brought into Garud. Read from current web sources on 1 January 2027 by four research
readers; their full notes, with a link for every claim, are in `sources/`:

| File | Covers |
|---|---|
| `sources/sports-strava-garmin-komoot.md` | Strava, Garmin Connect, Komoot |
| `sources/sports-whoop-oura-others.md` | Whoop, Oura, and more briefly Zwift, TrainingPeaks, Apple Fitness |
| `sources/paragliding-instruments.md` | XCTrack, SeeYou Navigator, Flyskyhy, Gaggle, briefly FlyMe and XC Guide |
| `sources/paragliding-platforms-forecasts.md` | XContest, Burnair, and the soaring forecasts (XC Therm, Meteo-Parapente, SkySight, paraglidable, OutDare, ParaSpots and others) |

The list below was checked against Garud's code, so it holds only what Garud does not have yet, or has in a weaker
form. Sizes: small = days, medium = one to two weeks, large = needs many users or a service.

**State, 1 January 2027, night:** the owner picked A and D, then C and B. Built in 0.1.145: A1 to A4 and D1 to D6. Built in 0.1.147: C1 to C5 (C2 without best climb, C4 without a globe). Built in 0.1.148: B1 to B6. Built in 0.1.149 (chat 35): A5 and A6. Left: pack E.

## What makes the leaders desirable, in five lines

1. **One thing said plainly.** Whoop and Oura open on one dial and one sentence; Apple uses five words, not a number.
   Detail is one tap away. Garmin earns trust by naming the inputs of its score, although no one publishes weights.
2. **They learn you first and say so.** "Night 3 of 7" before any score (Whoop 4 days, Apple 7 nights, Oura up to 14).
3. **The after-activity moment is the product.** Strava's page, stickers on your own photo, bests, the year recap.
   Strava put its recap behind the paywall and was attacked for it.
4. **Their users' data becomes a shared asset.** Strava's heatmap and segments, Komoot's Highlights (only people who
   were there can vote), kk7's thermal map, Gaggle's forecast trained on flights.
5. **In paragliding, everyone now charges.** XCTrack went to 1.0 on 15 December 2026 with a paid "XC Pro"; SeeYou
   Navigator is 59 EUR a year and cuts Bluetooth sensors after 3 minutes when free; Gaggle is 59 or 89 USD a year
   with power-line warnings in the top tier only; Flyskyhy sells six add-ons. Reviews praise free, non-nagging apps
   by name. **Free and complete is Garud's strongest card today.**

## The ranked list

### Pack A. A forecast a new pilot can read (rank 1)

Garud already has go or no-go against the pilot's limits, with reasons and an hour strip. Two new apps launched in
2026 with the same idea (OutDare in May, ParaSpots in December), so this must now be the best on the market.

| # | Idea | From | What the pilot gets | Size |
|---|---|---|---|---|
| A1 | The verdict names the ONE limiting thing and whose limit it is ("Gusts 32, your limit 25") | OutDare | Knows at a glance why, and whether it is him or the site | Small |
| A2 | Day rating in five plain words, with "2 of 3 forecasts agree" | Alptherm words; model mix from Open-Meteo | One word for the day and how far to trust it | Small |
| A3 | Cloud base, top of lift above ground (marks at 1,000 m ok, 1,500 m good), overdevelopment risk low / medium / high with a start time | DHV rules; Open-Meteo values | The three things a cross-country pilot asks | Small |
| A4 | Wind by height as coloured rows through the day, full windgram one tap away | Meteo-Parapente's best picture; no free flight app has it | Sees the wind aloft and when it turns | Small, then medium |
| A5 | Forecast against what was flown, in the debrief | Burnair and XC Therm archives | Learns to read forecasts from his own days | Medium |
| A6 | Possible distance for the day for his wing and level | XC Therm's key map | "A 40 km day for you" | Medium, needs tuning on the owner's flight library |

Caution: the boundary layer height is not in every Open-Meteo model, so Garud must mix models. Open-Meteo's free
tier and kk7 are "non-commercial": fine while Garud is free, a risk if it ever charges.

### Pack B. Flight form, done the way the leaders do it (rank 2)

Garud has a readiness check with a baseline. The leaders show how to present it, and the research shows its limits.

| # | Idea | From | What the pilot gets | Size |
|---|---|---|---|---|
| B1 | Three words and a colour, number only on tap, then the two or three things that moved it | Apple Training Load, Oura | A state he can read in a second | Small |
| B2 | "Learning you: morning 3 of 7", greyed until then | Whoop, Apple, Oura | Trusts it, because it does not pretend | Small |
| B3 | A flag only when two or more signs agree, with possible causes listed | Apple Vitals, Garmin Health Status | Fewer false alarms | Small |
| B4 | Currency: airtime as the load, 6-week against 1-week average, plain words such as "current" or "rusty" | TrainingPeaks, Zwift | An honest "how sharp am I", with no wearable needed | Medium |
| B5 | Flight journal: yes or no tags (slept badly, new site, flew alone), a pattern shown only after 5 yes and 5 no days, always "a pattern, not a cause" | Whoop Journal, Oura | Learns what changes his own flying | Medium |
| B6 | Morning flying report: sleep, form, the saved site's forecast, one aim for the day | Garmin morning report, Oura Today | One screen to open each morning | Medium |

Rules the research sets: no study links any readiness score to piloting or accident risk, and a 2023 study found
Whoop's Recovery unrelated to measured recovery. So the score **only ever adds caution**, sits beside the weather
verdict and never inside it, can be hidden, is never a notification, makes no medical claim (the FDA's July 2025
letter to Whoop), and carries a version number (Oura rebuilt its score on 2 December 2026 and old scores no longer
compare).

### Pack C. After the flight: something worth showing (rank 3)

Garud has a debrief, a share card, trophies and a weekly streak. Missing are the pieces people actually post.

| # | Idea | From | What the pilot gets | Size |
|---|---|---|---|---|
| C1 | Stickers: see-through flight figures and the height line to lay over his own photo | Strava 2025, Komoot November 2026 | A share that is his picture, with Garud's mark | Small |
| C2 | Bests by year (longest, highest, best climb, most airtime) and "a best today" on the debrief | Strava best efforts | A reason to look back, with no ranking against others | Small |
| C3 | Year in the Air, free: milestones on a timeline, last year beside it, one aim for next year, cards to share | Strava, Whoop and Oura recaps of December 2026 | The thing pilots post in December; free where Strava charges | Medium |
| C4 | Flight page in the order that works: picture or track first, then the story, figures, people, score, replay; a globe of places flown | Gaggle December 2026, Strava | A page to be proud of | Small to medium |
| C5 | Site badges as a collection: first flight at a site, first 50 km, first triangle | Zwift route badges | Collecting without chasing risk | Medium |

### Pack D. Trust in the air: small things pilots praise or beg for (rank 4)

| # | Idea | From | What the pilot gets | Size |
|---|---|---|---|---|
| D1 | Silent-vario guard: a warning before take-off when the sound is muted or low, and one tap to turn it up | XCTrack 1.0.9 | Never launches with a silent vario | Small |
| D2 | Wind honesty: no wind shown until one steady circle; orange above 8 m/s, red above the wing's trim speed | XCTrack | Trusts the wind figure, and sees when it is too much | Small |
| D3 | Tells him when Android stopped the app, and never counts the drive to launch as a flight | XCTrack 1.0.1, SeeYou 3.11 to 3.14 | No lost or false flights | Small |
| D4 | Airspace strip beside the height, "about to fly over" and "descend to avoid" | Flyskyhy, SeeYou 3.13 | Airspace understood at a glance | Small |
| D5 | Thermal drift by height, and a chart of best climb and wind for every 100 m | XCTrack | Finds the core again higher up | Small to medium |
| D6 | "Try the sounds" on the ground for the near-a-thermal tone | Gaggle, SeeYou | Learns the tones before flying | Small |

### Pack E. What pilots know, shared (later: needs many pilots)

| # | Idea | From | What the pilot gets | Size |
|---|---|---|---|---|
| E1 | Ask at the right moment: after landing, "rate this launch, add a tip or a photo"; only pilots who flew there can vote | Komoot Highlights | Site knowledge that builds by itself | Small on the phone, large as a service |
| E2 | Friends list: friends nearby in their own colour, a note when one lands, "fly to" | XCTrack 1.0.9 watchlist | Flying with friends | Medium, needs users |
| E3 | Wind at flying height and fresh climbs from other pilots | SeeYou 3.12; the live climbs nobody clearly has | The air as others just found it | Large |
| E4 | Site regular: most flights at a site in 90 days, performance ignored | Strava Local Legend | Belonging without a race | Large |

## What not to copy

- Always-on machine-written comments. Strava's chief said of Athlete Intelligence "We shouldn't have done that" and
  replaces it in January 2027 with a chat that answers only when asked. A Gaggle user called its machine-written
  site guide "dangerous misinformation".
- A paywall on anything that was free. Every case caused an uproar.
- Daily streaks, rankings against others, and any score sent as a notification (3 to 14 % of adults are estimated to
  worry unhealthily over sleep scores).
- Unexplained scores. One bad GPS track skewed Strava's workouts; say what went in.

## Where all the paragliding apps are weak (Garud's openings)

- XCTrack's after-flight screen is still figures and an upload: no map, no graph. The debrief is open ground.
- None judges the pilot's own state. "Should I fly, for my level" exists only in two new small apps.
- All charge. Free and complete is rare.
- Set-up is heavy for a new pilot in XCTrack and SeeYou.

## Not checked, and gaps

- Reddit and parts of paraglidingforum.com could not be read, so pilot opinion rests on store reviews, the Naviter
  group, the Windy forum and the DHV magazine. whoop.com refuses automated readers: its wording is from search
  extracts and third-party reports.
- Prices not confirmed: XCTrack's XC Pro, XC Therm. Data terms not confirmed: Holfuy, FFVL, winds.mobi.
- Rules on wellness claims in the EU and India were not read. Worth a legal read before release.
- Open-Meteo refused most test calls from the shared build address (daily limit), so only two models were checked live.

## Advice

Build A first (small pieces, the screen every pilot opens before every flight, and two rivals just arrived there),
then D (a few days, and it is what pilots praise by name), then C1 to C3, then B. E waits for pilots.
