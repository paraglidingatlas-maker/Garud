package com.paraglidingatlas.garud.record

import android.content.Context
import android.location.Location
import android.os.Build
import com.paraglidingatlas.garud.data.Altimeter
import com.paraglidingatlas.garud.data.GeoidCache
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import com.paraglidingatlas.garud.l10n.tr

// Wave 6, 6.4: what the altimeter needs from Android and the network.
@android.annotation.SuppressLint("StaticFieldLeak") // only the application context is kept
object AltimeterFeed {
    @Volatile private var app: Context? = null
    private val worker by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "garud-geoid").apply { isDaemon = true } } }

    fun install(context: Context) { app = context.applicationContext }

    /** Review fix: a new cell's lookup gives the last known geoid, not null (no height jump at a cell crossing). */
    private val cache = GeoidCache(lookup = { lat, lon ->
        val ctx = app
        if (ctx == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) null else {
            val loc = Location("garud").apply { latitude = lat; longitude = lon; altitude = 0.0 }
            android.location.altitude.AltitudeConverter().addMslAltitudeToLocation(ctx, loc)
            if (loc.hasMslAltitude()) -loc.mslAltitudeMeters else null
        }
    }, execute = { worker.execute(it) })

    /**
     * Ellipsoid minus sea level height here, m, from Android's model (Android 14 and later); the last known value while
     * a new quarter degree is looked up (off the main thread), null before the first and on older phones. Cheap:
     * called once a fix.
     */
    fun geoid(lat: Double, lon: Double): Double? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        if (app == null) return null
        return cache.get(lat, lon)
    }

    /** Review fix: geoid values looked up on the ground, by quarter degree (NaN: no value there). */
    private val ground = java.util.concurrent.ConcurrentHashMap<Long, Double>()

    /**
     * Review fix: the geoid here, m, looked up now and kept by quarter degree, for the logbook and game's terrain test
     * after a flight. Blocking: never on the main thread, never in the air. Null on phones before Android 14.
     */
    fun geoidNow(lat: Double, lon: Double): Double? {
        val ctx = app
        if (ctx == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        val cell = kotlin.math.floor(lat * 4).toLong() * 10_000 + kotlin.math.floor(lon * 4).toLong()
        val v = ground.getOrPut(cell) {
            try {
                val loc = Location("garud").apply { latitude = lat; longitude = lon; altitude = 0.0 }
                android.location.altitude.AltitudeConverter().addMslAltitudeToLocation(ctx, loc)
                if (loc.hasMslAltitude()) -loc.mslAltitudeMeters else Double.NaN
            } catch (_: Exception) { Double.NaN }
        }
        return v.takeIf { !it.isNaN() }
    }

    /** "Get QNH here": Open-Meteo's sea level pressure now, hPa, or null without signal. Network: not on the main thread. */
    fun fetchQnh(lat: Double, lon: Double): Double? = try {
        val c = URL(Altimeter.qnhUrl(lat, lon)).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", tr("Garud"))
        try {
            if (c.responseCode != 200) null else Altimeter.parseQnh(c.inputStream.bufferedReader().use { it.readText() })
        } finally { c.disconnect() }
    } catch (_: Exception) { null }
}
