package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.BatteryNow
import com.paraglidingatlas.garud.data.BatteryWatch
import com.paraglidingatlas.garud.data.BoxValue
import com.paraglidingatlas.garud.data.FlightPage
import com.paraglidingatlas.garud.data.Glide
import com.paraglidingatlas.garud.data.PageBox
import com.paraglidingatlas.garud.data.PageGrid
import com.paraglidingatlas.garud.data.Wind
import com.paraglidingatlas.garud.data.compass
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.Polar
import com.paraglidingatlas.garud.data.RingMaths
import com.paraglidingatlas.garud.data.StfMaths
import com.paraglidingatlas.garud.data.WindEstimator
import com.paraglidingatlas.garud.record.LiveState
import com.paraglidingatlas.garud.record.TaskLive
import com.paraglidingatlas.garud.record.XcWatch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

// Wave 6, 6.3: the Vario page, the custom pages of boxes, and the page tabs.

/**
 * Wave 6, 6.3: the altimeter setting's short label ("QNH", "TO", "Auto") for the "Altimeter setting" box. Agent A's
 * altimeter (6.4) provides it around the flight screen; null shows "—".
 */
val LocalAltimeterLabel = compositionLocalOf<String?> { null }

/** Everything a box can show, read once per frame of the flight screen. Metric; [boxText] turns it into the pilot's units. */
class BoxInputs(
    val hasFix: Boolean = false,
    val altM: Double = 0.0,
    val aglM: Double? = null,
    val climb: Float = 0f,
    val avg30: Float? = null,
    val speedMs: Float = 0f,
    val airspeedMs: Double? = null,
    val glide: Float? = null,
    val wind: Wind? = null,
    val hr: Int? = null,
    val elapsedS: Long = 0,
    val clockMs: Long = 0,
    val takeoffDistM: Double? = null,
    val takeoffHeightM: Double? = null,
    val goalName: String? = null,
    val goalDistM: Double? = null,
    val goalArrivalM: Double? = null,
    val xcKm: Double? = null,
    val xcType: String? = null,
    val nextTpName: String? = null,
    val nextTpDistM: Double? = null,
    val battery: BatteryNow? = null,
    val altimeter: String? = null,
    /** Starter Garud, the "Way back" box: where to ("take-off" or the goal's name), how far and whether it is in reach. */
    val backName: String? = null,
    val backDistM: Double? = null,
    val backReach: Glide.Reach? = null,
    // Build 2, the competition boxes. [hasTask]: a task is being flown.
    val hasTask: Boolean = false,
    /** Ms until the first start gate opens; 0 once open; null without gates. */
    val gateInMs: Long? = null,
    /** Seconds since the start was taken; null before. */
    val sinceStartS: Long? = null,
    val inGoal: Boolean = false,
    /** Metres along the optimised route to the end of the speed section; null once reached or without a task. */
    val essDistM: Double? = null,
    /** Racing boxes. Seconds in hand at the start line at the present speed: positive early, negative late; null when it does not apply. */
    val startMarginS: Long? = null,
    /** Seconds to the edge of the start cylinder at the present speed, once the start is open. */
    val startEdgeS: Long? = null,
    /** Ground speed that reaches the start line as the gate opens, m/s. */
    val startSpeedMs: Double? = null,
    /** True while the start is still to be taken. */
    val beforeStart: Boolean = false,
    /** Height over the end of speed point on arrival, m; null when it cannot be worked out. */
    val essArrivalM: Double? = null,
    /** Part of the speed section flown, 0 to 1; null without a task. */
    val speedDone: Double? = null,
    val taskName: String? = null, val taskDistM: Double? = null, val taskPoints: Int = 0,
    val taskStartMs: Long? = null, val taskDeadlineMs: Long? = null,
    val taskLeftM: Double? = null,
    /** Glide over the ground needed to reach goal height plus the margin; null without height to use or a goal height. */
    val goalNeeded: Double? = null,
    /** Speed along the optimised route since the start, m/s. */
    val taskSpeedMs: Double? = null,
    /** Average climb of the last thermal left, m/s. */
    val lastThermal: Double? = null,
    val airspaceName: String? = null,
    /** Metres to the nearest saved airspace's edge, 0 inside it (sideways only: height is not looked at). */
    val airspaceDistM: Double? = null,
    // The ring and the speed dial.
    /** The track over the ground, degrees; null before the glider has moved. */
    val trackDeg: Double? = null,
    val takeoffBrg: Double? = null,
    /** Bearing to the next turnpoint of a task, else to the goal. */
    val goalBrg: Double? = null,
    val flying: Boolean = false,
    /** Airspeed to fly now, km/h; null while circling or without a wind. */
    val stfKmh: Double? = null,
    val trimKmh: Double = Polar.GENERIC.trimKmh,
    val fullBarKmh: Double = Polar.GENERIC.maxKmh,
    // Step 3: the plain boxes.
    val sunsetMs: Long? = null,
    val tally: com.paraglidingatlas.garud.data.TallyNow = com.paraglidingatlas.garud.data.TallyNow.NONE,
    /** Pack D: the airspace straight above, around and below; null without a fix or saved airspace. */
    val airBands: List<com.paraglidingatlas.garud.data.AirBand>? = null,
    /** Pressure altitude on the standard setting, m; null without a pressure setting to work it out from. */
    val stdAltM: Double? = null,
    /** Cross-country distance so far over the time flown, m/s. */
    val xcSpeedMs: Double? = null,
    /** Height left over the next turnpoint on arrival, m; null without a task, a height for the point or progress. */
    val tpArrivalM: Double? = null,
    /** When the next turnpoint's edge is reached at the speed expected on the way, epoch ms. */
    val tpArrivalMs: Long? = null,
    /** Glide over the ground needed to reach the next turnpoint's edge at its own height. */
    val tpNeeded: Double? = null,
    val side: com.paraglidingatlas.garud.data.SideView? = null,
    /** Step 15: what a carried FLARM or FANET device reports; [TrafficNow.linked] false when none is heard. */
    val traffic: com.paraglidingatlas.garud.data.TrafficNow = com.paraglidingatlas.garud.data.TrafficNow(),
    /** Height lost per metre forward over the last 30 s (1 / glide ratio); null when climbing or unknown. */
    val slope: Double? = null
) {
    companion object {
        /** Sample numbers for the preview in the flight pages setup. */
        val SAMPLE = BoxInputs(
            hasFix = true, altM = 2350.0, aglM = 640.0, climb = 2.1f, avg30 = 1.6f, speedMs = 9.7f, airspeedMs = 10.3,
            glide = 8.4f, wind = Wind(-2.4, -3.1, 0), hr = 112, elapsedS = 5520, clockMs = 1_766_500_200_000,
            takeoffDistM = 12_400.0, takeoffHeightM = 420.0, goalName = tr("Goal"), goalDistM = 18_700.0, goalArrivalM = 230.0,
            xcKm = 31.2, xcType = "free", nextTpName = "TP2", nextTpDistM = 4_300.0,
            battery = BatteryNow(64, false, 4.2), altimeter = tr("Auto"),
            backName = "take-off", backDistM = 2_400.0, backReach = Glide.Reach.EASY,
            hasTask = true, gateInMs = 0, sinceStartS = 2_715, essDistM = 14_200.0, taskLeftM = 18_700.0, goalNeeded = 9.6,
            startMarginS = 20, startSpeedMs = 9.4, beforeStart = true, essArrivalM = 180.0, speedDone = 0.42,
            taskName = tr("Sample task"), taskDistM = 62_300.0, taskPoints = 4, taskStartMs = 1_766_500_200_000 - 2_715_000,
            taskDeadlineMs = 1_766_500_200_000 + 14_400_000,
            taskSpeedMs = 8.6, lastThermal = 2.3, airspaceName = tr("Sample airspace"), airspaceDistM = 3_400.0,
            airBands = listOf(com.paraglidingatlas.garud.data.AirBand(tr("Sample airspace"), "TMA", 2_900.0, 4_000.0, com.paraglidingatlas.garud.data.AirspaceVertical.BELOW)),
            trackDeg = 20.0, takeoffBrg = 200.0, goalBrg = 60.0, flying = true, stfKmh = 42.0,
            sunsetMs = 1_766_500_200_000 + 7_800_000,
            traffic = com.paraglidingatlas.garud.data.TrafficNow(linked = true, items = listOf(com.paraglidingatlas.garud.data.TrafficItem("DD8F12",
                com.paraglidingatlas.garud.data.FlarmTarget(0, 610.0, 560.0, 120.0, 2, "DD8F12", 180, 9.0, 1.4, com.paraglidingatlas.garud.data.AircraftKind.PARAGLIDER),
                null, null, null, 0))),
            tally = com.paraglidingatlas.garud.data.TallyNow(
                maxAltM = 2_610.0, inThermal = true, gainM = 340.0, lastGainM = 520.0,
                winds = listOf(
                    com.paraglidingatlas.garud.data.WindBand(2400, 5.6, 250.0), com.paraglidingatlas.garud.data.WindBand(2200, 4.7, 240.0),
                    com.paraglidingatlas.garud.data.WindBand(2000, 3.9, 230.0), com.paraglidingatlas.garud.data.WindBand(1800, 2.8, 215.0)),
                heights = List(120) { k -> (1900 + 450 * kotlin.math.sin(k / 19.0) + k * 2.2).toFloat() }),
            stdAltM = 2_410.0, xcSpeedMs = 5.7, tpArrivalM = 310.0, tpArrivalMs = 1_766_500_200_000 + 540_000, tpNeeded = 6.8,
            side = com.paraglidingatlas.garud.data.SideView(5_000.0,
                List(26) { k -> 1_450.0 + 260 * kotlin.math.sin(k / 4.0) + (if (k > 17) (k - 17) * 25.0 else 0.0) },
                listOf(com.paraglidingatlas.garud.data.SideView.Slab(0.55f, 1f, 2_900.0, 4_000.0, "TMA"))),
            slope = 1 / 8.4
        )
    }
}

