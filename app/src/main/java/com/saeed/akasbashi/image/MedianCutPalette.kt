package com.saeed.akasbashi.image

/*
 * Median-cut colour reduction: picks up to 256 colours that suit one image,
 * so dark or one-coloured camera scenes keep their detail. Colours are first
 * grouped by their top 5 bits per channel (32 768 buckets), which keeps the
 * work small for a preview frame.
 */

private const val MAX_COLORS = 256
private const val BUCKET_BITS = 5
private const val BUCKET_LEVELS = 1 shl BUCKET_BITS
private const val BUCKET_COUNT = BUCKET_LEVELS * BUCKET_LEVELS * BUCKET_LEVELS
private const val DROPPED_BITS = 8 - BUCKET_BITS
private const val CHANNEL_MASK = 0xFF
private const val CHANNEL_COUNT = 3

/** Colours chosen for one image, and the palette index of every colour in it. */
class Palette internal constructor(
    /** 0xRRGGBB values, at most 256. */
    val colors: IntArray,
    private val indexByBucket: IntArray,
) {
    /** Palette index for a colour of the image the palette was built from. */
    fun indexOf(argb: Int): Int = indexByBucket[bucketOf(argb)]
}

private fun bucketOf(argb: Int): Int {
    val red = (argb shr (16 + DROPPED_BITS)) and (BUCKET_LEVELS - 1)
    val green = (argb shr (8 + DROPPED_BITS)) and (BUCKET_LEVELS - 1)
    val blue = (argb shr DROPPED_BITS) and (BUCKET_LEVELS - 1)
    return (red shl (2 * BUCKET_BITS)) or (green shl BUCKET_BITS) or blue
}

/** Channel 0 (red), 1 (green) or 2 (blue) of a bucket, 0..31. */
private fun bucketChannel(bucket: Int, channel: Int): Int =
    (bucket shr ((CHANNEL_COUNT - 1 - channel) * BUCKET_BITS)) and (BUCKET_LEVELS - 1)

/** Builds a palette of at most 256 colours for [argbPixels]. Alpha is ignored. */
fun buildPalette(argbPixels: IntArray): Palette {
    // Per bucket: pixel count and the sums of the real 8-bit channels.
    val counts = IntArray(BUCKET_COUNT)
    val sums = LongArray(BUCKET_COUNT * CHANNEL_COUNT)
    for (argb in argbPixels) {
        val bucket = bucketOf(argb)
        counts[bucket]++
        sums[bucket * CHANNEL_COUNT] += ((argb shr 16) and CHANNEL_MASK).toLong()
        sums[bucket * CHANNEL_COUNT + 1] += ((argb shr 8) and CHANNEL_MASK).toLong()
        sums[bucket * CHANNEL_COUNT + 2] += (argb and CHANNEL_MASK).toLong()
    }
    val usedBuckets = (0 until BUCKET_COUNT).filter { counts[it] > 0 }.toIntArray()

    val boxes = splitIntoBoxes(usedBuckets, counts)
    val colors = IntArray(boxes.size)
    val indexByBucket = IntArray(BUCKET_COUNT)
    boxes.forEachIndexed { index, box ->
        var pixelCount = 0L
        val channelSums = LongArray(CHANNEL_COUNT)
        for (bucket in box) {
            indexByBucket[bucket] = index
            pixelCount += counts[bucket]
            for (channel in 0 until CHANNEL_COUNT) channelSums[channel] += sums[bucket * CHANNEL_COUNT + channel]
        }
        val average = IntArray(CHANNEL_COUNT) { ((channelSums[it] + pixelCount / 2) / pixelCount).toInt() }
        colors[index] = (average[0] shl 16) or (average[1] shl 8) or average[2]
    }
    return Palette(colors, indexByBucket)
}

/**
 * Splits the used buckets into at most 256 boxes: each time, the box with
 * the widest colour range is cut in two along that channel, at the median
 * pixel.
 */
private fun splitIntoBoxes(usedBuckets: IntArray, counts: IntArray): List<IntArray> {
    val boxes = mutableListOf(usedBuckets)
    while (boxes.size < MAX_COLORS) {
        var widestBox = -1
        var widestChannel = 0
        var widestRange = 0
        boxes.forEachIndexed { index, box ->
            if (box.size < 2) return@forEachIndexed
            for (channel in 0 until CHANNEL_COUNT) {
                val range = box.maxOf { bucketChannel(it, channel) } - box.minOf { bucketChannel(it, channel) }
                if (range > widestRange) {
                    widestRange = range
                    widestBox = index
                    widestChannel = channel
                }
            }
        }
        if (widestBox < 0) break // every box holds one colour

        val sorted = boxes[widestBox].sortedBy { bucketChannel(it, widestChannel) }
        val totalPixels = sorted.sumOf { counts[it] }
        var pixelsSoFar = 0
        var cut = 1
        while (cut < sorted.size - 1 && pixelsSoFar + counts[sorted[cut - 1]] < totalPixels / 2) {
            pixelsSoFar += counts[sorted[cut - 1]]
            cut++
        }
        boxes[widestBox] = sorted.subList(0, cut).toIntArray()
        boxes.add(sorted.subList(cut, sorted.size).toIntArray())
    }
    return boxes
}
