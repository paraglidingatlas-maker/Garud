package com.paraglidingatlas.garud.ui

import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.XctCheck
import com.paraglidingatlas.garud.data.XctLink
import com.paraglidingatlas.garud.data.XctPickup
import com.paraglidingatlas.garud.data.XctState
import com.paraglidingatlas.garud.data.XctStore
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.record.HeartRateMonitor
import com.paraglidingatlas.garud.record.StrapState
import com.paraglidingatlas.garud.record.XctLinkService
import com.paraglidingatlas.garud.record.XctPulse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Strategy step 1: work with XCTrack. One screen: pick up XCTrack's flights, and show Garud's pulse inside XCTrack.

/** What the pick-up part is doing. */
sealed class XctPhase {
    data object Idle : XctPhase()
    data class Reading(val done: Int, val total: Int) : XctPhase()
}

/** Bluetooth for the strap, and on Android 13+ the notification that lets the pilot stop it. */
private fun besidePermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Perms.strap() + android.Manifest.permission.POST_NOTIFICATIONS else Perms.strap()

internal fun xcAppVersion(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
} catch (e: Exception) { "" }

@Composable
fun XcTrackScreen(strap: StrapState, hr: Int?, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { XctStore.load(context) }
    val st by XctStore.state.collectAsStateWithLifecycle()
    val running by XctLinkService.running.collectAsStateWithLifecycle()
    var phase by remember { mutableStateOf<XctPhase>(XctPhase.Idle) }
    var last by remember { mutableStateOf<XctCheck?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableLongStateOf(XctPulse.sent.get()) }
    LaunchedEffect(st.pulseOut) { while (st.pulseOut) { sent = XctPulse.sent.get(); delay(1_000) } }

    fun look() {
        if (phase != XctPhase.Idle) return
        phase = XctPhase.Reading(0, 0)
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching { XctPickup.check(context, xcAppVersion(context)) { d, t -> phase = XctPhase.Reading(d, t) } }.getOrNull()
            }
            last = r
            phase = XctPhase.Idle
        }
    }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) { XctStore.link(context, uri); last = null; look() }
    }
    val askBeside = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (Perms.hasAll(context, Perms.strap())) { notice = null; XctLinkService.start(context) }
        else notice = tr("Garud needs Bluetooth permission to find a chest strap. Allow “Nearby devices” in the phone's app settings.")
    }

    XcTrackContent(
        st = st, phase = phase, last = last, running = running, strap = strap, hr = hr, sent = sent, notice = notice,
        onFolder = { runCatching { pickFolder.launch(null) } },
        onLook = { look() },
        onUnlink = { XctStore.unlink(context); last = null },
        onPulseOut = { on -> XctStore.update(context) { it.copy(pulseOut = on) } },
        onBeside = {
            if (running) XctLinkService.stop(context)
            else if (Perms.hasAll(context, Perms.strap())) { notice = null; XctLinkService.start(context) }
            else askBeside.launch(besidePermissions())
        },
        onOpen = onOpen, onBack = onBack
    )
}

