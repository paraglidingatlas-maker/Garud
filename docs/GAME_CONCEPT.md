# Garud: the game layer (committee concept)

25 Dec 2026, chat 11. The owner asked for game-like features that make pilots want to fly and come back, with features
discovered over time as in Pokémon Go, trophies unlocked as they progress, and later Duolingo-style learning cards
stacked by the level entered at sign-up, "really high quality" and "the most addictive and fun". Five research agents
worked separately at the highest effort. Their full reports (about 68,000 words, several hundred linked sources) are in
`docs/research/game/`:

| # | Report | Angle |
|---|---|---|
| 01 | `01-products.md` | Pokémon Go, Duolingo, Strava, Zwift, Apple, Garmin, Gaggle, WeGlide, FAI gliding badges, climbing lists and 15 more: what worked, what backfired |
| 02 | `02-psychology.md` | Motivation science, streaks, rewards, feature discovery, and the ethics and law of persuasive design |
| 03 | `03-pilots-safety.md` | What pilots at each stage find rewarding, accident data, safety rules, every candidate trophy graded |
| 04 | `04-learning-cards.md` | Learning science, the federation syllabi by level, placement, card types, content review and liability |
| 05 | `05-fit-and-build.md` | What Garud's data can feed, the discovery order, the architecture, the business links, effort and waves |

Nothing here is built until the owner picks. Picked items move into `docs/ROADMAP.md` as waves.

---

## 1. The answer in one paragraph

Make Garud the app pilots love to open on every day, flying or not, and never a reason to fly. Pilots are already
pulled into the air by the sport itself; accident reports keep naming that pull (keeping up, harvesting kilometres,
not walking down). So the game must not add pull towards flying more, higher or faster. It adds pull towards the
things that keep pilots alive and make them better: ground handling, checks, reserve practice, reading the sky,
honest debriefs, good no-go calls, learning, and collecting places and memories. Done this way it can be genuinely
compelling, more so on a rainy day than a sunny one, and it becomes Garud's clearest difference: rival apps (Gaggle,
WeGlide) reward G-force, top speed, altitude and flying streaks; Garud rewards judgement.

## 2. What all five reports agreed on

1. **"Addictive" has to mean "rewarding to come back to", never compulsion.** The strongest engagement tools in
   consumer apps (daily streaks, fear of loss, leagues, random rewards) work by making a missed day hurt. A pilot
   cannot choose the weather, so in this sport those tools put someone in the air on the wrong day. Streak loss weighs
   about twice as much as a gain; rigid, "obsessive" passion predicts carrying on in danger.
2. **Rewards for flying outcomes backfire twice.** They reduce the joy of the flying itself (a large, well-replicated
   effect for expected rewards on activities people already love), and goals in the air raise risk: plan
   continuation, "get-there-itis", summit fever. A 2024 UK glider fatality report says the 5-hour Silver badge goal may
   have kept the pilot hunting lift low instead of landing.
3. **Industry has already retreated from rewarding danger.** Strava switched off achievements on hazardous and
   downhill segments after a fatal crash and a lawsuit; Snapchat removed its Speed Filter after a court let a
   negligent-design claim proceed; a hard lock at driving speed, not a warning, fixed Pokémon Go's crashes. The Swiss
   federation (2025) names XContest's "super flights of recent days" and WhatsApp groups as a pull onto strong days.
4. **The reward systems that last in dangerous, weather-bound pursuits are quiet ones.** FAI gliding badges (since
   1931), the Munro list, skydiving licences, park passports and Camino stamps: real milestones, no deadlines, earned
   over years, inside a training culture.
5. **Most accidents are pilot decisions and control, at launch and landing.** Equipment failure was 0.6% of incidents
   in a survey of 96,042 flights. Only 1 French pilot in 20 practised a reserve throw in 2024, and over 90% of fatal
   accidents in Swiss and European data involved no reserve throw or one too late. That is exactly where rewards help.
6. **Discovery should follow the pilot's own flying, never lock anything.** Evidence that level-gated unlocking helps
   is weak; hidden features are found about half as often, so safety features are visible from day one.
