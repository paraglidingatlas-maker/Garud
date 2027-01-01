package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.l10n.tr
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/*
 * Step 24 (1 Jan 2027): the Emergency page. This file is pure Kotlin (org.json only), so all of it runs in JVM
 * tests: the position in the forms a dispatcher asks for, daylight left, the places that help a pilot on the
 * ground (a road, a landing field, a hut), how far and how long on foot, and the saved form of roads and huts.
 * The phone numbers by country are in EmergencyNumbers.kt; downloading is in EmergencyStore.
 */

/** A position to read out. [accM] is the phone's own figure for how exact it is; [timeMs] when it was measured. */
data class EmFix(val lat: Double, val lon: Double, val altM: Double? = null, val accM: Double? = null, val timeMs: Long = 0)

object EmergencyPos {
    /** "46.68123° N": five decimals, about a metre, with the letter so no sign can be lost on the phone. */
    fun lat(v: Double) = String.format(Locale.US, "%.5f° %s", abs(v), if (v >= 0) "N" else "S")
    fun lon(v: Double) = String.format(Locale.US, "%.5f° %s", abs(v), if (v >= 0) "E" else "W")

    /** Degrees, minutes and seconds, for services that ask for them: 46° 40' 52.4" N. */
    fun dms(v: Double, isLat: Boolean): String {
        val a = abs(v)
        var d = floor(a).toInt()
        var m = floor((a - d) * 60).toInt()
        var s = ((a - d) * 60 - m) * 60
        if (s >= 59.95) { s = 0.0; m += 1 }
        if (m >= 60) { m = 0; d += 1 }
        val letter = if (isLat) (if (v >= 0) "N" else "S") else (if (v >= 0) "E" else "W")
        return String.format(Locale.US, "%d° %02d' %04.1f\" %s", d, m, s, letter)
    }

    /** Plain numbers with a sign, as a map link or a form wants them: "46.68123, 7.86345". */
    fun plain(lat: Double, lon: Double) = String.format(Locale.US, "%.5f, %.5f", lat, lon)

    /** The digits one by one, so a voice says "four six point six eight" and never "forty-six thousand". */
    fun digits(v: Double): String {
        val t = String.format(Locale.US, "%.5f", abs(v))
        return t.map { if (it == '.') tr("point") else it.toString() }.joinToString(" ")
    }

    /** What "Read aloud" says. */
    fun spoken(f: EmFix): String {
        val a = tr("My position. Latitude {0} {1}. Longitude {2} {3}.",
            digits(f.lat), if (f.lat >= 0) tr("north") else tr("south"),
            digits(f.lon), if (f.lon >= 0) tr("east") else tr("west"))
        return if (f.altM != null) a + " " + tr("Height {0} metres.", f.altM.roundToInt()) else a
    }

    /** The text "Copy" and "Share" give: both forms, the height, a map link. */
    fun text(f: EmFix): String {
        val sb = StringBuilder()
        sb.append(tr("My position: {0}, {1}", lat(f.lat), lon(f.lon)))
        sb.append("\n").append(dms(f.lat, true)).append(", ").append(dms(f.lon, false))
        f.altM?.let { sb.append("\n").append(tr("Height: {0} m", it.roundToInt())) }
        f.accM?.let { sb.append("\n").append(tr("Exact to about {0} m", it.roundToInt())) }
        sb.append("\nhttps://maps.google.com/?q=").append(String.format(Locale.US, "%.5f,%.5f", f.lat, f.lon))
        return sb.toString()
    }

    /** How old the position is, in words; null when it is fresh (under 20 s). */
    fun age(f: EmFix, nowMs: Long): String? {
        val s = (nowMs - f.timeMs) / 1000
        return when {
            f.timeMs <= 0 || s < 20 -> null
            s < 120 -> tr("{0} s old", s)
            s < 7200 -> tr("{0} min old", s / 60)
            else -> tr("{0} h old", s / 3600)
        }
    }
}

/** Sunrise and sunset of the local day at a place, and what that means now. */
object Daylight {
    class Sun(val riseMs: Long, val setMs: Long)

