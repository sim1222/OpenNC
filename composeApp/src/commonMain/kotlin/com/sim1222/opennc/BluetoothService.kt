package com.sim1222.opennc

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow

/**
 * Defines a service for managing Bluetooth operations, including discovering devices,
 * establishing connections, sending and receiving data, and managing connection states.
 */
interface BluetoothService {

    // Connection Status
    val isConnected: Flow<Boolean>

    // Incoming Data Stream
    val incomingData: SharedFlow<ByteArray>

    data class Device(val name: String?, val identifier: String)

    /**
     * Retrieves a list of Bluetooth devices currently available for connection.
     *
     * This method suspends the calling coroutine until the list of devices is retrieved, ensuring the
     * caller has the most up-to-date information on available Bluetooth devices.
     *
     * @return A list of [Device] objects representing available Bluetooth devices, each with a
     *         name and a unique identifier.
     */
    suspend fun getDevices(): List<Device>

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

expect fun createBluetoothService(): BluetoothService