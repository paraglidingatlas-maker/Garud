package com.paraglidingatlas.garud.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.Backup
import com.paraglidingatlas.garud.data.BackupExtras
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.ReadinessStore
import com.paraglidingatlas.garud.data.TaskStore
import com.paraglidingatlas.garud.data.ImportStore
import com.paraglidingatlas.garud.data.RestoreResult
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Sos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

// Wave 5, R6: export every flight as one zip, restore from one, and what Android's own backup keeps.

/** What the backup screen is doing. */
sealed class BackupPhase {
    data object Idle : BackupPhase()
    data class Exporting(val done: Int, val total: Int) : BackupPhase()
    data class Exported(val flights: Int, val bytes: Long) : BackupPhase()
    data class Restoring(val flights: Int) : BackupPhase()
    data class Restored(val result: RestoreResult, val settingsRestored: Boolean, val extrasText: String = "") : BackupPhase()
    data class Failed(val text: String) : BackupPhase()
}

@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf<BackupPhase>(BackupPhase.Idle) }
    var includeSamples by remember { mutableStateOf(false) }
    var restoreSettings by remember { mutableStateOf(false) }
    val busy = phase is BackupPhase.Exporting || phase is BackupPhase.Restoring

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        phase = BackupPhase.Exporting(0, 0)
        val samples = includeSamples
        scope.launch {
            phase = withContext(Dispatchers.IO) { exportTo(context, uri, samples) { d, t -> phase = BackupPhase.Exporting(d, t) } }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        phase = BackupPhase.Restoring(0)
        val withSettings = restoreSettings
        scope.launch {
            phase = withContext(Dispatchers.IO) { restoreFrom(context, uri, withSettings) { n -> phase = BackupPhase.Restoring(n) } }
        }
    }

    BackupContent(
        phase = phase, includeSamples = includeSamples, restoreSettings = restoreSettings,
        onIncludeSamples = { includeSamples = it }, onRestoreSettings = { restoreSettings = it },
        onExport = { if (!busy) runCatching { create.launch(exportName(System.currentTimeMillis())) } },
        onRestore = { if (!busy) runCatching { open.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) } },
        onBack = onBack
    )
}

/** "garud-flights-2026-12-24.zip". */
fun exportName(nowMs: Long): String = "garud-flights-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs)) + ".zip"

/** The settings and the extras (gear, places, readiness, tasks, the game's files) as the export zip carries them. Blocking. */
internal fun settingsBundle(context: Context): Pair<org.json.JSONObject, Map<String, String>> {
    val settings = Backup.settingsJson(Settings.state.value, Sos.contact.value)
    TaskStore.ensureLoaded(context)
    val extras = BackupExtras.export(storedGear(context), Places.all.value, Places.goal.value, ReadinessStore.load(context), TaskStore.saved.value) +
        runCatching { com.paraglidingatlas.garud.game.GameBackup.export(context) }.getOrDefault(emptyMap()) // G0
    return settings to extras
}

/**
 * Wave 8, 8.4: restores the settings and extras from a zip made from [settingsBundle] (the account's settings.zip),
 * like "Restore settings too". Returns what changed, for the pilot. Blocking.
 */
internal fun restoreSettingsZip(context: Context, input: java.io.InputStream): String {
    // Against an empty throwaway folder and with a small limit: a settings copy never adds flights.
    val none = ImportStore.tmp(context, "cloud-settings-none")
    val r = try {
        Backup.restore(input, none, ImportStore.tmp(context, "cloud-settings"), onlyId = "-", maxTotal = 40L * 1024 * 1024)
    } finally {
        none.deleteRecursively()
    }
    if (r.error != null) return r.error
    val done = afterRestore(context, r, withSettings = true)
    val sos = if (done.settingsRestored) r.settings?.let { Backup.sosFrom(it) } else null
    return listOf(if (done.settingsRestored) tr("Settings restored.") else tr("No settings were in the cloud copy."),
        sos?.let { tr("SOS contact is now {0}.", it.name.ifBlank { it.number }) } ?: "", done.extrasText)
        .filter { it.isNotEmpty() }.joinToString(" ")
}

private fun exportTo(context: Context, uri: Uri, samples: Boolean, progress: (Int, Int) -> Unit): BackupPhase = try {
    val (settings, extras) = settingsBundle(context)
    val out = context.contentResolver.openOutputStream(uri) ?: error("no stream")
    val r = out.use { Backup.export(ImportStore.flights(context), it, settings, samples, extras = extras, onProgress = progress) }
    BackupPhase.Exported(r.flights, r.bytes)
} catch (e: Exception) {
    BackupPhase.Failed(tr("Could not write the zip. Try another place, or free some space."))
}

private fun restoreFrom(context: Context, uri: Uri, withSettings: Boolean, progress: (Int) -> Unit): BackupPhase = try {
    val input = context.contentResolver.openInputStream(uri) ?: error("no stream")
    val r = input.use { Backup.restore(it, ImportStore.flights(context), ImportStore.tmp(context, "restore"), progress) }
    afterRestore(context, r, withSettings)
} catch (e: Exception) {
    BackupPhase.Failed(tr("Could not read that file."))
}

/** What follows reading a zip: the game's files, the logbook's listeners, and, when asked, the settings and extras. */
private fun afterRestore(context: Context, r: RestoreResult, withSettings: Boolean): BackupPhase.Restored {
    var settingsDone = false
    var extrasText = ""
    // G0: the game's files merge whatever the choice (they never replace anything); the logbook changed.
    if (r.error == null) runCatching { com.paraglidingatlas.garud.game.GameBackup.restore(context, r.extras) }
    if (r.error == null && r.added > 0) com.paraglidingatlas.garud.data.FlightStore.changed()
    if (r.error == null && withSettings) {
        r.settings?.let { o ->
            Backup.prefsFrom(o, Settings.state.value)?.let { p -> Settings.update(context) { p }; settingsDone = true }
            Backup.sosFrom(o)?.let { Sos.set(context, it) }
        }
        if (r.extras.isNotEmpty()) extrasText = restoreExtras(context, r.extras)
    }
    return BackupPhase.Restored(r, settingsDone, extrasText)
}

