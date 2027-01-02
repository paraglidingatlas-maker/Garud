package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.l10n.tr

// Wave 6, 6.3: which in-flight pages show, in what order, and the boxes on the custom pages. Pure, encoded in one
// Prefs string so it can be tested and so a later version's pages or boxes are skipped, not fatal.

/**
 * An in-flight page. [code] is the page id the in-flight screen has always used for its start page
 * (0 Thermal, 1 Glide, 2 Map, 3 Task); the new pages follow.
 */
enum class FlightPage(val id: String, val label: String, val tab: String, val code: Int) {
    THERMAL("thermal", tr("Thermal"), tr("Thermal"), 0),
    GLIDE("glide", tr("Glide"), tr("Glide"), 1),
    TASK("task", tr("Task"), tr("Task"), 3),
    MAP("map", tr("Map"), tr("Map"), 2),
    VARIO("vario", tr("Vario"), tr("Vario"), 4),
    CUSTOM1("custom1", tr("Custom 1"), tr("Boxes 1"), 5),
    CUSTOM2("custom2", tr("Custom 2"), tr("Boxes 2"), 6),
    CUSTOM3("custom3", tr("Custom 3"), tr("Boxes 3"), 7),
    /** Starter Garud: one simple page of fixed boxes ([FlightPagesSetup.SIMPLE_BOXES]) for student and new pilots. */
    SIMPLE("simple", tr("Simple"), tr("Flight"), 8),
    /** Step 27: the task map, a racing pilot's map with the task figures on it. Only while a task is set, like [TASK]. */
    RACE_MAP("racemap", tr("Task map"), tr("Race"), 9);

    /** A page that only shows while a task is set. */
    val taskOnly: Boolean get() = this == TASK || this == RACE_MAP

    val custom: Boolean get() = this == CUSTOM1 || this == CUSTOM2 || this == CUSTOM3
    /** 0 to 2 for the custom pages, -1 for the others. */
    val customIndex: Int get() = when (this) { CUSTOM1 -> 0; CUSTOM2 -> 1; CUSTOM3 -> 2; else -> -1 }

    companion object {
        fun ofId(id: String): FlightPage? = entries.firstOrNull { it.id == id }
        fun ofCode(code: Int): FlightPage? = entries.firstOrNull { it.code == code }
        val CUSTOMS = listOf(CUSTOM1, CUSTOM2, CUSTOM3)
    }
}

/** What a custom page box can show. */
enum class BoxValue(val id: String, val label: String) {
    ALTITUDE("alt", tr("Altitude")),
    AGL("agl", tr("Height above ground")),
    CLIMB("climb", tr("Climb")),
    AVG30("avg30", "30 s average"),
    GROUND_SPEED("gs", tr("Ground speed")),
    AIRSPEED("air", tr("Airspeed (estimate)")),
    GLIDE("glide", tr("Glide ratio")),
    WIND("wind", tr("Wind")),
    PULSE("pulse", tr("Pulse")),
    FLIGHT_TIME("time", tr("Flight time")),
    CLOCK("clock", tr("Clock")),
    TAKEOFF_DIST("todist", tr("Distance to take-off")),
    TAKEOFF_HEIGHT("toheight", tr("Height over take-off")),
    GOAL_DIST("goaldist", tr("Goal distance")),
    GOAL_ARRIVAL("goalarr", tr("Goal arrival")),
    XC_SCORE("xc", tr("XC score")),
    NEXT_TP("nexttp", tr("Next turnpoint")),
    BATTERY("battery", tr("Battery")),
    ALTIMETER("altset", tr("Altimeter setting")),
    /** Starter Garud: the way back, to the goal or landing field when one is set, else to take-off. */
    WAY_BACK("back", tr("Way back")),
    // Build 2 (28 Dec 2026): the competition boxes.
    START_IN("startin", tr("Time to start")),
    ESS_DIST("ess", tr("Distance to end of speed")),
    TASK_LEFT("left", tr("Task distance left")),
    GOAL_GLIDE("goalglide", tr("Glide needed to goal")),
    TASK_SPEED("taskspeed", tr("Task speed")),
    LAST_THERMAL("lastclimb", tr("Last thermal")),
    AIRSPACE("airspace", tr("Nearest airspace")),
    // The owner's two instruments (designs of chat 14): drawn, not a number. Best as a whole row, two rows high.
    RING("ring", tr("Wind and direction ring")),
    SPEED_DIAL("dial", tr("Speed dial")),
    // Step 3 (1 Jan 2027): the plain boxes.
    SUNSET("sunset", tr("Sunset")),
    MAX_ALT("maxalt", tr("Highest point")),
    THERMAL_GAIN("gain", tr("Gain in this thermal")),
    FLIGHT_LEVEL("fl", tr("Flight level")),
    TRACK("track", tr("Track")),
    XC_SPEED("xcspeed", tr("Average XC speed")),
    TP_ARRIVAL("tparr", tr("Turnpoint arrival")),
    TP_GLIDE("tpglide", tr("Glide needed to turnpoint")),
    WIND_HEIGHT("windalt", tr("Wind by height")),
    ALT_GRAPH("altgraph", tr("Height graph")),
    SIDE_VIEW("side", tr("Side view")),
    // Racing boxes (1 Jan 2027, chat 31).
    START_ARRIVAL("startarr", tr("Start: early or late")),
    START_SPEED("startspeed", tr("Speed needed to the start")),
    ESS_ARRIVAL("essarr", tr("Height at end of speed")),
    SPEED_DONE("ssdone", tr("Speed section flown")),
    TASK_SUMMARY("tasksum", tr("Task summary")),
    // Step 15: from a carried FLARM or FANET device.
    TRAFFIC("traffic", tr("Nearest aircraft")),
    // Pack D (chat 33): the airspace straight above and below, as a strip.
    AIR_STRIP("airstrip", tr("Airspace above and below"));

