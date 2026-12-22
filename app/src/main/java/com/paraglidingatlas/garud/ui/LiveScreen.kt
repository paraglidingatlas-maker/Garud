package com.paraglidingatlas.garud.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.Glide
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.record.DemoFlight
import com.paraglidingatlas.garud.record.LiveState
import com.paraglidingatlas.garud.record.RecordingService
import com.paraglidingatlas.garud.record.VarioSound
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/** How the climb is coloured: lift green, strong sink orange, everything between neutral. */
enum class Air { LIFT, NEUTRAL, SINK }

/** Deep enough that white digits stay readable in both looks and in sun. */
private val LiftGreen = Color(0xFF0E9F7E)

fun airOf(vario: Float): Air = when {
    vario >= 0.3f -> Air.LIFT
    vario <= -2.5f -> Air.SINK
    else -> Air.NEUTRAL
}

/** The recent past of the flight, one entry per GPS fix, newest last. */
class Trends(val climb: List<Float>, val pulse: List<Float>, val speed: List<Float>)

/**
 * The in-flight screen: two pages, Thermal and Glide, swiped or picked from the tabs.
 * Built to be read at a glance, in sun, with gloves: few numbers, very large, colour for
 * lift and sink, a vario tone, and the flight only ends after holding the button down.
 */
@Composable
fun LiveScreen(live: LiveState) {
    val context = LocalContext.current
    val view = LocalView.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val climb = remember { mutableStateListOf<Float>() }
    val pulse = remember { mutableStateListOf<Float>() }
    val speed = remember { mutableStateListOf<Float>() }
    LaunchedEffect(live.samples) {
        if (live.samples == 0) return@LaunchedEffect
        fun MutableList<Float>.push(v: Float) { add(v); if (size > 120) removeAt(0) }
        climb.push(live.vario)
        speed.push(live.speedMs)
        live.hr?.let { pulse.push(it.toFloat()) }
    }
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(1000) }
    }
    val sound by VarioSound.on.collectAsStateWithLifecycle()

    LiveContent(
        live = live,
        elapsedS = (now - live.startMs) / 1000,
        trends = Trends(climb, pulse, speed),
        soundOn = sound,
        onSound = { VarioSound.set(context, !sound) },
        onEnd = { if (live.demo) DemoFlight.stop(context) else RecordingService.stop(context) }
    )
}

/** The layout of the in-flight screen, apart from the sensors, so it can be checked without a phone. */
@Composable
fun LiveContent(
    live: LiveState,
    elapsedS: Long,
    trends: Trends,
    soundOn: Boolean,
    onSound: () -> Unit,
    onEnd: () -> Unit,
    startPage: Int = 0
) {
    val c = LocalBento.current
    val pager = rememberPagerState(initialPage = startPage) { 2 }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().background(c.bg).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Status: recording time or waiting for GPS, and the sound switch.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(16.dp)).background(c.tile).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (live.hasFix) c.pulse else c.warn))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (live.hasFix) "Rec  ${formatDuration(elapsedS)}" else "Waiting for GPS",
                    color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight
                )
            }
            Spacer(Modifier.weight(1f))
            if (live.demo) {
                Text(
                    "Simulated", color = c.sky, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.sky.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Box(
                Modifier.clip(RoundedCornerShape(16.dp)).background(if (soundOn) c.tile else c.warn)
                    .clickable(onClick = onSound).padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(if (soundOn) "Sound on" else "Muted", color = if (soundOn) c.tx else Color.Black,
                    fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
            }
        }

        HorizontalPager(pager, Modifier.fillMaxWidth().weight(1f), pageSpacing = 16.dp) { page ->
            if (page == 0) ThermalPage(live, trends) else GlidePage(live, trends)
        }

        // Page tabs.
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.tile).padding(4.dp)) {
            listOf("Thermal", "Glide").forEachIndexed { i, label ->
                val on = pager.currentPage == i
                Box(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (on) c.tx else Color.Transparent)
                        .clickable { scope.launch { pager.animateScrollToPage(i) } },
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (on) c.bg else c.mu, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                }
            }
        }

        HoldButton("Hold to land and save", onDone = onEnd)
    }
}

// ---------- Thermal ----------

