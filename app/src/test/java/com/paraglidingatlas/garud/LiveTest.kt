package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AlertKind
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.LiveBackoff
import com.paraglidingatlas.garud.data.LiveIdentity
import com.paraglidingatlas.garud.data.LiveJson
import com.paraglidingatlas.garud.data.LivePoint
import com.paraglidingatlas.garud.data.LiveQueue
import com.paraglidingatlas.garud.data.LiveQueueCore
import com.paraglidingatlas.garud.data.LiveResult
import com.paraglidingatlas.garud.data.LiveRetry
import com.paraglidingatlas.garud.data.LiveSession
import com.paraglidingatlas.garud.data.PilotState
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.record.LiveFeedLogic
import com.paraglidingatlas.garud.record.LiveSender
import com.paraglidingatlas.garud.record.LiveStatus
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Random

class LiveTest {

    private fun pt(t: Long, lat: Double = 0.5, lon: Double = 35.5) = LivePoint(t, lat, lon, 2100.4, 1.23, 9.87)

    // ---------- JSON ----------

    @Test
    fun pointRoundTrip() {
        val p = LivePoint(1_700_000_000_123, 0.5123456, 35.6543219, 2100.44, -1.234, 9.876)
        val back = LiveJson.pointFrom(LiveJson.point(p).toString())!!
        assertEquals(p.t, back.t)
        assertEquals(p.lat, back.lat, 1e-7)
        assertEquals(p.lon, back.lon, 1e-7)
        assertEquals(2100.4, back.alt!!, 1e-9)
        assertEquals(-1.23, back.vario!!, 1e-9)
        assertEquals(9.88, back.speed!!, 1e-9)
    }

    @Test
    fun pointWithoutOptionalFields() {
        val back = LiveJson.pointFrom("""{"t":5,"lat":1.5,"lon":2.5}""")!!
        assertNull(back.alt); assertNull(back.vario); assertNull(back.speed)
        assertNull(LiveJson.pointFrom("""{"t":5,"lat":1.5,"lon":2.5,"alt":null}""")!!.alt)
    }

    @Test
    fun damagedPointsAreSkipped() {
        assertNull(LiveJson.pointFrom(""))
        assertNull(LiveJson.pointFrom("""{"t":5,"lat":1.5,"lo"""))
        assertNull(LiveJson.pointFrom("""{"lat":1.5,"lon":2.5}"""))
        assertNull(LiveJson.pointFrom("""{"t":5,"lon":2.5}"""))
        assertNull(LiveJson.pointFrom("not json"))
    }

    @Test
    fun cleanKeepsOnlyWhatTheServerTakes() {
        assertNull(LiveJson.clean(LivePoint(1, 91.0, 0.5, null, null, null)))
        assertNull(LiveJson.clean(LivePoint(1, 0.5, -181.0, null, null, null)))
        assertNull(LiveJson.clean(LivePoint(1, Double.NaN, 0.5, null, null, null)))
        assertNull(LiveJson.clean(LivePoint(1, 0.0, 0.0, null, null, null)))
        assertNull(LiveJson.clean(LivePoint(-1, 1.0, 1.0, null, null, null)))
        val c = LiveJson.clean(LivePoint(1, 1.0, 1.0, Double.NaN, 500.0, -3.0))!!
        assertNull(c.alt); assertNull(c.vario); assertNull(c.speed)
        assertEquals(LivePoint(1, 1.0, 1.0, null, 2.0, 3.0), LiveJson.clean(LivePoint(1, 1.0, 1.0, 20000.0, 2.0, 3.0)))
    }

    @Test
    fun pushBodyHasTheNamedArguments() {
        val body = LiveJson.push("abcdefghijkl", "t".repeat(32), listOf(pt(1), LivePoint(2, 99.0, 0.0, null, null, null)), PilotState.FLYING, 120)
        assertEquals("abcdefghijkl", body.getString("p_id"))
        assertEquals("flying", body.getString("p_state"))
        assertEquals(100, body.getInt("p_battery"))
        assertEquals(1, body.getJSONArray("p_points").length()) // the bad point is left out
        val noBattery = LiveJson.push("abcdefghijkl", "t".repeat(32), emptyList(), PilotState.GROUND, null)
        assertTrue(noBattery.isNull("p_battery"))
        assertEquals(0, noBattery.getJSONArray("p_points").length())
    }

