# Garud strategy overview

Last updated: 31 December 2026, chat 26. This is the standing overview. Every chat reads it at the start and
updates it at the end (rule in `CLAUDE.md`). The owner's page of it: https://claude.ai/artifact/B4zQ9C4YgFwuusMWptQFtg

## The aim

**One app a pilot can use for everything, so they do not need the others.** Before the flight: should I fly. In the
air: a full instrument. After: the debrief, the logbook and progress. Free.

## How we get there

1. **New pilots first.** They have no habit yet. The simple "starter" Garud must be the easiest instrument there is.
2. **Experienced pilots through the side door.** Garud works with XCTrack, so they keep it and still get Garud's
   debrief and pulse. They try flying with Garud once they trust it.
3. **Close the gaps in the order pilots feel them,** not in the order rivals list them.
4. **Proof alongside, never after.** Each build is checked on the owner's phone; real flights as soon as weather
   allows. An untested feature counts as not done.

## Where Garud stands today

| Area | State |
|---|---|
| Latest build | 0.1.113 |
| Features against XCTrack | About 40 gaps, listed in `docs/FEATURE_GAPS.md` |
| Real flights with Garud | None |
| Tested on the owner's phone | Almost nothing since 0.1.84 |
| Play Store readiness | About a third (list in `docs/STRATEGY_REVIEW.md`) |
| Pilots using it | None |

## The steps

One step at a time. Each step ends with a build sent to the owner as a file and a short checklist for his phone.
A step may be changed, added or dropped as we learn; note it in the change log below.

| # | Step | What the pilot gets | State |
|---|---|---|---|
| 1 | **Work with XCTrack** | Garud picks up XCTrack's flight after landing and opens the debrief. Garud's pulse shown as a box inside XCTrack, if XCTrack's link allows it | Next |
| 2 | **Sound** | A "near a thermal" tone, and a choice of three vario sounds | To do |
| 3 | **More boxes** | The 20 missing boxes: compass, sunset, highest point, thermal gain, wind by height, height graph, side view, turnpoint arrival time and height, and the rest | To do |
| 4 | **Thermal and automatic actions** | The last thermals marked on the map and moving with the wind. Screen dims on glide, page changes at the start gate, low-battery warning | To do |
| 5 | **Airspace you can trust** | Switch one airspace off for today, load your own airspace file, notice before an airspace goes active (where the data exists) | To do |
| 6 | **Cables and power lines** | A warning when one is ahead | To do; data source to find |
| 7 | **The air around you** | Live wind stations (also spoken), rain radar, a larger saved map area | To do |
| 8 | **Where can I land** | Landing fields in reach shown on the map | To do |
| 9 | **Cross-country helper** | FAI triangle sectors on the map, "close the triangle" | To do |
| 10 | **Small things** | "Landed safe / need a ride" status, tandem flag, photos on the track, Bluetooth remote buttons | To do |
| 11 | **Thermal hotspots** | The kk7 hotspot map as a layer | Needs kk7's yes (draft the email for the owner) |
| 12 | **Sites everywhere** | A large site database, "flyable for you" for any site, an alert when a saved site turns good | To do |
| 13 | **Faster vario** | Climb from pressure and the motion sensor together | To do; needs real flights to tune |

**Running beside the steps (release work):** build for Android 16, tests on a virtual phone with every change,
privacy policy page, store page, release signing key.

**Later, bigger or not ours alone:** accepted (signed) flight file, pilots nearby and messages, 3D replay and video,
iPhone, watch app, an assistant you can ask.

**Left out on purpose:** XCTrack's free-form layout, e-ink, smart glasses, USB and network connections, hang gliders
and paramotors, a social feed, voice chat, FLARM and FANET radio (owner, 31 December 2026).

## The owner's own steps

| # | What | State |
|---|---|---|
| A | Install the latest build and go through the ground checklist | Open |
| B | Buy a chest strap (Polar H10 or H9) | Open |
| C | A walk and a car drive with Garud recording, then the first real flight beside the MipFly | Open |
| D | Choose the Play account: through the ENK or personal | Open |
| E | Email templates and first sign-in for the account feature | Open |
| F | Send the CIVL letter for the signed flight file | Open |

## Decisions that stand

- Everything stays free for now (31 December 2026).
- FLARM, FANET, OGN and SafeSky are dropped (31 December 2026).
- Speedflying and paramotor are out.
- One chat at a time, medium effort, no multi-agent runs unless the owner asks.
- Builds are sent as a file in the chat.

## Change log

| Date | Chat | Change |
|---|---|---|
| 31 Dec 2026 | 26 | Overview started. Aim set by the owner: one app that replaces the others. Review had advised a feature freeze; the owner chose to start closing the gaps, with phone checks alongside. Steps 1 to 13 set |
