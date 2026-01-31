package com.sim1222.opennc

import com.fazecast.jSerialComm.SerialPort
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class DesktopBluetoothService : BluetoothService {
    private val scope = CoroutineScope(Dispatchers.IO)
    private var port: SerialPort? = null

    private val sppUuid = UUID.fromString("DAE3E193-1DE6-45CC-96F4-0BA1070B55F8")

    override val isConnected = MutableStateFlow(false)
    override val incomingData = MutableSharedFlow<ByteArray>()
    
    override suspend fun getDevices(): List<String> {
        return SerialPort.getCommPorts().map { port ->
            "${port.systemPortName} (${port.descriptivePortName})"
        }
    }

    override suspend fun connect(deviceIdentifier: String) {
        // deviceIdentifier は "COM3" や "/dev/rfcomm0"、またはデバイス名の一部
        // ここでは単純化のため、識別子に一致するポートを探します
        val foundPort = SerialPort.getCommPorts().find {
            it.systemPortName == deviceIdentifier || it.descriptivePortName.contains(deviceIdentifier)
        }

        if (foundPort == null) {
            println("Device not found")
            return
        }

        port = foundPort
        // ボーレート等はデバイスの仕様に合わせて設定してください
        port?.baudRate = 9600

        if (port?.openPort() == true) {
            isConnected.value = true
            startReading()
        } else {
            println("Failed to open port")
        }
    }

    private fun startReading() {
        scope.launch {
            val buffer = ByteArray(1024)
            val inputStream = port?.inputStream ?: return@launch

            while (isConnected.value) {
                try {
                    if (inputStream.available() > 0) {
                        val bytes = inputStream.read(buffer)
                        if (bytes > 0) {
                            incomingData.emit(buffer.copyOf(bytes))
                        }
                    } else {
                        // ビジーループ回避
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
        val outputStream = port?.outputStream
        outputStream?.write(data)
        outputStream?.flush()
    }

    override fun disconnect() {
        port?.closePort()
        isConnected.value = false
        port = null
    }
}

actual fun createBluetoothService(): BluetoothService = DesktopBluetoothService()