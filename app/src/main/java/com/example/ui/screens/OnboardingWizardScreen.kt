package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ActivityLevel
import com.example.data.model.AiProviderSettings
import com.example.data.model.AiProviderType
import com.example.data.model.AppLanguage
import com.example.data.model.FitnessGoal
import com.example.data.model.Sex
import com.example.data.model.UnitSystem
import com.example.data.model.UserProfileModel
import com.example.domain.NutritionCalculator
import com.example.ui.ProviderTestState
import com.example.ui.components.activityLevelLabel
import com.example.ui.components.appString
import com.example.ui.components.fitnessGoalLabel
import com.example.ui.theme.TabularNumberMedium
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingWizardScreen(
    currentLanguage: AppLanguage,
    aiSettings: AiProviderSettings,
    aiWizardCompleted: Boolean,
    geminiTestState: ProviderTestState,
    nvidiaTestState: ProviderTestState,
    onLanguageSelected: (AppLanguage) -> Unit,
    onPreferredProviderChange: (AiProviderType) -> Unit,
    onAutoFallbackChange: (Boolean) -> Unit,
    onTestAndSaveProvider: (AiProviderType, Boolean, String, String) -> Unit,
    onSetProviderEnabled: (AiProviderType, Boolean) -> Unit,
    onRemoveProviderCredentials: (AiProviderType) -> Unit,
    onAiWizardDone: () -> Unit,
    onProfileCompleted: (UserProfileModel) -> Unit
) {
    var step by remember(aiWizardCompleted) {
        mutableIntStateOf(if (aiWizardCompleted) 1 else 0)
    }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 640.dp)) {
                // Language selector strip always accessible on onboarding
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = appString(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = currentLanguage == lang,
                                onClick = { onLanguageSelected(lang) },
                                label = { Text(lang.code.uppercase()) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (step == 0) {
                    Image(
                        painter = painterResource(id = R.drawable.img_nutrition_hero_1796986189674),
                        contentDescription = appString(R.string.onboarding_hero_desc),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(168.dp)
                            .clip(MaterialTheme.shapes.large)
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = appString(R.string.wizard_ai_title),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = appString(R.string.wizard_ai_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    AiProviderManagementSection(
                        aiSettings = aiSettings,
                        geminiTestState = geminiTestState,
                        nvidiaTestState = nvidiaTestState,
                        onPreferredProviderChange = onPreferredProviderChange,
                        onAutoFallbackChange = onAutoFallbackChange,
                        onTestAndSave = onTestAndSaveProvider,
                        onSetEnabled = onSetProviderEnabled,
                        onRemoveCredentials = onRemoveProviderCredentials
                    )

                    if (!aiSettings.hasAnyConfiguredProvider) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = appString(R.string.wizard_no_ai_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onAiWizardDone()
                                step = 1
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("skip_ai_wizard_button")
                        ) {
                            Text(appString(R.string.wizard_skip_for_now))
                        }
                        Button(
                            onClick = {
                                onAiWizardDone()
                                step = 1
                            },
                            enabled = aiSettings.hasAnyConfiguredProvider,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("continue_to_profile_button")
                        ) {
                            Text(appString(R.string.wizard_continue))
                        }
                    }
                } else {
                    ProfileOnboardingStep(
                        onBackToAi = { step = 0 },
                        onSaveProfile = onProfileCompleted
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileOnboardingStep(
    onBackToAi: () -> Unit,
    onSaveProfile: (UserProfileModel) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var ageText by remember { mutableStateOf("28") }
    var sex by remember { mutableStateOf(Sex.MALE) }
    var unitSystem by remember { mutableStateOf(UnitSystem.METRIC) }
    var heightInput by remember { mutableStateOf("175") }
    var weightInput by remember { mutableStateOf("75") }
    var targetWeightInput by remember { mutableStateOf("75") }
    var bodyFatInput by remember { mutableStateOf("") }
    var activityLevel by remember { mutableStateOf(ActivityLevel.MODERATELY_ACTIVE) }
    var fitnessGoal by remember { mutableStateOf(FitnessGoal.MAINTENANCE) }
    var customCalAdjustment by remember { mutableStateOf("0") }
    var customCalories by remember { mutableStateOf("2400") }
    var customProtein by remember { mutableStateOf("150") }
    var customCarbs by remember { mutableStateOf("260") }
    var customFat by remember { mutableStateOf("80") }

    val age = ageText.toIntOrNull()?.coerceIn(13, 100) ?: 28
    val heightCm = heightInput.replace(',', '.').toDoubleOrNull()?.let {
        if (unitSystem == UnitSystem.METRIC) it else NutritionCalculator.inchesToCm(it)
    }?.coerceIn(100.0, 240.0) ?: 175.0
    val weightKg = weightInput.replace(',', '.').toDoubleOrNull()?.let {
        if (unitSystem == UnitSystem.METRIC) it else NutritionCalculator.lbsToKg(it)
    }?.coerceIn(30.0, 300.0) ?: 75.0
    val targetKg = targetWeightInput.replace(',', '.').toDoubleOrNull()?.let {
        if (unitSystem == UnitSystem.METRIC) it else NutritionCalculator.lbsToKg(it)
    }?.coerceIn(30.0, 300.0) ?: weightKg

    val adjustmentKcal = if (fitnessGoal == FitnessGoal.CUSTOM) 0 else {
        customCalAdjustment.toIntOrNull()
            ?: NutritionCalculator.defaultAdjustmentForGoal(fitnessGoal)
    }
    val recommended = NutritionCalculator.calculateRecommendedTargets(
        weightKg = weightKg,
        heightCm = heightCm,
        age = age,
        sex = sex,
        activityLevel = activityLevel,
        goal = fitnessGoal,
        customAdjustmentKcal = adjustmentKcal
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBackToAi) {
            Text(appString(R.string.wizard_back_to_ai))
        }
        Text(
            text = appString(R.string.wizard_profile_title),
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = appString(R.string.wizard_profile_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(appString(R.string.profile_name_optional)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        // Units
        Text(text = appString(R.string.profile_units), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = unitSystem == UnitSystem.METRIC,
                onClick = {
                    if (unitSystem != UnitSystem.METRIC) {
                        unitSystem = UnitSystem.METRIC
                        heightInput = heightCm.roundToInt().toString()
                        weightInput = String.format(Locale.US, "%.1f", weightKg)
                        targetWeightInput = String.format(Locale.US, "%.1f", targetKg)
                    }
                },
                label = { Text(appString(R.string.units_metric)) }
            )
            FilterChip(
                selected = unitSystem == UnitSystem.IMPERIAL,
                onClick = {
                    if (unitSystem != UnitSystem.IMPERIAL) {
                        unitSystem = UnitSystem.IMPERIAL
                        heightInput = NutritionCalculator.cmToInches(heightCm).roundToInt().toString()
                        weightInput = String.format(Locale.US, "%.1f", NutritionCalculator.kgToLbs(weightKg))
                        targetWeightInput = String.format(Locale.US, "%.1f", NutritionCalculator.kgToLbs(targetKg))
                    }
                },
                label = { Text(appString(R.string.units_imperial)) }
            )
        }

        // Sex
        Text(text = appString(R.string.profile_sex_bmr), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = sex == Sex.MALE,
                onClick = { sex = Sex.MALE },
                label = { Text(appString(R.string.sex_male)) }
            )
            FilterChip(
                selected = sex == Sex.FEMALE,
                onClick = { sex = Sex.FEMALE },
                label = { Text(appString(R.string.sex_female)) }
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = ageText,
                onValueChange = { ageText = it },
                label = { Text(appString(R.string.profile_age)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = heightInput,
                onValueChange = { heightInput = it },
                label = {
                    Text(
                        if (unitSystem == UnitSystem.METRIC) appString(R.string.profile_height_cm)
                        else appString(R.string.profile_height_in)
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = weightInput,
                onValueChange = { weightInput = it },
                label = {
                    Text(
                        if (unitSystem == UnitSystem.METRIC) appString(R.string.profile_weight_kg)
                        else appString(R.string.profile_weight_lb)
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = targetWeightInput,
                onValueChange = { targetWeightInput = it },
                label = {
                    Text(
                        if (unitSystem == UnitSystem.METRIC) appString(R.string.profile_target_kg)
                        else appString(R.string.profile_target_lb)
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = bodyFatInput,
            onValueChange = { bodyFatInput = it },
            label = { Text(appString(R.string.profile_bodyfat_optional)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )

        Text(text = appString(R.string.profile_activity_level), style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ActivityLevel.entries.forEach { level ->
                FilterChip(
                    selected = activityLevel == level,
                    onClick = { activityLevel = level },
                    label = { Text(activityLevelLabel(level)) }
                )
            }
        }

        Text(text = appString(R.string.profile_fitness_goal), style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FitnessGoal.entries.forEach { goal ->
                FilterChip(
                    selected = fitnessGoal == goal,
                    onClick = {
                        fitnessGoal = goal
                        customCalAdjustment = NutritionCalculator.defaultAdjustmentForGoal(goal).toString()
                    },
                    label = { Text(fitnessGoalLabel(goal)) }
                )
            }
        }

        if (fitnessGoal != FitnessGoal.CUSTOM) {
            OutlinedTextField(
                value = customCalAdjustment,
                onValueChange = { customCalAdjustment = it },
                label = { Text(appString(R.string.profile_calorie_adjustment)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = customCalories,
                    onValueChange = { customCalories = it },
                    label = { Text(appString(R.string.target_calories)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = customProtein,
                    onValueChange = { customProtein = it },
                    label = { Text(appString(R.string.macro_protein_g)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = customCarbs,
                    onValueChange = { customCarbs = it },
                    label = { Text(appString(R.string.macro_carbs_g)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = customFat,
                    onValueChange = { customFat = it },
                    label = { Text(appString(R.string.macro_fat_g)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val finalCalories = if (fitnessGoal == FitnessGoal.CUSTOM) {
            customCalories.toIntOrNull()?.coerceAtLeast(1000) ?: recommended.targetCalories
        } else recommended.targetCalories
        val finalProtein = if (fitnessGoal == FitnessGoal.CUSTOM) {
            customProtein.toIntOrNull()?.coerceAtLeast(30) ?: recommended.proteinG
        } else recommended.proteinG
        val finalCarbs = if (fitnessGoal == FitnessGoal.CUSTOM) {
            customCarbs.toIntOrNull()?.coerceAtLeast(30) ?: recommended.carbsG
        } else recommended.carbsG
        val finalFat = if (fitnessGoal == FitnessGoal.CUSTOM) {
            customFat.toIntOrNull()?.coerceAtLeast(20) ?: recommended.fatG
        } else recommended.fatG

        // Scientific calculation breakdown card
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = appString(R.string.calc_summary_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = appString(R.string.calc_mifflin_explanation, recommended.bmr, recommended.tdee),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$finalCalories ${appString(R.string.unit_kcal)} • " +
                        "${appString(R.string.macro_short_p)} $finalProtein${appString(R.string.unit_g)} • " +
                        "${appString(R.string.macro_short_c)} $finalCarbs${appString(R.string.unit_g)} • " +
                        "${appString(R.string.macro_short_f)} $finalFat${appString(R.string.unit_g)}",
                    style = TabularNumberMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = appString(R.string.calc_disclaimer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Button(
            onClick = {
                onSaveProfile(
                    UserProfileModel(
                        name = name.trim(),
                        age = age,
                        sex = sex,
                        heightCm = heightCm,
                        currentWeightKg = weightKg,
                        startingWeightKg = weightKg,
                        bodyFatPercent = bodyFatInput.replace(',', '.').toDoubleOrNull()?.takeIf { it in 3.0..70.0 },
                        activityLevel = activityLevel,
                        fitnessGoal = fitnessGoal,
                        targetWeightKg = targetKg,
                        unitSystem = unitSystem,
                        calorieAdjustment = adjustmentKcal,
                        targetCalories = finalCalories,
                        targetProteinG = finalProtein,
                        targetCarbsG = finalCarbs,
                        targetFatG = finalFat,
                        targetFiberG = recommended.fiberG,
                        targetSugarG = recommended.sugarG,
                        onboardingCompleted = true
                    )
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("complete_onboarding_button")
        ) {
            Text(appString(R.string.wizard_finish))
        }
    }
}
