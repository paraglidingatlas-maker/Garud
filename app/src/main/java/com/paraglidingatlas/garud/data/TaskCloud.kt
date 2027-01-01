package com.paraglidingatlas.garud.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Sharing a task by a short code, through XContest's open task service (tools.xcontest.org/xctsk), the one XCTrack
 * uses: a meet director reads out a code, every pilot types it. A code is valid for a month. Only the task goes
 * there (points, times), and only when the pilot taps "Share by code"; nothing about the pilot.
 */
object TaskCloud {
    private const val BASE = "https://tools.xcontest.org/api/xctsk"

    /** A code as people type it: letters and digits only, lower case; null when it cannot be one. */
    fun cleanCode(s: String): String? = s.trim().lowercase().filter { it.isLetterOrDigit() && it.code < 128 }.takeIf { it.length in 3..32 }

    sealed interface Loaded {
        data class Ok(val text: String) : Loaded
        /** No task under that code (wrong, or older than a month). */
        data object NotFound : Loaded
        data object Failed : Loaded
    }

    /** The task text stored under [code]. Blocking: call off the main thread. */
    fun load(code: String): Loaded = try {
        val c = (URL("$BASE/load/$code").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 15_000; setRequestProperty("Accept", "application/json")
        }
        try {
            when (val status = c.responseCode) {
                200 -> Loaded.Ok(c.inputStream.use { read(it) })
                404, 400, 410 -> Loaded.NotFound
                else -> if (status in 400..499) Loaded.NotFound else Loaded.Failed
            }
        } finally { c.disconnect() }
    } catch (_: Exception) { Loaded.Failed }

    /** Stores [xctsk] and returns its code; null when it did not work. Blocking: call off the main thread. */
    fun save(xctsk: String): String? = try {
        val c = (URL("$BASE/save").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 15_000; requestMethod = "POST"; doOutput = true
            setRequestProperty("Content-Type", "application/json"); setRequestProperty("Author", "Garud")
        }
        try {
            c.outputStream.use { it.write(xctsk.toByteArray(Charsets.UTF_8)) }
            if (c.responseCode !in 200..299) null
            else codeOf(c.inputStream.use { read(it) })
        } finally { c.disconnect() }
    } catch (_: Exception) { null }

    /** The code in the service's answer, `{"taskCode": "baba", "taskHash": "..."}`. */
    fun codeOf(answer: String): String? = runCatching { JSONObject(answer).optString("taskCode") }.getOrNull()?.let { cleanCode(it) }

    private const val MAX_BYTES = 200_000

    private fun read(input: java.io.InputStream): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < MAX_BYTES) { val k = input.read(buf); if (k < 0) break; out.write(buf, 0, k) }
        return out.toString("UTF-8")
    }
}
