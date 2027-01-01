package com.paraglidingatlas.garud.ui

import android.Manifest
import android.content.Context
import android.location.LocationManager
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
import androidx.compose.runtime.produceState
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
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

/** Wave 5, R1: a message under the grid; [openSettings] adds an "Open phone settings" button. */
private data class HomeNotice(val text: String, val openSettings: Boolean = false)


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
    onWelcome: () -> Unit = {}, onPreflight: () -> Unit = {}, onLogbook: () -> Unit = {}, onImport: () -> Unit = {},
    // Wave 7: go or no-go (7.1), flyable for you (7.7), confidence (7.3), SIV log (7.5), licence logbook (7.4)
    onGoNoGo: () -> Unit = {}, onFlyable: () -> Unit = {}, onConfidence: () -> Unit = {}, onSivLog: () -> Unit = {},
    onLicence: () -> Unit = {},
    onScreen: (Screen) -> Unit = {} // G1: the game's screens
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("garud", Context.MODE_PRIVATE) }
    var notice by remember { mutableStateOf<HomeNotice?>(null) }
    var logbookVersion by remember { mutableIntStateOf(0) }
    // Wave 5, R9: the logbook is read off the main thread; null until it is in.
    var loaded by remember { mutableStateOf<List<FlightSummary>?>(null) }
    LaunchedEffect(logbookVersion, live.recording) { loaded = withContext(Dispatchers.IO) { FlightStore.list(context) } }
    val flights = loaded ?: emptyList()
    val set by com.paraglidingatlas.garud.data.Settings.state.collectAsStateWithLifecycle() // Wave 5, R1/R2

    // Wave 5, R1: new installs get the welcome cards once, and no sample flights by themselves (the welcome
    // offers them). The marker is still written so the settings migration keeps telling old installs apart.
    LaunchedEffect(Unit) {
        if (!prefs.getBoolean(com.paraglidingatlas.garud.data.Prefs.KEY_SAMPLES_OFFERED, false)) {
            prefs.edit().putBoolean(com.paraglidingatlas.garud.data.Prefs.KEY_SAMPLES_OFFERED, true).apply()
        }
        if (!com.paraglidingatlas.garud.data.Settings.state.value.welcomeDone && WelcomeOnce.take()) onWelcome()
    }

    // The safety notice, once, after the welcome cards (ui/SafetyNotice.kt).
    var safetySeen by remember { mutableStateOf(SafetyNotice.seen(context)) }
    if (set.welcomeDone && !safetySeen) SafetyNoticeDialog(mustAnswer = true) { SafetyNotice.markSeen(context); safetySeen = true }

    fun startFlight() {
        val lm = context.getSystemService(LocationManager::class.java)
        if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            notice = HomeNotice(tr("Location is switched off. Turn it on in the phone's quick settings, then try again."))
            return
        }
        notice = null
        RecordingService.start(context)
    }

    // Wave 5, R1/R2: the permission ask shared by every Wave 5 screen; once Android stops showing its dialog,
    // the notice offers the phone's settings instead.
    val fine = Manifest.permission.ACCESS_FINE_LOCATION
    val locationRefused = HomeNotice(tr("Garud needs precise location to record a flight. Allow it in the phone's settings."), openSettings = true)
    val flightAsk = rememberPermissionAsk(Perms.flight()) {
        if (Perms.has(context, fine)) startFlight()
        else notice = if (Perms.refusedForGood(context, fine)) locationRefused
            else HomeNotice(tr("Garud needs precise location to record a flight. Tap Start again to allow it."))
    }

    val demo by DemoMode.on.collectAsStateWithLifecycle()
    val dark by Look.dark.collectAsStateWithLifecycle()
    val c = bentoColors(dark)

    // Wave 5, R2: Start from any layout. Demo plays the simulated flight; a real flight goes through the
    // pre-flight check when it is switched on, else straight to the permission ask and the recording.
    fun onStart() {
        when {
            demo -> DemoFlight.start(context)
            set.preflightCheck -> onPreflight()
            Perms.has(context, fine) -> startFlight()
            Perms.refusedForGood(context, fine) -> notice = locationRefused
            else -> flightAsk.ask()
        }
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
    // Wave 5, R9: the logbook loads after the first frame, so the moment follows the default until the pilot picks one.
    var picked by rememberSaveable { mutableStateOf<Moment?>(null) }
    val moment = picked ?: defaultMoment
    var edit by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<TileId?>(null) }
    var layoutVersion by remember { mutableIntStateOf(0) }
    // Starter Garud: a student or new pilot starts with the short home; Pulse joins it once a strap is connected.
    val starterHome = com.paraglidingatlas.garud.data.Starter.isStarter(set.pilotLevel)
    val strapOn = strap is StrapState.Connected
    val layout = remember(moment, layoutVersion, TrophyHome.stamp.intValue, set.pilotLevel, strapOn) { // G1, builder A: stamp: the Progress tile was added
        BentoLayouts.decode(prefs.getString("bento_${moment.name}", null))
            ?: BentoLayouts.defaultsFor(set.pilotLevel).getValue(moment).let { if (starterHome) BentoLayouts.withPulse(it, strapOn) else it }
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
    val formToday = rememberFormToday() // Pack B: the home tile shows the words, not the number
    // Wave 5, R9: whether readiness has any data yet (off the main thread).
    val hasReadiness by produceState(false) {
        value = withContext(Dispatchers.IO) { com.paraglidingatlas.garud.data.ReadinessStore.load(context).isNotEmpty() }
    }
    // Weather (I5): the real forecast for the wind and thermal-window tiles when demo mode is off.
    val weather = rememberWeather(enabled = !demo).second.saved
    val data = HomeData(demo, pulseNow, pulseHistory, strap, latest, flights, checks, readinessToday = readinessToday, weather = weather,
        formWord = formToday?.takeIf { set.showForm }?.let { com.paraglidingatlas.garud.data.FlightForm.word(it) }) { k -> checks[k] = !(checks[k] ?: false) }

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
                            Text(tr("Garud"), color = c.tx, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, letterSpacing = (-0.8).sp)
                            if (demo) {
                                Spacer(Modifier.width(8.dp))
                                Text(tr("Demo mode on"), color = c.sky, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.sky.copy(alpha = 0.14f))
                                        .clickable(onClick = onSettings).padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }
                    }
                    RoundButton(if (dark) "☀" else "☾", tr("Light or dark")) { Look.set(context, !dark) }
                    Spacer(Modifier.width(8.dp))
                    RoundButton("⚙", tr("Settings"), onSettings)
                    Spacer(Modifier.width(8.dp))
                    Pill(if (edit) tr("Done") else tr("Edit"), { edit = !edit }, strong = edit)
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
                                .clickable { picked = m; edit = false }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(m.label, color = if (on) c.bg else c.mu, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
                        }
                    }
                }

                // Wave 5, R2: a layout without the Start tile gets a full-width Start button.
                if (HomeTiles.needsStartButton(layout, edit)) {
                    WidePill(if (demo) tr("Start simulated flight") else tr("Start flight"), { onStart() }, strong = true)
                }

                if (edit) Kicker(tr("Arrows move a tile, ⤢ changes its size, ✕ removes it. Saved for “{0}”.", moment.label), c.mu)

                // Wave 4, I4-task: an active task shows its tile at the end even when the layout has none.
                val activeTask by com.paraglidingatlas.garud.data.TaskStore.active.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { withContext(Dispatchers.IO) { com.paraglidingatlas.garud.data.TaskStore.ensureLoaded(context) } }
                val withTask = if (!edit && activeTask != null && layout.none { it.first == TileId.TASK }) layout + (TileId.TASK to Sz.S) else layout
                // Wave 5, R9: with demo off, tiles with no data yet stay hidden (edit mode shows all of them).
                val realFlight = flights.firstOrNull { !DemoFlights.isDemo(it.id) }
                val healthNight = rememberHealthNight() // Wave 6, 6.7: last night from Health Connect, when linked
                val shown = HomeTiles.visible(withTask, HomeFacts(
                    demo = demo, edit = edit, hasReadiness = hasReadiness || readinessToday != null,
                    hasFlightHrv = realFlight?.rmssdMs != null, hasRealFlights = realFlight != null,
                    hasForecast = weather != null, strapConnected = strap is StrapState.Connected,
                    hasSleep = healthNight?.asleepMin != null, // Wave 6, 6.7
                    hasTrophies = rememberHasTrophies(), atLaunch = moment == Moment.LAUNCH, // G1, builder A
                    showTrophies = set.showTrophies // G1 review
                ))
                val badges = rememberDiscoveryBadges(moment, demo) // G1, builder B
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
                            TileId.GONOGO -> onGoNoGo() // Wave 7, 7.1
                            TileId.TROPHIES -> onScreen(Screen.Progress) // G1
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
                    },
                    badge = badges // G1
                ) { id, s -> TileContent(id, s, data) }
                if (!edit) { // G1: each card checks its own conditions (never in "At launch")
                    DiscoveryCard(moment, demo, onScreen) // builder B
                    OnThisDayCard(moment, onScreen) // builder C
                    HistorySummaryCard(moment, onScreen) // builder A
                }

                if (edit) {
                    val missing = HomeTiles.addable(layout, moment == Moment.LAUNCH, set.showTrophies) // G1 review
                    if (missing.isNotEmpty()) {
                        Kicker(tr("Add a tile"))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            missing.forEach { t -> Pill("+ ${t.label}", { save(layout + (t to t.sizes.first())) }) }
                        }
                    }
                    Pill(tr("Reset this layout"), {
                        prefs.edit().remove("bento_${moment.name}").apply(); layoutVersion++
                    })
                }

                CrashReportCard() // Lead merge, Wave 5 R8: shows only when a crash report is waiting
                GoNoGoHomeCards(weather, onGoNoGo, onFlyable) // Wave 7, 7.2 and 7.7: currency card when flagged, Flyable pill
                if (moment != Moment.LAUNCH) ProgressEntry { onScreen(Screen.Progress) } // G1, builder A; lead: not in "At launch" (safety rule 2): the Progress hub holds confidence, SIV log and licence
                notice?.let { n ->
                    Body(n.text, c.orange, 14.sp)
                    if (n.openSettings) Pill(tr("Open phone settings"), { Perms.openAppSettings(context) }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp))) // Wave 5, R1
                }

                // Wave 5, R9: the logbook comes right after the grid: the five latest, then the full logbook and import.
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(tr("Logbook"), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                    if (loaded != null) Kicker(trn(flights.size, "{0} flight", "{0} flights", flights.size))
                }
                if (loaded != null && flights.isEmpty()) Body(tr("No flights yet. Start one outdoors with a clear view of the sky, or import your vario's IGC files."), c.mu, 14.sp)
                // Lead merge: the five latest as logbook rows (site, wing, the pilot's units), read on IO.
                var latestRows by remember { mutableStateOf<List<com.paraglidingatlas.garud.data.LogbookEntry>?>(null) }
                LaunchedEffect(loaded) {
                    latestRows = withContext(Dispatchers.IO) { com.paraglidingatlas.garud.data.LogbookIndex.latest(context, HomeTiles.LATEST) }
                }
                if (flights.isNotEmpty()) Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
                    val rows = latestRows
                    if (rows != null) rows.forEachIndexed { i, e ->
                        if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                        LogbookRow(e, onClick = { onOpen(e.id) })
                    } else flights.take(HomeTiles.LATEST).forEachIndexed { i, f ->
                        if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                        FlightRow(f) { onOpen(f.id) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (flights.isNotEmpty()) Pill(tr("All flights ({0}) ›", flights.size), onLogbook, Modifier.weight(1f).border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                    Pill(tr("Import"), onImport, Modifier.weight(1f).border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                }

                // Before you fly: goal and SOS contact.
                val goal by com.paraglidingatlas.garud.data.Places.goal.collectAsStateWithLifecycle()
                val contact by com.paraglidingatlas.garud.data.Sos.contact.collectAsStateWithLifecycle()
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BTile(Modifier.weight(1f).height(96.dp), onClick = onGoal) {
                        Column {
                            Kicker(tr("Goal"))
                            Text(goal?.name ?: tr("Not set"), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (goal != null) c.tx else c.mu)
                            Kicker(if (goal != null) tr("Glide page shows it") else tr("Tap to set one"), if (goal != null) c.ok else c.mu)
                        }
                    }
                    BTile(Modifier.weight(1f).height(96.dp), onClick = onSos) {
                        Column {
                            // Step 24: the tile opens the Emergency page; the contact is set from there.
                            Kicker(tr("Safety"))
                            Text(tr("Emergency"), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, color = SosRed)
                            Kicker(if (contact != null) tr("Contact: {0}", contact!!.name) else tr("No contact saved"), if (contact != null) c.ok else SosRed)
                        }
                    }
                }
                DueBackHomeCard { onScreen(Screen.DueBack) } // Step 25
                SitesHomeTile(onSites, onSite) // Wave 4, P3
                HomeGearRetrieveRow(latest?.id?.takeIf { moment == Moment.LANDED }, onGear, onRetrieve)
                Pill(tr("Map"), onMap, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                // Wave 5, R9: no pill that repeats a tile already on screen.
                Pill(tr("Morning report"), { onScreen(Screen.Morning) }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp))) // Pack B, B6
                if (HomeTiles.showReadinessPill(shown)) Pill(tr("Check readiness"), onReadiness, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                if (HomeTiles.showStatsPill(shown)) Pill(tr("Monthly stats"), onStats, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))

                // Strap and settings
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Pill(
                        when {
                            demo -> tr("Heart rate strap")
                            strap is StrapState.Connected -> tr("Strap: {0}", strap.name)
                            strap is StrapState.Searching -> tr("Strap: searching…")
                            else -> tr("Connect heart rate strap")
                        },
                        onStrap,
                        Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp))
                    )
                    Pill(tr("Settings: wing, units, voice, demo"), onSettings, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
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
                            RoundButton("✕", tr("Close")) { detail = null }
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
    val sample = if (demo) tr(" In demo mode the numbers are invented.") else ""
    return when (id) {
        TileId.HERO -> tr("A one-line answer for the day: is your body ready, and when is the air best.") + sample
        TileId.READY -> tr("Readiness compares this morning's resting pulse, variability and sleep with your own usual values. It needs a few mornings of strap data.") + sample
        TileId.PULSE -> tr("Your pulse from the chest strap, live. On launch, a calm pulse means a calmer take-off.") + sample
        TileId.HRV -> tr("Variability (RMSSD) is how much the gap between beats changes. Higher than your usual usually means rested.") + sample
        TileId.SLEEP -> tr("Last night's sleep from your watch or ring, through Health Connect (Settings, Watch or ring).") + sample // Wave 6, 6.7
        TileId.WIND -> tr("Wind now from the Open-Meteo forecast for your goal or where you are. Tap for the hour by hour.") + sample
        TileId.WINDOW -> tr("When thermals are workable today, and the best part of the day, from the forecast. A rough guess.") + sample
        TileId.FOCUS -> tr("One thing to work on today, taken from your last flights.")
        TileId.BREATHE -> tr("Breathe in for 4, hold for 4, out for 6. Two or three rounds before launch bring the pulse down.")
        TileId.MONTH -> tr("Your airtime over the last 30 days, by week.")
        TileId.GONOGO -> tr("Each hour today against your own limits: green inside, yellow close, red outside. Beta: a guide, you decide.") + sample // Wave 7, 7.1
        else -> ""
    }
}

private fun formatToday(): String =
    java.text.SimpleDateFormat("EEEE d MMMM", com.paraglidingatlas.garud.data.Lang.locale).format(java.util.Date())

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
                    Text(tr("Sample"), color = c.sky, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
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
