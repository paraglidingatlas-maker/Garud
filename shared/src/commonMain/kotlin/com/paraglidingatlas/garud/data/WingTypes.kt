package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.l10n.tr

// Wave 8, 8.8: units and the wing, shared with a future iPhone app.

enum class AltUnit(val label: String) { M("m"), FT("ft") }
enum class ClimbUnit(val label: String) { MS("m/s"), FPM(tr("×100 ft/min")) }
enum class SpeedUnit(val label: String) { KMH("km/h"), MPH("mph"), KT("kn") }
enum class DistUnit(val label: String) { KM("km"), MI("mi") }
enum class Cert(val label: String) { EN_A("EN-A"), EN_B("EN-B"), EN_C("EN-C"), EN_D("EN-D"), CCC("CCC") }

/** The pilot's wing and its polar. [generic] is true until the pilot enters their own. */
data class Wing(
    val make: String = "",
    val model: String = "",
    val size: String = "",
    val cert: Cert = Cert.EN_B,
    val generic: Boolean = true,
    /** Hours flown on this wing before Garud's logbook, for the gear log. */
    val hoursOffset: Double = 0.0,
    val minSinkKmh: Double = Polar.GENERIC_MIN_SINK.kmh,
    val minSink: Double = Polar.GENERIC_MIN_SINK.sink,
    val trimKmh: Double = Polar.GENERIC_TRIM.kmh,
    val trimSink: Double = Polar.GENERIC_TRIM.sink,
    val fullBarKmh: Double = Polar.GENERIC_FULL_BAR.kmh,
    val fullBarSink: Double = Polar.GENERIC_FULL_BAR.sink,
    /** All-up weight the polar was measured at, kg; null means "at my weight", so no correction. */
    val referenceKg: Double? = null
) {
    /** Speeds rise from min sink to full bar and the sinks are believable. */
    val polarValid: Boolean
        get() = minSinkKmh in 10.0..100.0 && trimKmh in 10.0..100.0 && fullBarKmh in 10.0..100.0 &&
            minSinkKmh < trimKmh && trimKmh < fullBarKmh &&
            listOf(minSink, trimSink, fullBarSink).all { it in 0.3..6.0 }

    /** "Advance Iota 2 26" or "Generic EN-B". */
    val name: String
        get() = if (generic) tr("Generic EN-B") else listOf(make, model, size).filter { it.isNotBlank() }.joinToString(" ").ifBlank { cert.label + " wing" }
}
