package com.sim1222.opennc

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
@Preview(showBackground = true)
@OptIn(ExperimentalMaterial3Api::class)
fun NavigationTestScreen() {
    val bluetoothService = remember { createBluetoothService() }
    val navigationClient = remember { createNavigationClient(bluetoothService) }
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("Destination", "Move Map")

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Navigation Protocol Tester", style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(16.dp))

        // Connection UI
        var selectedDevice: BluetoothService.Device? by remember { mutableStateOf(null) }
        val isConnected by bluetoothService.isConnected.collectAsState(initial = false)

        val textFieldState = rememberTextFieldState(
            selectedDevice?.name ?: ""
        )

        var isExpanded by remember { mutableStateOf(false) }
        var devices by remember { mutableStateOf(emptyList<BluetoothService.Device>()) }

        LaunchedEffect(bluetoothService) {
            devices = bluetoothService.getDevices()
        }

        Row(
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ExposedDropdownMenuBox(
                expanded = isExpanded,
                onExpandedChange = { isExpanded = it },
                modifier = Modifier.weight(1f)
            ) {
                TextField(
                    // The `menuAnchor` modifier must be passed to the text field to handle
                    // expanding/collapsing the menu on click. An editable text field has
                    // the anchor type `PrimaryEditable`.
                    modifier =
                        Modifier.width(280.dp)
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
                    state = textFieldState,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    label = { Text("Device Name:") },
                    readOnly = true,
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(
                            expanded = isExpanded,
                            // If the text field is editable, it is recommended to make the
                            // trailing icon a `menuAnchor` of type `SecondaryEditable`. This
                            // provides a better experience for certain accessibility services
                            // to choose a menu option without typing.
                            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.SecondaryEditable),
                        )
                    },
                    colors = ExposedDropdownMenuDefaults.textFieldColors(),
                )
                ExposedDropdownMenu(
                    expanded = isExpanded,
                    onDismissRequest = { isExpanded = false }
                ) {
                    devices.forEach { device ->
                        DropdownMenuItem(
                            text = { Text(device.name ?: "Unknown") },
                            onClick = {
                                selectedDevice = device
                                isExpanded = false
                            },
                            contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                        )
                    }
                }
            }
            Button(
                enabled = selectedDevice != null || isConnected,
                onClick = {
                    scope.launch {
                        if (isConnected) {
                            bluetoothService.disconnect()
                        } else {
                            if (selectedDevice == null) return@launch
                            bluetoothService.connect(selectedDevice!!.identifier)
                        }
                    }
                }
            ) {
                Text(if (isConnected) "Disconnect" else "Connect")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        TabRow(selectedTabIndex = selectedTab) {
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
                onSend = { name, lat, lon, mode ->
                    scope.launch {
                        navigationClient.sendDestination(name, lat, lon, mode)
                    }
                }
            )

            1 -> MoveMapForm(
                onSend = { lat, lon, scale, mode ->
                    scope.launch {
                        navigationClient.moveMap(lat, lon, scale, mode)
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        Divider()
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Operation Logs:", style = MaterialTheme.typography.titleMedium)
//            Button(onClick = { bluetoothService.clearLogs() }, modifier = Modifier.height(30.dp)) {
//                Text("Clear", style = MaterialTheme.typography.bodySmall)
//            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
//            items(bluetoothService.logs.reversed()) { log ->
//                Card {
//                    Text(
//                        text = log,
//                        modifier = Modifier.padding(8.dp),
//                        style = MaterialTheme.typography.bodySmall
//                    )
//                }
//            }
        }
    }
}

@Composable
fun DestinationForm(
    onSend: (String, Double, Double, PacketEncoder.Mode) -> Unit
) {
    var name by remember { mutableStateOf("Tokyo Station") }
    var lat by remember { mutableStateOf("35.681236") }
    var lon by remember { mutableStateOf("139.767125") }
    var mode by remember { mutableStateOf(PacketEncoder.Mode.RawKml) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Name") },
            modifier = Modifier.fillMaxWidth()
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

        ModeSelector(mode) { mode = it }

        Button(
            onClick = {
                val latVal = lat.toDoubleOrNull() ?: 0.0
                val lonVal = lon.toDoubleOrNull() ?: 0.0
                onSend(name, latVal, lonVal, mode)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Send Destination")
        }
    }
}

@Composable
fun MoveMapForm(
    onSend: (Double, Double, Double, PacketEncoder.Mode) -> Unit
) {
    var lat by remember { mutableStateOf("35.681236") }
    var lon by remember { mutableStateOf("139.767125") }
    var scale by remember { mutableStateOf("1000.0") }
    var mode by remember { mutableStateOf(PacketEncoder.Mode.RawKml) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

        ModeSelector(mode) { mode = it }

        Button(
            onClick = {
                val latVal = lat.toDoubleOrNull() ?: 0.0
                val lonVal = lon.toDoubleOrNull() ?: 0.0
                val scaleVal = scale.toDoubleOrNull() ?: 1000.0
                onSend(latVal, lonVal, scaleVal, mode)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Move Map")
        }
    }
}

@Composable
fun ModeSelector(
    currentMode: PacketEncoder.Mode,
    onModeSelected: (PacketEncoder.Mode) -> Unit
) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text("Mode: ", style = MaterialTheme.typography.bodyMedium)
        PacketEncoder.Mode.values().forEach { m ->
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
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
