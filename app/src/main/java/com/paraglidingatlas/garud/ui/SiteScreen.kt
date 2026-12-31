package com.paraglidingatlas.garud.ui

// Wave 4, P3: one site of the Atlas guide.

import android.graphics.Paint
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Site
import com.paraglidingatlas.garud.data.SiteHazard
import com.paraglidingatlas.garud.data.SitePoint
import com.paraglidingatlas.garud.data.SiteRegion
import com.paraglidingatlas.garud.data.SiteStore
import com.paraglidingatlas.garud.data.SiteWind
import com.paraglidingatlas.garud.data.WeatherPlace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

val NOT_CHECKED: String get() = tr("Not yet checked by the Atlas guide")

/** A site's point as a saved place. Null when its height is unknown (a place needs one for the glide maths). */
fun sitePlace(p: SitePoint, landing: Boolean): Place? =
    if (p.alt.isNaN()) null else Place(if (landing) p.name else "${p.name} take-off", p.lat, p.lon, p.alt)

/** Where "Weather here" asks for: the main take-off, else the Atlas area centre. */
fun siteWeatherPlace(s: Site): WeatherPlace = s.takeoffs.firstOrNull()?.let { WeatherPlace(s.name, it.lat, it.lon, it.alt) }
    ?: WeatherPlace("${s.name} area", s.areaLat, s.areaLon)

@Composable
fun SiteScreen(id: String, onBack: () -> Unit, onWeather: (WeatherPlace) -> Unit) {
    val context = LocalContext.current
    val atlas by SiteStore.atlas.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { SiteStore.load(context) } }
    // G0, E3; review fix: demo mode logs nothing (sample = demo).
    val prefs by com.paraglidingatlas.garud.data.Settings.state.collectAsStateWithLifecycle()
    val demo = prefs.demo
    LaunchedEffect(id) { com.paraglidingatlas.garud.game.ActivityStore.log(context, com.paraglidingatlas.garud.game.ActivityKind.SITE_OPENED, id, sample = demo) }
    // G1 fix X: the briefing counts as read once the pilot has scrolled past the hazards (or to the end of the page).
    var read by remember(id) { mutableStateOf(false) }
    val onRead = {
        if (!read) {
            read = true
            com.paraglidingatlas.garud.game.ActivityStore.log(context, com.paraglidingatlas.garud.game.ActivityKind.SITE_READ, id, sample = demo)
        }
    }
    val site = atlas?.site(id)
    val region = site?.let { atlas?.region(it.regionId) }
    var notice by remember { mutableStateOf<String?>(null) }
    var mapState by remember { mutableStateOf<String?>(null) }
    var terrainState by remember { mutableStateOf<String?>(null) }
    var airState by remember { mutableStateOf<String?>(null) }
    var online by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { online = isOnline(context) }

    if (site == null || region == null) {
        val c = LocalBento.current
        Column(Modifier.fillMaxSize().background(c.bg).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ScreenHeader(tr("Sites"), tr("Site"), onBack)
            Body(if (atlas == null) tr("Loading…") else tr("This site is no longer in the guide."), c.mu)
        }
        return
    }

    fun setGoal(p: SitePoint) {
        val place = sitePlace(p, landing = true) ?: run { notice = tr("No height on record for {0}.", p.name); return }
        Places.add(context, place, makeGoal = true)
        notice = if (site.checked) tr("{0} is the goal.", p.name)
            else tr("{0} is the goal. It is a reported landing: check it yourself before you rely on it.", p.name)
    }

    SiteContent(
        site, region, online, notice, listOfNotNull(mapState, terrainState, airState),
        onBack = onBack,
        onLink = { url -> if (!openLink(context, url)) notice = tr("No browser on this phone to open the link.") },
        onSetGoal = { p -> setGoal(p) },
        onSetLandingGoal = {
            when (site.landings.size) {
                0 -> notice = tr("No landing on record for this site yet.")
                else -> setGoal(site.landings.first())
            }
        },
        onAddPlaces = {
            val all = site.takeoffs.mapNotNull { sitePlace(it, false) } + site.landings.mapNotNull { sitePlace(it, true) }
            all.forEach { Places.add(context, it, makeGoal = false) }
            notice = if (all.isEmpty()) tr("No take-offs or landings on record for this site yet.")
                else trn(all.size, "Added {0} place to your places.", "Added {0} places to your places.", all.size)
        },
        onSaveMap = {
            saveAreaOffline(context, site.lat, site.lon, site.name, onMap = { mapState = it }, onTerrain = { terrainState = it }, onAirspace = { airState = it })
        },
        onWeather = { onWeather(siteWeatherPlace(site)) },
        onRead = onRead
    )
}