    /** Null in the polar day or night. The day is the local solar one, as in the battery planner. */
    fun of(lat: Double, lon: Double, nowMs: Long): Sun? {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = nowMs + (lon / 15.0 * 3_600_000).toLong()
        val doy = cal.get(Calendar.DAY_OF_YEAR)
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        val midnight = cal.timeInMillis
        val g = 2 * Math.PI / 365 * (doy - 1)
        val eqTime = 229.18 * (0.000075 + 0.001868 * cos(g) - 0.032077 * sin(g) - 0.014615 * cos(2 * g) - 0.040849 * sin(2 * g))
        val decl = 0.006918 - 0.399912 * cos(g) + 0.070257 * sin(g) - 0.006758 * cos(2 * g) + 0.000907 * sin(2 * g) -
            0.002697 * cos(3 * g) + 0.00148 * sin(3 * g)
        val latR = Math.toRadians(lat)
        val cosH = (cos(Math.toRadians(90.833)) / (cos(latR) * cos(decl))) - tan(latR) * tan(decl)
        if (cosH < -1 || cosH > 1) return null
        val ha = Math.toDegrees(acos(cosH))
        val rise = midnight + ((720 - 4 * (lon + ha) - eqTime) * 60_000).toLong()
        val set = midnight + ((720 - 4 * (lon - ha) - eqTime) * 60_000).toLong()
        return Sun(rise, set)
    }

    /** One line: "Sunset in 2 h 10", "Dark in 25 min", "Dark. Sunrise in 9 h 30". [warn] in the last hour and after. */
    class Line(val text: String, val warn: Boolean)

    fun line(lat: Double, lon: Double, nowMs: Long): Line? {
        val s = of(lat, lon, nowMs) ?: return null
        fun span(ms: Long): String {
            val m = (ms / 60_000).toInt()
            return if (m < 60) tr("{0} min", m) else tr("{0} h {1}", m / 60, String.format(Locale.US, "%02d", m % 60))
        }
        return when {
            nowMs < s.riseMs -> Line(tr("Dark. Sunrise in {0}", span(s.riseMs - nowMs)), true)
            nowMs < s.setMs -> Line(tr("Sunset in {0}", span(s.setMs - nowMs)), s.setMs - nowMs < 3_600_000)
            else -> {
                val next = of(lat, lon, nowMs + 86_400_000L)
                Line(if (next != null) tr("Dark. Sunrise in {0}", span(next.riseMs - nowMs)) else tr("The sun is down"), true)
            }
        }
    }
}

/** The kinds of road Garud tells apart: one a car can surely use, and a track that may need a 4x4. */
enum class RoadKind(val code: String) { ROAD("r"), TRACK("t") }

/** One road: [pts] holds lat, lon, lat, lon … along it. */
class Road(val id: Long, val kind: RoadKind, val name: String, val pts: DoubleArray) {
    val size: Int get() = pts.size / 2
}

/** What a shelter is: a mountain hut (often staffed in season), or an open hut or shelter. */
enum class ShelterKind(val code: String) { HUT("h"), SHELTER("s") }

data class Shelter(val id: Long, val kind: ShelterKind, val name: String, val lat: Double, val lon: Double, val eleM: Double?, val phone: String)

/** One place that helps, as the page shows it. [climbM] is up (+) or down (-) from the pilot; null when not known. */
data class HelpPlace(
    val title: String, val name: String, val distM: Double, val bearing: Double, val climbM: Double?,
    val walkMin: Int?, val phone: String = "", val lat: Double = 0.0, val lon: Double = 0.0
)

object EmergencyPlaces {
    const val CREDIT = "Roads and huts © OpenStreetMap contributors"
    const val ROAD_RADIUS_M = 6_000
    const val SHELTER_RADIUS_M = 40_000

    private val ROADS = setOf("motorway", "trunk", "primary", "secondary", "tertiary", "unclassified", "residential",
        "motorway_link", "trunk_link", "primary_link", "secondary_link", "tertiary_link", "living_street")

    /** The two questions for an area: roads and tracks close by, huts and shelters further out. */
    fun queries(lat: Double, lon: Double, roadM: Int = ROAD_RADIUS_M, shelterM: Int = SHELTER_RADIUS_M): List<String> = listOf(
        String.format(Locale.US, "[out:json][timeout:90];way[\"highway\"~\"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|track)(_link)?$\"](around:%d,%.5f,%.5f);out geom qt;",
            roadM, lat, lon),
        String.format(Locale.US, "[out:json][timeout:90];(nwr[\"tourism\"~\"^(alpine_hut|wilderness_hut)$\"](around:%d,%.5f,%.5f);nwr[\"amenity\"=\"shelter\"][\"shelter_type\"~\"^(basic_hut|lean_to|weather_shelter|rock_shelter)$\"](around:%d,%.5f,%.5f););out center tags qt;",
            shelterM, lat, lon, shelterM, lat, lon)
    )

