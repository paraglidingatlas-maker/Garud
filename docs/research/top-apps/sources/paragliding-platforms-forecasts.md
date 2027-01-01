# Paragliding platforms and soaring forecasts: what makes them desirable

Research note for Garud. Reading only, no code. All sources were read on 1 January 2027 unless a different
page date is given. Where a fact could not be confirmed from a page I could open, it is marked "not verified".
Prices are as shown on the day and differ by country and store.

Contents: 1 Flight platforms, 2 Soaring forecasts, 3 Fly-or-not apps, 4 Data a free app can use,
5 A forecast a new pilot can read, 6 Ideas for Garud, 7 Surprises and gaps.

---

## 1. Flight platforms

### 1.1 XContest (World XContest, national contests, Live, airspace tool)

**Why pilots use it**
- It is the default place to publish a cross-country flight. Taking part is free, and the easiest upload is straight from
  the XCTrack Android app with the same account. https://www.xcontest.org/world/en/faq/
- The home page is a daily news feed of remarkable flights (for example, December 2026 items on a 9,047 m thermal flight
  in Bolivia and a 165 km flat triangle in Georgia), so pilots open it to see what was flown yesterday.
  https://www.xcontest.org/world/en/
- Social layer on each flight: description, photos, likes, comments, glider model. https://www.xcontest.org/world/en/faq/
- "Air Buddies": under the map and height profile of a flight, the three flights that flew most closely with it are listed,
  with a "show on map together" link (feature dates from 2011, found through the site archive).
  https://www.xcontest.org/2010/ (archive news; current wording not verified)
- Complaints found in the FAQ itself: a flight uploaded after 14 days is stored as private; a flight made private cannot be
  published again; GPX or KML converted to IGC has no valid signature and scores 0 points.
  https://www.xcontest.org/world/en/faq/

**Look and feel**
- Menu: LIVE (a count of pilots in the air, 56 at the time of reading), Daily score PG, Daily score HG/RW, "Daily Hot-Spots
  PG", rankings by class, "Club 100k+ & more", "PURE 100KM CLUB", Pilots, worldwide flight search, Airspace, XCTrack.
  https://www.xcontest.org/world/en/
- The flight page is a map with a height profile below it, then related flights, photos and comments. A 3D view was added in
  2015 through the Google Earth plug-in (current state of 3D not verified). https://www.xcontest.org/2015/world/fr
- What a beginner understands at once: one number per flight (points) and one per pilot (season total). Everything else is
  tables.

**Scoring and ranking rules (public)** https://www.xcontest.org/world/en/rules/
- Points per km: free flight 1.00; free triangle 1.20; FAI triangle (shortest leg at least 28% of the total) 1.40;
  closed free triangle (closing gap under 5%) 1.40; closed FAI triangle 1.60. The rule that gives most points is used.
- A triangle counts when the gap between start and finish is under 20% of the turn-point distance. Scored distance is the
  turn-point distance minus the gap.
- Season runs 1 October to 30 September. The best 6 flights count. National score uses the best 5 pilots of a country.
- Classes: PG Open, Serial (max EN D), Sport (max EN C), Standard (max EN B), Women, Tandem, plus HG and rigid classes.
- Tracklog: at least one fix per 60 seconds (5 to 15 seconds recommended), altitude required, at most two GPS gaps of under
  15 minutes each. Upload within 14 days.
- Airspace: the pilot is responsible; organisers do not handle airspace protests, but flights can be removed after a warning
  from air traffic control.
- National contests mirror these numbers (Australia 2025, USA). https://xcontest.org/australia/rules and
  https://xcontest.org/usa

**Live tracking**
- XContest Live shows all pilots currently tracked. https://www.xcontest.org/api.s/widget/live-map/all/
- Pilots join through XCTrack: live tracking with "friends on the map and messages", still described as part of the XCTrack
  beta in the FAQ. https://xctrack.org/Manual.html and https://www.xcontest.org/world/en/faq/

**Data access**
- No documented public developer API. A third-party listing states the same and sells a scraper instead.
  https://parse.bot/marketplace/a2d12269-f900-483e-8ffd-d3dc7f9962b9/xcontest-org-api
- The airspace tool is public at https://airspace.xcontest.org (reuse terms not verified).
- Practical route for Garud: write a valid signed IGC and let the pilot upload it, or hand it to XCTrack. Do not scrape.

**Price and platforms:** free; web plus XCTrack on Android. No premium tier mentioned in the FAQ.
**New in 2025-2026:** no feature changelog found on the site; the home page and footer already show "XContest 2027".
Not verified beyond that.

**Note on "skyways":** this is not an XContest feature. Skyways are the heat map of all flown tracks from thermal.kk7.ch,
see 4.2.

