package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AltMode
import com.paraglidingatlas.garud.data.AltSetup
import com.paraglidingatlas.garud.data.AirspaceLimit
import com.paraglidingatlas.garud.data.AirspaceRef
import com.paraglidingatlas.garud.data.AirspaceUnit
import com.paraglidingatlas.garud.data.Altimeter
import com.paraglidingatlas.garud.data.AltimeterTracker
import com.paraglidingatlas.garud.data.AutoAnchor
import com.paraglidingatlas.garud.data.BaroJoin
import com.paraglidingatlas.garud.data.Grade
import com.paraglidingatlas.garud.data.KnownHeight
import com.paraglidingatlas.garud.data.Preflight
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.record.LineBuffer
import com.paraglidingatlas.garud.record.NmeaVario
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wave 6, Agent A: Bluetooth vario sentences (6.1) and the altimeter setting (6.4). */
class Wave6VarioAltimeterTest {

    private fun nmea(body: String) = "$" + body + "*" + String.format("%02X", NmeaVario.checksum(body))

    // ---------- 6.1 sentences ----------

    @Test
    fun checksumMatchesAKnownLxnavSentence() {
        val r = NmeaVario.parse("\$LXWP0,Y,222.3,1665.5,1.71,,,,,,239,174,10.1*47")
        assertNotNull(r)
        assertEquals(1665.5, r!!.altitudeM!!, 1e-9)
        assertEquals(1.71, r.varioMs!!, 1e-9)
        assertNull(r.pressurePa)
        assertEquals(1665.5, r.stdAltM!!, 1e-9)
    }

    @Test
    fun lk8ex1ReadsPressureClimbAndBattery() {
        val r = NmeaVario.parse(nmea("LK8EX1,89876,99999,-45,29,1071,"))!!
        assertEquals(89876.0, r.pressurePa!!, 1e-9)
        assertNull(r.altitudeM)
        assertEquals(-0.45, r.varioMs!!, 1e-9)
        assertEquals(71, r.batteryPct)
        // 898.76 hPa is 1000 m in the standard atmosphere.
        assertEquals(1000.0, r.stdAltM!!, 0.5)
    }

    @Test
    fun lk8ex1WithoutPressureUsesItsAltitude() {
        val r = NmeaVario.parse(nmea("LK8EX1,999999,1234,150,20,999,"))!!
        assertNull(r.pressurePa)
        assertEquals(1234.0, r.stdAltM!!, 1e-9)
        assertEquals(1.5, r.varioMs!!, 1e-9)
        assertNull(r.batteryPct)
    }

    @Test
    fun pressureWinsOverTheDevicesAltitude() {
        val r = NmeaVario.parse(nmea("LK8EX1,89876,1500,0,20,999,"))!!
        assertEquals(1000.0, r.stdAltM!!, 0.5)
    }

    @Test
    fun blueflyPrsIsHexPascal() {
        val r = NmeaVario.parse("PRS 17CBA")!!
        assertEquals(0x17CBA.toDouble(), r.pressurePa!!, 1e-9)
        assertNull(r.varioMs)
        assertEquals("PRS", r.kind)
        assertNull(NmeaVario.parse("PRS ZZZZ"))
    }

    @Test
    fun xcTracerReadsRawPressureAndClimb() {
        val body = "XCTRC,2026,12,24,10,15,30,50,0.6712,35.5021,2310.0,9.5,180.0,2.35,,,,98870,87"
        val r = NmeaVario.parse(nmea(body))!!
        assertEquals(98870.0, r.pressurePa!!, 1e-9)
        assertEquals(2.35, r.varioMs!!, 1e-9)
        assertEquals(87, r.batteryPct)
    }

    @Test
    fun openvarioPovReadsPressureInHpaAndClimb() {
        val r = NmeaVario.parse("\$POV,P,1018.35,E,1.2,T,23.5*1F")!!
        assertEquals(101835.0, r.pressurePa!!, 1e-6)
        assertEquals(1.2, r.varioMs!!, 1e-9)
        // Climb alone (no pressure) gives no height: not used.
        assertNull(NmeaVario.parse(nmea("POV,E,1.2")))
    }

