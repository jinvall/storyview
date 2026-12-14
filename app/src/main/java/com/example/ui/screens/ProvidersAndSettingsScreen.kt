package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.ProviderCategory
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.VisualStyle
import com.example.ui.HomeViewModel
import com.example.ui.auth.signOut
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProvidersAndSettingsScreen(
    homeViewModel: HomeViewModel,
    onSignedOut: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val settings by homeViewModel.settings.collectAsStateWithLifecycle()
    val capabilities by homeViewModel.capabilities.collectAsStateWithLifecycle()
    val customImgEndpointSaved by homeViewModel.customImageEndpoint.collectAsStateWithLifecycle()
    val externalVideoEndpointSaved by homeViewModel.externalVideoEndpoint.collectAsStateWithLifecycle()
    val statusMessage by homeViewModel.statusMessage.collectAsStateWithLifecycle()

    var customImgUrl by remember(customImgEndpointSaved) { mutableStateOf(customImgEndpointSaved) }
    var customImgKey by remember { mutableStateOf("") }
    var extVidUrl by remember(externalVideoEndpointSaved) { mutableStateOf(externalVideoEndpointSaved) }
    var extVidKey by remember { mutableStateOf("") }

    val user = Firebase.auth.currentUser

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (statusMessage != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = homeViewModel::clearStatus) { Text("OK") }
                    }
                }
            }
        }

        // Account Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Studio Account & Sync", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = user?.email ?: user?.displayName ?: "Signed in with Google",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { homeViewModel.pullCloudProjectsToLocal() },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Projects")
                        }
                        OutlinedButton(
                            onClick = {
                                signOut(credentialManager, scope, onSignOutComplete = onSignedOut)
                            },
                            modifier = Modifier.height(48.dp).testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }

        // Studio Preferences
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Workspace & Safety Preferences", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    SettingSwitch("Dark Obsidian Studio Theme", settings.darkTheme, homeViewModel::setDarkTheme)
                    SettingSwitch("Auto-Save Edits & Storyboards", settings.autoSaveEnabled, homeViewModel::setAutoSave)
                    SettingSwitch("Sync Projects to Firestore Cloud", settings.cloudSyncEnabled, homeViewModel::setCloudSync)
                    SettingSwitch("Cost Confirmation Before Paid Generation", settings.warnOnPaidGeneration, homeViewModel::setWarnOnPaid)

                    Text("Default Visual Style", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VisualStyle.entries.forEach { st ->
                            FilterChip(
                                selected = settings.defaultStyle == st,
                                onClick = { homeViewModel.setDefaultStyle(st) },
                                label = { Text(st.displayName) }
                            )
                        }
                    }

                    Text("Default Aspect Ratio", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AspectRatioOption.entries.forEach { ar ->
                            FilterChip(
                                selected = settings.defaultAspectRatio == ar,
                                onClick = { homeViewModel.setDefaultAspect(ar) },
                                label = { Text(ar.label) }
                            )
                        }
                    }
                }
            }
        }

        // Provider Capability Discovery
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Provider Capability Discovery", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                val isFreeOutOfBox = settings.selectedImageProviderId == com.example.ai.LocalPreVizSlateProvider.PROVIDER_ID &&
                    settings.selectedVideoProviderId == "media3_animatic_local" &&
                    settings.selectedAudioProviderId == "android_tts_local"
                Surface(
                    color = if (isFreeOutOfBox) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isFreeOutOfBox) {
                                "100% Free Mode Active (\$0 out of the box)"
                            } else {
                                "Paid Cloud / Custom Provider Active"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Gemini narrative breakdown (Spark free), On-Device Pre-Viz storyboard slates (\$0), Media3 animatics (\$0), TTS narration (\$0), PDF & MP4 export all run without billing. Firebase Gemini Image models require Firebase Blaze.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (!isFreeOutOfBox) {
                            OutlinedButton(
                                onClick = {
                                    homeViewModel.setSelectedImageProvider(com.example.ai.LocalPreVizSlateProvider.PROVIDER_ID)
                                    homeViewModel.setSelectedVideoProvider("media3_animatic_local")
                                },
                                modifier = Modifier.height(48.dp).testTag("switch_to_free_defaults_button")
                            ) {
                                Text("Switch to 100% Free Defaults (\$0)")
                            }
                        }
                    }
                }
            }
        }

        items(capabilities, key = { it.id }) { cap ->
            val selected = cap.id == settings.selectedImageProviderId ||
                cap.id == settings.selectedVideoProviderId ||
                cap.id == settings.selectedAudioProviderId

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(cap.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Surface(
                            color = if (cap.isConfigured) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.extraSmall
                        ) {
                            Text(
                                text = if (cap.isConfigured) "Ready" else "Setup Needed",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(cap.capabilitySummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = if (cap.estimatedCostPerUnitUsd <= 0.0) "\$0.00 / unit (Free / On-device / BYO)" else "Est. ~\$${"%.2f".format(cap.estimatedCostPerUnitUsd)} / unit (Firebase Blaze)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (cap.category == ProviderCategory.IMAGE_GENERATION || cap.category == ProviderCategory.VIDEO_GENERATION) {
                        OutlinedButton(
                            onClick = {
                                when (cap.category) {
                                    ProviderCategory.IMAGE_GENERATION -> homeViewModel.setSelectedImageProvider(cap.id)
                                    ProviderCategory.VIDEO_GENERATION -> homeViewModel.setSelectedVideoProvider(cap.id)
                                    else -> Unit
                                }
                            },
                            enabled = cap.isConfigured,
                            modifier = Modifier.height(48.dp)
                        ) {
                            if (selected) Icon(Icons.Default.Verified, contentDescription = null)
                            Text(if (selected) "Active Default" else "Set Active Default")
                        }
                    }
                }
            }
        }

        // Encrypted 3P API Key Vault
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Optional 3rd-Party API Vault (AES-256-GCM)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "Built-in Gemini & Media3 providers need no key. Add optional endpoints here for external async video or custom HTTP image generators.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = extVidUrl,
                        onValueChange = { extVidUrl = it },
                        label = { Text("External Async Video Endpoint URL") },
                        placeholder = { Text("https://api.your-video-provider.com/v1/videos") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = extVidKey,
                        onValueChange = { extVidKey = it },
                        label = { Text("External Video Bearer API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                homeViewModel.saveExternalVideoProviderConfig(extVidUrl, extVidKey)
                                extVidKey = ""
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("Save Video API") }
                        TextButton(onClick = { homeViewModel.clearExternalVideoKey() }, modifier = Modifier.height(48.dp)) {
                            Text("Clear Key")
                        }
                    }

                    OutlinedTextField(
                        value = customImgUrl,
                        onValueChange = { customImgUrl = it },
                        label = { Text("Custom HTTP Image Endpoint URL") },
                        placeholder = { Text("http://10.0.2.2:7860/sdapi/v1/txt2img or OpenAI URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = customImgKey,
                        onValueChange = { customImgKey = it },
                        label = { Text("Custom Image Bearer API Key (Optional for free/local servers)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                homeViewModel.saveCustomImageProviderConfig(customImgUrl, customImgKey)
                                customImgKey = ""
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("Save Image API") }
                        TextButton(onClick = { homeViewModel.clearCustomImageKey() }, modifier = Modifier.height(48.dp)) {
                            Text("Clear Key")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitch(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
