package com.paraglidingatlas.garud.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.paraglidingatlas.garud.l10n.tr

/**
 * The "landed safely" text for the retrieve driver. Pure, so it can be tested. Garud never sends it:
 * the pilot's own messaging app does, after the pilot presses send.
 */
object Retrieve {
    /**
     * True when [id] is the newest flight of its kind in [flights]: the newest real flight, or the newest
     * sample or simulated one. "Send to retrieve" and "Record a voice note" show on that debrief only, so
     * a simulated flight after a real one never takes them off the real flight.
     */
    fun isNewestOfKind(id: String, flights: List<FlightSummary>): Boolean {
        val demo = DemoFlights.isDemo(id)
        return flights.filter { DemoFlights.isDemo(it.id) == demo }.maxByOrNull { it.startMs }?.id == id
    }

    /** A saved place counts as "near" within this distance of the landing. */
    const val NEAR_M = 1000.0

    data class Near(val place: Place, val distanceM: Double)

    /** The closest saved place within [NEAR_M] of the point, or null. */
    fun nearest(lat: Double, lon: Double, places: List<Place>): Near? =
        places.map { Near(it, Stats.haversine(lat, lon, it.lat, it.lon)) }
            .filter { it.distanceM <= NEAR_M }
            .minByOrNull { it.distanceM }

    /** The retrieve contact's number made dialable, as for SOS; null if it is not a phone number. */
    fun cleanNumber(raw: String): String? = Sos.cleanNumber(raw)

    /**
     * "Landed safely at 14:32. Near Kerio landing field. Position: ... Map: ... Altitude 1 420 m. Sent from Garud."
     * [altText] is the landing height already in the pilot's units ("1 420 m"), or null when not known.
     * [zone] is the phone's time zone, so the driver reads the local clock.
     */
    fun message(
        landedMs: Long, lat: Double, lon: Double, altText: String?, near: Near?,
        test: Boolean, zone: TimeZone = TimeZone.getDefault()
    ): String {
        val clock = SimpleDateFormat("HH:mm", com.paraglidingatlas.garud.data.Lang.locale).apply { timeZone = zone }.format(Date(landedMs))
        val pos = String.format(Locale.US, "%.5f, %.5f", lat, lon)
        val link = String.format(Locale.US, "%.5f,%.5f", lat, lon)
        val lines = ArrayList<String>()
        lines += (if (test) tr("TEST ONLY. ") else "") + tr("Landed safely at {0}.", clock)
        near?.let { lines += tr("Near {0}.", it.place.name) }
        lines += tr("Position: {0}.", pos)
        lines += "Map: https://maps.google.com/?q=$link"
        altText?.let { lines += tr("Altitude {0}.", it) }
        lines += tr("Sent from Garud.")
        return lines.joinToString("\n")
    }
}
