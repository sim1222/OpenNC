package com.sim1222.opennc

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.ParcelUuid
import androidx.annotation.RequiresPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

object AndroidBluetoothInitializer {
    internal var appContext: Context? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
    }
}
class AndroidBluetoothService : BluetoothService {
    private val sppUuid = UUID.fromString("DAE3E193-1DE6-45CC-96F4-0BA1070B55F8")

    private val scope = CoroutineScope(Dispatchers.IO)
    private var socket: BluetoothSocket? = null

    // Share UI + state via flows:
    // - expose read-only StateFlow/SharedFlow to UI
    // - keep Mutable* private and update from inside the service
    private val _state = MutableStateFlow<BluetoothConnectionState>(BluetoothConnectionState.Disconnected)
    override val state: StateFlow<BluetoothConnectionState> = _state.asStateFlow()

    private val _availableDevices =
        MutableStateFlow<List<BluetoothService.BluetoothDevice>>(emptyList())
    override val availableDevices: StateFlow<List<BluetoothService.BluetoothDevice>> =
        _availableDevices.asStateFlow()

    private val _sideEffectState = MutableSharedFlow<BluetoothSideEffect>(extraBufferCapacity = 1)
    override val sideEffectState: SharedFlow<BluetoothSideEffect> = _sideEffectState.asSharedFlow()

    private val _incomingData = MutableSharedFlow<ByteArray>(extraBufferCapacity = 16)
    override val incomingData: SharedFlow<ByteArray> = _incomingData.asSharedFlow()

    private val context: Context
        get() = AndroidBluetoothInitializer.appContext
            ?: throw IllegalStateException(
                "AndroidBluetoothInitializer.initialize(context) must be called before using BluetoothService"
            )

    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        manager.adapter
    }

    @RequiresPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
    override suspend fun getDevices() {
        try {
            _sideEffectState.emit(
                BluetoothSideEffect.RequestPermissions(
                    listOf(android.Manifest.permission.BLUETOOTH_CONNECT)
                )
            )

            val adapter = bluetoothAdapter
                ?: throw IllegalStateException("Bluetooth not supported on this device")

            if (!adapter.isEnabled) {
                _sideEffectState.emit(BluetoothSideEffect.RequestEnableBluetooth)
                _state.value = BluetoothConnectionState.Disconnected
                _availableDevices.value = emptyList()
                return
            }

            val devices = adapter.bondedDevices
                .filter { device ->
                    device.uuids?.contains(ParcelUuid(sppUuid)) == true
                }
                .map { device ->
                    BluetoothService.BluetoothDevice(
                        name = device.name,
                        identifier = device.address
                    )
                }

            _availableDevices.value = devices
        } catch (e: SecurityException) {
            _state.value = BluetoothConnectionState.Error(
                message = "Bluetooth permission denied",
                cause = e
            )
            _sideEffectState.emit(BluetoothSideEffect.ShowMessage("Bluetooth permission denied"))
        } catch (e: Exception) {
            _state.value = BluetoothConnectionState.Error(
                message = e.message ?: "Failed to get devices",
                cause = e
            )
            _sideEffectState.emit(BluetoothSideEffect.ShowMessage("Failed to get devices"))
        }
    }

    @RequiresPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
    override suspend fun connect(deviceIdentifier: String) {
        withContext(Dispatchers.IO) {
            try {
                val adapter = bluetoothAdapter
                    ?: throw IllegalStateException("Bluetooth not supported on this device")

                if (!adapter.isEnabled) {
                    _sideEffectState.emit(BluetoothSideEffect.RequestEnableBluetooth)
                    disconnect()
                    return@withContext
                }

                val device = adapter.getRemoteDevice(deviceIdentifier)
                val target = BluetoothService.BluetoothDevice(
                    name = device.name,
                    identifier = device.address
                )

                _state.value = BluetoothConnectionState.Connecting

                socket = device.createRfcommSocketToServiceRecord(sppUuid)
                socket?.connect()

                _state.value = BluetoothConnectionState.Connected(target)

                startReading()
            } catch (e: SecurityException) {
                _state.value = BluetoothConnectionState.Error(
                    message = "Bluetooth permission denied",
                    cause = e
                )
                _sideEffectState.emit(BluetoothSideEffect.ShowMessage("Bluetooth permission denied"))
                disconnect()
            } catch (e: IOException) {
                _state.value = BluetoothConnectionState.Error(
                    message = "Connection failed",
                    cause = e
                )
                _sideEffectState.emit(BluetoothSideEffect.ShowMessage("Connection failed"))
                disconnect()
            } catch (e: Exception) {
                _state.value = BluetoothConnectionState.Error(
                    message = e.message ?: "Connection error",
                    cause = e
                )
                _sideEffectState.emit(BluetoothSideEffect.ShowMessage("Connection error"))
                disconnect()
            }
        }
    }

    private fun startReading() {
        scope.launch {
            val buffer = ByteArray(1024)
            val inputStream = socket?.inputStream ?: return@launch

            while (state.value is BluetoothConnectionState.Connected) {
                try {
                    val bytes = inputStream.read(buffer)
                    if (bytes > 0) {
                        val received = buffer.copyOf(bytes)
                        _incomingData.emit(received)
                    }
                } catch (e: IOException) {
                    disconnect()
                    break
                }
            }
        }
    }

    override suspend fun send(data: ByteArray) {
        require(state.value is BluetoothConnectionState.Connected) { "Not connected" }

        withContext(Dispatchers.IO) {
            try {
                socket?.outputStream?.write(data)
            } catch (e: IOException) {
                _sideEffectState.emit(BluetoothSideEffect.ShowMessage("Send failed"))
                disconnect()
            }
        }
    }

    override fun disconnect() {
        try {
            socket?.close()
        } catch (e: IOException) {
            // ignore; we're disconnecting anyway
        } finally {
            socket = null
            _state.value = BluetoothConnectionState.Disconnected
        }
    }
}

actual fun createBluetoothService(): BluetoothService = AndroidBluetoothService()
