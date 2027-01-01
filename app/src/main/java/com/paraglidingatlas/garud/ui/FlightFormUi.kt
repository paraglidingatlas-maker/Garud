package com.paraglidingatlas.garud.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightForm
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.FormLevel
import com.paraglidingatlas.garud.data.FormToday
import com.paraglidingatlas.garud.data.Journal
import com.paraglidingatlas.garud.data.JournalFlight
import com.paraglidingatlas.garud.data.JournalPattern
import com.paraglidingatlas.garud.data.JournalTag
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.ReadinessStore
import com.paraglidingatlas.garud.data.Sharp
import com.paraglidingatlas.garud.data.Sharpness
import com.paraglidingatlas.garud.data.Sharpnesses
import com.paraglidingatlas.garud.l10n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Pack B (chat 34): flight form on screen. Three words and a colour; the number and what moved it on a tap; a flag
 * only when two signs agree; "how sharp" from airtime; the flight journal. The rules are in data/FlightForm.kt. The
 * colours never say "go": the best state is a calm blue, not green.
 */

/** Today's flight form from the saved readiness checks; null without a check today. Read off the main thread. */
@Composable
fun rememberFormToday(): FormToday? {
    val context = LocalContext.current
    val v by produceState<FormToday?>(null) {
        value = withContext(Dispatchers.IO) { runCatching { FlightForm.today(ReadinessStore.load(context), System.currentTimeMillis()) }.getOrNull() }
    }
    return v
}

/** How sharp the pilot is from the logbook's airtime; null until read. */
@Composable
fun rememberSharpness(): Sharpness? {
    val context = LocalContext.current
    val changes by FlightStore.changes.collectAsStateWithLifecycle()
    val v by produceState<Sharpness?>(null, changes) {
        value = withContext(Dispatchers.IO) { runCatching { Sharpnesses.of(LogbookIndex.load(context), System.currentTimeMillis()) }.getOrNull() }
    }
    return v
}

@Composable
fun formColour(level: FormLevel): Color {
    val c = LocalBento.current
    return when (level) { FormLevel.LEARNING -> c.mu; FormLevel.STEADY -> c.sky; FormLevel.ONE_OFF -> c.warn; FormLevel.BELOW -> c.orange }
}

/**
 * The flight form tile. Closed: the words in their colour and one line. A tap opens it: the number, the two or three
 * signs that moved, what can lie behind a flag, and what this is not. [form] null: no check today, with the way in.
 */
@Composable
fun FormCard(form: FormToday?, onCheck: () -> Unit, modifier: Modifier = Modifier, startOpen: Boolean = false) {
    val c = LocalBento.current
    var open by rememberSaveable { mutableStateOf(startOpen) }
    BTile(modifier.fillMaxWidth(), onClick = if (form != null) ({ open = !open }) else null, pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Kicker(tr("Flight form, today"), modifier = Modifier.weight(1f))
                if (form != null) Kicker(if (open) tr("Less") else tr("More"))
            }
            if (form == null) {
                Body(tr("No check today"), c.tx, 15.sp, FontWeight.SemiBold)
                Pill(tr("Readiness check"), onCheck, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                return@Column
            }
            val col = formColour(form.level)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(col))
                Spacer(Modifier.width(10.dp))
                Text(FlightForm.word(form), color = if (form.learning) c.mu else c.tx, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            }
            Body(FlightForm.line(form), if (form.flag) c.tx else c.mu, 14.sp, if (form.flag) FontWeight.SemiBold else FontWeight.Medium)
            if (open) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.ln))
                form.score?.let { Body(tr("The number: {0} of 100. 70 is your usual.", it), c.tx, 14.sp, FontWeight.SemiBold) }
                if (form.moved.isEmpty()) Body(tr("Nothing moved much from your usual."), c.mu, 14.sp)
                else {
                    Kicker(tr("What moved"))
                    form.moved.forEach { m ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(if (m.off) c.warn else if (m.d > 0) c.sky else c.mu))
                            Spacer(Modifier.width(8.dp))
                            Body(m.text, c.tx, 14.sp)
                        }
                    }
                }
                if (form.flag) Body(tr("What can lie behind it: {0}.", FlightForm.causes().joinToString(", ")), c.mu, 13.sp)
                Body(tr("Only ever a caution: it never says go, and it never changes the weather answer. Compared with your own mornings only. Not a medical test."), c.mu, 12.sp)
                Kicker(FlightForm.versionText(form) + " · " + tr("hide it in Settings, Your limits"))
            }
        }
    }
}

