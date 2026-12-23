package com.paraglidingatlas.garud.ui

import com.paraglidingatlas.garud.data.AltUnit
import com.paraglidingatlas.garud.data.ClimbUnit
import com.paraglidingatlas.garud.data.DistUnit
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.SpeedUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shows heights, climbs, speeds and distances in the pilot's chosen units. Everything inside the app
 * stays metric (metres, m/s); only what is shown changes. Plain Kotlin so it can be tested.
 */
data class Units(
    val altUnit: AltUnit = AltUnit.M,
    val climbUnit: ClimbUnit = ClimbUnit.MS,
    val speedUnit: SpeedUnit = SpeedUnit.KMH,
    val distUnit: DistUnit = DistUnit.KM
) {
    constructor(p: Prefs) : this(p.alt, p.climb, p.speed, p.dist)

    // ----- height -----
    fun altOf(m: Double): Double = if (altUnit == AltUnit.FT) m * FT_PER_M else m
    /** "2 350" (m) or "7 710" (ft). */
    fun alt(m: Double): String = formatThousands(altOf(m).roundToInt())
    val alt: String get() = altUnit.label

    /** A height difference without sign, with its unit: "120 m". */
    fun height(m: Double): String = "${formatThousands(abs(altOf(m)).roundToInt())} ${altUnit.label}"

    /** Height gained or lost per minute from a climb in m/s: "+96 m/min" or "−315 ft/min". */
    fun perMinute(climbMs: Double): String {
        val v = (altOf(climbMs * 60)).roundToInt()
        return (if (v >= 0) "+" else "−") + "${abs(v)} ${altUnit.label}/min"
    }

    // ----- climb -----
    fun climbOf(ms: Double): Double = if (climbUnit == ClimbUnit.FPM) ms * FT_PER_M * 60 / 100 else ms
    /** Signed, one decimal: "+2.1" m/s, or "+4.1" hundreds of ft/min. */
    fun climb(ms: Float): String = String.format(Locale.US, "%+.1f", climbOf(ms.toDouble()))
    val climb: String get() = climbUnit.label
    /** The short label for the vario dial ends. */
    fun climbScale(ms: Int): String = if (climbUnit == ClimbUnit.MS) (if (ms < 0) "−${-ms}" else "+$ms")
        else (climbOf(ms.toDouble()).roundToInt()).let { if (it < 0) "−${-it}" else "+$it" }

    // ----- speed -----
    fun speedOf(ms: Double): Double = when (speedUnit) {
        SpeedUnit.KMH -> ms * 3.6
        SpeedUnit.MPH -> ms * 3600 / M_PER_MI
        SpeedUnit.KT -> ms * 3600 / 1852.0
    }
    /** Whole numbers: "38". */
    fun speed(ms: Double): String = "${speedOf(ms).roundToInt()}"
    val speed: String get() = speedUnit.label

    // ----- distance -----
    fun distOf(m: Double): Double = if (distUnit == DistUnit.MI) m / M_PER_MI else m / 1000
    /** One decimal: "12.4". */
    fun dist(m: Double): String = String.format(Locale.US, "%.1f", distOf(m))
    val dist: String get() = distUnit.label

    companion object {
        const val FT_PER_M = 3.28084
        const val M_PER_MI = 1609.344
        val METRIC = Units()
    }
}
