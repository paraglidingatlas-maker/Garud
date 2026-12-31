package com.paraglidingatlas.garud.data

/** Looking at one moment of a recorded flight: where it is in the samples and the minutes around it. Pure. */
object Moments {

    /** Index of the sample nearest to [atS] seconds after the first sample. */
    fun indexAt(samples: List<Sample>, atS: Long): Int {
        if (samples.isEmpty()) return -1
        val target = samples.first().t + atS * 1000
        var lo = 0
        var hi = samples.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (samples[mid].t < target) lo = mid + 1 else hi = mid
        }
        return if (lo > 0 && target - samples[lo - 1].t < samples[lo].t - target) lo - 1 else lo
    }

    /** The samples within [halfS] seconds either side of sample [centre], as an index range. */
    fun window(samples: List<Sample>, centre: Int, halfS: Long = 120): IntRange {
        if (samples.isEmpty() || centre !in samples.indices) return IntRange.EMPTY
        val t = samples[centre].t
        var a = centre
        while (a > 0 && t - samples[a - 1].t <= halfS * 1000) a--
        var b = centre
        while (b < samples.lastIndex && samples[b + 1].t - t <= halfS * 1000) b++
        return a..b
    }

    /** Where the moment falls across the window, 0 to 1, for marking it on a chart. */
    fun fraction(samples: List<Sample>, window: IntRange, index: Int): Float {
        if (window.isEmpty()) return 0.5f
        val t0 = samples[window.first].t
        val span = (samples[window.last].t - t0).coerceAtLeast(1)
        return ((samples[index].t - t0).toFloat() / span).coerceIn(0f, 1f)
    }

    /** The numbers at a moment: climb is averaged over 10 s either side, so one noisy second does not mislead. */
    data class At(val elapsedS: Long, val altM: Double, val climb: Float, val speedMs: Float, val hr: Int?)

    fun at(samples: List<Sample>, index: Int): At {
        val s = samples[index]
        val near = window(samples, index, 10).map { samples[it].vario }
        return At((s.t - samples.first().t) / 1000, s.gpsAlt, near.average().toFloat(), s.speed, s.hr)
    }
}
