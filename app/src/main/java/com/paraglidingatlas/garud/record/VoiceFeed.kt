package com.paraglidingatlas.garud.record

import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * The one place that feeds [Speech.say] with announcements and reminders during a recording, and the
 * live screen with reminder banners. Started and stopped by [Speech] with the recording. Events and
 * fixes are handled one at a time on a single collector, so [Callouts] is never touched from two
 * threads, and no lock of this object is held while [Speech.say] runs.
 */
object VoiceFeed {
    /**
     * A reminder to show; [id] changes with every new one, so the same text shown twice still restarts the
     * timer. [atMs] is when it was raised (wall clock), so it is never shown past [BANNER_MS] after that.
     */
    data class Banner(val id: Long, val text: String, val atMs: Long) {
        /** How much longer it may stay on screen at [nowMs]; zero or less means not at all. */
        fun leftMs(nowMs: Long): Long = atMs + BANNER_MS - nowMs
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var seq = 0L

    private val _banner = MutableStateFlow<Banner?>(null)
    /** The latest reminder; the live screen shows it for [BANNER_MS]. */
    val banner: StateFlow<Banner?> = _banner

    const val BANNER_MS = 10_000L

    private sealed interface In {
        class E(val e: FlightEvent) : In
        class F(val s: LiveState) : In
    }

    @Synchronized
    fun start() {
        job?.cancel()
        _banner.value = null
        val c = Callouts { XcWatch.live.value?.best } // Wave 4, I4-score
        job = scope.launch {
            merge(
                FlightRecorder.events.map { In.E(it) },
                FlightRecorder.state.filter { it.recording && it.hasFix }.distinctUntilChangedBy { it.samples }.map { In.F(it) }
            ).collect { x ->
                val p = Settings.state.value
                val out = when (x) {
                    is In.E -> c.onEvent(x.e, p)
                    is In.F -> x.s.let {
                        c.onFix(VoiceFix(it.fixMs, it.lat, it.lon, it.altM, it.vario, it.speedMs, it.trackDeg, it.wind, it.phase),
                            Places.goal.value, p)
                    }
                }
                if (!out.isEmpty) deliver(out)
            }
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
        _banner.value = null
    }

    /** Wave 6, 6.5: a banner from outside the callouts (the battery alerts), shown like a reminder. */
    fun post(text: String) { _banner.value = Banner(++seq, text, System.currentTimeMillis()) }

    private fun deliver(out: Callouts.Out) {
        for (s in out.say) Speech.say(s.text, s.priority, s.key, s.ttlMs)
        out.banners.lastOrNull()?.let { _banner.value = Banner(++seq, it, System.currentTimeMillis()) }
    }
}
