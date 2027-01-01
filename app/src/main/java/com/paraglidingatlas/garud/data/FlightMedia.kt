package com.paraglidingatlas.garud.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/*
 * Step 22: photos and videos join the flight by themselves. With the pilot's leave to read the phone's gallery,
 * Garud looks there for pictures and videos taken between take-off and landing, also those from the phone's own
 * camera. Photos are kept as step 10 keeps them (a smaller copy in the flight's folder). A video is too large to
 * copy: the flight keeps a link to it in the gallery, so it goes when the pilot deletes it there. Nothing of this
 * leaves the phone: not in the backup zip, the cloud copy or the web flight page.
 */
data class GalleryItem(val uri: String, val video: Boolean, val tMs: Long, val durationMs: Long = 0)

data class FlightVideo(val uri: String, val tMs: Long, val durationMs: Long)

/** What of the gallery belongs to a flight. Pure, for tests. */
object MediaMatch {
    /**
     * The moment a gallery entry stands for, or null when it should be left alone. [takenMs] is the time the camera
     * wrote; without one only the camera folder counts (by the file's own time), so a picture that arrived in a
     * chat during the flight is not taken for one shot in the air. Screenshots never count.
     */
    fun time(path: String?, takenMs: Long?, modifiedMs: Long?): Long? {
        val p = path?.lowercase() ?: ""
        if (p.contains("screenshot") || p.contains("screen_recording") || p.contains("screen recording")) return null
        if (takenMs != null && takenMs > 0) return takenMs
        val camera = p.startsWith("dcim/") || p.contains("/dcim/")
        return if (camera && modifiedMs != null && modifiedMs > 0) modifiedMs else null
    }

    /**
     * Whether it was shot during the flight. A phone may file a video under its start or its end, so a video may
     * end up to its own length after the last fix.
     */
    fun during(firstMs: Long, lastMs: Long, item: GalleryItem, slackMs: Long = PhotoPlace.SLACK_MS): Boolean =
        item.tMs >= firstMs - slackMs && item.tMs <= lastMs + slackMs + (if (item.video) item.durationMs.coerceIn(0, 3_600_000L) else 0)

    /** At most [max] of them, spread evenly over the flight rather than the first ones. In time order. */
    fun <T> spread(items: List<T>, max: Int): List<T> {
        if (max <= 0) return emptyList()
        if (items.size <= max) return items
        if (max == 1) return listOf(items[items.size / 2])
        return (0 until max).map { i -> items[(i.toLong() * (items.size - 1) / (max - 1)).toInt()] }
    }

    fun toJson(seen: Set<String>, videos: List<FlightVideo>): JSONObject = JSONObject()
        .put("seen", JSONArray().apply { seen.sorted().forEach { put(it) } })
        .put("videos", JSONArray().apply {
            videos.sortedBy { it.tMs }.forEach { put(JSONObject().put("uri", it.uri).put("t_ms", it.tMs).put("dur_ms", it.durationMs)) }
        })

    fun fromJson(o: JSONObject?): Pair<Set<String>, List<FlightVideo>> {
        if (o == null) return emptySet<String>() to emptyList()
        val s = o.optJSONArray("seen"); val v = o.optJSONArray("videos")
        val seen = (0 until (s?.length() ?: 0)).mapNotNull { s?.optString(it)?.takeIf { u -> u.startsWith("content://") } }.toSet()
        val videos = (0 until (v?.length() ?: 0)).mapNotNull { i ->
            v?.optJSONObject(i)?.let { x -> x.optString("uri").takeIf { it.startsWith("content://media/") }?.let { FlightVideo(it, x.optLong("t_ms"), x.optLong("dur_ms")) } }
        }.sortedBy { it.tMs }
        return seen to videos
    }
}

object FlightMedia {
    private const val INDEX = "media.json"
    const val MAX_VIDEOS = 30

    enum class Access { ALL, SOME, NONE }

    class Found(val photos: Int, val videos: Int)

