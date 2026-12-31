package com.paraglidingatlas.garud.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Live
import com.paraglidingatlas.garud.data.LiveResult
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.ShareCard
import com.paraglidingatlas.garud.data.WebLink
import com.paraglidingatlas.garud.data.WebShare
import com.paraglidingatlas.garud.data.WebShareStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.paraglidingatlas.garud.l10n.tr

/** What the screen knows about the flight before anything is sent. */
data class WebShareInfo(
    val date: String, val site: String, val pilotName: String, val hasPulse: Boolean, val sample: Boolean
)

/**
 * Wave 8, 8.1: put one flight on the web as a page anyone with the link can open, share the link, change what the
 * page shows, or remove it. Nothing leaves the phone until the pilot presses the button.
 */
@Composable
fun WebShareScreen(id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val places by Places.all.collectAsState()
    val prefs by Settings.state.collectAsState()
    var flight by remember { mutableStateOf<Flight?>(null) }
    var body by remember { mutableStateOf<FlightBody?>(null) }
    var missing by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf<WebLink?>(null) }
    var showName by remember { mutableStateOf(true) }
    var showPulse by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var confirmRemove by remember { mutableStateOf(false) }

    LaunchedEffect(id) {
        val loaded = withContext(Dispatchers.IO) {
            val f = FlightStore.load(context, id)?.takeIf { it.samples.size >= 2 } ?: return@withContext null
            Triple(f, runCatching { loadFlightBody(context, f) }.getOrNull(), WebShareStore.get(context, id))
        }
        if (loaded == null) { missing = true; return@LaunchedEffect }
        flight = loaded.first; body = loaded.second; link = loaded.third
        loaded.third?.let { showName = it.name; showPulse = it.pulse }
    }

    val f = flight
    val info = remember(f, body, places, prefs.pilotName) {
        f?.let {
            val first = it.samples.first()
            WebShareInfo(
                date = ShareCard.dateText(it.summary.startMs),
                site = it.notes.site?.takeIf { s -> s.isNotBlank() } ?: ShareCard.siteName(first.lat, first.lon, places),
                pilotName = if (com.paraglidingatlas.garud.data.DemoLibrary.isLibrary(it.meta)) com.paraglidingatlas.garud.data.DemoLibrary.PILOT else prefs.pilotName.trim(),
                hasPulse = body?.stress != null,
                sample = DemoFlights.isDemo(it.summary.id)
            )
        }
    }

    fun publish() {
        val fl = flight ?: return
        val i = info ?: return
        val api = WebShareStore.api
        if (api == null) { note = Live.NOT_SET_UP_TEXT; return }
        busy = true; note = ""
        scope.launch {
            val named = showName && i.pilotName.isNotEmpty()
            val pulse = showPulse && i.hasPulse
            val r = withContext(Dispatchers.Default) {
                val payload = WebShare.payload(fl, body?.stress, if (named) i.pilotName else "", i.site, i.date, pulse, i.sample, prefs.colourSafe)
                WebShareStore.publish(context, api, id, payload, named, pulse)
            }
            busy = false
            when (r) {
                is LiveResult.Ok -> {
                    note = if (link == null) tr("On the web. Share the link below.") else tr("The page is updated."); link = r.value
                    com.paraglidingatlas.garud.data.CloudSync.poke(context) // Wave 8, 8.4: signed in, the page is tied to the account
                }
                is LiveResult.Failed -> note = webShareError(r)
            }
        }
    }

    WebShareContent(
        info = info, missing = missing, link = link, showName = showName, showPulse = showPulse, busy = busy, note = note,
        configured = Live.configured,
        onBack = onBack, onName = { showName = it }, onPulse = { showPulse = it },
        onPublish = { publish() },
        onShare = { link?.let { l -> shareLink(context, l.url, info) } },
        onCopy = { link?.let { l -> clipboard.setText(AnnotatedString(l.url)); note = tr("Link copied.") } },
        onOpen = { link?.let { l -> if (!openLink(context, l.url)) note = tr("No browser on this phone could open the page.") } },
        onRemove = { confirmRemove = true }
    )

    if (confirmRemove) {
        BentoConfirm(
            title = tr("Remove this flight from the web?"),
            text = tr("The link stops working for everyone who has it. The flight stays in your logbook."),
            confirm = tr("Remove from the web"),
            dismiss = tr("Keep it"),
            onConfirm = {
                confirmRemove = false
                busy = true; note = ""
                scope.launch {
                    val gone = withContext(Dispatchers.IO) { WebShareStore.remove(context, WebShareStore.api, id) }
                    busy = false
                    link = null
                    note = if (gone) tr("Removed from the web.") else tr("No signal: the page is removed as soon as Garud is open with signal.")
                }
            },
            onDismiss = { confirmRemove = false }
        )
    }
}

