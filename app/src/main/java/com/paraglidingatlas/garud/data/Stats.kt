package com.paraglidingatlas.garud.data

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object Stats {

    /** Great-circle distance in metres. */
    fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }

    fun trackDistanceM(samples: List<Sample>): Double {
        var d = 0.0
        for (i in 1 until samples.size) {
            val a = samples[i - 1]
            val b = samples[i]
            d += haversine(a.lat, a.lon, b.lat, b.lon)
        }
        return d
    }

    /**
     * RMSSD, the standard short-term heart rate variability measure, in milliseconds.
     * Intervals outside 300 to 2000 ms, and jumps of more than 20% from the previous
     * interval, are treated as sensor artefacts and skipped.
     */
    fun rmssd(rrMs: List<Int>): Int? {
        var sumSq = 0.0
        var n = 0
        for (i in 1 until rrMs.size) {
            val a = rrMs[i - 1]
            val b = rrMs[i]
            if (a !in 300..2000 || b !in 300..2000) continue
            if (kotlin.math.abs(b - a) > 0.2 * a) continue
            val d = (b - a).toDouble()
            sumSq += d * d
            n++
        }
        return if (n < 30) null else sqrt(sumSq / n).roundToInt()
    }

    fun summarise(id: String, samples: List<Sample>, rr: List<RrInterval>): FlightSummary {
        val start = samples.first().t
        val end = samples.last().t
        val hrs = samples.mapNotNull { it.hr }.filter { it in 30..240 }
        return FlightSummary(
            id = id,
            startMs = start,
            durationS = (end - start) / 1000,
            maxAltM = samples.maxOf { it.baroAltOrGps() }.roundToInt(),
            maxClimb = samples.maxOf { it.vario },
            distanceKm = (trackDistanceM(samples) / 1000).toFloat(),
            avgHr = if (hrs.isEmpty()) null else hrs.average().roundToInt(),
            maxHr = hrs.maxOrNull(),
            rmssdMs = rmssd(rr.map { it.ms })
        )
    }
}

/** GPS altitude is the true height; barometric altitude is only used for climb rate. */
fun Sample.baroAltOrGps(): Double = gpsAlt
