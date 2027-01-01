@file:OptIn(ExperimentalFoundationApi::class)

package com.paraglidingatlas.garud.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.R
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.FlightSummary
import com.paraglidingatlas.garud.record.StrapState
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

// ---------- look ----------

val InterTight = FontFamily(
    Font(R.font.inter_tight_regular, FontWeight.Normal),
    Font(R.font.inter_tight_medium, FontWeight.Medium),
    Font(R.font.inter_tight_semibold, FontWeight.SemiBold),
    Font(R.font.inter_tight_bold, FontWeight.Bold),
    Font(R.font.inter_tight_extrabold, FontWeight.ExtraBold)
)

@Immutable
data class BentoColors(
    val bg: Color, val tile: Color, val tx: Color, val mu: Color, val hero: Color, val heroTx: Color,
    val ln: Color, val ok: Color, val pulse: Color, val sky: Color, val warn: Color, val orange: Color,
    val lime: Color, val soft: Color, val softTx: Color
)

fun bentoColors(dark: Boolean) = if (dark) BentoColors(
    bg = Color(0xFF0A0B0D), tile = Color(0xFF17191D), tx = Color(0xFFF2F3F5), mu = Color(0xFF8D939E),
    hero = Color(0xFF1E232A), heroTx = Color.White, ln = Color(0x1FFFFFFF), ok = Color(0xFF3DDBB0),
    pulse = Color(0xFFFF6F98), sky = Color(0xFF5AB4F2), warn = Color(0xFFFFD24D), orange = Color(0xFFFF5F00),
    lime = Color(0xFFC6F432), soft = Color(0xFF12302B), softTx = Color(0xFF7FE6CF)
) else BentoColors(
    bg = Color(0xFFECEEF1), tile = Color.White, tx = Color(0xFF121418), mu = Color(0xFF6B7280),
    hero = Color(0xFF111418), heroTx = Color.White, ln = Color(0x14000000), ok = Color(0xFF0E9F7E),
    pulse = Color(0xFFE8336B), sky = Color(0xFF2B8FD6), warn = Color(0xFFD99A00), orange = Color(0xFFFF5F00),
    lime = Color(0xFFC6F432), soft = Color(0xFFDDF3EE), softTx = Color(0xFF0F766E)
)

val LocalBento = staticCompositionLocalOf { bentoColors(false) }

/** The pilot's units, from settings. Metric unless provided. */
val LocalUnits = staticCompositionLocalOf { Units.METRIC }

@Composable
fun Kicker(text: String, color: Color = LocalBento.current.mu, modifier: Modifier = Modifier) =
    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)

@Composable
fun Big(text: String, size: TextUnit, color: Color = LocalContentColor.current, modifier: Modifier = Modifier) =
    Text(text, color = color, fontSize = size, lineHeight = size, fontWeight = FontWeight.ExtraBold,
        fontFamily = InterTight, letterSpacing = (-0.5).sp, maxLines = 2, modifier = modifier)

@Composable
fun Body(text: String, color: Color = LocalContentColor.current, size: TextUnit = 15.sp, weight: FontWeight = FontWeight.Medium) =
    Text(text, color = color, fontSize = size, lineHeight = size * 1.3f, fontWeight = weight, fontFamily = InterTight)

/** Solid orange pill: the one action on a screen. */
@Composable
fun Pill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, strong: Boolean = false) {
    val c = LocalBento.current
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (strong) c.orange else c.tile)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (strong) Color.White else c.tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
    }
}

// ---------- tiles and layout ----------

enum class Sz(val cols: Int, val rows: Int) { S(2, 1), M(2, 2), W(4, 1), L(4, 2) }

