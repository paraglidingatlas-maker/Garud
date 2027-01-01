package com.paraglidingatlas.garud.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle // Wave 3, T1
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Retrieve
import com.paraglidingatlas.garud.data.VoiceNote
import com.paraglidingatlas.garud.record.VoiceNoteRules
import com.paraglidingatlas.garud.record.VoiceNotes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

/**
 * True when [flight] is the newest of its kind (real, or sample and simulated) in the logbook, so it is
 * the one just landed. Read once per debrief, off the main thread; false until read. Always true in previews.
 */
@Composable
fun rememberIsLatest(flight: Flight): Boolean {
    if (LocalInspectionMode.current) return true
    val context = LocalContext.current
    var latest by remember(flight.summary.id) { mutableStateOf(false) }
    LaunchedEffect(flight.summary.id) {
        latest = withContext(Dispatchers.IO) {
            runCatching { Retrieve.isNewestOfKind(flight.summary.id, FlightStore.list(context)) }.getOrDefault(false)
        }
    }
    return latest
}

/** "Send to retrieve" on the debrief of the newest flight ([latest] from [rememberIsLatest]). */
@Composable
fun RetrieveButton(latest: Boolean, onRetrieve: () -> Unit) {
    if (!latest) return
    TourLandedButtons() // Wave 3, T1: "Landed OK" / "Need pickup" for a pilot in a tour group
    WidePill(tr("Send to retrieve"), onRetrieve, strong = true)
}

/**
 * Step 10 (beta): for a pilot with live tracking on and no tour group, two buttons that put "Landed OK" or "Needs
 * pickup" on the live link, so the people following know without a call.
 */
@Composable
private fun SoloLandedButtons() {
    val context = LocalContext.current
    val prefs by com.paraglidingatlas.garud.data.Settings.state.collectAsStateWithLifecycle()
    if (!prefs.liveOn || !com.paraglidingatlas.garud.data.Live.configured) return
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { com.paraglidingatlas.garud.data.LandedStatus.ensureLoaded(context) } }
    val s by com.paraglidingatlas.garud.data.LandedStatus.state.collectAsStateWithLifecycle()
    val c = LocalBento.current
    val open by com.paraglidingatlas.garud.data.OpenAlerts.state.collectAsStateWithLifecycle()
    val crash by com.paraglidingatlas.garud.record.CrashWatch.state.collectAsStateWithLifecycle()
    val alarm = open.isNotEmpty() || crash.phase != com.paraglidingatlas.garud.data.CrashPhase.IDLE
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(
            com.paraglidingatlas.garud.data.PilotState.LANDED_OK to tr("Landed safe"),
            com.paraglidingatlas.garud.data.PilotState.NEED_PICKUP to tr("Need a ride")
        ).forEach { (state, label) ->
            val on = s.chosen == state
            Box(
                Modifier.weight(1f).height(72.dp).clip(RoundedCornerShape(20.dp)).background(c.tile)
                    .then(if (on) Modifier.border(2.dp, c.ok, RoundedCornerShape(20.dp)) else Modifier)
                    .clickable(role = Role.Button, enabled = !alarm) {
                        com.paraglidingatlas.garud.data.LandedStatus.set(context, state, alarmOpen = crash.phase != com.paraglidingatlas.garud.data.CrashPhase.IDLE)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(if (on) "✓ $label" else label, color = if (alarm) c.mu else c.tx, fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            }
        }
    }
    Body(
        when {
            alarm -> tr("An alert from this phone is still open. Cancel it first.")
            s.pending != null -> tr("No signal yet: Garud keeps trying to put it on your live link.")
            s.sent != null -> tr("Your live link shows: {0}. ", stateWord(s.sent!!)) + com.paraglidingatlas.garud.data.Live.BETA_TEXT + "."
            else -> tr("Tell the people following your live link how it went. ") + com.paraglidingatlas.garud.data.Live.BETA_TEXT + "."
        },
        if (alarm) c.orange else c.mu, 13.sp
    )
}