enum class BoxTone { NORMAL, LIFT, SINK, WARN, MUTED, /** Pack D: red, for a wind over trim speed. */ ALARM }

/** What a box shows: the big value, its unit, and a short line under it. */
data class BoxText(val value: String, val unit: String, val note: String? = null, val tone: BoxTone = BoxTone.NORMAL)

private const val NONE = "—"

/** The text of box [v] from [i] in units [u]. Plain Kotlin so it can be tested. */
fun boxText(v: BoxValue, i: BoxInputs, u: Units): BoxText {
    fun signed(m: Double) = (if (m >= 0) "+" else "−") + u.alt(abs(m))
    return when (v) {
        BoxValue.ALTITUDE -> BoxText(if (i.hasFix) u.alt(i.altM) else NONE, u.alt)
        BoxValue.AGL -> BoxText(i.aglM?.let { u.alt(it) } ?: NONE, u.alt, "beta", if ((i.aglM ?: 1e9) < 150) BoxTone.WARN else BoxTone.NORMAL)
        BoxValue.CLIMB -> BoxText(u.climb(i.climb), u.climb, null, toneOf(i.climb))
        BoxValue.AVG30 -> BoxText(i.avg30?.let { u.climb(it) } ?: NONE, u.climb, null, i.avg30?.let { toneOf(it) } ?: BoxTone.NORMAL)
        BoxValue.GROUND_SPEED -> BoxText(if (i.hasFix) u.speed(i.speedMs.toDouble()) else NONE, u.speed)
        BoxValue.AIRSPEED -> BoxText(i.airspeedMs?.takeIf { i.hasFix }?.let { u.speed(it) } ?: NONE, u.speed, tr("estimate"))
        BoxValue.GLIDE -> BoxText(i.glide?.let { String.format(Locale.US, "%.1f", it) } ?: NONE, ": 1")
        // Pack D: the wind says when it is strong (8 m/s) and when it is over the wing's trim speed.
        BoxValue.WIND -> i.wind?.let {
            val level = com.paraglidingatlas.garud.data.WindTrust.level(it.speed, i.trimKmh)
            BoxText(u.speed(it.speed), u.speed, listOfNotNull("from ${compass(it.fromDeg)}", com.paraglidingatlas.garud.data.WindTrust.word(level)).joinToString(" · "),
                when (level) { com.paraglidingatlas.garud.data.WindLevel.FINE -> BoxTone.NORMAL; com.paraglidingatlas.garud.data.WindLevel.STRONG -> BoxTone.SINK; else -> BoxTone.ALARM })
        }
            ?: BoxText(NONE, u.speed, tr("circle once"), BoxTone.MUTED)
        BoxValue.PULSE -> BoxText(i.hr?.toString() ?: NONE, "bpm", if (i.hr == null) tr("no strap") else null, if (i.hr == null) BoxTone.MUTED else BoxTone.NORMAL)
        BoxValue.FLIGHT_TIME -> BoxText(formatDuration(i.elapsedS), "")
        BoxValue.CLOCK -> BoxText(SimpleDateFormat("HH:mm", com.paraglidingatlas.garud.data.Lang.locale).format(Date(i.clockMs)), "")
        BoxValue.TAKEOFF_DIST -> BoxText(i.takeoffDistM?.let { u.dist(it) } ?: NONE, u.dist)
        BoxValue.TAKEOFF_HEIGHT -> BoxText(i.takeoffHeightM?.let { signed(it) } ?: NONE, u.alt,
            i.takeoffHeightM?.let { if (it >= 0) tr("above") else tr("below") })
        BoxValue.GOAL_DIST -> BoxText(i.goalDistM?.let { u.dist(it) } ?: NONE, u.dist, i.goalName ?: tr("no goal set"),
            if (i.goalName == null) BoxTone.MUTED else BoxTone.NORMAL)
        BoxValue.GOAL_ARRIVAL -> BoxText(i.goalArrivalM?.let { signed(it) } ?: NONE, u.alt,
            when { i.goalName == null -> tr("no goal set"); i.goalArrivalM == null -> tr("no progress"); i.goalArrivalM >= 0 -> tr("above goal"); else -> tr("short") },
            when { i.goalArrivalM == null -> BoxTone.MUTED; i.goalArrivalM < 0 -> BoxTone.WARN; else -> BoxTone.NORMAL })
        BoxValue.XC_SCORE -> BoxText(i.xcKm?.let { u.dist(it * 1000) } ?: NONE, u.dist, i.xcType)
        BoxValue.NEXT_TP -> BoxText(i.nextTpDistM?.let { u.dist(it) } ?: NONE, u.dist, i.nextTpName ?: tr("no task"),
            if (i.nextTpName == null) BoxTone.MUTED else BoxTone.NORMAL)
        BoxValue.BATTERY -> i.battery?.let { b ->
            BoxText("${b.percent}", "%", when {
                b.charging -> tr("charging")
                b.hoursLeft != null -> tr("about {0} left", hoursLeft(b.hoursLeft))
                else -> null
            }, if (b.percent <= 20 && !b.charging) BoxTone.WARN else BoxTone.NORMAL)
        } ?: BoxText(NONE, "%")
        BoxValue.ALTIMETER -> BoxText(i.altimeter ?: NONE, "")
        BoxValue.START_IN -> when {
            !i.hasTask -> BoxText(NONE, "", tr("no task"), BoxTone.MUTED)
            i.inGoal -> BoxText(tr("Goal"), "", tr("task flown"), BoxTone.LIFT)
            i.sinceStartS != null -> BoxText(countdown(i.sinceStartS * 1000), "", tr("since start"))
            i.gateInMs == null -> BoxText(tr("Open"), "", tr("no start gate"), BoxTone.LIFT)
            i.gateInMs > 0 -> BoxText(countdown(i.gateInMs), "", tr("start opens in"))
            else -> BoxText(tr("Open"), "", tr("start is open"), BoxTone.LIFT)
        }
        BoxValue.ESS_DIST -> BoxText(i.essDistM?.let { u.dist(it) } ?: NONE, u.dist,
            when { !i.hasTask -> tr("no task"); i.essDistM == null -> tr("speed section done"); else -> tr("to end of speed") },
            if (i.essDistM == null) BoxTone.MUTED else BoxTone.NORMAL)
        BoxValue.TASK_LEFT -> BoxText(i.taskLeftM?.let { u.dist(it) } ?: NONE, u.dist, if (i.hasTask) tr("to goal") else tr("no task"),
            if (i.taskLeftM == null) BoxTone.MUTED else BoxTone.NORMAL)
        BoxValue.GOAL_GLIDE -> BoxText(i.goalNeeded?.let { String.format(Locale.US, "%.1f", it) } ?: NONE, ": 1",
            when { !i.hasTask -> tr("no task"); i.goalNeeded == null -> tr("no height to use"); i.goalNeeded > Glide.BEST -> tr("out of glide"); else -> tr("needed to goal") },
            when { i.goalNeeded == null -> BoxTone.MUTED; i.goalNeeded > Glide.BEST -> BoxTone.WARN; else -> BoxTone.NORMAL })
        BoxValue.TASK_SPEED -> BoxText(i.taskSpeedMs?.let { u.speed(it) } ?: NONE, u.speed,
            when { !i.hasTask -> tr("no task"); i.taskSpeedMs == null -> tr("after the start"); else -> tr("since start") },
            if (i.taskSpeedMs == null) BoxTone.MUTED else BoxTone.NORMAL)
        BoxValue.LAST_THERMAL -> BoxText(i.lastThermal?.let { u.climb(it.toFloat()) } ?: NONE, u.climb,
            if (i.lastThermal == null) tr("none yet") else tr("average"), if (i.lastThermal == null) BoxTone.MUTED else BoxTone.NORMAL)
        BoxValue.AIRSPACE -> when {
            i.airspaceDistM == null -> BoxText(NONE, u.dist, tr("none saved near"), BoxTone.MUTED)
            i.airspaceDistM <= 0.0 -> BoxText(tr("Inside"), "", listOfNotNull(i.airspaceName, tr("check height")).joinToString(" · "), BoxTone.WARN)
            else -> BoxText(u.dist(i.airspaceDistM), u.dist, i.airspaceName, if (i.airspaceDistM < 1_000) BoxTone.WARN else BoxTone.NORMAL)
        }
        // Step 3: the plain boxes.
        BoxValue.SUNSET -> i.sunsetMs?.let { at ->
            val left = at - i.clockMs
            BoxText(SimpleDateFormat("HH:mm", com.paraglidingatlas.garud.data.Lang.locale).format(Date(at)), "",
                if (left > 0) tr("in {0}", hoursLeft(left / 3_600_000.0)) else tr("the sun is down"),
                if (left < 30 * 60_000L) BoxTone.WARN else BoxTone.NORMAL)
        } ?: BoxText(NONE, "", null, BoxTone.MUTED)
        BoxValue.MAX_ALT -> BoxText(i.tally.maxAltM?.let { u.alt(it) } ?: NONE, u.alt, tr("this flight"))
        BoxValue.THERMAL_GAIN -> {
            val t = i.tally
            when {
                t.gainM != null -> BoxText(signed(t.gainM), u.alt, tr("this thermal"), if (t.gainM >= 0) BoxTone.LIFT else BoxTone.NORMAL)
                t.lastGainM != null -> BoxText(signed(t.lastGainM), u.alt, tr("last thermal"), BoxTone.MUTED)
                else -> BoxText(NONE, u.alt, tr("none yet"), BoxTone.MUTED)
            }
        }
        BoxValue.FLIGHT_LEVEL -> BoxText(i.stdAltM?.takeIf { i.hasFix }?.let { "FL" + String.format(Locale.US, "%03d", (it / 30.48).roundToInt().coerceAtLeast(0)) } ?: NONE, "",
            if (i.stdAltM == null) tr("needs a pressure setting") else null, if (i.stdAltM == null) BoxTone.MUTED else BoxTone.NORMAL)
        BoxValue.TRACK -> BoxText(i.trackDeg?.let { String.format(Locale.US, "%03d°", ((it.roundToInt() % 360) + 360) % 360) } ?: NONE, "",
            i.trackDeg?.let { compass(it) })
        BoxValue.XC_SPEED -> BoxText(i.xcSpeedMs?.let { u.speed(it) } ?: NONE, u.speed, tr("since take-off"))
        BoxValue.TP_ARRIVAL -> BoxText(i.tpArrivalM?.let { signed(it) } ?: NONE, u.alt,
            when {
                i.nextTpName == null -> tr("no task")
                i.tpArrivalM == null -> i.nextTpName
                else -> listOfNotNull(i.nextTpName, i.tpArrivalMs?.let { SimpleDateFormat("HH:mm", com.paraglidingatlas.garud.data.Lang.locale).format(Date(it)) }).joinToString(" · ")
            },
            when { i.tpArrivalM == null -> BoxTone.MUTED; i.tpArrivalM < 0 -> BoxTone.WARN; else -> BoxTone.NORMAL })
        BoxValue.TP_GLIDE -> BoxText(i.tpNeeded?.let { String.format(Locale.US, "%.1f", it) } ?: NONE, ": 1",
            when { i.nextTpName == null -> tr("no task"); i.tpNeeded == null -> tr("no height to use"); i.tpNeeded > Glide.BEST -> tr("out of glide"); else -> i.nextTpName },
            when { i.tpNeeded == null -> BoxTone.MUTED; i.tpNeeded > Glide.BEST -> BoxTone.WARN; else -> BoxTone.NORMAL })
        // Racing boxes.
        BoxValue.START_ARRIVAL -> when {
            !i.hasTask -> BoxText(NONE, "", tr("no task"), BoxTone.MUTED)
            !i.beforeStart -> BoxText(NONE, "", tr("start taken"), BoxTone.MUTED)
            i.startMarginS != null -> BoxText((if (i.startMarginS >= 0) "+" else "−") + countdown(abs(i.startMarginS) * 1000), "",
                if (i.startMarginS >= 0) tr("early at the start") else tr("late at the start"),
                if (i.startMarginS >= 0) BoxTone.LIFT else BoxTone.WARN)
            i.startEdgeS != null -> BoxText(countdown(i.startEdgeS * 1000), "", tr("to the start line"), BoxTone.LIFT)
            else -> BoxText(NONE, "", tr("needs speed"), BoxTone.MUTED)
        }
        BoxValue.START_SPEED -> when {
            !i.hasTask -> BoxText(NONE, u.speed, tr("no task"), BoxTone.MUTED)
            !i.beforeStart -> BoxText(NONE, u.speed, tr("start taken"), BoxTone.MUTED)
            i.startSpeedMs != null -> BoxText(u.speed(i.startSpeedMs), u.speed, tr("to start on time"),
                if (i.startSpeedMs > 18.0) BoxTone.WARN else BoxTone.NORMAL)
            else -> BoxText(tr("Open"), "", tr("start is open"), BoxTone.LIFT)
        }
        BoxValue.ESS_ARRIVAL -> BoxText(i.essArrivalM?.let { signed(it) } ?: NONE, u.alt,
            when { !i.hasTask -> tr("no task"); i.essDistM == null -> tr("speed section done"); i.essArrivalM == null -> tr("no estimate")
                i.essArrivalM >= 0 -> tr("over end of speed"); else -> tr("short of end of speed") },
            when { i.essArrivalM == null -> BoxTone.MUTED; i.essArrivalM < 0 -> BoxTone.WARN; else -> BoxTone.NORMAL })
        BoxValue.SPEED_DONE -> BoxText(i.speedDone?.let { (it * 100).roundToInt().toString() } ?: NONE, "%",
            when { !i.hasTask -> tr("no task"); i.beforeStart && (i.speedDone ?: 0.0) <= 0.0 -> tr("after the start"); else -> tr("of the speed section") },
            if (i.speedDone == null || (i.beforeStart && i.speedDone <= 0.0)) BoxTone.MUTED else BoxTone.NORMAL)
        BoxValue.AIR_STRIP -> {
            val bands = i.airBands
            val ac = com.paraglidingatlas.garud.data.AirColumn
            when {
                bands == null -> BoxText(NONE, u.alt, tr("none saved near"), BoxTone.MUTED)
                ac.inside(bands) != null -> BoxText(tr("Inside"), "", ac.note(bands, i.altM) { u.alt(it) + " " + u.alt }, BoxTone.WARN)
                else -> {
                    val up = ac.above(bands)
                    BoxText(up?.let { u.alt(it.floorM - i.altM) } ?: tr("Clear"), if (up == null) "" else u.alt, ac.note(bands, i.altM) { u.alt(it) + " " + u.alt },
                        if (up != null && up.floorM - i.altM < 150) BoxTone.WARN else BoxTone.NORMAL)
                }
            }
        }
        BoxValue.TRAFFIC -> {
            val near = i.traffic.nearest
            val t = near?.target
            when {
                !i.traffic.linked -> BoxText(NONE, u.dist, tr("no FLARM or FANET device"), BoxTone.MUTED)
                t == null -> BoxText(NONE, u.dist, tr("nobody heard"), BoxTone.MUTED)
                else -> {
                    val brg = t.bearingDeg
                    val where = when {
                        brg == null -> tr("direction unknown")
                        i.trackDeg != null -> tr("{0} o'clock", com.paraglidingatlas.garud.data.Traffic.clock(brg - i.trackDeg))
                        else -> String.format(Locale.US, "%03d°", brg.roundToInt() % 360)
                    }
                    BoxText(u.dist(t.distM), u.dist, listOf(t.kind.label, where, signed(t.aboveM)).joinToString(" · "),
                        if (t.alarm > 0) BoxTone.WARN else BoxTone.NORMAL)
                }
            }
        }
        BoxValue.TASK_SUMMARY -> if (i.taskName == null) BoxText(NONE, u.dist, tr("no task"), BoxTone.MUTED) else {
            val hm = SimpleDateFormat("HH:mm", com.paraglidingatlas.garud.data.Lang.locale)
            BoxText(i.taskDistM?.let { u.dist(it) } ?: NONE, u.dist, listOfNotNull(i.taskName,
                trn(i.taskPoints, "{0} point", "{0} points", i.taskPoints),
                i.taskStartMs?.let { tr("start {0}", hm.format(Date(it))) },
                i.taskDeadlineMs?.let { tr("until {0}", hm.format(Date(it))) }).joinToString(" · "))
        }
        // The small drawings: this is what a screen reader hears.
        BoxValue.WIND_HEIGHT -> i.tally.winds.firstOrNull()?.let {
            BoxText(u.speed(it.speed), u.speed, tr("from {0} at {1} {2}", compass(it.fromDeg), u.alt(it.floorM.toDouble()), u.alt))
        } ?: BoxText(NONE, u.speed, tr("circle once"), BoxTone.MUTED)
        BoxValue.ALT_GRAPH -> BoxText(if (i.hasFix) u.alt(i.altM) else NONE, u.alt, i.tally.maxAltM?.let { tr("highest {0}", u.alt(it)) })
        BoxValue.SIDE_VIEW -> {
            val clear = SideMaths.clearanceM(i)
            BoxText(clear?.let { u.alt(it) } ?: NONE, u.alt,
                when { i.side == null || clear == null -> tr("no terrain saved here"); else -> tr("lowest over the ground ahead") },
                when { clear == null -> BoxTone.MUTED; clear < 100 -> BoxTone.WARN; else -> BoxTone.NORMAL })
        }
        // The two drawn instruments: this is what a screen reader hears.
        BoxValue.RING -> BoxText(u.climb(i.climb), u.climb, i.wind?.let { tr("wind {0} {1} from {2}", u.speed(it.speed), u.speed, compass(it.fromDeg)) }, toneOf(i.climb))
        BoxValue.SPEED_DIAL -> BoxText(u.speed(i.speedMs.toDouble()), u.speed, i.airspeedMs?.let { tr("airspeed about {0}", u.speed(it)) })
        BoxValue.WAY_BACK -> {
            val to = i.backName ?: "take-off"
            val verdict = when (i.backReach) {
                Glide.Reach.EASY -> tr("within glide")
                Glide.Reach.TIGHT -> tr("tight")
                Glide.Reach.NO -> tr("out of glide")
                else -> null
            }
            BoxText(i.backDistM?.let { u.dist(it) } ?: NONE, u.dist,
                if (i.backDistM == null) "to $to" else listOfNotNull("to $to", verdict).joinToString(" · "),
                when (i.backReach) { Glide.Reach.TIGHT, Glide.Reach.NO -> BoxTone.WARN; else -> BoxTone.NORMAL })
        }
    }
}

