package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.DirectorSuggestion
import com.example.ai.LocalPreVizSlateProvider
import com.example.ai.ProviderCapability
import com.example.domain.model.CharacterProfile
import com.example.domain.model.ExportFormat
import com.example.domain.model.ExportRecord
import com.example.domain.model.LocationProfile
import com.example.domain.model.ProjectBundle
import com.example.domain.model.StoryProject
import com.example.domain.model.StoryboardFrame
import com.example.ui.StudioViewModel
import com.example.ui.components.CostWarningDialog
import com.example.ui.components.rememberDeviceImagePicker
import com.example.ui.walkthrough.WalkthroughConfig
import com.example.ui.walkthrough.WalkthroughSampleConcept
import com.example.ui.walkthrough.WalkthroughStage
import com.example.ui.walkthrough.WalkthroughStageState
import com.example.ui.walkthrough.WalkthroughStageStatus
import com.example.ui.walkthrough.WalkthroughUiState
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun LiveWalkthroughScreen(
    viewModel: StudioViewModel,
    onOpenStudioStage: (WalkthroughStage) -> Unit
) {
    val context = LocalContext.current
    val bundle by viewModel.bundle.collectAsStateWithLifecycle()
    val state by viewModel.walkthroughState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val directorSuggestions by viewModel.directorSuggestions.collectAsStateWithLifecycle()

    val currentBundle = bundle ?: return
    var pendingCostStartStage by remember { mutableStateOf<WalkthroughStage?>(null) }
    var pendingSaveSource by remember { mutableStateOf<ExportRecord?>(null) }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val src = pendingSaveSource
        if (uri != null && src != null) {
            viewModel.copyExportToExternalUri(src.filePath, uri)
        }
        pendingSaveSource = null
    }

    var pendingUploadCharacter by remember { mutableStateOf<CharacterProfile?>(null) }
    var pendingUploadLocation by remember { mutableStateOf<LocationProfile?>(null) }
    var pendingUploadFrame by remember { mutableStateOf<StoryboardFrame?>(null) }
    val imagePicker = rememberDeviceImagePicker { uri ->
        pendingUploadCharacter?.let { viewModel.uploadCharacterReference(it, uri) }
        pendingUploadLocation?.let { viewModel.uploadLocationReference(it, uri) }
        pendingUploadFrame?.let { viewModel.attachReferencePhotoToFrame(it, uri) }
        pendingUploadCharacter = null
        pendingUploadLocation = null
        pendingUploadFrame = null
    }

    fun triggerFullRun(fromStage: WalkthroughStage) {
        val count = viewModel.estimateWalkthroughImageCount()
        val estCost = viewModel.estimateWalkthroughImageCostUsd()
        if (settings.warnOnPaidGeneration && count > 0 && estCost > 0.0) {
            pendingCostStartStage = fromStage
        } else {
            viewModel.startLiveWalkthrough(fromStage)
        }
    }

    LiveWalkthroughContent(
        bundle = currentBundle,
        state = state,
        directorSuggestions = directorSuggestions,
        selectedImageProviderId = settings.selectedImageProviderId,
        imageCapabilities = capabilities,
        onSelectImageProvider = viewModel::setSelectedImageProvider,
        onStartOrResume = { fromStage -> triggerFullRun(fromStage) },
        onStop = viewModel::stopLiveWalkthrough,
        onLoadDefaultSample = viewModel::loadDefaultSampleIfEmpty,
        onSelectStage = viewModel::setExpandedWalkthroughStage,
        onDismissBanner = viewModel::dismissWalkthroughBanner,
        onConceptChange = viewModel::updateWalkthroughConcept,
        onApplySample = viewModel::applySampleConcept,
        onSaveProject = viewModel::updateProject,
        onUpdateConfig = viewModel::updateWalkthroughConfig,
        onRunStage = { stage -> viewModel.runWalkthroughStage(stage, forceReRun = true) },
        onSkipStage = viewModel::skipWalkthroughStageAndContinue,
        onOpenStudioStage = onOpenStudioStage,
        onUploadCharacterPhoto = {
            pendingUploadLocation = null
            pendingUploadFrame = null
            pendingUploadCharacter = it
            imagePicker.launch()
        },
        onUploadLocationPhoto = {
            pendingUploadCharacter = null
            pendingUploadFrame = null
            pendingUploadLocation = it
            imagePicker.launch()
        },
        onUploadFramePhoto = {
            pendingUploadCharacter = null
            pendingUploadLocation = null
            pendingUploadFrame = it
            imagePicker.launch()
        },
        onSaveExportAs = { rec ->
            pendingSaveSource = rec
            saveAsLauncher.launch(rec.fileName)
        },
        onShareExport = { rec ->
            val file = File(rec.filePath)
            if (file.exists()) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val mime = when (rec.format) {
                    ExportFormat.PDF_STORYBOARD -> "application/pdf"
                    ExportFormat.COMPILED_MP4, ExportFormat.VIDEO_CLIP -> "video/mp4"
                    ExportFormat.INDIVIDUAL_IMAGE -> "image/png"
                    ExportFormat.IMAGE_SEQUENCE, ExportFormat.PROJECT_ARCHIVE -> "application/zip"
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share ${rec.fileName}"))
            }
        }
    )

    pendingCostStartStage?.let { fromStage ->
        val cap = capabilities.firstOrNull { it.id == settings.selectedImageProviderId }
        val count = viewModel.estimateWalkthroughImageCount().coerceAtLeast(1)
        CostWarningDialog(
            title = "Start Live Production Walkthrough",
            providerName = cap?.displayName ?: settings.selectedImageProviderId,
            estimatedUsd = cap?.estimatedCostPerUnitUsd ?: 0.03,
            itemCount = count,
            onConfirm = {
                pendingCostStartStage = null
                viewModel.startLiveWalkthrough(fromStage)
            },
            onDismiss = { pendingCostStartStage = null }
        )
    }
}