    @Test
    fun raiseBodyDropsAHalfPosition() {
        val ok = LiveJson.raise("abcdefghijkl", "x", AlertKind.CRASH, 0.5, 35.5, 1800.0)
        assertEquals("crash", ok.getString("p_kind"))
        assertEquals(0.5, ok.getDouble("p_lat"), 0.0)
        val half = LiveJson.raise("abcdefghijkl", "x", AlertKind.SOS, 0.5, null, Double.NaN)
        assertTrue(half.isNull("p_lat")); assertTrue(half.isNull("p_lon")); assertTrue(half.isNull("p_alt"))
    }

    @Test
    fun trackParses() {
        val body = """{"name":"TEST Anna","state":"crash","battery":71,"last_at":1700000000000,
            "points":[{"t":1,"lat":0.5,"lon":35.5,"alt":2000,"vario":null,"speed":10.5},{"t":2,"lat":0.6,"lon":35.6}],
            "alert":{"id":42,"kind":"crash","t":1700000000500,"lat":0.6,"lon":35.6}}"""
        val t = LiveJson.track(body)
        assertEquals("TEST Anna", t.name)
        assertEquals(PilotState.CRASH, t.state)
        assertEquals(71, t.battery)
        assertEquals(1_700_000_000_000, t.lastAt)
        assertEquals(2, t.points.size)
        assertNull(t.points[0].vario)
        assertEquals(10.5, t.points[0].speed!!, 0.0)
        assertEquals(42L, t.alert!!.id)
        assertEquals(AlertKind.CRASH, t.alert!!.kind)
        val quiet = LiveJson.track("""{"name":"Bo","state":"ground","battery":null,"last_at":5,"points":[],"alert":null}""")
        assertNull(quiet.alert); assertNull(quiet.battery); assertTrue(quiet.points.isEmpty())
        assertEquals(PilotState.GROUND, LiveJson.track("""{"state":"weird"}""").state)
    }

    @Test
    fun groupParses() {
        val body = """{"name":"Kerio Valley","pilots":[
            {"id":"3f2a9c0d1e4b5a67","name":"Anna","state":"need_pickup","battery":50,"last_at":10,"joined_at":4,"t":9,"lat":0.5,"lon":35.5,"alt":1500,"vario":0,"speed":0,"alert":null},
            {"id":"bbbbbbbbbbb2","name":"Bo","state":"ground","battery":null,"last_at":3,"t":null,"lat":null,"lon":null,"alt":null,"vario":null,"speed":null,
             "alert":{"id":7,"kind":"sos","t":3,"lat":null,"lon":null}}]}"""
        val g = LiveJson.group(body)
        assertEquals("Kerio Valley", g.name)
        assertEquals(2, g.pilots.size)
        assertEquals(PilotState.NEED_PICKUP, g.pilots[0].state)
        assertEquals(9L, g.pilots[0].last!!.t)
        assertNull(g.pilots[1].last)
        assertEquals(AlertKind.SOS, g.pilots[1].alert!!.kind)
        assertNull(g.pilots[1].alert!!.lat)
        assertEquals("3f2a9c0d1e4b5a67", g.pilots[0].id)
        assertEquals(4L, g.pilots[0].joinedAt)
        assertNull(g.pilots[1].joinedAt)
        assertEquals("Kerio Valley", LiveJson.groupName("""{"name":"Kerio Valley"}"""))
    }

    @Test
    fun errorCodes() {
        assertEquals("bad_token", LiveJson.errorCode(400, """{"code":"P0001","details":null,"hint":null,"message":"bad_token"}"""))
        assertEquals("code_taken", LiveJson.errorCode(400, """{"code":"P0001","message":"code_taken"}"""))
        assertEquals("http_404", LiveJson.errorCode(404, """{"code":"PGRST202","message":"Could not find the function public.get_track"}"""))
        assertEquals("http_401", LiveJson.errorCode(401, "<html>"))
        assertEquals("http_500", LiveJson.errorCode(500, null))
        assertTrue(LiveJson.retryable(503)); assertTrue(LiveJson.retryable(429)); assertFalse(LiveJson.retryable(400))
        // The hourly limit for new tracks and groups: try again later, like no signal.
        assertTrue(LiveJson.retryable(400, LiveResult.BUSY)); assertFalse(LiveJson.retryable(400, LiveResult.BAD_TOKEN))
        assertEquals("busy", LiveJson.errorCode(400, """{"code":"P0001","message":"busy"}"""))
    }