/** Words for a refusal, in the pilot's terms. */
fun webShareError(r: LiveResult.Failed): String = when {
    r.code == LiveResult.NOT_SET_UP -> Live.NOT_SET_UP_TEXT
    r.code == LiveResult.BUSY -> tr("The service is busy just now. Try again in an hour.")
    r.offline -> tr("No signal. Try again when the phone is online.")
    else -> tr("The service refused the flight ({0}). Nothing was put on the web.", r.code)
}

private fun shareLink(context: Context, url: String, info: WebShareInfo?) {
    val text = (info?.let { tr("My flight at {0}, {1}: ", it.site, it.date) } ?: tr("My flight: ")) + url
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, tr("Share the link")))
}

/** The layout, apart from loading and the service, so it can be checked without a phone. */
@Composable
fun WebShareContent(
    info: WebShareInfo?, missing: Boolean, link: WebLink?, showName: Boolean, showPulse: Boolean, busy: Boolean, note: String,
    configured: Boolean,
    onBack: () -> Unit, onName: (Boolean) -> Unit, onPulse: (Boolean) -> Unit, onPublish: () -> Unit,
    onShare: () -> Unit, onCopy: () -> Unit, onOpen: () -> Unit, onRemove: () -> Unit
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(info?.date ?: tr("Debrief"), tr("Flight page on the web"), onBack)
        Spacer(Modifier.height(2.dp))
        if (missing) {
            BTile(Modifier.fillMaxWidth()) { Body(tr("This flight could not be opened."), c.tx) }
            WidePill(tr("Back"), onBack, strong = true)
            return@Column
        }
        if (info == null) { Body(tr("Loading…"), c.mu); return@Column }

        if (link != null) {
            BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Kicker(tr("On the web since {0}", ShareCard.dateText(link.atMs)), c.softTx)
                    // The phone's own font: Inter Tight draws "9x0" in a link as a multiplication sign.
                    androidx.compose.material3.Text(link.url, color = c.tx, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
                    Body(tr("Anyone with this link can open the page. It is not listed anywhere. It is removed by itself on {0} unless you update it.", ShareCard.dateText(link.untilMs)), c.softTx, 13.sp)
                }
            }
            WidePill(tr("Share the link"), onShare, strong = true)
            WidePill(tr("Copy the link"), onCopy)
            WidePill(tr("Open the page"), onOpen)
        } else {
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Kicker(tr("What goes on the web"))
                    Body(tr("This flight's track on a map, its height line and climb, the date, and \"{0}\" as the site.", info.site), c.tx, 15.sp, FontWeight.SemiBold)
                    Body(tr("Anyone with the link can open it in a browser, without Garud. The page is not listed anywhere, and nothing is sent before you press the button."), c.mu, 13.sp)
                    if (info.sample) Body(tr("This is a sample flight. Its page says so."), c.mu, 13.sp)
                }
            }
        }

        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Kicker(if (link != null) tr("What the page shows") else tr("Your choice"))
                if (info.pilotName.isNotEmpty()) Toggle(tr("Show my name"), tr("\"{0}\" under the site name", info.pilotName), showName, onName)
                else Body(tr("Your name is not shown: none is set in Settings."), c.mu, 14.sp)
                if (info.hasPulse) Toggle(tr("Show where my pulse rose"), tr("Pulse colours and the highest moments"), showPulse, onPulse)
                else Body(tr("No pulse on this flight: the page colours the track by climb."), c.mu, 14.sp)
            }
        }

        val changed = link != null && (link.name != (showName && info.pilotName.isNotEmpty()) || link.pulse != (showPulse && info.hasPulse))
        when {
            !configured -> BTile(Modifier.fillMaxWidth()) { Body(Live.NOT_SET_UP_TEXT, c.tx, 15.sp, FontWeight.SemiBold) }
            busy -> BTile(Modifier.fillMaxWidth()) { Body(tr("Working…"), c.mu) }
            link == null -> WidePill(tr("Put this flight on the web"), onPublish, strong = true)
            changed -> WidePill(tr("Update the page"), onPublish, strong = true)
        }
        if (note.isNotEmpty()) Body(note, c.tx, 15.sp, FontWeight.Bold)

        if (link != null) {
            if (!busy) WidePill(tr("Remove from the web"), onRemove, color = c.pulse)
        } else {
            Body(tr("You can remove it at any time from this screen. Deleting the flight removes its page too. Without that the page is removed by itself after 12 months."), c.mu, 13.sp)
        }
        Spacer(Modifier.height(16.dp))
    }
}
