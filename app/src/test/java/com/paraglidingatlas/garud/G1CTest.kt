package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AtlasJson
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.SiteGeo
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.game.ActivityKind
import com.paraglidingatlas.garud.game.Award
import com.paraglidingatlas.garud.game.FlightCore
import com.paraglidingatlas.garud.game.FlightFacts
import com.paraglidingatlas.garud.game.FlightInputs
import com.paraglidingatlas.garud.game.GameFacts
import com.paraglidingatlas.garud.game.GameFlightRow
import com.paraglidingatlas.garud.game.GameState
import com.paraglidingatlas.garud.game.GameVerdict
import com.paraglidingatlas.garud.game.GoodCallFact
import com.paraglidingatlas.garud.game.JudgeSource
import com.paraglidingatlas.garud.game.JudgeState
import com.paraglidingatlas.garud.game.Passport
import com.paraglidingatlas.garud.game.Season
import com.paraglidingatlas.garud.game.Trust
import com.paraglidingatlas.garud.game.ZoneCountry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** G1, builder C: the passport stamp rule, countries, stamps and regions, places flown, "On this day", the season. */
class G1CTest {
    private val atlasText = File("src/main/assets/sites/atlas.json").readText()
    private val atlas = AtlasJson.parse(atlasText)
    private val sites = atlas.sites
    private val utc: ZoneId = ZoneOffset.UTC

    /** A point [km] north of ([lat], [lon]). */
    private fun north(lat: Double, lon: Double, km: Double) = (lat + km / 111.195) to lon

    // ---------- the stamp rule ----------

    @Test
    fun aSiteWithTakeOffsStampsWithinFiveKmOfOne() {
        val kerio = atlas.site("kerio-valley")!!
        val to = kerio.takeoffs.first()
        assertEquals("kerio-valley", north(to.lat, to.lon, 4.5).let { SiteGeo.stampAt(sites, it.first, it.second) }?.id)
        // 8 km from the take-off: "You are at" still says Kerio (15 km), but no stamp.
        val far = north(to.lat, to.lon, -8.0)
        assertEquals("kerio-valley", SiteGeo.atSite(sites, far.first, far.second)?.id)
        assertNull(SiteGeo.stampAt(sites, far.first, far.second))
        assertEquals(5_000.0, SiteGeo.stampRadiusM(kerio), 0.0)
    }

    @Test
    fun anAreaOnlySiteStampsWithinItsRadiusDefaultFifteenKm() {
        val chyulu = atlas.site("chyulu-hills")!!
        assertTrue(chyulu.takeoffs.isEmpty())
        assertEquals(15_000.0, SiteGeo.stampRadiusM(chyulu), 0.0)
        north(chyulu.areaLat, chyulu.areaLon, 12.0).let { assertEquals("chyulu-hills", SiteGeo.stampAt(sites, it.first, it.second)?.id) }
        north(chyulu.areaLat, chyulu.areaLon, 16.0).let { assertNull(SiteGeo.stampAt(sites, it.first, it.second)) }
        // Nairobi is no Atlas site.
        assertNull(SiteGeo.stampAt(sites, -1.286, 36.817))
    }

    @Test
    fun overlappingAreasGoToTheNearestSite() {
        val kijabe = atlas.site("kijabe-hill")!!
        val longonot = atlas.site("mount-longonot")!!
        // Both are within 15 km of a point between them: the nearer wins.
        val p = (kijabe.areaLat * 0.7 + longonot.areaLat * 0.3) to (kijabe.areaLon * 0.7 + longonot.areaLon * 0.3)
        assertEquals("kijabe-hill", SiteGeo.stampAt(sites, p.first, p.second)?.id)
    }

