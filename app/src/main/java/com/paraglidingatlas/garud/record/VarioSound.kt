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
data class Tone(val freqHz: Float, val periodS: Float, val duty: Float, val gain: Float = 1f)

/**
 * How climb rate sounds, in the usual vario language: silent in normal glide,
 * beeps that get higher and faster as the climb gets stronger, and a low continuous
 * tone in strong sink. Kept apart from the audio code so it can be tested.
 */
object VarioTone {
    const val CLIMB_FROM = 0.1f   // m/s; weaker lift is silent
    const val SINK_BELOW = -2.5f  // m/s; matches "strong sink" on screen
    /** Step 2: sinking less than this on a glide means the air is going up: near a thermal. */
    const val NEAR_FROM = -0.5f

    /** Step 2: the three sounds to choose from. The rules (when it beeps) are the same; pitch and rhythm differ. */
    enum class Style(val id: String, val baseHz: Float, val hzPerMs: Float, val slowS: Float, val fasterPerMs: Float, val duty: Float) {
        CLASSIC("classic", 600f, 120f, 0.55f, 0.08f, 0.5f),
        /** Lower and rounder, longer beeps: easier on the ear on a long flight. */
        SOFT("soft", 440f, 90f, 0.62f, 0.08f, 0.6f),
        /** Higher and quicker, short beeps: cuts through wind noise. */
        SHARP("sharp", 780f, 150f, 0.46f, 0.07f, 0.35f);

        companion object { fun of(id: String) = entries.firstOrNull { it.id == id } ?: CLASSIC }
    }

    fun of(vario: Float, style: Style = Style.CLASSIC): Tone? = when {
        vario >= CLIMB_FROM -> Tone(
            freqHz = (style.baseHz + style.hzPerMs * vario).coerceAtMost(style.baseHz + 900f),
            periodS = (style.slowS - style.fasterPerMs * vario).coerceIn(0.15f, style.slowS),
            duty = style.duty
        )
        vario <= SINK_BELOW -> Tone(
            freqHz = (300f + 25f * (vario - SINK_BELOW)).coerceAtLeast(180f),
            periodS = 1f,
            duty = 1f
        )
        else -> null
    }

    /**
     * Step 2: the "near a thermal" tone: two short, low, quiet ticks a second while gliding in air that is rising but
     * not yet a climb (between [NEAR_FROM] and [CLIMB_FROM]). Never while circling or on the ground.
     */
    fun near(vario: Float, gliding: Boolean): Tone? =
        if (gliding && vario >= NEAR_FROM && vario < CLIMB_FROM) Tone(freqHz = 330f, periodS = 0.5f, duty = 0.14f, gain = 0.45f) else null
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
        // A sample still playing keeps its thread, which carries on as the flight's.
        if (thread?.isAlive != true) thread = Thread({ play() }, "garud-vario").apply { isDaemon = true; start() }
    }

    @Synchronized
    fun stop() {
        running = false
        thread = null
    }

    /** Step 2: until when a sample of the chosen sound plays, by the phone's clock; 0 when none. */
    @Volatile private var previewStart = 0L
    private const val PREVIEW_MS = 3_500L

    /** Plays a few seconds of the chosen sound, rising from weak to strong lift. Not during a recording. */
    @Synchronized
    fun preview() {
        if (FlightRecorder.state.value.recording) return
        previewStart = System.currentTimeMillis()
        if (thread?.isAlive != true) thread = Thread({ play() }, "garud-vario").apply { isDaemon = true; start() }
    }

    /** Pack D: a few seconds of the "near a thermal" ticks, so the pilot knows the sound before flying. Not during a recording. */
    @Volatile private var nearStart = 0L
    @Synchronized
    fun previewNear() {
        if (FlightRecorder.state.value.recording) return
        nearStart = System.currentTimeMillis()
        if (thread?.isAlive != true) thread = Thread({ play() }, "garud-vario").apply { isDaemon = true; start() }
    }
    private fun previewingNear(): Boolean = nearStart > 0 && System.currentTimeMillis() - nearStart in 0 until PREVIEW_MS

    /** The climb the sample plays now, m/s; null when no sample is playing. */
    private fun previewVario(): Float? {
        val t = System.currentTimeMillis() - previewStart
        return if (previewStart > 0 && t in 0 until PREVIEW_MS) 0.4f + 3.6f * t / PREVIEW_MS else null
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
            previewStart = 0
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
            while (running || previewVario() != null || previewingNear()) {
                val st = FlightRecorder.state.value
                val p = Settings.state.value
                val style = VarioTone.Style.of(p.varioStyle)
                val sample = previewVario()
                smooth += (st.vario - smooth) * k
                val tone = when {
                    sample != null && !st.recording -> VarioTone.of(sample, style)
                    previewingNear() && !st.recording -> VarioTone.near((VarioTone.NEAR_FROM + VarioTone.CLIMB_FROM) / 2, true) // Pack D
                    _on.value && st.recording && !st.armed -> VarioTone.of(smooth.toFloat(), style)
                        ?: if (p.nearThermal) VarioTone.near(smooth.toFloat(), st.phase == com.paraglidingatlas.garud.data.FlightPhase.GLIDING) else null
                    else -> null
                }
                val toneGain = tone?.gain?.toDouble() ?: 1.0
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
                    chunk[i] = (sin(phase) * env * gain * toneGain * 0.7 * Short.MAX_VALUE).toInt().toShort()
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