    /** Reads an Overpass answer ("out geom"): every way a car or a 4x4 may use. Private and closed ways are left out. */
    fun roadsFromOverpass(body: String): List<Road> {
        val els = JSONObject(body).optJSONArray("elements") ?: return emptyList()
        val out = ArrayList<Road>()
        for (i in 0 until els.length()) {
            val e = els.optJSONObject(i) ?: continue
            if (e.optString("type") != "way") continue
            val tags = e.optJSONObject("tags") ?: continue
            val hw = tags.optString("highway")
            val kind = when {
                hw in ROADS -> RoadKind.ROAD
                hw == "track" -> RoadKind.TRACK
                else -> continue
            }
            if (tags.optString("access") in setOf("no", "private")) continue
            if (tags.optString("tunnel").let { it.isNotEmpty() && it != "no" }) continue
            val g = e.optJSONArray("geometry") ?: continue
            if (g.length() < 2) continue
            val pts = DoubleArray(g.length() * 2)
            var ok = true
            for (k in 0 until g.length()) {
                val p = g.optJSONObject(k)
                if (p == null) { ok = false; break }
                pts[2 * k] = p.optDouble("lat"); pts[2 * k + 1] = p.optDouble("lon")
            }
            if (!ok || pts.any { it.isNaN() }) continue
            out += Road(e.optLong("id"), kind, tags.optString("name").ifEmpty { tags.optString("ref") }, pts)
        }
        return out
    }

    /** Reads an Overpass answer ("out center tags"): mountain huts and open shelters. */
    fun sheltersFromOverpass(body: String): List<Shelter> {
        val els = JSONObject(body).optJSONArray("elements") ?: return emptyList()
        val out = ArrayList<Shelter>()
        for (i in 0 until els.length()) {
            val e = els.optJSONObject(i) ?: continue
            val tags = e.optJSONObject("tags") ?: continue
            val c = e.optJSONObject("center")
            val la = if (c != null) c.optDouble("lat") else e.optDouble("lat")
            val lo = if (c != null) c.optDouble("lon") else e.optDouble("lon")
            if (la.isNaN() || lo.isNaN()) continue
            if (tags.optString("access") in setOf("no", "private")) continue
            if (tags.optString("abandoned") == "yes" || tags.optString("ruins") == "yes") continue
            val kind = when {
                tags.optString("tourism") == "alpine_hut" -> ShelterKind.HUT
                tags.optString("tourism") == "wilderness_hut" || tags.optString("amenity") == "shelter" -> ShelterKind.SHELTER
                else -> continue
            }
            val ele = tags.optString("ele").replace(',', '.').toDoubleOrNull()
            val phone = tags.optString("phone").ifEmpty { tags.optString("contact:phone") }.split(';').first().trim()
            // The id alone is not unique across nodes, ways and relations: the first letter of the type is added.
            val id = e.optLong("id") * 4 + when (e.optString("type")) { "node" -> 0; "way" -> 1; else -> 2 }
            out += Shelter(id, kind, tags.optString("name"), la, lo, ele, phone)
        }
        return out
    }

    // ---------- the saved form: positions as whole numbers of 1e-5 degrees ----------

    private fun e5(v: Double) = (v * 1e5).roundToInt()

    fun roadsToJson(items: List<Road>): JSONArray = JSONArray().apply {
        for (r in items) {
            val p = JSONArray()
            for (v in r.pts) p.put(e5(v))
            put(JSONObject().put("i", r.id).put("k", r.kind.code).put("n", r.name).put("p", p))
        }
    }

    fun roadsFromJson(a: JSONArray): List<Road> = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { o ->
        val p = o.optJSONArray("p") ?: return@mapNotNull null
        if (p.length() < 4) return@mapNotNull null
        val kind = RoadKind.entries.firstOrNull { it.code == o.optString("k") } ?: return@mapNotNull null
        Road(o.optLong("i"), kind, o.optString("n"), DoubleArray(p.length()) { p.optInt(it) / 1e5 })
    }

