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
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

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
    val lastThermalClimb: Double? = null
)

/** What a stopped recording hands back for saving. */
class Recorded(val samples: List<Sample>, val rr: List<RrInterval>, val extras: FlightExtras)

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

    @Volatile private var latestBaroAlt: Double? = null
    @Volatile private var latestVario: Float = 0f
    @Volatile private var latestHr: Int? = null
    @Volatile private var latestHrAt: Long = 0

    private val gpsVario = VarioFilter(altitudeTauS = 1.5, varioTauS = 3.0)
    private val windEstimator = WindEstimator()
    private val path = ArrayList<DoubleArray>()
    private var lastTrack: Double? = null

    /** The track flown so far, as (lat, lon) pairs, thinned to at most about 3000 points for drawing. */
    @Synchronized
    fun path(): List<DoubleArray> {
        val step = (path.size / 3000) + 1
        return path.filterIndexed { i, _ -> i % step == 0 || i == path.size - 1 }
    }

    @Synchronized
    fun start(hasBarometer: Boolean, demo: Boolean = false, journal: FlightJournal? = null) {
        this.journal = journal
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
        path.clear()
        lastTrack = null
        _state.value = LiveState(
            recording = true,
            demo = demo,
            startMs = System.currentTimeMillis(),
            hasBarometer = hasBarometer,
            hr = currentHr()
        )
    }

    /** Called by the barometer listener, many times a second. */
    fun onBaro(altitude: Double, vario: Double) {
        latestBaroAlt = altitude
        latestVario = vario.toFloat()
        _state.update { if (it.recording) it.copy(vario = vario.toFloat()) else it }
    }

    /** Called by the strap, about once a second, whether or not a flight is recording. */
    @Synchronized
    fun onHeartRate(bpm: Int, rrMs: List<Int>) {
        val now = System.currentTimeMillis()
        latestHr = bpm
        latestHrAt = now
        if (_state.value.recording) {
            for (ms in rrMs) RrInterval(now, ms).also { rr.add(it); journal?.addRr(it) }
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
            try { journal?.addAccel(p) } catch (_: Exception) {}
        }
    }

    fun onStrapLost() {
        latestHr = null
        _state.update { it.copy(hr = null) }
    }

    /** Called once per GPS fix. */
    @Synchronized
    fun onLocation(tMs: Long, lat: Double, lon: Double, gpsAltOrNull: Double?, speed: Float) {
        if (!_state.value.recording) return
        clockOffsetMs = tMs - System.currentTimeMillis()
        val baro = latestBaroAlt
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
            try { journal?.addWind(w) } catch (_: Exception) {}
        }
        samples.add(s)
        path.add(doubleArrayOf(lat, lon))
        try { journal?.add(s) } catch (_: Exception) {}
        for (e in detector.add(s, lastTrack)) mark(e)
        _state.update {
            it.copy(
                hasFix = true,
                lat = lat,
                lon = lon,
                takeoffLat = it.takeoffLat ?: lat,
                takeoffLon = it.takeoffLon ?: lon,
                takeoffAlt = it.takeoffAlt ?: gpsAlt,
                altM = gpsAlt,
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
        if (!_state.value.recording) return
        flightEvents.add(e)
        try { journal?.addEvent(e) } catch (_: Exception) {}
        if (e is FlightEvent.ThermalLeft) _state.update { it.copy(lastThermalClimb = e.avgClimb) }
        _events.tryEmit(e)
    }

    /** Stops recording and hands back what was captured. */
    @Synchronized
    fun stop(): Recorded {
        val out = Recorded(ArrayList(samples), ArrayList(rr), FlightExtras(ArrayList(flightEvents), ArrayList(accel), ArrayList(winds)))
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

    /** A heart rate older than five seconds is stale and not recorded. */
    private fun currentHr(): Int? =
        latestHr?.takeIf { System.currentTimeMillis() - latestHrAt < 5_000 }
}
