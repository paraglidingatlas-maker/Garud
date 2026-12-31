package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.ReadinessStore
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Site
import com.paraglidingatlas.garud.data.SiteStore
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.game.ActiveWeek
import com.paraglidingatlas.garud.game.ActivityEntry
import com.paraglidingatlas.garud.game.ActivityKind
import com.paraglidingatlas.garud.game.ActivityStore
import com.paraglidingatlas.garud.game.CallStore
import com.paraglidingatlas.garud.game.Choice
import com.paraglidingatlas.garud.game.Engine
import com.paraglidingatlas.garud.game.GameSync
import com.paraglidingatlas.garud.game.GoalFacts
import com.paraglidingatlas.garud.game.GoalProgress
import com.paraglidingatlas.garud.game.Goals
import com.paraglidingatlas.garud.game.GoodCallFact
import com.paraglidingatlas.garud.game.Grade
import com.paraglidingatlas.garud.game.GroundEntry
import com.paraglidingatlas.garud.game.GroundItem
import com.paraglidingatlas.garud.game.GroundKind
import com.paraglidingatlas.garud.game.GroundLog
import com.paraglidingatlas.garud.game.GroundSince
import com.paraglidingatlas.garud.game.GroundStore
import com.paraglidingatlas.garud.game.LandedChoice
import com.paraglidingatlas.garud.game.LimitsHistoryStore
import com.paraglidingatlas.garud.game.Pause
import com.paraglidingatlas.garud.game.PauseReason
import com.paraglidingatlas.garud.game.PilotStage
import com.paraglidingatlas.garud.game.ReserveDetail
import com.paraglidingatlas.garud.game.Season
import com.paraglidingatlas.garud.game.SeasonFile
import com.paraglidingatlas.garud.game.SeasonGoal
import com.paraglidingatlas.garud.game.SeasonStore
import com.paraglidingatlas.garud.game.Stage
import com.paraglidingatlas.garud.game.Trust
import com.paraglidingatlas.garud.game.Weeks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import com.paraglidingatlas.garud.l10n.tr

// G1, builder D: the ground log, "Landed early by choice", active weeks and season goals. The ground log and the
// landed-by-choice toggle are records and stay with Show trophies off; the weeks and goals cards hide with it.

// ---------- small shared pieces (also used by ui/GoodCallScreen.kt) ----------

/** A place a call or a ground entry can name: a saved place or an Atlas site, with its distance from the phone. */
data class NearPlace(val name: String, val lat: Double, val lon: Double, val alt: Double, val siteId: String? = null, val distanceM: Double? = null) {
    val key: String get() = (siteId ?: "place") + "|" + name
}

/** Saved places and Atlas sites, nearest to [here] first (in their own order when the phone has no fix). */
fun nearPlaces(saved: List<Place>, sites: List<Site>, here: Pair<Double, Double>?): List<NearPlace> {
    val all = sites.map { s -> NearPlace(s.name, s.lat, s.lon, s.takeoffs.firstOrNull()?.alt ?: Double.NaN, s.id) } +
        saved.map { NearPlace(it.name, it.lat, it.lon, it.alt) }
    if (here == null) return all.distinctBy { it.name.lowercase(Locale.ROOT) }
    return all.map { it.copy(distanceM = Stats.haversine(here.first, here.second, it.lat, it.lon)) }
        .sortedBy { it.distanceM }.distinctBy { it.name.lowercase(Locale.ROOT) }
}

/** [nearPlaces] for the phone's last fix (as go or no-go reads it), read off the main thread. */
@Composable
internal fun rememberNearPlaces(): List<NearPlace> {
    val context = LocalContext.current
    val saved by Places.all.collectAsStateWithLifecycle()
    val atlas by SiteStore.atlas.collectAsStateWithLifecycle()
    val here by produceState<Pair<Double, Double>?>(null) {
        value = withContext(Dispatchers.IO) {
            runCatching { SiteStore.load(context) }
            runCatching { Here.lastKnown(context)?.let { it.latitude to it.longitude } }.getOrNull()
        }
    }
    return remember(saved, atlas, here) { nearPlaces(saved, atlas?.sites.orEmpty(), here) }
}