@Composable
private fun ThermalPage(live: LiveState, t: Trends) {
    val c = LocalBento.current
    val air = airOf(live.vario)
    val tileColor by animateColorAsState(
        when (air) { Air.LIFT -> LiftGreen; Air.SINK -> c.orange; Air.NEUTRAL -> c.hero }, tween(400), label = "air"
    )
    val avg30 = t.climb.takeLast(30).takeIf { it.size >= 5 }?.average()?.toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BTile(Modifier.fillMaxWidth().weight(1f), bg = tileColor, fg = Color.White, pad = 16.dp) {
            Box(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (air) { Air.LIFT -> "Climbing"; Air.SINK -> "Strong sink"; Air.NEUTRAL -> if (live.vario >= 0f) "Climb" else "Sink" },
                        color = Color.White.copy(alpha = 0.9f), fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        fontFamily = InterTight, modifier = Modifier.weight(1f)
                    )
                    Text("m/s", color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
                }
                VarioRing(live.vario, Modifier.fillMaxSize().padding(top = 26.dp, bottom = 4.dp))
                Column(Modifier.align(Alignment.Center).padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        formatVario(live.vario), color = Color.White, fontSize = 100.sp, lineHeight = 100.sp,
                        fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, letterSpacing = (-3).sp,
                        textAlign = TextAlign.Center, maxLines = 1
                    )
                    Text(
                        "30 s average  " + (avg30?.let { formatVario(it) } ?: "—"),
                        color = Color.White.copy(alpha = 0.85f), fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight
                    )
                }
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 30.dp)) {
                    Text("−4", color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                    Text("+4", color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BTile(Modifier.weight(1f).height(112.dp)) {
                Column {
                    Kicker("Altitude")
                    ValueUnit(if (live.hasFix) formatThousands(live.altM.roundToInt()) else "—", "m", 40.sp, c.sky)
                    val gain = avg30?.let { (it * 60).roundToInt() }
                    if (!live.hasBarometer) Kicker("Climb from GPS", c.warn)
                    else if (gain != null) Kicker(
                        (if (gain >= 0) "+" else "−") + "${kotlin.math.abs(gain)} m/min",
                        if (gain >= 0) c.ok else c.pulse
                    )
                }
            }
            BTile(Modifier.weight(1f).height(112.dp)) {
                Column {
                    Kicker("Ground speed")
                    ValueUnit(if (live.hasFix) "${(live.speedMs * 3.6f).roundToInt()}" else "—", "km/h", 40.sp)
                }
            }
        }
        PulseTile(live.hr, t.pulse)
    }
}