### 1.2 Burnair (burnair Map and burnair Go)

**Why pilots use it**
- One map for the Alps that puts site knowledge and weather together: launches and landings, thermal hotspots and lee
  areas, valley wind systems, cables, wildlife zones, live wind, webcams, thermal forecast, cross-country routes.
  https://apps.apple.com/us/app/burnair-map/id1495320175 and https://www.burnair.ch/abouebersicht/
- The DHV magazine calls its archive of past thermal forecasts (back to 2020) a useful tool for learning after the flight.
  https://www.dhv.de/media/jahre/2024/07_wetter/Wetterwissen/DHVmagazin_Artikel/Wettervorhersage/247_Die_Wetter-Nachhersage.pdf
- Complaints: the paid price level, and burnair Go needs a burnair Map account. No store reviews were visible (too few
  ratings on the US App Store). https://apps.apple.com/us/app/burnair-go/id1666354109

**Look and feel**
- burnair Map colours whole regions by day quality, and the colour is not thermals alone: it includes other weather
  parameters. Clicking a region opens the detailed forecast.
  https://www.dhv.de/media/jahre/2024/07_wetter/Wetterwissen/DHVmagazin_Artikel/Wettervorhersage/248_Thermikprognose_-_Raster_statt_Regionen.pdf
- burnair Go (the flight app): large readouts for altitude, speed, glide ratio and flight time; a track coloured by climb
  and sink; auto-zoom when circling; landing fields with the glide ratio needed; reachable area for a set glide ratio;
  cable warning that looks ahead with sound and voice; airspace cross-section; buddy list sorted by altitude; live thermal
  and kk7 thermal maps; offline areas. https://apps.apple.com/us/app/burnair-go/id1666354109

**Algorithms and data**
- Thermal forecast is based on Regtherm, the regional thermal model formerly shown free by Austro Control as Alptherm.
  Burnair and XC Therm are the two paid services that still use it, now for almost all of Europe. (DHV magazine 247 and 248,
  URLs above.)
- Launch-site forecasts use ICON-D2 (from a search summary of a DHV article; not verified in the text I could open).
- How hotspots and lee areas are derived is not published. The "Thermikkarte (kk7)" layer is the kk7 data.
  https://www.burnair.ch/abouebersicht/

**Price** https://www.burnair.ch/abouebersicht/
- Free: site info, live wind, today's launch forecast, airspace, live tracking, burnair Go.
- Basic CHF 59 per year: 5-day launch forecasts, weather forecasts, hike and fly, airspace "fingers", valley winds.
- Premium CHF 129 per year (or CHF 29 for 30 days, CHF 59 for 90 days): 5-day thermal forecasts, cross-country route
  planning, route weather, group live tracking. No automatic renewal.
- US App Store shows Basic USD 69.99 and Premium USD 149.99.

**New in 2024-2026**
- 2D wind forecasts at 1000 m and 2500 m (October 2024), XCTrack live tracking shown on the burnair Map (November 2024),
  direct IGC upload from Skytraxx into the burnair logbook (October 2024). https://www.burnair.ch/
- burnair Go jumped from 2.x to 3.0 on 1 December 2026 and reached 3.3.8 on 22 December 2026, a burst of releases.
  https://apps.apple.com/us/app/burnair-go/id1666354109

### 1.3 Briefly: other platforms

- **DHV-XC**: the German federation's flight portal. Hosts the German championship, club and regional rankings, and is used
  by many as a personal logbook. https://www.dhv.de/en/service/dhv-xc/
- **Leonardo** (used by paraglidingforum.com): free contest server; flights can be pulled back as extended KML for Google
  Earth. https://flybubble.com/blogs/blog/xc-secrets-learning-from-tracklogs
- **SeeYou**: praised for loading several tracklogs side by side with airspace and statistics (same Flybubble article).
- **SportsTrackLive**: live tracking and per-track statistics such as flight time and thermal "core" data.
  https://www.sportstracklive.com/ (3D replay not verified)
- **PureTrack**: one map that merges 27 tracking sources (OGN, FLARM, ADS-B, SPOT, inReach, phone apps). Free to use with
  an upgrade plan; the iOS tracker app is USD 3.99. https://xcmag.com/fly-better/safety/qa-puretrack-101-with-tim-bromhead/
  (6 December 2024) and https://apps.apple.com/us/app/puretrack-gps-tracker/id6443511612
- **flyXC**: open source (MIT) web app to plan, view and live-track flights; merges inReach, SPOT, Skylines, FlyMe,
  Flymaster, OGN and Zoleo; also ships a Windy plugin with paraglider soundings. https://github.com/vicb/flyXC
