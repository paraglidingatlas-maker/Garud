package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.CurrencyFacts
import com.paraglidingatlas.garud.data.DayPlan
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.HourVerdict
import com.paraglidingatlas.garud.data.LimitKind
import com.paraglidingatlas.garud.data.Limits
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.ReadinessNote
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Site
import com.paraglidingatlas.garud.data.SiteGeo
import com.paraglidingatlas.garud.data.SiteStore
import com.paraglidingatlas.garud.data.Weather
import com.paraglidingatlas.garud.data.WeatherPlace
import com.paraglidingatlas.garud.data.WeatherSaved
import com.paraglidingatlas.garud.data.WeatherStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

/** A place go or no-go can judge: what to call it on its pill, the forecast point, and the Atlas site when it is one. */
data class GoPlace(val label: String, val place: WeatherPlace, val siteId: String? = null)

/**
 * Wave 7, 7.1 and 7.2: go or no-go. For a place (the usual forecast place, the goal, a nearby Atlas site or a saved place)
 * each hour from 09:00 to 18:00 today and tomorrow is green, yellow or red against the pilot's limits, with the reasons,
 * the best window, readiness and currency. Beta: a guide, the pilot decides.
 */
@Composable
fun GoNoGoScreen(
    onBack: () -> Unit, onLimits: () -> Unit, onReadiness: () -> Unit, onWeather: () -> Unit,
    onSite: (String) -> Unit = {}, onFlyable: () -> Unit = {},
    onNotFlying: () -> Unit = {} // G1, builder D: "I'm not flying today" opens the Good Call card
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val demo = prefs.demo
    androidx.compose.runtime.LaunchedEffect(Unit) { com.paraglidingatlas.garud.game.ActivityStore.log(context, com.paraglidingatlas.garud.game.ActivityKind.GONOGO_OPENED, sample = demo) } // G0, E3
    val auto = rememberWeatherPlace()
    val goal by Places.goal.collectAsStateWithLifecycle()
    val saved by Places.all.collectAsStateWithLifecycle()
    val atlas by SiteStore.atlas.collectAsStateWithLifecycle()
    val here by produceState<Pair<Double, Double>?>(null) {
        value = withContext(Dispatchers.IO) {
            runCatching { SiteStore.load(context) }
            Here.lastKnown(context)?.let { it.latitude to it.longitude }
        }
    }
    val choices = remember(auto, goal, saved, atlas, here) { goPlaces(auto, goal, saved, atlas?.sites.orEmpty(), here) }
    var pickedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val chosen = choices.firstOrNull { it.id == pickedKey } ?: choices.firstOrNull()
    val (_, weatherState) = rememberWeather(enabled = !demo && chosen != null, at = chosen?.place)
    val now = System.currentTimeMillis()
    val shown: WeatherSaved? = if (demo) chosen?.let { WeatherSaved(it.place, now, sampleForecast(now)) } else weatherState.saved
    val readiness = rememberReadinessNote()
    val currencyRead = rememberCurrencyRead(if (demo) null else chosen?.let { it.place.lat to it.place.lon })
    val currency = currencyRead.facts
    // Until the logbook is read, hours are not judged: judged without currency they would show green, then turn yellow.
    val pending = !demo && !currencyRead.done
    val limits = PersonalLimits.of(prefs)
    val plans = remember(shown?.fetchedMs, shown?.place?.key, demo, limits, readiness, currency, pending) {
        if (pending) emptyList()
        else shown?.let { GoNoGo.days(it.forecast, if (demo) 0.0 else it.groundM, limits, now, readiness, currency?.flags.orEmpty()) }.orEmpty()
    }
    GoNoGoContent(
        choices = choices, chosen = chosen, onPick = { pickedKey = it.id },
        saved = shown, loading = weatherState.loading && !demo, problem = if (demo) null else weatherState.problem,
        plans = plans, readiness = readiness, currency = currency, limits = limits, prefs = prefs, demo = demo, nowMs = now,
        pending = pending,
        onBack = onBack, onLimits = onLimits, onReadiness = onReadiness, onWeather = onWeather, onSite = onSite, onFlyable = onFlyable, onNotFlying = onNotFlying, // G1
        onRefresh = { chosen?.let { c -> if (!demo) scope.launch { WeatherStore.refresh(context, c.place, force = true) } } },
        form = rememberFormToday(), sharp = rememberSharpness()
    )
}

/** What a picked place is remembered by. */
private val GoPlace.id: String get() = place.key + "|" + label