    @Test
    fun argsSendNullsAsJsonNull() {
        val o = JSONObject(LiveJson.args("p_a" to 1, "p_b" to null).toString())
        assertTrue(o.has("p_b")); assertTrue(o.isNull("p_b"))
    }

    // ---------- queue ----------

    @Test
    fun queueKeepsOrderAndConfirmsOnlyTheSentBatch() {
        val q = LiveQueueCore()
        (1L..5L).forEach { q.add(pt(it)) }
        val batch = q.peek(3)
        assertEquals(listOf(1L, 2L, 3L), batch.map { it.t })
        q.add(pt(6)) // arrives while sending
        assertEquals(3, q.confirm(batch))
        assertEquals(listOf(4L, 5L, 6L), q.all().map { it.t })
        // A second confirm of the same batch removes nothing.
        assertEquals(0, q.confirm(batch))
        assertEquals(3, q.size)
    }

    @Test
    fun capDropsATenthInOneGo() {
        val q = LiveQueueCore(cap = 100)
        assertEquals(10, q.dropStep)
        assertEquals(0, q.addAll((1L..100L).map { pt(it) }))
        assertEquals(10, q.add(pt(101))) // full: the oldest ten go at once
        assertEquals(91, q.size)
        assertEquals(11L, q.peek(1).first().t)
        // The next nine fit without dropping anything.
        assertEquals(0, q.addAll((102L..110L).map { pt(it) }))
        assertEquals(100, q.size)
        assertEquals(10, q.add(pt(111)))
    }

    @Test
    fun overflowWhileSendingConfirmsOnlyTheRestOfTheBatch() {
        // Bug before the fix: confirm(count) after the cap dropped part of the batch removed unsent new points.
        val q = LiveQueueCore(cap = 10)
        q.addAll((1L..10L).map { pt(it) })
        val batch = q.peek(5) // 1..5 sent
        q.add(pt(11)) // full: 1 is dropped (cap 10, step 1)
        q.add(pt(12)) // 2 dropped
        assertEquals(3, q.confirm(batch)) // only 3, 4, 5 were still waiting
        assertEquals((6L..12L).toList(), q.all().map { it.t })
    }

    @Test
    fun confirmAfterTheWholeBatchWasDroppedOrClearedRemovesNothing() {
        val q = LiveQueueCore(cap = 4)
        q.addAll((1L..4L).map { pt(it) })
        val batch = q.peek(2)
        q.addAll(listOf(pt(5), pt(6))) // 1 and 2 dropped
        assertEquals(0, q.confirm(batch))
        assertEquals(listOf(3L, 4L, 5L, 6L), q.all().map { it.t })
        q.clear()
        q.add(pt(7))
        assertEquals(0, q.confirm(listOf(pt(3), pt(4))))
        assertEquals(1, q.size)
    }

    @Test
    fun failedSendLosesNothing() {
        val q = LiveQueueCore()
        (1L..3L).forEach { q.add(pt(it)) }
        q.peek(2) // sent, but the server did not say Ok: no confirm
        assertEquals(3, q.size)
        assertEquals(1L, q.peek(1).first().t)
    }

    @Test
    fun queueCapDropsOldestFirst() {
        val q = LiveQueueCore(cap = 3)
        assertEquals(0, q.addAll(listOf(pt(1), pt(2), pt(3))))
        assertEquals(1, q.add(pt(4)))
        assertEquals(listOf(2L, 3L, 4L), q.all().map { it.t })
        assertEquals(20_000, LiveQueueCore().cap)
    }

