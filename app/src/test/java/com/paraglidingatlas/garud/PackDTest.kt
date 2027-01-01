package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AirColumn
import com.paraglidingatlas.garud.data.Airspace
import com.paraglidingatlas.garud.data.AirspaceLimit
import com.paraglidingatlas.garud.data.AirspaceOptions
import com.paraglidingatlas.garud.data.AirspaceRef
import com.paraglidingatlas.garud.data.AirspaceTypes
import com.paraglidingatlas.garud.data.AirspaceUnit
import com.paraglidingatlas.garud.data.AirspaceVertical
import com.paraglidingatlas.garud.data.AirspaceWarner
import com.paraglidingatlas.garud.data.Armed
import com.paraglidingatlas.garud.data.BoxValue
import com.paraglidingatlas.garud.data.ExitWhy
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.FlightTally
import com.paraglidingatlas.garud.data.Grade
import com.paraglidingatlas.garud.data.SoundGuard
import com.paraglidingatlas.garud.data.SoundIssue
import com.paraglidingatlas.garud.data.Wind
import com.paraglidingatlas.garud.data.WindLevel
import com.paraglidingatlas.garud.data.WindTrust
import com.paraglidingatlas.garud.ui.BoxInputs
import com.paraglidingatlas.garud.ui.BoxTone
import com.paraglidingatlas.garud.ui.Units
import com.paraglidingatlas.garud.ui.boxText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pack D (chat 33): trust in the air. */
class PackDTest {
    // ---------- the silent vario ----------

    @Test fun aVarioThatCannotBeHeardIsNamed() {
        assertNull(SoundGuard.check(true, 12, 15))
        assertEquals(SoundIssue.MUTED_IN_GARUD, SoundGuard.check(false, 15, 15))
        assertEquals(SoundIssue.VOLUME_OFF, SoundGuard.check(true, 0, 15))
        assertEquals(SoundIssue.VOLUME_LOW, SoundGuard.check(true, 7, 15))
        assertNull(SoundGuard.check(true, 8, 15))
        assertNull(SoundGuard.check(true, 0, 0)) // a phone that reports no volume range
        assertNull(SoundGuard.check(false, 0, 15, external = true))
        assertEquals(13, SoundGuard.target(15))
        assertEquals(1, SoundGuard.target(1))
        assertEquals("Media volume is at 20%. You may not hear lift in the wind.", SoundGuard.line(SoundIssue.VOLUME_LOW, 3, 15))
        assertEquals("Turn it up", SoundGuard.action(SoundIssue.VOLUME_LOW))
        assertEquals("Switch it on", SoundGuard.action(SoundIssue.MUTED_IN_GARUD))
        assertEquals(Grade.GREEN, SoundGuard.row(null, 12, 15).grade)
        val row = SoundGuard.row(SoundIssue.VOLUME_OFF, 0, 15)
        assertEquals(Grade.AMBER, row.grade) // never red: flying silent is allowed
        assertEquals("Phone volume is at zero: turn it up", row.line)
    }

    // ---------- the wind ----------

    @Test fun theWindSaysWhenItIsTooMuch() {
        assertEquals(WindLevel.FINE, WindTrust.level(5.0, 38.0))
        assertEquals(WindLevel.STRONG, WindTrust.level(8.0, 38.0))
        assertEquals(WindLevel.TOO_STRONG, WindTrust.level(10.6, 38.0)) // 38.2 km/h against a 38 km/h trim
        assertEquals(WindLevel.TOO_STRONG, WindTrust.level(7.0, 25.0))  // a slow wing: too much before "strong"
        assertNull(WindTrust.word(WindLevel.FINE))
        val u = Units()
        val fine = boxText(BoxValue.WIND, BoxInputs(wind = Wind(3.0, 0.0, 0), trimKmh = 38.0), u)
        assertEquals(BoxTone.NORMAL, fine.tone)
        assertEquals("from W", fine.note)
        val strong = boxText(BoxValue.WIND, BoxInputs(wind = Wind(9.0, 0.0, 0), trimKmh = 38.0), u)
        assertEquals(BoxTone.SINK, strong.tone)
        assertEquals("from W · strong", strong.note)
        val over = boxText(BoxValue.WIND, BoxInputs(wind = Wind(0.0, -12.0, 0), trimKmh = 38.0), u)
        assertEquals(BoxTone.ALARM, over.tone)
        assertEquals("from N · over trim speed", over.note)
        assertEquals(BoxTone.MUTED, boxText(BoxValue.WIND, BoxInputs(), u).tone) // nothing shown before a circle
    }

