package com.sim1222.opennc

import kotlinx.cinterop.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import platform.ExternalAccessory.*

class IosBluetoothService : BluetoothService {
    private val scope = CoroutineScope(Dispatchers.Default) // Mainスレッド推奨の場合あり
    private var session: EASession? = null

    override val isConnected = MutableStateFlow(false)
    override val incomingData = MutableSharedFlow<ByteArray>()

    override suspend fun getDevices(): List<BluetoothService.BluetoothDevice> {
        return listOf(BluetoothService.BluetoothDevice(name = "NC From EA", identifier = "jp.co.denso.NaviCon"))
    }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun connect(deviceIdentifier: String) {
        // deviceIdentifierには "com.manufacturer.protocol" のようなプロトコル文字列を渡す
        val manager = EAAccessoryManager.sharedAccessoryManager()
        val accessories = manager.connectedAccessories

        // 指定されたプロトコルをサポートするアクセサリを探す
        val accessory = accessories.firstOrNull { acc ->
            (acc as? EAAccessory)?.protocolStrings?.contains(deviceIdentifier) == true
        } as? EAAccessory

        if (accessory != null) {
            session = EASession(accessory = accessory, forProtocol = deviceIdentifier)

            if (session != null) {
                session?.inputStream?.open()
                session?.outputStream?.open()
                isConnected.value = true

                // データ受信監視を開始
                startReading()
            }
        } else {
            println("MFi Accessory not found for protocol: $deviceIdentifier")
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun startReading() {
        scope.launch {
            val bufferSize = 1024.toULong()
            // Kotlin/NativeでのByteArrayポインタ操作
            memScoped {
                val buffer = allocArray<UByteVar>(bufferSize.toInt())

                while (isConnected.value) {
                    val inputStream = session?.inputStream

                    if (inputStream != null && inputStream.hasBytesAvailable) {
                        // データの読み出し
                        val bytesRead = inputStream.read(buffer, bufferSize)

                        if (bytesRead > 0) {
                            val data = ByteArray(bytesRead.toInt())
                            for (i in 0 until bytesRead.toInt()) {
                                data[i] = buffer[i].toByte()
                            }
                            incomingData.emit(data)
                        } else if (bytesRead < 0) {
                            // エラー発生時
                            disconnect()
                        }
                    } else {
                        // ポーリング間隔（EASessionはRunLoopを使うのが正攻法ですが、簡易的にポーリングで実装）
                        // 本格実装ではNSStreamDelegateを使用することを推奨します
                        platform.Foundation.NSThread.sleepForTimeInterval(0.1)
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun send(data: ByteArray) {
        if (!isConnected.value) return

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
        isConnected.value = false
    }
}

actual fun createBluetoothService(): BluetoothService = IosBluetoothService()