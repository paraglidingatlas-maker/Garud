package com.paraglidingatlas.garud.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.Coords
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.WeatherPlace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** Where the phone is, from the location service. Asks for a fresh fix and falls back to the last known one. */
object Here {
    fun allowed(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun lastKnown(context: Context): Location? {
        if (!allowed(context)) return null
        val lm = context.getSystemService(LocationManager::class.java)
        return lm.getProviders(true).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    fun fresh(context: Context, onResult: (Location?) -> Unit) {
        if (!allowed(context)) { onResult(null); return }
        val lm = context.getSystemService(LocationManager::class.java)
        if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) { onResult(lastKnown(context)); return }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            lm.getCurrentLocation(LocationManager.GPS_PROVIDER, CancellationSignal(), context.mainExecutor) { onResult(it ?: lastKnown(context)) }
        } else {
            @Suppress("DEPRECATION")
            lm.requestSingleUpdate(LocationManager.GPS_PROVIDER, { onResult(it) }, android.os.Looper.getMainLooper())
        }
    }
}

/** A landing point from the logbook, offered as a goal. */
class Landing(val label: String, val place: Place)

private fun landingsFrom(context: Context): List<Landing> {
    val fmt = SimpleDateFormat("d MMM yyyy, HH:mm", com.paraglidingatlas.garud.data.Lang.locale)
    return FlightStore.list(context).sortedByDescending { it.startMs }.take(20).mapNotNull { s ->
        val f = FlightStore.load(context, s.id) ?: return@mapNotNull null
        val last = f.samples.lastOrNull() ?: return@mapNotNull null
        val first = f.samples.first()
        if (Stats.haversine(first.lat, first.lon, last.lat, last.lon) < 200) return@mapNotNull null
        val label = tr("Landed ") + fmt.format(Date(last.t)) + if (DemoFlights.isDemo(s.id)) tr(" · sample") else ""
        Landing(label, Place(tr("Landing ") + SimpleDateFormat("d MMM", com.paraglidingatlas.garud.data.Lang.locale).format(Date(last.t)), last.lat, last.lon, last.gpsAlt))
    }
}

