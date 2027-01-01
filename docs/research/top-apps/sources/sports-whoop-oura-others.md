# Sports and body apps: Whoop, Oura, Zwift, TrainingPeaks, Apple Fitness

Research note for Garud, written 1 January 2027. Reading only, from web sources fetched on that day.

How to read this file:

- Each claim carries the URL it came from and the date of the source where the page showed one.
- "(snippet)" means the page itself could not be opened (whoop.com and a few news sites refuse automated
  readers), so the claim rests on the search engine's extract of that page. Treat those as slightly weaker.
- "Not verified" means I looked and found no current source. It does not mean the thing is false.
- Whoop and Oura do not publish their formulas or weights. Everything under "algorithm" is what they say in
  public, not the real code.

---

## 1. Whoop

### 1.1 What makes it desirable (features users talk about most)

| Feature | What it is | Source |
|---|---|---|
| Recovery % | One morning number, 0 to 100 %, in green / yellow / red. Green 67 to 100 %, yellow 34 to 66 %, red 0 to 33 %. | https://whoop.com/thelocker/how-does-whoop-recovery-work-101 (snippet); https://developer.whoop.com/docs/whoop-101 (snippet) |
| Strain 0 to 21 | Load of the day on a logarithmic scale, so each extra point is harder to earn. Zones: Light 0 to 9, Moderate 10 to 13, High 14 to 17, All Out 18 to 21. | https://whoop.com/thelocker/how-does-whoop-strain-work-101 (snippet) |
| Sleep performance | Sleep score built from sufficiency, consistency, efficiency and stress. | https://play.google.com/store/apps/details?id=com.whoop.android (snippet) |
| Journal and its impact view | Daily yes / no log of behaviours. After enough entries the app shows how each behaviour goes with Recovery. | https://whoop.com/thelocker/the-whoop-journal (snippet); https://whoop.com/thelocker/a-new-way-to-see-insights-on-which-behaviors-affect-your-recovery (snippet) |
| Healthspan: WHOOP Age and Pace of Aging | "Body age" from nine metrics across sleep, strain and fitness (VO2 max, resting heart rate, sleep consistency, strength time and others). Only on the Peak and Life tiers. | https://www.whoop.com/thelocker/healthspan (snippet); https://www.t3.com/active/fitness-trackers/whoop-5-0-wants-to-tell-you-your-true-age-and-how-to-reverse-it |
| WHOOP AI / Coach | Chat that knows your data. In 2026 it gained memory, proactive check-ins, voice or text logging, and custom strength workouts. | https://businesswire.com/news/home/20260508464188/en/WHOOP-Expands-Health-Platform-with-On-Demand-Clinician-Access-and-New-AI-Features (8 May 2026); https://www.whoop.com/us/en/thelocker/2026-whats-new/ (snippet) |
| Stress monitor | Real-time stress score 0 to 3. | https://www.whoop.com/thelocker/everything-whoop-launched-in-2025 (snippet) |
| Year in Review | December recap with totals, milestones, streak length, percentile against other members, a share card. | https://gadgetsandwearables.com/2026/12/08/whoop-2026-year-in-review/ (8 Dec 2026) |

New in 2025 and 2026 (verified):

- May 2025: Whoop 5.0 and MG bands, three annual tiers (One 199 USD, Peak 239 USD, Life 359 USD, hardware included),
  Healthspan. https://sacra.com/c/whoop/ ; https://techcrunch.com/2025/05/11/fitness-tracker-whoop-faces-unhappy-customers-over-upgrade-policy
- 30 Sep 2025: Advanced Labs (blood tests with Quest Diagnostics, US). https://newsroom.questdiagnostics.com/2025-09-30-WHOOP-Launches-Clinician-Reviewed-Advanced-Labs,-Unlocking-a-Comprehensive-View-of-Human-Health
- Oct 2025: home screen change, Action (+) button moved to the centre, Coach button always visible, Coach remembers
  interests. https://the5krunner.com/2025/10/15/whoop-homescreen-gets-a-revamp/ (15 Oct 2025)
- Feb 2026: AI builds custom workouts for Strength Trainer. https://www.whoop.com/us/en/thelocker/2026-whats-new/ (snippet)
- May 2026: free upload of your own lab results, on-demand clinicians, My Memory, Proactive Check-Ins, mood tracking,
  Health History. https://businesswire.com/news/home/20260508464188/en/ ; https://www.t3.com/active/fitness-trackers/whoop-advanced-labs-uploads-rollout
- Sep / Oct 2026: Zwift shows the Whoop Recovery score and adapts its ride suggestions to it.
  https://forums.zwift.com/t/connect-whoop-to-zwift-and-view-your-recovery/670843
- 12 Nov 2026: "Humans", an opt-in social layer. You follow people, each member picks which metrics to share, followers
  cannot see each other, "stealth mode" pauses sharing. https://sacra.com/c/whoop/
- Dec 2026: Year in Review with year-on-year comparison, a milestone timeline, and an "ask AI about your year" button.
  https://gadgetsandwearables.com/2026/12/08/whoop-2026-year-in-review/

