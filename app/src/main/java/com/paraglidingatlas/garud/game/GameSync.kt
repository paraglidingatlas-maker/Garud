package com.paraglidingatlas.garud.game

import com.paraglidingatlas.garud.record.FlightRecorder

/**
 * G0.3: when the engine runs. The one place the game reads the recorder: [inAir] is the guard every game entry
 * point checks, so nothing from the game runs while recording or armed.
 */
object GameSync {
    /** Recording or armed (armed counts as recording). */
    fun inAir(): Boolean = FlightRecorder.state.value.let { it.recording || it.armed }
}
