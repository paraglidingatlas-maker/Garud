package com.paraglidingatlas.garud.data

import android.content.Context
import android.os.Build
import com.paraglidingatlas.garud.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 5, R8: takes out of a report anything that could say where the pilot is or who they are: coordinates
 * (decimal degrees, IGC style), phone numbers and other long digit runs, e-mail addresses, the names the pilot
 * typed into the app (whole and each part of 3 letters or more), saved place and site names, and the pilot's own
 * logbook notes. Pure, for tests.
 */
object Scrub {
    /** What to take out besides patterns: people's [names], [places] (saved places, sites flown) and logbook [notes]. */
    data class Personal(val names: List<String> = emptyList(), val places: List<String> = emptyList(), val notes: List<String> = emptyList())

    private val email = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    /** Two decimal numbers in a row, as a position usually is written: "46.12, 6.98" or "lat=46.12 lon=6.98". */
    private val pair = Regex("-?\\d{1,3}\\.\\d{2,}\\s*[,;/ ]\\s*(lon(gitude)?|lng)?\\s*[=:]?\\s*-?\\d{1,3}\\.\\d{2,}", RegexOption.IGNORE_CASE)
    /** A decimal with 2 or more decimals after a lat/lon word: "lat 46.12", "longitude: -6.98". */
    private val worded = Regex("\\b(lat(itude)?|lon(gitude)?|lng)\\s*[=:]?\\s*-?\\d{1,3}\\.\\d{2,}", RegexOption.IGNORE_CASE)
    /** A decimal with 2 or more decimals and a hemisphere: "46.12 N", "6.98°E". */
    private val hemisphere = Regex("-?\\b\\d{1,3}\\.\\d{2,}\\s*°?\\s*[NSEW]\\b")
    /** One decimal with 4 or more decimals: a coordinate on its own. */
    private val decimal = Regex("-?\\b\\d{1,3}\\.\\d{4,}")
    /** IGC style positions, 4612345N or 00612345E. */
    private val igc = Regex("\\d{7,8}[NSEW]")
    /** Phone numbers and other long numbers: 7 or more digits, with spaces, dashes, dots or brackets between. */
    private val digits = Regex("\\+?\\d[\\d \\-().]{5,}\\d")

    const val PLACE = "[position]"
    const val NUMBER = "[number]"
    const val NAME = "[name]"
    const val MAIL = "[email]"
    const val SITE = "[place]"
    const val NOTE = "[note]"

    /** Shortest name part taken out on its own: shorter ones would eat ordinary words. */
    const val MIN_PART = 3

    fun text(s: String, names: List<String> = emptyList()): String = text(s, Personal(names))

    fun text(s: String, p: Personal): String {
        var out = s
        // Longest first, so a note or a full name goes before the words inside it.
        out = phrases(out, p.notes.filter { it.trim().length >= 8 }, NOTE)
        out = phrases(out, p.places, SITE)
        out = phrases(out, p.names, NAME)
        val parts = p.names.flatMap { n -> Regex("[\\p{L}][\\p{L}'-]*").findAll(n).map { it.value } }
            .filter { it.length >= MIN_PART }.distinctBy { it.lowercase() }.sortedByDescending { it.length }
        for (w in parts) out = Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(w) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE).replace(out, NAME)
        out = email.replace(out, MAIL)
        out = pair.replace(out, PLACE)
        out = worded.replace(out, PLACE)
        out = hemisphere.replace(out, PLACE)
        out = decimal.replace(out, PLACE)
        out = igc.replace(out, PLACE)
        out = digits.replace(out) { m -> if (m.value.count { it.isDigit() } >= 7) NUMBER else m.value }
        return out
    }

    private fun phrases(s: String, list: List<String>, mark: String): String {
        var out = s
        list.map { it.trim() }.filter { it.length >= MIN_PART }.distinctBy { it.lowercase() }.sortedByDescending { it.length }.forEach {
            out = out.replace(it, mark, ignoreCase = true)
        }
        return out
    }
}

/** One report ready to send. */
data class ReportPayload(val install: String, val kind: String, val app: String, val os: String, val device: String, val text: String)

/** Sends one report; returns [ReportSend.SENT], [ReportSend.RETRY] (offline, busy) or [ReportSend.DROP] (refused for good). */
fun interface ReportSender {
    suspend fun send(r: ReportPayload): ReportSend
}

enum class ReportSend { SENT, RETRY, DROP }

/**
 * Wave 5, R8: crash reports and feedback.
 *
 * An uncaught exception writes `files/reports/crash-<time>.txt` (stack trace, thread, app and Android version, phone
 * model, whether recording; scrubbed with [Scrub]) and then lets Android close the app as before. On the next open,
 * by the pilot's choice ([Prefs.reportsChoice]): ask on the home card (0), send (1) or delete (-1). A report the pilot
 * agreed to send is renamed `out-...` and tried on every open until it goes; feedback is written as `out-feedback-...`
 * straight away. At most [MAX_FILES] files are kept. Sent with the `report_problem` function of the live service.
 */
