package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.paraglidingatlas.garud.data.Flight

// G1, builder A: the game's pieces on other screens. Lead pre-work: stubs with the final signatures, already wired in.

/** Home: the way in to the Progress hub (replaces the three pills of ui/ProgressPills.kt). */
@Composable
fun ProgressEntry(onOpen: () -> Unit) {
    Pill("Progress", onOpen, Modifier.fillMaxWidth().border(1.dp, LocalBento.current.ln, RoundedCornerShape(18.dp)))
}

/** Home: true once the pilot has a trophy and "Show trophies" is on (the Progress tile is hidden until then). */
@Composable
fun rememberHasTrophies(): Boolean = false

/** Home: the Progress tile's content (count and the newest trophy). [wide]: the medium size. */
@Composable
fun TrophiesTileContent(wide: Boolean) {}

/** Home: "Found in your history: ..." once after an import. Never in "At launch". */
@Composable
fun HistorySummaryCard(moment: Moment, onScreen: (Screen) -> Unit) {}

/**
 * Debrief: what this flight earned or introduced, or the neutral line for a red, pending or held flight. Shown only
 * when [settled] ("How did it feel?" saved or skipped) and on the newest flight ([latest]).
 */
@Composable
fun GameDebriefTile(flight: Flight, latest: Boolean, settled: Boolean, onScreen: (Screen) -> Unit) {}
