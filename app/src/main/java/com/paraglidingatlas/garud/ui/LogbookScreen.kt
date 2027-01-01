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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.Logbook
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.LogbookFilter
import com.paraglidingatlas.garud.data.LogbookIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 5, R7: every flight, with a search box, filters (year, site, wing, with pulse, samples) and totals for what
 * is shown. The list is read once on IO; searching and filtering run in memory.
 */
@Composable
fun LogbookScreen(onBack: () -> Unit, onOpen: (String) -> Unit, onEdit: (String) -> Unit, onImport: () -> Unit, onScreen: (Screen) -> Unit = {}) {
    val context = LocalContext.current
    // Read again when the logbook changes under the screen (the demo flights arrive in the background).
    val changes by com.paraglidingatlas.garud.data.FlightStore.changes.collectAsStateWithLifecycle()
    val entries by produceState<List<LogbookEntry>?>(null, changes) {
        value = withContext(Dispatchers.IO) { LogbookIndex.load(context) }
    }
    LogbookContent(entries, onBack, onOpen, onEdit, onImport, onScreen)
}

/** The logbook layout, apart from loading, so it can be checked without a phone. */
@Composable
fun LogbookContent(
    entries: List<LogbookEntry>?, onBack: () -> Unit, onOpen: (String) -> Unit, onEdit: (String) -> Unit, onImport: () -> Unit,
    onScreen: (Screen) -> Unit = {} // Pack C
) {
    val c = LocalBento.current
    val u = LocalUnits.current
    var query by rememberSaveable { mutableStateOf("") }
    var year by rememberSaveable { mutableStateOf<Int?>(null) }
    var site by rememberSaveable { mutableStateOf<String?>(null) }
    var wing by rememberSaveable { mutableStateOf<String?>(null) }
    var pulse by rememberSaveable { mutableStateOf(false) }
    var samples by rememberSaveable { mutableStateOf(true) }
    val all = entries.orEmpty()
    val filter = LogbookFilter(query, year, site, wing, pulse, samples)
    val shown = remember(all, filter) { Logbook.filter(all, filter) }
    val totals = remember(shown) { Logbook.totals(shown) }
    val years = remember(all) { Logbook.years(all) }
    val sites = remember(all) { Logbook.sites(all) }
    val wings = remember(all) { Logbook.wings(all) }
    val anySamples = remember(all) { all.any { it.sample } }
    val anyPulse = remember(all) { all.any { it.avgHr != null } }

    LazyColumn(Modifier.fillMaxSize().background(c.bg).padding(horizontal = 16.dp)) {
        item {
            Spacer(Modifier.height(12.dp))
            ScreenHeader(tr("Garud"), tr("Logbook"), onBack) { Pill(tr("Import"), onImport, strong = true) }
            Spacer(Modifier.height(12.dp))
        }
        if (entries == null) {
            item { Body(tr("Loading…"), c.mu) }
            return@LazyColumn
        }
        if (all.isEmpty()) {
            item {
                BTile(Modifier.fillMaxWidth()) {
                    Body(tr("No flights yet. Record one, or import IGC files from your vario."), c.tx)
                }
            }
            return@LazyColumn
        }
        item { BentoField(tr("Search"), query, { query = it }, tr("Site, wing, note or date"), modifier = Modifier.padding(bottom = 10.dp)) }
        item {
            Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (years.size > 1) ChipRow(listOf(tr("All years")) + years.map { "$it" }, years.indexOf(year) + 1) { i ->
                    year = if (i == 0) null else years[i - 1]
                }
                if (sites.size > 1) ChipRow(listOf(tr("All sites")) + sites, sites.indexOf(site) + 1) { i ->
                    site = if (i == 0) null else sites[i - 1]
                }
                if (wings.size > 1) ChipRow(listOf(tr("All wings")) + wings, wings.indexOf(wing) + 1) { i ->
                    wing = if (i == 0) null else wings[i - 1]
                }
                if (anyPulse || anySamples) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (anyPulse) FilterChip(tr("With pulse"), pulse) { pulse = !pulse }
                    if (anySamples) FilterChip(if (samples) tr("Samples shown") else tr("Samples hidden"), samples) { samples = !samples }
                }
                // docs/specs/demo.md: whose flights the samples are.
                if (anySamples && samples) Body(tr("Flights marked Sample are demo flights: real flights by {0} ({1}), and any simulated flight you recorded. Hide them with the chip above, or remove them in Settings, Demo.",
                    com.paraglidingatlas.garud.data.DemoLibrary.PILOT, com.paraglidingatlas.garud.data.DemoLibrary.LICENCE), c.mu, 13.sp)
            }
        }
        item {
            BTile(Modifier.fillMaxWidth().padding(bottom = 10.dp), bg = c.hero, fg = c.heroTx) {
                Row {
                    TotalStat(tr("Flights"), "${totals.flights}", "", Modifier.weight(1f))
                    TotalStat(tr("Airtime"), String.format(Locale.US, "%d:%02d", totals.airtimeS / 3600, (totals.airtimeS % 3600) / 60), "h", Modifier.weight(1f))
                    TotalStat(tr("Distance"), u.dist(totals.distanceKm * 1000), u.dist, Modifier.weight(1.2f))
                }
            }
        }
        // Pack C: the look back at the logbook.
        item {
            Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(tr("Bests and sites"), { onScreen(Screen.Bests) }, Modifier.weight(1f))
                Pill(tr("Year in the Air"), { onScreen(Screen.Year(year ?: 0)) }, Modifier.weight(1f))
            }
        }
        if (shown.isEmpty()) item { Body(tr("No flights match."), c.mu) }
        else itemsIndexed(shown, key = { _, e -> e.id }) { i, e ->
            // One rounded tile made of lazy rows: only the first and last have round corners.
            val top = if (i == 0) 22.dp else 0.dp
            val bottom = if (i == shown.lastIndex) 22.dp else 0.dp
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom)).background(c.tile)) {
                LogbookRow(e, onClick = { onOpen(e.id) }, onEdit = { onEdit(e.id) })
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun TotalStat(label: String, value: String, unit: String, modifier: Modifier) {
    Column(modifier) {
        Kicker(label, Color(0xFF9BA3AF))
        ValueUnit(value, unit, 26.sp, Color.White, Color(0xFF9BA3AF))
    }
}

/** One choice of several, scrolled sideways. [selected] 0 is the "All" chip. */
@Composable
private fun ChipRow(labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, l -> FilterChip(l, i == selected.coerceAtLeast(0)) { onPick(i) } }
    }
}

@Composable
private fun FilterChip(text: String, on: Boolean, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) c.tx else c.tile)
            .clickable(role = Role.Checkbox, onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (on) c.bg else c.tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1)
    }
}
