package com.paraglidingatlas.garud.game

import android.content.Context
import com.paraglidingatlas.garud.data.SiteChoice
import com.paraglidingatlas.garud.data.SiteStore
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * G0.2: a JSON file bundled in the app with a newer copy on GitHub Pages, after [SiteStore] (which is left as it is):
 * the higher version wins, at most one download a day, a size cap, and a download is used only when [parse] accepts it
 * (for rules: lint, then parse). Kept in files/game/. Reads and downloads off the main thread.
 */
class VersionedAsset<T : Any>(
    private val asset: String,
    val remoteUrl: String,
    private val fileName: String,
    private val prefKey: String,
    private val maxBytes: Long,
    private val parse: (String) -> T?,
    private val version: (T) -> Int
) {
    @Volatile private var current: T? = null

    private fun file(context: Context) = File(GameFiles.dir(context), fileName)
    private fun prefs(context: Context) = context.getSharedPreferences("garud", Context.MODE_PRIVATE)

    /** The higher of the bundled and the downloaded copy. */
    fun load(context: Context): T? {
        current?.let { return it }
        val bundled = runCatching { context.assets.open(asset).bufferedReader().use { it.readText() } }.getOrNull()?.let(parse)
        val local = GameFiles.readOrNull(file(context))?.let(parse)
        return choose(bundled, local, version).also { current = it }
    }

    /** Looks for a newer copy once a day. True when one was taken. Never throws. */
    fun refresh(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val have = load(context)
        if (!SiteChoice.shouldFetch(prefs(context).getLong(prefKey, 0), nowMs)) return false
        val body = runCatching { download(remoteUrl, maxBytes) }.getOrNull() ?: return false
        prefs(context).edit().putLong(prefKey, nowMs).apply()
        val remote = parse(body) ?: return false
        if (have != null && version(remote) <= version(have)) return false
        runCatching { GameFiles.writeAtomic(file(context), body) }
        current = remote
        return true
    }

    companion object {
        /** The downloaded copy wins only when it read cleanly and its version is higher. */
        fun <T : Any> choose(bundled: T?, remote: T?, version: (T) -> Int): T? = when {
            bundled == null -> remote
            remote != null && version(remote) > version(bundled) -> remote
            else -> bundled
        }

        fun download(url: String, max: Long): String {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", "Garud")
            try {
                if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
                if (c.contentLengthLong > max) throw java.io.IOException("too large")
                return c.inputStream.use { SiteStore.readCapped(it, max) }
            } finally { c.disconnect() }
        }
    }
}

/** The game's rules: bundled assets/game/rules.json, or the published copy when its version is higher. */
object RulesStore {
    const val REMOTE_URL = "https://paraglidingatlas-maker.github.io/Garud/game/rules.json"
    const val MAX_BYTES = 256L * 1024

    private val asset = VersionedAsset("game/rules.json", REMOTE_URL, "rules.json", "gameRulesFetchedMs", MAX_BYTES,
        { t -> Rules.load(t)?.takeIf { Discovery.lint(t).isEmpty() }?.copy(introductions = Discovery.parse(t)) }, { it.version }) // G1, builder B: introductions linted and read

    fun load(context: Context): RuleSet? = asset.load(context)

    fun refresh(context: Context): Boolean = asset.refresh(context)
}
