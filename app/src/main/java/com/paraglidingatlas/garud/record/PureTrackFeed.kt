package com.paraglidingatlas.garud.record

import android.annotation.SuppressLint
import android.content.Context
import android.os.BatteryManager
import com.paraglidingatlas.garud.data.HttpPureTrackSender
import com.paraglidingatlas.garud.data.LiveBackoff
import com.paraglidingatlas.garud.data.LiveQueue
import com.paraglidingatlas.garud.data.PureTrack
import com.paraglidingatlas.garud.data.PureTrackSender
import com.paraglidingatlas.garud.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** Wave 6, 6.6: what the PureTrack sender is doing, for its settings section. */
data class PureTrackStatus(
    val kind: Kind = Kind.OFF,
    val queued: Int = 0,
    val sent: Int = 0,
    val lastSentAt: Long? = null
) {
    enum class Kind { OFF, NOT_SET_UP, SENDING, NO_SIGNAL, REFUSED }

    val text: String
        get() = when (kind) {
            Kind.OFF -> "Not sending"
            Kind.NOT_SET_UP -> PureTrack.NOT_SET_UP
            Kind.SENDING -> "Sending: $sent points this flight"
            Kind.NO_SIGNAL -> "No signal: $queued points waiting"
            Kind.REFUSED -> "PureTrack refused this app's key. Points are kept."
        }
}

/**
 * Wave 6, 6.6: positions to PureTrack during a real recording, when the pilot switched it on and the build has the
 * key. Rides on the live-tracking pieces: a [LiveQueue] of its own (`files/puretrack-queue.jsonl`, so points wait
 * without signal and survive a restart, and the Garud live link and PureTrack never take each other's points), the
 * same point spacing ([LiveFeedLogic], the live-tracking interval, 60 s at least in low-power mode) and the same
 * backoff. Started and stopped by [Speech]. Everything on [Dispatchers.IO]; the recorder is never slowed.
 */
@SuppressLint("StaticFieldLeak") // holds only the application context
object PureTrackFeed {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val wake = Channel<Unit>(Channel.CONFLATED)
    /** The last send of a recording that just ended and the first of the next never overlap. */
    private val lock = Mutex()

    /** Tests and a later build may put another sender here. */
    @Volatile var sender: PureTrackSender = HttpPureTrackSender()

    private val _status = MutableStateFlow(PureTrackStatus())
    val status: StateFlow<PureTrackStatus> = _status

    @Volatile private var queue: LiveQueue? = null

    fun queue(context: Context): LiveQueue = queue ?: synchronized(this) {
        queue ?: LiveQueue(File(context.applicationContext.filesDir, FILE), PureTrack.CAP).also { queue = it }
    }

    @Synchronized
    fun start(context: Context) {
        job?.cancel()
        val ctx = context.applicationContext
        val p = Settings.state.value
        val simulated = FlightRecorder.state.value.demo
        if (p.puretrackOn && !PureTrack.configured) { _status.value = PureTrackStatus(PureTrackStatus.Kind.NOT_SET_UP); return }
        if (!PureTrack.wanted(p, PureTrack.configured, simulated)) { _status.value = PureTrackStatus(); return }
        val every = maxOf(p.liveEverySec.coerceIn(5, 600), if (p.lowPower) LOW_POWER_EVERY_S else 0) * 1000L
        val logic = LiveFeedLogic(every)
        val id = PureTrack.cleanId(p.puretrackId)
        val label = LiveFeedLogic.trackName(p.pilotName, false)
        _status.value = PureTrackStatus(PureTrackStatus.Kind.SENDING)
        job = scope.launch {
            val q = queue(ctx)
            // Points left from a flight long ago are no use on a live map.
            q.peek(1).firstOrNull()?.let { if (System.currentTimeMillis() - it.t > PureTrack.STALE_MS) q.clear() }
            var sent = 0
            var lastSentAt: Long? = null
            var lastTry: Long? = null
            var notBefore = 0L
            var refused = false
            val backoff = LiveBackoff()
            launch {
                FlightRecorder.state.filter { it.recording && it.active && it.hasFix }.distinctUntilChangedBy { it.samples }.collect { s ->
                    val pt = logic.onFix(s.fixMs, s.lat, s.lon, s.altM, s.vario.toDouble(), s.speedMs.toDouble())
                    if (pt != null) { q.add(pt); wake.trySend(Unit) }
                }
            }
            while (isActive) {
                val now = System.currentTimeMillis()
                if (!refused && logic.sendDue(now, lastTry, q.size, false, notBefore)) {
                    lastTry = now
                    val battery = battery(ctx)
                    val out = lock.withLock { PureTrack.drain(q) { batch -> sender.send(PureTrack.body(PureTrack.key, id, label, battery, batch), batch.size) } }
                    sent += out.sent
                    if (out.sent > 0) { lastSentAt = System.currentTimeMillis(); backoff.reset() }
                    val f = out.failure
                    when {
                        f == null -> {}
                        f.code == PureTrack.REFUSED -> refused = true
                        f.offline -> notBefore = System.currentTimeMillis() + backoff.next()
                    }
                    _status.value = PureTrackStatus(
                        kind = when { refused -> PureTrackStatus.Kind.REFUSED; f?.offline == true -> PureTrackStatus.Kind.NO_SIGNAL; else -> PureTrackStatus.Kind.SENDING },
                        queued = q.size, sent = sent, lastSentAt = lastSentAt
                    )
                }
                val at = if (refused) null else logic.nextSendAt(lastTry, q.size, false, notBefore)
                val wait = at?.let { it - System.currentTimeMillis() }
                if (wait == null) wake.receive()
                else if (wait > 0) withTimeoutOrNull(wait) { wake.receive() }
                else delay(1_000L)
            }
        }
    }

    /** Ends with the recording: one last quiet try for what is left (the rest waits for the next flight). */
    @Synchronized
    fun stop() {
        val running = job != null
        job?.cancel()
        job = null
        val q = queue
        val p = Settings.state.value
        if (running && q != null && q.size > 0 && _status.value.kind != PureTrackStatus.Kind.REFUSED) {
            val id = PureTrack.cleanId(p.puretrackId)
            val label = LiveFeedLogic.trackName(p.pilotName, false)
            scope.launch {
                withTimeoutOrNull(FINAL_MS) {
                    lock.withLock { PureTrack.drain(q) { batch -> sender.send(PureTrack.body(PureTrack.key, id, label, null, batch), batch.size) } }
                }
                _status.value = PureTrackStatus()
            }
        } else _status.value = PureTrackStatus()
    }

    private fun battery(ctx: Context): Int? = try {
        ctx.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
    } catch (_: Exception) {
        null
    }

    const val FILE = "puretrack-queue.jsonl"
    /** Wave 6, 6.5: low-power mode spaces live points at least this far apart. */
    const val LOW_POWER_EVERY_S = 60
    private const val FINAL_MS = 20_000L
}
