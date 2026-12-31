package com.paraglidingatlas.garud.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.DemoMode
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Stress
import com.paraglidingatlas.garud.data.TourBest
import com.paraglidingatlas.garud.data.TourFlightLine
import com.paraglidingatlas.garud.data.TourReport
import com.paraglidingatlas.garud.data.TourReports
import com.paraglidingatlas.garud.data.TourRole
import com.paraglidingatlas.garud.data.TourTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.paraglidingatlas.garud.l10n.tr

// Wave 8, 8.2: the end-of-tour report, made on this phone from the flights flown in a tour group.

/** What the screen has found in the logbook: the tours flown (newest first) and the report of the one shown. */
private class TourReportData(val tours: List<Pair<TourTag, Int>>, val report: TourReport?)

private fun loadTourReport(context: Context, code: String?): TourReportData {
    val flights = FlightStore.list(context)
    val tags = flights.mapNotNull { f -> FlightFiles.readTour(FlightStore.dir(context, f.id))?.let { f.id to it } }.toMap()
    val tours = TourReports.tours(flights, tags)
    val tag = tours.firstOrNull { it.first.code == code }?.first ?: tours.firstOrNull()?.first ?: return TourReportData(tours, null)
    val p = Settings.state.value
    val year = Calendar.getInstance().get(Calendar.YEAR)
    val lines = flights.filter { tags[it.id]?.code == tag.code }.map { s ->
        val stress = runCatching { FlightStore.load(context, s.id)?.let { Stress.analyse(it, p.restingHr, p.maxHr, p.birthYear, year) } }.getOrNull()
        val notes = runCatching { FlightStore.loadNotes(context, s.id) }.getOrNull()
        TourFlightLine(s.id, s.startMs, s.durationS, s.distanceKm, s.maxAltM, s.maxClimb, notes?.site?.takeIf { it.isNotBlank() },
            stress?.measured, stress?.tenseMin, notes?.rating)
    }
    return TourReportData(tours, TourReports.build(tag, lines, TimeZone.getDefault().getOffset(System.currentTimeMillis()).toLong()))
}

@Composable
fun TourReportScreen(onBack: () -> Unit, onFlight: (String) -> Unit) {
    val context = LocalContext.current
    val demo by DemoMode.on.collectAsStateWithLifecycle()
    val prefs by Settings.state.collectAsStateWithLifecycle()
    var code by remember { mutableStateOf<String?>(null) }
    var data by remember { mutableStateOf<TourReportData?>(null) }
    LaunchedEffect(code) {
        data = withContext(Dispatchers.IO) { runCatching { loadTourReport(context, code) }.getOrElse { TourReportData(emptyList(), null) } }
    }
    val d = data
    // Demo mode with no tour flown yet: an invented tour, so the report can be seen before the first one.
    val sample = remember { TourReports.sample(System.currentTimeMillis()) }
    TourReportContent(
        loading = d == null, tours = d?.tours.orEmpty(), report = d?.report ?: if (demo && d != null) sample else null,
        pilotName = prefs.pilotName, units = Units(prefs),
        onBack = onBack, onTour = { code = it }, onFlight = onFlight,
        onShare = { text -> shareText(context, text, tr("Share")) }
    )
}

private fun shareText(context: Context, text: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, title))
}

private fun day(ms: Long): String = SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(ms))

/** The report as text, for the share sheet. */
fun tourReportText(r: TourReport, pilotName: String, u: Units): String = buildString {
    append(pilotName.trim().ifEmpty { "My" }.let { if (it == "My") tr("My tour") else tr("{0}: tour", it) })
    append(if (r.tag.groupName.isBlank()) "" else " \"${r.tag.groupName}\"").append('\n')
    append(tr("{0} flights on {1} days, {2} in the air, ", r.flights.size, r.days, TourReports.airtime(r.airtimeS)))
    append(tr("{0} {1}, highest {2} {3}\n", u.dist(r.distanceKm * 1000), u.dist, u.alt(r.maxAltM.toDouble()), u.alt))
    r.best?.let { append(bestTitle(it)).append(": ").append(bestFacts(it, u)).append('\n') }
    r.stress?.let { append(TourReports.stressLine(it)).append('\n') }
    append(tr("Recorded with Garud"))
}

