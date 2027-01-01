package com.paraglidingatlas.garud.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.CheckRow
import com.paraglidingatlas.garud.data.Grade
import com.paraglidingatlas.garud.data.Preflight
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.record.DemoFlight
import com.paraglidingatlas.garud.record.RecordingService
import com.paraglidingatlas.garud.record.StrapState
import kotlinx.coroutines.delay
import com.paraglidingatlas.garud.l10n.tr

/** Wave 5 fix: said by the Arm button when the phone has no barometer. */
val NO_BARO_ARM: String get() = tr("No barometer: a slow take-off into strong wind may not be noticed. Start by hand to be sure.")

/** Wave 5, R3: what the phone says right now, read by [PreflightScreen] and shown by [PreflightContent]. */
data class PreflightFacts(
    val locationAllowed: Boolean = false,
    val gpsOn: Boolean = false,
    val accuracyM: Float? = null,
    val waitedMs: Long = 0,
    val hasBarometer: Boolean = false,
    val baroReading: Boolean = false,
    val strapConnected: Boolean = false,
    val hr: Int? = null,
    val batteryPercent: Int? = null,
    val charging: Boolean = false,
    val ignoringBatteryOptimisation: Boolean = false,
    val notificationsAllowed: Boolean = false,
    val currency: CheckRow? = null, // Wave 7, 7.2
    // Wave 6, 6.5: hours left at the usual rate (null before a measured flight), and low-power mode
    val batteryHours: Double? = null,
    val lowPower: Boolean = false
) {
    fun rows(): List<CheckRow> = listOf(
        Preflight.location(locationAllowed, gpsOn),
        Preflight.accuracy(locationAllowed && gpsOn, accuracyM, waitedMs),
        Preflight.barometer(hasBarometer, baroReading),
        Preflight.strap(strapConnected, hr),
        Preflight.battery(batteryPercent, charging),
        Preflight.batteryPlan(batteryHours, lowPower), // Wave 6, 6.5
        Preflight.batterySaving(ignoringBatteryOptimisation),
        Preflight.notifications(notificationsAllowed)
    ) + listOfNotNull(currency) // Wave 7, 7.2
}

/**
 * Wave 5, R3: the pre-flight check. Live rows, green, amber or red, then Start flight (never blocked by the rows)
 * and Arm (R4). The GPS and barometer listeners run only while this screen shows.
 */
@SuppressLint("MissingPermission")
@Composable
fun PreflightScreen(strap: StrapState, hr: Int?, onBack: () -> Unit, onBattery: () -> Unit, onStrap: () -> Unit) {
    val context = LocalContext.current
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val openedAt = remember { System.currentTimeMillis() }
    var now by remember { mutableLongStateOf(openedAt) }
    var accuracy by remember { mutableStateOf<Float?>(null) }
    var baroAt by remember { mutableLongStateOf(0L) }
    var notice by remember { mutableStateOf<String?>(null) }
    var pendingArm by remember { mutableStateOf<Boolean?>(null) }
    val batteryHistory = rememberBatteryHistory() // Wave 6, 6.5

    fun go(armed: Boolean) {
        if (prefs.demo) { DemoFlight.start(context, armed); return }
        if (!Perms.has(context, Manifest.permission.ACCESS_FINE_LOCATION)) {
            notice = tr("Garud needs precise location to record a flight.")
            return
        }
        notice = null
        RecordingService.clearStartProblem()
        if (armed) RecordingService.arm(context) else RecordingService.start(context)
    }

    val ask = rememberPermissionAsk(Perms.flight()) { _ ->
        val armed = pendingArm
        pendingArm = null
        if (armed != null) go(armed)
    }
    val locationAllowed = ask.granted || Perms.has(context, Manifest.permission.ACCESS_FINE_LOCATION)

    // Everything that is not a listener, read again every second (also picks up a return from the phone's settings).
    var sys by remember { mutableStateOf(PreflightFacts()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            ask.refresh()
            sys = readPhone(context)
            delay(1000)
        }
    }

    // GPS: its own listener, so the accuracy shows before a flight starts. Stopped when the screen goes.
    DisposableEffect(locationAllowed) {
        val lm = context.getSystemService(LocationManager::class.java)
        val listener = object : LocationListener {
            override fun onLocationChanged(loc: Location) { accuracy = if (loc.hasAccuracy()) loc.accuracy else 99f }
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) { accuracy = null }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        if (locationAllowed) {
            try { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper()) } catch (_: Exception) {}
        }
        onDispose { try { lm.removeUpdates(listener) } catch (_: Exception) {} }
    }
    val sm = remember { context.getSystemService(SensorManager::class.java) }
    val pressure = remember { sm?.getDefaultSensor(Sensor.TYPE_PRESSURE) }
    DisposableEffect(pressure) {
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { val t = System.currentTimeMillis(); if (t - baroAt > 500) baroAt = t }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (pressure != null) sm?.registerListener(listener, pressure, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { try { sm?.unregisterListener(listener) } catch (_: Exception) {} }
    }

    val currencyRow = rememberCurrencyRow() // Wave 7, 7.2
    val facts = sys.copy(
        currency = currencyRow, // Wave 7, 7.2
        locationAllowed = locationAllowed,
        accuracyM = accuracy,
        waitedMs = now - openedAt,
        hasBarometer = pressure != null,
        baroReading = baroAt != 0L && now - baroAt < 3000,
        strapConnected = strap is StrapState.Connected,
        hr = hr.takeIf { strap is StrapState.Connected },
        // Wave 6, 6.5
        batteryHours = com.paraglidingatlas.garud.data.BatteryPlan.hoursLeft(sys.batteryPercent,
            batteryHistory?.let { com.paraglidingatlas.garud.data.BatteryPlan.usualDrain(it, prefs.lowPower) }),
        lowPower = prefs.lowPower
    )

    PreflightContent(
        facts = facts, demo = prefs.demo, notice = notice, onBack = onBack, onBattery = onBattery, onStrap = onStrap,
        onAllow = { ask.ask() }, refusedForGood = ask.refusedForGood,
        onLowPower = { Settings.update(context) { it.copy(lowPower = !it.lowPower) } }, // Wave 6, 6.5
        onStart = { armed ->
            com.paraglidingatlas.garud.game.ActivityStore.log(context, com.paraglidingatlas.garud.game.ActivityKind.PREFLIGHT_DONE, sample = prefs.demo) // G0, E3: before the recording starts
            if (prefs.demo || locationAllowed) go(armed) else { pendingArm = armed; ask.ask() }
        }
    )
}

