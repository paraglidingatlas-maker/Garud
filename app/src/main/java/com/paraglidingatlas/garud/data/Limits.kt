package com.paraglidingatlas.garud.data

import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 7, 7.1: the pilot's personal limits for go or no-go. Each has a default for the wing class and can be set
 * by the pilot (stored in [Prefs], null meaning "the default"). Pure, so it can be tested.
 */
enum class LimitKind(val label: String, val unit: String, val isMax: Boolean) {
    WIND(tr("Mean wind at take-off"), "km/h", true),
    GUST(tr("Gusts"), "km/h", true),
    SPREAD(tr("Gust spread (gust minus mean)"), "km/h", true),
    WIND_ALOFT(tr("Wind at 1500 m"), "km/h", true),
    THERMALS(tr("Thermal strength"), "", true),
    BASE(tr("Lowest cloud base above take-off"), "m", false),
    RAIN(tr("Rain chance"), "%", true)
}

/** The limits in force: a value per kind (thermals as a [WeatherThermals] ordinal) and which ones the pilot set. */
data class Limits(val values: Map<LimitKind, Double>, val setByMe: Set<LimitKind> = emptySet(), val cert: Cert = Cert.EN_B) {
    operator fun get(k: LimitKind): Double = values.getValue(k)
    val thermals: WeatherThermals get() = WeatherThermals.entries[this[LimitKind.THERMALS].roundToInt().coerceIn(0, 3)]
}

object PersonalLimits {
    /** What the pilot may set each limit to. */
    val RANGES: Map<LimitKind, ClosedFloatingPointRange<Double>> = mapOf(
        LimitKind.WIND to 5.0..50.0,
        LimitKind.GUST to 5.0..60.0,
        LimitKind.SPREAD to 2.0..30.0,
        LimitKind.WIND_ALOFT to 5.0..80.0,
        LimitKind.THERMALS to 1.0..3.0,
        LimitKind.BASE to 200.0..3000.0,
        LimitKind.RAIN to 0.0..100.0
    )

    /**
     * Defaults per wing class: lower for EN-A (most often a newer pilot) and higher for EN-C and up. They are starting
     * points, not advice: the pilot sets their own.
     */
    fun defaults(cert: Cert): Limits {
        val v = when (cert) {
            Cert.EN_A -> listOf(15.0, 20.0, 8.0, 20.0, WeatherThermals.MODERATE.ordinal.toDouble(), 1000.0, 20.0)
            Cert.EN_B -> listOf(20.0, 25.0, 10.0, 25.0, WeatherThermals.STRONG.ordinal.toDouble(), 800.0, 30.0)
            Cert.EN_C -> listOf(22.0, 28.0, 12.0, 30.0, WeatherThermals.STRONG.ordinal.toDouble(), 700.0, 30.0)
            Cert.EN_D, Cert.CCC -> listOf(25.0, 30.0, 15.0, 35.0, WeatherThermals.STRONG.ordinal.toDouble(), 600.0, 30.0)
        }
        return Limits(LimitKind.entries.zip(v).toMap(), emptySet(), cert)
    }

    /** The pilot's own values over the defaults for their wing's class. */
    fun of(p: Prefs): Limits {
        val d = defaults(p.wing.cert)
        val own = mine(p)
        return Limits(d.values + own, own.keys, p.wing.cert)
    }

    /** The values the pilot has set, by kind. */
    fun mine(p: Prefs): Map<LimitKind, Double> = listOfNotNull(
        p.limWindKmh?.let { LimitKind.WIND to it },
        p.limGustKmh?.let { LimitKind.GUST to it },
        p.limSpreadKmh?.let { LimitKind.SPREAD to it },
        p.limWindAloftKmh?.let { LimitKind.WIND_ALOFT to it },
        p.limThermals?.let { LimitKind.THERMALS to it.toDouble() },
        p.limBaseM?.let { LimitKind.BASE to it },
        p.limRainPct?.let { LimitKind.RAIN to it }
    ).toMap()

    /** Sets one limit ([value] null puts it back to the default), kept inside its range. */
    fun set(p: Prefs, k: LimitKind, value: Double?): Prefs {
        val v = value?.coerceIn(RANGES.getValue(k))
        return when (k) {
            LimitKind.WIND -> p.copy(limWindKmh = v)
            LimitKind.GUST -> p.copy(limGustKmh = v)
            LimitKind.SPREAD -> p.copy(limSpreadKmh = v)
            LimitKind.WIND_ALOFT -> p.copy(limWindAloftKmh = v)
            LimitKind.THERMALS -> p.copy(limThermals = v?.roundToInt())
            LimitKind.BASE -> p.copy(limBaseM = v)
            LimitKind.RAIN -> p.copy(limRainPct = v)
        }
    }

    /** Every limit back to the defaults. */
    fun reset(p: Prefs): Prefs = LimitKind.entries.fold(p) { acc, k -> set(acc, k, null) }

    /** "Defaults for EN-B" or "3 set by you, the rest EN-B defaults". */
    fun summary(l: Limits): String = when (val n = l.setByMe.size) {
        0 -> tr("Defaults for {0} wings", l.cert.label)
        LimitKind.entries.size -> tr("All set by you")
        else -> tr("{0} set by you, the rest {1} defaults", n, l.cert.label)
    }
}
