package com.paraglidingatlas.garud.data

/**
 * Wave 3, S3 (beta): what happens after a [CrashSignal], as a pure state machine so it can be tested with a fake
 * [LiveApi]. [com.paraglidingatlas.garud.record.CrashWatch] drives it: [start] on a signal, [tick] once a second,
 * [step] whenever [due], [cancel] on "I'm OK".
 *
 * - **Countdown** ([start]): [CrashState.endMs] is when the alert goes out unless the pilot says "I'm OK".
 * - **Alerted** ([tick] returns true once): the alert is raised through the live service, if it is set up
 *   ([AlertStatus.NOT_SET_UP] otherwise, and nothing is sent). Offline or refused, it is tried again every
 *   [RETRY_MS] for [KEEP_TRYING_MS]; a refusal by the server is tried [MAX_REFUSALS] times at most.
 * - **I'm OK** ([cancel]): in the countdown, nothing was sent and nothing is. After an alert went out, the alert
 *   is cancelled on the server (retried the same way); one still being sent is cancelled as soon as it lands.
 *   When the alert's id is not known (a send whose answer was lost) or its cancel was refused, every open alert
 *   of the track is closed with [LiveApi.cancelAlerts] instead ([CrashState.cancelAll]), so none stays stuck.
 *
 * [identity] gives the track id and write token, registering the track quietly first (with "TEST" in the name
 * for a simulated crash); null when that failed, so the send is tried again later.
 */
