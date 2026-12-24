package com.paraglidingatlas.garud.record

import com.paraglidingatlas.garud.data.Altimeter

// Wave 6, 6.1: reading what Bluetooth varios send. Pure, no Android.

/**
 * One reading from a vario. [pressurePa] wins over [altitudeM] when both are there: the height is then worked out
 * from the pressure on the standard atmosphere ([stdAltM]). [varioMs] null when the sentence has no climb.
 */
data class VarioReading(
    val pressurePa: Double?,
    val altitudeM: Double?,
    val varioMs: Double?,
    val batteryPct: Int? = null,
    /** The sentence it came from: "LK8EX1", "LXWP0", "PRS", "XCTRC", "POV", "PTAS1". */
    val kind: String
) {
    /** Pressure altitude, m: from the pressure when sent, else the vario's own (barometric) altitude. */
    val stdAltM: Double? get() = pressurePa?.let { Altimeter.stdAlt(it / 100.0) } ?: altitudeM
}

object NmeaVario {
    private val PRESSURE_PA = 20_000.0..110_000.0
    private val ALT_M = -500.0..12_000.0
    private val VARIO_MS = -40.0..40.0

    /** Reads one line; null for anything it does not know, a bad checksum, or values out of range. */
    fun parse(raw: String): VarioReading? {
        val line = raw.trim()
        if (line.isEmpty() || line.length > 200) return null
        if (line.startsWith("PRS ")) return prs(line)
        if (!line.startsWith("$")) return null
        val star = line.lastIndexOf('*')
        val body = if (star >= 0) {
            val sum = line.substring(star + 1).trim()
            if (sum.length != 2) return null
            val want = sum.toIntOrNull(16) ?: return null
            val b = line.substring(1, star)
            if (checksum(b) != want) return null
            b
        } else line.substring(1)
        val f = body.split(',')
        return when (f[0]) {
            "LK8EX1" -> lk8(f)
            "LXWP0" -> lxwp0(f)
            "XCTRC" -> xctrc(f)
            "POV" -> pov(f)
            "PTAS1" -> ptas1(f)
            else -> null
        }
    }

    /** XOR of every character between "$" and "*". */
    fun checksum(body: String): Int {
        var x = 0
        for (ch in body) x = x xor ch.code
        return x and 0xFF
    }

    private fun num(f: List<String>, i: Int): Double? = f.getOrNull(i)?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() }

    private fun pa(v: Double?) = v?.takeIf { it in PRESSURE_PA }
    private fun alt(v: Double?) = v?.takeIf { it in ALT_M }
    private fun vs(v: Double?) = v?.takeIf { it in VARIO_MS }

    /** Only readings with a height: a climb alone cannot feed the altimeter. */
    private fun ok(r: VarioReading) = r.takeIf { it.pressurePa != null || it.altitudeM != null }

    /** $LK8EX1,pressure Pa (999999 none),altitude m (99999 none),vario cm/s (9999 none),temp,battery (1000+% or volts). */
    private fun lk8(f: List<String>): VarioReading? {
        val p = num(f, 1)?.takeIf { it != 999999.0 }
        val a = num(f, 2)?.takeIf { it != 99999.0 }
        val v = num(f, 3)?.takeIf { it != 9999.0 }?.let { it / 100.0 }
        val bat = num(f, 5)?.takeIf { it in 1000.0..1100.0 }?.let { (it - 1000).toInt() }
        return ok(VarioReading(pa(p), alt(a), vs(v), bat, "LK8EX1"))
    }

    /** $LXWP0,logging,IAS,baro altitude m,vario m/s,... */
    private fun lxwp0(f: List<String>) = ok(VarioReading(null, alt(num(f, 3)), vs(num(f, 4)), null, "LXWP0"))

    /** BlueFly: "PRS 17CBA", the pressure in Pa as hex. */
    private fun prs(line: String): VarioReading? {
        val p = line.substring(4).trim().toLongOrNull(16)?.toDouble() ?: return null
        return ok(VarioReading(pa(p), null, null, null, "PRS"))
    }

    /** XC Tracer: $XCTRC,y,m,d,h,m,s,cs,lat,lon,GPS alt,speed,course,climb m/s,,,,raw pressure Pa,battery %. */
    private fun xctrc(f: List<String>): VarioReading? {
        val bat = num(f, 18)?.takeIf { it in 0.0..100.0 }?.toInt()
        return ok(VarioReading(pa(num(f, 17)), null, vs(num(f, 13)), bat, "XCTRC"))
    }

    /** Openvario: $POV,P,1018.35,E,1.2,... key and value pairs; P static pressure hPa, E climb m/s. */
    private fun pov(f: List<String>): VarioReading? {
        var p: Double? = null
        var e: Double? = null
        var i = 1
        while (i + 1 < f.size) {
            when (f[i].trim()) {
                "P" -> p = num(f, i + 1)?.let { it * 100 }
                "E" -> e = num(f, i + 1)
            }
            i += 2
        }
        return ok(VarioReading(pa(p), null, vs(e), null, "POV"))
    }

    /** $PTAS1,climb (knots x10 + 200),average,baro altitude (ft + 2000),TAS. */
    private fun ptas1(f: List<String>): VarioReading? {
        val v = num(f, 1)?.let { (it - 200) / 10 * KNOT }
        val a = num(f, 3)?.let { (it - 2000) * FOOT }
        return ok(VarioReading(null, alt(a), vs(v), null, "PTAS1"))
    }

    private const val KNOT = 0.514444
    private const val FOOT = 0.3048
}

/**
 * Bytes from the vario as they come (BLE packets cut lines anywhere) into whole lines. A "$" starts a new line too,
 * so a lost newline costs only the broken sentence. Lines longer than [maxLen] are dropped as garbage.
 */
class LineBuffer(private val maxLen: Int = 200) {
    private val sb = StringBuilder()
    private var overflow = false

    fun feed(bytes: ByteArray, count: Int = bytes.size): List<String> {
        var out: ArrayList<String>? = null
        for (k in 0 until count) {
            val ch = (bytes[k].toInt() and 0xFF).toChar()
            when {
                ch == '\n' || ch == '\r' -> {
                    if (!overflow && sb.isNotEmpty()) (out ?: ArrayList<String>().also { out = it }).add(sb.toString())
                    sb.setLength(0); overflow = false
                }
                ch == '$' -> {
                    if (!overflow && sb.isNotEmpty()) (out ?: ArrayList<String>().also { out = it }).add(sb.toString())
                    sb.setLength(0); overflow = false
                    sb.append(ch)
                }
                ch.code < 32 || ch.code > 126 -> { sb.setLength(0); overflow = true } // garbage: drop this line
                overflow -> {}
                sb.length >= maxLen -> { sb.setLength(0); overflow = true }
                else -> sb.append(ch)
            }
        }
        return out ?: emptyList()
    }

    fun clear() { sb.setLength(0); overflow = false }
}
