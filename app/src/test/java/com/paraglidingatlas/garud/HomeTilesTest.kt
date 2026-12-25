package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.ui.BentoLayouts
import com.paraglidingatlas.garud.ui.HomeFacts
import com.paraglidingatlas.garud.ui.HomeTiles
import com.paraglidingatlas.garud.ui.Moment
import com.paraglidingatlas.garud.ui.Sz
import com.paraglidingatlas.garud.ui.TileId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wave 5, R2 and R9: the calmer home grid. */
class HomeTilesTest {

    private val every = TileId.entries.map { it to it.sizes.first() }
    private val none = HomeFacts(demo = false, edit = false, hasReadiness = false, hasFlightHrv = false,
        hasRealFlights = false, hasForecast = false, strapConnected = false)
    private val all = HomeFacts(demo = false, edit = false, hasReadiness = true, hasFlightHrv = true,
        hasRealFlights = true, hasForecast = true, strapConnected = true, hasTrophies = true) // G1: hasTrophies

    private fun ids(f: HomeFacts) = HomeTiles.visible(every, f).map { it.first }.toSet()

    @Test
    fun demoAndEditShowEveryTile() {
        assertEquals(every, HomeTiles.visible(every, none.copy(demo = true)))
        assertEquals(every, HomeTiles.visible(every, none.copy(edit = true)))
    }

    @Test
    fun noDataHidesTheEmptyTilesButKeepsTheWaysIn() {
        val shown = ids(none)
        for (t in listOf(TileId.SLEEP, TileId.READY, TileId.HRV, TileId.FOCUS, TileId.WIND, TileId.WINDOW, TileId.PULSE)) {
            assertFalse("$t should be hidden", t in shown)
        }
        for (t in listOf(TileId.START, TileId.STRAP, TileId.HERO, TileId.FLIGHT, TileId.LAST, TileId.MONTH, TileId.CHECK, TileId.BREATHE)) {
            assertTrue("$t should show", t in shown)
        }
    }

    @Test
    fun sleepNeverShowsWithDemoOff() {
        assertFalse(TileId.SLEEP in ids(all))
        assertEquals(every.size - 1, HomeTiles.visible(every, all).size)
    }

    @Test
    fun eachTileComesBackWithItsData() {
        assertTrue(TileId.READY in ids(none.copy(hasReadiness = true)))
        assertTrue(TileId.HRV in ids(none.copy(hasReadiness = true)))
        assertTrue(TileId.HRV in ids(none.copy(hasFlightHrv = true)))
        assertFalse(TileId.READY in ids(none.copy(hasFlightHrv = true)))
        assertTrue(TileId.FOCUS in ids(none.copy(hasRealFlights = true)))
        assertTrue(TileId.WIND in ids(none.copy(hasForecast = true)))
        assertTrue(TileId.WINDOW in ids(none.copy(hasForecast = true)))
        assertTrue(TileId.PULSE in ids(none.copy(strapConnected = true)))
    }

    @Test
    fun orderAndSizesAreKept() {
        val l = listOf(TileId.WIND to Sz.S, TileId.START to Sz.M, TileId.SLEEP to Sz.S, TileId.MONTH to Sz.M)
        assertEquals(listOf(TileId.START to Sz.M, TileId.MONTH to Sz.M), HomeTiles.visible(l, none))
    }

    @Test
    fun everyDefaultLayoutHasStartNearTheTop() {
        for (m in Moment.entries) {
            val l = BentoLayouts.defaults.getValue(m)
            val i = l.indexOfFirst { it.first == TileId.START }
            assertTrue("$m has no Start", i in 0..1)
            assertFalse(HomeTiles.needsStartButton(l, edit = false))
            assertTrue(TileId.START in HomeTiles.visible(l, none).map { it.first })
        }
    }

    @Test
    fun aSavedLayoutWithoutStartGetsTheButtonExceptWhileEditing() {
        val saved = BentoLayouts.decode("HERO:L,READY:M,MONTH:S")!!
        assertTrue(HomeTiles.needsStartButton(saved, edit = false))
        assertFalse(HomeTiles.needsStartButton(saved, edit = true))
        assertFalse(HomeTiles.needsStartButton(saved + (TileId.START to Sz.S), edit = false))
    }

    @Test
    fun pillsThatRepeatAVisibleTileGo() {
        val morning = BentoLayouts.defaults.getValue(Moment.MORNING)
        // Demo off, no data: readiness is hidden, so its pill shows; the month tile shows, so its pill goes.
        val shown = HomeTiles.visible(morning, none)
        assertTrue(HomeTiles.showReadinessPill(shown))
        assertFalse(HomeTiles.showStatsPill(shown))
        val withData = HomeTiles.visible(morning, all)
        assertFalse(HomeTiles.showReadinessPill(withData))
        val launch = HomeTiles.visible(BentoLayouts.defaults.getValue(Moment.LAUNCH), all)
        assertTrue(HomeTiles.showStatsPill(launch))
    }
}
