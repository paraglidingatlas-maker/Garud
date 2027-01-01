package com.paraglidingatlas.garud.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.paraglidingatlas.garud.l10n.tr

/*
 * The safety notice (owner, 1 Jan 2027, after the one Suunto shows on its map): what Garud shows is an aid from
 * sources nobody has checked on the ground, and the pilot carries the responsibility. Shown once, after the welcome
 * cards, until "I understand" is tapped; it can be read again from Settings. The wording is the project's own and
 * has not been read by a lawyer. A change of substance should raise VERSION so every pilot sees it again.
 */
object SafetyNotice {
    const val VERSION = 1
    private const val KEY = "safety_notice_seen"

    fun seen(context: Context) = context.getSharedPreferences("garud", Context.MODE_PRIVATE).getInt(KEY, 0) >= VERSION

    fun markSeen(context: Context) = context.getSharedPreferences("garud", Context.MODE_PRIVATE).edit().putInt(KEY, VERSION).apply()

    /** The paragraphs, in order. */
    fun text(): List<String> = listOf(
        tr("Garud is an aid. It does not replace your training, your own eyes or your judgement."),
        tr("The map, airspace, terrain, cables, landing fields, forecasts, other aircraft and advice come from sources that nobody at Garud has checked on the ground. They can be wrong, out of date or missing. A phone can also fail, freeze or lose its position in the air."),
        tr("Check airspace and weather from official sources before you fly. If what Garud shows does not match what you see, trust what you see."),
        tr("You fly at your own risk and carry the full responsibility for every decision, on the ground and in the air. Fly safe.")
    )
}

/** [mustAnswer]: the first showing, which closes only on "I understand". */
@Composable
fun SafetyNoticeDialog(mustAnswer: Boolean, onOk: () -> Unit) {
    val c = LocalBento.current
    Dialog(onDismissRequest = { if (!mustAnswer) onOk() }, properties = DialogProperties(dismissOnBackPress = !mustAnswer, dismissOnClickOutside = !mustAnswer)) {
        Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("Before you fly with Garud"), color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (p in SafetyNotice.text()) Body(p, c.tx, 15.sp)
            }
            WidePill(if (mustAnswer) tr("I understand") else tr("Close"), onOk, strong = true)
        }
    }
}
