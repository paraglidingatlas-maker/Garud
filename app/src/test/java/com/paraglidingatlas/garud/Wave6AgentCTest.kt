package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.BatteryFlight
import com.paraglidingatlas.garud.data.BatteryPlan
import com.paraglidingatlas.garud.data.BatterySample
import com.paraglidingatlas.garud.data.Grade
import com.paraglidingatlas.garud.data.HealthNights
import com.paraglidingatlas.garud.data.HrvSample
import com.paraglidingatlas.garud.data.LivePoint
import com.paraglidingatlas.garud.data.LiveQueue
import com.paraglidingatlas.garud.data.LiveResult
import com.paraglidingatlas.garud.data.Preflight
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.PureTrack
import com.paraglidingatlas.garud.data.Readiness
import com.paraglidingatlas.garud.data.ReadinessCheck
import com.paraglidingatlas.garud.data.RestingSample
import com.paraglidingatlas.garud.data.SleepSpan
import com.paraglidingatlas.garud.ui.HomeFacts
import com.paraglidingatlas.garud.ui.HomeTiles
import com.paraglidingatlas.garud.ui.Sz
import com.paraglidingatlas.garud.ui.TileId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

/** Wave 6, Agent C: battery planner (6.5), PureTrack (6.6), readiness from a watch or ring (6.7). */
class Wave6AgentCTest {
    private val min = 60_000L
    private val hour = 3_600_000L

    // ---------- 6.5 battery ----------

    private fun steady(fromMs: Long, minutes: Int, startPct: Int, perHour: Double, charging: Boolean = false) =
        (0..minutes).map { m -> BatterySample(fromMs + m * min, (startPct - perHour * m / 60).toInt(), charging) }

    @Test
    fun drainRateFromAsteadyFall() {
        val s = steady(0, 30, 90, 12.0)
        val r = BatteryPlan.drainPerHour(s)!!
        assertEquals(12.0, r, 1.0)
        assertEquals(90.0 / r, BatteryPlan.hoursLeft(90, r)!!, 1e-9)
    }

    @Test
    fun chargingStretchesAreLeftOut() {
        val a = steady(0, 10, 80, 12.0)
        // Charging for 20 minutes: the level rises, which must not look like a negative drain.
        val ch = (1..20).map { m -> BatterySample(10 * min + m * min, 78 + m / 2, true) }
        val b = steady(31 * min, 10, 88, 12.0)
        val r = BatteryPlan.drainPerHour(a + ch + b)!!
        assertEquals(12.0, r, 2.0)
    }

    @Test
    fun tooLittleDataGivesNothing() {
        assertNull(BatteryPlan.drainPerHour(steady(0, 8, 90, 12.0)))
        assertNull(BatteryPlan.drainPerHour(emptyList()))
        // Eight minutes on battery, split by charging into two four-minute stretches.
        val split = steady(0, 4, 90, 12.0) + BatterySample(6 * min, 90, true) + steady(7 * min, 4, 90, 12.0)
        assertNull(BatteryPlan.drainPerHour(split))
        assertNull(BatteryPlan.hoursLeft(50, null))
        assertNull(BatteryPlan.hoursLeft(null, 10.0))
    }

    @Test
    fun noVisibleDropErrsShort() {
        // 15 minutes at 70% with no step: counted as 1% lost, so at most 17.5 h, never "for ever".
        val s = (0..15).map { BatterySample(it * min, 70, false) }
        val r = BatteryPlan.drainPerHour(s)!!
        assertEquals(4.0, r, 1e-9)
    }

    @Test
    fun liveRateUsesTheLastHalfHour() {
        val slow = steady(0, 60, 100, 6.0)
        val fast = steady(61 * min, 30, 94, 20.0)
        val r = BatteryPlan.liveDrain(slow + fast, 91 * min)!!
        assertEquals(20.0, r, 2.5)
    }

    @Test
    fun usualRateFromPastFlights() {
        val h = (1..12).map { BatteryFlight(it * hour, it.toDouble(), false) } + BatteryFlight(13 * hour, 5.0, true)
        // The last ten normal flights: 3 to 12, median 7.5.
        assertEquals(7.5, BatteryPlan.usualDrain(h, false)!!, 1e-9)
        assertEquals(5.0, BatteryPlan.usualDrain(h, true)!!, 1e-9)
        assertEquals(1.0, BatteryPlan.usualDrain(listOf(BatteryFlight(0, 1.0, false)), true)!!, 1e-9)
        assertNull(BatteryPlan.usualDrain(emptyList(), false))
        assertEquals(h.size, BatteryPlan.fromJson(BatteryPlan.toJson(h)).size)
        assertTrue(BatteryPlan.fromJson("[{\"t\":1,\"ph\":-3}]").isEmpty())
        assertTrue(BatteryPlan.fromJson("not json").isEmpty())
    }