/**
 * Wave 3, T1 (beta): for a pilot in a tour group, two big buttons that tell the guide how the landing went.
 * The choice is saved at once and sent in the background, retried while there is no signal.
 */
@Composable
fun TourLandedButtons() {
    if (LocalInspectionMode.current) return
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { com.paraglidingatlas.garud.data.Tour.ensureLoaded(context) } }
    val s by com.paraglidingatlas.garud.data.Tour.state.collectAsStateWithLifecycle()
    if (s.role != com.paraglidingatlas.garud.data.TourRole.PILOT || !s.inGroup) { SoloLandedButtons(); return } // Step 10
    val c = LocalBento.current
    val chosen = s.pending ?: s.sent
    // Wave 3 review: not over an open crash or SOS alert; that is cancelled first (the button is shown below).
    val open by com.paraglidingatlas.garud.data.OpenAlerts.state.collectAsStateWithLifecycle()
    val crash by com.paraglidingatlas.garud.record.CrashWatch.state.collectAsStateWithLifecycle()
    val alarm = open.isNotEmpty() || crash.phase != com.paraglidingatlas.garud.data.CrashPhase.IDLE
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(
            com.paraglidingatlas.garud.data.PilotState.LANDED_OK to tr("Landed OK"),
            com.paraglidingatlas.garud.data.PilotState.NEED_PICKUP to tr("Need pickup")
        ).forEach { (state, label) ->
            val on = chosen == state
            // The chosen one is a quiet selected tile with a tick; orange stays for the action below.
            Box(
                Modifier.weight(1f).height(72.dp).clip(RoundedCornerShape(20.dp)).background(c.tile)
                    .then(if (on) Modifier.border(2.dp, c.ok, RoundedCornerShape(20.dp)) else Modifier)
                    .clickable(role = Role.Button, enabled = !alarm) {
                        com.paraglidingatlas.garud.data.Tour.setOwnState(context, state, alarmOpen = crash.phase != com.paraglidingatlas.garud.data.CrashPhase.IDLE)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(if (on) "✓ $label" else label, color = if (alarm) c.mu else c.tx, fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            }
        }
    }
    if (alarm) {
        Body(tr("An alert from this phone is still open. Cancel it first, then tell your guide how it went."), c.orange, 13.sp, FontWeight.Bold)
        CancelAlertPart()
        return
    }
    Body(
        when {
            !com.paraglidingatlas.garud.data.Live.configured -> com.paraglidingatlas.garud.data.Live.NOT_SET_UP_TEXT
            s.pending != null -> tr("No signal yet: Garud keeps trying to tell your guide.")
            s.sent != null -> tr("Your guide sees: {0}. ", stateWord(s.sent!!)) + com.paraglidingatlas.garud.data.Live.BETA_TEXT + "."
            else -> tr("Tell your guide how it went. ") + com.paraglidingatlas.garud.data.Live.BETA_TEXT + "."
        },
        if (s.pending != null) c.orange else c.mu, 13.sp
    )
}

/** The recording state of one record button. */
private sealed interface Rec {
    data object Idle : Rec
    data class Running(val ms: Long) : Rec
    data class Done(val text: String) : Rec
}

/**
 * Records a note pinned to [pinMs], asking for the microphone the first time only. Refusal is shown once
 * as a line under the button; Android is asked again only when the pilot taps again.
 */
