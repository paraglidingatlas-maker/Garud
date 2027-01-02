package com.paraglidingatlas.garud.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.Glide
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.data.Wind
import com.paraglidingatlas.garud.data.compass
import com.paraglidingatlas.garud.record.FlightRecorder
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.drawscope.rotate
import org.osmdroid.util.GeoPoint
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.record.DemoFlight
import com.paraglidingatlas.garud.record.LiveState
import com.paraglidingatlas.garud.record.RecordingService
import com.paraglidingatlas.garud.record.VarioSound
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** How the climb is coloured: lift green, strong sink orange, everything between neutral. */
enum class Air { LIFT, NEUTRAL, SINK }

/** Deep enough that white digits stay readable in both looks and in sun. */
private val LiftGreen = Color(0xFF0E9F7E)

fun airOf(vario: Float): Air = when {
    vario >= 0.3f -> Air.LIFT
    vario <= -2.5f -> Air.SINK
    else -> Air.NEUTRAL
}

/** The recent past of the flight, one entry per GPS fix, newest last. */
class Trends(val climb: List<Float>, val pulse: List<Float>, val speed: List<Float>, val track: List<Float?> = emptyList(),
    /** Wave 6, 6.2: the last 90 fixes for the thermal assistant. */
    val fixes: List<com.paraglidingatlas.garud.data.AssistFix> = emptyList(),
    /** Review fix: each [climb], [speed] and [track] entry's fix time, epoch ms, so the "30 s" windows are 30 s. */
    val times: List<Long> = emptyList()) {
    /** How many of the newest entries fall in the last [WINDOW_MS] (60 fixes would be 2 min in low-power mode). */
    val n30: Int get() = inWindow(times, climb.size, WINDOW_MS)
    val climb30: List<Float> get() = climb.takeLast(n30)
    val speed30: List<Float> get() = speed.takeLast(n30)
    val track30: List<Float?> get() = track.takeLast(n30)
    /** The 30 s average climb, null with fewer than five fixes in it. */
    val avg30: Float? get() = climb30.takeIf { it.size >= 5 }?.average()?.toFloat()

    companion object {
        const val WINDOW_MS = 30_000L
        /** Entries counted without fix times (previews): one a second. */
        const val FALLBACK = 30

        /** The newest entries of [times] within [windowMs] of the newest; [FALLBACK] when the times do not match [size]. */
        fun inWindow(times: List<Long>, size: Int, windowMs: Long): Int {
            if (times.isEmpty() || times.size != size) return minOf(FALLBACK, size)
            val newest = times.last()
            var n = 0
            for (i in times.indices.reversed()) { if (newest - times[i] < windowMs) n++ else break }
            return n
        }
    }
}

/** What the Glide and Map pages need beyond the live readings. */
class Nav(
    val goal: Place? = null,
    val places: List<Place> = emptyList(),
    val path: List<DoubleArray> = emptyList(),
    val contact: Sos.Contact? = null
)

/**
 * The in-flight screen: two pages, Thermal and Glide, swiped or picked from the tabs.
 * Built to be read at a glance, in sun, with gloves: few numbers, very large, colour for
 * lift and sink, a vario tone, and the flight only ends after holding the button down.
 */
@Composable
fun LiveScreen(live: LiveState) {
    val context = LocalContext.current
    // Wave 5, R4: armed, waiting for take-off: the armed card instead of the pages.
    if (live.armed) {
        // Wave 5 fix: SOS works while armed too.
        val armedContact by Sos.contact.collectAsStateWithLifecycle()
        ArmedCard(live, onStartNow = { FlightRecorder.startNow() }, onDisarm = { if (live.demo) DemoFlight.stop(context) else RecordingService.disarm(context) },
            contact = armedContact,
            onSosText = { msg -> armedContact?.let { if (!SosActions.text(context, it.number, msg)) SosActions.share(context, msg) } },
            onSosShare = { msg -> SosActions.share(context, msg) },
            onSosCall = { SosActions.dial(context) })
        return
    }
    val view = LocalView.current
    // Build 3: sideways in flight when the pilot chose it (either way round, never upright); upright again on leaving.
    val sidewaysOn = com.paraglidingatlas.garud.data.Settings.state.collectAsStateWithLifecycle().value.sideways
    androidx.compose.runtime.DisposableEffect(sidewaysOn) {
        val activity = context as? android.app.Activity
        activity?.requestedOrientation = if (sidewaysOn) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose { activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val climb = remember { mutableStateListOf<Float>() }
    val pulse = remember { mutableStateListOf<Float>() }
    val speed = remember { mutableStateListOf<Float>() }
    val track = remember { mutableStateListOf<Float?>() }
    val times = remember { mutableStateListOf<Long>() } // review fix: fix times for the 30 s windows
    val fixes = remember { mutableStateListOf<com.paraglidingatlas.garud.data.AssistFix>() } // Wave 6, 6.2
    var path by remember { mutableStateOf(FlightRecorder.path()) }
    LaunchedEffect(live.samples) {
        if (live.samples == 0) return@LaunchedEffect
        fun <T> MutableList<T>.push(v: T) { add(v); if (size > 120) removeAt(0) }
        climb.push(live.vario)
        speed.push(live.speedMs)
        track.push(live.trackDeg)
        times.push(live.fixMs)
        live.hr?.let { pulse.push(it.toFloat()) }
        // Wave 6, 6.2: positions for the thermal assistant (about 90 s).
        if (live.hasFix) { fixes.add(com.paraglidingatlas.garud.data.AssistFix(live.fixMs, live.lat, live.lon, live.vario)); if (fixes.size > 90) fixes.removeAt(0) }
        if (live.samples % 3 == 0 || path.isEmpty()) path = FlightRecorder.path()
    }
    val goal by Places.goal.collectAsStateWithLifecycle()
    val places by Places.all.collectAsStateWithLifecycle()
    val contact by Sos.contact.collectAsStateWithLifecycle()
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(1000) }
    }
    val sound by VarioSound.on.collectAsStateWithLifecycle()
    val prefs by com.paraglidingatlas.garud.data.Settings.state.collectAsStateWithLifecycle()
    // Wave 4, I4-task: the task being flown, if any.
    val taskLive by com.paraglidingatlas.garud.record.TaskWatch.state.collectAsStateWithLifecycle()
    val taskFlown by com.paraglidingatlas.garud.record.TaskWatch.flying.collectAsStateWithLifecycle()

    // Airspace and terrain (I2, I3, beta): height above ground and the ground to the goal for the pages.
    // Wave 5, R10: high contrast colours for this screen only.
    val flightColors = if (prefs.contrastInFlight) bentoContrast(prefs.dark) else LocalBento.current
    androidx.compose.runtime.CompositionLocalProvider(
        LocalSafety provides rememberSafetyView(),
        LocalBento provides flightColors, LocalInFlightContrast provides prefs.contrastInFlight, // Wave 5, R10
        androidx.compose.material3.LocalContentColor provides flightColors.tx, // Wave 5, R10
        // Wave 8, 8.7: the flight screen sizes its own text to the room, so the phone's font size does not enlarge it
        // again (it would clip); glove mode is the way to bigger text in flight.
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(androidx.compose.ui.platform.LocalDensity.current.density, 1f),
        LocalAltimeterLabel provides live.altLabel // Lead merge, Wave 6: 6.4's label for 6.3's altimeter box
    ) {
    LiveContent(
        live = live,
        elapsedS = (now - live.startMs) / 1000,
        trends = Trends(climb, pulse, speed, track, fixes, times),
        // Build 2: a simulated flight with no goal set heads for the sample task's goal, so the goal and way-back numbers show.
        nav = Nav(goal ?: com.paraglidingatlas.garud.data.DemoTask.goal.takeIf { live.demo }, places, path, contact),
        soundOn = sound,
        onSound = { VarioSound.set(context, !sound) },
        onEnd = { if (live.demo) DemoFlight.stop(context) else RecordingService.stop(context) },
        onSosText = { msg -> contact?.let { if (!SosActions.text(context, it.number, msg)) SosActions.share(context, msg) } },
        onSosShare = { msg -> SosActions.share(context, msg) },
        onSosCall = { SosActions.dial(context) },
        trimSink = prefs.polar().trimSink,
        reminder = rememberReminderBanner(),
        safetyBanner = rememberSafetyBanner(),
        stf = StfSetup(prefs.polar(), prefs.mcSetting, live.lastThermalClimb) { mc ->
            com.paraglidingatlas.garud.data.Settings.update(context) { it.copy(mcSetting = mc) }
        },
        task = taskLive, taskFlown = taskFlown, // Wave 4, I4-task
        glove = prefs.gloveMode, keySteps = FlightKeys.steps, // Wave 5, R10
        // Wave 6, 6.2 and 6.3: the pilot's pages and the thermal assistant
        pagesSetup = remember(prefs.flightPages, prefs.pilotLevel) { com.paraglidingatlas.garud.data.FlightPagesSetup.decode(prefs.flightPages, prefs.pilotLevel) },
        assistMode = com.paraglidingatlas.garud.data.AssistMode.of(prefs.thermalAssist), assistNorthUp = prefs.thermalAssistNorthUp,
        autoPage = prefs.autoPage, dimOnGlide = prefs.dimOnGlide
    )
    }
}