    @Test
    fun alertsOnceEachAndNotWhileCharging() {
        val said = HashSet<Int>()
        assertNull(BatteryPlan.alertDue(35, false, said))
        assertEquals(20, BatteryPlan.alertDue(20, false, said)); said += 20
        assertNull(BatteryPlan.alertDue(15, false, said))
        assertNull(BatteryPlan.alertDue(9, true, said))
        assertEquals(10, BatteryPlan.alertDue(9, false, said)); said += 10
        assertNull(BatteryPlan.alertDue(5, false, said))
        // Starting at 8%: only the lower one.
        assertEquals(10, BatteryPlan.alertDue(8, false, emptySet()))
        assertEquals("Battery 20%, about 1 h 30 left.", BatteryPlan.alertText(20, 1.5))
    }

    @Test
    fun offerRule() {
        val now = 12 * hour
        assertTrue(BatteryPlan.shouldOffer(1.8, now, null, offered = false, lowPower = false, charging = false))
        assertFalse(BatteryPlan.shouldOffer(1.8, now, null, offered = true, lowPower = false, charging = false))
        assertFalse(BatteryPlan.shouldOffer(1.8, now, null, offered = false, lowPower = true, charging = false))
        assertFalse(BatteryPlan.shouldOffer(1.8, now, null, offered = false, lowPower = false, charging = true))
        assertFalse(BatteryPlan.shouldOffer(null, now, null, offered = false, lowPower = false, charging = false))
        // Four hours left: offered only when sunset is later than that.
        assertTrue(BatteryPlan.shouldOffer(4.0, now, now + 5 * hour, offered = false, lowPower = false, charging = false))
        assertFalse(BatteryPlan.shouldOffer(4.0, now, now + 3 * hour, offered = false, lowPower = false, charging = false))
        assertFalse(BatteryPlan.shouldOffer(4.0, now, now - hour, offered = false, lowPower = false, charging = false))
        assertEquals("Battery may run out in 1 h 50. Low-power mode?", BatteryPlan.offerText(110 / 60.0))
        assertEquals("50 min", BatteryPlan.hm(50 / 60.0))
        assertEquals("5h40", BatteryPlan.hmShort(5 + 40 / 60.0))
    }

