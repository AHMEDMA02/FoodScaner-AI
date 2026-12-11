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
}
