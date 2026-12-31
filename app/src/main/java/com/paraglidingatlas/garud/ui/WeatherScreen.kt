package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.Weather
import com.paraglidingatlas.garud.data.WeatherFlyable
import com.paraglidingatlas.garud.data.WeatherForecast
import com.paraglidingatlas.garud.data.WeatherHour
import com.paraglidingatlas.garud.data.WeatherPlace
import com.paraglidingatlas.garud.data.WeatherSaved
import com.paraglidingatlas.garud.data.WeatherState
import com.paraglidingatlas.garud.data.WeatherStore
import com.paraglidingatlas.garud.data.WeatherThermals
import com.paraglidingatlas.garud.data.compass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import com.paraglidingatlas.garud.l10n.tr

/**
 * Where the forecast is for: the goal, else where the phone is, else the last take-off. Null when none is
 * known. The position and logbook are read off the main thread.
 */
@Composable
fun rememberWeatherPlace(): WeatherPlace? {
    val context = LocalContext.current
    val goal by Places.goal.collectAsStateWithLifecycle()
    val places by Places.all.collectAsStateWithLifecycle()
    val g = goal
    var other by remember { mutableStateOf<WeatherPlace?>(null) }
    LaunchedEffect(g == null) {
        if (g != null) return@LaunchedEffect
        other = withContext(Dispatchers.IO) {
            Here.lastKnown(context)?.let { loc ->
                val near = places.minByOrNull { Stats.haversine(loc.latitude, loc.longitude, it.lat, it.lon) }
                    ?.takeIf { Stats.haversine(loc.latitude, loc.longitude, it.lat, it.lon) < 3000 }
                WeatherPlace(near?.name?.let { tr("Near {0}", it) } ?: tr("Where you are"), loc.latitude, loc.longitude,
                    if (loc.hasAltitude()) loc.altitude else Double.NaN)
            } ?: FlightStore.list(context).filterNot { com.paraglidingatlas.garud.data.DemoFlights.isDemo(it.id) }
                .maxByOrNull { it.startMs }?.let { FlightStore.load(context, it.id) }?.samples?.firstOrNull()?.let {
                    WeatherPlace(tr("Last take-off"), it.lat, it.lon, it.gpsAlt)
                }
        }
    }
    return if (g != null) WeatherPlace(g.name, g.lat, g.lon, g.alt) else other
}

/** The forecast for [rememberWeatherPlace], refreshed when it is missing or over an hour old. Off when [enabled] is false. */
@Composable
fun rememberWeather(enabled: Boolean = true, at: WeatherPlace? = null): Pair<WeatherPlace?, WeatherState> {
    val context = LocalContext.current
    // Wave 4, P3: a place given by the caller (a site's take-off) wins; without one, the usual choice.
    val place = if (!enabled) null else at ?: rememberWeatherPlace()
    val state by WeatherStore.state.collectAsStateWithLifecycle()
    LaunchedEffect(place?.key, place?.name) { if (place != null) WeatherStore.refresh(context, place) }
    val mine = if (place != null && state.saved?.place?.key == place.key) state else WeatherState(loading = place != null && state.loading)
    return place to mine
}

@Composable
fun WeatherScreen(onBack: () -> Unit, at: WeatherPlace? = null) { // Wave 4, P3: optional place
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val (place, state) = rememberWeather(at = at)
    WeatherContent(place, state, System.currentTimeMillis(), onBack,
        onRefresh = { place?.let { p -> scope.launch { WeatherStore.refresh(context, p, force = true) } } })
}

