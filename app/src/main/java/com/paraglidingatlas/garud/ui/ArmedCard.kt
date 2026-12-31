package com.paraglidingatlas.garud.ui

import android.content.Context
import android.os.PowerManager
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.record.DemoFlight
import com.paraglidingatlas.garud.record.LiveState
import com.paraglidingatlas.garud.record.RecordingService
import kotlinx.coroutines.delay
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 5, R4: the in-flight screen while armed. Big and plain: armed since when, GPS, "Start now" and a held
 * "Disarm". [nowMs] fixes the clock for screenshots. Wave 5 fix: SOS, as on the in-flight screen ([sosOpen] opens
 * its sheet for checks without a phone).
 */
@Composable
fun ArmedCard(
    live: LiveState, onStartNow: () -> Unit, onDisarm: () -> Unit, nowMs: Long? = null,
    contact: Sos.Contact? = null,
    onSosText: (String) -> Unit = {},
    onSosShare: (String) -> Unit = {},
    onSosCall: () -> Unit = {},
    sosOpen: Boolean = false
) {
    val c = LocalBento.current
    val u = LocalUnits.current
    var sos by remember { mutableStateOf(sosOpen) }
    Box(Modifier.fillMaxSize()) {
    var now by remember { mutableLongStateOf(nowMs ?: System.currentTimeMillis()) }
    if (nowMs == null) LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    Column(
        Modifier.fillMaxSize().background(c.bg).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(16.dp)).background(c.tile).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(c.orange))
                Spacer(Modifier.width(8.dp))
                Text(tr("Armed  {0}", formatDuration(((now - live.armedAtMs) / 1000).coerceAtLeast(0))), color = c.tx, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, fontFamily = InterTight)
            }
            Spacer(Modifier.width(8.dp))
            SosChip { sos = true } // Wave 5 fix: SOS always works
            Spacer(Modifier.weight(1f))
            if (live.demo) {
                Text(
                    tr("Sim"), color = c.sky, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.sky.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        live.problem?.let { ProblemLine(it) }

        BTile(Modifier.fillMaxWidth().weight(1f), bg = c.hero, fg = c.heroTx, pad = 20.dp) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Kicker(tr("Armed"), c.orange)
                Spacer(Modifier.height(6.dp))
                Text(tr("Recording starts at take-off"), color = c.heroTx, fontSize = 36.sp, lineHeight = 38.sp,
                    fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, letterSpacing = (-1).sp)
                Spacer(Modifier.height(12.dp))
                Body(
                    if (live.autoStop) tr("Saves by itself a minute after landing.") else tr("After landing, hold to land and save."),
                    c.heroTx.copy(alpha = 0.8f), 16.sp, FontWeight.SemiBold
                )
                Body(tr("Stops by itself after 4 h without take-off."), c.heroTx.copy(alpha = 0.6f), 14.sp)
                Body(ARM_ON_LAUNCH, c.heroTx.copy(alpha = 0.6f), 14.sp) // Wave 5 fix
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BTile(Modifier.weight(1f).height(96.dp)) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(if (live.hasFix) c.ok else c.warn))
                        Spacer(Modifier.width(6.dp))
                        Kicker(if (live.hasFix) tr("GPS fix") else tr("Waiting for GPS"))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(if (live.hasFix) "${u.alt(live.altM)} ${u.alt}" else "—", color = c.sky, fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
                }
            }
            BTile(Modifier.weight(1f).height(96.dp)) {
                Column {
                    Kicker(tr("Ground speed"))
                    Spacer(Modifier.height(4.dp))
                    Text(if (live.hasFix) "${u.speed(live.speedMs.toDouble())} ${u.speed}" else "—", color = c.tx, fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
                }
            }
        }

        Box(
            Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(20.dp)).background(c.orange)
                .clickable(role = Role.Button, onClick = onStartNow),
            contentAlignment = Alignment.Center
        ) {
            Text(tr("Start now"), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
        }
        HoldButton(tr("Hold to disarm"), onDone = onDisarm)
    }
    if (sos) LiveSosSheet(live, contact, onSosText, onSosShare, onSosCall) { sos = false }
    }
}

/** Wave 5 fix: arming before the cable car or the drive up records the ride; said on the card and by the Arm button. */
val ARM_ON_LAUNCH: String get() = tr("Arm on launch, not before the lift or the drive up.")

/** Wave 5, R3: what is wrong with the recording, as a solid orange line (readable in sun). */
@Composable
fun ProblemLine(text: String) {
    val c = LocalBento.current
    Text(
        text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 2,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.orange)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

/** Wave 5, R3: "Could not start recording: …" when Android refused the last start; nothing otherwise. */
@Composable
fun StartProblemNote() {
    val c = LocalBento.current
    val problem by RecordingService.startProblem.collectAsStateWithLifecycle()
    val p = problem ?: return
    BTile(Modifier.fillMaxWidth().border(2.dp, c.orange, RoundedCornerShape(22.dp))) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(p, color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
            if (p.startsWith(tr("Could not start"))) { // Wave 5 fix: a start tapped while saving needs no advice
                Body(tr("Open Garud and start again. If it happens again, check location and battery saving for Garud."), c.mu, 13.sp)
            }
            Pill("OK", { RecordingService.clearStartProblem() })
        }
    }
}

/** Whether Android lets Garud run with the screen off (battery optimisation off for it). */
fun ignoresBatteryOptimisation(context: Context): Boolean =
    try { context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName) } catch (e: Exception) { false }

/**
 * Wave 5, R3: the "Recording" section of Settings: battery saving state and guide, the pre-flight check and the
 * armed auto stop switches; in demo mode, a simulated flight started armed.
 */
@Composable
fun RecordingSection(prefs: Prefs, onChange: ((Prefs) -> Prefs) -> Unit, onBattery: () -> Unit) {
    val c = LocalBento.current
    val context = LocalContext.current
    val preview = LocalInspectionMode.current
    var ignoring by remember { mutableStateOf(!preview && ignoresBatteryOptimisation(context)) }
    if (!preview) LaunchedEffect(Unit) { while (true) { ignoring = ignoresBatteryOptimisation(context); delay(2000) } }
    Spacer(Modifier.height(4.dp))
    Text(tr("Recording"), color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (ignoring) c.ok else c.warn))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("Battery saving"), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                Kicker(if (ignoring) tr("Off for Garud: recording keeps going with the screen off") else tr("On: Android may stop a recording"))
            }
        }
        Pill(if (ignoring) tr("Battery settings") else tr("Fix battery saving"), onBattery,
            Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)), strong = !ignoring)
        Toggle(tr("Pre-flight check before a flight"), tr("GPS, battery and strap checked before Start"), prefs.preflightCheck) { v ->
            onChange { it.copy(preflightCheck = v) }
        }
        Toggle(tr("Stop by itself after landing when armed"), tr("Saves a minute after landing; a flight started by hand never stops by itself"), prefs.autoStop) { v ->
            onChange { it.copy(autoStop = v) }
        }
        if (prefs.demo) {
            Pill(tr("Simulated flight, armed"), { DemoFlight.start(context, armed = true) },
                Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        }
    }
}