private fun toneOf(climb: Float): BoxTone = when (airOf(climb)) { Air.LIFT -> BoxTone.LIFT; Air.SINK -> BoxTone.SINK; Air.NEUTRAL -> BoxTone.NORMAL }

/** Step 3, the side view: the glide line over the ground ahead. Plain Kotlin so it can be tested. */
object SideMaths {
    /** Height of the glide line [part] (0 to 1) of the way along the view, m above sea level: flat when not sinking. */
    fun lineAt(i: BoxInputs, part: Double): Double = i.altM - (i.slope ?: 0.0) * (i.side?.lengthM ?: 0.0) * part

    /** The least height of the glide line over the ground ahead; negative where the line meets the ground. Null without terrain. */
    fun clearanceM(i: BoxInputs): Double? {
        val g = i.side?.ground ?: return null
        if (!i.hasFix || g.size < 2) return null
        return g.mapIndexedNotNull { k, h -> h?.let { lineAt(i, k.toDouble() / (g.size - 1)) - it } }.minOrNull()
    }
}

/** "4 h 10" or "50 min". */
fun hoursLeft(h: Double): String {
    val m = (h * 60).roundToInt()
    return if (m >= 60) "${m / 60} h ${String.format(Locale.US, "%02d", m % 60)}" else tr("{0} min", m)
}

