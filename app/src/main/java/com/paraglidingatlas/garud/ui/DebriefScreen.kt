package com.paraglidingatlas.garud.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.Findings
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

@Composable
fun DebriefScreen(
    id: String, onBack: () -> Unit, onFinding: (Int) -> Unit = {}, onMoment: (Long) -> Unit = {}, onRetrieve: () -> Unit = {},
    onReplay: () -> Unit = {}, onShareCard: () -> Unit = {}, onThermal: (Int) -> Unit = {},
    onEdit: () -> Unit = {}, // Wave 5, R7: site, wing and notes
    onManoeuvres: () -> Unit = {}, // Wave 7, 7.5 and 7.6: manoeuvres and collapse-like moments of this flight
    onScarePlan: () -> Unit = {}, // Wave 7, 7.3: the return-after-a-scare plan (confidence screen)
    onWebPage: () -> Unit = {}, // Wave 8, 8.1: the flight page on the web
    onScreen: (Screen) -> Unit = {} // G1
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope() // Wave 5, R7
    var flight by remember { mutableStateOf<Flight?>(null) }
    var missing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(id) { com.paraglidingatlas.garud.game.ActivityStore.log(context, com.paraglidingatlas.garud.game.ActivityKind.DEBRIEF_OPENED, id) } // G0: a held flight is released on a later look
    LaunchedEffect(id) {
        val f = withContext(Dispatchers.IO) { FlightStore.load(context, id) }
        if (f == null || f.samples.isEmpty()) missing = true else flight = f
    }
    // G0, E1: the verdict at take-off, read again whenever the logbook changes (it may be judged meanwhile).
    val changes by FlightStore.changes.collectAsStateWithLifecycle()
    var judgement by remember { mutableStateOf<com.paraglidingatlas.garud.game.Judgement?>(null) }
    LaunchedEffect(id, changes) {
        judgement = withContext(Dispatchers.IO) { com.paraglidingatlas.garud.game.Judge.read(FlightStore.dir(context, id)) }
    }

    DebriefContent(
        flight = flight,
        missing = missing,
        onBack = onBack,
        // Wave 5, R7: shared with the pilot and glider in the header (imported files unchanged).
        onShareIgc = { flight?.let { f -> scope.launch { withContext(Dispatchers.IO) { IgcShare.file(context, id) }?.let { shareAt(context, it, tr("Garud flight {0}.igc", f.summary.id)) } } } },
        onShareCsv = { flight?.let { share(context, id, "samples.csv", tr("Garud flight {0}.csv", it.summary.id)) } },
        onDelete = { confirmDelete = true },
        onFinding = onFinding,
        onMoment = onMoment,
        onRetrieve = onRetrieve,
        onReplay = onReplay,
        onShareCard = onShareCard,
        onThermal = onThermal,
        onEdit = onEdit, // Wave 5, R7
        onManoeuvres = onManoeuvres, // Wave 7, 7.5 and 7.6
        onScarePlan = onScarePlan, // Wave 7, 7.3
        onScreen = onScreen, // G1
        onWebPage = onWebPage, // Wave 8, 8.1
        judgement = judgement // G0, E1
    )

    if (confirmDelete) {
        BentoConfirm(
            title = tr("Delete this flight?"),
            text = tr("The track and heart rate data are removed from this phone. This cannot be undone.") +
                // Wave 8, 8.1
                if (com.paraglidingatlas.garud.data.WebShareStore.get(context, id) != null) tr(" Its page on the web is removed too.") else "",
            confirm = tr("Delete flight"),
            dismiss = tr("Keep it"),
            onConfirm = {
                confirmDelete = false
                FlightStore.delete(context, id)
                onBack()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

/** The debrief layout, apart from loading and sharing, so it can be checked without a phone. */
@Composable
fun DebriefContent(
    flight: Flight?,
    missing: Boolean,
    onBack: () -> Unit,
    onShareIgc: () -> Unit,
    onShareCsv: () -> Unit,
    onDelete: () -> Unit,
    onFinding: (Int) -> Unit = {},
    onMoment: (Long) -> Unit = {},
    onRetrieve: () -> Unit = {},
    onReplay: () -> Unit = {},
    onShareCard: () -> Unit = {},
    onThermal: (Int) -> Unit = {},
    onEdit: () -> Unit = {}, // Wave 5, R7
    onManoeuvres: () -> Unit = {}, // Wave 7, 7.5 and 7.6
    onScarePlan: () -> Unit = {}, // Wave 7, 7.3
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    judgement: com.paraglidingatlas.garud.game.Judgement? = null, // G0, E1
    onScreen: (Screen) -> Unit = {}, // G1
    onWebPage: () -> Unit = {} // Wave 8, 8.1
) {
    val c = LocalBento.current
    val u = LocalUnits.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val f = flight
        ScreenHeader(f?.let { formatDate(it.summary.startMs) } ?: tr("Logbook"), tr("Debrief"), onBack)
        Spacer(Modifier.height(2.dp))
        if (missing) {
            BTile(Modifier.fillMaxWidth()) { Body(tr("This flight could not be opened."), c.tx) }
            WidePill(tr("Back to logbook"), onBack, strong = true)
            return@Column
        }
        if (f == null) {
            Body(tr("Loading…"), c.mu)
            return@Column
        }
        val s = f.summary
        val sample = DemoFlights.isDemo(s.id)
        val body = rememberFlightBody(f)
        val latest = rememberIsLatest(f)
        // Unrated: "How did it feel?" first, before the numbers. Rated: the airtime stays on top.
        val ratedAtOpen = remember(f) { f.notes.rating != null }
        var feelSettled by remember(f) { mutableStateOf(false) } // G1: the game tile waits for this
        if (!ratedAtOpen) FeelCard(f, body, onSettled = { feelSettled = true })

        FlightPictureTile(f, onShareCard) // Pack C, C4: the page opens on a picture

        // The flight at a glance.
        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Kicker(tr("Airtime"), Color(0xFF9BA3AF), Modifier.weight(1f))
                    if (sample) Text(tr("Sample"), color = c.lime, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x22C6F432)).padding(horizontal = 8.dp, vertical = 3.dp))
                }
                ValueUnit(airtime(s.durationS), "h:mm", 60.sp, Color.White, Color(0xFF9BA3AF))
                Spacer(Modifier.height(14.dp))
                Row {
                    HeroStat(tr("Distance"), u.dist(s.distanceKm * 1000.0), u.dist, Color.White, Modifier.weight(1f))
                    HeroStat(tr("Max alt"), u.alt(s.maxAltM.toDouble()), u.alt, c.sky, Modifier.weight(1.2f))
                    HeroStat(tr("Best climb"), u.climb(s.maxClimb), if (u.climbUnit == com.paraglidingatlas.garud.data.ClimbUnit.MS) "m/s" else "×100", c.lime, Modifier.weight(1.1f))
                }
            }
        }
        BestTodayRow(f, onScreen) // Pack C, C2: "a best today"
        if (!sample) TakeoffVerdictRow(judgement) // G0, E1: a quiet row under the summary
        // docs/specs/demo.md: a flight from the demo library is a real track with an invented pulse.
        val library = com.paraglidingatlas.garud.data.DemoLibrary.isLibrary(f.meta)
        if (library) Body(tr("Demo flight: a real flight by {0} ({1}). The heart rate is invented, to show what a debrief looks like.",
            com.paraglidingatlas.garud.data.DemoLibrary.PILOT, com.paraglidingatlas.garud.data.DemoLibrary.LICENCE), c.mu, 13.sp)
        else if (sample) Body(tr("Sample flight. The track and heart rate are invented, to show what a debrief looks like."), c.mu, 13.sp)
        // Wave 5, R5: an imported flight says where it came from; it has no pulse, voice notes or retrieve.
        val imported = f.meta?.imported == true && !library
        if (imported) Body(importedLine(f), c.mu, 13.sp)
        LogbookLine(f, onEdit) // Wave 5, R7: site, wing and notes, with Edit
        RetrieveButton(latest && !imported, onRetrieve)
        ReplayShareRow(onReplay, onShareCard)
        GameDebriefTile(f, latest, feelSettled, onScreen) // G1, builder A (ui/TrophyUi.kt)
        LandedByChoiceRow(f) // G1, builder D (ui/GroundLogScreen.kt)
        if (ratedAtOpen) FeelCard(f, body, onSettled = { feelSettled = true })
        ScareLine(f, onScarePlan) // Wave 7, 7.3: "I had a scare", in ui/ConfidenceScreen.kt
        if (!sample) JournalTile(f) // Pack B, B5: yes or no tags for the day
        if (!sample || library) ForecastCheckTile(f) // Pack A, A5: the forecast against what was flown

        // Findings, numbered to match the marks on the charts.
        val findings = remember(f) { Findings.of(f) }
        val marks = findings.map { it.atS.toFloat() / s.durationS.coerceAtLeast(1) }
        if (findings.isNotEmpty()) {
            BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Kicker((if (findings.size == 1) tr("One finding") else tr("{0} findings", numberWord(findings.size))) + tr(" · tap one to see that moment"), c.softTx)
                    findings.forEachIndexed { n, it ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .clickable(role = androidx.compose.ui.semantics.Role.Button) { onFinding(n) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(c.tx), contentAlignment = Alignment.Center) {
                                Text("${n + 1}", color = c.bg, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(it.title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                                    Text(formatDuration(it.atS), color = c.softTx, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                                }
                                Body(it.detail, c.tx, 14.sp)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text("›", color = c.softTx, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Kicker(tr("Confidence low · one flight, no personal baseline yet"), c.softTx)
                }
            }
        }

        // Wave 2, A1 and A2: time split and thermals.
        FlightMadeOfSection(f, onThermal)
        // Wave 4, I4-task: the task flown, for flights saved with one.
        FlightTaskTile(f)

        XcDebriefSection(f) // Wave 4, I4-score: the cross-country score
        PhotosSection(f) // Step 10: photos on the track

        // Altitude.
        val alt = remember(f) { f.samples.map { it.gpsAlt.toFloat() } }
        BTile(Modifier.fillMaxWidth()) {
            Column {
                ChartHead(tr("Altitude"), "${u.alt(alt.min().toDouble())} – ${u.alt(alt.max().toDouble())} ${u.alt}")
                StressAltitudeChart(alt, body, marks)
                TimeAxis(s.durationS)
            }
        }

        // Pulse.
        // Smoothed over thirty seconds so the line shows the trend, not every beat.
        val hr = remember(f) {
            val raw = f.samples.map { it.hr?.toFloat() }
            raw.indices.map { i ->
                if (raw[i] == null) null
                else raw.subList(maxOf(0, i - 15), minOf(raw.size, i + 15)).filterNotNull().average().toFloat()
            }
        }
        val seen = remember(f) { f.samples.mapNotNull { it.hr?.toFloat() } }
        if (!imported || seen.size >= 10) BTile(Modifier.fillMaxWidth()) { // Wave 5, R5
            Column {
                if (seen.size < 10) {
                    Kicker(tr("Pulse"))
                    Spacer(Modifier.height(4.dp))
                    Body(tr("No heart rate was recorded. Connect a chest strap before the next flight."), c.mu, 14.sp)
                } else {
                    ChartHead(tr("Pulse"), tr("{0} – {1} bpm", seen.min().roundToInt(), seen.max().roundToInt()))
                    BentoChart(hr, c.pulse, tr("Heart rate through the flight"), marks)
                    TimeAxis(s.durationS)
                }
            }
        }

        StressSection(f, body, onMoment)
        GuideNotesSection(s.id, s.startMs, onMoment) // Wave 8, 8.3: comments from the guide of a tour group
        ManoeuvresDebriefTile(f, onManoeuvres) // Wave 7, 7.5 and 7.6

        if (s.avgHr != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BTile(Modifier.weight(1f)) {
                    Column { Kicker(tr("Average pulse")); ValueUnit("${s.avgHr}", "bpm", 36.sp, c.pulse) }
                }
                BTile(Modifier.weight(1f)) {
                    Column { Kicker(tr("Highest pulse")); ValueUnit("${s.maxHr}", "bpm", 36.sp, c.pulse) }
                }
            }
            BTile(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Kicker(tr("Variability (RMSSD)"))
                        Spacer(Modifier.height(2.dp))
                        Body(tr("Whole-flight figure. It only means something next to your own other flights."), c.mu, 13.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    if (s.rmssdMs != null) ValueUnit("${s.rmssdMs}", "ms", 36.sp, c.ok)
                    else Kicker(tr("Too few clean beats"))
                }
            }
        }

        // Speed to fly (A4).
        StfDebriefSection(f)

        LiveDebriefLine(f) // Wave 3, S2: points sent and battery, when live tracking was on

        if (!imported) VoiceNotesCard(f, latest) // Wave 5, R5
        Spacer(Modifier.height(4.dp))
        WidePill(tr("Flight page on the web"), onWebPage) // Wave 8, 8.1
        WidePill(tr("Share IGC track"), onShareIgc)
        WidePill(tr("Share full data (CSV)"), onShareCsv)
        WidePill(tr("Delete flight"), onDelete, color = c.pulse)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun HeroStat(label: String, value: String, unit: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Kicker(label, Color(0xFF9BA3AF))
        ValueUnit(value, unit, 26.sp, color, Color(0xFF9BA3AF))
    }
}

@Composable
private fun ChartHead(title: String, range: String) {
    val c = LocalBento.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
        Kicker(range)
    }
}

