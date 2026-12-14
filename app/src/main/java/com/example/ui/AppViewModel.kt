package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.FoodScanerApplication
import com.example.R
import com.example.data.local.AppUiSettings
import com.example.data.model.ActivityLevel
import com.example.data.model.AiProviderSettings
import com.example.data.model.AiProviderType
import com.example.data.model.AppLanguage
import com.example.data.model.DailyNutritionSummary
import com.example.data.model.FitnessGoal
import com.example.data.model.FoodItemModel
import com.example.data.model.FoodSourceType
import com.example.data.model.MealCategory
import com.example.data.model.MealWithItems
import com.example.data.model.SavedFoodModel
import com.example.data.model.Sex
import com.example.data.model.ThemeMode
import com.example.data.model.UnitSystem
import com.example.data.model.UserProfileModel
import com.example.data.model.WeightEntryModel
import com.example.data.remote.AiCallOutcome
import com.example.data.remote.AiConnectionTestResult
import com.example.data.remote.AiProviderError
import com.example.data.remote.BarcodeLookupOutcome
import com.example.data.remote.BarcodePayloadParser
import com.example.domain.NutritionCalculator
import com.example.domain.WeightProgressSummary
import com.example.ui.components.createLocalizedContext
import com.example.util.ImageEncodingUtil
import com.example.util.NormalizedCropRect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class ProfileLoadState {
    data object Loading : ProfileLoadState()
    data class Ready(val profile: UserProfileModel?) : ProfileLoadState()
}

sealed class AnalysisUiState {
    data object Idle : AnalysisUiState()
    data object Loading : AnalysisUiState()
    data class NeedsClarification(
        val question: String,
        val partialTitle: String,
        val partialItems: List<FoodItemModel>,
        val providerUsed: AiProviderType,
        val modelUsed: String,
        val usedFallback: Boolean
    ) : AnalysisUiState()

    data class Error(val error: AiProviderError) : AnalysisUiState()
}

sealed class BarcodeScanUiState {
    data object Idle : BarcodeScanUiState()
    data class LookingUp(val barcode: String) : BarcodeScanUiState()
    data class QrContentDetected(val rawContent: String) : BarcodeScanUiState()
    data class Error(val outcome: BarcodeLookupOutcome, val rawQrPayload: String? = null) : BarcodeScanUiState()
}

data class MealDraft(
    val editingMealId: Long = 0L,
    val title: String = "",
    val category: MealCategory = MealCategory.LUNCH,
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val notes: String = "",
    val isFavorite: Boolean = false,
    val sourceType: FoodSourceType = FoodSourceType.MANUAL,
    val providerUsed: String? = null,
    val usedFallback: Boolean = false,
    val analysisNotes: String = "",
    val items: List<FoodItemModel> = emptyList()
)

data class ProviderTestState(
    val testing: Boolean = false,
    val result: AiConnectionTestResult? = null
)

