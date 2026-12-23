package com.saeed.akasbashi.capture

import com.saeed.akasbashi.api.ServerState

// Remember this many recent requests, so a repeated requestId is recognised.
private const val REMEMBERED_REQUEST_COUNT = 50

/** Values of `state` in the capture API. */
enum class CaptureState(val wireName: String) {
    /** The shutter was pressed. Version 1 does not yet wait for the saved photo. */
    DONE("done"),
    FAILED("failed"),
}

/** The result of one capture request. */
sealed interface CaptureOutcome {
    /** The request ran now, or had already run: never a second photo. */
    data class Recorded(val state: CaptureState) : CaptureOutcome

    /** The phone cannot take a photo now; nothing was pressed or recorded. */
    data class NotReady(val reason: ServerState) : CaptureOutcome
}

/**
 * Takes one photo per requestId by pressing Google Camera's shutter.
 *
 * @param readinessProblem why a photo cannot be taken now, or null if it can
 * @param pressShutter presses the shutter once; false if that failed
 */
class CaptureController(
    private val readinessProblem: () -> ServerState?,
    private val pressShutter: () -> Boolean,
) {
    private val statesByRequestId = object : LinkedHashMap<String, CaptureState>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CaptureState>) =
            size > REMEMBERED_REQUEST_COUNT
    }

    @Synchronized
    fun capture(requestId: String): CaptureOutcome {
        statesByRequestId[requestId]?.let { return CaptureOutcome.Recorded(it) }
        readinessProblem()?.let { return CaptureOutcome.NotReady(it) }
        val state = if (pressShutter()) CaptureState.DONE else CaptureState.FAILED
        statesByRequestId[requestId] = state
        return CaptureOutcome.Recorded(state)
    }

    /** State of an earlier request, or null if it is unknown. */
    @Synchronized
    fun stateOf(requestId: String): CaptureState? = statesByRequestId[requestId]
}
