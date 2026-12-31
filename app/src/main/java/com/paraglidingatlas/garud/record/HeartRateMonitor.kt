package com.paraglidingatlas.garud.record

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID
import com.paraglidingatlas.garud.l10n.tr

sealed interface StrapState {
    data object Off : StrapState
    data object Searching : StrapState
    data class Connected(val name: String) : StrapState
    data class Problem(val message: String) : StrapState
}

/**
 * Finds the nearest standard Bluetooth heart rate strap, connects, and streams
 * beats per minute and beat-to-beat intervals into [FlightRecorder].
 * Reconnects by itself if the link drops.
 */
@SuppressLint("MissingPermission") // The UI asks for Bluetooth permission before calling start().
object HeartRateMonitor {

    private val HR_SERVICE = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
    private val HR_MEASUREMENT = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
    private val CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    private val _state = MutableStateFlow<StrapState>(StrapState.Off)
    val state: StateFlow<StrapState> = _state

    private val main = Handler(Looper.getMainLooper())
    private var appContext: Context? = null
    private var gatt: BluetoothGatt? = null
    private var wanted = false
    private var scanning = false

    fun start(context: Context) {
        appContext = context.applicationContext
        wanted = true
        scan()
    }

    fun stop() {
        wanted = false
        stopScan()
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (_: Exception) {
        }
        gatt = null
        FlightRecorder.onStrapLost(); XctPulse.onLost()
        _state.value = StrapState.Off
    }

    private fun adapter() =
        (appContext?.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private fun scan() {
        if (!wanted || scanning) return
        val a = adapter()
        if (a == null || !a.isEnabled) {
            _state.value = StrapState.Problem(tr("Bluetooth is off"))
            return
        }
        val scanner = a.bluetoothLeScanner
        if (scanner == null) {
            _state.value = StrapState.Problem(tr("Bluetooth is off"))
            return
        }
        try {
            val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(HR_SERVICE)).build()
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
            scanner.startScan(listOf(filter), settings, scanCallback)
            scanning = true
            _state.value = StrapState.Searching
        } catch (e: SecurityException) {
            _state.value = StrapState.Problem(tr("Bluetooth permission needed"))
        }
    }

    private fun stopScan() {
        if (!scanning) return
        scanning = false
        try {
            adapter()?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Exception) {
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (!wanted || gatt != null) return
            stopScan()
            connect(result.device)
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            _state.value = StrapState.Problem(tr("Scan failed ({0})", errorCode))
            retryLater()
        }
    }

    private fun connect(device: BluetoothDevice) {
        val ctx = appContext ?: return
        gatt = device.connectGatt(ctx, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    private fun retryLater() {
        main.postDelayed({ if (wanted && gatt == null) scan() }, 3_000)
    }

    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                try {
                    g.close()
                } catch (_: Exception) {
                }
                if (gatt === g) gatt = null
                FlightRecorder.onStrapLost(); XctPulse.onLost()
                if (wanted) {
                    _state.value = StrapState.Searching
                    retryLater()
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val ch = g.getService(HR_SERVICE)?.getCharacteristic(HR_MEASUREMENT)
            if (ch == null) {
                g.disconnect()
                return
            }
            g.setCharacteristicNotification(ch, true)
            val d = ch.getDescriptor(CCCD) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            } else {
                @Suppress("DEPRECATION")
                d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                g.writeDescriptor(d)
            }
            _state.value = StrapState.Connected(g.device?.name ?: tr("Heart rate strap"))
        }

        // Android 13 and later.
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            ch: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (ch.uuid == HR_MEASUREMENT) handle(value)
        }

        // Android 12 and earlier.
        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && ch.uuid == HR_MEASUREMENT) {
                @Suppress("DEPRECATION")
                ch.value?.let { handle(it) }
            }
        }
    }

    private fun handle(value: ByteArray) {
        val r = HeartRateParser.parse(value) ?: return
        if (r.bpm in 30..240) {
            FlightRecorder.onHeartRate(r.bpm, r.rrMs)
            XctPulse.onPulse(r.bpm, r.rrMs) // Step 1: the pulse shown in XCTrack and kept for its flight
        }
    }
}
