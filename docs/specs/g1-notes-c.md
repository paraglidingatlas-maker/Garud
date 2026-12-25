# G1 builder C notes: G1.3 Atlas passport, places and memories

Branch `g1-c`, 25 Dec 2026. Full build in the worktree: `testDebugUnitTest lintDebug assembleDebug` pass (782 tests,
none failing; no lint finding in the files below). New tests: `G1CTest` (14).

## What I built

- **Stamp rule** (`data/Sites.kt`, marked `G1, builder C`): `SiteGeo.stampAt(sites, lat, lon)`: within
  `STAMP_TAKEOFF_M` (5 km, `Currency.NEW_SITE_M`) of one of a site's take-offs, or, for a site with only an area
  centre, within its `area.radiusKm` from `atlas.json` (optional, 0 to 50 km) or `STAMP_AREA_M` (15 km). The nearest
  site wins when several qualify (Longonot, Kijabe and Rift Valley NP are within 15 km of each other). Coordinates only.
  `SiteGeo.stampRadiusM(site)` gives the radius.
- **`GameFacts.build`** now uses `stampAt` for `site` (feeds `atlasSiteId`, `atlasRegionId` and `briefedFirst`); I also
  switched the "earlier flight at this site" check inside `briefed` to `stampAt`, so "first flight at the site" uses
  the same rule (two marked lines).
- **No `FACTS_VERSION` bump:** checked `GameFacts.coreJson`/`coreFrom`: the cached core holds id, times, position,
  airtime, segments, baro, pulse, XC, thermals, gain and task goal, never a site id. `atlasSiteId` is worked out in
  `build` on every run from the guide, so the new rule applies at the next run. A test asserts the cache has no site.
  Effect on existing state: a stamp earned under the old 15 km rule by a take-off 5 to 15 km from a site's take-off is
  no longer earned, so `Engine.diff` revokes it at the next run. Only test builds have such state.
- **Guide** (`atlas.json`, both copies identical, version 3, updated 2026-12-25): top-level `"newsletter": ""` (https
  checked like the other links; an http value refuses the whole guide); `countryCode` per region (KE, IN, IN, KZ, PE).
  Parser: `Atlas.newsletter`, `SiteRegion.countryCode`, `Site.countryCode` (copied from its region),
  `Site.areaRadiusKm`. `AtlasJson.countryCode(given, name)`: two letters as given, else the ISO country whose English
  name matches `country`, else empty. No site has a `radiusKm` yet (all on the 15 km default).
- **Countries** (`game/Passport.kt`, `game/ZoneCountry.kt`): `Passport.countryOf(lat, lon, sites, timezone)`: the
  stamped Atlas site's region code; else `ZoneCountry.of(timezone)`; else null. `ZoneCountry` is a compact Kotlin
  table (486 zones, 247 countries) made from the IANA tz data 2026f on this box: `zone.tab` first (one country per
  zone, so Europe/Oslo is NO), then `zone1970.tab` extras (first country), then backward links in the same area
  (Asia/Calcutta to IN). `GameRunner` already calls `countryOf` with `Judge.read(dir)?.timezone`.