@Composable
internal fun GChip(text: String, on: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(if (on) c.orange else c.bg)
            .then(if (enabled) Modifier.clickable(role = Role.Checkbox, onClick = onClick) else Modifier.alpha(0.4f))
            .padding(horizontal = 6.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (on) Color.White else c.tx, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
}

/** Chips in rows of [perRow], each as wide as the others. */
@Composable
internal fun ChipGrid(options: List<String>, perRow: Int, isOn: (Int) -> Boolean, onTap: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.chunked(perRow).forEachIndexed { r, line ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                line.forEachIndexed { k, o -> val i = r * perRow + k; GChip(o, isOn(i), Modifier.weight(1f)) { onTap(i) } }
                repeat(perRow - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun GMark(text: String, color: Color) {
    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 3.dp))
}

// ---------- the ground log ----------

private val KINDS = listOf(GroundKind.GROUND_HANDLING, GroundKind.RESERVE_PRACTICE, GroundKind.WALKED_DOWN, GroundKind.GEAR_CHECK)
private val MINUTES = listOf(15, 20, 30, 45, 60, 90)
private val GEAR = listOf(tr("Lines and risers"), tr("Harness"), tr("Reserve handle"), tr("Full check"))

@Composable
fun GroundLogScreen(onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by Settings.state.collectAsStateWithLifecycle()
    var items by remember { mutableStateOf<List<GroundItem>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) { items = withContext(Dispatchers.IO) { GroundStore.all(context) } }
    var deleting by remember { mutableStateOf<GroundItem?>(null) }
    var failed by remember { mutableStateOf(false) } // G1 fix X: a disk error shows a line, never a crash
    val near = rememberNearPlaces()
    GroundLogContent(items, prefs.demo, near, failed, onBack, onSave = { item ->
        scope.launch { failed = withContext(Dispatchers.IO) { runCatching { GroundStore.add(context, item) }.isFailure }; reload++ }
    }, onDelete = { deleting = it })
    deleting?.let { d ->
        BentoConfirm(tr("Delete this entry?"), tr("{0} on {1} goes from your ground log.", GroundLog.label(d.entry.kind), groundDay(d.entry.t)),
            tr("Delete"), tr("Keep"), onConfirm = {
                deleting = null
                scope.launch { failed = withContext(Dispatchers.IO) { runCatching { GroundStore.delete(context, d.entry.id) }.isFailure }; reload++ }
            }, onDismiss = { deleting = null })
    }
}

/** The layout, apart from loading, so it can be checked without a phone. */
@Composable
fun GroundLogContent(
    items: List<GroundItem>?, demo: Boolean, near: List<NearPlace>, failed: Boolean, onBack: () -> Unit,
    onSave: (GroundItem) -> Unit, onDelete: (GroundItem) -> Unit
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("On the ground"), tr("Ground log"), onBack)
        Spacer(Modifier.height(2.dp))
        AddEntryCard(near, demo, onSave)
        if (failed) Body(tr("Could not save to the phone. Try again."), c.mu, 13.sp)
        when {
            items == null -> Body(tr("Loading…"), c.mu)
            items.isEmpty() -> Body(tr("Nothing logged yet. Ground handling, reserve practice, a walk down and gear checks go here."), c.mu, 14.sp)
            else -> {
                Kicker(tr("Logged"))
                items.sortedByDescending { it.entry.t }.forEach { EntryRow(it) { onDelete(it) } }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun AddEntryCard(near: List<NearPlace>, demo: Boolean, onSave: (GroundItem) -> Unit) {
    val c = LocalBento.current
    var kind by rememberSaveable { mutableStateOf(GroundKind.GROUND_HANDLING) }
    var minutes by rememberSaveable { mutableStateOf("") }
    var detail by rememberSaveable { mutableStateOf("") }
    var place by rememberSaveable { mutableStateOf("") }
    var back by rememberSaveable { mutableIntStateOf(0) } // days before today
    val zone = remember { ZoneId.systemDefault() }
    val today = LocalDate.now(zone)
    val day = today.minusDays(back.toLong())
    val mins = minutes.toIntOrNull()?.takeIf { it in 1..(12 * 60) }
    val ok = when (kind) {
        GroundKind.GROUND_HANDLING -> mins != null
        GroundKind.RESERVE_PRACTICE -> detail.isNotBlank()
        else -> true
    }
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Add to the log"), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            if (demo) Body(tr("Demo mode: entries are kept as samples and never count."), c.sky, 13.sp, FontWeight.SemiBold)
            ChipGrid(KINDS.map { GroundLog.label(it) }, 2, { KINDS[it] == kind }) { i -> kind = KINDS[i]; detail = "" }
            when (kind) {
                GroundKind.GROUND_HANDLING -> {
                    Kicker(tr("Minutes"))
                    ChipGrid(MINUTES.map { "$it" }, 6, { minutes == MINUTES[it].toString() }) { i -> minutes = MINUTES[i].toString() }
                    BentoField(tr("Or type the minutes"), minutes, { minutes = it.filter { ch -> ch.isDigit() }.take(3) }, "40", KeyboardType.Number, onTile = true)
                }
                GroundKind.RESERVE_PRACTICE -> {
                    Kicker(tr("What kind"))
                    ChipGrid(ReserveDetail.ALL.map { ReserveDetail.label(it) }, 1, { ReserveDetail.ALL[it] == detail }) { i -> detail = ReserveDetail.ALL[i] }
                }
                GroundKind.GEAR_CHECK -> {
                    Kicker(tr("What you checked"))
                    ChipGrid(GEAR, 2, { GEAR[it] == detail }) { i -> detail = GEAR[i] }
                }
                GroundKind.WALKED_DOWN -> Body(tr("Hiked up and chose not to launch."), c.mu, 13.sp)
            }
            if (kind != GroundKind.GEAR_CHECK) {
                Kicker(tr("Where"))
                val shown = near.take(4)
                if (shown.isNotEmpty()) ChipGrid(shown.map { it.name }, 2, { shown[it].name == place }) { i -> place = shown[i].name }
                BentoField(tr("Place"), place, { place = it }, tr("Training slope"), onTile = true)
            }
            Kicker(tr("When"))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GChip("‹", false, Modifier.width(48.dp), enabled = back < 365) { back++ }
                Text(when (back) { 0 -> tr("Today"); 1 -> tr("Yesterday"); else -> day.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", com.paraglidingatlas.garud.data.Lang.locale)) },
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                GChip("›", false, Modifier.width(48.dp), enabled = back > 0) { back-- }
            }
            Pill(tr("Save"), {
                if (!ok) return@Pill
                val entry = GroundEntry(UUID.randomUUID().toString(), GroundLog.timeFor(day, System.currentTimeMillis(), zone), kind,
                    minutes = if (kind == GroundKind.GROUND_HANDLING) mins ?: 0 else 0, detail = detail.trim(),
                    place = if (kind == GroundKind.GEAR_CHECK) "" else place.trim())
                onSave(GroundItem(entry, sample = demo))
                minutes = ""; detail = ""; back = 0
            }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)), strong = ok)
        }
    }
}

@Composable
private fun EntryRow(item: GroundItem, onDelete: () -> Unit) {
    val c = LocalBento.current
    val e = item.entry
    BTile(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(GroundLog.label(e.kind), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                    if (item.sample) { Spacer(Modifier.width(8.dp)); GMark(tr("Sample"), c.mu) }
                }
                val words = listOfNotNull(
                    e.minutes.takeIf { e.kind == GroundKind.GROUND_HANDLING && it > 0 }?.let { "$it min" },
                    e.detail.takeIf { it.isNotBlank() }?.let { if (e.kind == GroundKind.RESERVE_PRACTICE) ReserveDetail.label(it) else it },
                    e.place.takeIf { it.isNotBlank() }
                )
                Kicker((listOf(groundDay(e.t)) + words).joinToString(" · "))
            }
            Pill(tr("Delete"), onDelete, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        }
    }
}

