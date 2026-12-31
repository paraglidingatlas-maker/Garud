package com.paraglidingatlas.garud.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.net.Uri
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.paraglidingatlas.garud.data.DemoMode
import com.paraglidingatlas.garud.data.Live
import com.paraglidingatlas.garud.data.LiveGroup
import com.paraglidingatlas.garud.data.LivePilot
import com.paraglidingatlas.garud.data.LiveResult
import com.paraglidingatlas.garud.data.PilotState
import com.paraglidingatlas.garud.data.Tour
import com.paraglidingatlas.garud.data.TourGeo
import com.paraglidingatlas.garud.data.TourLabels
import com.paraglidingatlas.garud.data.TourRole
import com.paraglidingatlas.garud.data.TourRules
import com.paraglidingatlas.garud.data.TourSample
import com.paraglidingatlas.garud.data.TourUrgency
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import java.util.Locale
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** How often the guide view reads the group from the service while it is open. */
const val TOUR_POLL_MS = 15_000L

/** A pilot's dot and label colour on the guide map and list. Red only for crash and SOS. */
fun tourColour(u: TourUrgency, c: BentoColors): Color = when (u) {
    TourUrgency.CRASH, TourUrgency.SOS -> SosRed
    TourUrgency.NEED_PICKUP -> c.orange
    TourUrgency.NO_UPDATE -> c.warn
    TourUrgency.FLYING -> c.sky
    TourUrgency.LANDED_OK -> c.ok
    TourUrgency.PICKED_UP, TourUrgency.GROUND -> c.mu
}

/**
 * Wave 3, T1 (beta): the guide view. A map with every pilot as a labelled dot, the list most urgent first,
 * a pilot's details with Navigate, Call and Mark picked up, and the retrieve list by distance. Reads the group
 * every 15 s while open, off the main thread. With no service and demo mode on it shows the sample group.
 */
@Composable
fun TourGuideScreen(onBack: () -> Unit, onPilot: (String) -> Unit = {}) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Tour.ensureLoaded(context) } }
    val session by Tour.state.collectAsStateWithLifecycle()
    val demo by DemoMode.on.collectAsStateWithLifecycle()
    val api = Live.api
    val real = api != null && session.role == TourRole.GUIDE && session.inGroup
    val sample = !real && api == null && demo
    val scope = rememberCoroutineScope()

    var group by remember { mutableStateOf<LiveGroup?>(null) }
    var updatedAt by remember { mutableStateOf<Long?>(null) }
    var offline by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var me by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var refresh by remember { mutableIntStateOf(0) }
    val overrides = remember { mutableStateMapOf<String, PilotState>() }

    // Review fix 8: polling and the clock run only while the screen can be seen; they start again on return.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(real, sample, refresh, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                me = withContext(Dispatchers.IO) { Here.lastKnown(context)?.let { it.latitude to it.longitude } }
                if (real && api != null) {
                    when (val r = withContext(Dispatchers.IO) { api.getGroup(session.code, session.guideToken) }) {
                        is LiveResult.Ok -> { group = r.value; updatedAt = System.currentTimeMillis(); offline = false; problem = null }
                        is LiveResult.Failed -> if (r.offline) offline = true
                            else problem = if (r.code == LiveResult.NO_GROUP) tr("This group no longer exists on the service. End it here and start a new one.")
                                else tr("The service said no ({0}).", r.code)
                    }
                    delay(TOUR_POLL_MS)
                } else if (sample) {
                    // Invented, so it can move smoothly without asking any server.
                    group = TourSample.group(System.currentTimeMillis(), overrides.toMap()); updatedAt = System.currentTimeMillis()
                    delay(2_000)
                } else return@repeatOnLifecycle
            }
        }
    }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { now = System.currentTimeMillis(); delay(1_000) } }
    }

    TourGuideContent(
        group = group, sample = sample, available = real || sample, offline = offline, problem = problem,
        updatedAt = updatedAt, now = now, me = me, numbers = session.numbers,
        onBack = onBack, onPilot = onPilot,
        onNavigate = { p -> p.last?.let { navigate(context, it.lat, it.lon, p.name) } },
        onCall = { number -> SosActions.dial(context, number) },
        onNumber = { id, number -> Tour.setNumber(context, id, number) },
        onPickedUp = { p ->
            if (sample || TourSample.isSample(p.id)) {
                overrides[p.id] = PilotState.PICKED_UP
                group = TourSample.group(System.currentTimeMillis(), overrides.toMap())
            } else if (api != null) scope.launch {
                val r = withContext(Dispatchers.IO) { api.setPilotState(session.code, session.guideToken, p.id, PilotState.PICKED_UP) }
                problem = (r as? LiveResult.Failed)?.let { if (it.offline) tr("No signal: not marked yet. Try again.") else tr("The service said no ({0}).", it.code) }
                refresh++
            }
        }
    )
}

