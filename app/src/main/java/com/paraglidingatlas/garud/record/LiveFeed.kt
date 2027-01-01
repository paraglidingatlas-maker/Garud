package com.paraglidingatlas.garud.record

import android.annotation.SuppressLint
import android.content.Context
import android.os.BatteryManager
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.Live
import com.paraglidingatlas.garud.data.LiveApi
import com.paraglidingatlas.garud.data.LiveBackoff
import com.paraglidingatlas.garud.data.LiveIdentity
import com.paraglidingatlas.garud.data.LivePoint
import com.paraglidingatlas.garud.data.LiveQueue
import com.paraglidingatlas.garud.data.LiveResult
import com.paraglidingatlas.garud.data.LiveSession
import com.paraglidingatlas.garud.data.PilotState
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.SupabaseLiveApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import com.paraglidingatlas.garud.l10n.tr

/** Wave 3, S2: what live tracking is doing, for the in-flight chip and settings. */
data class LiveStatus(
    val kind: Kind = Kind.OFF,
    /** Points waiting to be sent. */
    val queued: Int = 0,
    /** When the server last took a batch, epoch ms. */
    val lastSentAt: Long? = null,
    /** The last try found no signal (or the server busy). */
    val offline: Boolean = false,
    /** Points sent this recording. */
    val sent: Int = 0
) {
    enum class Kind { OFF, NOT_SET_UP, SENDING, QUEUED }

    /** Short words for the in-flight chip; null when tracking is off. */
    val chip: String?
        get() = when (kind) {
            Kind.OFF -> null
            Kind.NOT_SET_UP -> tr("Live · not set up")
            Kind.SENDING -> tr("Live")
            Kind.QUEUED -> when {
                offline -> tr("Live · no signal")
                else -> tr("Live · {0} queued", queued)
            }
        }
}

/**
 * Wave 3, S2: the pure part of the live feed: which fixes become points, the pilot's state from the flight events, the
 * name shown on the link, and when a batch is due. No clock, no Android.
 */
class LiveFeedLogic(
    /** Point spacing; followed from the settings during a recording (review fix: low power switched on mid-flight). */
    @Volatile var everyMs: Long,
    val sendEveryMs: Long = SEND_EVERY_MS
) {
    var state: PilotState = PilotState.GROUND
        private set
    private var lastPointT: Long? = null

    /** TakeOff makes the state flying, Landing makes it ground. Returns true when the state changed. */
    fun onEvent(e: FlightEvent): Boolean {
        val next = when (e) {
            is FlightEvent.TakeOff -> PilotState.FLYING
            is FlightEvent.Landing -> PilotState.GROUND
            else -> return false
        }
        val changed = next != state
        state = next
        return changed
    }

    /** A point when one is due at fix time [t] (the first fix, then one every [everyMs]); null otherwise. */
    fun onFix(t: Long, lat: Double, lon: Double, alt: Double?, vario: Double?, speed: Double?): LivePoint? {
        val last = lastPointT
        if (last != null && t - last < everyMs - TOLERANCE_MS && t >= last) return null
        lastPointT = t
        return LivePoint(t, lat, lon, alt, vario, speed)
    }

    /**
     * True when the sender should try now: something to say (points waiting or a new state), and the last try at
     * least [sendEveryMs] ago, and not waiting out a no-signal backoff ([notBeforeMs]).
     */
    fun sendDue(nowMs: Long, lastTryMs: Long?, queued: Int, stateDirty: Boolean, notBeforeMs: Long): Boolean {
        if (queued == 0 && !stateDirty) return false
        if (nowMs < notBeforeMs) return false
        return lastTryMs == null || nowMs - lastTryMs >= sendEveryMs
    }

    /**
     * When [sendDue] next becomes true, epoch ms (may be in the past: due now), or null when there is nothing to send
     * (then wait for a new point or state). The feed sleeps until then instead of waking every few seconds.
     */
    fun nextSendAt(lastTryMs: Long?, queued: Int, stateDirty: Boolean, notBeforeMs: Long): Long? {
        if (queued == 0 && !stateDirty) return null
        return maxOf(notBeforeMs, lastTryMs?.plus(sendEveryMs) ?: Long.MIN_VALUE)
    }

    companion object {
        const val SEND_EVERY_MS = 30_000L
        /** Fixes come once a second; take the one nearest the interval rather than the one after it. */
        const val TOLERANCE_MS = 500L

        /** Point spacing for [p]: the live-tracking interval, 60 s at least in low-power mode (Wave 6, 6.5). */
        fun pointEveryMs(p: com.paraglidingatlas.garud.data.Prefs): Long =
            maxOf(p.liveEverySec.coerceIn(5, 600), if (p.lowPower) PureTrackFeed.LOW_POWER_EVERY_S else 0) * 1000L

        /** The name on the link: the pilot's name (or "Pilot"), with "TEST " in front for a simulated flight. */
        fun trackName(pilotName: String, simulated: Boolean): String =
            ((if (simulated) "TEST " else "") + pilotName.trim().ifBlank { tr("Pilot") }).take(40)
    }
}