// ---------- landed by choice ----------

/** Debrief: "Landed early by choice" with a reason (writes choice.json). A logbook fact: shown with Show trophies off. */
@Composable
fun LandedByChoiceRow(flight: Flight) {
    val id = flight.summary.id
    if (DemoFlights.isDemo(id)) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loaded by remember(id) { mutableStateOf<Choice?>(null) }
    LaunchedEffect(id) { loaded = withContext(Dispatchers.IO) { LandedChoice.readChoice(FlightStore.dir(context, id)) } }
    val start = loaded ?: return
    LandedByChoiceContent(id, start) { ch ->
        scope.launch(Dispatchers.IO) { runCatching { LandedChoice.write(context, FlightStore.dir(context, id), ch) } }
    }
}

/** The row's layout, apart from loading and writing, so it can be checked without a phone. */
@Composable
fun LandedByChoiceContent(id: String, start: Choice, onWrite: (Choice) -> Unit) {
    var on by remember(id, start) { mutableStateOf(start.byChoice) }
    var reason by remember(id, start) { mutableStateOf(start.reason) }
    var savedReason by remember(id, start) { mutableStateOf(start.reason) }
    fun save(c: Choice) {
        savedReason = c.reason
        onWrite(c)
    }
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Toggle(tr("Landed early by choice"), tr("Kept in your logbook"), on) { v -> on = v; save(Choice(v, reason.trim())) }
            if (on) {
                ChipGrid(LandedChoice.REASONS, 2, { LandedChoice.REASONS[it] == reason }) { i ->
                    reason = LandedChoice.REASONS[i]; save(Choice(true, reason))
                }
                BentoField(tr("Reason"), reason, { reason = it }, tr("Wind picking up at the landing"), onTile = true)
                if (reason.trim() != savedReason) Pill(tr("Save reason"), { save(Choice(true, reason.trim())) }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                else if (reason.isBlank()) Body(tr("A reason helps when you read this later."), c.mu, 13.sp)
            }
        }
    }
}

