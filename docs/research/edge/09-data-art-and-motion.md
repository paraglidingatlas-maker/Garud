# Edge research 09: data art, generative design, motion, and what Android can really do

Lane 09, 27 Dec 2026. Research only, no final concepts. Numbers in square brackets point to the source list at the end.
Screenshots and downloaded press images are in `/tmp/claude-0/s/147559306459/scratchpad/edge/09-data-art/shots/` and
`/tmp/claude-0/s/147559306459/scratchpad/edge/09-data-art/dl/`.

## 1. Headline finding

**The thing people share is not a prettier screen. It is an object made from their own data that could only be theirs,
in a visual code that could only be that brand's.** Spotify says its 2025 recap was shared more than 630 million times
and gave it its best single day of new subscribers ever [10]. Strava, Flighty, Oura and Slopes all now ship the same
kind of object: collectible cards, a passport, a night sky, a stack of highlight cards [13][14][17][18][19][20].

Free flight has nothing like it. Every paragliding shareable I could find is a literal map: a 3D satellite replay with
an orange line (SkyViz, Gaggle, replay.flights, XCviewer) or a photo with a track line and three numbers on top
[22][23][24][25][27]. SkyViz already claims 4,200 pilots and 12 million video views with that format [22], so "3D
flyover video" is taken and would make Garud a follower.

A flight, though, is unusually good raw material for a mark. It is made of two shapes only: helixes (climbs) and
straight lines (glides). Xavi Bou's photographs show that a bird's path, when you compress time, already looks like a
feather or a fern [5]. I ran a rough test on Garud's own sample flight files: about 100 lines of drawing rules gave
five flights five clearly different feather-like marks, with every thermal visible as a warm curl (section 3, item 1).
And Garud holds one data stream nobody else has, the pilot's pulse, so its mark can carry a layer no rival can draw.

On the technical side, everything needed for a still, an animated reveal and a share video is buildable in Compose
Canvas, most of it with no new library. The traps are 3D terrain (not shipped in MapLibre Native, and already owned by
rivals) and decoration that is not data.

## 2. Product-by-product notes: what I looked at

### 2a. Data art and personal artefacts

**Giorgia Lupi, Data Portraits at TED 2017.** A row of round cream badges, each with thin black hand-drawn line
figures and one or two colour segments (yellow, red, blue), and the wearer's name hand-lettered on it. Behind the desk
a printed legend shows which stroke stands for which answer. Each attendee answered a few simple questions and got a
unique badge; the stated goal was to "spark conversations" between strangers [1]. Lesson: the mark is abstract but
readable, because a small legend exists and people compare badges. Her wider "data humanism" point is that data is "a
fragment of a story" and should look personal and imperfect [2].

**Nicholas Felton, Annual Report 2014 (older, 2015).** Sixteen pages: a salmon cover packed with grey bubbles, then
white pages of very small histograms under large serif numbers in salmon and taupe, and taupe pages where round photographs are
joined by thin route lines. It was printed in a numbered, signed edition of 3,000 [3]. Lesson: density and print craft
make personal numbers feel like a collectible. This is the taste cross-country and competition pilots have.

**Refik Anadol, Wind of Boston (2017, older).** A tall LED canvas in an office lobby showing what looks like glossy
white folded porcelain, slowly moving. It is driven by one year of airport wind readings (speed, direction, gusts) at
20-second steps [4]. Reported technique: a particle engine pushed by attractors, a noise field and a global wind
vector, then rendered offline in film tools [4b]. Lesson: wind data can look like sculpture, but much of the beauty is
added noise and offline rendering. A phone app that must be honest cannot copy the method, only the ambition.

**Xavi Bou, Ornithographies.** One photograph: a sunset sea, and across the orange sky a dark ribbon with a row of
repeated wing shapes along it, rising and falling in three waves. It reads at once as a feather. Another: a starling
flock drawn as thousands of hair-fine grey lines sweeping into a bare tree. Another: gull paths looping round a sea
stack like pen calligraphy. He films birds and knits "thousands of photographs into one image"; while merging stork
footage he found "the storks were flying inside thermal currents", forming ribbons [5][5b]. Lesson: a flight path with
time compressed is already ornament. This is the closest existing image to "every flight gets its own feather".

