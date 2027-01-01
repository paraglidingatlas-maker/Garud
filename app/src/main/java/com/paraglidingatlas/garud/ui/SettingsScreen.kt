package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.AltUnit
import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.ClimbUnit
import com.paraglidingatlas.garud.data.DistUnit
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.data.SpeedUnit
import com.paraglidingatlas.garud.data.Wing
import com.paraglidingatlas.garud.record.Speech
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

@Composable
fun SettingsScreen(
    onBack: () -> Unit, onGear: () -> Unit = {},
    // Wave 5: battery guide (R3), import (R5), backup (R6), feedback (R8), welcome cards again (R1)
    onBattery: () -> Unit = {}, onImport: () -> Unit = {}, onBackup: () -> Unit = {}, onAccount: () -> Unit = {}, onFeedback: () -> Unit = {},
    onWelcome: () -> Unit = {},
    // Wave 6: Bluetooth vario (6.1), altimeter (6.4), flight pages (6.3), watch or ring (6.7); Wave 7: limits (7.1), licence (7.4)
    onExtVario: () -> Unit = {}, onAltimeter: () -> Unit = {}, onFlightPages: () -> Unit = {}, onHealthLink: () -> Unit = {},
    onLimits: () -> Unit = {}, onLicence: () -> Unit = {},
    onGameCheck: () -> Unit = {}, // G0
    onFeatures: () -> Unit = {} // G1 review
) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val sos by Sos.contact.collectAsStateWithLifecycle()
    val voiceUnavailable by Speech.unavailable.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var logbook by remember { mutableIntStateOf(0) }
    // docs/specs/demo.md: the demo flights are added in the background; the button shows how far it is.
    val adding by com.paraglidingatlas.garud.data.DemoLibrary.progress.collectAsStateWithLifecycle()
    val hasSamples = remember(logbook, adding == null) { FlightStore.hasDemos(context) }
    SettingsContent(
        prefs = prefs,
        onChange = { change -> Settings.update(context, change) },
        onBack = onBack,
        sosContact = sos,
        hasSamples = hasSamples,
        busy = busy,
        adding = adding?.let { tr("Adding demo flights: {0} of {1}", it.done, it.total) },
        onSamples = {
            if (!busy && adding == null) {
                if (!hasSamples) com.paraglidingatlas.garud.data.DemoLibrary.add(context) { com.paraglidingatlas.garud.game.GameSync.inAir() }
                else {
                    busy = true
                    scope.launch {
                        withContext(Dispatchers.IO) { com.paraglidingatlas.garud.data.DemoLibrary.remove(context) }
                        busy = false
                        logbook++
                    }
                }
            }
        },
        onTestVoice = { Speech.test(context) },
        voiceUnavailable = voiceUnavailable,
        onGear = onGear,
        onWelcome = onWelcome, // Wave 5, R1
        onBattery = onBattery, // Wave 5, R3
        onImport = onImport, onBackup = onBackup, // Wave 5, R5 and R6
        onAccount = onAccount, // Wave 8, 8.4
        onFeedback = onFeedback, // Wave 5, R8
        onFlightPages = onFlightPages, // Wave 6, 6.3
        onLimits = onLimits, // Wave 7, 7.1
        onLicence = onLicence, // Wave 7, 7.4
        onExtVario = onExtVario, onAltimeter = onAltimeter, // Wave 6, 6.1 and 6.4
        onHealthLink = onHealthLink, // Wave 6, 6.7
        onGameCheck = onGameCheck, // G0
        onFeatures = onFeatures // G1 review
    )
}

