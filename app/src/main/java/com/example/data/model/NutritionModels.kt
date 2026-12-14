package com.example.data.model

enum class AiProviderType {
    GEMINI,
    NVIDIA
}

enum class Sex {
    MALE,
    FEMALE
}

enum class ActivityLevel(val multiplier: Double) {
    SEDENTARY(1.2),
    LIGHTLY_ACTIVE(1.375),
    MODERATELY_ACTIVE(1.55),
    VERY_ACTIVE(1.725),
    EXTREMELY_ACTIVE(1.9)
}

enum class FitnessGoal {
    BULKING,
    CUTTING,
    MAINTENANCE,
    CUSTOM
}

enum class UnitSystem {
    METRIC,
    IMPERIAL
}

enum class MealCategory {
    BREAKFAST,
    LUNCH,
    DINNER,
    SNACK
}

enum class FoodSourceType {
    AI_PHOTO,
    AI_TEXT,
    BARCODE_VERIFIED,
    MANUAL
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class AppLanguage(val code: String, val isRtl: Boolean) {
    ENGLISH("en", false),
    FRENCH("fr", false),
    ARABIC("ar", true);

    companion object {
        fun fromCode(code: String): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
    }
}

data class FoodItemModel(
    val id: Long = 0L,
    val mealId: Long = 0L,
    val name: String,
    val brand: String = "",
    val ingredients: String = "",
    val cookingMethod: String = "",
    val quantityGrams: Double,
    val calories: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val saturatedFatG: Double,
    val fiberG: Double,
    val sugarG: Double,
    val sodiumMg: Double,
    val isVerifiedNutrition: Boolean = false,
    val barcode: String? = null,
    val baseCaloriesPer100g: Double? = null,
    val baseProteinPer100g: Double? = null,
    val baseCarbsPer100g: Double? = null,
    val baseFatPer100g: Double? = null,
    val baseSatFatPer100g: Double? = null,
    val baseFiberPer100g: Double? = null,
    val baseSugarPer100g: Double? = null,
    val baseSodiumMgPer100g: Double? = null
) {
    fun scaledToGrams(newGrams: Double): FoodItemModel {
        val safeNew = newGrams.coerceAtLeast(1.0)
        if (baseCaloriesPer100g != null) {
            val factor = safeNew / 100.0
            return copy(
                quantityGrams = safeNew,
                calories = baseCaloriesPer100g * factor,
                proteinG = (baseProteinPer100g ?: 0.0) * factor,
                carbsG = (baseCarbsPer100g ?: 0.0) * factor,
                fatG = (baseFatPer100g ?: 0.0) * factor,
                saturatedFatG = (baseSatFatPer100g ?: 0.0) * factor,
                fiberG = (baseFiberPer100g ?: 0.0) * factor,
                sugarG = (baseSugarPer100g ?: 0.0) * factor,
                sodiumMg = (baseSodiumMgPer100g ?: 0.0) * factor
            )
        }
        val oldGrams = quantityGrams.coerceAtLeast(1.0)
        val ratio = safeNew / oldGrams
        return copy(
            quantityGrams = safeNew,
            calories = calories * ratio,
            proteinG = proteinG * ratio,
            carbsG = carbsG * ratio,
            fatG = fatG * ratio,
            saturatedFatG = saturatedFatG * ratio,
            fiberG = fiberG * ratio,
            sugarG = sugarG * ratio,
            sodiumMg = sodiumMg * ratio
        )
    }
}

data class MealWithItems(
    val id: Long = 0L,
    val category: MealCategory,
    val title: String,
    val timestampEpochMs: Long,
    val notes: String = "",
    val isFavorite: Boolean = false,
    val sourceType: FoodSourceType = FoodSourceType.MANUAL,
    val providerUsed: String? = null,
    val items: List<FoodItemModel> = emptyList()
) {
    val totalCalories: Double get() = items.sumOf { it.calories }
    val totalProteinG: Double get() = items.sumOf { it.proteinG }
    val totalCarbsG: Double get() = items.sumOf { it.carbsG }
    val totalFatG: Double get() = items.sumOf { it.fatG }
    val totalSaturatedFatG: Double get() = items.sumOf { it.saturatedFatG }
    val totalFiberG: Double get() = items.sumOf { it.fiberG }
    val totalSugarG: Double get() = items.sumOf { it.sugarG }
    val totalSodiumMg: Double get() = items.sumOf { it.sodiumMg }
    val hasVerifiedItems: Boolean get() = items.any { it.isVerifiedNutrition }
}

data class SavedFoodModel(
    val id: Long = 0L,
    val normalizedKey: String,
    val name: String,
    val brand: String = "",
    val ingredients: String = "",
    val cookingMethod: String = "",
    val quantityGrams: Double,
    val calories: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val saturatedFatG: Double = 0.0,
    val fiberG: Double = 0.0,
    val sugarG: Double = 0.0,
    val sodiumMg: Double = 0.0,
    val isVerifiedNutrition: Boolean = false,
    val barcode: String? = null,
    val baseCaloriesPer100g: Double? = null,
    val baseProteinPer100g: Double? = null,
    val baseCarbsPer100g: Double? = null,
    val baseFatPer100g: Double? = null,
    val baseSatFatPer100g: Double? = null,
    val baseFiberPer100g: Double? = null,
    val baseSugarPer100g: Double? = null,
    val baseSodiumMgPer100g: Double? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis()
) {
    fun toFoodItemModel(): FoodItemModel = FoodItemModel(
        id = 0L,
        mealId = 0L,
        name = name,
        brand = brand,
        ingredients = ingredients,
        cookingMethod = cookingMethod,
        quantityGrams = quantityGrams,
        calories = calories,
        proteinG = proteinG,
        carbsG = carbsG,
        fatG = fatG,
        saturatedFatG = saturatedFatG,
        fiberG = fiberG,
        sugarG = sugarG,
        sodiumMg = sodiumMg,
        isVerifiedNutrition = isVerifiedNutrition,
        barcode = barcode,
        baseCaloriesPer100g = baseCaloriesPer100g,
        baseProteinPer100g = baseProteinPer100g,
        baseCarbsPer100g = baseCarbsPer100g,
        baseFatPer100g = baseFatPer100g,
        baseSatFatPer100g = baseSatFatPer100g,
        baseFiberPer100g = baseFiberPer100g,
        baseSugarPer100g = baseSugarPer100g,
        baseSodiumMgPer100g = baseSodiumMgPer100g
    )
}

data class UserProfileModel(
    val id: Int = 1,
    val name: String = "",
    val age: Int = 28,
    val sex: Sex = Sex.MALE,
    val heightCm: Double = 175.0,
    val currentWeightKg: Double = 75.0,
    val startingWeightKg: Double = 75.0,
    val bodyFatPercent: Double? = null,
    val activityLevel: ActivityLevel = ActivityLevel.MODERATELY_ACTIVE,
    val fitnessGoal: FitnessGoal = FitnessGoal.MAINTENANCE,
    val targetWeightKg: Double = 75.0,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val calorieAdjustment: Int = 0,
    val targetCalories: Int = 2400,
    val targetProteinG: Int = 150,
    val targetCarbsG: Int = 270,
    val targetFatG: Int = 80,
    val targetFiberG: Int = 30,
    val targetSugarG: Int = 50,
    val onboardingCompleted: Boolean = false
)

data class WeightEntryModel(
    val id: Long = 0L,
    val weightKg: Double,
    val recordedAtEpochMs: Long,
    val note: String = ""
)

data class AiProviderConfig(
    val type: AiProviderType,
    val enabled: Boolean,
    val apiKey: String,
    val modelName: String,
    val lastVerifiedEpochMs: Long? = null
) {
    val isConfigured: Boolean get() = enabled && apiKey.isNotBlank() && modelName.isNotBlank()
}

data class AiProviderSettings(
    val preferredProvider: AiProviderType = AiProviderType.GEMINI,
    val autoFallbackEnabled: Boolean = true,
    val gemini: AiProviderConfig = AiProviderConfig(
        type = AiProviderType.GEMINI,
        enabled = true,
        apiKey = "",
        modelName = DEFAULT_GEMINI_MODEL
    ),
    val nvidia: AiProviderConfig = AiProviderConfig(
        type = AiProviderType.NVIDIA,
        enabled = false,
        apiKey = "",
        modelName = DEFAULT_NVIDIA_MODEL
    )
) {
    val hasAnyConfiguredProvider: Boolean get() = gemini.isConfigured || nvidia.isConfigured

    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
        const val DEFAULT_NVIDIA_MODEL = "nvidia/nemotron-3.5-super-vl-120b-a12b"
        const val GEMINI_PORTAL_URL = "https://aistudio.google.com/api-keys"
        const val NVIDIA_PORTAL_URL = "https://build.nvidia.com/nvidia/nemotron-3.5-super-vl-120b-a12b"
        const val NVIDIA_ENDPOINT_URL = "https://integrate.api.nvidia.com/v1"
    }
}

data class NutritionTargets(
    val bmr: Int,
    val tdee: Int,
    val targetCalories: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val fiberG: Int,
    val sugarG: Int,
    val adjustmentKcal: Int
)

data class DailyNutritionSummary(
    val dateEpochDay: Long,
    val calories: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val saturatedFatG: Double,
    val fiberG: Double,
    val sugarG: Double,
    val sodiumMg: Double,
    val mealCount: Int
)

data class FoodAnalysisResult(
    val mealTitle: String,
    val items: List<FoodItemModel>,
    val providerUsed: AiProviderType,
    val modelUsed: String,
    val usedFallback: Boolean = false,
    val needsClarification: Boolean = false,
    val clarificationQuestion: String? = null,
    val analysisNotes: String = ""
)
