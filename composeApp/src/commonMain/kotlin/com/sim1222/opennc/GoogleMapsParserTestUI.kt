package com.sim1222.opennc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Preview
fun GoogleMapsParserTestUI() {
    val scope = rememberCoroutineScope()
    val parser = remember { GoogleMapsParser() }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        var url by remember { mutableStateOf("") }

        var lat by remember { mutableStateOf(0.0) }
        var lon by remember { mutableStateOf(0.0) }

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
                onClick = {
                    scope.launch {
                        parser.getCoordinates(url)?.let { (latitude, longitude) ->
                            lat = latitude
                            lon = longitude
                        }
                    }
                }, modifier = Modifier.width(90.dp)
            ) {
                Text("Fetch")
            }
        }

        Text(
            text = "Lat: $lat, Lon: $lon",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}
