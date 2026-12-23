package com.saeed.akasbashi.camera

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.saeed.akasbashi.server.ApiServerService
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private const val LOG_TAG = "AkasBashiCamera"
private const val TAP_DURATION_MS = 50L
// While the server runs, check this often whether Google Camera is still in front.
private const val CAMERA_CHECK_INTERVAL_MS = 1_000L
// Stop the server once Google Camera has been away this long. The grace
// period covers a quick look at the notification shade or the last photo.
private const val CAMERA_GONE_STOP_MS = 5_000L

/**
 * Google Camera as this app relies on it. View ids were read from the node
 * tree of Google Camera 11.3 on a Pixel 9 Pro XL (Android 17).
 */
object GoogleCamera {
    const val PACKAGE = "com.google.android.GoogleCamera"
    const val VIEWFINDER_ID = "$PACKAGE:id/viewfinder_frame"
    const val SHUTTER_ID = "$PACKAGE:id/shutter_button"
}

/**
 * Sees only Google Camera (see res/xml/camera_accessibility_service.xml).
 * Finds the viewfinder, takes screenshots of it and presses the shutter.
 * Starts the server whenever Google Camera comes to the front, so the watch
 * app works without opening this app first, and stops it once the camera
 * has been away for [CAMERA_GONE_STOP_MS].
 * The rest of the app reaches it through [instance] while it is turned on.
 */
class CameraAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var isWatchingCamera = false
    private var lastCameraSeenAt = 0L

    /** Runs every second while the server is up; stops it when the camera is gone. */
    private val cameraWatch = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            if (cameraWindowRoot() != null) {
                lastCameraSeenAt = now
            } else if (now - lastCameraSeenAt >= CAMERA_GONE_STOP_MS) {
                Log.i(LOG_TAG, "Google Camera closed: stopping the server")
                stopWatchingCamera()
                ApiServerService.stop(this@CameraAccessibilityService)
                return
            }
            handler.postDelayed(this, CAMERA_CHECK_INTERVAL_MS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.i(LOG_TAG, "Accessibility service connected")
        if (cameraWindowRoot() != null) startServerIfStopped()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        stopWatchingCamera()
        Log.i(LOG_TAG, "Accessibility service disconnected")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        stopWatchingCamera()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val isCameraWindow = event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.packageName == GoogleCamera.PACKAGE
        if (isCameraWindow) startServerIfStopped()
    }

    private fun startServerIfStopped() {
        startWatchingCamera()
        if (ApiServerService.isRunning.value) return
        try {
            ApiServerService.start(this)
            Log.i(LOG_TAG, "Google Camera opened: starting the server")
        } catch (error: IllegalStateException) {
            // Android may refuse to start a foreground service from here; the
            // server can still be started from the app.
            Log.w(LOG_TAG, "Could not start the server automatically", error)
        }
    }

    override fun onInterrupt() = Unit

    private fun startWatchingCamera() {
        lastCameraSeenAt = SystemClock.elapsedRealtime()
        if (isWatchingCamera) return
        isWatchingCamera = true
        handler.postDelayed(cameraWatch, CAMERA_CHECK_INTERVAL_MS)
    }

    private fun stopWatchingCamera() {
        isWatchingCamera = false
        handler.removeCallbacks(cameraWatch)
    }

    /** Google Camera's window, or null when another app is in front. */
    private fun cameraWindowRoot(): AccessibilityNodeInfo? =
        rootInActiveWindow?.takeIf { it.packageName == GoogleCamera.PACKAGE }

    private fun findNode(viewId: String): AccessibilityNodeInfo? =
        cameraWindowRoot()?.findAccessibilityNodeInfosByViewId(viewId)?.firstOrNull()

    /** Viewfinder bounds on screen, or null when Google Camera is not in front. */
    fun findViewfinderBounds(): ScreenRect? {
        val node = findNode(GoogleCamera.VIEWFINDER_ID) ?: return null
        val bounds = Rect().also { node.getBoundsInScreen(it) }
        return ScreenRect(bounds.left, bounds.top, bounds.width(), bounds.height()).takeIf { !it.isEmpty }
    }

    /**
     * Screenshot of the whole display as a hardware bitmap, or null if
     * Android refused (for example when asked again within 333 ms).
     * The caller recycles the bitmap.
     */
    suspend fun takeScreenshotBitmap(): Bitmap? = suspendCancellableCoroutine { continuation ->
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val buffer = screenshot.hardwareBuffer
                    val bitmap = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                    buffer.close() // the bitmap keeps its own reference
                    continuation.resume(bitmap)
                }

                override fun onFailure(errorCode: Int) {
                    Log.w(LOG_TAG, "Screenshot failed with code $errorCode")
                    continuation.resume(null)
                }
            },
        )
    }

    /**
     * Presses Google Camera's shutter once: a click on the button, or if the
     * button refuses it, a tap in its middle. Returns false if Google Camera
     * is not in front or the shutter cannot be found.
     */
    fun pressShutter(): Boolean {
        val shutter = findNode(GoogleCamera.SHUTTER_ID) ?: return false
        // The id is on a container; the clickable button is inside it.
        val clickable = findClickable(shutter)
        if (clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) {
            Log.i(LOG_TAG, "Shutter clicked")
            return true
        }
        val bounds = Rect().also { shutter.getBoundsInScreen(it) }
        if (bounds.isEmpty) return false
        Log.i(LOG_TAG, "Shutter click refused; tapping its middle instead")
        return tapAt(bounds.exactCenterX(), bounds.exactCenterY())
    }

    private fun findClickable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isClickable) return node
        for (index in 0 until node.childCount) {
            val found = node.getChild(index)?.let(::findClickable)
            if (found != null) return found
        }
        return null
    }

    private fun tapAt(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, TAP_DURATION_MS))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    companion object {
        /** The running service, or null while it is turned off. */
        @Volatile
        var instance: CameraAccessibilityService? = null
            private set
    }
}
