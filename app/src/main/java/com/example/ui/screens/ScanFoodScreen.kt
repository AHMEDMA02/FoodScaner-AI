package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AiProviderSettings
import com.example.data.model.MealCategory
import com.example.data.model.MealWithItems
import com.example.data.model.SavedFoodModel
import com.example.data.remote.BarcodeLookupOutcome
import com.example.ui.AnalysisUiState
import com.example.ui.BarcodeScanUiState
import com.example.ui.components.aiErrorMessage
import com.example.ui.components.appString
import com.example.ui.components.mealCategoryLabel
import com.example.ui.theme.MacroCarbsColor
import com.example.ui.theme.MacroFatColor
import com.example.ui.theme.MacroProteinColor
import com.example.ui.theme.TabularNumberSmall
import com.example.util.NormalizedCropRect
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import java.io.File
import kotlin.math.roundToInt

enum class ScanTab {
    PHOTO,
    BARCODE,
    TEXT,
    SAVED_FOODS,
    FAVORITES
}

private enum class CropPreset(val rect: NormalizedCropRect) {
    FULL(NormalizedCropRect(0f, 0f, 1f, 1f)),
    CENTER(NormalizedCropRect(0.15f, 0.15f, 0.85f, 0.85f)),
    TIGHT(NormalizedCropRect(0.25f, 0.25f, 0.75f, 0.75f))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScanFoodScreen(
    initialTab: ScanTab,
    tabRequestKey: Int = 0,
    aiSettings: AiProviderSettings,
    analysisState: AnalysisUiState,
    barcodeState: BarcodeScanUiState,
    favoriteMeals: List<MealWithItems>,
    savedFoods: List<SavedFoodModel>,
    onAnalyzeImage: (Uri, NormalizedCropRect, Int, String?, MealCategory) -> Unit,
    onAnalyzeText: (String, MealCategory) -> Unit,
    onLookupBarcode: (String, MealCategory) -> Unit,
    onResetAnalysis: () -> Unit,
    onResetBarcode: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenManualMeal: (MealCategory) -> Unit,
    onSelectFavorite: (MealWithItems) -> Unit,
    onSelectSavedFood: (SavedFoodModel, MealCategory) -> Unit,
    onDeleteSavedFood: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember(initialTab, tabRequestKey) { mutableStateOf(initialTab) }
    var selectedCategory by remember { mutableStateOf(MealCategory.LUNCH) }
    var savedSearchQuery by remember { mutableStateOf("") }

    val filteredSavedFoods = remember(savedFoods, savedSearchQuery) {
        val q = savedSearchQuery.trim()
        if (q.isEmpty()) savedFoods
        else savedFoods.filter {
            it.name.contains(q, ignoreCase = true) || it.brand.contains(q, ignoreCase = true)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = activeTab.ordinal,
            edgePadding = 12.dp
        ) {
            Tab(
                selected = activeTab == ScanTab.PHOTO,
                onClick = { activeTab = ScanTab.PHOTO },
                text = { Text(appString(R.string.scan_mode_photo), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("tab_scan_photo")
            )
            Tab(
                selected = activeTab == ScanTab.BARCODE,
                onClick = { activeTab = ScanTab.BARCODE },
                text = { Text(appString(R.string.scan_mode_barcode), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("tab_scan_barcode")
            )
            Tab(
                selected = activeTab == ScanTab.TEXT,
                onClick = { activeTab = ScanTab.TEXT },
                text = { Text(appString(R.string.scan_mode_text), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("tab_scan_text")
            )
            Tab(
                selected = activeTab == ScanTab.SAVED_FOODS,
                onClick = { activeTab = ScanTab.SAVED_FOODS },
                text = { Text(appString(R.string.saved_foods_tab), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("tab_scan_saved_foods")
            )
            Tab(
                selected = activeTab == ScanTab.FAVORITES,
                onClick = { activeTab = ScanTab.FAVORITES },
                text = { Text(appString(R.string.scan_mode_favorites), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("tab_scan_favorites")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MealCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(mealCategoryLabel(cat)) }
                        )
                    }
                }
            }

            when (activeTab) {
                ScanTab.PHOTO -> {
                    item {
                        PhotoRecognitionSection(
                            aiSettings = aiSettings,
                            analysisState = analysisState,
                            selectedCategory = selectedCategory,
                            onAnalyzeImage = onAnalyzeImage,
                            onResetAnalysis = onResetAnalysis,
                            onOpenAiSettings = onOpenAiSettings
                        )
                    }
                }
                ScanTab.BARCODE -> {
                    item {
                        BarcodeScannerSection(
                            aiSettings = aiSettings,
                            barcodeState = barcodeState,
                            selectedCategory = selectedCategory,
                            onLookupBarcode = onLookupBarcode,
                            onResetBarcode = onResetBarcode,
                            onAnalyzeQrText = { qrText, cat ->
                                onResetBarcode()
                                activeTab = ScanTab.TEXT
                                onAnalyzeText(qrText, cat)
                            },
                            onSwitchToTextAi = { activeTab = ScanTab.TEXT },
                            onOpenManualMeal = { onOpenManualMeal(selectedCategory) }
                        )
                    }
                }
                ScanTab.TEXT -> {
                    item {
                        TextRecognitionSection(
                            aiSettings = aiSettings,
                            analysisState = analysisState,
                            selectedCategory = selectedCategory,
                            onAnalyzeText = onAnalyzeText,
                            onResetAnalysis = onResetAnalysis,
                            onOpenAiSettings = onOpenAiSettings
                        )
                    }
                }
                ScanTab.SAVED_FOODS -> {
                    item {
                        OutlinedTextField(
                            value = savedSearchQuery,
                            onValueChange = { savedSearchQuery = it },
                            placeholder = { Text(appString(R.string.saved_foods_search_hint)) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("saved_foods_search_input")
                        )
                    }
                    if (savedFoods.isEmpty()) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Bookmarks,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = appString(R.string.saved_foods_empty_title),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = appString(R.string.saved_foods_empty_body),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else if (filteredSavedFoods.isEmpty()) {
                        item {
                            Text(
                                text = appString(R.string.saved_foods_no_matches),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(filteredSavedFoods, key = { it.id }) { food ->
                            SavedFoodItemCard(
                                food = food,
                                onLog = { onSelectSavedFood(food, selectedCategory) },
                                onDelete = { onDeleteSavedFood(food.id) }
                            )
                        }
                    }
                }
                ScanTab.FAVORITES -> {
                    if (favoriteMeals.isEmpty()) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Favorite,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = appString(R.string.favorites_empty_title),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = appString(R.string.favorites_empty_body),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(favoriteMeals, key = { it.id }) { meal ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(meal.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${meal.totalCalories.roundToInt()} ${appString(R.string.unit_kcal)} • " +
                                                appString(R.string.items_count_short, meal.items.size),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(onClick = { onSelectFavorite(meal) }) {
                                        Text(appString(R.string.action_log_meal))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedFoodItemCard(
    food: SavedFoodModel,
    onLog: () -> Unit,
    onDelete: () -> Unit
) {
    val unitG = appString(R.string.unit_g)
    val unitKcal = appString(R.string.unit_kcal)
    val shortP = appString(R.string.macro_short_p)
    val shortC = appString(R.string.macro_short_c)
    val shortF = appString(R.string.macro_short_f)

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_food_card_${food.id}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = food.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (food.brand.isNotBlank()) {
                    Text(
                        text = food.brand,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${food.quantityGrams.roundToInt()} $unitG • ${food.calories.roundToInt()} $unitKcal",
                        style = TabularNumberSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "$shortP ${food.proteinG.roundToInt()}$unitG",
                        style = TabularNumberSmall,
                        color = MacroProteinColor
                    )
                    Text(
                        text = "$shortC ${food.carbsG.roundToInt()}$unitG",
                        style = TabularNumberSmall,
                        color = MacroCarbsColor
                    )
                    Text(
                        text = "$shortF ${food.fatG.roundToInt()}$unitG",
                        style = TabularNumberSmall,
                        color = MacroFatColor
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = appString(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error
                )
            }
            Button(onClick = onLog) {
                Text(appString(R.string.action_log_meal))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoRecognitionSection(
    aiSettings: AiProviderSettings,
    analysisState: AnalysisUiState,
    selectedCategory: MealCategory,
    onAnalyzeImage: (Uri, NormalizedCropRect, Int, String?, MealCategory) -> Unit,
    onResetAnalysis: () -> Unit,
    onOpenAiSettings: () -> Unit
) {
    val context = LocalContext.current
    var selectedImageUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCaptureUriString by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedImageUri = remember(selectedImageUriString) {
        selectedImageUriString?.let { Uri.parse(it) }
    }
    var cropPreset by remember { mutableStateOf(CropPreset.FULL) }
    var rotationDegrees by remember { mutableIntStateOf(0) }
    var clarificationText by remember { mutableStateOf("") }
    var permissionDeniedBanner by remember { mutableStateOf(false) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCaptureUriString
        if (success && captured != null) {
            selectedImageUriString = captured
            cropPreset = CropPreset.FULL
            rotationDegrees = 0
            onResetAnalysis()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedBanner = false
            val uri = createTempImageUri(context)
            pendingCaptureUriString = uri.toString()
            takePictureLauncher.launch(uri)
        } else {
            permissionDeniedBanner = true
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedImageUriString = uri.toString()
            cropPreset = CropPreset.FULL
            rotationDegrees = 0
            onResetAnalysis()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!aiSettings.hasAnyConfiguredProvider) {
            AiUnavailableCard(onOpenAiSettings = onOpenAiSettings)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        val uri = createTempImageUri(context)
                        pendingCaptureUriString = uri.toString()
                        takePictureLauncher.launch(uri)
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("capture_food_photo_button")
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(appString(R.string.photo_take))
            }

            OutlinedButton(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("pick_food_gallery_button")
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(appString(R.string.photo_gallery))
            }
        }

        if (permissionDeniedBanner) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = appString(R.string.camera_permission_denied),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        val currentUri = selectedImageUri
        if (currentUri != null) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = currentUri,
                            contentDescription = appString(R.string.photo_preview_desc),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .rotate(rotationDegrees.toFloat())
                        )
                        if (cropPreset != CropPreset.FULL) {
                            val inset = if (cropPreset == CropPreset.CENTER) 28.dp else 48.dp
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(inset)
                                    .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CropPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = cropPreset == preset,
                                onClick = { cropPreset = preset },
                                leadingIcon = {
                                    Icon(Icons.Filled.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = {
                                    Text(
                                        when (preset) {
                                            CropPreset.FULL -> appString(R.string.crop_full)
                                            CropPreset.CENTER -> appString(R.string.crop_center)
                                            CropPreset.TIGHT -> appString(R.string.crop_tight)
                                        }
                                    )
                                }
                            )
                        }
                        OutlinedButton(onClick = { rotationDegrees = (rotationDegrees + 90) % 360 }) {
                            Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(appString(R.string.action_rotate))
                        }
                    }

                    Button(
                        onClick = {
                            onAnalyzeImage(
                                currentUri,
                                cropPreset.rect,
                                rotationDegrees,
                                clarificationText.takeIf { it.isNotBlank() },
                                selectedCategory
                            )
                        },
                        enabled = aiSettings.hasAnyConfiguredProvider && analysisState !is AnalysisUiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("analyze_photo_button")
                    ) {
                        if (analysisState is AnalysisUiState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(appString(R.string.ai_analyzing))
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(appString(R.string.photo_analyze_button))
                        }
                    }
                }
            }
        }

        AnalysisFeedbackBlock(
            analysisState = analysisState,
            clarificationInput = clarificationText,
            onClarificationChange = { clarificationText = it },
            onSubmitClarification = {
                val uri = selectedImageUri ?: return@AnalysisFeedbackBlock
                onAnalyzeImage(uri, cropPreset.rect, rotationDegrees, clarificationText, selectedCategory)
            },
            onRetry = {
                val uri = selectedImageUri ?: return@AnalysisFeedbackBlock
                onAnalyzeImage(uri, cropPreset.rect, rotationDegrees, clarificationText.takeIf { it.isNotBlank() }, selectedCategory)
            },
            onOpenAiSettings = onOpenAiSettings
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BarcodeScannerSection(
    aiSettings: AiProviderSettings,
    barcodeState: BarcodeScanUiState,
    selectedCategory: MealCategory,
    onLookupBarcode: (String, MealCategory) -> Unit,
    onResetBarcode: () -> Unit,
    onAnalyzeQrText: (String, MealCategory) -> Unit,
    onSwitchToTextAi: () -> Unit,
    onOpenManualMeal: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var torchEnabled by remember { mutableStateOf(false) }
    var scannerPaused by remember { mutableStateOf(false) }
    var frozenPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var manualBarcode by remember { mutableStateOf("") }
    var lastScannedCode by remember { mutableStateOf("") }
    var lastScannedAtMs by remember { mutableLongStateOf(0L) }

    val currentCategory by rememberUpdatedState(selectedCategory)
    val currentBarcodeState by rememberUpdatedState(barcodeState)
    val isScannerPaused by rememberUpdatedState(scannerPaused)

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val resumeScanner: () -> Unit = {
        frozenPreviewBitmap = null
        scannerPaused = false
        lastScannedCode = ""
        lastScannedAtMs = 0L
        onResetBarcode()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = appString(R.string.barcode_title),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = appString(R.string.barcode_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (hasCameraPermission) {
            val cameraController = remember {
                LifecycleCameraController(context).apply {
                    setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
                }
            }

            DisposableEffect(lifecycleOwner, scannerPaused) {
                if (scannerPaused) {
                    torchEnabled = false
                    cameraController.enableTorch(false)
                    cameraController.clearImageAnalysisAnalyzer()
                    cameraController.unbind()
                    onDispose {}
                } else {
                    val options = BarcodeScannerOptions.Builder()
                        .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
                        .build()
                    val scanner = BarcodeScanning.getClient(options)
                    val mainExecutor = ContextCompat.getMainExecutor(context)

                    cameraController.setImageAnalysisAnalyzer(
                        mainExecutor,
                        MlKitAnalyzer(
                            listOf(scanner),
                            ImageAnalysis.COORDINATE_SYSTEM_ORIGINAL,
                            mainExecutor
                        ) { result ->
                            if (isScannerPaused || currentBarcodeState is BarcodeScanUiState.LookingUp) {
                                return@MlKitAnalyzer
                            }
                            val barcodes = result?.getValue(scanner).orEmpty()
                            val code = barcodes.firstNotNullOfOrNull { item ->
                                item.rawValue?.takeIf { it.isNotBlank() }
                                    ?: item.displayValue?.takeIf { it.isNotBlank() }
                            } ?: return@MlKitAnalyzer

                            val now = System.currentTimeMillis()
                            if (code != lastScannedCode || (now - lastScannedAtMs) > 4000L) {
                                lastScannedCode = code
                                lastScannedAtMs = now
                                manualBarcode = code
                                frozenPreviewBitmap = previewViewRef?.bitmap
                                scannerPaused = true
                                cameraController.clearImageAnalysisAnalyzer()
                                onLookupBarcode(code, currentCategory)
                            }
                        }
                    )
                    cameraController.bindToLifecycle(lifecycleOwner)
                    onDispose {
                        cameraController.clearImageAnalysisAnalyzer()
                        cameraController.unbind()
                        scanner.close()
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            controller = cameraController
                            previewViewRef = this
                        }
                    },
                    update = { view ->
                        previewViewRef = view
                        if (view.controller !== cameraController) {
                            view.controller = cameraController
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                val capturedBitmap = frozenPreviewBitmap
                if (scannerPaused) {
                    if (capturedBitmap != null) {
                        Image(
                            bitmap = capturedBitmap.asImageBitmap(),
                            contentDescription = appString(R.string.barcode_paused_badge),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f))
                    )
                }

                // Viewfinder frame
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(width = 220.dp, height = 160.dp)
                        .border(
                            width = 2.dp,
                            color = if (scannerPaused) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(14.dp)
                        )
                )

                if (scannerPaused) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PauseCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = appString(R.string.barcode_paused_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    Button(
                        onClick = resumeScanner,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                            .testTag("resume_barcode_scanner_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(appString(R.string.barcode_resume_scanner))
                    }
                } else {
                    IconButton(
                        onClick = {
                            torchEnabled = !torchEnabled
                            cameraController.enableTorch(torchEnabled)
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50))
                    ) {
                        Icon(
                            imageVector = if (torchEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                            contentDescription = appString(R.string.barcode_toggle_torch),
                            tint = Color.White
                        )
                    }
                }
            }
        } else {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.QrCodeScanner,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = appString(R.string.barcode_permission_prompt),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier.testTag("grant_camera_barcode_button")
                    ) {
                        Text(appString(R.string.barcode_enable_camera))
                    }
                }
            }
        }

        // Manual barcode / QR lookup fallback
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = manualBarcode,
                onValueChange = { manualBarcode = it },
                label = { Text(appString(R.string.barcode_manual_label)) },
                placeholder = { Text("3017624010701") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier
                    .weight(1f)
                    .testTag("manual_barcode_input")
            )
            Button(
                onClick = {
                    if (hasCameraPermission && !scannerPaused) {
                        frozenPreviewBitmap = previewViewRef?.bitmap
                        scannerPaused = true
                    }
                    onLookupBarcode(manualBarcode, selectedCategory)
                },
                enabled = manualBarcode.isNotBlank() && barcodeState !is BarcodeScanUiState.LookingUp,
                modifier = Modifier.testTag("lookup_barcode_button")
            ) {
                Icon(Icons.Filled.Search, contentDescription = appString(R.string.barcode_lookup))
            }
        }

        when (barcodeState) {
            is BarcodeScanUiState.LookingUp -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            text = appString(R.string.barcode_searching, barcodeState.barcode),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            is BarcodeScanUiState.QrContentDetected -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = appString(R.string.barcode_qr_detected_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = barcodeState.rawContent,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (aiSettings.hasAnyConfiguredProvider) {
                                Button(
                                    onClick = { onAnalyzeQrText(barcodeState.rawContent, selectedCategory) },
                                    modifier = Modifier.testTag("analyze_qr_with_ai_button")
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(appString(R.string.barcode_qr_analyze_ai))
                                }
                            }
                            OutlinedButton(onClick = onOpenManualMeal) {
                                Text(appString(R.string.action_add_manual))
                            }
                            OutlinedButton(onClick = resumeScanner) {
                                Text(appString(R.string.barcode_scan_again))
                            }
                        }
                    }
                }
            }
            is BarcodeScanUiState.Error -> {
                val msg = when (val out = barcodeState.outcome) {
                    is BarcodeLookupOutcome.NotFound -> appString(R.string.barcode_not_found, out.barcode)
                    is BarcodeLookupOutcome.IncompleteNutrition ->
                        appString(R.string.barcode_incomplete, out.productName)
                    is BarcodeLookupOutcome.NetworkError ->
                        appString(R.string.barcode_network_error, out.detail)
                    is BarcodeLookupOutcome.Found -> ""
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        val qrRaw = barcodeState.rawQrPayload
                        if (!qrRaw.isNullOrBlank()) {
                            Text(
                                text = qrRaw,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(onClick = {
                                onResetBarcode()
                                if (manualBarcode.isNotBlank()) {
                                    onLookupBarcode(manualBarcode, selectedCategory)
                                }
                            }) {
                                Text(appString(R.string.action_retry))
                            }
                            if (scannerPaused) {
                                OutlinedButton(onClick = resumeScanner) {
                                    Text(appString(R.string.barcode_scan_again))
                                }
                            }
                            if (!qrRaw.isNullOrBlank() && aiSettings.hasAnyConfiguredProvider) {
                                Button(onClick = { onAnalyzeQrText(qrRaw, selectedCategory) }) {
                                    Text(appString(R.string.barcode_qr_analyze_ai))
                                }
                            }
                            OutlinedButton(onClick = onOpenManualMeal) {
                                Text(appString(R.string.action_add_manual))
                            }
                            OutlinedButton(onClick = onSwitchToTextAi) {
                                Text(appString(R.string.scan_mode_text))
                            }
                        }
                    }
                }
            }
            BarcodeScanUiState.Idle -> Unit
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextRecognitionSection(
    aiSettings: AiProviderSettings,
    analysisState: AnalysisUiState,
    selectedCategory: MealCategory,
    onAnalyzeText: (String, MealCategory) -> Unit,
    onResetAnalysis: () -> Unit,
    onOpenAiSettings: () -> Unit
) {
    var description by remember { mutableStateOf("") }
    var emptyError by remember { mutableStateOf(false) }

    val examples = listOf(
        appString(R.string.text_example_1),
        appString(R.string.text_example_2),
        appString(R.string.text_example_3)
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!aiSettings.hasAnyConfiguredProvider) {
            AiUnavailableCard(onOpenAiSettings = onOpenAiSettings)
        }

        OutlinedTextField(
            value = description,
            onValueChange = {
                description = it
                emptyError = false
                if (analysisState is AnalysisUiState.Error) onResetAnalysis()
            },
            label = { Text(appString(R.string.text_meal_label)) },
            placeholder = { Text(appString(R.string.text_example_1)) },
            minLines = 3,
            maxLines = 6,
            isError = emptyError,
            supportingText = if (emptyError) {
                { Text(appString(R.string.err_empty_description)) }
            } else null,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("text_meal_description_input")
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            examples.forEach { sample ->
                FilterChip(
                    selected = description == sample,
                    onClick = {
                        description = sample
                        emptyError = false
                    },
                    label = { Text(sample, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }

        Button(
            onClick = {
                if (description.isBlank()) {
                    emptyError = true
                } else {
                    onAnalyzeText(description, selectedCategory)
                }
            },
            enabled = aiSettings.hasAnyConfiguredProvider && analysisState !is AnalysisUiState.Loading,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("analyze_text_button")
        ) {
            if (analysisState is AnalysisUiState.Loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(appString(R.string.ai_analyzing))
            } else {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(appString(R.string.text_analyze_button))
            }
        }

        AnalysisFeedbackBlock(
            analysisState = analysisState,
            clarificationInput = "",
            onClarificationChange = {},
            onSubmitClarification = {},
            onRetry = { if (description.isNotBlank()) onAnalyzeText(description, selectedCategory) },
            onOpenAiSettings = onOpenAiSettings
        )
    }
}

@Composable
private fun AiUnavailableCard(onOpenAiSettings: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Text(
                text = appString(R.string.dash_ai_unconfigured_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = onOpenAiSettings) {
                Text(appString(R.string.action_configure))
            }
        }
    }
}

@Composable
private fun AnalysisFeedbackBlock(
    analysisState: AnalysisUiState,
    clarificationInput: String,
    onClarificationChange: (String) -> Unit,
    onSubmitClarification: () -> Unit,
    onRetry: () -> Unit,
    onOpenAiSettings: () -> Unit
) {
    when (analysisState) {
        is AnalysisUiState.NeedsClarification -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = appString(R.string.ai_clarification_needed),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = analysisState.question.ifBlank {
                            appString(R.string.ai_clarification_default)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    OutlinedTextField(
                        value = clarificationInput,
                        onValueChange = onClarificationChange,
                        label = { Text(appString(R.string.ai_clarification_hint)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = onSubmitClarification,
                        enabled = clarificationInput.isNotBlank()
                    ) {
                        Text(appString(R.string.ai_reanalyze))
                    }
                }
            }
        }
        is AnalysisUiState.Error -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = aiErrorMessage(analysisState.error),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onRetry) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(appString(R.string.action_retry))
                        }
                        OutlinedButton(onClick = onOpenAiSettings) {
                            Text(appString(R.string.settings_ai_providers))
                        }
                    }
                }
            }
        }
        else -> Unit
    }
}

private fun createTempImageUri(context: Context): Uri {
    val imagesDir = File(context.cacheDir, "images").apply { mkdirs() }
    val file = File(imagesDir, "food_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
