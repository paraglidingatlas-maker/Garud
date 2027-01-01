package com.paraglidingatlas.garud.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.CheckRow
import com.paraglidingatlas.garud.data.Currency
import com.paraglidingatlas.garud.data.CurrencyFacts
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.Gear
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Preflight
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.ReadinessNote
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.SiteStore
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.data.Weather
import com.paraglidingatlas.garud.data.WeatherForecast
import com.paraglidingatlas.garud.data.Wing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.TimeZone
import com.paraglidingatlas.garud.l10n.tr

/*
 * Wave 7, 7.1 and 7.2 (Agent D): the pieces other screens call with one line: the home tile and currency card, the
 * pre-flight currency row, the settings section, and the helpers that read the logbook and readiness off the main thread.
 */

/** The colour of a verdict: green, yellow, and the app's red (the pulse red; SOS keeps its own). */
@Composable
fun verdictColour(v: Verdict?): Color {
    val c = LocalBento.current
    return when (v) {
        Verdict.GO -> c.ok
        Verdict.CLOSE -> c.warn
        Verdict.NOGO -> c.pulse
        null -> c.mu
    }
}

/** Reads the logbook, the gear log and the Atlas, and checks currency for flying at [at]. Blocking: call on IO. */
fun readCurrency(context: Context, wing: Wing, at: Pair<Double, Double>?, nowMs: Long = System.currentTimeMillis()): CurrencyFacts {
    val entries = LogbookIndex.load(context)
    val gear = readGear(context, wing)
    val hours = Gear.wingHours(wing, gear.log, gear.flights, gear.airtimeS, gear.counted)
    val sites = runCatching { SiteStore.load(context)?.sites }.getOrNull() ?: emptyList()
    return Currency.check(entries, nowMs, wing, hours, at, sites)
}

/** The currency read for one place: [done] once the logbook read has finished; [facts] null when it failed. */
data class CurrencyRead(val done: Boolean, val facts: CurrencyFacts?)

/**
 * Currency for flying at [at] (null: no site check), read off the main thread. Not [CurrencyRead.done] until read,
 * again after the place or the wing changes, so hours are not judged without it in the meantime.
 */
@Composable
fun rememberCurrencyRead(at: Pair<Double, Double>?): CurrencyRead {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    // Rounded to about 100 m, so GPS noise does not read the logbook again.
    val key = at?.let { String.format(Locale.US, "%.3f,%.3f", it.first, it.second) }
    var v by remember(key, prefs.wing) { mutableStateOf(CurrencyRead(false, null)) }
    LaunchedEffect(key, prefs.wing) {
        v = CurrencyRead(true, withContext(Dispatchers.IO) { runCatching { readCurrency(context, prefs.wing, at) }.getOrNull() })
    }
    return v
}

/** Currency for flying at [at] (null: no site check), read off the main thread; null until read. */
@Composable
fun rememberCurrency(at: Pair<Double, Double>?): CurrencyFacts? = rememberCurrencyRead(at).facts

/** Today's readiness for go or no-go: null without a check today. It is the pilot's own check, so never marked sample. */
@Composable
fun rememberReadinessNote(): ReadinessNote? = rememberReadinessToday()?.let { ReadinessNote(it) }

/** Wave 7, 7.2: the pre-flight check's currency row, for where the phone is now; null until the logbook is read. */
@Composable
fun rememberCurrencyRow(): CheckRow? {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    var v by remember { mutableStateOf<CheckRow?>(null) }
    LaunchedEffect(prefs.wing) {
        v = withContext(Dispatchers.IO) {
            runCatching {
                val at = Here.lastKnown(context)?.let { it.latitude to it.longitude }
                Preflight.currency(readCurrency(context, prefs.wing, at))
            }.getOrNull()
        }
    }
    return v
}

/** The phone's offset from UTC now, for the sample forecast. */
internal fun phoneOffsetS(nowMs: Long): Int = TimeZone.getDefault().getOffset(nowMs) / 1000

/** The phone's local date, "2026-12-24". */
internal fun phoneDate(nowMs: Long): String =
    java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date(nowMs))

/** The sample forecast for demo mode, on today's local dates. */
internal fun sampleForecast(nowMs: Long, variant: Int = 0): WeatherForecast =
    GoNoGo.sample(phoneDate(nowMs), variant, phoneOffsetS(nowMs))

// ---------- home ----------

/**
 * Wave 7, 7.1: the home grid's "Go or no-go" tile, for the home forecast's place (goal, where the pilot is, or the last
 * take-off). Sample forecast in demo mode.
 */