- **Ayvri (formerly Doarama)**: the 3D replay many pilots used as a "virtual flying site", built on CesiumJS.
  https://cesium.com/blog/2018/09/14/ayvri/ . Its shutdown date is not verified.
- **3D replay today**: WeGlide sells a 3D flight view as a premium feature (gliding).
  https://docs.weglide.org/premium/3d_flight_view.html . Browser tools such as Para Replay draw IGC or GPX over MapLibre
  terrain and keep data on the device. https://para-replay.pages.dev/en
- **XCGlobe**: nothing current found. Not verified.

---

## 2. Soaring forecasts

### 2.1 XC Therm

- **What it is**: thermal forecasts for paragliders, hang gliders and gliders for more than 1,000 regions in Europe, 5 days
  ahead. https://www.xctherm.com/en/welcome
- **Key screen**: a map where each region is coloured by potential flight distance (PFD), computed from wind, climb
  values, aircraft type and pilot skill that the user can set. Click a region for charts and text in 30-minute steps:
  average climb rate, cumulus, low/mid/high cloud, wind at flight level, warnings for thunderstorm and rain.
  https://www.xctherm.com/en/welcome
- **Why loved**: it kept the old Alptherm idea (one colour per region, then climb strength by height through the day) that
  pilots missed when Austro Control moved to a grid. The DHV article says that height profile can decide "hop or top" for a
  paraglider. (DHV magazine 248, URL above.)
- **Extras**: wind maps at 14 heights; wave, convergence, ridge lift and lee maps for the Alps and UK; archive of forecasts
  back to December 2012; "TopTask" route planner with flight simulation (Expert plan). https://www.xctherm.com/en/welcome
- **Models**: Regtherm for thermals; ICON-EU and ICON-D2 maps free without a subscription; ICON-CH1, ICON-CH2 and UKV for
  subscribers. Data from DWD, MeteoSwiss, UK Met Office. https://www.xctherm.com/en/welcome
- **Price**: plans Regio (5 regions), Pro (30 regions), Unlimited (all), Expert (all plus TopTask), monthly or yearly.
  Amounts are not in the page text I could read. Not verified. https://www.xctherm.com/en/subscriptions
- **New in 2026**: full expansion to the UK with free access until 30 June 2026 (email of 14 March 2026).
  https://groups.google.com/g/ahpc/c/ngTlJK1SxsQ

### 2.2 Meteo-Parapente

- **Why loved**: it is cheap, honest and built by pilots. EUR 36 per year, no automatic renewal, price unchanged for almost
  10 years. https://portal.meteo-parapente.com/support/subscription and https://portal.meteo-parapente.com/about/model/
- **Key screen**: click a point on the map and a "windgram" opens: time across, height up (to 4,000 m by default), wind
  arrows coloured green to purple by strength, yellow shading where the air is unstable (where thermals work), cloud bands
  on top. A second tab shows the sounding with height in metres instead of pressure, and colours for absolute instability,
  conditional instability and stable air. https://portal.meteo-parapente.com/help/user-manual/
- **Map layers**: wind at ground and at heights in 250 m steps with a side scroller; thermal velocity in m/s; "shearing"
  (ratio of thermal to wind, higher means smoother lift); boundary layer thickness and ceiling; rain; cloud by level;
  temperature. Ground wind colours: green under about 20 km/h, yellow to orange 20 to 40, red above 40. (Same manual.)
- **Beginner read**: the windgram is the best single picture in the field. Green arrows plus yellow shading means flyable
  and thermic; red arrows at launch height means stay down.
- **Model**: own model "HREM", 2.5 km over an area from Portugal to Poland and Sicily to the British Isles, 7.5 km outside,
  up to 5 days at the same resolution. https://portal.meteo-parapente.com/about/model/
- **Free part**: what is free without paying is not stated on the pages read. Not verified.
- **New**: the 5-day range is labelled "new" on the model page (page copyright 2025).

### 2.3 SkySight

- **What it is**: soaring forecasts from its own high-resolution model. Route forecasts and route planning, thermal, wind,
  storm, wave and convergence maps, wave cross-sections, Skew-T, point forecasts. https://skysight.io/
- **Why loved**: glider pilots treat it as the benchmark; on the Windy forum pilots call Windy's thermal layer "nothing
  compared to skysight". https://community.windy.com/topic/16458/windy-com-introduces-soaring-forecast/34
- **Price and platforms**: USD 89 per year, 7-day free trial, web only (no app), regions: most of Europe, USA, Canada,
  Australia, New Zealand, Japan, Argentina, Brazil. Integrates with LXNAV LX9000. https://skysight.io/
- **New in 2026**: a 100 m wind and ridge forecast left beta on 9 September 2026 and is in all regions.
  https://skysight.io/
