package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.ActiveFlight
import com.paraglidingatlas.garud.data.ArmPhase
import com.paraglidingatlas.garud.data.ArmStep
import com.paraglidingatlas.garud.data.Armed
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.EventDetector
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightJournal
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.Grade
import com.paraglidingatlas.garud.data.Preflight
import com.paraglidingatlas.garud.data.RecordingHealth
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.WindEstimator
import com.paraglidingatlas.garud.record.ArmSignal
import com.paraglidingatlas.garud.record.FlightRecorder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Wave 5, R3 and R4: pre-flight grading, recording problems, armed mode, and resuming a recording after a kill. */
class Wave5RecordingTest {

    @get:Rule val tmp = TemporaryFolder()

    @After fun tearDown() {
        FlightRecorder.onArm = null
        if (FlightRecorder.state.value.recording) FlightRecorder.stop()
    }

    // ---------- R3a pre-flight grading ----------

    @Test fun preflightLocation() {
        assertEquals(Grade.RED, Preflight.location(false, true).grade)
        assertEquals(Grade.RED, Preflight.location(true, false).grade)
        assertEquals(Grade.GREEN, Preflight.location(true, true).grade)
    }

    @Test fun preflightAccuracy() {
        assertEquals(Grade.GREEN, Preflight.accuracy(true, 6f, 5_000).grade)
        assertEquals("± 6 m", Preflight.accuracy(true, 6f, 5_000).line)
        assertEquals(Grade.AMBER, Preflight.accuracy(true, 10f, 5_000).grade)
        assertEquals(Grade.AMBER, Preflight.accuracy(true, 29f, 5_000).grade)
        assertEquals(Grade.RED, Preflight.accuracy(true, 30f, 5_000).grade)
        assertEquals(Grade.AMBER, Preflight.accuracy(true, null, 59_000).grade)
        assertEquals(Grade.RED, Preflight.accuracy(true, null, 60_000).grade)
        assertEquals(Grade.RED, Preflight.accuracy(false, 5f, 5_000).grade)
    }

    @Test fun preflightOtherRows() {
        assertEquals(Grade.AMBER, Preflight.barometer(false, false).grade)
        assertEquals("None: climb from GPS, slower", Preflight.barometer(false, false).line)
        assertEquals(Grade.AMBER, Preflight.barometer(true, false).grade)
        assertEquals(Grade.GREEN, Preflight.barometer(true, true).grade)
        // The strap is never red: a flight without it still records.
        assertEquals(Grade.AMBER, Preflight.strap(false, null).grade)
        assertEquals(Grade.AMBER, Preflight.strap(true, null).grade)
        assertEquals("Connected · 72 bpm", Preflight.strap(true, 72).line)
        assertEquals(Grade.RED, Preflight.battery(19, false).grade)
        assertEquals(Grade.AMBER, Preflight.battery(20, false).grade)
        assertEquals(Grade.GREEN, Preflight.battery(80, true).grade)
        assertEquals("80% · charging", Preflight.battery(80, true).line)
        assertEquals(Grade.AMBER, Preflight.battery(null, false).grade)
        assertEquals(Grade.AMBER, Preflight.batterySaving(false).grade)
        assertEquals(Grade.GREEN, Preflight.batterySaving(true).grade)
        assertEquals(Grade.AMBER, Preflight.notifications(false).grade)
    }

    @Test fun preflightSummary() {
        val rows = listOf(Preflight.location(true, true), Preflight.battery(10, false), Preflight.strap(false, null))
        assertEquals(Grade.RED, Preflight.overall(rows))
        assertEquals("1 to fix, 1 to check", Preflight.summary(rows))
        assertEquals("All green", Preflight.summary(listOf(Preflight.location(true, true))))
        assertEquals(Grade.GREEN, Preflight.overall(emptyList()))
    }

    // ---------- R3d problems ----------

    @Test fun recordingProblems() {
        val now = 1_000_000L
        assertEquals("Location is off: turn it on to keep recording", RecordingHealth.problem(false, now, true, now, now))
        assertNull(RecordingHealth.problem(true, null, true, null, now)) // no fix yet: the screen says "Waiting for GPS"
        assertNull(RecordingHealth.problem(true, now - 29_000, false, null, now))
        assertEquals("No GPS fix for 40 s", RecordingHealth.problem(true, now - 42_000, false, null, now))
        assertEquals("No GPS fix for 3 min", RecordingHealth.problem(true, now - 200_000, false, null, now))
        assertEquals("Barometer stopped: climb from GPS", RecordingHealth.problem(true, now, true, now - 12_000, now))
        assertNull(RecordingHealth.problem(true, now, true, now - 1_000, now))
    }

