package com.paraglidingatlas.garud.record

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.paraglidingatlas.garud.data.BatteryFlight
import com.paraglidingatlas.garud.data.BatteryHistory
import com.paraglidingatlas.garud.data.BatteryNow
import com.paraglidingatlas.garud.data.BatteryPlan
import com.paraglidingatlas.garud.data.BatterySample
import com.paraglidingatlas.garud.data.BatteryWatch
import com.paraglidingatlas.garud.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 6, 6.5: the battery during a recording. Started and stopped by [Speech] with the in-flight helpers. Reads the
 * sticky battery broadcast once a minute (no receiver kept, no wake lock of its own), publishes [BatteryWatch] with the
 * hours left at this flight's rate, gives the 20% and 10% alerts once each (banner and voice), and offers low-power
 * mode once a flight when the battery would end within 2 h or before sunset. At the end it keeps this flight's rate
 * in [BatteryHistory] for the pre-flight check.
 */
@SuppressLint("StaticFieldLeak") // holds only the application context
object BatteryTracker {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var app: Context? = null
    private val samples = ArrayList<BatterySample>()
    private val said = HashSet<Int>()
    private var offered = false
    private var startMs = 0L
    private var lowPowerAll = true
    private var demo = false

    private val _offer = MutableStateFlow(false)
    /** Low-power mode is being offered now: the battery chip in the status row turns it on with a tap. */
    val offer: StateFlow<Boolean> = _offer

    @Synchronized
    fun start(context: Context) {
        job?.cancel()
        app = context.applicationContext
        synchronized(samples) { samples.clear() }
        said.clear()
        offered = false
        _offer.value = false
        startMs = System.currentTimeMillis()
        lowPowerAll = Settings.state.value.lowPower
        demo = FlightRecorder.state.value.demo
        val ctx = context.applicationContext
        job = scope.launch {
            launch {
                // The switch changed mid-flight: say so in the published state at once.
                Settings.state.map { it.lowPower }.distinctUntilChanged().drop(1).collect { on ->
                    if (!on) lowPowerAll = false
                    if (on) _offer.value = false
                    BatteryWatch.state.value?.let { BatteryWatch.publish(it.copy(lowPower = on)) }
                }
            }
            while (isActive) {
                tick(ctx)
                delay(BatteryPlan.EVERY_MS)
            }
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
        _offer.value = false
        BatteryWatch.publish(null)
        val ctx = app ?: return
        val all = synchronized(samples) { ArrayList(samples) }
        val rate = BatteryPlan.drainPerHour(all)
        val lp = lowPowerAll && Settings.state.value.lowPower
        val start = startMs
        if (rate != null && !demo) { // a simulated flight drains like the ground, not a flight
            scope.launch(Dispatchers.IO) { BatteryHistory.add(ctx, BatteryFlight(start, rate, lp)) }
        }
    }

    /** The pilot tapped "Low power?" in the status row. */
    fun acceptOffer(context: Context) {
        _offer.value = false
        Settings.update(context) { it.copy(lowPower = true) }
    }

    private fun tick(ctx: Context) {
        val now = System.currentTimeMillis()
        val r = read(ctx) ?: return
        val all = synchronized(samples) {
            samples.add(BatterySample(now, r.first, r.second))
            if (samples.size > MAX_SAMPLES) samples.removeAt(0)
            ArrayList(samples)
        }
        val p = Settings.state.value
        if (!p.lowPower) lowPowerAll = false
        val left = BatteryPlan.hoursLeft(r.first, BatteryPlan.liveDrain(all, now))
        BatteryWatch.publish(BatteryNow(r.first, r.second, left, p.lowPower))

        BatteryPlan.alertDue(r.first, r.second, said)?.let { at ->
            BatteryPlan.ALERTS.filter { it >= at }.forEach { said.add(it) }
            val text = BatteryPlan.alertText(r.first, left)
            VoiceFeed.post(text)
            Speech.say(text, SpeechPriority.EVENT, "battery")
        }
        val st = FlightRecorder.state.value
        val sunset = if (st.hasFix) BatteryPlan.sunsetMs(st.lat, st.lon, now) else null
        if (BatteryPlan.shouldOffer(left, now, sunset, offered, p.lowPower, r.second) && left != null) {
            offered = true
            _offer.value = true
            val text = BatteryPlan.offerText(left)
            VoiceFeed.post(tr("{0} Tap the battery.", text))
            Speech.say(tr("Battery may run out in {0}.", BatteryPlan.hm(left)), SpeechPriority.EVENT, "battery")
            scope.launch { delay(OFFER_MS); _offer.value = false }
        }
    }

    /** Percent and charging from the sticky broadcast; null when the phone does not say. */
    private fun read(ctx: Context): Pair<Int, Boolean>? = try {
        val i: Intent? = androidx.core.content.ContextCompat.registerReceiver(ctx, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        if (level < 0 || scale <= 0) null
        else (level * 100 / scale) to (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)
    } catch (_: Exception) {
        null
    }

    /** A day of readings at one a minute. */
    private const val MAX_SAMPLES = 24 * 60
    /** How long "Low power?" stays in the status row. */
    private const val OFFER_MS = 3 * 60_000L
}
