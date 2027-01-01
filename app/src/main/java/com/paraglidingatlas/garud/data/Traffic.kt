package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.l10n.tr
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

// Step 15: other aircraft, as a FLARM or FANET device the pilot carries reports them over Bluetooth. Pure, no Android.
// The sentences are those of FLARM's data port specification (FTD-012): $PFLAA for each aircraft heard, $PFLAU for
// the device's own state and its most urgent alarm. The device does the radio work, in both directions: the phone
// only reads what it says.

/** What kind of aircraft, by the one hex digit of the specification. */
enum class AircraftKind(val code: Int) {
    UNKNOWN(0), GLIDER(1), TOW_PLANE(2), HELICOPTER(3), SKYDIVER(4), DROP_PLANE(5), HANG_GLIDER(6), PARAGLIDER(7),
    PLANE(8), JET(9), BALLOON(0xB), AIRSHIP(0xC), DRONE(0xD), OBSTACLE(0xF);

    val label: String
        get() = when (this) {
            UNKNOWN -> tr("Aircraft") // 0 and E are reserved, A is "unknown"
            GLIDER -> tr("Glider")
            TOW_PLANE -> tr("Tow plane")
            HELICOPTER -> tr("Helicopter")
            SKYDIVER -> tr("Skydiver")
            DROP_PLANE -> tr("Drop plane")
            HANG_GLIDER -> tr("Hang glider")
            PARAGLIDER -> tr("Paraglider")
            PLANE -> tr("Plane")
            JET -> tr("Jet")
            BALLOON -> tr("Balloon")
            AIRSHIP -> tr("Airship")
            DRONE -> tr("Drone")
            OBSTACLE -> tr("Obstacle")
        }

    /** Slow and likely to share a thermal with a paraglider. */
    val freeFlight: Boolean get() = this == PARAGLIDER || this == HANG_GLIDER

    companion object {
        fun of(code: Int?): AircraftKind = entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}

/**
 * One $PFLAA sentence: an aircraft as the device sees it, relative to the device. [eastM] is null for an aircraft
 * heard without a position (a transponder only): [northM] is then the estimated distance and the direction unknown.
 */
data class FlarmTarget(
    /** 0 none, 1 low, 2 important, 3 urgent: the device's own collision forecast. */
    val alarm: Int,
    val northM: Double,
    val eastM: Double?,
    /** Metres above (positive) or below the device. */
    val aboveM: Double,
    /** 0 random, 1 ICAO, 2 FLARM, 3 other (FANET devices use their own). */
    val idType: Int?,
    /** Six hex digits; may be empty when the aircraft asked not to be identified. */
    val id: String,
    val trackDeg: Int?,
    val speedMs: Double?,
    val climbMs: Double?,
    val kind: AircraftKind,
    /** The aircraft asked not to be tracked: shown, but never kept or named. */
    val noTrack: Boolean = false
) {
    val directional: Boolean get() = eastM != null
    val distM: Double get() = if (eastM == null) northM else hypot(northM, eastM)
    /** Bearing from the device, degrees from north; null without a position. */
    val bearingDeg: Double? get() = eastM?.let { (Math.toDegrees(atan2(it, northM)) + 360) % 360 }
}

/** One $PFLAU sentence: the device's state and the one alarm that matters most now. */
data class FlarmStatus(
    /** Aircraft the device hears. */
    val rx: Int,
    /** The device is transmitting. */
    val tx: Boolean,
    /** 0 no GPS, 1 fix on the ground, 2 fix in the air. */
    val gps: Int,
    val powerOk: Boolean,
    /** 0 none, 1 low, 2 important, 3 urgent. */
    val alarm: Int,
    /** Degrees right (positive) or left of the device's own track; null when there is nothing to point at. */
    val relBearingDeg: Int?,
    /** A hex value: 0 nothing, 2 aircraft, 3 obstacle, 4 traffic advisory, 0x10 and above an alert zone (a drop zone and the like). */
    val alarmType: Int,
    val aboveM: Double?,
    val distM: Double?,
    val id: String = ""
)

/** The device's own position, from its $GPGGA / $GNGGA sentence: what the relative positions are measured from. */
data class FlarmOwn(val lat: Double, val lon: Double, val altM: Double?)

object FlarmNmea {
    sealed interface Sentence
    data class Aircraft(val target: FlarmTarget) : Sentence
    data class Status(val status: FlarmStatus) : Sentence
    data class Own(val own: FlarmOwn) : Sentence

    /** Reads one line; null for anything else, a bad checksum or values out of the specification's ranges. */
    fun parse(raw: String): Sentence? {
        val line = raw.trim()
        if (line.length < 7 || line.length > 200 || line[0] != '$') return null
        val star = line.lastIndexOf('*')
        val body = if (star >= 0) {
            val sum = line.substring(star + 1)
            if (sum.length != 2) return null
            val want = sum.toIntOrNull(16) ?: return null
            val b = line.substring(1, star)
            var x = 0
            for (ch in b) x = x xor ch.code
            if (x and 0xFF != want) return null
            b
        } else line.substring(1)
        val f = body.split(',')
        return when {
            f[0] == "PFLAA" -> aircraft(f)
            f[0] == "PFLAU" -> status(f)
            f[0].length == 5 && f[0].endsWith("GGA") -> own(f)
            else -> null
        }
    }

