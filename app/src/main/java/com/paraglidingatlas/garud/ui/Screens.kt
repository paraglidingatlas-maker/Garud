package com.paraglidingatlas.garud.ui

import androidx.compose.runtime.Composable
import com.paraglidingatlas.garud.record.LiveState
import com.paraglidingatlas.garud.record.StrapState

/** The one place that says which composable shows each [Screen]. New screens add a line here. */
@Composable
fun ScreenHost(screen: Screen, router: Router, live: LiveState, strap: StrapState, demo: Boolean) {
    val back: () -> Unit = { router.back() }
    when (screen) {
        Screen.Home -> HomeScreen(
            live, strap,
            onOpen = { router.open(Screen.Debrief(it)) },
            onStrap = { router.open(Screen.Strap) },
            onGoal = { router.open(Screen.Goal) },
            onSos = { router.open(Screen.Sos) },
            onMap = { router.open(Screen.Map) },
            onSettings = { router.open(Screen.Settings) }
        )
        is Screen.Debrief -> DebriefScreen(screen.id, onBack = back)
        is Screen.Finding -> DebriefScreen(screen.id, onBack = back)
        Screen.Strap -> StrapScreen(strap, live.hr, demo, onBack = back)
        Screen.Goal -> GoalScreen(onBack = back, onMap = { router.open(Screen.Map) })
        Screen.Map -> MapScreen(onBack = back)
        Screen.Sos -> SosScreen(onBack = back)
        Screen.Settings -> SettingsScreen(onBack = back)
    }
}
