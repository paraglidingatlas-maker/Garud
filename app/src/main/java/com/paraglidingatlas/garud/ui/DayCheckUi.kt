package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.CheckHabit
import com.paraglidingatlas.garud.data.CheckKind
import com.paraglidingatlas.garud.data.DayCheckRow
import com.paraglidingatlas.garud.data.CheckVerdict
import com.paraglidingatlas.garud.data.DayCheck
import com.paraglidingatlas.garud.data.DayCheckStore
import com.paraglidingatlas.garud.data.DayChecks
import com.paraglidingatlas.garud.data.DayPlan
import com.paraglidingatlas.garud.data.DayReach
import com.paraglidingatlas.garud.data.DayReaches
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.Limits
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.OwnPace
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.WeatherSaved
import com.paraglidingatlas.garud.data.compass
import com.paraglidingatlas.garud.l10n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/*
 * Pack A (chat 35). A5: "Forecast against your flight" in the debrief: what the forecast said beside what the flight
 * found, and after three days what the pilot's own days say about the forecast. A6: "Possible distance" on the
 * forecast page and in the morning report. The sums are in data/DayCheck.kt and data/DayReach.kt.
 */

// ---------------------------------------------------------------- A5: forecast against the flight

/** Loads or makes the flight's check: at once from the forecast Garud kept that morning, else on a tap (it needs signal). */
@Composable
fun ForecastCheckTile(f: Flight) {
    if (LocalInspectionMode.current) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val id = f.summary.id
    var loading by remember(id) { mutableStateOf(false) }
    var problem by remember(id) { mutableStateOf<String?>(null) }
    var made by remember(id) { mutableStateOf<DayCheck?>(null) }
    val kept by produceState<DayCheck?>(null, id) {
        value = withContext(Dispatchers.IO) { runCatching { DayCheckStore.load(context, id) ?: DayCheckStore.fromKept(context, f) }.getOrNull() }
    }
    val check = made ?: kept
    val habits by produceState(emptyList<CheckHabit>(), id, check) {
        value = withContext(Dispatchers.IO) {
            val all = runCatching { DayCheckStore.all(context) }.getOrDefault(emptyList())
            CheckKind.entries.mapNotNull { DayChecks.habit(all, it) }
        }
    }
    ForecastCheckContent(check, habits, loading, problem) {
        loading = true; problem = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { DayCheckStore.download(context, f) } }
            loading = false
            made = r.getOrNull()
            if (made == null) problem = if (r.isFailure) tr("No signal, or the weather service did not answer. Try again later.") else tr("This flight is too short to compare.")
        }
    }
}

private fun heightText(m: Double, u: Units) = u.height((m / 10).roundToInt() * 10.0)
private fun windText(kmh: Double, deg: Double?, u: Units) =
    "${u.speed(kmh / 3.6)} ${u.speed}" + (deg?.let { " " + tr("from {0}", compass(it)) } ?: "")
private fun climbText(ms: Double, u: Units) = "${u.climb(ms.toFloat()).removePrefix("+")} ${u.climb}"

/** The forecast and the flown value of a line, as the two texts shown. */
private fun sides(r: DayCheckRow, u: Units): Pair<String, String> {
    val none = tr("not known")
    return when (r.kind) {
        CheckKind.HEIGHT -> (r.forecast?.let { heightText(it, u) } ?: none) to (r.flown?.let { heightText(it, u) } ?: none)
        CheckKind.WIND -> (r.forecast?.let { windText(it, r.forecastDeg, u) } ?: none) to (r.flown?.let { windText(it, r.flownDeg, u) } ?: tr("not measured"))
        CheckKind.CLIMB -> (DayChecks.climbWord(r) ?: none) to (r.flown?.let { climbText(it, u) } ?: tr("not measured"))
    }
}

private fun label(r: DayCheckRow, u: Units): String = when (r.kind) {
    CheckKind.HEIGHT -> tr("Top of the lift")
    CheckKind.WIND -> r.levelM?.let { tr("Wind near {0}", heightText((it / 50).roundToInt() * 50.0, u)) } ?: tr("Wind near the ground")
    CheckKind.CLIMB -> tr("Climbs")
}