/** Before take-off: pick the goal or landing field for the next flight, and keep the map for offline use. */
@Composable
fun GoalScreen(onBack: () -> Unit, onMap: () -> Unit, onTask: () -> Unit = {}) { // Wave 4, I4-task: onTask
    val context = LocalContext.current
    val goal by Places.goal.collectAsStateWithLifecycle()
    val places by Places.all.collectAsStateWithLifecycle()
    var landings by remember { mutableStateOf<List<Landing>>(emptyList()) }
    var here by remember { mutableStateOf(Here.lastKnown(context)) }
    var locating by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<Pair<Place?, Boolean>?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var mapState by remember { mutableStateOf<String?>(null) }
    // Airspace and terrain (I2, I3, beta).
    var airState by remember { mutableStateOf<String?>(null) }
    var terrainState by remember { mutableStateOf<String?>(null) }
    var cableState by remember { mutableStateOf<String?>(null) } // Step 6
    var airAge by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { landings = withContext(Dispatchers.IO) { landingsFrom(context) } }
    LaunchedEffect(goal, here, airState) {
        val centre = goal?.let { it.lat to it.lon } ?: here?.let { it.latitude to it.longitude }
        airAge = centre?.let { (la, lo) -> withContext(Dispatchers.IO) { airspaceAgeLine(com.paraglidingatlas.garud.data.AirspaceStore.savedMsNear(context, la, lo)) } }
    }

    fun locate() {
        locating = true
        Here.fresh(context) { loc ->
            locating = false
            here = loc
            if (loc == null) notice = tr("No position yet. Turn on location and stand where the phone can see the sky.")
            else dialog = Place("", loc.latitude, loc.longitude, if (loc.hasAltitude()) loc.altitude else Double.NaN) to false
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) locate() else notice = tr("Garud needs location permission to mark where you are.")
    }

    fun saveAirspace() {
        val centre = goal?.let { it.lat to it.lon } ?: here?.let { it.latitude to it.longitude }
        if (centre == null) { airState = tr("Set a goal or mark where you are first."); return }
        saveAirspaceFor(context, centre.first, centre.second, goal?.name ?: "here") { airState = it }
    }

    fun saveMap(wide: Boolean = false) {
        val centre = goal?.let { it.lat to it.lon } ?: here?.let { it.latitude to it.longitude }
        if (centre == null) { mapState = tr("Set a goal or mark where you are first."); return }
        // The same button saves terrain for height above ground, and airspace when there is a key.
        saveAreaOffline(context, centre.first, centre.second, goal?.name ?: "here",
            onMap = { mapState = it }, onTerrain = { terrainState = it }, onAirspace = { airState = it }, onCables = { cableState = it }, wide = wide)
    }

    // Weather (I5): a short line for the goal.
    val goalWeather = rememberWeather().second.saved?.takeIf { s -> goal?.let { WeatherPlace(it.name, it.lat, it.lon).key } == s.place.key }
    val units = LocalUnits.current

    GoalContent(
        goal = goal,
        places = places,
        landings = landings,
        here = here?.let { it.latitude to it.longitude },
        locating = locating,
        notice = notice,
        mapState = mapState,
        onBack = onBack,
        onHere = { if (Here.allowed(context)) locate() else permission.launch(Manifest.permission.ACCESS_FINE_LOCATION) },
        onType = { dialog = null to true },
        onMap = onMap,
        onLanding = { dialog = it.place to false },
        onPick = { Places.setGoal(context, it) },
        onRemove = { Places.remove(context, it) },
        onClear = { Places.setGoal(context, null) },
        onSaveMap = { saveMap() },
        onSaveWide = { saveMap(wide = true) },
        terrainState = listOfNotNull(terrainState, cableState).joinToString("\n").ifEmpty { null },
        airspaceState = airState,
        airspaceAge = airAge,
        savedLines = rememberSavedLines(goal?.let { it.lat to it.lon } ?: here?.let { it.latitude to it.longitude }, listOf(airState, cableState, terrainState)),
        savedWhere = goal?.name ?: tr("where you are"),
        onSaveAirspace = ::saveAirspace,
        weatherLine = goalWeather?.let { weatherLine(it, units) },
        onTask = onTask // Wave 4, I4-task
    )

    dialog?.let { (start, typed) ->
        PlaceDialog(start, typed, if (typed) tr("Type a place") else tr("Name this place"),
            onSave = { p, asGoal -> Places.add(context, p, asGoal); dialog = null },
            onDismiss = { dialog = null })
    }
}

