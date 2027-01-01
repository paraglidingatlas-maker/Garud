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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
fun drawAirspaces(c: android.graphics.Canvas, mv: MapView, list: List<Airspace>, density: Float, off: Set<String> = emptySet()) {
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
        if (a.id in off) {
            // Step 5: switched off for today: a thin dashed outline, no fill.
            linePaint.color = (col and 0x00FFFFFF) or (0x99 shl 24)
            linePaint.strokeWidth = 1.5f * density
            linePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(6 * density, 6 * density), 0f)
            c.drawPath(path, linePaint)
            linePaint.pathEffect = null
            continue
        }
        fillPaint.color = (col and 0x00FFFFFF) or (0x1A shl 24)
        c.drawPath(path, fillPaint)
        linePaint.color = col
        linePaint.strokeWidth = 2.5f * density
        c.drawPath(path, linePaint)
    }
}

/** Step 5: "Mon-Fri 08:00-16:00 UTC · not active now", or "Active by NOTAM"; null when the data has neither. */
fun airspaceTimes(a: Airspace, nowUtcMs: Long): String? {
    val h = a.hours
    return when {
        h != null -> h.label() + " · " + if (h.activeAt(nowUtcMs)) tr("active now") else tr("not active now")
        a.activation != null -> tr("Active {0}: Garud cannot know", a.activation)
        else -> null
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
        // Step 5: hours when the data has them, and "off for today".
        val prefs = com.paraglidingatlas.garud.data.Settings.state.collectAsStateWithLifecycle().value
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val now = System.currentTimeMillis()
        val today = com.paraglidingatlas.garud.data.AirspaceOff.day(now)
        val off = com.paraglidingatlas.garud.data.AirspaceOff.ids(prefs.airspaceOff, today)
        for (a in tapped) {
            Text(a.name, color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
            Kicker(a.summary, c.tx)
            airspaceTimes(a, now)?.let { Kicker(it, c.tx) }
            Text(
                if (a.id in off) tr("Off for today · switch on again") else tr("Switch off for today"),
                color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (a.id in off) c.orange else c.mu)
                    .clickable {
                        com.paraglidingatlas.garud.data.Settings.update(ctx) {
                            it.copy(airspaceOff = com.paraglidingatlas.garud.data.AirspaceOff.toggle(it.airspaceOff, today, a.id))
                        }
                    }.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            LegendDot(RED); Kicker(tr(" Restricted"), c.tx)
            Spacer(Modifier.width(8.dp))
            LegendDot(BLUE); Kicker(tr(" Controlled"), c.tx)
            Spacer(Modifier.width(8.dp))
            LegendDot(GREY); Kicker(tr(" Other"), c.tx)
        }
        Kicker(tr("Airspace beta: do not rely on it"), c.orange)
        // Step 23: how old the airspace on this map is.
        val savedAir = com.paraglidingatlas.garud.data.AirspaceStore.near.collectAsStateWithLifecycle().value
        com.paraglidingatlas.garud.data.DataAge.days(savedAir?.savedMs, now)?.let { d ->
            Kicker(tr("Saved {0}", com.paraglidingatlas.garud.data.DataAge.ago(d)), if (com.paraglidingatlas.garud.data.DataAge.old(d)) c.orange else c.mu)
        }
        if (tapped.isNotEmpty()) Kicker(tr("Can be wrong or missing. Check the official chart."), c.mu)
        if (close == null) Kicker(tr("Tap an area for its limits"), c.mu) else Kicker(tr("Tap here to close"), c.mu)
    }
}

@Composable
private fun LegendDot(argb: Int) {
    Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(Color(argb)))
}
