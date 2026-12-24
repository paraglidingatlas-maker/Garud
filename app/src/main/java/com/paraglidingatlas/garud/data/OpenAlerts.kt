package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Wave 3, S3 and T1 (review fix 1): the crash and SOS alerts this phone has raised (or may have raised: a send
 * whose answer never came) and not yet cancelled, kept in the `garud` preferences so they survive the app being
 * closed. An alert must never stay stuck open on the service: "I'm OK" on the SOS card or the Tour screen
 * cancels them, and so does the start of the next recording, quietly.
 *
 * The value of each entry is the alert id, or [UNKNOWN] when the id never came back.
 */
object OpenAlerts {
    const val UNKNOWN = 0L
    /** Offline: tried again every 30 s for 30 minutes. */
    const val RETRY_MS = 30_000L
    const val RETRY_FOR_MS = 30 * 60_000L

    private const val KEY = "alerts.open."

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<Map<AlertKind, Long>>(emptyMap())
    /** What is open now. Empty until [ensureLoaded]. */
    val state: StateFlow<Map<AlertKind, Long>> = _state
    @Volatile private var loaded = false
    private var cancelling: Job? = null

    private val _busy = MutableStateFlow(false)
    /** True while a cancel is on its way (or waiting for signal). */
    val busy: StateFlow<Boolean> = _busy

    // Wave 5, R6: kept out of the "garud" file, which Android backs up; moved there once by [LiveStatePrefs].
    private fun prefs(c: Context) = LiveStatePrefs.of(c)

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val p = prefs(context)
            _state.value = AlertKind.entries.mapNotNull { k ->
                if (p.contains(KEY + k.wire)) k to p.getLong(KEY + k.wire, UNKNOWN) else null
            }.toMap()
            loaded = true
        }
    }

    fun isOpen(context: Context, kind: AlertKind? = null): Boolean {
        ensureLoaded(context)
        return if (kind == null) _state.value.isNotEmpty() else kind in _state.value
    }

    /** An alert of [kind] is (or may be) open; [id] is [UNKNOWN] until the service answers. */
    @Synchronized
    fun mark(context: Context, kind: AlertKind, id: Long = UNKNOWN) {
        ensureLoaded(context)
        if (_state.value[kind] == id) return
        _state.value = _state.value + (kind to id)
        prefs(context).edit().putLong(KEY + kind.wire, id).apply()
    }

    /** Closed on the service (or [kind] null: every alert of this phone). */
    @Synchronized
    fun clear(context: Context, kind: AlertKind? = null) {
        ensureLoaded(context)
        val kinds = if (kind == null) AlertKind.entries else listOf(kind)
        if (kinds.none { it in _state.value }) return
        _state.value = _state.value - kinds.toSet()
        prefs(context).edit().apply { kinds.forEach { remove(KEY + it.wire) } }.apply()
    }

    /**
     * Cancels every open alert of this phone's track on the service, in the background, retried every 30 s
     * while offline. [onDone] gets true when the service confirmed it (or there was nothing to cancel).
     */
    @Synchronized
    fun cancelAll(context: Context, api: LiveApi?, onDone: (Boolean) -> Unit = {}) {
        val app = context.applicationContext
        ensureLoaded(app)
        if (_state.value.isEmpty()) { onDone(true); return }
        if (api == null) { onDone(false); return }
        cancelling?.cancel()
        _busy.value = true
        cancelling = scope.launch {
            val until = System.currentTimeMillis() + RETRY_FOR_MS
            var ok = false
            try {
                while (true) {
                    val open = _state.value
                    if (open.isEmpty()) { ok = true; break }
                    val me = LiveIdentity.get(app)
                    val r = try { close(api, me.id, me.token, open) } catch (_: Exception) { LiveResult.Failed(LiveResult.OFFLINE, offline = true) }
                    if (r.ok) { clear(app); ok = true; break }
                    val f = r as LiveResult.Failed
                    // Refused (the track is gone, or the token no longer fits): nothing more can be done from here.
                    if (!f.offline) { if (f.code == LiveResult.NO_TRACK || f.code == LiveResult.BAD_TOKEN) clear(app); break }
                    if (System.currentTimeMillis() > until) break
                    delay(RETRY_MS)
                }
            } finally {
                _busy.value = false
            }
            onDone(ok)
        }
    }

    /** Stops a cancel waiting for signal (e.g. a new alert was raised meanwhile). */
    @Synchronized
    fun stopCancelling() {
        cancelling?.cancel(); cancelling = null
        _busy.value = false
    }

    /**
     * Pure: closes [open] on the service. Each known id is cancelled on its own; if any id is unknown or its
     * cancel is refused, every open alert of the track is closed with `cancelAlerts`. Offline is reported as
     * such, so the caller tries again.
     */
    suspend fun close(api: LiveApi, id: String, token: String, open: Map<AlertKind, Long>): LiveResult<Unit> {
        var needAll = false
        for ((_, alertId) in open) {
            if (alertId == UNKNOWN) { needAll = true; continue }
            val r = api.cancelAlert(id, token, alertId)
            if (r is LiveResult.Failed) {
                if (r.offline) return r
                needAll = true
            }
        }
        return if (needAll) api.cancelAlerts(id, token) else LiveResult.Ok(Unit)
    }
}
