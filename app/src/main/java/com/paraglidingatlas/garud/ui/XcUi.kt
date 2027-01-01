package com.paraglidingatlas.garud.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.XcEntry
import com.paraglidingatlas.garud.data.XcLive
import com.paraglidingatlas.garud.data.XcResult
import com.paraglidingatlas.garud.data.XcRules
import com.paraglidingatlas.garud.data.XcScore
import com.paraglidingatlas.garud.data.XcSeason
import com.paraglidingatlas.garud.data.XcSeasons
import com.paraglidingatlas.garud.data.XcStore
import com.paraglidingatlas.garud.data.XcScorer
import com.paraglidingatlas.garud.data.Budget
import com.paraglidingatlas.garud.data.XcType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

// Wave 4, I4-score: the cross-country score on the Map page, in the debrief and in the stats.

/** The Map page chip: "XC 23.4 km free", or "FAI 31.2 km, close 2.1 km" while an FAI triangle is open. Null before the first score. */
fun xcChipText(l: XcLive?, u: Units): String? {
    l ?: return null
    val open = l.openFaiKm; val close = l.closeKm
    if (open != null && close != null) return tr("FAI {0} {1}, close {2} {1}", u.dist(open * 1000), u.dist, u.dist(close * 1000))
    val b = l.best ?: return null
    return "XC ${u.dist(b.km * 1000)} ${u.dist} ${b.type.short}"
}

/** Step 9: what the map draws for the FAI helper: the open triangle and its closing circles when there is one, else the sectors. */
fun faiMarks(l: XcLive?): FaiMarks? {
    l ?: return null
    val o = l.open
    if (o != null) return FaiMarks(triangle = o.corners.map { doubleArrayOf(it.lat, it.lon) },
        closeAt = doubleArrayOf(o.closeAt.lat, o.closeAt.lon), closeM = o.closeM, bonusM = o.bonusM)
    val leg = l.leg ?: return null
    val s = com.paraglidingatlas.garud.data.FaiSector.sectors(leg.first, leg.second)
    return if (s.isEmpty()) null else FaiMarks(sectors = s, leg = listOf(doubleArrayOf(leg.first.lat, leg.first.lon), doubleArrayOf(leg.second.lat, leg.second.lon)))
}

private fun pts(v: Double) = String.format(Locale.US, "%.1f", v)

/** The debrief tile: worked out (or read from xc.json) off the main thread when the debrief opens. */
@Composable
fun XcDebriefSection(f: Flight) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var score by remember(f) { mutableStateOf<XcScore?>(null) }
    if (!LocalInspectionMode.current) LaunchedEffect(f) {
        score = withContext(Dispatchers.Default) { XcStore.get(context, f) }
    }
    val s = score ?: return
    XcDebriefTile(s, f, onUpload = {
        scope.launch {
            // Wave 5: the IGC copy (pilot and glider in the header) is read and written off the main thread.
            val file = withContext(Dispatchers.IO) { IgcShare.file(context, f.summary.id) }
            uploadToXContest(context, f.summary.id, file)
        }
    })
}

/** The tile itself, apart from loading, so it can be checked without a phone. */
@Composable
fun XcDebriefTile(s: XcScore, f: Flight?, onUpload: () -> Unit) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val best = s.best
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Cross-country"), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                // Sample flights are scored, marked, and left out of the season.
                Kicker(if (f != null && DemoFlights.isDemo(f.summary.id)) tr("Sample · {0}", XcRules.LEAGUE) else XcRules.LEAGUE)
            }
            if (best == null) {
                Body(tr("Too short to score."), c.mu, 14.sp)
                return@Column
            }
            Row(verticalAlignment = Alignment.Bottom) {
                ValueUnit(pts(best.points), tr("points"), 44.sp, c.orange)
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    // A closed triangle scores 0.2 more per km: the factor says so without a new word.
                    Text(best.type.label + if (best.type != XcType.FREE) " ×${best.factor}" else "", color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                    Kicker("${u.dist(best.km * 1000)} ${u.dist}" + (best.closingKm?.let { tr(" · gap {0} {1}", u.dist(it * 1000), u.dist) } ?: ""))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(XcType.FREE to s.free, XcType.FLAT to s.flat, XcType.FAI to s.fai).forEach { (t, r) ->
                    val on = r != null && r == best
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) c.soft else c.bg).padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Kicker(t.label, if (on) c.softTx else c.mu)
                        Text(r?.let { pts(it.points) } ?: "–", color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                        Kicker(r?.let { "${u.dist(it.km * 1000)} ${u.dist}" } ?: tr("not flown"), if (on) c.softTx else c.mu)
                    }
                }
            }
            val track = remember(f) { f?.samples?.let { ss -> val step = ss.size / 1500 + 1; ss.filterIndexed { i, _ -> i % step == 0 }.map { doubleArrayOf(it.lat, it.lon) } } ?: emptyList() }
            XcRouteMap(best, track, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)))
            Kicker(XcRules.NOTE)
            WidePill(tr("Upload to XContest"), onUpload)
        }
    }
}

