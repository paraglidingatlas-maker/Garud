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
import com.paraglidingatlas.garud.l10n.tr

// G1, builder B: Settings, "Trophies and learning" (G0's "Trophies (in testing)" moved here by the lead pre-work):
// Show trophies, Introduce features as I go, Your flying (the stage picker), Reset introductions, Game check.

@Composable
fun TrophiesSettingsSection(prefs: Prefs, onChange: ((Prefs) -> Prefs) -> Unit, onGameCheck: () -> Unit, onFeatures: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmReset by remember { mutableStateOf(false) }
    SettingsSection(tr("Trophies and learning")) {
        Toggle(
            tr("Show trophies"),
            if (prefs.showTrophies) tr("Progress and trophies shown") else "Hidden; still counted",
            prefs.showTrophies
        ) { v -> onChange { it.copy(showTrophies = v) } }
        Toggle(
            tr("Introduce features as I go"),
            if (prefs.introduceFeatures) tr("One card a day at most") else tr("No cards and no \"New\" marks"),
            prefs.introduceFeatures
        ) { v -> onChange { it.copy(introduceFeatures = v) } }
        SettingsNote(tr("\"Your flying\", at the top of Settings, sets the order features are introduced in and caps the limits the trophy engine judges with."))
        Pill(tr("Everything Garud can do"), onFeatures, Modifier.fillMaxWidth().border(1.dp, LocalBento.current.ln, RoundedCornerShape(18.dp)))
        Pill(tr("Reset introductions"), { confirmReset = true }, Modifier.fillMaxWidth().border(1.dp, LocalBento.current.ln, RoundedCornerShape(18.dp)))
        Pill(tr("Game check"), onGameCheck, Modifier.fillMaxWidth().border(1.dp, LocalBento.current.ln, RoundedCornerShape(18.dp)))
    }
    if (confirmReset) {
        BentoConfirm(
            tr("Reset introductions?"),
            tr("Cards you have seen, put off or said no to can come back, one a day at most. Your flights and trophies stay as they are."),
            tr("Reset"), tr("Cancel"),
            onConfirm = {
                confirmReset = false
                scope.launch(Dispatchers.IO) { runCatching { DiscoveryStore.update(context) { Discovery.reset() } } }
            },
            onDismiss = { confirmReset = false }
        )
    }
}

private fun stageShort(s: PilotStage) = when (s) {
    PilotStage.STUDENT -> tr("Student")
    PilotStage.NEW -> tr("New")
    PilotStage.CLUB -> tr("Club")
    PilotStage.XC -> "XC"
    PilotStage.COMP -> tr("Comp")
}
