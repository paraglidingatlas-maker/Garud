package com.paraglidingatlas.garud.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

// Strategy step 1: work with XCTrack. The phone side: the folder the pilot picked, what was read from it, and the
// pulse kept while XCTrack flew. Its own preferences file, which Android backup leaves out: the folder permission
// belongs to this phone only.

/** What the link is set to. [folder] is the picked folder's address, "" when none. */
data class XctState(
    val folder: String = "", val folderName: String = "", val pulseOut: Boolean = false, val port: Int = XctLink.PORT,
    /** The last look into the folder: when, and what it said in a few words ("" not looked yet). */
    val checkedMs: Long = 0L, val lastResult: String = "", val reachable: Boolean = true
) {
    val linked: Boolean get() = folder.isNotEmpty()
}

/** One look into the folder. [items] are the files read this time; [found] counts every IGC file there. */
data class XctCheck(val items: List<ImportItem>, val found: Int, val reachable: Boolean) {
    val imported: List<ImportItem> get() = items.filter { it.outcome == ImportOutcome.IMPORTED }
}

object XctStore {
    private val _state = MutableStateFlow(XctState())
    val state: StateFlow<XctState> = _state
    @Volatile private var loaded = false

    private fun prefs(c: Context) = c.getSharedPreferences("garud.xc", Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        val sp = prefs(context)
        _state.value = XctState(
            folder = sp.getString("folder", "") ?: "", folderName = sp.getString("folderName", "") ?: "",
            pulseOut = sp.getBoolean("pulseOut", false), port = sp.getInt("port", XctLink.PORT).takeIf { it in 1024..65535 } ?: XctLink.PORT,
            checkedMs = sp.getLong("checkedMs", 0L), lastResult = sp.getString("lastResult", "") ?: "",
            reachable = sp.getBoolean("reachable", true)
        )
        loaded = true
    }

    @Synchronized
    fun update(context: Context, change: (XctState) -> XctState) {
        load(context)
        val n = change(_state.value)
        if (n == _state.value) return
        _state.value = n
        prefs(context).edit().putString("folder", n.folder).putString("folderName", n.folderName)
            .putBoolean("pulseOut", n.pulseOut).putInt("port", n.port).putLong("checkedMs", n.checkedMs)
            .putString("lastResult", n.lastResult).putBoolean("reachable", n.reachable).apply()
    }

    fun seen(context: Context): Set<String> =
        File(context.filesDir, "xc-seen.txt").takeIf { it.exists() }?.readLines()?.filter { it.isNotEmpty() }?.toCollection(LinkedHashSet()) ?: emptySet()

    fun saveSeen(context: Context, seen: Collection<String>) {
        val f = File(context.filesDir, "xc-seen.txt")
        val tmp = File(context.filesDir, "xc-seen.tmp")
        tmp.writeText(seen.joinToString("\n"))
        if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
    }

