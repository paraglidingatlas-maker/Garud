# Game layer research 02: the psychology of motivation and progression, and its ethics

Committee report for `docs/GAME_CONCEPT.md`, written 24 December 2026 (chat 11). One of five independent reports; the lead
merges them. Angle: what the science of motivation and progression says, and where the ethical lines sit for a dangerous,
weather-bound sport. Nothing here is built. It has not been reviewed by a psychologist or an instructor.

**Evidence labels used throughout**

- **Strong:** meta-analyses, or several well-run experiments that agree.
- **Moderate:** a few good experiments or a large field study, with caveats.
- **Weak:** single small studies, correlational or qualitative work, company blog figures, case reports, journalism.
- **Practitioner view:** an industry framework, not tested as such.

Effect sizes: *d* and *g* are standardised differences (about 0.2 small, 0.5 medium, 0.8 large; a negative value here
means less of the behaviour). *r* is a correlation. "n.s." means not statistically significant. References are numbered
at the end.

---

## Summary

1. **Translate "addictive" as "rewarding to come back to".** Clinically, addiction means impaired control, rising priority
   over everything else, and carrying on despite harm [101, 102]. In a sport where pressure to fly is a known accident factor,
   compulsion is a defect, not a feature. The target: pilots open Garud because it makes their flying better, their decisions
   sounder and their memories richer, and they put it down easily when the sky says no. The evidence suggests this is also
   the design most likely to keep pilots for years: autonomous motivation predicts long-term adherence, while reward-driven
   effects fade.
2. **The sky already supplies the slot machine.** Great days are rare and unpredictable, which is the reward pattern that
   produces the strongest "wanting". The game layer must not add a second pull towards launch. It should add meaning,
   mastery and memory around flights.
3. **Do not pay pilots in trophies for flying.** Expected rewards for an activity people already love reduce their later
   free choice of it (*d* = -0.68 for initially interesting tasks; trophies count as such rewards). Recognition that comes
   unexpectedly does no harm (*d* = 0.01), and rewards for dull tasks do no harm. So: reward the dull, safety-positive
   routines, and notice flying milestones only afterwards.
4. **Goals in the air raise risk.** A goal works as a reference point: being short of it feels like a loss, and people take
   more risk to avoid losses. Leaderboards act like very hard goals. A pilot 4 km short of a "100 km" trophy, or one place
   off a site's top spot, is in exactly that zone.
5. **The accident literature names the same mechanisms:** "get-there-itis" and external pressures (FAA), plan continuation in
   about three quarters of tactical decision errors in crew-caused airline accidents, 56% of Everest deaths above 8,000 m on
   the way down from the summit, and the commitment, scarcity and social-proof traps in avalanche accidents.
6. **Industry has already had to retreat.** Pokémon GO raised crashes near PokéStops; Snapchat's Speed Filter led to a
   negligent-design case and was removed; Strava hides leaderboards on hazardous segments and gives no achievements on them.
7. **Flight streaks are the most dangerous mechanic available and should be banned outright,** including "flyable-day"
   streaks. Loss aversion (losses weigh about twice as much as gains), streaks becoming goals in themselves, and quitting
   after a break are all documented, and weather makes grounded weeks certain.