    /** A drawn instrument, which wants room: added as a whole row, two rows high. */
    val drawn: Boolean get() = this == RING || this == SPEED_DIAL

    /** A small drawing (a graph, a list of winds): added as a whole row of the usual height. */
    val chart: Boolean get() = this == WIND_HEIGHT || this == ALT_GRAPH || this == SIDE_VIEW || this == AIR_STRIP

    companion object {
        fun ofId(id: String): BoxValue? = entries.firstOrNull { it.id == id }
    }
}

/**
 * One box of a custom page. [wide] boxes take the whole row, the others half of it. Build 3 (free layout): [cols] 2 is
 * a third of the row and 4 two thirds (0: half or whole, by [wide]); [height] is short, normal or tall.
 */
data class PageBox(val value: BoxValue, val wide: Boolean = false, val cols: Int = 0, val height: Int = NORMAL) {
    /** Width in sixths of the row: 2, 3, 4 or 6. */
    val span: Int get() = when { cols == 2 || cols == 4 -> cols; wide -> 6; else -> 3 }
    /** Height in half rows: 1 short, 2 normal, 4 tall. */
    val units: Int get() = if (height == SHORT || height == TALL) height else NORMAL

    /** The same box at another width ([span] 2, 3, 4 or 6) or height, in its one stored form. */
    fun sized(span: Int = this.span, height: Int = this.units): PageBox =
        PageBox(value, span >= 6, if (span == 2 || span == 4) span else 0, if (height == SHORT || height == TALL) height else NORMAL)

    companion object {
        const val SHORT = 1
        const val NORMAL = 2
        const val TALL = 4
        val SPANS = listOf(2, 3, 4, 6)
    }
}

data class PageSlot(val page: FlightPage, val on: Boolean)

