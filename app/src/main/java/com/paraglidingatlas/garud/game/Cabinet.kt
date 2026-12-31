package com.paraglidingatlas.garud.game

import com.paraglidingatlas.garud.data.AltUnit
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.SpeedUnit
import com.paraglidingatlas.garud.data.Verdict
import java.util.Locale
import com.paraglidingatlas.garud.l10n.local
import com.paraglidingatlas.garud.l10n.tr

// G1.1, builder A: what the cabinet, the trophy screen, the debrief tile and the home pieces show. Pure: the screens
// in ui/ProgressScreen.kt, ui/TrophyScreen.kt and ui/TrophyUi.kt only draw it.

/** The names "{site}" and "{each}" are filled with: Atlas site, region and licence skill names by id. */
data class CabinetNames(
    val sites: Map<String, String> = emptyMap(),
    val regions: Map<String, String> = emptyMap(),
    val skills: Map<String, String> = emptyMap()
) {
    /** The name for an award's "each" value under [rule]; the id itself when the name is not known. */
    fun each(rule: Rule?, each: String?): String? = each?.let { e ->
        when (rule?.each) {
            Each.REGION -> regions[e]
            Each.SKILL -> skills[e]
            Each.SITE -> sites[e]
            null -> sites[e]
        } ?: e.replace('_', ' ').replace('-', ' ').replaceFirstChar { it.uppercase(Locale.UK) }
    }
}

/**
 * One earned item on a shelf: the highest tier earned of one rule (and one site, region or skill). [award] is that
 * tier's award; [tiers] every earned tier of it, lowest first.
 */
data class CabinetItem(
    val award: Award,
    val rule: Rule,
    val title: String,
    val tiers: List<Award>,
    val isNew: Boolean
) {
    val history: Boolean get() = award.history
}

/** One "next one" on a Craft or Judgement shelf. [progress] is null for a switch (set or not, nothing to count). */
data class CabinetNext(val rule: Rule, val title: String, val progress: RuleProgress?) {
    /** A bar only when there is more than one step to it ("3 of 10"); "0 of 1" says nothing a title does not. */
    val showsBar: Boolean get() = progress?.next?.let { it > 1.0 } == true
    val fraction: Float get() = progress?.let { p -> p.next?.let { (p.total / it).toFloat().coerceIn(0f, 1f) } } ?: 0f
}

data class CabinetGroup(val id: String, val title: String, val earned: List<CabinetItem>, val next: List<CabinetNext>)

data class CabinetShelf(val shelf: Shelf, val groups: List<CabinetGroup>) {
    val earnedCount: Int get() = groups.sumOf { it.earned.size }
}

/** What the debrief tile shows for one flight. */
sealed interface DebriefGame {
    data object None : DebriefGame
    data class Line(val text: String) : DebriefGame
    data class Earned(val items: List<CabinetItem>) : DebriefGame
}

object Cabinet {
    /**
     * The names for the cabinet: Atlas sites and regions by id, and licence skills by id (the pilot's federation's
     * label first, as "descent" differs between federations).
     */
    fun names(atlas: com.paraglidingatlas.garud.data.Atlas?, federation: String): CabinetNames {
        val skills = LinkedHashMap<String, String>()
        com.paraglidingatlas.garud.data.Licence.federation(federation)?.let { f ->
            com.paraglidingatlas.garud.data.Licence.skills(f).forEach { skills[it.id] = it.label }
        }
        com.paraglidingatlas.garud.data.Federation.entries.forEach { f ->
            com.paraglidingatlas.garud.data.Licence.skills(f).forEach { skills.putIfAbsent(it.id, it.label) }
        }
        return CabinetNames(
            sites = atlas?.sites.orEmpty().associate { it.id to it.name },
            regions = atlas?.regions.orEmpty().associate { it.id to it.name },
            skills = skills
        )
    }

    /** At most this many "next" items in each group. */
    const val NEXT_PER_GROUP = 2