/** The box inputs from the live flight. */
@Composable
internal fun rememberBoxInputs(live: LiveState, t: Trends, nav: Nav, task: TaskLive?, elapsedS: Long, trimSink: Double, stf: StfSetup = StfSetup()): BoxInputs {
    val battery by BatteryWatch.state.collectAsStateWithLifecycle()
    val xc by XcWatch.live.collectAsStateWithLifecycle()
    val agl = LocalSafety.current.aglM
    val altimeter = LocalAltimeterLabel.current
    val l = legs(live, t, nav.goal, trimSink)
    val status = task?.status
    val next = status?.next
    // Build 2: the competition boxes.
    val taskOf = status?.task
    val essDist = if (status != null && next != null && status.essMs == null && next <= taskOf!!.essIndex)
        routeTo(status.route, taskOf.essIndex - next + 1, taskOf.earth) else null
    val sinceStart = status?.startMs?.let { ((live.fixMs.takeIf { t -> t > 0 } ?: System.currentTimeMillis()) - it) / 1000 }
    val endMs = status?.essMs
    val taskSpeed = if (status?.startMs != null && task?.startLeftM != null) {
        val secs = ((endMs ?: live.fixMs) - status.startMs!!) / 1000.0
        if (secs >= 20) ((task.startLeftM - status.leftM) / secs).coerceAtLeast(0.0) else null
    } else null
    // Racing boxes. The start: time to the line at the 30 s ground speed against the time to the gate.
    val beforeStart = status != null && taskOf!!.sssIndex != null && status.startMs == null && next == taskOf.sssIndex
    val speedNow = t.speed30.takeIf { it.size >= 5 }?.average()?.takeIf { it > 1.5 }
    val edgeS = if (beforeStart && speedNow != null) status!!.toEdgeM?.let { (it / speedNow).toLong() } else null
    val gateS = if (beforeStart) status!!.gateInMs?.takeIf { it > 0 }?.let { it / 1000 } else null
    val startSpeed = if (gateS != null && gateS >= 5) status!!.toEdgeM?.let { it / gateS } else null
    // The speed section: its length over the shortest route, fixed for the task.
    val speedLen = remember(taskOf) { taskOf?.let { com.paraglidingatlas.garud.data.RaceMaths.speedSectionM(it) } }
    val speedDone = when {
        status == null || speedLen == null || speedLen <= 0 -> null
        status.essMs != null -> 1.0
        status.startMs == null || essDist == null -> 0.0
        else -> (1 - essDist / speedLen).coerceIn(0.0, 1.0)
    }
    val essPlace = taskOf?.points?.getOrNull(taskOf.essIndex)?.place
    val essArrival = if (status != null && next != null && essDist != null && essPlace != null && essPlace.alt.isFinite() && live.hasFix)
        com.paraglidingatlas.garud.data.FinalGlide.compute(live.lat, live.lon, live.altM, status.route.drop(1).take(taskOf!!.essIndex - next + 1),
            essPlace.alt, 0.0, stf.polar, StfMaths.mcFor(stf.mcSetting, stf.lastThermalClimb), live.wind).arrivalM
    else null
    val taskDist = remember(taskOf) { taskOf?.takeIf { it.points.size >= 2 }?.let { com.paraglidingatlas.garud.data.TaskGeo.optimised(it).distM } }
    val allSpaces by com.paraglidingatlas.garud.record.SafetyFeed.airspaces.collectAsStateWithLifecycle()
    // Step 5: airspaces switched off for today are left out of the side view.
    val airOffPref = com.paraglidingatlas.garud.data.Settings.state.collectAsStateWithLifecycle().value.airspaceOff
    val spaces = remember(allSpaces, airOffPref) {
        val off = com.paraglidingatlas.garud.data.AirspaceOff.ids(airOffPref, com.paraglidingatlas.garud.data.AirspaceOff.day(System.currentTimeMillis()))
        if (off.isEmpty()) allSpaces else allSpaces.filter { it.id !in off }
    }
    // Worked out again every 100 m or so, not every frame.
    val nearest = remember(spaces, (live.lat * 1000).roundToInt(), (live.lon * 1000).roundToInt(), live.hasFix) {
        if (!live.hasFix) null else nearestAirspace(live.lat, live.lon, spaces)
    }
    // Pack D: the airspace straight above and below, every 100 m or so and every 20 m of height.
    val airBands = remember(spaces, (live.lat * 1000).roundToInt(), (live.lon * 1000).roundToInt(), live.hasFix, (live.altM / 20).roundToInt()) {
        if (!live.hasFix || spaces.isEmpty()) null
        else com.paraglidingatlas.garud.data.AirColumn.at(live.lat, live.lon, live.altM, agl?.let { live.altM - it }, spaces, com.paraglidingatlas.garud.data.AirspaceOptions())
    }
    // Step 3: the plain boxes.
    val sunset = remember((live.lat * 10).roundToInt(), (live.lon * 10).roundToInt(), live.hasFix, System.currentTimeMillis() / 3_600_000) {
        if (live.hasFix) com.paraglidingatlas.garud.data.BatteryPlan.sunsetMs(live.lat, live.lon, System.currentTimeMillis()) else null
    }
    val tp = next?.let { status.task.points.getOrNull(it)?.place }
    val edge = status?.toEdgeM
    val tpLeg = if (tp != null && live.hasFix) {
        val (sink, _) = Glide.planningSink(t.climb30, trimSink)
        Glide.leg(live.lat, live.lon, live.altM, tp.lat, tp.lon, tp.alt, Glide.airspeed(t.speed30, t.track30, live.wind), sink, live.wind)
    } else null
    // To the cylinder's edge, not its centre: the leg's glide over the distance still to fly.
    val tpHeight = tpLeg?.heightM?.takeIf { it.isFinite() }
    val tpArrival = if (tpLeg?.glide != null && tpHeight != null && edge != null) tpHeight - edge / tpLeg.glide!! else null
    val tpAt = if (tpLeg != null && edge != null && tpLeg.groundSpeed > 1.0) System.currentTimeMillis() + (edge / tpLeg.groundSpeed * 1000).toLong() else null
    val track = RingMaths.lastTrack(t.track)
    val qnh = live.qnhHpa
    val side by androidx.compose.runtime.produceState<com.paraglidingatlas.garud.data.SideView?>(null,
        (live.lat * 2000).roundToInt(), (live.lon * 2000).roundToInt(), track?.let { (it / 10).roundToInt() }, spaces.size, live.hasFix) {
        value = if (!live.hasFix || track == null) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            try {
                com.paraglidingatlas.garud.data.SideView.along(live.lat, live.lon, track, spaces, qnh) { la, lo -> com.paraglidingatlas.garud.data.TerrainStore.heightAt(la, lo) }
                    .takeIf { v -> v.ground.any { it != null } }
            } catch (_: Exception) { null }
        }
    }
    val speed30 = t.speed30.takeIf { it.size >= 5 }?.average()
    val sink30 = t.avg30?.toDouble()
    val trafficNow by com.paraglidingatlas.garud.record.TrafficFeed.now.collectAsStateWithLifecycle()
    val trafficOn = com.paraglidingatlas.garud.data.Settings.state.collectAsStateWithLifecycle().value.traffic
    return BoxInputs(
        traffic = if (trafficOn) trafficNow else com.paraglidingatlas.garud.data.TrafficNow(),
        sunsetMs = sunset, tally = live.tally,
        stdAltM = qnh?.let { com.paraglidingatlas.garud.data.Altimeter.stdAlt(com.paraglidingatlas.garud.data.Altimeter.pressure(live.altM, it)) },
        xcSpeedMs = xc?.best?.km?.takeIf { elapsedS >= 300 }?.let { it * 1000 / elapsedS },
        tpArrivalM = tpArrival, tpArrivalMs = tpAt,
        tpNeeded = if (tpHeight != null && edge != null && tpHeight > 0) edge / tpHeight else null,
        side = side, slope = if (speed30 != null && sink30 != null && sink30 < -0.1 && speed30 > 2.0) -sink30 / speed30 else null,
        hasFix = live.hasFix, altM = live.altM, aglM = agl, climb = live.vario,
        avg30 = t.avg30,
        speedMs = live.speedMs,
        airspeedMs = Glide.airspeed(t.speed30, t.track30, live.wind),
        glide = Glide.ratio(t.speed30, t.climb30),
        wind = live.wind, hr = live.hr, elapsedS = elapsedS, clockMs = System.currentTimeMillis(),
        takeoffDistM = l.home?.distM, takeoffHeightM = l.home?.heightM,
        goalName = nav.goal?.name, goalDistM = l.goal?.distM, goalArrivalM = l.goal?.arrivalM,
        xcKm = xc?.best?.km, xcType = xc?.best?.type?.short,
        nextTpName = next?.let { status.task.points.getOrNull(it)?.place?.name }, nextTpDistM = next?.let { status.toEdgeM },
        battery = battery, altimeter = altimeter,
        backName = if (l.goal != null) nav.goal?.name else "take-off",
        backDistM = (l.goal ?: l.home)?.distM, backReach = (l.goal ?: l.home)?.reach,
        hasTask = status != null, gateInMs = status?.gateInMs, sinceStartS = sinceStart, inGoal = status?.madeGoal == true,
        startMarginS = if (edgeS != null && gateS != null) gateS - edgeS else null,
        startEdgeS = if (gateS == null) edgeS else null, startSpeedMs = startSpeed, beforeStart = beforeStart,
        essArrivalM = essArrival, speedDone = speedDone,
        taskName = taskOf?.name, taskDistM = taskDist, taskPoints = taskOf?.navCount ?: 0,
        taskStartMs = task?.gatesMs?.firstOrNull(), taskDeadlineMs = task?.deadlineMs,
        essDistM = essDist, taskLeftM = status?.leftM?.takeIf { next != null }, goalNeeded = task?.glide?.needed,
        taskSpeedMs = taskSpeed, lastThermal = live.lastThermalClimb,
        airspaceName = nearest?.first, airspaceDistM = nearest?.second,
        airBands = airBands,
        trackDeg = track,
        takeoffBrg = if (live.hasFix && live.takeoffLat != null && live.takeoffLon != null)
            WindEstimator.bearing(live.lat, live.lon, live.takeoffLat, live.takeoffLon) else null,
        goalBrg = if (!live.hasFix) null else (next?.let { status.task.points.getOrNull(it)?.place } ?: nav.goal)
            ?.let { WindEstimator.bearing(live.lat, live.lon, it.lat, it.lon) },
        flying = live.hasFix && live.phase != FlightPhase.ON_GROUND,
        stfKmh = if (live.hasFix && live.phase == FlightPhase.GLIDING)
            StfMaths.now(stf.polar, StfMaths.mcFor(stf.mcSetting, stf.lastThermalClimb), live.wind, t.speed, t.track, t.climb)?.targetKmh else null,
        trimKmh = stf.polar.trimKmh, fullBarKmh = stf.polar.maxKmh
    )
}