/** The pilot's flight pages: every page in order with on or off, and the boxes of the three custom pages. */
data class FlightPagesSetup(
    val pages: List<PageSlot> = DEFAULT_PAGES,
    val boxes: List<List<PageBox>> = DEFAULT_BOXES,
    /** Build 3: the pilot's own names for the three custom pages; blank keeps "Boxes 1" and so on. */
    val names: List<String> = NO_NAMES
) {
    /** The text on [p]'s tab in flight: the pilot's name for a custom page, else the standard one. */
    fun tabOf(p: FlightPage): String = nameOf(p).ifBlank { p.tab }

    /** [p]'s name in lists: the pilot's name for a custom page, else the standard one. */
    fun labelOf(p: FlightPage): String = nameOf(p).ifBlank { p.label }

    fun nameOf(p: FlightPage): String = if (p.custom) names.getOrElse(p.customIndex) { "" } else ""

    /** Names custom page [p]; blank goes back to the standard name. */
    fun withName(p: FlightPage, name: String): FlightPagesSetup {
        if (!p.custom) return this
        val n = (names + NO_NAMES).take(3).toMutableList()
        n[p.customIndex] = cleanName(name)
        return copy(names = n)
    }

    /** The pages to show, in order. Task only while a task is set; never none (Thermal then). */
    fun visible(hasTask: Boolean): List<FlightPage> {
        val v = pages.filter { it.on && (!it.page.taskOnly || hasTask) }.map { it.page }
        return v.ifEmpty { listOf(FlightPage.THERMAL) }
    }

    fun isOn(p: FlightPage): Boolean = pages.any { it.page == p && it.on }

    fun boxesOf(p: FlightPage): List<PageBox> = when {
        p == FlightPage.SIMPLE -> SIMPLE_BOXES
        p.custom -> boxes.getOrElse(p.customIndex) { emptyList() }
        else -> emptyList()
    }

    /**
     * Switches [p] on or off. Turning off the last page that always shows (anything but Task, which only shows with
     * a task) is refused: the same setup comes back.
     */
    fun switch(p: FlightPage, on: Boolean): FlightPagesSetup {
        val next = copy(pages = pages.map { if (it.page == p) it.copy(on = on) else it })
        return if (next.pages.none { it.on && !it.page.taskOnly }) this else next
    }

    /** True when [p] may be switched off now. */
    fun canSwitchOff(p: FlightPage): Boolean = switch(p, false) != this || !isOn(p)

    /** Moves [p] one place up ([by] -1) or down (+1); at the ends nothing changes. */
    fun move(p: FlightPage, by: Int): FlightPagesSetup {
        val i = pages.indexOfFirst { it.page == p }
        val j = i + by
        if (i < 0 || j !in pages.indices) return this
        val l = pages.toMutableList()
        val x = l[i]; l[i] = l[j]; l[j] = x
        return copy(pages = l)
    }

    /** Sets the boxes of custom page [p], cut to what fits the grid. */
    fun withBoxes(p: FlightPage, list: List<PageBox>): FlightPagesSetup {
        if (!p.custom) return this
        val b = boxes.toMutableList()
        while (b.size < 3) b += emptyList<PageBox>()
        b[p.customIndex] = PageGrid.fit(list)
        return copy(boxes = b)
    }

    fun encode(): String = FlightPagesCodec.encode(this)

    companion object {
        val NO_NAMES = listOf("", "", "")
        const val NAME_MAX = 12

        /** A page name as it is stored: no characters the stored text uses, one line, at most [NAME_MAX] long. */
        fun cleanName(name: String): String =
            name.filter { it !in ";,:|\n\r\t" }.trim().take(NAME_MAX).trim()

        val DEFAULT_PAGES = listOf(
            PageSlot(FlightPage.THERMAL, true), PageSlot(FlightPage.GLIDE, true), PageSlot(FlightPage.TASK, true),
            PageSlot(FlightPage.RACE_MAP, true), PageSlot(FlightPage.MAP, true), PageSlot(FlightPage.VARIO, false),
            PageSlot(FlightPage.CUSTOM1, false), PageSlot(FlightPage.CUSTOM2, false), PageSlot(FlightPage.CUSTOM3, false),
            PageSlot(FlightPage.SIMPLE, false)
        )
        /** Starter Garud: the Simple page first, then the map; every other page is there, switched off. */
        val STARTER_PAGES = listOf(PageSlot(FlightPage.SIMPLE, true), PageSlot(FlightPage.MAP, true)) +
            DEFAULT_PAGES.filter { it.page != FlightPage.SIMPLE && it.page != FlightPage.MAP }.map { it.copy(on = false) }
        /** The Simple page: climb, height, speed, the way back, time and wind. Fixed, not edited. */
        val SIMPLE_BOXES = listOf(
            PageBox(BoxValue.CLIMB, wide = true), PageBox(BoxValue.ALTITUDE), PageBox(BoxValue.GROUND_SPEED),
            PageBox(BoxValue.WAY_BACK, wide = true), PageBox(BoxValue.FLIGHT_TIME), PageBox(BoxValue.WIND)
        )
        val DEFAULT_BOXES: List<List<PageBox>> = listOf(
            listOf(PageBox(BoxValue.CLIMB), PageBox(BoxValue.AVG30), PageBox(BoxValue.ALTITUDE), PageBox(BoxValue.AGL),
                PageBox(BoxValue.GROUND_SPEED), PageBox(BoxValue.GLIDE), PageBox(BoxValue.WIND, wide = true)),
            listOf(PageBox(BoxValue.ALTITUDE, wide = true), PageBox(BoxValue.TAKEOFF_DIST), PageBox(BoxValue.TAKEOFF_HEIGHT),
                PageBox(BoxValue.GOAL_DIST), PageBox(BoxValue.GOAL_ARRIVAL), PageBox(BoxValue.XC_SCORE), PageBox(BoxValue.NEXT_TP)),
            listOf(PageBox(BoxValue.FLIGHT_TIME), PageBox(BoxValue.CLOCK), PageBox(BoxValue.PULSE), PageBox(BoxValue.BATTERY),
                PageBox(BoxValue.ALTIMETER, wide = true))
        )
        val DEFAULT = FlightPagesSetup()

        /**
         * Build 2: the competition setup, one tap in Settings, Flight pages, and what a pilot who says "competition"
         * starts with. Task (while one is set), a page of race boxes, Thermal, Glide and Map; the other two custom
         * pages keep their standard boxes, switched off.
         */
        val COMPETITION_BOXES = listOf(
            PageBox(BoxValue.START_IN), PageBox(BoxValue.NEXT_TP), PageBox(BoxValue.ESS_DIST), PageBox(BoxValue.TASK_SPEED),
            PageBox(BoxValue.GOAL_GLIDE), PageBox(BoxValue.GOAL_ARRIVAL), PageBox(BoxValue.ALTITUDE), PageBox(BoxValue.AIRSPACE)
        )
        val COMPETITION = FlightPagesSetup(
            pages = listOf(
                PageSlot(FlightPage.RACE_MAP, true), PageSlot(FlightPage.TASK, true), PageSlot(FlightPage.CUSTOM1, true), PageSlot(FlightPage.THERMAL, true),
                PageSlot(FlightPage.GLIDE, true), PageSlot(FlightPage.MAP, true), PageSlot(FlightPage.VARIO, false),
                PageSlot(FlightPage.CUSTOM2, false), PageSlot(FlightPage.CUSTOM3, false), PageSlot(FlightPage.SIMPLE, false)
            ),
            boxes = listOf(COMPETITION_BOXES, DEFAULT_BOXES[1], DEFAULT_BOXES[2])
        )
        val STARTER = FlightPagesSetup(pages = STARTER_PAGES)

        fun decode(s: String?): FlightPagesSetup = FlightPagesCodec.decode(s)

        /**
         * Starter Garud: the pilot's own setup when one is saved; else the standard pages for [pilotLevel]: the short
         * starter set for a student or new pilot ([Starter.isStarter]), the competition setup for a competition pilot,
         * the full set for everyone else.
         */
        fun decode(s: String?, pilotLevel: String): FlightPagesSetup =
            when {
                !s.isNullOrBlank() -> decode(s)
                Starter.isStarter(pilotLevel) -> STARTER
                pilotLevel == "comp" -> COMPETITION
                else -> DEFAULT
            }
    }
}