    /** Takes the picked folder for good and forgets what was read from the one before. */
    fun link(context: Context, tree: Uri) {
        runCatching { context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val name = runCatching {
            val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull() ?: tree.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: ""
        val old = state.value.folder
        if (old.isNotEmpty() && old != tree.toString()) unlinkPermission(context, old)
        saveSeen(context, emptyList())
        update(context) { it.copy(folder = tree.toString(), folderName = name, checkedMs = 0L, lastResult = "", reachable = true) }
    }

    fun unlink(context: Context) {
        val old = state.value.folder
        if (old.isNotEmpty()) unlinkPermission(context, old)
        saveSeen(context, emptyList())
        update(context) { it.copy(folder = "", folderName = "", checkedMs = 0L, lastResult = "", reachable = true) }
    }

    private fun unlinkPermission(context: Context, folder: String) {
        runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(folder), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
}

/** The pulse kept on the phone while XCTrack flies, one small file per session, joined to the flight at pick-up. */
object XctPulseLog {
    private const val KEEP_MS = 14L * 24 * 3600 * 1000
    /** Readings this long before take-off or after landing still belong to the flight's file. */
    private const val SLACK_MS = 60_000L

    fun dir(context: Context) = File(context.filesDir, "xc-pulse").apply { mkdirs() }

    fun newFile(context: Context, nowMs: Long): File = File(dir(context), "$nowMs.csv").apply { writeText(XctLink.LOG_HEADER) }

    /** Every reading kept between [fromMs] and [toMs]. Files are named by their start, so later ones are skipped unread. */
    fun between(context: Context, fromMs: Long, toMs: Long): List<PulsePoint> {
        val out = ArrayList<PulsePoint>()
        dir(context).listFiles()?.forEach { f ->
            val start = f.name.substringBefore('.').toLongOrNull() ?: return@forEach
            if (start > toMs + SLACK_MS) return@forEach
            if (f.lastModified() in 1 until fromMs - SLACK_MS) return@forEach
            runCatching { out += XctLink.parseLog(f.readText()).filter { it.t in (fromMs - SLACK_MS)..(toMs + SLACK_MS) } }
        }
        return out.sortedBy { it.t }
    }

    fun tidy(context: Context, nowMs: Long) {
        dir(context).listFiles()?.forEach { f -> if (f.lastModified() in 1 until nowMs - KEEP_MS) f.delete() }
    }
}

object XctPickup {
    /** Most files and folder levels walked, so a whole phone picked by mistake still ends. */
    private const val MAX_FILES = 5_000
    private const val MAX_DEPTH = 4
    private val lock = Any()

    /** A flight picked up while the app was not looking: opened once the app shows. */
    val toOpen = MutableStateFlow<String?>(null)

    /** Every file in the picked folder and its sub-folders, or null when the folder cannot be read any more. */
    fun list(context: Context, tree: Uri): List<XctFile>? {
        val resolver = context.contentResolver
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val out = ArrayList<XctFile>()
        fun walk(docId: String, depth: Int): Boolean {
            if (depth > MAX_DEPTH || out.size >= MAX_FILES) return true
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            val sub = ArrayList<String>()
            val cur = resolver.query(children, cols, null, null, null) ?: return false
            cur.use {
                while (it.moveToNext() && out.size < MAX_FILES) {
                    val id = it.getString(0) ?: continue
                    val name = it.getString(1) ?: ""
                    if (it.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) sub += id
                    else if (XctLink.isIgc(name)) out += XctFile(id, name, if (it.isNull(3)) 0L else it.getLong(3), if (it.isNull(4)) 0L else it.getLong(4))
                }
            }
            sub.forEach { s -> walk(s, depth + 1) }
            return true
        }
        return try {
            if (walk(DocumentsContract.getTreeDocumentId(tree), 0)) out else null
        } catch (e: Exception) { null }
    }

    /**
     * Looks into the linked folder and brings in the flights not read before, with the pulse kept for them.
     * Blocking: call on IO. One look at a time; a second caller waits and then finds nothing new. Null when no
     * folder is linked.
     */
    fun check(context: Context, app: String, nowMs: Long = System.currentTimeMillis(), onProgress: (Int, Int) -> Unit = { _, _ -> }): XctCheck? {
        val c = context.applicationContext
        XctStore.load(c)
        Settings.load(c)
        synchronized(lock) {
            val st = XctStore.state.value
            if (!st.linked) return null
            val tree = Uri.parse(st.folder)
            val files = list(c, tree)
            if (files == null) {
                XctStore.update(c) { it.copy(checkedMs = nowMs, reachable = false) }
                return XctCheck(emptyList(), 0, false)
            }
            val seen = XctStore.seen(c)
            val fresh = XctLink.fresh(files, seen, nowMs)
            val all = if (fresh.isEmpty()) emptyList() else {
                val sources = fresh.map { f ->
                    ImportSource(f.name) { c.contentResolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, f.id))!! }
                }
                FlightImport.run(
                    sources, ImportStore.flights(c), ImportStore.tmp(c, "xctrack"), Settings.state.value.wing, app,
                    enrich = { p -> XctLink.withPulse(p, XctPulseLog.between(c, p.samples.first().t, p.samples.last().t)) },
                    // XCTrack saves the file again and again in flight: one whose last fix is this fresh is still growing.
                    accept = { p -> nowMs - p.samples.last().t >= XctLink.SETTLE_MS },
                    onProgress = onProgress
                )
            }
            // A file still being written, or one that could not be opened, is tried again at the next look.
            fun later(i: ImportItem) = i.outcome == ImportOutcome.UNREADABLE && (i.reason == FlightImport.STILL_WRITTEN || i.reason == openFailed)
            val done = fresh.zip(all).filter { (_, i) -> !later(i) }.map { it.first.key }
            if (done.isNotEmpty()) XctStore.saveSeen(c, XctLink.remember(seen, done))
            val items = all.filter { it.reason != FlightImport.STILL_WRITTEN }
            val imported = items.count { it.outcome == ImportOutcome.IMPORTED }
            XctStore.update(c) {
                it.copy(checkedMs = nowMs, reachable = true, lastResult = if (items.isEmpty()) it.lastResult else "$imported/${items.size}")
            }
            if (imported > 0) FlightStore.changed()
            XctPulseLog.tidy(c, nowMs)
            return XctCheck(items, files.size, true)
        }
    }

    private val openFailed: String get() = com.paraglidingatlas.garud.l10n.tr("Could not open the file.")
}
