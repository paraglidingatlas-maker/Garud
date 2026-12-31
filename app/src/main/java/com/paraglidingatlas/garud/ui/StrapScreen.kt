package com.paraglidingatlas.garud.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.paraglidingatlas.garud.data.DemoMode
import com.paraglidingatlas.garud.record.HeartRateMonitor
import com.paraglidingatlas.garud.record.StrapState
import com.paraglidingatlas.garud.l10n.tr

private fun strapPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

private fun Context.hasAll(p: Array<String>) =
    p.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

/** Connecting the chest strap: what state it is in, how to wear it, and one button. */
@Composable
fun StrapScreen(strap: StrapState, hr: Int?, demo: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    var notice by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) { notice = null; HeartRateMonitor.start(context) }
        else notice = tr("Garud needs Bluetooth permission to find a chest strap. Allow “Nearby devices” in the phone's app settings.")
    }
    val demoPulse = if (demo) rememberDemoGround().pulse else null

    StrapContent(
        strap = strap,
        hr = if (demo) demoPulse else hr,
        demo = demo,
        notice = notice,
        onBack = onBack,
        onAction = {
            when (strap) {
                is StrapState.Off, is StrapState.Problem -> {
                    val needed = strapPermissions()
                    if (context.hasAll(needed)) HeartRateMonitor.start(context) else launcher.launch(needed)
                }
                else -> HeartRateMonitor.stop()
            }
        },
        onDemoOff = { DemoMode.set(context, false) }
    )
}

@Composable
fun StrapContent(
    strap: StrapState,
    hr: Int?,
    demo: Boolean,
    notice: String?,
    onBack: () -> Unit,
    onAction: () -> Unit,
    onDemoOff: () -> Unit
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Heart rate"), tr("Chest strap"), onBack)
        Spacer(Modifier.height(2.dp))

        val (title, sub, dot) = when {
            demo -> Triple(tr("Demo strap"), tr("Invented pulse while demo mode is on"), c.ok)
            strap is StrapState.Connected -> Triple(strap.name, tr("Connected · recording every beat"), c.ok)
            strap is StrapState.Searching -> Triple(tr("Looking for your strap"), tr("Keep it on and the phone close"), c.warn)
            strap is StrapState.Problem -> Triple(tr("Not connected"), strap.message, c.pulse)
            else -> Triple(tr("Not connected"), tr("Tap Search when the strap is on"), c.mu)
        }
        val connected = demo || strap is StrapState.Connected

        BTile(Modifier.fillMaxWidth().height(260.dp), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                    Spacer(Modifier.width(8.dp))
                    Kicker(sub, Color(0xFF9BA3AF))
                }
                Spacer(Modifier.height(6.dp))
                Big(title, 30.sp, Color.White)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when {
                        connected -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            ValueUnit(hr?.toString() ?: "—", "bpm", 64.sp, c.pulse, Color(0xFF9BA3AF))
                        }
                        strap is StrapState.Searching -> SearchRings(c.warn)
                        else -> Text("♡", color = Color(0x55FFFFFF), fontSize = 64.sp)
                    }
                }
                if (connected) Ecg(hr, c.pulse, Modifier.fillMaxWidth().height(30.dp))
            }
        }

        if (demo) {
            BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Kicker(tr("Demo mode is on"), c.softTx)
                    Body(tr("The pulse here is invented. Turn demo mode off to connect a real strap."), c.tx, 15.sp)
                    Pill(tr("Turn demo mode off"), onDemoOff, strong = true)
                }
            }
        } else {
            WidePill(
                when (strap) {
                    is StrapState.Connected -> tr("Disconnect")
                    is StrapState.Searching -> tr("Stop searching")
                    is StrapState.Problem -> tr("Try again")
                    else -> tr("Search for strap")
                },
                onAction,
                strong = strap is StrapState.Off || strap is StrapState.Problem
            )
            notice?.let { Body(it, c.orange, 14.sp) }
        }

        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Kicker(tr("Before you connect"))
                Step(1, tr("Wet the two electrode pads on the strap. Dry pads give no signal."))
                Step(2, tr("Wear it snug, just under the chest muscles, logo the right way up."))
                Step(3, tr("Close any other app using the strap, then tap Search. Garud connects to the nearest one."))
            }
        }

        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(tr("What it records"))
                Body(tr("Pulse every second, and the time between each beat. That gives variability, a sign of stress and recovery."), c.tx, 14.sp)
                Body(tr("Works with any standard Bluetooth heart rate strap. For variability, pick one that sends beat-to-beat data, such as a Polar H10."), c.mu, 14.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Step(n: Int, text: String) {
    val c = LocalBento.current
    Row {
        Box(Modifier.size(26.dp).clip(CircleShape).background(c.bg), contentAlignment = Alignment.Center) {
            Text("$n", color = c.tx, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f).padding(top = 3.dp)) { Body(text, c.tx, 15.sp) }
    }
}

@Composable
private fun SearchRings(color: Color) {
    val t by rememberInfiniteTransition(label = "search").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "t"
    )
    Canvas(Modifier.size(120.dp)) {
        val r = size.minDimension / 2
        for (k in 0..2) {
            val p = (t + k / 3f) % 1f
            drawCircle(color.copy(alpha = (1f - p) * 0.8f), r * (0.25f + 0.75f * p), style = Stroke(3.dp.toPx()))
        }
        drawCircle(color, r * 0.14f)
    }
}
