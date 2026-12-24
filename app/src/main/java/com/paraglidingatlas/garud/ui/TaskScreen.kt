package com.paraglidingatlas.garud.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.paraglidingatlas.garud.data.Coords
import com.paraglidingatlas.garud.data.FlightTask
import com.paraglidingatlas.garud.data.GoalKind
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.StartDir
import com.paraglidingatlas.garud.data.TaskGeo
import com.paraglidingatlas.garud.data.TaskImport
import com.paraglidingatlas.garud.data.TaskStore
import com.paraglidingatlas.garud.data.TaskTime
import com.paraglidingatlas.garud.data.TpKind
import com.paraglidingatlas.garud.data.Turnpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.osmdroid.util.BoundingBox
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt

// Wave 4, I4-task: building, importing and choosing the task for the next flight.

/** Default cylinder radius for a new turnpoint, m. */
private const val DEFAULT_RADIUS = 400.0

private fun newTask() = FlightTask("Task " + SimpleDateFormat("d MMM", Locale.UK).format(Date()), emptyList())

/** A turnpoint's kind when it is added at the end of [points]: take-off first, then turnpoints; the last becomes the goal. */
private fun kindFor(points: List<Turnpoint>) = if (points.isEmpty()) TpKind.TAKEOFF else TpKind.TURN