Not verified: a named "Sleep Coach" feature in the current app, team leaderboards, a "Journal streak". The app store
text does say the profile shows "WHOOP Age, levels, and streaks" and that teams have chat and a coach view.
https://play.google.com/store/apps/details?id=com.whoop.android (snippet)

### 1.2 Look and feel

- Top of the home screen: three separate dials for Sleep, Recovery and Strain. Each opens its own detail page.
  https://www.whoop.com/thelocker/the-all-new-whoop-home-screen (snippet)
- Under the dials the home screen is one long scroll with sections "My Day", "My Plan" and "My Journal". Users have
  asked to reorder them. https://www.community.whoop.com/t/feature-request-make-my-plan-my-journal-movable-above-my-day/14411
- "Daily Outlook" (Jan 2025): one tap gives a short written overview of the day with context such as resting heart
  rate trend and comparison with others. https://gadgetsandwearables.com/2025/01/24/whoop-daily-outlook/
- Colour does the first job. A pilot-style reading is: green = "primed for a high-Strain day", red = rest.
  https://whoop.com/thelocker/how-does-whoop-recovery-work-101 (snippet)
- Calibration: for the first four days the Recovery score is greyed out while a baseline forms. Whoop material speaks
  of the "first 30 days" for a full personal baseline. The stress score uses a 14-day baseline.
  https://www.whoop.com/thelocker/podcast-40-whoop-recovery-maximize-readiness/ (snippet);
  https://www.community.whoop.com/t/how-long-does-it-take-for-whoop-to-learn-your-baseline-metrics/359 (user post)
- Advice wording is framed as capacity, not as an order: the day's Recovery sets a suggested Strain target.
  https://www.whoop.com/thelocker/strain-coach (snippet)

### 1.3 Algorithm as far as public

- Recovery inputs: HRV (heaviest), resting heart rate, sleep, respiratory rate. Respiratory rate was added later because
  it carried next-day information the others did not. HRV and resting heart rate are taken during sleep. Other sources
  also name skin temperature and blood oxygen. No weights are published.
  https://whoop.com/thelocker/how-does-whoop-recovery-work-101 (snippet); https://www.whoop.com/thelocker/podcast-84-recovery-update/ (snippet);
  https://www.welovecycling.com/wide/2024/04/04/can-you-trust-wearables-in-strain-and-recovery-scores/
- Everything is read against the member's own norm, not a population table.
  https://whoop.com/thelocker/how-does-whoop-recovery-work-101 (snippet)
- Strain: cardiovascular load from heart rate plus muscular load (Strength Trainer adds weights, reps, sets), scaled to
  the member's own fitness, on a log scale 0 to 21. https://whoop.com/thelocker/how-does-whoop-strain-work-101 (snippet)
- A third-party reverse-engineering note states plainly that Recovery, Strain and Sleep Performance "are not formally
  documented by Whoop". https://ma3u.github.io/healthgraph-agent/SCORING.md

### 1.4 Accuracy and the regulatory line

- Raw inputs are fairly good. A 2025 study (13 adults, 536 nights, Polar H10 chest strap as reference) found night
  HRV agreement: Oura Gen 4 CCC 0.99, Oura Gen 3 0.97, Whoop 4.0 0.94, Garmin Fenix 6 0.87, Polar Grit X Pro 0.82.
  Night resting heart rate: Oura 0.97 to 0.98, Polar 0.92, Whoop 0.88. https://pmc.ncbi.nlm.nih.gov/articles/PMC12367097 (Physiological Reports, 20 Aug 2025)
- The composite score is much weaker evidence. A 2023 study of a Division 1 swim team over six weeks (Lundstrom et
  al., Int. J. Sports Science and Coaching) found Whoop Strain and Recovery had no relationship with metabolic lab
  measures or the RESTQ stress and recovery questionnaire. HRV alone did correlate with stress. The coaching article
  that reports it advises "trust but verify" and using scores for trends only.
  https://trainright.com/new-study-reveals-holes-in-wearable-device-scores/ (updated 7 Mar 2025)
- FDA: on 14 July 2025 the FDA sent Whoop a warning letter over "Blood Pressure Insights", saying that estimating blood
  pressure is not low risk and pointing at marketing words such as "medical-grade". Lawyers noted that the FDA read the
  colour bands themselves as implying an abnormal condition.
  https://www.fda.gov/inspections-compliance-enforcement-and-criminal-investigations/warning-letters/whoop-inc-709755-07142025 ;
  https://www.arnoldporter.com/en/perspectives/advisories/2025/09/fda-warning-letter-to-fitness-wearable-sponsor
- On 6 January 2026 the FDA reissued its General Wellness guidance. The two-part test stays (general wellness use only,
  and low risk), wearables are now named, and clinical-looking values are allowed only if validated.
  https://www.cooley.com/news/insight/2026/2026-01-20-fda-opens-aperture-for-wearables-in-latest-general-wellness-guidance ;
  https://www.foley.com/insights/publications/2026/01/digital-health-policy-fda-relaxes-restrictions-over-wearables-and-ai-decision-ma/
- A follow-up FDA letter dated 17 June 2026 says Whoop changed the feature and its labelling.
  https://fda.gov/inspections-compliance-enforcement-and-criminal-investigations/warning-letters/whoop-inc-709755-06172026 (snippet, first sentence only)

