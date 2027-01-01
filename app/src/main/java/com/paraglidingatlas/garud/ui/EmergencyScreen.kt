package com.paraglidingatlas.garud.ui

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.telephony.TelephonyManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.DataAge
import com.paraglidingatlas.garud.data.Daylight
import com.paraglidingatlas.garud.data.EmCountry
import com.paraglidingatlas.garud.data.EmFix
import com.paraglidingatlas.garud.data.EmergencyAdvice
import com.paraglidingatlas.garud.data.EmergencyCard
import com.paraglidingatlas.garud.data.EmergencyNumbers
import com.paraglidingatlas.garud.data.EmergencyPlaces
import com.paraglidingatlas.garud.data.EmergencyPos
import com.paraglidingatlas.garud.data.EmergencyStore
import com.paraglidingatlas.garud.data.HelpPlace
import com.paraglidingatlas.garud.data.LandingReach
import com.paraglidingatlas.garud.data.Lang
import com.paraglidingatlas.garud.data.OsmSiteStore
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.SiteStore
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.data.TerrainStore
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.record.LiveState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/*
 * Step 24 (1 Jan 2027, from the Emergency page of a mountain app the owner showed): one page for the worst
 * minute. The position in big figures to read to a dispatcher, with copy, share and read aloud; battery and
 * daylight left; the right numbers for the country; the text to the emergency contact; the nearest road, landing
 * field and hut; and what to do in the situations a pilot meets (a tree, water, a power line, alone and hurt, a
 * helicopter coming, no signal). Everything but the look-ups works with no signal. Garud calls nobody and sends
 * nothing by itself: every button opens the phone's own app and the pilot presses call or send.
 *
 * Rules kept: red is for this page and SOS only; no advice in the air beyond this page, which the pilot opens.
 */

/** Which country's numbers to show: the pilot's choice, else the mobile network he is on, else the SIM, else the phone's region. */
object EmergencyCountry {
    private const val KEY = "emergency_country"

    fun chosen(c: Context): String? = c.getSharedPreferences("garud", Context.MODE_PRIVATE).getString(KEY, null)

    fun choose(c: Context, code: String?) = c.getSharedPreferences("garud", Context.MODE_PRIVATE).edit().apply {
        if (code == null) remove(KEY) else putString(KEY, code)
    }.apply()

    /** The country the phone is in, as its network says; no permission is needed for this. */
    fun detected(c: Context): String {
        val tm = runCatching { c.getSystemService(TelephonyManager::class.java) }.getOrNull()
        val net = runCatching { tm?.networkCountryIso }.getOrNull().orEmpty()
        val sim = runCatching { tm?.simCountryIso }.getOrNull().orEmpty()
        return net.ifEmpty { sim }.ifEmpty { java.util.Locale.getDefault().country }.lowercase()
    }
}

