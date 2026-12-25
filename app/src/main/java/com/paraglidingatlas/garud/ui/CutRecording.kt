package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// G0, E4: "Cut the recording here" on the edit-flight screen. The recorded files never change: a cut file in the
// flight's folder ends the recording for every screen, and "Undo the cut" removes it.

/** What the cut tile needs: the whole recording's times and heights, the last landing, and the cut if there is one. */
class CutData(val times: List<Long>, val heights: List<Float>, val lastLandingMs: Long?, val cutMs: Long?)

object CutRules {
    /** At least this much is kept before a cut, and something must be left after it. */
    const val MIN_KEPT_MS = 60_000L

    /** Whether a cut at [t] would keep enough and leave something out. */
    fun allowed(times: List<Long>, t: Long): Boolean =
        times.size >= 2 && t >= times.first() + MIN_KEPT_MS && t < times.last()

    /** The fix time nearest to a share [f] (0 to 1) of the recording. */
    fun timeAt(times: List<Long>, f: Float): Long {
        if (times.isEmpty()) return 0L
        val target = times.first() + ((times.last() - times.first()) * f.coerceIn(0f, 1f)).toLong()
        return times.minBy { kotlin.math.abs(it - target) }
    }

    /** "1:05 before the end". */
    fun leftOut(times: List<Long>, t: Long): String {
        val s = ((times.lastOrNull() ?: t) - t).coerceAtLeast(0) / 1000
        return String.format(Locale.UK, "%d:%02d", s / 3600, (s % 3600) / 60).let { if (s < 3600) "${s / 60} min" else "$it h" } +
            " left out"
    }
}

private fun clock(ms: Long) = SimpleDateFormat("HH:mm", Locale.UK).format(Date(ms))

@Composable
fun CutRecordingTile(d: CutData, onCut: (Long) -> Unit, onUndo: () -> Unit) {
    val c = LocalBento.current
    var confirm by remember { mutableStateOf<Long?>(null) }
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Kicker("Cut the recording here")
            if (d.cutMs != null) {
                Body("Recording cut at ${clock(d.cutMs)}. The logbook, gear hours and the cross-country score use the part before it.", c.tx, 14.sp)
                Pill("Undo the cut", onUndo, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
            } else if (d.times.size < 2) {
                Body("Too short to cut.", c.mu, 14.sp)
            } else {
                Body("Forgot to stop after landing? Pick where the flight ended.", c.tx, 14.sp)
                var at by remember(d) { mutableFloatStateOf(1f) }
                val t = CutRules.timeAt(d.times, at)
                BentoChart(d.heights.map { it }, c.sky, "Height through the recording", listOf(at), markLabels = listOf("✂"))
                Slider(
                    value = at, onValueChange = { at = it },
                    colors = SliderDefaults.colors(thumbColor = c.orange, activeTrackColor = c.orange, inactiveTrackColor = c.ln,
                        activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                    modifier = Modifier.semantics { contentDescription = "Where to cut the recording" }
                )
                Row { Kicker("Cut at ${clock(t)}", modifier = Modifier.weight(1f)); Kicker(CutRules.leftOut(d.times, t)) }
                d.lastLandingMs?.takeIf { CutRules.allowed(d.times, it) }?.let { land ->
                    Pill("At the last landing (${clock(land)})", { at = ((land - d.times.first()).toFloat() / (d.times.last() - d.times.first())) },
                        Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                }
                if (CutRules.allowed(d.times, t)) WidePill("Cut the recording here", { confirm = t }, strong = true)
                else Body("Move the mark: keep at least a minute and leave something out.", c.mu, 13.sp)
            }
            Kicker("The IGC file keeps the full recording")
        }
    }
    confirm?.let { t ->
        BentoConfirm(
            title = "Cut at ${clock(t)}?",
            text = "Everything after ${clock(t)} is left out of the logbook, gear hours and the cross-country score. You can undo it here.",
            confirm = "Cut the recording", dismiss = "Keep it all",
            onConfirm = { confirm = null; onCut(t) }, onDismiss = { confirm = null }
        )
    }
}
