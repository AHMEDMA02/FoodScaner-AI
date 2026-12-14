package com.example.data.remote

import com.example.data.model.AiProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class GeminiProviderClient(
    private val httpClient: OkHttpClient = HttpClientProvider.client,
    private val baseUrl: String = DEFAULT_BASE_URL
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val normalizedBaseUrl: String get() = baseUrl.trimEnd('/')

    suspend fun testConnection(apiKey: String, modelName: String): AiConnectionTestResult =
        withContext(Dispatchers.IO) {
            val cleanKey = AiFoodJsonParser.sanitizeApiKey(apiKey)
            val cleanModel = modelName.trim().removePrefix("models/")
            if (cleanKey.isEmpty()) {
                return@withContext AiConnectionTestResult.Failed(
                    AiProviderError(AiProviderType.GEMINI, AiProviderError.Kind.MISSING_KEY)
                )
            }
            if (cleanModel.isEmpty()) {
                return@withContext AiConnectionTestResult.Failed(
                    AiProviderError(AiProviderType.GEMINI, AiProviderError.Kind.UNSUPPORTED_MODEL)
                )
            }

            try {
                // Step 1: Verify API key and model accessibility via models endpoint
                val modelCheckReq = Request.Builder()
                    .url("$normalizedBaseUrl/models/$cleanModel")
                    .header("x-goog-api-key", cleanKey)
                    .get()
                    .build()

                httpClient.newCall(modelCheckReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val bodyStr = resp.body?.string().orEmpty()
                        return@withContext AiConnectionTestResult.Failed(
                            mapHttpError(resp.code, bodyStr)
                        )
                    }
                }

                // Step 2: Verify multimodal (text + image) input support via 128x128 probe
                val (probeMime, probeB64) = AiFoodJsonParser.createProbeJpegBase64()
                val disableThinking = cleanModel.contains("2.5")
                var resp = executeProbe(cleanKey, cleanModel, probeMime, probeB64, disableThinking)
                if (!resp.isSuccessful && disableThinking && resp.code == 400) {
                    resp = executeProbe(cleanKey, cleanModel, probeMime, probeB64, false)
                }

                if (!resp.isSuccessful) {
                    return@withContext AiConnectionTestResult.Failed(
                        mapHttpError(resp.code, resp.body)
                    )
                }
                AiConnectionTestResult.Verified(
                    provider = AiProviderType.GEMINI,
                    modelName = cleanModel,
                    multimodalVerified = true
                )
            } catch (e: IOException) {
                AiConnectionTestResult.Failed(
                    AiProviderError(
                        provider = AiProviderType.GEMINI,
                        kind = AiProviderError.Kind.NETWORK_ERROR,
                        detail = e.localizedMessage.orEmpty()
                    )
                )
            }
        }

    private fun executeProbe(
        cleanKey: String,
        cleanModel: String,
        probeMime: String,
        probeB64: String,
        disableThinking: Boolean
    ): RawResponse {
        val probeBody = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().put("text", "Reply with the word OK."))
                        put(JSONObject().apply {
                            put("inline_data", JSONObject().apply {
                                put("mime_type", probeMime)
                                put("data", probeB64)
                            })
                        })
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("maxOutputTokens", 256)
                put("temperature", 0.0)
                if (disableThinking) {
                    put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
                }
            })
        }

        val generateReq = Request.Builder()
            .url("$normalizedBaseUrl/models/$cleanModel:generateContent")
            .header("x-goog-api-key", cleanKey)
            .post(probeBody.toString().toRequestBody(jsonMediaType))
            .build()

        return httpClient.newCall(generateReq).execute().use { resp ->
            RawResponse(
                code = resp.code,
                isSuccessful = resp.isSuccessful,
                body = resp.body?.string().orEmpty()
            )
        }
    }

    suspend fun analyzeFood(
        apiKey: String,
        modelName: String,
        imageBase64Jpeg: String?,
        description: String?,
        clarificationNote: String?,
        languageLabel: String
    ): AiCallOutcome = withContext(Dispatchers.IO) {
        val cleanKey = AiFoodJsonParser.sanitizeApiKey(apiKey)
        val cleanModel = modelName.trim().removePrefix("models/")
        if (cleanKey.isEmpty()) {
            return@withContext AiCallOutcome.Failure(
                AiProviderError(AiProviderType.GEMINI, AiProviderError.Kind.MISSING_KEY)
            )
        }

        val prompt = AiFoodJsonParser.buildNutritionPrompt(
            description = description,
            hasImage = !imageBase64Jpeg.isNullOrBlank(),
            clarificationNote = clarificationNote,
            languageLabel = languageLabel
        )
        val is25Model = cleanModel.contains("2.5")

        try {
            // Attempt 1: Full structured schema + bounded/zero thinking budget for Gemini 2.5 Flash
            var response = executeGenerateContent(
                cleanKey = cleanKey,
                cleanModel = cleanModel,
                prompt = prompt,
                imageBase64Jpeg = imageBase64Jpeg,
                useJsonSchema = true,
                useJsonMimeType = true,
                disableThinking = is25Model
            )

            // Attempt 2: Retry without thinkingConfig if model (e.g. 2.5 Pro) rejects thinkingBudget = 0
            if (!response.isSuccessful && response.code == 400 && is25Model) {
                response = executeGenerateContent(
                    cleanKey = cleanKey,
                    cleanModel = cleanModel,
                    prompt = prompt,
                    imageBase64Jpeg = imageBase64Jpeg,
                    useJsonSchema = true,
                    useJsonMimeType = true,
                    disableThinking = false
                )
            }

            // Attempt 3: Retry with JSON MIME type only (without strict responseSchema)
            if (!response.isSuccessful && response.code == 400) {
                response = executeGenerateContent(
                    cleanKey = cleanKey,
                    cleanModel = cleanModel,
                    prompt = prompt,
                    imageBase64Jpeg = imageBase64Jpeg,
                    useJsonSchema = false,
                    useJsonMimeType = true,
                    disableThinking = false
                )
            }

            // Attempt 4: Plain prompt mode without JSON mode config
            if (!response.isSuccessful && response.code == 400) {
                response = executeGenerateContent(
                    cleanKey = cleanKey,
                    cleanModel = cleanModel,
                    prompt = prompt,
                    imageBase64Jpeg = imageBase64Jpeg,
                    useJsonSchema = false,
                    useJsonMimeType = false,
                    disableThinking = false
                )
            }

            if (!response.isSuccessful) {
                return@withContext AiCallOutcome.Failure(mapHttpError(response.code, response.body))
            }

            val extraction = extractCandidateText(response.body)
            val text = extraction.text
            if (text.isNullOrBlank()) {
                return@withContext AiCallOutcome.Failure(
                    AiProviderError(
                        provider = AiProviderType.GEMINI,
                        kind = AiProviderError.Kind.INVALID_AI_RESPONSE,
                        httpCode = response.code,
                        detail = extraction.diagnostic ?: "Empty response from Gemini."
                    )
                )
            }
            val parsed = AiFoodJsonParser.parseFoodAnalysis(text, AiProviderType.GEMINI, cleanModel)
                ?: return@withContext AiCallOutcome.Failure(
                    AiProviderError(
                        provider = AiProviderType.GEMINI,
                        kind = AiProviderError.Kind.INVALID_AI_RESPONSE,
                        httpCode = response.code,
                        detail = "Could not parse structured nutrition JSON."
                    )
                )
            AiCallOutcome.Success(parsed)
        } catch (e: IOException) {
            AiCallOutcome.Failure(
                AiProviderError(
                    provider = AiProviderType.GEMINI,
                    kind = AiProviderError.Kind.NETWORK_ERROR,
                    detail = e.localizedMessage.orEmpty()
                )
            )
        }
    }

    private data class RawResponse(val code: Int, val isSuccessful: Boolean, val body: String)

    private fun executeGenerateContent(
        cleanKey: String,
        cleanModel: String,
        prompt: String,
        imageBase64Jpeg: String?,
        useJsonSchema: Boolean,
        useJsonMimeType: Boolean,
        disableThinking: Boolean
    ): RawResponse {
        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            if (!imageBase64Jpeg.isNullOrBlank()) {
                put(JSONObject().apply {
                    put("inline_data", JSONObject().apply {
                        put("mime_type", "image/jpeg")
                        put("data", imageBase64Jpeg)
                    })
                })
            }
        }

        val genConfig = JSONObject().apply {
            put("temperature", 0.2)
            put("maxOutputTokens", 8192)
            if (disableThinking) {
                put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            }
            if (useJsonMimeType) {
                put("responseMimeType", "application/json")
                if (useJsonSchema) {
                    put("responseSchema", buildResponseSchema())
                }
            }
        }

        val payload = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().put("parts", parts))
            })
            put("generationConfig", genConfig)
        }

        val req = Request.Builder()
            .url("$normalizedBaseUrl/models/$cleanModel:generateContent")
            .header("x-goog-api-key", cleanKey)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        return httpClient.newCall(req).execute().use { resp ->
            RawResponse(
                code = resp.code,
                isSuccessful = resp.isSuccessful,
                body = resp.body?.string().orEmpty()
            )
        }
    }

    internal data class CandidateExtraction(
        val text: String?,
        val diagnostic: String?
    )

    internal fun extractCandidateText(rawJson: String): CandidateExtraction {
        return runCatching {
            val root = JSONObject(rawJson)
            val blockReason = root.optJSONObject("promptFeedback")
                ?.let { AiFoodJsonParser.safeOptString(it, "blockReason") }
                ?.takeIf { it.isNotBlank() }

            val candidates = root.optJSONArray("candidates")
            val first = candidates?.optJSONObject(0)
            if (first == null) {
                return@runCatching CandidateExtraction(
                    text = null,
                    diagnostic = blockReason?.let { "Blocked by Gemini ($it)" }
                )
            }
            val finishReason = AiFoodJsonParser.safeOptString(first, "finishReason")
            val content = first.optJSONObject("content")
            val parts = content?.optJSONArray("parts")
            val sb = StringBuilder()
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    if (part.optBoolean("thought", false)) continue
                    val piece = AiFoodJsonParser.safeOptString(part, "text")
                    if (piece.isNotEmpty()) {
                        sb.append(piece)
                    }
                }
            }
            val resultText = sb.toString().trim().takeIf { it.isNotEmpty() }
            val diag = if (resultText == null) {
                when {
                    blockReason != null -> "Blocked by Gemini ($blockReason)"
                    finishReason.isNotBlank() -> "Gemini finished with $finishReason"
                    else -> null
                }
            } else null
            CandidateExtraction(resultText, diag)
        }.getOrElse {
            CandidateExtraction(null, "Malformed Gemini response envelope.")
        }
    }

    private fun buildResponseSchema(): JSONObject {
        val itemProps = JSONObject().apply {
            put("name", JSONObject().put("type", "STRING"))
            put("ingredients", JSONObject().put("type", "STRING"))
            put("cooking_method", JSONObject().put("type", "STRING"))
            put("quantity_grams", JSONObject().put("type", "NUMBER"))
            put("calories", JSONObject().put("type", "NUMBER"))
            put("protein_g", JSONObject().put("type", "NUMBER"))
            put("carbs_g", JSONObject().put("type", "NUMBER"))
            put("fat_g", JSONObject().put("type", "NUMBER"))
            put("saturated_fat_g", JSONObject().put("type", "NUMBER"))
            put("fiber_g", JSONObject().put("type", "NUMBER"))
            put("sugar_g", JSONObject().put("type", "NUMBER"))
            put("sodium_mg", JSONObject().put("type", "NUMBER"))
        }
        val itemSchema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", itemProps)
            put(
                "required",
                JSONArray(
                    listOf(
                        "name",
                        "quantity_grams",
                        "calories",
                        "protein_g",
                        "carbs_g",
                        "fat_g",
                        "saturated_fat_g",
                        "fiber_g",
                        "sugar_g",
                        "sodium_mg"
                    )
                )
            )
        }
        return JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("meal_title", JSONObject().put("type", "STRING"))
                put("needs_clarification", JSONObject().put("type", "BOOLEAN"))
                put("clarification_question", JSONObject().put("type", "STRING"))
                put("analysis_notes", JSONObject().put("type", "STRING"))
                put("items", JSONObject().apply {
                    put("type", "ARRAY")
                    put("items", itemSchema)
                })
            })
            put("required", JSONArray(listOf("meal_title", "needs_clarification", "items")))
        }
    }

    private fun mapHttpError(code: Int, body: String): AiProviderError {
        val message = runCatching {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.let { AiFoodJsonParser.safeOptString(it, "message") }.orEmpty()
        }.getOrDefault("")
        val lower = message.lowercase()
        val kind = when {
            code == 401 || code == 403 || lower.contains("api key") || lower.contains("permission") ->
                AiProviderError.Kind.INVALID_KEY
            code == 404 || lower.contains("not found") || lower.contains("unsupported") ->
                AiProviderError.Kind.UNSUPPORTED_MODEL
            code == 400 && (lower.contains("image") || lower.contains("modality") || lower.contains("multimodal")) ->
                AiProviderError.Kind.IMAGE_NOT_SUPPORTED
            code == 400 ->
                AiProviderError.Kind.UNSUPPORTED_MODEL
            code == 429 || lower.contains("quota") || lower.contains("rate limit") ->
                AiProviderError.Kind.QUOTA_EXHAUSTED
            code >= 500 ->
                AiProviderError.Kind.PROVIDER_UNAVAILABLE
            else ->
                AiProviderError.Kind.PROVIDER_UNAVAILABLE
        }
        val detail = if (message.isNotBlank()) "HTTP $code: $message" else "HTTP $code"
        return AiProviderError(
            provider = AiProviderType.GEMINI,
            kind = kind,
            httpCode = code,
            detail = detail.take(320)
        )
    }

    companion object {
        private const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    }
}
