package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.paraglidingatlas.garud.data.Prefs

// G1, builder B: Settings, "Trophies and learning" (G0's "Trophies (in testing)" moved here by the lead pre-work).
// Builder B adds: Show trophies, Introduce features as I go, Reset introductions; the stage picker and Game check stay.

@Composable
fun TrophiesSettingsSection(prefs: Prefs, onChange: ((Prefs) -> Prefs) -> Unit, onGameCheck: () -> Unit) {
    val options = listOf("" to "Auto") + Prefs.PILOT_LEVELS.map { k ->
        k to (com.paraglidingatlas.garud.game.PilotStage.of(k)?.let { stageShort(it) } ?: k)
    }
    SettingsSection("Trophies and learning") {
        SettingsChoice("Your stage", options.map { it.second }, options.indexOfFirst { it.first == prefs.pilotLevel }.coerceAtLeast(0),
            perRow = 3) { i ->
            onChange { it.copy(pilotLevel = options[i].first) }
        }
        SettingsNote("Auto: cross-country pilot at 90 flights and 20 hours in your logbook, else new pilot. Used to cap the limits the trophy engine judges with.")
        Pill("Game check", onGameCheck, Modifier.fillMaxWidth().border(1.dp, LocalBento.current.ln, RoundedCornerShape(18.dp)))
    }
}

private fun stageShort(s: com.paraglidingatlas.garud.game.PilotStage) = when (s) {
    com.paraglidingatlas.garud.game.PilotStage.STUDENT -> "Student"
    com.paraglidingatlas.garud.game.PilotStage.NEW -> "New"
    com.paraglidingatlas.garud.game.PilotStage.CLUB -> "Club"
    com.paraglidingatlas.garud.game.PilotStage.XC -> "XC"
    com.paraglidingatlas.garud.game.PilotStage.COMP -> "Comp"
}

