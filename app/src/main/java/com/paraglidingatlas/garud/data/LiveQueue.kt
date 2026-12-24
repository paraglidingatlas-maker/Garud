package com.paraglidingatlas.garud.data

import kotlinx.coroutines.delay
import java.io.File

/**
 * Wave 3, S2: live points waiting to be sent, oldest first. Pure: no files, no clock. Holds at most [cap] points;
 * when a point would go over it, the oldest tenth is dropped in one go (so a full queue file is rewritten once per
 * [dropStep] points, not on every point). The sender [peek]s a batch and [confirm]s exactly that batch only after the
 * server said Ok, so a failed send loses nothing, and points dropped or added meanwhile never confuse the count.
 */
class LiveQueueCore(val cap: Int = LiveQueue.CAP) {
    private val items = ArrayDeque<LivePoint>()

    val size: Int get() = items.size

    /** How many of the oldest points go at once when the queue is full: a tenth of [cap], at least 1. */
    val dropStep: Int get() = maxOf(1, cap / 10)

    /** Adds a point; returns how many old points were dropped to make room (0, or [dropStep] when it was full). */
    fun add(p: LivePoint): Int {
        var dropped = 0
        if (items.size >= cap) {
            val n = minOf(dropStep, items.size)
            repeat(n) { items.removeFirst() }
            dropped = n
        }
        items.addLast(p)
        return dropped
    }

    fun addAll(ps: List<LivePoint>): Int = ps.sumOf { add(it) }

    /** Up to [n] of the oldest points, without removing them. */
    fun peek(n: Int = LiveQueue.BATCH): List<LivePoint> = items.take(n)

    /**
     * Removes the points of [batch] (a [peek] the server accepted) that are still at the front. Points are matched
     * by value (time and position), not counted: if the cap dropped some of the batch while it was being sent, only
     * the rest of it goes, and newer points stay. If the queue was cleared meanwhile, nothing is removed. Returns
     * how many were removed.
     */
    fun confirm(batch: List<LivePoint>): Int {
        if (batch.isEmpty() || items.isEmpty()) return 0
        // Drops only take from the front, so what is left of the batch is still the queue's front, in order.
        val start = batch.indexOf(items.first())
        if (start < 0) return 0
        var removed = 0
        for (i in start until batch.size) {
            if (items.isEmpty() || items.first() != batch[i]) break
            items.removeFirst()
            removed++
        }
        return removed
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

    /** Removes exactly the points of [batch] that are still waiting (see [LiveQueueCore.confirm]). */
    @Synchronized
    fun confirm(batch: List<LivePoint>) {
        if (core.confirm(batch) == 0) return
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
        @Volatile private var shared: LiveQueue? = null

        /**
         * The one queue file of this phone, shared by the live feed and "new link" (which empties it, so points of
         * the old link are never sent to the new one).
         */
        fun shared(context: android.content.Context): LiveQueue = shared ?: synchronized(this) {
            shared ?: LiveQueue(File(context.applicationContext.filesDir, FILE)).also { shared = it }
        }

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