@Composable
fun EmergencyScreen(onBack: () -> Unit, onContact: (() -> Unit)? = null, live: LiveState? = null) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val contact by Sos.contact.collectAsStateWithLifecycle()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }

    // The position: the recording's own while one runs, else the phone's GPS for as long as the page is open.
    var allowed by remember { mutableStateOf(Here.allowed(context)) }
    var own by remember { mutableStateOf(Here.lastKnown(context)?.toFix()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { allowed = Here.allowed(context) }
    val useLive = live != null && (live.recording || live.hasFix)
    if (!useLive) GpsWhileOpen(allowed) { own = it.toFix() }
    val fix = if (useLive) live!!.takeIf { it.hasFix }?.let { EmFix(it.lat, it.lon, it.altM, null, it.fixMs.takeIf { t -> t > 0 } ?: now) } else own

    val battery = remember(now / 30_000) {
        runCatching { context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }
            .getOrNull()?.takeIf { it in 1..100 }
    }

    var code by remember { mutableStateOf(EmergencyCountry.chosen(context) ?: EmergencyCountry.detected(context)) }
    var picking by remember { mutableStateOf(false) }

    // The name of the place, when the phone can look it up (it needs signal). Never waited for.
    var place by remember { mutableStateOf<String?>(null) }
    val placeKey = fix?.let { (it.lat * 500).roundToInt() to (it.lon * 500).roundToInt() }
    LaunchedEffect(placeKey) {
        val f = fix ?: return@LaunchedEffect
        place = withContext(Dispatchers.IO) { placeName(context, f.lat, f.lon) } ?: place
    }

    // Roads, landing fields and huts near the pilot: what is saved, and a look-up when nothing is.
    var help by remember { mutableStateOf<List<HelpPlace>>(emptyList()) }
    var helpNote by remember { mutableStateOf<String?>(null) }
    val helpKey = fix?.let { (it.lat * 200).roundToInt() to (it.lon * 200).roundToInt() }
    LaunchedEffect(helpKey) {
        val f = fix ?: return@LaunchedEffect
        suspend fun load(): EmergencyStore.Loaded? = withContext(Dispatchers.IO) {
            TerrainStore.init(context)
            val saved = EmergencyStore.loadNear(context, f.lat, f.lon)
            val osm = OsmSiteStore.loadNear(context, f.lat, f.lon, publish = false)?.items.orEmpty()
            val sites = (SiteStore.atlas.value ?: SiteStore.load(context))?.sites.orEmpty()
            val fields = LandingReach.fields(Places.all.value, sites, emptyList(), osm)
            help = EmergencyPlaces.help(f, saved?.roads.orEmpty(), saved?.shelters.orEmpty(), fields) { la, lo -> TerrainStore.heightAt(la, lo) }
            saved
        }
        val saved = load()
        val days = DataAge.days(saved?.savedMs, System.currentTimeMillis())
        helpNote = when {
            saved == null || !saved.roadsNear -> tr("Looking for roads and huts near you…")
            else -> tr("Roads and huts saved {0}.", DataAge.ago(days ?: 0))
        }
        if (saved == null || !saved.roadsNear) {
            val ok = withContext(Dispatchers.IO) { runCatching { EmergencyStore.download(context, f.lat, f.lon) }.isSuccess }
            if (ok) { load(); helpNote = tr("Roads and huts saved {0}.", DataAge.ago(0)) }
            else helpNote = tr("No roads or huts are saved for here, and there is no signal to look them up. Save the map for an area before you fly.")
        }
    }

    // The voice: the phone's own, started the first time "Read aloud" is tapped.
    val voice = remember { Voice(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { voice.close() } }

    EmergencyContent(
        fix = fix, nowMs = now, battery = battery, country = EmergencyNumbers.of(code), place = place,
        help = help, helpNote = helpNote, contact = contact, simulated = live?.demo == true,
        locationAllowed = allowed || useLive,
        onBack = onBack,
        onCopy = { fix?.let { clipboard.setText(AnnotatedString(EmergencyPos.text(it))); Toast.makeText(context, tr("Position copied"), Toast.LENGTH_SHORT).show() } },
        onShare = { fix?.let { SosActions.share(context, EmergencyPos.text(it)) } },
        onSpeak = { fix?.let { voice.say(EmergencyPos.spoken(it)) } },
        onCall = { SosActions.dial(context, it) },
        onCountry = { picking = true },
        onText = {
            val c = contact ?: return@EmergencyContent
            val msg = Sos.message(fix?.lat, fix?.lon, fix?.altM, System.currentTimeMillis(), fix?.let { (System.currentTimeMillis() - it.timeMs) / 1000 }, test = live?.demo == true)
            if (!SosActions.text(context, c.number, msg)) SosActions.share(context, msg)
        },
        onContact = onContact,
        onAllow = { ask.launch(Perms.flight().filter { it.contains("LOCATION") }.toTypedArray()) }
    )
    if (picking) CountryPicker(code, EmergencyCountry.detected(context), onPick = {
        code = it ?: EmergencyCountry.detected(context)
        EmergencyCountry.choose(context, it)
        picking = false
    }, onClose = { picking = false })
}

private fun Location.toFix() = EmFix(latitude, longitude, if (hasAltitude()) altitude else null, if (hasAccuracy()) accuracy.toDouble() else null, time)

/** GPS once a second while the page is open and the location is allowed. */
@SuppressLint("MissingPermission")
@Composable
private fun GpsWhileOpen(allowed: Boolean, onFix: (Location) -> Unit) {
    val context = LocalContext.current
    DisposableEffect(allowed) {
        val lm = context.getSystemService(LocationManager::class.java)
        val listener = LocationListener { onFix(it) }
        if (allowed) runCatching {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper())
        }
        onDispose { runCatching { lm.removeUpdates(listener) } }
    }
}

/** "Interlaken, Bern, Switzerland", or null when the phone cannot say (no signal, no such service). Blocking. */
private fun placeName(context: Context, lat: Double, lon: Double): String? = runCatching {
    if (!Geocoder.isPresent()) return null
    @Suppress("DEPRECATION")
    val a = Geocoder(context, Lang.locale).getFromLocation(lat, lon, 1)?.firstOrNull() ?: return null
    listOfNotNull(a.locality ?: a.subAdminArea, a.adminArea, a.countryName).distinct().joinToString(", ").ifEmpty { null }
}.getOrNull()

/** The phone's own voice for "Read aloud", apart from the in-flight voice, which only runs while recording. */
private class Voice(private val app: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var waiting: String? = null

    fun say(text: String) {
        val t = tts
        if (t != null && ready) { speak(t, text); return }
        waiting = text
        if (t == null) tts = TextToSpeech(app) { status ->
            ready = status == TextToSpeech.SUCCESS
            val e = tts
            if (ready && e != null) {
                runCatching { e.language = Lang.locale }
                e.setSpeechRate(0.85f)
                waiting?.let { speak(e, it) }
            }
            waiting = null
        }
    }

    private fun speak(t: TextToSpeech, text: String) { t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "emergency") }

    fun close() { runCatching { tts?.stop(); tts?.shutdown() }; tts = null; ready = false }
}

