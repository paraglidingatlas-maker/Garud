package com.paraglidingatlas.garud.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.time.Instant
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** Wave 6, 6.7: one sleep session from Health Connect, with the awake time inside it. */
data class SleepSpan(val startMs: Long, val endMs: Long, val awakeMs: Long, val app: String) {
    val asleepMs: Long get() = (endMs - startMs - awakeMs).coerceAtLeast(0)
}

data class HrvSample(val tMs: Long, val rmssdMs: Double, val app: String)

data class RestingSample(val tMs: Long, val bpm: Int, val app: String)

/** Wave 6, 6.7: last night as the watch or ring saw it. Any value can be missing. */
data class HealthNight(
    /** The app that wrote it (its package), e.g. "com.sec.android.app.shealth". */
    val app: String,
    val appName: String,
    val sleepStartMs: Long? = null,
    val sleepEndMs: Long? = null,
    val asleepMin: Int? = null,
    val rmssdMs: Int? = null,
    val restingHr: Int? = null
) {
    /** The readiness source id: one baseline per source (rule 1: never mixed with the strap's). */
    val source: String get() = HealthNights.SOURCE_PREFIX + app
    val hasBody: Boolean get() = rmssdMs != null || restingHr != null
    val asleepH: Double? get() = asleepMin?.let { it / 60.0 }
}

/** Wave 6, 6.7: picking last night out of what Health Connect holds. Pure. */
object HealthNights {
    const val SOURCE_PREFIX = "hc:"
    /** A session shorter than this is a nap, not the night. */
    const val MAIN_SLEEP_MS = 3 * 3_600_000L
    /** Last night is a session that ended within this of now. */
    const val LOOK_BACK_MS = 20 * 3_600_000L
    /** Variability counts from the session's start to this long after it ended (some apps write it on waking). */
    const val AFTER_WAKE_MS = 2 * 3_600_000L
    /** A resting pulse counts when written within this of now. */
    const val RESTING_MS = 24 * 3_600_000L

    /**
     * Last night's session from [sessions] (any order, any apps): the latest that ended within [LOOK_BACK_MS] before
     * [nowMs] and lasted [MAIN_SLEEP_MS] or more; with none that long, the longest that ended in that time; null
     * when nothing did.
     */
    fun lastNight(sessions: List<SleepSpan>, nowMs: Long): SleepSpan? {
        val recent = sessions.filter { it.endMs <= nowMs && it.endMs > nowMs - LOOK_BACK_MS && it.endMs > it.startMs }
        return recent.filter { it.endMs - it.startMs >= MAIN_SLEEP_MS }.maxByOrNull { it.endMs }
            ?: recent.maxByOrNull { it.endMs - it.startMs }
    }

    /**
     * Last night from the three kinds of records: the session from [lastNight], the median variability in it and the latest
     * resting pulse of the last day, both only from the same app. Null when
     * there is nothing at all. [name] turns a package into an app name.
     */
    fun night(
        sessions: List<SleepSpan>, hrv: List<HrvSample>, resting: List<RestingSample>, nowMs: Long,
        name: (String) -> String = ::appName
    ): HealthNight? {
        val s = lastNight(sessions, nowMs)
        val from = s?.startMs ?: (nowMs - LOOK_BACK_MS)
        val to = s?.let { it.endMs + AFTER_WAKE_MS } ?: nowMs
        val inNight = hrv.filter { it.tMs in from..to && it.rmssdMs.isFinite() && it.rmssdMs > 0 }
        val app0 = s?.app ?: inNight.maxByOrNull { it.tMs }?.app ?: resting.filter { it.tMs in (nowMs - RESTING_MS)..nowMs }.maxByOrNull { it.tMs }?.app
            ?: return null
        // Review fix: variability and pulse only from the same app as the night, never another device's (one
        // baseline per source, rule 1); what that app did not write stays missing.
        val hrvUse = inNight.filter { it.app == app0 }
        val rest = resting.filter { it.tMs in (nowMs - RESTING_MS)..nowMs && it.bpm in 25..150 }
        val restUse = rest.filter { it.app == app0 }.maxByOrNull { it.tMs }
        val app = app0
        return HealthNight(
            app = app, appName = name(app),
            sleepStartMs = s?.startMs, sleepEndMs = s?.endMs,
            asleepMin = s?.let { (it.asleepMs / 60_000).toInt() },
            rmssdMs = median(hrvUse.map { it.rmssdMs })?.roundToInt(),
            restingHr = restUse?.bpm
        ).takeIf { it.asleepMin != null || it.hasBody }
    }

    /** The apps that write to Health Connect that pilots are likely to have; anything else shows its package. */
    fun appName(pkg: String): String = KNOWN[pkg] ?: pkg

    private val KNOWN = mapOf(
        "com.sec.android.app.shealth" to tr("Samsung Health"),
        "com.garmin.android.apps.connectmobile" to tr("Garmin Connect"),
        "com.ouraring.oura" to tr("Oura"),
        "com.fitbit.FitbitMobile" to tr("Fitbit"),
        "com.google.android.apps.fitness" to tr("Google Fit"),
        "com.whoop.android" to "WHOOP",
        "com.huawei.health" to tr("Huawei Health"),
        "com.mc.miband1" to tr("Notify for Mi Band"),
        "com.xiaomi.wearable" to tr("Mi Fitness"),
        "com.huami.watch.hmwatchmanager" to tr("Zepp"),
        "com.withings.wiscale2" to tr("Withings"),
        "com.polar.polarflow" to tr("Polar Flow"),
        "com.suunto.android" to tr("Suunto"),
        "com.coros.coros" to "COROS",
        "com.google.android.apps.healthdata" to tr("Health Connect")
    )

