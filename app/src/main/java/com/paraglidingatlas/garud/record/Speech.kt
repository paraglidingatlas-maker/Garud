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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

/**
 * Spoken announcements in flight, through Android's own text-to-speech. Started with a recording and
 * released at landing and when the recording ends. Uses the navigation audio stream so it is heard
 * with the screen off, and turns the vario down while it speaks.
 *
 * Nothing is said when voice is off in settings or the in-flight sound switch is muted. Later features
 * call [say]: take-off and landing here, announcements and reminders through [VoiceFeed] (and the settings test).
 *
 * The 250 ms loop that feeds the engine runs only while there is something to do: voice on during a
 * recording, a line waiting or being spoken, or a test. A line that runs past [SpeechQueue.MAX_LINE_MS]
 * is stopped, so the vario is never left turned down.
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
    private var recording = false
    private var loop: Job? = null
    private var listeners: List<Job> = emptyList()
    private var current: SpeechPriority? = null
    private var startedAt = 0L
    @Volatile private var pendingTest = false
    /** Shut the engine down once the queue is empty (after "Landed", or after a test on the ground). */
    private var releaseWhenIdle = false

    /** True while a line is being spoken; the vario reads it to duck its volume. */
    @Volatile var speaking = false
        private set

    private val _unavailable = MutableStateFlow(false)
    /** True when the phone's text-to-speech engine could not be started; settings says so. */
    val unavailable: StateFlow<Boolean> = _unavailable

    /** Starts with a recording. The engine itself starts only if voice is on, or when first needed. */
    @Synchronized
    fun start(context: Context) {
        app = context.applicationContext
        recording = true
        releaseWhenIdle = false
        queue.clear()
        climbs.clear()
        if (Settings.state.value.voice) ensure()
        if (listeners.isEmpty()) listeners = listOf(
            scope.launch {
                FlightRecorder.events.collect { e ->
                    when (e) {
                        is FlightEvent.TakeOff -> say(tr("Take-off"), SpeechPriority.EVENT, "takeoff")
                        is FlightEvent.Landing -> { say(tr("Landed"), SpeechPriority.EVENT, "landing"); releaseAfter() }
                        else -> {}
                    }
                }
            },
            // Voice switched on mid-flight: start the loop. A collector waits without polling.
            scope.launch { Settings.state.collect { synchronized(this@Speech) { kick() } } }
        )
        kick()
        VoiceFeed.start() // announcements and reminders (I1, B6): the one place that calls say() in flight
        SafetyFeed.start(context) // airspace and terrain warnings (I2, I3, beta)
        LiveFeed.start(context) // Wave 3, S2: live tracking (beta)
        CrashWatch.start(context) // Wave 3, S3: crash detection (beta)
        TourWatch.start(context) // Wave 3, T1: the guide hears crash, SOS and pickup alerts from the group
        TaskWatch.start(context) // Wave 4, I4-task: turnpoints, start and goal
        XcWatch.start() // Wave 4, I4-score: the live cross-country score
        BatteryTracker.start(context) // Wave 6, 6.5: battery planner
        PureTrackFeed.start(context) // Wave 6, 6.6: positions to PureTrack when switched on
    }

    /** Ends with the recording: stops listening and frees the speech engine. */
    @Synchronized
    fun stop() {
        VoiceFeed.stop()
        SafetyFeed.stop()
        LiveFeed.stop() // Wave 3, S2
        app?.let { runCatching { DueAlarm.onRecordingStop(it) } } // Step 25: down safe?
        CrashWatch.stop() // Wave 3, S3
        TourWatch.stop() // Wave 3, T1
        TaskWatch.stop() // Wave 4, I4-task
        XcWatch.stop() // Wave 4, I4-score
        BatteryTracker.stop() // Wave 6, 6.5
        PureTrackFeed.stop() // Wave 6, 6.6
        recording = false
        listeners.forEach { it.cancel() }; listeners = emptyList()
        loop?.cancel(); loop = null
        queue.clear()
        pendingTest = false
        shutdown()
    }

    /**
     * Queues a line. [key] replaces an older waiting line of the same kind ("altitude", "goal"); [ttlMs]
     * is how long it may wait (the priority's default when null).
     * Ignored when voice is off or the sound is muted.
     */
    @Synchronized
    fun say(text: String, priority: SpeechPriority, key: String, ttlMs: Long? = null) {
        val p = Settings.state.value
        if ((!p.voice && !isSafety(key)) || !p.varioSound || !recording) return
        queue.offer(text, priority, key, System.currentTimeMillis(), ttlMs ?: SpeechQueue.defaultTtl(priority))
        ensure()
        kick()
    }

    /** "Test voice" in settings: speaks one line now, whatever the switches say. */
    @Synchronized
    fun test(context: Context) {
        app = context.applicationContext
        if (!recording) releaseWhenIdle = true
        pendingTest = true
        val engine = ensure()
        if (engine != null && ready) speakTest(engine)
        kick()
    }

    private fun speakTest(engine: TextToSpeech) {
        pendingTest = false
        if (engine.speak(tr("Garud voice test. Climbing two point one."), TextToSpeech.QUEUE_FLUSH, null, TEST_ID) == TextToSpeech.SUCCESS) {
            begin(null)
        }
    }

    @Synchronized
    private fun releaseAfter() {
        releaseWhenIdle = true
        kick()
    }

    /** Starts the loop if there is anything for it to do. Call with the lock held. */
    private fun kick() {
        if (loop?.isActive == true || !shouldRun()) return
        loop = scope.launch {
            var n = 0
            while (true) {
                synchronized(this@Speech) {
                    if (!shouldRun()) { loop = null; return@launch }
                    if (n++ % 4 == 0) sampleClimb()
                    tick()
                }
                delay(250)
            }
        }
    }

    private fun shouldRun(): Boolean {
        val p = Settings.state.value
        return SpeechQueue.keepRunning(
            voiceInFlight = recording && p.voice && p.varioSound,
            queued = queue.size > 0, speaking = speaking, test = pendingTest,
            releasing = releaseWhenIdle && tts != null
        )
    }

    /** The engine, created on the main thread; null while it is being made from another thread. */
    @Synchronized
    private fun ensure(): TextToSpeech? {
        tts?.let { return it }
        val ctx = app ?: return null
        if (Looper.myLooper() != Looper.getMainLooper()) {
            // Only if still needed by the time the main thread gets to it.
            Handler(Looper.getMainLooper()).post { synchronized(this) { if (recording || pendingTest) ensure() } }
            return null
        }
        ready = false
        val engine = try { TextToSpeech(ctx) { status -> onInit(status) } } catch (e: Exception) { null }
        if (engine == null) { failed(); return null }
        tts = engine
        return engine
    }

    @Synchronized
    private fun onInit(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) { failed(); return }
        _unavailable.value = false
        engine.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        // Wave 8, 8.6: the voice speaks the app's language when the phone has that voice, else English as before.
        val own = com.paraglidingatlas.garud.data.Lang.locale
        val uk = engine.isLanguageAvailable(Locale.UK) >= TextToSpeech.LANG_AVAILABLE
        engine.language = if (engine.isLanguageAvailable(own) >= TextToSpeech.LANG_AVAILABLE) own else if (uk) Locale.UK else Locale.ENGLISH
        engine.setSpeechRate(1.0f)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { finished() }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) { finished() }
            override fun onStop(id: String?, interrupted: Boolean) { finished() }
        })
        ready = true
        if (pendingTest) speakTest(engine)
        kick()
    }

    /** No engine on this phone, or it would not start: say so in settings and stop trying for now. */
    @Synchronized
    private fun failed() {
        _unavailable.value = true
        pendingTest = false
        queue.clear()
        shutdown()
    }

    /** A line has started: the vario ducks until [finished] or the watchdog. */
    private fun begin(priority: SpeechPriority?) {
        current = priority
        speaking = true
        startedAt = System.currentTimeMillis()
    }

    @Synchronized
    private fun finished() {
        speaking = false
        current = null
    }

    private const val TEST_ID = "test"

    /**
     * Airspace and terrain warnings (I2, I3) use keys starting with this: they are spoken even when routine
     * voice is off, but never when the sound switch is muted.
     */
    const val SAFETY_KEY = "safety."

    private fun isSafety(key: String) = key.startsWith(SAFETY_KEY)

    private fun sampleClimb() {
        val st = FlightRecorder.state.value
        if (!st.recording) return
        climbs.addLast(st.vario)
        while (climbs.size > 10) climbs.removeFirst()
    }

    /** Called with the lock held, every 250 ms while the loop runs. */
    private fun tick() {
        val now = System.currentTimeMillis()
        val engine = tts
        if (speaking && SpeechQueue.overrun(startedAt, now)) {
            // The engine never said it finished: stop it and give the vario back its volume.
            try { engine?.stop() } catch (_: Exception) {}
            finished()
        }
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
        // Muted or voice switched off since it was queued: drop it. Safety lines need only the sound on.
        if ((!p.voice && !isSafety(item.key)) || !p.varioSound) return
        if (engine.speak(item.text, TextToSpeech.QUEUE_FLUSH, null, item.key) == TextToSpeech.SUCCESS) begin(item.priority)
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
