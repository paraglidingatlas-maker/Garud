package com.paraglidingatlas.garud.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.R
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Atlas
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.ShareCardFormat
import com.paraglidingatlas.garud.data.SiteStore
import com.paraglidingatlas.garud.game.GameReport
import com.paraglidingatlas.garud.game.GameSync
import com.paraglidingatlas.garud.game.Passport
import com.paraglidingatlas.garud.game.Season
import com.paraglidingatlas.garud.game.SeasonStore
import com.paraglidingatlas.garud.game.Trust
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

// G1, builder C: the Atlas passport, the season story, "On this day", the hub row and the "Where you have flown"
// switch of the ground map. Ground only: every piece checks Show trophies and the in-air guard; nothing here is
// placed on a decision screen. The logic is in game/Passport.kt.

private val DAY = DateTimeFormatter.ofPattern("d MMM yyyy", com.paraglidingatlas.garud.data.Lang.locale)

private fun dayText(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().format(DAY)

/** The guide (loaded off the main thread) and the engine's last report. */
@Composable
private fun rememberAtlasAndReport(): Pair<Atlas?, GameReport?> {
    val context = LocalContext.current
    val atlas by SiteStore.atlas.collectAsStateWithLifecycle()
    val report by GameSync.report.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (SiteStore.atlas.value == null) withContext(Dispatchers.IO) { runCatching { SiteStore.load(context) } } }
    return atlas to report
}

/** True while recording or armed. Read again whenever the report changes (the engine never runs in the air). */
@Composable
private fun rememberInAir(report: GameReport?): Boolean = remember(report) { GameSync.inAir() }

// ---------------------------------------------------------------- the passport

@Composable
fun PassportScreen(onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val (atlas, report) = rememberAtlasAndReport()
    val inAir = rememberInAir(report)
    PassportContent(atlas, report, prefs.showTrophies && !inAir, prefs.demo, onBack, onScreen, onLink = { openLink(context, it) })
}

