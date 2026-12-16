package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AiProviderConfig
import com.example.data.model.AiProviderSettings
import com.example.data.model.AiProviderType
import com.example.data.model.AppLanguage
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "foodscaner_prefs")

data class AppUiSettings(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val aiWizardCompleted: Boolean = false
)

class AppPreferencesStore(
    context: Context,
    private val credentialStore: SecureCredentialStore
) {
    private val dataStore = context.dataStore
    private val credentialVersion = MutableStateFlow(0)

    val uiSettingsFlow: Flow<AppUiSettings> = dataStore.data.map { prefs ->
        AppUiSettings(
            language = AppLanguage.fromCode(prefs[KEY_LANGUAGE] ?: AppLanguage.ENGLISH.code),
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[KEY_THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            aiWizardCompleted = prefs[KEY_AI_WIZARD_COMPLETED] ?: false
        )
    }

    val aiSettingsFlow: Flow<AiProviderSettings> = combine(
        dataStore.data,
        credentialVersion
    ) { prefs, _ ->
        val preferred = runCatching {
            AiProviderType.valueOf(prefs[KEY_PREFERRED_PROVIDER] ?: AiProviderType.NVIDIA.name)
        }.getOrDefault(AiProviderType.NVIDIA)

        AiProviderSettings(
            preferredProvider = preferred,
            autoFallbackEnabled = prefs[KEY_AUTO_FALLBACK] ?: true,
            gemini = AiProviderConfig(
                type = AiProviderType.GEMINI,
                enabled = prefs[KEY_GEMINI_ENABLED] ?: true,
                apiKey = credentialStore.getApiKey(AiProviderType.GEMINI),
                modelName = prefs[KEY_GEMINI_MODEL]?.ifBlank { AiProviderSettings.DEFAULT_GEMINI_MODEL }
                    ?: AiProviderSettings.DEFAULT_GEMINI_MODEL,
                lastVerifiedEpochMs = prefs[KEY_GEMINI_VERIFIED_AT]
            ),
            nvidia = AiProviderConfig(
                type = AiProviderType.NVIDIA,
                enabled = prefs[KEY_NVIDIA_ENABLED] ?: false,
                apiKey = credentialStore.getApiKey(AiProviderType.NVIDIA),
                modelName = prefs[KEY_NVIDIA_MODEL]?.ifBlank { AiProviderSettings.DEFAULT_NVIDIA_MODEL }
                    ?: AiProviderSettings.DEFAULT_NVIDIA_MODEL,
                lastVerifiedEpochMs = prefs[KEY_NVIDIA_VERIFIED_AT]
            )
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[KEY_LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = themeMode.name }
    }

    suspend fun setAiWizardCompleted(completed: Boolean) {
        dataStore.edit { it[KEY_AI_WIZARD_COMPLETED] = completed }
    }

    suspend fun setPreferredProvider(provider: AiProviderType) {
        dataStore.edit { it[KEY_PREFERRED_PROVIDER] = provider.name }
    }

    suspend fun setAutoFallbackEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_FALLBACK] = enabled }
    }

    suspend fun saveProviderConfig(
        provider: AiProviderType,
        enabled: Boolean,
        apiKey: String,
        modelName: String,
        verifiedAtEpochMs: Long?
    ) {
        credentialStore.saveApiKey(provider, apiKey)
        dataStore.edit { prefs ->
            when (provider) {
                AiProviderType.GEMINI -> {
                    prefs[KEY_GEMINI_ENABLED] = enabled
                    prefs[KEY_GEMINI_MODEL] = modelName.trim().ifBlank {
                        AiProviderSettings.DEFAULT_GEMINI_MODEL
                    }
                    if (verifiedAtEpochMs != null) {
                        prefs[KEY_GEMINI_VERIFIED_AT] = verifiedAtEpochMs
                    } else {
                        prefs.remove(KEY_GEMINI_VERIFIED_AT)
                    }
                }
                AiProviderType.NVIDIA -> {
                    prefs[KEY_NVIDIA_ENABLED] = enabled
                    prefs[KEY_NVIDIA_MODEL] = modelName.trim().ifBlank {
                        AiProviderSettings.DEFAULT_NVIDIA_MODEL
                    }
                    if (verifiedAtEpochMs != null) {
                        prefs[KEY_NVIDIA_VERIFIED_AT] = verifiedAtEpochMs
                    } else {
                        prefs.remove(KEY_NVIDIA_VERIFIED_AT)
                    }
                }
            }
        }
        credentialVersion.value += 1
    }

    suspend fun setProviderEnabled(provider: AiProviderType, enabled: Boolean) {
        dataStore.edit { prefs ->
            when (provider) {
                AiProviderType.GEMINI -> prefs[KEY_GEMINI_ENABLED] = enabled
                AiProviderType.NVIDIA -> prefs[KEY_NVIDIA_ENABLED] = enabled
            }
        }
        credentialVersion.value += 1
    }

    suspend fun removeProviderCredentials(provider: AiProviderType) {
        credentialStore.clearApiKey(provider)
        dataStore.edit { prefs ->
            when (provider) {
                AiProviderType.GEMINI -> {
                    prefs[KEY_GEMINI_ENABLED] = false
                    prefs.remove(KEY_GEMINI_VERIFIED_AT)
                }
                AiProviderType.NVIDIA -> {
                    prefs[KEY_NVIDIA_ENABLED] = false
                    prefs.remove(KEY_NVIDIA_VERIFIED_AT)
                }
            }
        }
        credentialVersion.value += 1
    }

    suspend fun clearAllPreferencesAndKeys() {
        credentialStore.clearAllKeys()
        dataStore.edit { it.clear() }
        credentialVersion.value += 1
    }

    companion object {
        private val KEY_LANGUAGE = stringPreferencesKey("language_code")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_AI_WIZARD_COMPLETED = booleanPreferencesKey("ai_wizard_completed")
        private val KEY_PREFERRED_PROVIDER = stringPreferencesKey("preferred_provider")
        private val KEY_AUTO_FALLBACK = booleanPreferencesKey("auto_fallback")
        private val KEY_GEMINI_ENABLED = booleanPreferencesKey("gemini_enabled")
        private val KEY_GEMINI_MODEL = stringPreferencesKey("gemini_model")
        private val KEY_GEMINI_VERIFIED_AT = longPreferencesKey("gemini_verified_at")
        private val KEY_NVIDIA_ENABLED = booleanPreferencesKey("nvidia_enabled")
        private val KEY_NVIDIA_MODEL = stringPreferencesKey("nvidia_model")
        private val KEY_NVIDIA_VERIFIED_AT = longPreferencesKey("nvidia_verified_at")
    }
}
