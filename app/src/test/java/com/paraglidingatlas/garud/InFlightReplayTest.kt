package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.ArmStep
import com.paraglidingatlas.garud.data.Armed
import com.paraglidingatlas.garud.data.AutoPage
import com.paraglidingatlas.garud.data.EventDetector
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightImport
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.Glide
import com.paraglidingatlas.garud.data.IgcRead
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.ThermalSpot
import com.paraglidingatlas.garud.data.ThermalSpots
import com.paraglidingatlas.garud.data.Wind
import com.paraglidingatlas.garud.data.WindEstimator
import com.paraglidingatlas.garud.record.Callouts
import com.paraglidingatlas.garud.record.VoiceFix
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/**
 * Replays a whole flight library, a fix at a time, through what runs live in the air (the event detector, the wind
 * estimator, the armed recording, the thermal marks, the glide numbers, the page switch and the call-outs), and
 * measures each against what the whole track shows afterwards. Skipped unless GARUD_LIBRARY_ZIP names a zip of IGC
 * files with a fix a second (tools/demo/build_demo.py from a private library; nothing of it is in this repository).
 * Prints lines starting RPL; one line per flight goes to GARUD_REPLAY_OUT when set. docs/research/inflight-replay.md.
 *
 * The live feed is causal: ground speed from the last 3 s of positions (a phone's GPS gives it directly), the climb
 * through the recorder's filter. The reference is not: it looks both ways along the finished track.
 */
class InFlightReplayTest {

    /** A piece of the track, by index. */
    private class Seg(val a: Int, val b: Int)

    /** What the finished track shows. */
    private class Truth(val s: List<Sample>) {
        val n = s.size
        val alt = DoubleArray(n) { s[it].baroAlt ?: s[it].gpsAlt }
        val x = DoubleArray(n); val y = DoubleArray(n)
        /** Heading, unwrapped, degrees. */
        val head = DoubleArray(n)
        val takeOff: Int
        val landing: Int
        val startsInAir: Boolean
        val endsOnGround: Boolean
        /** Every run of circling, and those that gained height. */
        val circling: List<Seg>
        val thermals: List<Seg>

        init {
            val k = cos(Math.toRadians(s[0].lat)) * 111_320.0
            for (i in 0 until n) { x[i] = (s[i].lon - s[0].lon) * k; y[i] = (s[i].lat - s[0].lat) * 111_320.0 }
            var last = Double.NaN
            for (i in 0 until n) {
                val a = maxOf(0, i - 2); val b = minOf(n - 1, i + 2)
                val dx = x[b] - x[a]; val dy = y[b] - y[a]
                if (hypot(dx, dy) > 6.0) {
                    val h = Math.toDegrees(Math.atan2(dx, dy))
                    last = if (last.isNaN()) h else last + WindEstimator.angleDiff(last, h)
                }
                head[i] = if (last.isNaN()) 0.0 else last
            }
            // Circling: 240 degrees or more of turn, one way, in the 30 s around the fix.
            val circ = BooleanArray(n) { i -> i >= 15 && i < n - 15 && abs(head[i + 15] - head[i - 15]) >= 240.0 }
            val runs = ArrayList<Seg>()
            var i = 0
            while (i < n) {
                if (!circ[i]) { i++; continue }
                var j = i
                while (j + 1 < n && circ[j + 1]) j++
                if (runs.isNotEmpty() && s[i].t - s[runs.last().b].t < 15_000) runs[runs.size - 1] = Seg(runs.last().a, j) else runs += Seg(i, j)
                i = j + 1
            }
            circling = runs.filter { s[it.b].t - s[it.a].t >= 30_000 }
            thermals = circling.filter { alt[it.b] - alt[it.a] >= 30.0 }

            var to = 0
            for (j in 0 until n - 30) {
                val fast = (j..j + 20).sumOf { s[it].speed.toDouble() } / 21 > 4.0
                val far = hypot(x[minOf(n - 1, j + 60)] - x[j], y[minOf(n - 1, j + 60)] - y[j]) > 200 ||
                    abs(alt[minOf(n - 1, j + 60)] - alt[j]) > 20
                val lifted = abs(alt[j + 30] - alt[j]) > 20 && (j..j + 30).sumOf { s[it].speed.toDouble() } / 31 > 2.0
                if (fast && far && s[j].speed > 3f || lifted) { to = j; break }
            }
            while (to > 0 && s[to - 1].speed > 1.5f) to--
            takeOff = to
            startsInAir = to < 5
            // Landing: the first minute after take-off spent within 20 m and 6 m of height (no glider in the air does
            // that); in a file that stops before such a minute, the last fix clearly moving.
            var land = -1
            var i2 = to + 30
            while (i2 + 60 < n && land < 0) {
                var lo = alt[i2]; var hi = alt[i2]; var still = true
                var j = i2
                while (j <= i2 + 60 && still) {
                    lo = minOf(lo, alt[j]); hi = maxOf(hi, alt[j])
                    if (hypot(x[j] - x[i2], y[j] - y[i2]) > 20 || hi - lo > 6) still = false
                    j += 3
                }
                if (still) land = i2 else i2++
            }
            endsOnGround = land >= 0
            landing = if (land >= 0) land else (n - 1 downTo 0).firstOrNull { s[it].speed > 2.2f || abs(s[it].vario) > 1f } ?: (n - 1)
        }

