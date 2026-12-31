package com.paraglidingatlas.garud.data

import android.content.Context
import android.content.Intent
import com.paraglidingatlas.garud.l10n.L10n
import java.util.Locale

/**
 * Wave 8, 8.6: the language of the app. The texts are English in the code; a language is a file in
 * assets/lang (see [L10n]). The choice is the phone's language when Garud has it, or one picked in Settings.
 * It is read once when the app starts, before anything is shown or said; changing it restarts the app.
 */
object Lang {
    data class Language(val code: String, val name: String)

    /** English is built in; the others need their file in assets/lang to be offered. */
    private val known = listOf(
        Language("en", "English"), Language("de", "Deutsch"), Language("fr", "Français"),
        Language("it", "Italiano"), Language("es", "Español"), Language("nb", "Norsk")
    )
    private const val FILE = "garud.lang"
    private const val KEY = "code"
    const val DIR = "lang"

    /** Dates, month names and the voice follow this. English stays British, as before. */
    @Volatile var locale: Locale = Locale.UK
        private set

    /** The languages this build can show, English first. */
    fun available(context: Context): List<Language> {
        val files = runCatching { context.assets.list(DIR)?.toSet() }.getOrNull().orEmpty()
        return known.filter { it.code == "en" || "${it.code}.txt" in files }
    }

    /** The pilot's pick: a language code, or "" for the phone's language. */
    fun saved(context: Context): String =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, "") ?: ""

    /** The language in use for [saved] on a phone set to [phone], out of [have]. Pure, for tests. */
    fun resolve(saved: String, phone: String, have: List<String>): String {
        if (saved in have) return saved
        val p = when (phone.lowercase(Locale.ROOT)) { "no", "nn", "nb" -> "nb"; else -> phone.lowercase(Locale.ROOT) }
        return if (p in have) p else "en"
    }

    /** Called once from [com.paraglidingatlas.garud.GarudApp]. */
    fun load(context: Context) {
        val have = available(context).map { it.code }
        val code = resolve(saved(context), Locale.getDefault().language, have)
        val table = if (code == "en") emptyMap() else runCatching {
            context.assets.open("$DIR/$code.txt").bufferedReader(Charsets.UTF_8).use { L10n.parse(it.readText()) }
        }.getOrDefault(emptyMap())
        L10n.set(code, table)
        locale = if (code == "en") Locale.UK else Locale.forLanguageTag(code)
    }

    /** Saves the pick. The caller restarts the app with [restart] when no flight is being recorded. */
    fun choose(context: Context, code: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, code).commit()
    }

    /** Closes the app and opens it again, so every text is made in the new language. */
    fun restart(context: Context) {
        val app = context.applicationContext
        val intent = app.packageManager.getLaunchIntentForPackage(app.packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        app.startActivity(intent)
        Runtime.getRuntime().exit(0)
    }
}