/**
 * The custom page grid. A row is six columns wide: a box takes a third, half, two thirds or all of it, and the boxes
 * fill the rows in order. A row is as high as its highest box; the page holds [MAX_UNITS] half rows (four normal rows).
 */
object PageGrid {
    const val COLUMNS = 6
    const val MAX_ROWS = 4
    const val MAX_UNITS = MAX_ROWS * PageBox.NORMAL

    /** The boxes laid out in rows, in order. A box that does not fit the row starts the next one. */
    fun rows(boxes: List<PageBox>): List<List<PageBox>> {
        val out = ArrayList<List<PageBox>>()
        var row = ArrayList<PageBox>()
        var used = 0
        for (b in boxes) {
            if (used + b.span > COLUMNS && row.isNotEmpty()) { out += row; row = ArrayList(); used = 0 }
            row += b; used += b.span
        }
        if (row.isNotEmpty()) out += row
        return out
    }

    /** A row's height in half rows: that of its highest box. */
    fun rowUnits(row: List<PageBox>): Int = row.maxOfOrNull { it.units } ?: 0

    /** The height of the whole layout in half rows. */
    fun units(boxes: List<PageBox>): Int = rows(boxes).sumOf { rowUnits(it) }

    fun fits(boxes: List<PageBox>): Boolean = units(boxes) <= MAX_UNITS

    /** The boxes that fit the page, in order. */
    fun fit(boxes: List<PageBox>): List<PageBox> {
        val out = ArrayList<PageBox>()
        for (b in boxes) {
            if (!fits(out + b)) break
            out += b
        }
        return out
    }

