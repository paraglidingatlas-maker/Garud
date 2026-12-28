package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.AssistFix
import com.paraglidingatlas.garud.data.AssistMode
import com.paraglidingatlas.garud.data.BoxValue
import com.paraglidingatlas.garud.data.FlightPage
import com.paraglidingatlas.garud.data.FlightPagesSetup
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.PageBox
import com.paraglidingatlas.garud.data.PageGrid
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Wind
import com.paraglidingatlas.garud.record.LiveState
import kotlin.math.cos
import kotlin.math.sin

// Wave 6, 6.3: choose and arrange the in-flight pages; 6.2's thermal assistant setting sits in the same Settings section.

/** Choose which in-flight pages show and in what order, and the boxes on the custom pages. Saved as the pilot changes it. */
@Composable
fun FlightPagesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val setup = remember(prefs.flightPages, prefs.pilotLevel) { FlightPagesSetup.decode(prefs.flightPages, prefs.pilotLevel) }
    FlightPagesContent(
        setup = setup, glove = prefs.gloveMode, assistMode = AssistMode.of(prefs.thermalAssist), northUp = prefs.thermalAssistNorthUp,
        onChange = { s -> Settings.update(context) { it.copy(flightPages = s.encode()) } },
        onReset = { Settings.update(context) { it.copy(flightPages = "") } },
        onBack = onBack
    )
}

/** The flight pages setup's layout, so it can be checked without a phone. */
@Composable
fun FlightPagesContent(
    setup: FlightPagesSetup, glove: Boolean = false, assistMode: AssistMode = AssistMode.CIRCLING, northUp: Boolean = false,
    onChange: (FlightPagesSetup) -> Unit = {}, onReset: () -> Unit = {}, onBack: () -> Unit = {},
    startEditing: FlightPage? = null
) {
    val c = LocalBento.current
    var editing by remember { mutableStateOf(startEditing) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmComp by remember { mutableStateOf(false) }
    BackHandler(enabled = editing != null) { editing = null }
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val e = editing
        if (e != null) CustomEditor(e, setup, glove, onChange) { editing = null }
        else {
            ScreenHeader("Settings", "Flight pages", onBack)
            Body("Pick the pages you swipe through in flight and their order. Task only shows while a task is set. " +
                "At least one page stays on.", c.mu, 14.sp)
            setup.pages.forEachIndexed { i, slot ->
                PageRow(slot.page, slot.on, setup.canSwitchOff(slot.page), first = i == 0, last = i == setup.pages.lastIndex,
                    boxes = setup.boxesOf(slot.page).size,
                    onSwitch = { on -> onChange(setup.switch(slot.page, on)) },
                    onMove = { by -> onChange(setup.move(slot.page, by)) },
                    onEdit = { editing = slot.page })
            }
            Spacer(Modifier.height(4.dp))
            Kicker("Preview with sample numbers, circling. Swipe or tap the tabs. No task in the preview.")
            Box(Modifier.fillMaxWidth().height(640.dp).clip(RoundedCornerShape(26.dp))) {
                key(setup, glove, assistMode, northUp) { PreviewFlight(setup, glove, assistMode, northUp) }
            }
            // Build 2: the competition setup in one tap.
            WidePill("Competition setup", { confirmComp = true })
            Body("Task, a page of race boxes (time to start, next turnpoint, end of speed, task speed, glide to goal, " +
                "arrival, altitude, nearest airspace), Thermal, Glide and Map. Change any of it afterwards.", c.mu, 13.sp)
            WidePill("Reset to the standard pages", { confirmReset = true })
            Spacer(Modifier.height(12.dp))
        }
    }
    if (confirmComp) BentoConfirm(
        "Use the competition setup?", "It replaces your page order and the boxes on Custom 1. Custom 2 and 3 keep their boxes, switched off.",
        "Use it", "Keep mine",
        onConfirm = {
            confirmComp = false
            onChange(FlightPagesSetup.COMPETITION.copy(boxes = listOf(FlightPagesSetup.COMPETITION_BOXES, setup.boxesOf(FlightPage.CUSTOM2), setup.boxesOf(FlightPage.CUSTOM3))))
        },
        onDismiss = { confirmComp = false }
    )
    if (confirmReset) BentoConfirm(
        "Reset flight pages?", "Back to the pages Garud started with. The custom pages go back to their standard boxes.",
        "Reset", "Keep mine", onConfirm = { confirmReset = false; onReset() }, onDismiss = { confirmReset = false }
    )
}

