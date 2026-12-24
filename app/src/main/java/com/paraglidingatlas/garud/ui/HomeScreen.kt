package com.paraglidingatlas.garud.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.DemoMode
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.activity.compose.BackHandler
import com.paraglidingatlas.garud.data.Look
import java.util.Calendar

private fun flightPermissions(): Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

private fun Context.has(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED


@Composable
fun HomeScreen(
    live: LiveState, strap: StrapState, onOpen: (String) -> Unit, onStrap: () -> Unit,
    onGoal: () -> Unit = {}, onSos: () -> Unit = {}, onMap: () -> Unit = {}, onSettings: () -> Unit = {},
    onReadiness: () -> Unit = {}, onBreathe: () -> Unit = {},
    onGear: () -> Unit = {}, onRetrieve: (String) -> Unit = {},
    onWeather: () -> Unit = {},
    onStats: () -> Unit = {},
    onTour: () -> Unit = {}, // Wave 3, T1
    onSites: () -> Unit = {}, onSite: (String) -> Unit = {}, // Wave 4, P3
    onTask: () -> Unit = {}, // Wave 4, I4-task
    // Wave 5: welcome cards (R1), pre-flight check before a real flight (R3), full logbook (R7), import (R5)
    onWelcome: () -> Unit = {}, onPreflight: () -> Unit = {}, onLogbook: () -> Unit = {}, onImport: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("garud", Context.MODE_PRIVATE) }
    var notice by remember { mutableStateOf<String?>(null) }
    var logbookVersion by remember { mutableIntStateOf(0) }
    val flights = remember(logbookVersion) { FlightStore.list(context) }

    // On first run the logbook starts with sample flights, so there is something to look at.
    // Once removed they stay removed.
    LaunchedEffect(Unit) {
        if (!prefs.getBoolean("samplesOffered", false)) {
            prefs.edit().putBoolean("samplesOffered", true).apply()
            if (flights.isEmpty()) {
                withContext(Dispatchers.IO) { DemoFlights.addSamples(context) }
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

    val demo by DemoMode.on.collectAsStateWithLifecycle()
    val dark by Look.dark.collectAsStateWithLifecycle()
    val c = bentoColors(dark)

    fun onStart() {
        if (demo) DemoFlight.start(context)
        else if (context.has(Manifest.permission.ACCESS_FINE_LOCATION)) startFlight()
        else flightLauncher.launch(flightPermissions())
    }

    val latest = flights.maxByOrNull { it.startMs }
    val defaultMoment = remember(latest) {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val end = latest?.let { it.startMs + it.durationS * 1000 } ?: 0L
        when {
            latest != null && !DemoFlights.isDemo(latest.id) && System.currentTimeMillis() - end < 3 * 3600_000L -> Moment.LANDED
            h < 11 -> Moment.MORNING
            else -> Moment.LAUNCH
        }
    }
    var moment by rememberSaveable { mutableStateOf(defaultMoment) }
    var edit by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<TileId?>(null) }
    var layoutVersion by remember { mutableIntStateOf(0) }
    val layout = remember(moment, layoutVersion) {
        BentoLayouts.decode(prefs.getString("bento_${moment.name}", null)) ?: BentoLayouts.defaults.getValue(moment)
    }
    fun save(l: Layout) {
        prefs.edit().putString("bento_${moment.name}", BentoLayouts.encode(l)).apply()
        layoutVersion++
    }
    val checks = remember { mutableStateMapOf<String, Boolean>() }

    val pulseNow: Int?
    val pulseHistory: List<Float>
    if (demo) {
        val g = rememberDemoGround()
        pulseNow = g.pulse; pulseHistory = g.pulseHistory
    } else {
        pulseNow = if (strap is StrapState.Connected) live.hr else null
        pulseHistory = emptyList()
    }
    val readinessToday = rememberReadinessToday()
    // Weather (I5): the real forecast for the wind and thermal-window tiles when demo mode is off.
    val weather = rememberWeather(enabled = !demo).second.saved
    val data = HomeData(demo, pulseNow, pulseHistory, strap, latest, flights, checks, readinessToday = readinessToday, weather = weather) { k -> checks[k] = !(checks[k] ?: false) }

    BackHandler(enabled = edit || detail != null) { if (detail != null) detail = null else edit = false }

    CompositionLocalProvider(LocalBento provides c, LocalContentColor provides c.tx) {
        Box(Modifier.fillMaxSize().background(c.bg)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                StartProblemNote() // Wave 5, R3: "Could not start recording: …"
                // Header
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Kicker(formatToday())
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Garud", color = c.tx, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, letterSpacing = (-0.8).sp)
                            if (demo) {
                                Spacer(Modifier.width(8.dp))
                                Text("Demo mode on", color = c.sky, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.sky.copy(alpha = 0.14f))
                                        .clickable(onClick = onSettings).padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }
                    }
                    RoundButton(if (dark) "☀" else "☾", "Light or dark") { Look.set(context, !dark) }
                    Spacer(Modifier.width(8.dp))
                    RoundButton("⚙", "Settings", onSettings)
                    Spacer(Modifier.width(8.dp))
                    Pill(if (edit) "Done" else "Edit", { edit = !edit }, strong = edit)
                }

                // Moment switch
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.tile).padding(4.dp)
                ) {
                    Moment.entries.forEach { m ->
                        val on = m == moment
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(if (on) c.tx else Color.Transparent)
                                .clickable { moment = m; edit = false }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(m.label, color = if (on) c.bg else c.mu, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
                        }
                    }
                }

                if (edit) Kicker("Arrows move a tile, ⤢ changes its size, ✕ removes it. Saved for “${moment.label}”.", c.mu)

                // Wave 4, I4-task: an active task shows its tile at the end even when the layout has none.
                val activeTask by com.paraglidingatlas.garud.data.TaskStore.active.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { withContext(Dispatchers.IO) { com.paraglidingatlas.garud.data.TaskStore.ensureLoaded(context) } }
                val shown = if (!edit && activeTask != null && layout.none { it.first == TileId.TASK }) layout + (TileId.TASK to Sz.S) else layout
                BentoGrid(
                    items = shown,
                    edit = edit,
                    onTap = { id ->
                        when (id) {
                            TileId.START -> onStart()
                            TileId.FLIGHT, TileId.LAST -> latest?.let { onOpen(it.id) }
                            TileId.STRAP -> onStrap()
                            TileId.PULSE -> if (!demo && pulseNow == null) onStrap() else detail = id
                            TileId.CHECK -> {}
                            TileId.READY -> onReadiness()
                            TileId.BREATHE -> onBreathe()
                            TileId.WIND, TileId.WINDOW -> onWeather()
                            TileId.MONTH -> onStats()
                            TileId.TOUR -> onTour() // Wave 3, T1
                            TileId.TASK -> onTask() // Wave 4, I4-task
                            else -> detail = id
                        }
                    },
                    onLongPress = { edit = true },
                    onRemove = { i -> save(layout.filterIndexed { j, _ -> j != i }) },
                    onResize = { i ->
                        val (id, s) = layout[i]
                        val next = id.sizes[(id.sizes.indexOf(s) + 1) % id.sizes.size]
                        save(layout.mapIndexed { j, p -> if (j == i) id to next else p })
                    },
                    onMove = { i, dir ->
                        val l = layout.toMutableList()
                        val t = l.removeAt(i); l.add(i + dir, t); save(l)
                    }
                ) { id, s -> TileContent(id, s, data) }

                if (edit) {
                    val missing = TileId.entries.filter { t -> layout.none { it.first == t } }
                    if (missing.isNotEmpty()) {
                        Kicker("Add a tile")
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            missing.forEach { t -> Pill("+ ${t.label}", { save(layout + (t to t.sizes.first())) }) }
                        }
                    }
                    Pill("Reset this layout", {
                        prefs.edit().remove("bento_${moment.name}").apply(); layoutVersion++
                    })
                }

                notice?.let { Body(it, c.orange, 14.sp) }

                // Before you fly: goal and SOS contact.
                val goal by com.paraglidingatlas.garud.data.Places.goal.collectAsStateWithLifecycle()
                val contact by com.paraglidingatlas.garud.data.Sos.contact.collectAsStateWithLifecycle()
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BTile(Modifier.weight(1f).height(96.dp), onClick = onGoal) {
                        Column {
                            Kicker("Goal")
                            Text(goal?.name ?: "Not set", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (goal != null) c.tx else c.mu)
                            Kicker(if (goal != null) "Glide page shows it" else "Tap to set one", if (goal != null) c.ok else c.mu)
                        }
                    }
                    BTile(Modifier.weight(1f).height(96.dp), onClick = onSos) {
                        Column {
                            Kicker("SOS contact")
                            Text(contact?.name ?: "Not set", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (contact != null) c.tx else c.mu)
                            Kicker(if (contact != null) "Ready" else "Tap to set one", if (contact != null) c.ok else SosRed)
                        }
                    }
                }
                SitesHomeTile(onSites, onSite) // Wave 4, P3
                HomeGearRetrieveRow(latest?.id?.takeIf { moment == Moment.LANDED }, onGear, onRetrieve)
                Pill("Map", onMap, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                Pill("Check readiness", onReadiness, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                Pill("Monthly stats", onStats, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))

                // Logbook
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("Logbook", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                    Kicker("${flights.size} flight${if (flights.size == 1) "" else "s"}")
                }
                if (flights.isEmpty()) Body("No flights yet. Start one outdoors with a clear view of the sky.", c.mu, 14.sp)
                Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
                    flights.forEachIndexed { i, f ->
                        if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                        FlightRow(f) { onOpen(f.id) }
                    }
                }

                // Strap and settings
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Pill(
                        when {
                            demo -> "Heart rate strap"
                            strap is StrapState.Connected -> "Strap: ${strap.name}"
                            strap is StrapState.Searching -> "Strap: searching…"
                            else -> "Connect heart rate strap"
                        },
                        onStrap,
                        Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp))
                    )
                    Pill("Settings: wing, units, voice, demo", onSettings, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                }
                Spacer(Modifier.height(20.dp))
            }

            // Tile detail
            AnimatedVisibility(detail != null, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut() + scaleOut(targetScale = 0.92f)) {
                val id = detail ?: TileId.HERO
                Box(Modifier.fillMaxSize().background(c.bg).clickable(enabled = false) {}.padding(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(id.label, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                            RoundButton("✕", "Close") { detail = null }
                        }
                        val s = if (Sz.L in id.sizes) Sz.L else if (Sz.M in id.sizes) Sz.M else id.sizes.first()
                        BentoGrid(listOf(id to s), false, {}, {}, {}, {}, { _, _ -> }) { t, z -> TileContent(t, z, data) }
                        Body(explain(id, demo), c.tx, 16.sp)
                    }
                }
            }
        }
    }
}