/** The settings layout, apart from storage, so it can be checked without a phone. */
@Composable
fun SettingsContent(
    prefs: Prefs,
    onChange: ((Prefs) -> Prefs) -> Unit,
    onBack: () -> Unit,
    sosContact: Sos.Contact? = null,
    hasSamples: Boolean = true,
    busy: Boolean = false,
    /** The progress line while the demo flights are being added, else null. */
    adding: String? = null,
    onSamples: () -> Unit = {},
    onTestVoice: () -> Unit = {},
    /** The phone's text-to-speech engine would not start. */
    voiceUnavailable: Boolean = false,
    onGear: () -> Unit = {},
    onBattery: () -> Unit = {}, // Wave 5, R3
    onImport: () -> Unit = {}, onBackup: () -> Unit = {}, // Wave 5, R5 and R6
    onAccount: () -> Unit = {}, // Wave 8, 8.4
    onFlightPages: () -> Unit = {}, // Wave 6, 6.3
    onFeedback: () -> Unit = {}, // Wave 5, R8
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    onWelcome: () -> Unit = {}, // Wave 5, R1
    onLimits: () -> Unit = {}, // Wave 7, 7.1
    onLicence: () -> Unit = {}, // Wave 7, 7.4
    onExtVario: () -> Unit = {}, onAltimeter: () -> Unit = {}, // Wave 6, 6.1 and 6.4
    onHealthLink: () -> Unit = {}, // Wave 6, 6.7
    onGameCheck: () -> Unit = {}, // G0
    onFeatures: () -> Unit = {} // G1 review
) {
    val c = LocalBento.current
    val u = Units(prefs)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Garud"), tr("Settings"), onBack)
        Spacer(Modifier.height(2.dp))

        // Starter Garud: "Your flying" leads, and a student or new pilot sees the basic settings first. The rest is
        // one press away ("More settings") and is always shown to everyone else.
        val starter = com.paraglidingatlas.garud.data.Starter.isStarter(prefs.pilotLevel)
        var more by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        val all = !starter || more
        val levels = listOf("" to tr("Auto"), "student" to tr("Student"), "new" to tr("New"), "club" to tr("Club"), "xc" to "XC", "comp" to tr("Comp"))
        Section(tr("Your flying")) {
            Choice(tr("How you fly"), levels.map { it.second }, levels.indexOfFirst { it.first == prefs.pilotLevel }.coerceAtLeast(0), perRow = 3) { i ->
                onChange { it.copy(pilotLevel = levels[i].first) }
            }
            Note(tr("Student and New start with a short home screen, one simple flight page and the basic settings. ") +
                tr("Comp starts with the competition flight pages. The others start with everything. A home screen or flight pages you have arranged yourself are kept. ") +
                tr("Auto: cross-country pilot at 90 flights and 20 hours in your logbook, else new pilot, with the full app."))
        }

        if (all) WingSection(prefs, u, onChange)
        Pill(tr("Gear log: wing hours, line check, reserve repack"), onGear, Modifier.fillMaxWidth())
        LimitsSettingsSection(prefs, onLimits, onChange) // Wave 7, 7.1; pack B: the flight form switch

        Section(tr("Pilot")) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(tr("Body weight, kg"), prefs.bodyKg, { v -> v?.let { w -> onChange { it.copy(bodyKg = w) } } },
                    0, 30.0..200.0, Modifier.weight(1f), allowEmpty = false)
                NumberField(tr("Born (year)"), prefs.birthYear?.toDouble(), { v -> onChange { it.copy(birthYear = v?.toInt()) } },
                    0, 1920.0..2020.0, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(tr("Resting pulse, bpm"), prefs.restingHr?.toDouble(), { v -> onChange { it.copy(restingHr = v?.toInt()) } },
                    0, 30.0..120.0, Modifier.weight(1f))
                NumberField(tr("Highest pulse, bpm"), prefs.maxHr?.toDouble(), { v -> onChange { it.copy(maxHr = v?.toInt()) } },
                    0, 120.0..230.0, Modifier.weight(1f))
            }
            Note(tr("Pulse values are optional. They help compare a flight with your own body."))
        }

        LanguageSection() // Wave 8, 8.6
        // The safety notice, to read again (ui/SafetyNotice.kt).
        var safety by remember { mutableStateOf(false) }
        Section(tr("Safety notice")) {
            WidePill(tr("Read the safety notice"), { safety = true })
        }
        if (safety) SafetyNoticeDialog(mustAnswer = false) { safety = false }

        Section(tr("Units")) {
            Choice(tr("Height"), AltUnit.entries.map { it.label }, prefs.alt.ordinal) { i -> onChange { it.copy(alt = AltUnit.entries[i]) } }
            Choice(tr("Climb"), listOf("m/s", tr("ft/min ×100")), prefs.climb.ordinal) { i -> onChange { it.copy(climb = ClimbUnit.entries[i]) } }
            Choice(tr("Speed"), SpeedUnit.entries.map { it.label }, prefs.speed.ordinal) { i -> onChange { it.copy(speed = SpeedUnit.entries[i]) } }
            Choice(tr("Distance"), DistUnit.entries.map { it.label }, prefs.dist.ordinal) { i -> onChange { it.copy(dist = DistUnit.entries[i]) } }
        }

        Section(tr("Sound and voice")) {
            Toggle(tr("Vario sound"), tr("Beeps in lift, low tone in strong sink"), prefs.varioSound) { v -> onChange { it.copy(varioSound = v) } }
            if (prefs.varioSound) {
                // Step 2: three sounds to choose from; picking one plays it.
                val styles = com.paraglidingatlas.garud.record.VarioTone.Style.entries
                Choice(tr("Vario tone"), listOf(tr("Classic"), tr("Soft"), tr("Sharp")), styles.indexOfFirst { it.id == prefs.varioStyle }.coerceAtLeast(0)) { i ->
                    onChange { it.copy(varioStyle = styles[i].id) }
                    com.paraglidingatlas.garud.record.VarioSound.preview()
                }
                Toggle(tr("Near a thermal"), tr("Two quiet ticks a second when you glide through rising air"), prefs.nearThermal) { v -> onChange { it.copy(nearThermal = v) }; if (v) com.paraglidingatlas.garud.record.VarioSound.previewNear() } // Pack D: hear it when switched on
            }
            Toggle(tr("Voice"), if (prefs.voice) tr("On. Take-off and landing for now") else tr("Off. Nothing is spoken in flight"), prefs.voice) { v -> onChange { it.copy(voice = v) } }
            if (prefs.voice) {
                Choice(tr("Every"), Prefs.VOICE_INTERVALS.map { "$it min" }, Prefs.VOICE_INTERVALS.indexOf(prefs.voiceEveryMin)) { i ->
                    onChange { it.copy(voiceEveryMin = Prefs.VOICE_INTERVALS[i]) }
                }
                Kicker(tr("What to say"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(tr("Altitude"), prefs.sayAltitude, Modifier.weight(1f)) { onChange { it.copy(sayAltitude = !it.sayAltitude) } }
                    Chip(tr("Climb"), prefs.sayClimb, Modifier.weight(1f)) { onChange { it.copy(sayClimb = !it.sayClimb) } }
                    Chip(tr("Goal"), prefs.sayGoal, Modifier.weight(1f)) { onChange { it.copy(sayGoal = !it.sayGoal) } }
                    Chip(tr("Wind"), prefs.sayWind, Modifier.weight(1f)) { onChange { it.copy(sayWind = !it.sayWind) } }
                }
                // Wave 4, I4-score
                Toggle(tr("Cross-country score"), if (prefs.sayScore) tr("Adds \"Score 23 kilometres\", an estimate") else tr("Off"), prefs.sayScore) { v -> onChange { it.copy(sayScore = v) } }
                Toggle(tr("Quiet in strong climbs"), tr("Waits while climbing over +1.5 m/s"), prefs.quietInClimb) { v -> onChange { it.copy(quietInClimb = v) } }
                Toggle(tr("Voice over the vario"), tr("Turns the beeps right down while speaking"), prefs.voiceOverVario) { v -> onChange { it.copy(voiceOverVario = v) } }
            }
            Pill(tr("Test voice"), onTestVoice, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
            if (voiceUnavailable) Body(tr("Voice not available on this phone. Check that a text-to-speech engine is installed in the phone's settings."), c.orange, 13.sp)
            Note(tr("Muted in flight means silent: no beeps and no voice."))
        }

        RecordingSection(prefs, onChange, onBattery) // Wave 5, R3
        if (all) VarioAltimeterSections(prefs, onExtVario, onAltimeter) // Wave 6, 6.1 and 6.4 (ui/ExtVarioScreen.kt)
        if (all) BatterySection(prefs, onChange) // Wave 6, 6.5: low-power mode (ui/BatteryUi.kt)

        Section(tr("Reminders")) {
            Toggle(tr("Drink"), if (prefs.drinkOn) tr("Every {0} min of airtime", prefs.drinkEveryMin) else tr("Off"), prefs.drinkOn) { v -> onChange { it.copy(drinkOn = v) } }
            if (prefs.drinkOn) NumberField(tr("Every, minutes"), prefs.drinkEveryMin.toDouble(),
                { v -> v?.let { m -> onChange { it.copy(drinkEveryMin = m.toInt()) } } }, 0, 10.0..240.0, allowEmpty = false)
            Toggle(tr("Fatigue"), if (prefs.fatigueOn) tr("After {0} h in the air", fmt(prefs.fatigueAfterH, 1)) else tr("Off"), prefs.fatigueOn) { v -> onChange { it.copy(fatigueOn = v) } }
            if (prefs.fatigueOn) NumberField(tr("After, hours"), prefs.fatigueAfterH,
                { v -> v?.let { h -> onChange { it.copy(fatigueAfterH = h) } } }, 1, 0.5..12.0, allowEmpty = false)
            Note(tr("Stored now; shown and spoken in flight once reminders are built."))
        }

        if (all) AirspaceTerrainSection(prefs, onChange)

        if (all) LiveTrackingSection(prefs, onChange) // Wave 3, S2
        if (all) PureTrackSection(prefs, onChange) // Wave 6, 6.6 (ui/BatteryUi.kt)
        if (all) HealthLinkSection(onHealthLink) // Wave 6, 6.7: watch or ring (ui/HealthLinkScreen.kt)
        CrashSettingsSection(prefs, onChange) // Wave 3, S3: crash detection (beta), in ui/CrashScreen.kt
        if (all) InFlightSection(prefs, onChange) // Wave 5, R10: lock, glove mode, volume keys, high contrast (ui/GloveUi.kt)
        if (all) FlightPagesSection(prefs, onChange, onFlightPages) // Wave 6, 6.2 and 6.3: flight pages, thermal assistant (ui/FlightPagesScreen.kt)
        ReportsSection(prefs, onChange, onFeedback) // Wave 5, R8: crash reports and feedback (ui/ReportsUi.kt)

        Section(tr("Retrieve")) {
            TextSetting(tr("Driver's name"), prefs.retrieveName, tr("e.g. Joseph")) { t -> onChange { it.copy(retrieveName = t) } }
            TextSetting(tr("Driver's number"), prefs.retrieveNumber, "+254 700 000000", KeyboardType.Phone) { t ->
                onChange { it.copy(retrieveNumber = t.filter { ch -> ch.isDigit() || ch == '+' || ch == ' ' }) }
            }
            if (sosContact != null && sosContact.number != prefs.retrieveNumber) {
                Pill(tr("Use SOS contact ({0})", sosContact.name.ifBlank { sosContact.number }), {
                    onChange { it.copy(retrieveName = sosContact.name, retrieveNumber = sosContact.number) }
                }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
            }
            Note(tr("Gets your landing spot from “Send to retrieve” after a flight."))
        }

        YourFlightsSection(onImport, onBackup) // Wave 5, R5 and R6, in ui/BackupScreen.kt
        AccountSection(onAccount) // Wave 8, 8.4, in ui/AccountScreen.kt
        LicenceSection(onLicence) // Wave 7, 7.4: licence logbook, in ui/LicenceScreen.kt

        Section(tr("Demo")) {
            Toggle(tr("Demo mode"), if (prefs.demo) tr("Readings, strap and flights are invented") else tr("Uses the real GPS, barometer and strap"), prefs.demo) { v ->
                onChange { it.copy(demo = v) }
            }
            Pill(
                when { busy -> tr("Working…"); adding != null -> adding; hasSamples -> tr("Remove demo flights"); else -> tr("Add demo flights") },
                onSamples, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp))
            )
            Note(tr("Real flights by {0} ({1}), 2020 to 2026, with an invented heart rate. Marked Sample in the logbook; they never count for your trophies and are never copied to the cloud. About 40 MB.",
                com.paraglidingatlas.garud.data.DemoLibrary.PILOT, com.paraglidingatlas.garud.data.DemoLibrary.LICENCE))
            Pill(tr("Show the welcome cards again"), onWelcome, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp))) // Wave 5, R1
        }
        TrophiesSettingsSection(prefs, onChange, onGameCheck, onFeatures) // G1, builder B (ui/GameSettings.kt)
        if (starter) {
            WidePill(if (more) tr("Show fewer settings") else tr("More settings"), { more = !more })
            if (!more) Note(tr("Wing and polar, external vario and altimeter, low-power mode, airspace and terrain, live tracking, ") +
                tr("watch or ring, in-flight controls and flight pages."))
        }
        Spacer(Modifier.height(20.dp))
    }
}

