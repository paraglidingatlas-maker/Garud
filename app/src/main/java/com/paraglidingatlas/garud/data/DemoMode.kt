package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Demo mode fills the app with invented, moving data (a pretend strap, pretend sensors,
 * a readiness check) and makes "Start flight" play a simulated flight. On by default
 * while the app is being tested without a strap or a flying day.
 */
object DemoMode {
    private const val KEY = "demoMode"
    private val _on = MutableStateFlow(true)
    val on: StateFlow<Boolean> = _on

    fun load(context: Context) {
        _on.value = context.getSharedPreferences("garud", Context.MODE_PRIVATE).getBoolean(KEY, true)
    }

    fun set(context: Context, value: Boolean) {
        _on.value = value
        context.getSharedPreferences("garud", Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
    }
}
