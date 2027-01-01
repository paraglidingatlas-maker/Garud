package com.paraglidingatlas.garud.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.BatteryFlight
import com.paraglidingatlas.garud.data.BatteryHistory
import com.paraglidingatlas.garud.data.BatteryNow
import com.paraglidingatlas.garud.data.BatteryPlan
import com.paraglidingatlas.garud.data.BatteryWatch
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.PureTrack
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.record.BatteryTracker
import com.paraglidingatlas.garud.record.PureTrackFeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

// ---------- Wave 6, 6.5: in flight ----------

/**
 * The battery in the in-flight status row: "62% 4h10" (percent only in glove mode, or before 10 minutes of data).
 * Orange at 20% or less. While low-power mode is offered it reads "Low power?" and a tap turns it on.
 */
@Composable
fun BatteryChip(glove: Boolean, locked: Boolean, compact: Boolean = false) {
    val b by BatteryWatch.state.collectAsStateWithLifecycle()
    val offer by BatteryTracker.offer.collectAsStateWithLifecycle()
    val context = LocalContext.current
    BatteryChipContent(b, offer, glove, locked, compact) { BatteryTracker.acceptOffer(context) }
}

@Composable
fun BatteryChipContent(b: BatteryNow?, offer: Boolean, glove: Boolean, locked: Boolean, compact: Boolean = false, onAccept: () -> Unit) {
    val now = b ?: return
    val c = LocalBento.current
    val low = now.percent <= 20 && !now.charging
    val asking = offer && !now.lowPower
    val text = when {
        asking -> tr("Low power?")
        glove || compact -> "${now.percent}%" + (if (now.charging && !glove) " ⚡" else "") // review fix: percent only on narrow phones
        else -> "${now.percent}%" + (now.hoursLeft?.let { " " + BatteryPlan.hmShort(it) } ?: "") + (if (now.charging) " ⚡" else "")
    }
    val bg = if (asking) c.orange else c.tile
    val ink = if (asking) inkOn(c.orange) else if (low) c.warn else c.tx
    Row(
        Modifier.then(if (glove) Modifier.height(GLOVE_H) else Modifier)
            .clip(RoundedCornerShape(16.dp)).background(bg)
            .then(if (asking && !locked) Modifier.clickable(role = Role.Button, onClick = onAccept) else Modifier)
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = 8.dp)
            .semantics {
                contentDescription = if (asking) tr("Battery may run out. Tap for low-power mode") else
                    tr("Battery {0} percent", now.percent) + (now.hoursLeft?.let { tr(", about {0} left", BatteryPlan.hm(it)) } ?: "") +
                        (if (now.lowPower) tr(", low-power mode on") else "")
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (now.lowPower && !asking) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(c.ok))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = ink, fontSize = if (glove) 18.sp else 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1,
            softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** Low-power mode dims the flight screen while it shows (the phone's brightness comes back after). Draws nothing. */
@Composable
fun LowPowerScreen(alsoWhen: Boolean = false) {
    if (LocalInspectionMode.current) return
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Step 4: also dimmed on a long glide when the pilot asked for that.
    val on = prefs.lowPower || alsoWhen
    DisposableEffect(on) {
        val w = context.findActivity()?.window
        if (!on || w == null) return@DisposableEffect onDispose {}
        val before = w.attributes.screenBrightness
        // Review fix: dim only, never brighten, and leave auto-brightness alone.
        val cr = context.contentResolver
        val auto = try {
            android.provider.Settings.System.getInt(cr, android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE) ==
                android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        } catch (_: Exception) { true }
        val level = try { android.provider.Settings.System.getInt(cr, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f } catch (_: Exception) { null }
        val dim = com.paraglidingatlas.garud.data.BatteryPlan.lowPowerBrightness(before, auto, level, LOW_POWER_BRIGHTNESS)
            ?: return@DisposableEffect onDispose {}
        w.attributes = w.attributes.also { it.screenBrightness = dim }
        onDispose { w.attributes = w.attributes.also { it.screenBrightness = before } }
    }
}

/** Half brightness: still readable in the sun for most phones, a real saving on the biggest power user. */
const val LOW_POWER_BRIGHTNESS = 0.5f

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

// ---------- Wave 6, 6.5: settings and pre-flight ----------

/** What low-power mode changes, said in settings and on the pre-flight check. */
val LOW_POWER_TEXT: String get() = tr("GPS every 2 s instead of every second (the IGC file stays valid), live points every 60 s at least, the map uses only tiles already on the phone, and the flight screen is dimmer. Crash detection keeps working but reacts a little slower.")

/** The usual drain from past flights, read once off the main thread; null before any. */
@Composable
fun rememberBatteryHistory(): List<BatteryFlight>? {
    val context = LocalContext.current
    if (LocalInspectionMode.current) return null
    val v by produceState<List<BatteryFlight>?>(null) { value = withContext(Dispatchers.IO) { BatteryHistory.load(context) } }
    return v
}

/** Settings: "Battery". */
@Composable
fun BatterySection(prefs: Prefs, onChange: ((Prefs) -> Prefs) -> Unit) {
    val c = LocalBento.current
    val history = rememberBatteryHistory()
    SectionC(tr("Battery")) {
        Toggle(tr("Low-power mode"), if (prefs.lowPower) tr("On for every flight until you turn it off") else tr("Off"), prefs.lowPower) { v ->
            onChange { it.copy(lowPower = v) }
        }
        Body(LOW_POWER_TEXT, c.mu, 12.sp)
        val usual = history?.let { BatteryPlan.usualDrain(it, prefs.lowPower) }
        Body(
            if (usual == null) tr("Garud measures the battery in flight and, from your first flight on, says before take-off how long it should last.")
            else trn(history.size, "At your usual rate a full battery lasts about {0} ({1} flight).", "At your usual rate a full battery lasts about {0} ({1} flights).", BatteryPlan.hm(100 / usual), history.size),
            c.tx, 13.sp, FontWeight.SemiBold
        )
        Body(tr("In flight the top row shows the battery and the time left. At 20% and 10% you see and hear it once each. ") +
            tr("If the battery may run out within 2 h or before sunset, Garud offers low-power mode once."), c.mu, 12.sp)
    }
}

// ---------- Wave 6, 6.6: PureTrack ----------

/** Settings: "PureTrack". */
@Composable
fun PureTrackSection(prefs: Prefs, onChange: ((Prefs) -> Prefs) -> Unit) {
    val c = LocalBento.current
    val status by PureTrackFeed.status.collectAsStateWithLifecycle()
    val setUp = PureTrack.configured
    var id by remember { mutableStateOf(prefs.puretrackId) }
    SectionC("PureTrack") {
        Toggle(tr("Send to PureTrack"),
            when { !setUp -> PureTrack.NOT_SET_UP; prefs.puretrackOn -> tr("While a real flight is recorded"); else -> tr("Off") },
            prefs.puretrackOn && setUp) { v ->
            if (!setUp) return@Toggle
            onChange { p -> p.copy(puretrackOn = v, puretrackId = p.puretrackId.ifBlank { PureTrack.newDeviceId() }) }
            if (v && id.isBlank()) id = Settings.state.value.puretrackId
        }
        if (setUp) {
            androidx.compose.runtime.key(prefs.puretrackOn) {
                BentoField(tr("Device id"), id, { t ->
                    id = PureTrack.cleanId(t)
                    onChange { it.copy(puretrackId = id) }
                }, "garud-…", onTile = true)
            }
            Body(tr("Add this id in your PureTrack account (Add tracker) so your flights show under your name. ") +
                tr("Positions go at your live-tracking interval and wait on the phone without signal."), c.mu, 12.sp)
            // Step 15: PureTrack can pass the positions on to the Open Glider Network; only the pilot can switch that on.
            Body(tr("To be seen on the Open Glider Network too, and in the apps that read it: in your PureTrack account open your map marker, then \u201cForward data\u201d, and choose OGN."), c.mu, 12.sp)
            if (prefs.puretrackOn) Body(status.text, if (status.kind == com.paraglidingatlas.garud.record.PureTrackStatus.Kind.REFUSED) c.orange else c.tx, 13.sp, FontWeight.SemiBold)
        } else {
            Body(tr("PureTrack is the live map retrieve teams and competitions watch. It needs a key for the app, which this build does not have yet."), c.mu, 12.sp)
        }
        Body(PureTrack.PRIVACY, c.mu, 12.sp)
    }
}

// ---------- parts ----------

/** The settings section look (as in SettingsScreen). */
@Composable
internal fun SectionC(title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalBento.current
    Spacer(Modifier.height(4.dp))
    Text(title, color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content
    )
}

/** An outlined pill, as the settings screen uses. */
@Composable
internal fun OutlinePill(text: String, onClick: () -> Unit, strong: Boolean = false) {
    Pill(text, onClick, Modifier.fillMaxWidth().border(1.dp, LocalBento.current.ln, RoundedCornerShape(18.dp)), strong = strong)
}
