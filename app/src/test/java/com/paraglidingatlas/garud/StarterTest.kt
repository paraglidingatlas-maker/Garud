package com.paraglidingatlas.garud

// Starter Garud (28 Dec 2026): the short home, the simple flight page and the "Way back" box for student and new pilots.

import com.paraglidingatlas.garud.data.BoxValue
import com.paraglidingatlas.garud.data.FlightPage
import com.paraglidingatlas.garud.data.FlightPagesSetup
import com.paraglidingatlas.garud.data.Glide
import com.paraglidingatlas.garud.data.PageGrid
import com.paraglidingatlas.garud.data.Starter
import com.paraglidingatlas.garud.ui.BentoLayouts
import com.paraglidingatlas.garud.ui.BoxInputs
import com.paraglidingatlas.garud.ui.BoxTone
import com.paraglidingatlas.garud.ui.Moment
import com.paraglidingatlas.garud.ui.Sz
import com.paraglidingatlas.garud.ui.TileId
import com.paraglidingatlas.garud.ui.Units
import com.paraglidingatlas.garud.ui.boxText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StarterTest {
    @Test
    fun onlyStudentAndNewPilotsAreStarters() {
        assertTrue(Starter.isStarter("student")); assertTrue(Starter.isStarter("new"))
        listOf("", "club", "xc", "comp", "nonsense").forEach { assertFalse(it, Starter.isStarter(it)) }
    }

    @Test
    fun aStarterFliesWithTheSimplePageThenTheMap() {
        val s = FlightPagesSetup.decode("", "new")
        assertEquals(listOf(FlightPage.SIMPLE, FlightPage.MAP), s.visible(hasTask = false))
        assertEquals(listOf(FlightPage.SIMPLE, FlightPage.MAP), s.visible(hasTask = true))
        // Every other page is still there to switch on.
        assertEquals(FlightPage.entries.toSet(), s.pages.map { it.page }.toSet())
        assertEquals(FlightPage.entries.size, s.pages.size)
        // The simple page fits the grid and survives being saved and read back.
        assertEquals(4, PageGrid.rows(s.boxesOf(FlightPage.SIMPLE)).size)
        assertEquals(s.boxesOf(FlightPage.SIMPLE), PageGrid.fit(s.boxesOf(FlightPage.SIMPLE)))
        assertEquals(s.visible(false), FlightPagesSetup.decode(s.switch(FlightPage.THERMAL, true).switch(FlightPage.THERMAL, false).encode(), "new").visible(false))
    }

    @Test
    fun everyoneElseKeepsTheFullPagesAndOwnSetupsAreKept() {
        listOf("", "club", "xc", "comp").forEach {
            assertEquals(it, listOf(FlightPage.THERMAL, FlightPage.GLIDE, FlightPage.MAP), FlightPagesSetup.decode("", it).visible(false))
        }
        // A setup the pilot saved wins over the level, and an older saved setup gains the Simple page switched off.
        val own = FlightPagesSetup.decode("1;pages:vario,thermal", "student")
        assertEquals(listOf(FlightPage.VARIO, FlightPage.THERMAL), own.visible(false))
        assertFalse(own.isOn(FlightPage.SIMPLE))
        assertEquals(FlightPage.entries.size, own.pages.size)
    }

    @Test
    fun theStarterHomeIsShortAndNeedsNoStrap() {
        val body = setOf(TileId.PULSE, TileId.HRV, TileId.SLEEP, TileId.READY, TileId.STRAP, TileId.BREATHE)
        Moment.entries.forEach { m ->
            val l = BentoLayouts.defaultsFor("student").getValue(m)
            assertTrue("$m has ${l.size} tiles", l.size <= 5)
            assertTrue("$m", l.none { it.first in body })
            assertTrue("$m", l.any { it.first == TileId.START })
            l.forEach { (t, sz) -> assertTrue("$m $t $sz", sz in t.sizes) }
            assertEquals(l, BentoLayouts.decode(BentoLayouts.encode(l)))
        }
        assertEquals(BentoLayouts.defaults, BentoLayouts.defaultsFor(""))
        assertEquals(BentoLayouts.defaults, BentoLayouts.defaultsFor("comp"))
    }

    @Test
    fun pulseJoinsTheStarterHomeOnlyWithAStrap() {
        val l = BentoLayouts.starter.getValue(Moment.LAUNCH)
        assertEquals(l, BentoLayouts.withPulse(l, strapConnected = false))
        val with = BentoLayouts.withPulse(l, strapConnected = true)
        assertEquals(l + (TileId.PULSE to Sz.M), with)
        assertEquals(with, BentoLayouts.withPulse(with, strapConnected = true))
    }

    @Test
    fun theWayBackBoxSaysWhereHowFarAndWhetherItIsInReach() {
        val m = Units.METRIC
        fun box(i: BoxInputs) = boxText(BoxValue.WAY_BACK, i, m)
        val easy = box(BoxInputs(hasFix = true, backName = "take-off", backDistM = 2_400.0, backReach = Glide.Reach.EASY))
        assertEquals("to take-off · within glide", easy.note); assertEquals(BoxTone.NORMAL, easy.tone)
        val tight = box(BoxInputs(hasFix = true, backName = "Landing", backDistM = 3_100.0, backReach = Glide.Reach.TIGHT))
        assertEquals("to Landing · tight", tight.note); assertEquals(BoxTone.WARN, tight.tone)
        val out = box(BoxInputs(hasFix = true, backName = "take-off", backDistM = 9_000.0, backReach = Glide.Reach.NO))
        assertEquals("to take-off · out of glide", out.note); assertEquals(BoxTone.WARN, out.tone)
        val unknown = box(BoxInputs(hasFix = true, backName = "take-off", backDistM = 900.0, backReach = Glide.Reach.UNKNOWN))
        assertEquals("to take-off", unknown.note)
        val noFix = box(BoxInputs())
        assertEquals("—", noFix.value); assertEquals("to take-off", noFix.note)
    }
}