/**
 * Wave 3, S2: live tracking during a recording. Started and stopped by [Speech] next to [SafetyFeed]. While live
 * tracking is on (settings, or [forceOn] for a tour group) and the service is set up: one point every 15, 30 or 60 s
 * into [LiveQueue], sent in batches at most every 30 s with the state (flying after take-off, ground after landing)
 * and battery %. Simulated flights send too, named "TEST ...".
 *
 * Never slows a flight: everything runs on [Dispatchers.IO]; without signal points wait in the queue file and are
 * sent later (backoff 30 s, 1, 2, then 5 min). At the end it stores battery and points sent for the debrief.
 */
/**
 * Wave 3, S2: sends what is waiting in a [LiveQueue] in batches of [LiveQueue.BATCH]. Every send on a queue goes
 * through [lock], so the last send of a recording that just stopped and the first of a new one never overlap (they
 * would both peek the same batch). Each accepted batch is confirmed by its points, not by a count.
 */
object LiveSender {
    val lock = Mutex()

    /** What [drain] did: points the server took, and the refusal that stopped it (null when all went). */
    data class Outcome(val sent: Int, val failure: LiveResult.Failed?, val lastBatch: Int)

    suspend fun drain(q: LiveQueue, push: suspend (List<LivePoint>) -> LiveResult<Int>, onBatch: (Int) -> Unit = {}): Outcome =
        lock.withLock {
            var sent = 0
            do {
                val batch = q.peek(LiveQueue.BATCH)
                val r = push(batch)
                if (r is LiveResult.Failed) {
                    // A batch the server refuses as bad would be refused forever: take it out, never send it again.
                    if (r.code == LiveResult.BAD_INPUT) q.confirm(batch)
                    return@withLock Outcome(sent, r, batch.size)
                }
                q.confirm(batch)
                sent += batch.size
                onBatch(batch.size)
                // A full batch means more are waiting (back from no signal): send them straight away.
            } while (batch.size == LiveQueue.BATCH && q.size > 0)
            Outcome(sent, null, 0)
        }
}

@SuppressLint("StaticFieldLeak") // holds only the application context
object LiveFeed {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var app: Context? = null

    private val _status = MutableStateFlow(LiveStatus())
    val status: StateFlow<LiveStatus> = _status

    /** T1 sets this so every flight is tracked while the pilot is in a tour group. */
    @Volatile
    var forceOn: (Context) -> Boolean = { com.paraglidingatlas.garud.data.Tour.forcesLiveTracking(it) } // Wave 3: pilots in a tour group are always tracked

    /** The one queue file, shared with whoever needs it. */
    fun queue(context: Context): LiveQueue = LiveQueue.shared(context)

    /** Wakes the send loop: a new point or a new state. */
    private val wake = Channel<Unit>(Channel.CONFLATED)

    /** True when this recording should be tracked: the switch in settings, or a tour group. */
    fun wanted(context: Context): Boolean = Settings.state.value.liveOn || try { forceOn(context) } catch (_: Exception) { false } ||
        try { com.paraglidingatlas.garud.data.DueBack.watching(context) } catch (_: Exception) { false } // Step 25: a back-by plan needs the positions

    @Synchronized
    fun start(context: Context) {
        job?.cancel()
        val ctx = context.applicationContext
        app = ctx
        SupabaseLiveApi.install()
        try { com.paraglidingatlas.garud.data.LandedStatus.onRecordingStart(ctx) } catch (_: Exception) {} // Step 10
        current = null
        if (!wanted(ctx)) { _status.value = LiveStatus(LiveStatus.Kind.OFF); return }
        if (Live.api == null) { _status.value = LiveStatus(LiveStatus.Kind.NOT_SET_UP); return }
        val p = Settings.state.value
        val logic = LiveFeedLogic(LiveFeedLogic.pointEveryMs(p)) // Wave 6, 6.5: 60 s at least in low-power mode
        val run = Run(ctx, logic, LiveFeedLogic.trackName(p.pilotName, FlightRecorder.state.value.demo), System.currentTimeMillis())
        _status.value = LiveStatus(LiveStatus.Kind.SENDING)
        current = run
        job = scope.launch {
            run.batteryStart = battery(ctx)
            val q = queue(ctx)
            // Review fix: the point spacing follows the settings (low power switched on or off mid-flight).
            launch { Settings.state.map { LiveFeedLogic.pointEveryMs(it) }.distinctUntilChanged().collect { logic.everyMs = it } }
            launch {
                FlightRecorder.events.collect { e ->
                    if (synchronized(run) { logic.onEvent(e).also { if (it) run.dirty = true } }) wake.trySend(Unit)
                }
            }
            launch {
                FlightRecorder.state.filter { it.recording && it.hasFix }.distinctUntilChangedBy { it.samples }.collect { s ->
                    val pt = synchronized(run) {
                        logic.onFix(s.fixMs, s.lat, s.lon, s.altM, s.vario.toDouble(), s.speedMs.toDouble())
                    }
                    if (pt != null) { q.add(pt); publish(run, q); wake.trySend(Unit) }
                }
            }
            while (isActive) {
                try { run.trySend(q, Live.api ?: break) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {}
                // Sleep until the next send is due, or until a new point or state arrives when nothing waits.
                val at = run.nextSendAt(q)
                val wait = at?.let { it - System.currentTimeMillis() }
                if (wait == null) wake.receive()
                else if (wait > 0) withTimeoutOrNull(wait) { wake.receive() }
                else delay(MIN_LOOP_MS) // due now but the try did not send (e.g. a refusal): never spin
            }
        }
    }

    @Volatile private var current: Run? = null

    /** Ends with the recording: one last quiet try to send what is left, and the battery figures for the debrief. */
    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
        val run = current
        if (run == null) { _status.value = LiveStatus(); return }
        current = null
        val ctx = run.ctx
        scope.launch {
            val q = queue(ctx)
            val api = Live.api
            run.batteryEnd = battery(ctx)
            writeSession(run)
            if (api != null) {
                // Down on the ground now: say so, unless the pilot or a guide set a state after landing.
                run.finalState()
                withTimeoutOrNull(FINAL_MS) { run.trySend(q, api, force = true) }
                writeSession(run)
            }
            _status.value = LiveStatus()
        }
    }