@Composable
private fun rememberRecorder(flightId: String, pinMs: Long, taken: () -> Collection<String>, onSaved: (VoiceNote) -> Unit): RecorderHandle {
    val context = LocalContext.current
    var rec by remember { mutableStateOf<Rec>(Rec.Idle) }
    var refused by remember { mutableStateOf(false) }
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }

    fun stop() {
        val note = VoiceNotes.stop(pinMs)
        rec = if (note != null) {
            VoiceNotes.save(context, flightId, note)
            onSaved(note)
            Rec.Done(tr("Saved"))
        } else Rec.Done(tr("Too short or not recorded. Hold the phone near your mouth and try again."))
    }

    fun start() {
        val ok = VoiceNotes.start(context, flightId, pinMs, taken()) { stop() }
        rec = if (ok) Rec.Running(0) else Rec.Done(tr("The microphone would not start. Try again."))
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        granted = yes
        refused = !yes
        if (yes) start()
    }

    LaunchedEffect(rec is Rec.Running) {
        while (rec is Rec.Running) {
            delay(200)
            if (VoiceNotes.recording) rec = Rec.Running(VoiceNotes.elapsedMs())
        }
    }
    DisposableEffect(Unit) { onDispose { VoiceNotes.cancel(); VoiceNotes.stopPlaying() } }

    return RecorderHandle(
        state = rec, granted = granted, refused = refused,
        onTap = {
            when {
                rec is Rec.Running -> stop()
                granted -> start()
                else -> ask.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    )
}

private class RecorderHandle(val state: Rec, val granted: Boolean, val refused: Boolean, val onTap: () -> Unit)

/** The record button with its one line underneath. */
@Composable
private fun RecordControl(label: String, h: RecorderHandle) {
    val c = LocalBento.current
    val s = h.state
    if (s is Rec.Running) {
        val left = ((VoiceNoteRules.MAX_MS - s.ms) / 1000).coerceAtLeast(0)
        Box(
            Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(18.dp)).background(c.orange)
                .clickable(role = Role.Button, onClick = h.onTap),
            contentAlignment = Alignment.Center
        ) {
            Text(tr("● Recording · {0} s left · tap to stop", left), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
        }
    } else WidePill(label, h.onTap, strong = true)
    when {
        s is Rec.Done -> Body(s.text, if (s.text == tr("Saved")) c.ok else c.orange, 13.sp)
        h.refused -> Body(tr("Microphone not allowed, so no note was recorded. You can allow it in the phone's app settings."), c.mu, 13.sp)
        !h.granted && s !is Rec.Running -> Body(tr("Up to 20 seconds. Garud asks for the microphone once, only to record your notes."), c.mu, 13.sp)
        s !is Rec.Running -> Body(tr("Up to 20 seconds, pinned to the moment."), c.mu, 13.sp)
    }
}

/** "Add voice note here" for the Finding view, pinned to that moment. */
@Composable
fun VoiceNoteHere(flight: Flight, pinMs: Long) {
    if (LocalInspectionMode.current) { WidePill(tr("Add voice note here"), {}); return }
    val context = LocalContext.current
    val id = flight.summary.id
    val h = rememberRecorder(id, pinMs, { FlightStore.loadNotes(context, id).voiceNotes.map { it.file } }) {}
    RecordControl(tr("Add voice note here"), h)
}

/**
 * The voice notes card on the debrief: the notes with time, play and delete, their pins along the flight,
 * and, on the newest flight, the record button (pinned to the landing).
 */
@Composable
fun VoiceNotesCard(flight: Flight, latest: Boolean) {
    if (LocalInspectionMode.current) {
        VoiceNotesContent(flight, flight.notes.voiceNotes, null, {}, {}) { WidePill(tr("Record a voice note"), {}, strong = true) }
        return
    }
    val context = LocalContext.current
    val id = flight.summary.id
    var notes by remember(id) { mutableStateOf(flight.notes.voiceNotes) }
    var playing by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<VoiceNote?>(null) }
    val pin = remember(id) { VoiceNoteRules.landingPin(flight) }

    VoiceNotesContent(
        flight, notes, playing,
        onPlay = { n ->
            if (playing == n.file) { VoiceNotes.stopPlaying(); playing = null }
            else playing = if (VoiceNotes.play(context, id, n) { playing = null }) n.file else null
        },
        onDelete = { confirm = it }
    ) {
        if (latest) {
            val h = rememberRecorder(id, pin, { notes.map { it.file } }) { notes = FlightStore.loadNotes(context, id).voiceNotes }
            RecordControl(tr("Record a voice note"), h)
        }
    }
    confirm?.let { n ->
        BentoConfirm(
            title = tr("Delete this voice note?"), text = tr("The recording is removed from this phone."),
            confirm = tr("Delete note"), dismiss = tr("Keep it"),
            onConfirm = {
                if (playing == n.file) playing = null
                notes = VoiceNotes.delete(context, id, n).voiceNotes
                confirm = null
            },
            onDismiss = { confirm = null }
        )
    }
}