/** The layout, apart from loading, so it can be checked without a phone. */
@Composable
fun PassportContent(
    atlas: Atlas?, report: GameReport?, show: Boolean, demo: Boolean,
    onBack: () -> Unit, onScreen: (Screen) -> Unit, onLink: (String) -> Unit
) {
    val c = LocalBento.current
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Journeys"), tr("Atlas passport"), onBack)
        if (!show) { Body(tr("Trophies are off. Turn on Show trophies in Settings to see your passport."), c.mu, 14.sp); return@Column }
        if (atlas == null) { BTile(Modifier.fillMaxWidth(), pad = 16.dp) { Body(tr("Loading the site guide…"), c.mu) }; return@Column }
        val stamps = remember(report) { Passport.stamps(report?.state) }
        Body(tr("A stamp for each Atlas site you fly from: a take-off within 5 km of one of its take-offs, or near the ") +
            tr("site's area when it has none yet. Flights from your history count too."), c.mu, 13.sp)
        if (demo) Body(tr("Sample flights never stamp the passport."), c.mu, 13.sp)
        if (report == null) Body(tr("Working out your stamps…"), c.mu, 13.sp)
        val views = Passport.regions(atlas, stamps)
        Passport.withStamps(views).forEach { v -> RegionPassportTile(v, onScreen, onLink) }
        val others = Passport.others(views)
        if (others.isNotEmpty()) { // G1 review: no "0 of 6" count; name and tour link only
            Text(tr("Other Atlas regions"), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                modifier = Modifier.padding(top = 6.dp))
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { others.forEach { OtherRegionRow(it, onLink) } }
            }
        }
        Pill(tr("Map of where you have flown"), { onScreen(Screen.Map) }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        if (atlas.newsletter.startsWith("https://")) {
            Pill(tr("The Atlas newsletter"), { onLink(atlas.newsletter) }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun RegionPassportTile(v: Passport.RegionView, onScreen: (Screen) -> Unit, onLink: (String) -> Unit) {
    val c = LocalBento.current
    val r = v.region
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RegionArt(r.id, r.name, v.stamped.isNotEmpty())
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    if (!r.country.equals(r.name, ignoreCase = true)) Kicker(r.country)
                    Text(r.name, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    // G1 screenshots: the region's name is the heading just above, so the count drops it here.
                    Kicker(if (v.comingSoon) tr("Coming soon") else v.countText.removePrefix(r.name + ": "), if (v.comingSoon) c.mu else c.tx)
                }
            }
            if (v.comingSoon) {
                // Only the enquiry link: the passport points at the next trip without selling it.
                if (r.tour.isNotBlank()) Pill(tr("Ask about the tour"), { onLink(r.tour) }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                return@Column
            }
            v.stamped.forEach { (site, stamp) ->
                StampRow(site.name, stamp, onOpen = { onScreen(Screen.Trophy(stamp.awardKey)) })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(tr("Site briefing"), { onScreen(Screen.Site(site.id)) }, Modifier.weight(1f).border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                }
                site.episodes.forEach { e ->
                    // G1 screenshots: with two episodes, each button names its guest so they are told apart.
                    val label = if (site.episodes.size > 1 && e.guest.isNotBlank()) tr("Listen to the episode with {0}", e.guest)
                        else tr("Listen to the episode about this site")
                    Pill(label, { onLink(e.url) }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                }
            }
            if (r.tour.isNotBlank()) Pill(tr("Fly it with the Atlas"), { onLink(r.tour) }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        }
    }
}

/** A region with no stamp yet: its name, and the tour link when there is one. */
@Composable
private fun OtherRegionRow(v: Passport.RegionView, onLink: (String) -> Unit) {
    val c = LocalBento.current
    val r = v.region
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(r.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (v.comingSoon) Kicker(tr("Coming soon"), c.mu)
        if (r.tour.isNotBlank()) {
            Pill(if (v.comingSoon) tr("Ask about the tour") else tr("Fly it with the Atlas"), { onLink(r.tour) },
                Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        }
    }
}

@Composable
private fun StampRow(name: String, stamp: Passport.Stamp, onOpen: () -> Unit) {
    val c = LocalBento.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.bg).clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Emblem(name.take(1), journeysColor(c), 34.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Kicker(tr("Flown ") + dayText(stamp.flownMs) + if (stamp.history) tr(", from your history") else "")
        }
        Text("›", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = c.mu)
    }
}

/**
 * The picture slot for a destination (decision 11: one Canva illustration per destination later, bundled as an
 * image keyed by the region id). Until then a plain emblem: a ring with the region's initial.
 */
@Composable
private fun RegionArt(@Suppress("UNUSED_PARAMETER") regionId: String, name: String, stamped: Boolean) {
    val c = LocalBento.current
    Emblem(name.take(1), if (stamped) journeysColor(c) else c.mu, 52.dp)
}

/** A plain emblem drawn in Compose: a solid ring and a letter. Never red, no gradient. */
@Composable
private fun Emblem(letter: String, color: Color, dim: Dp) {
    val c = LocalBento.current
    Box(Modifier.size(dim), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = size.minDimension * 0.1f
            drawCircle(color, radius = size.minDimension / 2 - sw / 2, style = Stroke(sw))
        }
        Text(letter.uppercase(Locale.UK), color = c.tx, fontSize = (dim.value * 0.4f).sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    }
}

// ---------------------------------------------------------------- the hub row

/** Progress hub: "Atlas passport: 3 stamps" (with the first region's count) and the season story. */
@Composable
fun PassportHubRow(onScreen: (Screen) -> Unit) {
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val (atlas, report) = rememberAtlasAndReport()
    val inAir = rememberInAir(report)
    if (!prefs.showTrophies || inAir) return
    val c = LocalBento.current
    val stamps = remember(report) { Passport.stamps(report?.state) }
    val count = Passport.stampCount(atlas, stamps)
    val first = remember(atlas, stamps) { atlas?.let { Passport.regions(it, stamps).firstOrNull { r -> r.stamped.isNotEmpty() } } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BTile(Modifier.fillMaxWidth(), onClick = { onScreen(Screen.Passport) }, pad = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Kicker(tr("Journeys"))
                    Text(if (count > 0) Passport.hubText(count) else tr("Atlas passport"), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold,
                        fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Kicker(first?.countText ?: tr("Atlas sites, episodes and tours"), c.mu)
                }
                Text("→", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = c.mu)
            }
        }
        Pill(tr("Season story"), { onScreen(Screen.Season) }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
    }
}

// ---------------------------------------------------------------- on this day

/** Which day the card was shown in this run of the app (it stays for that day until closed). */
private object OnThisDaySession {
    @Volatile var day: String? = null
    @Volatile var closed = false
}

/** SharedPreferences "garud" key: the last day "On this day" was shown ("2026-12-25"). */
const val PREF_ON_THIS_DAY = "g1.onThisDayShown"

/**
 * Home: a real flight exactly 1, 2, 3... years ago today, once that day (shown on the first home visit of the day and
 * until closed in this run of the app). Never in "At launch", never with Show trophies off, never in the air. Opens
 * the debrief.
 */
@Composable
fun OnThisDayCard(moment: Moment, onScreen: (Screen) -> Unit) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val report by GameSync.report.collectAsStateWithLifecycle()
    val inAir = rememberInAir(report)
    val off = moment == Moment.LAUNCH || !prefs.showTrophies || inAir
    var memory by remember { mutableStateOf<Pair<Passport.Memory, String>?>(null) }
    var hidden by remember { mutableStateOf(false) }
    val today = remember { LocalDate.now().toString() }
    LaunchedEffect(off, report) {
        if (off) return@LaunchedEffect
        val store = context.getSharedPreferences("garud", Context.MODE_PRIVATE)
        val session = OnThisDaySession
        if (session.closed && session.day == today) return@LaunchedEffect
        if (session.day != today && store.getString(PREF_ON_THIS_DAY, null) == today) return@LaunchedEffect
        val mock = report?.flights.orEmpty().filter { it.facts.trust == Trust.MOCK }.map { it.facts.id }.toSet()
        val found = withContext(Dispatchers.IO) {
            val entries = runCatching { LogbookIndex.load(context) }.getOrDefault(emptyList()).filter { !it.sample && it.id !in mock }
            Passport.onThisDay(entries.map { it.id to it.startMs }, LocalDate.now(), ZoneId.systemDefault())?.let { m ->
                val e = entries.first { it.id == m.id }
                m to listOf(e.site.ifBlank { tr("A flight") }, Passport.hoursText(e.airtimeS)).joinToString(", ")
            }
        } ?: return@LaunchedEffect
        if (session.day != today) { session.day = today; session.closed = false; store.edit().putString(PREF_ON_THIS_DAY, today).apply() }
        memory = found
    }
    val m = memory
    if (off || hidden || m == null) return
    val close = { OnThisDaySession.closed = true; hidden = true }
    OnThisDayContent(m.first, m.second, onOpen = { close(); onScreen(Screen.Debrief(m.first.id)) }, onClose = { close() })
}

/** The card's layout, apart from loading, so it can be checked without a phone. */
@Composable
fun OnThisDayContent(memory: Passport.Memory, text: String, onOpen: () -> Unit, onClose: () -> Unit) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), onClick = onOpen, pad = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Kicker(tr("On this day"))
                Text(text, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                Kicker(Passport.memoryText(memory) + ", " + dayText(memory.startMs), c.mu)
            }
            RoundButton("✕", tr("Close"), onClose)
        }
    }
}

