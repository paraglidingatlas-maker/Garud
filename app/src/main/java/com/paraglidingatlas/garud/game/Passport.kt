package com.paraglidingatlas.garud.game

import com.paraglidingatlas.garud.data.Site

// G1, builder C: the Atlas passport (stamps, regions, places flown). Lead pre-work: the country hook the engine reads.

object Passport {
    /**
     * The country (ISO 3166 alpha-2) a take-off at [lat], [lon] is in, when known. Lead pre-work stub: null.
     * Builder C fills it (the Atlas region's country near a site; otherwise the forecast's zone [timezone]).
     */
    fun countryOf(lat: Double, lon: Double, sites: List<Site>, timezone: String?): String? = null
}
