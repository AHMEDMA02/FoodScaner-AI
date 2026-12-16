package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ActivityLevel
import com.example.data.model.AiProviderType
import com.example.data.model.AppLanguage
import com.example.data.model.FitnessGoal
import com.example.data.model.Sex
import com.example.data.remote.AiCallOutcome
import com.example.data.remote.AiConnectionTestResult
import com.example.data.remote.AiFoodJsonParser
import com.example.data.remote.AiProviderError
import com.example.data.remote.BarcodeLookupOutcome
import com.example.data.remote.BarcodePayloadParser
import com.example.data.remote.GeminiProviderClient
import com.example.data.remote.NvidiaProviderClient
import com.example.data.remote.OpenFoodFactsClient
import com.example.domain.FoodNameDeduplicator
import com.example.domain.NutritionCalculator
import com.example.util.ImageEncodingUtil
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FoodScanerUnitTest {

    @Test
    fun `mifflin st jeor bmr and tdee calculations are accurate`() {
        val maleBmr = NutritionCalculator.calculateBmr(
            weightKg = 80.0,
            heightCm = 180.0,
            age = 30,
            sex = Sex.MALE
        )
        // 10*80 + 6.25*180 - 5*30 + 5 = 800 + 1125 - 150 + 5 = 1780
        assertEquals(1780, maleBmr)

        val femaleBmr = NutritionCalculator.calculateBmr(
            weightKg = 60.0,
            heightCm = 165.0,
            age = 25,
            sex = Sex.FEMALE
        )
        // 10*60 + 6.25*165 - 5*25 - 161 = 600 + 1031.25 - 125 - 161 = 1345.25 -> 1345
        assertEquals(1345, femaleBmr)

        val tdee = NutritionCalculator.calculateTdee(maleBmr, ActivityLevel.MODERATELY_ACTIVE)
        assertEquals(2759, tdee)
    }

    @Test
    fun `bulking and cutting targets apply surplus and deficit`() {
        val cutting = NutritionCalculator.calculateRecommendedTargets(
            weightKg = 80.0,
            heightCm = 180.0,
            age = 30,
            sex = Sex.MALE,
            activityLevel = ActivityLevel.MODERATELY_ACTIVE,
            goal = FitnessGoal.CUTTING
        )
        val bulking = NutritionCalculator.calculateRecommendedTargets(
            weightKg = 80.0,
            heightCm = 180.0,
            age = 30,
            sex = Sex.MALE,
            activityLevel = ActivityLevel.MODERATELY_ACTIVE,
            goal = FitnessGoal.BULKING
        )
        assertTrue(cutting.targetCalories < cutting.tdee)
        assertTrue(bulking.targetCalories > bulking.tdee)
        assertTrue(cutting.proteinG >= 160)
    }

    @Test
    fun `open food facts parser scales per-100g to serving and converts salt`() {
        val sampleJson = """
            {
              "code": "3017624010701",
              "status": 1,
              "product": {
                "product_name": "Hazelnut Spread",
                "brands": "TestBrand",
                "serving_size": "30 g",
                "serving_quantity": 30,
                "nutriments": {
                  "energy-kcal_100g": 500,
                  "proteins_100g": 6.0,
                  "carbohydrates_100g": 60.0,
                  "fat_100g": 30.0,
                  "saturated-fat_100g": 10.0,
                  "fiber_100g": 3.0,
                  "sugars_100g": 50.0,
                  "salt_100g": 0.1
                }
              }
            }
        """.trimIndent()

        val client = OpenFoodFactsClient()
        val outcome = client.parseProductResponse("3017624010701", sampleJson, AppLanguage.ENGLISH)
        assertTrue(outcome is BarcodeLookupOutcome.Found)
        val found = outcome as BarcodeLookupOutcome.Found
        assertEquals(30.0, found.item.quantityGrams, 0.01)
        assertEquals(150.0, found.item.calories, 0.01)
        assertEquals(1.8, found.item.proteinG, 0.01)
        assertTrue(found.item.isVerifiedNutrition)

        val doubled = found.item.scaledToGrams(60.0)
        assertEquals(300.0, doubled.calories, 0.01)
    }

    @Test
    fun `qr and barcode payload parser handles ean urls gs1 links and plain text`() {
        val ean = BarcodePayloadParser.parse("3017624010701")
        assertEquals("3017624010701", ean.extractedBarcode)

        val offUrl = BarcodePayloadParser.parse("https://world.openfoodfacts.org/product/3017624010701/nutella")
        assertEquals("3017624010701", offUrl.extractedBarcode)

        val gs1 = BarcodePayloadParser.parse("https://id.gs1.org/01/03017624010701?10=ABC")
        assertEquals("03017624010701", gs1.extractedBarcode)

        val plainTextQr = BarcodePayloadParser.parse("Grilled salmon 200g with quinoa 150g")
        assertNull(plainTextQr.extractedBarcode)
        assertTrue(plainTextQr.isQrOrNonNumeric)
    }

    @Test
    fun `ai json parser parses fenced json, null fields, and preamble braces`() {
        val messy = """
            <think>Calculating {rough estimate} for the meal...</think>
            Here is your meal {summary}:
            ```json
            {
              "meal_title": "Grilled Chicken Bowl",
              "needs_clarification": false,
              "clarification_question": null,
              "analysis_notes": "Approximate home-cooked portion",
              "items": [
                {
                  "name": "Grilled chicken breast",
                  "ingredients": null,
                  "cooking_method": "Grilled",
                  "quantity_grams": 150,
                  "calories": 248,
                  "protein_g": 46,
                  "carbs_g": 0,
                  "fat_g": 5.4,
                  "saturated_fat_g": null,
                  "fiber_g": 0,
                  "sugar_g": 0,
                  "sodium_mg": 110
                }
              ]
            }
            ```
        """.trimIndent()

        val result = AiFoodJsonParser.parseFoodAnalysis(
            rawText = messy,
            provider = AiProviderType.GEMINI,
            modelName = "gemini-2.5-flash"
        )
        assertNotNull(result)
        assertEquals("Grilled Chicken Bowl", result!!.mealTitle)
        assertNull(result.clarificationQuestion)
        assertEquals(1, result.items.size)
        assertEquals("", result.items[0].ingredients)
        assertEquals(0.0, result.items[0].saturatedFatG, 0.01)
        assertEquals(46.0, result.items[0].proteinG, 0.01)
    }

    @Test
    fun `image encoding util decodes and encodes bitmap uri cleanly`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val tempFile = File(context.cacheDir, "test_food_photo.jpg")
            val bitmap = Bitmap.createBitmap(160, 120, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.rgb(200, 120, 40))
            FileOutputStream(tempFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            bitmap.recycle()

            val result = ImageEncodingUtil.encodeUriToBase64Jpeg(context, Uri.fromFile(tempFile))
            assertTrue(result.isSuccess)
            assertTrue(result.getOrThrow().isNotBlank())
            tempFile.delete()
        }
    }

    @Test
    fun `nvidia client test connection sanitizes key, sends clean payload, and retries minimal on 400`() {
        runBlocking {
            var callCount = 0
            var seenAuthHeader = ""
            var firstHadChatTemplateKwargs = false
            var secondWasMinimal = false
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    seenAuthHeader = req.header("Authorization").orEmpty()
                    val buf = Buffer()
                    req.body?.writeTo(buf)
                    val bodyJson = JSONObject(buf.readUtf8())
                    callCount++
                    if (callCount == 1) {
                        firstHadChatTemplateKwargs = bodyJson.has("chat_template_kwargs")
                    } else if (callCount == 2) {
                        secondWasMinimal = !bodyJson.has("temperature") && !bodyJson.has("stream")
                    }
                    val (code, respBody) = if (callCount == 1) {
                        400 to """{"detail":"Extra inputs are not permitted: stream"}"""
                    } else {
                        200 to """{"choices":[{"message":{"role":"assistant","content":"OK"}}]}"""
                    }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message(if (code == 200) "OK" else "Bad Request")
                        .body(respBody.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()

            val nvidia = NvidiaProviderClient(httpClient = client, baseUrl = "https://mock.nvidia.local/v1")
            val res = nvidia.testConnection("Bearer nvapi-test-1234\n", "nvidia/nemotron-3.5-super-vl-120b-a12b")
            assertTrue(res is AiConnectionTestResult.Verified)
            assertEquals("Bearer nvapi-test-1234", seenAuthHeader)
            assertEquals(false, firstHadChatTemplateKwargs)
            assertTrue(secondWasMinimal)
            assertEquals(2, callCount)
        }
    }

    @Test
    fun `nvidia client test connection reports IMAGE_NOT_SUPPORTED when text succeeds after multimodal 400`() {
        runBlocking {
            var callCount = 0
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    callCount++
                    val isTextOnly = callCount == 3
                    val (code, respBody) = if (isTextOnly) {
                        200 to """{"choices":[{"message":{"role":"assistant","content":"OK"}}]}"""
                    } else {
                        400 to """{"detail":"This model does not support image input"}"""
                    }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message(if (code == 200) "OK" else "Bad Request")
                        .body(respBody.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()

            val nvidia = NvidiaProviderClient(httpClient = client, baseUrl = "https://mock.nvidia.local/v1")
            val res = nvidia.testConnection("nvapi-test-1234", "meta/llama-3.1-8b-instruct")
            assertTrue(res is AiConnectionTestResult.Failed)
            val failed = res as AiConnectionTestResult.Failed
            assertEquals(AiProviderError.Kind.IMAGE_NOT_SUPPORTED, failed.error.kind)
        }
    }

    @Test
    fun `nvidia client analyzeFood handles null content with reasoning_content fallback`() {
        runBlocking {
            val responseJson = """
                {
                  "choices": [
                    {
                      "message": {
                        "role": "assistant",
                        "content": null,
                        "reasoning_content": "Analysis:\n{\"meal_title\":\"Oatmeal\",\"needs_clarification\":false,\"items\":[{\"name\":\"Oats\",\"quantity_grams\":100,\"calories\":389,\"protein_g\":16.9,\"carbs_g\":66.3,\"fat_g\":6.9,\"saturated_fat_g\":1.2,\"fiber_g\":10.6,\"sugar_g\":0,\"sodium_mg\":2}]}"
                      }
                    }
                  ]
                }
            """.trimIndent()
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(responseJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()

            val nvidia = NvidiaProviderClient(httpClient = client, baseUrl = "https://mock.nvidia.local/v1")
            val outcome = nvidia.analyzeFood("nvapi-test", "nvidia/nemotron-3.5-super-vl-120b-a12b", "b64", null, null, "English")
            assertTrue(outcome is AiCallOutcome.Success)
            val success = outcome as AiCallOutcome.Success
            assertEquals("Oatmeal", success.result.mealTitle)
            assertEquals(389.0, success.result.items[0].calories, 0.01)
        }
    }

    @Test
    fun `nvidia mapHttpError extracts detail and title properly`() {
        val nvidia = NvidiaProviderClient()
        val err = nvidia.mapHttpError(401, """{"status":401,"title":"Unauthorized","detail":"Invalid API key"}""")
        assertEquals(AiProviderError.Kind.INVALID_KEY, err.kind)
        assertTrue(err.detail.contains("Invalid API key"))
    }

    @Test
    fun `gemini client skips thought parts and retries without thinkingConfig on 400`() {
        runBlocking {
            var callCount = 0
            var firstHadThinkingBudgetZero = false
            var secondOmittedThinkingConfig = false
            val responseJson = """
                {
                  "candidates": [
                    {
                      "content": {
                        "parts": [
                          {"thought": true, "text": "Thinking about {apple} calories..."},
                          {"text": "{\"meal_title\":\"Red Apple\",\"needs_clarification\":false,\"items\":[{\"name\":\"Apple\",\"quantity_grams\":180,\"calories\":95,\"protein_g\":0.5,\"carbs_g\":25,\"fat_g\":0.3,\"saturated_fat_g\":0,\"fiber_g\":4.4,\"sugar_g\":19,\"sodium_mg\":2}]}"}
                        ]
                      },
                      "finishReason": "STOP"
                    }
                  ]
                }
            """.trimIndent()
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val buf = Buffer()
                    req.body?.writeTo(buf)
                    val genConfig = JSONObject(buf.readUtf8()).optJSONObject("generationConfig")
                    callCount++
                    if (callCount == 1) {
                        firstHadThinkingBudgetZero =
                            genConfig?.optJSONObject("thinkingConfig")?.optInt("thinkingBudget", -1) == 0
                    } else if (callCount == 2) {
                        secondOmittedThinkingConfig = genConfig?.has("thinkingConfig") == false
                    }
                    val (code, body) = if (callCount == 1) {
                        400 to """{"error":{"message":"Budget 0 is invalid. This model only works in thinking mode."}}"""
                    } else {
                        200 to responseJson
                    }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message(if (code == 200) "OK" else "Bad Request")
                        .body(body.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()

            val gemini = GeminiProviderClient(httpClient = client, baseUrl = "https://mock.gemini.local/v1beta")
            val outcome = gemini.analyzeFood("AIza-test", "gemini-2.5-flash", "b64", null, null, "Arabic")
            assertTrue(outcome is AiCallOutcome.Success)
            val success = outcome as AiCallOutcome.Success
            assertEquals("Red Apple", success.result.mealTitle)
            assertEquals(95.0, success.result.items[0].calories, 0.01)
            assertTrue(firstHadThinkingBudgetZero)
            assertTrue(secondOmittedThinkingConfig)
            assertEquals(2, callCount)
        }
    }

    @Test
    fun `epochDayOf and dayStartMillis have zero 1-day lag across UTC+1 UTC+3 and DST`() {
        val zones = listOf(
            TimeZone.getTimeZone("Africa/Algiers"), // UTC+1
            TimeZone.getTimeZone("Asia/Riyadh"),    // UTC+3
            TimeZone.getTimeZone("America/Los_Angeles") // DST transitions
        )
        for (tz in zones) {
            val cal = Calendar.getInstance(tz).apply {
                clear()
                set(2026, Calendar.MARCH, 29, 0, 15, 0) // right after midnight in DST/UTC+ zones
            }
            val tsAfterMidnight = cal.timeInMillis
            val epochDay = NutritionCalculator.epochDayOf(tsAfterMidnight, tz)

            // Same calendar day at 23:45 must yield the identical epochDay
            val lateCal = Calendar.getInstance(tz).apply {
                clear()
                set(2026, Calendar.MARCH, 29, 23, 45, 0)
            }
            assertEquals(epochDay, NutritionCalculator.epochDayOf(lateCal.timeInMillis, tz))

            // dayStartMillis(epochDay) must round-trip cleanly back to the same epochDay (no -1 day lag!)
            val midnight = NutritionCalculator.dayStartMillis(epochDay, tz)
            assertEquals(epochDay, NutritionCalculator.epochDayOf(midnight, tz))

            // composeTimestampForDay must preserve current day & hour/minute for selected day
            val composedToday = NutritionCalculator.composeTimestampForDay(epochDay, tsAfterMidnight, tz)
            assertEquals(tsAfterMidnight, composedToday)

            val previousDay = epochDay - 1
            val composedPrev = NutritionCalculator.composeTimestampForDay(previousDay, tsAfterMidnight, tz)
            assertEquals(previousDay, NutritionCalculator.epochDayOf(composedPrev, tz))
        }
    }

    @Test
    fun `food name deduplicator detects latin and arabic overlaps`() {
        val existing = mutableListOf("Bread", "خبز", "Grilled Chicken")
        assertTrue(FoodNameDeduplicator.isDuplicateOverlap("Algerian bread", existing))
        assertTrue(FoodNameDeduplicator.isDuplicateOverlap("خبز جزائري", existing))
        assertTrue(FoodNameDeduplicator.isDuplicateOverlap("الخبز", existing))
        assertTrue(FoodNameDeduplicator.isDuplicateOverlap("Chicken", existing))
        assertEquals(false, FoodNameDeduplicator.isDuplicateOverlap("Olive Oil", existing))
        assertEquals(false, FoodNameDeduplicator.isDuplicateOverlap("زيت الزيتون", existing))
    }

    @Test
    fun `open food facts parser supports serving-only nutriments and rejects html error pages`() {
        val servingOnlyJson = """
            {
              "code": "0012345678905",
              "status": 1,
              "product": {
                "product_name_ar": "شوفان كامل",
                "serving_size": "40 g",
                "serving_quantity": 40,
                "nutriments": {
                  "energy-kcal_serving": 160,
                  "proteins_serving": 6.0,
                  "carbohydrates_serving": 28.0,
                  "fat_serving": 3.0
                }
              }
            }
        """.trimIndent()
        val client = OpenFoodFactsClient()
        val outcome = client.parseProductResponse("0012345678905", servingOnlyJson, AppLanguage.ARABIC)
        assertTrue(outcome is BarcodeLookupOutcome.Found)
        val found = outcome as BarcodeLookupOutcome.Found
        assertEquals("شوفان كامل", found.productName)
        assertEquals(40.0, found.item.quantityGrams, 0.01)
        assertEquals(160.0, found.item.calories, 0.01)
        assertEquals(400.0, found.item.baseCaloriesPer100g ?: 0.0, 0.01)

        val htmlClient = OpenFoodFactsClient(
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body("<html><body>Service busy</body></html>".toResponseBody("text/html".toMediaType()))
                        .build()
                }
                .build()
        )
        runBlocking {
            val errOutcome = htmlClient.lookupBarcode("3017624010701", AppLanguage.ENGLISH)
            assertTrue(errOutcome is BarcodeLookupOutcome.NetworkError)
        }
    }

    @Test
    fun `nvidia is recommended default provider with updated api keys url`() {
        val defaults = com.example.data.model.AiProviderSettings()
        assertEquals(AiProviderType.NVIDIA, defaults.preferredProvider)
        assertEquals(
            "https://build.nvidia.com/settings/api-keys",
            com.example.data.model.AiProviderSettings.NVIDIA_PORTAL_URL
        )
    }
}
