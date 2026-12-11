package com.example.data.remote

import com.example.data.model.AiProviderConfig
import com.example.data.model.AiProviderSettings
import com.example.data.model.AiProviderType

class AiOrchestrator(
    private val geminiClient: GeminiProviderClient = GeminiProviderClient(),
    private val nvidiaClient: NvidiaProviderClient = NvidiaProviderClient()
) {
    suspend fun testConnection(
        provider: AiProviderType,
        apiKey: String,
        modelName: String
    ): AiConnectionTestResult {
        return when (provider) {
            AiProviderType.GEMINI -> geminiClient.testConnection(apiKey, modelName)
            AiProviderType.NVIDIA -> nvidiaClient.testConnection(apiKey, modelName)
        }
    }

    suspend fun analyzeFood(
        settings: AiProviderSettings,
        imageBase64Jpeg: String?,
        description: String?,
        clarificationNote: String?,
        languageLabel: String
    ): AiCallOutcome {
        val primaryConfig = when (settings.preferredProvider) {
            AiProviderType.GEMINI -> settings.gemini
            AiProviderType.NVIDIA -> settings.nvidia
        }
        val secondaryConfig = when (settings.preferredProvider) {
            AiProviderType.GEMINI -> settings.nvidia
            AiProviderType.NVIDIA -> settings.gemini
        }

        val firstToTry = when {
            primaryConfig.isConfigured -> primaryConfig
            secondaryConfig.isConfigured -> secondaryConfig
            else -> {
                return AiCallOutcome.Failure(
                    AiProviderError(
                        provider = null,
                        kind = AiProviderError.Kind.NO_PROVIDER_CONFIGURED
                    )
                )
            }
        }

        val firstOutcome = invokeProvider(
            config = firstToTry,
            imageBase64Jpeg = imageBase64Jpeg,
            description = description,
            clarificationNote = clarificationNote,
            languageLabel = languageLabel
        )

        if (firstOutcome is AiCallOutcome.Success) {
            return firstOutcome
        }

        val failure = (firstOutcome as AiCallOutcome.Failure).error
        val fallbackConfig = if (firstToTry.type == primaryConfig.type) secondaryConfig else null

        if (
            settings.autoFallbackEnabled &&
            fallbackConfig != null &&
            fallbackConfig.isConfigured &&
            failure.isFallbackEligible
        ) {
            val fallbackOutcome = invokeProvider(
                config = fallbackConfig,
                imageBase64Jpeg = imageBase64Jpeg,
                description = description,
                clarificationNote = clarificationNote,
                languageLabel = languageLabel
            )
            if (fallbackOutcome is AiCallOutcome.Success) {
                return AiCallOutcome.Success(
                    fallbackOutcome.result.copy(usedFallback = true)
                )
            }
            return fallbackOutcome
        }

        return firstOutcome
    }

    private suspend fun invokeProvider(
        config: AiProviderConfig,
        imageBase64Jpeg: String?,
        description: String?,
        clarificationNote: String?,
        languageLabel: String
    ): AiCallOutcome {
        return when (config.type) {
            AiProviderType.GEMINI -> geminiClient.analyzeFood(
                apiKey = config.apiKey,
                modelName = config.modelName,
                imageBase64Jpeg = imageBase64Jpeg,
                description = description,
                clarificationNote = clarificationNote,
                languageLabel = languageLabel
            )
            AiProviderType.NVIDIA -> nvidiaClient.analyzeFood(
                apiKey = config.apiKey,
                modelName = config.modelName,
                imageBase64Jpeg = imageBase64Jpeg,
                description = description,
                clarificationNote = clarificationNote,
                languageLabel = languageLabel
            )
        }
    }
}
