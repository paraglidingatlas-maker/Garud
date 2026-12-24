package com.paraglidingatlas.garud.data

import android.content.Context
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Fictional flights for trying the app without flying. Everything here is invented:
 * a thermal flight over the Kerio Valley, Kenya, with a made-up pilot's heart rate.
 * Demo flights are saved with ids starting "demo-" so they can be told apart and removed.
 */
object DemoFlights {

    const val PREFIX = "demo-"

    /** The invented wind of the simulated flights, m/s the air moves east and north (from the west, about 11 km/h). */
    const val WIND_EAST = 3.0
    const val LAUNCH_LAT = 0.6705
    const val LAUNCH_LON = 35.5160
    const val WIND_NORTH = 0.4

    fun isDemo(id: String) = id.startsWith(PREFIX)

    /** Circling radius of the simulated pilot: 9 m/s round a 24 s turn. */
    val THERMAL_RADIUS = 9.0 * 24 / (2 * PI)
    /** How far off the core the pilot starts circling, metres. */
    const val CORE_START_GAP = 40.0
    /** Width of the core: lift falls to about 60 % at this many metres from the middle. */
    const val CORE_SIGMA = 30.0
    /** Sink of the air round the core, m/s. */
    const val CORE_SINK = 0.5
    /**
     * Turning less by this fraction per metre of gap while heading towards the core moves the circle's centre
     * by about (9 m/s × fraction × 24 s / 4) a circle; ln 2 / 54 halves the gap about every circle.
     */
    private val RECENTRE_PER_M = ln(2.0) / 54

    /** Lift profile of a core, 1 at the middle, at [d] metres off it. */
    fun lift(d: Double) = exp(-d * d / (2 * CORE_SIGMA * CORE_SIGMA))

    /** One second of a simulated flight. */
    class Tick(val sample: Sample, val rrMs: List<Int>)

    private enum class Phase { LAUNCH, GLIDE, THERMAL, FINAL, LANDED }

    /**
     * Produces a plausible flight one second at a time: launch, glides, thermals with
     * circling, a low save if it gets low, a final glide and landing.
     */
    class Generator(seed: Long, private val plannedS: Int) {
        private val rnd = Random(seed)

        private val launchAlt = 2350.0
        private val groundAlt = 1200.0
        private val ceiling = launchAlt + 1300 + rnd.nextDouble() * 600

        private var lat = LAUNCH_LAT
        private var lon = LAUNCH_LON
        private var alt = launchAlt
        private var heading = rnd.nextDouble() * 2 * PI
        private var course = PI / 2 + (rnd.nextDouble() - 0.5)   // roughly east, along the valley rim
        private var turn = 1.0
        private var vario = 0.0
        private var speed = 0.0
        private var hr = 92.0
        private var beatPhase = 0.0
        private var elapsed = 0
        private var phase = Phase.LAUNCH
        private var phaseLeft = 25
        private var climbTarget = 2.0
        private var sinkTarget = -1.3

        // Thermals: a core fixed in the air (so it drifts with the wind over the ground), lift falling off
        // round it as a Gaussian about 60 m wide. The pilot starts circling about 40 m off it and works in,
        // halving the gap about every circle by turning a little less while heading towards the core.
        // The core has its own random numbers, so the rest of each flight's randomness stays as it was.
        private val coreRnd = Random(seed * 31 + 7)
        private var airX = 0.0   // the glider's position in the air, metres east and north of launch
        private var airY = 0.0
        private var coreX = 0.0
        private var coreY = 0.0
        private var coreLift = 0.0

        /** Where the current circle is centred, in the air: [THERMAL_RADIUS] to the side the glider turns. */
        private fun centre(): Pair<Double, Double> =
            airX + turn * THERMAL_RADIUS * cos(heading) to airY - turn * THERMAL_RADIUS * sin(heading)

