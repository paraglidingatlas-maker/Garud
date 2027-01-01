package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Pack B of the study of the top apps (chat 34): flight form, shown the way the leading apps show a body state, and
 * held to the limits the research sets. No study links any such score to piloting or to accidents. So:
 *   - it only ever adds caution: the best it can say is "your usual", never "go";
 *   - it sits beside the weather verdict and is never part of it (GoNoGo.judge no longer reads it);
 *   - it can be hidden (Prefs.showForm), and it is never a notification;
 *   - no medical wording, and every answer carries a version number, so a later method is not compared with this one.
 * Pure: the screens read the readiness checks and the logbook on IO and hand them in.
 */

/** The state in three words, or still learning. */
enum class FormLevel { LEARNING, STEADY, ONE_OFF, BELOW }

enum class FormSign(val label: String) {
    SLEEP_HOURS(tr("Sleep")), SLEEP_QUALITY(tr("Sleep quality")), REACTION(tr("Reactions")), LAPSES(tr("Lapses")),
    PULSE(tr("Resting pulse")), VARIABILITY(tr("Variability"))
}

/** One sign against the pilot's usual: [d] below zero is worse, in the same rough units as the readiness score. */
data class SignMove(val sign: FormSign, val d: Double, val text: String) {
    val off: Boolean get() = d <= -FlightForm.SIGN_OFF
}

data class FormToday(
    val level: FormLevel,
    /** Days with a check so far, today included. */
    val mornings: Int,
    /** The 0 to 100 number, shown only on a tap. */
    val score: Int?,
    /** The two or three signs that moved most, the ones that are off first. Empty when nothing moved much. */
    val moved: List<SignMove>,
    val version: Int = FlightForm.VERSION
) {
    val learning: Boolean get() = level == FormLevel.LEARNING
    /** A flag is raised only when two or more signs agree. */
    val flag: Boolean get() = level == FormLevel.BELOW
}

object FlightForm {
    /** Bumped whenever the signs, their thresholds or the levels change. */
    const val VERSION = 1
    /** Mornings before anything is said: "Learning you: morning 3 of 7". */
    const val LEARN_MORNINGS = 7
    /** A sign is off from this much below the pilot's usual (about an hour of sleep, 8% slower, 4 bpm, 17% less variability). */
    const val SIGN_OFF = 0.7
    /** A sign is worth a line from this much either way. */
    const val SIGN_MOVED = 0.35

