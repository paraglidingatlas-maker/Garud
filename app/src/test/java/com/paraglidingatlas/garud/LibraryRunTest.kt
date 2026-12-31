package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.game.ActivityEntry
import com.paraglidingatlas.garud.game.ActivityKind
import com.paraglidingatlas.garud.data.Budget
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightImport
import com.paraglidingatlas.garud.data.IgcPrepare
import com.paraglidingatlas.garud.data.XcPoint
import com.paraglidingatlas.garud.data.XcScorer
import com.paraglidingatlas.garud.game.Engine
import com.paraglidingatlas.garud.game.FlightInputs
import com.paraglidingatlas.garud.game.GameFacts
import com.paraglidingatlas.garud.game.GameFlightRow
import com.paraglidingatlas.garud.game.GroundFacts
import com.paraglidingatlas.garud.game.JudgeSource
import com.paraglidingatlas.garud.game.JudgeState
import com.paraglidingatlas.garud.game.Judgement
import com.paraglidingatlas.garud.game.Passport
import com.paraglidingatlas.garud.game.Plausible
import com.paraglidingatlas.garud.game.Rules
import com.paraglidingatlas.garud.game.Season
import com.paraglidingatlas.garud.data.Verdict
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId
import java.util.zip.ZipInputStream

/**
 * Runs a whole flight library through the app's own code: import, events, plausibility, the cross-country score, the
 * game engine and the season story. Skipped unless GARUD_LIBRARY_ZIP names a zip of IGC files (made with
 * tools/demo/build_demo.py from a private library; nothing of it is in this repository). Writes one line per flight
 * to GARUD_LIBRARY_OUT (a CSV) when set, for comparing with another logbook's figures. docs/research/library-run.md.
 */
class LibraryRunTest {
    @Test fun theWholeLibraryRunsThroughImportScoreGameAndSeason() {
        val zip = System.getenv("GARUD_LIBRARY_ZIP")?.let { File(it) }
        assumeTrue("GARUD_LIBRARY_ZIP not set", zip != null && zip.exists())
        val out = System.getenv("GARUD_LIBRARY_OUT")?.let { File(it) }
        val lines = ArrayList<String>()
        lines += "name,first,last,stepS,takeoffs,landings,takeoffT,landingT,airS,gameAirS,segments,thermals,gainSum,bestGain,longestThermalS," +
            "xcType,xcKm,xcPts,freeKm,flatKm,faiKm,importMs,scoreMs,baro,endsFlying,events"
        val inputs = ArrayList<FlightInputs>()
        val activity = ArrayList<ActivityEntry>()
        var failed = 0; var slowest = 0L to ""
        ZipInputStream(zip!!.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (!e.name.endsWith(".igc")) continue
                val bytes = z.readBytes()
                val t0 = System.nanoTime()
                val p = FlightImport.prepare(e.name, bytes)
                val importMs = (System.nanoTime() - t0) / 1_000_000
                if (p !is IgcPrepare.Ok) { failed++; println("LIB not read: ${e.name} $p"); continue }
                val f = p.flight
                val s = f.samples; val ev = f.events
                val tos = ev.filterIsInstance<FlightEvent.TakeOff>(); val las = ev.filterIsInstance<FlightEvent.Landing>()
                val seg = Plausible.segments(s, ev)
                val left = ev.filterIsInstance<FlightEvent.ThermalLeft>()
                val t1 = System.nanoTime()
                val score = XcScorer.score(s.map { XcPoint(it.t, it.lat, it.lon) }, Budget.DEBRIEF)
                val scoreMs = (System.nanoTime() - t1) / 1_000_000
                if (importMs + scoreMs > slowest.first) slowest = (importMs + scoreMs) to e.name
                val step = (s.last().t - s.first().t) / 1000.0 / (s.size - 1)
                val lastMark = ev.lastOrNull { it is FlightEvent.TakeOff || it is FlightEvent.Landing }
                val kinds = ev.joinToString("") { when (it) { is FlightEvent.TakeOff -> "T"; is FlightEvent.Landing -> "L"; is FlightEvent.ThermalEntered -> "("; is FlightEvent.ThermalLeft -> ")"; is FlightEvent.GlideStarted -> "g"; else -> "" } }
                lines += listOf(e.name, s.first().t / 1000, s.last().t / 1000, "%.2f".format(step), tos.size, las.size, tos.firstOrNull()?.t?.div(1000) ?: "",
                    las.lastOrNull()?.t?.div(1000) ?: "", Plausible.airtimeS(seg), Plausible.gameAirtimeS(seg), seg.joinToString("|") { it.check.name },
                    left.size, left.sumOf { it.gainM }.toInt(), left.maxOfOrNull { it.gainM }?.toInt() ?: 0, left.maxOfOrNull { it.durationS } ?: 0,
                    score.best?.type?.name ?: "", "%.2f".format(score.best?.km ?: 0.0), "%.2f".format(score.best?.points ?: 0.0),
                    "%.2f".format(score.free?.km ?: 0.0), "%.2f".format(score.flat?.km ?: 0.0), "%.2f".format(score.fai?.km ?: 0.0),
                    importMs, scoreMs, s.any { it.baroAlt != null }, lastMark is FlightEvent.TakeOff, kinds).joinToString(",")
                val id = "lib-" + e.name.removeSuffix(".igc")
                val core = GameFacts.core(id, s, ev, seg) ?: continue
                // As if each had been recorded with Garud, judged "go", with the go/no-go screen opened an hour before.
                val j = Judgement(core.takeoffMs, core.landingMs, core.lat, core.lon, s.first().gpsAlt, JudgeState.JUDGED, JudgeSource.SEEN,
                    gameVerdict = Verdict.GO, verdict = Verdict.GO)
                inputs += FlightInputs(core, judgement = j)
                activity += ActivityEntry(core.takeoffMs - 3_600_000, ActivityKind.GONOGO_OPENED)
            }
        }
        out?.writeText(lines.joinToString("\n") + "\n")
        println("LIB flights ${lines.size - 1} failed $failed slowest ${slowest.first} ms ${slowest.second}")
        assertTrue("every file reads", failed == 0)

