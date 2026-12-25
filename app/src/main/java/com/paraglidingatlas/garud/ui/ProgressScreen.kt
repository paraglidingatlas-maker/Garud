package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// G1, builder A: the Progress hub. Lead pre-work: a stub with the old three pills, so the app works until A builds it.

@Composable
fun ProgressScreen(onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    BackHandler(onBack = onBack)
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader("Home", "Progress", onBack)
        val m = Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp))
        Pill("Confidence", { onScreen(Screen.Confidence) }, m)
        Pill("SIV log", { onScreen(Screen.SivLog) }, m)
        Pill("Licence", { onScreen(Screen.Licence) }, m)
    }
}
