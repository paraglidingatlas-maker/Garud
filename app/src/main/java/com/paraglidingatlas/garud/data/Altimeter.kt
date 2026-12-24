package com.paraglidingatlas.garud.data

import org.json.JSONObject
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

// Wave 6, 6.4: the altimeter setting. Pure maths, no Android, so every rule can be tested.

/** How the height the pilot sees is set. */
enum class AltMode(val label: String) {
    /** Barometric height anchored to the averaged GPS height (default). */
    AUTO("Auto"),
    /** Barometric height on a typed or downloaded QNH. */
    QNH("QNH"),
    /** Barometric height set to the take-off's known height before take-off. */
    TAKEOFF("TO")
}

/** A place with a known height above sea level, to set the take-off height from. */
data class KnownHeight(val name: String, val lat: Double, val lon: Double, val altM: Double)

/** What the altimeter shows now. */
data class AltReading(
    /** Height above sea level (or above the ellipsoid when [msl] is false), m. */
    val heightM: Double,
    /** "Auto", "QNH", "TO" or "GPS" (no barometer). */
    val label: String,
    /** True when [heightM] is above mean sea level; false when it is still in GPS's ellipsoid frame. */
    val msl: Boolean,
    /** The QNH this height amounts to, hPa; null without a barometer. For flight levels and the screens. */
    val qnhHpa: Double?
)

/** The pilot's altimeter choices, read from [Prefs]. */
data class AltSetup(
    val mode: AltMode = AltMode.AUTO,
    val qnhHpa: Double = Altimeter.STD_HPA,
    val takeoffM: Double? = null,
    val takeoffLat: Double? = null,
    val takeoffLon: Double? = null
) {
    companion object {
        fun of(p: Prefs) = AltSetup(p.altMode, p.qnhHpa, p.takeoffHeightM, p.takeoffLat, p.takeoffLon)
    }
}

object Altimeter {
    /** The standard atmosphere's sea level pressure, hPa. The IGC pressure altitude always uses it. */
    const val STD_HPA = 1013.25
    /** The same constants as Android's SensorManager.getAltitude, so the phone's heights and these agree. */
    private const val K = 44330.0
    private const val E = 5.255

    /** QNH values the app accepts, hPa. */
    val QNH_RANGE = 900.0..1080.0
    /** Take-off heights the app accepts, m. */
    val HEIGHT_RANGE = -450.0..9000.0
    /** A QNH older than this shows "old". */
    const val QNH_OLD_MS = 6 * 3_600_000L
    /** A known height counts as the take-off's when it is this close. */
    const val NEAR_M = 500.0
    /** A take-off height with a place is used only when the recording starts this close to it. */
    const val APPLIES_M = 1000.0

    /** Height for pressure [hPa] on the QNH [qnh] (the standard atmosphere's shape). */
    fun height(hPa: Double, qnh: Double): Double = K * (1 - (hPa / qnh).pow(1 / E))

    /** Pressure at height [m] on the QNH [qnh], hPa. */
    fun pressure(m: Double, qnh: Double): Double = qnh * (1 - m / K).pow(E)

    /** Pressure altitude (standard atmosphere) for pressure [hPa]. */
    fun stdAlt(hPa: Double): Double = height(hPa, STD_HPA)

    /** Height for the pressure altitude [stdM] on the QNH [qnh]. */
    fun heightFromStd(stdM: Double, qnh: Double): Double = height(pressure(stdM, STD_HPA), qnh)

    /** The QNH that puts pressure [hPa] at height [m]. */
    fun qnhFor(hPa: Double, m: Double): Double = hPa / (1 - m / K).pow(E)

    /** The QNH that puts pressure altitude [stdM] at height [m]. */
    fun qnhFromStd(stdM: Double, m: Double): Double = qnhFor(pressure(stdM, STD_HPA), m)

    /** "1009" (whole hPa), as altimeters show it. */
    fun hpa(q: Double): String = q.roundToInt().toString()

    /** "2 h old", "35 min old", "old (8 h)"; "" when the time is not known. */
    fun age(atMs: Long, nowMs: Long): String {
        if (atMs <= 0) return ""
        val min = ((nowMs - atMs).coerceAtLeast(0) / 60_000).toInt()
        val t = if (min < 60) "$min min" else "${min / 60} h"
        return if (nowMs - atMs > QNH_OLD_MS) "old ($t)" else "$t old"
    }

