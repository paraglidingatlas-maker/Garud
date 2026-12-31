package com.paraglidingatlas.garud.record

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.paraglidingatlas.garud.MainActivity
import com.paraglidingatlas.garud.R
import com.paraglidingatlas.garud.data.AlertKind
import com.paraglidingatlas.garud.data.AlertStatus
import com.paraglidingatlas.garud.data.OpenAlerts
import com.paraglidingatlas.garud.data.LiveIdentity
import com.paraglidingatlas.garud.data.CancelOutcome
import com.paraglidingatlas.garud.data.CrashCountdown
import com.paraglidingatlas.garud.data.CrashDetector
import com.paraglidingatlas.garud.data.CrashPhase
import com.paraglidingatlas.garud.data.CrashSignal
import com.paraglidingatlas.garud.data.CrashState
import com.paraglidingatlas.garud.data.Live
import com.paraglidingatlas.garud.data.LiveApi
import com.paraglidingatlas.garud.data.Settings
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
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 3, S3 (beta): crash detection during a recording. Started and stopped by [Speech] with the recording, next
 * to [SafetyFeed]. Feeds [CrashDetector] with the raw accelerometer ([onAccel], from [RecordingService]) and the
 * recorder's fixes; on a signal runs [CrashCountdown]: siren and vibration ([CrashAlarm]), a spoken warning, a
 * high-priority notification with "I'm OK", and [state] for the crash screen, which the app shows over everything.
 * When the countdown runs out the alert goes to the live service (if it is set up), the SOS text is made ready on
 * the crash screen, and a locator beep sounds every 10 s until "I'm OK".
 *
 * Off unless switched on in settings. Never in a simulated flight, except through [simulate]. Everything is
 * caught: crash detection must never stop or slow the recording. [stop] ends the watching, not a countdown or an
 * alert already running: those end only with "I'm OK".
 */
@SuppressLint("StaticFieldLeak") // holds only the application context
object CrashWatch {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var app: Context? = null
    private var job: Job? = null
    private var timer: Job? = null
    private var simJob: Job? = null

    private val detector = CrashDetector()
    @Volatile private var watching = false

    /** Set by "Simulate a crash": the next simulated flight crashes about [SIM_AFTER_MS] after it starts. */
    @Volatile var simulatePending = false
        private set

    private val countdown = CrashCountdown({ Live.api }) { api, test ->
        val ctx = app ?: return@CrashCountdown null
        CrashIdentity.ensureRegistered(ctx, api, test)
    }

    private val _state = MutableStateFlow(CrashState())
    /** What the crash screen shows; phase IDLE when there is nothing to show. */
    val state: StateFlow<CrashState> = _state

    init {
        countdown.onChange = { st ->
            _state.value = st
            persist(st)
        }
    }

    /** Keeps [OpenAlerts] in step, so an alert left open is closed later even if the app is closed meanwhile. */
    private fun persist(st: CrashState) {
        val ctx = app ?: return
        try {
            if (st.cancelDone) OpenAlerts.clear(ctx, if (st.cancelDoneAll) null else AlertKind.CRASH)
            if (st.mayBeOpen) OpenAlerts.mark(ctx, AlertKind.CRASH, st.alertId ?: OpenAlerts.UNKNOWN)
        } catch (_: Exception) {}
    }

    /**
     * The accelerometer rate the recording service asks for: the game rate (about 50 a second) while crash
     * detection is on, so a short impact peak is not missed; the normal (slow) rate otherwise.
     */
    fun accelRate(crashOn: Boolean = Settings.state.value.crashOn): Int =
        if (crashOn) SensorManager.SENSOR_DELAY_GAME else SensorManager.SENSOR_DELAY_NORMAL

    @Synchronized
    fun start(context: Context) {
        app = context.applicationContext
        job?.cancel()
        synchronized(detector) { detector.reset() }
        watching = true
        val demo = FlightRecorder.state.value.demo
        // Review fix 1: an alert left open from before (this phone is flying again, so the pilot is fine) is
        // closed quietly, retried while offline. Not while a countdown or an alert of this session is on.
        val ctx = app!!
        scope.launch {
            try {
                CrashAlarm.restoreSavedVolume(ctx)
                val st = countdown.state
                if (st.phase == CrashPhase.IDLE && !countdown.pending() && OpenAlerts.isOpen(ctx)) OpenAlerts.cancelAll(ctx, Live.api)
            } catch (_: Exception) {}
        }
        job = scope.launch {
            FlightRecorder.state.filter { it.recording && it.hasFix }.distinctUntilChangedBy { it.samples }.collect { s ->
                try {
                    val p = Settings.state.value
                    if (!p.crashOn || s.demo || simJob?.isActive == true) return@collect
                    val sig = synchronized(detector) {
                        detector.thresholdG = p.crashG
                        detector.onFix(System.currentTimeMillis(), s.speedMs.toDouble(), s.vario.toDouble(), s.phase, s.lat, s.lon, s.altM)
                    }
                    if (sig != null) onSignal(sig, test = false)
                } catch (_: Exception) {
                    // Never let crash detection stop the recording.
                }
            }
        }
        if (demo && simulatePending) {
            simulatePending = false
            simJob = scope.launch {
                try {
                    delay(SIM_AFTER_MS)
                    runSimulation()
                } catch (_: Exception) {}
            }
        }
    }

