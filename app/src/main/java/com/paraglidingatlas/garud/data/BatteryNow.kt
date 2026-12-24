package com.paraglidingatlas.garud.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Wave 6, 6.5: the phone's battery during a recording, for the battery planner and the "Battery" box on a flight
 * page. Agent C fills [BatteryWatch]; everyone else only reads it.
 */
data class BatteryNow(
    val percent: Int,
    val charging: Boolean,
    /** Hours left at the rate measured this flight; null until there is enough to say (about 10 minutes). */
    val hoursLeft: Double? = null,
    /** Low-power recording is on. */
    val lowPower: Boolean = false
)

object BatteryWatch {
    private val _state = MutableStateFlow<BatteryNow?>(null)
    val state: StateFlow<BatteryNow?> = _state
    fun publish(b: BatteryNow?) { _state.value = b }
}