// ---------- G0: trophies (in testing) ----------

/** G0: the stage picker and the owner's game check. Nothing about trophies is shown to pilots yet. */
// ---------- airspace and terrain (I2, I3, beta) ----------

@Composable
private fun AirspaceTerrainSection(prefs: Prefs, onChange: ((Prefs) -> Prefs) -> Unit) {
    val builtIn = com.paraglidingatlas.garud.BuildConfig.OPENAIP_API_KEY.isNotEmpty()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Step 5: the pilot's own airspace files.
    var own by remember { mutableStateOf<List<com.paraglidingatlas.garud.data.AirspaceStore.Own>>(emptyList()) }
    var ownNote by remember { mutableStateOf<String?>(null) }
    suspend fun reloadOwn() {
        own = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.paraglidingatlas.garud.data.AirspaceStore.own(context.applicationContext) }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { reloadOwn() }
    val pickAir = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            ownNote = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val app = context.applicationContext
                    val name = uri.lastPathSegment?.substringAfterLast(':') ?: "airspace.txt"
                    val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                    val r = com.paraglidingatlas.garud.data.AirspaceStore.addOwn(app, name, String(bytes, Charsets.ISO_8859_1))
                    tr("Loaded {0} airspaces from {1}.", r.items.size, com.paraglidingatlas.garud.data.AirspaceStore.ownName(name)) +
                        if (r.skipped > 0) " " + tr("{0} could not be read and were left out.", r.skipped) else ""
                } catch (e: Exception) {
                    e.message ?: tr("The file could not be read")
                }
            }
            reloadOwn()
        }
    }
    val hasKey = prefs.openAipKey.isNotBlank() || builtIn || own.isNotEmpty()
    Section(tr("Airspace and terrain")) {
        // Step 23: how old the saved data is for where the phone is.
        val ctxAge = androidx.compose.ui.platform.LocalContext.current
        val hereAge = remember { Here.lastKnown(ctxAge)?.let { it.latitude to it.longitude } }
        SavedDataTile(rememberSavedLines(hereAge), tr("where you are"))
        // Step 6: cables and power lines.
        Toggle(tr("Cables and power lines"), if (prefs.cables) tr("Drawn on the map, and \u201cCable ahead\u201d when one is in your way and close below. Saved with the map for an area")
            else tr("Off"), prefs.cables) { v -> onChange { it.copy(cables = v) } }
        if (prefs.cables) Note(tr("Only the cables OpenStreetMap knows, with heights guessed from the ground. Many low cables are on no map: keep looking.") + " " + com.paraglidingatlas.garud.data.Cables.CREDIT + ".")
        // Step 15: aircraft from a carried FLARM or FANET device.
        Toggle(tr("Aircraft nearby, from your FLARM or FANET device"), if (prefs.traffic) tr("On the map and as the \u201cNearest aircraft\u201d box, when the vario or tracker you connected over Bluetooth reports them")
            else tr("Off"), prefs.traffic) { v -> onChange { it.copy(traffic = v) } }
        if (prefs.traffic) Toggle(tr("Say the device's collision alarm"), if (prefs.trafficVoice) tr("\u201cTraffic, 2 o'clock, above\u201d when the device itself raises an alarm")
            else tr("Off"), prefs.trafficVoice) { v -> onChange { it.copy(trafficVoice = v) } }
        if (prefs.traffic) Note(tr("The device does the radio work: it is what makes you visible to others and hears them. A phone cannot. Garud only shows what the device reports, so an aircraft without FLARM or FANET is not shown: keep looking."))
        // Step 12: sites everywhere.
        Toggle(tr("Take-offs and landings from OpenStreetMap"), if (prefs.osmSites) tr("On the map, in \u201cFlyable for you\u201d and as landing fields in reach. Saved for 100 km with the map for an area")
            else tr("Off"), prefs.osmSites) { v -> onChange { it.copy(osmSites = v) } }
        if (prefs.osmSites) Note(tr("Mapped by volunteers: good in the Alps, thin elsewhere, and with no rules or hazards. The Atlas site guide stays the checked source.") + " " + com.paraglidingatlas.garud.data.OsmSites.CREDIT + ".")
        // Step 7: the air around you.
        Toggle(tr("Live wind stations on the map"), if (prefs.windStations) tr("An arrow with the wind and the gust at each station nearby, from winds.mobi. Needs signal; grey when older than half an hour")
            else tr("Off"), prefs.windStations) { v -> onChange { it.copy(windStations = v) } }
        if (prefs.windStations) Toggle(tr("Say the nearest wind station"), if (prefs.windStationVoice) tr("In flight, about every ten minutes, when a station within 15 km has a fresh reading")
            else tr("Off"), prefs.windStationVoice) { v -> onChange { it.copy(windStationVoice = v) } }
        Toggle(tr("Rain radar on the map"), if (prefs.rainRadar) tr("Where it rained in the last minutes, from RainViewer. Needs signal. Coarse: about a kilometre a dot")
            else tr("Off"), prefs.rainRadar) { v -> onChange { it.copy(rainRadar = v) } }
        // Step 8: landing fields in reach.
        Toggle(tr("Landing fields in reach on the map"), if (prefs.landingsOnMap) tr("Your saved places and the site guide's landing fields: green with height to spare, amber when tight, grey out of reach")
            else tr("Off"), prefs.landingsOnMap) { v -> onChange { it.copy(landingsOnMap = v) } }
        if (prefs.landingsOnMap) Note(tr("A field can be fenced, in crops or under wires, and the glide is worked out for smooth air. Look at the field before you commit to it."))
        // Step 9: the FAI triangle helper.
        Toggle(tr("FAI triangle helper on the map"), if (prefs.faiHelper) tr("After a few kilometres out: where to turn for an FAI triangle, then the circle to fly into to close it")
            else tr("Off"), prefs.faiHelper) { v -> onChange { it.copy(faiHelper = v) } }
        // Step 11: the kk7 hotspot layer.
        Toggle(tr("Thermal hotspots on the map"), if (prefs.hotspots) tr("Where pilots have climbed before, from thermal.kk7.ch. Needs signal the first time an area is shown")
            else tr("Off"), prefs.hotspots) { v -> onChange { it.copy(hotspots = v) } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Badge("BETA", LocalBento.current.orange)
            Spacer(Modifier.width(8.dp))
            Body(tr("{0}. Check the official charts and NOTAMs.", SAFETY_BETA), LocalBento.current.mu, 13.sp)
        }
        Toggle(tr("Airspace warnings"),
            when { !hasKey -> tr("Needs an OpenAIP key"); prefs.airspaceWarn -> tr("Banner and voice when you get close"); else -> tr("Off") },
            prefs.airspaceWarn && hasKey) { v -> onChange { it.copy(airspaceWarn = v) } }
        Toggle(tr("Include class E, F and G"), if (prefs.airspaceEfg) tr("Warns about these too") else tr("Drawn on the map only"), prefs.airspaceEfg) { v ->
            onChange { it.copy(airspaceEfg = v) }
        }
        // Step 5: own file, and what is off for today.
        WidePill(tr("Load your own airspace file"), { pickAir.launch(arrayOf("*/*")) })
        Note(tr("An OpenAir text file, as clubs and competitions hand out. It is used with the downloaded airspace, also with no signal."))
        ownNote?.let { Body(it, LocalBento.current.tx, 13.sp) }
        for (o in own) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Body(tr("{0} · {1} airspaces", o.name, o.items.size), LocalBento.current.tx, 14.sp)
                Spacer(Modifier.width(10.dp))
                Text(tr("Remove"), color = LocalBento.current.orange, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                    modifier = Modifier.clickable {
                        scope.launch {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.paraglidingatlas.garud.data.AirspaceStore.removeOwn(context.applicationContext, o.name) }
                            ownNote = null
                            reloadOwn()
                        }
                    }.padding(6.dp))
            }
        }
        val offNow = com.paraglidingatlas.garud.data.AirspaceOff.ids(prefs.airspaceOff, com.paraglidingatlas.garud.data.AirspaceOff.day(System.currentTimeMillis()))
        if (offNow.isNotEmpty()) {
            WidePill(com.paraglidingatlas.garud.l10n.trn(offNow.size, "{0} airspace is off for today: switch it on again", "{0} airspaces are off for today: switch them on again", offNow.size),
                { onChange { it.copy(airspaceOff = "") } })
        } else Note(tr("To switch one airspace off for today, tap it on the map."))
        Toggle(tr("Terrain warnings"), if (prefs.terrainWarn) tr("\u201cTerrain close\u201d when low with rising ground ahead") else tr("Off. Height above ground still shows"),
            prefs.terrainWarn) { v -> onChange { it.copy(terrainWarn = v) } }
        TextSetting(tr("OpenAIP key"), prefs.openAipKey, if (builtIn) tr("Optional: the app has its own") else tr("From openaip.net, API clients")) { t ->
            onChange { it.copy(openAipKey = t) }
        }
        Note(tr("Spoken even with voice off, never when muted. Airspace is saved on the Goal screen; terrain is saved with the map."))
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            Note(tr("Height above ground (AGL ~) is uncorrected on this phone: Android before 14 cannot turn GPS height into height above sea level, so it can be off by tens of metres."))
    }
}

