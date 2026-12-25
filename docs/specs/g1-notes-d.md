# G1 builder D notes: judgement and ground loops

Branch `g1-d`. Files: `game/Ground.kt`, `game/Weeks.kt`, `ui/GoodCallScreen.kt`, `ui/GroundLogScreen.kt`, test
`G1DTest.kt` (15 tests). Shared file touched: `game/GameBackup.kt` (one marked block in `restore`).

## What was built

- **Ground log** (`Screen.GroundLog`): add ground handling (minutes, place; no wind field), reserve practice (clinic,
  simulator or zip line, SIV throw, "know your handle" drill at home), walked down, gear check. A date stepper goes back
  up to a year and never forward (`GroundLog.timeFor`: a future day becomes now). Each entry has a UUID; delete asks
  with `BentoConfirm` and adds the tombstone `ground:<id>`. Stays visible with Show trophies off (a record).
- **Good Calls** (`Screen.GoodCall`): `NotFlyingButton` is a plain `WidePill("I'm not flying today")`, hidden when Show
  trophies is off. The card: where (the four nearest of Atlas sites and saved places to the phone's last fix, same
  sources as go or no-go, or a typed name), what I saw (12 chips plus text), what I decided (chips that fill the text),
  what I'll watch next time. Save needs a place and something seen. Below: the list, newest first, with delete
  (tombstone `call:<id>`).
- **Own Call** at save: the newest saved forecast within 10 km fetched in the day before (`Judge.pickSeen`, the same
  pick as the flight judgement), the call's local hour kept inside 09:00 to 18:00, judged with `GoNoGo.judge`.
  `own` only when green both with the limits go or no-go shows (`PersonalLimits.of`) **and** with the game's limits
  (72 h freeze plus stage ceiling, `JudgeSync.Inputs.gameLimits`), so loosening limits never makes an Own Call.
  Readiness and currency are left out (it is what the forecast said). Pure: `Calls.ownCall`.
- **Look back:** from 18:00 local the day after the call, one `Judge.afterUrl` request per due call (`CallStore.lookBack`,
  on IO from the Good Call screen, stops if `GameSync.inAir()`, at most one try per call per app run, never again once
  answered, at most 5 per open, skipped for samples and for typed names without coordinates). Shown as a small table of
  values "When you decided" and "Looking back" (wind, gusts, wind aloft, thermals, base, rain), with no verdict word.
- **Landed by choice:** `LandedByChoiceRow` toggle "Landed early by choice", reason chips plus text, writes `choice.json`
  atomically (`LandedChoice.write`), pokes `GameSync`. Not for sample flights; visible with Show trophies off; no
  trophy words. `FlightStore.changed()` is not called: the debrief reloads on it, and the engine reads `choice.json`
  on every run (it is not in the facts cache stamp), so a poke is enough.
- **Active weeks** (`ActiveWeeksCard`, pure `Weeks`): a week (Monday to Sunday, phone zone) counts with a real flight
  whose game verdict is not `NOGO` (unknown or pending counts), 20 min of ground handling in the week in all, a gear
  check, reserve practice, a walk down, a site briefing (`SITE_OPENED` or `SITE_READ`) or any real Good Call. Season:
  calendar year, or 1 July to 30 June (toggle in the card). Pause chips (off-season, injury, travel) and "Back from ..."
  only change the line under the count. "This week: ..." shows only when the week is already active (never "not yet").
- **Season goals** (`SeasonGoalsCard`, pure `Goals`): menus per stage from 03 section 5 idea 2 with every flying
  target removed (no flights, hours flown, top landings, sites or km). Up to three open and three chosen per season;
  progress counts from the start of the season the goal was chosen in, so a rolled-over goal keeps what it had;
  no end date. Remove takes a goal off (kept as a removed id so a restore does not bring it back).
- **Backup:** `GameBackup.restore` merges `GAME_GROUND`, `GAME_CALLS`, `GAME_SEASON` (union by id, earliest dates,
  tombstoned ids left out, the look back kept from either copy; season: this phone's hemisphere unless never picked,
  the pause set or lifted last wins) and pokes `GameSync`.

## Choices where the spec left room

- **Demo mode:** the button still opens the card; calls and ground entries made in demo mode are saved marked
  `sample`, shown with a "Sample" mark, never in `CallStore.facts`, `GroundStore.load`, weeks or goals, and leave no
  tombstone when deleted. The card and the log say so.
- **Walked down** also makes a week active (it is a logged no-go on the hill); the spec's list did not name it.
- A week across New Year (or 1 July in the south) counts in the season of the day that made it active; ground
  handling minutes are summed per week within one season only.
- Good Calls in goals use `Engine.countedCalls` (the same caps); weeks count any real call.
- The call's hour is clamped to 09:00 to 18:00 (go or no-go's day): a call at 07:00 is judged for 09:00.

## For the reviewer

- `Calls.ownCall` and its use in `saveCall` (ui/GoodCallScreen.kt): the two-limits rule and the hour.
- The look back wording: values only, never "flyable", never right or wrong.
- Show trophies off: `NotFlyingButton`, `GoodCallsHubRow`, `ActiveWeeksCard`, `SeasonGoalsCard` return nothing; the
  ground log and `LandedByChoiceRow` stay.
- The goal menus (`Goals.menu`) for anything that could pull towards flying.

## Names others use

- `ui/GroundLogScreen.kt`: `GroundLogScreen`, `LandedByChoiceRow(flight)`, `ActiveWeeksCard(onScreen)` (has a "Ground
  log" pill, so the hub needs no separate ground log row), `SeasonGoalsCard(onScreen)`; small helpers `NearPlace`,
  `nearPlaces`, `rememberNearPlaces()`, `GChip`, `ChipGrid`, `GMark`, `groundDay(ms)`.
- `ui/GoodCallScreen.kt`: `GoodCallScreen`, `NotFlyingButton`, `GoodCallsHubRow(onScreen)`.
- `game/Ground.kt`: `GroundItem`, `GroundLog`, `GroundStore` (`all`, `load`, `add`, `delete`, `mergeIn`), `ReserveDetail`,
  `GoodCall`, `Calls`, `CallStore` (`all`, `facts`, `add`, `delete`, `mergeIn`, `lookBack`), `Choice`, `LandedChoice`
  (`read`, `readChoice`, `write`).
- `game/Weeks.kt`: `Season`, `Pause`, `PauseReason`, `WeekKind`, `WeekItem`, `ActiveWeek`, `Weeks`, `GoalKind`,
  `SeasonGoal`, `GoalFacts`, `GoalProgress`, `Goals`, `SeasonFile`, `SeasonJson`, `SeasonStore`. Builder C's season
  story can read `SeasonStore.load(context).southern` for the season and `CallStore.all` for its good calls.
- `GameBackup.restore`: block marked `// G1, builder D`, ending with `if (any) GameSync.poke(context)`.

## Left out

- No "nearby measurements" in the look back (Garud has no station feed); only the forecast asked again.
- No learning-card session in the weekly count (cards come in G2).
