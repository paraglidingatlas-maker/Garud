package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.Polar
import com.paraglidingatlas.garud.data.StfFlight
import com.paraglidingatlas.garud.data.StfMaths
import com.paraglidingatlas.garud.data.StfVerdict
import com.paraglidingatlas.garud.record.LiveState
import java.util.Locale
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** What the Glide page needs for speed to fly: the polar, the MacCready setting and the last thermal's climb. */
class StfSetup(
    val polar: Polar = Polar.GENERIC,
    /** Stored setting: 0 to 2 m/s, or [StfMaths.AUTO]. */
    val mcSetting: Double = 0.0,
    val lastThermalClimb: Double? = null,
    /** Picks the next MacCready setting. */
    val onMc: (Double) -> Unit = {}
)

/** The settings in the order a tap steps through them: 0, 0.5, 1, 1.5, 2, Auto. */
val StfMcOrder: List<Double> = StfMaths.MC_CHOICES + StfMaths.AUTO

fun stfMcLabel(setting: Double): String =
    if (setting < 0) tr("Auto") else if (setting % 1.0 == 0.0) setting.roundToInt().toString() else String.format(Locale.US, "%.1f", setting)

/**
 * Speed to fly on the Glide page: "Fly N" (airspeed) with faster, slower or on speed against the estimated
 * airspeed. A number only: no sound and no voice (rule 5). Tapping the tile steps the MacCready setting.
 */
@Composable
fun StfTile(live: LiveState, t: Trends, setup: StfSetup, modifier: Modifier = Modifier, compact: Boolean = false) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val (mc, now, next) = stfReading(live, t, setup)
    BTile(modifier.fillMaxWidth().height(if (compact) 64.dp else 84.dp), onClick = { setup.onMc(next) }, pad = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (!compact) Kicker(tr("Speed to fly · airspeed"))
                if (now != null) Row(verticalAlignment = Alignment.Bottom) {
                    Text(tr("Fly {0}", u.speed(now.targetKmh / 3.6)), color = c.tx, fontSize = 36.sp, lineHeight = 38.sp,
                        fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
                    Text(" ${u.speed}", color = c.mu, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                        modifier = Modifier.padding(bottom = 5.dp))
                } else Text(
                    when { !live.hasFix -> tr("Waiting for GPS"); live.phase == FlightPhase.CLIMBING -> tr("Circling"); else -> tr("Fly straight") },
                    color = c.mu, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1
                )
            }
            @Composable
            fun Chips(content: @Composable () -> Unit) =
                if (compact) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
                else Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
            Chips {
                if (now != null) {
                    val (col, txt) = when (now.verdict) {
                        StfVerdict.FASTER -> c.orange to Color.White
                        StfVerdict.SLOWER -> c.sky to Color.White
                        StfVerdict.ON_SPEED -> c.ok to Color.White
                    }
                    Text(now.verdict.label, color = txt, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(col).padding(horizontal = 10.dp, vertical = 5.dp))
                }
                Text(
                    mcChipText(setup, mc),
                    color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.bg).padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/** The MacCready value in use, the speed to fly now (null while circling or without enough straight fixes) and the setting a tap picks. */
private fun stfReading(live: LiveState, t: Trends, setup: StfSetup): Triple<Double, com.paraglidingatlas.garud.data.StfNow?, Double> {
    val mc = StfMaths.mcFor(setup.mcSetting, setup.lastThermalClimb)
    val now = if (live.hasFix && live.phase != FlightPhase.CLIMBING)
        StfMaths.now(setup.polar, mc, live.wind, t.speed, t.track, t.climb) else null
    val next = StfMcOrder[(StfMcOrder.indexOf(setup.mcSetting).coerceAtLeast(0) + 1) % StfMcOrder.size]
    return Triple(mc, now, next)
}

private fun mcChipText(setup: StfSetup, mc: Double) =
    "MC " + (if (setup.mcSetting < 0) tr("Auto {0}", stfMcLabel(mc)) else stfMcLabel(setup.mcSetting))

/**
 * Speed to fly as one line in the Glide hero's header, used when a goal is set so the page has room for the
 * goal: "Fly 38 km/h", the faster / slower chip and the MC chip, white on the hero. Tapping steps the MC.
 */
@Composable
fun StfHeader(live: LiveState, t: Trends, setup: StfSetup, modifier: Modifier = Modifier) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val (mc, now, next) = stfReading(live, t, setup)
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).clickable { setup.onMc(next) },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (now != null) {
            Text(tr("Fly {0}", u.speed(now.targetKmh / 3.6)), color = Color.White, fontSize = 22.sp, lineHeight = 24.sp,
                fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
            Text(u.speed, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                maxLines = 1, modifier = Modifier.weight(1f))
            val col = when (now.verdict) {
                StfVerdict.FASTER -> c.orange
                StfVerdict.SLOWER -> c.sky
                StfVerdict.ON_SPEED -> c.ok
            }
            Text(now.verdict.label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(col).padding(horizontal = 8.dp, vertical = 3.dp))
        } else Text(
            when { !live.hasFix -> tr("Waiting for GPS"); live.phase == FlightPhase.CLIMBING -> tr("Circling"); else -> tr("Fly straight") },
            color = Color.White.copy(alpha = 0.85f), fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
            maxLines = 1, modifier = Modifier.weight(1f)
        )
        Text(mcChipText(setup, mc), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

/** The debrief tile: how much of the glide time was flown near the speed to fly, and what the rest cost. */
@Composable
fun StfDebriefTile(result: StfFlight?, generic: Boolean) {
    val c = LocalBento.current
    val u = LocalUnits.current
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Speed to fly"), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                    modifier = Modifier.weight(1f))
                if (result != null) Kicker(tr("{0} min of straight glide", (result.glideS + 30) / 60))
            }
            if (result == null) {
                Body(tr("Not enough straight gliding in this flight to compare with the speed to fly."), c.mu, 14.sp)
                return@Column
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StfShare(tr("Best glide (MC 0)"), result.shareMc0, c.ok, Modifier.weight(1f))
                if (result.shareAvgClimb != null && result.avgClimb != null)
                    StfShare(tr("MC {0} (your climbs)", String.format(Locale.US, "%.1f", result.avgClimb)), result.shareAvgClimb!!, c.sky, Modifier.weight(1f))
                else Column(Modifier.weight(1f)) { Kicker(tr("Your climbs")); Body(tr("No thermals found"), c.mu, 14.sp) }
            }
            Kicker(tr("Share of glide time within 5 {0} of the speed to fly", u.speed))
            StfSplitBar(result)
            Row {
                Kicker(tr("Too fast {0}", pct(result.fasterShare)), c.orange, Modifier.weight(1f))
                Kicker(tr("Near {0}", pct(result.shareMc0)), c.ok, Modifier.weight(1f))
                Kicker(tr("Too slow {0}", pct(result.slowerShare)), c.sky)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Kicker(tr("Height it cost, estimate"))
                    Body(tr("Against best-glide speed over the same ground"), c.mu, 13.sp)
                }
                ValueUnit(u.alt(result.heightCostM), u.alt, 30.sp, if (result.heightCostM >= 100) c.orange else c.tx)
            }
            val notes = buildList {
                if (generic) add(tr("Generic EN-B polar: enter your wing in Settings for better numbers."))
                if (!result.hadWind) add(tr("No wind measured on this flight, so ground speed stood in for airspeed."))
            }
            notes.forEach { Body(it, c.mu, 13.sp) }
        }
    }
}

