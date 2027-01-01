package com.paraglidingatlas.garud.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.AirspaceStore
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.TerrainStore
import com.paraglidingatlas.garud.record.SafetyFeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/*
 * The live screen's view of the safety layers (I2, I3, beta): height above ground for the Thermal and Glide
 * pages, the ground to the goal for the goal horizon, and the warning banner in the status-row slot.
 */

/** Wording used wherever airspace or terrain shows. */
val SAFETY_BETA: String get() = tr("Beta: do not rely on it")

/** What the live pages read from the safety layers. Provided by [LiveScreen]; screenshots provide their own. */
data class SafetyView(
    /** Height above ground, metres; null when there is no terrain tile here. */
    val aglM: Double? = null,
    /** Terrain along the line from the glider to the goal, metres above the goal; null without tiles. */
    val goalProfile: List<Double?>? = null,
    /** False on Android below 14: GPS height not turned into height above sea level, so AGL shows as "AGL ~". */
    val corrected: Boolean = true
)

val LocalSafety = compositionLocalOf { SafetyView() }

/** The safety banner to show now, or null; each stays [SafetyFeed.BANNER_MS] from when it was raised. */
@Composable
fun rememberSafetyBanner(): SafetyFeed.Banner? {
    val latest by SafetyFeed.banner.collectAsStateWithLifecycle()
    var shown by remember { mutableStateOf<SafetyFeed.Banner?>(null) }
    LaunchedEffect(latest?.id) {
        val b = latest
        val left = if (b == null) 0L else b.leftMs(System.currentTimeMillis())
        if (b == null || left <= 0) { shown = null; return@LaunchedEffect }
        shown = b
        kotlinx.coroutines.delay(left)
        shown = null
    }
    return shown
}

/** The live safety readings, for [LocalSafety]. */
@Composable
fun rememberSafetyView(): SafetyView {
    val l by SafetyFeed.live.collectAsStateWithLifecycle()
    return SafetyView(l.aglM, l.goalProfile, l.corrected)
}

/** An airspace or terrain warning in the status row's slot: orange for warnings, sky for notes. Two lines at most. */
@Composable
fun SafetyBanner(b: SafetyFeed.Banner, modifier: Modifier = Modifier) {
    val c = LocalBento.current
    val warning = b.kind != SafetyFeed.Kind.INFO
    val bg = if (warning) c.orange else c.sky.copy(alpha = 0.22f)
    val fg = if (warning) Color.White else c.tx
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(bg).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (b.beta) {
            Text("BETA", color = if (warning) c.orange else Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (warning) Color.White else c.sky).padding(horizontal = 5.dp, vertical = 2.dp))
            Spacer(Modifier.width(8.dp))
        } else {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (warning) Color.White else c.sky))
            Spacer(Modifier.width(10.dp))
        }
        Text(b.text, color = fg, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * "AGL 340 m" with a small beta mark for a tile's top row, or "AGL —" without terrain. "AGL ~" where the
 * height is uncorrected (Android below 14, see [SafetyView.corrected]).
 */
@Composable
fun AglKicker(color: Color = LocalBento.current.mu) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val s = LocalSafety.current
    val agl = s.aglM
    val label = if (s.corrected) "AGL" else "AGL ~"
    Row(verticalAlignment = Alignment.CenterVertically) {
        Kicker(if (agl == null) "$label —" else "$label ${u.alt(agl)} ${u.alt}", if (agl != null && agl < 150) c.orange else color)
        Spacer(Modifier.width(3.dp))
        BetaMark()
    }
}

