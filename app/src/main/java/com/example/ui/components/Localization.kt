package com.example.ui.components

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.R
import com.example.data.model.ActivityLevel
import com.example.data.model.AppLanguage
import com.example.data.model.FitnessGoal
import com.example.data.model.MealCategory
import com.example.data.model.UnitSystem
import com.example.data.remote.AiProviderError
import com.example.domain.NutritionCalculator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

val LocalAppResources = staticCompositionLocalOf<Resources> {
    error("LocalAppResources not provided")
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }

fun Context.createLocalizedContext(language: AppLanguage): Context {
    val locale = Locale(language.code)
    val config = Configuration(resources.configuration).apply {
        setLocale(locale)
        setLayoutDirection(locale)
    }
    return createConfigurationContext(config)
}

@Composable
fun ProvideAppLocalization(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val localizedContext = remember(language, baseContext) {
        baseContext.createLocalizedContext(language)
    }
    val direction = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(
        LocalAppResources provides localizedContext.resources,
        LocalAppLanguage provides language,
        LocalConfiguration provides localizedContext.resources.configuration,
        LocalLayoutDirection provides direction,
        content = content
    )
}

@Composable
@ReadOnlyComposable
fun appString(@StringRes id: Int): String = LocalAppResources.current.getString(id)

@Composable
@ReadOnlyComposable
fun appString(@StringRes id: Int, vararg formatArgs: Any): String =
    LocalAppResources.current.getString(id, *formatArgs)

@Composable
fun localizedDateText(epochMs: Long, pattern: String = "EEE, d MMM yyyy"): String {
    val lang = LocalAppLanguage.current
    val locale = remember(lang) { Locale(lang.code) }
    val formatter = remember(pattern, locale) { SimpleDateFormat(pattern, locale) }
    return formatter.format(Date(epochMs))
}

@Composable
fun localizedTimeText(epochMs: Long): String {
    val lang = LocalAppLanguage.current
    val locale = remember(lang) { Locale(lang.code) }
    val formatter = remember(locale) { SimpleDateFormat("HH:mm", locale) }
    return formatter.format(Date(epochMs))
}

@Composable
fun localizedWeightText(weightKg: Double, unitSystem: UnitSystem): String {
    val (value, unitRes) = if (unitSystem == UnitSystem.METRIC) {
        weightKg to R.string.unit_kg
    } else {
        NutritionCalculator.kgToLbs(weightKg) to R.string.unit_lb
    }
    return "${String.format(Locale.US, "%.1f", value)} ${appString(unitRes)}"
}

@Composable
fun localizedHeightText(heightCm: Double, unitSystem: UnitSystem): String {
    return if (unitSystem == UnitSystem.METRIC) {
        "${heightCm.roundToInt()} ${appString(R.string.unit_cm)}"
    } else {
        val totalInches = NutritionCalculator.cmToInches(heightCm).roundToInt()
        appString(R.string.unit_ft_in, totalInches / 12, totalInches % 12)
    }
}

@Composable
fun mealCategoryLabel(category: MealCategory): String = when (category) {
    MealCategory.BREAKFAST -> appString(R.string.meal_cat_breakfast)
    MealCategory.LUNCH -> appString(R.string.meal_cat_lunch)
    MealCategory.DINNER -> appString(R.string.meal_cat_dinner)
    MealCategory.SNACK -> appString(R.string.meal_cat_snack)
}

@Composable
fun activityLevelLabel(level: ActivityLevel): String = when (level) {
    ActivityLevel.SEDENTARY -> appString(R.string.activity_sedentary)
    ActivityLevel.LIGHTLY_ACTIVE -> appString(R.string.activity_light)
    ActivityLevel.MODERATELY_ACTIVE -> appString(R.string.activity_moderate)
    ActivityLevel.VERY_ACTIVE -> appString(R.string.activity_very)
    ActivityLevel.EXTREMELY_ACTIVE -> appString(R.string.activity_extreme)
}

@Composable
fun fitnessGoalLabel(goal: FitnessGoal): String = when (goal) {
    FitnessGoal.BULKING -> appString(R.string.goal_bulking)
    FitnessGoal.CUTTING -> appString(R.string.goal_cutting)
    FitnessGoal.MAINTENANCE -> appString(R.string.goal_maintenance)
    FitnessGoal.CUSTOM -> appString(R.string.goal_custom)
}

@Composable
fun aiErrorMessage(error: AiProviderError): String {
    val base = when (error.kind) {
        AiProviderError.Kind.NO_PROVIDER_CONFIGURED -> appString(R.string.err_ai_none_configured)
        AiProviderError.Kind.MISSING_KEY -> appString(R.string.err_ai_missing_key)
        AiProviderError.Kind.INVALID_KEY -> appString(R.string.err_ai_invalid_key)
        AiProviderError.Kind.UNSUPPORTED_MODEL -> appString(R.string.err_ai_unsupported_model)
        AiProviderError.Kind.IMAGE_NOT_SUPPORTED -> appString(R.string.err_ai_image_unsupported)
        AiProviderError.Kind.IMAGE_PROCESSING_FAILED -> appString(R.string.err_image_processing_failed)
        AiProviderError.Kind.QUOTA_EXHAUSTED -> appString(R.string.err_ai_quota)
        AiProviderError.Kind.NETWORK_ERROR -> appString(R.string.err_ai_network)
        AiProviderError.Kind.PROVIDER_UNAVAILABLE -> appString(R.string.err_ai_unavailable)
        AiProviderError.Kind.INVALID_AI_RESPONSE -> appString(R.string.err_ai_bad_response)
    }
    return if (error.detail.isNotBlank()) "$base\n(${error.detail})" else base
}