    // ---------- R4 the state machine ----------

    private fun s(t: Long, speed: Float = 0f, vario: Float = 0f, alt: Double = 1200.0) = Sample(t, 0.67, 35.5, alt, alt, speed, vario, null)

    @Test fun armedBeginsAtTakeOffAndStopsAMinuteAfterLanding() {
        val a = Armed(0, autoStop = true)
        assertEquals(ArmStep.NONE, a.onFix(s(1_000), emptyList()))
        assertEquals(ArmStep.BEGIN, a.onFix(s(20_000, 8f), listOf(FlightEvent.TakeOff(10_000))))
        assertEquals(10_000L, a.takeOffT)
        assertEquals(ArmStep.NONE, a.onFix(s(500_000, alt = 700.0), listOf(FlightEvent.Landing(440_000))))
        assertEquals(ArmPhase.LANDED_WAIT, a.phase)
        assertEquals(ArmStep.NONE, a.onFix(s(530_000, alt = 700.0), emptyList()))
        assertEquals(ArmStep.NONE, a.onFix(s(540_000, speed = 3f, alt = 700.0), emptyList())) // walking fast: the wait starts again
        assertEquals(ArmStep.NONE, a.onFix(s(560_000, alt = 700.0), emptyList()))
        assertEquals(ArmStep.NONE, a.onFix(s(619_000, alt = 700.0), emptyList()))
        assertEquals(ArmStep.STOP, a.onFix(s(620_000, speed = 1.2f, alt = 700.0), emptyList()))
        assertEquals(ArmPhase.STOP, a.phase)
    }

    @Test fun armedRelaunchAndNoAutoStop() {
        val a = Armed(0, autoStop = true)
        a.onFix(s(20_000), listOf(FlightEvent.TakeOff(10_000)))
        a.onFix(s(500_000), listOf(FlightEvent.Landing(440_000)))
        assertEquals(ArmStep.NONE, a.onFix(s(530_000, 6f), listOf(FlightEvent.TakeOff(520_000))))
        assertEquals(ArmPhase.FLYING, a.phase)
        val b = Armed(0, autoStop = false)
        b.onFix(s(20_000), listOf(FlightEvent.TakeOff(10_000)))
        b.onFix(s(500_000), listOf(FlightEvent.Landing(440_000)))
        for (t in 501_000L..900_000L step 1000) assertEquals(ArmStep.NONE, b.onFix(s(t), emptyList()))
        assertEquals(ArmPhase.FLYING, b.phase)
    }

    @Test fun armedTimesOutAfterFourHoursAndStartsByHand() {
        val a = Armed(1_000, autoStop = true)
        assertEquals(ArmStep.NONE, a.tick(1_000 + Armed.MAX_ARMED_MS - 1))
        assertEquals(ArmStep.TIMED_OUT, a.tick(1_000 + Armed.MAX_ARMED_MS))
        assertEquals(ArmStep.NONE, a.onFix(s(1), listOf(FlightEvent.TakeOff(0)))) // too late
        val b = Armed(0, autoStop = true)
        assertEquals(ArmStep.BEGIN, b.startNow(5_000))
        assertEquals(ArmStep.NONE, b.tick(Armed.MAX_ARMED_MS * 2)) // flying: no time-out
    }

    @Test fun dropBeforeKeepsTheRecentPart() {
        val l = (0 until 10).map { it * 1000L }.toMutableList()
        Armed.dropBefore(l, 4_500) { it }
        assertEquals(listOf(5000L, 6000L, 7000L, 8000L, 9000L), l)
        Armed.dropBefore(l, 0) { it }
        assertEquals(5, l.size)
    }