    /** True when one more box of the usual size still fits. */
    fun canAdd(boxes: List<PageBox>): Boolean = fits(boxes + PageBox(BoxValue.CLIMB))

    /** The box to add: the usual size when it fits, else the smallest that does, else null. */
    fun toAdd(boxes: List<PageBox>, value: BoxValue): PageBox? {
        val n = PageBox(value)
        // A drawn instrument takes the room it needs when the page has it: a whole row, two rows high.
        val big = when {
            value.drawn -> listOf(n.sized(span = 6, height = PageBox.TALL), n.sized(span = 6))
            value.chart -> listOf(n.sized(span = 6))
            else -> emptyList()
        }
        return (big + listOf(n, n.sized(height = PageBox.SHORT), n.sized(span = 2, height = PageBox.SHORT))).firstOrNull { fits(boxes + it) }
    }
}

/**
 * The stored text: `1;pages:thermal,glide,task,map,-vario,-custom1,-custom2,-custom3;custom1:climb,avg30,wind*;...`.
 * A leading `-` is a page switched off, a trailing `*` a wide box. Build 3: `@2` and `@4` after a box are a third and
 * two thirds of the row, a final `_` a short box and `^` a tall one, and `names:Race|Climb|` the pilot's page names. Sections, pages and boxes this version does not
 * know are skipped; known pages missing from the list come after it, in the standard order, switched off.
 */
object FlightPagesCodec {
    const val VERSION = "1"

    fun encode(s: FlightPagesSetup): String {
        val sb = StringBuilder(VERSION)
        sb.append(";pages:").append(s.pages.joinToString(",") { (if (it.on) "" else "-") + it.page.id })
        FlightPage.CUSTOMS.forEach { p ->
            sb.append(';').append(p.id).append(':')
                .append(s.boxesOf(p).joinToString(",") { boxText(it) })
        }
        if (s.names.any { it.isNotBlank() }) sb.append(";names:").append((s.names + FlightPagesSetup.NO_NAMES).take(3).joinToString("|"))
        return sb.toString()
    }

    fun decode(text: String?): FlightPagesSetup {
        if (text.isNullOrBlank()) return FlightPagesSetup.DEFAULT
        val parts = text.split(';')
        val sections = HashMap<String, String>()
        for (p in parts.drop(1)) {
            val k = p.substringBefore(':', "")
            if (k.isNotEmpty()) sections[k] = p.substringAfter(':')
        }
        if (parts.isEmpty() || parts[0].isBlank()) return FlightPagesSetup.DEFAULT
        val pages = ArrayList<PageSlot>()
        sections["pages"]?.split(',')?.forEach { raw ->
            val t = raw.trim()
            val off = t.startsWith("-")
            val page = FlightPage.ofId(t.removePrefix("-")) ?: return@forEach
            if (pages.none { it.page == page }) pages += PageSlot(page, !off)
        }
        val names = namesOf(sections)
        if (pages.isEmpty()) return FlightPagesSetup.DEFAULT.copy(boxes = boxesOf(sections), names = names)
        // Step 27: a setup saved before the task map existed gets it beside its Task page, on when that page is on.
        if (pages.none { it.page == FlightPage.RACE_MAP }) {
            val i = pages.indexOfFirst { it.page == FlightPage.TASK }
            if (i >= 0) pages.add(i + 1, PageSlot(FlightPage.RACE_MAP, pages[i].on))
        }
        for (d in FlightPagesSetup.DEFAULT_PAGES) if (pages.none { it.page == d.page }) pages += PageSlot(d.page, false)
        if (pages.none { it.on && !it.page.taskOnly }) {
            val i = pages.indexOfFirst { it.page == FlightPage.THERMAL }
            pages[i] = pages[i].copy(on = true)
        }
        return FlightPagesSetup(pages, boxesOf(sections), names)
    }

    private fun namesOf(sections: Map<String, String>): List<String> =
        (sections["names"]?.split('|').orEmpty().map { FlightPagesSetup.cleanName(it) } + FlightPagesSetup.NO_NAMES).take(3)

    private fun boxText(b: PageBox): String = b.value.id + (if (b.wide) "*" else "") + (if (b.cols == 2 || b.cols == 4) "@${b.cols}" else "") +
        when (b.units) { PageBox.SHORT -> "_"; PageBox.TALL -> "^"; else -> "" }

