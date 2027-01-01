package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/*
 * Step 7 (1 Jan 2027): rain radar from RainViewer as a see-through layer over Garud's maps. The owner has their
 * permission; the credit is shown on the map. RainViewer first says which pictures exist (one every ten minutes
 * for the past two hours), then serves each as map tiles up to zoom 7; closer in, the map stretches that picture,
 * so a rain cell is coarse: about a kilometre a dot.
 */
object RainRadar {
    const val CREDIT = "Rain radar: RainViewer"
    const val MAX_ZOOM = 7
    const val INDEX = "https://api.rainviewer.com/public/weather-maps.json"
    /** The list of pictures is asked for again after this. */
    const val REFRESH_MS = 5 * 60_000L

    /** One radar picture: when it was taken (Unix seconds) and where its tiles are. */
    data class Frame(val timeS: Long, val base: String) {
        /** Colour scheme 2 (blue to red), smoothed, snow shown. */
        fun url(z: Int, x: Int, y: Int): String = "$base/256/$z/$x/$y/2/1_1.png"
        fun ageMin(nowMs: Long): Long = (nowMs / 1000 - timeS) / 60
    }

    /** The newest picture in RainViewer's list, or null when the list has none. */
    fun latest(body: String): Frame? {
        val o = JSONObject(body)
        val host = o.optString("host").trimEnd('/')
        val past = o.optJSONObject("radar")?.optJSONArray("past") ?: return null
        var best: Frame? = null
        for (i in 0 until past.length()) {
            val f = past.optJSONObject(i) ?: continue
            val t = f.optLong("time"); val p = f.optString("path")
            if (t <= 0 || p.isEmpty() || !host.startsWith("https://")) continue
            if (best == null || t > best.timeS) best = Frame(t, host + p)
        }
        return best
    }

    private val _frame = MutableStateFlow<Frame?>(null)
    val frame: StateFlow<Frame?> = _frame
    @Volatile private var triedMs = 0L

    /** Asks for the newest picture when the last answer is older than [REFRESH_MS]. Blocking; errors are kept quiet. */
    fun refresh(@Suppress("UNUSED_PARAMETER") c: Context?, nowMs: Long = System.currentTimeMillis()) {
        if (nowMs - triedMs < REFRESH_MS) return
        triedMs = nowMs
        try {
            val conn = URL(INDEX).openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "Garud")
            try {
                if (conn.responseCode == 200) latest(conn.inputStream.bufferedReader().use { it.readText() })?.let { _frame.value = it }
            } finally { conn.disconnect() }
        } catch (_: Exception) {}
    }
}
