package com.example.data.remote

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import com.example.data.model.AiProviderType
import com.example.data.model.FoodAnalysisResult
import com.example.data.model.FoodItemModel
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

sealed class AiCallOutcome {
    data class Success(val result: FoodAnalysisResult) : AiCallOutcome()
    data class Failure(val error: AiProviderError) : AiCallOutcome()
}

sealed class AiConnectionTestResult {
    data class Verified(
        val provider: AiProviderType,
        val modelName: String,
        val multimodalVerified: Boolean
    ) : AiConnectionTestResult()

    data class Failed(val error: AiProviderError) : AiConnectionTestResult()
}

data class AiProviderError(
    val provider: AiProviderType?,
    val kind: Kind,
    val httpCode: Int? = null,
    val detail: String = ""
) {
    enum class Kind {
        NO_PROVIDER_CONFIGURED,
        MISSING_KEY,
        INVALID_KEY,
        UNSUPPORTED_MODEL,
        IMAGE_NOT_SUPPORTED,
        IMAGE_PROCESSING_FAILED,
        QUOTA_EXHAUSTED,
        NETWORK_ERROR,
        PROVIDER_UNAVAILABLE,
        INVALID_AI_RESPONSE
    }

    val isFallbackEligible: Boolean
        get() = kind == Kind.QUOTA_EXHAUSTED ||
            kind == Kind.PROVIDER_UNAVAILABLE ||
            kind == Kind.NETWORK_ERROR ||
            kind == Kind.UNSUPPORTED_MODEL ||
            kind == Kind.IMAGE_NOT_SUPPORTED
}

object AiFoodJsonParser {
    // Fallback 1x1 PNG if Bitmap encoding is unavailable in pure JVM tests.
    const val PROBE_1X1_PNG_BASE64 =
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg=="