@Composable
private fun TimeAxis(durationS: Long) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Kicker(tr("Take-off"), modifier = Modifier.weight(1f))
        Kicker(tr("Landing · {0}", airtime(durationS)))
    }
}

// Wave 5, R5
private fun importedLine(f: Flight): String {
    val m = f.meta
    val glider = m?.sourceGlider?.let { " · $it" } ?: ""
    return tr("Imported from {0}{1}. No pulse: the file has none.", m?.sourceName?.ifBlank { null } ?: tr("an IGC file"), glider)
}

private fun airtime(s: Long) = String.format(Locale.US, "%d:%02d", s / 3600, (s % 3600) / 60)

private fun numberWord(n: Int) = listOf("No", tr("One"), tr("Two"), tr("Three"), tr("Four"), tr("Five")).getOrElse(n) { n.toString() }

private fun share(context: Context, id: String, fileName: String, title: String) {
    val file = FlightStore.file(context, id, fileName)
    if (!file.exists()) return
    shareAt(context, file, title)
}

/** Wave 5, R7: the share sheet for one file (in the flights or share folder). */
private fun shareAt(context: Context, file: java.io.File, title: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/octet-stream")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, title)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, tr("Share flight")))
}

/** Wave 5, R7: the flight's site, wing and note under the airtime, with a small Edit button. */
@Composable
private fun LogbookLine(f: Flight, onEdit: () -> Unit) {
    val c = LocalBento.current
    val wing = f.notes.wingName ?: f.meta?.wing?.takeIf { !it.generic }?.name.orEmpty()
    val where = listOf(f.notes.site.orEmpty(), wing, if (f.notes.tandem) tr("Tandem") else "").filter { it.isNotBlank() }.joinToString("  ·  ") // Step 10
    BTile(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(where.ifEmpty { tr("No site or wing yet") }, color = if (where.isEmpty()) c.mu else c.tx, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, fontFamily = InterTight)
                if (f.notes.text.isNotBlank()) Body(f.notes.text, c.tx, 14.sp)
            }
            Spacer(Modifier.width(10.dp))
            Pill(tr("Edit"), onEdit)
        }
    }
}
