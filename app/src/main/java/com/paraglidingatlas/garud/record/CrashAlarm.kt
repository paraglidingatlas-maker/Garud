package com.paraglidingatlas.garud.record

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.PI
import kotlin.math.sin

/**
 * Wave 3, S3: the crash alarm. A loud two-tone siren on the alarm stream ([AudioAttributes.USAGE_ALARM], so it is
 * heard in silent and do-not-disturb modes that let alarms through), with the alarm volume turned to full while
 * it sounds and put back afterwards, plus a vibration pattern. After the countdown, a softer locator beep every
 * 10 s so the phone can be found. Every call is safe to make from any thread and never throws.
 */
object CrashAlarm {
    private const val RATE = 22050

    private var siren: AudioTrack? = null
    private var savedVolume: Int? = null
    /** True while the siren sounds for a real crash; a test ending must then leave it on. */
    private var real = false
    /** Saved on disk too, so a volume left raised (the app closed mid-alarm) is put back at the next start. */
    private const val PREFS = "garud"
    private const val K_SAVED = "alarm.savedVolume"

    /** Starts the siren and the vibration for a crash; they run until [stop]. */
    @Synchronized
    fun start(context: Context) {
        real = true
        begin(context.applicationContext)
    }

    @Synchronized
    private fun begin(app: Context) {
        raiseVolume(app)
        if (siren == null) siren = play(sirenPcm(), loop = true, gain = 1f)
        vibrate(app, longArrayOf(0, 700, 300, 700, 300, 1200, 600), repeat = 0)
    }

    @Synchronized
    fun stop(context: Context) {
        real = false
        end(context.applicationContext)
    }

    @Synchronized
    private fun end(app: Context) {
        siren?.let { t -> try { t.stop() } catch (_: Exception) {}; try { t.release() } catch (_: Exception) {} }
        siren = null
        try { vibrator(app)?.cancel() } catch (_: Exception) {}
        restoreVolume(app)
    }

    /** "Test the alarm" in settings: three seconds of the siren and the vibration. A real crash meanwhile keeps it on. */
    fun test(context: Context) {
        val app = context.applicationContext
        synchronized(this) { if (siren != null) return } // already sounding
        Thread({
            begin(app)
            try { Thread.sleep(3_000) } catch (_: InterruptedException) {}
            synchronized(this) { if (!real) end(app) }
        }, "garud-alarm-test").apply { isDaemon = true; start() }
    }

    /** At the next start: puts the alarm volume back if the app was closed while the siren had it raised. */
    @Synchronized
    fun restoreSavedVolume(context: Context) {
        if (siren != null) return
        val app = context.applicationContext
        try {
            val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!p.contains(K_SAVED)) return
            val v = p.getInt(K_SAVED, -1)
            if (v >= 0) app.getSystemService(AudioManager::class.java)?.setStreamVolume(AudioManager.STREAM_ALARM, v, 0)
            p.edit().remove(K_SAVED).apply()
            savedVolume = null
        } catch (_: Exception) {}
    }

    /** One short beep at about half the siren's loudness, on the alarm stream. Returns at once. */
    fun locatorBeep(context: Context) {
        val app = context.applicationContext
        Thread({
            val t = play(beepPcm(), loop = false, gain = 0.5f) ?: return@Thread
            try { Thread.sleep(600) } catch (_: InterruptedException) {}
            try { t.stop() } catch (_: Exception) {}
            try { t.release() } catch (_: Exception) {}
        }, "garud-locator").apply { isDaemon = true; start() }
        vibrate(app, longArrayOf(0, 200), repeat = -1)
    }

    /** 0.45 s at 960 Hz then 0.45 s at 1440 Hz: the siren, played on a loop. */
    private fun sirenPcm(): ShortArray {
        val half = (RATE * 0.45).toInt()
        val out = ShortArray(half * 2)
        for (i in out.indices) {
            val f = if (i < half) 960.0 else 1440.0
            val j = i % half
            val fade = minOf(1.0, j / 200.0, (half - j) / 200.0) // no clicks at the joins
            out[i] = (sin(2 * PI * f * i / RATE) * fade * 0.95 * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** A 0.25 s chirp at 2 kHz, the pitch that carries furthest through grass and fabric. */
    private fun beepPcm(): ShortArray {
        val n = (RATE * 0.25).toInt()
        return ShortArray(n) { i ->
            val fade = minOf(1.0, i / 200.0, (n - i) / 200.0)
            (sin(2 * PI * 2000.0 * i / RATE) * fade * 0.9 * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun play(pcm: ShortArray, loop: Boolean, gain: Float): AudioTrack? = try {
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        t.write(pcm, 0, pcm.size)
        if (loop) t.setLoopPoints(0, pcm.size, -1)
        t.setVolume(gain)
        t.play()
        t
    } catch (_: Exception) { null }

    @android.annotation.SuppressLint("ApplySharedPref") // on disk before the volume goes up
    private fun raiseVolume(context: Context) {
        try {
            val am = context.getSystemService(AudioManager::class.java) ?: return
            if (savedVolume == null) {
                val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                // A level saved before the app was closed mid-alarm is the pilot's own; the current one is ours.
                val v = p.getInt(K_SAVED, -1).takeIf { it >= 0 } ?: am.getStreamVolume(AudioManager.STREAM_ALARM)
                savedVolume = v
                p.edit().putInt(K_SAVED, v).commit()
            }
            am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        } catch (_: Exception) {
            // Some phones refuse in do-not-disturb: the siren still plays at the alarm volume the pilot set.
        }
    }

    private fun restoreVolume(context: Context) {
        val v = savedVolume ?: return
        savedVolume = null
        try { context.getSystemService(AudioManager::class.java)?.setStreamVolume(AudioManager.STREAM_ALARM, v, 0) } catch (_: Exception) {}
        try { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(K_SAVED).apply() } catch (_: Exception) {}
    }

    private fun vibrator(context: Context): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
    } catch (_: Exception) { null }

    @Suppress("DEPRECATION") // the AudioAttributes form is the one that vibrates through do-not-disturb on Android 8 to 12
    private fun vibrate(context: Context, pattern: LongArray, repeat: Int) {
        try {
            val v = vibrator(context) ?: return
            if (!v.hasVibrator()) return
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            v.vibrate(VibrationEffect.createWaveform(pattern, repeat), attrs)
        } catch (_: Exception) {}
    }
}