    private fun boxOf(text: String): PageBox? {
        var t = text.trim()
        val height = when { t.endsWith("_") -> PageBox.SHORT; t.endsWith("^") -> PageBox.TALL; else -> PageBox.NORMAL }
        t = t.trimEnd('_', '^')
        val cols = t.substringAfter('@', "").toIntOrNull()?.takeIf { it == 2 || it == 4 } ?: 0
        t = t.substringBefore('@')
        val v = BoxValue.ofId(t.removeSuffix("*")) ?: return null
        return PageBox(v, cols == 0 && t.endsWith("*"), cols, height)
    }

    private fun boxesOf(sections: Map<String, String>): List<List<PageBox>> = FlightPage.CUSTOMS.mapIndexed { i, p ->
        val raw = sections[p.id] ?: return@mapIndexed FlightPagesSetup.DEFAULT_BOXES[i]
        PageGrid.fit(raw.split(',').mapNotNull { boxOf(it) })
    }
}

/**
 * Build 3: the automatic switch between the Thermal page and the page for gliding. Pure; page codes as in [FlightPage].
 * Circling starts: Thermal. The glide starts (the caller waits 20 s after the last circle): back to the page the pilot
 * was on, or Glide. A pilot who leaves the Thermal page by hand is left where they went.
 */
object AutoPage {
    /** How long after the last circling fix the glide counts as started. */
    const val GLIDE_AFTER_MS = 20_000L

    /** Step 4: how long a glide lasts before the screen is dimmed (when the pilot asked for that). */
    const val DIM_AFTER_MS = 60_000L

    /** Step 4: the page to go to when the start of a task is taken: the task map, else the Task page, or null to stay. */
    fun onStart(current: Int, pages: List<Int>): Int? =
        if (current == FlightPage.TASK.code || current == FlightPage.RACE_MAP.code) null
        else FlightPage.RACE_MAP.code.takeIf { it in pages } ?: FlightPage.TASK.code.takeIf { it in pages }

    /** The page to go to when circling starts on page [current], or null to stay. */
    fun onClimb(current: Int, pages: List<Int>): Int? =
        FlightPage.THERMAL.code.takeIf { it != current && it in pages }

    /** The page to go to when the glide starts, [cameFrom] being the page the switch to Thermal left, or null to stay. */
    fun onGlide(current: Int, pages: List<Int>, cameFrom: Int?): Int? {
        if (current != FlightPage.THERMAL.code) return null
        return cameFrom?.takeIf { it in pages && it != current } ?: FlightPage.GLIDE.code.takeIf { it in pages }
    }
}

/** Build 3: a flight pages setup as a line of text to send to another pilot, and the pilot's saved setups. Pure. */
object SetupShare {
    const val PREFIX = "garud-setup:"
    const val MAX_SAVED = 6

    /** The text to share: a line a person can read, then the setup itself on its own line. */
    fun toText(s: FlightPagesSetup): String =
        tr("My Garud flight pages. In Garud: Settings, Flight pages, Load a setup, then paste this whole message.\n") + PREFIX + s.encode()

    /** The setup in [text] (a shared message, or the bare line), or null when there is none Garud can read. */
    fun fromText(text: String?): FlightPagesSetup? {
        val line = text?.lineSequence()?.map { it.trim() }?.firstOrNull { it.contains(PREFIX) } ?: return null
        val code = line.substringAfter(PREFIX).trim()
        if (!code.startsWith(FlightPagesCodec.VERSION + ";") || !code.contains("pages:")) return null
        return FlightPagesCodec.decode(code)
    }

    data class Saved(val name: String, val code: String)

    /** The saved setups in the stored text: one per line, name, a tab, the setup. */
    fun saved(text: String?): List<Saved> = text.orEmpty().lineSequence().mapNotNull { l ->
        val name = l.substringBefore('\t', "").trim()
        val code = l.substringAfter('\t', "").trim()
        if (name.isEmpty() || code.isEmpty()) null else Saved(name, code)
    }.take(MAX_SAVED).toList()

    fun encodeSaved(list: List<Saved>): String = list.take(MAX_SAVED).joinToString("\n") { it.name + "\t" + it.code }

    /** Saves [s] under [name], in place of one of the same name, newest first; the oldest goes when there are too many. */
    fun save(text: String?, name: String, s: FlightPagesSetup): String {
        val n = FlightPagesSetup.cleanName(name).ifBlank { tr("My setup") }
        return encodeSaved(listOf(Saved(n, s.encode())) + saved(text).filter { it.name != n })
    }

    fun remove(text: String?, name: String): String = encodeSaved(saved(text).filter { it.name != name })
}
