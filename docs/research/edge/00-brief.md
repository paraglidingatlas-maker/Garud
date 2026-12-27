# The "edge" research: brief for every agent (chat 15, 27 Dec 2026)

## The question

The owner looked at the flight-screen design mockups from chat 14 (speed dial, wind and direction ring, six colour
looks, a sport-watch style) and said, in his words:

> "Your visual designs are fairly good, but they are missing a whole new edge. I'm missing the killer thing that will
> make it look more desirable to the audiences."

We are looking for that killer thing: **one idea, sayable in one sentence, that makes Garud look and feel unlike any
other flying app and makes people want it.** Not another colour palette. Not a prettier version of the usual grid of
numbers. He is happy to drop the usual grid of numbers if the new idea is clearly better.

## What he told us

- **Audience: all of these at once.** Simple enough that a new pilot wants to invest in it; configurable enough that
  competition and cross-country pilots want it as part of their flying kit; and it must look good on Instagram,
  "just for publicity purposes".
- **Where it must be desirable:** everywhere (in the air, in the store pictures, in what pilots post), with publicity
  the highest priority. He also believes "if the product is good then it will sell itself".
- **References he likes:** Strava ("the market leader"), the Sports Tracker interface (Suunto), and the Orca marine
  sailing display. He asked for more research beyond these.
- **Earlier taste signals:** wanted "sci-fi and futuristic, up to modern standards, not AI-looking". Chose a Bento
  look for the home screen (rounded tiles, Inter Tight in heavy weights, light or dark, solid orange actions).
  Rejected thin type. Rejected rule-based colour options (colour-blind-safe, sunlight, an icy "Glacier" look) as
  "shit options" and asked for "pure eye candy for adventure sports". Six palettes were made (Golden hour, Aurora,
  Lava, Stratos, Canopy, Dune); he picked none: prettier was not the answer.

## What Garud is

- A flight companion app for paraglider pilots by the host of a paragliding podcast, YouTube channel and guided-tour
  business. Android phone app first (Kotlin, Jetpack Compose, no Google Play Services; test phone Galaxy S26 Ultra).
  A Wear OS watch app and iPhone come later.
- **Name and symbol:** Garud, the great eagle of Hindu myth (Garuda). App icon: an orange eagle soaring, seen from
  below, on deep navy with a soft blue glow.
- **What only Garud does:** it measures the pilot's body alongside the flight (pulse and heart-rate variability from a
  chest strap, stress against the pilot's own baseline) and rewards judgement, not risk. Rival apps are flight
  recorders; Garud is "the brain before and after the flight".
- **Live in the air today (all real, built):** climb from the barometer with vario sound; altitude; ground speed;
  wind estimate (speed and direction, from drift while circling); thermal assistant (lift drawn around the circle,
  core marked); glide ratio and "back to take-off" verdict; speed-to-fly from the wing's polar; airspace and terrain
  warnings; tasks, turnpoints, final glide and live cross-country score; map; pulse with calm / working / high;
  G-force and motion events; live positions of other pilots on a tour; voice announcements; custom pages of boxes.
- **After the flight:** debrief with three findings pinned to moments of the track; stress map (the track coloured by
  pulse); thermal centring replay; animated replay on the map with altitude, climb and pulse; time split (climbing,
  gliding, searching); a share card image for Instagram; self-rating and a voice note.
- **On the ground:** readiness check (reaction test, resting pulse, sleep), breathing routine, go or no-go from the
  pilot's own limits and the forecast (wind by height, thermal strength, cloud base), site guides tied to podcast
  episodes, logbook, gear log, and a game layer (trophies, passport of sites, "Good Calls" for deciding not to fly).

## Rules any idea must respect

1. **Flyable.** In the air the phone sits on a cockpit or leg in full sun; the pilot wears gloves and often polarised
   glasses, and can only glance. Anything shown in flight must be readable in under a second and must not pull
   attention from flying. Spectacle is welcome before take-off, after landing and in what gets shared.
2. **Safe.** Garud coaches on the ground, never in the air (a few simple alerts excepted). It never rewards flying
   more, higher, faster or in worse weather. No dark patterns.
3. **Inspired, never copied.** No other company's look, names, logos or screens. Learn the principle, make our own.
4. **Honest.** Nothing shown as fact that the phone cannot really know (for example airspeed is only an estimate).
5. **Buildable** by a small team in Jetpack Compose on a phone, ideally from data Garud already has.
6. Red is for SOS only. Heavy type weights, never thin.

## House rules for research agents

- Read-only web research. Load the search tool with ToolSearch (`select:WebSearch`). Fetch pages with `curl` or with
  Playwright (Chromium is pre-installed; `require('playwright')` works; `chromium.launch()` needs no options).
- **Look at the designs, do not only read about them.** Take screenshots of store listings, product pages and press
  images with Playwright (deviceScaleFactor 1) into your own folder under
  `/tmp/claude-0/s/147559306459/scratchpad/edge/<your-lane>/` and open them with the Read tool. Some sites block
  robots (403 or 429); move on to another source.
- Today is 27 December 2026. Prefer 2025 and 2026 sources; say when something is older or could not be checked.
- Do not use vidIQ, Canva, MailerLite, Supabase, Gmail, Drive, Calendar or Metricool tools. Do not sign in, post,
  comment or send anything anywhere. Do not put the owner's name or email in any query.
- Do not run git commands and do not edit any file except your own report.
- Every factual claim in your report carries its source link. Mark guesses as guesses.
