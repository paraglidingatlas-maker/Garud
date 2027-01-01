package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.Agreement
import com.paraglidingatlas.garud.data.DayAir
import com.paraglidingatlas.garud.data.DayAirs
import com.paraglidingatlas.garud.data.DayPlan
import com.paraglidingatlas.garud.data.DayWord
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.Limits
import com.paraglidingatlas.garud.data.OdRisk
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.data.WeatherSaved
import com.paraglidingatlas.garud.data.WindRow
import com.paraglidingatlas.garud.l10n.tr
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pack A (chat 33), the screen pieces of "a forecast a new pilot can read", used by go or no-go: the one thing in the
 * way (in the answer tile), the day's air in plain values, and the wind by height as coloured rows.
 */

/** Under the day's line in the answer tile: "Wait until 13:00", the reason, and whose limit it is. Nothing when clear. */
@Composable
fun BlockerLines(p: DayPlan, limits: Limits, prefs: Prefs, isToday: Boolean) {
    val b = remember(p) { DayAirs.blocker(p) } ?: return
    val c = LocalBento.current
    Column(Modifier.padding(start = 22.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(DayAirs.blockerHead(b, p, isToday), color = verdictColour(b.reason.verdict), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
        Text(tr("In the way: {0}", GoNoGo.text(b.reason, prefs.speed, prefs.alt)), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
        DayAirs.whose(b.reason, limits)?.let { Text(it, color = Color(0xFF9BA3AF), fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFamily = InterTight) }
    }
}

/** The day's air and the wind by height, for today or tomorrow (a switch when there are two days). */
@Composable
fun AirSection(saved: WeatherSaved, plans: List<DayPlan>, limits: Limits, prefs: Prefs, demo: Boolean) {
    if (plans.isEmpty()) return
    val c = LocalBento.current
    var dayIndex by rememberSaveable { mutableStateOf(0) }
    val i = dayIndex.coerceIn(0, plans.size - 1)
    val date = plans[i].date
    val ground = if (demo) 0.0 else saved.groundM
    val air = remember(saved.fetchedMs, saved.place.key, date, demo) { DayAirs.of(saved.forecast, date, ground) }
    val agreement = remember(saved.fetchedMs, saved.place.key, date, limits) { DayAirs.agreement(saved.forecast, saved.models, date, limits) }
    val rows = remember(saved.fetchedMs, saved.place.key, date, limits, demo) { DayAirs.windRows(saved.forecast, date, ground, limits) }
    if (plans.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        plans.forEachIndexed { k, _ ->
            Pill(dayName(k), { dayIndex = k }, if (k == i) Modifier else Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)), strong = k == i)
        }
    }
    // Good air is not a go: said when the day's verdict is not green.
    DayAirTile(air, agreement, dayName(i), prefs, notGo = plans[i].verdict != Verdict.GO)
    // A6: the possible distance of the day for this pilot.
    val own = rememberOwnPace()
    remember(saved.fetchedMs, saved.place.key, plans[i], limits, own, demo) { reachOf(saved, plans[i], limits, prefs, own, demo) }?.let { ReachTile(it, dayName(i)) }
    WindByHeightTile(rows, prefs)
}

@Composable
private fun wordColour(w: DayWord?): Color {
    val c = LocalBento.current
    return when (w) {
        null -> c.mu
        DayWord.POOR, DayWord.WEAK -> c.mu
        DayWord.FAIR -> c.warn
        else -> c.ok
    }
}

@Composable
private fun riskColour(r: OdRisk?): Color {
    val c = LocalBento.current
    return when (r) { OdRisk.HIGH -> c.pulse; OdRisk.MEDIUM -> c.warn; OdRisk.LOW -> c.ok; null -> c.mu }
}

/** The day in one word with how far to trust it, then lift, cloud base and the risk of overdevelopment. */
@Composable
fun DayAirTile(air: DayAir, agreement: Agreement?, day: String, prefs: Prefs, notGo: Boolean = false) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kicker(tr("The air · {0}", day))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(air.word?.label ?: tr("Not known"), color = wordColour(air.word), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                Spacer(Modifier.width(10.dp))
                Body(tr("thermal day"), c.mu, 14.sp, FontWeight.SemiBold)
            }
            if (notGo && air.word != null && air.word >= DayWord.FAIR) Body(tr("This is about the thermals only. Your limits decide: see above."), c.tx, 13.sp, FontWeight.SemiBold)
            if (air.downs.isNotEmpty()) Body(tr("Marked down for: {0}", air.downs.joinToString(", ")), c.tx, 13.sp)
            if (agreement != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (agreement.weak) c.warn else c.ok))
                Spacer(Modifier.width(8.dp))
                Body(agreement.line + if (agreement.weak) tr(": trust it less") else "", c.tx, 14.sp, FontWeight.SemiBold)
            }
            // Lift: a bar to 2500 m with the two marks.
            val lift = air.liftM
            AirRow(tr("Lift to"), lift?.let { tr("{0} above take-off", DayAirs.height(it, prefs.alt)) } ?: tr("no forecast"))
            if (lift != null) {
                LiftBar(lift)
                Body(DayAirs.liftNote(lift) + (air.peakHour?.let { tr(" · best around {0}", String.format(Locale.UK, "%02d:00", it)) } ?: ""), c.mu, 13.sp)
            }
            AirRow(tr("Cloud base"), air.cloudBaseM?.let { tr("{0} above take-off", DayAirs.height(it, prefs.alt)) } ?: tr("no forecast"))
            if (air.topOfLiftM != null && air.cloudBaseM != null && air.cloudBaseM > air.topOfLiftM + 300)
                Body(tr("The lift stops below cloud base: few or no clouds to mark it."), c.mu, 13.sp)
            AirRow(tr("Overdevelopment"), DayAirs.odText(air) ?: tr("no forecast"), riskColour(air.odRisk))
            if (air.odRisk == OdRisk.HIGH) Body(tr("Showers or storms are likely. Be on the ground early."), c.tx, 13.sp, FontWeight.SemiBold)
            Body(tr("Worked out from forecast models. A rough guide: look at the sky."), c.mu, 12.sp)
        }
    }
}

