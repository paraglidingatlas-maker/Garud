package com.paraglidingatlas.garud.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.AltUnit
import com.paraglidingatlas.garud.data.DistUnit
import com.paraglidingatlas.garud.data.Federation
import com.paraglidingatlas.garud.data.Gear
import com.paraglidingatlas.garud.data.Licence
import com.paraglidingatlas.garud.data.LicenceDoc
import com.paraglidingatlas.garud.data.LicenceFlight
import com.paraglidingatlas.garud.data.LicenceManoeuvre
import com.paraglidingatlas.garud.data.LicenceManoeuvres
import com.paraglidingatlas.garud.data.LicencePdf
import com.paraglidingatlas.garud.data.LicenceSkill
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.XcStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

// Wave 7, 7.4: licence logbook: pilot details, skills with dates, totals from the logbook, and the PDF.

/** The logbook's real flights and the manoeuvre log, read off the main thread. */
class LicenceData(val flights: List<LicenceFlight>, val manoeuvres: List<LicenceManoeuvre>)

/** Reads the logbook, the saved cross-country scores and the manoeuvre log. Blocking: call on IO. */
internal fun loadLicence(context: Context): LicenceData {
    val entries = LogbookIndex.load(context).filter { !it.sample }
    val xc = entries.mapNotNull { e -> runCatching { XcStore.cached(context, e.id)?.best?.km }.getOrNull()?.let { e.id to it } }.toMap()
    val ms = runCatching { LicenceManoeuvres.source.all(context) }.getOrDefault(emptyList())
    return LicenceData(Licence.flights(entries, xc), ms)
}

@Composable
fun LicenceScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by Settings.state.collectAsStateWithLifecycle()
    var data by remember { mutableStateOf<LicenceData?>(null) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { data = withContext(Dispatchers.IO) { runCatching { loadLicence(context) }.getOrDefault(LicenceData(emptyList(), emptyList())) } }
    LicenceContent(
        prefs = prefs, data = data, onBack = onBack, busy = busy, problem = problem,
        onChange = { change -> Settings.update(context, change) },
        onPdf = {
            val d = data
            if (d != null && !busy) {
                busy = true
                problem = null
                scope.launch {
                    val file = withContext(Dispatchers.IO) {
                        runCatching {
                            File(File(context.cacheDir, "share"), "garud-logbook.pdf").also { LicencePdf.write(licenceDoc(prefs, d, System.currentTimeMillis()), it) }
                        }.getOrNull()
                    }
                    busy = false
                    if (file == null) problem = tr("The PDF could not be made. Try again.") else sharePdf(context, file)
                }
            }
        }
    )
}

/** What the PDF shows, from the settings and the logbook. Pure apart from the time. */
fun licenceDoc(p: Prefs, d: LicenceData, nowMs: Long): LicenceDoc {
    val fed = Licence.federation(p.licenceFederation)
    return LicenceDoc(
        pilot = p.pilotName.trim(), federation = fed, level = p.licenceLevel.trim(), number = p.licenceNumber.trim(),
        school = p.licenceSchool.trim(), skills = Licence.skills(fed ?: Federation.OTHER),
        skillDates = Licence.decodeDates(p.licenceSkills), flights = d.flights, totals = Licence.totals(d.flights),
        manoeuvres = Licence.manoeuvreCounts(d.manoeuvres, d.flights),
        miles = p.dist == DistUnit.MI, feet = p.alt == AltUnit.FT, madeMs = nowMs
    )
}

private fun sharePdf(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, tr("Pilot logbook"))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, tr("Share logbook PDF")))
}

