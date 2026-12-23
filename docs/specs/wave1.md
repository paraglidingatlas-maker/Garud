# Wave 1: before the Kenya tours (design note)

Written 23 Dec 2026, chat 4. Implements B1 to B6, I1, S1 and P2 in `docs/ROADMAP.md`. Target: build on the owner's
phone by 10 Jan 2027. Builds on Wave 0 (`docs/specs/wave0.md`): settings store `data/Settings.kt` (`Prefs`), router
(`ui/Router.kt` + one line in `ui/Screens.kt` per screen), flight file v2 (`data/FlightFiles.kt`: `FlightNotes`,
`SelfRating`, `VoiceNote`, `FlightStore.saveNotes/loadNotes`), events (`FlightRecorder.events`, `FlightEvent`),
speech (`Speech.say(text, priority, key)`), units (`ui/Units.kt`, `LocalUnits`).

Rules for every agent: own your new files; touch shared files (`HomeScreen`, `DebriefScreen`, `Screens.kt`,
`Router.kt`, `Settings.kt`, `LiveScreen`) only with small, clearly separated additions so the lead can merge five
branches. New settings fields go at the end of `Prefs` with defaults and are read and written like the existing ones.
Pure logic in plain Kotlin with JUnit tests. Bento look, light and dark, British spelling, no em-dashes. Science rules
(brief section 6): compare with the pilot's own baseline, say how confident, coach on the ground, not in the air.
No health claims: "pulse" and "stress (from pulse)", never diagnosis.

## Agent A: body in the debrief (B1, B4)

**B1 Stress map.** `data/Stress.kt` (pure): per-second stress index from pulse relative to the pilot's own baseline:
baseline = resting pulse from settings if set, else the 10th percentile of pulse across his last 10 real flights,
else this flight's own 10th percentile (confidence then "low"). Index 0 to 1 = (pulse - baseline) /
(max(maxHr setting or 220 - age or 190) - baseline), clamped, smoothed 15 s. Correct for climb effort only lightly:
subtract a small term for altitude above 2500 m (pulse rises about 1 bpm per 300 m; documented as an estimate).
Five tensest moments: top 5 local peaks at least 60 s apart, each with time, pulse, altitude, what was happening
(phase from events: climbing, gliding, landing approach, take-off). On the debrief: track on the map coloured from
calm (blue) to tense (red) with a legend, the 2D altitude chart coloured the same, and a "Tensest moments" tile
listing the five; each opens the moment in the Finding view (extend `Screen.Finding` or add `Screen.Moment(id, tMs)`).
No strap: the tile says "No pulse on this flight. Pair a strap to see where you tensed up." Confidence line on the tile.
Tests: baseline choice, index maths, peak picking with spacing, no-pulse case.

**B4 Self-rating after landing.** When a real or simulated flight is saved, the debrief opens with a "How did it
feel?" card on top: stress, confidence, fatigue, each 1 to 5 (big tap targets), optional one-line note, Save or
Skip. Saved in `notes.json` (`SelfRating`). Afterwards the card shows the rating against the data: "You rated stress
2 of 5. Your pulse said 4 of 5 (tense for 12 min)." Self-awareness gap = rated stress minus measured stress (both on
1 to 5; measured from the share of time with index above 0.6 and the peak). Over flights: a small line on home's
logbook or debrief "Your ratings match your pulse on 6 of the last 8 flights" once there are 3 rated flights with
pulse. Tests: mapping of measured stress to 1 to 5, gap, the matching count.

## Agent B: before launch (B2, B3)

