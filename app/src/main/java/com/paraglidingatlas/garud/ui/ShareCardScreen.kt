package com.paraglidingatlas.garud.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import com.paraglidingatlas.garud.data.FlightPhotos
import com.paraglidingatlas.garud.data.ShareKind
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Igc
import com.paraglidingatlas.garud.data.IgcCheck
import com.paraglidingatlas.garud.data.IgcReport
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.ShareCardFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.paraglidingatlas.garud.l10n.tr

/** P1: a picture of the flight to share, and the IGC file checked for XContest. */
@Composable
fun ShareCardScreen(id: String, onBack: () -> Unit, onWebPage: () -> Unit = {}) {
    val context = LocalContext.current
    val c = LocalBento.current
    val u = LocalUnits.current
    val places by Places.all.collectAsState()
    var flight by remember { mutableStateOf<Flight?>(null) }
    var missing by remember { mutableStateOf(false) }
    var format by remember { mutableStateOf(ShareCardFormat.POST) }
    var pulse by remember { mutableStateOf(false) }
    var image by remember { mutableStateOf<Bitmap?>(null) }
    // Pack C, C1: the figures over the pilot's own photo, or alone and see-through.
    var kind by rememberSaveable { mutableStateOf(ShareKind.CARD) }
    var photoUri by rememberSaveable { mutableStateOf<String?>(null) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var photoFailed by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) photoUri = uri.toString() }
    val own by produceState(emptyList<java.io.File>(), id) {
        value = withContext(Dispatchers.IO) { FlightStore.dir(context, id).let { d -> FlightPhotos.list(d).map { FlightPhotos.file(d, it) } } }
    }
    LaunchedEffect(photoUri) {
        val u = photoUri ?: return@LaunchedEffect
        val b = withContext(Dispatchers.IO) { loadStickerPhoto(context, android.net.Uri.parse(u)) }
        photoFailed = b == null
        if (b != null) photo = b
    }
    // The flight's own first photo is offered without asking.
    LaunchedEffect(own) { if (photoUri == null) own.firstOrNull()?.let { photoUri = android.net.Uri.fromFile(it).toString() } }
    var igc by remember { mutableStateOf<IgcReport?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(id) {
        val f = withContext(Dispatchers.IO) { FlightStore.load(context, id) }
        if (f == null || f.samples.size < 2) missing = true else flight = f
    }
    val info = remember(flight, u, places) { flight?.let { shareCardInfo(it, u, places) } }
    val alts = remember(flight) { flight?.let { stickerAlts(it) }.orEmpty() }
    LaunchedEffect(info, format, pulse, c, kind, photo) {
        val i = info ?: return@LaunchedEffect
        image = withContext(Dispatchers.Default) {
            when (kind) {
                ShareKind.CARD -> renderShareCard(context, i, format, c, pulse)
                ShareKind.PHOTO -> photo?.let { renderSticker(context, i, alts, format, it) }
                ShareKind.STICKER -> renderSticker(context, i, alts, format, null)
            }
        }
    }

    ShareCardContent(
        info = info, missing = missing, image = image, format = format, pulse = pulse, igc = igc,
        onBack = onBack, onWebPage = onWebPage,
        kind = kind, onKind = { kind = it }, hasPhoto = photo != null, photoFailed = photoFailed, ownPhotos = own,
        onPickPhoto = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onOwnPhoto = { photoUri = android.net.Uri.fromFile(it).toString() },
        onFormat = { format = it },
        onPulse = { pulse = it },
        onShareImage = {
            val bmp = image ?: return@ShareCardContent
            scope.launch {
                val name = when (kind) { ShareKind.CARD -> format.fileName; ShareKind.PHOTO -> "garud-flight-photo.png"; ShareKind.STICKER -> "garud-flight-sticker.png" }
                val file = withContext(Dispatchers.IO) { savePng(context, bmp, name) }
                shareFile(context, file, "image/png", tr("My flight"))
            }
        },
        onCheckIgc = {
            val f = flight ?: return@ShareCardContent
            scope.launch { igc = withContext(Dispatchers.IO) { IgcCheck.check(igcFile(context, f).readText()) } }
        },
        onShareIgc = {
            val f = flight ?: return@ShareCardContent
            scope.launch {
                val file = withContext(Dispatchers.IO) { igcFile(context, f) }
                shareFile(context, file, "application/octet-stream", tr("Garud flight {0}.igc", f.summary.id))
            }
        }
    )
}