Lesson: colours and words can turn a wellness feature into a medical claim. The score itself was never the problem,
the claim was.

### 1.5 Data sources and how the Journal becomes insight

- Data: the band only (heart rate, HRV, skin temperature, SpO2, movement), plus what the member types in, plus lab
  results since 2025. https://www.t3.com/active/fitness-trackers/whoop-advanced-labs-uploads-rollout
- Journal rule: a behaviour needs at least 5 "yes" and 5 "no" days inside 90 days before its impact is shown.
  https://whoop.com/thelocker/the-whoop-journal (snippet)
- Method: Recovery on "yes" days is compared with Recovery on "no" days. Whoop says the result is a personal pattern
  and does not prove cause. https://whoop.com/thelocker/a-guide-to-self-experimentation-optimizing-your-habits-for-performance (snippet)
- When a member only ever answers "yes", Whoop estimates the impact from other journal data, and users find the
  result odd. https://community.whoop.com/t/issues-with-insights-impacts-accuracy/929
- A "Monthly Performance Assessment" summarises the tracked behaviours. Its exact rules: not verified.
- Example output at population level: Recovery was nearly 12 points lower after alcohol (2026 recap, 3 million plus
  members). https://gadgetsandwearables.com/2026/12/08/whoop-2026-year-in-review/
- 2026: the AI suggests new journal items from patterns it sees, and entries can be spoken.
  https://businesswire.com/news/home/20260508464188/en/

### 1.6 What users complain about

- Subscription and broken promises: in May 2025 Whoop asked members to pay 49 USD or extend to get the new band after
  having promised free upgrades, then partly reversed after a backlash. Members with 11 months left still missed out.
  https://techcrunch.com/2025/05/11/fitness-tracker-whoop-faces-unhappy-customers-over-upgrade-policy ;
  https://www.bloomberg.com/news/articles/2025-05-09/whoop-faces-backlash-after-charging-existing-users-upgrade-fee-for-new-models
- Cost over years is higher than a one-off watch. https://plunge.com/blogs/blog/whoop-launches-5-0-and-mg-devices
- Scores that make no sense to the wearer: threads such as "Nonsensical recovery score" and "Whoop stuck at red
  recovery". https://www.community.whoop.com/t/nonsensical-recovery-score-make-it-make-sense/9660 ;
  https://www.community.whoop.com/t/whoop-stuck-at-red-recovery/5293
- Black box: nobody outside can say which input moved the score (see 1.4).
- Features behind the higher tiers (Healthspan only on Peak and Life).

### 1.7 Habit and retention

- The morning ritual: the score is only there after sleep, so the app is opened every morning.
- Tracking streak: the 2026 recap told one reviewer he had 1,484 consecutive days and was in the top 2 % of members.
  https://gadgetsandwearables.com/2026/12/08/whoop-2026-year-in-review/
- Percentiles against members ("top 7 % for Strain"). Same source.
- Weekly plan, monthly assessment, yearly recap with a share card. Same source and
  https://whoop.com/ae/en/thelocker/the-top-features-and-products-whoop-launched-in-2024 (snippet)
- Social: Teams (group view, chat, coach view) and since Nov 2026 Humans (follow model with chosen metrics).
  https://sacra.com/c/whoop/
- Slow-moving "age" number that gives a reason to stay for months.

---

## 2. Oura

### 2.1 What makes it desirable

| Feature | What it is | Source |
|---|---|---|
| Readiness score | 0 to 100 each morning. Bands: 85 to 100 Optimal, 70 to 84 Good, 60 to 69 Fair, 0 to 59 "Pay Attention". | https://support.ouraring.com/hc/en-us/articles/360057791533 (updated 15 Dec 2026) |
| Sleep score and Activity score | Same 0 to 100 scale and bands. | same |
| Daytime Stress, Cumulative Stress, Resilience | Day stress timeline, a weekly figure for stress built up over the past month (Oct 2025), and how well the body recovers from stress. | https://www.techcrunch.com/2025/10/20/oura-launches-redesigned-app-and-cumulative-stress-feature ; https://ouraring.com/blog/wearable-for-long-term-health/ |
| Symptom Radar, now inside Health Radar | Looks for early signs of strain such as a cold, from temperature, breathing rate, resting heart rate and HRV. Needs 7 nights of the last 14. Health Radar (16 June 2026; US, India, UAE) adds heart and breathing signals. | https://support.ouraring.com/en-us/articles/52627030482707-Health-Radar |
| Advisor | AI guide. Since Dec 2026 it can build a seven-day plan around one metric (English only). Oura states it is not a medical service. | https://the5krunner.com/2026/12/04/quick-read-oura-readiness-activity/ ; https://support.ouraring.com/hc/en-us/articles/26055991315859 (snippet) |
| Tags and Discoveries | Tag habits, see them on trend charts, and get "Discoveries" that link a tag to a change in your numbers. | https://support.ouraring.com/hc/en-us/articles/360055983614 (snippet); https://ouraring.com/blog/new-oura-app-experience/ |
| Cardiovascular Age | Weekly estimate of how the blood vessels are ageing, from the past 30 nights. | https://ouraring.com/blog/wearable-for-long-term-health/ (snippet) |
| Chronotype and sleep need | Part of a sleep profile. How many days it needs: not verified. | https://ouraring.com/blog/wearable-for-long-term-health/ (snippet) |
| Reports and Year in Review | Weekly, monthly, quarterly, yearly and "anniversary" reports. | https://support.ouraring.com/hc/en-us/articles/360046061373 (snippet) |

