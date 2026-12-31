package com.paraglidingatlas.garud.record

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.paraglidingatlas.garud.MainActivity
import com.paraglidingatlas.garud.R
import com.paraglidingatlas.garud.data.AlertKind
import com.paraglidingatlas.garud.data.Live
import com.paraglidingatlas.garud.data.LiveResult
import com.paraglidingatlas.garud.data.Tour
import com.paraglidingatlas.garud.data.TourAlertTracker
import com.paraglidingatlas.garud.data.TourRole
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 3, T1 (beta): the guide in the air. Started and stopped by [Speech] with a recording, next to
 * [SafetyFeed]. When this phone is the guide of a group and the live service is set up, it reads the group
 * every 30 s, off the main thread, and on a new crash or SOS alert or a "need pickup" posts a high-priority
 * notification and says it ("Alert: Anna, crash detected"). Safety lines only (rule 5): nothing else is said.
 * Without signal it simply tries again at the next poll.
 */
@SuppressLint("StaticFieldLeak") // holds only the application context
object TourWatch {
    const val POLL_MS = 30_000L
    private const val CHANNEL = "tour_alerts"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var app: Context? = null

    @Synchronized
    fun start(context: Context) {
        job?.cancel()
        val ctx = context.applicationContext
        app = ctx
        job = scope.launch {
            Tour.ensureLoaded(ctx)
            try { Tour.onRecordingStart(ctx) } catch (_: Exception) {} // last landing's "Landed OK" no longer holds
            val tracker = TourAlertTracker()
            while (isActive) {
                val s = Tour.state.value
                val api = Live.api
                if (s.role == TourRole.GUIDE && s.inGroup && api != null) {
                    try {
                        val r = api.getGroup(s.code, s.guideToken)
                        if (r is LiveResult.Ok) for (line in tracker.update(r.value)) tell(ctx, line)
                    } catch (_: Exception) {
                        // Never let tour mode disturb a recording.
                    }
                }
                delay(POLL_MS)
            }
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
    }

    private fun tell(ctx: Context, line: TourAlertTracker.Line) {
        Speech.say(line.text, SpeechPriority.ALERT, Speech.SAFETY_KEY + "tour." + line.pilotId)
        notify(ctx, line)
    }

    private fun notify(ctx: Context, line: TourAlertTracker.Line) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Tour group alerts"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("Crash, SOS and pickup requests from pilots in your tour group (beta)")
            }
        )
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(line.text)
            .setContentText(tr("Tour group (beta): do not rely on it"))
            .setCategory(if (line.alarm) Notification.CATEGORY_ALARM else Notification.CATEGORY_MESSAGE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { nm.notify(line.pilotId.hashCode(), n) } catch (_: SecurityException) {}
    }

    /**
     * Wave 3, T1: the SOS card's hold-to-send fired. When this phone is a pilot in a group (or live tracking is on)
     * and the service is set up, raise an SOS alert with the last position, in the background, so the
     * messaging app is never kept waiting. The track is registered first if the service does not know it yet.
     * Never for a simulated flight: no real alert goes out for a demo.
     */
    fun onSosSent(context: Context, liveTrackingOn: Boolean = false) {
        Tour.ensureLoaded(context)
        if (Live.api == null || !(Tour.forcesLiveTracking(context) || liveTrackingOn)) return
        val st = FlightRecorder.state.value
        if (st.demo) return
        val fix = st.recording && st.hasFix
        Tour.raiseAlert(context, AlertKind.SOS, st.lat.takeIf { fix }, st.lon.takeIf { fix }, st.altM.takeIf { fix })
    }
}
