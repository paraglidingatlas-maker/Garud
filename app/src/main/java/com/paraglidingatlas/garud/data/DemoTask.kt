package com.paraglidingatlas.garud.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.paraglidingatlas.garud.l10n.tr

/**
 * Build 2 (28 Dec 2026): invented data for a simulated flight, so the task pages, the competition boxes, the way
 * back and the nearest airspace all show something in demo mode. Everything is named "Sample" and is used only while
 * a simulated flight is recording and the pilot has set nothing of their own. The simulated flight leaves the Kerio
 * launch roughly east, so the task lies that way with wide cylinders it will reach.
 */
object DemoTask {
    private const val LAT = DemoFlights.LAUNCH_LAT
    private const val LON = DemoFlights.LAUNCH_LON

    private fun east(km: Double, northKm: Double = 0.0, name: String, alt: Double) =
        Place(name, LAT + northKm / 111.32, LON + km / (111.32 * Math.cos(Math.toRadians(LAT))), alt)

    /** Where the sample task ends; also the goal the flight screen uses in a simulated flight with no goal set. */
    val goal: Place = east(13.0, name = tr("Sample goal"), alt = 1250.0)

    /**
     * A race to goal: leave the 2 km start cylinder round launch once the gate opens (two minutes after [nowMs],
     * rounded up to the minute), one turnpoint, end of speed, goal.
     */
    fun task(nowMs: Long): FlightTask {
        val gate = (nowMs / 60_000L + 3) * 60_000L // between two and three minutes away
        val hhmm = SimpleDateFormat("HH:mm", com.paraglidingatlas.garud.data.Lang.locale).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(gate))
        return FlightTask(
            tr("Sample task"),
            listOf(
                Turnpoint(Place(tr("Sample launch"), LAT, LON, 2350.0), 400.0, TpKind.TAKEOFF),
                Turnpoint(Place(tr("Sample start"), LAT, LON, 2350.0), 2_000.0, TpKind.SSS),
                Turnpoint(east(7.0, name = tr("Sample TP1"), alt = 1300.0), 3_500.0, TpKind.TURN),
                Turnpoint(goal.copy(name = tr("Sample ESS")), 3_000.0, TpKind.ESS),
                Turnpoint(goal, 1_000.0, TpKind.GOAL)
            ),
            startDir = StartDir.EXIT, startGatesUtc = listOf(hhmm)
        ).normalised()
    }

    /** One invented airspace north-east of the task line, for the map and the "Nearest airspace" box. Never warned about. */
    val airspace: Airspace = run {
        fun p(km: Double, northKm: Double) = east(km, northKm, "", 0.0).let { doubleArrayOf(it.lat, it.lon) }
        Airspace(
            "demo-airspace", tr("Sample airspace"), 4, 3,
            listOf(p(6.0, 6.0), p(16.0, 6.0), p(16.0, 14.0), p(6.0, 14.0), p(6.0, 6.0)),
            AirspaceLimit(9500.0, AirspaceUnit.FT, AirspaceRef.MSL), AirspaceLimit(145.0, AirspaceUnit.FL, AirspaceRef.STD)
        )
    }
}