@Composable
fun LiveWalkthroughContent(
    bundle: ProjectBundle,
    state: WalkthroughUiState,
    directorSuggestions: List<DirectorSuggestion>,
    selectedImageProviderId: String = LocalPreVizSlateProvider.PROVIDER_ID,
    imageCapabilities: List<ProviderCapability> = emptyList(),
    onSelectImageProvider: (String) -> Unit = {},
    onStartOrResume: (WalkthroughStage) -> Unit,
    onStop: () -> Unit,
    onLoadDefaultSample: () -> Unit,
    onSelectStage: (WalkthroughStage) -> Unit,
    onDismissBanner: () -> Unit,
    onConceptChange: (String) -> Unit,
    onApplySample: (WalkthroughSampleConcept) -> Unit,
    onSaveProject: (StoryProject) -> Unit,
    onUpdateConfig: ((WalkthroughConfig) -> WalkthroughConfig) -> Unit,
    onRunStage: (WalkthroughStage) -> Unit,
    onSkipStage: (WalkthroughStage) -> Unit,
    onOpenStudioStage: (WalkthroughStage) -> Unit,
    onUploadCharacterPhoto: (CharacterProfile) -> Unit = {},
    onUploadLocationPhoto: (LocationProfile) -> Unit = {},
    onUploadFramePhoto: (StoryboardFrame) -> Unit = {},
    onSaveExportAs: (ExportRecord) -> Unit,
    onShareExport: (ExportRecord) -> Unit
) {
    val stageStates = remember(state, bundle) { state.resolveStageStates(bundle) }
    val completedCount = stageStates.count {
        it.status == WalkthroughStageStatus.COMPLETED || it.status == WalkthroughStageStatus.SKIPPED
    }
    val nextActionableStage = stageStates.firstOrNull {
        it.status == WalkthroughStageStatus.PENDING || it.status == WalkthroughStageStatus.FAILED
    }?.stage ?: WalkthroughStage.CONCEPT
    val allComplete = completedCount == WalkthroughStage.entries.size

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.activeStage) {
        val active = state.activeStage ?: return@LaunchedEffect
        val itemIndex = active.stepNumber
        if (itemIndex in 1..WalkthroughStage.entries.size) {
            listState.animateScrollToItem(itemIndex)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            WalkthroughHeaderCard(
                projectTitle = bundle.project.title,
                stageStates = stageStates,
                completedCount = completedCount,
                nextStage = nextActionableStage,
                allComplete = allComplete,
                state = state,
                isFreeImageMode = selectedImageProviderId == LocalPreVizSlateProvider.PROVIDER_ID,
                showSampleQuickFill = state.conceptInput.isBlank() && bundle.project.rawStoryText.isBlank(),
                onStartOrResume = onStartOrResume,
                onStop = onStop,
                onLoadDefaultSample = onLoadDefaultSample,
                onDismissBanner = onDismissBanner,
                onSelectStage = { stage ->
                    onSelectStage(stage)
                    scope.launch { listState.animateScrollToItem(stage.stepNumber) }
                }
            )
        }

        items(stageStates, key = { it.stage.name }) { stageState ->
            val isExpanded = state.expandedStage == stageState.stage ||
                stageState.status == WalkthroughStageStatus.RUNNING ||
                stageState.status == WalkthroughStageStatus.FAILED
            WalkthroughStageCard(
                stageState = stageState,
                isExpanded = isExpanded,
                isPipelineRunning = state.isRunning,
                onToggleExpand = { onSelectStage(stageState.stage) },
                onRetry = { onRunStage(stageState.stage) },
                onSkip = { onSkipStage(stageState.stage) }
            ) {
                WalkthroughStageBody(
                    stage = stageState.stage,
                    bundle = bundle,
                    state = state,
                    directorSuggestions = directorSuggestions,
                    selectedImageProviderId = selectedImageProviderId,
                    imageCapabilities = imageCapabilities,
                    onSelectImageProvider = onSelectImageProvider,
                    onConceptChange = onConceptChange,
                    onApplySample = onApplySample,
                    onSaveProject = onSaveProject,
                    onUpdateConfig = onUpdateConfig,
                    onRunStage = onRunStage,
                    onOpenStudioRoute = onOpenStudioStage,
                    onUploadCharacterPhoto = onUploadCharacterPhoto,
                    onUploadLocationPhoto = onUploadLocationPhoto,
                    onUploadFramePhoto = onUploadFramePhoto,
                    onSaveExportAs = onSaveExportAs,
                    onShareExport = onShareExport
                )
            }
        }
    }
}

