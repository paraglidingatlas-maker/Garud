package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.BestKind
import com.paraglidingatlas.garud.data.Bests
import com.paraglidingatlas.garud.data.CardRect
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.MilestoneKind
import com.paraglidingatlas.garud.data.ShareCardFormat
import com.paraglidingatlas.garud.data.SiteBadge
import com.paraglidingatlas.garud.data.SiteBook
import com.paraglidingatlas.garud.data.Sticker
import com.paraglidingatlas.garud.data.YearsInAir
import com.paraglidingatlas.garud.game.Metric
import com.paraglidingatlas.garud.game.Rules
import com.paraglidingatlas.garud.ui.LookBackLoad
import com.paraglidingatlas.garud.ui.Router
import com.paraglidingatlas.garud.ui.Screen
import com.paraglidingatlas.garud.ui.yearAgainst
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.TimeZone

/** Pack C (chat 34): after the flight. Bests, sites as a collection, the Year in the Air, the photo sticker. */
class PackCTest {
    private val utc = TimeZone.getTimeZone("UTC")

    private fun at(y: Int, m: Int, d: Int, h: Int = 12): Long =
        Calendar.getInstance(utc).apply { clear(); set(y, m - 1, d, h, 0, 0) }.timeInMillis

    private fun e(id: String, ms: Long, airS: Long, km: Float, alt: Int, site: String = "Iten", sample: Boolean = false,
                  lat: Double? = 0.67, lon: Double? = 35.5) =
        LogbookEntry(id, ms, airS, km, alt, null, site, "", "", sample, false, lat, lon)

    private val book = listOf(
        e("a", at(2025, 3, 1), 1800, 8f, 2400),
        e("b", at(2025, 6, 10), 5400, 30f, 3100, site = "Kerio View"),
        e("c", at(2026, 2, 2), 3600, 55f, 2900),
        e("d", at(2026, 2, 3), 7200, 40f, 3300, site = "Bir"),
        e("e", at(2026, 8, 20), 2400, 12f, 2000),
        e("s", at(2026, 9, 1), 90000, 900f, 9000, sample = true)
    )

    // ---------- bests ----------

    @Test fun bestsAreThePilotsOwnAndLeaveSamplesOut() {
        val all = Bests.of(book, null, utc) { it.distanceKm * 0.5 }
        assertEquals(listOf(BestKind.LONGEST, BestKind.FURTHEST, BestKind.HIGHEST), all.map { it.kind })
        assertEquals("d", all[0].flightId); assertEquals(7200.0, all[0].value, 0.0)
        assertEquals("c", all[1].flightId); assertEquals(27.5, all[1].value, 1e-6)
        assertEquals("d", all[2].flightId)
        val y25 = Bests.of(book, 2025, utc) { it.distanceKm * 0.5 }
        assertEquals(listOf("b", "b", "b"), y25.map { it.flightId })
        assertTrue(Bests.of(book, 2019, utc).isEmpty())
    }

    @Test fun theFurthestAsksForAsFewScoresAsItCan() {
        val asked = ArrayList<String>()
        // c has the longest track but flew in circles; d is the furthest. e, a and b can never beat 38 km.
        val free = mapOf("c" to 20.0, "d" to 38.0, "b" to 29.0, "e" to 11.0, "a" to 7.0)
        val best = Bests.furthest(Bests.real(book)) { asked += it.id; free[it.id] }
        assertEquals("d", best!!.first.id)
        assertEquals(listOf("c", "d"), asked)
        assertNull(Bests.furthest(Bests.real(book)) { 0.4 }) // under a kilometre is not a distance
        assertNull(Bests.furthest(Bests.real(book)) { null })
    }

    @Test fun aBestTodayNeedsFlightsToCompareWithAndAClearLead() {
        // d is the longest and highest of all time; c has the most distance of all time.
        assertEquals(listOf(BestKind.LONGEST to null, BestKind.HIGHEST to null), Bests.today(book, "d", utc).map { it.kind to it.year })
        assertEquals(listOf(BestKind.FURTHEST to null), Bests.today(book, "c", utc).map { it.kind to it.year })
        assertEquals("Your longest flight so far", Bests.todayText(Bests.today(book, "d", utc).first()))
        // e is no best of anything.
        assertTrue(Bests.today(book, "e", utc).isEmpty())
        // b is the best of 2025, but 2025 has two flights only: nothing is said.
        assertTrue(Bests.today(book, "b", utc).isEmpty())
        // With a third 2025 flight it is the best of its year (not of all time).
        val more = book + e("a2", at(2025, 4, 1), 600, 2f, 1900)
        assertEquals(listOf(2025, 2025, 2025), Bests.today(more, "b", utc).map { it.year })
        assertEquals("Your highest flight of 2025", Bests.todayText(Bests.today(more, "b", utc).last()))
        // A tie is not a best; a sample or an unknown flight says nothing.
        val tie = book + e("d2", at(2026, 10, 1), 7200, 1f, 100)
        assertFalse(Bests.today(tie, "d2", utc).any { it.kind == BestKind.LONGEST })
        assertTrue(Bests.today(book, "s", utc).isEmpty())
        assertTrue(Bests.today(book, "nope", utc).isEmpty())
    }