        /** The wind from the drift of whole circles in [g]: east, north, m/s; null with fewer than two circles. */
        fun drift(g: Seg): DoubleArray? {
            val es = ArrayList<Double>(); val ns = ArrayList<Double>()
            var from = g.a
            for (i in g.a..g.b) if (abs(head[i] - head[from]) >= 360.0) {
                val dt = (s[i].t - s[from].t) / 1000.0
                if (dt > 5) { es += (x[i] - x[from]) / dt; ns += (y[i] - y[from]) / dt }
                from = i
            }
            if (es.size < 2) return null
            return doubleArrayOf(es.sorted()[es.size / 2], ns.sorted()[ns.size / 2])
        }

        fun indexAt(t: Long): Int {
            var lo = 0; var hi = n - 1
            while (lo < hi) { val m = (lo + hi) / 2; if (s[m].t < t) lo = m + 1 else hi = m }
            return lo
        }
    }

    private class LiveThermal(val inT: Long, val inTold: Long, var outT: Long = Long.MAX_VALUE, var outTold: Long = Long.MAX_VALUE, var gain: Double = 0.0)

    private class Stat(val name: String) {
        val v = ArrayList<Double>()
        operator fun plusAssign(d: Double) { v += d }
        fun q(p: Double): Double { val s = v.sorted(); return if (s.isEmpty()) Double.NaN else s[((s.size - 1) * p).toInt()] }
        override fun toString() = "RPL %-34s n=%5d  p10 %7.1f  median %7.1f  p90 %7.1f  max %8.1f".format(name, v.size, q(0.1), q(0.5), q(0.9), v.maxOrNull() ?: Double.NaN)
    }