// ---------- active weeks and season goals ----------

/** What the two hub cards read, from the stores and the engine's last run. */
private class SeasonData(
    val file: SeasonFile, val ground: List<GroundEntry>, val calls: List<GoodCallFact>, val activity: List<ActivityEntry>,
    val limitsChanges: List<Long>, val readinessDays: List<Long>
)

/**
 * G1 review: one reload count for both season cards, so a change on one (the hemisphere, a goal, the pause) loads
 * season.json again on the other and the weeks and goals cards stay in step.
 */
private object SeasonReload {
    val tick = kotlinx.coroutines.flow.MutableStateFlow(0)
    fun bump() { tick.value++ }
}

@Composable
private fun rememberSeasonReload(): Int = SeasonReload.tick.collectAsStateWithLifecycle().value

@Composable
private fun rememberSeasonData(reload: Int): SeasonData? {
    val context = LocalContext.current
    var data by remember { mutableStateOf<SeasonData?>(null) }
    LaunchedEffect(reload) {
        data = withContext(Dispatchers.IO) {
            runCatching {
                SeasonData(
                    SeasonStore.load(context), GroundStore.load(context), CallStore.facts(context), ActivityStore.load(context),
                    LimitsHistoryStore.load(context).filter { it.limits.setByMe.isNotEmpty() }.map { it.t },
                    GroundSince.readinessDays(ReadinessStore.load(context))
                )
            }.getOrNull()
        }
    }
    return data
}

private fun real(t: Trust) = t == Trust.RECORDED || t == Trust.FRESH_IMPORT || t == Trust.HISTORY

/** Progress hub: "Active weeks this season: 9", the pause and the hemisphere choice. */
@Composable
fun ActiveWeeksCard(onScreen: (Screen) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by Settings.state.collectAsStateWithLifecycle()
    if (!prefs.showTrophies) return
    val report by GameSync.report.collectAsStateWithLifecycle()
    val reload = rememberSeasonReload() // G1 review: shared with the other season card
    val data = rememberSeasonData(reload) ?: return
    val zone = remember { ZoneId.systemDefault() }
    val now = System.currentTimeMillis()
    val south = data.file.southern == true
    val season = Season.of(now, south, zone)
    val rows = report?.flights.orEmpty()
    val weeks = remember(data, report, south) {
        Weeks.active(Weeks.items(rows.map { it.facts }, data.ground, data.activity, data.calls, rows.associate { it.facts.id to it.gate }),
            season, zone, now)
    }
    fun change(f: (SeasonFile) -> SeasonFile) { scope.launch { withContext(Dispatchers.IO) { runCatching { SeasonStore.update(context, f) } }; SeasonReload.bump() } } // G1 fix X and Y
    ActiveWeeksContent(season, weeks, data.file, now, zone, ::change, onScreen)
}