@Composable
private fun WalkthroughHeaderCard(
    projectTitle: String,
    stageStates: List<WalkthroughStageState>,
    completedCount: Int,
    nextStage: WalkthroughStage,
    allComplete: Boolean,
    state: WalkthroughUiState,
    isFreeImageMode: Boolean,
    showSampleQuickFill: Boolean,
    onStartOrResume: (WalkthroughStage) -> Unit,
    onStop: () -> Unit,
    onLoadDefaultSample: () -> Unit,
    onDismissBanner: () -> Unit,
    onSelectStage: (WalkthroughStage) -> Unit
) {
    val activeDetail = stageStates.firstOrNull { it.status == WalkthroughStageStatus.RUNNING }?.detail
    val overallProgress = completedCount.toFloat() / WalkthroughStage.entries.size.toFloat()

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                            MaterialTheme.colorScheme.surfaceContainer
                        )
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIVE PRODUCTION WALKTHROUGH",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = projectTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = if (isFreeImageMode) "\$0 Free Mode" else "Cloud Images",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "$completedCount / ${WalkthroughStage.entries.size}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { overallProgress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.testTag("walkthrough_stepper_row")
            ) {
                items(stageStates, key = { it.stage.name }) { s ->
                    val pillColor = when (s.status) {
                        WalkthroughStageStatus.RUNNING -> MaterialTheme.colorScheme.primaryContainer
                        WalkthroughStageStatus.COMPLETED -> MaterialTheme.colorScheme.secondaryContainer
                        WalkthroughStageStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
                        WalkthroughStageStatus.SKIPPED -> MaterialTheme.colorScheme.surfaceContainerHighest
                        WalkthroughStageStatus.PENDING -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    Surface(
                        color = pillColor,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onSelectStage(s.stage) }
                            .testTag("walkthrough_step_pill_${s.stage.stepNumber}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${s.stage.stepNumber}. ${s.stage.shortLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (state.expandedStage == s.stage) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (activeDetail != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = activeDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else if (state.statusMessage != null || state.errorMessage != null) {
                Surface(
                    color = if (state.errorMessage != null) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.errorMessage ?: state.statusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.errorMessage != null) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissBanner, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss status")
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.isRunning) {
                    FilledTonalButton(
                        onClick = onStop,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("walkthrough_stop_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Stop Live Pipeline")
                    }
                } else {
                    Button(
                        onClick = {
                            onStartOrResume(if (allComplete) WalkthroughStage.CONCEPT else nextStage)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("walkthrough_run_all_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                allComplete -> "Re-Run Walkthrough"
                                completedCount > 0 -> "Continue (${nextStage.shortLabel} -> Export)"
                                else -> "Run Live Walkthrough"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (showSampleQuickFill && !state.isRunning) {
                    OutlinedButton(
                        onClick = onLoadDefaultSample,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("walkthrough_fill_sample_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sample")
                    }
                }
            }
        }
    }
}

@Composable
private fun WalkthroughStageCard(
    stageState: WalkthroughStageState,
    isExpanded: Boolean,
    isPipelineRunning: Boolean,
    onToggleExpand: () -> Unit,
    onRetry: () -> Unit,
    onSkip: () -> Unit,
    body: @Composable () -> Unit
) {
    val stage = stageState.stage
    val (badgeBg, badgeFg) = when (stageState.status) {
        WalkthroughStageStatus.RUNNING -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        WalkthroughStageStatus.COMPLETED -> MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.onSecondary
        WalkthroughStageStatus.FAILED -> MaterialTheme.colorScheme.error to MaterialTheme.colorScheme.onError
        WalkthroughStageStatus.SKIPPED -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
        WalkthroughStageStatus.PENDING -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (stageState.status == WalkthroughStageStatus.RUNNING) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("walkthrough_stage_card_${stage.stepNumber}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    when (stageState.status) {
                        WalkthroughStageStatus.RUNNING -> CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = badgeFg,
                            strokeWidth = 2.dp
                        )
                        WalkthroughStageStatus.COMPLETED -> Icon(
                            Icons.Default.Check,
                            contentDescription = "Complete",
                            tint = badgeFg,
                            modifier = Modifier.size(18.dp)
                        )
                        WalkthroughStageStatus.FAILED -> Icon(
                            Icons.Default.ErrorOutline,
                            contentDescription = "Failed",
                            tint = badgeFg,
                            modifier = Modifier.size(18.dp)
                        )
                        else -> Text(
                            text = "${stage.stepNumber}",
                            style = MaterialTheme.typography.labelMedium,
                            color = badgeFg,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stage.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stageState.detail.ifBlank { stage.subtitle },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    color = badgeBg.copy(alpha = 0.18f),
                    shape = MaterialTheme.shapes.extraSmall
                ) {
                    Text(
                        text = stageState.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse" else "Expand"
                )
            }

            if (stageState.status == WalkthroughStageStatus.RUNNING && stageState.progress != null) {
                LinearProgressIndicator(
                    progress = { stageState.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
                )
                Spacer(Modifier.height(6.dp))
            }

            if (stageState.status == WalkthroughStageStatus.FAILED && stageState.error != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stageState.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onRetry,
                                enabled = !isPipelineRunning,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retry")
                            }
                            if (stage != WalkthroughStage.CONCEPT) {
                                TextButton(
                                    onClick = onSkip,
                                    enabled = !isPipelineRunning,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Skip & Continue")
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = androidx.compose.animation.expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                exit = androidx.compose.animation.shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow))
            ) {
                Box(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                    body()
                }
            }
        }
    }
}
