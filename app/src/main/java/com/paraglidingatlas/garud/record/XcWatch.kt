package com.paraglidingatlas.garud.record

import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.XcLive
import com.paraglidingatlas.garud.data.XcPoint
import com.paraglidingatlas.garud.data.XcScorer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Wave 4, I4-score: the cross-country score in the air. Started and stopped by [Speech] with the recording. Keeps its
 * own copy of the fixes (never touching the recorder's lists), and after take-off, once a minute on
 * [Dispatchers.Default], scores a snapshot with the live budget and publishes [live] for the Map page and the voice.
 */
object XcWatch {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var jobs: List<Job> = emptyList()
    private val track = ArrayList<XcPoint>()
    @Volatile private var takeOffT: Long? = null

    private val _live = MutableStateFlow<XcLive?>(null)
    /** The latest live score; null on the ground and until the first minute in the air is scored. */
    val live: StateFlow<XcLive?> = _live

    const val EVERY_MS = 60_000L
    /** Fixes this long before the take-off event are kept: the detector notices take-off a little late. */
    const val BEFORE_TAKEOFF_MS = 30_000L
    /** With no take-off event after this much track (recording restarted in the air), score from the first fix. */
    const val FALLBACK_AFTER_MS = 120_000L

    /**
     * Where the live score's track starts: the take-off event (less [BEFORE_TAKEOFF_MS]) when there is one, else the
     * first fix once the track spans [FALLBACK_AFTER_MS]; null means do not score yet.
     */
    fun scoreFrom(takeOffT: Long?, firstFixT: Long?, lastFixT: Long?): Long? = when {
        takeOffT != null -> takeOffT - BEFORE_TAKEOFF_MS
        firstFixT != null && lastFixT != null && lastFixT - firstFixT >= FALLBACK_AFTER_MS -> firstFixT
        else -> null
    }

    @Synchronized
    fun start() {
        jobs.forEach { it.cancel() }
        synchronized(track) { track.clear() }
        takeOffT = null
        _live.value = null
        jobs = listOf(
            scope.launch {
                FlightRecorder.state.filter { it.recording && it.hasFix }.distinctUntilChangedBy { it.samples }.collect { s ->
                    synchronized(track) { track += XcPoint(s.fixMs, s.lat, s.lon) }
                }
            },
            scope.launch {
                FlightRecorder.events.collect { e -> if (e is FlightEvent.TakeOff && takeOffT == null) takeOffT = e.t }
            },
            scope.launch {
                while (isActive) {
                    delay(EVERY_MS)
                    val snap = synchronized(track) {
                        val from = scoreFrom(takeOffT, track.firstOrNull()?.t, track.lastOrNull()?.t)
                        if (from == null) emptyList() else track.filter { it.t >= from }
                    }
                    if (snap.size >= 2) _live.value = XcScorer.live(snap)
                }
            }
        )
    }

    @Synchronized
    fun stop() {
        jobs.forEach { it.cancel() }
        jobs = emptyList()
        synchronized(track) { track.clear() }
        takeOffT = null
        _live.value = null
    }
}