    @Test
    fun queueFileSurvivesARestart() {
        val dir = Files.createTempDirectory("live").toFile()
        val f = File(dir, LiveQueue.FILE)
        val a = LiveQueue(f)
        (1L..4L).forEach { a.add(pt(it)) }
        a.confirm(a.peek(1))
        a.add(pt(5))
        a.add(LivePoint(6, 95.0, 0.0, null, null, null)) // unusable: never queued
        val b = LiveQueue(f) // the app restarted
        assertEquals(listOf(2L, 3L, 4L, 5L), b.peek(10).map { it.t })
        // A write cut off half way: the torn line is skipped, the rest kept.
        f.appendText("""{"t":7,"lat":0.5,"lo""")
        assertEquals(4, LiveQueue(f).size)
        dir.deleteRecursively()
    }

    @Test
    fun queueFileHonoursTheCap() {
        val dir = Files.createTempDirectory("live").toFile()
        val f = File(dir, LiveQueue.FILE)
        val a = LiveQueue(f, cap = 3)
        (1L..5L).forEach { a.add(pt(it)) }
        assertEquals(listOf(3L, 4L, 5L), LiveQueue(f, cap = 3).peek(10).map { it.t })
        a.clear()
        assertEquals(0, LiveQueue(f).size)
        dir.deleteRecursively()
    }

    // ---------- backoff and retry ----------

    @Test
    fun backoffSchedule() {
        val b = LiveBackoff()
        assertEquals(listOf(30_000L, 60_000L, 120_000L, 300_000L, 300_000L), List(5) { b.next() })
        b.reset()
        assertEquals(30_000L, b.next())
    }

    @Test
    fun retryWaitsWhileOfflineAndStopsOnOkOrRefusal() = runBlocking {
        var clock = 0L
        val waits = mutableListOf<Long>()
        var calls = 0
        val r = LiveRetry.untilDone(now = { clock }, sleep = { waits += it; clock += it }) {
            calls++
            if (calls < 3) LiveResult.Failed(LiveResult.OFFLINE, offline = true) else LiveResult.Ok(7L)
        }
        assertEquals(LiveResult.Ok(7L), r)
        assertEquals(listOf(30_000L, 60_000L), waits)

        calls = 0
        val refused = LiveRetry.untilDone(now = { clock }, sleep = { clock += it }) { calls++; LiveResult.Failed(LiveResult.BAD_TOKEN) }
        assertEquals(1, calls)
        assertFalse(refused.ok)
    }

    @Test
    fun retryGivesUpAfterMaxTime() = runBlocking {
        var clock = 0L
        var calls = 0
        val r = LiveRetry.untilDone(maxMs = 30 * 60_000L, everyMs = 30_000L, now = { clock }, sleep = { clock += it }) {
            calls++; LiveResult.Failed(LiveResult.OFFLINE, offline = true)
        }
        assertTrue(r is LiveResult.Failed && r.offline)
        assertEquals(61, calls) // at 0 s, then every 30 s for 30 minutes
    }

    // ---------- identity ----------

    @Test
    fun identityFormat() {
        val rnd = Random(1)
        repeat(200) {
            val id = LiveIdentity.newId(rnd)
            val token = LiveIdentity.newToken(rnd)
            assertTrue(id, Regex("^[a-z0-9]{12}$").matches(id))
            assertTrue(token, Regex("^[A-Za-z0-9]{32}$").matches(token))
            assertTrue(LiveIdentity.isValidId(id)); assertTrue(LiveIdentity.isValidToken(token))
        }
        assertNotEquals(LiveIdentity.newId(), LiveIdentity.newId())
        assertFalse(LiveIdentity.isValidId("ABCDEFGHIJKL"))
        assertFalse(LiveIdentity.isValidId("abc"))
        assertFalse(LiveIdentity.isValidToken("x".repeat(31)))
        assertFalse(LiveIdentity.isValidToken(null))
    }

    // ---------- the feed's pure part ----------

    @Test
    fun onePointPerInterval() {
        val l = LiveFeedLogic(everyMs = 30_000)
        val made = (0L..120L).mapNotNull { s -> l.onFix(1_000_000 + s * 1000, 0.5, 35.5, 2000.0, 1.0, 9.0) }
        assertEquals(listOf(0L, 30L, 60L, 90L, 120L), made.map { (it.t - 1_000_000) / 1000 })
        // 15 s and 60 s settings.
        val fast = LiveFeedLogic(15_000)
        assertEquals(9, (0L..120L).count { s -> fast.onFix(s * 1000, 1.0, 1.0, null, null, null) != null })
        val slow = LiveFeedLogic(60_000)
        assertEquals(3, (0L..120L).count { s -> slow.onFix(s * 1000, 1.0, 1.0, null, null, null) != null })
    }

