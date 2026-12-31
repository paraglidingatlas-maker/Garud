package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * The demo flights every build comes with (docs/specs/demo.md): the owner's own flights, 2020 to 2026, as thinned
 * IGC files in one zip in the app (assets/demo/flights.zip, made by tools/demo/build_demo.py from his private
 * library). On the first start they are read into the logbook as sample flights (ids start "demo-", like every
 * sample), in the background, newest first. The tracks are real; the pulse is invented ([DemoPulse]) and said so.
 * They never count for trophies, currency, gear or the passport and never go to the cloud, as for every sample.
 * The pilot removes them, and brings them back, in Settings, Demo.
 */
object DemoLibrary {
    const val ASSET = "demo/flights.zip"
    /** Whose flights they are, as shown on them. */
    const val PILOT = "Aninder Singh"
    const val LICENCE = "IPPI 5"
    /** In meta.json as the source name: how a library flight is told from an invented sample. */
    const val SOURCE_NAME = "demo-library"

    private const val PREFS = "demo_library"
    private const val KEY = "state"
    private const val NEW = 0        // never offered on this phone
    private const val STARTED = 1    // being added (an app closed half way goes on from here)
    private const val DONE = 2
    private const val REMOVED = -1   // the pilot removed them: never added again by itself
    /**
     * Bumped when the way a demo flight is read changes enough to show (2, chat 25: wrong-place fixes dropped, a
     * landing for files that stop at touch-down). A phone that has the flights from an older revision reads them
     * in again once.
     */
    const val DATA_REV = 2
    private const val KEY_REV = "rev"

    /** While adding: flights read so far and in all. Null when not adding. */
    data class Progress(val done: Int, val total: Int)

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress

    private val busy = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** A flight from the library (real track, invented pulse), not an invented sample. */
    fun isLibrary(meta: FlightMeta?): Boolean = meta?.demo == true && meta.sourceName == SOURCE_NAME

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Called when the app opens: adds the demo flights once, or goes on where a closed app stopped. */
    fun ensure(context: Context, inAir: () -> Boolean) {
        val app = context.applicationContext
        var state = prefs(app).getInt(KEY, NEW)
        if (state == DONE && prefs(app).getInt(KEY_REV, 1) < DATA_REV && !inAir()) {
            prefs(app).edit().putInt(KEY, NEW).apply(); state = NEW
        }
        if (state == NEW || state == STARTED) start(app, inAir)
    }

    /** Settings, Demo, "Add demo flights". */
    fun add(context: Context, inAir: () -> Boolean) {
        val app = context.applicationContext
        prefs(app).edit().putInt(KEY, NEW).apply()
        start(app, inAir)
    }

    /** Settings, Demo, "Remove demo flights": every sample flight goes, and none comes back by itself. */
    fun remove(context: Context) {
        val app = context.applicationContext
        prefs(app).edit().putInt(KEY, REMOVED).apply()
        FlightStore.deleteDemos(app)
    }

    private fun start(app: Context, inAir: () -> Boolean) {
        if (!busy.compareAndSet(false, true)) return
        scope.launch {
            try {
                val p = prefs(app)
                // The invented sample flights of earlier builds make way for the library.
                if (p.getInt(KEY, NEW) == NEW) { FlightStore.deleteDemos(app); p.edit().putInt(KEY, STARTED).apply() }
                val root = ImportStore.flights(app)
                val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull().orEmpty()
                val finished = app.assets.open(ASSET).use { zip ->
                    install(zip, root, ImportStore.tmp(app, "demo"), version,
                        // Never while recording or armed; and stop if the pilot removed them meanwhile.
                        goOn = { !inAir() && p.getInt(KEY, NEW) == STARTED },
                        onProgress = { done, total -> _progress.value = Progress(done, total); if (done % 40 == 0) FlightStore.changed() })
                }
                if (finished && p.getInt(KEY, NEW) == STARTED) p.edit().putInt(KEY, DONE).putInt(KEY_REV, DATA_REV).apply()
            } catch (e: Exception) {
                // Left as started: the next opening of the app goes on.
            } finally {
                _progress.value = null
                busy.set(false)
                FlightStore.changed()
            }
        }
    }

