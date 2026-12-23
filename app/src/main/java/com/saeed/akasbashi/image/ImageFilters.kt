package com.saeed.akasbashi.image

/*
 * Filters for making small, clear preview frames. They work on ARGB pixel
 * arrays (row by row, as from Bitmap.getPixels), so they can be unit tested
 * without Android. Alpha is set to opaque: camera frames are opaque.
 */

private const val CHANNEL_MAX = 255
private const val OPAQUE_ALPHA = 0xFF shl 24
private const val CHANNEL_COUNT = 3
private const val NEIGHBOURHOOD_SIZE = 9

private fun channel(argb: Int, index: Int): Int = (argb shr (16 - 8 * index)) and CHANNEL_MAX

private fun opaqueColor(red: Int, green: Int, blue: Int): Int =
    OPAQUE_ALPHA or (red shl 16) or (green shl 8) or blue

/**
 * Shrinks an image by a whole [factor] by averaging each factor x factor
 * block. Unlike one bilinear step, every source pixel counts, so the result
 * has no grain or jagged edges.
 */
fun averageDownscale(pixels: IntArray, width: Int, height: Int, factor: Int): IntArray {
    require(factor >= 1) { "Factor must be at least 1, was $factor" }
    require(width % factor == 0 && height % factor == 0) { "$width x $height is not a multiple of $factor" }
    require(pixels.size == width * height) { "Expected ${width * height} pixels, got ${pixels.size}" }

    val outputWidth = width / factor
    val outputHeight = height / factor
    val blockPixelCount = factor * factor
    val output = IntArray(outputWidth * outputHeight)
    val sums = IntArray(CHANNEL_COUNT)
    for (outputY in 0 until outputHeight) {
        for (outputX in 0 until outputWidth) {
            sums.fill(0)
            for (blockY in 0 until factor) {
                val rowStart = (outputY * factor + blockY) * width + outputX * factor
                for (blockX in 0 until factor) {
                    val argb = pixels[rowStart + blockX]
                    for (index in 0 until CHANNEL_COUNT) sums[index] += channel(argb, index)
                }
            }
            output[outputY * outputWidth + outputX] = opaqueColor(
                (sums[0] + blockPixelCount / 2) / blockPixelCount,
                (sums[1] + blockPixelCount / 2) / blockPixelCount,
                (sums[2] + blockPixelCount / 2) / blockPixelCount,
            )
        }
    }
    return output
}

/**
 * Light unsharp mask: each pixel moves away from the average of its 3 x 3
 * neighbourhood by [amount] times the difference, which crisps up edges and
 * text that shrinking softened. Edge pixels use their nearest neighbours.
 */
fun sharpen(pixels: IntArray, width: Int, height: Int, amount: Float): IntArray {
    require(pixels.size == width * height) { "Expected ${width * height} pixels, got ${pixels.size}" }
    val output = IntArray(pixels.size)
    val sums = IntArray(CHANNEL_COUNT)
    for (y in 0 until height) {
        for (x in 0 until width) {
            sums.fill(0)
            for (offsetY in -1..1) {
                val sampleY = (y + offsetY).coerceIn(0, height - 1)
                for (offsetX in -1..1) {
                    val sampleX = (x + offsetX).coerceIn(0, width - 1)
                    val argb = pixels[sampleY * width + sampleX]
                    for (index in 0 until CHANNEL_COUNT) sums[index] += channel(argb, index)
                }
            }
            val original = pixels[y * width + x]
            val sharpened = IntArray(CHANNEL_COUNT) { index ->
                val value = channel(original, index)
                val blurred = sums[index].toFloat() / NEIGHBOURHOOD_SIZE
                (value + amount * (value - blurred)).toInt().coerceIn(0, CHANNEL_MAX)
            }
            output[y * width + x] = opaqueColor(sharpened[0], sharpened[1], sharpened[2])
        }
    }
    return output
}