- **For paragliders**: Cross Country ran a 75-minute masterclass with founder Matthew Scutter on XC forecasting, Skew-T and
  finding convergence (6 September 2022, paywalled).
  https://xcmag.com/fly-better/masterclasses/masterclass-paragliding-xc-forecasting-secrets-with-matthew-scutter
- **Data access**: no public API found. Not verified.

### 2.4 TopMeteo

- Yearly packages: Basic EUR 67.90 (one region, 2-hour steps), Comfort EUR 79.90 (one region, 1-hour steps), Premium
  EUR 139.90 (all regions, 6 days). Short passes: 3 days EUR 7.90, 14 days EUR 24.90. 7-day free trial that ends by itself.
  Has a "Delta & Paraglider" product line. Satellite and radar every 15 minutes.
  https://topmeteo.eu/en/topmeteo-home/prices-and-packages/
- Idea worth noting: short passes for a flying holiday. Potential flight distance maps are its known core, but that is not
  stated on the price page. Not verified.

### 2.5 Windy (Thermals layer)

- A "Thermals" layer in the Clouds group: colour shows thermal height above sea level, with small icons for cumulus size,
  overcast and lightning. Available for ECMWF, GFS, ICON, ICON-EU and NAM. Free during the beta, planned for subscribers
  after. Method not published. https://community.windy.com/topic/16458/windy-com-introduces-soaring-forecast
- Non-premium users get 3-hour steps, premium 1-hour steps.
  https://community.windy.com/topic/16458/windy-com-introduces-soaring-forecast/45
- Complaints: thermal height sometimes below cloud base or above cloud tops; thermals forecast too early in the day.
  https://community.windy.com/topic/16458/windy-com-introduces-soaring-forecast/43
- Users asked for a climb rate and a "soaring condition rating". That request is the gap Garud can fill.
- DHV recommends Windy's point meteogram as the easy place to read temperature and dew point for the cloud base rule.
  https://www.dhv.de/media/jahre/2025/07_wetter/Wetterwissen/DHVmagazin_Artikel/525_Basish%C3%B6he_auf_die_Schnelle.pdf

### 2.6 Paraglidable

- **What it shows**: two probabilities per day and place: "Can I fly?" and "Can I do XC?" (chance of a flight of 60 points
  or more), plus a wind factor and a humidity factor that say why. https://paraglidable.com/
- **Beginner read**: the simplest of all. One percent, one colour on the map.
- **Algorithm (open)**: a neural network trained on about 10 years of weather and flights reported on XContest, DHV-XC and
  Paragliding Forum (the site says about 2,000,000 flights). https://paraglidable.com/
  Details from the code: input is NOAA GFS at 06, 12 and 18 h on 1 degree cells, with wind, humidity, temperature, vertical
  velocity and more at 1000 to 200 hPa. The label is "was at least one flight reported from this cell that day". A
  "population block" corrects for how many pilots live near a cell and for weekday. A second model predicts per launch and
  learns each site's wind directions. Wind and humidity sub-scores are trained on those inputs alone.
  https://raw.githubusercontent.com/AntoineMeler/Paraglidable/master/neural_network/README.md
- **Licence and API**: code is GPL-3.0 (144 stars). https://github.com/AntoineMeler/Paraglidable . Free API in JSON or XML,
  key by email, 10 spots per key. https://paraglidable.com/ . Funded by donations.
- **Limits**: trained around the Alps; coarse GFS input; "no flight reported" does not prove "not flyable".

### 2.7 Meteoblue (thermal forecast, airgram)

- A free, ad-funded meteogram for paragliding, worldwide, 3 days hourly. Shows: temperature and dew point at 2 m, wind at
  10 m and 80 m, a thermal index at 700/800/850/900 hPa (more negative is stronger; -8 to -10 is very good), maximum dry
  thermal height, updraft velocity estimate, lifted index, CAPE, a time and height panel with lapse rate, humidity,
  convective cloud (asterisks mark the best thermal hours), cloud base as a thick black line and boundary layer top as a
  thick white line, and wind shear. https://content.meteoblue.com/en/private-customers/website-help/aviation/thermal-forecast/
- Useful rule stated there: wind shear of about 2 km/h per 100 m already makes thermals hard to use.
- Beginner read: poor. It is dense and times are UTC. Paragliding Map embeds meteoblue thermal data inside a simpler app.

### 2.8 Soaringmeteo

- Free, no adverts, donation funded. Two products: soarGFS (7 days, 25 km, Europe, Americas, South Africa, Himalaya,
  Australia) and soarWRF (up to 4 days, 2 km or 6 km, Alps). Map shows where and when it is best from thermal speed and
  wind; meteograms and soundings per point. https://soaringmeteo.org/
