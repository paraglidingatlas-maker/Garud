package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.l10n.tr
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

// Step 27: the task map. What the page shows changes with where the pilot is in the task; this file decides that,
// where the map looks and how far in it zooms. Pure, so it can be tested without a phone.

/** Where the pilot is in the task: before the start, on course, on final glide, in goal. */
enum class RacePhase { START, COURSE, FINAL, DONE }

/** What to tell the pilot about the start cylinder: the words, and whether he is on the right side of it now. */
class StartHint(val text: String, val ok: Boolean)

object RaceMap {
    /** Once on final glide the page stays there until the estimate is this far short, so the figures do not flip. */
    const val FINAL_LEAVE_M = 100.0
    const val MIN_ZOOM = 9.0
    const val MAX_ZOOM = 15.5
    /** The map does not zoom for less than this change: a steady picture is worth more than an exact fit. */
    const val ZOOM_STEP = 0.5
    const val MAX_BIAS = 3

    /**
     * The phase. Final glide is the last leg, or earlier once the estimate (with a wind to go on) says the goal is
     * made with the margin in hand; [prev] keeps it there through a small dip.
     */
    fun phase(prev: RacePhase?, s: TaskStatus, glide: FinalGlideResult?, hasWind: Boolean): RacePhase {
        val next = s.next ?: return RacePhase.DONE
        if (s.task.sssIndex != null && s.startMs == null) return RacePhase.START
        if (next >= s.task.points.lastIndex) return RacePhase.FINAL
        val a = glide?.arrivalM ?: return RacePhase.COURSE
        if (!hasWind) return RacePhase.COURSE
        return if (a >= 0 || (prev == RacePhase.FINAL && a >= -FINAL_LEAVE_M)) RacePhase.FINAL else RacePhase.COURSE
    }

    /** The point to fly at: where the shortest route touches the next cylinder. */
    fun aim(s: TaskStatus): DoubleArray? = if (s.next == null) null else s.route.getOrNull(1)

    /**
     * The start in words. An exit start is taken by leaving the cylinder after the gate opens, so the pilot waits
     * inside; an enter start the other way round. [open]: the gate is open (or the task has no gate).
     */
    fun startHint(dir: StartDir, inside: Boolean, open: Boolean): StartHint = when {
        dir == StartDir.EXIT && !open -> StartHint(if (inside) tr("Inside: good. Wait for the gate") else tr("Be inside when the gate opens"), inside)
        dir == StartDir.EXIT -> StartHint(if (inside) tr("Gate open: fly out to start") else tr("Go back inside, then fly out"), inside)
        !open -> StartHint(if (!inside) tr("Outside: good. Wait for the gate") else tr("Be outside when the gate opens"), !inside)
        else -> StartHint(if (!inside) tr("Gate open: fly in to start") else tr("Go back outside, then fly in"), !inside)
    }

    /**
     * The piece of ground the map shows: the glider and the point to aim for, with room round them. More room at the
     * top, where the figures lie over the map, and a little at the bottom for the strip. Returns north, south, east,
     * west in degrees. Never smaller than [minSpanM] across, so the map does not zoom to a few metres at a cylinder.
     */
    fun frame(me: DoubleArray, aim: DoubleArray?, minSpanM: Double = 1_500.0,
              padTop: Double = 0.34, padBottom: Double = 0.16, padSide: Double = 0.14): DoubleArray {
        val a = aim ?: me
        var n = max(me[0], a[0]); var s = min(me[0], a[0])
        var e = max(me[1], a[1]); var w = min(me[1], a[1])
        val mLat = 111_320.0
        val mLon = 111_320.0 * cos(Math.toRadians((n + s) / 2)).coerceAtLeast(0.05)
        val needLat = minSpanM / mLat; val needLon = minSpanM / mLon
        if (n - s < needLat) { val c = (n + s) / 2; n = c + needLat / 2; s = c - needLat / 2 }
        if (e - w < needLon) { val c = (e + w) / 2; e = c + needLon / 2; w = c - needLon / 2 }
        val h = (n - s) / (1 - padTop - padBottom)
        val wd = (e - w) / (1 - 2 * padSide)
        return doubleArrayOf((n + h * padTop).coerceAtMost(85.0), (s - h * padBottom).coerceAtLeast(-85.0), e + wd * padSide, w - wd * padSide)
    }

    /**
     * The zoom to use. [fit] is the zoom at which the frame just fits the screen; [shown] the zoom on screen now
     * (null at first); [bias] the pilot's own steps in or out with the two buttons. The map keeps its zoom until the
     * fit has moved by [ZOOM_STEP], then goes to the half step below the fit.
     */
    fun zoom(fit: Double, shown: Double?, bias: Int): Double {
        val f = if (fit.isFinite()) fit else 12.0
        val auto = floor(f / ZOOM_STEP) * ZOOM_STEP
        val kept = shown?.minus(bias)
        val base = if (kept != null && kept <= f && f - kept < 2 * ZOOM_STEP) kept else auto
        return (base + bias).coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    /** True when the whole frame is on screen at [zoom]: then the map shows the frame's middle, else the glider. */
    fun showsFrame(fit: Double, zoom: Double): Boolean = fit.isFinite() && zoom <= fit + 1e-6

    fun centre(frame: DoubleArray): DoubleArray = doubleArrayOf((frame[0] + frame[1]) / 2, (frame[2] + frame[3]) / 2)
}