    @Test
    fun theGuideCanGiveAnAreaRadiusAndRefusesABadOne() {
        val g = AtlasJson.parse("""{"version":9,"regions":[{"id":"r","name":"R","country":"Kenya","sites":[
            {"id":"s","name":"S","area":{"lat":1,"lon":2,"radiusKm":3}}]}]}""")
        val s = g.site("s")!!
        assertEquals(3.0, s.areaRadiusKm!!, 0.0)
        assertEquals("KE", s.countryCode)
        assertEquals("KE", g.region("r")!!.countryCode)
        north(1.0, 2.0, 2.5).let { assertEquals("s", SiteGeo.stampAt(g.sites, it.first, it.second)?.id) }
        north(1.0, 2.0, 4.0).let { assertNull(SiteGeo.stampAt(g.sites, it.first, it.second)) }
        assertNull(AtlasJson.parseOrNull("""{"version":9,"regions":[{"id":"r","name":"R","sites":[{"id":"s","name":"S","area":{"lat":1,"lon":2,"radiusKm":0}}]}]}"""))
        assertNull(AtlasJson.parseOrNull("""{"version":9,"regions":[{"id":"r","name":"R","sites":[{"id":"s","name":"S","area":{"lat":1,"lon":2,"radiusKm":80}}]}]}"""))
        assertNull(AtlasJson.parseOrNull("""{"version":9,"regions":[{"id":"r","name":"R","countryCode":"KEN"}]}"""))
        // A name that is no country gives no code.
        assertEquals("", AtlasJson.parse("""{"version":9,"regions":[{"id":"r","name":"R","country":"Atlantis"}]}""").region("r")!!.countryCode)
    }

    @Test
    fun gameFactsUseTheStampRuleFromCoordinatesOnly() {
        val to = atlas.site("kerio-valley")!!.takeoffs.first()
        fun core(id: String, t: Long, p: Pair<Double, Double>) =
            FlightCore(id, t, t + 3_600_000, p.first, p.second, 3600, emptyList(), true, false, 0.0, 0, 0.0)
        val near = north(to.lat, to.lon, 3.0)
        val far = north(to.lat, to.lon, 9.0)
        val chyulu = atlas.site("chyulu-hills")!!.let { north(it.areaLat, it.areaLon, 10.0) }
        val facts = GameFacts.build(listOf(FlightInputs(core("a", 1_000, near)), FlightInputs(core("b", 2_000, far)), FlightInputs(core("c", 3_000, chyulu))),
            emptyList(), emptyList(), 0L, null, sites).associateBy { it.id }
        assertEquals("kerio-valley", facts["a"]!!.atlasSiteId)
        assertEquals("kenya", facts["a"]!!.atlasRegionId)
        assertNull(facts["b"]!!.atlasSiteId)
        assertEquals("chyulu-hills", facts["c"]!!.atlasSiteId)
        // The cache holds no site: a guide update or the new rule needs no new facts version.
        assertFalse(GameFacts.coreJson(core("a", 1_000, near)).toString().contains("atlas"))
    }

    // ---------- countries ----------

    @Test
    fun countryFromTheAtlasRegionElseFromTheForecastZone() {
        val to = atlas.site("bir-billing")!!.takeoffs.first()
        assertEquals("IN", Passport.countryOf(to.lat, to.lon, sites, "Europe/London"))
        val kerio = atlas.site("kerio-valley")!!.takeoffs.first()
        assertEquals("KE", Passport.countryOf(kerio.lat, kerio.lon, sites, null))
        assertEquals("KE", Passport.countryOf(-1.286, 36.817, sites, "Africa/Nairobi"))
        assertEquals("CH", Passport.countryOf(46.0, 8.0, sites, "Europe/Zurich"))
        assertEquals("NO", Passport.countryOf(61.0, 8.0, sites, "Europe/Oslo"))
        assertEquals("IN", Passport.countryOf(30.0, 78.0, sites, "Asia/Calcutta"))
        assertEquals("NP", Passport.countryOf(28.2, 83.9, sites, "Asia/Kathmandu"))
        assertEquals("FR", Passport.countryOf(45.9, 6.9, sites, " Europe/Paris "))
        assertNull(Passport.countryOf(46.0, 8.0, sites, null))
        assertNull(Passport.countryOf(46.0, 8.0, sites, "UTC"))
        assertNull(Passport.countryOf(46.0, 8.0, sites, "Mars/Olympus"))
        assertNull(Passport.countryOf(46.0, 8.0, sites, ""))
    }

    @Test
    fun theZoneTableIsWholeAndClean() {
        assertTrue(ZoneCountry.size >= 400)
        val known = ZoneId.getAvailableZoneIds()
        val zones = listOf("Africa/Nairobi", "Asia/Kolkata", "America/Lima", "Asia/Almaty", "Europe/Berlin", "America/Argentina/Mendoza",
            "Pacific/Auckland", "Australia/Sydney", "America/Sao_Paulo", "Asia/Kathmandu", "Europe/Ljubljana")
        zones.forEach { assertTrue(it, it in known) }
        assertEquals(listOf("KE", "IN", "PE", "KZ", "DE", "AR", "NZ", "AU", "BR", "NP", "SI"), zones.map { ZoneCountry.of(it) })
    }

