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

    private val locationListener = LocationListener { loc: Location ->
        FlightRecorder.onLocation(
            tMs = loc.time,
            lat = loc.latitude,
            lon = loc.longitude,
            gpsAltOrNull = if (loc.hasAltitude()) loc.altitude else null,
            speed = if (loc.hasSpeed()) loc.speed else 0f
        )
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
            ACTION_STOP -> finish()
            else -> begin()
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission", "WakelockTimeout")
    private fun begin() {
        if (FlightRecorder.state.value.recording || saving) return

        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Flight recording", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = Notification.Builder(this, CHANNEL)
            .setContentTitle("Garud is recording your flight")
            .setContentText("Open the app to stop and save.")
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setOngoing(true)
            .setContentIntent(open)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            // Location permission missing or the app was not in the foreground.
            stopSelf()
            return
        }

        val sm = getSystemService(SensorManager::class.java)
        val pressure = sm.getDefaultSensor(Sensor.TYPE_PRESSURE)
        baroFilter.reset()
        val journal = try { FlightJournal.open(this) } catch (e: Exception) { null }
        this.journal = journal
        FlightRecorder.start(hasBarometer = pressure != null, journal = journal)
        VarioSound.start()
        Speech.start(this)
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
            return
        }

        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "garud:recording").also { it.acquire() }
    }

    /** True from landing until the flight is on disk; a new start waits for it. */
    @Volatile private var saving = false

    private fun finish() {
        if (saving) return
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