@Composable
private fun AirRow(label: String, value: String, valueColour: Color = LocalBento.current.tx) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Body(label, LocalBento.current.mu, 14.sp, FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        Text(value, color = valueColour, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, textAlign = TextAlign.End)
    }
}

/** The usable height on a bar from 0 to 2500 m, with ticks at the "enough" and "good" marks. */
@Composable
private fun LiftBar(liftM: Double) {
    val c = LocalBento.current
    val fill = when {
        liftM >= DayAirs.LIFT_GOOD_M -> c.ok
        liftM >= DayAirs.LIFT_OK_M -> c.warn
        else -> c.mu
    }
    val span = 2500.0
    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(c.ln, size = size, cornerRadius = r)
        drawRoundRect(fill, size = Size((size.width * (liftM / span).coerceIn(0.03, 1.0)).toFloat(), size.height), cornerRadius = r)
        for (m in listOf(DayAirs.LIFT_OK_M, DayAirs.LIFT_GOOD_M)) {
            val x = (size.width * m / span).toFloat()
            drawLine(c.tx, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
        }
    }
}

/** Wind by height: a row a height, a cell an hour, coloured against the pilot's limits, with speed or direction in it. */
@Composable
fun WindByHeightTile(rows: List<WindRow>, prefs: Prefs) {
    if (rows.isEmpty()) return
    val c = LocalBento.current
    var arrows by rememberSaveable { mutableStateOf(false) }
    BTile(Modifier.fillMaxWidth(), onClick = { arrows = !arrows }) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Kicker(tr("Wind by height · {0}", prefs.speed.label) + " · " + if (arrows) tr("direction") else tr("speed"))
            rows.forEach { row ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(row.heightM?.let { DayAirs.height(it, prefs.alt) } ?: tr("Take-off"), color = c.mu, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        fontFamily = InterTight, modifier = Modifier.width(58.dp), maxLines = 1)
                    row.cells.forEach { cell ->
                        val bg = when (cell.verdict) { Verdict.GO -> c.ok; Verdict.CLOSE -> c.warn; Verdict.NOGO -> c.pulse; null -> c.ln }
                        val speed = cell.speedKmh?.let { GoNoGo.speedOf(it, prefs.speed).roundToInt() }
                        Box(
                            Modifier.weight(1f).height(24.dp).clip(RoundedCornerShape(5.dp)).background(bg).semantics {
                                contentDescription = if (speed == null) tr("{0} o'clock, no forecast", cell.hour) else tr("{0} o'clock, {1} {2}", cell.hour, speed, prefs.speed.label)
                            },
                            contentAlignment = Alignment.Center
                        ) {
                            if (arrows) WeatherArrow(cell.fromDeg, Color(0xFF101418), Color.Transparent, Modifier.size(20.dp))
                            else if (speed != null) Text("$speed", color = Color(0xFF101418), fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Spacer(Modifier.width(58.dp))
                for (hr in GoNoGo.FIRST_HOUR..GoNoGo.LAST_HOUR)
                    Text("$hr", color = c.mu, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
            Body(tr("Green: inside your wind limits. Yellow: close. Red: over. Heights are above sea level. Tap for direction."), c.mu, 12.sp)
        }
    }
}
