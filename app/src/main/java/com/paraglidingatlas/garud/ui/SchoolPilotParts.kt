package com.paraglidingatlas.garud.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.GuideNote
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.School
import com.paraglidingatlas.garud.data.SchoolState
import com.paraglidingatlas.garud.data.SchoolStore
import com.paraglidingatlas.garud.data.SchoolSync
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.ShareCard
import com.paraglidingatlas.garud.data.SignOff
import com.paraglidingatlas.garud.data.TourSession
import com.paraglidingatlas.garud.data.WebShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 8, 8.3: the pilot's side of the guide dashboard: the choice of what the guide sees (Tour screen), the
 * guide's comments on a flight (debrief), and sign-offs (licence logbook).
 */

/** The page content of a flight on this phone, as the guide gets it: track, heights, climb and the pulse level. */
fun schoolPayload(context: Context, id: String): JSONObject? {
    val f = FlightStore.load(context, id)?.takeIf { it.samples.size >= 2 } ?: return null
    val body = runCatching { loadFlightBody(context, f) }.getOrNull()
    val first = f.samples.first()
    val site = f.notes.site?.takeIf { it.isNotBlank() } ?: ShareCard.siteName(first.lat, first.lon, Places.all.value)
    return WebShare.payload(f, body?.stress, Settings.state.value.pilotName.trim(), site, ShareCard.dateText(f.summary.startMs),
        withPulse = true, sample = false, colourSafe = false)
}

/** On the Tour screen while the pilot is in a group: what the guide sees, with its two switches. */
@Composable
fun SchoolPilotPart(session: TourSession) {
    val context = LocalContext.current
    if (!LocalInspectionMode.current) LaunchedEffect(session.code) {
        withContext(Dispatchers.IO) { SchoolStore.ensureLoaded(context) }
        SchoolSync.poke(context, 500)
    }
    val st by SchoolStore.state.collectAsStateWithLifecycle()
    val note by SchoolSync.note.collectAsStateWithLifecycle()
    val mine = if (st.code == session.code) st else SchoolState()
    SchoolPilotContent(mine, st, note) { flights, ready -> SchoolSync.choose(context, flights, ready) }
}

/** [mine]: the choices for this group. [all]: everything the phone keeps, for the counts. */
@Composable
fun SchoolPilotContent(mine: SchoolState, all: SchoolState, note: String, onChoose: (Boolean, Boolean) -> Unit) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Kicker(tr("What your guide sees"))
            if (!mine.asked) Body(tr("Your guide can comment on your flights and sign skills off if you show them. Both are off until you switch them on."), c.tx, 15.sp)
            Toggle(tr("My flights in this group"),
                if (mine.shareFlights) (if (mine.shared.isEmpty()) tr("On: flights go when the phone has signal") else tr("On: the guide has {0}", mine.shared.size)) else tr("Off"),
                mine.shareFlights) { onChoose(it, mine.shareReady) }
            Toggle(tr("My readiness check"), if (mine.shareReady) tr("On: today's score and focus point") else tr("Off"),
                mine.shareReady) { onChoose(mine.shareFlights, it) }
            Body(tr("A flight goes with its track, heights, climb and your pulse level, to the guide only. Switch it off or leave the group and the guide's copy is removed. Nothing is sent while you fly."), c.mu, 13.sp)
            if (note.isNotBlank()) Body(note, c.orange, 13.sp, FontWeight.Bold)
            if (all.noteCount > 0 || all.signoffs.isNotEmpty()) {
                val parts = listOfNotNull(
                    all.noteCount.takeIf { it > 0 }?.let { if (it == 1) tr("1 comment from a guide, on the flight's debrief") else tr("{0} comments from a guide, on the flights' debriefs", it) },
                    all.signoffs.size.takeIf { it > 0 }?.let { if (it == 1) tr("1 skill signed off, in your licence logbook") else tr("{0} skills signed off, in your licence logbook", it) }
                )
                Body(parts.joinToString(". ") + ".", c.ok, 14.sp, FontWeight.Bold)
            }
        }
    }
}

/** On a flight's debrief: the guide's comments, each opening its moment. Nothing when there are none. */
@Composable
fun GuideNotesSection(flightId: String, startMs: Long, onMoment: (Long) -> Unit) {
    if (LocalInspectionMode.current) return
    val context = LocalContext.current
    LaunchedEffect(flightId) { withContext(Dispatchers.IO) { SchoolStore.ensureLoaded(context) } }
    val st by SchoolStore.state.collectAsStateWithLifecycle()
    val notes = School.ordered(st.notes[flightId].orEmpty())
    if (notes.isNotEmpty()) GuideNotesTile(notes) { tS -> onMoment(startMs + tS * 1000L) }
}

@Composable
fun GuideNotesTile(notes: List<GuideNote>, onMoment: (Int) -> Unit) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Kicker(tr("From your guide"), c.softTx)
            notes.forEach { n ->
                val t = n.tS
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .then(if (t != null) Modifier.clickable(role = Role.Button) { onMoment(t) } else Modifier),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(Modifier.padding(top = 3.dp).size(10.dp).clip(CircleShape).background(c.softTx))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Kicker(if (t != null) tr("At {0} · tap to see the moment", School.clock(t)) else tr("The whole flight"), c.softTx)
                        Body(n.text, c.tx, 15.sp)
                    }
                    if (t != null) Text("›", color = c.softTx, fontSize = 22.sp)
                }
            }
        }
    }
}

/** The sign-offs this phone keeps, newest per skill. */
@Composable
fun rememberSignOffs(): Map<String, SignOff> {
    if (LocalInspectionMode.current) return emptyMap()
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { SchoolStore.ensureLoaded(context) } }
    val st by SchoolStore.state.collectAsStateWithLifecycle()
    return School.bySkill(st.signoffs)
}
