package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.l10n.tr
import kotlin.math.roundToInt

/**
 * Pack D (chat 33): "trust in the air". Small checks pilots praise in other instruments: a warning before take-off
 * when the vario cannot be heard, a wind figure that says when it is too much, why Android stopped the app, and the
 * airspace straight above and below. Pure, so each rule is unit-tested.
 */

/** Why the vario may not be heard. */
enum class SoundIssue { MUTED_IN_GARUD, VOLUME_OFF, VOLUME_LOW }

object SoundGuard {
    /** Under this share of the full media volume the vario is hard to hear in the wind. */
    const val LOW_SHARE = 0.5
    /** "Turn it up" sets the media volume to this share. */
    const val TARGET_SHARE = 0.85

    /**
     * [varioOn]: Garud's own sound switch; [volume] of [max]: the phone's media volume, which the vario plays on.
     * [external]: a Bluetooth vario is connected and beeps by itself, so the phone's silence is the pilot's choice.
     */
    fun check(varioOn: Boolean, volume: Int, max: Int, external: Boolean = false): SoundIssue? = when {
        external -> null
        !varioOn -> SoundIssue.MUTED_IN_GARUD
        max <= 0 -> null
        volume <= 0 -> SoundIssue.VOLUME_OFF
        volume < max * LOW_SHARE -> SoundIssue.VOLUME_LOW
        else -> null
    }

    fun target(max: Int): Int = (max * TARGET_SHARE).roundToInt().coerceIn(1, maxOf(1, max))

    fun title(i: SoundIssue): String = when (i) {
        SoundIssue.MUTED_IN_GARUD -> tr("Vario sound is off")
        SoundIssue.VOLUME_OFF -> tr("Phone volume is at zero")
        SoundIssue.VOLUME_LOW -> tr("Vario sound is low")
    }

    fun line(i: SoundIssue, volume: Int, max: Int): String = when (i) {
        SoundIssue.MUTED_IN_GARUD -> tr("You would not hear lift. Switch it on, or fly silent on purpose.")
        SoundIssue.VOLUME_OFF -> tr("The vario plays on the media volume. You would hear nothing.")
        SoundIssue.VOLUME_LOW -> tr("Media volume is at {0}%. You may not hear lift in the wind.", (100.0 * volume / max).roundToInt())
    }

    fun action(i: SoundIssue): String = if (i == SoundIssue.MUTED_IN_GARUD) tr("Switch it on") else tr("Turn it up")

    /** The pre-flight check's row. Amber, never red: flying silent is allowed. */
    fun row(i: SoundIssue?, volume: Int, max: Int): CheckRow =
        if (i == null) CheckRow(tr("Vario sound"), Grade.GREEN, tr("On and loud enough"))
        else CheckRow(tr("Vario sound"), Grade.AMBER, title(i) + ": " + action(i).lowercase())
}

/** How a measured wind sits against the wing. */
enum class WindLevel { FINE, STRONG, TOO_STRONG }

object WindTrust {
    /** From here a paraglider pilot should be thinking about it: 8 m/s, about 29 km/h. */
    const val STRONG_MS = 8.0

    /** Too strong: the wind is as fast as the wing at trim, so into wind the glider stands still or goes backwards. */
    fun level(windMs: Double, trimKmh: Double): WindLevel = when {
        windMs * 3.6 >= trimKmh -> WindLevel.TOO_STRONG
        windMs >= STRONG_MS -> WindLevel.STRONG
        else -> WindLevel.FINE
    }

    /** A word after the direction: nothing when fine. */
    fun word(l: WindLevel): String? = when (l) {
        WindLevel.FINE -> null
        WindLevel.STRONG -> tr("strong")
        WindLevel.TOO_STRONG -> tr("over trim speed")
    }
}

/** Why the app's process ended last time, from Android's own record (Android 11 and later). */
object ExitWhy {
    // android.app.ApplicationExitInfo reasons.
    const val LOW_MEMORY = 3
    const val CRASH = 4
    const val CRASH_NATIVE = 5
    const val ANR = 6
    const val EXCESSIVE_RESOURCE_USAGE = 9
    const val USER_REQUESTED = 10
    const val USER_STOPPED = 11
    const val FREEZER = 14

    /** A plain sentence for [reason], or null when Android gives no reason worth telling. */
    fun line(reason: Int?): String? = when (reason) {
        LOW_MEMORY -> tr("Android stopped Garud because the phone ran low on memory.")
        EXCESSIVE_RESOURCE_USAGE, FREEZER -> tr("Android stopped Garud to save battery.")
        USER_REQUESTED, USER_STOPPED -> tr("Garud was closed from the phone's app list or settings.")
        CRASH, CRASH_NATIVE, ANR -> tr("Garud itself stopped working. That is a fault in Garud: please send feedback.")
        else -> null
    }