8. **What lasts is autonomy, competence and relatedness.** Autonomous motivation predicts long-term exercise adherence;
   gamification effects are small and fade (Pokémon GO's step boost was gone by week 6).
9. **Reward getting better and deciding well:** checks, debriefs, honest reporting, ground skills, learning, and no-go
   decisions, with a no-go counting as a win. Compare pilots only with their own past (the brief's rule 1, section 6).
10. **Nothing from the game layer in the air,** in line with the brief's rule 5.
11. **Discovery is an invitation on the ground, never a lock.** Hiding navigation roughly halves discoverability; safety
    features are visible from day one; in-flight features are discovered in the simulated flight.
12. **Measure value and safety, not time:** guardrails such as flights on the pilot's own no-go days and flights outside
    their own limits, a "did anything push you to fly?" check, and a passion questionnaire; every feature ships behind a
    switch.
13. **Regulation is moving the same way.** The EU's proposed Digital Fairness Act (11 November 2026) would require easy
    off-switches for features designed to encourage compulsive use, and names "penalties or lost benefits" for not engaging.
    Building to that standard now costs little.

---

## The key tension: what "addictive" should mean for Garud

The owner asked for the game layer to be "the most addictive and fun". The research below supports a precise translation:

> **Deeply engaging and rewarding to come back to, without compulsion, and never a reason to fly.**

**Why not "addictive" in the literal sense**

- The WHO's ICD-11 defines gaming disorder as impaired control, increasing priority over other interests and daily
  activities, and continuation or escalation despite negative consequences [101]. Griffiths' components model lists
  salience, mood modification, tolerance, withdrawal, conflict and relapse [102]. Every one of these is harmful by
  definition. "Continuation despite negative consequences" in paragliding means flying when one should not.
- The brain's "wanting" system (dopamine-driven incentive salience) can grow without "liking" growing with it [46]. Cues,
  uncertainty and threatened losses build wanting. That is how a product can be used more while being enjoyed less.
- Extreme sports already produce craving, low mood and loss of interest in other things when people cannot do them
  (8 rock climbers interviewed; weak but plausible) [19]. For a pilot, the danger point is the grounded spell followed by
  a marginal flyable day. An app that turns up wanting during grounded spells raises the pressure on exactly that day.
- Obsessive passion leads to rigid persistence in dangerous conditions; harmonious passion does not (section 1.4).

**What good pull looks like.** Four kinds of pull are both safe and lasting:

1. **Mastery made visible:** "I am getting better, and I can see how."
2. **Meaning and memory:** "My flights, places, people and stories are kept, and they come back to me."
3. **Belonging:** "My tour group, my club, my mentor, the Atlas community."
4. **Usefulness:** "It makes tomorrow's decision easier and today's flight clearer."

**Five tests for any proposed game feature** (suggested for the concept document):

1. Could it ever make someone launch, or keep flying, when they otherwise would not? If yes, drop it.
2. Does it work as well in a month with no flying?
3. Does it make a flight better or a decision safer, or does it only make Garud opened more often?
4. Can the pilot switch it off and lose nothing?
5. Would the owner be happy for a pilot's family to read exactly how it works? (An adaptation of the "golden rule of
   persuasion" [89].)

**Language.** In the concept document and in public copy such as the Play listing, use "rewarding", "motivating" and "keeps
you coming back". Avoid "addictive".

---

## 1. Findings by topic

### 1.1 Self-determination theory: autonomy, competence, relatedness

**What the research says**

- Self-determination theory (SDT) holds that motivation lasts when an activity satisfies three needs: autonomy (it is my
  choice), competence (I am getting better and can see it) and relatedness (I am connected to people who matter).
  Motivation runs from controlled (rewards, guilt, pressure) to autonomous (values, interest).
- Games: four studies found that enjoyment and continued play are explained largely by need satisfaction; this produced the
  PENS measure used in games research [11].
- Exercise: a review of 66 studies found consistent links between autonomous motivation and exercise; intrinsic motivation
  predicted long-term adherence better than other forms [12].
- Interventions: a meta-analysis of 73 experimental SDT studies in health found small-to-medium effects; rises in autonomous
  motivation (not in controlled motivation) went with better health behaviour [13].
- Choice: a meta-analysis of 41 studies found that giving choice raises intrinsic motivation, effort, performance and
  perceived competence; the effect was strongest with 2 to 4 successive choices and weaker when a reward followed the
  choice [14].
- Design: the METUX model applies SDT to technology at five levels (adopting the app, the interface, the task, the
  behaviour it supports, and the person's life) [15].

**Strength.** Strong for the general pattern; the causal evidence from interventions is moderate.

**For Garud.** The app already serves all three needs: competence (debrief findings, trends against the pilot's own
baseline), autonomy (personal limits are the pilot's own), relatedness (tour mode, retrieve, Atlas episodes). The game layer
should strengthen these. Nothing in it should be controlling: no pressure, guilt or "you must".

### 1.2 Rewards and the overjustification effect

**What the research says**

- Classic study: preschoolers who drew in order to earn an expected "Good Player" award later chose to draw less in free
  time; children who received the same award unexpectedly did not [5].
- Meta-analysis of 128 experiments [1], summarised in [1b]. Effects on later free-choice behaviour:

| Reward | *d* | Note |
|---|---|---|
| All rewards | -0.24 | Varied a lot by type |
| Verbal reward (positive feedback) | +0.33 | +0.43 for students; +0.11 (n.s.) for children |
| Positive feedback given informationally | +0.66 | "Here is what you did well" |
| Positive feedback given in a controlling way | -0.44 | "Good, that is what you should do" |
| Tangible rewards | -0.34 | Explicitly includes "symbolic rewards, such as trophies and good player awards" |
| Tangible, unexpected | +0.01 (n.s.) | Given after the fact, not announced |
| Tangible, expected | -0.36 | |
| Not tied to doing the task | -0.14 (n.s.) | |
| For taking part | -0.40 | |
| For completing | -0.44 | |
| For performance | -0.28 | Worse when the reward signals less than the best |
| Initially interesting tasks only | -0.68 | 11 studies that used both kinds of task |
| Dull tasks only | +0.18 (n.s.) | Nothing to undermine, but no gain in interest either |

- The undermining was at least as strong when measured a week or more later [1b].
- Rebuttal: Cameron and Pierce argued that rewards for low-interest tasks increase later motivation and that
  performance-linked rewards often do no harm [2, 2b]. The two camps agree more than their titles suggest: both find little
  harm for dull tasks; the dispute is mainly about performance rewards and how to pool studies.
- Bigger picture: across 183 studies and 212,468 people, intrinsic motivation predicted the *quality* of performance
  (correlations of .21 to .45) and incentives predicted *quantity*; intrinsic motivation mattered less where incentives
  were tied directly to performance [3].
- Brain: paying for performance on a game reduced later free play and reduced activity in reward-valuation areas
  (striatum, prefrontal cortex) [4].
- Economics: a fine for late pick-up at Israeli day-care centres increased late arrivals, which stayed high after the fine
  was removed [9]; paying blood donors cut women's donation rate from 52% to 30%, and letting them give the payment to
  charity removed the drop [10]. Incentives change what an act means.
- Gamification: points, levels and leaderboards raised output in an image-tagging task but changed neither intrinsic
  motivation nor felt competence [7]. A 16-week course with badges and a leaderboard saw students' intrinsic motivation,
  satisfaction and sense of empowerment fall compared with the same course without them, with lower exam scores [8].

**Strength.** Strong that expected, contingent tangible rewards reduce later free choice of an already interesting
activity (large meta-analysis, replications, a neural correlate). The effect is smaller in adults than in children.

**For Garud.** Flying is about as intrinsically interesting as anything people do. A trophy "for flying X" sits in the
worst cells of the table: expected, completion-contingent, for an interesting activity. The same evidence offers two safe
routes: (a) recognition that comes after the fact, unannounced; and (b) rewards and informational feedback for the dull
but important tasks (checks, debriefs, gear care, theory), where there is no interest to spoil. For those tasks the real
goal is internalisation: helping pilots see why the routine matters to them.

### 1.3 Measuring can make fun feel like work

**What the research says.** Six experiments found that tracking an activity (walking, reading, colouring) increased how
much people did but reduced how much they enjoyed it and whether they kept going; framing the activity around learning
removed the cost [6].

**Strength.** Moderate.

**For Garud.** Not every flight needs numbers. Let a pilot mark a flight "just for fun" with a minimal debrief, and frame
metrics as learning ("what this flight shows") rather than output ("score").

### 1.4 Passion: harmonious versus obsessive

**What the research says**

- Harmonious passion is an activity freely woven into who one is; obsessive passion is an internal pressure to do it,
  often tied to self-esteem or social standing. Obsessive passion leads to rigid persistence [16].
- In Montreal, 59 recreational cyclists rated their passion in August. In February, 17 were still riding on snow and ice.
  Obsessive passion correlated *r* = .49 with winter cycling; harmonious passion *r* = .04; summer riding hours did not
  differ [16].
- Obsessive passion is linked to injury-related risky behaviour in dancers, through dependence on dancing [18], and to more
  injuries in runners.
- Autonomy-supportive surroundings foster harmonious passion; leaning heavily on the activity for identity, and others
  valuing it strongly, foster obsessive passion [17].

**Strength.** Moderate: a consistent pattern across activities, but samples are small and mostly correlational.

**For Garud.** Status, ranks and trophies that make a pilot's self-worth depend on flying more or further feed obsessive
passion, the kind that launches into bad conditions. The aim is harmonious passion: big days enjoyed fully, grounded days
accepted calmly. This can be measured (section 5).

### 1.5 Flow, difficulty curves, and the risk inside flow

**What the research says**

- Flow (Csikszentmihalyi) arises when challenge matches skill, goals are clear and feedback is immediate [108]. A
  meta-analysis of 28 studies found challenge-skill balance moderately related to flow, alongside clear goals and a sense
  of control [21].
- For learning tasks with right and wrong answers, a computational analysis found learning is fastest at about 85% success
  (a 15.87% error rate); the authors warn it was derived for simple tasks [22].
- Help that suits novices can hinder experts (the expertise reversal effect) [23].
- Flow and risk: in three studies with kayakers and climbers, flow went with lower risk awareness and, in one study, more
  risky behaviour, through raised self-efficacy; the link was stronger in less experienced people [20].
- How an experience is remembered is shaped mostly by its peak and its end [24].

**Strength.** Moderate for flow antecedents and for the flow-risk link; strong for expertise reversal; moderate to strong for
the peak-end rule.

**For Garud.** Use flow design where it is safe: the ground game (learning cards near 85% success, matched to level). In
the air, Garud should not try to engineer flow; the sky does that, and flow is when risk awareness drops. Make the debrief a
good "end" to the flight: one highlight and one learning point before the numbers.

### 1.6 Goal gradient and endowed progress

**What the research says**

- People speed up as a goal gets closer. Café customers bought coffee more often as a free coffee approached; a 12-stamp
  card with 2 stamps given free was finished faster than a 10-stamp card; the same pattern appeared in a music-rating
  site [25].
- Car-wash customers needing 8 washes completed the card 34% of the time when it was a 10-stamp card with 2 pre-stamped,
  against 19% for a plain 8-stamp card [26].
- Stack Overflow users increase activity as they near a badge threshold [27], though later work finds only a minority
  respond this way.

**Strength.** Strong; replicated in lab and field.

**For Garud.** These levers are powerful, which is why they must be kept away from flight outcomes: a progress bar towards
"100 km" is a goal gradient pulling a pilot onward in the air. Use them freely on learning and ground skills. Endowed
progress is honest when it credits real prior learning (a licensed pilot starts with the student modules done).

### 1.7 Goals as reference points: how goal pursuit raises risk and narrows attention

**What the research says**

- Goals behave like reference points: outcomes below the goal feel like losses, with loss aversion and diminishing
  sensitivity [28].
- Three experiments found specific, challenging goals consistently increased risky choices compared with "do your
  best" [29]. Once a goal is secured, people can also take more risk, a "cushion effect" [30].
- "Goals gone wild": narrow focus, distorted risk preferences, unethical behaviour, inhibited learning and reduced
  intrinsic motivation are systematic side effects of goal setting [31]. Goal-setting researchers dispute how common these
  are, not that they occur.
- On complex tasks still being learnt, learning goals ("try three ways to centre") beat outcome goals ("climb 1,000 m")
  [32, 33].
- An active, committed goal suppresses competing goals ("goal shielding") [34].
- Count goals change choices near deadlines: after Goodreads introduced a yearly reading challenge, December books became
  shorter than readers' other books (2.1% shorter before the challenge, 5.3% after), most of all on 31 December
  (37.8 million completions; working paper) [35].
- Leaderboards raised performance to the level of difficult or impossible assigned goals, as if people set themselves a
  target near the top [36].

**Strength.** Strong that goals raise effort; moderate that specific goals raise risk taking (consistent lab findings);
weak but very large-sample evidence on count goals near deadlines.

**For Garud.** A distance trophy is a reference point. Being short of it in the air is the loss zone, and goal shielding
pushes "land now" out of mind. Having reached it, the cushion effect can push for more. For skills still being learnt,
learning goals also work better.

### 1.8 Aviation and mountains: plan continuation, get-there-itis, summit fever, heuristic traps

**What the research says**

- The FAA's handbook defines get-there-itis as a disposition that "impairs pilot judgment through a fixation on the
  original goal or destination, combined with a disregard for any alternative course of action", and notes that "few pilots
  are immune" [37]. Its PAVE risk checklist names "external pressures" as "influences external to the flight that create a
  sense of pressure to complete a flight, often at the expense of safety" [37b]. Peer pressure is listed among operational
  pitfalls.
- In the NTSB's 1994 review of 37 crew-caused airline accidents, tactical decision errors contributed to 25; NASA's
  analysis found about three quarters of these were plan continuation errors, carrying on despite cues to change [38].
- Everest, 1921 to 2006 (14,138 mountaineers): of 94 deaths above 8,000 m, 56% happened on the descent from the summit and
  17% after turning back [39].
- Avalanche accidents (598 in one analysis, 715 in another): commitment to a goal, scarcity (untracked powder within reach),
  social proof and familiarity went with greater exposure to hazard, and avalanche training did not protect groups when
  these cues were present (one summary reports trained groups in familiar terrain taking on nearly twice the hazard of
  less-trained groups) [40]. The concepts have been criticised as loosely defined, and the data are retrospective.

**Strength.** Moderate overall: strong descriptive data, weaker causal inference.

**For Garud.** By the FAA's own definition, a game layer is an external pressure. It must avoid every named trap: no
time-limited events (scarcity), no public commitments (commitment), no group rankings (social proof), no goals in the air
(get-there-itis), and nothing that makes reaching the "summit" the point of a flight. Tours deserve special care: a paid trip
with a fixed number of days at unfamiliar sites, in a group, combines scarcity, commitment, unfamiliarity and social proof.

### 1.9 Outcome bias and near-miss bias

**What the research says.** People judge the same decision as better when its outcome happened to be good, even when they
say outcomes should not matter (five studies; a 2023 replication with 692 people agreed) [41]. Near-misses are read as
successes and lead to riskier later decisions [42].

**Strength.** Strong for outcome bias; moderate for near-miss bias.

**For Garud.** Rewarding distance, height or a completed task rewards luck and near-misses as much as skill. Recognise the
quality of the decision instead (margin kept, limits respected, turned back on time). The debrief should call a near-miss
a near-miss.

### 1.10 Risk homeostasis and risk compensation

**What the research says.** Wilde's risk homeostasis theory claims people hold a target level of risk, so safety gains are
offset by riskier behaviour [113]. The full theory is widely rejected [43]. Partial risk compensation has some support: in
one experiment routine helmet wearers rode more slowly without their helmet, while non-wearers showed no change [44];
later studies are mixed.

**Strength.** Weak for full homeostasis; moderate and mixed for partial compensation.

**For Garud.** Two lessons. First, new safety tools (airspace, terrain, crash detection, go/no-go) may make some pilots feel
safer and push harder, so keep the beta labels and never turn a safety tool into a source of reward for flying. Second, the
useful core of Wilde's idea holds: risk taking follows the value placed on risky versus cautious choices. A game that adds
value to flying more raises risk; a game that adds value to the cautious choice, standing down with dignity, lowers it.

### 1.11 Variable rewards, dopamine, and why slot-machine design does not fit

**What the research says**

- Dopamine neurons signal reward prediction errors [45b]. A separate sustained dopamine signal grows with uncertainty and
  peaks when a reward has a 50% chance [45]. Dopamine drives "wanting", which can grow without "liking" [46].
- Variable-ratio schedules (reward after an unpredictable number of tries) produce the highest and most persistent
  responding; slot machines are built on them and designed for "time on device" [49].
- Near-misses felt worse than plain misses yet increased the wish to keep playing, recruiting reward circuitry [47].
- Two meta-analyses link loot-box spending with problem gambling (*r* = .27 across 13 studies; *r* = .26 across 15); all
  studies were cross-sectional [48, 48b].
- Policy: Google Play bans simulated gambling, and its rules for gamified loyalty programmes in games require points to be
  awarded at a fixed ratio, never by chance [87]. The proposed Digital Fairness Act would require paid random rewards to
  show their odds, have an off switch and never be offered to children [84]. The Norwegian Consumer Council's "Insert Coin"
  report (2022) documents loot-box manipulation [88].

**Strength.** Strong for the mechanism (animal and human neuroscience); moderate for harm from loot boxes (correlational).

**For Garud.** Paragliding already runs on a variable-ratio schedule: most days are not flyable, most flights are ordinary,
a few are unforgettable. That is part of why the first flyable day after a grounded spell carries pressure (this link is
reasoning, not a tested finding). Garud must not add uncertainty-driven rewards to flying. Variety in content (which card
comes next, an unexpected memory) is fine. Random rewards for flying are not.

### 1.12 Loss aversion and streaks

**What the research says**

- Losses weigh about twice as much as equal gains [110]: a meta-analysis of 607 estimates puts the loss aversion coefficient
  at 1.96 [51]. Some researchers argue loss aversion is less universal than claimed [111].
- Duolingo says its streak works because "loss aversion motivates learners to avoid losing their progress". It reports that
  learners who reach a 7-day streak are 3.6 times more likely to complete their course (a correlation), that allowing two
  streak freezes raised daily learners by 0.38%, and (second-hand) that leaderboards raised learning time by 17% and tripled
  the number of learners doing an hour a day, five days a week [52, 52b].
- Seven studies found that showing an intact streak raises later engagement compared with showing a broken one; the effect
  depends on how the log presents behaviour, not on the behaviour itself; people come to treat the streak as a goal in
  itself; the drop after a break is larger when people blame themselves and smaller when the streak can be repaired; some
  users switched to a new language rather than restart [53].
- Six preregistered studies (4,504 people): paying in a streak pattern got more work done than larger, stable pay [54].
- A six-week field experiment in the "one sec" app, which exists to reduce social media use, found that streak feedback
  created new goals that "competed with consumers' original objectives, ultimately leading to increased social media usage"
  [55].
- Duolingo users describe anxiety over leagues, farming points on easy lessons, cheating, and abandoning accounts after a
  long streak broke (analysis of 357 forum posts and 30,618 comments, plus 15 interviews) [56]. Duolingo itself admits that
  "XP grinding can happen" and rebalanced its points [52c].
- After a lapse, people often abandon a goal altogether (the "what the hell" effect) [57].
- Slack helps: goals with a few "emergency skips" were preferred and achieved more often, and after a failure the reserves
  kept people committed [58].
- Missing one day did not materially affect habit formation [59].

**Strength.** Strong for loss aversion; moderate for streak effects; weak for company figures.

**For Garud.** A flight streak would turn the weather into a personal failure, loss aversion would make a grounded day feel
about twice as costly, and the streak would become a goal competing with the real one: flying well and safely. The pressure
would fall on marginal days, which are exactly the days when a pilot's judgement matters most. A "flyable-day streak"
(counting only days the forecast called flyable) is worse still, because it aims the pressure at days that are flyable but
marginal. Even a learning streak should be weekly, with automatic reserves and no loss messages. Better still: celebrate
returns instead of counting unbroken runs.

### 1.13 Habits

**What the research says.** It took 18 to 254 days (66 on average) for a new daily behaviour to become automatic, and one
missed day did not matter [59]. A 2024 review of 20 studies found medians of 59 to 66 days, means of 106 to 154, a range of 4
to 335 days, and stronger habits when they were self-chosen [59b].

**Strength.** Moderate.

**For Garud.** Flying cannot be a daily habit. The habits worth building are routines cued by context: the evening go/no-go,
the pre-flight check at launch, the debrief after landing, a short weekly learning session. Cue them from the context
(landing detected) rather than the clock.

### 1.14 Fresh starts, and rewarding the return

**What the research says**

- Temporal landmarks (a new week, month, year or semester, a birthday, a holiday) increase aspirational behaviour: searches
  for "diet", gym visits and goal commitments all rise after them [60].
- A megastudy of 61,293 gym members tested 54 four-week programmes designed by independent teams. The best was a tiny bonus
  for *returning after a missed workout*: 0.40 more visits a week, a 27% increase. 45% of programmes worked during the four
  weeks, only 8% still did in the four weeks after, and experts' predictions were 9.1 times too optimistic and unrelated to
  the results [61].

**Strength.** Strong.

**For Garud.** Use the sport's natural fresh starts (season start, new wing, new licence, a trip, after a scare) for
reflection and a new learning plan. Welcome pilots back after a break warmly, and attach the recognition to the return steps
(currency refresher, ground handling, easy conditions), not to the first flight back. Since experts mispredict badly, test
everything (section 5).

### 1.15 Achievement goals and the motivational climate

**What the research says**

- Achievement goal theory separates mastery goals (get better) from performance goals (beat others, look good), each in an
  approach or an avoidance form [109]. Mastery-approach goals go reliably with interest and persistence;
  performance-avoidance goals are reliably harmful; performance-approach goals are mixed, helping performance in some
  analyses and not in others [62, 62b].
- The TARGET framework describes a mastery climate through six structures: Task, Authority, Recognition, Grouping,
  Evaluation and Time [63]. In sport, mastery climates go with enjoyment and intrinsic motivation, and performance climates
  with worse outcomes [64].

**Strength.** Moderate.

**For Garud.** TARGET reads almost like a specification: Task (varied and personal), Authority (the pilot chooses),
Recognition (private, for improvement and effort), Grouping (cooperative), Evaluation (against the pilot's own baseline,
already rule 1 in the brief), Time (no deadlines).

### 1.16 Social comparison and leaderboards

**What the research says**

- People compare themselves with others to judge their abilities, and local comparisons with people they know weigh more
  than general ones [65, 65b].
- Leaderboards raise effort by acting like hard goals [36].
- Rivals near a meaningful standard (the top places, a cut-off) compete harder than rivals far from it; fewer rivals means
  more competition [66, 66b].
- Near the bottom, people take gambles to escape last place that they reject elsewhere in the ranking [67].
- Rank feedback can backfire: in a three-year workplace experiment, removing private rank feedback raised sales by 11%;
  rank feedback on Mechanical Turk reduced return and productivity; public ranks reduced productivity in a factory [68].
- Leaderboard position shapes how people feel about leaderboards; extraverts like them more [70].
- Competition does raise low-risk activity: in a 24-week trial with overweight adults, a competition game added about 920
  steps a day (support 689, collaboration 637), and only the competition arm stayed above control after the game ended [69].
- Peers raise risk taking in young people: in a driving game, having peers present roughly doubled risky driving in young
  teenagers and raised it by about half in college-age youths, with no effect in adults [71].

**Strength.** Moderate across the board; consistent in direction.

**For Garud.** Competition works, and that is the problem. In walking it adds steps; in paragliding it adds kilometres flown
in conditions chosen to beat someone. Leaderboards push the top towards harder targets and the bottom towards gambles.
Pilots who want competition already have XContest and real competitions with safety officers; Garud should not add a second,
more local and more visible ladder. Compare pilots only with their own past.

### 1.17 Cases where design rewarded danger

**What the research says**

- **Pokémon GO:** after launch in Tippecanoe County, Indiana, crashes rose more near PokéStops (where playing while driving
  was possible) than near Gyms; the authors attribute 31 injuries and two deaths in the county to the game, estimate
  US$5.2 to 25.5 million in county costs over 148 days, and extrapolate US$2.0 to 7.3 billion nationally [72].
- **Snapchat Speed Filter:** three young men died in a 2017 crash in Wisconsin at over 100 mph, moments after one of them
  opened the filter that displayed their speed. The parents of two sued, alleging the boys believed the app would reward
  them with trophies for recording more than 100 mph. In *Lemmon v. Snap* (Ninth Circuit, 2021) the negligent-design claim
  was allowed to proceed; Snap removed the filter that year [73].
- **Strava:** in 2010 a cyclist died descending a Berkeley hill whose "King of the Mountain" title he had held; his family
  sued in 2012 (the suit was reported dismissed) [74b]. Strava now hides leaderboards on segments flagged as hazardous,
  allows no goals and gives no achievements on them [74], and in 2020 added "Local Legends", which rewards the most repeat
  efforts rather than the fastest [74c]. Evidence that segments raise risk taking is journalistic, not peer-reviewed.

**Strength.** Moderate (Pokémon GO); legal and industry signals (Snap, Strava) rather than causal evidence.

**For Garud.** Large companies have had to remove or hide competitive mechanics that rewarded speed or risk. In paragliding,
the equivalent of a downhill KOM is any ranked flight outcome.

### 1.18 What the gamification meta-analyses say

**What the research says**

- A review of 24 empirical studies found mostly positive effects, strongly dependent on context and users [75]. A review of
  819 studies found mostly positive but a "remarkable" share of mixed results, weak theory, and heavy reliance on points,
  badges and leaderboards [76].
- In learning: cognitive *g* = 0.49, motivational *g* = 0.36, behavioural *g* = 0.25; the motivational and behavioural
  effects were less stable in rigorous studies; story and social interaction helped [77].
- In physical activity: *g* = 0.42 across 16 studies and 2,407 people, about 1,600 extra steps a day, with a volatile and
  small long-term effect [78].
- Pokémon GO added 955 steps a day in week one; the effect was gone after six weeks [79]. In a 14-week course, the
  gamification effect dipped as novelty wore off and partly recovered after 6 to 10 weeks [80].
- Badges increased activity on a trading service [81], but in an earlier randomised test only for users who paid attention
  to badges [81b].

**Strength.** Moderate: small average benefits that fade; the fit of the design matters more than the presence of points.

**For Garud.** The game layer will not carry long-term use on its own. It has to amplify what the app is really for: better
flights, safer decisions, kept memories, and learning.

### 1.19 Feedback

**What the research says.** Across 607 effect sizes, feedback improved performance on average (*d* = 0.41), but more than a
third of feedback interventions made performance worse; feedback that pulls attention to the self rather than the task
works worse [82]. Informational praise strengthens intrinsic motivation and controlling praise weakens it (section 1.2).

**Strength.** Strong.

**For Garud.** The debrief's three findings tied to moments in the track are already the best reward in the app. Keep them
about the task ("in your third thermal you centred in two turns, your best this month"), never grades or praise of the
person ("Great pilot!", stars, A+).

### 1.20 Notifications and prompts

**What the research says**

- In a field experiment with 237 people, batching notifications three times a day improved attention, productivity, mood
  and sense of control; turning them off entirely increased anxiety and fear of missing out [83].
- The European Parliament (December 2023, 545 votes to 12) called for a "right not to be disturbed", with attention-seeking
  features off by design [84b].
- The proposed Digital Fairness Act would give users tools to disable "notifications not triggered by, or directly related
  to," their own activity, and would blacklist fake notifications sent to prompt re-engagement [84].
- In the Fogg behaviour model, behaviour happens when motivation, ability and a prompt coincide; prompts are the lever most
  often overused [91].

**Strength.** Moderate.

**For Garud.** Notify only about things the pilot did or asked for, batch them, and keep quiet hours. No "come back" nags. A
forecast alert the pilot set up is fine if it is worded neutrally and opens the go/no-go, not a challenge.

### 1.21 Practitioner frameworks, read critically

- **Octalysis** (Yu-kai Chou): eight "core drives". "White hat" drives (meaning, accomplishment, creativity and feedback)
  feel good; "black hat" drives (scarcity, unpredictability, loss and avoidance) create urgency [90b]. No controlled
  validation was found; a 2022 conference paper knew of no academic study of its real-world use and impact, and tried it
  with ten master's students [90].
  *Practitioner view.* Useful as a checklist: Garud should run on the white-hat drives, and its black-hat drives map one to
  one onto the accident traps in section 1.8.
- **Hooked** (Nir Eyal): trigger, action, variable reward, investment. Eyal calls the model a "recipe for manipulation" if
  misused, and offers a "manipulation matrix" (would the maker use it, and does it materially improve users' lives); critics
  note this rests on the maker's own judgement [92]. *Practitioner view.* Keep the useful parts (make the action easy; the
  logbook grows more valuable with use, and stays exportable), and drop the variable-reward step for flying.
- **Fogg behaviour model** (B = MAP) [91]. The ethical lever is ability: make good behaviour easier (a one-tap debrief, a
  pre-flight check that takes 20 seconds) rather than turning up motivation or prompts.

### 1.22 Ethics of persuasive design, dark patterns and law

- **Persuasion ethics:** designers are responsible for all reasonably predictable outcomes of their technology, and should
  never persuade people of something they would not want to be persuaded of themselves [89]. The Center for Humane
  Technology's "Time Well Spent" principle asks that products serve users' values rather than maximise time on device [93].
- **EU Digital Services Act, Article 25:** online platforms must not design interfaces that deceive or manipulate users or
  materially impair their free and informed decisions [85]. It applies to online platforms, which Garud may not be, and as
  of August 2026 the Act was not yet part of Norwegian law or the EEA Agreement [85b].
- **Proposed EU Digital Fairness Act** (COM(2026) 1100, 11 November 2026): where a product is designed to encourage
  compulsive or excessive use, traders must offer "effective, easily accessible tools" to disable autoplay, notifications not
  triggered by the user's activity, "incentives to engage more often, such as penalties or lost benefits for not doing so",
  and simulated relationships; ten dark patterns would be banned outright, including fake re-engagement notifications and
  persistent scarcity messages; paid random rewards need disclosed odds, an off switch and no sale to children; features that
  encourage compulsive use should not be available to minors at all; fines up to 6% of global turnover; it would apply 12
  months after adoption and must still pass the Parliament and the Council [84]. Digital rights groups criticise it for
  relying on users finding the off switch.
- **UK Age Appropriate Design Code, standard 13:** no nudges that work against children's interests; it applies wherever
  children are likely to use a service [86]. Some pilots are under 18.
- **Google Play:** no simulated gambling; fixed-ratio rules for loyalty points [87].
- **Norway:** the Norwegian Consumer Council has published on manipulative design, including loot boxes [88].
- **United States:** *Lemmon v. Snap* shows that a design which rewards dangerous behaviour can be sued as a product defect
  [73].

**For Garud.** Whatever applies legally today, building to the proposed Digital Fairness Act now is cheap and future-proof:
every engagement feature can be switched off in one place, nothing is lost by not engaging, there are no notifications the
pilot did not cause, and there are no random or paid rewards.

### 1.23 Progressive disclosure and feature discovery

**What the research says**

- Nielsen Norman Group: progressive disclosure defers advanced or rarely used features to a secondary level, but everything
  users frequently need must be up front, the way to the next level must be obvious, and two levels is the practical limit
  [94].
- Hiding navigation: people used hidden navigation in 27% of desktop tasks against 48% for visible navigation, and 57%
  against 86% on mobile (combined against hidden); "discoverability is cut almost in half" [94b].
- "Training wheels": blocking error-prone functions for novices made them 21% faster with better understanding (a small
  study) [95].
- Reduced, personalised interfaces speed core tasks but reduce awareness of the full feature set [96].
- Across 45,000 players, tutorials helped only in the most complex of three games (up to 29% more play time); simple
  mechanics are better discovered by doing [97].

**Strength.** Moderate.

**For Garud.** Pokémon GO's gating by trainer level (for example, gyms and teams open at level 5) works where nothing is at
stake. In Garud, locking features behind flying would create an incentive to fly and could hide something a pilot needs.
Discovery should be an invitation on the ground, at the moment a feature becomes useful, and safety features are never
hidden (section 4).

### 1.24 Learning science that bears on the cards

Another report covers the learning cards; four findings matter for motivation:

- Spaced retrieval works, and Duolingo's model of memory decay raised daily engagement by 12% in an operational test [98].
- Errors followed by corrective feedback help learning, especially confident errors [99]. "Lives" or "hearts" lost for wrong
  answers therefore punish the very thing that teaches.
- About 85% success is a good working target (section 1.5).
- Expertise reversal supports stacking cards by level (section 1.5).

### 1.25 Memories and reminiscence

**What the research says.** Positive reminiscence increased happiness in a small field experiment (65 students), more so
when people relived the memory in their mind than when they looked at memorabilia [100]. The end and the peak of an
experience shape how it is remembered [24].

**Strength.** Weak to moderate.

**For Garud.** "Flight memories" (anniversaries, story cards with the voice note and the track) give grounded pilots a warm
reason to open the app that does not push them to fly.

### 1.26 Rewarding safety: reporting versus records

**What the research says.** The US Government Accountability Office found that experts and officials believe safety
incentives based on low injury rates may discourage reporting, although the few studies were thin (two found no link), and
contrasted them with behaviour-based programmes that reward reporting near-misses [104]. NASA's Aviation Safety Reporting
System pairs strict confidentiality with limited immunity and has received more than a million reports without exposing a
reporter [105]. Measures that become targets get gamed [112].

**Strength.** Weak for the direct effect of rate-based rewards on reporting; strong as a general principle (Goodhart's and
Campbell's laws) and well established in aviation safety culture.

**For Garud.** Never reward an incident-free record: pilots would stop logging scares and collapses. Reward the honest
report instead, and keep it private.

---

## 2. Design principles: the rules Garud's game layer must follow

Each rule has its reason; section numbers point to the evidence above.

**What the game rewards**

1. **Reward getting better and deciding well, never flying more.** The game layer recognises learning, ground skills,
   routines, sound decisions and honest reporting. *Why:* rewards do not undermine interest in dull tasks but do undermine
   it for interesting ones (1.2); deciding well is what keeps pilots alive (1.8).
2. **No expected reward for any flight outcome.** No trophy, badge, points, level, rank or unlock is earned by airtime,
   distance, height, climb, speed, XC points, number of flights or number of flying days. *Why:* expected, completion-based
   rewards for an interesting activity are the worst case for intrinsic motivation (1.2); goals act as reference points that
   raise risk (1.7); they are an external pressure in the FAA's own terms (1.8).
3. **Notice flying milestones afterwards; never set them as targets.** A first thermal, first 50 km or first 100 hours may
   be marked on the ground in the debrief, as a memory with the story of the flight. There is no progress bar towards it,
   no locked silhouette of it in a trophy cabinet, no hint of it beforehand and no mention of it in the air. *Why:*
   unexpected recognition does not undermine (1.2, *d* = 0.01); visible progress towards an outcome creates a goal gradient
   (1.6).
4. **A no-go counts as much as a go.** Recording a go/no-go decision earns the same recognition whichever way it goes;
   standing down at launch or landing early because conditions changed are recognised warmly. *Why:* risk taking follows the
   value placed on cautious choices (1.10); it counters outcome bias (1.9).
5. **Reward process and margins, not outcomes or luck.** Debrief recognition goes to the decision quality: forecast checked,
   limits respected, margin kept, plan followed. *Why:* outcome bias and near-miss bias (1.9); learning goals beat outcome
   goals for complex skills (1.7).
6. **Reward honest reporting, never an incident-free record.** Logging a scare, collapse or close call is recognised
   privately; nothing rewards "50 flights without an incident". *Why:* targets get gamed and reporting suffers (1.26).
7. **Give information about the task, not grades of the person.** No stars, scores, "great pilot" or A+. *Why:* informational
   feedback strengthens motivation and controlling feedback weakens it; self-focused feedback often harms performance (1.2,
   1.19).

**What the game never does**

8. **No streaks for flying of any kind, and no loss framing anywhere.** Nothing decays, expires, is lost or is "at risk":
   no streak at risk, no rank drop, no expiring quest. *Why:* loss aversion, streaks turning into goals of their own,
   quitting after a break, and weather that guarantees grounded weeks (1.12); the proposed Digital Fairness Act names
   penalties for not engaging (1.22).
9. **No randomness in rewards, and no near-miss messages.** No loot boxes, mystery rewards, spins, multipliers or random
   drops after landing; never "so close to 50 km". Variety in content is fine. *Why:* uncertainty and near-misses drive
   compulsive wanting (1.11); Google Play and the proposed EU rules (1.22).
10. **No public or group rankings of flight outcomes,** including counts of flights at a site. *Why:* ranks push the top to
    harder targets and the bottom to gambles (1.16); Strava, Snapchat and Pokémon GO (1.17); the brief's rule 1.
11. **No deadlines, countdowns or limited-time events that involve flying.** *Why:* scarcity and commitment traps (1.8); count
    goals bend choices near deadlines (1.7).
12. **No money near the game.** Nothing to buy: no trophies, freezes, boosts or premium-only trophies. *Why:* pay-to-progress
    and paid random rewards are under regulatory attack (1.22), and a paid shortcut turns recognition into a purchase.

**Where and when**

13. **Nothing from the game layer in the air.** No sounds, voice, pop-ups, progress, "personal best in reach" or ghost races
    during a flight. The live XC score stays a plain instrument, opt-in, with no comparison to past bests and no trophy hooks.
    *Why:* get-there-itis, plan continuation and goal shielding (1.7, 1.8); flow lowers risk awareness (1.5); Pokémon GO
    (1.17); the brief's rule 5.
14. **Safety outranks the game.** When the pilot's go/no-go says no, currency is red or readiness is low, every flying quest
    is withdrawn for that day, and a flight outside the pilot's own limits gets no celebration: the debrief states the
    limits first and marks any milestone plainly. *Why:* reinforcing a risky flight that ended well is outcome bias in
    action (1.9).
15. **Flying quests only within level and currency, chosen by the pilot, with no expiry, and droppable without loss.** A quest
    such as "practise big ears over the landing field" is offered only within the pilot's licence and wing class, appears as
    the pre-flight focus point (already in the readiness check) rather than in the air, carries the words "only if conditions
    suit you", and dropping it is recorded as a choice, not a failure. *Why:* autonomy (1.1); learning goals (1.7); no
    pressure on marginal days (1.12).
16. **Grounded time is game time.** The ground game (learning cards, the simulated flight, replays of past flights, gear care,
    site study, ground handling) carries at least as much progress as flying, so a grounded pilot never falls behind.
    *Why:* competence without flying (1.1); it lowers the wanting that builds during grounded spells (key tension, 1.11).
17. **Prompts follow the pilot's own activity.** Notifications only for things the pilot caused or asked for (debrief ready,
    repack due, a thank-you), batched, with quiet hours on by default; no guilt and no "your friends are flying". *Why:*
    1.20, 1.22. Defaults are powerful (*d* = 0.68 across 58 studies [107]), so the defaults themselves are design decisions:
    quiet hours on, social features off, only the notifications the pilot asked for.

**People and autonomy**

18. **The pilot is in charge.** Goals are chosen, not assigned; the whole game layer can be switched off in one place, and
    nothing safety-related depends on it. *Why:* choice strengthens intrinsic motivation (1.1); easy off-switches (1.22).
19. **Social means cooperative.** Shared memories, thanks for a retrieve, mentor notes, a tour group's "flew together" story,
    club learning goals. Competition, if any, only on the ground, on knowledge or ground skills, opt-in, among friends. No
    competitive elements in tour mode at all. *Why:* relatedness (1.1); social proof and peer effects (1.8, 1.16); tours
    stack every trap (1.8).
20. **Calibrate confidence; never inflate it.** Titles describe what a pilot has done and learnt ("Thermalling: practised on
    12 flights"), never "Master", "Ace" or "Expert" from hours. Each skill recognised comes with its next safety margin.
    *Why:* flow raises self-efficacy and with it risk, most in the less experienced (1.5); in general aviation the accident
    risk peaks in an intermediate experience band (Craig's "killing zone" of roughly 50 to 350 hours, which later FAA work
    suggests may be wider) [106].
21. **Extra protection for young and new pilots.** For pilots under 18, and for students, social and competitive features are
    off by default, and the game layer is about learning; with the pilot's consent an instructor can see learning progress.
    *Why:* rewards undermine children more (1.2); peers raise risk in the young (1.16); the UK Children's Code and the
    proposed EU rules on minors (1.22).

**Honesty and testing**

22. **Visible rules, exportable data.** Every trophy says exactly what earned it; there is no hidden scoring; everything is in
    the export. *Why:* transparency and the golden rule of persuasion (1.22); trust.
23. **Ship behind a switch, watch the guardrails, remove what harms, and optimise for value rather than time.** Every game
    feature can be turned off remotely; guardrail measures are set before launch (section 5); time in app, daily actives and
    streak lengths are never targets. *Why:* experts mispredict behaviour-change effects badly (1.14); effects fade (1.18);
    measures that become targets get gamed (1.26).

---

## 3. Reward types: what to use and what to ban

| Reward type | Verdict | Conditions | Why |
|---|---|---|---|
| Debrief findings tied to moments in the track | **Use (core)** | About the task, specific, never a grade | Informational feedback *d* = +0.66 (1.2); feedback research (1.19) |
| Mastery map of ground skills and knowledge (cards, ground handling, theory, weather, gear) | **Use** | Visible progress; credit for real prior learning | Goal gradient and endowed progress, safely aimed (1.6); competence (1.1) |
| Instructor-signed skills (SIV, manoeuvres, licence items) | **Use** | Signed by the instructor, or self-logged with evidence, inside a training context; never prompted in flight | Competence; builds on the licence logbook and manoeuvre log |
| Decision recognition (go/no-go recorded, stood down, landed early) | **Use** | Same for go and no-go; private | Values the cautious choice (1.10); counters outcome bias (1.9) |
| Routine recognition (pre-flight check, readiness, debrief, self-rating, voice note, gear care) | **Use with care** | At most once per flight; informational ("20 debriefs: here is what they show"); no points economy | No undermining for dull tasks (1.2); avoid gaming (1.26) |
| Honest reporting recognition (scare, collapse, close call logged) | **Use** | Private; never affects anything else | Reporting culture (1.26) |
| Return recognition (back after a break or a scare) | **Use** | Attached to the return steps, not the flight | Megastudy's best arm (1.14); currency |
| Retrospective flying milestones | **Use with conditions** | After the fact, on the ground; no progress bars, no locked silhouettes, no mention in the air; no celebration for a flight outside limits | Unexpected rewards *d* = 0.01 (1.2); reference points (1.7) |
| Flight memories and anniversaries | **Use** | Opt-in, gentle, never "go and fly again" | Reminiscence (1.25); peak-end (1.5) |
| Atlas site stamps | **Use with conditions** | Earned by reading the site briefing and hazards (and the "new site" currency step); flying there adds a memory, not a stamp count; suggestions filtered by level | Collection without pushing pilots onto unfamiliar sites unprepared |
| Personal bests | **Use with conditions** | Private, on the ground, shown as information; only skill and efficiency measures (centring, glide efficiency, time to first climb), never extremes (highest altitude, top speed, G, lowest save) | Self-referenced evaluation (1.15); extremes reward risk |
| Season review and fresh start | **Use** | Reflection and a learning plan; no "first flight of the season" target | Fresh-start effect (1.14) |
| Thanks and help (retrieve, conditions report, mentoring) | **Use** | No ranked counts | Relatedness (1.1) |
| Weekly learning rhythm | **Use with conditions** | Weekly, automatic reserves, no loss messages; flights never count towards it | Emergency reserves (1.12) |
| Knowledge quiz with friends or a club | **Optional** | Opt-in, ground only, no prizes, off for minors by default | Competition only where nothing is at risk |
| Flight streaks (daily, weekly, "flyable-day") | **Ban** | | Loss aversion, streak as goal, weather (1.12) |
| Loss framing (decay, expiry, "at risk", rank drops) | **Ban** | | 1.12, 1.22 |
| Random or variable rewards (loot boxes, mystery boxes, spins, multipliers, random drops) | **Ban** | | Dopamine and uncertainty (1.11); Google Play; proposed EU rules |
| Near-miss messages ("so close to 50 km") | **Ban** | | Near-misses raise wanting (1.11); reference points (1.7) |
| Leaderboards of flight outcomes (distance, height, airtime, speed, number of flights, flights at a site) | **Ban** | | Rank effects (1.16); industry retreat (1.17) |
| Time-limited flying challenges, countdowns, events | **Ban** | | Scarcity and commitment traps (1.8) |
| Rewards for extremes or for conditions (strong wind, biggest climb, highest altitude, fastest glide) | **Ban** | | Rewards risk directly |
| Incident-free or "clean record" rewards | **Ban** | | Under-reporting (1.26) |
| Any game feedback in the air (sound, voice, pop-up, best in reach, ghost race) | **Ban** | | 1.5, 1.7, 1.8; brief rule 5 |
| Points or XP for flights | **Ban** | | Overjustification and grinding (1.2, 1.12) |
| Skill titles from hours ("Master", "Ace") | **Ban** | | Calibration (rule 20) |
| Anything paid (trophies, freezes, boosts, premium-only trophies) | **Ban** | | 1.22 |
| Social pressure notices ("5 friends are flying", "X flew today") | **Ban** | | Social proof trap (1.8); fear of missing out (1.20) |
| Guilt nags ("You have not flown for 10 days") | **Ban** | | Highlighting failure backfires (1.12); proposed EU rules |
| Lives or hearts lost for wrong answers | **Ban** | | Errors with feedback teach (1.24); loss framing |
| Energy or appointment mechanics ("come back in 4 hours") | **Ban** | | Compulsion loop; proposed EU rules |

**What a trophy cabinet could look like under these rules** (an illustration for the lead, not a design):

- **Craft** (skills and knowledge): visible quests and a mastery map; learning cards, ground handling, theory, instructor-signed
  manoeuvres. Progress bars are allowed here.
- **Judgement** (decisions, routines, honesty): no-go days, checks, debriefs, return steps, reports. Private, never compared.
- **Journeys** (places, people, memories): site stamps from briefings, flight memories, anniversaries, tour stories, and the
  flying milestones that were noticed afterwards. Nothing here is shown before it happens.

---

## 4. Progressive feature discovery, done safely

**Principles**

1. **Never gate safety.** SOS, go/no-go, readiness, currency, weather, the pre-flight check, the battery guide, vario sound,
   hold to land, and the beta airspace, terrain, crash detection and live tracking tools are visible from the first run,
   introduced in onboarding, and reachable within two taps. *Why:* hidden features are found about half as often (1.23).
2. **Invitations, not locks.** Every feature works from day one, and a "show everything" switch exists. Discovery decides only
   what is introduced, and when. An introduction prompted by a flight (for example, the thermal replay after a flight with
   many circles) is information about a feature that was already there, never a reward for the flight. *Why:* locking
   features behind flying is an incentive to fly (rule 2), and adults can choose.
3. **Moments, not levels.** A feature is introduced at the moment it becomes useful, triggered by the pilot's own data, on the
   ground. *Why:* in-context help beats up-front tutorials except for complex systems (1.23).
4. **The ground and the simulator only.** In-flight features are discovered in the simulated flight that Garud already has
   ("try the thermal assistant in a simulated thermal"), never by prompts during a real flight. *Why:* rule 13 and the
   brief's rule 5.
5. **One at a time.** At most one new introduction per session; dismissing it means "not now", and it never blocks a task.
6. **Experience-aware order.** The sequence follows licence, hours and wing class from sign-up and the logbook. Competitive and
   cross-country tools (tasks, live XC score) are offered when asked for or after the pilot has a base, never pushed at
   students; nothing is refused if asked for. *Why:* expertise reversal (1.5); calibration (rule 20).
7. **A collectible "field guide" is fine, with two limits.** Pokémon-style pages that fill as the pilot tries features on the
   ground are a reasonable way to make discovery fun. Filling it must never require a real flight, and beta safety tools are
   not "collected" (rewarding reliance on unproven safety tools invites risk compensation, 1.10).
8. **Check discoverability.** Periodically confirm that every pilot can find SOS and go/no-go quickly (section 5).

**A moments map** (examples; the lead and owner set the real list)

| Moment (trigger) | Introduced | How |
|---|---|---|
| First run | Safety essentials, start and hold to land, the simulated flight | Welcome cards (already built) |
| First real flight lands | Debrief findings, self-rating, voice note | The debrief opens by itself |
| A flight with many circles | Thermal replay, then the thermal assistant (in the simulator) | One card in the debrief: "You circled 14 times; see each circle" |
| After a few logged flights | Trends against the pilot's own baseline | Card on home |
| Before a first flight at a new site | Site guide, hazards, "flyable for you", the "new site" currency step | Pre-flight |
| A no-go day | Learning cards, the simulated flight, replays of past flights | Home tile |
| A long gap since the last flight | Currency check and the return plan | Gentle, no guilt |
| After a scare is logged | Fear and confidence trend, return-after-a-scare plan | Private |
| On request, or once the pilot has a base | XC score and tasks | Suggestion only, for licensed pilots |
| Strap paired | Stress map | Debrief |
| Wing changed | Gear log, "new wing" currency step | Settings and pre-flight |

---

## 5. Measuring whether it works

**What success means.** Pilots fly better informed and decide better; they come back because Garud is useful and pleasant;
nobody feels pushed to fly by it. Google's HEART framework (happiness, engagement, adoption, retention, task success) is a
usable template [103], provided "engagement" is read as completing the learning loop, not as time in the app.

**Healthy engagement (these should rise)**

- **Learning loop completion:** share of real flights with a pre-flight check and a debrief opened within 48 hours.
- **Decision logging:** share of planned flying days with a go/no-go recorded, whichever way it went.
- **Self-awareness gap:** the difference between the pilot's self-rating and the flight data narrowing over months (builds on
  the existing self-rating).
- **Return quality:** share of pilots back after a long gap who complete the return steps before their first flight.
- **Ground engagement in grounded weeks:** voluntary learning sessions in weeks with no flying.
- **Learning retention:** recall accuracy on spaced card reviews.
- **Need satisfaction:** a short autonomy, competence and relatedness questionnaire (for example from the METUX set [15]).
- **Perceived value:** agreement with "Garud helps me fly better" and "Garud helps me decide when not to fly".

**Guardrails (these must not get worse; set thresholds before launch)**

- Flights on days the pilot's own go/no-go said no-go.
- Flights outside the pilot's own limits (wind, gusts, thermal strength).
- Flights with red currency without the return steps.
- Reported scares and incidents per 100 flights. A fall after a game feature launches may mean under-reporting, not safer
  flying, so look before celebrating.
- A one-tap item in the post-landing self-rating: "Did anything push you to fly today?" (no, a little, a lot; and what: the
  weather window, friends, a tour schedule, the app). It doubles as a lesson in the FAA's "external pressures".
- **Obsessive passion:** the Passion Scale's harmonious and obsessive subscales [16] in an opt-in survey at sign-up and after
  3 and 12 months. Obsessive passion should not rise among pilots using the game layer.

**Signs of compulsion (watch)**

- Opening the app at night, spikes in opens per day, longer sessions on no-go days, rising notification opt-outs, use of the
  "game off" switch, and uninstalls.

**Never targets**

- Daily or monthly active users, minutes in the app, streak length, notification open rate, number of trophies.

**How to test**

- Staged rollout to small groups first (the owner, then tour clients and a club), with guardrails defined beforehand and a
  remote switch for each feature.
- The pilot population is small (about 127,000 active pilots worldwide, per the brief), so use within-pilot comparisons
  (before and after, each pilot as their own control), interviews, and an instructor's review, rather than relying on large
  A/B tests.
- Never randomise pilots into a version expected to increase flying in marginal conditions. Test only features whose
  plausible downside is boredom, not injury.
- Compute guardrails on the phone where possible and send only aggregates, with consent (the opt-in Supabase service already
  exists). Say in the privacy policy what is measured and why.

---

## Open points for the lead

- Other reports may propose "weather-aware" or "flyable-day" streaks. This report argues they are worse than ordinary streaks
  (1.12) and should be excluded.
- The live XC score in the air (built in Wave 4) is the one existing feature that behaves like a game score in flight. Keep it
  as a plain instrument, opt-in, with no trophy or best-ever hooks (rule 13).
- If the Record page (a race against the pilot's own record) ever returns, it fits these rules only as a replay on the
  ground, not as a live race.
- Share cards (Wave 2) can carry the story of a flight (site, view, voice note, what was learnt) as well as numbers, so that
  sharing builds relatedness rather than comparison.
- Ages: rule 21 needs the app to know whether a pilot is under 18. Whether to ask at sign-up is a privacy decision for the
  owner.

---

## References

1. Deci, E. L., Koestner, R., & Ryan, R. M. (1999). A meta-analytic review of experiments examining the effects of extrinsic
   rewards on intrinsic motivation. *Psychological Bulletin*, 125(6), 627-668. https://pubmed.ncbi.nlm.nih.gov/10589297/
   1b. Deci, E. L., Koestner, R., & Ryan, R. M. (2001). Extrinsic rewards and intrinsic motivation in education:
   Reconsidered once again. *Review of Educational Research*, 71(1), 1-27 (source of the table values).
   https://www.selfdeterminationtheory.org/SDT/documents/2001_DeciKoestnerRyan.pdf
2. Cameron, J., Banko, K. M., & Pierce, W. D. (2001). Pervasive negative effects of rewards on intrinsic motivation: The myth
   continues. *The Behavior Analyst*, 24(1), 1-44. https://pmc.ncbi.nlm.nih.gov/articles/PMC2731358
   2b. Cameron, J., & Pierce, W. D. (1994). Reinforcement, reward, and intrinsic motivation: A meta-analysis. *Review of
   Educational Research*, 64(3), 363-423.
3. Cerasoli, C. P., Nicklin, J. M., & Ford, M. T. (2014). Intrinsic motivation and extrinsic incentives jointly predict
   performance: A 40-year meta-analysis. *Psychological Bulletin*, 140(4), 980-1008. https://pubmed.ncbi.nlm.nih.gov/24491020/
4. Murayama, K., Matsumoto, M., Izuma, K., & Matsumoto, K. (2010). Neural basis of the undermining effect of monetary reward
   on intrinsic motivation. *PNAS*, 107(49), 20911-20916. https://pmc.ncbi.nlm.nih.gov/articles/PMC3000299
5. Lepper, M. R., Greene, D., & Nisbett, R. E. (1973). Undermining children's intrinsic interest with extrinsic reward.
   *Journal of Personality and Social Psychology*, 28(1), 129-137.
6. Etkin, J. (2016). The hidden cost of personal quantification. *Journal of Consumer Research*, 42(6), 967-984.
   https://www.fuqua.duke.edu/duke-fuqua-insights/etkin-counting-steps
7. Mekler, E. D., Brühlmann, F., Tuch, A. N., & Opwis, K. (2017). Towards understanding the effects of individual
   gamification elements on intrinsic motivation and performance. *Computers in Human Behavior*, 71, 525-534.
   https://glassmanlab.seas.harvard.edu/annotated_works/mekler17.pdf
8. Hanus, M. D., & Fox, J. (2015). Assessing the effects of gamification in the classroom: A longitudinal study.
   *Computers & Education*, 80, 152-161. https://doi.org/10.1016/j.compedu.2014.08.019
9. Gneezy, U., & Rustichini, A. (2000). A fine is a price. *Journal of Legal Studies*, 29(1), 1-17.
   https://rady.ucsd.edu/_files/faculty-research/uri-gneezy/fine.pdf
10. Mellström, C., & Johannesson, M. (2008). Crowding out in blood donation: Was Titmuss right? *Journal of the European
    Economic Association*, 6(4), 845-863. https://ideas.repec.org/a/tpr/jeurec/v6y2008i4p845-863.html
11. Ryan, R. M., Rigby, C. S., & Przybylski, A. (2006). The motivational pull of video games: A self-determination theory
    approach. *Motivation and Emotion*, 30, 344-360. https://link.springer.com/content/pdf/10.1007%2Fs11031-006-9051-8.pdf
12. Teixeira, P. J., Carraça, E. V., Markland, D., Silva, M. N., & Ryan, R. M. (2012). Exercise, physical activity, and
    self-determination theory: A systematic review. *IJBNPA*, 9, 78. https://pmc.ncbi.nlm.nih.gov/articles/PMC3441783
13. Ntoumanis, N., et al. (2021). A meta-analysis of self-determination theory-informed intervention studies in the health
    domain. *Health Psychology Review*, 15(2), 214-244. https://eprints.whiterose.ac.uk/155741/
14. Patall, E. A., Cooper, H., & Robinson, J. C. (2008). The effects of choice on intrinsic motivation and related outcomes:
    A meta-analysis. *Psychological Bulletin*, 134(2), 270-300. https://pubmed.ncbi.nlm.nih.gov/18298272/
15. Peters, D., Calvo, R. A., & Ryan, R. M. (2018). Designing for motivation, engagement and wellbeing in digital
    experience. *Frontiers in Psychology*, 9, 797. https://pmc.ncbi.nlm.nih.gov/articles/PMC5985470
16. Vallerand, R. J., et al. (2003). Les passions de l'âme: On obsessive and harmonious passion. *Journal of Personality and
    Social Psychology*, 85(4), 756-767 (Study 3: winter cyclists).
    https://www.intranet.fse.ulaval.ca/fichiers/public/prof/pub_1618__Vallerandetal_2003.pdf
17. Mageau, G. A., Vallerand, R. J., et al. (2009). On the development of harmonious and obsessive passion. *Journal of
    Personality*, 77(3), 601-646.
    https://selfdeterminationtheory.org/wp-content/uploads/2014/04/2009_MagueaVallerandCharestSalvyLacailleBouffardKoestner_JOP.pdf
18. Akehurst, S., & Oliver, E. J. (2014). Obsessive passion: A dependency associated with injury-related risky behaviour in
    dancers. *Journal of Sports Sciences*. https://dro.dur.ac.uk/11949
19. Heirene, R. M., Shearer, D., Roderique-Davies, G., & Mellalieu, S. D. (2016). Addiction in extreme sports: An exploration
    of withdrawal states in rock climbers. *Journal of Behavioral Addictions*, 5(2), 332-341.
    https://pmc.ncbi.nlm.nih.gov/articles/PMC5387785
20. Schüler, J., & Nakamura, J. (2013). Does flow experience lead to risk? How and for whom. *Applied Psychology: Health and
    Well-Being*, 5(3), 311-331. https://boris.unibe.ch/41247
21. Fong, C. J., Zaleski, D. J., & Leach, J. K. (2015). The challenge-skill balance and antecedents of flow: A meta-analytic
    investigation. *Journal of Positive Psychology*, 10(5), 425-446. https://doi.org/10.1080/17439760.2014.967799
22. Wilson, R. C., Shenhav, A., Straccia, M., & Cohen, J. D. (2019). The Eighty Five Percent Rule for optimal learning.
    *Nature Communications*, 10, 4646. https://pmc.ncbi.nlm.nih.gov/articles/PMC6831579
23. Kalyuga, S., Ayres, P., Chandler, P., & Sweller, J. (2003). The expertise reversal effect. *Educational Psychologist*,
    38(1), 23-31. https://ro.uow.edu.au/edupapers/136
24. Kahneman, D., Fredrickson, B. L., Schreiber, C. A., & Redelmeier, D. A. (1993). When more pain is preferred to less:
    Adding a better end. *Psychological Science*, 4(6), 401-405.
25. Kivetz, R., Urminsky, O., & Zheng, Y. (2006). The goal-gradient hypothesis resurrected. *Journal of Marketing Research*,
    43, 39-58. https://business.columbia.edu/sites/default/files-efs/pubfiles/1200/goalgradient.pdf
26. Nunes, J. C., & Drèze, X. (2006). The endowed progress effect. *Journal of Consumer Research*, 32(4), 504-512.
    https://knowledge.wharton.upenn.edu/podcast/knowledge-at-wharton-podcast/the-lowdown-on-customer-loyalty-programs-which-are-the-most-effective-and-why/
27. Anderson, A., Huttenlocher, D., Kleinberg, J., & Leskovec, J. (2013). Steering user behavior with badges. *WWW 2013*.
    https://archives.iw3c2.org/www2013/proceedings/p95.pdf
28. Heath, C., Larrick, R. P., & Wu, G. (1999). Goals as reference points. *Cognitive Psychology*, 38(1), 79-109.
    https://scholars.duke.edu/publication/782625
29. Larrick, R. P., Heath, C., & Wu, G. (2009). Goal-induced risk taking in negotiation and decision making. *Social
    Cognition*, 27(3), 342-364. https://scholars.duke.edu/individual/pub782615
30. Jeffrey, S. A., Onay, S., & Larrick, R. P. (2010). Goal attainment as a resource: The cushion effect in risky choice
    above a goal. *Journal of Behavioral Decision Making*, 23(2), 191-202. https://scholars.duke.edu/publication/782616
31. Ordóñez, L. D., Schweitzer, M. E., Galinsky, A. D., & Bazerman, M. H. (2009). Goals gone wild. *Academy of Management
    Perspectives*, 23(1), 6-16.
    https://www.hks.harvard.edu/publications/goals-gone-wild-systematic-side-effects-overprescribing-goal-setting
32. Winters, D., & Latham, G. P. (1996). The effect of learning versus outcome goals on a simple versus a complex task.
    *Group & Organization Management*, 21(2), 236-250.
33. Seijts, G. H., Latham, G. P., Tasa, K., & Latham, B. W. (2004). Goal setting and goal orientation. *Academy of
    Management Journal*, 47(2), 227-239. https://leeds-faculty.colorado.edu/dahe7472/Sejits%202004.pdf
34. Shah, J. Y., Friedman, R., & Kruglanski, A. W. (2002). Forgetting all else: On the antecedents and consequences of goal
    shielding. *Journal of Personality and Social Psychology*, 83(6), 1261-1280. https://scholars.duke.edu/publication/657759
35. Chen, Z., & Gao, K. (2026). When the count becomes the goal: How reading challenges shift readers toward shorter books.
    arXiv:2612.03133 (working paper). https://arxiv.org/abs/2612.03133
36. Landers, R. N., Bauer, K. N., & Callan, R. C. (2017). Gamification of task performance with leaderboards: A goal setting
    experiment. *Computers in Human Behavior*, 71, 508-515.
    https://experts.umn.edu/en/publications/gamification-of-task-performance-with-leaderboards-a-goal-setting/
37. FAA (2016). *Pilot's Handbook of Aeronautical Knowledge* (FAA-H-8083-25B), chapter 2, aeronautical decision-making.
    https://www.faasafety.gov/files/events/SO/SO15/2024/SO15127401/PilotHdbkAeroKnowledge_FAA-H-8083-25B_ch2B.pdf
    37b. FAA. PAVE checklist. https://www.faa.gov/sites/faa.gov/files/2022-11/PAVE_0.pdf
38. SKYbrary. Plan continuation bias (summarising NTSB 1994 and Orasanu's NASA analyses).
    https://skybrary.aero/articles/plan-continuation-bias
39. Firth, P. G., et al. (2008). Mortality on Mount Everest, 1921-2006: Descriptive study. *BMJ*, 337, a2654.
    https://pmc.ncbi.nlm.nih.gov/articles/PMC2602730
40. McCammon, I. (2002). Evidence of heuristic traps in recreational avalanche accidents. *ISSW 2002*, 244-251.
    https://arc.lib.montana.edu/snow-science/item/837 ; McCammon, I. (2004). Heuristic traps in recreational avalanche
    accidents: Evidence and implications. *Avalanche News*, 68.
    https://repository.chds.hsph.harvard.edu/repository/collection/resource-pack-role-heuristics-avalanche/resource/3657/
41. Baron, J., & Hershey, J. C. (1988). Outcome bias in decision evaluation. *Journal of Personality and Social
    Psychology*, 54(4), 569-579. https://bear.warrington.ufl.edu/brenner/mar7588/Papers/baron-hershey-jpsp1988.pdf
42. Dillon, R. L., & Tinsley, C. H. (2008). How near-misses influence decision making under risk. *Management Science*,
    54(8), 1425-1440. https://ideas.repec.org/a/inm/ormnsc/v54y2008i8p1425-1440.html ; Tinsley, C. H., Dillon, R. L., &
    Cronin, M. A. (2012). How near-miss events amplify or attenuate risky decision making. *Management Science*, 58(9),
    1596-1613.
43. Evans, L. (1986). Risk homeostasis theory and traffic accident data. *Risk Analysis*, 6(1), 81-94 (summarised in
    https://www.mdpi.com/2313-576X/2/3/16).
44. Phillips, R. O., Fyhri, A., & Sagberg, F. (2011). Risk compensation and bicycle helmets. *Risk Analysis*, 31(8),
    1187-1195. https://pubmed.ncbi.nlm.nih.gov/21418079/
45. Fiorillo, C. D., Tobler, P. N., & Schultz, W. (2003). Discrete coding of reward probability and uncertainty by dopamine
    neurons. *Science*, 299, 1898-1902. https://pubmed.ncbi.nlm.nih.gov/12649484/
    45b. Schultz, W., Dayan, P., & Montague, P. R. (1997). A neural substrate of prediction and reward. *Science*, 275,
    1593-1599.
46. Berridge, K. C., & Robinson, T. E. (2016). Liking, wanting, and the incentive-sensitization theory of addiction.
    *American Psychologist*, 71(8), 670-679. https://pubmed.ncbi.nlm.nih.gov/27977239/
47. Clark, L., Lawrence, A. J., Astley-Jones, F., & Gray, N. (2009). Gambling near-misses enhance motivation to gamble and
    recruit win-related brain circuitry. *Neuron*, 61(3), 481-490. https://pmc.ncbi.nlm.nih.gov/articles/PMC2658737
48. Spicer, S. G., et al. (2021). Loot boxes, problem gambling and problem video gaming: A systematic review and
    meta-synthesis. *New Media & Society*. https://www.open-access.bcu.ac.uk/14466
    48b. Garea, S. S., et al. (2021). Meta-analysis of the relationship between problem gambling, excessive gaming and loot
    box spending. *International Gambling Studies*, 21(3), 460-479.
    https://ideas.repec.org/a/taf/intgms/v21y2021i3p460-479.html
49. Schüll, N. D. (2012). *Addiction by Design: Machine Gambling in Las Vegas*. Princeton University Press.
51. Brown, A. L., Imai, T., Vieider, F. M., & Camerer, C. F. (2024). Meta-analysis of empirical estimates of loss aversion.
    *Journal of Economic Literature*, 62(2), 485-516. https://www.aeaweb.org/doi/10.1257/jel.20221698
52. Duolingo blog: How the Duolingo streak builds habit. https://blog.duolingo.com/how-duolingo-streak-builds-habit/ ;
    52b. Improving the streak. https://blog.duolingo.com/improving-the-streak/ ;
    52c. Time spent learning well. https://blog.duolingo.com/time-spent-learning-well ; leaderboard figures second-hand from
    remarks by Duolingo's former product chief, reported in LinkedIn summaries and TechCrunch.
53. Silverman, J., & Barasch, A. (2023). On or off track: How (broken) streaks affect consumer decisions. *Journal of
    Consumer Research*, 49(6), 1095-1117.
    https://www.colorado.edu/business/faculty-research/2023/04/19/or-track-how-broken-streaks-affect-consumer-decisions ;
    https://udel.edu/udaily/2024/march/power-of-streaks-motivation-jackie-silverman
54. Mehr, K., & Silverman, J. (2025). The motivating power of streaks: Increasing persistence is as easy as 1, 2, 3.
    *Organizational Behavior and Human Decision Processes*, 187, 104391.
    https://www.ualberta.ca/en/folio/2025/03/hot-streaks-boost-productivity.html
55. Gershon, R., et al. Streak feedback field experiment with the "one sec" app (seminar abstract, working paper).
    https://chibe.upenn.edu/event/rachel-gershon-phd%E2%94%82chibe-research-seminar/
56. Hadi Mogavi, R., Guo, B., Zhang, Y., Haq, E.-U., Hui, P., & Ma, X. (2022). When gamification spoils your learning: A
    qualitative case study of gamification misuse in a language-learning app. *ACM Learning @ Scale 2022*.
    https://arxiv.org/abs/2203.16175
57. Polivy, J., & Herman, C. P. (1985). Dieting and binging: A causal analysis. *American Psychologist*, 40(2), 193-201;
    Cochran, W., & Tesser, A. (1996). The "what the hell" effect: Some effects of goal proximity and goal framing on
    performance. In L. Martin & A. Tesser (Eds.), *Striving and Feeling*.
58. Sharif, M. A., & Shu, S. B. (2017). The benefits of emergency reserves. *Journal of Marketing Research*, 54(3),
    495-509; Sharif, M. A., & Shu, S. B. (2021). Nudging persistence after failure through emergency reserves.
    *Organizational Behavior and Human Decision Processes*, 163, 17-29. https://anderson-review.ucla.edu/emergency-reserves/
59. Lally, P., van Jaarsveld, C. H. M., Potts, H. W. W., & Wardle, J. (2010). How are habits formed. *European Journal of
    Social Psychology*, 40(6), 998-1009. https://www.ucl.ac.uk/news/2009/aug/how-long-does-it-take-form-habit
    59b. Singh, B., Murphy, A., Maher, C., & Smith, A. E. (2024). Time to form a habit: A systematic review and
    meta-analysis. *Healthcare*, 12(23), 2488. https://pmc.ncbi.nlm.nih.gov/articles/PMC11641623/
60. Dai, H., Milkman, K. L., & Riis, J. (2014). The fresh start effect. *Management Science*, 60(10), 2563-2582.
    https://faculty.wharton.upenn.edu/wp-content/uploads/2014/06/Dai_Fresh_Start_2014_Mgmt_Sci.pdf
61. Milkman, K. L., et al. (2021). Megastudies improve the impact of applied behavioural science. *Nature*, 600, 478-483.
    https://ideas.repec.org/a/nat/nature/v600y2021i7889d10.1038_s41586-021-04128-4.html
62. Hulleman, C. S., Schrager, S. M., Bodmann, S. M., & Harackiewicz, J. M. (2010). A meta-analytic review of achievement
    goal measures. *Psychological Bulletin*, 136(3), 422-449.
    62b. Van Yperen, N. W., Blaga, M., & Postmes, T. (2014). A meta-analysis of self-reported achievement goals and nonself-
    report performance across three achievement domains. *PLoS ONE*, 9(4), e93594.
63. Ames, C. (1992). Classrooms: Goals, structures, and student motivation. *Journal of Educational Psychology*, 84(3),
    261-271; Epstein, J. (1989). Family structures and student motivation.
64. Harwood, C. G., Keegan, R. J., Smith, J. M. J., & Raine, A. S. (2015). A systematic review of the intrapersonal
    correlates of motivational climate perceptions in sport and physical activity. *Psychology of Sport and Exercise*, 18,
    9-25. https://researchportal.bath.ac.uk/en/publications/a-systematic-review-of-the-intrapersonal-correlates-of-motivation/
65. Festinger, L. (1954). A theory of social comparison processes. *Human Relations*, 7, 117-140.
    65b. Zell, E., & Alicke, M. D. (2010). The local dominance effect in self-evaluation. *Personality and Social
    Psychology Review*, 14(4), 368-384.
66. Garcia, S. M., Tor, A., & Gonzalez, R. (2006). Ranks and rivals: A theory of competition. *Personality and Social
    Psychology Bulletin*, 32, 970-982. https://cris.haifa.ac.il/en/publications/ranks-and-rivals-a-theory-of-competition/
    66b. Garcia, S. M., & Tor, A. (2009). The N-effect. *Psychological Science*, 20(7), 871-877.
    https://public.websites.umich.edu/~smgarcia/pubs/n-effect.pdf
67. Kuziemko, I., Buell, R. W., Reich, T., & Norton, M. I. (2014). "Last-place aversion": Evidence and redistributive
    implications. *Quarterly Journal of Economics*, 129(1), 105-149. https://www.nber.org/papers/w17234
68. Barankay, I. (2012). Rank incentives: Evidence from a randomized workplace experiment (working paper).
    https://repository.upenn.edu/bepp_papers/75 ; summary: https://knowledge.wharton.upenn.edu/article/why-its-sometimes-better-not-to-tell-employees-where-they-stand/
69. Patel, M. S., et al. (2019). Effectiveness of behaviorally designed gamification interventions with social incentives
    for increasing physical activity (STEP UP). *JAMA Internal Medicine*, 179(12), 1624-1632.
    https://pmc.ncbi.nlm.nih.gov/articles/PMC6735420
70. Jia, Y., Liu, Y., Yu, X., & Voida, S. (2017). Designing leaderboards for gamification. *CHI 2017*, 1949-1960.
    https://scholarworks.iupui.edu/bitstream/1805/17645/1/Jia_2018_designing.pdf
71. Gardner, M., & Steinberg, L. (2005). Peer influence on risk taking, risk preference, and risky decision making in
    adolescence and adulthood. *Developmental Psychology*, 41(4), 625-635. https://pubmed.ncbi.nlm.nih.gov/16060809/
72. Faccio, M., & McConnell, J. J. (2020). Death by Pokémon GO: The economic and human cost of using apps while driving.
    *Journal of Risk and Insurance*, 87(3), 815-849. https://econpapers.repec.org/RePEc:bla:jrinsu:v:87:y:2020:i:3:p:815-849
73. *Lemmon v. Snap, Inc.*, 995 F.3d 1085 (9th Cir. 2021). https://cdn.ca9.uscourts.gov/datastore/opinions/2021/05/04/20-55295.pdf
74. Strava support: Flagging a segment as hazardous.
    https://support.strava.com/en-us/articles/15402025-flagging-a-segment-as-hazardous
    74b. BikeRadar: Family sues Strava for cycling death. https://www.bikeradar.com/news/family-sues-strava-for-cycling-death
    74c. Cycling Weekly: Strava's Local Legends.
    https://www.cyclingweekly.com/news/latest-news/strava-unveil-new-segment-feature-that-lets-you-a-top-leaderboards-without-being-fastest-457564
75. Hamari, J., Koivisto, J., & Sarsa, H. (2014). Does gamification work? A literature review of empirical studies on
    gamification. *HICSS 2014*, 3025-3034.
    https://www.lescahiersdelinnovation.com/wp-content/uploads/2019/06/2014-hamari_et_al-does_gamification_work.pdf
76. Koivisto, J., & Hamari, J. (2019). The rise of motivational information systems: A review of gamification research.
    *International Journal of Information Management*, 45, 191-210.
    https://trepo.tuni.fi/bitstream/10024/115953/2/the_rise_of_motivational_2019.pdf
77. Sailer, M., & Homner, L. (2020). The gamification of learning: A meta-analysis. *Educational Psychology Review*, 32,
    77-112. https://link.springer.com/article/10.1007/s10648-019-09498-w
78. Mazeas, A., Duclos, M., Pereira, B., & Chalabaev, A. (2022). Evaluating the effectiveness of gamification on physical
    activity: Systematic review and meta-analysis of randomized controlled trials. *JMIR*, 24(1), e26779.
    https://www.jmir.org/2022/1/e26779
79. Howe, K. B., et al. (2016). Gotta catch'em all! Pokémon GO and physical activity among young adults. *BMJ*, 355,
    i6270. https://www.bmj.com/content/355/bmj.i6270
80. Rodrigues, L., et al. (2022). Gamification suffers from the novelty effect but benefits from the familiarization
    effect. *International Journal of Educational Technology in Higher Education*, 19, 13.
    https://link.springer.com/article/10.1186/s41239-021-00314-6
81. Hamari, J. (2017). Do badges increase user activity? A field experiment on the effects of gamification. *Computers in
    Human Behavior*, 71, 469-478.
    https://webpages.tuni.fi/gamification/2018/09/20/badges-increase-user-activity-a-field-experiment-on-the-effects-of-gamification/
    81b. Hamari, J. (2013). Transforming homo economicus into homo ludens. *Electronic Commerce Research and Applications*,
    12(4), 236-245.
82. Kluger, A. N., & DeNisi, A. (1996). The effects of feedback interventions on performance. *Psychological Bulletin*,
    119(2), 254-284. https://cris.huji.ac.il/en/publications/the-effects-of-feedback-interventions-on-performance-a-historical/
83. Fitz, N., Kushlev, K., Jagannathan, R., Lewis, T., Paliwal, D., & Ariely, D. (2019). Batching smartphone notifications
    can improve well-being. *Computers in Human Behavior*, 101, 84-94. https://scholars.duke.edu/publication/1402953
84. Proposed EU Digital Fairness Act, COM(2026) 1100, 11 November 2026: Osborne Clarke summary
    https://www.osborneclarke.com/insights/proposed-eu-digital-fairness-act-targets-addictive-design-dark-patterns-and-unfair ;
    Euronews https://www.euronews.com/2026/11/11/eu-targets-subscription-traps-addictive-design-and-hidden-fees-with-new-digital-rules ;
    legislative train https://www.europarl.europa.eu/legislative-train/package-consumer-protection/file-digital-fairness-act
    84b. European Parliament (12 December 2023). New EU rules needed to address digital addiction.
    https://www.europarl.europa.eu/news/en/press-room/20231208IPR15767/new-eu-rules-needed-to-address-digital-addiction
85. Digital Services Act, Regulation (EU) 2022/2065, Article 25. https://www.springlex.eu/en/packages/dsa/dsa-regulation/article-25/
    85b. EEA status of the DSA. https://www.efta.int/eea-lex/32022R2065 (and Nkom, Internet in Norway 2026)
86. ICO, Age Appropriate Design Code, standard 13: nudge techniques.
    https://ico.org.uk/for-organisations/uk-gdpr-guidance-and-resources/childrens-information/childrens-code-guidance-and-resources/age-appropriate-design-a-code-of-practice-for-online-services/13-nudge-techniques/
87. Google Play Developer Policy: Real-Money Gambling, Games, and Contests (simulated gambling; gamified loyalty programmes).
    https://support.google.com/googleplay/android-developer/answer/9877032
88. Forbrukerrådet (2022). Insert Coin: How the gaming industry exploits consumers using loot boxes.
    https://storage02.forbrukerradet.no/media/2022/05/2022-05-31-insert-coin-publish.pdf
89. Berdichevsky, D., & Neuenschwander, E. (1999). Toward an ethics of persuasive technology. *Communications of the ACM*,
    42(5), 51-58. https://cacm.acm.org/magazines/1999/5/7904-toward-an-ethics-of-persuasive-technology/fulltext
90. Weber, P., Grönewald, L., & Ludwig, T. (2022). Reflection on the Octalysis framework as a design and evaluation tool.
    *GamiFIN 2022*, CEUR Workshop Proceedings vol. 3147. https://ceur-ws.org/Vol-3147/paper8.pdf
    90b. Chou, Y. White hat vs black hat gamification. https://yukaichou.com/gamification-examples/white-hat-vs-black-hat-gamification/
91. Fogg, B. J. (2009). A behavior model for persuasive design. *Persuasive '09*.
    https://behaviordesign.stanford.edu/resources/fogg-behavior-model
92. Eyal, N. (2014). *Hooked: How to Build Habit-Forming Products*. Portfolio. Summary and critique:
    https://www.shortform.com/blog/hooked-loop/
93. Center for Humane Technology. https://humanetech.com/about-us/
94. Nielsen Norman Group. Progressive disclosure. https://www.nngroup.com/articles/progressive-disclosure/
    94b. Nielsen Norman Group. Hamburger menus and hidden navigation hurt UX metrics. https://www.nngroup.com/articles/hamburger-menus/
95. Carroll, J. M., & Carrithers, C. (1984). Training wheels in a user interface. *Communications of the ACM*, 27(8),
    800-806. https://researcher.watson.ibm.com/publications/training-wheels-in-a-user-interface
96. Findlater, L., & McGrenere, J. (2007). Evaluating reduced-functionality interfaces according to feature findability
    and awareness. *INTERACT 2007*. https://faculty.washington.edu/leahkf/pubs/Interact2007-findlater.pdf ; Findlater, L.,
    & McGrenere, J. (2010). Beyond performance: Feature awareness in personalized interfaces. *International Journal of
    Human-Computer Studies*, 68(3), 121-137.
97. Andersen, E., et al. (2012). The impact of tutorials on games of varying complexity. *CHI 2012*, 59-68.
    https://grail.cs.washington.edu/projects/game-abtesting/chi2012/
98. Settles, B., & Meeder, B. (2016). A trainable spaced repetition model for language learning. *ACL 2016*.
    https://aclanthology.org/P16-1174/
99. Metcalfe, J. (2017). Learning from errors. *Annual Review of Psychology*, 68, 465-489.
    https://pubmed.ncbi.nlm.nih.gov/27648988/
100. Bryant, F. B., Smart, C. M., & King, S. P. (2005). Using the past to enhance the present: Boosting happiness through
     positive reminiscence. *Journal of Happiness Studies*, 6, 227-260.
     https://link.springer.com/content/pdf/10.1007/s10902-005-3889-4.pdf
101. World Health Organization. Gaming disorder (ICD-11, 6C51). https://www.who.int/news-room/q-a-detail/gaming-disorder
102. Griffiths, M. (2005). A "components" model of addiction within a biopsychosocial framework. *Journal of Substance
     Use*, 10, 191-197. https://irep.ntu.ac.uk/id/eprint/7171/
103. Rodden, K., Hutchinson, H., & Fu, X. (2010). Measuring the user experience on a large scale: User-centered metrics for
     web applications (the HEART framework). *CHI 2010*. https://research.google/pubs/pub36299/
104. US GAO (2012). Workplace safety and health: Better OSHA guidance needed on safety incentive programs (GAO-12-329).
     https://www.gao.gov/products/gao-12-329
105. NASA Aviation Safety Reporting System: confidentiality and incentives to report.
     https://asrs.arc.nasa.gov/overview/confidentiality.html
106. Knecht, W. R. (2013). The "killing zone" revisited: Serial nonlinearities predict general aviation accident rates from
     pilot total flight hours. *Accident Analysis and Prevention*, 60, 50-56; FAA CAMI report DOT/FAA/AM-12/15.
     https://rosap.ntl.bts.gov/view/dot/25145
107. Jachimowicz, J. M., Duncan, S., Weber, E. U., & Johnson, E. J. (2019). When and why defaults influence decisions: A
     meta-analysis of default effects (*d* = 0.68; relevant to choosing safe defaults for the game layer). *Behavioural Public
     Policy*, 3(2), 159-186. https://ideas.repec.org/a/cup/bpubpo/v3y2019i02p159-186_00.html
108. Csikszentmihalyi, M. (1990). *Flow: The Psychology of Optimal Experience*. Harper & Row.
109. Nicholls, J. G. (1984). Achievement motivation. *Psychological Review*, 91(3), 328-346; Elliot, A. J., & McGregor,
     H. A. (2001). A 2 x 2 achievement goal framework. *Journal of Personality and Social Psychology*, 80(3), 501-519.
110. Kahneman, D., & Tversky, A. (1979). Prospect theory. *Econometrica*, 47(2), 263-291.
111. Gal, D., & Rucker, D. D. (2018). The loss of loss aversion: Will it loom larger than its gain? *Journal of Consumer
     Psychology*, 28(3), 497-516.
112. Campbell, D. T. (1979). Assessing the impact of planned social change. *Evaluation and Program Planning*, 2(1), 67-90;
     Strathern, M. (1997). "Improving ratings": Audit in the British university system. *European Review*, 5(3), 305-321
     (the usual wording of Goodhart's law); Kerr, S. (1975). On the folly of rewarding A, while hoping for B. *Academy of
     Management Journal*, 18(4), 769-783.
113. Wilde, G. J. S. (1982). The theory of risk homeostasis: Implications for safety and health. *Risk Analysis*, 2(4),
     209-225.
