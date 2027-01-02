package com.paraglidingatlas.garud.ui

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.ReliefStyle
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.l10n.tr
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource
import org.osmdroid.util.GeoPoint

private val ReliefInk = Color(0xFF14171C)

/**
 * Step 29: the new map engine (MapLibre), kept behind this one file. It draws the map on the phone from height data,
 * so it stays sharp at any zoom. Used on the debrief map only until the owner has seen it on his phone.
 */
object ReliefEngine {
    /**
     * A map view showing [style] (from [ReliefStyle.json]) around [centre] at [zoom]. Null when the engine cannot
     * start on this phone: the caller then shows the old map. [onFail] is called if the map cannot load later.
     * The caller passes the screen's life on with onStart, onResume, onPause, onStop and onDestroy.
     */
    fun view(context: Context, style: String, centre: DoubleArray, zoom: Double, onFail: () -> Unit = {}, onMap: (MapLibreMap) -> Unit = {}): MapView? = try {
        MapLibre.getInstance(context.applicationContext)
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true) // a texture can sit in a scrolling page with rounded corners; a surface cannot
            .logoEnabled(false).attributionEnabled(false).compassEnabled(false)
            .rotateGesturesEnabled(false).tiltGesturesEnabled(false) // north up and flat: there is no 3D ground yet
            .minZoomPreference(4.0).maxZoomPreference(15.5)
            .camera(CameraPosition.Builder().target(LatLng(centre[0], centre[1])).zoom(zoom).build())
        MapView(context, options).apply {
            onCreate(null)
            addOnDidFailLoadingMapListener { onFail() }
            getMapAsync { map -> map.setStyle(Style.Builder().fromJson(style)) { onMap(map) } }
        }
    } catch (t: Throwable) { null } // also a missing native library, which is an Error, not an Exception

    /** Whether the phone has a connection: the new map's ground comes from the network (it keeps what it has shown). */
    fun online(context: Context): Boolean = try {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm?.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    } catch (_: Exception) { false }
}

/** The new map in a Compose screen. Calls [onFail] once if it cannot be shown. */
@SuppressLint("ClickableViewAccessibility")
@Composable
private fun ReliefMap(style: String, marks: String, bounds: DoubleArray, modifier: Modifier, onFail: () -> Unit) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val fail = rememberUpdatedState(onFail)
    BoxWithConstraints(modifier) {
        val zoom = ReliefStyle.zoom(bounds, maxWidth.value.toDouble(), maxHeight.value.toDouble())
        val mapNow = remember { arrayOfNulls<MapLibreMap>(1) }
        val view = remember(style) {
            mapNow[0] = null
            ReliefEngine.view(ctx, style, doubleArrayOf((bounds[0] + bounds[2]) / 2, (bounds[1] + bounds[3]) / 2), zoom,
                onFail = { fail.value() }, onMap = { mapNow[0] = it })
        }
        if (view == null) { LaunchedEffect(Unit) { fail.value() }; return@BoxWithConstraints }
        DisposableEffect(view, lifecycle) {
            var started = false; var resumed = false
            val watch = LifecycleEventObserver { _, e ->
                when (e) {
                    Lifecycle.Event.ON_START -> if (!started) { view.onStart(); started = true }
                    Lifecycle.Event.ON_RESUME -> if (!resumed) { view.onResume(); resumed = true }
                    Lifecycle.Event.ON_PAUSE -> if (resumed) { view.onPause(); resumed = false }
                    Lifecycle.Event.ON_STOP -> if (started) { view.onStop(); started = false }
                    else -> {}
                }
            }
            lifecycle.addObserver(watch) // brings the map up to where the screen is now
            onDispose {
                lifecycle.removeObserver(watch)
                try {
                    if (resumed) view.onPause()
                    if (started) view.onStop()
                    view.onDestroy()
                } catch (_: Throwable) {}
            }
        }
        androidx.compose.runtime.key(view) { AndroidView(
            factory = {
                view.apply {
                    // Inside a scrolling page: a finger that lands on the map moves the map, not the page.
                    setOnTouchListener { v, e -> if (e.actionMasked == MotionEvent.ACTION_DOWN) v.parent?.requestDisallowInterceptTouchEvent(true); false }
                }
            },
            update = {
                // Photos are found a moment after the page opens: only the marks change, the map stays.
                try { mapNow[0]?.style?.getSourceAs<GeoJsonSource>("marks")?.setGeoJson(marks) } catch (_: Throwable) {}
            },
            modifier = Modifier.fillMaxSize()
        ) }
    }
}

