package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Demo mode fills the app with invented, moving data (a pretend strap, pretend sensors,
 * a readiness check) and makes "Start flight" play a simulated flight. On by default
 * while the app is being tested without a strap or a flying day.
 * Stored by [Settings] under its original key.
 */
object DemoMode {
    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on

    fun load(context: Context) = Settings.load(context)

    fun set(context: Context, value: Boolean) = Settings.update(context) { it.copy(demo = value) }

    internal fun mirror(value: Boolean) { _on.value = value }
}