    @Test fun withNoRealFlightTheSamplesStandIn() {
        val only = listOf(e("s1", at(2026, 1, 1), 100, 1f, 100, sample = true))
        assertTrue(LookBackLoad.book(only).sample)
        assertEquals(1, LookBackLoad.book(only).entries.count { !it.sample })
        assertFalse(LookBackLoad.book(book).sample)
        assertEquals(5, LookBackLoad.book(book).entries.size)
        assertFalse(LookBackLoad.book(emptyList()).sample)
    }

    // ---------- sites ----------

    @Test fun sitesAreACollectionWithBadgesForComingBack() {
        val iten = (1..10).map { e("i$it", at(2024 + it % 3, 1 + it, 5), if (it == 4) 4000L else 900L, 3f, 2400, site = if (it % 2 == 0) "Iten" else "iten ") }
        val sites = SiteBook.of(iten + e("k", at(2026, 12, 1), 600, 2f, 2000, site = "Kerio View") + e("n", at(2026, 12, 2), 600, 2f, 2000, site = "", lat = 46.123, lon = 7.456), utc)
        assertEquals(listOf("Unnamed place", "Kerio View", "iten"), sites.map { it.name })
        val i = sites.last()
        assertEquals(10, i.flights)
        assertEquals(4000L, i.longestS)
        assertEquals(listOf(SiteBadge.FIRST, SiteBadge.FIVE, SiteBadge.TEN, SiteBadge.HOUR, SiteBadge.SEASONS), i.badges)
        assertEquals(listOf(SiteBadge.FIRST), sites[1].badges)
        assertTrue(SiteBook.of(listOf(e("x", 1, 1, 1f, 1, site = "", lat = null, lon = null)), utc).isEmpty())
    }

    // ---------- the year in the air ----------

    @Test fun theYearHasItsTotalsLastYearAndATimeline() {
        val y = YearsInAir.of(book, 2026, Bests.of(book, 2026, utc) { it.distanceKm.toDouble() }, utc, monthName = { "M$it" })
        assertEquals(3, y.now.flights); assertEquals(13200L, y.now.airtimeS); assertEquals(3, y.now.days); assertEquals(2, y.now.sites)
        assertEquals(2, y.last.flights)
        assertEquals(listOf("Bir"), y.newSites)
        val kinds = y.milestones.map { it.kind }
        assertEquals(MilestoneKind.FIRST_FLIGHT, kinds.first())
        assertTrue(MilestoneKind.NEW_SITE in kinds)
        assertTrue(y.milestones.any { it.text == "New site: Bir" && it.flightId == "d" })
        assertTrue(y.milestones.any { it.text == "Longest flight: 2 h 0 min" })
        assertTrue(y.milestones.any { it.text == "Highest: 3300 m" })
        assertTrue(y.milestones.any { it.text == "Furthest: 55.0 km free distance" })
        assertEquals(y.milestones.map { it.tMs }.sorted(), y.milestones.map { it.tMs })
        // Two months only: no busiest month. A pilot's first year names no "new sites" (every site would be one).
        assertFalse(MilestoneKind.BUSIEST_MONTH in kinds)
        val first = YearsInAir.of(book, 2025, emptyList(), utc)
        assertTrue(first.newSites.isEmpty()); assertTrue(first.last.empty)
        assertTrue(yearAgainst(first).isEmpty())
        assertEquals("3 flights: 1 more than 2025", yearAgainst(y).first())
        assertEquals(listOf(2026, 2025), YearsInAir.years(book, utc))
    }

    @Test fun roundNumbersArePassedOnceAndInTheRightYear() {
        val many = (1..26).map { e("f$it", at(if (it <= 20) 2025 else 2026, 1 + (it % 12), 1 + it), 3600, 5f, 2000) }
        val y = YearsInAir.of(many, 2026, emptyList(), utc, monthName = { "M$it" })
        assertEquals(listOf("Flight number 25 in your logbook"), y.milestones.filter { it.kind == MilestoneKind.FLIGHT_COUNT }.map { it.text })
        assertEquals(listOf("25 hours in the air, all told"), y.milestones.filter { it.kind == MilestoneKind.HOURS }.map { it.text })
        val y25 = YearsInAir.of(many, 2025, emptyList(), utc, monthName = { "M$it" })
        assertEquals(listOf("Flight number 10 in your logbook"), y25.milestones.filter { it.kind == MilestoneKind.FLIGHT_COUNT }.map { it.text })
        assertTrue(y25.milestones.any { it.kind == MilestoneKind.BUSIEST_MONTH })
    }

