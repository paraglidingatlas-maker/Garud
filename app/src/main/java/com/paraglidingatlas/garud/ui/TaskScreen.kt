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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.paraglidingatlas.garud.data.Earth
import com.paraglidingatlas.garud.data.GoalKind
import com.paraglidingatlas.garud.data.TaskCloud
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.MIN_TP_RADIUS_M
import com.paraglidingatlas.garud.data.StartDir
import com.paraglidingatlas.garud.data.StartType
import com.paraglidingatlas.garud.data.TaskGeo
import com.paraglidingatlas.garud.data.TaskImport
import com.paraglidingatlas.garud.data.TaskStore
import com.paraglidingatlas.garud.data.TaskTime
import com.paraglidingatlas.garud.data.TpKind
import com.paraglidingatlas.garud.data.Turnpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.util.BoundingBox
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

// Wave 4, I4-task: building, importing and choosing the task for the next flight.

/** Default cylinder radius for a new turnpoint, m. */
private const val DEFAULT_RADIUS = 400.0

private fun newTask() = FlightTask(tr("Task ") + SimpleDateFormat("d MMM", com.paraglidingatlas.garud.data.Lang.locale).format(Date()), emptyList())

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
    var codeNote by remember { mutableStateOf<String?>(null) }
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

    val scope = rememberCoroutineScope()
    var cupPending by remember { mutableStateOf<List<Place>?>(null) }
    var cupNoHeight by remember { mutableIntStateOf(0) }

    fun addCup(pts: List<Place>, noHeight: Int) {
        Places.addAll(context, pts)
        notice = trn(pts.size, "Added {0} waypoint to saved places.", "Added {0} waypoints to saved places.", pts.size) +
            (if (noHeight > 0) tr(" {0} had no height and were left out.", noHeight) else "") + tr(" Pick them below to build the task.")
        picking = true
    }

    /** Applies what was read; parsing itself ran off the main thread. */
    fun applyImport(r: ImportRead) {
        when (r) {
            is ImportRead.Failed -> notice = r.message
            is ImportRead.Cup -> {
                if (r.places.isEmpty()) notice = tr("No waypoints with a height could be read from that file.")
                else if (r.places.size > CUP_CONFIRM) { cupPending = r.places; cupNoHeight = r.noHeight }
                else addCup(r.places, r.noHeight)
            }
            is ImportRead.Task -> {
                val t = r.result.task
                set(t)
                val skipped = r.result.skipped
                val goalHeight = t.points.last().place.alt.isFinite()
                notice = tr("Read {0}: {1} points.", t.name, t.points.size) +
                    (if (skipped > 0) tr(" {0} point{1} left out: position out of range.", skipped, if (skipped == 1) " was" else "s were") else "") +
                    (if (goalHeight) tr(" Check it, then make it active.") else tr(" Goal height unknown: type it so the final glide can work."))
                // Ask for the goal's height straight away when the task came without one.
                if (!goalHeight) editing = draft.points.lastIndex
            }
        }
    }

    fun importText(text: String, name: String?, isCup: Boolean) {
        scope.launch { applyImport(withContext(Dispatchers.Default) { readImport(text, name, isCup) }) }
    }

    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            // Reading can be slow (a file in Drive): never on the main thread, and never more than 2 MB.
            val r = withContext(Dispatchers.IO) {
                val name = displayName(context, uri)
                val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { readCapped(it, MAX_IMPORT_BYTES) } }.getOrNull()
                when {
                    bytes == null -> ImportRead.Failed(tr("That file could not be opened."))
                    bytes.size > MAX_IMPORT_BYTES -> ImportRead.Failed(tr("That file is over 2 MB: too big for a task or waypoint file."))
                    else -> readImport(bytes.toString(Charsets.UTF_8), name?.substringBeforeLast('.'), name?.lowercase()?.endsWith(".cup") == true)
                }
            }
            applyImport(r)
        }
    }
    val scan = rememberLauncherForActivityResult(ScanContract()) { r ->
        val text = r.contents ?: return@rememberLauncherForActivityResult
        importText(text, null, false)
    }
    fun startScan() = scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setBeepEnabled(false)
        .setOrientationLocked(false).setPrompt(tr("Point the camera at the task QR code")))
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startScan() else notice = tr("Garud needs the camera only to read a task QR code. Allow it in the phone's app settings.")
    }

    fun saveMap() {
        val pts = draft.points
        if (pts.isEmpty()) { mapState = tr("Add turnpoints first."); return }
        val pad = (pts.maxOf { it.radiusM } + 3000.0) / 111_195.0
        val n = pts.maxOf { it.place.lat } + pad; val s = pts.minOf { it.place.lat } - pad
        val lonPad = pad / cos(Math.toRadians((n + s) / 2)).coerceAtLeast(0.1)
        val box = BoundingBox(n, pts.maxOf { it.place.lon } + lonPad, s, pts.minOf { it.place.lon } - lonPad)
        // Keep the download modest for OpenTopoMap's server: lower the closest zoom until it fits.
        var zoom = Maps.AREA_MAX_ZOOM
        while (zoom > 11 && Maps.tilesInBox(context, box, zoom) > MAX_TASK_TILES) zoom--
        mapState = tr("Starting…")
        Maps.saveBox(context, box, zoom,
            onProgress = { done, total -> mapState = tr("Saving map tiles: {0} of {1}", done, total) },
            onDone = { failed -> mapState = if (failed == 0) tr("Map saved around the task.") else tr("Saved, but {0} tiles failed. Try again with better signal.", failed) })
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
            if (!draft.usable) notice = tr("A task needs a take-off and at least one more point.")
            else { TaskStore.save(context, draft, makeActive = true); notice = tr("Active: the Task page shows it in flight.") }
        },
        onSave = { if (draft.points.isEmpty()) notice = tr("Add turnpoints first.") else { TaskStore.save(context, draft, makeActive = false); notice = tr("Saved.") } },
        onClearActive = { TaskStore.setActive(context, null); notice = tr("No active task: the in-flight screen has three pages again.") },
        onNew = { draft = newTask(); notice = null },
        onOpenSaved = { draft = it; notice = null },
        onDeleteSaved = { TaskStore.delete(context, it) },
        onMargin = { m -> Settings.update(context) { it.copy(finalGlideMarginM = m) } },
        onSaveMap = ::saveMap,
        onLoadCode = { typed ->
            val code = TaskCloud.cleanCode(typed)
            if (code == null) codeNote = tr("Type the task code first: a few letters or digits.")
            else {
                codeNote = tr("Loading the task…")
                scope.launch {
                    when (val r = withContext(Dispatchers.IO) { TaskCloud.load(code) }) {
                        is TaskCloud.Loaded.Ok -> { codeNote = null; applyImport(withContext(Dispatchers.Default) { readImport(r.text, tr("Task {0}", code), false) }) }
                        TaskCloud.Loaded.NotFound -> codeNote = tr("No task under that code. Codes are good for a month: check it with whoever set the task.")
                        TaskCloud.Loaded.Failed -> codeNote = tr("The task could not be loaded. Check the signal and try again.")
                    }
                }
            }
        },
        onShareCode = {
            if (!draft.usable) codeNote = tr("A task needs a take-off and at least one more point.")
            else {
                val t = draft
                codeNote = tr("Sharing the task…")
                scope.launch {
                    val code = withContext(Dispatchers.IO) { TaskCloud.save(TaskImport.toXctsk(t)) }
                    codeNote = if (code != null) tr("Task code: {0}. Others load it with this code for a month.", code.uppercase())
                        else tr("The task could not be shared. Check the signal and try again.")
                }
            }
        },
        codeNote = codeNote
    )

    editing?.let { i ->
        draft.points.getOrNull(i)?.let { tp ->
            TurnpointDialog(tp, isLast = i == draft.points.lastIndex, isFirst = i == 0,
                onSave = { n -> set(draft.copy(points = draft.points.toMutableList().also { it[i] = n })); editing = null },
                onDismiss = { editing = null })
        } ?: run { editing = null }
    }
    cupPending?.let { pts ->
        Dialog(onDismissRequest = { cupPending = null }) {
            val c = LocalBento.current
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.bg).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("Add {0} waypoints?", formatThousands(pts.size)), color = c.tx, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                Body(tr("They all go into saved places and show on the Map page. Places with the same name are replaced."), c.mu, 14.sp)
                WidePill(tr("Add {0}", formatThousands(pts.size)), { cupPending = null; addCup(pts, cupNoHeight) }, strong = true)
                WidePill(tr("Cancel"), { cupPending = null })
            }
        }
    }
    if (mapPick) TaskMapPick(draft, route, onPick = { la, lo -> mapPick = false; newPoint = Place("", la, lo, Double.NaN) }, onClose = { mapPick = false })
    newPoint?.let { p ->
        TurnpointDialog(Turnpoint(p, DEFAULT_RADIUS, kindFor(draft.points)), isLast = false, isFirst = draft.points.isEmpty(),
            onSave = { n -> set(draft.copy(points = draft.points + n)); Places.add(context, n.place, makeGoal = false); newPoint = null },
            onDismiss = { newPoint = null })
    }
}