/** The card's layout, apart from recording and playing, so it can be checked without a phone. */
@Composable
fun VoiceNotesContent(
    flight: Flight, notes: List<VoiceNote>, playing: String?,
    onPlay: (VoiceNote) -> Unit, onDelete: (VoiceNote) -> Unit,
    record: @Composable () -> Unit
) {
    val c = LocalBento.current
    val s = flight.summary
    val start = flight.samples.firstOrNull()?.t ?: s.startMs
    val landing = remember(flight) { VoiceNoteRules.landingPin(flight) }
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Voice notes"), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                Kicker(if (notes.isEmpty()) tr("None yet") else trn(notes.size, "{0} note", "{0} notes", notes.size))
            }
            if (notes.isNotEmpty()) {
                val alt = remember(flight) { flight.samples.map { it.gpsAlt.toFloat() } }
                BentoChart(alt, c.sky, tr("Voice notes along the flight"), VoiceNoteRules.fractions(notes, start, s.durationS), 70.dp,
                    notes.indices.map { "${it + 1}" })
                notes.forEachIndexed { i, n ->
                    val at = if (abs(n.t - landing) < 5_000) tr("At landing") else formatDuration((n.t - start) / 1000) + tr(" into the flight")
                    NoteRow(i + 1, at, n.lengthMs, playing == n.file, { onPlay(n) }, { onDelete(n) })
                }
            } else {
                Body(tr("Say what you noticed while it is fresh: the thermal you missed, how the landing felt."), c.mu, 14.sp)
            }
            record()
        }
    }
}

@Composable
private fun NoteRow(n: Int, at: String, lengthMs: Long, playing: Boolean, onPlay: () -> Unit, onDelete: () -> Unit) {
    val c = LocalBento.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(c.tx), contentAlignment = Alignment.Center) {
            Text("$n", color = c.bg, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(at, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
            Kicker(String.format(Locale.US, "%d s", Math.round(lengthMs / 1000.0)))
        }
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(if (playing) c.orange else c.bg)
                .clickable(role = Role.Button, onClick = onPlay).semantics { contentDescription = if (playing) tr("Stop") else tr("Play") },
            contentAlignment = Alignment.Center
        ) { Text(if (playing) "■" else "▶", color = if (playing) Color.White else c.orange, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold) }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(c.bg)
                .clickable(role = Role.Button, onClick = onDelete).semantics { contentDescription = tr("Delete") },
            contentAlignment = Alignment.Center
        ) { Text("✕", color = c.mu, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    }
}

/**
 * Home's row for after landing: the gear tile, and "Send to retrieve" for [landedId] (the newest flight)
 * when home shows its "Just landed" layout.
 */
@Composable
fun HomeGearRetrieveRow(landedId: String?, onGear: () -> Unit, onRetrieve: (String) -> Unit) {
    val c = LocalBento.current
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GearHomeTile(Modifier.weight(1f).height(96.dp), onGear)
        if (landedId != null) BTile(Modifier.weight(1f).height(96.dp), bg = c.orange, fg = Color.White, onClick = { onRetrieve(landedId) }) {
            Column {
                Kicker(tr("Just landed"), Color(0xFFFFE1CC))
                Text(tr("Send to retrieve"), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1, color = Color.White)
                Kicker(tr("Position for your driver"), Color(0xFFFFE1CC))
            }
        }
    }
}