7. **Small known circles, not leaderboards.** About 127,000 pilots worldwide is too thin for global boards, and
   Garud's flights cannot be verified on the server. Tour groups and clubs are the right size, and cooperative goals
   work there.
8. **Memory is the most durable hook.** Spotify Wrapped and Swarm's life log outlasted badges. A season story and
   "on this day" memories cost little and carry no risk.

## 3. The game, as a pilot meets it

### 3.1 The trophy cabinet: three shelves

- **Craft** (skills and knowledge). Ground handling hours, reserve practice, both turn directions, centring better than
  your own baseline, planned approaches, learning-card units, instructor-signed licence and SIV items. Progress bars
  are allowed here because these are things worth chasing.
- **Judgement** (decisions, routines, honesty). Good Call (a logged no-go with a reason), Own Call (stood down when the
  forecast said yes, because of what you saw), Landed by Choice, Walked Down, Turnaround Time kept, Margin kept on
  arrival, Five-Point check done before every flight this season, Buddy Check, Limits Set and Reviewed, Season Opener
  done right, Back on Track after a scare, honest logging. Private, never compared. The rarest and most beautiful
  trophies sit here.
- **Journeys** (places, people, memories). Atlas passport stamps, countries, first-at-a-site memories, tour stories,
  anniversaries, and flying milestones (first thermal, first hour, first 50 km) noticed **afterwards** as a memory
  with the story of the flight. Nothing on this shelf is shown before it happens: no locked silhouettes, no progress
  bars, no "so close".

Every trophy says exactly what earned it. Titles describe what you did ("Thermalling: practised on 12 flights"), never
"Master" or "Ace" from hours.

### 3.2 The loops that bring pilots back

1. **Weekly "airtime or ground time".** Any one activity keeps the week: a flight that is not red, 20 minutes of ground
   handling, a card session, a gear check, a reserve drill, a site briefing, or a no-go logged with a reason. The count
   is "active weeks this season", not a streak. Empty weeks lose nothing; pausing (off-season, injury, travel) is one
   tap. An Oslo winter and a Kenya January are equally "active".
2. **The Good Call loop.** "I'm not flying today" on the go or no-go screen opens a short card: what I saw, what I
   decided, what I'll watch next time. The next evening Garud shows what the forecast and nearby measurements said, as
   learning, never as right or wrong. Capped at one a day and three a week, with a reason and a site, so it stays honest.
3. **Fly the Day, a sky-reading game.** Predict cloud base, thermal strength and wind for a site, on a flying day or a
   grounded one; Garud later compares the prediction with the forecast and, if you flew, with what it measured. It
   trains the skill behind every safe decision and works in any weather.
4. **Season goals the pilot chooses.** Three a season from a menu for their stage (for a new pilot: 10 top landings at 3
   sites with a coach, reserve practice, limits reviewed with an instructor). No countdown; unfinished goals roll over.
5. **Rainy-day mode.** On a red or unflyable day home turns generous: cards, a replay of a good past flight, a sky game,
   a gear task, the site's podcast episode, a simulated flight to try a feature.
6. **Collections that are safe by nature.** Cloud Atlas and Bird Atlas (photographed and named on the ground; the eagle
   brand fits the birds), site lore cards, wing anatomy cards. This gives the Pokémon "collect them all" feeling with no
   reason to fly anywhere.
7. **The wing as a buddy.** The wing has a life in the app: hours, sites, repack and line-check dates. Looking after it
   is the game (Reserve Ready, Gear Care).
8. **Your season in flight.** An end-of-season story (sites, hours, best moments, what improved, the good calls) and
   gentle "on this day" memories, shareable as an image.
9. **Human recognition.** A guide's or instructor's "good judgement" note on a pilot's flight or no-go day, shown in the
   logbook and the licence PDF. The strongest safe reward there is, and it fits the owner's role.

### 3.3 Discovery, the Pokémon Go part

Every feature works from day one and a "show everything" list exists. Discovery only decides **what is introduced,
and when**, at the moment the pilot's own data makes it useful, always on the ground, one introduction at a time at
most once a day, shown as a "New for you" card under the home tiles and a small green "New" mark on a tile.

