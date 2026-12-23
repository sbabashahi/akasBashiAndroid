package com.saeed.akasbashi.camera

import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.OrientationEventListener
import com.saeed.akasbashi.api.Frame
import com.saeed.akasbashi.api.ServerState
import com.saeed.akasbashi.image.averageDownscale
import com.saeed.akasbashi.image.encodeWatchImage
import com.saeed.akasbashi.image.sharpen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicReference

private const val LOG_TAG = "AkasBashiFrames"

// Android allows one accessibility screenshot per 333 ms.
private const val SCREENSHOT_INTERVAL_MS = 350L
// Stop taking screenshots when nobody has asked for a frame for this long.
private const val IDLE_STOP_MS = 60_000L
private const val PNG_QUALITY_IGNORED = 100
private const val DEGREES_PER_SURFACE_ROTATION_STEP = 90
// The screenshot is first scaled to this many times the frame size, then
// each block is averaged down, so every screen pixel counts.
private const val DOWNSCALE_FACTOR = 4
// Light sharpening to bring back the edges and text that shrinking softens.
private const val SHARPEN_AMOUNT = 0.8f

/**
 * Makes preview frames from screenshots of Google Camera's viewfinder,
 * turned upright for how the phone is held. Runs only while frames are being
 * asked for, and never publishes a frame unless Google Camera was in front
 * both before and after the screenshot, so no other app reaches the watch.
 */
class ScreenshotFrameSource(context: Context, private val scope: CoroutineScope) {

    private val keyguardManager = context.getSystemService(KeyguardManager::class.java)
    private val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)

    @Volatile
    private var deviceRotationDegrees = 0
    private val orientationListener = object : OrientationEventListener(context) {
        override fun onOrientationChanged(orientationDegrees: Int) {
            if (orientationDegrees != ORIENTATION_UNKNOWN) {
                deviceRotationDegrees = deviceRotationFromOrientation(orientationDegrees)
            }
        }
    }

    private val latest = AtomicReference<Frame?>(null)
    private var nextSequenceNumber = 1L
    private var captureJob: Job? = null

    @Volatile
    private var lastDemandAt = 0L

    /** What the phone is doing, for GET /v1/status. */
    @Volatile
    var state: ServerState = ServerState.READY
        private set

    /** The newest frame, or null while there is none to show. */
    fun latestFrame(): Frame? = latest.get()

    /** Call when the watch asks for a frame: starts the screenshots if they are stopped. */
    @Synchronized
    fun onFrameRequested() {
        lastDemandAt = SystemClock.elapsedRealtime()
        if (captureJob?.isActive != true) {
            captureJob = scope.launch { captureWhileRequested() }
        }
    }

    private suspend fun captureWhileRequested() {
        Log.i(LOG_TAG, "Screenshots started")
        orientationListener.enable()
        try {
            while (SystemClock.elapsedRealtime() - lastDemandAt < IDLE_STOP_MS) {
                val startedAt = SystemClock.elapsedRealtime()
                captureOneFrame()
                val elapsed = SystemClock.elapsedRealtime() - startedAt
                delay((SCREENSHOT_INTERVAL_MS - elapsed).coerceAtLeast(0))
            }
        } finally {
            orientationListener.disable()
            publish(null, ServerState.READY)
            Log.i(LOG_TAG, "Screenshots stopped: no frame requested for ${IDLE_STOP_MS / 1000} s")
        }
    }

    private fun publish(frame: Frame?, newState: ServerState) {
        latest.set(frame)
        state = newState
    }

    private suspend fun captureOneFrame() {
        val service = CameraAccessibilityService.instance
        if (service == null) return publish(null, ServerState.SERVICE_OFF)
        if (keyguardManager.isKeyguardLocked) return publish(null, ServerState.PHONE_LOCKED)
        val viewfinder = service.findViewfinderBounds() ?: return publish(null, ServerState.CAMERA_NOT_OPEN)

        val screenshot = service.takeScreenshotBitmap() ?: return // keep the last frame
        try {
            // The camera may have left the screen while the screenshot was taken.
            if (service.findViewfinderBounds() != viewfinder) return
            val rotation = frameRotationDegrees(
                displayRotationDegrees = display.rotation * DEGREES_PER_SURFACE_ROTATION_STEP,
                deviceRotationDegrees = deviceRotationDegrees,
            )
            val plan = planFrame(viewfinder, rotation)
            val pixels = renderFramePixels(screenshot, plan)
            val frame = encodeFrame(pixels, plan.outputWidth, plan.outputHeight)
            publish(frame, ServerState.STREAMING)
        } catch (error: RuntimeException) {
            Log.e(LOG_TAG, "Could not make a frame from the screenshot", error)
        } finally {
            screenshot.recycle()
        }
    }

    /**
     * Crops, turns and shrinks the screenshot to the frame size, returning
     * its ARGB pixels: scaled to DOWNSCALE_FACTOR times the frame size on the
     * GPU, then averaged down and sharpened.
     */
    private fun renderFramePixels(screenshot: Bitmap, plan: FramePlan): IntArray {
        val crop = plan.crop
        val isQuarterTurn = plan.rotationDegrees % (2 * DEGREES_PER_SURFACE_ROTATION_STEP) != 0
        val uprightCropWidth = if (isQuarterTurn) crop.height else crop.width
        val largeWidth = plan.outputWidth * DOWNSCALE_FACTOR
        val largeHeight = plan.outputHeight * DOWNSCALE_FACTOR
        val scale = largeWidth.toFloat() / uprightCropWidth
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(plan.rotationDegrees.toFloat())
        }
        // Cropping the hardware bitmap first keeps the copy to main memory small.
        val transformed = Bitmap.createBitmap(screenshot, crop.left, crop.top, crop.width, crop.height, matrix, true)
        val exactSize = if (transformed.width == largeWidth && transformed.height == largeHeight) {
            transformed
        } else {
            Bitmap.createScaledBitmap(transformed, largeWidth, largeHeight, true)
        }
        val software = exactSize.copy(Bitmap.Config.ARGB_8888, false)
        if (exactSize !== transformed) exactSize.recycle()
        transformed.recycle()

        val largePixels = IntArray(largeWidth * largeHeight)
        software.getPixels(largePixels, 0, largeWidth, 0, 0, largeWidth, largeHeight)
        software.recycle()
        val framePixels = averageDownscale(largePixels, largeWidth, largeHeight, DOWNSCALE_FACTOR)
        return sharpen(framePixels, plan.outputWidth, plan.outputHeight, SHARPEN_AMOUNT)
    }

    private fun encodeFrame(pixels: IntArray, width: Int, height: Int): Frame {
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        val pngBytes = ByteArrayOutputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY_IGNORED, output)
            output.toByteArray()
        }
        bitmap.recycle()
        return Frame(nextSequenceNumber++, pngBytes, encodeWatchImage(width, height, pixels))
    }
}