private fun navigate(context: Context, lat: Double, lon: Double, name: String) {
    val q = String.format(Locale.US, "%.6f,%.6f", lat, lon)
    val i = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$q?q=$q(" + Uri.encode(name) + ")"))
    try { context.startActivity(i) } catch (_: ActivityNotFoundException) {
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=$q"))) } catch (_: ActivityNotFoundException) {}
    }
}

/** The guide view's layout, apart from the service and the clock, so it can be checked without a phone. */
@Composable
fun TourGuideContent(
    group: LiveGroup?, sample: Boolean, available: Boolean, offline: Boolean, problem: String?,
    updatedAt: Long?, now: Long, me: Pair<Double, Double>?, numbers: Map<String, String>,
    onBack: () -> Unit, onNavigate: (LivePilot) -> Unit, onCall: (String) -> Unit,
    onNumber: (String, String?) -> Unit, onPickedUp: (LivePilot) -> Unit,
    onPilot: (String) -> Unit = {} // Wave 8, 8.3: the pilot's card (readiness, flights, sign-offs)
) {
    val c = LocalBento.current
    var selected by remember { mutableStateOf<String?>(null) }
    var retrieve by remember { mutableStateOf(false) }
    var recentre by remember { mutableIntStateOf(0) }
    val pilots = group?.pilots.orEmpty()
    val sorted = remember(pilots, now / 5000) { TourRules.sortByUrgency(pilots, now) }
    val pick = pilots.firstOrNull { it.id == selected }

    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(if (sample) tr("Tour · sample") else tr("Tour · guide"), group?.name ?: tr("Your group"), onBack)
        Row(verticalAlignment = Alignment.CenterVertically) {
            BetaLine()
            if (sample) {
                Spacer(Modifier.width(8.dp))
                Text(tr("Sample"), color = c.sky, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.sky.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
        if (!available) {
            BTile(Modifier.fillMaxWidth(), pad = 18.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Big(if (Live.configured) tr("No group yet") else Live.NOT_SET_UP_TEXT, 24.sp)
                    Body(if (Live.configured) tr("Start a group on the Tour screen first.") else tr("Turn demo mode on to see the sample group."), c.mu, 14.sp)
                }
            }
            return@Column
        }
        if (sample) Body(tr("Invented pilots over the Kerio Valley, moving so you can see how the guide view works."), c.mu, 13.sp)

        TourMap(pilots, now, me, pick, recentre, Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(22.dp))) { id ->
            selected = id
        }
        val status = when {
            offline -> tr("No signal: showing the last positions") + (updatedAt?.let { tr(", read {0}", TourRules.age(it, now)) } ?: "")
            updatedAt == null -> tr("Reading the group…")
            sample -> tr("Sample: moves every 2 s")
            else -> tr("Updated {0} · every 15 s", TourRules.age(updatedAt, now))
        }
        Kicker(status, if (offline) c.orange else c.mu)
        problem?.let { Body(it, c.orange, 14.sp, FontWeight.Bold) }

        pick?.let { p ->
            PilotDetail(p, now, me, numbers[p.id], onNavigate, onCall, onNumber, onPickedUp, onPilot) { selected = null }
        }

        // List or retrieve list.
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.tile).padding(4.dp)) {
            listOf(false to tr("By urgency"), true to tr("Retrieve list")).forEach { (r, label) ->
                val on = retrieve == r
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) c.tx else Color.Transparent)
                        .clickable(role = Role.Tab) { retrieve = r }.padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) { Text(label, color = if (on) c.bg else c.mu, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight) }
            }
        }
        val rows = if (retrieve) TourRules.retrieveList(pilots, me?.first, me?.second, now) else sorted
        if (retrieve && me == null) Body(tr("Where this phone is is not known, so the list is not in order of distance."), c.mu, 13.sp)
        if (rows.isEmpty()) Body(if (retrieve) tr("Nobody needs picking up.") else tr("No pilots yet. They appear once they join and fly with signal."), c.mu, 14.sp)
        Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
            rows.forEachIndexed { i, p ->
                if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                PilotRow(p, now, me, retrieve, onNavigate) { selected = p.id; recentre++ }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PilotRow(p: LivePilot, now: Long, me: Pair<Double, Double>?, retrieve: Boolean, onNavigate: (LivePilot) -> Unit, onClick: () -> Unit) {
    val c = LocalBento.current
    val u = TourRules.urgency(p, now)
    val col = tourColour(u, c)
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(14.dp).clip(CircleShape).background(col))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                Text(u.label, color = col, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
            }
            Kicker(pilotFacts(p, now, me))
        }
        if (retrieve && p.last != null) {
            Spacer(Modifier.width(8.dp))
            Pill(tr("Navigate"), { onNavigate(p) }, strong = true)
        } else Text("›", color = c.mu, fontSize = 22.sp)
    }
}

