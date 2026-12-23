package com.saeed.akasbashi.image

import java.nio.ByteBuffer
import java.nio.ByteOrder

/*
 * Encodes images in the format the Zepp OS image widget reads directly, so
 * the Side Service can pass frames to the watch without converting them.
 *
 * The format is not documented. It was read from files that Zeus CLI 1.10.3
 * builds from PNG assets: an uncompressed, colour-mapped TGA (type 1) with
 * - a 46-byte image ID field: "SOMH", the real width (u32 LE), the value 1
 *   (u32 LE, meaning unknown), then zeros;
 * - a 256-entry palette of 4 bytes per colour in R, G, B, A order (standard
 *   TGA would be B, G, R, A), built for each image by median cut;
 * - one byte per pixel, rows top to bottom, each row padded to a multiple of
 *   16 pixels; the padding is not shown.
 */

private const val TGA_HEADER_SIZE = 18
private const val TGA_TYPE_COLOR_MAPPED = 1
private const val TGA_HAS_COLOR_MAP = 1
private const val TGA_ORIGIN_TOP_LEFT = 0x20
private const val BITS_PER_PIXEL = 8

private const val ID_FIELD_SIZE = 46
private val ID_FIELD_MAGIC = "SOMH".toByteArray(Charsets.US_ASCII)
private const val ID_FIELD_UNKNOWN_VALUE = 1

private const val PALETTE_SIZE = 256
private const val BYTES_PER_PALETTE_ENTRY = 4
private const val ROW_ALIGNMENT_PX = 16
private const val OPAQUE = 0xFF

private const val CHANNEL_MAX = 255

/** Width of one stored row: the image width rounded up to a multiple of 16. */
fun watchImageRowStride(width: Int): Int =
    (width + ROW_ALIGNMENT_PX - 1) / ROW_ALIGNMENT_PX * ROW_ALIGNMENT_PX

/**
 * Encodes [argbPixels] (row by row, as from Bitmap.getPixels) of an image
 * [width] x [height] in the watch image format. Alpha is ignored: camera
 * frames are opaque.
 */
fun encodeWatchImage(width: Int, height: Int, argbPixels: IntArray): ByteArray {
    require(width in 1..0xFFFF && height in 1..0xFFFF) { "Unsupported size $width x $height" }
    require(argbPixels.size == width * height) { "Expected ${width * height} pixels, got ${argbPixels.size}" }

    val rowStride = watchImageRowStride(width)
    val totalSize = TGA_HEADER_SIZE + ID_FIELD_SIZE + PALETTE_SIZE * BYTES_PER_PALETTE_ENTRY + rowStride * height
    val buffer = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)

    val palette = buildPalette(argbPixels)
    writeHeader(buffer, rowStride, height)
    writeIdField(buffer, width)
    writePalette(buffer, palette)
    writePixels(buffer, width, height, rowStride, argbPixels, palette)
    return buffer.array()
}

private fun writeHeader(buffer: ByteBuffer, rowStride: Int, height: Int) {
    buffer.put(ID_FIELD_SIZE.toByte())
    buffer.put(TGA_HAS_COLOR_MAP.toByte())
    buffer.put(TGA_TYPE_COLOR_MAPPED.toByte())
    buffer.putShort(0) // first palette index
    buffer.putShort(PALETTE_SIZE.toShort())
    buffer.put((BYTES_PER_PALETTE_ENTRY * 8).toByte())
    buffer.putShort(0) // x origin
    buffer.putShort(0) // y origin
    buffer.putShort(rowStride.toShort())
    buffer.putShort(height.toShort())
    buffer.put(BITS_PER_PIXEL.toByte())
    buffer.put(TGA_ORIGIN_TOP_LEFT.toByte())
}

private fun writeIdField(buffer: ByteBuffer, width: Int) {
    val start = buffer.position()
    buffer.put(ID_FIELD_MAGIC)
    buffer.putInt(width)
    buffer.putInt(ID_FIELD_UNKNOWN_VALUE)
    buffer.position(start + ID_FIELD_SIZE) // the rest stays zero
}

private fun writePalette(buffer: ByteBuffer, palette: Palette) {
    val start = buffer.position()
    for (rgb in palette.colors) {
        buffer.put(((rgb shr 16) and CHANNEL_MAX).toByte())
        buffer.put(((rgb shr 8) and CHANNEL_MAX).toByte())
        buffer.put((rgb and CHANNEL_MAX).toByte())
        buffer.put(OPAQUE.toByte())
    }
    buffer.position(start + PALETTE_SIZE * BYTES_PER_PALETTE_ENTRY) // unused entries stay zero
}

private fun writePixels(
    buffer: ByteBuffer,
    width: Int,
    height: Int,
    rowStride: Int,
    argbPixels: IntArray,
    palette: Palette,
) {
    for (y in 0 until height) {
        val rowStart = buffer.position()
        for (x in 0 until width) {
            buffer.put(palette.indexOf(argbPixels[y * width + x]).toByte())
        }
        buffer.position(rowStart + rowStride) // padding stays index 0
    }
}