/** The vario dial: a 270° arc from −4 to +4 m/s, filled from zero to the current climb. */
@Composable
private fun VarioRing(vario: Float, modifier: Modifier) {
    val f by animateFloatAsState(vario.coerceIn(-4f, 4f) / 4f, tween(300), label = "ring")
    Canvas(modifier) {
        val sw = 18.dp.toPx()
        val d = size.minDimension - sw
        val topLeft = Offset((size.width - d) / 2, (size.height - d) / 2)
        val box = Size(d, d)
        val start = 135f
        val sweep = 270f
        drawArc(Color.White.copy(alpha = 0.18f), start, sweep, false, topLeft, box, style = Stroke(sw, cap = StrokeCap.Round))
        // Ticks every 1 m/s; zero is brighter.
        val r = d / 2
        val cx = size.width / 2
        val cy = size.height / 2
        for (k in -4..4) {
            val a = Math.toRadians((start + sweep / 2 + k * sweep / 8).toDouble())
            val r1 = r - sw / 2 - 6.dp.toPx()
            val r2 = r1 - (if (k == 0) 14.dp.toPx() else 8.dp.toPx())
            drawLine(
                Color.White.copy(alpha = if (k == 0) 0.9f else 0.45f),
                Offset(cx + r1 * kotlin.math.cos(a).toFloat(), cy + r1 * kotlin.math.sin(a).toFloat()),
                Offset(cx + r2 * kotlin.math.cos(a).toFloat(), cy + r2 * kotlin.math.sin(a).toFloat()),
                2.5.dp.toPx(), StrokeCap.Round
            )
        }
        val mid = start + sweep / 2
        if (kotlin.math.abs(f) > 0.005f) {
            drawArc(Color.White, if (f > 0) mid else mid + f * sweep / 2, kotlin.math.abs(f) * sweep / 2, false, topLeft, box,
                style = Stroke(sw, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun PulseTile(hr: Int?, trend: List<Float>) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth().height(88.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(150.dp)) {
                val (zone, col) = when {
                    hr == null -> "no strap" to c.mu
                    hr > 140 -> "high · breathe out" to c.warn
                    hr > 115 -> "working" to c.mu
                    else -> "calm" to c.ok
                }
                Row {
                    Kicker("Pulse · ")
                    Kicker(zone, col)
                }
                ValueUnit(hr?.toString() ?: "—", "bpm", 36.sp, if (hr == null) c.mu else c.pulse)
            }
            Column(Modifier.weight(1f)) {
                if (trend.size >= 2) Sparkline(trend, c.pulse, Modifier.fillMaxWidth().height(26.dp))
                else Spacer(Modifier.height(26.dp))
                Spacer(Modifier.height(6.dp))
                Ecg(hr, c.pulse, Modifier.fillMaxWidth().height(20.dp))
            }
        }
    }
}

// ---------- Glide ----------

@Composable
private fun GlidePage(live: LiveState, t: Trends) {
    val c = LocalBento.current
    val ratio = Glide.ratio(t.speed.takeLast(30), t.climb.takeLast(30))
    val sink30 = t.climb.takeLast(30).takeIf { it.size >= 5 }?.average()?.toFloat()
    val speed30 = t.speed.takeLast(30).takeIf { it.size >= 5 }?.average()?.toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BTile(Modifier.fillMaxWidth().weight(1f), bg = c.hero, fg = Color.White, pad = 16.dp) {
            Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Glide over ground", color = Color.White.copy(alpha = 0.9f), fontSize = 18.sp,
                        fontWeight = FontWeight.Bold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                    Text("last 30 s", color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (ratio != null) Row(verticalAlignment = Alignment.Bottom) {
                        Text(String.format(Locale.US, "%.1f", ratio), color = Color.White, fontSize = 110.sp, lineHeight = 110.sp,
                            fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, letterSpacing = (-3).sp, maxLines = 1)
                        Text(" : 1", color = Color.White.copy(alpha = 0.7f), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold,
                            fontFamily = InterTight, modifier = Modifier.padding(bottom = 16.dp))
                    } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (live.vario > 0f) "Climbing" else "—", color = Color.White, fontSize = 56.sp,
                            fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                        Text("Glide shows once you are on a straight glide", color = Color.White.copy(alpha = 0.7f),
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight, textAlign = TextAlign.Center)
                    }
                }
                GlideSide(ratio, Modifier.fillMaxWidth().height(64.dp))
                Spacer(Modifier.height(6.dp))
                Text(
                    ratio?.let { "Each km forward costs ${(1000 / it).roundToInt()} m of height" } ?: " ",
                    color = Color.White.copy(alpha = 0.85f), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BTile(Modifier.weight(1f).height(112.dp)) {
                Column {
                    Kicker(if ((sink30 ?: -1f) > 0f) "Climb · 30 s" else "Sink · 30 s")
                    ValueUnit(sink30?.let { formatVario(it) } ?: "—", "m/s", 40.sp, if ((sink30 ?: 0f) <= -2.5f) c.orange else c.tx)
                    Kicker("Now " + formatVario(live.vario))
                }
            }
            BTile(Modifier.weight(1f).height(112.dp)) {
                Column {
                    Kicker("Ground speed · 30 s")
                    ValueUnit(speed30?.let { "${(it * 3.6f).roundToInt()}" } ?: "—", "km/h", 40.sp)
                    Kicker("Now ${(live.speedMs * 3.6f).roundToInt()}")
                }
            }
        }
        TakeoffTile(live, ratio)
    }
}

/** Side view: the line you are gliding on, against level flight. */
@Composable
private fun GlideSide(ratio: Float?, modifier: Modifier) {
    Canvas(modifier) {
        val y0 = 10.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, y0), Offset(size.width, y0), 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, size.height), Offset(size.width, size.height), 1.5.dp.toPx())
        if (ratio == null) return@Canvas
        // To scale: the width is one kilometre forward, the height 250 m of height lost.
        val drop = (size.height - y0) * ((1000f / ratio) / 250f).coerceAtMost(1f)
        drawLine(Color.White, Offset(18.dp.toPx(), y0), Offset(size.width, y0 + drop), 4.dp.toPx(), StrokeCap.Round)
        // The wing.
        val p = Path().apply {
            moveTo(4.dp.toPx(), y0 + 3.dp.toPx())
            quadraticBezierTo(18.dp.toPx(), y0 - 9.dp.toPx(), 32.dp.toPx(), y0 + 3.dp.toPx())
        }
        drawPath(p, Color(0xFFFFC53D), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Distance and height relative to take-off, and whether the glide being flown gets back there. */
@Composable
private fun TakeoffTile(live: LiveState, ratio: Float?) {
    val c = LocalBento.current
    val tLat = live.takeoffLat
    val tLon = live.takeoffLon
    val tAlt = live.takeoffAlt
    BTile(Modifier.fillMaxWidth().height(96.dp)) {
        if (!live.hasFix || tLat == null || tLon == null || tAlt == null) {
            Column { Kicker("Back to take-off"); Body("Waiting for GPS.", c.mu, 15.sp) }
            return@BTile
        }
        val dist = Stats.haversine(live.lat, live.lon, tLat, tLon)
        val height = live.altM - tAlt
        val need = Glide.needed(dist, height)
        val reach = Glide.reach(ratio, need)
        val (verdict, col) = when {
            dist < 300 -> "Over take-off" to c.ok
            reach == Glide.Reach.EASY -> "Within glide" to c.ok
            reach == Glide.Reach.TIGHT -> "Tight" to c.warn
            reach == Glide.Reach.UNKNOWN -> "Needs ${String.format(Locale.US, "%.1f", need)} : 1" to c.tx
            else -> "Out of glide" to c.pulse
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Kicker("Back to take-off · still air")
                ValueUnit(String.format(Locale.US, "%.1f", dist / 1000), "km", 34.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(verdict, color = col, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                Kicker(
                    "${formatThousands(kotlin.math.abs(height).roundToInt())} m ${if (height >= 0) "above" else "below"}" +
                        (if (reach != Glide.Reach.UNKNOWN && need != null && need <= Glide.BEST) " · needs " + String.format(Locale.US, "%.1f", need) else "")
                )
            }
        }
    }
}
