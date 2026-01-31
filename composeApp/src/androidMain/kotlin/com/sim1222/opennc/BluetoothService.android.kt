package com.sim1222.opennc

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import androidx.annotation.RequiresPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

class AndroidBluetoothService(private val context: Context) : BluetoothService {

    private val bluetoothManager: BluetoothManager by lazy {
        context.getSystemService(BluetoothManager::class.java)
    }

    private val scope = CoroutineScope(Dispatchers.IO)
    private var socket: BluetoothSocket? = null

    private val sppUuid = UUID.fromString("DAE3E193-1DE6-45CC-96F4-0BA1070B55F8")

    override val isConnected = MutableStateFlow(false)
    override val incomingData = MutableSharedFlow<ByteArray>()

    @RequiresPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
    override suspend fun getDevices(): List<BluetoothService.Device> = withContext(Dispatchers.IO) {
        try {
            val bluetoothAdapter: BluetoothAdapter =
                bluetoothManager.adapter ?: return@withContext emptyList()

            if (!bluetoothAdapter.isEnabled) {
                return@withContext emptyList()
            }

            val pairedDevices = bluetoothAdapter.bondedDevices
            // print devices to log
            println("Paired Devices:")
            pairedDevices.forEach { device -> println(device.name) }
            pairedDevices.map { device ->
                BluetoothService.Device(name = device.name, identifier = device.address)
            }
        } catch (e: SecurityException) {
            println("Bluetooth permission denied: ${e.message}")
            e.printStackTrace()
            emptyList()
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    @RequiresPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
    override suspend fun connect(deviceIdentifier: String) {
        return withContext(Dispatchers.IO) {
            try {
                val adapter = BluetoothAdapter.getDefaultAdapter()
                if (adapter == null || !adapter.isEnabled) {
                    disconnect()
                    return@withContext
                }

                val device = adapter.getRemoteDevice(deviceIdentifier) // MACアドレス
                socket = device.createRfcommSocketToServiceRecord(sppUuid)
                socket?.connect()

                isConnected.value = true

                // 受信ループ開始
                startReading()
            } catch (e: SecurityException) {
                println("Bluetooth permission denied: ${e.message}")
                disconnect()
            } catch (e: IOException) {
                e.printStackTrace()
                disconnect()
            }
        }
    }

    private fun startReading() {
        scope.launch {
            val buffer = ByteArray(1024)
            val inputStream = socket?.inputStream ?: return@launch

            while (isConnected.value) {
                try {
                    val bytes = inputStream.read(buffer)
                    if (bytes > 0) {
                        val received = buffer.copyOf(bytes)
                        incomingData.emit(received)
                    }
                } catch (e: IOException) {
                    disconnect()
                    break
                }
            }
        }
    }

    override suspend fun send(data: ByteArray) {
        require(isConnected.value) { "Not connected" }

        return withContext(Dispatchers.IO) {
            try {
                socket?.outputStream?.write(data)
            } catch (e: IOException) {
                disconnect()
            }
        }
    }

    override fun disconnect() {
        try {
            socket?.close()
        } catch (e: IOException) {
            e.printStackTrace()
        } finally {
            isConnected.value = false
            socket = null
        }
    }
}

actual fun createBluetoothService(): BluetoothService = AndroidBluetoothService()