package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.DayPlan
import com.paraglidingatlas.garud.data.FlyKind
import com.paraglidingatlas.garud.data.FlyPlace
import com.paraglidingatlas.garud.data.FlyRow
import com.paraglidingatlas.garud.data.Flyable
import com.paraglidingatlas.garud.data.FlyableStore
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.ReadinessNote
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.SiteGeo
import com.paraglidingatlas.garud.data.SiteStore
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.Weather
import com.paraglidingatlas.garud.data.WeatherForecast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.paraglidingatlas.garud.l10n.tr

/** What the list is built from, read off the main thread. */
private data class FlyInputs(val places: List<FlyPlace>, val here: Pair<Double, Double>?)

/**
 * Wave 7, 7.7: flyable for you. The pilot's places (Atlas sites, saved take-offs, take-offs from the logbook), each with
 * the best window and verdict for today, tomorrow and the day after against their limits, today's readiness, and their
 * record there. Sorted by verdict, then distance. One forecast download for all of them, cached; sample in demo mode.
 */
@Composable
fun FlyableScreen(onBack: () -> Unit, onSite: (String) -> Unit, onLimits: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val saved by Places.all.collectAsStateWithLifecycle()
    val demo = prefs.demo
    LaunchedEffect(Unit) { com.paraglidingatlas.garud.game.ActivityStore.log(context, com.paraglidingatlas.garud.game.ActivityKind.FLYABLE_OPENED, sample = demo) } // G0, E3
    var inputs by remember { mutableStateOf<FlyInputs?>(null) }
    LaunchedEffect(saved, prefs.osmSites) {
        inputs = withContext(Dispatchers.IO) {
            val sites = runCatching { SiteStore.load(context)?.sites }.getOrNull().orEmpty()
            val entries = runCatching { LogbookIndex.load(context) }.getOrDefault(emptyList())
            val here = Here.lastKnown(context)?.let { it.latitude to it.longitude }
            // Step 12: OpenStreetMap's take-offs round the pilot, read from the saved area (downloaded when missing or a month old).
            val osm = if (!prefs.osmSites || here == null) emptyList() else runCatching {
                if (com.paraglidingatlas.garud.data.OsmSiteStore.needsRefresh(context, here.first, here.second) && !demo)
                    runCatching { com.paraglidingatlas.garud.data.OsmSiteStore.download(context, here.first, here.second) }
                com.paraglidingatlas.garud.data.OsmSiteStore.loadNear(context, here.first, here.second)?.items
            }.getOrNull().orEmpty()
            FlyInputs(Flyable.withOsm(Flyable.places(sites, saved, entries), osm, here), here)
        }
    }
    val state by FlyableStore.state.collectAsStateWithLifecycle()
    LaunchedEffect(inputs, demo) { inputs?.let { if (!demo) FlyableStore.refresh(context, it.places) } }
    val readiness = rememberReadinessNote()
    val now = System.currentTimeMillis()
    val limits = PersonalLimits.of(prefs)
    val rows = remember(inputs, state.saved, demo, limits, readiness) {
        inputs?.let { inp ->
            Flyable.rank(inp.places.mapIndexed { i, p ->
                val f: WeatherForecast? = if (demo) sampleForecast(now, i) else state.saved?.forecasts?.get(p.key)
                val ground = if (demo) 0.0 else p.elevM.takeIf { !it.isNaN() } ?: f?.elevationM ?: 0.0
                val days = f?.let { GoNoGo.days(it, ground, limits, now, readiness, count = 3) }.orEmpty()
                FlyRow(p, inp.here?.let { h -> Stats.haversine(h.first, h.second, p.lat, p.lon) }, days,
                    if (demo) null else Flyable.windNote(p, f, days)) // Step 12
            })
        }
    }
    // Step 12: "tell me when it turns good". Marking a place asks for the notification permission when it is missing.
    var watchNote by remember { mutableStateOf<String?>(null) }
    val askNotify = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) watchNote = tr("Notifications are off for Garud, so it cannot tell you. Allow them in the phone's settings.")
    }
    fun watch(p: FlyPlace) {
        val next = com.paraglidingatlas.garud.data.SiteWatch.toggle(prefs.watchedSites,
            com.paraglidingatlas.garud.data.WatchedSite(p.name, p.lat, p.lon, p.elevM, p.facing))
        if (next == null) { watchNote = tr("You can watch {0} places. Take one out first.", com.paraglidingatlas.garud.data.SiteWatch.MAX_SITES); return }
        val adding = next.length > prefs.watchedSites.length
        Settings.update(context) { it.copy(watchedSites = next) }
        com.paraglidingatlas.garud.record.SiteWatchJob.sync(context, lookNow = adding)
        watchNote = if (adding) tr("Garud looks at the forecast for {0} a few times a day and tells you once when it has a good window today or tomorrow.", p.name) else null
        if (adding && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            try { askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS) } catch (_: Exception) {}
    }
    FlyableContent(
        watched = prefs.watchedSites, watchNote = watchNote, onWatch = ::watch,
        rows = rows, readiness = readiness, demo = demo, nowMs = now,
        fetchedMs = if (demo) null else state.saved?.fetchedMs, loading = state.loading && !demo, problem = if (demo) null else state.problem,
        limitsLine = PersonalLimits.summary(limits),
        onBack = onBack, onSite = onSite, onLimits = onLimits,
        onRefresh = { inputs?.let { inp -> if (!demo) scope.launch { FlyableStore.refresh(context, inp.places, force = true) } } }
    )
}

