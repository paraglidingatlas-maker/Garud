# Site guide: facts and positions to review

Written 24 Dec 2026 (Wave 4, P3). This is every fact and every coordinate in the app's site guide
(`app/src/main/assets/sites/atlas.json`, the same file as `web/sites/atlas.json`), with where it came from.
Tick each line that is right, cross out or correct what is wrong, and say which sites you have checked yourself.
Every site is marked `checked: false` and the app shows "Not yet checked by the Atlas guide" until you say so.

**How to correct the guide without a new build:** edit `web/sites/atlas.json` (and the same file in
`app/src/main/assets/sites/`), raise `version` by one, push to `main`. The pages workflow publishes it to
`https://paraglidingatlas-maker.github.io/Garud/sites/atlas.json`; phones look for it once a day and use it when its
version is higher. To mark a site as checked, set `"checked": true` on it.

**Rules used.** Facts only where paraglidingatlas.com says them: the destination pages (Kenya, India, Panchgani,
read 24 Dec 2026) and the episode pages with their published transcripts. Coordinates are not on the Atlas site, so
each take-off or landing needed two public sources that agree within 300 m; heights are from two terrain datasets
(SRTM 30 m and ASTER 30 m, through OpenTopoData). Positions are rounded to 4 decimals. No tour dates are in the app,
only the tour links (the Kenya page lists January and February **2028**, Panchgani February 2028, Bir March to
November 2027; the brief says Kenya runs Jan/Feb 2027. Please check the web pages).

Abbreviations: **K** = paraglidingatlas.com/destinations/kenya.html, **I** = /destinations/india.html,
**P** = /destinations/panchgani.html, **EpK** = episode "Pre PWC Kenya: Nikolay Yotov" (transcript),
**EpE** = "Navigating India: Eddie Colfox", **EpJ** = "Navigating India: Jigish Gohil (Bonus Ep)",
**EpV** = "Navigating Panchgani (Pre PWC India)" with Vistasp Kharas, **OSM** = OpenStreetMap,
**APPI** = flyappi.org site database, **AT** = Airtribune competition pages.

**Sources tried and not usable:** ParaglidingEarth (paragliding.earth and its API) showed only a "site in
maintenance" page on 24 Dec 2026, so none of its data is used. paraglidingmap.com loads its positions with
scripts, so they could not be read. XContest's take-off pages need a login.

## Kenya (region)

| Fact in the app | Source | OK? |
|---|---|---|
| Season December to March | K ("Season December to March") | ☐ |
| Six sites from the Elgeyo escarpment at Kerio to the Chyulu Hills | K (Rift Immersive) | ☐ |
| Thermals 1 to 2 m/s early and late, 4 to 6 m/s midday, rare surges 6 to 7 m/s | K (Thermal Strength) | ☐ |
| Expect to climb to about 4,000 m, where it is cold | K (Requirements, Altitude) | ☐ |
| Most of Kenya sits under moderate easterly winds | K (Before You Book) | ☐ |
| Land away from schools, markets and crowds, remote but reachable by a vehicle; live tracking and a driver you trust | K (Flying Etiquette, rule 05) | ☐ |
| Buffalo the most dangerous animal, above all a lone male; hippos too | EpK (about 40:00 to 41:00) | ☐ |
| Do not land in the parks; land outside, right side of the fence, close to a road | EpK (about 39:30) | ☐ |
| Tour link https://paraglidingatlas.com/destinations/kenya.html | K | ☐ |
| Episode "Pre PWC Kenya: Nikolay Yotov", https://paraglidingatlas.com/episodes/pre-pwc-kenya-nikolay-yotov.html | episode page title and canonical link | ☐ |

