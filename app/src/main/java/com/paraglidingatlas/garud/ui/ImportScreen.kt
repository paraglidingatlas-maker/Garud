package com.paraglidingatlas.garud.ui

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.FlightImport
import com.paraglidingatlas.garud.data.ImportItem
import com.paraglidingatlas.garud.data.ImportOutcome
import com.paraglidingatlas.garud.data.ImportSource
import com.paraglidingatlas.garud.data.ImportStore
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Wing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

// Wave 5, R5: import IGC files from another vario or app.

/** Where an import is. */
sealed class ImportPhase {
    data object Idle : ImportPhase()
    data object Looking : ImportPhase()
    data class Running(val done: Int, val total: Int) : ImportPhase()
    data class Done(val items: List<ImportItem>) : ImportPhase()
}

@Composable
fun ImportScreen(onBack: () -> Unit, onOpen: (String) -> Unit, onXcTrack: () -> Unit = {}) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf<ImportPhase>(ImportPhase.Idle) }
    // Imported flights whose glider did not match the wing: asked once whether they count for it.
    var ask by remember { mutableStateOf<List<String>>(emptyList()) }

    fun start(find: (Context) -> List<ImportSource>) {
        if (phase is ImportPhase.Looking || phase is ImportPhase.Running) return
        phase = ImportPhase.Looking
        val wing = prefs.wing
        scope.launch {
            val items = withContext(Dispatchers.IO) {
                val sources = runCatching { find(context) }.getOrDefault(emptyList())
                FlightImport.run(
                    sources, ImportStore.flights(context), ImportStore.tmp(context, "import"), wing, appVersion(context)
                ) { d, t -> ensureActive(); phase = ImportPhase.Running(d, t) }
            }
            phase = ImportPhase.Done(items)
            com.paraglidingatlas.garud.data.FlightStore.changed() // G0: the game looks at the new flights
            ask = if (wing.generic) emptyList()
            else items.filter { it.outcome == ImportOutcome.IMPORTED && !it.wingMatched }.mapNotNull { it.id }
        }
    }

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) start { c -> uris.map { u -> ImportSource(displayName(c, u)) { c.contentResolver.openInputStream(u)!! } } }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) start { c -> igcFilesIn(c, uri) }
    }

    ImportContent(
        phase = phase, wing = prefs.wing,
        onFiles = { runCatching { pickFiles.launch(arrayOf("*/*")) } },
        onFolder = { runCatching { pickFolder.launch(null) } },
        onOpen = onOpen, onBack = onBack, onXcTrack = onXcTrack
    )

    if (ask.isNotEmpty()) {
        val n = ask.size
        BentoConfirm(
            title = tr("Count {0} for {1}?", if (n == 1) tr("this flight") else tr("these flights"), prefs.wing.name),
            text = (if (n == 1) tr("One imported flight names another glider, or none. ") else tr("{0} imported flights name another glider, or none. ", n)) +
                tr("Counted flights add to this wing's hours in the gear log, whatever their date. ") +
                tr("Leave out flights already in \"Hours before Garud\" in Settings, or they count twice."),
            confirm = if (n == 1) tr("Count it") else tr("Count them"),
            dismiss = "No",
            onConfirm = {
                val ids = ask
                val wing = prefs.wing
                ask = emptyList()
                scope.launch(Dispatchers.IO) { runCatching { FlightImport.countFor(ImportStore.flights(context), ids, wing) } }
            },
            onDismiss = { ask = emptyList() }
        )
    }
}

/** The import layout, apart from file picking, so it can be checked without a phone. */
@Composable
fun ImportContent(
    phase: ImportPhase, wing: Wing, onFiles: () -> Unit, onFolder: () -> Unit, onOpen: (String) -> Unit, onBack: () -> Unit,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(), onXcTrack: (() -> Unit)? = null
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Logbook"), tr("Import flights"), onBack)
        Spacer(Modifier.height(2.dp))
        when (phase) {
            ImportPhase.Idle -> {
                BTile(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Kicker(tr("IGC files from your vario or app"))
                        Body(tr("XCTrack, SeeYou Navigator, Flymaster and most other varios write IGC files. Each one becomes a flight ") +
                            tr("in your logbook, with thermals, airtime and score. The original file is kept as it is."), c.tx, 14.sp)
                        Body(tr("Imported flights have no pulse. Flights already in the logbook are skipped."), c.mu, 13.sp)
                    }
                }
                WidePill(tr("Choose IGC files"), onFiles, strong = true)
                WidePill(tr("Choose a folder"), onFolder)
                Body(tr("A folder is searched with its sub-folders for files ending in .igc."), c.mu, 12.sp)
                if (onXcTrack != null) { // Strategy step 1
                    WidePill(tr("Fly with XCTrack"), onXcTrack)
                    Body(tr("Garud can bring XCTrack's flights in by itself after each landing."), c.mu, 12.sp)
                }
            }
            ImportPhase.Looking -> BTile(Modifier.fillMaxWidth()) { Body(tr("Looking for IGC files…"), c.tx) }
            is ImportPhase.Running -> BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
                Column {
                    Kicker(tr("Importing"), Color(0xFF9BA3AF))
                    Big("${minOf(phase.done + 1, phase.total)} of ${phase.total}", 40.sp, Color.White)
                    Spacer(Modifier.height(10.dp))
                    ProgressBar(if (phase.total == 0) 1f else phase.done.toFloat() / phase.total)
                }
            }
            is ImportPhase.Done -> ImportResult(phase.items, wing, onOpen, onFiles, onFolder, onBack)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ProgressBar(f: Float) {
    val c = LocalBento.current
    Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x33FFFFFF))) {
        if (f > 0f) Spacer(Modifier.weight(f.coerceIn(0.001f, 1f)).height(8.dp).background(c.orange))
        if (f < 1f) Spacer(Modifier.weight((1f - f).coerceIn(0.001f, 1f)))
    }
}

