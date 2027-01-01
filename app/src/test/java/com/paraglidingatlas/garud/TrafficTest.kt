package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AircraftKind
import com.paraglidingatlas.garud.data.BoxValue
import com.paraglidingatlas.garud.data.FlarmNmea
import com.paraglidingatlas.garud.data.FlarmOwn
import com.paraglidingatlas.garud.data.FlarmStatus
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.Traffic
import com.paraglidingatlas.garud.data.TrafficList
import com.paraglidingatlas.garud.data.TrafficNow
import com.paraglidingatlas.garud.data.TrafficWarner
import com.paraglidingatlas.garud.record.NmeaVario
import com.paraglidingatlas.garud.ui.BoxInputs
import com.paraglidingatlas.garud.ui.BoxTone
import com.paraglidingatlas.garud.ui.Units
import com.paraglidingatlas.garud.ui.boxText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 15: the traffic sentences of FLARM's data port specification (FTD-012), the list, the alarm and the box. */
class TrafficTest {
    /** A sentence with its checksum worked out, as a device would send it. */
    private fun sum(body: String) = "$" + body + "*" + String.format("%02X", NmeaVario.checksum(body))

    private fun aircraft(line: String) = (FlarmNmea.parse(line) as FlarmNmea.Aircraft).target
    private fun status(line: String) = (FlarmNmea.parse(line) as FlarmNmea.Status).status

    // The examples of the specification (FTD-012, 7.18). It prints them without the checksum digits: worked out here.
    // The two with digits are from SoftRF's documentation, as that device sends them.

    @Test fun specExamplesAsSent() {
        assertEquals("\$PFLAU,3,1,2,1,2,-30,2,-32,755*56", sum("PFLAU,3,1,2,1,2,-30,2,-32,755"))
        assertEquals("\$PFLAU,2,1,1,1,0,,0,,,*4D", sum("PFLAU,2,1,1,1,0,,0,,,"))
        assertEquals("\$PFLAU,2,1,2,1,1,-45,2,50,75,1A304C*62", sum("PFLAU,2,1,2,1,1,-45,2,50,75,1A304C"))
        assertEquals("\$PFLAA,0,-1234,1234,220,2,DD8F12,180,,30,-1.4,1*19", sum("PFLAA,0,-1234,1234,220,2,DD8F12,180,,30,-1.4,1"))
    }

    @Test fun alertZoneTypeIsHex() {
        val s = status("\$PFLAU,2,1,2,1,1,0,41,0,0,A25703*38")
        assertEquals(0x41, s.alarmType); assertEquals(1, s.alarm); assertEquals("A25703", s.id)
        assertFalse(TrafficWarner().shouldWarn(s, 0)) // an alert zone is not said as traffic
    }

    @Test fun softRfSentences() {
        // A call sign after the identity, and a climb written "00000.0".
        val t = aircraft("\$PFLAA,3,0,0,0,2,C5D804!OGN_C5D804,0,,0,00000.0,1*60")
        assertEquals(3, t.alarm); assertEquals("C5D804", t.id); assertEquals(AircraftKind.GLIDER, t.kind); assertEquals(0.0, t.climbMs!!, 0.0)
        assertEquals(3, status("\$PFLAU,1,1,2,1,3,-30,2,0,0*4E").alarm)
        // A FANET glider from SoftRF comes with identity type 3, which the specification does not list.
        assertEquals(3, aircraft(sum("PFLAA,0,300,-200,45,3,11AB3F!FAN_11AB3F,90,,9,1.2,7")).idType)
    }

    @Test fun specStatusWithAlarm() {
        // "3 other aircraft received, transmitting, GPS moving, power OK, an important alarm 30° to the left, 32 m below, 755 m away"
        val s = status(sum("PFLAU,3,1,2,1,2,-30,2,-32,755"))
        assertEquals(3, s.rx); assertTrue(s.tx); assertEquals(2, s.gps); assertTrue(s.powerOk)
        assertEquals(2, s.alarm); assertEquals(-30, s.relBearingDeg); assertEquals(2, s.alarmType)
        assertEquals(-32.0, s.aboveM!!, 0.0); assertEquals(755.0, s.distM!!, 0.0)
    }

    @Test fun specStatusWithNothingNear() {
        val s = status(sum("PFLAU,2,1,1,1,0,,0,,,"))
        assertEquals(2, s.rx); assertEquals(0, s.alarm); assertNull(s.relBearingDeg); assertNull(s.distM); assertNull(s.aboveM)
    }

    @Test fun specStatusWithIdentity() {
        val s = status(sum("PFLAU,2,1,2,1,1,-45,2,50,75,1A304C"))
        assertEquals(1, s.alarm); assertEquals("1A304C", s.id); assertEquals(75.0, s.distM!!, 0.0)
    }

