package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AltUnit
import com.paraglidingatlas.garud.data.ClimbUnit
import com.paraglidingatlas.garud.data.DistUnit
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.Glide
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.SpeedUnit
import com.paraglidingatlas.garud.data.Wind
import com.paraglidingatlas.garud.record.Announcer
import com.paraglidingatlas.garud.record.Say
import com.paraglidingatlas.garud.record.SpeechPriority
import com.paraglidingatlas.garud.record.VoiceFix
import com.paraglidingatlas.garud.ui.Units
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnouncerTest {

    private val t0 = 1_766_400_000_000
    private val on = Prefs(voice = true)

    private fun fix(s: Int, alt: Double = 2412.0, vario: Float = 1.84f, phase: FlightPhase = FlightPhase.CLIMBING,
                    lon: Double = 35.5, wind: Wind? = null) =
        VoiceFix(t0 + s * 1000L, 0.67, lon, alt, vario, 10f, 90f, wind, phase)

    /** Takes off at t0 and feeds one fix a second up to [toS]; returns (second, line) for every line. */
    private fun fly(a: Announcer, p: Prefs, toS: Int, goal: Place? = null, f: (Int) -> VoiceFix = { fix(it) }): List<Pair<Int, Say>> {
        a.onEvent(FlightEvent.TakeOff(t0), p)
        return (1..toS).flatMap { s -> a.onFix(f(s), goal, p).map { s to it } }
    }

    @Test
    fun routineLineInMetres() {
        val p = on.copy(sayWind = true)
        val lines = fly(Announcer(), p, 120) { fix(it, wind = Wind(east = 4.0, north = 0.0, atMs = 0)) }
        assertEquals(1, lines.size)
        val (s, say) = lines.single()
        assertEquals(120, s)
        assertEquals(SpeechPriority.ROUTINE, say.priority)
        assertEquals("2400. Climbing 1.8. Wind 14 from west", say.text)
    }

    @Test
    fun routineLineInFeetAndMiles() {
        val p = on.copy(alt = AltUnit.FT, climb = ClimbUnit.FPM, speed = SpeedUnit.KT, sayWind = true)
        val line = fly(Announcer(), p, 120) { fix(it, wind = Wind(east = 0.0, north = -5.0, atMs = 0)) }.single().second.text
        // 2412 m = 7913 ft, to 100 ft; 1.84 m/s = 3.6 hundred ft/min; 5 m/s = 10 kn, from the north.
        assertEquals("7900. Climbing 3.6. Wind 10 from north", line)
        val u = Units(p.copy(dist = DistUnit.MI))
        assertEquals("7.5 miles", Announcer.distWords(u, 12_070.0))
        assertEquals("1 mile", Announcer.distWords(u, 1_609.0))
    }

    @Test
    fun roundingForSpeech() {
        val m = Units.METRIC
        assertEquals(2400, Announcer.roundHeight(m, 2424.0))
        assertEquals(2450, Announcer.roundHeight(m, 2426.0))
        assertEquals(-200, Announcer.roundHeight(m, -190.0))
        val ft = Units(altUnit = AltUnit.FT)
        assertEquals(1000, Announcer.roundHeight(ft, 300.0)) // 984 ft
        assertEquals("1.8", Announcer.climbWords(m, 1.84))
        assertEquals("1.2", Announcer.climbWords(m, -1.21))
        assertEquals("12 kilometres", Announcer.distWords(m, 12_300.0))
        assertEquals("4.5 kilometres", Announcer.distWords(m, 4_480.0))
        assertEquals("south-west", Announcer.compassWord(225.0))
    }

    @Test
    fun sinkingAndLastThermal() {
        val a = Announcer()
        val p = on.copy(sayAltitude = false)
        val first = fly(a, p, 120) { fix(it, vario = -1.21f, phase = FlightPhase.GLIDING) }.single().second.text
        assertEquals("Sinking 1.2", first)
        a.onEvent(FlightEvent.ThermalLeft(t0 + 130_000, 412.0, 200, 2.06), p)
        val next = (121..240).flatMap { a.onFix(fix(it, vario = -1.2f, phase = FlightPhase.GLIDING), null, p) }.single().text
        assertEquals("Last thermal 2.1", next)
    }

    @Test
    fun everyNMinutesOfAirtimeAndNotBeforeTakeOff() {
        val a = Announcer()
        val p = on.copy(voiceEveryMin = 2)
        // On the ground nothing is said, however long.
        assertTrue((1..600).flatMap { a.onFix(fix(it - 1000), null, p) }.isEmpty())
        val at = fly(a, p, 7 * 60).map { it.first }
        assertEquals(listOf(120, 240, 360), at)
        // The interval follows the setting when it changes, on its own grid from take-off, with no backlog.
        val five = (421..1200).flatMap { s -> a.onFix(fix(s), null, p.copy(voiceEveryMin = 5)).map { s } }
        assertEquals(listOf(600, 900, 1200), five)
    }

    @Test
    fun routineLinesStayOnTheTakeOffGridWithJitteryFixes() {
        val a = Announcer()
        val p = on.copy(voiceEveryMin = 1)
        a.onEvent(FlightEvent.TakeOff(t0), p)
        val rnd = java.util.Random(7)
        var t = t0
        val at = ArrayList<Long>()
        while (t < t0 + 30 * 60_000L) {
            t += 900 + rnd.nextInt(401) // 0.9 to 1.3 s between fixes
            if (a.onFix(VoiceFix(t, 0.67, 35.5, 2412.0, 1.84f, 10f, 90f, null, FlightPhase.CLIMBING), null, p).isNotEmpty()) at += t - t0
        }
        assertEquals(30, at.size)
        // Each line on the first fix at or after k minutes: never drifting later.
        at.forEachIndexed { i, ms -> assertTrue("$i $ms", ms >= (i + 1) * 60_000L && ms < (i + 1) * 60_000L + 1_300) }
    }

    @Test
    fun nothingWithVoiceOffOrEveryItemOff() {
        assertTrue(fly(Announcer(), Prefs(voice = false), 600).isEmpty())
        val none = on.copy(sayAltitude = false, sayClimb = false, sayGoal = false, sayWind = false)
        assertTrue(fly(Announcer(), none, 600).isEmpty())
        assertTrue(Announcer().onEvent(FlightEvent.ThermalLeft(t0, 400.0, 200, 2.0), Prefs(voice = false)).isEmpty())
    }

    @Test
    fun gainedOnLeavingAThermal() {
        val a = Announcer()
        val say = a.onEvent(FlightEvent.ThermalLeft(t0, 412.0, 200, 2.06), on).single()
        assertEquals("Gained 400", say.text)
        assertEquals(SpeechPriority.EVENT, say.priority)
        assertTrue(a.onEvent(FlightEvent.ThermalLeft(t0, 20.0, 30, 0.6), on).isEmpty())
        assertEquals("Gained 1400", a.onEvent(FlightEvent.ThermalLeft(t0, 412.0, 200, 2.06), on.copy(alt = AltUnit.FT)).single().text)
    }

    @Test
    fun goalWordsAboveAndShort() {
        val m = Units.METRIC
        fun leg(arr: Double?) = Glide.Leg(12_300.0, 90.0, 1500.0, 10.0, 9.0, arr, Glide.Reach.EASY)
        assertEquals("Goal 12 kilometres, arrive 200 above", Announcer.goalWords(m, leg(190.0)))
        assertEquals("Goal 12 kilometres, 200 short", Announcer.goalWords(m, leg(-210.0)))
        assertEquals("Goal 12 kilometres, out of reach", Announcer.goalWords(m, leg(null)))
        // A small shortfall is still short, never "arrive at goal height".
        assertEquals("Goal 12 kilometres, 10 short", Announcer.goalWords(m, leg(-3.0)))
        assertEquals("Goal 12 kilometres, 10 short", Announcer.goalWords(m, leg(-24.0)))
        assertEquals("Goal 12 kilometres, arrive at goal height", Announcer.goalWords(m, leg(12.0)))
    }

    @Test
    fun inReachOfGoalOnceWhenItComesIntoReach() {
        val a = Announcer()
        val goal = Place("Goal", 0.67, 35.6, 1000.0) // about 11 km east
        // Short of the goal for 2 min, then high enough for 3 min, then low again, then high again.
        fun altAt(s: Int) = when (s) { in 1..120 -> 1300.0; in 121..300 -> 3200.0; in 301..400 -> 1300.0; else -> 3200.0 }
        val lines = fly(a, on.copy(sayAltitude = false, sayClimb = false), 700, goal) { fix(it, alt = altAt(it), vario = -1.1f, phase = FlightPhase.GLIDING) }
        val reach = lines.filter { it.second.key == Announcer.KEY_REACH }
        assertEquals(1, reach.size)
        assertEquals(121 + 15, reach.single().first)
        assertEquals("In reach of goal", reach.single().second.text)
        // The routine line carries the goal.
        assertTrue(lines.first { it.second.key == Announcer.KEY_ROUTINE }.second.text.matches(Regex("Goal 1[01] kilometres, \\d+ short")))
    }

    @Test
    fun noReachLineWhenTheGoalWasInReachFromTheStart() {
        val goal = Place("Field", 0.67, 35.51, 1000.0)
        val lines = fly(Announcer(), on, 600, goal) { fix(it, alt = 2000.0, vario = -1.1f, phase = FlightPhase.GLIDING, lon = 35.5) }
        assertTrue(lines.none { it.second.key == Announcer.KEY_REACH })
    }
}
