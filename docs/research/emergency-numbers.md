# Emergency numbers by country: where each was read

Read on 1 January 2027 for the Emergency page (step 24). The table in the app is
`app/src/main/java/com/paraglidingatlas/garud/data/EmergencyNumbers.kt`. Only a number read on an official page is in
the app. Check the list again once a year, and before a store release.

"UK" is the UK government's travel advice (`https://www.gov.uk/foreign-travel-advice/<country>/getting-help`), "CA" the
Canadian government's (`https://travel.gc.ca/destinations/<country>`). Where the country's own pages could not be
reached from the build box, the number rests on those and is weaker for it.

| Country | In the app | Read on |
|---|---|---|
| Norway | 112, 113 ambulance, 110 fire | politiet.no, hovedredningssentralen.no, helsenorge.no; 110 from UK |
| Sweden | 112 (mountain rescue through it) | polisen.se (Fjällräddningen), UK |
| Switzerland | 112, 1414 Rega, 144, +41 333 333 333 Rega from a foreign SIM, 117, 118 | ch.ch, rega.ch, ocvs.ch, bakom.admin.ch |
| Austria | 112, 140 mountain rescue, 144, 122, 133 | oesterreich.gv.at, bergrettung.at |
| Italy | 112, 118, 115 | 112.gov.it (112 not yet in Campania and Veneto), UK |
| France | 112, 15, 18, 17 | service-public.gouv.fr |
| Germany | 112, 110 | bundesnetzagentur.de, bergwacht-bayern.de |
| Spain | 112, 062 Guardia Civil | UK, EU "Your Europe"; 062 from the Guardia Civil mountain-rescue leaflet |
| Portugal | 112 | UK, European Commission |
| Slovenia | 112, 113 police | grzs.si, policija.si, UK |
| Croatia | 112, 194, 193, 192 | civilna-zastita.gov.hr, hgss.hr |
| Greece | 112, 166, 199, 100 | UK; European Commission civil-protection page (2021); fireservice.gr |
| North Macedonia | 194 ambulance, 192, 193 | UK, CA (112 not confirmed there) |
| Bulgaria | 112, 1470 and +359 2 963 2000 mountain rescue | redcross.bg (Mountain Rescue Service), UK |
| Czechia | 112, 1210 mountain rescue, 155, 150, 158 | horskasluzba.cz, hzscr.cz, zzshmp.cz, policie.cz, UK |
| Slovakia | 112, 153 mountain rescue (new in Dec 2026), 18 300 (older), 155, 150, 158 | hzs.sk, UK; 112 from the EU page only |
| Poland | 112, 985 and +48 601 100 300 mountain rescue, 999, 998 | gopr.pl, topr.pl, UK |
| United Kingdom | 999, 112 (ask for police, then mountain rescue) | gov.uk, mountain.rescue.org.uk |
| Turkey | 112 | 112.gov.tr, UK, CA |
| India | 112, 102, 101, 100 | UK, CA |
| Nepal | 102 ambulance, 100, 101, 1144 tourist police | UK, CA |
| Pakistan | 1122, 15 police | rescue.gov.pk (Punjab), UK, CA |
| Kenya | 999, 112 | National Police Service poster, UK, CA |
| South Africa | 112, 10177, 10111, +27 21 937 0300 (Western Cape) | westerncape.gov.za, mcsa.org.za, UK |
| Morocco | 150 ambulance and fire, 190, 177 | UK, CA |
| Mexico | 911 | gob.mx/911, UK, CA |
| Colombia | 123, 119 fire | UK, CA |
| Brazil | 192 ambulance, 193, 190 | UK, CA |
| Chile | 131 ambulance, 136 mountain rescue, 132, 133 | socorroandino.cl, UK, CA |
| Argentina | 911, 100 fire, 101 police | argentina.gob.ar, UK, CA |
| United States | 911 | UK only (911.gov refused the build box) |
| Australia | 000 | UK only |
| New Zealand | 111 | police.govt.nz |
| Japan | 119 fire and ambulance, 110 police | jnto.go.jp, UK |

Left out because no official page could be read: India 108, Australia 112, Italy 113, Spain 091, North Macedonia 112,
Greece 108, the Kathmandu tourist police landline (the UK and Canada give different numbers), South Africa's other
regional mountain rescue numbers (they are on mcsa.org.za and can be added).

Any other country shows 112 alone, with a line saying Garud has no checked numbers for it.
