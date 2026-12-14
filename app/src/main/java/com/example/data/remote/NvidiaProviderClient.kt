package com.example.data.remote

import com.example.data.model.AiProviderSettings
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

class NvidiaProviderClient(
    private val httpClient: OkHttpClient = HttpClientProvider.client,
    private val baseUrl: String = AiProviderSettings.NVIDIA_ENDPOINT_URL
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val chatCompletionsUrl: String
        get() = "${baseUrl.trimEnd('/')}/chat/completions"

    suspend fun testConnection(apiKey: String, modelName: String): AiConnectionTestResult =
        withContext(Dispatchers.IO) {
            val cleanKey = AiFoodJsonParser.sanitizeApiKey(apiKey)
            val cleanModel = modelName.trim()
            if (cleanKey.isEmpty()) {
                return@withContext AiConnectionTestResult.Failed(
                    AiProviderError(AiProviderType.NVIDIA, AiProviderError.Kind.MISSING_KEY)
                )
            }
            if (cleanModel.isEmpty()) {
                return@withContext AiConnectionTestResult.Failed(
                    AiProviderError(AiProviderType.NVIDIA, AiProviderError.Kind.UNSUPPORTED_MODEL)
                )
            }

            val (probeMime, probeB64) = AiFoodJsonParser.createProbeJpegBase64()

            try {
                // Attempt 1: Standard NIM multimodal OpenAI payload (no brittle extra kwargs, NIM-friendly sampling)
                val primaryPayload = buildTestPayload(
                    model = cleanModel,
                    includeImage = true,
                    mimeType = probeMime,
                    imageBase64 = probeB64,
                    minimal = false
                )
                var response = executeChatCompletion(cleanKey, primaryPayload)

                // Attempt 2: Minimal multimodal payload without optional sampling parameters if rejected with 400/422
                if (!response.isSuccessful && (response.code == 400 || response.code == 422)) {
                    val minimalImagePayload = buildTestPayload(
                        model = cleanModel,
                        includeImage = true,
                        mimeType = probeMime,
                        imageBase64 = probeB64,
                        minimal = true
                    )
                    val retryResp = executeChatCompletion(cleanKey, minimalImagePayload)
                    if (retryResp.isSuccessful || (retryResp.code != 400 && retryResp.code != 422)) {
                        response = retryResp
                    }
                }

                if (response.isSuccessful) {
                    val hasChoices = runCatching {
                        val obj = JSONObject(response.body)
                        (obj.optJSONArray("choices")?.length() ?: 0) > 0 || obj.has("id")
                    }.getOrDefault(false)
                    if (hasChoices) {
                        return@withContext AiConnectionTestResult.Verified(
                            provider = AiProviderType.NVIDIA,
                            modelName = cleanModel,
                            multimodalVerified = true
                        )
                    }
                    return@withContext AiConnectionTestResult.Failed(
                        AiProviderError(
                            provider = AiProviderType.NVIDIA,
                            kind = AiProviderError.Kind.INVALID_AI_RESPONSE,
                            httpCode = response.code,
                            detail = "Model returned no completion choices."
                        )
                    )
                }

                // Attempt 3: Check if text-only works when multimodal 400/422 failed to distinguish vision vs auth/model error
                if (response.code == 400 || response.code == 422) {
                    val textPayload = buildTestPayload(
                        model = cleanModel,
                        includeImage = false,
                        mimeType = probeMime,
                        imageBase64 = probeB64,
                        minimal = true
                    )
                    val textResp = executeChatCompletion(cleanKey, textPayload)
                    if (textResp.isSuccessful) {
                        val imageError = mapHttpError(response.code, response.body)
                        return@withContext AiConnectionTestResult.Failed(
                            imageError.copy(kind = AiProviderError.Kind.IMAGE_NOT_SUPPORTED)
                        )
                    }
                }

                AiConnectionTestResult.Failed(mapHttpError(response.code, response.body))
            } catch (e: IOException) {
                AiConnectionTestResult.Failed(
                    AiProviderError(
                        provider = AiProviderType.NVIDIA,
                        kind = AiProviderError.Kind.NETWORK_ERROR,
                        detail = e.localizedMessage.orEmpty()
                    )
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
        val cleanModel = modelName.trim()
        if (cleanKey.isEmpty()) {
            return@withContext AiCallOutcome.Failure(
                AiProviderError(AiProviderType.NVIDIA, AiProviderError.Kind.MISSING_KEY)
            )
        }

        val prompt = AiFoodJsonParser.buildNutritionPrompt(
            description = description,
            hasImage = !imageBase64Jpeg.isNullOrBlank(),
            clarificationNote = clarificationNote,
            languageLabel = languageLabel
        )
        val disableThinking = isNemotronModel(cleanModel)

        try {
            val payload = buildAnalysisPayload(
                model = cleanModel,
                prompt = prompt,
                imageBase64Jpeg = imageBase64Jpeg,
                disableThinking = disableThinking,
                minimal = false
            )
            var response = executeChatCompletion(cleanKey, payload)

            // Retry without chat_template_kwargs on any 400/422 rejection
            if (!response.isSuccessful && disableThinking && (response.code == 400 || response.code == 422)) {
                val retryPayload = buildAnalysisPayload(
                    model = cleanModel,
                    prompt = prompt,
                    imageBase64Jpeg = imageBase64Jpeg,
                    disableThinking = false,
                    minimal = false
                )
                response = executeChatCompletion(cleanKey, retryPayload)
            }

            // Final minimal payload retry on 400/422 (omits optional sampling kwargs)
            if (!response.isSuccessful && (response.code == 400 || response.code == 422)) {
                val minimalPayload = buildAnalysisPayload(
                    model = cleanModel,
                    prompt = prompt,
                    imageBase64Jpeg = imageBase64Jpeg,
                    disableThinking = false,
                    minimal = true
                )
                response = executeChatCompletion(cleanKey, minimalPayload)
            }

            if (!response.isSuccessful) {
                return@withContext AiCallOutcome.Failure(mapHttpError(response.code, response.body))
            }

            val messageText = extractMessageContent(response.body)
            if (messageText.isNullOrBlank()) {
                return@withContext AiCallOutcome.Failure(
                    AiProviderError(
                        provider = AiProviderType.NVIDIA,
                        kind = AiProviderError.Kind.INVALID_AI_RESPONSE,
                        httpCode = response.code,
                        detail = "Empty response from NVIDIA model."
                    )
                )
            }
            val parsed = AiFoodJsonParser.parseFoodAnalysis(
                rawText = messageText,
                provider = AiProviderType.NVIDIA,
                modelName = cleanModel
            ) ?: return@withContext AiCallOutcome.Failure(
                AiProviderError(
                    provider = AiProviderType.NVIDIA,
                    kind = AiProviderError.Kind.INVALID_AI_RESPONSE,
                    httpCode = response.code,
                    detail = "Could not parse structured nutrition JSON."
                )
            )
            AiCallOutcome.Success(parsed)
        } catch (e: IOException) {
            AiCallOutcome.Failure(
                AiProviderError(
                    provider = AiProviderType.NVIDIA,
                    kind = AiProviderError.Kind.NETWORK_ERROR,
                    detail = e.localizedMessage.orEmpty()
                )
            )
        }
    }

    private fun buildTestPayload(
        model: String,
        includeImage: Boolean,
        mimeType: String,
        imageBase64: String,
        minimal: Boolean
    ): JSONObject {
        val content: Any = if (includeImage) {
            JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "text")
                    put("text", "Reply with OK.")
                })
                put(JSONObject().apply {
                    put("type", "image_url")
                    put("image_url", JSONObject().apply {
                        put("url", "data:$mimeType;base64,$imageBase64")
                    })
                })
            }
        } else {
            "Reply with OK."
        }
        return JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", content)
                })
            })
            put("max_tokens", 512)
            if (!minimal) {
                put("temperature", 0.6)
                put("top_p", 0.95)
                put("stream", false)
            }
        }
    }

    private fun buildAnalysisPayload(
        model: String,
        prompt: String,
        imageBase64Jpeg: String?,
        disableThinking: Boolean,
        minimal: Boolean
    ): JSONObject {
        val contentField: Any = if (!imageBase64Jpeg.isNullOrBlank()) {
            JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "text")
                    put("text", prompt)
                })
                put(JSONObject().apply {
                    put("type", "image_url")
                    put("image_url", JSONObject().apply {
                        put("url", "data:image/jpeg;base64,$imageBase64Jpeg")
                    })
                })
            }
        } else {
            prompt
        }

        return JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", contentField)
                })
            })
            put("max_tokens", 4096)
            if (!minimal) {
                put("temperature", 0.2)
                put("top_p", 0.95)
                put("stream", false)
            }
            if (disableThinking && !minimal) {
                put("chat_template_kwargs", JSONObject().put("enable_thinking", false))
            }
        }
    }

    private data class RawHttpResponse(
        val code: Int,
        val isSuccessful: Boolean,
        val body: String
    )

    private fun executeChatCompletion(apiKey: String, payload: JSONObject): RawHttpResponse {
        val req = Request.Builder()
            .url(chatCompletionsUrl)
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        return httpClient.newCall(req).execute().use { resp ->
            RawHttpResponse(
                code = resp.code,
                isSuccessful = resp.isSuccessful,
                body = resp.body?.string().orEmpty()
            )
        }
    }

    private fun isNemotronModel(model: String): Boolean =
        model.contains("nemotron", ignoreCase = true)

    internal fun extractMessageContent(rawJson: String): String? {
        return runCatching {
            val root = JSONObject(rawJson)
            val choices = root.optJSONArray("choices") ?: return null
            val first = choices.optJSONObject(0) ?: return null
            val msg = first.optJSONObject("message") ?: return null

            val rawContent = if (msg.has("content") && !msg.isNull("content")) msg.get("content") else null
            val textFromContent = when (rawContent) {
                is String -> rawContent.trim()
                is JSONArray -> buildString {
                    for (i in 0 until rawContent.length()) {
                        val part = rawContent.opt(i)
                        when (part) {
                            is String -> append(part)
                            is JSONObject -> {
                                val t = AiFoodJsonParser.safeOptString(part, "text")
                                if (t.isNotEmpty()) append(t)
                            }
                        }
                    }
                }.trim()
                else -> ""
            }
            val reasoning = AiFoodJsonParser.safeOptString(msg, "reasoning_content")

            when {
                textFromContent.isNotEmpty() && AiFoodJsonParser.extractJsonObject(textFromContent) != null ->
                    textFromContent
                reasoning.isNotEmpty() && AiFoodJsonParser.extractJsonObject(reasoning) != null ->
                    reasoning
                textFromContent.isNotEmpty() -> textFromContent
                else -> reasoning.ifBlank { null }
            }
        }.getOrNull()
    }

    internal fun mapHttpError(code: Int, body: String): AiProviderError {
        val extracted = runCatching {
            val obj = JSONObject(body)
            val errObj = obj.optJSONObject("error")
            listOfNotNull(
                errObj?.let { AiFoodJsonParser.safeOptString(it, "message") }?.takeIf { it.isNotBlank() },
                AiFoodJsonParser.safeOptString(obj, "detail").takeIf { it.isNotBlank() },
                AiFoodJsonParser.safeOptString(obj, "message").takeIf { it.isNotBlank() },
                AiFoodJsonParser.safeOptString(obj, "title").takeIf { it.isNotBlank() }
            ).firstOrNull()
        }.getOrNull()

        val message = (extracted ?: body.trim()).replace(Regex("\\s+"), " ").trim()
        val lower = message.lowercase()
        val kind = when {
            code == 401 || code == 403 || lower.contains("unauthorized") || lower.contains("invalid api key") ->
                AiProviderError.Kind.INVALID_KEY
            code == 404 || (lower.contains("model") && (lower.contains("not found") || lower.contains("does not exist"))) ->
                AiProviderError.Kind.UNSUPPORTED_MODEL
            (code == 400 || code == 422) && (
                lower.contains("image") ||
                    lower.contains("vision") ||
                    lower.contains("multimodal") ||
                    lower.contains("pixel") ||
                    lower.contains("media")
                ) -> AiProviderError.Kind.IMAGE_NOT_SUPPORTED
            (code == 400 || code == 422) && lower.contains("model") ->
                AiProviderError.Kind.UNSUPPORTED_MODEL
            code == 400 || code == 422 ->
                AiProviderError.Kind.INVALID_AI_RESPONSE
            code == 429 || code == 402 || lower.contains("quota") || lower.contains("credit") || lower.contains("rate") ->
                AiProviderError.Kind.QUOTA_EXHAUSTED
            code >= 500 ->
                AiProviderError.Kind.PROVIDER_UNAVAILABLE
            else ->
                AiProviderError.Kind.PROVIDER_UNAVAILABLE
        }
        val detail = if (message.isNotBlank()) "HTTP $code: $message" else "HTTP $code"
        return AiProviderError(
            provider = AiProviderType.NVIDIA,
            kind = kind,
            httpCode = code,
            detail = detail.take(320)
        )
    }
}