    /**
     * Generates a valid 128x128 JPEG image encoded as Base64 for multimodal model probes.
     * Vision transformers on NIM/vLLM backends require images comfortably above minimum patch/tile sizes.
     */
    fun createProbeJpegBase64(): Pair<String, String> {
        return runCatching {
            val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.rgb(46, 125, 92))
            val out = ByteArrayOutputStream()
            val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            bitmap.recycle()
            if (ok && out.size() > 0) {
                "image/jpeg" to Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            } else {
                "image/png" to PROBE_1X1_PNG_BASE64
            }
        }.getOrElse {
            "image/png" to PROBE_1X1_PNG_BASE64
        }
    }

    fun sanitizeApiKey(raw: String): String = raw
        .replace("\r", "")
        .replace("\n", "")
        .trim()
        .removeSurrounding("\"")
        .removeSurrounding("'")
        .replace(Regex("^Bearer\\s+", RegexOption.IGNORE_CASE), "")
        .trim()

    fun buildNutritionPrompt(
        description: String?,
        hasImage: Boolean,
        clarificationNote: String?,
        languageLabel: String
    ): String {
        val hasArabicInput = !description.isNullOrBlank() &&
            description.any { it in '\u0600'..'\u06FF' }
        val effectiveLanguage = if (hasArabicInput) "Arabic" else languageLabel
        return buildString {
            appendLine("You are a precise culinary and nutritional estimation assistant supporting English, French, and Arabic (including North African/Algerian, Levantine, and Middle Eastern dishes).")
            appendLine("Write ALL human-readable fields (meal_title, item name, ingredients, cooking_method, analysis_notes, clarification_question) strictly in $effectiveLanguage.")
            appendLine("Return ONLY valid JSON matching the exact schema below:")
            appendLine("{")
            appendLine("  \"meal_title\": \"string\",")
            appendLine("  \"needs_clarification\": boolean,")
            appendLine("  \"clarification_question\": \"string\",")
            appendLine("  \"analysis_notes\": \"string\",")
            appendLine("  \"items\": [")
            appendLine("    {")
            appendLine("      \"name\": \"string\",")
            appendLine("      \"ingredients\": \"string\",")
            appendLine("      \"cooking_method\": \"string\",")
            appendLine("      \"quantity_grams\": number,")
            appendLine("      \"calories\": number,")
            appendLine("      \"protein_g\": number,")
            appendLine("      \"carbs_g\": number,")
            appendLine("      \"fat_g\": number,")
            appendLine("      \"saturated_fat_g\": number,")
            appendLine("      \"fiber_g\": number,")
            appendLine("      \"sugar_g\": number,")
            appendLine("      \"sodium_mg\": number")
            appendLine("    }")
            appendLine("  ]")
            appendLine("}")
            appendLine()
            appendLine("Rules:")
            appendLine("1. For mixed meals, separate each recognizable food component into its own entry in items (e.g. grilled chicken breast, cooked white rice, bread/kesra, olive oil drizzle, sauce).")
            appendLine("2. Estimate approximate portion weight in grams. Never claim exact weight from an image.")
            appendLine("3. If an image is blurry, too dark, obstructed, or ambiguous and you cannot reliably identify the food, set needs_clarification = true, explain briefly in clarification_question what details are needed, and do NOT invent hidden ingredients.")
            appendLine("4. All numeric nutrition fields must be realistic non-negative numbers for the estimated quantity_grams.")
            if (hasImage) {
                appendLine("5. Analyze the attached food photograph carefully, including visible cooking methods, sauces, and side items.")
            }
            if (!description.isNullOrBlank()) {
                appendLine("User food description: \"$description\"")
            }
            if (!clarificationNote.isNullOrBlank()) {
                appendLine("User clarification: \"$clarificationNote\"")
            }
        }
    }

    fun parseFoodAnalysis(
        rawText: String,
        provider: AiProviderType,
        modelName: String
    ): FoodAnalysisResult? {
        val cleaned = extractJsonObject(rawText) ?: return null
        return runCatching {
            val root = JSONObject(cleaned)
            val mealTitle = safeOptString(root, "meal_title")
            var needsClarification = root.optBoolean("needs_clarification", false)
            val clarificationQuestion = safeOptString(root, "clarification_question")
                .takeIf { it.isNotEmpty() }
            val analysisNotes = safeOptString(root, "analysis_notes")

            val itemsArray = root.optJSONArray("items") ?: JSONArray()
            val items = mutableListOf<FoodItemModel>()
            for (i in 0 until itemsArray.length()) {
                val obj = itemsArray.optJSONObject(i) ?: continue
                val name = safeOptString(obj, "name")
                if (name.isEmpty()) continue
                val grams = safeNonNegativeDouble(obj, "quantity_grams", 100.0)
                    .takeIf { it > 0.0 } ?: 100.0
                val kcal = safeNonNegativeDouble(obj, "calories", 0.0)
                val protein = safeNonNegativeDouble(obj, "protein_g", 0.0)
                val carbs = safeNonNegativeDouble(obj, "carbs_g", 0.0)
                val fat = safeNonNegativeDouble(obj, "fat_g", 0.0)
                val satFat = safeNonNegativeDouble(obj, "saturated_fat_g", 0.0)
                val fiber = safeNonNegativeDouble(obj, "fiber_g", 0.0)
                val sugar = safeNonNegativeDouble(obj, "sugar_g", 0.0)
                val sodium = safeNonNegativeDouble(obj, "sodium_mg", 0.0)
                val factorTo100g = 100.0 / grams

                items.add(
                    FoodItemModel(
                        name = name,
                        ingredients = safeOptString(obj, "ingredients"),
                        cookingMethod = safeOptString(obj, "cooking_method"),
                        quantityGrams = grams,
                        calories = kcal,
                        proteinG = protein,
                        carbsG = carbs,
                        fatG = fat,
                        saturatedFatG = satFat,
                        fiberG = fiber,
                        sugarG = sugar,
                        sodiumMg = sodium,
                        isVerifiedNutrition = false,
                        baseCaloriesPer100g = kcal * factorTo100g,
                        baseProteinPer100g = protein * factorTo100g,
                        baseCarbsPer100g = carbs * factorTo100g,
                        baseFatPer100g = fat * factorTo100g,
                        baseSatFatPer100g = satFat * factorTo100g,
                        baseFiberPer100g = fiber * factorTo100g,
                        baseSugarPer100g = sugar * factorTo100g,
                        baseSodiumMgPer100g = sodium * factorTo100g
                    )
                )
            }

            if (items.isEmpty() && !needsClarification) {
                if (clarificationQuestion != null || analysisNotes.isNotBlank()) {
                    needsClarification = true
                } else {
                    return null
                }
            }

            FoodAnalysisResult(
                mealTitle = mealTitle.ifBlank { items.firstOrNull()?.name ?: "Meal" },
                items = items,
                providerUsed = provider,
                modelUsed = modelName,
                needsClarification = needsClarification,
                clarificationQuestion = clarificationQuestion ?: analysisNotes.takeIf { needsClarification && it.isNotBlank() },
                analysisNotes = analysisNotes
            )
        }.getOrNull()
    }

    internal fun safeOptString(obj: JSONObject, key: String): String {
        if (!obj.has(key) || obj.isNull(key)) return ""
        return obj.optString(key, "").trim()
    }

    private fun safeNonNegativeDouble(obj: JSONObject, key: String, fallback: Double): Double {
        if (!obj.has(key) || obj.isNull(key)) return fallback
        val direct = obj.optDouble(key, Double.NaN)
        val resolved = if (direct.isFinite()) {
            direct
        } else {
            obj.optString(key, "").trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: fallback
        }
        return resolved.coerceAtLeast(0.0)
    }

    internal fun extractJsonObject(raw: String): String? {
        // Strip inline <think>...</think> reasoning tags if emitted by a reasoning model
        val withoutThink = raw
            .replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "")
            .trim()
        val candidateSource = withoutThink.ifBlank { raw.trim() }

        // First inspect markdown code fences if present
        val fenceRegex = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        for (match in fenceRegex.findAll(candidateSource)) {
            val inner = match.groupValues[1].trim()
            findBestJsonObjectInText(inner)?.let { return it }
        }

        return findBestJsonObjectInText(candidateSource)
    }

    private fun findBestJsonObjectInText(text: String): String? {
        val candidates = mutableListOf<String>()
        var depth = 0
        var startIndex = -1
        var inString = false
        var escapeNext = false

        for (i in text.indices) {
            val ch = text[i]
            if (escapeNext) {
                escapeNext = false
                continue
            }
            if (ch == '\\' && inString) {
                escapeNext = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (inString) continue

            if (ch == '{') {
                if (depth == 0) startIndex = i
                depth++
            } else if (ch == '}' && depth > 0) {
                depth--
                if (depth == 0 && startIndex >= 0) {
                    candidates.add(text.substring(startIndex, i + 1))
                    startIndex = -1
                }
            }
        }

        // Prefer a valid JSON object matching our nutrition schema
        for (candidate in candidates.asReversed()) {
            val obj = runCatching { JSONObject(candidate) }.getOrNull() ?: continue
            if (obj.has("items") || obj.has("meal_title") || obj.has("needs_clarification")) {
                return candidate
            }
        }
        for (candidate in candidates.asReversed()) {
            if (runCatching { JSONObject(candidate) }.isSuccess) {
                return candidate
            }
        }
        return null
    }
}