/** The layout of the in-flight screen, apart from the sensors, so it can be checked without a phone. */
@Composable
fun LiveContent(
    live: LiveState,
    elapsedS: Long,
    trends: Trends,
    nav: Nav = Nav(),
    soundOn: Boolean,
    onSound: () -> Unit,
    onEnd: () -> Unit,
    onSosText: (String) -> Unit = {},
    onSosShare: (String) -> Unit = {},
    onSosCall: () -> Unit = {},
    startPage: Int = 0,
    sosOpen: Boolean = false,
    /** Sink at trim from the pilot's polar, used for goal and take-off glides until a glide is measured. */
    trimSink: Double = Glide.TRIM_SINK,
    /** A drinking or fatigue reminder to show over the status row, or null. */
    reminder: String? = null,
    /** An airspace or terrain warning (beta); takes the status row's slot before a reminder. */
    safetyBanner: com.paraglidingatlas.garud.record.SafetyFeed.Banner? = null,
    /** Polar and MacCready setting for the speed to fly on the Glide page. */
    stf: StfSetup = StfSetup(),
    /** Wave 4, I4-task: the task being flown; adds the Task page between Glide and Map. */
    task: com.paraglidingatlas.garud.record.TaskLive? = null,
    /** The task of this recording, known from its start (before the first fix). */
    taskFlown: com.paraglidingatlas.garud.data.FlightTask? = task?.status?.task,
    /** Wave 5, R10: glove mode (bigger SOS, sound, lock and tabs). */
    glove: Boolean = false,
    /** Wave 5, R10: page steps from the volume keys (+1 next, -1 previous). */
    keySteps: kotlinx.coroutines.flow.Flow<Int>? = null,
    /** Wave 5, R10: start locked (for checks without a phone); a real recording always starts unlocked. */
    startLocked: Boolean = false,
    /** Wave 6, 6.3: which pages show and in what order; the standard pages unless the pilot changed them. */
    pagesSetup: com.paraglidingatlas.garud.data.FlightPagesSetup = com.paraglidingatlas.garud.data.FlightPagesSetup.DEFAULT,
    /** Wave 6, 6.2: when the thermal assistant takes the vario ring's place, and which way up it is drawn. */
    assistMode: com.paraglidingatlas.garud.data.AssistMode = com.paraglidingatlas.garud.data.AssistMode.CIRCLING,
    assistNorthUp: Boolean = false,
    /** Build 3: go to the Thermal page when circling starts and back when the glide starts. */
    autoPage: Boolean = false,
    /** Step 4: half brightness on a long glide. */
    dimOnGlide: Boolean = false
) {
    val c = LocalBento.current
    // Wave 4, I4-task: page order. [startPage] keeps its meaning (0 Thermal, 1 Glide, 2 Map, 3 Task; Wave 6: 4 Vario,
    // 5 to 7 the custom pages). Wave 6, 6.3: the pages come from the pilot's setup.
    val pages = remember(pagesSetup, taskFlown != null) { pagesSetup.visible(taskFlown != null).map { it.code } }
    // Wave 6, 6.2: the latest fix the event detector called thermal, so the assistant stays 20 s into the glide.
    var lastClimbMs by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(live.fixMs, live.phase) { if (live.phase == com.paraglidingatlas.garud.data.FlightPhase.CLIMBING) lastClimbMs = live.fixMs }
    val assistOn = com.paraglidingatlas.garud.data.ThermalAssist.shows(assistMode, live.phase, lastClimbMs, live.fixMs)
    val pager = rememberPagerState(initialPage = pages.indexOf(startPage).coerceAtLeast(0)) { pages.size }
    // The Task page can appear after the first frame: keep the pilot on the page they were on, by its id.
    var shownId by remember { mutableIntStateOf(pages.getOrElse(pages.indexOf(startPage).coerceAtLeast(0)) { pages.first() }) }
    LaunchedEffect(pager.currentPage) { shownId = pages.getOrElse(pager.currentPage) { pages.first() } }
    LaunchedEffect(pages) {
        val i = pages.indexOf(shownId)
        if (i >= 0 && i != pager.currentPage) pager.scrollToPage(i)
    }
    // Build 3: the automatic thermal and glide pages (data/AutoPage). Only the change of phase moves the page, so a
    // pilot who swipes elsewhere is left there.
    var cameFrom by remember { mutableStateOf<Int?>(null) }
    val circling = live.phase == com.paraglidingatlas.garud.data.FlightPhase.CLIMBING
    val gliding = !circling && lastClimbMs.let { it != null && live.fixMs - it >= com.paraglidingatlas.garud.data.AutoPage.GLIDE_AFTER_MS }
    LaunchedEffect(autoPage, circling) {
        if (autoPage && circling) com.paraglidingatlas.garud.data.AutoPage.onClimb(shownId, pages)?.let { to ->
            cameFrom = shownId
            pager.animateScrollToPage(pages.indexOf(to))
        }
    }
    LaunchedEffect(autoPage, gliding) {
        if (autoPage && gliding) {
            com.paraglidingatlas.garud.data.AutoPage.onGlide(shownId, pages, cameFrom)?.let { to -> pager.animateScrollToPage(pages.indexOf(to)) }
            cameFrom = null
        }
    }
    // Step 4: taking the start opens the Task page (part of "Switch pages by itself").
    val started = task?.status?.startMs != null
    var wasStarted by remember { mutableStateOf(started) }
    LaunchedEffect(autoPage, started) {
        // Only the moment the start is taken moves the page, not opening the screen later in the task.
        val now = started && !wasStarted
        wasStarted = started
        if (autoPage && now) com.paraglidingatlas.garud.data.AutoPage.onStart(shownId, pages)?.let { to -> pager.animateScrollToPage(pages.indexOf(to)) }
    }
    val scope = rememberCoroutineScope()
    var sos by remember { mutableStateOf(sosOpen) }
    // Wave 5, R10: the lock (off at each start) and the volume keys, which work locked too.
    var locked by remember { mutableStateOf(startLocked) }
    LaunchedEffect(keySteps, pages.size) {
        keySteps?.collect { step -> pager.animateScrollToPage(PageKeys.target(pager.currentPage, pages.size, step)) }
    }
    val rowH = if (glove) GLOVE_H else STATUS_H // Wave 5, R10
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    val sidewaysFrame = SidewaysLayout.splits(maxWidth.value, maxHeight.value) // Build 3: the phone held sideways
    Column(
        Modifier.fillMaxSize().background(c.bg).padding(horizontal = 16.dp, vertical = if (sidewaysFrame) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Status: recording time or waiting for GPS, SOS and the sound switch. A reminder covers this row
        // (all but SOS) for its 10 s, so the pages below never move or shrink.
        Row(Modifier.fillMaxWidth().height(rowH), verticalAlignment = Alignment.CenterVertically) {
            LowPowerScreen(dimOnGlide && !circling && lastClimbMs.let { it == null || live.fixMs - it >= com.paraglidingatlas.garud.data.AutoPage.DIM_AFTER_MS } &&
                live.phase == com.paraglidingatlas.garud.data.FlightPhase.GLIDING) // Wave 6, 6.5: dims the flight screen in low-power mode; draws nothing
            if (safetyBanner != null) {
                SosChip(glove) { sos = true }
                Spacer(Modifier.width(8.dp))
                LockChip(locked, glove) { locked = true } // Wave 5 fix: the lock stays in reach under a banner
                Spacer(Modifier.width(8.dp))
                SafetyBanner(safetyBanner, Modifier.weight(1f).fillMaxHeight())
            } else if (reminder != null) {
                SosChip(glove) { sos = true }
                Spacer(Modifier.width(8.dp))
                LockChip(locked, glove) { locked = true } // Wave 5 fix
                Spacer(Modifier.width(8.dp))
                ReminderBanner(reminder, Modifier.weight(1f).fillMaxHeight())
            } else {
                // Review fix (screenshots): SOS, the lock and Sound always fit. They are measured first; the recording
                // time and the battery share what is left (compact words on narrow phones, cut with "…" at worst).
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                val compact = maxWidth < (if (glove) 520.dp else 430.dp)
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(3f, fill = false).clip(RoundedCornerShape(16.dp)).background(c.tile)
                            .padding(horizontal = if (compact) 10.dp else 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(if (live.hasFix) c.pulse else c.warn))
                        Spacer(Modifier.width(if (compact) 6.dp else 8.dp))
                        Text(
                            // Wave 5, R10: glove mode drops "Rec" to make room for the bigger buttons; narrow phones too.
                            if (live.hasFix) (if (glove || compact) "" else tr("Rec  ")) + (if (compact) StatusRow.shortDuration(elapsedS) else formatDuration(elapsedS))
                            else if (glove || compact) tr("No GPS") else tr("Waiting for GPS"),
                            color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                            maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    SosChip(glove) { sos = true }
                    if (StatusRow.showBattery(glove, compact)) {
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(2f, fill = false)) { BatteryChip(glove, locked, compact) } // Wave 6, 6.5: battery and time left
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(8.dp))
                if (live.demo) {
                    Text(
                        tr("Sim"), color = c.sky, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.sky.copy(alpha = 0.14f))
                            .padding(horizontal = if (compact) 6.dp else 10.dp, vertical = 6.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                LockChip(locked, glove) { locked = true } // Wave 5, R10
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.then(if (glove) Modifier.height(GLOVE_H) else Modifier) // Wave 5, R10
                        .clip(RoundedCornerShape(16.dp)).background(if (soundOn) c.tile else c.warn)
                        .clickable(enabled = !locked, onClick = onSound).padding(horizontal = if (glove) 16.dp else 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (soundOn) (if (glove || compact) tr("Sound") else tr("Sound on")) else tr("Muted"), color = if (soundOn) c.tx else inkOn(c.warn),
                        fontSize = if (glove) 19.sp else 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, softWrap = false)
                }
                }
                }
                }
            }
        }
        live.problem?.let { ProblemLine(it) } // Wave 5, R3: what is wrong with the recording, in orange
        if (live.takeoffLat == null) SoundGuardCard() // Pack D: before take-off, a vario that cannot be heard
        // Wave 3, S2: the live tracking chip on its own line, so it stays readable next to SOS, Sim and Sound.
        // Shows nothing (and takes no room) when tracking is off; it is fixed for the whole recording.
        LiveChip()

        Box(Modifier.fillMaxWidth().weight(1f)) { // Wave 5, R10: locked, the pages take no touches
        HorizontalPager(pager, Modifier.fillMaxSize(), pageSpacing = 16.dp, userScrollEnabled = !locked) { page ->
            val id = pages.getOrElse(page) { pages.first() }
            when (id) {
                PAGE_THERMAL -> ThermalPage(live, trends, assistOn, assistNorthUp)
                PAGE_GLIDE -> GlidePage(live, trends, nav.goal, trimSink, stf)
                PAGE_TASK -> TaskPage(live, task, taskFlown) // Wave 4, I4-task
                PAGE_MAP -> MapPage(live, trends, nav, trimSink, task)
                // Step 27: the task map
                PAGE_RACE_MAP -> RaceMapPage(live, nav, task, taskFlown, rememberBoxInputs(live, trends, nav, task, elapsedS, trimSink, stf), glove)
                // Wave 6, 6.3: the Vario page and the custom pages of boxes (ui/FlightPagesUi.kt)
                PAGE_VARIO -> VarioPage(live, trends, glove)
                else -> {
                    val p = com.paraglidingatlas.garud.data.FlightPage.ofCode(id) ?: com.paraglidingatlas.garud.data.FlightPage.CUSTOM1
                    CustomPage(pagesSetup.boxesOf(p), rememberBoxInputs(live, trends, nav, task, elapsedS, trimSink, stf), glove)
                }
            }
        }
        if (locked) Box(Modifier.matchParentSize().swallowTouches()) // Wave 5, R10
        }

        // Page tabs. Wave 5, R10: still shown while locked (the volume keys change page), but not tappable.
        // Wave 6, 6.3: in ui/FlightPagesUi.kt, so more than five pages scroll sideways. Build 3: the pilot's own names.
        val tabs: @Composable () -> Unit = {
            PageTabs(pages.mapNotNull { com.paraglidingatlas.garud.data.FlightPage.ofCode(it) }.map { pagesSetup.tabOf(it) }, pager.currentPage, glove, locked) { i ->
                scope.launch { pager.animateScrollToPage(i) }
            }
        }
        // Wave 5, R10: locked, the land button gives way to hold to unlock (1 s), in the same place.
        val hold: @Composable () -> Unit = {
            if (locked) HoldButton(tr("Hold to unlock"), holdMs = 1000) { locked = false }
            else HoldButton(tr("Hold to land and save"), onDone = onEnd)
        }
        // Build 3: sideways the tabs and the hold button share one row, so the pages keep the height.
        if (sidewaysFrame) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { tabs() }
            Box(Modifier.width(280.dp)) { hold() }
        } else { tabs(); hold() }
    }
    if (sos) LiveSosSheet(live, nav.contact, onSosText, onSosShare, onSosCall) { sos = false }
    }
}