    private fun day(ms: Long, zone: TimeZone): Int =
        Calendar.getInstance(zone).apply { timeInMillis = ms }.let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }

    /** Calendar days with a check that measured something. */
    fun mornings(history: List<ReadinessCheck>, zone: TimeZone = TimeZone.getDefault()): Int =
        history.filter { it.hasAnything }.map { day(it.timeMs, zone) }.toSet().size

    private fun f1(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.UK, "%.1f", v)

    /** Every sign of [check] that has a usual value to stand against. The body is compared within its own source only. */
    fun signs(check: ReadinessCheck, before: List<ReadinessCheck>): List<SignMove> {
        val b = Readiness.baseline(before, check.bodySource)
        return buildList {
            val sh = check.sleepH; val bh = b.sleepH
            if (sh != null && bh != null) add(SignMove(FormSign.SLEEP_HOURS, (sh - bh) / 1.5, tr("Sleep {0} h, your usual {1} h", f1(sh), f1(bh))))
            val sq = check.sleepQuality; val bq = b.sleepQuality
            if (sq != null && bq != null) add(SignMove(FormSign.SLEEP_QUALITY, (sq - bq) / 1.5, tr("Sleep quality {0} of 5, your usual {1}", sq, f1(bq))))
            val rm = check.reactionMs; val br = b.reactionMs
            if (rm != null && br != null) add(SignMove(FormSign.REACTION, (br - rm) / (0.12 * br), tr("Reactions {0} ms, your usual {1} ms", rm, br.roundToInt())))
            val la = check.lapses; val bl = b.lapses
            if (la != null && bl != null) add(SignMove(FormSign.LAPSES, -0.3 * (la - bl), trn(la, "{0} lapse, your usual {1}", "{0} lapses, your usual {1}", la, f1(bl))))
            val pu = check.pulse; val bp = b.pulse
            if (pu != null && bp != null && !check.sampleBody) add(SignMove(FormSign.PULSE, (bp - pu) / 6.0, tr("Resting pulse {0} bpm, your usual {1}", pu, bp.roundToInt())))
            val rv = check.rmssdMs; val bv = b.rmssdMs
            if (rv != null && bv != null && bv > 0 && !check.sampleBody) add(SignMove(FormSign.VARIABILITY, (rv - bv) / (0.25 * bv), tr("Variability {0} ms, your usual {1} ms", rv, bv.roundToInt())))
        }
    }

    /**
     * [check] against the checks [before] it. Until [LEARN_MORNINGS] mornings are in, nothing is judged. After that:
     * no sign off is "Steady", one is "One sign off" (no flag), two or more that agree is "Below your usual".
     */
    fun of(check: ReadinessCheck, before: List<ReadinessCheck>, zone: TimeZone = TimeZone.getDefault()): FormToday {
        val mornings = mornings(before + check, zone)
        val all = signs(check, before)
        val moved = all.filter { abs(it.d) >= SIGN_MOVED }.sortedWith(compareBy<SignMove>({ !it.off }, { -abs(it.d) })).take(3)
        if (mornings < LEARN_MORNINGS) return FormToday(FormLevel.LEARNING, mornings, check.score, moved)
        val level = when (all.count { it.off }) { 0 -> FormLevel.STEADY; 1 -> FormLevel.ONE_OFF; else -> FormLevel.BELOW }
        return FormToday(level, mornings, check.score, moved)
    }

    /** The form from the latest check made today, or null when there is none today. */
    fun today(history: List<ReadinessCheck>, nowMs: Long, zone: TimeZone = TimeZone.getDefault()): FormToday? {
        val sorted = history.sortedBy { it.timeMs }
        val last = sorted.lastOrNull { it.hasAnything && day(it.timeMs, zone) == day(nowMs, zone) } ?: return null
        return of(last, sorted.filter { it.timeMs < last.timeMs }, zone)
    }

    /** The three words: "Steady", "One sign off", "Below your usual"; or "Learning you". */
    fun word(f: FormToday): String = when (f.level) {
        FormLevel.LEARNING -> tr("Learning you")
        FormLevel.STEADY -> tr("Steady")
        FormLevel.ONE_OFF -> tr("One sign off")
        FormLevel.BELOW -> tr("Below your usual")
    }

    /** The one line under the word. Never an encouragement to fly. */
    fun line(f: FormToday): String = when (f.level) {
        FormLevel.LEARNING -> tr("Morning {0} of {1}. Nothing is judged until then.", f.mornings, LEARN_MORNINGS)
        FormLevel.STEADY -> tr("Your usual. It says nothing about the air or the site: your limits decide.")
        FormLevel.ONE_OFF -> tr("One sign is off your usual. Worth knowing, no more than that.")
        FormLevel.BELOW -> tr("Two or more signs agree. Fly a simpler day than you planned, or leave it.")
    }

    /** What can lie behind a flag, in plain words. Listed, never diagnosed. */
    fun causes(): List<String> = listOf(
        tr("a short or broken night"), tr("a hard day yesterday"), tr("alcohol"), tr("travel or a change of height"),
        tr("feeling unwell"), tr("worry, or a rushed morning")
    )

    /** "Flight form v1". */
    fun versionText(f: FormToday): String = tr("Flight form v{0}", f.version)
}

// ---------------------------------------------------------------- how sharp: currency from airtime

enum class Sharp { NONE, CURRENT, GETTING_BACK, RUSTY }

/** The pilot's recent airtime as a load: the last seven days against the last six weeks. No wearable needed. */
data class Sharpness(
    val level: Sharp, val week1S: Long, val week6S: Long, val daysSinceLast: Int?,
    /** Far more airtime this week than the six-week habit: tiredness, said as a caution. */
    val bigWeek: Boolean,
    val version: Int = Sharpnesses.VERSION
)

object Sharpnesses {
    const val VERSION = 1
    const val SIX_WEEKS_DAYS = 42
    /** Current needs a flight in the last three weeks and this much airtime in six. Starting values, not measured ones. */
    const val CURRENT_GAP_DAYS = 21
    const val CURRENT_SIX_WEEK_S = 2 * 3600L
    const val BIG_WEEK_S = 6 * 3600L
    private const val DAY_MS = 86_400_000L

