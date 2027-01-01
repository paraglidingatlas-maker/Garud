package com.paraglidingatlas.garud.record

import com.paraglidingatlas.garud.data.AccelPeak
import com.paraglidingatlas.garud.data.AccelPeaks
import com.paraglidingatlas.garud.data.FlightExtras
import com.paraglidingatlas.garud.data.FlightJournal
import com.paraglidingatlas.garud.data.WindPoint
import com.paraglidingatlas.garud.data.RrInterval
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.Wind
import com.paraglidingatlas.garud.data.WindEstimator
import com.paraglidingatlas.garud.data.EventDetector
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.ActiveFlight
import com.paraglidingatlas.garud.data.Armed
import com.paraglidingatlas.garud.data.ArmPhase
import com.paraglidingatlas.garud.data.ArmStep
import com.paraglidingatlas.garud.data.RecordingHealth
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import com.paraglidingatlas.garud.l10n.tr

/** What the live screen shows. */
data class LiveState(
    val recording: Boolean = false,
    val demo: Boolean = false,         // a simulated flight, not a real recording
    val startMs: Long = 0,
    val hasFix: Boolean = false,
    val hasBarometer: Boolean = false,
    val altM: Double = 0.0,
    val vario: Float = 0f,
    val speedMs: Float = 0f,
    val hr: Int? = null,
    val samples: Int = 0,
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    /** First fix of the flight, for distance and glide back to take-off. */
    val takeoffLat: Double? = null,
    val takeoffLon: Double? = null,
    val takeoffAlt: Double? = null,
    /** Direction of travel over the ground, degrees from north; null until the glider moves. */
    val trackDeg: Float? = null,
    /** Wind worked out from the last full circle; null until the pilot has circled once. */
    val wind: Wind? = null,
    /** On the ground, climbing in a thermal, or gliding, from the event detector. */
    val phase: FlightPhase = FlightPhase.ON_GROUND,
    /** Sample time of the latest fix, epoch ms (the clock flight events use). */
    val fixMs: Long = 0,
    /** Average climb of the last thermal left this flight, m/s (speed to fly "Auto" MacCready); null before the first. */
    val lastThermalClimb: Double? = null,
    /**
     * Wave 5, R4: armed, waiting for take-off. [recording] is true too (the in-flight screen shows the armed card),
     * but nothing is kept beyond a short buffer and voice, vario sound and the in-flight helpers have not started.
     */
    val armed: Boolean = false,
    /** Wave 5, R4: when arming began (phone's clock), for the armed card. */
    val armedAtMs: Long = 0,
    /** Wave 5, R4: this armed flight saves by itself after landing. */
    val autoStop: Boolean = false,
    /** Wave 5, R3: what is wrong with the recording now, one short line; null when all is well. */
    val problem: String? = null,
    // Wave 6, 6.4: [altM] is now the altimeter's height (the pilot's setting); [takeoffAlt] is in the same frame.
    /** GPS's own height (ellipsoid), m, as recorded in the IGC's GNSS altitude. */
    val gpsAltM: Double = 0.0,
    /** The altimeter setting in use: "Auto", "QNH", "TO" or "GPS" (no barometer). */
    val altLabel: String = tr("Auto"),
    /** [altM] is above mean sea level (true), or still in GPS's ellipsoid frame (false: add no geoid correction twice). */
    val altMsl: Boolean = false,
    /** The QNH the height amounts to, hPa, for flight levels; null without a barometer. */
    val qnhHpa: Double? = null,
    /** Step 3: the highest point, this thermal's gain, the wind by height and the recent heights, for the boxes. */
    val tally: com.paraglidingatlas.garud.data.TallyNow = com.paraglidingatlas.garud.data.TallyNow.NONE,
    /** Step 4: the last thermals left, for the map. */
    val thermals: List<com.paraglidingatlas.garud.data.ThermalSpot> = emptyList()
) {
    /** Wave 5, R4: recording proper (not armed): what voice, sound and the in-flight helpers key off. */
    val active: Boolean get() = recording && !armed
}

