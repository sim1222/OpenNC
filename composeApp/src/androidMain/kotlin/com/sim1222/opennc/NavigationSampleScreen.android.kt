package com.sim1222.opennc

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

@Composable
actual fun HandlePermissions(service: BluetoothService, snackbarHostState: SnackbarHostState) {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        if (!allGranted) {
            // Some permissions denied
        }
    }

    LaunchedEffect(service) {
        service.sideEffectState.collect { effect ->
            if (effect is BluetoothSideEffect.RequestPermissions) {
                launcher.launch(effect.permissions.toTypedArray())
            }
        }
    }
}