Left out on purpose: K says "Takeoffs sit between 1,000 and 2,000m", but the Kerio take-off is at about 2,340 m and
Kijabe at about 2,600 m, so that line was not used. K says no special permits are needed for the tour's flying;
paraglidingmap.com's Kerio entry says (Jan 2023) the Elgeyo Marakwet county requires Paragliding Association of
Kenya membership and AMREF Flying Doctors cover for anyone flying the Kerio Valley. Neither is in the app: please
decide what the app should say.

## Kerio Valley

| Fact or position | Source | OK? |
|---|---|---|
| Base of the tour, where the world speed records are chased | K (site 01) | ☐ |
| Iten at 2,400 m on the lip of the Elgeyo escarpment; the Kerio about 1,000 m below | K (Iten and Kerio notes) | ☐ |
| East face of the escarpment is the wall pilots soar; long flights run north and south | K (Kerio note) | ☐ |
| Known for big out-and-return flights | EpK (about 15:00) | ☐ |
| Best wind E; "moderate easterlies are typical" | K (moderate easterlies; east face soared) | ☐ |
| Can be rough through sections; near the escarpment turbulence heavier than expected | K (It is not for you if) and EpK ("a little bit turbulent") | ☐ |
| Rating: Atlas tour IPPI 2 or equivalent | K (Pilot rating) | ☐ |
| Rough centre 0.72°N 35.65°E (only used when there is no take-off; not used here) | K (site 01) | ☐ |
| **Take-off "Kerio View" 0.6568, 35.5112** | OSM way 1490996920 "Paragliding Start Area" 0.65679, 35.51129; APPI take-off 18336 0.6568, 35.5112 ("ideal starting place is near the Hotel Kerio View"). 10 m apart | ☐ |
| Take-off height 2,340 m | SRTM 2,338 m, ASTER 2,331 m (paraglidingmap.com lists "Kerio View Hotel / Iten" at 2,344 m) | ☐ |
| Take-off faces E | from K: the east face of the escarpment is the one soared | ☐ |