**Eagle tracking maps.** The viral "one eagle over 20 years" map was really about 20 steppe eagles in under a year
[6]. It still spread everywhere, because a tangle of lines from one tagged bird tells a story with no legend at all.
Max Planck work on 55 tracked golden eagles in the Alps found that young eagles "literally need to learn to fly, at
least when it comes to using uplifts" [7]. That is a true, usable story for an app named after an eagle.

**Wind maps: hint.fm (2012) and earth.nullschool.** I captured the Alps and western Mediterranean on nullschool: a
dark blue ground, thin white coastlines, and thousands of short pale green streaks that bunch and brighten where the
wind is strong, with a tight whirl beside Corsica [8]. Slate's headline called it "mesmerizing" [8b]. Lesson: moving streaks
explain speed and direction with no numbers. It is the most admired picture of air ever made, and no flying app uses
the idea.

**Spotify Wrapped 2025 and 2026.** 2026 press images: a black ground with film grain; soft concentric bands in violet,
green, pale blue and orange, like blurred map contours or a heat camera; a "Top 5 Artists" pack in holographic foil
that opens into cards with a round portrait, a condensed capital name, two stats and the hint "Tap to flip" [9].
Spotify says the look comes from "the contours of topographic maps" and that, for the first time, some visuals
"respond directly to audio" [9][9b]. The 2025 motion was built in Rive so that one animation file is driven by each
user's data, text length and language [10]. The 2021 "Audio Aura" gave each user a two-colour gradient from their top
two moods, weighted by share of listening [11]. Lesson: one strict visual system, personal content, built to be posted.

**Strava Year in Sport 2026.** Bright yellow cards with black tab headers: twelve monthly bars, a grid of twelve
monthly rings, a pill reading "LEGENDARY"; die-cut style stickers ("TOP 0.1%", a flame reading "410 weeks"); and a
persona card ("The Socialite") with a simple four-petal mark [13][14]. Rare means top 10% of the community, Legendary
top 2% [13]. Strava's "Sticker Stats" (2025) is a transparent sticker with a route outline and three numbers to drop on
your own photo [15]; its Flyover (2023) is a 3D video with an orange line [16]. Lesson: collectability works, but
ranking by volume is exactly what Garud's safety rule forbids.

**Flighty Passport 2026.** A navy passport booklet with a gold globe beside a phone showing "AROUND THE WORLD 51,100
mi" over a wireframe globe with orbit rings; share cards styled as a purple passport page and a red "Delay Report"
with split-flap digits [17]. Each page hides artwork that only appears in a "blacklight" view when you turn the lights
off in the app [18]. Lesson: borrow the physical objects of your own world (passport, departure board), and hide a
second layer for owners to discover.

**Oura Year in Review 2026.** Four dark night-sky cards: an aurora curtain, a comet, a half-lit moon, a four-point
star. Each is an "archetype" chosen from the shape of your year (change, one unusual stretch, a weekly rhythm,
steadiness) [19]. Lesson: body data told as a natural phenomenon, with no score. But there are only four pictures, so
it is a category, not a unique mark.

**Slopes Highlights (skiing).** Flat cobalt cards with white heavy capitals and a save and share button on each [20].
Clean, forgettable, interchangeable with any sport.

**SkyDemon heatmap wall art (powered aviation).** A square print, dark navy ground, all users' tracks over Europe
piled into a yellow to magenta glow, sold on aluminium [21]. Strava has the same glow for personal heatmaps but no
print export, and users ask for one [15b]. Nothing similar exists for paragliding that I could find.

**Free flight today.** SkyViz: 3D satellite terrain, orange track, chase camera, export at 400 times speed in 9:16;
also a photo overlay with a white track line, site name, airtime, distance and max altitude [22][23]. replay.flights
and XCviewer: 3D globe replays [24][25]. XCTrack's store pictures show a tangled coloured track on a map and black and
white boxes of numbers [26]. Gaggle's show phone mock-ups with a map and a 3D replay [27]. thermal.kk7 draws thermals
as small blue to yellow blobs on a hiking map [28]. All literal, all maps.

**Generic "GPS art" apps (the warning).** MADE Walking turns a walk into a white scribble on a purple square; its
store page says it has too few ratings to show a score [29]. ArtWalk and routeart do similar [29b]. Abstract art with
no meaning and no community does not travel.

