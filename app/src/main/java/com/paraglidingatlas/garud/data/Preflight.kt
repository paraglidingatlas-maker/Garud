package com.paraglidingatlas.garud.data

import kotlin.math.roundToInt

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
        !allowed -> CheckRow("Location", Grade.RED, "Not allowed: Garud cannot record")
        !gpsOn -> CheckRow("Location", Grade.RED, "Switched off: turn it on in quick settings")
        else -> CheckRow("Location", Grade.GREEN, "Allowed and on")
    }

    /** [accuracyM] of the latest fix, null before the first; [waitedMs] since the check opened. */
    fun accuracy(usable: Boolean, accuracyM: Float?, waitedMs: Long) = when {
        !usable -> CheckRow("GPS accuracy", Grade.RED, "No GPS until location is allowed and on")
        accuracyM == null && waitedMs >= NO_FIX_MS -> CheckRow("GPS accuracy", Grade.RED, "No fix after 60 s: try under open sky")
        accuracyM == null -> CheckRow("GPS accuracy", Grade.AMBER, "Looking for satellites")
        accuracyM < GREEN_M -> CheckRow("GPS accuracy", Grade.GREEN, "± ${accuracyM.roundToInt()} m")
        accuracyM < AMBER_M -> CheckRow("GPS accuracy", Grade.AMBER, "± ${accuracyM.roundToInt()} m: give it a minute")
        else -> CheckRow("GPS accuracy", Grade.RED, "± ${accuracyM.roundToInt()} m: too rough")
    }

    fun barometer(present: Boolean, reading: Boolean) = when {
        !present -> CheckRow("Barometer", Grade.AMBER, "None: climb from GPS, slower")
        !reading -> CheckRow("Barometer", Grade.AMBER, "Not reading yet")
        else -> CheckRow("Barometer", Grade.GREEN, "Working")
    }

    fun strap(connected: Boolean, hr: Int?) = when {
        connected && hr != null -> CheckRow("Chest strap", Grade.GREEN, "Connected · $hr bpm")
        connected -> CheckRow("Chest strap", Grade.AMBER, "Connected, no pulse yet")
        else -> CheckRow("Chest strap", Grade.AMBER, "Not connected: no body data")
    }

    fun battery(percent: Int?, charging: Boolean): CheckRow {
        val plug = if (charging) " · charging" else ""
        return when {
            percent == null -> CheckRow("Battery", Grade.AMBER, "Level not known")
            percent < LOW_BATTERY -> CheckRow("Battery", Grade.RED, "$percent%$plug: charge before you fly")
            percent < SHORT_BATTERY -> CheckRow("Battery", Grade.AMBER, "$percent%$plug: enough for a short flight")
            else -> CheckRow("Battery", Grade.GREEN, "$percent%$plug")
        }
    }

    /**
     * Wave 6, 6.5: how long the battery should last at the pilot's usual rate ([hours], null before a first measured
     * flight). Under 1 h red, under 2 h amber, else green; low-power mode on is said.
     */
    fun batteryPlan(hours: Double?, lowPower: Boolean): CheckRow {
        val lp = if (lowPower) " · low-power mode on" else ""
        return when {
            hours == null -> CheckRow("Battery plan", Grade.GREEN, "Measured from your first flight$lp")
            hours < 1.0 -> CheckRow("Battery plan", Grade.RED, "At your usual rate: about ${BatteryPlan.hm(hours)}$lp")
            hours < BatteryPlan.OFFER_HOURS -> CheckRow("Battery plan", Grade.AMBER, "At your usual rate: about ${BatteryPlan.hm(hours)}$lp")
            else -> CheckRow("Battery plan", Grade.GREEN, "At your usual rate: about ${BatteryPlan.hm(hours)}$lp")
        }
    }

    fun batterySaving(ignoring: Boolean) =
        if (ignoring) CheckRow("Battery saving", Grade.GREEN, "Garud may run with the screen off")
        else CheckRow("Battery saving", Grade.AMBER, "Android may stop the recording with the screen off")

    fun notifications(allowed: Boolean) =
        if (allowed) CheckRow("Notifications", Grade.GREEN, "Allowed")
        else CheckRow("Notifications", Grade.AMBER, "Off: you will not see that recording is on")

    // Wave 7, 7.2: currency from the logbook and gear log; a flag is amber (to think about), never red.
    fun currency(c: CurrencyFacts): CheckRow = when (c.flags.size) {
        0 -> CheckRow("Currency", Grade.GREEN, c.summary)
        1 -> CheckRow("Currency", Grade.AMBER, c.flags[0].line)
        else -> CheckRow("Currency", Grade.AMBER, c.flags[0].line + " (+${c.flags.size - 1} more)")
    }

    // Wave 6, 6.1: the Bluetooth vario. [remembered] the saved device's name, blank for none.
    fun vario(remembered: String, connectedName: String?, fresh: Boolean) = when {
        connectedName != null && fresh -> CheckRow("Vario", Grade.GREEN, "$connectedName connected")
        connectedName != null -> CheckRow("Vario", Grade.AMBER, "$connectedName connected, no data yet")
        remembered.isNotBlank() -> CheckRow("Vario", Grade.AMBER, "$remembered not connected, phone barometer")
        else -> CheckRow("Vario", Grade.GREEN, "None: phone barometer")
    }

    // Wave 6, 6.4: the altimeter setting. Amber for an old QNH, or a setting that cannot apply.
    fun altimeter(s: AltSetup, qnhAtMs: Long, nowMs: Long, takeoffName: String, hasBarometer: Boolean): CheckRow {
        val line = Altimeter.describe(s, qnhAtMs, nowMs, takeoffName, hasBarometer)
        val amber = (!hasBarometer && s.mode != AltMode.AUTO) ||
            (s.mode == AltMode.QNH && Altimeter.isOld(qnhAtMs, nowMs)) ||
            (s.mode == AltMode.TAKEOFF && s.takeoffM == null)
        return CheckRow("Altimeter", if (amber) Grade.AMBER else Grade.GREEN, line + if (s.mode == AltMode.QNH && amber && hasBarometer) ": get a new one" else "")
    }

    /** The worst grade of the rows. */
    fun overall(rows: List<CheckRow>): Grade = rows.maxOfOrNull { it.grade } ?: Grade.GREEN

    /** One line over the rows. */
    fun summary(rows: List<CheckRow>): String {
        val red = rows.count { it.grade == Grade.RED }
        val amber = rows.count { it.grade == Grade.AMBER }
        return when {
            red > 0 -> "$red to fix" + if (amber > 0) ", $amber to check" else ""
            amber > 0 -> "$amber to check"
            else -> "All green"
        }
    }
}