    /** Simulated flight data, armed: standing on launch first, as [DemoFlight] does when armed. */
    private fun armedDemoFlight(base: Long, groundS: Int = 40, plannedS: Int = 700): List<Pair<Sample, List<Int>>> {
        val out = ArrayList<Pair<Sample, List<Int>>>()
        for (i in 0 until groundS) out += Armed.demoGround(base + i * 1000L, i)
        val gen = DemoFlights.Generator(seed = 7, plannedS = plannedS)
        var t = base + groundS * 1000L
        var after = 0
        while (after < 180 && out.size < 6 * 3600) {
            val tick = gen.next(t)
            out += tick.sample to tick.rrMs
            if (gen.landed) after++
            t += 1000
        }
        return out
    }

    @Test fun armedPipelineOnTheSimulatedFlight() {
        val flight = armedDemoFlight(1_000_000)
        val d = EventDetector()
        val a = Armed(1_000_000, autoStop = true)
        val kept = ArrayList<Sample>()
        var track: Double? = null
        var begun: Long? = null
        var stopAt: Long? = null
        for ((i, p) in flight.withIndex()) {
            val sm = p.first
            if (i > 0) {
                val q = flight[i - 1].first
                if (Stats.haversine(q.lat, q.lon, sm.lat, sm.lon) > 2.0) track = WindEstimator.bearing(q.lat, q.lon, sm.lat, sm.lon)
            }
            kept += sm
            val ev = d.add(sm, track)
            when (a.onFix(sm, ev)) {
                ArmStep.BEGIN -> { begun = a.takeOffT; Armed.dropBefore(kept, begun!! - Armed.KEEP_BEFORE_TAKEOFF_MS) { it.t } }
                ArmStep.STOP -> { stopAt = sm.t; break }
                else -> if (begun == null) Armed.dropBefore(kept, sm.t - Armed.KEEP_ARMED_MS) { it.t }
            }
        }
        assertNotNull(begun)
        val takeOff = begun!!
        // Take-off found in the first seconds of the launch run, not on the ground.
        assertTrue("take-off at ${takeOff - 1_000_000}", takeOff >= 1_000_000 + 39_000 && takeOff <= 1_000_000 + 60_000)
        // The 40 s on launch before it are kept (all there was, under the 60 s allowed).
        assertEquals(1_000_000L, kept.first().t)
        assertNotNull("stops by itself after landing", stopAt)
        assertTrue(flight.last().first.t >= stopAt!!)
    }

    @Test fun recorderArmedKeepsTheMinuteBeforeTakeOffAndStopsAfterLanding() {
        val base = System.currentTimeMillis() - 3 * 3600_000L
        val flight = armedDemoFlight(base, groundS = 150, plannedS = 600)
        val signals = ArrayList<ArmSignal>()
        FlightRecorder.onArm = { signals += it }
        FlightRecorder.start(hasBarometer = true, demo = true, armed = true, autoStop = true)
        var maxArmedBuffer = 0
        for ((sm, rr) in flight) {
            FlightRecorder.onBaro(sm.baroAlt ?: sm.gpsAlt, sm.vario.toDouble())
            FlightRecorder.onHeartRate(sm.hr ?: 0, rr)
            FlightRecorder.onLocation(sm.t, sm.lat, sm.lon, sm.gpsAlt, sm.speed)
            val st = FlightRecorder.state.value
            if (st.armed) maxArmedBuffer = maxOf(maxArmedBuffer, st.samples)
            if (signals.any { it is ArmSignal.AutoStop }) break
        }
        assertTrue("buffer $maxArmedBuffer", maxArmedBuffer in 100..121)
        val began = signals.filterIsInstance<ArmSignal.Began>().single()
        assertNotNull(began.takeOff)
        val takeOff = began.takeOff!!.t
        assertTrue(signals.any { it is ArmSignal.AutoStop })
        assertFalse(FlightRecorder.state.value.armed)
        val rec = FlightRecorder.stop()
        assertFalse(rec.armed)
        val first = rec.samples.first().t
        assertTrue("kept from ${takeOff - first} ms before", takeOff - first in 59_000..60_000)
        assertEquals(FlightEvent.TakeOff(takeOff), rec.extras.events.first())
        assertEquals(1, rec.extras.events.count { it is FlightEvent.TakeOff })
        assertTrue(rec.extras.events.any { it is FlightEvent.Landing })
        assertTrue(rec.samples.zipWithNext().all { (x, y) -> y.t > x.t })
    }

