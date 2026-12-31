package com.paraglidingatlas.garud.data

import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** Wave 5, R3: one line of the pre-flight check. */
enum class Grade { GREEN, AMBER, RED }

data class CheckRow(val title: String, val grade: Grade, val line: String)

/** Wave 5, R3: grading of the pre-flight check, pure so each rule can be tested. */
object Preflight {
    /** GPS accuracy under this is green, under [AMBER_M] amber, else red. */
    const val GREEN_M = 10f
    const val AMBER_M = 30f
    /** No fix after this long is red. */
    const val NO_FIX_MS = 60_000L
    const val LOW_BATTERY = 20
    const val SHORT_BATTERY = 40

    fun location(allowed: Boolean, gpsOn: Boolean) = when {
        !allowed -> CheckRow(tr("Location"), Grade.RED, tr("Not allowed: Garud cannot record"))
        !gpsOn -> CheckRow(tr("Location"), Grade.RED, tr("Switched off: turn it on in quick settings"))
        else -> CheckRow(tr("Location"), Grade.GREEN, tr("Allowed and on"))
    }

    /** [accuracyM] of the latest fix, null before the first; [waitedMs] since the check opened. */
    fun accuracy(usable: Boolean, accuracyM: Float?, waitedMs: Long) = when {
        !usable -> CheckRow(tr("GPS accuracy"), Grade.RED, tr("No GPS until location is allowed and on"))
        accuracyM == null && waitedMs >= NO_FIX_MS -> CheckRow(tr("GPS accuracy"), Grade.RED, tr("No fix after 60 s: try under open sky"))
        accuracyM == null -> CheckRow(tr("GPS accuracy"), Grade.AMBER, tr("Looking for satellites"))
        accuracyM < GREEN_M -> CheckRow(tr("GPS accuracy"), Grade.GREEN, "± ${accuracyM.roundToInt()} m")
        accuracyM < AMBER_M -> CheckRow(tr("GPS accuracy"), Grade.AMBER, tr("± {0} m: give it a minute", accuracyM.roundToInt()))
        else -> CheckRow(tr("GPS accuracy"), Grade.RED, tr("± {0} m: too rough", accuracyM.roundToInt()))
    }

    fun barometer(present: Boolean, reading: Boolean) = when {
        !present -> CheckRow(tr("Barometer"), Grade.AMBER, tr("None: climb from GPS, slower"))
        !reading -> CheckRow(tr("Barometer"), Grade.AMBER, tr("Not reading yet"))
        else -> CheckRow(tr("Barometer"), Grade.GREEN, tr("Working"))
    }

    fun strap(connected: Boolean, hr: Int?) = when {
        connected && hr != null -> CheckRow(tr("Chest strap"), Grade.GREEN, tr("Connected · {0} bpm", hr))
        connected -> CheckRow(tr("Chest strap"), Grade.AMBER, tr("Connected, no pulse yet"))
        else -> CheckRow(tr("Chest strap"), Grade.AMBER, tr("Not connected: no body data"))
    }

    fun battery(percent: Int?, charging: Boolean): CheckRow {
        val plug = if (charging) tr(" · charging") else ""
        return when {
            percent == null -> CheckRow(tr("Battery"), Grade.AMBER, tr("Level not known"))
            percent < LOW_BATTERY -> CheckRow(tr("Battery"), Grade.RED, tr("{0}%{1}: charge before you fly", percent, plug))
            percent < SHORT_BATTERY -> CheckRow(tr("Battery"), Grade.AMBER, tr("{0}%{1}: enough for a short flight", percent, plug))
            else -> CheckRow(tr("Battery"), Grade.GREEN, "$percent%$plug")
        }
    }

