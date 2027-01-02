package com.paraglidingatlas.garud.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.Account
import com.paraglidingatlas.garud.data.AccountPage
import com.paraglidingatlas.garud.data.AccountState
import com.paraglidingatlas.garud.data.AccountStore
import com.paraglidingatlas.garud.data.CloudSync
import com.paraglidingatlas.garud.data.LiveResult
import com.paraglidingatlas.garud.data.ShareCard
import com.paraglidingatlas.garud.data.SyncStatus
import kotlinx.coroutines.launch
import com.paraglidingatlas.garud.l10n.tr

/** Where the sign-in is: asking for the email, or for the code that was sent to [email]. */
data class SignInStep(val email: String = "", val code: String = "", val codeSent: Boolean = false)

/**
 * Wave 8, 8.4: the optional account. Signed out: what an account is for, then email and a one-time code. Signed in:
 * what is in the cloud, the sync, the two switches, the flight pages on the web, sign out, and delete everything.
 * Spec: docs/specs/8.4.md.
 */
@Composable
fun AccountScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { AccountStore.install(); AccountStore.load(context) }
    val state by AccountStore.state.collectAsState()
    val sync by CloudSync.status.collectAsState()
    var step by remember { mutableStateOf(SignInStep()) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var pages by remember { mutableStateOf<List<AccountPage>>(emptyList()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var removePage by remember { mutableStateOf<AccountPage?>(null) }

    val uid = state.session?.userId
    // Step 28: whether Claude can connect at all yet (Garud's sign-in for outside programs is a switch on the server).
    var claudeOpen by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(uid) { if (uid != null) claudeOpen = AccountStore.api?.claudeOpen() }
    LaunchedEffect(uid, state.lastSyncMs) {
        pages = if (uid == null) emptyList() else (CloudSync.pages(context) as? LiveResult.Ok)?.value ?: pages
    }

    fun sendCode() {
        val email = Account.cleanEmail(step.email)
        val api = AccountStore.api
        when {
            api == null -> note = tr("Accounts are not set up in this build.")
            email == null -> note = tr("Check the email address.")
            else -> {
                busy = true; note = ""
                scope.launch {
                    val r = api.sendCode(email)
                    busy = false
                    when (r) {
                        is LiveResult.Ok -> { step = step.copy(email = email, code = "", codeSent = true); note = "" }
                        is LiveResult.Failed -> note = Account.words(r)
                    }
                }
            }
        }
    }

    fun signIn() {
        val email = Account.cleanEmail(step.email)
        val code = Account.cleanCode(step.code)
        if (email == null || code == null) { note = tr("Type the code from the email: digits only."); return }
        busy = true; note = ""
        scope.launch {
            val r = CloudSync.signIn(context, email, code)
            busy = false
            when (r) {
                is LiveResult.Ok -> { step = SignInStep(); note = "" }
                is LiveResult.Failed -> note = Account.words(r)
            }
        }
    }

    AccountContent(
        state = state, sync = sync, step = step, busy = busy, note = note, pages = pages,
        configured = AccountStore.api != null || state.signedIn,
        onBack = onBack,
        onEmail = { step = step.copy(email = it.take(254)) }, onCode = { step = step.copy(code = it.take(14)) },
        onSendCode = { if (!busy) sendCode() }, onSignIn = { if (!busy) signIn() },
        onOtherEmail = { step = SignInStep(); note = "" },
        onSyncNow = { note = ""; CloudSync.now(context) },
        onWifiOnly = { AccountStore.setWifiOnly(context, it); if (!it) CloudSync.poke(context) },
        onSyncSettings = { AccountStore.setSyncSettings(context, it); if (it) CloudSync.poke(context) },
        onFetchSettings = {
            if (!busy) { busy = true; note = ""; scope.launch { note = CloudSync.fetchSettings(context); busy = false } }
        },
        onOpenPage = { p -> if (!openLink(context, p.url)) note = tr("No browser on this phone could open the page.") },
        onRemovePage = { removePage = it },
        onSignOut = { confirmSignOut = true },
        onDelete = { confirmDelete = true },
        onWeb = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Account.WEB_URL))) } },
        claudeOpen = claudeOpen,
        onClaude = { flights, body ->
            if (!busy) { busy = true; note = ""; scope.launch { note = CloudSync.setClaude(context, flights, body).orEmpty(); busy = false } }
        },
        onClaudeAddress = {
            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
            cm?.setPrimaryClip(android.content.ClipData.newPlainText("Garud", com.paraglidingatlas.garud.data.ClaudeLink.address(com.paraglidingatlas.garud.BuildConfig.SUPABASE_URL)))
            note = tr("Copied. Paste it in Claude: Settings, Connectors, Add custom connector.")
        },
        onClaudePage = { if (!openLink(context, Account.WEB_URL.replace("/account/", "/claude/"))) note = tr("No browser on this phone could open the page.") }
    )

    removePage?.let { p ->
        BentoConfirm(
            title = tr("Remove this page from the web?"),
            text = tr("{0}, {1}. The link stops working for everyone who has it. The flight stays in your logbook.", p.site.ifBlank { tr("Flight") }, p.date),
            confirm = tr("Remove from the web"), dismiss = tr("Keep it"),
            onConfirm = {
                removePage = null
                scope.launch {
                    val r = CloudSync.removePage(context, p.id)
                    if (r.ok) pages = pages.filter { it.id != p.id } else if (r is LiveResult.Failed) note = Account.words(r)
                }
            },
            onDismiss = { removePage = null }
        )
    }
    if (confirmSignOut) {
        BentoConfirm(
            title = tr("Sign out on this phone?"),
            text = tr("Copying to the cloud stops. Your flights stay on this phone and in the cloud, and you can sign in again at any time."),
            confirm = tr("Sign out"), dismiss = tr("Stay signed in"),
            onConfirm = { confirmSignOut = false; scope.launch { CloudSync.signOut(context) } },
            onDismiss = { confirmSignOut = false }
        )
    }
    if (confirmDelete) {
        BentoConfirm(
            title = tr("Delete your account and everything in the cloud?"),
            text = tr("Every flight copy, your settings copy and your flight pages on the web are removed for good, and the account is closed. ") +
                tr("The flights on this phone stay. This cannot be undone."),
            confirm = tr("Delete it all"), dismiss = tr("Keep my account"),
            onConfirm = {
                confirmDelete = false
                busy = true; note = ""
                scope.launch {
                    val r = CloudSync.deleteAccount(context)
                    busy = false
                    if (r is LiveResult.Failed) note = tr("Not deleted yet. ") + Account.words(r)
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

/** The layout, apart from the service, so it can be checked without a phone. */
@Composable
fun AccountContent(
    state: AccountState, sync: SyncStatus, step: SignInStep, busy: Boolean, note: String, pages: List<AccountPage>,
    configured: Boolean,
    onBack: () -> Unit, onEmail: (String) -> Unit, onCode: (String) -> Unit, onSendCode: () -> Unit, onSignIn: () -> Unit,
    onOtherEmail: () -> Unit, onSyncNow: () -> Unit, onWifiOnly: (Boolean) -> Unit, onSyncSettings: (Boolean) -> Unit,
    onFetchSettings: () -> Unit, onOpenPage: (AccountPage) -> Unit, onRemovePage: (AccountPage) -> Unit,
    onSignOut: () -> Unit, onDelete: () -> Unit, onWeb: () -> Unit,
    /** Step 28: the Claude connector. [claudeOpen] null: not known yet. */
    claudeOpen: Boolean? = null, onClaude: (Boolean, Boolean) -> Unit = { _, _ -> }, onClaudeAddress: () -> Unit = {}, onClaudePage: () -> Unit = {}
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Settings"), tr("Account and cloud"), onBack)
        Spacer(Modifier.height(2.dp))
        val s = state.session
        if (s == null) SignedOut(state, step, busy, note, configured, onEmail, onCode, onSendCode, onSignIn, onOtherEmail)
        else SignedIn(state, s.email, sync, busy, note, pages, onSyncNow, onWifiOnly, onSyncSettings, onFetchSettings,
            onOpenPage, onRemovePage, onSignOut, onDelete, onWeb, claudeOpen, onClaude, onClaudeAddress, onClaudePage)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SignedOut(
    state: AccountState, step: SignInStep, busy: Boolean, note: String, configured: Boolean,
    onEmail: (String) -> Unit, onCode: (String) -> Unit, onSendCode: () -> Unit, onSignIn: () -> Unit, onOtherEmail: () -> Unit
) {
    val c = LocalBento.current
    if (state.note.isNotEmpty()) BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx) { Body(state.note, c.tx, 15.sp, FontWeight.SemiBold) }
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kicker(tr("You do not need an account"))
            Body(tr("Garud works fully without one. An account keeps a second copy of your logbook in the cloud, so a lost or new phone gets your flights back."), c.tx, 15.sp, FontWeight.SemiBold)
            Body(tr("Copied after you sign in: every real flight as the export zip keeps it (track, data, notes, voice notes), and, if you leave it on, your settings, gear log, places and tasks. ") +
                tr("Stored in the EU, private to your account: no other pilot can open it. Live tracking links and tour groups are not copied."), c.mu, 13.sp)
            Body(tr("No flight or setting is sent before you sign in. The flights and settings on this phone are copied into the account you sign in to. ") +
                tr("You can delete the account and everything in the cloud at any time, here or on the web."), c.mu, 13.sp)
        }
    }
    if (!configured) {
        BTile(Modifier.fillMaxWidth()) { Body(tr("Accounts are not set up in this build."), c.tx, 15.sp, FontWeight.SemiBold) }
        return
    }
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!step.codeSent) {
                BentoField(tr("Your email"), step.email, onEmail, hint = "name@example.com", keyboard = KeyboardType.Email, onTile = true)
                Body(tr("Garud emails you a one-time code. No password."), c.mu, 13.sp)
            } else {
                Kicker(tr("Code sent to"))
                Body(step.email, c.tx, 16.sp, FontWeight.Bold)
                BentoField(tr("The code from the email"), step.code, onCode, hint = tr("digits"), keyboard = KeyboardType.Number, onTile = true)
                Body(tr("It can take a minute and may land in spam. Ask for a new one if it does not come."), c.mu, 13.sp)
            }
        }
    }
    if (busy) BTile(Modifier.fillMaxWidth()) { Body(tr("Working…"), c.mu) }
    else if (!step.codeSent) WidePill(tr("Send me a code"), onSendCode, strong = true)
    else {
        WidePill(tr("Sign in"), onSignIn, strong = true)
        WidePill(tr("Send a new code"), onSendCode)
        WidePill(tr("Use another email"), onOtherEmail)
    }
    if (note.isNotEmpty()) Body(note, c.tx, 15.sp, FontWeight.Bold)
}