    fun isOld(atMs: Long, nowMs: Long) = atMs <= 0 || nowMs - atMs > QNH_OLD_MS

    /** The take-off height is for the place where the recording is ([lat], [lon]); true when it has no place. */
    fun takeoffApplies(s: AltSetup, lat: Double, lon: Double): Boolean {
        val tl = s.takeoffLat; val tn = s.takeoffLon
        if (s.takeoffM == null) return false
        if (tl == null || tn == null) return true
        return Stats.haversine(tl, tn, lat, lon) <= APPLIES_M
    }

    /** The nearest of [known] within [NEAR_M] of here, or null. */
    fun nearest(lat: Double, lon: Double, known: List<KnownHeight>): KnownHeight? =
        known.filter { it.altM.isFinite() }
            .map { it to Stats.haversine(lat, lon, it.lat, it.lon) }
            .filter { it.second <= NEAR_M }
            .minByOrNull { it.second }?.first

    /** One line for the pre-flight check and the settings: "QNH 1009, 2 h old", "Auto: set from GPS on the ground". */
    fun describe(s: AltSetup, qnhAtMs: Long, nowMs: Long, takeoffName: String, hasBarometer: Boolean): String {
        if (!hasBarometer) return "No barometer: GPS height"
        return when (s.mode) {
            AltMode.AUTO -> "Auto: set from GPS on the ground"
            AltMode.QNH -> "QNH ${hpa(s.qnhHpa)}" + age(qnhAtMs, nowMs).let { if (it.isEmpty()) "" else ", $it" }
            AltMode.TAKEOFF -> s.takeoffM?.let { "Take-off ${it.roundToInt()} m" + (if (takeoffName.isNotBlank()) " ($takeoffName)" else "") }
                ?: "No take-off height set: Auto"
        }
    }

    /** Open-Meteo's sea level pressure for one point, now. */
    fun qnhUrl(lat: Double, lon: Double): String =
        "https://api.open-meteo.com/v1/forecast?latitude=${String.format(Locale.US, "%.4f", lat)}" +
            "&longitude=${String.format(Locale.US, "%.4f", lon)}&current=pressure_msl"

    /** The QNH from Open-Meteo's answer, hPa, or null when it is missing or not believable. */
    fun parseQnh(json: String): Double? = try {
        JSONObject(json).optJSONObject("current")?.optDouble("pressure_msl", Double.NaN)?.takeIf { it in QNH_RANGE }
    } catch (_: Exception) { null }
}

/**
 * Auto: the barometric height is anchored to the GPS height averaged over the first [windowMs] of fixes with good
 * vertical accuracy, so it does not jump with GPS noise. It is set again only on the ground (a new full window there);
 * in the air it stays as it is. A recording started in the air (no anchor yet) still anchors once, from its first window.
 * The offset is kept against GPS's own (ellipsoid) height; the geoid is taken off at the output.
 */
class AutoAnchor(
    private val windowMs: Long = 60_000,
    private val minFixes: Int = 20,
    private val maxVAccM: Float = 12f
) {
    /** GPS height minus barometric height, m; null until three good fixes. */
    var offset: Double? = null
        private set
    /** A full window has been averaged. */
    var complete = false
        private set
    private var sum = 0.0
    private var n = 0
    private var firstT = 0L

    fun reset() { offset = null; complete = false; clearWindow() }

    private fun clearWindow() { sum = 0.0; n = 0; firstT = 0L }

    /** [vAccM] null means the phone gives no vertical accuracy: counted as good. */
    fun add(tMs: Long, gpsM: Double?, vAccM: Float?, baroM: Double?, onGround: Boolean) {
        if (!onGround && complete) { clearWindow(); return }
        if (gpsM == null || baroM == null || (vAccM != null && vAccM > maxVAccM)) return
        if (n == 0) firstT = tMs
        sum += gpsM - baroM
        n++
        if (!complete && n >= 3) offset = sum / n
        if (tMs - firstT >= windowMs && n >= minFixes) {
            offset = sum / n
            complete = true
            clearWindow()
        }
    }
}

/**
 * Turns the barometer and GPS into the height the pilot sees, by the pilot's [AltSetup]. Called once a fix, cheap.
 * The IGC pressure altitude is not touched: it stays on the standard atmosphere.
 */