### 2b. Motion language

- **Spring physics as a theme setting.** Material 3 Expressive replaces fixed durations with springs. `MotionScheme`
  gives "spatial" springs (things that move or change shape, allowed to overshoot) and "effects" springs (colour and
  fade, no bounce), each in fast, default and slow [30][31]. Google reports 46 studies with 18,000 people: key elements
  were found up to four times faster and the style was most liked by 18 to 24 year olds, but usability fell when labels
  or structure were removed, and "a strong minority" preferred calmer screens [32]. Compose Material 3 1.5.0 with the
  Expressive parts is stable as of December 2026 [33]. Garud is on Compose BOM 2024.12.01 and compileSdk 35 (checked in
  `app/build.gradle.kts`), so this needs a toolchain raise.
- **Data-bound motion files.** Rive (Wrapped 2025) lets a designer build one animated piece and the app feed it data
  [10]. On Android the stable Rive API is View-based; the Compose API is still marked beta [34]. Lottie is simpler but
  is play-only.
- **Meaning versus decoration.** Nielsen Norman Group: motion is for feedback, state change and showing where
  something went; keep it to roughly 100 to 500 ms; motion used as filler or only to delight tends to frustrate [35]. Wrapped breaks this
  on purpose, once a year, for a reveal. So spectacle belongs to rare moments (a flight has just ended), not daily
  controls.
- **Reduce motion.** Android's "Remove animations" sets the animator duration scale to zero; Compose's own animations
  follow it, but Lottie does not, and hand-written frame loops will not either (my inference), so both need a manual
  check and a still fallback [36].
- **Frame rate.** Android 15 adaptive refresh rate exists so small animations do not hold the panel at 120 Hz;
  Compose has `Modifier.preferredFrameRate` [37].

### 2c. Android feasibility

| Technique | State (with source) | Rough effort for Garud |
|---|---|---|
| Canvas drawing of a per-flight mark | Plain Compose `Canvas` and `Path`; already how Garud draws. Compute the geometry once, draw in the draw phase | 1 to 2 weeks including tuning the rules |
| Share image from a composable | `rememberGraphicsLayer` then `toImageBitmap()`; content need not be on screen [38] | 1 to 2 days (a share card already exists) |
| Animated reveal on screen | `Animatable` plus path trimming; spring specs. No library | 3 to 5 days |
| Glow, heat haze, flowing gradients | AGSL `RuntimeShader`, Android 13 and later only; used via `ShaderBrush` or `RenderEffect` [39]. Garud's minSdk is 26, so a plain fallback is needed; community libraries pick by API level [39b] | 3 to 5 days per effect plus fallback |
| Share video from recorded data | Media3 Transformer: compositions accept images, video and audio; `CanvasOverlay.onDraw(canvas, presentationTimeUs)` draws each frame; audio can be a second sequence [40][41]. Older write-ups needed a blank base clip [41b]. Lower-level route: `MediaCodec` input surface plus `MediaMuxer` [42] | 1 to 2 weeks; new dependency |
| HDR "brighter than white" | In-app: Android 15 `window.colorMode = COLOR_MODE_HDR` and `desiredHdrHeadroom`; Google warns that HDR next to normal UI makes the rest look grey [43]. In shared images: Ultra HDR JPEG with a gain map (Android 14), which Instagram on Android supports [44][45]. Not verified: whether Instagram keeps the gain map of an image shared in from another app | 3 to 5 days, experimental; test phone only at first |
| Haptics | Composition primitives (click, tick, slow rise, spin, thud) with support checks; Android 16 adds envelope effects for smooth swells, with no fallback on unsupported phones [46] | 1 to 2 days |
| Particle fields | No published Compose numbers for thousands of particles; reports of poor results with many drawn circles; sprite or batched drawing advised [47]. Must be measured on the S26 Ultra | 1 to 2 weeks for a flow-field view, after a 2-day spike |
| 3D terrain | MapLibre Native 3D terrain is still a work-in-progress branch (March and August 2026 newsletters); hillshade exists [48]. Garud uses osmdroid today | 4 to 8 weeks or more; not advised |
| 3D objects | SceneView (Filament) is a stable Compose 3D library with orbit camera and HDR lighting [49] | 2 to 3 weeks for one object viewer; large library |