    @Test
    fun sunsetIsAboutRight() {
        // Kerio Valley, Kenya (near the equator): sunset about 15:50 to 16:10 UTC all year.
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(2026, Calendar.DECEMBER, 24, 9, 0) }
        val set = BatteryPlan.sunsetMs(0.6, 35.6, cal.timeInMillis)!!
        cal.timeInMillis = set
        val minutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        assertTrue("sunset at $minutes", minutes in 15 * 60 + 20..16 * 60 + 20)
        // Polar night in Svalbard.
        assertNull(BatteryPlan.sunsetMs(78.2, 15.6, set))
    }

    @Test
    fun preflightBatteryPlanRow() {
        assertEquals(Grade.GREEN, Preflight.batteryPlan(null, false).grade)
        assertEquals(Grade.RED, Preflight.batteryPlan(0.8, false).grade)
        assertEquals(Grade.AMBER, Preflight.batteryPlan(1.5, false).grade)
        val ok = Preflight.batteryPlan(5 + 40 / 60.0, true)
        assertEquals(Grade.GREEN, ok.grade)
        assertEquals("At your usual rate: about 5 h 40 · low-power mode on", ok.line)
    }

    @Test
    fun prefsKeepTheNewFields() {
        val p = Prefs(lowPower = true, puretrackOn = true, puretrackId = "garud-abc")
        assertEquals(p, Prefs.fromMap(p.toMap()))
        assertFalse(Prefs.fromMap(emptyMap<String, Any>()).lowPower)
    }

    // ---------- 6.6 PureTrack ----------

    private fun pt(i: Int) = LivePoint(1_713_563_621_000L + i * 30_000L, -41.2334745 + i * 0.001, 174.348365, 345.12 + i, 1.234, 9.876)

    @Test
    fun requestBodyMatchesTheInsertApi() {
        val b = PureTrack.body("KEY", "garud-x2", "Aninder", 85, listOf(pt(0), pt(1)))
        assertEquals("KEY", b.getString("key"))
        assertEquals("garud-x2", b.getString("deviceID"))
        assertEquals("Aninder", b.getString("label"))
        assertEquals(7, b.getInt("type"))
        assertEquals(85, b.getInt("battery"))
        val pts = b.getJSONArray("points")
        assertEquals(2, pts.length())
        val p0 = pts.getJSONObject(0)
        assertEquals(1_713_563_621L, p0.getLong("ts"))
        assertEquals(-41.2334745, p0.getDouble("lat"), 1e-9)
        assertEquals(174.348365, p0.getDouble("lng"), 1e-9)
        assertEquals(345.1, p0.getDouble("alt"), 1e-9)
        assertEquals(9.88, p0.getDouble("speed"), 1e-9)
        assertEquals(1.23, p0.getDouble("vspeed"), 1e-9)
        assertEquals(1_713_563_651L, pts.getJSONObject(1).getLong("ts"))
        // Missing values are left out, not sent as zero.
        val bare = PureTrack.body("K", "d", "", null, listOf(LivePoint(5_000L, 1.0, 2.0, null, null, null)))
        assertFalse(bare.has("battery")); assertFalse(bare.has("label"))
        val q = bare.getJSONArray("points").getJSONObject(0)
        assertFalse(q.has("alt")); assertFalse(q.has("speed")); assertFalse(q.has("vspeed"))
    }

    @Test
    fun answersMeanWhatTheySay() {
        assertEquals(LiveResult.Ok(5), PureTrack.result(200, "{\"total_points_inserted\":5,\"success\":true}", 6))
        assertEquals(LiveResult.Ok(3), PureTrack.result(200, "", 3))
        assertEquals(LiveResult.BAD_INPUT, (PureTrack.result(200, "{\"success\":false}", 3) as LiveResult.Failed).code)
        assertEquals(PureTrack.REFUSED, (PureTrack.result(401, "", 3) as LiveResult.Failed).code)
        assertEquals(LiveResult.BAD_INPUT, (PureTrack.result(422, "", 3) as LiveResult.Failed).code)
        assertTrue((PureTrack.result(429, "", 3) as LiveResult.Failed).offline)
        assertTrue((PureTrack.result(503, "", 3) as LiveResult.Failed).offline)
    }

    private fun queue(): LiveQueue = LiveQueue(File(Files.createTempDirectory("pt").toFile(), "q.jsonl"), PureTrack.CAP)

    @Test
    fun queueHandOffSendsInBatchesAndKeepsWhatFailed() = runBlocking {
        val q = queue()
        repeat(250) { q.add(pt(it)) }
        val calls = ArrayList<Int>()
        var fail = false
        val push: suspend (List<LivePoint>) -> LiveResult<Int> = { b ->
            calls += b.size
            if (fail) LiveResult.Failed(LiveResult.OFFLINE, offline = true) else LiveResult.Ok(b.size)
        }
        val out = PureTrack.drain(q, push = push)
        assertEquals(listOf(100, 100, 50), calls)
        assertEquals(250, out.sent)
        assertEquals(0, q.size)
        // No signal: nothing is lost.
        repeat(30) { q.add(pt(300 + it)) }
        fail = true
        val off = PureTrack.drain(q, push = push)
        assertEquals(0, off.sent)
        assertTrue(off.failure!!.offline)
        assertEquals(30, q.size)
        // A refused key keeps the points too; a bad batch is dropped.
        val refused = PureTrack.drain(q) { LiveResult.Failed(PureTrack.REFUSED) }
        assertEquals(PureTrack.REFUSED, refused.failure!!.code)
        assertEquals(30, q.size)
        PureTrack.drain(q) { LiveResult.Failed(LiveResult.BAD_INPUT) }
        assertEquals(0, q.size)
    }

    @Test
    fun offWhenSwitchedOffNotSetUpOrSimulated() {
        val on = Prefs(puretrackOn = true, puretrackId = "garud-abcd")
        assertTrue(PureTrack.wanted(on, keySet = true, simulated = false))
        assertFalse(PureTrack.wanted(on.copy(puretrackOn = false), keySet = true, simulated = false))
        assertFalse(PureTrack.wanted(on, keySet = false, simulated = false))
        assertFalse(PureTrack.wanted(on, keySet = true, simulated = true))
        assertFalse(PureTrack.wanted(on.copy(puretrackId = "  "), keySet = true, simulated = false))
        // This build has no key: the sender stays off and says so.
        assertFalse(PureTrack.configured)
        val id = PureTrack.newDeviceId(Random(1))
        assertTrue(id, Regex("garud-[a-z2-9]{8}").matches(id))
        assertEquals("myid_2", PureTrack.cleanId("  my id!_2 "))
    }

    // ---------- 6.7 Health Connect ----------

    private val samsung = "com.sec.android.app.shealth"
    private val oura = "com.ouraring.oura"
    private val now = 30 * hour // 06:00 on day 2

    @Test
    fun picksLastNightNotTheNapOrTheNightBefore() {
        val before = SleepSpan(now - 30 * hour + 1, now - 22 * hour, 0, samsung) // ended 22 h ago: too old
        val night = SleepSpan(now - 8 * hour, now - hour, 20 * min, samsung)
        val nap = SleepSpan(now - 30 * min, now - 10 * min, 0, samsung)
        assertEquals(night, HealthNights.lastNight(listOf(before, nap, night), now))
        // Only a nap: that is what there is.
        assertEquals(nap, HealthNights.lastNight(listOf(before, nap), now))
        assertNull(HealthNights.lastNight(listOf(before), now))
        assertEquals(6 * 60 + 40, (night.asleepMs / min).toInt())
    }

    @Test
    fun nightTakesItsOwnAppsVariabilityAndPulse() {
        val night = SleepSpan(now - 8 * hour, now - hour, 0, samsung)
        val hrv = listOf(
            HrvSample(now - 6 * hour, 40.0, samsung), HrvSample(now - 4 * hour, 50.0, samsung), HrvSample(now - 2 * hour, 60.0, samsung),
            HrvSample(now - 3 * hour, 90.0, oura), // another device: left out when the sleep's own app has values
            HrvSample(now - 20 * hour, 10.0, samsung) // the day before
        )
        val rest = listOf(RestingSample(now - 2 * hour, 52, samsung), RestingSample(now - 30 * hour, 70, samsung))
        val n = HealthNights.night(listOf(night), hrv, rest, now)!!
        assertEquals(samsung, n.app)
        assertEquals("Samsung Health", n.appName)
        assertEquals(50, n.rmssdMs)
        assertEquals(52, n.restingHr)
        assertEquals(7 * 60, n.asleepMin)
        assertEquals("hc:$samsung", n.source)
    }

    @Test
    fun missingDataIsSaidNotGuessed() {
        assertNull(HealthNights.night(emptyList(), emptyList(), emptyList(), now))
        // Variability but no sleep session: a night without sleep hours.
        val n = HealthNights.night(emptyList(), listOf(HrvSample(now - 3 * hour, 45.0, oura)), emptyList(), now)!!
        assertNull(n.asleepMin); assertEquals(45, n.rmssdMs); assertEquals("Oura", n.appName); assertNull(n.restingHr)
        // Sleep only.
        val s = HealthNights.night(listOf(SleepSpan(now - 7 * hour, now - hour, 0, oura)), emptyList(), emptyList(), now)!!
        assertFalse(s.hasBody); assertEquals(360, s.asleepMin)
        assertEquals("com.example.watch", HealthNights.appName("com.example.watch"))
        assertEquals("7:05", HealthNights.hm(425))
    }

    @Test
    fun rmssdBaselinesArePerSource() {
        val day = 24 * hour
        val strap = (1..6).map { ReadinessCheck(it * day, pulse = 60, rmssdMs = 40) }
        val watch = (7..12).map { ReadinessCheck(it * day, pulse = 50, rmssdMs = 80, bodySource = "hc:$oura", bodySourceName = "Oura") }
        val h = strap + watch
        assertEquals(40.0, Readiness.baseline(h).rmssdMs!!, 1e-9)
        assertEquals(80.0, Readiness.baseline(h, "hc:$oura").rmssdMs!!, 1e-9)
        assertNull(Readiness.baseline(h, "hc:$samsung").rmssdMs)
        // A usual watch morning is usual, not "better than usual" against the strap's lower values.
        val today = ReadinessCheck(13 * day, pulse = 50, rmssdMs = 80, bodySource = "hc:$oura", bodySourceName = "Oura")
        val r = Readiness.result(today, h)
        val body = r.parts.single { it.part == com.paraglidingatlas.garud.data.ReadinessPart.BODY }
        assertEquals(com.paraglidingatlas.garud.data.Compare.USUAL, body.compare)
        assertEquals("from Oura, last night", r.bodyFrom)
        assertTrue(body.detail, body.detail.endsWith("(from Oura, last night)"))
        // A strap morning has no source line.
        assertNull(Readiness.result(ReadinessCheck(13 * day, pulse = 60, rmssdMs = 40), h).bodyFrom)
        // The source survives the file.
        val back = Readiness.fromJson(Readiness.toJson(listOf(today.copy(sleepSourceName = "Oura"))))
        assertEquals(today.copy(sleepSourceName = "Oura"), back.single())
    }

    @Test
    fun sleepTileShowsOnlyWithASource() {
        val layout = listOf(TileId.SLEEP to Sz.S, TileId.START to Sz.W)
        val f = HomeFacts(demo = false, edit = false, hasReadiness = false, hasFlightHrv = false, hasRealFlights = false,
            hasForecast = false, strapConnected = false)
        assertTrue(HomeTiles.visible(layout, f).none { it.first == TileId.SLEEP })
        assertTrue(HomeTiles.visible(layout, f.copy(hasSleep = true)).any { it.first == TileId.SLEEP })
        assertNotNull(layout)
    }
}
