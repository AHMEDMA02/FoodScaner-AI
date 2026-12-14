package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FoodItemModel
import com.example.data.model.FoodSourceType
import com.example.data.model.MealCategory
import com.example.data.model.SavedFoodModel
import com.example.domain.NutritionCalculator
import com.example.ui.MealDraft
import com.example.ui.theme.TabularNumberMedium
import com.example.ui.theme.TabularNumberSmall
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MealReviewSheet(
    draft: MealDraft,
    savedFoods: List<SavedFoodModel> = emptyList(),
    onUpdateDraft: ((MealDraft) -> MealDraft) -> Unit,
    onConfirmSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showSavedPicker by remember { mutableStateOf(false) }

    val totalKcal = draft.items.sumOf { it.calories }
    val totalP = draft.items.sumOf { it.proteinG }
    val totalC = draft.items.sumOf { it.carbsG }
    val totalF = draft.items.sumOf { it.fatG }
    val totalFiber = draft.items.sumOf { it.fiberG }
    val totalSugar = draft.items.sumOf { it.sugarG }
    val totalSodium = draft.items.sumOf { it.sodiumMg }

    val unitG = appString(R.string.unit_g)
    val unitMg = appString(R.string.unit_mg)
    val unitKcal = appString(R.string.unit_kcal)
    val shortP = appString(R.string.macro_short_p)
    val shortC = appString(R.string.macro_short_c)
    val shortF = appString(R.string.macro_short_f)

    if (showSavedPicker) {
        SavedFoodPickerDialog(
            savedFoods = savedFoods,
            onPick = { picked ->
                onUpdateDraft { current ->
                    val cleanedExisting = current.items.filter { it.name.isNotBlank() || it.calories > 0.0 }
                    current.copy(items = cleanedExisting + picked.toFoodItemModel())
                }
                showSavedPicker = false
            },
            onDismiss = { showSavedPicker = false }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appString(R.string.review_meal_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!draft.providerUsed.isNullOrBlank()) {
                        val fallbackSuffix = if (draft.usedFallback) {
                            " • ${appString(R.string.review_fallback_used)}"
                        } else ""
                        Text(
                            text = "${appString(R.string.review_source)}: ${draft.providerUsed}$fallbackSuffix",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(onClick = {
                    onUpdateDraft { it.copy(isFavorite = !it.isFavorite) }
                }) {
                    Icon(
                        imageVector = if (draft.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = appString(R.string.action_favorite),
                        tint = if (draft.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = appString(R.string.action_close)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Disclaimer distinguishing estimates from label-verified nutrition
            val isVerified = draft.sourceType == FoodSourceType.BARCODE_VERIFIED ||
                draft.items.any { it.isVerifiedNutrition }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isVerified) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.tertiaryContainer
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = if (isVerified) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        }
                    )
                    Text(
                        text = if (isVerified) {
                            appString(R.string.review_verified_notice)
                        } else {
                            appString(R.string.review_estimate_notice)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isVerified) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = draft.title,
                        onValueChange = { title -> onUpdateDraft { it.copy(title = title) } },
                        label = { Text(appString(R.string.review_meal_name)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("review_meal_title_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MealCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = draft.category == cat,
                                onClick = { onUpdateDraft { it.copy(category = cat) } },
                                label = { Text(mealCategoryLabel(cat)) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    DateTimeAdjustRow(
                        timestampMs = draft.timestampEpochMs,
                        onTimestampChange = { newTs ->
                            onUpdateDraft { it.copy(timestampEpochMs = newTs) }
                        }
                    )
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = appString(R.string.review_meal_totals),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${totalKcal.roundToInt()} $unitKcal",
                                    style = TabularNumberMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "$shortP ${totalP.roundToInt()}$unitG  •  " +
                                    "$shortC ${totalC.roundToInt()}$unitG  •  " +
                                    "$shortF ${totalF.roundToInt()}$unitG  •  " +
                                    "${appString(R.string.nutrient_fiber)} ${totalFiber.roundToInt()}$unitG  •  " +
                                    "${appString(R.string.nutrient_sugar)} ${totalSugar.roundToInt()}$unitG  •  " +
                                    "${appString(R.string.nutrient_sodium)} ${totalSodium.roundToInt()}$unitMg",
                                style = TabularNumberSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                itemsIndexed(draft.items) { index, item ->
                    FoodItemEditorCard(
                        item = item,
                        canDelete = draft.items.size > 1,
                        onUpdateItem = { updated ->
                            onUpdateDraft { current ->
                                val mutable = current.items.toMutableList()
                                mutable[index] = updated
                                current.copy(items = mutable)
                            }
                        },
                        onDeleteItem = {
                            onUpdateDraft { current ->
                                val mutable = current.items.toMutableList()
                                mutable.removeAt(index)
                                current.copy(items = mutable)
                            }
                        }
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onUpdateDraft { current ->
                                    current.copy(
                                        items = current.items + FoodItemModel(
                                            name = "",
                                            quantityGrams = 100.0,
                                            calories = 0.0,
                                            proteinG = 0.0,
                                            carbsG = 0.0,
                                            fatG = 0.0,
                                            saturatedFatG = 0.0,
                                            fiberG = 0.0,
                                            sugarG = 0.0,
                                            sodiumMg = 0.0
                                        )
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_food_item_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(appString(R.string.review_add_item))
                        }

                        if (savedFoods.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { showSavedPicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pick_saved_food_button")
                            ) {
                                Icon(Icons.Filled.Bookmarks, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(appString(R.string.saved_foods_add_to_meal))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(appString(R.string.action_cancel))
                }
                Button(
                    onClick = onConfirmSave,
                    enabled = draft.items.any { it.name.isNotBlank() },
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("confirm_save_meal_button")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(appString(R.string.review_confirm_save))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateTimeAdjustRow(
    timestampMs: Long,
    onTimestampChange: (Long) -> Unit
) {
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val currentEpochDay = NutritionCalculator.epochDayOf(timestampMs)
        val todayEpochDay = NutritionCalculator.epochDayOf(System.currentTimeMillis())
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = currentEpochDay * 86_400_000L,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return (utcTimeMillis / 86_400_000L) <= todayEpochDay
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedUtcMillis = pickerState.selectedDateMillis
                        if (pickedUtcMillis != null) {
                            val pickedEpochDay = pickedUtcMillis / 86_400_000L
                            onTimestampChange(
                                NutritionCalculator.composeTimestampForDay(
                                    targetEpochDay = pickedEpochDay,
                                    nowMs = timestampMs
                                )
                            )
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(appString(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(appString(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clickable { showDatePicker = true }
                .padding(vertical = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "${localizedDateText(timestampMs, "EEE, d MMM")} • ${localizedTimeText(timestampMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(
                imageVector = Icons.Filled.CalendarMonth,
                contentDescription = appString(R.string.date_pick_calendar),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TextButton(onClick = {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = timestampMs
                    add(Calendar.HOUR_OF_DAY, -1)
                }
                onTimestampChange(cal.timeInMillis)
            }) {
                Text(appString(R.string.date_hour_minus))
            }
            TextButton(onClick = {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = timestampMs
                    add(Calendar.HOUR_OF_DAY, 1)
                }
                onTimestampChange(cal.timeInMillis)
            }) {
                Text(appString(R.string.date_hour_plus))
            }
            TextButton(onClick = {
                onTimestampChange(System.currentTimeMillis())
            }) {
                Text(appString(R.string.date_now))
            }
        }
    }
}

@Composable
private fun SavedFoodPickerDialog(
    savedFoods: List<SavedFoodModel>,
    onPick: (SavedFoodModel) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val unitG = appString(R.string.unit_g)
    val unitKcal = appString(R.string.unit_kcal)
    val shortP = appString(R.string.macro_short_p)
    val shortC = appString(R.string.macro_short_c)
    val shortF = appString(R.string.macro_short_f)

    val filtered = remember(savedFoods, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) savedFoods
        else savedFoods.filter {
            it.name.contains(trimmed, ignoreCase = true) ||
                it.brand.contains(trimmed, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appString(R.string.saved_foods_pick_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(appString(R.string.saved_foods_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = appString(R.string.saved_foods_no_matches),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.id }) { food ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(food) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = food.name,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "${food.quantityGrams.roundToInt()} $unitG • " +
                                                "$shortP ${food.proteinG.roundToInt()}$unitG " +
                                                "$shortC ${food.carbsG.roundToInt()}$unitG " +
                                                "$shortF ${food.fatG.roundToInt()}$unitG",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${food.calories.roundToInt()} $unitKcal",
                                        style = TabularNumberSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(appString(R.string.action_close))
            }
        }
    )
}

@Composable
private fun FoodItemEditorCard(
    item: FoodItemModel,
    canDelete: Boolean,
    onUpdateItem: (FoodItemModel) -> Unit,
    onDeleteItem: () -> Unit
) {
    var expandedDetails by remember { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = item.name,
                    onValueChange = { onUpdateItem(item.copy(name = it)) },
                    label = { Text(appString(R.string.item_name)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                if (canDelete) {
                    IconButton(onClick = onDeleteItem) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = appString(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (item.cookingMethod.isNotBlank() || item.ingredients.isNotBlank()) {
                Text(
                    text = listOf(item.cookingMethod, item.ingredients)
                        .filter { it.isNotBlank() }
                        .joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumericField(
                    label = appString(R.string.item_grams),
                    value = item.quantityGrams,
                    onValueChange = { newGrams ->
                        onUpdateItem(item.scaledToGrams(newGrams))
                    },
                    modifier = Modifier.weight(1f)
                )
                NumericField(
                    label = appString(R.string.unit_kcal),
                    value = item.calories,
                    onValueChange = { onUpdateItem(item.copy(calories = it)) },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumericField(
                    label = appString(R.string.macro_protein_g),
                    value = item.proteinG,
                    onValueChange = { onUpdateItem(item.copy(proteinG = it)) },
                    modifier = Modifier.weight(1f)
                )
                NumericField(
                    label = appString(R.string.macro_carbs_g),
                    value = item.carbsG,
                    onValueChange = { onUpdateItem(item.copy(carbsG = it)) },
                    modifier = Modifier.weight(1f)
                )
                NumericField(
                    label = appString(R.string.macro_fat_g),
                    value = item.fatG,
                    onValueChange = { onUpdateItem(item.copy(fatG = it)) },
                    modifier = Modifier.weight(1f)
                )
            }

            TextButton(onClick = { expandedDetails = !expandedDetails }) {
                Text(
                    text = if (expandedDetails) {
                        appString(R.string.hide_micros)
                    } else {
                        appString(R.string.show_micros)
                    }
                )
            }

            if (expandedDetails) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericField(
                        label = appString(R.string.nutrient_sat_fat_g),
                        value = item.saturatedFatG,
                        onValueChange = { onUpdateItem(item.copy(saturatedFatG = it)) },
                        modifier = Modifier.weight(1f)
                    )
                    NumericField(
                        label = appString(R.string.nutrient_fiber_g),
                        value = item.fiberG,
                        onValueChange = { onUpdateItem(item.copy(fiberG = it)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericField(
                        label = appString(R.string.nutrient_sugar_g),
                        value = item.sugarG,
                        onValueChange = { onUpdateItem(item.copy(sugarG = it)) },
                        modifier = Modifier.weight(1f)
                    )
                    NumericField(
                        label = appString(R.string.nutrient_sodium_mg),
                        value = item.sodiumMg,
                        onValueChange = { onUpdateItem(item.copy(sodiumMg = it)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = item.ingredients,
                    onValueChange = { onUpdateItem(item.copy(ingredients = it)) },
                    label = { Text(appString(R.string.item_ingredients)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun NumericField(
    label: String,
    value: Double,
    onValueChange: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    var text by remember(value) {
        mutableStateOf(
            if (value == value.roundToInt().toDouble()) {
                value.roundToInt().toString()
            } else {
                String.format(Locale.US, "%.1f", value)
            }
        )
    }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw
            raw.replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0.0 }?.let(onValueChange)
        },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}
