# Learning cards for Garud: research and design

Committee report 4 of 5 (learning cards). Written 24 December 2026 for the lead, who merges the five reports into
`docs/GAME_CONCEPT.md`. Research only: nothing here is built or approved by the owner. Every example card in section 4 is a
**draft that needs instructor review** before any pilot sees it.

The owner's request (brief, section 11): after the game layer, "cards like Duolingo or similar to facilitate learning wherein
a user enters their flying level/experience at the time of registration and the learning cards are stacked accordingly",
and "really high quality".

## The short version

1. The cards should rest on the two learning techniques with the strongest evidence: **retrieval practice** (answering,
   not rereading) and **spacing** (coming back at growing gaps). Everything else is secondary.
2. Scheduler: **FSRS-6**, the open algorithm Anki now uses, in pure Kotlin on the phone, fully offline. On the largest public
   benchmark (about 350 million reviews from 10 000 Anki users) it predicts memory far better than Duolingo's own half-life
   regression, and better than Anki's old SM-2 for 99.6% of users. Keep every review in a log so a later FSRS version can
   replace it.
3. Three memory targets: safety-critical cards (reserve, collapses, storms, cloud) held at 95% recall, core cards at 90%,
   nice-to-know at 85%.
4. Sessions of 2 to 3 minutes, 5 to 7 cards, stop at any card, no hearts, no energy, no leagues, a weekly goal instead of a
   daily streak. Mistakes cost nothing: they are how retrieval practice works.
5. Judgement is trained with **scenario cards** in the style of aviation's scenario-based training and aeronautical decision
   making, with answers from a panel of experts drawn from the Paragliding Atlas podcast guests.
6. Content follows the federations' own syllabi (USHPA, BHPA, APPI, DHV, FFVL, SHV) mapped onto five Garud levels, L0
   student to L4 expert, in eight domains. About 380 cards cover it all; the first release needs 150.
7. Placement at sign-up: declared level, federation rating, hours and flights (read from the imported logbook when there
   is one), then a 12-question adaptive quiz. Safety-critical units are never skipped.
8. Garud's own data adapts the stack: first thermal flight, a collapse-like moment, a new site, a long layoff, a new wing,
   a logged manoeuvre, an airspace warning or a go/no-go reason each suggest the right cards, always on the ground and never
   as a nudge to fly.
9. Content quality: every card carries its sources, author, reviewer, review date, level and region; two reviewers for
   safety-critical cards; review-by dates; a remote kill switch; a "report this card" button. Bundled JSON plus remote
   updates, as the site guide already does.
10. First 150 cards: drafted from cited sources by the owner with Claude, reviewed by 6 to 10 instructors and experts from
    the podcast, in about 8 weeks of part-time work. The January 2027 Kenya tours are the first test group.

---

## 1. Learning science: what the evidence says and what Garud adopts

### 1.1 Forgetting is fast, then slows; spacing fights it

- **Forgetting curve.** Ebbinghaus's 1885 curve was replicated by [Murre and Dros (2015)](https://pmc.ncbi.nlm.nih.gov/articles/PMC4492928):
  one participant relearning lists after 20 minutes to 31 days gave results similar to the original, with a small upward
  jump at 24 hours (probably sleep). Memory loss is steep in the first days and then flattens; each successful retrieval
  flattens it further.
