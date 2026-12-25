package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.game.ActivityEntry
import com.paraglidingatlas.garud.game.ActivityKind
import com.paraglidingatlas.garud.game.ActivityLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** G0, E3: the ground-habit log. */
class G0ActivityTest {
    @Test
    fun appendKeepsTimeOrder() {
        var log = emptyList<ActivityEntry>()
        log = ActivityLog.append(log, ActivityEntry(2000, ActivityKind.GONOGO_OPENED))
        log = ActivityLog.append(log, ActivityEntry(1000, ActivityKind.SITE_OPENED, "kerio-valley"))
        assertEquals(listOf(1000L, 2000L), log.map { it.t })
        assertEquals(log, ActivityLog.decode(ActivityLog.encode(log)))
    }

    @Test
    fun theCapDropsTheOldest() {
        var log = emptyList<ActivityEntry>()
        for (i in 0 until ActivityLog.CAP + 25) log = ActivityLog.append(log, ActivityEntry(i.toLong(), ActivityKind.BREATHING_DONE))
        assertEquals(ActivityLog.CAP, log.size)
        assertEquals(25L, log.first().t)
        assertEquals(3, ActivityLog.append(listOf(ActivityEntry(1, ActivityKind.PREFLIGHT_DONE), ActivityEntry(2, ActivityKind.PREFLIGHT_DONE),
            ActivityEntry(3, ActivityKind.PREFLIGHT_DONE)), ActivityEntry(4, ActivityKind.PREFLIGHT_DONE), cap = 3).size)
    }

    @Test
    fun aBrokenFileReadsAsEmpty() {
        assertTrue(ActivityLog.decode("{not json").isEmpty())
        assertTrue(ActivityLog.decode(null).isEmpty())
        assertTrue(ActivityLog.decode("").isEmpty())
        // An unknown kind (a later version) is left out; the rest reads.
        val text = """{"version":1,"entries":[{"t":5,"kind":"LATER_THING"},{"t":6,"kind":"FLYABLE_OPENED"},{"kind":"GONOGO_OPENED"}]}"""
        assertEquals(listOf(ActivityEntry(6, ActivityKind.FLYABLE_OPENED)), ActivityLog.decode(text))
    }

    @Test
    fun mergeIsTheUnionInOrder() {
        val a = listOf(ActivityEntry(1, ActivityKind.PREFLIGHT_DONE), ActivityEntry(3, ActivityKind.GONOGO_OPENED))
        val b = listOf(ActivityEntry(2, ActivityKind.SITE_OPENED, "bir-billing"), ActivityEntry(3, ActivityKind.GONOGO_OPENED))
        assertEquals(listOf(1L, 2L, 3L), ActivityLog.merge(a, b).map { it.t })
    }
}
