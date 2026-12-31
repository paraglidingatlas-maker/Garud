package com.paraglidingatlas.garud.data

import java.util.Locale

// Strategy step 1: work with XCTrack. The plain rules, without the phone, so they run in tests.
//
// What XCTrack offers (its manual, 1.0.10, read 31 Dec 2026):
// - It writes one signed IGC file per flight into its "Tracklogs" folder and shows that folder to other apps as a
//   place in the phone's file picker. The pilot picks it once; Garud may then read it for good.
// - A "UDP server" sensor (port 10110 unless changed) takes text lines from another app on the same phone. A line
//   "$XCTOD,value1,value2" is shown by its "External data display" box; no checksum.
// - It cannot start another app or tell it about a landing, so Garud looks in the folder itself.

/** A file in the XCTrack folder, as the phone lists it. [modifiedMs] is 0 when the phone does not say. */
data class XctFile(val id: String, val name: String, val size: Long, val modifiedMs: Long) {
    /** The same file unchanged has the same key; a file that grew (XCTrack was still writing it) has a new one. */
    val key: String get() = "$name|$size|$modifiedMs"
}

/** One pulse reading kept while XCTrack flies: phone time, beats per minute, and the beat-to-beat gaps heard with it. */
data class PulsePoint(val t: Long, val bpm: Int, val rrMs: List<Int> = emptyList())

object XctLink {
    /** XCTrack's own default for a "UDP server" sensor. */
    const val PORT = 10110
    /** XCTrack signs the file again and again in flight: one changed this recently may still be growing. */
    const val SETTLE_MS = 120_000L
    /** A fix takes the pulse heard nearest to it, when that is this close. */
    const val PULSE_NEAR_MS = 5_000L
    /** Keys remembered; the oldest go first. A pilot with more files than this only re-reads a few (duplicates). */
    const val MAX_SEEN = 6_000
    const val LOG_HEADER = "t_ms,bpm,rr_ms\n"

    /** The line XCTrack's "External data display" box reads. Value 1 is the pulse; "--" when the strap is silent. */
    fun sentence(bpm: Int?): String = "\$XCTOD," + (bpm?.toString() ?: "--") + "\r\n"

    fun isIgc(name: String): Boolean = name.lowercase(Locale.ROOT).endsWith(".igc")

    /** The files to read now: IGC files not read before and left alone for [SETTLE_MS]. Oldest first. */
    fun fresh(files: List<XctFile>, seen: Set<String>, nowMs: Long): List<XctFile> =
        files.filter { isIgc(it.name) && it.key !in seen && (it.modifiedMs <= 0L || nowMs - it.modifiedMs >= SETTLE_MS) }
            .sortedWith(compareBy({ it.modifiedMs }, { it.name }))

    /** [seen] with [more] added, cut to the newest [MAX_SEEN] (insertion order is kept). */
    fun remember(seen: Collection<String>, more: Collection<String>): LinkedHashSet<String> {
        val all = LinkedHashSet(seen)
        all.addAll(more)
        if (all.size <= MAX_SEEN) return all
        return LinkedHashSet(all.toList().takeLast(MAX_SEEN))
    }

    // ---------- the pulse kept beside an XCTrack flight ----------

    fun logLine(p: PulsePoint): String = "${p.t},${p.bpm},${p.rrMs.joinToString(" ")}\n"

    fun parseLog(text: String): List<PulsePoint> = text.lineSequence().mapNotNull { line ->
        val p = line.split(',')
        val t = p.getOrNull(0)?.trim()?.toLongOrNull() ?: return@mapNotNull null
        val bpm = p.getOrNull(1)?.trim()?.toIntOrNull() ?: return@mapNotNull null
        if (bpm !in 30..240) return@mapNotNull null
        val rr = p.getOrNull(2)?.trim()?.split(' ')?.mapNotNull { it.toIntOrNull() }?.filter { it in 200..2500 }.orEmpty()
        PulsePoint(t, bpm, rr)
    }.sortedBy { it.t }.toList()

    /**
     * [samples] with the pulse from [pulse] (sorted by time) where a reading lies within [PULSE_NEAR_MS] of the fix.
     * A fix that already has a pulse keeps it. The same list is returned when nothing fits.
     */
    fun withPulse(samples: List<Sample>, pulse: List<PulsePoint>): List<Sample> {
        if (pulse.isEmpty() || samples.isEmpty()) return samples
        var i = 0
        var any = false
        val out = samples.map { s ->
            if (s.hr != null) return@map s
            while (i + 1 < pulse.size && kotlin.math.abs(pulse[i + 1].t - s.t) <= kotlin.math.abs(pulse[i].t - s.t)) i++
            if (kotlin.math.abs(pulse[i].t - s.t) <= PULSE_NEAR_MS) { any = true; s.copy(hr = pulse[i].bpm) } else s
        }
        return if (any) out else samples
    }

    /** The beat-to-beat gaps heard between the first and last fix of [samples]. */
    fun rrWithin(samples: List<Sample>, pulse: List<PulsePoint>): List<RrInterval> {
        if (samples.isEmpty()) return emptyList()
        val from = samples.first().t
        val to = samples.last().t
        return pulse.asSequence().filter { it.t in from..to }.flatMap { p -> p.rrMs.asSequence().map { RrInterval(p.t, it) } }.toList()
    }

    /** [flight] with the pulse kept for it, or [flight] itself when no reading falls inside it. */
    fun withPulse(flight: PreparedFlight, pulse: List<PulsePoint>): PreparedFlight {
        val s = withPulse(flight.samples, pulse)
        if (s === flight.samples) return flight
        return PreparedFlight(flight.name, flight.bytes, flight.header, s, flight.events, flight.wind, flight.key, rrWithin(s, pulse))
    }
}
