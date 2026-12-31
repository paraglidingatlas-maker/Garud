package com.paraglidingatlas.garud.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import com.paraglidingatlas.garud.l10n.tr

/** A rounded Bento tile of any size, for screens laid out by hand rather than on the home grid. */
@Composable
fun BTile(
    modifier: Modifier = Modifier,
    bg: Color = LocalBento.current.tile,
    fg: Color = LocalBento.current.tx,
    onClick: (() -> Unit)? = null,
    pad: Dp = 14.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(pad)
    ) {
        CompositionLocalProvider(LocalContentColor provides fg) { content() }
    }
}

/** A round icon button: back, close, theme. */
@Composable
fun RoundButton(symbol: String, label: String? = null, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(c.tile).clickable(role = Role.Button, onClick = onClick)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        contentAlignment = Alignment.Center
    ) { Text(symbol, color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
}

/** Screen header: back button, kicker and a big title. */
@Composable
fun ScreenHeader(kicker: String, title: String, onBack: (() -> Unit)?, trailing: @Composable () -> Unit = {}) {
    val c = LocalBento.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            RoundButton("‹", tr("Back"), onBack)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Kicker(kicker, c.mu)
            Text(title, color = c.tx, fontSize = 28.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold,
                fontFamily = InterTight, letterSpacing = (-0.8).sp, maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        trailing()
    }
}

/** A full-width pill button, for the stack of actions at the foot of a screen. */
@Composable
fun WidePill(text: String, onClick: () -> Unit, strong: Boolean = false, color: Color? = null) {
    val c = LocalBento.current
    Box(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(18.dp))
            .background(if (strong) c.orange else c.tile)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = color ?: if (strong) Color.White else c.tx, fontSize = 16.sp,
            fontWeight = FontWeight.Bold, fontFamily = InterTight)
    }
}

/** A Bento confirmation card. */
@Composable
fun BentoConfirm(
    title: String, text: String, confirm: String, dismiss: String,
    onConfirm: () -> Unit, onDismiss: () -> Unit
) {
    val c = LocalBento.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.bg).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, color = c.tx, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Body(text, c.mu, 15.sp)
            Spacer(Modifier.height(2.dp))
            WidePill(confirm, onConfirm, strong = true)
            WidePill(dismiss, onDismiss)
        }
    }
}

/**
 * A button that only acts after being held down, so a bump in the air cannot end a flight.
 * The fill shows how long is left.
 */
@Composable
fun HoldButton(text: String, holdMs: Int = 1200, fill: Color? = null, onDone: () -> Unit) {
    val c = LocalBento.current
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(20.dp)).background(c.tile)
            .semantics { contentDescription = text }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val job = scope.launch {
                        progress.animateTo(1f, tween((holdMs * (1f - progress.value)).toInt(), easing = LinearEasing))
                        onDone()
                        progress.snapTo(0f)
                    }
                    tryAwaitRelease()
                    if (progress.value < 1f) {
                        job.cancel()
                        scope.launch { progress.animateTo(0f, tween(200)) }
                    }
                })
            },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(progress.value).background(fill ?: c.orange))
        Text(text, color = if (progress.value > 0.5f) Color.White else fill ?: c.tx, fontSize = 17.sp,
            fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    }
}

/** A line chart for the debrief. Gaps (nulls) break the line; numbered marks show the findings. */
@Composable
fun BentoChart(
    values: List<Float?>, color: Color, description: String,
    marks: List<Float> = emptyList(), height: Dp = 110.dp,
    /** Text in each mark's circle; 1, 2, 3 when not given. */
    markLabels: List<String>? = null
) {
    val c = LocalBento.current
    val step = (values.size / 600).coerceAtLeast(1)
    val pts = remember(values) { values.filterIndexed { i, _ -> i % step == 0 } }
    val present = pts.filterNotNull()
    if (present.size < 2) return
    val lo = present.min()
    val hi = present.max()
    val span = (hi - lo).takeIf { it > 0.001f } ?: 1f
    Box(Modifier.fillMaxWidth().height(height)) {
        Canvas(Modifier.fillMaxWidth().height(height).padding(top = 18.dp).semantics { contentDescription = description }) {
            drawLine(c.ln, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            for (m in marks) {
                val x = size.width * m.coerceIn(0f, 1f)
                drawLine(c.mu.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx(), StrokeCap.Round)
            }
            val line = Path()
            val fill = Path()
            var penDown = false
            var firstX = 0f
            var lastX = 0f
            pts.forEachIndexed { i, v ->
                if (v == null) {
                    if (penDown) { fill.lineTo(lastX, size.height); fill.lineTo(firstX, size.height); fill.close() }
                    penDown = false
                } else {
                    val x = size.width * i / (pts.size - 1).coerceAtLeast(1)
                    val y = size.height - (v - lo) / span * size.height * 0.92f
                    if (penDown) { line.lineTo(x, y); fill.lineTo(x, y) } else {
                        line.moveTo(x, y); fill.moveTo(x, size.height); fill.lineTo(x, y); firstX = x
                    }
                    lastX = x
                    penDown = true
                }
            }
            if (penDown) { fill.lineTo(lastX, size.height); fill.lineTo(firstX, size.height); fill.close() }
            drawPath(fill, color.copy(alpha = 0.14f))
            drawPath(line, color, style = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
        }
        // Finding numbers sit above their marks.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(18.dp)) {
            marks.forEachIndexed { n, m ->
                val x = (maxWidth * m.coerceIn(0f, 1f)) - 9.dp
                Box(
                    Modifier.padding(start = x.coerceIn(0.dp, maxWidth - 18.dp)).size(18.dp).clip(CircleShape).background(c.tx),
                    contentAlignment = Alignment.Center
                ) { Text(markLabels?.getOrNull(n) ?: "${n + 1}", color = c.bg, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight) }
            }
        }
    }
}

/** A big number with a small unit beside it. */
@Composable
fun ValueUnit(value: String, unit: String, size: androidx.compose.ui.unit.TextUnit, color: Color = LocalContentColor.current, unitColor: Color = LocalBento.current.mu) {
    Row(verticalAlignment = Alignment.Bottom) {
        Big(value, size, color)
        if (unit.isNotEmpty()) Text(" $unit", color = unitColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            fontFamily = InterTight, modifier = Modifier.padding(bottom = (size.value * 0.12f).dp))
    }
}