/** Metres along [route] (which starts at the glider) over its first [legs] legs. Plain Kotlin so it can be tested. */
fun routeTo(route: List<DoubleArray>, legs: Int, earth: com.paraglidingatlas.garud.data.Earth = com.paraglidingatlas.garud.data.Earth.WGS84): Double? {
    if (legs < 1 || route.size < legs + 1) return null
    var d = 0.0
    for (k in 1..legs) d += com.paraglidingatlas.garud.data.TaskGeo.dist(route[k - 1], route[k], earth)
    return d
}

/** The nearest airspace's name and the metres to its edge (0 inside), sideways only; null when none is within 100 km. */
fun nearestAirspace(lat: Double, lon: Double, all: List<com.paraglidingatlas.garud.data.Airspace>): Pair<String, Double>? {
    val geo = com.paraglidingatlas.garud.data.AirspaceGeo
    var best: Pair<String, Double>? = null
    for (a in all) {
        if (a.polygon.size < 3 || geo.boxDistanceM(lat, lon, a) > (best?.second ?: 100_000.0)) continue
        val d = if (geo.inside(lat, lon, a.polygon)) 0.0 else geo.distanceToEdgeM(lat, lon, a.polygon)
        if (best == null || d < best.second) best = a.name to d
    }
    return best
}