        val zone = ZoneId.of("Europe/Oslo")
        val facts = GameFacts.build(inputs, emptyList(), activity, 0L, null, emptyList(), java.util.TimeZone.getTimeZone(zone))
        val rules = Rules.parse(File("src/main/assets/game/rules.json").readText())
        val t2 = System.nanoTime()
        val ev = Engine.evaluate(rules, facts, GroundFacts(nowMs = facts.maxOf { it.landingMs } + 86_400_000L, zone = zone.id))
        println("LIB engine_ms ${(System.nanoTime() - t2) / 1_000_000} gates ${ev.gates.values.groupingBy { it }.eachCount()} earned ${ev.earned.size} held ${ev.held.size}")
        val day = { ms: Long -> java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toString() }
        for (a in ev.earned.sortedBy { it.evidenceMs }) println("LIB award ${day(a.evidenceMs)} ${a.key} ${a.evidenceIds.take(2)}")
        val rows = facts.map { GameFlightRow(it, ev.gates[it.id] ?: Engine.gate(it), null) }
        for (y in 2020..2026) {
            val st = Passport.season(rows, emptyMap(), emptyList(), zone.id, Season(y, false), zone)
            println("LIB season $y flights ${st.flights} hours ${"%.1f".format(st.airtimeS / 3600.0)} sites ${st.sites} " +
                st.highlights.joinToString(" ") { "${it.kind.name}=${"%.1f".format(if (it.kind == Passport.HighlightKind.LONGEST) it.value / 3600 else it.value)} ${it.flightId}" })
        }
        println("LIB total_h ${"%.1f".format(facts.sumOf { it.airtimeS } / 3600.0)} newSite ${facts.count { it.newSite }} sites ${facts.map { it.siteKey }.toSet().size}")
    }
}
