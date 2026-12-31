# Garud strategy review

31 December 2026, chat 26. Asked for by the owner: "re-evaluate our strategy and take a good look on how we stand
according to industry standards". Rivals and store rules were looked up today; sources are at the end.

## The short answer

**Garud is not behind on features. It is behind on proof.** In four weeks it grew to about 69,000 lines of code,
some 60 features, six languages, a cloud service and a web site, with 919 automatic tests. In the same four weeks
it recorded no real flight, no test report came back from the phone, and no other pilot has opened it. Step 1 of the
plan from 2 December, "prove the idea on one flight", is still not done.

My recommendation: **stop adding features now, and spend January to April proving and releasing what exists.**

## Where Garud stands

| Area | Against the industry | Verdict |
|---|---|---|
| Features in the air and after | As many as the established apps, more than the newcomers | [ok] Level or ahead |
| Its own idea (the pilot's state and judgement) | Still nobody else does it | [part] Ahead, but unproven |
| Code checks on the computer | 919 tests, your 367 flights as a test set | [ok] Good |
| Testing on a real phone and in the air | Every rival has years or at least months of it | [miss] Far behind |
| Ready for the Play Store | About a third of the steps done | [miss] Behind |
| Reach (iPhone, watch) | Android phone only | [part] Behind |
| Pilots using it | None | [miss] Zero |

## The rivals today

| App | Where | Price | What it is best at |
|---|---|---|---|
| XCTrack | Android | Free | The competition and XContest standard. Its flight files are accepted everywhere |
| SeeYou Navigator | Android, iPhone | About 55 dollars a year | Instrument plus planning, cloud and weather partners |
| FlySkyHy | iPhone only | One payment | The most configurable iPhone instrument |
| Gaggle | Android, iPhone, watches | Free core, paid plans from about 4.50 dollars a month | Simple recording, groups, live sharing, site forecasts, a chat-bot |
| OutDare | Android, iPhone | Free | "Flyable today" in green, yellow or red for 13,900 sites, with your own limits |
| XC Core | iPhone and Apple Watch now; Android and Wear OS "coming soon" | Free | Voice coach, pulse from the watch, replay video, a scored web debrief |
| Parafly, Aeromigo | iPhone (Aeromigo on Android in testing) | Free | Beautiful replays and films of the day |
| pgpilot | iPhone, Garmin watch | Free | Pulse from a chest strap, voice chat between pilots |
| Skyvarg | Web | About 9 to 16 euros a year | An AI debrief that compares you with others on the day |

Not looked up again today: Burnair and PureTrack (no change known since the earlier research).

**What this shows.** The field moved fast in late 2026, mostly on iPhone and mostly free. Raw pulse, replay videos,
year recaps and AI debriefs are now ordinary. On Android the serious choices are still XCTrack, Gaggle and SeeYou,
so there is an opening, but XC Core and Aeromigo are on their way.

## What Garud has that they lack

- **A check of the pilot, not only the weather:** readiness, currency (days since the last flight, new wing, new
  site) and a go or no-go that gives its reasons.
- **The pilot judged against their own normal,** not against an average: the stress map, the tensest moments, "how
  did it feel" against the pulse, the fear and confidence trend.
- **Tools for a guide or school:** roster, sign-off, end-of-tour report.
- **No account needed, no Google software inside, everything free, six languages.**

The honest caveat: the body side has never been seen working. You own no chest strap, and no flight with a real
pulse exists. The stress colours, the baseline and the "raised for you" wording are all untested ideas.

## What they have that Garud lacks

- **Pilots and flight hours in the field.** This is the big one.
- **A store page.** Garud can only be installed from a file.
- **iPhone and a watch app.** Most of the new rivals started there.
- **Accepted flight files.** Garud's file has no security record, so XContest and competitions will not take it.
  That needs outside approval (the CIVL letter) and cannot be solved by code alone.
- **3D replay and video to share,** and friends shown in the sky.

None of these is a missing feature that more building this month would fix.

## Ready for the Play Store?

| Step | State |
|---|---|
| Delete your account, in the app and on the web | [ok] Built |
| Crash reports and "send feedback" | [ok] Built, never seen with a real crash |
| Colour-blind colours, large text | [part] First pass, not tried with a screen reader |
| Aimed at the right Android version | [miss] **New finding.** Play has required Android 16 for new apps since 31 August 2026. Garud is built for Android 15. About a day of work, then a re-test |
| Release signing key | [miss] Only the public test key exists |
| Play developer account | [miss] Not opened. Your decision (below) |
| Privacy policy page | [miss] Not written |
| Play forms: data safety, health data, background location | [miss] Not filled in. Garud reads sleep and pulse data, so the health form applies |
| Email sender for sign-in codes, first real sign-in | [miss] Waiting for you |
| Store page: text, pictures | [miss] Not made |
| Battery use over a long flight | [miss] Never measured |
| Tested on a real phone | [miss] Almost nothing since build 0.1.84; nothing in the air ever |
| The public README on GitHub | [part] Described the very first version; corrected today |

## Quality and testing

**Strong.** 919 tests run on every change. Your own 367 flights were run through it: 477 hours against Aeromigo's
478, cross-country points at 99.8% of the reference scorer, no crash. The account rules had a security review.

**Weak.**

- **Nothing is tested on a device.** GPS, the barometer, Bluetooth, sound, recording with the screen off, and what
  Samsung's battery saver does to it have never been checked on real hardware.
- **The safety features are the least tested.** Crash detection, SOS, airspace warnings and live tracking have only
  ever run in simulation. These are the ones where a fault matters most.
- **Screens are checked by pictures that are then thrown away,** so nothing warns us when a later change breaks a
  screen.
- **The five translations have had no native reader** (you can judge the Norwegian yourself).
- **Size is now a cost.** Every new text is written six times, and every new feature adds to what must be tested
  by one person on one phone.

Small known faults (triangle scores slightly low on 14 of 362 flights, some top-landings missed in imported files)
are minor next to the above.

The normal order in the industry is: computer tests, then a device, then the ground, then a few friendly pilots,
then a closed test, then the store. Garud did the first step very well and has not started the second.

## The strategy

**Who it is for.** Android pilots from student to club cross-country level who want to fly better and decide
better. Not competition pilots: XCTrack owns them and the flight-file approval is out of our hands. Garud should
work beside the instrument a pilot already has, or as a first instrument for a new pilot.

**What to lead with.** Judgement, not pulse: "Should I fly today, and how did I really fly?" That works for every
pilot with no extra hardware. The chest strap and the watch are a second layer for those who want it.

**Why you are doing it.** With about 127,000 pilots worldwide, income from the app would be small. Its value is
what it does for Paragliding Atlas: your listeners and newsletter readers are the first users no rival can reach as
you can. That argues for keeping it free and cheap to run, as it is.

**What to stop or park.**

- All new features, until real flights have been flown with it.
- More competition tools and the signed flight file. Send the CIVL letter if you like, but do not wait for it.
- The next game stage, more languages, the iPhone app, the watch app, paid plans.
- For the first public version, consider hiding (not deleting) the competition setup and the school dashboard, and
  giving every new pilot the simple "starter" Garud. Fewer things shown means fewer things that can fail in public.

**What to do first, in order.**

1. **You, one hour at home:** install build 0.1.113 and go through a short ground checklist (I will give you ten
   points). I fix what breaks. Nothing else matters until this is done.
2. **You: buy a chest strap** (a Polar H10 or H9, roughly 60 to 90 euros). Without it the central idea cannot be
   tested at all.
3. **You: a walk and a car drive with Garud recording,** then the first real flight when the weather allows, with
   your MipFly beside it to compare.
4. **Me, meanwhile, without you:** move to Android 16, set up tests that run on a virtual phone with every change,
   draft the privacy policy and the store page, prepare release signing.
5. **You decide the Play account** (below), and we open it.
6. **Closed test** with 12 to 20 pilots from your newsletter when the European season starts, March to April.
7. **Public release** in May 2027 if the closed test is clean.

## Three decisions for you

1. **Freeze features until the first real flights?** I recommend yes.
2. **Buy the chest strap now?** I recommend yes.
3. **Play account: personal or through your ENK?** A personal account must run a closed test with 12 testers for
   14 days. An organisation account skips that rule but needs a D-U-N-S number, which can take up to 30 days. I
   recommend the ENK if it already has a D-U-N-S number (many Norwegian firms do; it is free to look up), and a
   personal account otherwise. Run the closed test in either case: the testers are what Garud needs most.

## Sources

- Google Play target version rule: https://support.google.com/googleplay/android-developer/answer/11926878
- Google Play closed test rule: https://support.google.com/googleplay/android-developer/answer/14151465
- Health data declaration: https://developer.android.com/health-and-fitness/guides/health-connect/publish/declare-access
- XC Core: https://xccore.uk/
- Gaggle: https://flygaggle.com/
- SeeYou Navigator: https://apps.apple.com/us/app/seeyou-navigator/id1485383554
- OutDare: https://outdare.app/
- Aeromigo: https://aeromigo.com/
- pgpilot: https://pgpilot.app/
- Skyvarg: https://skyvarg.ai/
- Earlier research in this repository: `docs/research/edge/` (27 December 2026), `docs/MARKET_REVIEW.md`,
  `docs/research/library-run.md`
