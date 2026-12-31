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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.AltUnit
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.LimitKind
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Settings
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** Wave 7, 7.1: the pilot's personal limits, each with its wing-class default and a "set by you" mark. */
@Composable
fun LimitsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    LimitsContent(prefs, onBack) { change -> Settings.update(context, change) }
}

/** One step up or down of a limit, in the pilot's units, back in the stored unit (km/h, m, %). Pure. */
fun limitStep(k: LimitKind, value: Double, up: Boolean, p: Prefs): Double {
    val dir = if (up) 1 else -1
    return when (k) {
        LimitKind.THERMALS -> value.roundToInt() + dir.toDouble()
        LimitKind.RAIN -> ((value / 5).roundToInt() + dir) * 5.0
        LimitKind.BASE -> if (p.alt == AltUnit.FT) (((value * 3.28084) / 100).roundToInt() + dir) * 100 / 3.28084
            else ((value / 50).roundToInt() + dir) * 50.0
        else -> {
            val perKmh = GoNoGo.speedOf(1.0, p.speed)
            ((value * perKmh).roundToInt() + dir) / perKmh
        }
    }.coerceIn(PersonalLimits.RANGES.getValue(k))
}

/** The limits layout, apart from storage, so it can be checked without a phone. */
@Composable
fun LimitsContent(prefs: Prefs, onBack: () -> Unit, onChange: ((Prefs) -> Prefs) -> Unit) {
    val c = LocalBento.current
    val limits = PersonalLimits.of(prefs)
    val defaults = PersonalLimits.defaults(prefs.wing.cert)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader("Go or no-go", tr("Your limits"), onBack)
        Body(tr("The conditions you fly in. Each starts at a default for {0} wings (the class in your wing ", prefs.wing.cert.label) +
            tr("settings); change any to your own. Go or no-go marks an hour red past a limit and yellow within 15% of it."), c.mu, 13.sp)
        for (k in LimitKind.entries) {
            val v = limits[k]
            val mine = k in limits.setByMe
            BTile(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Kicker(k.label + if (k.isMax) tr(", at most") else tr(", at least"))
                            Text(GoNoGo.valueText(k, v, prefs.speed, prefs.alt), color = c.tx, fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                            Kicker(
                                if (mine) tr("Set by you · default {0}", GoNoGo.valueText(k, defaults[k], prefs.speed, prefs.alt))
                                else tr("Default for {0}", prefs.wing.cert.label),
                                if (mine) c.orange else c.mu
                            )
                        }
                        StepButton("−", tr("Lower")) { onChange { p -> PersonalLimits.set(p, k, limitStep(k, PersonalLimits.of(p)[k], false, p)) } }
                        Spacer(Modifier.width(8.dp))
                        StepButton("+", tr("Higher")) { onChange { p -> PersonalLimits.set(p, k, limitStep(k, PersonalLimits.of(p)[k], true, p)) } }
                    }
                    if (mine) Pill(tr("Back to the default"), { onChange { p -> PersonalLimits.set(p, k, null) } },
                        Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                }
            }
        }
        Body(tr("Thermals: none, weak, moderate or strong, the rough guess from the forecast. Cloud base: above take-off."), c.mu, 12.sp)
        if (limits.setByMe.isNotEmpty()) Pill(tr("All back to the {0} defaults", prefs.wing.cert.label), { onChange { PersonalLimits.reset(it) } },
            Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        Body(tr("Beta: a guide, you decide. The defaults are starting points, not advice for you."), c.mu, 12.sp)
        Spacer(Modifier.height(16.dp))
    }
}

/** A round − or + button that shows on a tile: the page colour inside a line (the shared round button is tile on tile). */
@Composable
private fun StepButton(symbol: String, label: String, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(c.bg).border(1.5.dp, c.ln, CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { Text(symbol, color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold) }
}
