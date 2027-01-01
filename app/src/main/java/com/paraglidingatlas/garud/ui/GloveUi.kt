package com.paraglidingatlas.garud.ui

import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.CrashPhase
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.record.CrashWatch
import com.paraglidingatlas.garud.record.FlightRecorder
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import com.paraglidingatlas.garud.l10n.tr

// Wave 5, R10: glove and sunlight mode for the in-flight screen.

/** Page changes from the volume keys. Pure, for tests. */
object PageKeys {
    const val NEXT = 1
    const val PREVIOUS = -1

    /**
     * The page step for a key press, or null when the key is left to Android (it changes the volume as normal):
     * only volume up (next page) and down (previous page), only with the setting on, only while recording and not
     * armed, and never while the crash screen shows (its alarm needs the volume keys).
     */
    fun step(keyCode: Int, settingOn: Boolean, recording: Boolean, armed: Boolean, crashShowing: Boolean): Int? {
        if (!settingOn || !recording || armed || crashShowing) return null
        return when (keyCode) {
            // Step 10: a Bluetooth remote on the risers or the cockpit sends one of these pairs.
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_PAGE_DOWN,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> NEXT
            KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_PAGE_UP,
            KeyEvent.KEYCODE_MEDIA_REWIND -> PREVIOUS
            else -> null
        }
    }

    /** The page to go to: stops at the first and last page rather than wrapping round, so a press is never a surprise. */
    fun target(current: Int, count: Int, step: Int): Int {
        if (count <= 0) return 0
        return min(count - 1, max(0, current + step))
    }
}

/**
 * The bridge from [com.paraglidingatlas.garud.MainActivity.onKeyDown] to the in-flight pager: the activity calls
 * [onKeyDown]; the pager collects [steps].
 */
object FlightKeys {
    private val _steps = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    val steps: SharedFlow<Int> = _steps

    /**
     * True when the key was used to change page (the activity then does not change the volume). A key held down
     * repeats: only the first press changes page, so a held key never races to the last page.
     */
    fun onKeyDown(keyCode: Int, repeatCount: Int = 0): Boolean {
        val live = FlightRecorder.state.value
        val step = PageKeys.step(
            keyCode, Settings.state.value.volumeKeysPage, live.recording, armed = live.armed,
            crashShowing = CrashWatch.state.value.phase != CrashPhase.IDLE
        ) ?: return false
        if (repeatCount == 0) _steps.tryEmit(step)
        return true
    }
}

/** True on the in-flight screen when high contrast is on, for the few colours it sets itself. */
val LocalInFlightContrast = staticCompositionLocalOf { false }

/** Lift green and sink orange for the climb tile in high contrast: white digits on them pass 7:1. */
/**
 * Wave 8, 8.7: colours for pilots with red-green colour blindness. Lift is blue and sink orange, a pair every common
 * kind of colour blindness tells apart; the stress and climb colour scales run between the same two. Colour is never
 * the only sign: the words ("Climbing", "Strong sink") and the plus or minus stay.
 */
object SafeColours {
    val on: Boolean get() = com.paraglidingatlas.garud.data.Settings.state.value.colourSafe
    val Lift = Color(0xFF1F6FB5)
    val Sink = Color(0xFFC2570C)
    val Mid = Color(0xFF7F8794)
    /** [normal] or, with the setting on, [safe]. */
    fun pick(normal: Color, safe: Color): Color = if (on) safe else normal
}

val ContrastLift = Color(0xFF00604A)
val ContrastSink = Color(0xFF9A3300)

/**
 * High contrast for the in-flight screen: pure black text on white tiles (light) or white on black (dark), no grey
 * text, stronger green, orange and pink. Every text colour passes 7:1 on the tiles (see ContrastTest).
 */
fun bentoContrast(dark: Boolean) = if (dark) BentoColors(
    bg = Color.Black, tile = Color(0xFF141414), tx = Color.White, mu = Color.White,
    hero = Color.Black, heroTx = Color.White, ln = Color(0x66FFFFFF), ok = Color(0xFF4DFFC4),
    pulse = Color(0xFFFF8FB3), sky = Color(0xFF8FD3FF), warn = Color(0xFFFFE15C), orange = Color(0xFFFF9A4D),
    lime = Color(0xFFD6FF4D), soft = Color(0xFF002B24), softTx = Color(0xFF7FFFE6)
) else BentoColors(
    bg = Color(0xFFDADADA), tile = Color.White, tx = Color.Black, mu = Color.Black,
    hero = Color.Black, heroTx = Color.White, ln = Color(0x66000000), ok = Color(0xFF005E44),
    pulse = Color(0xFFA8003A), sky = Color(0xFF00508F), warn = Color(0xFF6B4700), orange = Color(0xFF9A3300),
    lime = Color(0xFF3D5C00), soft = Color(0xFFD6F5EE), softTx = Color(0xFF00554F)
)