enum class TileId(val label: String, val sizes: List<Sz>) {
    HERO(tr("Today"), listOf(Sz.L)),
    FLIGHT(tr("Your flight"), listOf(Sz.L)),
    START(tr("Start flight"), listOf(Sz.L, Sz.M, Sz.S)),
    READY(tr("Readiness"), listOf(Sz.M, Sz.S)),
    PULSE(tr("Pulse"), listOf(Sz.S, Sz.M)),
    HRV(tr("Variability"), listOf(Sz.S, Sz.M)),
    SLEEP(tr("Sleep"), listOf(Sz.S)),
    WIND(tr("Wind"), listOf(Sz.M, Sz.S)),
    WINDOW(tr("Thermal window"), listOf(Sz.W)),
    FOCUS(tr("Focus"), listOf(Sz.W, Sz.M)),
    CHECK(tr("Checklist"), listOf(Sz.M, Sz.W)),
    BREATHE(tr("Breathe"), listOf(Sz.M, Sz.S)),
    MONTH(tr("This month"), listOf(Sz.S, Sz.M)),
    LAST(tr("Last flight"), listOf(Sz.W)),
    STRAP(tr("Strap"), listOf(Sz.S)),
    TOUR(tr("Tour"), listOf(Sz.S, Sz.M)), // Wave 3, T1
    TASK(tr("Task"), listOf(Sz.S, Sz.M)), // Wave 4, I4-task
    GONOGO("Go or no-go", listOf(Sz.W, Sz.M)), // Wave 7, 7.1
    TROPHIES(tr("Progress"), listOf(Sz.S, Sz.M)) // G1: hidden until the first trophy, never in "At launch"
}

enum class Moment(val label: String) { MORNING(tr("Morning")), LAUNCH(tr("At launch")), LANDED(tr("Just landed")) }

typealias Layout = List<Pair<TileId, Sz>>

object BentoLayouts {
    val defaults: Map<Moment, Layout> = mapOf(
        Moment.MORNING to listOf( // Wave 5, R2: START near the top
            TileId.HERO to Sz.L, TileId.START to Sz.M, TileId.READY to Sz.M, TileId.GONOGO to Sz.W, // Wave 7, 7.1: GONOGO
            TileId.WINDOW to Sz.W, TileId.WIND to Sz.M,
            TileId.PULSE to Sz.S, TileId.HRV to Sz.S, TileId.FOCUS to Sz.W, TileId.SLEEP to Sz.S,
            TileId.MONTH to Sz.S, TileId.LAST to Sz.W
        ),
        Moment.LAUNCH to listOf(
            TileId.START to Sz.L, TileId.GONOGO to Sz.W, // Wave 7, 7.1: GONOGO
            TileId.PULSE to Sz.M, TileId.BREATHE to Sz.M, TileId.CHECK to Sz.M,
            TileId.WIND to Sz.M, TileId.STRAP to Sz.S, TileId.TOUR to Sz.S, TileId.FOCUS to Sz.W // Wave 3, T1: TOUR
        ),
        Moment.LANDED to listOf( // Wave 5, R2: START near the top
            TileId.FLIGHT to Sz.L, TileId.START to Sz.M, TileId.PULSE to Sz.M, TileId.MONTH to Sz.M, TileId.READY to Sz.S,
            TileId.SLEEP to Sz.S, TileId.LAST to Sz.W, TileId.TROPHIES to Sz.S // G1
        )
    )

    /**
     * Starter Garud: the short home for a student or new pilot (data/Starter.kt). Five tiles or fewer per moment, none
     * that needs a strap, a watch or a forecast the pilot has not set up. Every other tile is one "Edit" away.
     */
    val starter: Map<Moment, Layout> = mapOf(
        Moment.MORNING to listOf(
            TileId.START to Sz.L, TileId.GONOGO to Sz.W, TileId.WIND to Sz.M, TileId.CHECK to Sz.M, TileId.LAST to Sz.W
        ),
        Moment.LAUNCH to listOf(
            TileId.START to Sz.L, TileId.GONOGO to Sz.W, TileId.WIND to Sz.M, TileId.CHECK to Sz.M, TileId.LAST to Sz.W
        ),
        Moment.LANDED to listOf(
            TileId.FLIGHT to Sz.L, TileId.START to Sz.M, TileId.MONTH to Sz.M, TileId.LAST to Sz.W
        )
    )