/**
 * The debrief's track map. New engine when it is switched on, the phone is online and the engine starts; else the
 * old map. A small switch on the map lets the pilot compare the two, and "Full screen" opens it large.
 */
@Composable
fun DebriefMap(
    path: List<DoubleArray>, colours: List<Int>?, photos: List<DoubleArray>, alts: List<Double>,
    /** For the old map: its own zoom number and centre, as before. */
    oldZoom: Double, oldCentre: GeoPoint, modifier: Modifier = Modifier
) {
    var full by rememberSaveable { mutableStateOf(false) }
    DebriefMapBody(path, colours, photos, alts, oldZoom, oldCentre, modifier, full = false) { full = true }
    if (full) Dialog(onDismissRequest = { full = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            DebriefMapBody(path, colours, photos, alts, oldZoom + 1, oldCentre, Modifier.fillMaxSize(), full = true) { full = false }
        }
    }
}

@Composable
private fun DebriefMapBody(
    path: List<DoubleArray>, colours: List<Int>?, photos: List<DoubleArray>, alts: List<Double>,
    oldZoom: Double, oldCentre: GeoPoint, modifier: Modifier, full: Boolean, onFull: () -> Unit
) {
    val ctx = LocalContext.current
    val wanted = Settings.state.collectAsStateWithLifecycle().value.newMap
    var failed by remember { mutableStateOf(false) }
    var online by remember { mutableStateOf(ReliefEngine.online(ctx)) }
    val inspection = LocalInspectionMode.current
    val useNew = wanted && !failed && online && !inspection
    Box(modifier) {
        if (useNew) {
            val range = remember(alts) { ReliefStyle.range(alts) }
            // The photos of the moment the map is made are in the style; later ones arrive through the marks.
            val style = remember(path, colours, range) { ReliefStyle.json(range, path, colours, photos) }
            val marks = remember(path, photos) { ReliefStyle.flight(path, null, photos).second.toString() }
            val bounds = remember(path) { ReliefStyle.bounds(path) }
            ReliefMap(style, marks, bounds, Modifier.fillMaxSize()) { failed = true }
            Text(
                ReliefStyle.CREDIT, color = ReliefInk, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
                modifier = Modifier.align(Alignment.BottomStart).background(Color.White.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 2.dp)
            )
        } else {
            FlightMap(
                MapMarks(path = path, takeoff = path.firstOrNull()?.let { GeoPoint(it[0], it[1]) }, pathColors = colours, photos = photos),
                Modifier.fillMaxSize(), follow = false, zoom = oldZoom, centre = oldCentre
            )
        }
        if (inspection) return@Box
        // New or old: the pilot compares them in place. What cannot be shown says why.
        Row(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.92f))) {
            MapPill(tr("New map"), on = useNew) { failed = false; online = ReliefEngine.online(ctx); Settings.update(ctx.applicationContext) { it.copy(newMap = true) } }
            MapPill(tr("Old map"), on = !useNew) { Settings.update(ctx.applicationContext) { it.copy(newMap = false) } }
        }
        if (wanted && !useNew) Text(
            if (!online) tr("The new map needs signal") else tr("The new map did not start on this phone"),
            color = ReliefInk, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 52.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.92f)).padding(horizontal = 10.dp, vertical = 6.dp)
        )
        Text(
            if (full) tr("Close") else tr("Full screen"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(50)).background(ReliefInk)
                .clickable(role = Role.Button, onClick = onFull).padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun MapPill(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label, color = if (on) Color.White else ReliefInk, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) ReliefInk else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp)
    )
}
