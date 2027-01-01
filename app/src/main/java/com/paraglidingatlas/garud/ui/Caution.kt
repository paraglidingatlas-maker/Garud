package com.paraglidingatlas.garud.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.AirspaceStore
import com.paraglidingatlas.garud.data.CableStore
import com.paraglidingatlas.garud.data.DataAge
import com.paraglidingatlas.garud.data.EmergencyStore
import com.paraglidingatlas.garud.data.OsmSiteStore
import com.paraglidingatlas.garud.l10n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Step 23, second part (1 Jan 2027). The safety notice is shown once; these two pieces say the same thing where it
 * matters. [CautionLine]: one short line on a screen that can mislead. [SavedDataTile]: how old each kind of saved
 * data is for a place, which tells a pilot more than any notice: "Airspace saved 40 days ago".
 */

/** One short caution under a screen's content, with an amber mark so it is not taken for a caption. */
@Composable
fun CautionLine(text: String, modifier: Modifier = Modifier) {
    val c = LocalBento.current
    Row(modifier.fillMaxWidth()) {
        Text("!", color = c.warn, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.width(12.dp))
        Body(text, c.mu, 12.sp)
    }
}

/** One kind of saved data for a place: what it is, how old, and whether that is too old to lean on. */
class SavedLine(val label: String, val text: String, val warn: Boolean)

object SavedData {
    fun line(label: String, savedMs: Long?, nowMs: Long): SavedLine {
        val d = DataAge.days(savedMs, nowMs)
        return SavedLine(label, if (d == null) tr("nothing saved for here") else tr("saved {0}", DataAge.ago(d)), d == null || DataAge.old(d))
    }

    /** What is saved for a place. Reads files: off the main thread. */
    fun lines(c: Context, lat: Double, lon: Double, nowMs: Long = System.currentTimeMillis()): List<SavedLine> = listOf(
        line(tr("Airspace"), AirspaceStore.savedMsNear(c, lat, lon), nowMs),
        line(tr("Cables and power lines"), CableStore.savedMsNear(c, lat, lon), nowMs),
        line(tr("Take-offs and landings"), OsmSiteStore.savedMsNear(c, lat, lon), nowMs),
        line(tr("Roads and huts"), EmergencyStore.savedMsNear(c, lat, lon), nowMs)
    )
}

/** "What Garud has saved for here", each kind with its age; amber when old or missing. */
@Composable
fun SavedDataTile(lines: List<SavedLine>, where: String) {
    if (lines.isEmpty()) return
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Kicker(tr("Saved on this phone for {0}", where))
            for (l in lines) Row {
                Body(l.label, c.tx, 14.sp, FontWeight.Bold)
                Body("  " + l.text, if (l.warn) c.warn else c.mu, 14.sp)
            }
            Body(tr("Older than {0} days, or missing: save the map for the area again before you fly. Even fresh data can be wrong.", DataAge.OLD_DAYS), c.mu, 13.sp)
        }
    }
}

/** The lines for a place, read in the background; empty until read and when [at] is null. */
@Composable
fun rememberSavedLines(at: Pair<Double, Double>?, refresh: Any? = null): List<SavedLine> {
    val context = LocalContext.current
    var lines by remember { mutableStateOf<List<SavedLine>>(emptyList()) }
    val preview = LocalInspectionMode.current
    LaunchedEffect(at, refresh) {
        lines = if (at == null || preview) emptyList() else withContext(Dispatchers.IO) { SavedData.lines(context, at.first, at.second) }
    }
    return lines
}