// ---------------------------------------------------------------- the season story

/** A best moment with its words, ready to show. */
private data class MomentLine(val title: String, val text: String, val flightId: String)

@Composable
fun SeasonStoryScreen(onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    val context = LocalContext.current
    val c = LocalBento.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val (atlas, report) = rememberAtlasAndReport()
    val inAir = rememberInAir(report)
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    // G1 review: the hemisphere the pilot picked on the active weeks card (season.json), read off the main thread.
    var southern by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) {
        southern = withContext(Dispatchers.IO) { runCatching { SeasonStore.load(context).southern == true }.getOrDefault(false) }
    }
    val story = remember(report, southern) {
        val south = southern ?: return@remember null
        report?.let { r ->
            Passport.season(r.flights, Passport.stamps(r.state), r.ground.calls, r.ground.zone, Season.of(LocalDate.now(zone), south), zone)
        }
    }
    val names = atlas?.sites.orEmpty().associate { it.id to it.name }
    SeasonStoryContent(story, names, prefs.showTrophies && !inAir, prefs.demo, LocalDate.now(zone).year, onBack, onScreen, onShare = { st ->
        scope.launch {
            val stampNames = st.stamps.map { names[it.siteId] ?: it.siteId }
            val file = withContext(Dispatchers.IO) {
                val bmp = renderSeasonCard(context, st, stampNames, c)
                File(File(context.cacheDir, "share").apply { mkdirs() }, "garud-season.png").also { f ->
                    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
            shareSeasonImage(context, file)
        }
    })
}

/** The season story's layout, apart from loading and sharing, so it can be checked without a phone. */
@Composable
fun SeasonStoryContent(
    story: Passport.SeasonStory?, names: Map<String, String>, show: Boolean, demo: Boolean, year: Int,
    onBack: () -> Unit, onScreen: (Screen) -> Unit, onShare: (Passport.SeasonStory) -> Unit
) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val moments = remember(story, u) { story?.highlights.orEmpty().map { h -> momentLine(h, u) } }
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Journeys"), tr("Season ") + (story?.season?.label ?: year.toString()), onBack)
        if (!show) { Body(tr("Trophies are off. Turn on Show trophies in Settings to see your season."), c.mu, 14.sp); return@Column }
        if (story == null) { Body(tr("Working out your season…"), c.mu); return@Column }
        if (demo) Body(tr("Sample flights are left out."), c.mu, 13.sp)
        if (story.empty) {
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) { Body(tr("Nothing this season yet. Your flights, stamps and Good Calls show here."), c.tx, 15.sp) }
            return@Column
        }
        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Row {
                Column(Modifier.weight(1f)) { Kicker(tr("Flights"), Color(0xFF9BA3AF)); ValueUnit("${story.flights}", "", 36.sp, Color.White) }
                Column(Modifier.weight(1f)) {
                    // G1 review: no decimal from 100 h, and a smaller size from 1000 h, so it fits a third of 360 dp wide.
                    val air = Passport.airtimeHours(story.airtimeS)
                    Kicker(tr("Airtime"), Color(0xFF9BA3AF)); ValueUnit(air, "h", if (air.length >= 4 && '.' !in air) 30.sp else 36.sp, Color.White)
                }
                Column(Modifier.weight(1f)) { Kicker(tr("Sites"), Color(0xFF9BA3AF)); ValueUnit("${story.sites}", "", 36.sp, c.lime) }
            }
        }
        if (story.stamps.isNotEmpty()) {
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Kicker(tr("Atlas stamps"))
                    story.stamps.forEach { s ->
                        StampRow(names[s.siteId] ?: s.siteId, s, onOpen = { onScreen(Screen.Trophy(s.awardKey)) })
                    }
                }
            }
        }
        if (story.goodCalls > 0) {
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Column { Kicker(tr("Good Calls")); Body(tr("Decided not to fly and logged why: {0}.", story.goodCalls), c.tx, 15.sp) }
            }
        }
        if (moments.isNotEmpty()) {
            Kicker(tr("Best moments"))
            moments.forEach { mo ->
                BTile(Modifier.fillMaxWidth(), onClick = { onScreen(Screen.Debrief(mo.flightId)) }, pad = 16.dp) {
                    Column { Kicker(mo.title); Body(mo.text, c.tx, 15.sp) }
                }
            }
        }
        if (story.improved.isNotEmpty()) {
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Kicker(tr("What changed"))
                    story.improved.forEach { Body(it.text, c.tx, 14.sp) }
                }
            }
        }
        WidePill(tr("Share the season"), { onShare(story) }, strong = true)
        WidePill(tr("Year in the Air"), { onScreen(Screen.Year(0)) }) // Pack C, C3
        Spacer(Modifier.height(12.dp))
    }
}