@Composable
private fun ImportResult(
    items: List<ImportItem>, wing: Wing, onOpen: (String) -> Unit, onFiles: () -> Unit, onFolder: () -> Unit, onBack: () -> Unit
) {
    val c = LocalBento.current
    val imported = items.filter { it.outcome == ImportOutcome.IMPORTED }
    val dup = items.filter { it.outcome == ImportOutcome.DUPLICATE }
    val bad = items.filter { it.outcome == ImportOutcome.UNREADABLE }
    BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
        Column {
            Kicker(if (items.isEmpty()) tr("Nothing found") else tr("Done"), Color(0xFF9BA3AF))
            Big(if (imported.size == 1) tr("1 flight imported") else tr("{0} flights imported", imported.size), 32.sp, Color.White)
            Spacer(Modifier.height(6.dp))
            Body(
                listOfNotNull(
                    dup.size.takeIf { it > 0 }?.let { tr("{0} already in the logbook", it) },
                    bad.size.takeIf { it > 0 }?.let { tr("{0} not readable", it) }
                ).joinToString(" · ").ifEmpty { if (items.isEmpty()) tr("No IGC files were found there.") else tr("Every file read.") },
                Color(0xFFC9CED6), 14.sp
            )
        }
    }
    val matched = imported.count { it.wingMatched }
    if (matched > 0) Body(tr("{0} for {1}: its glider type matches. ", if (matched == 1) tr("1 flight counts") else tr("{0} flights count", matched), wing.name) +
        tr("If they are already in \"Hours before Garud\", lower that in Settings so they do not count twice."), c.mu, 13.sp)
    if (imported.isNotEmpty()) Group(tr("Imported"), imported, c.ok, onOpen)
    if (dup.isNotEmpty()) Group(tr("Already in the logbook"), dup, c.mu, onOpen)
    if (bad.isNotEmpty()) Group(tr("Not readable"), bad, c.pulse, null)
    WidePill(tr("Import more files"), onFiles)
    WidePill(tr("Import a folder"), onFolder)
    WidePill(tr("Done"), onBack, strong = true)
}

private const val SHOWN = 100

@Composable
private fun Group(title: String, items: List<ImportItem>, dot: Color, onOpen: ((String) -> Unit)?) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kicker("$title · ${items.size}")
            items.take(SHOWN).forEach { item ->
                val id = item.id
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .then(if (onOpen != null && id != null) Modifier.clickable(role = Role.Button) { onOpen(id) } else Modifier)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(Modifier.width(8.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(dot))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.name, color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val line = item.reason ?: listOfNotNull(item.startMs?.let { formatDate(it) }, item.glider.ifBlank { null }).joinToString(" · ")
                        if (line.isNotEmpty()) Kicker(line)
                    }
                    if (onOpen != null && id != null) Text("›", color = c.mu, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (items.size > SHOWN) Kicker(tr("and {0} more", items.size - SHOWN))
        }
    }
}

// ---------- files on the phone ----------

private fun appVersion(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
} catch (e: Exception) { "" }

private fun displayName(context: Context, uri: Uri): String = try {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cur ->
        if (cur.moveToFirst()) cur.getString(0) else null
    }
} catch (e: Exception) { null } ?: (uri.lastPathSegment?.substringAfterLast('/') ?: "file.igc")

/** Most files and folder levels a folder import walks, so a whole phone picked by mistake still ends. */
private const val MAX_FILES = 5_000
private const val MAX_DEPTH = 8

/** Every file ending in .igc (any case) in the picked folder and its sub-folders. Blocking: on IO. */
private fun igcFilesIn(context: Context, tree: Uri): List<ImportSource> {
    val out = ArrayList<ImportSource>()
    val resolver = context.contentResolver
    val cols = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE
    )
    fun walk(docId: String, depth: Int) {
        if (depth > MAX_DEPTH || out.size >= MAX_FILES) return
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val sub = ArrayList<String>()
        resolver.query(children, cols, null, null, null)?.use { cur ->
            while (cur.moveToNext() && out.size < MAX_FILES) {
                val id = cur.getString(0) ?: continue
                val name = cur.getString(1) ?: ""
                val mime = cur.getString(2) ?: ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) sub += id
                else if (name.lowercase(Locale.ROOT).endsWith(".igc")) {
                    val doc = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    out += ImportSource(name) { resolver.openInputStream(doc)!! }
                }
            }
        }
        sub.forEach { walk(it, depth + 1) }
    }
    walk(DocumentsContract.getTreeDocumentId(tree), 0)
    return out.sortedBy { it.name.lowercase(Locale.ROOT) }
}
