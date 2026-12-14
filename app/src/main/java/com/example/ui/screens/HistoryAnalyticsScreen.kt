package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DailyNutritionSummary
import com.example.data.model.MealWithItems
import com.example.data.model.UnitSystem
import com.example.data.model.UserProfileModel
import com.example.data.model.WeightEntryModel
import com.example.domain.NutritionCalculator
import com.example.domain.WeightProgressSummary
import com.example.ui.HistoryRange
import com.example.ui.components.MealSummaryCard
import com.example.ui.components.appString
import com.example.ui.components.localizedDateText
import com.example.ui.components.localizedWeightText
import com.example.ui.theme.MacroCarbsColor
import com.example.ui.theme.MacroFatColor
import com.example.ui.theme.MacroProteinColor
import com.example.ui.theme.TabularNumberMedium
import com.example.ui.theme.TabularNumberSmall
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun HistoryAnalyticsScreen(
    profile: UserProfileModel?,
    historyRange: HistoryRange,
    historySeries: List<DailyNutritionSummary>,
    allMeals: List<MealWithItems>,
    selectedEpochDay: Long,
    weightEntries: List<WeightEntryModel>,
    weightProgress: WeightProgressSummary,
    onSelectRange: (HistoryRange) -> Unit,
    onSelectEpochDay: (Long) -> Unit,
    onLogWeight: (Double, String) -> Unit,
    onDeleteWeight: (Long) -> Unit,
    onEditMeal: (MealWithItems) -> Unit,
    onToggleFavorite: (MealWithItems) -> Unit,
    onDeleteMeal: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val unitSystem = profile?.unitSystem ?: UnitSystem.METRIC
    val targetKcal = profile?.targetCalories ?: 2200
    val activeDays = historySeries.filter { it.mealCount > 0 }
    val avgCalories = if (activeDays.isEmpty()) 0.0 else activeDays.map { it.calories }.average()
    val avgProtein = if (activeDays.isEmpty()) 0.0 else activeDays.map { it.proteinG }.average()
    val avgCarbs = if (activeDays.isEmpty()) 0.0 else activeDays.map { it.carbsG }.average()
    val avgFat = if (activeDays.isEmpty()) 0.0 else activeDays.map { it.fatG }.average()

    val selectedDayMeals = remember(allMeals, selectedEpochDay) {
        allMeals.filter { NutritionCalculator.epochDayOf(it.timestampEpochMs) == selectedEpochDay }
            .sortedBy { it.timestampEpochMs }
    }

    var weightInput by remember { mutableStateOf("") }
    var weightNote by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = appString(R.string.history_title),
                style = MaterialTheme.typography.headlineSmall
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = historyRange == HistoryRange.DAILY,
                    onClick = { onSelectRange(HistoryRange.DAILY) },
                    label = { Text(appString(R.string.range_daily)) }
                )
                FilterChip(
                    selected = historyRange == HistoryRange.WEEKLY,
                    onClick = { onSelectRange(HistoryRange.WEEKLY) },
                    label = { Text(appString(R.string.range_weekly)) }
                )
                FilterChip(
                    selected = historyRange == HistoryRange.MONTHLY,
                    onClick = { onSelectRange(HistoryRange.MONTHLY) },
                    label = { Text(appString(R.string.range_monthly)) }
                )
            }
        }

        // Nutrition Report Card + Bar Chart
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val unitKcal = appString(R.string.unit_kcal)
                    val unitG = appString(R.string.unit_g)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = appString(R.string.history_calorie_trends),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${appString(R.string.history_avg)}: ${avgCalories.roundToInt()} $unitKcal",
                            style = TabularNumberSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    CalorieBarChart(
                        series = historySeries,
                        targetKcal = targetKcal,
                        selectedEpochDay = selectedEpochDay
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${appString(R.string.macro_protein)} ${avgProtein.roundToInt()}$unitG",
                            style = TabularNumberSmall,
                            color = MacroProteinColor
                        )
                        Text(
                            text = "${appString(R.string.macro_carbs)} ${avgCarbs.roundToInt()}$unitG",
                            style = TabularNumberSmall,
                            color = MacroCarbsColor
                        )
                        Text(
                            text = "${appString(R.string.macro_fat)} ${avgFat.roundToInt()}$unitG",
                            style = TabularNumberSmall,
                            color = MacroFatColor
                        )
                    }
                }
            }
        }

        // Weight Tracking Section
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MonitorWeight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = appString(R.string.weight_tracking_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        WeightMetricCell(
                            label = appString(R.string.weight_current),
                            value = localizedWeightText(weightProgress.currentWeightKg, unitSystem)
                        )
                        WeightMetricCell(
                            label = appString(R.string.weight_start),
                            value = localizedWeightText(weightProgress.startingWeightKg, unitSystem)
                        )
                        WeightMetricCell(
                            label = appString(R.string.weight_target),
                            value = localizedWeightText(weightProgress.targetWeightKg, unitSystem)
                        )
                    }

                    LinearProgressIndicator(
                        progress = { weightProgress.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val signTotal = if (weightProgress.totalChangeKg >= 0) "+" else ""
                        val signWeek = if (weightProgress.weeklyChangeKg >= 0) "+" else ""
                        val signMonth = if (weightProgress.monthlyChangeKg >= 0) "+" else ""
                        Text(
                            text = "${appString(R.string.weight_total_change)}: $signTotal${localizedWeightText(weightProgress.totalChangeKg, unitSystem)}",
                            style = TabularNumberSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${appString(R.string.history_7d_short)}: $signWeek${String.format(Locale.US, "%.1f", if (unitSystem == UnitSystem.METRIC) weightProgress.weeklyChangeKg else NutritionCalculator.kgToLbs(weightProgress.weeklyChangeKg))}",
                            style = TabularNumberSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${appString(R.string.history_30d_short)}: $signMonth${String.format(Locale.US, "%.1f", if (unitSystem == UnitSystem.METRIC) weightProgress.monthlyChangeKg else NutritionCalculator.kgToLbs(weightProgress.monthlyChangeKg))}",
                            style = TabularNumberSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (weightEntries.size >= 2) {
                        WeightLineChart(
                            entries = weightEntries.takeLast(20),
                            targetWeightKg = weightProgress.targetWeightKg
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                            modifier = Modifier
                                .weight(1f)
                                .testTag("log_weight_input")
                        )
                        OutlinedTextField(
                            value = weightNote,
                            onValueChange = { weightNote = it },
                            label = { Text(appString(R.string.weight_note_optional)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val parsed = weightInput.replace(',', '.').toDoubleOrNull() ?: return@Button
                                val kg = if (unitSystem == UnitSystem.METRIC) parsed else NutritionCalculator.lbsToKg(parsed)
                                onLogWeight(kg, weightNote)
                                weightInput = ""
                                weightNote = ""
                            },
                            enabled = (weightInput.replace(',', '.').toDoubleOrNull() ?: 0.0) > 20.0,
                            modifier = Modifier.testTag("log_weight_button")
                        ) {
                            Text(appString(R.string.action_save))
                        }
                    }

                    if (weightEntries.isNotEmpty()) {
                        weightEntries.takeLast(4).reversed().forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${localizedDateText(entry.recordedAtEpochMs, "d MMM")} • ${localizedWeightText(entry.weightKg, unitSystem)}" +
                                        if (entry.note.isNotBlank()) " (${entry.note})" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                IconButton(onClick = { onDeleteWeight(entry.id) }) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = appString(R.string.action_delete),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Select Historical Date + Inspect Meals
        item {
            Text(
                text = appString(R.string.history_daily_inspector),
                style = MaterialTheme.typography.titleLarge
            )
        }

        items(historySeries.reversed(), key = { it.dateEpochDay }) { day ->
            val dayTs = NutritionCalculator.dayStartMillis(day.dateEpochDay) + 43_200_000L
            val isSelected = day.dateEpochDay == selectedEpochDay
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectEpochDay(day.dateEpochDay) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = localizedDateText(dayTs, "EEE, d MMM"),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${day.calories.roundToInt()} ${appString(R.string.unit_kcal)} • ${day.mealCount} ${appString(R.string.history_meals_count)}",
                        style = TabularNumberSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (selectedDayMeals.isNotEmpty()) {
            item {
                Text(
                    text = appString(R.string.history_selected_day_meals),
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(selectedDayMeals, key = { "hist_${it.id}" }) { meal ->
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
private fun WeightMetricCell(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TabularNumberMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun CalorieBarChart(
    series: List<DailyNutritionSummary>,
    targetKcal: Int,
    selectedEpochDay: Long
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val mutedColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val targetLineColor = MaterialTheme.colorScheme.tertiary

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
    ) {
        if (series.isEmpty()) return@Canvas
        val maxVal = max(
            targetKcal.toDouble() * 1.15,
            (series.maxOfOrNull { it.calories } ?: 0.0) * 1.1
        ).coerceAtLeast(1000.0)

        val count = series.size
        val slotWidth = size.width / count.toFloat()
        val barWidth = (slotWidth * 0.58f).coerceAtMost(32.dp.toPx())

        series.forEachIndexed { idx, day ->
            val ratio = (day.calories / maxVal).toFloat().coerceIn(0f, 1f)
            val barHeight = ratio * size.height
            val left = idx * slotWidth + (slotWidth - barWidth) / 2f
            val top = size.height - barHeight
            drawRoundRect(
                color = if (day.dateEpochDay == selectedEpochDay) primaryColor else if (day.calories > 0) primaryColor.copy(alpha = 0.65f) else mutedColor,
                topLeft = Offset(left, if (barHeight > 4f) top else size.height - 4f),
                size = Size(barWidth, if (barHeight > 4f) barHeight else 4f),
                cornerRadius = CornerRadius(6f, 6f)
            )
        }

        val targetY = size.height - ((targetKcal / maxVal).toFloat().coerceIn(0f, 1f) * size.height)
        drawLine(
            color = targetLineColor,
            start = Offset(0f, targetY),
            end = Offset(size.width, targetY),
            strokeWidth = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
        )
    }
}

@Composable
private fun WeightLineChart(
    entries: List<WeightEntryModel>,
    targetWeightKg: Double
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val targetColor = MaterialTheme.colorScheme.tertiary

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
    ) {
        if (entries.size < 2) return@Canvas
        val minW = minOf(entries.minOf { it.weightKg }, targetWeightKg) - 2.0
        val maxW = maxOf(entries.maxOf { it.weightKg }, targetWeightKg) + 2.0
        val span = (maxW - minW).coerceAtLeast(1.0)

        val path = Path()
        entries.forEachIndexed { idx, entry ->
            val x = (idx.toFloat() / (entries.size - 1).toFloat()) * size.width
            val y = size.height - (((entry.weightKg - minW) / span).toFloat() * size.height)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(x, y))
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )

        val targetY = size.height - (((targetWeightKg - minW) / span).toFloat() * size.height)
        drawLine(
            color = targetColor,
            start = Offset(0f, targetY),
            end = Offset(size.width, targetY),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
        )
    }
}
