package com.paraglidingatlas.garud.l10n

import kotlin.concurrent.Volatile

/**
 * Wave 8, 8.6: languages. Every text the pilot can read is written in English in the code, wrapped in [tr].
 * A language is a table from the English text to its translation; a text with no translation stays English.
 * Values that change go in as {0}, {1}: `tr("Arrive {0} above {1}", height, name)`, so a translation can
 * move them. The table is set once when the app starts (the app restarts to change language), which keeps
 * texts made when a class is first used right as well.
 */
object L10n {
    @Volatile var code: String = "en"
        private set
    @Volatile private var table: Map<String, String> = emptyMap()

    fun set(code: String, table: Map<String, String>) { this.table = table; this.code = code }

    fun lookup(text: String): String = table[text] ?: text

    val size: Int get() = table.size

    /**
     * Reads a language file: one text per line, English, a tab, the translation. In both, a line break is
     * written \n, a tab \t and a backslash \\. Lines that are empty or start with # are skipped.
     */
    fun parse(file: String): Map<String, String> {
        val out = HashMap<String, String>()
        for (line in file.lineSequence()) {
            if (line.isEmpty() || line[0] == '#') continue
            val tab = line.indexOf('\t')
            if (tab <= 0 || tab == line.length - 1) continue
            out[unescape(line.substring(0, tab))] = unescape(line.substring(tab + 1))
        }
        return out
    }

    fun unescape(s: String): String {
        if ('\\' !in s) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) { 'n' -> sb.append('\n'); 't' -> sb.append('\t'); '\\' -> sb.append('\\'); else -> { sb.append(c); sb.append(s[i + 1]) } }
                i += 2
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }

    /** {0}, {1} ... in [pattern] replaced by [args]; anything else is left as it is. */
    fun fill(pattern: String, args: Array<out Any?>): String {
        if ('{' !in pattern) return pattern
        val sb = StringBuilder(pattern.length + 16)
        var i = 0
        while (i < pattern.length) {
            val c = pattern[i]
            if (c == '{') {
                val end = pattern.indexOf('}', i)
                val n = if (end > i + 1) pattern.substring(i + 1, end).toIntOrNull() else null
                if (n != null && n in args.indices) { sb.append(args[n].toString()); i = end + 1; continue }
            }
            sb.append(c); i++
        }
        return sb.toString()
    }
}

/** [text] in the pilot's language. */
fun tr(text: String): String = L10n.lookup(text)

/** [text] in the pilot's language, with {0}, {1} ... filled from [args]. */
fun tr(text: String, vararg args: Any?): String = L10n.fill(L10n.lookup(text), args)

/** One of two texts by count: [one] when [n] is 1, else [many]; then as [tr]. Each language translates both. */
fun trn(n: Int, one: String, many: String, vararg args: Any?): String = L10n.fill(L10n.lookup(if (n == 1) one else many), args)

/**
 * A text kept as a map by language ("en", "de" ...), as the trophy rules are: the pilot's language when the map
 * has it, else the English one through [tr].
 */
fun Map<String, String>.local(): String? = this[L10n.code] ?: this["en"]?.let { tr(it) }
