package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.local.AppUiSettings
import com.example.data.model.ActivityLevel
import com.example.data.model.AiProviderSettings
import com.example.data.model.AiProviderType
import com.example.data.model.AppLanguage
import com.example.data.model.FitnessGoal
import com.example.data.model.Sex
import com.example.data.model.ThemeMode
import com.example.data.model.UnitSystem
import com.example.data.model.UserProfileModel
import com.example.domain.NutritionCalculator
import com.example.ui.ProviderTestState
import com.example.ui.components.activityLevelLabel
import com.example.ui.components.appString
import com.example.ui.components.fitnessGoalLabel
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsScreen(
    aiSettings: AiProviderSettings,
    geminiTestState: ProviderTestState,
    nvidiaTestState: ProviderTestState,
    onPreferredProviderChange: (AiProviderType) -> Unit,
    onAutoFallbackChange: (Boolean) -> Unit,
    onTestAndSave: (AiProviderType, Boolean, String, String) -> Unit,
    onSetEnabled: (AiProviderType, Boolean) -> Unit,
    onRemoveCredentials: (AiProviderType) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(appString(R.string.settings_ai_providers)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = appString(R.string.action_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                AiProviderManagementSection(
                    aiSettings = aiSettings,
                    geminiTestState = geminiTestState,
                    nvidiaTestState = nvidiaTestState,
                    onPreferredProviderChange = onPreferredProviderChange,
                    onAutoFallbackChange = onAutoFallbackChange,
                    onTestAndSave = onTestAndSave,
                    onSetEnabled = onSetEnabled,
                    onRemoveCredentials = onRemoveCredentials
                )
            }
        }
    }
}