    private fun int(f: List<String>, i: Int): Int? = f.getOrNull(i)?.trim()?.takeIf { it.isNotEmpty() }?.toIntOrNull()
    private fun num(f: List<String>, i: Int): Double? = f.getOrNull(i)?.trim()?.takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.takeIf { it.isFinite() }

    /** Six hex digits, upper case; anything after "!" (a call sign some devices add) is dropped. */
    private fun id(s: String?): String {
        val v = s?.trim()?.substringBefore('!')?.uppercase() ?: return ""
        return if (v.length in 1..6 && v.all { it in '0'..'9' || it in 'A'..'F' }) v.padStart(6, '0') else ""
    }

    /** $PFLAA,AlarmLevel,RelativeNorth,RelativeEast,RelativeVertical,IDType,ID,Track,TurnRate,GroundSpeed,ClimbRate,AcftType[,NoTrack[,Source,RSSI]] */
    private fun aircraft(f: List<String>): Sentence? {
        if (f.size < 12) return null
        val alarm = int(f, 1)?.takeIf { it in 0..3 } ?: return null
        val north = num(f, 2)?.takeIf { it in -20_000_000.0..20_000_000.0 } ?: return null
        val east = num(f, 3)?.takeIf { it in -20_000_000.0..20_000_000.0 }
        val above = num(f, 4)?.takeIf { it in -32_768.0..32_767.0 } ?: return null
        val kind = AircraftKind.of(f[11].trim().toIntOrNull(16))
        return Aircraft(FlarmTarget(
            alarm, north, east, above, int(f, 5)?.takeIf { it in 0..3 }, id(f[6]),
            if (east == null) null else int(f, 7)?.takeIf { it in 0..359 },
            num(f, 9)?.takeIf { it in 0.0..32_767.0 }, num(f, 10)?.takeIf { it in -32.7..32.7 },
            kind, noTrack = int(f, 12) == 1))
    }

    /** $PFLAU,RX,TX,GPS,Power,AlarmLevel,RelativeBearing,AlarmType,RelativeVertical,RelativeDistance[,ID] */
    private fun status(f: List<String>): Sentence? {
        if (f.size < 10) return null
        val rx = int(f, 1)?.takeIf { it in 0..99 } ?: return null
        val gps = int(f, 3)?.takeIf { it in 0..2 } ?: return null
        val alarm = int(f, 5)?.takeIf { it in 0..3 } ?: return null
        return Status(FlarmStatus(
            rx, int(f, 2) == 1, gps, int(f, 4) == 1, alarm, int(f, 6)?.takeIf { it in -180..180 },
f[7].trim().toIntOrNull(16) ?: 0, num(f, 8)?.takeIf { it in -32_768.0..32_767.0 }, num(f, 9)?.takeIf { it >= 0 }, id(f.getOrNull(10))))
    }

    /** $GPGGA,time,ddmm.mmmm,N,dddmm.mmmm,E,quality,sats,hdop,altitude,M,... */
    private fun own(f: List<String>): Sentence? {
        if (f.size < 10 || (int(f, 6) ?: 0) == 0) return null
        val lat = degrees(f[2], f[3], 2) ?: return null
        val lon = degrees(f[4], f[5], 3) ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return Own(FlarmOwn(lat, lon, num(f, 9)?.takeIf { it in -500.0..15_000.0 }))
    }

    private fun degrees(v: String, side: String, whole: Int): Double? {
        val dot = v.indexOf('.').let { if (it < 0) v.length else it }
        if (dot < whole + 2) return null
        val d = v.substring(0, dot - 2).toIntOrNull() ?: return null
        val m = v.substring(dot - 2).toDoubleOrNull() ?: return null
        val x = d + m / 60
        return when (side.trim()) { "N", "E" -> x; "S", "W" -> -x; else -> null }
    }
}

/** An aircraft on Garud's list: where it was when last heard. [lat] null for one heard without a position. */
data class TrafficItem(
    val key: String,
    val target: FlarmTarget,
    val lat: Double?,
    val lon: Double?,
    /** Height above sea level as far as the device's own height is known. */
    val altM: Double?,
    val heardMs: Long
) {
    fun ageMs(nowMs: Long) = nowMs - heardMs
}

/** The list and the device's state at one moment, for the screens. */
data class TrafficNow(
    val items: List<TrafficItem> = emptyList(),
    val status: FlarmStatus? = null,
    val statusMs: Long = 0,
    /** Traffic sentences were heard in the last [Traffic.LINK_MS]: the device is one that reports traffic. */
    val linked: Boolean = false
) {
    /** The closest aircraft with a position, else the closest without. */
    val nearest: TrafficItem? get() = items.filter { it.target.directional }.minByOrNull { it.target.distM } ?: items.minByOrNull { it.target.distM }
}

/**
 * Keeps the aircraft heard, each for [Traffic.GONE_MS] after its last sentence. Relative positions are turned into
 * places on the map from the device's own position (its GGA sentence), else from the phone's fix given by the caller.
 */
class TrafficList {
    private val items = LinkedHashMap<String, TrafficItem>()
    private var own: FlarmOwn? = null
    private var ownMs = 0L
    private var status: FlarmStatus? = null
    private var statusMs = 0L
    private var heardMs = 0L