        private fun gauss() = rnd.nextDouble() * 2 - 1 + rnd.nextDouble() * 2 - 1 + rnd.nextDouble() * 2 - 1

        private fun switchTo(p: Phase) {
            phase = p
            when (p) {
                Phase.GLIDE -> {
                    phaseLeft = 60 + rnd.nextInt(200)
                    sinkTarget = -1.0 - rnd.nextDouble() * 0.7
                    course += (rnd.nextDouble() - 0.5) * 0.6
                }
                Phase.THERMAL -> {
                    phaseLeft = 200 + rnd.nextInt(500)
                    climbTarget = 0.8 + rnd.nextDouble() * 2.8
                    turn = if (rnd.nextBoolean()) 1.0 else -1.0
                    val (cx, cy) = centre()
                    val b = coreRnd.nextDouble() * 2 * PI
                    coreX = cx + CORE_START_GAP * sin(b)
                    coreY = cy + CORE_START_GAP * cos(b)
                    // Strong enough that a well-centred circle climbs a little better than climbTarget.
                    coreLift = (climbTarget + 0.3 + CORE_SINK) / lift(THERMAL_RADIUS)
                }
                Phase.FINAL -> {
                    phaseLeft = Int.MAX_VALUE
                    sinkTarget = -1.4
                }
                else -> {}
            }
        }

        /** The next second of flight, timestamped [tMs]. */
        fun next(tMs: Long): Tick {
            elapsed++
            phaseLeft--

            // Decide what the glider is doing.
            when (phase) {
                Phase.LAUNCH -> if (phaseLeft <= 0) switchTo(Phase.GLIDE)
                Phase.GLIDE -> when {
                    elapsed > plannedS -> switchTo(Phase.FINAL)
                    alt < groundAlt + 450 || phaseLeft <= 0 -> switchTo(Phase.THERMAL)
                }
                Phase.THERMAL -> when {
                    elapsed > plannedS -> switchTo(Phase.FINAL)
                    alt > ceiling || phaseLeft <= 0 -> switchTo(Phase.GLIDE)
                }
                Phase.FINAL -> if (alt <= groundAlt) { alt = groundAlt; switchTo(Phase.LANDED) }
                Phase.LANDED -> {}
            }

            // Climb rate, speed and heading for this second.
            val (targetVario, targetSpeed) = when (phase) {
                Phase.LAUNCH -> -0.6 to 9.5
                Phase.GLIDE -> sinkTarget + 0.5 * sin(elapsed / 17.0) to 11.0
                Phase.THERMAL -> -CORE_SINK + coreLift * lift(hypot(airX - coreX, airY - coreY)) to 9.0
                Phase.FINAL -> sinkTarget to 10.5
                Phase.LANDED -> 0.0 to 0.0
            }
            val noise = if (phase == Phase.LANDED) 0.0 else 0.25 * gauss()
            vario += (targetVario + noise - vario) * 0.35
            speed += (targetSpeed - speed) * 0.25
            heading = if (phase == Phase.THERMAL) heading + turn * 2 * PI / 24 * (1 - recentre())
            else heading + atan2(sin(course - heading), cos(course - heading)) * 0.1
            if (phase != Phase.LANDED) alt = max(groundAlt, alt + vario)

            // Move: own airspeed along the heading plus a westerly wind of about 11 km/h.
            val east = speed * sin(heading) + WIND_EAST
            val north = speed * cos(heading) + WIND_NORTH
            if (phase != Phase.LANDED) {
                airX += speed * sin(heading)
                airY += speed * cos(heading)
                lat += north / 111_320.0
                lon += east / (111_320.0 * cos(Math.toRadians(lat)))
            }

            // The pilot's pulse: resting level, plus effort and stress of each moment.
            val low = alt < groundAlt + 550 && phase == Phase.THERMAL
            val targetHr = 84.0 + (alt - 2000).coerceAtLeast(0.0) / 1000 * 2 + when (phase) {
                Phase.LAUNCH -> 50.0
                Phase.GLIDE -> 6.0
                Phase.THERMAL -> 12.0 + 3 * climbTarget + if (low) 24.0 else 0.0
                Phase.FINAL -> 14.0 + if (alt < groundAlt + 120) 30.0 else 0.0
                Phase.LANDED -> if (elapsed % 600 < 40) 20.0 else 4.0
            }
            hr += (targetHr - hr) * 0.06 + gauss() * 0.6
            val bpm = hr.roundToInt()

            // Beat-to-beat intervals: variability shrinks as stress rises.
            val sd = (42 - (hr - 80) * 0.55).coerceIn(7.0, 40.0)
            val rr = ArrayList<Int>()
            beatPhase += hr / 60.0
            while (beatPhase >= 1.0) {
                beatPhase -= 1.0
                rr.add((60_000 / hr + gauss() * sd / 1.7).roundToInt())
            }

            val sample = Sample(
                t = tMs,
                lat = lat,
                lon = lon,
                gpsAlt = alt + gauss() * 1.5,
                baroAlt = alt - 28,
                // Ground speed, as a GPS reports it, so the wind shows up while circling.
                speed = if (phase == Phase.LANDED) 0f else kotlin.math.hypot(east, north).toFloat(),
                vario = vario.toFloat(),
                hr = bpm
            )
            return Tick(sample, rr)
        }