    @Test
    fun aFixClockJumpingBackStartsAgain() {
        val l = LiveFeedLogic(30_000)
        l.onFix(100_000, 1.0, 1.0, null, null, null)
        assertTrue(l.onFix(50_000, 1.0, 1.0, null, null, null) != null)
    }

    @Test
    fun stateFollowsTakeOffAndLanding() {
        val l = LiveFeedLogic(30_000)
        assertEquals(PilotState.GROUND, l.state)
        assertTrue(l.onEvent(FlightEvent.TakeOff(1)))
        assertEquals(PilotState.FLYING, l.state)
        assertFalse(l.onEvent(FlightEvent.GlideStarted(2)))
        assertTrue(l.onEvent(FlightEvent.Landing(3)))
        assertEquals(PilotState.GROUND, l.state)
    }

    @Test
    fun sendsAtMostEveryThirtySeconds() {
        val l = LiveFeedLogic(15_000)
        assertFalse(l.sendDue(0, null, queued = 0, stateDirty = false, notBeforeMs = 0))
        assertTrue(l.sendDue(0, null, queued = 1, stateDirty = false, notBeforeMs = 0))
        assertFalse(l.sendDue(29_000, 0, queued = 2, stateDirty = false, notBeforeMs = 0))
        assertTrue(l.sendDue(30_000, 0, queued = 2, stateDirty = false, notBeforeMs = 0))
        assertTrue(l.sendDue(30_000, 0, queued = 0, stateDirty = true, notBeforeMs = 0))
        // No signal: wait out the backoff.
        assertFalse(l.sendDue(40_000, 0, queued = 2, stateDirty = false, notBeforeMs = 60_000))
        assertTrue(l.sendDue(60_000, 0, queued = 2, stateDirty = false, notBeforeMs = 60_000))
    }

    @Test
    fun wakesAtTheNextDueTime() {
        val l = LiveFeedLogic(15_000)
        // Nothing to send: wait for a point or a state, no timer.
        assertNull(l.nextSendAt(0, queued = 0, stateDirty = false, notBeforeMs = 0))
        // Never tried: due at once.
        assertTrue(l.nextSendAt(null, queued = 1, stateDirty = false, notBeforeMs = 0)!! <= 0)
        assertEquals(30_000L, l.nextSendAt(0, queued = 1, stateDirty = false, notBeforeMs = 0))
        assertEquals(30_000L, l.nextSendAt(0, queued = 0, stateDirty = true, notBeforeMs = 0))
        // Backoff later than the interval wins.
        assertEquals(60_000L, l.nextSendAt(0, queued = 1, stateDirty = false, notBeforeMs = 60_000))
        // It agrees with sendDue: false just before, true at the time.
        for ((last, nb) in listOf(0L to 0L, 0L to 60_000L, 10_000L to 5_000L)) {
            val at = l.nextSendAt(last, 3, false, nb)!!
            assertFalse(l.sendDue(at - 1, last, 3, false, nb))
            assertTrue(l.sendDue(at, last, 3, false, nb))
        }
    }

    // ---------- sender: one send at a time, confirm by points ----------

    @Test
    fun sendsOnOneQueueNeverOverlap(): Unit = runBlocking {
        val dir = Files.createTempDirectory("live").toFile()
        val q = LiveQueue(File(dir, LiveQueue.FILE))
        (1L..1200L).forEach { q.add(pt(it * 1000)) }
        val got = java.util.Collections.synchronizedList(mutableListOf<Long>())
        val inFlight = java.util.concurrent.atomic.AtomicInteger(0)
        var overlap = false
        val push: suspend (List<LivePoint>) -> LiveResult<Int> = { batch ->
            if (inFlight.incrementAndGet() > 1) overlap = true
            kotlinx.coroutines.delay(20)
            got.addAll(batch.map { it.t })
            inFlight.decrementAndGet()
            LiveResult.Ok(batch.size)
        }
        // The final send of a stopped recording and the first of a new one, at the same time.
        val a = launch(kotlinx.coroutines.Dispatchers.Default) { LiveSender.drain(q, push) }
        val b = launch(kotlinx.coroutines.Dispatchers.Default) { LiveSender.drain(q, push) }
        a.join(); b.join()
        assertFalse("two sends overlapped", overlap)
        assertEquals(0, q.size)
        assertEquals("every point sent exactly once", (1L..1200L).map { it * 1000 }, got.toList())
        dir.deleteRecursively()
    }