/** Gear, places, readiness and tasks from the zip, merged into what is on the phone. Returns what changed, for the pilot. */
private fun restoreExtras(context: Context, extras: Map<String, String>): String {
    TaskStore.ensureLoaded(context)
    val localTasks = TaskStore.saved.value
    val m = BackupExtras.merge(extras, Places.all.value, Places.goal.value, ReadinessStore.load(context), localTasks, storedGear(context))
    if (m.placesAdded > 0 || m.goalAdded) Places.restore(context, m.places, m.goal)
    m.tasks.drop(localTasks.size).forEach { TaskStore.save(context, it, makeActive = false) }
    if (m.checksAdded > 0) ReadinessStore.replace(context, m.readiness)
    val gearWritten = m.gear?.let { restoreGear(context, it) } ?: false
    return if (m.gear != null && !gearWritten) m.copy(gear = null, gearKept = true).text else m.text
}

/** The backup layout, apart from files, so it can be checked without a phone. */
@Composable
fun BackupContent(
    phase: BackupPhase, includeSamples: Boolean, restoreSettings: Boolean,
    onIncludeSamples: (Boolean) -> Unit, onRestoreSettings: (Boolean) -> Unit,
    onExport: () -> Unit, onRestore: () -> Unit, onBack: () -> Unit,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState()
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Your flights"), tr("Backup and export"), onBack)
        Spacer(Modifier.height(2.dp))

        when (phase) {
            is BackupPhase.Exporting -> StatusTile(tr("Exporting"), if (phase.total == 0) tr("Starting…") else "${minOf(phase.done + 1, phase.total)} of ${phase.total}")
            is BackupPhase.Exported -> StatusTile(tr("Saved"),
                (if (phase.flights == 1) tr("1 flight") else tr("{0} flights", phase.flights)) + " · ${sizeText(phase.bytes)}")
            is BackupPhase.Restoring -> StatusTile(tr("Restoring"), if (phase.flights == 0) tr("Reading the zip…") else tr("{0} flights read", phase.flights))
            is BackupPhase.Restored -> {
                val r = phase.result
                if (r.error != null) StatusTile(tr("Nothing restored"), r.error, warn = true)
                else StatusTile(tr("Restored"), r.text + (if (phase.settingsRestored) tr(". Settings restored.") else ".") +
                    (if (phase.extrasText.isNotEmpty()) " " + phase.extrasText else ""))
            }
            is BackupPhase.Failed -> StatusTile(tr("Not done"), phase.text, warn = true)
            BackupPhase.Idle -> {}
        }

        Heading(tr("Export all"))
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Body(tr("One zip with every flight as Garud keeps it (track, IGC, data, notes, voice notes), your settings ") +
                    tr("without keys or tokens, the gear log, saved places, readiness checks and saved tasks. ") +
                    tr("Keep it on a computer or a cloud drive."), c.tx, 14.sp)
                Toggle(tr("Include sample flights"), if (includeSamples) tr("The invented flights go in too") else tr("Left out"), includeSamples, onIncludeSamples)
            }
        }
        WidePill(tr("Export all flights"), onExport, strong = true)

        Heading(tr("Restore from a zip"))
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Body(tr("Adds the flights from a Garud zip that are not on this phone yet. A flight already here is never changed."), c.tx, 14.sp)
                Toggle(tr("Restore settings too"), if (restoreSettings) tr("Settings from the zip; places, tasks and readiness checks added, gear only if empty here") else tr("Off: settings stay as they are"),
                    restoreSettings, onRestoreSettings)
            }
        }
        WidePill(tr("Restore from a zip"), onRestore)

        Heading(tr("Android backup"))
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Body(tr("Android's own backup keeps your settings, saved places, saved tasks, the gear log and readiness checks, ") +
                    tr("and moves them to a new phone. It does not keep flights: Android allows only 25 MB per app."), c.tx, 14.sp)
                Body(tr("To keep your flights, export the zip. Live tracking links and tour groups are not backed up."), c.mu, 13.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Heading(text: String) {
    val c = LocalBento.current
    Spacer(Modifier.height(4.dp))
    Text(text, color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
}

@Composable
private fun StatusTile(kicker: String, text: String, warn: Boolean = false) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
        Column {
            Kicker(kicker, if (warn) c.orange else Color(0xFF9BA3AF))
            Spacer(Modifier.height(4.dp))
            Text(text, color = Color.White, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
        }
    }
}

private fun sizeText(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
    else -> "${(bytes / 1024).coerceAtLeast(1)} KB"
}

/** Wave 5, R5 and R6: the "Your flights" settings section, called with one line from SettingsScreen. */
@Composable
fun YourFlightsSection(onImport: () -> Unit, onBackup: () -> Unit, onXcTrack: () -> Unit = {}) {
    val c = LocalBento.current
    Spacer(Modifier.height(4.dp))
    Text(tr("Your flights"), color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Pill(tr("Import flights (IGC files)"), onImport, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        Pill(tr("Fly with XCTrack"), onXcTrack, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        Pill(tr("Backup and export"), onBackup, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        Body(tr("Bring in flights from XCTrack, SeeYou Navigator, Flymaster and other varios. Export every flight as one zip."), c.mu, 12.sp)
    }
}
