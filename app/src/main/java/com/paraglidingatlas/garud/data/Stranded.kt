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
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Step 26, stranded mode: a pilot down in a remote place, with little battery and no signal. One good position is
 * taken and the GPS goes off (a landed pilot does not move); "I need help, here" waits and goes out by itself the
 * moment the phone has data; the phone buzzes at every full hour, the time the contact is told to call.
 */
data class StrandedState(
    val startedMs: Long,
    val batteryStart: Int? = null,
    val fix: EmFix? = null,
    /** Whether the pilot asked for the help message to be sent. */
    val wantHelp: Boolean = false,
    /** The service's word on the e-mail once the message got through: queued, off, limit, no_address, repeat. Null: not through yet. */
    val sent: String? = null,
    val sentMs: Long? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("started", startedMs); batteryStart?.let { put("bat", it) }
        fix?.let { f -> put("lat", f.lat); put("lon", f.lon); f.altM?.let { put("alt", it) }; f.accM?.let { put("acc", it) }; put("t", f.timeMs) }
        put("want", wantHelp); sent?.let { put("sent", it) }; sentMs?.let { put("sentMs", it) }
    }

    companion object {
        fun fromJson(s: String?): StrandedState? = try {
            if (s.isNullOrBlank()) null else JSONObject(s).let { o ->
                StrandedState(
                    o.getLong("started"), if (o.has("bat")) o.getInt("bat") else null,
                    if (o.has("lat")) EmFix(o.getDouble("lat"), o.getDouble("lon"), if (o.has("alt")) o.getDouble("alt") else null,
                        if (o.has("acc")) o.getDouble("acc") else null, o.optLong("t")) else null,
                    o.optBoolean("want"), if (o.has("sent")) o.getString("sent") else null, if (o.has("sentMs")) o.getLong("sentMs") else null
                )
            }
        } catch (_: Exception) {
            null
        }
    }
}

/** Step 26: the pure part. */
object StrandedLogic {
    /** A fix this exact is good enough to stop the GPS. */
    const val GOOD_ACC_M = 30.0
    /** After this long the best fix so far is kept, whatever its accuracy. */
    const val FIX_WAIT_MS = 90_000L
    /** The phone is "on" for this long at the hour. */
    const val WINDOW_MIN = 5

    fun goodEnough(f: EmFix, waitedMs: Long): Boolean = (f.accM != null && f.accM <= GOOD_ACC_M) || waitedMs >= FIX_WAIT_MS

    /** The next full hour after [nowMs] on the pilot's clock. */
    fun nextHour(nowMs: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        val c = Calendar.getInstance(zone)
        c.timeInMillis = nowMs
        c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        c.add(Calendar.HOUR_OF_DAY, 1)
        return c.timeInMillis
    }

    /**
     * When the battery runs out at the rate seen since stranded mode began. Null until there is something to go on:
     * 20 minutes and a drop of 2 % at least.
     */
    fun lastsUntil(startMs: Long, pctStart: Int?, nowMs: Long, pctNow: Int?): Long? {
        if (pctStart == null || pctNow == null) return null
        val drop = pctStart - pctNow
        val took = nowMs - startMs
        if (took < 20 * 60_000L || drop < 2) return null
        return nowMs + (pctNow.toDouble() / drop * took).toLong()
    }

    fun batteryLine(s: StrandedState, nowMs: Long, pctNow: Int?, zone: TimeZone = TimeZone.getDefault()): String {
        val until = lastsUntil(s.startedMs, s.batteryStart, nowMs, pctNow)
        return when {
            pctNow == null -> tr("Battery: not known")
            until != null -> tr("Battery {0} %: lasts until about {1} at this rate", pctNow, DueBackLogic.clock(until, zone))
            else -> tr("Battery {0} %. How long it lasts shows after 20 minutes.", pctNow)
        }
    }

    /** The text for the contact, sent by the pilot's own messaging app. */
    fun message(f: EmFix?, nowMs: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val sb = StringBuilder(tr("I have landed out while paragliding and need help."))
        if (f != null) {
            sb.append("\n").append(tr("Position at {0}: {1}", DueBackLogic.clock(f.timeMs.takeIf { it > 0 } ?: nowMs, zone),
                String.format(java.util.Locale.US, "%.5f, %.5f", f.lat, f.lon)))
            f.altM?.let { sb.append(", ").append(Math.round(it)).append(" m") }
            sb.append("\n").append(String.format(java.util.Locale.US, "https://maps.google.com/?q=%.5f,%.5f", f.lat, f.lon))
        } else sb.append("\n").append(tr("Position: not known (no GPS fix)."))
        sb.append("\n").append(tr("To save battery my phone is on only at every full hour, for {0} minutes. Call then.", WINDOW_MIN))
        sb.append("\n").append(tr("Call the emergency services and give them this position."))
        return sb.toString()
    }

