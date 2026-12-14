package com.example.data.local

import com.example.data.model.FoodItemModel
import com.example.data.model.MealWithItems
import com.example.data.model.SavedFoodModel
import com.example.data.model.UserProfileModel
import com.example.data.model.WeightEntryModel
import com.example.domain.FoodNameDeduplicator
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
    private val savedFoodDao = database.savedFoodDao()

    val profileFlow: Flow<UserProfileModel?> = profileDao.observeProfile().map { it?.toDomain() }
    val allMealsFlow: Flow<List<MealWithItems>> =
        mealDao.observeAllMeals().map { list -> list.map { it.toDomain() } }
    val favoriteMealsFlow: Flow<List<MealWithItems>> =
        mealDao.observeFavoriteMeals().map { list -> list.map { it.toDomain() } }
    val allWeightsFlow: Flow<List<WeightEntryModel>> =
        weightDao.observeAllWeights().map { list -> list.map { it.toDomain() } }
    val savedFoodsFlow: Flow<List<SavedFoodModel>> =
        savedFoodDao.observeAllSavedFoods().map { list -> list.map { it.toDomain() } }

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
        val savedId = mealDao.saveMealWithItems(mealEntity, meal.items.map { it.toEntity() })
        insertSavedFoodsIfNotDuplicate(meal.items)
        return savedId
    }

    /**
     * Checks each food item at insert time against existing Saved Foods.
     * Any item whose normalized tokens overlap an existing entry (e.g. "bread" vs "algerian bread")
     * is automatically skipped so the existing saved item is preserved without redundancy.
     */
    suspend fun insertSavedFoodsIfNotDuplicate(items: List<FoodItemModel>) {
        if (items.isEmpty()) return
        val existing = savedFoodDao.getAllSavedFoodsOnce()
        val existingNames = existing.mapTo(mutableListOf()) { it.name }
        val now = System.currentTimeMillis()
        for ((offset, item) in items.withIndex()) {
            val cleanName = item.name.trim()
            if (cleanName.isBlank()) continue
            val normalizedKey = FoodNameDeduplicator.normalizeKey(cleanName)
            if (normalizedKey.isBlank()) continue
            if (!FoodNameDeduplicator.isDuplicateOverlap(cleanName, existingNames)) {
                savedFoodDao.insertSavedFood(
                    item.toSavedFoodEntity(
                        normalizedKey = normalizedKey,
                        createdAtEpochMs = now + offset
                    )
                )
                existingNames.add(cleanName)
            }
        }
    }

    suspend fun backfillSavedFoodsFromHistoryIfEmpty() {
        if (savedFoodDao.getAllSavedFoodsOnce().isNotEmpty()) return
        val meals = allMealsFlow.first()
        if (meals.isEmpty()) return
        val historicalItems = meals.flatMap { it.items }
        insertSavedFoodsIfNotDuplicate(historicalItems)
    }

    suspend fun deleteSavedFood(id: Long) {
        savedFoodDao.deleteSavedFoodById(id)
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
        savedFoodDao.clearAllSavedFoods()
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
                        String.format(java.util.Locale.US, "%.1f", item.quantityGrams),
                        String.format(java.util.Locale.US, "%.1f", item.calories),
                        String.format(java.util.Locale.US, "%.1f", item.proteinG),
                        String.format(java.util.Locale.US, "%.1f", item.carbsG),
                        String.format(java.util.Locale.US, "%.1f", item.fatG),
                        String.format(java.util.Locale.US, "%.1f", item.saturatedFatG),
                        String.format(java.util.Locale.US, "%.1f", item.fiberG),
                        String.format(java.util.Locale.US, "%.1f", item.sugarG),
                        String.format(java.util.Locale.US, "%.1f", item.sodiumMg),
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
