# Garud privacy policy (draft)

Draft of 1 January 2027, written from what the app does in build 0.1.130. **Not yet published and not legal
advice.** Before it goes live: fill in the three places marked [to fill in], read it against the app once more, and
put it on a public web page (Google Play asks for a link). A page for it can go beside the other Garud pages at
`web/privacy/`.

---

## Garud privacy policy

Last updated: [to fill in: date of publication]

Garud is a flight instrument and logbook for paraglider pilots. I am [to fill in: legal name of the business and
its address in Norway], and I am responsible for the data Garud handles. You can reach me at [to fill in: contact
email].

The short version: Garud works without an account, and your flights stay on your phone unless you choose to share
them. There are no adverts, no tracking for marketing, and I do not sell or pass on your data.

### What stays on your phone

Unless you turn on one of the sharing features below, all of this stays on your phone:

- your flights: the GPS track, heights, speeds, and, if you wear a chest strap, your pulse and the time between
  heartbeats;
- what you add to a flight: your ratings, notes, voice notes and photos;
- your settings, your wing and gear, your saved places and tasks, and the emergency contact you type in;
- your readiness checks. If you allow it, Garud reads three things from Health Connect: sleep, overnight heart rate
  variability and resting heart rate. It only reads them, never writes, and uses them to show you how rested you
  are before a flight.

You can export everything as a zip file, and deleting the app deletes it all.

### What leaves your phone, and only when you choose it

**Live tracking (off until you turn it on).** While you record with live tracking on, Garud sends your position,
height, speed, battery level, a status such as "flying" or "landed", and the name you chose. Anyone with your link
can see it. Positions are kept for 3 days. A link that is not used for 14 days is removed. "Stop sharing" removes it
at once.

**Tour groups and schools.** If you join a guide's or instructor's group, the guide sees the same live information
for as long as you are in the group, and the status you send after landing. A guide can keep notes and sign-offs
about flights you share with the group. Leaving the group stops it.

**SOS and crash alerts.** If you send an SOS, or a crash is detected and you do not cancel it, and live tracking or a
group is on, your position and the kind of alert go to the people following you. The SOS text message itself is
sent by your phone's own messaging app to the contact you chose, not by me.

**A flight page on the web.** If you share a flight as a web page, its track, heights, times, your display name
and, if you had a strap, the stress colours worked out from your pulse are stored so the page can be shown. Anyone
with the link can open it. You can remove the page from the app. It is removed by itself 365 days after you last
shared it.

**An account (optional).** If you sign in with your email address, Garud keeps a copy of your flights in the cloud
so you can get them back on a new phone. That copy holds what is in the flight: track, pulse data, ratings, notes
and voice notes. Photos are not copied. If you leave "settings" switched on, your settings, gear, saved places,
tasks, emergency contact and readiness checks are copied too. Your email address is used only to sign you in. You
can delete the account and everything in it in the app (Account, "Delete my account and cloud data") or on the web
at https://paraglidingatlas-maker.github.io/Garud/account/ without the app.

**Claude (optional, off until you switch it on).** With an account you can let Claude, the assistant made by
Anthropic, read your flying, so you can ask it about your flights and your progress. Only when you switch on "Let
Claude read my flights" does Garud keep a short summary of each flight on its server: date, site, time, distance,
heights, climbs, wind, score, Garud's findings and your own note. Not the track, not your live position, not your
contact. Pulse figures and your own stress rating are included only if you also switch on "Body data too". Claude
can read these summaries after you have signed in and pressed "Allow" on Garud's page; it cannot change or delete
anything. What Claude reads is handled by Anthropic under your own agreement with them. Switch it off in the app and
the summaries are removed from Garud's server at once; you can also disconnect Claude on Garud's page
(paraglidingatlas-maker.github.io/Garud/claude/).

**Problem reports and feedback.** If Garud closes unexpectedly it asks whether to send a report. A report holds the
technical error text, the app version, the Android version and the phone model, with a random number for the
install. It holds no location, name or phone number. Feedback you write is sent the same way. Reports are deleted
after 90 days.

