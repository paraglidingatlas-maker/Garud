package com.paraglidingatlas.garud

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.paraglidingatlas.garud.data.FlightMedia
import com.paraglidingatlas.garud.data.FlightPhotos
import com.paraglidingatlas.garud.data.Sample
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Step 22 on a virtual phone: a photo and a video put into the phone's gallery, as its camera would, are found
 * for a flight of that time, and are not added twice or brought back after being removed.
 */
@RunWith(AndroidJUnit4::class)
class MediaTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(*FlightMedia.permissions())

    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val made = ArrayList<Uri>()
    private val dir: File by lazy { File(ctx.cacheDir, "mediatest").apply { deleteRecursively(); mkdirs() } }

    @After fun tidy() {
        made.forEach { try { ctx.contentResolver.delete(it, null, null) } catch (_: Exception) { } }
        dir.deleteRecursively()
    }

    private fun put(video: Boolean, name: String, exif: String?): Uri {
        val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uri = ctx.contentResolver.insert(base, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, if (video) "video/mp4" else "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/GarudTest")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        })!!
        made += uri
        ctx.contentResolver.openOutputStream(uri)!!.use { out ->
            if (video) out.write(ByteArray(64))
            else Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3366CC.toInt()) }.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        if (exif != null) ctx.contentResolver.openFileDescriptor(uri, "rw")!!.use { fd ->
            android.media.ExifInterface(fd.fileDescriptor).apply {
                setAttribute(android.media.ExifInterface.TAG_DATETIME_ORIGINAL, exif)
                setAttribute(android.media.ExifInterface.TAG_DATETIME, exif)
                setAttribute("OffsetTimeOriginal", "+00:00")
                setAttribute("OffsetTime", "+00:00")
                saveAttributes()
            }
        }
        ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return uri
    }

    private fun flight(from: Long, minutes: Int) = (0..minutes * 6).map { i ->
        Sample(t = from + i * 10_000L, lat = 46.0 + i * 1e-4, lon = 8.0, gpsAlt = 1500.0, baroAlt = null, speed = 9f, vario = 0f, hr = null)
    }

    @Test fun theLeaveIsSeen() {
        assertEquals(FlightMedia.Access.ALL, FlightMedia.access(ctx))
    }

    @Test fun whatTheCameraJustShotIsFoundOnceAndStaysRemoved() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val now = System.currentTimeMillis()
        val photo = put(false, "garud_now.jpg", null)
        val video = put(true, "garud_now.mp4", null)
        val seen = FlightMedia.gallery(ctx, now - 120_000, now + 120_000)
        assertTrue("the photo is in the gallery list", seen.any { it.uri == photo.toString() && !it.video })
        assertTrue("the video is in the gallery list", seen.any { it.uri == video.toString() && it.video })

        val samples = flight(now - 30 * 60_000, 31)
        val first = FlightMedia.sync(ctx, dir, samples)
        assertEquals(1, first.photos); assertEquals(1, first.videos)
        assertEquals(1, FlightPhotos.list(dir).size)
        assertEquals(video.toString(), FlightMedia.videos(dir).single().uri)
        assertTrue("a small picture of the photo can be shown", FlightPhotos.thumb(FlightPhotos.file(dir, FlightPhotos.list(dir).single()), 240) != null)

        val again = FlightMedia.sync(ctx, dir, samples)          // opening the debrief a second time
        assertEquals(0, again.photos); assertEquals(0, again.videos)
        assertEquals(1, FlightPhotos.list(dir).size); assertEquals(1, FlightMedia.videos(dir).size)

        FlightPhotos.remove(dir, FlightPhotos.list(dir).single()) // the pilot removes both
        FlightMedia.removeVideo(dir, FlightMedia.videos(dir).single())
        val after = FlightMedia.sync(ctx, dir, samples)
        assertEquals(0, after.photos); assertEquals(0, after.videos)
        assertTrue(FlightPhotos.list(dir).isEmpty()); assertTrue(FlightMedia.videos(dir).isEmpty())
    }

    @Test fun anOlderPhotoJoinsTheFlightOfItsDayByTheTimeInIt() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val noon = 1_750_334_400_000L // 19 Jun 2025 12:00:00 UTC
        put(false, "garud_2025.jpg", "2025:06:19 12:00:00")
        val r = FlightMedia.sync(ctx, dir, flight(noon - 20 * 60_000, 60))
        assertEquals(1, r.photos)
        assertEquals(noon, FlightPhotos.list(dir).single().tMs)
        // A flight of another day does not get it.
        val other = File(dir, "other").apply { mkdirs() }
        assertEquals(0, FlightMedia.sync(ctx, other, flight(noon + 24 * 3_600_000L, 60)).photos)
    }

    @Test fun aVideoDeletedFromTheGalleryLeavesTheFlight() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val now = System.currentTimeMillis()
        val video = put(true, "garud_gone.mp4", null)
        val samples = flight(now - 30 * 60_000, 31)
        assertEquals(1, FlightMedia.sync(ctx, dir, samples).videos)
        ctx.contentResolver.delete(video, null, null)
        FlightMedia.sync(ctx, dir, samples)
        assertTrue(FlightMedia.videos(dir).isEmpty())
    }
}
