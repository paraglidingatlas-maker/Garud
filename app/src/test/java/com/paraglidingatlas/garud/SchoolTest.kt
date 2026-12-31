package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.GuideNote
import com.paraglidingatlas.garud.data.LiveJson
import com.paraglidingatlas.garud.data.LiveResult
import com.paraglidingatlas.garud.data.MyGroup
import com.paraglidingatlas.garud.data.PilotReady
import com.paraglidingatlas.garud.data.SampleSchool
import com.paraglidingatlas.garud.data.School
import com.paraglidingatlas.garud.data.SchoolJson
import com.paraglidingatlas.garud.data.SchoolState
import com.paraglidingatlas.garud.data.SchoolStore
import com.paraglidingatlas.garud.data.SignOff
import com.paraglidingatlas.garud.data.TourRole
import com.paraglidingatlas.garud.data.TourSample
import com.paraglidingatlas.garud.data.TourTag
import com.paraglidingatlas.garud.ui.Screen
import com.paraglidingatlas.garud.ui.schoolLine
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Wave 8, 8.3: the guide and school dashboard. */
class SchoolTest {

    private fun tag(code: String, sample: Boolean = false) = TourTag(code, "Kerio", TourRole.PILOT, sample)

    @Test fun onlyThisGroupsRealFlightsAreSentOldestFirst() {
        val ids = listOf("20270121-090000", "20270119-101500", "20270120-120000", "demo-20270118-100000", "20270101-100000")
        val tags = mapOf(
            "20270121-090000" to tag("KENYA2"), "20270119-101500" to tag("KENYA2"), "20270120-120000" to tag("OTHER9"),
            "demo-20270118-100000" to tag("KENYA2"), "20270101-100000" to tag("KENYA2", sample = true)
        )
        assertEquals(listOf("20270119-101500", "20270121-090000"), School.toShare(ids, tags, "KENYA2", emptySet()))
        assertEquals(listOf("20270121-090000"), School.toShare(ids, tags, "KENYA2", setOf("20270119-101500")))
        assertTrue(School.toShare(ids, tags, "NOBODY", emptySet()).isEmpty())
    }

    @Test fun neverMoreThanTheServiceKeepsForOnePilot() {
        val ids = (1..50).map { "202701%02d-100000".format(it % 28 + 1) + it }
        val tags = ids.associateWith { tag("KENYA2") }
        assertEquals(School.MAX_FLIGHTS, School.toShare(ids, tags, "KENYA2", emptySet()).size)
        val shared = ids.take(38).toSet()
        assertEquals(2, School.toShare(ids, tags, "KENYA2", shared).size)
    }

    @Test fun aDeletedFlightIsTakenBack() {
        assertEquals(listOf("b"), School.toTakeBack(listOf("a", "c"), setOf("a", "b")))
        assertTrue(School.toTakeBack(listOf("a"), emptySet()).isEmpty())
    }

    @Test fun choicesBelongToOneGroup() {
        val s = SchoolState(code = "KENYA2", trackId = "t1", asked = true, shareFlights = true, shareReady = true,
            shared = setOf("f1"), readySent = 5, notes = mapOf("f1" to listOf(GuideNote(1, 10, "x", 1))),
            signoffs = listOf(SignOff("soaring", "", "A", 1, "Kerio")))
        assertEquals(s, s.forGroup("KENYA2", "t1"))
        val newTrack = s.forGroup("KENYA2", "t2")
        assertTrue(newTrack.shareFlights && newTrack.shared.isEmpty() && newTrack.readySent == 0L)
        val next = s.forGroup("BIR777", "t1")
        assertFalse(next.asked || next.shareFlights || next.shareReady)
        assertTrue(next.shared.isEmpty())
        assertEquals("what the guide wrote stays", s.notes, next.notes)
        assertEquals(s.signoffs, next.signoffs)
    }

