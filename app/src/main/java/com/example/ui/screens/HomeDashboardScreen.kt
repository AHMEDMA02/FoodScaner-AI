package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AiProviderSettings
import com.example.data.model.DailyNutritionSummary
import com.example.data.model.MealWithItems
import com.example.data.model.UserProfileModel
import com.example.domain.NutritionCalculator
import com.example.ui.components.CalorieRingCard
import com.example.ui.components.MealSummaryCard
import com.example.ui.components.appString
import com.example.ui.components.localizedDateText
import kotlin.math.roundToInt

enum class QuickScanTarget {
    PHOTO,
    BARCODE,
    TEXT
}

@Composable
fun HomeDashboardScreen(
    profile: UserProfileModel?,
    aiSettings: AiProviderSettings,
    selectedEpochDay: Long,
    summary: DailyNutritionSummary,
    meals: List<MealWithItems>,
    onSelectDay: (Long) -> Unit,
    onQuickScan: (QuickScanTarget) -> Unit,
    onManualMeal: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onEditMeal: (MealWithItems) -> Unit,
    onDuplicateMeal: (MealWithItems) -> Unit,
    onToggleFavorite: (MealWithItems) -> Unit,
    onDeleteMeal: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val todayEpochDay = NutritionCalculator.epochDayOf(System.currentTimeMillis())
    val displayTimestamp = NutritionCalculator.dayStartMillis(selectedEpochDay) + 43_200_000L
    val targetKcal = profile?.targetCalories ?: 2200
    val targetP = profile?.targetProteinG ?: 140
    val targetC = profile?.targetCarbsG ?: 240
    val targetF = profile?.targetFatG ?: 70

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val greetingName = profile?.name?.takeIf { it.isNotBlank() }
                    Text(
                        text = if (greetingName != null) {
                            appString(R.string.dash_greeting_name, greetingName)
                        } else {
                            appString(R.string.app_name)
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedDateText(displayTimestamp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onSelectDay(selectedEpochDay - 1) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = appString(R.string.date_previous)
                        )
                    }
                    if (selectedEpochDay != todayEpochDay) {
                        TextButton(onClick = { onSelectDay(todayEpochDay) }) {
                            Text(appString(R.string.date_today))
                        }
                    }
                    IconButton(
                        onClick = { onSelectDay(selectedEpochDay + 1) },
                        enabled = selectedEpochDay < todayEpochDay
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = appString(R.string.date_next)
                        )
                    }
                }
            }
        }

        if (!aiSettings.hasAnyConfiguredProvider) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = appString(R.string.dash_ai_unconfigured_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = appString(R.string.dash_ai_unconfigured_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        TextButton(onClick = onOpenAiSettings) {
                            Text(appString(R.string.action_configure))
                        }
                    }
                }
            }
        }

        item {
            CalorieRingCard(
                consumedKcal = summary.calories.roundToInt(),
                targetKcal = targetKcal,
                proteinG = summary.proteinG,
                proteinTargetG = targetP,
                carbsG = summary.carbsG,
                carbsTargetG = targetC,
                fatG = summary.fatG,
                fatTargetG = targetF,
                fiberG = summary.fiberG,
                sugarG = summary.sugarG
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionPill(
                    icon = Icons.Filled.CameraAlt,
                    label = appString(R.string.scan_mode_photo),
                    onClick = { onQuickScan(QuickScanTarget.PHOTO) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_scan_photo")
                )
                QuickActionPill(
                    icon = Icons.Filled.QrCodeScanner,
                    label = appString(R.string.scan_mode_barcode),
                    onClick = { onQuickScan(QuickScanTarget.BARCODE) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_scan_barcode")
                )
                QuickActionPill(
                    icon = Icons.Filled.EditNote,
                    label = appString(R.string.scan_mode_text),
                    onClick = { onQuickScan(QuickScanTarget.TEXT) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_scan_text")
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = appString(R.string.dash_meals_today),
                    style = MaterialTheme.typography.titleLarge
                )
                TextButton(
                    onClick = onManualMeal,
                    modifier = Modifier.testTag("manual_add_meal_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(appString(R.string.action_add_manual))
                }
            }
        }

        if (meals.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Restaurant,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = appString(R.string.dash_empty_meals_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = appString(R.string.dash_empty_meals_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { onQuickScan(QuickScanTarget.BARCODE) }) {
                                Text(appString(R.string.scan_mode_barcode))
                            }
                            OutlinedButton(onClick = { onQuickScan(QuickScanTarget.PHOTO) }) {
                                Text(appString(R.string.scan_mode_photo))
                            }
                        }
                    }
                }
            }
        } else {
            items(meals, key = { it.id }) { meal ->
                MealSummaryCard(
                    meal = meal,
                    onEdit = { onEditMeal(meal) },
                    onDuplicate = { onDuplicateMeal(meal) },
                    onToggleFavorite = { onToggleFavorite(meal) },
                    onDelete = { onDeleteMeal(meal.id) }
                )
            }
        }
    }
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledTonalButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
        modifier = modifier
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