/** The layout, apart from loading, so it can be checked without a phone. */
@Composable
fun ForecastCheckContent(check: DayCheck?, habits: List<CheckHabit>, loading: Boolean, problem: String?, onCompare: () -> Unit) {
    val c = LocalBento.current
    val u = LocalUnits.current
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Forecast against your flight"), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            if (check == null) {
                Body(tr("See what the forecast said about this day beside what you found in the air."), c.mu, 13.sp)
                if (loading) Body(tr("Asking the weather service…"), c.tx, 14.sp, FontWeight.SemiBold)
                else Pill(tr("Compare with the forecast"), onCompare, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                if (problem != null) Body(problem, c.warn, 13.sp, FontWeight.SemiBold)
                Body(tr("Needs signal once. Sends the take-off place and the date to Open-Meteo, as the forecast does."), c.mu, 12.sp)
                return@Column
            }
            Body(DayChecks.head(check) + (check.word?.let { " · " + tr("the day was called {0}", it.label) } ?: ""), c.tx, 15.sp, FontWeight.Bold)
            check.rows.forEach { r ->
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.ln))
                val (fc, fl) = sides(r, u)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Body(label(r, u), c.tx, 14.sp, FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(DayChecks.word(r), color = when (r.verdict) { CheckVerdict.AS_FORECAST -> c.ok; CheckVerdict.UNKNOWN -> c.mu; else -> c.warn },
                        fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, textAlign = TextAlign.End)
                }
                Row {
                    Column(Modifier.weight(1f)) { Kicker(tr("Forecast")); Body(fc, c.tx, 16.sp, FontWeight.ExtraBold) }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) { Kicker(tr("You found")); Body(fl, c.tx, 16.sp, FontWeight.ExtraBold) }
                }
                DayChecks.note(r)?.let { Body(it, c.mu, 12.sp) }
            }
            if (habits.isNotEmpty()) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.ln))
                Kicker(tr("Your own days so far"))
                habits.forEach { h ->
                    Body(DayChecks.habitText(h) { d ->
                        when (h.kind) { CheckKind.HEIGHT -> heightText(d, u); CheckKind.WIND -> "${u.speed(d / 3.6)} ${u.speed}"; CheckKind.CLIMB -> climbText(d, u) }
                    }, c.tx, 14.sp, FontWeight.SemiBold)
                }
            }
            Body(check.source.label + (if (check.liftFromRecord) " " + tr("The top of the lift is from the weather record: the kept forecast has none.") else "") +
                " " + tr("A forecast is for a wide area and your flight is one line through it: a guide for reading the next forecast, not a mark for you."), c.mu, 12.sp)
        }
    }
}

// ---------------------------------------------------------------- A6: possible distance

/** The pilot's own pace from the logbook, worked out on IO (a flight's free distance is kept once it is known). */
@Composable
fun rememberOwnPace(): OwnPace? {
    if (LocalInspectionMode.current) return null
    val context = LocalContext.current
    val pace by produceState<OwnPace?>(null) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val free = LookBackLoad.freeKm(context)
                DayReaches.pace(LogbookIndex.load(context).filter { !it.sample && it.airtimeS >= DayReaches.OWN_MIN_S }
                    .mapNotNull { e -> free(e)?.let { e.airtimeS to it } })
            }.getOrNull()
        }
    }
    return pace
}

/** The reach of a day of [saved] for this pilot; null when the forecast has no top of lift. */
fun reachOf(saved: WeatherSaved, plan: DayPlan, limits: Limits, prefs: Prefs, own: OwnPace?, demo: Boolean): DayReach? =
    runCatching { DayReaches.of(saved.forecast, plan, if (demo) 0.0 else saved.groundM, prefs.polar(), limits.cert, own) }.getOrNull()

private fun distText(m: Double, u: Units) = "${u.distOf(m).roundToInt()} ${u.dist}"

/** "Possible distance: about 40 km", for a line elsewhere. */
fun reachLine(r: DayReach, u: Units): String = tr("Possible distance: {0}", DayReaches.head(r) { distText(it, u) }.replaceFirstChar { it.lowercase(Locale.ROOT) })

/** The possible distance with how it was worked out one tap away. */
@Composable
fun ReachTile(r: DayReach, day: String) {
    val c = LocalBento.current
    val u = LocalUnits.current
    var open by rememberSaveable { mutableStateOf(false) }
    BTile(Modifier.fillMaxWidth(), onClick = { open = !open }) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Kicker(tr("Possible distance · {0}", day))
            val far = r.km >= 10
            Text(DayReaches.head(r) { distText(it, u) }, color = if (far) c.tx else c.mu, fontSize = if (far) 30.sp else 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            if (r.toHour - r.fromHour < 2) Body(tr("Under two hours in a row with enough lift inside your limits."), c.mu, 13.sp)
            else {
                Body(DayReaches.basis(r), c.tx, 13.sp, FontWeight.SemiBold)
                if (r.dayKm > r.km) Body(tr("A practised cross-country pilot on your wing: about {0}.", distText(r.dayKm * 1000.0, u)), c.mu, 13.sp)
                if (open) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.ln))
                    Body(tr("Usable hours: {0} to {1}, of which {2} flying for you.", String.format(Locale.UK, "%02d:00", r.fromHour), String.format(Locale.UK, "%02d:00", r.toHour),
                        String.format(Locale.US, "%.1f h", r.flyH)), c.tx, 13.sp)
                    Body(tr("Climbs of about {0}, wind higher up {1}.", climbText(r.climbMs, u), "${u.speed(r.windKmh / 3.6)} ${u.speed}"), c.tx, 13.sp)
                    Body(tr("Your pace across country on such a day: about {0}.", "${u.speed(r.paceKmh / 3.6)} ${u.speed}"), c.tx, 13.sp)
                } else Body(tr("Tap to see how this was worked out."), c.mu, 12.sp)
            }
            Body(tr("A rough guide from the forecast with the wind behind you. It knows nothing of airspace, terrain or the way back. Not an aim: your limits decide."), c.mu, 12.sp)
        }
    }
}
