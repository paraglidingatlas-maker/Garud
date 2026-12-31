package com.paraglidingatlas.garud.ui

import android.content.Context
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.SiteStore
import com.paraglidingatlas.garud.game.Cabinet
import com.paraglidingatlas.garud.game.CabinetItem
import com.paraglidingatlas.garud.game.CabinetNames
import com.paraglidingatlas.garud.game.DebriefGame
import com.paraglidingatlas.garud.game.GameReport
import com.paraglidingatlas.garud.game.GameState
import com.paraglidingatlas.garud.game.GameSync
import com.paraglidingatlas.garud.game.Shelf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

// G1.1, builder A: the game's pieces on other screens (home, debrief) and the parts the cabinet and the trophy screen
// share: the emblem, the shelf colours and the cabinet's data. Ground only: every piece checks Show trophies and the
// in-air guard, and draws nothing when either says no.

/**
 * One colour per shelf from the Bento palette: never red, no gradients. Green ([BentoColors.ok]) stays for "New" and
 * amber ([BentoColors.warn]) for the go or no-go. G1 review: Craft sky, Judgement the plain text colour, Journeys lime
 * (on the light theme a deeper lime, [JOURNEYS_ON_LIGHT], so it reads on white).
 */
fun shelfColor(shelf: Shelf, c: BentoColors): Color = when (shelf) {
    Shelf.CRAFT -> c.sky
    Shelf.JUDGEMENT -> c.tx
    Shelf.JOURNEYS -> journeysColor(c)
}

/** Lime from the palette in the dark theme; on a light background the deeper lime. Also the map's stamp rings. */
val JOURNEYS_ON_LIGHT = Color(0xFF5E7A00)

fun journeysColor(c: BentoColors): Color = if (c.bg.luminance() < 0.5f) c.lime else JOURNEYS_ON_LIGHT

/** The emblem's glyph per shelf: polylines in a box from -1 to 1 (y down). Craft a glider, Judgement a tick, Journeys a peak. */
object EmblemShape {
    fun lines(shelf: Shelf): List<List<Pair<Float, Float>>> = when (shelf) {
        Shelf.CRAFT -> listOf(
            listOf(-0.62f to 0.02f, -0.36f to -0.24f, 0f to -0.32f, 0.36f to -0.24f, 0.62f to 0.02f),
            listOf(-0.36f to -0.24f, 0f to 0.42f, 0.36f to -0.24f)
        )
        Shelf.JUDGEMENT -> listOf(listOf(-0.44f to 0.02f, -0.12f to 0.34f, 0.48f to -0.34f))
        Shelf.JOURNEYS -> listOf(listOf(-0.6f to 0.36f, -0.16f to -0.34f, 0.1f to 0.04f, 0.3f to -0.18f, 0.62f to 0.36f, -0.6f to 0.36f))
    }
}

/**
 * A plain emblem: a ring in the shelf's colour and its glyph. [fraction] (a "next one"): the ring is a track with the
 * part done drawn in the shelf colour, and the glyph is muted.
 */
