# Safety wording, for a lawyer and an instructor to read

Everything Garud says to the pilot about risk and about what to do in an emergency, in one place (English; the app
also carries it in German, French, Italian, Spanish and Norwegian). None of it has been read by a lawyer, a flying
instructor or a rescue service. Two readers are wanted before a public release: a lawyer for parts 1 and 2 (does it
say enough, does it promise too much), an instructor or rescue professional for part 3 (is the advice right).

## 1. The notice shown once ("Before you fly with Garud")

- Garud is an aid. It does not replace your training, your own eyes or your judgement.
- The map, airspace, terrain, cables, landing fields, forecasts, other aircraft and advice come from sources that nobody at Garud has checked on the ground. They can be wrong, out of date or missing. A phone can also fail, freeze or lose its position in the air.
- Check airspace and weather from official sources before you fly. If what Garud shows does not match what you see, trust what you see.
- You fly at your own risk and carry the full responsibility for every decision, on the ground and in the air. Fly safe.

## 2. The short cautions on screens that can mislead

- Airspace, when one is tapped on the map: "Can be wrong or missing. Check the official chart." Beside it, "Saved 12 days ago" (orange after 28 days).
- Forecast page: "A forecast can be wrong, and it knows nothing of this hill. Look at the sky, the wind on launch and a second source before you fly."
- Landing fields in reach (settings): "A field can be fenced, in crops or under wires, and the glide is worked out for smooth air. Look at the field before you commit to it."
- Saved data (goal page and settings), for airspace, cables, take-offs and landings, roads and huts: "Older than 28 days, or missing: save the map for the area again before you fly. Even fresh data can be wrong."
- Emergency page, under the numbers: "A tap opens the phone app with the number typed in. You press call. Say: paragliding accident, where, what happened, how many hurt."
- Emergency page, a country without checked numbers: "Garud has no checked numbers for this country. 112 works from mobile phones in most of the world and is passed to the local service."
- Emergency page, nearest help: "Straight lines, north up, from OpenStreetMap: a road can be closed, a hut locked, a path missing. Times are a rough guide."
- Emergency page, foot: "Garud calls nobody and sends nothing by itself. This page is an aid written by pilots, not by a rescue service: follow the dispatcher and your training first."

## 2b. The overdue alert ("Back by", step 25)

On its page, under "Good to know":

- "Garud reminds you 15 minutes before the time and at the time. Checking in is one tap, also from the lock screen."
- "Landing does not check you in: a phone cannot tell a good landing from a bad one."
- "While the plan runs, Garud sends your position during the flight. The last position is only as fresh as the last signal."
- "While Garud still sees you flying, the e-mail waits, three hours at most."
- "Setting, moving and checking in need signal. Without it the page says 'not sent yet'."
- "An aid, not a rescue service. Tell people your plans as you always would."

When it cannot keep its promise the page says so in orange: "Not sent yet: no signal. Nobody is watching until it is
sent.", "No e-mail address for Anna: Garud tells nobody by itself.", "Garud's e-mail is not switched on yet: nobody
is told by e-mail."

**The e-mail to the contact** (English; the German, French, Italian, Spanish and Norwegian are in
`backend/supabase/schema.sql`, function `_garud_due_words`). A rescue professional should read the three steps:

> Paul went paragliding and set a time to be back by: 18:00. It is now 18:30 and Paul has not checked in.
> This does not have to mean an accident. Most often it is a landing in a place with no signal, or a flat battery.
> Last known position, at 16:41 (1 h 49 min ago): 46.68512, 7.86320, 1840 m, with a map link and the track link.
> What to do now: 1. Call Paul. 2. No answer? Call the people Paul flies with, if you know them. 3. If nobody can
> reach Paul, call the emergency services. Say "a paraglider pilot is overdue" and give them the position above. The
> emergency number where Paul is flying is 112. From another country, call your own emergency number and explain.
> You will get a second e-mail as soon as Paul checks in. [...] Garud is an aid, not a rescue service.

## 2c. Stranded mode (step 26)

The plan shown on the black page, for a rescue professional to read:

1. "Switch on flight mode now. A phone hunting for signal empties itself."
2. "At every full hour Garud buzzes: switch flight mode off for 5 minutes, look for signal, then on again."
3. "Your contact is told to call at the full hour."
4. "No network at all? Call the emergency number anyway: the phone may use any network in reach, and some phones offer help by satellite then."
5. "Keep the phone warm inside your jacket. Cold empties a battery fast."
6. "Now lock the phone."

The message to the contact: "I have landed out while paragliding and need help. Position at 12:00: ... To save
battery my phone is on only at every full hour, for 5 minutes. Call then. Call the emergency services and give them
this position."

## 3. The advice cards on the Emergency page

**Hanging in a tree**

1. Secure yourself first. Hold the trunk or a strong branch and tie yourself to it with a sling, a strap or a spare line before anything else.
2. Stay in the harness and keep the helmet on. Do not unclip and do not climb down: most injuries in tree landings happen on the way down.
3. Do not pull on the wing or the lines to get free. The wing may be all that holds you.

**Landed in water**

1. Get out of the harness at once: chest strap and both leg straps. A back protector floats and can turn you face down.
2. Swim away from the wing and the lines, upwind or upstream. Never swim through the lines: they wrap round legs.
3. In a river or in surf, let the wing go. It fills with water and pulls you with it.

**In or near a power line**

1. Do not move and touch nothing, least of all two things at once.
2. Keep everybody away. Nobody may touch you, the wing or the lines until the power company has said the line is off.
3. Call the emergency number and say \u201cparaglider in a power line\u201d. They have the line switched off.

**Hurt and alone**

1. Call first, while you can. Give the position above, what happened, and that you are a paraglider pilot.
2. If your back or neck hurts, do not move unless the place itself is dangerous.
3. Stop heavy bleeding by pressing hard on it.
4. Keep warm: the wing is a blanket and a windbreak. Lay out something bright so you can be seen from the air.

**Down hard, but fine**

1. Bunch up the wing straight away. A wing left spread on the ground tells other pilots and rescuers that you need help.
2. Tell your contact or your group that you are fine, so nobody starts a search.

**A helicopter is coming**

1. Roll the wing into a ball and kneel on it, or put it in the bag. Rotor wash lifts a loose wing into the rotor.
2. Hold on to everything loose: helmet, gloves, bags.
3. Both arms up like a Y means \u201cyes, I need help\u201d. One arm up and one down means \u201cno, I am fine\u201d.

**No signal**

1. Call the emergency number anyway. An emergency call may go through another network where yours has no cover.
2. A text needs less signal than a call. Try texting your position to your contact.
3. Go higher or into the open if you can do so safely. A ridge often has cover where the valley has none.
4. Some newer phones can text the emergency services by satellite. Look under \u201cSafety and emergency\u201d in the phone's settings before you need it.
5. Save the battery: screen dim, other apps closed, the phone warm inside your jacket.

**Signals without a phone**

1. Alpine distress signal: six whistle blasts, shouts or flashes of light in one minute, then a minute's pause. Repeat.
2. The answer is three in a minute: someone has heard you.

The emergency numbers and where each was read: `docs/research/emergency-numbers.md`.