@Composable
fun TaskScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { TaskStore.ensureLoaded(context) } }
    val active by TaskStore.active.collectAsStateWithLifecycle()
    val saved by TaskStore.saved.collectAsStateWithLifecycle()
    val places by Places.all.collectAsStateWithLifecycle()
    val prefs by Settings.state.collectAsStateWithLifecycle()
    var draft by remember { mutableStateOf(TaskStore.active.value ?: newTask()) }
    var loadedActive by remember { mutableStateOf(TaskStore.active.value != null) }
    LaunchedEffect(active) { if (!loadedActive && active != null) { draft = active!!; loadedActive = true } }
    var notice by remember { mutableStateOf<String?>(null) }
    var mapState by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    var mapPick by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Int?>(null) }
    var newPoint by remember { mutableStateOf<Place?>(null) }
    var distances by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var route by remember { mutableStateOf<List<DoubleArray>>(emptyList()) }

    fun set(t: FlightTask) { draft = t.normalised() }
    LaunchedEffect(draft) {
        val t = draft
        if (t.points.size < 2) { distances = null; route = emptyList(); return@LaunchedEffect }
        val r = withContext(Dispatchers.Default) { TaskGeo.optimised(t) }
        route = r.points
        distances = r.distM to TaskGeo.centreDistance(t)
    }

    fun importText(text: String, name: String?, isCup: Boolean) {
        if (isCup || text.trimStart().lowercase().startsWith("name,")) {
            val pts = TaskImport.parseCup(text)
            if (pts.isEmpty()) { notice = "No waypoints could be read from that file."; return }
            pts.forEach { Places.add(context, it, makeGoal = false) }
            notice = "Added ${pts.size} waypoint${if (pts.size == 1) "" else "s"} to saved places. Pick them below to build the task."
            picking = true
            return
        }
        val t = TaskImport.parse(text, name)
        if (t == null) { notice = "That is not an XCTrack task or a SeeYou waypoint file."; return }
        set(t)
        notice = "Read ${t.name}: ${t.points.size} points. Check it, then make it active."
    }

    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        val name = displayName(context, uri)
        val text = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
        if (text == null) { notice = "That file could not be opened."; return@rememberLauncherForActivityResult }
        importText(text, name?.substringBeforeLast('.'), name?.lowercase()?.endsWith(".cup") == true)
    }
    val scan = rememberLauncherForActivityResult(ScanContract()) { r ->
        val text = r.contents ?: return@rememberLauncherForActivityResult
        importText(text, null, false)
    }
    fun startScan() = scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setBeepEnabled(false)
        .setOrientationLocked(false).setPrompt("Point the camera at the task QR code"))
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startScan() else notice = "Garud needs the camera only to read a task QR code. Allow it in the phone's app settings."
    }

    fun saveMap() {
        val pts = draft.points
        if (pts.isEmpty()) { mapState = "Add turnpoints first."; return }
        val pad = (pts.maxOf { it.radiusM } + 3000.0) / 111_195.0
        val n = pts.maxOf { it.place.lat } + pad; val s = pts.minOf { it.place.lat } - pad
        val lonPad = pad / cos(Math.toRadians((n + s) / 2)).coerceAtLeast(0.1)
        val box = BoundingBox(n, pts.maxOf { it.place.lon } + lonPad, s, pts.minOf { it.place.lon } - lonPad)
        // Keep the download modest for OpenTopoMap's server: lower the closest zoom until it fits.
        var zoom = Maps.AREA_MAX_ZOOM
        while (zoom > 11 && Maps.tilesInBox(context, box, zoom) > MAX_TASK_TILES) zoom--
        mapState = "Starting…"
        Maps.saveBox(context, box, zoom,
            onProgress = { done, total -> mapState = "Saving map tiles: $done of $total" },
            onDone = { failed -> mapState = if (failed == 0) "Map saved around the task." else "Saved, but $failed tiles failed. Try again with better signal." })
    }

    TaskContent(
        draft = draft, active = active, saved = saved, places = places, distances = distances, route = route,
        notice = notice, mapState = mapState, picking = picking, margin = prefs.finalGlideMarginM,
        onBack = onBack, onChange = ::set,
        onEdit = { editing = it },
        onTogglePick = { picking = !picking },
        onPickPlace = { p -> set(draft.copy(points = draft.points + Turnpoint(p, DEFAULT_RADIUS, kindFor(draft.points)))) },
        onMapPick = { mapPick = true },
        onImport = { file.launch(arrayOf("*/*")) },
        onScan = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startScan()
            else camera.launch(Manifest.permission.CAMERA)
        },
        onMakeActive = {
            if (!draft.usable) notice = "A task needs a take-off and at least one more point."
            else { TaskStore.save(context, draft, makeActive = true); notice = "Active: the Task page shows it in flight." }
        },
        onSave = { if (draft.points.isEmpty()) notice = "Add turnpoints first." else { TaskStore.save(context, draft, makeActive = false); notice = "Saved." } },
        onClearActive = { TaskStore.setActive(context, null); notice = "No active task: the in-flight screen has three pages again." },
        onNew = { draft = newTask(); notice = null },
        onOpenSaved = { draft = it; notice = null },
        onDeleteSaved = { TaskStore.delete(context, it) },
        onMargin = { m -> Settings.update(context) { it.copy(finalGlideMarginM = m) } },
        onSaveMap = ::saveMap
    )

    editing?.let { i ->
        draft.points.getOrNull(i)?.let { tp ->
            TurnpointDialog(tp, isLast = i == draft.points.lastIndex, isFirst = i == 0,
                onSave = { n -> set(draft.copy(points = draft.points.toMutableList().also { it[i] = n })); editing = null },
                onDismiss = { editing = null })
        } ?: run { editing = null }
    }
    if (mapPick) TaskMapPick(draft, route, onPick = { la, lo -> mapPick = false; newPoint = Place("", la, lo, Double.NaN) }, onClose = { mapPick = false })
    newPoint?.let { p ->
        TurnpointDialog(Turnpoint(p, DEFAULT_RADIUS, kindFor(draft.points)), isLast = false, isFirst = draft.points.isEmpty(),
            onSave = { n -> set(draft.copy(points = draft.points + n)); Places.add(context, n.place, makeGoal = false); newPoint = null },
            onDismiss = { newPoint = null })
    }
}

/** Fewest tiles a task download asks for before the closest zoom is lowered. */
private const val MAX_TASK_TILES = 3000

private fun displayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()