    @Test
    fun ptas1IsKnotsAndFeetWithOffsets() {
        val r = NmeaVario.parse("\$PTAS1,215,210,6000,50*21")!!
        assertEquals(1.5 * 0.514444, r.varioMs!!, 1e-6)
        assertEquals(4000 * 0.3048, r.altitudeM!!, 1e-6)
    }

    @Test
    fun badChecksumAndGarbageAreRefused() {
        assertNull(NmeaVario.parse("\$LXWP0,Y,222.3,1665.5,1.71,,,,,,239,174,10.1*48"))
        assertNull(NmeaVario.parse("\$LXWP0,Y,222.3,1665.5,1.71*G1"))
        assertNull(NmeaVario.parse("\$GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,*47"))
        assertNull(NmeaVario.parse("hello"))
        assertNull(NmeaVario.parse(""))
        assertNull(NmeaVario.parse(nmea("LK8EX1,abc,def,ghi,,,")))
        // Out of range pressure (a broken sensor) is not believed.
        assertNull(NmeaVario.parse(nmea("LK8EX1,5,99999,0,20,999,")))
        // No checksum at all is accepted, as some devices send.
        assertNotNull(NmeaVario.parse("\$LXWP0,Y,0,850.0,0.4"))
    }

    @Test
    fun linesSplitAcrossPacketsAreJoined() {
        val b = LineBuffer()
        val line = nmea("LK8EX1,89876,99999,-45,29,1071,")
        assertTrue(b.feed(line.substring(0, 7).toByteArray()).isEmpty())
        assertTrue(b.feed(line.substring(7, 20).toByteArray()).isEmpty())
        val out = b.feed((line.substring(20) + "\r\nPRS 17C").toByteArray())
        assertEquals(listOf(line), out)
        assertEquals(listOf("PRS 17CBA"), b.feed("BA\n".toByteArray()))
        assertNotNull(NmeaVario.parse(out[0]))
    }

    @Test
    fun aLostNewlineCostsOnlyTheBrokenSentence() {
        val b = LineBuffer()
        val good = nmea("LXWP0,Y,0,850.0,0.4")
        val out = b.feed(("\$LK8EX1,8987" + good + "\n").toByteArray())
        assertEquals(2, out.size)
        assertNull(NmeaVario.parse(out[0]))
        assertNotNull(NmeaVario.parse(out[1]))
    }

    @Test
    fun binaryGarbageAndOverlongLinesAreDropped() {
        val b = LineBuffer(maxLen = 50)
        assertTrue(b.feed(byteArrayOf(0x01, 0x7F, 0xFF.toByte(), 0x10, '\n'.code.toByte())).isEmpty())
        assertTrue(b.feed(("x".repeat(80) + "\n").toByteArray()).isEmpty())
        assertEquals(listOf("PRS 17CBA"), b.feed("PRS 17CBA\n".toByteArray()))
    }

    // ---------- 6.4 maths ----------

    @Test
    fun pressureToHeightOnTheStandardAtmosphere() {
        assertEquals(0.0, Altimeter.stdAlt(1013.25), 1e-9)
        assertEquals(110.9, Altimeter.stdAlt(1000.0), 0.1)
        assertEquals(1000.0, Altimeter.stdAlt(898.76), 0.5)
        // Round trip.
        assertEquals(2500.0, Altimeter.stdAlt(Altimeter.pressure(2500.0, Altimeter.STD_HPA)), 1e-6)
    }

    @Test
    fun aLowQnhPutsTheSamePressureLower() {
        // At 1000 m pressure altitude on a 1000 hPa day the true height is about 110 m lower.
        val h = Altimeter.heightFromStd(1000.0, 1000.0)
        assertEquals(890.0, h, 3.0)
        assertTrue(Altimeter.heightFromStd(1000.0, 1025.0) > 1000.0)
        assertEquals(1000.0, Altimeter.heightFromStd(1000.0, Altimeter.STD_HPA), 1e-6)
    }

