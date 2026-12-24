package com.paraglidingatlas.garud.record

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Build
import com.paraglidingatlas.garud.data.AirspaceOptions
import com.paraglidingatlas.garud.data.AirspaceStore
import com.paraglidingatlas.garud.data.AirspaceWarner
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.Terrain
import com.paraglidingatlas.garud.data.TerrainFix
import com.paraglidingatlas.garud.data.TerrainStore
import com.paraglidingatlas.garud.data.TerrainWarner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlin.math.floor

/**
 * Airspace and terrain warnings during a recording (I2, I3, beta). Started and stopped by [Speech] with the
 * recording, next to [VoiceFeed]. Runs the pure rules ([AirspaceWarner], [TerrainWarner]) on each fix, off
 * the main thread, and hands the results to the live screen ([banner], [live]) and to [Speech.say] with a
 * [Speech.SAFETY_KEY] key, so they are spoken even with routine voice off, never when muted. Banners show
 * while recording, on the ground too; voice only once the flight has taken off.
 *
 * Never blocks a flight: missing airspace or terrain is said once in a banner and the flight carries on.
 */
@SuppressLint("StaticFieldLeak") // holds only the application context
object SafetyFeed {
    enum class Kind { AIRSPACE, TERRAIN, INFO }

    /** A warning or note for the status row. [beta] is set on the first one of each recording. */
    data class Banner(val id: Long, val text: String, val kind: Kind, val beta: Boolean, val atMs: Long) {
        fun leftMs(nowMs: Long): Long = atMs + BANNER_MS - nowMs
    }

    /** What the live pages show: height above ground (null without terrain) and the ground along the line to the goal, as height above the goal. */
    data class Live(val aglM: Double? = null, val goalProfile: List<Double?>? = null)

    const val BANNER_MS = 10_000L
    /** Within this of the goal and under [APPROACH_AGL_M] above ground counts as a landing approach: no terrain warning. */
    const val APPROACH_DIST_M = 1_000.0
    const val APPROACH_AGL_M = 300.0
    private const val PROFILE_POINTS = 40

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var app: Context? = null
    private var seq = 0L

    private val _banner = MutableStateFlow<Banner?>(null)
    val banner: StateFlow<Banner?> = _banner
    private val _live = MutableStateFlow(Live())
    val live: StateFlow<Live> = _live

    private sealed interface In {
        class E(val e: FlightEvent) : In
        class F(val s: LiveState) : In
    }

