package com.paraglidingatlas.garud.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.paraglidingatlas.garud.data.HealthLink
import com.paraglidingatlas.garud.data.HealthNight
import com.paraglidingatlas.garud.data.HealthNights
import com.paraglidingatlas.garud.data.Settings
import kotlinx.coroutines.launch
import com.paraglidingatlas.garud.l10n.tr

/** Wave 6, 6.7: what Health Connect is doing for Garud, as plain values so the layout can be checked without a phone. */
data class HealthLinkFacts(
    val availability: HealthLink.Availability = HealthLink.Availability.NOT_SUPPORTED,
    val linked: Boolean = false,
    val night: HealthNight? = null,
    val checked: Boolean = false
)

/** What is read and why, on the screen and in Health Connect's rationale page. */
val HEALTH_WHAT: String get() = tr("Garud reads three things from Health Connect, never writes anything, and keeps them on this phone: your sleep sessions (how long you slept last night), your overnight heart rate variability (RMSSD) and your resting pulse. They go into the readiness check before you fly, compared only with your own usual values from the same watch or ring. Nothing is sent anywhere.")

/** Wave 6, 6.7: readiness from a watch or ring through Health Connect. */
@Composable
fun HealthLinkScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val night by HealthLink.night.collectAsStateWithLifecycle()
    val linked by HealthLink.linked.collectAsStateWithLifecycle()
    var availability by remember { mutableStateOf(HealthLink.Availability.NOT_SUPPORTED) }
    var checked by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var round by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.isEmpty()) notice = tr("Nothing was allowed. Garud reads nothing from Health Connect.")
        HealthLink.forget()
        round++
    }
    // Read again each time the screen comes back (the pilot may have changed access in Health Connect).
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(round) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            availability = HealthLink.availability(context)
            HealthLink.refresh(context, force = true)
            checked = true
        }
    }
    fun open(i: Intent, fallback: Intent? = null) {
        try {
            context.startActivity(i)
        } catch (_: ActivityNotFoundException) {
            try {
                if (fallback != null) context.startActivity(fallback) else notice = tr("Could not open it on this phone.")
            } catch (_: Exception) {
                notice = tr("Could not open it on this phone.")
            }
        }
    }
    HealthLinkContent(
        HealthLinkFacts(availability, linked, night, checked), notice, onBack,
        onLink = { notice = null; try { launcher.launch(HealthLink.PERMISSIONS) } catch (_: Exception) { notice = tr("Health Connect would not open.") } },
        onInstall = { open(HealthLink.installIntent(), HealthLink.installWebIntent()) },
        onSettings = { HealthLink.forget(); open(HealthLink.settingsIntent()) },
        onRefresh = { scope.launch { HealthLink.refresh(context, force = true) } }
    )
}

@Composable
fun HealthLinkContent(
    f: HealthLinkFacts, notice: String? = null, onBack: () -> Unit = {},
    onLink: () -> Unit = {}, onInstall: () -> Unit = {}, onSettings: () -> Unit = {}, onRefresh: () -> Unit = {}
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Readiness"), tr("Watch or ring"), onBack)
        val night = f.night
        val (dot, state, line) = when {
            !f.checked -> Triple(c.mu, tr("Checking"), tr("Looking for Health Connect"))
            f.availability == HealthLink.Availability.NOT_SUPPORTED -> Triple(c.warn, tr("Not on this phone"), tr("Health Connect needs Android 9 or later."))
            f.availability == HealthLink.Availability.NEEDS_INSTALL -> Triple(c.warn, tr("Health Connect needed"), tr("Install or update Health Connect, then link it here."))
            !f.linked -> Triple(c.warn, tr("Not linked"), tr("Link it to use last night's sleep, variability and resting pulse."))
            night == null -> Triple(c.ok, tr("Linked"), tr("Nothing from last night yet. Wear the watch or ring to bed and let its app sync."))
            else -> Triple(c.ok, tr("Linked"), tr("Last night from {0}", night.appName))
        }
        BTile(Modifier.fillMaxWidth(), pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(dot))
                    Spacer(Modifier.width(10.dp))
                    Big(state, 26.sp)
                }
                Body(line, c.mu, 14.sp)
                if (night != null) NightLines(night)
            }
        }
        notice?.let { Body(it, c.orange, 14.sp, FontWeight.Bold) }
        when {
            !f.checked || f.availability == HealthLink.Availability.NOT_SUPPORTED -> {}
            f.availability == HealthLink.Availability.NEEDS_INSTALL -> WidePill(tr("Get Health Connect"), onInstall, strong = true)
            !f.linked -> WidePill(tr("Link Health Connect"), onLink, strong = true)
            else -> {
                WidePill(tr("Read again"), onRefresh)
                WidePill(tr("Change or unlink in Health Connect"), onSettings)
            }
        }
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(tr("What is read and why"))
                Body(HEALTH_WHAT, c.tx, 14.sp)
                Body(tr("Samsung Health, Garmin Connect, Oura, Fitbit and other apps write to Health Connect: turn sharing on in ") +
                    tr("that app too. Your strap and your watch keep separate usual values, since they measure differently."), c.mu, 13.sp)
                Body(tr("Readiness is beta: a guide, you decide."), c.mu, 13.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun NightLines(n: HealthNight) {
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Column { Kicker(tr("Sleep")); Big(n.asleepMin?.let { HealthNights.hm(it) } ?: "—", 28.sp) }
        Column { Kicker(tr("Variability")); Big(n.rmssdMs?.let { "$it ms" } ?: "—", 28.sp) }
        Column { Kicker(tr("Resting")); Big(n.restingHr?.let { "$it bpm" } ?: "—", 28.sp) }
    }
    // Review fix (screenshots): the app is named once, in the line above ("Last night from ...").
}