    @Test
    fun qnhFromAKnownHeightRoundTrips() {
        val q = Altimeter.qnhFromStd(2200.0, 2100.0)
        assertTrue(q < Altimeter.STD_HPA)
        assertEquals(2100.0, Altimeter.heightFromStd(2200.0, q), 1e-6)
    }

    @Test
    fun takeoffHeightSetsTheAltimeterOnTheGroundAndKeepsItInTheAir() {
        val t = AltimeterTracker()
        val s = AltSetup(AltMode.TAKEOFF, takeoffM = 2100.0, takeoffLat = 0.67, takeoffLon = 35.5)
        t.reset(s)
        var r = t.onFix(0, 0.67, 35.5, 2150.0, 5f, 2230.0, null, onGround = true, s = s)!!
        assertEquals("TO", r.label)
        assertEquals(2100.0, r.heightM, 1e-6)
        // Take-off, then 500 m of climb on the barometer.
        r = t.onFix(60_000, 0.68, 35.5, 2700.0, 5f, 2730.0, null, onGround = false, s = s)!!
        assertEquals(2600.0, r.heightM, 3.0)
        // Landed lower down: the setting stays (no reset at the landing field).
        r = t.onFix(120_000, 0.70, 35.5, 1300.0, 5f, 1400.0, null, onGround = true, s = s)!!
        assertEquals(2100.0 - 830.0, r.heightM, 10.0)
    }

    @Test
    fun takeoffHeightForAnotherPlaceFallsBackToAuto() {
        val s = AltSetup(AltMode.TAKEOFF, takeoffM = 2100.0, takeoffLat = 0.67, takeoffLon = 35.5)
        assertFalse(Altimeter.takeoffApplies(s, 1.0, 36.0))
        assertTrue(Altimeter.takeoffApplies(s, 0.672, 35.5))
        // Review fix: a height with no place never applies (it would be used at every site).
        assertFalse(Altimeter.takeoffApplies(s.copy(takeoffLat = null, takeoffLon = null), 50.0, 10.0))
        val t = AltimeterTracker(); t.reset(s)
        val r = t.onFix(0, 1.0, 36.0, 500.0, 5f, 480.0, null, true, s)!!
        assertEquals("Auto", r.label)
    }

    @Test
    fun qnhModeUsesTheQnhAndNotGps() {
        val s = AltSetup(AltMode.QNH, qnhHpa = 1000.0, qnhAtMs = 1_000L)
        val t = AltimeterTracker(); t.reset(s)
        val r = t.onFix(2_000L, 0.0, 0.0, 5000.0, 5f, 1000.0, null, true, s)!!
        assertEquals("QNH", r.label)
        assertTrue(r.msl)
        assertEquals(Altimeter.heightFromStd(1000.0, 1000.0), r.heightM, 1e-9)
        assertEquals(1000.0, r.qnhHpa!!, 1e-9)
    }

    @Test
    fun noBarometerShowsGpsHeight() {
        val t = AltimeterTracker()
        val r = t.onFix(0, 0.0, 0.0, 1500.0, 5f, null, 20.0, true, AltSetup(AltMode.QNH))!!
        assertEquals("GPS", r.label)
        assertEquals(1480.0, r.heightM, 1e-9)
        assertNull(r.qnhHpa)
    }

    @Test
    fun autoAnchorsToTheAverageGpsHeightAndIgnoresNoise() {
        val a = AutoAnchor()
        // GPS reads 1500 m ± 8 m noise, the barometer 1400 m steady: the offset is 100 m.
        val noise = doubleArrayOf(8.0, -6.0, 3.0, -8.0, 5.0, -2.0, 7.0, -7.0, 1.0, -1.0)
        for (i in 0..60) a.add(i * 1000L, 1500.0 + noise[i % noise.size], 4f, 1400.0, onGround = true)
        assertTrue(a.complete)
        assertEquals(100.0, a.offset!!, 1.0)
        // Poor fixes are not used.
        val b = AutoAnchor()
        for (i in 0..60) b.add(i * 1000L, 1600.0, 40f, 1400.0, onGround = true)
        assertNull(b.offset)
    }