- **Passport screen** (`ui/PassportScreen.kt`, `PassportScreen` / `PassportContent`): explainer line; regions from the
  guide, open regions with stamps first, then open ones without, then "coming soon"; each open region shows an image
  slot (`RegionArt`, a plain ring and initial until the Canva art exists), "Kenya: 2 of 6 sites", its stamps (emblem,
  name, "Flown 3 Mar 2026" plus ", from your history" for history awards; tap opens `Screen.Trophy(awardKey)`), per
  stamp "Site briefing" (`Screen.Site`) and one "Listen to the episode about this site" per site episode, and once per
  region "Fly it with the Atlas" (the region's `tour` link). Unstamped sites: only the count. Coming-soon regions: only
  "Ask about the tour" (the enquiry link in `tour`). Then "Map of where you have flown" (`Screen.Map`) and the
  newsletter link only when the field is an https URL. Demo mode: "Sample flights never stamp the passport."
- **Stamps come from the engine:** `Passport.stamps(GameSync.report.value?.state)`: the non-retired `atlas-site`
  awards (the engine applied the G0 gate, scope `any` and history marks). Sites no longer in the guide are not shown or
  counted.
- **Hub row** `PassportHubRow(onScreen)`: tile "Atlas passport: 3 stamps" (or "Atlas passport" with "Atlas sites,
  episodes and tours" when none; no zero count) with the first stamped region's count, and a "Season story" pill.
- **On this day** `OnThisDayCard(moment, onScreen)`: logbook flights (no samples, no mock flights per the report) on
  today's month and day 1, 2, 3... years ago on the phone's calendar; the most recent year, its first flight. Shown on
  the first home visit of the day and until closed (✕) or opened in that run of the app; SharedPreferences "garud" key
  `g1.onThisDayShown` = the day, so a later app start the same day does not show it again. Never with
  `moment == Moment.LAUNCH`, Show trophies off, or in the air. Tap opens `Screen.Debrief(id)`.
- **Season story** `SeasonStoryScreen` (`Screen.Season`): this season's flights, airtime (hours), sites (1 km site
  keys), Atlas stamps, Good Calls, best moments and what changed, plus "Share the season" (a 1080 x 1350 PNG drawn with
  Canvas in the share card's colours and fonts, shared through the existing FileProvider `cache/share` path).
- **Where you have flown** (`ui/FlightMap.kt`, `ui/GoalScreen.kt` `MapScreen`, both marked): `MapMarks.flown:
  FlownMarks?` (default null) drawn by `drawFlown` (take-offs as small sky-blue dots, stamped sites as a green ring and
  name). `MapScreen` has `WhereFlownSwitch` bottom right, off every time the screen opens, and
  `rememberWhereFlown(on)` gives the marks: the first fix of every real logbook flight (one dot per ~100 m), and the
  stamps only with Show trophies on.

## Choices where the spec left room

- **Season = calendar year.** The southern-hemisphere choice is builder D's (`game/season.json`), whose format I do
  not know yet; `Passport.Season.of(today, southern)` supports both and the screen passes `southern = false`. Lead:
  pass D's hemisphere in `SeasonStoryScreen` (one argument).
- **Good Calls count:** I used `Engine.countedCalls(report.ground.calls, report.ground.zone)` within the season, not
  the `good-call` awards: the awards are tiers (1, 5, 10, 25), so they cannot give a count. It reads the same facts the
  engine counts, so it fills in as soon as D's `CallStore.facts` returns calls (0 now, and the tile is hidden at 0).
- **Which flights the season counts:** only flights whose gate allows green items (`GREEN_ONLY` or `FULL`): samples,
  mock, red, pending and held flights are left out, so no red hour is celebrated. Best moments (longest, best climb,
  furthest) only from `FULL` flights, as they are performance. Each moment gets the words of the matching finding
  (`Findings.of` on that one flight: "Best climb", "Longest glide"), loaded on IO; at most three flights are read.
- **What changed** (titled so, not "What improved"): pre-flight check before, readiness check before, rated after; a
  line only when this season's share of recorded flights is higher than last season's and both have 3 or more recorded
  flights ("Pre-flight check before 8 of 12 flights, up from 3 of 10 last season."). Imports are left out (no habits).
- **Tour link once per region**, not repeated under every stamp (it is the region's link).
- **Show trophies off:** the passport and season screens show one line ("Trophies are off. Turn on Show trophies in
  Settings...") instead of their content; the hub row and "On this day" draw nothing. The map's take-off dots stay
  available with trophies off (they are the logbook, not the game); the stamp rings do not.
- **In the air:** every piece checks `GameSync.inAir()` (re-read when the report changes) and shows nothing; the
  switch is hidden and the layer null. The in-flight map (`LiveScreen`) builds its own `MapMarks` without `flown`, and
  `Screen.Map` is never shown while recording (the in-flight screen wins in `MainActivity`).

## Left out

- No `radiusKm` values in the guide yet (the owner or the site review can add them per area-only site).
- No Paparazzi screenshots of the new screens (the lead's review step).

## For the reviewer

- `SiteGeo.stampAt` and its use in `GameFacts.build` (the stamp rule, and the revocation effect above).
- `OnThisDayCard` "once that day" behaviour (session object plus the preference).
- `ZoneCountry` table: generated, not hand-written; spot-check a few zones.
- The season's gate filter and that the share image carries nothing beyond the screen.

## Names others need

- `SiteGeo.stampAt`, `SiteGeo.stampRadiusM`, `SiteGeo.STAMP_TAKEOFF_M`, `STAMP_AREA_M`, `MAX_AREA_RADIUS_KM`;
  `Atlas.newsletter`, `SiteRegion.countryCode`, `Site.countryCode`, `Site.areaRadiusKm`, `AtlasJson.countryCode`.
- `Passport.stamps(state)`, `Passport.Stamp`, `Passport.regions`, `Passport.stampCount`, `Passport.SITE_RULE`
  (builder A can use these for the cabinet's passport group); `Passport.Season.of(today, southern)`.
- `MapMarks.flown`, `FlownMarks`, `rememberWhereFlown(on)`, `WhereFlownSwitch(on, onSet, modifier)`;
  `PassportContent(atlas, report, show, demo, onBack, onScreen, onLink)` for screenshots.
- `PREF_ON_THIS_DAY = "g1.onThisDayShown"` in SharedPreferences "garud".
- No new ui file (everything is in `PassportScreen.kt`, already in `G0NothingInTheAirTest.G1_UI`); new game file
  `game/ZoneCountry.kt` (covered by the game folder test).
