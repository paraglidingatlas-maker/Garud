package com.paraglidingatlas.garud.data

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import com.paraglidingatlas.garud.l10n.tr

// Wave 6, 6.2: the thermal assistant. Pure, so it can be tested on invented circles.

/** One fix the in-flight screen keeps for the assistant. [vario] in m/s as the vario showed it. */
data class AssistFix(val t: Long, val lat: Double, val lon: Double, val vario: Float)

/** One point of the drawing: metres east ([x]) and north ([y]) of the glider now, in the air's frame. */
data class AssistPoint(val x: Double, val y: Double, val climb: Double)

/**
 * What the assistant draws: the recent fixes around the glider (at 0, 0) with the wind drift taken out, and the
 * likely core when at least one full circle was flown. [coreX], [coreY] are metres east and north of the glider.
 */
data class AssistView(
    val points: List<AssistPoint>,
    val coreX: Double?,
    val coreY: Double?,
    /** Full turns found in the window. */
    val circles: Int,
    /** False when no wind was known, so the drift could not be taken out. */
    val driftCorrected: Boolean
) {
    val coreDistM: Double? get() = if (coreX != null && coreY != null) hypot(coreX, coreY) else null
    /** Bearing from the glider to the core, degrees from north. */
    val coreBearingDeg: Double? get() = if (coreX != null && coreY != null) (toDegrees(atan2(coreX, coreY)) + 360) % 360 else null
}

/** When the assistant takes the vario ring's place on the Thermal page (a setting). */
enum class AssistMode(val key: String, val label: String) {
    CIRCLING("circling", tr("Opens when circling")), ALWAYS("always", tr("Always on the Thermal page")), OFF("off", tr("Off"));

    companion object {
        fun of(key: String?): AssistMode = entries.firstOrNull { it.key == key } ?: CIRCLING
    }
}

object ThermalAssist {
    /** About the last full circle or two. */
    const val WINDOW_MS = 60_000L
    /** Fewer fixes than this in the window: nothing drawn. */
    const val MIN_FIXES = 12
    /** The ring comes back after this long gliding. */
    const val CLOSE_AFTER_MS = 20_000L

    /**
     * The drawing for the fixes in the last [WINDOW_MS] of [fixes] (time order), with the air moving [windEast] and
     * [windNorth] m/s (null: no wind known, no drift correction). The core comes from the same circle fit the debrief
     * uses ([Circles.analyse]), on this short window only, so the debrief's results do not change.
     */
    fun view(fixes: List<AssistFix>, windEast: Double?, windNorth: Double?, hasBarometer: Boolean): AssistView? {
        if (fixes.isEmpty()) return null
        val end = fixes.last().t
        val recent = fixes.filter { it.t >= end - WINDOW_MS }
        if (recent.size < MIN_FIXES) return null
        val samples = recent.map {
            Sample(it.t, it.lat, it.lon, 0.0, if (hasBarometer) 0.0 else null, 0f, it.vario, null)
        }
        val corrected = windEast != null && windNorth != null
        val a = Circles.analyse(samples, samples.indices, windEast ?: 0.0, windNorth ?: 0.0) ?: return null
        val lx = a.xs.last(); val ly = a.ys.last()
        val pts = a.xs.indices.map { AssistPoint(a.xs[it] - lx, a.ys[it] - ly, a.climbs[it]) }
        // The newest circles say most about where the core is now: the last two at most.
        val use = a.circles.takeLast(2)
        val cx = if (use.isEmpty()) null else use.map { it.coreX }.average() - lx
        val cy = if (use.isEmpty()) null else use.map { it.coreY }.average() - ly
        return AssistView(pts, cx, cy, a.circles.size, corrected)
    }

    /**
     * Whether the assistant shows on the Thermal page now. [lastClimbingMs]: the latest fix time the event detector
     * said CLIMBING (thermal), or null if not this flight.
     */
    fun shows(mode: AssistMode, phase: FlightPhase, lastClimbingMs: Long?, nowMs: Long): Boolean = when (mode) {
        AssistMode.OFF -> false
        AssistMode.ALWAYS -> true
        AssistMode.CIRCLING -> phase == FlightPhase.CLIMBING ||
            (phase != FlightPhase.ON_GROUND && lastClimbingMs != null && nowMs - lastClimbingMs < CLOSE_AFTER_MS)
    }

    /**
     * A point in screen terms (x right, y up, metres): north up leaves it as it is; track up turns the drawing so the
     * direction of travel [trackDeg] points up.
     */
    fun toScreen(x: Double, y: Double, trackDeg: Double?, northUp: Boolean): Pair<Double, Double> {
        if (northUp || trackDeg == null) return x to y
        val t = toRadians(trackDeg)
        return (x * cos(t) - y * sin(t)) to (x * sin(t) + y * cos(t))
    }

    /** "Core 40 m north-west", "Core within 10 m", or "No full circle yet". [height] formats metres in the pilot's unit. */
    fun coreLine(v: AssistView?, height: (Double) -> String): String {
        val d = v?.coreDistM ?: return tr("No full circle yet")
        if (d < 10.0) return tr("Core within {0}", height(10.0))
        val rounded = if (d < 100) kotlin.math.round(d / 5.0) * 5.0 else kotlin.math.round(d / 10.0) * 10.0
        return tr("Core {0} {1}", height(rounded), compassWords(v.coreBearingDeg ?: 0.0))
    }

    /** The eight compass points in words: "north-west". */
    fun compassWords(deg: Double): String = when (compass(deg)) {
        "N" -> "north"; "NE" -> "north-east"; "E" -> "east"; "SE" -> "south-east"
        "S" -> "south"; "SW" -> "south-west"; "W" -> "west"; else -> "north-west"
    }
}