    @Test fun wordsBesideLastYearAndTheAimsOffered() {
        assertEquals("3 more than 2025", YearsInAir.against(12, 9, 2025, true))
        assertEquals("2 fewer than 2025", YearsInAir.against(7, 9, 2025, true))
        assertEquals("the same as 2025", YearsInAir.against(9, 9, 2025, true))
        assertNull(YearsInAir.against(9, 0, 2025, false))
        val y = YearsInAir.of(book, 2026, emptyList(), utc)
        val aims = YearsInAir.aims(y)
        assertEquals(3, aims.size)
        assertEquals("10 flying days", aims[0])
        assertEquals("Two sites I have never flown", aims[1])
        // No aim is a height, a speed or a distance.
        assertFalse(aims.any { a -> listOf("km", "m/s", "metre", "higher", "further", "faster").any { it in a.lowercase() } })
        assertEquals("Fly more with friends", YearsInAir.tidyAim("  Fly   more\nwith friends "))
        assertEquals(YearsInAir.MAX_AIM, YearsInAir.tidyAim("x".repeat(200)).length)
    }

    // ---------- the sticker ----------

    @Test fun theStickerFitsBothSizesAndKeepsClearOfTheStoryButtons() {
        for (f in ShareCardFormat.entries) {
            val l = Sticker.layout(f)
            (listOf(l.mark, l.track, l.title, l.line) + l.figures).forEach { assertTrue("$f $it", it.inside(f.width, f.height)) }
            assertTrue(l.title.bottom <= l.figures[0].top && l.figures[0].bottom <= l.line.top)
            assertTrue(l.track.bottom < l.fadeTop)
        }
        val story = Sticker.layout(ShareCardFormat.STORY)
        assertTrue(story.mark.top >= 200f && story.line.bottom <= 1920f - 200f)
    }

    @Test fun aPhotoIsCutToTheCardsShapeFromItsMiddle() {
        val wide = Sticker.cover(4000, 3000, 1080, 1350) // a landscape photo on a portrait card
        assertEquals(3000f, wide.height, 0.5f); assertEquals(2400f, wide.width, 0.5f); assertEquals(800f, wide.left, 0.5f); assertEquals(0f, wide.top, 0.5f)
        val tall = Sticker.cover(1080, 2400, 1080, 1350)
        assertEquals(1080f, tall.width, 0.5f); assertEquals(1350f, tall.height, 0.5f); assertEquals(525f, tall.top, 0.5f)
        assertEquals(0f, Sticker.cover(0, 10, 10, 10).width, 0f)
    }

    @Test fun theHeightLineRunsFromEdgeToEdge() {
        val box = CardRect(100f, 200f, 900f, 170f)
        val xy = Sticker.heightLine(listOf(1000f, 1500f, 3000f, 2000f, 1000f), box)
        assertEquals(10, xy.size)
        assertEquals(100f, xy[0], 0.01f); assertEquals(1000f, xy[8], 0.01f)
        assertEquals(370f, xy[1], 0.01f) // lowest at the bottom
        assertEquals(200f, xy[5], 0.01f) // highest at the top
        val thin = Sticker.heightLine((0 until 5000).map { it.toFloat() }, box, 360)
        assertEquals(720, thin.size); assertEquals(200f, thin[719], 0.01f)
        assertEquals(285f, Sticker.heightLine(listOf(5f, 5f, 5f), box)[1], 0.01f) // flat: the middle
        assertEquals(0, Sticker.heightLine(listOf(5f), box).size)
    }

    // ---------- trophies and screens ----------

    @Test fun twoNewFirstsAreInTheRulesAndTheWebCopyMatches() {
        val text = File("src/main/assets/game/rules.json").readText()
        assertTrue(Rules.lint(text).isEmpty())
        val rules = Rules.load(text)!!
        assertEquals(3, rules.version)
        assertEquals(50.0, rules.rule("first-50km")!!.atLeast!!, 0.0)
        assertEquals(Metric.TRIANGLE_KM, rules.rule("first-triangle")!!.metric)
        assertFalse(Rules.denied(Metric.TRIANGLE_KM.wire))
        assertEquals(text, File("../web/game/rules.json").readText())
    }

    @Test fun theNewScreensSurviveSaving() {
        val r = Router()
        listOf(Screen.Bests, Screen.Year(2026)).forEach { r.open(it) }
        assertEquals(r.stack.value, Router.restore(r.save()).stack.value)
        assertNull(Screen.parse("year/x"))
    }
}
