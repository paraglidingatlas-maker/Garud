package com.paraglidingatlas.garud

// Wave 5, R8: crash reports and feedback: scrubbing, the files kept, the pilot's choice and sending.

import com.paraglidingatlas.garud.data.ReportPayload
import com.paraglidingatlas.garud.data.ReportSend
import com.paraglidingatlas.garud.data.ReportSender
import com.paraglidingatlas.garud.data.Reports
import com.paraglidingatlas.garud.data.Scrub
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ReportsTest {
    @Test fun scrubRemovesPositionsNumbersMailAndNames() {
        val s = Scrub.text(
            "Fix at 46.123456, 8.654321 near lat=-1.2345 lon=36.81; igc 4612345N00812345E; call +41 79 123 45 67 or " +
                "0712-345678; mail anna.k@example.com; pilot Anna Kamau",
            listOf("Anna Kamau", "Jo")
        )
        listOf("46.12", "8.654", "1.2345", "36.81", "4612345", "123 45 67", "345678", "example.com", "Anna Kamau").forEach {
            assertFalse("$it left in: $s", s.contains(it))
        }
        assertTrue(s.contains(Scrub.PLACE))
        assertTrue(s.contains(Scrub.NUMBER))
        assertTrue(s.contains(Scrub.MAIL))
        assertTrue(s.contains(Scrub.NAME))
        // Short names are not used (they would eat ordinary words).
        assertTrue(Scrub.text("Join the group", listOf("Jo")).contains("Join"))
    }

    @Test fun scrubKeepsTheStackTraceReadable() {
        val trace = "java.lang.IllegalStateException: index 3 of 2\n\tat com.paraglidingatlas.garud.data.Stats.summarise(Stats.kt:123)\n" +
            "\tat com.paraglidingatlas.garud.record.FlightRecorder.stop(FlightRecorder.kt:88)"
        assertEquals(trace, Scrub.text(trace))
    }

    @Test fun crashTextHasTheFactsAndNoPosition() {
        val e = IllegalArgumentException("bad fix 46.123456,8.654321 from +254700123456")
        val t = Reports.crashText(e, "main", "0.1.40", "14 (API 34)", "samsung SM-G991B", recording = true, nowMs = 1798106400000L, names = listOf("Anna"))
        assertTrue(t.startsWith("Garud crash report\nTime: 2026-12-24 10:00 UTC\nApp: 0.1.40\nAndroid: 14 (API 34)\nPhone: samsung SM-G991B\nRecording: yes\nThread: main\n"))
        assertTrue(t.contains("IllegalArgumentException"))
        assertTrue(t.contains("ReportsTest"))
        assertFalse(t.contains("46.12"))
        assertFalse(t.contains("700123456"))
        assertTrue(Reports.crashText(RuntimeException("x".repeat(30_000)), "t", "", "", "", false, 0).length <= Reports.MAX_TEXT)
    }

    private fun tmp(): File = Files.createTempDirectory("reports").toFile()

    @Test fun atMostTwentyFilesAreKeptOldestGoFirst() {
        val d = tmp()
        try {
            for (i in 0 until 25) Reports.writeCrash(d, "crash $i", 1_000_000L + i * 1000)
            Reports.writeFeedback(d, "feedback", 2_000_000L)
            val files = Reports.files(d)
            assertEquals(Reports.MAX_FILES, files.size)
            assertEquals("crash 6", Reports.asking(d).first().readText())
            assertEquals("feedback", Reports.queued(d).single().readText())
            assertEquals(Reports.KIND_FEEDBACK, Reports.kindOf(Reports.queued(d).single()))
        } finally { d.deleteRecursively() }
    }

    @Test fun theChoiceDecidesWhatHappensToCrashReports() {
        val d = tmp()
        try {
            Reports.writeCrash(d, "a", 1000)
            assertEquals(1, Reports.applyChoice(d, 0)) // ask: waits for the card
            assertEquals(0, Reports.applyChoice(d, -1)) // never: deleted
            assertTrue(Reports.files(d).isEmpty())
            Reports.writeCrash(d, "b", 2000)
            assertEquals(0, Reports.applyChoice(d, 1)) // always: queued to send
            assertEquals(Reports.KIND_CRASH, Reports.kindOf(Reports.queued(d).single()))
            // Feedback the pilot sent is never thrown away by "never send crash reports".
            Reports.writeFeedback(d, "f", 3000)
            Reports.applyChoice(d, -1)
            assertEquals(2, Reports.queued(d).size)
        } finally { d.deleteRecursively() }
    }

    @Test fun sendingRemovesSentAndRefusedReportsAndKeepsTheRestForLater() = runBlocking {
        val d = tmp()
        try {
            Reports.writeFeedback(d, "one", 1000)
            Reports.writeFeedback(d, "two", 2000)
            Reports.writeFeedback(d, "three", 3000)
            val seen = ArrayList<ReportPayload>()
            val answers = ArrayDeque(listOf(ReportSend.SENT, ReportSend.DROP, ReportSend.RETRY))
            val sender = ReportSender { seen += it; answers.removeFirst() }
            assertEquals(1, Reports.sendQueued(d, "install1234", sender))
            assertEquals(listOf("one", "two", "three"), seen.map { it.text })
            assertTrue(seen.all { it.install == "install1234" && it.kind == Reports.KIND_FEEDBACK })
            assertEquals("three", Reports.queued(d).single().readText()) // offline: tried again next open
            assertEquals(0, Reports.sendQueued(d, "install1234", null)) // no service in this build: kept
            assertEquals(1, Reports.queued(d).size)
            assertEquals(1, Reports.sendQueued(d, "install1234") { ReportSend.SENT })
            assertTrue(Reports.files(d).isEmpty())
        } finally { d.deleteRecursively() }
    }
}
