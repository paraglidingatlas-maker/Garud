package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.BoxValue
import com.paraglidingatlas.garud.data.DialMaths
import com.paraglidingatlas.garud.data.FlightPagesCodec
import com.paraglidingatlas.garud.data.FlightPagesSetup
import com.paraglidingatlas.garud.data.PageBox
import com.paraglidingatlas.garud.data.PageGrid
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.RingMaths
import com.paraglidingatlas.garud.data.WindSide
import com.paraglidingatlas.garud.ui.BoxInputs
import com.paraglidingatlas.garud.ui.Units
import com.paraglidingatlas.garud.ui.boxText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The wind and direction ring and the speed dial.
class InstrumentsTest {

    @Test fun windIsNamedByWhereItHitsThePilot() {
        assertEquals(WindSide.HEAD, RingMaths.windSide(20.0, 20.0))
        assertEquals(WindSide.HEAD, RingMaths.windSide(350.0, 30.0))
        assertEquals(WindSide.TAIL, RingMaths.windSide(200.0, 20.0))
        assertEquals(WindSide.LEFT, RingMaths.windSide(290.0, 20.0))
        assertEquals(WindSide.RIGHT, RingMaths.windSide(110.0, 20.0))
        assertEquals(WindSide.LEFT, RingMaths.windSide(300.0, 10.0)) // across north
        assertEquals(-90.0, RingMaths.relative(290.0, 20.0), 1e-9)
        assertEquals(180.0, kotlin.math.abs(RingMaths.relative(200.0, 20.0)), 1e-9)
    }

    @Test fun theTrackIsTheNewestKnownOne() {
        assertNull(RingMaths.lastTrack(listOf(null, null)))
        assertEquals(40.0, RingMaths.lastTrack(listOf(10f, 40f, null))!!, 1e-9)
    }

    @Test fun theDialRunsFromLeftToRight() {
        assertEquals(-DialMaths.HALF_SWEEP, DialMaths.angle(0.0), 1e-9)
        assertEquals(0.0, DialMaths.angle(DialMaths.MAX_KMH / 2), 1e-9)
        assertEquals(DialMaths.HALF_SWEEP, DialMaths.angle(95.0), 1e-9) // past the end stays at the end
        assertEquals(-DialMaths.HALF_SWEEP, DialMaths.angle(-3.0), 1e-9)
        assertEquals(0, DialMaths.lit(3.0))
        assertEquals(6, DialMaths.lit(23.0))
        assertEquals(DialMaths.SEGMENTS, DialMaths.lit(120.0))
    }

    @Test fun slowOnlyInTheAirWithAnAirspeed() {
        assertTrue(DialMaths.slow(22.0, flying = true))
        assertFalse(DialMaths.slow(24.0, flying = true))
        assertFalse(DialMaths.slow(5.0, flying = false)) // standing on launch
        assertFalse(DialMaths.slow(null, flying = true)) // no wind yet: ground speed alone says nothing
    }

    @Test fun anInstrumentIsAddedBigWhenThePageHasRoom() {
        assertEquals(PageBox(BoxValue.RING, wide = true, height = PageBox.TALL), PageGrid.toAdd(emptyList(), BoxValue.RING))
        val threeRows = List(6) { PageBox(BoxValue.ALTITUDE) }
        assertEquals(PageBox(BoxValue.SPEED_DIAL, wide = true), PageGrid.toAdd(threeRows, BoxValue.SPEED_DIAL))
        assertEquals(PageBox(BoxValue.ALTITUDE), PageGrid.toAdd(emptyList(), BoxValue.ALTITUDE)) // plain boxes as before
        assertTrue(BoxValue.RING.drawn && BoxValue.SPEED_DIAL.drawn && !BoxValue.WIND.drawn)
    }

    @Test fun aPageWithTheInstrumentsIsSavedAndReadBack() {
        val boxes = listOf(PageBox(BoxValue.RING, wide = true, height = PageBox.TALL), PageBox(BoxValue.SPEED_DIAL, wide = true, height = PageBox.TALL))
        val setup = FlightPagesSetup().let { it.copy(boxes = listOf(boxes) + it.boxes.drop(1)) }
        assertEquals(boxes, FlightPagesCodec.decode(FlightPagesCodec.encode(setup)).boxes[0])
    }

    @Test fun aScreenReaderHearsTheInstruments() {
        val u = Units(Prefs())
        val ring = boxText(BoxValue.RING, BoxInputs.SAMPLE, u)
        assertEquals("+2.1", ring.value)
        assertTrue(ring.note!!.startsWith("wind 14 km/h from"))
        assertEquals("35", boxText(BoxValue.SPEED_DIAL, BoxInputs.SAMPLE, u).value)
        assertNull(boxText(BoxValue.SPEED_DIAL, BoxInputs(), u).note)
    }
}
