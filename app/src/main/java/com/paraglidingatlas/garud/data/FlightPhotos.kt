package com.paraglidingatlas.garud.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max

/*
 * Step 10: photos on the track. The pilot picks photos after the flight; each is placed where the glider was at
 * the moment the photo was taken (the time the camera wrote into the picture). A smaller copy is kept in the
 * flight's folder under photos/, so it stays when the original is deleted from the gallery. The copies are not in
 * the backup zip or the cloud copy (those take only the known flight files), and go when the flight is deleted.
 */
data class FlightPhoto(val file: String, val tMs: Long)

/** The time a camera wrote into a picture, as UTC ms. Pure, for tests. */
object PhotoTime {
    /**
     * [dateTime] is EXIF's "2027:01:04 12:41:07"; [offset] its "+01:00" when the camera wrote one, else the
     * picture is taken to be in [zone] (the phone's own: right unless the pilot has travelled on since).
     */
    fun parse(dateTime: String?, offset: String?, zone: TimeZone): Long? {
        val m = Regex("""^(\d{4}):(\d{2}):(\d{2}) (\d{2}):(\d{2}):(\d{2})""").find(dateTime?.trim() ?: return null) ?: return null
        val (y, mo, d, h, mi, s) = m.destructured
        if (y.toInt() < 1990) return null
        val tz = offset?.trim()?.let { o -> Regex("""^[+-]\d{2}:\d{2}$""").find(o)?.let { TimeZone.getTimeZone("GMT$o") } } ?: zone
        val cal = java.util.Calendar.getInstance(tz)
        cal.isLenient = false
        return try {
            cal.clear(); cal.set(y.toInt(), mo.toInt() - 1, d.toInt(), h.toInt(), mi.toInt(), s.toInt())
            cal.timeInMillis
        } catch (_: Exception) { null }
    }
}

/** Where on the track a photo belongs. Pure, for tests. */
object PhotoPlace {
    /** Photos from up to this long before the first fix or after the last still count (the launch, the landing field). */
    const val SLACK_MS = 10 * 60_000L

    /** The sample nearest in time, or null when the photo was not taken during the flight. Samples are in time order. */
    fun at(samples: List<Sample>, tMs: Long, slackMs: Long = SLACK_MS): Sample? {
        if (samples.isEmpty()) return null
        if (tMs < samples.first().t - slackMs || tMs > samples.last().t + slackMs) return null
        var lo = 0; var hi = samples.size - 1
        while (lo < hi) { val mid = (lo + hi) / 2; if (samples[mid].t < tMs) lo = mid + 1 else hi = mid }
        return if (lo > 0 && abs(samples[lo - 1].t - tMs) <= abs(samples[lo].t - tMs)) samples[lo - 1] else samples[lo]
    }
}

object FlightPhotos {
    const val DIR = "photos"
    private const val INDEX = "photos.json"
    const val MAX = 40
    private const val LONG_SIDE = 1600

    class Added(val added: Int, val outside: Int, val noTime: Int, val full: Boolean)

    private fun folder(flightDir: File) = File(flightDir, DIR)

    fun file(flightDir: File, p: FlightPhoto) = File(folder(flightDir), p.file)

    fun list(flightDir: File): List<FlightPhoto> = try {
        val a = JSONArray(File(folder(flightDir), INDEX).readText())
        (0 until a.length()).mapNotNull { i ->
            a.optJSONObject(i)?.let { o -> o.optString("file").takeIf { it.matches(Regex("^p[0-9]{1,16}\\.jpg$")) }?.let { FlightPhoto(it, o.optLong("t_ms")) } }
        }.filter { file(flightDir, it).exists() }.sortedBy { it.tMs }
    } catch (_: Exception) { emptyList() }

    private fun save(flightDir: File, list: List<FlightPhoto>) {
        val a = JSONArray()
        list.sortedBy { it.tMs }.forEach { a.put(JSONObject().put("file", it.file).put("t_ms", it.tMs)) }
        val f = File(folder(flightDir).apply { mkdirs() }, INDEX)
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(a.toString())
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    fun remove(flightDir: File, p: FlightPhoto) {
        file(flightDir, p).delete()
        save(flightDir, list(flightDir).filter { it.file != p.file })
    }

    /**
     * Copies the picked (or, step 22, found) pictures that were taken during the flight into its folder. Slow (reads and shrinks each
     * picture): never on the main thread.
     */
    fun add(context: Context, flightDir: File, uris: List<Uri>, samples: List<Sample>, hints: Map<Uri, Long> = emptyMap()): Added {
        val have = list(flightDir).toMutableList()
        var added = 0; var outside = 0; var noTime = 0; var full = false
        for (uri in uris) {
            if (have.size >= MAX) { full = true; break }
            val exif = try { context.contentResolver.openInputStream(uri)?.use { android.media.ExifInterface(it) } } catch (_: Exception) { null }
            val stamp = exif?.getAttribute(android.media.ExifInterface.TAG_DATETIME_ORIGINAL) ?: exif?.getAttribute(android.media.ExifInterface.TAG_DATETIME)
            val offset = exif?.getAttribute("OffsetTimeOriginal") ?: exif?.getAttribute("OffsetTime")
            // Step 22: the gallery's own time for the picture ([hints]) stands in when the camera wrote no offset.
            val t = (if (offset != null) PhotoTime.parse(stamp, offset, TimeZone.getDefault()) else null)
                ?: hints[uri] ?: PhotoTime.parse(stamp, null, TimeZone.getDefault())
            if (t == null) { noTime++; continue }
            if (PhotoPlace.at(samples, t) == null) { outside++; continue }
            if (have.any { it.tMs == t }) continue // the same picture picked again
            val name = "p$t.jpg"
            val ok = try {
                val bmp = shrink(context, uri, exif?.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) ?: 1)
                if (bmp == null) false else {
                    File(folder(flightDir).apply { mkdirs() }, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                    bmp.recycle(); true
                }
            } catch (_: Exception) { false } catch (_: OutOfMemoryError) { false }
            if (!ok) { noTime++; continue }
            have += FlightPhoto(name, t); added++
        }
        if (added > 0) save(flightDir, have)
        return Added(added, outside, noTime, full)
    }

    /** The picture at most [longSide] px on its long side, turned upright. */
    fun shrink(context: Context, uri: Uri, orientation: Int, longSide: Int = LONG_SIDE): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= longSide) sample *= 2
        val raw = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val scale = longSide.toFloat() / max(raw.width, raw.height)
        val m = Matrix()
        if (scale < 1f) m.postScale(scale, scale)
        when (orientation) { 3 -> m.postRotate(180f); 6 -> m.postRotate(90f); 8 -> m.postRotate(270f) }
        if (m.isIdentity) return raw
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also { if (it != raw) raw.recycle() }
    }

    /** A small copy for the strip of thumbnails. */
    fun thumb(f: File, px: Int): Bitmap? = try {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, b)
        var s = 1
        while (max(b.outWidth, b.outHeight) / (s * 2) >= px) s *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
}
