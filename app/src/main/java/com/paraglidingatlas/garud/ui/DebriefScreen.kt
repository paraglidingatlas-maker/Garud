package com.paraglidingatlas.garud.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.Findings
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DebriefScreen(id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    var flight by remember { mutableStateOf<Flight?>(null) }
    var missing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(id) {
        val f = withContext(Dispatchers.IO) { FlightStore.load(context, id) }
        if (f == null || f.samples.isEmpty()) missing = true else flight = f
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Label("Debrief", color = Accent)
        val f = flight
        if (missing) {
            Text("This flight could not be opened.", color = TextMain, fontSize = 16.sp)
            GarudButton("Back to logbook", onBack)
            return@Column
        }
        if (f == null) {
            Text("Loading…", color = TextDim, fontSize = 16.sp)
            return@Column
        }
        val s = f.summary
        Text(formatDate(s.startMs), color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        if (DemoFlights.isDemo(s.id)) {
            Text(
                "Sample flight. The track and heart rate are invented, to show what a debrief looks like.",
                color = TextDim, fontSize = 13.sp
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("Airtime", formatDuration(s.durationS), Modifier.weight(1f))
            Stat("Distance", String.format(Locale.US, "%.1f km", s.distanceKm), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("Max alt", "${formatThousands(s.maxAltM)} m", Modifier.weight(1f))
            Stat("Best climb", "${formatVario(s.maxClimb)} m/s", Modifier.weight(1f))
        }

        val findings = remember(f) { Findings.of(f) }
        val marks = findings.map { it.atS.toFloat() / s.durationS.coerceAtLeast(1) }
        if (findings.isNotEmpty()) {
            Panel(brackets = true) {
                Label("Findings", color = Accent)
                findings.forEachIndexed { n, it ->
                    Row(Modifier.padding(top = 10.dp)) {
                        Text("${n + 1}", color = Accent, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(end = 12.dp))
                        Column {
                            Text(it.title, color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Text(it.detail, color = TextDim, fontSize = 13.sp)
                            Text("at ${formatDuration(it.atS)}", color = Sky, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
                Text(
                    "Confidence: low. One flight and no personal baseline yet.",
                    color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)
                )
            }
        }

        val alt = f.samples.map { it.gpsAlt.toFloat() }
        Panel(brackets = true) {
            Label("Altitude")
            RangeLine(alt.min().roundToInt(), alt.max().roundToInt(), "m")
            LineChart(alt, Sky, "Altitude through the flight", marks)
            val hr = f.samples.map { it.hr?.toFloat() }
            val seen = hr.filterNotNull()
            Label("Heart rate", modifier = Modifier.padding(top = 10.dp))
            if (seen.size < 10) {
                Text(
                    "No heart rate was recorded. Connect a chest strap before the next flight.",
                    color = TextDim, fontSize = 13.sp
                )
            } else {
                RangeLine(seen.min().roundToInt(), seen.max().roundToInt(), "bpm")
                LineChart(hr, Accent, "Heart rate through the flight", marks)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Take-off", color = TextDim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Text(formatDuration(s.durationS), color = TextDim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        }

        if (s.avgHr != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("Avg pulse", "${s.avgHr} bpm", Modifier.weight(1f))
                Stat("Max pulse", "${s.maxHr} bpm", Modifier.weight(1f))
            }
            Panel {
                Label("Variability (RMSSD)")
                Text(
                    s.rmssdMs?.let { "$it ms" } ?: "Not enough clean beats",
                    color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Whole-flight figure. It only means something compared with your own other flights.",
                    color = TextDim, fontSize = 13.sp
                )
            }
        }

        GarudButton("Share IGC track", modifier = Modifier.fillMaxWidth(), onClick = {
            share(context, id, "flight.igc", "Garud flight ${s.id}.igc")
        })
        GarudButton("Share full data (CSV)", modifier = Modifier.fillMaxWidth(), onClick = {
            share(context, id, "samples.csv", "Garud flight ${s.id}.csv")
        })
        GarudButton("Delete flight", color = TextDim, modifier = Modifier.fillMaxWidth(), onClick = {
            confirmDelete = true
        })
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = PanelBg,
            titleContentColor = TextMain,
            textContentColor = TextDim,
            title = { Text("Delete this flight?") },
            text = { Text("The track and heart rate data are removed from this phone. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    FlightStore.delete(context, id)
                    onBack()
                }) { Text("Delete", color = Accent) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Keep", color = TextMain) }
            }
        )
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Panel(modifier = modifier) {
        Label(label)
        Text(value, color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RangeLine(min: Int, max: Int, unit: String) {
    Text(
        "${formatThousands(min)} to ${formatThousands(max)} $unit",
        color = TextMain, fontSize = 13.sp, fontFamily = FontFamily.Monospace
    )
}

/** A plain line chart. Gaps (nulls) break the line. */
@Composable
private fun LineChart(values: List<Float?>, color: Color, description: String, marks: List<Float> = emptyList()) {
    val step = (values.size / 600).coerceAtLeast(1)
    val pts = values.filterIndexed { i, _ -> i % step == 0 }
    val present = pts.filterNotNull()
    if (present.size < 2) return
    val lo = present.min()
    val hi = present.max()
    val span = (hi - lo).takeIf { it > 0.001f } ?: 1f
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp)
            .padding(vertical = 6.dp)
            .semantics { contentDescription = description }
    ) {
        drawLine(Line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        // Moments the findings refer to.
        for (m in marks) {
            val x = size.width * m.coerceIn(0f, 1f)
            drawLine(TextDim.copy(alpha = 0.5f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
        }
        val path = Path()
        var penDown = false
        pts.forEachIndexed { i, v ->
            if (v == null) {
                penDown = false
            } else {
                val x = size.width * i / (pts.size - 1).coerceAtLeast(1)
                val y = size.height - (v - lo) / span * size.height
                if (penDown) path.lineTo(x, y) else path.moveTo(x, y)
                penDown = true
            }
        }
        drawPath(path, color, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
    }
}

private fun share(context: Context, id: String, fileName: String, title: String) {
    val file = FlightStore.file(context, id, fileName)
    if (!file.exists()) return
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/octet-stream")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, title)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Share flight"))
}