/** The SOS sheet of the in-flight screen and the armed card: the position now, text, share or call. */
@Composable
internal fun LiveSosSheet(
    live: LiveState, contact: Sos.Contact?, onSosText: (String) -> Unit, onSosShare: (String) -> Unit, onSosCall: () -> Unit,
    onClose: () -> Unit
) {
    val msg = Sos.message(
        live.lat.takeIf { live.hasFix }, live.lon.takeIf { live.hasFix }, live.altM.takeIf { live.hasFix },
        System.currentTimeMillis(), 0, test = live.demo
    )
    val line = if (live.hasFix) String.format(Locale.US, "%.5f, %.5f · %s m", live.lat, live.lon, formatThousands(live.altM.roundToInt()))
        else tr("No GPS fix yet: the text will say the position is not known.")
    // Step 24: "more" lays the Emergency page over the flight screen; the recording goes on underneath.
    var more by remember { mutableStateOf(false) }
    if (more) {
        androidx.activity.compose.BackHandler { more = false }
        EmergencyScreen(onBack = { more = false }, live = live)
    } else SosSheet(contact, (if (live.demo) tr("Simulated flight. ") else "") + line,
        onText = { onSosText(msg) }, onShare = { onSosShare(msg) }, onCall = onSosCall, onClose = onClose, onMore = { more = true })
}

