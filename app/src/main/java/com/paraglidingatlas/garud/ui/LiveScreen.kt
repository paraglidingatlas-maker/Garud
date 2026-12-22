package com.paraglidingatlas.garud.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.record.DemoFlight
import com.paraglidingatlas.garud.record.LiveState
import com.paraglidingatlas.garud.record.RecordingService
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** How the climb tile is coloured: lift green, strong sink orange, everything between neutral. */
enum class Air { LIFT, NEUTRAL, SINK }

/** Deep enough that white digits stay readable in both looks and in sun. */
private val LiftGreen = Color(0xFF0E9F7E)

fun airOf(vario: Float): Air = when {
    vario >= 0.3f -> Air.LIFT
    vario <= -2.5f -> Air.SINK
    else -> Air.NEUTRAL
}

/**
 * The in-flight screen. Built to be read at a glance, in sun, with gloves:
 * few numbers, very large, colour for lift and sink, nothing that moves when bumped,
 * and the flight only ends after holding the button down.
 */
@Composable
fun LiveScreen(live: LiveState) {
    val context = LocalContext.current
    val view = LocalView.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val climbTrend = remember { mutableStateListOf<Float>() }
    val pulseTrend = remember { mutableStateListOf<Float>() }
    LaunchedEffect(live.samples) {
        if (live.samples == 0) return@LaunchedEffect
        climbTrend.add(live.vario)
        if (climbTrend.size > 120) climbTrend.removeAt(0)
        live.hr?.let {
            pulseTrend.add(it.toFloat())
            if (pulseTrend.size > 120) pulseTrend.removeAt(0)
        }
    }

    // The display stays on while this screen is showing.
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    LiveContent(
        live = live,
        elapsedS = (now - live.startMs) / 1000,
        climbTrend = climbTrend,
        pulseTrend = pulseTrend,
        onEnd = { if (live.demo) DemoFlight.stop(context) else RecordingService.stop(context) }
    )
}

/** The layout of the in-flight screen, apart from the sensors, so it can be checked without a phone. */
@Composable
fun LiveContent(
    live: LiveState,
    elapsedS: Long,
    climbTrend: List<Float>,
    pulseTrend: List<Float>,
    onEnd: () -> Unit
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Status: recording time, or waiting for GPS.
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
            if (live.demo) Text(
                "Simulated", color = c.sky, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.sky.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        // Climb: the one number that matters most in the air.
        val air = airOf(live.vario)
        val tileColor by animateColorAsState(
            when (air) { Air.LIFT -> LiftGreen; Air.SINK -> c.orange; Air.NEUTRAL -> c.hero }, tween(400), label = "air"
        )
        val avg30 = climbTrend.takeLast(30).takeIf { it.size >= 5 }?.average()?.toFloat()
        BTile(Modifier.fillMaxWidth().weight(1f), bg = tileColor, fg = Color.White, pad = 18.dp) {
            Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (air) { Air.LIFT -> "Climbing"; Air.SINK -> "Strong sink"; Air.NEUTRAL -> if (live.vario >= 0f) "Climb" else "Sink" },
                        color = Color.White.copy(alpha = 0.85f), fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        fontFamily = InterTight, modifier = Modifier.weight(1f)
                    )
                    Text("m/s", color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        formatVario(live.vario), color = Color.White, fontSize = 132.sp, lineHeight = 132.sp,
                        fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, letterSpacing = (-3).sp,
                        textAlign = TextAlign.Center, maxLines = 1
                    )
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.width(96.dp)) {
                        Text("Last 30 s", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
                        Text(avg30?.let { formatVario(it) } ?: "—", color = Color.White, fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                    }
                    ClimbTrace(climbTrend, Modifier.weight(1f).height(54.dp))
                }
            }
        }

        // Altitude and speed.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BTile(Modifier.weight(1f).height(118.dp)) {
                Column {
                    Kicker("Altitude")
                    Spacer(Modifier.height(4.dp))
                    ValueUnit(if (live.hasFix) formatThousands(live.altM.roundToInt()) else "—", "m", 44.sp, c.sky)
                    if (!live.hasBarometer) Kicker("Climb from GPS", c.warn)
                }
            }
            BTile(Modifier.weight(1f).height(118.dp)) {
                Column {
                    Kicker("Ground speed")
                    Spacer(Modifier.height(4.dp))
                    ValueUnit(if (live.hasFix) "${(live.speedMs * 3.6f).roundToInt()}" else "—", "km/h", 44.sp)
                }
            }
        }

        // Pulse.
        BTile(Modifier.fillMaxWidth().height(96.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(150.dp)) {
                    val hr = live.hr
                    Kicker(
                        when {
                            hr == null -> "Pulse · no strap"
                            hr > 140 -> "Pulse · high, breathe out"
                            else -> "Pulse"
                        },
                        if (hr != null && hr > 140) c.warn else c.mu
                    )
                    ValueUnit(hr?.toString() ?: "—", "bpm", 40.sp, if (hr == null) c.mu else c.pulse)
                }
                Column(Modifier.weight(1f)) {
                    if (pulseTrend.size >= 2) Sparkline(pulseTrend, c.pulse, Modifier.fillMaxWidth().height(28.dp))
                    else Spacer(Modifier.height(28.dp))
                    Spacer(Modifier.height(6.dp))
                    Ecg(live.hr, c.pulse, Modifier.fillMaxWidth().height(22.dp))
                }
            }
        }

        HoldButton("Hold to land and save", onDone = onEnd)
    }
}

/** The last two minutes of climb as bars above and below a zero line. */
@Composable
private fun ClimbTrace(values: List<Float>, modifier: Modifier) {
    Canvas(modifier) {
        val mid = size.height / 2
        drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, mid), Offset(size.width, mid), 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        if (values.size < 2) return@Canvas
        val range = values.maxOf { kotlin.math.abs(it) }.coerceAtLeast(2f)
        val p = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * (i + (120 - values.size)) / 119f
            val y = mid - v / range * mid
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, Color.White, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
