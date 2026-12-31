package com.paraglidingatlas.garud.record

import com.paraglidingatlas.garud.data.PulsePoint
import com.paraglidingatlas.garud.data.XctLink
import com.paraglidingatlas.garud.data.XctStore
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Strategy step 1: the pulse for XCTrack. Every reading from the strap comes through here ([HeartRateMonitor]).
 * With "Send pulse to XCTrack" on, a "$XCTOD" line goes to XCTrack's UDP sensor on this phone, at most once a
 * second, whether Garud is recording or only keeping XCTrack company. While [XctLinkService] runs, the readings are
 * also kept in a file, so the flight picked up from XCTrack gets its pulse.
 */
object XctPulse {
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "xc-pulse").apply { isDaemon = true } }
    private var socket: DatagramSocket? = null
    @Volatile private var lastSentAt = 0L
    @Volatile private var silentSent = true
    /** The file readings are kept in, while the companion service runs. */
    @Volatile var log: File? = null
    /** Lines XCTrack was sent since the app started, for the set-up screen ("sending"). */
    val sent = AtomicLong(0)

    fun onPulse(bpm: Int, rrMs: List<Int>, nowMs: Long = System.currentTimeMillis()) {
        val file = log
        if (file != null) io.execute { runCatching { file.appendText(XctLink.logLine(PulsePoint(nowMs, bpm, rrMs))) } }
        val st = XctStore.state.value
        if (!st.pulseOut || nowMs - lastSentAt < 900L) return
        lastSentAt = nowMs
        silentSent = false
        send(XctLink.sentence(bpm), st.port)
    }

    /** The strap went quiet: XCTrack's box shows "--" instead of the last number for ever. */
    fun onLost() {
        val st = XctStore.state.value
        if (!st.pulseOut || silentSent) return
        silentSent = true
        send(XctLink.sentence(null), st.port)
    }

    private fun send(line: String, port: Int) {
        io.execute {
            try {
                val s = socket ?: DatagramSocket().also { socket = it }
                val b = line.toByteArray(Charsets.US_ASCII)
                s.send(DatagramPacket(b, b.size, InetAddress.getLoopbackAddress(), port))
                sent.incrementAndGet()
            } catch (e: Exception) {
                runCatching { socket?.close() }
                socket = null
            }
        }
    }
}
