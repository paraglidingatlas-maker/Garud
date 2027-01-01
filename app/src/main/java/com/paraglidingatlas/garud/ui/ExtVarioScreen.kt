package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.AltSetup
import com.paraglidingatlas.garud.data.Altimeter
import com.paraglidingatlas.garud.data.CheckRow
import com.paraglidingatlas.garud.data.Preflight
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.record.ExtVario
import com.paraglidingatlas.garud.record.FoundVario
import com.paraglidingatlas.garud.record.VarioLinkState
import com.paraglidingatlas.garud.record.VarioLive
import kotlinx.coroutines.delay
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

// Wave 6, 6.1: the Bluetooth vario screen, the settings sections and the pre-flight rows of Agent A.

/** Pair a Bluetooth vario: state, live climb and pressure, found devices, one tap to connect, Forget. */
@Composable
fun ExtVarioScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val state by ExtVario.state.collectAsStateWithLifecycle()
    val found by ExtVario.found.collectAsStateWithLifecycle()
    val live by ExtVario.live.collectAsStateWithLifecycle()
    var notice by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val ask = rememberPermissionAsk(Perms.strap()) { ok ->
        if (ok) { notice = null; pending?.invoke() }
        else notice = tr("Garud needs Bluetooth permission to find a vario. Allow “Nearby devices” in the phone's app settings.")
        pending = null
    }
    fun withPermission(action: () -> Unit) {
        if (ask.granted) action() else { pending = action; ask.ask() }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); com.paraglidingatlas.garud.record.TrafficFeed.tick(now); delay(500) } }
    val traffic by com.paraglidingatlas.garud.record.TrafficFeed.now.collectAsStateWithLifecycle()

    ExtVarioContent(
        traffic = if (prefs.traffic) traffic else com.paraglidingatlas.garud.data.TrafficNow(),
        prefs = prefs, state = state, found = found, live = live, fresh = live.atMs != 0L && now - live.atMs < ExtVario.FRESH_MS,
        notice = notice, onBack = onBack,
        onSearch = { withPermission { ExtVario.search(context) } },
        onStopSearch = { ExtVario.stopSearch() },
        onConnect = { v ->
            withPermission {
                Settings.update(context) { it.copy(extVarioAddress = v.address, extVarioName = v.name, extVarioClassic = v.classic) }
                ExtVario.connect(context, v)
            }
        },
        onDisconnect = { ExtVario.stop() },
        onForget = {
            ExtVario.stop()
            Settings.update(context) { it.copy(extVarioAddress = "", extVarioName = "", extVarioClassic = false) }
        }
    )
}