    /**
     * Reads every IGC file in [zip] into a sample flight folder under [root]. A flight already there is left alone, so
     * a second run only adds what is missing. Pure files, so it runs in tests. Returns false when [goOn] stopped it.
     */
    fun install(
        zip: InputStream, root: File, tmpRoot: File, app: String,
        goOn: () -> Boolean = { true }, onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Boolean {
        root.mkdirs()
        var done = 0
        var total = 0
        ZipInputStream(zip).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                // The zip starts with count.txt, the number of flights in it, for the progress line.
                if (e.name == COUNT) { total = String(z.readBytes()).trim().toIntOrNull() ?: 0; continue }
                if (e.isDirectory || !e.name.endsWith(".igc")) continue
                if (!goOn()) return false
                val bytes = z.readBytes()
                runCatching { one(root, tmpRoot, e.name, bytes, app) }
                done++
                onProgress(done, maxOf(total, done))
            }
        }
        tmpRoot.deleteRecursively()
        return true
    }

    const val COUNT = "count.txt"

    /** The id a library file is saved under: "demo-" and the start of its first fix. */
    fun idOf(firstMs: Long) = DemoFlights.PREFIX + FlightImport.idFor(firstMs)

    /** One file into one folder; null when it is no flight or is there already. */
    fun one(root: File, tmpRoot: File, name: String, bytes: ByteArray, app: String): String? {
        val p = (FlightImport.prepare(name, bytes) as? IgcPrepare.Ok)?.flight ?: return null
        val id = idOf(p.samples.first().t)
        val dir = File(root, id)
        if (dir.exists()) return null
        val samples = DemoPulse.invent(p.samples, p.events, seed = p.samples.first().t)
        val tmp = File(tmpRoot, id)
        tmp.deleteRecursively()
        tmpRoot.mkdirs()
        try {
            val meta = FlightMeta(app = app, wing = null, demo = true, source = FlightMeta.SOURCE_IMPORT, sourceName = SOURCE_NAME)
            FlightFiles.write(tmp, id, samples, emptyList(), FlightExtras(events = p.events, wind = p.wind), meta, pilot = Igc.pilotOf(PILOT))
            // No IGC file is kept: the track is thinned, so it is not a file to send to a contest, and it saves room.
            File(tmp, FlightFiles.IGC).delete()
            File(tmp, FlightFiles.RR).delete()
            File(tmp, FlightFiles.ACCEL).delete()
            if (!tmp.renameTo(dir)) { tmp.copyRecursively(dir, overwrite = false); tmp.deleteRecursively() }
            return id
        } catch (e: Exception) {
            tmp.deleteRecursively()
            throw e
        }
    }
}

/**
 * The invented pulse of a demo flight: the library's flights were recorded without a strap, so a made-up pulse
 * follows the flight (high at take-off, up in thermals and strong sink, up again before landing), to show what the
 * body screens look like. Always marked as invented where it is shown. The same flight always gets the same pulse.
 */
object DemoPulse {
    fun invent(samples: List<Sample>, events: List<FlightEvent>, seed: Long): List<Sample> {
        if (samples.isEmpty()) return samples
        val rnd = Random(seed)
        val takeOff = events.firstOrNull { it is FlightEvent.TakeOff }?.t ?: samples.first().t
        val landing = events.lastOrNull { it is FlightEvent.Landing }?.t ?: samples.last().t
        // Thermals as (from, to, average climb).
        val thermals = ArrayList<Triple<Long, Long, Double>>()
        var open: Long? = null
        for (e in events) when (e) {
            is FlightEvent.ThermalEntered -> open = e.t
            is FlightEvent.ThermalLeft -> { open?.let { thermals += Triple(it, e.t, e.avgClimb) }; open = null }
            else -> {}
        }
        val rest = 72.0 + rnd.nextDouble() * 10
        val wander = rnd.nextDouble() * 6.28
        var hr = rest + 22
        var prev = samples.first().t
        var ti = 0
        return samples.map { s ->
            val t = s.t
            while (ti < thermals.size && thermals[ti].second < t) ti++
            val th = thermals.getOrNull(ti)?.takeIf { t >= it.first }
            val phase = when {
                t < takeOff -> 22.0 + 20.0 * (1 - ((takeOff - t) / 120_000.0).coerceIn(0.0, 1.0))
                t > landing -> 6.0 + 22.0 * (1 - ((t - landing) / 180_000.0).coerceIn(0.0, 1.0))
                t - takeOff < 90_000 -> 8.0 + 38.0 * (1 - (t - takeOff) / 90_000.0)
                th != null -> 12.0 + 3.0 * th.third.coerceIn(0.0, 4.0)
                else -> 6.0
            }
            val sink = if (t in takeOff..landing && s.vario < -3f) 10.0 else 0.0
            val approach = if (t in (landing - 150_000)..landing) 18.0 * (1 - (landing - t) / 150_000.0) else 0.0
            val high = ((s.gpsAlt - 2000) / 1000).coerceIn(0.0, 3.0) * 2
            val target = rest + phase + sink + approach + high + 3 * sin(t / 400_000.0 + wander)
            val dt = ((t - prev) / 1000.0).coerceIn(1.0, 30.0)
            prev = t
            hr += (target - hr) * (1 - exp(-dt / 15.0)) + (rnd.nextDouble() - 0.5) * 2.0
            s.copy(hr = hr.coerceIn(55.0, 185.0).toInt())
        }
    }
}