    /** The layout a moment starts with for this pilot level, until the pilot arranges their own. */
    fun defaultsFor(pilotLevel: String): Map<Moment, Layout> =
        if (com.paraglidingatlas.garud.data.Starter.isStarter(pilotLevel)) starter else defaults

    /**
     * Starter Garud: the starter home with the Pulse tile added once a strap is connected, so the body appears when
     * there is something to show and never as a dash. Only for a starter layout the pilot has not arranged.
     */
    fun withPulse(l: Layout, strapConnected: Boolean): Layout =
        if (strapConnected && l.none { it.first == TileId.PULSE }) l + (TileId.PULSE to Sz.M) else l

    fun encode(l: Layout) = l.joinToString(",") { "${it.first.name}:${it.second.name}" }

    fun decode(s: String?): Layout? {
        if (s.isNullOrBlank()) return null
        val out = s.split(',').mapNotNull { part ->
            val p = part.split(':')
            val id = TileId.entries.firstOrNull { it.name == p.getOrNull(0) } ?: return@mapNotNull null
            val sz = Sz.entries.firstOrNull { it.name == p.getOrNull(1) }?.takeIf { it in id.sizes } ?: id.sizes.first()
            id to sz
        }.distinctBy { it.first }
        return out.ifEmpty { null }
    }
}

/** Packs tiles into a 4-column grid, top to bottom, filling gaps. Returns (col,row) per tile and the row count. */
fun packBento(sizes: List<Sz>): Pair<List<Pair<Int, Int>>, Int> {
    val grid = ArrayList<BooleanArray>()
    fun cell(r: Int, c: Int): Boolean {
        while (grid.size <= r) grid.add(BooleanArray(4))
        return grid[r][c]
    }
    fun fits(r: Int, c: Int, s: Sz): Boolean {
        for (rr in r until r + s.rows) for (cc in c until c + s.cols) if (cell(rr, cc)) return false
        return true
    }
    val out = sizes.map { s ->
        var found: Pair<Int, Int>? = null
        var r = 0
        while (found == null) {
            for (c in 0..(4 - s.cols) step 2) if (fits(r, c, s)) { found = c to r; break }
            if (found == null) r++
        }
        val (c0, r0) = found
        for (rr in r0 until r0 + s.rows) for (cc in c0 until c0 + s.cols) { cell(rr, cc); grid[rr][cc] = true }
        found
    }
    val rows = grid.indexOfLast { row -> row.any { it } } + 1
    return out to rows
}