/** The layout, apart from Bluetooth, so it can be checked without a phone. */
@Composable
fun ExtVarioContent(
    prefs: Prefs,
    state: VarioLinkState,
    found: List<FoundVario>,
    live: VarioLive,
    fresh: Boolean,
    notice: String? = null,
    traffic: com.paraglidingatlas.garud.data.TrafficNow = com.paraglidingatlas.garud.data.TrafficNow(),
    onBack: () -> Unit = {},
    onSearch: () -> Unit = {},
    onStopSearch: () -> Unit = {},
    onConnect: (FoundVario) -> Unit = {},
    onDisconnect: () -> Unit = {},
    onForget: () -> Unit = {}
) {
    val c = LocalBento.current
    val u = Units(prefs)
    val grey = Color(0xFF9BA3AF)
    val remembered = prefs.extVarioAddress.isNotBlank()
    val savedName = prefs.extVarioName.ifBlank { tr("Vario") }
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("In flight"), tr("Bluetooth vario"), onBack)
        Spacer(Modifier.height(2.dp))

        val (title, sub, dot) = when (state) {
            is VarioLinkState.Connected ->
                Triple(state.name, if (fresh) tr("Connected · climb and pressure from the vario") else if (traffic.linked) tr("Connected · traffic only, climb from the phone") else tr("Connected, waiting for data"), if (fresh || traffic.linked) c.ok else c.warn)
            is VarioLinkState.Connecting -> Triple(state.name, tr("Connecting"), c.warn)
            is VarioLinkState.Searching -> Triple(tr("Looking for varios"), tr("Turn the vario on, in Bluetooth mode"), c.warn)
            is VarioLinkState.Problem -> Triple(tr("Not connected"), state.message, c.warn)
            VarioLinkState.Off -> Triple(tr("Not connected"), if (remembered) tr("Phone barometer · {0} saved", savedName) else tr("Phone barometer in use"), c.mu)
        }
        BTile(Modifier.fillMaxWidth().height(210.dp), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                    Spacer(Modifier.width(8.dp))
                    Kicker(sub, grey)
                }
                Spacer(Modifier.height(6.dp))
                Big(title, 30.sp, Color.White)
                Spacer(Modifier.weight(1f))
                if (state is VarioLinkState.Connected && fresh) {
                    Row(verticalAlignment = Alignment.Top) { // review fix (screenshots): the two labels on one line
                        Column(Modifier.weight(1f)) {
                            Kicker(tr("Climb"), grey)
                            ValueUnit(live.varioMs?.let { u.climb(it.toFloat()) } ?: "—", u.climb, 44.sp,
                                if ((live.varioMs ?: 0.0) >= 0.3) c.ok else Color.White, grey)
                        }
                        Column(Modifier.weight(1f)) {
                            val hpa = live.pressureHpa
                            Kicker(if (hpa != null) tr("Pressure") else tr("Pressure altitude"), grey)
                            if (hpa != null) ValueUnit(String.format(Locale.US, "%.1f", hpa), "hPa", 30.sp, Color.White, grey)
                            else ValueUnit(live.stdAltM?.let { u.alt(it) } ?: "—", u.alt, 30.sp, Color.White, grey)
                            live.batteryPct?.let { Kicker(tr("Vario battery {0}%", it), grey) } // review fix: with the vario's readings, not under Climb
                        }
                    }
                }
            }
        }

        // Step 15: a FLARM or FANET device also reports the aircraft it hears.
        if (traffic.linked) {
            val st = traffic.status
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Kicker(tr("Traffic from this device"))
                    Body(tr("Aircraft heard now: {0}", traffic.items.size), c.tx, 15.sp, FontWeight.Bold)
                    if (st != null) Body(when {
                        st.gps == 0 -> tr("The device has no GPS fix yet, so it is not transmitting your position")
                        st.tx -> tr("The device is transmitting your position")
                        else -> tr("The device is not transmitting")
                    }, if (st.tx && st.gps > 0) c.tx else c.orange, 13.sp, FontWeight.SemiBold)
                    Body(tr("Shown on the map and in the \u201cNearest aircraft\u201d box. The device does the radio work, not the phone."), c.mu, 12.sp)
                }
            }
        }

        if (prefs.demo) Body(tr("Demo mode is on: a simulated flight uses its own invented climb, not the vario."), c.sky, 13.sp, FontWeight.SemiBold)

        when (state) {
            is VarioLinkState.Connected, is VarioLinkState.Connecting -> WidePill(tr("Disconnect"), onDisconnect)
            is VarioLinkState.Searching -> WidePill(tr("Stop searching"), onStopSearch)
            else -> {
                if (remembered) WidePill(tr("Connect to {0}", savedName),
                    { onConnect(FoundVario(savedName, prefs.extVarioAddress, prefs.extVarioClassic, true)) }, strong = true)
                WidePill(tr("Search for varios"), onSearch, strong = !remembered)
            }
        }
        if (remembered) WidePill(tr("Forget {0}", savedName), onForget)
        notice?.let { Body(it, c.orange, 14.sp, FontWeight.Bold) }

        if (found.isNotEmpty()) {
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Kicker(tr("Found"))
                    for (v in found) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(v.name, color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                                Kicker((if (v.classic) tr("Paired · classic Bluetooth") else tr("Bluetooth LE")) + if (v.likely) tr(" · vario") else "")
                            }
                            Spacer(Modifier.width(8.dp))
                            Pill(tr("Connect"), { onConnect(v) }, strong = v.likely)
                        }
                    }
                    Body(tr("A vario on classic Bluetooth shows here once paired in the phone's Bluetooth settings."), c.mu, 12.sp)
                }
            }
        }

        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(tr("What it does"))
                Body(tr("While the vario is connected, Garud takes its pressure and climb instead of the phone's barometer."), c.tx, 14.sp)
                Body(tr("If it goes quiet for 3 s the phone takes over, and the flight screen says so."), c.tx, 14.sp)
                Body(tr("Works with XC Tracer, BlueFly, Skytraxx, Flytec, Openvario and others that send LK8EX1, LXWP0, PRS, XCTRC, POV or PTAS1."), c.mu, 13.sp)
                Body(tr("A device with FLARM or FANET (Skytraxx, XC Tracer Maxx, SoftRF and others) also reports the aircraft it hears: Garud puts them on the map."), c.mu, 13.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** A settings section in the style of the others (an own copy: the settings screen's is private to it). */
@Composable
internal fun AgentASection(title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalBento.current
    Spacer(Modifier.height(4.dp))
    Text(title, color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content
    )
}

/** Wave 6, 6.1 and 6.4: the "Bluetooth vario" and "Altimeter" sections, one call from the settings screen. */
@Composable
fun VarioAltimeterSections(prefs: Prefs, onExtVario: () -> Unit, onAltimeter: () -> Unit) {
    val c = LocalBento.current
    val state by ExtVario.state.collectAsStateWithLifecycle()
    val saved = prefs.extVarioAddress.isNotBlank()
    AgentASection(tr("Bluetooth vario")) {
        val line = when (val s = state) {
            is VarioLinkState.Connected -> tr("{0} connected", s.name)
            is VarioLinkState.Connecting -> tr("Connecting to {0}", s.name)
            is VarioLinkState.Searching -> tr("Searching")
            is VarioLinkState.Problem -> s.message
            VarioLinkState.Off -> if (saved) tr("{0} saved, not connected", prefs.extVarioName.ifBlank { tr("Vario") }) else tr("None: phone barometer")
        }
        Body(line, c.tx, 15.sp, FontWeight.Bold)
        Body(tr("Use a vario's pressure and climb instead of the phone's barometer."), c.mu, 12.sp)
        Pill(if (saved) tr("Vario") else tr("Connect a vario"), onExtVario, Modifier.fillMaxWidth())
    }
    AgentASection(tr("Altimeter")) {
        Body(Altimeter.describe(AltSetup.of(prefs), prefs.qnhAtMs, System.currentTimeMillis(), prefs.takeoffName, hasBarometer = true),
            c.tx, 15.sp, FontWeight.Bold)
        Body(tr("The height the flight screen shows. The IGC file keeps the standard setting."), c.mu, 12.sp)
        Pill(tr("Altimeter setting"), onAltimeter, Modifier.fillMaxWidth())
    }
}

/**
 * Wave 6, 6.1 and 6.4: the pre-flight check's "Vario" and "Altimeter" rows. Opening the check also connects the
 * remembered vario, so its row can go green before take-off.
 */
@Composable
fun varioAltimeterRows(hasBarometer: Boolean): List<CheckRow> {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val state by ExtVario.state.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Review fix: the link the check opens by itself is let go when it closes without a recording.
    DisposableEffect(Unit) {
        val opened = !Settings.state.value.demo
        if (opened) ExtVario.checkOpened(context)
        onDispose { if (opened) ExtVario.checkClosed() }
    }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(1000) }
    }
    val connected = (state as? VarioLinkState.Connected)?.name
    val fresh = connected != null && ExtVario.fresh(now)
    val saved = if (prefs.extVarioAddress.isNotBlank()) prefs.extVarioName.ifBlank { tr("Vario") } else ""
    return listOf(
        Preflight.vario(saved, connected, fresh),
        Preflight.altimeter(AltSetup.of(prefs), prefs.qnhAtMs, now, prefs.takeoffName, hasBarometer || fresh)
    )
}