**Back by (only when you set a time).** If you set a time to be back by, Garud sends that time, your contact's
name and e-mail address, the emergency number of the country you are in and where you set it to the live service,
and sends your position during the flight as live tracking does. If you have not checked in half an hour after that
time, the service sends your contact one e-mail with your name, the time and your last position, and a second one
when you check in. The e-mail is sent through Resend (resend.com). The plan and the address are removed three days
after the time; the service keeps no list of addresses, only a scrambled mark of each for three days to limit abuse.
Anyone with your link can see the time and whether you have checked in.

**Stranded mode ("I need help, here", only when you tap it).** Garud sends your position once to the live service,
marks your link as SOS and, if you saved an e-mail address for your contact, sends them one e-mail with it.

**PureTrack (off until you turn it on).** If you switch it on, your live position is also sent to PureTrack under
their terms.

### Services Garud fetches data from

To show maps and conditions, Garud downloads data from other services. They receive the request, which includes
your internet address and the area or point asked for, but nothing that says who you are:

- OpenTopoMap, for map tiles;
- Mapterhorn (height data) and OpenFreeMap (water, roads and names from OpenStreetMap), for the new map in the
  debrief;
- the public terrain tiles hosted on Amazon Web Services, for ground heights;
- OpenAIP, for airspace round a place;
- Open-Meteo, for the weather at a place;
- thermal.kk7.ch, for the thermal hotspot layer, only if you switch it on;
- GitHub Pages, for updates to the site guide;
- your phone's own place lookup (on most phones run by Google), to find the country of a position.

### Where the data is kept

What you share is stored with Supabase, in their data centre in Ireland (European Union). The web pages are served
by GitHub Pages. Both act on my instructions and do not use the data for their own purposes.

### What Garud asks your phone for

- **Location**, to record the flight. Garud uses it while you are recording or have armed a recording, and shows a
  notification the whole time. It does not follow you at any other time.
- **Bluetooth**, to connect a chest strap or an external vario.
- **Microphone**, only when you record a voice note.
- **Camera**, only when you scan a task QR code.
- **Notifications**, for the recording notice, alarms and the reminders of a back-by time.
- **Start after the phone restarts**, only to set the reminders of a running back-by time again.
- **Health Connect** (sleep, heart rate variability, resting heart rate), only if you connect it.
- **Photos and videos**, only if you tap "Find them by themselves" on a flight. Garud then looks in your gallery for
  photos and videos taken during a flight (it reads when each was taken) and shows them with that flight. A photo
  is copied, smaller, into the flight on your phone; a video stays where it is. None of it leaves the phone.
  Without this, photos are chosen through the phone's own picker and Garud sees only the ones you pick.

### Your rights

You can see your data in the app, export it, and delete it. Under European data protection law you may also ask me
for a copy of what I hold about you, ask me to correct or delete it, and object to how it is used. Write to the
address above. You may also complain to the Norwegian Data Protection Authority, Datatilsynet.

The legal grounds are your consent, which you give by turning a sharing feature on and take back by turning it off,
and, for the account, the agreement to keep your copy for you.

### Children

Garud is not made for children under 16 and I do not knowingly collect their data.

### Changes

If this policy changes in a way that matters, the app will say so before the change applies.

---

## Notes for the owner (not part of the policy)

1. **Three blanks:** publication date, legal name and address (the ENK, or you personally), contact email.
2. **One thing to decide before release:** with an account and "settings" on, the readiness checks go to the cloud.
   They contain values read from Health Connect (sleep, variability, resting pulse). Google's Health Connect
   rules are strict about health data leaving the phone. The safe choice is to leave readiness out of the cloud
   copy. I have not changed that: it is a product decision. The policy above describes what the app does today.
3. The age of 16 is the strictest common age of consent in Europe (Norway's is 13). Change it if you prefer.
4. The email sender for sign-in codes (still to be connected) becomes one more service that sees email addresses;
   add its name under "Where the data is kept" when you pick one.
5. Not checked by a lawyer.