/** Opens XContest's "add flight" page, then the share sheet for the IGC on top (save it, then pick it on the page). */
private fun uploadToXContest(context: Context, id: String, igc: java.io.File?) {
    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(XcRules.UPLOAD_URL))) } catch (_: ActivityNotFoundException) {}
    // Wave 5, R7: pilot and glider in the header ([IgcShare], read on IO by the caller); imported files are unchanged.
    val file = igc ?: return
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/octet-stream")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, tr("Garud flight {0}.igc", id))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, tr("Save or share the IGC for XContest")))
}

// ---------- the route map ----------

private val RouteInk = Color(0xFF14171C)
private val RouteLine = Color(0xFFFF6A1A)
private val TrackFaint = Color(0x8C2B8FD6)

/** The route: turnpoints numbered on the flown track; a triangle's closing gap dashed. */
private class RouteOverlay : Overlay() {
    var route: XcResult? = null
    var track: List<DoubleArray> = emptyList()
    private val pt = android.graphics.Point()
    private val geo = GeoPoint(0.0, 0.0)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true; textAlign = Paint.Align.CENTER }

    override fun draw(c: android.graphics.Canvas, mv: MapView, shadow: Boolean) {
        if (shadow) return
        val pj = mv.projection
        val d = mv.resources.displayMetrics.density
        fun xy(lat: Double, lon: Double): Pair<Float, Float> { geo.setCoords(lat, lon); pj.toPixels(geo, pt); return pt.x.toFloat() to pt.y.toFloat() }
        if (track.size >= 2) {
            val p = android.graphics.Path()
            track.forEachIndexed { i, q -> val (x, y) = xy(q[0], q[1]); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }
            line.color = TrackFaint.toArgb(); line.strokeWidth = 2.5f * d; c.drawPath(p, line)
        }
        val r = route ?: return
        val tps = r.turnpoints.map { xy(it.lat, it.lon) }
        val corners = if (r.type == XcType.FREE) tps else tps + tps.first()
        val p = android.graphics.Path()
        corners.forEachIndexed { i, (x, y) -> if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }
        line.color = android.graphics.Color.WHITE; line.strokeWidth = 7 * d; c.drawPath(p, line)
        line.color = RouteLine.toArgb(); line.strokeWidth = 4 * d; c.drawPath(p, line)
        val s = r.start; val f = r.finish
        if (s != null && f != null) {
            val (ax, ay) = xy(s.lat, s.lon); val (bx, by) = xy(f.lat, f.lon)
            line.color = RouteInk.toArgb(); line.strokeWidth = 3 * d
            line.pathEffect = DashPathEffect(floatArrayOf(10 * d, 7 * d), 0f)
            c.drawLine(ax, ay, bx, by, line)
            line.pathEffect = null
        }
        text.textSize = 12 * d
        tps.forEachIndexed { i, (x, y) ->
            fill.color = android.graphics.Color.WHITE; c.drawCircle(x, y, 11 * d, fill)
            fill.color = RouteInk.toArgb(); c.drawCircle(x, y, 9 * d, fill)
            text.color = android.graphics.Color.WHITE; c.drawText(label(r, i), x, y + 4.3f * d, text)
        }
    }
}

/** Free flight: S, 1, 2, 3, F. Triangles: 1, 2, 3. */
private fun label(r: XcResult, i: Int): String = if (r.type != XcType.FREE) "${i + 1}" else when (i) {
    0 -> "S"; r.turnpoints.lastIndex -> "F"; else -> "$i"
}

