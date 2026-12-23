package com.paraglidingatlas.garud.record

import android.content.Context
import com.paraglidingatlas.garud.data.Settings
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** One vario tone: pitch, how often it beeps, and how much of each beep is sound (1 = continuous). */
data class Tone(val freqHz: Float, val periodS: Float, val duty: Float)

/**
 * How climb rate sounds, in the usual vario language: silent in normal glide,
 * beeps that get higher and faster as the climb gets stronger, and a low continuous
 * tone in strong sink. Kept apart from the audio code so it can be tested.
 */
object VarioTone {
    const val CLIMB_FROM = 0.1f   // m/s; weaker lift is silent
    const val SINK_BELOW = -2.5f  // m/s; matches "strong sink" on screen

    fun of(vario: Float): Tone? = when {
        vario >= CLIMB_FROM -> Tone(
            freqHz = (600f + 120f * vario).coerceAtMost(1500f),
            periodS = (0.55f - 0.08f * vario).coerceIn(0.15f, 0.55f),
            duty = 0.5f
        )
        vario <= SINK_BELOW -> Tone(
            freqHz = (300f + 25f * (vario - SINK_BELOW)).coerceAtLeast(180f),
            periodS = 1f,
            duty = 1f
        )
        else -> null
    }
}

/**
 * Plays the vario tone while a flight is recording. Runs on its own thread and reads the
 * recorder directly, so it keeps sounding with the screen off.
 */
object VarioSound {
    private const val RATE = 22050

    private val _on = MutableStateFlow(true)
    val on: StateFlow<Boolean> = _on

    @Volatile private var running = false
    private var thread: Thread? = null

    /** The sound switch is stored by [Settings] under its original key. */
    fun load(context: Context) = Settings.load(context)

    fun set(context: Context, value: Boolean) = Settings.update(context) { it.copy(varioSound = value) }

    internal fun mirror(value: Boolean) { _on.value = value }

    @Synchronized
    fun start() {
        if (running) return
        running = true
        thread = Thread({ play() }, "garud-vario").apply { isDaemon = true; start() }
    }

    @Synchronized
    fun stop() {
        running = false
        thread = null
    }

    private fun play() {
        val track = try {
            val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(maxOf(min, RATE / 10 * 2))
                .build()
        } catch (e: Exception) {
            running = false
            return
        }
        track.play()
        val chunk = ShortArray(RATE / 50) // 20 ms
        var phase = 0.0
        var cycle = 0.0
        var env = 0.0
        var freq = 600.0
        var smooth = 0.0
        var gain = 1.0
        val step = 1.0 / RATE
        val envStep = 1.0 / (0.006 * RATE)   // 6 ms fades, no clicks
        val k = 1 - exp(-0.02 / 0.25)        // vario smoothed over a quarter second
        try {
            while (running) {
                val st = FlightRecorder.state.value
                smooth += (st.vario - smooth) * k
                val tone = if (_on.value && st.recording) VarioTone.of(smooth.toFloat()) else null
                // Quieter under the voice; much quieter when the voice is set to be heard over the vario.
                val duck = if (!Speech.speaking) 1.0 else if (Settings.state.value.voiceOverVario) 0.1 else 0.35
                for (i in chunk.indices) {
                    val target = if (tone == null) 0.0 else {
                        freq += (tone.freqHz - freq) * 0.002
                        if (cycle < tone.periodS * tone.duty) 1.0 else 0.0
                    }
                    env = if (env < target) minOf(target, env + envStep) else maxOf(target, env - envStep)
                    phase += 2 * PI * freq * step
                    if (phase > 2 * PI) phase -= 2 * PI
                    gain += (duck - gain) * 0.0005
                    chunk[i] = (sin(phase) * env * gain * 0.7 * Short.MAX_VALUE).toInt().toShort()
                    cycle += step
                    val period = tone?.periodS?.toDouble() ?: 0.5
                    if (cycle >= period) cycle -= period
                }
                track.write(chunk, 0, chunk.size)
            }
        } finally {
            try { track.stop() } catch (_: Exception) {}
            track.release()
        }
    }
}
