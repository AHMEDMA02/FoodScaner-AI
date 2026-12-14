package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1")
    suspend fun getProfileOnce(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UserProfileEntity)

    @Query("DELETE FROM user_profile")
    suspend fun clearAll()
}

@Dao
interface MealDao {
    @Transaction
    @Query("SELECT * FROM meals ORDER BY timestampEpochMs DESC")
    fun observeAllMeals(): Flow<List<MealWithItemsEntity>>

    @Transaction
    @Query("SELECT * FROM meals WHERE isFavorite = 1 ORDER BY timestampEpochMs DESC")
    fun observeFavoriteMeals(): Flow<List<MealWithItemsEntity>>

    @Transaction
    @Query("SELECT * FROM meals WHERE timestampEpochMs BETWEEN :startMs AND :endMs ORDER BY timestampEpochMs ASC")
    fun observeMealsInRange(startMs: Long, endMs: Long): Flow<List<MealWithItemsEntity>>

    @Transaction
    @Query("SELECT * FROM meals WHERE id = :mealId")
    suspend fun getMealById(mealId: Long): MealWithItemsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeal(meal: MealEntity): Long

    @Update
    suspend fun updateMeal(meal: MealEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFoodItems(items: List<FoodItemEntity>)

    @Query("DELETE FROM food_items WHERE mealId = :mealId")
    suspend fun deleteItemsForMeal(mealId: Long)

    @Query("DELETE FROM meals WHERE id = :mealId")
    suspend fun deleteMealById(mealId: Long)

    @Query("UPDATE meals SET isFavorite = :isFavorite WHERE id = :mealId")
    suspend fun setFavorite(mealId: Long, isFavorite: Boolean)

    @Query("DELETE FROM meals")
    suspend fun clearAllMeals()

    @Transaction
    suspend fun saveMealWithItems(meal: MealEntity, items: List<FoodItemEntity>): Long {
        val mealId = if (meal.id == 0L) {
            insertMeal(meal)
        } else {
            updateMeal(meal)
            deleteItemsForMeal(meal.id)
            meal.id
        }
        val boundItems = items.map { it.copy(id = 0L, mealId = mealId) }
        insertFoodItems(boundItems)
        return mealId
    }
}

@Dao
interface WeightEntryDao {
    @Query("SELECT * FROM weight_entries ORDER BY recordedAtEpochMs ASC")
    fun observeAllWeights(): Flow<List<WeightEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWeight(entry: WeightEntryEntity): Long

    @Query("DELETE FROM weight_entries WHERE id = :id")
    suspend fun deleteWeightById(id: Long)

    @Query("DELETE FROM weight_entries")
    suspend fun clearAllWeights()
}

@Dao
interface SavedFoodDao {
    @Query("SELECT * FROM saved_foods ORDER BY createdAtEpochMs DESC")
    fun observeAllSavedFoods(): Flow<List<SavedFoodEntity>>

    @Query("SELECT * FROM saved_foods ORDER BY createdAtEpochMs DESC")
    suspend fun getAllSavedFoodsOnce(): List<SavedFoodEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSavedFood(food: SavedFoodEntity): Long

    @Query("DELETE FROM saved_foods WHERE id = :id")
    suspend fun deleteSavedFoodById(id: Long)

    @Query("DELETE FROM saved_foods")
    suspend fun clearAllSavedFoods()
}

@Database(
    entities = [
        UserProfileEntity::class,
        MealEntity::class,
        FoodItemEntity::class,
        WeightEntryEntity::class,
        SavedFoodEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class FoodScanerDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun mealDao(): MealDao
    abstract fun weightEntryDao(): WeightEntryDao
    abstract fun savedFoodDao(): SavedFoodDao

    companion object {
        @Volatile
        private var INSTANCE: FoodScanerDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_foods` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `normalizedKey` TEXT NOT NULL,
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
                        `createdAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_saved_foods_normalizedKey` ON `saved_foods` (`normalizedKey`)"
                )
            }
        }

        fun getInstance(context: Context): FoodScanerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FoodScanerDatabase::class.java,
                    "foodscaner_nutrition.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
