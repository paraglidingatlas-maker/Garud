package com.paraglidingatlas.garud.record

/**
 * Decodes the Bluetooth "Heart Rate Measurement" characteristic (0x2A37),
 * which every standard chest strap sends about once a second.
 */
object HeartRateParser {

    data class Reading(val bpm: Int, val rrMs: List<Int>)

    fun parse(v: ByteArray): Reading? {
        if (v.isEmpty()) return null
        val flags = v[0].toInt() and 0xFF
        var i = 1
        val bpm: Int
        if (flags and 0x01 != 0) {
            if (v.size < i + 2) return null
            bpm = u16(v, i); i += 2
        } else {
            if (v.size < i + 1) return null
            bpm = v[i].toInt() and 0xFF; i += 1
        }
        if (flags and 0x08 != 0) i += 2 // energy expended, not used
        val rr = ArrayList<Int>()
        if (flags and 0x10 != 0) {
            while (i + 1 < v.size) {
                // Units of 1/1024 second.
                rr.add(u16(v, i) * 1000 / 1024)
                i += 2
            }
        }
        return Reading(bpm, rr)
    }

    private fun u16(v: ByteArray, i: Int): Int =
        (v[i].toInt() and 0xFF) or ((v[i + 1].toInt() and 0xFF) shl 8)
}