Left out: a second OSM take-off, "Start Area" at 0.6390, 35.5143 (about 2 km south), has only one source. No landing
has two sources. Please note paraglidingmap.com reports a fence put up on the Kerio View launch plot in 2021 ("no
longer possible for paragliding to happen on the KV plot", seen January 2023), and a relaunch of paragliding at Kerio
View was reported in February 2026. Please check that the launch in the app is the one in use.

## Rift Valley National Park

| Fact | Source | OK? |
|---|---|---|
| Name "Rift Valley National Park"; "Flying over the floor of the Great Rift" | K (site 02) | ☐ |
| Rough centre 0.90°S 36.30°E | K (site 02) | ☐ |

No take-off or landing positions. (The park described on K, with Olkaria and no lions, reads like Hell's Gate; the
app keeps the name K uses.)

## Mount Longonot Crater

| Fact | Source | OK? |
|---|---|---|
| Dormant stratovolcano, intact crater rim, one of the more photographed flights | K (site 03) | ☐ |
| Rough centre 0.91°S 36.45°E | K | ☐ |
| Huge dust devils between Longonot and Suswa, a kilometre or more high; a danger for landing in low, sheltered ground | EpK (about 28:00 to 29:30, 38:30) | ☐ |
| Buffalo in the park round the crater; land outside | EpK (about 14:00, landing near the crater and walking two hours through the park) | ☐ |

## Kijabe Hill

| Fact | Source | OK? |
|---|---|---|
| Escarpment site on the eastern wall of the Rift, north west of Nairobi | K (site 04) | ☐ |
| Rough centre 0.93°S 36.58°E | K | ☐ |
| Conical hill about 600 m above the flatland | EpK (about 26:00) | ☐ |
| Strong convergences in the lee of the Aberdares | EpK (about 16:00) | ☐ |
| Afternoon north-easterlies are a back wind on take-off; the window closes when they come (shown as back wind NE) | EpK (about 11:00) | ☐ |
| Thermals accelerate under cloud base: danger of cloud suck | EpK (about 27:30) | ☐ |
| With the north-easterlies do not plan to land around Kijabe; land south of Naivasha | EpK (about 32:00) | ☐ |
| Lake Naivasha breeze can ground you; fly closer to the highlands | EpK (about 30:00 and 34:00) | ☐ |

Left out: take-off position. paraglidingmap.com lists "Kijabe Hill" (2,615 m) and "Kijabi" (2,755 m) but its
coordinates could not be read, and no second source was found. The transcript's height of the hill ("two six meters")
is unclear, so no height is given.

## Machakos Hills

| Fact | Source | OK? |
|---|---|---|
| Rolling hills south east of Nairobi, a change of character from the Rift walls | K (site 05) | ☐ |
| Rough centre 1.52°S 37.26°E | K | ☐ |
| Can be rough through sections of a flight | K ("Kerio and Machakos can be rough") | ☐ |

## Chyulu Hills

| Fact | Source | OK? |
|---|---|---|
| Young volcanic range between Tsavo and Amboseli, Kilimanjaro on the horizon | K (site 06) | ☐ |
| Rough centre 2.68°S 37.88°E | K | ☐ |
| Amboseli park, between the Chyulus and Kilimanjaro, is full of lions | EpK (about 17:00) | ☐ |

## Bir Billing

| Fact or position | Source | OK? |
|---|---|---|
| Season October to November at its peak; spring flies too, stronger and quieter; good flying from about 10 October well into November | I (Flying Season, FAQ 01) | ☐ |
| One launch at Billing about 2,400 m, landing field at the edge of Bir, front range works tens of km either way | I (Overview, Bir Immersive) | ☐ |
| Front range cloud base 3 to 3.6 km | I | ☐ |
| Standard day west to Dharamshala and back | I (Bir Immersive 02) | ☐ |
| Launch almost always nil-wind; launch cleanly forward | I (Overview, FAQ 02) | ☐ |
| Rating: tour IPPI 2 or equivalent; over the back a couple of hundred hours, SIV, kit for a night out | I (FAQ 02, rule 08) | ☐ |
| In a thermal join on the outside and turn the way others turn; leave the house thermal for the next ridge | I (rule 04, FAQ 09) | ☐ |
| Tell someone your plan, and when you have landed | I (rule 02) | ☐ |
| Some satellite communicators not legal in India: check before packing | I (rule 09, FAQ 07) | ☐ |
| paraguide.in (Jigish Gohil, lives in Bir) has a live weather station | I (Flying Season) | ☐ |
| About 800 visiting pilots in autumn 2023; accidents described are traffic accidents | I (rule 03, Etiquette intro) | ☐ |
| 17 Oct 2024 pilot carried from 3,000 m to above 7,000 m in a storm cloud; watch clouds, land early | I (rule 06) | ☐ |
| Landing out: terraces and power lines show up late | I (rule 07) | ☐ |
| Over the back everything steps up; help can take until the next day | I (rule 08) | ☐ |
| Launch: queue, lay out to the side | I (How a day runs, 03) | ☐ |
| Landing field big, grassy and busy; fly a full approach | I (rule 07) | ☐ |
| **Take-off "Billing" 32.0598, 76.7445** | OSM way 1328544291 "Billing Upper Paragliding Takeoff" 32.05958, 76.74434; APPI take-off 12970 32.0598, 76.7445. About 25 m apart | ☐ |
| Take-off height 2,440 m | SRTM 2,444 m, ASTER 2,446 m (I says about 2,400 m) | ☐ |
| **Reported landing "Bir landing field" 32.0423, 76.7084** | OSM way 493669071 "Bir Paragliding Landing Zone" 32.04227, 76.70857; APPI landing 9665 32.0423, 76.7084. About 20 m apart | ☐ |
| Landing height 1,410 m | SRTM 1,410 m, ASTER 1,399 m (APPI says about 1,400 m) | ☐ |
| Episodes: "Navigating India: Eddie Colfox" (.../episodes/navigating-india-eddie-colfox.html), "Navigating India: Jigish Gohil (Bonus Ep)" (.../episodes/navigating-india-jigish-gohil.html) | episode pages | ☐ |
| Tour link https://paraglidingatlas.com/destinations/india.html | I | ☐ |

Left out: OSM also has "Billing Lower Paragliding Takeoff" (32.0578, 76.7438), one source only. Take-off facing is
not stated anywhere checked, so it is blank. APPI's positions may have been imported from another database, so the two
sources may not be fully independent.

## Panchgani

| Fact or position | Source | OK? |
|---|---|---|
| Land of five hills: volcanic tablelands, sharp cliffs, punchy thermals, two hours from Pune | P (header, Overview) | ☐ |
| Season November to March | P | ☐ |
| Take-off Harrison's Folly about 1,100 to 1,200 m; climbs to 3,000 to 4,000 m in peak season | P (The height, FAQ 02, 03) | ☐ |
| Far more technical than Bir | P (Overview) | ☐ |
| Cliffs throw up strong thermals; sea breeze every evening | P (The air, The window) | ☐ |
| Longest local line about 100 km north west to Kamshet | P | ☐ |
| Wind starts N-NE and turns SE towards spring; take-off chosen to match | P (The season) | ☐ |
| Inversions at several layers; wind can change every thousand metres; each valley and bowl its own wind | P (The air) | ☐ |
| Rating: pilots who can take off in strong wind and strong thermic conditions; SIV advised; lee side not forgiving | P (FAQ 01) | ☐ |
| Local rule: below 1,800 m start looking for a safe landing | P (quote, FAQ 03) and EpV | ☐ |
| In the valleys land near a road in a cut field, never standing crops or sugarcane | P (FAQ 04) | ☐ |
| Power lines above ground: look for poles and shadows | P (FAQ 04) | ☐ |
| Top landing on the main tableland forgiving late afternoon (no position) | P (FAQ 04) | ☐ |
| Red dust at take-off: do not bring your best wing | P (FAQ 02) | ☐ |
| **Take-off "Harrison's Folly" 17.9435, 73.8316** | AT, Panchgani Paragliding Open 2018 and Panchgani Open 2025 pages: "Harisson's Folly (Panchgani East) 17°56'36" (17.9435)N; 73°49'53" (73.8316)E, elevation 1100 m"; APPI take-off 12973 "Harisson's Folly" 17.9435, 73.8316 | ☐ |
| Take-off height 1,100 m | SRTM 1,104 m, ASTER 1,107 m, AT 1,100 m | ☐ |
| Episode "Navigating Panchgani (Pre PWC India)" with Vistasp Kharas, .../episodes/navigating-panchgani-vistasp-kharas.html | episode page title (P calls it "Navigating Panchgani: Vistasp Kharas") | ☐ |
| Tour link https://paraglidingatlas.com/destinations/panchgani.html | P | ☐ |

Left out: AT also lists "Panchgani west" (17.931, 73.7999) and "Khingar (Panchgani South)" (17.897, 73.8183, 1,174 m)
take-offs, one source each. APPI says Harrison's Folly is "flyable with westerly winds", which does not match P's
north-north-east to south-east season wind, so no best wind sector is set. The two sources give exactly the same
figures, so they may share one origin.

## Kazakhstan and Peru

Listed as "Coming soon" with the enquiry links `https://paraglidingatlas.com/enquire.html?trip=kazakhstan` and
`...?trip=peru` (the enquiry form offers both and picks the trip from the link). No site details.

## Credits shown in the app

Where OpenStreetMap positions are used, the Site screen shows "© OpenStreetMap contributors (ODbL)" with APPI
flyappi.org, Airtribune and "SRTM and ASTER via OpenTopoData" as they apply. The map tiles keep the existing
OpenTopoMap credit.
