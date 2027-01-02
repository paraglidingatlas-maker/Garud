package com.paraglidingatlas.garud.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.paraglidingatlas.garud.record.FlightRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import com.paraglidingatlas.garud.l10n.tr

/** One flight folder on the phone, with the stamp of its files. */
data class LocalFlight(val id: String, val stamp: String)

/** What one sync run will do. */
data class SyncPlan(
    /** Flights deleted on this phone: remove the cloud copy and mark it removed. */
    val remove: List<String>,
    /** Queued removals that no longer apply (the flight is on the phone again). */
    val keep: List<String>,
    val upload: List<String>,
    val download: List<String>
)

/** Wave 8, 8.4: the rules of the sync and the per-flight zip. Pure, so they can be tested. Spec: docs/specs/8.4.md. */
object Cloud {
    /** A flight zip above this is made again without voice notes and accelerometer peaks (the bucket takes 25 MB). */
    const val MAX_ZIP = 24L * 1024 * 1024

    /** A downloaded flight zip may unpack to this much at most. */
    const val MAX_UNPACKED = 300L * 1024 * 1024

    /**
     * What to do, given the real flights on the phone ([local]), the cloud's list, the stamp each flight had when this
     * phone last copied it up or down ([uploaded]), removals still to make ([pendingRemoval]) and cloud flights this
     * phone will not ask for again ([seen]).
     *
     *  - A queued removal is made, unless the flight is on the phone again.
     *  - A flight goes up when the cloud does not keep it, or it changed here since this phone last copied it. A flight
     *    the cloud marks removed never goes up: it was deleted on purpose, and this phone just keeps its copy.
     *  - A flight comes down when the cloud keeps it, it is not here, and it is neither queued for removal nor seen.
     */
    fun plan(
        local: List<LocalFlight>, cloud: List<CloudFlight>, uploaded: Map<String, String>,
        pendingRemoval: Set<String>, seen: Set<String>
    ): SyncPlan {
        val here = local.associateBy { it.id }
        val there = cloud.associateBy { it.id }
        val remove = pendingRemoval.filter { it !in here }.sorted()
        val keep = pendingRemoval.filter { it in here }.sorted()
        val upload = local.filter { f ->
            val c = there[f.id]
            when {
                c == null -> true
                c.removed -> false
                else -> c.stamp != f.stamp && uploaded[f.id] != f.stamp
            }
        }.map { it.id }.sorted()
        val download = cloud.filter { !it.removed && it.id !in here && it.id !in seen && it.id !in pendingRemoval }
            .sortedByDescending { it.startMs }.map { it.id }
        return SyncPlan(remove, keep, upload, download)
    }

    /** The files of a flight folder that are copied: the ones the export zip knows, without leftovers. */
    fun files(dir: File, lean: Boolean = false): List<File> =
        (dir.listFiles() ?: emptyArray()).filter { it.isFile && Backup.capFor(it.name) != null }
            .filter { !lean || !(it.name == FlightFiles.ACCEL || it.name.endsWith(".m4a")) }
            .sortedBy { it.name }

    /**
     * A stamp of the folder: file names, sizes and times. It changes when the pilot rates the flight, adds a note or
     * cuts the recording. 16 hex characters.
     */
    fun stamp(dir: File): String = hash(files(dir).joinToString("|") { "${it.name}:${it.length()}:${it.lastModified()}" })

    fun hash(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).take(8).joinToString("") { "%02x".format(it) }

    /** The stamp of the settings bundle: what would go into settings.zip, whatever the order. */
    fun settingsStamp(settings: JSONObject, extras: Map<String, String>): String =
        hash(canonical(settings) + extras.toSortedMap().entries.joinToString("") { "\u0000${it.key}\u0000${it.value}" })

    private fun canonical(o: JSONObject): String = o.keys().asSequence().sorted().joinToString(",", "{", "}") { k ->
        val v = o.get(k)
        "\"$k\":" + if (v is JSONObject) canonical(v) else v.toString()
    }

    /**
     * One flight as a zip in the export's form (`flights/<id>/<file>`), so [Backup.restore] reads it back with all
     * its checks. [lean] leaves out voice notes and accelerometer peaks. Returns the bytes written to the entries.
     */
    fun zipFlight(dir: File, out: OutputStream, lean: Boolean = false): Long {
        var bytes = 0L
        ZipOutputStream(out.buffered(64 * 1024)).use { zip ->
            for (f in files(dir, lean)) {
                val e = ZipEntry(Backup.FLIGHTS + dir.name + "/" + f.name)
                e.time = f.lastModified()
                zip.putNextEntry(e)
                bytes += f.inputStream().use { it.copyTo(zip, 64 * 1024) }
                zip.closeEntry()
            }
        }
        return bytes
    }