    fun sheltersToJson(items: List<Shelter>): JSONArray = JSONArray().apply {
        for (s in items) {
            val o = JSONObject().put("i", s.id).put("k", s.kind.code).put("n", s.name).put("a", e5(s.lat)).put("o", e5(s.lon))
            s.eleM?.let { o.put("e", it.roundToInt()) }
            if (s.phone.isNotEmpty()) o.put("t", s.phone)
            put(o)
        }
    }

    fun sheltersFromJson(a: JSONArray): List<Shelter> = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { o ->
        val kind = ShelterKind.entries.firstOrNull { it.code == o.optString("k") } ?: return@mapNotNull null
        Shelter(o.optLong("i"), kind, o.optString("n"), o.optInt("a") / 1e5, o.optInt("o") / 1e5,
            if (o.has("e")) o.optDouble("e") else null, o.optString("t"))
    }

    // ---------- finding ----------

    /** The nearest point of a road to the pilot: distance in metres and where it is. Flat-earth maths, fine for a few km. */
    class Near(val road: Road, val distM: Double, val lat: Double, val lon: Double)

    fun nearest(roads: List<Road>, lat: Double, lon: Double, kind: RoadKind? = null): Near? {
        val kx = 111_320.0 * cos(Math.toRadians(lat)); val ky = 110_540.0
        var best: Near? = null
        for (r in roads) {
            if (kind != null && r.kind != kind) continue
            for (i in 0 until r.size - 1) {
                val ax = (r.pts[2 * i + 1] - lon) * kx; val ay = (r.pts[2 * i] - lat) * ky
                val bx = (r.pts[2 * i + 3] - lon) * kx; val by = (r.pts[2 * i + 2] - lat) * ky
                val dx = bx - ax; val dy = by - ay
                val len2 = dx * dx + dy * dy
                val t = if (len2 <= 0.0) 0.0 else max(0.0, min(1.0, -(ax * dx + ay * dy) / len2))
                val px = ax + t * dx; val py = ay + t * dy
                val d = sqrt(px * px + py * py)
                if (best == null || d < best.distM) best = Near(r, d, lat + py / ky, lon + px / kx)
            }
        }
        return best
    }

    /**
     * Minutes on foot, a rough guide: the straight line made a third longer for the path, 4 km/h, an hour for each
     * 400 m up and for each 800 m down, to the next five minutes. Null beyond 25 km: nobody walks that hurt.
     */
    fun walkMin(distM: Double, climbM: Double?): Int? {
        if (distM > 25_000) return null
        val up = max(0.0, climbM ?: 0.0); val down = max(0.0, -(climbM ?: 0.0))
        val min = distM * 1.3 / 4000.0 * 60 + up / 400.0 * 60 + down / 800.0 * 60
        return max(5, (min / 5.0).roundToInt() * 5)
    }

    private fun place(title: String, name: String, lat: Double, lon: Double, toLat: Double, toLon: Double, altM: Double?, eleM: Double?, phone: String = ""): HelpPlace {
        val d = Stats.haversine(lat, lon, toLat, toLon)
        val climb = if (altM != null && eleM != null && eleM != 0.0) eleM - altM else null
        return HelpPlace(title, name, d, WindEstimator.bearing(lat, lon, toLat, toLon), climb, walkMin(d, climb), phone, toLat, toLon)
    }

