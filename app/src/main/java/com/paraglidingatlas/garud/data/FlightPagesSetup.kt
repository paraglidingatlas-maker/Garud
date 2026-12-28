package com.paraglidingatlas.garud.data

// Wave 6, 6.3: which in-flight pages show, in what order, and the boxes on the custom pages. Pure, encoded in one
// Prefs string so it can be tested and so a later version's pages or boxes are skipped, not fatal.

/**
 * An in-flight page. [code] is the page id the in-flight screen has always used for its start page
 * (0 Thermal, 1 Glide, 2 Map, 3 Task); the new pages follow.
 */
enum class FlightPage(val id: String, val label: String, val tab: String, val code: Int) {
    THERMAL("thermal", "Thermal", "Thermal", 0),
    GLIDE("glide", "Glide", "Glide", 1),
    TASK("task", "Task", "Task", 3),
    MAP("map", "Map", "Map", 2),
    VARIO("vario", "Vario", "Vario", 4),
    CUSTOM1("custom1", "Custom 1", "Boxes 1", 5),
    CUSTOM2("custom2", "Custom 2", "Boxes 2", 6),
    CUSTOM3("custom3", "Custom 3", "Boxes 3", 7),
    /** Starter Garud: one simple page of fixed boxes ([FlightPagesSetup.SIMPLE_BOXES]) for student and new pilots. */
    SIMPLE("simple", "Simple", "Flight", 8);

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
    ALTITUDE("alt", "Altitude"),
    AGL("agl", "Height above ground"),
    CLIMB("climb", "Climb"),
    AVG30("avg30", "30 s average"),
    GROUND_SPEED("gs", "Ground speed"),
    AIRSPEED("air", "Airspeed (estimate)"),
    GLIDE("glide", "Glide ratio"),
    WIND("wind", "Wind"),
    PULSE("pulse", "Pulse"),
    FLIGHT_TIME("time", "Flight time"),
    CLOCK("clock", "Clock"),
    TAKEOFF_DIST("todist", "Distance to take-off"),
    TAKEOFF_HEIGHT("toheight", "Height over take-off"),
    GOAL_DIST("goaldist", "Goal distance"),
    GOAL_ARRIVAL("goalarr", "Goal arrival"),
    XC_SCORE("xc", "XC score"),
    NEXT_TP("nexttp", "Next turnpoint"),
    BATTERY("battery", "Battery"),
    ALTIMETER("altset", "Altimeter setting"),
    /** Starter Garud: the way back, to the goal or landing field when one is set, else to take-off. */
    WAY_BACK("back", "Way back"),
    // Build 2 (28 Dec 2026): the competition boxes.
    START_IN("startin", "Time to start"),
    ESS_DIST("ess", "Distance to end of speed"),
    TASK_LEFT("left", "Task distance left"),
    GOAL_GLIDE("goalglide", "Glide needed to goal"),
    TASK_SPEED("taskspeed", "Task speed"),
    LAST_THERMAL("lastclimb", "Last thermal"),
    AIRSPACE("airspace", "Nearest airspace");

    companion object {
        fun ofId(id: String): BoxValue? = entries.firstOrNull { it.id == id }
    }
}

/** One box of a custom page; [wide] boxes take both columns. */
data class PageBox(val value: BoxValue, val wide: Boolean = false)

data class PageSlot(val page: FlightPage, val on: Boolean)

/** The pilot's flight pages: every page in order with on or off, and the boxes of the three custom pages. */
data class FlightPagesSetup(
    val pages: List<PageSlot> = DEFAULT_PAGES,
    val boxes: List<List<PageBox>> = DEFAULT_BOXES
) {
    /** The pages to show, in order. Task only while a task is set; never none (Thermal then). */
    fun visible(hasTask: Boolean): List<FlightPage> {
        val v = pages.filter { it.on && (it.page != FlightPage.TASK || hasTask) }.map { it.page }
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
        return if (next.pages.none { it.on && it.page != FlightPage.TASK }) this else next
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
        val DEFAULT_PAGES = listOf(
            PageSlot(FlightPage.THERMAL, true), PageSlot(FlightPage.GLIDE, true), PageSlot(FlightPage.TASK, true),
            PageSlot(FlightPage.MAP, true), PageSlot(FlightPage.VARIO, false),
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
                PageSlot(FlightPage.TASK, true), PageSlot(FlightPage.CUSTOM1, true), PageSlot(FlightPage.THERMAL, true),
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

/** The custom page grid: 2 columns by up to 4 rows. A wide box takes a row; two normal boxes share one. */
object PageGrid {
    const val COLUMNS = 2
    const val MAX_ROWS = 4

    /** The boxes laid out in rows, in order. A normal box followed by a wide one keeps its row to itself. */
    fun rows(boxes: List<PageBox>): List<List<PageBox>> {
        val out = ArrayList<List<PageBox>>()
        var open: PageBox? = null
        for (b in boxes) {
            if (b.wide) {
                open?.let { out += listOf(it); open = null }
                out += listOf(b)
            } else if (open == null) open = b
            else { out += listOf(open!!, b); open = null }
        }
        open?.let { out += listOf(it) }
        return out
    }

    /** The boxes that fit in [MAX_ROWS] rows, in order. */
    fun fit(boxes: List<PageBox>): List<PageBox> {
        val out = ArrayList<PageBox>()
        for (b in boxes) {
            if (rows(out + b).size > MAX_ROWS) break
            out += b
        }
        return out
    }

    /** True when one more normal box still fits. */
    fun canAdd(boxes: List<PageBox>): Boolean = rows(boxes + PageBox(BoxValue.CLIMB)).size <= MAX_ROWS
}

/**
 * The stored text: `1;pages:thermal,glide,task,map,-vario,-custom1,-custom2,-custom3;custom1:climb,avg30,wind*;...`.
 * A leading `-` is a page switched off, a trailing `*` a wide box. Sections, pages and boxes this version does not
 * know are skipped; known pages missing from the list come after it, in the standard order, switched off.
 */
object FlightPagesCodec {
    const val VERSION = "1"

    fun encode(s: FlightPagesSetup): String {
        val sb = StringBuilder(VERSION)
        sb.append(";pages:").append(s.pages.joinToString(",") { (if (it.on) "" else "-") + it.page.id })
        FlightPage.CUSTOMS.forEach { p ->
            sb.append(';').append(p.id).append(':')
                .append(s.boxesOf(p).joinToString(",") { it.value.id + if (it.wide) "*" else "" })
        }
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
        if (pages.isEmpty()) return FlightPagesSetup.DEFAULT.copy(boxes = boxesOf(sections))
        for (d in FlightPagesSetup.DEFAULT_PAGES) if (pages.none { it.page == d.page }) pages += PageSlot(d.page, false)
        if (pages.none { it.on && it.page != FlightPage.TASK }) {
            val i = pages.indexOfFirst { it.page == FlightPage.THERMAL }
            pages[i] = pages[i].copy(on = true)
        }
        return FlightPagesSetup(pages, boxesOf(sections))
    }

    private fun boxesOf(sections: Map<String, String>): List<List<PageBox>> = FlightPage.CUSTOMS.mapIndexed { i, p ->
        val raw = sections[p.id] ?: return@mapIndexed FlightPagesSetup.DEFAULT_BOXES[i]
        PageGrid.fit(raw.split(',').mapNotNull { b ->
            val t = b.trim()
            BoxValue.ofId(t.removeSuffix("*"))?.let { PageBox(it, t.endsWith("*")) }
        })
    }
}