Outdoor cost: at full brightness a dark OLED screen draws 39 to 47% less power than a light one [50]; the S26 Ultra
measured about 1,800 nits peak and is reported to ship with Android 16 [51]. So continuous shader or particle motion in flight costs
battery twice (GPU and lit pixels) and breaks the glance rule. Keep it for the ground.

## 3. Signature elements catalogue

**1. One mark per flight, drawn by rules (the "feather" test).**
What: a fixed-size mark whose every stroke is data. Where seen: Lupi's badges [1], Bou's bird traces [5], MIT Media
Lab's 40,000 logo variants and Nutella's seven million unique jars [52]. Why desire: it is yours alone, and comparing
two of them starts a conversation. Transfer, tested roughly: shaft = time from take-off to landing; about 110 barbs;
barb length = height above take-off; barb curl = turn rate; colour = climb (amber) or sink (blue). Five flights gave
five different marks; thermals show as glowing amber spirals, glides as straight blue combs (sketch:
`/tmp/claude-0/s/147559306459/scratchpad/edge/09-data-art/shots/feather-test2.jpg`, a feasibility check, not a
design). Garud-only layer: pulse along the shaft, shown only when a strap was worn. Risks: must stay readable in one
sentence; longer flights must not get bigger feathers (I had to fix the barb count for this reason); my first colour
ramp drifted close to red, which is reserved for SOS.

**2. The hidden second layer.**
What: a view only the owner finds. Where: Flighty's blacklight art [18]; Wrapped's tap-to-flip cards [9]. Why: discovery
and "look what mine does". Transfer: flip or tilt the mark to see the body layer (pulse, calm, working, high). This is
the one layer only Garud can show. Risk: health data should be shared only by choice.

**3. Thermal signature (small multiples).**
What: each climb drawn as its real spiral seen from above, wind drift removed, coloured by climb. Where: the principle
is Felton's small repeated charts [3] and Bou's stork ribbons [5b]. Why: pilots would recognise "that messy third thermal"
at once; it is a fingerprint of skill, not of size. Transfer: Garud already has thermal-centring replay data. Risk:
only meaningful to pilots, so it is for the debrief, less for Instagram.

**4. Flow streaks for air.**
What: short moving streaks whose direction, length and brightness are wind. Where: hint.fm, nullschool [8]. Why: it is
hypnotic and instantly understood. Transfer: the go or no-go forecast (wind by height) and the after-flight wind
estimate; a still version for sharing. Risks: honesty, since Garud's wind is an estimate from drift, so streaks must
show only measured or forecast values and say which; particle cost is unmeasured [47]; not for use in flight.

**5. Contours that react to sound or breath.**
What: soft contour bands that swell with audio. Where: Wrapped 2026 [9][9b]; Apple's Breathe animation grows on the
in-breath with haptic pulses [53]. Why: the picture feels alive and linked to you. Transfer: the breathing routine
before take-off (bands move with the paced breath, settle as pulse settles), and a share video where the mark grows
in time with the flight's own vario tones played fast. I found no flying app that turns a flight into sound for
sharing [54]; whether people would want it is my guess. Risk: in-flight use would be a distraction.

**6. Heat-glow accumulation.**
What: many tracks piled into a glow on a dark ground. Where: SkyDemon prints [21], Strava personal heatmap [15b]. Why:
it shows "my sky"; it is a wall object. Transfer: a season poster per site, or all tour clients' tracks over one valley
as a tour souvenir. Risk: needs many flights; a new user has an empty poster.

**7. Sticker on your own photo.**
What: a transparent mark plus two or three numbers. Where: Strava Sticker Stats [15], SkyViz overlay [23]. Why: the
pilot's photo is the hero; the brand rides along. Transfer: the feather as the sticker instead of a map line, which
also hides where the pilot took off. Risk: must be recognisable at thumb size.

**8. Collectible cards with real-world objects.**
What: packs, passports, foil. Where: Wrapped, Strava, Flighty [9][13][17]. Why: rarity and completion. Transfer with
care: Garud already has a passport of sites and Good Calls; a mark for a day the pilot chose not to fly would be new
and on-message. Risks: copying the trading-card look; rarity by height, distance or hours breaks the safety rule.