private fun explain(id: TileId, demo: Boolean): String {
    val sample = if (demo) " In demo mode the numbers are invented." else ""
    return when (id) {
        TileId.HERO -> "A one-line answer for the day: is your body ready, and when is the air best." + sample
        TileId.READY -> "Readiness compares this morning's resting pulse, variability and sleep with your own usual values. It needs a few mornings of strap data." + sample
        TileId.PULSE -> "Your pulse from the chest strap, live. On launch, a calm pulse means a calmer take-off." + sample
        TileId.HRV -> "Variability (RMSSD) is how much the gap between beats changes. Higher than your usual usually means rested." + sample
        TileId.SLEEP -> "Sleep will come from your watch or phone once that link is built."
        TileId.WIND -> "Wind now from the Open-Meteo forecast for your goal or where you are. Tap for the hour by hour." + sample
        TileId.WINDOW -> "When thermals are workable today, and the best part of the day, from the forecast. A rough guess." + sample
        TileId.FOCUS -> "One thing to work on today, taken from your last flights."
        TileId.BREATHE -> "Breathe in for 4, hold for 4, out for 6. Two or three rounds before launch bring the pulse down."
        TileId.MONTH -> "Your airtime over the last 30 days, by week."
        else -> ""
    }
}

private fun formatToday(): String =
    java.text.SimpleDateFormat("EEEE d MMMM", Locale.UK).format(java.util.Date())

@Composable
private fun FlightRow(f: FlightSummary, onClick: () -> Unit) {
    val c = LocalBento.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatDate(f.startMs), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (DemoFlights.isDemo(f.id)) {
                    Spacer(Modifier.width(8.dp))
                    Text("Sample", color = c.sky, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.sky.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            Kicker(
                "${formatDuration(f.durationS)}  ·  " + String.format(Locale.US, "%.1f km", f.distanceKm) + "  ·  ${formatThousands(f.maxAltM)} m"
            )
        }
        f.avgHr?.let { Text("$it bpm", color = c.pulse, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight) }
        Spacer(Modifier.width(8.dp))
        Text("›", color = c.mu, fontSize = 22.sp)
    }
}
