package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AltMode
import com.paraglidingatlas.garud.data.AltSetup
import com.paraglidingatlas.garud.data.Altimeter
import com.paraglidingatlas.garud.data.AltimeterTracker
import com.paraglidingatlas.garud.data.BatteryPlan
import com.paraglidingatlas.garud.data.GeoidCache
import com.paraglidingatlas.garud.data.HealthNights
import com.paraglidingatlas.garud.data.HrvSample
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.PureTrack
import com.paraglidingatlas.garud.data.RecordingHealth
import com.paraglidingatlas.garud.data.RestingSample
import com.paraglidingatlas.garud.data.SleepSpan
import com.paraglidingatlas.garud.record.ExtVario
import com.paraglidingatlas.garud.record.LiveFeedLogic
import com.paraglidingatlas.garud.ui.BoxSizing
import com.paraglidingatlas.garud.ui.StatusRow
import com.paraglidingatlas.garud.ui.Trends
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Review fixes, in the air (REVIEW-air items 1 to 14). */
class Wave67AirFixTest {

    // ---------- 1. PureTrack follows its switch ----------

    private val on = Prefs(puretrackOn = true, puretrackId = "garud-abcd2345")

    @Test
    fun pureTrackSwitchedOffStopsAndDropsWhatWaits() {
        assertEquals(PureTrack.Switch.SEND, PureTrack.switch(on, keySet = true, simulated = false))
        // Switched off mid-flight: OFF, which stops sending and clears the queue.
        assertEquals(PureTrack.Switch.OFF, PureTrack.switch(on.copy(puretrackOn = false), keySet = true, simulated = false))
        assertEquals(PureTrack.Switch.NOT_SET_UP, PureTrack.switch(on, keySet = false, simulated = false))
        assertEquals(PureTrack.Switch.IDLE, PureTrack.switch(on, keySet = true, simulated = true))
        assertEquals(PureTrack.Switch.IDLE, PureTrack.switch(on.copy(puretrackId = " "), keySet = true, simulated = false))
    }

    @Test
    fun pureTrackLastSendOnlyWhileStillOn() {
        assertTrue(PureTrack.finalSend(on, true, false, queued = 3, refused = false))
        assertFalse(PureTrack.finalSend(on.copy(puretrackOn = false), true, false, queued = 3, refused = false))
        assertFalse(PureTrack.finalSend(on, true, false, queued = 0, refused = false))
        assertFalse(PureTrack.finalSend(on, true, false, queued = 3, refused = true))
        assertFalse(PureTrack.finalSend(on, true, simulated = true, queued = 3, refused = false))
    }

    // ---------- 11. live point spacing follows low power ----------

    @Test
    fun pointSpacingFollowsLowPowerMidFlight() {
        assertEquals(30_000L, LiveFeedLogic.pointEveryMs(Prefs(liveEverySec = 30)))
        assertEquals(60_000L, LiveFeedLogic.pointEveryMs(Prefs(liveEverySec = 30, lowPower = true)))
        assertEquals(120_000L, LiveFeedLogic.pointEveryMs(Prefs(liveEverySec = 120, lowPower = true)))
        val logic = LiveFeedLogic(30_000L)
        assertNotNull(logic.onFix(0, 0.0, 0.0, null, null, null))
        assertNotNull(logic.onFix(30_000, 0.0, 0.0, null, null, null))
        logic.everyMs = 60_000L // low power switched on
        assertNull(logic.onFix(60_000, 0.0, 0.0, null, null, null))
        assertNotNull(logic.onFix(90_000, 0.0, 0.0, null, null, null))
    }

    // ---------- 2. typed take-off height keeps its place ----------

    @Test
    fun typedTakeoffHeightIsSavedWithThePlaceAndAppliesOnlyThere() {
        assertNull(Altimeter.typedTakeoff(Prefs(), 1200.0, null))
        val p = Altimeter.typedTakeoff(Prefs(altMode = AltMode.TAKEOFF, takeoffName = "Old"), 1200.0, doubleArrayOf(46.0, 8.0))!!
        assertEquals(1200.0, p.takeoffHeightM!!, 0.0)
        assertEquals(46.0, p.takeoffLat!!, 0.0)
        assertEquals("", p.takeoffName)
        val s = AltSetup.of(p)
        assertTrue(Altimeter.takeoffApplies(s, 46.001, 8.0))
        // Later flight at another launch 20 km away: Auto, not 1200 m.
        assertFalse(Altimeter.takeoffApplies(s, 46.2, 8.0))
        val t = AltimeterTracker(); t.reset(s)
        assertEquals("Auto", t.onFix(1000, 46.2, 8.0, 2400.0, 4f, 2300.0, null, true, s)!!.label)
    }

