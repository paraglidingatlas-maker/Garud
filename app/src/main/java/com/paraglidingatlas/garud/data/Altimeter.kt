package com.paraglidingatlas.garud.data

import org.json.JSONObject
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

// Wave 6, 6.4: the altimeter setting. Pure maths, no Android, so every rule can be tested.

/** How the height the pilot sees is set. */
enum class AltMode(val label: String) {
    /** Barometric height anchored to the averaged GPS height (default). */
    AUTO(tr("Auto")),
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
    val takeoffLon: Double? = null,
    /** When the QNH was typed or fetched, epoch ms; 0 when not known (review fix: an old QNH is not flown on). */
    val qnhAtMs: Long = 0L
) {
    companion object {
        fun of(p: Prefs) = AltSetup(p.altMode, p.qnhHpa, p.takeoffHeightM, p.takeoffLat, p.takeoffLon, p.qnhAtMs)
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
        return if (nowMs - atMs > QNH_OLD_MS) tr("old ({0})", t) else "$t old"
    }

    fun isOld(atMs: Long, nowMs: Long) = atMs <= 0 || nowMs - atMs > QNH_OLD_MS

    /**
     * The take-off height is for the place where the recording is ([lat], [lon]): within [APPLIES_M] of the place it
     * was saved with. Review fix: a height with no place never applies (it would be used at every site for good).
     */
    fun takeoffApplies(s: AltSetup, lat: Double, lon: Double): Boolean {
        val tl = s.takeoffLat; val tn = s.takeoffLon
        if (s.takeoffM == null || tl == null || tn == null) return false
        return Stats.haversine(tl, tn, lat, lon) <= APPLIES_M
    }

    /**
     * Review fix: a typed take-off height, saved with where the phone is now ([here], lat and lon), so the 1 km rule
     * applies; null when there is no position yet (then it is not saved: the screen says why).
     */
    fun typedTakeoff(p: Prefs, heightM: Double, here: DoubleArray?): Prefs? {
        if (here == null || here.size < 2 || heightM !in HEIGHT_RANGE) return null
        return p.copy(takeoffHeightM = heightM, takeoffName = "", takeoffLat = here[0], takeoffLon = here[1])
    }

    /**
     * Review fix: the QNH is too old to fly on, so the height falls back to Auto (display and the safety maths).
     * One limit everywhere: older than [QNH_OLD_MS] (6 h), or of unknown age. Judged on the ground up to take-off and
     * kept once airborne, so the height never jumps in the air.
     */
    fun qnhTooOld(s: AltSetup, nowMs: Long): Boolean = s.mode == AltMode.QNH && isOld(s.qnhAtMs, nowMs)

    /** The in-flight label when an old QNH was set aside for Auto. */
    val QNH_OLD_LABEL: String get() = tr("QNH old")

    /** The nearest of [known] within [NEAR_M] of here, or null. */
    fun nearest(lat: Double, lon: Double, known: List<KnownHeight>): KnownHeight? =
        known.filter { it.altM.isFinite() }
            .map { it to Stats.haversine(lat, lon, it.lat, it.lon) }
            .filter { it.second <= NEAR_M }
            .minByOrNull { it.second }?.first

    /** One line for the pre-flight check and the settings: "QNH 1009, 2 h old", "Auto: set from GPS on the ground". */
    fun describe(s: AltSetup, qnhAtMs: Long, nowMs: Long, takeoffName: String, hasBarometer: Boolean): String {
        if (!hasBarometer) return tr("No barometer: GPS height")
        return when (s.mode) {
            AltMode.AUTO -> tr("Auto: set from GPS on the ground")
            AltMode.QNH -> "QNH ${hpa(s.qnhHpa)}" + age(qnhAtMs, nowMs).let { if (it.isEmpty()) "" else ", $it" }
            AltMode.TAKEOFF -> s.takeoffM?.let { tr("Take-off {0} m", it.roundToInt()) + (if (takeoffName.isNotBlank()) " ($takeoffName)" else "") }
                ?: tr("No take-off height set: Auto")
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
    /** Review fix: QNH mode with an old QNH: Auto is used instead, labelled [Altimeter.QNH_OLD_LABEL]. */
    private var qnhOld = false

    fun reset(s: AltSetup = AltSetup()) {
        anchor.reset(); toQnh = null; flown = false; setup = s; toApplies = false; qnhOld = false
    }

    val anchored: Boolean get() = anchor.complete

    /**
     * One fix. [gpsM]: GPS height (ellipsoid), null when the fix has none. [geoidM]: ellipsoid minus sea level here,
     * null when not known. [baroM]: pressure altitude now, null without a barometer.
     */
    fun onFix(tMs: Long, lat: Double, lon: Double, gpsM: Double?, vAccM: Float?, baroM: Double?, geoidM: Double?,
              onGround: Boolean, s: AltSetup): AltReading? {
        if (s != setup) {
            if (s.mode != setup.mode || s.takeoffM != setup.takeoffM) toQnh = null
            // The pilot's own new QNH (or mode) counts at once, also in the air.
            val qnhChanged = s.mode != setup.mode || s.qnhHpa != setup.qnhHpa || s.qnhAtMs != setup.qnhAtMs
            setup = s
            if (qnhChanged) qnhOld = Altimeter.qnhTooOld(s, tMs)
        }
        update(tMs, lat, lon, gpsM, vAccM, baroM, onGround)
        return reading(gpsM, baroM, geoidM)
    }

    /** Feeds a sample without reading (a resumed recording's flight so far). */
    fun update(tMs: Long, lat: Double, lon: Double, gpsM: Double?, vAccM: Float?, baroM: Double?, onGround: Boolean) {
        if (!onGround) flown = true
        anchor.add(tMs, gpsM, vAccM, baroM, onGround)
        if (!flown) qnhOld = Altimeter.qnhTooOld(setup, tMs)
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
            AltMode.QNH -> if (!qnhOld) return AltReading(Altimeter.heightFromStd(baroM, setup.qnhHpa), AltMode.QNH.label, true, setup.qnhHpa)
            AltMode.TAKEOFF -> toQnh?.let { q -> return AltReading(Altimeter.heightFromStd(baroM, q), AltMode.TAKEOFF.label, true, q) }
            AltMode.AUTO -> {}
        }
        val off = anchor.offset
        val h = if (off != null) baroM + off - (geoidM ?: 0.0) else gpsMsl ?: return null
        val msl = geoidM != null
        // The QNH only when the height is above sea level; an ellipsoid height would give a wrong one.
        val label = if (setup.mode == AltMode.QNH && qnhOld) Altimeter.QNH_OLD_LABEL else AltMode.AUTO.label
        return AltReading(h, label, msl, if (msl && off != null) Altimeter.qnhFromStd(baroM, h) else null)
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

/**
 * Review fix: the geoid (ellipsoid minus sea level) per quarter degree, looked up once per cell by [lookup] on
 * [execute] (off the recorder's thread). While a new cell is being looked up, or where it has no value, the last known
 * value is given instead of null, so the height does not jump by the geoid (tens of metres) at each cell crossing.
 * Neighbouring cells differ by a metre or two at most. Cheap: one map read a fix.
 */
class GeoidCache(
    private val lookup: (Double, Double) -> Double?,
    private val execute: (Runnable) -> Unit
) {
    /** NaN where the lookup had no value. */
    private val cells = java.util.concurrent.ConcurrentHashMap<Long, Double>()
    private val pending = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()
    /** The last value given, and its cell's row and column: reused only from a neighbouring cell. */
    @Volatile private var last: DoubleArray? = null

    fun get(lat: Double, lon: Double): Double? {
        val row = kotlin.math.floor(lat * 4).toLong(); val col = kotlin.math.floor(lon * 4).toLong()
        val cell = row * 10_000 + col
        val v = cells[cell]
        if (v != null && !v.isNaN()) { last = doubleArrayOf(v, row.toDouble(), col.toDouble()); return v }
        if (v == null && pending.add(cell)) execute(Runnable {
            val off = try { lookup(lat, lon) } catch (_: Exception) { null }
            cells[cell] = off?.takeIf { it.isFinite() } ?: Double.NaN
            pending.remove(cell)
        })
        val l = last ?: return null
        return if (kotlin.math.abs(l[1] - row) <= 1 && kotlin.math.abs(l[2] - col) <= 1) l[0] else null
    }
}
