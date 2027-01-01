package com.paraglidingatlas.garud.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Every screen the app can show apart from the in-flight screen, which always wins while recording.
 * Adding a screen: one case here (with its [key] and a line in [Screen.parse]) and one line in Screens.kt.
 */
sealed interface Screen {
    /** A short text form, so the back stack can be saved when the phone rotates or Android pauses the app. */
    val key: String

    data object Home : Screen { override val key = "home" }
    data class Debrief(val id: String) : Screen { override val key = "debrief/$id" }
    data class Finding(val id: String, val index: Int) : Screen { override val key = "finding/$index/$id" }
    data object Strap : Screen { override val key = "strap" }
    data object Goal : Screen { override val key = "goal" }
    data object Map : Screen { override val key = "map" }
    data object Sos : Screen { override val key = "sos" }
    /** Step 24: the Emergency page (position to read out, numbers, nearest help, what to do). */
    data object Emergency : Screen { override val key = "emergency" }
    /** Step 25: the overdue alert ("Back by"). */
    data object DueBack : Screen { override val key = "dueback" }
    data object Settings : Screen { override val key = "settings" }
    /** One of the tensest moments of a flight, at epoch milliseconds [tMs]. */
    data class Moment(val id: String, val tMs: Long) : Screen { override val key = "moment/$tMs/$id" }
    data object Readiness : Screen { override val key = "readiness" }
    data object Breathing : Screen { override val key = "breathing" }
    data class Retrieve(val id: String) : Screen { override val key = "retrieve/$id" }
    data object Gear : Screen { override val key = "gear" }
    // Wave 2, Agent B (A3, P1).
    data class Replay(val id: String) : Screen { override val key = "replay/$id" }
    data class ShareCard(val id: String) : Screen { override val key = "sharecard/$id" }
    /** Wave 8, 8.1: put one flight on the web, see its link, remove it. */
    data class WebShare(val id: String) : Screen { override val key = "webshare/$id" }
    data object Weather : Screen { override val key = "weather" }
    /** Wave 2, A1: one thermal of a flight, by its place in the flight's list of thermals. */
    data class Thermal(val id: String, val index: Int) : Screen { override val key = "thermal/$index/$id" }
    /** Wave 2, A2: the monthly time split. */
    data object Stats : Screen { override val key = "stats" }
    // Wave 3, T1: tour mode (start or join a group) and the guide view.
    data object Tour : Screen { override val key = "tour" }
    data object TourGuide : Screen { override val key = "tourguide" }
    /** Wave 8, 8.2: the end-of-tour report. */
    data object TourReport : Screen { override val key = "tourreport" }
    /** Wave 8, 8.3: the guide's card of one pilot, and the review of one flight the pilot shows the guide. */
    data class TourPilot(val pilotId: String) : Screen { override val key = "tourpilot/$pilotId" }
    data class GuideFlight(val flightId: Long) : Screen { override val key = "guideflight/$flightId" }
    // Wave 4, P3: the Atlas site guide, one site, and the weather for a given place (a site's take-off).
    data object Sites : Screen { override val key = "sites" }
    data class Site(val id: String) : Screen { override val key = "site/$id" }
    data class WeatherAt(val place: com.paraglidingatlas.garud.data.WeatherPlace) : Screen {
        override val key = "weatherat/${place.lat},${place.lon},${place.elevM}/${place.name}"
    }
    // Wave 4, I4-task: the task for the next flight.
    data object Task : Screen { override val key = "task" }
    // Wave 5: first run (R1), pre-flight check and battery guide (R3), import and backup (R5, R6),
    // logbook and editing a flight (R7), feedback (R8).
    data object Welcome : Screen { override val key = "welcome" }
    data object Preflight : Screen { override val key = "preflight" }
    data object BatteryGuide : Screen { override val key = "battery" }
    data object Import : Screen { override val key = "import" }
    data object Backup : Screen { override val key = "backup" }
    data object Account : Screen { override val key = "account" } // Wave 8, 8.4
    data object Logbook : Screen { override val key = "logbook" }
    data class EditFlight(val id: String) : Screen { override val key = "editflight/$id" }
    data object Feedback : Screen { override val key = "feedback" }
    // Wave 6: Bluetooth vario (6.1), altimeter setting (6.4), flight pages (6.3), watch or ring readiness (6.7).
    data object ExtVario : Screen { override val key = "extvario" }
    data object Altimeter : Screen { override val key = "altimeter" }
    data object FlightPages : Screen { override val key = "flightpages" }
    data object HealthLink : Screen { override val key = "healthlink" }
    // Wave 7: go or no-go and limits (7.1), flyable for you (7.7), confidence (7.3), licence logbook (7.4),
    // manoeuvres of one flight and the SIV log (7.5, 7.6).
    data object GoNoGo : Screen { override val key = "gonogo" }
    data object Limits : Screen { override val key = "limits" }
    data object Flyable : Screen { override val key = "flyable" }
    data object Confidence : Screen { override val key = "confidence" }
    data object Licence : Screen { override val key = "licence" }
    data class Manoeuvres(val id: String) : Screen { override val key = "manoeuvres/$id" }
    data object SivLog : Screen { override val key = "sivlog" }
    // G0: the owner's check of the trophy engine.
    data object GameCheck : Screen { override val key = "gamecheck" }
    // G1: the Progress hub and cabinet (A), one trophy by award key (A), the passport and season story (C),
    // everything Garud can do (B), Good Calls (D; [GoodCall.new] opens the card for a new one) and the ground log (D).
    data object Progress : Screen { override val key = "progress" }
    data class Trophy(val awardKey: String) : Screen { override val key = "trophy/$awardKey" }
    data object Passport : Screen { override val key = "passport" }
    data object Season : Screen { override val key = "season" }
    data object Features : Screen { override val key = "features" }
    data class GoodCall(val new: Boolean = false) : Screen { override val key = if (new) "goodcall/new" else "goodcall" }
    data object GroundLog : Screen { override val key = "groundlog" }
    // Pack C (chat 34): the pilot's bests with the sites flown, and the Year in the Air.
    data object Bests : Screen { override val key = "bests" }
    data class Year(val year: Int) : Screen { override val key = "year/$year" }
    /** Pack B (chat 34): the morning flying report. */
    data object Morning : Screen { override val key = "morning" }

