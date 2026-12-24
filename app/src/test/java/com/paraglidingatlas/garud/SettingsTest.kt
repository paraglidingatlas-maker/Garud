package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AltUnit
import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.ClimbUnit
import com.paraglidingatlas.garud.data.DistUnit
import com.paraglidingatlas.garud.data.Polar
import com.paraglidingatlas.garud.data.PolarPoint
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.SpeedUnit
import com.paraglidingatlas.garud.data.Wing
import com.paraglidingatlas.garud.ui.Units
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {

    private val generic = Polar.GENERIC

    @Test
    fun polarPassesThroughItsThreePoints() {
        assertEquals(1.0, generic.sink(32.0), 1e-9)
        assertEquals(1.15, generic.sink(38.0), 1e-9)
        assertEquals(2.1, generic.sink(52.0), 1e-9)
        assertEquals(1.15, generic.trimSink, 1e-9)
    }

    @Test
    fun genericBestGlideIsAboutNineToTen() {
        val (v, ratio) = generic.bestGlide
        assertTrue("speed $v", v in 36.0..40.0)
        assertTrue("ratio $ratio", ratio in 9.0..10.0)
    }

    @Test
    fun minSinkStaysInsideThePolar() {
        // The fitted parabola bottoms out below 32 km/h, where the polar has no data.
        val (v, s) = generic.minSink
        assertEquals(32.0, v, 1e-9)
        assertEquals(1.0, s, 1e-9)
    }

    @Test
    fun macCreadyZeroInStillAirIsBestGlide() {
        assertEquals(generic.bestGlide.first, generic.speedToFly(0.0, 0.0, 0.0), 1e-9)
    }

    @Test
    fun higherMacCreadyFliesFaster() {
        val s0 = generic.speedToFly(0.0, 0.0, 0.0)
        val s1 = generic.speedToFly(1.0, 0.0, 0.0)
        val s2 = generic.speedToFly(2.0, 0.0, 0.0)
        assertTrue(s1 > s0 && s2 > s1)
    }

    @Test
    fun headwindAndSinkingAirRaiseTheSpeed() {
        val still = generic.speedToFly(0.0, 0.0, 0.0)
        assertTrue(generic.speedToFly(0.0, 0.0, 15.0) > still)
        assertTrue(generic.speedToFly(0.0, 1.0, 0.0) > still)
        // A tailwind and rising air slow it down, but never below the polar.
        assertTrue(generic.speedToFly(0.0, 0.0, -15.0) < still)
        assertTrue(generic.speedToFly(0.0, -2.0, -30.0) >= generic.minKmh)
    }

    @Test
    fun speedToFlyIsClampedToThePolar() {
        assertEquals(52.0, generic.speedToFly(6.0, 3.0, 40.0), 1e-9)
        assertEquals(32.0, generic.speedToFly(0.0, -3.0, -40.0), 1e-9)
    }

    @Test
    fun heavierWingLoadFliesFasterAtTheSameGlide() {
        val heavy = Polar(Polar.GENERIC_MIN_SINK, Polar.GENERIC_TRIM, Polar.GENERIC_FULL_BAR, weightKg = 121.0, referenceKg = 100.0)
        assertEquals(1.1, heavy.load, 1e-9)
        assertEquals(generic.bestGlide.first * 1.1, heavy.bestGlide.first, 1e-6)
        assertEquals(generic.bestGlide.second, heavy.bestGlide.second, 1e-6)
        assertEquals(1.0, Prefs().polar().load, 1e-9) // reference defaults to the pilot's own weight
    }

    @Test
    fun badPolarPointsFallBackToGeneric() {
        val p = Prefs(wing = Wing(generic = false, trimKmh = 60.0))
        assertFalse(p.wing.polarValid)
        assertEquals(generic.bestGlide.second, p.polar().bestGlide.second, 1e-9)
        // A flat line still gives an answer inside the range.
        val flat = Polar(PolarPoint(30.0, 1.0), PolarPoint(40.0, 1.5), PolarPoint(50.0, 2.0))
        assertTrue(flat.speedToFly(0.0, 0.0, 0.0) in 30.0..50.0)
    }

    @Test
    fun prefsSurviveStorage() {
        val p = Prefs(
            alt = AltUnit.FT, climb = ClimbUnit.FPM, speed = SpeedUnit.KT, dist = DistUnit.MI,
            wing = Wing("Advance", "Iota 2", "26", Cert.EN_C, generic = false, hoursOffset = 112.5, trimKmh = 39.0, referenceKg = 100.0),
            bodyKg = 72.0, restingHr = 54, maxHr = null, birthYear = 1985, voice = true, voiceEveryMin = 5,
            sayWind = true, drinkOn = true, drinkEveryMin = 30, retrieveName = "Joseph", retrieveNumber = "+254700000000",
            demo = false, dark = true, varioSound = false
        )
        // As SharedPreferences hands them back: nulls are simply missing.
        val stored = p.toMap().filterValues { it != null }
        assertEquals(p, Prefs.fromMap(stored))
    }

    @Test
    fun oldKeysAreReadAndUnknownValuesFallBack() {
        // A phone that only ever saved the three old switches.
        val old = mapOf("demoMode" to false, "bentoDark" to true, "varioSound" to false, "places" to "[]")
        val p = Prefs.fromMap(old)
        assertFalse(p.demo)
        assertTrue(p.dark)
        assertFalse(p.varioSound)
        assertTrue(p.wing.generic)
        assertEquals(80.0, p.bodyKg, 0.0)
        // Damaged values do not crash and do not stick.
        val bad = Prefs.fromMap(mapOf("set.alt" to "YARDS", "set.bodyKg" to "heavy", "set.voiceEvery" to 7))
        assertEquals(AltUnit.M, bad.alt)
        assertEquals(80.0, bad.bodyKg, 0.0)
        assertEquals(2, bad.voiceEveryMin)
    }

    @Test
    fun unitsConvert() {
        val m = Units.METRIC
        assertEquals("2 350", m.alt(2350.0))
        assertEquals("+2.1", m.climb(2.1f))
        assertEquals("38", m.speed(38 / 3.6))
        assertEquals("12.4", m.dist(12_400.0))
        assertEquals("+96 m/min", m.perMinute(1.6))

        val imp = Units(AltUnit.FT, ClimbUnit.FPM, SpeedUnit.MPH, DistUnit.MI)
        assertEquals("1 000", imp.alt(304.8))
        assertEquals("+3.9", imp.climb(2f))          // 394 ft/min, in hundreds
        assertEquals("22", imp.speed(10.0))          // 10 m/s is 22.4 mph
        assertEquals("1.0", imp.dist(1609.344))
        assertEquals("−197 ft/min", imp.perMinute(-1.0))
        assertEquals("19", Units(speedUnit = SpeedUnit.KT).speed(10.0))
        assertEquals("328 ft", imp.height(-100.0))
    }

    // Wave 5, R1: demo mode and the welcome cards, old install against new install.
    @Test
    fun newInstallStartsWithDemoOffAndTheWelcome() {
        val p = Prefs.fromMap(emptyMap<String, Any>())
        assertFalse(p.demo)
        assertFalse(p.welcomeDone)
        assertTrue(p.preflightCheck)
    }

    @Test
    fun oldInstallKeepsDemoOnAndSkipsTheWelcome() {
        val p = Prefs.fromMap(mapOf(Prefs.KEY_SAMPLES_OFFERED to true))
        assertTrue(p.demo)
        assertTrue(p.welcomeDone)
        // A pilot who had switched demo off keeps it off.
        assertFalse(Prefs.fromMap(mapOf(Prefs.KEY_SAMPLES_OFFERED to true, Prefs.KEY_DEMO to false)).demo)
    }

    @Test
    fun oncePinnedANewInstallStaysNewWhenTheMarkerIsWritten() {
        // Settings.load writes demo and welcome on the first load; the home screen writes the marker afterwards.
        val first = mapOf(Prefs.KEY_DEMO to false, "set.welcomeDone" to false)
        val later = Prefs.fromMap(first + (Prefs.KEY_SAMPLES_OFFERED to true))
        assertFalse(later.demo)
        assertFalse(later.welcomeDone)
        val done = Prefs.fromMap(first + (Prefs.KEY_SAMPLES_OFFERED to true) + ("set.welcomeDone" to true))
        assertTrue(done.welcomeDone)
    }
}
