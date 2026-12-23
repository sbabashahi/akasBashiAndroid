package com.saeed.akasbashi.api

/** Values fixed by the shared phone/watch contract, version 1. */
object ApiContract {
    const val API_VERSION = 1
    const val LOOPBACK_HOST = "127.0.0.1"
    const val PORT = 8765
    const val TOKEN_HEADER = "X-AkasBashi-Token"

    const val ERROR_UNAUTHORIZED = "unauthorized"
    const val ERROR_NOT_FOUND = "not_found"
    const val ERROR_BAD_REQUEST = "bad_request"
    const val ERROR_UNSUPPORTED_TIMER = "unsupported_timer"
}

/** Values of the `state` field in `GET /v1/status`. */
enum class ServerState(val wireName: String) {
    READY("ready"),
    STREAMING("streaming"),
    CAMERA_NOT_OPEN("camera_not_open"),
    PHONE_LOCKED("phone_locked"),
    SERVICE_OFF("service_off"),
    NEEDS_CALIBRATION("needs_calibration"),
}

/**
 * One preview frame and its sequence number, encoded twice: as PNG, and in
 * the image format the watch shows directly (see WatchImageEncoder).
 */
class Frame(val sequenceNumber: Long, val pngBytes: ByteArray, val watchImageBytes: ByteArray)
