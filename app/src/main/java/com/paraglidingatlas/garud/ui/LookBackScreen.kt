package com.paraglidingatlas.garud.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.R
import com.paraglidingatlas.garud.data.Best
import com.paraglidingatlas.garud.data.BestKind
import com.paraglidingatlas.garud.data.Bests
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Lang
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.ShareCardFormat
import com.paraglidingatlas.garud.data.SiteBook
import com.paraglidingatlas.garud.data.SiteCard
import com.paraglidingatlas.garud.data.XcStore
import com.paraglidingatlas.garud.data.YearInAir
import com.paraglidingatlas.garud.data.YearsInAir
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Pack C of the study of the top apps (chat 34): the pilot's own bests (C2), the sites flown as a collection (C5)
 * and the Year in the Air (C3). All of it is free, private and about the pilot alone: nothing is compared with
 * anyone else. The sums are in data/LookBack.kt.
 */

/** The logbook as these screens use it. With no real flight yet the sample flights stand in, and the screen says so. */
class LookBackBook(val entries: List<LogbookEntry>, val sample: Boolean)

object LookBackLoad {
    /** Reads the logbook. Files: call on IO. */
    fun book(context: Context): LookBackBook {
        val all = runCatching { LogbookIndex.load(context) }.getOrDefault(emptyList())
        return book(all)
    }

    fun book(all: List<LogbookEntry>): LookBackBook {
        val real = all.filter { !it.sample }
        return if (real.isNotEmpty() || all.isEmpty()) LookBackBook(real, false) else LookBackBook(all.map { it.copy(sample = false) }, true)
    }

    /** A flight's free distance in km, from its kept score or worked out now (slow, and kept for next time). */
    fun freeKm(context: Context): (LogbookEntry) -> Double? {
        val summaries by lazy { FlightStore.list(context).associateBy { it.id } }
        val seen = HashMap<String, Double?>()
        return { e ->
            seen.getOrPut(e.id) {
                runCatching { XcStore.cached(context, e.id) ?: summaries[e.id]?.let { XcStore.get(context, it) } }.getOrNull()?.free?.km
            }
        }
    }

    private const val PREFS = "garud"
    fun aim(context: Context, year: Int): String = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("year_aim_$year", "").orEmpty()
    fun setAim(context: Context, year: Int, aim: String) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("year_aim_$year", YearsInAir.tidyAim(aim)).apply()
}

private fun day(ms: Long, withYear: Boolean = true): String =
    SimpleDateFormat(if (withYear) tr("d MMM yyyy") else "d MMM", Lang.locale).format(Date(ms))

private fun hm(s: Long): String { val h = s / 3600; val m = (s % 3600) / 60; return if (h == 0L) tr("{0} min", m) else tr("{0} h {1} min", h, m) }

/** The figure of a best and its unit, in the pilot's units. */
fun bestValue(b: Best, u: Units): Pair<String, String> = when (b.kind) {
    BestKind.LONGEST -> String.format(Locale.US, "%d:%02d", b.value.toLong() / 3600, (b.value.toLong() % 3600) / 60) to "h:mm"
    BestKind.FURTHEST -> u.dist(b.value * 1000) to u.dist
    BestKind.HIGHEST -> u.alt(b.value) to u.alt
}

// ---------------------------------------------------------------- bests and sites

/** What the bests screen shows, worked out on IO: the bests of all time and of every year, and the sites. */
class BestsView(val book: LookBackBook, val years: List<Int>, val bests: Map<Int?, List<Best>>, val sites: List<SiteCard>)

@Composable
fun BestsScreen(onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    val context = LocalContext.current
    val changes by FlightStore.changes.collectAsStateWithLifecycle()
    val view by produceState<BestsView?>(null, changes) {
        value = withContext(Dispatchers.IO) {
            val book = LookBackLoad.book(context)
            val free = LookBackLoad.freeKm(context)
            val years = YearsInAir.years(book.entries)
            BestsView(book, years, (listOf<Int?>(null) + years).associateWith { Bests.of(book.entries, it, freeKm = free) }, SiteBook.of(book.entries))
        }
    }
    BestsContent(view, onBack, onScreen)
}

