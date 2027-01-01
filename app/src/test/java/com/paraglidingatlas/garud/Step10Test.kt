package com.paraglidingatlas.garud

import android.view.KeyEvent
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightNotes
import com.paraglidingatlas.garud.data.LandedStatus
import com.paraglidingatlas.garud.data.PhotoPlace
import com.paraglidingatlas.garud.data.PhotoTime
import com.paraglidingatlas.garud.data.PilotState
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.ui.PageKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** Step 10: tandem flag, photo placing, remote buttons, the landed status choices. */
class Step10Test {
    @Test fun tandemIsKeptInTheNotesFile() {
        val json = FlightFiles.notesJson(FlightNotes(text = "with Maria", tandem = true))
        assertTrue(FlightFiles.notesFrom(json).tandem)
        val plain = FlightFiles.notesJson(FlightNotes(text = "solo"))
        assertFalse(plain.has("tandem"))            // older readers see nothing new
        assertFalse(FlightFiles.notesFrom(plain).tandem)
    }

    @Test fun photoTimeWithAndWithoutAnOffset() {
        val utc = TimeZone.getTimeZone("UTC"); val oslo = TimeZone.getTimeZone("Europe/Oslo")
        val noon = 1799064000000L // 4 Jan 2027 12:00:00 UTC
        assertEquals(noon, PhotoTime.parse("2027:01:04 12:00:00", null, utc))
        assertEquals(noon, PhotoTime.parse("2027:01:04 13:00:00", null, oslo))      // the phone's zone when the camera gave none
        assertEquals(noon, PhotoTime.parse("2027:01:04 15:00:00", "+03:00", oslo))  // the camera's own offset wins
        assertNull(PhotoTime.parse("0000:00:00 00:00:00", null, utc))
        assertNull(PhotoTime.parse("2027:13:40 12:00:00", null, utc))
        assertNull(PhotoTime.parse(null, null, utc))
        assertNull(PhotoTime.parse("yesterday", null, utc))
    }

    private fun s(t: Long) = Sample(t, 46.0 + t / 1e9, 7.0, 1000.0 + t / 1000, null, 10f, 0f, null)

    @Test fun aPhotoGoesToTheNearestMomentOfTheFlight() {
        val track = (0L..3600L step 10).map { s(it * 1000) } // one hour, a fix every 10 s
        assertEquals(1_200_000L, PhotoPlace.at(track, 1_204_000)!!.t)
        assertEquals(1_210_000L, PhotoPlace.at(track, 1_206_000)!!.t)
        assertEquals(0L, PhotoPlace.at(track, -5 * 60_000)!!.t)                     // on launch, before the first fix
        assertEquals(3_600_000L, PhotoPlace.at(track, 3_600_000 + 9 * 60_000)!!.t)  // in the landing field
        assertNull(PhotoPlace.at(track, -11 * 60_000))                              // another day's photo
        assertNull(PhotoPlace.at(track, 3_600_000 + 11 * 60_000))
        assertNull(PhotoPlace.at(emptyList(), 0))
    }

    @Test fun aRemoteChangesPageLikeTheVolumeKeys() {
        fun step(k: Int) = PageKeys.step(k, settingOn = true, recording = true, armed = false, crashShowing = false)
        for (k in listOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_DPAD_RIGHT)) assertEquals(PageKeys.NEXT, step(k))
        for (k in listOf(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_DPAD_LEFT)) assertEquals(PageKeys.PREVIOUS, step(k))
        assertNull(step(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        assertNull(PageKeys.step(KeyEvent.KEYCODE_MEDIA_NEXT, settingOn = false, recording = true, armed = false, crashShowing = false))
        assertNull(PageKeys.step(KeyEvent.KEYCODE_MEDIA_NEXT, settingOn = true, recording = false, armed = false, crashShowing = false))
    }

    @Test fun onlyTheTwoLandedChoicesGoOnTheLiveLink() {
        assertEquals(setOf(PilotState.LANDED_OK, PilotState.NEED_PICKUP), LandedStatus.CHOICES)
        assertEquals(PilotState.NEED_PICKUP, LandedStatus.State(PilotState.NEED_PICKUP, PilotState.LANDED_OK).chosen)
        assertNull(LandedStatus.State().chosen)
    }
}