object Reports {
    const val MAX_FILES = 20
    const val MAX_TEXT = 20_000
    const val KIND_CRASH = "crash"
    const val KIND_FEEDBACK = "feedback"
    private const val OUT = "out-"
    private const val PREFS = "garud-reports"
    private const val KEY_INSTALL = "install"

    private val _waiting = MutableStateFlow(0)
    /** Crash reports waiting for the pilot to say send or not (the home card shows while this is above 0). */
    val waiting: StateFlow<Int> = _waiting

    /** Who sends; null uses the live service when the build has it. Tests put their own here. */
    @Volatile
    var sender: ReportSender? = null

    @Volatile
    private var installed = false
    @Volatile private var recordingNow: () -> Boolean = { false }
    @Volatile private var namesNow: () -> Scrub.Personal = { Scrub.Personal() }

    fun dir(context: Context) = File(context.filesDir, "reports").apply { mkdirs() }

    // ---------- writing a crash ----------

    /**
     * Installs the handler once per process, chaining to the one before it. [recording] says whether a flight was
     * being recorded; [names] gives the names to scrub (pilot, contacts), read only when a crash happens.
     */
    fun install(context: Context, recording: () -> Boolean, names: () -> Scrub.Personal = { Scrub.Personal() }) {
        // Wave 5 fix: a later install (the app after the recording service, or the other way) gives the latest
        // lambdas; the handler itself is installed once.
        recordingNow = recording
        namesNow = names
        if (installed) return
        synchronized(this) {
            if (installed) return
            installed = true
            val app = context.applicationContext
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, e ->
                try {
                    val rec = runCatching { recordingNow() }.getOrDefault(false)
                    val n = runCatching { namesNow() }.getOrDefault(Scrub.Personal())
                    writeCrash(dir(app), crashText(e, thread.name, appVersion(), osText(), deviceText(), rec, System.currentTimeMillis(), personal = n), System.currentTimeMillis())
                } catch (_: Throwable) {
                    // Never let the report stop the crash from being handled.
                }
                previous?.uncaughtException(thread, e)
            }
        }
    }

    fun crashText(
        e: Throwable, thread: String, app: String, os: String, device: String, recording: Boolean, nowMs: Long,
        names: List<String> = emptyList(), personal: Scrub.Personal = Scrub.Personal(names)
    ): String {
        val trace = StringWriter().also { e.printStackTrace(PrintWriter(it)) }.toString()
        val head = buildString {
            append(tr("Garud crash report\n"))
            append(tr("Time: ")).append(utc(nowMs)).append(" UTC\n")
            append(tr("App: ")).append(app).append('\n')
            append(tr("Android: ")).append(os).append('\n')
            append(tr("Phone: ")).append(device).append('\n')
            append(tr("Recording: ")).append(if (recording) "yes" else "no").append('\n')
            append(tr("Thread: ")).append(Scrub.text(thread, personal)).append("\n\n")
        }
        // Only the trace and message are scrubbed: the lines above are the app's own and hold no position or name.
        return (head + Scrub.text(trace, personal)).take(MAX_TEXT)
    }

    /** Writes a crash file and keeps at most [MAX_FILES]. */
    fun writeCrash(dir: File, text: String, nowMs: Long): File {
        dir.mkdirs()
        val f = File(dir, "$KIND_CRASH-${stamp(nowMs)}.txt")
        f.writeText(text)
        trim(dir)
        return f
    }

    /** Writes feedback, already agreed to be sent. */
    fun writeFeedback(dir: File, text: String, nowMs: Long): File {
        dir.mkdirs()
        val f = File(dir, "$OUT$KIND_FEEDBACK-${stamp(nowMs)}.txt")
        f.writeText(text.take(MAX_TEXT))
        trim(dir)
        return f
    }

    /** Oldest first, so the oldest are removed and sent first. */
    fun files(dir: File): List<File> = (dir.listFiles() ?: emptyArray()).filter { it.isFile && it.name.endsWith(".txt") }.sortedBy { it.name.removePrefix(OUT).substringAfter('-') }

    /** Crash reports not yet agreed to be sent. */
    fun asking(dir: File): List<File> = files(dir).filter { it.name.startsWith("$KIND_CRASH-") }

    /** Reports agreed to be sent. */
    fun queued(dir: File): List<File> = files(dir).filter { it.name.startsWith(OUT) }

    fun kindOf(f: File): String = if (f.name.removePrefix(OUT).startsWith(KIND_FEEDBACK)) KIND_FEEDBACK else KIND_CRASH

    fun trim(dir: File) {
        val all = files(dir)
        if (all.size > MAX_FILES) all.take(all.size - MAX_FILES).forEach { it.delete() }
    }

    /** Marks every waiting crash report as agreed to be sent. */
    fun approve(dir: File) {
        asking(dir).forEach { it.renameTo(File(dir, OUT + it.name)) }
    }

    fun discard(dir: File) {
        asking(dir).forEach { it.delete() }
    }

    /** Applies the pilot's choice to the waiting crash reports. Returns how many still wait for an answer. */
    fun applyChoice(dir: File, choice: Int): Int {
        when (choice) {
            1 -> approve(dir)
            -1 -> discard(dir)
        }
        return asking(dir).size
    }

    /** Tries every queued report; sent ones and ones refused for good are removed. Returns how many were sent. */
    suspend fun sendQueued(dir: File, install: String, sender: ReportSender?): Int = sendQueuedNames(dir, install, sender).size

    /** As [sendQueued], but returns the names of the files the server accepted. */
    suspend fun sendQueuedNames(dir: File, install: String, sender: ReportSender?): Set<String> {
        if (sender == null) return emptySet()
        val sent = LinkedHashSet<String>()
        for (f in queued(dir)) {
            val text = runCatching { f.readText() }.getOrNull() ?: run { f.delete(); null } ?: continue
            when (sender.send(ReportPayload(install, kindOf(f), appVersion(), osText(), deviceText(), text.take(MAX_TEXT)))) {
                ReportSend.SENT -> { f.delete(); sent += f.name }
                ReportSend.DROP -> f.delete()
                ReportSend.RETRY -> return sent // offline, busy or not reachable: the rest wait for the next open
            }
        }
        return sent
    }

    /**
     * What a failed send means for the file: only `bad_input` (the server read it and refused it for good) drops it.
     * Offline, busy, 404 (function not there yet), 401 and 403 (key changed) and 5xx all wait for a later try.
     */
    fun outcome(r: LiveResult<*>): ReportSend = when {
        r is LiveResult.Ok -> ReportSend.SENT
        r is LiveResult.Failed && r.code == LiveResult.BAD_INPUT && !r.offline -> ReportSend.DROP
        else -> ReportSend.RETRY
    }

    // ---------- on the phone ----------

    /** On app open, off the main thread: applies the choice and sends what is queued. */
    suspend fun onAppOpen(context: Context) = withContext(Dispatchers.IO) {
        val d = dir(context)
        _waiting.value = applyChoice(d, Settings.state.value.reportsChoice)
        runCatching { sendQueued(d, installId(context), currentSender()) }
    }

    /** From the home card: send these reports now (and from now on when [always]). */
    suspend fun sendNow(context: Context, always: Boolean) = withContext(Dispatchers.IO) {
        if (always) Settings.update(context) { it.copy(reportsChoice = 1) }
        val d = dir(context)
        approve(d)
        _waiting.value = 0
        runCatching { sendQueued(d, installId(context), currentSender()) }
    }

    /** From the home card: delete the waiting reports. The pilot is asked again after the next crash. */
    suspend fun dontSend(context: Context) = withContext(Dispatchers.IO) {
        discard(dir(context))
        _waiting.value = 0
    }

    /**
     * Queues feedback and tries to send it. True only when the server accepted this message now; false when it waits
     * for a later try (and also in the rare case it was refused for good, so the pilot is never told "Sent" wrongly).
     */
    suspend fun sendFeedback(context: Context, text: String): Boolean = withContext(Dispatchers.IO) {
        val d = dir(context)
        val f = writeFeedback(d, text, System.currentTimeMillis())
        val sent = runCatching { sendQueuedNames(d, installId(context), currentSender()) }.getOrDefault(emptySet())
        f.name in sent
    }

    /** A random id for this install, kept in its own preferences file (not the live tracking identity). */
    fun installId(context: Context): String {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sp.getString(KEY_INSTALL, null)?.let { return it }
        val id = UUID.randomUUID().toString().replace("-", "")
        sp.edit().putString(KEY_INSTALL, id).apply()
        return id
    }

    /** True when this build can send reports. */
    val canSend: Boolean get() = currentSender() != null

    private fun currentSender(): ReportSender? = sender ?: (Live.api as? SupabaseLiveApi)?.let { api ->
        ReportSender { r ->
            outcome(api.reportProblem(r.install, r.kind, r.app, r.os, r.device, r.text))
        }
    }

    fun appVersion(): String = runCatching { BuildConfig.VERSION_NAME }.getOrDefault("")
    fun osText(): String = runCatching { "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})" }.getOrDefault("")
    fun deviceText(): String = runCatching { "${Build.MANUFACTURER} ${Build.MODEL}".trim() }.getOrDefault("")

    private fun stamp(ms: Long) = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(ms))
    private fun utc(ms: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(ms))
}