    companion object {
        /** Reads a [key] back; null for anything unknown, e.g. a screen removed in a later version. */
        fun parse(key: String): Screen? {
            val parts = key.split('/', limit = 3)
            return when (parts[0]) {
                "home" -> Home
                "debrief" -> parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Debrief(key.substringAfter('/')) }
                "finding" -> {
                    val i = parts.getOrNull(1)?.toIntOrNull()
                    val id = parts.getOrNull(2)
                    if (i != null && i >= 0 && !id.isNullOrEmpty()) Finding(id, i) else null
                }
                "strap" -> Strap
                "goal" -> Goal
                "map" -> Map
                "sos" -> Sos
                "emergency" -> Emergency
                "dueback" -> DueBack
                "settings" -> Settings
                "moment" -> {
                    val t = parts.getOrNull(1)?.toLongOrNull()
                    val id = parts.getOrNull(2)
                    if (t != null && !id.isNullOrEmpty()) Moment(id, t) else null
                }
                "readiness" -> Readiness
                "breathing" -> Breathing
                "retrieve" -> parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Retrieve(key.substringAfter('/')) }
                "gear" -> Gear
                "replay" -> parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Replay(key.substringAfter('/')) }
                "sharecard" -> parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { ShareCard(key.substringAfter('/')) }
                "webshare" -> parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { WebShare(key.substringAfter('/')) } // Wave 8, 8.1
                "weather" -> Weather
                "thermal" -> {
                    val i = parts.getOrNull(1)?.toIntOrNull()
                    val id = parts.getOrNull(2)
                    if (i != null && i >= 0 && !id.isNullOrEmpty()) Thermal(id, i) else null
                }
                "stats" -> Stats
                "tour" -> Tour // Wave 3, T1
                "tourguide" -> TourGuide // Wave 3, T1
                "tourreport" -> TourReport // Wave 8, 8.2
                "tourpilot" -> parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { TourPilot(key.substringAfter('/')) } // Wave 8, 8.3
                "guideflight" -> parts.getOrNull(1)?.toLongOrNull()?.let { GuideFlight(it) } // Wave 8, 8.3
                "sites" -> Sites // Wave 4, P3
                "site" -> parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Site(key.substringAfter('/')) } // Wave 4, P3
                "weatherat" -> { // Wave 4, P3
                    val n = parts.getOrNull(1)?.split(',')?.map { it.toDoubleOrNull() }
                    val name = parts.getOrNull(2)
                    if (n != null && n.size == 3 && n[0] != null && n[1] != null && !name.isNullOrEmpty())
                        WeatherAt(com.paraglidingatlas.garud.data.WeatherPlace(name, n[0]!!, n[1]!!, n[2] ?: Double.NaN)) else null
                }
                "task" -> Task // Wave 4, I4-task
                // Wave 5
                "welcome" -> Welcome
                "preflight" -> Preflight
                "battery" -> BatteryGuide
                "import" -> Import
                "backup" -> Backup
                "account" -> Account // Wave 8, 8.4
                "logbook" -> Logbook
                "editflight" -> parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { EditFlight(key.substringAfter('/')) }
                "feedback" -> Feedback
                // Wave 6
                "extvario" -> ExtVario
                "altimeter" -> Altimeter
                "flightpages" -> FlightPages
                "healthlink" -> HealthLink
                // Wave 7
                "gonogo" -> GoNoGo
                "limits" -> Limits
                "flyable" -> Flyable
                "confidence" -> Confidence
                "licence" -> Licence
                "manoeuvres" -> parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Manoeuvres(key.substringAfter('/')) }
                "sivlog" -> SivLog
                "gamecheck" -> GameCheck // G0
                // G1
                "progress" -> Progress
                "trophy" -> parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Trophy(key.substringAfter('/')) }
                "passport" -> Passport
                "season" -> Season
                "features" -> Features
                "goodcall" -> GoodCall(parts.getOrNull(1) == "new")
                "groundlog" -> GroundLog
                "bests" -> Bests
                "morning" -> Morning
                "year" -> parts.getOrNull(1)?.toIntOrNull()?.let { Year(it) }
                else -> null
            }
        }
    }
}