        /**
         * How much less to turn this second, 0 to 0.7: only while heading towards the core, more the further
         * off it. Turning less moves the circle's centre forward, so the gap closes by about half a circle.
         */
        private fun recentre(): Double {
            val (cx, cy) = centre()
            val dx = coreX - cx; val dy = coreY - cy
            val gap = hypot(dx, dy)
            if (gap < 0.5) return 0.0
            val towards = (sin(heading) * dx + cos(heading) * dy) / gap
            return (gap * RECENTRE_PER_M).coerceAtMost(0.7) * towards.coerceAtLeast(0.0)
        }

        val landed get() = phase == Phase.LANDED

        /** What the simulation is doing this second, for checking the event detector against it. */
        val phaseName: String get() = phase.name
    }

    /** Builds a whole flight starting at [startMs]. */
    fun build(seed: Long, startMs: Long, plannedS: Int): Pair<List<Sample>, List<RrInterval>> {
        val gen = Generator(seed, plannedS)
        val samples = ArrayList<Sample>()
        val rr = ArrayList<RrInterval>()
        var t = startMs
        var afterLanding = 0
        while (afterLanding < 30 && samples.size < 6 * 3600) {
            val tick = gen.next(t)
            samples.add(tick.sample)
            tick.rrMs.forEach { rr.add(RrInterval(t, it)) }
            if (gen.landed) afterLanding++
            t += 1000
        }
        return samples to rr
    }

    /** Adds three fictional flights to the logbook, dated over the past few weeks. */
    fun addSamples(context: Context) {
        val plans = listOf(
            Triple(3, 6000, 11L),   // days ago, planned seconds aloft, seed
            Triple(11, 3300, 23L),
            Triple(26, 8100, 37L)
        )
        for ((daysAgo, seconds, seed) in plans) {
            val cal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, -daysAgo)
                set(Calendar.HOUR_OF_DAY, 11)
                set(Calendar.MINUTE, 20 + seed.toInt())
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val (built, rr) = build(seed, cal.timeInMillis, seconds)
            // Wave 7, 7.5 and 7.6: invented motion with collapse-like moments (and big ears on the first), marked sample.
            val (samples, accel) = DemoMotion.invent(built, seed, collapses = if (seed == 37L) 2 else 1, bigEars = seed == 11L)
            FlightStore.save(context, samples, rr, demo = true, extras = FlightExtras(events = EventDetector.run(samples), accel = accel))
        }
    }

    fun removeSamples(context: Context) = FlightStore.deleteDemos(context)
}