New in 2025 and 2026 (verified):

- 20 Oct 2025: app reduced to three tabs (Today, Vitals, My Health), Cumulative Stress, Health Panels (blood test,
  99 USD, US). https://www.businesswire.com/news/home/20251020302425/en ; https://www.techcrunch.com/2025/10/20/oura-launches-redesigned-app-and-cumulative-stress-feature
- 6 May 2026: Menopause Insights and hormonal birth control support. https://www.androidauthority.com/oura-launches-hormonal-health-features-3662688/ (snippet)
- 29 May 2026: Ring 5, Health Radar, "Blood Pressure Signals" (30 days of night data, a pattern flag, no mmHg
  value), Advisor can hand over to a clinician service. https://hlth.com/insights/news/oura-unveils-ring-5-with-ai-powered-predictive-health-features-and-integrated-care-access ;
  https://www.techtarget.com/virtualhealthcare/news/366643738/Oura-launches-new-health-features-with-new-ring-release
- 4 June 2026: live workout tracking on Gen3 and newer. https://www.gbnews.com/tech/new-oura-ring-feature-update (snippet)
- Oct 2026: Zwift shows Oura Readiness in its Companion app. https://forums.zwift.com/t/connect-oura-to-zwift-your-daily-readiness-now-in-companion/672496
- 2 Dec 2026: Readiness rebuilt (see 2.3). https://gadgetsandwearables.com/2026/12/03/oura-readiness-score-activity-removed/
- 18 Dec 2026: Year in Review built around four "night sky" archetypes (Aurora, Comet, Moon, North Star) and one
  realistic focus for 2027. Needs about 60 days of data. https://ouraring.com/blog/2026-year-in-review/ (snippet);
  https://www.technobezz.com/news/oura-year-in-review-four-health-archetypes

### 2.2 Look and feel

- Today tab, top to bottom: the three scores (Sleep, Readiness, Activity) as shortcuts; one daily highlight that
  changes with the time of day; a timeline of the day where tags are added; Discoveries.
  https://ouraring.com/blog/new-oura-app-experience/ (3 Oct 2024)
- Stated aim: members "had to sift through multiple data points", so the app was cut from five tabs to three and the
  Today tab was made "like the Top Stories page of a news app". My Health is the "so what?" tab. Same source.
- Vitals tab: each metric is shown against the member's own baseline range. A down arrow opens the top contributors, a
  side arrow the full detail. So: number, then why, then everything. Same source.
- Wording: the lowest band is "Pay Attention", not "bad" or "red". https://support.ouraring.com/hc/en-us/articles/360057791533
- Calibration: "up to two weeks" to learn averages. "Long-term" means the past two months. Two contributors need 14
  nights inside the last 90. Same source.
- Discoveries carry a caution: other factors can be at work, a tag may have little or no effect, and do not change
  medicine, food or training without a professional. https://support.ouraring.com/hc/articles/30697762898323 (snippet)

### 2.3 Algorithm as far as public

Readiness since December 2026: ten contributors in three groups. https://support.ouraring.com/hc/en-us/articles/360057791533

- Recovery: HRV Balance (recent average against the long-term baseline, last days weighted more); Resting Heart Rate
  (last night's lowest against the long-term average); Time in Recovery State (sleep time after the heart rate reaches
  its lowest point, six hours or more helps).
- Sleep: Total Sleep (against own baseline); Restorative Sleep (deep and REM against typical for age); Time Awake;
  Sleep Fragmentation (against own baseline).
- Body Balance: Body Temperature (against long-term night average); Respiratory Rate; Nighttime Breathing.
- Removed: Previous Day Activity, Activity Balance, Sleep Balance, Sleep Regularity. Oura's reason: "a hard workout
  doesn't automatically mean you are less recovered". Workouts now only feed the Activity score.
  https://the5krunner.com/2026/12/04/quick-read-oura-readiness-activity/ (4 Dec 2026)
- Weights are not published. The reviewer advises treating scores before and after the change as two different
  measures, and notes that Oura has moved closer to Whoop's night-only approach. Same source.
- A count mismatch between Oura's own pages (seven, nine, ten contributors) shows how often this moves.
  https://stack-archive.com/blog/oura-readiness-score-drops-activity-new-contributors-2026/ (snippet)

Accuracy and regulation:

- Night HRV and resting heart rate: best of the tested devices in the 2025 study (see 1.4).
  https://pmc.ncbi.nlm.nih.gov/articles/PMC12367097