// ---------- Vario page ----------

private val VarioLift = Color(0xFF3DDC97)
private val VarioSink = Color(0xFFFF9F6B)

/** One huge climb number, the 30 s average and altitude; white on black whatever the look, for bright sun. */
@Composable
internal fun VarioPage(live: LiveState, t: Trends, glove: Boolean) {
    val u = LocalUnits.current
    val avg30 = t.avg30
    val air = airOf(live.vario)
    val bar = when (air) { Air.LIFT -> SafeColours.pick(VarioLift, Color(0xFF5BB3F5)); Air.SINK -> VarioSink; Air.NEUTRAL -> Color.White.copy(alpha = 0.25f) }
    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)).background(Color.Black).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(bar))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (live.vario >= 0f) tr("Climb") else tr("Sink"), color = Color.White, fontSize = if (glove) 22.sp else 18.sp,
                fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
            Text(u.climb, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val text = u.climb(live.vario)
            val size = fitText(text, maxWidth, maxHeight, max = 220f)
            Text(text, color = Color.White, fontSize = size.sp, lineHeight = size.sp, fontWeight = FontWeight.ExtraBold,
                fontFamily = InterTight, letterSpacing = (-3).sp, maxLines = 1, textAlign = TextAlign.Center)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            VarioFigure(tr("30 s average"), avg30?.let { u.climb(it) } ?: NONE, u.climb, glove, Modifier.weight(1f))
            VarioFigure(tr("Altitude"), if (live.hasFix) u.alt(live.altM) else NONE, u.alt, glove, Modifier.weight(1f))
        }
    }
}