    @Test fun handStartedFlightNeverStopsByItself() {
        val signals = ArrayList<ArmSignal>()
        FlightRecorder.onArm = { signals += it }
        FlightRecorder.start(hasBarometer = true, demo = true)
        for ((sm, _) in armedDemoFlight(System.currentTimeMillis(), plannedS = 400)) {
            FlightRecorder.onBaro(sm.baroAlt ?: sm.gpsAlt, sm.vario.toDouble())
            FlightRecorder.onLocation(sm.t, sm.lat, sm.lon, sm.gpsAlt, sm.speed)
        }
        assertTrue(signals.isEmpty())
        assertTrue(FlightRecorder.stop().extras.events.any { it is FlightEvent.Landing })
    }

    @Test fun armedStartNowAndTimeOut() {
        val signals = ArrayList<ArmSignal>()
        FlightRecorder.onArm = { signals += it }
        FlightRecorder.start(hasBarometer = false, armed = true, autoStop = true)
        val t0 = System.currentTimeMillis()
        for (i in 0 until 90) FlightRecorder.onLocation(t0 + i * 1000L, 0.67, 35.5, 2300.0, 0f)
        FlightRecorder.startNow()
        assertNull((signals.single() as ArmSignal.Began).takeOff)
        assertFalse(FlightRecorder.state.value.armed)
        assertFalse(FlightRecorder.state.value.autoStop)
        assertEquals(61, FlightRecorder.state.value.samples) // the minute before "Start now"
        FlightRecorder.stop()

        signals.clear()
        FlightRecorder.start(hasBarometer = false, armed = true, autoStop = true)
        FlightRecorder.tick(System.currentTimeMillis() + Armed.MAX_ARMED_MS + 1, gpsOn = true)
        assertTrue(signals.single() is ArmSignal.TimedOut)
        val rec = FlightRecorder.stop()
        assertTrue(rec.armed) // the driver throws it away: nothing flown
    }

    @Test fun problemShowsOnTheLiveState() {
        FlightRecorder.start(hasBarometer = false)
        FlightRecorder.tick(System.currentTimeMillis(), gpsOn = false)
        assertEquals("Location is off: turn it on to keep recording", FlightRecorder.state.value.problem)
        FlightRecorder.tick(System.currentTimeMillis(), gpsOn = true)
        assertNull(FlightRecorder.state.value.problem)
        FlightRecorder.stop()
    }

    // ---------- R3c journal, resume and recovery ----------

    @Test fun activeFlightRoundTrip() {
        val a = ActiveFlight(startMs = 1_000, demo = false, armed = true, autoStop = true, armedAtMs = 1_000, takeOffMs = null, updatedMs = 5_000)
        assertEquals(a, ActiveFlight.fromJson(a.toJson()))
        val b = a.copy(armed = false, takeOffMs = 3_000)
        assertEquals(b, ActiveFlight.fromJson(b.toJson()))
        assertNull(ActiveFlight.fromJson("{not json"))
        val dir = File(tmp.root, "in-flight")
        val j = FlightJournal.openIn(dir)
        j.writeActive(b)
        assertEquals(b, FlightJournal.readActive(dir))
        j.endActive()
        assertNull(FlightJournal.readActive(dir))
    }

    /** A simulated flight with two minutes standing still after landing, so the landing is found. */
    private fun flightSamples(base: Long): List<Sample> {
        val f = DemoFlights.build(seed = 3, startMs = base, plannedS = 900).first
        val last = f.last()
        return f + (1..120).map { last.copy(t = last.t + it * 1000L, speed = 0f, vario = 0f) }
    }

    @Test fun planResumesOnlyAFreshActiveJournal() {
        val now = System.currentTimeMillis()
        val dir = File(tmp.root, "in-flight")
        assertEquals(FlightJournal.Companion.Plan.NONE, FlightJournal.plan(dir, now))
        val j = FlightJournal.openIn(dir)
        val samples = flightSamples(now - 600_000).take(300)
        samples.forEach { j.add(it) }
        // No active.json: a journal from before Wave 5, or one whose recording ended: recovered.
        assertEquals(FlightJournal.Companion.Plan.RECOVER, FlightJournal.plan(dir, now))
        // Wave 5 fix: freshness from the phone's clock only (updatedMs, about once a minute), not the fixes' GPS time.
        j.writeActive(ActiveFlight(startMs = samples.first().t, updatedMs = samples.last().t))
        assertEquals(samples.last().t, FlightJournal.lastSampleT(dir))
        assertEquals(FlightJournal.Companion.Plan.RESUME, FlightJournal.plan(dir, samples.last().t + 14 * 60_000))
        assertEquals(FlightJournal.Companion.Plan.RECOVER, FlightJournal.plan(dir, samples.last().t + 16 * 60_000))
        j.writeActive(ActiveFlight(startMs = samples.first().t, demo = true))
        assertEquals(FlightJournal.Companion.Plan.RECOVER, FlightJournal.plan(dir, samples.last().t))
    }

