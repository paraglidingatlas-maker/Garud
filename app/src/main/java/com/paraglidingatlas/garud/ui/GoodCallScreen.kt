package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.LimitKind
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.SiteStore
import com.paraglidingatlas.garud.game.CallStore
import com.paraglidingatlas.garud.game.Calls
import com.paraglidingatlas.garud.game.GameSync
import com.paraglidingatlas.garud.game.GoodCall
import com.paraglidingatlas.garud.game.Judge
import com.paraglidingatlas.garud.game.JudgeSync
import com.paraglidingatlas.garud.game.LimitsHistoryStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.UUID
import com.paraglidingatlas.garud.l10n.tr

// G1, builder D: Good Calls. "I'm not flying today" on go or no-go opens the card; the list is reached from the
// Progress hub. A call is a record: it never says right or wrong, and the look back is learning, never a verdict.

/** The Good Call list; [new]: open with the card for a new call (from the go or no-go screen). */
@Composable
fun GoodCallScreen(new: Boolean, onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by Settings.state.collectAsStateWithLifecycle()
    var calls by remember { mutableStateOf<List<GoodCall>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var adding by rememberSaveable { mutableStateOf(new) }
    LaunchedEffect(reload) {
        calls = withContext(Dispatchers.IO) { CallStore.all(context) }
        // The next evening's look back: one request per due call, off the main thread, never in the air.
        if (reload == 0 && !GameSync.inAir()) {
            val got = withContext(Dispatchers.IO) { runCatching { CallStore.lookBack(context, System.currentTimeMillis()) }.getOrDefault(false) }
            if (got) calls = withContext(Dispatchers.IO) { CallStore.all(context) }
        }
    }
    val near = rememberNearPlaces()
    var deleting by remember { mutableStateOf<GoodCall?>(null) }
    GoodCallContent(calls, prefs, near, adding, { adding = it }, onBack, onSave = { draft, place ->
        scope.launch {
            runCatching { saveCall(context, draft, place, prefs) } // G1 fix X: a disk error never crashes the app
            adding = false
            reload++
        }
    }, onDelete = { deleting = it })
    deleting?.let { d ->
        BentoConfirm(tr("Delete this call?"), tr("The call at {0} on {1} goes from your list.", d.site.ifBlank { tr("this place") }, groundDay(d.t)),
            tr("Delete"), tr("Keep"), onConfirm = {
                deleting = null
                scope.launch { withContext(Dispatchers.IO) { runCatching { CallStore.delete(context, d.id) } }; reload++ } // G1 fix X
            }, onDismiss = { deleting = null })
    }
}

/** The list's layout, apart from loading and saving, so it can be checked without a phone. */
@Composable
fun GoodCallContent(
    calls: List<GoodCall>?, prefs: Prefs, near: List<NearPlace>, adding: Boolean, onAdding: (Boolean) -> Unit, onBack: () -> Unit,
    onSave: (GoodCall, NearPlace?) -> Unit, onDelete: (GoodCall) -> Unit
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Judgement"), tr("Good Calls"), onBack)
        Spacer(Modifier.height(2.dp))
        if (adding) {
            NewCallCard(near, prefs, onCancel = { onAdding(false) }, onSave = onSave)
        } else {
            WidePill(tr("Add a Good Call"), { onAdding(true) })
        }
        Body(tr("A Good Call is a no-go you log with a reason and a place. One a day and three a week count; every call ") +
            tr("stays in your list."), c.mu, 13.sp)
        when {
            calls == null -> Body(tr("Loading…"), c.mu)
            calls.isEmpty() -> BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Body(tr("No calls yet. On the go or no-go screen, \"I'm not flying today\" logs one."), c.tx, 15.sp)
            }
            else -> calls.forEach { call -> CallRow(call, prefs, onDelete = { onDelete(call) }) }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Saves a call: the hour and, from the saved forecast near the place, what it said and whether it was inside the limits. */
private suspend fun saveCall(context: android.content.Context, draft: GoodCall, place: NearPlace?, prefs: Prefs) = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    var call = draft.copy(id = UUID.randomUUID().toString(), t = now, sample = prefs.demo, hour = Calls.callHour(null, now, zone),
        lat = place?.lat, lon = place?.lon, siteId = place?.siteId, groundM = place?.alt?.takeIf { !it.isNaN() })
    if (!prefs.demo && place != null) runCatching {
        val saved = JudgeSync.savedForecasts(context)
        val seen = Judge.pickSeen(saved, place.lat, place.lon, now)
        if (seen != null) {
            val sites = runCatching { SiteStore.load(context)?.sites }.getOrNull().orEmpty()
            val inputs = JudgeSync.Inputs(prefs, LogbookIndex.load(context), sites, LimitsHistoryStore.load(context), saved)
            val ground = place.alt.takeIf { !it.isNaN() } ?: seen.forecast.elevationM
            Calls.ownCall(seen.forecast, ground, PersonalLimits.of(prefs), inputs.gameLimits(now), now, zone)?.let { (own, hour, values) ->
                call = call.copy(own = own, hour = hour, atCall = values, groundM = ground)
            }
        }
    }
    CallStore.add(context, call)
}

/** The short card: site, what I saw, what I decided, what I'll watch next time. */
@Composable
private fun NewCallCard(near: List<NearPlace>, prefs: Prefs, onCancel: () -> Unit, onSave: (GoodCall, NearPlace?) -> Unit) {
    val c = LocalBento.current
    var placeKey by rememberSaveable { mutableStateOf<String?>(null) }
    var other by rememberSaveable { mutableStateOf("") }
    var saw by rememberSaveable { mutableStateOf(listOf<String>()) }
    var sawText by rememberSaveable { mutableStateOf("") }
    var decided by rememberSaveable { mutableStateOf("") }
    var watch by rememberSaveable { mutableStateOf("") }
    val shown = near.take(4)
    val picked = if (other.isNotBlank()) null else shown.firstOrNull { it.key == placeKey } ?: shown.firstOrNull()
    val site = other.trim().ifBlank { picked?.name.orEmpty() }
    val draft = GoodCall("", 0L, site, saw = saw, sawText = sawText.trim(), decided = decided.trim(), watch = watch.trim())
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("I'm not flying today"), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            if (prefs.demo) Body(tr("Demo mode: this call is kept as a sample and never counts."), c.sky, 13.sp, FontWeight.SemiBold)
            Kicker(tr("Where"))
            if (shown.isNotEmpty()) ChipGrid(shown.map { it.name }, 2, { i -> other.isBlank() && shown[i] == picked }) { i ->
                placeKey = shown[i].key; other = ""
            }
            BentoField(tr("Another place"), other, { other = it }, if (shown.isEmpty()) tr("Site name") else tr("Or type a name"), onTile = true)
            Kicker(tr("What I saw"))
            ChipGrid(Calls.SAW, 2, { Calls.SAW[it] in saw }) { i -> val s = Calls.SAW[i]; saw = if (s in saw) saw - s else saw + s }
            BentoField(tr("In my words"), sawText, { sawText = it }, tr("Cycles getting stronger"), onTile = true)
            Kicker(tr("What I decided"))
            ChipGrid(Calls.DECIDED, 2, { Calls.DECIDED[it] == decided }) { i -> decided = Calls.DECIDED[i] }
            BentoField(tr("Or in my words"), decided, { decided = it }, tr("Packed up at 12"), onTile = true)
            BentoField(tr("What I'll watch next time"), watch, { watch = it }, tr("The windsock at the landing"), onTile = true)
            if (!draft.complete) Body(tr("A place and what you saw are needed."), c.mu, 13.sp)
            Pill(tr("Save"), { if (draft.complete) onSave(draft, picked) }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)), strong = draft.complete)
            Pill(tr("Cancel"), onCancel, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        }
    }
}

