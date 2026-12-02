package com.paraglidingatlas.garud.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlin.math.sin
import kotlin.random.Random

/** Invented sensor readings for the home screen in demo mode, updated every second. */
data class DemoGround(
    val pulse: Int,
    val pulseHistory: List<Float>,
    val satellites: Int,
    val accuracyM: Int,
    val altM: Int,
    val pressureHpa: Float,
    val vario: Float
)

@Composable
fun rememberDemoGround(): DemoGround {
    var state by remember {
        mutableStateOf(DemoGround(66, emptyList(), 4, 30, 2347, 763.4f, 0f))
    }
    LaunchedEffect(Unit) {
        var t = 0
        var hr = 66.0
        val history = ArrayList<Float>()
        while (true) {
            t++
            hr += (64 + 4 * sin(t / 9.0) - hr) * 0.2 + (Random.nextDouble() - 0.5) * 2.2
            history.add(hr.toFloat())
            if (history.size > 90) history.removeAt(0)
            val sats = (4 + t / 2).coerceAtMost(11 + (t / 7) % 3)
            state = DemoGround(
                pulse = hr.toInt(),
                pulseHistory = history.toList(),
                satellites = sats,
                accuracyM = (30 - t * 2).coerceAtLeast(3 + Random.nextInt(3)),
                altM = 2347 + Random.nextInt(-1, 2),
                pressureHpa = 763.4f + (Random.nextFloat() - 0.5f) * 0.2f,
                vario = (Random.nextFloat() - 0.5f) * 0.3f
            )
            delay(1000)
        }
    }
    return state
}