    // ---------- why Android stopped the app ----------

    @Test fun theStopHasAReasonAndAnAdvice() {
        val low = ExitWhy.message(false, ExitWhy.LOW_MEMORY)
        assertTrue(low.startsWith("Recovered a flight that was cut short. Android stopped Garud because the phone ran low on memory."))
        assertTrue(low.endsWith("Open Settings, Battery guide, so it does not happen again."))
        val user = ExitWhy.message(true, ExitWhy.USER_REQUESTED)
        assertTrue(user.startsWith("Recording resumed after Android stopped it. Garud was closed from"))
        assertFalse(user.contains("Battery guide"))
        assertTrue(ExitWhy.message(false, ExitWhy.CRASH).contains("fault in Garud"))
        // An old Android gives no reason: the advice is still given.
        assertEquals("Recovered a flight that was cut short. Open Settings, Battery guide, so it does not happen again.", ExitWhy.message(false, null))
        assertNull(ExitWhy.line(1))
    }

    // ---------- a drive is not a flight ----------

    @Test fun aDriveIsToldOnlyWithTheGroundKnown() {
        assertTrue(Armed.isDrive(fixes = 600, aglFixes = 590, maxAglM = 22.0, fastMs = 120_000))
        assertFalse(Armed.isDrive(600, 590, 22.0, 10_000))   // never fast: a walk, or ground handling
        assertFalse(Armed.isDrive(600, 590, 180.0, 120_000)) // high above the ground: flying
        assertFalse(Armed.isDrive(600, 100, 22.0, 120_000))  // ground mostly unknown: nothing is said
        assertFalse(Armed.isDrive(600, 0, 0.0, 120_000))     // no saved terrain at all
        assertFalse(Armed.isDrive(30, 30, 5.0, 40_000))      // too little to judge
    }

    // ---------- the airspace above and below ----------

    private fun square(id: String, floor: AirspaceLimit, top: AirspaceLimit) = Airspace(
        id, "Test $id", AirspaceTypes.RESTRICTED, 8,
        listOf(doubleArrayOf(60.0, 10.0), doubleArrayOf(60.0, 10.2), doubleArrayOf(60.1, 10.2), doubleArrayOf(60.1, 10.0), doubleArrayOf(60.0, 10.0)), floor, top
    )
    private fun msl(m: Double) = AirspaceLimit(m, AirspaceUnit.M, AirspaceRef.MSL)

