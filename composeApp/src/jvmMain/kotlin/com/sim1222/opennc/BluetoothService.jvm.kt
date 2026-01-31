package com.sim1222.opennc

import com.fazecast.jSerialComm.SerialPort
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class DesktopBluetoothService : BluetoothService {
    private val scope = CoroutineScope(Dispatchers.IO)
    private var port: SerialPort? = null

    private val _state = MutableStateFlow<BluetoothConnectionState>(BluetoothConnectionState.Disconnected)
    override val state = _state.asStateFlow()

    private val _sideEffectState = MutableSharedFlow<BluetoothSideEffect>()
    override val sideEffectState = _sideEffectState.asSharedFlow()

    private val _availableDevices = MutableStateFlow<List<BluetoothService.BluetoothDevice>>(emptyList())
    override val availableDevices = _availableDevices.asStateFlow()

    private val _incomingData = MutableSharedFlow<ByteArray>()
    override val incomingData = _incomingData.asSharedFlow()

    override suspend fun getDevices() {
        val deviceList = SerialPort.getCommPorts().map { p ->
            BluetoothService.BluetoothDevice(
                name = p.descriptivePortName,
                identifier = p.systemPortName
            )
        }
        _availableDevices.value = deviceList
    }

    override suspend fun connect(deviceIdentifier: String) {
        _state.value = BluetoothConnectionState.Connecting
        
        // deviceIdentifier は "COM3" や "/dev/rfcomm0" など
        val foundPort = SerialPort.getCommPorts().find {
            it.systemPortName == deviceIdentifier
        }

        if (foundPort == null) {
            _state.value = BluetoothConnectionState.Error("Device not found: $deviceIdentifier")
            return
        }

        port = foundPort
        // Standard SPP often uses 9600 or 115200; jSerialComm handles much of this.
        port?.baudRate = 115200

        if (port?.openPort() == true) {
            val device = BluetoothService.BluetoothDevice(foundPort.descriptivePortName, deviceIdentifier)
            _state.value = BluetoothConnectionState.Connected(device)
            startReading()
        } else {
            _state.value = BluetoothConnectionState.Error("Failed to open port: $deviceIdentifier")
        }
    }

    private fun startReading() {
        scope.launch {
            val buffer = ByteArray(1024)
            val inputStream = port?.inputStream ?: return@launch

            while (state.value is BluetoothConnectionState.Connected) {
                try {
                    if (inputStream.available() > 0) {
                        val bytes = inputStream.read(buffer)
                        if (bytes > 0) {
                            _incomingData.emit(buffer.copyOf(bytes))
                        }
                    } else {
                        Thread.sleep(10)
                    }
                } catch (e: Exception) {
                    disconnect()
                    break
                }
            }
        }
    }

    override suspend fun send(data: ByteArray) {
        if (state.value !is BluetoothConnectionState.Connected) return
        
        try {
            val outputStream = port?.outputStream
            outputStream?.write(data)
            outputStream?.flush()
        } catch (e: Exception) {
            _state.value = BluetoothConnectionState.Error("Send failed", e)
        }
    }

    override fun disconnect() {
        port?.closePort()
        port = null
        _state.value = BluetoothConnectionState.Disconnected
    }
}

actual fun createBluetoothService(): BluetoothService = DesktopBluetoothService()