/** The layout, apart from loading and sharing, so it can be checked without a phone. */
@Composable
fun ShareCardContent(
    info: ShareCardInfo?, missing: Boolean, image: Bitmap?, format: ShareCardFormat, pulse: Boolean, igc: IgcReport?,
    onBack: () -> Unit, onFormat: (ShareCardFormat) -> Unit, onPulse: (Boolean) -> Unit,
    onShareImage: () -> Unit, onCheckIgc: () -> Unit, onShareIgc: () -> Unit,
    onWebPage: () -> Unit = {}, // Wave 8, 8.1
    // Pack C, C1
    kind: ShareKind = ShareKind.CARD, onKind: (ShareKind) -> Unit = {}, hasPhoto: Boolean = false, photoFailed: Boolean = false,
    ownPhotos: List<java.io.File> = emptyList(), onPickPhoto: () -> Unit = {}, onOwnPhoto: (java.io.File) -> Unit = {}
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(info?.date ?: tr("Debrief"), tr("Share card"), onBack)
        Spacer(Modifier.height(2.dp))
        if (missing) {
            BTile(Modifier.fillMaxWidth()) { Body(tr("This flight could not be opened."), c.tx) }
            WidePill(tr("Back to debrief"), onBack, strong = true)
            return@Column
        }
        if (info == null) { Body(tr("Loading…"), c.mu); return@Column }

        SegmentPicker(listOf(tr("Card"), tr("Your photo"), tr("Sticker")), ShareKind.entries.indexOf(kind)) { onKind(ShareKind.entries[it]) }
        SegmentPicker(ShareCardFormat.entries.map { it.label + if (it == ShareCardFormat.POST) " 4:5" else " 9:16" },
            ShareCardFormat.entries.indexOf(format)) { onFormat(ShareCardFormat.entries[it]) }

        // The preview, at the image's own shape.
        val ratio = format.width.toFloat() / format.height
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxWidth(if (format == ShareCardFormat.STORY) 0.72f else 1f).aspectRatio(ratio)
                    .clip(RoundedCornerShape(18.dp)).background(if (kind == ShareKind.STICKER) Color(0xFF5B7C99) else c.tile)
                    .border(1.5.dp, c.mu.copy(alpha = 0.3f), RoundedCornerShape(18.dp))
            ) {
                if (kind == ShareKind.PHOTO && !hasPhoto) Box(Modifier.fillMaxSize().clickable(role = Role.Button, onClick = onPickPhoto).padding(24.dp), contentAlignment = Alignment.Center) {
                    Body(if (photoFailed) tr("That picture could not be opened. Tap to choose another.") else tr("Tap to choose a photo. The flight's figures and height line are drawn over it."), c.mu)
                }
                else if (image != null) Image(image.asImageBitmap(), tr("Share card preview"), Modifier.fillMaxSize())
                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Body(tr("Drawing…"), c.mu) }
            }
        }

        if (kind == ShareKind.PHOTO) {
            if (ownPhotos.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ownPhotos.forEach { f -> StickerThumb(f) { onOwnPhoto(f) } }
            }
            WidePill(if (hasPhoto) tr("Choose another photo") else tr("Choose a photo"), onPickPhoto)
            Body(tr("The photo stays on this phone until you share the picture."), c.mu, 13.sp)
        }
        if (kind == ShareKind.STICKER) Body(tr("See-through: only the figures, the track and the height line, with nothing behind them. Share it into an app that lets you lay a picture over your own photo or video. The blue here is only the preview."), c.mu, 13.sp)
        if (kind == ShareKind.CARD && info.avgPulse != null) BTile(Modifier.fillMaxWidth()) {
            Toggle(tr("Average pulse line"), tr("Adds \"Average pulse {0} bpm\" to the card", info.avgPulse), pulse, onPulse)
        }
        if (kind != ShareKind.PHOTO || hasPhoto) WidePill(tr("Share image"), onShareImage, strong = true)
        if (kind == ShareKind.CARD) Body(tr("No map tiles on the card: the track is drawn to scale on a plain background."), c.mu, 13.sp)

        // Wave 8, 8.1: the flight as a page anyone can open in a browser.
        Spacer(Modifier.height(4.dp))
        WidePill(tr("Flight page on the web"), onWebPage)
        Body(tr("A link to this flight's map and height line, for people without Garud. You choose what it shows."), c.mu, 13.sp)

        // IGC for XContest: checked first, then shared through the share sheet.
        Spacer(Modifier.height(4.dp))
        WidePill(tr("Share IGC for XContest"), onCheckIgc)
        igc?.let { r ->
            BTile(Modifier.fillMaxWidth(), bg = if (r.ok) c.soft else c.pulse.copy(alpha = 0.12f), fg = c.tx, pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Kicker(if (r.ok) tr("IGC file checked · {0} track points", r.fixes) else tr("IGC file has problems"), if (r.ok) c.softTx else c.pulse)
                    if (r.ok && r.warnings.isEmpty()) Body(tr("The file looks right for upload."), c.tx, 15.sp, FontWeight.SemiBold)
                    r.problems.forEach { Body(it, c.pulse, 14.sp, FontWeight.SemiBold) }
                    r.warnings.forEach { Body(it, c.tx, 14.sp) }
                    Body(tr("XContest has no upload from apps: save this file and upload it at xcontest.org."), c.tx, 15.sp, FontWeight.Bold)
                    Body(tr("The file has no security record, so XContest will show it as not validated."), if (r.ok) c.softTx else c.mu, 12.sp)
                    Spacer(Modifier.height(2.dp))
                    WidePill(if (r.ok) tr("Save or share the IGC file") else tr("Share it anyway"), onShareIgc, strong = r.ok)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** One of the flight's own photos, to put behind the figures. */
@Composable
private fun StickerThumb(file: File, onClick: () -> Unit) {
    val c = LocalBento.current
    val bmp by produceState<Bitmap?>(null, file.path) { value = withContext(Dispatchers.IO) { FlightPhotos.thumb(file, 200) } }
    Box(Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(c.tile).clickable(role = Role.Button, onClick = onClick)) {
        bmp?.let { Image(it.asImageBitmap(), tr("Photo"), Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
    }
}

/** A row of choices; the chosen one dark. Used by the share card and the replay. */
@Composable
internal fun SegmentPicker(options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    val c = LocalBento.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.tile).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) c.tx else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onPick(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text(o, color = if (on) c.bg else c.mu, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1) }
        }
    }
}

private fun shareDir(context: Context) = File(context.cacheDir, "share").apply { mkdirs() }

private fun savePng(context: Context, bmp: Bitmap, name: String): File {
    val f = File(shareDir(context), name)
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return f
}

/** The flight's saved IGC file, or one written now into the share folder when the flight has none. */
private fun igcFile(context: Context, f: Flight): File {
    IgcShare.file(context, f.summary.id)?.let { return it } // Wave 5, R7: pilot and glider in the header
    return File(shareDir(context), tr("garud-{0}.igc", f.summary.id)).apply { writeText(Igc.write(f.samples, Igc.pilotOf(com.paraglidingatlas.garud.data.Settings.state.value.pilotName))) }
}

private fun shareFile(context: Context, file: File, type: String, subject: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType(type)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(subject, uri)
    context.startActivity(Intent.createChooser(send, tr("Share")))
}
