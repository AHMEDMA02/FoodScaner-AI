package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.model.MealCategory
import com.example.ui.components.MealReviewSheet
import com.example.ui.components.appString
import com.example.ui.screens.AiSettingsScreen
import com.example.ui.screens.HistoryAnalyticsScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.OnboardingWizardScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.screens.QuickScanTarget
import com.example.ui.screens.ScanFoodScreen
import com.example.ui.screens.ScanTab

object FoodScanerRoutes {
    const val HOME = "home"
    const val SCAN = "scan"
    const val HISTORY = "history"
    const val PROFILE = "profile"
    const val AI_SETTINGS = "ai_settings"
}

@Composable
fun FoodScanerApp(viewModel: AppViewModel) {
    val uiSettings by viewModel.uiSettings.collectAsStateWithLifecycle()
    val aiSettings by viewModel.aiSettings.collectAsStateWithLifecycle()
    val profileLoadState by viewModel.profileLoadState.collectAsStateWithLifecycle()
    val dashboardMeals by viewModel.dashboardMeals.collectAsStateWithLifecycle()
    val dashboardSummary by viewModel.dashboardSummary.collectAsStateWithLifecycle()
    val selectedEpochDay by viewModel.selectedDashboardEpochDay.collectAsStateWithLifecycle()
    val allMeals by viewModel.allMeals.collectAsStateWithLifecycle()
    val favoriteMeals by viewModel.favoriteMeals.collectAsStateWithLifecycle()
    val savedFoods by viewModel.savedFoods.collectAsStateWithLifecycle()
    val historyRange by viewModel.historyRange.collectAsStateWithLifecycle()
    val historySeries by viewModel.historySeries.collectAsStateWithLifecycle()
    val weightEntries by viewModel.weightEntries.collectAsStateWithLifecycle()
    val weightProgress by viewModel.weightProgress.collectAsStateWithLifecycle()
    val geminiTestState by viewModel.geminiTestState.collectAsStateWithLifecycle()
    val nvidiaTestState by viewModel.nvidiaTestState.collectAsStateWithLifecycle()
    val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
    val barcodeState by viewModel.barcodeState.collectAsStateWithLifecycle()
    val mealDraft by viewModel.mealDraft.collectAsStateWithLifecycle()

    val loadedProfile = when (val load = profileLoadState) {
        ProfileLoadState.Loading -> {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = appString(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = appString(R.string.loading_workspace),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            return
        }
        is ProfileLoadState.Ready -> load.profile
    }

    val showOnboarding = loadedProfile == null || !loadedProfile.onboardingCompleted
    if (showOnboarding) {
        OnboardingWizardScreen(
            currentLanguage = uiSettings.language,
            aiSettings = aiSettings,
            aiWizardCompleted = uiSettings.aiWizardCompleted,
            geminiTestState = geminiTestState,
            nvidiaTestState = nvidiaTestState,
            onLanguageSelected = viewModel::setLanguage,
            onPreferredProviderChange = viewModel::setPreferredProvider,
            onAutoFallbackChange = viewModel::setAutoFallbackEnabled,
            onTestAndSaveProvider = viewModel::testAndSaveProvider,
            onSetProviderEnabled = viewModel::setProviderEnabled,
            onRemoveProviderCredentials = viewModel::removeProviderCredentials,
            onAiWizardDone = { viewModel.setAiWizardCompleted(true) },
            onProfileCompleted = { newProfile ->
                viewModel.saveUserProfile(newProfile, logInitialWeight = true)
            }
        )
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: FoodScanerRoutes.HOME
    var scanTab by remember { mutableStateOf(ScanTab.PHOTO) }
    var scanTabRequestId by remember { mutableIntStateOf(0) }

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp
        val showBottomOrRailNav = currentRoute != FoodScanerRoutes.AI_SETTINGS

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavRail && showBottomOrRailNav) {
                    NavigationBar {
                        BottomNavItems(
                            currentRoute = currentRoute,
                            onSelectRoute = navigateTab
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && showBottomOrRailNav) {
                    NavigationRail {
                        RailNavItems(
                            currentRoute = currentRoute,
                            onSelectRoute = navigateTab
                        )
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = FoodScanerRoutes.HOME,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                ) {
                    composable(FoodScanerRoutes.HOME) {
                        AdaptiveContentFrame {
                            HomeDashboardScreen(
                                profile = loadedProfile,
                                aiSettings = aiSettings,
                                selectedEpochDay = selectedEpochDay,
                                summary = dashboardSummary,
                                meals = dashboardMeals,
                                onSelectDay = viewModel::selectDashboardDay,
                                onQuickScan = { target ->
                                    scanTab = when (target) {
                                        QuickScanTarget.PHOTO -> ScanTab.PHOTO
                                        QuickScanTarget.BARCODE -> ScanTab.BARCODE
                                        QuickScanTarget.TEXT -> ScanTab.TEXT
                                        QuickScanTarget.SAVED_FOODS -> ScanTab.SAVED_FOODS
                                    }
                                    scanTabRequestId += 1
                                    navigateTab(FoodScanerRoutes.SCAN)
                                },
                                onManualMeal = {
                                    viewModel.startEmptyMealDraft(MealCategory.LUNCH)
                                },
                                onOpenAiSettings = {
                                    navController.navigate(FoodScanerRoutes.AI_SETTINGS)
                                },
                                onEditMeal = viewModel::editExistingMeal,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onDeleteMeal = viewModel::deleteMeal
                            )
                        }
                    }

                    composable(FoodScanerRoutes.SCAN) {
                        AdaptiveContentFrame {
                            ScanFoodScreen(
                                initialTab = scanTab,
                                tabRequestKey = scanTabRequestId,
                                aiSettings = aiSettings,
                                analysisState = analysisState,
                                barcodeState = barcodeState,
                                favoriteMeals = favoriteMeals,
                                savedFoods = savedFoods,
                                onAnalyzeImage = viewModel::analyzeFoodImage,
                                onAnalyzeText = viewModel::analyzeFoodText,
                                onLookupBarcode = viewModel::lookupBarcode,
                                onResetAnalysis = viewModel::resetAnalysisState,
                                onResetBarcode = viewModel::resetBarcodeState,
                                onOpenAiSettings = {
                                    navController.navigate(FoodScanerRoutes.AI_SETTINGS)
                                },
                                onOpenManualMeal = viewModel::startEmptyMealDraft,
                                onSelectFavorite = viewModel::openFavoriteInDraft,
                                onSelectSavedFood = viewModel::openSavedFoodInDraft,
                                onDeleteSavedFood = viewModel::deleteSavedFood
                            )
                        }
                    }

                    composable(FoodScanerRoutes.HISTORY) {
                        AdaptiveContentFrame {
                            HistoryAnalyticsScreen(
                                profile = loadedProfile,
                                historyRange = historyRange,
                                historySeries = historySeries,
                                allMeals = allMeals,
                                selectedEpochDay = selectedEpochDay,
                                weightEntries = weightEntries,
                                weightProgress = weightProgress,
                                onSelectRange = viewModel::setHistoryRange,
                                onSelectEpochDay = viewModel::selectDashboardDay,
                                onLogWeight = viewModel::logWeight,
                                onDeleteWeight = viewModel::deleteWeightEntry,
                                onEditMeal = viewModel::editExistingMeal,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onDeleteMeal = viewModel::deleteMeal
                            )
                        }
                    }

                    composable(FoodScanerRoutes.PROFILE) {
                        AdaptiveContentFrame {
                            ProfileSettingsScreen(
                                profile = loadedProfile,
                                uiSettings = uiSettings,
                                aiSettings = aiSettings,
                                onOpenAiSettings = {
                                    navController.navigate(FoodScanerRoutes.AI_SETTINGS)
                                },
                                onSaveProfile = { updated -> viewModel.saveUserProfile(updated) },
                                onLanguageSelected = viewModel::setLanguage,
                                onThemeSelected = viewModel::setThemeMode,
                                onExportJson = viewModel::buildExportJson,
                                onExportCsv = viewModel::buildExportCsv,
                                onDeleteAllData = viewModel::deleteAllData
                            )
                        }
                    }

                    composable(FoodScanerRoutes.AI_SETTINGS) {
                        AdaptiveContentFrame {
                            AiSettingsScreen(
                                aiSettings = aiSettings,
                                geminiTestState = geminiTestState,
                                nvidiaTestState = nvidiaTestState,
                                onPreferredProviderChange = viewModel::setPreferredProvider,
                                onAutoFallbackChange = viewModel::setAutoFallbackEnabled,
                                onTestAndSave = viewModel::testAndSaveProvider,
                                onSetEnabled = viewModel::setProviderEnabled,
                                onRemoveCredentials = viewModel::removeProviderCredentials,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }

    val activeDraft = mealDraft
    if (activeDraft != null) {
        MealReviewSheet(
            draft = activeDraft,
            savedFoods = savedFoods,
            onUpdateDraft = viewModel::updateMealDraft,
            onConfirmSave = viewModel::confirmSaveMealDraft,
            onDismiss = viewModel::discardMealDraft
        )
    }
}

@Composable
private fun AdaptiveContentFrame(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
        ) {
            content()
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.BottomNavItems(
    currentRoute: String,
    onSelectRoute: (String) -> Unit
) {
    val destinations = listOf(
        Triple(FoodScanerRoutes.HOME, appString(R.string.nav_home), Pair(Icons.Filled.Home, Icons.Outlined.Home)),
        Triple(FoodScanerRoutes.SCAN, appString(R.string.nav_scan), Pair(Icons.Filled.CameraAlt, Icons.Outlined.CameraAlt)),
        Triple(FoodScanerRoutes.HISTORY, appString(R.string.nav_history), Pair(Icons.Filled.History, Icons.Outlined.History)),
        Triple(FoodScanerRoutes.PROFILE, appString(R.string.nav_profile), Pair(Icons.Filled.Person, Icons.Outlined.Person))
    )

    destinations.forEach { (route, label, icons) ->
        val selected = currentRoute == route ||
            (route == FoodScanerRoutes.PROFILE && currentRoute == FoodScanerRoutes.AI_SETTINGS)
        val icon = if (selected) icons.first else icons.second
        NavigationBarItem(
            selected = selected,
            onClick = { onSelectRoute(route) },
            icon = { Icon(icon, contentDescription = label) },
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.testTag("nav_$route")
        )
    }
}

@Composable
private fun RailNavItems(
    currentRoute: String,
    onSelectRoute: (String) -> Unit
) {
    val destinations = listOf(
        Triple(FoodScanerRoutes.HOME, appString(R.string.nav_home), Pair(Icons.Filled.Home, Icons.Outlined.Home)),
        Triple(FoodScanerRoutes.SCAN, appString(R.string.nav_scan), Pair(Icons.Filled.CameraAlt, Icons.Outlined.CameraAlt)),
        Triple(FoodScanerRoutes.HISTORY, appString(R.string.nav_history), Pair(Icons.Filled.History, Icons.Outlined.History)),
        Triple(FoodScanerRoutes.PROFILE, appString(R.string.nav_profile), Pair(Icons.Filled.Person, Icons.Outlined.Person))
    )

    destinations.forEach { (route, label, icons) ->
        val selected = currentRoute == route ||
            (route == FoodScanerRoutes.PROFILE && currentRoute == FoodScanerRoutes.AI_SETTINGS)
        val icon = if (selected) icons.first else icons.second
        NavigationRailItem(
            selected = selected,
            onClick = { onSelectRoute(route) },
            icon = { Icon(icon, contentDescription = label) },
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.testTag("nav_$route")
        )
    }
}