**B2 Readiness check** `ui/ReadinessScreen.kt`, `data/Readiness.kt` (pure). Opened from the home Readiness tile and
a "Check readiness" action. Steps, each skippable: (1) sleep self-report: hours (slider) and quality 1 to 5;
(2) reaction test, 60 s: tap when the screen turns orange, random gaps 1.5 to 4 s, false starts counted, result =
median reaction ms and lapses (over 500 ms); (3) resting pulse and variability: 60 s sitting still with the strap
(RMSSD from intervals; skipped with no strap, or invented in demo mode and marked "sample"); (4) result. Baseline:
stored history of checks (`files/readiness.json`), each part compared with the pilot's own median of the last 14
checks; fewer than 5 checks = "Building your baseline (3 of 5)" and confidence low. Result: a 0 to 100 score from
the parts that were done, each part shown as better / usual / worse than usual, and one focus point picked by rules
(slow reactions: "Keep the first flight short and simple"; low variability or high pulse: "Do the breathing
routine before launch"; poor sleep: "Pick a calm window and land early"; all usual: "Normal day. Fly your plan.").
The home Readiness tile shows today's score (or a dash) instead of the sample number when demo mode is off.
Tests: reaction stats, baseline median and confidence, score from partial parts, focus rule order.

**B3 Breathing routine** `ui/BreathingScreen.kt`: 4 in, 4 hold, 6 out, for 2, 3 or 5 minutes; a growing and
shrinking circle, phase word and count, soft tick sound and short vibration at each phase change (both switchable),
screen kept on; live pulse if a strap is connected, showing the start and end pulse. From home (the existing "Calm
down" tile opens it) and from the readiness result. Pure timing in a testable class.

## Agent C: voice in the air (I1, B6)

**I1 Voice announcements** `record/Announcer.kt` (pure rules) feeding `Speech.say`. When voice is on, every N
minutes (setting) a ROUTINE line built from the chosen items: altitude ("Two thousand four hundred"), average climb
over the last thermal or 30 s ("Climbing one point eight"), goal ("Goal twelve kilometres, arrive two hundred
above" or "...two hundred short") using `data/Glide.kt` goal maths, wind ("Wind fifteen from west"). Units from
settings; numbers rounded for speaking (altitude to 50 m or 100 ft, climb to 0.1). EVENT lines on events: thermal
left with gain ("Gained four hundred"), and "In reach of goal" once when the goal comes into reach. Quiet-in-climb
already handled by the queue. Number words: let TTS read digits; just format them well. Tests: line building per
unit system, rounding, interval timing with a fake clock, goal-in-reach once.

**B6 Fatigue and drinking reminders** `record/Reminders.kt` (pure) using settings already in `Prefs` (drinkOn,
drinkEveryMin, fatigueOn, fatigueAfterH). Drink: every N minutes of airtime, ROUTINE "Drink". Long climb at altitude:
above 3000 m for more than 20 minutes, once, "High for twenty minutes. Drink and check your hands are warm."
Fatigue: after N hours airtime, then every 30 min, "Two hours flown. Check how tired you are." Each also shown as a
short banner on the live screen for 10 s (small, at the top, not covering the vario). Off by default (settings
already). Tests with a fake clock.

## Agent D: after landing (B5, S1)

**B5 Voice note on landing** `record/VoiceNotes.kt`, UI in the debrief. After landing (and on the debrief of the last
flight), a "Record a voice note" button: records up to 20 s with `MediaRecorder` (AAC in .m4a) into the flight's
folder, pinned to a moment (default the landing; or chosen from the finding view "Add voice note here"). RECORD_AUDIO
permission asked only when the button is first used, with a one-line reason; refusal handled without nagging.
Debrief: voice notes listed with time and a play button (MediaPlayer), delete. Pins shown on the chart. Stored in
`notes.json` (`VoiceNote`). Tests: notes json round trip with voice notes (pure parts).

**S1 Retrieve mode** `ui/RetrieveScreen.kt`, `data/Retrieve.kt` (pure text). After landing, the debrief of the last
real flight (and home's "Just landed" layout) shows a "Send to retrieve" button: opens the messaging app (SENDTO
smsto, as SOS does) or WhatsApp-capable share sheet with: "Landed safely at 14:32. [place name if near a saved place]
Position: lat, lon. Map: https://maps.google.com/?q=lat,lon. Altitude 1420 m. Sent from Garud." Retrieve contact from
settings (name, number; "Same as SOS contact" button); if none, the screen asks for one. Also "Share position" (any
app) and a copy button. In a simulated flight the text starts "TEST ONLY". Garud never sends anything itself. Tests:
message text, nearest saved place within 1 km, number cleaning (reuse `Sos` helpers).

## Agent E: gear (P2)

**P2 Gear log** `data/Gear.kt` (pure), `ui/GearScreen.kt`, opened from settings (Wing section) and a home tile
"Gear". Items: wing (from settings), harness, reserve (make, model, date packed), with hours from the logbook: real
flights only (not samples), wing hours = hoursOffset + sum of airtime since the wing was entered. Reserve repack due
every 180 days (setting), line check every 100 hours or 2 years for the wing, harness check yearly; status "Due in
23 days" / "Overdue" in orange. Home tile shows the next due item. Stored in `files/gear.json`. Tests: hours sums
(demo flights excluded), due dates, overdue.

## Gates

Each agent: unit tests, `gradle -q testDebugUnitTest assembleDebug lintDebug` clean, Paparazzi screenshots (light and
dark) of each new or changed screen copied to the scratchpad folder the lead names, then Paparazzi removed. Then a cold
review agent over the merged wave; must-fix items fixed before the build goes to the owner.

## Decisions made while building (23 Dec 2026)

### Agent C (I1, B6), branch wave1-c
- Climb item: in thermal 30 s average; outside, last thermal's average ("Last thermal 2.1").
- Goal words: "Goal N km, arrive H above" / "H short" / "out of reach"; heights without unit word.
- "Gained" only for gains of 100 m or more.
- "In reach of goal": arrival >= 0 for 15 s, only after being out of reach since take-off; reset on goal change.
- Drink = ROUTINE; high-altitude and fatigue = EVENT. High-altitude reminder controlled by drinkOn; resets below 2950 m.
- Minimums: drink interval 5 min, fatigue 0.25 h. One feed (record/VoiceFeed.kt) calls Speech.say.
- Known: routine lines can be dropped by the queue in long strong climbs (banner still shows).
### Agent B (B2, B3), branch wave1-b
- Reaction: no tap in 1.5 s = miss (1500 ms, a lapse); false start restarts the wait.
- Scoring: step sizes sleep 1.5 h / 1.5 quality, reaction 12% of usual median (-0.3 per extra lapse), pulse 6 bpm, variability 25%. Better/worse beyond 0.35 step. Part score 70 + 30 x change (10 to 100); overall = mean of parts done; ordinary day 70.
- Starting values before a baseline: sleep 7 h, quality 3, reaction 330 ms, 1 lapse; pulse and variability "usual".
- Confidence: low < 5 earlier checks, medium 5 to 9, high 10+. Medians over last 14.
- Demo checks saved with pulse/variability marked sample and excluded from baseline. All-skipped check not saved.
- Breathing rounded to whole breaths (2 min = 9 breaths). Tick: system beep; vibration via touch feedback (no permission). Breathing options in SharedPreferences breath.* keys.
- FlightRecorder gains a `beats` flow (intervals outside a flight). READY and BREATHE tiles open the new screens.
### Agent A (B1, B4), branch wave1-a
- Baseline: resting pulse setting (30 to 120), else 10th percentile over up to 10 earlier real flights (needs 600+ pulse samples), else this flight's own. Max: setting, else 220 - age, else 190; span at least 20 bpm. Smoothing centred 15 samples.
- Moments: top 5 local peaks (highest within ±30 s), at least 60 s apart. New Screen.Moment(id, tMs) and ui/MomentScreen.kt.
- Phases: take-off = first 60 s after take-off; landing approach = 3 min before landing; climbing = inside thermal in/out.
- Confidence: low (<80% samples with pulse, own-flight baseline, or <3 past flights), medium otherwise; no "high" yet.
- Measured stress 1 to 5 = max(time-share level, peak level - 1); share above 0.6: <2/8/20/40%; peak <0.4/0.6/0.75/0.9. Match = within one step; count over the last 8 rated real flights with pulse; shown on the debrief.
- Card asks for flights within 12 h; Skip writes `rating-skipped` file. Colour scale blue to violet to red.
- To watch on real flights: typical pulses may show mostly blue.
### Agent D (B5, S1, P2), branch wave1-d
- Voice notes: voice-<pinMs>.m4a, AAC 64 kbps, 20 s; default pin = landing event, else last fix. Pins on a small chart in the voice notes card. Record and Send to retrieve on the newest flight; "Add voice note here" on the finding view. RECORD_AUDIO asked on first tap.
- Retrieve: position and altitude from the last fix, time from landing; "Near <place>" within 1 km; "TEST ONLY." for sample and simulated flights. Contact defaults to the name "Retrieve".
- Gear: home row (not a Bento tile) with gear and, on Just landed, Send to retrieve. Repack interval (90/120/180/365, default 180) in gear.json. Wing hours by wing name; a new named wing starts the count. Line check 100 h or 2 years. Orange within 30 days or 10 h.
- Lead merge: Stress types renamed StressBaseline / StressConfidence (clash with Readiness).

## Review fixes (23 Dec 2026)

Routine voice lines now fall on a grid from take-off (every N minutes of airtime), so jittery GPS fixes no longer push
them later. "Drink" is an EVENT with a 60 s time-to-live, so neither the 20 s routine gap nor quiet-in-climb drops it; a
routine line due within 20 s of a drink is pulled forward and said with it as one line ("2400. Climbing 1.8. Drink").
Changing the voice, drink or fatigue interval mid-flight restarts the count at the next multiple of the new interval
(no backlog, never silenced). Any arrival below the goal is "N short" (at least 10), never "arrive at goal height". The
voice uses the fix's own sample time. The reminder banner now takes the status row's slot (SOS stays visible) for its
10 s, so the vario never moves or shrinks, and a banner older than 10 s is not shown again after a rotation. Gear:
editing the wing name keeps its hours and line check; the gear screen asks "Is this a new wing?" (Yes, start counting
from now / No, just rename) and the home gear tile says "New wing?" until answered. Gear hours count take-off to
landing where the flight has events, else the whole recording. Gear, readiness and "newest flight" reads happen off
the main thread. notes.json is written atomically, every read-modify-write under one lock. "Send to retrieve" and
"Record a voice note" show on the newest flight of the same kind (real, or sample/simulated). A rated flight's debrief
keeps the airtime summary on top with the rating card under it; "Share IGC track" is no longer an orange button. A
voice note stopped by the 20 s limit is kept even if the recorder's stop() throws, as long as the file is not empty.