    val SAMPLE_LINE: String get() = tr("Sample flights never count for trophies.")
    val PENDING_LINE: String get() = tr("Trophies wait until the conditions at take-off are checked.")
    val MOCK_LINE: String get() = tr("This flight's positions came from a mock location app, so it does not count for trophies.")
    val TOUR_SAMPLE_LINE: String get() = tr("Flights in the sample tour group never count for trophies.")
    val NO_SEGMENT_LINE: String get() = tr("No part of this flight counts for trophies: it looks like a ride up, a short hop or a drive.")

    private fun num(v: Double) = if (v == Math.floor(v)) v.toLong().toString() else String.format(Locale.UK, "%.1f", v)

    /** "Good calls: 5", "Signed off: Big ears", "Kerio Valley": the rule's English title with its number and name. */
    fun title(rule: Rule?, award: Award, names: CabinetNames): String =
        Rules.words(rule?.title?.local() ?: award.ruleId, award.tier, names.each(rule, award.each))

    /** What earned it, in the rule's words: "Said how 25 flights felt after landing." */
    fun words(rule: Rule?, award: Award, names: CabinetNames): String =
        Rules.words(rule?.text?.local().orEmpty(), award.tier, names.each(rule, award.each))

    /**
     * The awards the cabinet shows: only those whose rule is in the current rules file (a retired rule still there
     * keeps its awards on show; a rule dropped from the file hides them). A rule that says "revoke" shows nothing.
     */
    fun visible(state: GameState, rules: RuleSet?): List<Pair<Award, Rule>> {
        rules ?: return emptyList()
        return state.awards.mapNotNull { a -> rules.rule(a.ruleId)?.takeIf { !it.revoke }?.let { a to it } }
    }

    /** One item per rule and "each" value: its highest tier, with every earned tier. */
    fun items(state: GameState, rules: RuleSet?, names: CabinetNames, seenMs: Long): List<CabinetItem> =
        visible(state, rules).groupBy { (a, _) -> a.ruleId to a.each }.map { (_, list) ->
            val tiers = list.map { it.first }.sortedWith(compareBy({ it.tier ?: 0.0 }, { it.evidenceMs }))
            val top = tiers.last()
            val rule = list.first().second
            CabinetItem(top, rule, title(rule, top, names), tiers, isNew(top, seenMs))
        }

    /** Green "New": found since the pilot last opened the cabinet. History items never: they come as one summary. */
    fun isNew(a: Award, seenMs: Long): Boolean = !a.history && a.awardedMs > seenMs

    /**
     * The "next one" of a rule on a Craft or Judgement shelf, or null: a retired rule, a rule for another stage, every
     * tier done, an "each" rule (no single next one), or a switch already on.
     */
    fun next(rule: Rule, state: GameState, progress: Map<String, RuleProgress>, ground: GroundFacts?): CabinetNext? {
        if (!rule.shelf.showsProgress || rule.retired || rule.revoke || rule.each != null) return null
        if (ground != null && !Engine.offered(rule, ground)) return null
        val p = progress[rule.id]
        if (p != null) {
            val t = p.next ?: return null
            return CabinetNext(rule, Rules.words(rule.title.local() ?: rule.id, t.takeIf { rule.tiers.isNotEmpty() }, null), p)
        }
        if (state.awards.any { it.ruleId == rule.id }) return null
        return CabinetNext(rule, Rules.words(rule.title.local() ?: rule.id, rule.tiers.firstOrNull(), null), null)
    }

    /**
     * The three shelves in order. Craft and Judgement: earned items and the next one or two in each group. Journeys:
     * earned items only, nothing before it happens. Groups in the rules file's order; groups with nothing are left out.
     */
    fun shelves(
        state: GameState, rules: RuleSet?, progress: Map<String, RuleProgress>, ground: GroundFacts?, names: CabinetNames,
        seenMs: Long
    ): List<CabinetShelf> {
        rules ?: return emptyList()
        val items = items(state, rules, names, seenMs)
        val groupOrder = (rules.groups.map { it.id } + rules.rules.map { it.group }).distinct()
        return Shelf.entries.map { shelf ->
            val groups = groupOrder.mapNotNull { gid ->
                val earned = items.filter { it.rule.shelf == shelf && it.rule.group == gid }
                    .sortedWith(compareByDescending<CabinetItem> { it.award.evidenceMs }.thenBy { it.award.key })
                val next = if (!shelf.showsProgress) emptyList() else rules.rules.filter { it.shelf == shelf && it.group == gid }
                    .mapNotNull { next(it, state, progress, ground) }.take(NEXT_PER_GROUP)
                if (earned.isEmpty() && next.isEmpty()) null
                else CabinetGroup(gid, rules.groups.firstOrNull { it.id == gid }?.title?.local() ?: gid, earned, next)
            }
            CabinetShelf(shelf, groups)
        }.filter { it.groups.isNotEmpty() }
    }

