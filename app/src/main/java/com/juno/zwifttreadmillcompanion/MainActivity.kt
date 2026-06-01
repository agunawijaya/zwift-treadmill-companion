package com.juno.zwifttreadmillcompanion

import android.Manifest
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.pm.PackageManager
import android.os.*
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.*
import kotlin.math.roundToInt

object BleEventBus {
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 10)
}

class MainActivity : ComponentActivity() {

    private val TAG = "MainActivity"
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var bluetoothLeAdvertiser: BluetoothLeAdvertiser? = null
    private var bluetoothGattServer: BluetoothGattServer? = null
    private var measurementCharacteristic: BluetoothGattCharacteristic? = null

    private val RSC_SERVICE_UUID: UUID = UUID.fromString("00001814-0000-1000-8000-00805f9b34fb")
    private val RSC_MEASUREMENT_CHAR_UUID: UUID = UUID.fromString("00002A53-0000-1000-8000-00805f9b34fb")
    private val RSC_FEATURE_CHAR_UUID: UUID = UUID.fromString("00002A54-0000-1000-8000-00805f9b34fb")
    private val SENSOR_LOCATION_CHAR_UUID: UUID = UUID.fromString("00002A5D-0000-1000-8000-00805f9b34fb")
    private val CLIENT_CHARACTERISTIC_CONFIG_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    private val REQUEST_BLUETOOTH_PERMISSIONS = 1001
    private val connectedDevices = mutableListOf<BluetoothDevice>()
    private val subscribedDevices = mutableSetOf<BluetoothDevice>()
    private var measurementJob: Job? = null
    private lateinit var tts: TextToSpeech

