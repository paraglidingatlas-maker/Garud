package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

// G1, builder B: "Everything Garud can do". Lead pre-work stub.

@Composable
fun FeaturesScreen(onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    BackHandler(onBack = onBack)
}

/** Progress hub: the row that opens "Everything Garud can do". */
@Composable
fun FeaturesHubRow(onScreen: (Screen) -> Unit) {}
