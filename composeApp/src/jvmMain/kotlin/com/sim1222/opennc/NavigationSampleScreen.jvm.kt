package com.sim1222.opennc

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable

@Composable
actual fun HandlePermissions(service: BluetoothService, snackbarHostState: SnackbarHostState) {
    // Desktop (JVM) implementation typically doesn't require runtime permissions 
    // for SerialPort/Bluetooth SPP in the same way Android does.
    // Usually managed by OS user groups (e.g., 'dialout' on Linux).
}