/** The places to pick from: the usual forecast place, the goal, the six nearest Atlas sites and the saved places. */
fun goPlaces(auto: WeatherPlace?, goal: Place?, saved: List<Place>, sites: List<Site>, here: Pair<Double, Double>?): List<GoPlace> {
    val out = ArrayList<GoPlace>()
    fun add(p: GoPlace) { if (out.none { it.place.key == p.place.key }) out += p }
    auto?.let { add(GoPlace(it.name, it)) }
    goal?.let { add(GoPlace(tr("Goal: {0}", it.name), WeatherPlace(it.name, it.lat, it.lon, it.alt))) }
    val from = here ?: auto?.let { it.lat to it.lon }
    val near = if (from != null) SiteGeo.nearest(sites, from.first, from.second).map { it.site } else sites
    near.take(6).forEach { s ->
        val t = s.takeoffs.firstOrNull()
        add(GoPlace(s.name, WeatherPlace(s.name, s.lat, s.lon, t?.alt ?: Double.NaN), s.id))
    }
    saved.forEach { add(GoPlace(it.name, WeatherPlace(it.name, it.lat, it.lon, it.alt))) }
    return out
}

/** The go or no-go layout, apart from loading, so it can be checked without a phone. */
@Composable
fun GoNoGoContent(
    choices: List<GoPlace>,
    chosen: GoPlace?,
    onPick: (GoPlace) -> Unit,
    saved: WeatherSaved?,
    loading: Boolean,
    problem: String?,
    plans: List<DayPlan>,
    readiness: ReadinessNote?,
    currency: CurrencyFacts?,
    limits: Limits,
    prefs: Prefs,
    demo: Boolean,
    nowMs: Long,
    pending: Boolean = false,
    onBack: () -> Unit = {},
    onLimits: () -> Unit = {},
    onReadiness: () -> Unit = {},
    onWeather: () -> Unit = {},
    onSite: (String) -> Unit = {},
    onFlyable: () -> Unit = {},
    onNotFlying: () -> Unit = {}, // G1, builder D
    onRefresh: () -> Unit = {},
    form: com.paraglidingatlas.garud.data.FormToday? = null, sharp: com.paraglidingatlas.garud.data.Sharpness? = null // Pack B
) {
    val c = LocalBento.current
    var selected by rememberSaveable { mutableStateOf<String?>(null) } // "date|hour"
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Beta · a guide, you decide"), "Go or no-go", onBack) {
            if (!demo) RoundButton("↻", tr("Refresh"), onRefresh)
        }
        if (demo) Body(tr("Demo mode: the forecast is a sample."), c.sky, 13.sp, FontWeight.SemiBold)

        // Place picker.
        if (choices.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { p ->
                val on = p == chosen
                Pill(p.label, { onPick(p) }, if (on) Modifier else Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)), strong = on)
            }
        }

        if (chosen == null) {
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Body(tr("No place to judge yet. Set a goal, allow location, or open the site guide, and come back."), c.tx, 15.sp)
            }
        } else if (saved == null) {
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Body(if (loading) tr("Loading the forecast for {0}…", chosen.place.name) else problem ?: tr("No forecast yet."), c.tx, 15.sp)
            }
        } else {
            // The answer first: the best window today and tomorrow.
            BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Kicker(chosen.place.name + if (demo) " · sample" else "", Color(0xFF9BA3AF))
                    plans.forEachIndexed { i, p ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(verdictColour(p.verdict)))
                            Spacer(Modifier.width(10.dp))
                            Text(GoNoGo.dayLine(p, dayName(i).lowercase(Locale.UK)), color = Color.White, fontSize = if (i == 0) 20.sp else 16.sp,
                                fontWeight = if (i == 0) FontWeight.ExtraBold else FontWeight.Bold, fontFamily = InterTight)
                        }
                        BlockerLines(p, limits, prefs, isToday = i == 0) // Pack A
                    }
                    if (plans.isEmpty()) Body(if (pending) tr("Reading your logbook…") else tr("The saved forecast does not cover today."), Color.White, 15.sp)
                }
            }

            // A strip of hours per day; tap one for its reasons.
            plans.forEachIndexed { i, p ->
                BTile(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Kicker("${dayName(i)} · ${dateText(p.date)}" + (p.best?.let { tr(" · best {0}", it.text) } ?: ""))
                        HourStrip(p) { h -> val k = "${p.date}|${h.hour}"; selected = if (selected == k) null else k }
                        val pick = selected?.takeIf { it.startsWith(p.date + "|") }?.substringAfter('|')?.toIntOrNull()
                        p.hours.firstOrNull { it.hour == pick }?.let { HourDetail(it, limits, prefs) }
                    }
                }
            }
            Body(tr("Tap an hour for its reasons. Green: inside all your limits. Yellow: within 15% of one, or currency to think about. Red: a limit broken. Your flight form is shown below, beside this: it never changes an hour."), c.mu, 12.sp)
            AirSection(saved, plans, limits, prefs, demo) // Pack A: the day's air and the wind by height
        }

        // Pack B: flight form (today only) and how sharp, beside the weather answer and never inside it.
        if (prefs.showForm) {
            FormCard(form, onReadiness)
            SharpCard(sharp)
        } else Pill(tr("Readiness check"), onReadiness, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(tr("Currency"))
                if (currency == null) Body(if (demo) tr("Not checked in demo mode.") else tr("Reading your logbook…"), c.mu, 14.sp)
                else {
                    Body(currency.summary, c.tx, 15.sp, FontWeight.SemiBold)
                    currency.flags.forEach { f ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(c.warn))
                            Spacer(Modifier.width(8.dp))
                            Body(f.line, c.tx, 14.sp)
                        }
                        f.siteId?.let { id -> Pill(tr("Site guide"), { onSite(id) }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp))) }
                    }
                    if (currency.flags.isEmpty() && currency.flights > 0) Body(tr("Nothing to flag."), c.mu, 14.sp)
                }
            }
        }

        // Where the numbers come from.
        if (saved != null) {
            val stale = Weather.isStale(saved.fetchedMs, nowMs)
            Kicker(
                (if (demo) tr("Sample forecast") else tr("Open-Meteo forecast, updated ") +
                    SimpleDateFormat("HH:mm", com.paraglidingatlas.garud.data.Lang.locale).format(Date(saved.fetchedMs)) + " (${Weather.ageText(saved.fetchedMs, nowMs)})") +
                    (if (problem != null) " · $problem" else ""),
                if (stale) c.warn else c.mu
            )
        }
        CautionLine(tr("A forecast can be wrong, and it knows nothing of this hill. Look at the sky, the wind on launch and a second source before you fly."))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill(tr("Your limits"), onLimits, Modifier.weight(1f), strong = true)
            Pill(tr("Hour by hour"), onWeather, Modifier.weight(1f).border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        }
        Pill(tr("Flyable for you: all your places"), onFlyable, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        Body(tr("Beta. A forecast is a model, not the air on the hill: a guide, you decide. {0}.", PersonalLimits.summary(limits)), c.mu, 12.sp)
        NotFlyingButton(demo, onNotFlying) // G1, builder D (ui/GoodCallScreen.kt): a plain button, no trophy words
        Spacer(Modifier.height(16.dp))
    }
}

