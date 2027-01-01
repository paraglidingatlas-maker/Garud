package com.paraglidingatlas.garud.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.paraglidingatlas.garud.record.LiveState
import com.paraglidingatlas.garud.record.StrapState

/** The one place that says which composable shows each [Screen]. New screens add a line here. */
@Composable
fun ScreenHost(screen: Screen, router: Router, live: LiveState, strap: StrapState, demo: Boolean) {
    val back: () -> Unit = { router.back() }
    val open: (Screen) -> Unit = { router.open(it) } // G1: game screens open any screen through this
    DiscoveryOpened(screen) // G1, builder B: opening a feature's screen clears its "New" mark
    when (screen) {
        Screen.Home -> HomeScreen(
            live, strap,
            onOpen = { router.open(Screen.Debrief(it)) },
            onStrap = { router.open(Screen.Strap) },
            onGoal = { router.open(Screen.Goal) },
            onSos = { router.open(Screen.Emergency) },
            onMap = { router.open(Screen.Map) },
            onSettings = { router.open(Screen.Settings) },
            onReadiness = { router.open(Screen.Readiness) },
            onBreathe = { router.open(Screen.Breathing) },
            onGear = { router.open(Screen.Gear) },
            onRetrieve = { router.open(Screen.Retrieve(it)) },
            onWeather = { router.open(Screen.Weather) },
            onStats = { router.open(Screen.Stats) },
            onTour = { router.open(Screen.Tour) }, // Wave 3, T1
            onSites = { router.open(Screen.Sites) }, onSite = { router.open(Screen.Site(it)) }, // Wave 4, P3
            onTask = { router.open(Screen.Task) }, // Wave 4, I4-task
            // Wave 5
            onWelcome = { router.open(Screen.Welcome) }, onPreflight = { router.open(Screen.Preflight) },
            onLogbook = { router.open(Screen.Logbook) }, onImport = { router.open(Screen.Import) },
            // Wave 7
            onGoNoGo = { router.open(Screen.GoNoGo) }, onFlyable = { router.open(Screen.Flyable) },
            onConfidence = { router.open(Screen.Confidence) }, onSivLog = { router.open(Screen.SivLog) },
            onLicence = { router.open(Screen.Licence) },
            onScreen = open // G1
        )
        is Screen.Debrief -> DebriefScreen(screen.id, onBack = back, onFinding = { router.open(Screen.Finding(screen.id, it)) },
            onMoment = { router.open(Screen.Moment(screen.id, it)) }, onRetrieve = { router.open(Screen.Retrieve(screen.id)) },
            onReplay = { router.open(Screen.Replay(screen.id)) }, onShareCard = { router.open(Screen.ShareCard(screen.id)) },
            onThermal = { router.open(Screen.Thermal(screen.id, it)) },
            onEdit = { router.open(Screen.EditFlight(screen.id)) }, // Wave 5, R7
            onManoeuvres = { router.open(Screen.Manoeuvres(screen.id)) }, // Wave 7, 7.5 and 7.6
            onScarePlan = { router.open(Screen.Confidence) }, // Wave 7, 7.3
            onWebPage = { router.open(Screen.WebShare(screen.id)) }, // Wave 8, 8.1
            onScreen = open) // G1
        // Keyed, so stepping to the next finding starts the screen (and its map) afresh.
        is Screen.Finding -> key(screen.key) {
            FindingScreen(screen.id, screen.index, onBack = back, onOpen = { router.replace(Screen.Finding(screen.id, it)) })
        }
        Screen.Strap -> StrapScreen(strap, live.hr, demo, onBack = back)
        Screen.Goal -> GoalScreen(onBack = back, onMap = { router.open(Screen.Map) }, onTask = { router.open(Screen.Task) }) // Wave 4, I4-task: onTask
        Screen.Map -> MapScreen(onBack = back)
        Screen.Sos -> SosScreen(onBack = back)
        Screen.Emergency -> EmergencyScreen(onBack = back, onContact = { router.open(Screen.Sos) }, live = live.takeIf { it.hasFix }, onDueBack = { router.open(Screen.DueBack) }) // Step 24
        Screen.DueBack -> DueBackScreen(onBack = back, onContact = { router.open(Screen.Sos) }) // Step 25
        Screen.Settings -> SettingsScreen(onBack = back, onGear = { router.open(Screen.Gear) },
            // Wave 5
            onBattery = { router.open(Screen.BatteryGuide) }, onImport = { router.open(Screen.Import) },
            onBackup = { router.open(Screen.Backup) }, onAccount = { router.open(Screen.Account) }, onFeedback = { router.open(Screen.Feedback) },
            onWelcome = { router.open(Screen.Welcome) },
            // Wave 6 and 7
            onExtVario = { router.open(Screen.ExtVario) }, onAltimeter = { router.open(Screen.Altimeter) },
            onFlightPages = { router.open(Screen.FlightPages) }, onHealthLink = { router.open(Screen.HealthLink) },
            onLimits = { router.open(Screen.Limits) }, onLicence = { router.open(Screen.Licence) },
            onGameCheck = { router.open(Screen.GameCheck) }, // G0
            onFeatures = { router.open(Screen.Features) }) // G1 review
        is Screen.Moment -> key(screen.key) {
            MomentScreen(screen.id, screen.tMs, onBack = back, onOpen = { router.replace(Screen.Moment(screen.id, it)) })
        }
        Screen.Readiness -> ReadinessScreen(strap, live.hr, demo, onBack = back,
            onBreathe = { router.replace(Screen.Breathing) }, onStrap = { router.open(Screen.Strap) })
        Screen.Breathing -> BreathingScreen(strap, live.hr, demo, onBack = back)
        is Screen.Retrieve -> RetrieveScreen(screen.id, onBack = back)
        Screen.Gear -> GearScreen(onBack = back)
        is Screen.Replay -> ReplayScreen(screen.id, onBack = back)
        is Screen.ShareCard -> ShareCardScreen(screen.id, onBack = back, onWebPage = { router.open(Screen.WebShare(screen.id)) })
        is Screen.WebShare -> key(screen.key) { WebShareScreen(screen.id, onBack = back) } // Wave 8, 8.1
        Screen.Weather -> WeatherScreen(onBack = back)
        // Wave 2, A1 and A2. Keyed, so stepping to the next thermal starts the screen (and its map) afresh.
        is Screen.Thermal -> key(screen.key) {
            ThermalScreen(screen.id, screen.index, onBack = back, onOpen = { router.replace(Screen.Thermal(screen.id, it)) })
        }
        Screen.Stats -> StatsScreen(onBack = back)
        Screen.Tour -> TourScreen(onBack = back, onGuide = { router.open(Screen.TourGuide) }, onReport = { router.open(Screen.TourReport) }) // Wave 3, T1
        Screen.TourReport -> TourReportScreen(onBack = back, onFlight = { router.open(Screen.Debrief(it)) }) // Wave 8, 8.2
        Screen.TourGuide -> TourGuideScreen(onBack = back, onPilot = { router.open(Screen.TourPilot(it)) }) // Wave 3, T1
        // Wave 8, 8.3: the guide and school dashboard.
        is Screen.TourPilot -> key(screen.key) { TourPilotScreen(screen.pilotId, onBack = back, onFlight = { router.open(Screen.GuideFlight(it)) }) }
        is Screen.GuideFlight -> key(screen.key) { GuideFlightScreen(screen.flightId, onBack = back) }
        // Wave 4, P3: site guide.
        Screen.Sites -> SitesScreen(onBack = back, onSite = { router.open(Screen.Site(it)) })
        is Screen.Site -> key(screen.key) { SiteScreen(screen.id, onBack = back, onWeather = { router.open(Screen.WeatherAt(it)) }) }
        is Screen.WeatherAt -> key(screen.key) { WeatherScreen(onBack = back, at = screen.place) }
        Screen.Task -> TaskScreen(onBack = back) // Wave 4, I4-task
        // Wave 5
        Screen.Welcome -> WelcomeScreen(onDone = back, onSos = { router.open(Screen.Sos) }, onSettings = { router.open(Screen.Settings) })
        Screen.Preflight -> PreflightScreen(strap, live.hr, onBack = back, onBattery = { router.open(Screen.BatteryGuide) },
            onStrap = { router.open(Screen.Strap) })
        Screen.BatteryGuide -> BatteryGuideScreen(onBack = back)
        Screen.Import -> ImportScreen(onBack = back, onOpen = { router.replace(Screen.Debrief(it)) })
        Screen.Backup -> BackupScreen(onBack = back)
        Screen.Account -> AccountScreen(onBack = back) // Wave 8, 8.4
        Screen.Logbook -> LogbookScreen(onBack = back, onOpen = { router.open(Screen.Debrief(it)) },
            onEdit = { router.open(Screen.EditFlight(it)) }, onImport = { router.open(Screen.Import) }, onScreen = open)
        is Screen.EditFlight -> key(screen.key) { EditFlightScreen(screen.id, onBack = back) }
        Screen.Feedback -> FeedbackScreen(onBack = back)
        // Wave 6
        Screen.ExtVario -> ExtVarioScreen(onBack = back)
        Screen.Altimeter -> AltimeterScreen(onBack = back)
        Screen.FlightPages -> FlightPagesScreen(onBack = back)
        Screen.HealthLink -> HealthLinkScreen(onBack = back)
        // Wave 7
        Screen.GoNoGo -> GoNoGoScreen(onBack = back, onLimits = { router.open(Screen.Limits) },
            onReadiness = { router.open(Screen.Readiness) }, onWeather = { router.open(Screen.Weather) },
            onSite = { router.open(Screen.Site(it)) }, onFlyable = { router.open(Screen.Flyable) }, // Wave 7, 7.1 and 7.7
            onNotFlying = { router.open(Screen.GoodCall(new = true)) }) // G1, builder D
        Screen.Limits -> LimitsScreen(onBack = back)
        Screen.Flyable -> FlyableScreen(onBack = back, onSite = { router.open(Screen.Site(it)) },
            onLimits = { router.open(Screen.Limits) })
        Screen.Confidence -> ConfidenceScreen(onBack = back, onOpen = { router.open(Screen.Debrief(it)) })
        Screen.Licence -> LicenceScreen(onBack = back)
        is Screen.Manoeuvres -> key(screen.key) { ManoeuvresScreen(screen.id, onBack = back) }
        Screen.SivLog -> SivLogScreen(onBack = back, onOpen = { router.open(Screen.Manoeuvres(it)) })
        Screen.GameCheck -> GameCheckScreen(onBack = back) // G0
        // G1
        Screen.Progress -> ProgressScreen(onBack = back, onScreen = open)
        is Screen.Trophy -> key(screen.key) { TrophyScreen(screen.awardKey, onBack = back, onScreen = open) }
        Screen.Passport -> PassportScreen(onBack = back, onScreen = open)
        Screen.Season -> SeasonStoryScreen(onBack = back, onScreen = open)
        Screen.Features -> FeaturesScreen(onBack = back, onScreen = open)
        is Screen.GoodCall -> key(screen.key) { GoodCallScreen(screen.new, onBack = back, onScreen = open) }
        Screen.GroundLog -> GroundLogScreen(onBack = back, onScreen = open)
        // Pack C (chat 34)
        Screen.Bests -> BestsScreen(onBack = back, onScreen = open)
        Screen.Morning -> MorningScreen(onBack = back, onScreen = open) // Pack B
        is Screen.Year -> key(screen.key) { YearScreen(screen.year, onBack = back, onScreen = { if (it is Screen.Year) router.replace(it) else open(it) }) }
    }
}