// ---------- wing ----------

@Composable
private fun WingSection(prefs: Prefs, u: Units, onChange: ((Prefs) -> Prefs) -> Unit) {
    val c = LocalBento.current
    val w = prefs.wing
    // Fields start again from the stored values when the wing is reset to generic.
    var reset by remember { mutableIntStateOf(0) }
    fun edit(change: (Wing) -> Wing) = onChange { it.copy(wing = change(it.wing).copy(generic = false)) }
    val polar = prefs.polar()
    val (bgKmh, bgRatio) = polar.bestGlide
    val (msKmh, msSink) = polar.minSink

    Section(tr("Wing and polar")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (w.generic) tr("No wing entered yet") else w.name, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                    fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Kicker(if (w.generic) tr("A typical EN-B polar until you enter yours") else w.cert.label)
            }
            if (w.generic) Badge(tr("Generic EN-B"), c.warn)
        }
        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 14.dp) {
            Column {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Kicker(tr("Best glide"), Color(0xFF9BA3AF))
                        ValueUnit(String.format(Locale.US, "%.1f", bgRatio), ": 1", 40.sp, Color.White, Color(0xFF9BA3AF))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Kicker("at ${u.speed(bgKmh / 3.6)} ${u.speed}", Color.White)
                        Kicker(tr("Min sink {0} {1} at {2} {3}", String.format(Locale.US, "%.1f", u.climbOf(msSink)), u.climb, u.speed(msKmh / 3.6), u.speed), Color(0xFF9BA3AF))
                    }
                }
                Spacer(Modifier.height(8.dp))
                PolarCurve(prefs, Modifier.fillMaxWidth().height(110.dp))
            }
        }
        androidx.compose.runtime.key(reset, w.generic) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextSetting(tr("Make"), w.make, tr("e.g. Advance"), modifier = Modifier.weight(1f)) { t -> edit { it.copy(make = t) } }
                TextSetting(tr("Model"), w.model, tr("e.g. Iota 2"), modifier = Modifier.weight(1f)) { t -> edit { it.copy(model = t) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextSetting(tr("Size"), w.size, "e.g. 26", modifier = Modifier.weight(1f)) { t -> edit { it.copy(size = t) } }
                NumberField(tr("Hours before Garud"), w.hoursOffset, { v -> onChange { it.copy(wing = it.wing.copy(hoursOffset = v ?: 0.0)) } }, 0, 0.0..10000.0, Modifier.weight(1f))
            }
            Choice(tr("Class"), Cert.entries.map { it.label }, w.cert.ordinal) { i -> edit { it.copy(cert = Cert.entries[i]) } }
            Note(tr("Polar: airspeed in km/h and sink in m/s at three points, from the wing's manual or a test report."))
            PolarRow(tr("Min sink"), w.minSinkKmh, w.minSink, { v -> edit { it.copy(minSinkKmh = v) } }, { s -> edit { it.copy(minSink = s) } })
            PolarRow(tr("Trim"), w.trimKmh, w.trimSink, { v -> edit { it.copy(trimKmh = v) } }, { s -> edit { it.copy(trimSink = s) } })
            PolarRow(tr("Full bar"), w.fullBarKmh, w.fullBarSink, { v -> edit { it.copy(fullBarKmh = v) } }, { s -> edit { it.copy(fullBarSink = s) } })
            NumberField(tr("Polar measured at, kg all-up (blank: my weight)"), w.referenceKg,
                { v -> edit { it.copy(referenceKg = v) } }, 0, 40.0..250.0)
        }
        // Speed to fly (A4): MacCready setting, also changed by tapping the tile on the Glide page.
        Choice(tr("Speed to fly: MacCready (m/s)"), StfMcOrder.map { stfMcLabel(it) }, StfMcOrder.indexOf(prefs.mcSetting).coerceAtLeast(0)) { i ->
            onChange { it.copy(mcSetting = StfMcOrder[i]) }
        }
        Note(tr("0 is best glide. Auto uses the last thermal's average climb. The Glide page shows the airspeed to fly, as a number only."))
        if (!w.polarValid) Body(tr("These points do not make a polar: speeds must rise from min sink to full bar. Using the generic one."), c.orange, 13.sp)
        if (!w.generic) Pill(tr("Use generic EN-B again"), {
            onChange { it.copy(wing = Wing(hoursOffset = it.wing.hoursOffset)) }; reset++
        }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
    }
}

