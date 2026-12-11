package com.example

import android.app.Application
import com.example.data.local.AppPreferencesStore
import com.example.data.local.FoodScanerDatabase
import com.example.data.local.NutritionRepository
import com.example.data.local.SecureCredentialStore
import com.example.data.remote.AiOrchestrator
import com.example.data.remote.OpenFoodFactsClient

class AppContainer(application: Application) {
    val credentialStore = SecureCredentialStore(application)
    val preferencesStore = AppPreferencesStore(application, credentialStore)
    val database = FoodScanerDatabase.getInstance(application)
    val nutritionRepository = NutritionRepository(database)
    val aiOrchestrator = AiOrchestrator()
    val openFoodFactsClient = OpenFoodFactsClient()
}

class FoodScanerApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
