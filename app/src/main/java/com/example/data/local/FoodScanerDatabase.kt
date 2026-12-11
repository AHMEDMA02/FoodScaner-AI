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

@Database(
    entities = [
        UserProfileEntity::class,
        MealEntity::class,
        FoodItemEntity::class,
        WeightEntryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class FoodScanerDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun mealDao(): MealDao
    abstract fun weightEntryDao(): WeightEntryDao

    companion object {
        @Volatile
        private var INSTANCE: FoodScanerDatabase? = null

        fun getInstance(context: Context): FoodScanerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FoodScanerDatabase::class.java,
                    "foodscaner_nutrition.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