@Composable
private fun PolarRow(label: String, kmh: Double, sink: Double, onKmh: (Double) -> Unit, onSink: (Double) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, modifier = Modifier.width(72.dp).padding(bottom = 16.dp))
        NumberField("km/h", kmh, { v -> v?.let(onKmh) }, 0, 10.0..100.0, Modifier.weight(1f), allowEmpty = false)
        NumberField(tr("sink m/s"), sink, { v -> v?.let(onSink) }, 2, 0.3..6.0, Modifier.weight(1f), allowEmpty = false)
    }
}

/** Sink against airspeed, with the three points and the best-glide line from the origin. */
@Composable
private fun PolarCurve(prefs: Prefs, modifier: Modifier) {
    val polar = prefs.polar()
    val w = prefs.wing
    val pts = if (w.polarValid) listOf(w.minSinkKmh to w.minSink, w.trimKmh to w.trimSink, w.fullBarKmh to w.fullBarSink)
        .map { (v, s) -> v * polar.load to s * polar.load } else emptyList()
    val (bg, _) = polar.bestGlide
    Canvas(modifier.semantics { contentDescription = tr("Polar curve") }) {
        // Sink grows downwards, as on a printed polar. The view starts a little below the slowest point.
        val v0 = polar.minKmh - 10
        val v1 = polar.maxKmh + 4
        val s0 = polar.minSink.second * 0.6
        val s1 = polar.sink(polar.maxKmh) * 1.1
        fun x(v: Double) = (size.width * (v - v0) / (v1 - v0)).toFloat()
        fun y(s: Double) = (size.height * (s - s0) / (s1 - s0)).toFloat()
        // Best-glide tangent, a line from the origin touching the curve.
        val sBg = polar.sink(bg)
        drawLine(Color(0xFFC6F432).copy(alpha = 0.8f), Offset(x(v0), y(sBg * v0 / bg)), Offset(x(v1), y(sBg * v1 / bg)), 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        val p = Path()
        var v = polar.minKmh
        var first = true
        while (v <= polar.maxKmh + 0.01) {
            val px = x(v); val py = y(polar.sink(v))
            if (first) p.moveTo(px, py) else p.lineTo(px, py)
            first = false
            v += 0.5
        }
        drawPath(p, Color.White, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        for ((pv, ps) in pts) drawCircle(Color(0xFFFF5F00), 5.dp.toPx(), Offset(x(pv), y(ps)))
        drawCircle(Color(0xFFC6F432), 5.dp.toPx(), Offset(x(bg), y(sBg)))
    }
}

// ---------- parts ----------

/** G1: the settings helpers for the game section in ui/GameSettings.kt. */
@Composable
internal fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) = Section(title, content)
@Composable
internal fun SettingsNote(text: String) = Note(text)
@Composable
internal fun SettingsChoice(label: String, options: List<String>, selected: Int, perRow: Int = options.size, onPick: (Int) -> Unit) =
    Choice(label, options, selected, perRow, onPick)

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalBento.current
    Spacer(Modifier.height(4.dp))
    Text(title, color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content
    )
}

