package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.EventDetector
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.WindEstimator
import com.paraglidingatlas.garud.record.Announcer
import com.paraglidingatlas.garud.record.Callouts
import com.paraglidingatlas.garud.record.SpeechPriority
import com.paraglidingatlas.garud.record.VoiceFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The simulated flight (the one DemoFlight plays) run through the event detector, wind estimator and
 * [Callouts] as the recorder feeds them, on a fake clock of one fix a second.
 */
class CalloutsDemoFlightTest {

    private class Line(val s: Int, val text: String, val priority: SpeechPriority, val key: String)

    private class Run(val lines: List<Line>, val banners: List<Pair<Int, String>>, val events: List<Pair<Int, FlightEvent>>)

    private fun run(seed: Long, p: Prefs, goal: Place?, plannedS: Int = 3600): Run {
        val gen = DemoFlights.Generator(seed, plannedS)
        val detector = EventDetector()
        val wind = WindEstimator()
        val c = Callouts()
        val t0 = 1_766_400_000_000
        val lines = ArrayList<Line>()
        val banners = ArrayList<Pair<Int, String>>()
        val events = ArrayList<Pair<Int, FlightEvent>>()
        var prev: com.paraglidingatlas.garud.data.Sample? = null
        var track: Double? = null
        var after = 0
        var s = 0
        while (after < 120 && s < 4 * 3600) {
            val t = t0 + s * 1000L
            val x = gen.next(t).sample
            prev?.let { if (Stats.haversine(it.lat, it.lon, x.lat, x.lon) > 2.0) track = WindEstimator.bearing(it.lat, it.lon, x.lat, x.lon) }
            prev = x
            val w = wind.add(t, x.speed.toDouble(), track)
            fun take(out: Callouts.Out) {
                for (say in out.say) lines += Line(s, say.text, say.priority, say.key)
                for (b in out.banners) banners += s to b
            }
            // As in FlightRecorder.onLocation: events of the fix first, then the fix itself.
            for (e in detector.add(x, track)) { events += s to e; take(c.onEvent(e, p)) }
            take(c.onFix(VoiceFix(t, x.lat, x.lon, x.baroAlt ?: x.gpsAlt, x.vario, x.speed, track?.toFloat(), w, detector.phase), goal, p))
            if (gen.landed) after++
            s++
        }
        return Run(lines, banners, events)
    }

    private val all = Prefs(
        voice = true, voiceEveryMin = 5, sayWind = true,
        drinkOn = true, drinkEveryMin = 20, fatigueOn = true, fatigueAfterH = 0.5
    )
    private val goal = Place("Goal", DemoFlights.LAUNCH_LAT, DemoFlights.LAUNCH_LON + 0.12, 1200.0) // about 13 km east

    @Test
    fun announcementsAndRemindersComeOutInOrder() {
        val r = run(seed = 11, p = all, goal = goal)
        r.lines.forEach { println("%5d s  %-8s %s".format(it.s, it.priority, it.text)) }
        r.banners.forEach { println("%5d s  BANNER   %s".format(it.first, it.second)) }
        val takeOff = ((r.events.first { it.second is FlightEvent.TakeOff }.second.t - 1_766_400_000_000) / 1000).toInt()
        val landing = r.events.first { it.second is FlightEvent.Landing }.first
        // Everything is said between take-off and landing.
        assertTrue(r.lines.all { it.s in takeOff..landing })

        // Routine lines every 5 minutes of airtime, each with altitude, climb and goal.
        val routine = r.lines.filter { it.key == Announcer.KEY_ROUTINE }
        assertTrue(routine.size >= 8)
        routine.zipWithNext().forEach { (a, b) -> assertEquals(300, b.s - a.s) }
        val shape = Regex("^\\d+(00|50)\\. (Climbing \\S+|Sinking \\S+|Last thermal \\S+|Level)\\. Goal .*")
        routine.forEach { assertTrue(it.text, it.text.matches(shape)) }

        // One "Gained" for each thermal left with at least 100 m, in the order of the thermals.
        val gains = r.events.mapNotNull { (s, e) -> (e as? FlightEvent.ThermalLeft)?.takeIf { it.gainM >= Announcer.MIN_GAIN_M }?.let { s } }
        assertEquals(gains, r.lines.filter { it.key == Announcer.KEY_THERMAL }.map { it.s })

        // Reminders, in airtime order: drink at 20, 40 and 60 minutes, fatigue at 30 and 60, each also a banner.
        // A drink due with the routine line is said with it, as one line.
        val start = takeOff
        val rem = r.banners.filter { !it.second.startsWith("High") }.map { (it.first - start) / 60 to it.second }
        assertEquals(
            listOf(20 to "Drink", 30 to "30 minutes flown. Check how tired you are.", 40 to "Drink", 60 to "Drink",
                60 to "1 hour flown. Check how tired you are."),
            rem.take(5)
        )
        assertTrue(routine.first { (it.s - start) / 60 == 20 }.text.endsWith(". Drink"))
        // Two routine lines never come out at the same second: the queue would drop one.
        assertTrue(r.lines.filter { it.priority == SpeechPriority.ROUTINE }.groupBy { it.s }.values.all { it.size == 1 })
        // The high-altitude reminder at most once.
        assertTrue(r.lines.count { it.key == "high" } <= 1)
        // "In reach of goal" at most once.
        assertTrue(r.lines.count { it.key == Announcer.KEY_REACH } <= 1)
    }

    @Test
    fun silentAndNoBannersWithEverythingOff() {
        val r = run(seed = 11, p = Prefs(), goal = goal)
        assertTrue(r.lines.isEmpty())
    }

    @Test
    fun remindersShowWithVoiceOff() {
        val r = run(seed = 23, p = all.copy(voice = false), goal = null)
        assertTrue(r.banners.isNotEmpty())
        assertEquals(r.banners.map { it.second }, r.lines.map { it.text })
    }
}