    /** What to ask the phone for. */
    fun permissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    private fun has(context: Context, p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    /** SOME: Android 14 and later, when the pilot answered "selected photos only". */
    fun access(context: Context): Access = when {
        Build.VERSION.SDK_INT >= 33 && (has(context, Manifest.permission.READ_MEDIA_IMAGES) || has(context, Manifest.permission.READ_MEDIA_VIDEO)) -> Access.ALL
        Build.VERSION.SDK_INT >= 34 && has(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> Access.SOME
        Build.VERSION.SDK_INT < 33 && has(context, Manifest.permission.READ_EXTERNAL_STORAGE) -> Access.ALL
        else -> Access.NONE
    }

    private fun index(flightDir: File) = File(File(flightDir, FlightPhotos.DIR), INDEX)

    private fun read(flightDir: File) = MediaMatch.fromJson(try { JSONObject(index(flightDir).readText()) } catch (_: Exception) { null })

    private fun write(flightDir: File, seen: Set<String>, videos: List<FlightVideo>) {
        val f = index(flightDir).apply { parentFile?.mkdirs() }
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(MediaMatch.toJson(seen, videos).toString())
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    fun videos(flightDir: File): List<FlightVideo> = read(flightDir).second

    /** The video leaves the flight (it stays in the gallery) and is not found again. */
    fun removeVideo(flightDir: File, v: FlightVideo) {
        val (seen, videos) = read(flightDir)
        write(flightDir, seen + v.uri, videos.filter { it.uri != v.uri })
    }

    /** Pictures and videos in the phone's gallery from [fromMs] to [toMs], in time order. */
    fun gallery(context: Context, fromMs: Long, toMs: Long): List<GalleryItem> {
        val out = ArrayList<GalleryItem>()
        for (video in listOf(false, true)) {
            val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val pathCol = if (Build.VERSION.SDK_INT >= 29) MediaStore.MediaColumns.RELATIVE_PATH else "_data"
            val cols = listOfNotNull("_id", "datetaken", "date_modified", pathCol, if (video) "duration" else null).toTypedArray()
            // A video may be filed under its end: look up to an hour past the flight, MediaMatch.during decides.
            val late = toMs + if (video) 3_600_000L else 0L
            val where = "(datetaken BETWEEN ? AND ?) OR ((datetaken IS NULL OR datetaken <= 0) AND date_modified BETWEEN ? AND ?)"
            val args = arrayOf(fromMs.toString(), late.toString(), (fromMs / 1000).toString(), (late / 1000 + 1).toString())
            try {
                context.contentResolver.query(base, cols, where, args, null)?.use { c ->
                    while (c.moveToNext()) {
                        val taken = if (c.isNull(1)) null else c.getLong(1)
                        val modified = if (c.isNull(2)) null else c.getLong(2) * 1000
                        val t = MediaMatch.time(c.getString(3), taken, modified) ?: continue
                        val dur = if (video && !c.isNull(4)) c.getLong(4) else 0L
                        out += GalleryItem(ContentUris.withAppendedId(base, c.getLong(0)).toString(), video, t, dur)
                    }
                }
            } catch (_: Exception) { } // no leave to read, or a phone whose gallery lacks a column: nothing found
        }
        return out.sortedBy { it.tMs }
    }

    private fun exists(context: Context, uri: String): Boolean = try {
        context.contentResolver.query(Uri.parse(uri), arrayOf("_id"), null, null, null)?.use { it.moveToFirst() } ?: false
    } catch (_: Exception) { false }

    /**
     * Looks in the gallery for what was shot during the flight and adds what is new. What was found once is not
     * looked at again, so a photo or video the pilot removed stays removed. Slow: never on the main thread.
     */
    fun sync(context: Context, flightDir: File, samples: List<Sample>): Found {
        if (samples.size < 2 || access(context) == Access.NONE) return Found(0, 0)
        val first = samples.first().t; val last = samples.last().t
        val (seen0, videos0) = read(flightDir)
        // With full access a link that no longer opens means the video was deleted from the gallery.
        val kept = if (access(context) == Access.ALL) videos0.filter { exists(context, it.uri) } else videos0
        val fresh = gallery(context, first - PhotoPlace.SLACK_MS, last + PhotoPlace.SLACK_MS)
            .filter { it.uri !in seen0 && MediaMatch.during(first, last, it) }
        if (fresh.isEmpty()) {
            if (kept.size != videos0.size) write(flightDir, seen0, kept)
            return Found(0, 0)
        }
        val room = (FlightPhotos.MAX - FlightPhotos.list(flightDir).size).coerceAtLeast(0)
        val pics = MediaMatch.spread(fresh.filter { !it.video }, room)
        val added = if (pics.isEmpty()) 0 else
            FlightPhotos.add(context, flightDir, pics.map { Uri.parse(it.uri) }, samples, pics.associate { Uri.parse(it.uri) to it.tMs }).added
        val newVideos = MediaMatch.spread(fresh.filter { it.video }, (MAX_VIDEOS - kept.size).coerceAtLeast(0))
            .map { FlightVideo(it.uri, it.tMs.coerceIn(first, last), it.durationMs) }
        write(flightDir, seen0 + fresh.map { it.uri }, kept + newVideos)
        return Found(added, newVideos.size)
    }

    /** A small picture of a video in the gallery. */
    fun thumb(context: Context, uri: String, px: Int): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= 29) context.contentResolver.loadThumbnail(Uri.parse(uri), Size(px, px), null)
        else android.media.MediaMetadataRetriever().let { r ->
            try { r.setDataSource(context, Uri.parse(uri)); r.frameAtTime } finally { r.release() }
        }
    } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
}
