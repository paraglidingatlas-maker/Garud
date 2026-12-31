package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.game.DiscoveryState
import com.paraglidingatlas.garud.game.DiscoveryStore
import com.paraglidingatlas.garud.game.FeatureGroup
import com.paraglidingatlas.garud.game.FeatureId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.paraglidingatlas.garud.l10n.tr

// G1, builder B: "Everything Garud can do" (05, section 2.4). It makes "never locked" true: every feature, its state
// (on, off, new, used) and a link to it. In demo mode everything is shown and nothing is marked new.

/** The state of a feature in the list: "New", "On" or "Off" for a switch, "Used", or nothing. */
fun featureState(f: FeatureId, prefs: Prefs, s: DiscoveryState): String? {
    if (!prefs.demo && prefs.introduceFeatures && s.isNew(f)) return tr("New")
    val on: Boolean? = when (f) {
        FeatureId.CRASH_DETECTION -> prefs.crashOn
        FeatureId.AIRSPACE_TERRAIN -> prefs.airspaceWarn || prefs.terrainWarn
        FeatureId.LIVE_TRACKING -> prefs.liveOn || prefs.puretrackOn
        FeatureId.VOICE -> prefs.voice
        FeatureId.REMINDERS -> prefs.drinkOn || prefs.fatigueOn
        FeatureId.LOW_POWER -> prefs.lowPower
        FeatureId.THERMAL_ASSISTANT -> prefs.thermalAssist != "off"
        FeatureId.GLOVE_SUNLIGHT -> prefs.gloveMode || prefs.contrastInFlight
        else -> null
    }
    if (on != null) return if (on) "On" else tr("Off")
    return if (f in s.opened) tr("Used") else null
}

/** Game features that stay listed with "Show trophies" off: plain records the Progress hub keeps (G1 review). */
val LISTED_WITHOUT_TROPHIES = setOf(FeatureId.GOOD_CALLS, FeatureId.GROUND_LOG)

/** The features listed in [g]: game features only with "Show trophies" on, apart from [LISTED_WITHOUT_TROPHIES]. */
fun featuresIn(g: FeatureGroup, prefs: Prefs): List<FeatureId> =
    FeatureId.entries.filter { it.group == g && (prefs.showTrophies || !it.game || it in LISTED_WITHOUT_TROPHIES) }

@Composable
fun FeaturesScreen(onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val state by DiscoveryStore.state.collectAsStateWithLifecycle()
    var newest by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(prefs.demo) {
        withContext(Dispatchers.IO) {
            runCatching { DiscoveryStore.load(context) }
            // The flight the debrief-based rows open: the newest real flight (samples too in demo mode).
            newest = runCatching { LogbookIndex.load(context).filter { prefs.demo || !it.sample }.maxByOrNull { it.startMs }?.id }.getOrNull()
        }
    }
    FeaturesContent(prefs, state ?: DiscoveryState(), newest, onBack, onScreen)
}

/** The layout, apart from loading, so it can be checked without a phone. */
@Composable
fun FeaturesContent(
    prefs: Prefs, state: DiscoveryState, newest: String?, onBack: () -> Unit, onScreen: (Screen) -> Unit,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState()
) {
    val c = LocalBento.current
    BackHandler(onBack = onBack)
    var simulated by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Features"), tr("Everything Garud can do"), onBack)
        Body(
            if (prefs.demo) tr("Demo mode: everything is shown and nothing is marked new. Sample flights never count.")
            else tr("Nothing is locked. Garud introduces features as you use it, one a day at most; all of them are here from day one."),
            c.mu, 13.sp
        )
        for (g in FeatureGroup.entries) {
            Spacer(Modifier.height(4.dp))
            Text(g.label, color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            BTile(Modifier.fillMaxWidth(), pad = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (g == FeatureGroup.AIR) {
                        Pill(tr("Try it in a simulated flight"), { simulated = !simulated },
                            Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                        if (simulated) {
                            Body(
                                if (prefs.demo) tr("Go back to home and press Start simulated flight. It plays a flight with invented data, so you can see every page in the air.")
                                else tr("Turn on demo mode in Settings, then press Start simulated flight on home. It plays a flight with invented data; sample flights never count."),
                                c.mu, 13.sp
                            )
                            if (!prefs.demo) Pill(tr("Settings"), { onScreen(Screen.Settings) }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                        }
                    }
                    featuresIn(g, prefs).forEach { f ->
                        val link = f.link?.let { l -> if (l.contains("{flight}")) newest?.let { l.replace("{flight}", it) } ?: "logbook" else l }
                        FeatureRow(f.title, f.line, featureState(f, prefs, state), link?.let { { onScreen(screenFor(it)) } })
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun FeatureRow(title: String, line: String, state: String?, onOpen: (() -> Unit)?) {
    val c = LocalBento.current
    Row(
        Modifier.fillMaxWidth().then(if (onOpen != null) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
            Body(line, c.mu, 13.sp)
        }
        if (state != null) {
            Spacer(Modifier.width(8.dp))
            StateChip(state)
        }
        if (onOpen != null) {
            Spacer(Modifier.width(6.dp))
            Text("›", color = c.mu, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
        }
    }
}

/** Green for "New" (never red): green text on a green tint, as NewMark, readable in both themes; plain for the rest. */
@Composable
private fun StateChip(text: String) {
    val c = LocalBento.current
    val new = text == tr("New")
    Text(text, color = if (new) c.ok else c.mu, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (new) c.ok.copy(alpha = 0.15f) else c.bg)
            .padding(horizontal = 7.dp, vertical = 2.dp))
}

/** Progress hub: the row that opens "Everything Garud can do". */
@Composable
fun FeaturesHubRow(onScreen: (Screen) -> Unit) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), onClick = { onScreen(Screen.Features) }, pad = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Everything Garud can do"), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                Body(tr("Every feature, what it does and where to find it."), c.mu, 13.sp)
            }
            Text("›", color = c.mu, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
        }
    }
}
