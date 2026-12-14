package com.example.domain

import com.example.data.model.ActivityLevel
import com.example.data.model.DailyNutritionSummary
import com.example.data.model.FitnessGoal
import com.example.data.model.MealWithItems
import com.example.data.model.NutritionTargets
import com.example.data.model.Sex
import com.example.data.model.UnitSystem
import com.example.data.model.WeightEntryModel
import java.util.Calendar
import kotlin.math.max
import kotlin.math.roundToInt

data class WeightProgressSummary(
    val currentWeightKg: Double,
    val startingWeightKg: Double,
    val targetWeightKg: Double,
    val totalChangeKg: Double,
    val weeklyChangeKg: Double,
    val monthlyChangeKg: Double,
    val progressFraction: Float
)

object NutritionCalculator {

    const val DEFAULT_BULKING_SURPLUS_KCAL = 350
    const val DEFAULT_CUTTING_DEFICIT_KCAL = -450
    const val DEFAULT_MAINTENANCE_ADJUST_KCAL = 0
    private const val MIN_SAFE_CALORIES = 1200

    /**
     * Mifflin-St Jeor equation for estimated Basal Metabolic Rate (kcal/day).
     */
    fun calculateBmr(
        weightKg: Double,
        heightCm: Double,
        age: Int,
        sex: Sex
    ): Int {
        val base = (10.0 * weightKg) + (6.25 * heightCm) - (5.0 * age)
        val raw = when (sex) {
            Sex.MALE -> base + 5.0
            Sex.FEMALE -> base - 161.0
        }
        return raw.roundToInt().coerceAtLeast(800)
    }

    fun calculateTdee(bmr: Int, activityLevel: ActivityLevel): Int {
        return (bmr * activityLevel.multiplier).roundToInt().coerceAtLeast(1000)
    }

    fun defaultAdjustmentForGoal(goal: FitnessGoal): Int = when (goal) {
        FitnessGoal.BULKING -> DEFAULT_BULKING_SURPLUS_KCAL
        FitnessGoal.CUTTING -> DEFAULT_CUTTING_DEFICIT_KCAL
        FitnessGoal.MAINTENANCE -> DEFAULT_MAINTENANCE_ADJUST_KCAL
        FitnessGoal.CUSTOM -> 0
    }

    fun calculateRecommendedTargets(
        weightKg: Double,
        heightCm: Double,
        age: Int,
        sex: Sex,
        activityLevel: ActivityLevel,
        goal: FitnessGoal,
        customAdjustmentKcal: Int? = null
    ): NutritionTargets {
        val bmr = calculateBmr(weightKg, heightCm, age, sex)
        val tdee = calculateTdee(bmr, activityLevel)
        val adjustment = customAdjustmentKcal ?: defaultAdjustmentForGoal(goal)
        val targetCalories = (tdee + adjustment).coerceAtLeast(MIN_SAFE_CALORIES)

        val proteinPerKg = when (goal) {
            FitnessGoal.CUTTING -> 2.2
            FitnessGoal.BULKING -> 2.0
            FitnessGoal.MAINTENANCE, FitnessGoal.CUSTOM -> 1.8
        }
        val fatFraction = when (goal) {
            FitnessGoal.BULKING -> 0.25
            FitnessGoal.CUTTING -> 0.27
            FitnessGoal.MAINTENANCE, FitnessGoal.CUSTOM -> 0.28
        }

        val proteinG = (weightKg * proteinPerKg).roundToInt().coerceIn(50, 350)
        val fatG = ((targetCalories * fatFraction) / 9.0).roundToInt().coerceIn(30, 180)
        val remainingKcalForCarbs = max(200, targetCalories - (proteinG * 4) - (fatG * 9))
        val carbsG = (remainingKcalForCarbs / 4.0).roundToInt().coerceAtLeast(50)
        val fiberG = ((targetCalories / 1000.0) * 14.0).roundToInt().coerceIn(20, 60)
        val sugarG = ((targetCalories * 0.10) / 4.0).roundToInt().coerceIn(20, 90)

        return NutritionTargets(
            bmr = bmr,
            tdee = tdee,
            targetCalories = targetCalories,
            proteinG = proteinG,
            carbsG = carbsG,
            fatG = fatG,
            fiberG = fiberG,
            sugarG = sugarG,
            adjustmentKcal = adjustment
        )
    }

    fun kgToLbs(kg: Double): Double = kg * 2.20462262
    fun lbsToKg(lbs: Double): Double = lbs / 2.20462262
    fun cmToInches(cm: Double): Double = cm / 2.54
    fun inchesToCm(inches: Double): Double = inches * 2.54

    fun formatWeight(kg: Double, unitSystem: UnitSystem): String {
        return when (unitSystem) {
            UnitSystem.METRIC -> java.lang.String.format(java.util.Locale.US, "%.1f kg", kg)
            UnitSystem.IMPERIAL -> java.lang.String.format(java.util.Locale.US, "%.1f lb", kgToLbs(kg))
        }
    }

    fun formatHeight(cm: Double, unitSystem: UnitSystem): String {
        return when (unitSystem) {
            UnitSystem.METRIC -> java.lang.String.format(java.util.Locale.US, "%.0f cm", cm)
            UnitSystem.IMPERIAL -> {
                val totalInches = cmToInches(cm).roundToInt()
                val feet = totalInches / 12
                val inches = totalInches % 12
                "${feet}ft ${inches}in"
            }
        }
    }

