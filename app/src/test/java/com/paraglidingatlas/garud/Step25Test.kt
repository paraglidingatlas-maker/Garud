package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.DueBackLogic
import com.paraglidingatlas.garud.data.DueBackLogic.Phase
import com.paraglidingatlas.garud.data.DuePlan
import com.paraglidingatlas.garud.ui.DueBackWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** Step 25: the overdue alert ("Back by"). */
class Step25Test {
    private val h = 3_600_000L
    private val m = 60_000L
    private val utc = TimeZone.getTimeZone("UTC")
    /** 12:00 UTC on some day. */
    private val noon = 1_800_000_000_000L / (24 * h) * (24 * h) + 12 * h
    private fun plan(due: Long = noon + 4 * h) = DuePlan(dueMs = due, setMs = noon, contact = "Anna", email = "anna@example.org", synced = true, mail = true)

    @Test fun phasesFollowTheClock() {
        val p = plan()
        assertEquals(Phase.NONE, DueBackLogic.phase(null, noon))
        assertEquals(Phase.WATCHING, DueBackLogic.phase(p, noon))
        assertEquals(Phase.SOON, DueBackLogic.phase(p, p.dueMs - 10 * m))
        assertEquals(Phase.LATE, DueBackLogic.phase(p, p.dueMs + m))
        assertEquals(Phase.TOLD, DueBackLogic.phase(p, p.tellMs))
        val done = p.copy(checkedMs = p.dueMs - h)
        assertEquals(Phase.DONE, DueBackLogic.phase(done, p.dueMs))
        assertEquals(Phase.NONE, DueBackLogic.phase(done, p.dueMs + 2 * h))
        assertEquals(p.dueMs + 30 * m, p.tellMs)
    }

    @Test fun positionsAreSentWhileThePlanRuns() {
        val p = plan()
        assertTrue(DueBackLogic.wantsPositions(p, noon))
        assertTrue(DueBackLogic.wantsPositions(p, p.tellMs + 2 * h))
        assertFalse(DueBackLogic.wantsPositions(p, p.tellMs + 4 * h))
        assertFalse(DueBackLogic.wantsPositions(p.copy(checkedMs = noon + h), noon + 2 * h))
        assertFalse(DueBackLogic.wantsPositions(p.copy(refused = true), noon))
        assertFalse(DueBackLogic.wantsPositions(null, noon))
    }

    @Test fun choicesAreOnTheQuarterHour() {
        val now = noon + 7 * m
        val c = DueBackLogic.choices(now, noon + 5 * h + 22 * m)
        assertEquals(listOf(2, 3, 4, 6, null), c.map { it.hours })
        assertEquals("14:15", DueBackLogic.clock(c[0].dueMs, utc))
        assertEquals("18:15", DueBackLogic.clock(c[3].dueMs, utc))
        assertEquals("17:15", DueBackLogic.clock(c[4].dueMs, utc)) // sunset, down to the quarter
        assertTrue(c.all { DueBackLogic.acceptable(it.dueMs, now) })
        // Sunset in half an hour is no plan.
        assertEquals(4, DueBackLogic.choices(now, now + 30 * m).size)
        assertEquals(noon + 15 * m, DueBackLogic.roundUp(noon + 1))
        assertEquals(noon, DueBackLogic.roundUp(noon))
        assertFalse(DueBackLogic.acceptable(noon + 2 * m, noon))
        assertFalse(DueBackLogic.acceptable(noon + 40 * h, noon))
    }

    @Test fun onlyRealAddressesAreTaken() {
        assertEquals("", DueBackLogic.cleanEmail("  "))
        assertEquals("anna@example.org", DueBackLogic.cleanEmail(" anna@example.org "))
        for (bad in listOf("anna", "anna@", "anna@example", "a b@example.org", "a@b.cd, c@d.ef", "a@b.cd;c@d.ef", "<a@b.cd>", "x".repeat(120) + "@b.cd"))
            assertNull(bad, DueBackLogic.cleanEmail(bad))
    }

    @Test fun thePlanSurvivesBeingSaved() {
        val p = plan().copy(sos = "1414", lat = 46.7, lon = 7.8, checkedMs = noon + h, alerted = true)
        assertEquals(p, DuePlan.fromJson(p.toJson().toString()))
        val bare = DuePlan(dueMs = noon + h, setMs = noon)
        assertEquals(bare, DuePlan.fromJson(bare.toJson().toString()))
        assertNull(DuePlan.fromJson("not json"))
        assertNull(DuePlan.fromJson(null))
    }

    @Test fun theMessageToTheContactSaysWhenAndWhat() {
        val t = DueBackLogic.planText("Paul", plan().copy(sos = "1414"), "https://example.org/live/#abc", utc)
        assertTrue(t, t.startsWith("Paul is going paragliding and plans to be back by 16:00."))
        assertTrue(t, t.contains("No word by 16:30? Call."))
        assertTrue(t, t.contains("The emergency number there is 1414."))
        assertTrue(t, t.contains("Last position: https://example.org/live/#abc"))
        val bare = DueBackLogic.planText("", plan(), null, utc)
        assertTrue(bare, bare.startsWith("Pilot is going"))
        assertFalse(bare, bare.contains("Last position"))
    }

    @Test fun theServersAnswersAreRead() {
        assertEquals(true, DueBackLogic.mailFrom("""{"at": 1, "mail": true, "tell": 2}"""))
        assertEquals(false, DueBackLogic.mailFrom("""{"mail": false}"""))
        assertNull(DueBackLogic.mailFrom("oops"))
        assertTrue(DueBackLogic.alertedFrom("""{"alerted": true}"""))
        assertFalse(DueBackLogic.alertedFrom("""{"alerted": false}"""))
        assertFalse(DueBackLogic.alertedFrom(""))
    }

    @Test fun theScreenNeverPromisesWhatIsNotSo() {
        val p = plan()
        assertFalse(DueBackWords.warn(p, noon))
        assertTrue(DueBackWords.line(p, noon).contains("Anna gets an e-mail at"))
        // Not at the server yet: nobody is watching, and it says so.
        val unsent = p.copy(synced = false, mail = null)
        assertTrue(DueBackWords.warn(unsent, noon))
        assertTrue(DueBackWords.line(unsent, noon).startsWith("Not sent yet"))
        // No address, or the service cannot e-mail: nobody is told, and it says so.
        assertTrue(DueBackWords.line(p.copy(email = ""), noon).startsWith("No e-mail address for Anna"))
        assertTrue(DueBackWords.warn(p.copy(email = ""), noon))
        assertTrue(DueBackWords.line(p.copy(mail = false), noon).startsWith("Garud's e-mail is not switched on"))
        assertTrue(DueBackWords.line(p.copy(refused = true), noon).contains("never reached"))
        assertTrue(DueBackWords.line(p, p.tellMs + m).startsWith("Anna is being told now"))
        assertTrue(DueBackWords.warn(p, p.dueMs + m))
        // After the check-in.
        val done = p.copy(checkedMs = p.dueMs + 40 * m, alerted = true)
        assertTrue(DueBackWords.title(done, p.dueMs + 41 * m).startsWith("Checked in at"))
        assertTrue(DueBackWords.line(done, p.dueMs + 41 * m).contains("all-clear"))
        assertTrue(DueBackWords.line(done.copy(alerted = false), p.dueMs + 41 * m).startsWith("Nobody was told"))
        assertTrue(DueBackWords.line(done.copy(synced = false), p.dueMs + 41 * m).startsWith("Not sent yet"))
        assertEquals("your contact", DueBackWords.who(p.copy(contact = "")))
    }
}