@Composable
internal fun SosChip(glove: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.then(if (glove) Modifier.height(GLOVE_H) else Modifier) // Wave 5, R10: glove mode
            .clip(RoundedCornerShape(16.dp)).background(SosRed)
            .clickable(onClick = onClick).padding(horizontal = if (glove) 20.dp else 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("SOS", color = Color.White, fontSize = if (glove) 20.sp else 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    }
}

// Wave 4, I4-task: the in-flight pages by a fixed id, so callers' start pages keep their meaning.
private const val PAGE_THERMAL = 0
private const val PAGE_GLIDE = 1
private const val PAGE_MAP = 2
private const val PAGE_TASK = 3
private const val PAGE_RACE_MAP = 9 // Step 27
private const val PAGE_VARIO = 4 // Wave 6, 6.3; 5 to 7 are the custom pages (data/FlightPagesSetup.kt)

/** Review fix (screenshots): the in-flight status row's words on narrow phones. */
internal object StatusRow {
    /** "1:32" (hours and minutes) for a narrow status row. */
    fun shortDuration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return "${s / 3600}:${String.format(java.util.Locale.US, "%02d", (s % 3600) / 60)}"
    }

    /** Glove mode on a narrow phone has no room for the battery: SOS and Sound come first. */
    fun showBattery(glove: Boolean, compact: Boolean): Boolean = !(glove && compact)
}

/** The status row's fixed height: the reminder banner takes the same slot. */
private val STATUS_H = 48.dp

// ---------- Thermal ----------

