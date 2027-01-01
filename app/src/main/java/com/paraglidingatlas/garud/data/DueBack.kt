package com.paraglidingatlas.garud.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.paraglidingatlas.garud.l10n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Step 25, the overdue alert: the pilot's "back by" plan as the phone holds it.
 *
 * [synced] says whether the live service has this state (the plan, or the check-in). Until it has, nothing watches:
 * the screens say so. [mail] is the service's own word on whether it can e-mail the contact (null: not asked yet).
 */
data class DuePlan(
    val dueMs: Long,
    val graceMin: Int = DueBackLogic.GRACE_MIN,
    val setMs: Long,
    val contact: String = "",
    val email: String = "",
    val sos: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val checkedMs: Long? = null,
    val synced: Boolean = false,
    val mail: Boolean? = null,
    /** The service said the contact had already been told when the check-in arrived. */
    val alerted: Boolean = false,
    /** The service refused the plan (its time had passed before it got through): it was never watched. */
    val refused: Boolean = false
) {
    val tellMs: Long get() = dueMs + graceMin * 60_000L
    val open: Boolean get() = checkedMs == null

    fun toJson(): JSONObject = JSONObject().apply {
        put("due", dueMs); put("grace", graceMin); put("set", setMs); put("contact", contact); put("email", email)
        sos?.let { put("sos", it) }; lat?.let { put("lat", it) }; lon?.let { put("lon", it) }
        checkedMs?.let { put("checked", it) }
        put("synced", synced); mail?.let { put("mail", it) }; put("alerted", alerted); put("refused", refused)
    }

    companion object {
        fun fromJson(s: String?): DuePlan? = try {
            if (s.isNullOrBlank()) null else JSONObject(s).let { o ->
                DuePlan(
                    o.getLong("due"), o.optInt("grace", DueBackLogic.GRACE_MIN), o.getLong("set"), o.optString("contact"), o.optString("email"),
                    if (o.has("sos")) o.getString("sos") else null,
                    if (o.has("lat")) o.getDouble("lat") else null, if (o.has("lon")) o.getDouble("lon") else null,
                    if (o.has("checked")) o.getLong("checked") else null,
                    o.optBoolean("synced"), if (o.has("mail")) o.getBoolean("mail") else null,
                    o.optBoolean("alerted"), o.optBoolean("refused")
                )
            }
        } catch (_: Exception) {
            null
        }
    }
}

/** Step 25: the pure part. No clock, no Android. */
object DueBackLogic {
    const val GRACE_MIN = 30
    /** The reminder before the time. */
    const val REMIND_MS = 15 * 60_000L
    /** The service waits this long at most while it still sees the pilot flying. */
    const val HOLD_MS = 3 * 3_600_000L
    /** A closed plan stays on the home page this long. */
    const val SHOW_DONE_MS = 2 * 3_600_000L
    private const val QUARTER = 15 * 60_000L

    enum class Phase {
        NONE,
        /** Set, time not near. */
        WATCHING,
        /** Within [REMIND_MS] of the time. */
        SOON,
        /** Past the time, the contact not yet told. */
        LATE,
        /** Past the time the contact is told. */
        TOLD,
        /** Checked in. */
        DONE
    }

    fun phase(p: DuePlan?, nowMs: Long): Phase = when {
        p == null -> Phase.NONE
        !p.open -> if (nowMs - p.checkedMs!! < SHOW_DONE_MS) Phase.DONE else Phase.NONE
        nowMs >= p.tellMs -> Phase.TOLD
        nowMs >= p.dueMs -> Phase.LATE
        nowMs >= p.dueMs - REMIND_MS -> Phase.SOON
        else -> Phase.WATCHING
    }

    /** True while live positions should be sent for this plan: they are what the contact is given. */
    fun wantsPositions(p: DuePlan?, nowMs: Long): Boolean = p != null && p.open && !p.refused && nowMs < p.tellMs + HOLD_MS

    /** The next full quarter of an hour at or after [ms]. */
    fun roundUp(ms: Long): Long = (ms + QUARTER - 1) / QUARTER * QUARTER

    class Choice(val hours: Int?, val dueMs: Long)