- Oura words its health flags as patterns, not measurements: Blood Pressure Signals "does not measure actual blood
  pressure in mmHg". Oura also says Advisor "can't provide diagnoses". It has said it is seeking FDA clearance
  for a hypertension likelihood feature. https://www.techtarget.com/virtualhealthcare/news/366643738/Oura-launches-new-health-features-with-new-ring-release ;
  https://www.androidcentral.com/wearables/oura-ring/oura-expands-preventive-health-tools-in-app-seeking-longevity-in-users-lives
- Validity of the Readiness score as a predictor of performance: not verified (no independent study found).

### 2.4 Data and tags

- Data: the ring at night (heart rate, HRV, temperature, breathing, movement), day heart rate, tags typed or spoken,
  blood panels, meals through Oura Labs. https://www.wareable.com/wearable-tech/oura-cumulative-stress-cycle-insights-advisor-update-rollout-app-redesign (snippet)
- Tags do not change the scores. They mark days on the Trends charts, and tapping a tag highlights every day with that
  tag. Discoveries then state the correlation. https://ouraring.com/blog/view-your-tags-in-trends (snippet);
  https://support.ouraring.com/hc/en-us/articles/360055983614 (snippet)
- How many tagged days a Discovery needs: not verified.

### 2.5 Complaints

- Subscription on top of a paid ring (5.99 USD a month or 69.99 USD a year). Without it only the three scores show.
  Rivals (Samsung, RingConn, Ultrahuman) charge none. The CEO defends it as paying for research.
  https://www.notebookcheck.net/Oura-defends-subscription-paywall-of-the-Oura-Ring-4.1218222.0.html ;
  https://gcn.com/399-smart-ring-promising-over-health/20909/ (snippet)
- Lawsuits over how the subscription and abilities were presented. A court let the subscription claims go ahead in
  January 2026 (law-firm summary, secondary). https://lawfold.com/oura-ring-lawsuit/
- Bugs: naps logged wrongly, stress data vanishing, Android crashes, missing sleep data on Ring 4 and 5.
  https://channelnews.com.au/oura-quietly-files-for-ipo-as-users-revolt-over-subscription-costs-battery-failures-and-product-complaints/ ;
  https://support.ouraring.com/hc/en-us/articles/360037714493 (snippet)
- Score changes break history (Dec 2026 Readiness). https://the5krunner.com/2026/12/04/quick-read-oura-readiness-activity/
- Score anxiety, see section 6.

### 2.6 Habit and retention

- Morning score, same ritual as Whoop.
- Reports: weekly and monthly recaps, quarterly (needs 30 nights, arrives in January, April, July, October), yearly,
  and an anniversary report showing which contributors improved most in six months. Quarterly and yearly screens have a
  share button. https://support.ouraring.com/hc/en-us/articles/360046061373 (snippet)
- Circles: private groups sharing only the three main scores for the past two weeks, emoji reactions, up to 10 circles
  of 20 members. https://support.ouraring.com/hc/en-us/articles/15958088640147 (snippet)
- Year in Review that gives an identity (an archetype) and one focus, "less a stack of stats and more the story of the
  year". https://ouraring.com/blog/2026-year-in-review/ (snippet)
- Streaks and badges in Oura: not verified. Oura appears to lean on reports and gentle wording instead.

---

## 3. Zwift (brief)

- What it is: indoor cycling and running as a game. Standard 19.99 USD a month or 199.99 USD a year; Zwift Plus
  29.99 USD a month with an AI coach and filmed routes. https://support.zwift.com/de/pricing-faq-HygeG0ybH7 (snippet);
  https://www.cyclingnews.com/cycling-culture/training/zwift-plus-subscription-tier-ai-coach-adaptive-training-plans-real-world-video/
- XP and levels: 20 XP per km. Levels unlock equipment and roads. Level 101 and above arrived with faster levelling.
  https://zwiftinsider.com/earn-more-xp-2025/ (updated 4 Oct 2025); https://zwiftinsider.com/accelerated-leveling-101/
- Route badges: the first time you finish an official route you get its badge and a bonus equal to the XP of the
  route. All routes together were worth 102,217 XP in May 2025. This is the "collect the map" drive.
  https://zwiftinsider.com/earn-more-xp-2025/
- Week streaks, not day streaks: one ride over 2 km (or a run over 800 m) in a week keeps it. Bonus 300 XP in week 1,
  400 in week 2, 500 from week 3. Outdoor rides synced from Garmin or Wahoo count. Small visible flair at 4 and 12
  weeks. "Streak savers" can be earned. https://zwiftinsider.com/week-streaks ; https://support.zwift.com/es/zwift-fitness-tracking-SkUEwkHjkg (updated 14 May 2026, snippet)
- Weekly goal: set by hand or auto-adjusted, in time, distance, calories, stress points or kilojoules. Same source.
- Companion app "Fitness Trends": Training Score (rises with consistency, "normal for it to decrease while you rest"),
  Training Status from 42-day fitness against 7-day fatigue with plain words such as Ready, Fresh, Productive.
  https://zwiftinsider.com/fitness-metrics/ (snippet)
- Challenges with an end date: Route of the Week, Climb of the Week, seasonal tours with their own badges.
  https://zwiftinsider.com/weekly-challenges-release (snippet)