/** The weather screen's layout, apart from loading, so it can be checked without a phone. */
@Composable
fun WeatherContent(place: WeatherPlace?, state: WeatherState, nowMs: Long, onBack: () -> Unit, onRefresh: () -> Unit) {
    val c = LocalBento.current
    val u = LocalUnits.current
    var dayIndex by rememberSaveable { mutableStateOf(0) }
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(place?.name ?: tr("Forecast"), tr("Weather"), onBack) {
            RoundButton("↻", tr("Refresh"), onRefresh)
        }
        Spacer(Modifier.height(2.dp))
        val saved = state.saved
        if (saved == null) {
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Body(
                    when {
                        place == null -> tr("No place for a forecast yet. Set a goal, or allow location, and come back.")
                        state.loading -> tr("Loading the forecast for {0}…", place.name)
                        else -> state.problem ?: tr("No forecast yet.")
                    }, c.tx, 15.sp
                )
            }
            WeatherCredit()
            return@Column
        }
        val f = saved.forecast
        val nowKey = Weather.localNow(f, nowMs)
        val now = Weather.hourAt(f, nowKey)
        val stale = Weather.isStale(saved.fetchedMs, nowMs)

        // Now.
        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Kicker(tr("Now · {0}", now?.time?.substringAfter('T') ?: "—"), Color(0xFF9BA3AF), Modifier.weight(1f))
                    Kicker(
                        tr("Updated {0}", SimpleDateFormat("HH:mm", com.paraglidingatlas.garud.data.Lang.locale).format(Date(saved.fetchedMs))) +
                            if (stale) tr(" · stale, {0}", Weather.ageText(saved.fetchedMs, nowMs)) else "",
                        if (stale) c.warn else Color(0xFF9BA3AF)
                    )
                }
                if (now != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WeatherArrow(now.windFromDeg, c.sky, Color(0x33FFFFFF), Modifier.size(56.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            ValueUnit(now.windKmh?.let { u.speed(it / 3.6) } ?: "—", u.speed, 44.sp, Color.White, Color(0xFF9BA3AF))
                            Kicker(
                                (now.windFromDeg?.let { tr("From {0}", compass(it)) } ?: "") +
                                    (now.gustKmh?.let { tr(" · gusts {0}", u.speed(it / 3.6)) } ?: ""),
                                Color(0xFFC9CED6)
                            )
                        }
                        FlyableChip(Weather.flyable(now))
                    }
                    Row {
                        HeroFigure(tr("Cloud base"), Weather.cloudBaseMsl(now, f.elevationM)?.let { "${u.alt(it)} ${u.alt}" } ?: "—", Modifier.weight(1f))
                        HeroFigure(tr("Thermals"), Weather.thermals(now, f.day(now.date)).label, Modifier.weight(1f))
                        HeroFigure(tr("Rain"), now.rainProbPct?.let { "${it.toInt()}%" } ?: "—", Modifier.weight(0.7f))
                    }
                }
                state.problem?.let { Kicker(it, c.warn) }
                if (state.loading) Kicker(tr("Updating…"), Color(0xFF9BA3AF))
            }
        }

        // Days.
        val dates = f.dates.filter { it >= nowKey.substringBefore('T') }.take(3)
        val di = dayIndex.coerceIn(0, (dates.size - 1).coerceAtLeast(0))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.tile).padding(4.dp)) {
            dates.forEachIndexed { i, d ->
                val on = i == di
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) c.tx else Color.Transparent)
                        .clickable(role = Role.Tab) { dayIndex = i }.padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(dayLabel(i, d), color = if (on) c.bg else c.mu, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                }
            }
        }
        val date = dates.getOrNull(di)
        if (date != null) {
            val day = f.day(date)
            val window = Weather.bestWindow(f, date)
            BTile(Modifier.fillMaxWidth(), pad = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row {
                        Kicker(tr("Sunrise {0} · sunset {1}", day?.sunrise ?: "—", day?.sunset ?: "—"), modifier = Modifier.weight(1f))
                        Kicker(window?.let { tr("Best {0} to {1}", hh(it.first), hh(it.second)) } ?: tr("No flyable window"), if (window != null) c.ok else c.mu)
                    }
                    DayBar(f, date, if (date == nowKey.substringBefore('T')) nowKey.substringAfter('T').toIntOrNull() else null, Modifier.fillMaxWidth().height(14.dp))
                }
            }
            // Hour by hour: from now on today, daylight with an hour either side on other days.
            val rise = day?.sunrise?.take(2)?.toIntOrNull() ?: 7
            val set = day?.sunset?.take(2)?.toIntOrNull() ?: 19
            val from = if (date == nowKey.substringBefore('T')) maxOf(nowKey.substringAfter('T').toIntOrNull() ?: 0, rise - 1) else rise - 1
            val hours = f.hoursOn(date).filter { it.hour in from..set }
            // Height columns that have a level above the ground on this day.
            val showLevels = listOf(800.0, 1500.0, 3000.0).filter { n -> hours.any { Weather.levelNear(it, n, saved.groundM) != null } }
            Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
                if (hours.isEmpty()) Box(Modifier.padding(16.dp)) { Body(tr("No more daylight hours today."), c.mu, 14.sp) }
                hours.forEachIndexed { i, h ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(c.ln))
                    HourRow(h, f, saved.groundM, showLevels)
                }
            }
        }
        Body(tr("Heights are above sea level; wind levels under the ground are left out. Cloud base is 125 m for each degree ") +
            tr("between temperature and dew point, above the forecast's ground height ({0} {1}). Thermal strength is a rough guess from the boundary layer depth and CAPE. ", u.alt(f.elevationM), u.alt) +
            tr("Labels are a first look, not a go: judge the air on the hill."), c.mu, 13.sp)
        WeatherCredit()
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun WeatherCredit() = Kicker(tr("Weather data by Open-Meteo.com (CC BY 4.0)"))

private fun hh(h: Int) = String.format(Locale.US, "%02d:00", h)

