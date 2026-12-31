package com.paraglidingatlas.garud.game

import com.paraglidingatlas.garud.data.LimitKind
import com.paraglidingatlas.garud.data.Limits
import com.paraglidingatlas.garud.data.WeatherThermals
import com.paraglidingatlas.garud.l10n.tr

/** G0: the pilot's stage for the game (03, section 1.1). [key] is the value kept in `Prefs.pilotLevel`. */
enum class PilotStage(val key: String, val label: String) {
    STUDENT("student", tr("Student")),
    NEW("new", tr("New pilot")),
    CLUB("club", tr("Club pilot")),
    XC("xc", tr("Cross-country pilot")),
    COMP("comp", tr("Competition pilot"));

    companion object {
        fun of(key: String?): PilotStage? = entries.firstOrNull { it.key == key }
    }
}

/**
 * G0: the stage and its ceiling. For the game's verdict only, limits are never looser than the stage ceiling
 * (decision 3): student, new and club pilots USHPA P2, cross-country and competition pilots USHPA P3, in km/h. Wind
 * aloft, cloud base and rain: the pilot's own limit only.
 */
object Stage {
    /** Worked out from the logbook: cross-country at 90 flights and 20 hours (imports included, samples not). */
    const val XC_FLIGHTS = 90
    const val XC_HOURS = 20.0

    val P2: Map<LimitKind, Double> = mapOf(
        LimitKind.WIND to 19.0, LimitKind.GUST to 24.0, LimitKind.SPREAD to 8.0,
        LimitKind.THERMALS to WeatherThermals.WEAK.ordinal.toDouble()
    )
    val P3: Map<LimitKind, Double> = mapOf(
        LimitKind.WIND to 24.0, LimitKind.GUST to 29.0, LimitKind.SPREAD to 15.0,
        LimitKind.THERMALS to WeatherThermals.MODERATE.ordinal.toDouble()
    )

    /** The stage the pilot picked, else from the logbook. */
    fun of(picked: String, flights: Int, hours: Double): PilotStage =
        PilotStage.of(picked) ?: fromLogbook(flights, hours)

    fun fromLogbook(flights: Int, hours: Double): PilotStage =
        if (flights >= XC_FLIGHTS && hours >= XC_HOURS) PilotStage.XC else PilotStage.NEW

    /**
     * Review fix: the stage the game judges a take-off at [takeoffMs] with. A picked cross-country or competition stage
     * counts only when the logbook before that take-off (imports included, samples not) shows [XC_FLIGHTS] flights
     * and [XC_HOURS] hours; otherwise the new pilot's ceiling. Student, new and club stay as picked; nothing picked is
     * worked out from the same logbook. [flightsBefore]: (take-off time, airtime in seconds) of every real flight.
     */
    fun forTakeoff(picked: String, flightsBefore: List<Pair<Long, Long>>, takeoffMs: Long): PilotStage {
        val before = flightsBefore.filter { it.first < takeoffMs }
        val earned = fromLogbook(before.size, before.sumOf { it.second } / 3600.0)
        return when (val p = PilotStage.of(picked)) {
            null -> earned
            PilotStage.XC, PilotStage.COMP -> if (earned == PilotStage.XC) p else PilotStage.NEW
            else -> p
        }
    }

    fun ceiling(stage: PilotStage): Map<LimitKind, Double> = when (stage) {
        PilotStage.STUDENT, PilotStage.NEW, PilotStage.CLUB -> P2
        PilotStage.XC, PilotStage.COMP -> P3
    }

    /** Each limit no looser than the ceiling (all the ceiling's kinds are maximums). */
    fun clamp(limits: Limits, stage: PilotStage): Limits {
        val c = ceiling(stage)
        return limits.copy(values = limits.values.mapValues { (k, v) -> c[k]?.let { minOf(v, it) } ?: v })
    }
}
