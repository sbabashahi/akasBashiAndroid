package com.saeed.akasbashi.server

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.saeed.akasbashi.api.Frame
import com.saeed.akasbashi.image.encodeWatchImage
import java.io.ByteArrayOutputStream

/**
 * Size of a preview frame, fixed by the shared contract (portrait 3:4).
 * Kept small because the Bluetooth transfer to the watch is the slowest step;
 * the watch scales it up 3x for display.
 */
const val FRAME_WIDTH_PX = 96
const val FRAME_HEIGHT_PX = 128

private const val STUB_FRAME_SEQUENCE_NUMBER = 1L
private const val PNG_QUALITY_IGNORED = 100

// Stub layout, as fractions of the frame size so it fits any frame size.
private const val TEXT_SIZE_FRACTION_OF_WIDTH = 0.12f
private const val TOP_TEXT_Y_FRACTION = 0.16f
private const val BOTTOM_TEXT_MARGIN_FRACTION = 0.08f
private const val ARROW_TIP_Y_FRACTION = 0.31f
private const val ARROW_TAIL_Y_FRACTION = 0.73f
private const val ARROW_HEAD_SIZE_FRACTION_OF_WIDTH = 0.14f
private const val ARROW_STROKE_FRACTION_OF_WIDTH = 0.04f

/**
 * Builds the fixed test image served before the real camera pipeline exists.
 * It has a clear orientation (text at the top, arrow pointing up) so the
 * loopback test also shows whether the watch displays it the right way up.
 */
fun createStubFrame(): Frame {
    val bitmap = Bitmap.createBitmap(FRAME_WIDTH_PX, FRAME_HEIGHT_PX, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val backgroundPaint = Paint().apply {
        shader = LinearGradient(
            0f, 0f, 0f, FRAME_HEIGHT_PX.toFloat(),
            Color.rgb(20, 90, 200), Color.rgb(230, 120, 30), Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, FRAME_WIDTH_PX.toFloat(), FRAME_HEIGHT_PX.toFloat(), backgroundPaint)

    val width = FRAME_WIDTH_PX.toFloat()
    val height = FRAME_HEIGHT_PX.toFloat()
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = width * TEXT_SIZE_FRACTION_OF_WIDTH
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText("AKAS BASHI", width / 2f, height * TOP_TEXT_Y_FRACTION, textPaint)
    canvas.drawText("stub frame", width / 2f, height * (1f - BOTTOM_TEXT_MARGIN_FRACTION), textPaint)

    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = width * ARROW_STROKE_FRACTION_OF_WIDTH
    }
    val centerX = width / 2f
    val tipY = height * ARROW_TIP_Y_FRACTION
    val headSize = width * ARROW_HEAD_SIZE_FRACTION_OF_WIDTH
    canvas.drawLine(centerX, height * ARROW_TAIL_Y_FRACTION, centerX, tipY, arrowPaint)
    canvas.drawLine(centerX, tipY, centerX - headSize, tipY + headSize, arrowPaint)
    canvas.drawLine(centerX, tipY, centerX + headSize, tipY + headSize, arrowPaint)

    val pngBytes = ByteArrayOutputStream().use { output ->
        bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY_IGNORED, output)
        output.toByteArray()
    }
    val argbPixels = IntArray(FRAME_WIDTH_PX * FRAME_HEIGHT_PX)
    bitmap.getPixels(argbPixels, 0, FRAME_WIDTH_PX, 0, 0, FRAME_WIDTH_PX, FRAME_HEIGHT_PX)
    val watchImageBytes = encodeWatchImage(FRAME_WIDTH_PX, FRAME_HEIGHT_PX, argbPixels)
    bitmap.recycle()
    return Frame(STUB_FRAME_SEQUENCE_NUMBER, pngBytes, watchImageBytes)
}
