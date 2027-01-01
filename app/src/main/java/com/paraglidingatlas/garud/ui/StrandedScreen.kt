package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.EmCountry
import com.paraglidingatlas.garud.data.EmFix
import com.paraglidingatlas.garud.data.EmergencyPos
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.data.StrandedLogic
import com.paraglidingatlas.garud.data.StrandedState
import com.paraglidingatlas.garud.l10n.tr
import kotlin.math.roundToInt

/**
 * Step 26, stranded mode: black (an OLED screen spends next to nothing on it), three buttons, a plan, then "lock the
 * phone". It replaces the first low-power page.
 */
@Composable
fun StrandedContent(
    state: StrandedState, liveFix: EmFix?, nowMs: Long, battery: Int?, country: EmCountry, contact: Sos.Contact?,
    recording: Boolean = false,
    onCall: (String) -> Unit = {}, onHelp: () -> Unit = {}, onText: () -> Unit = {}, onNewFix: () -> Unit = {},
    onPhoneSaver: () -> Unit = {}, onLeave: () -> Unit = {}
) {
    val ink = Color.White
    val dim = Color(0xFF9A9A9A)
    val red = Color(0xFFFF5A5F)
    @Composable fun outline(text: String, color: Color, big: Boolean = false, onClick: () -> Unit) {
        Box(
            Modifier.fillMaxWidth().height(if (big) 72.dp else 52.dp).clip(RoundedCornerShape(18.dp)).border(2.dp, color, RoundedCornerShape(18.dp))
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center
        ) { Text(text, color = color, fontSize = if (big) 24.sp else 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1) }
    }
    @Composable fun line(text: String, color: Color = ink, size: Int = 16) =
        Text(text, color = color, fontSize = size.sp, lineHeight = (size + 5).sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)

    val fix = state.fix
    Column(
        Modifier.fillMaxSize().background(Color.Black).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        line(tr("Stranded"), dim, 14)
        if (fix != null) {
            Text(EmergencyPos.lat(fix.lat), color = ink, fontSize = 38.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
            Text(EmergencyPos.lon(fix.lon), color = ink, fontSize = 38.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
            line(listOfNotNull(fix.altM?.let { tr("Height {0} m", it.roundToInt()) }, fix.accM?.let { tr("exact to ±{0} m", it.roundToInt()) },
                tr("GPS is off now")).joinToString(" · "), ink, 15)
        } else {
            Text(tr("Finding your position…"), color = ink, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            line(if (liveFix != null) tr("Getting it exact. The GPS switches off once it is.") else tr("Go into the open and hold the phone still. It can take a minute."), dim, 14)
        }
        line(StrandedLogic.batteryLine(state, nowMs, battery), if (battery != null && battery <= 15) red else ink)
        line(tr("Next full hour: {0}", com.paraglidingatlas.garud.data.DueBackLogic.clock(StrandedLogic.nextHour(nowMs))), ink)

        outline(tr("Call {0}", country.main), red, big = true) { onCall(country.main) }
        if (!state.wantHelp) outline(tr("Send \"I need help, here\""), ink, big = true, onClick = onHelp)
        line(StrandedLogic.helpLine(state, contact?.name), if (state.wantHelp && state.sent == null) Color(0xFFFFB020) else dim, 14)
        outline(if (contact != null) tr("Text {0}", contact.name) else tr("Text someone"), ink, onClick = onText)

        if (recording) line(tr("A flight is still being recorded, with the GPS once a second. Stop the recording to save more."), Color(0xFFFFB020), 14)
        for ((i, t) in StrandedLogic.plan().withIndex()) line("${i + 1}. $t", if (i == StrandedLogic.plan().lastIndex) ink else dim, if (i == StrandedLogic.plan().lastIndex) 18 else 14)
        outline(tr("Open the phone's battery saver"), dim, onClick = onPhoneSaver)
        if (fix != null) outline(tr("I have moved: take a new position"), dim, onClick = onNewFix)
        outline(tr("Leave stranded mode"), dim, onClick = onLeave)
    }
}
