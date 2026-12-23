package com.saeed.akasbashi.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameGeometryTest {

    @Test
    fun orientationReadingsSnapToSurfaceRotations() {
        assertEquals(0, deviceRotationFromOrientation(0))
        assertEquals(0, deviceRotationFromOrientation(30))
        assertEquals(0, deviceRotationFromOrientation(340))
        // Turned clockwise (reading 90) is Surface.ROTATION_270, and the other way round.
        assertEquals(270, deviceRotationFromOrientation(90))
        assertEquals(180, deviceRotationFromOrientation(180))
        assertEquals(90, deviceRotationFromOrientation(270))
        assertEquals(90, deviceRotationFromOrientation(300))
    }

    @Test
    fun noTurnWhenScreenFollowsThePhone() {
        assertEquals(0, frameRotationDegrees(displayRotationDegrees = 90, deviceRotationDegrees = 90))
        assertEquals(0, frameRotationDegrees(displayRotationDegrees = 0, deviceRotationDegrees = 0))
    }

    @Test
    fun quarterTurnWhenScreenStaysPortraitAndPhoneIsSideways() {
        // Phone turned counter-clockwise: the scene shows turned clockwise, so turn it back.
        assertEquals(270, frameRotationDegrees(displayRotationDegrees = 0, deviceRotationDegrees = 90))
        assertEquals(90, frameRotationDegrees(displayRotationDegrees = 0, deviceRotationDegrees = 270))
    }

    @Test
    fun landscapeViewfinderGivesLandscapeFrame() {
        // Google Camera's viewfinder on the Pixel 9 Pro XL, held sideways with auto-rotate on.
        val plan = planFrame(ScreenRect(166, 0, 1344, 1008), rotationDegrees = 0)
        assertTrue(plan.isLandscape)
        assertEquals(PORTRAIT_FRAME_HEIGHT_PX, plan.outputWidth)
        assertEquals(PORTRAIT_FRAME_WIDTH_PX, plan.outputHeight)
        assertEquals(ScreenRect(166, 0, 1344, 1008), plan.crop) // already 4:3
    }

    @Test
    fun portraitViewfinderGivesPortraitFrame() {
        val plan = planFrame(ScreenRect(0, 300, 1008, 1344), rotationDegrees = 0)
        assertFalse(plan.isLandscape)
        assertEquals(PORTRAIT_FRAME_WIDTH_PX, plan.outputWidth)
        assertEquals(PORTRAIT_FRAME_HEIGHT_PX, plan.outputHeight)
    }

    @Test
    fun portraitScreenOfSidewaysPhoneGivesLandscapeFrame() {
        // Screen locked portrait, phone sideways: the 3:4 viewfinder holds a sideways 4:3 scene.
        val plan = planFrame(ScreenRect(0, 300, 1008, 1344), rotationDegrees = 90)
        assertTrue(plan.isLandscape)
        assertEquals(ScreenRect(0, 300, 1008, 1344), plan.crop)
    }

    @Test
    fun tallViewfinderIsCroppedToThreeByFourInTheMiddle() {
        // A 9:16 full-screen viewfinder loses equal strips top and bottom.
        val plan = planFrame(ScreenRect(0, 0, 900, 1600), rotationDegrees = 0)
        assertEquals(ScreenRect(0, 200, 900, 1200), plan.crop)
    }

    @Test
    fun wideViewfinderIsCroppedToFourByThreeInTheMiddle() {
        val plan = planFrame(ScreenRect(0, 0, 1600, 900), rotationDegrees = 0)
        assertEquals(ScreenRect(200, 0, 1200, 900), plan.crop)
    }
}
