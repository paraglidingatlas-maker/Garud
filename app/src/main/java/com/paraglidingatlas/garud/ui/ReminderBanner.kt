package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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

/**
 * The reminder to show at the top of the live screen right now, or null; each one stays for
 * [VoiceFeed.BANNER_MS] from when it was raised, so one already older (after a rotation or the screen
 * coming back) is not shown again.
 */
@Composable
fun rememberReminderBanner(): String? {
    val latest by VoiceFeed.banner.collectAsStateWithLifecycle()
    var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(latest?.id) {
        val b = latest
        val left = if (b == null) 0L else b.leftMs(System.currentTimeMillis())
        if (b == null || left <= 0) { shown = null; return@LaunchedEffect }
        shown = b.text
        delay(left)
        shown = null
    }
    return shown
}

/** A drinking or fatigue reminder, shown in the status row's slot. Two lines at most. */
@Composable
fun ReminderBanner(text: String, modifier: Modifier = Modifier) {
    val c = LocalBento.current
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(c.sky.copy(alpha = 0.22f))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(c.sky))
        Spacer(Modifier.width(10.dp))
        Text(text, color = c.tx, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
