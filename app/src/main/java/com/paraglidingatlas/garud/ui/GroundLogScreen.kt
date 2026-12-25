package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import com.paraglidingatlas.garud.data.Flight

// G1, builder D: the ground log, "Landed early by choice", active weeks and season goals. Lead pre-work stubs.

@Composable
fun GroundLogScreen(onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    BackHandler(onBack = onBack)
}

/** Debrief: "Landed early by choice" with a reason (writes choice.json). */
@Composable
fun LandedByChoiceRow(flight: Flight) {}

/** Progress hub: "Active weeks this season: 9", the pause and the hemisphere choice. */
@Composable
fun ActiveWeeksCard(onScreen: (Screen) -> Unit) {}

/** Progress hub: three season goals from the menu for the stage. */
@Composable
fun SeasonGoalsCard(onScreen: (Screen) -> Unit) {}