/** The site screen's layout, apart from loading, so it can be checked without a phone. */
@Composable
fun SiteContent(
    site: Site, region: SiteRegion, online: Boolean, notice: String?, saveLines: List<String>,
    onBack: () -> Unit, onLink: (String) -> Unit, onSetGoal: (SitePoint) -> Unit, onSetLandingGoal: () -> Unit,
    onAddPlaces: () -> Unit, onSaveMap: () -> Unit, onWeather: () -> Unit, onRead: () -> Unit = {}
) {
    val c = LocalBento.current
    // G1 fix X: [onRead] once the end of the hazards (or of the page, when there are none) has been on screen.
    val scroll = rememberScrollState()
    var viewH by remember { mutableIntStateOf(0) }
    var markY by remember { mutableIntStateOf(-1) }
    val readMark = Modifier.fillMaxWidth().height(1.dp).onGloballyPositioned { markY = it.positionInParent().y.roundToInt() }
    val readNow by rememberUpdatedState(onRead)
    LaunchedEffect(scroll) {
        snapshotFlow { viewH > 0 && markY >= 0 && markY <= scroll.value + viewH }.first { it }
        readNow()
    }
    Column(
        Modifier.fillMaxSize().background(c.bg).onSizeChanged { viewH = it.height }.verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader("${region.name}, ${region.country}".let { if (region.name == region.country) region.name else it }, site.name, onBack)

        // Checked state, first and plain.
        BTile(Modifier.fillMaxWidth(), bg = if (site.checked) c.tile else c.soft, fg = if (site.checked) c.tx else c.softTx) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (site.checked) c.ok else c.orange))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(if (site.checked) tr("Checked by the Atlas guide") else NOT_CHECKED, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                    Body(tr("Facts from paraglidingatlas.com. Ask locally before you fly."), size = 13.sp)
                }
            }
        }

        if (site.summary.isNotBlank()) BTile(Modifier.fillMaxWidth(), pad = 16.dp) { Body(site.summary, c.tx) }

        // Wind, season, rating.
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Row(verticalAlignment = Alignment.Top) {
                WindRose(site.wind, site.windBad, Modifier.size(96.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Kicker(tr("Wind"))
                    Text(
                        when {
                            site.wind.isNotEmpty() -> tr("Best from ") + site.wind.joinToString(", ")
                            site.windBad.isNotEmpty() -> tr("Back wind from ") + site.windBad.joinToString(", ")
                            else -> tr("No best direction on record")
                        }, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight
                    )
                    if (site.wind.isNotEmpty() && site.windBad.isNotEmpty()) Kicker(tr("Back wind from ") + site.windBad.joinToString(", "), c.warn)
                    if (site.windNote.isNotBlank()) Body(site.windNote, c.tx, 13.sp)
                }
            }
        }
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Kicker(tr("Season")); Body(site.season.ifBlank { region.season.ifBlank { tr("Not on record") } }, c.tx)
                if (site.rating.isNotBlank()) { Spacer(Modifier.height(4.dp)); Kicker(tr("Rating")); Body(site.rating, c.tx, 14.sp) }
            }
        }

        // Map with take-offs, landings and hazards.
        val hazards = site.hazards + region.hazards
        if (site.takeoffs.isNotEmpty() || site.landings.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(22.dp))) { SiteMap(site, hazards, Modifier.fillMaxSize()) }
            Kicker(tr("▲ take-off   ■ ") + (if (site.checked) "landing" else tr("reported landing")) + tr("   ! hazard"))
        }
        if (site.takeoffs.isNotEmpty() || site.landings.isNotEmpty() || site.coordsNote.isNotBlank()) {
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    site.takeoffs.forEach { p -> PointRow("▲", tr("Take-off"), p, null) }
                    site.landings.forEach { p -> PointRow("■", if (site.checked) tr("Landing") else tr("Reported landing"), p) { onSetGoal(p) } }
                    if (site.coordsNote.isNotBlank()) Body(site.coordsNote, c.mu, 13.sp)
                }
            }
        }

        if (hazards.isNotEmpty()) BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Kicker(tr("Hazards"))
                hazards.forEach { HazardRow(it) }
            }
        }
        if (hazards.isNotEmpty()) Spacer(readMark)

        val rules = listOf(site.rules, region.rules).filter { it.isNotBlank() }
        if (rules.isNotEmpty() || site.contacts.isNotBlank()) BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (rules.isNotEmpty()) { Kicker(tr("Rules and advice")); rules.forEach { Body(it, c.tx, 14.sp) } }
                if (site.contacts.isNotBlank()) { Kicker(tr("Local contacts")); Body(site.contacts, c.tx, 14.sp) }
            }
        }

        val episodes = (site.episodes + region.episodes).distinctBy { it.url }
        if (episodes.isNotEmpty() || region.tour.isNotBlank()) BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Kicker(tr("From the podcast") + if (!online) tr(" · needs internet") else "")
                episodes.forEach { e ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.bg)
                            .clickable(role = Role.Button) { onLink(e.url) }.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(e.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                            if (e.guest.isNotBlank()) Kicker(tr("with {0}", e.guest))
                        }
                        Text("↗", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = c.orange)
                    }
                }
                if (region.tour.isNotBlank()) Pill(tr("Atlas tour page"), { onLink(region.tour) }, Modifier.fillMaxWidth())
            }
        }

        // Actions.
        if (site.landings.isNotEmpty()) WidePill(tr("Set landing as goal"), onSetLandingGoal, strong = true)
        WidePill(tr("Add take-offs and landings to my places"), onAddPlaces)
        WidePill(tr("Save map for this area"), onSaveMap)
        saveLines.forEach { Body(it, c.mu, 13.sp) }
        WidePill(tr("Weather here"), onWeather)
        notice?.let { Body(it, c.orange, 14.sp) }

        // A required credit: shown in full, wrapping.
        if (site.credit.isNotBlank()) Body(site.credit, c.mu, 12.sp, FontWeight.SemiBold)
        if (site.source.isNotBlank()) Body(tr("Sources: {0}", site.source), c.mu, 12.sp)
        if (hazards.isEmpty()) Spacer(readMark)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PointRow(symbol: String, kind: String, p: SitePoint, onGoal: (() -> Unit)?) {
    val c = LocalBento.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(symbol, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = c.tx, modifier = Modifier.width(22.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
            Kicker(kind + (if (!p.alt.isNaN()) " · ${formatThousands(p.alt.roundToInt())} m" else "") +
                (if (p.facing.isNotBlank()) tr(" · faces {0}", p.facing) else "") +
                String.format(java.util.Locale.US, " · %.4f, %.4f", p.lat, p.lon))
            if (p.notes.isNotBlank()) Body(p.notes, c.tx, 13.sp)
        }
        if (onGoal != null) Pill(tr("Goal"), onGoal)
    }
}

