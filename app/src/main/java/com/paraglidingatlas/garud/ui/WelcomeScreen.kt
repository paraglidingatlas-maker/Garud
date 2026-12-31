package com.paraglidingatlas.garud.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.record.DemoFlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.paraglidingatlas.garud.l10n.tr

/** Wave 5, R1: the home screen opens the welcome cards by itself at most once per app run (back cannot loop it). */
internal object WelcomeOnce {
    private var opened = false

    @Synchronized
    fun take(): Boolean = if (opened) false else { opened = true; true }
}

private val LOCATION = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
private val NOTIFY: Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()

/**
 * Wave 5, R1: the welcome cards for a new install: what Garud does, the permissions with the reason for each,
 * "Your flying" (starter Garud, 28 Dec 2026) and what to set before the first flight. "Skip" on every card, and back on the first, end it for good.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WelcomeScreen(onDone: () -> Unit, onSos: () -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    val c = LocalBento.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState { 4 }

    fun finish() {
        Settings.update(context) { it.copy(welcomeDone = true) }
        onDone()
    }

    BackHandler {
        if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else finish()
    }

    Column(
        Modifier.fillMaxSize().background(c.bg).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Kicker(tr("Welcome · {0} of 4", pager.currentPage + 1))
                Text(tr("Garud"), color = c.tx, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, letterSpacing = (-0.8).sp)
            }
            Pill(tr("Skip"), { finish() }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        }

        HorizontalPager(pager, Modifier.fillMaxWidth().weight(1f), pageSpacing = 16.dp) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (page) {
                    0 -> WhatCard()
                    1 -> PermissionsCard()
                    2 -> YourFlyingCard()
                    else -> FirstFlightCard(onSos, onSettings, onSimulated = {
                        Settings.update(context) { it.copy(demo = true, welcomeDone = true) }
                        DemoFlight.start(context)
                        onDone()
                    })
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            repeat(4) { i ->
                if (i > 0) Spacer(Modifier.width(8.dp))
                Box(Modifier.size(if (i == pager.currentPage) 10.dp else 8.dp).clip(CircleShape)
                    .background(if (i == pager.currentPage) c.orange else c.ln))
            }
        }
        if (pager.currentPage < 3) WidePill(tr("Next"), { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }, strong = true)
        else WidePill(tr("Done"), { finish() }, strong = true)
    }
}

@Composable
private fun CardTitle(kicker: String, title: String) {
    val c = LocalBento.current
    Column {
        Kicker(kicker)
        Text(title, color = c.tx, fontSize = 26.sp, lineHeight = 28.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, letterSpacing = (-0.6).sp)
    }
}

@Composable
private fun Point(symbol: String, color: Color, title: String, text: String) {
    BTile(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Text(symbol, color = color, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                Body(text, LocalBento.current.mu, 14.sp)
            }
        }
    }
}

@Composable
private fun WhatCard() {
    val c = LocalBento.current
    CardTitle(tr("What Garud does"), tr("Your flight, your body, one debrief"))
    Point("↗", c.orange, tr("Records your flight"), tr("Track, climb and height from the phone's GPS and barometer."))
    Point("♥", c.pulse, tr("Measures your body"), tr("Pulse and variability from a chest strap, before launch and in the air."))
    Point("✓", c.ok, tr("Turns both into a debrief"), tr("After you land: thermals, glides, calm and stress, one thing to work on."))
    Point("⌂", c.sky, tr("Your flights stay on your phone"), tr("Saved on this phone, not in an account. You choose what to share."))
    Body(tr("Works with your vario too: import its IGC files into the logbook."), c.mu, 14.sp)
}

@Composable
private fun PermissionsCard() {
    val c = LocalBento.current
    val location = rememberPermissionAsk(LOCATION)
    val notify = rememberPermissionAsk(NOTIFY)
    // Back from the phone's settings: read the permissions again.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { location.refresh(); notify.refresh() }

    CardTitle(tr("Permissions"), tr("What Garud asks for, and why"))
    PermissionRow(tr("Precise location"), tr("To record your track and climb. Only while recording."), tr("Allow location"), location)
    if (NOTIFY.isNotEmpty()) PermissionRow(
        tr("Notifications"), tr("Shows that recording is on. Android needs it to keep recording with the screen off."),
        tr("Allow notifications"), notify
    )
    Body(tr("Bluetooth for the chest strap is asked later, on the strap screen."), c.mu, 14.sp)
}

@Composable
private fun PermissionRow(title: String, why: String, allow: String, ask: PermissionAsk) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                if (ask.granted) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(c.ok), contentAlignment = Alignment.Center) {
                        Text("✓", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            Body(why, c.mu, 14.sp)
            if (ask.granted) Kicker(tr("Allowed"), c.ok)
            else Pill(if (ask.refusedForGood) tr("Open phone settings") else allow, { ask.ask() }, Modifier.fillMaxWidth(), strong = true)
        }
    }
}

@Composable
private fun FirstFlightCard(onSos: () -> Unit, onSettings: () -> Unit, onSimulated: () -> Unit) {
    val context = LocalContext.current
    val c = LocalBento.current
    val scope = rememberCoroutineScope()
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val contact by Sos.contact.collectAsStateWithLifecycle()
    var samples by remember { mutableIntStateOf(0) } // 0 not added, 1 adding, 2 added

    CardTitle(tr("Before your first flight"), tr("Two things to set"))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SetTile(Modifier.weight(1f), tr("SOS contact"), contact?.name, if (contact != null) tr("Ready") else tr("Tap to set one"), onSos)
        SetTile(Modifier.weight(1f), tr("Wing"), prefs.wing.name.takeIf { !prefs.wing.generic },
            if (prefs.wing.generic) tr("Generic polar until set") else tr("Your polar"), onSettings)
    }

    Spacer(Modifier.height(2.dp))
    CardTitle(tr("Look around first"), tr("No flying day needed"))
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(tr("Try a simulated flight"), onSimulated, Modifier.fillMaxWidth(), strong = true)
            Body(tr("An invented flight, played in real time. It turns demo mode on: turn it off in Settings, Demo."), c.mu, 14.sp)
            Pill(
                when (samples) { 1 -> tr("Adding…"); 2 -> tr("Sample flights added"); else -> tr("Add sample flights to look around") },
                {
                    if (samples == 0) {
                        samples = 1
                        scope.launch {
                            withContext(Dispatchers.IO) { DemoFlights.addSamples(context) }
                            samples = 2
                        }
                    }
                },
                Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp))
            )
            Body(tr("Three invented flights marked Sample in the logbook. Remove them in Settings, Demo."), c.mu, 14.sp)
        }
    }
}

/**
 * Starter Garud: the pilot says how they fly, and Garud starts at that size. Student and new pilot get the short home
 * and the one simple flight page (data/Starter.kt); the others the full app. Nothing picked stays "Auto".
 */