    /** "3 of 10", "2.5 of 5 h". */
    fun progressText(rule: Rule, p: RuleProgress): String {
        val t = p.next ?: return ""
        val hours = rule.metric == Metric.GROUND_HANDLING_H || rule.metric == Metric.AIRTIME_H
        val total = if (hours) Math.floor(p.total * 10) / 10 else Math.floor(p.total)
        return "${num(total)} of ${num(t)}" + if (hours) " h" else ""
    }

    /**
     * The trophy screen's tier list for a tiered rule: each earned tier, then (Craft and Judgement only) the next
     * tier with the running total. Journeys never shows a tier not yet earned.
     */
    fun tierRows(item: CabinetItem, progress: RuleProgress?, ground: GroundFacts?): List<Pair<Double, Award?>> {
        val r = item.rule
        if (r.tiers.isEmpty()) return emptyList()
        val earned = item.tiers.mapNotNull { a -> a.tier?.let { it to a } }
        val showNext = r.shelf.showsProgress && !r.retired && (ground == null || Engine.offered(r, ground))
        val next = progress?.next?.takeIf { showNext && earned.none { e -> e.first == it } }
        val rows: List<Pair<Double, Award?>> = earned.map { (t, a) -> t to a }
        return rows + listOfNotNull(next?.let { it to null })
    }

    /**
     * The evidence line: the flight is opened separately; a ground fact is named by its kind, the date and the award
     * (the ground log and calls are read by their own screens).
     */
    fun evidenceLine(a: Award, names: CabinetNames, date: (Long) -> String): String {
        val d = date(a.evidenceMs)
        val ref = a.ref
        return when {
            a.evidenceIds.isNotEmpty() -> (if (a.history) tr("From your history: a flight on {0}", d) else tr("A flight on {0}", d))
            ref != null && ref.startsWith("ground:") -> tr("Logged in your ground log on {0}", d)
            ref != null && ref.startsWith("call:") -> tr("A Good Call on {0}", d)
            ref != null && ref.startsWith("skill:") -> tr("Signed in your licence logbook on {0}: ", d) +
                (names.skills[ref.removePrefix("skill:")] ?: ref.removePrefix("skill:").replace('_', ' '))
            else -> tr("Set on {0}", d)
        }
    }

    /**
     * The debrief tile for one flight. Sample flights say they never count. A held flight says nothing until its
     * steps are done; a pending one says it waits; one that earns nothing says why in neutral words; otherwise what
     * this flight earned (awards whose evidence is this flight), or nothing.
     */
    fun debrief(
        flightId: String, sample: Boolean, row: GameFlightRow?, state: GameState, rules: RuleSet?, names: CabinetNames,
        seenMs: Long, speed: SpeedUnit = SpeedUnit.KMH, alt: AltUnit = AltUnit.M
    ): DebriefGame {
        if (sample || row?.facts?.trust == Trust.SAMPLE) return DebriefGame.Line(SAMPLE_LINE)
        row ?: return DebriefGame.None
        when (row.gate) {
            GameVerdict.HELD -> return DebriefGame.None
            GameVerdict.PENDING -> return DebriefGame.Line(PENDING_LINE)
            GameVerdict.NOTHING -> return DebriefGame.Line(nothingLine(row, speed, alt))
            else -> {}
        }
        val mine = items(state, rules, names, seenMs).mapNotNull { item ->
            val here = item.tiers.filter { flightId in it.evidenceIds }
            if (here.isEmpty()) null else {
                val top = here.last()
                item.copy(award = top, title = title(item.rule, top, names), isNew = isNew(top, seenMs))
            }
        }.sortedWith(compareBy({ it.rule.shelf.ordinal }, { it.award.key }))
        return if (mine.isEmpty()) DebriefGame.None else DebriefGame.Earned(mine)
    }

