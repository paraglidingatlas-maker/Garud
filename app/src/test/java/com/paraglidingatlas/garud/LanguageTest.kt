package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Lang
import com.paraglidingatlas.garud.l10n.L10n
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Wave 8, 8.6: the translation table, and every language file shipped in assets/lang. */
class LanguageTest {
    @After fun backToEnglish() = L10n.set("en", emptyMap())

    private val files: List<File>
        get() = (File("src/main/assets/lang").listFiles() ?: emptyArray()).filter { it.name.endsWith(".txt") }.sortedBy { it.name }

    private fun holes(s: String) = Regex("\\{\\w+\\}").findAll(s).map { it.value }.toSet()
    private fun formats(s: String) = Regex("%[-+,0#]*\\d*(?:\\.\\d+)?[a-zA-Z]").findAll(s).map { it.value }.toList()

    @Test fun englishIsTheTextItself() {
        assertEquals("Start flight", tr("Start flight"))
        assertEquals("Arrive 120 m above Goal", tr("Arrive {0} above {1}", "120 m", "Goal"))
        assertEquals("1 flight", trn(1, "{0} flight", "{0} flights", 1))
        assertEquals("3 flights", trn(3, "{0} flight", "{0} flights", 3))
    }

    @Test fun aTranslationCanMoveTheValues() {
        L10n.set("de", L10n.parse("Arrive {0} above {1}\tÜber {1} mit {0} ankommen\n{0} flights\t{0} Flüge\n"))
        assertEquals("Über Ziel mit 120 m ankommen", tr("Arrive {0} above {1}", "120 m", "Ziel"))
        assertEquals("3 Flüge", trn(3, "{0} flight", "{0} flights", 3))
        assertEquals("1 flight", trn(1, "{0} flight", "{0} flights", 1)) // not in the table: stays English
        assertEquals("Not translated", tr("Not translated"))
    }

    @Test fun fileEscapesAreRead() {
        val t = L10n.parse("# a comment\n\nStart\\nflight\tFlug\\nstarten\n\\nPosition: \t\\nPosition: \nbroken line\n")
        assertEquals("Flug\nstarten", t["Start\nflight"])
        assertEquals(2, t.size)
    }

    @Test fun bracesThatAreNotValuesStay() {
        assertEquals("{x} and {9} stay, 7 goes in", tr("{x} and {9} stay, {0} goes in", 7))
    }

    @Test fun thePhoneLanguagePicksTheFile() {
        val have = listOf("en", "de", "nb")
        assertEquals("de", Lang.resolve("", "de", have))
        assertEquals("nb", Lang.resolve("", "no", have))
        assertEquals("en", Lang.resolve("", "pt", have))
        assertEquals("de", Lang.resolve("de", "fr", have))
        assertEquals("en", Lang.resolve("it", "pt", have)) // a saved pick whose file is gone
    }

    @Test fun everyLanguageFileKeepsTheValuesAndTheSpaces() {
        for (f in files) {
            val table = L10n.parse(f.readText(Charsets.UTF_8))
            assertTrue("${f.name} is empty", table.size > 100)
            for ((en, t) in table) {
                assertTrue("${f.name}: values differ in \"$en\"", holes(en).containsAll(holes(t)))
                assertEquals("${f.name}: number formats differ in \"$en\"", formats(en), formats(t))
                assertEquals("${f.name}: spaces at the start differ in \"$en\"", en.takeWhile { it == ' ' || it == '\n' }, t.takeWhile { it == ' ' || it == '\n' })
                assertEquals("${f.name}: spaces at the end differ in \"$en\"", en.takeLastWhile { it == ' ' || it == '\n' }, t.takeLastWhile { it == ' ' || it == '\n' })
                assertTrue("${f.name}: an em-dash in \"$en\"", '—' !in t || '—' in en)
            }
            // The number formats still work when filled in.
            for ((en, t) in table) if (formats(en).isNotEmpty() && formats(en).all { it.last() in "df" }) {
                val args = formats(en).map { if (it.last() == 'd') 3 else 1.5 }.toTypedArray()
                String.format(java.util.Locale.US, t, *args)
            }
        }
    }

    @Test fun wordingThatLogicLeansOnStaysAPrefix() {
        for (f in files) {
            L10n.set(f.nameWithoutExtension, L10n.parse(f.readText(Charsets.UTF_8)))
            assertTrue(f.name, tr("Airspace data is {0} days old", 9).startsWith(tr("Airspace data is")))
            assertTrue(f.name, tr("Could not start recording: {0}", "x").startsWith(tr("Could not start")))
            assertTrue(f.name, tr("Live tracking: {0}{1}", "a", "b").startsWith(tr("Live tracking: ")))
        }
    }
}
