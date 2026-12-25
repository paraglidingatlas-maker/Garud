package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.game.FeatureGroup
import com.paraglidingatlas.garud.game.FeatureId
import com.paraglidingatlas.garud.game.Metric
import com.paraglidingatlas.garud.game.Passport
import com.paraglidingatlas.garud.game.Season
import com.paraglidingatlas.garud.game.Shelf
import com.paraglidingatlas.garud.ui.HomeFacts
import com.paraglidingatlas.garud.ui.HomeTiles
import com.paraglidingatlas.garud.ui.Sz
import com.paraglidingatlas.garud.ui.TileId
import com.paraglidingatlas.garud.ui.bentoColors
import com.paraglidingatlas.garud.ui.featuresIn
import com.paraglidingatlas.garud.ui.shelfColor
import com.paraglidingatlas.garud.ui.trophyShareable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** G1 review fixes, fix agent Y (screens). */
class G1FixYTest {

    private val all = HomeFacts(demo = false, edit = false, hasReadiness = true, hasFlightHrv = true, hasRealFlights = true,
        hasForecast = true, strapConnected = true, hasTrophies = true)

    @Test
    fun showTrophiesOffHidesTheProgressTileInDemoAndEditToo() {
        val l = listOf(TileId.START to Sz.L, TileId.TROPHIES to Sz.S)
        for (f in listOf(all, all.copy(demo = true), all.copy(edit = true), all.copy(demo = true, edit = true))) {
            assertEquals(2, HomeTiles.visible(l, f).size)
            assertEquals(listOf(TileId.START), HomeTiles.visible(l, f.copy(showTrophies = false)).map { it.first })
        }
    }

    @Test
    fun addATileLeavesTheProgressTileOutWhenOffOrAtLaunch() {
        val l = listOf(TileId.START to Sz.L)
        assertTrue(TileId.TROPHIES in HomeTiles.addable(l, atLaunch = false, showTrophies = true))
        assertFalse(TileId.TROPHIES in HomeTiles.addable(l, atLaunch = false, showTrophies = false))
        assertFalse(TileId.TROPHIES in HomeTiles.addable(l, atLaunch = true, showTrophies = true))
        assertFalse(TileId.START in HomeTiles.addable(l, atLaunch = false, showTrophies = true))
        assertTrue(TileId.READY in HomeTiles.addable(l, atLaunch = false, showTrophies = false))
    }

    @Test
    fun goodCallsStayInTheFeaturesListWithTrophiesOff() {
        val off = featuresIn(FeatureGroup.MONTHS, Prefs().copy(showTrophies = false))
        assertTrue(FeatureId.GOOD_CALLS in off)
        assertFalse(FeatureId.TROPHIES in off)
        assertFalse(FeatureId.PASSPORT in off)
    }

    @Test
    fun theSeasonStoryUsesTheOneSeasonOfTheWeeksCard() {
        val south = Season.of(LocalDate.of(2026, 12, 25), southern = true)
        assertEquals("2026/27", south.label)
        assertEquals(LocalDate.of(2026, 7, 1), south.start)
        assertEquals(Season(2025, true), Passport.previousSeason(south))
        assertEquals(Season(2025, false), Passport.previousSeason(Season.of(LocalDate.of(2026, 3, 1), southern = false)))
        // Passport has no season class of its own any more, and the story screen reads the hemisphere from season.json.
        val passport = File("src/main/java/com/paraglidingatlas/garud/game/Passport.kt").readText()
        assertFalse(passport.contains("data class Season("))
        val screen = File("src/main/java/com/paraglidingatlas/garud/ui/PassportScreen.kt").readText()
        assertFalse(screen.contains("southern = false"))
        assertTrue(screen.contains("SeasonStore.load(context).southern"))
    }

    @Test
    fun noClimbInTheSeasonsBestMoments() {
        assertEquals(listOf("LONGEST", "DISTANCE"), Passport.HighlightKind.entries.map { it.name })
    }

    @Test
    fun seasonAirtimeDropsTheDecimalFrom100Hours() {
        assertEquals("12.5", Passport.airtimeHours(45_000))
        assertEquals("99.9", Passport.airtimeHours(359_640))
        assertEquals("100", Passport.airtimeHours(360_000))
        assertEquals("100", Passport.airtimeHours(359_820)) // 99.95 h would round to "100.0"
        assertEquals("143", Passport.airtimeHours(142L * 3600 + 1800))
        assertEquals("0.0", Passport.airtimeHours(0))
    }

    @Test
    fun noShareImageForTheThermalHeightTrophy() {
        assertFalse(trophyShareable(Metric.THERMAL_GAIN_M))
        assertTrue(trophyShareable(Metric.SINGLE_FLIGHT_H))
        assertTrue(trophyShareable(Metric.COUNTRIES))
    }

    @Test
    fun shelfColoursAreNeitherTheNewGreenNorTheGoNoGoAmber() {
        for (dark in listOf(false, true)) {
            val c = bentoColors(dark)
            val cols = Shelf.entries.map { shelfColor(it, c) }
            assertEquals("one colour per shelf, dark=$dark", cols.size, cols.toSet().size)
            for (col in cols) {
                assertTrue(col != c.ok && col != c.softTx && col != c.warn && col != c.pulse && col != c.orange)
            }
        }
        // The map's stamp rings are not the "New" green either.
        val map = File("src/main/java/com/paraglidingatlas/garud/ui/FlightMap.kt").readText()
        assertFalse(map.contains("Stamped = Color(0xFF0E9F7E)"))
    }

    @Test
    fun toggleLinesFitAbout30Characters() {
        val texts = listOf("Progress and trophies shown", "Hidden; still counted", "One card a day at most", "1 July to 30 June")
        val settings = File("src/main/java/com/paraglidingatlas/garud/ui/GameSettings.kt").readText() +
            File("src/main/java/com/paraglidingatlas/garud/ui/GroundLogScreen.kt").readText()
        for (t in texts) { assertTrue(t, settings.contains("\"$t\"")); assertTrue(t, t.length <= 30) }
    }
}