class CrashCountdown(
    private val api: () -> LiveApi?,
    private val identity: suspend (api: LiveApi, test: Boolean) -> Pair<String, String>?
) {
    private val lock = Any()

    @Volatile
    var state: CrashState = CrashState()
        private set

    /** Called after every change, e.g. to publish the state to the screen. */
    var onChange: (CrashState) -> Unit = {}

    private fun set(s: CrashState) {
        state = s
        onChange(s)
    }

    /** A signal arrived: starts the countdown. False (and nothing changes) when one is already running. */
    fun start(signal: CrashSignal, nowMs: Long, countdownS: Int, test: Boolean = false): Boolean = synchronized(lock) {
        if (state.phase != CrashPhase.IDLE) return false
        val s = countdownS.coerceIn(MIN_COUNTDOWN_S, MAX_COUNTDOWN_S)
        set(CrashState(
            phase = CrashPhase.COUNTDOWN, signal = signal, test = test, startMs = nowMs, endMs = nowMs + s * 1000L,
            cancelling = state.cancelling, cancelAlertId = state.cancelAlertId, cancelTrack = state.cancelTrack,
            cancelUntilMs = state.cancelUntilMs, cancelNextMs = state.cancelNextMs, cancelAll = state.cancelAll
        ))
        true
    }

    /** Whole seconds left in the countdown, rounded up; 0 outside it. */
    fun secondsLeft(nowMs: Long): Int {
        val s = state
        if (s.phase != CrashPhase.COUNTDOWN) return 0
        return ((s.endMs - nowMs + 999) / 1000).toInt().coerceAtLeast(0)
    }

    /** Once a second. True exactly once: when the countdown has just run out and the alert stage begins. */
    fun tick(nowMs: Long): Boolean = synchronized(lock) {
        val s = state
        if (s.phase != CrashPhase.COUNTDOWN || nowMs < s.endMs) return false
        val status = if (api() == null) AlertStatus.NOT_SET_UP else AlertStatus.SENDING
        set(s.copy(phase = CrashPhase.ALERTED, expiredAtMs = nowMs, alert = status, nextTryMs = nowMs))
        true
    }

    /** True when [step] has network work to do now. */
    fun due(nowMs: Long): Boolean {
        val s = state
        val send = s.phase == CrashPhase.ALERTED && s.alert == AlertStatus.SENDING && !s.inFlight && nowMs >= s.nextTryMs
        val cancel = s.cancelling && !s.cancelInFlight && nowMs >= s.cancelNextMs
        return send || cancel
    }

    /** True while there is anything left to try later (so the caller keeps its timer running). */
    fun pending(): Boolean {
        val s = state
        return (s.phase == CrashPhase.ALERTED && s.alert == AlertStatus.SENDING) || s.cancelling
    }

    /** Does whatever network work is due: raising the alert, or cancelling one. Never throws. */
    suspend fun step(nowMs: Long) {
        if (sendDue(nowMs)) send(nowMs)
        if (cancelDue(nowMs)) sendCancel(nowMs)
    }

    private fun sendDue(nowMs: Long): Boolean = synchronized(lock) {
        val s = state
        if (s.phase != CrashPhase.ALERTED || s.alert != AlertStatus.SENDING || s.inFlight || nowMs < s.nextTryMs) return false
        // A "close every alert" from an earlier crash goes first, or it would close this new alert too.
        if (s.cancelling && s.cancelAll) return false
        if (nowMs - s.expiredAtMs > KEEP_TRYING_MS) { set(s.copy(alert = AlertStatus.GAVE_UP)); return false }
        set(s.copy(inFlight = true))
        true
    }

    private suspend fun send(nowMs: Long) {
        val sig = state.signal
        val test = state.test
        val a = api()
        var result: LiveResult<Long> = LiveResult.Failed(LiveResult.NOT_SET_UP)
        var track: Pair<String, String>? = null
        if (a != null && sig != null) {
            track = try { identity(a, test) } catch (_: Exception) { null }
            result = if (track == null) LiveResult.Failed(LiveResult.OFFLINE, offline = true) else try {
                a.raiseAlert(track.first, track.second, AlertKind.CRASH, sig.lat, sig.lon, sig.alt)
            } catch (_: Exception) {
                LiveResult.Failed(LiveResult.OFFLINE, offline = true)
            }
        }
        synchronized(lock) {
            val s = state
            val id = result.valueOrNull()
            if (s.phase != CrashPhase.ALERTED || s.signal != sig) {
                // "I'm OK" came while this was on its way: if it got through, cancel it straight away.
                if (id != null && track != null) set(s.copy(
                    cancelling = true, cancelAlertId = id, cancelTrack = track, cancelAll = false,
                    cancelUntilMs = nowMs + KEEP_TRYING_MS, cancelNextMs = nowMs, cancelRefusals = 0
                ))
                return
            }
            when {
                a == null -> set(s.copy(inFlight = false, alert = AlertStatus.NOT_SET_UP))
                id != null -> set(s.copy(inFlight = false, alert = AlertStatus.SENT, alertId = id, track = track, tries = s.tries + 1))
                else -> {
                    val f = result as LiveResult.Failed
                    val refusals = s.refusals + if (f.offline) 0 else 1
                    val gaveUp = refusals >= MAX_REFUSALS || nowMs + RETRY_MS - s.expiredAtMs > KEEP_TRYING_MS
                    set(s.copy(
                        inFlight = false, tries = s.tries + 1, refusals = refusals, lastFailure = f.code, offline = f.offline,
                        nextTryMs = nowMs + RETRY_MS, alert = if (gaveUp) AlertStatus.GAVE_UP else AlertStatus.SENDING
                    ))
                }
            }
        }
    }

    /**
     * "I'm OK". Ends the countdown or the alert stage. Returns what the pilot should be told: whether an alert
     * had gone out and is now being cancelled on the server.
     */
    fun cancel(nowMs: Long): CancelOutcome = synchronized(lock) {
        val s = state
        when (s.phase) {
            CrashPhase.IDLE -> CancelOutcome.NOTHING
            CrashPhase.COUNTDOWN -> { set(CrashState(cancelling = s.cancelling, cancelAlertId = s.cancelAlertId,
                cancelTrack = s.cancelTrack, cancelUntilMs = s.cancelUntilMs, cancelNextMs = s.cancelNextMs,
                cancelAll = s.cancelAll)); CancelOutcome.BEFORE_ALERT }
            CrashPhase.ALERTED -> {
                val id = s.alertId
                val track = s.track
                if (s.alert == AlertStatus.SENT && id != null && track != null) {
                    set(CrashState(cancelling = true, cancelAlertId = id, cancelTrack = track,
                        cancelUntilMs = nowMs + KEEP_TRYING_MS, cancelNextMs = nowMs))
                    CancelOutcome.ALERT_CANCELLING
                } else if (s.inFlight) {
                    // One is on its way: send() cancels it when it lands.
                    set(CrashState(cancelling = s.cancelling, cancelAlertId = s.cancelAlertId, cancelTrack = s.cancelTrack,
                        cancelUntilMs = s.cancelUntilMs, cancelNextMs = s.cancelNextMs, cancelAll = s.cancelAll))
                    CancelOutcome.ALERT_CANCELLING
                } else if (s.tries > 0 && api() != null) {
                    // Tried before without a clear answer (a timeout can hide an alert that did arrive):
                    // close every open alert of the track, to be sure.
                    set(CrashState(cancelling = true, cancelAll = true, cancelAlertId = null, cancelTrack = s.track ?: s.cancelTrack,
                        cancelUntilMs = nowMs + KEEP_TRYING_MS, cancelNextMs = nowMs))
                    CancelOutcome.ALERT_CANCELLING
                } else {
                    // Nothing reached the server.
                    set(CrashState(cancelling = s.cancelling, cancelAlertId = s.cancelAlertId, cancelTrack = s.cancelTrack,
                        cancelUntilMs = s.cancelUntilMs, cancelNextMs = s.cancelNextMs, cancelAll = s.cancelAll))
                    CancelOutcome.NOT_SENT
                }
            }
        }
    }

    private fun cancelDue(nowMs: Long): Boolean = synchronized(lock) {
        val s = state
        if (!s.cancelling || s.cancelInFlight || nowMs < s.cancelNextMs) return false
        if (nowMs > s.cancelUntilMs) { set(s.copy(cancelling = false, cancelFailed = true)); return false }
        set(s.copy(cancelInFlight = true))
        true
    }

    private suspend fun sendCancel(nowMs: Long) {
        val s0 = state
        val all = s0.cancelAll || s0.cancelAlertId == null
        val id = s0.cancelAlertId
        val a = api()
        var track = s0.cancelTrack
        if (a != null && track == null && all) track = try { identity(a, s0.test) } catch (_: Exception) { null }
        val r: LiveResult<Unit> = when {
            a == null -> LiveResult.Failed(LiveResult.NOT_SET_UP)
            track == null -> LiveResult.Failed(LiveResult.OFFLINE, offline = true)
            else -> try {
                if (all) a.cancelAlerts(track.first, track.second) else a.cancelAlert(track.first, track.second, id!!)
            } catch (_: Exception) {
                LiveResult.Failed(LiveResult.OFFLINE, offline = true)
            }
        }
        synchronized(lock) {
            val s = state
            if (r.ok || a == null) {
                set(s.copy(cancelling = false, cancelInFlight = false, cancelAlertId = null, cancelTrack = null,
                    cancelDone = r.ok, cancelFailed = !r.ok, cancelDoneAll = r.ok && all, cancelAll = false))
            } else {
                val f = r as LiveResult.Failed
                val refused = !f.offline && s.cancelRefusals + 1 >= MAX_REFUSALS
                if (refused && !all) {
                    // That one alert could not be cancelled: close every open alert of the track instead.
                    set(s.copy(cancelInFlight = false, cancelNextMs = nowMs, cancelRefusals = 0, cancelAll = true,
                        cancelTrack = track))
                } else {
                    set(s.copy(cancelInFlight = false, cancelNextMs = nowMs + RETRY_MS, cancelTrack = track ?: s.cancelTrack,
                        cancelRefusals = s.cancelRefusals + if (f.offline) 0 else 1,
                        cancelling = !refused, cancelFailed = refused))
                }
            }
        }
    }

    companion object {
        const val RETRY_MS = 30_000L
        const val KEEP_TRYING_MS = 30 * 60_000L
        const val MAX_REFUSALS = 3
        const val MIN_COUNTDOWN_S = 30
        const val MAX_COUNTDOWN_S = 120
    }
}

