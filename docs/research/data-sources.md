# Data-source options for steps 6, 7 and 12

Chat 29, 1 January 2027. A web look of about half an hour, not a full study: each "to check" is something I
could not confirm from the source itself. Nothing is built. The owner picks; then the step can be built.

## Step 6: cables and power lines

| Option | What it has | Terms | Verdict |
|---|---|---|---|
| **OpenStreetMap** (`power=line`, `aerialway=*`, through the Overpass service) | Worldwide. Good for high-voltage lines, ski lifts and cable cars. Thin for hay cables and farm ropeways | ODbL: free, credit "© OpenStreetMap contributors". The public Overpass servers are for fair use: small requests, saved on the phone | **Recommended start.** One source for every country, the same way the airspace is saved per area |
| **Switzerland, FOCA obstacle data** (opendata.swiss, data.geo.admin.ch) | Official: every cable 25 m or more above ground, with heights | "Open use, must provide the source" | Good addition for the Alps. A second format to read (AIXM or CSV) |
| **Norway, NRL** (Kartverket) | Official register of air obstacles | **Restricted**: reserved for aviation actors, access granted through Altinn | Only if you apply as an aviation actor (the ENK could ask). To check: whether an app may pass it on |
| **FLARM obstacle databases** | Alps and several countries, maintained | Sold per device, for FLARM hardware | Not usable |
| France, Austria, Italy official registers | To check | To check | Later, per country |

What no source has: low cables that nobody has to report (Rega says these are in no database). Garud must say so
on the screen: "Cables known to the map. Many low cables are on no map."

**My suggestion:** OpenStreetMap for everywhere, downloaded with the airspace for the same 60 km, drawn on the map
and checked against the glide path ahead below about 300 m above ground. Swiss official data on top later.
Cost: one build. No permission needed, only the credit line.

## Step 7: the air around you

### Live wind stations

| Option | What it has | Terms | Verdict |
|---|---|---|---|
| **Holfuy** | Many paragliding sites in Europe | API free for non-commercial use with a key; at most 5 stations a call; commercial use needs their agreement. Station owners can switch their station off | Ask them: Garud is free, but an app is arguably not "non-commercial". One email |
| **Pioupiou / OpenWindMap** | Community stations, strong in France | Described as open data on their developer site; licence not confirmed (to check) | Likely usable with credit. Confirm the licence |
| **winds.mobi** | Joins Holfuy, Pioupiou, MeteoSwiss, FFVL and many more in one API | The code is open (AGPL). Terms for using their API from another app: not found (to check). Each source keeps its own terms | The best single door if they agree. One email |
| **FFVL balises** | French federation beacons | Needs a key from the FFVL | Through winds.mobi, or ask the FFVL |
| Windfinder, Windy stations | Large networks | Paid, or their own terms | Not now |

**My suggestion:** write to winds.mobi first (one source covers most), Holfuy second. I can draft both emails
as you. Until an answer comes, nothing to build.

### Rain radar

| Option | What it has | Terms | Verdict |
|---|---|---|---|
| **RainViewer** | World radar as map tiles, the past two hours | Free for personal, educational and small community use, credit required. Since January 2026: zoom 7 at most and about 100 requests a minute for each user; no forecast | Fits a free app at launch-site scale (zoom 7 is coarse: about 1 km a dot). Ask them before a public release |
| **MET Norway** (api.met.no) | Radar for Norway and the Nordic area | Free with credit (to check the exact product and licence) | Good for home flying only |
| **DWD, MeteoSwiss and other national services** | One country each, fine detail | Mostly open with credit | Later, per country |

**My suggestion:** RainViewer as a map layer like the hotspots, with its credit, and an email to them as for kk7.

### A larger saved map area

No source question: the map tiles are OpenTopoMap, whose fair-use rule limits bulk downloads. A larger saved area
means either keeping to a careful limit (a few hundred tiles a go) or hosting tiles ourselves later. To decide when
the step is built.

## Step 12: sites everywhere

| Option | What it has | Terms | Verdict |
|---|---|---|---|
| **Paragliding Earth** | About 15,000 sites worldwide, take-offs and landings, wind directions; an API by place, box or country | Creative Commons Attribution-ShareAlike 3.0: free with credit, and what is built from it is shared alike. Full downloads may need asking; new sign-ups were closed at one point (to check) | **Recommended base.** Write to them for a full copy and to say hello |
| **FFVL** (data.gouv.fr, data.ffvl.fr) | About 2,000 official French sites | On data.gouv.fr the licence reads "not specified"; in 2012 the FFVL released sites under ODbL (to check which holds) | Good for France after one question to the FFVL |
| **DHV Geländedatenbank** | Germany and the Alps, well kept | No download or API found; their own data | Only with the DHV's agreement |
| **OpenStreetMap** (`sport=free_flying`) | Patchy, some countries good | ODbL | A filler |
| **Paragliding Map, Burnair, where2fly** | Apps that combine DHV, FFVL, Paragliding Earth | Their own | Not a source |
| **The owner's own 367 flights** | Take-offs he has used | His | Already in the passport |

"Share alike" matters: if Garud mixes Paragliding Earth sites with the Atlas site guide in one list, keep them as
two marked sources so the Atlas guide's own texts stay yours.

**My suggestion:** Paragliding Earth as the wide base (name, take-off, landing, wind), the Atlas guide on top
where it exists. "Flyable for you" and the alert for a saved site then work for any site, with the weather
Garud already has.

## What I need from you

1. Step 6: yes or no to OpenStreetMap as the start (no permission needed).
2. Step 7: may I draft the emails to winds.mobi, Holfuy and RainViewer for you to send?
3. Step 12: may I draft the email to Paragliding Earth?

## Sources

- FOCA air navigation obstacles: https://www.bazl.admin.ch/en/air-navigation-obstacles and
  https://opendata.swiss/en/dataset/luftfahrthindernisdaten-schweiz
- Rega on unreported cables: https://rega.ch/en/about-us/contact/translate-to-english-meldung-luftfahrthindernisse
- NRL, Norway: https://data.norge.no/en/datasets/245f1049-e8e9-3acb-9b0e-3e963979daff/nasjonalt-register-over-luftfartshindre
- FLARM obstacle databases: https://www.flarm.com/en/blog/obstacle-databases-published-for-2026
- Holfuy API: https://api.holfuy.com
- winds.mobi providers (code): https://github.com/winds-mobi/winds-mobi-providers
- OpenWindMap app (code): https://github.com/OpenWindMap/app
- RainViewer API and the 2026 change: https://www.rainviewer.com/api.html and https://rainviewer.com/api/transition-faq.html
- Paragliding Earth API: https://www.paragliding.earth/api/
- FFVL sites: https://www.data.gouv.fr/datasets/la-liste-des-sites-de-pratique-de-vol-libre
- DHV flying sites: https://dhv.de/en/sites-nature/flying-sites-data-base
