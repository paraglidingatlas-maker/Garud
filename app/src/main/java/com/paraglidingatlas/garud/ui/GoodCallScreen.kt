package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

// G1, builder D: Good Calls. Lead pre-work stubs.

/** The Good Call list; [new]: open with the card for a new call (from the go or no-go screen). */
@Composable
fun GoodCallScreen(new: Boolean, onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    BackHandler(onBack = onBack)
}

/** Go or no-go screen, at the bottom: "I'm not flying today", a plain button with no trophy words. */
@Composable
fun NotFlyingButton(demo: Boolean, onClick: () -> Unit) {}

/** Progress hub: the Good Calls row. */
@Composable
fun GoodCallsHubRow(onScreen: (Screen) -> Unit) {}
