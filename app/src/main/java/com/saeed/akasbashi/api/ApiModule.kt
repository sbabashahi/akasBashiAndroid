package com.saeed.akasbashi.api

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.install
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import com.saeed.akasbashi.capture.CaptureOutcome
import com.saeed.akasbashi.capture.CaptureState
import java.security.MessageDigest

/** Media type of the watch image format: a TGA variant. */
private val WATCH_IMAGE_CONTENT_TYPE = ContentType("image", "x-tga")

// Request ids are made by the watch; anything else is refused.
private val REQUEST_ID_PATTERN = Regex("""[A-Za-z0-9_-]{1,64}""")
private val REQUEST_ID_FIELD = Regex(""""requestId"\s*:\s*"([^"]*)"""")
private val TIMER_FIELD = Regex(""""timerSec"\s*:\s*(\d+)""")
private const val SUPPORTED_TIMER_SEC = 0

/** What the HTTP API needs from the rest of the app. */
class ApiDependencies(
    val token: String,
    val currentState: () -> ServerState,
    val latestFrame: () -> Frame?,
    /** Called on every frame request, so frames are made only while the watch wants them. */
    val onFrameRequested: () -> Unit = {},
    val capture: (requestId: String) -> CaptureOutcome = { CaptureOutcome.NotReady(ServerState.SERVICE_OFF) },
    val captureState: (requestId: String) -> CaptureState? = { null },
)

/** Installs the version 1 HTTP API described in the shared contract. */
fun Application.akasBashiApi(dependencies: ApiDependencies) {
    install(requireTokenPlugin(dependencies.token))

    routing {
        get("/v1/status") {
            val frameSequence = dependencies.latestFrame()?.sequenceNumber ?: 0
            val state = dependencies.currentState().wireName
            call.respondJson(
                HttpStatusCode.OK,
                """{"api":${ApiContract.API_VERSION},"state":"$state","frameSeq":$frameSequence}""",
            )
        }

        get("/v1/frame.png") {
            dependencies.onFrameRequested()
            call.respondLatestFrame(dependencies, ContentType.Image.PNG) { it.pngBytes }
        }

        // The same frame, ready for the watch: the Side Service sends it on unchanged.
        get("/v1/frame.tga") {
            dependencies.onFrameRequested()
            call.respondLatestFrame(dependencies, WATCH_IMAGE_CONTENT_TYPE) { it.watchImageBytes }
        }

        // Version 1 presses the shutter at once; the photo lookup comes later.
        post("/v1/capture") {
            val body = call.receiveText()
            val requestId = REQUEST_ID_FIELD.find(body)?.groupValues?.get(1)
            val timerSec = TIMER_FIELD.find(body)?.groupValues?.get(1)?.toIntOrNull() ?: SUPPORTED_TIMER_SEC
            when {
                requestId == null || !REQUEST_ID_PATTERN.matches(requestId) ->
                    call.respondError(HttpStatusCode.BadRequest, ApiContract.ERROR_BAD_REQUEST)
                timerSec != SUPPORTED_TIMER_SEC ->
                    call.respondError(HttpStatusCode.BadRequest, ApiContract.ERROR_UNSUPPORTED_TIMER)
                else -> when (val outcome = dependencies.capture(requestId)) {
                    is CaptureOutcome.NotReady -> call.respondError(HttpStatusCode.Conflict, outcome.reason.wireName)
                    is CaptureOutcome.Recorded -> call.respondCaptureState(HttpStatusCode.Accepted, requestId, outcome.state)
                }
            }
        }

        get("/v1/capture/{requestId}") {
            val requestId = call.parameters["requestId"].orEmpty()
            val state = dependencies.captureState(requestId)
            if (state == null) {
                call.respondError(HttpStatusCode.NotFound, ApiContract.ERROR_NOT_FOUND)
            } else {
                call.respondCaptureState(HttpStatusCode.OK, requestId, state)
            }
        }

        route("{...}") {
            handle { call.respondError(HttpStatusCode.NotFound, ApiContract.ERROR_NOT_FOUND) }
        }
    }
}

private fun requireTokenPlugin(expectedToken: String) =
    createApplicationPlugin(name = "RequireToken") {
        val expectedBytes = expectedToken.toByteArray()
        onCall { call ->
            val givenBytes = call.request.headers[ApiContract.TOKEN_HEADER]?.toByteArray()
            // Constant-time comparison so response timing does not reveal the token.
            val isAuthorized = givenBytes != null && MessageDigest.isEqual(givenBytes, expectedBytes)
            if (!isAuthorized) {
                call.respondError(HttpStatusCode.Unauthorized, ApiContract.ERROR_UNAUTHORIZED)
            }
        }
    }

/** Responds with one encoding of the latest frame, or 204 No Content when there is none yet. */
private suspend fun ApplicationCall.respondLatestFrame(
    dependencies: ApiDependencies,
    contentType: ContentType,
    encoding: (Frame) -> ByteArray,
) {
    val frame = dependencies.latestFrame()
    if (frame == null) {
        respondBytes(ByteArray(0), status = HttpStatusCode.NoContent)
    } else {
        respondBytes(encoding(frame), contentType, HttpStatusCode.OK)
    }
}

private suspend fun ApplicationCall.respondCaptureState(status: HttpStatusCode, requestId: String, state: CaptureState) =
    respondJson(status, """{"requestId":"$requestId","state":"${state.wireName}"}""")

private suspend fun ApplicationCall.respondError(status: HttpStatusCode, errorCode: String) =
    respondJson(status, """{"error":"$errorCode"}""")

private suspend fun ApplicationCall.respondJson(status: HttpStatusCode, json: String) =
    respondText(json, ContentType.Application.Json, status)
