# Edge research, lane 11: the "nobody in free flight does X" claims, audited

27 December 2026. Method: not store pictures. I read the App Store version histories of 26 free-flight apps (the
latest 25 versions of each, about 500 release notes), Google Play listings, makers' sites and help pages, the Garmin
Connect IQ store through its own search service, two December 2026 forum announcements, Lu-Glidz, makers' own demo
videos (frames extracted), and I ran one rival's web tool on its sample flight. Source keys are in section 6.
Screenshots are in `/tmp/claude-0/s/147559306459/scratchpad/edge/claims-audit/shots/`.

## 1. Headline finding

**Eight of the fifteen claims are taken or largely taken, four are partly taken and only three are fully open. Most
of this happened in the last seven weeks, much of it in free apps.**
Pulse in flight, pulse on the shared video, a transparent photo card, the replay built around moments with spoken
findings, the pilot's own wing colours, named vario sounds and terrain lit by the real sun all shipped between
8 November and 25 December 2026 (Parafly, XC Core, Aeromigo, Gaggle 2.0, SkyTrackPro) or earlier in 2026 (Wingman,
OutDare, Vol).

**What is still open is narrow and is exactly Garud's own ground:** the pilot's state judged against their own baseline
(C4), a check of the pilot before take-off (C5), a mark for the decision not to fly (C6), a per-flight emblem drawn
from data (C10), a track coloured by the body (part of C2), a screen that reacts to the pilot (part of C11), and the
measured column of wind set beside the forecast column (part of C12). The winning sentence cannot be "we show your
pulse" or "we tell the story of your flight". It has to be about judgement and the pilot's own baseline.

## 2. Product-by-product notes (what I saw)

**XC Core** (free; App Store 1.0 on 3 Dec 2026; phone, Apple Watch, Wear OS, Huawei). Version 1.0.23 (7 Dec):
"NEW: Heart rate from your Apple Watch, live and saved with each flight" and "NEW: 3D replay video of your flight"
[S2]. The developer's forum post (19 Dec): "optional heart-rate logging (HRT in the IGC file, graph, and max/avg in
your flight summary on Apple Watch & Wear OS)" and a 9:16 video with "optional heart-rate readout + heartbeat audio"
[S1]. The features page lists what can go on the video: "a flight data box, an altitude strip, cinematic effects,
your name, and your heart rate when the file has it", and says watch heart rate and the video are "free for a limited
time" [S3]. Its web **Flight Coach (beta)** was the surprise. I loaded the sample flight: it returns "82/100 XC CORE
SCORE, Distance hunter", five sub-scores (one is "Safety and landing 9/15"), then a list of findings each pinned to a
time ("Thermal 1 · at 2:37", "Circling in sink · at 13:25", "Landing · at 47:07"), each with a play button, a "Pause
to talk" switch and a "Smart speed" replay. "Make my share card" gives a 1080 × 1350 card: night sky, a sunrise behind
a mountain skyline, a glowing track line with no map ("It shows the shape of your track but no map or coordinates"),
and the line "These are hints, not verdicts" [S4] (`xccore_coach_card.png`).

**Parafly** (free, iPhone and Apple Watch, first release 8 Nov 2026, 23 versions in 7 weeks) [S6]. Watch: "Heart rate
during the flight, saved to Apple Health if you want"; "The watch shows pulse". 25 Nov: a "Day film" that "tells the
day as a calm story", with "Mark this moment" on the watch, "Where you filmed, your clip fills the frame with its
sound and the 3D of that second moves into the corner", and "the light follows the real sun: warm in the evening,
long shadows". Also 25 Nov: vario voices named Classic, Glass and Soft. 6 Dec: a settings page called "thermal song".
8 Dec: "Hear where the lift is: stereo lift direction in headphones" (the same sentence XC Core uses as its
headline). 9 Dec: "Quiet glide" as the default sound, and "Forecast for this flight: each flight in your logbook
shows what the forecast said 2 days before, the day before and that morning, next to what was measured". 21 Nov:
"While circling the map fades, the ring lights up on the side with stronger lift". 19 Dec: a side view of the next
10 km with the glide line.

