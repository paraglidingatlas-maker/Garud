package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.Daylight
import com.paraglidingatlas.garud.data.DueBack
import com.paraglidingatlas.garud.data.DueBackLogic
import com.paraglidingatlas.garud.data.DueBackLogic.Phase
import com.paraglidingatlas.garud.data.DuePlan
import com.paraglidingatlas.garud.data.EmergencyNumbers
import com.paraglidingatlas.garud.data.Live
import com.paraglidingatlas.garud.data.LiveIdentity
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.l10n.tr
import kotlinx.coroutines.delay

/** Step 25: what a plan's state means in words, for the screen, the home card and the tests. Pure. */
object DueBackWords {
    fun who(p: DuePlan): String = p.contact.ifBlank { tr("your contact") }

    /** The headline. */
    fun title(p: DuePlan, nowMs: Long): String = when (DueBackLogic.phase(p, nowMs)) {
        Phase.DONE, Phase.NONE -> tr("Checked in at {0}", DueBackLogic.clock(p.checkedMs ?: nowMs))
        else -> tr("Back by {0}", DueBackLogic.clock(p.dueMs))
    }

    /** One honest line on who is told and when, or why nobody is. */
    fun line(p: DuePlan, nowMs: Long): String {
        val phase = DueBackLogic.phase(p, nowMs)
        if (phase == Phase.DONE || phase == Phase.NONE) return when {
            !p.synced -> tr("Not sent yet: no signal. Garud keeps trying.")
            p.alerted -> tr("{0} had been told and now gets the all-clear.", who(p))
            else -> tr("Nobody was told. The watch is over.")
        }
        return when {
            p.refused -> tr("This plan never reached Garud's server before its time passed. Nobody is watching it.")
            !p.synced -> tr("Not sent yet: no signal. Nobody is watching until it is sent.")
            p.email.isEmpty() -> tr("No e-mail address for {0}: Garud tells nobody by itself. The link page shows you as overdue from {1}.", who(p), DueBackLogic.clock(p.tellMs))
            p.mail == false -> tr("Garud's e-mail is not switched on yet: nobody is told by e-mail. The link page shows you as overdue from {0}.", DueBackLogic.clock(p.tellMs))
            phase == Phase.TOLD -> tr("{0} is being told now, with your last position. Check in as soon as you can.", who(p))
            else -> tr("{0} gets an e-mail at {1} unless you check in.", who(p), DueBackLogic.clock(p.tellMs))
        }
    }

    fun warn(p: DuePlan, nowMs: Long): Boolean {
        val phase = DueBackLogic.phase(p, nowMs)
        return p.open && (p.refused || !p.synced || p.email.isEmpty() || p.mail == false || phase == Phase.LATE || phase == Phase.TOLD)
    }

    fun choice(c: DueBackLogic.Choice): String =
        if (c.hours == null) tr("Sunset · {0}", DueBackLogic.clock(c.dueMs)) else tr("In {0} h · {1}", c.hours, DueBackLogic.clock(c.dueMs))
}

@Composable
fun DueBackScreen(onBack: () -> Unit, onContact: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { DueBack.load(context) }
    val plan by DueBack.plan.collectAsStateWithLifecycle()
    val contact by Sos.contact.collectAsStateWithLifecycle()
    val prefs by Settings.state.collectAsStateWithLifecycle()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(15_000); now = System.currentTimeMillis(); DueBack.push(context) } }
    val here = remember { Here.lastKnown(context) }
    val sos = remember { EmergencyNumbers.of(EmergencyCountry.chosen(context) ?: EmergencyCountry.detected(context)).main }
    var email by rememberSaveable { mutableStateOf(Sos.email(context)) }
    val sunset = remember(now / 600_000) { here?.let { Daylight.of(it.latitude, it.longitude, now)?.setMs } }

    fun start(dueMs: Long) {
        DueBackLogic.cleanEmail(email)?.let { Sos.setEmail(context, it) }
        DueBack.set(context, dueMs, sos, here?.latitude, here?.longitude)
    }
    fun sendPlan(p: DuePlan) {
        val link = if (Live.configured) LiveIdentity.get(context).link else null
        val msg = DueBackLogic.planText(prefs.pilotName, p, link)
        val c = contact
        if (c == null || !SosActions.text(context, c.number, msg)) SosActions.share(context, msg)
    }
    DueBackContent(
        plan = plan, nowMs = now, contactName = contact?.name, email = email, sunsetMs = sunset, liveReady = Live.configured,
        onEmail = { email = it }, onBack = onBack, onContact = onContact,
        onStart = ::start,
        onMove = { addMin -> plan?.let { p -> start(DueBackLogic.roundUp(maxOf(p.dueMs, now) + addMin * 60_000L)) } },
        onSafe = { DueBack.checkIn(context) },
        onSend = { plan?.let(::sendPlan) },
        onDone = { DueBack.clear(context); onBack() }
    )
}

