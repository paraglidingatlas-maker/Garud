package com.paraglidingatlas.garud.record

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.paraglidingatlas.garud.data.FinalGlide
import com.paraglidingatlas.garud.data.FinalGlideResult
import com.paraglidingatlas.garud.data.FlightTask
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.StfMaths
import com.paraglidingatlas.garud.data.TaskEvent
import com.paraglidingatlas.garud.data.TaskProgress
import com.paraglidingatlas.garud.data.TaskStatus
import com.paraglidingatlas.garud.data.TaskStore
import com.paraglidingatlas.garud.data.TpKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import com.paraglidingatlas.garud.l10n.tr

/** What the in-flight Task page shows: where the task stands and the final glide estimate. */
data class TaskLive(
    val status: TaskStatus, val glide: FinalGlideResult?,
    /** False until the recorder has a wind estimate: the glide then assumes still air. */
    val hasWind: Boolean = true,
    /** False when the goal came without a height: no final glide is worked out. */
    val goalHeightKnown: Boolean = true,
    /** Build 2: metres of the optimised route still to fly when the start was taken, for the task speed; null before. */
    val startLeftM: Double? = null,
    /** The start gates and the deadline as clock times of this flight, epoch ms. */
    val gatesMs: List<Long> = emptyList(), val deadlineMs: Long? = null
)

/**
 * Wave 4, I4-task: the task in the air. Started and stopped by [Speech] with a recording. Takes the active task
 * when the recording starts, runs [TaskProgress] on each fix on its own coroutine (never on the recorder's
 * thread), publishes [state] for the Task page and says short facts: "Start open", "Start: you are in the
 * cylinder", "Turnpoint 2 reached", "Final glide" (once, when the estimate first arrives with the margin in
 * hand), "Goal". Vibrates once when a point is reached. Nothing else (rule 5).
 */
@SuppressLint("StaticFieldLeak") // holds only the application context
object TaskWatch {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    private val _state = MutableStateFlow<TaskLive?>(null)
    /** Null when no task is being flown. */
    val state: StateFlow<TaskLive?> = _state

    private val _flying = MutableStateFlow<FlightTask?>(null)
    /** The task of this recording from its start, before the first fix; null without one. */
    val flying: StateFlow<FlightTask?> = _flying

    @Synchronized
    fun start(context: Context) {
        job?.cancel()
        val ctx = context.applicationContext
        _state.value = null
        _flying.value = null
        job = scope.launch {
            TaskStore.ensureLoaded(ctx)
            // Build 2: a simulated flight with no task of the pilot's own flies the sample task, so every task page
            // and box has something to show. It is saved with the sample flight like any task.
            val task = TaskStore.active.value?.takeIf { it.usable }
                ?: if (FlightRecorder.state.value.demo) com.paraglidingatlas.garud.data.DemoTask.task(System.currentTimeMillis()) else null
            TaskStore.beginFlight(task)
            if (task == null) return@launch
            _flying.value = task
            val progress = TaskProgress(task)
            var lastFix = -1
            var saidFinal = false
            var startLeft: Double? = null
            FlightRecorder.state.collect { st ->
                if (!st.recording || !st.hasFix || st.samples == lastFix) return@collect
                lastFix = st.samples
                try {
                    val t = st.fixMs.takeIf { it > 0 } ?: System.currentTimeMillis()
                    val events = progress.add(t, st.lat, st.lon)
                    val status = progress.status(t, st.lat, st.lon)
                    val glide = glideFor(ctx, task, status, st)
                    for (e in events) tell(ctx, task, e)
                    val started = task.sssIndex == null || status.startMs != null
                    // Spoken only with a wind estimate: a still-air glide can be far out into a headwind.
                    if (!saidFinal && started && !status.madeGoal && st.wind != null && (glide?.arrivalM ?: -1.0) >= 0) {
                        saidFinal = true
                        Speech.say(tr("Final glide"), SpeechPriority.EVENT, "task.final")
                    }
                    if (status.startMs == null) startLeft = null else if (startLeft == null) startLeft = status.leftM
                    _state.value = TaskLive(status, glide, hasWind = st.wind != null,
                        goalHeightKnown = task.points.last().place.alt.isFinite(), startLeftM = startLeft,
                        gatesMs = progress.gatesMs, deadlineMs = progress.deadlineMs)
                } catch (_: Exception) {
                    // Never let the task disturb a recording.
                }
            }
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
        _state.value = null
        _flying.value = null
    }

    private fun glideFor(ctx: Context, task: FlightTask, s: TaskStatus, st: LiveState): FinalGlideResult? {
        if (s.next == null) return null
        val goalAlt = task.points.last().place.alt
        if (!goalAlt.isFinite()) return null // goal height unknown: say nothing rather than guess
        val p = Settings.state.value
        val mc = StfMaths.mcFor(p.mcSetting, st.lastThermalClimb)
        // GPS height is above the ellipsoid, the goal's above sea level: the same correction as height above ground.
        val msl = if (st.altMsl) st.altM else st.altM - (geoidOffset(ctx, st.lat, st.lon, st.altM) ?: 0.0) // Wave 6, 6.4
        // An elevated goal: the height the task asks for over the goal point is part of what must be reached.
        return FinalGlide.compute(st.lat, st.lon, msl, s.route.drop(1), goalAlt + task.finishAltM,
            p.finalGlideMarginM, p.polar(), mc, st.wind)
    }

    /** Quarter-degree cache of the geoid, as SafetyFeed keeps: the model barely changes over a quarter degree. */
    private val geoid = HashMap<Long, Double?>()

    /** Ellipsoid minus sea level height, m, from Android's model (Android 14 and later); null on older phones. */
    private fun geoidOffset(ctx: Context, lat: Double, lon: Double, alt: Double): Double? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        val cell = kotlin.math.floor(lat * 4).toLong() * 10_000 + kotlin.math.floor(lon * 4).toLong()
        synchronized(geoid) { if (geoid.containsKey(cell)) return geoid[cell] }
        val off = try {
            val loc = android.location.Location("garud").apply { latitude = lat; longitude = lon; altitude = alt }
            android.location.altitude.AltitudeConverter().addMslAltitudeToLocation(ctx, loc)
            if (loc.hasMslAltitude()) alt - loc.mslAltitudeMeters else null
        } catch (_: Exception) { null }
        synchronized(geoid) { geoid[cell] = off }
        return off
    }

    private fun tell(ctx: Context, task: FlightTask, e: TaskEvent) {
        when (e) {
            is TaskEvent.StartOpen -> Speech.say(tr("Start open"), SpeechPriority.EVENT, "task.open")
            is TaskEvent.InStartCylinder -> Speech.say(tr("Start: you are in the cylinder"), SpeechPriority.EVENT, "task.incyl")
            is TaskEvent.Tagged -> {
                vibrate(ctx)
                val line = when (e.kind) {
                    TpKind.TAKEOFF -> return
                    TpKind.SSS -> tr("Start")
                    TpKind.GOAL -> tr("Goal")
                    TpKind.ESS -> tr("End of speed section")
                    TpKind.TURN -> tr("Turnpoint {0} reached", task.number(e.index))
                }
                Speech.say(line, SpeechPriority.EVENT, "task.tag")
            }
        }
    }

    private fun vibrate(ctx: Context) {
        try {
            val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
                else @Suppress("DEPRECATION") ctx.getSystemService(Vibrator::class.java)
            if (v?.hasVibrator() == true) v.vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
    }
}