    /**
     * What to offer: in 2, 3, 4 and 6 hours (to the quarter hour), and sunset when it is at least an hour away
     * ([Choice.hours] null).
     */
    fun choices(nowMs: Long, sunsetMs: Long?): List<Choice> {
        val out = listOf(2, 3, 4, 6).map { Choice(it, roundUp(nowMs + it * 3_600_000L)) }.toMutableList()
        if (sunsetMs != null && sunsetMs - nowMs >= 3_600_000L) out += Choice(null, sunsetMs / QUARTER * QUARTER)
        return out
    }

    /** What the service takes: from 2 minutes to 36 hours ahead (with a little room for the way there). */
    fun acceptable(dueMs: Long, nowMs: Long): Boolean = dueMs - nowMs in 5 * 60_000L..36 * 3_600_000L

    private val MAIL = Regex("^[^@\\s,;<>\"]+@[^@\\s,;<>\"]+\\.[^@\\s,;<>\".]+$")

    /** An address the service will take, or "" for none. Null when it is not an address. */
    fun cleanEmail(raw: String): String? {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        return t.takeIf { it.length <= 120 && MAIL.matches(it) }
    }

    fun clock(ms: Long, zone: TimeZone = TimeZone.getDefault()): String =
        SimpleDateFormat("HH:mm", java.util.Locale.UK).apply { timeZone = zone }.format(Date(ms))

    /**
     * The plan as a message the pilot sends to the contact before take-off, by SMS or any app. It works without Garud's
     * server: the contact knows the time and what to do when it passes.
     */
    fun planText(pilot: String, p: DuePlan, link: String?, zone: TimeZone = TimeZone.getDefault()): String {
        val sb = StringBuilder()
        sb.append(tr("{0} is going paragliding and plans to be back by {1}.", pilot.ifBlank { tr("Pilot") }, clock(p.dueMs, zone)))
        sb.append("\n").append(tr("No word by {0}? Call. No answer: call the emergency services and give them the last position.", clock(p.tellMs, zone)))
        p.sos?.let { sb.append(" ").append(tr("The emergency number there is {0}.", it)) }
        if (link != null) sb.append("\n").append(tr("Last position: {0}", link))
        sb.append("\n").append(tr("Sent from Garud, the flight app."))
        return sb.toString()
    }

    /** The answer of `set_due`: whether the service can e-mail. Null when the answer cannot be read. */
    fun mailFrom(json: String): Boolean? = try { JSONObject(json).getBoolean("mail") } catch (_: Exception) { null }

    /** The answer of `check_in`: whether the contact had been told. */
    fun alertedFrom(json: String): Boolean = try { JSONObject(json).optBoolean("alerted") } catch (_: Exception) { false }
}

/**
 * Step 25: keeps the plan, sends it to the live service and tries again until it is there. Every change is saved
 * first, so a phone that dies mid-way still knows what it promised.
 */
object DueBack {
    private const val KEY = "dueback"
    private const val WORK = "dueback-sync"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var loaded = false

    private val _plan = MutableStateFlow<DuePlan?>(null)
    val plan: StateFlow<DuePlan?> = _plan

    /** Set by the app: arms and clears the reminders ([com.paraglidingatlas.garud.record.DueAlarm]). */
    @Volatile var onChange: (Context, DuePlan?) -> Unit = { _, _ -> }

