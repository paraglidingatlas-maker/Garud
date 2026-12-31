package com.paraglidingatlas.garud.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.CrashPhase
import com.paraglidingatlas.garud.data.CrashState
import com.paraglidingatlas.garud.data.Live
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.record.CrashAlarm
import com.paraglidingatlas.garud.record.CrashWatch
import kotlinx.coroutines.delay
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 3, S3 (beta): shown over everything while a crash countdown or alert is on (see MainActivity). During the
 * countdown: a huge number and one huge "I'm OK". After it: where the online alert stands, the SOS text to the
 * contact ready to send (Garud cannot send texts itself), share and call, and "I'm OK". Red only here and on SOS.
 */
@Composable
fun CrashScreen(state: CrashState) {
    val context = LocalContext.current
    val contact by Sos.contact.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Review fix 8: the clock runs only while the screen can be seen.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state.phase, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { now = System.currentTimeMillis(); delay(250) }
        }
    }
    val view = LocalView.current
    DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val sig = state.signal
    val message = remember(sig, state.test) {
        Sos.message(sig?.lat, sig?.lon, sig?.alt, System.currentTimeMillis(), null, test = state.test) +
            tr("\nGarud detected a likely crash.")
    }
    CrashContent(
        state = state, nowMs = now, contactName = contact?.name?.ifBlank { contact?.number },
        onOk = { CrashWatch.imOk(context) },
        onText = { contact?.let { if (!SosActions.text(context, it.number, message)) SosActions.share(context, message) } },
        onShare = { SosActions.share(context, message) },
        onCall = { SosActions.dial(context) }
    )
}