- **The best gap grows with how long you need to remember.** [Cepeda et al. (2008)](https://pubmed.ncbi.nlm.nih.gov/19076480/)
  tested more than 1 350 people with study gaps up to 3.5 months and final tests up to a year later. The best gap was about
  20 to 40% of a one-week retention interval but only 5 to 10% of a one-year interval. Pilots need emergency procedures for
  seasons and years, so their review gaps must stretch to months. A fixed "review every week" rule wastes time; a scheduler
  that stretches gaps after each success is the right tool.
- **Skills decay, and thinking skills decay faster.** The meta-analysis by
  [Arthur et al. (1998)](https://www.gwern.net/doc/psychology/spaced-repetition/1998-arthur.pdf) found skill loss going from
  almost nothing just after training to an effect size of about -1.4 after more than a year of non-use, with cognitive and
  accuracy-based tasks decaying more than physical and speed-based ones. A
  [2025 meta-analysis in Psychological Bulletin](https://pubmed.ncbi.nlm.nih.gov/40455501/) put the half-life of training gains
  at about 6.5 months for accuracy measures. This is the scientific case for refresher packs before the season and after a
  layoff, which Garud's currency check (Wave 7, 7.2) already detects.

### 1.2 Schedulers compared

| Scheduler | How it works | Evidence | Fit for Garud |
|---|---|---|---|
| Leitner boxes (1972) | Cards move up a box when right, back to box 1 when wrong; each box has a longer gap ([summary](https://en.wikipedia.org/wiki/Leitner_system)) | Simple; Duolingo's first version used it, and their half-life model halved its error | Too coarse; no use of response history |
| SM-2 (Wozniak, 1987, published 1990) | Ease factor starts at 2.5; gaps 1 day, 6 days, then previous gap times the ease factor; grade below 3 restarts; ease never below 1.3 ([SuperMemo](https://super-memory.org/english/ol/sm2.htm)) | Anki's default for decades; does not predict a probability of recall | Workable, but beaten by every modern model |
| Half-life regression (Duolingo, [Settles and Meeder, ACL 2016](https://aclanthology.org/P16-1174/)) | Recall p = 2^(-gap/h), half-life h = 2^(weights x features), weights trained on millions of reviews | Error cut by more than 45% against baselines; daily engagement up 12% in Duolingo's live test ([code](https://github.com/duolingo/halflife-regression)) | Needs a large training set; Garud has none at the start |
| FSRS ([algorithm](https://github.com/open-spaced-repetition/awesome-fsrs/wiki/The-Algorithm)) | Three numbers per card: difficulty, stability, retrievability; a power-law forgetting curve; 21 trained parameters in FSRS-6 | Best open model on the public benchmark (below); default parameters work before any training | **Chosen.** Small, offline, well documented, many implementations |
| Birdbrain (Duolingo, [2020](https://blog.duolingo.com/learning-how-to-help-you-learn-introducing-birdbrain)) | Not a memory scheduler: estimates learner ability and exercise difficulty to pick exercises at the right difficulty | Duolingo's A/B tests: learners learned more and came back more; over 20% of lessons personalised by October 2020 | Borrow the idea, at small scale (a simple Elo-style difficulty estimate) |

**The benchmark.** The [srs-benchmark](https://github.com/open-spaced-repetition/srs-benchmark) uses 9 999 Anki collections and
about 350 million reviews. Lower log loss is better; RMSE(bins) measures calibration (how far predicted recall is from
measured recall, [explained here](https://expertium.github.io/Benchmark.html)).

| Model | Log loss | RMSE (bins) | AUC |
|---|---|---|---|
| FSRS-7 (newest, 34 parameters) | 0.3401 | 0.0634 | 0.7167 |
| FSRS-7 with default parameters | 0.3620 | | |
| **FSRS-6** (21 parameters, in Anki since 2025) | **0.3460** | **0.0653** | **0.7034** |
| FSRS-5 | 0.3561 | 0.0742 | 0.7010 |
| Duolingo half-life regression (HLR) | 0.4694 | 0.1275 | 0.6369 |
| Ebisu v2 | 0.4989 | 0.1627 | 0.6051 |
| LSTM neural network (heavy, needs training) | 0.3332 | 0.0538 | 0.7329 |

The benchmark's author reports that FSRS-6 has lower log loss than Anki's SM-2 for 99.6% of users, with the fair caveat that
SM-2 was never designed to predict probabilities ([source](https://expertium.github.io/Benchmark.html)). Neural models are a
little better still but need per-user training and a lot of data; they are not worth it for a phone app with a few hundred
cards.

**Birdbrain in more detail.** Duolingo's [IEEE Spectrum article (February 2023)](https://spectrum.ieee.org/duolingo) says the
first version was a logistic model "inspired by item response theory", updated after every answer by one step of gradient
descent, which they note is a generalisation of the Elo rating system; version 2 (May 2022) is a recurrent network. Its job
is to keep learners "at the edge of their abilities". Garud cannot train such a model, but an Elo-style estimate per card and
per pilot does the same job at small scale: it orders new cards and picks scenario variants of the right difficulty.

### 1.3 Retrieval practice and feedback

- **Testing beats rereading, after a delay.** In [Roediger and Karpicke (2006)](https://pubmed.ncbi.nlm.nih.gov/16507066/),
  students who were tested remembered more at two days and one week than students who restudied; restudying only won on a
  test five minutes later. That five-minute win is why rereading feels effective and is not. Washington University's
  [press release](https://source.washu.edu/2006/03/repeated-testtaking-better-for-retention-than-repeated-studying/) gives
  61% against 40% after a week.
- **The two techniques with "high utility".** The review by
  [Dunlosky et al. (2013)](https://www.aft.org/ae/fall2013/dunlosky) rated practice testing and distributed practice highest of
  ten techniques; interleaving, elaborative interrogation and self-explanation "promising" (moderate); rereading, highlighting,
  summarising and mnemonics low.
- **The nearest proven model for Garud: spaced education in medicine.** B. Price Kerfoot's randomised trials sent doctors and
  students short clinical scenarios with multiple-choice questions and explanations at spaced intervals. A
  [2007 trial](https://pubmed.ncbi.nlm.nih.gov/17209889/) improved medical students' retention; a
  [2012 trial with practising urologists](https://pubmed.ncbi.nlm.nih.gov/22664558/) used 40 validated questions, retired each
  question once it was answered correctly twice in a row, showed relative performance, and raised guideline knowledge while
  being well accepted. Short scenario questions, an explanation, spacing and a retirement rule: that is very close to what
  Garud needs.
- **Multiple choice works, with conditions.** Wrong options can be remembered as true (the "negative suggestion effect",
  Roediger and Marsh 2005); immediate feedback with the right answer largely removes it
  ([Butler and Roediger 2008](https://pubmed.ncbi.nlm.nih.gov/18491500/)). Plausible, competitive wrong options make learners
  retrieve related knowledge ([Little and Bjork](https://bjorklab.psych.ucla.edu/wp-content/uploads/sites/13/2017/01/LittleBjorkMC2014.pdf)).
  So: always give the correct answer and why at once; use three or four plausible options; never "all of the above".
- **Confident mistakes are the most teachable.** The hypercorrection effect: errors made with high confidence are more likely
  to be corrected after feedback, and stay corrected after a week, though some return later
  ([review](https://pmc.ncbi.nlm.nih.gov/articles/PMC4036076), [one-week study](https://pubmed.ncbi.nlm.nih.gov/21989771/)).
  So each answer carries a one-tap confidence mark, and confident errors come back sooner.
- **A failed attempt still helps.** [Kornell, Hays and Bjork (2009)](https://pubmed.ncbi.nlm.nih.gov/19586265/) found that
  unsuccessful retrieval attempts followed by the answer enhance learning. Asking before teaching is fine, and a system that
  punishes wrong answers (Duolingo's old hearts) works against learning.
- **Successive relearning.** Rawson, Dunlosky and colleagues showed that retrieving until correct within a session and then
  relearning across days gives durable retention ([summary](https://www.unh.edu/teaching-learning-resource-hub/sites/default/files/media/2023-06/itow-successive-relearning-dunlosky-greve-badali-wissman-rawson.pdf)).
  In Garud a card missed in a session returns once at the end of that session, then goes to the scheduler.
- **How hard should it be?** [Wilson et al. (2019)](https://pmc.ncbi.nlm.nih.gov/articles/PMC6831579) showed that for simple
  learning systems the best training error rate is about 15% (the "85% rule"); the authors themselves warn it was derived for
  simple binary tasks. Together with Birdbrain's "edge of abilities" aim, it supports a target of roughly 80 to 90% correct
  per session.

### 1.4 Interleaving, elaboration, worked examples, personal relevance

- **Interleave similar categories.** Kornell and Bjork (2008) showed that mixing painters' works during study improved
  classifying new paintings, while learners believed the opposite. The meta-analysis by
  [Brunmair and Richter (2019)](https://pubmed.ncbi.nlm.nih.gov/31556629/), 59 studies, found a moderate effect (g = 0.42),
  strongest when categories look alike and weaker or negative for word lists and expository text. Cloud types, wing reactions
  and airspace classes are exactly the "similar categories" case: introduce each one on its own, then mix them in review.
- **Ask why.** Elaborative interrogation and self-explanation are moderate-utility techniques (Dunlosky). Andy Matuschak's
  [guide to writing prompts](https://andymatuschak.org/prompts/) adds that explanation prompts make facts meaningful and are
  "especially valuable when studying procedures".
- **Worked examples for beginners, problems for experts.** The expertise reversal effect
  ([Kalyuga et al. 2003; review](https://www.uky.edu/~gmswan3/EDC608/Kalyuga2007_Article_ExpertiseReversalEffectAndItsI.pdf)):
  guidance that helps novices can hurt experts. Garud shows a worked example first at L0 and L1 (for instance a cloud base
  calculation worked through), and goes straight to the problem at L2 and above, with the explanation folded away.
- **Personal relevance.** Material related to oneself is remembered better (the self-reference effect,
  [Symons and Johnson 1997](https://digitalcommons.lib.uconn.edu/chip_docs/9), 129 studies). Cards built from the pilot's own
  flight ("At 12:41 your wing unloaded...") use this.

### 1.5 Judgement training in aviation

- **Aeronautical decision making.** The FAA's [Pilot's Handbook of Aeronautical Knowledge, chapter 2](https://www.faa.gov/sites/faa.gov/files/04_phak_ch2.pdf)
  teaches the five hazardous attitudes with their antidotes (anti-authority: "Follow the rules. They are usually right";
  impulsivity: "Not so fast. Think first"; invulnerability: "It could happen to me"; macho: "Taking chances is foolish";
  resignation: "I'm not helpless. I can make a difference"), the IMSAFE self-check (illness, medication, stress, alcohol,
  fatigue, emotion), the PAVE checklist (pilot, aircraft, environment, external pressures) and the 3P and DECIDE models. All
  translate directly to paragliding; "external pressures" is the friend at launch saying "go now".
- **Does judgement training work?** A Flight Safety Foundation summary ([Harris 1994](https://flightsafety.org/hs/hs_mar-apr94.pdf))
  reports six US government-sponsored evaluations in which decision training improved pilots' decision making by 8% (a
  voluntary, loosely structured programme) to 46% (a structured ground school with simulator), measured on observation flights
  where hidden decision situations were staged; three helicopter operators saw human-error accident rates fall by up to 54%
  after introducing such training (before-and-after figures, not trials). Old evidence, but consistent: structured judgement
  practice changes behaviour.
- **Scenario-based training.** The FAA calls scenario-based training an integral part of today's aviation training
  ([Aviation Instructor's Handbook, chapter 7](https://www.faa.gov/sites/faa.gov/files/regulations_policies/handbooks_manuals/aviation/aviation_instructors_handbook/09_aih_chapter_7.pdf)),
  and the research report for its industry training standards puts it plainly: "in SBT, the scenario is the curriculum". That
  controlled study at Embry-Riddle ([French et al. 2005](https://www.faa.gov/sites/faa.gov/files/training_testing/training/fits/research/erau.pdf))
  randomly assigned 27 instrument pilots to scenario-based or manoeuvre-based training: the scenario group scored better on 5
  of 8 piloting measures and never worse. Small, but supportive.
- **Learning from experts' choices.** Gary Klein's naturalistic decision research found that experts recognise situations
  rather than compare options. His ShadowBox method has trainees answer a scenario, then compare their choice and reasons with
  a panel of experts ([ShadowBox](https://www.shadowboxtraining.com/?p=556)). Evidence is still small, but the method suits
  Garud unusually well: the Paragliding Atlas archive is a ready-made panel of experts.
- **The Swiss federation already does this.** The SHV/FSVL publishes its [2025 oral question catalogue for practical exams](https://shv-fsvl.ch/fileadmin/files/redakteure/Allgemein/Ausbildung/Pruefungen/FragenkatalogPraxispruefungen_Jan2025_EN.pdf)
  in English with sample answers: "The lift under a cloud is stronger than expected. What is the best technique (3-4 steps)
  to get away from the cloud quickly...?", "Name two situations in which you would deploy the rescue parachute". These are
  scenario cards in all but name, and a good model for tone and depth.

### 1.6 Microlearning and how long a card should be

- **"Microlearning" as such has thin evidence.** A [2025 systematic review in Heliyon](https://pubmed.ncbi.nlm.nih.gov/39882484/)
  calls the results "scattered and mixed"; a higher-education meta-analysis pooled only five studies. Short lessons do not
  help by being short; they help because they make frequent spaced retrieval easy to fit into a day.
- **One idea per card.** Wozniak's [rules for formulating knowledge](https://www.supermemo.com/en/archives1990-2015/articles/20rules)
  put the minimum information principle near the top (rule 4): simple items, short answers, cloze deletion for beginners.
  Matuschak's five properties for prompts: focused, precise, consistent, tractable, effortful.
- **Session arithmetic.** Adults read non-fiction at about 238 words a minute
  ([Brysbaert 2019, summary](https://www.bps.org.uk/research-digest/most-comprehensive-review-date-finds-average-persons-reading-speed-slower)).
  A 60-word prompt takes about 15 seconds and a 60-word explanation another 15; with thinking time a card takes 30 to 45
  seconds. A 2 to 3 minute session therefore holds 5 to 7 cards, a scenario counting as two.
- **Limits adopted:** prompt at most 60 words (scenarios 90), options at most 12 words each, feedback at most 70 words, a
  takeaway line of at most 12 words, one idea per card.

### 1.7 Duolingo: what serves learning and what serves engagement

| Element | What it is | Helps learning? | Risk | Garud |
|---|---|---|---|---|
| Path (from [November 2022](https://blog.duolingo.com/new-duolingo-home-screen-design)) | One linear sequence with practice built in; reviews "strategically timed... previously at the user's discretion" ([NBC](https://www.nbcnews.com/tech/tech-news/duolingos-update-redesign-luis-von-ahn-interview-rcna44655)) | Yes: sequencing plus spaced review | Rigid; users petitioned against it | Yes, a path per level, but pilots may open any unit |
| Short, varied exercises with instant feedback | Several formats in one lesson | Yes: retrieval with feedback | Little | Yes: eleven card types (section 4) |
| Adaptive difficulty (Birdbrain) | Exercises at the edge of ability | Yes (Duolingo A/B tests) | None at Garud's scale | Simple Elo estimate |
| Spaced review (half-life regression) | Words come back before they are forgotten | Yes | None | FSRS-6 |
| XP | Points for activity | Weak: rewards volume, not mastery | "Farming" easy lessons | Show cards mastered and recall strength, not raw points |
| Daily streak | Days in a row | Mixed: frequent return enables spacing; Duolingo says 7-day-streak learners are 3.6 times more likely to finish a course (observational, [Duolingo, 2022](https://blog.duolingo.com/how-duolingo-streak-builds-habit)) | Broken streaks lead people to abandon the activity ([Silverman and Barasch 2023](https://www.colorado.edu/business/faculty-research/2023/04/19/or-track-how-broken-streaks-affect-consumer-decisions)); anxiety | Weekly goal (for example 3 learning days a week) with rest days; never punish a gap |
| Streak freeze and repair | Protect or restore a streak | Engagement only: two freezes raised daily active learners by 0.38% | Little | Not needed with a weekly goal |
| Leagues | Weekly leaderboards | No direct learning effect | Competitiveness and herding are the main forms of "gamification misuse" ([Mogavi et al. 2022](https://arxiv.org/abs/2203.16175)) | Off by default; at most private groups (tour group, club) |
| Hearts, then energy | Mistakes cost lives; since [3 July 2025](https://blog.duolingo.com/duolingo-energy/) every exercise costs energy | No: Duolingo itself said hearts were not "the most effective way to support learning" and that beginners were twice as likely to run out mid-lesson | Punishes the errors that drive learning; energy limits free practice | Never |
| Notifications | Daily reminders | Help return, which spacing needs | Nagging | At most one a day at the pilot's chosen time, never while recording |

The overall evidence on gamification in education is modestly positive: a meta-analysis found small effects on cognitive
(g = 0.49) and motivational (g = 0.36) outcomes, with behavioural effects less stable
([Sailer and Homner 2020](https://link.springer.com/article/10.1007/s10648-019-09498-w)). Duolingo's own efficacy studies
report reading and listening results comparable to several university semesters
([Jiang et al. 2021](https://experts.nau.edu/en/publications/evaluating-the-reading-and-listening-outcomes-of-beginning-level-/)),
but they are company-funded and independent research is limited. The fair reading: Duolingo's learning engine (short varied
retrieval, feedback, adaptive difficulty, spaced review) is sound; much of the game layer around it is tuned for daily active
users. Garud takes the engine and only the gentle parts of the game layer.

### 1.8 Design rules Garud adopts

1. Every card is a retrieval task followed at once by the correct answer and why.
2. Spacing by FSRS-6 with a target recall per card: 0.95 safety-critical, 0.90 core, 0.85 nice-to-know.
3. Sessions of 2 to 3 minutes, 5 to 7 cards, stop after any card, fully offline.
4. Difficulty aimed at about 80 to 90% correct; a mistake costs nothing and brings the card back.
5. A one-tap confidence mark on every answer; confident errors come back sooner.
6. New ideas introduced one at a time; similar ideas mixed in review.
7. Judgement taught through scenarios with an expert panel and the ADM tools (PAVE, IMSAFE, hazardous attitudes) adapted to
   paragliding.
8. Guidance fades with level: worked examples at L0 and L1, problems first from L2.
9. Personal cards from the pilot's own flights.
10. A weekly learning goal, not a daily streak; no hearts, energy or leagues by default.
11. Success is measured as learning (recall after 30 days, calibration of confidence), never as time in the app.
12. Ground only. The cards are unavailable while Garud is armed or recording (rule 5), and nothing in the learning layer
    unlocks, rewards or suggests flying.

---
## 2. What a paraglider must know, by level

### 2.1 How the federations structure levels and theory

| Federation | Levels | Theory and what is examined | Source |
|---|---|---|---|
| USHPA (US) | P1 Beginner, P2 Novice, P3 Intermediate, P4 Advanced, P5 Master | A written exam at P1 to P4. P2: 8 h ground school (weather, launches, danger signs such as "high wind, dust blowing, white caps, swaying trees, smoke laying down and lenticular clouds", landing, equipment, site orientation), 35 flights, 7 flying days, reserve deployment in a harness, verbal knowledge of a 25% asymmetric collapse, right-of-way rules, PLF. P3: 30 flying days, 90 flights, 20 h; ridge rules, thermal right of way, FAR 103, sectional charts and airspace, stalls, spins and collapses; analysis of "wind shadows, gradients, lift, sink, laminar air, turbulence and rotors". P4: 250 flights, 80 days, 75 h (25 in thermals), 5 sites, 5 canopies. P5: 400 h, 500 flights, a points system. Each rating carries recommended operating limits (P2: base wind 12 mph, gusts 15 mph, thermals up to 200 fpm; P3: 15 and 18 mph, thermals up to 500 fpm, no "significant vertical cloud development") | [SOP 12-02](https://cdn.shopify.com/s/files/1/2630/5424/files/SOP-12-02_4.pdf) |
| BHPA (UK) | Elementary Pilot, Club Pilot (Novice, may fly unsupervised in the club environment), Pilot, Advanced Pilot | Pilot exam: one paper, 1 h 45 min, three sections (air law and navigation, meteorology, flight theory with a 5-from-13 free choice), 70% needed in every section. Syllabus includes charts, ATZ and MATZ, QFE, QNH and 1013, rules of the air, VMC and VFR, fronts, cloud types, convection with ELR, DALR and SALR, tephigrams, anabatic and katabatic winds, sea breezes, wave, synoptic charts, lift and stall, drag curves, polar curve, altimeters and varios | [Pilot exam syllabus](https://dhpc.org.uk/assets/files/Exam%20Revision%20Material/Pilot_Exam_Syllabus%20pdf.pdf), [mock exams](https://www.bhpa.co.uk/safety/mock_exams), BHPA Pilot Handbook (Mark Dale, 4th edition 2023) |
| APPI (international) | APPI 1 Discover, 2 Explore, 3 Pilot, 4 Progress, 5 Advanced | Levels 1 and 2 fly "under instructor control with radio contact"; 3 flies independently; 4 needs a recent APPI 3 theory exam, 50 flights and 30 hours on 3 sites, plus soaring and thermalling certificates; 5 is "fully autonomous" after more than a year at APPI 3. Theory covers "weather, mechanics of flight, air-laws, piloting and equipment" | [Rules](https://flyappi.org/rules_and_regulations/), [APPI 4](https://flyappi.org/education_system/appi_4_progress/), [APPI 5](https://flyappi.org/education_system/appi_5_advanced/) |
| DHV (Germany) | A-Lizenz (restricted), B-Lizenz (unrestricted) | Theory examined by subject area: the shortened exam lists Flugpraxis (flight practice), Technik, Luftrecht (air law) and Meteorologie; the DHV examiner instructions (as summarised in search results; check before use) give 30 questions per area at A level with 75% needed in each. The DHV instructor course adds airspace, ICAO chart and navigation, psychology, human factors, and safety, accidents and risk management | [Instructor theory syllabus](https://www.dhv.de/media/seiten/02_fliegen/Ausbildung/FluglehrerIn/Gleitschirm/AWLLehrplanTheorie.pdf), [examiner instructions](https://www.dhv.de/media/seiten/02_fliegen/Rechtsgrundlagen_Ausbildung/Prueferanweisung_fuer_Gleitsegel-Pilotenpruefungen_aktuell.pdf) |
| FFVL (France) | Brevet initial (green), Brevet de pilote (blue), Brevet de pilote confirmé (brown) | Initial: fly without assistance at the training site in calm weather; 30-question multiple choice. Pilote: autonomy on all sites in varied weather; 60 questions. Confirmé: 30 questions plus two open questions and practical modules. Minimum ages 12, 14 and 16. Official manual: *Le manuel du vol libre* (2025 edition, Ménégoz and Jacques) | [Overview](https://www.sport-decouverte.com/magazine/formation-parapente-pilote/), [manual](https://export.side.fr/en/9791095743682-le-manuel-du-vol-libre-2025) |
| SHV/FSVL (Switzerland) | Licence after school, with practical exam | Five theory subjects (equipment, aerodynamics, flight practice, legislation, meteorology); oral scenario questions with sample answers published in English for 2025 | [Oral catalogue 2025](https://shv-fsvl.ch/fileadmin/files/redakteure/Allgemein/Ausbildung/Pruefungen/FragenkatalogPraxispruefungen_Jan2025_EN.pdf) |
| FAI IPPI card (SafePro Para, formerly ParaPro) | Stages 1 to 5 | A common yardstick: 1 ground skimming, 2 altitude gliding, 3 active flying, 4 soaring, 5 senior pilot ([SAHPA](https://sahpa.co.za/membership/ippi-card/)). National mappings differ: the BHPA maps Elementary Pilot to stage 2, Club Pilot to 4 and Advanced Pilot to 5 ([BHPA](https://www.bhpa.co.uk/safety/overseas/)); HPAC in Canada maps its P2 to 3, P3 to 4 and P4 to 5 ([HPAC](https://2024.hpac.ca/ippi-card/)) | FAI [SafePro Para 2025](https://ciam.fai.org/sites/default/files/civl/documents/safepro_para_2025.pdf) (not readable from the research box; check its stage text) |

Three things stand out. All federations examine the same four pillars (weather, flight theory and equipment, air law,
flight practice including emergencies), and the newer syllabi add human factors and risk management. The level ladders
differ in names but agree in shape: supervised student, newly autonomous pilot, pilot at many sites, cross-country pilot,
expert. And the same rating can mean different things in different countries, so Garud's levels are for ordering cards only.

### 2.2 Garud's five levels

| Level | Who | Roughly equivalent to | What the cards aim at |
|---|---|---|---|
| **L0 Student** | In school, supervised flights | USHPA P1, BHPA EP, APPI 1 to 2, DHV basic training, FFVL before the brevet initial, IPPI 1 to 2 | Understand what the instructor is teaching; launch, approach and landing; wind you can see; kit; basic rules; what to do if something goes wrong |
| **L1 New pilot** | Just licensed, local flying, first soaring and thermals | USHPA P2, BHPA Club Pilot, APPI 3, DHV A, FFVL brevet initial, IPPI 3 | The "post-school gap": days not to fly, active flying, collapses, reserve, airspace basics, personal limits |
| **L2 Pilot** | Thermal flying at many sites, first cross-country | USHPA P3, BHPA Pilot, APPI 4, DHV B, FFVL brevet de pilote, IPPI 4 | Forecast reading, storms, cloud, speed to fly, thermalling technique, airspace in practice, SIV knowledge, human factors |
| **L3 XC pilot** | Regular cross-country, mountains, travel | USHPA P4, BHPA Advanced Pilot, APPI 5, FFVL brevet de pilote confirmé, IPPI 5 | Mountain weather, landing out, remote incidents, wing classes beyond EN-B, risk management on long days |
| **L4 Expert** | Guides, coaches, competition and tandem pilots | USHPA P5, instructors, guides | Briefing groups, incident leadership, coaching others, competition safety |

The equivalence column is approximate and is shown to the pilot as "roughly". A level never decides what a pilot may fly;
it only decides which cards come first.

### 2.3 Eight domains

| Code | Domain | Covers |
|---|---|---|
| W | Weather | Wind, thermals, lapse rates, clouds, valley and sea breezes, foehn, fronts, storms, convergence, forecasts |
| A | The wing and flight theory | Lift, angle of attack, stall, speed range, polar, speed bar, EN classes, wing behaviour |
| T | Flying technique | Ground handling, launch, approach and landing, active flying, ridge soaring, thermalling, cross-country technique |
| E | Emergencies and incidents | Collapses, cravats, stalls, spins and parachutal stall (understanding, not self-teaching), rapid descent, cloud suck, reserve, tree and water landings, first aid, rescue |
| L | Air law, airspace and right of way | Rules of the air, right of way, airspace classes, VMC minima, charts, altimeter settings, NOTAMs, national rules |
| G | Gear | Checks, reserve repack, line checks, harness, helmet, carabiners, instruments and the app |
| H | Decisions and human factors | Personal limits, go or no-go, PAVE and IMSAFE adapted, hazardous attitudes, peer pressure, fear and confidence, fatigue, hypoxia, cognitive bias |
| S | Sites and cross-country | Site briefings, new-site checklist, route planning, landing out, retrieve |

### 2.4 Units by level

Card counts are targets. Units marked **SC** are safety-critical (target recall 0.95, two reviewers, never skipped by
placement). The last column links each unit to Garud features and podcast episodes from the
[Paragliding Atlas library](https://paraglidingatlas.com/library.html) that suit clips or reviewers.

**L0 Student (about 50 cards)**

| Unit | Topic | Cards | Ties in Garud and the archive |
|---|---|---|---|
| W0.1 | Wind you can see: strength and direction signs, gusts, the gradient near the ground, danger signs | 8 | Weather screen |
| W0.2 | Air over terrain: lift band, lee and rotor, venturi at gaps, turbulence behind trees and buildings | 6 | Diagram cards |
| T0.1 | Layout, checks and launch: a fixed pre-flight routine (leg straps, buckles, reserve pin and handle, helmet, lines and risers, wind and airspace clear), forward and reverse inflation, when to abort **SC** | 8 | Pre-flight check screen |
| T0.2 | Approach and landing: pattern legs, judging height, into wind, flare timing, PLF, gradient, strong wind | 8 | Glide page, back-to-take-off verdict |
| A0.1 | How the wing flies: angle of attack, brake travel, stall, trim speed, pendulum | 5 | |
| G0.1 | Kit basics: parts of wing and harness, reserve handle, helmet, care | 4 | Gear log |
| E0.1 | If something goes wrong: the reserve as a concept, tree landing, water landing, PLF, first aid and calling for help **SC** | 6 | SOS card |
| L0.1 | Right of way basics: head-on, converging, landing priority to the lower aircraft, launch only when clear | 4 | |
| H0.1 | Learning safely: IMSAFE for pilots, saying no, listening on the radio | 2 | Readiness check |

**L1 New pilot (about 100 cards; the most important level)**

| Unit | Topic | Cards | Ties |
|---|---|---|---|
| W1.1 | Thermals: heating, triggers and release, lapse rates (dry about 1 °C per 100 m), stability, cumulus, cloud base from temperature and dew point (about 125 m per °C of spread), timing through the day | 10 | Weather screen (Garud already computes cloud base this way); Ep 42 Ivelin Kalushkov |
| W1.2 | Local winds: valley and mountain winds, anabatic and katabatic flow, sea breeze, the afternoon and evening changes | 8 | Panchgani sea breeze |
| W1.3 | Days not to fly: overdevelopment, gust fronts, foehn signs, strong wind aloft, fronts, rain **SC** | 10 | Go or no-go reasons |
| A1.1 | Speed and control: speed range, minimum sink and best glide, speed bar basics, brake pressure, pitch and roll | 8 | Polar in Settings |
| T1.1 | Active flying: keeping the wing overhead, pitch on thermal entry and exit, roll, feeling pressure | 8 | Collapse-like moments (7.6) |
| T1.2 | Ridge soaring and top landing: ridge rules, traffic, beat length, top landing approach | 8 | |
| T1.3 | First thermals: entry, turning, bank, staying in, leaving, etiquette, collision avoidance | 8 | Thermal assistant (6.2); Ep 80 Brett Janaway |
| E1.1 | Collapses: asymmetric, frontal, cravat; priorities near the ground **SC** | 8 | Ep 32 Helmut Schrempf (expert view) |
| E1.2 | Getting down fast: big ears with speed bar, B-stall and spiral as concepts taught on courses, which to use when **SC** | 6 | SIV log (7.5) |
| E1.3 | Reserve: when to throw, how, after opening, landing, handle drills, repack **SC** | 8 | Gear log repack reminder; Ep 41 Urs Haari |
| L1.1 | Airspace and air law basics: classes, clearances, VMC minima, chart symbols, QNH, QFE and standard pressure, NOTAMs | 8 | Airspace layer (I2), altimeter setting (6.4) |
| G1.1 | Gear checks: line checks, reserve repack interval, harness, carabiners, what EN classes mean for pilots | 6 | Gear log (P2); Ep 37 Alain Zoller, Ep 22 carabiners |
| H1.1 | Decisions: personal limits, PAVE for pilots, hazardous attitudes, pressure at launch, the post-school gap, coming back after a layoff | 8 | Go or no-go and limits (7.1), currency (7.2); Ep 72 Dunning-Kruger |

**L2 Pilot (about 80 cards)**

| Unit | Topic | Cards | Ties |
|---|---|---|---|
| W2.1 | Reading forecasts: soundings, inversions, top of lift against cloud base, wind by height, instability, what models get wrong | 10 | Weather screen; Ep 42 |
| W2.2 | Air mass features: convergence, sea-breeze fronts, cloud streets, wave | 6 | |
| W2.3 | Storms in depth: life cycle, outflow, gust fronts arriving before the rain, when to land **SC** | 6 | Bir site briefing |
| A2.1 | Polar and speed to fly: best glide tangent, MacCready, sink and headwind | 6 | Speed to fly (A4) |
| T2.1 | Thermalling technique: centring, bank, reading the vario, drift | 8 | Centring replay (A1), thermal assistant |
| T2.2 | Strong conditions: active flying on bar, accelerated collapses, turbulence near terrain | 6 | |
| T2.3 | Hard landings: slope, thermic top landing, turbulence, crosswind, strong wind | 6 | |
| E2.1 | Cloud: cloud suck signs, exits, why entering cloud is illegal under VFR **SC** | 6 | SHV oral catalogue |
| E2.2 | Advanced incidents: spiral dive and g-force, blackout risk, parachutal stall in rain, full stall and spin as concepts, what an SIV course trains **SC** | 8 | SIV log; Ep 32 |
| L2.1 | Airspace in practice: CTR and TMA, flight levels against QNH, cloud distances, restricted and danger areas, NOTAM checks | 8 | Airspace warnings, altimeter setting |
| G2.1 | Instruments: varios, altimeter settings, batteries, live tracking | 4 | Bluetooth vario (6.1), battery planner (6.5) |
| H2.1 | Human factors: fatigue, water, cold, hypoxia above 3 000 m, cognitive bias, pressing on | 6 | Ep 73 Dr Matt Wilkes, Ep 71 Yvonne Dathe |

**L3 XC pilot (about 55 cards)**

| Unit | Topic | Cards | Ties |
|---|---|---|---|
| W3.1 | Mountain meteorology: valley wind systems, foehn in depth, subsidence, shear, venturi | 8 | |
| A3.1 | Beyond EN-B: classes C and D, passive safety, aspect ratio, two-liners | 5 | Ep 66 Tom Lolies, Ep 79 Luc Armant |
| T3.1 | XC technique: glide decisions, final glide, route choice, cloud streets, gaggles | 10 | Task and final glide (I4); Ep 56 |
| E3.1 | Landing out and remote incidents: choosing a field from height, power lines, crops, terraces, trees, water, rescue, a night out **SC** | 10 | Retrieve (S1), live tracking (S2), crash detection (S3) |
| L3.1 | Cross-border and competition rules, XContest rules | 6 | XC score (I4) |
| H3.1 | Risk management: consequence over probability, metacognition, fatigue on long days, personal minima per site | 8 | Ep 45 Will Gadd, Ep 76 Beni Kälin and Helmut Schrempf |
| S3.1 | XC lines at the Atlas sites | 8 | Site guide |

**L4 Expert (about 25 cards)**

| Unit | Topic | Cards | Ties |
|---|---|---|---|
| H4.1 | Guiding and briefing a group: structure, radio, group go or no-go, client limits | 8 | Tour mode (T1) |
| E4.1 | Incident leadership: scene safety, first aid, rescue coordination, reporting to the federation | 8 | SOS, crash detection |
| T4.1 | Coaching others: reading a debrief with a student, running scenario sessions | 5 | Licence logbook (7.4) |
| T4.2 | Competition safety and scoring basics | 4 | Ep 58 and Ep 64 |

**How the path is laid out.** Each level is one path, its units roughly in the order of the tables above; safety-critical
units are never left to the end. Every unit lists the units it builds on (the `after` field in section 6.3), so a
pilot placed at L2 in weather but L1 in air law gets a mixed path. Site packs and air law packs are side branches that open
beside the path when they apply (home country, a tour, a new site). Each level ends with a checkpoint: ten mixed cards from
the whole level, a review rather than an exam, after which the next level's path is shown first. Nothing is hidden: any unit
can be opened from the full map at any time.

### 2.5 Region packs and site packs

- **Air law packs (about 8 cards each):** EU rules of the air (SERA) with notes for Germany, Switzerland and France; the UK;
  the US (FAR Part 103, whose operating rules cover hazardous operations, daylight, right of way, congested areas, certain
  airspace, restricted areas, visual reference and cloud clearance: [14 CFR 103 subpart B](https://www.law.cornell.edu/cfr/text/14/part-103/subpart-B));
  India (Himachal Pradesh's [Aero Sports Rules 2022](https://thesecretariat.in/policy/himachal-pradesh-aero-sports-rules-2022)
  require registration with the state Tourism Department before flying; an [amendment](https://www.tribuneindia.com/news/himachal/aero-sports-rules-amended-safety-norms-made-stringent)
  tightened safety norms); Kenya (no public paragliding rules found; the owner's open question about PAK membership and AMREF
  cover in the brief belongs here).
- **Regional differences are real and must be tagged.** Two examples found while researching:
  - *Overtaking on a ridge.* The DHV's English flying rules, which summarise the common rules of the European Hang Gliding
    and Paragliding Union (EHPU), say
    "Overtake to the right at a safe distance. Overtake to the left only if right is not possible"
    ([DHV](https://www.dhv.de/media/seiten/08_en/GermanFlyingRules/DHV-Ausweichregeln-A2-engl.pdf)); some gliding clubs
    ([Midland Gliding Club](https://www.midlandgliding.club/wp-content/uploads/2015/05/Ridge-Flying-Rules.pdf)) and a US state
    rule ([Vermont](https://www.law.cornell.edu/regulations/vermont/12-004-Code-Vt-R-12-020-004-X)) teach passing between the
    other glider and the ridge. The same DHV sheet notes that in Europe there are no
    legally binding rules specific to thermal flying and ridge soaring, and that in some countries they are only federation
    recommendations.
  - *Distance from cloud.* Under SERA.5001, above 3 000 ft AMSL (or 1 000 ft above terrain, whichever is higher) a VFR flight
    must stay 1 500 m horizontally and 300 m vertically from cloud, in every class including G
    ([EASA](https://www.easa.europa.eu/en/document-library/easy-access-rules/online-publications/easy-access-rules-standardised-european?page=13),
    [UK CAA](https://regulatorylibrary.caa.co.uk/923-2012/Content/Regs/01250_SERA5001_VMC_visibility_and_distance_from_cloud_minima.htm),
    [DHV for Germany](https://dhv.de/en/sites-nature/airspace-germany)). Many pilots thermal to cloud base in the Alps; the
    cards must teach the law as written, say where national exceptions exist (the UK changed its low-level class G minima in
    2021, see the [CAA SERA pages](https://www.caa.co.uk/sera)), and have an instructor in each region check the wording.
- **Site packs:** Kerio Valley (8), Bir Billing (10), Panchgani (8), plus a generic new-site checklist (6). They are written
  from the bundled site guide (`app/src/main/assets/sites/atlas.json`, taken from paraglidingatlas.com and marked "not yet
  checked on the ground"), so they inherit its sources and its review status, and each links its podcast episode
  (Nikolay Yotov for Kenya, Eddie Colfox and Jigish Gohil for Bir, Vistasp Kharas for Panchgani).
- **Total:** about 50 + 100 + 80 + 55 + 25 cards by level, about 40 in air law packs and 32 in site packs: roughly 380.

### 2.6 What accident data says about where to put the weight

- The BHPA's incident reports from 2000 to 2014 (1 759 incidents) were analysed by
  [Feletti et al. (2017)](https://eprints.leedsbeckett.ac.uk/id/eprint/4037/). Club Pilots, the newly qualified rating, made
  42.3% of the reports and had higher shares of major (70.6%) and fatal (2.9%) injuries than qualified pilots. Lower-limb
  injuries, the ankle most of all, were the most common, which points at landings. The yearly fatality rate for paragliding was
  47.1 per 100 000 participants.
- An older study of 283 injuries to 218 pilots in Germany, Austria and Switzerland (1987 to 1989) found 181 during landing,
  28 at launch and 9 in flight, with the lower limbs most often hurt; the authors asked for better landing-technique training
  ([Krüger-Franke, Siebert and Pförringer 1991](https://pmc.ncbi.nlm.nih.gov/articles/PMC1478830)).
- The DHV's 2024 statistics had 385 reports involving German pilots, 167 with serious injuries and 10 fatal
  ([DHV 2024](https://www.dhv.de/media/seiten/02_fliegen/Sicherheit/Unfaelle/Dateien/Unfallstatistik/Gleitschirm/2024_Unfallstatistik_GS.pdf),
  figures from search results; the PDF was not readable from the research box).

So L1 carries the most cards, launch and landing judgement get more weight than manoeuvres, and weather judgement and
personal limits sit in the safety-critical set.

---
## 3. Placement at sign-up, and adaptation from flight data

### 3.1 Placement: four inputs, three minutes

The owner's idea is that "a user enters their flying level/experience at the time of registration and the learning cards are
stacked accordingly". Self-reports alone are unreliable (the Dunning-Kruger theme of Ep 72 is exactly this), so placement
combines what the pilot says, what the logbook shows and a short quiz.

1. **Declared level** in plain words, one tap: "Not flying yet or in school", "Just licensed", "I fly thermals at several
   sites", "I fly cross-country", "I guide, coach or compete". This maps to L0 to L4.
2. **Rating and experience:** federation and rating (the same list as the licence logbook, 7.4, so nothing is asked twice),
   years flying, total hours, flights in the last 12 months, date of the last flight, typical flying (coastal ridge, inland
   thermal, high mountains, tandem, competition), SIV course done, reserve ever thrown, home country (decides the air law
   pack). Wing class comes from the pilot profile (F1).
3. **The logbook, when there is one.** After an IGC import (R5) Garud already knows hours, flights, sites, thermal flights,
   cross-country distances and highest altitude. If the declared hours and the logbook disagree, Garud asks once ("You said
   50 hours; your imported flights add up to 120. Use 120?").
4. **A 12-question placement quiz, adaptive, about three minutes.** Four domains (weather, wing and emergencies, air law and
   right of way, decisions), three questions each. Each domain starts at the declared level; a right answer moves the next
   question up a level, a wrong one moves it down. Every question offers "I don't know", which counts as wrong without any
   penalty, and asks for a confidence tap. The result is a starting level per domain, not one number: a pilot can be L3 in
   weather and L1 in air law.

**What placement does:** units below the placed level are marked "known"; their cards enter the scheduler as already
reviewed once, so they return for a check within days to weeks instead of being taught from scratch. Units at the placed
level start as new.

**What placement never does:** skip a safety-critical unit (every **SC** unit is scheduled for review at every level), lock
any content (all units can be opened from the path), or judge what the pilot may fly. A pilot can retake placement, or
"test out" of a unit with a five-card check, at any time.

**Calibration later.** Item difficulty starts as the author's level estimate. Proper item response calibration needs
hundreds of answers per question ([CAT overview](https://en.wikipedia.org/wiki/Computerized_adaptive_testing)); with opt-in
anonymous statistics (section 6.6) the placement questions can be recalibrated after the first few hundred pilots.

### 3.2 Adapting as the pilot learns

- **Mastery, not completion.** A unit is "done" when every card has been seen and each card's last review met its recall
  target; it is "strong" when every card's stability is above 30 days. The path shows done and strong units; nothing decays
  visibly or turns red.
- **Difficulty.** A small Elo-style rating per pilot and per card (the idea behind Birdbrain's first version) orders new cards
  and chooses between easier and harder variants of a scenario, aiming at 80 to 90% correct.
- **Guidance fades with level.** At L0 and L1 a numeric or procedural card shows a worked example the first time; from L2 the
  problem comes first and the explanation is folded away (expertise reversal, section 1.4).
- **Seasonality.** A pilot who flies from March to October gets a pre-season pack in late February built from the cards
  with the lowest predicted recall, safety-critical first.

### 3.3 Signals from Garud's own data

Garud already detects most of the moments a coach would use. Each one suggests a small set of cards. Suggestions appear on
the debrief ("Learn from this flight: 2 cards"), in the pre-flight check's currency row, or in the next session; they are
always optional.

| Signal | Where it comes from in Garud | Cards suggested | When |
|---|---|---|---|
| First flight with a real thermal climb | Flight events: `ThermalEntered` and `ThermalLeft` with height gained (F4, `data/FlightEvents.kt`) | T1.3 first thermals and etiquette; a from-your-flight card | Debrief, next session |
| A collapse-like moment | Active piloting debrief (7.6, `data/Collapses.kt`), medium or high confidence only | T1.1 active flying, E1.1 collapses; a from-your-flight card | Debrief, next morning |
| "I had a scare" | Return after a scare plan (7.3, `data/ScarePlan.kt`) | Fear and confidence cards; clip from Ep 33 (Kinga Masztalerz) | After marking; worded as support, never as "get back up" |
| New site | Currency flag `SITE` (7.2) | The Atlas site pack if it is an Atlas site, otherwise the new-site checklist | Pre-flight currency row, morning layout |
| First flight of the season (60 days or more) | Currency flag `SEASON` (7.2) | A 10-card refresher: reserve, launch, landing, active flying, limits, weather signs | Before the first flight back |
| New wing | Currency flag `WING` (7.2), gear log | Reading the manual, what its EN class means, brake travel and speed bar on a new wing, first flights in calm air | When the wing changes |
| A manoeuvre confirmed | SIV and manoeuvre log (7.5): big ears, B-stall, spiral, wingover, collapses, full stall, spin, reserve | The matching E units (understanding, risks, what an instructor checks) | After confirming the tag |
| An SIV course flag | SIV log (7.5) | E2.2 before and after the course | Pilot's choice |
| An airspace warning in flight | Airspace warnings (I2) | L1.1 or L2.1, plus the card for that airspace class | Debrief |
| A terrain clearance warning | Terrain (I3) | Low-level judgement and landing options | Debrief |
| A go or no-go reason | Go or no-go (7.1): `GUST`, `SPREAD`, `WIND_ALOFT`, `THERMALS`, `BASE`, `RAIN` | One micro-card explaining that factor ("Why the gust spread matters") | When the pilot opens the reasons for an hour |
| Low readiness | Readiness (B2, 6.7) | IMSAFE and fatigue cards | Morning, as information only |
| Above 3 000 m on a flight | The track | Hypoxia and cold (H2.1) | Debrief |
| First cross-country over 10 km | Cross-country score (I4) | XC units brought forward in the path (T3.1, E3.1) | Debrief |
| Joined a tour group | Tour mode (T1) | The destination's site pack, assigned by the guide | Before the trip |

**"Unlocking", the Garud way.** The research brief suggested that a first thermal flight could unlock the thermalling unit. In Garud every
unit is visible from the first day, because hiding safety knowledge until after the event would be the wrong way round.
What the event changes is the path: the unit moves to the front, gets a "your first thermal" mark and a card made from that
flight. The pilot gets the sense of discovery; nobody waits for a flight to read about thermals.

**Rules for every trigger.** A trigger only adds learning. It never unlocks, rewards or recommends flying anything; no card
ever says "you are ready for" a condition or a manoeuvre. Signals derived from motion data stay labelled "beta, a guide, you
decide", as the rest of the app does. Nothing is shown in the air.

---
## 4. Card types, with two example cards each

### 4.0 What every card has, and how a session runs

- **One card, one screen:** a prompt; optional media (photo, diagram, map, audio clip); the interaction; then two buttons,
  "Check: sure" and "Check: guessing" (the confidence mark from section 1.3); then the feedback: the correct answer, why, a
  one-line takeaway, the source line, and "Report this card". Safety-critical cards add a footer: "A guide for your
  training: your instructor and your manuals come first."
- **A session** ("Today: 3 minutes"): 5 to 7 cards. Due reviews first, safety-critical and lowest predicted recall first,
  then one or two new cards from the current unit, at most one scenario; domains mixed. A card answered wrongly comes back once
  at the end of the session. The end screen says what changed ("4 cards stronger, 1 back tomorrow"). The pilot can stop after
  any card and nothing is lost.
- **On the phone:** one-handed, Bento look in light and dark, heavy type, large text option, haptic tick on answer, no
  timers, no hearts or energy. Everything works offline; podcast clips are an optional download with captions from the
  episode transcript.
- **Ground only:** the Learn screen is unavailable while Garud is armed or recording, and reminders are never sent then.
- **Images:** the owner's own photos first (the Kenya and India tours are a source), then guests' photos under a written
  licence, then Wikimedia Commons images under CC BY or CC BY-SA with the credit shown. WMO Cloud Atlas photos are not free to
  reuse: copyright stays with each photographer ([WMO](https://cloudatlas.wmo.int/en/copyright.html)). Technical diagrams
  (polar, cross-sections, airspace side views) are drawn in code from data so they are exact; decorative illustrations come
  from Canva, as the owner prefers.

All examples below are written for this report. **Every one is a draft and needs instructor review.** Ids follow the units
in section 2.4.

### 4.1 Recall cards (multiple choice or fill the gap)

For facts and rules that must come back instantly. Three or four plausible options, never "all of the above".

**L0.1-02 · Recall · L0 · Right of way · Region: Europe and UK · Core · Draft, needs instructor review**

> You are ridge soaring. Another paraglider comes towards you along the ridge at your height. The ridge is on your right.
> What do you do?

- **A. Hold your course: the pilot with the ridge on their left moves out. (correct)**
- B. Turn towards the ridge and pass inside them.
- C. Climb above them.
- D. Both of you turn left.

*Feedback:* Head-on in open air, both turn right. On a ridge, the pilot with the ridge on their right cannot turn right
without hitting it, so the pilot with the ridge on their left gives way by moving out. If they do not, do whatever avoids the
collision. *Takeaway:* Ridge on your left: you move out. *Sources:* DHV English flying rules (EHPU common rules, 2020); BHPA
guidance for visiting pilots. *Review note:* check that the region tag matches the federations that teach it this way.

**G1.1-03 · Recall · L1 · Gear · Global · Safety-critical · Draft, needs instructor review**

> How often should your reserve parachute be repacked?

- A. Only after it has been thrown.
- **B. As its manual says, usually every 6 to 12 months, and sooner after it gets wet or sandy. (correct)**
- C. Every three years.
- D. Once, when you buy it.

*Feedback:* The manufacturer sets the interval. Many manuals say 12 months; Advance recommends 6 months for a tightly packed
reserve and a repack after sand, damp or water; XC Magazine reports that the BHPA recommends 6 months. Garud's gear log
reminds you: set it to your reserve's interval. *Takeaway:* Your reserve's manual sets the repack interval. *Sources:*
[Advance SQR manual](https://manual.advance.ch/en/sqr_classic/934), [XC Magazine](https://xcmag.com/?p=72786), Garud gear log
(default 180 days, `data/Gear.kt`).

### 4.2 Scenario cards (judgement), with an expert panel

For decisions. Up to 90 words of situation, four options that are all things real pilots do, and after the answer an
"expert panel" box: what three reviewers chose and one line of why each (ShadowBox style, section 1.5). Panel answers are
collected during review; none are invented here.

**H1.1-04 · Scenario · L1 · Weather and decisions · Global · Safety-critical · Draft, needs instructor review**

> You took off from a mountain launch 40 minutes ago. You are now about 300 m below take-off height, over the valley, 1 km
> upwind of the main landing field. The windsock now stands straight out and the trees are moving. Your ground speed into
> the wind has dropped from 25 to 10 km/h. What now?

- A. Climb back to launch height in the next thermal and wait for it to calm down.
- **B. Go to the landing field now, staying upwind of it, and land with some speed and little brake. (correct)**
- C. Fly to the sheltered side of the village, behind the buildings, where the air is calmer.
- D. Stay up until the evening, when the wind usually drops.

*Feedback:* As the wind rises, your reach into it shrinks: land while you still move forward. Stay upwind of the field,
because obstacles downwind make rotor. Near the ground the wind gradient takes airspeed away, so keep speed and flare only to
stop; on the ground, turn to face the wing and collapse it at once. A: higher usually means stronger wind and drifting back.
C: the sheltered side is the lee. D: the wind can keep rising, and a storm's gust front can arrive before any rain.
*Takeaway:* Wind rising and you are low: land early, upwind, with speed. *Expert panel:* collected at review. *Sources:*
USHPA SOP 12-02 (Novice ground school: danger signs, "extra speed for handling gradient and turbulence", strong wind
landings); SHV 2025 oral catalogue (afternoon changes: "valley wind becomes stronger"); [NOAA SciJinks on gust
fronts](https://scijinks.gov/gust-fronts).

**H1.1-06 · Scenario · L1 · Decisions · Global · Core · Draft, needs instructor review**

> At launch the wind meter shows gusts of 30 km/h. Your own gust limit in Garud is 25. Three experienced pilots have just
> launched and look fine. A friend says: "It's flyable, go now before it gets stronger." What do you do?

- A. Launch in the next lull: if they are fine, you will be.
- **B. Stay on the ground: your limits are set for your skills and your wing, not theirs. (correct)**
- C. Launch, but fly straight out to the landing field.
- D. Launch now: waiting is worse if it strengthens.

*Feedback:* Other pilots' launches tell you about their skills and wings, not yours. Your friend's "go now" is what the FAA's
PAVE check calls an external pressure, and "it won't happen to me" is the hazardous attitude it calls invulnerability; its
antidote is "It could happen to me". Wait and watch, or pack up. *Takeaway:* Your limits, your call. *Sources:* FAA Pilot's
Handbook, chapter 2; Garud go or no-go and personal limits (7.1).

### 4.3 Sky reading cards (photo)

For recognising clouds and sky signs. Introduced one type at a time, then interleaved in review (section 1.4). Each card
names the photo it needs; the owner supplies or licenses it.

**W1.3-02 · Sky photo · L1 · Weather · Global · Safety-critical · Draft, needs instructor review**

*Photo needed:* cumulus with hard, cauliflower-like tops growing fast, taller than wide, dark flat base, around midday;
ideally three frames five minutes apart.

> 12:30. These clouds were small at 11:00. What are they, and what do they mean for the next hour?

- A. Cumulus humilis: weak, flat fair-weather cumulus, good for a gentle flight.
- **B. Cumulus congestus: strong upward growth that often becomes a cumulonimbus. Expect strong, rough lift; plan to land early. (correct)**
- C. Altocumulus lenticularis: a wave cloud, a sign of wind at altitude.
- D. Stratocumulus: spreading cloud that switches the thermals off.

*Feedback:* The WMO defines cumulus congestus as "strongly sprouting Cumulus with generally sharp outlines and often great
vertical extent"; its top "frequently resembles a cauliflower", and it "often develops into Cumulonimbus". Once the top
loses its sharp outline and turns fibrous, or there is lightning, thunder or hail, it is a cumulonimbus. The SHV's exam answers list towering cumulus growing fast and breaking through the inversion,
and spreading shade, as thunderstorm signs: "go for an early landing". *Takeaway:* Hard tops growing fast: land early.
*Sources:* [WMO Cloud Atlas, cumulus congestus](https://cloudatlas.wmo.int/en/species-cumulus-congestus-cu-con.html) and
[compared with cumulonimbus](https://cloudatlas.wmo.int/en/cu-con-compared-with-cb.html); SHV 2025 oral catalogue.

**W1.3-05 · Sky photo · L1 · Weather · Mountains · Safety-critical · Draft, needs instructor review**

*Photo needed:* smooth, lens-shaped clouds standing still over a range on a clear, warm day; if possible a cloud bank hugging
the far side of the crest.

> These smooth, lens-shaped clouds have sat over the range all morning. The valley is unusually clear and warm. Is it a
> flying day?

- A. Yes: smooth clouds mean smooth air.
- **B. Probably not: they show strong wind aloft and lee waves, often with foehn. Expect rotor and sudden gusts below. Check wind stations on passes and crests, and the pressure difference across the range. (correct)**
- C. Yes, but only once thermals start in the afternoon.
- D. Only if you stay below the clouds.

*Feedback:* Lens clouds form in the waves behind mountains when wind aloft is strong; MeteoSwiss describes lee waves,
with lenticular clouds and rotors, in foehn situations. The SHV's sample answer for spotting foehn: lenticular clouds at altitude and rotor
clouds over the mountains, then check wind stations on passes, the main ridge and foehn-prone stations, and the current
pressure difference. USHPA lists lenticular clouds among the danger signs in its Novice ground school. *Takeaway:* Lens
clouds standing still: wind aloft, think foehn. *Sources:* [MeteoSwiss on foehn](https://www.meteoswiss.admin.ch/weather/weather-and-climate-from-a-to-z/foehn.html);
SHV 2025 oral catalogue; USHPA SOP 12-02.

### 4.4 Map and airspace cards

For charts, airspace and altimeter settings, drawn as side views or simple invented charts (no real airspace that could go
out of date).

**L2.1-04 · Airspace · L2 · Air law · ICAO countries · Core · Draft, needs instructor review**

*Diagram:* side view with the airspace base labelled FL 95 and the pilot's altimeter on QNH 1003 showing 2 850 m.

> The airspace above you starts at FL 95. Today's QNH is 1003 hPa. Your altimeter, set to QNH, reads 2 850 m (about
> 9 350 ft). Are you below the airspace?

- A. Yes, about 150 ft (45 m) below it.
- **B. No, about 120 to 150 ft (35 to 45 m) inside it. (correct)**
- C. It depends only on the temperature.
- D. Flight levels and QNH altitudes are the same thing.

*Feedback:* A flight level is a height on the standard setting, 1013.25 hPa: FL 95 is 9 500 ft on 1013. Today's pressure is
10 hPa lower, and near sea level 1 hPa is about 27 to 30 ft (8 to 9 m), so FL 95 lies about 270 to 300 ft lower on your QNH
altimeter, at about 9 200 to 9 230 ft. At 9 350 ft you are inside it. On low-pressure days, flight-level airspace sits lower
than it looks; Garud checks it on the standard setting for this reason. *Takeaway:* Low pressure: flight-level airspace sits
lower. *Sources:* BHPA Pilot exam syllabus (QFE, QNH and 1013.2); Garud altimeter setting (Wave 6, 6.4).

**L2.1-06 · Airspace · L2 · Air law · Region: EU (SERA) · Core · Draft, needs instructor review**

*Diagram:* side view with terrain, a cumulus base at 2 800 m AMSL, the pilot climbing at 2 600 m in class G, and the
3 000 ft AMSL line marked.

> In an EU country you are climbing in class G airspace at 2 600 m AMSL under a cumulus whose base is at 2 800 m. You are
> well above 3 000 ft AMSL and more than 1 000 ft above the ground. Under the EU rules of the air (SERA), may you keep
> climbing?

- A. Yes, up to cloud base: class G only requires staying clear of cloud.
- **B. No: at this height you must stay 300 m below and 1 500 m to the side of cloud, so you should already be at or below 2 500 m. (correct)**
- C. Yes, if visibility is over 5 km.
- D. Only with a radio.

*Feedback:* SERA's cloud distances apply in every airspace class, G included, above 3 000 ft AMSL or 1 000 ft above terrain,
whichever is higher: 1 500 m horizontally and 300 m vertically, with 5 km visibility below FL 100. "Clear of cloud with the
surface in sight" applies only at or below that height, in classes F and G. National rules can differ: check yours.
*Takeaway:* EU, above 3 000 ft: 300 m below cloud. *Sources:* [EASA SERA.5001](https://www.easa.europa.eu/en/document-library/easy-access-rules/online-publications/easy-access-rules-standardised-european?page=13),
[UK CAA SERA.5001](https://regulatorylibrary.caa.co.uk/923-2012/Content/Regs/01250_SERA5001_VMC_visibility_and_distance_from_cloud_minima.htm),
[DHV airspace Germany](https://dhv.de/en/sites-nature/airspace-germany). *Review note:* a law card, not a comment on common
practice; each region's instructor checks national exceptions.

### 4.5 Diagram cards (tap or drag the spot)

For spatial understanding: where the rotor is, where the best glide is.

**W0.2-03 · Diagram · L0 · Weather · Global · Safety-critical · Draft, needs instructor review**

*Diagram:* cross-section of a ridge, wind from the left at 25 km/h, five zones to tap: (1) in front of and above the windward
face, (2) just above the crest, (3) behind the crest, low down, (4) far downwind, high up, (5) the flat ground in front.

> Tap where you expect rotor.

*Answer:* zone 3. *Feedback:* Air flowing over the crest cannot follow the lee slope; it breaks into turbulent eddies behind
and below the crest. Zone 1 is the lift band; zone 2 is often faster and compressed (venturi); zone 4 can still be rough well
downwind in strong wind. Stay in front of the ridge and never let the wind carry you behind it. *Takeaway:* Behind the ridge,
below the crest: rotor. *Sources:* USHPA SOP 12-02 (Novice: rotor possibilities; Intermediate: "wind shadows, gradients,
lift, sink, laminar air, turbulence and rotors").

**A2.1-02 · Diagram · L2 · Wing and flight theory · Global · Core · Draft, needs instructor review**

*Diagram:* a speed polar from Garud's generic EN-B polar (airspeed 20 to 55 km/h across, sink 0 to 3 m/s down) with a
draggable point.

> Drag the point to the speed that gives the best glide in still air.

*Answer:* where a straight line from the origin (zero speed, zero sink) just touches the curve. *Feedback:* Glide ratio is
speed divided by sink, so the flattest line from the origin that still touches the curve gives the best glide, and the
touching point is the best-glide speed, often near trim on a modern wing. Minimum sink, the top of the curve, is slower. In
sinking air or a headwind the best speed is faster: move the line's start up by the sink or right by the headwind and draw
the tangent again. Garud's speed to fly does this sum for you. *Takeaway:* Best glide: the tangent from the origin.
*Sources:* BHPA Pilot exam syllabus ("understand and be able to use a polar curve"); Garud speed to fly (A4).

### 4.6 "Explain why" cards (self-graded)

For understanding behind a rule. The pilot thinks (or types a few words), then sees the key points and marks "all", "most"
or "few"; that mark is the grade for the scheduler.

**E2.2-05 · Explain why · L2 · Emergencies · Global · Safety-critical · Draft, needs instructor review**

> Explain why a wet wing is more likely to go into a parachutal stall, and what that means for how you fly if rain catches
> you.

*Key points:* (1) Water beads on the leading edge and disturbs the airflow (flow separation), which makes the wing more prone
to parachutal stall. (2) So keep airspeed: hands up, speed bar or trimmers. (3) Do not use big ears to come down; use gentle
360s. (4) If it goes parachutal (wing overhead, no forward speed, high sink, soft brakes): push the speed bar or push the
A-risers forward as your manual says. Never pull the brakes. *Feedback:* Ozone: water "tends to bead on the leading edge
causing flow separation"; avoid flying a wet wing (dew included), do not use big ears, keep airspeed. Wing manuals add the
exit with speed bar or A-risers and warn that braking can turn it into a full stall. *Takeaway:* Wet wing: keep speed, no
ears, no brakes. *Sources:* [Ozone, flying in the rain](https://flyozone.com/paramotor/infozone/flying-in-the-rain);
[Nova deep stall section](https://www.manualslib.com/manual/2397862/Nova-Ibex-2.html?page=18).

**W1.1-08 · Explain why · L1 · Weather · Global · Core · Draft, needs instructor review**

> On a sunny day the cumulus bases often start low in the late morning and rise through the afternoon. Explain why.

*Key points:* (1) The base forms where rising air has cooled to its dew point. (2) Rising dry air cools about 10 °C per km,
its dew point falls only about 2 °C per km, so the gap closes about 8 °C per km: about 125 m of height per 1 °C of
difference between temperature and dew point at the ground. (3) Through the day the ground air warms while its dew point
stays about the same, so the difference grows and the base rises. *Feedback:* Garud's weather screen uses this rule. It holds
for cumulus formed by daytime thermals, not for layer cloud. A base that stays low on a warm day means moist air.
*Takeaway:* Spread times 125 m: cloud base above the station. *Sources:* [UBC ATSC 113 on cloud base](https://eoas.ubc.ca/courses/atsc113/flying/met_concepts/01-met_concepts/01d-ceilings/zlcl.html);
BHPA Pilot exam syllabus (convection, DALR); `Weather.cloudBaseAgl`.

### 4.7 Order-the-steps cards

For procedures that must run in sequence under stress. The pilot drags the steps into order.

**E1.3-04 · Order · L1 · Emergencies · Global · Safety-critical · Draft, needs instructor review**

> Put the reserve throw in order.

1. Decide: it is not recovering, or you are below your own throw height.
2. Look for the handle and grab it.
3. Pull the container out the way your harness manual says.
4. Look for clear air and throw hard into it, away from the wing and its lines.
5. Once it opens, stop the paraglider flying (pull it in by a brake, or the B or rear risers, as you were taught).
6. Sit upright, feet and knees together, ready to roll on landing.
7. After landing, collapse the reserve before the wind drags you.

*Feedback:* Steps 5 to 7 are the ones people forget. A paraglider that keeps flying can pull against the reserve
(downplaning). The SHV's exam answer: "Prevent the paraglider from re-inflating / flying, get in an upright position, legs
together." Your harness and reserve manuals decide how to pull and how to disable the wing; practise both in a harness
simulator or at a reserve clinic. *Takeaway:* Decide, grab, pull, throw, disable, upright, roll. *Sources:* SHV 2025 oral
catalogue; [Flybubble guide](https://flybubble.com/blog/how-to-deploy-your-reserve-parachute); USHPA SOP 12-02 (Novice:
reserve deployment in a harness, PLF). *Review note:* reviewers agree how step 5 is worded for low heights.

**T0.2-03 · Order · L0 · Technique · Global · Core · Draft, needs instructor review**

> Put the legs of a standard landing approach in order.

1. Downwind leg: beside the field, the wind behind you.
2. Base leg: across the wind at the far end.
3. Final: into wind, straight, with speed.
4. Flare: smoothly, near the ground, to stop.

*Feedback:* A pattern lets others predict where you will be and gives you three chances to adjust height: stretch or cut the
downwind, move the base, then commit on final. Some sites prescribe their own approach (a figure of eight, or a set side);
the DHV rules say "Observe the prescribed landing pattern". Learn each site's pattern before you fly there. *Takeaway:*
Downwind, base, final, flare, and the site's own pattern. *Sources:* USHPA SOP 12-02 (restricted landing field skill:
downwind, base and final legs); DHV English flying rules.

### 4.8 Estimate cards (numbers)

For the sums pilots do in their heads. A slider or number pad with an accepted range; L0 and L1 see a worked example the
first time.

**W1.1-09 · Estimate · L1 · Weather · Global · Core · Draft, needs instructor review**

> A weather station at take-off, 1 100 m above sea level, shows 26 °C and a dew point of 14 °C. Estimate the cumulus base
> above sea level.

*Accepted:* 2 400 to 2 800 m (best 2 600 m). *Worked example:* spread 26 - 14 = 12 °C; 12 x 125 m = 1 500 m above the
station; 1 100 + 1 500 = 2 600 m. *Feedback:* the rule is good to a couple of hundred metres for thermal cumulus from that
air; air from another slope or valley can give a different base. *Takeaway:* Spread times 125 m, plus the station height.
*Sources:* UBC ATSC 113; `Weather.cloudBaseMsl`.

**A2.1-05 · Estimate · L2 · Wing and technique · Global · Core · Draft, needs instructor review**

> You are 900 m above a landing field 7 km away. Your wing glides 8:1 at a trim speed of 35 km/h in still air. There is a
> 15 km/h headwind on the way. How far can you glide over the ground, and can you reach the field?

*Accepted:* 3.6 to 4.6 km, "no". *Worked example:* still air 900 m x 8 = 7.2 km, only 200 m to spare. Into the wind the
ground speed is 35 - 15 = 20 km/h with the same sink, so the glide over the ground is 8 x 20 / 35, about 4.6:1, and
900 m x 4.6 is about 4.1 km. *Feedback:* a headwind cuts your reach in proportion to ground speed, here by almost half. Going
faster into a headwind helps a little, not enough: turn towards a closer field early. Garud's Glide page shows "within
glide", "tight" or "out of glide" with the wind it measured. *Takeaway:* Headwind: reach shrinks with ground speed.
*Sources:* BHPA Pilot exam syllabus (glide ratio, polar); Garud Glide page (`data/Glide.kt`). Numbers are generic, like
Garud's generic EN-B polar.

### 4.9 Site briefing cards

For the hazards and local rules of one site, written from Garud's site guide so the two never disagree. Shown before a
first flight there, before a tour, and in review.

**S-BIR-04 · Site · L1 to L2 · Bir Billing · Region: India · Safety-critical · Draft, needs instructor review**

> Bir Billing, October, early afternoon. You are at 3 000 m on the front range, and the clouds over the main range behind
> are building fast and shading the slopes. What does the site briefing say?

- **A. Autumn can overdevelop here: watch how fast clouds build and land early rather than late. (correct)**
- B. Autumn days at Bir are stable: carry on west to Dharamshala.
- C. Climb to cloud base to see over the range.
- D. Wait in the house thermal for it to pass.

*Feedback:* Garud's site guide (from paraglidingatlas.com): "Autumn can overdevelop. On 17 October 2024 a pilot was carried
from 3 000 m to above 7 000 m inside a storm cloud. Watch how fast clouds build, and land early rather than late." The
landing field is busy (about 800 visiting pilots in autumn 2023): fly a full approach every time. *Takeaway:* Bir in autumn:
building clouds, land early. *Sources:* `assets/sites/atlas.json` (Bir Billing, "not yet checked on the ground"); Ep 3 Eddie
Colfox, Ep 4 Jigish Gohil. *Review note:* local reviewer, ideally Jigish Gohil (lives in Bir, runs paraguide.in).

**S-PAN-03 · Site · L1 · Panchgani · Region: India · Core · Draft, needs instructor review**

> Panchgani. You are low over a valley and must land out. Which field?

- A. Standing sugarcane next to the road: a soft landing.
- **B. A cut field near a road, after looking for power line poles and their shadows. (correct)**
- C. A small terrace on the slope below the road.
- D. Any green field: green means soft grass.

*Feedback:* The site guide: "In the valleys, land near a road in a field that has been cut. Never standing crops or
sugarcane." "Power lines are above ground: look for the poles and their shadows." USHPA's ground school puts it simply:
assume all roads have power lines. The local rule: below 1 800 m, start looking for a safe landing. *Takeaway:* Panchgani:
cut field, near a road, watch for poles. *Sources:* `assets/sites/atlas.json` (Panchgani); Ep 9 Vistasp Kharas; USHPA SOP
12-02. *Review note:* local reviewer, ideally Vistasp Kharas.

### 4.10 Podcast clip cards

The owner's archive is Garud's unfair advantage: 30 to 60 seconds of an expert, then one retrieval question, sometimes a
ground drill. Episode pages already carry chapter times and Whisper transcripts, which makes clips quick to find and caption.
Clips need each guest's written consent; each card links to the full episode, which also sends listeners to the podcast.

**E1.3-07 · Clip · L0 to L2 · Emergencies · Global · Safety-critical · Draft, needs instructor review**

*Clip:* Ep 41, Urs Haari, ["The Real Truth About Reserve Parachutes"](https://paraglidingatlas.com/episodes/urs-haari-the-real-truth-about-reserve-parachutes-a.html),
from the chapter "Why the procedure has to be in your unconscious" (33:43); 30 to 60 s chosen by the owner.

> What does Urs say your body should know?

- **A. Where the reserve handle is, without looking. (correct)**
- B. Which way the wind is blowing.
- C. Your wing's trim speed.
- D. Your reserve's certification number.

*Feedback:* His words: "Your body should know where the handle is, of your reserve parachute." The SHV's exam answers say the
same: grab the handle often to build a body memory of where it is. *Drill (ticked when done):* on the ground, sit in your
harness, close your eyes and reach for the handle five times; then once more with gloves on. *Sources:* episode page; SHV
2025 oral catalogue. *Review note:* guest consent for the clip.

**E1.1-06 · Clip · L2 to L3 · Emergencies · Global · Core · Expert view · Draft, needs instructor review**

*Clip:* Ep 32, Helmut Schrempf, ["Modernizing SIV Courses"](https://paraglidingatlas.com/episodes/helmut-schrempf-modernizing-siv-courses-how-this-new.html),
the passage with "the releasing is much more important than the pulling" (find in the transcript).

> In Helmut's view, which part of an input matters more when you come out of a manoeuvre?

- **A. The release. (correct)**
- B. How hard you pull.
- C. How long you hold it.
- D. Which hand goes first.

*Feedback:* His words: "the releasing is much more important than the pulling." This is one SIV instructor's view of how to
train; your instructor and your wing's manual decide what you do on your wing. *Sources:* episode page. *Review note:* the
guest checks the clip in context; the "expert view" label stays.

### 4.11 From-your-flight cards

Made on the phone from the pilot's own debrief, using the self-reference effect (section 1.4). They point at the moment and
teach the general knowledge on the ground; they never coach the pilot's specific flying, which stays rule 5's job.

**E1.1-F1 · From your flight · L1 · Emergencies · Global · Safety-critical · Draft, needs instructor review**

*Made when:* the active piloting debrief (7.6) found a collapse-like moment with medium or high confidence.

> On your flight on 21 December, at 12:41, Garud saw a collapse-like moment: the wing unloaded to 0.3 g and you were flying
> straight again 2.8 s later (beta, a guide). Whatever it was: what is the first priority after an asymmetric collapse?

- **A. Stop the turn and keep flying away from the hill and other pilots, with small smooth inputs: lean away from the collapsed side and a little brake on the open side, without over-braking it. (correct)**
- B. Pull both brakes hard to reopen the wing.
- C. Pump the collapsed side straight away, whatever the wing is doing.
- D. Throw the reserve at once.

*Feedback:* Wing manuals put direction first: hold your course with weight shift and gentle counter-braking, because the open
side carries all the load and too much brake can stall it. Most modern wings reopen by themselves; pump the collapsed side
only once direction is under control. Throw the reserve when it is not recovering and height is running out. Then look at
the moment on your chart: what were you doing just before? *Takeaway:* After a collapse: direction first, small inputs.
*Sources:* [Advance Omega manual](https://www.manualslib.de/manual/80649/Advance-Omega.html?page=46) (direction kept "by
controlled counter-braking", pumping the closed side); [XC Magazine](https://xcmag.com/?p=126); USHPA SOP 12-02 (Novice and
Intermediate: directional control in asymmetric collapses). *Review note:* SIV instructors differ on how much to counter-steer
on modern wings (Helmut Schrempf argues in Ep 32 that many pilots over-react); reviewers must agree the wording, and the card
must never read as an invitation to practise collapses.

**T1.3-F1 · From your flight · L1 · Right of way · Global · Core · Draft, needs instructor review**

*Made when:* the flight events (F4) show the pilot's first real thermal climb.

> Today you climbed in your first thermal: Garud counted 4 full circles and a best climb of 2.1 m/s. Next time, a glider is
> already circling in your thermal, turning left. You join it. Which way do you turn?

- **A. Left, the same way, joining on the outside without cutting in. (correct)**
- B. Right, so you can see each other.
- C. Whichever way your thermal assistant shows.
- D. Whichever way the highest glider is turning.

*Feedback:* The common European rule: "The first glider in the thermal establishes the turn direction for everyone." Join on
the outside and turn the same way; the Bir briefing says the same ("join on the outside and turn the way everyone else
turns"). On a slope, ridge rules come first. *Takeaway:* Join a thermal the way it is already turning. *Sources:* DHV English
flying rules (EHPU); Bir site guide.

---
## 5. Content pipeline, review and liability

### 5.1 Where the content comes from

In order of authority:

1. **Federation syllabi and exam syllabi** set scope and level: USHPA SOP 12-02, the BHPA Pilot exam syllabus and BHPA Pilot
   Handbook, APPI's levels, the DHV syllabus, the FFVL's *Le manuel du vol libre*, the SHV's oral catalogue.
2. **Rules as published:** SERA in EASA's Easy Access Rules, the UK CAA's regulatory library, 14 CFR Part 103, national rules
   (DHV airspace pages, Himachal Pradesh's Aero Sports Rules).
3. **Manufacturers' manuals** for wing behaviour and procedures (Ozone, Advance, Nova, Gin and others), and the EN 926
   class descriptions as the BHPA explains them ([BHPA table](https://dhpc.org.uk/assets/files/Exam%20Revision%20Material/Glider%20ratings%20-%20en926.pdf),
   for instance class A "for all pilots especially those in their first year of flying and for experienced pilots with
   limited currency, for example those who fly less than twenty five hours a year").
4. **Government aviation handbooks** (FAA Pilot's Handbook, Aviation Instructor's Handbook, Risk Management Handbook). Works
   of US federal employees generally carry no US copyright, but outside photos in them do.
5. **Meteorology references:** WMO Cloud Atlas definitions, MeteoSwiss, university course notes (UBC ATSC 113), NOAA.
6. **Books, paraphrased and cited, with short quotes only:** Burkhard Martens, *Thermal Flying* (third edition) and *Cross
   Country Flying* ([XC Magazine](https://xcmag.com/news/thermal-flying-new-edition-out-now/)); Dennis Pagen, *Understanding
   the Sky* (updated 2022); Kelly Farina, *Mastering Paragliding* ([Cross Country](https://www.xcmag.com/masteringparagliding/));
   Mark Dale, *BHPA Pilot Handbook* (4th edition, 2023); FFVL, *Le manuel du vol libre* (2025); Bruce Goldsmith, *Fifty Ways
   to Fly Better*. The research brief also named a book by "Jean-Claude Bérod": no paragliding book by that author could
   be found (the French catalogue lists a book of interviews with Patrick Bérod); the owner should say which title he meant.
7. **The owner's own material:** the site guide, the 92 episodes with transcripts, tour briefings, his photos.
8. **Accident reports and safety notices** (BHPA incident database, DHV accident reports, USHPA summaries) as raw material for
   scenarios, anonymised and paraphrased.

Not used: copied federation questions; photos without a licence (WMO Cloud Atlas photos included); forum posts as the only
source; machine-written text without a source behind it.

### 5.2 Copyright and permissions (a summary, not legal advice)

- **Facts are free, wording is not.** Copyright protects expression, not ideas, facts, methods or procedures (the
  idea-expression principle in TRIPS and the WIPO Copyright Treaty; [IViR overview](https://www.ivir.nl/publicaties/download/953.pdf)).
  Every card is written in Garud's own words and cites its sources.
- **Question banks are off limits without permission.** Individual questions are written works, and a question bank can also
  be protected as a database: the EU's sui generis database right protects a substantial investment against extraction of a
  substantial part, for 15 years, and Norway applies it through the EEA. Garud should not copy or closely paraphrase BHPA,
  DHV, FFVL, SHV or USHPA questions. If exam-prep packs are wanted, ask the federation; a third-party app says it uses the
  FFVL's official question base ([App Store](https://apps.apple.com/fr/app/qcm-pilote/id6476185968)), which suggests the FFVL
  licenses it.
- **Quotation.** Norway's Copyright Act section 29 allows quotation in line with good practice and to the extent the purpose
  requires ([Storting committee report](https://stortinget.no/no/Saker-og-publikasjoner/Publikasjoner/Innstillinger/Stortinget/2017-2018/inns-201718-258l/?m=1)).
  Keep quotes short, attributed and doing real work in the card, as the WMO and Ozone lines in section 4 do.
- **Images:** own, licensed in writing, or CC BY or CC BY-SA with credit; each image records its licence, author and source
  URL. The NOAA cloud chart mixes public-domain and privately owned photos ([NOAA](https://www.noaa.gov/jetstream/clouds/nws-cloud-chart)),
  so check each one.
- **Podcast clips:** the owner owns the recordings, but each guest should sign a short release covering clips in Garud
  (commercial use, cutting, captions).
- **Reviewers** give written consent to be named on cards.

### 5.3 Writing rules

- The owner's style: plain words, British spelling, no em-dashes, short sentences.
- The limits in section 1.6. One idea per card. Wrong options come from real misconceptions; no trick questions; avoid "which
  is NOT".
- Manoeuvre and incident cards explain what happens, why, and what an instructor teaches. They never give a do-it-yourself
  recipe for stalls, spins, spirals or collapses, and they say where such things are learnt (SIV over water, with an
  instructor).
- Law and site cards always carry a region tag; global cards avoid local law.
- Opinions and contested points carry an "Expert view" label.
- Heights in metres, with feet in brackets where airspace uses feet; speeds in km/h, following the pilot's unit setting.

### 5.4 Review workflow

| Status | Meaning |
|---|---|
| Draft | Written, sources attached, not seen by a reviewer |
| In review | Sent to reviewers |
| Approved | Enough approvals (below) |
| Published | In a deck version |
| Review due | Past its review-by date: still live, flagged |
| Withdrawn | Removed by the kill switch or retired |

- **Roles:** author (the owner, or Claude drafting with the owner editing); editor (the owner, also reviewing as a guide);
  instructor reviewer (federation-qualified and current); subject expert (weather, SIV, reserves, physiology, psychology);
  local expert (sites); regional law reviewer.
- **Approvals:** core card, one instructor; safety-critical card, two (an instructor and a subject expert), and if they
  disagree it does not ship until resolved; law card, a reviewer from that region; site card, a local expert plus the owner.
- **Review-by dates:** law and site cards 12 months, others 24 months. A safety-critical card not re-reviewed within three
  months of its date is withdrawn.
- **Tooling, simplest that works:** content lives as one text file per unit in a repository; a build script checks every
  card (required fields, approvals present, sources present, word limits, no em-dashes, a British spelling list) and writes
  `deck.json`. For each unit it also produces an HTML review sheet: one block per card with approve, change or reject and a
  note, returned through a small web form or simply as a marked-up PDF by email. The owner applies changes; each change bumps
  the card's version and adds a changelog line.
- **When experts disagree:** state the consensus in the manuals and syllabi; if the disagreement is real (the collapse
  reaction in section 4.11 is one), either drop the card or turn it into a scenario whose expert panel shows the different
  views, labelled.
- **Audit trail:** who wrote it, who reviewed it, when, and against which sources, in the card and in the repository history.
  This is also the best evidence of care if anything is ever questioned.

### 5.5 Reviewers from the Paragliding Atlas archive

The [library](https://paraglidingatlas.com/library.html) lists 92 conversations. Guests whose subjects match the units
(credentials and willingness to be confirmed by the owner):

| Area | Guests (episode) |
|---|---|
| Reserves and rescue gear | Urs Haari (41, reserve tester and maker of the Beamer) |
| Certification and wing behaviour in tests | Alain Zoller (37) |
| SIV, collapses, metacognition | Helmut Schrempf (32, 76), Beni Kälin (13, 72, 76) |
| Meteorology | Ivelin Kalushkov (42) |
| Physiology, altitude | Dr Matt Wilkes (73, 74; the physiology study in the brief is by Wilkes et al.) |
| Psychology, fear, confidence | Yvonne Dathe (71; teaches psychology on the DHV instructor course, per the [DHV syllabus](https://www.dhv.de/media/seiten/02_fliegen/Ausbildung/FluglehrerIn/Gleitschirm/AWLLehrplanTheorie.pdf)), Kinga Masztalerz (33) |
| Progression and coaching | Russell Ogden (75), Brett Janaway (61, 78, 80) |
| Wing design and aerodynamics | Tom Lolies (66), Luc Armant (57, 79), Bruce Goldsmith (58, 81), Torsten Siegel (84) |
| Risk | Will Gadd (45), Bill Belcourt (59) |
| Harness, helmet, carabiners | Zsolt Ero (62), Christian Ciech (25), Finsterwalder and Charly (22) |
| Sites | Nikolay Yotov (Kenya, 10), Jigish Gohil (Bir, 4), Eddie Colfox (India, 3), Vistasp Kharas (Panchgani, 9) |

Add at least one current federation instructor per law region (UK, Germany, US, India). Ask each reviewer for one unit,
not the whole deck. A fair offer: named credit on every card they review with a link to their school or business, a small
fee per 25 cards, and free access if Garud ever has a paid tier. Reviewers check accuracy to the best of their knowledge;
their agreement says they give no warranty.

### 5.6 Versioning, corrections and the kill switch

- **Delivery as the site guide already works:** a bundled `assets/learn/deck.json` and a remote copy on GitHub Pages
  (`https://paraglidingatlas-maker.github.io/Garud/learn/deck.json`), fetched at most once a day, https only, checked against
  the schema, the higher version wins (the same pattern as `SiteStore.REMOTE_URL` and `SiteChoice.choose` in `data/Sites.kt`). Media files are named by
  content hash so a changed image is a new file.
- **Card versions:** a change is minor (wording) or material (the answer or its meaning changed). A material change resets
  that card's schedule for every pilot, so it is relearned; a minor one keeps it.
- **Kill switch:** the manifest carries a `withdrawn` list; the app hides those cards at once, before any other update.
- **"Report this card"** goes into the existing feedback table (Wave 5, R8, `report_problem`) with the card id and version.
  The owner gets a weekly list, safety reports at the top.
- **Promise:** a safety-critical card with a credible error report is withdrawn within 24 hours and corrected within a week.
- **Release notes** per deck version ("12 cards changed, 1 withdrawn").

### 5.7 Disclaimers and liability (a summary, not legal advice)

- **Say,** on the Learn screen's first run, in the terms and on every safety-critical card in short form: "Garud's cards
  support your training. They do not replace an instructor, your federation's syllabus or your wing's manual. Air law
  differs between countries: check the rules where you fly." Safety-critical footer: "A guide for your training: your
  instructor and your manuals come first."
- **Do not say** "certified", "approved by" a federation (unless agreed in writing), "pass your exam", "you are ready for",
  or that the cards make anyone's flying safer.
- **EU product liability:** Directive (EU) 2024/2853 covers software placed on the market from 9 December 2026. Its recital
  13 says information is not a product and that the rules should not apply to "the content of digital files, such as media
  files or e-books" ([EUR-Lex](https://eur-lex.europa.eu/eli/dir/2024/2853/oj/eng)). The app is in scope; the card content
  probably is not, but negligence and consumer law still apply. Norway, as an EEA state, will implement it in its own time.
- **The ENK gives no liability shield:** the owner's own assets stand behind the business. Before public release: a Norwegian
  lawyer for the terms of use, an insurer for liability cover, and a company (AS) if Garud grows.
- **Diligence is the protection:** sources, named reviewers, dates, versions, fast corrections and conservative safety
  wording.

### 5.8 Producing the first 150 to 300 cards

**How each unit is made**

1. *Source pack:* Claude gathers and cites the source passages for the unit (syllabus lines, manual sections, rules, the
   owner's site guide and transcripts).
2. *Draft:* Claude writes the unit's cards in the schema, within the limits, each with its sources and tier.
3. *Edit:* the owner checks accuracy and voice as a guide, about 5 minutes a card.
4. *Review:* one or two reviewers per card through the review sheet, 3 to 5 minutes a card each.
5. *Publish:* the owner applies changes and approves; the build checks pass; a new deck version goes out.
6. *Test:* 10 to 20 real pilots for two weeks (the Kenya tours of 18 to 29 January and 1 to 12 February 2027, then the Play
   closed testers); item statistics; fixes.

**Effort for the first 150 cards (about 1.3 reviews per card on average)**

| Work | Who | Time |
|---|---|---|
| Source packs and drafts | Claude | A few sessions |
| Editing | Owner | About 12 hours |
| Reviews | 6 to 10 reviewers | About 13 hours in total, 1 to 2 hours each |
| Applying changes | Owner | About 5 hours |
| Photos (about 25) and diagrams (about 15, drawn in code) | Owner, Claude | Two to three days |
| Calendar time | | 6 to 8 weeks part-time, mostly waiting for reviewers |

Cards 151 to 300 take about the same again.

**The first 150, chosen for the tours and the post-school gap**

| Block | Units | Cards |
|---|---|---|
| L0 core | T0.1, T0.2, W0.2, E0.1, L0.1 | 30 |
| L1 core | W1.1, W1.3, T1.1, E1.1, E1.3, L1.1, H1.1, part of G1.1 | 70 |
| L2 safety set | W2.3, E2.1, E2.2, part of L2.1 | 20 |
| Site packs | Kerio Valley, Bir Billing, Panchgani | 26 |
| Placement anchors | 12 drawn from the above, reviewed with extra care | (included) |

**Cards 151 to 300:** the rest of L1 and L2, the L3 core (E3.1, T3.1, H3.1), air law packs for the EU, UK, US and India, 20
podcast clip cards, and the from-your-flight templates.

### 5.9 Checking quality after launch

- **Per card:** share correct by level, confidence against correctness, time taken, how often each wrong option is picked,
  reports.
- **Automatic flags for review:** under 40% correct at its own level (too hard, or wrong), over 98% (too easy), a wrong option
  chosen more often than the right one, L3 and L4 pilots doing worse than L1 (ambiguous or wrong), any report on a
  safety-critical card.
- **What the owner sees:** recall after 30 days (predicted against actual), safety-critical cards "strong", calibration,
  units mastered. Not minutes in the app.

---

## 6. Data model and scheduler

### 6.1 Files

- **Content source:** one text file per unit (for instance `content/learn/W1.1.yaml`), built into `deck.json` for the app's
  assets and for GitHub Pages.
- **On the phone:** `files/learn/state.json` (one state per card) and `files/learn/reviews.jsonl` (append-only review log).
  Both are small and belong in the Android backup rules, like settings and the gear log.

### 6.2 A card

```json
{
  "id": "W1.1-09",
  "version": 2,
  "status": "approved",
  "type": "estimate",
  "unit": "W1.1",
  "domain": "weather",
  "level": 1,
  "levels": [1, 2],
  "tier": "core",
  "targetRetention": 0.90,
  "regions": ["global"],
  "federations": ["any"],
  "lang": "en-GB",
  "estSeconds": 40,
  "prompt": {
    "text": "A weather station at take-off, 1 100 m above sea level, shows 26 °C and a dew point of 14 °C. Estimate the cumulus base above sea level."
  },
  "media": [],
  "interaction": { "kind": "number", "unit": "m", "accept": [2400, 2800], "best": 2600, "step": 100 },
  "workedExample": {
    "showUpToLevel": 1,
    "text": "Spread 26 - 14 = 12 °C. 12 x 125 m = 1 500 m above the station. 1 100 + 1 500 = 2 600 m."
  },
  "feedback": {
    "why": "Rising air cools about 10 °C per km and its dew point about 2 °C per km, so about 125 m per °C of spread.",
    "takeaway": "Spread times 125 m, plus the station height.",
    "wrong": { "low": "Did you forget to add the station height?", "high": "Check the spread: 26 minus 14 is 12." }
  },
  "sources": [
    { "kind": "course", "title": "UBC ATSC 113: cloud base", "url": "https://eoas.ubc.ca/courses/atsc113/flying/met_concepts/01-met_concepts/01d-ceilings/zlcl.html" },
    { "kind": "syllabus", "title": "BHPA Pilot exam syllabus", "locator": "Meteorology: convection, DALR" }
  ],
  "author": "Aninder Singh, drafted with Claude",
  "reviews": [
    { "name": "(reviewer)", "role": "instructor", "federation": "BHPA", "date": "2027-02-10", "verdict": "approved", "note": "" }
  ],
  "created": "2027-01-20",
  "reviewBy": "2029-02-10",
  "triggers": ["unit:W1.1", "gonogo:BASE"],
  "prerequisites": ["W1.1-02"],
  "related": { "feature": "Weather", "episode": { "number": 42, "url": "https://paraglidingatlas.com/library.html", "startS": null } },
  "changelog": [ { "version": 2, "date": "2027-02-11", "change": "Accepted range widened", "material": false } ]
}
```

Other interaction kinds use the same envelope: `single_choice` (options with ids, the answer id, a note per wrong option),
`order` (steps in the right order; shuffled on screen), `hotspot` (zones on an image or a drawn diagram), `explain` (key
points, self-graded), `clip` (episode, start and end seconds, caption text, then a question), `from_flight` (a template with
fields filled from the debrief, such as `{time}`, `{lowestG}`, `{recoveryS}`).

### 6.3 The deck manifest

```json
{
  "deckVersion": 14,
  "schema": 1,
  "updated": "2027-03-01",
  "minApp": "0.2.0",
  "fsrs": { "version": 6, "w": ["the 21 FSRS-6 default parameters"], "source": "FSRS-6 defaults" },
  "tiers": { "safety": 0.95, "core": 0.90, "extra": 0.85 },
  "units": [
    { "id": "W1.1", "level": 1, "domain": "weather", "title": "Thermals", "safety": false, "after": ["W0.1"], "cards": ["W1.1-01", "W1.1-02"] }
  ],
  "placement": ["W1.1-04", "E1.3-02", "L1.1-03"],
  "withdrawn": ["E1.1-03"],
  "media": {
    "img/w/cu-con-01.webp": { "sha256": "(hash)", "credit": "(photographer)", "licence": "CC BY-SA 4.0", "url": "(source page)" }
  }
}
```

### 6.4 The pilot's state

```kotlin
enum class CardPhase { NEW, LEARNING, REVIEW, RELEARNING }

data class CardState(
    val cardId: String,
    val cardVersion: Int,
    val stability: Double,        // days until predicted recall falls to 90%
    val difficulty: Double,       // 1 to 10
    val dueMs: Long,
    val lastReviewMs: Long?,
    val reps: Int,
    val lapses: Int,
    val phase: CardPhase,
    val elo: Double,              // card difficulty for this pilot, for ordering new cards
    val suspended: Boolean = false
)

data class ReviewLog(
    val cardId: String,
    val cardVersion: Int,
    val atMs: Long,
    val rating: Int,              // 1 Again, 2 Hard, 3 Good, 4 Easy
    val correct: Boolean,
    val sure: Boolean,
    val responseMs: Long,
    val via: String               // "session", "placement", "trigger:collapse", "refresher:season"
)

data class Placement(
    val declaredLevel: Int,
    val federation: String?,
    val rating: String?,
    val hours: Int?,
    val flights12m: Int?,
    val lastFlightMs: Long?,
    val perDomain: Map<String, Int>,  // "weather" to 2, "law" to 1, ...
    val atMs: Long
)
```

### 6.5 The scheduler: FSRS-6

**Why FSRS-6:** the best-documented open model, the benchmark evidence in section 1.2, default parameters that work from the
first day, short arithmetic, and Anki as a large live user base. FSRS-7 scores a little better (log loss 0.3401 against
0.3460) but is newer, has 34 parameters and needs an iterative solver for intervals; because Garud logs every review, it can
switch later and rebuild every card's state from the log.

**The core formulas (FSRS-6):**

- Predicted recall after t days: R(t) = (1 + F x t / S) ^ (-w20), where F = 0.9 ^ (-1 / w20) - 1, so that R = 0.9 when
  t = S (the stability).
- Next interval for a target recall r: t = (S / F) x (r ^ (-1 / w20) - 1).
- The first grade sets the starting stability (w0 to w3 for Again to Easy); difficulty and stability then update after each
  review by the published rules, including FSRS-6's handling of same-day reviews
  ([algorithm](https://github.com/open-spaced-repetition/awesome-fsrs/wiki/The-Algorithm)).
- Defaults: the 21 FSRS-6 parameters as shipped in [py-fsrs](https://github.com/open-spaced-repetition/py-fsrs), which also
  defaults to 0.9 desired retention and fuzzed intervals.

**Implementation:** a pure Kotlin port of about 300 lines (`data/learn/Fsrs.kt`) with golden-file tests: the same review
sequences run through py-fsrs and through Garud must give the same intervals. Community Kotlin versions exist
([FSRS-Kotlin in the official list](https://github.com/open-spaced-repetition/awesome-fsrs), [FsrsKt for FSRS-6](https://klibs.io/project/TheRockYT/FsrsKt));
check their licences before reusing code, but a small port fits the project's habit of pure logic with JUnit tests and no
heavy dependencies.

**From Garud's answers to FSRS grades**

| Answer | Grade |
|---|---|
| Wrong, or "I don't know" | 1 Again |
| Right, "guessing" | 2 Hard |
| Right, "sure" | 3 Good |
| Right, "sure", in under half the card's usual time, on a later review | 4 Easy |
| Explain why: few, most, all key points | 1, 2, 3 |
| Order: perfect, one swap off, worse | 3, 2, 1 |
| Estimate: inside the accepted range, outside | 3, 1 |

**Learning steps:** Anki's minute-based steps do not suit 3-minute sessions. A new or missed card comes back at the end of
the same session, then the next day, then follows FSRS.

**Target recall per tier:** the interval formula uses the card's own target: safety-critical 0.95, core 0.90, extra 0.85.
Anki's manual warns that above 90% "the workload increases very quickly, and above 97% the workload can be overwhelming"
([Anki](https://docs.ankiweb.net/deck-options.html)), so 0.95 is kept for the safety-critical fifth of the deck.

**Load control:** a daily cap (default 10 reviews and 2 new cards, adjustable); overdue cards ordered by lowest predicted
recall with safety-critical first; after a long gap the backlog is spread over a week rather than dumped in one day.

**A known bias:** recognising the right option is easier than recalling it, so success on multiple-choice cards runs higher
than FSRS's defaults assume. Mitigations: a "think first" mode for safety-critical cards (options appear only after a tap),
plausible wrong options, and refitting the parameters on pooled data (6.6).

### 6.6 Optional backend: pooled statistics (opt-in, Supabase)

- A table `learn_reviews(install_hash, card_id, card_version, rating, correct, sure, response_ms, level, day)` written only
  through a security-definer function, RLS on with no policies, the same rate limits as the crash reports (R8), rows kept
  12 months. No flight data, no position, no name.
- Uses: the item checks in 5.9; Garud-wide FSRS parameters fitted offline with the open-source optimiser once there are
  about 100 000 reviews, then shipped in the deck manifest; recalibrating the placement questions.
- Off by default, explained in two lines when the Learn screen first opens. Without it everything still works.

---

## 7. Phased plan

**Phase 0: decide and prove (2 to 3 weeks, January 2027)**

- The owner's decisions below.
- Card schema, content files and the build script with its checks.
- 30 pilot cards in six types, reviewed by three reviewers.
- Try them with the owner and the first Kenya tour group (the Kerio Valley pack plus 20 core cards), on paper or a simple
  web page if the app screen is not ready.

**Phase 1: first release (6 to 8 weeks)**

- Learn screen: a path per level; the session runner; renderers for recall, scenario, sky photo, order, estimate, explain why
  and site cards; the home tile ("3 cards, 2 minutes") in the Morning layout.
- FSRS-6 in pure Kotlin with golden-file tests; placement (declared level, logbook, 12-question quiz); six triggers (first
  thermal, collapse-like moment, new site, first flight of the season, new wing, go or no-go reasons); "Report this card";
  remote deck updates with the kill switch; Learn disabled while armed or recording.
- 150 approved cards.
- The usual quality gates from `docs/ROADMAP.md`: unit tests, Paparazzi screenshots in light and dark, a cold review, lint.

**Phase 2: depth (about 8 weeks)**

- 300 cards; podcast clip cards with signed consents; expert panel answers on scenarios; map, airspace and diagram cards.
- The remaining triggers: manoeuvres and SIV, airspace and terrain warnings, altitude, first cross-country, tour mode with
  decks assigned by the guide.
- Opt-in pooled statistics and the item checks.

**Phase 3: reach (later)**

- Exam-preparation packs with federation permission (BHPA, DHV, FFVL, USHPA, APPI).
- Translations, German and French first.
- An instructor view (the school dashboard idea, 8.3 in `docs/MARKET_REVIEW.md`): assign units, see progress, sign off.
- FSRS parameters refitted on pooled data; consider FSRS-7.

**Decisions for the owner**

| # | Question | Suggested default |
|---|---|---|
| L1 | Approve the approach: FSRS-6, five levels, eight domains, weekly goal, no hearts, energy or leagues | Yes |
| L2 | Where drafts live, since the Garud repository is public | A private content repository; only approved cards are published |
| L3 | What reviewers get | Named credit with a link, a small fee per 25 cards, free access to any paid tier |
| L4 | Who to ask first | Urs Haari, Helmut Schrempf, Ivelin Kalushkov, Dr Matt Wilkes, Jigish Gohil, Vistasp Kharas, Nikolay Yotov, plus one BHPA and one DHV instructor |
| L5 | Order of air law packs | EU (SERA) and UK first, then India and Kenya for the tours, then the US |
| L6 | Podcast clips | A short guest release; clips downloaded on demand, not bundled |
| L7 | Pooled learning statistics | Yes, opt-in, off by default |
| L8 | Federations to approach | The BHPA and the FFVL first (open mock exams, and a sign of question licensing) |
| L9 | Free or paid | Ties to the open money decision; safety-critical cards should stay free whatever is chosen |
| L10 | Licence for Garud's card text | All rights reserved for now |

**Where this meets the other committee reports (for the lead)**

- Learning rewards are knowledge achievements ("Storm reader: W1.3 and W2.3 strong"), never points for manoeuvres or for
  flying in any condition.
- The weekly learning goal follows the same rule as any flying streak: a grounded day never breaks anything.
- The game layer's feature discovery can use the same triggers as section 3.3 (first thermal, first cross-country, new
  site) to bring card units forward (never to lock or unlock them), so discovery and learning point the same way.
- Tour mode lets the guide hand a site pack to the group before the trip.

---

## Sources

Learning science and schedulers
- Murre and Dros 2015, replication of the forgetting curve: https://pmc.ncbi.nlm.nih.gov/articles/PMC4492928
- Cepeda et al. 2008, temporal ridgeline: https://pubmed.ncbi.nlm.nih.gov/19076480/
- Arthur et al. 1998, skill decay: https://www.gwern.net/doc/psychology/spaced-repetition/1998-arthur.pdf
- Procedural skill retention meta-analysis 2025: https://pubmed.ncbi.nlm.nih.gov/40455501/
- Leitner system: https://en.wikipedia.org/wiki/Leitner_system
- SM-2: https://super-memory.org/english/ol/sm2.htm
- Settles and Meeder 2016: https://aclanthology.org/P16-1174/ and https://github.com/duolingo/halflife-regression
- Duolingo on half-life regression: https://blog.duolingo.com/how-we-learn-how-you-learn
- Birdbrain: https://blog.duolingo.com/learning-how-to-help-you-learn-introducing-birdbrain and https://spectrum.ieee.org/duolingo
- srs-benchmark: https://github.com/open-spaced-repetition/srs-benchmark
- Benchmark explained: https://expertium.github.io/Benchmark.html
- FSRS algorithm: https://github.com/open-spaced-repetition/awesome-fsrs/wiki/The-Algorithm
- py-fsrs: https://github.com/open-spaced-repetition/py-fsrs
- FSRS implementations: https://github.com/open-spaced-repetition/awesome-fsrs and https://klibs.io/project/TheRockYT/FsrsKt
- Anki deck options (desired retention): https://docs.ankiweb.net/deck-options.html
- Roediger and Karpicke 2006: https://pubmed.ncbi.nlm.nih.gov/16507066/
- Dunlosky et al. 2013 (summary): https://www.aft.org/ae/fall2013/dunlosky
- Kerfoot 2007: https://pubmed.ncbi.nlm.nih.gov/17209889/ ; Kerfoot and Baker 2012: https://pubmed.ncbi.nlm.nih.gov/22664558/
- Butler and Roediger 2008: https://pubmed.ncbi.nlm.nih.gov/18491500/
- Little and Bjork on multiple choice: https://bjorklab.psych.ucla.edu/wp-content/uploads/sites/13/2017/01/LittleBjorkMC2014.pdf
- Hypercorrection: https://pmc.ncbi.nlm.nih.gov/articles/PMC4036076 and https://pubmed.ncbi.nlm.nih.gov/21989771/
- Kornell, Hays and Bjork 2009: https://pubmed.ncbi.nlm.nih.gov/19586265/
- Successive relearning: https://www.unh.edu/teaching-learning-resource-hub/sites/default/files/media/2023-06/itow-successive-relearning-dunlosky-greve-badali-wissman-rawson.pdf
- Wilson et al. 2019, the 85% rule: https://pmc.ncbi.nlm.nih.gov/articles/PMC6831579
- Brunmair and Richter 2019: https://pubmed.ncbi.nlm.nih.gov/31556629/
- Expertise reversal (Kalyuga 2007 review): https://www.uky.edu/~gmswan3/EDC608/Kalyuga2007_Article_ExpertiseReversalEffectAndItsI.pdf
- Symons and Johnson 1997: https://digitalcommons.lib.uconn.edu/chip_docs/9
- Matuschak, writing prompts: https://andymatuschak.org/prompts/
- Wozniak, twenty rules: https://www.supermemo.com/en/archives1990-2015/articles/20rules
- Reading rate (Brysbaert 2019): https://www.bps.org.uk/research-digest/most-comprehensive-review-date-finds-average-persons-reading-speed-slower
- Microlearning review 2025: https://pubmed.ncbi.nlm.nih.gov/39882484/
- Sailer and Homner 2020: https://link.springer.com/article/10.1007/s10648-019-09498-w
- Mogavi et al. 2022: https://arxiv.org/abs/2203.16175
- Silverman and Barasch 2023: https://www.colorado.edu/business/faculty-research/2023/04/19/or-track-how-broken-streaks-affect-consumer-decisions
- Duolingo streaks: https://blog.duolingo.com/how-duolingo-streak-builds-habit
- Duolingo energy: https://blog.duolingo.com/duolingo-energy/
- Duolingo path: https://blog.duolingo.com/new-duolingo-home-screen-design and https://www.nbcnews.com/tech/tech-news/duolingos-update-redesign-luis-von-ahn-interview-rcna44655
- Jiang et al. 2021: https://experts.nau.edu/en/publications/evaluating-the-reading-and-listening-outcomes-of-beginning-level-/

Judgement training
- FAA Pilot's Handbook, chapter 2: https://www.faa.gov/sites/faa.gov/files/04_phak_ch2.pdf
- FAA Aviation Instructor's Handbook, chapter 7: https://www.faa.gov/sites/faa.gov/files/regulations_policies/handbooks_manuals/aviation/aviation_instructors_handbook/09_aih_chapter_7.pdf
- Flight Safety Foundation 1994: https://flightsafety.org/hs/hs_mar-apr94.pdf
- Embry-Riddle FITS study 2005: https://www.faa.gov/sites/faa.gov/files/training_testing/training/fits/research/erau.pdf
- ShadowBox: https://www.shadowboxtraining.com/?p=556
- SHV/FSVL oral question catalogue 2025: https://shv-fsvl.ch/fileadmin/files/redakteure/Allgemein/Ausbildung/Pruefungen/FragenkatalogPraxispruefungen_Jan2025_EN.pdf

Curricula and rules
- USHPA SOP 12-02: https://cdn.shopify.com/s/files/1/2630/5424/files/SOP-12-02_4.pdf
- BHPA Pilot exam syllabus: https://dhpc.org.uk/assets/files/Exam%20Revision%20Material/Pilot_Exam_Syllabus%20pdf.pdf
- BHPA mock exams: https://www.bhpa.co.uk/safety/mock_exams ; BHPA IPPI mapping: https://www.bhpa.co.uk/safety/overseas/
- BHPA EN class advice: https://dhpc.org.uk/assets/files/Exam%20Revision%20Material/Glider%20ratings%20-%20en926.pdf
- APPI: https://flyappi.org/rules_and_regulations/ , https://flyappi.org/education_system/appi_4_progress/ , https://flyappi.org/education_system/appi_5_advanced/
- DHV instructor theory syllabus: https://www.dhv.de/media/seiten/02_fliegen/Ausbildung/FluglehrerIn/Gleitschirm/AWLLehrplanTheorie.pdf
- DHV English flying rules: https://www.dhv.de/media/seiten/08_en/GermanFlyingRules/DHV-Ausweichregeln-A2-engl.pdf
- DHV airspace Germany: https://dhv.de/en/sites-nature/airspace-germany
- FFVL brevets: https://www.sport-decouverte.com/magazine/formation-parapente-pilote/ ; manual: https://export.side.fr/en/9791095743682-le-manuel-du-vol-libre-2025
- IPPI: https://sahpa.co.za/membership/ippi-card/ , https://2024.hpac.ca/ippi-card/ , https://ihpa.ie/index.php/flight-safety/pilot-rating-system
- SERA.5001: https://www.easa.europa.eu/en/document-library/easy-access-rules/online-publications/easy-access-rules-standardised-european?page=13 and https://regulatorylibrary.caa.co.uk/923-2012/Content/Regs/01250_SERA5001_VMC_visibility_and_distance_from_cloud_minima.htm
- SERA.3210: https://regulatorylibrary.caa.co.uk/923-2012/Content/Regs/00850_SERA3210_Right-of-way.htm
- 14 CFR 103: https://www.law.cornell.edu/cfr/text/14/part-103/subpart-B
- Himachal Pradesh Aero Sports Rules 2022: https://thesecretariat.in/policy/himachal-pradesh-aero-sports-rules-2022
- Feletti et al. 2017 (BHPA incidents): https://eprints.leedsbeckett.ac.uk/id/eprint/4037/
- Krüger-Franke et al. 1991 (injuries by phase of flight): https://pmc.ncbi.nlm.nih.gov/articles/PMC1478830

Content facts
- Ozone, flying in the rain: https://flyozone.com/paramotor/infozone/flying-in-the-rain
- Flybubble, reserve deployment: https://flybubble.com/blog/how-to-deploy-your-reserve-parachute
- Advance SQR manual (repack): https://manual.advance.ch/en/sqr_classic/934 ; XC Magazine: https://xcmag.com/?p=72786
- WMO Cloud Atlas: https://cloudatlas.wmo.int/en/species-cumulus-congestus-cu-con.html , https://cloudatlas.wmo.int/en/cu-con-compared-with-cb.html and https://cloudatlas.wmo.int/en/copyright.html
- UBC ATSC 113, cloud base: https://eoas.ubc.ca/courses/atsc113/flying/met_concepts/01-met_concepts/01d-ceilings/zlcl.html
- MeteoSwiss, foehn: https://www.meteoswiss.admin.ch/weather/weather-and-climate-from-a-to-z/foehn.html
- Gust fronts: https://scijinks.gov/gust-fronts
- Advance Omega manual (collapses): https://www.manualslib.de/manual/80649/Advance-Omega.html?page=46
- Paragliding Atlas library and episodes: https://paraglidingatlas.com/library.html

Copyright and liability
- IViR on the idea-expression principle: https://www.ivir.nl/publicaties/download/953.pdf
- Norway, quotation right: https://stortinget.no/no/Saker-og-publikasjoner/Publikasjoner/Innstillinger/Stortinget/2017-2018/inns-201718-258l/?m=1
- EU Product Liability Directive 2024/2853: https://eur-lex.europa.eu/eli/dir/2024/2853/oj/eng
