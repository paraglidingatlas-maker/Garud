package com.paraglidingatlas.garud.ui

import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.SoundGuard
import com.paraglidingatlas.garud.data.SoundIssue
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.record.VarioSound
import kotlinx.coroutines.delay

// Pack D (chat 33): the screen side of the silent-vario guard.

/** The phone's media volume and its full value, read once a second while shown. */
@Composable
fun rememberMediaVolume(): Pair<Int, Int> {
    val context = LocalContext.current
    val am = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    var now by remember { mutableIntStateOf(am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0) }
    val max = remember { am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0 }
    LaunchedEffect(am) {
        while (true) {
            now = runCatching { am?.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrNull() ?: now
            delay(1_000)
        }
    }
    return now to max
}

/** What stands between the pilot and hearing the vario, or null. */
@Composable
fun rememberSoundIssue(): Triple<SoundIssue?, Int, Int> {
    val on by VarioSound.on.collectAsStateWithLifecycle()
    val (vol, max) = rememberMediaVolume()
    return Triple(SoundGuard.check(on, vol, max), vol, max)
}

/** Puts it right: Garud's sound on, or the media volume up to a level heard in the wind. */
fun fixSound(context: Context, issue: SoundIssue) {
    if (issue == SoundIssue.MUTED_IN_GARUD) { VarioSound.set(context, true); return }
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    // Do-not-disturb can refuse a volume change: then the card stays and the pilot uses the keys.
    runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, SoundGuard.target(am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0) }
}

/** Before take-off on the flight screen: "Vario sound is low", one tap to put it right, one to fly quiet on purpose. */
@Composable
fun SoundGuardCard() {
    val c = LocalBento.current
    val context = LocalContext.current
    val (issue, vol, max) = rememberSoundIssue()
    var quiet by rememberSaveable { mutableStateOf(false) }
    if (issue == null || quiet) return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.pulse).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(SoundGuard.title(issue), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
        Text(SoundGuard.line(issue, vol, max), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(SoundGuard.action(issue), { fixSound(context, issue) }, Modifier.weight(1f), strong = true)
            Pill(tr("Keep it quiet"), { quiet = true }, Modifier.weight(1f).border(1.dp, Color.White, RoundedCornerShape(18.dp)))
        }
    }
}
