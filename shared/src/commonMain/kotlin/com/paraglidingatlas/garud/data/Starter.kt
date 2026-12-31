package com.paraglidingatlas.garud.data

/**
 * Starter Garud (28 Dec 2026): a pilot who says "student" or "new pilot" on the welcome cards starts with a short home
 * screen, one simple flight page and the basic settings. Nothing is removed or locked: every tile, page and setting
 * is still there to add, and anything the pilot has arranged by hand is kept. A level left on "Auto" ("") keeps the
 * full app, so an install from before this change looks the same.
 */
object Starter {
    fun isStarter(pilotLevel: String): Boolean = pilotLevel == "student" || pilotLevel == "new"
}
