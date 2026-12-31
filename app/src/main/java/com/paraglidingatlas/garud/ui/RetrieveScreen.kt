package com.paraglidingatlas.garud.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Retrieve
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.record.VoiceNoteRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.paraglidingatlas.garud.l10n.tr

/** What the retrieve screen shows, worked out from the flight. */
data class RetrieveInfo(val landedMs: Long, val lat: Double, val lon: Double, val altM: Double, val near: Retrieve.Near?, val test: Boolean)

fun retrieveInfo(flight: Flight, places: List<com.paraglidingatlas.garud.data.Place>): RetrieveInfo? {
    val last = flight.samples.lastOrNull() ?: return null
    return RetrieveInfo(
        VoiceNoteRules.landingPin(flight), last.lat, last.lon, last.gpsAlt,
        Retrieve.nearest(last.lat, last.lon, places), DemoFlights.isDemo(flight.summary.id)
    )
}

/** After landing: the "landed safely" text for the retrieve driver. Garud opens the messaging app; the pilot sends. */
@Composable
fun RetrieveScreen(id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val sos by Sos.contact.collectAsStateWithLifecycle()
    val places by Places.all.collectAsStateWithLifecycle()
    var flight by remember { mutableStateOf<Flight?>(null) }
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        val f = withContext(Dispatchers.IO) { FlightStore.load(context, id) }
        if (f == null || f.samples.isEmpty()) missing = true else flight = f
    }
    val info = remember(flight, places) { flight?.let { retrieveInfo(it, places) } }
    val u = LocalUnits.current
    val message = info?.let { Retrieve.message(it.landedMs, it.lat, it.lon, u.height(it.altM), it.near, it.test) }
    val contact = Retrieve.cleanNumber(prefs.retrieveNumber)?.let { Sos.Contact(prefs.retrieveName.ifBlank { tr("Retrieve") }, it) }

    RetrieveContent(
        message = message, missing = missing, test = info?.test == true, contact = contact, sos = sos,
        onBack = onBack,
        onSaveContact = { name, number ->
            val clean = Retrieve.cleanNumber(number)
            if (clean != null) Settings.update(context) { it.copy(retrieveName = name.trim().ifEmpty { tr("Retrieve") }, retrieveNumber = clean) }
            clean != null
        },
        onText = { c -> message?.let { if (!SosActions.text(context, c.number, it)) Toast.makeText(context, tr("No messaging app found"), Toast.LENGTH_LONG).show() } },
        onShare = { message?.let { SosActions.share(context, it) } },
        onCopy = {
            message?.let {
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(tr("Landed safely"), it))
                Toast.makeText(context, tr("Copied"), Toast.LENGTH_SHORT).show()
            }
        }
    )
}

/** The layout, apart from the phone's apps, so it can be checked without a phone. */
@Composable
fun RetrieveContent(
    message: String?, missing: Boolean, test: Boolean, contact: Sos.Contact?, sos: Sos.Contact?,
    onBack: () -> Unit,
    /** Saves the retrieve contact; false when the number is not a phone number. */
    onSaveContact: (String, String) -> Boolean,
    onText: (Sos.Contact) -> Unit, onShare: () -> Unit, onCopy: () -> Unit,
    startEditing: Boolean = false
) {
    val c = LocalBento.current
    var editing by remember { mutableStateOf(startEditing || contact == null) }
    var name by remember { mutableStateOf(contact?.name ?: "") }
    var number by remember { mutableStateOf(contact?.number ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("After landing"), tr("Retrieve"), onBack)
        Spacer(Modifier.height(2.dp))
        if (missing) {
            BTile(Modifier.fillMaxWidth()) { Body(tr("This flight could not be opened."), c.tx) }
            WidePill(tr("Back"), onBack, strong = true)
            return@Column
        }
        if (message == null) { Body(tr("Loading…"), c.mu); return@Column }

        // The text as the driver will read it.
        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Kicker(tr("The text"), Color(0xFF9BA3AF), Modifier.weight(1f))
                    if (test) Kicker(tr("Simulated flight"), c.lime)
                }
                Body(message, Color.White, 16.sp, FontWeight.SemiBold)
            }
        }

        // Who it goes to.
        if (!editing && contact != null) {
            BTile(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Kicker(tr("Retrieve driver"))
                        Big(contact.name, 24.sp)
                        Kicker(contact.number)
                    }
                    Pill(tr("Change"), { editing = true; name = contact.name; number = contact.number }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                }
            }
            WidePill(tr("Text {0}", contact.name), { onText(contact) }, strong = true)
        } else {
            BTile(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Kicker(if (contact == null) tr("Who picks you up? Saved for next time.") else tr("Retrieve driver"))
                    BentoField(tr("Name"), name, { name = it }, tr("e.g. Joseph"), onTile = true)
                    BentoField(tr("Phone number"), number, { number = it }, "+254 700 000000", KeyboardType.Phone, onTile = true)
                    error?.let { Body(it, c.orange, 14.sp) }
                    if (sos != null) Pill(tr("Same as SOS contact ({0})", sos.name), { name = sos.name; number = sos.number; error = null }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                    WidePill(tr("Save driver"), {
                        if (onSaveContact(name, number)) { editing = false; error = null }
                        else error = tr("Type a full phone number, with the country code (+254…).")
                    }, strong = true)
                }
            }
        }
        WidePill(tr("Share position (WhatsApp and others)"), onShare)
        WidePill(tr("Copy the text"), onCopy)
        Body(tr("Garud sends nothing by itself. Your messaging app opens with the text ready; you press send."), c.mu, 13.sp)
        Spacer(Modifier.height(16.dp))
    }
}