    @Test fun whatTheGuideWroteIsMergedAndKept() {
        val old = SchoolState(code = "KENYA2",
            notes = mapOf("f1" to listOf(GuideNote(1, 10, "old", 1), GuideNote(2, 20, "removed by the guide", 2)), "gone" to listOf(GuideNote(9, null, "kept", 3))),
            signoffs = listOf(SignOff("soaring", "", "A", 1, "Bir 2026"), SignOff("big_ears", "", "B", 2, "Kerio")))
        val answer = MyGroup("KENYA2", mapOf("f1" to listOf(GuideNote(1, 10, "old", 1)), "f2" to emptyList()),
            listOf(SignOff("top_landing", "nice", "B", 5)))
        val m = School.merge(old, answer, "Kerio")
        assertEquals(listOf("old"), m.notes["f1"]!!.map { it.text })
        assertEquals("a flight the service no longer lists keeps its comments", 1, m.notes["gone"]!!.size)
        assertNull(m.notes["f2"])
        assertEquals(setOf("soaring" to "Bir 2026", "top_landing" to "Kerio"), m.signoffs.map { it.skill to it.group }.toSet())
        assertEquals(old, School.merge(old, MyGroup(null, emptyMap(), emptyList()), "Kerio"))
        assertEquals(2, m.noteCount)
    }

    @Test fun stateSurvivesSavingAndBrokenFiles() {
        val s = SchoolState("KENYA2", "abc", true, true, false, setOf("b", "a"), 77,
            mapOf("f1" to listOf(GuideNote(4, null, "whole \"flight\"", 9), GuideNote(5, 62, "at a moment", 10))),
            listOf(SignOff("soaring", "held the ridge", "Aninder", 11, "Kerio")))
        assertEquals(s, SchoolStore.decode(SchoolStore.encode(s)))
        assertEquals(SchoolState(), SchoolStore.decode("not json"))
        assertEquals(SchoolState(), SchoolStore.decode(null))
    }

    @Test fun notesReadInTheFlightsOrder() {
        val l = listOf(GuideNote(1, null, "whole", 5), GuideNote(2, 900, "late", 1), GuideNote(3, 30, "early", 9))
        assertEquals(listOf("early", "late", "whole"), School.ordered(l).map { it.text })
        assertEquals("0:45", School.clock(45))
        assertEquals("12:05", School.clock(725))
        assertEquals("1:02:10", School.clock(3730))
        assertEquals(2, School.nearest(listOf(0, 10, 20, 30), 22))
        assertEquals(-1, School.nearest(emptyList(), 5))
    }

