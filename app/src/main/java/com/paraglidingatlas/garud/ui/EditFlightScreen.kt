package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Logbook
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.SiteStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.paraglidingatlas.garud.l10n.tr

/** What the edit screen needs, read on IO. */
private class EditData(val entry: LogbookEntry, val sites: List<String>, val wings: List<String>, val cut: CutData? = null)

/** G0, E4: the whole recording (the cut left out of it), for the cut tile. Reads files. */
private fun cutData(context: android.content.Context, id: String): CutData? = runCatching {
    val dir = FlightStore.dir(context, id)
    val all = com.paraglidingatlas.garud.data.FlightFiles.allSamplesOf(dir)
    val events = com.paraglidingatlas.garud.data.FlightFiles.parseEvents(java.io.File(dir, com.paraglidingatlas.garud.data.FlightFiles.EVENTS).takeIf { it.exists() }?.readText() ?: "")
    val landing = events.filterIsInstance<com.paraglidingatlas.garud.data.FlightEvent.Landing>().maxOfOrNull { it.t }
    CutData(all.map { it.t }, all.map { (it.baroAlt ?: it.gpsAlt).toFloat() }, landing,
        com.paraglidingatlas.garud.data.FlightFiles.readCut(dir)?.cutMs)
}.getOrNull()

/**
 * Wave 5, R7: the site, wing and notes of one flight. Suggestions: sites and places near the take-off, the current
 * wing and wings from past flights. Saved into the flight's notes.json with [FlightStore.updateNotes].
 */
@Composable
fun EditFlightScreen(id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<EditData?>(null) }
    var missing by remember { mutableStateOf(false) }
    var reload by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(id, reload) {
        val d = withContext(Dispatchers.IO) {
            val all = LogbookIndex.load(context)
            val e = all.firstOrNull { it.id == id } ?: return@withContext null
            val sites = SiteStore.load(context)?.sites.orEmpty()
            val near = if (e.lat != null && e.lon != null) Logbook.nearbyNames(e.lat, e.lon, sites, Places.all.value) else emptyList()
            val current = prefs.wing.takeIf { !it.generic }?.name
            EditData(e, near, (listOfNotNull(current) + Logbook.wings(all)).distinctBy { it.lowercase() }.take(6), cutData(context, id))
        }
        if (d == null) missing = true else data = d
    }
    EditFlightContent(
        data?.entry, missing, data?.sites.orEmpty(), data?.wings.orEmpty(), onBack,
        onSave = { site, wing, text, tandem ->
            scope.launch {
                withContext(Dispatchers.IO) {
                    FlightStore.updateNotes(context, id) { it.copy(site = site.trim(), wingName = wing.trim(), text = text.trim(), tandem = tandem) }
                    LogbookIndex.forget(id)
                }
                onBack()
            }
        },
        cut = data?.cut,
        // G0, E4
        onCut = { t -> scope.launch { withContext(Dispatchers.IO) { FlightStore.cut(context, id, t) }; reload++ } },
        onUndoCut = { scope.launch { withContext(Dispatchers.IO) { FlightStore.uncut(context, id) }; reload++ } }
    )
}

/** The edit layout, apart from loading and saving, so it can be checked without a phone. */
@Composable
fun EditFlightContent(
    entry: LogbookEntry?, missing: Boolean, siteSuggestions: List<String>, wingSuggestions: List<String>,
    onBack: () -> Unit, onSave: (site: String, wing: String, text: String, tandem: Boolean) -> Unit,
    cut: CutData? = null, onCut: (Long) -> Unit = {}, onUndoCut: () -> Unit = {} // G0, E4
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(entry?.let { formatDate(it.startMs) } ?: tr("Logbook"), tr("Edit flight"), onBack)
        Spacer(Modifier.height(2.dp))
        if (missing) {
            BTile(Modifier.fillMaxWidth()) { Body(tr("This flight could not be opened."), c.tx) }
            return@Column
        }
        if (entry == null) {
            Body(tr("Loading…"), c.mu)
            return@Column
        }
        var site by remember(entry.id) { mutableStateOf(entry.site) }
        var wing by remember(entry.id) { mutableStateOf(entry.wing) }
        var text by remember(entry.id) { mutableStateOf(entry.text) }
        var tandem by remember(entry.id) { mutableStateOf(entry.tandem) } // Step 10

        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BentoField(tr("Site"), site, { site = it.take(80) }, tr("e.g. Kerio View"), onTile = true)
                if (siteSuggestions.isNotEmpty()) {
                    Kicker(tr("Nearest"))
                    Suggestions(siteSuggestions, site) { site = it }
                }
            }
        }
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BentoField(tr("Wing"), wing, { wing = it.take(80) }, tr("e.g. Advance Iota 2 26"), onTile = true)
                if (wingSuggestions.isNotEmpty()) {
                    Kicker(tr("Your wings"))
                    Suggestions(wingSuggestions, wing) { wing = it }
                }
                if (!entry.imported) Kicker(tr("Also used as the glider in the IGC file you share."))
            }
        }
        // Step 10: a tandem flight.
        BTile(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).clickable { tandem = !tandem }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Tandem flight"), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                    Kicker(if (tandem) tr("Yes: flown with a passenger") else tr("No: tap if you flew with a passenger"))
                }
                Text(if (tandem) "✓" else "", color = c.ok, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            }
        }
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Kicker(tr("Notes"))
                Box(Modifier.fillMaxWidth().heightIn(min = 120.dp).clip(RoundedCornerShape(16.dp)).background(c.bg).padding(14.dp)) {
                    if (text.isEmpty()) Text(tr("Conditions, what went well, what to work on"), color = c.mu.copy(alpha = 0.7f),
                        fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
                    BasicTextField(
                        text, { text = it.take(4000) },
                        textStyle = TextStyle(color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight),
                        cursorBrush = SolidColor(c.orange), modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        WidePill(tr("Save"), { onSave(site, wing, text, tandem) }, strong = true)
        if (cut != null && !entry.sample) CutRecordingTile(cut, onCut, onUndoCut) // G0, E4
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Suggestions(names: List<String>, current: String, onPick: (String) -> Unit) {
    val c = LocalBento.current
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEach { n ->
            val on = n.equals(current.trim(), ignoreCase = true)
            Box(
                Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) c.tx else c.bg)
                    .clickable(role = Role.Button) { onPick(n) }.padding(horizontal = 14.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(n, color = if (on) c.bg else c.tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1)
            }
        }
    }
}
