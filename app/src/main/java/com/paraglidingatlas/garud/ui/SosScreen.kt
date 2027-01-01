package com.paraglidingatlas.garud.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.OpenAlerts
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.data.Tour
import kotlinx.coroutines.launch
import com.paraglidingatlas.garud.l10n.tr

/** Red for SOS only, so it is never confused with the orange of ordinary actions. */
val SosRed = Color(0xFFD7263D)

/** Opening the phone's own apps with the SOS text. Nothing is ever sent without the pilot pressing send. */
object SosActions {
    /** Opens the messaging app with the text addressed to the contact. False when no messaging app could open. */
    fun text(context: Context, number: String, message: String): Boolean {
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))).putExtra("sms_body", message)
        if (context !is Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { context.startActivity(i); true } catch (_: ActivityNotFoundException) { false }
    }

    /** Offers the text to any app: WhatsApp, Signal, email and so on. */
    fun share(context: Context, message: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
        val chooser = Intent.createChooser(send, tr("Send your position"))
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    /** Opens the phone app with the emergency number typed in, ready to call. */
    fun dial(context: Context, number: String = "112") {
        val i = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))
        try { context.startActivity(i) } catch (_: ActivityNotFoundException) {}
    }
}

/** Setting up SOS on the ground: the emergency contact, what SOS does, and a test. */
@Composable
fun SosScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val saved by Sos.contact.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf(saved?.name ?: "") }
    var number by remember { mutableStateOf(saved?.number ?: "") }
    var notice by remember { mutableStateOf<String?>(null) }

    // Picking a phone number from contacts grants access to that one entry, with no contacts permission.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val uri = r.data?.data ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.query(uri, arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER
            ), null, null, null)?.use { cur ->
                if (cur.moveToFirst()) { name = cur.getString(0) ?: name; number = cur.getString(1) ?: number }
            }
        }
    }

    fun save(): Sos.Contact? {
        val clean = Sos.cleanNumber(number)
        if (clean == null) { notice = tr("Type a full phone number, with the country code if they are abroad (+47…)."); return null }
        val c = Sos.Contact(name.trim().ifEmpty { tr("Emergency contact") }, clean)
        Sos.set(context, c)
        notice = tr("Saved.")
        return c
    }

    SosContent(
        name = name, number = number, saved = saved, notice = notice,
        onName = { name = it }, onNumber = { number = it },
        onBack = onBack,
        onPick = {
            val i = Intent(Intent.ACTION_PICK).setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE)
            try { pick.launch(i) } catch (_: ActivityNotFoundException) { notice = tr("No contacts app found. Type the number instead.") }
        },
        onSave = { save() },
        onRemove = { Sos.set(context, null); name = ""; number = ""; notice = tr("Removed.") },
        onTest = {
            val c = save() ?: return@SosContent
            val loc = Here.lastKnown(context)
            val msg = Sos.message(loc?.latitude, loc?.longitude, loc?.takeIf { it.hasAltitude() }?.altitude,
                System.currentTimeMillis(), loc?.let { (System.currentTimeMillis() - it.time) / 1000 }, test = true)
            if (!SosActions.text(context, c.number, msg)) Toast.makeText(context, tr("No messaging app found"), Toast.LENGTH_LONG).show()
        }
    )
}

@Composable
fun SosContent(
    name: String, number: String, saved: Sos.Contact?, notice: String?,
    onName: (String) -> Unit, onNumber: (String) -> Unit,
    onBack: () -> Unit, onPick: () -> Unit, onSave: () -> Unit, onRemove: () -> Unit, onTest: () -> Unit
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Safety"), "SOS", onBack)
        Spacer(Modifier.height(2.dp))

        BTile(Modifier.fillMaxWidth(), bg = SosRed, fg = Color.White, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(if (saved != null) tr("Emergency contact") else tr("No contact saved"), Color.White.copy(alpha = 0.8f))
                Big(saved?.name ?: tr("Not set"), 30.sp, Color.White)
                saved?.let { Kicker(it.number, Color.White.copy(alpha = 0.8f)) }
            }
        }

        BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(tr("What SOS does"), c.softTx)
                Body(tr("Holding SOS in flight opens your messaging app with a text to this contact: your position, a map link, height and time. You press send."), c.tx, 15.sp)
                Body(tr("Garud does not call rescue services and sends nothing by itself. Without mobile signal the text cannot go. In an emergency, call the local emergency number (112 works from most phones)."), c.tx, 15.sp, FontWeight.Bold)
            }
        }

        BentoField(tr("Name"), name, onName, tr("Who to text"))
        BentoField(tr("Phone number"), number, onNumber, "+47 912 34 567", KeyboardType.Phone)
        notice?.let { Body(it, if (it == tr("Saved.") || it == tr("Removed.")) c.ok else c.orange, 14.sp) }
        WidePill(tr("Save contact"), onSave, strong = true)
        WidePill(tr("Pick from contacts"), onPick)
        WidePill(tr("Test: open the text now"), onTest)
        Body(tr("The test text starts with “TEST ONLY” and uses where the phone is now."), c.mu, 13.sp)
        if (saved != null) WidePill(tr("Remove contact"), onRemove, color = SosRed)
        Spacer(Modifier.height(16.dp))
    }
}