@Composable
private fun Note(text: String) = Body(text, LocalBento.current.mu, 12.sp)

@Composable
private fun Badge(text: String, color: Color) {
    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 4.dp))
}

/** A row with a label, a short line under it, and a Bento switch. */
@Composable
fun Toggle(title: String, sub: String, on: Boolean, onSet: (Boolean) -> Unit) {
    val c = LocalBento.current
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onSet(!on) }.semantics { contentDescription = "$title, ${if (on) "on" else "off"}" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
            Kicker(sub)
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.size(52.dp, 30.dp).clip(RoundedCornerShape(15.dp)).background(if (on) c.orange else c.mu.copy(alpha = 0.35f)).padding(3.dp),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart
        ) { Box(Modifier.size(24.dp).clip(CircleShape).background(Color.White)) }
    }
}

/** A labelled segmented choice. */
@Composable
private fun Choice(label: String, options: List<String>, selected: Int, perRow: Int = options.size, onPick: (Int) -> Unit) {
    val c = LocalBento.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Kicker(label)
        // G0: more options than fit on one line at 360 dp go on several rows of [perRow].
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.bg).padding(3.dp)) {
            options.chunked(perRow.coerceAtLeast(1)).forEachIndexed { r, line ->
                Row(Modifier.fillMaxWidth()) {
                    line.forEachIndexed { k, o ->
                        val i = r * perRow + k
                        val on = i == selected
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) c.tx else Color.Transparent)
                                .clickable(role = Role.RadioButton) { onPick(i) }.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) { Text(o, color = if (on) c.bg else c.mu, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1) }
                    }
                    repeat(perRow - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(if (on) c.orange else c.bg)
            .clickable(role = Role.Checkbox, onClick = onClick).padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (on) Color.White else c.mu, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1) }
}

