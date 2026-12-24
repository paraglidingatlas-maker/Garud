package com.paraglidingatlas.garud.record

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.paraglidingatlas.garud.MainActivity
import com.paraglidingatlas.garud.R
import com.paraglidingatlas.garud.data.FlightJournal
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps GPS and the barometer running with the screen off for the length of a flight.
 */
class RecordingService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var journal: FlightJournal? = null
    private val baroFilter = VarioFilter()
    private var rateWatch: Job? = null // Wave 3, S3

    // Wave 5, R3: every method written out, as Android before 10 calls the status ones and has no defaults for them.
    private val locationListener = object : LocationListener {
        override fun onLocationChanged(loc: Location) {
            FlightRecorder.onLocation(
                tMs = loc.time,
                lat = loc.latitude,
                lon = loc.longitude,
                gpsAltOrNull = if (loc.hasAltitude()) loc.altitude else null,
                speed = if (loc.hasSpeed()) loc.speed else 0f
            )
        }
        override fun onProviderEnabled(provider: String) { checkNow() }
        override fun onProviderDisabled(provider: String) { checkNow() }
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
    }

    // Wave 5, R3 and R4
    private val main = android.os.Handler(Looper.getMainLooper())
    /** True while a journal is being read back to resume it; a new start waits. */
    private var resuming = false
    /** When "Land and save" was first tapped (elapsed realtime), 0 when not. */
    private var landTapAt = 0L
    private var shownNote: String? = null
    private val ticker = object : Runnable {
        override fun run() {
            checkNow()
            main.postDelayed(this, TICK_MS)
        }
    }

    private val pressureListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val alt = SensorManager.getAltitude(
                SensorManager.PRESSURE_STANDARD_ATMOSPHERE, e.values[0]
            ).toDouble()
            val v = baroFilter.update(alt, e.timestamp / 1e9)
            FlightRecorder.onBaro(baroFilter.altitude, v)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    /**
     * Accelerometer at the normal (slow) rate: enough for one peak a second, light on the battery. With crash
     * detection on (Wave 3, S3) it runs at the game rate, about 50 a second, so a short impact is not missed.
     */
    private val accelListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            FlightRecorder.onAccel(e.values[0], e.values[1], e.values[2])
            CrashWatch.onAccel(e.values[0], e.values[1], e.values[2], System.currentTimeMillis()) // Wave 3, S3
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        com.paraglidingatlas.garud.data.Reports.install(this, { FlightRecorder.state.value.recording }) // Wave 5, R8: once per process
        when (intent?.action) {
            null -> resume(explicit = false) // Wave 5, R3: Android restarted the service after stopping it
            ACTION_STOP -> finish()
            ACTION_LAND -> landTap() // Wave 5: "Land and save" in the notification
            ACTION_DISARM -> disarm(null) // Wave 5, R4
            ACTION_RESUME -> resume(explicit = true) // Wave 5, R3
            ACTION_ARM -> begin(armed = true) // Wave 5, R4
            else -> begin(armed = false)
        }
        // Wave 5, R3: a real recording is restarted by Android if it stops the service; nothing else is.
        val st = FlightRecorder.state.value
        // A tap in an old notification (or a disarm) with nothing running: the service does not stay on.
        if (!st.recording && !saving && !resuming && intent?.action != ACTION_STOP) stopSelf()
        return if ((st.recording && !st.demo && !saving) || resuming) START_STICKY else START_NOT_STICKY
    }

    private fun channel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Flight recording", NotificationManager.IMPORTANCE_LOW)
        )
    }

    /** Wave 5, R3: the notification for the current state: armed, recording, a problem, or a pending "Land and save". */
    private fun notification(armed: Boolean = FlightRecorder.state.value.armed, text: String? = null): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val st = FlightRecorder.state.value
        val landPending = landTapAt != 0L && android.os.SystemClock.elapsedRealtime() - landTapAt <= LAND_AGAIN_MS
        val line = text ?: when {
            landPending -> "Tap Land and save again within 5 s to save"
            st.problem != null -> st.problem
            armed -> "Disarm here or in the app."
            else -> "Open the app to stop and save."
        }
        val (label, action) = if (armed) "Disarm" to ACTION_DISARM else "Land and save" to ACTION_LAND
        val pi = PendingIntent.getService(
            this, if (armed) 2 else 1, Intent(this, RecordingService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL)
            .setContentTitle(if (armed) "Garud is armed: recording starts at take-off" else "Garud is recording your flight")
            .setContentText(line)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_launcher_monochrome), label, pi
            ).build())
            .build()
    }

    /** Shows the notification again when what it says has changed. */
    private fun refreshNotification(force: Boolean = false) {
        val st = FlightRecorder.state.value
        if (!st.recording || saving) return
        val key = "${st.armed}|${st.problem}|${landTapAt}"
        if (!force && key == shownNote) return
        shownNote = key
        try { getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification()) } catch (_: Exception) {}
    }

    /** Wave 5, R3: problems, the armed time-out and the journal's freshness, every few seconds. */
    private fun checkNow() {
        val gpsOn = try { getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER) } catch (_: Exception) { true }
        FlightRecorder.tick(System.currentTimeMillis(), gpsOn)
        refreshNotification()
    }

    /** Wave 5, R3: null when the service is now in the foreground, else why not, in a few words. */
    private fun goForeground(n: Notification): String? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, n)
        }
        null
    } catch (e: Exception) {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is android.app.ForegroundServiceStartNotAllowedException ->
                "Android did not allow it while Garud was in the background"
            e is SecurityException -> "location is not allowed for Garud"
            else -> e.message ?: e.javaClass.simpleName
        }
    }

    /** Wave 5, R4: the recording proper began (take-off or "Start now"): sound and voice start, then hear the take-off. */
    private fun onArmSignal(sig: ArmSignal) {
        main.post {
            when (sig) {
                is ArmSignal.Began -> {
                    VarioSound.start()
                    Speech.start(this)
                    sig.takeOff?.let { e -> main.postDelayed({ FlightRecorder.announce(e) }, ANNOUNCE_AFTER_MS) }
                    refreshNotification(force = true)
                }
                ArmSignal.AutoStop -> finish()
                ArmSignal.TimedOut -> disarm("Armed for 4 h without take-off: stopped")
            }
        }
    }

    @SuppressLint("MissingPermission", "WakelockTimeout")
    private fun begin(armed: Boolean) {
        if (FlightRecorder.state.value.recording || saving || resuming) return

        channel()
        // Wave 5, R3: a refused start is said on the home screen.
        goForeground(notification(armed = armed))?.let { why ->
            _startProblem.value = "Could not start recording: $why"
            stopSelf()
            return
        }
        _startProblem.value = null

        val sm = getSystemService(SensorManager::class.java)
        val pressure = sm.getDefaultSensor(Sensor.TYPE_PRESSURE)
        baroFilter.reset()
        val journal = try { FlightJournal.open(this) } catch (e: Exception) { null }
        this.journal = journal
        FlightRecorder.onArm = ::onArmSignal // Wave 5, R4
        FlightRecorder.start(hasBarometer = pressure != null, journal = journal, armed = armed,
            autoStop = armed && Settings.state.value.autoStop)
        // Wave 5, R4: while armed, sound, voice and the in-flight helpers they start (reminders, airspace, live
        // tracking, crash watch, tour, task, XC score) wait for the take-off.
        if (!armed) {
            VarioSound.start()
            Speech.start(this)
        }
        if (!startSensors(sm, pressure)) return
        landTapAt = 0L
        main.removeCallbacks(ticker); main.postDelayed(ticker, TICK_MS)
    }

    /** Registers the barometer, accelerometer and GPS; false (and finished) when GPS would not start. */
    @SuppressLint("MissingPermission", "WakelockTimeout")
    private fun startSensors(sm: SensorManager, pressure: Sensor?): Boolean {
        if (pressure != null) {
            sm.registerListener(pressureListener, pressure, SensorManager.SENSOR_DELAY_GAME)
        }
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sm.registerListener(accelListener, it, CrashWatch.accelRate()) // Wave 3, S3: faster (game rate) only with crash detection on
            // Wave 3, S3: crash detection switched on or off mid-flight: listen again at the matching rate.
            rateWatch?.cancel()
            rateWatch = CoroutineScope(Dispatchers.Main).launch {
                Settings.state.map { p -> p.crashOn }.distinctUntilChanged().drop(1).collect { on ->
                    try {
                        sm.unregisterListener(accelListener)
                        sm.registerListener(accelListener, it, CrashWatch.accelRate(on))
                    } catch (_: Exception) {}
                }
            }
        }

        val lm = getSystemService(LocationManager::class.java)
        try {
            lm.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener, Looper.getMainLooper()
            )
        } catch (e: Exception) {
            finish()
            return false
        }

        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "garud:recording").also { it.acquire() }
        return true
    }

    /**
     * Wave 5, R3: carries on a recording Android stopped, in the same journal, if it is fresh. [explicit]: asked by
     * the app on opening; if that fails the flight is recovered into the logbook at once. When Android restarted the
     * service by itself and it fails, the journal stays for the app.
     */
    private fun resume(explicit: Boolean) {
        if (FlightRecorder.state.value.recording || saving || resuming) return
        channel()
        goForeground(notification(armed = false, text = "Picking the recording back up"))?.let { why ->
            if (explicit) { _startProblem.value = "Could not start recording: $why"; recoverNow() }
            stopSelf()
            return
        }
        resuming = true
        val app = applicationContext
        Thread({
            val r = try { FlightJournal.claimForResume(app, System.currentTimeMillis()) } catch (e: Exception) { null }
            main.post {
                resuming = false
                if (r == null) {
                    if (explicit) recoverNow()
                    if (!FlightRecorder.state.value.recording) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
                    return@post
                }
                startResumed(r)
            }
        }, "garud-resume").start()
    }

    private fun startResumed(r: FlightJournal.Companion.Resumed) {
        // A simulated flight started meanwhile: leave the journal for recovery at the next open.
        if (FlightRecorder.state.value.recording) { r.journal.close(); return }
        _startProblem.value = null
        val sm = getSystemService(SensorManager::class.java)
        val pressure = sm.getDefaultSensor(Sensor.TYPE_PRESSURE)
        baroFilter.reset()
        journal = r.journal
        FlightRecorder.onArm = ::onArmSignal
        val armed = FlightRecorder.resume(r.contents, r.active, pressure != null, r.journal)
        if (!armed) {
            VarioSound.start()
            Speech.start(this)
        }
        FlightRecorder.resumed.value = true
        if (!startSensors(sm, pressure)) return
        landTapAt = 0L
        main.removeCallbacks(ticker); main.postDelayed(ticker, TICK_MS)
        refreshNotification(force = true)
    }

    /** Saves a left-over journal to the logbook now, off the main thread; the debrief opens. */
    private fun recoverNow() {
        val app = applicationContext
        Thread({
            try { FlightJournal.recover(app, keepLive = false)?.let { FlightRecorder.lastSavedId.value = it } } catch (_: Exception) {}
        }, "garud-recover").start()
    }

    /** "Land and save" in the notification: a first tap asks again, a second within 5 s finishes. */
    private fun landTap() {
        val st = FlightRecorder.state.value
        if (!st.recording || st.armed || saving) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (landTapAt != 0L && now - landTapAt <= LAND_AGAIN_MS) {
            landTapAt = 0L
            finish()
            return
        }
        landTapAt = now
        refreshNotification(force = true)
        main.postDelayed({ refreshNotification(force = true) }, LAND_AGAIN_MS + 100)
    }

    /**
     * Wave 5, R4: stops an armed recording that has not taken off; nothing is saved. A flight that has taken off is
     * never thrown away here. [note]: a notification left to say why.
     */
    private fun disarm(note: String?) {
        if (saving) return
        val st = FlightRecorder.state.value
        if (!st.recording || !st.armed) return
        release()
        FlightRecorder.stop()
        val j = journal
        journal = null
        try { j?.discard() } catch (_: Exception) {}
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (note != null) {
            val n = Notification.Builder(this, CHANNEL)
                .setContentTitle(note)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
                .build()
            try { getSystemService(NotificationManager::class.java).notify(NOTE_ID, n) } catch (_: Exception) {}
        }
        stopSelf()
    }

    /** True from landing until the flight is on disk; a new start waits for it. */
    @Volatile private var saving = false

    private fun finish() {
        if (saving) return
        if (FlightRecorder.state.value.armed) { disarm(null); return } // Wave 5, R4: never took off, nothing to save
        release()
        val rec = FlightRecorder.stop()
        val task = com.paraglidingatlas.garud.data.TaskStore.takeForFlight() // Wave 4, I4-task: this recording's task only
        val journal = this.journal
        this.journal = null
        saving = true
        // Writing the files can take a moment on a long flight: off the main thread, and the
        // debrief opens only once the flight is saved.
        val app = applicationContext
        Thread({
            var ok = true
            // Wave 5, R3: no longer a recording in progress: if the app is stopped while saving, it is recovered, not resumed.
            try { journal?.endActive() } catch (_: Exception) {}
            if (rec.samples.size >= MIN_SAMPLES) {
                try {
                    FlightRecorder.lastSavedId.value = FlightStore.save(app, rec.samples, rec.rr, extras = rec.extras, task = task)
                } catch (e: Exception) {
                    ok = false
                }
            }
            // Saved properly (or too short to keep): the safety copy is no longer needed.
            // If saving failed, it stays and is recovered at the next start.
            if (ok) journal?.discard() else journal?.close()
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                saving = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }, "garud-save").start()
    }

    private fun release() {
        main.removeCallbacksAndMessages(null) // Wave 5, R3: the ticker and any pending notification change
        rateWatch?.cancel(); rateWatch = null // Wave 3, S3
        VarioSound.stop()
        Speech.stop()
        try {
            getSystemService(LocationManager::class.java).removeUpdates(locationListener)
        } catch (_: Exception) {
        }
        try {
            getSystemService(SensorManager::class.java).apply {
                unregisterListener(pressureListener)
                unregisterListener(accelListener)
            }
        } catch (_: Exception) {
        }
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "recording"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "com.paraglidingatlas.garud.STOP"
        // Wave 5, R3 and R4
        private const val ACTION_LAND = "com.paraglidingatlas.garud.LAND"
        private const val ACTION_DISARM = "com.paraglidingatlas.garud.DISARM"
        private const val ACTION_ARM = "com.paraglidingatlas.garud.ARM"
        private const val ACTION_RESUME = "com.paraglidingatlas.garud.RESUME"
        private const val NOTE_ID = 2
        private const val TICK_MS = 5_000L
        private const val LAND_AGAIN_MS = 5_000L
        /** The voice and helpers start listening first, then hear the armed flight's take-off. */
        private const val ANNOUNCE_AFTER_MS = 1_000L

        private val _startProblem = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
        /** Wave 5, R3: why the last start was refused ("Could not start recording: …"), for the home screen; null when fine. */
        val startProblem: kotlinx.coroutines.flow.StateFlow<String?> = _startProblem
        fun clearStartProblem() { _startProblem.value = null }

        /** Wave 5, R4: starts armed: recording begins at take-off. */
        fun arm(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, RecordingService::class.java).setAction(ACTION_ARM))
        }

        /** Wave 5, R4: stops an armed recording that has not taken off. */
        fun disarm(context: Context) {
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_DISARM))
        }

        /** Wave 5, R3: picks a fresh journal back up (the app opened after Android stopped the recording). */
        fun resume(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, RecordingService::class.java).setAction(ACTION_RESUME))
        }

        /** Fewer fixes than this is treated as an accidental start and thrown away. */
        const val MIN_SAMPLES = 10

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, RecordingService::class.java))
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, RecordingService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}
