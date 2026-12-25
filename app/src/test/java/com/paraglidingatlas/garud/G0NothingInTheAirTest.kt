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
    private val banned = listOf("Speech", "VarioSound", "Vibrator", "vibrat", "NotificationManager", "NotificationCompat", "Toast")

    @Test
    fun theGameFolderNamesNothingThatActsInTheAir() {
        val files = dir.listFiles { f -> f.name.endsWith(".kt") }!!.toList()
        assertTrue("the game folder has files", files.size >= 10)
        for (f in files) {
            val text = f.readText()
            for (w in banned) assertTrue("${f.name} names $w", !text.contains(w, ignoreCase = w == "vibrat"))
        }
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
