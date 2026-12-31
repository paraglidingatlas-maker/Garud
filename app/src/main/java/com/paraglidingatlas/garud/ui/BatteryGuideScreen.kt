package com.paraglidingatlas.garud.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings as AndroidSettings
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 5, R3: how to stop Android from closing Garud during a flight with the screen off. Plain steps for
 * Samsung and for other phones, buttons to the right settings pages, and the current state.
 * Garud never asks Android for the exemption itself (Play policy): the pilot sets it.
 */
@Composable
fun BatteryGuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var ignoring by remember { mutableStateOf(ignoresBatteryOptimisation(context)) }
    LaunchedEffect(Unit) { while (true) { ignoring = ignoresBatteryOptimisation(context); delay(1000) } }
    BatteryGuideContent(
        ignoring = ignoring, onBack = onBack,
        onBatterySettings = { openBatterySettings(context) },
        onAppInfo = { Perms.openAppSettings(context) }
    )
}

/** Opens the phone's battery optimisation list, or Garud's app info where a phone has no such list. */
fun openBatterySettings(context: Context) {
    val list = Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(list) }.isFailure) Perms.openAppSettings(context)
}

/** The battery guide's layout, so it can be checked without a phone. */
@Composable
fun BatteryGuideContent(ignoring: Boolean, onBack: () -> Unit = {}, onBatterySettings: () -> Unit = {}, onAppInfo: () -> Unit = {}) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Recording"), tr("Battery saving"), onBack)
        BTile(Modifier.fillMaxWidth(), bg = if (ignoring) c.soft else c.tile) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(if (ignoring) c.ok else c.warn))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(if (ignoring) tr("Set: Garud may run with the screen off") else tr("Not set yet"),
                        color = if (ignoring) c.softTx else c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                    Body(
                        if (ignoring) tr("Android should not stop a recording to save battery.")
                        else tr("Android may stop a long recording with the screen off. A stopped recording is picked back up when you open Garud, with a gap."),
                        c.mu, 13.sp
                    )
                }
            }
        }
        Steps(tr("Samsung"), listOf(
            tr("Settings > Battery > Background usage limits > Never sleeping apps: add Garud."),
            "Then Settings > Apps > Garud > Battery: choose Unrestricted."
        ))
        Steps(tr("Other phones"), listOf(
            "Settings > Apps > Garud > Battery: choose Unrestricted (or Don't optimise).",
            tr("Some phones call it App battery usage or Battery optimisation; the choice is the same.")
        ))
        Spacer(Modifier.height(2.dp))
        WidePill(tr("Open battery settings"), onBatterySettings, strong = !ignoring)
        WidePill(tr("Open Garud's app info"), onAppInfo)
        Body(tr("Garud uses the battery only while recording or armed."), c.mu, 12.sp)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Steps(title: String, steps: List<String>) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = c.tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            steps.forEachIndexed { i, s ->
                Row {
                    Text("${i + 1}", color = c.orange, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                        modifier = Modifier.width(22.dp))
                    Body(s, c.tx, 15.sp)
                }
            }
        }
    }
}