private fun dayLabel(i: Int, date: String): String = when (i) {
    0 -> tr("Today")
    1 -> tr("Tomorrow")
    else -> runCatching { SimpleDateFormat("EEEE", com.paraglidingatlas.garud.data.Lang.locale).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)!!) }.getOrDefault(date)
}

@Composable
private fun HeroFigure(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Kicker(label, Color(0xFF9BA3AF))
        Text(value, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
    }
}

/** Colour of a flyable label. */
@Composable
fun flyableColor(fl: WeatherFlyable): Color {
    val c = LocalBento.current
    return when (fl) {
        WeatherFlyable.FLYABLE -> c.ok
        WeatherFlyable.WINDY, WeatherFlyable.GUSTY -> c.warn
        WeatherFlyable.RAIN -> c.sky
    }
}

@Composable
private fun FlyableChip(fl: WeatherFlyable) {
    Text(fl.label, color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(flyableColor(fl)).padding(horizontal = 10.dp, vertical = 6.dp))
}

@Composable
private fun HourRow(h: WeatherHour, f: WeatherForecast, groundM: Double, levels: List<Double>) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val fl = Weather.flyable(h)
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(h.time.substringAfter('T'), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                modifier = Modifier.width(62.dp))
            Box(Modifier.size(10.dp).clip(CircleShape).background(flyableColor(fl)))
            Spacer(Modifier.width(6.dp))
            Text(fl.label, color = c.tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, modifier = Modifier.weight(1f), maxLines = 1)
            Kicker(
                listOfNotNull(
                    Weather.thermals(h, f.day(h.date)).takeIf { it != WeatherThermals.NONE }?.let { "${it.label} thermals" },
                    h.rainProbPct?.let { tr("rain {0}%", it.toInt()) }
                ).joinToString(" · "), c.mu
            )
        }
        Row(Modifier.padding(start = 62.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WindCell("10 m", h.windKmh, h.windFromDeg, h.gustKmh, Modifier.weight(1.25f))
            levels.forEach { nominal ->
                val l = Weather.levelNear(h, nominal, groundM)
                WindCell("${u.alt(l?.heightM ?: nominal)} ${u.alt}", l?.speedKmh, l?.fromDeg, null, Modifier.weight(1f))
            }
        }
        Weather.cloudBaseMsl(h, f.elevationM)?.let {
            Kicker(tr("Cloud base {0} {1}", u.alt(it), u.alt) + (h.cloudLowPct?.let { p -> tr(" · low cloud {0}%", p.toInt()) } ?: ""),
                modifier = Modifier.padding(start = 62.dp))
        }
    }
}

@Composable
private fun WindCell(label: String, kmh: Double?, fromDeg: Double?, gustKmh: Double?, modifier: Modifier) {
    val c = LocalBento.current
    val u = LocalUnits.current
    Column(modifier) {
        Kicker(label)
        Text(
            if (kmh == null) "—" else u.speed(kmh / 3.6) + (gustKmh?.let { " G${u.speed(it / 3.6)}" } ?: ""),
            color = if (kmh == null) c.mu else c.tx, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1,
            overflow = TextOverflow.Clip
        )
        Kicker(fromDeg?.let { compass(it) } ?: " ", c.sky)
    }
}

/** An arrow pointing the way the wind blows, from [fromDeg]. Just a ring without a direction. */
@Composable
fun WeatherArrow(fromDeg: Double?, color: Color, ring: Color, modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2
        drawCircle(ring, r - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
        if (fromDeg == null) return@Canvas
        val a = Math.toRadians(fromDeg + 180 - 90)
        val cx = size.width / 2
        val cy = size.height / 2
        val tip = Offset(cx + (r * 0.75f * cos(a)).toFloat(), cy + (r * 0.75f * sin(a)).toFloat())
        val tail = Offset(cx - (r * 0.55f * cos(a)).toFloat(), cy - (r * 0.55f * sin(a)).toFloat())
        drawLine(color, tail, tip, 5.dp.toPx(), StrokeCap.Round)
        drawCircle(color, 5.dp.toPx(), tip)
    }
}