/**
 * The back stack. Home is always at the bottom and never popped, so back from home leaves the app
 * as before. Plain Kotlin, so it can be tested.
 */
class Router(initial: List<Screen> = listOf(Screen.Home)) {
    private val _stack = MutableStateFlow(normalise(initial))
    val stack: StateFlow<List<Screen>> = _stack

    val current: Screen get() = _stack.value.last()

    /** Opens [screen] on top. Opening the screen already shown does nothing. */
    fun open(screen: Screen) {
        val s = _stack.value
        if (s.last() == screen) return
        _stack.value = normalise(s + screen)
    }

    /** One step back. False when already at home, so the caller lets Android handle it. */
    fun back(): Boolean {
        val s = _stack.value
        if (s.size <= 1) return false
        _stack.value = s.dropLast(1)
        return true
    }

    /** Swaps the top screen for [screen], e.g. moving between findings without piling them up. */
    fun replace(screen: Screen) {
        _stack.value = normalise(_stack.value.dropLast(1) + screen)
    }

    /** Back to home with nothing else open. */
    fun home() {
        _stack.value = listOf(Screen.Home)
    }

    /** Home, then [screen]: used when a flight has just been saved or recovered. */
    fun resetTo(screen: Screen) {
        _stack.value = normalise(listOf(screen))
    }

    fun save(): String = _stack.value.joinToString("\n") { it.key }

    companion object {
        fun restore(saved: String?): Router =
            Router(saved?.lines()?.mapNotNull { Screen.parse(it) } ?: emptyList())

        /** Home first and only once; no two copies of a screen next to each other. */
        private fun normalise(l: List<Screen>): List<Screen> {
            val out = ArrayList<Screen>()
            out.add(Screen.Home)
            for (s in l) if (s != Screen.Home && out.last() != s) out.add(s)
            return out
        }
    }
}