@Composable
private fun VarioFigure(label: String, value: String, unit: String, glove: Boolean, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = Color.White, fontSize = if (glove) 18.sp else 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = Color.White, fontSize = if (glove) 52.sp else 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.ExtraBold,
                fontFamily = InterTight, maxLines = 1)
            Text(" $unit", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                maxLines = 1, modifier = Modifier.padding(bottom = 6.dp))
        }
    }
}

/** The largest font size (sp, about dp) at which [text] fits a [w] by [h] box, at most [max]. */
private fun fitText(text: String, w: Dp, h: Dp, max: Float): Float {
    val chars = text.length.coerceAtLeast(1)
    // Inter Tight ExtraBold digits are about 0.58 em wide with the tight letter spacing.
    return minOf(max, h.value * 0.85f, w.value / (chars * 0.6f)).coerceAtLeast(20f)
}

// ---------- Custom pages ----------

/**
 * A custom page: its boxes in rows ([PageGrid]), sized to the room. Glove mode makes the text bigger. Build 3: boxes
 * of a third to a whole row and three heights; with the phone sideways the rows stand in two columns side by side.
 */
@Composable
internal fun CustomPage(boxes: List<PageBox>, inputs: BoxInputs, glove: Boolean, onBox: ((Int) -> Unit)? = null, selected: Int = -1) {
    val c = LocalBento.current
    if (boxes.isEmpty()) {
        BTile(Modifier.fillMaxSize()) {
            Body(tr("No boxes on this page yet. Choose them in Settings, Flight pages."), c.mu, 16.sp)
        }
        return
    }
    val rows = PageGrid.rows(boxes)
    var index = 0
    val rowIndex = rows.map { r -> List(r.size) { index++ } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sideways = SidewaysLayout.splits(maxWidth.value, maxHeight.value)
        val cut = if (sideways) SidewaysLayout.cut(rows.map { PageGrid.rowUnits(it) }) else rows.size
        val half = PageGrid.MAX_UNITS / 2
        @Composable
        fun Rows(from: Int, to: Int, total: Int, modifier: Modifier) {
            Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                var used = 0
                for (ri in from until to) {
                    val r = rows[ri]
                    val ru = PageGrid.rowUnits(r)
                    used += ru
                    Row(Modifier.fillMaxWidth().weight(ru.toFloat()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        r.forEachIndexed { k, b ->
                            val i = rowIndex[ri][k]
                            if (b.value.chart) ChartTile(b, inputs, i == selected, Modifier.weight(b.span.toFloat()).fillMaxSize(), onBox?.let { { it(i) } })
                            else if (b.value.drawn) InstrumentTile(b, inputs, i == selected, Modifier.weight(b.span.toFloat()).fillMaxSize(), onBox?.let { { it(i) } })
                            else BoxTile(b, boxText(b.value, inputs, LocalUnits.current), glove, i == selected,
                                Modifier.weight(b.span.toFloat()).fillMaxSize(), onBox?.let { { it(i) } })
                        }
                        val free = PageGrid.COLUMNS - r.sumOf { it.span }
                        if (free > 0) Spacer(Modifier.weight(free.toFloat()))
                    }
                }
                // Not full: the boxes stay their usual height rather than stretch to fill the page.
                if (used < total) Spacer(Modifier.weight((total - used).toFloat()))
            }
        }
        if (sideways) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Rows(0, cut, half, Modifier.weight(1f).fillMaxSize())
            Rows(cut, rows.size, half, Modifier.weight(1f).fillMaxSize())
        } else Rows(0, rows.size, PageGrid.MAX_UNITS, Modifier.fillMaxSize())
    }
}

/**
 * Build 3: a page made of one big tile and smaller ones under it. Upright they stand in a column; with the phone held
 * sideways the big tile takes the left half and the rest the right, which scrolls if it is higher than the screen.
 */
@Composable
internal fun PageSplit(hero: @Composable (Modifier) -> Unit, rest: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (SidewaysLayout.splits(maxWidth.value, maxHeight.value)) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            hero(Modifier.weight(1f).fillMaxSize())
            Column(Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp), content = rest)
        } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            hero(Modifier.fillMaxWidth().weight(1f))
            rest()
        }
    }
}

/** Build 3: how a page of rows is laid out with the phone held sideways. Pure. */
internal object SidewaysLayout {
    /** True when the room is wide and low enough that two columns of rows read better than one. */
    fun splits(widthDp: Float, heightDp: Float): Boolean = widthDp > heightDp * 1.4f && heightDp < 480f

    /** The number of rows (heights in half rows) that go in the left column: as many as fit half the page. */
    fun cut(rowUnits: List<Int>): Int {
        val half = PageGrid.MAX_UNITS / 2
        var used = 0
        var n = 0
        for (u in rowUnits) { if (used + u > half && n > 0) break; used += u; n++ }
        return n
    }
}

