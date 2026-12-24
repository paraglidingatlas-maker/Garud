package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.ui.Router
import com.paraglidingatlas.garud.ui.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterTest {

    @Test
    fun backGoesOneStepAndStopsAtHome() {
        val r = Router()
        r.open(Screen.Goal)
        r.open(Screen.Map)
        assertEquals(Screen.Map, r.current)
        assertTrue(r.back())
        assertEquals(Screen.Goal, r.current) // the map opened from the goal screen goes back to it
        assertTrue(r.back())
        assertEquals(Screen.Home, r.current)
        assertFalse(r.back())
        assertEquals(listOf(Screen.Home), r.stack.value)
    }

    @Test
    fun replaceAndHome() {
        val r = Router()
        r.open(Screen.Debrief("a"))
        r.open(Screen.Finding("a", 0))
        r.replace(Screen.Finding("a", 1))
        assertEquals(listOf(Screen.Home, Screen.Debrief("a"), Screen.Finding("a", 1)), r.stack.value)
        r.back()
        assertEquals(Screen.Debrief("a"), r.current)
        r.open(Screen.Debrief("a")) // already showing: no second copy
        assertEquals(2, r.stack.value.size)
        r.home()
        assertEquals(listOf(Screen.Home), r.stack.value)
        r.replace(Screen.Settings) // home is never replaced away
        assertEquals(listOf(Screen.Home, Screen.Settings), r.stack.value)
    }

    @Test
    fun savedFlightOpensOverHome() {
        val r = Router()
        r.open(Screen.Settings)
        r.resetTo(Screen.Debrief("20261223-101500"))
        assertEquals(listOf(Screen.Home, Screen.Debrief("20261223-101500")), r.stack.value)
    }

    @Test
    fun stackSurvivesSaving() {
        val r = Router()
        listOf(Screen.Debrief("demo-1"), Screen.Finding("demo-1", 2), Screen.Strap, Screen.Goal, Screen.Map, Screen.Sos, Screen.Settings)
            .forEach { r.open(it) }
        val back = Router.restore(r.save())
        assertEquals(r.stack.value, back.stack.value)
        // Unknown or damaged entries are dropped, and home is always there.
        assertEquals(listOf(Screen.Home, Screen.Goal), Router.restore("record\ngoal\nfinding/x/abc\ndebrief/").stack.value)
        assertEquals(listOf(Screen.Home), Router.restore(null).stack.value)
        assertNull(Screen.parse("finding/-1/a"))
    }

    @Test
    fun thermalAndStatsKeysRoundTrip() {
        val r = Router()
        listOf(Screen.Debrief("demo-1"), Screen.Thermal("demo-1", 3), Screen.Stats).forEach { r.open(it) }
        assertEquals(r.stack.value, Router.restore(r.save()).stack.value)
        assertEquals(Screen.Thermal("20261223-101500", 0), Screen.parse("thermal/0/20261223-101500"))
        assertNull(Screen.parse("thermal/-2/a"))
        assertNull(Screen.parse("thermal/1/"))
    }
}