/** The crash screen's layout, apart from the app's state, so it can be checked without a phone. */
@Composable
fun CrashContent(
    state: CrashState, nowMs: Long, contactName: String?,
    onOk: () -> Unit, onText: () -> Unit, onShare: () -> Unit, onCall: () -> Unit
) {
    val white = Color.White
    val faint = Color.White.copy(alpha = 0.82f)
    if (state.phase == CrashPhase.COUNTDOWN) {
        val left = ((state.endMs - nowMs + 999) / 1000).coerceAtLeast(0)
        Column(
            Modifier.fillMaxSize().background(SosRed).padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Heading(state.test)
            Spacer(Modifier.weight(1f))
            Text(left.toString(), color = white, fontSize = 170.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                modifier = Modifier.semantics { contentDescription = tr("{0} seconds to the alert", left) })
            Text(tr("seconds to the alert"), color = faint, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
            Spacer(Modifier.height(14.dp))
            Body(tr("Your phone felt a hard impact and has been still since. If you are fine, tap I'm OK."), white, 17.sp, FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            OkButton(onOk, 170)
        }
        return
    }
    Column(
        Modifier.fillMaxSize().background(SosRed).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Heading(state.test)
        Text(tr("Crash alert"), color = white, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
        Body(CrashWatch.alertLine(state), white, 17.sp, FontWeight.Bold)
        val sig = state.signal
        if (sig?.lat != null && sig.lon != null) {
            Body(String.format(Locale.US, tr("Position %.5f, %.5f"), sig.lat, sig.lon) +
                (sig.alt?.let { ", ${Math.round(it)} m" } ?: ""), faint, 15.sp)
        }
        OkButton(onOk, 120)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (state.test) tr("SOS text (TEST ONLY)") else tr("SOS text"), color = SosRed, fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            if (contactName != null) {
                SosHoldButton(tr("Hold to text {0}", contactName), holdMs = 1500, onDone = onText)
            } else {
                Body(tr("No emergency contact saved. Share the position with any app, or call 112."), Color(0xFF121418), 15.sp, FontWeight.Bold)
            }
            RedOutline(tr("Share position with any app"), onShare)
            RedOutline(tr("Call 112"), onCall)
            Body(tr("Garud cannot send texts by itself: you or a passer-by press send. It does not alert rescue services."),
                Color(0xFF4B5160), 14.sp)
        }
        Body(tr("Beeping every 10 seconds so you can be found, until I'm OK."), faint, 15.sp, FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Heading(test: Boolean) {
    val faint = Color.White.copy(alpha = 0.82f)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (test) tr("TEST: SIMULATED CRASH") else tr("CRASH DETECTED"), color = Color.White, fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
        Kicker(Live.BETA_TEXT, faint)
    }
}

/** One huge white button; a single tap, so a hurt pilot can stop the alarm easily. */
@Composable
private fun OkButton(onOk: () -> Unit, heightDp: Int) {
    Box(
        Modifier.fillMaxWidth().height(heightDp.dp).clip(RoundedCornerShape(34.dp)).background(Color.White)
            .clickable(role = Role.Button, onClick = onOk).semantics { contentDescription = tr("I'm OK") },
        contentAlignment = Alignment.Center
    ) { Text(tr("I'm OK"), color = SosRed, fontSize = 48.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight) }
}

@Composable
private fun RedOutline(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(18.dp)).border(2.dp, SosRed, RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = SosRed, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight) }
}

// ---------- settings section (Wave 3, S3) ----------

/** "Crash detection (beta)" in settings: switch, threshold, countdown, test the alarm, simulate a crash. */
@Composable
fun CrashSettingsSection(prefs: Prefs, onChange: ((Prefs) -> Prefs) -> Unit) {
    val c = LocalBento.current
    val context = LocalContext.current
    // Review fix 14: "I'm OK" from the lock screen is a notification, which Android 13 and later only shows with leave.
    val needsAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    fun notificationsOn() = !needsAsk ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    var notifyOk by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(notificationsOn()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifyOk = it }
    Spacer(Modifier.height(4.dp))
    Text(tr("Crash detection (beta)"), color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("BETA", color = c.orange, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.orange.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 4.dp))
            Spacer(Modifier.width(8.dp))
            Body(Live.BETA_TEXT + ".", c.mu, 13.sp)
        }
        Toggle(tr("Crash detection"),
            if (prefs.crashOn) tr("Alarm after a hard impact and no movement") else tr("Off"),
            prefs.crashOn) { v ->
            onChange { it.copy(crashOn = v) }
            if (v && needsAsk && !notificationsOn()) {
                try { ask.launch(Manifest.permission.POST_NOTIFICATIONS) } catch (_: Exception) {}
            }
        }
        if (prefs.crashOn) {
            Options(tr("Impact"), listOf(3.0, 4.0, 5.0, 6.0), prefs.crashG, { "${it.toInt()} g" }) { g -> onChange { it.copy(crashG = g) } }
            Options(tr("Countdown"), listOf(30, 60, 90, 120), prefs.crashCountdownS, { "$it s" }) { s -> onChange { it.copy(crashCountdownS = s) } }
        }
        Body(tr("After take-off, an impact over {0} g followed by 45 seconds of stillness (within 3 minutes) starts a loud alarm ", prefs.crashG.toInt()) +
            tr("and a {0} second countdown. If you do not tap I'm OK, the alert goes to your live link (when the ", prefs.crashCountdownS) +
            tr("live service is set up), the SOS text to your contact opens ready to send, and the phone beeps every 10 seconds."),
            c.tx, 14.sp)
        Body(tr("It does not call rescue services or send texts by itself. It can miss a crash and can go off by mistake. ") +
            tr("While recording it reads the accelerometer about 50 times a second: a little more battery."), c.mu, 12.sp)
        if (needsAsk) {
            if (prefs.crashOn && !notifyOk) {
                Body(tr("Notifications are off for Garud. I'm OK from the lock screen needs them: allow notifications, or ") +
                    tr("open the app to stop the alarm."), c.orange, 13.sp, FontWeight.Bold)
                Pill(tr("Allow notifications"), { try { ask.launch(Manifest.permission.POST_NOTIFICATIONS) } catch (_: Exception) {} },
                    Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
            } else {
                Body(tr("I'm OK from the lock screen needs notifications on for Garud."), c.mu, 12.sp)
            }
        }
        Pill(tr("Test the alarm"), { CrashAlarm.test(context) }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        Pill(tr("Simulate a crash"), {
            val ok = CrashWatch.simulate(context)
            val text = when {
                ok -> tr("Simulated flight started. The crash comes in about 30 seconds.")
                !prefs.crashOn -> tr("Turn crash detection on first.")
                else -> tr("Not while a flight is recording.")
            }
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        Body(tr("Simulate a crash starts a simulated flight that crashes about half a minute in, so you can see the whole ") +
            tr("chain. The alert is sent as TEST and the SOS text starts with TEST ONLY. Real flights are never simulated."),
            c.mu, 12.sp)
        if (!Live.configured) Body(tr("{0}: the alarm and the SOS text work, no alert goes online.", Live.NOT_SET_UP_TEXT), c.mu, 12.sp)
    }
}

@Composable
private fun <T> Options(label: String, options: List<T>, selected: T, text: (T) -> String, onPick: (T) -> Unit) {
    val c = LocalBento.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Kicker(label)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.bg).padding(3.dp)) {
            options.forEach { o ->
                val on = o == selected
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) c.tx else Color.Transparent)
                        .clickable(role = Role.RadioButton) { onPick(o) }.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) { Text(text(o), color = if (on) c.bg else c.mu, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1) }
            }
        }
    }
}