**Aeromigo** (free, iPhone, 3 Dec 2026) [S7][S8][S9]. I extracted frames from its own demo video
(`aeromigo_sheet.jpg`): a title card, then the flight at changing speeds (×5, ×25, ×182) with captions at the climbs
("+552 m in 11:00, average +0.8 m/s"), each climb drawn as an orange-to-yellow translucent column, two pilots' wings
in different colours, labelled peaks, an end card. Site: "The sun as it stood during your flight: white light by day,
warm by evening" and "Your wing, harness and helmet in your colours. Original colour schemes for 177 paraglider
models". The sun arrived in version 1.3 on 19 Dec 2026.

**pgpilot** [S10]. 22 Nov 2026: "Heart rate from a Bluetooth strap, shown only to you." It is the only phone app
found that reads a chest strap. The "Media" button lane 06 could not explain is an in-flight camera (12 Jul: "grab a
short clip from the front and back cameras at the same time"); from 22 Jul "the photos and videos you grab in the air
show up on the map as you replay". No note mentions data burned onto the footage. Apple Watch app from 13 Dec.

**Gaggle 2.0** [S11][S12][S13]. 9 to 12 Dec 2026: "3D: pilots wear their own wing colours". 7 Dec: Garmin watch
support. The Connect IQ listing is explicit that the watch is a second screen for "climb, altitude, height, speed,
heading, wind, duration, distance and fuel": no heart rate, and it needs a paid plan. 3 Nov: "event replays, with
moment markers". Its early-lift tone presets include one named "Syrinx", "a short birdlike whistle".

**Wingman** [S15]. Version 4.5, 22 April 2026: "New card designs for sharing your flights on social media, including
a 4:5 post format and a transparent overlay card." Version 5.2 (19 Dec): "Recap 2026". Its sister app Variometer+
added "options to show/hide heart rate" on the Apple Watch on 26 May 2023 [S16].

**OutDare** (free, "Nothing is locked") [S17]. 15 Jun 2026, Apple Watch: "your heart rate on screen". 1 and 11 Jul:
"tappable replay highlights" and a flyover with "your best moments called out". 23 Jul: "Share a 'will I fly?' card
straight into your club chat", the nearest thing to a not-flying share, but it is a forecast verdict, not a reward.

**Others.** SkyTrackPro: "The Story of a Flight" (30 Nov 2026: "Tells the day, how you got up, your strongest
moments, coming home") and "A wing design for each glider, with its own screen, a third color and brand designs"
(20 Dec) [S21]. Sidekik Plus (paid), 30 Nov: "A flight recap that shows what went well and what to try next"; 27 Nov:
a year in review with a "pilot persona" [S20]. XC Fly's new Apple Watch app (17 Dec): "Summary: max altitude, best
climb, glide ratio, wind and heart rate" [S18]. Vol Paragliding (new to all lanes): "Flight sticker overlays"
(11 Jun 2026) [S22]. SkyViz: its free overlay, seen, is a white track, altitude line and three numbers over the pilot's own
sunset footage; "the terrain is lit for the time of day you flew" is in the €58.80 a year plan [S23]
(`skyviz_feat_overlay.png`). burnair Go: "There is nothing to set in flight. The app shows
what matters at the right moment" [S25]. XC Tracer Maxx III: "The adaptive hillshading adjusts to the current sun
direction" and "The screens are fixed and cannot be modified" [S31]. XCTrack 1.0 (15 Dec 2026): its whole change log
has no body data, share card or wing colours [S28].

**Garmin.** Among 198 Connect IQ apps returned by eight searches, the free-flight apps with body data are My Vario
("Heartbeat available as an indicator in any view"; it says it is for sailplanes) and GlideApp (heart rate and blood
oxygen in its "Global view") [S32]. Garmin itself has no paragliding activity: an owner lists "Hand-Gliding, Wingsuit and Skydiving, only
Paragliding is missing" [S33]. A watch recording still gets Garmin Connect's usual heart-rate chart, which is generic
(my reading).

## 3. Signature elements catalogue (what rivals now ship that creates desire)

1. **Pulse and heartbeat on the reel.** XC Core [S1][S3]. Desire: proof that it was real. Transfer: do not lead
   with it; show the state word (calm, working, high against baseline), not beats per minute. Risk: a peak
   pulse reads as a trophy.
2. **Findings at timestamps, read aloud, ending in a score card.** XC Core Flight Coach [S4]. Desire: a verdict to
   post, plus a persona. Transfer: Garud's three findings need what XC Core lacks: the body and the decision. Risk:
   XC Core scores distance; Garud must not.
3. **The film lit by that hour's sun, with your own wing.** Aeromigo, Parafly, SkyViz [S8][S6][S23]. Desire: it looks
   like the memory. Transfer: table stakes for any replay film, not the edge.
4. **The card that sits on your own photo.** Wingman, Vol, SkyViz [S15][S22][S23]. Transfer: Garud needs one, but its
   content must differ (an emblem, a state, a Good Call), since the format is taken.
5. **Named sounds.** Parafly's Glass and Soft, Gaggle's Syrinx [S6][S13]. Transfer: a Garud sound needs a name and a
   story to count as identity. Risk: two rivals already say "Hear where the lift is".
6. **Forecast beside what was measured, per flight.** Parafly [S6]. Transfer: Garud can go further by height band.
7. **The app that sets itself.** burnair Go, Parafly, Vario One [S25][S6][S24]. Transfer: reacting to the
   pilot is the open part.

## 4. Whitespace: what nobody in free flight does

### Table 1. Claim by claim

Y yes, P partly, with date, wording and price where the source states it.

| Claim | Who does it, with evidence | Verdict |
|---|---|---|
| C1 pulse in flight | Y XC Core watch (7 Dec 2026, free for now) [S2]; Y Parafly watch (free) [S6]; Y pgpilot, strap (22 Nov 2026) [S10]; Y OutDare watch (15 Jun 2026, free) [S17]; Y Variometer+ watch (2023) [S16]; Y GlideApp and My Vario on Garmin (free) [S32]; Y Flymaster Heart-G (2012) [S34]; P SeeYou Navigator: a user's post is titled "Connecting O2Ring to heart rate monitor Navbox" (25 Sep 2025), maker site down [S29] | **Taken** (high) |
| C2 body after flight | Y XC Core: "graph, and max/avg in your flight summary" [S1]; Y XC Fly watch summary (17 Dec 2026) [S18]; P Parafly: saved to Apple Health [S6]; P Garmin Connect chart (generic). A track coloured by pulse: not found anywhere | **Partly taken** (high); body-coloured track open (medium) |
| C3 body on a share | Y XC Core video: "heart-rate readout + heartbeat audio" [S1][S3]. pgpilot says the opposite: "shown only to you" [S10] | **Taken by one free rival** (high) |
| C4 state against own baseline | Not found in any listing, change log or site read. XC Core's score has no body input [S4] | **Open** (medium to high) |
| C5 check of the pilot | Not found. Rivals check weather against limits (OutDare, Parafly, XC Core My Sites, Fly Decision) [S17][S6][S3][S38]; GoNoGo checks an aeroplane and a medical expiry date [S38] | **Open** (medium to high) |
| C6 reward for not flying | Not found. Nearest: OutDare "will I fly?" card [S17]; Wingman 5.2 offers games for when you "Can't fly" [S15] | **Open** (medium) |
| C7 sticker or overlay on own photo | Y Wingman "transparent overlay card" (22 Apr 2026) [S15]; Y Vol "sticker overlays" (11 Jun 2026, free) [S22]; Y SkyViz overlay (free, seen) [S23]; P Parafly picture on "your own photo" (15 Nov) [S6]; P Volario "your own photos on the flight card" (12 Dec) [S19] | **Taken** (high) |
| C8 data burned on own footage, on the phone | P Parafly film: own clip full frame with the 3D in the corner [S6]; P Volario 3D video "with your photos and clips" [S19]; P SkyViz overlay over own video, in a browser [S23]. pgpilot Media is a camera, no burn-in [S10]. Live numbers over the pilot's own footage: not found | **Partly taken** (medium) |
| C9 replay cut around moments | Y XC Core Flight Coach (findings with timestamps, "Pause to talk") [S4]; Y Aeromigo (seen) [S8]; Y Parafly "Highlights" and Day film [S6]; Y OutDare [S17]; Y SkyTrackPro Story [S21]; P Sidekik recap (paid) [S20]; P Gaggle moment markers [S11] | **Taken** (high) |
| C10 per-flight emblem, not a map | P XC Core score card: track shape, no map [S4]; route badge with "Hide positions and map" [S3]. An abstract mark generated from the flight: not found | **Open for a data emblem; the map-less card is taken** (medium) |
| C11 screen that changes by itself | Y by phase: Parafly [S6], Vario One [S24], XC Core ("opens by itself when you circle"; wind "hidden when it isn't reliable") [S3], Aeromigo [S9], burnair Go [S25]; P fixed quiet screens: Maxx III [S31]. Reacting to the pilot's state: not found | **Phase switching taken** (high); **pilot-reactive open** (medium) |
| C12 measured wind by height against forecast | P Parafly "Forecast for this flight ... next to what was measured" (9 Dec 2026) [S6]; P SkyNav "Convergence lines where measured and forecast winds meet" [S26]; P XCMania "Wind Layers by altitude" [S27]; P OutDare forecast track record against stations [S17] | **Partly taken**; the two columns side by side not found (medium) |
| C13 own wing colours | Y Aeromigo (177 models) [S8]; Y Gaggle 3D (Dec 2026) [S11]; Y SkyTrackPro wing designer [S21]; P Wingman badge colours [S15]. The whole app themed from the wing: not found | **Taken** in replay and markers (high) |
| C14 named sound identity | Y Parafly Classic, Glass, Soft, "thermal song" [S6]; Y Gaggle "Syrinx" and binaural (paid tier) [S13]; P XC Core's voice coach [S5] | **Largely taken** (high) |
| C15 terrain lit by the real sun | Y Parafly (25 Nov 2026) [S6]; Y Aeromigo (19 Dec 2026) [S9]; Y SkyViz Pro (paid) [S23]; Y Maxx III, live, in flight [S31]; P burnair Go "dynamic hillshading" [S25] | **Taken** (high) |

### Table 2. Rival by claim

Y yes; P partly; n the maker's own full list excludes it; a dot means not found in the sources named in the last
column (not proof of absence); † taken from the task brief, not re-verified.

| Rival | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 | 11 | 12 | 13 | 14 | 15 | Sources read |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| XCTrack 1.0 | n | · | · | · | · | · | · | · | · | · | P† | · | · | · | · | whole change log [S28] |
| SeeYou Navigator, Oudie N, Omni | P | · | · | · | · | · | · | · | · | · | · | · | · | · | · | 25 versions; group post [S29] |
| FlySkyHy | · | · | · | · | · | · | · | · | · | · | P† | · | · | · | · | 25 versions, site [S30] |
| Gaggle phone | · | · | · | · | · | · | · | · | P | · | P | · | Y | Y | · | [S11][S13][S14] |
| Gaggle on Garmin | n | · | · | · | · | · | · | · | · | · | · | · | · | · | · | [S12]; Apple, Wear OS: "live telemetry" only |
| Wingman and watch | · | · | · | · | · | · | Y | · | · | · | · | · | P | · | · | 25 versions [S15] |
| Variometer+ | Y | · | · | · | · | · | · | · | · | · | · | · | · | · | · | [S16] |
| XC Core and watches | Y | Y | Y | · | · | · | · | · | Y | P | Y | · | · | P | · | [S1] to [S5] |
| Parafly and watch | Y | P | · | · | · | · | P | P | Y | · | Y | P | · | Y | Y | 23 versions [S6] |
| Aeromigo | · | · | · | · | · | · | · | · | Y | · | P | · | Y | · | Y | [S7][S8][S9] |
| pgpilot and watch | Y | · | n | · | · | · | · | P | P | · | · | · | · | · | · | 25 versions [S10] |
| Volario | · | · | · | · | · | · | P | P | · | · | · | · | · | · | · | 21 versions [S19] |
| XC Fly and watch | · | Y | · | · | · | · | · | · | · | · | · | · | · | · | · | 25 versions [S18] |
| OutDare and watches | Y | · | · | · | · | P | · | · | Y | · | · | P | · | · | · | 24 versions [S17] |
| Sidekik | · | · | · | · | · | · | · | · | P | · | · | · | · | · | · | 25 versions [S20] |
| SkyTrackPro | · | · | · | · | · | · | · | · | Y | · | · | · | Y | · | · | 25 versions [S21] |
| burnair Go | · | · | · | · | · | · | · | · | · | · | Y | · | · | · | P | Play listing [S25] |
| SkyNav (Android) | · | · | · | · | · | · | · | · | · | · | P | P | · | · | · | Play listing [S26] |
| Vario One and watch | · | · | · | · | · | · | · | · | · | · | Y | · | · | · | · | 25 versions [S24] |
| XCMania | · | · | · | · | · | · | · | · | · | · | · | P | · | · | · | 25 versions [S27] |
| Vol Paragliding | · | · | · | · | · | · | Y | · | · | · | · | · | · | · | · | 10 versions [S22] |
| SkyViz (web) | · | · | · | · | · | · | Y | P | · | · | · | · | · | · | Y | site, seen [S23] |
| Garmin: GlideApp, My Vario | Y | · | · | · | · | · | · | · | · | · | · | · | · | · | · | [S32] |
| XC Tracer Maxx III | · | · | · | · | · | · | · | · | · | · | P | · | · | · | Y | product page [S31] |

All dots, from their listings and version histories [S37]: Swiss Vario, XC Vario (theFlightVario), XC Guide, FlyMe,
Wrist Vario, WeGlide Copilot, EXTK, ParaLogger, Paragliding Logbook, FlySafe, Paragliding Map, eVario, XStats. Not in
the table: Flymaster Heart-G (C1 yes, 2012) [S34]; Garmin's own recording (C1 and C2 partly, generic) [S33]; Skyvarg
(C9 partly, still a waitlist) [S41]; the X-Alps tracker (no body data found) [S40]; Suunto lists paragliding among
its sports and Coros shows no such mode (search summaries only for these three) [S39]. Skytraxx, Syride and Naviter
hardware pages could not be read.

### Table 3. Shape prior art

| Shape proposed for Garud | Who already uses it (seen 27 Dec 2026 unless noted) |
|---|---|
| Feather, fan of feathers | Niviuk P Series: a white feather inside an orange-red "P" (28 Feb 2023) [S36]. Gaggle's icon: three stacked blue wing or feather blades. Vario One's icon: a line-drawn bird (`icons_sheet.jpg`). Nobody counts feathers as data |
| Thermal coil or spiral | XC Core icon: an orange wing above a coil of stacked rings. FlyMe icon: a looped trail under an arrow inside a ring |
| Light column or beam | Aeromigo: orange-to-yellow column at each climb (seen in its video) [S8]. Wingman: a glowing column (lane 06). pgpilot: a green beam (lane 05). Crowded |
| Altitude skyline | XC Core score card: a mountain silhouette, decorative [S4]. SkyViz overlay and XC Core video: the altitude line or strip [S23][S3]. As a hero mark: not found |
| Heartbeat line along a track | Not found in free flight. XC Core shows a number and plays a sound [S1]. Big sport uses it on broadcast (lane 06) |
| "In range" band | Not found in free flight. Gentler Streak owns it in fitness (lane 02) |
| Wing arc | The category's default: Parafly, Volario, pgpilot, SkyTrackPro, burnair Go, WeGlide Copilot icons all use one. Avoid |
| Ring | FlyMe, SkyTrackPro and OutDare icons; Parafly's compass ring on the Fly screen [S6]; rings in fitness (lane 02). Crowded |

## 5. Constraints and traps

**Statements in reports 01 to 10 that are wrong or overstated, with corrected wording.**

1. Lane 01, 4.1 ("No app ... displays the pilot's state in flight, in replay or on a share card ... Confidence:
   high"). Wrong. Corrected: at least six products show raw pulse in flight and one puts it on the shared video;
   none judges it against the pilot's baseline.
2. Lane 01, 4.5 and lane 06, 4.5 (no story, no replay cut around moments). Wrong since July 2026 (OutDare). Corrected:
   story and moments are shipped by five rivals; none includes the body or a decision.
3. Lane 01, 4.7 ("None uses light, weather or time of day"). Overstated: true of live flight screens except the
   Maxx III; false for replay films.
4. Lane 02 table, "Body in the picture ... None of seven mentions pulse". Wrong: Parafly's description, one of the
   seven, says "Heart rate during the flight" [S6].
5. Lane 02 and lane 06, 4.3 (no transparent sticker). Wrong: Wingman since April 2026, Vol since June 2026, SkyViz.
6. Lane 02, year recap "Open". Wrong: Wingman Recap 2026, Sidekik's year in review with a "pilot persona", Volario's
   "flying year at a glance" [S15][S20][S19].
7. Lane 03, 4.2 (no side view of the glide ahead). Wrong: Parafly (19 Dec 2026) and burnair Go's "Airspace profile"
   [S6][S25].
8. Lane 03, 4.3. Reword: "Raw pulse is common; state against the pilot's own baseline is not found."
9. Lane 03, 4.4 ("No quiet state"). Overstated: burnair Go, the Maxx III and Parafly's "Quiet glide" sell less.
   Corrected: none goes quiet because the pilot is fine.
10. Lane 05, sun-lit terrain as a promising direction. Taken four times. Lane 05, 4.2 stands only in its narrow form.
11. Lane 06, 4.1 and lane 09, 4.2 (no shareable shows the body). Wrong: XC Core.
12. Lane 06, 4.2 (data on own footage). Stands in its strict form; add Parafly's and Volario's films and note that
    pgpilot's Media button is a camera.
13. Lane 07, 4.1 (no designed sound) and 4.2 (no wing colours). Overstated and wrong respectively.
14. Lane 09, 4.3 ("No share hides the location") and 4.6 (no designed season recap). Wrong: XC Core's card and
    badge; Wingman, Sidekik, Parafly's season poster.
15. Lane 10, 7 (rivals hold heart rate as "a stored number at most"). Understated: it is live on the wrist.
16. Still standing: lane 01 items 2 and 3, lane 06 item 4, lane 07 item 3, lane 08's "pride in judgement".

**Launched in November and December 2026 that change the picture.** Parafly (8 Nov, then 22 updates); pgpilot strap
pulse (22 Nov) and watch (13 Dec); Sidekik year in review and recap (27 and 30 Nov); SkyTrackPro Story (30 Nov) and
wing designs (20 Dec); XC Core (3 Dec) with pulse and video (7 Dec) and its Flight Coach; Aeromigo (3 Dec), sun
(19 Dec); Gaggle on Garmin (7 Dec) and wing colours (9 Dec), also reported by Lu-Glidz on 6 Dec [S35]; XCTrack 1.0
(15 Dec); XC Fly watch (17 Dec); Wingman Recap (19 Dec); SkyNav for Android 1.0 (22 Dec); Volario photo cards
(12 Dec). Pace matters: an edge that is only a feature will be copied within months (my judgement).

**Traps.** XC Core's score includes "Safety and landing" and a persona named for distance: a rival is already near
"judgement" language, from the wrong side. A not-flying reward may be open because it is hard to make desirable, not
because nobody thought of it (my guess).

**What I could not check.** Naviter's product pages and knowledge base returned error 520, so the Navigator
heart-rate navbox rests on one user's post title. Reddit: no direct request; one search summary returned no threads.
YouTube: one short opened (title only); I used makers' own video files instead. The German forum has
been read-only since 9 June 2026 [S35] and was not searched; parapentiste.info's search and Cross Country's search
failed. Suunto and Coros pages refused me. No app was installed, so paid-tier boundaries, watch screens and Wingman's
overlay card were not seen as pictures. The App Store shows only the latest 25 versions of each app. Android-only
change logs were limited to the current "What's new", except XCTrack's.

## 6. Sources

Read on 27 December 2026.

- [S1] XC Core announcement, 19 Dec 2026: https://www.paraglidingforum.com/viewtopic.php?t=118067
- [S2] XC Core, App Store version history: https://apps.apple.com/gb/app/id6838598537
- [S3] XC Core features: https://xccore.uk/features/
- [S4] XC Core Flight Coach (beta), sample flight run: https://xccore.uk/coach/
- [S5] XC Core home and watches: https://xccore.uk · https://xccore.uk/watches/ · https://play.google.com/store/apps/details?id=com.tarek.xccore
- [S6] Parafly, App Store description and 23 release notes: https://apps.apple.com/gb/app/id6832191236
- [S7] Aeromigo announcement, 4 Dec 2026: https://www.paraglidingforum.com/viewtopic.php?t=118024
- [S8] Aeromigo site, demo video and short: https://aeromigo.com · https://aeromigo.com/assets/video/oberland-720-avc.mp4 · https://youtube.com/shorts/hYkK1jk6ais
- [S9] Aeromigo, App Store: https://apps.apple.com/gb/app/id6833548210
- [S10] pgpilot, App Store: https://apps.apple.com/gb/app/id6759820116 · https://pgpilot.app/
- [S11] Gaggle, App Store: https://apps.apple.com/gb/app/id1556694314
- [S12] Gaggle for Garmin: https://apps.garmin.com/apps/82fc714c-2943-4d67-944b-a0e7730ad8a3
- [S13] Gaggle vario help and site: https://flygaggle.com/help/items/instruments-variometer/ · https://www.flygaggle.com/
- [S14] Gaggle, Google Play: https://play.google.com/store/apps/details?id=com.flygaggle.flutterapp
- [S15] Wingman, App Store: https://apps.apple.com/gb/app/id1563883190
- [S16] Variometer+, App Store: https://apps.apple.com/gb/app/id1636307202
- [S17] OutDare, App Store: https://apps.apple.com/gb/app/id6768607246
- [S18] XC Fly, App Store: https://apps.apple.com/gb/app/id6778536818
- [S19] Volario, App Store: https://apps.apple.com/gb/app/id6760786982
- [S20] Sidekik, App Store: https://apps.apple.com/gb/app/id6738481976
- [S21] SkyTrackPro, App Store: https://apps.apple.com/gb/app/id6756193792
- [S22] Vol Paragliding, App Store: https://apps.apple.com/gb/app/id6751476027
- [S23] SkyViz: https://skyviz.io/ · https://skyviz.io/features · https://skyviz.io/learn/paragliding-flight-overlay
- [S24] Vario One, App Store: https://apps.apple.com/gb/app/id1605797423
- [S25] burnair Go, Google Play: https://play.google.com/store/apps/details?id=cloud.burnair.go
- [S26] SkyNav, Google Play: https://play.google.com/store/apps/details?id=com.skynav4all.skynav
- [S27] XCMania, App Store: https://apps.apple.com/gb/app/id1494610953
- [S28] XCTrack change log and listing: https://xctrack.org/Change_Log.html · https://play.google.com/store/apps/details?id=org.xcontest.XCTrack
- [S29] SeeYou Navigator, App Store, and Naviter group search: https://apps.apple.com/gb/app/id1485383554 · https://groups.google.com/g/naviter-gliding-discussion-group/search?q=heart%20rate
- [S30] Flyskyhy: https://apps.apple.com/gb/app/id516879039 · https://flyskyhy.com/
- [S31] XC Tracer Maxx III: https://www.xctracer.com/en/xc-tracer-maxx-iii
- [S32] Garmin Connect IQ: https://apps.garmin.com/search?keywords=paragliding · https://apps.garmin.com/apps/28768354-927a-407e-8803-75af980bed6e · https://apps.garmin.com/apps/9530b9ff-4ca0-44de-848f-6ef66933888f · https://apps.garmin.com/apps/d3b4076e-79ca-4c95-bf2f-ac59549cae10
- [S33] Garmin forums: https://forums.garmin.com/outdoor-recreation/outdoor-recreation/f/epix-2/410281/missing-paragliding-activity · https://forums.garmin.com/developer/connect-iq/f/discussion/362138/why-garmin-should-consider-including-paragliding-activity-in-the-next-update-proposal
- [S34] Flymaster Heart-G manual (2012, older): https://manuals.online/flymaster/accessories/heart-g/user-manual/159m4
- [S35] Lu-Glidz: https://lu-glidz.blogspot.com/2026/12/newsticker-552026.html · https://lu-glidz.blogspot.com/2026/11/newsticker-522026.html · https://lu-glidz.blogspot.com/2026/05/newsticker-242026.html
- [S36] Niviuk P Series feather logo: https://niviuk.com/en/p-series-products-by-niviuk-paragliders-light-as-a-feather
- [S37] Listings with nothing found: https://apps.apple.com/gb/app/id324021792 · https://play.google.com/store/apps/details?id=org.theflightvario.simplevario.xc · https://play.google.com/store/apps/details?id=indysoft.xc_guide · https://play.google.com/store/apps/details?id=com.xcglobe.flyme · https://play.google.com/store/apps/details?id=com.touchingcloud.wristvario · https://apps.apple.com/gb/app/id6478563635 · https://apps.apple.com/gb/app/id6820433803 · https://apps.apple.com/gb/app/id1592582504 · https://apps.apple.com/gb/app/id6443794328 · https://apps.apple.com/gb/app/id1478795036 · https://apps.apple.com/gb/app/id449161459 · https://apps.apple.com/gb/app/id1543451777 · https://apps.apple.com/gb/app/id6463858798
- [S38] GoNoGo Preflight and Fly Decision: https://apps.apple.com/app/id6764206831 · https://play.google.com/store/apps/details?id=com.flydecision
- [S39] Suunto and Coros (search summaries; pages returned 403): https://www.suunto.com/Support/Product-support/suunto_7/suunto_7/sports-by-suunto/different-sports-and-measurements/ · https://support.coros.com/hc/en-us/articles/18693477649684-Activities
- [S40] Red Bull X-Alps tracking features (search summary): https://www.redbullxalps.com/int-en/3d-live-tracking-features
- [S41] Skyvarg (search summary): https://skyvarg-ai.pages.dev/
