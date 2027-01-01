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
 * Step 10: "Landed safe" or "Need a ride" on the live link of a pilot who is not in a tour group (a tour pilot
 * tells the guide through [Tour]). The choice is saved at once and sent to the live service in the background
 * (`set_state`, which the service has had since the tours), retried while there is no signal. It is dropped at the
 * start of the next recording. Never sent over an open crash or SOS alert.
 */
object LandedStatus {
    data class State(val pending: PilotState? = null, val sent: PilotState? = null) {
        val chosen: PilotState? get() = pending ?: sent
    }

    val CHOICES = setOf(PilotState.LANDED_OK, PilotState.NEED_PICKUP)
    private const val KEY_PENDING = "landed.pending"
    private const val KEY_SENT = "landed.sent"
    private const val RETRY_MS = 30_000L
    private const val RETRY_FOR_MS = 30 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sending: Job? = null
    private var loaded = false
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private fun prefs(c: Context) = c.getSharedPreferences("garud", Context.MODE_PRIVATE)
    private fun of(wire: String?) = CHOICES.firstOrNull { it.wire == wire }

    @Synchronized
    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(context)
        _state.value = State(of(p.getString(KEY_PENDING, null)), of(p.getString(KEY_SENT, null)))
        if (_state.value.pending != null) resend(context.applicationContext)
    }

    private fun save(context: Context, s: State) {
        _state.value = s
        prefs(context).edit().putString(KEY_PENDING, s.pending?.wire).putString(KEY_SENT, s.sent?.wire).apply()
    }

    /** False when it was not set: not one of the two choices, or an alert of this phone is open. */
    fun set(context: Context, state: PilotState, alarmOpen: Boolean = false): Boolean {
        ensureLoaded(context)
        if (state !in CHOICES || Tour.openAlarm(context, alarmOpen) != null) return false
        synchronized(this) { save(context, _state.value.copy(pending = state)) }
        resend(context.applicationContext)
        return true
    }

    /** What was chosen after the last landing no longer holds. */
    fun onRecordingStart(context: Context) {
        ensureLoaded(context)
        synchronized(this) {
            sending?.cancel(); sending = null
            if (_state.value != State()) save(context, State())
        }
    }

    @Synchronized
    private fun resend(app: Context) {
        sending?.cancel()
        sending = scope.launch {
            val until = System.currentTimeMillis() + RETRY_FOR_MS
            while (true) {
                val want = _state.value.pending ?: return@launch
                val api = Live.api ?: return@launch
                val me = LiveIdentity.get(app)
                when (val r = api.setState(me.id, me.token, want)) {
                    is LiveResult.Ok -> {
                        synchronized(this@LandedStatus) { if (_state.value.pending == want) save(app, State(null, want)) }
                        return@launch
                    }
                    is LiveResult.Failed -> if (!r.offline || System.currentTimeMillis() > until) {
                        // Refused (no track on the service: live tracking sent nothing this flight), or no signal for too long.
                        synchronized(this@LandedStatus) { if (_state.value.pending == want) save(app, _state.value.copy(pending = null)) }
                        return@launch
                    }
                }
                delay(RETRY_MS)
            }
        }
    }
}
