package com.sim1222.opennc

actual fun createNavigationClient(bluetoothService: BluetoothService): NavigationClient {
    return NavigationClient(bluetoothService, defaultMode = PacketEncoder.Mode.RawKml)
}