/** Location switch, battery, battery saving and notifications, as the phone says now. */
private fun readPhone(context: android.content.Context): PreflightFacts {
    val lm = context.getSystemService(LocationManager::class.java)
    val battery = try {
        androidx.core.content.ContextCompat.registerReceiver(context, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
    } catch (_: Exception) { null }
    val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    return PreflightFacts(
        gpsOn = try { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) } catch (_: Exception) { false },
        batteryPercent = if (level >= 0 && scale > 0) level * 100 / scale else null,
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
        ignoringBatteryOptimisation = ignoresBatteryOptimisation(context),
        notificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
    )
}

/** The pre-flight layout, apart from the sensors, so it can be checked without a phone. */
@Composable
fun PreflightContent(
    facts: PreflightFacts,
    demo: Boolean = false,
    notice: String? = null,
    onBack: () -> Unit = {},
    onBattery: () -> Unit = {},
    onStrap: () -> Unit = {},
    onAllow: () -> Unit = {},
    refusedForGood: Boolean = false,
    onStart: (armed: Boolean) -> Unit = {},
    onLowPower: () -> Unit = {} // Wave 6, 6.5
) {
    val c = LocalBento.current
    // Pack D: a vario that cannot be heard is a row of the check, with one tap to put it right.
    val (soundIssue, vol, volMax) = rememberSoundIssue()
    val soundContext = androidx.compose.ui.platform.LocalContext.current
    val soundRow = com.paraglidingatlas.garud.data.SoundGuard.row(soundIssue, vol, volMax)
    val rows = facts.rows() + varioAltimeterRows(facts.hasBarometer) + soundRow // Wave 6, 6.1 and 6.4
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Before you fly"), tr("Pre-flight check"), onBack)
        Kicker(Preflight.summary(rows), gradeColour(Preflight.overall(rows)))
        if (demo) Body(tr("Demo mode is on: the flight is simulated, the rows are this phone's."), c.sky, 13.sp, FontWeight.SemiBold)
        StartProblemNote()
        for (row in rows) {
            val action: Pair<String, () -> Unit>? = when (row.title) {
                "Location" -> if (!facts.locationAllowed) (if (refusedForGood) tr("Open phone settings") else tr("Allow location")) to onAllow else null
                "Chest strap" -> if (!facts.strapConnected) tr("Connect") to onStrap else null
                "Battery saving" -> if (!facts.ignoringBatteryOptimisation) tr("Fix") to onBattery else null
                "Battery plan" -> (if (facts.lowPower) tr("Normal power") else tr("Use low power")) to onLowPower // Wave 6, 6.5
                "Notifications" -> if (!facts.notificationsAllowed) (if (refusedForGood) tr("Open phone settings") else tr("Allow")) to onAllow else null
                else -> if (row === soundRow && soundIssue != null) com.paraglidingatlas.garud.data.SoundGuard.action(soundIssue) to { fixSound(soundContext, soundIssue) } else null
            }
            CheckLine(row, action)
        }
        notice?.let { Body(it, c.orange, 14.sp, FontWeight.Bold) }
        Spacer(Modifier.height(4.dp))
        WidePill(if (demo) tr("Start simulated flight") else tr("Start flight"), { onStart(false) }, strong = true)
        WidePill(if (demo) tr("Arm simulated flight: start at take-off") else tr("Arm: start at take-off"), { onStart(true) })
        Body(tr("Armed, GPS and the barometer run and recording starts by itself at take-off, keeping the minute before."), c.mu, 12.sp)
        Body(ARM_ON_LAUNCH, c.mu, 12.sp) // Wave 5 fix
        // Wave 5 fix: without a barometer, take-off is found from ground speed only.
        if (!facts.hasBarometer) Body(NO_BARO_ARM, c.orange, 12.sp, FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun gradeColour(g: Grade): Color {
    val c = LocalBento.current
    return when (g) { Grade.GREEN -> c.ok; Grade.AMBER -> c.warn; Grade.RED -> c.pulse } // red stays for SOS only
}

@Composable
private fun CheckLine(row: CheckRow, action: Pair<String, () -> Unit>?) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(gradeColour(row.grade)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(row.title, color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                Body(row.line, c.mu, 13.sp)
            }
            if (action != null) {
                Spacer(Modifier.width(8.dp))
                // Review fix (screenshots): a plain pill on a tile gets an outline, so it reads as a button.
                val strong = row.grade == Grade.RED
                Pill(action.first, action.second, strong = strong,
                    modifier = if (strong) Modifier else Modifier.border(1.5.dp, LocalBento.current.tx.copy(alpha = 0.35f), RoundedCornerShape(18.dp)))
            }
        }
    }
}