/** The page itself, apart from the sensors, so it can be checked without a phone. */
@Composable
fun EmergencyContent(
    fix: EmFix?, nowMs: Long, battery: Int?, country: EmCountry, place: String?,
    help: List<HelpPlace>, helpNote: String?, contact: Sos.Contact?, simulated: Boolean = false,
    locationAllowed: Boolean = true, openCard: String? = null,
    onBack: () -> Unit = {}, onCopy: () -> Unit = {}, onShare: () -> Unit = {}, onSpeak: () -> Unit = {},
    onCall: (String) -> Unit = {}, onCountry: () -> Unit = {}, onText: () -> Unit = {},
    onContact: (() -> Unit)? = null, onAllow: () -> Unit = {}
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(if (simulated) tr("Simulated flight") else tr("Safety"), tr("Emergency"), onBack)

        // 1. The position, made to be read out.
        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Kicker(tr("Your position · read these to the dispatcher"), c.heroTx.copy(alpha = 0.7f), Modifier.weight(1f))
                    if (fix != null) {
                        val age = EmergencyPos.age(fix, nowMs)
                        Chip(age ?: tr("GPS fix"), if (age == null) c.ok else c.orange)
                    }
                }
                if (fix != null) {
                    BigFigure(EmergencyPos.lat(fix.lat))
                    BigFigure(EmergencyPos.lon(fix.lon))
                    place?.let { Body(it, c.heroTx, 15.sp, FontWeight.Bold) }
                    Kicker(EmergencyPos.dms(fix.lat, true) + "   " + EmergencyPos.dms(fix.lon, false), c.heroTx.copy(alpha = 0.7f))
                    val extra = listOfNotNull(
                        fix.altM?.let { tr("Height {0} m", formatThousands(it.roundToInt())) },
                        fix.accM?.let { tr("exact to ±{0} m", it.roundToInt()) }
                    ).joinToString(" · ")
                    if (extra.isNotEmpty()) Body(extra, c.heroTx, 15.sp, FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeroPill(tr("Copy"), Modifier.weight(1f), onCopy)
                        HeroPill(tr("Share"), Modifier.weight(1f), onShare)
                        HeroPill(tr("Read aloud"), Modifier.weight(1.3f), onSpeak)
                    }
                } else {
                    Big(tr("No position yet"), 28.sp, c.heroTx)
                    Body(if (locationAllowed) tr("Go into the open and hold the phone still. It can take a minute.")
                        else tr("Garud is not allowed to use the phone's location."), c.heroTx, 15.sp)
                    if (!locationAllowed) HeroPill(tr("Allow location"), Modifier.fillMaxWidth(), onAllow)
                }
            }
        }

        // 2. How long the phone and the light last.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BTile(Modifier.weight(1f).heightIn(min = 84.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Kicker(tr("Phone battery"))
                    Big(battery?.let { "$it %" } ?: "—", 26.sp, if (battery != null && battery <= 20) c.orange else c.tx)
                    if (battery != null && battery <= 20) Body(tr("Low: dim the screen"), c.orange, 13.sp)
                }
            }
            BTile(Modifier.weight(1.4f).heightIn(min = 84.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Kicker(tr("Daylight"))
                    val sun = fix?.let { Daylight.line(it.lat, it.lon, nowMs) }
                    Big(sun?.text ?: "—", 20.sp, if (sun?.warn == true) c.orange else c.tx)
                }
            }
        }

        // 3. Call for help, with the numbers of the country.
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Kicker(tr("Call for help"))
                        Big(EmergencyNumbers.name(country.code, Lang.locale), 20.sp, c.tx)
                    }
                    Pill(tr("Change country"), onCountry, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                }
                Box(
                    Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(20.dp)).background(SosRed)
                        .clickable(role = Role.Button) { onCall(country.main) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(tr("Call {0}", country.main), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                }
                if (country.mainNote.isNotEmpty()) Body(country.mainNote, c.tx, 14.sp)
                for (l in country.lines) {
                    // A short number sits beside its label; a long one (with a country code) gets a line of its own.
                    val long = l.number.length > 6
                    val row = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.bg).clickable(role = Role.Button) { onCall(l.number) }
                        .semantics { contentDescription = tr("Call {0}", l.number) + ", " + l.label }.padding(horizontal = 14.dp, vertical = 10.dp)
                    val number = @Composable { m: Modifier ->
                        Text(l.number, color = SosRed, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = m, maxLines = 1)
                    }
                    val label = @Composable {
                        Column {
                            Body(l.label, c.tx, 15.sp, FontWeight.Bold)
                            if (l.note.isNotEmpty()) Body(l.note, c.mu, 13.sp)
                        }
                    }
                    if (long) Column(row) { number(Modifier); label() }
                    else Row(row, verticalAlignment = Alignment.CenterVertically) { number(Modifier.width(84.dp)); label() }
                }
                if (!country.known) Body(tr("Garud has no checked numbers for this country. 112 works from mobile phones in most of the world and is passed to the local service."), c.orange, 14.sp)
                Body(tr("A tap opens the phone app with the number typed in. You press call. Say: paragliding accident, where, what happened, how many hurt."), c.mu, 13.sp)
            }
        }

        // 4. Tell someone.
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Kicker(tr("Tell someone"))
                if (contact != null) {
                    SosHoldButton(tr("Hold to text {0}", contact.name), holdMs = 1200, onDone = onText)
                    Body(tr("Opens your messaging app with your position, a map link, height and time. You press send."), c.mu, 13.sp)
                } else {
                    Body(tr("No emergency contact saved."), c.orange, 15.sp, FontWeight.Bold)
                }
                if (onContact != null) WidePillOn(if (contact != null) tr("Emergency contact: {0}", contact.name) else tr("Set an emergency contact"), onContact)
                CancelAlertPart()
            }
        }

        // 5. The nearest road, landing field and hut.
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Kicker(tr("Nearest help on the ground"))
                if (fix == null) Body(tr("Needs your position."), c.mu, 14.sp)
                for (p in help) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Arrow(p.bearing, c.tx)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.title + if (p.name.isNotEmpty()) " · " + p.name else "", color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Kicker(EmergencyPlaces.line(p), c.mu)
                        }
                        if (p.phone.isNotEmpty()) Pill(tr("Call"), { onCall(p.phone) }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                    }
                }
                helpNote?.let { Body(it, c.mu, 13.sp) }
                Body(tr("Straight lines, north up, from OpenStreetMap: a road can be closed, a hut locked, a path missing. Times are a rough guide."), c.mu, 13.sp)
            }
        }

        // 6. What to do.
        Kicker(tr("What to do"), c.mu, Modifier.padding(top = 6.dp, start = 4.dp))
        for (card in EmergencyAdvice.cards()) AdviceCard(card, card.key == openCard)

        Box(Modifier.padding(horizontal = 4.dp)) {
            Body(tr("Garud calls nobody and sends nothing by itself. This page is an aid written by pilots, not by a rescue service: follow the dispatcher and your training first.") +
                " " + EmergencyPlaces.CREDIT + ".", c.mu, 13.sp)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun BigFigure(text: String) {
    Text(text, color = LocalBento.current.heroTx, fontSize = 38.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold,
        fontFamily = InterTight, letterSpacing = (-0.5).sp, maxLines = 1)
}

@Composable
private fun Chip(text: String, color: Color) {
    Text(text, color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color).padding(horizontal = 8.dp, vertical = 3.dp))
}

