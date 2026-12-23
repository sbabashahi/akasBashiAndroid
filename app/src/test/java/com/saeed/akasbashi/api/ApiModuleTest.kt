package com.saeed.akasbashi.api

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TEST_TOKEN = "test-token"
private val TEST_PNG_BYTES = byteArrayOf(1, 2, 3)
private val TEST_WATCH_IMAGE_BYTES = byteArrayOf(4, 5, 6, 7)

class ApiModuleTest {

    private fun runApiTest(
        latestFrame: Frame? = Frame(sequenceNumber = 7, pngBytes = TEST_PNG_BYTES, watchImageBytes = TEST_WATCH_IMAGE_BYTES),
        block: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        application {
            akasBashiApi(
                ApiDependencies(
                    token = TEST_TOKEN,
                    currentState = { ServerState.READY },
                    latestFrame = { latestFrame },
                ),
            )
        }
        block()
    }

    @Test
    fun missingTokenReturns401WithJsonError() = runApiTest {
        val response = client.get("/v1/status")
        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertEquals("""{"error":"unauthorized"}""", response.bodyAsText())
    }

    @Test
    fun wrongTokenReturns401() = runApiTest {
        val response = client.get("/v1/status") { header(ApiContract.TOKEN_HEADER, "wrong") }
        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun statusReportsApiVersionStateAndFrameSequence() = runApiTest {
        val response = client.get("/v1/status") { header(ApiContract.TOKEN_HEADER, TEST_TOKEN) }
        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.contentType()!!.match(ContentType.Application.Json))
        assertEquals("""{"api":1,"state":"ready","frameSeq":7}""", response.bodyAsText())
    }

    @Test
    fun frameReturnsLatestPng() = runApiTest {
        val response = client.get("/v1/frame.png") { header(ApiContract.TOKEN_HEADER, TEST_TOKEN) }
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(ContentType.Image.PNG, response.contentType())
        assertArrayEquals(TEST_PNG_BYTES, response.bodyAsBytes())
    }

    @Test
    fun watchFrameReturnsLatestWatchImage() = runApiTest {
        val response = client.get("/v1/frame.tga") { header(ApiContract.TOKEN_HEADER, TEST_TOKEN) }
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(ContentType("image", "x-tga"), response.contentType())
        assertArrayEquals(TEST_WATCH_IMAGE_BYTES, response.bodyAsBytes())
    }

    @Test
    fun watchFrameReturns204WhenNoFrameExists() = runApiTest(latestFrame = null) {
        val response = client.get("/v1/frame.tga") { header(ApiContract.TOKEN_HEADER, TEST_TOKEN) }
        assertEquals(HttpStatusCode.NoContent, response.status)
    }

    @Test
    fun frameReturns204WhenNoFrameExists() = runApiTest(latestFrame = null) {
        val response = client.get("/v1/frame.png") { header(ApiContract.TOKEN_HEADER, TEST_TOKEN) }
        assertEquals(HttpStatusCode.NoContent, response.status)
    }

    @Test
    fun unknownPathReturns404WithJsonError() = runApiTest {
        val response = client.get("/v1/nothing") { header(ApiContract.TOKEN_HEADER, TEST_TOKEN) }
        assertEquals(HttpStatusCode.NotFound, response.status)
        assertEquals("""{"error":"not_found"}""", response.bodyAsText())
    }
}
