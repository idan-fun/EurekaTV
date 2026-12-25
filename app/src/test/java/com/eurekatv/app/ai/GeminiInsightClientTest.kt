package com.eurekatv.app.ai

import com.eurekatv.app.model.VideoContext
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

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
    fun `sends low thinking_level and exact video timestamp in Interactions API v1 payload`() = runTest {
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
                      "text": "{\"identifiedTitle\":\"Interstellar (2014)\",\"contentType\":\"MOVIE\",\"detectionSource\":\"VISUAL_AND_METADATA\",\"momentLabel\":\"At 1:14:22 · Gargantua Approach\",\"headline\":\"Real Equations Behind Gargantua\",\"insight\":\"Kip Thorne supplied general relativity equations that produced two astrophysics papers.\",\"category\":\"SCIENCE_FACT\",\"confidence\":0.97,\"spoilerSafe\":true}"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(fakeResponse))

        val exactPosMs = ((1 * 3600) + (14 * 60) + 22) * 1_000L
        val durationMs = ((2 * 3600) + (49 * 60)) * 1_000L

        val context = VideoContext(
            title = "Interstellar",
            subtitle = "2014",
            sourceAppLabel = "Plex",
            playbackPositionMs = exactPosMs,
            durationMs = durationMs,
            capturedFrameJpegBase64 = "ZmFrZV9qcGVnX2J5dGVz",
            fingerprint = "plex|interstellar"
        )

        val result = client.identifyAndGenerateInsight(
            apiKey = "AIzaSyTestKey1234567890",
            modelId = "gemini-helium",
            videoContext = context,
            spoilerFree = true,
            previousInsights = listOf("Nolan planted 500 acres of corn."),
            exactPositionMs = exactPosMs
        )

        assertTrue("Expected success but got ${result.exceptionOrNull()}", result.isSuccess)
        val insight = result.getOrThrow()
        assertEquals("Interstellar (2014)", insight.identifiedTitle)
        assertEquals("At 1:14:22 · Gargantua Approach", insight.momentLabel)
        assertEquals("VISUAL_AND_METADATA", insight.detectionSource)
        assertEquals("SCIENCE_FACT", insight.category)
        assertEquals("Plex", insight.sourceAppLabel)
        assertTrue(insight.spoilerSafe)

        val recorded = server.takeRequest()
        assertEquals("AIzaSyTestKey1234567890", recorded.getHeader("x-goog-api-key"))

        val bodyJson = json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        assertEquals("gemini-helium", bodyJson["model"]?.jsonPrimitive?.content)
        assertFalse(bodyJson["store"]!!.jsonPrimitive.boolean)
        assertEquals(
            "low",
            bodyJson["generation_config"]!!.jsonObject["thinking_level"]?.jsonPrimitive?.content
        )

        val inputItems = bodyJson["input"]!!.jsonArray
        assertEquals(2, inputItems.size)
        val promptText = inputItems[1].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(promptText.contains("1:14:22 / 2:49:00 (44% through)"))
        assertTrue(promptText.contains("Nolan planted 500 acres of corn."))
    }

    @Test
    fun `falls back automatically to Flash-Lite minimal thinking on primary model timeout`() = runTest {
        val fastClient = GeminiInsightClient(
            endpointUrl = server.url("/v1/interactions").toString(),
            httpClient = OkHttpClient.Builder()
                .readTimeout(250, TimeUnit.MILLISECONDS)
                .connectTimeout(2, TimeUnit.SECONDS)
                .build()
        )

        // First response stalls -> triggers SocketTimeoutException on gemini-helium
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        // Second response succeeds immediately on automatic retry with gemini-3.5-flash-lite
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "id": "v1_retry_ok",
                  "status": "completed",
                  "steps": [
                    {
                      "type": "model_output",
                      "content": [
                        {
                          "type": "text",
                          "text": "{\"identifiedTitle\":\"Stranger Things\",\"contentType\":\"TV_SHOW\",\"detectionSource\":\"METADATA\",\"momentLabel\":\"At 34:18\",\"headline\":\"Practical Upside Down Spores\",\"insight\":\"The floating Upside Down particles in this sequence were real dandelion fluff and synthetic ash blown across the set.\",\"category\":\"BEHIND_THE_SCENES\",\"confidence\":0.92,\"spoilerSafe\":true}"
                        }
                      ]
                    }
                  ]
                }
                """.trimIndent()
            )
        )

        val result = fastClient.identifyAndGenerateInsight(
            apiKey = "AIzaSyTestKey1234567890",
            modelId = "gemini-helium",
            videoContext = VideoContext(title = "Stranger Things S4E7", sourceAppLabel = "Netflix"),
            spoilerFree = true,
            exactPositionMs = (34 * 60 + 18) * 1_000L
        )

        assertTrue("Expected retry fallback to succeed", result.isSuccess)
        assertEquals("At 34:18", result.getOrThrow().momentLabel)

        val firstReq = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals("gemini-helium", firstReq["model"]?.jsonPrimitive?.content)
        assertEquals("low", firstReq["generation_config"]!!.jsonObject["thinking_level"]?.jsonPrimitive?.content)

        val retryReq = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals("gemini-3.5-flash-lite", retryReq["model"]?.jsonPrimitive?.content)
        assertEquals("minimal", retryReq["generation_config"]!!.jsonObject["thinking_level"]?.jsonPrimitive?.content)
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
