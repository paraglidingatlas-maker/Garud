package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AlertKind
import com.paraglidingatlas.garud.data.LiveAlert
import com.paraglidingatlas.garud.data.LiveGroup
import com.paraglidingatlas.garud.data.LivePilot
import com.paraglidingatlas.garud.data.LivePoint
import com.paraglidingatlas.garud.data.PilotState
import com.paraglidingatlas.garud.data.Tour
import com.paraglidingatlas.garud.data.TourAlertTracker
import com.paraglidingatlas.garud.data.TourCodes
import com.paraglidingatlas.garud.data.TourGeo
import com.paraglidingatlas.garud.data.TourLabels
import com.paraglidingatlas.garud.data.LiveIdentity
import com.paraglidingatlas.garud.data.TourRole
import com.paraglidingatlas.garud.data.TourRules
import com.paraglidingatlas.garud.data.TourSample
import com.paraglidingatlas.garud.data.TourSession
import com.paraglidingatlas.garud.data.TourUrgency
import com.paraglidingatlas.garud.ui.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** Wave 3, T1: tour mode's pure rules. */
class TourTest {
    private val now = 1_800_000_000_000L

    private fun pilot(
        id: String, state: PilotState, lastAgoMs: Long? = 10_000, lat: Double = 0.67, lon: Double = 35.5,
        alert: LiveAlert? = null, name: String = id
    ) = LivePilot(id, name, state, 80, lastAgoMs?.let { now - it }, LivePoint(now, lat, lon, 2000.0, 1.0, 9.0), alert)

    // ---------- codes ----------

    @Test
    fun codesUseOnlyTheClearAlphabetAndCheckCorrectly() {
        val r = Random(7)
        val codes = (1..2000).map { TourCodes.generate(r) }
        codes.forEach {
            assertEquals(6, it.length)
            assertTrue(it, TourCodes.isValid(it))
            assertTrue(it.none { ch -> ch in "0O1I" })
        }
        assertTrue("codes vary", codes.toSet().size > 1990)
        assertTrue(TourCodes.isValid(TourCodes.normalise(" k7p-2qx ")))
        assertEquals("K7P2QX", TourCodes.normalise("k7p 2qx"))
        assertFalse(TourCodes.isValid("K7P2Q"))      // too short
        assertFalse(TourCodes.isValid("K7P2QO"))     // O is not used
        assertFalse(TourCodes.isValid("K7P2Q0"))     // nor 0
        assertFalse(TourCodes.isValid("K1P2QX"))     // nor 1
        assertEquals("Join my Garud group \"Kerio\": K7P2QX", TourCodes.shareText("K7P2QX", "Kerio"))
    }

    @Test
    fun identityHasTheAgreedShape() {
        val r = Random(3)
        val id = LiveIdentity.newId(r)
        val token = LiveIdentity.newToken(r)
        assertTrue(id, Regex("[a-z0-9]{12}").matches(id))
        assertTrue(token, Regex("[A-Za-z0-9]{32}").matches(token))
    }

    // ---------- distance and bearing ----------

    @Test
    fun distanceAndBearing() {
        // One degree of latitude is about 111.2 km.
        assertEquals(111_195.0, TourGeo.distanceM(0.0, 35.0, 1.0, 35.0), 50.0)
        assertEquals(0.0, TourGeo.bearingDeg(0.0, 35.0, 1.0, 35.0), 0.01)
        assertEquals(90.0, TourGeo.bearingDeg(0.0, 35.0, 0.0, 35.1), 0.01)
        assertEquals(180.0, TourGeo.bearingDeg(0.6, 35.5, 0.5, 35.5), 0.01)
        assertEquals(270.0, TourGeo.bearingDeg(0.6, 35.5, 0.6, 35.4), 0.01)
        assertEquals(45.0, TourGeo.bearingDeg(0.0, 35.0, 0.01, 35.01), 0.1)
        assertEquals("N", TourGeo.compass(350.0))
        assertEquals("NE", TourGeo.compass(44.0))
        assertEquals("SW", TourGeo.compass(225.0))
        assertEquals("650 m E", TourGeo.describe(648.0, 91.0))
        assertEquals("3.4 km NW", TourGeo.describe(3_420.0, 310.0))
        assertEquals(0.0, TourGeo.distanceM(0.67, 35.5, 0.67, 35.5), 1e-6)
    }

    // ---------- urgency and "no update" ----------

    @Test
    fun noUpdateOnlyWhileFlyingAndAfterFiveMinutes() {
        assertFalse(TourRules.noUpdate(pilot("a", PilotState.FLYING, 4 * 60_000), now))
        assertTrue(TourRules.noUpdate(pilot("a", PilotState.FLYING, 5 * 60_000 + 1), now))
        assertTrue(TourRules.noUpdate(pilot("a", PilotState.FLYING, null), now))
        assertFalse(TourRules.noUpdate(pilot("a", PilotState.LANDED_OK, 60 * 60_000), now))
        assertFalse(TourRules.noUpdate(pilot("a", PilotState.GROUND, null), now))
    }

