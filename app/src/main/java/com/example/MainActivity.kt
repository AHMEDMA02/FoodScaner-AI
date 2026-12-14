package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.AppViewModel
import com.example.ui.FoodScanerApp
import com.example.ui.components.ProvideAppLocalization
import com.example.ui.theme.FoodScanerTheme

class MainActivity : ComponentActivity() {
    private lateinit var vm: AppViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        vm = ViewModelProvider(this, AppViewModel.factory(application))[AppViewModel::class.java]
        setContent {
            val uiSettings by vm.uiSettings.collectAsStateWithLifecycle()

            ProvideAppLocalization(language = uiSettings.language) {
                FoodScanerTheme(themeMode = uiSettings.themeMode) {
                    FoodScanerApp(viewModel = vm)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::vm.isInitialized) {
            vm.syncTodayIfDayChanged()
        }
    }
}