@Composable
fun GoalContent(
    goal: Place?,
    places: List<Place>,
    landings: List<Landing>,
    here: Pair<Double, Double>?,
    locating: Boolean,
    notice: String?,
    mapState: String?,
    onBack: () -> Unit,
    onHere: () -> Unit,
    onType: () -> Unit,
    onMap: () -> Unit,
    onLanding: (Landing) -> Unit,
    onPick: (Place) -> Unit,
    onRemove: (Place) -> Unit,
    onClear: () -> Unit,
    onSaveMap: () -> Unit,
    onSaveWide: () -> Unit = {},
    // Airspace and terrain (I2, I3, beta).
    terrainState: String? = null,
    airspaceState: String? = null,
    airspaceAge: String? = null,
    /** Step 23: how old each kind of saved data is for the goal. */
    savedLines: List<SavedLine> = emptyList(),
    savedWhere: String = "",
    onSaveAirspace: () -> Unit = {},
    /** A short forecast line for the goal, or null. */
    weatherLine: String? = null,
    /** Wave 4, I4-task: opens the Task screen; null hides the button. */
    onTask: (() -> Unit)? = null
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Before take-off"), tr("Goal"), onBack)
        Spacer(Modifier.height(2.dp))

        // The goal now.
        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(if (goal != null) tr("Flying to") else tr("No goal set"), Color(0xFF9BA3AF))
                Big(goal?.name ?: tr("Take-off only"), 30.sp, Color.White)
                if (goal != null) {
                    Kicker(Coords.format(goal.lat, goal.lon) + "  ·  ${formatThousands(goal.alt.roundToInt())} m", Color(0xFF9BA3AF))
                    here?.let { (la, lo) ->
                        val d = Stats.haversine(la, lo, goal.lat, goal.lon)
                        Kicker(tr("{0} {1} from here", LocalUnits.current.dist(d), LocalUnits.current.dist), Color(0xFF9BA3AF))
                    }
                    weatherLine?.let { Body(it, Color(0xFFCDD2DA), 14.sp) }
                    Spacer(Modifier.height(4.dp))
                    Pill(tr("Clear goal"), onClear)
                } else {
                    Body(tr("The Glide page then shows the way back to take-off. Set a goal to see the goal horizon: whether you reach it, and with how much height."),
                        Color(0xFFCDD2DA), 14.sp)
                }
            }
        }

        // Ways to add one.
        Kicker(tr("Add a goal or landing field"))
        WidePill(if (locating) tr("Finding your position…") else tr("Use where I am now"), onHere, strong = true)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { WidePill(tr("Pick on the map"), onMap) }
            Box(Modifier.weight(1f)) { WidePill(tr("Type coordinates"), onType) }
        }
        notice?.let { Body(it, c.orange, 14.sp) }
        // Wave 4, I4-task: a task with turnpoints, start and goal, built here or imported from XCTrack.
        onTask?.let { WidePill(tr("Task: turnpoints, start and goal"), it) }

        if (places.isNotEmpty()) {
            Kicker(tr("Saved places"))
            Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
                places.forEachIndexed { i, p ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                    PlaceRow(p.name, Coords.format(p.lat, p.lon) + " · ${formatThousands(p.alt.roundToInt())} m", p == goal, { onPick(p) }, { onRemove(p) })
                }
            }
        }

        if (landings.isNotEmpty()) {
            Kicker(tr("Where past flights landed"))
            Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
                landings.take(6).forEachIndexed { i, l ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                    PlaceRow(l.label, Coords.format(l.place.lat, l.place.lon), false, { onLanding(l) }, null)
                }
            }
        }

        // Offline map.
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Kicker(tr("Map without signal"))
                Body(tr("Save the map for {0} km around {1} while you still have signal. ", Maps.AREA_RADIUS_KM.roundToInt(), if (goal != null) tr("the goal") else tr("where you are")) +
                    tr("Map tiles you look at are kept on the phone too. Terrain, airspace and cables are saved with it."), c.tx, 14.sp)
                Pill(tr("Save map for this area"), onSaveMap, Modifier.fillMaxWidth(), strong = true)
                Pill(tr("Save a wider map: {0} km", Maps.WIDE_RADIUS_KM), onSaveWide, Modifier.fillMaxWidth())
                Body(tr("The wider map is for cross-country: full detail near, less detail far out. About 600 map tiles, so use Wi-Fi when you can."), c.mu, 12.sp)
                mapState?.let { Body(it, c.sky, 13.sp) }
                terrainState?.let { Body(it, c.sky, 13.sp) }
            }
        }
        AirspaceTile(goal != null, airspaceState, airspaceAge, onSaveAirspace)
        SavedDataTile(savedLines, savedWhere)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PlaceRow(title: String, sub: String, chosen: Boolean, onClick: () -> Unit, onRemove: (() -> Unit)?) {
    val c = LocalBento.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Kicker(sub)
        }
        if (chosen) {
            Text(tr("Goal"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.ok).padding(horizontal = 8.dp, vertical = 3.dp))
            Spacer(Modifier.width(8.dp))
        }
        if (onRemove != null) RoundButton("✕", tr("Remove"), onRemove) else Text("›", color = c.mu, fontSize = 22.sp)
    }
}