enum class HistoryRange {
    DAILY,
    WEEKLY,
    MONTHLY
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as FoodScanerApplication).container
    private val prefs = container.preferencesStore
    private val repo = container.nutritionRepository
    private val ai = container.aiOrchestrator
    private val openFoodFacts = container.openFoodFactsClient

    private var lastKnownTodayEpochDay = NutritionCalculator.epochDayOf(System.currentTimeMillis())

    val uiSettings: StateFlow<AppUiSettings> = prefs.uiSettingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppUiSettings()
    )

    val aiSettings: StateFlow<AiProviderSettings> = prefs.aiSettingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AiProviderSettings()
    )

    val profileLoadState: StateFlow<ProfileLoadState> = repo.profileFlow
        .map<UserProfileModel?, ProfileLoadState> { ProfileLoadState.Ready(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ProfileLoadState.Loading
        )

    val profile: StateFlow<UserProfileModel?> = repo.profileFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = null
    )

    val allMeals: StateFlow<List<MealWithItems>> = repo.allMealsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val favoriteMeals: StateFlow<List<MealWithItems>> = repo.favoriteMealsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val savedFoods: StateFlow<List<SavedFoodModel>> = repo.savedFoodsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val weightEntries: StateFlow<List<WeightEntryModel>> = repo.allWeightsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _selectedDashboardEpochDay = MutableStateFlow(lastKnownTodayEpochDay)
    val selectedDashboardEpochDay: StateFlow<Long> = _selectedDashboardEpochDay.asStateFlow()

    private val _historyRange = MutableStateFlow(HistoryRange.WEEKLY)
    val historyRange: StateFlow<HistoryRange> = _historyRange.asStateFlow()

    val dashboardMeals: StateFlow<List<MealWithItems>> = combine(
        allMeals,
        _selectedDashboardEpochDay
    ) { meals, day ->
        meals.filter { NutritionCalculator.epochDayOf(it.timestampEpochMs) == day }
            .sortedBy { it.timestampEpochMs }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dashboardSummary: StateFlow<DailyNutritionSummary> = combine(
        allMeals,
        _selectedDashboardEpochDay
    ) { meals, day ->
        NutritionCalculator.summarizeDay(day, meals)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        DailyNutritionSummary(lastKnownTodayEpochDay, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0)
    )

    val historySeries: StateFlow<List<DailyNutritionSummary>> = combine(
        allMeals,
        _historyRange,
        _selectedDashboardEpochDay
    ) { meals, range, anchorDay ->
        val days = when (range) {
            HistoryRange.DAILY -> 1
            HistoryRange.WEEKLY -> 7
            HistoryRange.MONTHLY -> 30
        }
        NutritionCalculator.summarizeRange(anchorDay, days, meals)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val weightProgress: StateFlow<WeightProgressSummary> = combine(
        weightEntries,
        profile
    ) { weights, prof ->
        NutritionCalculator.calculateWeightProgress(
            entries = weights,
            fallbackCurrentKg = prof?.currentWeightKg ?: 70.0,
            fallbackStartKg = prof?.startingWeightKg ?: 70.0,
            targetWeightKg = prof?.targetWeightKg ?: 70.0
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        WeightProgressSummary(70.0, 70.0, 70.0, 0.0, 0.0, 0.0, 1f)
    )

    private val _geminiTestState = MutableStateFlow(ProviderTestState())
    val geminiTestState: StateFlow<ProviderTestState> = _geminiTestState.asStateFlow()

    private val _nvidiaTestState = MutableStateFlow(ProviderTestState())
    val nvidiaTestState: StateFlow<ProviderTestState> = _nvidiaTestState.asStateFlow()

    private val _analysisState = MutableStateFlow<AnalysisUiState>(AnalysisUiState.Idle)
    val analysisState: StateFlow<AnalysisUiState> = _analysisState.asStateFlow()

    private val _barcodeState = MutableStateFlow<BarcodeScanUiState>(BarcodeScanUiState.Idle)
    val barcodeState: StateFlow<BarcodeScanUiState> = _barcodeState.asStateFlow()

    private val _mealDraft = MutableStateFlow<MealDraft?>(null)
    val mealDraft: StateFlow<MealDraft?> = _mealDraft.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repo.backfillSavedFoodsFromHistoryIfEmpty()
        }
    }

    private fun localizedAppString(resId: Int, vararg args: Any): String {
        val ctx = getApplication<Application>().createLocalizedContext(uiSettings.value.language)
        return if (args.isEmpty()) ctx.getString(resId) else ctx.getString(resId, *args)
    }

    private fun defaultDraftTimestamp(): Long {
        syncTodayIfDayChanged()
        return NutritionCalculator.composeTimestampForDay(_selectedDashboardEpochDay.value)
    }

    fun syncTodayIfDayChanged() {
        val currentToday = NutritionCalculator.epochDayOf(System.currentTimeMillis())
        if (currentToday != lastKnownTodayEpochDay) {
            if (_selectedDashboardEpochDay.value == lastKnownTodayEpochDay) {
                _selectedDashboardEpochDay.value = currentToday
            }
            lastKnownTodayEpochDay = currentToday
        }
    }

    fun consumeStatusMessage() {
        _statusMessage.value = null
    }

    fun selectDashboardDay(epochDay: Long) {
        val currentToday = NutritionCalculator.epochDayOf(System.currentTimeMillis())
        lastKnownTodayEpochDay = currentToday
        _selectedDashboardEpochDay.value = epochDay.coerceAtMost(currentToday)
    }

    fun setHistoryRange(range: HistoryRange) {
        _historyRange.value = range
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { prefs.setLanguage(language) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setAiWizardCompleted(completed: Boolean) {
        viewModelScope.launch { prefs.setAiWizardCompleted(completed) }
    }

    fun setPreferredProvider(provider: AiProviderType) {
        viewModelScope.launch { prefs.setPreferredProvider(provider) }
    }

    fun setAutoFallbackEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoFallbackEnabled(enabled) }
    }

    fun testAndSaveProvider(
        provider: AiProviderType,
        enabled: Boolean,
        apiKey: String,
        modelName: String
    ) {
        val stateFlow = if (provider == AiProviderType.GEMINI) _geminiTestState else _nvidiaTestState
        stateFlow.value = ProviderTestState(testing = true, result = null)
        viewModelScope.launch {
            val result = ai.testConnection(provider, apiKey, modelName)
            stateFlow.value = ProviderTestState(testing = false, result = result)
            if (result is AiConnectionTestResult.Verified) {
                prefs.saveProviderConfig(
                    provider = provider,
                    enabled = enabled,
                    apiKey = apiKey,
                    modelName = result.modelName,
                    verifiedAtEpochMs = System.currentTimeMillis()
                )
            }
        }
    }

    fun saveProviderWithoutRetest(
        provider: AiProviderType,
        enabled: Boolean,
        apiKey: String,
        modelName: String
    ) {
        viewModelScope.launch {
            prefs.saveProviderConfig(
                provider = provider,
                enabled = enabled,
                apiKey = apiKey,
                modelName = modelName,
                verifiedAtEpochMs = null
            )
        }
    }

    fun clearTestState(provider: AiProviderType) {
        if (provider == AiProviderType.GEMINI) {
            _geminiTestState.value = ProviderTestState()
        } else {
            _nvidiaTestState.value = ProviderTestState()
        }
    }

    fun setProviderEnabled(provider: AiProviderType, enabled: Boolean) {
        viewModelScope.launch { prefs.setProviderEnabled(provider, enabled) }
    }

    fun removeProviderCredentials(provider: AiProviderType) {
        clearTestState(provider)
        viewModelScope.launch { prefs.removeProviderCredentials(provider) }
    }

    fun saveUserProfile(profile: UserProfileModel, logInitialWeight: Boolean = false) {
        viewModelScope.launch {
            repo.saveProfile(profile.copy(onboardingCompleted = true))
            if (logInitialWeight) {
                repo.logWeight(
                    weightKg = profile.currentWeightKg,
                    timestampEpochMs = System.currentTimeMillis(),
                    note = localizedAppString(R.string.weight_initial_note)
                )
            }
        }
    }

    fun analyzeFoodImage(
        imageUri: Uri,
        cropRect: NormalizedCropRect,
        rotationDegrees: Int,
        clarificationNote: String?,
        defaultCategory: MealCategory
    ) {
        _analysisState.value = AnalysisUiState.Loading
        viewModelScope.launch {
            val encodedResult = ImageEncodingUtil.encodeUriToBase64Jpeg(
                context = getApplication(),
                uri = imageUri,
                cropRect = cropRect,
                rotationDegrees = rotationDegrees
            )
            if (encodedResult.isFailure) {
                _analysisState.value = AnalysisUiState.Error(
                    AiProviderError(
                        provider = null,
                        kind = AiProviderError.Kind.IMAGE_PROCESSING_FAILED,
                        detail = encodedResult.exceptionOrNull()?.localizedMessage.orEmpty()
                    )
                )
                return@launch
            }
            runAiAnalysis(
                imageBase64 = encodedResult.getOrNull(),
                description = null,
                clarificationNote = clarificationNote,
                sourceType = FoodSourceType.AI_PHOTO,
                defaultCategory = defaultCategory
            )
        }
    }

    fun analyzeFoodText(
        description: String,
        defaultCategory: MealCategory
    ) {
        if (description.isBlank()) return
        _analysisState.value = AnalysisUiState.Loading
        viewModelScope.launch {
            runAiAnalysis(
                imageBase64 = null,
                description = description.trim(),
                clarificationNote = null,
                sourceType = FoodSourceType.AI_TEXT,
                defaultCategory = defaultCategory
            )
        }
    }

    private suspend fun runAiAnalysis(
        imageBase64: String?,
        description: String?,
        clarificationNote: String?,
        sourceType: FoodSourceType,
        defaultCategory: MealCategory
    ) {
        val currentAi = aiSettings.value
        val langLabel = when (uiSettings.value.language) {
            AppLanguage.ENGLISH -> "English"
            AppLanguage.FRENCH -> "French"
            AppLanguage.ARABIC -> "Arabic"
        }
        when (
            val outcome = ai.analyzeFood(
                settings = currentAi,
                imageBase64Jpeg = imageBase64,
                description = description,
                clarificationNote = clarificationNote,
                languageLabel = langLabel
            )
        ) {
            is AiCallOutcome.Success -> {
                val res = outcome.result
                if (res.needsClarification) {
                    _analysisState.value = AnalysisUiState.NeedsClarification(
                        question = res.clarificationQuestion.orEmpty(),
                        partialTitle = res.mealTitle,
                        partialItems = res.items,
                        providerUsed = res.providerUsed,
                        modelUsed = res.modelUsed,
                        usedFallback = res.usedFallback
                    )
                } else {
                    _analysisState.value = AnalysisUiState.Idle
                    val providerLabel = "${res.providerUsed.name} (${res.modelUsed})"
                    _mealDraft.value = MealDraft(
                        title = res.mealTitle,
                        category = defaultCategory,
                        timestampEpochMs = defaultDraftTimestamp(),
                        sourceType = sourceType,
                        providerUsed = providerLabel,
                        usedFallback = res.usedFallback,
                        analysisNotes = res.analysisNotes,
                        items = res.items
                    )
                }
            }
            is AiCallOutcome.Failure -> {
                _analysisState.value = AnalysisUiState.Error(outcome.error)
            }
        }
    }

    fun resetAnalysisState() {
        _analysisState.value = AnalysisUiState.Idle
    }

    fun lookupBarcode(barcode: String, defaultCategory: MealCategory) {
        val parsed = BarcodePayloadParser.parse(barcode)
        if (parsed.rawPayload.isEmpty()) return
        if (_barcodeState.value is BarcodeScanUiState.LookingUp) return

        val extracted = parsed.extractedBarcode
        if (extracted == null) {
            _barcodeState.value = BarcodeScanUiState.QrContentDetected(parsed.rawPayload)
            return
        }

        _barcodeState.value = BarcodeScanUiState.LookingUp(extracted)
        viewModelScope.launch {
            when (val outcome = openFoodFacts.lookupBarcode(extracted, uiSettings.value.language)) {
                is BarcodeLookupOutcome.Found -> {
                    _barcodeState.value = BarcodeScanUiState.Idle
                    _mealDraft.value = MealDraft(
                        title = outcome.productName,
                        category = defaultCategory,
                        timestampEpochMs = defaultDraftTimestamp(),
                        sourceType = FoodSourceType.BARCODE_VERIFIED,
                        providerUsed = "Open Food Facts",
                        analysisNotes = if (outcome.servingLabel.isNotBlank()) {
                            localizedAppString(R.string.barcode_serving_prefix, outcome.servingLabel)
                        } else "",
                        items = listOf(outcome.item)
                    )
                }
                else -> {
                    _barcodeState.value = BarcodeScanUiState.Error(
                        outcome = outcome,
                        rawQrPayload = parsed.rawPayload.takeIf { parsed.isQrOrNonNumeric }
                    )
                }
            }
        }
    }

    fun resetBarcodeState() {
        _barcodeState.value = BarcodeScanUiState.Idle
    }

    fun startEmptyMealDraft(category: MealCategory) {
        _mealDraft.value = MealDraft(
            title = "",
            category = category,
            timestampEpochMs = defaultDraftTimestamp(),
            sourceType = FoodSourceType.MANUAL,
            items = listOf(
                FoodItemModel(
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
        )
    }

    fun editExistingMeal(meal: MealWithItems) {
        _mealDraft.value = MealDraft(
            editingMealId = meal.id,
            title = meal.title,
            category = meal.category,
            timestampEpochMs = meal.timestampEpochMs,
            notes = meal.notes,
            isFavorite = meal.isFavorite,
            sourceType = meal.sourceType,
            providerUsed = meal.providerUsed,
            items = meal.items
        )
    }

    fun openFavoriteInDraft(meal: MealWithItems) {
        _mealDraft.value = MealDraft(
            editingMealId = 0L,
            title = meal.title,
            category = meal.category,
            timestampEpochMs = defaultDraftTimestamp(),
            notes = meal.notes,
            isFavorite = true,
            sourceType = meal.sourceType,
            providerUsed = meal.providerUsed,
            items = meal.items.map { it.copy(id = 0L, mealId = 0L) }
        )
    }

    fun openSavedFoodInDraft(savedFood: SavedFoodModel, category: MealCategory) {
        _mealDraft.value = MealDraft(
            editingMealId = 0L,
            title = savedFood.name,
            category = category,
            timestampEpochMs = defaultDraftTimestamp(),
            sourceType = if (savedFood.isVerifiedNutrition || !savedFood.barcode.isNullOrBlank()) {
                FoodSourceType.BARCODE_VERIFIED
            } else {
                FoodSourceType.MANUAL
            },
            items = listOf(savedFood.toFoodItemModel())
        )
    }

    fun deleteSavedFood(id: Long) {
        viewModelScope.launch { repo.deleteSavedFood(id) }
    }

    fun updateMealDraft(transform: (MealDraft) -> MealDraft) {
        _mealDraft.update { current -> current?.let(transform) }
    }

    fun discardMealDraft() {
        _mealDraft.value = null
    }

    fun confirmSaveMealDraft() {
        val draft = _mealDraft.value ?: return
        val validItems = draft.items.filter { it.name.isNotBlank() }
        if (validItems.isEmpty()) return
        viewModelScope.launch {
            repo.saveMeal(
                MealWithItems(
                    id = draft.editingMealId,
                    category = draft.category,
                    title = draft.title.ifBlank {
                        validItems.firstOrNull()?.name ?: localizedAppString(R.string.default_meal_title)
                    },
                    timestampEpochMs = draft.timestampEpochMs,
                    notes = draft.notes,
                    isFavorite = draft.isFavorite,
                    sourceType = draft.sourceType,
                    providerUsed = draft.providerUsed,
                    items = validItems
                )
            )
            _mealDraft.value = null
            val savedEpochDay = NutritionCalculator.epochDayOf(draft.timestampEpochMs)
            lastKnownTodayEpochDay = NutritionCalculator.epochDayOf(System.currentTimeMillis())
            _selectedDashboardEpochDay.value = savedEpochDay
        }
    }

    fun toggleFavorite(meal: MealWithItems) {
        viewModelScope.launch {
            repo.toggleFavorite(meal.id, !meal.isFavorite)
        }
    }

    fun deleteMeal(mealId: Long) {
        viewModelScope.launch { repo.deleteMeal(mealId) }
    }

    fun logWeight(weightKg: Double, note: String = "") {
        if (weightKg <= 20.0 || weightKg > 400.0) return
        viewModelScope.launch { repo.logWeight(weightKg, System.currentTimeMillis(), note) }
    }

    fun deleteWeightEntry(id: Long) {
        viewModelScope.launch { repo.deleteWeight(id) }
    }

    suspend fun buildExportJson(): String = repo.exportNutritionJson()

    suspend fun buildExportCsv(): String = repo.exportMealsCsv()

    fun deleteAllData() {
        viewModelScope.launch {
            repo.clearAllUserData()
            prefs.clearAllPreferencesAndKeys()
            _mealDraft.value = null
            _analysisState.value = AnalysisUiState.Idle
            _barcodeState.value = BarcodeScanUiState.Idle
        }
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    return AppViewModel(application) as T
                }
            }
    }
}