class AltimeterTracker {
    private val anchor = AutoAnchor()
    /** Take-off mode: the QNH set from the take-off's height while on the ground; kept once airborne. */
    private var toQnh: Double? = null
    private var flown = false
    private var setup = AltSetup()
    private var toApplies = false

    fun reset(s: AltSetup = AltSetup()) {
        anchor.reset(); toQnh = null; flown = false; setup = s; toApplies = false
    }

    val anchored: Boolean get() = anchor.complete

    /**
     * One fix. [gpsM]: GPS height (ellipsoid), null when the fix has none. [geoidM]: ellipsoid minus sea level here,
     * null when not known. [baroM]: pressure altitude now, null without a barometer.
     */
    fun onFix(tMs: Long, lat: Double, lon: Double, gpsM: Double?, vAccM: Float?, baroM: Double?, geoidM: Double?,
              onGround: Boolean, s: AltSetup): AltReading? {
        if (s != setup) { if (s.mode != setup.mode || s.takeoffM != setup.takeoffM) toQnh = null; setup = s }
        update(tMs, lat, lon, gpsM, vAccM, baroM, onGround)
        return reading(gpsM, baroM, geoidM)
    }

    /** Feeds a sample without reading (a resumed recording's flight so far). */
    fun update(tMs: Long, lat: Double, lon: Double, gpsM: Double?, vAccM: Float?, baroM: Double?, onGround: Boolean) {
        if (!onGround) flown = true
        anchor.add(tMs, gpsM, vAccM, baroM, onGround)
        if (setup.mode == AltMode.TAKEOFF && !flown) {
            toApplies = Altimeter.takeoffApplies(setup, lat, lon)
            val h = setup.takeoffM
            if (onGround && toApplies && baroM != null && h != null) toQnh = Altimeter.qnhFromStd(baroM, h)
        }
    }

    /** The height for one sample with the calibration as it is now (the take-off point, for back to take-off). */
    fun heightOf(gpsM: Double?, baroM: Double?, geoidM: Double?): Double? = reading(gpsM, baroM, geoidM)?.heightM

    private fun reading(gpsM: Double?, baroM: Double?, geoidM: Double?): AltReading? {
        val gpsMsl = gpsM?.let { it - (geoidM ?: 0.0) }
        if (baroM == null) return gpsMsl?.let { AltReading(it, "GPS", geoidM != null, null) }
        when (setup.mode) {
            AltMode.QNH -> return AltReading(Altimeter.heightFromStd(baroM, setup.qnhHpa), AltMode.QNH.label, true, setup.qnhHpa)
            AltMode.TAKEOFF -> toQnh?.let { q -> return AltReading(Altimeter.heightFromStd(baroM, q), AltMode.TAKEOFF.label, true, q) }
            AltMode.AUTO -> {}
        }
        val off = anchor.offset
        val h = if (off != null) baroM + off - (geoidM ?: 0.0) else gpsMsl ?: return null
        val msl = geoidM != null
        // The QNH only when the height is above sea level; an ellipsoid height would give a wrong one.
        return AltReading(h, AltMode.AUTO.label, msl, if (msl && off != null) Altimeter.qnhFromStd(baroM, h) else null)
    }
}

/**
 * Wave 6, 6.1: keeps the barometric height continuous when it switches between the phone's barometer and a Bluetooth
 * vario (two sensors read a few hPa apart): the new source is shifted to carry on from the last height, moved on by
 * the last climb over the gap. Reset at the start of each recording, so a flight that starts on the vario keeps its
 * pure pressure altitude.
 */
class BaroJoin {
    private var source = -1
    private var lastOut = Double.NaN
    private var lastVario = 0.0
    private var lastMs = 0L
    private val shift = DoubleArray(2)

    @Synchronized
    fun reset() { source = -1; lastOut = Double.NaN; lastVario = 0.0; lastMs = 0L; shift[0] = 0.0; shift[1] = 0.0 }

    /** [src] 0 the phone, 1 the Bluetooth vario. Returns the height to record. */
    @Synchronized
    fun join(altM: Double, vario: Double, src: Int, nowMs: Long): Double {
        val i = src.coerceIn(0, 1)
        if (source != -1 && i != source && !lastOut.isNaN()) {
            val gapS = ((nowMs - lastMs).coerceIn(0, 10_000)) / 1000.0
            shift[i] = lastOut + lastVario * gapS - altM
        }
        source = i
        val out = altM + shift[i]
        lastOut = out; lastVario = vario; lastMs = nowMs
        return out
    }
}
