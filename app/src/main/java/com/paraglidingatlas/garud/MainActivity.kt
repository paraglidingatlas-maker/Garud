package com.paraglidingatlas.garud

import android.os.Bundle
import android.widget.Toast
import com.paraglidingatlas.garud.data.FlightJournal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.DemoMode
import com.paraglidingatlas.garud.data.Look
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import com.paraglidingatlas.garud.ui.bentoColors
import com.paraglidingatlas.garud.record.FlightRecorder
import com.paraglidingatlas.garud.record.HeartRateMonitor
import com.paraglidingatlas.garud.record.VarioSound
import com.paraglidingatlas.garud.ui.DebriefScreen
import com.paraglidingatlas.garud.ui.LocalBento
import com.paraglidingatlas.garud.ui.StrapScreen
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import com.paraglidingatlas.garud.ui.HomeScreen
import com.paraglidingatlas.garud.ui.LiveScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        com.paraglidingatlas.garud.data.Settings.load(this)
        com.paraglidingatlas.garud.data.Places.load(this)
        com.paraglidingatlas.garud.data.Sos.load(this)
        com.paraglidingatlas.garud.ui.Maps.init(this)
        setContent {
            val live by FlightRecorder.state.collectAsStateWithLifecycle()
            val strap by HeartRateMonitor.state.collectAsStateWithLifecycle()
            val saved by FlightRecorder.lastSavedId.collectAsStateWithLifecycle()
            var openId by rememberSaveable { mutableStateOf<String?>(null) }
            var strapOpen by rememberSaveable { mutableStateOf(false) }
            // Other screens opened from home: "goal", "map", "sos".
            var page by rememberSaveable { mutableStateOf<String?>(null) }
            val demo by DemoMode.on.collectAsStateWithLifecycle()

            // A flight that has just been saved opens straight into its debrief.
            // A flight cut short by a crash or forced close is saved from its journal and opened.
            LaunchedEffect(Unit) {
                val ctx = this@MainActivity
                val id = withContext(Dispatchers.IO) { FlightJournal.recover(ctx, FlightRecorder.state.value.recording) }
                if (id != null) {
                    Toast.makeText(ctx, "Recovered a flight that was cut short", Toast.LENGTH_LONG).show()
                    openId = id
                }
            }
            LaunchedEffect(saved) {
                saved?.let {
                    openId = it
                    FlightRecorder.lastSavedId.value = null
                }
            }
            BackHandler(enabled = (openId != null || strapOpen || page != null) && !live.recording) {
                when {
                    openId != null -> openId = null
                    page == "map" -> page = "goal"
                    page != null -> page = null
                    else -> strapOpen = false
                }
            }

            // Every screen follows the same light or dark look, chosen on the home screen.
            val dark by Look.dark.collectAsStateWithLifecycle()
            val colors = bentoColors(dark)
            val lightBars = !dark
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = lightBars
                    isAppearanceLightNavigationBars = lightBars
                }
            }

            val prefs by com.paraglidingatlas.garud.data.Settings.state.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalBento provides colors, LocalContentColor provides colors.tx,
                com.paraglidingatlas.garud.ui.LocalUnits provides com.paraglidingatlas.garud.ui.Units(prefs)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(colors.bg)
                        .systemBarsPadding()
                ) {
                    val id = openId
                    when {
                        live.recording -> LiveScreen(live)
                        id != null -> DebriefScreen(id) { openId = null }
                        strapOpen -> StrapScreen(strap, live.hr, demo) { strapOpen = false }
                        page == "goal" -> com.paraglidingatlas.garud.ui.GoalScreen(onBack = { page = null }, onMap = { page = "map" })
                        page == "map" -> com.paraglidingatlas.garud.ui.MapScreen(onBack = { page = "goal" })
                        page == "sos" -> com.paraglidingatlas.garud.ui.SosScreen(onBack = { page = null })
                        page == "settings" -> com.paraglidingatlas.garud.ui.SettingsScreen(onBack = { page = null })
                        else -> HomeScreen(live, strap, onOpen = { openId = it }, onStrap = { strapOpen = true },
                            onGoal = { page = "goal" }, onSos = { page = "sos" }, onMap = { page = "map" }, onSettings = { page = "settings" })
                    }
                }
            }
        }
    }
}