    @Test fun theLibraryReplayedThroughTheInFlightLogic() {
        val zip = System.getenv("GARUD_LIBRARY_ZIP")?.let { File(it) }
        assumeTrue("GARUD_LIBRARY_ZIP not set", zip != null && zip.exists())
        val out = System.getenv("GARUD_REPLAY_OUT")?.let { File(it) }
        val rows = ArrayList<String>()
        rows += "file,hours,inAir,toLateS,toToldS,inventedTo,falseLanding,landLateS,landToldS,truthThermals,missed,liveThermals,invented,rearm,earlyStop,winds,windJumps,says,pageSwitches"

        val toLate = Stat("take-off placed late, s"); val toTold = Stat("take-off told late, s")
        val landLate = Stat("landing placed late, s"); val landTold = Stat("landing told late, s")
        val thIn = Stat("thermal told late, s"); val thInGain = Stat("height gained before told, m")
        val thPlaced = Stat("thermal start placed late, s"); val thOut = Stat("thermal end told late, s")
        val thGain = Stat("gain: live minus reference, m")
        val windErr = Stat("wind off the circles' drift, m/s"); val windDir = Stat("wind direction off, deg (>2 m/s)")
        val windJump = Stat("wind change between circles, m/s")
        val glideErr = Stat("glide: arrival guessed high, m/km"); val glideTrim = Stat("same, at the start of a glide")
        val finalErr = Stat("final glide: arrival guess, m"); val says = Stat("spoken lines an hour")
        val pages = Stat("page switches an hour"); val saysBurst = Stat("most lines in one minute")
        var flights = 0; var hours = 0.0
        var noTakeOff = 0; var inventedTo = 0; var falseLanding = 0; var noLanding = 0; var groundEnds = 0
        var truthTh = 0; var missed = 0; var liveTh = 0; var invented = 0; var negative = 0; var split = 0
        var truthBig = 0; var missedBig = 0; var smallLive = 0
        val circShare = Stat("share of a live thermal spent circling")
        val hit = IntArray(3); var hitOf = 0
        val glideAbs = Stat("glide: off either way, m/km"); val glideTrimOnly = Stat("glide with the trim sink: high, m/km")
        val glideTrimAbs = Stat("glide with the trim sink: off, m/km"); val glideHalfAbs = Stat("glide, half and half: off, m/km")
        val glideNoWindAbs = Stat("glide without the wind: off, m/km")
        val lossReal = Stat("glide: height lost, m/km"); val lossGuess = Stat("glide: height loss guessed, m/km")
        var rearms = 0; var earlyStops = 0; var stops = 0; var neverBegan = 0
        var winds = 0; var thermalsWithDrift = 0; var thermalsNoWind = 0; var bigJumps = 0
        val sayKeys = HashMap<String, Int>()
        val worst = ArrayList<String>()

        ZipInputStream(zip!!.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (!e.name.lowercase().endsWith(".igc")) continue
                val text = String(z.readBytes(), Charsets.ISO_8859_1)
                val raw = FlightImport.withoutJumps(FlightImport.inOrder(IgcRead.samples(text)))
                if (raw.size < 300) continue
                val step = (1 until raw.size).map { raw[it].t - raw[it - 1].t }.sorted()[raw.size / 2]
                if (step > 1_500) continue
                val whole = FlightImport.derive(raw)
                val tr = Truth(whole)
                // The live feed: the same heights and climb (the filter is causal), speed from the last 3 s only.
                val feed = whole.mapIndexed { i, p ->
                    val a = whole[maxOf(0, i - 3)]
                    val dt = (p.t - a.t) / 1000.0
                    p.copy(speed = if (dt > 0 && dt <= 10) (Stats.haversine(a.lat, a.lon, p.lat, p.lon) / dt).toFloat() else 0f)
                }
                flights++
                val h = (whole[tr.landing].t - whole[tr.takeOff].t) / 3_600_000.0
                hours += h

                val det = EventDetector(); val est = WindEstimator(); val arm = Armed(whole[0].t, autoStop = true)
                val call = Callouts(); val prefs = Prefs(voice = true, voiceEveryMin = 5, sayWind = true)
                var track: Double? = null
                val events = ArrayList<Pair<Long, FlightEvent>>() // told at, event
                val live = ArrayList<LiveThermal>()
                val windLog = ArrayList<Wind>()
                var spots = emptyList<ThermalSpot>()
                val spotLog = ArrayList<ThermalSpot>()
                var rearm = 0; var stopAt: Long? = null; var began = false
                var sayN = 0; val sayTimes = ArrayList<Long>()
                var page = 0; var cameFrom: Int? = null; var switches = 0; var lastCircle = 0L
                val speeds = ArrayDeque<Float>(); val climbs = ArrayDeque<Float>(); val tracks = ArrayDeque<Float?>()
                val glideAt = HashMap<Int, Pair<Double, Double>>() // index to airspeed, sink
                val windAt = arrayOfNulls<Wind>(feed.size)

                for (i in feed.indices) {
                    val s = feed[i]
                    if (i > 0 && Stats.haversine(feed[i - 1].lat, feed[i - 1].lon, s.lat, s.lon) > 2.0)
                        track = WindEstimator.bearing(feed[i - 1].lat, feed[i - 1].lon, s.lat, s.lon)
                    val w = est.add(s.t, s.speed.toDouble(), track)
                    if (w != null && w.atMs != windLog.lastOrNull()?.atMs) windLog += w
                    windAt[i] = w
                    val found = det.add(s, track)
                    for (ev in found) {
                        events += s.t to ev
                        when (ev) {
                            is FlightEvent.ThermalEntered -> live += LiveThermal(ev.t, s.t)
                            is FlightEvent.ThermalLeft -> live.lastOrNull()?.let { it.outT = ev.t; it.outTold = s.t; it.gain = ev.gainM }
                            else -> {}
                        }
                        if (ev is FlightEvent.ThermalLeft) {
                            val from = ev.t - ev.durationS * 1000
                            val inIt = feed.subList(maxOf(0, i - 1800), i + 1).filter { it.t in from..ev.t }
                            if (inIt.isNotEmpty()) {
                                val sp = ThermalSpot(ev.t, inIt.sumOf { it.lat } / inIt.size, inIt.sumOf { it.lon } / inIt.size, ev.avgClimb, ev.gainM, w?.east ?: 0.0, w?.north ?: 0.0)
                                val before = spots
                                spots = ThermalSpots.add(spots, sp)
                                if (spots !== before) spotLog += sp
                            }
                        }
                        for (say in call.onEvent(ev, prefs).say) { sayN++; sayTimes += s.t; sayKeys.merge(say.key, 1, Int::plus) }
                    }
                    for (say in call.onFix(VoiceFix(s.t, s.lat, s.lon, tr.alt[i], s.vario, s.speed, track?.toFloat(), w, det.phase), null, prefs).say) {
                        sayN++; sayTimes += s.t; sayKeys.merge(say.key, 1, Int::plus)
                    }
                    when (arm.onFix(s, found)) {
                        ArmStep.BEGIN -> began = true
                        ArmStep.REARM -> rearm++
                        ArmStep.STOP -> if (stopAt == null) stopAt = s.t
                        else -> {}
                    }
                    // The page switch as the in-flight screen does it: Thermal on circling, back 20 s after the last circle.
                    if (det.phase == FlightPhase.CLIMBING) {
                        lastCircle = s.t
                        AutoPage.onClimb(page, PAGES)?.let { cameFrom = page; page = it; switches++ }
                    } else if (page == THERMAL && s.t - lastCircle >= AutoPage.GLIDE_AFTER_MS) {
                        AutoPage.onGlide(page, PAGES, cameFrom)?.let { page = it; switches++ }
                    }
                    speeds.addLast(s.speed); climbs.addLast(s.vario); tracks.addLast(track?.toFloat())
                    if (speeds.size > 30) { speeds.removeFirst(); climbs.removeFirst(); tracks.removeFirst() }
                    if (i % 30 == 0) glideAt[i] = Glide.airspeed(speeds.toList(), tracks.toList(), w) to Glide.planningSink(climbs.toList()).first
                }

                // 1. Take-off and landing.
                val tos = events.filter { it.second is FlightEvent.TakeOff }
                val lands = events.filter { it.second is FlightEvent.Landing }
                val toT = whole[tr.takeOff].t; val landT = whole[tr.landing].t
                val firstTo = tos.firstOrNull()
                var late = Double.NaN; var told = Double.NaN
                if (firstTo == null) noTakeOff++ else {
                    late = (firstTo.second.t - toT) / 1000.0; told = (firstTo.first - toT) / 1000.0
                    if (!tr.startsInAir) { toLate += late; toTold += told }
                }
                val inv = tos.count { it.second.t < toT - 60_000 }
                for (x in tos.filter { it.second.t < toT - 60_000 }) {
                    val k = tr.indexAt(x.first)
                    println("RPL early %s told %d s before: speed last 10 s %.1f, height now %.0f, 30 s ago %.0f, 60 s on %.0f, moved in next 60 s %.0f m, baro %s".format(e.name.takeLast(19),
                        (toT - x.first) / 1000, feed.subList(maxOf(0, k - 10), k + 1).map { it.speed }.average(), tr.alt[k], tr.alt[maxOf(0, k - 30)], tr.alt[minOf(tr.n - 1, k + 60)],
                        hypot(tr.x[minOf(tr.n - 1, k + 60)] - tr.x[k], tr.y[minOf(tr.n - 1, k + 60)] - tr.y[k]), feed[k].baroAlt != null))
                }
                inventedTo += inv
                val falseL = lands.count { it.second.t < landT - 120_000 && it.second.t > toT }
                falseLanding += falseL
                var lLate = Double.NaN; var lTold = Double.NaN
                if (tr.endsOnGround) {
                    groundEnds++
                    val l = lands.lastOrNull { it.second.t >= landT - 120_000 }
                    if (l == null) noLanding++ else {
                        lLate = (l.second.t - landT) / 1000.0; lTold = (l.first - landT) / 1000.0
                        landLate += lLate; landTold += lTold
                    }
                }

                // 2. Thermals.
                fun overlap(a0: Long, a1: Long, b0: Long, b1: Long) = (minOf(a1, b1) - maxOf(a0, b0)).coerceAtLeast(0)
                val endT = whole.last().t
                var miss = 0
                for (g in tr.thermals) {
                    val a = whole[g.a].t; val b = whole[g.b].t
                    val gain = tr.alt[g.b] - tr.alt[g.a]
                    val hits = live.filter { overlap(a, b, it.inT, minOf(it.outT, endT)) >= (b - a) * 0.3 || overlap(a, b, it.inT, minOf(it.outT, endT)) >= 30_000 }
                    truthTh++; if (gain >= 100) truthBig++
                    if (hits.isEmpty()) { miss++; if (gain >= 100) missedBig++; continue }
                    if (hits.size > 1) split++
                    val first = hits.first()
                    thIn += (first.inTold - a) / 1000.0
                    thPlaced += (first.inT - a) / 1000.0
                    thInGain += tr.alt[tr.indexAt(first.inTold)] - tr.alt[g.a]
                    if (hits.last().outTold != Long.MAX_VALUE) thOut += (hits.last().outTold - b) / 1000.0
                    thGain += hits.sumOf { it.gain } - gain
                }
                missed += miss
                var inventedHere = 0
                for (l in live) {
                    liveTh++
                    val b = minOf(l.outT, endT)
                    val ia = maxOf(0, tr.indexAt(l.inTold) - 45); val ib = tr.indexAt(b)
                    val turned = (ia..ib).maxOf { tr.head[it] } - (ia..ib).minOf { tr.head[it] }
                    if (turned < 270.0) inventedHere++
                    if (l.outT != Long.MAX_VALUE && l.gain < 30) smallLive++
                    val circ = tr.circling.sumOf { overlap(l.inT, b, whole[it.a].t, whole[it.b].t) }
                    if (b > l.inT) circShare += circ.toDouble() / (b - l.inT)
                    if (l.outT != Long.MAX_VALUE && l.gain < 0) negative++
                }
                invented += inventedHere

                // 3. Wind against the drift of whole circles.
                winds += windLog.size
                var jumps = 0
                windLog.zipWithNext().forEach { (p, q) ->
                    if (q.atMs - p.atMs < 180_000) {
                        val d = hypot(q.east - p.east, q.north - p.north)
                        windJump += d
                        if (d > 3.0) jumps++
                    }
                }
                bigJumps += jumps
                for (g in tr.circling) {
                    val d = tr.drift(g) ?: continue
                    thermalsWithDrift++
                    val w = windAt[g.b]
                    if (w == null || w.atMs < whole[g.a].t) { thermalsNoWind++; continue }
                    windErr += hypot(w.east - d[0], w.north - d[1])
                    if (hypot(d[0], d[1]) > 2.0) {
                        val ref = (Math.toDegrees(Math.atan2(d[0], d[1])) + 180 + 360) % 360
                        windDir += abs(WindEstimator.angleDiff(ref, w.fromDeg))
                    }
                }

                // 2b. The thermal marks: does moving them with the wind bring them nearer the next climb there?
                for (sp in spotLog) {
                    if (hypot(sp.windEast, sp.windNorth) < 2.0) continue
                    val later = tr.thermals.filter { whole[it.a].t - sp.t in 180_000..ThermalSpots.MAX_AGE_MS }
                    if (later.isEmpty()) continue
                    hitOf++
                    for ((k, f) in doubleArrayOf(0.0, 0.5, 1.0).withIndex()) {
                        if (later.any { g ->
                                val at = moved(sp, f, whole[g.a].t)
                                Stats.haversine(at[0], at[1], whole[g.a].lat, whole[g.a].lon) < 300 }) hit[k]++
                    }
                }
                // 4. Glide: the height guessed for a point the glider then flew to, against the height it had there.
                val inCircle = BooleanArray(whole.size); for (g in tr.circling) for (j in g.a..g.b) inCircle[j] = true
                for ((i, as_) in glideAt) {
                    if (i < tr.takeOff + 60 || i + 240 > tr.landing) continue
                    val j = i + 240
                    if ((i - 30..j).any { inCircle[it] }) continue
                    val dist = hypot(tr.x[j] - tr.x[i], tr.y[j] - tr.y[i])
                    if (dist < 1_500) continue
                    val leg = Glide.leg(whole[i].lat, whole[i].lon, tr.alt[i], whole[j].lat, whole[j].lon, 0.0, as_.first, as_.second, windAt[i])
                    val arr = leg.arrivalM ?: continue
                    glideErr += (arr - tr.alt[j]) / (dist / 1000.0)
                    lossReal += (tr.alt[i] - tr.alt[j]) / (dist / 1000.0); lossGuess += (tr.alt[i] - arr) / (dist / 1000.0)
                    glideAbs += abs(arr - tr.alt[j]) / (dist / 1000.0)
                    Glide.leg(whole[i].lat, whole[i].lon, tr.alt[i], whole[j].lat, whole[j].lon, 0.0, as_.first, Glide.TRIM_SINK, windAt[i]).arrivalM?.let {
                        glideTrimOnly += (it - tr.alt[j]) / (dist / 1000.0); glideTrimAbs += abs(it - tr.alt[j]) / (dist / 1000.0) }
                    Glide.leg(whole[i].lat, whole[i].lon, tr.alt[i], whole[j].lat, whole[j].lon, 0.0, as_.first, (Glide.TRIM_SINK + as_.second) / 2, windAt[i]).arrivalM?.let {
                        glideHalfAbs += abs(it - tr.alt[j]) / (dist / 1000.0) }
                    Glide.leg(whole[i].lat, whole[i].lon, tr.alt[i], whole[j].lat, whole[j].lon, 0.0, as_.first, as_.second, null).arrivalM?.let {
                        glideNoWindAbs += abs(it - tr.alt[j]) / (dist / 1000.0) }
                }
                // The same asked in the last seconds of a thermal, when the sink planned with is the wing's trim sink.
                for (g in tr.thermals) {
                    val i = (g.b / 30) * 30; val j = g.b + 240
                    val a = glideAt[i] ?: continue
                    if (j > tr.landing || (g.b + 20..j).any { inCircle[it] }) continue
                    val dist = hypot(tr.x[j] - tr.x[i], tr.y[j] - tr.y[i])
                    if (dist < 1_500) continue
                    val arr = Glide.leg(whole[i].lat, whole[i].lon, tr.alt[i], whole[j].lat, whole[j].lon, 0.0, a.first, a.second, windAt[i]).arrivalM ?: continue
                    glideTrim += (arr - tr.alt[j]) / (dist / 1000.0)
                }
                // The final glide, asked 2 km or more from the landing, with nothing but gliding in between.
                run {
                    val l = tr.landing
                    val i = (l - 60 downTo tr.takeOff + 60).firstOrNull { it % 30 == 0 && hypot(tr.x[l] - tr.x[it], tr.y[l] - tr.y[it]) >= 2_000 } ?: return@run
                    if ((i..l).any { inCircle[it] } || l - i > 900) return@run
                    if ((i until l).sumOf { hypot(tr.x[it + 1] - tr.x[it], tr.y[it + 1] - tr.y[it]) } > 1.15 * hypot(tr.x[l] - tr.x[i], tr.y[l] - tr.y[i])) return@run
                    val a = glideAt[i] ?: return@run
                    Glide.leg(whole[i].lat, whole[i].lon, tr.alt[i], whole[l].lat, whole[l].lon, tr.alt[l], a.first, a.second, windAt[i]).arrivalM?.let { finalErr += it }
                }

                // 5. The armed recording: a real flight dropped as a ride, or stopped before it was over.
                if (!began) neverBegan++
                rearms += rearm
                val early = stopAt != null && stopAt!! < landT - 60_000
                if (stopAt != null) stops++
                if (early) earlyStops++

                // 6. Call-outs and page switches.
                if (h > 0.25) {
                    says += sayN / h; pages += switches / h
                    saysBurst += (sayTimes.maxOfOrNull { t -> sayTimes.count { it in t until t + 60_000 } } ?: 0).toDouble()
                }

                rows += listOf(e.name.substringAfterLast('/'), "%.2f".format(h), tr.startsInAir, "%.0f".format(late), "%.0f".format(told), inv, falseL,
                    "%.0f".format(lLate), "%.0f".format(lTold), tr.thermals.size, miss, live.size, inventedHere, rearm, early, windLog.size, jumps, sayN, switches).joinToString(",")
                if (falseL > 0 || rearm > 0 || early || inv > 0 || firstTo == null) worst += rows.last()
            }
        }