/** One page in the list: name, what it shows, up and down, on or off, and Edit for a custom page. */
@Composable
private fun PageRow(
    page: FlightPage, on: Boolean, canOff: Boolean, first: Boolean, last: Boolean, boxes: Int,
    onSwitch: (Boolean) -> Unit, onMove: (Int) -> Unit, onEdit: () -> Unit
) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), pad = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(page.label, color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                    Kicker(pageNote(page, boxes))
                }
                Arrow("↑", "Move ${page.label} up", !first) { onMove(-1) }
                Spacer(Modifier.width(6.dp))
                Arrow("↓", "Move ${page.label} down", !last) { onMove(1) }
                Spacer(Modifier.width(10.dp))
                OnOff(on, enabled = !on || canOff) { onSwitch(it) }
            }
            if (page.custom) Row { Pill("Edit boxes", onEdit, strong = true) }
        }
    }
}

private fun pageNote(p: FlightPage, boxes: Int): String = when (p) {
    FlightPage.THERMAL -> "Climb, vario ring or thermal assistant, pulse"
    FlightPage.GLIDE -> "Glide ratio, speed to fly, goal or take-off"
    FlightPage.TASK -> "Only while a task is set"
    FlightPage.MAP -> "Map with track, goal and airspace"
    FlightPage.VARIO -> "One huge climb number, 30 s average, altitude"
    FlightPage.SIMPLE -> "Climb, height, speed, the way back, time and wind"
    else -> if (boxes == 1) "1 box" else "$boxes boxes"
}

@Composable
private fun Arrow(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(c.bg)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(symbol, color = if (enabled) c.tx else c.mu.copy(alpha = 0.4f), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold) }
}

@Composable
private fun OnOff(on: Boolean, enabled: Boolean, onSet: (Boolean) -> Unit) {
    val c = LocalBento.current
    Box(
        Modifier.size(52.dp, 30.dp).clip(RoundedCornerShape(15.dp))
            .background(if (on) (if (enabled) c.orange else c.orange.copy(alpha = 0.5f)) else c.mu.copy(alpha = 0.35f))
            .clickable(enabled = enabled, role = Role.Switch) { onSet(!on) }.padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart
    ) { Box(Modifier.size(24.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)) }
}

// ---------- custom page editor ----------

@Composable
private fun ColumnScope.CustomEditor(page: FlightPage, setup: FlightPagesSetup, glove: Boolean, onChange: (FlightPagesSetup) -> Unit, onDone: () -> Unit) {
    val c = LocalBento.current
    val boxes = setup.boxesOf(page)
    var sel by remember(page) { mutableIntStateOf(if (boxes.isEmpty()) -1 else 0) }
    val at = sel.coerceAtMost(boxes.lastIndex)
    fun set(list: List<PageBox>) = onChange(setup.withBoxes(page, list))
    ScreenHeader("Flight pages", page.label, onDone)
    Body("Tap a box, then choose what it shows. Up to 4 rows of 2; a wide box takes a whole row.", c.mu, 14.sp)
    Box(Modifier.fillMaxWidth().height(420.dp)) {
        CustomPage(boxes, BoxInputs.SAMPLE, glove, onBox = { sel = it }, selected = at)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (PageGrid.canAdd(boxes)) Pill("Add a box", { set(boxes + PageBox(BoxValue.ALTITUDE)); sel = boxes.size }, strong = true)
        if (at in boxes.indices) {
            Pill("Remove", { set(boxes.filterIndexed { i, _ -> i != at }); sel = if (boxes.size > 1) (at - 1).coerceAtLeast(0) else -1 })
            if (at > 0) Pill("Earlier", { set(boxes.swap(at, at - 1)); sel = at - 1 })
            if (at < boxes.lastIndex) Pill("Later", { set(boxes.swap(at, at + 1)); sel = at + 1 })
        }
    }
    val b = boxes.getOrNull(at)
    if (b != null) BTile(Modifier.fillMaxWidth(), pad = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val wideFits = b.wide || PageGrid.rows(boxes.toMutableList().also { it[at] = b.copy(wide = true) }).size <= PageGrid.MAX_ROWS
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Box ${at + 1}: ${b.value.label}", color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                    Kicker(if (b.wide) "Wide: both columns" else if (wideFits) "One column" else "One column (no room to make it wide)")
                }
                Kicker("Wide")
                Spacer(Modifier.width(8.dp))
                OnOff(b.wide, enabled = wideFits) { w -> set(boxes.toMutableList().also { it[at] = b.copy(wide = w) }) }
            }
            BoxValue.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { v ->
                        val on = v == b.value
                        Box(
                            Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (on) c.orange else c.bg)
                                .clickable(role = Role.RadioButton) { set(boxes.toMutableList().also { it[at] = b.copy(value = v) }) }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(v.label, color = if (on) Color.White else c.tx, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                fontFamily = InterTight, maxLines = 1)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    WidePill("Done", onDone)
    Spacer(Modifier.height(12.dp))
}