@Composable
fun TaskContent(
    draft: FlightTask, active: FlightTask?, saved: List<FlightTask>, places: List<Place>,
    distances: Pair<Double, Double>?, route: List<DoubleArray>, notice: String?, mapState: String?, picking: Boolean, margin: Double,
    onBack: () -> Unit, onChange: (FlightTask) -> Unit, onEdit: (Int) -> Unit, onTogglePick: () -> Unit, onPickPlace: (Place) -> Unit,
    onMapPick: () -> Unit, onImport: () -> Unit, onScan: () -> Unit, onMakeActive: () -> Unit, onSave: () -> Unit,
    onClearActive: () -> Unit, onNew: () -> Unit, onOpenSaved: (FlightTask) -> Unit, onDeleteSaved: (FlightTask) -> Unit,
    onMargin: (Double) -> Unit, onSaveMap: () -> Unit
) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val isActive = active != null && active == draft
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader("Before take-off", "Task", onBack)
        Spacer(Modifier.height(2.dp))

        // The task at a glance.
        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Kicker(if (isActive) "Active task" else if (active != null) "Editing · active is ${active.name}" else "No active task",
                        Color(0xFF9BA3AF), Modifier.weight(1f))
                    if (isActive) Text("Active", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.ok).padding(horizontal = 8.dp, vertical = 3.dp))
                }
                Big(draft.name, 28.sp, Color.White)
                if (distances != null) {
                    Row {
                        TaskStat("Optimised", u.dist(distances.first), u.dist, Color.White, Modifier.weight(1f))
                        TaskStat("Centres", u.dist(distances.second), u.dist, c.sky, Modifier.weight(1f))
                        TaskStat("Points", "${draft.navCount}", "", c.lime, Modifier.weight(0.8f))
                    }
                } else Body("Add a take-off, turnpoints and a goal, or import an XCTrack task.", Color(0xFFCDD2DA), 14.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(if (isActive) "Save changes" else "Make active", onMakeActive, strong = true)
                    if (!isActive) Pill("Save", onSave)
                    if (active != null) Pill("Clear active", onClearActive)
                    Pill("New", onNew)
                }
            }
        }
        notice?.let { Body(it, c.orange, 14.sp) }

        BentoField("Task name", draft.name, { onChange(draft.copy(name = it)) }, "Day 1")

        // Map preview.
        if (draft.points.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(22.dp))) {
                androidx.compose.runtime.key(draft.points.size, draft.points.firstOrNull()?.place) {
                    FlightMap(MapMarks(task = taskMarks(draft, route)), Modifier.fillMaxSize(), follow = false, zoom = 10.0,
                        centre = draft.points.first().let { org.osmdroid.util.GeoPoint(it.place.lat, it.place.lon) })
                }
            }
        }

        // Turnpoints.
        if (draft.points.isNotEmpty()) {
            Kicker("Turnpoints · tap one to change it")
            Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
                draft.points.forEachIndexed { i, p ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                    Row(Modifier.fillMaxWidth().clickable { onEdit(i) }.padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        KindChip(p.kind)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.place.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Kicker(if (p.kind == TpKind.TAKEOFF) "${formatThousands(p.place.alt.roundToInt())} m" else
                                (if (i == draft.goalIndex && draft.goal == GoalKind.LINE) "line ${formatThousands((p.radiusM * 2).roundToInt())} m"
                                else "radius ${formatThousands(p.radiusM.roundToInt())} m") + " · ${formatThousands(p.place.alt.roundToInt())} m")
                        }
                        if (i > 0) RoundButton("↑", "Move up") { onChange(draft.copy(points = draft.points.toMutableList().also { l -> l.add(i - 1, l.removeAt(i)) })) }
                        Spacer(Modifier.width(4.dp))
                        RoundButton("✕", "Remove") { onChange(draft.copy(points = draft.points.filterIndexed { j, _ -> j != i })) }
                    }
                }
            }
        }

        // Ways to add points.
        Kicker("Add turnpoints")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { WidePill(if (picking) "Hide saved places" else "From saved places", onTogglePick, strong = draft.points.isEmpty()) }
            Box(Modifier.weight(1f)) { WidePill("Pick on the map", onMapPick) }
        }
        if (picking) {
            if (places.isEmpty()) Body("No saved places yet. Add some on the Goal screen or import a .cup file.", c.mu, 14.sp)
            else Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
                places.forEachIndexed { i, p ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                    Row(Modifier.fillMaxWidth().clickable { onPickPlace(p) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Kicker(Coords.format(p.lat, p.lon) + " · ${formatThousands(p.alt.roundToInt())} m")
                        }
                        Text("+", color = c.orange, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
        Kicker("Import")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { WidePill("Open a file", onImport) }
            Box(Modifier.weight(1f)) { WidePill("Scan QR", onScan) }
        }
        Body("XCTrack tasks (.xctsk) and QR codes, and SeeYou waypoints (.cup), which go into saved places.", c.mu, 13.sp)

        // Start and goal.
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Kicker("Start")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StartDir.entries.forEach { d -> Choice(d.label + " cylinder", draft.startDir == d) { onChange(draft.copy(startDir = d)) } }
                }
                GatesField(draft.startGatesUtc) { onChange(draft.copy(startGatesUtc = it)) }
                if (draft.sssIndex == null && draft.points.size >= 2)
                    Body("No start point yet: tap a turnpoint and make it the start for gates to count.", c.mu, 13.sp)
                Kicker("Goal")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoalKind.entries.forEach { g -> Choice(g.label, draft.goal == g) { onChange(draft.copy(goal = g)) } }
                }
                TimeField("Deadline, UTC (optional)", draft.deadlineUtc ?: "") { onChange(draft.copy(deadlineUtc = it.ifBlank { null })) }
            }
        }

        // Final glide margin.
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Kicker("Final glide margin")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Prefs.FINAL_GLIDE_MARGINS.forEach { m -> Choice("${m.roundToInt()} m", margin == m) { onMargin(m) } }
                }
                Body("The Task page's final glide is an estimate from your polar, the MacCready setting and the wind, " +
                    "with this much height kept over the goal.", c.mu, 13.sp)
            }
        }

        // Offline map.
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Kicker("Map without signal")
                Body("Save the map around every turnpoint of this task while you still have signal.", c.tx, 14.sp)
                Pill("Save map for this task", onSaveMap, Modifier.fillMaxWidth(), strong = true)
                mapState?.let { Body(it, c.sky, 13.sp) }
            }
        }

        if (saved.isNotEmpty()) {
            Kicker("Saved tasks")
            Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
                saved.forEachIndexed { i, t ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                    Row(Modifier.fillMaxWidth().clickable { onOpenSaved(t) }.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Kicker("${t.navCount} points · " + gatesLine(t.startGatesUtc))
                        }
                        if (active?.name == t.name) {
                            Text("Active", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.ok).padding(horizontal = 8.dp, vertical = 3.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        RoundButton("✕", "Delete") { onDeleteSaved(t) }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun KindChip(k: TpKind) {
    val c = LocalBento.current
    val (txt, col) = when (k) {
        TpKind.TAKEOFF -> "TO" to c.mu
        TpKind.SSS -> "SSS" to c.orange
        TpKind.TURN -> "TP" to c.sky
        TpKind.ESS -> "ESS" to c.orange
        TpKind.GOAL -> "GOAL" to c.ok
    }
    Text(txt, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1,
        modifier = Modifier.width(48.dp).clip(RoundedCornerShape(8.dp)).background(col).padding(horizontal = 6.dp, vertical = 4.dp))
}

@Composable
private fun Choice(text: String, on: Boolean, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) c.tx else c.bg).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) { Text(text, color = if (on) c.bg else c.tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight) }
}

/** Start gates typed as "12:00, 12:15" (UTC); kept as typed until it reads. */
@Composable
private fun GatesField(gates: List<String>, onChange: (List<String>) -> Unit) {
    var text by remember(gates) { mutableStateOf(gates.joinToString(", ")) }
    val parts = text.split(',', ' ', ';').filter { it.isNotBlank() }
    val ok = parts.all { TaskTime.clean(it) != null }
    BentoField("Start gates, UTC (e.g. 12:00, 12:15)", text, { t ->
        text = t
        val p = t.split(',', ' ', ';').filter { it.isNotBlank() }
        if (p.all { TaskTime.clean(it) != null }) onChange(p.mapNotNull { TaskTime.clean(it) })
    }, "12:00", onTile = true, error = !ok)
}

@Composable
private fun TimeField(label: String, value: String, onChange: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    val ok = text.isBlank() || TaskTime.clean(text) != null
    BentoField(label, text, { t -> text = t; if (t.isBlank()) onChange("") else TaskTime.clean(t)?.let(onChange) }, "17:00", onTile = true, error = !ok)
}

/** Name, height, radius and kind of one turnpoint. */
@Composable
private fun TurnpointDialog(tp: Turnpoint, isLast: Boolean, isFirst: Boolean, onSave: (Turnpoint) -> Unit, onDismiss: () -> Unit) {
    val c = LocalBento.current
    var name by remember { mutableStateOf(tp.place.name) }
    var alt by remember { mutableStateOf(tp.place.alt.takeIf { !it.isNaN() }?.roundToInt()?.toString() ?: "") }
    var radius by remember { mutableStateOf(tp.radiusM.roundToInt().toString()) }
    var kind by remember { mutableStateOf(tp.kind) }
    var error by remember { mutableStateOf<String?>(null) }
    val kinds = when {
        isLast -> listOf(TpKind.GOAL)
        isFirst -> listOf(TpKind.TAKEOFF, TpKind.SSS, TpKind.TURN)
        else -> listOf(TpKind.SSS, TpKind.TURN, TpKind.ESS)
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.bg).verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Turnpoint", color = c.tx, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Kicker(Coords.format(tp.place.lat, tp.place.lon))
            BentoField("Name", name, { name = it }, "Kapsowar")
            BentoField("Height above sea level, m", alt, { alt = it.filter { ch -> ch.isDigit() || ch == '-' } }, "1800", KeyboardType.Number)
            BentoField("Radius, m", radius, { radius = it.filter { ch -> ch.isDigit() } }, "400", KeyboardType.Number)
            if (kinds.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { kinds.forEach { k -> Choice(k.label, kind == k) { kind = k } } }
            else Kicker(if (isLast) "The last point is the goal." else kinds.first().label)
            error?.let { Body(it, c.orange, 14.sp) }
            WidePill("Save", {
                val a = alt.toDoubleOrNull(); val r = radius.toDoubleOrNull()
                error = when {
                    name.isBlank() -> "Give the turnpoint a name."
                    a == null || a < -500 || a > 9000 -> "Type its height in metres above sea level."
                    r == null || r > 100_000 -> "Type the radius in metres."
                    else -> null
                }
                if (error == null) onSave(Turnpoint(tp.place.copy(name = name.trim(), alt = a!!), r!!, if (kind in kinds) kind else kinds.first()))
            }, strong = true)
            WidePill("Cancel", onDismiss)
        }
    }
}

