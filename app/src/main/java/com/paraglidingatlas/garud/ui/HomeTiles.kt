package com.paraglidingatlas.garud.ui

/**
 * Wave 5, R9: what the home grid knows about the pilot's real data, for [HomeTiles.visible].
 * Plain values so the rule can be tested without a phone.
 */
data class HomeFacts(
    val demo: Boolean,
    val edit: Boolean,
    /** At least one readiness check has been saved, so readiness has something to compare with. */
    val hasReadiness: Boolean,
    /** The latest real (not sample) flight has a variability value from the strap. */
    val hasFlightHrv: Boolean,
    /** At least one flight in the logbook that is not a sample. */
    val hasRealFlights: Boolean,
    /** A forecast has been saved for the wind and thermal-window tiles. */
    val hasForecast: Boolean,
    /** A chest strap is connected now. */
    val strapConnected: Boolean,
    /** Wave 6, 6.7: last night's sleep came from a watch or ring through Health Connect. */
    val hasSleep: Boolean = false
)

/** Wave 5, R9 and R2: the calmer home. Which tiles show, and which extra buttons the home needs. */
object HomeTiles {

    /**
     * The tiles to show from [layout]. Demo mode and edit mode show every tile. Otherwise tiles with nothing
     * real to show are left out: sleep (until a watch or ring is linked, Wave 6, 6.7), readiness and variability before any readiness data,
     * focus before a real flight, wind and thermal window before a forecast, pulse without a strap (the strap
     * tile stays: it is the way in). Order and sizes are kept.
     */
    fun visible(layout: Layout, f: HomeFacts): Layout {
        if (f.demo || f.edit) return layout
        return layout.filter { (id, _) ->
            when (id) {
                TileId.SLEEP -> f.hasSleep // Wave 6, 6.7: from Health Connect when linked
                TileId.READY -> f.hasReadiness
                TileId.HRV -> f.hasReadiness || f.hasFlightHrv
                TileId.FOCUS -> f.hasRealFlights
                TileId.WIND, TileId.WINDOW -> f.hasForecast
                TileId.PULSE -> f.strapConnected
                TileId.GONOGO -> f.hasForecast // Wave 7, 7.1
                else -> true
            }
        }
    }

    /** R2: a layout without the Start tile gets a full-width Start button under the moment switch (not while editing). */
    fun needsStartButton(layout: Layout, edit: Boolean): Boolean = !edit && layout.none { it.first == TileId.START }

    /** The "Check readiness" pill only when the readiness tile is not on screen. */
    fun showReadinessPill(shown: Layout): Boolean = shown.none { it.first == TileId.READY }

    /** The "Monthly stats" pill only when the month tile is not on screen. */
    fun showStatsPill(shown: Layout): Boolean = shown.none { it.first == TileId.MONTH }

    /** How many of the latest flights the home logbook lists; the rest are in the full logbook. */
    const val LATEST = 5
}