    @Test fun specAircraft() {
        // "No alarm; 1234 m south and 1234 m east, 220 m above; FLARM identity DD8F12; heading south at 30 m/s, sinking 1.4 m/s; a glider"
        val t = aircraft(sum("PFLAA,0,-1234,1234,220,2,DD8F12,180,,30,-1.4,1"))
        assertEquals(0, t.alarm); assertEquals(-1234.0, t.northM, 0.0); assertEquals(1234.0, t.eastM!!, 0.0)
        assertEquals(220.0, t.aboveM, 0.0); assertEquals(2, t.idType); assertEquals("DD8F12", t.id)
        assertEquals(180, t.trackDeg); assertEquals(30.0, t.speedMs!!, 0.0); assertEquals(-1.4, t.climbMs!!, 0.0)
        assertEquals(AircraftKind.GLIDER, t.kind)
        assertEquals(135.0, t.bearingDeg!!, 0.01); assertEquals(1745.1, t.distM, 0.1)
    }

    @Test fun aircraftWithoutPositionKeepsOnlyItsDistance() {
        // A transponder heard without a position: RelativeNorth is the distance, RelativeEast and Track are empty.
        val t = aircraft(sum("PFLAA,0,4200,,310,1,4B1A2C,,,,,8"))
        assertFalse(t.directional); assertEquals(4200.0, t.distM, 0.0); assertNull(t.bearingDeg); assertNull(t.trackDeg)
        assertEquals(AircraftKind.PLANE, t.kind)
    }

    @Test fun paragliderHangGliderAndNoTrack() {
        assertEquals(AircraftKind.PARAGLIDER, aircraft(sum("PFLAA,0,300,-200,45,2,11AB3F,90,,9,1.2,7")).kind)
        assertEquals(AircraftKind.HANG_GLIDER, aircraft(sum("PFLAA,0,300,-200,45,2,11AB3F,90,,9,1.2,6")).kind)
        assertEquals(AircraftKind.BALLOON, aircraft(sum("PFLAA,0,300,-200,45,2,11AB3F,90,,9,1.2,B")).kind)
        val hidden = aircraft(sum("PFLAA,0,300,-200,45,0,,90,,9,1.2,7,1"))
        assertTrue(hidden.noTrack); assertEquals("", hidden.id)
        // The newer fields after NoTrack (source and signal strength) are read past.
        assertEquals("11AB3F", aircraft(sum("PFLAA,0,300,-200,45,2,11AB3F,90,,9,1.2,7,0,0,-62.5")).id)
        // A call sign some devices add after the identity is dropped.
        assertEquals("11AB3F", aircraft(sum("PFLAA,0,300,-200,45,2,11AB3F!D-1234,90,,9,1.2,7")).id)
    }

    @Test fun badLinesAreRefused() {
        assertNull(FlarmNmea.parse("\$PFLAA,0,-1234,1234,220,2,DD8F12,180,,30,-1.4,1*00")) // wrong checksum
        assertNull(FlarmNmea.parse(sum("PFLAA,7,-1234,1234,220,2,DD8F12,180,,30,-1.4,1"))) // alarm level out of range
        assertNull(FlarmNmea.parse(sum("PFLAA,0,,1234,220,2,DD8F12,180,,30,-1.4,1"))) // no distance
        assertNull(FlarmNmea.parse(sum("PFLAA,0,-1234,1234"))) // cut short
        assertNull(FlarmNmea.parse(sum("PFLAU,2,1"))); assertNull(FlarmNmea.parse(sum("LK8EX1,99860,99999,-14,21,1090")))
        assertNull(FlarmNmea.parse("")); assertNull(FlarmNmea.parse("PRS 18A2B"))
    }

    @Test fun ownPositionFromGga() {
        val o = (FlarmNmea.parse(sum("GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,")) as FlarmNmea.Own).own
        assertEquals(48.1173, o.lat, 0.0001); assertEquals(11.516667, o.lon, 0.0001); assertEquals(545.4, o.altM!!, 0.0)
        assertNotNull(FlarmNmea.parse(sum("GNGGA,123519,3359.000,S,15112.500,W,1,08,0.9,12.0,M,,M,,")))
        assertNull(FlarmNmea.parse(sum("GPGGA,123519,,,,,0,00,,,M,,M,,"))) // no fix
    }

    @Test fun listPlacesAgesAndSorts() {
        val l = TrafficList()
        val t0 = 1_000_000L
        l.on(FlarmNmea.parse(sum("GPGGA,123519,4600.000,N,00800.000,E,1,08,0.9,2000.0,M,46.9,M,,"))!!, t0)
        l.on(FlarmNmea.parse(sum("PFLAA,0,-1234,1234,220,2,DD8F12,180,,30,-1.4,1"))!!, t0)
        l.on(FlarmNmea.parse(sum("PFLAA,0,300,-200,45,2,11AB3F,90,,9,1.2,7"))!!, t0)
        l.on(FlarmNmea.parse(sum("PFLAU,2,1,2,1,0,,0,,"))!!, t0)
        var now = l.now(t0)
        assertTrue(now.linked); assertEquals(2, now.items.size); assertEquals("11AB3F", now.nearest!!.key)
        val far = now.items.first { it.key == "DD8F12" }
        // 1,745 m to the south-east of the device, 220 m above its 2,000 m.
        assertEquals(1745.1, Stats.haversine(46.0, 8.0, far.lat!!, far.lon!!), 3.0)
        assertTrue(far.lat!! < 46.0 && far.lon!! > 8.0); assertEquals(2220.0, far.altM!!, 0.0)
        // Heard again: one entry, the new place.
        l.on(FlarmNmea.parse(sum("PFLAA,0,-1000,1000,200,2,DD8F12,180,,30,-1.4,1"))!!, t0 + 20_000)
        now = l.now(t0 + Traffic.GONE_MS + 1)
        assertEquals(listOf("DD8F12"), now.items.map { it.key }) // the paraglider went quiet and is gone
        assertNull(now.status) // the status is old
        assertFalse(l.now(t0 + 20_000 + Traffic.LINK_MS).linked)
        assertTrue(l.now(t0 + 20_000 + Traffic.GONE_MS + 1).items.isEmpty())
    }

