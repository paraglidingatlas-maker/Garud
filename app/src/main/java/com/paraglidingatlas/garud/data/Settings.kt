package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Every option the pilot sets, in one place. Later features read theirs from here. */
data class Prefs(
    // Units
    val alt: AltUnit = AltUnit.M,
    val climb: ClimbUnit = ClimbUnit.MS,
    val speed: SpeedUnit = SpeedUnit.KMH,
    val dist: DistUnit = DistUnit.KM,
    // Wing
    val wing: Wing = Wing(),
    // Pilot
    val bodyKg: Double = 80.0,
    val restingHr: Int? = null,
    val maxHr: Int? = null,
    val birthYear: Int? = null,
    // Sound and voice
    val varioSound: Boolean = true,
    /** Step 2: which of the three vario sounds (VarioTone.Style id). */
    val varioStyle: String = "classic",
    /** Step 2: two quiet ticks a second when gliding through rising air. */
    val nearThermal: Boolean = false,
    val voice: Boolean = false,
    val voiceEveryMin: Int = 2,
    val sayAltitude: Boolean = true,
    val sayClimb: Boolean = true,
    val sayGoal: Boolean = true,
    val sayWind: Boolean = false,
    val quietInClimb: Boolean = true,
    val voiceOverVario: Boolean = false,
    // Reminders (used by a later feature)
    val drinkOn: Boolean = false,
    val drinkEveryMin: Int = 45,
    val fatigueOn: Boolean = false,
    val fatigueAfterH: Double = 2.0,
    // Retrieve contact (used by a later feature)
    val retrieveName: String = "",
    val retrieveNumber: String = "",
    // Kept under the keys they always had
    val demo: Boolean = false, // Wave 5, R1: off for new installs; installs from before Wave 5 keep it on (see fromMap)
    val dark: Boolean = false,
    // Airspace and terrain (I2, I3, beta). The typed OpenAIP key wins over the app's own when set.
    val openAipKey: String = "",
    val airspaceWarn: Boolean = true,
    val airspaceEfg: Boolean = false,
    /** Step 5: "date|id|id", the airspaces switched off for that day (see AirspaceOff). */
    val airspaceOff: String = "",
    val terrainWarn: Boolean = true,
    // Speed to fly (Wave 2, A4): MacCready setting in m/s, or StfMaths.AUTO (-1) for the last thermal's climb
    val mcSetting: Double = 0.0,
    // Wave 3, S2: live tracking (beta). The pilot's name is also what T1 tour groups show.
    val pilotName: String = "",
    val liveOn: Boolean = false,
    val liveEverySec: Int = 30,
    // Wave 3, S3: crash detection (beta). Off by default; impact threshold in g (3 to 6), countdown in seconds (30 to 120)
    val crashOn: Boolean = false,
    val crashG: Double = 4.0,
    val crashCountdownS: Int = 60,
    // Wave 4, I4-task: height kept in hand over the goal for the final glide, m
    val finalGlideMarginM: Double = 200.0,
    // Wave 4, I4-score: the cross-country score in the routine voice line
    val sayScore: Boolean = false,
    // Wave 5, R1: the welcome cards have been seen (or skipped)
    val welcomeDone: Boolean = false,
    // Wave 5, R3: show the pre-flight check before a real flight starts
    val preflightCheck: Boolean = true,
    // Wave 5, R4: an armed recording stops and saves by itself after landing
    val autoStop: Boolean = true,
    // Wave 5, R8: crash reports: 0 not asked yet, 1 send, -1 do not send
    val reportsChoice: Int = 0,
    // Wave 5, R10: glove mode (bigger SOS and mute, lock), volume keys change page, high contrast in flight
    val gloveMode: Boolean = false,
    val volumeKeysPage: Boolean = false,
    val contrastInFlight: Boolean = false,
    // Wave 6, 6.2 and 6.3 (Agent B): the flight pages (FlightPagesCodec text; "" = the standard pages) and the
    // thermal assistant (AssistMode key; track up unless north up)
    val flightPages: String = "",
    /** Build 3: switch to the Thermal page when circling starts and back when the glide starts. */
    val autoPage: Boolean = false,
    /** Step 11: the kk7 thermal hotspot layer on the maps. */
    val hotspots: Boolean = false,
    /** Step 4: half brightness after a minute of gliding, full again when circling. */
    val dimOnGlide: Boolean = false,
    /** Step 6: cables and power lines drawn on the maps and warned about when one is ahead and close below. */
    val cables: Boolean = true,
    /** Step 15: aircraft reported by a carried FLARM or FANET device: on the maps and as a box. */
    val traffic: Boolean = true,
    /** Step 15: the device's collision alarm said aloud. */
    val trafficVoice: Boolean = true,
    /** Step 7: live wind stations (winds.mobi) on the maps. Needs signal. */
    val windStations: Boolean = true,
    /** Step 7: the nearest wind station read out in flight when its reading is fresh. */
    val windStationVoice: Boolean = false,
    /** Step 7: the RainViewer rain radar as a layer on the maps. Needs signal. */
    val rainRadar: Boolean = false,
    /** Step 29: the debrief map drawn by the new engine in the light relief look. Off shows the old map there. */
    val newMap: Boolean = true,
    /** Step 12: OpenStreetMap's take-offs and landings: on the maps, in "flyable for you" and as landing fields in reach. */
    val osmSites: Boolean = true,
    /** Step 12: the places to be told about when they turn good ([SiteWatch.encode]). */
    val watchedSites: String = "",
    /** Step 8: landing fields in reach drawn on the in-flight map. */
    val landingsOnMap: Boolean = true,
    /** Step 9: FAI sectors and the circle that closes a triangle, on the in-flight map. */
    val faiHelper: Boolean = true,
    /** Build 3: the flight screen turns with the phone held sideways. */
    val sideways: Boolean = false,
    /** Wave 8, 8.7: colours that people with red-green colour blindness can tell apart (blue and orange). */
    val colourSafe: Boolean = false,
    /** Build 3: the pilot's saved flight page setups ([SetupShare.saved]). */
    val savedSetups: String = "",
    val thermalAssist: String = "circling",
    val thermalAssistNorthUp: Boolean = false,
    // Wave 7, 7.1 (Agent D): personal limits for go or no-go; null means the default for the wing class
    val limWindKmh: Double? = null,
    val limGustKmh: Double? = null,
    val limSpreadKmh: Double? = null,
    val limWindAloftKmh: Double? = null,
    /** A [WeatherThermals] ordinal, 1 (weak) to 3 (strong). */
    val limThermals: Int? = null,
    val limBaseM: Double? = null,
    val limRainPct: Double? = null,
    // Wave 7, 7.4 (Agent F): licence logbook. Federation is a [Federation] name ("" not chosen); skill dates are
    // encoded by [Licence.encodeDates].
    val licenceFederation: String = "",
    val licenceLevel: String = "",
    val licenceNumber: String = "",
    val licenceSchool: String = "",
    val licenceSkills: String = "",
    // Wave 6, Agent A: Bluetooth vario (6.1) and altimeter setting (6.4)
    val extVarioAddress: String = "",
    val extVarioName: String = "",
    val extVarioClassic: Boolean = false,
    val altMode: AltMode = AltMode.AUTO,
    val qnhHpa: Double = Altimeter.STD_HPA,
    val qnhAtMs: Long = 0L,
    val qnhFromWeb: Boolean = false,
    val takeoffHeightM: Double? = null,
    val takeoffName: String = "",
    val takeoffLat: Double? = null,
    val takeoffLon: Double? = null,
    // ---- Wave 6, Agent C (6.5, 6.6) ----
    // 6.5: low-power recording (GPS every 2 s, live points every 60 s at least, slower accelerometer, no map downloads in the air)
    val lowPower: Boolean = false,
    // 6.6: send positions to PureTrack while recording, under this device id (the pilot links it in PureTrack)
    val puretrackOn: Boolean = false,
    val puretrackId: String = "",
    // G0: the pilot's stage for the game ("" worked out from the logbook; else one of [PILOT_LEVELS]).
    val pilotLevel: String = "",
    // G1: "Show trophies" (off hides every game surface; the engine still runs) and "Introduce features as I go".
    val showTrophies: Boolean = true,
    val introduceFeatures: Boolean = true,
    // Pack B: flight form (the body state in three words) can be hidden everywhere; the readiness check itself stays.
    val showForm: Boolean = true
) {
    /** All-up flying weight: the pilot plus about 20 kg of wing, harness and reserve. */
    val flyingKg: Double get() = bodyKg + GEAR_KG

    /** The polar to fly with, corrected for wing load when the wing has a reference weight. The generic one if the entered points do not make sense. */
    fun polar(): Polar = if (!wing.polarValid) Polar(Polar.GENERIC_MIN_SINK, Polar.GENERIC_TRIM, Polar.GENERIC_FULL_BAR) else Polar(
        PolarPoint(wing.minSinkKmh, wing.minSink),
        PolarPoint(wing.trimKmh, wing.trimSink),
        PolarPoint(wing.fullBarKmh, wing.fullBarSink),
        flyingKg, wing.referenceKg ?: flyingKg
    )

    /** The key-value pairs this is stored as; a null value means "remove the key". Decimals are kept as text so they come back exactly. */
    fun toMap(): Map<String, Any?> = mapOf(
        "set.alt" to alt.name, "set.climb" to climb.name, "set.speed" to speed.name, "set.dist" to dist.name,
        "set.wing.make" to wing.make, "set.wing.model" to wing.model, "set.wing.size" to wing.size,
        "set.wing.cert" to wing.cert.name, "set.wing.generic" to wing.generic, "set.wing.hours" to wing.hoursOffset.toString(),
        "set.wing.p1v" to wing.minSinkKmh.toString(), "set.wing.p1s" to wing.minSink.toString(),
        "set.wing.p2v" to wing.trimKmh.toString(), "set.wing.p2s" to wing.trimSink.toString(),
        "set.wing.p3v" to wing.fullBarKmh.toString(), "set.wing.p3s" to wing.fullBarSink.toString(),
        "set.wing.refKg" to wing.referenceKg?.toString(),
        "set.bodyKg" to bodyKg.toString(), "set.restHr" to restingHr, "set.maxHr" to maxHr, "set.born" to birthYear,
        KEY_SOUND to varioSound, "set.varioStyle" to varioStyle, "set.nearThermal" to nearThermal, "set.voice" to voice, "set.voiceEvery" to voiceEveryMin,
        "set.sayAlt" to sayAltitude, "set.sayClimb" to sayClimb, "set.sayGoal" to sayGoal, "set.sayWind" to sayWind,
        "set.quietClimb" to quietInClimb, "set.voiceOver" to voiceOverVario,
        "set.drinkOn" to drinkOn, "set.drinkMin" to drinkEveryMin, "set.fatigueOn" to fatigueOn,
        "set.fatigueH" to fatigueAfterH.toString(),
        "set.retName" to retrieveName, "set.retNumber" to retrieveNumber,
        KEY_DEMO to demo, KEY_DARK to dark,
        "set.oaipKey" to openAipKey, "set.airWarn" to airspaceWarn, "set.airEfg" to airspaceEfg, "set.airOff" to airspaceOff, "set.terrWarn" to terrainWarn,
        "set.mc" to mcSetting.toString(),
        // Wave 3, S2
        "set.pilotName" to pilotName, "set.liveOn" to liveOn, "set.liveEvery" to liveEverySec,
        // Wave 3, S3
        "set.crashOn" to crashOn, "set.crashG" to crashG.toString(), "set.crashCount" to crashCountdownS,
        // Wave 4, I4-task
        "set.fgMargin" to finalGlideMarginM.toString(),
        // Wave 4, I4-score
        "set.sayScore" to sayScore,
        // Wave 5
        "set.welcomeDone" to welcomeDone, "set.preflight" to preflightCheck, "set.autoStop" to autoStop,
        "set.reports" to reportsChoice, "set.glove" to gloveMode, "set.volPage" to volumeKeysPage,
        "set.contrast" to contrastInFlight,
        // Wave 6, 6.2 and 6.3 (Agent B)
        "set.flightPages" to flightPages, "set.autoPage" to autoPage, "set.hotspots" to hotspots, "set.dimOnGlide" to dimOnGlide, "set.landings" to landingsOnMap, "set.cables" to cables, "set.traffic" to traffic, "set.trafficVoice" to trafficVoice, "set.osmSites" to osmSites, "set.watchedSites" to watchedSites, "set.windStations" to windStations, "set.windStationVoice" to windStationVoice, "set.rainRadar" to rainRadar, "set.newMap" to newMap, "set.faiHelper" to faiHelper, "set.sideways" to sideways, "set.colourSafe" to colourSafe, "set.savedSetups" to savedSetups, "set.thAssist" to thermalAssist, "set.thAssistNorth" to thermalAssistNorthUp,
        // Wave 7, 7.1 (Agent D)
        "set.lim.wind" to limWindKmh?.toString(), "set.lim.gust" to limGustKmh?.toString(),
        "set.lim.spread" to limSpreadKmh?.toString(), "set.lim.aloft" to limWindAloftKmh?.toString(),
        "set.lim.therm" to limThermals, "set.lim.base" to limBaseM?.toString(), "set.lim.rain" to limRainPct?.toString(),
        // Wave 7, 7.4 (Agent F)
        "set.licFed" to licenceFederation, "set.licLevel" to licenceLevel, "set.licNumber" to licenceNumber,
        "set.licSchool" to licenceSchool, "set.licSkills" to licenceSkills,
        // Wave 6, Agent A (6.1, 6.4). The fetch time is text: the store keeps no Long.
        "set.extVarioAddr" to extVarioAddress, "set.extVarioName" to extVarioName, "set.extVarioClassic" to extVarioClassic,
        "set.altMode" to altMode.name, "set.qnh" to qnhHpa.toString(), "set.qnhAt" to qnhAtMs.toString(),
        "set.qnhWeb" to qnhFromWeb, "set.toHeight" to takeoffHeightM?.toString(), "set.toName" to takeoffName,
        "set.toLat" to takeoffLat?.toString(), "set.toLon" to takeoffLon?.toString(),
        // Wave 6, Agent C (6.5, 6.6)
        "set.lowPower" to lowPower, "set.ptOn" to puretrackOn, "set.ptId" to puretrackId,
        // G0
        KEY_PILOT_LEVEL to pilotLevel,
        // G1
        "set.showTrophies" to showTrophies, "set.introduce" to introduceFeatures,
        "set.showForm" to showForm // Pack B
    )

    companion object {
        const val GEAR_KG = 20.0
        /** Keys used before the settings store existed; kept so nothing already set is lost. */
        const val KEY_DEMO = "demoMode"
        const val KEY_DARK = "bentoDark"
        const val KEY_SOUND = "varioSound"
        /** Written by the home screen once it has offered the sample flights (every install before Wave 5 has it). */
        const val KEY_SAMPLES_OFFERED = "samplesOffered"
        /** G0: the game's stage. */
        const val KEY_PILOT_LEVEL = "set.pilotLevel"
        /** G0: the stages the pilot can pick; "" means worked out from the logbook. */
        val PILOT_LEVELS = listOf("student", "new", "club", "xc", "comp")

        /** Reads stored values; anything missing or of the wrong type falls back to the default. */
        fun fromMap(m: Map<String, *>): Prefs {
            val d = Prefs()
            // Wave 5, R1: an install from before Wave 5 (it has offered the sample flights) keeps demo mode on unless
            // the pilot changed it, and skips the welcome cards. A new install starts with demo off and the cards.
            val oldInstall = m.containsKey(KEY_SAMPLES_OFFERED)
            fun b(k: String, def: Boolean) = m[k] as? Boolean ?: def
            fun i(k: String): Int? = (m[k] as? Number)?.toInt()
            fun f(k: String): Double? = when (val v = m[k]) {
                is Number -> v.toDouble()
                is String -> v.toDoubleOrNull()
                else -> null
            }?.takeIf { !it.isNaN() && !it.isInfinite() }
            fun s(k: String, def: String) = m[k] as? String ?: def
            fun <E : Enum<E>> e(k: String, values: Array<E>, def: E) = values.firstOrNull { it.name == m[k] } ?: def
            fun lim(k: String, kind: LimitKind): Double? = f(k)?.takeIf { it in PersonalLimits.RANGES.getValue(kind) } // Wave 7, 7.1
            val w = d.wing
            return Prefs(
                alt = e("set.alt", AltUnit.entries.toTypedArray(), d.alt),
                climb = e("set.climb", ClimbUnit.entries.toTypedArray(), d.climb),
                speed = e("set.speed", SpeedUnit.entries.toTypedArray(), d.speed),
                dist = e("set.dist", DistUnit.entries.toTypedArray(), d.dist),
                wing = Wing(
                    make = s("set.wing.make", w.make), model = s("set.wing.model", w.model), size = s("set.wing.size", w.size),
                    cert = e("set.wing.cert", Cert.entries.toTypedArray(), w.cert),
                    generic = b("set.wing.generic", w.generic), hoursOffset = f("set.wing.hours") ?: w.hoursOffset,
                    minSinkKmh = f("set.wing.p1v") ?: w.minSinkKmh, minSink = f("set.wing.p1s") ?: w.minSink,
                    trimKmh = f("set.wing.p2v") ?: w.trimKmh, trimSink = f("set.wing.p2s") ?: w.trimSink,
                    fullBarKmh = f("set.wing.p3v") ?: w.fullBarKmh, fullBarSink = f("set.wing.p3s") ?: w.fullBarSink,
                    referenceKg = f("set.wing.refKg")
                ),
                bodyKg = f("set.bodyKg") ?: d.bodyKg,
                restingHr = i("set.restHr"), maxHr = i("set.maxHr"), birthYear = i("set.born"),
                varioSound = b(KEY_SOUND, d.varioSound), varioStyle = s("set.varioStyle", d.varioStyle), nearThermal = b("set.nearThermal", d.nearThermal), voice = b("set.voice", d.voice),
                voiceEveryMin = i("set.voiceEvery")?.takeIf { it in VOICE_INTERVALS } ?: d.voiceEveryMin,
                sayAltitude = b("set.sayAlt", d.sayAltitude), sayClimb = b("set.sayClimb", d.sayClimb),
                sayGoal = b("set.sayGoal", d.sayGoal), sayWind = b("set.sayWind", d.sayWind),
                quietInClimb = b("set.quietClimb", d.quietInClimb), voiceOverVario = b("set.voiceOver", d.voiceOverVario),
                drinkOn = b("set.drinkOn", d.drinkOn), drinkEveryMin = i("set.drinkMin") ?: d.drinkEveryMin,
                fatigueOn = b("set.fatigueOn", d.fatigueOn), fatigueAfterH = f("set.fatigueH") ?: d.fatigueAfterH,
                retrieveName = s("set.retName", d.retrieveName), retrieveNumber = s("set.retNumber", d.retrieveNumber),
                demo = b(KEY_DEMO, oldInstall), dark = b(KEY_DARK, d.dark),
                openAipKey = s("set.oaipKey", d.openAipKey), airspaceWarn = b("set.airWarn", d.airspaceWarn),
                airspaceEfg = b("set.airEfg", d.airspaceEfg), airspaceOff = s("set.airOff", d.airspaceOff), terrainWarn = b("set.terrWarn", d.terrainWarn),
                mcSetting = f("set.mc")?.takeIf { it == StfMaths.AUTO || it in StfMaths.MC_CHOICES } ?: d.mcSetting,
                // Wave 3, S2
                pilotName = s("set.pilotName", d.pilotName), liveOn = b("set.liveOn", d.liveOn),
                liveEverySec = i("set.liveEvery")?.takeIf { it in LIVE_INTERVALS } ?: d.liveEverySec,
                // Wave 3, S3
                crashOn = b("set.crashOn", d.crashOn),
                crashG = f("set.crashG")?.takeIf { it in CRASH_G_RANGE } ?: d.crashG,
                crashCountdownS = i("set.crashCount")?.takeIf { it in CRASH_COUNTDOWN_RANGE } ?: d.crashCountdownS,
                // Wave 4, I4-task
                finalGlideMarginM = f("set.fgMargin")?.takeIf { it in FINAL_GLIDE_MARGINS } ?: d.finalGlideMarginM,
                // Wave 4, I4-score
                sayScore = b("set.sayScore", d.sayScore),
                // Wave 5
                welcomeDone = b("set.welcomeDone", oldInstall), preflightCheck = b("set.preflight", d.preflightCheck),
                autoStop = b("set.autoStop", d.autoStop),
                reportsChoice = i("set.reports")?.takeIf { it in -1..1 } ?: d.reportsChoice,
                gloveMode = b("set.glove", d.gloveMode), volumeKeysPage = b("set.volPage", d.volumeKeysPage),
                contrastInFlight = b("set.contrast", d.contrastInFlight),
                // Wave 6, 6.2 and 6.3 (Agent B)
                flightPages = s("set.flightPages", d.flightPages), autoPage = b("set.autoPage", d.autoPage), hotspots = b("set.hotspots", d.hotspots), landingsOnMap = b("set.landings", d.landingsOnMap), cables = b("set.cables", d.cables), traffic = b("set.traffic", d.traffic), trafficVoice = b("set.trafficVoice", d.trafficVoice), osmSites = b("set.osmSites", d.osmSites), watchedSites = s("set.watchedSites", d.watchedSites), windStations = b("set.windStations", d.windStations), windStationVoice = b("set.windStationVoice", d.windStationVoice), rainRadar = b("set.rainRadar", d.rainRadar), newMap = b("set.newMap", d.newMap), faiHelper = b("set.faiHelper", d.faiHelper), dimOnGlide = b("set.dimOnGlide", d.dimOnGlide),
                sideways = b("set.sideways", d.sideways), colourSafe = b("set.colourSafe", d.colourSafe), savedSetups = s("set.savedSetups", d.savedSetups),
                thermalAssist = AssistMode.of(m["set.thAssist"] as? String).key,
                thermalAssistNorthUp = b("set.thAssistNorth", d.thermalAssistNorthUp),
                // Wave 7, 7.1 (Agent D): a value outside its range is dropped (back to the default)
                limWindKmh = lim("set.lim.wind", LimitKind.WIND), limGustKmh = lim("set.lim.gust", LimitKind.GUST),
                limSpreadKmh = lim("set.lim.spread", LimitKind.SPREAD), limWindAloftKmh = lim("set.lim.aloft", LimitKind.WIND_ALOFT),
                limThermals = i("set.lim.therm")?.takeIf { it.toDouble() in PersonalLimits.RANGES.getValue(LimitKind.THERMALS) },
                limBaseM = lim("set.lim.base", LimitKind.BASE), limRainPct = lim("set.lim.rain", LimitKind.RAIN),
                // Wave 7, 7.4 (Agent F)
                licenceFederation = s("set.licFed", d.licenceFederation).takeIf { f -> f.isEmpty() || Licence.federation(f) != null } ?: d.licenceFederation,
                licenceLevel = s("set.licLevel", d.licenceLevel), licenceNumber = s("set.licNumber", d.licenceNumber),
                licenceSchool = s("set.licSchool", d.licenceSchool), licenceSkills = s("set.licSkills", d.licenceSkills),
                // Wave 6, Agent A (6.1, 6.4)
                extVarioAddress = s("set.extVarioAddr", d.extVarioAddress), extVarioName = s("set.extVarioName", d.extVarioName),
                extVarioClassic = b("set.extVarioClassic", d.extVarioClassic),
                altMode = e("set.altMode", AltMode.entries.toTypedArray(), d.altMode),
                qnhHpa = f("set.qnh")?.takeIf { it in Altimeter.QNH_RANGE } ?: d.qnhHpa,
                qnhAtMs = f("set.qnhAt")?.toLong()?.takeIf { it >= 0 } ?: d.qnhAtMs,
                qnhFromWeb = b("set.qnhWeb", d.qnhFromWeb),
                takeoffHeightM = f("set.toHeight")?.takeIf { it in Altimeter.HEIGHT_RANGE },
                takeoffName = s("set.toName", d.takeoffName),
                takeoffLat = f("set.toLat")?.takeIf { it in -90.0..90.0 }, takeoffLon = f("set.toLon")?.takeIf { it in -180.0..180.0 },
                // Wave 6, Agent C (6.5, 6.6)
                lowPower = b("set.lowPower", d.lowPower), puretrackOn = b("set.ptOn", d.puretrackOn),
                puretrackId = s("set.ptId", d.puretrackId),
                // G0: an unknown stage is dropped (worked out from the logbook again).
                pilotLevel = s(KEY_PILOT_LEVEL, d.pilotLevel).takeIf { it in PILOT_LEVELS } ?: "",
                // G1
                showTrophies = b("set.showTrophies", d.showTrophies), introduceFeatures = b("set.introduce", d.introduceFeatures),
                showForm = b("set.showForm", d.showForm) // Pack B
            )
        }

        val VOICE_INTERVALS = listOf(1, 2, 5)
        /** Wave 3, S2: seconds between live points. */
        val LIVE_INTERVALS = listOf(15, 30, 60)

        // Wave 3, S3: the crash detection limits the settings allow.
        val CRASH_G_RANGE = 3.0..6.0
        val CRASH_COUNTDOWN_RANGE = 30..120

        /** Wave 4, I4-task: the final glide margins the pilot can pick, m. */
        val FINAL_GLIDE_MARGINS = listOf(100.0, 200.0, 300.0, 500.0)
    }
}