/** Wave 5, R4: what an armed recording tells the service (or the simulated flight) driving it. */
sealed class ArmSignal {
    /** The recording proper began: at the detector's [takeOff], or by hand ("Start now") when null. */
    class Began(val takeOff: FlightEvent.TakeOff?) : ArmSignal()
    /** Landed and on the ground long enough: finish and save as a normal landing. */
    data object AutoStop : ArmSignal()
    /** Armed for 4 h without take-off: disarm. */
    data object TimedOut : ArmSignal()
    /**
     * Wave 5 fix: what began was not a flight (a cable car, a drive or a walk up): armed again, nothing kept from it.
     * The driver stops the sound and voice it started at [Began].
     */
    data object Rearmed : ArmSignal()
}

/** What a stopped recording hands back for saving. */
class Recorded(val samples: List<Sample>, val rr: List<RrInterval>, val extras: FlightExtras,
    /** Wave 5, R4: stopped while still armed: never took off, nothing to save. */
    val armed: Boolean = false)

/**
 * Holds the flight in progress. Lives for the life of the process;
 * the foreground service keeps the process alive while recording.
 */
object FlightRecorder {

    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state

    private val _events = MutableSharedFlow<FlightEvent>(replay = 0, extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Take-off, thermals, glides and landing as they are detected. Voice, alerts and later features listen here. */
    val events: SharedFlow<FlightEvent> = _events

    private val _beats = MutableSharedFlow<List<Int>>(replay = 0, extraBufferCapacity = 32, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Beat-to-beat intervals (ms) from the strap as they arrive, recording or not: the readiness check listens here. */
    val beats: SharedFlow<List<Int>> = _beats

    /** Id of the flight most recently saved, so the UI can open its debrief. */
    val lastSavedId = MutableStateFlow<String?>(null)

    private val samples = ArrayList<Sample>()
    private val rr = ArrayList<RrInterval>()
    private val accel = ArrayList<AccelPeak>()
    private val winds = ArrayList<WindPoint>()
    private val accelPeaks = AccelPeaks()
    private val detector = EventDetector()
    private val flightEvents = ArrayList<FlightEvent>()
    private var journal: FlightJournal? = null

    // Wave 5, R3 and R4
    private var arm: Armed? = null
    private var active: ActiveFlight? = null
    @Volatile private var lastFixWall = 0L
    @Volatile private var lastBaroWall = 0L
    private var lastTouch = 0L
    /** Wave 5 fix: when the recording was picked back up (phone's clock), 0 when not. */
    private var resumedWall = 0L

    /** Set by the service or the simulated flight that drives an armed recording. Called with the recorder's lock held. */
    @Volatile var onArm: ((ArmSignal) -> Unit)? = null

    /** Wave 5, R3: set when a recording was resumed after Android stopped it; the app shows a note and clears it. */
    val resumed = MutableStateFlow(false)

    /** The journal, only once the recording proper has begun (an armed wait keeps nothing). */
    private fun jr(): FlightJournal? = if (_state.value.armed) null else journal

    @Volatile private var latestBaroAlt: Double? = null
    @Volatile private var latestVario: Float = 0f
    @Volatile private var latestHr: Int? = null
    @Volatile private var latestHrAt: Long = 0

    private val gpsVario = VarioFilter(altitudeTauS = 1.5, varioTauS = 3.0)
    // Wave 6, 6.1 and 6.4: the altimeter setting, and one barometric height from the phone or the Bluetooth vario.
    private val altimeter = com.paraglidingatlas.garud.data.AltimeterTracker()
    private val baroJoin = com.paraglidingatlas.garud.data.BaroJoin()
    private var altPrefs: com.paraglidingatlas.garud.data.Prefs? = null
    private var altSetup = com.paraglidingatlas.garud.data.AltSetup()
    /** The phone's own barometer (the state's [LiveState.hasBarometer] also counts the Bluetooth vario). */
    private var phoneBarometer = false

    private fun altSetupNow(): com.paraglidingatlas.garud.data.AltSetup {
        val p = com.paraglidingatlas.garud.data.Settings.state.value
        if (p !== altPrefs) { altPrefs = p; altSetup = com.paraglidingatlas.garud.data.AltSetup.of(p) }
        return altSetup
    }

    /** Wave 6, 6.4: a sample's height with the altimeter as set now (the take-off point). */
    private fun heightOf(s: Sample?): Double? = s?.let { altimeter.heightOf(it.gpsAlt, it.baroAlt, AltimeterFeed.geoid(it.lat, it.lon)) }
    private val windEstimator = WindEstimator()
    private val tally = com.paraglidingatlas.garud.data.FlightTally()
    private val path = ArrayList<DoubleArray>()
    private var lastTrack: Double? = null

    /** The track flown so far, as (lat, lon) pairs, thinned to at most about 3000 points for drawing. */
    @Synchronized
    fun path(): List<DoubleArray> {
        val step = (path.size / 3000) + 1
        return path.filterIndexed { i, _ -> i % step == 0 || i == path.size - 1 }
    }

    @Synchronized
    fun start(hasBarometer: Boolean, demo: Boolean = false, journal: FlightJournal? = null, armed: Boolean = false, autoStop: Boolean = false) {
        this.journal = journal
        // Wave 5, R3 and R4
        val now = System.currentTimeMillis()
        arm = if (armed) Armed(now, autoStop) else null
        lastFixWall = 0L; lastBaroWall = 0L; lastTouch = now; resumedWall = 0L
        active = ActiveFlight(startMs = now, demo = demo, armed = armed, autoStop = armed && autoStop, armedAtMs = now)
        journal?.let { j -> try { j.writeActive(active!!) } catch (_: Exception) {} }
        samples.clear()
        rr.clear()
        accel.clear()
        winds.clear()
        accelPeaks.reset()
        clockOffsetMs = 0
        detector.reset()
        flightEvents.clear()
        latestBaroAlt = null
        latestVario = 0f
        gpsVario.reset()
        windEstimator.reset()
        tally.reset()
        path.clear()
        lastTrack = null
        altimeter.reset(altSetupNow()); baroJoin.reset(); ExtVario.onRecordingStart() // Wave 6, 6.1 and 6.4
        phoneBarometer = hasBarometer // Wave 6, 6.1
        _state.value = LiveState(
            recording = true,
            demo = demo,
            startMs = now,
            hasBarometer = hasBarometer,
            hr = currentHr(),
            armed = armed, armedAtMs = if (armed) now else 0L, autoStop = armed && autoStop // Wave 5, R4
        )
    }

    /**
     * Called by the barometer listener, many times a second. [altitude] is pressure altitude (standard atmosphere).
     * Wave 6, 6.1: [external] when it comes from the Bluetooth vario; the switch between the two is kept smooth.
     */
    fun onBaro(altitude: Double, vario: Double, external: Boolean = false) {
        val now = System.currentTimeMillis()
        lastBaroWall = now // Wave 5, R3
        latestBaroAlt = baroJoin.join(altitude, vario, if (external) 1 else 0, now) // Wave 6, 6.1
        latestVario = vario.toFloat()
        _state.update { if (it.recording) it.copy(vario = vario.toFloat(), hasBarometer = it.hasBarometer || external) else it }
    }

    /** Called by the strap, about once a second, whether or not a flight is recording. */
    @Synchronized
    fun onHeartRate(bpm: Int, rrMs: List<Int>) {
        val now = System.currentTimeMillis()
        latestHr = bpm
        latestHrAt = now
        if (_state.value.recording) {
            // Wave 5 fix: on the samples' clock (GPS time), like the accelerometer peaks, so trims and the debrief line up.
            for (ms in rrMs) RrInterval(now + clockOffsetMs, ms).also { rr.add(it); jr()?.addRr(it) }
        }
        _state.update { it.copy(hr = bpm) }
        if (rrMs.isNotEmpty()) _beats.tryEmit(rrMs)
    }

    /**
     * GPS time minus the phone's clock, from the latest fix, so readings timed by the phone's clock
     * (the accelerometer) line up with the samples, which carry GPS time.
     */
    @Volatile private var clockOffsetMs = 0L

    /** Called by the accelerometer, a few times a second, while recording. Keeps one peak a second. */
    @Synchronized
    fun onAccel(x: Float, y: Float, z: Float) {
        if (!_state.value.recording) return
        accelPeaks.add(System.currentTimeMillis() + clockOffsetMs, x, y, z)?.let { p ->
            accel.add(p)
            detector.addAccel(p)
            try { jr()?.addAccel(p) } catch (_: Exception) {}
        }
    }

    fun onStrapLost() {
        latestHr = null
        _state.update { it.copy(hr = null) }
    }

    /** Called once per GPS fix. */
    @Synchronized
    fun onLocation(tMs: Long, lat: Double, lon: Double, gpsAltOrNull: Double?, speed: Float, vAccM: Float? = null) {
        if (!_state.value.recording) return
        val wallNow = System.currentTimeMillis()
        lastFixWall = wallNow // Wave 5, R3
        clockOffsetMs = tMs - wallNow
        // Wave 5, R3: a barometer that stopped sending is not used: its last height would freeze the climb.
        val baro = latestBaroAlt?.takeIf { lastBaroWall == 0L || wallNow - lastBaroWall < RecordingHealth.BARO_STALE_MS }
        // A fix without a height never counts as 0 m: the last GPS height is carried, or the barometer's,
        // and with neither yet the fix is skipped.
        val gpsAlt = gpsAltOrNull ?: samples.lastOrNull()?.gpsAlt ?: baro ?: return
        val vario = if (baro != null) latestVario
        else if (gpsAltOrNull == null) samples.lastOrNull()?.vario ?: 0f
        else gpsVario.update(gpsAlt, tMs / 1000.0).toFloat()
        val s = Sample(tMs, lat, lon, gpsAlt, baro, speed, vario, currentHr())
        val prev = samples.lastOrNull()
        if (prev != null && Stats.haversine(prev.lat, prev.lon, lat, lon) > 2.0) {
            lastTrack = WindEstimator.bearing(prev.lat, prev.lon, lat, lon)
        }
        val wind = windEstimator.add(tMs, speed.toDouble(), lastTrack)
        if (wind != null && wind.atMs != winds.lastOrNull()?.t) {
            val w = WindPoint(wind.atMs, wind.speed, wind.fromDeg)
            winds.add(w)
            try { jr()?.addWind(w) } catch (_: Exception) {}
        }
        samples.add(s)
        path.add(doubleArrayOf(lat, lon))
        try { jr()?.add(s) } catch (_: Exception) {}
        val found = detector.add(s, lastTrack)
        // Wave 5, R4: armed, the detector's take-off begins the recording proper; until then only a buffer is kept.
        val a = arm
        if (a != null && _state.value.armed) {
            if (a.onFix(s, found) == ArmStep.BEGIN) begin(a.takeOffT ?: tMs, found.filterIsInstance<FlightEvent.TakeOff>().firstOrNull())
            else trimArmed(tMs - Armed.KEEP_ARMED_MS)
        } else {
            for (e in found) mark(e)
            // Pack D: the height above the saved terrain, so a drive to launch is not kept as a flight.
            val agl = if (a != null) runCatching { com.paraglidingatlas.garud.data.TerrainStore.heightAt(lat, lon) }.getOrNull()?.let { gpsAlt - it } else null
            when (a?.onFix(s, found, agl)) {
                ArmStep.STOP -> { arm = null; signal(ArmSignal.AutoStop) }
                ArmStep.REARM -> rearm(tMs) // Wave 5 fix: a ride up, not a flight
                else -> {}
            }
        }
        // Wave 6, 6.4: the height the pilot sees, by the altimeter setting; the take-off point in the same frame.
        val geoid = AltimeterFeed.geoid(lat, lon)
        val alt = altimeter.onFix(tMs, lat, lon, gpsAltOrNull ?: gpsAlt, vAccM.takeIf { gpsAltOrNull != null }, baro, geoid,
            detector.phase == FlightPhase.ON_GROUND, altSetupNow())
        val height = alt?.heightM ?: gpsAlt
        val toAlt = heightOf(samples.firstOrNull())
        // Step 3: nothing is tallied while armed, so a wait on launch leaves no "highest point".
        val tallyNow = if (_state.value.armed) com.paraglidingatlas.garud.data.TallyNow.NONE else tally.onFix(tMs, height, detector.phase, wind)
        _state.update {
            it.copy(
                tally = tallyNow,
                hasFix = true,
                lat = lat,
                lon = lon,
                takeoffLat = it.takeoffLat ?: lat,
                takeoffLon = it.takeoffLon ?: lon,
                takeoffAlt = toAlt ?: it.takeoffAlt ?: height,
                altM = height,
                gpsAltM = gpsAlt, altLabel = alt?.label ?: "GPS", altMsl = alt?.msl ?: false, qnhHpa = alt?.qnhHpa, // Wave 6, 6.4
                vario = vario,
                speedMs = speed,
                hr = s.hr,
                samples = samples.size,
                trackDeg = lastTrack?.toFloat(),
                wind = wind,
                phase = detector.phase,
                fixMs = tMs
            )
        }
    }

    /** Keeps an event with the flight, journals it and tells the listeners. Later features add markers here. */
    @Synchronized
    fun mark(e: FlightEvent) {
        if (!_state.value.recording || _state.value.armed) return // Wave 5, R4: nothing is kept while armed
        flightEvents.add(e)
        try { journal?.addEvent(e) } catch (_: Exception) {}
        if (e is FlightEvent.ThermalLeft) {
            // Step 4: where it was circled (the middle of its fixes), for the map.
            val from = e.t - e.durationS * 1000
            val inIt = samples.asReversed().takeWhile { it.t >= from }.filter { it.t <= e.t }
            val w = _state.value.wind
            val spot = if (inIt.isEmpty()) null else com.paraglidingatlas.garud.data.ThermalSpot(e.t, inIt.sumOf { it.lat } / inIt.size,
                inIt.sumOf { it.lon } / inIt.size, e.avgClimb, e.gainM, w?.east ?: 0.0, w?.north ?: 0.0)
            _state.update { it.copy(lastThermalClimb = e.avgClimb,
                thermals = if (spot == null) it.thermals else com.paraglidingatlas.garud.data.ThermalSpots.add(it.thermals, spot)) }
        }
        _events.tryEmit(e)
    }

    /** Stops recording and hands back what was captured. */
    @Synchronized
    fun stop(): Recorded {
        val out = Recorded(ArrayList(samples), ArrayList(rr), FlightExtras(ArrayList(flightEvents), ArrayList(accel), ArrayList(winds)),
            armed = _state.value.armed) // Wave 5, R4
        arm = null; active = null // Wave 5, R3 and R4
        samples.clear()
        rr.clear()
        accel.clear()
        winds.clear()
        flightEvents.clear()
        path.clear()
        journal = null
        _state.value = LiveState(recording = false, hr = currentHr())
        return out
    }

    // ---------- Wave 5, R3 and R4 ----------

    private fun signal(s: ArmSignal) {
        try { onArm?.invoke(s) } catch (_: Exception) {}
    }

    private fun trimArmed(from: Long) {
        Armed.dropBefore(samples, from) { it.t }
        Armed.dropBefore(rr, from) { it.t }
        Armed.dropBefore(accel, from) { it.t }
        Armed.dropBefore(winds, from) { it.t }
        while (path.size > samples.size) path.removeAt(0)
    }

    /**
     * The recording proper begins at [t]: the buffer is cut to the minute before it and written to the journal,
     * [takeOff] (null when started by hand) is kept as the flight's first event, and the driver is told so it starts
     * the vario sound and voice. It then hands the take-off to the listeners with [announce].
     */
    private fun begin(t: Long, takeOff: FlightEvent.TakeOff?) {
        trimArmed(t - Armed.KEEP_BEFORE_TAKEOFF_MS)
        flightEvents.clear()
        val a = arm
        if (a != null && !a.autoStop || takeOff == null) arm = null // a flight started by hand never stops by itself
        val first = samples.firstOrNull()
        val last = samples.lastOrNull()
        val now = System.currentTimeMillis()
        _state.update {
            it.copy(
                armed = false, autoStop = arm != null,
                startMs = now - ((last?.t ?: t) - (first?.t ?: t)).coerceAtLeast(0),
                takeoffLat = first?.lat, takeoffLon = first?.lon, takeoffAlt = heightOf(first) ?: first?.gpsAlt, samples = samples.size // Wave 6, 6.4
            )
        }
        val j = journal
        if (j != null) {
            try {
                for (s in samples) j.add(s)
                for (r in rr) j.addRr(r)
                for (p in accel) j.addAccel(p)
                for (w in winds) j.addWind(w)
                active = active?.copy(armed = false, takeOffMs = t, autoStop = arm != null, updatedMs = now)
                active?.let { j.writeActive(it) }
            } catch (_: Exception) {}
        }
        if (takeOff != null) {
            flightEvents.add(takeOff)
            try { j?.addEvent(takeOff) } catch (_: Exception) {}
        }
        signal(ArmSignal.Began(takeOff))
    }

    /**
     * Wave 5 fix: what began at the last take-off was not a flight (a cable car, a drive or a walk up). Back to armed:
     * the events and the journal's flight are dropped, only the last [Armed.KEEP_ARMED_MS] stays in memory as the
     * armed buffer, and the 4 h count from arming goes on.
     */
    private fun rearm(t: Long) {
        tally.reset()
        trimArmed(t - Armed.KEEP_ARMED_MS)
        flightEvents.clear()
        val now = System.currentTimeMillis()
        _state.update {
            it.copy(
                armed = true, autoStop = true, startMs = now, takeoffLat = null, takeoffLon = null, takeoffAlt = null,
                samples = samples.size, lastThermalClimb = null, tally = com.paraglidingatlas.garud.data.TallyNow.NONE, thermals = emptyList()
            )
        }
        val j = journal
        if (j != null) {
            try {
                j.clearFlight()
                active = active?.copy(armed = true, takeOffMs = null, updatedMs = now)
                active?.let { j.writeActive(it) }
            } catch (_: Exception) {}
        }
        signal(ArmSignal.Rearmed)
    }

    /** "Start now" on the armed card: the recording proper begins now, and it will not stop by itself. */
    @Synchronized
    fun startNow() {
        val a = arm ?: return
        if (!_state.value.armed) return
        val t = samples.lastOrNull()?.t ?: (System.currentTimeMillis() + clockOffsetMs)
        a.startNow(t)
        arm = null
        begin(t, null)
    }

    /** Hands an armed flight's take-off to the listeners, once the voice and helpers have started listening. */
    fun announce(e: FlightEvent) {
        if (_state.value.active) _events.tryEmit(e)
    }

    /**
     * Called every few seconds by the driver: works out [LiveState.problem], checks the armed time-out and keeps
     * the journal's active.json fresh. [gpsOn]: the phone's location switch.
     */
    @Synchronized
    fun tick(nowMs: Long, gpsOn: Boolean) {
        val st = _state.value
        if (!st.recording) return
        val p = RecordingHealth.problem(gpsOn, lastFixWall.takeIf { it > 0 }, st.hasBarometer, lastBaroWall.takeIf { it > 0 }, nowMs,
            resumedWall.takeIf { it > 0 }, varioLost = ExtVario.lostNote(nowMs, phoneBarometer)) // Wave 6, 6.1; review fix: the vario's note first
        if (p != st.problem) _state.update { it.copy(problem = p) }
        val a = arm
        if (st.armed && a != null && a.tick(nowMs) == ArmStep.TIMED_OUT) { arm = null; signal(ArmSignal.TimedOut); return }
        if (st.armed) trimArmed(nowMs + clockOffsetMs - Armed.KEEP_ARMED_MS) // beats and peaks, also with no fix
        if (nowMs - lastTouch >= 60_000) {
            lastTouch = nowMs
            val j = journal
            val act = active
            if (j != null && act != null) try { active = act.copy(updatedMs = nowMs).also { j.writeActive(it) } } catch (_: Exception) {}
        }
    }

    /**
     * Picks a recording back up from its journal after Android stopped the app: samples, beats, accelerometer
     * peaks, wind and events go back in, the event detector is run over the samples again so its phase and the
     * take-off are as they were, and new fixes append to the same [journal], so one flight is saved with a gap.
     * A journal still armed is armed again (its 4 h count goes on). Returns true when it is armed.
     */
    @Synchronized
    fun resume(c: FlightJournal.Companion.Contents, a: ActiveFlight, hasBarometer: Boolean, journal: FlightJournal, nowMs: Long = System.currentTimeMillis()): Boolean {
        start(hasBarometer, demo = a.demo, journal = null, armed = a.armed, autoStop = a.autoStop)
        this.journal = journal
        resumedWall = nowMs // Wave 5 fix
        if (a.armed) {
            arm = Armed(a.armedAtMs, a.autoStop)
            active = a.copy(updatedMs = nowMs)
            try { journal.writeActive(active!!) } catch (_: Exception) {}
            _state.update { it.copy(armedAtMs = a.armedAtMs) }
            return true
        }
        samples.addAll(c.samples.sortedBy { it.t })
        rr.addAll(c.rr)
        accel.addAll(c.extras.accel)
        winds.addAll(c.extras.wind)
        flightEvents.addAll(c.extras.events)
        // The detector, run again over the flight so far; what it finds is already in the events.
        var k = 0
        var track: Double? = null
        for (i in samples.indices) {
            val s = samples[i]
            if (i > 0) {
                val p = samples[i - 1]
                if (Stats.haversine(p.lat, p.lon, s.lat, s.lon) > 2.0) track = WindEstimator.bearing(p.lat, p.lon, s.lat, s.lon)
            }
            while (k < accel.size && accel[k].t <= s.t) detector.addAccel(accel[k++])
            detector.add(s, track)
            altimeter.update(s.t, s.lat, s.lon, s.gpsAlt, null, s.baroAlt, detector.phase == FlightPhase.ON_GROUND) // Wave 6, 6.4
            path.add(doubleArrayOf(s.lat, s.lon))
        }
        lastTrack = track
        val takeOffT = a.takeOffMs ?: flightEvents.firstOrNull { it is FlightEvent.TakeOff }?.t
        arm = if (a.autoStop && takeOffT != null) {
            val landedSince = flightEvents.lastOrNull { it is FlightEvent.Landing || it is FlightEvent.TakeOff }
            val waiting = !detector.flying && landedSince is FlightEvent.Landing
            Armed(a.armedAtMs, true, if (waiting) ArmPhase.LANDED_WAIT else ArmPhase.FLYING, takeOffT).also {
                // Wave 5 fix: the flight so far, so the "was it a flight" check after landing sees all of it.
                it.replay(samples, landedAt = if (waiting) landedSince?.t else null)
            }
        } else null
        val first = samples.firstOrNull()
        val last = samples.lastOrNull()
        _state.value = LiveState(
            recording = true, demo = a.demo,
            startMs = first?.t?.coerceAtMost(nowMs) ?: a.startMs,
            hasBarometer = hasBarometer, hr = currentHr(),
            altM = heightOf(last) ?: last?.gpsAlt ?: 0.0, samples = samples.size, gpsAltM = last?.gpsAlt ?: 0.0, // Wave 6, 6.4
            lat = last?.lat ?: 0.0, lon = last?.lon ?: 0.0,
            takeoffLat = first?.lat, takeoffLon = first?.lon, takeoffAlt = heightOf(first) ?: first?.gpsAlt,
            trackDeg = track?.toFloat(), phase = detector.phase, fixMs = last?.t ?: 0L,
            lastThermalClimb = flightEvents.filterIsInstance<FlightEvent.ThermalLeft>().lastOrNull()?.avgClimb,
            autoStop = arm != null
        )
        active = a.copy(updatedMs = nowMs)
        try { journal.writeActive(active!!) } catch (_: Exception) {}
        mark(FlightEvent.Marker(nowMs, tr("Recording resumed")))
        return false
    }

    /** A heart rate older than five seconds is stale and not recorded. */
    private fun currentHr(): Int? =
        latestHr?.takeIf { System.currentTimeMillis() - latestHrAt < 5_000 }
}