    @Test
    fun autoIsSetAgainOnlyOnTheGround() {
        val a = AutoAnchor()
        for (i in 0..60) a.add(i * 1000L, 1500.0, 4f, 1400.0, true)
        assertEquals(100.0, a.offset!!, 1e-9)
        // In the air GPS drifts 40 m: the anchor does not move.
        for (i in 61..200) a.add(i * 1000L, 1540.0 + i, 4f, 1400.0 + i, false)
        assertEquals(100.0, a.offset!!, 1e-9)
        // Landed: a new full minute on the ground sets it again.
        for (i in 201..262) a.add(i * 1000L, 1620.0, 4f, 1500.0, true)
        assertEquals(120.0, a.offset!!, 1e-9)
    }

    @Test
    fun autoStartedInTheAirStillAnchorsOnce() {
        val a = AutoAnchor()
        for (i in 0..60) a.add(i * 1000L, 2000.0, 4f, 1950.0, false)
        assertTrue(a.complete)
        assertEquals(50.0, a.offset!!, 1e-9)
    }

    @Test
    fun autoHeightFollowsTheBarometerAndTakesOffTheGeoid() {
        val t = AltimeterTracker()
        val s = AltSetup()
        t.reset(s)
        for (i in 0..60) t.onFix(i * 1000L, 0.0, 0.0, 1500.0, 4f, 1400.0, 30.0, true, s)
        // Climbed 300 m on the barometer while GPS reads 20 m high: the barometer is believed.
        val r = t.onFix(100_000, 0.0, 0.0, 1820.0, 4f, 1700.0, 30.0, false, s)!!
        assertEquals("Auto", r.label)
        assertTrue(r.msl)
        assertEquals(1770.0, r.heightM, 1e-6) // 1700 + 100 - 30
        // Its QNH puts the pressure at that height.
        assertEquals(1770.0, Altimeter.heightFromStd(1700.0, r.qnhHpa!!), 1e-6)
        assertEquals(1470.0, t.heightOf(1500.0, 1400.0, 30.0)!!, 1e-6)
    }

    @Test
    fun switchingSensorsKeepsTheHeightContinuous() {
        val j = BaroJoin()
        assertEquals(1000.0, j.join(1000.0, 0.0, 1, 0), 1e-9) // starts on the vario: pure pressure altitude
        assertEquals(1010.0, j.join(1010.0, 2.0, 1, 1000), 1e-9)
        // The vario goes quiet; 3 s later the phone reads 30 m apart.
        assertEquals(1016.0, j.join(980.0, 0.0, 0, 4000), 1e-9)
        assertEquals(1026.0, j.join(990.0, 0.0, 0, 5000), 1e-9)
        j.reset()
        assertEquals(990.0, j.join(990.0, 0.0, 0, 6000), 1e-9)
    }

    @Test
    fun flightLevelsGetTheirTrueHeightFromTheQnh() {
        val fl95 = AirspaceLimit(95.0, AirspaceUnit.FL, AirspaceRef.STD)
        assertEquals(fl95.metres, fl95.mslM(null)!!, 1e-9)
        // On a low pressure day FL 95 sits lower than 2896 m.
        assertTrue(fl95.mslM(null, 995.0)!! < fl95.metres - 100)
        val msl = AirspaceLimit(1500.0, AirspaceUnit.M, AirspaceRef.MSL)
        assertEquals(1500.0, msl.mslM(null, 995.0)!!, 1e-9)
    }

    @Test
    fun nearestKnownHeightWithin500m() {
        val known = listOf(KnownHeight("Iten", 0.6700, 35.5000, 2350.0), KnownHeight("Far", 0.70, 35.5, 2000.0),
            KnownHeight("No height", 0.6701, 35.5, Double.NaN))
        assertEquals("Iten", Altimeter.nearest(0.6720, 35.5, known)?.name)
        assertNull(Altimeter.nearest(0.68, 35.5, known))
    }

