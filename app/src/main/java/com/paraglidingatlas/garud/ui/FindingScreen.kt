package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.Findings
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Moments
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.osmdroid.util.GeoPoint
import com.paraglidingatlas.garud.l10n.tr

/** One finding from the debrief, shown at its moment: the minutes around it on charts and the map. */
@Composable
fun FindingScreen(id: String, index: Int, onBack: () -> Unit, onOpen: (Int) -> Unit) {
    val context = LocalContext.current
    var flight by remember { mutableStateOf<Flight?>(null) }
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        val f = withContext(Dispatchers.IO) { FlightStore.load(context, id) }
        if (f == null || f.samples.isEmpty()) missing = true else flight = f
    }
    FindingContent(flight, missing, index, onBack, onOpen)
}

/** The layout, apart from loading, so it can be checked without a phone. */
@Composable
fun FindingContent(
    flight: Flight?, missing: Boolean, index: Int, onBack: () -> Unit, onOpen: (Int) -> Unit,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState()
) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val findings = remember(flight) { flight?.let { Findings.of(it) } ?: emptyList() }
    val finding = findings.getOrNull(index)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(if (finding != null) tr("Finding {0} of {1}", index + 1, findings.size) else tr("Debrief"), finding?.title ?: tr("Finding"), onBack)
        Spacer(Modifier.height(2.dp))
        val f = flight
        if (missing || (f != null && finding == null)) {
            BTile(Modifier.fillMaxWidth()) { Body(tr("This finding could not be opened."), c.tx) }
            WidePill(tr("Back to debrief"), onBack, strong = true)
            return@Column
        }
        if (f == null || finding == null) { Body(tr("Loading…"), c.mu); return@Column }

        val s = f.samples
        val i = remember(f, index) { Moments.indexAt(s, finding.atS) }
        val win = remember(f, index) { Moments.window(s, i) }
        val mark = listOf(Moments.fraction(s, win, i))
        val label = listOf("${index + 1}")
        val at = remember(f, index) { Moments.at(s, i) }
        val hasPulse = remember(f) { s.count { it.hr != null } >= 10 }

        BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(tr("{0} into the flight", formatDuration(finding.atS)), c.softTx)
                Body(finding.detail, c.tx, 16.sp, FontWeight.SemiBold)
            }
        }

        // The numbers at that moment.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat(tr("Altitude"), u.alt(at.altM), u.alt, c.sky, Modifier.weight(1f))
            Stat(tr("Climb"), u.climb(at.climb), u.climb, if (at.climb >= 0.3f) c.ok else c.tx, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat(tr("Ground speed"), u.speed(at.speedMs.toDouble()), u.speed, c.tx, Modifier.weight(1f))
            if (hasPulse) Stat(tr("Pulse"), at.hr?.toString() ?: "—", "bpm", c.pulse, Modifier.weight(1f))
            else BTile(Modifier.weight(1f).height(86.dp)) {
                Column { Kicker(tr("Pulse")); Spacer(Modifier.height(6.dp)); Body(tr("No strap on this flight"), c.mu, 15.sp, FontWeight.Bold) }
            }
        }

        // Four minutes around the moment.
        val part = remember(f, index) { s.subList(win.first, win.last + 1) }
        val minutes = ((s[win.last].t - s[win.first].t) / 60_000.0).let { Math.round(it).toInt() }
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("{0} minutes around it", minutes), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                }
                Kicker(tr("Altitude"))
                BentoChart(part.map { it.gpsAlt.toFloat() }, c.sky, tr("Altitude around the moment"), mark, 84.dp, label)
                Kicker(tr("Climb"))
                BentoChart(part.map { it.vario }, c.ok, tr("Climb around the moment"), mark, 70.dp, label)
                if (hasPulse) {
                    Kicker(tr("Pulse"))
                    BentoChart(part.map { it.hr?.toFloat() }, c.pulse, tr("Pulse around the moment"), mark, 70.dp, label)
                }
                Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                    Kicker(formatDuration((s[win.first].t - s.first().t) / 1000), modifier = Modifier.weight(1f))
                    Kicker(formatDuration((s[win.last].t - s.first().t) / 1000))
                }
            }
        }

        // Where it happened.
        val path = remember(f) {
            val step = (s.size / 1500) + 1
            s.filterIndexed { k, _ -> k % step == 0 }.map { doubleArrayOf(it.lat, it.lon) }
        }
        val here = GeoPoint(s[i].lat, s[i].lon)
        BTile(Modifier.fillMaxWidth().height(240.dp), pad = 0.dp) {
            FlightMap(
                MapMarks(path = path, me = here, takeoff = GeoPoint(s.first().lat, s.first().lon)),
                Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)), follow = false, zoom = 15.0, centre = here
            )
        }

        VoiceNoteHere(f, s[i].t)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StepButton(tr("‹ Previous"), index > 0, Modifier.weight(1f)) { onOpen(index - 1) }
            StepButton(tr("Next ›"), index < findings.lastIndex, Modifier.weight(1f)) { onOpen(index + 1) }
        }
        WidePill(tr("Back to debrief"), onBack)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Stat(label: String, value: String, unit: String, color: Color, modifier: Modifier) {
    BTile(modifier.height(86.dp)) {
        Column { Kicker(label); ValueUnit(value, unit, 32.sp, color) }
    }
}

@Composable
private fun StepButton(text: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        modifier.height(54.dp).clip(RoundedCornerShape(18.dp)).background(if (enabled) c.orange else c.tile)
            .then(if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) Color.White else c.mu.copy(alpha = 0.6f), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
    }
}