@Composable
private fun CallRow(call: GoodCall, prefs: Prefs, onDelete: () -> Unit) {
    val c = LocalBento.current
    val zone = remember { ZoneId.systemDefault() }
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(call.site.ifBlank { tr("No place") }, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                    modifier = Modifier.weight(1f))
                if (call.sample) GMark(tr("Sample"), c.mu)
            }
            Kicker(SimpleDateFormat("EEE d MMM yyyy, HH:mm", com.paraglidingatlas.garud.data.Lang.locale).format(Date(call.t)))
            val sawLine = (call.saw + listOfNotNull(call.sawText.takeIf { it.isNotBlank() })).joinToString(", ")
            if (sawLine.isNotBlank()) Body(tr("Saw: {0}", sawLine), c.tx, 14.sp)
            if (call.decided.isNotBlank()) Body(tr("Decided: {0}", call.decided), c.tx, 14.sp)
            if (call.watch.isNotBlank()) Body(tr("Next time: {0}", call.watch), c.tx, 14.sp)
            val hourText = call.hour?.drop(11)?.take(2)?.let { "$it:00" }
            if (call.own && hourText != null) Body(tr("The forecast you had said inside your limits for {0}.", hourText), c.mu, 13.sp)
            LookBack(call, hourText, prefs, zone)
            Spacer(Modifier.height(2.dp))
            Pill(tr("Delete"), onDelete, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        }
    }
}

