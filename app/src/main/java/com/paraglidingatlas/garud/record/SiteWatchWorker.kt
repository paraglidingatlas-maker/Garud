package com.paraglidingatlas.garud.record

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.paraglidingatlas.garud.MainActivity
import com.paraglidingatlas.garud.R
import com.paraglidingatlas.garud.data.FlyableStore
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.SiteAlert
import com.paraglidingatlas.garud.data.SiteWatch
import com.paraglidingatlas.garud.data.Weather
import com.paraglidingatlas.garud.l10n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Step 12, second part: the background look at the pilot's watched sites. Android runs it about every six hours
 * when the phone has signal (it chooses the moment, to save battery), and once right after a site is marked.
 * One forecast download for all watched sites, then at most one notification. Never while a flight is recorded.
 */
class SiteWatchWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        return try {
            Settings.load(ctx)
            val p = Settings.state.value
            val sites = SiteWatch.decode(p.watchedSites)
            if (sites.isEmpty()) { SiteWatchJob.sync(ctx); return Result.success() }
            if (FlightRecorder.state.value.recording) return Result.success()
            val forecasts = withContext(Dispatchers.IO) {
                FlyableStore.byKey(sites.map { it.key }, FlyableStore.parseMany(FlyableStore.fetch(sites.map { it.lat to it.lon })))
            }
            val sp = ctx.getSharedPreferences("garud", Context.MODE_PRIVATE)
            val told = sp.getStringSet(TOLD, emptySet()).orEmpty()
            val now = System.currentTimeMillis()
            val alerts = SiteWatch.due(sites, forecasts, PersonalLimits.of(p), now, told)
            val today = forecasts.values.firstOrNull()?.let { Weather.localNow(it, now).substringBefore('T') } ?: ""
            if (alerts.isNotEmpty() && notify(ctx, alerts))
                sp.edit().putStringSet(TOLD, SiteWatch.remember(told, alerts, today)).apply()
            Result.success()
        } catch (_: Exception) {
            // No signal or a broken answer: Android tries again at the next round.
            Result.success()
        }
    }

    /** False when notifications are not allowed: then nothing is marked as told, so it comes once they are. */
    private fun notify(ctx: Context, alerts: List<SiteAlert>): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
        nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Site alerts"), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = tr("When a site you marked in Flyable for you has a good window")
        })
        if (!nm.areNotificationsEnabled()) return false
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val body = SiteWatch.body(alerts)
        nm.notify(NOTE_ID, NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(SiteWatch.title(alerts))
            .setContentText(body.substringBefore('\n'))
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open).setAutoCancel(true).build())
        return true
    }

    companion object {
        const val CHANNEL = "site_alerts"
        const val NOTE_ID = 7312
        const val TOLD = "watch.told"
    }
}

/** Starts and stops the background look to match the list of watched sites. Safe to call at any time. */
object SiteWatchJob {
    private const val NAME = "site-watch"
    private const val NAME_NOW = "site-watch-now"

    fun sync(context: Context, lookNow: Boolean = false) {
        val ctx = context.applicationContext
        try {
            val wm = WorkManager.getInstance(ctx)
            if (SiteWatch.decode(Settings.state.value.watchedSites).isEmpty()) { wm.cancelUniqueWork(NAME); return }
            val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SiteWatchWorker>(6, TimeUnit.HOURS).setConstraints(net).build())
            if (lookNow) wm.enqueueUniqueWork(NAME_NOW, ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<SiteWatchWorker>().setConstraints(net).build())
        } catch (_: Exception) {
            // Background work is a convenience; the app works without it.
        }
    }
}
