package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.record.SpeechPriority.ALERT
import com.paraglidingatlas.garud.record.SpeechPriority.EVENT
import com.paraglidingatlas.garud.record.SpeechPriority.ROUTINE
import com.paraglidingatlas.garud.record.SpeechQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechQueueTest {

    @Test
    fun alertsFirstThenEventsThenRoutine() {
        val q = SpeechQueue()
        q.offer("Altitude 2 400", ROUTINE, "altitude", 0)
        q.offer("Take-off", EVENT, "takeoff", 100)
        q.offer("Airspace ahead", ALERT, "airspace", 200)
        assertEquals("Airspace ahead", q.next(300, 0.0, true)!!.text)
        assertEquals("Take-off", q.next(300, 0.0, true)!!.text)
        assertEquals("Altitude 2 400", q.next(300, 0.0, true)!!.text)
        assertNull(q.next(300, 0.0, true))
    }

    @Test
    fun aNewerLineReplacesTheOldOneWithTheSameKey() {
        val q = SpeechQueue()
        q.offer("Altitude 2 400", ROUTINE, "altitude", 0)
        q.offer("Altitude 2 450", ROUTINE, "altitude", 1_000)
        assertEquals(1, q.size)
        assertEquals("Altitude 2 450", q.next(2_000, null, false)!!.text)
    }

    @Test
    fun atMostOneRoutineLineEveryTwentySeconds() {
        val q = SpeechQueue()
        q.offer("Altitude 2 400", ROUTINE, "altitude", 0, ttlMs = 60_000)
        q.offer("Climb 1.2", ROUTINE, "climb", 0, ttlMs = 60_000)
        assertEquals("Altitude 2 400", q.next(1_000, null, false)!!.text)
        assertNull(q.next(10_000, null, false))
        // Events are not held back by the routine gap.
        q.offer("Landed", EVENT, "landing", 12_000)
        assertEquals("Landed", q.next(12_000, null, false)!!.text)
        assertNull(q.next(20_999, null, false))
        assertEquals("Climb 1.2", q.next(21_000, null, false)!!.text)
    }

    @Test
    fun quietInAStrongClimb() {
        val q = SpeechQueue()
        q.offer("Altitude 2 400", ROUTINE, "altitude", 0, ttlMs = 60_000)
        q.offer("Take-off", EVENT, "takeoff", 0)
        assertEquals("Take-off", q.next(1_000, 2.3, true)!!.text)
        assertNull(q.next(2_000, 2.3, true))                 // waits while climbing hard
        assertEquals("Altitude 2 400", q.next(3_000, 2.3, false)!!.text) // option off: speaks
        q.offer("Altitude 2 500", ROUTINE, "altitude", 30_000)
        assertEquals("Altitude 2 500", q.next(30_000, 1.2, true)!!.text) // climb eased
    }

    @Test
    fun expiredLinesAreDropped() {
        val q = SpeechQueue()
        q.offer("Altitude 2 400", ROUTINE, "altitude", 0, ttlMs = 5_000)
        q.offer("Take-off", EVENT, "takeoff", 0, ttlMs = 5_000)
        assertNull(q.next(5_000, null, false))
        assertEquals(0, q.size)
    }

    @Test
    fun alertsCutRoutineButNotEvents() {
        val q = SpeechQueue()
        assertFalse(q.shouldCut(ROUTINE, 0))
        q.offer("Airspace ahead", ALERT, "airspace", 0)
        assertTrue(q.shouldCut(ROUTINE, 100))
        assertFalse(q.shouldCut(EVENT, 100))
        assertFalse(q.shouldCut(ALERT, 100))
        assertFalse(q.shouldCut(ROUTINE, 31_000)) // the alert has expired
    }

    @Test
    fun aStuckLineIsStoppedAfterFifteenSeconds() {
        assertFalse(SpeechQueue.overrun(1_000, 16_000))
        assertTrue(SpeechQueue.overrun(1_000, 16_001))
    }

    @Test
    fun theLoopRunsOnlyWhenThereIsSomethingToDo() {
        assertFalse(SpeechQueue.keepRunning(voiceInFlight = false, queued = false, speaking = false, test = false, releasing = false))
        assertTrue(SpeechQueue.keepRunning(true, false, false, false, false))
        assertTrue(SpeechQueue.keepRunning(false, true, false, false, false))
        assertTrue(SpeechQueue.keepRunning(false, false, true, false, false))
        assertTrue(SpeechQueue.keepRunning(false, false, false, true, false))
        assertTrue(SpeechQueue.keepRunning(false, false, false, false, true))
    }
}