/** The words for a best moment, from the facts, in the pilot's units (G1 review: no finding words in fixed units). */
private fun momentLine(h: Passport.Highlight, u: Units): MomentLine {
    val date = dayText(h.takeoffMs)
    val text = when (h.kind) {
        Passport.HighlightKind.LONGEST -> tr("{0} in the air on {1}.", Passport.hoursText(h.value.toLong()), date)
        Passport.HighlightKind.DISTANCE -> tr("{0} {1} free distance on {2}.", u.dist(h.value * 1000), u.dist, date)
    }
    return MomentLine(h.kind.title, text, h.flightId)
}

/** The season as an image to share, in the share card's post size and colours. */
private fun renderSeasonCard(context: Context, s: Passport.SeasonStory, stampNames: List<String>, c: BentoColors): Bitmap {
    val f = ShareCardFormat.POST
    val bmp = Bitmap.createBitmap(f.width, f.height, Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(bmp)
    fun face(id: Int, fallback: Int) = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.create(Typeface.SANS_SERIF, fallback)
    val heavy = face(R.font.inter_tight_extrabold, Typeface.BOLD)
    val semi = face(R.font.inter_tight_semibold, Typeface.NORMAL)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val m = 64f
    cv.drawColor(c.bg.toArgb())
    p.color = c.orange.toArgb(); cv.drawRoundRect(RectF(m, m, m + 72f, m + 72f), 18f, 18f, p)
    p.typeface = heavy; p.textSize = 44f; p.color = c.tx.toArgb(); cv.drawText(tr("Garud"), m + 96f, m + 52f, p)
    p.typeface = heavy; p.textSize = 96f; cv.drawText(tr("Season {0}", s.season.label), m, m + 220f, p)
    // Three numbers on the dark tile.
    val top = m + 280f
    p.color = c.hero.toArgb(); cv.drawRoundRect(RectF(m, top, f.width - m, top + 300f), 40f, 40f, p)
    val cols = listOf(tr("Flights") to "${s.flights}", tr("Airtime") to Passport.hoursText(s.airtimeS), tr("Sites") to "${s.sites}")
    val w = (f.width - 2 * m) / 3
    cols.forEachIndexed { i, (k, v) ->
        val x = m + 40f + i * w
        p.typeface = semi; p.textSize = 34f; p.color = Color(0xFF9BA3AF).toArgb(); cv.drawText(k, x, top + 90f, p)
        p.typeface = heavy; p.textSize = if (v.length > 6) 56f else 96f; p.color = (if (i == 2) c.lime else Color.White).toArgb()
        cv.drawText(v, x, top + 220f, p)
    }
    // Stamps and Good Calls.
    var y = top + 400f
    p.color = c.tx.toArgb()
    if (stampNames.isNotEmpty()) {
        p.typeface = semi; p.textSize = 36f; p.color = c.mu.toArgb(); cv.drawText(tr("Atlas stamps"), m, y, p); y += 70f
        p.typeface = heavy; p.textSize = 52f; p.color = c.tx.toArgb()
        stampNames.take(5).forEach { n ->
            p.style = Paint.Style.STROKE; p.strokeWidth = 8f; p.color = journeysColor(c).toArgb(); cv.drawCircle(m + 24f, y - 18f, 22f, p)
            p.style = Paint.Style.FILL; p.color = c.tx.toArgb(); cv.drawText(n, m + 70f, y, p); y += 76f
        }
        if (stampNames.size > 5) { p.typeface = semi; p.textSize = 36f; cv.drawText(tr("and {0} more", stampNames.size - 5), m + 70f, y, p); y += 60f }
    }
    if (s.goodCalls > 0 && y < f.height - 160f) {
        y += 20f; p.typeface = semi; p.textSize = 40f; p.color = c.tx.toArgb()
        cv.drawText(tr("Good Calls: {0}", s.goodCalls), m, y, p)
    }
    p.typeface = semi; p.textSize = 30f; p.color = c.mu.toArgb()
    cv.drawText(tr("Recorded with Garud"), m, f.height - m, p)
    return bmp
}

private fun shareSeasonImage(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, tr("My season")).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(tr("My season"), uri)
    runCatching { context.startActivity(Intent.createChooser(send, tr("Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

// ---------------------------------------------------------------- where you have flown (ground map)

/**
 * The "Where you have flown" layer for the ground map ([Screen.Map] only; the in-flight map never asks for it):
 * the first fix of every real flight and, with Show trophies on, the stamped Atlas sites. Null when [on] is false
 * or in the air.
 */
@Composable
fun rememberWhereFlown(on: Boolean): FlownMarks? {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val (atlas, report) = rememberAtlasAndReport()
    val inAir = rememberInAir(report)
    var takeoffs by remember { mutableStateOf<List<DoubleArray>?>(null) }
    LaunchedEffect(on, report) {
        if (!on || inAir) return@LaunchedEffect
        val rows = report?.flights.orEmpty()
        val mock = rows.filter { it.facts.trust == Trust.MOCK }.map { it.facts.id }.toSet()
        val judged = rows.map { it.facts.id }.toSet()
        takeoffs = withContext(Dispatchers.IO) {
            val entries = runCatching { LogbookIndex.load(context) }.getOrDefault(emptyList())
            // G1 fix X: before the engine has seen a flight, its own meta says whether it had mock locations.
            val mockMeta = entries.filter { !it.sample && it.id !in judged && mockFixesIn(FlightStore.dir(context, it.id)) }.map { it.id }
            Passport.takeoffs(entries, mock + mockMeta)
        }
    }
    if (!on || inAir) return null
    val t = takeoffs ?: return null
    val stamps = if (prefs.showTrophies) Passport.stampPoints(atlas, Passport.stamps(report?.state)) else emptyList()
    return remember(t, stamps) { FlownMarks(t, stamps) }
}

/** G1 fix X: the flight's meta says it had mock locations (an unreadable meta reads as none). Reads a file. */
private fun mockFixesIn(dir: File): Boolean = runCatching {
    val f = File(dir, com.paraglidingatlas.garud.data.FlightFiles.META)
    f.exists() && com.paraglidingatlas.garud.data.FlightFiles.metaFrom(org.json.JSONObject(f.readText())).mockFixes > 0
}.getOrDefault(false)

/** The ground map's switch for the layer, off by default. Hidden in the air. */
@Composable
fun WhereFlownSwitch(on: Boolean, onSet: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val report by GameSync.report.collectAsStateWithLifecycle()
    val inAir = rememberInAir(report)
    if (inAir) return
    BTile(modifier.widthIn(max = 260.dp), pad = 12.dp) {
        Toggle(tr("Where you have flown"), if (on) tr("Your take-offs and stamps") else tr("Off"), on, onSet)
    }
}
