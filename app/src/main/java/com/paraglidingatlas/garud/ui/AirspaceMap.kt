package com.paraglidingatlas.garud.ui

import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.Airspace
import com.paraglidingatlas.garud.data.AirspaceGeo
import com.paraglidingatlas.garud.data.AirspaceTypes
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import com.paraglidingatlas.garud.l10n.tr

/*
 * Airspace on the flight map and the ground map (I2, beta): outlines coloured by type, a legend with the beta
 * label, and the name and limits of what was tapped.
 */

private const val RED = 0xFFE5383B.toInt()
private const val BLUE = 0xFF2B6FD6.toInt()
private const val GREY = 0xFF6B7280.toInt()

/** Restricted, danger and prohibited red; CTR, TMA and CTA blue; everything else grey. */
fun airspaceColour(type: Int): Int = when (AirspaceTypes.colourGroup(type)) { 2 -> RED; 1 -> BLUE; else -> GREY }

/** The drawn airspaces containing a point, most restrictive first, at most three. */
fun airspacesAt(all: List<Airspace>, lat: Double, lon: Double): List<Airspace> =
    all.filter { it.type !in AirspaceTypes.NOT_DRAWN && AirspaceGeo.near(lat, lon, it, 0.0) && AirspaceGeo.inside(lat, lon, it.polygon) }
        .sortedByDescending { AirspaceTypes.colourGroup(it.type) }.take(3)

private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }

/** Draws the outlines on the osmdroid canvas; airspaces off screen are skipped. */
fun drawAirspaces(c: android.graphics.Canvas, mv: MapView, list: List<Airspace>, density: Float) {
    val pj = mv.projection
    val box = mv.boundingBox
    val pt = android.graphics.Point()
    for (a in list.sortedBy { AirspaceTypes.colourGroup(it.type) }) {
        if (a.type in AirspaceTypes.NOT_DRAWN) continue
        if (a.north < box.latSouth || a.south > box.latNorth || a.east < box.lonWest || a.west > box.lonEast) continue
        val path = android.graphics.Path()
        a.polygon.forEachIndexed { i, q ->
            pj.toPixels(GeoPoint(q[0], q[1]), pt)
            if (i == 0) path.moveTo(pt.x.toFloat(), pt.y.toFloat()) else path.lineTo(pt.x.toFloat(), pt.y.toFloat())
        }
        path.close()
        val col = airspaceColour(a.type)
        fillPaint.color = (col and 0x00FFFFFF) or (0x1A shl 24)
        c.drawPath(path, fillPaint)
        linePaint.color = col
        linePaint.strokeWidth = 2.5f * density
        c.drawPath(path, linePaint)
    }
}

/**
 * Whether the map's airspace legend starts folded to a small "Airspace BETA" chip (the live Map page, where
 * the map needs the room). Provided around the map by the page; the chip opens on tap, and a tapped airspace
 * always shows in full.
 */
val LocalCompactAirspaceLegend = compositionLocalOf { false }

/** The legend (always with the beta label) and, when an airspace was tapped, its name and limits. */
@Composable
fun AirspaceLegend(tapped: List<Airspace>, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalBento.current
    val compact = LocalCompactAirspaceLegend.current
    var open by remember { mutableStateOf(false) }
    if (compact && !open && tapped.isEmpty()) {
        Row(
            modifier.clip(RoundedCornerShape(12.dp)).background(c.tile.copy(alpha = 0.95f)).clickable { open = true }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(BLUE)
            Spacer(Modifier.width(6.dp))
            Kicker(tr("Airspace"), c.tx)
            Spacer(Modifier.width(6.dp))
            Text("BETA", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(c.orange).padding(horizontal = 4.dp, vertical = 1.dp))
        }
        return
    }
    val close = if (tapped.isNotEmpty()) onClose else if (compact) ({ open = false }) else null
    Column(
        modifier.widthIn(max = 250.dp).clip(RoundedCornerShape(14.dp)).background(c.tile.copy(alpha = 0.95f))
            .clickable(enabled = close != null) { close?.invoke() }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (a in tapped) {
            Text(a.name, color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
            Kicker(a.summary, c.tx)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            LegendDot(RED); Kicker(tr(" Restricted"), c.tx)
            Spacer(Modifier.width(8.dp))
            LegendDot(BLUE); Kicker(tr(" Controlled"), c.tx)
            Spacer(Modifier.width(8.dp))
            LegendDot(GREY); Kicker(tr(" Other"), c.tx)
        }
        Kicker(tr("Airspace beta: do not rely on it"), c.orange)
        if (close == null) Kicker(tr("Tap an area for its limits"), c.mu) else Kicker(tr("Tap here to close"), c.mu)
    }
}

@Composable
private fun LegendDot(argb: Int) {
    Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(Color(argb)))
}