/** Full-screen map on the ground: look around (tiles stay cached), long-press to mark a place. */
@Composable
fun MapScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val goal by Places.goal.collectAsStateWithLifecycle()
    val places by Places.all.collectAsStateWithLifecycle()
    val here = remember { Here.lastKnown(context) }
    var dialog by remember { mutableStateOf<Place?>(null) }
    var recentre by remember { mutableStateOf(0) }
    var showFlown by remember { mutableStateOf(false) } // G1, builder C: "Where you have flown", off each time
    val flown = rememberWhereFlown(showFlown) // G1, builder C
    val c = LocalBento.current
    val me = here?.let { org.osmdroid.util.GeoPoint(it.latitude, it.longitude) }
    // Saved airspace around the goal or here (I2, beta), read off the main thread.
    val air by com.paraglidingatlas.garud.data.AirspaceStore.near.collectAsStateWithLifecycle()
    LaunchedEffect(goal) {
        val la = goal?.lat ?: here?.latitude ?: return@LaunchedEffect
        val lo = goal?.lon ?: here?.longitude ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            com.paraglidingatlas.garud.data.AirspaceStore.loadNear(context, la, lo)
            com.paraglidingatlas.garud.data.CableStore.loadNear(context, la, lo) // Step 6
            com.paraglidingatlas.garud.data.OsmSiteStore.loadNear(context, la, lo) // Step 12
        }
    }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        FlightMap(
            MapMarks(me = me, goal = goal, places = places, airspaces = air?.items.orEmpty(), flown = flown), // G1, builder C: flown
            Modifier.fillMaxSize(),
            follow = false,
            zoom = 12.0,
            centre = goal?.let { org.osmdroid.util.GeoPoint(it.lat, it.lon) } ?: me ?: org.osmdroid.util.GeoPoint(DemoFlights.LAUNCH_LAT, DemoFlights.LAUNCH_LON),
            recentre = recentre,
            onLongPress = { la, lo -> dialog = Place("", la, lo, Double.NaN) }
        )
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton("‹", tr("Back"), onBack)
            Spacer(Modifier.width(10.dp))
            Text(tr("Long-press to mark a place"), color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(c.tile).padding(horizontal = 12.dp, vertical = 9.dp))
            Spacer(Modifier.weight(1f))
            if (me != null) RoundButton("◎", tr("Centre on me")) { recentre++ }
        }
        WhereFlownSwitch(showFlown, { showFlown = it }, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 28.dp)) // G1, builder C
    }
    dialog?.let { start ->
        PlaceDialog(start, false, tr("Name this place"),
            onSave = { p, asGoal -> Places.add(context, p, asGoal); dialog = null },
            onDismiss = { dialog = null })
    }
}

/** "Save airspace for this area" with its beta label, the age of the saved copy and the last result. */
@Composable
private fun AirspaceTile(hasGoal: Boolean, state: String?, age: String?, onSave: () -> Unit) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Kicker(tr("Airspace"), modifier = Modifier.weight(1f))
                Text("BETA", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(c.orange).padding(horizontal = 6.dp, vertical = 2.dp))
            }
            Body(tr("Warns in flight near controlled and restricted airspace within {0} km of ", com.paraglidingatlas.garud.data.AirspaceStore.AREA_RADIUS_M / 1000) +
                (if (hasGoal) tr("the goal") else tr("where you are")) + tr(". Data from OpenAIP. {0}. Check the official charts and NOTAMs.", SAFETY_BETA), c.tx, 14.sp)
            Pill(tr("Save airspace for this area"), onSave, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
            age?.let { Body(it, if (it.startsWith(tr("Airspace data is"))) c.orange else c.mu, 13.sp) }
            state?.let { Body(it, c.sky, 13.sp) }
        }
    }
}

// Wave 4, P3: the Goal screen's "Save map for this area" as one call other screens can use (the Site screen).
/**
 * Saves map tiles ([Maps.AREA_RADIUS_KM] around the point), terrain, and airspace when there is an OpenAIP key,
 * all in the background. Each callback gets progress and result lines for its part, on the main thread.
 */
fun saveAreaOffline(
    context: Context, lat: Double, lon: Double, name: String,
    onMap: (String) -> Unit, onTerrain: (String) -> Unit = {}, onAirspace: (String) -> Unit = {}, onCables: (String) -> Unit = {},
    /** Step 7: after the detailed map, also the wider rings with less detail ([Maps.WIDE_RINGS]). */
    wide: Boolean = false
) {
    saveTerrainFor(context, lat, lon, onTerrain)
    saveCablesFor(context, lat, lon, onCables) // Step 6
    if (com.paraglidingatlas.garud.data.AirspaceStore.hasKey(com.paraglidingatlas.garud.data.Settings.state.value)) saveAirspaceFor(context, lat, lon, name, onAirspace)
    onMap(tr("Starting…"))
    fun done(failed: Int, km: Int) =
        onMap(if (failed == 0) tr("Map saved for {0} km around {1}.", km, name) else tr("Saved, but {0} tiles failed. Try again with better signal.", failed))
    Maps.saveArea(context, lat, lon,
        onProgress = { done, total -> onMap(tr("Saving map tiles: {0} of {1}", done, total)) },
        onDone = { failed ->
            if (!wide) done(failed, Maps.AREA_RADIUS_KM.roundToInt())
            else Maps.saveWide(context, lat, lon,
                onProgress = { d, t -> onMap(tr("Saving the wider map: {0} of {1}", d, t)) },
                onDone = { f -> done(failed + f, Maps.WIDE_RADIUS_KM) })
        })
}
