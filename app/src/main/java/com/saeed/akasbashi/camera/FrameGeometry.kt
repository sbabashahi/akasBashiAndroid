package com.saeed.akasbashi.camera

/*
 * Pure geometry for turning a screenshot of the viewfinder into a preview
 * frame that is the right way up, whichever way the phone is held. Kept free
 * of Android classes so it can be unit tested.
 *
 * Rotations are in degrees, multiples of 90:
 * - display and device rotations follow Surface.ROTATION_*: how far the
 *   screen content (or the phone) is turned counter-clockwise from the
 *   phone's natural portrait position;
 * - a frame rotation is how far to turn the screenshot clockwise so the
 *   scene is upright.
 */

/**
 * Size of a preview frame held upright; landscape frames swap the two. The
 * watch shows it at 2x. Chosen for detail over frame rate: expected about 1.4 fps
 * over Bluetooth, against 2.7 fps at 96 x 128.
 */
const val PORTRAIT_FRAME_WIDTH_PX = 144
const val PORTRAIT_FRAME_HEIGHT_PX = 192

private const val FULL_TURN_DEGREES = 360
private const val QUARTER_TURN_DEGREES = 90
private const val HALF_QUARTER_TURN_DEGREES = 45

/** A rectangle in screen pixels. */
data class ScreenRect(val left: Int, val top: Int, val width: Int, val height: Int) {
    val isEmpty: Boolean get() = width <= 0 || height <= 0
}

/** Which part of the screenshot becomes the frame, and how to turn it. */
data class FramePlan(
    /** Part of the screenshot to use, in screen pixels. */
    val crop: ScreenRect,
    /** Clockwise turn that makes the scene upright. */
    val rotationDegrees: Int,
    val outputWidth: Int,
    val outputHeight: Int,
) {
    val isLandscape: Boolean get() = outputWidth > outputHeight
}

private fun normalizeDegrees(degrees: Int): Int =
    ((degrees % FULL_TURN_DEGREES) + FULL_TURN_DEGREES) % FULL_TURN_DEGREES

/**
 * Turns an OrientationEventListener reading (degrees clockwise, 0..359) into
 * the device rotation in Surface.ROTATION_* terms, snapped to 90 degrees.
 * OrientationEventListener counts clockwise and Surface counter-clockwise,
 * so 90 becomes 270 and the other way round.
 */
fun deviceRotationFromOrientation(orientationDegrees: Int): Int {
    val snapped = (normalizeDegrees(orientationDegrees) + HALF_QUARTER_TURN_DEGREES) /
        QUARTER_TURN_DEGREES * QUARTER_TURN_DEGREES
    return normalizeDegrees(FULL_TURN_DEGREES - snapped)
}

/**
 * Clockwise turn that makes the screenshot's scene upright. Zero when the
 * screen follows the phone, as Google Camera does with auto-rotate on; a
 * quarter turn when the screen stays portrait while the phone is sideways.
 */
fun frameRotationDegrees(displayRotationDegrees: Int, deviceRotationDegrees: Int): Int =
    normalizeDegrees(displayRotationDegrees - deviceRotationDegrees)

/**
 * The largest centred crop of [viewfinder] that, turned by
 * [rotationDegrees], has the frame's 3:4 (portrait) or 4:3 (landscape)
 * shape. The frame is landscape when the upright viewfinder is wider than tall.
 */
fun planFrame(viewfinder: ScreenRect, rotationDegrees: Int): FramePlan {
    require(!viewfinder.isEmpty) { "Empty viewfinder $viewfinder" }
    val rotation = normalizeDegrees(rotationDegrees)
    val isQuarterTurn = rotation % (2 * QUARTER_TURN_DEGREES) != 0

    val uprightWidth = if (isQuarterTurn) viewfinder.height else viewfinder.width
    val uprightHeight = if (isQuarterTurn) viewfinder.width else viewfinder.height
    val isLandscape = uprightWidth > uprightHeight
    val outputWidth = if (isLandscape) PORTRAIT_FRAME_HEIGHT_PX else PORTRAIT_FRAME_WIDTH_PX
    val outputHeight = if (isLandscape) PORTRAIT_FRAME_WIDTH_PX else PORTRAIT_FRAME_HEIGHT_PX

    // Cut whichever side is too long for the output shape.
    val isTooWide = uprightWidth.toLong() * outputHeight > uprightHeight.toLong() * outputWidth
    val cropUprightWidth = if (isTooWide) uprightHeight * outputWidth / outputHeight else uprightWidth
    val cropUprightHeight = if (isTooWide) uprightHeight else uprightWidth * outputHeight / outputWidth

    val cropWidth = if (isQuarterTurn) cropUprightHeight else cropUprightWidth
    val cropHeight = if (isQuarterTurn) cropUprightWidth else cropUprightHeight
    val crop = ScreenRect(
        left = viewfinder.left + (viewfinder.width - cropWidth) / 2,
        top = viewfinder.top + (viewfinder.height - cropHeight) / 2,
        width = cropWidth,
        height = cropHeight,
    )
    return FramePlan(crop, rotation, outputWidth, outputHeight)
}
