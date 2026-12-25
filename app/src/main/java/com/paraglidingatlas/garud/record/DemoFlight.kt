package com.paraglidingatlas.garud.record

import android.content.Context
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.FlightStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * A simulated flight played in real time through the same recorder a real flight uses,
 * so the live screen, saving and debrief all behave as they would in the air.
 * No GPS, barometer or strap is touched.
 */
object DemoFlight {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    /** Wave 5, R4: [armed] starts it armed: the pilot stands on launch for [GROUND_S] s, then takes off. */
    fun start(context: Context, armed: Boolean = false) {
        if (FlightRecorder.state.value.recording) return
        val app = context.applicationContext
        // Wave 5, R4: the simulated flight drives an armed recording the way the service does.
        FlightRecorder.onArm = { sig ->
            scope.launch {
                when (sig) {
                    is ArmSignal.Began -> {
                        VarioSound.start()
                        Speech.start(app)
                        sig.takeOff?.let { delay(1000); FlightRecorder.announce(it) }
                    }
                    ArmSignal.AutoStop -> stop(app)
                    ArmSignal.TimedOut -> stop(app)
                    ArmSignal.Rearmed -> { VarioSound.stop(); Speech.stop() } // Wave 5 fix: not a flight, armed again
                }
            }
        }
        FlightRecorder.start(hasBarometer = true, demo = true, armed = armed,
            autoStop = armed && com.paraglidingatlas.garud.data.Settings.state.value.autoStop)
        if (!armed) {
            VarioSound.start()
            Speech.start(context)
        }
        val gen = DemoFlights.Generator(seed = System.currentTimeMillis(), plannedS = 3600)
        job = scope.launch {
            delay(2500) // a moment of "Waiting for GPS", as on a real start
            var ground = if (armed) GROUND_S else 0
            var i = 0
            while (isActive) {
                val now = System.currentTimeMillis()
                // Armed: standing on launch until the time is up or "Start now" was tapped.
                if (ground > 0 && !FlightRecorder.state.value.armed) ground = 0
                val (s, rrMs) = if (ground > 0) { ground--; com.paraglidingatlas.garud.data.Armed.demoGround(now, i++) }
                    else gen.next(now).let { it.sample to it.rrMs }
                FlightRecorder.onBaro(s.baroAlt ?: s.gpsAlt, s.vario.toDouble())
                FlightRecorder.onHeartRate(s.hr ?: 0, rrMs)
                FlightRecorder.onLocation(now, s.lat, s.lon, s.gpsAlt, s.speed)
                FlightRecorder.tick(now, gpsOn = true) // Wave 5, R3 and R4
                delay(1000)
            }
        }
    }

    /** Seconds on launch before the armed simulated flight takes off. */
    private const val GROUND_S = 40

    /** Ends the simulation and saves it to the logbook as a sample flight. */
    fun stop(context: Context) {
        job?.cancel()
        job = null
        VarioSound.stop()
        Speech.stop()
        val rec = FlightRecorder.stop()
        val task = com.paraglidingatlas.garud.data.TaskStore.takeForFlight() // Wave 4, I4-task
        FlightRecorder.onStrapLost()
        if (rec.armed || rec.samples.size < 2) return // Wave 5, R4: disarmed before take-off: nothing to save
        val app = context.applicationContext
        scope.launch(Dispatchers.IO) {
            FlightRecorder.lastSavedId.value = FlightStore.save(app, rec.samples, rec.rr, demo = true, extras = rec.extras, task = task,
                tour = com.paraglidingatlas.garud.data.TourTags.current(app)) // G0, E5
        }
    }
}