@Composable
internal fun YourFlyingCard() {
    val context = LocalContext.current
    val c = LocalBento.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    CardTitle(tr("Your flying"), tr("Garud starts at your size"))
    FLYING.forEach { (key, title, text) ->
        val on = prefs.pilotLevel == key
        BTile(
            Modifier.fillMaxWidth().then(if (on) Modifier.border(2.dp, c.orange, RoundedCornerShape(22.dp)) else Modifier),
            onClick = { Settings.update(context) { it.copy(pilotLevel = if (on) "" else key) } }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                    Body(text, c.mu, 14.sp)
                }
                if (on) Box(Modifier.size(24.dp).clip(CircleShape).background(c.orange), contentAlignment = Alignment.Center) {
                    Text("✓", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
    Body(
        if (com.paraglidingatlas.garud.data.Starter.isStarter(prefs.pilotLevel))
            tr("You start with a short home screen and one flight page: climb, height, speed and the way back. Nothing is locked: add the rest when you want it, or change this in Settings.")
        else if (prefs.pilotLevel == "comp") tr("You start with the competition flight pages: the task, a page of race boxes, thermal, glide and map. Change any of it in Settings, Flight pages.")
        else tr("Student and new pilot start with a short home screen and one simple flight page. Competition pilots start with the race pages. The others start with everything. Change it any time in Settings."),
        c.mu, 14.sp
    )
}

private val FLYING = listOf(
    Triple("student", tr("Student"), tr("In school, flying with an instructor.")),
    Triple("new", tr("New pilot"), tr("Licensed, mostly at my home sites.")),
    Triple("club", tr("Club pilot"), tr("Regular flying, thermals, short cross-country.")),
    Triple("xc", tr("Cross-country pilot"), tr("Long flights away from take-off.")),
    Triple("comp", tr("Competition pilot"), tr("Tasks, start gates and goal."))
)

@Composable
private fun SetTile(modifier: Modifier, label: String, value: String?, sub: String, onClick: () -> Unit) {
    val c = LocalBento.current
    BTile(modifier.height(96.dp), onClick = onClick) {
        Column {
            Kicker(label)
            Text(value ?: tr("Not set"), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (value != null) c.tx else c.mu)
            Kicker(sub, if (value != null) c.ok else c.orange)
        }
    }
}