/** Wave 8, 8.3: "Readiness 72 of 100 · 2 flights shown · 1 skill signed". */
fun schoolLine(p: LivePilot, now: Long): String = listOf(
    com.paraglidingatlas.garud.data.School.readyLine(p.ready, now),
    when (p.flights) { 0 -> tr("no flights shown"); 1 -> tr("1 flight shown"); else -> tr("{0} flights shown", p.flights) },
    when (p.signed) { 0 -> null; 1 -> tr("1 skill signed"); else -> tr("{0} skills signed", p.signed) }
).filterNotNull().joinToString(" · ")

/** "2,450 m · +1.8 m/s · 12 s ago · 74% · 3.4 km NE". */
fun pilotFacts(p: LivePilot, now: Long, me: Pair<Double, Double>?): String {
    val parts = ArrayList<String>()
    p.last?.alt?.let { parts += "${formatThousands(it.roundToInt())} m" }
    if (p.state == PilotState.FLYING) p.last?.vario?.let { parts += String.format(Locale.US, "%+.1f m/s", it) }
    parts += TourRules.age(p.lastAt, now)
    p.battery?.let { parts += "$it%" }
    val l = p.last
    if (l != null && me != null) parts += TourGeo.describe(TourGeo.distanceM(me.first, me.second, l.lat, l.lon), TourGeo.bearingDeg(me.first, me.second, l.lat, l.lon))
    return parts.joinToString(" · ")
}

@Composable
private fun PilotDetail(
    p: LivePilot, now: Long, me: Pair<Double, Double>?, number: String?,
    onNavigate: (LivePilot) -> Unit, onCall: (String) -> Unit, onNumber: (String, String?) -> Unit,
    onPickedUp: (LivePilot) -> Unit, onPilot: (String) -> Unit, onClose: () -> Unit
) {
    val c = LocalBento.current
    val u = TourRules.urgency(p, now)
    val alarm = u.alarm
    var typing by remember(p.id) { mutableStateOf(false) }
    var typed by remember(p.id) { mutableStateOf(number ?: "") }
    BTile(Modifier.fillMaxWidth(), bg = if (alarm) SosRed else c.tile, fg = if (alarm) Color.White else c.tx, pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Kicker(u.label, if (alarm) Color.White.copy(alpha = 0.85f) else tourColour(u, c))
                    Big(p.name, 26.sp)
                }
                RoundButton("✕", tr("Close"), onClose)
            }
            Body(pilotFacts(p, now, me), if (alarm) Color.White else c.tx, 14.sp, FontWeight.Bold)
            p.alert?.let { a ->
                val at = a.lat?.let { la -> a.lon?.let { lo -> String.format(Locale.US, " at %.5f, %.5f", la, lo) } } ?: ""
                Body("${if (a.kind.wire == "crash") tr("Crash detected") else "SOS"} ${TourRules.age(a.t, now)}$at", if (alarm) Color.White else c.tx, 14.sp)
            }
            if (p.last != null) WidePill(tr("Navigate"), { onNavigate(p) }, strong = !alarm, color = if (alarm) SosRed else null)
            else Body(tr("No position yet."), if (alarm) Color.White else c.mu, 14.sp)
            if (number != null) WidePill(tr("Call {0}", number), { onCall(number) })
            if (typing) {
                BentoField(tr("Phone number (kept on this phone only)"), typed, { typed = it }, "+254 712 345 678", KeyboardType.Phone, onTile = !alarm)
                WidePill(tr("Save number"), { onNumber(p.id, typed.ifBlank { null }); typing = false })
            } else WidePill(if (number == null) tr("Add a phone number") else tr("Change the number"), { typing = true })
            if (TourRules.guideCanMarkPickedUp(p.state)) WidePill(tr("Mark picked up"), { onPickedUp(p) })
            // Wave 8, 8.3: what the pilot shows the guide.
            Body(schoolLine(p, now), if (alarm) Color.White else c.mu, 13.sp)
            WidePill(tr("Readiness, flights and sign-offs"), { onPilot(p.id) })
        }
    }
}