- 2026: the game suggests outdoor rides, takes your planned events into account, and (Sep / Oct 2026) lowers its
  suggestions on red or yellow Whoop days or low Oura Readiness. A "Progress widget" on the home screen shows the
  weekly goal and career numbers. https://www.bikeradar.com/news/this-season-on-zwift-spring-summer-2026 ;
  https://bikeradar.com/news/this-season-on-zwift-fall-2026 ; https://forums.zwift.com/t/connect-whoop-to-zwift-and-view-your-recovery/670843
- Complaints: price rises, the free trial dropped in 2025, Plus costs more through Apple, streak XP bugs.
  https://the5krunner.com/2026/12/22/zwift-plus-apple-price/ ; https://forums.zwift.com/t/not-getting-streak-xp/652111
- Drops (the in-game currency), Ride Ons and Robo Pacers: exist by common knowledge, but not verified from a current
  source in this pass.

## 4. TrainingPeaks (brief)

- What it is: the calendar where a coach plans and the athlete does. Bought by Garmin on 22 July 2026, run as a
  separate unit. https://www.bikeradar.com/news/garmin-buys-trainingpeaks-and-trainheroic ; https://bicycleretailer.com/industry-news/2026/07/22/garmin-acquires-trainingpeaks-trainheroic-platforms
- Price: Premium 134.99 USD a year (raised from 124.99 on 2 April 2025). https://trainingpeaks.com/pricing/for-athletes/ (snippet);
  https://help.trainingpeaks.com/hc/en-us/articles/12916774026765-TrainingPeaks-Annual-Premium-Subscription-Pricing-Update
- The formulas, from Dr Andrew Coggan's own article (updated 31 Oct 2023):
  https://www.trainingpeaks.com/learn/articles/the-science-of-the-performance-manager/
  - TSS = hours x IF squared x 100, where IF = normalized power divided by threshold power. One hour at threshold = 100.
  - CTL ("fitness") = exponentially weighted average of daily TSS, time constant 42 days.
  - ATL ("fatigue") = the same with a time constant of 7 days.
  - TSB ("form") = CTL minus ATL. Shown as yesterday's fitness minus yesterday's fatigue.
    https://help.trainingpeaks.com/hc/en-us/articles/204071764 (snippet)
  - Reading: TSB below -10 usually not fresh, above +10 usually fresh, between is neutral. "Do not apply too literally."
  - Ramp: raising CTL by more than 5 to 7 points a week for four weeks or more is risky.
  - If more than about 10 % of files are missing, read the chart with care.
- Planned against done, by colour: green within 20 % of plan, yellow 50 to 79 % or 121 to 150 %, orange further off,
  red not done, grey unplanned. https://help.trainingpeaks.com/hc/en-us/articles/204861204 (snippet)
- Coach link: the coach sees a feed of finished sessions and their colours, and the athlete writes a comment after
  each. Partner plans now sell a weekly written analysis with "consecutive weeks on plan".
  https://www.endurancesportswire.com/80-20-endurance-becomes-the-first-coaching-company-to-include-weekly-training-analysis-with-every-individual-plan-in-the-trainingpeaks-store/ (Oct 2026)
- Complaints: price, slow pace of new features, no AI coach. https://aitoolsbakery.com/blog/trainingpeaks-review/ (2026, low-grade source)
- No badges, no levels. Retention is the plan and the coach.

## 5. Apple Fitness and Apple Watch (brief)

- Rings: Move, Exercise, Stand. Since iOS 18 goals can differ by weekday and rings can be paused for a rest day or up
  to 90 days without losing the streak. https://www.tomsguide.com/phones/iphones/how-to-pause-your-move-ring-in-the-ios-18-fitness-app ;
  https://apps.apple.com/app/id1208224953 (snippet)
- iOS 26.1 (Nov 2025): a workout you forgot to record can be logged by hand and still counts for the rings.
  https://9to5mac.com/2025/11/07/ios-26-1-lets-you-close-activity-rings-even-if-you-forget-to-start-a-workout/
- Training Load (2024): each workout gets an effort rating 1 to 10 (automatic for common cardio, by hand otherwise).
  Load = effort x duration. The last 7 days are compared with the previous 28 and shown as one of five words: Well
  Below, Below, Steady, Above, Well Above. No number is pushed at the user. A reviewer found almost every workout was
  rated 7. https://support.apple.com/guide/watch/apde4c07a6cf ; https://dcrainmaker.com/2024/07/apples-training-load-vitals-watchos11.html (snippet);
  https://www.tomsguide.com/wellness/smartwatches/im-a-marathoner-and-have-been-testing-apple-watchs-training-load-feature-heres-the-pros-and-cons
- Vitals: 7 nights to set a "typical range" for each night metric. Each reading is "typical" or "outlier". A
  notification comes only when two or more metrics are outside the range, and it lists possible causes (medicine,
  altitude, illness). Apple says the watch is not a medical device. https://support.apple.com/120142
- Workout Buddy (2025, extended in watchOS 27 in 2026): spoken encouragement during a workout built from your own
  history, now with progress insights and Spanish. https://macrumors.com/2026/06/08/watchos-27-workout-buddy-upgrades-better-sleep-tracking ;
  https://www.apple.com/newsroom/2025/06/watchos-26-delivers-more-personalized-ways-to-stay-active-and-connected/