    @Test
    fun urgencySortPutsAlarmsFirstAndTheGroundLast() {
        val list = listOf(
            pilot("ground", PilotState.GROUND),
            pilot("picked", PilotState.PICKED_UP),
            pilot("ok", PilotState.LANDED_OK),
            pilot("flying", PilotState.FLYING),
            pilot("stale", PilotState.FLYING, 10 * 60_000),
            pilot("pickup", PilotState.NEED_PICKUP),
            pilot("sos", PilotState.SOS),
            pilot("crash", PilotState.CRASH)
        ).shuffled(Random(1))
        assertEquals(
            listOf("crash", "sos", "pickup", "stale", "flying", "ok", "picked", "ground"),
            TourRules.sortByUrgency(list, now).map { it.id }
        )
        // An open alert outranks a state that has not caught up yet.
        val alert = LiveAlert(9, AlertKind.CRASH, now, 0.6, 35.5)
        assertEquals(TourUrgency.CRASH, TourRules.urgency(pilot("x", PilotState.FLYING, alert = alert), now))
        // Within one kind, the one that has waited longest comes first.
        val two = listOf(pilot("new", PilotState.NEED_PICKUP, 10_000), pilot("old", PilotState.NEED_PICKUP, 600_000))
        assertEquals(listOf("old", "new"), TourRules.sortByUrgency(two, now).map { it.id })
    }

    @Test
    fun retrieveListIsPickupsAndAlarmsByDistance() {
        val me = 0.60 to 35.60
        val list = listOf(
            pilot("far", PilotState.NEED_PICKUP, lat = 0.70, lon = 35.60),
            pilot("near", PilotState.NEED_PICKUP, lat = 0.61, lon = 35.60),
            pilot("sos", PilotState.SOS, lat = 0.65, lon = 35.60),
            pilot("ok", PilotState.LANDED_OK, lat = 0.60, lon = 35.60),
            pilot("flying", PilotState.FLYING, lat = 0.60, lon = 35.60)
        )
        assertEquals(listOf("near", "sos", "far"), TourRules.retrieveList(list, me.first, me.second, now).map { it.id })
        // Without the guide's position the list keeps everyone who needs help, by name.
        assertEquals(listOf("far", "near", "sos"), TourRules.retrieveList(list, null, null, now).map { it.id })
    }

    // ---------- state transitions ----------

    @Test
    fun stateTransitions() {
        assertTrue(TourRules.pilotCanSet(PilotState.FLYING, PilotState.LANDED_OK))
        assertTrue(TourRules.pilotCanSet(PilotState.LANDED_OK, PilotState.NEED_PICKUP))
        assertTrue(TourRules.pilotCanSet(PilotState.NEED_PICKUP, PilotState.LANDED_OK))
        assertTrue(TourRules.pilotCanSet(null, PilotState.NEED_PICKUP))
        assertFalse(TourRules.pilotCanSet(PilotState.SOS, PilotState.LANDED_OK))     // cancel the alarm first
        assertFalse(TourRules.pilotCanSet(PilotState.CRASH, PilotState.NEED_PICKUP))
        assertFalse(TourRules.pilotCanSet(PilotState.LANDED_OK, PilotState.PICKED_UP)) // the guide does that
        assertFalse(TourRules.pilotCanSet(PilotState.LANDED_OK, PilotState.FLYING))

        assertTrue(TourRules.guideCanMarkPickedUp(PilotState.NEED_PICKUP))
        assertTrue(TourRules.guideCanMarkPickedUp(PilotState.CRASH))
        assertTrue(TourRules.guideCanMarkPickedUp(PilotState.LANDED_OK))
        assertFalse(TourRules.guideCanMarkPickedUp(PilotState.FLYING))
        assertFalse(TourRules.guideCanMarkPickedUp(PilotState.PICKED_UP))
    }

    @Test
    fun alertTrackerSaysEachNewProblemOnce() {
        val t = TourAlertTracker()
        fun g(vararg p: LivePilot) = LiveGroup("G", p.toList())
        assertTrue(t.update(g(pilot("a", PilotState.FLYING, name = "Anna"))).isEmpty())

        val crash = LiveAlert(5, AlertKind.CRASH, now, 0.6, 35.5)
        val first = t.update(g(pilot("a", PilotState.CRASH, alert = crash, name = "Anna"), pilot("b", PilotState.NEED_PICKUP, name = "Ben")))
        assertEquals(listOf("Alert: Anna, crash detected", "Tour: Ben, needs pickup"), first.map { it.text })
        assertEquals(listOf(true, false), first.map { it.alarm })

        // Same again: nothing new.
        assertTrue(t.update(g(pilot("a", PilotState.CRASH, alert = crash, name = "Anna"), pilot("b", PilotState.NEED_PICKUP, name = "Ben"))).isEmpty())

        // Ben is picked up, then later needs pickup again: said again.
        assertTrue(t.update(g(pilot("b", PilotState.PICKED_UP, name = "Ben"))).isEmpty())
        assertEquals(listOf("Tour: Ben, needs pickup"), t.update(g(pilot("b", PilotState.NEED_PICKUP, name = "Ben"))).map { it.text })

        // A pickup that turns into an SOS is said.
        val sos = LiveAlert(6, AlertKind.SOS, now, 0.6, 35.5)
        assertEquals(listOf("Alert: Ben, SOS"), t.update(g(pilot("b", PilotState.SOS, alert = sos, name = "Ben"))).map { it.text })
    }