- Updates: GFS about 07:00 and 19:00; WRF same-day run about 04:00 (CEST). 6 km domain enlarged on 1 June 2025.
- Code is open source, GPL-3.0-or-later. https://github.com/soaringmeteo/soaringmeteo . Site content is CC BY-NC 4.0.
  Reuse of its forecast files by another app is not described. Not verified.

### 2.9 RASP and BLIPMAPs

- RASP (Regional Atmospheric Soaring Prediction) runs the WRF model from GFS starting data and turns it into maps and
  soundings. BLIPMAP means Boundary Layer Information Prediction Map. Core numbers: thermal updraft velocity W* (average
  dry thermal strength near mid boundary layer; subtract your sink rate), boundary layer depth, height of critical
  updraft. https://www.ougc.org/s/RASP_Demystified_Feb2016.pdf and https://soaringmeteo.org/blipmap.pdf
- Loved because it is free and run by volunteers per country. Hard for beginners: many parameter names.
- UK RASP "star rating" for the day: known to UK pilots but not found in a source today. Not verified.

### 2.10 Austro Control thermal forecast (free with registration)

- Replaced Alptherm in April 2024. ICON-EU on a 6 km grid. Five maps: hourly potential flight distance (km per hour, for a
  glider), mean climb (m/s, glider sink of 0.8 m/s already removed), thermal height above sea level, thermal height above
  ground, and potential flight distance for the whole day (0 to 900 km). (DHV magazine 248, URL above.)
- The DHV's reading rules, useful as thresholds for Garud:
  - Day total PFD: 0 to 200 hardly, 200 to 400 weak, 400 to 600 moderate, 600 to 800 good, above 800 very good. From 400
    a paraglider day is already usable.
  - First colour on the hourly map means thermals reach at least 800 m above ground.
  - Mean climb 1 m/s is usable, 2 m/s is good.
  - Thermal height above ground: 1,000 m is ok, 1,500 m is good for XC.

---

## 3. Fly-or-not apps

- **Paragliding Map** (Craig Payne): 15,000 launches, 7,500 landings, 30,000 weather stations, 39,000 webcams; a "time
  travel" slider; NOTAM warnings for your launch; evening-before push alerts for flyable launches (version 11.10, 5 June
  2026); thermal forecasts for climb in m/s, cloud base, winds aloft and inversions (version 11.11, 13 December 2026);
  valley winds for the Alps (May 2025). Free with adverts; Pro USD 9.99 per month or USD 95.99 per year; lifetime
  USD 449.99. Rated 4.1 from 50 on the US store. Complaint: too much is locked in the trial.
  https://apps.apple.com/us/app/paragliding-map/id449161459
- **OutDare** (new, first release 13 May 2026): green, yellow or red for each site for today and 7 days, judged against
  the site's wind directions AND the pilot's own limits (wind range, gust tolerance, minimum flying time). Each verdict
  names the one factor holding it back and whose limit it is. Alerts when a saved site turns flyable. Free, tips only,
  "nothing is locked". Uses regional models, OpenWindMap, METAR, MeteoSwiss, Holfuy, OGN. https://apps.apple.com/app/id6768607246
- **ParaSpots / ParaExplore** (new, 7 December 2026): a traffic light per site and hour across 16,000 sites. Red must have
  a stated reason (tailwind, too much wind, thunderstorm, fog). Shows "model agreement". Uses Open-Meteo and picks the best
  regional model (ICON-D2, AROME, KNMI, UKV). Pro USD 7.90 per month or USD 49.90 per year.
  https://apps.apple.com/app/id6839375126
- **Cloudbase Project** (free, iPhone, USA): per-site hourly forecast with winds aloft, thermal strength and top of lift, a
  "Flying Potential" summary, Skew-T, station map, cameras. https://apps.apple.com/us/app/cloudbase-project/id6748700443
- **Fly Decision** (Android): takeoff and XC scores for Spain, Portugal, Pyrenees, Morocco and the Alps, with links out to
  Windy, Meteo-Parapente and meteoblue per takeoff. https://play.google.com/store/apps/details?id=com.flydecision
  (scoring method not verified)
- **Spotair, "Flyable", Windy.app paragliding profile**: no usable source found today. Not verified.

---

## 4. Data a free app can use

### 4.1 Open-Meteo (forecast)

- **Licence**: data under CC BY 4.0. Credit "Weather data by Open-Meteo.com" with a link wherever the data is shown.
  Server code is AGPLv3. https://open-meteo.com/en/licence
