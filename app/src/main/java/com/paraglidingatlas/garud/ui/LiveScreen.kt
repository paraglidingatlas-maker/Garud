package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.record.DemoFlight
import com.paraglidingatlas.garud.record.LiveState
import com.paraglidingatlas.garud.record.RecordingService
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun LiveScreen(live: LiveState) {
    val context = LocalContext.current
    val view = LocalView.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var confirmStop by remember { mutableStateOf(false) }
    val climbTrend = remember { mutableStateListOf<Float>() }
    val pulseTrend = remember { mutableStateListOf<Float>() }
    LaunchedEffect(live.samples) {
        if (live.samples == 0) return@LaunchedEffect
        climbTrend.add(live.vario)
        if (climbTrend.size > 120) climbTrend.removeAt(0)
        live.hr?.let {
            pulseTrend.add(it.toFloat())
            if (pulseTrend.size > 120) pulseTrend.removeAt(0)
        }
    }

    // The display stays on while this screen is showing.
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(10.dp)
                    .background(if (live.hasFix) Good else Accent, CircleShape)
            )
            Spacer(Modifier.width(10.dp))
            Label(
                if (live.hasFix) "Rec ${formatDuration((now - live.startMs) / 1000)}"
                else "Waiting for GPS",
                color = TextMain
            )
            if (live.demo) {
                Spacer(Modifier.weight(1f))
                Label("Simulated flight", color = Accent)
            }
        }

        Panel(brackets = true, modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    "ALT ${formatThousands(live.altM.roundToInt())} m",
                    color = TextMain, fontFamily = FontFamily.Monospace, fontSize = 20.sp
                )
                Text(
                    formatVario(live.vario),
                    color = if (live.vario >= 0f) Good else Accent,
                    fontSize = 112.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Label(if (live.vario >= 0f) "Climb m/s" else "Sink m/s")
                if (!live.hasBarometer) {
                    Spacer(Modifier.height(8.dp))
                    Text("No barometer: climb rate from GPS", color = TextDim, fontSize = 12.sp)
                }
            }
        }

        if (climbTrend.size >= 2) {
            Panel {
                Label("Last two minutes")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Climb", color = TextDim, fontSize = 12.sp)
                        Sparkline(climbTrend.toList(), Good, Modifier.fillMaxWidth().height(36.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Pulse", color = TextDim, fontSize = 12.sp)
                        Sparkline(pulseTrend.toList(), Accent, Modifier.fillMaxWidth().height(36.dp))
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Readout("Speed", "${(live.speedMs * 3.6f).roundToInt()}", "km/h", Modifier.weight(1f))
            Readout("Pulse", live.hr?.toString() ?: "--", "bpm", Modifier.weight(1f), accent = live.hr != null)
        }

        GarudButton(
            text = "Land and save",
            modifier = Modifier.fillMaxWidth(),
            onClick = { confirmStop = true }
        )
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            containerColor = PanelBg,
            titleContentColor = TextMain,
            textContentColor = TextDim,
            title = { Text("End this flight?") },
            text = { Text("Recording stops and the flight is saved to your logbook.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmStop = false
                    if (live.demo) DemoFlight.stop(context) else RecordingService.stop(context)
                }) { Text("End flight", color = Accent) }
            },
            dismissButton = {
                TextButton(onClick = { confirmStop = false }) { Text("Keep flying", color = TextMain) }
            }
        )
    }
}

@Composable
private fun Readout(label: String, value: String, unit: String, modifier: Modifier, accent: Boolean = false) {
    Panel(modifier = modifier) {
        Label(label)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                color = if (accent) Accent else TextMain,
                fontSize = 40.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(6.dp))
            Text(
                unit, color = TextDim, fontSize = 13.sp, fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
    }
}
