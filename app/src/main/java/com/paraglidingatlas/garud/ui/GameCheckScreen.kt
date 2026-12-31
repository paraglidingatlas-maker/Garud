package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.SiteStore
import com.paraglidingatlas.garud.game.Award
import com.paraglidingatlas.garud.game.GameFlightRow
import com.paraglidingatlas.garud.game.GameReport
import com.paraglidingatlas.garud.game.GameSync
import com.paraglidingatlas.garud.game.JudgeState
import com.paraglidingatlas.garud.game.Judge
import com.paraglidingatlas.garud.game.RuleSet
import com.paraglidingatlas.garud.game.Rules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.paraglidingatlas.garud.l10n.local
import com.paraglidingatlas.garud.l10n.tr

// G0: the owner's check of what the trophy engine found. Plain rows, no emblems, nothing celebratory. Pilots see none
// of it yet; G1 builds the real screens.

/** How many flights the check lists, newest first. */
private const val MAX_ROWS = 150

@Composable
fun GameCheckScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val report by GameSync.report.collectAsStateWithLifecycle()
    val atlas by SiteStore.atlas.collectAsStateWithLifecycle()
    var running by remember { mutableStateOf(false) }
    fun run() {
        if (running) return
        running = true
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { SiteStore.load(context) }; GameSync.runNow(context) }
            running = false
        }
    }
    LaunchedEffect(Unit) { run() }
    val names = remember(atlas) { atlas?.sites.orEmpty().associate { it.id to it.name } }
    GameCheckContent(report, running, { names[it] ?: it }, onBack, ::run)
}

private fun day(ms: Long) = SimpleDateFormat("d MMM yyyy, HH:mm", com.paraglidingatlas.garud.data.Lang.locale).format(Date(ms))

/** "25 hours in the air", "Kerio Valley": the rule's English title with its number or site filled in. */
fun awardTitle(a: Award, rules: RuleSet?, siteName: (String) -> String): String {
    val t = rules?.rule(a.ruleId)?.title?.local() ?: a.ruleId
    return Rules.words(t, a.tier, a.each?.let(siteName))
}