    private var totalDistanceDecimeter = 0 // Total Distance dalam decimeter (dm)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts.language = Locale.US
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val permissions = arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE
            )
            val missingPermissions = permissions.filter {
                ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
            }
            if (missingPermissions.isNotEmpty()) {
                ActivityCompat.requestPermissions(this, missingPermissions.toTypedArray(), REQUEST_BLUETOOTH_PERMISSIONS)
            }
        }

        val bluetoothManager = getSystemService(BluetoothManager::class.java)
        bluetoothAdapter = bluetoothManager.adapter
        bluetoothLeAdvertiser = bluetoothAdapter?.bluetoothLeAdvertiser

        setContent {
            AppContent(
                startGattServer = { startGattServer() },
                startAdvertising = { startAdvertising() },
                stopGattServer = { stopGattServer() },
                stopAdvertising = { stopAdvertising() },
                stopContinuousMeasurement = { stopContinuousMeasurement() },
                updateSpeedAndCadence = { speed, cadence, stride -> updateSpeedAndCadence(speed, cadence, stride) },
                startContinuousMeasurement = { speed, cadence, stride -> startContinuousMeasurement(speed, cadence, stride) },
                hasRequiredBluetoothPermissions = { hasRequiredBluetoothPermissions() }
            )
        }
    }

    private fun hasRequiredBluetoothPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    private fun startAdvertising() {
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .build()
        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .addServiceUuid(ParcelUuid(RSC_SERVICE_UUID))
            .build()
        try {
            bluetoothLeAdvertiser?.startAdvertising(settings, data, advertiseCallback)
        } catch (e: SecurityException) {
            Log.e(TAG, "Missing permission: ${e.message}")
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            super.onStartSuccess(settingsInEffect)
            Log.i(TAG, "BLE Advertising started successfully.")
            BleEventBus.messages.tryEmit("BLE Advertising started")
        }

        override fun onStartFailure(errorCode: Int) {
            super.onStartFailure(errorCode)
            Log.e(TAG, "BLE Advertising failed: $errorCode")
            BleEventBus.messages.tryEmit("BLE Advertising failed: $errorCode")
        }
    }

    private fun startGattServer() {
        val bluetoothManager = getSystemService(BluetoothManager::class.java)
        try {
            bluetoothGattServer = bluetoothManager.openGattServer(this, gattServerCallback)
            val rscService = BluetoothGattService(RSC_SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)

            measurementCharacteristic = BluetoothGattCharacteristic(
                RSC_MEASUREMENT_CHAR_UUID,
                BluetoothGattCharacteristic.PROPERTY_NOTIFY,
                BluetoothGattCharacteristic.PERMISSION_READ
            )
            val cccd = BluetoothGattDescriptor(
                CLIENT_CHARACTERISTIC_CONFIG_UUID,
                BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
            )
            measurementCharacteristic?.addDescriptor(cccd)

            val featureCharacteristic = BluetoothGattCharacteristic(
                RSC_FEATURE_CHAR_UUID,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ
            )
            featureCharacteristic.value = createRscFeatureValue()

            val sensorLocationCharacteristic = BluetoothGattCharacteristic(
                SENSOR_LOCATION_CHAR_UUID,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ
            )
            sensorLocationCharacteristic.value = byteArrayOf(0x01)

            rscService.addCharacteristic(measurementCharacteristic)
            rscService.addCharacteristic(featureCharacteristic)
            rscService.addCharacteristic(sensorLocationCharacteristic)

            bluetoothGattServer?.addService(rscService)
            BleEventBus.messages.tryEmit("GATT Server started")
        } catch (e: SecurityException) {
            Log.e(TAG, "Missing permission: ${e.message}")
        }
    }

    private fun createRscFeatureValue(): ByteArray {
        val featureFlags = (1 shl 0) or (1 shl 1) or (1 shl 2)
        val featureBytes = ByteArray(2)
        featureBytes[0] = (featureFlags and 0xFF).toByte()
        featureBytes[1] = ((featureFlags shr 8) and 0xFF).toByte()
        return featureBytes
    }

    private fun stopGattServer() {
        try {
            bluetoothGattServer?.close()
            bluetoothGattServer = null
        } catch (e: SecurityException) {
            Log.e(TAG, "Missing permission: ${e.message}")
        }
        measurementCharacteristic = null
        connectedDevices.clear()
        subscribedDevices.clear()
    }

    private fun stopAdvertising() {
        try {
            bluetoothLeAdvertiser?.stopAdvertising(advertiseCallback)
        } catch (e: SecurityException) {
            Log.e(TAG, "Missing permission: ${e.message}")
        }
    }

    private fun startContinuousMeasurement(speed: Float, cadence: Int, strideLength: Int) {
        stopContinuousMeasurement()
        measurementJob = lifecycleScope.launchWhenResumed {
            while (true) {
                updateSpeedAndCadence(speed, cadence, strideLength)
                delay(250)
            }
        }
    }

    private fun stopContinuousMeasurement() {
        measurementJob?.cancel()
        measurementJob = null
    }

    private fun updateSpeedAndCadence(speed: Float, cadence: Int, strideLength: Int) {
        if (subscribedDevices.isEmpty()) return

        val speedMps = speed / 3.6f
        val instantaneousSpeed = (speedMps * 256f).roundToInt()

        val distanceMetersPerInterval = speedMps * 0.25f
        totalDistanceDecimeter += (distanceMetersPerInterval * 10).roundToInt()

        val flags = 0x07.toByte()

        val buffer = ByteBuffer.allocate(11).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put(flags)
        buffer.putShort(instantaneousSpeed.toShort())
        buffer.put(cadence.toByte())
        buffer.putShort(strideLength.toShort())
        buffer.putInt(totalDistanceDecimeter)

        measurementCharacteristic?.value = buffer.array()
        subscribedDevices.forEach { device ->
            try {
                bluetoothGattServer?.notifyCharacteristicChanged(device, measurementCharacteristic, false)
            } catch (e: SecurityException) {
                Log.e(TAG, "Missing permission: ${e.message}")
            }
        }
    }

    private val gattServerCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            super.onConnectionStateChange(device, status, newState)
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    if (!connectedDevices.contains(device)) {
                        connectedDevices.add(device)
                        BleEventBus.messages.tryEmit("Device connected: ${device.address}")
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    connectedDevices.remove(device)
                    subscribedDevices.remove(device)
                    BleEventBus.messages.tryEmit("Device disconnected: ${device.address}")
                }
            }
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice, requestId: Int,
            descriptor: BluetoothGattDescriptor, preparedWrite: Boolean, responseNeeded: Boolean,
            offset: Int, value: ByteArray
        ) {
            if (descriptor.uuid == CLIENT_CHARACTERISTIC_CONFIG_UUID) {
                if (Arrays.equals(value, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)) {
                    subscribedDevices.add(device)
                } else if (Arrays.equals(value, BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE)) {
                    subscribedDevices.remove(device)
                }
                bluetoothGattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopContinuousMeasurement()
        stopAdvertising()
        stopGattServer()
        tts.shutdown()
    }
}