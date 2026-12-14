package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.data.model.ActivityLevel
import com.example.data.model.FitnessGoal
import com.example.data.model.FoodItemModel
import com.example.data.model.FoodSourceType
import com.example.data.model.MealCategory
import com.example.data.model.MealWithItems
import com.example.data.model.SavedFoodModel
import com.example.data.model.Sex
import com.example.data.model.UnitSystem
import com.example.data.model.UserProfileModel
import com.example.data.model.WeightEntryModel

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val name: String,
    val age: Int,
    val sex: String,
    val heightCm: Double,
    val currentWeightKg: Double,
    val startingWeightKg: Double,
    val bodyFatPercent: Double?,
    val activityLevel: String,
    val fitnessGoal: String,
    val targetWeightKg: Double,
    val unitSystem: String,
    val calorieAdjustment: Int,
    val targetCalories: Int,
    val targetProteinG: Int,
    val targetCarbsG: Int,
    val targetFatG: Int,
    val targetFiberG: Int,
    val targetSugarG: Int,
    val onboardingCompleted: Boolean
)

@Entity(tableName = "meals")
data class MealEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val category: String,
    val title: String,
    val timestampEpochMs: Long,
    val notes: String,
    val isFavorite: Boolean,
    val sourceType: String,
    val providerUsed: String?
)

@Entity(
    tableName = "food_items",
    foreignKeys = [
        ForeignKey(
            entity = MealEntity::class,
            parentColumns = ["id"],
            childColumns = ["mealId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["mealId"])]
)
data class FoodItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mealId: Long,
    val name: String,
    val brand: String,
    val ingredients: String,
    val cookingMethod: String,
    val quantityGrams: Double,
    val calories: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val saturatedFatG: Double,
    val fiberG: Double,
    val sugarG: Double,
    val sodiumMg: Double,
    val isVerifiedNutrition: Boolean,
    val barcode: String?,
    val baseCaloriesPer100g: Double?,
    val baseProteinPer100g: Double?,
    val baseCarbsPer100g: Double?,
    val baseFatPer100g: Double?,
    val baseSatFatPer100g: Double?,
    val baseFiberPer100g: Double?,
    val baseSugarPer100g: Double?,
    val baseSodiumMgPer100g: Double?
)

data class MealWithItemsEntity(
    @Embedded val meal: MealEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "mealId"
    )
    val items: List<FoodItemEntity>
)

@Entity(tableName = "weight_entries")
data class WeightEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val weightKg: Double,
    val recordedAtEpochMs: Long,
    val note: String
)

@Entity(
    tableName = "saved_foods",
    indices = [Index(value = ["normalizedKey"])]
)
data class SavedFoodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val normalizedKey: String,
    val name: String,
    val brand: String,
    val ingredients: String,
    val cookingMethod: String,
    val quantityGrams: Double,
    val calories: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val saturatedFatG: Double,
    val fiberG: Double,
    val sugarG: Double,
    val sodiumMg: Double,
    val isVerifiedNutrition: Boolean,
    val barcode: String?,
    val baseCaloriesPer100g: Double?,
    val baseProteinPer100g: Double?,
    val baseCarbsPer100g: Double?,
    val baseFatPer100g: Double?,
    val baseSatFatPer100g: Double?,
    val baseFiberPer100g: Double?,
    val baseSugarPer100g: Double?,
    val baseSodiumMgPer100g: Double?,
    val createdAtEpochMs: Long
)

fun UserProfileEntity.toDomain(): UserProfileModel = UserProfileModel(
    id = id,
    name = name,
    age = age,
    sex = runCatching { Sex.valueOf(sex) }.getOrDefault(Sex.MALE),
    heightCm = heightCm,
    currentWeightKg = currentWeightKg,
    startingWeightKg = startingWeightKg,
    bodyFatPercent = bodyFatPercent,
    activityLevel = runCatching { ActivityLevel.valueOf(activityLevel) }
        .getOrDefault(ActivityLevel.MODERATELY_ACTIVE),
    fitnessGoal = runCatching { FitnessGoal.valueOf(fitnessGoal) }
        .getOrDefault(FitnessGoal.MAINTENANCE),
    targetWeightKg = targetWeightKg,
    unitSystem = runCatching { UnitSystem.valueOf(unitSystem) }.getOrDefault(UnitSystem.METRIC),
    calorieAdjustment = calorieAdjustment,
    targetCalories = targetCalories,
    targetProteinG = targetProteinG,
    targetCarbsG = targetCarbsG,
    targetFatG = targetFatG,
    targetFiberG = targetFiberG,
    targetSugarG = targetSugarG,
    onboardingCompleted = onboardingCompleted
)

fun UserProfileModel.toEntity(): UserProfileEntity = UserProfileEntity(
    id = id,
    name = name,
    age = age,
    sex = sex.name,
    heightCm = heightCm,
    currentWeightKg = currentWeightKg,
    startingWeightKg = startingWeightKg,
    bodyFatPercent = bodyFatPercent,
    activityLevel = activityLevel.name,
    fitnessGoal = fitnessGoal.name,
    targetWeightKg = targetWeightKg,
    unitSystem = unitSystem.name,
    calorieAdjustment = calorieAdjustment,
    targetCalories = targetCalories,
    targetProteinG = targetProteinG,
    targetCarbsG = targetCarbsG,
    targetFatG = targetFatG,
    targetFiberG = targetFiberG,
    targetSugarG = targetSugarG,
    onboardingCompleted = onboardingCompleted
)

fun FoodItemEntity.toDomain(): FoodItemModel = FoodItemModel(
    id = id,
    mealId = mealId,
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

fun FoodItemModel.toEntity(mealIdOverride: Long = mealId): FoodItemEntity = FoodItemEntity(
    id = id,
    mealId = mealIdOverride,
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

fun MealWithItemsEntity.toDomain(): MealWithItems = MealWithItems(
    id = meal.id,
    category = runCatching { MealCategory.valueOf(meal.category) }.getOrDefault(MealCategory.LUNCH),
    title = meal.title,
    timestampEpochMs = meal.timestampEpochMs,
    notes = meal.notes,
    isFavorite = meal.isFavorite,
    sourceType = runCatching { FoodSourceType.valueOf(meal.sourceType) }
        .getOrDefault(FoodSourceType.MANUAL),
    providerUsed = meal.providerUsed,
    items = items.map { it.toDomain() }
)

fun WeightEntryEntity.toDomain(): WeightEntryModel = WeightEntryModel(
    id = id,
    weightKg = weightKg,
    recordedAtEpochMs = recordedAtEpochMs,
    note = note
)

fun WeightEntryModel.toEntity(): WeightEntryEntity = WeightEntryEntity(
    id = id,
    weightKg = weightKg,
    recordedAtEpochMs = recordedAtEpochMs,
    note = note
)

fun SavedFoodEntity.toDomain(): SavedFoodModel = SavedFoodModel(
    id = id,
    normalizedKey = normalizedKey,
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
    baseSodiumMgPer100g = baseSodiumMgPer100g,
    createdAtEpochMs = createdAtEpochMs
)

fun FoodItemModel.toSavedFoodEntity(
    normalizedKey: String,
    createdAtEpochMs: Long = System.currentTimeMillis()
): SavedFoodEntity = SavedFoodEntity(
    id = 0L,
    normalizedKey = normalizedKey,
    name = name.trim(),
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
    baseSodiumMgPer100g = baseSodiumMgPer100g,
    createdAtEpochMs = createdAtEpochMs
)