    @Synchronized
    fun stop() {
        watching = false
        job?.cancel(); job = null
        simJob?.cancel(); simJob = null
        simulatePending = false
        synchronized(detector) { detector.reset() }
    }

    /** One raw accelerometer reading from the recording service (m/s², gravity included); [tMs] on the phone's clock. */
    fun onAccel(x: Float, y: Float, z: Float, tMs: Long) {
        if (!watching) return
        try {
            val p = Settings.state.value
            if (!p.crashOn || FlightRecorder.state.value.demo) return
            val sig = synchronized(detector) {
                detector.thresholdG = p.crashG
                detector.onAccel(tMs, x, y, z)
            } ?: return
            scope.launch { onSignal(sig, test = false) }
        } catch (_: Exception) {}
    }

    /**
     * "Simulate a crash" in settings: starts a simulated flight that crashes about half a minute in, so the
     * whole chain can be seen (alert sent as TEST, SOS text starting "TEST ONLY"). Needs crash detection on and no
     * recording running. False when it cannot.
     */
    fun simulate(context: Context): Boolean {
        if (!Settings.state.value.crashOn || FlightRecorder.state.value.recording || _state.value.phase != CrashPhase.IDLE) return false
        simulatePending = true
        DemoFlight.start(context)
        return true
    }

    /** An impact and stillness played through a detector of its own, at ten times speed. */
    private suspend fun runSimulation() {
        val s = FlightRecorder.state.value
        if (!s.recording || !s.demo) return
        val d = CrashDetector(Settings.state.value.crashG.coerceAtMost(6.0))
        d.arm()
        val inputs = CrashDetector.simulatedCrash(System.currentTimeMillis(), s.lat, s.lon, s.altM)
        var sig: CrashSignal? = null
        var last = inputs.first().t
        for (i in inputs) {
            if (i.t - last >= 1000) { delay((i.t - last) / 10); last = i.t }
            val r = when (i) {
                is CrashDetector.Input.Accel -> d.onAccelG(i.t, i.g)
                is CrashDetector.Input.Fix -> d.onFix(i.t, i.speed, i.vario, i.phase, i.lat, i.lon, i.alt)
            }
            if (r != null) { sig = r; break }
        }
        if (sig != null && FlightRecorder.state.value.recording) onSignal(sig, test = true)
    }

    private fun onSignal(sig: CrashSignal, test: Boolean) {
        val ctx = app ?: return
        val p = Settings.state.value
        if (!countdown.start(sig, System.currentTimeMillis(), p.crashCountdownS, test)) return
        // Review fix: kept with the flight as a one-line marker, so the game holds the flight. Nothing else changes.
        if (!test) FlightRecorder.mark(com.paraglidingatlas.garud.data.FlightEvent.Marker(System.currentTimeMillis(), com.paraglidingatlas.garud.data.FlightEvent.CRASH_ALARM))
        OpenAlerts.stopCancelling() // a quiet clean-up of an older alert must not close this new one
        try {
            val n = p.crashCountdownS.coerceIn(CrashCountdown.MIN_COUNTDOWN_S, CrashCountdown.MAX_COUNTDOWN_S)
            val within = when (n) { 60 -> tr("one minute"); 120 -> tr("two minutes"); else -> "$n seconds" }
            Speech.say(tr("Crash detected. Cancel within {0}", within), SpeechPriority.ALERT, Speech.SAFETY_KEY + "crash")
            CrashAlarm.start(ctx)
            notify(ctx)
        } catch (_: Exception) {}
        runTimer(ctx)
    }

