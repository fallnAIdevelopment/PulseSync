package com.PulseSync.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class BleHeartRateManager(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val bluetoothManager: BluetoothManager? =
        appContext.getSystemService(BluetoothManager::class.java)
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _connectionState = MutableStateFlow<BleConnectionState>(BleConnectionState.Disconnected)
    val connectionState: StateFlow<BleConnectionState> = _connectionState.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<BleDeviceUi>>(emptyList())
    val discoveredDevices: StateFlow<List<BleDeviceUi>> = _discoveredDevices.asStateFlow()

    private val _heartRatePackets = MutableSharedFlow<HeartRatePacket>(extraBufferCapacity = 64)
    val heartRatePackets: SharedFlow<HeartRatePacket> = _heartRatePackets.asSharedFlow()

    private val deviceMap = linkedMapOf<String, BleDeviceUi>()
    private var activeGatt: BluetoothGatt? = null
    private var activeScanner: BluetoothLeScanner? = null
    private var scanTimeoutJob: Job? = null
    private var connectedDeviceName: String = ""
    private var connectedDeviceAddress: String = ""

    fun isBleHardwareAvailable(): Boolean {
        return appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) &&
            bluetoothAdapter != null
    }

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    fun hasScanAndConnectPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.checkSelfPermission(android.Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED &&
                appContext.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            appContext.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        if (!isBleHardwareAvailable()) {
            _connectionState.value = BleConnectionState.Error("This device does not support Bluetooth Low Energy")
            return
        }
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _connectionState.value = BleConnectionState.Error("Enable Bluetooth in system settings to scan for sensors")
            return
        }
        if (!hasScanAndConnectPermissions()) {
            _connectionState.value = BleConnectionState.Error("Nearby Bluetooth device permissions are required")
            return
        }

        stopScanInternal()
        deviceMap.clear()
        _discoveredDevices.value = emptyList()

        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            _connectionState.value = BleConnectionState.Error("BLE scanner unavailable")
            return
        }
        activeScanner = scanner
        _connectionState.value = BleConnectionState.Scanning

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        try {
            scanner.startScan(null, settings, scanCallback)
            scanTimeoutJob = scope.launch {
                delay(15_000L)
                stopScan()
            }
        } catch (se: SecurityException) {
            _connectionState.value = BleConnectionState.Error("Bluetooth scan permission denied")
        } catch (t: Throwable) {
            _connectionState.value = BleConnectionState.Error("Failed to start BLE scan: ${t.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        stopScanInternal()
        if (_connectionState.value is BleConnectionState.Scanning) {
            _connectionState.value = if (activeGatt != null && connectedDeviceAddress.isNotBlank()) {
                BleConnectionState.Connected(connectedDeviceName, connectedDeviceAddress)
            } else {
                BleConnectionState.Disconnected
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopScanInternal() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        try {
            activeScanner?.stopScan(scanCallback)
        } catch (_: Throwable) {
        }
        activeScanner = null
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String, displayName: String) {
        val adapter = bluetoothAdapter ?: run {
            _connectionState.value = BleConnectionState.Error("Bluetooth adapter unavailable")
            return
        }
        if (!hasScanAndConnectPermissions()) {
            _connectionState.value = BleConnectionState.Error("Bluetooth connect permission required")
            return
        }
        stopScanInternal()
        disconnectInternal()

        try {
            val device: BluetoothDevice = adapter.getRemoteDevice(address)
            connectedDeviceName = displayName.ifBlank { device.name ?: address }
            connectedDeviceAddress = address
            _connectionState.value = BleConnectionState.Connecting(connectedDeviceName, address)
            activeGatt = device.connectGatt(
                appContext,
                false,
                gattCallback,
                BluetoothDevice.TRANSPORT_LE
            )
        } catch (se: SecurityException) {
            _connectionState.value = BleConnectionState.Error("Bluetooth connect permission denied")
        } catch (t: Throwable) {
            _connectionState.value = BleConnectionState.Error("Connection failed: ${t.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        stopScanInternal()
        disconnectInternal()
        _connectionState.value = BleConnectionState.Disconnected
    }

    @SuppressLint("MissingPermission")
    private fun disconnectInternal() {
        try {
            activeGatt?.disconnect()
            activeGatt?.close()
        } catch (_: Throwable) {
        }
        activeGatt = null
        connectedDeviceName = ""
        connectedDeviceAddress = ""
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val serviceUuids = result.scanRecord?.serviceUuids.orEmpty()
            val hasHrUuid = serviceUuids.any { it == ParcelUuid(HEART_RATE_SERVICE_UUID) }
            val name = result.scanRecord?.deviceName ?: device.name ?: ""

            if (name.isBlank() && !hasHrUuid) return

            val entry = BleDeviceUi(
                name = name.ifBlank { "Heart Rate Sensor" },
                address = address,
                rssi = result.rssi,
                advertisesHeartRate = hasHrUuid
            )
            deviceMap[address] = entry
            _discoveredDevices.value = deviceMap.values
                .sortedWith(compareByDescending<BleDeviceUi> { it.advertisesHeartRate }.thenByDescending { it.rssi })
        }

        override fun onScanFailed(errorCode: Int) {
            _connectionState.value = BleConnectionState.Error("BLE scan failed (code $errorCode)")
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS && newState != BluetoothProfile.STATE_CONNECTED) {
                Log.w(TAG, "GATT connection error status=$status")
                try {
                    gatt.close()
                } catch (_: Throwable) {
                }
                if (activeGatt == gatt) activeGatt = null
                _connectionState.value = BleConnectionState.Error("BLE sensor disconnected (status $status)")
                return
            }

            if (newState == BluetoothProfile.STATE_CONNECTED) {
                Log.d(TAG, "Connected to GATT server; discovering services")
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                try {
                    gatt.close()
                } catch (_: Throwable) {
                }
                if (activeGatt == gatt) activeGatt = null
                _connectionState.value = BleConnectionState.Disconnected
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _connectionState.value = BleConnectionState.Error("Service discovery failed ($status)")
                return
            }

            val hrService = gatt.getService(HEART_RATE_SERVICE_UUID)
            val hrChar = hrService?.getCharacteristic(HEART_RATE_MEASUREMENT_UUID)
            if (hrChar == null) {
                _connectionState.value = BleConnectionState.Error(
                    "Connected device does not expose Heart Rate Service (0x180D)"
                )
                disconnectInternal()
                return
            }

            val notifySet = gatt.setCharacteristicNotification(hrChar, true)
            val cccd = hrChar.getDescriptor(CCCD_UUID)
            if (notifySet && cccd != null) {
                writeDescriptorCompat(gatt, cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                _connectionState.value = BleConnectionState.Connected(
                    deviceName = connectedDeviceName,
                    address = connectedDeviceAddress
                )
            } else {
                _connectionState.value = BleConnectionState.Error("Unable to enable heart rate notifications")
            }
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (descriptor.uuid == CCCD_UUID && status == BluetoothGatt.GATT_SUCCESS) {
                val batteryChar = gatt.getService(BATTERY_SERVICE_UUID)
                    ?.getCharacteristic(BATTERY_LEVEL_UUID)
                if (batteryChar != null) {
                    gatt.readCharacteristic(batteryChar)
                }
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            handleCharacteristicRead(characteristic.uuid, value, status)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            @Suppress("DEPRECATION")
            val bytes = characteristic.value ?: return
            handleCharacteristicRead(characteristic.uuid, bytes, status)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleCharacteristicChanged(characteristic.uuid, value)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val bytes = characteristic.value ?: return
            handleCharacteristicChanged(characteristic.uuid, bytes)
        }
    }

    private fun handleCharacteristicRead(uuid: UUID, value: ByteArray, status: Int) {
        if (status == BluetoothGatt.GATT_SUCCESS && uuid == BATTERY_LEVEL_UUID && value.isNotEmpty()) {
            val batteryPct = value[0].toInt() and 0xFF
            val current = _connectionState.value
            if (current is BleConnectionState.Connected) {
                _connectionState.value = current.copy(batteryPercent = batteryPct)
            }
        }
    }

    private fun handleCharacteristicChanged(uuid: UUID, value: ByteArray) {
        if (uuid == HEART_RATE_MEASUREMENT_UUID) {
            val packet = HeartRateMeasurementParser.parse(value, System.currentTimeMillis())
            if (packet != null) {
                _heartRatePackets.tryEmit(packet)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeDescriptorCompat(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        value: ByteArray
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(descriptor, value)
        } else {
            @Suppress("DEPRECATION")
            descriptor.value = value
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(descriptor)
        }
    }

    companion object {
        private const val TAG = "BleHeartRateManager"
        val HEART_RATE_SERVICE_UUID: UUID = UUID.fromString("0000180D-0000-1000-8000-00805f9b34fb")
        val HEART_RATE_MEASUREMENT_UUID: UUID = UUID.fromString("00002A37-0000-1000-8000-00805f9b34fb")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        val BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180F-0000-1000-8000-00805f9b34fb")
        val BATTERY_LEVEL_UUID: UUID = UUID.fromString("00002A19-0000-1000-8000-00805f9b34fb")
    }
}
