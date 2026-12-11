package com.example.data.remote

import com.example.data.model.AppLanguage
import com.example.data.model.FoodItemModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

sealed class BarcodeLookupOutcome {
    data class Found(
        val barcode: String,
        val productName: String,
        val brand: String,
        val servingLabel: String,
        val item: FoodItemModel
    ) : BarcodeLookupOutcome()

    data class NotFound(val barcode: String) : BarcodeLookupOutcome()
    data class IncompleteNutrition(val barcode: String, val productName: String) : BarcodeLookupOutcome()
    data class NetworkError(val barcode: String, val detail: String) : BarcodeLookupOutcome()
}

data class ParsedScanPayload(
    val rawPayload: String,
    val extractedBarcode: String?,
    val isQrOrNonNumeric: Boolean
)

object BarcodePayloadParser {
    private val pureBarcodeRegex = Regex("^\\d{6,14}$")
    private val openFoodFactsUrlRegex = Regex(
        "openfoodfacts\\.[^/]+/(?:api/v\\d+/)?product/(\\d{6,14})",
        RegexOption.IGNORE_CASE
    )
    private val gs1PathRegex = Regex("/01/(\\d{8,14})")
    private val gs1ParenthesizedRegex = Regex("\\(01\\)(\\d{8,14})")
    private val queryParamRegex = Regex(
        "(?:barcode|ean|upc|gtin|code)=(\\d{8,14})",
        RegexOption.IGNORE_CASE
    )
    private val fallbackDigitsTokenRegex = Regex("\\b(\\d{8,14})\\b")

    fun parse(raw: String): ParsedScanPayload {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ParsedScanPayload(rawPayload = "", extractedBarcode = null, isQrOrNonNumeric = false)
        }
        val compactDigits = trimmed.replace(Regex("[\\s-]"), "")
        if (pureBarcodeRegex.matches(compactDigits)) {
            return ParsedScanPayload(
                rawPayload = trimmed,
                extractedBarcode = compactDigits,
                isQrOrNonNumeric = false
            )
        }

        val extracted = openFoodFactsUrlRegex.find(trimmed)?.groupValues?.getOrNull(1)
            ?: gs1PathRegex.find(trimmed)?.groupValues?.getOrNull(1)
            ?: gs1ParenthesizedRegex.find(trimmed)?.groupValues?.getOrNull(1)
            ?: queryParamRegex.find(trimmed)?.groupValues?.getOrNull(1)
            ?: fallbackDigitsTokenRegex.find(trimmed)?.groupValues?.getOrNull(1)

        return ParsedScanPayload(
            rawPayload = trimmed,
            extractedBarcode = extracted,
            isQrOrNonNumeric = true
        )
    }
}