@Composable
fun Emblem(shelf: Shelf, size: Dp, fraction: Float? = null) {
    val c = LocalBento.current
    val col = shelfColor(shelf, c)
    Canvas(Modifier.size(size)) {
        val sw = (this.size.minDimension * 0.09f).coerceAtLeast(2f)
        inset(sw / 2) {
            if (fraction == null) drawArc(col, 0f, 360f, false, style = Stroke(sw))
            else {
                drawArc(c.ln, 0f, 360f, false, style = Stroke(sw))
                if (fraction > 0f) drawArc(col, -90f, 360f * fraction, false, style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        val half = this.size.minDimension / 2
        val centre = Offset(this.size.width / 2, this.size.height / 2)
        for (line in EmblemShape.lines(shelf)) {
            val p = Path()
            line.forEachIndexed { i, (x, y) ->
                val o = Offset(centre.x + x * half, centre.y + y * half)
                if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y)
            }
            drawPath(p, if (fraction == null) col else c.mu, style = Stroke(sw * 0.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** "25 December 2026". */
fun trophyDate(ms: Long): String = SimpleDateFormat("d MMMM yyyy", com.paraglidingatlas.garud.data.Lang.locale).format(Date(ms))

/** What every game piece reads: Show trophies, demo mode, the last run, the names, the cabinet's items. */
data class CabinetView(
    val show: Boolean,
    val demo: Boolean,
    val report: GameReport?,
    val names: CabinetNames,
    val items: List<CabinetItem>
)

@Composable
fun rememberCabinetView(): CabinetView {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val report by GameSync.report.collectAsStateWithLifecycle()
    val atlas by SiteStore.atlas.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (SiteStore.atlas.value == null) withContext(Dispatchers.IO) { runCatching { SiteStore.load(context) } } }
    val names = remember(atlas, prefs.licenceFederation) { Cabinet.names(atlas, prefs.licenceFederation) }
    val items = remember(report, names) { report?.let { Cabinet.items(it.state, it.rules, names, Long.MAX_VALUE) }.orEmpty() }
    return CabinetView(prefs.showTrophies, prefs.demo, report, names, items)
}

/** The app's preferences file, and the game's keys in it. */
object TrophyPrefs {
    /** When the pilot last opened the cabinet (for the green "New" marks). */
    const val SEEN = "game_seen_ms"
    /** The history summary on home was closed at this many history flights and awards. */
    const val HISTORY_SEEN = "game_history_seen"
    /** The Progress tile was added to the saved home layouts (once, when the first trophy arrived). */
    const val TILE_ADDED = "game_tile_added"

    fun prefs(context: Context) = context.getSharedPreferences("garud", Context.MODE_PRIVATE)
}

/** Home's layouts and the Progress tile. Pure, apart from [stamp], which home reads so a changed layout shows at once. */
object TrophyHome {
    /** Bumped after the tile was added to the saved layouts; home re-reads its layout when it changes. */
    val stamp = mutableIntStateOf(0)

    /** The moments whose saved layout gets the tile: never "At launch". */
    val MOMENTS = listOf(Moment.MORNING, Moment.LANDED)

    /**
     * What to write when the first trophy arrives: each saved layout of [MOMENTS] without the tile, with the tile added
     * at the end at size S. Nothing once [done], nothing for a moment with no saved layout (its default is used).
     */
    fun appendOnce(done: Boolean, saved: Map<Moment, String?>): Map<Moment, String> {
        if (done) return emptyMap()
        val out = LinkedHashMap<Moment, String>()
        for (m in MOMENTS) {
            val l = BentoLayouts.decode(saved[m]) ?: continue
            if (l.any { it.first == TileId.TROPHIES }) continue
            out[m] = BentoLayouts.encode(l + (TileId.TROPHIES to Sz.S))
        }
        return out
    }

    fun key(m: Moment) = "bento_${m.name}"
}

/** Home: the way in to the Progress hub (replaces the three pills of ui/ProgressPills.kt). */
@Composable
fun ProgressEntry(onOpen: () -> Unit) {
    Pill(tr("Progress"), onOpen, Modifier.fillMaxWidth().border(1.dp, LocalBento.current.ln, RoundedCornerShape(18.dp)))
}

/**
 * Home: true once the pilot has a trophy and "Show trophies" is on (the Progress tile is hidden until then). The
 * first time it is true, the tile is added to the saved Morning and Just landed layouts, once.
 */
@Composable
fun rememberHasTrophies(): Boolean {
    val context = LocalContext.current
    val v = rememberCabinetView()
    val has = v.show && v.items.isNotEmpty() && !GameSync.inAir()
    LaunchedEffect(has) {
        if (!has) return@LaunchedEffect
        val wrote = withContext(Dispatchers.IO) {
            val p = TrophyPrefs.prefs(context)
            if (p.getBoolean(TrophyPrefs.TILE_ADDED, false)) return@withContext false
            val writes = TrophyHome.appendOnce(false, TrophyHome.MOMENTS.associateWith { p.getString(TrophyHome.key(it), null) })
            p.edit().apply {
                writes.forEach { (m, l) -> putString(TrophyHome.key(m), l) }
                putBoolean(TrophyPrefs.TILE_ADDED, true)
            }.apply()
            writes.isNotEmpty()
        }
        if (wrote) TrophyHome.stamp.intValue++
    }
    return has
}

/** Home: the Progress tile's content (count and the newest trophy). [wide]: the medium size. */
@Composable
fun TrophiesTileContent(wide: Boolean) {
    val c = LocalBento.current
    val v = rememberCabinetView()
    val items = if (v.show && !GameSync.inAir()) v.items else emptyList()
    val newest = Cabinet.newest(items)
    Column(Modifier.fillMaxSize()) {
        Kicker(if (items.isEmpty()) tr("Progress") else trn(items.size, "Progress · {0} trophy", "Progress · {0} trophies", items.size))
        Spacer(Modifier.height(6.dp))
        if (newest == null) {
            Body(tr("Your cabinet"), c.tx, 15.sp, FontWeight.SemiBold)
            return@Column
        }
        if (wide) {
            Emblem(newest.rule.shelf, 44.dp)
            Spacer(Modifier.weight(1f))
            Kicker(tr("Newest"))
        }
        Text(newest.title, color = c.tx, fontSize = if (wide) 17.sp else 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = if (wide) 20.sp else 18.sp)
    }
}

/** Home: "Found in your history: ..." once after an import. Never in "At launch". */
@Composable
fun HistorySummaryCard(moment: Moment, onScreen: (Screen) -> Unit) {
    if (moment == Moment.LAUNCH) return
    val context = LocalContext.current
    val c = LocalBento.current
    val v = rememberCabinetView()
    val r = v.report
    var seen by remember { mutableLongStateOf(TrophyPrefs.prefs(context).getLong(TrophyPrefs.HISTORY_SEEN, 0L)) }
    if (!v.show || r == null || GameSync.inAir()) return
    val sig = historySignature(r)
    if (sig <= seen) return
    val line = remember(r, v.names) { Cabinet.historySummary(r.flights, r.state, r.rules, v.names) } ?: return
    fun done() {
        TrophyPrefs.prefs(context).edit().putLong(TrophyPrefs.HISTORY_SEEN, sig).apply()
        seen = sig
    }
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kicker(tr("From your history"))
            Body(line, c.tx, 15.sp, FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(tr("Open Progress"), { done(); onScreen(Screen.Progress) }, Modifier.weight(1f), strong = true)
                Pill(tr("Close"), { done() }, Modifier.weight(1f).border(1.dp, c.ln, RoundedCornerShape(18.dp)))
            }
        }
    }
}

/** History flights plus history awards: it grows with each import, so the card comes back once per import. */
fun historySignature(r: GameReport): Long =
    Cabinet.historyFlights(r.flights).size.toLong() + r.state.awards.count { it.history }

/**
 * Debrief: what this flight earned, or the neutral line for a red, pending or held flight. Shown only when [settled]
 * ("How did it feel?" saved or skipped) and on the newest flight ([latest]). The debrief is a ground screen.
 */
@Composable
fun GameDebriefTile(flight: Flight, latest: Boolean, settled: Boolean, onScreen: (Screen) -> Unit) {
    if (!settled || !latest) return
    val context = LocalContext.current
    val c = LocalBento.current
    val u = LocalUnits.current
    val v = rememberCabinetView()
    if (!v.show || GameSync.inAir()) return
    val id = flight.summary.id
    val seen = remember { TrophyPrefs.prefs(context).getLong(TrophyPrefs.SEEN, 0L) }
    val r = v.report
    val d = remember(r, v.names, id, u) {
        Cabinet.debrief(id, DemoFlights.isDemo(id), r?.flights?.firstOrNull { it.facts.id == id }, r?.state ?: GameState(),
            r?.rules, v.names, seen, u.speedUnit, u.altUnit)
    }
    when (d) {
        DebriefGame.None -> {}
        is DebriefGame.Line -> BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Kicker(tr("Trophies"))
                Body(keepUnits(d.text), c.mu, 14.sp)
            }
        }
        is DebriefGame.Earned -> BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Kicker(tr("Earned on this flight"))
                d.items.forEach { item -> TrophyRow(item, null) { onScreen(Screen.Trophy(item.award.key)) } }
            }
        }
    }
}

/** One earned item as a row: emblem, title, date (and "from your history"), green "New". */
@Composable
fun TrophyRow(item: CabinetItem, sub: String?, onClick: () -> Unit) {
    val c = LocalBento.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Emblem(item.rule.shelf, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            // G1 screenshots: a region and its one site can share a name (Bir Billing); "Region" tells the two apart.
            val region = if (item.rule.id == com.paraglidingatlas.garud.game.Passport.REGION_RULE) tr("Region · ") else ""
            Text(sub ?: (region + trophyDate(item.award.evidenceMs) + if (item.history) tr(" · from your history") else ""),
                color = c.mu, fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFamily = InterTight, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
        if (item.isNew) {
            Spacer(Modifier.width(8.dp))
            NewMark()
        }
    }
}

/** The green "New" mark. */
@Composable
fun NewMark() {
    val c = LocalBento.current
    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(c.ok.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(tr("New"), color = c.ok, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
    }
}