/**
 * The one settings store, backed by the app's existing "garud" preferences file.
 * Demo mode, the light or dark look and the vario sound switch keep their old keys, and
 * [DemoMode], [Look] and [com.paraglidingatlas.garud.record.VarioSound] follow this store.
 */
object Settings {
    private val _state = MutableStateFlow(Prefs())
    val state: StateFlow<Prefs> = _state

    private fun prefs(c: Context) = c.getSharedPreferences("garud", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val sp = prefs(context)
        val p = Prefs.fromMap(sp.all)
        // Wave 5, R1: the first load fixes demo mode and the welcome cards for good, so writing the sample-flight
        // marker later cannot turn a new install into an "old" one.
        if (!sp.contains(Prefs.KEY_DEMO) || !sp.contains("set.welcomeDone")) {
            sp.edit().putBoolean(Prefs.KEY_DEMO, p.demo).putBoolean("set.welcomeDone", p.welcomeDone).apply()
        }
        publish(p)
    }

    /** Changes some options and saves them: `Settings.update(ctx) { it.copy(voice = true) }`. */
    @Synchronized
    fun update(context: Context, change: (Prefs) -> Prefs) {
        val old = _state.value
        val new = change(old)
        if (new == old) return
        publish(new)
        val oldMap = old.toMap()
        val e = prefs(context).edit()
        for ((k, v) in new.toMap()) {
            if (v == oldMap[k] && prefs(context).contains(k)) continue
            when (v) {
                null -> e.remove(k)
                is Boolean -> e.putBoolean(k, v)
                is Int -> e.putInt(k, v)
                is Float -> e.putFloat(k, v)
                is String -> e.putString(k, v)
            }
        }
        e.apply()
    }

    private fun publish(p: Prefs) {
        _state.value = p
        DemoMode.mirror(p.demo)
        Look.mirror(p.dark)
        com.paraglidingatlas.garud.record.VarioSound.mirror(p.varioSound)
    }
}