// ---------- the map ----------

/** Labelled pilot dots on the osmdroid map, coloured by state; this phone as a small blue dot. */
private class PilotsOverlay(private val colours: (LivePilot) -> Int) : Overlay() {
    var pilots: List<LivePilot> = emptyList()
    var me: Pair<Double, Double>? = null
    var selected: String? = null
    private val pt = android.graphics.Point()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true; style = Paint.Style.STROKE; color = android.graphics.Color.WHITE }
    private val geo = GeoPoint(0.0, 0.0)

    override fun draw(c: android.graphics.Canvas, mv: MapView, shadow: Boolean) {
        if (shadow) return
        val d = mv.resources.displayMetrics.density
        val pj = mv.projection
        me?.let { (la, lo) ->
            geo.setCoords(la, lo); pj.toPixels(geo, pt)
            fill.color = android.graphics.Color.WHITE; c.drawCircle(pt.x.toFloat(), pt.y.toFloat(), 8 * d, fill)
            fill.color = 0xFF2B8FD6.toInt(); c.drawCircle(pt.x.toFloat(), pt.y.toFloat(), 5.5f * d, fill)
        }
        text.textSize = 13 * d; halo.textSize = 13 * d; halo.strokeWidth = 4 * d
        val dots = ArrayList<TourLabels.Dot>()
        for (p in pilots) {
            val l = p.last ?: continue
            geo.setCoords(l.lat, l.lon); pj.toPixels(geo, pt)
            val x = pt.x.toFloat(); val y = pt.y.toFloat()
            dots += TourLabels.Dot(p.id, x, y)
            val r = if (p.id == selected) 13 * d else 10 * d
            fill.color = android.graphics.Color.WHITE; c.drawCircle(x, y, r + 3 * d, fill)
            fill.color = colours(p); c.drawCircle(x, y, r, fill)
        }
        // Labels only where they do not run into another one: the selected pilot first, then in list order.
        // Every name is always in the list below the map.
        val labelled = TourLabels.pick(dots, selected, LABEL_GAP_DP * d)
        for (p in pilots) {
            if (p.id !in labelled) continue
            val dot = dots.firstOrNull { it.id == p.id } ?: continue
            val r = if (p.id == selected) 13 * d else 10 * d
            c.drawText(p.name, dot.x + r + 6 * d, dot.y + 5 * d, halo)
            text.color = 0xFF14171C.toInt(); c.drawText(p.name, dot.x + r + 6 * d, dot.y + 5 * d, text)
        }
    }

    private companion object { const val LABEL_GAP_DP = 40f }

    /** The pilot drawn nearest to a tap, within a finger's width. */
    fun hit(mv: MapView, x: Float, y: Float): String? {
        val d = mv.resources.displayMetrics.density
        var best: String? = null; var bestD = (28 * d) * (28 * d)
        for (p in pilots) {
            val l = p.last ?: continue
            geo.setCoords(l.lat, l.lon); mv.projection.toPixels(geo, pt)
            val dx = pt.x - x; val dy = pt.y - y
            val dd = dx * dx + dy * dy
            if (dd < bestD) { bestD = dd; best = p.id }
        }
        return best
    }
}