private fun List<PageBox>.swap(a: Int, b: Int): List<PageBox> = toMutableList().also { val x = it[a]; it[a] = it[b]; it[b] = x }

// ---------- preview ----------

/** The flight screen with sample numbers: circling in a 2 m/s thermal. */
@Composable
private fun PreviewFlight(setup: FlightPagesSetup, glove: Boolean, mode: AssistMode, northUp: Boolean) {
    val now = remember { System.currentTimeMillis() }
    val fixes = remember(now) { sampleCircling(now) }
    val me = fixes.last()
    val live = LiveState(
        recording = true, startMs = now - 5_520_000, hasFix = true, hasBarometer = true, altM = 2350.0, vario = 2.1f, speedMs = 9.7f,
        hr = 112, samples = 90, lat = me.lat, lon = me.lon, takeoffLat = me.lat + 0.08, takeoffLon = me.lon + 0.06, takeoffAlt = 1930.0,
        trackDeg = 120f, wind = Wind(1.5, 1.0, now), phase = FlightPhase.CLIMBING, fixMs = now
    )
    val trends = Trends(
        climb = List(40) { 1.6f + 0.6f * sin(it / 4.0).toFloat() }, pulse = List(40) { 110f + (it % 5) },
        speed = List(40) { 9.5f + 0.5f * cos(it / 3.0).toFloat() }, track = List(40) { ((it * 18) % 360).toFloat() }, fixes = fixes
    )
    LiveContent(
        live = live, elapsedS = 5520, trends = trends, soundOn = true, onSound = {}, onEnd = {},
        glove = glove, pagesSetup = setup, assistMode = mode, assistNorthUp = northUp, taskFlown = null
    )
}

/** Two and a bit circles of about 60 m radius drifting with a light wind, the lift strongest on the north-east side. */
internal fun sampleCircling(nowMs: Long): List<AssistFix> {
    val lat0 = 46.0; val lon0 = 8.0
    val k = 111_320.0 * cos(Math.toRadians(lat0))
    return List(60) { i ->
        val a = i * 2 * Math.PI / 25
        val x = 60 * sin(a) + 1.5 * i; val y = 60 * cos(a) + 1.0 * i
        val climb = 1.8 + 1.2 * cos(a - Math.toRadians(45.0))
        AssistFix(nowMs - (59 - i) * 1000L, lat0 + y / 111_320.0, lon0 + x / k, climb.toFloat())
    }
}

// ---------- Settings section ----------

/** The Settings section "Flight pages": what shows, the button to choose, and the thermal assistant (6.2). */
@Composable
fun FlightPagesSection(prefs: Prefs, onChange: ((Prefs) -> Prefs) -> Unit, onFlightPages: () -> Unit) {
    val c = LocalBento.current
    val setup = remember(prefs.flightPages, prefs.pilotLevel) { FlightPagesSetup.decode(prefs.flightPages, prefs.pilotLevel) }
    Spacer(Modifier.height(4.dp))
    Text("Flight pages", color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Body(setup.pages.filter { it.on }.joinToString(", ") { it.page.label + if (it.page == FlightPage.TASK) " (with a task)" else "" },
            c.tx, 15.sp, FontWeight.Bold)
        WidePill("Choose flight pages", onFlightPages)
        Kicker("Thermal assistant")
        val mode = AssistMode.of(prefs.thermalAssist)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.bg).padding(3.dp)) {
            listOf(AssistMode.CIRCLING to "When circling", AssistMode.ALWAYS to "Always", AssistMode.OFF to "Off").forEach { (m, label) ->
                val on = m == mode
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) c.tx else Color.Transparent)
                        .clickable(role = Role.RadioButton) { onChange { it.copy(thermalAssist = m.key) } }.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) { Text(label, color = if (on) c.bg else c.mu, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1) }
            }
        }
        Toggle("North up", if (prefs.thermalAssistNorthUp) "North at the top" else "Off: track up, the way you fly points up",
            prefs.thermalAssistNorthUp) { v -> onChange { it.copy(thermalAssistNorthUp = v) } }
        Body(when (mode) {
            AssistMode.CIRCLING -> "On the Thermal page it takes the vario ring's place while you circle; the ring comes back after 20 s of gliding. "
            AssistMode.ALWAYS -> "Always in place of the vario ring on the Thermal page. "
            AssistMode.OFF -> "Off: the Thermal page keeps its vario ring. "
        } + "It shows your last circles from above with the drift taken out, coloured by climb, and where the lift was strongest. " +
            "The climb number is never covered.", c.mu, 12.sp)
    }
}
