package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.FeelCheck
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.SelfRating
import com.paraglidingatlas.garud.data.Stress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.paraglidingatlas.garud.l10n.tr

/**
 * "How did it feel?" at the top of the debrief: asked for a flight landed in the last few hours, then
 * the pilot's rating set against the pulse. One call from the debrief.
 */
@Composable
fun FeelCard(flight: Flight, body: FlightBody?, nowMs: Long = System.currentTimeMillis(), onSettled: () -> Unit = {}) {
    val c = LocalBento.current
    val context = LocalContext.current
    val preview = LocalInspectionMode.current
    val scope = rememberCoroutineScope()
    val id = flight.summary.id
    var rating by remember(flight) { mutableStateOf(flight.notes.rating) }
    var skipped by remember(flight) { mutableStateOf(false) }
    var editing by remember(flight) { mutableStateOf(false) }
    val loading = body == null && rating == null // still loading: do not flash the question
    val ask = !loading && FeelCheck.shouldAsk(nowMs, flight.samples.last().t, rating != null, skipped || body?.skipped == true)
    // G1: settled once the question is not (or no longer) asked: rated, skipped, or too long after landing to ask.
    // G1 review: the effect sits before any return, so it runs once loading has finished, with or without a body.
    val settled = !loading && !ask && !editing
    LaunchedEffect(settled) { if (settled) onSettled() }
    if (loading) return

    if (ask || editing) {
        FeelQuestion(rating,
            onSave = { r ->
                rating = r
                editing = false
                if (!preview) scope.launch(Dispatchers.IO) {
                    // Read the notes afresh under the notes lock so voice notes and annotations are kept.
                    FlightStore.updateNotes(context, id) { it.copy(rating = r) }
                }
            },
            onSkip = {
                editing = false
                if (rating == null) {
                    skipped = true
                    if (!preview) scope.launch { withContext(Dispatchers.IO) { runCatching { FlightStore.file(context, id, RATING_SKIPPED_FILE).createNewFile() } } }
                }
            })
        return
    }
    val r = rating ?: return
    val stress = body?.stress
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Kicker(tr("How it felt"), modifier = Modifier.weight(1f))
                Text(tr("Change"), color = c.orange, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { editing = true })
            }
            if (stress != null) {
                Body(FeelCheck.comparison(r.stress, stress.measured, stress.tenseMin), c.tx, 17.sp, FontWeight.Bold)
                Body(FeelCheck.gapText(r.stress, stress.measured), c.mu, 14.sp)
            } else {
                Body(tr("You rated stress {0} of 5. No pulse on this flight to compare with.", r.stress), c.tx, 17.sp, FontWeight.Bold)
            }
            Kicker(tr("Confidence {0} of 5 · fatigue {1} of 5", r.confidence, r.fatigue))
            if (r.text.isNotBlank()) Body("“${r.text}”", c.tx, 14.sp)
            // Over flights: this one (when it has pulse) and the earlier rated real flights.
            val pairs = buildList {
                if (stress != null && !com.paraglidingatlas.garud.data.DemoFlights.isDemo(id)) add(r.stress to stress.measured)
                addAll(body?.pastRatings ?: emptyList())
            }
            val (m, n) = Stress.matching(pairs)
            FeelCheck.matchLine(m, n)?.let { Body(it, c.softTx, 14.sp, FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun FeelQuestion(start: SelfRating?, onSave: (SelfRating) -> Unit, onSkip: () -> Unit) {
    val c = LocalBento.current
    var stress by remember { mutableIntStateOf(start?.stress ?: 0) }
    var confidence by remember { mutableIntStateOf(start?.confidence ?: 0) }
    var fatigue by remember { mutableIntStateOf(start?.fatigue ?: 0) }
    var note by remember { mutableStateOf(start?.text ?: "") }
    val ready = stress > 0 && confidence > 0 && fatigue > 0
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("How did it feel?"), color = c.tx, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Body(tr("Rate it before you look at the numbers. 1 is low, 5 is high."), c.mu, 14.sp)
            Scale(tr("Stress"), stress) { stress = it }
            Scale(tr("Confidence"), confidence) { confidence = it }
            Scale(tr("Fatigue"), fatigue) { fatigue = it }
            BentoField(tr("Note (optional)"), note, { note = it.take(140) }, tr("One line on the flight"), onTile = true)
            Spacer(Modifier.height(2.dp))
            Box(
                Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(18.dp))
                    .background(if (ready) c.orange else c.bg)
                    .then(if (ready) Modifier.clickable(role = Role.Button) { onSave(SelfRating(stress, confidence, fatigue, note.trim())) } else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Text(if (ready) tr("Save") else tr("Pick all three to save"), color = if (ready) Color.White else c.mu,
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
            }
            WidePill(if (start == null) tr("Skip") else tr("Cancel"), onSkip)
        }
    }
}

/** A row of five big buttons, 1 to 5. */
@Composable
private fun Scale(label: String, value: Int, onPick: (Int) -> Unit) {
    val c = LocalBento.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Kicker(label)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (n in 1..5) {
                val on = n == value
                Box(
                    Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(16.dp)).background(if (on) c.orange else c.bg)
                        .clickable(role = Role.Button) { onPick(n) }
                        .semantics { contentDescription = "$label $n of 5" },
                    contentAlignment = Alignment.Center
                ) {
                    Text("$n", color = if (on) Color.White else c.tx, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                }
            }
        }
    }
}
