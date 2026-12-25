package com.paraglidingatlas.garud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * G0.3, safety rule 1: nothing from the game runs, shows, speaks or vibrates in the air, and the game posts no
 * notifications at all. The game folder never names the voice, the vario sound, vibration, notifications or toasts,
 * and reads the recorder in one place only: the guard in GameSync.
 */
class G0NothingInTheAirTest {
    private val dir = File("src/main/java/com/paraglidingatlas/garud/game")
    /** Review fix: the game's own screens are checked too. */
    private val gameUi = (listOf("TakeoffVerdict.kt", "GameCheckScreen.kt", "CutRecording.kt") + G1_UI).map { File("src/main/java/com/paraglidingatlas/garud/ui", it) }

    companion object {
        /** G1: the game's new screens and pieces (safety rule 1). Builders add every new ui file of theirs here. */
        val G1_UI = listOf(
            "ProgressScreen.kt", "TrophyScreen.kt", "TrophyUi.kt", // A
            "FeaturesScreen.kt", "DiscoveryCard.kt", "GameSettings.kt", // B
            "PassportScreen.kt", // C
            "GoodCallScreen.kt", "GroundLogScreen.kt" // D
        )
    }
    private val banned = listOf("Speech", "VarioSound", "Vibrator", "vibrat", "NotificationManager", "NotificationCompat", "Toast",
        "TextToSpeech", "HapticFeedback", "performHapticFeedback", "Notification.Builder", "ToneGenerator", "Snackbar")

    @Test
    fun theGameFolderNamesNothingThatActsInTheAir() {
        val files = dir.listFiles { f -> f.name.endsWith(".kt") }!!.toList()
        assertTrue("the game folder has files", files.size >= 10)
        gameUi.forEach { assertTrue("${it.name} is there", it.exists()) }
        for (f in files + gameUi) {
            val text = f.readText()
            for (w in banned) assertTrue("${f.name} names $w", !text.contains(w, ignoreCase = w == "vibrat"))
            assertTrue("${f.name} reads the recorder", f.parentFile == dir || !text.contains("FlightRecorder"))
        }
    }

    @Test
    fun theBackgroundWorkChecksTheGuard() {
        val sync = File(dir, "GameSync.kt").readText()
        // No limits-history write and no rules download while recording or armed.
        assertTrue(sync.contains("if (!inAir()) runCatching { LimitsHistoryStore.record(app, l) }"))
        assertTrue(sync.contains("if (!inAir() && runCatching { RulesStore.refresh(app) }"))
        // The local judging pass stops as soon as a recording starts.
        val judge = File(dir, "JudgeSync.kt").readText()
        assertTrue(Regex("for \\(dir in [^\\n]*\\n\\s*if \\(inAir\\(\\)\\) break").containsMatchIn(judge))
    }

    @Test
    fun theRecorderIsReadOnlyInTheGuard() {
        val uses = dir.listFiles { f -> f.name.endsWith(".kt") }!!.associate { it.name to Regex("FlightRecorder\\.state").findAll(it.readText()).count() }
            .filterValues { it > 0 }
        assertEquals(mapOf("GameSync.kt" to 1), uses)
        val sync = File(dir, "GameSync.kt").readText()
        assertTrue(sync.contains("fun inAir(): Boolean = FlightRecorder.state.value.let { it.recording || it.armed }"))
    }

    @Test
    fun everyEntryPointChecksTheGuard() {
        val sync = File(dir, "GameSync.kt").readText()
        // poke and the run both check it; the activity log checks it before writing.
        assertTrue(Regex("fun poke\\([^)]*\\) \\{\\s*if \\(inAir\\(\\)\\) return").containsMatchIn(sync))
        assertTrue(sync.contains("if (inAir()) return@withLock"))
        assertTrue(File(dir, "Activity.kt").readText().contains("if (sample || GameSync.inAir()) return"))
    }
}