    /**
     * Wave 6, 6.5: how long the battery should last at the pilot's usual rate ([hours], null before a first measured
     * flight). Under 1 h red, under 2 h amber, else green; low-power mode on is said.
     */
    fun batteryPlan(hours: Double?, lowPower: Boolean): CheckRow {
        val lp = if (lowPower) tr(" · low-power mode on") else ""
        return when {
            hours == null -> CheckRow(tr("Battery plan"), Grade.GREEN, tr("Measured from your first flight{0}", lp))
            hours < 1.0 -> CheckRow(tr("Battery plan"), Grade.RED, tr("At your usual rate: about {0}{1}", BatteryPlan.hm(hours), lp))
            hours < BatteryPlan.OFFER_HOURS -> CheckRow(tr("Battery plan"), Grade.AMBER, tr("At your usual rate: about {0}{1}", BatteryPlan.hm(hours), lp))
            else -> CheckRow(tr("Battery plan"), Grade.GREEN, tr("At your usual rate: about {0}{1}", BatteryPlan.hm(hours), lp))
        }
    }

    fun batterySaving(ignoring: Boolean) =
        if (ignoring) CheckRow(tr("Battery saving"), Grade.GREEN, tr("Garud may run with the screen off"))
        else CheckRow(tr("Battery saving"), Grade.AMBER, tr("Android may stop the recording with the screen off"))

    fun notifications(allowed: Boolean) =
        if (allowed) CheckRow(tr("Notifications"), Grade.GREEN, tr("Allowed"))
        else CheckRow(tr("Notifications"), Grade.AMBER, tr("Off: you will not see that recording is on"))

    // Wave 7, 7.2: currency from the logbook and gear log; a flag is amber (to think about), never red.
    fun currency(c: CurrencyFacts): CheckRow = when (c.flags.size) {
        0 -> CheckRow(tr("Currency"), Grade.GREEN, c.summary)
        1 -> CheckRow(tr("Currency"), Grade.AMBER, c.flags[0].line)
        else -> CheckRow(tr("Currency"), Grade.AMBER, c.flags[0].line + tr(" (+{0} more)", c.flags.size - 1))
    }

    // Wave 6, 6.1: the Bluetooth vario. [remembered] the saved device's name, blank for none.
    fun vario(remembered: String, connectedName: String?, fresh: Boolean) = when {
        connectedName != null && fresh -> CheckRow(tr("Vario"), Grade.GREEN, "$connectedName connected")
        connectedName != null -> CheckRow(tr("Vario"), Grade.AMBER, tr("{0} connected, no data yet", connectedName))
        remembered.isNotBlank() -> CheckRow(tr("Vario"), Grade.AMBER, tr("{0} not connected, phone barometer", remembered))
        else -> CheckRow(tr("Vario"), Grade.GREEN, tr("None: phone barometer"))
    }

    // Wave 6, 6.4: the altimeter setting. Amber for an old QNH, or a setting that cannot apply.
    fun altimeter(s: AltSetup, qnhAtMs: Long, nowMs: Long, takeoffName: String, hasBarometer: Boolean): CheckRow {
        val line = Altimeter.describe(s, qnhAtMs, nowMs, takeoffName, hasBarometer)
        val amber = (!hasBarometer && s.mode != AltMode.AUTO) ||
            (s.mode == AltMode.QNH && Altimeter.isOld(qnhAtMs, nowMs)) ||
            (s.mode == AltMode.TAKEOFF && s.takeoffM == null)
        return CheckRow(tr("Altimeter"), if (amber) Grade.AMBER else Grade.GREEN, line + if (s.mode == AltMode.QNH && amber && hasBarometer) tr(": get a new one") else "")
    }

    /** The worst grade of the rows. */
    fun overall(rows: List<CheckRow>): Grade = rows.maxOfOrNull { it.grade } ?: Grade.GREEN

    /** One line over the rows. */
    fun summary(rows: List<CheckRow>): String {
        val red = rows.count { it.grade == Grade.RED }
        val amber = rows.count { it.grade == Grade.AMBER }
        return when {
            red > 0 -> tr("{0} to fix", red) + if (amber > 0) tr(", {0} to check", amber) else ""
            amber > 0 -> tr("{0} to check", amber)
            else -> tr("All green")
        }
    }
}