    // ---------- the guide ----------

    @Test
    fun theGuideHasTheNewsletterFieldEmptyAndCountryCodes() {
        assertTrue(atlas.version >= 3)
        assertTrue(atlasText.contains("\"newsletter\""))
        assertEquals("", atlas.newsletter)
        assertEquals(mapOf("kenya" to "KE", "bir-billing" to "IN", "panchgani" to "IN", "kazakhstan" to "KZ", "peru" to "PE"),
            atlas.regions.associate { it.id to it.countryCode })
        assertEquals(atlasText, File("../web/sites/atlas.json").readText())
        assertNull(AtlasJson.parseOrNull("""{"version":9,"newsletter":"http://example.com","regions":[{"id":"r","name":"R"}]}"""))
        assertEquals("https://example.com/n", AtlasJson.parse("""{"version":9,"newsletter":"https://example.com/n","regions":[{"id":"r","name":"R"}]}""").newsletter)
    }

    // ---------- stamps and regions ----------

    private fun award(rule: String, each: String?, ms: Long, history: Boolean = false, retired: Boolean = false, flight: String = "f$ms") =
        Award(key = "$rule:$each", ruleId = rule, rev = 1, each = each, evidenceIds = listOf(flight), evidenceMs = ms, awardedMs = ms,
            history = history, retired = retired)

    @Test
    fun stampsComeFromTheSiteAwardsOnly() {
        val st = GameState(awards = listOf(
            award("atlas-site", "kerio-valley", 2_000, history = true), award("atlas-site", "chyulu-hills", 1_000),
            award("atlas-region", "kenya", 1_000), award("atlas-site", "panchgani", 3_000, retired = true),
            award("atlas-site", "gone-site", 4_000), award("sites", null, 5_000)))
        val stamps = Passport.stamps(st)
        assertEquals(setOf("kerio-valley", "chyulu-hills", "gone-site"), stamps.keys)
        assertTrue(stamps.getValue("kerio-valley").history)
        assertEquals("f2000", stamps.getValue("kerio-valley").flightId)
        assertEquals("atlas-site:kerio-valley", stamps.getValue("kerio-valley").awardKey)
        // A site no longer in the guide is not counted.
        assertEquals(2, Passport.stampCount(atlas, stamps))
        assertEquals("Atlas passport: 2 stamps", Passport.hubText(2))
        assertEquals("Atlas passport: 1 stamp", Passport.hubText(1))
        val views = Passport.regions(atlas, stamps)
        assertEquals("kenya", views.first().region.id)
        assertEquals("Kenya: 2 of 6 sites", views.first().countText)
        assertEquals(listOf("chyulu-hills", "kerio-valley"), views.first().stamped.map { it.first.id })
        assertEquals(listOf("kazakhstan", "peru"), views.takeLast(2).map { it.region.id })
        assertTrue(views.takeLast(2).all { it.comingSoon })
        assertEquals("Bir Billing: 0 of 1 site", views.first { it.region.id == "bir-billing" }.countText)
        // G1 review: only regions with a stamp get a count; the rest are listed by name under "Other Atlas regions".
        assertEquals(listOf("kenya"), Passport.withStamps(views).map { it.region.id })
        assertEquals(views.size - 1, Passport.others(views).size)
        assertTrue("bir-billing" in Passport.others(views).map { it.region.id })
        assertTrue(Passport.stamps(null).isEmpty())
        assertEquals(listOf("Chyulu Hills", "Kerio Valley"), Passport.stampPoints(atlas, stamps).map { it.second }.sorted())
    }

    // ---------- where you have flown ----------

    private fun entry(id: String, ms: Long, lat: Double?, lon: Double?, sample: Boolean = false, site: String = "") =
        LogbookEntry(id, ms, 1800, 1f, 1000, null, site, "", "", sample, false, lat, lon)

    @Test
    fun takeOffsAreRealFirstFixesOncePerPlace() {
        val es = listOf(entry("a", 1, 0.6568, 35.5112), entry("b", 2, 0.65681, 35.51121), entry("c", 3, 1.0, 2.0, sample = true),
            entry("d", 4, null, null), entry("e", 5, 32.0, 76.7), entry("m", 6, 10.0, 10.0))
        val pts = Passport.takeoffs(es, excluded = setOf("m"))
        assertEquals(listOf(0.6568 to 35.5112, 32.0 to 76.7), pts.map { it[0] to it[1] })
    }

