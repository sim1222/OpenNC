package com.sim1222.opennc

import kotlinx.cinterop.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import platform.ExternalAccessory.*
import platform.Foundation.*

class IosBluetoothService : BluetoothService {
    private val scope = CoroutineScope(Dispatchers.Default)
    private var session: EASession? = null

    private val _state = MutableStateFlow<BluetoothConnectionState>(BluetoothConnectionState.Disconnected)
    override val state = _state.asStateFlow()

    private val _sideEffectState = MutableSharedFlow<BluetoothSideEffect>()
    override val sideEffectState = _sideEffectState.asSharedFlow()

    private val _availableDevices = MutableStateFlow<List<BluetoothService.BluetoothDevice>>(emptyList())
    override val availableDevices = _availableDevices.asStateFlow()

    private val _incomingData = MutableSharedFlow<ByteArray>()
    override val incomingData = _incomingData.asSharedFlow()

    override suspend fun getDevices() {
        // MFi accessories are already filtered by the system.
        // In EA framework, we can get currently connected accessories.
        val manager = EAAccessoryManager.sharedAccessoryManager()
        val accessories = manager.connectedAccessories
        
        val deviceList = accessories.mapNotNull { it as? EAAccessory }.map { acc ->
            // Use protocol strings as identifiers for iOS EA framework
            BluetoothService.BluetoothDevice(
                name = acc.name,
                identifier = acc.protocolStrings.firstOrNull() as? String ?: ""
            )
        }
        
        // If empty, add a dummy one for Navicon protocol as per previous implementation
        if (deviceList.isEmpty()) {
            _availableDevices.value = listOf(
                BluetoothService.BluetoothDevice(name = "NC From EA (Demo)", identifier = "jp.co.denso.NaviCon")
            )
        } else {
            _availableDevices.value = deviceList
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun connect(deviceIdentifier: String) {
        _state.value = BluetoothConnectionState.Connecting
        
        val manager = EAAccessoryManager.sharedAccessoryManager()
        val accessories = manager.connectedAccessories

        val accessory = accessories.firstOrNull { acc ->
            (acc as? EAAccessory)?.protocolStrings?.contains(deviceIdentifier) == true
        } as? EAAccessory

        if (accessory != null) {
            session = EASession(accessory = accessory, forProtocol = deviceIdentifier)

            if (session != null) {
                session?.inputStream?.open()
                session?.outputStream?.open()
                
                val device = BluetoothService.BluetoothDevice(accessory.name, deviceIdentifier)
                _state.value = BluetoothConnectionState.Connected(device)

                startReading()
            } else {
                _state.value = BluetoothConnectionState.Error("Failed to create EA session")
            }
        } else {
            _state.value = BluetoothConnectionState.Error("MFi Accessory not found for protocol: $deviceIdentifier")
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun startReading() {
        scope.launch {
            val bufferSize = 1024.toULong()
            memScoped {
                val buffer = allocArray<UByteVar>(bufferSize.toInt())

                while (_state.value is BluetoothConnectionState.Connected) {
                    val inputStream = session?.inputStream

                    if (inputStream != null && inputStream.hasBytesAvailable) {
                        val bytesRead = inputStream.read(buffer, bufferSize)

                        if (bytesRead > 0) {
                            val data = ByteArray(bytesRead.toInt())
                            for (i in 0 until bytesRead.toInt()) {
                                data[i] = buffer[i].toByte()
                            }
                            _incomingData.emit(data)
                        } else if (bytesRead < 0) {
                            disconnect()
                        }
                    } else {
                        NSThread.sleepForTimeInterval(0.1)
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun send(data: ByteArray) {
        if (_state.value !is BluetoothConnectionState.Connected) return

        memScoped {
            val buffer = allocArray<UByteVar>(data.size)
            for (i in data.indices) {
                buffer[i] = data[i].toUByte()
            }

            val outputStream = session?.outputStream
            if (outputStream != null && outputStream.hasSpaceAvailable) {
                outputStream.write(buffer, data.size.toULong())
            }
        }
    }

    override fun disconnect() {
        session?.inputStream?.close()
        session?.outputStream?.close()
        session = null
        _state.value = BluetoothConnectionState.Disconnected
    }
}

actual fun createBluetoothService(): BluetoothService = IosBluetoothService()