**9. Spring motion as a brand feel.**
What: one motion scheme: overshoot for things that move, none for colour. Where: Material 3 Expressive [30][32]. Why:
the app feels physical and modern without new art. Transfer: numbers that roll, tiles that settle, the mark that
unfurls. Risk: Google's own tests show a minority dislike bouncy screens [32]; flight pages must stay still.

**10. Haptic and HDR finish.**
What: a soft swell as the mark completes; highlights brighter than paper white in the shared image. Where: Android
envelope haptics [46]; Ultra HDR in Instagram [45]. Why: felt quality that screenshots cannot fake. Risk: device
dependent; HDR dims everything around it [43].

**11. The dense annual report.**
What: a Felton-style season book [3]. Why: status object for serious pilots. Transfer: a printable season report.
Risk: a year of data needed; not the first thing to build.

## 4. Whitespace: what nobody in free flight does

1. **No app turns a flight into its own abstract mark.** All shareables are maps, replays or stat overlays
   [22] to [27]; a search for art made from IGC files found only viewers. Confidence: medium to high.
2. **No shareable shows the pilot's body.** Rivals are recorders; none advertises pulse in a share. Confidence: medium
   (store listings checked, apps not installed).
3. **No share hides the location.** Every format shows the map. A mark with no map is safe to post from a private or
   sensitive site. Confidence: medium.
4. **No flight is turned into sound for a share video.** Confidence: medium to low (one search).
5. **No print or wall object from paragliding tracks.** SkyDemon does it for powered aircraft only [21]. Confidence:
   medium.
6. **No season recap with a designed, shareable form.** XStats, Sidekik and GlideLog show totals and charts [55].
   Confidence: low.
7. **No picture of moving air.** thermal.kk7 is static blobs [28]; nobody uses flow streaks. Confidence: medium.

## 5. Constraints and traps

- **Decoration is not data.** Anadol-style noise and Oura-style stock pictures are beautiful but invented. Garud's
  honesty rule means every stroke must come from a measured value, and estimates must be labelled.
- **Legibility or it dies.** MADE Walking shows what an unreadable scribble earns [29]. The rule set must fit in one
  sentence and be learnable from two examples.
- **Never reward more.** Strava's Legendary tier ranks by volume [13]. Garud's mark must be the same size for a
  20-minute sled ride and a 6-hour cross-country flight, and judgement (a Good Call, a calm pulse) should be what makes
  one special.
- **Do not chase 3D terrain.** It is the rivals' home ground [22][27], MapLibre Native terrain is unfinished [48], and
  Garud's map is osmdroid.
- **Spectacle stays on the ground.** Full sun, gloves, polarised glasses (which can dim or blank some screens [56]) and
  battery [50] all say: no shaders, particles or HDR in flight.
- **API levels.** AGSL needs Android 13, Ultra HDR 14, HDR headroom 15, envelope haptics 16 [39][44][43][46]; minSdk
  is 26, so each needs a plain fallback. Material 3 Expressive needs a toolchain raise [33].
- **Instagram compression.** Hair-thin lines shimmer in compressed video (my guess from the test image: 110 barbs is
  fine as a still, fewer and thicker strokes for video).
- **Motion settings.** Custom frame loops must check "Remove animations" themselves [36].
- **Not copying.** No foil trading cards, no passport booklet look, no Bou photographs. The feather belongs to the
  eagle already in Garud's icon.
- **Respect.** Garuda is a sacred figure for many people; a feather motif should be handled with care (my judgement,
  for the owner to weigh).
- **New-user emptiness.** Season pieces need a season. The per-flight mark works from flight one.

## 6. Sources

