package com.paraglidingatlas.garud.record

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.paraglidingatlas.garud.MainActivity
import com.paraglidingatlas.garud.R
import com.paraglidingatlas.garud.data.DueBack
import com.paraglidingatlas.garud.data.DueBackLogic
import com.paraglidingatlas.garud.data.DuePlan
import com.paraglidingatlas.garud.l10n.tr

/**
 * Step 25: the pilot's own reminders for a "back by" plan: 15 minutes before the time, at the time, and after a
 * landing. Each is a notification with "I'm down safe" and "+1 hour" on it, so one tap from the lock screen is enough.
 * The alarms are inexact on purpose (no special permission); Android may fire them a few minutes late.
 */
object DueAlarm {
    const val CHANNEL = "back_by"
    const val NOTE_ID = 7325
    const val ACTION_REMIND = "com.paraglidingatlas.garud.DUE_REMIND"
    const val ACTION_DUE = "com.paraglidingatlas.garud.DUE_NOW"
    const val ACTION_SAFE = "com.paraglidingatlas.garud.DUE_SAFE"
    const val ACTION_PLUS = "com.paraglidingatlas.garud.DUE_PLUS"
    const val OPEN_EXTRA = "open_dueback"
    /** Set when the reminder was tapped: the activity opens the page and clears it. */
    val openAsked = kotlinx.coroutines.flow.MutableStateFlow(false)

    const val ACTION_HOUR = "com.paraglidingatlas.garud.STRANDED_HOUR"

    fun install() {
        DueBack.onChange = { c, p -> arm(c, p) }
        com.paraglidingatlas.garud.data.Stranded.onChange = { c, s -> armHour(c, s != null) }
    }

    /** Step 26: the buzz at the next full hour while stranded mode runs. */
    fun armHour(context: Context, on: Boolean) {
        val ctx = context.applicationContext
        try {
            val am = ctx.getSystemService(AlarmManager::class.java) ?: return
            val pi = pending(ctx, ACTION_HOUR, 16)
            am.cancel(pi)
            if (on) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, com.paraglidingatlas.garud.data.StrandedLogic.nextHour(System.currentTimeMillis()), pi)
            else ctx.getSystemService(NotificationManager::class.java)?.cancel(NOTE_ID + 1)
        } catch (_: Exception) {
        }
    }

    fun hour(context: Context) {
        val ctx = context.applicationContext
        com.paraglidingatlas.garud.data.Stranded.load(ctx)
        if (com.paraglidingatlas.garud.data.Stranded.state.value == null) return
        armHour(ctx, true)
        com.paraglidingatlas.garud.data.Stranded.push(ctx)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(NotificationChannel("stranded", tr("Stranded mode"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("A buzz at every full hour while stranded mode runs")
                enableVibration(true); vibrationPattern = longArrayOf(0, 600, 300, 600, 300, 600)
            })
            nm.notify(NOTE_ID + 1, NotificationCompat.Builder(ctx, "stranded")
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(tr("Full hour: phone on for {0} minutes", com.paraglidingatlas.garud.data.StrandedLogic.WINDOW_MIN))
                .setContentText(tr("Switch flight mode off, look for signal, then on again."))
                .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX)
                .setVibrate(longArrayOf(0, 600, 300, 600, 300, 600))
                .setContentIntent(PendingIntent.getActivity(ctx, 17, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                .build())
        } catch (_: Exception) {
        }
    }

    private fun pending(ctx: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(ctx, code, Intent(ctx, DueAlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Sets the two alarms for an open plan, or clears them and the notification. */
    fun arm(context: Context, plan: DuePlan?) {
        val ctx = context.applicationContext
        try {
            val am = ctx.getSystemService(AlarmManager::class.java) ?: return
            val remind = pending(ctx, ACTION_REMIND, 11)
            val due = pending(ctx, ACTION_DUE, 12)
            am.cancel(remind); am.cancel(due)
            val now = System.currentTimeMillis()
            if (plan == null || !plan.open) { ctx.getSystemService(NotificationManager::class.java)?.cancel(NOTE_ID); return }
            if (plan.dueMs - DueBackLogic.REMIND_MS > now) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, plan.dueMs - DueBackLogic.REMIND_MS, remind)
            if (plan.dueMs > now) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, plan.dueMs, due)
            // A new time: an older reminder no longer holds.
            ctx.getSystemService(NotificationManager::class.java)?.cancel(NOTE_ID)
        } catch (_: Exception) {
            // The screens still show the plan.
        }
    }

    /** After a recording ends with a plan open: ask, once, whether the pilot is down safe. */
    fun onRecordingStop(context: Context) {
        val p = DueBack.plan.value?.takeIf { it.open } ?: return
        show(context, tr("Down safe?"), body(p), alarm = false)
    }

    fun body(p: DuePlan): String {
        val who = p.contact.ifBlank { tr("your contact") }
        return if (p.email.isNotEmpty()) tr("Back by {0}. {1} is told at {2} unless you check in.", DueBackLogic.clock(p.dueMs), who, DueBackLogic.clock(p.tellMs))
        else tr("Back by {0}. Check in, or move the time.", DueBackLogic.clock(p.dueMs))
    }

    fun show(context: Context, title: String, text: String, alarm: Boolean) {
        val ctx = context.applicationContext
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Back-by time"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("Reminders to check in before your contact is told")
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                enableVibration(true)
            })
            val open = PendingIntent.getActivity(ctx, 13, Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(OPEN_EXTRA, true),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            nm.notify(NOTE_ID, NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(title).setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setOnlyAlertOnce(!alarm)
                .setContentIntent(open)
                .addAction(0, tr("I'm down safe"), pending(ctx, ACTION_SAFE, 14))
                .addAction(0, tr("+1 hour"), pending(ctx, ACTION_PLUS, 15))
                .build())
        } catch (_: Exception) {
        }
    }
}

class DueAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        com.paraglidingatlas.garud.data.Settings.load(context)
        com.paraglidingatlas.garud.data.Sos.load(context)
        DueBack.load(context)
        val p = DueBack.plan.value
        when (intent.action) {
            DueAlarm.ACTION_REMIND -> if (p != null && p.open) {
                DueAlarm.show(context, tr("15 minutes to your back-by time"), DueAlarm.body(p), alarm = true)
                runCatching { Speech.say(tr("Your back-by time is in 15 minutes."), SpeechPriority.EVENT, "dueback", 120_000L) }
            }
            DueAlarm.ACTION_DUE -> if (p != null && p.open) {
                DueAlarm.show(context, tr("It is {0}: your back-by time", DueBackLogic.clock(p.dueMs)), DueAlarm.body(p), alarm = true)
                runCatching { Speech.say(tr("Your back-by time has passed."), SpeechPriority.EVENT, "dueback", 120_000L) }
            }
            DueAlarm.ACTION_SAFE -> DueBack.checkIn(context)
            DueAlarm.ACTION_PLUS -> if (p != null && p.open) {
                val due = maxOf(p.dueMs, System.currentTimeMillis()) + 3_600_000L
                DueBack.set(context, DueBackLogic.roundUp(due), null, null, null)
            }
            DueAlarm.ACTION_HOUR -> DueAlarm.hour(context)
            Intent.ACTION_BOOT_COMPLETED -> {
                DueAlarm.arm(context, p)
                com.paraglidingatlas.garud.data.Stranded.load(context)
                DueAlarm.armHour(context, com.paraglidingatlas.garud.data.Stranded.state.value != null)
            }
        }
    }
}