    @Test fun recoverySkipsAFreshJournalBeingResumed() {
        val now = System.currentTimeMillis()
        val live = File(tmp.root, "in-flight")
        val j = FlightJournal.openIn(live)
        flightSamples(now - 300_000).take(200).forEach { j.add(it) }
        j.writeActive(ActiveFlight(startMs = now - 300_000, updatedMs = now))
        assertEquals(FlightJournal.Companion.Plan.RESUME, FlightJournal.plan(live, now))
        // The app resumes it, so recovery keeps the live journal (as with a recording running).
        assertTrue(FlightJournal.recoverAll(live, recordingNow = true) { "x" }.isEmpty())
        assertEquals(200, FlightJournal.read(live).samples.size)
        // Stale: recovered as before.
        assertEquals(FlightJournal.Companion.Plan.RECOVER, FlightJournal.plan(live, now + 20 * 60_000))
        assertEquals(listOf("id"), FlightJournal.recoverAll(live, recordingNow = false) { "id" })
        assertFalse(live.exists())
    }

    @Test fun resumeAppendsAfterALineCutShort() {
        val now = System.currentTimeMillis()
        val dir = File(tmp.root, "in-flight")
        val j = FlightJournal.openIn(dir)
        val samples = flightSamples(now - 900_000)
        samples.take(100).forEach { j.add(it) }
        j.writeActive(ActiveFlight(startMs = now - 900_000, updatedMs = now))
        j.close()
        File(dir, "samples.csv").appendText("1700000,0.67") // killed mid-line
        val r = FlightJournal.resumeIn(dir, now)!!
        assertEquals(100, r.contents.samples.size)
        samples.drop(100).take(50).forEach { r.journal.add(it) }
        r.journal.close()
        val back = FlightJournal.read(dir).samples
        assertEquals(samples.take(150).map { it.t }, back.map { it.t })
        assertNull(FlightJournal.resumeIn(dir, now + 16 * 60_000))
    }

    @Test fun resumedFlightSavesAsOneFlightInTimeOrder() {
        val base = System.currentTimeMillis() - 3600_000L
        val samples = flightSamples(base)
        val dir = File(tmp.root, "in-flight")
        // First part, recorded into a journal; then Android stops the app (no stop, no discard).
        FlightRecorder.start(hasBarometer = true, journal = FlightJournal.openIn(dir))
        val cut = 500
        for (sm in samples.take(cut)) {
            FlightRecorder.onBaro(sm.baroAlt!!, sm.vario.toDouble())
            FlightRecorder.onLocation(sm.t, sm.lat, sm.lon, sm.gpsAlt, sm.speed)
        }
        val before = FlightRecorder.state.value
        assertTrue(before.phase != FlightPhase.ON_GROUND)
        val eventsBefore = FlightRecorder.stop().extras.events // the process dies: what was in memory is gone

        val r = FlightJournal.resumeIn(dir, System.currentTimeMillis())!!
        assertEquals(cut, r.contents.samples.size)
        assertEquals(eventsBefore.map { it.type to it.t }, r.contents.extras.events.map { it.type to it.t }) // values rounded on disk
        val armed = FlightRecorder.resume(r.contents, r.active, true, r.journal)
        assertFalse(armed)
        val st = FlightRecorder.state.value
        assertTrue(st.recording)
        assertEquals(before.phase, st.phase)
        assertEquals(samples.first().lat, st.takeoffLat!!, 1e-5)
        assertEquals(cut, st.samples)
        assertEquals(cut, FlightRecorder.path().size)

        // Two minutes later the rest of the flight comes in.
        val gap = 120_000L
        val rest = samples.drop(cut).map { it.copy(t = it.t + gap) }
        for (sm in rest) {
            FlightRecorder.onBaro(sm.baroAlt!!, sm.vario.toDouble())
            FlightRecorder.onLocation(sm.t, sm.lat, sm.lon, sm.gpsAlt, sm.speed)
        }
        val rec = FlightRecorder.stop()
        assertEquals(samples.size, rec.samples.size)
        assertTrue(rec.samples.zipWithNext().all { (x, y) -> y.t > x.t })
        assertEquals(1, rec.extras.events.count { it is FlightEvent.TakeOff })
        assertTrue(rec.extras.events.any { it is FlightEvent.Marker && it.text == "Recording resumed" })
        assertTrue(rec.extras.events.any { it is FlightEvent.Landing })
        // The journal holds the same single flight, should the save fail.
        assertEquals(samples.size, FlightJournal.read(dir).samples.size)
    }

