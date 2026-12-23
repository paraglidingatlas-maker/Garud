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
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Moments
import com.paraglidingatlas.garud.data.Stress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.osmdroid.util.GeoPoint
import kotlin.math.roundToInt

/** One of the tensest moments from the debrief, at [tMs]: the minutes around it, as in the finding view. */
@Composable
fun MomentScreen(id: String, tMs: Long, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val context = LocalContext.current
    var flight by remember { mutableStateOf<Flight?>(null) }
    var body by remember { mutableStateOf<FlightBody?>(null) }
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        val loaded = withContext(Dispatchers.IO) {
            FlightStore.load(context, id)?.takeIf { it.samples.isNotEmpty() }?.let { it to loadFlightBody(context, it) }
        }
        if (loaded == null) missing = true else { body = loaded.second; flight = loaded.first }
    }
    MomentContent(flight, body, missing, tMs, onBack, onOpen)
}

/** The layout, apart from loading, so it can be checked without a phone. */
@Composable
fun MomentContent(
    flight: Flight?, body: FlightBody?, missing: Boolean, tMs: Long, onBack: () -> Unit, onOpen: (Long) -> Unit,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState()
) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val moments = body?.stress?.moments ?: emptyList()
    val n = moments.indexOfFirst { it.tMs == tMs }
    val m = moments.getOrNull(n)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(if (m != null) "Tense moment ${n + 1} of ${moments.size}" else "Debrief", "Tense moment", onBack)
        Spacer(Modifier.height(2.dp))
        val f = flight
        if (missing) {
            BTile(Modifier.fillMaxWidth()) { Body("This moment could not be opened.", c.tx) }
            WidePill("Back to debrief", onBack, strong = true)
            return@Column
        }
        if (f == null) { Body("Loading…", c.mu); return@Column }

        val s = f.samples
        val t0 = s.first().t
        val i = remember(f, tMs) { Moments.indexAt(s, (tMs - t0) / 1000) }
        val win = remember(f, tMs) { Moments.window(s, i) }
        val mark = listOf(Moments.fraction(s, win, i))
        val label = listOf(if (m != null) "${n + 1}" else "•")
        val at = remember(f, tMs) { Moments.at(s, i) }
        val stress = body?.stress
        val level = stress?.index?.getOrNull(i)

        BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker("${formatDuration(at.elapsedS)} into the flight", c.softTx)
                val phase = Stress.phaseAt(s, f.events, i)
                Body(
                    "${phase.replaceFirstChar { it.uppercase() }}, pulse ${at.hr ?: "—"} bpm" +
                        (level?.let { ", stress from pulse ${(it * 100).roundToInt()} of 100" } ?: "") + ".",
                    c.tx, 16.sp, FontWeight.SemiBold
                )
                stress?.let { Kicker("StressConfidence ${it.confidence.label} · ${Stress.baselineText(it.baseline)}", c.softTx) }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("Altitude", u.alt(at.altM), u.alt, c.sky, Modifier.weight(1f))
            Stat("Climb", u.climb(at.climb), u.climb, if (at.climb >= 0.3f) c.ok else c.tx, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("Ground speed", u.speed(at.speedMs.toDouble()), u.speed, c.tx, Modifier.weight(1f))
            Stat("Pulse", at.hr?.toString() ?: "—", "bpm", c.pulse, Modifier.weight(1f))
        }

        // Four minutes around the moment, altitude coloured by stress.
        val part = remember(f, tMs) { s.subList(win.first, win.last + 1) }
        val minutes = ((s[win.last].t - s[win.first].t) / 60_000.0).roundToInt()
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("$minutes minutes around it", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                Kicker("Altitude")
                val idx = stress?.index?.subList(win.first, win.last + 1)
                if (idx != null) {
                    StressLineChart(part.map { it.gpsAlt.toFloat() }, idx, "Altitude around the moment, coloured by stress", mark, 84.dp, label)
                    StressLegend(Modifier.fillMaxWidth())
                } else BentoChart(part.map { it.gpsAlt.toFloat() }, c.sky, "Altitude around the moment", mark, 84.dp, label)
                Kicker("Climb")
                BentoChart(part.map { it.vario }, c.ok, "Climb around the moment", mark, 70.dp, label)
                Kicker("Pulse")
                BentoChart(part.map { it.hr?.toFloat() }, c.pulse, "Pulse around the moment", mark, 70.dp, label)
                Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                    Kicker(formatDuration((s[win.first].t - t0) / 1000), modifier = Modifier.weight(1f))
                    Kicker(formatDuration((s[win.last].t - t0) / 1000))
                }
            }
        }

        // Where it happened.
        val (path, cols) = remember(f, stress) { stressPath(f, stress) }
        val here = GeoPoint(s[i].lat, s[i].lon)
        BTile(Modifier.fillMaxWidth().height(240.dp), pad = 0.dp) {
            FlightMap(
                MapMarks(path = path, me = here, takeoff = GeoPoint(s.first().lat, s.first().lon), pathColors = cols),
                Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)), follow = false, zoom = 15.0, centre = here
            )
        }

        if (m != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Step("‹ Previous", n > 0, Modifier.weight(1f)) { onOpen(moments[n - 1].tMs) }
            Step("Next ›", n < moments.lastIndex, Modifier.weight(1f)) { onOpen(moments[n + 1].tMs) }
        }
        WidePill("Back to debrief", onBack)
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
private fun Step(text: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        modifier.height(54.dp).clip(RoundedCornerShape(18.dp)).background(if (enabled) c.orange else c.tile)
            .then(if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) Color.White else c.mu.copy(alpha = 0.6f), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
    }
}
