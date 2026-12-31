package com.paraglidingatlas.garud.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.paraglidingatlas.garud.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import com.paraglidingatlas.garud.l10n.tr

/**
 * Terrarium elevation tiles on the phone (I3, beta): files/terrain/12/x/y.png, downloaded with "Save map for
 * this area" and, while flying with signal, around the pilot. Decoded tiles are kept in a small memory cache.
 * [heightAt] reads only what is on the phone (disk or memory) and never waits for the network: call it off
 * the main thread, since the first look at a tile decodes it from disk.
 *
 * Source: AWS open data "Terrain Tiles" (Mapzen), free and without a key.
 */
object TerrainStore : TerrainSource {
    private const val URL_FMT = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/%d/%d/%d.png"
    private const val MEMORY_TILES = 24
    private const val RETRY_MS = 120_000L

    /** Credit for the elevation data, shown where the terrain is used. */
    val CREDIT: String get() = tr("Terrain: Mapzen Terrain Tiles on AWS (SRTM, GMTED and others)")

    private var base: File? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val memory = object : LinkedHashMap<String, TerrainTile>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TerrainTile>?) = size > MEMORY_TILES
    }
    /** Tiles known to be missing on disk, so a lookup does not hit the file system every second. */
    private val missing = HashSet<String>()
    private val inFlight = HashSet<String>()
    private val failedAt = HashMap<String, Long>()

    fun init(c: Context) { synchronized(this) { if (base == null) base = File(c.applicationContext.filesDir, "terrain") } }

    private fun name(z: Int, x: Int, y: Int) = "$z/$x/$y"
    private fun file(z: Int, x: Int, y: Int): File? = base?.let { File(it, "$z/$x/$y.png") }

    /** The decoded tile, from memory or disk, or null when it is not on the phone. */
    fun tile(z: Int, x: Int, y: Int): TerrainTile? {
        val n = name(z, x, y)
        synchronized(this) {
            memory[n]?.let { return it }
            if (n in missing) return null
        }
        val f = file(z, x, y)
        val t = if (f != null && f.exists()) decode(z, x, y, f) else null
        synchronized(this) { if (t != null) memory[n] = t else missing += n }
        return t
    }

    private fun decode(z: Int, x: Int, y: Int, f: File): TerrainTile? = try {
        val o = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inPremultiplied = false; inScaled = false }
        val bmp = BitmapFactory.decodeFile(f.path, o)
        if (bmp == null || bmp.width != TerrainTiles.SIZE || bmp.height != TerrainTiles.SIZE) { bmp?.recycle(); f.delete(); null }
        else {
            val px = IntArray(TerrainTiles.SIZE * TerrainTiles.SIZE)
            bmp.getPixels(px, 0, TerrainTiles.SIZE, 0, 0, TerrainTiles.SIZE, TerrainTiles.SIZE)
            bmp.recycle()
            TerrainTile(z, x, y, Terrain.decodeTile(px))
        }
    } catch (_: Exception) { null }

    override fun heightAt(lat: Double, lon: Double): Double? = Terrain.lookup(lat, lon) { z, x, y -> tile(z, x, y) }

    /** Downloads one tile to disk. True when it is there afterwards. */
    fun fetch(z: Int, x: Int, y: Int): Boolean {
        val f = file(z, x, y) ?: return false
        if (f.exists() && f.length() > 0) return true
        return try {
            val conn = URL(String.format(java.util.Locale.US, URL_FMT, z, x, y)).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 10_000
                conn.readTimeout = 20_000
                conn.setRequestProperty("User-Agent", tr("Garud/{0} (Android)", BuildConfig.VERSION_NAME))
                if (conn.responseCode != 200) return false
                f.parentFile?.mkdirs()
                val tmp = File(f.parentFile, f.name + ".tmp")
                conn.inputStream.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
                if (!tmp.renameTo(f)) { tmp.delete(); return false }
                synchronized(this) { missing -= name(z, x, y) }
                true
            } finally { conn.disconnect() }
        } catch (_: Exception) { false }
    }

    /** Fetches, in the background, the tiles within ~[radiusKm] of the pilot that are not on the phone yet. Never waits. */
    fun ensureAround(lat: Double, lon: Double, radiusKm: Double = 3.0) {
        val now = System.currentTimeMillis()
        val want = TerrainTiles.around(lat, lon, radiusKm).filter { (x, y) ->
            val n = name(TerrainTiles.ZOOM, x, y)
            synchronized(this) {
                if (n in inFlight || memory.containsKey(n)) return@filter false
                if ((failedAt[n] ?: Long.MIN_VALUE / 2) + RETRY_MS > now) return@filter false
            }
            file(TerrainTiles.ZOOM, x, y)?.exists() == false
        }
        for ((x, y) in want) {
            val n = name(TerrainTiles.ZOOM, x, y)
            synchronized(this) { inFlight += n }
            scope.launch {
                val ok = fetch(TerrainTiles.ZOOM, x, y)
                synchronized(this@TerrainStore) { inFlight -= n; if (!ok) failedAt[n] = System.currentTimeMillis() else failedAt.remove(n) }
            }
        }
    }

    /**
     * Saves the terrain around a point for flying without signal (blocking; call from a background thread).
     * [onProgress] gets (done, total). Returns the number of tiles that failed.
     */
    fun saveArea(c: Context, lat: Double, lon: Double, onProgress: (Int, Int) -> Unit): Int {
        init(c)
        val tiles = TerrainTiles.around(lat, lon, TerrainTiles.saveRadiusKm(lat, lon))
        var failed = 0
        tiles.forEachIndexed { i, (x, y) ->
            if (!fetch(TerrainTiles.ZOOM, x, y)) failed++
            onProgress(i + 1, tiles.size)
        }
        return failed
    }

    /** Whether the tile under a point is on the phone (no decoding). */
    fun hasTileAt(lat: Double, lon: Double): Boolean {
        val x = kotlin.math.floor(TerrainTiles.x(lon)).toInt(); val y = kotlin.math.floor(TerrainTiles.y(lat)).toInt()
        return file(TerrainTiles.ZOOM, x, y)?.exists() == true
    }
}
