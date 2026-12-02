package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ground = Color(0xFF05070A)
val PanelBg = Color(0xFF0A0F15)
val Line = Color(0xFF1E2A36)
val TextMain = Color(0xFFE8EEF4)
val TextDim = Color(0xFF8FA0B3)
val Accent = Color(0xFFFF7A1A)
val Good = Color(0xFF3DFFA2)
val Sky = Color(0xFF4DC3FF)

private val Shape = RoundedCornerShape(2.dp)

/** Small spaced-out monospace caption, the instrument-panel label. */
@Composable
fun Label(text: String, color: Color = TextDim, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        color = color,
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        letterSpacing = 2.sp,
        modifier = modifier
    )
}

/** A hairline panel with orange corner brackets. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    brackets: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PanelBg, Shape)
            .border(1.dp, Line, Shape)
            .then(
                if (!brackets) Modifier else Modifier.drawBehind {
                    val l = 10.dp.toPx()
                    val w = 2.dp.toPx()
                    drawLine(Accent, Offset(0f, 0f), Offset(l, 0f), w)
                    drawLine(Accent, Offset(0f, 0f), Offset(0f, l), w)
                    drawLine(Accent, Offset(size.width, size.height), Offset(size.width - l, size.height), w)
                    drawLine(Accent, Offset(size.width, size.height), Offset(size.width, size.height - l), w)
                }
            )
            .padding(14.dp),
        content = content
    )
}

@Composable
fun GarudButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    color: Color = Accent
) {
    Box(
        modifier = modifier
            .heightIn(min = 52.dp)
            .background(if (filled) color else Color.Transparent, Shape)
            .border(1.dp, color, Shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text.uppercase(),
            color = if (filled) Ground else color,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            letterSpacing = 2.sp
        )
    }
}

/** A small trend line with no axes, for live readouts. */
@Composable
fun Sparkline(values: List<Float>, color: Color, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val lo = values.min()
        val hi = values.max()
        val span = (hi - lo).takeIf { it > 0.001f } ?: 1f
        val path = androidx.compose.ui.graphics.Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1)
            val y = size.height - (v - lo) / span * size.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()))
        val last = values.last()
        drawCircle(color, 2.5.dp.toPx(), Offset(size.width, size.height - (last - lo) / span * size.height))
    }
}
