package com.paraglidingatlas.garud.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Live
import com.paraglidingatlas.garud.data.LiveIdentity
import com.paraglidingatlas.garud.data.LiveSession
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.record.LiveFeed
import com.paraglidingatlas.garud.record.LiveStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

// Wave 3, S2: live tracking on screen: the in-flight chip, the settings section and the debrief line.

val LIVE_PRIVACY: String get() = tr("Who can see it: anyone you give the link to (and your guide when you are in a tour group). What is sent: your name, position, height, climb, speed, battery and state, only while a flight is being recorded with live tracking on. Positions are deleted after 3 days, and an unused link after 14 days. Nothing else is sent. Stop sharing deletes it at once. Even with live tracking off, a crash alert (if crash detection is on) or an SOS (when tracking is on or you are in a tour group) sends your name and position to the live service.")

/** The in-flight chip: "Live", "Live · 12 queued", "Live · no signal". Sits on its own line under the status row. Shows nothing when live tracking is off. Tap does nothing. */
@Composable
fun LiveChip(modifier: Modifier = Modifier) {
    val status by LiveFeed.status.collectAsStateWithLifecycle()
    LiveChipContent(status, modifier)
}

@Composable
fun LiveChipContent(status: LiveStatus, modifier: Modifier = Modifier) {
    val text = status.chip ?: return
    val c = LocalBento.current
    val dot = when (status.kind) {
        LiveStatus.Kind.SENDING -> c.ok
        LiveStatus.Kind.QUEUED -> c.warn
        else -> c.mu
    }
    Row(
        modifier.widthIn(min = 72.dp).clip(RoundedCornerShape(16.dp)).background(c.tile)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(6.dp))
        Text(text, color = c.tx, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The debrief line "Live tracking: N points sent, battery X% to Y%", when tracking was on for this flight. */
@Composable
fun LiveDebriefLine(f: Flight) {
    val context = LocalContext.current
    var session by remember(f.summary.id) { mutableStateOf<LiveSession?>(null) }
    LaunchedEffect(f.summary.id) {
        session = withContext(Dispatchers.IO) {
            try {
                val dir = FlightStore.file(context, f.summary.id, LiveSession.FILE).parentFile
                if (dir == null) null else LiveSession.forFlight(context.filesDir, dir, f.summary.startMs)
            } catch (_: Exception) {
                null
            }
        }
    }
    val s = session ?: return
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Kicker(tr("Live tracking (beta)"))
            // The kicker already says "Live tracking": the body starts with the figures.
            Body(s.text.removePrefix(tr("Live tracking: ")).replaceFirstChar { it.uppercase() }, c.tx, 15.sp, FontWeight.Bold)
        }
    }
}

/** Settings: "Live tracking (beta)". */
@Composable
fun LiveTrackingSection(prefs: Prefs, onChange: ((Prefs) -> Prefs) -> Unit) {
    val c = LocalBento.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by LiveFeed.status.collectAsStateWithLifecycle()
    var linkVersion by remember { mutableIntStateOf(0) }
    var link by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(linkVersion) { link = withContext(Dispatchers.IO) { LiveIdentity.get(context).link } }
    var confirm by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(prefs.pilotName) }
    val setUp = Live.configured

    Spacer(Modifier.height(4.dp))
    Text(tr("Live tracking (beta)"), color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("BETA", color = c.orange, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.orange.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 4.dp))
            Spacer(Modifier.width(8.dp))
            Body(tr("{0}. Not an emergency service.", Live.BETA_TEXT), c.mu, 13.sp)
        }
        if (!setUp) Body(tr("{0}. The switch is kept for when it is.", Live.NOT_SET_UP_TEXT), c.orange, 14.sp, FontWeight.Bold)
        Toggle(
            tr("Live tracking"),
            when {
                !prefs.liveOn -> tr("Off. Nothing is sent")
                !setUp -> tr("On, waiting for the service")
                else -> tr("Sends your position every {0} s while recording", prefs.liveEverySec)
            },
            prefs.liveOn
        ) { v -> onChange { it.copy(liveOn = v) } }
        BentoField(tr("Your name"), name, { t -> name = t.take(40); onChange { it.copy(pilotName = name.trim()) } },
            tr("Shown on your link and to a tour guide"), onTile = true)
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Kicker(tr("A point every"))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.bg).padding(3.dp)) {
                Prefs.LIVE_INTERVALS.forEach { s ->
                    val on = s == prefs.liveEverySec
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) c.tx else Color.Transparent)
                            .clickable(role = Role.RadioButton) { onChange { it.copy(liveEverySec = s) } }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("$s s", color = if (on) c.bg else c.mu, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight) }
                }
            }
            Body(tr("More often shows the flight better and uses a little more battery."), c.mu, 12.sp)
        }
        liveStatusLine(status)?.let { Body(it, c.mu, 13.sp, FontWeight.Bold) }
        // The link and its buttons only once the service is set up: before that there is nothing to share.
        if (setUp) {
            link?.let { l ->
                Body(l, c.tx, 13.sp, FontWeight.Bold)
                Pill(tr("Share link"), { shareLink(context, l) }, Modifier.fillMaxWidth(), strong = true)
            }
            Pill(tr("Stop sharing and make a new link"), { confirm = true },
                Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        }
        Body(LIVE_PRIVACY, c.mu, 12.sp)
    }

    if (confirm) {
        BentoConfirm(
            title = tr("Stop sharing?"),
            text = tr("Your track is deleted from the server and the old link stops working. You get a new link to share."),
            confirm = tr("Stop sharing"),
            dismiss = tr("Keep the link"),
            onConfirm = {
                confirm = false
                scope.launch {
                    withContext(Dispatchers.IO) { LiveIdentity.newLink(context, Live.api) }
                    linkVersion++
                    Toast.makeText(context, tr("New link made. The old link no longer works."), Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = { confirm = false }
        )
    }
}

/** "Last sent 14:02, 3 queued", or null when there is nothing to say. */
fun liveStatusLine(s: LiveStatus): String? {
    val last = s.lastSentAt?.let { tr("Last sent ") + SimpleDateFormat("HH:mm", com.paraglidingatlas.garud.data.Lang.locale).format(Date(it)) }
    val queued = if (s.queued > 0) "${s.queued} queued" else null
    val signal = if (s.offline) tr("no signal") else null
    return listOfNotNull(last, signal, queued).joinToString(", ").ifEmpty { null }?.replaceFirstChar { it.uppercase() }
}

private fun shareLink(context: Context, link: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, tr("Follow my flight on Garud"))
        .putExtra(Intent.EXTRA_TEXT, tr("Follow my paragliding flight live on Garud (beta, not an emergency service): {0}", link))
    context.startActivity(Intent.createChooser(send, tr("Share live link")))
}