@Composable
fun BentoGrid(
    items: Layout,
    edit: Boolean,
    onTap: (TileId) -> Unit,
    onLongPress: () -> Unit,
    onRemove: (Int) -> Unit,
    onResize: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    /** G1: a short mark drawn top right outside edit mode (the green "New" of discovery), or null. */
    badge: (TileId) -> String? = { null },
    content: @Composable (TileId, Sz) -> Unit
) {
    val c = LocalBento.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 10.dp
        val rowH = 80.dp
        val colW = (maxWidth - gap * 3) / 4
        val (pos, rows) = remember(items) { packBento(items.map { it.second }) }
        val jiggle by rememberInfiniteTransition(label = "jiggle").animateFloat(
            -0.6f, 0.6f, infiniteRepeatable(tween(160, easing = LinearEasing), RepeatMode.Reverse), label = "j"
        )
        Box(Modifier.fillMaxWidth().height(if (rows == 0) 0.dp else rowH * rows + gap * (rows - 1))) {
            items.forEachIndexed { i, (id, s) ->
                key(id) {
                    val spec = spring<Dp>(dampingRatio = 0.72f, stiffness = 380f)
                    val x by animateDpAsState((colW + gap) * pos[i].first, spec, label = "x")
                    val y by animateDpAsState((rowH + gap) * pos[i].second, spec, label = "y")
                    val w by animateDpAsState(colW * s.cols + gap * (s.cols - 1), spec, label = "w")
                    val h by animateDpAsState(rowH * s.rows + gap * (s.rows - 1), spec, label = "h")
                    val (bg, fg) = when (id) {
                        TileId.HERO, TileId.FLIGHT -> c.hero to c.heroTx
                        TileId.START -> c.orange to Color.White
                        TileId.FOCUS -> c.soft to c.tx
                        else -> c.tile to c.tx
                    }
                    Box(Modifier.offset(x, y).size(w, h).graphicsLayer { rotationZ = if (edit) jiggle * (if (i % 2 == 0) 1f else -1f) else 0f }) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(22.dp))
                                .background(bg)
                                .combinedClickable(onClick = { if (!edit) onTap(id) }, onLongClick = onLongPress)
                                .padding(14.dp)
                        ) {
                            CompositionLocalProvider(LocalContentColor provides fg) { content(id, s) }
                        }
                        if (!edit) badge(id)?.let { b -> // G1: green, never red; G1 review: green text on a tint, as NewMark
                            // G1 screenshots: on the tile's top edge, so it never covers the tile's first line.
                            Text(b, color = c.ok, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                                modifier = Modifier.align(Alignment.TopEnd).offset(x = (-12).dp, y = (-9).dp).clip(RoundedCornerShape(8.dp)).background(c.tile)
                                    .background(c.ok.copy(alpha = 0.15f)).padding(horizontal = 7.dp, vertical = 2.dp))
                        }
                        if (edit) {
                            Row(
                                Modifier.align(Alignment.TopEnd).padding(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (i > 0) EditDot("◀") { onMove(i, -1) }
                                if (i < items.size - 1) EditDot("▶") { onMove(i, 1) }
                                if (id.sizes.size > 1) EditDot("⤢") { onResize(i) }
                                EditDot("✕") { onRemove(i) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditDot(symbol: String, onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(Color(0xCC000000)).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(symbol, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
}

// ---------- tile content ----------

/** Everything the tiles show. Values marked sample are invented while demo mode is on. */
data class HomeData(
    val demo: Boolean,
    val pulse: Int?,
    val pulseHistory: List<Float>,
    val strap: StrapState,
    val latest: FlightSummary?,
    val flights: List<FlightSummary>,
    val checks: Map<String, Boolean>,
    /** Today's readiness score, from the readiness check; null if none today. */
    val readinessToday: Int? = null,
    /** Pack B: today's flight form in words ("Steady"); null when hidden or not checked. Shown in place of the number. */
    val formWord: String? = null,
    /** The real forecast for the wind and thermal-window tiles (Wave 2, I5); null in demo mode or before one loads. */
    val weather: com.paraglidingatlas.garud.data.WeatherSaved? = null,
    val onToggleCheck: (String) -> Unit
)

val CheckItems = listOf("reserve" to tr("Reserve pin"), "helmet" to tr("Helmet on"), "radio" to tr("Radio on"), "strap" to tr("Strap on"))

@Composable
fun TileContent(id: TileId, s: Sz, d: HomeData) {
    val c = LocalBento.current
    when (id) {
        TileId.HERO -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Kicker(tr("Body and air"), Color(0xFF9BA3AF))
                Spacer(Modifier.height(6.dp))
                Big(if (d.demo) tr("Good to fly") else tr("Ready when you are"), if (d.demo) 32.sp else 28.sp)
                Spacer(Modifier.height(8.dp))
                Body(
                    if (d.demo) tr("Body rested. Air works best from 12:00. (sample)")
                    else tr("Readiness needs a few mornings of strap data."),
                    Color(0xFFC9CED6), 14.sp
                )
            }
            Ring(if (d.demo) 78 else null, 116.dp, c.lime, Color(0x1AFFFFFF), Color.White)
        }
        TileId.FLIGHT -> {
            val f = d.latest
            Column(Modifier.fillMaxSize()) {
                Kicker(if (f == null) tr("No flights yet") else tr("Latest flight · {0}", formatDate(f.startMs)), Color(0xFF9BA3AF))
                Spacer(Modifier.height(6.dp))
                Big(if (f == null) tr("Go flying") else tr("Nice flight"), 32.sp)
                if (f != null) {
                    Spacer(Modifier.height(12.dp))
                    Row {
                        Stat(tr("Time"), formatDuration(f.durationS).removePrefix("0").dropLast(3), Color.White, Modifier.weight(1f))
                        Stat(tr("Best climb"), "+" + String.format(Locale.US, "%.1f", f.maxClimb), c.lime, Modifier.weight(1f))
                        Stat(tr("Avg pulse"), f.avgHr?.toString() ?: "—", Color(0xFFFF8FB1), Modifier.weight(1f))
                    }
                    Spacer(Modifier.weight(1f))
                    Kicker(tr("Open debrief →"), c.lime)
                }
            }
        }
        TileId.START -> {
            val done = d.checks.values.count { it }
            if (s == Sz.L) Column(Modifier.fillMaxSize()) {
                Kicker(
                    (if (d.demo) tr("Simulated flight") else tr("GPS · barometer · strap")) + tr(" · {0}/{1} checks", done, CheckItems.size),
                    Color(0xFFFFE1CC)
                )
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.Bottom) {
                    Big(tr("Start\nflight"), 46.sp, modifier = Modifier.weight(1f))
                    Box(Modifier.size(68.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                        Text("→", color = c.orange, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            } else Column(Modifier.fillMaxSize()) {
                Kicker(if (d.demo) tr("Simulated") else tr("Ready"), Color(0xFFFFE1CC))
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.Bottom) {
                    Big(tr("Start flight"), if (s == Sz.M) 26.sp else 20.sp, modifier = Modifier.weight(1f))
                    Text("→", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                }
            }
        }
        TileId.READY -> if (s == Sz.M) Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Kicker(tr("Readiness"), modifier = Modifier.align(Alignment.Start))
            Spacer(Modifier.height(6.dp))
            if (!d.demo && d.formWord != null) {
                Spacer(Modifier.weight(1f))
                Big(d.formWord, 24.sp, c.tx, Modifier.align(Alignment.Start))
                Spacer(Modifier.weight(1f))
            } else Ring(if (d.demo) 78 else d.readinessToday, 104.dp, c.sky, c.ln, c.tx)
            Spacer(Modifier.height(4.dp))
            Kicker(if (d.demo) tr("6 above your week · sample") else if (d.readinessToday != null) tr("Today") else tr("Tap to check"),
                if (d.demo) c.ok else c.mu)
        } else Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Kicker(tr("Readiness"), modifier = Modifier.weight(1f))
            if (!d.demo && d.formWord != null) Big(d.formWord, 17.sp, c.tx)
            else Big(if (d.demo) "78" else d.readinessToday?.toString() ?: "—", 34.sp, c.sky)
        }
        TileId.PULSE -> {
            val sub = when {
                d.pulse == null && d.strap is StrapState.Searching -> tr("Looking for the strap")
                d.pulse == null -> tr("Connect a strap")
                d.pulse > 100 -> tr("A bit high · breathe out")
                else -> tr("Calm")
            }
            if (s == Sz.M) Column(Modifier.fillMaxSize()) {
                Kicker(if (d.demo) tr("Pulse · demo strap") else tr("Pulse, live"))
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Big(d.pulse?.toString() ?: "—", 50.sp, c.pulse)
                    Text(tr(" bpm"), color = c.mu, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight, modifier = Modifier.padding(bottom = 6.dp))
                }
                Kicker(sub, if (d.pulse != null && d.pulse > 100) c.warn else c.mu)
                Spacer(Modifier.weight(1f))
                Ecg(d.pulse, c.pulse, Modifier.fillMaxWidth().height(34.dp))
            } else Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Kicker(tr("Pulse"), modifier = Modifier.weight(1f))
                    Big(d.pulse?.toString() ?: "—", 28.sp, c.pulse)
                }
                Spacer(Modifier.weight(1f))
                Ecg(d.pulse, c.pulse, Modifier.fillMaxWidth().height(20.dp))
            }
        }
        TileId.HRV -> Column(Modifier.fillMaxSize()) {
            Kicker(tr("Variability"))
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Big(if (d.demo) "54" else (d.latest?.rmssdMs?.toString() ?: "—"), if (s == Sz.M) 44.sp else 32.sp)
                Text(" ms", color = c.mu, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
            }
            Kicker(if (d.demo) tr("▲ 5 vs usual (sample)") else tr("From your last flight"), if (d.demo) c.ok else c.mu)
            if (s == Sz.M) {
                Spacer(Modifier.weight(1f))
                Bars(listOf(40f, 44f, 47f, 45f, 49f, 51f, 54f), c.ok, c.ln, Modifier.fillMaxWidth().height(48.dp))
            }
        }
        TileId.SLEEP -> Column(Modifier.fillMaxSize()) {
            Kicker(tr("Sleep"))
            Spacer(Modifier.height(4.dp))
            if (d.demo) Big("7:20", 30.sp) else HealthSleepTileValue() // Wave 6, 6.7: from Health Connect
        }
        TileId.WIND -> if (!d.demo && d.weather != null) WeatherWindTile(d.weather, s == Sz.M)
        else if (s == Sz.M) Column(Modifier.fillMaxSize()) {
            Kicker(if (d.demo) tr("Wind at launch · sample") else tr("Wind"))
            Spacer(Modifier.height(10.dp))
            if (d.demo) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WindArrow(225f, c.sky, c.ln, Modifier.size(54.dp))
                    Spacer(Modifier.width(12.dp))
                    Column { Big("12", 40.sp, c.sky); Kicker("km/h NE") }
                }
                Spacer(Modifier.weight(1f))
                Kicker(tr("Gusts 18 · within limits"), c.ok)
            } else Body(tr("No forecast yet. Set a goal or allow location, with signal."), c.mu, 14.sp)
        } else Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Kicker(if (d.demo) tr("Wind NE") else tr("Wind"), modifier = Modifier.weight(1f))
            Big(if (d.demo) "12" else "—", 30.sp, c.sky)
        }
        TileId.WINDOW -> if (!d.demo && d.weather != null) WeatherWindowTile(d.weather) else Column(Modifier.fillMaxSize()) {
            Row {
                Kicker(if (d.demo) tr("Thermals today · sample") else tr("Thermal window"), modifier = Modifier.weight(1f))
                if (d.demo) Kicker(tr("Base 3 200 m"), c.ok)
            }
            Spacer(Modifier.height(6.dp))
            if (d.demo) ThermalBar(Modifier.fillMaxWidth().height(10.dp))
            else Body(tr("No forecast yet. Tap to load it."), c.mu, 14.sp)
        }
        TileId.FOCUS -> Column(Modifier.fillMaxSize()) {
            Kicker(tr("Focus today"), c.softTx)
            Spacer(Modifier.height(4.dp))
            val peak = d.latest?.maxHr
            Body(
                when {
                    peak != null && peak > 130 -> tr("Pulse peaked at {0} last flight. Keep it under 130 on launch.", peak)
                    else -> tr("Keep your pulse under 130 on launch. Breathe out on the run.")
                },
                c.tx, if (s == Sz.M) 16.sp else 14.sp, FontWeight.SemiBold
            )
        }
        TileId.CHECK -> Column(Modifier.fillMaxSize()) {
            Kicker(tr("Before launch · {0}/{1}", d.checks.values.count { it }, CheckItems.size))
            Spacer(Modifier.height(4.dp))
            CheckItems.forEach { (k, t) ->
                val on = d.checks[k] == true
                Row(
                    Modifier.fillMaxWidth().clickable { d.onToggleCheck(k) }.padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(20.dp).clip(RoundedCornerShape(6.dp))
                            .background(if (on) c.ok else Color.Transparent)
                            .border(2.dp, if (on) c.ok else c.mu, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) { if (on) Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(8.dp))
                    Text(t, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
                }
            }
        }
        TileId.BREATHE -> {
            val t by produceState(0f) { while (true) { value = (System.currentTimeMillis() % 14000) / 1000f; delay(100) } }
            val phase = if (t < 4) tr("Breathe in") else if (t < 8) tr("Hold") else tr("Breathe out")
            val target = if (t < 4) 0.6f + 0.4f * t / 4 else if (t < 8) 1f else 1f - 0.4f * (t - 8) / 6
            val scale by animateFloatAsState(target, tween(150), label = "breath")
            Box(Modifier.fillMaxSize()) {
                Column {
                    Kicker(tr("Calm down"))
                    Spacer(Modifier.height(6.dp))
                    Big(phase, if (s == Sz.M) 24.sp else 20.sp, c.sky)
                    Kicker(tr("4 in · 4 hold · 6 out"))
                }
                val d0 = if (s == Sz.M) 64.dp else 40.dp
                Box(
                    Modifier.align(Alignment.BottomEnd).size(d0)
                        .graphicsLayer { scaleX = scale * 1.4f; scaleY = scale * 1.4f }
                        .clip(CircleShape).background(c.sky.copy(alpha = 0.22f))
                )
            }
        }
        TileId.MONTH -> {
            val since = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
            val recent = d.flights.filter { it.startMs >= since }
            val air = recent.sumOf { it.durationS }
            Column(Modifier.fillMaxSize()) {
                Kicker(trn(recent.size, "Airtime, 30 days · {0} flight", "Airtime, 30 days · {0} flights", recent.size))
                Spacer(Modifier.height(6.dp))
                Big("${air / 3600} h ${(air % 3600) / 60}", if (s == Sz.M) 40.sp else 28.sp)
                if (s == Sz.M) {
                    Spacer(Modifier.weight(1f))
                    val now = System.currentTimeMillis()
                    val weeks = (3 downTo 0).map { w ->
                        recent.filter { (now - it.startMs) / (7L * 24 * 3600 * 1000) == w.toLong() }.sumOf { it.durationS }.toFloat()
                    }
                    Bars(weeks, c.sky, c.ln, Modifier.fillMaxWidth().height(52.dp))
                }
            }
        }
        TileId.LAST -> {
            val f = d.latest
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Kicker(if (f != null && DemoFlights.isDemo(f.id)) tr("Last flight · sample") else tr("Last flight"))
                    if (f == null) Body(tr("No flights yet."), c.mu)
                    else {
                        Text(formatDate(f.startMs), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1)
                        Kicker("${formatDuration(f.durationS)} · ${formatThousands(f.maxAltM)} m" + (f.avgHr?.let { tr(" · {0} bpm", it) } ?: ""))
                    }
                }
                if (f != null) Text("→", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = c.mu)
            }
        }
        TileId.STRAP -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            val (txt, col) = when {
                d.demo -> tr("Demo strap") to c.ok
                d.strap is StrapState.Connected -> (d.strap as StrapState.Connected).name to c.ok
                d.strap is StrapState.Searching -> tr("Searching…") to c.warn
                d.strap is StrapState.Problem -> tr("Not connected") to c.warn
                else -> tr("Tap to set up") to c.mu
            }
            Box(Modifier.size(10.dp).clip(CircleShape).background(col))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Kicker(tr("Strap"))
                Text(txt, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        TileId.TOUR -> TourTileContent(s == Sz.M) // Wave 3, T1
        TileId.TASK -> TaskTileContent(s == Sz.M) // Wave 4, I4-task
        TileId.GONOGO -> GoNoGoTileContent(wide = s == Sz.W, d = d) // Wave 7, 7.1
        TileId.TROPHIES -> TrophiesTileContent(s == Sz.M) // G1, builder A (ui/TrophyUi.kt)
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Kicker(label, Color(0xFF9BA3AF))
        Big(value, 28.sp, color)
    }
}

