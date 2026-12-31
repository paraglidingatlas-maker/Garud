@file:OptIn(ExperimentalFoundationApi::class)

package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.LogbookEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 5, R7: one flight in a list: date, site and wing, then airtime, distance and highest point in the pilot's
 * units, the average pulse when there is one, and Sample or Imported badges. Long-press (or the Edit button when
 * [onEdit] is given) edits the site, wing and notes.
 */
@Composable
fun LogbookRow(entry: LogbookEntry, onClick: () -> Unit, onEdit: (() -> Unit)? = null) {
    val c = LocalBento.current
    val u = LocalUnits.current
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onEdit, onLongClickLabel = if (onEdit != null) tr("Edit") else null)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(rowDate(entry.startMs), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (entry.sample) RowBadge(tr("Sample"), c.sky)
                if (entry.imported) RowBadge(tr("Imported"), c.softTx)
            }
            val where = listOf(entry.site, entry.wing).filter { it.isNotBlank() }.joinToString("  ·  ")
            if (where.isNotEmpty()) Text(where, color = c.tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Kicker(rowNumbers(entry, u))
        }
        entry.avgHr?.let {
            Spacer(Modifier.width(8.dp))
            Text(tr("{0} bpm", it), color = c.pulse, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
        }
        if (onEdit != null) {
            Spacer(Modifier.width(8.dp))
            Text(tr("Edit"), color = c.tx, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.bg).clickable(role = Role.Button, onClick = onEdit)
                    .padding(horizontal = 10.dp, vertical = 6.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text("›", color = c.mu, fontSize = 22.sp)
    }
}

@Composable
private fun RowBadge(text: String, color: Color) {
    Spacer(Modifier.width(8.dp))
    Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 2.dp))
}

/** "1:42 h  ·  23.4 km  ·  2 350 m max", in the pilot's units. */
fun rowNumbers(e: LogbookEntry, u: Units): String =
    String.format(Locale.US, "%d:%02d h", e.airtimeS / 3600, (e.airtimeS % 3600) / 60) +
        tr("  ·  {0} {1}  ·  {2} {3} max", u.dist(e.distanceKm * 1000.0), u.dist, u.alt(e.maxAltM.toDouble()), u.alt)

private fun rowDate(ms: Long): String = SimpleDateFormat("EEE d MMM yyyy, HH:mm", com.paraglidingatlas.garud.data.Lang.locale).format(Date(ms))