/** The layout, apart from loading, so it can be checked without a phone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BestsContent(view: BestsView?, onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    val c = LocalBento.current
    val u = LocalUnits.current
    var year by rememberSaveable { mutableStateOf<Int?>(null) }
    var allSites by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Progress"), tr("Bests and sites"), onBack)
        Spacer(Modifier.height(2.dp))
        if (view == null) { Body(tr("Looking through your flights…"), c.mu); return@Column }
        if (view.book.entries.isEmpty()) {
            BTile(Modifier.fillMaxWidth()) { Body(tr("No flights yet. Your longest, furthest and highest flights show here, and every site you fly."), c.tx) }
            return@Column
        }
        if (view.book.sample) Body(tr("No real flights yet, so these are the sample flights. Real flights replace them here as soon as you have one."), c.mu, 13.sp)
        if (view.years.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf<Int?>(null) + view.years).forEach { y -> LookChip(y?.toString() ?: tr("All time"), y == year) { year = y } }
        }
        val bests = view.bests[year].orEmpty()
        bests.forEach { b ->
            val (value, unit) = bestValue(b, u)
            BTile(Modifier.fillMaxWidth(), onClick = { onScreen(Screen.Debrief(b.flightId)) }, pad = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Kicker(b.kind.title)
                        ValueUnit(value, unit, 40.sp, when (b.kind) { BestKind.LONGEST -> c.tx; BestKind.FURTHEST -> c.orange; BestKind.HIGHEST -> c.sky })
                        Body(listOf(b.site, day(b.startMs)).filter { it.isNotBlank() }.joinToString(" · "), c.mu, 13.sp)
                    }
                    Text("›", color = c.mu, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Body(tr("Your own bests only: nothing here is compared with other pilots. Furthest is free distance. A best is never a reason to fly a day you would otherwise leave."), c.mu, 13.sp)
        WidePill(tr("Year in the Air"), { onScreen(Screen.Year(year ?: view.years.firstOrNull() ?: 0)) }, strong = true)

        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Sites you have flown"), color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
            Kicker("${view.sites.size}")
        }
        val shown = if (allSites) view.sites else view.sites.take(12)
        shown.forEach { s ->
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(s.name, color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Body(tr("First flown {0}", day(s.firstMs)) + " · " + trn(s.flights, "{0} flight", "{0} flights", s.flights) + " · " + hm(s.airtimeS), c.mu, 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        s.badges.forEach { b ->
                            Text(b.label, color = c.softTx, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                                modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(c.soft).padding(horizontal = 9.dp, vertical = 4.dp))
                        }
                    }
                }
            }
        }
        if (view.sites.size > 12) WidePill(if (allSites) tr("Show fewer") else tr("Show all {0}", view.sites.size), { allSites = !allSites })
        Body(tr("Badges are for coming back and for time in the air, never for height, speed or distance. A flight with no site name is placed by where it started: name it with Edit on its debrief."), c.mu, 13.sp)
        WidePill(tr("See them on the map"), { onScreen(Screen.Map) })
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun LookChip(text: String, on: Boolean, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) c.tx else c.tile)
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (on) c.bg else c.tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1) }
}

// ---------------------------------------------------------------- the year in the air

class YearView(val book: LookBackBook, val years: List<Int>, val year: YearInAir)

private fun monthName(m: Int): String = DateFormatSymbols(Lang.locale).months[m]

private fun yearOf(context: Context, book: LookBackBook, year: Int, u: Units): YearInAir {
    val bests = Bests.of(book.entries, year, freeKm = LookBackLoad.freeKm(context))
    return YearsInAir.of(book.entries, year, bests, alt = { "${u.alt(it)} ${u.alt}" }, dist = { "${u.dist(it * 1000)} ${u.dist}" }, monthName = ::monthName)
}

@Composable
fun YearScreen(year: Int, onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    val context = LocalContext.current
    val c = LocalBento.current
    val u = LocalUnits.current
    val scope = rememberCoroutineScope()
    val changes by FlightStore.changes.collectAsStateWithLifecycle()
    val view by produceState<YearView?>(null, changes, year, u) {
        value = withContext(Dispatchers.IO) {
            val book = LookBackLoad.book(context)
            val years = YearsInAir.years(book.entries)
            val y = if (year in years) year else years.firstOrNull() ?: year
            YearView(book, years, yearOf(context, book, y, u))
        }
    }
    val shownYear = view?.year?.year ?: year
    var aim by remember(shownYear) { mutableStateOf(LookBackLoad.aim(context, shownYear + 1)) }
    YearContent(view, aim, onAim = { aim = it.replace('\n', ' ').take(YearsInAir.MAX_AIM); LookBackLoad.setAim(context, shownYear + 1, aim) },
        onBack = onBack, onScreen = onScreen, onShare = { format ->
            val v = view ?: return@YearContent
            scope.launch {
                val file = withContext(Dispatchers.IO) {
                    val bmp = renderYearCard(context, v.year, YearsInAir.tidyAim(aim), format, c, u, v.book.sample)
                    File(File(context.cacheDir, "share").apply { mkdirs() }, "garud-year-${v.year.year}.png").also { f ->
                        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                val subject = tr("My {0} in the air", v.year.year.toString())
                val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_SUBJECT, subject).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                send.clipData = ClipData.newRawUri(subject, uri)
                runCatching { context.startActivity(Intent.createChooser(send, tr("Share"))) }
            }
        })
}

/** The layout, apart from loading and sharing, so it can be checked without a phone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YearContent(
    view: YearView?, aim: String, onAim: (String) -> Unit, onBack: () -> Unit, onScreen: (Screen) -> Unit, onShare: (ShareCardFormat) -> Unit
) {
    val c = LocalBento.current
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Year in the Air"), view?.year?.year?.takeIf { it > 0 }?.toString() ?: tr("Your year"), onBack)
        Spacer(Modifier.height(2.dp))
        if (view == null) { Body(tr("Looking through your flights…"), c.mu); return@Column }
        val y = view.year
        if (view.book.entries.isEmpty() || y.now.empty) {
            BTile(Modifier.fillMaxWidth()) { Body(tr("No flights in this year yet. Every flight you record or import adds to it."), c.tx) }
            return@Column
        }
        if (view.book.sample) Body(tr("No real flights yet, so these are the sample flights. Real flights replace them here as soon as you have one."), c.mu, 13.sp)
        if (view.years.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            view.years.forEach { yr -> LookChip("$yr", yr == y.year) { onScreen(Screen.Year(yr)) } }
        }
        val grey = Color(0xFF9BA3AF)
        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column {
                Kicker(tr("Hours in the air"), grey)
                ValueUnit(com.paraglidingatlas.garud.game.Passport.airtimeHours(y.now.airtimeS), "h", 60.sp, Color.White, grey)
                Spacer(Modifier.height(12.dp))
                Row {
                    Column(Modifier.weight(1f)) { Kicker(tr("Flights"), grey); ValueUnit("${y.now.flights}", "", 28.sp, Color.White) }
                    Column(Modifier.weight(1f)) { Kicker(tr("Flying days"), grey); ValueUnit("${y.now.days}", "", 28.sp, Color.White) }
                    Column(Modifier.weight(1f)) { Kicker(tr("Sites"), grey); ValueUnit("${y.now.sites}", "", 28.sp, c.lime) }
                }
            }
        }
        val lines = yearAgainst(y)
        if (lines.isNotEmpty()) BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Kicker(tr("Beside {0}", (y.year - 1).toString()))
                lines.forEach { Body(it, c.tx, 15.sp) }
                Body(tr("More is not better by itself: a year with fewer and calmer days can be the better year."), c.mu, 13.sp)
            }
        }
        if (y.milestones.isNotEmpty()) BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Kicker(tr("The year, in order"))
                y.milestones.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .then(if (m.flightId != null) Modifier.clickable(role = Role.Button) { onScreen(Screen.Debrief(m.flightId)) } else Modifier)
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(day(m.tMs, withYear = false), color = c.mu, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, modifier = Modifier.width(62.dp))
                        Box(Modifier.width(10.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.orange))
                        Spacer(Modifier.width(10.dp))
                        Text(m.text, color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                        if (m.flightId != null) Text("›", color = c.mu, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoField(tr("One aim for {0}", (y.year + 1).toString()), aim, onAim, tr("In your own words"), onTile = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    YearsInAir.aims(y).forEach { a ->
                        Text(a, color = c.tx, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.bg).clickable(role = Role.Button) { onAim(a) }.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
                Body(tr("One is enough. It goes on the picture you share, and stays on this phone."), c.mu, 13.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { WidePill(tr("Share as a post"), { onShare(ShareCardFormat.POST) }, strong = true) }
            Box(Modifier.weight(1f)) { WidePill(tr("Share as a story"), { onShare(ShareCardFormat.STORY) }) }
        }
        WidePill(tr("Bests and sites"), { onScreen(Screen.Bests) })
        Body(tr("Free, and made on this phone: nothing is sent anywhere until you share the picture."), c.mu, 13.sp)
        Spacer(Modifier.height(16.dp))
    }
}

/** "12 flights, 3 more than 2025" lines; empty when last year had no flight. */
fun yearAgainst(y: YearInAir): List<String> {
    if (y.last.empty) return emptyList()
    val ly = y.year - 1
    return listOfNotNull(
        YearsInAir.against(y.now.flights.toLong(), y.last.flights.toLong(), ly, true)?.let { trn(y.now.flights, "{0} flight", "{0} flights", y.now.flights) + ": " + it },
        YearsInAir.against(y.now.airtimeS / 60, y.last.airtimeS / 60, ly, true) { hm(it * 60) }?.let { hm(y.now.airtimeS) + ": " + it },
        YearsInAir.against(y.now.days.toLong(), y.last.days.toLong(), ly, true)?.let { trn(y.now.days, "{0} flying day", "{0} flying days", y.now.days) + ": " + it },
        YearsInAir.against(y.now.sites.toLong(), y.last.sites.toLong(), ly, true)?.let { trn(y.now.sites, "{0} site", "{0} sites", y.now.sites) + ": " + it }
    )
}

