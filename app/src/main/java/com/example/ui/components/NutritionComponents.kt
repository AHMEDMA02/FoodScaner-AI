package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FoodSourceType
import com.example.data.model.MealWithItems
import com.example.ui.theme.MacroCarbsColor
import com.example.ui.theme.MacroFatColor
import com.example.ui.theme.MacroProteinColor
import com.example.ui.theme.TabularNumberLarge
import com.example.ui.theme.TabularNumberMedium
import com.example.ui.theme.TabularNumberSmall
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CalorieRingCard(
    consumedKcal: Int,
    targetKcal: Int,
    proteinG: Double,
    proteinTargetG: Int,
    carbsG: Double,
    carbsTargetG: Int,
    fatG: Double,
    fatTargetG: Int,
    fiberG: Double,
    sugarG: Double,
    modifier: Modifier = Modifier
) {
    val safeTarget = targetKcal.coerceAtLeast(1)
    val rawProgress = (consumedKcal.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "calorie_ring"
    )
    val pctOfGoal = ((consumedKcal.toFloat() / safeTarget.toFloat()) * 100f).roundToInt().coerceAtLeast(0)
    val remaining = targetKcal - consumedKcal
    val isOver = remaining < 0
    val ringColor = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val ringAccent = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val unitG = appString(R.string.unit_g)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Box(
                    modifier = Modifier.size(144.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val strokeWidth = 14.dp.toPx()
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                        drawArc(
                            brush = Brush.sweepGradient(listOf(ringColor, ringAccent, ringColor)),
                            startAngle = -90f,
                            sweepAngle = 360f * animatedProgress,
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = abs(remaining).toString(),
                            style = TabularNumberLarge,
                            color = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isOver) appString(R.string.dash_over_kcal) else appString(R.string.dash_remaining),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = appString(R.string.calorie_goal_pct, pctOfGoal),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CalorieStatRow(
                        label = appString(R.string.dash_target),
                        value = "$targetKcal ${appString(R.string.unit_kcal)}",
                        valueColor = MaterialTheme.colorScheme.onSurface
                    )
                    CalorieStatRow(
                        label = appString(R.string.dash_consumed),
                        value = "$consumedKcal ${appString(R.string.unit_kcal)}",
                        valueColor = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MiniNutrientChip(
                            label = appString(R.string.nutrient_fiber),
                            value = "${fiberG.roundToInt()} $unitG",
                            modifier = Modifier.weight(1f)
                        )
                        MiniNutrientChip(
                            label = appString(R.string.nutrient_sugar),
                            value = "${sugarG.roundToInt()} $unitG",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MacroProgressColumn(
                    label = appString(R.string.macro_protein),
                    consumed = proteinG,
                    target = proteinTargetG,
                    color = MacroProteinColor,
                    modifier = Modifier.weight(1f)
                )
                MacroProgressColumn(
                    label = appString(R.string.macro_carbs),
                    consumed = carbsG,
                    target = carbsTargetG,
                    color = MacroCarbsColor,
                    modifier = Modifier.weight(1f)
                )
                MacroProgressColumn(
                    label = appString(R.string.macro_fat),
                    consumed = fatG,
                    target = fatTargetG,
                    color = MacroFatColor,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CalorieStatRow(label: String, value: String, valueColor: Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TabularNumberMedium,
            color = valueColor
        )
    }
}

@Composable
private fun MiniNutrientChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = TabularNumberSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun MacroProgressColumn(
    label: String,
    consumed: Double,
    target: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    val safeTarget = target.coerceAtLeast(1)
    val unitG = appString(R.string.unit_g)
    val progress by animateFloatAsState(
        targetValue = (consumed.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "macro_$label"
    )
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(CircleShape),
                color = color,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = "${consumed.roundToInt()} / $target $unitG",
                style = TabularNumberSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MealSummaryCard(
    meal: MealWithItems,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val unitG = appString(R.string.unit_g)
    val unitKcal = appString(R.string.unit_kcal)
    val shortP = appString(R.string.macro_short_p)
    val shortC = appString(R.string.macro_short_c)
    val shortF = appString(R.string.macro_short_f)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("meal_card_${meal.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = mealCategoryLabel(meal.category),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = localizedTimeText(meal.timestampEpochMs),
                            style = TabularNumberSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SourceTrustBadge(
                            isVerified = meal.hasVerifiedItems || meal.sourceType == FoodSourceType.BARCODE_VERIFIED,
                            sourceType = meal.sourceType
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = meal.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!meal.providerUsed.isNullOrBlank()) {
                        Text(
                            text = meal.providerUsed,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = "${meal.totalCalories.roundToInt()} $unitKcal",
                        style = TabularNumberMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (meal.items.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                meal.items.take(4).forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "• ${item.name} (${item.quantityGrams.roundToInt()} $unitG)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${item.calories.roundToInt()} $unitKcal",
                            style = TabularNumberSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (meal.items.size > 4) {
                    Text(
                        text = "+${meal.items.size - 4} ${appString(R.string.more_items)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerLow,
                        RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$shortP ${meal.totalProteinG.roundToInt()}$unitG",
                    style = TabularNumberSmall,
                    color = MacroProteinColor,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "$shortC ${meal.totalCarbsG.roundToInt()}$unitG",
                    style = TabularNumberSmall,
                    color = MacroCarbsColor,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "$shortF ${meal.totalFatG.roundToInt()}$unitG",
                    style = TabularNumberSmall,
                    color = MacroFatColor,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${appString(R.string.nutrient_fiber)} ${meal.totalFiberG.roundToInt()}$unitG",
                    style = TabularNumberSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (meal.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = appString(R.string.action_favorite),
                        tint = if (meal.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = appString(R.string.action_edit),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = appString(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
fun SourceTrustBadge(isVerified: Boolean, sourceType: FoodSourceType) {
    val bgColor = if (isVerified) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.tertiaryContainer
    }
    val fgColor = if (isVerified) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }
    val icon = when {
        sourceType == FoodSourceType.BARCODE_VERIFIED -> Icons.Filled.QrCodeScanner
        isVerified -> Icons.Filled.Verified
        else -> Icons.Outlined.AutoAwesome
    }
    val label = if (isVerified) {
        appString(R.string.badge_verified_label)
    } else if (sourceType == FoodSourceType.MANUAL) {
        appString(R.string.badge_manual)
    } else {
        appString(R.string.badge_ai_estimate)
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = fgColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fgColor
            )
        }
    }
}