        println("RPL flights $flights, hours %.0f".format(hours))
        println("RPL take-off: none found $noTakeOff, invented (over a minute early) $inventedTo; landings found in the air $falseLanding")
        println("RPL landing: files that go on after landing $groundEnds, of them no landing found $noLanding")
        println(toLate); println(toTold); println(landLate); println(landTold)
        println("RPL thermals in the tracks (30 m or more) $truthTh, missed $missed; of 100 m or more $truthBig, missed $missedBig; found in pieces $split")
        println("RPL thermals said live $liveTh, under 270 degrees turned $invented, under 30 m gained $smallLive, ended with a loss $negative")
        println(circShare)
        println("RPL marks (wind over 2 m/s) $hitOf: a later climb within 300 m of the mark left still ${hit[0]}, moved half ${hit[1]}, moved ${hit[2]}")
        println(lossReal); println(lossGuess); println(glideAbs); println(glideTrimOnly); println(glideTrimAbs); println(glideHalfAbs); println(glideNoWindAbs)
        println(thIn); println(thPlaced); println(thInGain); println(thOut); println(thGain)
        println("RPL wind: estimates $winds, circlings with a drift $thermalsWithDrift, of them no estimate by the end $thermalsNoWind, changes over 3 m/s $bigJumps")
        println(windErr); println(windDir); println(windJump)
        println(glideErr); println(glideTrim); println(finalErr)
        println("RPL armed: never began $neverBegan, dropped as a ride $rearms, stopped by itself $stops, of them before the landing $earlyStops")
        println(says); println(saysBurst); println(pages)
        println("RPL lines by kind: " + sayKeys.entries.sortedByDescending { it.value }.joinToString { "${it.key} ${it.value}" })
        worst.take(40).forEach { println("RPL ! $it") }
        out?.writeText(rows.joinToString("\n"))
        assertTrue("no flights read", flights > 0)
    }

    /** A mark moved on with its wind by the share [f] of the time since, at most 4 km (as the app did until chat 41). */
    private fun moved(s: ThermalSpot, f: Double, nowMs: Long): DoubleArray {
        val secs = (nowMs - s.t).coerceAtLeast(0) / 1000.0 * f
        var e = s.windEast * secs; var n = s.windNorth * secs
        val d = hypot(e, n)
        if (d > 4_000) { e *= 4_000 / d; n *= 4_000 / d }
        return doubleArrayOf(s.lat + n / 111_320.0, s.lon + e / (111_320.0 * cos(Math.toRadians(s.lat)).coerceAtLeast(0.01)))
    }

    private companion object {
        val THERMAL = com.paraglidingatlas.garud.data.FlightPage.THERMAL.code
        val PAGES = com.paraglidingatlas.garud.data.FlightPage.entries.map { it.code }
    }
}