/** The layout, apart from storage, so it can be checked without a phone. [data] null while loading. */
@Composable
fun LicenceContent(
    prefs: Prefs, data: LicenceData?, onBack: () -> Unit, onChange: ((Prefs) -> Prefs) -> Unit,
    onPdf: () -> Unit = {}, busy: Boolean = false, problem: String? = null
) {
    val c = LocalBento.current
    val u = Units(prefs)
    val fed = Licence.federation(prefs.licenceFederation)
    val skills = Licence.skills(fed ?: Federation.OTHER)
    val dates = remember(prefs.licenceSkills) { Licence.decodeDates(prefs.licenceSkills) }
    var editing by remember { mutableStateOf<LicenceSkill?>(null) }
    val suggested = remember(data) { data?.let { Licence.suggestedDates(it.manoeuvres, it.flights) } ?: emptyMap() }
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Logbook"), tr("Licence logbook"), onBack)
        Spacer(Modifier.height(2.dp))

        val totals = data?.let { Licence.totals(it.flights) }
        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Kicker(listOfNotNull(fed?.label, prefs.licenceLevel.ifBlank { null }).joinToString(" · ").ifEmpty { tr("Your licence") }, Color(0xFF9BA3AF))
                Big(prefs.pilotName.ifBlank { tr("Your name") }, 28.sp, if (prefs.pilotName.isBlank()) Color(0xFF9BA3AF) else Color.White)
                if (totals == null) Body(tr("Loading…"), Color(0xFFC9CED6), 14.sp)
                else Body(trn(totals.flights, "{0} flight · {1} h airtime · ", "{0} flights · {1} h airtime · ", totals.flights, hm(totals.airtimeS)) +
                    tr("{0} of {1} skills", dates.keys.count { k -> skills.any { it.id == k } }, skills.size), Color(0xFFC9CED6), 14.sp)
            }
        }
        WidePill(if (busy) tr("Making the PDF…") else tr("Make PDF"), onPdf, strong = true)
        problem?.let { Body(it, c.orange, 14.sp, FontWeight.Bold) }
        Body(Licence.PERSONAL_LOG, c.mu, 13.sp)

        LicenceSectionTile(tr("Pilot")) {
            LicenceField(tr("Name"), prefs.pilotName, tr("As on your licence")) { v -> onChange { it.copy(pilotName = v) } }
            Kicker(tr("Federation"))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Federation.entries.forEach { f ->
                    val on = f == fed
                    Text(f.label, color = if (on) Color.White else c.tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) c.orange else c.bg)
                            .clickable(role = Role.Button) { onChange { it.copy(licenceFederation = if (on) "" else f.name) } }
                            .padding(horizontal = 14.dp, vertical = 10.dp))
                }
            }
            fed?.let { Kicker(it.full) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LicenceField(tr("Licence level"), prefs.licenceLevel, (fed ?: Federation.OTHER).levelHint, Modifier.weight(1f)) { v -> onChange { it.copy(licenceLevel = v) } }
                LicenceField(tr("Licence number"), prefs.licenceNumber, tr("Optional"), Modifier.weight(1f)) { v -> onChange { it.copy(licenceNumber = v) } }
            }
            LicenceField(tr("Instructor or school"), prefs.licenceSchool, tr("Optional")) { v -> onChange { it.copy(licenceSchool = v) } }
        }

        LicenceSectionTile(tr("Skills")) {
            Body(tr("Tap a skill to set the date you first did it. Your instructor signs each one on the PDF."), c.mu, 13.sp)
            val signed = rememberSignOffs() // Wave 8, 8.3: signed off by a guide in a tour group
            skills.forEach { s ->
                val d = dates[s.id]
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { editing = s }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.label, color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                    val hint = suggested[s.id]?.takeIf { d == null }
                    Text(d?.let { dayText(it) } ?: hint?.let { tr("Logged {0}", dayText(it)) } ?: tr("Not yet"),
                        color = when { d != null -> c.ok; hint != null -> c.orange; else -> c.mu }, fontSize = 14.sp,
                        fontWeight = FontWeight.Bold, fontFamily = InterTight)
                }
                signed[s.id]?.let { so ->
                    Kicker(signedLine(so), c.ok)
                    if (so.note.isNotBlank()) Body(so.note, c.mu, 13.sp)
                }
            }
            if (fed == null) Kicker(tr("Pick your federation for its list."))
        }

        LicenceSectionTile(tr("Totals")) {
            if (data == null || totals == null) Body(tr("Loading…"), c.mu, 14.sp)
            else if (totals.flights == 0) Body(tr("No flights yet. Sample flights do not count."), c.mu, 14.sp)
            else {
                TotalRow(tr("Flights"), "${totals.flights}")
                TotalRow(tr("Airtime"), "${hm(totals.airtimeS)} h")
                totals.longest?.let { TotalRow(tr("Longest flight"), "${hm(it.airtimeS)} h · ${dayText(it.startMs)}") }
                totals.highest?.let { TotalRow(tr("Highest altitude"), "${u.alt(it.maxAltM.toDouble())} ${u.alt} · ${dayText(it.startMs)}") }
                totals.xcBest?.let {
                    TotalRow(tr("Cross-country distance"), "${u.dist(totals.xcTotalKm * 1000)} ${u.dist}")
                    TotalRow(tr("Best cross-country"), "${u.dist((it.xcKm ?: 0.0) * 1000)} ${u.dist} · ${dayText(it.startMs)}")
                }
                if (totals.firstMs != null && totals.lastMs != null) TotalRow(tr("First and last"), "${dayText(totals.firstMs)} to ${dayText(totals.lastMs)}")
                Kicker(tr("Take-offs by site"))
                totals.sites.take(8).forEach { (s, n) -> TotalRow(s, "$n") }
                if (totals.sites.size > 8) Kicker(tr("and {0} more on the PDF", totals.sites.size - 8))
                val ms = Licence.manoeuvreCounts(data.manoeuvres, data.flights)
                if (ms.isNotEmpty()) {
                    Kicker(tr("Manoeuvres logged"))
                    ms.forEach { (t, n, first) -> TotalRow(t, tr("{0} · first {1}", n, dayText(first))) }
                }
                Body(tr("Real flights only; sample flights are left out. Cross-country distance counts the flights with a score."), c.mu, 12.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    editing?.let { s ->
        SkillDateDialog(s, dates[s.id], suggested[s.id], onDone = { v ->
            editing = null
            onChange { p -> p.copy(licenceSkills = Licence.encodeDates(if (v == null) dates - s.id else dates + (s.id to v))) }
        }, onDismiss = { editing = null })
    }
}

private fun hm(s: Long) = String.format(Locale.UK, "%d:%02d", s / 3600, (s % 3600) / 60)

@Composable
private fun LicenceSectionTile(title: String, content: @Composable () -> Unit) {
    val c = LocalBento.current
    Spacer(Modifier.height(4.dp))
    Text(title, color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) { content() }
}

@Composable
private fun LicenceField(label: String, value: String, hint: String, modifier: Modifier = Modifier, onValue: (String) -> Unit) {
    var text by remember { mutableStateOf(value) }
    BentoField(label, text, { t -> text = t.take(60); onValue(text.trim()) }, hint, modifier = modifier, onTile = true)
}

@Composable
private fun TotalRow(label: String, value: String) {
    val c = LocalBento.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.mu, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(value, color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
    }
}

/** Sets or clears the date a skill was first done. */
@Composable
private fun SkillDateDialog(s: LicenceSkill, value: Long?, suggested: Long?, onDone: (Long?) -> Unit, onDismiss: () -> Unit) {
    val c = LocalBento.current
    var text by remember { mutableStateOf(value?.let { Gear.formatDate(it) } ?: "") }
    val parsed = Gear.parseDate(text)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.bg).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(s.label, color = c.tx, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Body(tr("The date you first did it."), c.mu, 14.sp)
            BentoField(tr("Date"), text, { text = it }, "yyyy-mm-dd", error = text.isNotBlank() && parsed == null)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(tr("Today"), { text = Gear.formatDate(System.currentTimeMillis()) }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                suggested?.let { Pill(tr("Logged {0}", dayText(it)), { text = Gear.formatDate(it) }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp))) }
            }
            Box(
                Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(18.dp)).background(if (parsed != null) c.orange else c.tile)
                    .then(if (parsed != null) Modifier.clickable(role = Role.Button) { onDone(parsed) } else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Text(if (parsed != null) tr("Save") else tr("Type a date to save"), color = if (parsed != null) Color.White else c.mu,
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
            }
            if (value != null) WidePill(tr("Clear the date"), { onDone(null) })
            WidePill(tr("Cancel"), onDismiss)
        }
    }
}

/** Wave 7, 7.4: the Settings section, one call from SettingsScreen. */
@Composable
fun LicenceSection(onLicence: () -> Unit) {
    val c = LocalBento.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val fed = Licence.federation(prefs.licenceFederation)
    Spacer(Modifier.height(4.dp))
    Text(tr("Licence logbook"), color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Body(listOfNotNull(fed?.label, prefs.licenceLevel.ifBlank { null }).joinToString(" · ").ifEmpty { tr("No federation set") }, c.tx, 16.sp, FontWeight.Bold)
        Body(tr("Your federation, licence and skills, the totals from your logbook, and a PDF for your instructor."), c.mu, 13.sp)
        Pill(tr("Open licence logbook"), onLicence, Modifier.fillMaxWidth(), strong = true)
    }
}
