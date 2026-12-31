package com.paraglidingatlas.garud.data

import org.json.JSONObject
import java.io.File
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 3, S2: what live tracking cost on one recording: battery % at the start and end and the number of points
 * sent. Written by `LiveFeed` when a recording with tracking on ends (`files/live-last.json`), then moved into the
 * flight's own folder as `live.json` the first time its debrief opens.
 */
data class LiveSession(
    val startMs: Long,
    val endMs: Long,
    val batteryStart: Int?,
    val batteryEnd: Int?,
    val pointsSent: Int
) {
    /** "Live tracking: 112 points sent, battery 86% to 71%". */
    val text: String
        get() {
            val pts = if (pointsSent == 1) tr("1 point sent") else tr("{0} points sent", pointsSent)
            val bat = if (batteryStart != null && batteryEnd != null) tr(", battery {0}% to {1}%", batteryStart, batteryEnd) else ""
            return tr("Live tracking: {0}{1}", pts, bat)
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("start", startMs); put("end", endMs); put("sent", pointsSent)
        batteryStart?.let { put("batStart", it) }
        batteryEnd?.let { put("batEnd", it) }
    }

    /** True when this session is the recording of a flight whose first sample is at [flightStartMs]. */
    fun covers(flightStartMs: Long): Boolean = flightStartMs in (startMs - SLACK_MS)..(endMs + SLACK_MS)

    companion object {
        const val LAST = "live-last.json"
        const val FILE = "live.json"
        private const val SLACK_MS = 60_000L

        fun fromJson(s: String): LiveSession? = try {
            val o = JSONObject(s)
            LiveSession(
                o.getLong("start"), o.getLong("end"),
                if (o.has("batStart")) o.getInt("batStart") else null,
                if (o.has("batEnd")) o.getInt("batEnd") else null,
                o.optInt("sent", 0)
            )
        } catch (_: Exception) {
            null
        }

        /**
         * The session for one flight: its own `live.json`, or the last recording's, which is then moved into the
         * flight's folder. Null when tracking was off for that flight. Files only: call off the main thread.
         */
        fun forFlight(filesDir: File, flightDir: File, flightStartMs: Long): LiveSession? {
            val own = File(flightDir, FILE)
            if (own.exists()) return fromJson(own.readText())
            val last = File(filesDir, LAST)
            if (!last.exists()) return null
            val s = fromJson(last.readText()) ?: return null
            if (!s.covers(flightStartMs) || !flightDir.isDirectory) return null
            own.writeText(s.toJson().toString())
            last.delete()
            return s
        }
    }
}