/** The layout, apart from the phone's file picker and services, so it can be checked without a phone. */
@Composable
fun XcTrackContent(
    st: XctState, phase: XctPhase, last: XctCheck?, running: Boolean, strap: StrapState, hr: Int?, sent: Long, notice: String?,
    onFolder: () -> Unit, onLook: () -> Unit, onUnlink: () -> Unit, onPulseOut: (Boolean) -> Unit, onBeside: () -> Unit,
    onOpen: (String) -> Unit, onBack: () -> Unit
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Garud"), tr("Fly with XCTrack"), onBack)
        Body(tr("Keep XCTrack as your instrument. Garud brings its flight in after landing for the debrief, and can show your pulse inside XCTrack."), c.mu, 14.sp)

        // ---- 1. the flight ----
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(tr("1 · Bring in XCTrack's flights"))
                if (!st.linked) {
                    Body(tr("Choose XCTrack's Tracklogs folder once. In the phone's file picker, open the menu (☰), tap XCTrack, open Tracklogs and tap “Use this folder”."), c.tx, 14.sp)
                    Body(tr("After that Garud looks there each time it opens and brings in new flights by itself. XCTrack's files are only read, never changed."), c.mu, 13.sp)
                } else {
                    Body(tr("Linked folder: {0}", st.folderName.ifBlank { tr("chosen") }), c.tx, 15.sp)
                    val line = when {
                        phase is XctPhase.Reading && phase.total > 0 -> tr("Reading {0} of {1}…", minOf(phase.done + 1, phase.total), phase.total)
                        phase is XctPhase.Reading -> tr("Looking for new flights…")
                        !st.reachable -> tr("Garud can no longer read this folder. Choose it again.")
                        last != null && last.items.isEmpty() -> tr("Nothing new. {0} flight files are there.", last.found)
                        last != null -> tr("{0} brought in, {1} already in the logbook, {2} not readable.",
                            last.imported.size, last.items.count { it.outcome == com.paraglidingatlas.garud.data.ImportOutcome.DUPLICATE },
                            last.items.count { it.outcome == com.paraglidingatlas.garud.data.ImportOutcome.UNREADABLE })
                        st.checkedMs > 0L -> tr("Last looked {0}.", formatDate(st.checkedMs))
                        else -> tr("Not looked yet.")
                    }
                    Body(line, if (!st.reachable) c.orange else c.mu, 13.sp)
                    Body(tr("A flight XCTrack is still writing is left until two minutes after it ends."), c.mu, 12.sp)
                }
            }
        }
        if (!st.linked) WidePill(tr("Choose the Tracklogs folder"), onFolder, strong = true)
        else {
            val newest = last?.imported?.lastOrNull()?.id
            if (newest != null) WidePill(tr("Open the newest debrief"), { onOpen(newest) }, strong = true)
            WidePill(tr("Look now"), onLook, strong = newest == null && st.reachable)
            WidePill(tr("Choose another folder"), onFolder, strong = !st.reachable)
            WidePill(tr("Stop bringing flights in"), onUnlink)
        }

        Spacer(Modifier.height(4.dp))

        // ---- 2. the pulse ----
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Kicker(tr("2 · Your pulse inside XCTrack"))
                Toggle(tr("Send pulse to XCTrack"), tr("Once a second, on this phone only"), st.pulseOut, onPulseOut)
                Body(tr("Set up XCTrack once:"), c.tx, 14.sp)
                Body(tr("1. Preferences, Connections & Sensors, Add a sensor, UDP server. Leave the port at {0}.", st.port), c.mu, 13.sp)
                Body(tr("2. On a page, add the box “External data display”. Position of the value: 1. Text after the value: bpm."), c.mu, 13.sp)
                if (st.pulseOut) {
                    val now = when {
                        strap is StrapState.Connected && hr != null -> tr("Sending now: {0} bpm ({1} lines sent).", hr, sent)
                        strap is StrapState.Connected -> tr("Strap connected, waiting for the first beat.")
                        strap is StrapState.Searching -> tr("Looking for the chest strap…")
                        else -> tr("Nothing is sent until the chest strap is connected.")
                    }
                    Body(now, if (strap is StrapState.Connected) c.ok else c.mu, 13.sp)
                }
            }
        }

        // ---- 3. in the air ----
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(tr("3 · On launch"))
                Body(tr("Put the strap on, tap the button below, then fly with XCTrack. Garud stays in the background: no GPS, no sound, only the strap."), c.tx, 14.sp)
                Body(tr("Your pulse is kept and joined to the flight when Garud brings it in, so the debrief shows it. You get a notification when the flight is ready."), c.mu, 13.sp)
                if (running) Body(
                    when {
                        strap is StrapState.Connected && hr != null -> tr("Running. Pulse {0}.", hr)
                        strap is StrapState.Problem -> strap.message
                        else -> tr("Running. Looking for the chest strap…")
                    }, c.ok, 13.sp)
            }
        }
        WidePill(if (running) tr("Stop flying beside XCTrack") else tr("Start beside XCTrack"), onBeside, strong = !running)
        notice?.let { Body(it, c.orange, 14.sp) }
        Body(tr("Without a chest strap you only need part 1."), c.mu, 12.sp)
        Spacer(Modifier.height(16.dp))
    }
}