internal fun dayName(i: Int) = when (i) { 0 -> tr("Today"); 1 -> tr("Tomorrow"); else -> tr("Day after") }

internal fun dateText(date: String): String = runCatching {
    val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)!!
    SimpleDateFormat("EEE d MMM", com.paraglidingatlas.garud.data.Lang.locale).format(d)
}.getOrDefault(date)

@Composable
private fun HourStrip(p: DayPlan, onTap: (HourVerdict) -> Unit) {
    val c = LocalBento.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (hr in GoNoGo.FIRST_HOUR..GoNoGo.LAST_HOUR) {
            val h = p.hours.firstOrNull { it.hour == hr }
            val past = hr < p.fromHour
            val inBest = p.best?.let { hr >= it.startHour && hr < it.endHour } == true
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.fillMaxWidth().height(34.dp).alpha(if (past) 0.35f else 1f).clip(RoundedCornerShape(8.dp))
                        .background(if (h == null) c.ln else verdictColour(h.verdict))
                        .then(if (inBest) Modifier.border(2.dp, c.tx, RoundedCornerShape(8.dp)) else Modifier)
                        .then(if (h != null) Modifier.clickable(role = Role.Button) { onTap(h) } else Modifier)
                )
                Text("$hr", color = if (past) c.mu.copy(alpha = 0.5f) else c.mu, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
            }
        }
    }
}

@Composable
private fun HourDetail(h: HourVerdict, limits: Limits, prefs: Prefs) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.bg).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(String.format(Locale.UK, "%02d:00 · %s", h.hour, h.verdict.label), color = verdictColour(h.verdict),
            fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
        h.reasons.forEach { r -> Body(GoNoGo.text(r, prefs.speed, prefs.alt), c.tx, 14.sp, FontWeight.SemiBold) }
        if (h.reasons.isEmpty()) Body(tr("Inside all your limits."), c.tx, 14.sp, FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        for (k in LimitKind.entries) {
            val v = h.values[k]
            Row {
                Kicker(if (k == LimitKind.WIND_ALOFT) GoNoGo.aloftWord(h.aloftM, prefs.alt) else k.label, modifier = Modifier.weight(1f))
                Kicker(
                    (if (v == null) tr("no forecast") else GoNoGo.valueText(k, v, prefs.speed, prefs.alt)) +
                        tr(" · limit ") + GoNoGo.valueText(k, limits[k], prefs.speed, prefs.alt),
                    if (k in limits.setByMe) c.tx else c.mu
                )
            }
        }
    }
}
