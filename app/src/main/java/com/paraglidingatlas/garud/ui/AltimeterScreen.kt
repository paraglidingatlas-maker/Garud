package com.paraglidingatlas.garud.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.AltMode
import com.paraglidingatlas.garud.data.AltSetup
import com.paraglidingatlas.garud.data.AltUnit
import com.paraglidingatlas.garud.data.Altimeter
import com.paraglidingatlas.garud.data.KnownHeight
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.SiteStore
import com.paraglidingatlas.garud.data.TerrainStore
import com.paraglidingatlas.garud.record.AltimeterFeed
import com.paraglidingatlas.garud.record.FlightRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

// Wave 6, 6.4: the altimeter setting screen.

/** Auto, QNH (typed or "Get QNH here") or take-off height (typed, nearest site or place, or terrain). */
@Composable
fun AltimeterScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val live by FlightRecorder.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    fun change(f: (Prefs) -> Prefs) = Settings.update(context, f)
    fun here(): DoubleArray? = if (live.recording && live.hasFix) doubleArrayOf(live.lat, live.lon) else lastKnown(context)

    AltimeterContent(
        prefs = prefs, nowMs = System.currentTimeMillis(), busy = busy, notice = notice, onBack = onBack,
        liveHeight = if (live.recording && live.hasFix) "${Units(prefs).alt(live.altM)} ${Units(prefs).alt} · ${live.altLabel}" else null,
        onChange = { change(it) },
        onTakeoffTyped = { m ->
            // Review fix: a typed height is saved with where the phone is, so it applies only within 1 km of here.
            val pos = here()
            if (pos == null) notice = NO_POSITION_TYPED
            else { notice = null; change { Altimeter.typedTakeoff(it, m, pos) ?: it } }
        },
        onQnhHere = {
            val p = here()
            if (p == null) notice = NO_POSITION
            else if (!busy) {
                busy = true; notice = null
                scope.launch {
                    val q = withContext(Dispatchers.IO) { AltimeterFeed.fetchQnh(p[0], p[1]) }
                    busy = false
                    if (q == null) notice = tr("No QNH: it needs signal. Type it from the airfield or weather report.")
                    else change { it.copy(altMode = AltMode.QNH, qnhHpa = q, qnhAtMs = System.currentTimeMillis(), qnhFromWeb = true) }
                }
            }
        },
        onNearest = {
            val p = here()
            if (p == null) notice = NO_POSITION
            else if (!busy) {
                busy = true; notice = null
                scope.launch {
                    val k = withContext(Dispatchers.IO) { Altimeter.nearest(p[0], p[1], knownHeights(context)) }
                    busy = false
                    if (k == null) notice = tr("No Atlas site or saved place with a height within 500 m.")
                    else change { it.copy(altMode = AltMode.TAKEOFF, takeoffHeightM = k.altM, takeoffName = k.name, takeoffLat = k.lat, takeoffLon = k.lon) }
                }
            }
        },
        onTerrain = {
            val p = here()
            if (p == null) notice = NO_POSITION
            else if (!busy) {
                busy = true; notice = null
                scope.launch {
                    val h = withContext(Dispatchers.IO) { TerrainStore.init(context); TerrainStore.heightAt(p[0], p[1]) }
                    busy = false
                    if (h == null) notice = tr("No terrain saved here. Save the map for this area on the Goal screen first.")
                    else change { it.copy(altMode = AltMode.TAKEOFF, takeoffHeightM = h.roundToInt().toDouble(), takeoffName = tr("terrain here"), takeoffLat = p[0], takeoffLon = p[1]) }
                }
            }
        }
    )
}

private val NO_POSITION_TYPED: String get() = tr("No position yet: a typed height is kept with where you are. Open the pre-flight check outside, then type it again.")
private val NO_POSITION: String get() = tr("No position yet: open the pre-flight check outside, then try again.")

/** The phone's last position, or null (no permission or none yet). */
@SuppressLint("MissingPermission")
private fun lastKnown(context: Context): DoubleArray? {
    if (!Perms.has(context, Manifest.permission.ACCESS_FINE_LOCATION) && !Perms.has(context, Manifest.permission.ACCESS_COARSE_LOCATION)) return null
    val lm = context.getSystemService(LocationManager::class.java) ?: return null
    val loc = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        .mapNotNull { try { lm.getLastKnownLocation(it) } catch (_: Exception) { null } }
        .maxByOrNull { it.time } ?: return null
    return doubleArrayOf(loc.latitude, loc.longitude)
}

/** Atlas site take-offs and saved places with a height. Reads files: not on the main thread. */
private fun knownHeights(context: Context): List<KnownHeight> {
    val sites = (SiteStore.atlas.value ?: SiteStore.load(context))?.sites.orEmpty()
        .flatMap { s -> s.takeoffs.map { t -> KnownHeight(if (t.name.isBlank() || s.takeoffs.size == 1) s.name else "${s.name}, ${t.name}", t.lat, t.lon, t.alt) } }
    val places = Places.all.value.map { KnownHeight(it.name, it.lat, it.lon, it.alt) }
    return sites + places
}