/** "1,800 m", or "height unknown" for a point that came without one. */
private fun heightText(alt: Double) = if (alt.isFinite()) "${formatThousands(alt.roundToInt())} m" else tr("height unknown")

/** Largest task or waypoint file read, bytes. */
private const val MAX_IMPORT_BYTES = 2 * 1024 * 1024

/** A .cup file with more waypoints than this asks before adding them. */
private const val CUP_CONFIRM = 100

/** What an import read: a task, waypoints, or why nothing. */
private sealed interface ImportRead {
    data class Task(val result: TaskImport.Result) : ImportRead
    data class Cup(val places: List<Place>, val noHeight: Int) : ImportRead
    data class Failed(val message: String) : ImportRead
}

/** Parses an import (pure work: call it off the main thread). */
private fun readImport(text: String, name: String?, isCup: Boolean): ImportRead {
    if (isCup || text.trimStart().lowercase().startsWith("name,")) {
        val (pts, noHeight) = TaskImport.readCup(text)
        return ImportRead.Cup(pts, noHeight)
    }
    val r = TaskImport.read(text, name) ?: return ImportRead.Failed(tr("That is not an XCTrack task or a SeeYou waypoint file."))
    return ImportRead.Task(r)
}

/** Up to [max] + 1 bytes of [input], so a longer file shows as too big without being read whole. */
private fun readCapped(input: java.io.InputStream, max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(16 * 1024)
    while (out.size() <= max) {
        val k = input.read(buf)
        if (k < 0) break
        out.write(buf, 0, k)
    }
    return out.toByteArray()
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
    onMargin: (Double) -> Unit, onSaveMap: () -> Unit,
    onLoadCode: (String) -> Unit = {}, onShareCode: () -> Unit = {}, codeNote: String? = null
) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val isActive = active != null && active == draft
    // The active task opened and changed: offer to save the changes; unchanged, there is nothing to press.
    val editingActive = !isActive && active != null && active.name.equals(draft.name, ignoreCase = true)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Before take-off"), tr("Task"), onBack)
        Spacer(Modifier.height(2.dp))

        // The task at a glance.
        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Kicker(if (isActive) tr("Active task") else if (active != null) tr("Editing · active is {0}", active.name) else tr("No active task"),
                        Color(0xFF9BA3AF), Modifier.weight(1f))
                    if (isActive) Text(tr("Active"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.ok).padding(horizontal = 8.dp, vertical = 3.dp))
                }
                Big(draft.name, 28.sp, Color.White)
                if (distances != null) {
                    Row {
                        TaskStat(tr("Optimised"), u.dist(distances.first), u.dist, Color.White, Modifier.weight(1f))
                        TaskStat(tr("Centres"), u.dist(distances.second), u.dist, c.sky, Modifier.weight(1f))
                        TaskStat(tr("Points"), "${draft.navCount}", "", c.lime, Modifier.weight(0.8f))
                    }
                } else Body(tr("Add a take-off, turnpoints and a goal, or import an XCTrack task."), Color(0xFFCDD2DA), 14.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isActive) Pill(if (editingActive) tr("Save changes") else tr("Make active"), onMakeActive, strong = true)
                    if (!isActive && !editingActive) Pill(tr("Save"), onSave)
                    if (active != null) Pill(tr("Clear active"), onClearActive)
                    Pill(tr("New"), onNew)
                }
            }
        }
        notice?.let { Body(it, c.orange, 14.sp) }

        BentoField(tr("Task name"), draft.name, { onChange(draft.copy(name = it)) }, tr("Day 1"))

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
            Kicker(tr("Turnpoints · tap one to change it"))
            Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
                draft.points.forEachIndexed { i, p ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                    Row(Modifier.fillMaxWidth().clickable { onEdit(i) }.padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        KindChip(p.kind)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.place.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Kicker(if (p.kind == TpKind.TAKEOFF) heightText(p.place.alt) else
                                (if (i == draft.goalIndex && draft.goal == GoalKind.LINE) tr("line {0} m", formatThousands((p.radiusM * 2).roundToInt()))
                                else tr("radius {0} m", formatThousands(p.radiusM.roundToInt()))) + " · " + heightText(p.place.alt),
                                if (i == draft.goalIndex && !p.place.alt.isFinite()) c.orange else c.mu)
                        }
                        if (i > 0) RoundButton("↑", tr("Move up")) { onChange(draft.copy(points = draft.points.toMutableList().also { l -> l.add(i - 1, l.removeAt(i)) })) }
                        Spacer(Modifier.width(4.dp))
                        RoundButton("✕", tr("Remove")) { onChange(draft.copy(points = draft.points.filterIndexed { j, _ -> j != i })) }
                    }
                }
            }
        }

        // Ways to add points.
        Kicker(tr("Add turnpoints"))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { WidePill(if (picking) tr("Hide saved places") else tr("From saved places"), onTogglePick, strong = draft.points.isEmpty()) }
            Box(Modifier.weight(1f)) { WidePill(tr("Pick on the map"), onMapPick) }
        }
        if (picking) {
            if (places.isEmpty()) Body(tr("No saved places yet. Add some on the Goal screen or import a .cup file."), c.mu, 14.sp)
            else Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
                places.forEachIndexed { i, p ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                    Row(Modifier.fillMaxWidth().clickable { onPickPlace(p) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Kicker(Coords.format(p.lat, p.lon) + " · " + heightText(p.alt))
                        }
                        Text("+", color = c.orange, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
        Kicker(tr("Import"))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { WidePill(tr("Open a file"), onImport) }
            Box(Modifier.weight(1f)) { WidePill(tr("Scan QR"), onScan) }
        }
        Body(tr("XCTrack tasks (.xctsk) and QR codes, and SeeYou waypoints (.cup), which go into saved places."), c.mu, 13.sp)
        // A task by its code: the one a meet director reads out, as XCTrack shares tasks.
        var code by remember { mutableStateOf("") }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) { BentoField(tr("Task code"), code, { code = it }, "baba") }
            Box(Modifier.weight(1f)) { WidePill(tr("Load by code"), { onLoadCode(code) }) }
        }
        if (draft.points.size >= 2) WidePill(tr("Share by code"), onShareCode)
        // Said here, beside the buttons: the notice at the top of the page is out of sight from down here.
        codeNote?.let { Body(it, c.sky, 15.sp) }
        if (draft.points.size >= 2) {
            Body(tr("The code is good for a month. Only the task goes to XContest's task service, nothing about you."), c.mu, 13.sp)
        }

        // Start and goal.
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Kicker(tr("Start"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StartDir.entries.forEach { d -> Choice(d.label + " cylinder", draft.startDir == d) { onChange(draft.copy(startDir = d)) } }
                }
                GatesField(draft.startGatesUtc) { onChange(draft.copy(startGatesUtc = it)) }
                if (draft.startGatesUtc.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StartType.entries.forEach { t -> Choice(t.label, draft.startType == t) { onChange(draft.copy(startType = t)) } }
                    }
                    Body(if (draft.startType == StartType.RACE) tr("Race: the time runs from the last gate before you start.")
                        else tr("Elapsed time: the time runs from when you start."), c.mu, 13.sp)
                }
                if (draft.sssIndex == null && draft.points.size >= 2)
                    Body(tr("No start point yet: tap a turnpoint and make it the start for gates to count."), c.mu, 13.sp)
                Kicker(tr("Goal"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoalKind.entries.forEach { g -> Choice(g.label, draft.goal == g) { onChange(draft.copy(goal = g)) } }
                }
                TimeField(tr("Deadline, UTC (optional)"), draft.deadlineUtc ?: "") { onChange(draft.copy(deadlineUtc = it.ifBlank { null })) }
                FinishHeightField(draft.finishAltM) { onChange(draft.copy(finishAltM = it)) }
                Kicker(tr("Distances measured on"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Earth.entries.forEach { e -> Choice(e.label, draft.earth == e) { onChange(draft.copy(earth = e)) } }
                }
                Body(if (draft.earth == Earth.WGS84) tr("WGS84: how competitions are scored today. Leave it unless the briefing says otherwise.")
                    else tr("FAI sphere: the older rule. A large cylinder's edge can lie tens of metres from where WGS84 puts it."), c.mu, 13.sp)
            }
        }

        // Final glide margin.
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Kicker(tr("Final glide margin"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Prefs.FINAL_GLIDE_MARGINS.forEach { m -> Choice("${m.roundToInt()} m", margin == m) { onMargin(m) } }
                }
                Body(tr("The Task page's final glide is an estimate from your polar, the MacCready setting and the wind, ") +
                    tr("with this much height kept over the goal."), c.mu, 13.sp)
            }
        }

        // Offline map.
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Kicker(tr("Map without signal"))
                Body(tr("Save the map around every turnpoint of this task while you still have signal."), c.tx, 14.sp)
                Pill(tr("Save map for this task"), onSaveMap, Modifier.fillMaxWidth(), strong = true)
                mapState?.let { Body(it, c.sky, 13.sp) }
            }
        }

        if (saved.isNotEmpty()) {
            Kicker(tr("Saved tasks"))
            Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
                saved.forEachIndexed { i, t ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                    Row(Modifier.fillMaxWidth().clickable { onOpenSaved(t) }.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Kicker(tr("{0} points · ", t.navCount) + gatesLine(t.startGatesUtc))
                        }
                        if (active?.name == t.name) {
                            Text(tr("Active"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.ok).padding(horizontal = 8.dp, vertical = 3.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        RoundButton("✕", tr("Delete")) { onDeleteSaved(t) }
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
    BentoField(tr("Start gates, UTC (e.g. 12:00, 12:15)"), text, { t ->
        text = t
        val p = t.split(',', ' ', ';').filter { it.isNotBlank() }
        if (p.all { TaskTime.clean(it) != null }) onChange(p.mapNotNull { TaskTime.clean(it) })
    }, "12:00", onTile = true, error = !ok)
}

/** Height needed in goal over the goal point, m; empty or 0 for none. */
@Composable
private fun FinishHeightField(value: Double, onChange: (Double) -> Unit) {
    var text by remember(value) { mutableStateOf(if (value > 0) value.roundToInt().toString() else "") }
    val v = text.trim().toIntOrNull()
    val ok = text.isBlank() || (v != null && v in 0..3000)
    BentoField(tr("Height needed over the goal, m (optional)"), text, { t ->
        text = t
        if (t.isBlank()) onChange(0.0) else t.trim().toIntOrNull()?.takeIf { it in 0..3000 }?.let { onChange(it.toDouble()) }
    }, "0", onTile = true, error = !ok)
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
            Text(tr("Turnpoint"), color = c.tx, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Kicker(Coords.format(tp.place.lat, tp.place.lon))
            BentoField(tr("Name"), name, { name = it }, tr("Kapsowar"))
            BentoField(tr("Height above sea level, m"), alt, { alt = it.filter { ch -> ch.isDigit() || ch == '-' } }, "1800", KeyboardType.Number)
            BentoField(tr("Radius, m"), radius, { radius = it.filter { ch -> ch.isDigit() } }, "400", KeyboardType.Number)
            if (kinds.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { kinds.forEach { k -> Choice(k.label, kind == k) { kind = k } } }
            else Kicker(if (isLast) tr("The last point is the goal.") else kinds.first().label)
            error?.let { Body(it, c.orange, 14.sp) }
            WidePill(tr("Save"), {
                val a = alt.toDoubleOrNull(); val r = radius.toDoubleOrNull()
                error = when {
                    name.isBlank() -> tr("Give the turnpoint a name.")
                    a == null || a < -500 || a > 9000 -> tr("Type its height in metres above sea level.")
                    r == null || r > 100_000 -> tr("Type the radius in metres.")
                    kind != TpKind.TAKEOFF && r < MIN_TP_RADIUS_M -> tr("The radius needs to be at least {0} m.", MIN_TP_RADIUS_M.roundToInt())
                    else -> null
                }
                if (error == null) onSave(Turnpoint(tp.place.copy(name = name.trim(), alt = a!!), r!!, if (kind in kinds) kind else kinds.first()))
            }, strong = true)
            WidePill(tr("Cancel"), onDismiss)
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
                RoundButton("‹", tr("Back"), onClose)
                Spacer(Modifier.width(10.dp))
                Text(tr("Long-press to add a turnpoint"), color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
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
