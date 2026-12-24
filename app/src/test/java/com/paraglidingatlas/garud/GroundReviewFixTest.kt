package com.paraglidingatlas.garud

// Fixes from the cold review on the ground (Waves 6 and 7, Agents D, E, F).

import com.paraglidingatlas.garud.data.AccelPeak
import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.Collapses
import com.paraglidingatlas.garud.data.ConfidenceTrend
import com.paraglidingatlas.garud.data.Currency
import com.paraglidingatlas.garud.data.FeelDirection
import com.paraglidingatlas.garud.data.FeelMetric
import com.paraglidingatlas.garud.data.FlightFeel
import com.paraglidingatlas.garud.data.FlyableSaved
import com.paraglidingatlas.garud.data.FlyableStore
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.LimitKind
import com.paraglidingatlas.garud.data.Limits
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.ManoeuvreType
import com.paraglidingatlas.garud.data.Manoeuvres
import com.paraglidingatlas.garud.data.Motion
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.ReadinessCheck
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.data.WeatherDay
import com.paraglidingatlas.garud.data.WeatherForecast
import com.paraglidingatlas.garud.data.WeatherHour
import com.paraglidingatlas.garud.data.WeatherLevel
import com.paraglidingatlas.garud.data.WeatherThermals
import com.paraglidingatlas.garud.data.Wing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class GroundReviewFixTest {
    private val utc = TimeZone.getTimeZone("UTC")

    // ---------- go or no-go: missing values, the 1500 m level, rain 0% ----------

    private val day = WeatherDay("2026-12-24", "06:30", "18:40")
    private val b = PersonalLimits.defaults(Cert.EN_B)

    private fun hour(
        h: Int = 12, wind: Double? = 10.0, gust: Double? = 14.0, blh: Double? = 1500.0, temp: Double? = 20.0,
        dew: Double? = 10.0, rain: Double? = 0.0, levels: List<WeatherLevel> = listOf(
            WeatherLevel(850, 1520.0, 15.0, 270.0), WeatherLevel(700, 3100.0, 25.0, 270.0)
        )
    ) = WeatherHour(String.format("2026-12-24T%02d:00", h), wind, 270.0, gust, levels, temp, dew, 0.0, blh, 0.0, rain, 0.0)

    @Test fun anyMissingValueMakesTheHourAtBestCloseWithAReason() {
        assertEquals(Verdict.GO, GoNoGo.judge(hour(), day, 1000.0, b).verdict)
        val noGust = GoNoGo.judge(hour(gust = null), day, 1000.0, b)
        assertEquals(Verdict.CLOSE, noGust.verdict)
        assertEquals(listOf("Gusts: no forecast"), noGust.reasons.map { GoNoGo.text(it) })
        val noBase = GoNoGo.judge(hour(temp = null), day, 1000.0, b)
        assertEquals(Verdict.CLOSE, noBase.verdict)
        assertEquals("Cloud base: no forecast", GoNoGo.text(noBase.reasons.single()))
        assertEquals(Verdict.CLOSE, GoNoGo.judge(hour(dew = null), day, 1000.0, b).verdict)
        assertEquals("Rain chance: no forecast", GoNoGo.text(GoNoGo.judge(hour(rain = null), day, 1000.0, b).reasons.single()))
        // A broken limit still wins over a missing value.
        assertEquals(Verdict.NOGO, GoNoGo.judge(hour(wind = 30.0, rain = null), day, 1000.0, b).verdict)
    }

    @Test fun noBoundaryLayerIsMissingThermalsNotNone() {
        val v = GoNoGo.judge(hour(blh = null), day, 1000.0, b)
        assertNull(v.values[LimitKind.THERMALS])
        assertEquals(Verdict.CLOSE, v.verdict)
        assertEquals("Thermals: no forecast", GoNoGo.text(v.reasons.single()))
        // At night there are no thermals to miss.
        val night = GoNoGo.judge(hour(h = 21, blh = null), day, 1000.0, b)
        assertEquals(WeatherThermals.NONE.ordinal.toDouble(), night.values[LimitKind.THERMALS]!!, 1e-9)
        assertEquals(Verdict.GO, night.verdict)
    }

    @Test fun hoursWithMissingValuesAreNeverTheGreenWindow() {
        val hours = (9..18).map { hour(h = it, gust = if (it in 11..14) null else 14.0) }
        val f = WeatherForecast(0.0, 0.0, 1000.0, "", 0, hours, listOf(day))
        val p = GoNoGo.day(f, "2026-12-24", 1000.0, b)
        // 15:00 to 19:00 is the longest green run; the hours without gusts are yellow.
        assertEquals(15, p.best!!.startHour)
        assertEquals(Verdict.GO, p.best!!.verdict)
        assertTrue(p.hours.filter { it.hour in 11..14 }.all { it.verdict == Verdict.CLOSE })
    }

    @Test fun windAloftIsTheLevelNearest1500mWithItsRealHeight() {
        val v = GoNoGo.judge(hour(levels = listOf(WeatherLevel(850, 1520.0, 32.0, 270.0), WeatherLevel(700, 3100.0, 50.0, 270.0))), day, 1000.0, b)
        assertEquals(1520.0, v.aloftM!!, 1e-9)
        assertEquals(32.0, v.values[LimitKind.WIND_ALOFT]!!, 1e-9)
        assertEquals("Wind at 1 520 m 32 km/h, your limit 25", GoNoGo.text(v.reasons.first { it.kind == LimitKind.WIND_ALOFT }))
    }

    @Test fun aHighTakeOffWithOnly700hPaAboveHasNoWindAloftNotAFalseRed() {
        // At 1450 m the 850 hPa level (1520 m) is under ground + 100; 700 hPa (3100 m) is too far from 1500 m.
        val levels = listOf(WeatherLevel(850, 1520.0, 15.0, 270.0), WeatherLevel(700, 3100.0, 60.0, 270.0))
        val v = GoNoGo.judge(hour(levels = levels), day, 1450.0, b)
        assertNull(v.aloftM)
        assertNull(v.values[LimitKind.WIND_ALOFT])
        assertEquals(Verdict.CLOSE, v.verdict)
        assertEquals("Wind at 1500 m: no forecast", GoNoGo.text(v.reasons.single()))
    }

    @Test fun rainLimitOfZeroLetsADryHourBeGreen() {
        val dry = Limits(b.values + (LimitKind.RAIN to 0.0))
        assertEquals(Verdict.GO, GoNoGo.judge(hour(rain = 0.0), day, 1000.0, dry).verdict)
        assertEquals(Verdict.NOGO, GoNoGo.judge(hour(rain = 5.0), day, 1000.0, dry).verdict)
        assertEquals(Verdict.GO, GoNoGo.against(LimitKind.RAIN, 0.0, 0.0))
    }

    // ---------- currency: calendar days ----------

    private val rush = Wing("Ozone", "Rush 6", "", Cert.EN_B, generic = false)
    private fun at(iso: String) = java.time.Instant.parse(iso).toEpochMilli()
    private fun entry(startMs: Long) = LogbookEntry("f$startMs", startMs, 3600, 10f, 2000, null, "Iten", "Ozone Rush 6", "", false, false, 0.67, 35.5)

    @Test fun daysSinceCountsCalendarDays() {
        val now = at("2026-12-24T08:00:00Z")
        val c = Currency.check(listOf(entry(at("2026-12-23T19:00:00Z"))), now, rush, 50.0, null, zone = utc)
        assertEquals(1, c.daysSinceLast)
        assertTrue(c.summary, c.summary.startsWith("Last flight yesterday"))
        assertEquals(1, Currency.calendarDays(at("2026-12-23T23:59:00Z"), at("2026-12-24T00:01:00Z"), utc))
        assertEquals(0, Currency.calendarDays(at("2026-12-24T00:01:00Z"), at("2026-12-24T23:59:00Z"), utc))
        // In Nairobi (UTC+3) 22:00 UTC on the 23rd is already the 24th: today.
        assertEquals(0, Currency.calendarDays(at("2026-12-23T22:00:00Z"), at("2026-12-24T08:00:00Z"), TimeZone.getTimeZone("Africa/Nairobi")))
    }

    // ---------- flyable for you: throttle only after a failure ----------

    @Test fun aNewPlaceIsFetchedRightAfterAGoodDownload() {
        val now = at("2026-12-24T08:00:00Z")
        val saved = FlyableSaved(now - 5 * 60_000, mapOf("a" to GoNoGo.sample("2026-12-24")))
        assertTrue(FlyableStore.shouldFetch(saved, listOf("a", "b"), now))
        assertFalse(FlyableStore.shouldFetch(saved, listOf("a"), now))
        assertFalse(FlyableStore.shouldFetch(saved, listOf("a", "b"), now, lastFailMs = now - 5 * 60_000))
        assertTrue(FlyableStore.shouldFetch(saved, listOf("a", "b"), now, lastFailMs = now - 61 * 60_000))
    }

    // ---------- confidence: launch pulse over resting ----------

    private val oct1 = at("2026-10-01T10:00:00Z")
    private val dayMs = 86_400_000L

    @Test fun launchPulseIsReadOverTheRestingPulse() {
        // Launch pulse up 12 bpm, but the resting pulse rose just as much: no more nerves.
        val feels = (0 until 7).map { FlightFeel("f$it", oct1 + it * 7 * dayMs, null, 120.0 + 2 * it, null, "", restingHr = 55.0 + 2 * it) }
        val t = ConfidenceTrend.trend(feels, FeelMetric.LAUNCH_PULSE, utc)!!
        assertTrue(t.overResting)
        assertEquals(FeelDirection.STEADY, t.direction)
        assertEquals("Pulse at launch over resting steady since October", t.text)
        // Without resting pulses the raw pulse is used, as before.
        val raw = ConfidenceTrend.trend(feels.map { it.copy(restingHr = null) }, FeelMetric.LAUNCH_PULSE, utc)!!
        assertFalse(raw.overResting)
        assertEquals(FeelDirection.UP, raw.direction)
        assertTrue(ConfidenceTrend.CONFOUNDERS.contains("altitude") && ConfidenceTrend.CONFOUNDERS.contains("cold"))
    }

    @Test fun restingPulseIsThatMorningsCheckElseSettings() {
        val flight = at("2026-12-24T11:00:00Z")
        val checks = listOf(
            ReadinessCheck(at("2026-12-24T07:00:00Z"), pulse = 52),
            ReadinessCheck(at("2026-12-24T08:00:00Z"), pulse = 70, sampleBody = true),
            ReadinessCheck(at("2026-12-23T07:00:00Z"), pulse = 49)
        )
        assertEquals(52.0, ConfidenceTrend.restingFor(flight, checks, 60, utc)!!, 1e-9)
        assertEquals(60.0, ConfidenceTrend.restingFor(at("2026-12-25T11:00:00Z"), checks, 60, utc)!!, 1e-9)
        assertNull(ConfidenceTrend.restingFor(at("2026-12-25T11:00:00Z"), checks, null, utc))
    }

    // ---------- manoeuvres and collapses at one fix every 2 s ----------

    private data class Sec(val turn: Double = 0.0, val speed: Double = 10.0, val vario: Double = -1.1,
                           val hi: Double = 1.05, val lo: Double = 0.95, val hr: Int? = 100)

    private val t0 = 1_766_400_000_000L

    /** Samples every [every] seconds (2: low-power mode) and accelerometer peaks every second, from [secs]. */
    private fun fly(secs: List<Sec>, every: Int): Pair<List<Sample>, List<AccelPeak>> {
        var lat = 0.67; var lon = 35.5; var alt = 2500.0; var h = 90.0
        val s = ArrayList<Sample>(); val a = ArrayList<AccelPeak>()
        secs.forEachIndexed { i, x ->
            h += x.turn
            lat += cos(Math.toRadians(h)) * x.speed / 111_320.0
            lon += sin(Math.toRadians(h)) * x.speed / (111_320.0 * cos(Math.toRadians(lat)))
            alt += x.vario
            val t = t0 + i * 1000L
            if (i % every == 0) s += Sample(t, lat, lon, alt, alt, x.speed.toFloat(), x.vario.toFloat(), x.hr)
            a += AccelPeak(t, x.hi.toFloat(), x.lo.toFloat())
        }
        return s to a
    }

    private fun motion(secs: List<Sec>, every: Int = 2) = fly(secs, every).let { (s, a) -> Motion.of(s, a) }
    private fun glide(n: Int) = List(n) { Sec() }
    private fun spiral(n: Int) = List(n) { Sec(turn = 90.0, speed = 16.0, vario = -13.0, hi = 2.6, lo = 2.2, hr = 130) }

    @Test fun motionKeepsEveryAccelerometerSecondBetweenSamples() {
        val secs = glide(10).toMutableList()
        secs[5] = Sec(hi = 2.4, lo = 0.2) // an odd second: no sample of its own at 2 s
        val m = motion(secs)
        assertEquals(2.0, m.stepS, 1e-9)
        assertEquals(5, m.size)
        assertEquals(2.4, m.peakG[3], 1e-6) // the sample at 6 s covers 5 s and 6 s
        assertEquals(0.2, m.minG[3], 1e-6)
        assertEquals(1.05, m.peakG[2], 1e-6)
        assertEquals(1.0, motion(secs, every = 1).stepS, 1e-9)
        assertEquals(5, m.count(10)); assertEquals(10, motion(secs, every = 1).count(10))
    }

    @Test fun spiralAndBigEarsAreTimedInSecondsAt2s() {
        val sg = Manoeuvres.suggest(motion(glide(60) + spiral(15) + glide(60)))
        assertEquals(listOf(ManoeuvreType.SPIRAL), sg.map { it.type })
        assertTrue(sg[0].why, sg[0].why.contains("for 16 s"))
        assertTrue(Manoeuvres.suggest(motion(glide(60) + spiral(7) + glide(60))).isEmpty())
        val rnd = Random(4)
        val ears = List(30) { Sec(vario = -3.4 + (rnd.nextDouble() - 0.5) * 0.4, speed = 9.0) }
        assertEquals(listOf(ManoeuvreType.BIG_EARS), Manoeuvres.suggest(motion(glide(60) + ears + glide(60))).map { it.type })
        val short = List(12) { Sec(vario = -3.4, speed = 9.0) }
        assertTrue(Manoeuvres.suggest(motion(glide(60) + short + glide(60))).isEmpty())
    }

    @Test fun reserveDescentIsTimedInSecondsAt2s() {
        val event = listOf(Sec(turn = 70.0, vario = -9.0, hi = 2.8, lo = 0.2), Sec(turn = 60.0, vario = -9.0, hi = 2.0, lo = 0.5))
        val down = List(40) { Sec(speed = 2.5, vario = -5.2, hi = 1.1, lo = 0.9) }
        assertEquals(ManoeuvreType.RESERVE, Manoeuvres.suggest(motion(glide(60) + event + down)).single().type)
        // 20 s of it is too short for a reserve, at either spacing.
        val shortDown = List(20) { Sec(speed = 2.5, vario = -5.2, hi = 1.1, lo = 0.9) }
        assertTrue(Manoeuvres.suggest(motion(glide(60) + event + shortDown + glide(60))).isEmpty())
    }

    /** An unloading, a surge, a turn out and back, and a sink spike, on a straight glide. */
    private fun collapse() = listOf(
        Sec(vario = -4.5, hi = 1.1, lo = 0.25, hr = 100),
        Sec(turn = 45.0, vario = -3.5, hi = 1.9, lo = 0.6, hr = 108),
        Sec(turn = 45.0, vario = -2.5, hi = 1.4, lo = 0.8, hr = 116),
        Sec(turn = -45.0, vario = -1.5, hi = 1.2, lo = 0.9, hr = 120),
        Sec(turn = -45.0, vario = -1.2, hi = 1.1, lo = 0.9, hr = 122)
    )

    @Test fun anUnloadingInAnOddSecondIsFoundAt2s() {
        // The unloading falls at 61 s, between the samples at 60 s and 62 s.
        val (s, a) = fly(glide(61) + collapse() + glide(60), 2)
        val m = Collapses.find(s, a).moments.single()
        assertEquals(s[31].t, m.tMs)
        assertEquals(0.25, m.lowestG, 1e-3)
        assertTrue(m.surge)
    }

    @Test fun twoMomentsFourteenSecondsApartAreTwoAt2s() {
        val (s, a) = fly(glide(61) + collapse() + glide(9) + collapse() + glide(60), 2)
        assertEquals(2, Collapses.find(s, a).moments.size)
        // Closer than the 10 s merge window they are one.
        val (s2, a2) = fly(glide(61) + collapse() + glide(1) + collapse() + glide(60), 2)
        assertEquals(1, Collapses.find(s2, a2).moments.size)
    }
}
