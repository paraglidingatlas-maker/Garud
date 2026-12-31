package com.paraglidingatlas.garud.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.Reports
import com.paraglidingatlas.garud.data.Scrub
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Sos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 5, R8: feedback to the developer. The pilot writes a message; the app log (this app's own lines only, the
 * last 500, scrubbed like crash reports) is added only when ticked, and shown here before sending.
 */
@Composable
fun FeedbackScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var withLog by rememberSaveable { mutableStateOf(false) }
    var log by remember { mutableStateOf<String?>(null) }
    var state by remember { mutableStateOf(FeedbackState.WRITING) }
    LaunchedEffect(withLog) {
        if (withLog && log == null) log = withContext(Dispatchers.IO) { appLog(context) }
    }
    FeedbackContent(
        withLog = withLog, onWithLog = { withLog = it }, log = log, state = state, canSend = Reports.canSend, onBack = onBack,
        onSend = { text ->
            state = FeedbackState.SENDING
            scope.launch {
                val body = buildString {
                    append(tr("Feedback\nApp: ")).append(Reports.appVersion()).append(tr("\nAndroid: ")).append(Reports.osText())
                    append(tr("\nPhone: ")).append(Reports.deviceText()).append("\n\n")
                    append(Scrub.text(text.trim(), personalNames()))
                    if (withLog && !log.isNullOrBlank()) append(tr("\n\n--- App log ---\n")).append(log)
                }
                state = if (Reports.sendFeedback(context, body)) FeedbackState.SENT else FeedbackState.QUEUED
            }
        }
    )
}

enum class FeedbackState { WRITING, SENDING, SENT, QUEUED }

/** The feedback layout, apart from the log and sending, so it can be checked without a phone. */
@Composable
fun FeedbackContent(
    withLog: Boolean, onWithLog: (Boolean) -> Unit, log: String?, state: FeedbackState, canSend: Boolean,
    onBack: () -> Unit, onSend: (String) -> Unit
) {
    val c = LocalBento.current
    var text by rememberSaveable { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Settings"), tr("Send feedback"), onBack)
        Spacer(Modifier.height(2.dp))
        if (state == FeedbackState.SENT || state == FeedbackState.QUEUED) {
            BTile(Modifier.fillMaxWidth()) {
                Body(if (state == FeedbackState.SENT) tr("Sent. Thank you.") else tr("Saved. It will be sent when Garud can reach the server."), c.tx)
            }
            WidePill(tr("Done"), onBack, strong = true)
            return@Column
        }
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Kicker(tr("Your message"))
                Box(Modifier.fillMaxWidth().heightIn(min = 160.dp).clip(RoundedCornerShape(16.dp)).background(c.bg).padding(14.dp)) {
                    if (text.isEmpty()) Text(tr("What happened, what you expected, or an idea"), color = c.mu.copy(alpha = 0.7f),
                        fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
                    BasicTextField(
                        text, { text = it.take(8000) },
                        textStyle = TextStyle(color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight),
                        cursorBrush = SolidColor(c.orange), modifier = Modifier.fillMaxWidth()
                    )
                }
                Kicker(tr("Leave out names and numbers. Coordinates and phone numbers are removed."))
            }
        }
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Toggle(tr("Include the app log"), if (withLog) tr("Shown below: this is what is sent") else tr("Helps find a fault"), withLog, onWithLog)
                if (withLog) {
                    Box(
                        Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(14.dp)).background(c.bg)
                            .verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(10.dp)
                    ) {
                        Text(log ?: tr("Reading the log…"), color = c.tx, fontSize = 11.sp, lineHeight = 14.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
        if (!canSend) Body(tr("This build cannot send yet: your message is kept on the phone and sent once it can."), c.mu, 13.sp)
        WidePill(if (state == FeedbackState.SENDING) tr("Sending…") else tr("Send"), {
            if (state == FeedbackState.WRITING && text.isNotBlank()) onSend(text)
        }, strong = text.isNotBlank())
        Spacer(Modifier.height(16.dp))
    }
}

/** This app's own log, the last 500 lines, scrubbed. Runs logcat: call on IO. */
private fun appLog(context: Context): String = try {
    val p = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "500", "--pid=${android.os.Process.myPid()}"))
    val out = p.inputStream.bufferedReader().use { it.readText() }
    p.waitFor()
    Scrub.text(out.takeLast(Reports.MAX_TEXT / 2), personalNames()).ifBlank { tr("The log is empty.") }
} catch (e: Exception) {
    tr("The log could not be read.")
}

/**
 * What is taken out of anything sent: names typed into the app, saved places and the goal, sites and notes of the
 * flights the logbook has read. Reads memory only (safe in the crash handler).
 */
internal fun personalNames(): Scrub.Personal {
    val p = Settings.state.value
    val entries = runCatching { com.paraglidingatlas.garud.data.LogbookIndex.cached() }.getOrDefault(emptyList())
    val places = com.paraglidingatlas.garud.data.Places.all.value.map { it.name } +
        listOfNotNull(com.paraglidingatlas.garud.data.Places.goal.value?.name) + entries.map { it.site }
    return Scrub.Personal(
        names = listOfNotNull(p.pilotName, p.retrieveName, Sos.contact.value?.name),
        places = places.filter { it.isNotBlank() },
        notes = entries.map { it.text }.filter { it.isNotBlank() }
    )
}