- Awards and limited challenges: "Ring in the New Year" is earned by closing all rings on seven days in January, and
  comes with an award and stickers for Messages. https://macrumors.com/2026/12/15/apple-watch-new-year-2027-challenge/
- Friends: share activity, and 7-day competitions scored at one point per percent of each ring, at most 600 a day.
  https://support.apple.com/guide/watch/apd68a69f5c7
- December 2026: redesigned Health app. Details not read. https://www.apple.com/uk/newsroom/2026/12/the-redesigned-apple-health-app-is-now-available/
- Monthly personal challenges and named streak awards: exist by common knowledge, not verified in this pass.

### Which of the three has most to teach a flight app

1. **Apple** teaches the most for a flight-form number: words instead of a number (five labels), a short stated
   baseline (7 nights), "typical or outlier", alert only when two signals agree, possible causes listed, streaks
   that can be paused, and no subscription.
2. **Zwift** teaches the most for coming back: week streaks (a pilot cannot fly daily), route badges (sites,
   peaks, triangles as a collection), dated challenges, and "rest is normal" wording.
3. **TrainingPeaks** teaches two narrow things: the fitness / fatigue / form model, which maps onto flying
   currency (see idea 6), and planned against done with a coach, which maps onto the school dashboard.

---

## 6. Score anxiety (applies to all)

- "Orthosomnia" is the name for an unhealthy fixation on perfect sleep numbers. A study of 523 adults put it at 3 %
  to 14 % depending on how strictly it is defined. https://pmc.ncbi.nlm.nih.gov/articles/PMC11592250/ (2024)
- A 2025 Canadian study (JMIR) found that among wearable users, sleep time fell more steeply as anxiety rose than
  among non-users. https://www.jmir.org/2025/1/e68816/PDF
- University of Utah Health, October 2026, describes tracking that makes sleep worse.
  https://healthcare.utah.edu/healthfeed/2026/10/orthosomnia-when-sleep-tracking-makes-it-harder-sleep
- A controlled test of whether a low readiness score by itself lowers performance: not verified (none found).

---

## 7. Ideas that transfer to Garud

Size: small = days, medium = a week or two, large = needs a server, a community or a lot of data.

| # | Idea | What the pilot gets | From | Size |
|---|---|---|---|---|
| 1 | Flight form as three words plus colour, number only on tap | "Good to go / Take it easy / Think twice" at a glance, no false precision | Apple Training Load, Oura bands | small |
| 2 | Stated baseline period: "Learning you: night 3 of 7", greyed until then | Honest start, no junk scores in week one | Whoop 4 days, Apple 7 nights, Oura 14 | small |
| 3 | "Typical or outlier" per input, and warn only when two or more agree | Fewer false alarms, and a reason with each one | Apple Vitals | small |
| 4 | Number, then the two or three contributors that moved it, then full detail | Trust: the pilot sees why | Oura Vitals tab | small |
| 5 | One daily highlight line on the home screen, changing by time of day and by what is new | One thing to read, not ten | Oura Today tab, Whoop Daily Outlook | medium |
| 6 | Currency as fitness / fatigue / form: airtime as the "load", 42-day and 7-day averages | "You are current", "rusty: 31 days since a thermal flight", "four long days, you are tired" | TrainingPeaks, Zwift Training Status | medium |
| 7 | Flight journal tags (slept badly, rushed, new wing, flew alone, alcohol last night) with yes / no, insight after 5 + 5 | "On days you tagged 'rushed' your launch took longer and your flights were 40 % shorter" | Whoop Journal, Oura Discoveries | medium |
| 8 | Always print the caution under an insight: pattern, not cause; small sample | Pilots do not over-read ten flights | Whoop, Oura | small |
| 9 | Week streaks with savers and a pause for weather, injury, winter | A streak a pilot can keep, no pressure to fly on a bad day | Zwift, Apple pause | small |
| 10 | Site and route badges: first flight at a site, first 50 km, first FAI triangle, each peak topped | A map to collect, reason to try new places | Zwift route badges | medium |
| 11 | Weekly goal the pilot picks, in airtime or flights or ground handling minutes, auto-adjusting | A goal that fits a weekend flyer | Zwift weekly goal | small |
| 12 | Monthly and quarterly report with "most improved" and a share card | Progress seen, something to show friends | Oura reports | medium |
| 13 | Year in the Air: totals, milestones on a timeline, year on year, one focus for next year, share card | The December moment everyone posts | Whoop and Oura recaps | medium |
| 14 | Spoken in-flight encouragement and facts from own history ("longest glide this year") | A companion voice, eyes stay outside | Apple Workout Buddy | medium |
| 15 | Forgot to record? Add the flight by hand or from an IGC file and it still counts | No broken streak for a flat battery | Apple iOS 26.1 | small |
| 16 | Dated challenges: "Ring in the New Year" style, e.g. five ground-handling sessions in January | Winter engagement when nobody flies | Apple, Zwift | small |
| 17 | Follow model with chosen metrics and a stealth mode, instead of open leaderboards | Share with a mentor or partner without a public race | Whoop Humans, Oura Circles | large |
| 18 | Planned against done for students, in colours, with a comment box the instructor sees | School dashboard that shows who did the task | TrainingPeaks | medium |
| 19 | Percentile lines ("more airtime than 80 % of Garud pilots this year") | Mild pride without a rank table | Whoop recap | large |
| 20 | Rest worded as normal ("form drops when you do not fly, that is expected") | No guilt in winter | Zwift Training Score | small |