- **Free tier**: "for non-commercial use". Limits 600 calls per minute, 5,000 per hour, 10,000 per day, 300,000 per
  month. A request with more than 10 variables or more than 2 weeks counts as more than one call. "Non-commercial" is not
  defined further; a paid plan grants a commercial licence. https://open-meteo.com/en/pricing
  Garud is free with no adverts, which fits; this should be re-checked if Garud ever earns money.
- **Models and refresh**: ICON-D2 2.1 km, every 3 hours, 48 hours ahead; ICON-D2 RUC every hour, 27 hours; ICON-EU 6.5 km,
  5 days; ICON global 13 km, 7.5 days. https://open-meteo.com/en/docs/dwd-api . Also AROME and ARPEGE (4 days), ECMWF IFS
  (15 days), GFS 13 km and HRRR 3 km, UKMO, MeteoSwiss ICON-CH, GeoSphere, KNMI, DMI and more.
  https://open-meteo.com/en/docs
- **Soaring-relevant variables**
  - Surface: temperature and dew point at 2 m, wind at 10/80/120/180 m, gusts at 10 m, cloud cover low/mid/high,
    precipitation, weather code, shortwave and direct radiation, sunshine duration, freezing level, soil moisture.
    https://open-meteo.com/en/docs
  - Convection: `cape` on most models; `lifted_index`, `convective_inhibition` and `boundary_layer_height` listed for GFS.
    https://open-meteo.com/en/docs/gfs-api . ECMWF IFS 9 km also provides boundary layer height.
    https://open-meteo.com/en/docs/ecmwf-api
  - ICON-D2 only: `updraft` (maximum updraft between ground and 10 km, m/s) and `lightning_potential`.
    https://open-meteo.com/en/docs/dwd-api
  - Pressure levels 1000 to 30 hPa (1000, 975, 950, 925, 900, 850, 800, 700, 600, 500 and up): temperature, humidity, dew
    point, cloud cover, wind speed and direction, geopotential height. This is enough to draw wind by height and a simple
    sounding. https://open-meteo.com/en/docs
- **Own test, 1 January 2027, one point in the Alps**: `models=ecmwf_ifs` returned `boundary_layer_height` (595 m) and
  `convective_inhibition`; `lifted_index` and pressure-level fields came back empty for that model.
  `models=meteofrance_arome_france_hd` returned `cape` and gusts only. So boundary layer height is NOT available from every
  model: ask for it from GFS or ECMWF and take wind and temperature by height from ICON or AROME.
  The same test hit "Daily API request limit exceeded" on most calls from this shared server address. On phones each user
  has their own address, but the app must cache and keep calls few.

### 4.2 thermal.kk7.ch (thermal maps, hotspots, skyways)

- Built from 3.9 million flights, 1990 to 2026, fetched from XContest, DHV-XC, Syride, Leonardo, FFVL, XC League UK
  (usually only flights over 10 km). Thermal map = chance of a thermal trigger per 100 m square (needs about 20 flights per
  square, wind drift corrected linearly). Hotspots = centres of high probability. 3D thermals = share of pilots circling in
  each 100 m cube, climbs of 1 m/s or more counted fully. Weak in flatlands; overrates popular launches. Last update 29
  October 2026. https://thermal.kk7.ch/
- Layers by month and time of day exist (for example `thermals_jul_07`), plus `skyways_all_all`.
- **Licence**: CC BY-NC-SA 4.0. No paid apps, no apps with paid features or adverts without a separate agreement. Rules:
  add `?src=<host>`, identify the app in the User-Agent, fetch tiles only for the visible area, no bulk pre-fetch, at most
  10 requests per second, caching allowed (30 days). Credit "thermal.kk7.ch" with a link to the licence.
- Hotspot files for download in GPX, CUP, WPT and CSV.

### 4.3 Live wind stations

- **winds.mobi**: open API that merges many networks into one format. A live call to
  `https://winds.mobi/api/2.3/stations/?near-lat=..&near-lon=..` returned stations from slf.ch and holfuy.com with last
  wind average, maximum, direction and a green status (tested 1 January 2027). The provider code is AGPL-3.0.
  https://github.com/winds-mobi/winds-mobi-providers . A data licence for the merged feed was not found. Not verified;
  ask before relying on it.
- **Pioupiou / OpenWindMap**: Community Licence, free, no registration, commercial use allowed. Must show "Wind data (c)
  contributors of the OpenWindMap wind network" with a link to https://openwindmap.org . Condition: if Pioupiou data is
  mixed with other sensors, those must be open data too, else an Extended Licence is needed.
  https://developers.pioupiou.fr/data-licensing/
- **Holfuy**: API needs a password (key) and acceptance of Holfuy terms; rate limited. https://api.holfuy.com/live/ .
  Price and who gets a key: not verified.
