package com.paraglidingatlas.garud.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.DemoMode
import com.paraglidingatlas.garud.data.Live
import com.paraglidingatlas.garud.data.PilotState
import com.paraglidingatlas.garud.data.Tour
import com.paraglidingatlas.garud.data.TourCodes
import com.paraglidingatlas.garud.data.TourOutcome
import com.paraglidingatlas.garud.data.TourRole
import com.paraglidingatlas.garud.data.TourSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Wave 3, T1 (beta): tour mode. Start a group as guide (a code to share, then the guide view), or join one
 * as pilot with the code. Leave or end it here. Every call to the service runs off the main thread.
 */
@Composable
fun TourScreen(onBack: () -> Unit, onGuide: () -> Unit, onReport: () -> Unit = {}) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Tour.ensureLoaded(context) } }
    val session by Tour.state.collectAsStateWithLifecycle()
    val demo by DemoMode.on.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }

    fun act(block: suspend () -> TourOutcome) {
        if (busy) return
        busy = true; notice = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { block() }
            busy = false
            notice = (r as? TourOutcome.Problem)?.text
        }
    }

    TourContent(
        session = session, configured = Live.configured, demo = demo, busy = busy, notice = notice,
        onBack = onBack, onGuide = onGuide, onReport = onReport,
        onStart = { name -> Live.api?.let { api -> act { Tour.startGroup(context, api, name).also { if (it == TourOutcome.Done) onGuideLater(scope, onGuide) } } } },
        onJoin = { code, name -> Live.api?.let { api -> act { Tour.joinGroup(context, api, code, name) } } },
        onShare = { shareCode(context, session.code, session.groupName) },
        onLeave = { confirm = true }
    )
    if (confirm) {
        val guide = session.role == TourRole.GUIDE
        BentoConfirm(
            title = if (guide) "End the group?" else "Leave the group?",
            text = if (guide) "The group is deleted on the service. Pilots drop out of it and you no longer see them."
                else "The guide no longer sees you or the flights you showed them, and live tracking is no longer forced on. Comments and sign-offs you already have stay on this phone.",
            confirm = if (guide) "End the group" else "Leave",
            dismiss = "Keep it",
            onConfirm = {
                confirm = false
                if (guide) act { Tour.endGroup(context, Live.api) }
                else act { Tour.leave(context, Live.api); TourOutcome.Done }
            },
            onDismiss = { confirm = false }
        )
    }
}

/** Opens the guide view once a new group is made (on the main thread). */
private fun onGuideLater(scope: kotlinx.coroutines.CoroutineScope, onGuide: () -> Unit) {
    scope.launch(Dispatchers.Main) { onGuide() }
}

private fun shareCode(context: Context, code: String, name: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, TourCodes.shareText(code, name))
    context.startActivity(Intent.createChooser(send, "Share the group code"))
}

/** The Tour screen's layout, apart from the service, so it can be checked without a phone. */
@Composable
fun TourContent(
    session: TourSession, configured: Boolean, demo: Boolean, busy: Boolean, notice: String?,
    onBack: () -> Unit, onGuide: () -> Unit,
    onStart: (String) -> Unit, onJoin: (String, String) -> Unit, onShare: () -> Unit, onLeave: () -> Unit,
    onReport: () -> Unit = {}
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader("Groups", "Tour", onBack)
        BetaLine()

        when {
            !configured -> {
                BTile(Modifier.fillMaxWidth(), pad = 18.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Kicker("Tour mode")
                        Big(Live.NOT_SET_UP_TEXT, 26.sp)
                        Body("Groups need the small online service that live tracking uses. It is switched on in a later build.", c.mu, 14.sp)
                    }
                }
                if (demo) {
                    WidePill("See the sample group", onGuide, strong = true)
                    Body("Four invented pilots over the Kerio Valley, moving on the map, so you can see what a guide sees.", c.mu, 13.sp)
                }
            }
            session.role == TourRole.GUIDE && session.inGroup -> GuidePart(session, onGuide, onShare, onLeave)
            session.role == TourRole.PILOT && session.inGroup -> PilotPart(session, onLeave)
            else -> StartOrJoin(session, busy, onStart, onJoin)
        }
        // Wave 8, 8.2: the end-of-tour report, from the flights on this phone; it needs no signal and no service.
        WidePill("My tour report", onReport)
        Body("Your flights in a tour group, your progress and your best flight, with a few words for your guide.", c.mu, 13.sp)
        CancelAlertPart() // Wave 3, review fix 1: "I'm OK: cancel the alert" while an SOS or crash alert is open
        notice?.let { Body(it, c.orange, 14.sp, FontWeight.Bold) }
        if (busy) Body("Talking to the service…", c.mu, 14.sp)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun BetaLine() {
    val c = LocalBento.current
    Text(Live.BETA_TEXT, color = c.orange, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
        modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).background(c.orange.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 5.dp))
}