@Composable
fun Ring(value: Int?, size: Dp, color: Color, track: Color, textColor: Color) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 12.dp.toPx()
            inset(sw / 2) {
                drawArc(track, 0f, 360f, false, style = Stroke(sw))
                if (value != null) drawArc(color, -90f, 360f * value / 100f, false, style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        Text(value?.toString() ?: "—", color = textColor, fontSize = (size.value * 0.3f).sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    }
}

/** A moving heartbeat line at the given pulse. Flat when there is no pulse. */
@Composable
fun Ecg(bpm: Int?, color: Color, modifier: Modifier) {
    val period = ((60000 / (bpm ?: 60).coerceIn(40, 200)) / 10) * 10
    val t by rememberInfiniteTransition(label = "ecg").animateFloat(
        0f, 1f, infiniteRepeatable(tween(period, easing = LinearEasing)), label = "t"
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val mid = h * 0.6f
        val per = w / 3.2f
        val p = Path()
        var x = 0f
        while (x <= w) {
            var y = mid
            if (bpm != null) {
                val ph = ((x / per + t) % 1f)
                y = when {
                    ph > 0.10f && ph < 0.14f -> mid - h * 0.5f
                    ph >= 0.14f && ph < 0.18f -> mid + h * 0.35f
                    ph > 0.40f && ph < 0.55f -> mid - h * 0.12f * kotlin.math.sin((ph - 0.40f) / 0.15f * Math.PI.toFloat())
                    else -> mid
                }
            }
            if (x == 0f) p.moveTo(x, y) else p.lineTo(x, y)
            x += 2.5f
        }
        drawPath(p, if (bpm == null) color.copy(alpha = 0.3f) else color, style = Stroke(2.dp.toPx()))
    }
}

@Composable
fun Bars(values: List<Float>, on: Color, off: Color, modifier: Modifier) {
    Canvas(modifier) {
        val n = values.size
        if (n == 0) return@Canvas
        val hi = values.max().coerceAtLeast(0.001f)
        val gap = 6.dp.toPx()
        val bw = (size.width - gap * (n - 1)) / n
        values.forEachIndexed { i, v ->
            val bh = (v / hi * size.height).coerceAtLeast(4.dp.toPx())
            drawRoundRect(if (i == n - 1) on else off, Offset(i * (bw + gap), size.height - bh), Size(bw, bh), CornerRadius(5.dp.toPx()))
        }
    }
}

@Composable
private fun WindArrow(deg: Float, color: Color, ring: Color, modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2
        drawCircle(ring, r - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
        val a = Math.toRadians((deg - 90).toDouble())
        val cx = size.width / 2
        val cy = size.height / 2
        val tip = Offset(cx + (r * 0.75f * kotlin.math.cos(a)).toFloat(), cy + (r * 0.75f * kotlin.math.sin(a)).toFloat())
        val tail = Offset(cx - (r * 0.55f * kotlin.math.cos(a)).toFloat(), cy - (r * 0.55f * kotlin.math.sin(a)).toFloat())
        drawLine(color, tail, tip, 5.dp.toPx(), StrokeCap.Round)
        drawCircle(color, 5.dp.toPx(), tip)
    }
}

@Composable
private fun ThermalBar(modifier: Modifier) {
    val c = LocalBento.current
    val cal = Calendar.getInstance()
    val now = ((cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f) - 9f) / 9f
    Column {
        Canvas(modifier) {
            val segs = listOf(Color(0xFF9CC7EA) to .18f, Color(0xFF5EC2B4) to .2f, Color(0xFF2BB08F) to .2f,
                Color(0xFFF2C230) to .14f, Color(0xFF5EC2B4) to .14f, Color(0xFF9CC7EA) to .14f)
            var x = 0f
            val rr = CornerRadius(size.height / 2)
            segs.forEach { (col, f) ->
                drawRoundRect(col, Offset(x * size.width, 0f), Size(f * size.width + 1f, size.height), if (x == 0f || x > .85f) rr else CornerRadius.Zero)
                x += f
            }
            drawRoundRect(c.tx, Offset(.33f * size.width, -4f), Size(.39f * size.width, size.height + 8f), CornerRadius(size.height), style = Stroke(2.dp.toPx()))
            if (now in 0f..1f) drawLine(c.orange, Offset(now * size.width, -6f), Offset(now * size.width, size.height + 6f), 3.dp.toPx(), StrokeCap.Round)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Kicker("09:00", modifier = Modifier.weight(1f))
            Kicker(tr("best 12:00–15:30"), c.tx, Modifier.weight(1.4f))
            Kicker("18:00")
        }
    }
}
