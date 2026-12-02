package com.paraglidingatlas.garud.record

/**
 * Turns a noisy stream of altitudes into a smoothed climb rate.
 * Two exponential filters: one on altitude, one on its rate of change.
 */
class VarioFilter(
    private val altitudeTauS: Double = 0.4,
    private val varioTauS: Double = 1.2
) {
    private var lastT = Double.NaN
    private var alt = Double.NaN
    var vario = 0.0
        private set
    val altitude: Double get() = alt

    /** @param tSeconds a monotonically increasing clock, in seconds */
    fun update(rawAltitude: Double, tSeconds: Double): Double {
        if (alt.isNaN()) {
            alt = rawAltitude
            lastT = tSeconds
            return 0.0
        }
        val dt = tSeconds - lastT
        if (dt <= 0.0) return vario
        if (dt > 5.0) {
            // Sensor gap: restart instead of reporting a huge spike.
            alt = rawAltitude
            lastT = tSeconds
            vario = 0.0
            return 0.0
        }
        val prev = alt
        val aAlt = dt / (altitudeTauS + dt)
        alt += aAlt * (rawAltitude - alt)
        val rate = (alt - prev) / dt
        val aVar = dt / (varioTauS + dt)
        vario += aVar * (rate - vario)
        lastT = tSeconds
        return vario
    }

    fun reset() {
        lastT = Double.NaN
        alt = Double.NaN
        vario = 0.0
    }
}
