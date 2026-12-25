package com.eurekatv.app.ai

import com.eurekatv.app.detection.PlaybackPositionCalculator
import com.eurekatv.app.model.GeminiModelOption
import com.eurekatv.app.model.VideoContext
import com.eurekatv.app.model.VideoInsight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class GeminiInsightClient(
    private val endpointUrl: String = DEFAULT_INTERACTIONS_ENDPOINT,
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun identifyAndGenerateInsight(
        apiKey: String,
        modelId: String,
        videoContext: VideoContext,
        spoilerFree: Boolean,
        previousInsights: List<String> = emptyList(),
        exactPositionMs: Long = videoContext.playbackPositionMs
    ): Result<VideoInsight> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API key is empty"))
        }

        val primaryResult = executeOnce(
            apiKey = apiKey,
            modelId = modelId,
            videoContext = videoContext,
            spoilerFree = spoilerFree,
            previousInsights = previousInsights,
            exactPositionMs = exactPositionMs
        )

        // If the primary model timed out and wasn't already Flash-Lite, retry once with Flash-Lite (minimal thinking)
        val primaryError = primaryResult.exceptionOrNull()
        val isTimeout = primaryError is SocketTimeoutException || primaryError is InterruptedIOException
        val fastModelId = GeminiModelOption.GEMINI_FLASH_LITE.modelId
        if (isTimeout && modelId != fastModelId) {
            return@withContext executeOnce(
                apiKey = apiKey,
                modelId = fastModelId,
                videoContext = videoContext,
                spoilerFree = spoilerFree,
                previousInsights = previousInsights,
                exactPositionMs = exactPositionMs
            )
        }

        primaryResult
    }

    private fun executeOnce(
        apiKey: String,
        modelId: String,
        videoContext: VideoContext,
        spoilerFree: Boolean,
        previousInsights: List<String>,
        exactPositionMs: Long
    ): Result<VideoInsight> {
        val payload = buildInteractionRequest(
            modelId = modelId,
            videoContext = videoContext,
            spoilerFree = spoilerFree,
            previousInsights = previousInsights,
            exactPositionMs = exactPositionMs
        )

        val request = Request.Builder()
            .url(endpointUrl)
            .addHeader("x-goog-api-key", apiKey.trim())
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errorMsg = extractApiError(rawBody) ?: "HTTP ${response.code}"
                    return Result.failure(IOException("Gemini API error: $errorMsg"))
                }

                val parsed = parseInteractionResponse(
                    rawBody = rawBody,
                    sourceAppLabel = videoContext.sourceAppLabel,
                    fallbackMomentLabel = PlaybackPositionCalculator.formatTimestamp(exactPositionMs)
                        .takeIf { it.isNotBlank() }
                        ?.let { "At $it" }
                        .orEmpty()
                )
                Result.success(parsed)
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(
                SocketTimeoutException(
                    "Timed out waiting for Gemini ($modelId). Check TV Wi-Fi or switch to Gemini 3.5 Flash-Lite in Settings."
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun buildInteractionRequest(
        modelId: String,
        videoContext: VideoContext,
        spoilerFree: Boolean,
        previousInsights: List<String>,
        exactPositionMs: Long = videoContext.playbackPositionMs
    ): JsonObject {
        val imageBase64 = videoContext.capturedFrameJpegBase64 ?: videoContext.artworkJpegBase64
        val imageSourceLabel = when {
            !videoContext.capturedFrameJpegBase64.isNullOrBlank() -> "live TV video frame (may include pause HUD / title / timestamp)"
            !videoContext.artworkJpegBase64.isNullOrBlank() -> "media poster/thumbnail artwork"
            else -> null
        }

        val inputArray = buildJsonArray {
            if (!imageBase64.isNullOrBlank()) {
                add(
                    buildJsonObject {
                        put("type", "image")
                        put("mime_type", "image/jpeg")
                        put("data", imageBase64)
                    }
                )
            }
            add(
                buildJsonObject {
                    put("type", "text")
                    put(
                        "text",
                        buildUserPrompt(
                            videoContext = videoContext,
                            imageSourceLabel = imageSourceLabel,
                            spoilerFree = spoilerFree,
                            previousInsights = previousInsights,
                            exactPositionMs = exactPositionMs
                        )
                    )
                }
            )
        }

        // Explicitly lower thinking_level so TV overlay insights return in ~1.5-4s instead of timing out
        val thinkingLevel = if (modelId.contains("flash-lite", ignoreCase = true)) {
            "minimal"
        } else {
            "low"
        }

        return buildJsonObject {
            put("model", modelId)
            put("store", false)
            put("system_instruction", buildSystemInstruction(spoilerFree))
            put(
                "generation_config",
                buildJsonObject {
                    put("thinking_level", thinkingLevel)
                }
            )
            put("input", inputArray)
            put("response_format", buildStructuredResponseFormat())
        }
    }

    internal fun parseInteractionResponse(
        rawBody: String,
        sourceAppLabel: String,
        fallbackMomentLabel: String = ""
    ): VideoInsight {
        val root = json.parseToJsonElement(rawBody).jsonObject
        val status = root["status"]?.jsonPrimitive?.content.orEmpty()
        if (status == "failed" || status == "cancelled") {
            throw IOException("Interaction ended with status: $status")
        }

        val steps = root["steps"]?.jsonArray
            ?: throw IOException("Gemini response missing steps array")

        val outputText = extractTrailingModelText(steps)
            ?: throw IOException("Gemini response contained no model_output text")

        val cleanedJson = stripCodeFences(outputText)
        val wire = json.decodeFromString(InsightWireResponse.serializer(), cleanedJson)

        return VideoInsight(
            identifiedTitle = wire.identifiedTitle.ifBlank { "Active Video" },
            contentType = wire.contentType.ifBlank { "VIDEO" }.uppercase(),
            detectionSource = wire.detectionSource.ifBlank { "METADATA" }.uppercase(),
            momentLabel = wire.momentLabel.ifBlank { fallbackMomentLabel }.trim(),
            headline = wire.headline.ifBlank { "Behind the Scene" },
            insight = wire.insight.trim(),
            category = wire.category.ifBlank { "FUN_FACT" }.uppercase(),
            confidence = wire.confidence.coerceIn(0.0, 1.0),
            spoilerSafe = wire.spoilerSafe,
            sourceAppLabel = sourceAppLabel,
            timestampMs = System.currentTimeMillis()
        )
    }

    private fun extractTrailingModelText(steps: JsonArray): String? {
        val textParts = mutableListOf<String>()
        for (i in steps.lastIndex downTo 0) {
            val step = steps[i].jsonObject
            val stepType = step["type"]?.jsonPrimitive?.content
            if (stepType == "model_output") {
                val contentItems = step["content"]?.jsonArray.orEmpty()
                val stepText = buildString {
                    for (item in contentItems) {
                        val obj = item.jsonObject
                        if (obj["type"]?.jsonPrimitive?.content == "text") {
                            append(obj["text"]?.jsonPrimitive?.content.orEmpty())
                        }
                    }
                }
                if (stepText.isNotEmpty()) {
                    textParts.add(0, stepText)
                }
            } else if (textParts.isNotEmpty()) {
                break
            }
        }
        return textParts.joinToString("").takeIf { it.isNotBlank() }
    }

    private fun stripCodeFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val lines = trimmed.lines()
        if (lines.size <= 2) return trimmed
        return lines.drop(1).dropLastWhile { it.trim().startsWith("```") }.joinToString("\n").trim()
    }

    private fun extractApiError(rawBody: String): String? {
        if (rawBody.isBlank()) return null
        return try {
            val obj = json.parseToJsonElement(rawBody).jsonObject
            obj["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
        } catch (_: Exception) {
            rawBody.take(180)
        }
    }

    private fun buildSystemInstruction(spoilerFree: Boolean): String = buildString {
        append(
            "You are EurekaTV, a snappy, witty Google TV companion overlay. " +
                "Identify what is currently playing using the provided metadata, exact playback timestamp, and/or screen frame, " +
                "and deliver ONE genuinely fascinating, accurate insight or fun fact anchored specifically to the CURRENT MOMENT " +
                "in the movie, episode, or video! "
        )
        append(
            "When an exact playback timestamp (and/or percent through runtime) is provided, determine which scene, sequence, " +
                "act, song cue, filming location, prop, or character beat occurs at or right around that timestamp—and tailor your " +
                "insight specifically to THAT moment instead of generic whole-movie trivia. "
        )
        append(
            "If an attached screen frame shows on-screen pause HUD text (title, episode, or timecode) or visible actors/landmarks, " +
                "read and use it directly. Keep the headline under 7 words and the insight concise (1-2 crisp sentences, max 220 characters) " +
                "for effortless 10-foot couch reading. "
        )
        if (spoilerFree) {
            append(
                "SPOILER-FREE MODE IS ON: You may reference what is happening UP TO the current timestamp, " +
                    "but NEVER reveal plot twists, endings, character deaths, or events that occur AFTER the current timestamp. "
            )
        }
        append("Return valid JSON strictly matching the schema.")
    }

    private fun buildUserPrompt(
        videoContext: VideoContext,
        imageSourceLabel: String?,
        spoilerFree: Boolean,
        previousInsights: List<String>,
        exactPositionMs: Long
    ): String = buildString {
        appendLine("Identify the video currently playing on Google TV and generate one moment-specific insight/fun fact.")
        if (imageSourceLabel != null) {
            appendLine("- Visual attached: $imageSourceLabel")
        } else if (videoContext.captureBlockedByDrm) {
            appendLine("- Visual note: Video surface is DRM-protected (FLAG_SECURE), so rely on the metadata and exact timestamp below.")
        } else {
            appendLine("- Visual attached: none (metadata + timestamp mode)")
        }
        if (videoContext.sourceAppLabel.isNotBlank()) {
            appendLine("- Streaming app: ${videoContext.sourceAppLabel}")
        }
        if (videoContext.title.isNotBlank()) {
            appendLine("- Title: ${videoContext.title}")
        }
        if (videoContext.subtitle.isNotBlank()) {
            appendLine("- Subtitle / Episode: ${videoContext.subtitle}")
        }
        if (videoContext.artistOrChannel.isNotBlank()) {
            appendLine("- Creator / Channel / Artist: ${videoContext.artistOrChannel}")
        }
        if (videoContext.description.isNotBlank()) {
            appendLine("- Description: ${videoContext.description.take(400)}")
        }
        val momentSummary = PlaybackPositionCalculator.formatMomentSummary(
            positionMs = exactPositionMs,
            durationMs = videoContext.durationMs
        )
        if (momentSummary.isNotBlank()) {
            appendLine("- EXACT CURRENT TIME IN VIDEO: $momentSummary — focus your insight specifically on the scene/moment right around this timestamp!")
        }
        appendLine("- Playback state: ${if (videoContext.isPlaying) "Playing" else "Paused"}")
        appendLine("- Spoiler-free required (no events after current timestamp): $spoilerFree")
        if (previousInsights.isNotEmpty()) {
            appendLine("- Already shown facts (DO NOT repeat these; provide a completely different angle):")
            previousInsights.takeLast(6).forEach { prior ->
                appendLine("  * $prior")
            }
        }
    }

    private fun buildStructuredResponseFormat(): JsonObject = buildJsonObject {
        put("type", "text")
        put("mime_type", "application/json")
        put(
            "schema",
            buildJsonObject {
                put("type", "object")
                put(
                    "properties",
                    buildJsonObject {
                        put("identifiedTitle", buildJsonObject { put("type", "string") })
                        put(
                            "contentType",
                            buildJsonObject {
                                put("type", "string")
                                put(
                                    "enum",
                                    JsonArray(
                                        listOf(
                                            "MOVIE",
                                            "TV_SHOW",
                                            "YOUTUBE",
                                            "DOCUMENTARY",
                                            "SPORTS",
                                            "MUSIC_VIDEO",
                                            "ANIME",
                                            "GAMING",
                                            "VIDEO"
                                        ).map(::JsonPrimitive)
                                    )
                                )
                            }
                        )
                        put(
                            "detectionSource",
                            buildJsonObject {
                                put("type", "string")
                                put(
                                    "enum",
                                    JsonArray(
                                        listOf(
                                            "VISUAL_AND_METADATA",
                                            "METADATA",
                                            "VISUAL"
                                        ).map(::JsonPrimitive)
                                    )
                                )
                            }
                        )
                        put(
                            "momentLabel",
                            buildJsonObject {
                                put("type", "string")
                                put("description", "Short timestamp & scene anchor like 'At 42:15 · Bathhouse Bridge'")
                            }
                        )
                        put("headline", buildJsonObject { put("type", "string") })
                        put("insight", buildJsonObject { put("type", "string") })
                        put(
                            "category",
                            buildJsonObject {
                                put("type", "string")
                                put(
                                    "enum",
                                    JsonArray(
                                        listOf(
                                            "BEHIND_THE_SCENES",
                                            "EASTER_EGG",
                                            "CAST_TRIVIA",
                                            "FILMING_LOCATION",
                                            "SCIENCE_FACT",
                                            "FUN_FACT",
                                            "CULTURAL_IMPACT"
                                        ).map(::JsonPrimitive)
                                    )
                                )
                            }
                        )
                        put("confidence", buildJsonObject { put("type", "number") })
                        put("spoilerSafe", buildJsonObject { put("type", "boolean") })
                    }
                )
                put(
                    "required",
                    JsonArray(
                        listOf(
                            "identifiedTitle",
                            "contentType",
                            "detectionSource",
                            "momentLabel",
                            "headline",
                            "insight",
                            "category",
                            "confidence",
                            "spoilerSafe"
                        ).map(::JsonPrimitive)
                    )
                )
            }
        )
    }

    @Serializable
    private data class InsightWireResponse(
        val identifiedTitle: String = "",
        val contentType: String = "VIDEO",
        val detectionSource: String = "METADATA",
        val momentLabel: String = "",
        val headline: String = "",
        val insight: String = "",
        val category: String = "FUN_FACT",
        val confidence: Double = 0.85,
        val spoilerSafe: Boolean = true
    )

    companion object {
        const val DEFAULT_INTERACTIONS_ENDPOINT =
            "https://generativelanguage.googleapis.com/v1/interactions"

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .callTimeout(65, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
