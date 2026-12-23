package com.saeed.akasbashi.ui

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saeed.akasbashi.api.ApiContract
import com.saeed.akasbashi.camera.CameraAccessibilityService
import com.saeed.akasbashi.server.ApiServerService

/** Shows whether camera access is on and whether the server is running. */
class MainActivity : ComponentActivity() {

    // Re-checked on every return to the app, e.g. from Accessibility settings.
    private val isCameraAccessOn = mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        isCameraAccessOn.value = CameraAccessibilityService.instance != null
    }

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
                        isCameraAccessOn = isCameraAccessOn.value,
                        onOpenAccessibilitySettings = {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ServerControlScreen(
    isServerRunning: Boolean,
    isCameraAccessOn: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Akas Bashi", style = MaterialTheme.typography.headlineSmall)
        if (isCameraAccessOn) {
            Text("Camera access is on. The server runs while Google Camera is open, and stops 5 seconds after you leave it.")
        } else {
            Text("Camera access is off. Turn on \"Akas Bashi camera access\" in Accessibility settings.")
            Button(onClick = onOpenAccessibilitySettings) { Text("Open Accessibility settings") }
        }
        val statusText = if (isServerRunning) {
            "Server running on ${ApiContract.LOOPBACK_HOST}:${ApiContract.PORT}"
        } else {
            "Server stopped: open Google Camera to start it"
        }
        Text(statusText)
    }
}
