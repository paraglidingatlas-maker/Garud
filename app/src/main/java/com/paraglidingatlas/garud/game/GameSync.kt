package com.paraglidingatlas.garud.game

import android.content.Context
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.SiteStore
import com.paraglidingatlas.garud.record.FlightRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * G0.3: when the engine runs: on app open, when the logbook changes, after a readiness check, on return to home and
 * after the rules download. Debounced about 2 s, one run at a time, on IO. Never while recording or armed: [inAir] is
 * the one place the game reads the recorder, and every game entry point checks it.
 */
object GameSync {
    const val DEBOUNCE_MS = 2_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    @Volatile private var pending: Job? = null
    @Volatile private var started = false

    private val _report = MutableStateFlow<GameReport?>(null)
    /** What the last run found, for the game check screen. */
    val report: StateFlow<GameReport?> = _report

    /** Recording or armed (armed counts as recording). */
    fun inAir(): Boolean = FlightRecorder.state.value.let { it.recording || it.armed }

    /** Called once from MainActivity: listens for logbook and limits changes, refreshes the rules, and runs once. */
    fun start(context: Context) {
        val app = context.applicationContext
        if (started) { poke(app); return }
        started = true
        scope.launch { FlightStore.changes.drop(1).collect { poke(app) } }
        // The limits history: every change of the limits in force, so the game can freeze them 72 h before take-off.
        scope.launch {
            Settings.state.map { PersonalLimits.of(it) }.distinctUntilChanged().collect { l ->
                runCatching { LimitsHistoryStore.record(app, l) }
            }
        }
        scope.launch {
            if (runCatching { RulesStore.refresh(app) }.getOrDefault(false)) poke(app)
        }
        poke(app)
    }

    /** Asks for a run in about 2 s; a later call within that time replaces it. Nothing happens while in the air. */
    fun poke(context: Context) {
        if (inAir()) return
        val app = context.applicationContext
        pending?.cancel()
        pending = scope.launch {
            delay(DEBOUNCE_MS)
            runNow(app)
        }
    }

    /** One run, now (on IO), unless in the air. */
    suspend fun runNow(context: Context) = mutex.withLock {
        if (inAir()) return@withLock
        runCatching { run(context.applicationContext) }
    }

    private fun run(context: Context) {
        val now = System.currentTimeMillis()
        val state0 = GameStore.update(context) { if (it.gameStartMs == null) it.copy(gameStartMs = now) else it }
        val root = File(context.filesDir, "flights")
        val prefs = Settings.state.value
        val entries = LogbookIndex.load(context)
        val sites = runCatching { SiteStore.load(context)?.sites }.getOrNull().orEmpty()
        val real = entries.filter { !it.sample }
        val stage = Stage.of(prefs.pilotLevel, real.size, real.sumOf { it.airtimeS } / 3600.0)
        val inputs = JudgeSync.Inputs(prefs, entries, sites, LimitsHistoryStore.load(context), stage, JudgeSync.savedForecasts(context))
        JudgeSync.localPass(root, inputs, now)
        if (inAir()) return
        JudgeSync.networkPass(root, inputs, now)
        if (inAir()) return
        _report.value = GameRunner.evaluate(context, root, entries, sites, prefs, stage, state0, now)
    }
}