enum class CrashPhase { IDLE, COUNTDOWN, ALERTED }

/** Where the alert to the live service stands once the countdown ran out. */
enum class AlertStatus { NONE, NOT_SET_UP, SENDING, SENT, GAVE_UP }

enum class CancelOutcome { NOTHING, BEFORE_ALERT, ALERT_CANCELLING, NOT_SENT }

/**
 * One crash, from countdown to alert. The cancel fields carry on after "I'm OK" until the server has been told
 * (they survive a new countdown, so a quick second crash does not lose a pending cancel).
 */
data class CrashState(
    val phase: CrashPhase = CrashPhase.IDLE,
    val signal: CrashSignal? = null,
    /** A simulated crash: the alert goes out as TEST and the SOS text starts "TEST ONLY". */
    val test: Boolean = false,
    val startMs: Long = 0,
    val endMs: Long = 0,
    val expiredAtMs: Long = 0,
    val alert: AlertStatus = AlertStatus.NONE,
    val alertId: Long? = null,
    val track: Pair<String, String>? = null,
    val inFlight: Boolean = false,
    val nextTryMs: Long = 0,
    val tries: Int = 0,
    val refusals: Int = 0,
    val lastFailure: String? = null,
    val offline: Boolean = false,
    // Cancelling an alert that went out.
    val cancelling: Boolean = false,
    val cancelInFlight: Boolean = false,
    val cancelAlertId: Long? = null,
    val cancelTrack: Pair<String, String>? = null,
    val cancelUntilMs: Long = 0,
    val cancelNextMs: Long = 0,
    val cancelRefusals: Int = 0,
    val cancelDone: Boolean = false,
    val cancelFailed: Boolean = false,
    /** The pending cancel closes every open alert of the track (`cancelAlerts`): the id is unknown or was refused. */
    val cancelAll: Boolean = false,
    /** The last cancel that went through closed every open alert of the track. */
    val cancelDoneAll: Boolean = false
) {
    /**
     * Whether an alert from this crash is, or may be, open on the service now: sent, or tried without a clear
     * answer. Saved by the watcher so it can be closed later even if the app is closed meanwhile.
     */
    val mayBeOpen: Boolean
        get() = phase == CrashPhase.ALERTED && (alert == AlertStatus.SENT || inFlight || (tries > 0 && alert != AlertStatus.NOT_SET_UP))
}
