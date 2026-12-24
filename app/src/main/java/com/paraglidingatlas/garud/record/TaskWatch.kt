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

/** What the in-flight Task page shows: where the task stands and the final glide estimate. */
data class TaskLive(val status: TaskStatus, val glide: FinalGlideResult?)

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
            val task = TaskStore.active.value?.takeIf { it.usable }
            TaskStore.beginFlight(task)
            if (task == null) return@launch
            _flying.value = task
            val progress = TaskProgress(task)
            var lastFix = -1
            var saidFinal = false
            FlightRecorder.state.collect { st ->
                if (!st.recording || !st.hasFix || st.samples == lastFix) return@collect
                lastFix = st.samples
                try {
                    val t = st.fixMs.takeIf { it > 0 } ?: System.currentTimeMillis()
                    val events = progress.add(t, st.lat, st.lon)
                    val status = progress.status(t, st.lat, st.lon)
                    val glide = glideFor(task, status, st)
                    for (e in events) tell(ctx, task, e)
                    val started = task.sssIndex == null || status.startMs != null
                    if (!saidFinal && started && !status.madeGoal && (glide?.arrivalM ?: -1.0) >= 0) {
                        saidFinal = true
                        Speech.say("Final glide", SpeechPriority.EVENT, "task.final")
                    }
                    _state.value = TaskLive(status, glide)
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

    private fun glideFor(task: FlightTask, s: TaskStatus, st: LiveState): FinalGlideResult? {
        if (s.next == null) return null
        val p = Settings.state.value
        val mc = StfMaths.mcFor(p.mcSetting, st.lastThermalClimb)
        return FinalGlide.compute(st.lat, st.lon, st.altM, s.route.drop(1), task.points.last().place.alt,
            p.finalGlideMarginM, p.polar(), mc, st.wind)
    }

    private fun tell(ctx: Context, task: FlightTask, e: TaskEvent) {
        when (e) {
            is TaskEvent.StartOpen -> Speech.say("Start open", SpeechPriority.EVENT, "task.open")
            is TaskEvent.InStartCylinder -> Speech.say("Start: you are in the cylinder", SpeechPriority.EVENT, "task.incyl")
            is TaskEvent.Tagged -> {
                vibrate(ctx)
                val line = when (e.kind) {
                    TpKind.TAKEOFF -> return
                    TpKind.SSS -> "Start"
                    TpKind.GOAL -> "Goal"
                    TpKind.ESS -> "End of speed section"
                    TpKind.TURN -> "Turnpoint ${task.number(e.index)} reached"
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