    /**
     * What the page lists, nearest first within each kind: the nearest road (and the nearest track when it is
     * clearly nearer), up to two landing fields, and up to three huts or shelters.
     * [groundAt] is the saved terrain, null where none: it gives a road and a hut without a height theirs.
     */
    fun help(
        fix: EmFix, roads: List<Road>, shelters: List<Shelter>, fields: List<LandingField>,
        groundAt: (Double, Double) -> Double? = { _, _ -> null }
    ): List<HelpPlace> {
        val out = ArrayList<HelpPlace>()
        val alt = fix.altM ?: groundAt(fix.lat, fix.lon)
        val road = nearest(roads, fix.lat, fix.lon, RoadKind.ROAD)
        val track = nearest(roads, fix.lat, fix.lon, RoadKind.TRACK)
        if (road != null) out += place(tr("Nearest road"), road.road.name, fix.lat, fix.lon, road.lat, road.lon, alt, groundAt(road.lat, road.lon))
        if (track != null && (road == null || track.distM < road.distM * 0.6))
            out += place(tr("Nearest track"), track.road.name, fix.lat, fix.lon, track.lat, track.lon, alt, groundAt(track.lat, track.lon))
        fields.map { it to Stats.haversine(fix.lat, fix.lon, it.lat, it.lon) }.filter { it.second < 25_000 }.sortedBy { it.second }.take(2)
            .forEach { (f, _) -> out += place(tr("Landing field"), f.name, fix.lat, fix.lon, f.lat, f.lon, alt, f.alt.takeIf { it != 0.0 } ?: groundAt(f.lat, f.lon)) }
        fun title(k: ShelterKind) = when (k) { ShelterKind.HUT -> tr("Mountain hut"); ShelterKind.SHELTER -> tr("Open shelter") }
        val byDist = shelters.map { it to Stats.haversine(fix.lat, fix.lon, it.lat, it.lon) }.sortedBy { it.second }
        byDist.take(3)
            .forEach { (s, _) -> out += place(title(s.kind), s.name, fix.lat, fix.lon, s.lat, s.lon, alt, s.eleM ?: groundAt(s.lat, s.lon), s.phone) }
        return out
    }

    /** "1.2 km NE · 180 m down · about 35 min on foot". */
    fun line(p: HelpPlace): String {
        val parts = ArrayList<String>()
        val dist = if (p.distM < 1000) tr("{0} m", (p.distM / 10).roundToInt() * 10) else tr("{0} km", String.format(Locale.US, "%.1f", p.distM / 1000))
        parts += dist + " " + compass(p.bearing)
        p.climbM?.let { c ->
            val m = (abs(c) / 10).roundToInt() * 10
            if (m >= 30) parts += if (c > 0) tr("{0} m up", m) else tr("{0} m down", m)
        }
        p.walkMin?.let { parts += if (it < 90) tr("about {0} min on foot", it) else tr("about {0} h on foot", ((it / 30.0).roundToInt() / 2.0).let { h -> if (h % 1.0 == 0.0) h.toInt().toString() else h.toString() }) }
        return parts.joinToString(" · ")
    }
}

/*
 * What to do, in short plain lines. The wording is the project's own, from what flying schools and rescue services
 * teach; it has not been read by an instructor or a rescue service yet. Each card is a title and its lines.
 */
class EmergencyCard(val key: String, val title: String, val lines: List<String>)