- **FFVL balises**: about 200 stations, updated every 5 minutes, 72 hours of history, offered by API as open data; the
  data.gouv.fr record says "licence not specified".
  https://www.data.gouv.fr/datasets/reseau-de-balises-et-donnees-meteo-de-la-ffvl . Key process not verified (the FFVL
  open data page refused the request today).

### 4.4 Other

- **Paraglidable API**: free, 10 spots per key (see 2.6). Good as a second opinion next to Garud's own verdict.
- **Soaringmeteo and Paraglidable code**: both GPL-3.0. Ideas and formulas can be learned from; copying code would bind
  Garud to GPL.
- **XContest, XC Therm, SkySight, Meteo-Parapente, Burnair, TopMeteo**: no public API found. Link out to them instead.
- **OGN** for live gliders is used by OutDare and PureTrack (see 1.3 and 3).

---

## 5. A forecast a new pilot can read

**What the best services show a beginner**
- One answer first. Paraglidable: a percent. OutDare and ParaSpots: green, yellow, red.
- The reason next. OutDare names the single limiting factor and whose limit it is. ParaSpots refuses to show red without
  a reason. Paraglidable splits into a wind score and a humidity score.
- Then the day as a strip of hours, so the pilot sees when it turns on and off (Austro Control hourly PFD, ParaSpots
  hourly light).
- Wind by height as colours, not numbers (Meteo-Parapente windgram: green, yellow, red, purple).
- A confidence hint when models disagree (ParaSpots "model agreement").

**One screen Garud could build from free data (Open-Meteo plus stations)**

1. **Verdict line**: "Good from 12 to 16" in green, yellow or red, judged against the pilot's own limits that Garud
   already stores, with the one thing holding it back ("gusts 32 km/h, your limit 25").
