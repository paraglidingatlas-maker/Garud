package com.paraglidingatlas.garud.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.FlightSummary
import com.paraglidingatlas.garud.record.DemoFlight
import com.paraglidingatlas.garud.record.HeartRateMonitor
import com.paraglidingatlas.garud.record.LiveState
import com.paraglidingatlas.garud.record.RecordingService
import com.paraglidingatlas.garud.record.StrapState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private fun flightPermissions(): Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

private fun strapPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

private fun Context.has(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

@Composable
fun HomeScreen(live: LiveState, strap: StrapState, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    var notice by remember { mutableStateOf<String?>(null) }
    var logbookVersion by remember { mutableIntStateOf(0) }
    val flights = remember(logbookVersion) { FlightStore.list(context) }
    val hasSamples = flights.any { DemoFlights.isDemo(it.id) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    // On first run the logbook starts with sample flights, so there is something to look at.
    // Once removed they stay removed.
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("garud", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("samplesOffered", false)) {
            prefs.edit().putBoolean("samplesOffered", true).apply()
            if (flights.isEmpty()) {
                busy = true
                withContext(Dispatchers.IO) { DemoFlights.addSamples(context) }
                busy = false
                logbookVersion++
            }
        }
    }

    fun startFlight() {
        val lm = context.getSystemService(LocationManager::class.java)
        if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            notice = "Location is switched off. Turn it on in the phone's quick settings, then try again."
            return
        }
        notice = null
        RecordingService.start(context)
    }

    val flightLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) startFlight()
        else notice = "Garud needs precise location to record a flight. Allow it in the phone's app settings."
    }

    val strapLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.all { it }) HeartRateMonitor.start(context)
        else notice = "Garud needs Bluetooth permission to find a chest strap."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Label("Garud / flight companion", color = Accent)
        Text("Ready when you are", color = TextMain, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)

        Panel {
            Label("Heart rate strap")
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val (title, colour) = when (strap) {
                        is StrapState.Off -> "Not connected" to TextMain
                        is StrapState.Searching -> "Searching…" to TextMain
                        is StrapState.Connected -> strap.name to Good
                        is StrapState.Problem -> strap.message to Accent
                    }
                    Text(title, color = colour, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    val sub = when {
                        strap is StrapState.Connected && live.hr != null -> "${live.hr} bpm"
                        strap is StrapState.Connected -> "Waiting for a pulse"
                        strap is StrapState.Searching -> "Wear the strap and wet its contacts"
                        else -> "Optional. Any standard Bluetooth strap works."
                    }
                    Text(sub, color = TextDim, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                }
                GarudButton(
                    text = if (strap is StrapState.Off || strap is StrapState.Problem) "Connect" else "Stop",
                    onClick = {
                        if (strap is StrapState.Off || strap is StrapState.Problem) {
                            val needed = strapPermissions()
                            if (needed.all { context.has(it) }) HeartRateMonitor.start(context)
                            else strapLauncher.launch(needed)
                        } else HeartRateMonitor.stop()
                    }
                )
            }
        }

        GarudButton(
            text = "Start flight",
            filled = true,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val needed = flightPermissions()
                if (context.has(Manifest.permission.ACCESS_FINE_LOCATION)) startFlight()
                else flightLauncher.launch(needed)
            }
        )

        notice?.let { Text(it, color = Accent, fontSize = 14.sp) }

        Panel {
            Label("Try it without flying")
            Spacer(Modifier.height(6.dp))
            Text(
                "Sample data is invented. It shows what Garud does before you have real flights.",
                color = TextDim, fontSize = 13.sp
            )
            Spacer(Modifier.height(10.dp))
            GarudButton(
                text = "Simulate a flight",
                modifier = Modifier.fillMaxWidth(),
                onClick = { DemoFlight.start() }
            )
            Spacer(Modifier.height(8.dp))
            GarudButton(
                text = when {
                    busy -> "Working…"
                    hasSamples -> "Remove sample flights"
                    else -> "Add sample flights"
                },
                color = if (hasSamples) TextDim else Accent,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (busy) return@GarudButton
                    busy = true
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            if (hasSamples) DemoFlights.removeSamples(context) else DemoFlights.addSamples(context)
                        }
                        busy = false
                        logbookVersion++
                    }
                }
            )
        }

        Spacer(Modifier.height(6.dp))
        Label("Logbook")
        if (flights.isEmpty()) {
            Text(
                "No flights yet. Start one outdoors with a clear view of the sky.",
                color = TextDim, fontSize = 14.sp
            )
        }
        flights.forEach { f -> FlightRow(f) { onOpen(f.id) } }
    }
}

@Composable
private fun FlightRow(f: FlightSummary, onClick: () -> Unit) {
    Panel(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (DemoFlights.isDemo(f.id)) Label("Sample", color = Sky)
                Text(formatDate(f.startMs), color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(
                    "${formatDuration(f.durationS)}  ·  " +
                        String.format(Locale.US, "%.1f km", f.distanceKm) +
                        "  ·  ${formatThousands(f.maxAltM)} m",
                    color = TextDim, fontSize = 13.sp, fontFamily = FontFamily.Monospace
                )
            }
            f.avgHr?.let {
                Text("$it bpm", color = Accent, fontSize = 14.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}