private enum class ProfileSubTab {
    SETTINGS,
    ABOUT
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsScreen(
    profile: UserProfileModel?,
    uiSettings: AppUiSettings,
    aiSettings: AiProviderSettings,
    onOpenAiSettings: () -> Unit,
    onSaveProfile: (UserProfileModel) -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    onThemeSelected: (ThemeMode) -> Unit,
    onExportJson: suspend () -> String,
    onExportCsv: suspend () -> String,
    onDeleteAllData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentProfile = profile ?: UserProfileModel()

    var name by remember(currentProfile.name) { mutableStateOf(currentProfile.name) }
    var ageText by remember(currentProfile.age) { mutableStateOf(currentProfile.age.toString()) }
    var sex by remember(currentProfile.sex) { mutableStateOf(currentProfile.sex) }
    var unitSystem by remember(currentProfile.unitSystem) { mutableStateOf(currentProfile.unitSystem) }
    var heightText by remember(currentProfile.heightCm, currentProfile.unitSystem) {
        mutableStateOf(
            if (currentProfile.unitSystem == UnitSystem.METRIC) currentProfile.heightCm.toInt().toString()
            else NutritionCalculator.cmToInches(currentProfile.heightCm).toInt().toString()
        )
    }
    var weightText by remember(currentProfile.currentWeightKg, currentProfile.unitSystem) {
        mutableStateOf(
            String.format(
                Locale.US,
                "%.1f",
                if (currentProfile.unitSystem == UnitSystem.METRIC) currentProfile.currentWeightKg
                else NutritionCalculator.kgToLbs(currentProfile.currentWeightKg)
            )
        )
    }
    var targetWeightText by remember(currentProfile.targetWeightKg, currentProfile.unitSystem) {
        mutableStateOf(
            String.format(
                Locale.US,
                "%.1f",
                if (currentProfile.unitSystem == UnitSystem.METRIC) currentProfile.targetWeightKg
                else NutritionCalculator.kgToLbs(currentProfile.targetWeightKg)
            )
        )
    }
    var bodyFatText by remember(currentProfile.bodyFatPercent) {
        mutableStateOf(currentProfile.bodyFatPercent?.toString().orEmpty())
    }
    var activityLevel by remember(currentProfile.activityLevel) { mutableStateOf(currentProfile.activityLevel) }
    var fitnessGoal by remember(currentProfile.fitnessGoal) { mutableStateOf(currentProfile.fitnessGoal) }
    var targetCalories by remember(currentProfile.targetCalories) { mutableStateOf(currentProfile.targetCalories.toString()) }
    var targetProtein by remember(currentProfile.targetProteinG) { mutableStateOf(currentProfile.targetProteinG.toString()) }
    var targetCarbs by remember(currentProfile.targetCarbsG) { mutableStateOf(currentProfile.targetCarbsG.toString()) }
    var targetFat by remember(currentProfile.targetFatG) { mutableStateOf(currentProfile.targetFatG.toString()) }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var savedFeedback by remember { mutableStateOf(false) }
    var activeSubTab by rememberSaveable { mutableStateOf(ProfileSubTab.SETTINGS) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(appString(R.string.settings_delete_confirm_title)) },
            text = { Text(appString(R.string.settings_delete_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAllData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(appString(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(appString(R.string.action_cancel))
                }
            }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = activeSubTab.ordinal) {
            Tab(
                selected = activeSubTab == ProfileSubTab.SETTINGS,
                onClick = { activeSubTab = ProfileSubTab.SETTINGS },
                text = { Text(appString(R.string.profile_tab_settings)) },
                modifier = Modifier.testTag("profile_subtab_settings")
            )
            Tab(
                selected = activeSubTab == ProfileSubTab.ABOUT,
                onClick = { activeSubTab = ProfileSubTab.ABOUT },
                text = { Text(appString(R.string.profile_tab_about)) },
                modifier = Modifier.testTag("profile_subtab_about")
            )
        }

        if (activeSubTab == ProfileSubTab.ABOUT) {
            ProfileAboutSection(context = context)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text(
                        text = appString(R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                }

        // Dedicated AI Settings Entry Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = appString(R.string.settings_ai_providers),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        val activeText = if (aiSettings.hasAnyConfiguredProvider) {
                            "${aiSettings.preferredProvider.name} • " +
                                if (aiSettings.autoFallbackEnabled) appString(R.string.ai_fallback_on)
                                else appString(R.string.ai_fallback_off)
                        } else {
                            appString(R.string.settings_ai_not_connected)
                        }
                        Text(
                            text = activeText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Button(
                        onClick = onOpenAiSettings,
                        modifier = Modifier.testTag("open_ai_settings_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(appString(R.string.action_manage))
                    }
                }
            }
        }

        // Language & Appearance
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(appString(R.string.settings_language), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = uiSettings.language == lang,
                                onClick = { onLanguageSelected(lang) },
                                label = {
                                    Text(
                                        when (lang) {
                                            AppLanguage.ENGLISH -> "English"
                                            AppLanguage.FRENCH -> "Français"
                                            AppLanguage.ARABIC -> "العربية"
                                        }
                                    )
                                },
                                modifier = Modifier.testTag("lang_chip_${lang.code}")
                            )
                        }
                    }

                    Text(appString(R.string.settings_appearance), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = uiSettings.themeMode == mode,
                                onClick = { onThemeSelected(mode) },
                                label = {
                                    Text(
                                        when (mode) {
                                            ThemeMode.SYSTEM -> appString(R.string.theme_system)
                                            ThemeMode.LIGHT -> appString(R.string.theme_light)
                                            ThemeMode.DARK -> appString(R.string.theme_dark)
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        // Personal Profile & Targets Editor
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(appString(R.string.settings_profile_goals), style = MaterialTheme.typography.titleMedium)

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; savedFeedback = false },
                        label = { Text(appString(R.string.profile_name_optional)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = unitSystem == UnitSystem.METRIC,
                            onClick = { unitSystem = UnitSystem.METRIC },
                            label = { Text(appString(R.string.units_metric)) }
                        )
                        FilterChip(
                            selected = unitSystem == UnitSystem.IMPERIAL,
                            onClick = { unitSystem = UnitSystem.IMPERIAL },
                            label = { Text(appString(R.string.units_imperial)) }
                        )
                    }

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

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = ageText,
                            onValueChange = { ageText = it },
                            label = { Text(appString(R.string.profile_age)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = heightText,
                            onValueChange = { heightText = it },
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

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = weightText,
                            onValueChange = { weightText = it },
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
                            value = targetWeightText,
                            onValueChange = { targetWeightText = it },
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
                        value = bodyFatText,
                        onValueChange = { bodyFatText = it },
                        label = { Text(appString(R.string.profile_bodyfat_optional)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(appString(R.string.profile_activity_level), style = MaterialTheme.typography.titleSmall)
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

                    Text(appString(R.string.profile_fitness_goal), style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FitnessGoal.entries.forEach { goal ->
                            FilterChip(
                                selected = fitnessGoal == goal,
                                onClick = { fitnessGoal = goal },
                                label = { Text(fitnessGoalLabel(goal)) }
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val age = ageText.toIntOrNull()?.coerceIn(13, 100) ?: 28
                            val hCm = heightText.replace(',', '.').toDoubleOrNull()?.let {
                                if (unitSystem == UnitSystem.METRIC) it else NutritionCalculator.inchesToCm(it)
                            } ?: 175.0
                            val wKg = weightText.replace(',', '.').toDoubleOrNull()?.let {
                                if (unitSystem == UnitSystem.METRIC) it else NutritionCalculator.lbsToKg(it)
                            } ?: 75.0
                            val calc = NutritionCalculator.calculateRecommendedTargets(
                                weightKg = wKg,
                                heightCm = hCm,
                                age = age,
                                sex = sex,
                                activityLevel = activityLevel,
                                goal = fitnessGoal
                            )
                            targetCalories = calc.targetCalories.toString()
                            targetProtein = calc.proteinG.toString()
                            targetCarbs = calc.carbsG.toString()
                            targetFat = calc.fatG.toString()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(appString(R.string.settings_recalculate_targets))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = targetCalories,
                            onValueChange = { targetCalories = it },
                            label = { Text(appString(R.string.target_calories)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = targetProtein,
                            onValueChange = { targetProtein = it },
                            label = { Text(appString(R.string.macro_protein_g)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = targetCarbs,
                            onValueChange = { targetCarbs = it },
                            label = { Text(appString(R.string.macro_carbs_g)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = targetFat,
                            onValueChange = { targetFat = it },
                            label = { Text(appString(R.string.macro_fat_g)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (savedFeedback) {
                        Text(
                            text = appString(R.string.settings_profile_saved),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Button(
                        onClick = {
                            val age = ageText.toIntOrNull()?.coerceIn(13, 100) ?: 28
                            val hCm = heightText.replace(',', '.').toDoubleOrNull()?.let {
                                if (unitSystem == UnitSystem.METRIC) it else NutritionCalculator.inchesToCm(it)
                            }?.coerceIn(100.0, 240.0) ?: 175.0
                            val wKg = weightText.replace(',', '.').toDoubleOrNull()?.let {
                                if (unitSystem == UnitSystem.METRIC) it else NutritionCalculator.lbsToKg(it)
                            }?.coerceIn(30.0, 300.0) ?: 75.0
                            val tKg = targetWeightText.replace(',', '.').toDoubleOrNull()?.let {
                                if (unitSystem == UnitSystem.METRIC) it else NutritionCalculator.lbsToKg(it)
                            }?.coerceIn(30.0, 300.0) ?: wKg

                            onSaveProfile(
                                currentProfile.copy(
                                    name = name.trim(),
                                    age = age,
                                    sex = sex,
                                    heightCm = hCm,
                                    currentWeightKg = wKg,
                                    bodyFatPercent = bodyFatText.replace(',', '.').toDoubleOrNull()?.takeIf { it in 3.0..70.0 },
                                    activityLevel = activityLevel,
                                    fitnessGoal = fitnessGoal,
                                    targetWeightKg = tKg,
                                    unitSystem = unitSystem,
                                    targetCalories = targetCalories.toIntOrNull()?.coerceAtLeast(1000)
                                        ?: currentProfile.targetCalories,
                                    targetProteinG = targetProtein.toIntOrNull()?.coerceAtLeast(30)
                                        ?: currentProfile.targetProteinG,
                                    targetCarbsG = targetCarbs.toIntOrNull()?.coerceAtLeast(30)
                                        ?: currentProfile.targetCarbsG,
                                    targetFatG = targetFat.toIntOrNull()?.coerceAtLeast(20)
                                        ?: currentProfile.targetFatG,
                                    onboardingCompleted = true
                                )
                            )
                            savedFeedback = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_profile_settings_button")
                    ) {
                        Text(appString(R.string.action_save))
                    }
                }
            }
        }

        // Privacy & Data Export / Deletion
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.PrivacyTip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(appString(R.string.settings_privacy_data), style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = appString(R.string.settings_privacy_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val json = onExportJson()
                                    shareExportFile(context, "foodscaner_export.json", "application/json", json)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(appString(R.string.export_json))
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val csv = onExportCsv()
                                    shareExportFile(context, "foodscaner_meals.csv", "text/csv", csv)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(appString(R.string.export_csv))
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_all_data_button")
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(appString(R.string.settings_delete_all))
                    }
                }
            }
        }
            }
        }
    }
}

@Composable
private fun ProfileAboutSection(context: Context) {
    val repoUrl = "https://github.com/AHMEDMA02/FoodScaner-AI"
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(
                                MaterialTheme.colorScheme.primaryContainer,
                                RoundedCornerShape(14.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Column {
                        Text(
                            text = appString(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = appString(R.string.about_version_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = appString(R.string.about_creator_text),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Code,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = appString(R.string.about_source_code_text),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(repoUrl)))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_open_github_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(appString(R.string.about_open_github))
                }
            }
        }
    }
}

private fun shareExportFile(
    context: Context,
    fileName: String,
    mimeType: String,
    content: String
) {
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val outFile = File(exportDir, fileName)
    outFile.writeText(content)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, fileName))
}