2. **Hour strip** (08 to 20 local): one coloured cell per hour. Red needs a stated reason.
3. **Six plain numbers**, each with a colour:
   - Wind at launch and gusts (10 m wind and gusts; ICON-D2 or AROME where available).
   - Wind by height: four rows (launch, +500 m, +1000 m, +2000 m) from pressure-level winds, coloured like the
     Meteo-Parapente scale (under 20 green, 20 to 40 amber, over 40 red; Garud should scale this to the pilot's limits).
   - Cloud base: (temperature minus dew point) x 120 m above ground, the DHV rule. A spread of 8 C or more marks an XC
     day. Source: DHV magazine 252, URL in 2.5.
   - Top of lift: `boundary_layer_height` from GFS or ECMWF, shown above ground. 1,000 m ok, 1,500 m good (DHV).
   - Thermal strength: a three-step word (weak, moderate, strong) from top of lift and sunshine, checked against the ICON-D2
     `updraft` value where available. Show an estimated climb only as a range, with 1 m/s usable and 2 m/s good (DHV).
     This estimate is Garud's own and must be tuned against the owner's flight library before it is trusted.
   - Overdevelopment risk: low, medium, high from CAPE, lifted index, `lightning_potential` and rain in the afternoon
     hours. High turns the verdict red with the reason "storm risk from 15:00".
4. **Shear warning** when wind changes by more than about 2 km/h per 100 m between launch and top of lift (meteoblue
   rule), in words: "thermals may be broken".
5. **Day rating** of one to five, in the Alptherm words: hardly, weak, moderate, good, very good.
6. **Trust line**: "2 of 3 models agree" (ICON, ECMWF, GFS) and the live reading from the nearest station with its age.
7. **Credits line**: Open-Meteo, station network, kk7 where shown.

Keep the sounding and full windgram one tap away for pilots who want them. Times always local, never UTC.

---

## 6. Ideas for Garud (24)

Size: small = days, medium = a week or two, large = needs a server, a community or much data.

| # | Idea | Who does it best | What the pilot gets | Data source | Size |
|---|---|---|---|---|---|
| 1 | Verdict that names the one limiting factor and whose limit it is | OutDare | Trust in the green or red; learns own limits | Open-Meteo plus Garud's stored limits | small |
| 2 | Hour strip of traffic lights; red must state a reason | ParaSpots | Sees the flyable window at a glance | Open-Meteo hourly | small |
| 3 | Cloud base from spread x 120 m, with "XC day from 8 C" | DHV rule, Windy meteogram | One number for how high the day goes | Open-Meteo temperature and dew point | small |
| 4 | Top of lift above ground, with ok and good marks at 1,000 and 1,500 m | Austro Control | Knows the working height | Open-Meteo GFS or ECMWF boundary layer height | small |
| 5 | Wind by height as coloured rows | Meteo-Parapente windgram | Sees strong wind aloft before launching | Open-Meteo pressure levels | small |
| 6 | Overdevelopment risk as low, medium, high with a start time | Meteoblue, Windy icons | Knows when to be on the ground | CAPE, lifted index, lightning potential, rain | small |
| 7 | Day rating in five words (hardly to very good) | Alptherm, XC Therm | One word for the day | Derived from 3, 4, 6 and wind | small |
| 8 | Model agreement line | ParaSpots | Knows how far to trust the forecast | Open-Meteo, 2 or 3 models | small |
| 9 | Evening-before alert when a saved site is flyable within the pilot's limits | Paragliding Map, OutDare | Plans tomorrow without opening the app | Open-Meteo; Garud already has a saved-site alert | small |
| 10 | Full windgram (time by height, wind colours, unstable layer shaded) | Meteo-Parapente | The best expert view, one tap from the summary | Open-Meteo pressure levels | medium |
| 11 | Simple sounding in metres, with unstable, conditional and stable bands coloured | Meteo-Parapente | Learns to read the air without hPa | Open-Meteo pressure levels | medium |
| 12 | Potential flight distance for the day, tuned to the pilot's glider class and skill | XC Therm, Austro Control | "About 40 km possible today" | Open-Meteo plus own model, tuned on the flight library | medium |
| 13 | Shear warning in words | Meteoblue | Expects broken thermals | Open-Meteo wind by height | small |
| 14 | kk7 thermal map by month and hour, not one fixed layer | kk7, burnair Go | Hotspots that fit today's sun | kk7 tiles (CC BY-NC-SA, Garud already uses kk7) | small |
| 15 | Nearest live station with age of reading on the verdict screen | Burnair, Paragliding Map | Forecast checked against now | winds.mobi, Pioupiou, FFVL (terms to confirm) | medium |
| 16 | After the flight: forecast versus what was flown (climbs, top of lift, wind) | Burnair and XC Therm archives | Learns how far to trust each number | Open-Meteo past data plus Garud logbook | medium |
| 17 | XContest points and flight type shown live and in debrief, using the exact rules | XContest, XCTrack | Knows the score before uploading | Rules page; Garud has an exact XC score | done or small |
| 18 | "Flew with" list: flights that shared your thermals | XContest Air Buddies | Social reason to open the debrief | Garud cloud sync or OGN | large |
| 19 | Track coloured by climb and sink, auto-zoom when circling | burnair Go | Reads the flight and the thermal at once | On device | small |
| 20 | Reachable landing fields with the glide ratio needed | burnair Go | Calm decisions low down | Site database plus terrain | medium |
| 21 | Paraglidable percent as a second opinion next to Garud's verdict | Paraglidable | Two independent answers | Paraglidable API (10 spots per key) | small |
| 22 | Own learned flyability per site from reported flights | Paraglidable | Verdict that knows each site's habits | Needs years of flights and weather | large |
| 23 | Short "why" lesson behind each number (tap for two lines) | burnair Academy, DHV articles | A new pilot learns meteo while checking | Own text | small |
| 24 | Cable and wildlife-zone warnings looking ahead, with voice | burnair Go | Safety in unknown valleys | Open cable and zone data per country | large |

---

## 7. Surprises and gaps

- Two new apps launched in 2026 with exactly Garud's "should I fly against my own limits" idea: OutDare (May 2026, free,
  names the limiting factor) and ParaSpots / ParaExplore (December 2026, built on Open-Meteo). The idea is no longer
  unique; the quality of the reason and of the thermal numbers is where Garud can still lead.
- Paragliding Map added evening-before alerts (June 2026) and thermal forecasts (December 2026). burnair Go went to
  version 3 in December 2026. The field moved fast in the last six months.
- Boundary layer height is not in every Open-Meteo model. It came from ECMWF IFS in a live test and is documented for GFS,
  but not for ICON-D2 or AROME. Garud must mix models.
- The free Open-Meteo tier is "non-commercial" without a definition. Fine for a free app today; a risk if Garud ever
  charges.
- kk7 is strictly non-commercial and share-alike; any paid feature in Garud would need an agreement with its author.
- The cheapest loved service (Meteo-Parapente, EUR 36 a year) wins on one picture, the windgram. Nobody offers that picture
  free inside a flight app.
- Pilots on the Windy forum asked for a climb rate and a day rating and did not get them.
- Not verified today: XC Therm prices; Meteo-Parapente free tier; Ayvri shutdown date; XCGlobe; Spotair; "Flyable";
  Windy.app paragliding profile; SportsTrackLive 3D; Holfuy and FFVL key terms; winds.mobi data licence; the UK RASP star
  rating; whether XContest checks airspace automatically on upload; Reddit r/freeflight and paraglidingforum.com opinion
  threads (search returned none, so user sentiment here rests on store reviews, the Windy forum and DHV magazine).