    fun clear() { items.clear(); own = null; ownMs = 0; status = null; statusMs = 0; heardMs = 0 }

    /** Takes one sentence. [phone] is the phone's own fix, used when the device sends no position of its own. */
    fun on(s: FlarmNmea.Sentence, nowMs: Long, phone: FlarmOwn? = null) {
        when (s) {
            is FlarmNmea.Own -> { own = s.own; ownMs = nowMs }
            is FlarmNmea.Status -> { status = s.status; statusMs = nowMs; heardMs = nowMs }
            is FlarmNmea.Aircraft -> {
                heardMs = nowMs
                val t = s.target
                if (t.kind == AircraftKind.OBSTACLE) return
                val from = own?.takeIf { nowMs - ownMs < Traffic.OWN_FRESH_MS } ?: phone
                val east = t.eastM
                val place = if (from != null && east != null) Traffic.offset(from.lat, from.lon, t.northM, east) else null
                // Without an identity, one entry per direction: the same aircraft a second later falls into the same cell.
                val key = t.id.ifEmpty { "?" + (t.northM / 300).roundToInt() + "/" + ((east ?: 0.0) / 300).roundToInt() }
                items[key] = TrafficItem(key, t, place?.first, place?.second, from?.altM?.let { it + t.aboveM }, nowMs)
            }
        }
    }

    /** The list now, oldest entries dropped, nearest first. */
    fun now(nowMs: Long): TrafficNow {
        items.values.removeAll { nowMs - it.heardMs > Traffic.GONE_MS }
        val st = status?.takeIf { nowMs - statusMs < Traffic.STATUS_FRESH_MS }
        return TrafficNow(items.values.sortedBy { it.target.distM }, st, if (st != null) statusMs else 0, heardMs != 0L && nowMs - heardMs < Traffic.LINK_MS)
    }
}

object Traffic {
    /** An aircraft not heard for this long leaves the list. FANET gliders report every few seconds, not every second. */
    const val GONE_MS = 30_000L
    /** Drawn paler once this old. */
    const val STALE_MS = 10_000L
    const val OWN_FRESH_MS = 5_000L
    const val STATUS_FRESH_MS = 5_000L
    const val LINK_MS = 15_000L
    /** Shown on the map and counted in the box within this distance. */
    const val SHOW_M = 30_000.0

    /** The place [northM], [eastM] metres from a point: flat-earth, good to a metre over the few kilometres radio reaches. */
    fun offset(lat: Double, lon: Double, northM: Double, eastM: Double): Pair<Double, Double> {
        val dLat = northM / 111_320.0
        val dLon = eastM / (111_320.0 * cos(lat * PI / 180).coerceAtLeast(0.01))
        return (lat + dLat) to (lon + dLon)
    }

    /** The clock position, 1 to 12, of something [relDeg] degrees right of straight ahead. */
    fun clock(relDeg: Double): Int {
        val h = (((relDeg % 360 + 360) % 360) / 30).roundToInt() % 12
        return if (h == 0) 12 else h
    }

    /** "above", "below" or "same height", from the height difference. */
    fun heightWord(aboveM: Double?): String = when {
        aboveM == null -> ""
        aboveM > 60 -> tr("above")
        aboveM < -60 -> tr("below")
        else -> tr("same height")
    }

    /** What is said for the device's alarm: "Traffic, 2 o'clock, above". Short, so it can be said again. */
    fun spoken(s: FlarmStatus): String {
        val what = if (s.alarmType == 3) tr("Obstacle") else tr("Traffic")
        val h = heightWord(s.aboveM)
        val b = s.relBearingDeg
        return when {
            b != null && h.isNotEmpty() -> tr("{0}, {1} o'clock, {2}", what, clock(b.toDouble()), h)
            b != null -> tr("{0}, {1} o'clock", what, clock(b.toDouble()))
            else -> what
        }
    }
}

/**
 * Decides when the device's alarm is said: at once when the level rises, again every [REPEAT_MS] while it stays up.
 * Only real alarms (levels 1 to 3 for an aircraft or an obstacle), never a plain "traffic nearby" advisory: gliders in
 * the same thermal would otherwise talk without end.
 */
class TrafficWarner {
    private var lastLevel = 0
    private var saidMs = 0L

    fun shouldWarn(s: FlarmStatus?, nowMs: Long): Boolean {
        val level = if (s != null && (s.alarmType == 2 || s.alarmType == 3)) s.alarm else 0
        val rising = level > lastLevel
        lastLevel = level
        if (level == 0) return false
        if (rising || nowMs - saidMs >= REPEAT_MS) { saidMs = nowMs; return true }
        return false
    }

    companion object { const val REPEAT_MS = 8_000L }
}
