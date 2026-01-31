package com.sim1222.opennc

import kotlinx.cinterop.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import platform.ExternalAccessory.*
import platform.Foundation.*
import platform.darwin.NSObject

class IosBluetoothService : BluetoothService {
    private val scope = CoroutineScope(Dispatchers.Main)
    private var session: EASession? = null

    private val _state = MutableStateFlow<BluetoothConnectionState>(BluetoothConnectionState.Disconnected)
    override val state = _state.asStateFlow()

    private val _sideEffectState = MutableSharedFlow<BluetoothSideEffect>()
    override val sideEffectState = _sideEffectState.asSharedFlow()

    private val _availableDevices = MutableStateFlow<List<BluetoothService.BluetoothDevice>>(emptyList())
    override val availableDevices = _availableDevices.asStateFlow()

    private val _incomingData = MutableSharedFlow<ByteArray>()
    override val incomingData = _incomingData.asSharedFlow()

    // Separate delegate to avoid mixing Kotlin and Obj-C supertypes
    private val streamDelegate = object : NSObject(), NSStreamDelegateProtocol {
        @OptIn(ExperimentalForeignApi::class)
        override fun stream(aStream: NSStream, handleEvent: NSStreamEvent) {
            this@IosBluetoothService.handleStreamEvent(aStream, handleEvent)
        }
    }

    override suspend fun getDevices() {
        val manager = EAAccessoryManager.sharedAccessoryManager()
        val accessories = manager.connectedAccessories
        
        val deviceList = accessories.mapNotNull { it as? EAAccessory }.map { acc ->
            BluetoothService.BluetoothDevice(
                name = acc.name,
                identifier = acc.protocolStrings.firstOrNull() as? String ?: ""
            )
        }
        
        if (deviceList.isEmpty()) {
            _availableDevices.value = listOf(
                BluetoothService.BluetoothDevice(name = "NC From EA (Demo)", identifier = "jp.co.denso.NaviCon"),
                BluetoothService.BluetoothDevice(name = "NC From EA JKPP (Demo)", identifier = "jp.co.denso.NaviCon.JKPP")
            )
        } else {
            _availableDevices.value = deviceList
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun connect(deviceIdentifier: String) {
        println("Connecting to $deviceIdentifier")
        _state.value = BluetoothConnectionState.Connecting
        
        val manager = EAAccessoryManager.sharedAccessoryManager()
        val accessories = manager.connectedAccessories

        val accessory = accessories.firstOrNull { acc ->
            (acc as? EAAccessory)?.protocolStrings?.contains(deviceIdentifier) == true
        } as? EAAccessory

        if (accessory != null) {
            session = EASession(accessory = accessory, forProtocol = deviceIdentifier)

            if (session != null) {
                session?.inputStream?.let {
                    it.delegate = streamDelegate
                    it.scheduleInRunLoop(NSRunLoop.mainRunLoop, NSDefaultRunLoopMode)
                    it.open()
                }
                session?.outputStream?.let {
                    it.delegate = streamDelegate
                    it.scheduleInRunLoop(NSRunLoop.mainRunLoop, NSDefaultRunLoopMode)
                    it.open()
                }
                
                val device = BluetoothService.BluetoothDevice(accessory.name, deviceIdentifier)
                _state.value = BluetoothConnectionState.Connected(device)
            } else {
                _state.value = BluetoothConnectionState.Error("Failed to create EA session")
            }
        } else {
            _state.value = BluetoothConnectionState.Error("MFi Accessory not found for protocol: $deviceIdentifier")
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun handleStreamEvent(aStream: NSStream, handleEvent: NSStreamEvent) {
        when (handleEvent) {
            NSStreamEventHasBytesAvailable -> {
                if (aStream == session?.inputStream) {
                    readAvailableBytes(aStream as NSInputStream)
                }
            }
            NSStreamEventErrorOccurred -> {
                println("Stream error occurred: ${aStream.streamError?.localizedDescription}")
                disconnect()
            }
            NSStreamEventEndEncountered -> {
                println("Stream end encountered")
                disconnect()
            }
            else -> {}
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun readAvailableBytes(inputStream: NSInputStream) {
        val bufferSize = 1024
        memScoped {
            val buffer = allocArray<UByteVar>(bufferSize)
            val bytesRead = inputStream.read(buffer, bufferSize.toULong())
            if (bytesRead > 0) {
                val data = ByteArray(bytesRead.toInt())
                for (i in 0 until bytesRead.toInt()) {
                    data[i] = buffer[i].toByte()
                }
                scope.launch {
                    _incomingData.emit(data)
                }
            }
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun send(data: ByteArray) {
        val currentState = _state.value
        if (currentState !is BluetoothConnectionState.Connected) {
            println("Send failed: Not connected (Current State: $currentState)")
            return
        }

        val outputStream = session?.outputStream
        if (outputStream == null) {
            println("Send failed: outputStream is null")
            return
        }

        // 1. ストリームが Open になるまで待機 (最大 2秒)
        var waitAttempts = 0
        while (outputStream.streamStatus < NSStreamStatusOpen && waitAttempts < 20) {
            println("Waiting for outputStream to open... current status: ${outputStream.streamStatus}")
            delay(100)
            waitAttempts++
        }

        if (outputStream.streamStatus != NSStreamStatusOpen) {
            println("Send failed: Stream did not open. Status: ${outputStream.streamStatus}")
            return
        }

        memScoped {
            val buffer = allocArray<UByteVar>(data.size)
            for (i in data.indices) {
                buffer[i] = data[i].toUByte()
            }

            var totalWritten = 0
            var retryAttempts = 0

            while (totalWritten < data.size && retryAttempts < 100) {
                // SpaceAvailable を待つが、初回はステータスが Open なら書き込みを試みる
                if (outputStream.hasSpaceAvailable || totalWritten == 0) {
                    val remaining = (data.size - totalWritten).toULong()
                    val written = outputStream.write(buffer + totalWritten, remaining)

                    if (written < 0) {
                        val error = outputStream.streamError
                        println("Write error: ${error?.localizedDescription} (Code: ${error?.code})")
                        break
                    }
                    if (written > 0) {
                        totalWritten += written.toInt()
                        println("Successfully wrote $written bytes. Total: $totalWritten/${data.size}")
                    } else {
                        // written == 0 の場合は一時的にバッファフル
                        delay(10)
                        retryAttempts++
                    }
                } else {
                    delay(10)
                    retryAttempts++
                }
            }

            if (totalWritten < data.size) {
                println("Send failed/timeout: only wrote $totalWritten of ${data.size} bytes")
            }
        }
    }

    override fun disconnect() {
        session?.inputStream?.let {
            it.close()
            it.removeFromRunLoop(NSRunLoop.mainRunLoop, NSDefaultRunLoopMode)
            it.delegate = null
        }
        session?.outputStream?.let {
            it.close()
            it.removeFromRunLoop(NSRunLoop.mainRunLoop, NSDefaultRunLoopMode)
            it.delegate = null
        }
        session = null
        _state.value = BluetoothConnectionState.Disconnected
    }
}

actual fun createBluetoothService(): BluetoothService = IosBluetoothService()