/** "How sharp": currency from airtime, in one word and one line. */
@Composable
fun SharpCard(s: Sharpness?, modifier: Modifier = Modifier) {
    val c = LocalBento.current
    if (s == null) return
    val col = when (s.level) { Sharp.CURRENT -> c.sky; Sharp.GETTING_BACK -> c.warn; Sharp.RUSTY -> c.orange; Sharp.NONE -> c.mu }
    BTile(modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Kicker(tr("How sharp, from your airtime"))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(col))
                Spacer(Modifier.width(10.dp))
                Text(Sharpnesses.word(s), color = c.tx, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            }
            Body(Sharpnesses.line(s), c.mu, 14.sp)
            Sharpnesses.bigWeekLine(s)?.let { Body(it, c.tx, 14.sp, FontWeight.SemiBold) }
        }
    }
}

// ---------------------------------------------------------------- the flight journal

object JournalLoad {
    /** Every real flight as the journal reads it. Files: call on IO. */
    fun flights(context: Context): List<JournalFlight> = FlightStore.list(context)
        .filter { !com.paraglidingatlas.garud.data.DemoFlights.isDemo(it.id) }
        .map { s ->
            val n = runCatching { FlightFiles.readNotes(FlightStore.dir(context, s.id)) }.getOrNull()
            JournalFlight(s.startMs, n?.journal, n?.rating?.stress, n?.rating?.confidence, s.durationS)
        }
}

/**
 * Pack B, B5: the journal on the debrief. Yes or no tags for the day; a pattern is shown only after five yes days
 * and five no days, and always as a pattern, never a cause.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalTile(f: Flight) {
    if (LocalInspectionMode.current) return
    val context = LocalContext.current
    val prefs by com.paraglidingatlas.garud.data.Settings.state.collectAsStateWithLifecycle()
    if (!prefs.showForm) return
    val id = f.summary.id
    val scope = rememberCoroutineScope()
    var answers by remember(f) { mutableStateOf(f.notes.journal) }
    var saves by remember(f) { mutableStateOf(0) }
    val patterns by produceState(emptyList<JournalPattern>(), id, saves) {
        value = withContext(Dispatchers.IO) { runCatching { Journal.patterns(JournalLoad.flights(context)) }.getOrDefault(emptyList()) }
    }
    JournalContent(answers, patterns) { next ->
        answers = next
        scope.launch {
            withContext(Dispatchers.IO) { FlightStore.updateNotes(context, id) { it.copy(journal = next) } }
            saves++
        }
    }
}

/** The layout, apart from loading and saving, so it can be checked without a phone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalContent(answers: Set<String>?, patterns: List<JournalPattern>, onSet: (Set<String>?) -> Unit) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Journal"), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                Kicker(if (answers == null) tr("Not filled in") else tr("Saved"))
            }
            Body(tr("Tap what was true of this day. What you leave grey counts as no."), c.mu, 13.sp)
            val yes = answers.orEmpty()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                JournalTag.entries.forEach { t ->
                    val on = t.id in yes
                    Text(t.label, color = if (on) c.bg else c.tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) c.tx else c.bg)
                            .clickable(role = Role.Checkbox) { onSet(if (on) yes - t.id else yes + t.id) }.padding(horizontal = 14.dp, vertical = 9.dp))
                }
            }
            if (answers == null) Pill(tr("None of these: save"), { onSet(emptySet()) }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
            val ready = patterns.filter { it.ready }
            val building = patterns.filter { !it.ready && it.yes > 0 }
            if (ready.isNotEmpty() || building.isNotEmpty()) Box(Modifier.fillMaxWidth().height(1.dp).background(c.ln))
            ready.forEach { p ->
                Kicker(tr("{0}: {1} days against {2}", p.tag.label, p.yes, p.no), c.tx)
                if (p.lines.isEmpty()) Body(tr("No clear difference in your ratings or your airtime."), c.mu, 14.sp)
                else p.lines.forEach { Body(it, c.tx, 14.sp) }
            }
            if (ready.isNotEmpty()) Body(tr("A pattern, not a cause: other things differ between those days too."), c.mu, 12.sp)
            building.take(3).forEach { p -> Kicker(p.tag.label + " · " + Journal.progress(p)) }
        }
    }
}