class OpenFoodFactsClient(
    private val httpClient: OkHttpClient = HttpClientProvider.client
) {
    suspend fun lookupBarcode(
        barcode: String,
        language: AppLanguage
    ): BarcodeLookupOutcome = withContext(Dispatchers.IO) {
        val cleanCode = BarcodePayloadParser.parse(barcode).extractedBarcode
            ?: barcode.trim().filter { it.isDigit() }
        if (cleanCode.isEmpty()) {
            return@withContext BarcodeLookupOutcome.NotFound(barcode)
        }

        val primaryOutcome = fetchSingleCode(cleanCode, language)
        // If a 14-digit GTIN from QR starts with '0', also try 13-digit EAN-13
        if (primaryOutcome is BarcodeLookupOutcome.NotFound && cleanCode.length == 14 && cleanCode.startsWith("0")) {
            val ean13 = cleanCode.drop(1)
            val fallbackOutcome = fetchSingleCode(ean13, language)
            if (fallbackOutcome !is BarcodeLookupOutcome.NotFound) {
                return@withContext fallbackOutcome
            }
        }
        primaryOutcome
    }

    private fun fetchSingleCode(
        cleanCode: String,
        language: AppLanguage
    ): BarcodeLookupOutcome {
        val url = "https://world.openfoodfacts.org/api/v2/product/$cleanCode.json" +
            "?fields=code,status,status_verbose,product_name,product_name_en,product_name_fr,product_name_ar,brands,serving_size,serving_quantity,nutrition_data_per,nutriments,ingredients_text,no_nutrition_data"

        return try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .get()
                .build()

            httpClient.newCall(request).execute().use { resp ->
                if (resp.code == 404) {
                    return BarcodeLookupOutcome.NotFound(cleanCode)
                }
                if (!resp.isSuccessful) {
                    return BarcodeLookupOutcome.NetworkError(
                        cleanCode,
                        "HTTP ${resp.code}"
                    )
                }
                val body = resp.body?.string().orEmpty()
                parseProductResponse(cleanCode, body, language)
            }
        } catch (e: IOException) {
            BarcodeLookupOutcome.NetworkError(cleanCode, e.localizedMessage.orEmpty())
        }
    }

    internal fun parseProductResponse(
        barcode: String,
        rawJson: String,
        language: AppLanguage
    ): BarcodeLookupOutcome {
        return runCatching {
            val root = JSONObject(rawJson)
            if (root.optInt("status", 0) != 1) {
                return BarcodeLookupOutcome.NotFound(barcode)
            }
            val product = root.optJSONObject("product")
                ?: return BarcodeLookupOutcome.NotFound(barcode)

            val localizedKey = when (language) {
                AppLanguage.FRENCH -> "product_name_fr"
                AppLanguage.ARABIC -> "product_name_ar"
                AppLanguage.ENGLISH -> "product_name_en"
            }
            val productName = product.optString(localizedKey, "").trim()
                .ifBlank { product.optString("product_name", "").trim() }
                .ifBlank { product.optString("product_name_en", "").trim() }
                .ifBlank { "Product $barcode" }

            val brand = product.optString("brands", "").trim()
            val ingredients = product.optString("ingredients_text", "").trim()
            val servingSizeText = product.optString("serving_size", "").trim()
            val servingQty = parseServingGrams(
                product.optDouble("serving_quantity", Double.NaN),
                servingSizeText
            ) ?: 100.0

            val nutriments = product.optJSONObject("nutriments")
                ?: return BarcodeLookupOutcome.IncompleteNutrition(barcode, productName)

            val kcal100 = extractKcal100g(nutriments)
            val protein100 = optPositiveDouble(nutriments, "proteins_100g")
            val carbs100 = optPositiveDouble(nutriments, "carbohydrates_100g")
            val fat100 = optPositiveDouble(nutriments, "fat_100g")

            if (kcal100 == null && protein100 == null && carbs100 == null && fat100 == null) {
                return BarcodeLookupOutcome.IncompleteNutrition(barcode, productName)
            }

            val resolvedKcal100 = kcal100 ?: (
                ((protein100 ?: 0.0) * 4.0) +
                    ((carbs100 ?: 0.0) * 4.0) +
                    ((fat100 ?: 0.0) * 9.0)
                )
            val satFat100 = optPositiveDouble(nutriments, "saturated-fat_100g") ?: 0.0
            val fiber100 = optPositiveDouble(nutriments, "fiber_100g") ?: 0.0
            val sugar100 = optPositiveDouble(nutriments, "sugars_100g") ?: 0.0
            val sodiumMg100 = extractSodiumMg100g(nutriments)

            val factor = servingQty / 100.0
            val item = FoodItemModel(
                name = if (brand.isNotBlank() && !productName.contains(brand, ignoreCase = true)) {
                    "$brand $productName"
                } else {
                    productName
                },
                brand = brand,
                ingredients = ingredients,
                cookingMethod = "",
                quantityGrams = servingQty,
                calories = resolvedKcal100 * factor,
                proteinG = (protein100 ?: 0.0) * factor,
                carbsG = (carbs100 ?: 0.0) * factor,
                fatG = (fat100 ?: 0.0) * factor,
                saturatedFatG = satFat100 * factor,
                fiberG = fiber100 * factor,
                sugarG = sugar100 * factor,
                sodiumMg = sodiumMg100 * factor,
                isVerifiedNutrition = true,
                barcode = barcode,
                baseCaloriesPer100g = resolvedKcal100,
                baseProteinPer100g = protein100 ?: 0.0,
                baseCarbsPer100g = carbs100 ?: 0.0,
                baseFatPer100g = fat100 ?: 0.0,
                baseSatFatPer100g = satFat100,
                baseFiberPer100g = fiber100,
                baseSugarPer100g = sugar100,
                baseSodiumMgPer100g = sodiumMg100
            )

            BarcodeLookupOutcome.Found(
                barcode = barcode,
                productName = productName,
                brand = brand,
                servingLabel = servingSizeText.ifBlank { "${servingQty.toInt()} g" },
                item = item
            )
        }.getOrElse {
            BarcodeLookupOutcome.NetworkError(barcode, it.localizedMessage.orEmpty())
        }
    }

    private fun extractKcal100g(nutriments: JSONObject): Double? {
        optPositiveDouble(nutriments, "energy-kcal_100g")?.let { return it }
        optPositiveDouble(nutriments, "energy-kj_100g")?.let { return it / 4.184 }
        optPositiveDouble(nutriments, "energy_100g")?.let { kj ->
            // Open Food Facts stores energy_100g in kJ by default unless energy_unit is kcal
            val unit = nutriments.optString("energy_unit", "kJ")
            return if (unit.equals("kcal", ignoreCase = true)) kj else kj / 4.184
        }
        return null
    }

    private fun extractSodiumMg100g(nutriments: JSONObject): Double {
        optPositiveDouble(nutriments, "sodium_100g")?.let { return it * 1000.0 }
        optPositiveDouble(nutriments, "salt_100g")?.let { return it * 393.4 }
        return 0.0
    }

    private fun optPositiveDouble(obj: JSONObject, key: String): Double? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.optDouble(key, Double.NaN)
        return if (value.isFinite() && value >= 0.0) value else null
    }

    private fun parseServingGrams(numericQty: Double, servingText: String): Double? {
        if (numericQty.isFinite() && numericQty > 0.0) return numericQty
        val match = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(g|ml)", RegexOption.IGNORE_CASE)
            .find(servingText)
        return match?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.takeIf { it > 0.0 }
    }
}