    /** Once a second while a countdown or alert is on: expiry, retries, the locator beep. */
    @Synchronized
    private fun runTimer(ctx: Context) {
        if (timer?.isActive == true) return
        timer = scope.launch {
            var beepAt = 0L
            while (isActive) {
                try {
                    val now = System.currentTimeMillis()
                    if (countdown.tick(now)) {
                        CrashAlarm.stop(ctx)
                        beepAt = now
                        notify(ctx)
                    }
                    val st = countdown.state
                    if (st.phase == CrashPhase.ALERTED && now >= beepAt) {
                        CrashAlarm.locatorBeep(ctx)
                        beepAt = now + LOCATOR_EVERY_MS
                    }
                    if (countdown.due(now)) {
                        val before = countdown.state.alert
                        countdown.step(now)
                        if (before != countdown.state.alert) notify(ctx)
                    }
                    if (st.phase == CrashPhase.IDLE && !countdown.pending()) break
                } catch (_: Exception) {}
                delay(1000)
            }
            timer = null
        }
    }

    /** "I'm OK", from the crash screen or the notification. */
    fun imOk(context: Context) {
        val ctx = context.applicationContext
        app = app ?: ctx
        val outcome = countdown.cancel(System.currentTimeMillis())
        if (outcome == CancelOutcome.NOTHING) {
            // Nothing running here (e.g. the app was closed since): close whatever this phone left open.
            if (OpenAlerts.isOpen(ctx)) OpenAlerts.cancelAll(ctx, Live.api)
            return
        }
        CrashAlarm.stop(ctx)
        try { ctx.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID) } catch (_: Exception) {}
        synchronized(detector) { detector.rearm() }
        val text = when (outcome) {
            CancelOutcome.ALERT_CANCELLING -> tr("Alert cancelled")
            else -> tr("Crash alarm stopped")
        }
        Speech.say(text, SpeechPriority.ALERT, Speech.SAFETY_KEY + "crash")
        Handler(Looper.getMainLooper()).post { try { Toast.makeText(ctx, text, Toast.LENGTH_LONG).show() } catch (_: Exception) {} }
        if (countdown.pending()) runTimer(ctx)
    }

    private fun notify(ctx: Context) {
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Crash alarm"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("Crash detection (beta): the countdown and the alert")
                setSound(null, null) // the siren plays on its own, on the alarm stream
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            })
            val st = countdown.state
            val open = PendingIntent.getActivity(ctx, 2, Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val ok = PendingIntent.getBroadcast(ctx, 3, Intent(ctx, CrashOkReceiver::class.java).setAction(ACTION_OK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val b = Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open)
                .addAction(Notification.Action.Builder(null, tr("I'm OK"), ok).build())
            if (st.phase == CrashPhase.COUNTDOWN) {
                b.setContentTitle(if (st.test) tr("TEST: crash detected") else tr("Crash detected"))
                    .setContentText(tr("Alert at zero unless you tap I'm OK"))
                    .setWhen(st.endMs).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
            } else {
                b.setContentTitle(if (st.test) tr("TEST: crash alert") else tr("Crash alert"))
                    .setContentText(alertLine(st))
            }
            nm.notify(NOTIFICATION_ID, b.build())
        } catch (_: Exception) {
            // No notification permission: the screen and the siren still work.
        }
    }

    /** One line on where the online alert stands, for the notification and the crash screen. */
    fun alertLine(st: CrashState): String = when (st.alert) {
        AlertStatus.NONE -> ""
        AlertStatus.NOT_SET_UP -> tr("{0}: no alert was sent online.", Live.NOT_SET_UP_TEXT)
        AlertStatus.SENDING -> if (st.tries == 0) tr("Sending the alert to your live link…")
            else if (st.offline) tr("No signal. Trying to send the alert every 30 seconds.")
            else tr("The live service refused the alert. Trying again.")
        AlertStatus.SENT -> if (st.test) tr("TEST alert sent to your live link.") else tr("Alert sent to your live link.")
        AlertStatus.GAVE_UP -> tr("Could not send the alert online.")
    }

    private const val CHANNEL = "crash"
    private const val NOTIFICATION_ID = 31
    const val ACTION_OK = "com.paraglidingatlas.garud.CRASH_OK"
    private const val LOCATOR_EVERY_MS = 10_000L
    private const val SIM_AFTER_MS = 30_000L
}

/** Wave 3, S3: the notification's "I'm OK" button, so the alarm can be stopped from the lock screen. */
class CrashOkReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == CrashWatch.ACTION_OK) CrashWatch.imOk(context)
    }
}

/** The phone's live track for a crash alert: the same identity as live tracking (S2), registered quietly (no link shared). */
internal object CrashIdentity {
    /** Null when registering failed, so the caller tries again later. */
    suspend fun ensureRegistered(context: Context, api: LiveApi, test: Boolean): Pair<String, String>? {
        val name = LiveFeedLogic.trackName(Settings.state.value.pilotName, test)
        if (!LiveIdentity.ensureRegistered(context, api, name).ok) return null
        return LiveIdentity.get(context).let { it.id to it.token }
    }
}