/** The year as a picture to share, in the share card's sizes and colours. */
fun renderYearCard(context: Context, y: YearInAir, aim: String, f: ShareCardFormat, c: BentoColors, u: Units, sample: Boolean): Bitmap {
    val bmp = Bitmap.createBitmap(f.width, f.height, Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(bmp)
    fun face(id: Int, fallback: Int) = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.create(Typeface.SANS_SERIF, fallback)
    val heavy = face(R.font.inter_tight_extrabold, Typeface.BOLD)
    val semi = face(R.font.inter_tight_semibold, Typeface.NORMAL)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val m = 64f
    val story = f == ShareCardFormat.STORY
    val top = if (story) 200f else m
    val bottom = f.height - (if (story) 200f else m)
    val grey = Color(0xFF9BA3AF).toArgb()
    fun fit(s: String, width: Float, min: Float) { while (p.measureText(s) > width && p.textSize > min) p.textSize -= 2f }
    cv.drawColor(c.bg.toArgb())
    p.color = c.orange.toArgb(); cv.drawRoundRect(RectF(m, top, m + 72f, top + 72f), 18f, 18f, p)
    androidx.core.content.ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground)?.let { d ->
        val size = 72f * 1.62f; val cx = m + 36f; val cy = top + 36f
        cv.save(); cv.clipRect(RectF(m, top, m + 72f, top + 72f))
        d.setBounds((cx - size / 2).toInt(), (cy - size / 2).toInt(), (cx + size / 2).toInt(), (cy + size / 2).toInt()); d.draw(cv)
        cv.restore()
    }
    p.typeface = heavy; p.textSize = 44f; p.color = c.tx.toArgb(); cv.drawText(tr("Garud"), m + 92f, top + 52f, p)
    if (sample) { p.typeface = semi; p.textSize = 30f; p.color = c.mu.toArgb(); p.textAlign = Paint.Align.RIGHT; cv.drawText(tr("Sample flights"), f.width - m, top + 47f, p); p.textAlign = Paint.Align.LEFT }

    p.typeface = heavy; p.textSize = 150f; p.color = c.tx.toArgb(); p.letterSpacing = -0.03f
    cv.drawText("${y.year}", m, top + 250f, p); p.letterSpacing = 0f
    val yw = p.measureText("${y.year}")
    p.typeface = semi; p.textSize = 52f; p.color = c.mu.toArgb()
    cv.drawText(tr("in the air"), m + yw + 24f, top + 250f, p)

    // The dark tile: hours big, then flights, flying days and sites.
    val ht = top + 300f
    val hh = 400f
    p.color = c.hero.toArgb(); cv.drawRoundRect(RectF(m, ht, f.width - m, ht + hh), 40f, 40f, p)
    p.typeface = semi; p.textSize = 32f; p.color = grey; cv.drawText(tr("Hours in the air"), m + 40f, ht + 70f, p)
    p.typeface = heavy; p.textSize = 170f; p.color = Color.White.toArgb(); p.letterSpacing = -0.03f
    cv.drawText(com.paraglidingatlas.garud.game.Passport.airtimeHours(y.now.airtimeS), m + 36f, ht + 230f, p); p.letterSpacing = 0f
    val cols = listOf(tr("Flights") to "${y.now.flights}", tr("Flying days") to "${y.now.days}", tr("Sites") to "${y.now.sites}")
    val w = (f.width - 2 * m - 80f) / 3
    cols.forEachIndexed { i, (k, v) ->
        val x = m + 40f + i * w
        p.typeface = semi; p.textSize = 28f; p.color = grey; fit(k, w - 16f, 20f); cv.drawText(k, x, ht + 300f, p)
        p.typeface = heavy; p.textSize = 64f; p.color = (if (i == 2) c.lime else Color.White).toArgb(); cv.drawText(v, x, ht + 370f, p)
    }

    // The year's bests side by side, then what was new, as many lines as fit above the aim.
    var yy = ht + hh + 70f
    if (y.bests.isNotEmpty()) {
        val bw = (f.width - 2 * m) / 3
        y.bests.forEachIndexed { i, b ->
            val x = m + i * bw
            val v = if (b.kind == BestKind.LONGEST) hm(b.value.toLong()) else bestValue(b, u).let { "${it.first} ${it.second}" }
            p.typeface = semi; p.textSize = 30f; p.color = c.mu.toArgb(); fit(b.kind.title, bw - 16f, 20f); cv.drawText(b.kind.title, x, yy, p)
            p.typeface = heavy; p.textSize = 50f; p.color = c.tx.toArgb(); fit(v, bw - 16f, 28f); cv.drawText(v, x, yy + 60f, p)
        }
        yy += 150f
    }
    val aimH = if (aim.isNotBlank()) 170f else 0f
    val limit = bottom - 60f - aimH
    val lines = buildList {
        if (y.newSites.isNotEmpty()) add(tr("New sites") to (y.newSites.take(2).joinToString(", ") + if (y.newSites.size > 2) tr(" and {0} more", y.newSites.size - 2) else ""))
        if (!y.last.empty) {
            YearsInAir.against(y.now.days.toLong(), y.last.days.toLong(), y.year - 1, true)?.let { add(tr("Flying days") to it) }
            YearsInAir.against(y.now.airtimeS / 60, y.last.airtimeS / 60, y.year - 1, true) { hm(it * 60) }?.let { add(tr("Airtime") to it) }
        }
    }
    for ((k, v) in lines) {
        if (yy + 62f > limit) break
        p.typeface = semi; p.textSize = 32f; p.color = c.mu.toArgb(); cv.drawText(k, m, yy, p)
        p.typeface = heavy; p.textSize = 48f; p.color = c.tx.toArgb(); fit(v, f.width - 2 * m, 32f)
        var s = v
        while (s.isNotEmpty() && p.measureText(s) > f.width - 2 * m) s = s.dropLast(1)
        cv.drawText(if (s == v) s else "$s…", m, yy + 58f, p)
        yy += 124f
    }
    if (aim.isNotBlank()) {
        val at = bottom - 40f - 140f
        p.color = c.orange.toArgb(); cv.drawRoundRect(RectF(m, at, f.width - m, at + 140f), 32f, 32f, p)
        p.typeface = semi; p.textSize = 28f; p.color = 0xE6FFFFFF.toInt(); cv.drawText(tr("My aim for {0}", (y.year + 1).toString()), m + 32f, at + 52f, p)
        p.typeface = heavy; p.textSize = 48f; p.color = Color.White.toArgb(); fit(aim, f.width - 2 * m - 64f, 28f); cv.drawText(aim, m + 32f, at + 108f, p)
    }
    p.typeface = semi; p.textSize = 28f; p.color = c.mu.toArgb()
    cv.drawText(tr("Recorded with Garud"), m, bottom, p)
    return bmp
}

// ---------------------------------------------------------------- on the debrief

/** Pack C, C2: "a best today", a quiet line under the figures. Nothing when the flight set none. */
@Composable
fun BestTodayRow(f: com.paraglidingatlas.garud.data.Flight, onScreen: (Screen) -> Unit) {
    if (androidx.compose.ui.platform.LocalInspectionMode.current) return
    val context = LocalContext.current
    val c = LocalBento.current
    val id = f.summary.id
    val lines by produceState(emptyList<String>(), id) {
        value = withContext(Dispatchers.IO) {
            val book = LookBackLoad.book(context)
            Bests.today(book.entries, id).map { Bests.todayText(it) }
        }
    }
    if (lines.isEmpty()) return
    BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, onClick = { onScreen(Screen.Bests) }, pad = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Kicker(tr("A best today"), c.softTx)
                lines.forEach { Text(it, color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight) }
            }
            Text("›", color = c.softTx, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    }
}
