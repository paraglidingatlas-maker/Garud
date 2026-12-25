package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.game.Discovery
import com.paraglidingatlas.garud.game.DiscoveryStore
import com.paraglidingatlas.garud.game.PilotStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// G1, builder B: Settings, "Trophies and learning" (G0's "Trophies (in testing)" moved here by the lead pre-work):
// Show trophies, Introduce features as I go, Your flying (the stage picker), Reset introductions, Game check.

@Composable
fun TrophiesSettingsSection(prefs: Prefs, onChange: ((Prefs) -> Prefs) -> Unit, onGameCheck: () -> Unit, onFeatures: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmReset by remember { mutableStateOf(false) }
    val options = listOf("" to "Auto") + Prefs.PILOT_LEVELS.map { k -> k to (PilotStage.of(k)?.let { stageShort(it) } ?: k) }
    SettingsSection("Trophies and learning") {
        Toggle(
            "Show trophies",
            if (prefs.showTrophies) "Progress and trophies shown" else "Hidden; still counted",
            prefs.showTrophies
        ) { v -> onChange { it.copy(showTrophies = v) } }
        Toggle(
            "Introduce features as I go",
            if (prefs.introduceFeatures) "One card a day at most" else "No cards and no \"New\" marks",
            prefs.introduceFeatures
        ) { v -> onChange { it.copy(introduceFeatures = v) } }
        SettingsChoice("Your flying", options.map { it.second }, options.indexOfFirst { it.first == prefs.pilotLevel }.coerceAtLeast(0),
            perRow = 3) { i ->
            onChange { it.copy(pilotLevel = options[i].first) }
        }
        SettingsNote("Auto: cross-country pilot at 90 flights and 20 hours in your logbook, else new pilot. It sets the order features are introduced in and caps the limits the trophy engine judges with.")
        Pill("Everything Garud can do", onFeatures, Modifier.fillMaxWidth().border(1.dp, LocalBento.current.ln, RoundedCornerShape(18.dp)))
        Pill("Reset introductions", { confirmReset = true }, Modifier.fillMaxWidth().border(1.dp, LocalBento.current.ln, RoundedCornerShape(18.dp)))
        Pill("Game check", onGameCheck, Modifier.fillMaxWidth().border(1.dp, LocalBento.current.ln, RoundedCornerShape(18.dp)))
    }
    if (confirmReset) {
        BentoConfirm(
            "Reset introductions?",
            "Cards you have seen, put off or said no to can come back, one a day at most. Your flights and trophies stay as they are.",
            "Reset", "Cancel",
            onConfirm = {
                confirmReset = false
                scope.launch(Dispatchers.IO) { runCatching { DiscoveryStore.update(context) { Discovery.reset() } } }
            },
            onDismiss = { confirmReset = false }
        )
    }
}

private fun stageShort(s: PilotStage) = when (s) {
    PilotStage.STUDENT -> "Student"
    PilotStage.NEW -> "New"
    PilotStage.CLUB -> "Club"
    PilotStage.XC -> "XC"
    PilotStage.COMP -> "Comp"
}
