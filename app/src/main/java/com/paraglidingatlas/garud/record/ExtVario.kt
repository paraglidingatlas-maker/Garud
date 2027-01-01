package com.paraglidingatlas.garud.record

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.paraglidingatlas.garud.data.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID
import com.paraglidingatlas.garud.l10n.tr

// Wave 6, 6.1: a Bluetooth vario as the source of pressure and climb.

sealed interface VarioLinkState {
    data object Off : VarioLinkState
    data object Searching : VarioLinkState
    data class Connecting(val name: String) : VarioLinkState
    data class Connected(val name: String) : VarioLinkState
    data class Problem(val message: String) : VarioLinkState
}

/** A device seen in the search: BLE nearby, or a classic one paired in the phone's Bluetooth settings. */
data class FoundVario(val name: String, val address: String, val classic: Boolean, val likely: Boolean)

/** The latest reading, for the screens. */
data class VarioLive(val atMs: Long = 0, val varioMs: Double? = null, val pressureHpa: Double? = null,
                     val stdAltM: Double? = null, val batteryPct: Int? = null, val kind: String = "")

/**
 * Connects to a Bluetooth vario (BLE Nordic UART or HM-10 serial, or classic serial SPP), reads its sentences
 * ([NmeaVario]) and feeds [FlightRecorder.onBaro] while it is fresh. The phone's barometer listener skips its own
 * calls while [fresh] is true. Reconnects by itself when the link drops, as the strap does.
 */
@SuppressLint("MissingPermission", "StaticFieldLeak") // Only the application context is kept. Callers check the Bluetooth permissions first (the screen asks for them).
object ExtVario {
    private val NUS_SERVICE = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
    private val NUS_TX = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
    private val HM10_SERVICE = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
    private val HM10_CHAR = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")
    private val CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    private val SPP = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")

    /** A reading older than this is not used: the phone's barometer takes over. */
    const val FRESH_MS = 3_000L
    val LOST_NOTE: String get() = tr("Vario lost, using phone")
    val LOST_NOTE_NO_BARO: String get() = tr("Vario lost, climb from GPS")

    private val _state = MutableStateFlow<VarioLinkState>(VarioLinkState.Off)
    val state: StateFlow<VarioLinkState> = _state
    private val _found = MutableStateFlow<List<FoundVario>>(emptyList())
    val found: StateFlow<List<FoundVario>> = _found
    private val _live = MutableStateFlow(VarioLive())
    val live: StateFlow<VarioLive> = _live

    /** Lazy: the recorder touches this object in plain JVM tests, where there is no main looper. */
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var app: Context? = null
    @Volatile private var wanted: FoundVario? = null
    /** Started by the recording or the pre-flight check, not by the pilot: let go when the recording ends. */
    @Volatile private var auto = false
    private var scanning = false
    private var gatt: BluetoothGatt? = null
    @Volatile private var socket: BluetoothSocket? = null
    private var reader: Thread? = null
    @Volatile private var lastReadingWall = 0L
    /** A fresh reading was used during this recording, so going quiet is worth saying. */
    @Volatile private var usedThisFlight = false
    private val buffer = LineBuffer()
    private val filter = VarioFilter()
    private var lastLiveMs = 0L

    /** The vario sent a reading in the last [FRESH_MS]. Cheap: the phone's barometer listener calls it each event. */
    fun fresh(nowMs: Long = System.currentTimeMillis()): Boolean = lastReadingWall != 0L && nowMs - lastReadingWall < FRESH_MS

    /** For the in-flight status line: the vario was in use this flight and has gone quiet. */
    fun lostNote(nowMs: Long, phoneHasBarometer: Boolean): String? =
        if (usedThisFlight && wanted != null && !fresh(nowMs)) (if (phoneHasBarometer) LOST_NOTE else LOST_NOTE_NO_BARO) else null

    /** Called by the recorder at the start of each recording. */
    fun onRecordingStart() { usedThisFlight = fresh() }

    fun hasPermission(c: Context): Boolean {
        val need = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        return need.all { ContextCompat.checkSelfPermission(c, it) == PackageManager.PERMISSION_GRANTED }
    }

    private fun adapter(): BluetoothAdapter? = (app?.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    // ---------- search ----------

    /** Looks for varios: BLE ones nearby, and classic ones already paired in the phone's settings. */
    fun search(context: Context) {
        app = context.applicationContext
        val a = adapter()
        if (a == null || !a.isEnabled) { _state.value = VarioLinkState.Problem(tr("Bluetooth is off")); return }
        val paired = try {
            a.bondedDevices.orEmpty().filter { it.type == BluetoothDevice.DEVICE_TYPE_CLASSIC || it.type == BluetoothDevice.DEVICE_TYPE_DUAL }
                .map { FoundVario(it.name ?: it.address, it.address, classic = true, likely = looksLikeVario(it.name)) }
        } catch (_: SecurityException) { emptyList() }
        _found.value = paired.sortedByDescending { it.likely }
        if (wanted == null) _state.value = VarioLinkState.Searching
        val scanner = a.bluetoothLeScanner ?: return
        if (scanning) return
        try {
            scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scanCallback)
            scanning = true
            main.postDelayed({ stopSearch() }, 30_000)
        } catch (_: SecurityException) {
            _state.value = VarioLinkState.Problem(tr("Bluetooth permission needed"))
        }
    }

