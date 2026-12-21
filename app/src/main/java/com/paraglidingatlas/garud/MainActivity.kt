package com.paraglidingatlas.garud

import android.os.Bundle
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
import com.paraglidingatlas.garud.ui.DebriefScreen
import com.paraglidingatlas.garud.ui.Ground
import com.paraglidingatlas.garud.ui.HomeScreen
import com.paraglidingatlas.garud.ui.LiveScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        DemoMode.load(this)
        Look.load(this)
        setContent {
            val live by FlightRecorder.state.collectAsStateWithLifecycle()
            val strap by HeartRateMonitor.state.collectAsStateWithLifecycle()
            val saved by FlightRecorder.lastSavedId.collectAsStateWithLifecycle()
            var openId by rememberSaveable { mutableStateOf<String?>(null) }

            // A flight that has just been saved opens straight into its debrief.
            LaunchedEffect(saved) {
                saved?.let {
                    openId = it
                    FlightRecorder.lastSavedId.value = null
                }
            }
            BackHandler(enabled = openId != null && !live.recording) { openId = null }

            // The home screen has its own light or dark look; flight and debrief stay dark.
            val dark by Look.dark.collectAsStateWithLifecycle()
            val home = !live.recording && openId == null
            val lightBars = home && !dark
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = lightBars
                    isAppearanceLightNavigationBars = lightBars
                }
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .background(if (home) bentoColors(dark).bg else Ground)
                    .systemBarsPadding()
            ) {
                val id = openId
                when {
                    live.recording -> LiveScreen(live)
                    id != null -> DebriefScreen(id) { openId = null }
                    else -> HomeScreen(live, strap) { openId = it }
                }
            }
        }
    }
}