/** The small "beta" mark next to an airspace or terrain reading. */
@Composable
fun BetaMark(color: Color = LocalBento.current.orange) {
    Text("beta", color = color, fontSize = 9.sp, lineHeight = 10.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
}

/** Keeps airspace fresh without the pilot asking: when the app opens with a key and the area's copy is missing or a week old. */
object AirspaceRefresh {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var done = false

    fun onAppOpen(context: Context) {
        if (done) return
        done = true
        val app = context.applicationContext
        TerrainStore.init(app)
        scope.launch {
            val p = Settings.state.value
            val goal = Places.goal.value
            val here = Here.lastKnown(app)
            val lat = goal?.lat ?: here?.latitude ?: return@launch
            val lon = goal?.lon ?: here?.longitude ?: return@launch
            if (AirspaceStore.hasKey(p) || AirspaceStore.hasOwn(app)) {
                AirspaceStore.loadNear(app, lat, lon)
                if (AirspaceStore.hasKey(p) && AirspaceStore.needsRefresh(app, lat, lon)) {
                    // No signal or a refused key: the saved copy stays, nothing is shown.
                    try { AirspaceStore.download(app, lat, lon, AirspaceStore.key(p)) } catch (_: Exception) {}
                }
            }
            // Step 12: OpenStreetMap's flying sites for the same place, asked again after a month.
            if (p.osmSites) {
                com.paraglidingatlas.garud.data.OsmSiteStore.loadNear(app, lat, lon)
                if (com.paraglidingatlas.garud.data.OsmSiteStore.needsRefresh(app, lat, lon)) {
                    try { com.paraglidingatlas.garud.data.OsmSiteStore.download(app, lat, lon) } catch (_: Exception) {}
                }
            }
            // Step 6: cables for the same place, asked again after a month.
            if (p.cables) {
                com.paraglidingatlas.garud.data.CableStore.loadNear(app, lat, lon)
                if (com.paraglidingatlas.garud.data.CableStore.needsRefresh(app, lat, lon)) {
                    try { com.paraglidingatlas.garud.data.CableStore.download(app, lat, lon) } catch (_: Exception) {}
                }
            }
        }
    }
}

/** Goal screen: download airspace for the area (60 km) in the background; [onState] gets lines to show. */
fun saveAirspaceFor(context: Context, lat: Double, lon: Double, place: String, onState: (String) -> Unit) {
    val app = context.applicationContext
    val p = Settings.state.value
    if (!AirspaceStore.hasKey(p)) { onState(tr("Airspace needs an OpenAIP key: add one in Settings.")); return }
    onState(tr("Saving airspace…"))
    CoroutineScope(Dispatchers.IO).launch {
        val msg = try {
            val n = AirspaceStore.download(app, lat, lon, AirspaceStore.key(p))
            tr("Airspace saved: {0} areas within {1} km of {2}. {3}.", n, AirspaceStore.AREA_RADIUS_M / 1000, place, SAFETY_BETA)
        } catch (e: Exception) {
            tr("Airspace not saved: {0}. The last saved copy is kept.", e.message ?: tr("no signal"))
        }
        launch(Dispatchers.Main) { onState(msg) }
    }
}

/** Step 6: download cables and power lines for the area in the background; [onState] gets lines to show. */
fun saveCablesFor(context: Context, lat: Double, lon: Double, onState: (String) -> Unit) {
    val app = context.applicationContext
    // Step 12: OpenStreetMap's flying sites for the same area, quietly: the cable line below reports for both servers.
    if (Settings.state.value.osmSites) CoroutineScope(Dispatchers.IO).launch {
        try { com.paraglidingatlas.garud.data.OsmSiteStore.download(app, lat, lon) } catch (_: Exception) {}
    }
    // Step 24: roads and huts for the Emergency page, quietly too.
    CoroutineScope(Dispatchers.IO).launch {
        try { com.paraglidingatlas.garud.data.EmergencyStore.download(app, lat, lon) } catch (_: Exception) {}
    }
    if (!Settings.state.value.cables) return
    onState(tr("Saving cables and power lines…"))
    CoroutineScope(Dispatchers.IO).launch {
        val msg = try {
            val n = com.paraglidingatlas.garud.data.CableStore.download(app, lat, lon)
            tr("Cables saved: {0} known to OpenStreetMap. Many low cables are on no map.", n)
        } catch (e: Exception) {
            tr("Cables not saved: {0}. The last saved copy is kept.", e.message ?: tr("no signal"))
        }
        launch(Dispatchers.Main) { onState(msg) }
    }
}

/** Goal screen: download terrain for the area in the background, with progress lines for [onState]. */
fun saveTerrainFor(context: Context, lat: Double, lon: Double, onState: (String) -> Unit) {
    val app = context.applicationContext
    CoroutineScope(Dispatchers.IO).launch {
        var last = 0L
        val failed = TerrainStore.saveArea(app, lat, lon) { done, total ->
            val now = System.currentTimeMillis()
            if (now - last > 300 || done == total) {
                last = now
                launch(Dispatchers.Main) { onState(tr("Saving terrain: {0} of {1}", done, total)) }
            }
        }
        launch(Dispatchers.Main) {
            onState(if (failed == 0) tr("Terrain saved for height above ground. {0}.", SAFETY_BETA) else tr("Terrain saved, but {0} tiles failed. Try again with better signal.", failed))
        }
    }
}

/** Age line for the Goal screen: "Airspace saved 3 days ago", orange past 28 days. Null when nothing is saved. */
fun airspaceAgeLine(savedMs: Long?, nowMs: Long = System.currentTimeMillis()): String? {
    savedMs ?: return null
    val d = ((nowMs - savedMs) / 86_400_000.0).roundToInt().coerceAtLeast(0)
    return when {
        d > AirspaceStore.OLD_DAYS -> tr("Airspace data is {0} days old", d)
        d == 0 -> tr("Airspace saved today")
        d == 1 -> tr("Airspace saved yesterday")
        else -> tr("Airspace saved {0} days ago", d)
    }
}

/**
 * Draws the ground along the line to the goal under the goal horizon: [profile] runs from the glider ([left])
 * to the goal ([right]) in metres above the goal; [y] maps such a height to the canvas. Ground below the goal
 * is cut at the baseline, ground above the top of the scale at the top.
 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGoalTerrain(
    profile: List<Double?>, left: Float, right: Float, ground: Float, top: Float, y: (Double) -> Float
) {
    if (profile.size < 2) return
    val path = androidx.compose.ui.graphics.Path()
    var open = false
    profile.forEachIndexed { i, h ->
        val x = left + (right - left) * i / (profile.size - 1)
        if (h == null) {
            if (open) { path.lineTo(x, ground); path.close(); open = false }
            return@forEachIndexed
        }
        val yy = y(h).coerceIn(top, ground)
        if (!open) { path.moveTo(x, ground); path.lineTo(x, yy); open = true } else path.lineTo(x, yy)
        if (i == profile.size - 1) { path.lineTo(x, ground); path.close(); open = false }
    }
    drawPath(path, Color(0xFF8D7B5A).copy(alpha = 0.55f))
}