/** Daylight of one day as a bar, an hour a segment: green good, yellow windy or gusty, blue rain, grey no thermals. */
@Composable
fun DayBar(f: WeatherForecast, date: String, nowHour: Int?, modifier: Modifier, labels: Boolean = true) {
    val c = LocalBento.current
    val day = f.day(date)
    val hours = f.hoursOn(date).filter { Weather.daylight(it, day) }
    if (hours.isEmpty()) return
    val good = c.ok; val warn = c.warn; val rain = c.sky; val none = c.ln; val now = c.orange
    Column {
        Canvas(modifier) {
            val w = size.width / hours.size
            hours.forEachIndexed { i, h ->
                val col = when (Weather.flyable(h)) {
                    WeatherFlyable.RAIN -> rain
                    WeatherFlyable.WINDY, WeatherFlyable.GUSTY -> warn
                    WeatherFlyable.FLYABLE -> when (Weather.thermals(h, day)) {
                        WeatherThermals.NONE -> none
                        WeatherThermals.WEAK -> good.copy(alpha = 0.45f)
                        WeatherThermals.MODERATE -> good.copy(alpha = 0.75f)
                        WeatherThermals.STRONG -> good
                    }
                }
                drawRoundRect(col, Offset(i * w + 1f, 0f), Size(w - 2f, size.height), CornerRadius(4.dp.toPx()))
            }
            if (nowHour != null) {
                val i = hours.indexOfFirst { it.hour == nowHour }
                if (i >= 0) {
                    val x = i * w + w / 2
                    drawLine(now, Offset(x, -6f), Offset(x, size.height + 6f), 3.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        if (labels) Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Kicker(hh(hours.first().hour), modifier = Modifier.weight(1f))
            Kicker(hh(hours.last().hour + 1))
        }
    }
}

// ---------- home tiles and the goal line ----------

/** The home Wind tile with real data: the wind now at the forecast place. */
@Composable
fun WeatherWindTile(saved: WeatherSaved, big: Boolean, nowMs: Long = System.currentTimeMillis()) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val h = Weather.hourAt(saved.forecast, Weather.localNow(saved.forecast, nowMs))
    val stale = Weather.isStale(saved.fetchedMs, nowMs)
    if (big) Column(Modifier.fillMaxSize()) {
        Kicker(tr("Wind · {0}", saved.place.name))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            WeatherArrow(h?.windFromDeg, c.sky, c.ln, Modifier.size(54.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Big(h?.windKmh?.let { u.speed(it / 3.6) } ?: "—", 40.sp, c.sky)
                Kicker("${u.speed} " + (h?.windFromDeg?.let { compass(it) } ?: ""))
            }
        }
        Spacer(Modifier.weight(1f))
        if (h != null) {
            val fl = Weather.flyable(h)
            Kicker(tr("Gusts {0} · {1}", h.gustKmh?.let { u.speed(it / 3.6) } ?: "—", fl.label), if (stale) c.mu else flyableColor(fl))
        }
        if (stale) Kicker(tr("Stale · {0}", Weather.ageText(saved.fetchedMs, nowMs)), c.warn)
    } else Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Kicker(tr("Wind ") + (h?.windFromDeg?.let { compass(it) } ?: ""), modifier = Modifier.weight(1f))
        Big(h?.windKmh?.let { u.speed(it / 3.6) } ?: "—", 30.sp, c.sky)
    }
}

/** The home Thermal window tile with real data: today's daylight hours and the best run of them. */
@Composable
fun WeatherWindowTile(saved: WeatherSaved, nowMs: Long = System.currentTimeMillis()) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val f = saved.forecast
    val nowKey = Weather.localNow(f, nowMs)
    val date = nowKey.substringBefore('T')
    val window = Weather.bestWindow(f, date)
    val base = window?.let { (a, b) -> f.hoursOn(date).filter { it.hour in a until b }.mapNotNull { Weather.cloudBaseMsl(it, f.elevationM) }.maxOrNull() }
    Column(Modifier.fillMaxSize()) {
        Row {
            Kicker(tr("Thermals today · {0}", saved.place.name), modifier = Modifier.weight(1f))
            base?.let { Kicker(tr("Base {0} {1}", u.alt(it), u.alt), c.ok) }
        }
        Spacer(Modifier.height(6.dp))
        DayBar(f, date, nowKey.substringAfter('T').toIntOrNull(), Modifier.fillMaxWidth().height(10.dp), labels = false)
        Spacer(Modifier.height(4.dp))
        Kicker(window?.let { tr("Best {0} to {1}", hh(it.first), hh(it.second)) } ?: tr("No flyable window today"), if (window != null) c.tx else c.mu)
    }
}

/** One line for the goal screen: the next hours at the goal. Null without a forecast for it. */
fun weatherLine(saved: WeatherSaved, u: Units, nowMs: Long = System.currentTimeMillis()): String? {
    val f = saved.forecast
    val nowKey = Weather.localNow(f, nowMs)
    val h = Weather.hourAt(f, nowKey) ?: return null
    val window = Weather.bestWindow(f, nowKey.substringBefore('T'))
    return tr("Wind ") + (h.windKmh?.let { u.speed(it / 3.6) } ?: "—") + " ${u.speed}" + (h.windFromDeg?.let { " " + compass(it) } ?: "") +
        (h.gustKmh?.let { tr(", gusts {0}", u.speed(it / 3.6)) } ?: "") + " · " + Weather.flyable(h).label +
        (window?.let { tr(" · best {0} to {1}", hh(it.first), hh(it.second)) } ?: "") +
        if (Weather.isStale(saved.fetchedMs, nowMs)) tr(" · stale") else ""
}