@Composable
private fun GuidePart(session: TourSession, onGuide: () -> Unit, onShare: () -> Unit, onEnd: () -> Unit) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Kicker("You are the guide of", Color(0xFF9BA3AF))
            Text(session.groupName.ifBlank { "Your group" }, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                fontFamily = InterTight, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Kicker("Join code", Color(0xFF9BA3AF))
            Big(session.code.chunked(3).joinToString(" "), 54.sp, c.lime)
        }
    }
    WidePill("Share the code", onShare)
    WidePill("Open the guide view", onGuide, strong = true)
    Body("Pilots type the code under Tour, Join a group. You see them on the map once they fly with signal.", c.mu, 13.sp)
    Body("Open a pilot in the guide view for their readiness, the flights they show you, comments and sign-offs.", c.mu, 13.sp)
    WidePill("End the group", onEnd)
}

@Composable
private fun PilotPart(session: TourSession, onLeave: () -> Unit) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Kicker("You are in", Color(0xFF9BA3AF))
            Big(session.groupName.ifBlank { "A tour group" }, 30.sp, Color.White)
            Kicker("as ${session.pilotName} · code ${session.code.chunked(3).joinToString(" ")}", Color(0xFF9BA3AF))
        }
    }
    BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Kicker("While you are in this group", c.softTx)
            Body("Live tracking is on for every flight, so the guide sees where you are. Leave the group to stop it.", c.tx, 15.sp)
            Body("After landing, tap Landed OK or Need pickup on the flight's debrief. SOS also tells the guide.", c.tx, 15.sp)
        }
    }
    val st = when {
        session.pending != null -> "Waiting for signal to send: ${stateWord(session.pending)}"
        session.sent != null -> "Guide sees: ${stateWord(session.sent)}"
        else -> null
    }
    st?.let { Body(it, if (session.pending != null) c.orange else c.ok, 14.sp, FontWeight.Bold) }
    SchoolPilotPart(session) // Wave 8, 8.3: what the guide sees of the pilot's flights and readiness
    WidePill("Leave the group", onLeave)
}

@Composable
private fun StartOrJoin(session: TourSession, busy: Boolean, onStart: (String) -> Unit, onJoin: (String, String) -> Unit) {
    val c = LocalBento.current
    var groupName by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf(session.pilotName.ifBlank { com.paraglidingatlas.garud.data.Settings.state.value.pilotName }) }

    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Kicker("Guide")
            Text("Start a tour group", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Body("You get a code to give your pilots. You then see each of them on a map, with who needs picking up first.", c.mu, 14.sp)
            BentoField("Group name", groupName, { groupName = it.take(60) }, "Kerio Valley, Jan 2027", onTile = true)
            WidePill(if (busy) "Starting…" else "Start a group", { if (!busy) onStart(groupName) }, strong = true)
        }
    }
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Kicker("Pilot")
            Text("Join a group", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            BentoField("Code from your guide", code, { code = it.take(9).uppercase() }, "K7P 2QX", onTile = true)
            // Wave 3: the name is kept as Prefs.pilotName (shared with live tracking).
            BentoField("Your name", name, { name = it.take(40) }, "As the guide knows you", onTile = true)
            WidePill(if (busy) "Joining…" else "Join", { if (!busy) onJoin(code, name) }, strong = true)
            Body("While you are in a group, live tracking is on for every flight. You can leave at any time.", c.mu, 13.sp)
        }
    }
}

fun stateWord(s: PilotState): String = when (s) {
    PilotState.GROUND -> "On the ground"
    PilotState.FLYING -> "Flying"
    PilotState.LANDED_OK -> "Landed OK"
    PilotState.NEED_PICKUP -> "Need pickup"
    PilotState.PICKED_UP -> "Picked up"
    PilotState.SOS -> "SOS"
    PilotState.CRASH -> "Crash"
}

/** Wave 3, T1: the Tour tile on home. Shows the group when there is one. */
@Composable
fun TourTileContent(big: Boolean) {
    val c = LocalBento.current
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Tour.ensureLoaded(context) } }
    val s by Tour.state.collectAsStateWithLifecycle()
    val (line, col) = when {
        s.role == TourRole.GUIDE && s.inGroup -> "Guide · ${s.code}" to c.ok
        s.role == TourRole.PILOT && s.inGroup -> (s.groupName.ifBlank { s.code }) to c.ok
        else -> "Start or join" to c.mu
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = if (big) Arrangement.SpaceBetween else Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(col))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Kicker("Tour (beta)")
                Text(line, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (big) Body("A guide sees every pilot in the group on one map.", c.mu, 13.sp)
    }
}
