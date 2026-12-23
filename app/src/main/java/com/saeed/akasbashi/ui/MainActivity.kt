package com.saeed.akasbashi.ui

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saeed.akasbashi.api.ApiContract
import com.saeed.akasbashi.server.ApiServerService

/** Stub screen: start and stop the loopback server for the watch test. */
class MainActivity : ComponentActivity() {

    private val notificationPermissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* optional */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        notificationPermissionRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val isServerRunning by ApiServerService.isRunning.collectAsState()
                    ServerControlScreen(
                        isServerRunning = isServerRunning,
                        onStartClick = { ApiServerService.start(this) },
                        onStopClick = { ApiServerService.stop(this) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ServerControlScreen(
    isServerRunning: Boolean,
    onStartClick: () -> Unit,
    onStopClick: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Akas Bashi (stub)", style = MaterialTheme.typography.headlineSmall)
        val statusText = if (isServerRunning) {
            "Server running on ${ApiContract.LOOPBACK_HOST}:${ApiContract.PORT}"
        } else {
            "Server stopped"
        }
        Text(statusText)
        if (isServerRunning) {
            Button(onClick = onStopClick) { Text("Stop server") }
        } else {
            Button(onClick = onStartClick) { Text("Start server") }
        }
    }
}