@Composable
fun GameCheckContent(r: GameReport?, running: Boolean, siteName: (String) -> String, onBack: () -> Unit, onRun: () -> Unit) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Trophies (in testing)"), tr("Game check"), onBack)
        Body(tr("What the trophy engine found. Nothing here is shown to pilots yet."), c.mu, 14.sp)
        if (r == null) {
            Body(if (running) tr("Looking at your flights…") else tr("Nothing yet. It runs on the ground only, never while recording."), c.mu)
            Pill(tr("Run again"), onRun, Modifier.fillMaxWidth())
            return@Column
        }
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Line(tr("Stage the game judges with now"), r.stage.label)
                Line(tr("Rules"), tr("Version {0}", r.rulesVersion))
                Line(tr("Engine started"), r.state.gameStartMs?.let { day(it) } ?: tr("Not yet"))
                Line(tr("Last run"), day(r.atMs))
                Line(tr("Flights"), "${r.flights.size}")
            }
        }
        Pill(if (running) tr("Running…") else tr("Run again"), onRun, Modifier.fillMaxWidth())

        Heading(tr("Earned"))
        if (r.state.awards.isEmpty()) Body(tr("Nothing earned yet."), c.mu, 14.sp)
        r.state.awards.sortedBy { it.evidenceMs }.forEach { a -> AwardRow(a, r, siteName) }
        if (r.diff.held.isNotEmpty()) {
            Heading(tr("Waiting"))
            r.diff.held.forEach { e ->
                BTile(Modifier.fillMaxWidth()) {
                    Column {
                        Text(Rules.words(r.rules?.rule(e.ruleId)?.title?.local() ?: e.ruleId, e.tier, e.each?.let(siteName)),
                            fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                        Note(tr("Held or pending flight {0}", e.evidenceIds.joinToString()))
                    }
                }
            }
        }

        Heading(tr("Ground facts"))
        BTile(Modifier.fillMaxWidth()) {
            val g = r.ground
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Line(tr("SOS contact"), if (g.sosSet) tr("Set") else tr("Not set"))
                Line(tr("Retrieve contact"), if (g.retrieveSet) tr("Set") else tr("Not set"))
                Line(tr("Own limits"), if (g.limitsSet) tr("Set by you") else tr("Defaults"))
                Line(tr("Reserve packed"), g.reservePackedMs?.let { tr("{0}, every {1} days", day(it).substringBefore(','), g.repackDays) } ?: tr("No date"))
                Line(tr("Line check"), g.lineCheckMs?.let { day(it).substringBefore(',') } ?: tr("No date"))
                Line(tr("Licence skills dated"), "${g.licenceSkills.size}")
                Line(tr("Installed"), g.installMs?.let { day(it).substringBefore(',') } ?: tr("Unknown"))
            }
        }

        Heading(tr("Flights, newest first"))
        r.flights.take(MAX_ROWS).forEach { FlightRow(it, siteName) }
        if (r.flights.size > MAX_ROWS) Kicker(tr("{0} older flights not listed", r.flights.size - MAX_ROWS))
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun Heading(text: String) {
    val c = LocalBento.current
    Spacer(Modifier.height(4.dp))
    Text(text, color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
}

@Composable
private fun Line(label: String, value: String) {
    val c = LocalBento.current
    // Label and value in two columns; either wraps rather than pushing the other off the tile.
    androidx.compose.foundation.layout.Row {
        Text(label, color = c.mu, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = InterTight,
            modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(value, color = c.tx, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = InterTight,
            modifier = Modifier.weight(1f))
    }
}

/** Small grey words that wrap (a kicker would cut them off at one line). */
@Composable
private fun Note(text: String) = Body(text, LocalBento.current.mu, 12.sp)

@Composable
private fun AwardRow(a: Award, r: GameReport, siteName: (String) -> String) {
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(awardTitle(a, r.rules, siteName), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
            Note(listOfNotNull(
                day(a.evidenceMs),
                a.evidenceIds.firstOrNull()?.let { "flight $it" } ?: tr("ground fact"),
                if (a.history) tr("from your history") else null,
                if (a.retired) tr("rule retired") else null
            ).joinToString(" · "))
        }
    }
}

@Composable
private fun FlightRow(row: GameFlightRow, siteName: (String) -> String) {
    val c = LocalBento.current
    val f = row.facts
    val u = LocalUnits.current
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(day(f.takeoffMs) + (f.atlasSiteId?.let { " · " + siteName(it) } ?: ""), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                fontFamily = InterTight)
            Kicker(f.id)
            Body(f.trust.text, c.tx, 14.sp)
            val dropped = f.dropped.groupingBy { it }.eachCount().entries.joinToString("; ") { (k, n) -> if (n > 1) "$n: ${k.text}" else k.text }
            Body(keepUnits(tr("Segments: {0} kept", f.segmentsKept) + (if (f.dropped.isNotEmpty()) tr(", {0} dropped ({1})", f.dropped.size, dropped) else "") +
                tr(" · airtime {0}", airtimeHm(f.airtimeS))), c.tx, 14.sp)
            val j = row.judgement
            val state = when (j?.state) {
                JudgeState.JUDGED -> tr("Judged (") + j.source.name.lowercase(Locale.UK) + ")"
                JudgeState.UNKNOWN -> tr("Unknown")
                JudgeState.PENDING, null -> tr("Pending")
            }
            Body(keepUnits("$state: " + Judge.line(j, u.speedUnit, u.altUnit)), c.tx, 14.sp)
            if (j?.gameVerdict != null) Body(keepUnits(tr("Game limits: ") + j.gameVerdict.label.lowercase(Locale.UK) +
                (j.gameReasons.firstOrNull()?.let { ", " + com.paraglidingatlas.garud.data.GoNoGo.text(it, u.speedUnit, u.altUnit).replaceFirstChar { ch -> ch.lowercase(Locale.UK) } } ?: "")), c.mu, 13.sp)
            Body(tr("Game verdict: ") + row.gate.text, c.tx, 14.sp)
            val notes = listOfNotNull(
                if (f.newSite) tr("first flight at a new site") else null,
                f.currency.takeIf { it.isNotEmpty() }?.let { "currency: " + it.joinToString { k -> k.name.lowercase(Locale.UK) } },
                if (f.decisionBefore) tr("decision screen before take-off") else null,
                if (f.landedBeforeSunset == false) tr("landed within 30 min of sunset") else null,
                f.held.takeIf { it.isNotEmpty() }?.let { h -> h.joinToString { it.text } + if (f.heldReleased) " (released)" else "" },
                f.tour?.let { "tour: " + it.groupName + if (it.sample) " (sample)" else "" }
            )
            if (notes.isNotEmpty()) Note(notes.joinToString(" · "))
        }
    }
}

private fun airtimeHm(s: Long) = String.format(Locale.UK, "%d:%02d h", s / 3600, (s % 3600) / 60)
