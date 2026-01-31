package com.sim1222.opennc

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource

import opennc.composeapp.generated.resources.Res
import opennc.composeapp.generated.resources.compose_multiplatform

@Composable
@Preview
fun App(bluetoothService: BluetoothService = createBluetoothService()) {
    MaterialTheme {
        var showContent by remember { mutableStateOf(false) }
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.primaryContainer)
                .safeContentPadding()
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
//            var showNavigationSample by remember { mutableStateOf(false) }
//
//            Row(verticalAlignment = Alignment.CenterVertically) {
//                Button(onClick = { showContent = !showContent }) {
//                    Text("Click me!")
//                }
//                Spacer(modifier = Modifier.width(16.dp))
//                Button(onClick = { showNavigationSample = !showNavigationSample }) {
//                    Text(if (showNavigationSample) "Hide Navigation Sample" else "Show Navigation Sample")
//                }
//            }
//
//            if (showNavigationSample) {
//                  NavigationTestScreen()
//            } else {
//                AnimatedVisibility(showContent) {
//                    val greeting = remember { Greeting().greet() }
//                    Column(
//                        modifier = Modifier.fillMaxWidth(),
//                        horizontalAlignment = Alignment.CenterHorizontally,
//                    ) {
//                        Image(painterResource(Res.drawable.compose_multiplatform), null)
//                        Text("Compose: $greeting")
//                    }
//                }
//            }
            NavigationTestScreen()
        }
    }
}