    // ---------- on this day ----------

    @Test
    fun onThisDayIsExactlyWholeYearsAgo() {
        fun ms(y: Int, m: Int, d: Int, h: Int = 10) = LocalDate.of(y, m, d).atTime(h, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val today = LocalDate.of(2026, 12, 25)
        val fs = listOf("old" to ms(2023, 12, 25), "late" to ms(2025, 12, 25, 15), "early" to ms(2025, 12, 25, 9),
            "today" to ms(2026, 12, 25), "near" to ms(2025, 12, 24))
        val m = Passport.onThisDay(fs, today, utc)!!
        assertEquals("early", m.id)
        assertEquals(1, m.years)
        assertEquals("1 year ago today", Passport.memoryText(m))
        assertEquals(3, Passport.onThisDay(listOf("old" to ms(2023, 12, 25)), today, utc)!!.years)
        assertEquals("3 years ago today", Passport.memoryText(Passport.onThisDay(listOf("old" to ms(2023, 12, 25)), today, utc)!!))
        assertNull(Passport.onThisDay(listOf("today" to ms(2026, 12, 25), "near" to ms(2025, 12, 24)), today, utc))
        // 29 February comes back only on a 29 February.
        val leap = listOf("leap" to ms(2024, 2, 29))
        assertNull(Passport.onThisDay(leap, LocalDate.of(2025, 2, 28), utc))
        assertNull(Passport.onThisDay(leap, LocalDate.of(2025, 3, 1), utc))
        assertEquals(4, Passport.onThisDay(leap, LocalDate.of(2028, 2, 29), utc)!!.years)
        // The phone's calendar: 23:30 UTC on 24 Dec is 25 Dec in Nairobi.
        val nairobi = ZoneId.of("Africa/Nairobi")
        assertEquals("x", Passport.onThisDay(listOf("x" to LocalDate.of(2025, 12, 24).atTime(23, 30).toInstant(ZoneOffset.UTC).toEpochMilli()), today, nairobi)?.id)
    }

    // ---------- the season ----------

    private val day = 86_400_000L
    private fun dms(d: LocalDate) = d.atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun row(
        id: String, d: LocalDate, gate: GameVerdict = GameVerdict.FULL, airtimeS: Long = 3600, site: String = "s-$id",
        gain: Double = 0.0, xc: Double = 0.0, preflight: Boolean = false, ready: Boolean = false, rated: Boolean = false,
        trust: Trust = Trust.RECORDED
    ) = GameFlightRow(FlightFacts(
        id = id, takeoffMs = dms(d), landingMs = dms(d) + airtimeS * 1000, airtimeS = airtimeS, trust = trust, baro = true, pulse = false,
        lat = 0.0, lon = 0.0, siteKey = site, atlasSiteId = null, atlasRegionId = null, xcFreeKm = xc, thermals = 0, bestGainM = gain,
        rated = rated, judgeState = JudgeState.JUDGED, judgeSource = JudgeSource.SEEN, verdict = Verdict.GO, gameVerdict = Verdict.GO,
        readinessBefore = ready, habitsBefore = if (preflight) setOf(ActivityKind.PREFLIGHT_DONE) else emptySet(), liveTracking = false,
        tour = null, sivCourse = false, taskGoalKm = null, segmentsKept = 1, dropped = emptyList(), currency = emptySet(), newSite = false,
        landedBeforeSunset = true, held = emptySet(), heldReleased = false, day = d.toString()
    ), gate, null)

    @Test
    fun theSeasonCountsOnlyFlightsThatEarnAndPicksMomentsFromFullOnes() {
        val season = Season.of(LocalDate.of(2026, 12, 25), southern = false)
        assertEquals(LocalDate.of(2026, 1, 1), season.start)
        val rows = listOf(
            row("a", LocalDate.of(2026, 3, 1), airtimeS = 7200, site = "k1", gain = 400.0),
            row("b", LocalDate.of(2026, 4, 1), gate = GameVerdict.GREEN_ONLY, airtimeS = 9000, site = "k1", gain = 900.0, xc = 30.0),
            row("red", LocalDate.of(2026, 5, 1), gate = GameVerdict.NOTHING, airtimeS = 20_000),
            row("pend", LocalDate.of(2026, 5, 2), gate = GameVerdict.PENDING),
            row("held", LocalDate.of(2026, 5, 3), gate = GameVerdict.HELD),
            row("c", LocalDate.of(2026, 6, 1), airtimeS = 1800, site = "k2", xc = 12.0),
            row("last", LocalDate.of(2025, 6, 1), airtimeS = 99_000)
        )
        val stamps = mapOf("kerio-valley" to Passport.Stamp("kerio-valley", "a", dms(LocalDate.of(2026, 3, 1)), false, "atlas-site:kerio-valley"),
            "panchgani" to Passport.Stamp("panchgani", "x", dms(LocalDate.of(2024, 1, 1)), true, "atlas-site:panchgani"))
        val calls = listOf(GoodCallFact("1", dms(LocalDate.of(2026, 2, 2))), GoodCallFact("2", dms(LocalDate.of(2026, 2, 2)) + 3_600_000),
            GoodCallFact("3", dms(LocalDate.of(2025, 2, 2))))
        val s = Passport.season(rows, stamps, calls, "UTC", season, utc)
        assertEquals(3, s.flights)
        assertEquals(7200L + 9000 + 1800, s.airtimeS)
        assertEquals(2, s.sites)
        assertEquals(listOf("kerio-valley"), s.stamps.map { it.siteId })
        assertEquals(1, s.goodCalls) // one a day
        val h = s.highlights.associateBy { it.kind }
        assertEquals("a", h[Passport.HighlightKind.LONGEST]!!.flightId) // b is longer but green only
        assertEquals("c", h[Passport.HighlightKind.DISTANCE]!!.flightId)
        assertEquals(setOf(Passport.HighlightKind.LONGEST, Passport.HighlightKind.DISTANCE), h.keys) // G1 review: no climb
        assertFalse(s.empty)
        assertTrue(Passport.season(emptyList(), emptyMap(), emptyList(), "UTC", season, utc).empty)
    }

    @Test
    fun whatImprovedComparesSharesAndSaysOnlyWhenUp() {
        val season = Season.of(LocalDate.of(2026, 8, 1), southern = false)
        val now = (1..4).map { row("n$it", LocalDate.of(2026, 3, it), preflight = it <= 3, ready = false, rated = it <= 2) }
        val before = (1..5).map { row("b$it", LocalDate.of(2025, 3, it), preflight = it <= 1, ready = it <= 2, rated = it <= 3) }
        val s = Passport.season(now + before, emptyMap(), emptyList(), "UTC", season, utc)
        assertEquals(listOf("Pre-flight check before 3 of 4 flights, up from 1 of 5 last season."), s.improved.map { it.text })
        // Too few flights last season: nothing compared.
        val few = Passport.season(now + before.take(2), emptyMap(), emptyList(), "UTC", season, utc)
        assertTrue(few.improved.isEmpty())
        // Imports are left out of the comparison (they carry no habits).
        val imported = before.map { r -> r.copy(facts = r.facts.copy(trust = Trust.HISTORY, habitsBefore = emptySet())) }
        assertTrue(Passport.season(now + imported, emptyMap(), emptyList(), "UTC", season, utc).improved.isEmpty())
        // No em-dashes or exclamation marks in what the pilot reads.
        s.improved.forEach { assertFalse(it.text.contains('—') || it.text.contains('!')) }
    }

    @Test
    fun southernSeasonsRunJulyToJune() {
        val s = Season.of(LocalDate.of(2026, 3, 10), southern = true)
        assertEquals(LocalDate.of(2025, 7, 1), s.start)
        assertEquals(LocalDate.of(2026, 7, 1), s.end) // the first day after the season (game/Weeks.kt)
        assertEquals("2025/26", s.label)
        assertEquals(LocalDate.of(2024, 7, 1), Passport.previousSeason(s).start)
        assertEquals(LocalDate.of(2026, 7, 1), Season.of(LocalDate.of(2026, 7, 1), southern = true).start)
        assertEquals(LocalDate.of(2025, 1, 1), Passport.previousSeason(Season.of(LocalDate.of(2026, 3, 10), southern = false)).start)
        assertEquals("1 h 5 min", Passport.hoursText(3900))
        assertEquals("45 min", Passport.hoursText(2700))
        assertEquals(0L, 0 * day)
    }
}
