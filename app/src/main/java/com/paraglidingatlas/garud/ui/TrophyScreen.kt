package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

// G1, builder A: one trophy (award key [key], as in files/game/state.json). Lead pre-work stub.

@Composable
fun TrophyScreen(key: String, onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    BackHandler(onBack = onBack)
}
