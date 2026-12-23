package com.paraglidingatlas.garud.record

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Spoken announcements in flight, through Android's own text-to-speech. Started with a recording and
 * released at landing and when the recording ends. Uses the navigation audio stream so it is heard
 * with the screen off, and turns the vario down while it speaks.
 *
 * Nothing is said when voice is off in settings or the in-flight sound switch is muted. Later features
 * call [say]; in Wave 0 only take-off and landing are spoken (and the settings test).
 */
@SuppressLint("StaticFieldLeak") // holds only the application context
object Speech {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val queue = SpeechQueue()
    private val climbs = ArrayDeque<Float>()

    /** Always the application context, never an activity. */
    private var app: Context? = null
    private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    private var loop: Job? = null
    private var listener: Job? = null
    private var current: SpeechPriority? = null
    /** Shut the engine down once the queue is empty (after "Landed", or after a test on the ground). */
    private var releaseWhenIdle = false

    /** True while a line is being spoken; the vario reads it to duck its volume. */
    @Volatile var speaking = false
        private set

    /** Starts with a recording. The engine itself starts only if voice is on, or when first needed. */
    @Synchronized
    fun start(context: Context) {
        app = context.applicationContext
        releaseWhenIdle = false
        queue.clear()
        climbs.clear()
        if (Settings.state.value.voice) ensure()
        if (listener == null) listener = scope.launch {
            FlightRecorder.events.collect { e ->
                when (e) {
                    is FlightEvent.TakeOff -> say("Take-off", SpeechPriority.EVENT, "takeoff")
                    is FlightEvent.Landing -> { say("Landed", SpeechPriority.EVENT, "landing"); releaseAfter() }
                    else -> {}
                }
            }
        }
        if (loop == null) loop = scope.launch {
            var n = 0
            while (isActive) {
                if (n++ % 4 == 0) sampleClimb()
                tick()
                delay(250)
            }
        }
    }

    /** Ends with the recording: stops listening and frees the speech engine. */
    @Synchronized
    fun stop() {
        loop?.cancel(); loop = null
        listener?.cancel(); listener = null
        queue.clear()
        shutdown()
    }

    /**
     * Queues a line. [key] replaces an older waiting line of the same kind ("altitude", "goal").
     * Ignored when voice is off or the sound is muted.
     */
    @Synchronized
    fun say(text: String, priority: SpeechPriority, key: String) {
        val p = Settings.state.value
        if (!p.voice || !p.varioSound) return
        if (loop == null) return // not recording
        queue.offer(text, priority, key, System.currentTimeMillis())
        ensure()
    }

    /** "Test voice" in settings: speaks one line now, whatever the switches say. */
    @Synchronized
    fun test(context: Context) {
        app = context.applicationContext
        if (loop == null) releaseWhenIdle = true
        val engine = ensure() ?: return
        pendingTest = true
        if (ready) speakTest(engine)
    }

    @Volatile private var pendingTest = false

    private fun speakTest(engine: TextToSpeech) {
        pendingTest = false
        engine.speak("Garud voice test. Climbing two point one.", TextToSpeech.QUEUE_FLUSH, null, TEST_ID)
    }

    @Synchronized
    private fun releaseAfter() {
        releaseWhenIdle = true
    }

    /** The engine, created on the main thread; null while it is being made from another thread. */
    @Synchronized
    private fun ensure(): TextToSpeech? {
        tts?.let { return it }
        val ctx = app ?: return null
        if (Looper.myLooper() != Looper.getMainLooper()) {
            // Only if still recording by the time the main thread gets to it.
            Handler(Looper.getMainLooper()).post { synchronized(this) { if (loop != null) ensure() } }
            return null
        }
        ready = false
        val engine = TextToSpeech(ctx) { status -> onInit(status) }
        tts = engine
        return engine
    }

    @Synchronized
    private fun onInit(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) { shutdown(); return }
        engine.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        val uk = engine.isLanguageAvailable(Locale.UK) >= TextToSpeech.LANG_AVAILABLE
        engine.language = if (uk) Locale.UK else Locale.ENGLISH
        engine.setSpeechRate(1.0f)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) { speaking = true }
            override fun onDone(id: String?) { finished(id) }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) { finished(id) }
            override fun onStop(id: String?, interrupted: Boolean) { finished(id) }
        })
        ready = true
        if (pendingTest) speakTest(engine)
    }

    @Synchronized
    private fun finished(id: String?) {
        speaking = false
        current = null
        // A test on the ground: nothing else will need the engine.
        if (id == TEST_ID && loop == null) shutdown()
    }

    private const val TEST_ID = "test"

    @Synchronized
    private fun sampleClimb() {
        val st = FlightRecorder.state.value
        if (!st.recording) return
        climbs.addLast(st.vario)
        while (climbs.size > 10) climbs.removeFirst()
    }

    @Synchronized
    private fun tick() {
        val now = System.currentTimeMillis()
        val engine = tts
        if (engine == null || !ready) return
        val cur = current
        if (speaking && cur != null) {
            if (queue.shouldCut(cur, now)) engine.stop() else return
        }
        if (speaking) return
        val p = Settings.state.value
        val climb10 = climbs.takeIf { it.size >= 5 }?.average()
        val item = queue.next(now, climb10, p.quietInClimb)
        if (item == null) {
            if (releaseWhenIdle && queue.size == 0 && !pendingTest) shutdown()
            return
        }
        // Muted or voice switched off since it was queued: drop it.
        if (!p.voice || !p.varioSound) return
        current = item.priority
        speaking = true
        engine.speak(item.text, TextToSpeech.QUEUE_FLUSH, null, item.key)
    }

    @Synchronized
    private fun shutdown() {
        try { tts?.stop() } catch (_: Exception) {}
        try { tts?.shutdown() } catch (_: Exception) {}
        tts = null
        ready = false
        speaking = false
        current = null
        releaseWhenIdle = false
    }
}