/**
 * The SOS card in flight: hold to open the text, or share the position with any app.
 * [message] is built from the live position at the moment the card opens.
 */
@Composable
fun SosSheet(contact: Sos.Contact?, positionLine: String, onText: () -> Unit, onShare: () -> Unit, onCall: () -> Unit, onClose: () -> Unit, onMore: (() -> Unit)? = null) {
    val c = LocalBento.current
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onClose)) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(26.dp)).background(c.bg).clickable(enabled = false) {}.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("SOS", color = SosRed, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Body(positionLine, c.tx, 16.sp, FontWeight.Bold)
            val ctx = LocalContext.current
            if (contact != null) {
                // Wave 3, T1: the messaging app opens first; the SOS alert to the group goes in the background after.
                SosHoldButton(tr("Hold to text {0}", contact.name), holdMs = 1500, onDone = { onText(); com.paraglidingatlas.garud.record.TourWatch.onSosSent(ctx, com.paraglidingatlas.garud.data.Settings.state.value.liveOn) })
            } else {
                Body(tr("No emergency contact saved. Share your position instead, or set a contact on the ground under SOS."), c.orange, 14.sp)
            }
            WidePill(tr("Share position with any app"), onShare)
            WidePill(tr("Call 112"), onCall, color = SosRed)
            // Step 24: the whole Emergency page, for the position to read out, the country's numbers and what to do.
            if (onMore != null) WidePill(tr("Position to read out, numbers, what to do"), onMore)
            CancelAlertPart() // Wave 3, review fix 1: an SOS alert sent to the live service can be taken back
            Body(tr("Garud sends nothing by itself and does not alert rescue services."), c.mu, 13.sp)
            WidePill(tr("Close"), onClose)
        }
    }
}

/**
 * Wave 3 (review fix 1): while an SOS or crash alert this phone sent is open on the live service, "I'm OK:
 * cancel the alert" closes it (retried while there is no signal), so the guide and the live link stop showing it.
 * Shows nothing when no alert is open. Used on the SOS card, the Tour screen and the after-landing buttons.
 */
@Composable
fun CancelAlertPart() {
    if (androidx.compose.ui.platform.LocalInspectionMode.current) return
    val c = LocalBento.current
    val ctx = LocalContext.current
    val open by OpenAlerts.state.collectAsStateWithLifecycle()
    val busy by OpenAlerts.busy.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { OpenAlerts.ensureLoaded(ctx) }
    }
    var note by remember { mutableStateOf<String?>(null) }
    if (open.isEmpty() && note == null) return
    if (open.isNotEmpty()) {
        val what = if (com.paraglidingatlas.garud.data.AlertKind.SOS in open) tr("An SOS alert") else tr("A crash alert")
        Body(tr("{0} from this phone is open on your live link.", what), c.tx, 14.sp, FontWeight.Bold)
        WidePill(if (busy) tr("Cancelling the alert…") else tr("I'm OK: cancel the alert"), {
            if (!busy) {
                note = null
                Tour.cancelAlerts(ctx) { ok ->
                    note = if (ok) tr("Alert cancelled.") else tr("Could not cancel it yet. Garud tries again when there is signal.")
                }
            }
        }, strong = true)
        if (busy) Body(tr("Without signal Garud keeps trying every 30 seconds."), c.mu, 13.sp)
    }
    note?.let { Body(it, if (it == tr("Alert cancelled.")) c.ok else c.orange, 14.sp, FontWeight.Bold) }
}

/**
 * Hold to send, for SOS: a solid red button with white text on any card, light or dark. The fill darkens
 * from the left while held; [onDone] runs once the hold is complete.
 */
@Composable
fun SosHoldButton(text: String, holdMs: Int = 1500, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(20.dp)).background(SosRed)
            .semantics { contentDescription = text }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val job = scope.launch {
                        progress.animateTo(1f, tween((holdMs * (1f - progress.value)).toInt(), easing = LinearEasing))
                        onDone()
                        progress.snapTo(0f)
                    }
                    tryAwaitRelease()
                    if (progress.value < 1f) {
                        job.cancel()
                        scope.launch { progress.animateTo(0f, tween(200)) }
                    }
                })
            },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(progress.value).background(Color(0xFF8E1222)))
        Text(text, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    }
}
