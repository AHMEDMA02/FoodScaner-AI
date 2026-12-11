package com.example.data.local

import com.example.data.model.MealWithItems
import com.example.data.model.UserProfileModel
import com.example.data.model.WeightEntryModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class NutritionRepository(
    private val database: FoodScanerDatabase
) {
    private val profileDao = database.userProfileDao()
    private val mealDao = database.mealDao()
    private val weightDao = database.weightEntryDao()

    val profileFlow: Flow<UserProfileModel?> = profileDao.observeProfile().map { it?.toDomain() }
    val allMealsFlow: Flow<List<MealWithItems>> =
        mealDao.observeAllMeals().map { list -> list.map { it.toDomain() } }
    val favoriteMealsFlow: Flow<List<MealWithItems>> =
        mealDao.observeFavoriteMeals().map { list -> list.map { it.toDomain() } }
    val allWeightsFlow: Flow<List<WeightEntryModel>> =
        weightDao.observeAllWeights().map { list -> list.map { it.toDomain() } }

    suspend fun saveProfile(profile: UserProfileModel) {
        profileDao.upsertProfile(profile.toEntity())
    }

    suspend fun saveMeal(meal: MealWithItems): Long {
        val mealEntity = MealEntity(
            id = meal.id,
            category = meal.category.name,
            title = meal.title.trim().ifBlank { meal.items.firstOrNull()?.name ?: "Meal" },
            timestampEpochMs = meal.timestampEpochMs,
            notes = meal.notes,
            isFavorite = meal.isFavorite,
            sourceType = meal.sourceType.name,
            providerUsed = meal.providerUsed
        )
        return mealDao.saveMealWithItems(mealEntity, meal.items.map { it.toEntity() })
    }

    suspend fun duplicateMeal(meal: MealWithItems, newTimestampEpochMs: Long = System.currentTimeMillis()): Long {
        val copy = meal.copy(
            id = 0L,
            timestampEpochMs = newTimestampEpochMs,
            items = meal.items.map { it.copy(id = 0L, mealId = 0L) }
        )
        return saveMeal(copy)
    }

    suspend fun toggleFavorite(mealId: Long, isFavorite: Boolean) {
        mealDao.setFavorite(mealId, isFavorite)
    }

    suspend fun deleteMeal(mealId: Long) {
        mealDao.deleteMealById(mealId)
    }

    suspend fun logWeight(weightKg: Double, timestampEpochMs: Long = System.currentTimeMillis(), note: String = "") {
        weightDao.insertWeight(
            WeightEntryEntity(
                weightKg = weightKg,
                recordedAtEpochMs = timestampEpochMs,
                note = note.trim()
            )
        )
        val existing = profileDao.getProfileOnce()
        if (existing != null) {
            profileDao.upsertProfile(existing.copy(currentWeightKg = weightKg))
        }
    }

    suspend fun deleteWeight(id: Long) {
        weightDao.deleteWeightById(id)
    }

    suspend fun clearAllUserData() {
        mealDao.clearAllMeals()
        weightDao.clearAllWeights()
        profileDao.clearAll()
    }

    /**
     * Exports personal nutrition & weight records to JSON.
     * API credentials are strictly excluded from all exports.
     */
    suspend fun exportNutritionJson(): String {
        val profile = profileDao.getProfileOnce()?.toDomain()
        val meals = allMealsFlow.first()
        val weights = allWeightsFlow.first()

        val root = JSONObject()
        root.put("app", "FoodScaner AI")
        root.put("exportedAtEpochMs", System.currentTimeMillis())
        root.put("credentialsIncluded", false)

        if (profile != null) {
            root.put("profile", JSONObject().apply {
                put("name", profile.name)
                put("age", profile.age)
                put("sex", profile.sex.name)
                put("heightCm", profile.heightCm)
                put("currentWeightKg", profile.currentWeightKg)
                put("startingWeightKg", profile.startingWeightKg)
                put("targetWeightKg", profile.targetWeightKg)
                put("activityLevel", profile.activityLevel.name)
                put("fitnessGoal", profile.fitnessGoal.name)
                put("targetCalories", profile.targetCalories)
                put("targetProteinG", profile.targetProteinG)
                put("targetCarbsG", profile.targetCarbsG)
                put("targetFatG", profile.targetFatG)
            })
        }

        val mealsArr = JSONArray()
        meals.forEach { meal ->
            val itemsArr = JSONArray()
            meal.items.forEach { item ->
                itemsArr.put(JSONObject().apply {
                    put("name", item.name)
                    put("brand", item.brand)
                    put("ingredients", item.ingredients)
                    put("cookingMethod", item.cookingMethod)
                    put("quantityGrams", item.quantityGrams)
                    put("calories", item.calories)
                    put("proteinG", item.proteinG)
                    put("carbsG", item.carbsG)
                    put("fatG", item.fatG)
                    put("saturatedFatG", item.saturatedFatG)
                    put("fiberG", item.fiberG)
                    put("sugarG", item.sugarG)
                    put("sodiumMg", item.sodiumMg)
                    put("isVerifiedNutrition", item.isVerifiedNutrition)
                    put("barcode", item.barcode)
                })
            }
            mealsArr.put(JSONObject().apply {
                put("title", meal.title)
                put("category", meal.category.name)
                put("timestampEpochMs", meal.timestampEpochMs)
                put("notes", meal.notes)
                put("isFavorite", meal.isFavorite)
                put("sourceType", meal.sourceType.name)
                put("providerUsed", meal.providerUsed)
                put("items", itemsArr)
            })
        }
        root.put("meals", mealsArr)

        val weightsArr = JSONArray()
        weights.forEach { w ->
            weightsArr.put(JSONObject().apply {
                put("weightKg", w.weightKg)
                put("recordedAtEpochMs", w.recordedAtEpochMs)
                put("note", w.note)
            })
        }
        root.put("weights", weightsArr)

        return root.toString(2)
    }

    suspend fun exportMealsCsv(): String {
        val meals = allMealsFlow.first()
        val sb = StringBuilder()
        sb.appendLine("timestamp_epoch_ms,meal_title,category,source,item_name,grams,calories_kcal,protein_g,carbs_g,fat_g,sat_fat_g,fiber_g,sugar_g,sodium_mg,verified")
        meals.forEach { meal ->
            meal.items.forEach { item ->
                sb.appendLine(
                    listOf(
                        meal.timestampEpochMs.toString(),
                        csvEscape(meal.title),
                        meal.category.name,
                        meal.sourceType.name,
                        csvEscape(item.name),
                        "%.1f".format(item.quantityGrams),
                        "%.1f".format(item.calories),
                        "%.1f".format(item.proteinG),
                        "%.1f".format(item.carbsG),
                        "%.1f".format(item.fatG),
                        "%.1f".format(item.saturatedFatG),
                        "%.1f".format(item.fiberG),
                        "%.1f".format(item.sugarG),
                        "%.1f".format(item.sodiumMg),
                        item.isVerifiedNutrition.toString()
                    ).joinToString(",")
                )
            }
        }
        return sb.toString()
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return "\"$clean\""
    }
}