    @Test fun theColumnListsWhatIsOverAndUnderThePilot() {
        val tma = square("tma", msl(1500.0), msl(3000.0))
        val low = square("low", AirspaceLimit(0.0, AirspaceUnit.M, AirspaceRef.GND), msl(600.0))
        val o = AirspaceOptions()
        val bands = AirColumn.at(60.05, 10.1, 1200.0, 300.0, listOf(tma, low), o)
        assertEquals(2, bands.size)
        assertEquals("Test tma", AirColumn.above(bands)!!.name)
        assertEquals("Test low", AirColumn.below(bands)!!.name)
        assertNull(AirColumn.inside(bands))
        assertEquals("Test tma starts 300 m above you · Test low ends 600 m below you", AirColumn.note(bands, 1200.0) { "${it.toInt()} m" })
        // Outside the polygon: nothing.
        assertTrue(AirColumn.at(61.0, 10.1, 1200.0, 300.0, listOf(tma, low), o).isEmpty())
        // Inside the band.
        val inside = AirColumn.at(60.05, 10.1, 2000.0, 300.0, listOf(tma), o)
        assertEquals(AirspaceVertical.INSIDE, inside.single().where)
        assertEquals("Inside Test tma", AirColumn.note(inside, 2000.0) { "" })
        // Switched off for today: left out.
        assertTrue(AirColumn.at(60.05, 10.1, 1200.0, 300.0, listOf(tma), o.copy(off = setOf("tma"))).isEmpty())
        // The box.
        val u = Units()
        val box = boxText(BoxValue.AIR_STRIP, BoxInputs(hasFix = true, altM = 1200.0, airBands = bands), u)
        assertEquals("300", box.value)
        assertEquals(BoxTone.NORMAL, box.tone)
        assertEquals(BoxTone.WARN, boxText(BoxValue.AIR_STRIP, BoxInputs(hasFix = true, altM = 1400.0, airBands = bands), u).tone)
        assertEquals(BoxTone.MUTED, boxText(BoxValue.AIR_STRIP, BoxInputs(), u).tone)
        assertEquals("Clear", boxText(BoxValue.AIR_STRIP, BoxInputs(hasFix = true, altM = 1200.0, airBands = emptyList()), u).value)
        assertTrue(BoxValue.AIR_STRIP.chart)
    }

    @Test fun theWarningSaysWhatToDo() {
        val tma = square("tma", msl(1500.0), msl(3000.0))
        val o = AirspaceOptions()
        assertEquals("stay below 1500 m", AirColumn.advice(tma, 1300.0, 300.0, o)) // the rule; the warner leaves it out under an airspace
        assertEquals("stay below 1500 metres", AirColumn.advice(tma, 1300.0, 300.0, o, spoken = true))
        assertEquals("you are above it, stay above 3000 m", AirColumn.advice(tma, 3200.0, 300.0, o))
        assertEquals("descend below 1500 m to pass under", AirColumn.advice(tma, 1650.0, 300.0, o))
        assertEquals("turn away", AirColumn.advice(tma, 2400.0, 300.0, o))      // too far down to the base
        assertEquals("turn away", AirColumn.advice(tma, 1650.0, 1350.0, o))     // no room under it
        val ground = square("ctr", AirspaceLimit(0.0, AirspaceUnit.M, AirspaceRef.GND), msl(900.0))
        assertEquals("turn away", AirColumn.advice(ground, 700.0, 300.0, o))
        // In the warner's own words, a kilometre before the edge.
        val alerts = AirspaceWarner().onFix(0, 60.05, 9.985, 1650.0, 300.0, listOf(tma), o)
        assertEquals(1, alerts.size)
        assertTrue(alerts[0].text, alerts[0].text.endsWith("descend below 1500 m to pass under"))
        assertTrue(alerts[0].spoken, alerts[0].spoken.endsWith("descend below 1500 metres to pass under"))
    }

    // ---------- climb by height ----------

    @Test fun theTallyKeepsTheClimbOfEachBand() {
        val t = FlightTally()
        var alt = 1000.0
        var now = t.onFix(0, alt, FlightPhase.CLIMBING, null)
        for (s in 1..100) { alt += 2.0; now = t.onFix(s * 1000L, alt, FlightPhase.CLIMBING, null) }
        // 1000 to 1200 m in 100 s: 2 m/s in the 1000 m band.
        assertEquals(2.0, now.climbs.getValue(1000), 0.05)
        // Gliding adds nothing.
        for (s in 101..160) { alt -= 1.0; now = t.onFix(s * 1000L, alt, FlightPhase.GLIDING, null) }
        assertEquals(2.0, now.climbs.getValue(1000), 0.05)
        // A band needs ten seconds of circling before it is shown.
        val short = FlightTally()
        for (s in 0..5) now = short.onFix(s * 1000L, 500.0 + s, FlightPhase.CLIMBING, null)
        assertTrue(now.climbs.isEmpty())
        t.reset()
        assertTrue(t.onFix(0, 1000.0, FlightPhase.CLIMBING, null).climbs.isEmpty())
    }
}
