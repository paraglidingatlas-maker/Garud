package com.paraglidingatlas.garud.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.DayAirs
import com.paraglidingatlas.garud.data.DayPlan
import com.paraglidingatlas.garud.data.FormToday
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.Lang
import com.paraglidingatlas.garud.data.Limits
import com.paraglidingatlas.garud.data.MorningAims
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Sharpness
import com.paraglidingatlas.garud.data.WeatherSaved
import com.paraglidingatlas.garud.l10n.tr
import java.text.SimpleDateFormat
import java.util.Date

/*
 * Pack B (chat 34), B6: the morning flying report. One screen to open each morning: flight form (with last night's
 * sleep among its signs), how sharp from airtime, today's flying at the usual place, and one aim for the day. It is
 * a screen the pilot opens; Garud never sends it as a notification. The weather answer and the flight form sit side
 * by side and neither changes the other.
 */

object MorningStore {
    private fun prefs(context: Context) = context.getSharedPreferences("garud", Context.MODE_PRIVATE)
    fun aim(context: Context, nowMs: Long): String = prefs(context).getString("day_aim", "").orEmpty()
        .takeIf { prefs(context).getString("day_aim_day", "") == MorningAims.dayKey(nowMs) }.orEmpty()
    fun setAim(context: Context, nowMs: Long, aim: String) =
        prefs(context).edit().putString("day_aim", MorningAims.tidy(aim)).putString("day_aim_day", MorningAims.dayKey(nowMs)).apply()
}

@Composable
fun MorningScreen(onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val demo = prefs.demo
    val now = remember { System.currentTimeMillis() }
    val form = rememberFormToday()
    val sharp = rememberSharpness()
    val place = rememberWeatherPlace()
    val (_, weather) = rememberWeather(enabled = !demo && place != null, at = place)
    val shown: WeatherSaved? = if (demo) place?.let { WeatherSaved(it, now, sampleForecast(now)) } else weather.saved
    val limits = PersonalLimits.of(prefs)
    val plan = remember(shown?.fetchedMs, shown?.place?.key, limits) {
        shown?.let { GoNoGo.days(it.forecast, if (demo) 0.0 else it.groundM, limits, now, count = 1) }?.firstOrNull()
    }
    var aim by remember { mutableStateOf(MorningStore.aim(context, now)) }
    // A6: the possible distance of today, as one line under the weather answer.
    val own = rememberOwnPace()
    val units = LocalUnits.current
    val reach = remember(shown?.fetchedMs, shown?.place?.key, plan, limits, own) {
        if (shown != null && plan != null) reachOf(shown, plan, limits, prefs, own, demo)?.let { reachLine(it, units) } else null
    }
    MorningContent(
        reach = reach,
        form = form, sharp = sharp, placeName = shown?.place?.name ?: place?.name, plan = plan,
        weatherNote = when { shown != null -> null; place == null -> tr("No place to judge yet. Set a goal or allow location."); weather.loading -> tr("Loading the forecast…"); else -> weather.problem ?: tr("No forecast yet.") },
        limits = limits, prefs = prefs, nowMs = now, aim = aim,
        onAim = { aim = it.replace('\n', ' ').take(MorningAims.MAX); MorningStore.setAim(context, now, aim) },
        onBack = onBack, onScreen = onScreen
    )
}

/** The layout, apart from loading, so it can be checked without a phone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MorningContent(
    form: FormToday?, sharp: Sharpness?, placeName: String?, plan: DayPlan?, weatherNote: String?, limits: Limits, prefs: Prefs,
    nowMs: Long, aim: String, onAim: (String) -> Unit, onBack: () -> Unit, onScreen: (Screen) -> Unit, reach: String? = null
) {
    val c = LocalBento.current
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(SimpleDateFormat("EEEE d MMMM", Lang.locale).format(Date(nowMs)), tr("Morning report"), onBack)
        Spacer(Modifier.height(2.dp))

        // Today's flying at the usual place: the weather answer, on its own.
        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, onClick = { onScreen(Screen.GoNoGo) }, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(if (placeName != null) tr("Today at {0}", placeName) else tr("Today's flying"), Color(0xFF9BA3AF))
                if (plan == null) Body(weatherNote ?: tr("No forecast yet."), Color.White, 15.sp)
                else {
                    Text(GoNoGo.dayLine(plan, "today"), color = Color.White, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                    remember(plan) { DayAirs.blocker(plan) }?.let { b ->
                        Text(DayAirs.blockerHead(b, plan, true), color = verdictColour(b.reason.verdict), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                        Text(tr("In the way: {0}", GoNoGo.text(b.reason, prefs.speed, prefs.alt)), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
                    }
                    if (reach != null) Text(reach, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
                }
                Kicker(tr("The weather against your limits · tap for go or no-go"), Color(0xFF9BA3AF))
            }
        }

        if (prefs.showForm) {
            FormCard(form, onCheck = { onScreen(Screen.Readiness) })
            SharpCard(sharp)
        } else Body(tr("Flight form is hidden. Turn it on in Settings, Your limits."), c.mu, 13.sp)

        // One aim for the day.
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoField(tr("One aim for today"), aim, onAim, tr("In your own words"), onTile = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MorningAims.offer(if (prefs.showForm) form else null, sharp).forEach { a ->
                        Text(a, color = c.tx, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.bg).clickable(role = Role.Button) { onAim(a) }.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }
        }
        WidePill(tr("Go or no-go"), { onScreen(Screen.GoNoGo) }, strong = true)
        WidePill(tr("Flyable for you"), { onScreen(Screen.Flyable) })
        WidePill(tr("Not flying today: log a Good Call"), { onScreen(Screen.GoodCall(new = true)) })
        Body(tr("You open this yourself: Garud never sends it as a notification. The weather answer and your flight form are shown side by side, and neither changes the other."), c.mu, 12.sp)
        Spacer(Modifier.height(16.dp))
    }
}