    // ---------- 9. old QNH falls back to Auto ----------

    @Test
    fun oldQnhFallsBackToAutoAndSaysSo() {
        val now = 1_766_570_000_000L
        val fresh = AltSetup(AltMode.QNH, qnhHpa = 1000.0, qnhAtMs = now - 2 * 3_600_000L)
        val t = AltimeterTracker(); t.reset(fresh)
        assertEquals("QNH", t.onFix(now, 0.0, 0.0, 1500.0, 4f, 1400.0, null, true, fresh)!!.label)

        val old = fresh.copy(qnhAtMs = now - 7 * 3_600_000L)
        val t2 = AltimeterTracker(); t2.reset(old)
        val r = t2.onFix(now, 0.0, 0.0, 1500.0, 4f, 1400.0, null, true, old)!!
        assertEquals(Altimeter.QNH_OLD_LABEL, r.label)
        assertTrue(Altimeter.qnhTooOld(old.copy(qnhAtMs = 0), now))

        // Fresh at take-off, past 6 h in the air: kept as it was (no jump in the air).
        val atTo = fresh.copy(qnhAtMs = now - 5 * 3_600_000L)
        val t3 = AltimeterTracker(); t3.reset(atTo)
        t3.onFix(now, 0.0, 0.0, 1500.0, 4f, 1400.0, null, true, atTo)
        assertEquals("QNH", t3.onFix(now + 2 * 3_600_000L, 0.0, 0.0, 2500.0, 4f, 2400.0, null, false, atTo)!!.label)
        // A new QNH typed in the air counts at once.
        val typed = atTo.copy(qnhHpa = 1005.0, qnhAtMs = now + 2 * 3_600_000L)
        assertEquals("QNH", t3.onFix(now + 2 * 3_600_000L + 1000, 0.0, 0.0, 2500.0, 4f, 2400.0, null, false, typed)!!.label)
    }

    // ---------- 3. geoid lookups keep the last value ----------

    @Test
    fun geoidGivesTheLastValueWhileANewCellIsLookedUp() {
        val jobs = ArrayList<Runnable>()
        val g = GeoidCache(lookup = { lat, _ -> if (lat < 46.25) 48.0 else 47.0 }, execute = { jobs += it })
        assertNull(g.get(46.1, 8.1)) // nothing known yet
        jobs.removeAt(0).run()
        assertEquals(48.0, g.get(46.1, 8.1)!!, 0.0)
        // Crossing into the next quarter degree: the last value, not null, while it is looked up.
        assertEquals(48.0, g.get(46.26, 8.1)!!, 0.0)
        jobs.removeAt(0).run()
        assertEquals(47.0, g.get(46.26, 8.1)!!, 0.0)
        // Far away (a new flight elsewhere): no reuse.
        assertNull(g.get(10.0, 8.1))
        assertEquals(1, jobs.size)
    }

    // ---------- 5. 30 s windows by time ----------

    @Test
    fun thirtySecondWindowIsThirtySecondsInLowPower() {
        val oneHz = List(60) { it * 1000L }
        assertEquals(30, Trends.inWindow(oneHz, 60, 30_000))
        val halfHz = List(60) { it * 2000L } // GPS every 2 s
        assertEquals(15, Trends.inWindow(halfHz, 60, 30_000))
        assertEquals(30, Trends.inWindow(emptyList(), 40, 30_000)) // no times (previews): 30 entries
        val t = Trends(climb = List(60) { if (it < 45) -3f else 2f }, pulse = emptyList(), speed = List(60) { 10f }, times = halfHz)
        assertEquals(2f, t.avg30!!, 1e-6f)
        assertEquals(15, t.speed30.size)
    }

    // ---------- 6. sunset on the local day ----------