    /** Hours and minutes, "7:20". */
    fun hm(min: Int): String = "${min / 60}:${String.format(java.util.Locale.UK, "%02d", min % 60)}"
}

/**
 * Wave 6, 6.7: Health Connect, read only. Every call is safe to make on any phone: without Health Connect it says so
 * and reads nothing. Reads run on [Dispatchers.IO], from a screen in the foreground (Health Connect does not allow
 * reading from the background without a further permission, which Garud does not ask for).
 */
object HealthLink {
    const val PROVIDER = "com.google.android.apps.healthdata"

    /** What Garud reads: sleep sessions, overnight variability (RMSSD) and resting pulse. Nothing is written. */
    val PERMISSIONS: Set<String> = setOf(
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class)
    )

    enum class Availability { NOT_SUPPORTED, NEEDS_INSTALL, AVAILABLE }

    private val _night = MutableStateFlow<HealthNight?>(null)
    /** Last night, once read (null before, or with nothing to read). */
    val night: StateFlow<HealthNight?> = _night

    private val _linked = MutableStateFlow(false)
    /** At least one read permission is granted. */
    val linked: StateFlow<Boolean> = _linked

    @Volatile private var readAt = 0L

    fun availability(context: Context): Availability = try {
        when (HealthConnectClient.getSdkStatus(context, PROVIDER)) {
            HealthConnectClient.SDK_AVAILABLE -> Availability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Availability.NEEDS_INSTALL
            else -> Availability.NOT_SUPPORTED
        }
    } catch (_: Exception) {
        Availability.NOT_SUPPORTED
    }

    suspend fun granted(context: Context): Set<String> = withContext(Dispatchers.IO) {
        if (availability(context) != Availability.AVAILABLE) return@withContext emptySet()
        try {
            HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions().intersect(PERMISSIONS)
        } catch (_: Exception) {
            emptySet()
        }
    }

    /**
     * Reads the last 30 hours and publishes last night. Skipped when read in the last [FRESH_MS] unless [force].
     * Returns the night (or the one already read).
     */
    suspend fun refresh(context: Context, force: Boolean = false): HealthNight? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && now - readAt < FRESH_MS) return@withContext _night.value
        val g = granted(context)
        _linked.value = g.isNotEmpty()
        if (g.isEmpty()) { _night.value = null; return@withContext null }
        readAt = now
        try {
            val client = HealthConnectClient.getOrCreate(context)
            val range = TimeRangeFilter.between(Instant.ofEpochMilli(now - READ_MS), Instant.ofEpochMilli(now))
            val sleep = if (HealthPermission.getReadPermission(SleepSessionRecord::class) !in g) emptyList() else
                client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, range)).records.map { r ->
                    val awake = r.stages.filter { it.stage in AWAKE_STAGES }.sumOf { it.endTime.toEpochMilli() - it.startTime.toEpochMilli() }
                    SleepSpan(r.startTime.toEpochMilli(), r.endTime.toEpochMilli(), awake, r.metadata.dataOrigin.packageName)
                }
            val hrv = if (HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class) !in g) emptyList() else
                client.readRecords(ReadRecordsRequest(HeartRateVariabilityRmssdRecord::class, range)).records.map { r ->
                    HrvSample(r.time.toEpochMilli(), r.heartRateVariabilityMillis, r.metadata.dataOrigin.packageName)
                }
            val rest = if (HealthPermission.getReadPermission(RestingHeartRateRecord::class) !in g) emptyList() else
                client.readRecords(ReadRecordsRequest(RestingHeartRateRecord::class, range)).records.map { r ->
                    RestingSample(r.time.toEpochMilli(), r.beatsPerMinute.toInt(), r.metadata.dataOrigin.packageName)
                }
            val n = HealthNights.night(sleep, hrv, rest, now) { pkg -> label(context, pkg) }
            _night.value = n
            n
        } catch (_: Exception) {
            _night.value
        }
    }

    /** The app's own name from the phone, else a known name, else its package. */
    private fun label(context: Context, pkg: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString().ifBlank { HealthNights.appName(pkg) }
    } catch (_: Exception) {
        HealthNights.appName(pkg)
    }

    /** Gets or updates Health Connect from the app store (Android 13 and before; it is built in from Android 14). */
    fun installIntent(): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PROVIDER&url=healthconnect%3A%2F%2Fonboarding"))

    fun installWebIntent(): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$PROVIDER"))

    /** Health Connect's own settings, where the pilot sees and removes Garud's access. */
    fun settingsIntent(): Intent = Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)

    /** The pilot came back from Health Connect: read again on the next refresh. */
    fun forget() { readAt = 0L }

    private const val READ_MS = 30 * 3_600_000L
    private const val FRESH_MS = 10 * 60_000L
    private val AWAKE_STAGES = setOf(
        SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED
    )
}
