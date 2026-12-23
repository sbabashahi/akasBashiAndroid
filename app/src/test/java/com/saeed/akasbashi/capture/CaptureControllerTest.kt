package com.saeed.akasbashi.capture

import com.saeed.akasbashi.api.ServerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptureControllerTest {

    private var pressCount = 0
    private var problem: ServerState? = null
    private var pressSucceeds = true

    private val controller = CaptureController(
        readinessProblem = { problem },
        pressShutter = { pressCount++; pressSucceeds },
    )

    @Test
    fun pressesShutterOnceAndReportsDone() {
        assertEquals(CaptureOutcome.Recorded(CaptureState.DONE), controller.capture("a"))
        assertEquals(1, pressCount)
        assertEquals(CaptureState.DONE, controller.stateOf("a"))
    }

    @Test
    fun repeatedRequestIdNeverTakesSecondPhoto() {
        controller.capture("a")
        assertEquals(CaptureOutcome.Recorded(CaptureState.DONE), controller.capture("a"))
        assertEquals(1, pressCount)
    }

    @Test
    fun notReadyPressesNothingAndRemembersNothing() {
        problem = ServerState.CAMERA_NOT_OPEN
        assertEquals(CaptureOutcome.NotReady(ServerState.CAMERA_NOT_OPEN), controller.capture("a"))
        assertEquals(0, pressCount)
        assertNull(controller.stateOf("a"))
    }

    @Test
    fun failedPressIsReportedAndNotRetried() {
        pressSucceeds = false
        assertEquals(CaptureOutcome.Recorded(CaptureState.FAILED), controller.capture("a"))
        assertEquals(CaptureOutcome.Recorded(CaptureState.FAILED), controller.capture("a"))
        assertEquals(1, pressCount)
    }
}
