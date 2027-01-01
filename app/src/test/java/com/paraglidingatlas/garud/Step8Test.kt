package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Glide
import com.paraglidingatlas.garud.data.LandingField
import com.paraglidingatlas.garud.data.LandingReach
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Wind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 8: landing fields in reach. */
class Step8Test {
    private val noGround: (Double, Double) -> Double? = { _, _ -> null }
    // 0.01 degrees of latitude is 1,112 m. Glide 10 (10 m/s, 1 m/s sink) in still air.
    private fun field(name: String, dLat: Double, alt: Double = 500.0) = LandingField(name, 46.0 + dLat, 7.0, alt, false)

    @Test fun reachFollowsTheHeightLeft() {
        // 1,500 m over the fields. 5.6 km needs 556 m: 944 left. 12.2 km needs 1,223 m: 277 left.
        // 14.5 km needs 1,446 m: 54 left, tight. 20 km needs 2,002 m: short.
        val r = LandingReach.from(46.0, 7.0, 2000.0, 10.0, 1.0, null,
            listOf(field("far", 0.18), field("tight", 0.13), field("near", 0.05), field("mid", 0.11), field("gone", 0.5)), noGround)
        assertEquals(listOf("near", "mid", "tight", "far"), r.map { it.field.name }) // in reach first, most height first; 55 km is dropped
        assertEquals(Glide.Reach.EASY, r[0].reach); assertEquals(944.0, r[0].arrivalM!!, 3.0)
        assertEquals(Glide.Reach.EASY, r[1].reach)
        assertEquals(Glide.Reach.TIGHT, r[2].reach); assertTrue(r[2].ok)
        assertEquals(Glide.Reach.NO, r[3].reach); assertFalse(r[3].ok)
    }

    @Test fun aHeadwindTakesAFieldOutOfReach() {
        val f = listOf(field("north", 0.09)) // 10 km north, 1,000 m needed in still air
        assertTrue(LandingReach.from(46.0, 7.0, 1700.0, 10.0, 1.0, null, f, noGround).single().ok)
        // 5 m/s from the north: the glide halves.
        assertFalse(LandingReach.from(46.0, 7.0, 1700.0, 10.0, 1.0, Wind(0.0, -5.0, 0L), f, noGround).single().ok)
        // A wind as strong as the glider: no progress at all.
        assertNull(LandingReach.from(46.0, 7.0, 1700.0, 10.0, 1.0, Wind(0.0, -10.0, 0L), f, noGround).single().arrivalM)
    }

    @Test fun aRidgeInTheGlideLineBlocksTheField() {
        val f = listOf(field("behind", 0.09))
        // A ridge of 1,600 m half way; the glide line there is at about 1,500 m.
        val ridge: (Double, Double) -> Double? = { la, _ -> if (la in 46.04..46.05) 1600.0 else 500.0 }
        val r = LandingReach.from(46.0, 7.0, 2000.0, 10.0, 1.0, null, f, ridge).single()
        assertEquals(Glide.Reach.EASY, r.reach)
        assertTrue(r.blocked); assertFalse(r.ok)
        val low: (Double, Double) -> Double? = { la, _ -> if (la in 46.04..46.05) 1300.0 else 500.0 }
        assertTrue(LandingReach.from(46.0, 7.0, 2000.0, 10.0, 1.0, null, f, low).single().ok)
    }

    @Test fun aFieldWithNoHeightTakesTheTerrain() {
        val f = listOf(LandingField("guide", 46.05, 7.0, Double.NaN, true))
        assertTrue(LandingReach.from(46.0, 7.0, 2000.0, 10.0, 1.0, null, f, noGround).isEmpty()) // height unknown: left out
        val r = LandingReach.from(46.0, 7.0, 2000.0, 10.0, 1.0, null, f) { _, _ -> 800.0 }.single()
        assertEquals(2000.0 - 800.0 - 556.0, r.arrivalM!!, 3.0)
    }

    @Test fun turnpointsOfTheTaskAreNotLandingFields() {
        val home = Place("Home field", 46.0, 7.0, 500.0); val tp = Place("TP1", 46.2, 7.2, 1800.0)
        val f = LandingReach.fields(listOf(home, tp), emptyList(), listOf(tp))
        assertEquals(listOf("Home field"), f.map { it.name })
    }

    @Test fun atMostFourteenAreShown() {
        val many = (1..40).map { field("f$it", 0.001 * it) }
        assertEquals(LandingReach.MAX_SHOWN, LandingReach.from(46.0, 7.0, 2000.0, 10.0, 1.0, null, many, noGround).size)
    }
}