/** The layout, apart from storage and the network, so it can be checked without a phone. */
@Composable
fun AltimeterContent(
    prefs: Prefs,
    nowMs: Long,
    busy: Boolean = false,
    notice: String? = null,
    liveHeight: String? = null,
    onBack: () -> Unit = {},
    onChange: ((Prefs) -> Prefs) -> Unit = {},
    /** A typed take-off height, m (saved with the current position by the caller). */
    onTakeoffTyped: (Double) -> Unit = {},
    onQnhHere: () -> Unit = {},
    onNearest: () -> Unit = {},
    onTerrain: () -> Unit = {}
) {
    val c = LocalBento.current
    val feet = prefs.alt == AltUnit.FT
    val setup = AltSetup.of(prefs)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("In flight"), tr("Altimeter"), onBack)
        Spacer(Modifier.height(2.dp))

        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(tr("Set to"), Color(0xFF9BA3AF))
                Big(Altimeter.describe(setup, prefs.qnhAtMs, nowMs, prefs.takeoffName, hasBarometer = true), 26.sp, Color.White)
                liveHeight?.let { Kicker(tr("Now {0}", it), Color(0xFF9BA3AF)) }
            }
        }

        Segmented(listOf(tr("Auto"), "QNH", tr("Take-off")), AltMode.entries.indexOf(prefs.altMode)) { i ->
            onChange { it.copy(altMode = AltMode.entries[i]) }
        }

        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (prefs.altMode) {
                    AltMode.AUTO -> {
                        Kicker(tr("Auto"))
                        Body(tr("The barometer gives the height, set from the average GPS height over the first minute with a good fix."), c.tx, 14.sp)
                        Body(tr("Set again only on the ground, so the height does not jump with GPS noise in the air."), c.mu, 13.sp)
                    }
                    AltMode.QNH -> {
                        Kicker("QNH")
                        NumberBox(tr("QNH, hPa"), hpaText(prefs.qnhHpa), Altimeter.QNH_RANGE, decimals = true) { q ->
                            onChange { it.copy(qnhHpa = q, qnhAtMs = System.currentTimeMillis(), qnhFromWeb = false) }
                        }
                        val age = Altimeter.age(prefs.qnhAtMs, nowMs)
                        if (age.isNotEmpty()) Body((if (prefs.qnhFromWeb) tr("From Open-Meteo, ") else "Typed, ") + age,
                            if (Altimeter.isOld(prefs.qnhAtMs, nowMs)) c.orange else c.mu, 13.sp, FontWeight.SemiBold)
                        WidePill(if (busy) tr("Getting QNH…") else tr("Get QNH here"), onQnhHere, strong = true)
                        Body(tr("Sea level pressure for where you are, from Open-Meteo's forecast. Older than 6 h shows old, and a recording then uses Auto."), c.mu, 12.sp)
                    }
                    AltMode.TAKEOFF -> {
                        Kicker(tr("Take-off height"))
                        val shown = prefs.takeoffHeightM?.let { (if (feet) it / 0.3048 else it).roundToInt().toString() } ?: ""
                        NumberBox(tr("Take-off height above sea level, {0}", prefs.alt.label), shown,
                            if (feet) -1500.0..29500.0 else Altimeter.HEIGHT_RANGE, decimals = false) { v ->
                            onTakeoffTyped(if (feet) v * 0.3048 else v)
                        }
                        if (prefs.takeoffName.isNotBlank()) Body(tr("From {0}", prefs.takeoffName), c.mu, 13.sp, FontWeight.SemiBold)
                        WidePill(if (busy) tr("Looking…") else tr("Nearest Atlas site or saved place"), onNearest, strong = true)
                        WidePill(tr("From the terrain map"), onTerrain)
                        Body(tr("Set on the ground before take-off, used for the whole flight. Kept with where you set it: used only when you start within 1 km of it."), c.mu, 12.sp)
                    }
                }
            }
        }
        notice?.let { Body(it, c.orange, 14.sp, FontWeight.Bold) }

        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(tr("What it changes"))
                Body(tr("The height on the flight screen and in the voice, glide to goal, back to take-off, terrain and airspace."), c.tx, 14.sp)
                Body(tr("Airspace given in flight levels always uses the standard setting. The IGC file keeps the standard 1013.25 hPa, as the IGC rules require."), c.mu, 13.sp)
                Body(tr("Without a barometer or a Bluetooth vario, the height is GPS height."), c.mu, 13.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    val c = LocalBento.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.tile).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) c.tx else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onPick(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text(o, color = if (on) c.bg else c.mu, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1) }
        }
    }
}

/** A number box that saves as soon as the text reads as a number in [range]; anything else shows orange. */
@Composable
private fun NumberBox(label: String, value: String, range: ClosedFloatingPointRange<Double>, decimals: Boolean, onValue: (Double) -> Unit) {
    var text by remember { mutableStateOf(value) }
    // A value set elsewhere ("Get QNH here", nearest site) shows; the pilot's own typing ("1009.") is kept.
    LaunchedEffect(value) { if (text.trim().replace(',', '.').toDoubleOrNull() != value.toDoubleOrNull()) text = value }
    val parsed = text.trim().replace(',', '.').toDoubleOrNull()
    BentoField(label, text, { t ->
        text = t.filter { it.isDigit() || it == '.' || it == ',' || it == '-' }
        val p = text.trim().replace(',', '.').toDoubleOrNull()
        if (p != null && p in range) onValue(p)
    }, "", if (decimals) KeyboardType.Decimal else KeyboardType.Number, onTile = true,
        error = text.isNotBlank() && (parsed == null || parsed !in range))
}

/** "1013.2", or "1009" when whole. */
private fun hpaText(q: Double) = String.format(Locale.US, "%.1f", q).trimEnd('0').trimEnd('.')