@Composable
private fun XcRouteMap(route: XcResult, track: List<DoubleArray>, modifier: Modifier) {
    val pts = remember(route, track) {
        (route.turnpoints + listOfNotNull(route.start, route.finish)).map { doubleArrayOf(it.lat, it.lon) } + track
    }
    if (LocalInspectionMode.current) { RoutePreview(route, track, modifier); return }
    val overlay = remember { RouteOverlay() }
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
                    overlays.add(overlay)
                    val box = BoundingBox.fromGeoPoints(pts.map { GeoPoint(it[0], it[1]) }).increaseByScale(1.25f)
                    controller.setZoom(10.0)
                    controller.setCenter(box.centerWithDateLine)
                    // A border keeps every turnpoint clear of the edges and of the map credit along the bottom.
                    val border = (32 * ctx.resources.displayMetrics.density).toInt()
                    addOnFirstLayoutListener { _, _, _, _, _ -> zoomToBoundingBox(box, false, border) }
                    onResume()
                    holder[0] = this
                }
            },
            update = { mv -> overlay.route = route; overlay.track = track; mv.invalidate() },
            modifier = Modifier.fillMaxSize()
        )
        Text(
            Maps.CREDIT, color = RouteInk, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
            modifier = Modifier.align(Alignment.BottomStart).background(Color.White.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/** Stand-in for screenshots without a phone. */
@Composable
private fun RoutePreview(route: XcResult, track: List<DoubleArray>, modifier: Modifier) {
    Box(modifier.background(Color(0xFFE9E4D6))) {
        Canvas(Modifier.fillMaxSize()) {
            val all = (route.turnpoints + listOfNotNull(route.start, route.finish)).map { it.lat to it.lon } + track.map { it[0] to it[1] }
            val la0 = all.minOf { it.first }; val la1 = all.maxOf { it.first }
            val lo0 = all.minOf { it.second }; val lo1 = all.maxOf { it.second }
            val span = maxOf(la1 - la0, lo1 - lo0, 1e-4) * 1.25
            // Keep a band clear at the bottom, where the live map has its credit.
            val bottom = 24.dp.toPx(); val h = size.height - bottom
            val sc = minOf(size.width, h) / span.toFloat()
            fun o(lat: Double, lon: Double) = Offset(size.width / 2 + ((lon - (lo0 + lo1) / 2) * sc).toFloat(), h / 2 - ((lat - (la0 + la1) / 2) * sc).toFloat())
            if (track.size >= 2) {
                val p = Path(); track.forEachIndexed { i, q -> val v = o(q[0], q[1]); if (i == 0) p.moveTo(v.x, v.y) else p.lineTo(v.x, v.y) }
                drawPath(p, TrackFaint, style = Stroke(2.5.dp.toPx()))
            }
            val tps = route.turnpoints.map { o(it.lat, it.lon) }
            val corners = if (route.type == XcType.FREE) tps else tps + tps.first()
            val p = Path(); corners.forEachIndexed { i, v -> if (i == 0) p.moveTo(v.x, v.y) else p.lineTo(v.x, v.y) }
            drawPath(p, RouteLine, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            val s = route.start; val f = route.finish
            if (s != null && f != null) drawLine(RouteInk, o(s.lat, s.lon), o(f.lat, f.lon), 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(20f, 14f)))
            tps.forEach { drawCircle(Color.White, 11.dp.toPx(), it); drawCircle(RouteInk, 9.dp.toPx(), it) }
        }
    }
}

// ---------- stats: the season ----------

/** "Season score" and "Best flight" for the stats screen; loads (and scores any flight not yet scored) off the main thread. */
@Composable
fun XcSeasonSection() {
    val context = LocalContext.current
    var season by remember { mutableStateOf<XcSeason?>(null) }
    if (LocalInspectionMode.current) return
    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        val since = now - XcRules.SEASON_DAYS * 24L * 3600 * 1000
        // Kept scores first, so the tile shows at once; then each unscored flight in turn, the tile updating as it goes.
        // Leaving the screen cancels this between flights.
        val (real, scores) = withContext(Dispatchers.IO) {
            val real = FlightStore.list(context).filter { it.startMs >= since && !DemoFlights.isDemo(it.id) }
            real to real.associate { it.id to XcStore.cached(context, it.id) }.toMutableMap()
        }
        fun publish() { season = XcSeasons.of(real.map { XcEntry(it.id, it.startMs, scores[it.id]?.best) }, now) }
        publish()
        for (s in real.filter { scores[it.id] == null }) {
            ensureActive()
            val f = withContext(Dispatchers.IO) { FlightStore.load(context, s.id)?.takeIf { it.samples.size >= 2 } } ?: continue
            val score = withContext(Dispatchers.Default) { XcScorer.score(XcStore.points(f), Budget.DEBRIEF) }
            withContext(Dispatchers.IO) { XcStore.write(context, s.id, score) }
            scores[s.id] = score
            publish()
        }
    }
    season?.let { XcSeasonTile(it) }
}

@Composable
fun XcSeasonTile(s: XcSeason) {
    val c = LocalBento.current
    val u = LocalUnits.current
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Season score"), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                Kicker(XcRules.LEAGUE)
            }
            if (s.best == null) {
                Body(tr("No scored flights in the last 12 months yet. Sample flights are not counted."), c.mu, 14.sp)
                return@Column
            }
            ValueUnit(pts(s.points), tr("points"), 40.sp, c.orange)
            Kicker(trn(s.scored, "Best {0} of {1} flight, last 12 months", "Best {0} of {1} flights, last 12 months", s.counted.size, s.scored))
            val b = s.best.best!!
            Row(verticalAlignment = Alignment.CenterVertically) {
                Kicker(tr("Best flight"))
                Spacer(Modifier.width(10.dp))
                Text("${pts(b.points)} · ${b.type.label} ${u.dist(b.km * 1000)} ${u.dist} · ${SimpleDateFormat("d MMM yyyy", com.paraglidingatlas.garud.data.Lang.locale).format(Date(s.best.startMs))}",
                    color = c.tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
            Kicker(XcRules.NOTE)
        }
    }
}
