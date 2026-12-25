# G1 builder B notes: G1.2 Discovery

Branch `g1-b`, 25 Dec 2026. `testDebugUnitTest lintDebug assembleDebug` pass (783 tests, 15 of them in `G1BTest`).

## What I built

- **`game/Discovery.kt`** (pure apart from `DiscoveryStore`):
  - `FeatureGroup` (Before you fly, In the air, After landing, Over months).
  - `FeatureId` (37 features): the 14 of 05 section 2.2 with `always = true` (pinned by `G1BTest.theDayOneSetIsPinned`),
    the 22 of 2.3, and the game's own four (`TROPHIES`, `PASSPORT`, `GOOD_CALLS`, `GROUND_LOG`, `game = true`). Each has
    words for the list, a group, `inFlight`, an optional home `tile` (TileId name: `MONTH`, `TASK`, `TROPHIES`) and a
    `link` (a route key; `{flight}` is the newest real flight).
  - `Trigger`, the closed vocabulary: `day_one`, `real_flights`, `flights_with_findings` (3 min in the air),
    `flights_with_thermal`, `flights_with_pulse`, `rated_flights`, `rated_flights_with_pulse`, `siv_course_flights`,
    `atlas_site_flights`, `tour_flights` (not the sample group), `flying_months`, `free_distance_km`, `longest_flight_h`,
    `imported_flights`, `readiness_checks`, `readiness_without_strap`, `site_briefings_opened`.
  - `Introduction`, `DFlight`, `DiscoveryFacts` (`DiscoveryFacts.of(flightFacts, imported, readiness, activity)`: samples
    and mock locations left out), `DiscoveryState`, `DiscoveryPick`.
  - `Discovery.lint/parse` (the rules file's `"introductions"`), `forStage`, `pick`, `words`, `opened`, `later`,
    `dismissed`, `reset`, `badge`, `encode/decode`, `merge`.
  - `DiscoveryStore` (`files/game/discovery.json`, `Backup.GAME_DISCOVERY`): `state` (StateFlow), `load`, `update`
    (nothing written while `GameSync.inAir()`), `mergeIn`, `today()`, `pickToday(context, report, prefs)`.
- **Rules file:** a top-level `"introductions"` array (26 entries) appended to both copies, identical; rules v1 untouched,
  version still 2. Entry: `feature`, `trigger`, optional `atLeast` (default 1) and `stages`, `title`/`text` `{"en": ...}`,
  `screen` (a route key). Placeholders: `{n}` (the trigger's number), `{min}`, `{thermals}`, `{km}`, `{h}` (of the flight
  the trigger points at: the newest that meets it).
- **Lint** (`Discovery.lint`): unknown feature, day-one feature, unknown trigger or stage, two entries for one feature
  sharing a stage, missing English words, em-dash, exclamation mark, `http://`, unknown placeholder, a screen outside
  `Discovery.SCREENS` (no decision screens: go or no-go, flyable, readiness, pre-flight check, limits are not in it).
- **UI:** `DiscoveryCard` ("New for you", title, line, Show me, Later, No thanks), `rememberDiscoveryBadges`,
  `FeaturesScreen` + `FeaturesContent` (layout apart from loading, for Paparazzi), `FeaturesHubRow`,
  `TrophiesSettingsSection` (Show trophies, Introduce features as I go, Your flying, Reset introductions with a
  `BentoConfirm`, Game check). Also `DiscoveryCardContent` (layout only), `featureOf(screen)`, `featureState`,
  `featuresIn`, `screenFor(key)`, and `DiscoveryOpened(screen)`.

## Shared files touched (each marked `// G1, builder B`)

- `game/Rules.kt`: `RuleSet` gets `val introductions: List<Introduction> = emptyList()`.
- `game/VersionedAsset.kt`: the `RulesStore` parse lambda is now
  `Rules.load(t)?.takeIf { Discovery.lint(t).isEmpty() }?.copy(introductions = Discovery.parse(t))`, so a download with a
  bad introduction is ignored like a bad rule (and the bundled copy is checked by the tests).
- `game/GameBackup.kt`: one block before `return any` (union of introduced, opened, dismissed; earliest dates; the
  phone's own "Later" and day). Other builders add blocks at the same spot: expect a trivial merge clash.
- `ui/Screens.kt`: `DiscoveryOpened(screen)` at the top of `ScreenHost`, so opening a feature's screen anywhere marks it
  opened (clears "New", shows "Used"). Not in demo mode, not in the air.

## Choices where the spec left room

- **Later and No thanks.** The spec says a dismissed card never comes back and also asks for "Later". "Later" keeps
  the card in the queue for another day, behind cards never put off; "No thanks" (a quiet text button under the two
  pills) dismisses it for good. The New mark stays after "Later", goes after "No thanks" or opening.
- **One a day:** once a card is shown on a phone calendar day, only that card can show that day; after any answer,
  nothing more that day. Decided when home asks, so a day with no visit loses nothing.
- **Level-aware order** is data: entries for the same feature with disjoint `stages`, placed in the file where they
  should come. Student and new pilot: licence logbook on day one (`day_one`), tasks only after a 3 km flight. XC and
  comp: tasks, score and flight pages after the first flight, licence after 10 flights. Club: as new pilot except the
  licence. The stage is `GameReport.stage` (the engine's, from `Prefs.pilotLevel` or the logbook).
- **Discovery waits for the first engine run** (`GameSync.report`), which carries the flights' facts and stage.
- **Show trophies off:** discovery still runs (it follows "Introduce features as I go"), but the four game features are
  neither introduced, marked nor listed.
- **Demo mode** introduces nothing, marks nothing, and opening screens in demo mode does not count as opened. The list
  shows every feature with no New marks.
- **"Try it in a simulated flight":** the simulated flight starts only from home in demo mode (`DemoFlight.start`), and
  starting it elsewhere would put a sample into a real logbook, so "In the air" has one pill that explains how (and
  links to Settings when demo mode is off) instead of starting it.
- **Introductions with no exact fact in the game** use the nearest one, noted here: findings use 3 minutes in the air
  (not 180 samples); time split uses the first thermal flight (not `split.json`); speed to fly uses a flight of 1 km free
  distance (no straight-glide fact); low-power mode uses a flight of 3 h (battery history is not in the game's facts);
  Bluetooth vario uses the first import (the IGC logger is not kept in the flight's meta); the thermal assistant and
  voice come after the first flight. Glove and sunlight mode, Progress and Good calls are listed only.
- The feature list's rows for in-flight features link to their setup screen; the debrief-based rows open the newest
  real flight's debrief (the logbook when there is none).

## Left out

- A link to "Everything Garud can do" from Settings: `TrophiesSettingsSection` has no navigation callback beyond Game
  check, and keeping the signature was asked. The lead could add `onFeatures` there (SettingsScreen has no generic
  `onScreen`). Today the list is reachable from the Progress hub only, which is hidden when Show trophies is off.
- Learning cards (`TileId.LEARN`): not in G1.

## Look at hardest

- `Discovery.pick` (one a day, Later order, dismissed never back) and `DiscoveryStore.pickToday`, which writes the
  shown card when it is new that day.
- That nothing shows at launch, in demo, or in the air: `DiscoveryCard` (`off`), `rememberDiscoveryBadges`, and the
  `inAir` guard in `DiscoveryStore.update`.
- The words of the 26 introductions (`app/src/main/assets/game/rules.json`, bottom).