@Composable
private fun ThermalPage(live: LiveState, t: Trends, assistOn: Boolean = false, northUp: Boolean = false) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val air = airOf(live.vario)
    val tileColor by animateColorAsState(
        when (air) { Air.LIFT -> if (LocalInFlightContrast.current) ContrastLift else SafeColours.pick(LiftGreen, SafeColours.Lift); Air.SINK -> if (LocalInFlightContrast.current) ContrastSink else SafeColours.pick(c.orange, SafeColours.Sink); Air.NEUTRAL -> c.hero }, tween(400), label = "air"
    )
    val avg30 = t.avg30
    PageSplit(hero = { heroM ->
        // Wave 6, 6.2: while circling the thermal assistant takes the vario ring's place; the climb number stays.
        val assist = rememberAssistView(t.fixes, live.wind, live.hasBarometer, assistOn)
        // Wave 8, 8.7: a screen reader hears the big tile as one thing.
        val heroWords = (if (live.vario >= 0f) tr("Climb ") else tr("Sink ")) + u.climb(live.vario) + " " + u.climb +
            (avg30?.let { tr(", 30 second average ") + u.climb(it) } ?: "")
        BTile(heroM.clearAndSetSemantics { contentDescription = heroWords }, bg = tileColor, fg = Color.White, pad = 16.dp) {
            if (assistOn) ThermalAssistHero(
                u.climb(live.vario), avg30?.let { u.climb(it) } ?: "—", u.climb,
                when (air) { Air.LIFT -> tr("Climbing"); Air.SINK -> tr("Strong sink"); Air.NEUTRAL -> if (live.vario >= 0f) tr("Climb") else tr("Sink") },
                assist, live.trackDeg, northUp
            ) else
            Box(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (air) { Air.LIFT -> tr("Climbing"); Air.SINK -> tr("Strong sink"); Air.NEUTRAL -> if (live.vario >= 0f) tr("Climb") else tr("Sink") },
                        color = Color.White.copy(alpha = 0.9f), fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        fontFamily = InterTight, modifier = Modifier.weight(1f)
                    )
                    Text(u.climb, color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
                }
                VarioRing(live.vario, Modifier.fillMaxSize().padding(top = 26.dp, bottom = 4.dp))
                Column(Modifier.align(Alignment.Center).padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        u.climb(live.vario), color = Color.White, fontSize = 100.sp, lineHeight = 100.sp,
                        fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, letterSpacing = (-3).sp,
                        textAlign = TextAlign.Center, maxLines = 1
                    )
                    Text(
                        tr("30 s average  ") + (avg30?.let { u.climb(it) } ?: "—"),
                        color = Color.White.copy(alpha = 0.85f), fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight
                    )
                }
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 30.dp)) {
                    Text(u.climbScale(-4), color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                    Text(u.climbScale(4), color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                }
            }
        }
        }) {

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BTile(Modifier.weight(1f).height(112.dp)) {
                Column {
                    Row { Kicker(tr("Altitude"), modifier = Modifier.weight(1f)); AglKicker() } // Wave 6, 6.4
                    ValueUnit(if (live.hasFix) u.alt(live.altM) else "—", u.alt, 40.sp, c.sky)
                    // Review fix (screenshots): the altimeter setting on the bottom line, where it has room on a narrow phone.
                    if (!live.hasBarometer) Kicker(tr("Climb from GPS"), c.warn)
                    else if (avg30 != null) Kicker("${live.altLabel} · " + u.perMinute(avg30.toDouble()), if (avg30 >= 0) c.ok else c.pulse)
                    else Kicker(live.altLabel)
                }
            }
            BTile(Modifier.weight(1f).height(112.dp)) {
                Column {
                    Kicker(tr("Ground speed"))
                    ValueUnit(if (live.hasFix) u.speed(live.speedMs.toDouble()) else "—", u.speed, 40.sp)
                    WindLine(live.wind)
                }
            }
        }
        PulseTile(live.hr, t.pulse)
    }
}