@Composable
private fun TextSetting(
    label: String, value: String, hint: String, keyboard: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier, onValue: (String) -> Unit
) {
    var text by remember { mutableStateOf(value) }
    BentoField(label, text, { text = it; onValue(it.trim()) }, hint, keyboard, modifier, onTile = true)
}

/**
 * A number box that saves as soon as the text reads as a number in [range]. Blank saves null when
 * [allowEmpty]; anything else unreadable is shown in orange and not saved.
 */
@Composable
private fun NumberField(
    label: String, value: Double?, onValue: (Double?) -> Unit, decimals: Int,
    range: ClosedFloatingPointRange<Double>, modifier: Modifier = Modifier, allowEmpty: Boolean = true
) {
    var text by remember { mutableStateOf(value?.let { fmt(it, decimals) } ?: "") }
    val parsed = text.trim().replace(',', '.').toDoubleOrNull()
    val ok = (text.isBlank() && allowEmpty) || (parsed != null && parsed in range)
    BentoField(label, text, { t ->
        text = t.filter { it.isDigit() || it == '.' || it == ',' }
        val p = text.trim().replace(',', '.').toDoubleOrNull()
        if (text.isBlank() && allowEmpty) onValue(null) else if (p != null && p in range) onValue(p)
    }, "", if (decimals > 0) KeyboardType.Decimal else KeyboardType.Number, modifier, onTile = true, error = !ok)
}

