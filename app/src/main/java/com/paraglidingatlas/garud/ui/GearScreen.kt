package com.paraglidingatlas.garud.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.FlightSummary
import com.paraglidingatlas.garud.data.Gear
import com.paraglidingatlas.garud.data.GearDue
import com.paraglidingatlas.garud.data.GearLog
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Wing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

private fun gearFile(context: Context) = File(context.filesDir, Gear.FILE)

/** One lock for gear.json writes, so the newest log is always the one left on disk. */
private val gearLock = Any()

/** Wave 5, R6: the stored gear log as it is on disk, for the export zip. Blocking. */
internal fun storedGear(context: Context): GearLog = synchronized(gearLock) { Gear.read(gearFile(context)) }

/** Wave 5, R6: writes a restored gear log, only while the one on disk is still empty. Blocking. True when written. */
internal fun restoreGear(context: Context, log: GearLog): Boolean = synchronized(gearLock) {
    if (!com.paraglidingatlas.garud.data.BackupExtras.isEmpty(Gear.read(gearFile(context)))) return false
    Gear.write(gearFile(context), log)
    true
}

/** What the gear screen and tile show, read from files off the main thread. */
class GearData(
    /** The stored log, with a placeholder-to-named change adopted. */
    val log: GearLog,
    val flights: List<FlightSummary>,
    /** Take-off to landing airtime of the flights that have events. */
    val airtimeS: Map<String, Long>,
    /** True when settings names a different wing than the log: ask whether it is a new wing or a rename. */
    val ask: Boolean,
    /** True when the stored log took the settings wing's name and should be saved. */
    val adopted: Boolean = false,
    /** Imported flights the pilot said count for this wing: counted whatever their date. */
    val counted: Set<String> = emptySet()
)

/** Reads gear.json, the logbook and the flights' events. Blocking: call on [Dispatchers.IO]. */
fun readGear(context: Context, wing: Wing): GearData {
    val stored = Gear.read(gearFile(context))
    // Wave 5, R5: imports the pilot did not count for this wing left out; those counted count whatever their date.
    val (flights, counted) = com.paraglidingatlas.garud.data.ImportStore.forGear(context, FlightStore.list(context), wing)
    val change = Gear.wingChange(stored, wing)
    return GearData(Gear.forWing(stored, wing), flights, FlightStore.airtimes(context, flights),
        ask = change == Gear.WingChange.ASK, adopted = change == Gear.WingChange.ADOPT, counted = counted)
}

/** Saves the log, on [Dispatchers.IO]. */
private suspend fun saveGear(context: Context, log: GearLog) = withContext(Dispatchers.IO) {
    synchronized(gearLock) { Gear.write(gearFile(context), log) }
}

/** Saves the newest log in [latest], read inside the lock, so an older write can never land last. */
private suspend fun saveLatest(context: Context, latest: AtomicReference<GearLog?>) = withContext(Dispatchers.IO) {
    synchronized(gearLock) { latest.get()?.let { Gear.write(gearFile(context), it) } }
}

/** Wing, harness and reserve: hours from the logbook and when each check is due. */
@Composable
fun GearScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<GearData?>(null) }
    LaunchedEffect(prefs.wing) {
        val d = withContext(Dispatchers.IO) { readGear(context, prefs.wing) }
        data = d
        // Placeholder to named wing: the log takes the name (no question needed); saved off the main thread.
        if (d.adopted) saveGear(context, d.log)
    }
    val d = data ?: run { Box(Modifier.fillMaxSize().background(LocalBento.current.bg)); return }
    val latest = remember { AtomicReference<GearLog?>(null) }
    // Changes apply to the newest log (not the one this composition saw); the newest is what gets written.
    fun store(change: (GearData) -> GearData) {
        val cur = data ?: return
        val next = change(cur)
        if (next.log == cur.log && next.ask == cur.ask) return
        data = next
        latest.set(next.log)
        scope.launch { saveLatest(context, latest) }
    }
    GearContent(
        prefs.wing, d.log, d.flights, System.currentTimeMillis(), onBack,
        onChange = { change -> store { GearData(change(it.log), it.flights, it.airtimeS, it.ask, counted = it.counted) } },
        airtimeS = d.airtimeS,
        counted = d.counted,
        askNewWing = d.ask,
        onNewWing = { isNew ->
            val oldName = d.log.wingName
            if (!isNew) scope.launch {
                // A rename: imported flights counted for the old name count for the new one.
                val g = withContext(Dispatchers.IO) {
                    com.paraglidingatlas.garud.data.FlightImport.relabel(com.paraglidingatlas.garud.data.ImportStore.flights(context), oldName, prefs.wing)
                    com.paraglidingatlas.garud.data.ImportStore.forGear(context, FlightStore.list(context), prefs.wing)
                }
                data?.let { cur -> data = GearData(cur.log, g.first, withContext(Dispatchers.IO) { FlightStore.airtimes(context, g.first) }, cur.ask, counted = g.second) }
            }
            store {
                val log = if (isNew) Gear.newWing(it.log, prefs.wing, System.currentTimeMillis()) else Gear.renameWing(it.log, prefs.wing)
                GearData(log, it.flights, it.airtimeS, ask = false, counted = it.counted)
            }
        }
    )
}

