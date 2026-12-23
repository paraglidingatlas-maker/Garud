package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.record.VoiceFeed
import kotlinx.coroutines.delay

/** The reminder to show at the top of the live screen right now, or null; each one stays for 10 s. */
@Composable
fun rememberReminderBanner(): String? {
    val latest by VoiceFeed.banner.collectAsStateWithLifecycle()
    var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(latest?.id) {
        val b = latest ?: run { shown = null; return@LaunchedEffect }
        shown = b.text
        delay(VoiceFeed.BANNER_MS)
        shown = null
    }
    return shown
}

/** A small strip under the status row: a drinking or fatigue reminder. Two lines at most. */
@Composable
fun ReminderBanner(text: String) {
    val c = LocalBento.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.sky.copy(alpha = 0.16f))
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(c.sky))
        Spacer(Modifier.width(10.dp))
        Text(text, color = c.tx, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
