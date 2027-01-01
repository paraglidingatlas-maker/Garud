package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.FlightVideo
import com.paraglidingatlas.garud.data.GalleryItem
import com.paraglidingatlas.garud.data.MediaMatch
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 22: photos and videos that join a flight by themselves. */
class Step22Test {
    private val min = 60_000L
    private val first = 1_799_064_000_000L
    private val last = first + 90 * min

    @Test fun theCamerasTimeWinsAndScreenshotsNeverCount() {
        assertEquals(5L, MediaMatch.time("DCIM/Camera/", 5L, 9L))
        assertEquals(5L, MediaMatch.time("Pictures/WhatsApp/", 5L, 9L))          // a friend's photo with its time in it
        assertNull(MediaMatch.time("Pictures/WhatsApp/", null, 9L))               // arrived during the flight, no time in it
        assertEquals(9L, MediaMatch.time("DCIM/Camera/", null, 9L))               // the camera folder: the file's own time
        assertEquals(9L, MediaMatch.time("/storage/emulated/0/DCIM/Camera/a.jpg", 0L, 9L))
        assertNull(MediaMatch.time("DCIM/Screenshots/", 5L, 9L))
        assertNull(MediaMatch.time("Movies/Screen_recordings/", 5L, 9L))
        assertNull(MediaMatch.time(null, null, null))
    }

    @Test fun duringTheFlightWithTenMinutesEitherSide() {
        fun photo(t: Long) = GalleryItem("content://media/external/images/media/1", false, t)
        assertTrue(MediaMatch.during(first, last, photo(first + 30 * min)))
        assertTrue(MediaMatch.during(first, last, photo(first - 9 * min)))      // on launch
        assertTrue(MediaMatch.during(first, last, photo(last + 9 * min)))       // in the landing field
        assertFalse(MediaMatch.during(first, last, photo(first - 11 * min)))
        assertFalse(MediaMatch.during(first, last, photo(last + 11 * min)))
    }

    @Test fun aVideoFiledUnderItsEndStillCounts() {
        fun video(t: Long, dur: Long) = GalleryItem("content://media/external/video/media/1", true, t, dur)
        assertTrue(MediaMatch.during(first, last, video(last + 15 * min, 8 * min)))   // began before the 10 minutes were up
        assertFalse(MediaMatch.during(first, last, video(last + 25 * min, 8 * min)))
        assertFalse(MediaMatch.during(first, last, video(first - 11 * min, 8 * min)))
        assertFalse(MediaMatch.during(first, last, video(last + 5 * 60 * min, 100 * 60 * min))) // a wrong length does not open the door
    }

    @Test fun tooManyAreSpreadOverTheFlight() {
        val all = (0 until 100).toList()
        assertEquals(all, MediaMatch.spread(all, 100))
        val ten = MediaMatch.spread(all, 10)
        assertEquals(10, ten.size); assertEquals(0, ten.first()); assertEquals(99, ten.last())
        assertEquals(ten, ten.sorted().distinct())
        assertEquals(listOf(50), MediaMatch.spread(all, 1))
        assertTrue(MediaMatch.spread(all, 0).isEmpty())
    }

    @Test fun theIndexIsKeptAndBadLinesAreDropped() {
        val v = listOf(FlightVideo("content://media/external/video/media/7", first + 5, 12_000), FlightVideo("content://media/external/video/media/3", first, 0))
        val json = JSONObject(MediaMatch.toJson(setOf("content://media/external/images/media/9", "content://media/external/video/media/7"), v).toString())
        val (seen, videos) = MediaMatch.fromJson(json)
        assertEquals(2, seen.size)
        assertEquals(listOf(first, first + 5), videos.map { it.tMs })            // in time order
        assertEquals(12_000L, videos[1].durationMs)
        val odd = JSONObject("""{"seen":["file:///x",7],"videos":[{"uri":"content://other/1","t_ms":1},{"t_ms":2},"x"]}""")
        assertTrue(MediaMatch.fromJson(odd).first.isEmpty()); assertTrue(MediaMatch.fromJson(odd).second.isEmpty())
        assertTrue(MediaMatch.fromJson(null).second.isEmpty())
    }
}