/** The layout, apart from storage, so it can be checked without a phone. */
@Composable
fun GearContent(
    wing: Wing, log: GearLog, flights: List<FlightSummary>, nowMs: Long,
    onBack: () -> Unit, onChange: ((GearLog) -> GearLog) -> Unit,
    airtimeS: Map<String, Long> = emptyMap(),
    askNewWing: Boolean = false,
    onNewWing: (Boolean) -> Unit = {},
    counted: Set<String> = emptySet()
) {
    val c = LocalBento.current
    val due = Gear.allDue(wing, log, flights, nowMs, airtimeS, counted)
    val next = Gear.next(due)
    val hours = Gear.wingHours(wing, log, flights, airtimeS, counted)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Logbook"), tr("Gear"), onBack)
        Spacer(Modifier.height(2.dp))
        if (askNewWing) NewWingQuestion(log.wingName, wing.name, onNewWing)

        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Kicker(tr("Next check"), Color(0xFF9BA3AF))
                if (next == null) {
                    Big(tr("Nothing dated yet"), 28.sp, Color.White)
                    Body(tr("Add when the reserve was packed and the last checks below."), Color(0xFFC9CED6), 14.sp)
                } else {
                    Big("${next.item} · ${next.what.lowercase(Locale.UK)}", 28.sp, Color.White)
                    Text(next.text, color = dueColor(next, c, onDark = true), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                }
            }
        }

        // Wing: hours and line check. The wing itself is set in Settings.
        GearSection(tr("Wing"), if (wing.generic) tr("No wing entered yet") else wing.name, due[0]) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Kicker(tr("Hours on this wing"))
                    ValueUnit(String.format(Locale.US, "%.1f", hours), "h", 36.sp)
                }
                Kicker(String.format(Locale.US, tr("%.0f h before Garud + %.1f h logged"), wing.hoursOffset, hours - wing.hoursOffset))
            }
            Note(tr("Real flights only; sample and simulated flights are left out. Make, model and hours before Garud are set in Settings."))
            DateSetting(tr("Flying it since (blank: every flight)"), log.wingSinceMs) { v -> onChange { it.copy(wingSinceMs = v) } }
            DateSetting(tr("Last line check"), log.wingCheckMs, today = tr("Checked today"), nowMs = nowMs) { v -> onChange { it.copy(wingCheckMs = v) } }
            Note(tr("Line check every 100 hours or 2 years, whichever comes first."))
        }

        GearSection(tr("Harness"), listOf(log.harnessMake, log.harnessModel).filter { it.isNotBlank() }.joinToString(" ").ifBlank { tr("Harness") }, due[1]) {
            MakeModel(log.harnessMake, log.harnessModel, { t -> onChange { it.copy(harnessMake = t) } }, { t -> onChange { it.copy(harnessModel = t) } })
            DateSetting(tr("Last check"), log.harnessCheckMs, today = tr("Checked today"), nowMs = nowMs) { v -> onChange { it.copy(harnessCheckMs = v) } }
            Note(tr("Checked once a year: buckles, stitching, back protector."))
        }

        GearSection(tr("Reserve"), listOf(log.reserveMake, log.reserveModel).filter { it.isNotBlank() }.joinToString(" ").ifBlank { tr("Reserve") }, due[2]) {
            MakeModel(log.reserveMake, log.reserveModel, { t -> onChange { it.copy(reserveMake = t) } }, { t -> onChange { it.copy(reserveModel = t) } })
            DateSetting(tr("Date packed"), log.reservePackedMs, today = tr("Packed today"), nowMs = nowMs) { v -> onChange { it.copy(reservePackedMs = v) } }
            Kicker(tr("Repack every"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Gear.REPACK_CHOICES.forEach { d ->
                    val on = d == log.repackDays
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) c.orange else c.bg)
                            .clickable(role = Role.RadioButton) { onChange { it.copy(repackDays = d) } }.padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(tr("{0} days", d), color = if (on) Color.White else c.mu, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1) }
                }
            }
        }
        Body(tr("Reminders only. Follow the maker's manual and your packer's advice."), c.mu, 13.sp)
        Spacer(Modifier.height(16.dp))
    }
}

