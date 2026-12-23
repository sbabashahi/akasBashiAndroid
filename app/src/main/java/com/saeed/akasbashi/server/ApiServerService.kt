package com.saeed.akasbashi.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import com.saeed.akasbashi.BuildConfig
import com.saeed.akasbashi.R
import com.saeed.akasbashi.api.ApiContract
import com.saeed.akasbashi.api.ApiDependencies
import com.saeed.akasbashi.api.ServerState
import com.saeed.akasbashi.api.akasBashiApi
import com.saeed.akasbashi.camera.CameraAccessibilityService
import com.saeed.akasbashi.camera.ScreenshotFrameSource
import com.saeed.akasbashi.capture.CaptureController
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val LOG_TAG = "AkasBashiServer"
private const val NOTIFICATION_CHANNEL_ID = "watch_connection"
private const val NOTIFICATION_ID = 1
private const val SHUTDOWN_GRACE_MILLIS = 200L
private const val SHUTDOWN_TIMEOUT_MILLIS = 1_000L

/**
 * Foreground service that keeps the loopback HTTP server alive while the
 * watch is using it. Binds to 127.0.0.1 only, so other devices cannot reach it.
 */
class ApiServerService : Service() {

    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
        startServerIfStopped()
        return START_STICKY
    }

    override fun onDestroy() {
        server?.stop(SHUTDOWN_GRACE_MILLIS, SHUTDOWN_TIMEOUT_MILLIS)
        server = null
        serviceScope.cancel()
        mutableIsRunning.value = false
        Log.i(LOG_TAG, "Server stopped")
        super.onDestroy()
    }

    private fun startServerIfStopped() {
        if (server != null) return

        val frameSource = ScreenshotFrameSource(this, serviceScope)
        val captureController = CaptureController(
            readinessProblem = ::cameraReadinessProblem,
            pressShutter = { CameraAccessibilityService.instance?.pressShutter() == true },
        )
        val dependencies = ApiDependencies(
            token = BuildConfig.AKAS_BASHI_TOKEN,
            currentState = { frameSource.state },
            latestFrame = frameSource::latestFrame,
            onFrameRequested = frameSource::onFrameRequested,
            capture = captureController::capture,
            captureState = captureController::stateOf,
        )
        server = embeddedServer(CIO, port = ApiContract.PORT, host = ApiContract.LOOPBACK_HOST) {
            akasBashiApi(dependencies)
        }.start(wait = false)
        mutableIsRunning.value = true
        Log.i(LOG_TAG, "Server listening on ${ApiContract.LOOPBACK_HOST}:${ApiContract.PORT}")
    }

    /** Why the shutter cannot be pressed now, or null if it can. */
    private fun cameraReadinessProblem(): ServerState? {
        val service = CameraAccessibilityService.instance ?: return ServerState.SERVICE_OFF
        if (getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return ServerState.PHONE_LOCKED
        if (service.findViewfinderBounds() == null) return ServerState.CAMERA_NOT_OPEN
        return null
    }

    private fun buildNotification(): Notification {
        val notificationManager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            getString(R.string.server_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        notificationManager.createNotificationChannel(channel)
        return Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.server_notification_text))
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true)
            .build()
    }

    companion object {
        private val mutableIsRunning = MutableStateFlow(false)

        /** Whether the HTTP server is currently listening. */
        val isRunning: StateFlow<Boolean> = mutableIsRunning.asStateFlow()

        fun start(context: Context) {
            context.startForegroundService(Intent(context, ApiServerService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ApiServerService::class.java))
        }
    }
}