    private fun writeSession(run: Run) {
        try {
            val s = LiveSession(run.startMs, System.currentTimeMillis(), run.batteryStart, run.batteryEnd, run.sent)
            File(run.ctx.filesDir, LiveSession.LAST).writeText(s.toJson().toString())
        } catch (_: Exception) {}
    }

    private fun publish(run: Run, q: LiveQueue) {
        if (current !== run && job != null) return
        val n = q.size
        _status.value = LiveStatus(
            kind = if (n > 0 && (run.offline || run.failures > 0)) LiveStatus.Kind.QUEUED else LiveStatus.Kind.SENDING,
            queued = n, lastSentAt = run.lastSentAt, offline = run.offline, sent = run.sent
        )
    }

    private fun battery(ctx: Context): Int? = try {
        val bm = ctx.getSystemService(BatteryManager::class.java)
        bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
    } catch (_: Exception) {
        null
    }

    /** One recording's sending state. */
    private class Run(val ctx: Context, val logic: LiveFeedLogic, val name: String, val startMs: Long) {
        var dirty = true // say "here I am" once at the start
        var lastTry: Long? = null
        var notBefore = 0L
        var lastSentAt: Long? = null
        var offline = false
        var failures = 0
        var sent = 0
        var batteryStart: Int? = null
        var batteryEnd: Int? = null
        private var stateOverride: PilotState? = null
        private val backoff = LiveBackoff()

        fun finalState() {
            synchronized(this) {
                if (logic.state == PilotState.FLYING) stateOverride = PilotState.GROUND
                dirty = true
            }
        }

        fun nextSendAt(q: LiveQueue): Long? = synchronized(this) { logic.nextSendAt(lastTry, q.size, dirty, notBefore) }

        suspend fun trySend(q: LiveQueue, api: LiveApi, force: Boolean = false) {
            val now = System.currentTimeMillis()
            val (due, state) = synchronized(this) {
                (force || logic.sendDue(now, lastTry, q.size, dirty, notBefore)) to (stateOverride ?: logic.state)
            }
            if (!due) return
            synchronized(this) { lastTry = now }
            val reg = LiveIdentity.ensureRegistered(ctx, api, name)
            if (reg is LiveResult.Failed) { failed(reg); return }
            val me = LiveIdentity.get(ctx)
            val out = LiveSender.drain(q, { batch -> api.pushPositions(me.id, me.token, batch, state, battery(ctx)) }) { n ->
                synchronized(this) {
                    sent += n
                    dirty = false
                    offline = false
                    failures = 0
                    lastSentAt = System.currentTimeMillis()
                }
                backoff.reset()
                publish(this, q)
            }
            out.failure?.let { failed(it) } // a bad batch was already taken out by the sender: never sent again
        }

        private fun failed(r: LiveResult.Failed) {
            val now = System.currentTimeMillis()
            synchronized(this) {
                failures++
                offline = r.offline
                when {
                    r.offline -> notBefore = now + backoff.next()
                    r.code == LiveResult.NO_TRACK -> { LiveIdentity.markUnregistered(ctx); notBefore = now }
                    r.code == LiveResult.BAD_INPUT -> notBefore = now
                    else -> notBefore = now + backoff.next()
                }
            }
            publish(this, q = queue(ctx))
        }
    }

    /** The shortest sleep of the send loop, so a try that sends nothing can never spin. */
    private const val MIN_LOOP_MS = 1_000L
    private const val FINAL_MS = 20_000L
}