- **Never hidden, introduced on the first run:** SOS, crash detection, live tracking, go or no-go, readiness,
  currency, weather, the pre-flight check, airspace and terrain, vario sound, hold to land.
- **Introduced through use (examples):** debrief findings, replay and share card after the first real flight; thermal
  replay and centring after the first flight with a thermal; the thermal assistant offered "for your next flight" and
  tried first in the simulator; monthly stats after flights in two months; stress map after the first strap flight;
  fear and confidence trend after five rated flights; XC score after the first flight with real free distance; tasks
  and final glide after the first cross-country or for XC-level pilots; flight pages after three flights; low-power
  mode after a flight that drained the battery fast; site guide and the new-site check before a first flight at a new
  site; currency and the return plan after a long gap.
- **In-flight features are discovered in the simulated flight,** never by prompts in a real one.
- A field-guide page fills as the pilot tries features on the ground. Filling it never needs a real flight.

### 3.4 Learning cards, the Duolingo part

- **Placement at sign-up, about three minutes:** declared level, federation rating, hours and flights (read from
  imported IGC files when there are any), then a 12-question adaptive quiz. Five levels (student to expert), eight
  domains (weather, wing and aerodynamics, technique, emergencies, air law and airspace, gear, decisions and human
  factors, sites and XC). Safety-critical units are never skipped, whatever the level.
- **Adapts from the pilot's flights:** the first thermal flight brings the thermalling unit forward, a collapse-like
  moment the active-flying cards, a new site that site's briefing pack, a long layoff a refresher, a new wing the gear
  unit, a go or no-go reason the matching weather cards. Always suggestions on the ground, never a nudge to fly.
- **Sessions of 2 to 3 minutes,** 5 to 7 cards, offline, stop at any card. No hearts, no energy, no leagues; mistakes
  cost nothing (Duolingo itself dropped hearts in 2025). A weekly goal, not a daily streak. Never available while Garud
  is armed or recording.
- **Eleven card types,** including scenario cards ("you are 300 m below launch and the wind picks up: what now?")
  answered by a panel of experts from the podcast, sky photos, airspace side views, diagrams, order-the-steps, estimate
  cards, site briefings, podcast clips, and cards built from the pilot's own debrief.
- **Memory engine:** FSRS-6, the open algorithm Anki now uses, in pure Kotlin on the phone. Safety-critical cards are
  kept at 95% recall, core cards at 90%.
- **Quality:** every card carries its sources, author, reviewer, review date, level and region; safety-critical cards
  need two reviewers; a "Report this card" button; remote updates and a kill switch the way the site guide already
  updates. About 380 cards cover everything; the first release needs 150, about 6 to 8 weeks of part-time drafting
  (owner with Claude, from cited sources) and review by 6 to 10 instructors and podcast guests. Federation question
  banks cannot be copied without permission.

### 3.5 Tours, podcast and the Atlas brand

- **Atlas passport:** a stamp per Atlas site (Kerio Valley, Bir Billing, Panchgani and later destinations), by
  coordinates, never the editable site name. Each stamp carries the briefing, the site's podcast episodes and "Fly it
  with the Atlas". Old IGC files from past trips stamp it on import, so tour alumni see their trip at once. A site added
  to `web/sites/atlas.json` extends the passport without a build. A "where you have flown" map on the ground map.
- **Tour quests with a ground route:** arrival briefing, landing fields walked, local rules, the site's episode,
  ground handling with the guide, a theory evening, "rest day well used". Nothing depends on flying a given day. The
  guide can hand the group a site card pack before the trip, and gets a "no flying today" or "local only" switch.
- **Group goals, cooperative only:** the guide picks from a fixed list (group hours, everyone flies N sites); a small
  numbers-only group board in Supabase, names shown only if a pilot opts in, deleted with the group.
- **End-of-tour recap** on each phone: flights, hours, sites, stamps, best moment, a share image with the Atlas name,
  and a testimonial link, which fixes the missing testimonials noted in the brief.