private fun fmt(v: Double, decimals: Int): String =
    if (decimals == 0) v.roundToInt().toString() else String.format(Locale.US, "%.${decimals}f", v).trimEnd('0').trimEnd('.')


/**
 * Wave 8, 8.6: the app's language. "Phone" follows the phone's language when Garud has it. A change restarts
 * the app, so it waits while a flight is being recorded or armed.
 */
@Composable
private fun LanguageSection() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val languages = remember { com.paraglidingatlas.garud.data.Lang.available(context) }
    if (languages.size < 2) return
    var saved by remember { mutableStateOf(com.paraglidingatlas.garud.data.Lang.saved(context)) }
    var waiting by remember { mutableStateOf(false) }
    val c = LocalBento.current
    Section(tr("Language")) {
        Choice(tr("Garud speaks"), listOf(tr("Phone")) + languages.map { it.name },
            (languages.indexOfFirst { it.code == saved } + 1).coerceAtLeast(0), perRow = 3) { i ->
            val code = if (i == 0) "" else languages[i - 1].code
            if (code != saved) {
                saved = code
                com.paraglidingatlas.garud.data.Lang.choose(context, code)
                val live = com.paraglidingatlas.garud.record.FlightRecorder.state.value
                if (live.recording || live.armed) waiting = true else com.paraglidingatlas.garud.data.Lang.restart(context)
            }
        }
        Body(if (waiting) tr("A flight is being recorded: the language changes the next time Garud opens.")
            else tr("Garud closes and opens again to change language. Translations are new: where one reads wrong, tell us with Send feedback."),
            if (waiting) c.orange else c.mu, 13.sp)
    }
}
