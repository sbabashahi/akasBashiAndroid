package com.saeed.akasbashi.api

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.install
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import java.security.MessageDigest

/** What the HTTP API needs from the rest of the app. */
class ApiDependencies(
    val token: String,
    val currentState: () -> ServerState,
    val latestFrame: () -> Frame?,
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
            val frame = dependencies.latestFrame()
            if (frame == null) {
                call.respondBytes(ByteArray(0), status = HttpStatusCode.NoContent)
                return@get
            }
            call.respondBytes(frame.pngBytes, ContentType.Image.PNG, HttpStatusCode.OK)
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

private suspend fun ApplicationCall.respondError(status: HttpStatusCode, errorCode: String) =
    respondJson(status, """{"error":"$errorCode"}""")

private suspend fun ApplicationCall.respondJson(status: HttpStatusCode, json: String) =
    respondText(json, ContentType.Application.Json, status)
