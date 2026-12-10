package com.example.printer

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

data class BluetoothDeviceInfo(
    val name: String,
    val address: String,
    val isBonded: Boolean
)

sealed class PrintResult {
    data class Success(val message: String) : PrintResult()
    data class Error(val message: String) : PrintResult()
}

class BluetoothPrinterManager(private val context: Context) {

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val _discoveredDevices = MutableStateFlow<List<BluetoothDeviceInfo>>(emptyList())
    val discoveredDevices: StateFlow<List<BluetoothDeviceInfo>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var discoveryReceiver: BroadcastReceiver? = null

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    fun hasRequiredPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPermission(Manifest.permission.BLUETOOTH_CONNECT) &&
                hasPermission(Manifest.permission.BLUETOOTH_SCAN)
        } else {
            hasPermission(Manifest.permission.BLUETOOTH)
        }
    }

    fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPermission(Manifest.permission.BLUETOOTH_SCAN)
        } else {
            hasPermission(Manifest.permission.BLUETOOTH) &&
                hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun isBluetoothSupported(): Boolean = bluetoothAdapter != null

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun getPairedPrinters(): List<BluetoothDeviceInfo> {
        if (bluetoothAdapter == null || !hasRequiredPermissions()) return emptyList()
        return try {
            bluetoothAdapter.bondedDevices
                ?.map { device ->
                    BluetoothDeviceInfo(
                        name = device.name?.takeIf { it.isNotBlank() } ?: "Perangkat Bluetooth",
                        address = device.address,
                        isBonded = true
                    )
                }
                ?.sortedBy { it.name.lowercase() }
                ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery(): String? {
        if (bluetoothAdapter == null) {
            return "Perangkat ini tidak mendukung Bluetooth."
        }
        if (!isBluetoothEnabled()) {
            return "Bluetooth masih mati. Nyalakan Bluetooth terlebih dahulu."
        }
        if (!hasScanPermission()) {
            return "Izin pencarian Bluetooth belum diberikan."
        }

        stopDiscovery()
        _discoveredDevices.value = emptyList()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device: BluetoothDevice? =
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                intent.getParcelableExtra(
                                    BluetoothDevice.EXTRA_DEVICE,
                                    BluetoothDevice::class.java
                                )
                            } else {
                                @Suppress("DEPRECATION")
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                            }
                        device?.let { d ->
                            try {
                                val info = BluetoothDeviceInfo(
                                    name = d.name?.takeIf { it.isNotBlank() } ?: "Perangkat Tanpa Nama",
                                    address = d.address,
                                    isBonded = d.bondState == BluetoothDevice.BOND_BONDED
                                )
                                val current = _discoveredDevices.value.toMutableList()
                                if (current.none { it.address == info.address }) {
                                    current.add(info)
                                    _discoveredDevices.value = current
                                }
                            } catch (_: SecurityException) {
                                // Ignore device name read if permission revoked mid-scan
                            }
                        }
                    }

                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        _isScanning.value = false
                    }
                }
            }
        }

        discoveryReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )

        return try {
            _isScanning.value = true
            bluetoothAdapter.startDiscovery()
            null
        } catch (_: SecurityException) {
            _isScanning.value = false
            "Izin Bluetooth ditolak saat memindai printer."
        }
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        try {
            if (hasScanPermission() && bluetoothAdapter?.isDiscovering == true) {
                bluetoothAdapter.cancelDiscovery()
            }
        } catch (_: SecurityException) {
            // Safe ignore
        }
        discoveryReceiver?.let {
            try {
                context.unregisterReceiver(it)
            } catch (_: IllegalArgumentException) {
                // Already unregistered
            }
        }
        discoveryReceiver = null
        _isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    suspend fun printBytes(printerAddress: String, data: ByteArray): PrintResult =
        withContext(Dispatchers.IO) {
            if (bluetoothAdapter == null) {
                return@withContext PrintResult.Error("Perangkat ini tidak memiliki fitur Bluetooth.")
            }
            if (!isBluetoothEnabled()) {
                return@withContext PrintResult.Error("Bluetooth mati. Aktifkan Bluetooth terlebih dahulu.")
            }
            if (!hasRequiredPermissions()) {
                return@withContext PrintResult.Error("Izin Bluetooth belum diizinkan. Berikan izin Bluetooth terlebih dahulu.")
            }
            if (printerAddress.isBlank()) {
                return@withContext PrintResult.Error("Belum ada printer yang dipilih. Pilih printer di menu Toko & Printer.")
            }

            val device = try {
                bluetoothAdapter.getRemoteDevice(printerAddress)
            } catch (_: IllegalArgumentException) {
                return@withContext PrintResult.Error("Alamat printer Bluetooth tidak valid. Pilih ulang printer Anda.")
            }

            try {
                if (bluetoothAdapter.isDiscovering) {
                    bluetoothAdapter.cancelDiscovery()
                }
            } catch (_: SecurityException) {
                return@withContext PrintResult.Error("Izin Bluetooth diperlukan untuk menghubungkan printer.")
            }

            var socket: BluetoothSocket? = null
            return@withContext try {
                socket = openSocketWithFallback(device)
                val outputStream = socket.outputStream
                // Write in small chunks to avoid buffer overflow on budget thermal printers
                val chunkSize = 512
                var offset = 0
                while (offset < data.size) {
                    val count = (data.size - offset).coerceAtMost(chunkSize)
                    outputStream.write(data, offset, count)
                    outputStream.flush()
                    offset += count
                    Thread.sleep(25)
                }
                Thread.sleep(150)
                PrintResult.Success("Struk berhasil dikirim ke printer.")
            } catch (se: SecurityException) {
                PrintResult.Error("Izin Bluetooth ditolak. Aktifkan izin Perangkat Sekitar di Pengaturan HP.")
            } catch (ioe: IOException) {
                PrintResult.Error(
                    "Printer gagal terhubung (${ioe.localizedMessage ?: "koneksi terputus"}). " +
                        "Pastikan printer thermal menyala, kertas terpasang, dan jaraknya dekat."
                )
            } finally {
                try {
                    socket?.close()
                } catch (_: IOException) {
                    // Ignore close failure
                }
            }
        }

    @SuppressLint("MissingPermission")
    private fun openSocketWithFallback(device: BluetoothDevice): BluetoothSocket {
        return try {
            val primary = device.createRfcommSocketToServiceRecord(SPP_UUID)
            primary.connect()
            primary
        } catch (primaryError: IOException) {
            try {
                val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                val fallback = method.invoke(device, 1) as BluetoothSocket
                fallback.connect()
                fallback
            } catch (_: Exception) {
                throw primaryError
            }
        }
    }

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FD")
    }
}
