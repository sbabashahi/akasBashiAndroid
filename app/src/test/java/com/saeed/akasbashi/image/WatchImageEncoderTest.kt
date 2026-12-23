package com.saeed.akasbashi.image

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// First 64 bytes (header + ID field) of files Zeus CLI 1.10.3 built from
// 96 x 128 and 100 x 40 PNG assets: the format this encoder copies.
private const val ZEUS_HEADER_96_X_128 =
    "2e0101000000012000000000600080000820534f4d486000000001000000" +
        "000000000000000000000000000000000000000000000000000000000000" +
        "00000000"
private const val ZEUS_HEADER_100_X_40 =
    "2e0101000000012000000000700028000820534f4d486400000001000000" +
        "000000000000000000000000000000000000000000000000000000000000" +
        "00000000"

private const val HEADER_AND_ID_SIZE = 64
private const val PALETTE_BYTES = 1024

private fun hexToBytes(hex: String) = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

private fun solidImage(width: Int, height: Int, argb: Int) = IntArray(width * height) { argb }

/** The R, G, B, A palette entry that a pixel of the encoded image points to. */
private fun decodedColor(encoded: ByteArray, rowStride: Int, x: Int, y: Int): List<Int> {
    val index = encoded[HEADER_AND_ID_SIZE + PALETTE_BYTES + y * rowStride + x].toInt() and 0xFF
    val entry = HEADER_AND_ID_SIZE + index * 4
    return (0 until 4).map { encoded[entry + it].toInt() and 0xFF }
}

class WatchImageEncoderTest {

    @Test
    fun headerMatchesZeusOutputForFrameSize() {
        val encoded = encodeWatchImage(96, 128, solidImage(96, 128, 0xFF000000.toInt()))
        assertArrayEquals(hexToBytes(ZEUS_HEADER_96_X_128), encoded.copyOfRange(0, HEADER_AND_ID_SIZE))
        assertEquals(13376, encoded.size) // same size as the Zeus-built file
    }

    @Test
    fun rowsArePaddedToMultipleOf16() {
        val encoded = encodeWatchImage(100, 40, solidImage(100, 40, 0xFF000000.toInt()))
        assertArrayEquals(hexToBytes(ZEUS_HEADER_100_X_40), encoded.copyOfRange(0, HEADER_AND_ID_SIZE))
        assertEquals(5568, encoded.size) // same size as the Zeus-built file
        assertEquals(112, watchImageRowStride(100))
    }

    @Test
    fun primaryColorsSurviveInRgbaOrder() {
        val colors = intArrayOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt(), 0xFFFFFFFF.toInt())
        val encoded = encodeWatchImage(4, 1, colors)
        val rowStride = watchImageRowStride(4)
        assertEquals(listOf(255, 0, 0, 255), decodedColor(encoded, rowStride, 0, 0))
        assertEquals(listOf(0, 255, 0, 255), decodedColor(encoded, rowStride, 1, 0))
        assertEquals(listOf(0, 0, 255, 255), decodedColor(encoded, rowStride, 2, 0))
        assertEquals(listOf(255, 255, 255, 255), decodedColor(encoded, rowStride, 3, 0))
    }

    @Test
    fun darkGradientKeepsItsSteps() {
        // A dark camera scene: 96 shades of grey between 0 and 47. A fixed
        // colour cube would turn all of it into one or two greys.
        val width = 96
        val pixels = IntArray(width) { x -> 0xFF000000.toInt() or (x / 2 * 0x010101) }
        val encoded = encodeWatchImage(width, 1, pixels)
        val rowStride = watchImageRowStride(width)
        for (x in 0 until width) {
            val expected = x / 2
            val actual = decodedColor(encoded, rowStride, x, 0)[0]
            assertTrue("pixel $x: expected about $expected, got $actual", kotlin.math.abs(actual - expected) <= 4)
        }
    }

    @Test
    fun manyColorsUseAtMost256PaletteEntriesAndStayClose() {
        val width = 96
        val height = 128
        // A smooth colour field with far more than 256 colours.
        val pixels = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            0xFF000000.toInt() or ((x * 255 / (width - 1)) shl 16) or ((y * 255 / (height - 1)) shl 8) or 0x40
        }
        val encoded = encodeWatchImage(width, height, pixels)
        for ((x, y) in listOf(0 to 0, 50 to 60, 95 to 127, 20 to 100)) {
            val decoded = decodedColor(encoded, width, x, y)
            val original = pixels[y * width + x]
            val red = (original shr 16) and 0xFF
            val green = (original shr 8) and 0xFF
            assertTrue("red at $x,$y", kotlin.math.abs(decoded[0] - red) <= 24)
            assertTrue("green at $x,$y", kotlin.math.abs(decoded[1] - green) <= 24)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsWrongPixelCount() {
        encodeWatchImage(2, 2, IntArray(3))
    }
}
