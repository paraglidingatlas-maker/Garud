package com.paraglidingatlas.garud.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightPhoto
import com.paraglidingatlas.garud.data.FlightPhotos
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.PhotoPlace
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date

/*
 * Step 10: photos on the track, in the debrief. "Add photos" opens the phone's photo picker (no permission
 * needed); the photos taken during the flight are shown in a strip with the time and height, and as white dots
 * on the debrief map.
 */

/** Where the photos of the flight on screen were taken (flight id, points), for the debrief map. */
object PhotoMarks {
    val state = MutableStateFlow<Pair<String, List<DoubleArray>>?>(null)
}

private fun clock(ms: Long) = SimpleDateFormat("HH:mm", com.paraglidingatlas.garud.data.Lang.locale).format(Date(ms))

@Composable
fun PhotosSection(f: Flight) {
    if (LocalInspectionMode.current || f.samples.size < 2) return
    val context = LocalContext.current
    val c = LocalBento.current
    val u = LocalUnits.current
    val scope = rememberCoroutineScope()
    val id = f.summary.id
    var reload by remember(id) { mutableIntStateOf(0) }
    var note by remember(id) { mutableStateOf<String?>(null) }
    var busy by remember(id) { mutableStateOf(false) }
    var open by remember(id) { mutableStateOf<FlightPhoto?>(null) }
    val photos by produceState(emptyList<Pair<FlightPhoto, Sample>>(), id, reload) {
        value = withContext(Dispatchers.IO) {
            FlightPhotos.list(FlightStore.dir(context, id)).mapNotNull { p -> PhotoPlace.at(f.samples, p.tMs)?.let { p to it } }
        }
    }
    LaunchedEffect(photos) { PhotoMarks.state.value = id to photos.map { doubleArrayOf(it.second.lat, it.second.lon) } }
    DisposableEffect(id) { onDispose { if (PhotoMarks.state.value?.first == id) PhotoMarks.state.value = null } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        if (uris.isEmpty() || busy) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { FlightPhotos.add(context.applicationContext, FlightStore.dir(context, id), uris, f.samples) }
            note = listOfNotNull(
                trn(r.added, "{0} photo added.", "{0} photos added.", r.added),
                if (r.outside > 0) trn(r.outside, "{0} was not taken during this flight.", "{0} were not taken during this flight.", r.outside) else null,
                if (r.noTime > 0) trn(r.noTime, "{0} has no time in it and could not be placed.", "{0} have no time in them and could not be placed.", r.noTime) else null,
                if (r.full) tr("A flight keeps at most {0} photos.", FlightPhotos.MAX) else null
            ).joinToString(" ")
            busy = false
            reload++
        }
    }
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Photos"), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            if (photos.isEmpty()) Kicker(tr("Add the photos you took in the air: each is placed on the track by the time it was taken."))
            else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((p, s) in photos) {
                    Column(Modifier.clickable { open = p }, horizontalAlignment = Alignment.CenterHorizontally) {
                        PhotoImage(FlightPhotos.file(FlightStore.dir(context, id), p), 240,
                            Modifier.size(104.dp).clip(RoundedCornerShape(14.dp)).background(c.bg), ContentScale.Crop)
                        Kicker(clock(p.tMs) + " · " + u.alt((s.baroAlt ?: s.gpsAlt)) + " " + u.alt, c.tx)
                    }
                }
            }
            note?.let { Body(it, c.mu, 13.sp) }
            WidePill(if (busy) tr("Adding…") else tr("Add photos"),
                { if (!busy) pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
        }
    }
    open?.let { p ->
        Dialog(onDismissRequest = { open = null }) {
            Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile).padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PhotoImage(FlightPhotos.file(FlightStore.dir(context, id), p), 1600, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)), ContentScale.FillWidth)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { WidePill(tr("Close"), { open = null }) }
                    Box(Modifier.weight(1f)) {
                        WidePill(tr("Remove"), {
                            open = null
                            scope.launch { withContext(Dispatchers.IO) { FlightPhotos.remove(FlightStore.dir(context, id), p) }; note = null; reload++ }
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoImage(file: java.io.File, px: Int, modifier: Modifier, scale: ContentScale) {
    val bmp by produceState<android.graphics.Bitmap?>(null, file.path, px) { value = withContext(Dispatchers.IO) { FlightPhotos.thumb(file, px) } }
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), contentDescription = tr("Photo"), modifier = modifier, contentScale = scale)
    else Box(modifier.then(Modifier.size(104.dp)))
}