@Composable
private fun HazardRow(h: SiteHazard) {
    val c = LocalBento.current
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(c.warn.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Text(h.kind.symbol, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = c.warn)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Kicker(h.kind.label, c.tx)
            Body(h.text, c.tx, 14.sp)
        }
    }
}

/** A small compass rose: best sectors filled green, back-wind sectors orange. North up. */
@Composable
fun WindRose(best: List<String>, bad: List<String>, modifier: Modifier) {
    val c = LocalBento.current
    Canvas(modifier) {
        val r = size.minDimension / 2 - 10.dp.toPx()
        val ctr = Offset(size.width / 2, size.height / 2)
        fun wedges(names: List<String>, col: Color) = names.forEach { n ->
            val (start, sweep) = SiteWind.wedge(n) ?: return@forEach
            // Compose angles start at 3 o'clock and run clockwise; compass angles start at north.
            drawArc(col, (start - 90).toFloat(), sweep.toFloat(), true, Offset(ctr.x - r, ctr.y - r), Size(2 * r, 2 * r))
        }
        drawCircle(c.ln, r, ctr)
        wedges(best, c.ok)
        wedges(bad, c.warn)
        drawCircle(c.mu, r, ctr, style = Stroke(1.5.dp.toPx()))
        for (k in 0 until 8) {
            val a = Math.toRadians(k * 45.0 - 90)
            val inner = if (k % 2 == 0) r * 0.82f else r * 0.9f
            drawLine(c.mu, Offset(ctr.x + (inner * cos(a)).toFloat(), ctr.y + (inner * sin(a)).toFloat()),
                Offset(ctr.x + (r * cos(a)).toFloat(), ctr.y + (r * sin(a)).toFloat()), 1.5.dp.toPx())
        }
        // N marker.
        val p = Path().apply {
            moveTo(ctr.x, ctr.y - r - 9.dp.toPx()); lineTo(ctr.x + 5.dp.toPx(), ctr.y - r - 1.dp.toPx()); lineTo(ctr.x - 5.dp.toPx(), ctr.y - r - 1.dp.toPx()); close()
        }
        drawPath(p, c.tx)
    }
}

