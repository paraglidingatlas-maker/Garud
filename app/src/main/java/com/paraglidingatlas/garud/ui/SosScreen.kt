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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.Sos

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
        val chooser = Intent.createChooser(send, "Send your position")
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
        if (clean == null) { notice = "Type a full phone number, with the country code if they are abroad (+47…)."; return null }
        val c = Sos.Contact(name.trim().ifEmpty { "Emergency contact" }, clean)
        Sos.set(context, c)
        notice = "Saved."
        return c
    }

    SosContent(
        name = name, number = number, saved = saved, notice = notice,
        onName = { name = it }, onNumber = { number = it },
        onBack = onBack,
        onPick = {
            val i = Intent(Intent.ACTION_PICK).setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE)
            try { pick.launch(i) } catch (_: ActivityNotFoundException) { notice = "No contacts app found. Type the number instead." }
        },
        onSave = { save() },
        onRemove = { Sos.set(context, null); name = ""; number = ""; notice = "Removed." },
        onTest = {
            val c = save() ?: return@SosContent
            val loc = Here.lastKnown(context)
            val msg = Sos.message(loc?.latitude, loc?.longitude, loc?.takeIf { it.hasAltitude() }?.altitude,
                System.currentTimeMillis(), loc?.let { (System.currentTimeMillis() - it.time) / 1000 }, test = true)
            if (!SosActions.text(context, c.number, msg)) Toast.makeText(context, "No messaging app found", Toast.LENGTH_LONG).show()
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
        ScreenHeader("Safety", "SOS", onBack)
        Spacer(Modifier.height(2.dp))

        BTile(Modifier.fillMaxWidth(), bg = SosRed, fg = Color.White, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(if (saved != null) "Emergency contact" else "No contact saved", Color.White.copy(alpha = 0.8f))
                Big(saved?.name ?: "Not set", 30.sp, Color.White)
                saved?.let { Kicker(it.number, Color.White.copy(alpha = 0.8f)) }
            }
        }

        BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker("What SOS does", c.softTx)
                Body("Holding SOS in flight opens your messaging app with a text to this contact: your position, a map link, height and time. You press send.", c.tx, 15.sp)
                Body("Garud does not call rescue services and sends nothing by itself. Without mobile signal the text cannot go. In an emergency, call the local emergency number (112 works from most phones).", c.tx, 15.sp, FontWeight.Bold)
            }
        }

        BentoField("Name", name, onName, "Who to text")
        BentoField("Phone number", number, onNumber, "+47 912 34 567", KeyboardType.Phone)
        notice?.let { Body(it, if (it == "Saved." || it == "Removed.") c.ok else c.orange, 14.sp) }
        WidePill("Save contact", onSave, strong = true)
        WidePill("Pick from contacts", onPick)
        WidePill("Test: open the text now", onTest)
        Body("The test text starts with “TEST ONLY” and uses where the phone is now.", c.mu, 13.sp)
        if (saved != null) WidePill("Remove contact", onRemove, color = SosRed)
        Spacer(Modifier.height(16.dp))
    }
}

/**
 * The SOS card in flight: hold to open the text, or share the position with any app.
 * [message] is built from the live position at the moment the card opens.
 */
@Composable
fun SosSheet(contact: Sos.Contact?, positionLine: String, onText: () -> Unit, onShare: () -> Unit, onCall: () -> Unit, onClose: () -> Unit) {
    val c = LocalBento.current
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onClose)) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(26.dp)).background(c.bg).clickable(enabled = false) {}.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("SOS", color = SosRed, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Body(positionLine, c.tx, 16.sp, FontWeight.Bold)
            if (contact != null) {
                val ctx = LocalContext.current
                // Wave 3, T1: the messaging app opens first; the SOS alert to the group goes in the background after.
                HoldButton("Hold to text ${contact.name}", holdMs = 1500, onDone = { onText(); com.paraglidingatlas.garud.record.TourWatch.onSosSent(ctx, com.paraglidingatlas.garud.data.Settings.state.value.liveOn) }, fill = SosRed)
            } else {
                Body("No emergency contact saved. Share your position instead, or set a contact on the ground under SOS.", c.orange, 14.sp)
            }
            WidePill("Share position with any app", onShare)
            WidePill("Call 112", onCall, color = SosRed)
            Body("Garud sends nothing by itself and does not alert rescue services.", c.mu, 13.sp)
            WidePill("Close", onClose)
        }
    }
}
