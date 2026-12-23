package com.paraglidingatlas.garud.data

/** Something that happened in a flight, at epoch milliseconds [t]. Stored in events.csv. */
sealed class FlightEvent(open val t: Long) {
    data class TakeOff(override val t: Long) : FlightEvent(t)
    data class Landing(override val t: Long) : FlightEvent(t)
    /** Started circling in lift; [avgClimb] is the 20 s average climb when it was noticed, m/s. */
    data class ThermalEntered(override val t: Long, val avgClimb: Double) : FlightEvent(t)
    /** Left a thermal: height gained, time in it and its average climb. */
    data class ThermalLeft(override val t: Long, val gainM: Double, val durationS: Long, val avgClimb: Double) : FlightEvent(t)
    data class GlideStarted(override val t: Long) : FlightEvent(t)
    /** A moment the pilot (or a later feature) marked, with a short text. */
    data class Marker(override val t: Long, val text: String) : FlightEvent(t)

    /** The type word used in events.csv. */
    val type: String
        get() = when (this) {
            is TakeOff -> "takeoff"
            is Landing -> "landing"
            is ThermalEntered -> "thermal_in"
            is ThermalLeft -> "thermal_out"
            is GlideStarted -> "glide"
            is Marker -> "marker"
        }
}
