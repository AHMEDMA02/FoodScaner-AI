package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    TEXT,
    SAVED_FOODS
}

@OptIn(ExperimentalMaterial3Api::class)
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
    onToggleFavorite: (MealWithItems) -> Unit,
    onDeleteMeal: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val todayEpochDay = NutritionCalculator.epochDayOf(System.currentTimeMillis())
    val displayTimestamp = NutritionCalculator.composeTimestampForDay(selectedEpochDay)
    val targetKcal = profile?.targetCalories ?: 2200
    val targetP = profile?.targetProteinG ?: 140
    val targetC = profile?.targetCarbsG ?: 240
    val targetF = profile?.targetFatG ?: 70

    var showCalendarDialog by remember { mutableStateOf(false) }

    if (showCalendarDialog) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedEpochDay * 86_400_000L,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return (utcTimeMillis / 86_400_000L) <= todayEpochDay
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showCalendarDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utcMs ->
                            onSelectDay(utcMs / 86_400_000L)
                        }
                        showCalendarDialog = false
                    }
                ) {
                    Text(appString(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCalendarDialog = false }) {
                    Text(appString(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onSelectDay(selectedEpochDay - 1) },
                            modifier = Modifier.testTag("date_previous_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = appString(R.string.date_previous)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showCalendarDialog = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("date_calendar_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CalendarMonth,
                                contentDescription = appString(R.string.date_pick_calendar),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = localizedDateText(displayTimestamp),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (selectedEpochDay != todayEpochDay) {
                                TextButton(onClick = { onSelectDay(todayEpochDay) }) {
                                    Text(appString(R.string.date_today))
                                }
                            }
                            IconButton(
                                onClick = { onSelectDay(selectedEpochDay + 1) },
                                enabled = selectedEpochDay < todayEpochDay,
                                modifier = Modifier.testTag("date_next_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = appString(R.string.date_next)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!aiSettings.hasAnyConfiguredProvider) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = appString(R.string.quick_actions_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Filled.CameraAlt,
                        label = appString(R.string.scan_mode_photo),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = { onQuickScan(QuickScanTarget.PHOTO) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_scan_photo")
                    )
                    QuickActionTile(
                        icon = Icons.Filled.QrCodeScanner,
                        label = appString(R.string.scan_mode_barcode),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = { onQuickScan(QuickScanTarget.BARCODE) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_scan_barcode")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Filled.EditNote,
                        label = appString(R.string.scan_mode_text),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = { onQuickScan(QuickScanTarget.TEXT) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_scan_text")
                    )
                    QuickActionTile(
                        icon = Icons.Filled.Bookmarks,
                        label = appString(R.string.saved_foods_title),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.primary,
                        onClick = { onQuickScan(QuickScanTarget.SAVED_FOODS) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_scan_saved_foods")
                    )
                }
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
                    shape = MaterialTheme.shapes.extraLarge,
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
                    onToggleFavorite = { onToggleFavorite(meal) },
                    onDelete = { onDeleteMeal(meal.id) }
                )
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(containerColor, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
