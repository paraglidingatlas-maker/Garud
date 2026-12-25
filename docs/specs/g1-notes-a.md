# G1 builder A notes: Progress hub and the cabinet

Branch `g1-a`. `testDebugUnitTest lintDebug assembleDebug` pass (779 tests, 11 of them in `G1ATest`; no lint findings in
A's files).

## What I built

- `game/Cabinet.kt` (new, pure): `CabinetNames` (site, region and skill names; `Cabinet.names(atlas, federation)` takes
  skill labels from `data/Licence.kt`, the pilot's federation first because "descent" differs), `CabinetItem`,
  `CabinetNext`, `CabinetGroup`, `CabinetShelf`, `DebriefGame` (`None`, `Line`, `Earned`) and `Cabinet`, with:
  `visible`, `items`, `isNew`, `next`, `shelves`, `progressText`, `tierRows`, `evidenceLine`, `debrief`,
  `nothingLine`, `newest`, `historyLine`, `historyFlights`, `historySummary`, `title`, `words`.
- `game/GameRunner.kt`: `GameReport.progress: Map<String, RuleProgress>` (default empty), filled from `ev.progress`.
  Two marked lines.
- `ui/ProgressScreen.kt`: the hub. With Show trophies on: the demo note, the three shelves, then `PassportHubRow`,
  `GoodCallsHubRow`, `ActiveWeeksCard`, `SeasonGoalsCard`. Always: one tile of plain rows (Ground log, Confidence, SIV
  log, Licence, Monthly stats, Season score). Then `FeaturesHubRow` (on only). Opening it pokes `GameSync` and records
  the visit for the "New" marks.
- `ui/TrophyScreen.kt`: emblem, title, the rule's words, date, "from your history", "No longer offered" for a retired
  rule, "What earned it" (evidence line, and "Open the flight" to `Screen.Debrief(id)` for a flight), a tier list, and
  "Share image" (`renderTrophyCard`, 1080 x 1350 like the share card's post size, same header, shared through the
  same FileProvider path `cache/share/`).
- `ui/TrophyUi.kt`: `shelfColor`, `EmblemShape`, `Emblem`, `trophyDate`, `CabinetView` and `rememberCabinetView()`,
  `TrophyPrefs` (keys in the "garud" prefs), `TrophyHome` (`stamp`, `appendOnce`), `ProgressEntry`,
  `rememberHasTrophies`, `TrophiesTileContent`, `HistorySummaryCard`, `historySignature`, `GameDebriefTile`,
  `TrophyRow`, `NewMark`.
- `ui/HomeScreen.kt`: one marked change: the layout `remember` is also keyed on `TrophyHome.stamp.intValue`, so the
  Progress tile appended to a saved layout shows at once.

## Choices where the spec left room

- **Tiers fold into one item.** The cabinet shows one item per rule and "each" value: its highest earned tier. The
  trophy screen lists every earned tier with its date, and (Craft and Judgement only) the next tier with its count.
  The home tile's count is the number of these items, so it matches the cabinet.
- **"Next one"**: for each Craft and Judgement group, up to two (`NEXT_PER_GROUP`) rules in file order that still have
  something to earn: a counted rule's next threshold (with "3 of 10", "2.5 of 5 h"; a bar only when the threshold is
  above 1) or a switch not yet on ("SOS contact set", with the rule's words underneath). Never for "each" rules
  (licence skills, briefed sites), retired rules, or rules for another stage (`Engine.offered`).
- **Stage**: an award already earned stays shown when the pilot's stage changes; only unearned items for other stages
  are hidden. Taking an earned trophy away would read as a punishment.
- **Retired**: awards show only when their rule is in the current file (v0's `flights` tiers, `readiness-first`,
  `preflight-first` disappear); a rule present with `retired: true` keeps its awards, with no next one.
- **"New"** (green): `awardedMs` after the last visit to the hub (`game_seen_ms`). History items are never "New"; they
  come as the one summary card.
- **Debrief tile** order: sample (by id or trust) says "Sample flights never count for trophies."; held says nothing;
  pending says "Trophies wait until the conditions at take-off are checked."; "earns nothing" says why: mock location,
  sample tour group, no part that counts (ride up, hop, drive), or red with the first NOGO game reason
  ("This flight started outside your limits (gusts 28 km/h, your limit 25), so it does not count for trophies.").
  Otherwise the items whose evidence is this flight (each tapping to its trophy), or nothing. "What it introduced"
  (features) is builder B's and not in this tile.
- **History card**: shows while `historySignature` (history flights plus history awards) is above the value saved at
  the last "Close" or "Open Progress" (`game_history_seen`), so it comes once per import. Trust `HISTORY` includes
  recordings made before the game started, so on the first G1 launch a pilot with older recordings also sees it once.
  Hours and sites are plain logbook totals of those flights (not awards); stamps are history `atlas-site` awards.
- **Tile append**: `TrophyHome.appendOnce` adds `TROPHIES:S` to the saved Morning and Just landed layouts that lack it,
  once (`game_tile_added`). A moment with no saved layout keeps its default (Just landed's default has the tile; Morning's
  does not, as the lead set it).
- **Season score** row opens `Screen.Stats` (the score lives in `XcSeasonSection` on the stats page), as does Monthly
  stats.
- **Shelf colours**: Craft `c.sky`, Judgement `c.softTx`, Journeys `c.warn`. Glyphs: a glider, a tick, a peak.

## Left out

- No preview of the share image on the trophy screen (one button, the image is drawn when tapped).
- The ground-fact evidence names only the kind and date ("Logged in your ground log on ...", "A Good Call on ...");
  linking to the entry waits for builder D's stores.

## For the reviewer

- `GameDebriefTile` and every home piece check `Settings.state.showTrophies` and `GameSync.inAir()`; the hub hides all
  game rows when off, keeping the plain rows.
- The lead's `ProgressEntry` pill stays on home in every moment, "At launch" included. It is a plain "Progress" link with
  no count or mark; worth a look against safety rule 2.
- The NOGO reason pick: first `gameReasons` entry with verdict NOGO and a known value, else any NOGO reason.
- `rememberHasTrophies` writes the saved layouts from a `LaunchedEffect` (IO) and bumps `TrophyHome.stamp` on the main
  thread.
