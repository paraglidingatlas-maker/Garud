package com.paraglidingatlas.garud

// Wave 5, R10: volume keys change page, and the high contrast colours pass 7:1.

import android.view.KeyEvent
import androidx.compose.ui.graphics.Color
import com.paraglidingatlas.garud.ui.ContrastLift
import com.paraglidingatlas.garud.ui.ContrastSink
import com.paraglidingatlas.garud.ui.PageKeys
import com.paraglidingatlas.garud.ui.bentoColors
import com.paraglidingatlas.garud.ui.bentoContrast
import com.paraglidingatlas.garud.ui.contrastRatio
import com.paraglidingatlas.garud.ui.inkOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GloveTest {
    private val up = KeyEvent.KEYCODE_VOLUME_UP
    private val down = KeyEvent.KEYCODE_VOLUME_DOWN

    @Test fun volumeKeysStepOnlyWhenOnAndRecordingAndNotArmed() {
        assertEquals(PageKeys.NEXT, PageKeys.step(up, settingOn = true, recording = true, armed = false, crashShowing = false))
        assertEquals(PageKeys.PREVIOUS, PageKeys.step(down, true, true, false, false))
        assertNull(PageKeys.step(up, settingOn = false, recording = true, armed = false, crashShowing = false))
        assertNull(PageKeys.step(up, true, recording = false, armed = false, crashShowing = false))
        assertNull(PageKeys.step(up, true, true, armed = true, crashShowing = false))
        assertNull(PageKeys.step(up, true, true, false, crashShowing = true))
        assertNull(PageKeys.step(KeyEvent.KEYCODE_BACK, true, true, false, false))
    }

    @Test fun pagesStopAtTheEnds() {
        assertEquals(1, PageKeys.target(0, 3, PageKeys.NEXT))
        assertEquals(2, PageKeys.target(2, 3, PageKeys.NEXT))
        assertEquals(0, PageKeys.target(0, 3, PageKeys.PREVIOUS))
        assertEquals(2, PageKeys.target(3, 4, PageKeys.PREVIOUS))
        assertEquals(0, PageKeys.target(0, 0, PageKeys.NEXT))
    }

    @Test fun highContrastTextPassesSevenToOne() {
        for (dark in listOf(false, true)) {
            val c = bentoContrast(dark)
            val texts = mapOf("tx" to c.tx, "mu" to c.mu, "ok" to c.ok, "pulse" to c.pulse, "sky" to c.sky, "warn" to c.warn,
                "orange" to c.orange, "softTx" to c.softTx)
            for ((name, col) in texts) {
                val r = contrastRatio(col, c.tile)
                assertTrue("$name on tile, dark=$dark: $r", r >= 7.0)
            }
            assertTrue("tx on bg, dark=$dark", contrastRatio(c.tx, c.bg) >= 7.0)
            assertTrue("heroTx on hero, dark=$dark", contrastRatio(c.heroTx, c.hero) >= 7.0)
            assertTrue("softTx on soft, dark=$dark", contrastRatio(c.softTx, c.soft) >= 7.0)
            // The muted chip and the hold button: the text colour picked for them passes too.
            assertTrue("ink on warn, dark=$dark", contrastRatio(inkOn(c.warn), c.warn) >= 7.0)
            assertTrue("ink on orange, dark=$dark", contrastRatio(inkOn(c.orange), c.orange) >= 7.0)
            // No grey text.
            assertEquals(c.tx, c.mu)
        }
        // The sink tile (orange) and climb tile carry white digits in light mode.
        assertTrue(contrastRatio(Color.White, bentoContrast(false).orange) >= 7.0)
        assertTrue(contrastRatio(Color.White, ContrastLift) >= 7.0)
        assertTrue(contrastRatio(Color.White, ContrastSink) >= 7.0)
        // Stronger than the normal look.
        assertTrue(contrastRatio(bentoContrast(false).ok, Color.White) > contrastRatio(bentoColors(false).ok, Color.White))
    }

    @Test fun contrastRatioIsTheWcagOne() {
        assertEquals(21.0, contrastRatio(Color.Black, Color.White), 1e-6)
        assertEquals(1.0, contrastRatio(Color.Red, Color.Red), 1e-6)
        assertEquals(Color.Black, inkOn(Color(0xFFFFD24D)))
        assertEquals(Color.White, inkOn(Color(0xFF6B4700)))
    }
}