    fun of(entries: List<LogbookEntry>, nowMs: Long, zone: TimeZone = TimeZone.getDefault()): Sharpness {
        val real = entries.filter { !it.sample && it.startMs <= nowMs }
        val last = real.maxByOrNull { it.startMs } ?: return Sharpness(Sharp.NONE, 0, 0, null, false)
        val days = Currency.calendarDays(last.startMs, nowMs, zone)
        val w1 = real.filter { nowMs - it.startMs <= 7 * DAY_MS }.sumOf { it.airtimeS }
        val w6 = real.filter { nowMs - it.startMs <= SIX_WEEKS_DAYS * DAY_MS }.sumOf { it.airtimeS }
        val level = when {
            days >= SIX_WEEKS_DAYS -> Sharp.RUSTY
            days <= CURRENT_GAP_DAYS && w6 >= CURRENT_SIX_WEEK_S -> Sharp.CURRENT
            else -> Sharp.GETTING_BACK
        }
        return Sharpness(level, w1, w6, days, w1 >= BIG_WEEK_S && w1 > 3 * (w6 / 6.0))
    }

    fun word(s: Sharpness): String = when (s.level) {
        Sharp.NONE -> tr("No flights yet")
        Sharp.CURRENT -> tr("Current")
        Sharp.GETTING_BACK -> tr("Getting back")
        Sharp.RUSTY -> tr("Rusty")
    }

    private fun hm(s: Long): String { val h = s / 3600; val m = (s % 3600) / 60; return if (h == 0L) tr("{0} min", m) else tr("{0} h {1} min", h, m) }

    fun line(s: Sharpness): String = when (s.level) {
        Sharp.NONE -> tr("Your airtime of the last six weeks shows here once you have flights.")
        Sharp.CURRENT -> tr("{0} in the last six weeks, {1} in the last seven days.", hm(s.week6S), hm(s.week1S))
        Sharp.GETTING_BACK -> tr("{0} in the last six weeks, last flight {1}. Keep the first flights simple.", hm(s.week6S), Currency.ago(s.daysSinceLast ?: 0))
        Sharp.RUSTY -> tr("No flight in six weeks; the last was {0}. Ground handle first and pick a calm hour.", Currency.ago(s.daysSinceLast ?: 0))
    }

    /** The caution for a week far above the habit, or null. */
    fun bigWeekLine(s: Sharpness): String? =
        if (s.bigWeek) tr("A big week: {0} in seven days. Tired pilots decide worse: plan a rest day.", hm(s.week1S)) else null
}

// ---------------------------------------------------------------- the flight journal

/** Yes or no questions about the day of a flight. Plain circumstances, nothing medical. */
enum class JournalTag(val id: String, val label: String) {
    SLEPT_BADLY("sleep", tr("Slept badly")), NEW_SITE("newsite", tr("New site")), ALONE("alone", tr("Flew alone")),
    RUSHED("rushed", tr("Rushed to launch")), LONG_DRIVE("drive", tr("Long drive before")), TIRED("tired", tr("Tired before take-off"));

    companion object { fun of(id: String) = entries.firstOrNull { it.id == id } }
}

/** One flight as the journal reads it: its answers (null: the journal was not filled in) and how it went. */
data class JournalFlight(val startMs: Long, val journal: Set<String>?, val stress: Int?, val confidence: Int?, val airtimeS: Long)

/** What the journal shows for one tag. [lines] empty means both groups looked the same. */
data class JournalPattern(val tag: JournalTag, val yes: Int, val no: Int, val lines: List<String>) {
    val ready: Boolean get() = yes >= Journal.MIN_EACH && no >= Journal.MIN_EACH
}

object Journal {
    /** A pattern is shown only with this many yes days and this many no days. */
    const val MIN_EACH = 5
    /** A difference in the pilot's own 1 to 5 ratings worth a line. */
    const val RATING_GAP = 0.5
    /** Airtime is worth a line when one group's usual flight is this many times the other's. */
    const val AIRTIME_RATIO = 1.5

    private class Day(val yes: Set<String>, val stress: Double?, val confidence: Double?, val airtimeS: Long)