    @Test
    fun senderKeepsPointsOnFailureAndDropsABadBatch(): Unit = runBlocking {
        val dir = Files.createTempDirectory("live").toFile()
        val q = LiveQueue(File(dir, LiveQueue.FILE))
        (1L..3L).forEach { q.add(pt(it)) }
        val off = LiveSender.drain(q, { LiveResult.Failed(LiveResult.OFFLINE, offline = true) })
        assertEquals(0, off.sent); assertEquals(3, q.size)
        // Points added while a send is out are kept: only the sent batch is confirmed.
        val out = LiveSender.drain(q, { batch -> q.add(pt(99)); LiveResult.Ok(batch.size) })
        assertEquals(3, out.sent); assertEquals(listOf(99L), q.peek(10).map { it.t })
        val bad = LiveSender.drain(q, { LiveResult.Failed(LiveResult.BAD_INPUT) })
        assertEquals(LiveResult.BAD_INPUT, bad.failure?.code); assertEquals(0, q.size)
        dir.deleteRecursively()
    }

    @Test
    fun trackNames() {
        assertEquals("Anna", LiveFeedLogic.trackName(" Anna ", false))
        assertEquals("TEST Anna", LiveFeedLogic.trackName("Anna", true))
        assertEquals("Pilot", LiveFeedLogic.trackName("", false))
        assertEquals(40, LiveFeedLogic.trackName("x".repeat(80), true).length)
    }

    @Test
    fun chipWords() {
        assertNull(LiveStatus(LiveStatus.Kind.OFF).chip)
        assertEquals("Live", LiveStatus(LiveStatus.Kind.SENDING).chip)
        assertEquals("Live · no signal", LiveStatus(LiveStatus.Kind.QUEUED, queued = 12, offline = true).chip)
        assertEquals("Live · 12 queued", LiveStatus(LiveStatus.Kind.QUEUED, queued = 12).chip)
        assertEquals("Live · not set up", LiveStatus(LiveStatus.Kind.NOT_SET_UP).chip)
    }

    // ---------- battery on the debrief ----------

    @Test
    fun sessionTextAndAttach() {
        val s = LiveSession(1_000_000, 2_000_000, 86, 71, 112)
        assertEquals("Live tracking: 112 points sent, battery 86% to 71%", s.text)
        assertEquals("Live tracking: 1 point sent", LiveSession(0, 1, null, 50, 1).text)
        assertEquals(s, LiveSession.fromJson(s.toJson().toString()))

        val files = Files.createTempDirectory("files").toFile()
        val flight = File(files, "flights/20261224-100000").apply { mkdirs() }
        File(files, LiveSession.LAST).writeText(s.toJson().toString())
        // Another flight's debrief does not take it.
        assertNull(LiveSession.forFlight(files, File(files, "flights/other").apply { mkdirs() }, 9_000_000))
        // Its own flight does, and keeps it.
        assertEquals(s, LiveSession.forFlight(files, flight, 1_010_000))
        assertFalse(File(files, LiveSession.LAST).exists())
        assertEquals(s, LiveSession.forFlight(files, flight, 1_010_000))
        files.deleteRecursively()
    }

    // ---------- settings ----------

    @Test
    fun livePrefsRoundTrip() {
        val p = Prefs(pilotName = "Anna", liveOn = true, liveEverySec = 15)
        assertEquals(p, Prefs.fromMap(p.toMap().filterValues { it != null }))
        val d = Prefs()
        assertFalse(d.liveOn); assertEquals(30, d.liveEverySec); assertEquals("", d.pilotName)
        assertEquals(30, Prefs.fromMap(mapOf("set.liveEvery" to 7)).liveEverySec)
    }
}