private val SiteInk = Color(0xFF14171C)
private val SiteLanding = Color(0xFF0E9F7E)
private val SiteHazardCol = Color(0xFFE08A00)

/** Draws take-offs (triangles), landings (squares) and placed hazards on the osmdroid map. */
private class SiteOverlay(val site: Site, val hazards: List<SiteHazard>) : Overlay() {
    private val pt = android.graphics.Point()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true }
    private val geo = GeoPoint(0.0, 0.0)

    override fun draw(c: android.graphics.Canvas, mv: MapView, shadow: Boolean) {
        if (shadow) return
        val d = mv.resources.displayMetrics.density
        fun xy(lat: Double, lon: Double): android.graphics.Point { geo.setCoords(lat, lon); mv.projection.toPixels(geo, pt); return pt }
        text.textSize = 13 * d; text.color = SiteInk.toArgb()
        line.color = SiteInk.toArgb(); line.strokeWidth = 2.5f * d
        for (h in hazards) {
            val la = h.lat ?: continue; val lo = h.lon ?: continue
            val q = xy(la, lo); val x = q.x.toFloat(); val y = q.y.toFloat()
            fill.color = SiteHazardCol.toArgb(); c.drawCircle(x, y, 10 * d, fill)
            fill.color = android.graphics.Color.WHITE; c.drawRect(x - 1.5f * d, y - 6 * d, x + 1.5f * d, y + 2 * d, fill); c.drawCircle(x, y + 5 * d, 1.7f * d, fill)
        }
        for (p in site.landings) {
            val q = xy(p.lat, p.lon); val x = q.x.toFloat(); val y = q.y.toFloat()
            fill.color = SiteLanding.toArgb(); c.drawRect(x - 8 * d, y - 8 * d, x + 8 * d, y + 8 * d, fill)
            c.drawRect(x - 8 * d, y - 8 * d, x + 8 * d, y + 8 * d, line)
            c.drawText(p.name, x + 12 * d, y + 5 * d, text)
        }
        for (p in site.takeoffs) {
            val q = xy(p.lat, p.lon); val x = q.x.toFloat(); val y = q.y.toFloat()
            val tri = android.graphics.Path().apply { moveTo(x, y - 11 * d); lineTo(x + 10 * d, y + 7 * d); lineTo(x - 10 * d, y + 7 * d); close() }
            fill.color = android.graphics.Color.WHITE; c.drawPath(tri, fill); c.drawPath(tri, line)
            c.drawText(p.name, x + 13 * d, y + 5 * d, text)
        }
    }
}

