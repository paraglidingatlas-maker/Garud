package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.MonthSplit
import com.paraglidingatlas.garud.data.SplitPart
import com.paraglidingatlas.garud.data.TimeSplit
import com.paraglidingatlas.garud.data.TimeSplitStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormatSymbols
import java.util.Locale
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

/** The last 12 months: what the logbook's months were made of. */
class MonthlyStats(val months: List<MonthSplit>, val sample: Boolean)

/** Monthly view: airtime and the climbing, gliding and searching shares per month, real flights only. */
@Composable
fun StatsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var stats by remember { mutableStateOf<MonthlyStats?>(null) }
    LaunchedEffect(Unit) {
        stats = withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val since = now - 400L * 24 * 3600 * 1000
            val all = FlightStore.list(context).filter { it.startMs >= since }
            // Samples only when there are no real flights, so invented flights never mix into real numbers.
            val real = all.filter { !DemoFlights.isDemo(it.id) }
            val use = real.ifEmpty { all }
            val splits = use.mapNotNull { TimeSplitStore.get(context, it) }
            MonthlyStats(TimeSplit.monthly(splits, now), sample = real.isEmpty() && use.isNotEmpty())
        }
    }
    StatsContent(stats, onBack)
}

/** The layout, apart from loading, so it can be checked without a phone. */
@Composable
fun StatsContent(stats: MonthlyStats?, onBack: () -> Unit, scroll: androidx.compose.foundation.ScrollState = rememberScrollState()) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Last 12 months"), tr("Monthly stats"), onBack)
        Spacer(Modifier.height(2.dp))
        if (stats == null) { Body(tr("Loading…"), c.mu); return@Column }
        val m = stats.months
        val air = m.sumOf { it.airtimeS }
        val flights = m.sumOf { it.flights }
        if (flights == 0) {
            BTile(Modifier.fillMaxWidth()) {
                Body(tr("No flights in the last 12 months yet. Each flight you record adds to these bars."), c.tx)
            }
            WidePill(tr("Back"), onBack)
            return@Column
        }
        val climb = m.sumOf { it.climbS }; val glide = m.sumOf { it.glideS }; val search = m.sumOf { it.searchS }
        val total = (climb + glide + search).coerceAtLeast(1)

        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Kicker(trn(flights, "Airtime · {0} flight", "Airtime · {0} flights", flights), Color(0xFF9BA3AF), Modifier.weight(1f))
                    if (stats.sample) Text(tr("Sample"), color = c.lime, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x22C6F432)).padding(horizontal = 8.dp, vertical = 3.dp))
                }
                ValueUnit("${air / 3600}:${String.format(Locale.US, "%02d", (air % 3600) / 60)}", "h:mm", 56.sp, Color.White, Color(0xFF9BA3AF))
                Spacer(Modifier.height(12.dp))
                Row {
                    listOf(SplitPart.CLIMBING to climb, SplitPart.GLIDING to glide, SplitPart.SEARCHING to search).forEach { (p, s) ->
                        Column(Modifier.weight(1f)) {
                            Kicker(splitLabel(p), Color(0xFF9BA3AF))
                            ValueUnit("${(s * 100.0 / total).roundToInt()}", "%", 26.sp, splitColor(p), Color(0xFF9BA3AF))
                        }
                    }
                }
            }
        }
        if (stats.sample) Body(tr("No real flights yet, so these are the sample flights. Real flights replace them here as soon as you have one."), c.mu, 13.sp)

        XcSeasonSection() // Wave 4, I4-score: season score and best flight

        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Airtime by month"), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                    val most = m.maxOf { it.airtimeS }
                    Kicker(tr("most {0}", hoursMinutes(most)))
                }
                MonthBars(m, Modifier.fillMaxWidth().height(150.dp))
                Row(Modifier.fillMaxWidth()) {
                    m.forEach { mo ->
                        Text(monthLetter(mo.month), color = c.mu, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                            modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SplitPart.entries.forEach { p ->
                        Box(Modifier.size(10.dp).clip(CircleShape).background(splitColor(p)))
                        Spacer(Modifier.width(6.dp))
                        Kicker(splitLabel(p), c.mu)
                        Spacer(Modifier.width(14.dp))
                    }
                }
            }
        }

        // Months with flights, newest first.
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                m.filter { it.flights > 0 }.reversed().forEach { mo ->
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${monthName(mo.month)} ${mo.year}", color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                                fontFamily = InterTight, modifier = Modifier.weight(1f))
                            Text(hoursMinutes(mo.airtimeS), color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                        }
                        SplitBar(listOf(mo.climbS, mo.glideS, mo.searchS), Modifier.fillMaxWidth().height(12.dp))
                        val t = (mo.climbS + mo.glideS + mo.searchS).coerceAtLeast(1)
                        Kicker(trn(mo.flights, "{0} flight · climbing {1} · gliding {2} · searching {3}", "{0} flights · climbing {1} · gliding {2} · searching {3}", mo.flights, pct(mo.climbS, t), pct(mo.glideS, t), pct(mo.searchS, t)))
                    }
                }
            }
        }
        Kicker(tr("Airtime from take-off to landing. Searching: turning without gain, short turns and S-turns."), c.mu)
        Spacer(Modifier.height(16.dp))
    }
}

private fun pct(s: Long, t: Long) = "${(s * 100.0 / t).roundToInt()}%"

private fun monthLetter(m: Int) = DateFormatSymbols(com.paraglidingatlas.garud.data.Lang.locale).shortMonths[m - 1].take(1)
private fun monthName(m: Int) = DateFormatSymbols(com.paraglidingatlas.garud.data.Lang.locale).months[m - 1]

/** Twelve stacked bars: climbing at the bottom, then gliding, then searching. */
@Composable
private fun MonthBars(m: List<MonthSplit>, modifier: Modifier) {
    val c = LocalBento.current
    val cols = SplitPart.entries.map { splitColor(it) }
    Canvas(modifier.semantics { contentDescription = tr("Airtime by month, split into climbing, gliding and searching") }) {
        val n = m.size
        val hi = (m.maxOfOrNull { it.climbS + it.glideS + it.searchS } ?: 0L).coerceAtLeast(1)
        val slot = size.width / n
        val bw = slot * 0.62f
        drawLine(c.ln, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        m.forEachIndexed { i, mo ->
            val x = i * slot + (slot - bw) / 2
            val parts = listOf(mo.climbS, mo.glideS, mo.searchS)
            if (parts.sum() == 0L) {
                drawRoundRect(c.ln, Offset(x, size.height - 4.dp.toPx()), Size(bw, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
                return@forEachIndexed
            }
            var y = size.height
            parts.forEachIndexed { k, s ->
                val h = size.height * s / hi
                if (h > 0f) {
                    drawRect(cols[k], Offset(x, y - h), Size(bw, (h - 1.dp.toPx()).coerceAtLeast(1f)))
                    y -= h
                }
            }
        }
    }
}
