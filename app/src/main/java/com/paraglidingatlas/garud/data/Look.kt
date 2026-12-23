package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Light or dark look, saved on the phone by [Settings] under its original key. */
object Look {
    private val _dark = MutableStateFlow(false)
    val dark: StateFlow<Boolean> = _dark

    fun load(context: Context) = Settings.load(context)

    fun set(context: Context, value: Boolean) = Settings.update(context) { it.copy(dark = value) }

    internal fun mirror(value: Boolean) { _dark.value = value }
}
