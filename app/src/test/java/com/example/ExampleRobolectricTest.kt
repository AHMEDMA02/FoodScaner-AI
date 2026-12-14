package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FoodScanerDatabase
import com.example.data.local.NutritionRepository
import com.example.data.model.FoodItemModel
import com.example.data.model.FoodSourceType
import com.example.data.model.MealCategory
import com.example.data.model.MealWithItems
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("FoodScaner AI", appName)
    }

    @Test
    fun `room repository saves meal and exports without credentials`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, FoodScanerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = NutritionRepository(db)
            val mealId = repo.saveMeal(
                MealWithItems(
                    category = MealCategory.BREAKFAST,
                    title = "Oatmeal & Berries",
                    timestampEpochMs = 1_700_000_000_000L,
                    sourceType = FoodSourceType.AI_TEXT,
                    providerUsed = "GEMINI (gemini-2.5-flash)",
                    items = listOf(
                        FoodItemModel(
                            name = "Rolled oats",
                            quantityGrams = 80.0,
                            calories = 300.0,
                            proteinG = 10.0,
                            carbsG = 54.0,
                            fatG = 5.0,
                            saturatedFatG = 1.0,
                            fiberG = 8.0,
                            sugarG = 1.0,
                            sodiumMg = 2.0
                        )
                    )
                )
            )
            val meals = repo.allMealsFlow.first()
            assertEquals(1, meals.size)
            assertEquals(mealId, meals[0].id)
            assertEquals(300.0, meals[0].totalCalories, 0.01)

            val json = repo.exportNutritionJson()
            assertFalse(json.contains("AIza"))
            assertTrue(json.contains("\"credentialsIncluded\": false"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `saved foods deduplication skips overlapping items at insert time`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, FoodScanerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = NutritionRepository(db)
            repo.saveMeal(
                MealWithItems(
                    category = MealCategory.BREAKFAST,
                    title = "Morning Toast",
                    timestampEpochMs = 1_700_000_000_000L,
                    sourceType = FoodSourceType.MANUAL,
                    items = listOf(
                        FoodItemModel(
                            name = "Bread",
                            quantityGrams = 50.0,
                            calories = 130.0,
                            proteinG = 4.5,
                            carbsG = 25.0,
                            fatG = 1.0,
                            saturatedFatG = 0.2,
                            fiberG = 1.5,
                            sugarG = 2.0,
                            sodiumMg = 240.0
                        ),
                        FoodItemModel(
                            name = "خبز",
                            quantityGrams = 60.0,
                            calories = 155.0,
                            proteinG = 5.0,
                            carbsG = 30.0,
                            fatG = 1.2,
                            saturatedFatG = 0.3,
                            fiberG = 1.8,
                            sugarG = 2.0,
                            sodiumMg = 260.0
                        )
                    )
                )
            )
            // Insert overlapping names plus one genuinely new food
            repo.saveMeal(
                MealWithItems(
                    category = MealCategory.LUNCH,
                    title = "Lunch Side",
                    timestampEpochMs = 1_700_003_600_000L,
                    sourceType = FoodSourceType.AI_TEXT,
                    items = listOf(
                        FoodItemModel(
                            name = "Algerian bread",
                            quantityGrams = 100.0,
                            calories = 265.0,
                            proteinG = 9.0,
                            carbsG = 51.0,
                            fatG = 2.0,
                            saturatedFatG = 0.4,
                            fiberG = 3.0,
                            sugarG = 3.0,
                            sodiumMg = 450.0
                        ),
                        FoodItemModel(
                            name = "خبز جزائري",
                            quantityGrams = 100.0,
                            calories = 265.0,
                            proteinG = 9.0,
                            carbsG = 51.0,
                            fatG = 2.0,
                            saturatedFatG = 0.4,
                            fiberG = 3.0,
                            sugarG = 3.0,
                            sodiumMg = 450.0
                        ),
                        FoodItemModel(
                            name = "Olive oil",
                            quantityGrams = 15.0,
                            calories = 120.0,
                            proteinG = 0.0,
                            carbsG = 0.0,
                            fatG = 14.0,
                            saturatedFatG = 2.0,
                            fiberG = 0.0,
                            sugarG = 0.0,
                            sodiumMg = 0.0
                        )
                    )
                )
            )
            val savedFoods = repo.savedFoodsFlow.first()
            assertEquals(3, savedFoods.size)
            val names = savedFoods.map { it.name }.toSet()
            assertTrue(names.contains("Bread"))
            assertTrue(names.contains("خبز"))
            assertTrue(names.contains("Olive oil"))
            assertFalse(names.contains("Algerian bread"))
            assertFalse(names.contains("خبز جزائري"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `arabic configuration resolves localized strings properly`() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val config = android.content.res.Configuration(base.resources.configuration).apply {
            setLocale(java.util.Locale.forLanguageTag("ar"))
        }
        val arContext = base.createConfigurationContext(config)
        val savedFoodsTitle = arContext.getString(R.string.saved_foods_title)
        assertTrue(savedFoodsTitle.any { it in '\u0600'..'\u06FF' })
    }

    @Test
    fun `room migration 1 to 2 preserves v1 data and backfills saved foods cleanly`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_v1_v2.db"
        context.deleteDatabase(dbName)
        val helper = object : android.database.sqlite.SQLiteOpenHelper(context, dbName, null, 1) {
            override fun onCreate(db: android.database.sqlite.SQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_profile` (
                        `id` INTEGER NOT NULL PRIMARY KEY,
                        `name` TEXT NOT NULL,
                        `age` INTEGER NOT NULL,
                        `sex` TEXT NOT NULL,
                        `heightCm` REAL NOT NULL,
                        `currentWeightKg` REAL NOT NULL,
                        `startingWeightKg` REAL NOT NULL,
                        `bodyFatPercent` REAL,
                        `activityLevel` TEXT NOT NULL,
                        `fitnessGoal` TEXT NOT NULL,
                        `targetWeightKg` REAL NOT NULL,
                        `unitSystem` TEXT NOT NULL,
                        `calorieAdjustment` INTEGER NOT NULL,
                        `targetCalories` INTEGER NOT NULL,
                        `targetProteinG` INTEGER NOT NULL,
                        `targetCarbsG` INTEGER NOT NULL,
                        `targetFatG` INTEGER NOT NULL,
                        `targetFiberG` INTEGER NOT NULL,
                        `targetSugarG` INTEGER NOT NULL,
                        `onboardingCompleted` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `meals` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `category` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `timestampEpochMs` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `providerUsed` TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `food_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `mealId` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        `brand` TEXT NOT NULL,
                        `ingredients` TEXT NOT NULL,
                        `cookingMethod` TEXT NOT NULL,
                        `quantityGrams` REAL NOT NULL,
                        `calories` REAL NOT NULL,
                        `proteinG` REAL NOT NULL,
                        `carbsG` REAL NOT NULL,
                        `fatG` REAL NOT NULL,
                        `saturatedFatG` REAL NOT NULL,
                        `fiberG` REAL NOT NULL,
                        `sugarG` REAL NOT NULL,
                        `sodiumMg` REAL NOT NULL,
                        `isVerifiedNutrition` INTEGER NOT NULL,
                        `barcode` TEXT,
                        `baseCaloriesPer100g` REAL,
                        `baseProteinPer100g` REAL,
                        `baseCarbsPer100g` REAL,
                        `baseFatPer100g` REAL,
                        `baseSatFatPer100g` REAL,
                        `baseFiberPer100g` REAL,
                        `baseSugarPer100g` REAL,
                        `baseSodiumMgPer100g` REAL,
                        FOREIGN KEY(`mealId`) REFERENCES `meals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_food_items_mealId` ON `food_items` (`mealId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `weight_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `weightKg` REAL NOT NULL,
                        `recordedAtEpochMs` INTEGER NOT NULL,
                        `note` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `user_profile` VALUES (1, 'Ahmed', 28, 'MALE', 178.0, 76.0, 76.0, NULL, 'MODERATELY_ACTIVE', 'MAINTENANCE', 76.0, 'METRIC', 0, 2400, 150, 270, 80, 30, 50, 1)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `meals` VALUES (1, 'BREAKFAST', 'Morning Bread', 1700000000000, '', 0, 'MANUAL', NULL)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `food_items` VALUES (1, 1, 'Bread', '', '', '', 60.0, 150.0, 5.0, 30.0, 1.0, 0.2, 1.5, 2.0, 250.0, 0, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL)
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: android.database.sqlite.SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        helper.writableDatabase.close()
        helper.close()

        val roomDb = Room.databaseBuilder(context, FoodScanerDatabase::class.java, dbName)
            .addMigrations(FoodScanerDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = NutritionRepository(roomDb)
            val profile = repo.profileFlow.first()
            assertEquals("Ahmed", profile?.name)
            assertEquals(true, profile?.onboardingCompleted)

            repo.backfillSavedFoodsFromHistoryIfEmpty()
            val savedFoods = repo.savedFoodsFlow.first()
            assertEquals(1, savedFoods.size)
            assertEquals("Bread", savedFoods[0].name)
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
