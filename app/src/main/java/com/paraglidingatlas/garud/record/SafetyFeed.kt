package com.paraglidingatlas.garud.record

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Build
import com.paraglidingatlas.garud.data.Airspace
import com.paraglidingatlas.garud.data.AirspaceOptions
import com.paraglidingatlas.garud.data.AirspaceSession
import com.paraglidingatlas.garud.data.AirspaceStore
import com.paraglidingatlas.garud.data.AirspaceWarner
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.Places
import com.paraglidingatlas.garud.data.Settings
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
import com.paraglidingatlas.garud.l10n.tr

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
    enum class Kind { AIRSPACE, TERRAIN, INFO, CABLE, TRAFFIC }

    /**
     * A warning or note for the status row. [beta] is set on the first note and on the first warning of each
     * recording, so the first real airspace or terrain warning carries the beta tag too.
     */
    data class Banner(val id: Long, val text: String, val kind: Kind, val beta: Boolean, val atMs: Long) {
        fun leftMs(nowMs: Long): Long = atMs + BANNER_MS - nowMs
    }

    /**
     * What the live pages show: height above ground (null without terrain), the ground along the line to the
     * goal as height above the goal, and whether heights were turned from GPS into height above sea level
     * ([corrected] false on Android below 14: AGL is then approximate, off by the geoid, tens of metres).
     */
    data class Live(val aglM: Double? = null, val goalProfile: List<Double?>? = null, val corrected: Boolean = true)

    const val BANNER_MS = 10_000L
    /** Step 7: a wind station is read out no more often than this. */
    const val WIND_SAY_MS = 10 * 60_000L

    /** Step 7: "Wind at Niesen: 19 from west, gusts 23", in the pilot's speed unit. */
    fun stationWords(u: com.paraglidingatlas.garud.ui.Units, s: com.paraglidingatlas.garud.data.WindStation): String {
        val avg = Math.round(u.speedOf(s.avgMs)).toInt(); val max = Math.round(u.speedOf(s.maxMs)).toInt()
        val from = Announcer.compassWord(s.dirDeg)
        return if (max < 1) tr("Wind at {0}: calm", s.name)
        else if (max - avg >= 3) tr("Wind at {0}: {1} from {2}, gusts {3}", s.name, avg, from, max)
        else tr("Wind at {0}: {1} from {2}", s.name, avg, from)
    }
    val LEFT_AREA_TEXT: String get() = tr("Outside saved airspace area")
    private const val PROFILE_POINTS = 40

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var app: Context? = null
    private var seq = 0L

    private val _banner = MutableStateFlow<Banner?>(null)
    val banner: StateFlow<Banner?> = _banner
    private val _live = MutableStateFlow(Live())
    val live: StateFlow<Live> = _live
    private val _airspaces = MutableStateFlow<List<Airspace>>(emptyList())
    /** The airspace this recording warns about, for the live Map page; empty when not recording or none saved. */
    val airspaces: StateFlow<List<Airspace>> = _airspaces

    private val _cables = MutableStateFlow<com.paraglidingatlas.garud.data.CableStore.Loaded?>(null)
    /** Step 6: the cables this recording checks against, for the live Map page; null when not recording or none saved. */
    val cables: StateFlow<com.paraglidingatlas.garud.data.CableStore.Loaded?> = _cables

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
        _cables.value = null
        // Build 2: a simulated flight shows one invented airspace on the map and in its box; it is never warned about.
        _airspaces.value = if (FlightRecorder.state.value.demo) listOf(com.paraglidingatlas.garud.data.DemoTask.airspace) else emptyList()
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
        _airspaces.value = emptyList()
        _cables.value = null
    }

    private fun show(text: String, kind: Kind, run: Run) {
        val warning = kind != Kind.INFO
        val beta = if (warning) !run.betaWarnShown else !run.betaNoteShown
        if (warning) run.betaWarnShown = true else run.betaNoteShown = true
        _banner.value = Banner(++seq, text, kind, beta, System.currentTimeMillis())
    }

    /** One recording's state; touched only by the single collector. */
    private class Run {
        val air = AirspaceSession()
        val terrain = TerrainWarner()
        var takeoffMs: Long? = null
        var landed = false
        var betaNoteShown = false
        var betaWarnShown = false
        var toldAge = false
        var fixes = 0
        val geoid = HashMap<Long, Double?>()
        // Step 7
        var windSaidMs = 0L
        var windAskedMs = 0L
        // Step 6
        val cableWarner = com.paraglidingatlas.garud.data.CableWarner()
        var cablesAt: DoubleArray? = null
        // Step 15
        val trafficWarner = com.paraglidingatlas.garud.data.TrafficWarner()

        fun onEvent(e: FlightEvent) {
            when (e) {
                is FlightEvent.TakeOff -> { takeoffMs = e.t; landed = false; air.onTakeOff() }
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
            val offset = geoidOffset(ctx, s.lat, s.lon, s.altM)
            val msl = if (s.altMsl) s.altM else s.altM - (offset ?: 0.0) // Wave 6, 6.4: the altimeter may give sea level already
            val ground = TerrainStore.heightAt(s.lat, s.lon)
            val agl = Terrain.agl(msl, ground)

            // Airspace: this recording's own copy, read from the saved areas around the pilot.
            if (p.airspaceWarn && (AirspaceStore.hasKey(p) || AirspaceStore.hasOwn(ctx))) { // Step 5: an own file needs no key
                if (air.needsLoad(s.lat, s.lon, s.fixMs)) {
                    val loaded = AirspaceStore.loadNear(ctx, s.lat, s.lon, publish = false)
                    air.onLoaded(s.lat, s.lon, s.fixMs, loaded?.items, loaded?.areas.orEmpty())
                    _airspaces.value = air.items
                    if (!toldAge && loaded != null) {
                        toldAge = true
                        val age = AirspaceWarner.ageDays(loaded.savedMs, System.currentTimeMillis())
                        if (age > AirspaceStore.OLD_DAYS) show(tr("Airspace data is {0} days old", age), Kind.INFO, this)
                    }
                }
                when (air.coverage(s.lat, s.lon)) {
                    AirspaceSession.Note.NONE_SAVED -> show(tr("No airspace saved for this area. Save it on the Goal screen."), Kind.INFO, this)
                    AirspaceSession.Note.LEFT_AREA -> {
                        show(LEFT_AREA_TEXT, Kind.INFO, this)
                        if (flying) Speech.say(LEFT_AREA_TEXT, SpeechPriority.EVENT, Speech.SAFETY_KEY + "air.left")
                    }
                    null -> {}
                }
                // Step 5: the real clock for "off for today" and the published hours (a simulated flight has its own time).
                val now = System.currentTimeMillis()
                val opts = AirspaceOptions(p.airspaceEfg, p.alt, p.dist, qnhHpa = s.qnhHpa.takeIf { s.altMsl }, // Wave 6, 6.4
                    off = com.paraglidingatlas.garud.data.AirspaceOff.ids(p.airspaceOff, com.paraglidingatlas.garud.data.AirspaceOff.day(now)), nowUtcMs = now)
                val alerts = air.onFix(s.fixMs, s.lat, s.lon, msl, ground, opts)
                for ((a, min) in air.soon(now, s.lat, s.lon, opts)) {
                    val line = tr("{0} goes active in {1} min, by its published hours", a.name, min)
                    show(line, Kind.INFO, this)
                    if (flying) Speech.say(line, SpeechPriority.EVENT, Speech.SAFETY_KEY + "air.soon." + a.id)
                }
                if (flying) for (a in alerts) Speech.say(a.spoken, SpeechPriority.EVENT, Speech.SAFETY_KEY + "air." + a.airspace.id)
                alerts.firstOrNull()?.let { show(it.text, Kind.AIRSPACE, this) }
            }

            // Terrain. Quiet on a landing approach: low near the goal, a saved place or the take-off point.
            val goal = Places.goal.value
            val spots = buildList {
                goal?.let { add(doubleArrayOf(it.lat, it.lon)) }
                Places.all.value.forEach { add(doubleArrayOf(it.lat, it.lon)) }
                val tl = s.takeoffLat; val tn = s.takeoffLon
                if (tl != null && tn != null) add(doubleArrayOf(tl, tn))
            }
            val approach = TerrainWarner.landingApproach(s.lat, s.lon, agl, spots)
            val check = terrain.check(
                TerrainFix(s.fixMs, s.lat, s.lon, msl, s.speedMs.toDouble(), s.trackDeg?.toDouble(), s.vario.toDouble()),
                takeoffMs, landed, approach, TerrainStore
            )
            if (p.terrainWarn && check.warn && flying) {
                Speech.say(tr("Terrain close"), SpeechPriority.EVENT, Speech.SAFETY_KEY + "terrain")
                show(tr("Terrain close ahead"), Kind.TERRAIN, this)
            }

            // Step 6: cables. The saved copy round the pilot, read again after 20 km; a warning when one is ahead
            // and the height over it would be small. Never quiet on a landing approach: that is where they are met.
            if (p.cables && !s.demo) {
                val at = cablesAt
                if (at == null || com.paraglidingatlas.garud.data.Stats.haversine(at[0], at[1], s.lat, s.lon) > 20_000) {
                    cablesAt = doubleArrayOf(s.lat, s.lon)
                    _cables.value = com.paraglidingatlas.garud.data.CableStore.loadNear(ctx, s.lat, s.lon, publish = false)
                }
                val idx = _cables.value?.index
                val track = s.trackDeg
                if (idx != null && flying && track != null) {
                    val a = com.paraglidingatlas.garud.data.CableWatch.ahead(s.lat, s.lon, msl, track.toDouble(), s.speedMs.toDouble(), s.vario.toDouble(), idx) { la, lo ->
                        TerrainStore.heightAt(la, lo)
                    }
                    if (a != null && cableWarner.shouldWarn(a, s.fixMs)) {
                        val line = if (a.cable.kind.isPower) tr("Power line ahead") else tr("Cable ahead")
                        Speech.say(line, SpeechPriority.EVENT, Speech.SAFETY_KEY + "cable")
                        show(if (a.cable.name.isNotEmpty() && !a.cable.kind.isPower) tr("Cable ahead: {0}", a.cable.name) else line, Kind.CABLE, this)
                    }
                }
            } else if (_cables.value != null) _cables.value = null

            // Step 15: the collision alarm of a carried FLARM or FANET device, said and shown as the device gives it.
            // Garud forecasts nothing itself here. Never quiet on a landing approach.
            if (p.traffic && !s.demo) {
                val now = System.currentTimeMillis()
                TrafficFeed.tick(now)
                val st = TrafficFeed.now.value.status
                if (trafficWarner.shouldWarn(st, now) && st != null && flying) {
                    val line = com.paraglidingatlas.garud.data.Traffic.spoken(st)
                    if (p.trafficVoice) Speech.say(line, SpeechPriority.EVENT, Speech.SAFETY_KEY + "traffic")
                    show(line, Kind.TRAFFIC, this)
                }
            }

            // Step 7: live wind stations. Asked for about every five minutes with signal (not in low-power mode, not in
            // a simulated flight); the nearest fresh one is read out at most every ten minutes when the pilot wants it.
            if (p.windStations && !p.lowPower && !s.demo) {
                val now = System.currentTimeMillis()
                if (now - windAskedMs > 60_000) {
                    windAskedMs = now
                    val la = s.lat; val lo = s.lon
                    scope.launch(Dispatchers.IO) { try { com.paraglidingatlas.garud.data.WindStationStore.refresh(ctx, la, lo) } catch (_: Exception) {} }
                }
                if (p.windStationVoice && flying && now - windSaidMs > WIND_SAY_MS) {
                    val st = com.paraglidingatlas.garud.data.WindStations.toSpeak(
                        com.paraglidingatlas.garud.data.WindStationStore.near.value?.items.orEmpty(), s.lat, s.lon, msl, now)
                    if (st != null) {
                        windSaidMs = now
                        Speech.say(stationWords(com.paraglidingatlas.garud.ui.Units(p), st), SpeechPriority.ROUTINE, "wind.station")
                    }
                }
            }

            // The ground along the line to the goal, for the Glide page, every few fixes.
            val profile = if (goal == null) null else if (fixes % 5 == 1 || _live.value.goalProfile == null)
                Terrain.profile(s.lat, s.lon, goal.lat, goal.lon, PROFILE_POINTS, TerrainStore).takeIf { l -> l.any { it != null } }
                    ?.let { l -> Terrain.aboveGoal(l, goal.alt, geoidOffset(ctx, goal.lat, goal.lon, goal.alt.takeIf { it.isFinite() } ?: 0.0)) }
                else _live.value.goalProfile
            _live.value = Live(check.aglM, profile, offset != null)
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