@Composable
private fun BoxTile(b: PageBox, t: BoxText, glove: Boolean, selected: Boolean, modifier: Modifier, onClick: (() -> Unit)?) {
    val c = LocalBento.current
    val contrast = LocalInFlightContrast.current
    val col = when (t.tone) {
        BoxTone.LIFT -> if (contrast) ContrastLift else SafeColours.pick(c.ok, SafeColours.Lift)
        BoxTone.SINK -> if (contrast) ContrastSink else SafeColours.pick(c.orange, SafeColours.Sink)
        BoxTone.WARN -> c.warn
        BoxTone.ALARM -> c.pulse
        BoxTone.MUTED -> c.mu
        BoxTone.NORMAL -> c.tx
    }
    BTile(
        // Wave 8, 8.7: a screen reader hears the box as one thing: its name, value and unit.
        modifier.clearAndSetSemantics {
            contentDescription = b.value.label + ": " + t.value + (if (t.unit.isEmpty()) "" else " " + t.unit) + (t.note?.let { ", $it" } ?: "")
            if (onClick != null) onClick(label = tr("Choose")) { onClick(); true }
        }.then(if (selected) Modifier.background(c.orange, RoundedCornerShape(22.dp)).padding(3.dp) else Modifier),
        onClick = onClick, pad = if (b.units == PageBox.SHORT) 8.dp else 12.dp
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val scale = if (glove) 1.2f else 1f
            val label = (13f * scale)
            // Build 3: a box too low for a label over a value (a short box on a small screen) puts them on one line.
            if (maxHeight < 46.dp) {
                val big = BoxSizing.lineValue(t.value, t.unit, maxWidth.value, maxHeight.value, scale)
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Text(BoxSizing.shortLabel(b.value), color = c.mu, fontSize = label.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 6.dp))
                    Text(t.value, color = col, fontSize = big.sp, lineHeight = big.sp, fontWeight = FontWeight.ExtraBold,
                        fontFamily = InterTight, letterSpacing = (-0.5).sp, maxLines = 1, softWrap = false)
                    if (t.unit.isNotEmpty()) Text(" ${t.unit}", color = c.mu, fontSize = (label * 0.95f).sp, fontWeight = FontWeight.SemiBold,
                        fontFamily = InterTight, maxLines = 1, softWrap = false)
                }
                return@BoxWithConstraints
            }
            val note = t.note != null && maxHeight >= 74.dp && maxWidth >= 90.dp
            // Review fix (screenshots): text lines take about 1.5 times their size with the font's padding, and a short
            // value ("—") is sized as a typical one (four characters), so it does not draw huge.
            val room = maxHeight.value - label * 1.5f - (if (note) label * 1.5f else 0f)
            val chars = BoxSizing.chars(t.value, t.unit)
            val big = minOf(room * 0.8f, maxWidth.value / (chars * 0.6f), BoxSizing.maxValue(b.span, b.units) * scale)
                .coerceAtLeast(16f)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Text(b.value.label, color = c.mu, fontSize = label.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(t.value, color = col, fontSize = big.sp, lineHeight = big.sp, fontWeight = FontWeight.ExtraBold,
                        fontFamily = InterTight, letterSpacing = (-1).sp, maxLines = 1)
                    if (t.unit.isNotEmpty()) Text(" ${t.unit}", color = c.mu, fontSize = (label * 1.05f).sp, fontWeight = FontWeight.SemiBold,
                        fontFamily = InterTight, maxLines = 1, modifier = Modifier.padding(bottom = (big * 0.1f).dp))
                }
                if (note) Text(t.note!!, color = if (t.note == "beta") c.orange else c.mu, fontSize = label.sp, fontWeight = FontWeight.Bold,
                    fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---------- Tabs ----------

/**
 * The page tabs. Up to five share the row; more scroll sideways, the current one kept in view. Still shown while
 * locked (the volume keys change page) but not tappable.
 */
@Composable
internal fun PageTabs(pages: List<String>, current: Int, glove: Boolean, locked: Boolean, onPick: (Int) -> Unit) {
    val c = LocalBento.current
    val h = if (glove) GLOVE_H else 44.dp
    val scroll = pages.size > 5
    val tabW = if (glove) 104.dp else 88.dp
    val state = rememberScrollState()
    val px = with(LocalDensity.current) { tabW.toPx() }
    if (scroll) LaunchedEffect(current) { state.animateScrollTo(((current - 1).coerceAtLeast(0) * px).toInt()) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.tile).padding(4.dp)
            .then(if (scroll) Modifier.horizontalScroll(state) else Modifier)
    ) {
        pages.forEachIndexed { i, p ->
            val on = current == i
            Box(
                Modifier.then(if (scroll) Modifier.width(tabW) else Modifier.weight(1f)).height(h).clip(RoundedCornerShape(14.dp))
                    .background(if (on) c.tx else Color.Transparent)
                    .clickable(enabled = !locked, role = Role.Tab) { onPick(i) },
                contentAlignment = Alignment.Center
            ) {
                // Review fix (screenshots): the text shrinks to fit its tab, never cutting a word.
                BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                    val base = if (glove) 20f else if (pages.size == 5) 14f else 16f
                    Text(p, color = if (on) c.bg else c.mu, fontSize = BoxSizing.tabSize(p, maxWidth.value, base).sp,
                        fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** Review fix (screenshots): text sizing for the custom page boxes and the page tabs. Pure. */
internal object BoxSizing {
    /**
     * Build 3: the value text of a one-line box, sp: as high as the box allows, and narrow enough that the value and
     * its unit leave a third of the width to the label.
     */
    fun lineValue(value: String, unit: String, widthDp: Float, heightDp: Float, scale: Float): Float {
        val unitW = if (unit.isEmpty()) 0f else (unit.length + 1) * 6.5f * scale
        val byWidth = (widthDp * 0.66f - unitW) / (value.length.coerceAtLeast(1) * 0.6f)
        return minOf(heightDp * 0.72f, 40f * scale, byWidth).coerceAtLeast(14f)
    }

    /** Build 3: a box's name in a word, for the one-line box. */
    fun shortLabel(v: BoxValue): String = when (v) {
        BoxValue.ALTITUDE -> tr("Alt")
        BoxValue.AGL -> "AGL"
        BoxValue.AVG30 -> tr("Avg")
        BoxValue.GROUND_SPEED -> tr("Spd")
        BoxValue.AIRSPEED -> tr("Air")
        BoxValue.GLIDE -> tr("Glide")
        BoxValue.FLIGHT_TIME -> tr("Time")
        BoxValue.TAKEOFF_DIST -> "T/O"
        BoxValue.TAKEOFF_HEIGHT -> tr("Over T/O")
        BoxValue.GOAL_DIST -> tr("Goal")
        BoxValue.GOAL_ARRIVAL -> tr("Arrive")
        BoxValue.XC_SCORE -> "XC"
        BoxValue.NEXT_TP -> tr("Next TP")
        BoxValue.ALTIMETER -> tr("Alt set")
        BoxValue.WAY_BACK -> tr("Back")
        BoxValue.START_IN -> tr("Start")
        BoxValue.ESS_DIST -> "ESS"
        BoxValue.TASK_LEFT -> tr("To go")
        BoxValue.GOAL_GLIDE -> tr("Need")
        BoxValue.TASK_SPEED -> tr("Task")
        BoxValue.LAST_THERMAL -> tr("Last")
        BoxValue.AIRSPACE -> tr("Airsp.")
        BoxValue.RING -> tr("Ring")
        BoxValue.MAX_ALT -> tr("Max")
        BoxValue.THERMAL_GAIN -> tr("Gain")
        BoxValue.FLIGHT_LEVEL -> "FL"
        BoxValue.XC_SPEED -> tr("XC spd")
        BoxValue.TP_ARRIVAL -> tr("TP arr")
        BoxValue.TP_GLIDE -> tr("TP need")
        BoxValue.WIND_HEIGHT -> tr("Winds")
        BoxValue.ALT_GRAPH -> tr("Height")
        BoxValue.SIDE_VIEW -> tr("Side")
        BoxValue.SPEED_DIAL -> tr("Speed")
        BoxValue.START_ARRIVAL -> tr("Start ±")
        BoxValue.START_SPEED -> tr("Start spd")
        BoxValue.ESS_ARRIVAL -> tr("ESS arr")
        BoxValue.SPEED_DONE -> tr("Speed %")
        BoxValue.TASK_SUMMARY -> tr("Task")
        BoxValue.TRAFFIC -> tr("Traffic")
        BoxValue.AIR_STRIP -> tr("Air above")
        else -> v.label
    }

    /** Build 3: the largest value text for a box [span] sixths wide and [units] half rows high, sp. */
    fun maxValue(span: Int, units: Int): Float =
        (when { span >= 6 -> 96f; span >= 4 -> 84f; span >= 3 -> 72f; else -> 52f }) * (if (units >= 4) 1.6f else 1f)

    /** Characters to size a box's value for: at least a typical four, plus the unit at a smaller size. */
    fun chars(value: String, unit: String): Float =
        maxOf(value.length, 4) + (if (unit.isEmpty()) 0f else 2f + unit.length * 0.45f)

    /** A tab's text size, sp: [base] or smaller so [text] fits [widthDp] (bold digits and letters about 0.62 em). */
    fun tabSize(text: String, widthDp: Float, base: Float): Float =
        minOf(base, widthDp / (text.length.coerceAtLeast(1) * 0.62f)).coerceAtLeast(9f)
}
