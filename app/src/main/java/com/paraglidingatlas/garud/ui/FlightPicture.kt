package com.paraglidingatlas.garud.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.paraglidingatlas.garud.data.CardRect
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightPhotos
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.ShareCard
import com.paraglidingatlas.garud.l10n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pack C (chat 34), C4: the flight page opens on a picture. The pilot's own first photo of the flight when there is
 * one, with the track drawn small in its corner; else the track alone, to scale, north up. A tap opens the share
 * screen.
 */
@Composable
fun FlightPictureTile(f: Flight, onShare: () -> Unit) {
    if (f.samples.size < 2) return
    val c = LocalBento.current
    val context = LocalContext.current
    val inspect = LocalInspectionMode.current
    val id = f.summary.id
    val photo by produceState<Bitmap?>(null, id) {
        if (!inspect) value = withContext(Dispatchers.IO) {
            val dir = FlightStore.dir(context, id)
            FlightPhotos.list(dir).firstOrNull()?.let { FlightPhotos.thumb(FlightPhotos.file(dir, it), 1200) }
        }
    }
    val track = remember(f) { ShareCard.thin(f.samples.map { doubleArrayOf(it.lat, it.lon) }, 800) }
    val p = photo
    Box(
        Modifier.fillMaxWidth().height(if (p != null) 220.dp else 170.dp).clip(RoundedCornerShape(22.dp)).background(c.tile)
            .clickable(role = Role.Button, onClick = onShare)
            .semantics { contentDescription = tr("The flight's track. Tap to share.") }
    ) {
        if (p != null) {
            Image(p.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.align(Alignment.BottomEnd).padding(10.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x99000000))) {
                TrackLine(track, Color.White, c.orange, Modifier.height(84.dp).fillMaxWidth(0.28f))
            }
        } else TrackLine(track, c.orange, c.tx, Modifier.fillMaxSize())
    }
}

@Composable
private fun TrackLine(track: List<DoubleArray>, line: Color, start: Color, modifier: Modifier) {
    val c = LocalBento.current
    Canvas(modifier) {
        val pad = 14.dp.toPx().coerceAtMost(size.minDimension / 4)
        val fitted = ShareCard.fitTrack(track, CardRect(0f, 0f, size.width, size.height), pad)
        if (fitted.size < 2) return@Canvas
        val path = Path()
        for (i in 0 until fitted.size) if (i == 0) path.moveTo(fitted.xy[0], fitted.xy[1]) else path.lineTo(fitted.xy[2 * i], fitted.xy[2 * i + 1])
        drawPath(path, line.copy(alpha = 0.2f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, line, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val last = fitted.size - 1
        drawCircle(c.ok, 5.dp.toPx(), Offset(fitted.xy[2 * last], fitted.xy[2 * last + 1]))
        drawCircle(start, 5.dp.toPx(), Offset(fitted.xy[0], fitted.xy[1]))
    }
}