    /**
     * Converts a timestamp in epoch milliseconds to a timezone-accurate local calendar epoch day.
     * Projecting local Year/Month/Day onto UTC midnight avoids the 1-day backward truncation bug
     * in positive UTC offsets when dividing local midnight epoch milliseconds by 86,400,000.
     */
    fun epochDayOf(
        timestampMs: Long,
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Long {
        val localCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = timestampMs
        }
        val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                localCal.get(Calendar.YEAR),
                localCal.get(Calendar.MONTH),
                localCal.get(Calendar.DAY_OF_MONTH),
                0,
                0,
                0
            )
            set(Calendar.MILLISECOND, 0)
        }
        return utcCal.timeInMillis / MILLIS_PER_DAY
    }

    /**
     * Returns local midnight epoch milliseconds for a given local calendar epoch day.
     */
    fun dayStartMillis(
        epochDay: Long,
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Long {
        val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * MILLIS_PER_DAY
        }
        val localCal = Calendar.getInstance(timeZone).apply {
            clear()
            set(
                utcCal.get(Calendar.YEAR),
                utcCal.get(Calendar.MONTH),
                utcCal.get(Calendar.DAY_OF_MONTH),
                0,
                0,
                0
            )
            set(Calendar.MILLISECOND, 0)
        }
        return localCal.timeInMillis
    }

    /**
     * Builds a meal timestamp for [targetEpochDay] using the current local clock time,
     * returning [nowMs] verbatim when [targetEpochDay] is today.
     */
    fun composeTimestampForDay(
        targetEpochDay: Long,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Long {
        if (targetEpochDay == epochDayOf(nowMs, timeZone)) {
            return nowMs
        }
        val dayUtc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = targetEpochDay * MILLIS_PER_DAY
        }
        val nowLocal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
        }
        val combined = Calendar.getInstance(timeZone).apply {
            clear()
            set(
                dayUtc.get(Calendar.YEAR),
                dayUtc.get(Calendar.MONTH),
                dayUtc.get(Calendar.DAY_OF_MONTH),
                nowLocal.get(Calendar.HOUR_OF_DAY),
                nowLocal.get(Calendar.MINUTE),
                nowLocal.get(Calendar.SECOND)
            )
            set(Calendar.MILLISECOND, 0)
        }
        return combined.timeInMillis
    }

    fun summarizeDay(epochDay: Long, meals: List<MealWithItems>): DailyNutritionSummary {
        val dayMeals = meals.filter { epochDayOf(it.timestampEpochMs) == epochDay }
        return DailyNutritionSummary(
            dateEpochDay = epochDay,
            calories = dayMeals.sumOf { it.totalCalories },
            proteinG = dayMeals.sumOf { it.totalProteinG },
            carbsG = dayMeals.sumOf { it.totalCarbsG },
            fatG = dayMeals.sumOf { it.totalFatG },
            saturatedFatG = dayMeals.sumOf { it.totalSaturatedFatG },
            fiberG = dayMeals.sumOf { it.totalFiberG },
            sugarG = dayMeals.sumOf { it.totalSugarG },
            sodiumMg = dayMeals.sumOf { it.totalSodiumMg },
            mealCount = dayMeals.size
        )
    }

    fun summarizeRange(
        endEpochDay: Long,
        dayCount: Int,
        meals: List<MealWithItems>
    ): List<DailyNutritionSummary> {
        val startEpochDay = endEpochDay - (dayCount - 1)
        val grouped = meals.groupBy { epochDayOf(it.timestampEpochMs) }
        return (startEpochDay..endEpochDay).map { day ->
            val dayMeals = grouped[day].orEmpty()
            DailyNutritionSummary(
                dateEpochDay = day,
                calories = dayMeals.sumOf { it.totalCalories },
                proteinG = dayMeals.sumOf { it.totalProteinG },
                carbsG = dayMeals.sumOf { it.totalCarbsG },
                fatG = dayMeals.sumOf { it.totalFatG },
                saturatedFatG = dayMeals.sumOf { it.totalSaturatedFatG },
                fiberG = dayMeals.sumOf { it.totalFiberG },
                sugarG = dayMeals.sumOf { it.totalSugarG },
                sodiumMg = dayMeals.sumOf { it.totalSodiumMg },
                mealCount = dayMeals.size
            )
        }
    }

    fun calculateWeightProgress(
        entries: List<WeightEntryModel>,
        fallbackCurrentKg: Double,
        fallbackStartKg: Double,
        targetWeightKg: Double,
        nowMs: Long = System.currentTimeMillis()
    ): WeightProgressSummary {
        val sorted = entries.sortedBy { it.recordedAtEpochMs }
        val current = sorted.lastOrNull()?.weightKg ?: fallbackCurrentKg
        val start = sorted.firstOrNull()?.weightKg ?: fallbackStartKg
        val totalChange = current - start

        val weekAgoMs = nowMs - (7L * MILLIS_PER_DAY)
        val monthAgoMs = nowMs - (30L * MILLIS_PER_DAY)

        val weekBaseline = sorted.lastOrNull { it.recordedAtEpochMs <= weekAgoMs }?.weightKg
            ?: sorted.firstOrNull()?.weightKg
            ?: current
        val monthBaseline = sorted.lastOrNull { it.recordedAtEpochMs <= monthAgoMs }?.weightKg
            ?: sorted.firstOrNull()?.weightKg
            ?: current

        val totalDeltaNeeded = targetWeightKg - start
        val fraction = if (kotlin.math.abs(totalDeltaNeeded) < 0.1) {
            1f
        } else {
            ((current - start) / totalDeltaNeeded).toFloat().coerceIn(0f, 1f)
        }

        return WeightProgressSummary(
            currentWeightKg = current,
            startingWeightKg = start,
            targetWeightKg = targetWeightKg,
            totalChangeKg = totalChange,
            weeklyChangeKg = current - weekBaseline,
            monthlyChangeKg = current - monthBaseline,
            progressFraction = fraction
        )
    }

    private const val MILLIS_PER_DAY = 86_400_000L
}