@Composable
private fun StfShare(label: String, share: Double, color: Color, modifier: Modifier) {
    Column(modifier) {
        Kicker(label)
        ValueUnit("${(share * 100).roundToInt()}", "%", 34.sp, color)
    }
}

@Composable
private fun StfSplitBar(r: StfFlight) {
    val c = LocalBento.current
    Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.ln)) {
        listOf(r.fasterShare to c.orange, r.shareMc0 to c.ok, r.slowerShare to c.sky).forEach { (w, col) ->
            if (w > 0.001) Box(Modifier.weight(w.toFloat()).height(12.dp).background(col))
        }
    }
}

private fun pct(x: Double) = "${(x * 100).roundToInt()}%"

/** The debrief's speed-to-fly tile for [f], worked out off the main thread with the flight's own wing when saved. */
@Composable
fun StfDebriefSection(f: com.paraglidingatlas.garud.data.Flight) {
    val prefs by com.paraglidingatlas.garud.data.Settings.state.collectAsStateWithLifecycle()
    val wing = f.meta?.wing ?: prefs.wing
    val polar = androidx.compose.runtime.remember(f, wing, prefs.bodyKg) { prefs.copy(wing = wing).polar() }
    var result by androidx.compose.runtime.remember(f) { androidx.compose.runtime.mutableStateOf<Pair<Boolean, StfFlight?>>(false to null) }
    androidx.compose.runtime.LaunchedEffect(f, polar) {
        result = true to kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { StfMaths.flight(f, polar) }
    }
    if (result.first) StfDebriefTile(result.second, wing.generic || !wing.polarValid)
}