/** WCAG contrast ratio of two opaque colours, 1 to 21. */
fun contrastRatio(a: Color, b: Color): Double {
    val la = luminance(a)
    val lb = luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/** WCAG relative luminance. */
fun luminance(c: Color): Double {
    fun lin(v: Float): Double = if (v <= 0.03928f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    return 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
}

/** Black or white, whichever reads better on [bg]. */
fun inkOn(bg: Color): Color = if (contrastRatio(Color.Black, bg) >= contrastRatio(Color.White, bg)) Color.Black else Color.White

/**
 * The lock in the status row, a padlock so it fits beside SOS and sound: tap to lock. Locked, it is filled in and
 * does nothing: unlocking is the hold button below the pages.
 */
@Composable
fun LockChip(locked: Boolean, glove: Boolean, onLock: () -> Unit) {
    val c = LocalBento.current
    val box = if (glove) GLOVE_H else 40.dp
    val ink = if (locked) c.bg else c.tx
    Box(
        Modifier.size(box).clip(RoundedCornerShape(16.dp)).background(if (locked) c.tx else c.tile)
            .then(if (locked) Modifier else Modifier.clickable(role = Role.Button, onClick = onLock))
            .semantics { contentDescription = if (locked) tr("Screen locked. Hold the unlock button to unlock") else tr("Lock the screen") },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(if (glove) 30.dp else 20.dp)) {
            val w = size.width
            val h = size.height
            val sw = w * 0.13f
            // Shackle: open (lifted to one side) when unlocked.
            val left = w * 0.27f
            val right = w * 0.73f
            val top = h * 0.08f
            val arcBox = Size(right - left, (right - left))
            drawArc(ink, 180f, 180f, false, Offset(left, top), arcBox, style = Stroke(sw, cap = StrokeCap.Round))
            val legTop = top + arcBox.height / 2
            val bodyTop = h * 0.45f
            drawLine(ink, Offset(right, legTop), Offset(right, if (locked) bodyTop else legTop + h * 0.06f), sw, StrokeCap.Round)
            drawLine(ink, Offset(left, legTop), Offset(left, bodyTop), sw, StrokeCap.Round)
            drawRoundRect(ink, Offset(w * 0.12f, bodyTop), Size(w * 0.76f, h * 0.5f), CornerRadius(w * 0.1f))
        }
    }
}

/** Covers the pages while locked: taps and swipes on them do nothing. */
fun Modifier.swallowTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

/** Glove mode: SOS, sound, lock and the page tabs at least this tall. */
val GLOVE_H = 64.dp

/** Wave 5, R10: the Settings section "In flight". */
@Composable
fun InFlightSection(prefs: Prefs, onChange: ((Prefs) -> Prefs) -> Unit) {
    val c = LocalBento.current
    Spacer(Modifier.height(4.dp))
    Text(tr("In flight"), color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Toggle(tr("Glove mode"), if (prefs.gloveMode) tr("Bigger SOS, sound, lock and page buttons") else tr("Off"), prefs.gloveMode) { v ->
            onChange { it.copy(gloveMode = v) }
        }
        Note10(tr("A Bluetooth remote with next and previous buttons (or volume buttons) changes page the same way."))
        Toggle(tr("Volume keys change page"), if (prefs.volumeKeysPage) tr("Up: next page. Down: previous. Only while recording") else tr("Off: they change the volume"),
            prefs.volumeKeysPage) { v -> onChange { it.copy(volumeKeysPage = v) } }
        Toggle(tr("High contrast in flight"), if (prefs.contrastInFlight) tr("Black and white, for bright sun") else tr("Off"), prefs.contrastInFlight) { v ->
            onChange { it.copy(contrastInFlight = v) }
        }
        Toggle(tr("Colour-blind-safe colours"), if (prefs.colourSafe) tr("Blue for lift and calm, orange for sink and tense") else tr("Off: green, orange and red"),
            prefs.colourSafe) { v -> onChange { it.copy(colourSafe = v) } }
        Body(tr("Lock the flight screen with Lock in the top row. Locked, only SOS and Hold to unlock work."), c.mu, 12.sp)
    }
}

/** Step 10: a small grey line under a setting. */
@Composable
private fun Note10(text: String) = Body(text, LocalBento.current.mu, 12.sp)