    // ---------- Wave 5 fixes ----------

    @Test fun whatCountsAsAFlight() {
        val min = Armed.MIN_FLIGHT_MS
        assertTrue(Armed.isFlight(min, 300.0, 5_000.0, -300.0, 400.0)) // an ordinary flight down to the landing field
        assertFalse(Armed.isFlight(min - 1, 300.0, 5_000.0, -300.0, 400.0)) // too short
        assertFalse(Armed.isFlight(10 * 60_000, 20.0, 400.0, 5.0, 10.0)) // hardly moved: a shuffle on launch
        assertTrue(Armed.isFlight(30 * 60_000, 40.0, 6_000.0, 2.0, 40.0)) // ridge soaring, top landed at launch
        assertTrue(Armed.isFlight(10 * 60_000, 60.0, 300.0, -60.0, 60.0)) // a short sled ride
        assertFalse(Armed.isFlight(8 * 60_000, 1_400.0, 2_500.0, 1_400.0, 10.0)) // a cable car up
        assertFalse(Armed.isFlight(20 * 60_000, 900.0, 12_000.0, 900.0, 30.0)) // the drive up
        assertTrue(Armed.isFlight(60 * 60_000, 800.0, 20_000.0, 300.0, 500.0)) // landed high above launch after a glide
    }

    /** A cable car from 1 400 m below the demo launch up to it: [rideS] s at about 6 m/s, then [stillS] s still at the top. */
    private fun cableCar(base: Long, rideS: Int = 480, stillS: Int = 200): List<Sample> {
        val out = ArrayList<Sample>()
        val climb = 1_400.0
        for (i in 0 until 60) out += Sample(base + i * 1000L, DemoFlights.LAUNCH_LAT - 0.02, DemoFlights.LAUNCH_LON, 950.0, 950.0 - 28, 0f, 0f, 90)
        for (i in 0..rideS) {
            val f = i.toDouble() / rideS
            val alt = 950.0 + climb * f
            out += Sample(base + (60 + i) * 1000L, DemoFlights.LAUNCH_LAT - 0.02 * (1 - f), DemoFlights.LAUNCH_LON, alt, alt - 28,
                6f, (climb / rideS).toFloat(), 95)
        }
        val top = out.last()
        for (i in 1..stillS) out += top.copy(t = top.t + i * 1000L, speed = 0f, vario = 0f)
        return out
    }

    private fun feed(sm: Sample, rr: List<Int> = emptyList()) {
        FlightRecorder.onBaro(sm.baroAlt ?: sm.gpsAlt, sm.vario.toDouble())
        if (rr.isNotEmpty()) FlightRecorder.onHeartRate(sm.hr ?: 0, rr)
        FlightRecorder.onLocation(sm.t, sm.lat, sm.lon, sm.gpsAlt, sm.speed)
    }

