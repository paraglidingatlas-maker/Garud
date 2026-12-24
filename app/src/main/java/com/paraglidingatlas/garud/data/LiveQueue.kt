package com.paraglidingatlas.garud.data

import kotlinx.coroutines.delay
import java.io.File

/**
 * Wave 3, S2: live points waiting to be sent, oldest first. Pure: no files, no clock. Holds at most [cap] points and
 * drops the oldest first when full. The sender [peek]s a batch and [confirm]s it only after the server said Ok, so a
 * failed send loses nothing.
 */
class LiveQueueCore(val cap: Int = LiveQueue.CAP) {
    private val items = ArrayDeque<LivePoint>()

    val size: Int get() = items.size

    /** Adds a point; returns how many old points were dropped to make room (0 or 1). */
    fun add(p: LivePoint): Int {
        items.addLast(p)
        var dropped = 0
        while (items.size > cap) { items.removeFirst(); dropped++ }
        return dropped
    }

    fun addAll(ps: List<LivePoint>): Int = ps.sumOf { add(it) }

    /** Up to [n] of the oldest points, without removing them. */
    fun peek(n: Int = LiveQueue.BATCH): List<LivePoint> = items.take(n)

    /** Removes the [n] oldest points: the ones the server accepted. */
    fun confirm(n: Int) {
        repeat(minOf(n, items.size)) { items.removeFirst() }
    }

    fun all(): List<LivePoint> = items.toList()

    fun clear() = items.clear()
}

/**
 * The queue kept in `files/live-queue.jsonl`, one point per line, so it survives a crash or restart. A new point is
 * appended (one short write); a confirmed batch or a cap overflow rewrites the file through a temporary file and a
 * rename, so a cut-off write never loses the rest. A torn last line is skipped when read. Thread safe; call off the
 * main thread.
 */
class LiveQueue(private val file: File, cap: Int = CAP) {
    private val core = LiveQueueCore(cap)

    init {
        synchronized(this) {
            try {
                if (file.exists()) file.forEachLine { line -> LiveJson.pointFrom(line)?.let { core.add(it) } }
            } catch (_: Exception) {
                // A damaged file: start again with what was read.
            }
        }
    }

    val size: Int @Synchronized get() = core.size

    @Synchronized
    fun add(p: LivePoint) {
        val clean = LiveJson.clean(p) ?: return
        val dropped = core.add(clean)
        try {
            if (dropped > 0) rewrite() else file.appendText(LiveJson.point(clean).toString() + "\n")
        } catch (_: Exception) {
            // No space or no file: the point stays in memory and is sent from there.
        }
    }

    @Synchronized
    fun peek(n: Int = BATCH): List<LivePoint> = core.peek(n)

    @Synchronized
    fun confirm(n: Int) {
        if (n <= 0) return
        core.confirm(n)
        try { rewrite() } catch (_: Exception) {}
    }

    @Synchronized
    fun clear() {
        core.clear()
        try { file.delete() } catch (_: Exception) {}
    }

    private fun rewrite() {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.bufferedWriter().use { w -> for (p in core.all()) { w.write(LiveJson.point(p).toString()); w.write("\n") } }
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    companion object {
        const val FILE = "live-queue.jsonl"
        /** At most this many points kept (about 3.5 days at one every 15 s). */
        const val CAP = 20_000
        /** At most this many points a call (the server's limit). */
        const val BATCH = 500
    }
}

/**
 * Wave 3, S2: how long to wait before trying again while there is no signal: 30 s, 60 s, 2 min, then every 5 min.
 * [reset] after a success.
 */
class LiveBackoff {
    private var step = 0

    fun next(): Long = DELAYS_MS[minOf(step, DELAYS_MS.size - 1)].also { step++ }

    fun reset() { step = 0 }

    val failures: Int get() = step

    companion object {
        val DELAYS_MS = listOf(30_000L, 60_000L, 120_000L, 300_000L)
    }
}

/**
 * Wave 3, for S3 and T1: the queue's retry for one call (an alert, "Landed OK", "Need pickup"). Calls [call] until it
 * is Ok or the server refuses it (a refusal will not change by retrying), waiting while offline: every [everyMs] when
 * given, else by [LiveBackoff]; gives up after [maxMs] and returns the last result. Cancel the coroutine to stop.
 *
 * `LiveRetry.untilDone(maxMs = 30 * 60_000L, everyMs = 30_000L) { api.raiseAlert(...) }`
 */
object LiveRetry {
    suspend fun <T> untilDone(
        maxMs: Long = 30 * 60_000L,
        everyMs: Long? = null,
        now: () -> Long = System::currentTimeMillis,
        sleep: suspend (Long) -> Unit = { delay(it) },
        call: suspend () -> LiveResult<T>
    ): LiveResult<T> {
        val until = now() + maxMs
        val backoff = LiveBackoff()
        while (true) {
            val r = call()
            if (r !is LiveResult.Failed || !r.offline) return r
            val wait = everyMs ?: backoff.next()
            if (now() + wait > until) return r
            sleep(wait)
        }
    }
}
