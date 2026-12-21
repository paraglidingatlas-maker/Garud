package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Light or dark home screen, saved on the phone. */
object Look {
    private const val KEY = "bentoDark"
    private val _dark = MutableStateFlow(false)
    val dark: StateFlow<Boolean> = _dark

    fun load(context: Context) {
        _dark.value = context.getSharedPreferences("garud", Context.MODE_PRIVATE).getBoolean(KEY, false)
    }

    fun set(context: Context, value: Boolean) {
        _dark.value = value
        context.getSharedPreferences("garud", Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
    }
}