    private fun utc(y: Int, m: Int, d: Int, h: Int, min: Int) = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear(); set(y, m - 1, d, h, min)
    }.timeInMillis

    @Test
    fun sunsetIsTodaysWestOfGreenwichAfterUtcMidnight() {
        // Colorado, 21 June, 18:30 local (00:30 UTC on the 22nd): sunset about 20:30 local, 2 h away, not tomorrow.
        val now = utc(2026, 6, 22, 0, 30)
        val set = BatteryPlan.sunsetMs(39.7, -105.0, now)!!
        assertTrue("sunset ${(set - now) / 60_000} min away", set - now in 60 * 60_000L..3 * 3_600_000L)
        // Sydney, 21 June, 08:00 local (22:00 UTC on the 20th): sunset about 17:00 local, not yesterday's.
        val am = utc(2026, 6, 20, 22, 0)
        val syd = BatteryPlan.sunsetMs(-33.9, 151.2, am)!!
        assertTrue("sunset ${(syd - am) / 60_000} min away", syd - am in 8 * 3_600_000L..10 * 3_600_000L)
    }

    // ---------- 7. low power never brightens ----------

    @Test
    fun lowPowerBrightnessNeverRaisesIt() {
        assertEquals(0.5f, BatteryPlan.lowPowerBrightness(-1f, systemAuto = false, system = 0.9f)!!, 0f)
        assertNull(BatteryPlan.lowPowerBrightness(-1f, systemAuto = false, system = 0.3f)) // already dimmer
        assertNull(BatteryPlan.lowPowerBrightness(-1f, systemAuto = true, system = 0.9f)) // auto stays on
        assertNull(BatteryPlan.lowPowerBrightness(-1f, systemAuto = false, system = null)) // unknown: left alone
        assertEquals(0.5f, BatteryPlan.lowPowerBrightness(0.8f, systemAuto = true, system = null)!!, 0f)
        assertNull(BatteryPlan.lowPowerBrightness(0.2f, systemAuto = false, system = 0.9f))
    }

    // ---------- 8. one device per night ----------

    @Test
    fun nightNeverMixesAnotherAppsBodyValues() {
        val hour = 3_600_000L
        val now = 30 * hour
        val samsung = "com.sec.android.app.shealth"; val oura = "com.ouraring.oura"
        val night = SleepSpan(now - 8 * hour, now - hour, 0, samsung)
        val n = HealthNights.night(listOf(night), listOf(HrvSample(now - 3 * hour, 90.0, oura)),
            listOf(RestingSample(now - 2 * hour, 48, oura)), now)!!
        assertEquals("hc:$samsung", n.source)
        assertNull(n.rmssdMs)
        assertNull(n.restingHr)
        assertEquals(7 * 60, n.asleepMin)
    }

    // ---------- 10. vario lost without a barometer ----------

    @Test
    fun varioLostWithoutBarometerSaysSo() {
        val now = 100_000L
        val note = ExtVario.LOST_NOTE_NO_BARO
        assertEquals(note, RecordingHealth.problem(true, now - 1000, true, now - 20_000, now, varioLost = note))
        assertEquals("Barometer stopped: climb from GPS", RecordingHealth.problem(true, now - 1000, true, now - 20_000, now))
        // GPS problems still come first.
        assertEquals("Location is off: turn it on to keep recording", RecordingHealth.problem(false, now, true, now - 20_000, now, varioLost = note))
    }

    // ---------- 4. the pre-flight check lets go of its vario link ----------

    @Test
    fun preflightLinkIsReleasedUnlessARecordingTookIt() {
        assertTrue(ExtVario.shouldReleaseAfterCheck(openedByItself = true, heldByRecording = false, recording = false, noCheckOpen = true))
        assertFalse(ExtVario.shouldReleaseAfterCheck(true, heldByRecording = true, recording = false, noCheckOpen = true))
        assertFalse(ExtVario.shouldReleaseAfterCheck(true, false, recording = true, noCheckOpen = true))
        assertFalse(ExtVario.shouldReleaseAfterCheck(openedByItself = false, heldByRecording = false, recording = false, noCheckOpen = true))
        assertFalse(ExtVario.shouldReleaseAfterCheck(true, false, false, noCheckOpen = false))
    }

    // ---------- 12 to 14. narrow screens ----------

    @Test
    fun narrowStatusRowAndBoxSizing() {
        assertEquals("1:32", StatusRow.shortDuration(5520))
        assertEquals("0:05", StatusRow.shortDuration(300))
        assertFalse(StatusRow.showBattery(glove = true, compact = true))
        assertTrue(StatusRow.showBattery(glove = false, compact = true))
        // "—" is sized as a typical four characters, not one.
        assertEquals(BoxSizing.chars("12.3", "m/s"), BoxSizing.chars("—", "m/s"), 0f)
        // A tab label shrinks to fit rather than being cut.
        assertTrue(BoxSizing.tabSize("Thermal", 50f, 20f) * 7 * 0.62f <= 50f + 1e-3f)
        assertEquals(20f, BoxSizing.tabSize("Map", 100f, 20f), 0f)
    }
}