    /** Where the help message stands, in honest words. */
    fun helpLine(s: StrandedState, contact: String?, zone: TimeZone = TimeZone.getDefault()): String {
        val who = contact?.takeIf { it.isNotBlank() } ?: tr("your contact")
        return when {
            !s.wantHelp -> tr("Nothing has been sent.")
            s.fix == null -> tr("Waiting for a position before it can go.")
            s.sent == null -> tr("\"I need help, here\" is waiting. It goes by itself the moment this phone has data.")
            s.sent == "queued" -> tr("Sent at {0}: your link shows SOS, and {1} gets an e-mail with your position.", DueBackLogic.clock(s.sentMs ?: 0, zone), who)
            else -> tr("Sent at {0}: your link shows SOS with your position. No e-mail went to {1}: text or call too.", DueBackLogic.clock(s.sentMs ?: 0, zone), who)
        }
    }

    fun plan(): List<String> = listOf(
        tr("Switch on flight mode now. A phone hunting for signal empties itself."),
        tr("At every full hour Garud buzzes: switch flight mode off for {0} minutes, look for signal, then on again.", WINDOW_MIN),
        tr("Your contact is told to call at the full hour."),
        tr("No network at all? Call the emergency number anyway: the phone may use any network in reach, and some phones offer help by satellite then."),
        tr("Keep the phone warm inside your jacket. Cold empties a battery fast."),
        tr("Now lock the phone.")
    )

    /** The answer of `send_help`: the state of the e-mail. */
    fun mailFrom(json: String): String? = try { JSONObject(json).optString("mail").ifEmpty { null } } catch (_: Exception) { null }
}

object Stranded {
    private const val KEY = "stranded"
    private const val WORK = "stranded-send"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var loaded = false
    private val _state = MutableStateFlow<StrandedState?>(null)
    val state: StateFlow<StrandedState?> = _state

    /** Set by the app: arms and clears the buzz at the full hour. */
    @Volatile var onChange: (Context, StrandedState?) -> Unit = { _, _ -> }

    private fun prefs(c: Context) = c.getSharedPreferences("garud", Context.MODE_PRIVATE)

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        _state.value = StrandedState.fromJson(prefs(context).getString(KEY, null))
    }

    private fun save(context: Context, s: StrandedState?) {
        _state.value = s
        prefs(context).edit().apply { if (s == null) remove(KEY) else putString(KEY, s.toJson().toString()) }.apply()
    }

    fun start(context: Context, battery: Int?) {
        load(context)
        val app = context.applicationContext
        if (_state.value == null) save(app, StrandedState(System.currentTimeMillis(), battery))
        onChange(app, _state.value)
    }

    fun stop(context: Context) {
        load(context)
        save(context.applicationContext, null)
        onChange(context.applicationContext, null)
        runCatching { WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK) }
    }

    /** The one position that is kept; null asks for a new one. A new position is sent again. */
    fun setFix(context: Context, fix: EmFix?) {
        load(context)
        val s = _state.value ?: return
        save(context.applicationContext, s.copy(fix = fix, sent = if (fix == null) s.sent else null))
        if (fix != null) push(context)
    }

    fun askHelp(context: Context) {
        load(context)
        val s = _state.value ?: return
        save(context.applicationContext, s.copy(wantHelp = true))
        push(context)
    }

    /** Tries now, and leaves a job that sends the moment there is a connection. */
    fun push(context: Context) {
        val app = context.applicationContext
        scope.launch {
            if (sync(app)) return@launch
            runCatching {
                WorkManager.getInstance(app).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<StrandedSendWorker>()
                        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                        .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS).build())
            }
        }
    }

    /** True when there is nothing (left) to send. Never throws. */
    suspend fun sync(context: Context): Boolean = lock.withLock {
        val app = context.applicationContext
        load(app)
        val s = _state.value ?: return@withLock true
        val f = s.fix
        if (!s.wantHelp || s.sent != null) return@withLock true
        if (f == null) return@withLock false
        SupabaseLiveApi.install()
        val api = Live.api ?: return@withLock false
        Settings.load(app); Sos.load(app)
        val name = (Settings.state.value.pilotName.trim().ifBlank { tr("Pilot") }).take(40)
        if (!LiveIdentity.ensureRegistered(app, api, name).ok) return@withLock false
        val me = LiveIdentity.get(app)
        val tz = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000
        val r = api.sendHelp(me.id, me.token, f.lat, f.lon, f.altM?.takeIf { it in -1000.0..15000.0 },
            f.timeMs.takeIf { it in 1..System.currentTimeMillis() } ?: System.currentTimeMillis(),
            Sos.email(app).ifEmpty { null }, Sos.contact.value?.name.orEmpty(), L10nCode.now(), tz, true)
        val now = _state.value
        if (now == null || now.fix != f) return@withLock false
        when {
            r is LiveResult.Ok -> save(app, now.copy(sent = StrandedLogic.mailFrom(r.value) ?: "off", sentMs = System.currentTimeMillis()))
            r is LiveResult.Failed && !r.offline && r.code == LiveResult.NO_TRACK -> { LiveIdentity.markUnregistered(app); return@withLock false }
            else -> return@withLock false
        }
        true
    }
}

class StrandedSendWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        if (Stranded.sync(applicationContext)) Result.success() else Result.retry()
    } catch (_: Exception) {
        Result.retry()
    }
}