    @Test fun listUsesThePhoneFixWhenTheDeviceSendsNoPosition() {
        val l = TrafficList()
        l.on(FlarmNmea.parse(sum("PFLAA,0,1000,0,50,2,ABCDEF,0,,10,0.0,7"))!!, 5_000, FlarmOwn(60.0, 10.0, null))
        val it = l.now(5_000).items.single()
        assertEquals(1000.0, Stats.haversine(60.0, 10.0, it.lat!!, it.lon!!), 2.0); assertNull(it.altM)
        // Without either, it is listed but has no place on the map.
        val m = TrafficList()
        m.on(FlarmNmea.parse(sum("PFLAA,0,1000,0,50,2,ABCDEF,0,,10,0.0,7"))!!, 5_000)
        assertNull(m.now(5_000).items.single().lat)
        // An obstacle is not an aircraft.
        m.on(FlarmNmea.parse(sum("PFLAA,0,1000,0,50,2,000001,0,,0,0.0,F"))!!, 5_000)
        assertEquals(1, m.now(5_000).items.size)
    }

    @Test fun clockAndWords() {
        assertEquals(12, Traffic.clock(0.0)); assertEquals(12, Traffic.clock(-14.0)); assertEquals(1, Traffic.clock(30.0))
        assertEquals(11, Traffic.clock(-30.0)); assertEquals(6, Traffic.clock(180.0)); assertEquals(6, Traffic.clock(-180.0))
        assertEquals(3, Traffic.clock(90.0)); assertEquals(9, Traffic.clock(-90.0)); assertEquals(2, Traffic.clock(420.0))
        assertEquals("Traffic, 11 o'clock, same height", Traffic.spoken(status(sum("PFLAU,3,1,2,1,2,-30,2,-32,755"))))
        assertEquals("Traffic, 2 o'clock, above", Traffic.spoken(FlarmStatus(1, true, 2, true, 3, 60, 2, 150.0, 300.0)))
        assertEquals("Obstacle, 12 o'clock, below", Traffic.spoken(FlarmStatus(1, true, 2, true, 3, 0, 3, -150.0, 300.0)))
        assertEquals("Traffic", Traffic.spoken(FlarmStatus(1, true, 2, true, 1, null, 2, null, null)))
    }

    @Test fun alarmIsSaidWhenItRisesAndRepeatedSlowly() {
        val w = TrafficWarner()
        fun st(level: Int, type: Int = 2) = FlarmStatus(1, true, 2, true, level, 10, type, 0.0, 400.0)
        assertFalse(w.shouldWarn(null, 0)); assertFalse(w.shouldWarn(st(0, 0), 1_000))
        assertTrue(w.shouldWarn(st(1), 2_000))   // new
        assertFalse(w.shouldWarn(st(1), 3_000))  // same level, a second later
        assertTrue(w.shouldWarn(st(2), 4_000))   // more urgent
        assertFalse(w.shouldWarn(st(2), 5_000))
        assertTrue(w.shouldWarn(st(2), 4_000 + TrafficWarner.REPEAT_MS)) // still there
        assertFalse(w.shouldWarn(st(0, 0), 20_000))
        assertTrue(w.shouldWarn(st(1), 21_000))  // a new one after quiet
        // A plain "traffic nearby" advisory is never said.
        val q = TrafficWarner()
        assertFalse(q.shouldWarn(st(1, 4), 0)); assertFalse(q.shouldWarn(st(0, 4), 1_000))
    }

    @Test fun nearestAircraftBox() {
        val u = Units(com.paraglidingatlas.garud.data.Prefs())
        assertNotNull(BoxValue.ofId("traffic"))
        val sample = boxText(BoxValue.TRAFFIC, BoxInputs.SAMPLE, u)
        assertEquals("0.8", sample.value) // 610 m north and 560 m east
        assertEquals("Paraglider · 1 o'clock · +120", sample.note) // bearing 43°, track 20°
        assertEquals(BoxTone.MUTED, boxText(BoxValue.TRAFFIC, BoxInputs(), u).tone)
        assertEquals("nobody heard", boxText(BoxValue.TRAFFIC, BoxInputs(traffic = TrafficNow(linked = true)), u).note)
    }
}
