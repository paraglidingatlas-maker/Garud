package com.paraglidingatlas.garud.record

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.content.ContextCompat
import com.paraglidingatlas.garud.MainActivity
import com.paraglidingatlas.garud.R
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.XctPickup
import com.paraglidingatlas.garud.data.XctPulseLog
import com.paraglidingatlas.garud.data.XctStore
import com.paraglidingatlas.garud.l10n.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors

/**
 * Strategy step 1: Garud beside XCTrack. XCTrack flies and records; this small service keeps the chest strap
 * connected, sends the pulse to XCTrack's box, keeps the pulse in a file, and looks into XCTrack's folder once a
 * minute. When the flight's file is there it is brought in with its pulse and a notification offers the debrief.
 * No GPS, no sound, no recording of Garud's own. It stops when the pilot says so, or after [MAX_MS].
 */
class XctLinkService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var startedAt = 0L
    private var shown = ""

    private val tick = object : Runnable {
        override fun run() {
            if (System.currentTimeMillis() - startedAt > MAX_MS) { stopNow(); return }
            refresh()
            if (XctStore.state.value.linked) io.execute { look() }
            main.postDelayed(this, LOOK_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        try { Settings.load(this); XctStore.load(this) } catch (_: Exception) {}
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopNow(); return START_NOT_STICKY }
        channel()
        val n = notification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            else startForeground(NOTE_ID, n)
        } catch (e: Exception) {
            // Without Bluetooth permission Android refuses this kind of service: nothing to keep alive.
            try { startForeground(NOTE_ID, n) } catch (_: Exception) {}
            stopNow()
            return START_NOT_STICKY
        }
        if (!_running.value) {
            startedAt = System.currentTimeMillis()
            XctPulse.log = XctPulseLog.newFile(this, startedAt)
            if (HeartRateMonitor.state.value is StrapState.Off || HeartRateMonitor.state.value is StrapState.Problem) HeartRateMonitor.start(this)
            _running.value = true
            main.postDelayed(tick, LOOK_MS)
        }
        return START_STICKY
    }

    /** One look into XCTrack's folder; a flight brought in is announced once. */
    private fun look() {
        val r = try { XctPickup.check(this, appVersion()) } catch (e: Exception) { null } ?: return
        val got = r.imported.mapNotNull { it.id }
        if (got.isEmpty()) return
        val id = got.last()
        XctPickup.toOpen.value = id
        val open = PendingIntent.getActivity(
            this, 11, Intent(this, MainActivity::class.java).putExtra(EXTRA_FLIGHT, id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(this, CHANNEL_READY)
            .setContentTitle(tr("Your XCTrack flight is in Garud"))
            .setContentText(tr("Tap for the debrief."))
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try { getSystemService(NotificationManager::class.java).notify(READY_ID, n) } catch (_: Exception) {}
    }

    private fun appVersion(): String = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (e: Exception) { "" }

    private fun channel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Flying with XCTrack"), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_READY, tr("XCTrack flight ready"), NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun line(): String {
        val hr = FlightRecorder.state.value.hr
        return when (val s = HeartRateMonitor.state.value) {
            is StrapState.Connected -> if (hr != null) tr("Pulse {0}. Stop here or in the app.", hr) else tr("Strap connected. Stop here or in the app.")
            is StrapState.Problem -> s.message
            else -> tr("Looking for the chest strap…")
        }
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 10, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 12, Intent(this, XctLinkService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL)
            .setContentTitle(tr("Garud is flying beside XCTrack"))
            .setContentText(line().also { shown = it })
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_launcher_monochrome), tr("Stop"), stop
            ).build())
            .build()
    }

    private fun refresh() {
        if (line() == shown) return
        try { getSystemService(NotificationManager::class.java).notify(NOTE_ID, notification()) } catch (_: Exception) {}
    }

    private fun stopNow() {
        main.removeCallbacks(tick)
        if (_running.value) {
            _running.value = false
            XctPulse.log = null
            // The strap is left alone while Garud itself records; otherwise it was only on for this.
            if (!FlightRecorder.state.value.recording) HeartRateMonitor.stop()
            // One last look, so a flight that ended a moment ago is not left for the next time the app opens.
            if (XctStore.state.value.linked) io.execute { look() }
        }
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
        stopSelf()
    }

    override fun onDestroy() {
        main.removeCallbacks(tick)
        if (_running.value) { _running.value = false; XctPulse.log = null }
        io.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "xctrack"
        private const val CHANNEL_READY = "xctrack-ready"
        private const val NOTE_ID = 20
        private const val READY_ID = 21
        private const val ACTION_STOP = "com.paraglidingatlas.garud.XC_STOP"
        const val EXTRA_FLIGHT = "com.paraglidingatlas.garud.FLIGHT"
        private const val LOOK_MS = 60_000L
        /** A session forgotten on the ground ends by itself. */
        private const val MAX_MS = 14L * 3600 * 1000

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, XctLinkService::class.java))
        }

        fun stop(context: Context) {
            if (_running.value) context.startService(Intent(context, XctLinkService::class.java).setAction(ACTION_STOP))
        }
    }
}