/** The vario dial: a 270° arc from −4 to +4 m/s, filled from zero to the current climb. */
@Composable
private fun VarioRing(vario: Float, modifier: Modifier) {
    val f by animateFloatAsState(vario.coerceIn(-4f, 4f) / 4f, tween(300), label = "ring")
    Canvas(modifier) {
        val sw = 18.dp.toPx()
        val d = size.minDimension - sw
        val topLeft = Offset((size.width - d) / 2, (size.height - d) / 2)
        val box = Size(d, d)
        val start = 135f
        val sweep = 270f
        drawArc(Color.White.copy(alpha = 0.18f), start, sweep, false, topLeft, box, style = Stroke(sw, cap = StrokeCap.Round))
        // Ticks every 1 m/s; zero is brighter.
        val r = d / 2
        val cx = size.width / 2
        val cy = size.height / 2
        for (k in -4..4) {
            val a = Math.toRadians((start + sweep / 2 + k * sweep / 8).toDouble())
            val r1 = r - sw / 2 - 6.dp.toPx()
            val r2 = r1 - (if (k == 0) 14.dp.toPx() else 8.dp.toPx())
            drawLine(
                Color.White.copy(alpha = if (k == 0) 0.9f else 0.45f),
                Offset(cx + r1 * kotlin.math.cos(a).toFloat(), cy + r1 * kotlin.math.sin(a).toFloat()),
                Offset(cx + r2 * kotlin.math.cos(a).toFloat(), cy + r2 * kotlin.math.sin(a).toFloat()),
                2.5.dp.toPx(), StrokeCap.Round
            )
        }
        val mid = start + sweep / 2
        if (kotlin.math.abs(f) > 0.005f) {
            drawArc(Color.White, if (f > 0) mid else mid + f * sweep / 2, kotlin.math.abs(f) * sweep / 2, false, topLeft, box,
                style = Stroke(sw, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun PulseTile(hr: Int?, trend: List<Float>) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth().height(88.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(150.dp)) {
                val (zone, col) = when {
                    hr == null -> tr("no strap") to c.mu
                    hr > 140 -> tr("high · breathe out") to c.warn
                    hr > 115 -> tr("working") to c.mu
                    else -> tr("calm") to c.ok
                }
                Row {
                    Kicker(tr("Pulse · "))
                    Kicker(zone, col)
                }
                ValueUnit(hr?.toString() ?: "—", "bpm", 36.sp, if (hr == null) c.mu else c.pulse)
            }
            Column(Modifier.weight(1f)) {
                if (trend.size >= 2) Sparkline(trend, c.pulse, Modifier.fillMaxWidth().height(26.dp))
                else Spacer(Modifier.height(26.dp))
                Spacer(Modifier.height(6.dp))
                Ecg(hr, c.pulse, Modifier.fillMaxWidth().height(20.dp))
            }
        }
    }
}

// ---------- Glide ----------

/** Wind from the last circle, or a hint that circling once will measure it. */
@Composable
private fun WindLine(wind: Wind?) {
    val c = LocalBento.current
    val u = LocalUnits.current
    if (wind == null) Kicker(tr("Wind: circle once"), c.mu)
    else {
        // Pack D: orange from 8 m/s, red when the wind is over the wing's trim speed.
        val trim = com.paraglidingatlas.garud.data.Settings.state.collectAsStateWithLifecycle().value.wing.trimKmh
        val level = com.paraglidingatlas.garud.data.WindTrust.level(wind.speed, trim)
        val word = com.paraglidingatlas.garud.data.WindTrust.word(level)
        Kicker(tr("Wind {0} {1} from {2}", u.speed(wind.speed), u.speed, compass(wind.fromDeg)) + (word?.let { " · $it" } ?: ""),
            when (level) { com.paraglidingatlas.garud.data.WindLevel.FINE -> c.sky; com.paraglidingatlas.garud.data.WindLevel.STRONG -> c.orange; else -> c.pulse })
    }
}

/** The numbers both the Glide and Map pages use: legs to the goal and to take-off, with the wind. */
internal class Legs(val goal: Glide.Leg?, val home: Glide.Leg?, val assumedSink: Boolean)

internal fun legs(live: LiveState, t: Trends, goal: Place?, trimSink: Double): Legs {
    if (!live.hasFix) return Legs(null, null, false)
    val air = Glide.airspeed(t.speed30, t.track30, live.wind)
    val (sink, measured) = Glide.planningSink(t.climb30, trimSink)
    val g = goal?.let { Glide.leg(live.lat, live.lon, live.altM, it.lat, it.lon, it.alt, air, sink, live.wind) }
    val tLat = live.takeoffLat; val tLon = live.takeoffLon; val tAlt = live.takeoffAlt
    val h = if (tLat != null && tLon != null && tAlt != null)
        Glide.leg(live.lat, live.lon, live.altM, tLat, tLon, tAlt, air, sink, live.wind) else null
    return Legs(g, h, !measured)
}

@Composable
private fun GlidePage(live: LiveState, t: Trends, goal: Place?, trimSink: Double, stf: StfSetup = StfSetup()) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val ratio = Glide.ratio(t.speed30, t.climb30)
    val sink30 = t.avg30
    val speed30 = t.speed30.takeIf { it.size >= 5 }?.average()?.toFloat()
    val l = legs(live, t, goal, trimSink)
    PageSplit(hero = { heroM ->
        BTile(heroM, bg = c.hero, fg = Color.White, pad = 16.dp) {
            // Sized to the room left: on a small phone with a goal the hero is about 270 dp, on a large one twice that.
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            val roomy = maxHeight >= 300.dp
            Column(Modifier.fillMaxSize()) {
                if (goal != null) {
                    // With a goal the speed to fly sits here, so the goal tile fits under the hero on a small phone.
                    StfHeader(live, t, stf, Modifier.fillMaxWidth())
                } else Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Glide over ground"), color = Color.White.copy(alpha = 0.9f), fontSize = 18.sp,
                        fontWeight = FontWeight.Bold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                    Text(tr("last 30 s"), color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
                }
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    // The ratio shrinks to the room it has, never clipped.
                    val room = maxHeight
                    val nominal = if (goal != null) 84f else 110f
                    val caption = goal != null && room >= 70.dp
                    val big = minOf(nominal, (room.value - if (caption) 20f else 0f) * 0.95f).coerceAtLeast(28f)
                    if (ratio != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(String.format(Locale.US, "%.1f", ratio), color = Color.White, fontSize = big.sp,
                                lineHeight = big.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, letterSpacing = (-3).sp, maxLines = 1)
                            Text(" : 1", color = Color.White.copy(alpha = 0.7f), fontSize = (big * 0.34f).coerceAtMost(30f).sp, fontWeight = FontWeight.ExtraBold,
                                fontFamily = InterTight, modifier = Modifier.padding(bottom = (big * 0.15f).dp))
                        }
                        if (caption) Text(tr("glide · last 30 s"), color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold, fontFamily = InterTight, maxLines = 1)
                    } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (live.vario > 0f) tr("Climbing") else "—", color = Color.White, fontSize = minOf(52f, big).sp,
                            fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
                        if (room >= 80.dp) Text(tr("Glide shows once you are on a straight glide"), color = Color.White.copy(alpha = 0.7f),
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight, textAlign = TextAlign.Center)
                    }
                }
                val g = l.goal
                if (goal != null && g != null) {
                    GoalHorizon(g, Modifier.fillMaxWidth().height(if (roomy) 84.dp else 64.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when {
                            g.arrivalM == null -> tr("No progress into this wind")
                            g.arrivalM!! >= 0 -> tr("Arrive {0} above {1}", u.height(g.arrivalM!!), goal.name)
                            else -> tr("{0} short of {1}", u.height(g.arrivalM!!), goal.name)
                        } + if (l.assumedSink) tr(" · at trim") else "",
                        color = Color.White.copy(alpha = 0.9f), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                } else {
                    GlideSide(ratio, Modifier.fillMaxWidth().height(if (roomy) 64.dp else 44.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        ratio?.let { tr("Each {0} forward costs {1} of height", u.dist, u.height((if (u.distUnit == com.paraglidingatlas.garud.data.DistUnit.MI) Units.M_PER_MI else 1000.0) / it)) } ?: " ",
                        color = Color.White.copy(alpha = 0.85f), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
            }
        }
        }) {

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BTile(Modifier.weight(1f).height(104.dp)) {
                Column {
                    Kicker(if ((sink30 ?: -1f) > 0f) tr("Climb · 30 s") else tr("Sink · 30 s"))
                    ValueUnit(sink30?.let { u.climb(it) } ?: "—", u.climb, 36.sp, if ((sink30 ?: 0f) <= -2.5f) c.orange else c.tx)
                    // Height above ground on its own line: next to the label it squeezed both on a small phone.
                    AglKicker()
                }
            }
            BTile(Modifier.weight(1f).height(104.dp)) {
                Column {
                    Kicker(tr("Ground speed · 30 s"))
                    ValueUnit(speed30?.let { u.speed(it.toDouble()) } ?: "—", u.speed, 36.sp)
                    WindLine(live.wind)
                }
            }
        }
        if (goal != null) GoalTile(live, goal, l.goal, l.home)
        else {
            StfTile(live, t, stf)
            TakeoffTile(live, l.home)
        }
    }
}

/** Side view: the line you are gliding on, against level flight. */
@Composable
private fun GlideSide(ratio: Float?, modifier: Modifier) {
    Canvas(modifier) {
        val y0 = 10.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, y0), Offset(size.width, y0), 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, size.height), Offset(size.width, size.height), 1.5.dp.toPx())
        if (ratio == null) return@Canvas
        // To scale: the width is one kilometre forward, the height 250 m of height lost.
        val drop = (size.height - y0) * ((1000f / ratio) / 250f).coerceAtMost(1f)
        drawLine(Color.White, Offset(18.dp.toPx(), y0), Offset(size.width, y0 + drop), 4.dp.toPx(), StrokeCap.Round)
        drawWing(Offset(18.dp.toPx(), y0))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWing(at: Offset) {
    val p = Path().apply {
        moveTo(at.x - 14.dp.toPx(), at.y + 3.dp.toPx())
        quadraticBezierTo(at.x, at.y - 9.dp.toPx(), at.x + 14.dp.toPx(), at.y + 3.dp.toPx())
    }
    drawPath(p, Color(0xFFFFC53D), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
}

/**
 * The goal horizon: the glider on the left at its height above the goal, the goal flag on the ground
 * at the right, and the expected glide line between. The flag under the line means the goal is in reach.
 */
@Composable
private fun GoalHorizon(leg: Glide.Leg, modifier: Modifier) {
    val reach = leg.arrivalM != null && leg.arrivalM!! >= 0
    val profile = LocalSafety.current.goalProfile
    Box(modifier) {
    if (profile != null) Text(tr("terrain beta"), color = Color.White.copy(alpha = 0.75f), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
        fontFamily = InterTight, maxLines = 1, modifier = Modifier.align(Alignment.TopEnd).padding(end = 26.dp))
    Canvas(Modifier.fillMaxSize()) {
        val left = 18.dp.toPx()
        val right = size.width - 16.dp.toPx()
        val ground = size.height - 2.dp.toPx()
        val top = 10.dp.toPx()
        val scaleTop = maxOf(leg.heightM, 50.0)
        fun y(height: Double) = (ground - (height / scaleTop) * (ground - top)).toFloat()
        drawLine(Color.White.copy(alpha = 0.3f), Offset(0f, ground), Offset(size.width, ground), 1.5.dp.toPx())
        // Terrain (beta) along the line to the goal, as height above the goal, when the tiles are on the phone.
        if (profile != null) drawGoalTerrain(profile, left, right, ground, top, ::y)
        val yStart = y(leg.heightM.coerceAtLeast(0.0))
        // The glide line ends over the goal, or where it meets the ground short of it.
        val glide = leg.glide
        val endX: Float
        val endY: Float
        if (glide == null) { endX = left + 30.dp.toPx(); endY = ground }
        else {
            val drop = leg.distM / glide
            if (leg.heightM - drop >= 0) { endX = right; endY = y(leg.heightM - drop) }
            else { endX = left + ((right - left) * (leg.heightM.coerceAtLeast(0.0) / drop)).toFloat(); endY = ground }
        }
        drawLine(if (reach) Color.White else Color(0xFFFF9F6B), Offset(left, yStart), Offset(endX, endY), 4.dp.toPx(), StrokeCap.Round)
        if (!reach) drawLine(Color.White.copy(alpha = 0.3f), Offset(endX, endY), Offset(right, ground), 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
        // Flag.
        drawLine(Color.White, Offset(right, ground), Offset(right, ground - 28.dp.toPx()), 3.dp.toPx())
        val flag = Path().apply {
            moveTo(right, ground - 28.dp.toPx()); lineTo(right - 18.dp.toPx(), ground - 22.dp.toPx()); lineTo(right, ground - 16.dp.toPx()); close()
        }
        drawPath(flag, if (reach) LiftGreen else Color(0xFFFF9F6B))
        drawWing(Offset(left, yStart))
    }
    }
}

/** Distance, direction and arrival height at the goal, and a line for the way back to take-off. */
@Composable
private fun GoalTile(live: LiveState, goal: Place, leg: Glide.Leg?, home: Glide.Leg?) {
    val c = LocalBento.current
    val u = LocalUnits.current
    BTile(Modifier.fillMaxWidth().height(110.dp)) {
        if (leg == null) { Column { Kicker(tr("Goal · {0}", goal.name)); Body(tr("Waiting for GPS."), c.mu, 15.sp) }; return@BTile }
        val (verdict, col) = when (leg.reach) {
            Glide.Reach.EASY -> tr("In reach") to c.ok
            Glide.Reach.TIGHT -> tr("Tight") to c.warn
            else -> tr("Out of reach") to c.warn
        }
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TurnArrow(live.trackDeg?.let { Glide.turn(it.toDouble(), leg.bearingDeg).toFloat() }, Modifier.size(50.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Kicker(tr("Goal · {0}", goal.name))
                    ValueUnit(u.dist(leg.distM), u.dist, 32.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(verdict, color = col, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
                    val turn = live.trackDeg?.let { Glide.turn(it.toDouble(), leg.bearingDeg) }
                    Kicker(
                        when {
                            turn == null -> tr("Head {0}", compass(leg.bearingDeg))
                            kotlin.math.abs(turn) < 10 -> tr("Straight ahead")
                            turn > 0 -> tr("Turn {0}° right", turn.roundToInt())
                            else -> tr("Turn {0}° left", (-turn).roundToInt())
                        }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            if (home != null) {
                val (hv, hc) = homeVerdict(home)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(hc))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Take-off {0} {1} · {2}", u.dist(home.distM), u.dist, hv) + homeArrival(home, u),
                        color = c.tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            } else Kicker(tr("Take-off: waiting for GPS"))
        }
    }
}

/** "Within glide" and its colour, for the way back to take-off. */
@Composable
private fun homeVerdict(leg: Glide.Leg): Pair<String, Color> {
    val c = LocalBento.current
    return when {
        leg.distM < 300 -> tr("Over take-off") to c.ok
        leg.reach == Glide.Reach.EASY -> tr("Within glide") to c.ok
        leg.reach == Glide.Reach.TIGHT -> tr("Tight") to c.warn
        else -> tr("Out of glide") to c.warn
    }
}

/** " · +120 m" or " · 80 m short" at take-off, or nothing when over it. */
private fun homeArrival(leg: Glide.Leg, u: Units): String =
    leg.arrivalM?.takeIf { leg.distM >= 300 }?.let { a -> if (a >= 0) " · +${u.height(a)}" else tr(" · {0} short", u.height(a)) } ?: ""

/** An arrow showing which way to turn for the goal; straight up means straight ahead. */
@Composable
private fun TurnArrow(turnDeg: Float?, modifier: Modifier) {
    val c = LocalBento.current
    Canvas(modifier) {
        drawCircle(c.bg, size.minDimension / 2)
        if (turnDeg == null) return@Canvas
        rotate(turnDeg) {
            val w = size.width; val h = size.height
            val p = Path().apply {
                moveTo(w / 2, h * 0.14f); lineTo(w * 0.76f, h * 0.52f); lineTo(w * 0.58f, h * 0.52f)
                lineTo(w * 0.58f, h * 0.84f); lineTo(w * 0.42f, h * 0.84f); lineTo(w * 0.42f, h * 0.52f); lineTo(w * 0.24f, h * 0.52f); close()
            }
            drawPath(p, LiftGreen)
        }
    }
}

/** Distance and height relative to take-off, and whether the glide gets back there with this wind. */
@Composable
private fun TakeoffTile(live: LiveState, leg: Glide.Leg?) {
    val c = LocalBento.current
    val u = LocalUnits.current
    BTile(Modifier.fillMaxWidth().height(96.dp)) {
        if (leg == null) {
            Column { Kicker(tr("Back to take-off")); Body(tr("Waiting for GPS."), c.mu, 15.sp) }
            return@BTile
        }
        val (verdict, col) = homeVerdict(leg)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Kicker(tr("Back to take-off") + if (live.wind == null) tr(" · still air") else tr(" · with wind"))
                ValueUnit(u.dist(leg.distM), u.dist, 34.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(verdict, color = col, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                Kicker((if (leg.heightM >= 0) tr("{0} above", u.height(leg.heightM)) else tr("{0} below", u.height(leg.heightM))) + homeArrival(leg, u))
            }
        }
    }
}

// ---------- Map ----------

@Composable
private fun MapPage(live: LiveState, t: Trends, nav: Nav, trimSink: Double, task: com.paraglidingatlas.garud.record.TaskLive? = null) {
    val c = LocalBento.current
    val u = LocalUnits.current
    var follow by remember { mutableStateOf(true) }
    var recentre by remember { mutableStateOf(0) }
    val me = if (live.hasFix) GeoPoint(live.lat, live.lon) else null
    val takeoff = live.takeoffLat?.let { la -> live.takeoffLon?.let { GeoPoint(la, it) } }
    val l = legs(live, t, nav.goal, trimSink)
    val taskMarksLive = remember(task?.status) { task?.let { taskMarks(it.status.task, it.status.route, it.status) } } // Wave 4, I4-task
    // The airspace this recording warns about (its own copy), else what the maps last loaded.
    val flightAir by com.paraglidingatlas.garud.record.SafetyFeed.airspaces.collectAsStateWithLifecycle()
    val savedAir by com.paraglidingatlas.garud.data.AirspaceStore.near.collectAsStateWithLifecycle()
    // Step 8: landing fields in reach, worked out again when the pilot has moved about 100 m or 20 m in height.
    val mapPrefs = com.paraglidingatlas.garud.data.Settings.state.collectAsStateWithLifecycle().value
    val landingsOn = mapPrefs.landingsOnMap
    // Step 9: the FAI helper, from the live score (worked out once a minute). Not while a task is flown.
    val xcLive by com.paraglidingatlas.garud.record.XcWatch.live.collectAsStateWithLifecycle()
    val fai = remember(xcLive, mapPrefs.faiHelper, task?.status == null) {
        if (!mapPrefs.faiHelper || task?.status != null) null else faiMarks(xcLive)
    }
    val atlas by com.paraglidingatlas.garud.data.SiteStore.atlas.collectAsStateWithLifecycle()
    val osmSites by com.paraglidingatlas.garud.data.OsmSiteStore.near.collectAsStateWithLifecycle() // Step 12
    val fields = remember(nav.places, atlas, task?.status?.task, osmSites, mapPrefs.osmSites) {
        com.paraglidingatlas.garud.data.LandingReach.fields(nav.places, atlas?.sites.orEmpty(), task?.status?.task?.points?.map { it.place }.orEmpty(),
            if (mapPrefs.osmSites) osmSites?.items.orEmpty() else emptyList())
    }
    val landings by androidx.compose.runtime.produceState(emptyList<LandingMark>(), landingsOn, fields, live.hasFix,
        (live.lat * 1000).roundToInt(), (live.lon * 1000).roundToInt(), (live.altM / 20).roundToInt(), live.wind) {
        value = if (!landingsOn || !live.hasFix || fields.isEmpty()) emptyList() else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            try {
                val air = Glide.airspeed(t.speed30, t.track30, live.wind)
                val sink = Glide.planningSink(t.climb30, trimSink).first
                com.paraglidingatlas.garud.data.LandingReach.from(live.lat, live.lon, live.altM, air, sink, live.wind, fields) { la, lo ->
                    com.paraglidingatlas.garud.data.TerrainStore.heightAt(la, lo)
                }.map { r ->
                    val a = r.arrivalM
                    LandingMark(r.field.lat, r.field.lon, r.field.name,
                        if (!r.ok) 0 else if (r.reach == Glide.Reach.EASY) 2 else 1,
                        if (a != null && r.ok) "+${u.height(a)}" else "")
                }
            } catch (_: Exception) { emptyList() }
        }
    }
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp))) {
        androidx.compose.runtime.CompositionLocalProvider(LocalCompactAirspaceLegend provides true) {
        FlightMap(
            MapMarks(nav.path, me, live.trackDeg, takeoff, nav.goal, nav.places, landings = landings, fai = fai,
                airspaces = flightAir.ifEmpty { savedAir?.items.orEmpty() },
                thermals = com.paraglidingatlas.garud.data.ThermalSpots.shown(live.thermals, live.fixMs).map { s ->
                    val at = com.paraglidingatlas.garud.data.ThermalSpots.at(s, live.fixMs)
                    ThermalMark(at[0], at[1], u.climb(s.climb.toFloat()), com.paraglidingatlas.garud.data.ThermalSpots.strength(s, live.fixMs))
                },
                task = taskMarksLive), // Wave 4, I4-task
            Modifier.fillMaxSize(), follow = follow, zoom = 13.0, recentre = recentre,
            onDrag = { follow = false }
        )
        }
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val g = l.goal
            // Wave 4: with a task active, the Task page and the next-turnpoint chip give the distances; no second goal figure.
            if (nav.goal != null && g != null && task?.status == null) MapChip(
                "${nav.goal.name}  ${u.dist(g.distM)} ${u.dist}  " +
                    (g.arrivalM?.let { if (it >= 0) "+${u.height(it)}" else tr("{0} short", u.height(it)) } ?: tr("no progress")),
                if (g.reach == Glide.Reach.NO) c.warn else if (g.reach == Glide.Reach.TIGHT) c.warn else c.ok
            )
            // Wave 4, I4-task: the next turnpoint and the distance to its edge.
            task?.status?.let { s -> s.next?.let { i -> s.toEdgeM?.let { d ->
                MapChip("${s.task.points[i].place.name}  ${u.dist(d)} ${u.dist}", c.orange)
            } } }
            live.wind?.let { MapChip(tr("Wind {0} {1} from {2}", u.speed(it.speed), u.speed, compass(it.fromDeg)), c.sky) }
            // Wave 4, I4-score: the live cross-country score
            val xc by com.paraglidingatlas.garud.record.XcWatch.live.collectAsStateWithLifecycle()
            xcChipText(xc, u)?.let { MapChip(it, c.orange) }
            if (!live.hasFix) MapChip(tr("Waiting for GPS"), c.warn)
        }
        if (!follow) Box(
            Modifier.align(Alignment.BottomEnd).padding(10.dp, 10.dp, 10.dp, 26.dp).clip(RoundedCornerShape(16.dp)).background(c.tx)
                .clickable { follow = true; recentre++ }.padding(horizontal = 14.dp, vertical = 10.dp)
        ) { Text(tr("Follow me"), color = c.bg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight) }
    }
}

@Composable
private fun MapChip(text: String, dot: Color) {
    val c = LocalBento.current
    Row(
        Modifier.clip(RoundedCornerShape(14.dp)).background(c.tile.copy(alpha = 0.94f)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(8.dp))
        Text(text, color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1)
    }
}