    private fun prefs(c: Context) = c.getSharedPreferences("garud", Context.MODE_PRIVATE)

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val app = context.applicationContext
        _plan.value = DuePlan.fromJson(prefs(app).getString(KEY, null))
        // "Stop sharing and make a new link" removes the track on the server, and the plan with it: send it again.
        val before = LiveIdentity.onNewIdentity
        LiveIdentity.onNewIdentity = { c -> before(c); onIdentityChanged(c) }
        if (_plan.value?.synced == false) push(app)
    }

    private fun save(context: Context, p: DuePlan?) {
        _plan.value = p
        prefs(context).edit().apply { if (p == null) remove(KEY) else putString(KEY, p.toJson().toString()) }.commit()
    }

    /** True while positions should be sent for the plan, whatever the live-tracking switch says. */
    fun watching(context: Context): Boolean {
        load(context)
        return DueBackLogic.wantsPositions(_plan.value, System.currentTimeMillis())
    }

    /** Sets the time, or moves it. The contact's name and address are taken as they are saved now. */
    fun set(context: Context, dueMs: Long, sos: String?, lat: Double?, lon: Double?) {
        load(context)
        val app = context.applicationContext
        val old = _plan.value?.takeIf { it.open }
        val p = DuePlan(
            dueMs = dueMs, setMs = old?.setMs ?: System.currentTimeMillis(),
            contact = Sos.contact.value?.name.orEmpty(), email = Sos.email(app),
            sos = sos ?: old?.sos, lat = old?.lat ?: lat, lon = old?.lon ?: lon
        )
        save(app, p)
        onChange(app, p)
        push(app)
    }

    /** "I'm down safe", or the watch called off. */
    fun checkIn(context: Context) {
        load(context)
        val app = context.applicationContext
        val p = _plan.value?.takeIf { it.open } ?: return
        // A plan the service never had needs no check-in there.
        save(app, p.copy(checkedMs = System.currentTimeMillis(), synced = p.refused || (!p.synced && p.mail == null && !everSynced(app))))
        onChange(app, _plan.value)
        push(app)
    }

    /** Takes a finished plan off the screens. */
    fun clear(context: Context) {
        load(context)
        val p = _plan.value ?: return
        if (!p.open && p.synced) save(context.applicationContext, null)
    }

    private fun everSynced(c: Context) = prefs(c).getBoolean("$KEY.known", false)

    private fun onIdentityChanged(context: Context) {
        val p = _plan.value ?: return
        if (p.open) { save(context, p.copy(synced = false)); push(context) }
    }

    /** Tries now, and leaves a background job that tries again whenever there is a connection. */
    fun push(context: Context) {
        val app = context.applicationContext
        scope.launch { if (!sync(app)) enqueue(app) }
    }

    private fun enqueue(app: Context) {
        try {
            WorkManager.getInstance(app).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<DueSyncWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS).build())
        } catch (_: Exception) {
            // The next start of the app tries again.
        }
    }

    /** True when the service has the phone's state (or there is nothing to send). Never throws. */
    suspend fun sync(context: Context): Boolean = lock.withLock {
        val app = context.applicationContext
        load(app)
        val p = _plan.value ?: return@withLock true
        if (p.synced || p.refused) return@withLock true
        SupabaseLiveApi.install()
        val api = Live.api ?: return@withLock false
        val name = (Settings.state.value.pilotName.trim().ifBlank { tr("Pilot") }).take(40)
        if (!LiveIdentity.ensureRegistered(app, api, name).ok) return@withLock false
        val me = LiveIdentity.get(app)
        val r: LiveResult<String> = if (p.open) {
            val tz = TimeZone.getDefault().getOffset(p.dueMs) / 60_000
            api.setDue(me.id, me.token, p.dueMs, p.graceMin, p.email.ifEmpty { null }, p.contact, L10nCode.now(), tz, p.sos, p.lat, p.lon)
        } else api.checkIn(me.id, me.token)
        // The plan may have changed while the call was out: then this answer is about an older one.
        val now = _plan.value
        if (now == null || now.dueMs != p.dueMs || now.checkedMs != p.checkedMs) return@withLock false
        when {
            r is LiveResult.Ok && p.open -> {
                prefs(app).edit().putBoolean("$KEY.known", true).apply()
                save(app, now.copy(synced = true, mail = DueBackLogic.mailFrom(r.value)))
            }
            r is LiveResult.Ok -> {
                prefs(app).edit().putBoolean("$KEY.known", false).apply()
                save(app, now.copy(synced = true, alerted = DueBackLogic.alertedFrom(r.value)))
            }
            r is LiveResult.Failed && !r.offline && r.code == LiveResult.BAD_INPUT && p.open -> save(app, now.copy(refused = true))
            r is LiveResult.Failed && !r.offline && r.code == LiveResult.NO_TRACK -> { LiveIdentity.markUnregistered(app); return@withLock false }
            else -> return@withLock false
        }
        true
    }
}

/** The language the service writes to the contact in: the app's own. */
internal object L10nCode {
    fun now(): String = Lang.locale.language.lowercase(java.util.Locale.ROOT).let { if (it == "no" || it == "nn") "nb" else it }.take(2).ifEmpty { "en" }
}

/** Step 25: sends the plan or the check-in once the phone has a connection again. */
class DueSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        if (DueBack.sync(applicationContext)) Result.success() else Result.retry()
    } catch (_: Exception) {
        Result.retry()
    }
}
