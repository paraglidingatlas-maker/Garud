# Lane 12 (gap): can the body carry the edge? What pulse really shows in flight, and how many pilots can supply it (27 Dec 2026)

Method: opened and read the accepted manuscript of Wilkes et al. (from the Exeter repository), the Free Flight
Physiology Project pages and take-off figure, the abstracts of the hang-gliding and skydiving studies, frames of two
paragliding videos with pulse on screen, two pilot forum threads, Garmin and Google store pages, Android developer
pages, one 2026 wearable validation paper and the EDPB case summary. Items marked "(summary only)" were read as
search summaries. Images: `/tmp/claude-0/s/147559306459/scratchpad/edge/body-signal-and-reach/shots/`; one plot:
`/tmp/claude-0/s/147559306459/scratchpad/edge/body-signal-and-reach/plots/stress_colour_model.png`.
Not opened: the Portsmouth "Fear of Flying" thesis page and core.ac.uk (both behind a robot check, 403).

## 1. Headline finding

**The body can be the hero of Garud's story, but not of its pixels.** Three facts decide it.

1. **A paragliding pulse curve has one big, reliable shape and it is not in the air.** Every pilot measured, amateur
   and professional, was above 140 bpm at take-off; the pulse then falls by 20 to 45 bpm over five minutes; the
   middle of the flight sits near 100 to 112 bpm at an energy cost "similar to driving a car"; landing brings a
   second rise ([Wilkes et al. 2018, accepted manuscript](https://hdl.handle.net/10871/31767);
   [project page and figure](https://www.freeflightphysiology.org/phase-1-results-hr/);
   [Morton 2010](https://pubmed.ncbi.nlm.nih.gov/20308696/)). Run through Garud's own stress formula, such a flight
   comes out almost one colour with two warm ends (my model, section 2A). A stress map is visible only if it is
   scaled to the pilot's own range in that flight.
2. **Reach is narrow and its widest door is one Garud has not noticed it already has.** Garud reads the standard
   Bluetooth heart-rate service (`record/HeartRateMonitor.kt:39`). Garmin, Coros, Polar, newer Suunto, Amazfit,
   Huawei, Xiaomi bands, Pixel Watch 2 to 4 and Whoop 4.0 can all present themselves as exactly that sensor, with no
   Play Services and no watch app (section 2B). The natural partner of the test phone, the Galaxy Watch, cannot do it
   natively. My rough estimate: 15 to 25 per cent of Android pilots could show live pulse on day one with nothing
   bought, well under 10 per cent would bother every flight, and beat-to-beat data needs a chest strap.
3. **Pulse is a poor trigger for anything the screen does by itself.** It is high for everyone at launch, it cannot
   tell fear from running, wrist readings are off by 5 to 14 bpm, and the literature on displays that adapt from
   physiology warns of oscillation and surprise. What is proven is declutter from crisp flight-state triggers with
   fixed positions and a lock (section 2D).

So the hero must be drawn from flight data every pilot has; the body is the layer that makes it personal
when a sensor is present. Publicity can lead with the body, using a real recorded flight.

Correction for other lanes: the "224-flight heart-rate study" is not a separate study. It is the Flymaster
part of Wilkes et al.: 224 flights with pulse existed in the Flymaster Live database on 23 January 2017, shared by
35 pilots; after quality screening 81 flights by 17 pilots were analysed
([manuscript](https://hdl.handle.net/10871/31767); core.ac.uk/download/141205008.pdf is the same paper).

## 2. Notes by part: what I read and saw

### A. What pulse really does in free flight

**Wilkes et al. 2018 (High Altitude Medicine and Biology; opened in full).** Four pilots at moderate altitude
(Chabre, to 3,073 m, 9.3 h, warm, "unchallenging"), two at extreme altitude (Karakoram, to 7,458 m, 19.3 h), two
flying manoeuvres, plus the 17 Flymaster pilots (138 h, mean flight 157 min, skill unknown). All male. Phases were
cut by hand: take-off is the five minutes after the last footfall, landing the five minutes before touchdown, plus
five-minute samples of two thermals and two glides, leaving out the first climb and the final glide. Findings:
oxygen use, pulse and breathing were statistically above rest **only in the take-off phase**; overall cost 1.7
metabolic equivalents; mean pulse 98 (15) bpm at moderate and 112 (14) bpm at extreme altitude; thermalling slightly
above gliding but not significantly; spirals held about 3 g, tumbles touched about 7 g for under a second. The
authors attribute the take-off peak to anticipation and social pressure as well as the run, and note the Karakoram
pilots must run faster in thin air. Limits they state: eight men plus public logs, no beginners, no baseline for the
extreme group ([manuscript](https://hdl.handle.net/10871/31767);
[PubMed](https://pubmed.ncbi.nlm.nih.gov/29265914/)). There is **no data on collapses or rough air**, and none on
novices.

**The figure I looked at** (`shots/ffp_takeoff_hr.png`): three mean lines over the 300 s after take-off. Flymaster
starts near 153 bpm and flattens at about 124; Karakoram 147 to 120; Chabre 143 to 100, with most of the fall in the
first 60 s. The groups differ far more in how fast they settle than in where they start
([page](https://www.freeflightphysiology.org/phase-1-results-hr/)). Warning: that website now carries long added
passages (morning variability thresholds, "experts recover in two to three minutes", a 22-pilot simulator result)
that are not in the paper and in places contradict it (the paper used a sensor shirt and ear probes, the site text
says chest straps and fingertip probes). I use only the figure and the opening paragraph that match the paper.

**Hang gliding, Morton 2010 (abstract opened).** Seventeen experienced pilots in competition, pulse and altitude
every 2 s: mean in flight 112 (11) bpm, 64 per cent of predicted maximum; launch 165 (12) bpm, 93 per cent; landing
154 (13) bpm, 87 per cent. Pulse was **inversely related to altitude** in all but one pilot (higher when lower).
Launch pulse did not correlate with reported anxiety. Fluid loss 0.55 l an hour
([PubMed](https://pubmed.ncbi.nlm.nih.gov/20308696/)).

**Other fields.** Skydivers: first-timers report more anxiety than experts but cortisol response is the same, so
"lack of concordance between self-reported anxiety and biological stress reactivity" in experts
([Hare 2013](https://pubmed.ncbi.nlm.nih.gov/23685228/)); a 2022 study found less experienced jumpers higher at
every moment ([PubMed 35590988](https://www.pubmed.gov/35590988/), summary only). Student pilots in light aircraft:
112 bpm solo against 106 with an instructor and 120 on check flights
([FAA AM67-15, 1967](https://www.faa.gov/sites/faa.gov/files/data_research/research/med_humanfacs/oamtechreports/AM67-15.pdf),
summary only). Formula 1: one driver held 148 to 163 bpm through a race
([case study](https://air.unimi.it/handle/2434/979648), summary only). Climbing: leading raises anxiety over top
rope in intermediates, with no significant pulse difference
([PubMed 24445539](https://pubmed.ncbi.nlm.nih.gov/24445539/), summary only). Heart-rate variability as a workload
measure in pilots gives "inconsistent results"
([2024 systematic review](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC11207491/), summary only).

**Public flights with pulse.** Scarce. (1) A beginner's top-to-bottom flight (`shots/yt_dt96_hqdefault.jpg`): a
speed line and a pulse line over 4 km; pulse peaks at 174 bpm in the first 200 m, sags to about 140, creeps up and
ends on a second peak of 162; average 148 ([YouTube](https://www.youtube.com/watch?v=dt96Iao4rLk), 887 views). (2) A
chest-strap flight with a burned-in gauge (`shots/yt_Rxl_sheet.jpg`): 136 bpm while laying out the wing, 147 in a
descending manoeuvre at -8 m/s, 129 and 119 in level flight
([YouTube](https://www.youtube.com/watch?v=RxlQ9oxSaRg)). (3) A pilot's log: driving 80 to 90, setting up 100 to
140, ground handling 150 to 160, walking up 160 to 200
([Paragliding Forum, 2007](https://www.paraglidingforum.com/viewtopic.php?t=13091)). No raw file with pulse was
obtainable: Flymaster Live no longer exposes it and X-Alps athletes use pulse for hiking zones ([Red Bull, 2025](https://www.redbullxalps.com/int-en/the-science-of-speed), summary only).

**Things that move pulse with no fear:** the launch run and ground handling (above); altitude (+14 bpm between the
two groups); cold and heat (the authors expect a rise); thermalling's isometric effort; g load; fluid loss. Going
the other way, pulse falls with height in ordinary flying, which fits "low is where the work and worry are".

**My model** (the plot above, labelled simulated): a two-hour flight built from the published means
(Chabre take-off curve, cruise near 100, three assumed rises of 15 bpm, landing rise to about 135), coloured with
Garud's formula and ramp (`data/Stress.kt`, `ui/StressUi.kt:106-113`).

| Setting | Index for the middle 80 per cent of the flight | Time above "tense" 0.6 | What you see |
|---|---|---|---|
| Resting pulse entered (60), maximum 180 | 0.29 to 0.42 | 1 per cent | one blue-violet band, slightly warmer ends |
| No resting pulse: this flight's 10th percentile (94) | 0.01 to 0.18 | 0 | blue; lane 10's fear confirmed |
| Scaled to this flight's own 10th to 95th percentile | 0.03 to 0.79 | 21 per cent | clear bands at launch, the three rises and landing |

**Conclusion for A.** A pulse-coloured track has a visible shape on an ordinary flight only at its two ends unless
it is drawn relative to that flight. Mid-flight changes are plausibly 10 to 20 bpm (a guess; nobody has published
them). Garud may honestly say: "pulse" (measured), "low, raised or high for you", "settled N minutes after
take-off", "your pulse rose here", each with the flight context beside it (at launch, low over the ground, in a
turn). "Calm" is defensible as "near your own flying floor". It may not state "stress", "fear" or "where you tensed
up" as fact, score pilots against each other, treat a low pulse as safe, or use health words.

### B. Sensor reach

**What Garud can read with no Play Services** (anything that advertises service 0x180D):

| Route | Live pulse | Beat-to-beat | Notes and source |
|---|---|---|---|
| ECG chest strap (Polar H9, H10, Garmin and generic) | yes | yes (H10 matches a 12-lead ECG) | [Wareable](https://www.wareable.com/fitness-trackers/polar-verity-sense-vs-h10) (summary only); one user says Garmin's HRM-Pro Plus sent none, [Garmin forum](https://forums.garmin.com/sports-fitness/running-multisport/f/forerunner-255-series/318216/bug-broadcast-hrv-r-r-intervals) |
| Optical armband (Polar Verity Sense, Coros) | yes | no | [Elite HRV list](https://elitehrv.com/heart-variability-monitors-and-elite-hrv-compatible-monitors), [HRV4Training](https://hrv4training.substack.com/p/week-28-optical-sensors-for-spot) (summaries) |
| Garmin watch, "Broadcast Heart Rate" | yes: Forerunner 55/165/245 and up, Fenix 6 to 8, Epix, Venu, Vivoactive 4/5, Instinct 2/3 | no (forum report) | [guide](https://bikecompanion.app/en/broadcast-heart-rate-watch-to-phone/); [Garmin manual](https://www8.garmin.com/manuals/webhelp/forerunner945/EN-GB/GUID-D8D363C2-0690-48D4-95E2-A3557E7D53C2.html): costs battery; stops on leaving the screen unless an activity runs |
| Coros Pace 2/3/Pro, Apex 2, Vertix 2 | yes | no | same guide |
| Polar watches (Grit X, Vantage, Pacer) | yes, "HR sensor mode", only from a sport's pre-start or recording | not stated | [Polar manual](https://support.polar.com/e_manuals/grit-x/polar-grit-x-user-manual-english/content/hr-sensor-mode.htm) (summary only) |
| Suunto Race family | yes, from firmware of April 2026; older models no | not stated | [release notes](https://www.suunto.com/en-gb/Support/Software-updates/Release-notes/suunto-race-software-updates/) (summary only) |
| Amazfit, Huawei GT/Fit/Band, Xiaomi Band 9/10 | yes | no | guide above; [HypeRate list](https://www.hyperate.io/supported-devices) |
| Whoop | 4.0 yes; 5.0 reports are troubled | no | guide; [Whoop community](https://www.community.whoop.com/t/whoop-5-hr-not-showing-up-on-garmin-955-display/4338) (summary only) |
| Pixel Watch 2, 3, 4 | yes, standard profile since Wear OS 6 (October 2025); more battery drain | not stated | [Gadgets and Wearables](https://gadgetsandwearables.com/2025/10/11/google-pixel-watch-2-heart-rate-broadcasting/) |
| Galaxy Watch | **no native broadcast**; owners ask for it; third-party apps freeze when the screen sleeps | no | [Samsung community](https://us.community.samsung.com/t5/Galaxy-Watch/Feature-Request-Heart-Rate-Broadcasting-via-BLE-for-Galaxy-Watch/td-p/3314341) (summary only); [HrBroadcast](https://github.com/Dimlos-jp/HrBroadcast) |
| A Garud Wear OS app | yes if it acts as a Bluetooth heart-rate peripheral; the usual watch-to-phone channel "is part of Google Play services" | no (brief, section 5) | [Android](https://developer.android.com/training/wearables/data/overview) |
| Apple Watch with Android | no: "cannot stream heart rate to an Android phone" | no | guide above |
| Health Connect | **not live**: a store of records read afterwards, 30-day default history | no | [Android](https://developer.android.com/health-and-fitness/guides/health-connect/develop/read-data); which watch apps write pulse series was not verified |
| Oura | no route found | no | absent from the [HypeRate list](https://www.hyperate.io/supported-devices) |

**How many pilots carry a sensor.** No survey found. Proxies: 35 pilots had ever shared a pulse flight on Flymaster
Live five years after the Heart-G strap launched
([Wilkes](https://hdl.handle.net/10871/31767)); the best-known Garmin vario app shows "1K+ Downloads" (seen,
`shots/ciq_myvario.png`, [store](https://apps.garmin.com/apps/28768354-927a-407e-8803-75af980bed6e)) against 100K+
for XCTrack on Android ([Play](https://play.google.com/store/apps/details?id=org.xcontest.XCTrack&hl=en)); Gaggle's
Garmin screen, released December 2026, shows 100 downloads and reads no pulse
([store](https://apps.garmin.com/apps/82fc714c-2943-4d67-944b-a0e7730ad8a3)). Rivals that touch pulse do it through
the Apple Watch (Parafly, lane 10) or as replay decoration (XC Core, lane 08). About a third of Britons own a
smartwatch and half of Europeans own no wearable
([YouGov](https://yougov.com/en-gb/articles/51818-nearly-half-of-britons-concerned-about-wearable-tech-privacy),
[Ipsos for Huawei, 2025](https://www.mynewsdesk.com/dk/huawei-dk/pressreleases/2025-european-health-behavior-survey-over-80-percent-of-smartwatch-users-show-positive-health-changes-3394620),
summaries). Pilots who do wear one value it: "It has a high heart rate alarm that goes off when I'm flying ... so I
know I have to relax" (Suunto user); another reads variability and ignores bpm
([Paragliding Forum, 2023](https://www.paraglidingforum.com/viewtopic.php?t=109249)).

**Wrist accuracy.** Ten 2025-era wearables against an ECG strap: mean error 4.5 bpm (best) to 14.3 bpm (worst);
Garmin Vivoactive 5 5.1, Pixel Watch 2 4.9, Polar Pacer 9.7. A 10 °C room did not worsen any device, but each block
lasted minutes and skin temperature was not measured. Stop-start movement did: one watch went from 5.9 to 12.0 bpm
error ([JMIR Formative Research, 2026](https://pmc.ncbi.nlm.nih.gov/articles/PMC12912460/)). Error in activity is
on average 30 per cent higher than at rest ([Bent 2020](https://pubmed.ncbi.nlm.nih.gov/32047863/), summary only).
Nothing tests gloves, a watch over a sleeve, brake vibration or real mountain cold. Raised arms are unclear:
raising the hand increased the optical pulse amplitude in one study
([Hickey 2015](https://link.springer.com/article/10.1007/s10877-015-9761-0), summary only), while Wilkes notes
finger probes suffer "reduced perfusion, as the pilot flies with shoulders and elbows flexed above the heart" and
discarded 74 per cent of ear-probe oximetry readings. A 30 to 50 bpm launch peak survives a 5 to 14 bpm error; a
10 bpm mid-flight
rise does not.

**Chest strap under a harness:** no pilot voices found; unknown. **Prices:** Polar H9 about 59 euros, H10 and
Verity Sense about 89 ([Polar](https://www.polar.com/uk-en/heart-rate-sensors);
[comparison](https://www.zelpio.com/blog/polar-h10-h9-verity-sense-comparison/), summary only); generic straps
about 25 to 40 euros (my guess).

**Rough estimate (guesses, to be replaced by tour data).** (i) Day one, nothing bought: 15 to 25 per cent of
Android pilots could have live pulse; perhaps 5 to 10 per cent would switch broadcast on each flight; near zero for
Galaxy Watch owners until a route exists; near zero have beat-to-beat data. Lower still among new pilots and tour
guests. (ii) With 30 to 90 euros: any Android pilot can, with beat-to-beat data from an ECG strap; how many will buy
is unknown, I would plan for 10 to 30 per cent of engaged users.

### C. Stand-ins with no sensor (evidence only)

- **Flight phase and height above ground** (medium, by inference): the published curves are largely explained by
  phase, and pulse rose as height fell in 16 of 17 hang-glider pilots. Garud has both for every flight, imports
  included. It can honestly draw "where the flight asked most of you" without claiming a body state.
- **Self-rating at landing** (good as a subjective measure, and the point of "felt versus measured"): experts'
  reports and physiology diverge ([Hare 2013](https://pubmed.ncbi.nlm.nih.gov/23685228/)).
- **Fingertip on the phone camera, before launch and after landing** (medium, at rest only): in athletes a camera
  app's variability figure was within 17.5 per cent of ECG, with wider scatter than a strap
  ([2026 study](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC12819663/), summary only); finger movement spoils it
  ([2018](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC5832098/), summary only). Cold fingers are untested. This
  catches the one place the science says pulse matters, the minutes before take-off, with nothing bought.
- **Reaction test** (medium, ground only): a three-minute phone test detects sleep loss with smaller effects than
  the ten-minute standard ([Grant 2017](https://dx.doi.org/10.3758/s13428-016-0763-8)); a later study found it not
  interchangeable ([2022](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC8885985/)) (summaries).
- **Smoothness of control from motion sensors** (weak here): "steering entropy" tracked workload in a driving
  simulator ([SAE 1999](https://saemobilus.sae.org/papers/development-a-steering-entropy-method-evaluating-driver-workload-1999-01-0892))
  and was generalised ([Fessonia, 2021](https://arxiv.org/pdf/2110.01940)), but can fall when the operator freezes
  ([review](https://trid.trb.org/View/1128954)) (summaries). No flight validation, and a phone on the cockpit feels
  the wing and the air, not the hands.
- **Voice:** no usable evidence found. Treat as unsupported.

### D. Displays that change by themselves

**For, when the trigger is the vehicle's state.** Garmin's G1000 removes secondary items beyond +30 or -20 degrees
of pitch or 65 degrees of bank; altimeter, airspeed, attitude, vertical speed and the compass stay where they are
([Garmin](https://www8.garmin.com/manuals/webhelp/GUID-1FA95EDE-BA0A-4000-B109-7E73945389F7/EN-US/GUID-4CDD84F5-BEC6-4D50-971F-F231F0C18A58.html));
the G3X lets aerobatic pilots switch that off
([manual](https://www.manualslib.com/manual/1211812/Garmin-G3x.html?page=705)). Soaring already does it: LXNAV
enters thermal mode on circling detection and returns to the previous page
([manual](https://www.manualslib.com/manual/1255645/Lxnav-Lx80xx.html?page=134)), the XC Tracer Maxx II has a
setting for it ([manual](https://manualshive.com/en/manual/xc-tracer/maxx-ii/3174685?page=7)), TopHat labels the
page "(Auto)" ([forum](https://www.tapatalk.com/groups/tophat/page-displaying-t98.html)) (summaries). Saab's Night
Panel is a button, not automatic, and I found no independent test of it
([SaabPlanet](https://www.saabplanet.com/night-panel/), summary only).

**Against, when the trigger is the operator's body.** Physiological triggers "move up and down about the invoking
threshold"; operator-commanded changes have more support
([US NRC, 2020](https://www.nrc.gov/docs/ML2017/ML20176A199.pdf)). A 2026 air-traffic study asks for task cues
combined with physiology "to avoid oscillatory or unexpected adaptations that may undermine trust"
([Springer](https://link.springer.com/article/10.1007/s10111-026-00884-3)); a 2026 review adds that measures moving
together can share one artefact ([PMC](https://pmc.ncbi.nlm.nih.gov/articles/PMC13774296)). Systems that change mode
on their own reading of events are the root of "automation surprise"
([Sarter and Woods, NASA](https://ntrs.nasa.gov/api/citations/19980016965/downloads/19980016965.pdf)). In ordinary
software, adaptive menus were no faster and less liked than ones the user sets
([Findlater 2004](https://www.cs.ubc.ca/labs/edapt/papers/findlater2004.pdf)); accuracy and predictability both
raise satisfaction ([Gajos 2008](https://kgajos.seas.harvard.edu/papers/kgajos-chi08-predictability.pdf)) (all
summaries).

**Shipped products that react to pulse:** Wahoo's zone lights (lane 03); watch alarms; Mercedes' coach, which takes
pulse and stress from a Garmin watch, shows it and offers comfort programmes
([Garmin](https://www.garmin.com/en-GB/blog/using-wearables-to-improve-driver-safety-and-comfort/)); the game
Nevermind, harder when the player is aroused
([MIT Technology Review, 2015](https://www.technologyreview.com/2015/09/21/72421/keep-calm-and-play-on-video-games-that-track-your-heart-rate/))
(summaries). I found none that removes detail from an operating display because of pulse.

**Rules that make it safe:** trigger on flight state (circling, sink, height above ground, a g event), never on
pulse alone; fixed thresholds with a hold time; nothing that stays ever moves; one state each way; a visible mark of
the current state; a manual lock and an off switch; same behaviour with or without a sensor.

### E. Handling and sharing pulse data (sources, not legal advice)

In a case the EDPB published, the Finnish authority held that a heart-rate monitor maker "had been obliged to
request explicit consent to the processing of heart rate data on the basis of Article 9(2)(a)" and fined it 122,000
euros in December 2022; Norway was a concerned authority
([EDPB summary](https://www.edpb.europa.eu/system/files/2024-03/fi-2022-12-summarypublic.pdf), opened). Norway's
health directorate states the same rule for health data
([Helsedirektoratet](https://www.helsedirektoratet.no/normen/formal-og-behandlingsgrunnlag-faktaark-56/saerlige-krav-ved-behandling-av-helseopplysninger/tilleggskrav-til-behandlingsgrunnlaget),
summary only); no Datatilsynet page on training apps was found. Google Play treats Health Connect data as "personal
and sensitive", forbids permissions "not essential to your app's core functionality" and requires a health
declaration and privacy policy
([Play help](https://support.google.com/googleplay/android-developer/answer/12991134)). Whether software is a
medical device turns on its stated purpose
([MDCG 2019-11 rev. 1, June 2025](https://health.ec.europa.eu/latest-updates/update-mdcg-2019-11-rev1-qualification-and-classification-software-regulation-eu-2017745-and-2025-06-17_en));
the FDA's January 2026 guidance keeps heart rate and variability in "general wellness" if no disease is named and
nothing is called abnormal
([Covington](https://www.cov.com/news-and-insights/insights/2026/01/fda-issues-revised-guidance-on-general-wellness-products))
(summaries). Practical reading: explicit, separate, withdrawable consent before any pulse leaves the phone; pulse on
shared images opt-in each time; performance words only.

## 3. Signature elements catalogue

**B1. The launch signature.** *What:* the fall of the pulse over the first five minutes, drawn as one curve with
the time it took to settle. *Seen:* the project figure; the beginner's video. *Desire:* the one body event every
pilot has, large enough for any sensor, and it says something true ("above 140, like the professionals; settled in
four minutes"). *Transfer:* first card of the debrief and a shareable; a season line of settle time rewards
composure, not risk. *Risks:* settle time mixes the run, altitude and first-climb roughness; that experts settle
faster is suggested by the group curves, not proven; own history only.

**B2. Relative colour.** *What:* colour from the pilot's own range in this flight. *Seen:* my model; running maps
coloured by pulse (lane 10). *Desire:* turns a blue line into a readable picture. *Transfer:* a change of scaling in
`Stress.index` plus a label "relative to this flight". *Risks:* a dull flight still shows a "highest" band, so show
the bpm span and mute the colours when it is under about 15 bpm.

**B3. The watch as a strap.** *What:* an in-app guide per brand to switch on heart-rate broadcast. *Seen:* Garmin,
Coros, Polar, Suunto, Pixel menus. *Desire:* "works with the watch you already wear" is a store-page line.
*Transfer:* no new protocol; show the source and "wrist reading, approximate"; hide variability. *Risks:* battery,
per-flight friction, Galaxy Watch excluded.

**B4. Body bookends.** *What:* fingertip-on-camera pulse when armed and after "hold to land", with the self-rating.
*Seen:* camera pulse studies. *Desire:* gives the pilot with nothing a body moment at the two points where pulse
means most. *Risks:* cold fingers, a task at launch (optional, never blocking).

**B5. The pilot-set nudge.** *What:* an optional alert when pulse stays high while nothing in the flight explains
it. *Seen:* a Suunto owner's alarm, "so I know I have to relax". *Desire:* pilots already improvise it. *Transfer:*
pulse plus flight state, suppressed for the first five minutes. *Risks:* Garud's tile today says "high · breathe
out" above 140 (`LiveScreen.kt:555`), which would fire for every pilot at every take-off.

**B6. Quiet by flight state.** *What:* declutter from circling, sink or low height, fixed positions, lockable.
*Seen:* G1000, LXNAV, XC Tracer. *Desire:* the "quiet state" of lanes 03 and 04 with a trigger pilots can predict
and that works with no sensor. *Risks:* mode surprise without a lock.

**B7. "Where the flight asked most of you."** *What:* a demand layer from phase, height above ground, sink and g,
with pulse laid over when present. *Seen:* inference from Wilkes and Morton. *Desire:* the body-led picture exists
for every flight; pulse then shows whether the body agreed. *Risks:* an inferred index must be labelled as flight
data and must not read as a danger score.

## 4. Whitespace: what nobody in free flight does

- **Nobody explains a pilot's pulse.** Heart-G shows a number, XC Core plays a heartbeat, Parafly files it to
  Apple Health (lanes 01, 08, 10). No product relates it to phase or the pilot's own range. Confidence medium.
- **Nobody has published pulse in rough air, collapses or low saves, or in beginners.** The 2018 paper is still the
  only field data and avoided all of these. Garud's tours could produce the first. Confidence medium to high.
- **No flying app found that reads a broadcasting sports watch as a standard sensor**; rivals build watch apps.
  Confidence low (not every app checked).
- **No shipped display found that sheds detail because of pulse.** The evidence says that is for good reason.
  Confidence medium.
- **Settle time after launch as a personal skill figure.** Not found anywhere. Confidence medium.

## 5. Constraints and traps

- **Most flights will have no pulse.** Imports never, newcomers rarely. Anything that is empty without a sensor
  cannot be the first screen or the default share image.
- **Absolute thresholds mislead.** 140 bpm is normal at take-off for everyone; fixed bands and age-based maxima
  give one-colour maps.
- **Do not correct upward for height below about 3,000 m.** Garud subtracts 1 bpm per 300 m above 2,500 m
  (`Stress.kt`); the hang-gliding data runs the other way at ordinary heights. Keep the term for very high flights.
- **Wrist data is coarse** (5 to 14 bpm), unproven with gloves and cold, and carries no beat-to-beat intervals.
  The looping heartbeat line (lane 10) would be doubly dishonest on a wrist source.
- **Variability in flight is weak science** even with a strap. Keep it for mornings.
- **Never trigger the screen from pulse alone**, and never show a pulse prompt in the first minutes after launch.
- **Stop-start movement is where optical sensors fail**, which describes launch preparation.
- **Publicity needs one real recording.** A simulated pulse in store pictures would break the "recorded, not
  generated" promise (lane 06) and the honesty rule. None exists yet.
- **Consent and wording** as in part E; a high pulse must never look like a trophy.
- **Gaps in this lane:** the Portsmouth thesis was not opened (interview-based, no pulse data, summary only); no
  pilot voices on strap comfort; no evidence on which watch apps write pulse to Health Connect.

## Verdict

1. **Store pictures and publicity: yes**, as the story ("the only flight app that shows you, not just your
   flight"), shown on a real strap flight with relative colour and the launch signature, on top of a picture that is
   already striking from flight data.
2. **A pilot with a chest strap: yes after the flight** (launch signature, relative map, recovery after events,
   felt versus measured); in the air only as an ambient mark, never a trigger.
3. **A pilot with only a watch: partly.** Garmin, Coros, Polar, newer Suunto, Pixel and several bands give a live
   wrist pulse good enough for the launch and landing shape and coarse colouring; no variability; Galaxy Watch
   owners get nothing live today.
4. **A pilot with nothing: no.** For them the hero must come from flight data alone, with the self-rating and an
   optional camera reading as the body's bookends.

**What the January 2027 tours should measure** (owner plus guests, with consent):

1. One pilot wearing a chest strap and a broadcasting watch together: wrist error by phase, gloves on, watch over
   and under the sleeve; dropouts per hour for each.
2. The span of pulse in the middle of flights (after minute five, before the approach): is it 10 or 30 bpm?
3. Launch peak and settle time per pilot, experienced against newer, from several flights each.
4. Pulse change in the 30 s after marked events (rough air, a collapse-like moment, a low save) against the minute
   before.
5. Pulse against height above ground and against climbing, gliding, searching.
6. Stress colours under the three scalings of section 2A on each real flight: which one the pilot recognises.
7. Self-rating against measured level, and whether pilots agree with "your pulse rose here" moments.
8. Strap comfort after two hours in a harness, in pilots' words; phone battery with the link on.
9. What each pilot already wears, whether broadcast can be switched on unaided in under a minute, and whether a
   Galaxy Watch workout reaches Health Connect with a usable pulse series.
10. Camera pulse at launch with cold fingers: success rate.

## 6. Sources

Physiology: [Wilkes et al. 2018 manuscript](https://hdl.handle.net/10871/31767) ·
[PubMed record](https://pubmed.ncbi.nlm.nih.gov/29265914/) · [CORE copy, blocked](https://core.ac.uk/download/141205008.pdf) ·
[FFPP high heart rates](https://www.freeflightphysiology.org/phase-1-results-hr/) ·
[FFPP figure](https://www.freeflightphysiology.org/img/6-Heart-rates-during-the-first-five-minutes-following-take-off-logo.png) ·
[FFPP limitations](https://www.freeflightphysiology.org/limitations/) · [FFPP phase II](https://www.freeflightphysiology.org/phase-2/) ·
[Morton 2010](https://pubmed.ncbi.nlm.nih.gov/20308696/) · [Hare 2013](https://pubmed.ncbi.nlm.nih.gov/23685228/) ·
[skydiving 2022](https://www.pubmed.gov/35590988/) · [FAA AM67-15](https://www.faa.gov/sites/faa.gov/files/data_research/research/med_humanfacs/oamtechreports/AM67-15.pdf) ·
[HRV workload review 2024](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC11207491/) · [F1 case study](https://air.unimi.it/handle/2434/979648) ·
[climbing 2014](https://pubmed.ncbi.nlm.nih.gov/24445539/) · [Portsmouth thesis, not opened](https://researchportal.port.ac.uk/en/studentTheses/fear-of-flying/) ·
[X-Alps 2025](https://www.redbullxalps.com/int-en/the-science-of-speed)

Pilot recordings and voices: [video, beginner](https://www.youtube.com/watch?v=dt96Iao4rLk) ·
[video, overlay](https://www.youtube.com/watch?v=RxlQ9oxSaRg) · [forum 2007](https://www.paraglidingforum.com/viewtopic.php?t=13091) ·
[forum 2023](https://www.paraglidingforum.com/viewtopic.php?t=109249)

Sensors: [broadcast guide](https://bikecompanion.app/en/broadcast-heart-rate-watch-to-phone/) ·
[Garmin manual](https://www8.garmin.com/manuals/webhelp/forerunner945/EN-GB/GUID-D8D363C2-0690-48D4-95E2-A3557E7D53C2.html) ·
[Garmin forum, intervals](https://forums.garmin.com/sports-fitness/running-multisport/f/forerunner-255-series/318216/bug-broadcast-hrv-r-r-intervals) ·
[DC Rainmaker 2020](https://dcrainmaker.com/2020/04/garmin-wearable-broadcasting.html) ·
[Polar sensor mode](https://support.polar.com/e_manuals/grit-x/polar-grit-x-user-manual-english/content/hr-sensor-mode.htm) ·
[Suunto notes](https://www.suunto.com/en-gb/Support/Software-updates/Release-notes/suunto-race-software-updates/) ·
[Pixel Watch](https://gadgetsandwearables.com/2025/10/11/google-pixel-watch-2-heart-rate-broadcasting/) ·
[Samsung request](https://us.community.samsung.com/t5/Galaxy-Watch/Feature-Request-Heart-Rate-Broadcasting-via-BLE-for-Galaxy-Watch/td-p/3314341) ·
[HrBroadcast](https://github.com/Dimlos-jp/HrBroadcast) · [Heart for Bluetooth](https://www.appbrain.com/app/heart-for-bluetooth/lukas.the.coder.heartforbluetooth) ·
[Whoop community](https://www.community.whoop.com/t/whoop-5-hr-not-showing-up-on-garmin-955-display/4338) ·
[HypeRate devices](https://www.hyperate.io/supported-devices) · [Android data layer](https://developer.android.com/training/wearables/data/overview) ·
[Health Connect reads](https://developer.android.com/health-and-fitness/guides/health-connect/develop/read-data) ·
[Elite HRV](https://elitehrv.com/heart-variability-monitors-and-elite-hrv-compatible-monitors) ·
[HRV4Training](https://hrv4training.substack.com/p/week-28-optical-sensors-for-spot) ·
[Wareable H10](https://www.wareable.com/fitness-trackers/polar-verity-sense-vs-h10) · [Polar prices](https://www.polar.com/uk-en/heart-rate-sensors) ·
[price comparison](https://www.zelpio.com/blog/polar-h10-h9-verity-sense-comparison/)

Accuracy and reach: [JMIR 2026](https://pmc.ncbi.nlm.nih.gov/articles/PMC12912460/) · [Bent 2020](https://pubmed.ncbi.nlm.nih.gov/32047863/) ·
[Hickey 2015](https://link.springer.com/article/10.1007/s10877-015-9761-0) ·
[My Vario](https://apps.garmin.com/apps/28768354-927a-407e-8803-75af980bed6e) · [Gaggle for Garmin](https://apps.garmin.com/apps/82fc714c-2943-4d67-944b-a0e7730ad8a3) ·
[XCTrack](https://play.google.com/store/apps/details?id=org.xcontest.XCTrack&hl=en) ·
[YouGov](https://yougov.com/en-gb/articles/51818-nearly-half-of-britons-concerned-about-wearable-tech-privacy) ·
[Ipsos for Huawei](https://www.mynewsdesk.com/dk/huawei-dk/pressreleases/2025-european-health-behavior-survey-over-80-percent-of-smartwatch-users-show-positive-health-changes-3394620)

Stand-ins: [camera pulse 2026](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC12819663/) · [camera pulse 2018](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC5832098/) ·
[3-minute test](https://dx.doi.org/10.3758/s13428-016-0763-8) · [3 against 10 minutes](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC8885985/) ·
[steering entropy](https://saemobilus.sae.org/papers/development-a-steering-entropy-method-evaluating-driver-workload-1999-01-0892) ·
[a decade of it](https://trid.trb.org/View/1128954) · [Fessonia](https://arxiv.org/pdf/2110.01940)

Adaptive displays: [G1000 unusual attitudes](https://www8.garmin.com/manuals/webhelp/GUID-1FA95EDE-BA0A-4000-B109-7E73945389F7/EN-US/GUID-4CDD84F5-BEC6-4D50-971F-F231F0C18A58.html) ·
[G3X](https://www.manualslib.com/manual/1211812/Garmin-G3x.html?page=705) · [LXNAV](https://www.manualslib.com/manual/1255645/Lxnav-Lx80xx.html?page=134) ·
[XC Tracer Maxx II](https://manualshive.com/en/manual/xc-tracer/maxx-ii/3174685?page=7) · [TopHat](https://www.tapatalk.com/groups/tophat/page-displaying-t98.html) ·
[US NRC 2020](https://www.nrc.gov/docs/ML2017/ML20176A199.pdf) · [review 2026](https://pmc.ncbi.nlm.nih.gov/articles/PMC13774296) ·
[air traffic 2026](https://link.springer.com/article/10.1007/s10111-026-00884-3) ·
[Sarter and Woods](https://ntrs.nasa.gov/api/citations/19980016965/downloads/19980016965.pdf) ·
[Findlater 2004](https://www.cs.ubc.ca/labs/edapt/papers/findlater2004.pdf) · [Gajos 2008](https://kgajos.seas.harvard.edu/papers/kgajos-chi08-predictability.pdf) ·
[Saab Night Panel](https://www.saabplanet.com/night-panel/) · [Mercedes and Garmin](https://www.garmin.com/en-GB/blog/using-wearables-to-improve-driver-safety-and-comfort/) ·
[Nevermind](https://www.technologyreview.com/2015/09/21/72421/keep-calm-and-play-on-video-games-that-track-your-heart-rate/)

Data rules: [EDPB case summary](https://www.edpb.europa.eu/system/files/2024-03/fi-2022-12-summarypublic.pdf) ·
[Helsedirektoratet](https://www.helsedirektoratet.no/normen/formal-og-behandlingsgrunnlag-faktaark-56/saerlige-krav-ved-behandling-av-helseopplysninger/tilleggskrav-til-behandlingsgrunnlaget) ·
[Play Health Connect policy](https://support.google.com/googleplay/android-developer/answer/12991134) ·
[MDCG 2019-11 rev. 1](https://health.ec.europa.eu/latest-updates/update-mdcg-2019-11-rev1-qualification-and-classification-software-regulation-eu-2017745-and-2025-06-17_en) ·
[FDA 2026, Covington](https://www.cov.com/news-and-insights/insights/2026/01/fda-issues-revised-guidance-on-general-wellness-products)

Repository: `docs/research/edge/00-brief.md`, `10-garud-audit.md`, lanes 03, 04, 06, 08; `docs/PROJECT_BRIEF.md`
section 5; `data/Stress.kt`, `ui/StressUi.kt`, `ui/LiveScreen.kt`, `record/HeartRateMonitor.kt`.
