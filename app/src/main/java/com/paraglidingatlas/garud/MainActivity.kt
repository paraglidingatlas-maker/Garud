package com.paraglidingatlas.garud

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.FlightJournal
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.record.FlightRecorder
import com.paraglidingatlas.garud.record.HeartRateMonitor
import com.paraglidingatlas.garud.ui.LiveScreen
import com.paraglidingatlas.garud.ui.LocalBento
import com.paraglidingatlas.garud.ui.LocalUnits
import com.paraglidingatlas.garud.ui.Maps
import com.paraglidingatlas.garud.ui.Router
import com.paraglidingatlas.garud.ui.Screen
import com.paraglidingatlas.garud.ui.ScreenHost
import com.paraglidingatlas.garud.ui.Units
import com.paraglidingatlas.garud.ui.bentoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.paraglidingatlas.garud.l10n.tr

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        com.paraglidingatlas.garud.data.Reports.install(this, { FlightRecorder.state.value.recording }, { com.paraglidingatlas.garud.ui.personalNames() }) // Wave 5, R8
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Settings.load(this)
        // Wave 5: live-service state and the saved alarm volume leave the backed-up "garud" file before anything reads them.
        com.paraglidingatlas.garud.data.LiveStatePrefs.of(this)
        // Wave 3, S3: a crash alarm volume left raised (the app was closed mid-alarm) is put back.
        com.paraglidingatlas.garud.record.CrashAlarm.restoreSavedVolume(this)
        Places.load(this)
        Sos.load(this)
        com.paraglidingatlas.garud.data.XctStore.load(this) // Strategy step 1: the XCTrack link
        takeFlightFrom(intent)
        Maps.init(this)
        com.paraglidingatlas.garud.ui.AirspaceRefresh.onAppOpen(this) // I2: airspace kept fresh in the background
        com.paraglidingatlas.garud.data.SupabaseLiveApi.install() // Wave 3, S2: live service, only when the build has its URL and key
        setContent {
            val live by FlightRecorder.state.collectAsStateWithLifecycle()
            val strap by HeartRateMonitor.state.collectAsStateWithLifecycle()
            val saved by FlightRecorder.lastSavedId.collectAsStateWithLifecycle()
            val prefs by Settings.state.collectAsStateWithLifecycle()
            val router = rememberSaveable(saver = RouterSaver) { Router() }
            val stack by router.stack.collectAsStateWithLifecycle()
            val crash by com.paraglidingatlas.garud.record.CrashWatch.state.collectAsStateWithLifecycle() // Wave 3, S3

            LaunchedEffect(Unit) { com.paraglidingatlas.garud.data.Reports.onAppOpen(this@MainActivity) } // Wave 5, R8: crash reports
            // Wave 8, 8.1: flight pages whose removal from the web waited for signal.
            LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { com.paraglidingatlas.garud.data.WebShareStore.flush(this@MainActivity, com.paraglidingatlas.garud.data.WebShareStore.api) } } }
            LaunchedEffect(Unit) { com.paraglidingatlas.garud.data.CloudSync.start(this@MainActivity) } // Wave 8, 8.4: the account, when signed in
            LaunchedEffect(Unit) { // Wave 8, 8.3: what a pilot in a tour group shows the guide, and what the guide wrote back
                com.paraglidingatlas.garud.data.SchoolSync.payload = { c, id -> com.paraglidingatlas.garud.ui.schoolPayload(c, id) }
                com.paraglidingatlas.garud.data.SchoolSync.start(this@MainActivity)
            }
            LaunchedEffect(Unit) { com.paraglidingatlas.garud.game.GameSync.start(this@MainActivity) } // G0: the game, on the ground only
            // docs/specs/demo.md: the demo flights every build comes with, added once in the background (never in the air).
            LaunchedEffect(Unit) { com.paraglidingatlas.garud.data.DemoLibrary.ensure(this@MainActivity) { com.paraglidingatlas.garud.game.GameSync.inAir() } }
            // G0: back on home, the game looks again (gear, limits, contacts may have changed).
            LaunchedEffect(stack.last() == Screen.Home, live.recording) {
                if (stack.last() == Screen.Home && !live.recording) com.paraglidingatlas.garud.game.GameSync.poke(this@MainActivity)
            }
            // A flight cut short by a crash or forced close is saved from its journal and opened.
            LaunchedEffect(Unit) {
                val ctx = this@MainActivity
                // Wave 5, R3: a flight Android stopped a few minutes ago goes on in the same journal (one flight with
                // a gap) instead of being saved now. The service takes the journal under a lock, so a service Android
                // restarted by itself and this step never both pick it.
                val plan = withContext(Dispatchers.IO) { FlightJournal.plan(ctx, System.currentTimeMillis()) }
                val resume = plan == FlightJournal.Companion.Plan.RESUME && !FlightRecorder.state.value.recording &&
                    com.paraglidingatlas.garud.ui.Perms.has(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION)
                if (resume) com.paraglidingatlas.garud.record.RecordingService.resume(ctx)
                val id = withContext(Dispatchers.IO) { FlightJournal.recover(ctx, FlightRecorder.state.value.recording || resume) }
                if (id != null) {
                    Toast.makeText(ctx, tr("Recovered a flight that was cut short"), Toast.LENGTH_LONG).show()
                    router.resetTo(Screen.Debrief(id))
                }
            }
            // Strategy step 1: each time the app comes to the front, new flights in XCTrack's folder are brought in.
            val shownCount by shown.collectAsStateWithLifecycle()
            LaunchedEffect(shownCount) {
                val ctx = this@MainActivity
                if (!com.paraglidingatlas.garud.data.XctStore.state.value.linked || FlightRecorder.state.value.recording) return@LaunchedEffect
                if (stack.last() == Screen.XcTrack) return@LaunchedEffect // that screen looks by itself and shows the result
                val r = withContext(Dispatchers.IO) {
                    runCatching { com.paraglidingatlas.garud.data.XctPickup.check(ctx, com.paraglidingatlas.garud.ui.xcAppVersion(ctx)) }.getOrNull()
                } ?: return@LaunchedEffect
                val got = r.imported.mapNotNull { it.id }
                if (got.isEmpty()) return@LaunchedEffect
                Toast.makeText(ctx, if (got.size == 1) tr("Brought in your XCTrack flight") else tr("Brought in {0} XCTrack flights", got.size), Toast.LENGTH_LONG).show()
                // A few new flights: the newest opens. A whole folder read for the first time does not take the screen.
                if (got.size <= 3) com.paraglidingatlas.garud.data.XctPickup.toOpen.value = got.last()
            }
            val xcOpen by com.paraglidingatlas.garud.data.XctPickup.toOpen.collectAsStateWithLifecycle()
            LaunchedEffect(xcOpen, live.recording) {
                val id = xcOpen ?: return@LaunchedEffect
                if (live.recording) return@LaunchedEffect
                com.paraglidingatlas.garud.data.XctPickup.toOpen.value = null
                if (stack.last() == Screen.Home || stack.last() is Screen.Debrief) router.resetTo(Screen.Debrief(id))
            }
            // Wave 5, R3: said once, however the recording came back (from here or restarted by Android).
            val resumedNote by FlightRecorder.resumed.collectAsStateWithLifecycle()
            LaunchedEffect(resumedNote) {
                if (resumedNote) {
                    Toast.makeText(this@MainActivity, tr("Recording resumed after Android stopped it"), Toast.LENGTH_LONG).show()
                    FlightRecorder.resumed.value = false
                }
            }
            // A flight that has just been saved opens straight into its debrief.
            LaunchedEffect(saved) {
                saved?.let {
                    router.resetTo(Screen.Debrief(it))
                    FlightRecorder.lastSavedId.value = null
                }
            }
            // Wave 3, S3: when a crash countdown runs out, the SOS screen is opened underneath the crash screen.
            LaunchedEffect(crash.phase) {
                if (crash.phase == com.paraglidingatlas.garud.data.CrashPhase.ALERTED && !live.recording) router.open(Screen.Sos)
            }
            // While recording the in-flight screen stays put: back does nothing. Nor while the crash screen shows.
            BackHandler(enabled = live.recording || crash.phase != com.paraglidingatlas.garud.data.CrashPhase.IDLE) {}
            BackHandler(enabled = !live.recording && stack.size > 1) { router.back() }

            // Every screen follows the same light or dark look.
            val colors = bentoColors(prefs.dark)
            val lightBars = !prefs.dark
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = lightBars
                    isAppearanceLightNavigationBars = lightBars
                }
            }

            CompositionLocalProvider(
                LocalBento provides colors, LocalContentColor provides colors.tx, LocalUnits provides Units(prefs),
                // Wave 8, 8.7: the phone's font size is followed up to 1.3 times; beyond that the tiles, which have fixed
                // heights, would cut their text off.
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                    androidx.compose.ui.platform.LocalDensity.current.density,
                    androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtMost(1.3f))
            ) {
                Box(Modifier.fillMaxSize().background(colors.bg).systemBarsPadding()) {
                    // Wave 3, S3: the crash screen wins over everything, the in-flight screen included.
                    if (crash.phase != com.paraglidingatlas.garud.data.CrashPhase.IDLE) com.paraglidingatlas.garud.ui.CrashScreen(crash)
                    else if (live.recording) LiveScreen(live)
                    else ScreenHost(stack.last(), router, live, strap, prefs.demo)
                }
            }
        }
    }

    // Strategy step 1
    private val shown = kotlinx.coroutines.flow.MutableStateFlow(0)

    override fun onResume() {
        super.onResume()
        shown.value = shown.value + 1
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        takeFlightFrom(intent)
    }

    /** The "XCTrack flight is in Garud" notification was tapped: that flight's debrief opens. */
    private fun takeFlightFrom(intent: android.content.Intent?) {
        val id = intent?.getStringExtra(com.paraglidingatlas.garud.record.XctLinkService.EXTRA_FLIGHT) ?: return
        intent.removeExtra(com.paraglidingatlas.garud.record.XctLinkService.EXTRA_FLIGHT)
        if (java.io.File(com.paraglidingatlas.garud.data.ImportStore.flights(this), id).isDirectory) com.paraglidingatlas.garud.data.XctPickup.toOpen.value = id
    }

    // Wave 5, R10: volume keys change the in-flight page when the pilot turned it on (see ui/GloveUi.kt).
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean =
        com.paraglidingatlas.garud.ui.FlightKeys.onKeyDown(keyCode, event?.repeatCount ?: 0) || super.onKeyDown(keyCode, event)

    private companion object {
        val RouterSaver = Saver<Router, String>(save = { it.save() }, restore = { Router.restore(it) })
    }
}
