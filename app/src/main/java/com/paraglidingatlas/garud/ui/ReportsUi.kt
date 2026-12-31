package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Reports
import kotlinx.coroutines.launch
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 5, R8: shown on home after the app closed unexpectedly, while the pilot has not chosen whether reports are
 * sent. Shows nothing otherwise. The lead places it on the home screen with one line.
 */
@Composable
fun CrashReportCard() {
    val context = LocalContext.current
    val waiting by Reports.waiting.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    if (waiting <= 0) return
    CrashReportCardContent(
        onSendOnce = { scope.launch { Reports.sendNow(context, always = false) } },
        onAlways = { scope.launch { Reports.sendNow(context, always = true) } },
        onDont = { scope.launch { Reports.dontSend(context) } }
    )
}

/** The card's layout, so it can be checked without a phone. */
@Composable
fun CrashReportCardContent(onSendOnce: () -> Unit, onAlways: () -> Unit, onDont: () -> Unit) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Garud closed unexpectedly last time"), color = c.tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Body(tr("Send the report to the developer? It holds what went wrong in the app, the app and Android version and the phone model. No location, names or numbers."), c.tx, 14.sp)
            Pill(tr("Send once"), onSendOnce, Modifier.fillMaxWidth(), strong = true)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(tr("Always send"), onAlways, Modifier.weight(1f).border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                Pill(tr("Don't send"), onDont, Modifier.weight(1f).border(1.dp, c.ln, RoundedCornerShape(18.dp)))
            }
        }
    }
}

/** Wave 5, R8: the Settings section "Crash reports", with "Send feedback". */
@Composable
fun ReportsSection(prefs: Prefs, onChange: ((Prefs) -> Prefs) -> Unit, onFeedback: () -> Unit) {
    val c = LocalBento.current
    Spacer(Modifier.height(4.dp))
    Text(tr("Crash reports"), color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Toggle(
            tr("Send crash reports"),
            when (prefs.reportsChoice) { 1 -> tr("Sent by themselves"); -1 -> tr("Never sent"); else -> tr("Asks after a crash") },
            prefs.reportsChoice == 1
        ) { v -> onChange { it.copy(reportsChoice = if (v) 1 else -1) } }
        Body(tr("A report holds what went wrong in the app, the app and Android version and the phone model. No location, names or numbers."), c.mu, 12.sp)
        Pill(tr("Send feedback"), onFeedback, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
    }
}
