package com.paraglidingatlas.garud.ui

import android.content.Intent
import android.net.Uri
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
import com.paraglidingatlas.garud.data.FlightMedia
import com.paraglidingatlas.garud.data.FlightPhotos
import com.paraglidingatlas.garud.data.FlightVideo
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
 * on the debrief map. Step 22: with access to the gallery, the flight's photos and videos are found by themselves
 * each time the debrief opens (data/FlightMedia.kt); a video is a link into the gallery and plays in the phone's player.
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
    var openVideo by remember(id) { mutableStateOf<FlightVideo?>(null) }
    // Step 22: with leave to read the gallery, what was shot during the flight is found without being asked.
    var asked by remember { mutableIntStateOf(0) }
    val access = remember(asked) { FlightMedia.access(context) }
    val photos by produceState(emptyList<Pair<FlightPhoto, Sample>>(), id, reload) {
        value = withContext(Dispatchers.IO) {
            FlightPhotos.list(FlightStore.dir(context, id)).mapNotNull { p -> PhotoPlace.at(f.samples, p.tMs)?.let { p to it } }
        }
    }
    val videos by produceState(emptyList<Pair<FlightVideo, Sample>>(), id, reload) {
        value = withContext(Dispatchers.IO) {
            FlightMedia.videos(FlightStore.dir(context, id)).mapNotNull { v -> PhotoPlace.at(f.samples, v.tMs)?.let { v to it } }
        }
    }
    LaunchedEffect(id, access) {
        if (access == FlightMedia.Access.NONE) return@LaunchedEffect
        val r = withContext(Dispatchers.IO) { FlightMedia.sync(context.applicationContext, FlightStore.dir(context, id), f.samples) }
        if (r.photos > 0 || r.videos > 0) {
            note = listOfNotNull(
                if (r.photos > 0) trn(r.photos, "{0} photo from this flight found in your gallery.", "{0} photos from this flight found in your gallery.", r.photos) else null,
                if (r.videos > 0) trn(r.videos, "{0} video from this flight found in your gallery.", "{0} videos from this flight found in your gallery.", r.videos) else null
            ).joinToString(" ")
        }
        reload++
    }
    LaunchedEffect(photos, videos) {
        PhotoMarks.state.value = id to (photos.map { it.first.tMs to it.second } + videos.map { it.first.tMs to it.second })
            .sortedBy { it.first }.map { doubleArrayOf(it.second.lat, it.second.lon) }
    }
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
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        asked++
        if (FlightMedia.access(context) == FlightMedia.Access.NONE) note = tr("Without access to the gallery Garud cannot find them itself. \"Add photos\" still works.")
    }
    val dir = FlightStore.dir(context, id)
    val strip = remember(photos, videos) {
        (photos.map { Triple(it.first.tMs, it.second, it.first as Any) } + videos.map { Triple(it.first.tMs, it.second, it.first as Any) }).sortedBy { it.first }
    }
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Photos and videos"), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            if (strip.isEmpty()) Kicker(
                if (access == FlightMedia.Access.NONE) tr("Garud can find the photos and videos you shot during this flight, also with the phone's own camera, and place each on the track.")
                else tr("No photos or videos from this flight in your gallery yet. When there are, they appear here by themselves."))
            else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((t, s, item) in strip) {
                    Column(Modifier.clickable { if (item is FlightPhoto) open = item else if (item is FlightVideo) openVideo = item }, horizontalAlignment = Alignment.CenterHorizontally) {
                        val m = Modifier.size(104.dp).clip(RoundedCornerShape(14.dp)).background(c.bg)
                        if (item is FlightPhoto) PhotoImage(FlightPhotos.file(dir, item), 240, m, ContentScale.Crop)
                        else if (item is FlightVideo) Box(contentAlignment = Alignment.Center) {
                            VideoImage(item.uri, 240, m, ContentScale.Crop)
                            Box(Modifier.size(38.dp).clip(RoundedCornerShape(19.dp)).background(Color(0xB3000000)), contentAlignment = Alignment.Center) {
                                Text("▶", color = Color.White, fontSize = 16.sp)
                            }
                        }
                        Kicker(clock(t) + " · " + u.alt((s.baroAlt ?: s.gpsAlt)) + " " + u.alt, c.tx)
                    }
                }
            }
            note?.let { Body(it, c.mu, 13.sp) }
            if (access == FlightMedia.Access.SOME) Body(tr("Garud sees only the photos you chose. To have all of a flight found, allow all photos and videos for Garud in the phone's settings."), c.mu, 13.sp)
            if (access == FlightMedia.Access.NONE) {
                WidePill(tr("Find them by themselves"), { allow.launch(FlightMedia.permissions()) }, strong = true)
                Kicker(tr("Asks for access to your gallery. Garud reads only the time each was taken; nothing leaves the phone."))
            }
            WidePill(if (busy) tr("Adding…") else tr("Add photos"),
                { if (!busy) pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
        }
    }
    open?.let { p ->
        Dialog(onDismissRequest = { open = null }) {
            Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile).padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PhotoImage(FlightPhotos.file(dir, p), 1600, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)), ContentScale.FillWidth)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { WidePill(tr("Close"), { open = null }) }
                    Box(Modifier.weight(1f)) {
                        WidePill(tr("Remove"), {
                            open = null
                            scope.launch { withContext(Dispatchers.IO) { FlightPhotos.remove(dir, p) }; note = null; reload++ }
                        })
                    }
                }
            }
        }
    }
    openVideo?.let { v ->
        Dialog(onDismissRequest = { openVideo = null }) {
            Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile).padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VideoImage(v.uri, 960, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)), ContentScale.FillWidth)
                WidePill(tr("Play"), {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(v.uri), "video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    } catch (_: Exception) { note = tr("No app on this phone could play the video.") }
                    openVideo = null
                }, strong = true)
                Kicker(tr("The video stays in your gallery; the flight keeps a link to it."))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { WidePill(tr("Close"), { openVideo = null }) }
                    Box(Modifier.weight(1f)) {
                        WidePill(tr("Remove"), {
                            openVideo = null
                            scope.launch { withContext(Dispatchers.IO) { FlightMedia.removeVideo(dir, v) }; note = null; reload++ }
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoImage(uri: String, px: Int, modifier: Modifier, scale: ContentScale) {
    val context = LocalContext.current
    val bmp by produceState<android.graphics.Bitmap?>(null, uri, px) { value = withContext(Dispatchers.IO) { FlightMedia.thumb(context.applicationContext, uri, px) } }
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), contentDescription = tr("Video"), modifier = modifier, contentScale = scale)
    else Box(modifier.then(Modifier.size(104.dp)))
}

@Composable
private fun PhotoImage(file: java.io.File, px: Int, modifier: Modifier, scale: ContentScale) {
    val bmp by produceState<android.graphics.Bitmap?>(null, file.path, px) { value = withContext(Dispatchers.IO) { FlightPhotos.thumb(file, px) } }
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), contentDescription = tr("Photo"), modifier = modifier, contentScale = scale)
    else Box(modifier.then(Modifier.size(104.dp)))
}