    /** Why a flight earns nothing, without blame: "This flight started outside your limits (gusts 28 km/h, ...)". */
    fun nothingLine(row: GameFlightRow, speed: SpeedUnit = SpeedUnit.KMH, alt: AltUnit = AltUnit.M): String {
        val f = row.facts
        return when {
            f.trust == Trust.SAMPLE -> SAMPLE_LINE
            f.trust == Trust.MOCK -> MOCK_LINE
            f.tour?.sample == true -> TOUR_SAMPLE_LINE
            f.segmentsKept == 0 -> NO_SEGMENT_LINE
            else -> {
                val reasons = row.judgement?.gameReasons.orEmpty()
                val main = reasons.firstOrNull { it.verdict == Verdict.NOGO && it.kind != null && !it.missing }
                    ?: reasons.firstOrNull { it.verdict == Verdict.NOGO }
                val why = main?.let { GoNoGo.text(it, speed, alt).replaceFirstChar { c -> c.lowercase(Locale.UK) } }?.takeIf { it.isNotBlank() }
                tr("This flight started outside your limits") + (why?.let { " ($it)" } ?: "") + tr(", so it does not count for trophies.")
            }
        }
    }

    /** Home tile: how many items and the newest (by when it was found, then its date). */
    fun newest(items: List<CabinetItem>): CabinetItem? =
        items.maxWithOrNull(compareBy<CabinetItem>({ it.award.awardedMs }, { it.award.evidenceMs }, { it.award.key }))

    /**
     * The history summary after an import: "Found in your history: 214 h, 31 sites, Kerio Valley stamp". [stamps]:
     * Atlas site names stamped from history, in order. Null when there is nothing to say.
     */
    fun historyLine(hours: Double, sites: Int, stamps: List<String>): String? {
        val parts = ArrayList<String>()
        if (hours >= 1) parts += "${Math.round(hours)} h" else if (hours > 0) parts += "${Math.max(1, Math.round(hours * 60))} min"
        if (sites > 0) parts += if (sites == 1) tr("1 site") else "$sites sites"
        if (stamps.isNotEmpty()) parts += stamps.first() + " stamp" + when (stamps.size) {
            1 -> ""
            2 -> tr(" and 1 more")
            else -> tr(" and {0} more", stamps.size - 1)
        }
        return if (parts.isEmpty()) null else tr("Found in your history: ") + parts.joinToString(", ")
    }

    /**
     * Flights that are history (imported or recorded before the game started), sample and mock left out. Review fix:
     * only those whose gate allows green items (not red, a drive or hop, a sample tour, held or pending).
     */
    fun historyFlights(rows: List<GameFlightRow>): List<FlightFacts> =
        rows.filter { Engine.allows(it.gate, Grade.GREEN) }.map { it.facts }.filter { it.trust == Trust.HISTORY || it.trust == Trust.FRESH_IMPORT }

    /** The summary line from a report's flights and the state, with names. */
    fun historySummary(rows: List<GameFlightRow>, state: GameState, rules: RuleSet?, names: CabinetNames): String? {
        val h = historyFlights(rows)
        val stamps = visible(state, rules).filter { (a, r) -> a.history && r.metric == Metric.ATLAS_SITE_FLOWN && r.each == Each.SITE }
            .sortedBy { it.first.evidenceMs }.mapNotNull { (a, r) -> names.each(r, a.each) }
        if (h.isEmpty() && stamps.isEmpty()) return null
        return historyLine(h.sumOf { it.airtimeS } / 3600.0, h.map { it.siteKey }.filter { it.isNotEmpty() }.distinct().size, stamps)
    }
}