/** The card's layout, apart from loading, so it can be checked without a phone. */
@Composable
fun ActiveWeeksContent(
    season: Season, weeks: List<ActiveWeek>, file: SeasonFile, now: Long, zone: ZoneId,
    change: ((SeasonFile) -> SeasonFile) -> Unit, onScreen: (Screen) -> Unit
) {
    val south = file.southern == true
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kicker(tr("Airtime or ground time · season {0}", season.label))
            Text(Weeks.headline(weeks.size), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Weeks.thisWeek(weeks, now, zone)?.let { Body(it, c.tx, 14.sp, FontWeight.SemiBold) }
            Body(Weeks.sub(file.pause, zone), c.mu, 13.sp)
            val pause = file.pause
            if (pause == null) {
                Kicker(tr("Pause for"))
                ChipGrid(PauseReason.entries.map { it.label.replaceFirstChar { ch -> ch.uppercase() } }, 3, { false }) { i ->
                    change { it.copy(pause = Pause(PauseReason.entries[i], System.currentTimeMillis()), pauseMs = System.currentTimeMillis()) }
                }
            } else {
                Pill(tr("Back from {0}", pause.reason.label), { change { it.copy(pause = null, pauseMs = System.currentTimeMillis()) } }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
            }
            Toggle(tr("Southern hemisphere season"), tr("1 July to 30 June"), south) { v -> change { it.copy(southern = v) } }
            Pill(tr("Ground log"), { onScreen(Screen.GroundLog) }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        }
    }
}

/** Progress hub: three season goals from the menu for the stage. */
@Composable
fun SeasonGoalsCard(onScreen: (Screen) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by Settings.state.collectAsStateWithLifecycle()
    if (!prefs.showTrophies) return
    val report by GameSync.report.collectAsStateWithLifecycle()
    val reload = rememberSeasonReload() // G1 review: shared with the other season card
    var choosing by remember { mutableStateOf(false) }
    val data = rememberSeasonData(reload) ?: return
    val zone = remember { ZoneId.systemDefault() }
    val now = System.currentTimeMillis()
    val south = data.file.southern == true
    val season = Season.of(now, south, zone)
    val stage = report?.stage ?: Stage.of(prefs.pilotLevel, 0, 0.0)
    val facts = remember(data, report) {
        // Review fix: only flights whose gate allows green items (not red, pending, held, a sample tour or a drive).
        val fl = report?.flights.orEmpty().filter { real(it.facts.trust) && Engine.allows(it.gate, Grade.GREEN) }.map { it.facts }
        GoalFacts(
            ground = data.ground, calls = data.calls,
            briefings = data.activity.filter { it.kind == ActivityKind.SITE_READ && it.id != null }.map { it.t to it.id!! },
            rated = fl.filter { it.rated && it.trust == Trust.RECORDED }.map { it.takeoffMs }, sivFlights = fl.filter { it.sivCourse }.map { it.takeoffMs },
            limitsChanges = data.limitsChanges, readinessDays = data.readinessDays, zone = zone.id
        )
    }
    val shown = Goals.shown(data.file, facts, now)
    fun change(f: (SeasonFile) -> SeasonFile) { scope.launch { withContext(Dispatchers.IO) { runCatching { SeasonStore.update(context, f) } }; SeasonReload.bump() } } // G1 fix X and Y
    SeasonGoalsContent(shown, season, stage, zone, choosing, { choosing = it }, ::change)
}

/** The card's layout, apart from loading, so it can be checked without a phone. */
@Composable
fun SeasonGoalsContent(
    shown: List<GoalProgress>, season: Season, stage: PilotStage, zone: ZoneId, choosing: Boolean, onChoosing: (Boolean) -> Unit,
    change: ((SeasonFile) -> SeasonFile) -> Unit
) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kicker(tr("Season goals · {0}", season.label))
            if (shown.isEmpty()) Body(tr("Pick up to three things to work on this season, on the ground or in your routine."), c.tx, 14.sp)
            shown.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(p.goal.kind.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                        Kicker(Goals.line(p, zone) + if (p.from != season) tr(" · chosen in {0}", p.from.label) else "")
                    }
                    if (!p.done) { Spacer(Modifier.width(8.dp)); Pill(tr("Remove"), { change { it.copy(removed = it.removed + p.goal.id) } }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp))) }
                }
            }
            if (Goals.canAdd(shown, season)) {
                if (!choosing) Pill(tr("Choose a goal"), { onChoosing(true) }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                else {
                    Kicker(tr("For {0}s", stage.label.lowercase(Locale.UK)))
                    Goals.offer(stage, shown).forEach { k ->
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.bg)
                            .clickable(role = Role.Button) {
                                onChoosing(false)
                                change { it.copy(goals = it.goals + SeasonGoal(UUID.randomUUID().toString(), k, System.currentTimeMillis())) }
                            }.padding(12.dp)) {
                            Text(k.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
                        }
                    }
                    Pill(tr("Cancel"), { onChoosing(false) }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                }
            }
            Body(tr("No end date: a goal not reached carries into the next season with what it has."), c.mu, 12.sp)
        }
    }
}