@Composable
private fun HeroPill(text: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(48.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.14f)).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1) }
}

/** A wide button on a tile: the page colour, so it stands out from the tile. */
@Composable
private fun WidePillOn(text: String, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(16.dp)).background(c.bg).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** A small arrow pointing to [bearing], north up. */
@Composable
private fun Arrow(bearing: Double, color: Color) {
    val c = LocalBento.current
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(c.bg), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp)) {
            val a = Math.toRadians(bearing)
            val r = size.minDimension / 2
            val cx = size.width / 2; val cy = size.height / 2
            fun at(deg: Double, k: Float) = Offset(cx + (Math.sin(a + Math.toRadians(deg)) * r * k).toFloat(), cy - (Math.cos(a + Math.toRadians(deg)) * r * k).toFloat())
            val tip = at(0.0, 1f); val tail = at(180.0, 0.9f)
            drawLine(color, tail, tip, strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
            drawLine(color, tip, at(150.0, 0.55f), strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
            drawLine(color, tip, at(-150.0, 0.55f), strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun AdviceCard(card: EmergencyCard, startOpen: Boolean) {
    val c = LocalBento.current
    var open by remember { mutableStateOf(startOpen) }
    BTile(Modifier.fillMaxWidth(), onClick = { open = !open }, pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(card.title, color = c.tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                Text(if (open) "–" else "+", color = c.mu, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            if (open) {
                if (card.key == "heli" || card.key == "whistle") Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SignalFigure(true, tr("Yes, I need help"), Modifier.weight(1f))
                    SignalFigure(false, tr("No, I am fine"), Modifier.weight(1f))
                }
                card.lines.forEachIndexed { i, line ->
                    Row {
                        Text("${i + 1}", color = c.orange, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.width(20.dp))
                        Body(line, c.tx, 15.sp)
                    }
                }
            }
        }
    }
}

/** The two arm signals to a helicopter: both arms up (a Y) for yes, one up and one down (an N) for no. */
@Composable
private fun SignalFigure(yes: Boolean, label: String, modifier: Modifier) {
    val c = LocalBento.current
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(c.bg).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(64.dp).semantics { contentDescription = label }) {
            val w = size.width; val h = size.height
            val s = 3.dp.toPx()
            val col = c.tx
            val neck = Offset(w / 2, h * 0.34f); val hip = Offset(w / 2, h * 0.64f)
            drawCircle(col, h * 0.09f, Offset(w / 2, h * 0.2f))
            drawLine(col, neck, hip, s, StrokeCap.Round)
            drawLine(col, hip, Offset(w * 0.36f, h * 0.96f), s, StrokeCap.Round)
            drawLine(col, hip, Offset(w * 0.64f, h * 0.96f), s, StrokeCap.Round)
            val sh = Offset(w / 2, h * 0.4f)
            drawLine(col, sh, Offset(w * 0.2f, h * 0.1f), s, StrokeCap.Round)
            drawLine(col, sh, if (yes) Offset(w * 0.8f, h * 0.1f) else Offset(w * 0.8f, h * 0.7f), s, StrokeCap.Round)
        }
        Text(label, color = if (yes) SosRed else c.ok, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 2)
    }
}

/** Every country Garud has checked numbers for; the first row goes back to the country the phone is in. */
@Composable
private fun CountryPicker(current: String, detected: String, onPick: (String?) -> Unit, onClose: () -> Unit) {
    val c = LocalBento.current
    Dialog(onDismissRequest = onClose) {
        Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Which country are you in?"), color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PickRow(tr("Where the phone is now: {0}", EmergencyNumbers.name(detected, Lang.locale)), false) { onPick(null) }
                for (code in EmergencyNumbers.codes.sortedBy { EmergencyNumbers.name(it, Lang.locale) })
                    PickRow(EmergencyNumbers.name(code, Lang.locale) + " · " + EmergencyNumbers.of(code).main, code == current) { onPick(code) }
            }
            WidePill(tr("Close"), onClose)
        }
    }
}

@Composable
private fun PickRow(text: String, on: Boolean, onClick: () -> Unit) {
    val c = LocalBento.current
    Text(text, color = if (on) Color.White else c.tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) c.orange else c.bg)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp))
}