/** What the forecast said for the call's hour, then and looking back the next evening. Values only, no verdict. */
@Composable
private fun LookBack(call: GoodCall, hourText: String?, prefs: Prefs, zone: ZoneId) {
    val c = LocalBento.current
    if (call.sample || hourText == null || call.lat == null) return
    val after = call.after
    val now = System.currentTimeMillis()
    when {
        after == null && now < Calls.lookBackFromMs(call, zone) ->
            Body(tr("From 18:00 tomorrow: what the forecast said for {0}, looking back.", hourText), c.mu, 13.sp)
        after == null -> if (Calls.lookBackDue(call, now, zone)) Body(tr("The look back needs signal once."), c.mu, 13.sp)
        after.isEmpty() && call.atCall.isEmpty() -> Body(tr("No forecast values for {0}.", hourText), c.mu, 13.sp)
        else -> Column(
            Modifier.fillMaxWidth().background(c.bg, androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Kicker(tr("The forecast for {0}, for learning", hourText))
            Row {
                Spacer(Modifier.weight(1.3f))
                Kicker(tr("At the time"), modifier = Modifier.weight(1f))
                Kicker(tr("Looking back"), modifier = Modifier.weight(1f))
            }
            for (k in LOOK_KINDS) {
                val a = call.atCall[k]
                val b = after[k]
                if (a == null && b == null) continue
                Row {
                    Kicker(if (k == LimitKind.WIND_ALOFT) tr("Wind aloft") else shortLabel(k), modifier = Modifier.weight(1.3f))
                    Text(a?.let { GoNoGo.valueText(k, it, prefs.speed, prefs.alt) } ?: tr("not given"), fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                    Text(b?.let { GoNoGo.valueText(k, it, prefs.speed, prefs.alt) } ?: tr("not given"), fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                }
            }
            Body(tr("A forecast is a model, not the air on the hill. What you saw on the day is the part only you have."), c.mu, 12.sp)
        }
    }
}

private val LOOK_KINDS = listOf(LimitKind.WIND, LimitKind.GUST, LimitKind.WIND_ALOFT, LimitKind.THERMALS, LimitKind.BASE, LimitKind.RAIN)

private fun shortLabel(k: LimitKind) = when (k) {
    LimitKind.WIND -> tr("Wind")
    LimitKind.GUST -> tr("Gusts")
    LimitKind.THERMALS -> tr("Thermals")
    LimitKind.BASE -> tr("Cloud base")
    LimitKind.RAIN -> tr("Rain chance")
    else -> k.label
}

internal fun groundDay(ms: Long): String = SimpleDateFormat("d MMM yyyy", com.paraglidingatlas.garud.data.Lang.locale).format(Date(ms))

/** Go or no-go screen, at the bottom: "I'm not flying today", a plain button with no trophy words. */
@Composable
fun NotFlyingButton(demo: Boolean, onClick: () -> Unit) {
    // G1 review (lead): shown with Show trophies off too. A Good Call is a record; the words never mention trophies.
    // In demo mode it still opens the card; the call is kept as a sample and never counts (the card says so).
    WidePill(tr("I'm not flying today"), onClick)
}

/** Progress hub: the Good Calls row. */
@Composable
fun GoodCallsHubRow(onScreen: (Screen) -> Unit) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    if (!prefs.showTrophies) return
    var n by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) { n = withContext(Dispatchers.IO) { runCatching { CallStore.all(context).count { !it.sample } }.getOrDefault(0) } }
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), onClick = { onScreen(Screen.GoodCall()) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(tr("Good Calls"), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                Kicker(when (val k = n) {
                    null -> tr("No-go days logged with a reason")
                    0 -> tr("None logged yet: a no-go with a reason")
                    1 -> tr("1 logged, with what you saw")
                    else -> tr("{0} logged, with what you saw", k)
                })
            }
            Spacer(Modifier.width(8.dp))
            Text("›", color = c.mu, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
    }
}