    private fun days(flights: List<JournalFlight>, zone: TimeZone): List<Day> =
        flights.filter { it.journal != null }.groupBy { f ->
            Calendar.getInstance(zone).apply { timeInMillis = f.startMs }.let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }
        }.values.map { fs ->
            Day(fs.flatMap { it.journal.orEmpty() }.toSet(), fs.mapNotNull { it.stress }.takeIf { it.isNotEmpty() }?.average(),
                fs.mapNotNull { it.confidence }.takeIf { it.isNotEmpty() }?.average(), fs.sumOf { it.airtimeS })
        }

    private fun f1(v: Double) = String.format(Locale.UK, "%.1f", v)
    private fun hm(s: Long): String { val h = s / 3600; val m = (s % 3600) / 60; return if (h == 0L) tr("{0} min", m) else tr("{0} h {1} min", h, m) }

    /**
     * For every tag: how many days said yes and no, and, once there are [MIN_EACH] of each, what differed between
     * them in the pilot's own ratings and in the airtime. Days, not flights: three flights on one day are one day.
     */
    fun patterns(flights: List<JournalFlight>, zone: TimeZone = TimeZone.getDefault()): List<JournalPattern> {
        val days = days(flights, zone)
        return JournalTag.entries.map { tag ->
            val yes = days.filter { tag.id in it.yes }; val no = days.filter { tag.id !in it.yes }
            if (yes.size < MIN_EACH || no.size < MIN_EACH) return@map JournalPattern(tag, yes.size, no.size, emptyList())
            val lines = buildList {
                fun rating(pick: (Day) -> Double?, higher: String, lower: String) {
                    val a = yes.mapNotNull(pick); val b = no.mapNotNull(pick)
                    if (a.size < MIN_EACH || b.size < MIN_EACH) return
                    val ya = a.average(); val nb = b.average()
                    if (abs(ya - nb) >= RATING_GAP) add(tr("{0}: {1} against {2} on other days", if (ya > nb) higher else lower, f1(ya), f1(nb)))
                }
                rating({ it.stress }, tr("You rated the stress higher"), tr("You rated the stress lower"))
                rating({ it.confidence }, tr("You rated your confidence higher"), tr("You rated your confidence lower"))
                val ya = median(yes.map { it.airtimeS.toDouble() })!!; val nb = median(no.map { it.airtimeS.toDouble() })!!
                if (ya > 0 && nb > 0 && (ya >= nb * AIRTIME_RATIO || nb >= ya * AIRTIME_RATIO))
                    add(tr("{0}: {1} against {2} on other days", if (ya > nb) tr("You flew longer") else tr("You flew shorter"), hm(ya.toLong()), hm(nb.toLong())))
            }
            JournalPattern(tag, yes.size, no.size, lines)
        }
    }

    /** "3 yes, 8 no: a pattern shows after 5 of each". */
    fun progress(p: JournalPattern): String = tr("{0} yes, {1} no: a pattern shows after {2} of each", p.yes, p.no, MIN_EACH)

    /** The answers as kept with a flight: known tags only. */
    fun clean(ids: Collection<String>): Set<String> = ids.filter { JournalTag.of(it) != null }.toSet()
}

// ---------------------------------------------------------------- the morning report

object MorningAims {
    /**
     * Three aims to offer for the day, the cautious ones first when the form or the currency asks for care. None is a
     * height, a distance or a time in the air.
     */
    fun offer(form: FormToday?, sharp: Sharpness?): List<String> = buildList {
        if (sharp?.level == Sharp.RUSTY || sharp?.level == Sharp.GETTING_BACK) add(tr("Ground handle before I fly"))
        if (form?.level == FormLevel.BELOW || form?.level == FormLevel.ONE_OFF || sharp?.bigWeek == true) add(tr("Keep it short and simple"))
        add(tr("Pick my landing field before take-off"))
        add(tr("One clean launch, no rushing"))
        add(tr("Land with height to spare"))
    }.take(3)

    const val MAX = 60
    fun tidy(s: String): String = s.replace(Regex("\\s+"), " ").trim().take(MAX)

    /** "2027-01-04": the key a day's aim is kept under. */
    fun dayKey(ms: Long, zone: TimeZone = TimeZone.getDefault()): String =
        Calendar.getInstance(zone).apply { timeInMillis = ms }.let { String.format(Locale.US, "%04d-%02d-%02d", it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) }
}