    /** "Copied 3 flights up and 1 down." / "Everything is in the cloud." */
    fun outcome(up: Int, down: Int, removed: Int, leftOut: Int, full: Boolean, serviceFull: Boolean = false): String {
        fun n(k: Int) = if (k == 1) "1 flight" else "$k flights"
        val parts = listOfNotNull(
            if (up > 0) tr("{0} copied up", n(up)) else null,
            if (down > 0) tr("{0} brought down", n(down)) else null,
            if (removed > 0) tr("{0} removed from the cloud", n(removed)) else null
        )
        val head = if (parts.isEmpty()) tr("Everything is in the cloud.") else parts.joinToString(", ").replaceFirstChar { it.uppercase() } + "."
        val tail = when {
            leftOut == 0 -> ""
            serviceFull -> tr("The cloud service is full for now: {0} left on the phone only.", n(leftOut))
            full -> tr("Your room in the cloud is full: {0} left on the phone only.", n(leftOut))
            else -> tr("{0} left on the phone only (too big, or refused).", n(leftOut))
        }
        return when {
            leftOut == 0 -> head
            parts.isEmpty() -> tail
            else -> "$head $tail"
        }
    }
}

/** What the sync is doing now, for the Account screen. */
data class SyncStatus(val running: Boolean = false, val text: String = "")

/**
 * Wave 8, 8.4: the run. Signed in, on the ground, and on Wi-Fi unless the pilot allowed mobile data or pressed
 * "Sync now": removals, then flights up, then flights down, then the settings and the flight pages. One run at a time.
 * It runs inside the app only (no background job).
 */
object CloudSync {
    const val DEBOUNCE_MS = 5_000L
    val WAITING_FOR_WIFI: String get() = tr("Waiting for Wi-Fi. Press \"Sync now\" to copy over mobile data.")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val refreshLock = Mutex()
    @Volatile private var pending: Job? = null
    @Volatile private var started = false

    private val _status = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = _status

    /** Never while recording or armed (rule 4 of the spec). */
    fun inAir(): Boolean = FlightRecorder.state.value.let { it.recording || it.armed }

    /** Called once from MainActivity: loads the account, listens for logbook changes, and asks for a first run. */
    fun start(context: Context) {
        val app = context.applicationContext
        AccountStore.install()
        AccountStore.load(app)
        if (!started) {
            started = true
            scope.launch { FlightStore.changes.drop(1).collect { poke(app) } }
        }
        poke(app)
    }

    /** Asks for a run in a few seconds; a later call within that time replaces it. */
    fun poke(context: Context) {
        val app = context.applicationContext
        if (AccountStore.session(app) == null) return
        pending?.cancel()
        pending = scope.launch {
            delay(DEBOUNCE_MS)
            run(app, force = false)
        }
    }

    /** "Sync now": at once, on mobile data too. */
    fun now(context: Context) {
        val app = context.applicationContext
        pending?.cancel()
        pending = scope.launch { run(app, force = true) }
    }

