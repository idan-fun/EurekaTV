package com.eurekatv.app.ai

import com.eurekatv.app.model.VideoContext
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeminiInsightClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: GeminiInsightClient
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = GeminiInsightClient(endpointUrl = server.url("/v1/interactions").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `sends multimodal Interactions API v1 payload and parses structured insight`() = runTest {
        val fakeResponse = """
            {
              "id": "v1_test_interaction",
              "model": "gemini-helium",
              "status": "completed",
              "steps": [
                {
                  "type": "thought",
                  "signature": "sig_123"
                },
                {
                  "type": "model_output",
                  "content": [
                    {
                      "type": "text",
                      "text": "{\"identifiedTitle\":\"Interstellar (2014)\",\"contentType\":\"MOVIE\",\"detectionSource\":\"VISUAL_AND_METADATA\",\"headline\":\"Real Equations Behind Gargantua\",\"insight\":\"Kip Thorne supplied general relativity equations that produced two astrophysics papers.\",\"category\":\"SCIENCE_FACT\",\"confidence\":0.97,\"spoilerSafe\":true}"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(fakeResponse))

        val context = VideoContext(
            title = "Interstellar",
            subtitle = "2014",
            sourceAppLabel = "Plex",
            capturedFrameJpegBase64 = "ZmFrZV9qcGVnX2J5dGVz",
            fingerprint = "plex|interstellar"
        )

        val result = client.identifyAndGenerateInsight(
            apiKey = "AIzaSyTestKey1234567890",
            modelId = "gemini-helium",
            videoContext = context,
            spoilerFree = true,
            previousInsights = listOf("Nolan planted 500 acres of corn.")
        )

        assertTrue("Expected success but got ${result.exceptionOrNull()}", result.isSuccess)
        val insight = result.getOrThrow()
        assertEquals("Interstellar (2014)", insight.identifiedTitle)
        assertEquals("VISUAL_AND_METADATA", insight.detectionSource)
        assertEquals("SCIENCE_FACT", insight.category)
        assertEquals("Plex", insight.sourceAppLabel)
        assertTrue(insight.spoilerSafe)

        val recorded = server.takeRequest()
        assertEquals("AIzaSyTestKey1234567890", recorded.getHeader("x-goog-api-key"))

        val bodyJson = json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        assertEquals("gemini-helium", bodyJson["model"]?.jsonPrimitive?.content)
        assertFalse(bodyJson["store"]!!.jsonPrimitive.boolean)

        val inputItems = bodyJson["input"]!!.jsonArray
        assertEquals(2, inputItems.size)
        assertEquals("image", inputItems[0].jsonObject["type"]?.jsonPrimitive?.content)
        assertEquals("ZmFrZV9qcGVnX2J5dGVz", inputItems[0].jsonObject["data"]?.jsonPrimitive?.content)
        assertEquals("text", inputItems[1].jsonObject["type"]?.jsonPrimitive?.content)
        assertTrue(
            inputItems[1].jsonObject["text"]!!.jsonPrimitive.content
                .contains("Nolan planted 500 acres of corn.")
        )

        val responseFormat = bodyJson["response_format"]!!.jsonObject
        assertEquals("text", responseFormat["type"]?.jsonPrimitive?.content)
        assertEquals("application/json", responseFormat["mime_type"]?.jsonPrimitive?.content)
    }

    @Test
    fun `falls back to metadata-only request when DRM blocks screen capture`() = runTest {
        val fakeResponse = """
            {
              "id": "v1_drm_test",
              "status": "completed",
              "steps": [
                {
                  "type": "model_output",
                  "content": [
                    {
                      "type": "text",
                      "text": "{\"identifiedTitle\":\"Breaking Bad\",\"contentType\":\"TV_SHOW\",\"detectionSource\":\"METADATA\",\"headline\":\"Blue Sky Was Rock Candy\",\"insight\":\"The iconic blue crystals were actually cotton-candy flavored rock candy made by a local Albuquerque shop.\",\"category\":\"BEHIND_THE_SCENES\",\"confidence\":0.94,\"spoilerSafe\":true}"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(fakeResponse))

        val context = VideoContext(
            title = "Breaking Bad",
            subtitle = "S1:E1 Pilot",
            sourceAppLabel = "Netflix",
            capturedFrameJpegBase64 = null,
            captureBlockedByDrm = true,
            fingerprint = "netflix|breaking bad|s1e1 pilot"
        )

        val result = client.identifyAndGenerateInsight(
            apiKey = "AIzaSyTestKey1234567890",
            modelId = "gemini-3.5-flash-lite",
            videoContext = context,
            spoilerFree = true
        )

        assertTrue(result.isSuccess)
        assertEquals("METADATA", result.getOrThrow().detectionSource)

        val recorded = server.takeRequest()
        val bodyJson = json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        val inputItems = bodyJson["input"]!!.jsonArray
        assertEquals(1, inputItems.size)
        assertTrue(
            inputItems[0].jsonObject["text"]!!.jsonPrimitive.content.contains("DRM-protected")
        )
    }

    @Test
    fun `propagates structured error message on HTTP 401`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error":{"code":401,"message":"API key not valid."}}""")
        )

        val result = client.identifyAndGenerateInsight(
            apiKey = "invalid-key-value",
            modelId = "gemini-helium",
            videoContext = VideoContext(title = "Test Video"),
            spoilerFree = true
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("API key not valid"))
    }
}