private fun bestTitle(b: TourBest): String = when (b.kind) {
    TourBest.Kind.FURTHEST -> tr("Furthest flight")
    TourBest.Kind.LONGEST -> tr("Longest flight")
    TourBest.Kind.HIGHEST -> tr("Highest flight")
}

/** The facts of the best flight in a line; [tile] leaves out the one the tile already shows as its big number. */
private fun bestFacts(b: TourBest, u: Units, tile: Boolean = false): String = listOfNotNull(
    "${u.dist(b.line.distanceKm * 1000.0)} ${u.dist}".takeIf { !(tile && b.kind == TourBest.Kind.FURTHEST) },
    TourReports.airtime(b.line.durationS).takeIf { !(tile && b.kind == TourBest.Kind.LONGEST) },
    "up to ${u.alt(b.line.maxAltM.toDouble())} ${u.alt}".takeIf { !(tile && b.kind == TourBest.Kind.HIGHEST) },
    day(b.line.startMs), b.line.site
).joinToString(", ")

/** The report's layout, so it can be checked without a phone. */
@Composable
fun TourReportContent(
    loading: Boolean, tours: List<Pair<TourTag, Int>>, report: TourReport?, pilotName: String = "", units: Units = Units(),
    onBack: () -> Unit = {}, onTour: (String) -> Unit = {}, onFlight: (String) -> Unit = {}, onShare: (String) -> Unit = {}
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Tour"), tr("Tour report"), onBack)
        if (loading) { Body(tr("Reading your flights…"), c.mu, 14.sp); return@Column }
        if (report == null) {
            BTile(Modifier.fillMaxWidth(), pad = 18.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Big(tr("No tour flights yet"), 26.sp)
                    Body(tr("Flights you record while you are in a tour group are gathered here: your flights, how your pulse ") +
                        tr("settled over the days, and your best flight. Join a group under Tour, then fly."), c.mu, 14.sp)
                }
            }
            return@Column
        }
        val r = report
        if (tours.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tours.take(3).forEach { (t, _) ->
                Pill(t.groupName.ifBlank { t.code }.take(16), { onTour(t.code) }, strong = t.code == r.tag.code)
            }
        }
        // Totals
        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Kicker(if (r.tag.sample) tr("Sample tour") else if (r.tag.role == TourRole.GUIDE) tr("Your flights as guide of") else tr("Your tour"), Color(0xFF9BA3AF))
                Text(r.tag.groupName.ifBlank { tr("Tour {0}", r.tag.code) }, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                    fontFamily = InterTight, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (r.flights.isNotEmpty()) Kicker(day(r.flights.first().startMs) + " to " + day(r.flights.last().startMs), Color(0xFF9BA3AF))
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    Figure("${r.flights.size}", if (r.flights.size == 1) tr("flight") else tr("flights"), Modifier.weight(1f))
                    Figure(TourReports.airtime(r.airtimeS), tr("in the air"), Modifier.weight(1.6f))
                }
                Row(Modifier.fillMaxWidth()) {
                    Figure(units.dist(r.distanceKm * 1000), "${units.dist} flown", Modifier.weight(1f))
                    Figure(units.alt(r.maxAltM.toDouble()), "${units.alt} highest", Modifier.weight(1.6f))
                }
            }
        }
        // Best flight
        r.best?.let { b ->
            BTile(Modifier.fillMaxWidth(), bg = c.lime, fg = Color(0xFF14171C), pad = 16.dp, onClick = { onFlight(b.line.id) }.takeIf { !r.tag.sample }) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Kicker(tr("Your best flight · ") + bestTitle(b).lowercase(Locale.ROOT), Color(0xFF14171C).copy(alpha = 0.7f))
                    Big(when (b.kind) {
                        TourBest.Kind.FURTHEST -> "${units.dist(b.line.distanceKm * 1000.0)} ${units.dist}"
                        TourBest.Kind.LONGEST -> TourReports.airtime(b.line.durationS)
                        TourBest.Kind.HIGHEST -> "${units.alt(b.line.maxAltM.toDouble())} ${units.alt}"
                    }, 40.sp, Color(0xFF14171C))
                    Body(bestFacts(b, units, tile = true), Color(0xFF14171C), 14.sp, FontWeight.Bold)
                }
            }
        }
        // Progress
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Kicker(tr("Your progress"))
                val s = r.stress
                if (s != null) {
                    Body(TourReports.stressLine(s), c.tx, 17.sp, FontWeight.ExtraBold)
                    StressDots(r.flights)
                    Body(tr("Stress from pulse on a scale of 1 (calm) to 5, one mark per flight, oldest first. It describes your pulse ") +
                        tr("against your own calm pulse; it is not a health measure."), c.mu, 12.sp)
                } else Body(tr("Fly with a chest strap on at least two flights of a tour and this shows how your pulse settled over the days."), c.mu, 14.sp)
                r.confidence?.let { (a, b) ->
                    Body(tr("Your own confidence rating went from {0} to {1} out of 5.", a, b), c.tx, 15.sp, FontWeight.Bold)
                }
            }
        }
        // Flights
        Kicker(tr("Flights"))
        r.flights.forEach { f ->
            BTile(Modifier.fillMaxWidth(), pad = 12.dp, onClick = { onFlight(f.id) }.takeIf { !r.tag.sample }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(day(f.startMs) + (f.site?.let { " · $it" } ?: ""), color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                            fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Kicker("${TourReports.airtime(f.durationS)} · ${units.dist(f.distanceKm * 1000.0)} ${units.dist} · up to ${units.alt(f.maxAltM.toDouble())} ${units.alt}")
                    }
                    f.measured?.let { m -> StressMark(m) }
                }
            }
        }
        WidePill(tr("Share my tour report"), { onShare(tourReportText(r, pilotName, units)) }, strong = true)

        // Words for the guide
        var words by remember(r.tag.code) { mutableStateOf("") }
        var mayPublish by remember(r.tag.code) { mutableStateOf(false) }
        Spacer(Modifier.height(4.dp))
        Text(tr("How was the tour?"), color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
        BTile(Modifier.fillMaxWidth(), pad = 14.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Body(tr("A few words to your guide: what you learned, what you would tell a pilot who is thinking of coming. ") +
                    tr("You choose the app it is sent with, and nothing is sent until you tap the button."), c.mu, 13.sp)
                BentoField(tr("Your words"), words, { words = it.take(600) }, tr("The week in two or three sentences"), onTile = true)
                Toggle(tr("They may publish this"), if (mayPublish) tr("With your first name only") else tr("Off: for your guide's eyes only"),
                    mayPublish) { mayPublish = it }
                val msg = TourReports.testimonial(words, pilotName.trim().substringBefore(' '), r.tag.groupName, mayPublish)
                WidePill(tr("Send to my guide"), { msg?.let(onShare) }, strong = msg != null)
                if (msg == null) Kicker(tr("Write a few words first"))
            }
        }
        if (r.tag.role == TourRole.GUIDE && !r.tag.sample) {
            WidePill(tr("Ask the group for their reports"), { onShare(TourReports.askGroup(r.tag.groupName)) })
            Body(tr("Sends a short message telling your pilots where their report is and that they can send you a few words."), c.mu, 13.sp)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier) {
    Column(modifier.clearAndSetSemantics { contentDescription = "$value $label" }) {
        Text(value, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
        Kicker(label, Color(0xFF9BA3AF))
    }
}

/** One flight's stress from pulse, 1 to 5: a number on its stress colour. */
@Composable
private fun StressMark(level: Int, modifier: Modifier = Modifier) {
    Text("$level", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
        modifier = modifier.background(stressColor((level - 1) / 4.0), androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
            .padding(horizontal = 11.dp, vertical = 5.dp)
            .clearAndSetSemantics { contentDescription = tr("Stress from pulse {0} of 5", level) })
}

@Composable
private fun StressDots(flights: List<TourFlightLine>) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        flights.mapNotNull { it.measured }.take(12).forEach { StressMark(it) }
    }
}