/** Settings: "Watch or ring". */
@Composable
fun HealthLinkSection(onHealthLink: () -> Unit) {
    val c = LocalBento.current
    val linked by HealthLink.linked.collectAsStateWithLifecycle()
    val night by HealthLink.night.collectAsStateWithLifecycle()
    SectionC(tr("Watch or ring")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (linked) c.ok else c.mu))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("Health Connect"), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                val n = night
                Kicker(when { linked && n != null -> tr("Linked: last night from {0}", n.appName); linked -> tr("Linked"); else -> tr("Not linked") })
            }
        }
        Body(tr("Sleep, overnight variability and resting pulse from your watch or ring, for the readiness check."), c.mu, 12.sp)
        OutlinePill(if (linked) tr("Watch or ring") else tr("Link a watch or ring"), onHealthLink, strong = !linked)
    }
}

// ---------- readiness and home ----------

/** Last night from Health Connect, read once when shown (off the main thread); null when not linked or nothing. */
@Composable
fun rememberHealthNight(): HealthNight? {
    val context = LocalContext.current
    val night by HealthLink.night.collectAsStateWithLifecycle()
    if (!LocalInspectionMode.current) LaunchedEffect(Unit) { HealthLink.refresh(context) }
    return night
}

/** The home SLEEP tile's value with demo off: last night's sleep from Health Connect, or a dash. */
@Composable
fun HealthSleepTileValue() {
    val n = rememberHealthNight()
    val min = n?.asleepMin
    Big(min?.let { HealthNights.hm(it) } ?: "—", 30.sp)
    Kicker(if (n != null && min != null) n.appName else tr("Link a watch in settings"))
}

/** Readiness step 1: "Use 7:20 from Samsung Health", when last night's sleep is there. */
@Composable
fun HealthSleepOffer(onUse: (hours: Double, app: String) -> Unit) {
    val n = rememberHealthNight() ?: return
    val min = n.asleepMin ?: return
    WidePill(tr("Use {0} from {1}", HealthNights.hm(min), n.appName), { onUse(min / 60.0, n.appName) }, strong = true)
}

/** Readiness step 3: "Use last night from Oura: 52 ms, 54 bpm", when there are overnight values. */
@Composable
fun HealthBodyOffer(onUse: (HealthNight) -> Unit) {
    val n = rememberHealthNight() ?: return
    if (!n.hasBody) return
    val vals = listOfNotNull(n.rmssdMs?.let { "$it ms" }, n.restingHr?.let { "$it bpm" }).joinToString(", ")
    WidePill(tr("Use last night from {0}: {1}", n.appName, vals), { onUse(n) }, strong = true)
}

/**
 * Wave 6, 6.7: the page Health Connect opens from its permission screen ("why does Garud want this?"), and the phone's
 * own permission pages from Android 14. Shows what is read and why.
 */
class HealthRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Settings.load(this)
        setContent {
            val prefs by Settings.state.collectAsStateWithLifecycle()
            val colors = bentoColors(prefs.dark)
            CompositionLocalProvider(LocalBento provides colors, LocalContentColor provides colors.tx) {
                Column(
                    Modifier.fillMaxSize().background(colors.bg).systemBarsPadding().verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ScreenHeader(tr("Garud"), tr("Health data"), { finish() })
                    BTile(Modifier.fillMaxWidth(), pad = 18.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Kicker(tr("What is read and why"))
                            Body(HEALTH_WHAT, colors.tx, 15.sp)
                            Body(tr("You can remove Garud's access at any time in Health Connect."), colors.mu, 13.sp)
                        }
                    }
                    WidePill(tr("Close"), { finish() }, strong = true)
                }
            }
        }
    }
}
