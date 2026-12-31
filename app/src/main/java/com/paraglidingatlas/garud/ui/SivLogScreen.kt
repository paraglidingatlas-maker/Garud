package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.LoggedManoeuvre
import com.paraglidingatlas.garud.data.ManoeuvreStore
import com.paraglidingatlas.garud.data.SivLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

/** Wave 7, 7.5: the SIV and manoeuvre log over all flights. Each entry opens that flight's manoeuvres. */
@Composable
fun SivLogScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    var all by remember { mutableStateOf<List<LoggedManoeuvre>?>(null) }
    LaunchedEffect(Unit) { all = withContext(Dispatchers.IO) { ManoeuvreStore.allTags(context, includeSamples = true) } }
    SivLogContent(all, onBack, onOpen)
}

/** The layout, apart from loading, so it can be checked without a phone. */
@Composable
fun SivLogContent(
    all: List<LoggedManoeuvre>?, onBack: () -> Unit, onOpen: (String) -> Unit,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState()
) {
    val c = LocalBento.current
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Manoeuvres"), tr("SIV log"), onBack)
        Spacer(Modifier.height(2.dp))
        if (all == null) { Body(tr("Loading…"), c.mu); return@Column }
        val log = remember(all) { SivLog.of(all) }
        if (log.entries.isEmpty()) {
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Body(tr("Nothing logged yet. Open a flight's debrief, then Manoeuvres, to tag big ears, spirals, collapses, ") +
                    tr("a reserve throw and more. Garud suggests some by itself; you confirm them."), c.tx, 15.sp)
            }
            return@Column
        }
        if (log.samplesOnly) Body(tr("Only sample flights have tags so far. They are invented and are left out once you log your own."), c.mu, 13.sp)

        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Row {
                Column(Modifier.weight(1f)) { Kicker(tr("Logged"), Color(0xFF9BA3AF)); ValueUnit("${log.entries.size}", "", 44.sp, Color.White) }
                Column(Modifier.weight(1f)) { Kicker(tr("Flights"), Color(0xFF9BA3AF)); ValueUnit("${log.flights}", "", 44.sp, Color.White) }
                Column(Modifier.weight(1f)) { Kicker(tr("SIV course flights"), Color(0xFF9BA3AF)); ValueUnit("${log.sivFlights}", "", 44.sp, c.lime) }
            }
        }

        // Counts by type, with the last time done.
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("By manoeuvre"), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                log.byType.forEach { row ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.type.label, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                        Kicker(tr("last {0}", day(row.lastMs)))
                        Spacer(Modifier.width(12.dp))
                        Text("${row.count}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                    }
                }
            }
        }

        // Flights, newest first, each opening its manoeuvres.
        Kicker(tr("Flights"))
        log.byFlight.forEach { fl ->
            BTile(Modifier.fillMaxWidth(), onClick = { onOpen(fl.flightId) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(formatDate(fl.startMs), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                            if (fl.sivCourse) { Spacer(Modifier.width(8.dp)); Mark(tr("SIV course"), c.ok) }
                            if (fl.sample) { Spacer(Modifier.width(8.dp)); Mark(tr("Sample"), c.mu) }
                        }
                        Body(fl.titles.joinToString(", "), c.mu, 14.sp)
                    }
                    Text("›", color = c.mu, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Mark(text: String, color: Color) {
    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 3.dp))
}

private fun day(ms: Long): String = SimpleDateFormat("d MMM yyyy", com.paraglidingatlas.garud.data.Lang.locale).format(Date(ms))
