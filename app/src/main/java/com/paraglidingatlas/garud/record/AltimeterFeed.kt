package com.paraglidingatlas.garud.record

import android.content.Context
import android.location.Location
import android.os.Build
import com.paraglidingatlas.garud.data.Altimeter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.floor

// Wave 6, 6.4: what the altimeter needs from Android and the network.
@android.annotation.SuppressLint("StaticFieldLeak") // only the application context is kept
object AltimeterFeed {
    @Volatile private var app: Context? = null
    /** Ellipsoid minus sea level per quarter degree; NaN where Android has no model. */
    private val geoids = ConcurrentHashMap<Long, Double>()
    private val pending = ConcurrentHashMap.newKeySet<Long>()
    private val worker by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "garud-geoid").apply { isDaemon = true } } }

    fun install(context: Context) { app = context.applicationContext }

    /**
     * Ellipsoid minus sea level height here, m, from Android's model (Android 14 and later); null while it is being
     * looked up (off the main thread, once per quarter degree) and on older phones. Cheap: called once a fix.
     */
    fun geoid(lat: Double, lon: Double): Double? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        val cell = floor(lat * 4).toLong() * 10_000 + floor(lon * 4).toLong()
        geoids[cell]?.let { return it.takeIf { v -> !v.isNaN() } }
        val ctx = app ?: return null
        if (pending.add(cell)) worker.execute {
            val off = try {
                val loc = Location("garud").apply { latitude = lat; longitude = lon; altitude = 0.0 }
                android.location.altitude.AltitudeConverter().addMslAltitudeToLocation(ctx, loc)
                if (loc.hasMslAltitude()) -loc.mslAltitudeMeters else null
            } catch (_: Exception) { null }
            geoids[cell] = off ?: Double.NaN
            pending.remove(cell)
        }
        return null
    }

    /** "Get QNH here": Open-Meteo's sea level pressure now, hPa, or null without signal. Network: not on the main thread. */
    fun fetchQnh(lat: Double, lon: Double): Double? = try {
        val c = URL(Altimeter.qnhUrl(lat, lon)).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "Garud")
        try {
            if (c.responseCode != 200) null else Altimeter.parseQnh(c.inputStream.bufferedReader().use { it.readText() })
        } finally { c.disconnect() }
    } catch (_: Exception) { null }
}