    @Test fun readinessCountsOnlyToday() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        val noon = 1_800_000_000_000L - 1_800_000_000_000L % 86_400_000L + 12 * 3_600_000L
        assertTrue(School.sameDay(noon - 3_600_000L, noon, cal))
        assertFalse(School.sameDay(noon - 13 * 3_600_000L, noon, cal))
        val now = System.currentTimeMillis()
        assertEquals("Readiness 72 of 100", School.readyLine(PilotReady(72, "", now), now))
        assertEquals("Readiness check done", School.readyLine(PilotReady(null, "", now), now))
        assertEquals("No readiness check today", School.readyLine(PilotReady(72, "", now - 3 * 86_400_000L), now))
        assertEquals("No readiness check today", School.readyLine(null, now))
    }

    @Test fun theServicesAnswersAreRead() {
        val g = LiveJson.group("""{"name":"Kerio","pilots":[
            {"id":"aaaaaaaaaaaaaaaa","name":"Asha","state":"ground","ready":{"score":72,"word":"","focus":"Short on sleep"},"ready_at":1800000000000,"flights":2,"signed":1},
            {"id":"bbbbbbbbbbbbbbbb","name":"Ben","state":"flying","ready":null,"ready_at":null}]}""")
        assertEquals(PilotReady(72, "Short on sleep", 1_800_000_000_000L), g.pilots[0].ready)
        assertEquals(2, g.pilots[0].flights); assertEquals(1, g.pilots[0].signed)
        assertNull(g.pilots[1].ready); assertEquals(0, g.pilots[1].flights)

        val my = SchoolJson.my("""{"code":"KENYA2","flights":[{"fid":"f1","notes":[{"id":3,"t":120,"text":"Good","at":5},{"id":4,"t":null,"text":"All","at":6}]}],
            "signoffs":[{"skill":"big_ears","note":"clean","by":"Aninder","at":7}]}""")
        assertEquals("KENYA2", my.code)
        assertEquals(listOf(120, null), my.notes["f1"]!!.map { it.tS })
        assertEquals(SignOff("big_ears", "clean", "Aninder", 7), my.signoffs.single())
        assertNull(SchoolJson.my("""{"code":null}""").code)

        val card = SchoolJson.pilot("""{"flights":[{"id":9,"fid":"f1","start":1800000000000,"dur":3600,"dist":12.5,"maxAlt":2900,"site":"Kerio View","date":"19 January 2027","pulse":true,"notes":2,"sample":false}],"signoffs":[]}""")
        assertEquals(9L, card.flights.single().id)
        assertTrue(card.flights.single().pulse)

        val f = SchoolJson.flight("""{"id":9,"fid":"f1","site":"Kerio","date":"d","start":1,"dur":20,"dist":1.5,"maxAlt":2200,"maxClimb":2.1,
            "t":[0,10,20],"lat":[0.5,0.51,0.52],"lon":[35.5,35.51,35.52],"alt":[2100,2150,2200],"v":[12,-8,0],"s":[10,-1,60],
            "notes":[{"id":1,"t":10,"text":"x","at":2}]}""")
        assertEquals(listOf(1.2, -0.8, 0.0), f.climb)
        assertEquals(listOf(10, -1, 60), f.pulse)
        assertEquals(1, f.notes.size)
        // A flight with no times or pulse still opens; a broken one does not.
        val bare = SchoolJson.flight(JSONObject("""{"dur":100,"lat":[1,2,3],"lon":[3,4,5]}"""))!!
        assertEquals(listOf(0, 50, 100), bare.t)
        assertNull(bare.pulse)
        assertNull(SchoolJson.flight(JSONObject("""{"lat":[1,2],"lon":[3]}""")))
        assertEquals(JSONObject.NULL, SchoolJson.readyOut(PilotReady(null, "x", 1)).get("score"))
    }

    @Test fun theSampleGroupHasFlightsCommentsAndSignOffs() = runBlocking {
        val now = System.currentTimeMillis()
        val group = TourSample.group(now)
        val first = group.pilots.first { it.id == "${TourSample.ID_PREFIX}1" }
        assertEquals(2, first.flights)
        assertNotNull(first.ready)
        assertTrue(schoolLine(first, now).startsWith("Readiness 82 of 100 · 2 flights shown"))
        assertEquals("No readiness check today · no flights shown", schoolLine(group.pilots.first { it.id == "${TourSample.ID_PREFIX}4" }, now))

        val card = (SampleSchool.groupPilot("x", "", first.id) as LiveResult.Ok).value
        assertEquals(2, card.flights.size)
        assertTrue(card.flights[0].startMs > card.flights[1].startMs)
        val fid = card.flights.first { it.notes > 0 }.id
        val f = (SampleSchool.groupFlight("x", "", fid) as LiveResult.Ok).value
        assertTrue(f.sample && f.t.size > 100 && f.t.size == f.lat.size && f.pulse != null)
        assertTrue(f.maxAltM > 2350 && f.distKm > 1.0)
        val id = (SampleSchool.groupAddNote("x", "", fid, 300, "  Nice turn  ") as LiveResult.Ok).value
        assertTrue((SampleSchool.groupFlight("x", "", fid) as LiveResult.Ok).value.notes.any { it.id == id && it.text == "Nice turn" })
        SampleSchool.groupDeleteNote("x", "", id)
        assertFalse((SampleSchool.groupFlight("x", "", fid) as LiveResult.Ok).value.notes.any { it.id == id })
        SampleSchool.groupSign("x", "", first.id, "big_ears", "clean", "Me")
        assertTrue((SampleSchool.groupPilot("x", "", first.id) as LiveResult.Ok).value.signoffs.any { it.skill == "big_ears" && it.by == "Me" })
        SampleSchool.groupUnsign("x", "", first.id, "big_ears")
        assertFalse((SampleSchool.groupPilot("x", "", first.id) as LiveResult.Ok).value.signoffs.any { it.skill == "big_ears" })
        assertEquals(School.NO_FLIGHT, (SampleSchool.groupFlight("x", "", 99) as LiveResult.Failed).code)
    }

    @Test fun theNewScreensHaveRoutes() {
        assertEquals(Screen.TourPilot("aaaaaaaaaaaaaaaa"), Screen.parse(Screen.TourPilot("aaaaaaaaaaaaaaaa").key))
        assertEquals(Screen.GuideFlight(42), Screen.parse(Screen.GuideFlight(42).key))
        assertNull(Screen.parse("guideflight/abc"))
    }

    @Test fun theNewestSignOffOfASkillWins() {
        val m = School.bySkill(listOf(SignOff("soaring", "old", "A", 1, "g1"), SignOff("soaring", "new", "B", 9, "g2"), SignOff("xc", "", "A", 3)))
        assertEquals("new", m["soaring"]!!.note)
        assertEquals(2, m.size)
    }
}
