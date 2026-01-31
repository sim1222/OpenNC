package com.sim1222.opennc

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Defines a service for managing Bluetooth operations, including discovering devices,
 * establishing connections, sending and receiving data, and managing connection states.
 */
interface BluetoothService {

    val state: StateFlow<BluetoothConnectionState>

    val sideEffectState: SharedFlow<BluetoothSideEffect>

    val availableDevices: StateFlow<List<BluetoothDevice>>

    // Incoming Data Stream
    val incomingData: SharedFlow<ByteArray>

    data class BluetoothDevice(val name: String?, val identifier: String)

    /**
     * Retrieves a list of Bluetooth devices currently available for connection.
     *
     * This method suspends the calling coroutine until the list of devices is retrieved, ensuring the
     * caller has the most up-to-date information on available Bluetooth devices.
     */
    suspend fun getDevices()

    /**
     * Initiates a connection to a Bluetooth device based on the provided device identifier.
     *
     * @param deviceIdentifier A unique identifier for the target Bluetooth device.
     *                         On Android, this should be the MAC address of the device.
     *                         On desktop platforms, this should be the COM port name (e.g., /dev/rfcomm0, COM3).
     *                         On iOS, this should be the protocol identifier string (e.g., com.manufacturer.protocol).
     */
    suspend fun connect(deviceIdentifier: String)

    // Send Data
    suspend fun send(data: ByteArray)

    // Disconnect
    fun disconnect()
}

sealed interface BluetoothConnectionState {
    data object Disconnected : BluetoothConnectionState
    data object Connecting : BluetoothConnectionState
    data class Connected(val bluetoothDevice: BluetoothService.BluetoothDevice) : BluetoothConnectionState
    data class Error(val message: String, val cause: Throwable? = null) : BluetoothConnectionState
}

sealed interface BluetoothSideEffect {
    data object RequestEnableBluetooth : BluetoothSideEffect
    data class ShowMessage(val message: String) : BluetoothSideEffect
    data class RequestPermissions(val permissions: List<String>) : BluetoothSideEffect
}

expect fun createBluetoothService(): BluetoothService