What NOT to copy:

- A subscription, or features moved behind one later (Whoop 2025, Oura, Zwift Plus).
- A percentage with no explanation (Whoop forum threads).
- Changing the formula silently so old and new scores cannot be compared (Oura Dec 2026): version the score.
- Colours or words that imply a medical state (FDA letter to Whoop).
- Daily streaks and open leaderboards: in an air sport they reward flying when you should not.
- "Body age" numbers: they need a wearable, months of data and validation Garud does not have.

---

## 8. What a flight-form score should and should not be

### Should be

- **A prompt to think, not a permission.** Whoop frames Recovery as capacity for the day, Oura's lowest band says
  "Pay Attention". Garud's wording should be of that kind: "Two things are off today. Fly a simple plan."
- **Words first.** Three or four labels with colour. The number lives one tap down, with its contributors (ideas 1, 4).
- **Personal.** Every input is compared with the pilot's own normal, never with a population table (all four body apps).
- **Honest about what it knows.** Show which inputs were present today: "Based on sleep and pulse from your watch"
  or "Based on your answers only".
- **Quiet when unsure.** During the baseline period, or with missing data, show "learning" and not a guess. Follow
  Coggan's rule of thumb: with more than about 10 % of data missing, say so.
- **Versioned.** If the recipe changes, mark the date on the trend chart.

### Inputs without a wearable (phone only)

- A short self-check, 20 seconds: sleep last night (hours and quality), illness or medicine, alcohol in the last 12
  hours, stress or rush, food and water, mood. This follows the aviation IMSAFE checklist idea (from general knowledge, no source fetched) and needs no baseline.
- Currency from the logbook: days since last flight, airtime in the last 7 and 42 days (idea 6), days since last
  flight at this site, on this wing, in conditions like today's.
- Load of the last days from Garud's own records: hours flown, hike-up metres, long drives logged as a tag.
- Time of day against the pilot's usual, and hours awake.
- Phone sleep estimate from Health Connect if present (weak, label it as an estimate).

### Inputs with a strap or watch through Health Connect

- Night resting heart rate and HRV against a personal baseline. Night values are the ones every vendor uses, and the
  best-validated ones (section 1.4). Need 7 nights before the first reading and about 30 for a steady baseline.
- Sleep duration against own average, and against own need.
- Breathing rate and skin temperature where the watch gives them, used only as "typical or outlier" flags.
- Do not use yesterday's workout as a penalty by itself: Oura removed exactly that in December 2026.

### Baseline period

- Self-check and currency: work from day one.
- Body inputs: greyed for 7 nights ("night 3 of 7"), marked "early" up to night 30, and each input dropped for the
  day if last night is missing.

### Wording

- Say what was seen, then what it often means, then a flying suggestion: "Pulse at rest is 8 above your normal and
  you slept 5 h 10. That often goes with slower reactions. Consider a short, simple flight or ground handling."
- Never "you are fit to fly", never "safe", never "unfit". Never a diagnosis. Follow Apple's habit of listing
  possible causes and Oura's habit of adding "other factors may be involved".
- One sentence of meaning at most on the first screen.

### Safety and liability cautions for an air sport

- **A green score must never outweigh weather, site, airspace or the pilot's own doubt.** Show form beside the "should
  I fly" weather verdict, never merged into it, and never let a good body score lift a poor weather verdict.
- **Asymmetry.** Let the score only add caution. A low score can prompt; a high score should say nothing more than
  "nothing unusual seen".
- **The composite is unproven.** Independent work found Whoop Recovery unrelated to lab and questionnaire measures of
  recovery (section 1.4). No public study links any readiness score to accident risk or to piloting performance. Say
  this in the help text.
- **Wellness, not medical.** No disease names, no "detects", no clinical-looking values, no "medical-grade". The FDA
  letter shows that colour bands plus claims can cross the line. EU and Indian rules were not researched here: not
  verified, and worth a legal read before release.
- **Anxiety.** Make the score optional, allow hiding the number, and do not notify about it. Some users sleep worse
  when chasing a number (section 6).
- **No social pressure on it.** Never share or rank flight form.
- **Keep it on the phone.** Health data is sensitive. Compute locally and do not sync it unless the pilot asks.

---

## 9. Gaps in this research

- whoop.com refused direct reading, so Whoop's own wording comes from search extracts and third-party reports.
- Not verified: Whoop Sleep Coach naming and sleep-need method, Healthspan baseline length, Whoop team leaderboards,
  Oura chronotype and Resilience rules, Oura streaks, Zwift Drops and Robo Pacers today, Apple monthly challenges,
  TrainingPeaks 2026 features, any readiness-score study in pilots.
- Whoop and Oura weights are secret. Anyone who states exact percentages is guessing.