/** The list's layout, apart from loading, so it can be checked without a phone. */
@Composable
fun FlyableContent(
    rows: List<FlyRow>?,
    readiness: ReadinessNote?,
    demo: Boolean,
    nowMs: Long,
    fetchedMs: Long?,
    loading: Boolean,
    problem: String?,
    limitsLine: String,
    onBack: () -> Unit = {},
    onSite: (String) -> Unit = {},
    onLimits: () -> Unit = {},
    onRefresh: () -> Unit = {},
    /** Step 12: the watched places ([com.paraglidingatlas.garud.data.SiteWatch.encode]), a line about watching, and the toggle. */
    watched: String = "",
    watchNote: String? = null,
    onWatch: ((FlyPlace) -> Unit)? = null
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Beta · a guide, you decide"), tr("Flyable for you"), onBack) {
            if (!demo) RoundButton("↻", tr("Refresh"), onRefresh)
        }
        if (demo) Body(tr("Demo mode: the forecasts are samples."), c.sky, 13.sp, FontWeight.SemiBold)
        Kicker(
            when {
                demo -> tr("Sample forecasts")
                fetchedMs != null -> tr("Open-Meteo forecast, {0}", Weather.ageText(fetchedMs, nowMs)) + if (loading) tr(" · updating…") else ""
                loading -> tr("Loading the forecasts…")
                else -> tr("No forecast yet")
            } + (problem?.let { " · $it" } ?: ""),
            if (fetchedMs != null && Weather.isStale(fetchedMs, nowMs)) c.warn else c.mu
        )
        Body(readiness?.line ?: tr("No readiness check today: today is judged on the weather and your limits only."),
            if (readiness?.low == true) c.warn else c.mu, 13.sp, FontWeight.SemiBold)

        when {
            rows == null -> Body(tr("Reading your places…"), c.mu, 14.sp)
            rows.isEmpty() -> BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Body(tr("No places yet. Fly once, save a take-off, or open the site guide."), c.tx, 15.sp)
            }
            else -> {
                watchNote?.let { Body(it, c.sky, 13.sp, FontWeight.SemiBold) }
                val keys = remember(watched) { com.paraglidingatlas.garud.data.SiteWatch.decode(watched).map { it.key }.toSet() }
                rows.forEach { r -> PlaceRow(r, nowMs, onSite, r.place.key in keys, if (demo) null else onWatch) }
            }
        }
        Pill(tr("Your limits"), onLimits, Modifier.fillMaxWidth(), strong = true)
        Body(tr("Beta. Best window and verdict per day from your limits ({0}); readiness counts for today only. ", limitsLine) +
            tr("A forecast is a model: a guide, you decide."), c.mu, 12.sp)
        if (rows?.any { it.place.kind == FlyKind.OSM } == true)
            Body(tr("OpenStreetMap sites are take-offs other people have mapped: no rules, hazards or landing advice come with them. Ask locally before you fly a site you do not know.") + " " + com.paraglidingatlas.garud.data.OsmSites.CREDIT + ".", c.mu, 12.sp)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PlaceRow(r: FlyRow, nowMs: Long, onSite: (String) -> Unit, watched: Boolean = false, onWatch: ((FlyPlace) -> Unit)? = null) {
    val c = LocalBento.current
    val p = r.place
    BTile(Modifier.fillMaxWidth(), onClick = p.siteId?.let { id -> { onSite(id) } }) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(verdictColour(r.leadVerdict)))
                Spacer(Modifier.width(10.dp))
                Text(p.name, color = c.tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                r.distanceM?.let { Kicker(SiteGeo.distanceText(it)) }
                if (p.siteId != null) Text(" ›", color = c.mu, fontSize = 18.sp)
            }
            Kicker(p.kind.label + (p.note?.let { " · $it" } ?: "") + " · " + Flyable.recordLine(p.record, nowMs), if (p.kind == FlyKind.LOGBOOK || p.record != null) c.tx else c.mu)
            r.windNote?.let { Kicker(it, c.warn) } // Step 12
            if (r.days.isEmpty()) Kicker(tr("No forecast for this place yet"))
            else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                r.days.forEachIndexed { i, d -> DayChip(i, d, Modifier.weight(1f)) }
            }
            // Step 12: tell me when it turns good.
            if (onWatch != null) Text(
                if (watched) tr("✓ Telling you when it turns good · stop") else tr("Tell me when it turns good"),
                color = if (watched) c.ok else c.orange, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onWatch(p) }.padding(vertical = 6.dp, horizontal = 2.dp))
        }
    }
}

@Composable
private fun DayChip(i: Int, d: DayPlan?, modifier: Modifier) {
    val c = LocalBento.current
    val v = d?.verdict
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(c.bg).border(1.dp, verdictColour(v).copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Kicker(dayName(i))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(verdictColour(v)))
            Spacer(Modifier.width(6.dp))
            Text(
                when { d == null || v == null -> "—"; else -> d.best?.let { Flyable.windowShort(it) } ?: v.short },
                color = c.tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1
            )
        }
    }
}