1. Giorgia Lupi, Data Portraits at TED 2017: https://giorgialupi.com/data-portraits-at-ted2017
2. Dezeen, Lupi interview (Aug 2025): https://www.dezeen.com/2025/08/19/dezeen-awards-judge-giorgia-lupi-five-projects/
3. Nicholas Felton, 2014 Annual Report: http://feltron.com/FAR14.html
4. Refik Anadol, Wind of Boston: https://refikanadol.com/works/wind-of-boston-data-paintings/ ; 4b technique: https://www.creativeapplications.net/project/wind-of-boston-data-paintings-by-refik-anadol-studios/
5. Xavi Bou, Ornithographies: https://www.xavibou.com/ornithographies/ ; 5b BirdLife interview (2021): http://www.birdlife.org/news/2021/05/07/meet-the-photographer-who-captures-the-beauty-of-birds-flight-paths
6. Eagle map: https://mymodernmet.com/eagle-tracking-map/ ; fact check: https://news.yahoo.com/fact-check-map-shows-movement-182554037.html
7. Max Planck Society, Flying like an eagle (Sep 2024): https://www.mpg.de/23464667/flying-like-an-eagle
8. earth.nullschool: https://earth.nullschool.net/about ; 8b Slate: https://www.slate.com/blogs/future_tense/2013/12/18/global_wind_map_cameron_baccario_s_visualization_of_world_weather_patterns.html ; hint.fm wind map: https://mapdesign.icaci.org/2014/01/mapcarte-2365-wind-map-by-hint-fm-2012/
9. Spotify, 2026 Wrapped: https://newsroom.spotify.com/2026-12-02/2026-wrapped-user-experience/ ; 9b Design Compass: https://designcompass.org/en/2026/12/03/spotify-wrapped-audio-reactive-design/
10. Rive, Spotify Wrapped 2025: https://rive.app/blog/spotify-used-rive-for-spotify-wrapped-2025
11. Spotify Engineering, Audio Aura (2021): https://engineering.atspotify.com/2021/12/the-audio-aura-story-mystical-to-mathematical
12. Fast Company, Wrapped 2026 design (blocked, not read): https://fastcompany.com/91650768/spotify-wrapped-2026-inside-the-design
13. 9to5Mac, Strava Year in Sport 2026: https://9to5mac.com/2026/12/11/strava-revamps-its-annual-fitness-recap-with-new-insights-collectible-cards-more/
14. Tom's Guide, Strava 2026 cards: https://www.tomsguide.com/wellness/fitness/you-collected-6-legendary-cards-whats-new-with-stravas-personalized-year-in-sport-stats-for-2026
15. BikeRadar, Sticker Stats: https://www.bikeradar.com/news/strava-sticker-stats-spring-2025-updates ; 15b heatmap print request: https://communityhub.strava.com/developers-api-7/heatmap-vprints-export-high-resolution-vector-maps-12827
16. TechCrunch, Strava Flyover (2023): https://techcrunch.com/2023/11/15/strava-launches-flyover-an-aerial-3d-video-recap-of-every-outdoor-activity-you-do/
17. Flighty Passport: https://flighty.com/flighty-passport/
18. iThinkDiff, Flighty Passport 2026: https://www.ithinkdiff.com/flighty-passport-2026-year-recap/
19. Oura, 2026 Year in Review: https://ouraring.com/blog/2026-year-in-review/
20. Slopes Highlights: https://news.getslopes.com/slopes-highlights-2025/ ; https://snowbrains.com/slopes-recap/
21. SkyDemon heatmap wall art: https://skydemon.aero/Store/heatmaps
22. SkyViz: https://skyviz.io/
23. SkyViz overlay guide: https://skyviz.io/learn/paragliding-flight-overlay
24. replay.flights: https://replay.flights/
25. XCviewer: https://xcviewer.org/
26. XCTrack on Google Play: https://play.google.com/store/apps/details?id=org.xcontest.XCTrack
27. Gaggle on Google Play: https://play.google.com/store/apps/details?id=com.flygaggle.flutterapp
28. thermal.kk7: https://thermal.kk7.ch/
29. MADE Walking: https://apps.apple.com/nz/app/made-walking/id6482293705 ; 29b ArtWalk: https://apps.apple.com/gb/app/artwalk/id1105141887 ; routeart: https://apps.apple.com/app/id6756786050
30. MotionScheme reference: https://developer.android.com/reference/kotlin/androidx/compose/material3/MotionScheme
31. Androidify and Material 3 Expressive (May 2025): https://android-developers.googleblog.com/2025/05/androidify-building-delightful-ui-with-compose.html
32. Google Design, Expressive research: https://design.google/library/expressive-material-design-google-research
33. Compose Material 3 releases: https://developer.android.com/jetpack/androidx/releases/compose-material3 ; https://www.androidheadlines.com/2026/12/compose-material-3-expressive-stable-material-2-deprecated.html
34. Rive Android runtime: https://rive.app/docs/runtimes/android/android
35. NN/g, animation purpose and duration: https://www.nngroup.com/articles/animation-purpose-ux/ ; https://www.nngroup.com/articles/animation-duration/
36. Android animations and reduced motion: https://dev.to/eevajonnapanula/android-animations-and-reduced-motion-2em2
37. Adaptive refresh rate: https://developer.android.com/develop/ui/views/animations/adaptive-refresh-rate ; https://developer.android.com/reference/kotlin/androidx/compose/ui/preferredFrameRate.modifier
38. rememberGraphicsLayer: https://developer.android.com/reference/kotlin/androidx/compose/ui/graphics/rememberGraphicsLayer.composable ; worked example: https://www.droidcon.com/2024/12/03/elevating-your-jetpack-compose-ui-with-graphicslayer/
39. AGSL: https://developer.android.com/develop/ui/views/graphics/agsl ; https://developer.android.com/develop/ui/views/graphics/agsl/using-agsl ; 39b tiered fallback example: https://github.com/XRC111/liquid-glass-compose
40. Media3 Transformer compositions: https://developer.android.com/media/media3/transformer/composition
41. CanvasOverlay: https://developer.android.com/reference/androidx/media3/effect/CanvasOverlay ; 41b older walkthrough: https://medium.com/aibygroup/create-an-animation-video-with-android-media-3-effects-adf4ef1e0c20
42. Android graphics, surfaces and encoders: https://source.android.com/docs/core/graphics/arch-st
43. HDR and user interfaces (Sep 2025): https://android-developers.googleblog.com/2025/09/hdr-and-user-interfaces.html
44. Ultra HDR image format: https://developer.android.com/media/platform/hdr-image-format
45. Instagram and Ultra HDR (Aug 2024): https://android-developers.googleblog.com/2024/08/instagrams-early-adoption-of-ultra-hdr-transforms-user-experience.html
46. Custom haptic effects: https://developer.android.com/develop/ui/views/haptics/custom-haptic-effects
47. Compose particle reports: https://slack-chats.kotlinlang.org/t/32839008/i-m-trying-to-do-a-particle-sim-when-looks-like-particle-val ; https://composables.com/jetpack-compose/androidx.compose.foundation/foundation/functions/drawParticles/examples
48. MapLibre newsletters: https://maplibre.org/news/2026-04-01-maplibre-newsletter-march-2026/ ; https://maplibre.org/news/2026-09-02-maplibre-newsletter-august-2026/ ; roadmap: https://maplibre.org/roadmap/maplibre-native/terrain3d
49. SceneView: https://github.com/sceneview/sceneview
50. Purdue dark mode study (2021, older): https://www.purdue.edu/newsroom/releases/2021/Q3/dark-mode-may-not-save-your-phones-battery-life-as-much-as-you-think,-but-there-are-a-few-silver-linings.html
51. Galaxy S26 Ultra display tests: https://www.tomsguide.com/phones/samsung-phones/galaxy-s26-ultra-lab-tests-show-that-its-dimmer-than-s25-ultra-even-with-privacy-display-turned-off ; review: https://m.gsmarena.com/samsung_galaxy_s26_ultra-review-2939p3.php
52. MIT Media Lab identity (2011, older): https://thenextweb.com/news/mit-media-labs-new-logo-has-40000-variations ; Nutella Unica (2017, older): https://www.dezeen.com/2017/06/01/algorithm-seven-million-different-jars-nutella-packaging-design/
53. Apple Watch Breathe: https://support.apple.com/en-gw/guide/watch/apd371dfe3d7/7.0/watchos
54. Vario sound explainer (the only near match for flight-to-sound): https://xcmag.com/?p=65415
55. XStats: https://apps.apple.com/lb/app/xstats/id6463858798 ; Sidekik: https://apps.apple.com/gb/app/sidekik-paragliding-hike-fly/id6738481976
56. Polarised lenses and screens: https://www.allaboutvision.com/sunglasses/polarized-lenses-and-lcd-screens/