    @Test fun cableCarRideGoesBackToArmedThenTheRealFlightIsKept() {
        val base = System.currentTimeMillis() - 4 * 3600_000L
        val ride = cableCar(base)
        val dir = File(tmp.root, "in-flight")
        val signals = ArrayList<ArmSignal>()
        FlightRecorder.onArm = { signals += it }
        FlightRecorder.start(hasBarometer = true, journal = FlightJournal.openIn(dir), armed = true, autoStop = true)
        val armedAt = FlightRecorder.state.value.armedAtMs
        for (sm in ride) feed(sm)
        // The ride began a "flight", which was then found not to be one: armed again, nothing of it kept.
        assertTrue(signals[0] is ArmSignal.Began)
        assertEquals(listOf(ArmSignal.Rearmed), signals.drop(1))
        val st = FlightRecorder.state.value
        assertTrue(st.armed)
        assertTrue(st.recording)
        assertEquals(armedAt, st.armedAtMs) // the 4 h count goes on from arming
        assertTrue(FlightJournal.read(dir).samples.isEmpty())
        assertTrue(FlightJournal.read(dir).extras.events.isEmpty())
        assertTrue(FlightJournal.readActive(dir)!!.armed)
        assertNull(FlightJournal.readActive(dir)!!.takeOffMs)

        // Then the real flight from the top: found, kept and stopped by itself after landing.
        signals.clear()
        val flight = armedDemoFlight(ride.last().t + 1000, groundS = 90, plannedS = 600)
        for ((sm, rr) in flight) {
            feed(sm, rr)
            if (signals.any { it is ArmSignal.AutoStop }) break
        }
        assertTrue(signals.first() is ArmSignal.Began)
        assertTrue(signals.any { it is ArmSignal.AutoStop })
        assertFalse(signals.any { it is ArmSignal.Rearmed })
        val takeOff = (signals.first() as ArmSignal.Began).takeOff!!.t
        val rec = FlightRecorder.stop()
        assertFalse(rec.armed)
        assertTrue("nothing from the ride", rec.samples.first().t > ride.last().t)
        assertTrue(takeOff - rec.samples.first().t <= Armed.KEEP_BEFORE_TAKEOFF_MS)
        assertEquals(1, rec.extras.events.count { it is FlightEvent.TakeOff })
        assertEquals(rec.samples.size, FlightJournal.read(dir).samples.size) // the journal holds the real flight only
        assertTrue(FlightJournal.read(dir).samples.first().t > ride.last().t)
    }

    @Test fun stateMachineRideThenFlight() {
        val a = Armed(0, autoStop = true)
        val d = EventDetector()
        var rearmed = 0
        var stopped = false
        val ride = cableCar(1_000)
        for (x in ride) if (a.onFix(x, d.add(x, 0.0)) == ArmStep.REARM) rearmed++
        assertEquals(1, rearmed)
        assertEquals(ArmPhase.ARMED, a.phase)
        assertNull(a.takeOffT)
        assertEquals(ArmStep.TIMED_OUT, a.tick(Armed.MAX_ARMED_MS)) // the count from arming went on
        val b = Armed(0, autoStop = true)
        val d2 = EventDetector()
        var track: Double? = null
        val flight = armedDemoFlight(1_000, plannedS = 600).map { it.first }
        for ((i, x) in flight.withIndex()) {
            if (i > 0) {
                val q = flight[i - 1]
                if (Stats.haversine(q.lat, q.lon, x.lat, x.lon) > 2.0) track = WindEstimator.bearing(q.lat, q.lon, x.lat, x.lon)
            }
            when (b.onFix(x, d2.add(x, track))) { ArmStep.STOP -> { stopped = true; break }; ArmStep.REARM -> rearmed++; else -> {} }
        }
        assertTrue(stopped)
        assertEquals(1, rearmed)
    }

    @Test fun aResumedArmedFlightIsStillAFlight() {
        // Picked back up after Android stopped it, landed: the check sees the whole flight, so it stops, not rearms.
        val base = System.currentTimeMillis() - 3 * 3600_000L
        val dir = File(tmp.root, "in-flight")
        val signals = ArrayList<ArmSignal>()
        FlightRecorder.onArm = { signals += it }
        FlightRecorder.start(hasBarometer = true, journal = FlightJournal.openIn(dir), armed = true, autoStop = true)
        val flight = armedDemoFlight(base, plannedS = 600)
        val cut = flight.indexOfFirst { it.first.t > base + 300_000 }
        for ((sm, rr) in flight.take(cut)) feed(sm, rr)
        assertFalse(FlightRecorder.state.value.armed)
        FlightRecorder.stop()
        val r = FlightJournal.resumeIn(dir, System.currentTimeMillis())!!
        assertFalse(FlightRecorder.resume(r.contents, r.active, true, r.journal))
        assertTrue(FlightRecorder.state.value.autoStop)
        signals.clear()
        for ((sm, rr) in flight.drop(cut)) {
            feed(sm, rr)
            if (signals.any { it is ArmSignal.AutoStop }) break
        }
        assertEquals(listOf(ArmSignal.AutoStop), signals)
    }