    fun stopSearch() {
        if (scanning) {
            scanning = false
            try { adapter()?.bluetoothLeScanner?.stopScan(scanCallback) } catch (_: Exception) {}
        }
        if (wanted == null && _state.value == VarioLinkState.Searching) _state.value = VarioLinkState.Off
    }

    /** Names the common varios advertise; they are listed first. */
    fun looksLikeVario(name: String?): Boolean {
        val n = name?.lowercase() ?: return false
        return listOf(tr("xc tracer"), "xctracer", "xct", "bluefly", "bfv", "skytraxx", "flytec", "brauniger", "bräuniger",
            "openvario", "vario", "lk8", "flymaster", "syride", "naviter", "oudie", "gps-bt", "softrf", "flarm", "fanet").any { it in n }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val d = result.device ?: return
            val name = try { result.scanRecord?.deviceName ?: d.name } catch (_: SecurityException) { null } ?: return
            val uuids = result.scanRecord?.serviceUuids.orEmpty()
            val likely = looksLikeVario(name) || ParcelUuid(NUS_SERVICE) in uuids || ParcelUuid(HM10_SERVICE) in uuids
            val cur = _found.value
            if (cur.any { it.address == d.address }) return
            _found.value = (cur + FoundVario(name, d.address, classic = false, likely = likely)).sortedByDescending { it.likely }
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            if (wanted == null) _state.value = VarioLinkState.Problem(tr("Search failed ({0})", errorCode))
        }
    }

    // ---------- connect ----------

    /** Connects to [v] and keeps the link until [stop]. [byPilot]: chosen on the screen (kept after the flight). */
    fun connect(context: Context, v: FoundVario, byPilot: Boolean = true) {
        app = context.applicationContext
        stopSearch()
        closeLink()
        wanted = v
        auto = !byPilot
        buffer.clear(); filter.reset()
        open(v)
    }

    /** Review fix: a recording holds the link it may have opened by itself; the pre-flight check then leaves it. */
    @Volatile private var heldByRecording = false
    /** Pre-flight checks open now (the link a check opened is let go when the last one closes without a recording). */
    private var checksOpen = 0

    /**
     * The remembered vario, if any and if not already connected: from the recording start ([forRecording]) and the
     * pre-flight check.
     */
    fun ensure(context: Context, forRecording: Boolean = false) {
        if (forRecording) heldByRecording = true
        val p = Settings.state.value
        if (p.extVarioAddress.isBlank() || wanted != null || !hasPermission(context)) return
        connect(context, FoundVario(p.extVarioName.ifBlank { tr("Vario") }, p.extVarioAddress, p.extVarioClassic, true), byPilot = false)
    }

    /** At the end of a recording: a link the recording opened by itself is closed again. */
    fun releaseIfAuto() {
        usedThisFlight = false
        heldByRecording = false
        if (auto && synchronized(this) { checksOpen } == 0) stop()
    }

    /** The pre-flight check opened: connect the remembered vario so its row can go green. */
    fun checkOpened(context: Context) {
        synchronized(this) { checksOpen++ }
        ensure(context)
    }

    /**
     * Review fix: the pre-flight check closed. A link it opened by itself is closed again unless a recording took it
     * over, after [CHECK_GRACE_MS] (the check usually closes just as the recording starts), so it does not keep
     * reconnecting all day when no flight follows.
     */
    fun checkClosed() {
        synchronized(this) { checksOpen = (checksOpen - 1).coerceAtLeast(0) }
        main.postDelayed({
            val idle = synchronized(this) { checksOpen } == 0
            if (shouldReleaseAfterCheck(auto, heldByRecording, FlightRecorder.state.value.recording, idle)) stop()
        }, CHECK_GRACE_MS)
    }

    /** Pure: let go of the link after the pre-flight check closed? */
    fun shouldReleaseAfterCheck(openedByItself: Boolean, heldByRecording: Boolean, recording: Boolean, noCheckOpen: Boolean): Boolean =
        openedByItself && !heldByRecording && !recording && noCheckOpen

    const val CHECK_GRACE_MS = 15_000L

    fun stop() {
        wanted = null
        auto = false
        stopSearch()
        closeLink()
        lastReadingWall = 0L
        TrafficFeed.clear()
        _state.value = VarioLinkState.Off
    }

    private fun open(v: FoundVario) {
        val a = adapter()
        if (a == null || !a.isEnabled) { _state.value = VarioLinkState.Problem(tr("Bluetooth is off")); retryLater(); return }
        val device = try { a.getRemoteDevice(v.address) } catch (_: Exception) { null }
        if (device == null) { _state.value = VarioLinkState.Problem(tr("Device not found")); return }
        _state.value = VarioLinkState.Connecting(v.name)
        if (v.classic) openSpp(device, v) else {
            val ctx = app ?: return
            try { gatt = device.connectGatt(ctx, false, gattCallback, BluetoothDevice.TRANSPORT_LE) }
            catch (_: SecurityException) { _state.value = VarioLinkState.Problem(tr("Bluetooth permission needed")) }
        }
    }

    private fun retryLater() {
        main.postDelayed({ val w = wanted; if (w != null && gatt == null && socket == null) open(w) }, 3_000)
    }

    private fun closeLink() {
        try { gatt?.disconnect(); gatt?.close() } catch (_: Exception) {}
        gatt = null
        try { socket?.close() } catch (_: Exception) {}
        socket = null
        reader = null
    }

    private fun openSpp(device: BluetoothDevice, v: FoundVario) {
        val t = Thread({
            val s = try { device.createRfcommSocketToServiceRecord(SPP) } catch (_: Exception) { null }
            if (s == null) { main.post { if (wanted === v) { _state.value = VarioLinkState.Problem(tr("Could not open the serial link")); retryLater() } }; return@Thread }
            try {
                try { adapter()?.cancelDiscovery() } catch (_: Exception) {}
                s.connect()
                socket = s
                main.post { if (wanted === v) _state.value = VarioLinkState.Connected(v.name) }
                val input = s.inputStream
                val bytes = ByteArray(512)
                while (wanted === v) {
                    val n = input.read(bytes)
                    if (n < 0) break
                    onBytes(bytes, n)
                }
            } catch (_: Exception) {
            } finally {
                try { s.close() } catch (_: Exception) {}
                if (socket === s) socket = null
                main.post { if (wanted === v) { _state.value = VarioLinkState.Connecting(v.name); retryLater() } }
            }
        }, "garud-vario-spp")
        reader = t
        t.start()
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                try { g.discoverServices() } catch (_: SecurityException) {}
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                try { g.close() } catch (_: Exception) {}
                main.post {
                    if (gatt === g) gatt = null
                    val w = wanted
                    if (w != null) { _state.value = VarioLinkState.Connecting(w.name); retryLater() }
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val ch = g.getService(NUS_SERVICE)?.getCharacteristic(NUS_TX)
                ?: g.getService(HM10_SERVICE)?.getCharacteristic(HM10_CHAR)
            if (ch == null) {
                main.post {
                    wanted = null
                    closeLink()
                    _state.value = VarioLinkState.Problem(tr("This device sends no vario data Garud can read"))
                }
                return
            }
            try {
                g.setCharacteristicNotification(ch, true)
                val d = ch.getDescriptor(CCCD)
                if (d != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    else {
                        @Suppress("DEPRECATION") d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION") g.writeDescriptor(d)
                    }
                }
            } catch (_: SecurityException) {}
            val name = wanted?.name ?: tr("Vario")
            main.post { if (wanted != null) _state.value = VarioLinkState.Connected(name) }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
            onBytes(value, value.size)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION") ch.value?.let { onBytes(it, it.size) }
            }
        }
    }

    // ---------- readings ----------

    @Synchronized
    private fun onBytes(bytes: ByteArray, n: Int) {
        for (line in buffer.feed(bytes, n)) {
            if (TrafficFeed.onLine(line)) continue // Step 15: a FLARM or FANET device's traffic sentences
            val r = NmeaVario.parse(line) ?: continue
            val alt = r.stdAltM ?: continue
            val now = System.currentTimeMillis()
            val own = filter.update(alt, now / 1000.0)
            // The vario's own climb is already filtered: used as it comes. Without one (BlueFly PRS), the filter's.
            val climb = r.varioMs ?: own
            lastReadingWall = now
            // Demo mode: the simulated flight's invented climb is not mixed with a real device.
            val rec = FlightRecorder.state.value
            if (!rec.demo) {
                FlightRecorder.onBaro(filter.altitude, climb, external = true)
                if (rec.recording) usedThisFlight = true
            }
            if (now - lastLiveMs >= 250) {
                lastLiveMs = now
                _live.value = VarioLive(now, climb, r.pressurePa?.let { it / 100.0 }, alt, r.batteryPct ?: _live.value.batteryPct, r.kind)
            }
        }
    }
}