@Composable
private fun TourMap(
    pilots: List<LivePilot>, now: Long, me: Pair<Double, Double>?, selected: LivePilot?, recentre: Int,
    modifier: Modifier, onTap: (String) -> Unit
) {
    val c = LocalBento.current
    if (LocalInspectionMode.current) { TourMapPreview(pilots, now, me, modifier); return }
    val palette = rememberUpdatedState(c)
    val overlay = remember { PilotsOverlay { p -> tourColour(TourRules.urgency(p, System.currentTimeMillis()), palette.value).toArgb() } }
    val holder = remember { arrayOfNulls<MapView>(1) }
    val lastRecentre = remember { intArrayOf(-1) }
    val placed = remember { booleanArrayOf(false) }
    DisposableEffect(Unit) { onDispose { holder[0]?.onDetach() } }
    Box(modifier) {
        AndroidView(
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.OpenTopo)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                    isTilesScaledToDpi = true
                    controller.setZoom(11.5)
                    controller.setCenter(GeoPoint(TourSample.LAUNCH_LAT, TourSample.LAUNCH_LON))
                    overlays.add(object : Overlay() {
                        override fun onSingleTapConfirmed(e: android.view.MotionEvent, mapView: MapView): Boolean {
                            val id = overlay.hit(mapView, e.x, e.y) ?: return false
                            onTap(id); return true
                        }
                    })
                    overlays.add(overlay)
                    onResume()
                    holder[0] = this
                }
            },
            update = { mv ->
                overlay.pilots = pilots
                overlay.me = me
                overlay.selected = selected?.id
                val first = pilots.firstOrNull { it.last != null }?.last
                if (!placed[0] && (first != null || me != null)) {
                    placed[0] = true
                    (first?.let { GeoPoint(it.lat, it.lon) } ?: me?.let { GeoPoint(it.first, it.second) })?.let { mv.controller.setCenter(it) }
                }
                if (lastRecentre[0] != recentre) {
                    lastRecentre[0] = recentre
                    selected?.last?.let { mv.controller.animateTo(GeoPoint(it.lat, it.lon)) }
                }
                mv.invalidate()
            },
            modifier = Modifier.fillMaxSize()
        )
        Text(
            Maps.CREDIT, color = Color(0xFF14171C), fontSize = 9.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
            modifier = Modifier.align(Alignment.BottomStart).background(Color.White.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/** Stand-in for the map in screenshots taken without a phone. */
@Composable
private fun TourMapPreview(pilots: List<LivePilot>, now: Long, me: Pair<Double, Double>?, modifier: Modifier) {
    val c = LocalBento.current
    Box(modifier.background(Color(0xFFE9E4D6))) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val pts = pilots.mapNotNull { it.last?.let { l -> l.lat to l.lon } } + listOfNotNull(me)
            if (pts.isEmpty()) return@Canvas
            val la0 = pts.minOf { it.first }; val la1 = pts.maxOf { it.first }
            val lo0 = pts.minOf { it.second }; val lo1 = pts.maxOf { it.second }
            val span = maxOf(la1 - la0, lo1 - lo0, 1e-3) * 1.3
            val s = minOf(size.width, size.height) / span.toFloat()
            fun o(lat: Double, lon: Double) = Offset(size.width / 2 + ((lon - (lo0 + lo1) / 2) * s).toFloat(), size.height / 2 - ((lat - (la0 + la1) / 2) * s).toFloat())
            pilots.forEach { p -> p.last?.let { l -> drawCircle(Color.White, 13.dp.toPx(), o(l.lat, l.lon)); drawCircle(tourColour(TourRules.urgency(p, now), c), 10.dp.toPx(), o(l.lat, l.lon)) } }
            me?.let { drawCircle(Color(0xFF2B8FD6), 6.dp.toPx(), o(it.first, it.second)) }
        }
        Text(Maps.CREDIT, color = Color(0xFF14171C), fontSize = 9.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
            modifier = Modifier.align(Alignment.BottomStart).background(Color.White.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 2.dp))
    }
}