@Composable
fun DueBackContent(
    plan: DuePlan?, nowMs: Long, contactName: String?, email: String, sunsetMs: Long?, liveReady: Boolean = true,
    onEmail: (String) -> Unit = {}, onBack: () -> Unit = {}, onContact: () -> Unit = {}, onStart: (Long) -> Unit = {},
    onMove: (Int) -> Unit = {}, onSafe: () -> Unit = {}, onSend: () -> Unit = {}, onDone: () -> Unit = {}
) {
    val c = LocalBento.current
    val phase = DueBackLogic.phase(plan, nowMs)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Safety"), tr("Back by"), onBack)
        if (plan != null && phase != Phase.NONE) {
            val warn = DueBackWords.warn(plan, nowMs)
            BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Kicker(when (phase) {
                        Phase.DONE -> tr("Watch over")
                        Phase.TOLD -> tr("Overdue")
                        Phase.LATE -> tr("Past your time")
                        else -> tr("Garud is watching")
                    }, if (phase == Phase.TOLD || phase == Phase.LATE) c.orange else c.heroTx.copy(alpha = 0.7f))
                    Big(DueBackWords.title(plan, nowMs), 34.sp, c.heroTx)
                    Body(DueBackWords.line(plan, nowMs), if (warn) c.orange else c.heroTx, 15.sp, FontWeight.Bold)
                }
            }
            if (plan.open) {
                SosHoldButton(tr("Hold: I'm down safe"), holdMs = 700, onDone = onSafe)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (m in listOf(30, 60, 120)) Pill(if (m < 60) tr("+{0} min", m) else tr("+{0} h", m / 60), { onMove(m) },
                        Modifier.weight(1f).border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                }
                Pill(if (contactName != null) tr("Send {0} the plan", contactName) else tr("Send someone the plan"), onSend,
                    Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                Body(tr("The message says when you are back, when to worry and what to do then, with your link. It works even if Garud's server never hears from this phone again."), c.mu, 13.sp)
            } else {
                Pill(tr("Done"), onDone, Modifier.fillMaxWidth(), strong = true)
            }
        } else {
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Kicker(tr("What it does"))
                    Body(tr("Say when you will be back. If you have not checked in by then, Garud's server e-mails your contact half an hour later, with your last position. It works with a dead phone or no signal, because the server does it, not the phone."), c.tx, 15.sp)
                }
            }
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Kicker(tr("Who is told"))
                    if (contactName != null) Big(contactName, 22.sp, c.tx)
                    else Body(tr("No emergency contact saved."), c.orange, 15.sp, FontWeight.Bold)
                    val bad = DueBackLogic.cleanEmail(email) == null
                    BentoField(tr("Their e-mail address"), email, onEmail, hint = "name@example.com", keyboard = KeyboardType.Email, onTile = true, error = bad)
                    if (email.isBlank()) Body(tr("Without an address Garud tells nobody by itself."), c.orange, 13.sp)
                    Pill(if (contactName != null) tr("Change the contact") else tr("Set an emergency contact"), onContact,
                        Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                }
            }
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Kicker(tr("Back by"))
                    if (!liveReady) Body(Live.NOT_SET_UP_TEXT, c.orange, 15.sp, FontWeight.Bold)
                    for (ch in DueBackLogic.choices(nowMs, sunsetMs)) {
                        Pill(DueBackWords.choice(ch), { onStart(ch.dueMs) }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                    }
                    Body(tr("A tap starts the watch. You can move the time later with one tap, also from the reminder."), c.mu, 13.sp)
                }
            }
        }
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(tr("Good to know"))
                for (t in listOf(
                    tr("Garud reminds you 15 minutes before the time and at the time. Checking in is one tap, also from the lock screen."),
                    tr("Landing does not check you in: a phone cannot tell a good landing from a bad one."),
                    tr("While the plan runs, Garud sends your position during the flight. The last position is only as fresh as the last signal."),
                    tr("While Garud still sees you flying, the e-mail waits, three hours at most."),
                    tr("Setting, moving and checking in need signal. Without it the page says \"not sent yet\"."),
                    tr("An aid, not a rescue service. Tell people your plans as you always would.")
                )) Body("• $t", c.mu, 13.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** The home page: the running plan with its two buttons, or one line to set one. */
@Composable
fun DueBackHomeCard(onOpen: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { DueBack.load(context) }
    val plan by DueBack.plan.collectAsStateWithLifecycle()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    val c = LocalBento.current
    val p = plan
    val phase = DueBackLogic.phase(p, now)
    if (p == null || phase == Phase.NONE) {
        Pill(tr("Back by: tell someone when to expect you"), onOpen, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        return
    }
    val warn = DueBackWords.warn(p, now)
    BTile(Modifier.fillMaxWidth(), onClick = onOpen, pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kicker(tr("Safety"))
            Big(DueBackWords.title(p, now), 24.sp, if (phase == Phase.TOLD || phase == Phase.LATE) c.orange else c.tx)
            Body(DueBackWords.line(p, now), if (warn) c.orange else c.mu, 14.sp)
            if (p.open) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(tr("I'm down safe"), { DueBack.checkIn(context) }, Modifier.weight(1.4f), strong = true)
                Pill(tr("+{0} h", 1), { DueBack.set(context, DueBackLogic.roundUp(maxOf(p.dueMs, now) + 3_600_000L), null, null, null) },
                    Modifier.weight(1f).border(1.dp, c.ln, RoundedCornerShape(18.dp)))
            }
        }
    }
}
