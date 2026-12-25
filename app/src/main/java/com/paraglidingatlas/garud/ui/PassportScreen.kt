package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

// G1, builder C: the Atlas passport, the season story and "On this day". Lead pre-work stubs.

@Composable
fun PassportScreen(onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    BackHandler(onBack = onBack)
}

/** The season story (sites, hours, stamps, good calls, best moments, what improved) with a share image. */
@Composable
fun SeasonStoryScreen(onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    BackHandler(onBack = onBack)
}

/** Home: a flight exactly 1, 2, 3... years ago, once that day. Never in "At launch". */
@Composable
fun OnThisDayCard(moment: Moment, onScreen: (Screen) -> Unit) {}

/** Progress hub: the passport row ("Kenya: 2 of 6 sites") and the season story. */
@Composable
fun PassportHubRow(onScreen: (Screen) -> Unit) {}
