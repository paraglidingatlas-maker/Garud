package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AutoPage
import com.paraglidingatlas.garud.data.BoxValue
import com.paraglidingatlas.garud.data.FlightPage
import com.paraglidingatlas.garud.data.FlightPagesSetup
import com.paraglidingatlas.garud.data.PageBox
import com.paraglidingatlas.garud.data.PageGrid
import com.paraglidingatlas.garud.data.SetupShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Build 3: free box sizes, own page names, the automatic page, and saving and sharing a setup. */
class Build3Test {
    private val n = PageBox(BoxValue.CLIMB)

    @Test fun boxesOfAThirdAndTwoThirdsFillARow() {
        val third = n.sized(span = 2); val two = n.sized(span = 4)
        assertEquals(listOf(listOf(third, third, third), listOf(two, third), listOf(two), listOf(n, third)),
            PageGrid.rows(listOf(third, third, third, two, third, two, n, third)))
        assertEquals(6, n.sized(span = 6).span)
        assertTrue(n.sized(span = 6).wide)
        assertEquals(PageBox(BoxValue.CLIMB), n.sized(span = 6).sized(span = 3))
    }

    @Test fun aRowIsAsHighAsItsHighestBoxAndThePageHoldsFourNormalRows() {
        val short = n.sized(height = PageBox.SHORT); val tall = n.sized(height = PageBox.TALL)
        assertEquals(2, PageGrid.rowUnits(listOf(short, n)))
        assertEquals(16, PageGrid.fit(List(40) { short }).size) // eight short rows of two
        assertEquals(24, PageGrid.fit(List(40) { short.sized(span = 2) }).size)
        assertEquals(4, PageGrid.fit(List(9) { tall }).size) // two tall rows of two
        assertFalse(PageGrid.fits(List(8) { n } + short))
        // Seven normal boxes and a half row free: the usual box still fits; a full page takes nothing more.
        assertEquals(n, PageGrid.toAdd(List(7) { n }, BoxValue.CLIMB))
        assertNull(PageGrid.toAdd(List(8) { n }, BoxValue.CLIMB))
        // Three and a half rows used: only a short box fits.
        assertEquals(short, PageGrid.toAdd(List(6) { n } + listOf(short, short), BoxValue.CLIMB))
    }

    @Test fun sizesAndNamesSurviveTheStoredText() {
        val boxes = listOf(n.sized(span = 2, height = PageBox.SHORT), n.sized(span = 4, height = PageBox.SHORT),
            PageBox(BoxValue.ALTITUDE, wide = true).sized(height = PageBox.TALL), PageBox(BoxValue.WIND))
        val s = FlightPagesSetup.DEFAULT.withBoxes(FlightPage.CUSTOM1, boxes).withName(FlightPage.CUSTOM1, " Race; day: 1 ")
            .withName(FlightPage.CUSTOM3, "A name far too long for a tab")
        val text = s.encode()
        assertTrue(text, text.contains("custom1:climb@2_,climb@4_,alt*^,wind"))
        val back = FlightPagesSetup.decode(text)
        assertEquals(s, back)
        assertEquals(boxes, back.boxesOf(FlightPage.CUSTOM1))
        assertEquals("Race day 1", back.tabOf(FlightPage.CUSTOM1))
        assertEquals("Boxes 2", back.tabOf(FlightPage.CUSTOM2))
        assertEquals("Custom 2", back.labelOf(FlightPage.CUSTOM2))
        assertEquals(FlightPagesSetup.NAME_MAX, back.tabOf(FlightPage.CUSTOM3).length)
        assertEquals("Thermal", back.tabOf(FlightPage.THERMAL))
        // A setup saved before build 3 reads as before, and one without names stores none.
        assertFalse(FlightPagesSetup.DEFAULT.encode().contains("names"))
        assertEquals(FlightPagesSetup.DEFAULT, FlightPagesSetup.decode(FlightPagesSetup.DEFAULT.encode()))
        assertEquals("", s.withName(FlightPage.CUSTOM1, "  ").nameOf(FlightPage.CUSTOM1))
    }

    @Test fun circlingOpensThermalAndTheGlideGoesBack() {
        val th = FlightPage.THERMAL.code; val gl = FlightPage.GLIDE.code; val map = FlightPage.MAP.code; val c1 = FlightPage.CUSTOM1.code
        val pages = listOf(c1, th, gl, map)
        assertEquals(th, AutoPage.onClimb(c1, pages))
        assertNull(AutoPage.onClimb(th, pages))
        assertNull(AutoPage.onClimb(c1, listOf(c1, map))) // no Thermal page switched on
        assertEquals(c1, AutoPage.onGlide(th, pages, cameFrom = c1))
        assertEquals(gl, AutoPage.onGlide(th, pages, cameFrom = null))
        assertEquals(gl, AutoPage.onGlide(th, pages, cameFrom = FlightPage.VARIO.code)) // the page it came from is gone
        assertNull(AutoPage.onGlide(map, pages, cameFrom = c1)) // the pilot left Thermal by hand
        assertNull(AutoPage.onGlide(th, listOf(th, map), cameFrom = null))
    }

    @Test fun aSetupIsSharedAsTextAndReadBack() {
        val s = FlightPagesSetup.COMPETITION.withName(FlightPage.CUSTOM1, "Race")
        val text = SetupShare.toText(s)
        assertEquals(s, SetupShare.fromText(text))
        assertEquals(s, SetupShare.fromText("Hi,\n  > " + SetupShare.PREFIX + s.encode() + "  \nSee you at launch"))
        assertNull(SetupShare.fromText("no setup here"))
        assertNull(SetupShare.fromText(SetupShare.PREFIX + "rubbish"))
        assertNull(SetupShare.fromText(null))
    }

    @Test fun savedSetupsKeepTheNewestAndReplaceByName() {
        var text = ""
        text = SetupShare.save(text, "Comp", FlightPagesSetup.COMPETITION)
        text = SetupShare.save(text, "Evening", FlightPagesSetup.STARTER)
        text = SetupShare.save(text, "Comp", FlightPagesSetup.DEFAULT)
        val saved = SetupShare.saved(text)
        assertEquals(listOf("Comp", "Evening"), saved.map { it.name })
        assertEquals(FlightPagesSetup.DEFAULT, FlightPagesSetup.decode(saved[0].code))
        assertEquals(FlightPagesSetup.STARTER, FlightPagesSetup.decode(saved[1].code))
        repeat(10) { text = SetupShare.save(text, "S$it", FlightPagesSetup.DEFAULT) }
        assertEquals(SetupShare.MAX_SAVED, SetupShare.saved(text).size)
        assertEquals("S9", SetupShare.saved(text).first().name)
        assertEquals(SetupShare.MAX_SAVED - 1, SetupShare.saved(SetupShare.remove(text, "S9")).size)
        assertEquals("My setup", SetupShare.saved(SetupShare.save("", " ; ", FlightPagesSetup.DEFAULT)).single().name)
    }
}