@Composable
private fun SignedIn(
    state: AccountState, email: String, sync: SyncStatus, busy: Boolean, note: String, pages: List<AccountPage>,
    onSyncNow: () -> Unit, onWifiOnly: (Boolean) -> Unit, onSyncSettings: (Boolean) -> Unit, onFetchSettings: () -> Unit,
    onOpenPage: (AccountPage) -> Unit, onRemovePage: (AccountPage) -> Unit, onSignOut: () -> Unit, onDelete: () -> Unit, onWeb: () -> Unit,
    claudeOpen: Boolean? = null, onClaude: (Boolean, Boolean) -> Unit = { _, _ -> }, onClaudeAddress: () -> Unit = {}, onClaudePage: () -> Unit = {}
) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Kicker(tr("Signed in as"), Color(0xFF9BA3AF))
            // The phone's own font: Inter Tight joins some letter pairs in an address.
            Text(email, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                if (state.lastSyncMs == 0L) tr("Not copied yet")
                else (if (state.cloudFlights == 1) "1 flight" else tr("{0} flights", state.cloudFlights)) + tr(" in the cloud"),
                color = Color.White, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight
            )
            if (state.lastSyncMs > 0L) Body(
                Account.sizeText(state.cloudBytes) + (if (state.cloudMaxBytes > 0) " of ${Account.sizeText(state.cloudMaxBytes)}" else "") +
                    tr(" · last copied {0}", ShareCard.dateText(state.lastSyncMs)), Color(0xFF9BA3AF), 13.sp)
        }
    }
    when {
        sync.running -> BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx) { Body(sync.text.ifEmpty { tr("Working…") }, c.tx, 15.sp, FontWeight.SemiBold) }
        busy -> BTile(Modifier.fillMaxWidth()) { Body(tr("Working…"), c.mu) }
        else -> WidePill(tr("Sync now"), onSyncNow, strong = true)
    }
    val line = note.ifEmpty { state.note }
    if (line.isNotEmpty() && !sync.running) Body(line, c.tx, 15.sp, FontWeight.Bold)

    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Kicker(tr("How it copies"))
            Toggle(tr("Only on Wi-Fi"), if (state.wifiOnly) tr("Mobile data is not used, except for \"Sync now\"") else tr("Mobile data is used too"), state.wifiOnly, onWifiOnly)
            Toggle(tr("Copy my settings too"), if (state.syncSettings) tr("Settings, SOS contact, gear, places, tasks") else tr("Only flights are copied"), state.syncSettings, onSyncSettings)
            Body(tr("Copies when Garud is open, never while a flight is being recorded. A flight you delete here while signed in is removed from the cloud at the next copy. ") +
                tr("Sample flights are never copied."), c.mu, 13.sp)
        }
    }
    if (!sync.running && !busy) WidePill(tr("Get my settings from the cloud"), onFetchSettings)

    // Step 28: the Claude connector. Off until the pilot switches it on; body data has its own switch.
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Kicker(tr("Ask Claude about your flying"))
            val cl = state.claude
            Toggle(tr("Let Claude read my flights"), com.paraglidingatlas.garud.data.ClaudeLink.words(cl.flights, cl.listed, cl.have), cl.flights) { onClaude(it, cl.body && it) }
            if (cl.flights) Toggle(tr("Body data too"), if (cl.body) tr("Pulse and your own stress rating are included") else tr("Pulse and stress stay on this phone"), cl.body) { onClaude(true, it) }
            if (claudeOpen == false) Body(tr("Not open yet: Garud's sign-in for Claude is not switched on. Your choice is kept for when it is."), c.warn, 14.sp, FontWeight.Bold)
            Body(tr("Claude reads a summary of each flight: date, site, time, distance, heights, climbs, wind, score, Garud's findings and your note. Not the track, not your position, not your contact. It cannot change anything. ") +
                tr("What it reads goes to Anthropic, the maker of Claude. Switch off and the summaries are removed from Garud's server at once."), c.mu, 13.sp)
            if (cl.flights) {
                Body(tr("In Claude: Settings, Connectors, Add custom connector, then paste Garud's address."), c.tx, 14.sp, FontWeight.SemiBold)
                Pill(tr("Copy Garud's address for Claude"), onClaudeAddress, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                Pill(tr("See what is connected, or disconnect"), onClaudePage, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
            }
        }
    }

    if (pages.isNotEmpty()) {
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Kicker(tr("Your flight pages on the web"))
                pages.forEach { p ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Body(listOf(p.site.ifBlank { tr("Flight") }, p.date).filter { it.isNotBlank() }.joinToString(", "), c.tx, 15.sp, FontWeight.Bold)
                        Body(tr("On the web until {0}", ShareCard.dateText(p.untilMs)), c.mu, 13.sp)
                        Pill(tr("Open the page"), { onOpenPage(p) }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                        Pill(tr("Remove from the web"), { onRemovePage(p) }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                    }
                }
            }
        }
    }

    if (!sync.running && !busy) {
        WidePill(tr("Sign out"), onSignOut)
        WidePill(tr("Delete my account and cloud data"), onDelete, color = c.pulse)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Body(tr("Deleting removes every copy in the cloud and closes the account. Flights on this phone stay. The same can be done without the app:"), c.mu, 13.sp)
        Pill(tr("Open the account page on the web"), onWeb, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
    }
}

/** Wave 8, 8.4: the "Account and cloud" settings section, called with one line from SettingsScreen. */
@Composable
fun AccountSection(onAccount: () -> Unit) {
    val c = LocalBento.current
    val state by AccountStore.state.collectAsState()
    Spacer(Modifier.height(4.dp))
    Text(tr("Account and cloud"), color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Pill(if (state.signedIn) tr("Your account") else tr("Sign in (optional)"), onAccount, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        Body(
            if (state.signedIn) tr("Signed in. Your flights are copied to the cloud when Garud is open.")
            else tr("A second copy of your logbook in the cloud, for a lost or new phone. Garud works without it."), c.mu, 12.sp)
    }
}