    @Test
    fun qnhAgeAndOpenMeteoAnswer() {
        val now = 10 * 3_600_000L
        assertEquals("2 h old", Altimeter.age(now - 2 * 3_600_000L, now))
        assertEquals("35 min old", Altimeter.age(now - 35 * 60_000L, now))
        assertEquals("old (8 h)", Altimeter.age(now - 8 * 3_600_000L, now))
        assertEquals("", Altimeter.age(0, now))
        assertEquals(1009.4, Altimeter.parseQnh("""{"current":{"time":"2026-12-24T10:00","interval":900,"pressure_msl":1009.4}}""")!!, 1e-9)
        assertNull(Altimeter.parseQnh("""{"current":{"pressure_msl":12}}"""))
        assertNull(Altimeter.parseQnh("not json"))
        assertTrue(Altimeter.qnhUrl(0.67, 35.5).contains("current=pressure_msl"))
    }

    @Test
    fun preflightRows() {
        val now = 10 * 3_600_000L
        assertEquals(Grade.GREEN, Preflight.vario("", null, false).grade)
        assertEquals("XC Tracer connected", Preflight.vario("XC Tracer", "XC Tracer", true).line)
        assertEquals("XC Tracer not connected, phone barometer", Preflight.vario("XC Tracer", null, false).line)
        assertEquals(Grade.AMBER, Preflight.vario("XC Tracer", "XC Tracer", false).grade)
        val q = Preflight.altimeter(AltSetup(AltMode.QNH, qnhHpa = 1009.0), now - 2 * 3_600_000L, now, "", true)
        assertEquals("QNH 1009, 2 h old", q.line)
        assertEquals(Grade.GREEN, q.grade)
        assertEquals(Grade.AMBER, Preflight.altimeter(AltSetup(AltMode.QNH, qnhHpa = 1009.0), now - 7 * 3_600_000L, now, "", true).grade)
        assertEquals(Grade.AMBER, Preflight.altimeter(AltSetup(AltMode.TAKEOFF), 0, now, "", true).grade)
        assertEquals("Take-off 2350 m (Iten)", Preflight.altimeter(AltSetup(AltMode.TAKEOFF, takeoffM = 2350.0), 0, now, "Iten", true).line)
        assertEquals(Grade.GREEN, Preflight.altimeter(AltSetup(), 0, now, "", true).grade)
        assertEquals(Grade.AMBER, Preflight.altimeter(AltSetup(AltMode.QNH), now, now, "", false).grade)
    }

    @Test
    fun settingsRoundTrip() {
        val p = Prefs(extVarioAddress = "AA:BB", extVarioName = "XC Tracer", extVarioClassic = true, altMode = AltMode.TAKEOFF,
            qnhHpa = 1009.5, qnhAtMs = 1_766_570_000_000L, qnhFromWeb = true, takeoffHeightM = 2350.0, takeoffName = "Iten",
            takeoffLat = 0.67, takeoffLon = 35.5)
        val back = Prefs.fromMap(p.toMap().filterValues { it != null })
        assertEquals(p.extVarioAddress, back.extVarioAddress)
        assertEquals(p.extVarioName, back.extVarioName)
        assertEquals(p.extVarioClassic, back.extVarioClassic)
        assertEquals(p.altMode, back.altMode)
        assertEquals(p.qnhHpa, back.qnhHpa, 1e-9)
        assertEquals(p.qnhAtMs, back.qnhAtMs)
        assertEquals(p.qnhFromWeb, back.qnhFromWeb)
        assertEquals(p.takeoffHeightM, back.takeoffHeightM)
        assertEquals(p.takeoffName, back.takeoffName)
        assertEquals(p.takeoffLat, back.takeoffLat)
        assertEquals(p.takeoffLon, back.takeoffLon)
        // Nonsense values fall back.
        val bad = Prefs.fromMap(mapOf("set.qnh" to "5", "set.altMode" to "MOON", "set.toHeight" to "99999"))
        assertEquals(Altimeter.STD_HPA, bad.qnhHpa, 1e-9)
        assertEquals(AltMode.AUTO, bad.altMode)
        assertNull(bad.takeoffHeightM)
    }
}