    /** Whether the battery guide would help against this reason. */
    fun batteryGuideHelps(reason: Int?): Boolean = reason == LOW_MEMORY || reason == EXCESSIVE_RESOURCE_USAGE || reason == FREEZER || reason == null

    /** The whole message: what happened, why, and what to do. [resumed]: the recording went on, else it was saved. */
    fun message(resumed: Boolean, reason: Int?): String {
        val what = if (resumed) tr("Recording resumed after Android stopped it") else tr("Recovered a flight that was cut short")
        val why = line(reason)
        val todo = if (batteryGuideHelps(reason)) tr("Open Settings, Battery guide, so it does not happen again.") else null
        return listOfNotNull("$what.", why, todo).joinToString(" ")
    }
}

/** One airspace straight above, around or below the pilot. Heights above sea level, m. */
data class AirBand(val name: String, val type: String, val floorM: Double, val topM: Double, val where: AirspaceVertical)

/** The airspace over the pilot's own position, and what to do about the one ahead. */
object AirColumn {
    /** A floor given above the ground with no terrain height is left out: its true height is not known. */
    fun at(lat: Double, lon: Double, altMsl: Double, groundM: Double?, all: List<Airspace>, o: AirspaceOptions): List<AirBand> =
        all.asSequence()
            .filter { AirspaceTypes.warned(it, o.includeEfg) && it.id !in o.off }
            .filter { AirspaceGeo.near(lat, lon, it, 0.0) && AirspaceGeo.inside(lat, lon, it.polygon) }
            .mapNotNull { a ->
                val floor = a.lower.mslM(groundM, o.qnhHpa) ?: return@mapNotNull null
                val top = a.upper.mslM(groundM, o.qnhHpa) ?: return@mapNotNull null
                val where = when {
                    altMsl < floor -> AirspaceVertical.BELOW
                    altMsl > top -> AirspaceVertical.ABOVE
                    else -> AirspaceVertical.INSIDE
                }
                AirBand(a.name, a.typeLabel, floor, top, where)
            }
            .sortedBy { it.floorM }.toList()

    /** The nearest floor above the pilot (the pilot is below it), if any. */
    fun above(bands: List<AirBand>): AirBand? = bands.filter { it.where == AirspaceVertical.BELOW }.minByOrNull { it.floorM }

    /** The nearest top below the pilot (the pilot is above it), if any. */
    fun below(bands: List<AirBand>): AirBand? = bands.filter { it.where == AirspaceVertical.ABOVE }.maxByOrNull { it.topM }

    fun inside(bands: List<AirBand>): AirBand? = bands.firstOrNull { it.where == AirspaceVertical.INSIDE }

    /**
     * What to do about an airspace ahead, for the warning: "you are {n} under its base: stay below {h}" when the
     * pilot is under it, "you are above it: stay above {h}" when over it, and at its height "descend below {h} to pass
     * under" when the base is at least [MIN_UNDER_M] above the ground and no more than [MAX_DESCENT_M] below the
     * pilot, else "turn away". Null when a height is not known. [alt] gives the unit of the words.
     */
    fun advice(a: Airspace, altMsl: Double, groundM: Double?, o: AirspaceOptions, spoken: Boolean = false): String? {
        val floor = a.lower.mslM(groundM, o.qnhHpa)
        val top = a.upper.mslM(groundM, o.qnhHpa)
        fun h(m: Double): String {
            val v = if (o.alt == AltUnit.FT) (m * 3.28084 / 50).roundToInt() * 50 else (m / 10).roundToInt() * 10
            return "$v " + if (spoken) (if (o.alt == AltUnit.FT) tr("feet") else tr("metres")) else o.alt.label
        }
        return when {
            floor != null && altMsl < floor -> tr("stay below {0}", h(floor))
            top != null && altMsl > top -> tr("you are above it, stay above {0}", h(top))
            floor == null || top == null -> null
            !a.lower.isGround && altMsl - floor <= MAX_DESCENT_M && (groundM == null || floor - groundM >= MIN_UNDER_M) ->
                tr("descend below {0} to pass under", h(floor))
            else -> tr("turn away")
        }
    }

    const val MAX_DESCENT_M = 300.0
    const val MIN_UNDER_M = 300.0

    /** The box's line: "TMA Oslo from 320 m above you" and the like. [altText] formats a height difference with its unit. */
    fun note(bands: List<AirBand>, altMsl: Double, altText: (Double) -> String): String {
        inside(bands)?.let { return tr("Inside {0}", it.name) }
        val up = above(bands)
        val down = below(bands)
        return listOfNotNull(
            up?.let { tr("{0} starts {1} above you", it.name, altText(it.floorM - altMsl)) },
            down?.let { tr("{0} ends {1} below you", it.name, altText(altMsl - it.topM)) }
        ).joinToString(" · ").ifEmpty { tr("Nothing above or below you") }
    }
}