/** Full-screen map to place a turnpoint with a long-press. */
@Composable
private fun TaskMapPick(task: FlightTask, route: List<DoubleArray>, onPick: (Double, Double) -> Unit, onClose: () -> Unit) {
    val c = LocalBento.current
    val context = LocalContext.current
    val here = remember { Here.lastKnown(context) }
    Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(c.bg)) {
            val centre = task.points.lastOrNull()?.let { org.osmdroid.util.GeoPoint(it.place.lat, it.place.lon) }
                ?: here?.let { org.osmdroid.util.GeoPoint(it.latitude, it.longitude) }
                ?: org.osmdroid.util.GeoPoint(com.paraglidingatlas.garud.data.DemoFlights.LAUNCH_LAT, com.paraglidingatlas.garud.data.DemoFlights.LAUNCH_LON)
            FlightMap(MapMarks(task = taskMarks(task, route)), Modifier.fillMaxSize(), follow = false, zoom = 11.0, centre = centre,
                onLongPress = onPick)
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton("‹", "Back", onClose)
                Spacer(Modifier.width(10.dp))
                Text("Long-press to add a turnpoint", color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(c.tile).padding(horizontal = 12.dp, vertical = 9.dp))
            }
        }
    }
}

@Composable
private fun TaskStat(label: String, value: String, unit: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Kicker(label, Color(0xFF9BA3AF))
        ValueUnit(value, unit, 24.sp, color, Color(0xFF9BA3AF))
    }
}
