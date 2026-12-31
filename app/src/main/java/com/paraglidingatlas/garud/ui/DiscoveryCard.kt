package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.game.Discovery
import com.paraglidingatlas.garud.game.DiscoveryPick
import com.paraglidingatlas.garud.game.DiscoveryState
import com.paraglidingatlas.garud.game.DiscoveryStore
import com.paraglidingatlas.garud.game.FeatureId
import com.paraglidingatlas.garud.game.GameSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.paraglidingatlas.garud.l10n.tr

// G1, builder B: the "New for you" card under the home grid and the green "New" marks (05, section 2.4). On the
// ground only: never in "At launch", never in demo mode, never while recording or armed. Discovery follows
// "Introduce features as I go", not "Show trophies" (only the game's own features are left out when trophies are off).

/** Home, under the grid: at most one introduction a day. Never in "At launch", never in demo mode, never while recording. */
@Composable
fun DiscoveryCard(moment: Moment, demo: Boolean, onScreen: (Screen) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val report by GameSync.report.collectAsStateWithLifecycle()
    val today = DiscoveryStore.today()
    val off = moment == Moment.LAUNCH || demo || prefs.demo || !prefs.introduceFeatures || GameSync.inAir()
    var pick by remember { mutableStateOf<DiscoveryPick?>(null) }
    LaunchedEffect(off, report, prefs.introduceFeatures, prefs.showTrophies, prefs.pilotLevel, today) {
        pick = if (off) null else withContext(Dispatchers.IO) { runCatching { DiscoveryStore.pickToday(context, report, prefs, today) }.getOrNull() }
    }
    val p = pick ?: return
    if (off) return
    val f = p.intro.feature
    fun act(change: (DiscoveryState) -> DiscoveryState) {
        pick = null
        scope.launch(Dispatchers.IO) { runCatching { DiscoveryStore.update(context, change) } }
    }
    DiscoveryCardContent(
        p.title, p.line,
        onShow = {
            act { Discovery.opened(it, f, today) }
            onScreen(screenFor(p.screen))
        },
        onLater = { act { Discovery.later(it, f, today) } },
        onNoThanks = { act { Discovery.dismissed(it, f, today) } }
    )
}

/** A route key from the rules file or the feature list as a screen; the logbook when it does not read. */
internal fun screenFor(key: String): Screen = Screen.parse(key) ?: Screen.Logbook

/**
 * The card's layout, so it can be checked without a phone. On the soft colour of the findings tile. "Later" keeps it
 * in the queue for another day; "No thanks" means it never comes back.
 */
@Composable
fun DiscoveryCardContent(title: String, line: String, onShow: () -> Unit, onLater: () -> Unit, onNoThanks: () -> Unit) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.softTx, pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kicker(tr("New for you"), c.softTx)
            Text(title, color = c.tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Body(line, c.tx, 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(tr("Show me"), onShow, Modifier.weight(1f), strong = true)
                Pill(tr("Later"), onLater, Modifier.weight(1f).border(1.dp, c.ln, RoundedCornerShape(18.dp)))
            }
            Text(tr("No thanks"), color = c.softTx, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
                modifier = Modifier.clickable(role = Role.Button, onClick = onNoThanks).padding(vertical = 4.dp))
        }
    }
}

/** Home: the "New" mark for a tile ([BentoGrid]'s badge), or null. Never at launch, in demo mode or in the air. */
@Composable
fun rememberDiscoveryBadges(moment: Moment, demo: Boolean): (TileId) -> String? {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val state by DiscoveryStore.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { DiscoveryStore.load(context) } } }
    val s = state
    if (moment == Moment.LAUNCH || demo || s == null || GameSync.inAir()) return { null }
    val introduce = prefs.introduceFeatures
    val trophies = prefs.showTrophies
    val demoOn = prefs.demo
    return { id -> Discovery.badge(s, id.name, demoOn, introduce, trophies) }
}

/** The feature a screen belongs to, so opening it anywhere clears its "New" mark and lists it as used. */
internal fun featureOf(screen: Screen): FeatureId? = when (screen) {
    is Screen.Finding -> FeatureId.FINDINGS
    is Screen.Replay, is Screen.ShareCard -> FeatureId.REPLAY_SHARE
    is Screen.Thermal -> FeatureId.THERMALS
    is Screen.Moment -> FeatureId.STRESS_MAP
    Screen.Stats -> FeatureId.MONTHLY_STATS
    Screen.Task -> FeatureId.TASKS
    Screen.FlightPages -> FeatureId.FLIGHT_PAGES
    Screen.ExtVario -> FeatureId.BLUETOOTH_VARIO
    Screen.HealthLink -> FeatureId.WATCH_OR_RING
    Screen.SivLog, is Screen.Manoeuvres -> FeatureId.MANOEUVRES_SIV
    Screen.Licence -> FeatureId.LICENCE
    Screen.Confidence -> FeatureId.CONFIDENCE
    Screen.BatteryGuide -> FeatureId.LOW_POWER
    Screen.Progress, is Screen.Trophy -> FeatureId.TROPHIES
    Screen.Passport -> FeatureId.PASSPORT
    is Screen.GoodCall -> FeatureId.GOOD_CALLS
    Screen.GroundLog -> FeatureId.GROUND_LOG
    else -> null
}

/** In [ScreenHost]: a feature's screen opened marks it opened. Not in demo mode, not in the air. */
@Composable
fun DiscoveryOpened(screen: Screen) {
    val context = LocalContext.current
    LaunchedEffect(screen.key) {
        val f = featureOf(screen) ?: return@LaunchedEffect
        if (Settings.state.value.demo || GameSync.inAir()) return@LaunchedEffect
        withContext(Dispatchers.IO) { runCatching { DiscoveryStore.update(context) { Discovery.opened(it, f, DiscoveryStore.today()) } } }
    }
}
