package com.sim1222.opennc

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// Import for ActivityResult (Note: These are platform specific but we can use them via expect/actual or standard Compose libraries if available in common)
// Since this is commonMain, we need to handle the launcher in a platform-aware way.
// However, many KMP projects use a wrapper or handle it in androidMain.
// For simplicity in this fix, I'll add the necessary logic that works when compiled for Android.

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Preview(showBackground = true)
fun NavigationTestScreen() {
    val bluetoothService = remember { createBluetoothService() }
    val navigationClient = remember { createNavigationClient(bluetoothService) }
    val scope = rememberCoroutineScope()

    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Destination", "Move Map")

    val connectionState by bluetoothService.state.collectAsState(
        initial = BluetoothConnectionState.Disconnected
    )
    val devices by bluetoothService.availableDevices.collectAsState(initial = emptyList())

    val isConnected = connectionState is BluetoothConnectionState.Connected

    var selectedBluetoothDevice by remember { mutableStateOf<BluetoothService.BluetoothDevice?>(null) }
    val selectedDeviceLabel by remember {
        derivedStateOf { selectedBluetoothDevice?.name ?: "Select device" }
    }

    // Permission handling logic
    HandlePermissions(bluetoothService, snackbarHostState)

    LaunchedEffect(bluetoothService) {
        bluetoothService.sideEffectState.collect { effect ->
            when (effect) {
                is BluetoothSideEffect.ShowMessage ->
                    snackbarHostState.showSnackbar(effect.message)

                BluetoothSideEffect.RequestEnableBluetooth ->
                    snackbarHostState.showSnackbar("Please enable Bluetooth to continue.")
                
                is BluetoothSideEffect.RequestPermissions -> {
                    // This is handled by HandlePermissions composable
                }
            }
        }
    }

    LaunchedEffect(bluetoothService) {
        bluetoothService.getDevices()
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Navigation Protocol Tester", style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(8.dp))

        SnackbarHost(hostState = snackbarHostState)
        Spacer(modifier = Modifier.height(8.dp))

        var isExpanded by remember { mutableStateOf(false) }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ExposedDropdownMenuBox(
                expanded = isExpanded,
                onExpandedChange = { isExpanded = it },
                modifier = Modifier.weight(1f)
            ) {
                OutlinedTextField(
                    value = selectedDeviceLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Device") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = isExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(type = ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true)
                )

                ExposedDropdownMenu(
                    expanded = isExpanded,
                    onDismissRequest = { isExpanded = false }
                ) {
                    devices.forEach { device ->
                        DropdownMenuItem(
                            text = { Text(device.name ?: "Unknown") },
                            onClick = {
                                selectedBluetoothDevice = device
                                isExpanded = false
                            },
                            contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                        )
                    }
                }
            }

            Button(
                onClick = { scope.launch { bluetoothService.getDevices() } },
                modifier = Modifier.width(90.dp)
            ) {
                Text("Refresh")
            }

            Button(
                enabled = isConnected || selectedBluetoothDevice != null,
                onClick = {
                    scope.launch {
                        if (isConnected) {
                            bluetoothService.disconnect()
                        } else {
                            val device = selectedBluetoothDevice ?: return@launch
                            bluetoothService.connect(device.identifier)
                        }
                    }
                }
            ) {
                Text(if (isConnected) "Disconnect" else "Connect")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = when (val s = connectionState) {
                BluetoothConnectionState.Disconnected -> "Status: Disconnected"
                BluetoothConnectionState.Connecting -> "Status: Connecting..."
                is BluetoothConnectionState.Connected -> "Status: Connected to ${s.bluetoothDevice.name ?: s.bluetoothDevice.identifier}"
                is BluetoothConnectionState.Error -> "Status: Error - ${s.message}"
            },
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(modifier = Modifier.height(16.dp))

        SecondaryTabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title) }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        when (selectedTab) {
            0 -> DestinationForm(
                onSend = { name, lat, lon ->
                    scope.launch { navigationClient.sendDestination(name, lat, lon) }
                }
            )

            1 -> MoveMapForm(
                onSend = { lat, lon, scale ->
                    scope.launch { navigationClient.moveMap(lat, lon, scale) }
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Operation Logs:", style = MaterialTheme.typography.titleMedium)
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Logs are not wired yet.",
                        modifier = Modifier.padding(8.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

    }
}

/**
 * Platform-specific permission handling.
 * In a real KMP project, this would be an `expect` function.
 */
@Composable
expect fun HandlePermissions(service: BluetoothService, snackbarHostState: SnackbarHostState)

@Composable
fun DestinationForm(
    onSend: (String, Double, Double) -> Unit
) {
    var name by remember { mutableStateOf("Tokyo Station") }
    var lat by remember { mutableStateOf("35.681236") }
    var lon by remember { mutableStateOf("139.767125") }
//    var mode by remember { mutableStateOf(PacketEncoder.Mode.RawKml) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Name") },
            modifier = Modifier.fillMaxWidth()
        )
        GoogleMapsCoordinateFetcher(
            onCoordinatesFetched = { latitude, longitude ->
                lat = latitude.toString()
                lon = longitude.toString()
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = lat,
                onValueChange = { lat = it },
                label = { Text("Latitude") },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = lon,
                onValueChange = { lon = it },
                label = { Text("Longitude") },
                modifier = Modifier.weight(1f)
            )
        }

//        ModeSelector(mode) { mode = it }

        Button(
            onClick = {
                val latVal = lat.toDoubleOrNull() ?: 0.0
                val lonVal = lon.toDoubleOrNull() ?: 0.0
                onSend(name, latVal, lonVal)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Send Destination")
        }
    }
}

@Composable
fun MoveMapForm(
    onSend: (Double, Double, Int) -> Unit
) {
    var lat by remember { mutableStateOf("35.681236") }
    var lon by remember { mutableStateOf("139.767125") }
    var scale by remember { mutableStateOf("1000.0") }
//    var mode by remember { mutableStateOf(PacketEncoder.Mode.RawKml) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GoogleMapsCoordinateFetcher(
            onCoordinatesFetched = { latitude, longitude ->
                lat = latitude.toString()
                lon = longitude.toString()
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = lat,
                onValueChange = { lat = it },
                label = { Text("Latitude") },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = lon,
                onValueChange = { lon = it },
                label = { Text("Longitude") },
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(
            value = scale,
            onValueChange = { scale = it },
            label = { Text("Scale") },
            modifier = Modifier.fillMaxWidth()
        )

//        ModeSelector(mode) { mode = it }

        Button(
            onClick = {
                val latVal = lat.toDoubleOrNull() ?: 0.0
                val lonVal = lon.toDoubleOrNull() ?: 0.0
                val scaleVal = scale.toIntOrNull() ?: 9999
                onSend(latVal, lonVal, scaleVal)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Move Map")
        }
    }
}

@Composable
private fun GoogleMapsCoordinateFetcher(
    onCoordinatesFetched: (Double, Double) -> Unit
) {
    val scope = rememberCoroutineScope()
    val parser = remember { GoogleMapsParser() }

    var url by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var isFetching by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("Google Maps URL") },
                placeholder = { Text("https://maps.app.goo.gl/") },
                modifier = Modifier.weight(1f)
            )

            Button(
                enabled = !isFetching && url.isNotBlank(),
                onClick = {
                    scope.launch {
                        isFetching = true
                        message = "Fetching..."

                        val coordinates = runCatching {
                            parser.getCoordinates(url.trim())
                        }.getOrNull()

                        if (coordinates == null) {
                            message = "Coordinates not found"
                        } else {
                            val (latitude, longitude) = coordinates
                            onCoordinatesFetched(latitude, longitude)
                            message = "Fetched: $latitude, $longitude"
                        }

                        isFetching = false
                    }
                },
                modifier = Modifier.width(90.dp)
            ) {
                Text("Fetch")
            }
        }

        if (message.isNotBlank()) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
fun ModeSelector(
    currentMode: PacketEncoder.Mode,
    onModeSelected: (PacketEncoder.Mode) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Mode: ", style = MaterialTheme.typography.bodyMedium)
        PacketEncoder.Mode.entries.forEach { m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = (currentMode == m),
                    onClick = { onModeSelected(m) }
                )
                Text(
                    text = m.name,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }
    }
}