@Composable
fun GoNoGoTileContent(wide: Boolean, d: HomeData) {
    val c = LocalBento.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val saved = d.weather
    val forecast = if (d.demo) sampleForecast(now) else saved?.forecast
    val ground = if (d.demo) 0.0 else saved?.groundM ?: 0.0
    val read = rememberCurrencyRead(if (d.demo || saved == null) null else saved.place.lat to saved.place.lon)
    val currency = read.facts
    // Hours are judged once the logbook is read, so the tile does not show green and then turn yellow.
    val pending = !d.demo && forecast != null && !read.done
    val readiness = d.readinessToday?.let { ReadinessNote(it) }
    val plans = if (pending) emptyList() else forecast?.let {
        GoNoGo.days(it, ground, PersonalLimits.of(prefs), now, readiness, currency?.flags.orEmpty(), count = 2)
    }.orEmpty()
    val plan = plans.firstOrNull()
    // A saved forecast that no longer reaches today (days old) is out of date, not "later".
    val todayDate = forecast?.let { Weather.localNow(it, now).substringBefore('T') }
    val outOfDate = forecast != null && !pending && plan?.date != todayDate
    val today = plan.takeIf { !outOfDate }
    // In the evening, with no hours left today, the tile looks at tomorrow instead.
    val tomorrow = if (today != null && today.verdict == null) plans.getOrNull(1) else null
    val shownPlan = tomorrow ?: today
    val v = shownPlan?.verdict
    val big = when {
        forecast == null || pending -> "—"
        outOfDate -> tr("Out of date")
        shownPlan?.best != null -> shownPlan.best.text.replace(" to ", "–")
        v == null -> tr("Later")
        else -> tr("No window")
    }
    val sub = when {
        forecast == null -> tr("Needs a forecast")
        pending -> tr("Reading your logbook…")
        outOfDate -> tr("Forecast out of date")
        v == null -> tr("No hours left today")
        else -> (if (tomorrow != null) tr("Tomorrow · ") else "") + v.label + if (d.demo) " · sample" else ""
    }
    @Composable fun Dot() = Box(Modifier.size(12.dp).clip(CircleShape).background(verdictColour(v)))
    if (wide) Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Dot()
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Kicker(tr("Go or no-go · beta"))
            Text(big, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Kicker(sub, verdictColour(v))
            Kicker(tr("A guide, you decide"))
        }
    } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically) { Dot(); Spacer(Modifier.width(8.dp)); Kicker(tr("Go or no-go · beta")) }
        Text(big, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Column {
            Kicker(sub, verdictColour(v))
            Kicker(tr("A guide, you decide"))
        }
    }
}

/**
 * Wave 7, 7.2 and 7.7: on home, a currency card when a flag applies (for the home forecast's place), and the way into
 * "Flyable for you". One call from [HomeScreen], with the home forecast (null in demo mode).
 */
@Composable
fun GoNoGoHomeCards(saved: com.paraglidingatlas.garud.data.WeatherSaved?, onGoNoGo: () -> Unit, onFlyable: () -> Unit) {
    val c = LocalBento.current
    val currency = rememberCurrency(saved?.let { it.place.lat to it.place.lon })
    val flags = currency?.flags.orEmpty()
    if (flags.isNotEmpty()) BTile(Modifier.fillMaxWidth(), onClick = onGoNoGo) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(c.warn))
                Spacer(Modifier.width(8.dp))
                Kicker(tr("Currency"), c.warn)
            }
            flags.forEach { Body(it.line, c.tx, 15.sp, FontWeight.SemiBold) }
            Kicker(tr("Tap for go or no-go"))
        }
    }
    Pill(tr("Flyable for you: your places, three days"), onFlyable, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
}

// ---------- settings ----------

/** Wave 7, 7.1: the "Your limits" section of the settings screen. */
@Composable
fun LimitsSettingsSection(prefs: Prefs, onLimits: () -> Unit, onChange: ((Prefs) -> Prefs) -> Unit = {}) {
    D7Section(tr("Your limits")) {
        Body(tr("Wind, gusts, thermals, cloud base and rain you fly in. Go or no-go judges each hour against them."), LocalBento.current.mu, 13.sp)
        Kicker(PersonalLimits.summary(PersonalLimits.of(prefs)), LocalBento.current.tx)
        Pill(tr("Your limits"), onLimits, Modifier.fillMaxWidth(), strong = true)
        // Pack B: flight form can be hidden everywhere.
        Toggle(tr("Show flight form"),
            if (prefs.showForm) tr("Your morning check in three words, how sharp you are and the journal") else tr("Hidden. The readiness check still works"),
            prefs.showForm) { v -> onChange { it.copy(showForm = v) } }
    }
}

/** A settings-style section (the settings screen's own is private). */
@Composable
internal fun D7Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalBento.current
    Spacer(Modifier.height(4.dp))
    Text(title, color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content
    )
}
