package com.paraglidingatlas.garud.record

import com.paraglidingatlas.garud.data.RrInterval
import com.paraglidingatlas.garud.data.Sample
import kotlinx.coroutines.flow.MutableStateFlow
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
    val samples: Int = 0
)

/**
 * Holds the flight in progress. Lives for the life of the process;
 * the foreground service keeps the process alive while recording.
 */
object FlightRecorder {

    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state

    /** Id of the flight most recently saved, so the UI can open its debrief. */
    val lastSavedId = MutableStateFlow<String?>(null)

    private val samples = ArrayList<Sample>()
    private val rr = ArrayList<RrInterval>()

    @Volatile private var latestBaroAlt: Double? = null
    @Volatile private var latestVario: Float = 0f
    @Volatile private var latestHr: Int? = null
    @Volatile private var latestHrAt: Long = 0

    private val gpsVario = VarioFilter(altitudeTauS = 1.5, varioTauS = 3.0)

    @Synchronized
    fun start(hasBarometer: Boolean, demo: Boolean = false) {
        samples.clear()
        rr.clear()
        latestBaroAlt = null
        latestVario = 0f
        gpsVario.reset()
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
            for (ms in rrMs) rr.add(RrInterval(now, ms))
        }
        _state.update { it.copy(hr = bpm) }
    }

    fun onStrapLost() {
        latestHr = null
        _state.update { it.copy(hr = null) }
    }

    /** Called once per GPS fix. */
    @Synchronized
    fun onLocation(tMs: Long, lat: Double, lon: Double, gpsAlt: Double, speed: Float) {
        if (!_state.value.recording) return
        val baro = latestBaroAlt
        val vario = if (baro != null) latestVario
        else gpsVario.update(gpsAlt, tMs / 1000.0).toFloat()
        val s = Sample(tMs, lat, lon, gpsAlt, baro, speed, vario, currentHr())
        samples.add(s)
        _state.update {
            it.copy(
                hasFix = true,
                altM = gpsAlt,
                vario = vario,
                speedMs = speed,
                hr = s.hr,
                samples = samples.size
            )
        }
    }

    /** Stops recording and hands back what was captured. */
    @Synchronized
    fun stop(): Pair<List<Sample>, List<RrInterval>> {
        val out = Pair(ArrayList(samples), ArrayList(rr))
        samples.clear()
        rr.clear()
        _state.value = LiveState(recording = false, hr = currentHr())
        return out
    }

    /** A heart rate older than five seconds is stale and not recorded. */
    private fun currentHr(): Int? =
        latestHr?.takeIf { System.currentTimeMillis() - latestHrAt < 5_000 }
}