/** The site's map: OpenTopoMap tiles (the same cache as the rest of the app) framed on its points. */
@Composable
private fun SiteMap(site: Site, hazards: List<SiteHazard>, modifier: Modifier) {
    val pts = site.takeoffs.map { it.lat to it.lon } + site.landings.map { it.lat to it.lon } +
        hazards.mapNotNull { h -> h.lat?.let { la -> h.lon?.let { lo -> la to lo } } }
    if (LocalInspectionMode.current) { SiteMapPreview(site, modifier); return }
    val holder = remember { arrayOfNulls<MapView>(1) }
    DisposableEffect(Unit) { onDispose { holder[0]?.onDetach() } }
    Box(modifier) {
        AndroidView(
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.OpenTopo)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                    isTilesScaledToDpi = true
                    overlays.add(SiteOverlay(site, hazards))
                    controller.setZoom(13.0)
                    controller.setCenter(GeoPoint(pts.first().first, pts.first().second))
                    if (pts.size > 1) {
                        val box = BoundingBox(pts.maxOf { it.first }, pts.maxOf { it.second }, pts.minOf { it.first }, pts.minOf { it.second })
                        addOnFirstLayoutListener { _, _, _, _, _ -> zoomToBoundingBox(box.increaseByScale(1.6f), false); if (zoomLevelDouble > 14.0) controller.setZoom(14.0) }
                    }
                    onResume()
                    holder[0] = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        Text(Maps.CREDIT, color = SiteInk, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
            modifier = Modifier.align(Alignment.BottomStart).background(Color.White.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

/** Stand-in for the map in screenshots taken without a phone. */
@Composable
private fun SiteMapPreview(site: Site, modifier: Modifier) {
    Box(modifier.background(Color(0xFFE9E4D6))) {
        Canvas(Modifier.fillMaxSize()) {
            val pts = site.takeoffs.map { it.lat to it.lon } + site.landings.map { it.lat to it.lon }
            val la0 = pts.minOf { it.first }; val la1 = pts.maxOf { it.first }
            val lo0 = pts.minOf { it.second }; val lo1 = pts.maxOf { it.second }
            val span = maxOf(la1 - la0, lo1 - lo0, 0.01) * 1.6
            val s = minOf(size.width, size.height) / span.toFloat()
            fun o(lat: Double, lon: Double) = Offset(size.width / 2 + ((lon - (lo0 + lo1) / 2) * s).toFloat(), size.height / 2 - ((lat - (la0 + la1) / 2) * s).toFloat())
            site.landings.forEach { val v = o(it.lat, it.lon); drawRect(SiteLanding, Offset(v.x - 16f, v.y - 16f), Size(32f, 32f)) }
            site.takeoffs.forEach {
                val v = o(it.lat, it.lon)
                val p = Path().apply { moveTo(v.x, v.y - 22f); lineTo(v.x + 20f, v.y + 14f); lineTo(v.x - 20f, v.y + 14f); close() }
                drawPath(p, Color.White); drawPath(p, SiteInk, style = Stroke(5f))
            }
        }
        Text(Maps.CREDIT, color = SiteInk, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
            modifier = Modifier.align(Alignment.BottomStart).background(Color.White.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 2.dp))
    }
}
