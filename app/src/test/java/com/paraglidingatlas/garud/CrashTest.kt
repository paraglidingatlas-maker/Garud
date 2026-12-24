package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AlertKind
import com.paraglidingatlas.garud.data.AlertStatus
import com.paraglidingatlas.garud.data.CancelOutcome
import com.paraglidingatlas.garud.data.CrashCountdown
import com.paraglidingatlas.garud.data.CrashDetector
import com.paraglidingatlas.garud.data.CrashDetector.Input
import com.paraglidingatlas.garud.data.CrashPhase
import com.paraglidingatlas.garud.data.CrashSignal
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.LiveApi
import com.paraglidingatlas.garud.data.LiveGroup
import com.paraglidingatlas.garud.data.LivePoint
import com.paraglidingatlas.garud.data.LiveResult
import com.paraglidingatlas.garud.data.LiveTrack
import com.paraglidingatlas.garud.data.OpenAlerts
import com.paraglidingatlas.garud.data.PilotState
import com.paraglidingatlas.garud.data.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class CrashTest {

    // ---------- inputs ----------

    private val lat = -0.55
    private val lon = 35.6

    private fun fix(t: Long, speed: Double, vario: Double, phase: FlightPhase = FlightPhase.GLIDING) =
        Input.Fix(t, speed, vario, phase, lat, lon, 1800.0)

    /** Flying: fixes once a second at 9 m/s, readings ten a second swinging 0.8 to 1.3 g. */
    private fun flying(from: Long, ms: Long, out: MutableList<Input>, phase: FlightPhase = FlightPhase.GLIDING) {
        var t = from
        while (t < from + ms) {
            out += Input.Accel(t, 1.05 + 0.25 * sin(t / 700.0))
            if ((t - from) % 1000 == 0L) out += fix(t, 9.0, -1.1 + 0.6 * sin(t / 9000.0), phase)
            t += 100
        }
    }

    /** Lying still: fixes at 0.2 m/s, readings within 0.03 g of 1 g. */
    private fun still(from: Long, ms: Long, out: MutableList<Input>, withFixes: Boolean = true, phase: FlightPhase = FlightPhase.GLIDING) {
        var t = from
        var k = 0
        while (t < from + ms) {
            out += Input.Accel(t, 1.0 + 0.01 * ((k++ % 7) - 3))
            if (withFixes && (t - from) % 1000 == 0L) out += fix(t, 0.2, 0.05 * sin(t / 3000.0), phase)
            t += 100
        }
    }

    /** Walking: about 1.3 m/s, the phone bouncing 0.6 to 1.5 g with each step. */
    private fun walking(from: Long, ms: Long, out: MutableList<Input>, phase: FlightPhase = FlightPhase.GLIDING) {
        var t = from
        while (t < from + ms) {
            out += Input.Accel(t, 1.05 + 0.45 * sin(2 * PI * (t - from) / 550.0))
            if ((t - from) % 1000 == 0L) out += fix(t, 1.3, 0.1 * sin(t / 2000.0), phase)
            t += 100
        }
    }

    private fun impact(t: Long, g: Double, out: MutableList<Input>) {
        out += Input.Accel(t, g)
        out += Input.Accel(t + 50, g * 0.4)
    }

    // ---------- detector ----------

    @Test
    fun dropThenStillTriggersOnce() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 120_000, l)
        impact(120_000, 7.0, l)
        still(120_200, 120_000, l)
        val s = d.feed(l)
        assertNotNull(s)
        assertEquals(120_000L, s!!.atMs)
        assertEquals(7.0, s.peakG, 1e-9)
        assertEquals(lat, s.lat!!, 1e-9)
        assertEquals(CrashDetector.State.FIRED, d.state)
    }

    @Test
    fun signalComesAboutFortyFiveSecondsAfterTheImpact() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        impact(60_000, 6.0, l)
        still(60_100, 70_000, l)
        var firedAt: Long? = null
        for (i in l) {
            val s = when (i) {
                is Input.Accel -> d.onAccelG(i.t, i.g)
                is Input.Fix -> d.onFix(i.t, i.speed, i.vario, i.phase, i.lat, i.lon, i.alt)
            }
            if (s != null && firedAt == null) firedAt = i.t
        }
        assertNotNull(firedAt)
        val after = firedAt!! - 60_000
        assertTrue("fired $after ms after impact", after in 46_000..47_000)
    }

    @Test
    fun dropThenWalkingDoesNot() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 120_000, l)
        impact(120_000, 6.0, l)
        walking(120_200, 180_000, l)
        assertNull(d.feed(l))
        assertEquals(CrashDetector.State.ARMED, d.state)
    }

    @Test
    fun hardTurbulenceInFlightDoesNot() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        // Spikes over 5 g every 8 s for five minutes, still flying at 9 m/s (a spiral or rough air).
        var t = 60_000L
        while (t < 360_000L) {
            flying(t, 3_000, l)
            impact(t + 3_000, 5.5, l)
            flying(t + 3_100, 4_900, l)
            t += 8_000
        }
        assertNull(d.feed(l))
        assertEquals(CrashDetector.State.ARMED, d.state)
    }

    @Test
    fun normalLandingDoesNot() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 300_000, l)
        // Slowing on the approach, a firm touchdown at 2.8 g, then standing and lying still for five minutes.
        for (i in 0 until 6) l += fix(300_000L + i * 1000, 7.0 - i, -1.0)
        impact(306_000, 2.8, l)
        still(306_500, 300_000, l, phase = FlightPhase.ON_GROUND)
        assertNull(d.feed(l))
    }

    @Test
    fun beforeTakeOffDoesNot() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        // Walking to launch, a phone dropped on the rocks, then lying still: never armed.
        walking(0, 60_000, l, phase = FlightPhase.ON_GROUND)
        l += fix(60_000, 5.0, 0.0, FlightPhase.ON_GROUND) // a quick jog, still on the ground
        impact(60_500, 8.0, l)
        still(61_000, 120_000, l, phase = FlightPhase.ON_GROUND)
        assertNull(d.feed(l))
        assertEquals(CrashDetector.State.DISARMED, d.state)
    }

    @Test
    fun harnessDroppedLongAfterLandingDoesNot() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 120_000, l)
        still(120_000, 30_000, l, phase = FlightPhase.ON_GROUND)
        walking(150_000, 60_000, l, phase = FlightPhase.ON_GROUND)
        impact(210_000, 6.0, l)
        still(210_200, 120_000, l, phase = FlightPhase.ON_GROUND)
        assertNull(d.feed(l))
    }

    @Test
    fun thresholdSettingIsRespected() {
        fun run(threshold: Double, g: Double): CrashSignal? {
            val l = ArrayList<Input>()
            flying(0, 60_000, l)
            impact(60_000, g, l)
            still(60_200, 60_000, l)
            return CrashDetector(threshold).feed(l)
        }
        assertNotNull(run(4.0, 4.5))
        assertNull(run(5.0, 4.5))
        assertNull(run(6.0, 5.9))
        assertNotNull(run(3.0, 3.2))
    }

    @Test
    fun flyingAgainAfterAnImpactDropsIt() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        impact(60_000, 6.0, l)
        flying(60_200, 10_000, l) // recovered and flew on
        still(70_200, 120_000, l) // then lands gently and sits still: no new impact, no signal
        assertNull(d.feed(l))
    }

    @Test
    fun climbingAgainAlsoDropsIt() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        impact(60_000, 6.0, l)
        // Hanging nearly still over a ridge in strong wind, but climbing at 1.5 m/s.
        for (i in 1..5) l += fix(60_000L + i * 1000, 0.5, 1.5)
        still(66_000, 120_000, l)
        assertNull(d.feed(l))
    }

    @Test
    fun noGpsAfterTheImpactStillTriggers() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        impact(60_000, 6.0, l)
        still(60_200, 60_000, l, withFixes = false)
        assertNotNull(d.feed(l))
    }

    @Test
    fun stillnessThatComesTooLateDoesNot() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        impact(60_000, 6.0, l)
        walking(60_200, 150_000, l) // 150 s moving about: a 45 s still window can no longer end within 3 minutes
        still(210_200, 120_000, l)
        assertNull(d.feed(l))
    }

    @Test
    fun tumblingRestartsTheWaitAndKeepsThePeak() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        impact(60_000, 5.0, l)
        impact(61_000, 8.0, l)
        impact(62_500, 4.5, l)
        still(62_700, 60_000, l)
        val s = d.feed(l)
        assertNotNull(s)
        assertEquals(62_500L, s!!.atMs)
        assertEquals(8.0, s.peakG, 1e-9)
    }

    @Test
    fun firesOnlyOnceUntilRearmed() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        impact(60_000, 6.0, l)
        still(60_200, 60_000, l)
        assertNotNull(d.feed(l))
        // A second knock while the countdown runs, without flying again: no second signal.
        val l2 = ArrayList<Input>()
        impact(121_000, 6.0, l2)
        still(121_200, 60_000, l2)
        assertNull(d.feed(l2))
        // "I'm OK", fly again, crash again: a new signal.
        d.rearm()
        val l3 = ArrayList<Input>()
        flying(190_000, 30_000, l3)
        impact(220_000, 6.0, l3)
        still(220_200, 60_000, l3)
        assertNotNull(d.feed(l3))
    }

    @Test
    fun flyingAgainRearmsAfterASignal() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        impact(60_000, 6.0, l)
        still(60_200, 60_000, l)
        assertNotNull(d.feed(l))
        val l2 = ArrayList<Input>()
        flying(130_000, 20_000, l2)
        d.feed(l2)
        assertEquals(CrashDetector.State.ARMED, d.state)
    }

    // ---------- review fixes 2 and 3: noise, late stillness, ridge soaring ----------

    @Test
    fun ridgeSoaringWithATurbulenceSpikeDoesNot() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        // Sinking out of a dive onto the ridge, then a 6 g jolt in a rotor gust.
        for (i in 0 until 3) l += fix(60_000L + i * 1000, 3.0, -1.6)
        impact(62_500, 6.0, l)
        // Then hanging still over the ridge in smooth lift: ground speed near nought, a calm phone, a gentle
        // climb of 0.3 m/s (the height moves, so this is flying, not lying on the ground).
        var t = 62_600L
        var k = 0
        while (t < 62_600L + 180_000L) {
            l += Input.Accel(t, 1.0 + 0.01 * ((k++ % 7) - 3))
            if ((t - 62_600L) % 1000 == 0L) {
                val s = (t - 62_600L) / 1000.0
                l += Input.Fix(t, 0.4, 0.3 + 0.1 * sin(s), FlightPhase.GLIDING, lat, lon, 1800.0 + 0.3 * s)
            }
            t += 100
        }
        assertNull(d.feed(l))
    }

    @Test
    fun ridgeSoaringBobbingUpAndDownDoesNot() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        impact(60_000, 5.0, l)
        // Speed near nought, the height swinging 8 m up and down every 40 s, the climb averaging nought.
        var t = 60_100L
        var k = 0
        while (t < 240_000L) {
            l += Input.Accel(t, 1.0 + 0.01 * ((k++ % 7) - 3))
            if ((t - 60_100L) % 1000 == 0L) {
                val a = 2 * PI * (t - 60_100L) / 40_000.0
                l += Input.Fix(t, 0.3, 0.4 * cos(a), FlightPhase.GLIDING, lat, lon, 1800.0 + 4 * sin(a))
            }
            t += 100
        }
        assertNull(d.feed(l))
    }

    @Test
    fun noisyGpsAfterARealCrashStillTriggers() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        impact(60_000, 7.0, l)
        // The phone lies still, but the GPS wanders: two in five fixes look restless (speed 2 m/s or a climb
        // of 0.7), positions jump about 8 m, the height jitters 1.5 m with a 9 m spike now and then.
        var t = 60_100L
        var k = 0
        var f = 0
        while (t < 60_100L + 120_000L) {
            l += Input.Accel(t, 1.0 + 0.01 * ((k++ % 7) - 3))
            if ((t - 60_100L) % 1000 == 0L) {
                val speed = if (f % 5 == 0) 2.0 else 0.6
                val vario = if (f % 5 == 2) 0.7 else 0.1 * sin(f.toDouble())
                val dn = 8.0 * sin(f * 1.7) / 111_195.0
                val de = 8.0 * cos(f * 2.3) / 111_195.0
                val alt = 1500.0 + 1.5 * sin(f * 0.9) + if (f % 20 == 7) 9.0 else 0.0
                l += Input.Fix(t, speed, vario, FlightPhase.GLIDING, lat + dn, lon + de, alt)
                f++
            }
            t += 100
        }
        assertNotNull(d.feed(l))
    }

    @Test
    fun aFewRestlessFixesWithoutPositionsStillTrigger() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        impact(60_000, 6.0, l)
        var t = 60_100L
        var k = 0
        var f = 0
        while (t < 60_100L + 90_000L) {
            l += Input.Accel(t, 1.0 + 0.01 * ((k++ % 7) - 3))
            if ((t - 60_100L) % 1000 == 0L) {
                // One fix in seven at 1.8 m/s (about 14 %), no position at all.
                l += Input.Fix(t, if (f++ % 7 == 3) 1.8 else 0.3, 0.05, FlightPhase.GLIDING, null, null, 1500.0)
            }
            t += 100
        }
        assertNotNull(d.feed(l))
    }

    @Test
    fun aCrashFoundTwoAndAHalfMinutesAfterTheImpactTriggers() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        impact(60_000, 6.5, l)
        walking(60_200, 100_000, l) // dragged by the wing, or crawling, for 100 s
        still(160_200, 60_000, l) // then lying still
        var firedAt: Long? = null
        for (i in l) {
            val s = when (i) {
                is Input.Accel -> d.onAccelG(i.t, i.g)
                is Input.Fix -> d.onFix(i.t, i.speed, i.vario, i.phase, i.lat, i.lon, i.alt)
            }
            if (s != null && firedAt == null) { firedAt = i.t; assertEquals(60_000L, s.atMs) }
        }
        assertNotNull(firedAt)
        assertTrue("fired at $firedAt", firedAt!! - 60_000 in 135_000..160_000)
    }

    @Test
    fun anImpactLongAfterTheLastFlyingFixDoesNotCount() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        flying(0, 60_000, l)
        // Seven seconds of slow, level fixes (a top landing), then a knock: more than 5 s since flying.
        for (i in 1..7) l += fix(60_000L + i * 1000, 1.0, 0.0)
        impact(67_500, 6.0, l)
        still(67_600, 120_000, l)
        assertNull(d.feed(l))
    }

    @Test
    fun hangingStillWithoutSinkThenAKnockDoesNotArm() {
        val d = CrashDetector()
        val l = ArrayList<Input>()
        // Ridge soaring at nought ground speed, climbing a little: never "moving like a glider" just before.
        for (i in 0 until 120) l += fix(i * 1000L, 0.5, 0.8, FlightPhase.CLIMBING)
        impact(120_500, 6.0, l)
        assertEquals(null, d.feed(l))
        assertEquals(CrashDetector.State.ARMED, d.state)
    }

    @Test
    fun rawReadingsAreTurnedIntoG() {
        val d = CrashDetector()
        d.onFix(0, 9.0, -1.0, FlightPhase.GLIDING)
        d.onAccel(500, 0f, 0f, 9.80665f * 5f)
        assertEquals(CrashDetector.State.WAITING, d.state)
    }

    @Test
    fun simulatedCrashTriggersTheChain() {
        val d = CrashDetector()
        d.arm()
        val s = d.feed(CrashDetector.simulatedCrash(1_000_000, lat, lon, 1500.0))
        assertNotNull(s)
        assertEquals(1500.0, s!!.alt!!, 1e-9)
        // Unarmed (no take-off yet and not armed by hand), the same sequence does nothing.
        val raw = CrashDetector().feed(CrashDetector.simulatedCrash(1_000_000, lat, lon, 1500.0).map {
            if (it is Input.Fix) it.copy(phase = FlightPhase.ON_GROUND) else it
        })
        assertNull(raw)
    }

    // ---------- settings ----------

    @Test
    fun crashSettingsRoundTripAndAreClamped() {
        val d = Prefs()
        assertFalse(d.crashOn)
        assertEquals(4.0, d.crashG, 1e-9)
        assertEquals(60, d.crashCountdownS)
        val p = d.copy(crashOn = true, crashG = 5.5, crashCountdownS = 90)
        assertEquals(p, Prefs.fromMap(p.toMap()))
        val bad = p.toMap().toMutableMap().apply { put("set.crashG", "9.0"); put("set.crashCount", 10) }
        val back = Prefs.fromMap(bad)
        assertEquals(4.0, back.crashG, 1e-9)
        assertEquals(60, back.crashCountdownS)
    }

    // ---------- countdown ----------

    private class FakeApi : LiveApi {
        val calls = ArrayList<String>()
        var raise: () -> LiveResult<Long> = { LiveResult.Ok(42L) }
        var cancelResult: () -> LiveResult<Unit> = { LiveResult.Ok(Unit) }
        var lastRaise: List<Any?> = emptyList()

        override suspend fun registerTrack(id: String, token: String, name: String): LiveResult<Unit> { calls += "register:$name"; return LiveResult.Ok(Unit) }
        override suspend fun pushPositions(id: String, token: String, points: List<LivePoint>, state: PilotState, battery: Int?) = LiveResult.Ok(points.size)
        override suspend fun setState(id: String, token: String, state: PilotState): LiveResult<Unit> = LiveResult.Ok(Unit)
        override suspend fun deleteTrack(id: String, token: String): LiveResult<Unit> = LiveResult.Ok(Unit)
        override suspend fun getTrack(id: String, sinceMs: Long): LiveResult<LiveTrack> = LiveResult.Failed(LiveResult.NO_TRACK)
        override suspend fun raiseAlert(id: String, token: String, kind: AlertKind, lat: Double?, lon: Double?, alt: Double?): LiveResult<Long> {
            calls += "raise"
            lastRaise = listOf(id, token, kind, lat, lon, alt)
            return raise()
        }
        override suspend fun cancelAlert(id: String, token: String, alertId: Long): LiveResult<Unit> { calls += "cancel:$alertId"; return cancelResult() }
        var cancelAllResult: () -> LiveResult<Unit> = { LiveResult.Ok(Unit) }
        override suspend fun cancelAlerts(id: String, token: String): LiveResult<Unit> { calls += "cancelAll"; return cancelAllResult() }
        override suspend fun createGroup(code: String, guideToken: String, name: String): LiveResult<Unit> = LiveResult.Ok(Unit)
        override suspend fun joinGroup(code: String, id: String, token: String): LiveResult<String> = LiveResult.Ok("")
        override suspend fun leaveGroup(id: String, token: String): LiveResult<Unit> = LiveResult.Ok(Unit)
        override suspend fun getGroup(code: String, guideToken: String): LiveResult<LiveGroup> = LiveResult.Failed(LiveResult.NO_GROUP)
        override suspend fun setPilotState(code: String, guideToken: String, pilotId: String, state: PilotState): LiveResult<Unit> = LiveResult.Ok(Unit)
        override suspend fun deleteGroup(code: String, guideToken: String): LiveResult<Unit> = LiveResult.Ok(Unit)
    }

    private val signal = CrashSignal(1_000, 6.2, -0.55, 35.6, 1820.0)

    private fun countdown(api: FakeApi?, registered: MutableList<Boolean> = ArrayList()) =
        CrashCountdown({ api }) { a, test -> registered += test; a.registerTrack("abc123def456", "t".repeat(32), if (test) "TEST pilot" else "pilot"); "abc123def456" to "t".repeat(32) }

    @Test
    fun countdownRunsOutOnce() {
        val c = countdown(FakeApi())
        assertTrue(c.start(signal, 10_000, 60))
        assertEquals(CrashPhase.COUNTDOWN, c.state.phase)
        assertEquals(60, c.secondsLeft(10_000))
        assertEquals(30, c.secondsLeft(40_000))
        assertEquals(1, c.secondsLeft(69_500))
        assertFalse(c.tick(69_999))
        assertTrue(c.tick(70_000))
        assertFalse(c.tick(71_000))
        assertEquals(CrashPhase.ALERTED, c.state.phase)
        assertEquals(AlertStatus.SENDING, c.state.alert)
    }

    @Test
    fun countdownIsClampedAndCannotStartTwice() {
        val c = countdown(FakeApi())
        assertTrue(c.start(signal, 0, 5))
        assertEquals(30_000L, c.state.endMs)
        assertFalse(c.start(signal.copy(atMs = 2), 1_000, 60))
        assertEquals(signal, c.state.signal)
        c.cancel(2_000)
        assertTrue(c.start(signal, 3_000, 500))
        assertEquals(3_000L + 120_000L, c.state.endMs)
    }

    @Test
    fun imOkInTheCountdownSendsNothing() = runBlocking {
        val api = FakeApi()
        val c = countdown(api)
        c.start(signal, 0, 60)
        assertEquals(CancelOutcome.BEFORE_ALERT, c.cancel(20_000))
        assertEquals(CrashPhase.IDLE, c.state.phase)
        assertFalse(c.tick(70_000))
        c.step(70_000)
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun expiryRaisesTheAlertWithThePosition() = runBlocking {
        val api = FakeApi()
        val reg = ArrayList<Boolean>()
        val c = countdown(api, reg)
        c.start(signal, 0, 60)
        c.tick(60_000)
        assertTrue(c.due(60_000))
        c.step(60_000)
        assertEquals(listOf("register:pilot", "raise"), api.calls)
        assertEquals(listOf<Any?>("abc123def456", "t".repeat(32), AlertKind.CRASH, -0.55, 35.6, 1820.0), api.lastRaise)
        assertEquals(AlertStatus.SENT, c.state.alert)
        assertEquals(42L, c.state.alertId)
        assertFalse(c.due(200_000))
        assertEquals(listOf(false), reg)
    }

    @Test
    fun simulatedCrashRegistersAsTest() = runBlocking {
        val api = FakeApi()
        val c = countdown(api)
        c.start(signal, 0, 30, test = true)
        c.tick(30_000)
        c.step(30_000)
        assertEquals("register:TEST pilot", api.calls.first())
        assertTrue(c.state.test)
    }

    @Test
    fun withoutTheServiceNothingIsSent() = runBlocking {
        val c = countdown(null)
        c.start(signal, 0, 60)
        assertTrue(c.tick(60_000))
        assertEquals(AlertStatus.NOT_SET_UP, c.state.alert)
        assertFalse(c.due(60_000))
        assertFalse(c.pending())
        assertEquals(CancelOutcome.NOT_SENT, c.cancel(70_000))
    }

    @Test
    fun offlineIsRetriedEveryThirtySeconds() = runBlocking {
        val api = FakeApi()
        api.raise = { LiveResult.Failed(LiveResult.OFFLINE, offline = true) }
        val c = countdown(api)
        c.start(signal, 0, 60)
        c.tick(60_000)
        c.step(60_000)
        assertEquals(AlertStatus.SENDING, c.state.alert)
        assertTrue(c.state.offline)
        assertFalse(c.due(89_999))
        assertTrue(c.due(90_000))
        api.raise = { LiveResult.Ok(7L) }
        c.step(90_000)
        assertEquals(AlertStatus.SENT, c.state.alert)
        assertEquals(7L, c.state.alertId)
        assertEquals(2, api.calls.count { it == "raise" })
    }

    @Test
    fun offlineGivesUpAfterThirtyMinutes() = runBlocking {
        val api = FakeApi()
        api.raise = { LiveResult.Failed(LiveResult.OFFLINE, offline = true) }
        val c = countdown(api)
        c.start(signal, 0, 60)
        c.tick(60_000)
        var t = 60_000L
        while (c.pending() && t < 60_000L + 40 * 60_000L) {
            if (c.due(t)) c.step(t)
            t += 1_000
        }
        assertEquals(AlertStatus.GAVE_UP, c.state.alert)
        val tries = api.calls.count { it == "raise" }
        assertTrue("tries $tries", tries in 59..61)
    }

    @Test
    fun refusalsStopAfterThree() = runBlocking {
        val api = FakeApi()
        api.raise = { LiveResult.Failed(LiveResult.BAD_TOKEN) }
        val c = countdown(api)
        c.start(signal, 0, 60)
        c.tick(60_000)
        var t = 60_000L
        while (c.pending() && t < 600_000L) {
            if (c.due(t)) c.step(t)
            t += 1_000
        }
        assertEquals(AlertStatus.GAVE_UP, c.state.alert)
        assertEquals(3, api.calls.count { it == "raise" })
    }

    @Test
    fun imOkAfterTheAlertCancelsItOnTheServer() = runBlocking {
        val api = FakeApi()
        val c = countdown(api)
        c.start(signal, 0, 60)
        c.tick(60_000)
        c.step(60_000)
        assertEquals(CancelOutcome.ALERT_CANCELLING, c.cancel(100_000))
        assertEquals(CrashPhase.IDLE, c.state.phase)
        assertTrue(c.due(100_000))
        c.step(100_000)
        assertTrue(api.calls.contains("cancel:42"))
        assertTrue(c.state.cancelDone)
        assertFalse(c.pending())
    }

    @Test
    fun cancelOfflineIsRetried() = runBlocking {
        val api = FakeApi()
        val c = countdown(api)
        c.start(signal, 0, 60)
        c.tick(60_000)
        c.step(60_000)
        api.cancelResult = { LiveResult.Failed(LiveResult.OFFLINE, offline = true) }
        c.cancel(100_000)
        c.step(100_000)
        assertTrue(c.state.cancelling)
        assertFalse(c.due(110_000))
        api.cancelResult = { LiveResult.Ok(Unit) }
        c.step(130_000)
        assertFalse(c.state.cancelling)
        assertTrue(c.state.cancelDone)
        assertEquals(2, api.calls.count { it == "cancel:42" })
    }

    @Test
    fun imOkWhileTheAlertIsOnItsWayCancelsItWhenItLands() = runBlocking {
        val api = FakeApi()
        lateinit var c: CrashCountdown
        api.raise = { c.cancel(61_000); LiveResult.Ok(9L) } // the pilot taps "I'm OK" mid-request
        c = countdown(api)
        c.start(signal, 0, 60)
        c.tick(60_000)
        c.step(60_000) // the alert lands, then its cancel goes straight out
        assertEquals(CrashPhase.IDLE, c.state.phase)
        assertTrue(api.calls.contains("cancel:9"))
        assertTrue(c.state.cancelDone)
    }

    @Test
    fun aPendingCancelSurvivesANewCountdown() = runBlocking {
        val api = FakeApi()
        val c = countdown(api)
        c.start(signal, 0, 60)
        c.tick(60_000)
        c.step(60_000)
        api.cancelResult = { LiveResult.Failed(LiveResult.OFFLINE, offline = true) }
        c.cancel(100_000)
        c.step(100_000)
        c.start(signal.copy(atMs = 120_000), 120_000, 60)
        assertTrue(c.state.cancelling)
        api.cancelResult = { LiveResult.Ok(Unit) }
        c.step(130_000)
        assertTrue(c.state.cancelDone)
        assertEquals(CrashPhase.COUNTDOWN, c.state.phase)
    }

    // ---------- review fix 1: alerts never stay stuck ----------

    @Test
    fun imOkAfterAnUnansweredSendClosesEveryAlert() = runBlocking {
        val api = FakeApi()
        api.raise = { LiveResult.Failed(LiveResult.OFFLINE, offline = true) } // a timeout: it may have arrived
        val c = countdown(api)
        c.start(signal, 0, 60)
        c.tick(60_000)
        c.step(60_000)
        assertTrue(c.state.mayBeOpen)
        assertEquals(CancelOutcome.ALERT_CANCELLING, c.cancel(70_000))
        assertTrue(c.state.cancelAll)
        c.step(70_000)
        assertTrue(api.calls.contains("cancelAll"))
        assertTrue(c.state.cancelDone)
        assertTrue(c.state.cancelDoneAll)
        assertFalse(c.pending())
    }

    @Test
    fun imOkBeforeAnyTryClosesNothing() = runBlocking {
        val api = FakeApi()
        val c = countdown(api)
        c.start(signal, 0, 60)
        c.tick(60_000) // run out, but the send has not been tried yet
        assertFalse(c.state.mayBeOpen)
        assertEquals(CancelOutcome.NOT_SENT, c.cancel(60_500))
        c.step(61_000)
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun aRefusedCancelFallsBackToClosingEveryAlert() = runBlocking {
        val api = FakeApi()
        val c = countdown(api)
        c.start(signal, 0, 60)
        c.tick(60_000)
        c.step(60_000)
        api.cancelResult = { LiveResult.Failed(LiveResult.BAD_INPUT) }
        c.cancel(100_000)
        var t = 100_000L
        while (c.pending() && t < 400_000L) { if (c.due(t)) c.step(t); t += 1_000 }
        assertEquals(3, api.calls.count { it == "cancel:42" })
        assertTrue(api.calls.contains("cancelAll"))
        assertTrue(c.state.cancelDone)
        assertTrue(c.state.cancelDoneAll)
    }

    @Test
    fun aNewAlertWaitsForAPendingCloseEverything() = runBlocking {
        val api = FakeApi()
        api.raise = { LiveResult.Failed(LiveResult.OFFLINE, offline = true) }
        val c = countdown(api)
        c.start(signal, 0, 60)
        c.tick(60_000)
        c.step(60_000)
        api.cancelAllResult = { LiveResult.Failed(LiveResult.OFFLINE, offline = true) }
        c.cancel(70_000)
        c.step(70_000) // close-everything waits for signal
        // A second crash runs out while it still waits: its alert is not sent before the close goes through.
        c.start(signal.copy(atMs = 100_000), 100_000, 30)
        c.tick(130_000)
        api.raise = { LiveResult.Ok(55L) }
        assertFalse(c.state.inFlight)
        c.step(130_000)
        assertEquals(AlertStatus.SENDING, c.state.alert)
        assertEquals(1, api.calls.count { it == "raise" })
        api.cancelAllResult = { LiveResult.Ok(Unit) }
        var t = 131_000L
        while (c.state.alert != AlertStatus.SENT && t < 400_000L) { if (c.due(t)) c.step(t); t += 1_000 }
        assertEquals(AlertStatus.SENT, c.state.alert)
        val all = api.calls.indexOfLast { it == "cancelAll" }
        val raise = api.calls.indexOfLast { it == "raise" }
        assertTrue("close first: ${api.calls}", all in 0 until raise)
        assertTrue(c.state.mayBeOpen)
    }

    @Test
    fun openAlertsCloseKnownIdsAndFallBackForUnknownOnes() = runBlocking {
        val api = FakeApi()
        assertTrue(OpenAlerts.close(api, "id", "tok", mapOf(AlertKind.CRASH to 42L)).ok)
        assertEquals(listOf("cancel:42"), api.calls)

        api.calls.clear()
        assertTrue(OpenAlerts.close(api, "id", "tok", mapOf(AlertKind.SOS to OpenAlerts.UNKNOWN)).ok)
        assertEquals(listOf("cancelAll"), api.calls)

        api.calls.clear()
        api.cancelResult = { LiveResult.Failed(LiveResult.BAD_INPUT) }
        assertTrue(OpenAlerts.close(api, "id", "tok", mapOf(AlertKind.CRASH to 42L, AlertKind.SOS to 43L)).ok)
        assertEquals(listOf("cancel:42", "cancel:43", "cancelAll"), api.calls)

        api.calls.clear()
        api.cancelResult = { LiveResult.Failed(LiveResult.OFFLINE, offline = true) }
        val r = OpenAlerts.close(api, "id", "tok", mapOf(AlertKind.CRASH to 42L))
        assertTrue(r is LiveResult.Failed && r.offline)
        assertEquals(listOf("cancel:42"), api.calls)
    }
}
