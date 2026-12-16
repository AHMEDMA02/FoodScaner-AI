package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AiProviderConfig
import com.example.data.model.AiProviderSettings
import com.example.data.model.AiProviderType
import com.example.data.remote.AiConnectionTestResult
import com.example.ui.ProviderTestState
import com.example.ui.components.aiErrorMessage
import com.example.ui.components.appString

@Composable
fun AiProviderManagementSection(
    aiSettings: AiProviderSettings,
    geminiTestState: ProviderTestState,
    nvidiaTestState: ProviderTestState,
    onPreferredProviderChange: (AiProviderType) -> Unit,
    onAutoFallbackChange: (Boolean) -> Unit,
    onTestAndSave: (AiProviderType, Boolean, String, String) -> Unit,
    onSetEnabled: (AiProviderType, Boolean) -> Unit,
    onRemoveCredentials: (AiProviderType) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Privacy & Billing Disclosure
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = appString(R.string.ai_byok_privacy_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        // Active Provider & Fallback Selection
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = appString(R.string.ai_preferred_provider),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = aiSettings.preferredProvider == AiProviderType.NVIDIA,
                        onClick = { onPreferredProviderChange(AiProviderType.NVIDIA) },
                        label = {
                            Text("${appString(R.string.provider_nvidia)} (${appString(R.string.provider_recommended_badge)})")
                        },
                        modifier = Modifier.testTag("select_preferred_nvidia")
                    )
                    FilterChip(
                        selected = aiSettings.preferredProvider == AiProviderType.GEMINI,
                        onClick = { onPreferredProviderChange(AiProviderType.GEMINI) },
                        label = { Text(appString(R.string.provider_gemini)) },
                        modifier = Modifier.testTag("select_preferred_gemini")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = appString(R.string.ai_auto_fallback),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = appString(R.string.ai_auto_fallback_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = aiSettings.autoFallbackEnabled,
                        onCheckedChange = onAutoFallbackChange,
                        modifier = Modifier.testTag("auto_fallback_switch")
                    )
                }
            }
        }

        // Provider A (Recommended): NVIDIA Nemotron
        ProviderConfigCard(
            title = appString(R.string.provider_nvidia_full),
            subtitle = appString(R.string.provider_nvidia_desc),
            portalUrl = AiProviderSettings.NVIDIA_PORTAL_URL,
            endpointInfo = AiProviderSettings.NVIDIA_ENDPOINT_URL,
            defaultModel = AiProviderSettings.DEFAULT_NVIDIA_MODEL,
            isRecommended = true,
            config = aiSettings.nvidia,
            testState = nvidiaTestState,
            testTagPrefix = "nvidia",
            onEnabledToggle = { onSetEnabled(AiProviderType.NVIDIA, it) },
            onTestAndSave = { enabled, key, model ->
                onTestAndSave(AiProviderType.NVIDIA, enabled, key, model)
            },
            onRemoveKey = { onRemoveCredentials(AiProviderType.NVIDIA) }
        )

        // Provider B: Google Gemini
        ProviderConfigCard(
            title = appString(R.string.provider_gemini_full),
            subtitle = appString(R.string.provider_gemini_desc),
            portalUrl = AiProviderSettings.GEMINI_PORTAL_URL,
            endpointInfo = null,
            defaultModel = AiProviderSettings.DEFAULT_GEMINI_MODEL,
            isRecommended = false,
            config = aiSettings.gemini,
            testState = geminiTestState,
            testTagPrefix = "gemini",
            onEnabledToggle = { onSetEnabled(AiProviderType.GEMINI, it) },
            onTestAndSave = { enabled, key, model ->
                onTestAndSave(AiProviderType.GEMINI, enabled, key, model)
            },
            onRemoveKey = { onRemoveCredentials(AiProviderType.GEMINI) }
        )
    }
}

@Composable
private fun ProviderConfigCard(
    title: String,
    subtitle: String,
    portalUrl: String,
    endpointInfo: String?,
    defaultModel: String,
    isRecommended: Boolean,
    config: AiProviderConfig,
    testState: ProviderTestState,
    testTagPrefix: String,
    onEnabledToggle: (Boolean) -> Unit,
    onTestAndSave: (Boolean, String, String) -> Unit,
    onRemoveKey: () -> Unit
) {
    val context = LocalContext.current
    var enabled by remember(config.enabled) { mutableStateOf(config.enabled) }
    var apiKey by remember(config.apiKey) { mutableStateOf(config.apiKey) }
    var modelName by remember(config.modelName) { mutableStateOf(config.modelName) }
    var showKey by remember { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = title, style = MaterialTheme.typography.titleMedium)
                        if (isRecommended) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = appString(R.string.provider_recommended_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        onEnabledToggle(it)
                    },
                    modifier = Modifier.testTag("${testTagPrefix}_enabled_switch")
                )
            }

            if (endpointInfo != null) {
                Text(
                    text = "${appString(R.string.ai_endpoint_label)}: $endpointInfo",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text(appString(R.string.ai_api_key_label)) },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            imageVector = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = appString(R.string.ai_toggle_key_visibility)
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_api_key_input")
            )

            OutlinedTextField(
                value = modelName,
                onValueChange = { modelName = it },
                label = { Text(appString(R.string.ai_model_name_label)) },
                placeholder = { Text(defaultModel) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_model_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(portalUrl)))
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(appString(R.string.ai_get_api_key))
                }

                if (config.apiKey.isNotBlank()) {
                    TextButton(onClick = {
                        apiKey = ""
                        onRemoveKey()
                    }) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = appString(R.string.ai_remove_key),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Verification feedback
            when (val res = testState.result) {
                is AiConnectionTestResult.Verified -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = appString(R.string.ai_verified_msg, res.modelName),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
                is AiConnectionTestResult.Failed -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = aiErrorMessage(res.error),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = {
                                    onTestAndSave(true, apiKey, modelName.ifBlank { defaultModel })
                                }
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(appString(R.string.action_retry))
                            }
                        }
                    }
                }
                null -> {
                    if (config.isConfigured && config.lastVerifiedEpochMs != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = appString(R.string.ai_saved_verified_ready),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    enabled = true
                    onTestAndSave(true, apiKey, modelName.ifBlank { defaultModel })
                },
                enabled = !testState.testing && apiKey.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_test_save_button")
            ) {
                if (testState.testing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(appString(R.string.ai_testing_connection))
                } else {
                    Text(appString(R.string.ai_test_and_save))
                }
            }
        }
    }
}