    // ---------- sample group ----------

    @Test
    fun sampleGroupMovesPlausiblyOverTheKerioValley() {
        val a = TourSample.group(now)
        val b = TourSample.group(now + 5_000)
        assertEquals(4, a.pilots.size)
        assertTrue(a.name.contains("Sample"))
        a.pilots.forEach { assertTrue(it.id, TourSample.isSample(it.id)); assertTrue(it.name.contains("sample")) }
        // Everyone within 15 km of the take-off, at heights that fit the valley (floor about 1,000 m).
        for (t in 0 until 3600 step 37) for (p in TourSample.group(now + t * 1000L).pilots) {
            val l = p.last!!
            assertTrue(TourGeo.distanceM(TourSample.LAUNCH_LAT, TourSample.LAUNCH_LON, l.lat, l.lon) < 15_000)
            assertTrue(l.alt!! in 900.0..3600.0)
        }
        // The fliers move, no faster than a paraglider can; the landed stay nearly put.
        val moved = a.pilots.zip(b.pilots).map { (p, q) -> TourGeo.distanceM(p.last!!.lat, p.last!!.lon, q.last!!.lat, q.last!!.lon) }
        assertTrue(moved[0] > 5 && moved[0] < 5 * 25)
        assertTrue(moved[1] > 5 && moved[1] < 5 * 25)
        assertTrue(moved[3] < 1)
        // Every kind of colour is there to look at, and the guide's "picked up" sticks.
        assertTrue(a.pilots.map { it.state }.containsAll(listOf(PilotState.FLYING, PilotState.NEED_PICKUP, PilotState.LANDED_OK)))
        val after = TourSample.group(now, mapOf("sample-3" to PilotState.PICKED_UP))
        assertEquals(PilotState.PICKED_UP, after.pilots.first { it.id == "sample-3" }.state)
        assertNotEquals(a.pilots[0].last, b.pilots[0].last)
    }

    // ---------- storage and screens ----------

    @Test
    fun sessionRoundTripsAndScreensParse() {
        val s = TourSession(TourRole.GUIDE, "K7P2QX", "Kerio Valley, Jan 2027", "t".repeat(32), "", PilotState.NEED_PICKUP,
            PilotState.LANDED_OK, mapOf("abc" to "+254712345678"))
        assertEquals(s, Tour.decode(Tour.encode(s)))
        assertEquals(TourSession(), Tour.decode("not json"))
        assertEquals(TourSession(), Tour.decode(null))
        assertTrue(s.inGroup)
        assertFalse(TourSession(TourRole.PILOT).inGroup)
        assertEquals(Screen.Tour, Screen.parse(Screen.Tour.key))
        assertEquals(Screen.TourGuide, Screen.parse(Screen.TourGuide.key))
    }

    @Test
    fun mapLabelsNeverOverlap() {
        val dots = listOf(
            TourLabels.Dot("amani", 100f, 100f),
            TourLabels.Dot("leila", 120f, 110f), // on top of Amani
            TourLabels.Dot("tom", 400f, 300f),
            TourLabels.Dot("wanjiru", 430f, 290f) // close to Tom
        )
        assertEquals(setOf("amani", "tom"), TourLabels.pick(dots, null, 60f))
        // The selected pilot is always labelled, and its neighbour then gives way.
        assertEquals(setOf("leila", "tom"), TourLabels.pick(dots, "leila", 60f))
        // Far apart: everyone.
        assertEquals(4, TourLabels.pick(dots, null, 10f).size)
        assertTrue(TourLabels.pick(emptyList(), "x", 60f).isEmpty())
    }

    @Test
    fun sessionWithoutSentStateAfterARecordingStarts() {
        // What Tour.onRecordingStart saves: the last landing's choice dropped, the group kept.
        val s = TourSession(TourRole.PILOT, "K7P2QX", "Kerio", pilotName = "Anna", sent = PilotState.LANDED_OK, pending = PilotState.NEED_PICKUP)
        val back = Tour.decode(Tour.encode(s.copy(sent = null, pending = null)))
        assertEquals(null, back.sent)
        assertEquals(null, back.pending)
        assertTrue(back.inGroup)
        assertEquals("K7P2QX", back.code)
    }
}