object EmergencyAdvice {
    fun cards(): List<EmergencyCard> = listOf(
        EmergencyCard("tree", tr("Hanging in a tree"), listOf(
            tr("Secure yourself first. Hold the trunk or a strong branch and tie yourself to it with a sling, a strap or a spare line before anything else."),
            tr("Stay in the harness and keep the helmet on. Do not unclip and do not climb down: most injuries in tree landings happen on the way down."),
            tr("Do not pull on the wing or the lines to get free. The wing may be all that holds you."),
            tr("Call, say that you hang in a tree and how high, and wait for rescuers with ropes."))),
        EmergencyCard("water", tr("Landed in water"), listOf(
            tr("Get out of the harness at once: chest strap and both leg straps. A back protector floats and can turn you face down."),
            tr("Swim away from the wing and the lines, upwind or upstream. Never swim through the lines: they wrap round legs."),
            tr("In a river or in surf, let the wing go. It fills with water and pulls you with it."),
            tr("Once out: get warm and dry first, then call."))),
        EmergencyCard("power", tr("In or near a power line"), listOf(
            tr("Do not move and touch nothing, least of all two things at once."),
            tr("Keep everybody away. Nobody may touch you, the wing or the lines until the power company has said the line is off."),
            tr("Call the emergency number and say \u201cparaglider in a power line\u201d. They have the line switched off."),
            tr("A wing lying over a line stays there. Do not pull it down."))),
        EmergencyCard("hurt", tr("Hurt and alone"), listOf(
            tr("Call first, while you can. Give the position above, what happened, and that you are a paraglider pilot."),
            tr("If your back or neck hurts, do not move unless the place itself is dangerous."),
            tr("Stop heavy bleeding by pressing hard on it."),
            tr("Keep warm: the wing is a blanket and a windbreak. Lay out something bright so you can be seen from the air."),
            tr("Save the phone: screen dim, other apps closed. Send your position to your contact before the battery is gone."))),
        EmergencyCard("fine", tr("Down hard, but fine"), listOf(
            tr("Bunch up the wing straight away. A wing left spread on the ground tells other pilots and rescuers that you need help."),
            tr("Tell your contact or your group that you are fine, so nobody starts a search."),
            tr("Check yourself again after ten minutes. A hard landing can hide an injury at first."))),
        EmergencyCard("heli", tr("A helicopter is coming"), listOf(
            tr("Roll the wing into a ball and kneel on it, or put it in the bag. Rotor wash lifts a loose wing into the rotor."),
            tr("Hold on to everything loose: helmet, gloves, bags."),
            tr("Both arms up like a Y means \u201cyes, I need help\u201d. One arm up and one down means \u201cno, I am fine\u201d."),
            tr("Stay where you are, crouch, and let the crew come to you. Never walk towards the tail."))),
        EmergencyCard("signal", tr("No signal"), listOf(
            tr("Call the emergency number anyway. An emergency call may go through another network where yours has no cover."),
            tr("A text needs less signal than a call. Try texting your position to your contact."),
            tr("Go higher or into the open if you can do so safely. A ridge often has cover where the valley has none."),
            tr("Some newer phones can text the emergency services by satellite. Look under \u201cSafety and emergency\u201d in the phone's settings before you need it."),
            tr("Save the battery: screen dim, other apps closed, the phone warm inside your jacket."),
            tr("A satellite messenger or beacon works where phones do not. Carry one for remote flying."))),
        EmergencyCard("whistle", tr("Signals without a phone"), listOf(
            tr("Alpine distress signal: six whistle blasts, shouts or flashes of light in one minute, then a minute's pause. Repeat."),
            tr("The answer is three in a minute: someone has heard you."),
            tr("To a helicopter: both arms up means yes, one up and one down means no.")))
    )
}

/** Step 23, second part: how old the saved data under a warning is. */
object DataAge {
    const val OLD_DAYS = 28

    /** Whole days since [savedMs]; null when nothing is saved. */
    fun days(savedMs: Long?, nowMs: Long): Int? {
        if (savedMs == null || savedMs <= 0) return null
        return ((nowMs - savedMs) / 86_400_000.0).roundToInt().coerceAtLeast(0)
    }

    /** "today", "yesterday", "12 days ago". */
    fun ago(days: Int): String = when (days) {
        0 -> tr("today")
        1 -> tr("yesterday")
        else -> tr("{0} days ago", days)
    }

    fun old(days: Int?) = days != null && days > OLD_DAYS
}

/** The tone of the distress signal: about 3 kHz, where small phone speakers are loudest and the ear is keenest. */
object DistressTone {
    const val RATE = 44_100
    const val HZ = 3_000.0

    /** [ms] of the tone as 16-bit samples, with short fades so it does not click. */
    fun pcm(ms: Long): ShortArray {
        val n = (RATE * ms / 1000).toInt()
        val fade = RATE / 100
        return ShortArray(n) { i ->
            val edge = minOf(1.0, i / fade.toDouble(), (n - 1 - i) / fade.toDouble())
            (kotlin.math.sin(2 * Math.PI * HZ * i / RATE) * edge * Short.MAX_VALUE * 0.95).toInt().toShort()
        }
    }
}

/** Low power on the Emergency page: what Garud itself stops, and what it tells the pilot to do by hand. */
object EmergencySaver {
    /** The screen as dark as it stays readable in the shade. */
    const val BRIGHTNESS = 0.03f
    /** A position every two minutes is enough for someone who has landed. */
    const val GPS_EVERY_MS = 120_000L

    fun advice(recording: Boolean = false): List<String> = listOf(
        if (recording) tr("A flight is still being recorded, with the GPS once a second. Stop the recording to save more.")
        else tr("Garud now asks for your position every two minutes only, and has stopped its light and sound."),
        tr("An app cannot close other apps or switch the phone's own battery saver on. The button above opens it: switch it on there."),
        tr("Switch off Wi-Fi and Bluetooth. Leave mobile data and the phone itself on: rescuers may call back, and can sometimes find the phone."),
        tr("Lock the screen between calls and keep the phone warm inside your jacket. Cold empties a battery fast.")
    )
}
