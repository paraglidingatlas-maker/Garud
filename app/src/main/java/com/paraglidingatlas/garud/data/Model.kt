package com.paraglidingatlas.garud.data

/** One recorded point, taken once per GPS fix (about once a second). */
data class Sample(
    val t: Long,            // epoch milliseconds, UTC
    val lat: Double,
    val lon: Double,
    val gpsAlt: Double,     // metres
    val baroAlt: Double?,   // metres, standard atmosphere; null when the phone has no barometer
    val speed: Float,       // ground speed, m/s
    val vario: Float,       // climb rate, m/s
    val hr: Int?            // beats per minute; null when no strap is connected
)

/** One beat-to-beat interval from the chest strap. */
data class RrInterval(val t: Long, val ms: Int)

data class FlightSummary(
    val id: String,
    val startMs: Long,
    val durationS: Long,
    val maxAltM: Int,
    val maxClimb: Float,
    val distanceKm: Float,
    val avgHr: Int?,
    val maxHr: Int?,
    val rmssdMs: Int?
)

data class Flight(
    val summary: FlightSummary,
    val samples: List<Sample>,
    val rr: List<RrInterval>,
    // Version 2 extras; empty for flights saved before them.
    val events: List<FlightEvent> = emptyList(),
    val accel: List<AccelPeak> = emptyList(),
    val wind: List<WindPoint> = emptyList(),
    val notes: FlightNotes = FlightNotes(),
    val meta: FlightMeta? = null
)
