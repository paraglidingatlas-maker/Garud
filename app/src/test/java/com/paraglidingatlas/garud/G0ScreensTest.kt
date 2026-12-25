package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.game.Award
import com.paraglidingatlas.garud.game.Rules
import com.paraglidingatlas.garud.ui.Router
import com.paraglidingatlas.garud.ui.Screen
import com.paraglidingatlas.garud.ui.awardTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

/** G0: the game check route and its words. */
class G0ScreensTest {
    @Test
    fun theGameCheckRouteRoundTrips() {
        assertEquals(Screen.GameCheck, Screen.parse(Screen.GameCheck.key))
        val r = Router(listOf(Screen.Home, Screen.Settings, Screen.GameCheck))
        assertEquals(r.stack.value, Router.restore(r.save()).stack.value)
    }

    @Test
    fun awardTitlesFillInTheTierAndSite() {
        val rules = Rules.parse(File("src/main/assets/game/rules.json").readText())
        assertEquals("25 hours in the air", awardTitle(Award("hours:25", "hours", 1, tier = 25.0), rules) { it })
        assertEquals("Kerio Valley", awardTitle(Award("atlas-site:kerio-valley", "atlas-site", 1, each = "kerio-valley"), rules) { "Kerio Valley" })
        assertEquals("gone-rule", awardTitle(Award("gone-rule", "gone-rule", 1), rules) { it })
    }

    @Test
    fun newAppTextHasNoEmDashes() {
        for (f in listOf("ui/GameCheckScreen.kt", "ui/CutRecording.kt", "ui/TakeoffVerdict.kt", "game/Judgement.kt", "game/Plausible.kt", "game/Engine.kt", "game/GameFacts.kt")) {
            assertFalse(f, File("src/main/java/com/paraglidingatlas/garud/$f").readText().contains('\u2014'))
        }
    }
}