/** Settings names a different wing than the log counts for: a new wing, or the same one renamed? */
@Composable
private fun NewWingQuestion(was: String, now: String, onAnswer: (Boolean) -> Unit) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), bg = c.orange, fg = Color.White, pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kicker(tr("Wing changed in settings"), Color.White.copy(alpha = 0.85f))
            Big(tr("Is this a new wing?"), 26.sp, Color.White)
            Body(tr("The log counts for {0}. Settings now says {1}.", was, now), Color.White, 14.sp)
            AnswerButton(tr("Yes, start counting from now"), Color.White, c.orange) { onAnswer(true) }
            AnswerButton(tr("No, just rename"), Color.White.copy(alpha = 0.18f), Color.White) { onAnswer(false) }
            Body(tr("Until you answer, hours and the line check stay as they were."), Color.White.copy(alpha = 0.85f), 12.sp)
        }
    }
}

@Composable
private fun AnswerButton(text: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(16.dp)).background(bg)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight) }
}

/** Orange when overdue or within 30 days (or 10 h), green when well ahead, grey when no date is set. */
private fun dueColor(d: GearDue, c: BentoColors, onDark: Boolean = false): Color = when {
    !d.known -> if (onDark) Color(0xFF9BA3AF) else c.mu
    d.overdue || (d.daysLeft != null && d.daysLeft <= 30) || (d.hoursLeft != null && d.hoursLeft <= 10) -> c.orange
    else -> if (onDark) c.lime else c.ok
}

@Composable
private fun GearSection(kind: String, title: String, due: GearDue, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Kicker(kind)
                Text(title, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Kicker(due.what)
                Text(due.text, color = dueColor(due, c), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            }
        }
        content()
    }
}

@Composable
private fun MakeModel(make: String, model: String, onMake: (String) -> Unit, onModel: (String) -> Unit) {
    var m by remember { mutableStateOf(make) }
    var n by remember { mutableStateOf(model) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BentoField(tr("Make"), m, { m = it; onMake(it.trim()) }, tr("e.g. Advance"), modifier = Modifier.weight(1f), onTile = true)
        BentoField(tr("Model"), n, { n = it; onModel(it.trim()) }, tr("e.g. Lightness 3"), modifier = Modifier.weight(1f), onTile = true)
    }
}

/** A date box (2026-11-03 or 3.11.2026) that saves when it reads as a date; blank saves none. */
@Composable
private fun DateSetting(label: String, value: Long?, today: String? = null, nowMs: Long = 0, onValue: (Long?) -> Unit) {
    var text by remember { mutableStateOf(value?.let { Gear.formatDate(it) } ?: "") }
    val ok = text.isBlank() || Gear.parseDate(text) != null
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BentoField(label, text, { t ->
            text = t
            if (t.isBlank()) onValue(null) else Gear.parseDate(t)?.let(onValue)
        }, "yyyy-mm-dd", modifier = Modifier.weight(1f), onTile = true, error = !ok)
        if (today != null) Pill(today, {
            val d = Gear.parseDate(Gear.formatDate(nowMs)) ?: nowMs
            text = Gear.formatDate(d); onValue(d)
        }, Modifier.height(50.dp).border(1.dp, LocalBento.current.ln, RoundedCornerShape(18.dp)))
    }
}

@Composable
private fun Note(text: String) = Body(text, LocalBento.current.mu, 12.sp)

/** The home tile: the next gear check, or a prompt to set the dates. Files read off the main thread. */
@Composable
fun GearHomeTile(modifier: Modifier, onClick: () -> Unit) {
    val c = LocalBento.current
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    var state by remember { mutableStateOf<Pair<GearDue?, Boolean>?>(null) }
    LaunchedEffect(prefs.wing) {
        state = withContext(Dispatchers.IO) {
            runCatching {
                val now = System.currentTimeMillis()
                val d = readGear(context, prefs.wing)
                Gear.next(Gear.allDue(prefs.wing, d.log, d.flights, now, d.airtimeS, d.counted)) to d.ask
            }.getOrNull()
        }
    }
    GearTileContent(state?.first, modifier, onClick, c, askNewWing = state?.second == true)
}

@Composable
fun GearTileContent(next: GearDue?, modifier: Modifier, onClick: () -> Unit, c: BentoColors = LocalBento.current, askNewWing: Boolean = false) {
    BTile(modifier, onClick = onClick) {
        Column {
            Kicker(tr("Gear"))
            if (askNewWing) {
                Text(tr("New wing?"), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1, color = c.tx)
                Kicker(tr("Tap to say"), c.orange)
                return@Column
            }
            Text(next?.let { "${it.item} ${it.what.lowercase(Locale.UK)}" } ?: tr("Not set up"), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (next != null) c.tx else c.mu)
            Kicker(next?.text ?: tr("Tap to add dates"), next?.let { dueColor(it, c) } ?: c.mu)
        }
    }
}
