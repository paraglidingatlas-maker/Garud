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
import java.io.File
import java.util.Locale

private fun gearFile(context: Context) = File(context.filesDir, Gear.FILE)

/** The gear log for [wing] as stored, brought up to date with the wing now in settings (and saved if that changed it). */
fun loadGear(context: Context, wing: Wing, nowMs: Long = System.currentTimeMillis()): GearLog {
    val stored = Gear.read(gearFile(context))
    val log = Gear.forWing(stored, wing, nowMs)
    if (log != stored) Gear.write(gearFile(context), log)
    return log
}

/** Wing, harness and reserve: hours from the logbook and when each check is due. */
@Composable
fun GearScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val flights = remember { FlightStore.list(context) }
    var log by remember(prefs.wing) { mutableStateOf(loadGear(context, prefs.wing)) }
    GearContent(prefs.wing, log, flights, System.currentTimeMillis(), onBack) { change ->
        val next = change(log)
        if (next != log) { log = next; Gear.write(gearFile(context), next) }
    }
}

/** The layout, apart from storage, so it can be checked without a phone. */
@Composable
fun GearContent(
    wing: Wing, log: GearLog, flights: List<FlightSummary>, nowMs: Long,
    onBack: () -> Unit, onChange: ((GearLog) -> GearLog) -> Unit
) {
    val c = LocalBento.current
    val due = Gear.allDue(wing, log, flights, nowMs)
    val next = Gear.next(due)
    val hours = Gear.wingHours(wing, log, flights)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader("Logbook", "Gear", onBack)
        Spacer(Modifier.height(2.dp))

        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Kicker("Next check", Color(0xFF9BA3AF))
                if (next == null) {
                    Big("Nothing dated yet", 28.sp, Color.White)
                    Body("Add when the reserve was packed and the last checks below.", Color(0xFFC9CED6), 14.sp)
                } else {
                    Big("${next.item} · ${next.what.lowercase(Locale.UK)}", 28.sp, Color.White)
                    Text(next.text, color = dueColor(next, c, onDark = true), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                }
            }
        }

        // Wing: hours and line check. The wing itself is set in Settings.
        GearSection("Wing", if (wing.generic) "No wing entered yet" else wing.name, due[0]) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Kicker("Hours on this wing")
                    ValueUnit(String.format(Locale.US, "%.1f", hours), "h", 36.sp)
                }
                Kicker(String.format(Locale.US, "%.0f h before Garud + %.1f h logged", wing.hoursOffset, hours - wing.hoursOffset))
            }
            Note("Real flights only; sample and simulated flights are left out. Make, model and hours before Garud are set in Settings.")
            DateSetting("Flying it since (blank: every flight)", log.wingSinceMs) { v -> onChange { it.copy(wingSinceMs = v) } }
            DateSetting("Last line check", log.wingCheckMs, today = "Checked today", nowMs = nowMs) { v -> onChange { it.copy(wingCheckMs = v) } }
            Note("Line check every 100 hours or 2 years, whichever comes first.")
        }

        GearSection("Harness", listOf(log.harnessMake, log.harnessModel).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Harness" }, due[1]) {
            MakeModel(log.harnessMake, log.harnessModel, { t -> onChange { it.copy(harnessMake = t) } }, { t -> onChange { it.copy(harnessModel = t) } })
            DateSetting("Last check", log.harnessCheckMs, today = "Checked today", nowMs = nowMs) { v -> onChange { it.copy(harnessCheckMs = v) } }
            Note("Checked once a year: buckles, stitching, back protector.")
        }

        GearSection("Reserve", listOf(log.reserveMake, log.reserveModel).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Reserve" }, due[2]) {
            MakeModel(log.reserveMake, log.reserveModel, { t -> onChange { it.copy(reserveMake = t) } }, { t -> onChange { it.copy(reserveModel = t) } })
            DateSetting("Date packed", log.reservePackedMs, today = "Packed today", nowMs = nowMs) { v -> onChange { it.copy(reservePackedMs = v) } }
            Kicker("Repack every")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Gear.REPACK_CHOICES.forEach { d ->
                    val on = d == log.repackDays
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) c.orange else c.bg)
                            .clickable(role = Role.RadioButton) { onChange { it.copy(repackDays = d) } }.padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("$d days", color = if (on) Color.White else c.mu, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1) }
                }
            }
        }
        Body("Reminders only. Follow the maker's manual and your packer's advice.", c.mu, 13.sp)
        Spacer(Modifier.height(16.dp))
    }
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
        BentoField("Make", m, { m = it; onMake(it.trim()) }, "e.g. Advance", modifier = Modifier.weight(1f), onTile = true)
        BentoField("Model", n, { n = it; onModel(it.trim()) }, "e.g. Lightness 3", modifier = Modifier.weight(1f), onTile = true)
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

/** The home tile: the next gear check, or a prompt to set the dates. */
@Composable
fun GearHomeTile(modifier: Modifier, onClick: () -> Unit) {
    val c = LocalBento.current
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val next = remember(prefs.wing) {
        runCatching {
            val now = System.currentTimeMillis()
            Gear.next(Gear.allDue(prefs.wing, loadGear(context, prefs.wing, now), FlightStore.list(context), now))
        }.getOrNull()
    }
    GearTileContent(next, modifier, onClick, c)
}

@Composable
fun GearTileContent(next: GearDue?, modifier: Modifier, onClick: () -> Unit, c: BentoColors = LocalBento.current) {
    BTile(modifier, onClick = onClick) {
        Column {
            Kicker("Gear")
            Text(next?.let { "${it.item} ${it.what.lowercase(Locale.UK)}" } ?: "Not set up", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (next != null) c.tx else c.mu)
            Kicker(next?.text ?: "Tap to add dates", next?.let { dueColor(it, c) } ?: c.mu)
        }
    }
}