    @Synchronized
    fun start(context: Context) {
        job?.cancel()
        app = context.applicationContext
        TerrainStore.init(context)
        _banner.value = null
        _live.value = Live()
        val run = Run()
        job = scope.launch {
            merge(
                FlightRecorder.events.map { In.E(it) },
                FlightRecorder.state.filter { it.recording && it.hasFix }.distinctUntilChangedBy { it.samples }.map { In.F(it) }
            ).collect { x ->
                try {
                    when (x) {
                        is In.E -> run.onEvent(x.e)
                        is In.F -> run.onFix(x.s)
                    }
                } catch (_: Exception) {
                    // A safety layer must never stop the recording; a bad fix or file is skipped.
                }
            }
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
        _banner.value = null
        _live.value = Live()
    }

    private fun show(text: String, kind: Kind, run: Run) {
        _banner.value = Banner(++seq, text, kind, !run.betaShown, System.currentTimeMillis())
        run.betaShown = true
    }

    /** One recording's state; touched only by the single collector. */
    private class Run {
        val air = AirspaceWarner()
        val terrain = TerrainWarner()
        var takeoffMs: Long? = null
        var landed = false
        var betaShown = false
        var loadedAt: DoubleArray? = null
        var told = false
        var fixes = 0
        val geoid = HashMap<Long, Double?>()

        fun onEvent(e: FlightEvent) {
            when (e) {
                is FlightEvent.TakeOff -> { takeoffMs = e.t; landed = false }
                is FlightEvent.Landing -> landed = true
                else -> {}
            }
        }

        fun onFix(s: LiveState) {
            val ctx = app ?: return
            val p = Settings.state.value
            fixes++
            val flying = s.phase != FlightPhase.ON_GROUND && takeoffMs != null && !landed
            TerrainStore.ensureAround(s.lat, s.lon)
            val msl = s.altM - (geoidOffset(ctx, s.lat, s.lon, s.altM) ?: 0.0)
            val ground = TerrainStore.heightAt(s.lat, s.lon)
            val agl = Terrain.agl(msl, ground)

            // Airspace.
            if (p.airspaceWarn && AirspaceStore.hasKey(p)) {
                val at = loadedAt
                if (at == null || Stats.haversine(at[0], at[1], s.lat, s.lon) > 20_000) {
                    loadedAt = doubleArrayOf(s.lat, s.lon)
                    AirspaceStore.loadNear(ctx, s.lat, s.lon)
                }
                val loaded = AirspaceStore.near.value
                if (!told) {
                    told = true
                    val age = loaded?.let { AirspaceWarner.ageDays(it.savedMs, System.currentTimeMillis()) }
                    when {
                        loaded == null -> show("No airspace saved for this area. Save it on the Goal screen.", Kind.INFO, this)
                        age != null && age > AirspaceStore.OLD_DAYS -> show("Airspace data is $age days old", Kind.INFO, this)
                    }
                }
                if (loaded != null) {
                    val alerts = air.onFix(s.fixMs, s.lat, s.lon, msl, ground, loaded.items, AirspaceOptions(p.airspaceEfg, p.alt, p.dist))
                    if (flying) for (a in alerts) Speech.say(a.spoken, SpeechPriority.EVENT, Speech.SAFETY_KEY + "air." + a.airspace.id)
                    alerts.firstOrNull()?.let { show(it.text, Kind.AIRSPACE, this) }
                }
            }

            // Terrain.
            val goal = Places.goal.value
            val approach = goal != null && agl != null && agl < APPROACH_AGL_M &&
                Stats.haversine(s.lat, s.lon, goal.lat, goal.lon) < APPROACH_DIST_M
            val check = terrain.check(
                TerrainFix(s.fixMs, s.lat, s.lon, msl, s.speedMs.toDouble(), s.trackDeg?.toDouble(), s.vario.toDouble()),
                takeoffMs, landed, approach, TerrainStore
            )
            if (p.terrainWarn && check.warn && flying) {
                Speech.say("Terrain close", SpeechPriority.EVENT, Speech.SAFETY_KEY + "terrain")
                show("Terrain close ahead", Kind.TERRAIN, this)
            }

            // The ground along the line to the goal, for the Glide page, every few fixes.
            val profile = if (goal == null) null else if (fixes % 5 == 1 || _live.value.goalProfile == null)
                Terrain.profile(s.lat, s.lon, goal.lat, goal.lon, PROFILE_POINTS, TerrainStore).takeIf { l -> l.any { it != null } }
                    ?.let { l ->
                        // As height above the goal, like the goal horizon; a goal without a height uses the ground there.
                        val base = goal.alt.takeIf { it.isFinite() } ?: l.last() ?: return@let null
                        l.map { h -> h?.let { it - base } }
                    }
                else _live.value.goalProfile
            _live.value = Live(check.aglM, profile)
        }

        /**
         * GPS altitude is height above the WGS84 ellipsoid; terrain and airspace are above sea level. The
         * difference (the geoid, -100 to +85 m; about +40 m in Oslo) comes from Android's own model on
         * Android 14 and later, cached per quarter degree. Older phones: null, so heights stay uncorrected.
         */
        fun geoidOffset(ctx: Context, lat: Double, lon: Double, alt: Double): Double? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
            val cell = floor(lat * 4).toLong() * 10_000 + floor(lon * 4).toLong()
            if (geoid.containsKey(cell)) return geoid[cell]
            val off = try {
                val loc = Location("garud").apply { latitude = lat; longitude = lon; altitude = alt }
                android.location.altitude.AltitudeConverter().addMslAltitudeToLocation(ctx, loc)
                if (loc.hasMslAltitude()) alt - loc.mslAltitudeMeters else null
            } catch (_: Exception) { null }
            geoid[cell] = off
            return off
        }
    }
}