    fun unmetered(context: Context): Boolean = try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
    } catch (_: Exception) {
        false
    }

    /**
     * Runs [call] with a valid access token: renewed first when it is about to run out, and once more when the
     * service says it is no longer good. A session the service will not renew is forgotten (signed out).
     */
    suspend fun <T> authed(context: Context, api: AccountApi, call: suspend (String) -> LiveResult<T>): LiveResult<T> {
        var s = AccountStore.session(context) ?: return LiveResult.Failed(Account.NOT_SIGNED_IN)
        if (System.currentTimeMillis() > s.expiresAtMs - 60_000) {
            when (val r = renew(context, api, s)) {
                is LiveResult.Ok -> s = r.value
                is LiveResult.Failed -> return r
            }
        }
        val first = call(s.access)
        if (first is LiveResult.Failed && first.code == Account.NOT_SIGNED_IN) {
            // The account no longer exists (deleted on the web or another phone): this phone is signed out.
            AccountStore.clear(context, tr("This account no longer exists. Your flights are still on this phone."))
            return first
        }
        if (first !is LiveResult.Failed || first.code != Account.AUTH) return first
        return when (val r = renew(context, api, s)) {
            is LiveResult.Ok -> call(r.value.access)
            is LiveResult.Failed -> r
        }
    }

    private suspend fun renew(context: Context, api: AccountApi, used: Session): LiveResult<Session> = refreshLock.withLock {
        // Another call may have renewed it while this one waited.
        val current = AccountStore.session(context) ?: return@withLock LiveResult.Failed(Account.NOT_SIGNED_IN)
        if (current.access != used.access && System.currentTimeMillis() < current.expiresAtMs - 60_000) return@withLock LiveResult.Ok(current)
        when (val r = api.refresh(current)) {
            is LiveResult.Ok -> { AccountStore.setSession(context, r.value); r }
            is LiveResult.Failed -> {
                if (r.code == Account.AUTH) AccountStore.clear(context, tr("You were signed out. Sign in again to keep copying flights to the cloud."), keepRemovals = true)
                r
            }
        }
    }

    private fun say(text: String) { _status.value = SyncStatus(true, text) }

    /** One run. Returns the line it left on the Account screen, or null when it did not run. Never throws. */
    suspend fun run(context: Context, force: Boolean): String? {
        val app = context.applicationContext
        val api = AccountStore.api ?: return null
        val state = AccountStore.state.value
        if (state.session == null || inAir()) return null
        if (!force && state.wifiOnly && !unmetered(app)) {
            // Said once, so the pilot knows why nothing is copied; "Sync now" goes ahead on mobile data.
            if (state.lastSyncMs == 0L && state.note != WAITING_FOR_WIFI) AccountStore.setNote(app, WAITING_FOR_WIFI)
            return null
        }
        return mutex.withLock {
            try {
                say(tr("Looking at the cloud…"))
                val note = withContext(Dispatchers.IO) { runLocked(app, api) }
                if (AccountStore.session(app) != null && note != null) AccountStore.setNote(app, note)
                note
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                AccountStore.setNote(app, tr("The sync stopped on a fault. It tries again the next time Garud opens."))
                null
            } finally {
                _status.value = SyncStatus()
            }
        }
    }

    private fun stopNote(r: LiveResult.Failed): String = when {
        r.code == Account.AUTH || r.code == Account.NOT_SIGNED_IN -> tr("You were signed out. Sign in again to keep copying flights to the cloud.")
        r.offline -> tr("No signal: the sync goes on the next time Garud is open and online.")
        else -> tr("The sync stopped: ") + Account.words(r)
    }

    private suspend fun runLocked(app: Context, api: AccountApi): String? {
        val uid = AccountStore.session(app)?.userId ?: return null
        val root = ImportStore.flights(app)
        val list = when (val r = authed(app, api) { api.list(it) }) {
            is LiveResult.Ok -> r.value
            is LiveResult.Failed -> return stopNote(r)
        }
        val dirs = Backup.flightDirs(root, includeSamples = false).associateBy { it.name }
        val local = dirs.values.map { LocalFlight(it.name, Cloud.stamp(it)) }
        val stamps = local.associate { it.id to it.stamp }
        val plan = Cloud.plan(local, list.flights, AccountStore.uploaded(app), AccountStore.pendingRemoval(app), AccountStore.seen(app))
        val tmp = File(app.cacheDir, "cloud").apply { mkdirs() }
        var up = 0; var down = 0; var removed = 0; var leftOut = 0; var full = false; var refused = 0; var serviceFull = false

        plan.keep.forEach { AccountStore.removalDone(app, it) }
        for (id in plan.remove) {
            if (inAir()) return null
            say(tr("Removing from the cloud…"))
            val r1 = authed(app, api) { api.removeFiles(it, listOf(Account.flightPath(uid, id))) }
            if (r1 is LiveResult.Failed) return stopNote(r1)
            val r2 = authed(app, api) { api.markRemoved(it, id) }
            if (r2 is LiveResult.Failed) return stopNote(r2)
            AccountStore.removalDone(app, id)
            removed++
        }

        // Flights already in the cloud with the stamp they have here need no copy: remember that.
        val known = list.flights.associateBy { it.id }
        for (f in local) if (known[f.id]?.let { !it.removed && it.stamp == f.stamp } == true) AccountStore.setUploaded(app, f.id, f.stamp)

        plan.upload.forEachIndexed { i, id ->
            if (inAir()) return null
            if (full) { leftOut++; return@forEachIndexed }
            say(tr("Copying up {0} of {1}…", i + 1, plan.upload.size))
            val dir = dirs[id] ?: return@forEachIndexed
            val summary = FlightFiles.readSummary(dir) ?: return@forEachIndexed
            val zip = File(tmp, "up.zip")
            try {
                zip.outputStream().use { Cloud.zipFlight(dir, it) }
                if (zip.length() > Cloud.MAX_ZIP) zip.outputStream().use { Cloud.zipFlight(dir, it, lean = true) }
                if (zip.length() > Cloud.MAX_ZIP) { leftOut++; return@forEachIndexed }
                when (val r = authed(app, api) { api.upload(it, Account.flightPath(uid, id), zip) }) {
                    is LiveResult.Ok -> {}
                    is LiveResult.Failed -> {
                        if (r.code != Account.REFUSED && r.code != "too_large") return stopNote(r)
                        // The storage rule refused: no room left, or this one file. Ask how much room is used.
                        val nowList = (authed(app, api) { api.list(it) } as? LiveResult.Ok)?.value
                        refused++
                        val mineFull = nowList != null && nowList.maxBytes > 0 && nowList.bytes + SupabaseAccountApi.MAX_FILE > nowList.maxBytes
                        if (mineFull) full = true else if (refused >= 3) { full = true; serviceFull = true }
                        leftOut++
                        return@forEachIndexed
                    }
                }
                val stamp = stamps[id] ?: return@forEachIndexed
                val entry = CloudFlight(id, summary.startMs, summary.durationS.coerceIn(0, 7L * 86400).toInt(),
                    summary.distanceKm.toDouble().takeIf { it.isFinite() && it >= 0 }?.coerceAtMost(5000.0) ?: 0.0, zip.length(), stamp)
                when (val r = authed(app, api) { api.put(it, entry) }) {
                    is LiveResult.Ok -> { AccountStore.setUploaded(app, id, stamp); up++ }
                    is LiveResult.Failed -> { if (r.code == Account.FULL) { full = true; leftOut++ } else return stopNote(r) }
                }
            } finally {
                zip.delete()
            }
        }

        plan.download.forEachIndexed { i, id ->
            if (inAir()) return null
            say(tr("Bringing down {0} of {1}…", i + 1, plan.download.size))
            val zip = File(tmp, "down.zip")
            try {
                when (val r = authed(app, api) { api.download(it, Account.flightPath(uid, id), zip) }) {
                    is LiveResult.Ok -> {}
                    is LiveResult.Failed -> {
                        if (r.code == Account.NO_FILE) { AccountStore.addSeen(app, id); return@forEachIndexed }
                        return stopNote(r)
                    }
                }
                // Only this flight is taken from the zip, and it may not unpack to more than a flight can be.
                val res = zip.inputStream().use { Backup.restore(it, root, ImportStore.tmp(app, "cloud"), onlyId = id, maxTotal = Cloud.MAX_UNPACKED) }
                if (res.error == null && id in res.addedIds) {
                    AccountStore.setUploaded(app, id, Cloud.stamp(File(root, id)))
                    down++
                } else {
                    AccountStore.addSeen(app, id) // the same flight is here already, or the zip did not read
                }
            } finally {
                zip.delete()
            }
        }
        if (down > 0) FlightStore.changed()

        syncSettings(app, api, uid, tmp)
        claimPages(app, api)
        syncClaude(app, api, dirs, stamps)

        val after = if (up + down + removed == 0) list else (authed(app, api) { api.list(it) } as? LiveResult.Ok)?.value
        val note = Cloud.outcome(up, down, removed, leftOut, full, serviceFull)
        AccountStore.setResult(app, System.currentTimeMillis(), note, after ?: list, leftOut)
        return note
    }

    /** Copies the settings bundle up when it changed. A failure here never stops the run. */
    private suspend fun syncSettings(app: Context, api: AccountApi, uid: String, tmp: File) {
        if (!AccountStore.state.value.syncSettings || inAir()) return
        runCatching {
            val (settings, extras) = com.paraglidingatlas.garud.ui.settingsBundle(app)
            val stamp = Cloud.settingsStamp(settings, extras)
            if (stamp == AccountStore.settingsStamp(app)) return
            say(tr("Copying your settings…"))
            val zip = File(tmp, "settings.zip")
            try {
                val empty = File(tmp, "none").apply { mkdirs() }
                zip.outputStream().use { Backup.export(empty, it, settings, includeSamples = false, extras = extras) }
                if (authed(app, api) { api.upload(it, Account.settingsPath(uid), zip) }.ok) AccountStore.setSettingsStamp(app, stamp)
            } finally {
                zip.delete()
            }
        }
    }

    /**
     * Step 28: sends the summaries Claude reads, for flights in the cloud whose summary is missing or out of date.
     * Only with "Let Claude read my flights" on. A failure here never stops the run.
     */
    private suspend fun syncClaude(app: Context, api: AccountApi, dirs: Map<String, File>, stamps: Map<String, String>) {
        if (inAir()) return
        runCatching {
            // The server has the switches: another phone of the same pilot may have set them.
            val first = (authed(app, api) { api.claudeState(it, AccountStore.state.value.claude.flights) } as? LiveResult.Ok)?.value ?: return
            AccountStore.setClaude(app, first)
            if (!first.flights) return
            val st = if (first.stamps != null) first else (authed(app, api) { api.claudeState(it, true) } as? LiveResult.Ok)?.value ?: return
            val due = ClaudeLink.due(stamps, st.stamps.orEmpty()).take(ClaudeLink.MAX_A_RUN)
            var sent = 0
            for (ids in due.chunked(ClaudeLink.BATCH)) {
                if (inAir()) break
                say(tr("Preparing flights for Claude…"))
                val items = org.json.JSONArray()
                for (id in ids) {
                    val dir = dirs[id] ?: continue
                    val f = FlightFiles.read(dir) ?: continue
                    items.put(JSONObject().put("id", id).put("stamp", stamps[id])
                        .put("summary", ClaudeLink.summary(f, XcStore.cached(app, id), FlightFiles.readTask(dir), java.util.TimeZone.getDefault(), st.body)))
                }
                if (items.length() == 0) continue
                if (!authed(app, api) { api.putSummaries(it, items) }.ok) break
                sent += items.length()
            }
            if (sent > 0) (authed(app, api) { api.claudeState(it, false) } as? LiveResult.Ok)?.value?.let { AccountStore.setClaude(app, it) }
        }
    }

    /** Step 28: sets the two Claude switches on the server, then sends or removes the summaries. Returns a line on failure. */
    suspend fun setClaude(context: Context, flights: Boolean, body: Boolean): String? {
        val app = context.applicationContext
        val api = AccountStore.api ?: return tr("Accounts are not set up in this build.")
        AccountStore.session(app) ?: return null
        val profile = if (flights) ClaudeLink.profile(Settings.state.value) else null
        return when (val r = authed(app, api) { api.claudeSet(it, flights, flights && body, profile) }) {
            is LiveResult.Ok -> { AccountStore.setClaude(app, r.value); if (flights) now(app); null }
            is LiveResult.Failed -> Account.words(r)
        }
    }

    /** Ties this phone's flight pages on the web to the account, once each. */
    private suspend fun claimPages(app: Context, api: AccountApi) {
        val done = AccountStore.claimed(app)
        for (link in WebShareStore.all(app).values) {
            if (link.id in done) continue
            val r = authed(app, api) { api.claimPage(it, link.id, link.token) }
            // Done, or the page is gone or not this phone's: either way not asked again.
            if (r.ok || (r is LiveResult.Failed && (r.code == WebShare.NO_FLIGHT || r.code == LiveResult.BAD_TOKEN))) AccountStore.addClaimed(app, link.id)
        }
    }

    // ---------- the Account screen's own actions ----------

    /** Signs in with the emailed code and starts the first sync. */
    suspend fun signIn(context: Context, email: String, code: String): LiveResult<Session> {
        val app = context.applicationContext
        val api = AccountStore.api ?: return LiveResult.Failed(LiveResult.NOT_SET_UP)
        val r = api.verify(email, code)
        if (r is LiveResult.Ok) {
            AccountStore.setSession(app, r.value)
            AccountStore.setNote(app, "")
            // The first copy keeps to the Wi-Fi switch like every other; without Wi-Fi the screen says so.
            pending?.cancel()
            pending = scope.launch { run(app, force = false) }
        }
        return r
    }

    /** Signs out on this phone. Flights stay on the phone and in the cloud. */
    suspend fun signOut(context: Context) {
        val app = context.applicationContext
        pending?.cancel()
        mutex.withLock {
            val api = AccountStore.api
            val uid = AccountStore.session(app)?.userId
            // Flights deleted here whose cloud copy still waits: removed now, so they do not come back at the next sign-in.
            if (api != null && uid != null && !inAir()) runCatching {
                for (id in AccountStore.pendingRemoval(app)) {
                    if (!authed(app, api) { api.removeFiles(it, listOf(Account.flightPath(uid, id))) }.ok) break
                    if (!authed(app, api) { api.markRemoved(it, id) }.ok) break
                    AccountStore.removalDone(app, id)
                }
            }
            val s = AccountStore.session(app)
            if (s != null && api != null) runCatching { api.signOut(s.access) }
            // Without signal the removals stay queued for this account's next sign-in.
            AccountStore.clear(app, keepRemovals = true)
        }
    }

    suspend fun pages(context: Context): LiveResult<List<AccountPage>> {
        val api = AccountStore.api ?: return LiveResult.Failed(LiveResult.NOT_SET_UP)
        return authed(context.applicationContext, api) { api.myPages(it) }
    }

    suspend fun removePage(context: Context, pageId: String): LiveResult<Unit> {
        val app = context.applicationContext
        val api = AccountStore.api ?: return LiveResult.Failed(LiveResult.NOT_SET_UP)
        val r = authed(app, api) { api.deleteMyPage(it, pageId) }
        if (r.ok || (r is LiveResult.Failed && r.code == WebShare.NO_FLIGHT)) WebShareStore.forgetPage(app, pageId)
        return r
    }

    /** "Get my settings from the cloud": merged like "Restore settings too". Returns what happened, for the pilot. */
    suspend fun fetchSettings(context: Context): String = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val api = AccountStore.api ?: return@withContext tr("Accounts are not set up in this build.")
        val uid = AccountStore.session(app)?.userId ?: return@withContext tr("Sign in first.")
        if (inAir()) return@withContext tr("Not while a flight is being recorded.")
        val zip = File(File(app.cacheDir, "cloud").apply { mkdirs() }, "settings-down.zip")
        try {
            when (val r = authed(app, api) { api.download(it, Account.settingsPath(uid), zip) }) {
                is LiveResult.Ok -> runCatching { zip.inputStream().use { com.paraglidingatlas.garud.ui.restoreSettingsZip(app, it) } }
                    .getOrDefault(tr("The settings in the cloud could not be read."))
                is LiveResult.Failed -> if (r.code == Account.NO_FILE) tr("There are no settings in the cloud yet.") else Account.words(r)
            }
        } finally {
            zip.delete()
        }
    }

    /**
     * "Delete my account and cloud data": every file (through the storage service, as it must be), then the list,
     * the flight pages tied to the account and the account itself. Flights on the phone stay. On success this phone
     * is signed out.
     */
    suspend fun deleteAccount(context: Context): LiveResult<Unit> {
        val app = context.applicationContext
        val api = AccountStore.api ?: return LiveResult.Failed(LiveResult.NOT_SET_UP)
        pending?.cancel()
        return mutex.withLock {
            val uid = AccountStore.session(app)?.userId ?: return@withLock LiveResult.Failed(Account.NOT_SIGNED_IN)
            _status.value = SyncStatus(true, tr("Removing your files…"))
            try {
                for (round in 0 until 30) {
                    val names = when (val r = authed(app, api) { api.listFiles(it, Account.flightsFolder(uid)) }) {
                        is LiveResult.Ok -> r.value
                        is LiveResult.Failed -> return@withLock r
                    }
                    if (names.isEmpty()) break
                    val r = authed(app, api) { api.removeFiles(it, names.map { n -> Account.flightsFolder(uid) + "/" + n }) }
                    if (r is LiveResult.Failed) return@withLock r
                }
                val s = authed(app, api) { api.removeFiles(it, listOf(Account.settingsPath(uid))) }
                if (s is LiveResult.Failed) return@withLock s
                val pagesOfAccount = (authed(app, api) { api.myPages(it) } as? LiveResult.Ok)?.value.orEmpty()
                val r = authed(app, api) { api.deleteAccount(it) }
                if (r.ok) {
                    pagesOfAccount.forEach { WebShareStore.forgetPage(app, it.id) }
                    AccountStore.clear(app, tr("Your account and everything in the cloud are deleted. Your flights are still on this phone."))
                }
                r
            } finally {
                _status.value = SyncStatus()
            }
        }
    }
}
