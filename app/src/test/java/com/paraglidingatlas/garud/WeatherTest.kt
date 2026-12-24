package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Weather
import com.paraglidingatlas.garud.data.WeatherDay
import com.paraglidingatlas.garud.data.WeatherFlyable
import com.paraglidingatlas.garud.data.WeatherHour
import com.paraglidingatlas.garud.data.WeatherLevel
import com.paraglidingatlas.garud.data.WeatherPlace
import com.paraglidingatlas.garud.data.WeatherThermals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherTest {
    private fun res(name: String) = javaClass.getResource("/weather/$name")!!.readText()
    private val kerio by lazy { Weather.parse(res("openmeteo-kerio.json")) }
    private val oslo by lazy { Weather.parse(res("openmeteo-oslo.json")) }

    private fun hour(
        time: String = "2026-12-24T13:00", wind: Double? = 10.0, gust: Double? = 15.0, rain: Double? = 0.0,
        blh: Double? = 1500.0, cape: Double? = 0.0, levels: List<WeatherLevel> = emptyList()
    ) = WeatherHour(time, wind, 180.0, gust, levels, 25.0, 10.0, cape, blh, 0.0, rain, 0.0)

    @Test
    fun parsesASavedOpenMeteoResponse() {
        assertEquals(72, kerio.hours.size)
        assertEquals(1066.0, kerio.elevationM, 0.1)
        assertEquals("Africa/Nairobi", kerio.timezone)
        assertEquals(10800, kerio.utcOffsetS)
        assertEquals(3, kerio.days.size)
        assertEquals("06:34", kerio.days[0].sunrise)
        assertEquals("18:39", kerio.days[0].sunset)
        val noon = kerio.hours[12]
        assertEquals("2026-12-24T12:00", noon.time)
        assertEquals(12, noon.hour)
        assertEquals("2026-12-24", noon.date)
        assertEquals(6.5, noon.windKmh!!, 1e-9)
        assertEquals(22.3, noon.gustKmh!!, 1e-9)
        assertEquals(3, noon.levels.size)
        assertEquals(787.0, noon.levels.first { it.hPa == 925 }.heightM, 1e-9)
        assertEquals(31.6, noon.levels.first { it.hPa == 700 }.speedKmh, 1e-9)
        assertEquals(listOf("2026-12-24", "2026-12-25", "2026-12-26"), kerio.dates)
        assertEquals(9.0, oslo.elevationM, 0.1)
    }

    @Test
    fun cloudBaseFromTemperatureAndDewPoint() {
        assertEquals(1250.0, Weather.cloudBaseAgl(20.0, 10.0), 1e-9)
        assertEquals(0.0, Weather.cloudBaseAgl(5.0, 6.0), 1e-9)
        // Kerio noon: 32.2 and 12.5 degrees, above a 1066 m site.
        assertEquals(1066.0 + 125 * (32.2 - 12.5), Weather.cloudBaseMsl(kerio.hours[12], 1066.0)!!, 0.01)
        assertNull(Weather.cloudBaseMsl(hour().copy(dewPointC = null), 0.0))
    }

    @Test
    fun flyableLabels() {
        assertEquals(WeatherFlyable.FLYABLE, Weather.flyable(hour()))
        assertEquals(WeatherFlyable.WINDY, Weather.flyable(hour(wind = 20.0)))
        assertEquals(WeatherFlyable.GUSTY, Weather.flyable(hour(gust = 25.0)))
        assertEquals(WeatherFlyable.RAIN, Weather.flyable(hour(wind = 30.0, rain = 30.0)))
        assertEquals(WeatherFlyable.FLYABLE, Weather.flyable(hour(wind = null, gust = null, rain = null)))
        // Oslo at noon on 24 Dec: 63% chance of rain.
        assertEquals(WeatherFlyable.RAIN, Weather.flyable(oslo.hours[12]))
        assertTrue(WeatherFlyable.entries.none { it.label.contains("safe", ignoreCase = true) })
    }

    @Test
    fun thermalGuess() {
        val day = WeatherDay("2026-12-24", "06:30", "18:40")
        assertEquals(WeatherThermals.NONE, Weather.thermals(hour(blh = 400.0), day))
        assertEquals(WeatherThermals.WEAK, Weather.thermals(hour(blh = 900.0), day))
        assertEquals(WeatherThermals.MODERATE, Weather.thermals(hour(blh = 1500.0), day))
        assertEquals(WeatherThermals.STRONG, Weather.thermals(hour(blh = 1500.0, cape = 400.0), day))
        assertEquals(WeatherThermals.STRONG, Weather.thermals(hour(blh = 2500.0), day))
        assertEquals(WeatherThermals.NONE, Weather.thermals(hour(time = "2026-12-24T21:00", blh = 2500.0), day))
        assertEquals(WeatherThermals.STRONG, Weather.thermals(kerio.hours[12], kerio.days[0]))
        assertEquals(WeatherThermals.NONE, Weather.thermals(oslo.hours[12], oslo.days[0]))
    }

    @Test
    fun heightLevelsAboveTheGround() {
        val noon = kerio.hours[12]
        // 925 hPa (787 m) is under the 1066 m ground at Kerio and is left out.
        assertEquals(listOf(850, 700), Weather.levelsAbove(noon, 1066.0).map { it.hPa })
        assertEquals(850, Weather.levelNear(noon, 1500.0, 1066.0)!!.hPa)
        assertEquals(700, Weather.levelNear(noon, 3000.0, 1066.0)!!.hPa)
        assertNull(Weather.levelNear(noon, 800.0, 1066.0))
        // Oslo sits at 9 m: all three levels, lowest first.
        assertEquals(listOf(925, 850, 700), Weather.levelsAbove(oslo.hours[12], 9.0).map { it.hPa })
        assertEquals(925, Weather.levelNear(oslo.hours[12], 800.0, 9.0)!!.hPa)
    }

    @Test
    fun bestWindowIsTheLongestRunOfGoodHours() {
        val day = WeatherDay("2026-12-24", "06:00", "19:00")
        val hours = (0..23).map { h ->
            val t = String.format("2026-12-24T%02d:00", h)
            when (h) { in 10..12 -> hour(t); 13 -> hour(t, wind = 25.0); in 14..17 -> hour(t); else -> hour(t, blh = 100.0) }
        }
        val f = kerio.copy(hours = hours, days = listOf(day))
        assertEquals(14 to 18, Weather.bestWindow(f, "2026-12-24"))
        assertNull(Weather.bestWindow(f.copy(hours = hours.map { it.copy(rainProbPct = 80.0) }), "2026-12-24"))
    }

    @Test
    fun localTimeAndHourLookup() {
        // 09:30 UTC is 12:30 in Nairobi.
        val ms = java.time.Instant.parse("2026-12-24T09:30:00Z").toEpochMilli()
        assertEquals("2026-12-24T12", Weather.localNow(kerio, ms))
        assertEquals("2026-12-24T12:00", Weather.hourAt(kerio, "2026-12-24T12")!!.time)
        assertNotNull(Weather.hourAt(kerio, "2026-12-23T22"))
        assertNull(Weather.hourAt(kerio, "2027-01-01T00"))
    }

    @Test
    fun staleAndRefreshAges() {
        val now = 1_800_000_000_000L
        assertFalse(Weather.needsRefresh(now - 30 * 60_000, now))
        assertTrue(Weather.needsRefresh(now - 61 * 60_000, now))
        assertFalse(Weather.isStale(now - 23 * 3_600_000L, now))
        assertTrue(Weather.isStale(now - 25 * 3_600_000L, now))
        assertEquals("just now", Weather.ageText(now - 30_000, now))
        assertEquals("25 min old", Weather.ageText(now - 25 * 60_000, now))
        assertEquals("3 h old", Weather.ageText(now - 3 * 3_600_000L, now))
        assertEquals("2 days old", Weather.ageText(now - 50 * 3_600_000L, now))
    }

    @Test
    fun requestAndCacheKey() {
        val u = Weather.url(0.66, 35.6)
        assertTrue(u.startsWith("https://api.open-meteo.com/v1/forecast?latitude=0.6600&longitude=35.6000"))
        listOf("wind_gusts_10m", "geopotential_height_850hPa", "boundary_layer_height", "timezone=auto", "forecast_days=3", "daily=sunrise,sunset")
            .forEach { assertTrue(it, u.contains(it)) }
        assertEquals("0.66_35.60", WeatherPlace("Kerio", 0.6612, 35.6049).key)
        assertEquals(com.paraglidingatlas.garud.ui.Screen.Weather, com.paraglidingatlas.garud.ui.Screen.parse("weather"))
    }
}