    @Test fun noFixAfterAResumeIsAProblem() {
        val now = 10_000_000L
        assertNull(RecordingHealth.problem(true, null, false, null, now, resumedAtMs = now - 59_000))
        assertEquals("No GPS since the recording was picked back up", RecordingHealth.problem(true, null, false, null, now, resumedAtMs = now - 60_000))
        assertNull(RecordingHealth.problem(true, now - 1_000, false, null, now, resumedAtMs = now - 600_000)) // a fix came
    }

    @Test fun aSavedJournalIsNotSavedTwice() {
        val now = System.currentTimeMillis()
        val live = File(tmp.root, "in-flight")
        val j = FlightJournal.openIn(live)
        flightSamples(now - 300_000).take(200).forEach { j.add(it) }
        j.markSaved("20261224-101010")
        j.close() // killed before discard
        assertEquals(FlightJournal.Companion.Plan.RECOVER, FlightJournal.plan(live, now))
        var saves = 0
        assertTrue(FlightJournal.recoverAll(live, recordingNow = false, isSaved = { it == "20261224-101010" }) { saves++; "x" }.isEmpty())
        assertEquals(0, saves)
        assertTrue(tmp.root.listFiles()!!.none { it.name.startsWith(FlightJournal.RECOVERING) })
        // The marker without its flight (deleted since): saved from the journal as usual.
        val j2 = FlightJournal.openIn(live)
        flightSamples(now - 300_000).take(200).forEach { j2.add(it) }
        j2.markSaved("gone")
        j2.close()
        assertEquals(listOf("y"), FlightJournal.recoverAll(live, recordingNow = false, isSaved = { false }) { "y" })
    }

    @Test fun clearFlightEmptiesTheJournalAndGoesOnWriting() {
        val dir = File(tmp.root, "in-flight")
        val j = FlightJournal.openIn(dir)
        val samples = flightSamples(1_000_000).take(50)
        samples.take(30).forEach { j.add(it) }
        j.addEvent(FlightEvent.TakeOff(1_000_000))
        j.writeActive(ActiveFlight(startMs = 1_000_000))
        j.clearFlight()
        samples.drop(30).forEach { j.add(it) }
        j.close()
        val back = FlightJournal.read(dir)
        assertEquals(samples.drop(30).map { it.t }, back.samples.map { it.t })
        assertTrue(back.extras.events.isEmpty())
        assertNotNull(FlightJournal.readActive(dir))
    }

    @Test fun beatsAreOnTheSamplesClock() {
        FlightRecorder.start(hasBarometer = false)
        val gps = System.currentTimeMillis() + 3_600_000L // a phone clock an hour behind GPS time
        FlightRecorder.onLocation(gps, 0.67, 35.5, 1000.0, 0f)
        FlightRecorder.onHeartRate(80, listOf(750))
        val rec = FlightRecorder.stop()
        assertTrue(kotlin.math.abs(rec.rr.single().t - gps) < 5_000)
    }

    @Test fun anArmedJournalIsArmedAgain() {
        val now = System.currentTimeMillis()
        val dir = File(tmp.root, "in-flight")
        FlightRecorder.start(hasBarometer = false, journal = FlightJournal.openIn(dir), armed = true, autoStop = true)
        for (i in 0 until 30) FlightRecorder.onLocation(now + i * 1000L, 0.67, 35.5, 2300.0, 0f)
        FlightRecorder.stop()
        assertTrue(FlightJournal.read(dir).samples.isEmpty()) // nothing kept while armed
        val active = FlightJournal.readActive(dir)!!
        assertTrue(active.armed)
        val r = FlightJournal.resumeIn(dir, now + 60_000)!!
        assertTrue(FlightRecorder.resume(r.contents, r.active, false, r.journal))
        assertTrue(FlightRecorder.state.value.armed)
        assertEquals(active.armedAtMs, FlightRecorder.state.value.armedAtMs)
        FlightRecorder.stop()
    }
}
