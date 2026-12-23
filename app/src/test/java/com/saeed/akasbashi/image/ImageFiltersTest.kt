package com.saeed.akasbashi.image

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val BLACK = 0xFF000000.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()
private const val GREY_128 = 0xFF808080.toInt()

private fun red(argb: Int) = (argb shr 16) and 0xFF

class ImageFiltersTest {

    @Test
    fun averageDownscaleAveragesEachBlock() {
        // A 4 x 2 checkerboard of black and white becomes two mid greys.
        val pixels = intArrayOf(
            BLACK, WHITE, WHITE, WHITE,
            WHITE, BLACK, WHITE, WHITE,
        )
        val output = averageDownscale(pixels, 4, 2, factor = 2)
        assertArrayEquals(intArrayOf(GREY_128, WHITE), output)
    }

    @Test
    fun averageDownscaleByOneKeepsTheImage() {
        val pixels = intArrayOf(0xFF102030.toInt(), 0xFF405060.toInt())
        assertArrayEquals(pixels, averageDownscale(pixels, 2, 1, factor = 1))
    }

    @Test(expected = IllegalArgumentException::class)
    fun averageDownscaleRejectsSizeThatIsNotAMultiple() {
        averageDownscale(IntArray(6), 3, 2, factor = 2)
    }

    @Test
    fun sharpenLeavesFlatAreasAlone() {
        val pixels = IntArray(9) { GREY_128 }
        assertArrayEquals(pixels, sharpen(pixels, 3, 3, amount = 0.8f))
    }

    @Test
    fun sharpenIncreasesContrastAtAnEdge() {
        // Left column dark grey, the rest light grey.
        val dark = 0xFF404040.toInt()
        val light = 0xFFC0C0C0.toInt()
        val pixels = IntArray(9) { if (it % 3 == 0) dark else light }
        val output = sharpen(pixels, 3, 3, amount = 0.8f)
        assertTrue("dark side gets darker", red(output[3]) < red(dark))
        assertTrue("light side gets lighter", red(output[4]) > red(light))
        assertEquals("far side unchanged", red(light), red(output[5]))
    }
}