- **Episodes are never locked;** they are the owner's marketing, so they appear as "listen to the episode about this
  site" on stamps and cards. One newsletter link on the passport screen (Garud collects no email).

## 4. The safety rules (non-negotiable)

Full rules with reasons: report 02 section 2 (23 rules) and report 03 section 3 (27 rules). The core:

1. **Nothing in the air.** From arming to landing the game is silent: no sound, voice, pop-up, progress, "best in
   reach" or ghost race. The live XC score stays a plain instrument. A unit test scans the code to enforce it. Trophies
   appear only after the "How did it feel?" card.
2. **Decision screens stay reward-free.** Go or no-go, readiness, pre-flight check and Start show no game items.
3. **A red hour earns nothing.** Every flight is judged afterwards against the forecast for its take-off hour (also for
   imported flights, from Open-Meteo's archive). "Close to a limit" earns Craft and Judgement items only.
4. **Limits are not a lever.** For the game, a flight is judged against the personal limits as they stood 72 hours
   earlier, capped by a ceiling for the pilot's stage, so nobody loosens limits on launch to earn something.
5. **Stage, licence and currency decide what exists.** No XC items for students; while a season or new-wing flag is
   active only the "return done right" path counts; no manoeuvre items outside a logged SIV course or instruction.
6. **A no-go counts as much as a go.**
7. **Never reward risk-linked numbers:** maximum altitude, height above ground, cloudbase, climb rate, sink, G, bank,
   speed, wind strength, lowest save, late landings, flights per day, consecutive days, wing upgrades, "hard site" routes,
   records.
8. **No streaks that need flying, nothing to lose, no deadlines,** no time-limited flying events, no "first to fly".
9. **No leaderboards or comparisons** with other pilots on any flight number.
10. **No random rewards, no near-miss messages, no money near the game** (nothing to buy, no paid freezes or boosts).
11. **Honesty never costs.** Logging a scare, collapse or reserve throw never blocks or removes a reward; low readiness
    answers never reduce what a flight can earn. Nothing rewards an "incident-free record".
12. **Sample, demo, simulated and mock-location flights never count.**
13. **One switch turns the whole game layer off** (or to "learning only"); notifications only for what the pilot caused
    or asked for, quiet hours on by default, never "go fly" or guilt.
14. **Extra protection for students and under-18s:** social features off, the game about learning.
15. **Every game feature can be switched off remotely,** and is watched with safety measures, not time in app.

**How we will know it works:** more flights with a pre-flight check and a debrief, more go or no-go decisions logged
either way, the gap between self-rating and data narrowing, returning pilots doing the return steps, ground activity in
grounded weeks. **Warning signs** we watch: flights on the pilot's own no-go days, flights outside their own limits, a
short "Did anything push you to fly today?" question after landing. Daily users, time in app and streak lengths are
never targets.

## 5. What Garud must fix first (found by the research)

The fit report found numbers that a game, and the logbook already, cannot trust today:

- **Airtime adds every take-off and landing pair,** so a car drive after landing can count as flying. This already
  inflates logbook and gear hours.
- **The XC score covers the whole recording,** so a drive home can be scored.
- Track length counts every circle; best climb is one sample; nothing flags a faked (mock) GPS location; the go or
  no-go verdict is not saved with the flight; ground habits (pre-flight check, breathing) leave no record.

These fixes go in the first game wave (G0) and are worth doing even without the game.

## 6. Ranked plan, in waves

| Wave | What | Size |
|---|---|---|
| **G0 Foundations** (one builder, like Wave 0) | Verdict saved with every flight and judged afterwards; plausible flight segments (fixes airtime and XC over car drives, with "cut the recording here"); mock-location flag; log of ground habits; tour tag on flights; the game engine (rules as data, safety lint test, silent at first, a plain list in Settings to check what it found) | L |
| **G1 Trophies, passport and discovery** (three builders) | Progress hub replacing the three pills on home (trophies, passport, cards, confidence, SIV log, licence, stats); the three-shelf cabinet; Good Call and the other judgement items; weekly airtime or ground time; season goals; Atlas passport with the map and import stamps; discovery cards, "New" marks and the "Everything Garud can do" list; season story and share images | 3 x M |
| **G2 Learning cards** (three builders, content in parallel) | Card model and remote updates; Learn screen and sessions with FSRS-6; placement at sign-up; flight triggers; first 150 reviewed cards; Fly the Day sky game; Cloud and Bird Atlas | 3 x M, content L |
| **G3 Tours** (two builders) | Group goals and board (Supabase, with the owner present for the migration); tour quests; guide's "no flying today" switch; end-of-tour recap with testimonial link; Buddy Check between two phones | L + M |

**Kenya-ready subset (tours from 18 Jan 2027), if wanted:** the verdict line on the debrief, the tour tag, the Atlas
passport and the end-of-tour recap, without discovery or cards; plus 20 paper or web cards and the Kerio Valley pack
tried with the first group. Caution from the committee: no test report has come back on any build since 0.1.16, and
the game reads data not yet checked on real flights, so its thresholds should be tuned after the first real flights.
None of it runs in the air.

## 7. Decisions for the owner

Suggested defaults in brackets. The ones needed before G0 starts are marked *.

1. * **Approve the principle:** reward judgement, learning, places and memories; no rewards for flying outcomes as
   targets, no flying streaks, nothing in the air. [Yes]
2. * **Which waves, and whether to do the Kenya subset first.** [G0 then G1; Kenya subset only if his test report on
   0.1.53 comes first]
3. **Stage ceilings** for the game's judgement. [USHPA P2 limits for new pilots, P3 for XC pilots]
4. **The 72-hour freeze** on limit changes for the game. [72 hours]
5. **Imported flights:** earn nothing except history stamps and Journeys memories, or count fully? [History only;
   imports older than 92 days are history]
6. **Flights whose conditions stay unknown:** earn Craft and Judgement items only? [Yes]
7. **Mirror the FAI badges** (Bronze, Silver, Gold, Diamond style) as unofficial memories? [No for now]
8. **Competition flights:** logged only, no trophies? [Yes]
9. **Tour guides get** the "no flying today" and "local only" switch, and see Buddy Checks. [Yes]
10. **Tour board:** pilots' names visible to the group only if each opts in. [Yes]
11. **Passport art:** plain emblems first, or one Canva illustration per destination? [One Canva illustration each]
12. **Newsletter link** in the passport screen: he gives the sign-up URL. [Yes]
13. **Learning cards approach:** FSRS-6, five levels, eight domains, weekly goal, no hearts or leagues. [Yes]
14. **Who reviews cards and quests:** report 04 suggests Urs Haari, Helmut Schrempf, Ivelin Kalushkov, Dr Matt Wilkes,
    Jigish Gohil, Vistasp Kharas, Nikolay Yotov, plus one BHPA and one DHV instructor. He confirms the names (the
    episode details came from public directories) and whether episode transcripts may be used for drafts.
15. **What reviewers get.** [Named credit with a link, a small fee per 25 cards]
16. **Where card drafts live,** since the Garud repository is public. [A private content repository; only approved
    cards published]
17. **Air law packs order.** [EU and UK, then India and Kenya for the tours, then the US]
18. **Free or paid.** [Trophies, passport and the core deck free; safety-critical cards always free]
19. **Before public release:** a lawyer and an insurer look at the cards and the game (the ENK gives no liability
    shield). [Yes]

## 8. Where the details are

- Products, patterns, 10 ideas to borrow and 10 never to copy: report 01, parts 2 to 4.
- The 23 design rules, the use/ban table of 30 reward types, the discovery moments map, the measures: report 02,
  sections 2 to 5.
- Milestones per stage, accident evidence, the 27 safety rules, every trophy graded green, amber (with conditions) or
  red, 16 judgement ideas: report 03, sections 1 to 5.
- Curriculum by level, placement, 22 draft example cards, review workflow, data model, phased plan: report 04.
- Data inventory, number traps, discovery table, architecture, files that change, Supabase sketch, effort: report 05.
