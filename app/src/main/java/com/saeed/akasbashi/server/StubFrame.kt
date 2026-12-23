package com.saeed.akasbashi.server

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.saeed.akasbashi.api.Frame
import java.io.ByteArrayOutputStream

/** Size of a preview frame, fixed by the shared contract (portrait 3:4). */
const val FRAME_WIDTH_PX = 144
const val FRAME_HEIGHT_PX = 192

private const val STUB_FRAME_SEQUENCE_NUMBER = 1L
private const val PNG_QUALITY_IGNORED = 100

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

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 18f
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText("AKAS BASHI", FRAME_WIDTH_PX / 2f, 30f, textPaint)
    canvas.drawText("stub frame", FRAME_WIDTH_PX / 2f, FRAME_HEIGHT_PX - 16f, textPaint)

    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 6f
    }
    val centerX = FRAME_WIDTH_PX / 2f
    canvas.drawLine(centerX, 140f, centerX, 60f, arrowPaint)
    canvas.drawLine(centerX, 60f, centerX - 20f, 80f, arrowPaint)
    canvas.drawLine(centerX, 60f, centerX + 20f, 80f, arrowPaint)

    val pngBytes = ByteArrayOutputStream().use { output ->
        bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY_IGNORED, output)
        output.toByteArray()
    }
    bitmap.recycle()
    return Frame(STUB_FRAME_SEQUENCE_NUMBER, pngBytes)
}
