package com.paraglidingatlas.garud.record

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightNotes
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.VoiceNote
import java.io.File

/** Pure rules for voice notes: names, where they are pinned, adding and removing them from the notes. */
object VoiceNoteRules {
    const val MAX_MS = 20_000L
    /** Anything shorter is a slip of the finger and is thrown away. */
    const val MIN_MS = 700L

    /** "voice-1766400123000.m4a": named by the moment it is pinned to, with a counter if that is taken. */
    fun fileName(pinMs: Long, taken: Collection<String>): String {
        var n = 0
        while (true) {
            val name = "voice-$pinMs" + (if (n == 0) "" else "-$n") + ".m4a"
            if (name !in taken) return name
            n++
        }
    }

    /** The default pin: the landing event, else the last fix. */
    fun landingPin(flight: Flight): Long =
        flight.events.lastOrNull { it is FlightEvent.Landing }?.t ?: flight.samples.lastOrNull()?.t ?: flight.summary.startMs

    fun add(notes: FlightNotes, note: VoiceNote) = notes.copy(voiceNotes = (notes.voiceNotes + note).sortedBy { it.t })

    fun remove(notes: FlightNotes, file: String) = notes.copy(voiceNotes = notes.voiceNotes.filterNot { it.file == file })

    /** Where each note sits across the flight, 0 to 1, for pins on a chart. */
    fun fractions(notes: List<VoiceNote>, startMs: Long, durationS: Long): List<Float> =
        notes.map { ((it.t - startMs).toFloat() / (durationS * 1000).coerceAtLeast(1)).coerceIn(0f, 1f) }

    /** Length to store: the measured time, never above the 20 s limit. */
    fun clampLength(ms: Long) = ms.coerceIn(0, MAX_MS)

    /**
     * Whether a stopped recording is kept. stop() throws when nothing was recorded, but also on some phones
     * after the 20 s limit has already stopped the recorder: then a non-empty file is a good note.
     */
    fun keep(stopOk: Boolean, limitReached: Boolean, lengthMs: Long, fileBytes: Long?): Boolean =
        fileBytes != null && fileBytes > 0 && lengthMs >= MIN_MS && (stopOk || limitReached)
}

/**
 * Records one note at a time with MediaRecorder (AAC in .m4a, 20 s at most) into the flight's folder,
 * and plays notes back with MediaPlayer. Main thread only. Asking for the microphone is the screen's job.
 */
object VoiceNotes {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L
    @Volatile private var limitReached = false
    private var player: MediaPlayer? = null

    val recording: Boolean get() = recorder != null

    /** Starts recording into [flightId]'s folder; [onLimit] runs when the 20 s limit stops it. False if it would not start. */
    fun start(context: Context, flightId: String, pinMs: Long, taken: Collection<String>, onLimit: () -> Unit): Boolean {
        if (recorder != null) return false
        stopPlaying()
        val f = FlightStore.file(context, flightId, VoiceNoteRules.fileName(pinMs, taken))
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64_000)
            r.setAudioSamplingRate(44_100)
            r.setMaxDuration(VoiceNoteRules.MAX_MS.toInt())
            r.setOutputFile(f.absolutePath)
            r.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) { limitReached = true; onLimit() } }
            r.prepare()
            r.start()
            recorder = r; file = f; startedAt = SystemClock.elapsedRealtime(); limitReached = false
            true
        } catch (e: Exception) {
            runCatching { r.release() }
            f.delete()
            false
        }
    }

    fun elapsedMs(): Long = if (recorder == null) 0 else SystemClock.elapsedRealtime() - startedAt

    /** Stops and returns the note (not yet saved in notes.json), or null if it was too short or failed. */
    fun stop(pinMs: Long): VoiceNote? {
        val r = recorder ?: return null
        val f = file
        val measured = VoiceNoteRules.clampLength(elapsedMs())
        recorder = null; file = null
        val atLimit = limitReached
        val ok = try { r.stop(); true } catch (e: RuntimeException) { false } // see VoiceNoteRules.keep
        runCatching { r.release() }
        if (f == null) return null
        val length = if (atLimit) VoiceNoteRules.MAX_MS else measured
        if (!VoiceNoteRules.keep(ok, atLimit, length, f.takeIf { it.exists() }?.length())) { f.delete(); return null }
        return VoiceNote(f.name, pinMs, length)
    }

    /** Stops without keeping anything, e.g. when the screen is left mid-recording. */
    fun cancel() {
        val r = recorder ?: return
        val f = file
        recorder = null; file = null
        runCatching { r.stop() }
        runCatching { r.release() }
        f?.delete()
    }

    /** Plays a note; [onEnd] runs when it finishes or fails. False if it could not start. */
    fun play(context: Context, flightId: String, note: VoiceNote, onEnd: () -> Unit): Boolean {
        stopPlaying()
        val f = FlightStore.file(context, flightId, note.file)
        if (!f.exists()) return false
        val p = MediaPlayer()
        return try {
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            p.setDataSource(f.absolutePath)
            p.setOnCompletionListener { stopPlaying(); onEnd() }
            p.setOnErrorListener { _, _, _ -> stopPlaying(); onEnd(); true }
            p.prepare()
            p.start()
            player = p
            true
        } catch (e: Exception) {
            runCatching { p.release() }
            false
        }
    }

    fun stopPlaying() {
        val p = player ?: return
        player = null
        runCatching { p.stop() }
        runCatching { p.release() }
    }

    /** Saves a new note into notes.json, reading the file first so other notes (the rating) are kept. */
    fun save(context: Context, flightId: String, note: VoiceNote): FlightNotes {
        return FlightStore.updateNotes(context, flightId) { VoiceNoteRules.add(it, note) }
    }

    /** Removes a note and its sound file. */
    fun delete(context: Context, flightId: String, note: VoiceNote): FlightNotes {
        stopPlaying()
        FlightStore.file(context, flightId, note.file).delete()
        return FlightStore.updateNotes(context, flightId) { VoiceNoteRules.remove(it, note.file) }
    }
}
