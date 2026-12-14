package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BurstMode
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.ProjectBundle
import com.example.domain.model.StoryScene
import com.example.domain.model.StoryboardFrame
import com.example.ui.StudioActionState
import com.example.ui.StudioViewModel
import com.example.ui.components.CostWarningDialog
import com.example.ui.components.GenerationStatusBadge
import com.example.ui.components.LocalMediaImage
import com.example.ui.components.ReorderControls
import com.example.ui.components.StudioActionBanner

enum class StoryboardViewMode(val label: String) {
    GRID("Grid"),
    HORIZONTAL_TIMELINE("Cinematic Strip"),
    SCENE_BY_SCENE("Scenes"),
    FULLSCREEN("Viewer"),
    SCRIPT_SYNC("Script Sync")
}

@Composable
fun StoryboardStudioScreen(
    viewModel: StudioViewModel,
    onEditFrame: (String) -> Unit,
    onGoToStoryEditor: () -> Unit
) {
    val bundle by viewModel.bundle.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val suggestions by viewModel.directorSuggestions.collectAsStateWithLifecycle()

    val currentBundle = bundle ?: return
    var viewMode by remember { mutableStateOf(StoryboardViewMode.GRID) }
    var showDirectorDialog by remember { mutableStateOf(false) }
    var showBatchCostDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        StudioActionBanner(
            state = actionState,
            onDismiss = viewModel::clearActionState,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        // Mode & Action Bar
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(StoryboardViewMode.entries) { mode ->
                val icon = when (mode) {
                    StoryboardViewMode.GRID -> Icons.Default.GridView
                    StoryboardViewMode.HORIZONTAL_TIMELINE -> Icons.Default.ViewCarousel
                    StoryboardViewMode.SCENE_BY_SCENE -> Icons.Default.ViewList
                    StoryboardViewMode.FULLSCREEN -> Icons.Default.Fullscreen
                    StoryboardViewMode.SCRIPT_SYNC -> Icons.Default.MenuBook
                }
                FilterChip(
                    selected = viewMode == mode,
                    onClick = { viewMode = mode },
                    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(mode.label) },
                    modifier = Modifier.testTag("view_mode_${mode.name.lowercase()}")
                )
            }
        }

        if (currentBundle.frames.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        val estUnit = capabilities.firstOrNull {
                            it.id == settings.selectedImageProviderId
                        }?.estimatedCostPerUnitUsd ?: 0.0
                        if (settings.warnOnPaidGeneration && estUnit > 0.0) showBatchCostDialog = true
                        else viewModel.enqueueBatchPhotoGeneration()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("batch_generate_photos_button")
                ) {
                    Icon(Icons.Default.BurstMode, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Batch Photos", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = {
                        viewModel.runCreativeDirectorAudit()
                        showDirectorDialog = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("creative_director_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Director Audit", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        if (currentBundle.frames.isEmpty()) {
            EmptyStoryboardState(onGoToStoryEditor = onGoToStoryEditor)
        } else {
            when (viewMode) {
                StoryboardViewMode.GRID -> StoryboardGridView(
                    bundle = currentBundle,
                    onEditFrame = onEditFrame,
                    onGeneratePhoto = { viewModel.generateFramePhoto(it) },
                    onGenerateVideo = { viewModel.generateFrameVideo(it) },
                    onMoveFrame = viewModel::moveFrame
                )
                StoryboardViewMode.HORIZONTAL_TIMELINE -> HorizontalCinematicView(
                    bundle = currentBundle,
                    onEditFrame = onEditFrame,
                    onGeneratePhoto = { viewModel.generateFramePhoto(it) }
                )
                StoryboardViewMode.SCENE_BY_SCENE -> SceneBySceneView(
                    bundle = currentBundle,
                    onEditFrame = onEditFrame,
                    onAddFrame = viewModel::addFrameToScene,
                    onDeleteFrame = viewModel::deleteFrame,
                    onMoveScene = viewModel::moveScene
                )
                StoryboardViewMode.FULLSCREEN -> FullscreenViewer(
                    bundle = currentBundle,
                    onEditFrame = onEditFrame,
                    onGeneratePhoto = { viewModel.generateFramePhoto(it) }
                )
                StoryboardViewMode.SCRIPT_SYNC -> ScriptSynchronizedView(
                    bundle = currentBundle,
                    onEditFrame = onEditFrame
                )
            }
        }
    }

    if (showBatchCostDialog) {
        val pendingCount = currentBundle.frames.count { it.approvedImagePath == null }.coerceAtLeast(1)
        val cap = capabilities.firstOrNull { it.id == settings.selectedImageProviderId }
        CostWarningDialog(
            title = "Batch Generate Storyboard Photos",
            providerName = cap?.displayName ?: settings.selectedImageProviderId,
            estimatedUsd = cap?.estimatedCostPerUnitUsd ?: 0.03,
            itemCount = pendingCount,
            onConfirm = {
                showBatchCostDialog = false
                viewModel.enqueueBatchPhotoGeneration()
            },
            onDismiss = { showBatchCostDialog = false }
        )
    }

    if (showDirectorDialog) {
        AlertDialog(
            onDismissRequest = { showDirectorDialog = false },
            title = { Text("AI Creative Director Notes") },
            text = {
                if (actionState is StudioActionState.Working) {
                    Text("Reviewing visual continuity, lighting consistency, and camera blocking...")
                } else if (suggestions.isEmpty()) {
                    Text("No continuity issues flagged yet. Keep your character & location references approved for maximum consistency.")
                } else {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        suggestions.forEach { s ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "${s.category.uppercase()} • ${s.title}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(s.description, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDirectorDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun EmptyStoryboardState(onGoToStoryEditor: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_storyboard_1797016901061),
            contentDescription = stringResource(R.string.empty_storyboard_cd),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(MaterialTheme.shapes.large)
        )
        Spacer(Modifier.height(16.dp))
        Text("Ready to Generate Your Storyboard", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Open the Story Editor to write or import a script, then tap Analyze & Storyboard.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onGoToStoryEditor,
            modifier = Modifier
                .height(48.dp)
                .testTag("go_to_story_editor_button")
        ) {
            Icon(Icons.Default.Edit, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Open Story Editor")
        }
    }
}

@Composable
private fun StoryboardGridView(
    bundle: ProjectBundle,
    onEditFrame: (String) -> Unit,
    onGeneratePhoto: (StoryboardFrame) -> Unit,
    onGenerateVideo: (StoryboardFrame) -> Unit,
    onMoveFrame: (Int, Int) -> Unit
) {
    val sceneMap = remember(bundle.scenes) { bundle.scenes.associateBy { it.id } }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 270.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(bundle.frames, key = { _, f -> f.id }) { idx, frame ->
            var dragDelta by remember { mutableFloatStateOf(0f) }
            val scene = sceneMap[frame.sceneId]
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(bundle.frames.size, idx) {
                        detectDragGesturesAfterLongPress(
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragDelta += dragAmount.y
                                if (dragDelta > 120f && idx < bundle.frames.lastIndex) {
                                    onMoveFrame(idx, idx + 1)
                                    dragDelta = 0f
                                } else if (dragDelta < -120f && idx > 0) {
                                    onMoveFrame(idx, idx - 1)
                                    dragDelta = 0f
                                }
                            },
                            onDragEnd = { dragDelta = 0f },
                            onDragCancel = { dragDelta = 0f }
                        )
                    }
                    .clickable { onEditFrame(frame.id) }
                    .testTag("storyboard_frame_card_${frame.frameNumber}")
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "F${frame.frameNumber} • S${scene?.sceneNumber ?: 1}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        GenerationStatusBadge(
                            status = frame.imageStatus,
                            approved = frame.imageApproved,
                            hasVideo = frame.videoClipPath != null
                        )
                    }
                    LocalMediaImage(
                        filePath = frame.approvedImagePath ?: frame.candidateImagePaths.firstOrNull(),
                        contentDescription = frame.shotTitle,
                        aspectRatio = frame.aspectRatio.ratioFloat
                    )
                    Text(
                        text = frame.shotTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = frame.shotDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${frame.shotType.label} • ${frame.cameraAngle.label} • ${frame.cameraMovement.label} • ${frame.durationSec}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (frame.dialogueOrNarration.isNotBlank()) {
                        Text(
                            text = "\"${frame.dialogueOrNarration}\"",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReorderControls(
                            canMoveUp = idx > 0,
                            canMoveDown = idx < bundle.frames.lastIndex,
                            onMoveUp = { onMoveFrame(idx, idx - 1) },
                            onMoveDown = { onMoveFrame(idx, idx + 1) },
                            testTagPrefix = "frame_reorder_${frame.frameNumber}"
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { onGeneratePhoto(frame) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("quick_photo_${frame.frameNumber}")
                            ) {
                                Icon(Icons.Default.PhotoCamera, contentDescription = "Generate photo")
                            }
                            IconButton(
                                onClick = { onGenerateVideo(frame) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("quick_video_${frame.frameNumber}")
                            ) {
                                Icon(Icons.Default.Movie, contentDescription = "Generate video clip")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HorizontalCinematicView(
    bundle: ProjectBundle,
    onEditFrame: (String) -> Unit,
    onGeneratePhoto: (StoryboardFrame) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(bundle.frames, key = { it.id }) { frame ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier
                    .width(320.dp)
                    .clickable { onEditFrame(frame.id) }
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "SHOT ${frame.frameNumber} (${frame.durationSec}s)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        GenerationStatusBadge(frame.imageStatus, frame.imageApproved, frame.videoClipPath != null)
                    }
                    LocalMediaImage(
                        filePath = frame.approvedImagePath ?: frame.candidateImagePaths.firstOrNull(),
                        contentDescription = frame.shotTitle,
                        aspectRatio = frame.aspectRatio.ratioFloat
                    )
                    Text(frame.shotTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(frame.shotDescription, style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${frame.cameraAngle.label} / ${frame.cameraMovement.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Button(
                        onClick = { onGeneratePhoto(frame) },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (frame.approvedImagePath != null) "New Alt Photo" else "Generate Photo")
                    }
                }
            }
        }
    }
}

@Composable
private fun SceneBySceneView(
    bundle: ProjectBundle,
    onEditFrame: (String) -> Unit,
    onAddFrame: (String) -> Unit,
    onDeleteFrame: (String) -> Unit,
    onMoveScene: (Int, Int) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(bundle.scenes, key = { _, s -> s.id }) { sIdx, scene ->
            val sceneFrames = bundle.frames.filter { it.sceneId == scene.id }
            SceneAccordionCard(
                scene = scene,
                frames = sceneFrames,
                canMoveUp = sIdx > 0,
                canMoveDown = sIdx < bundle.scenes.lastIndex,
                onMoveUp = { onMoveScene(sIdx, sIdx - 1) },
                onMoveDown = { onMoveScene(sIdx, sIdx + 1) },
                onEditFrame = onEditFrame,
                onAddFrame = { onAddFrame(scene.id) },
                onDeleteFrame = onDeleteFrame
            )
        }
    }
}

@Composable
private fun SceneAccordionCard(
    scene: StoryScene,
    frames: List<StoryboardFrame>,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEditFrame: (String) -> Unit,
    onAddFrame: () -> Unit,
    onDeleteFrame: (String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SCENE ${scene.sceneNumber} • ${scene.locationName.ifBlank { "Location" }} (${scene.timeOfDay})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(scene.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                ReorderControls(
                    canMoveUp = canMoveUp,
                    canMoveDown = canMoveDown,
                    onMoveUp = onMoveUp,
                    onMoveDown = onMoveDown,
                    testTagPrefix = "scene_reorder_${scene.sceneNumber}"
                )
            }
            if (scene.summary.isNotBlank()) {
                Text(scene.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = "Tone: ${scene.emotionalTone.ifBlank { "Dramatic" }} • Transition: ${scene.transitionToNext}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )

            frames.forEach { frame ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditFrame(frame.id) }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LocalMediaImage(
                            filePath = frame.approvedImagePath ?: frame.candidateImagePaths.firstOrNull(),
                            contentDescription = frame.shotTitle,
                            aspectRatio = 16f / 9f,
                            modifier = Modifier.width(96.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Frame ${frame.frameNumber}: ${frame.shotTitle}", style = MaterialTheme.typography.labelLarge)
                            Text(frame.shotDescription, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onDeleteFrame(frame.id) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete frame")
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onAddFrame,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Add Shot to Scene ${scene.sceneNumber}")
            }
        }
    }
}

@Composable
private fun FullscreenViewer(
    bundle: ProjectBundle,
    onEditFrame: (String) -> Unit,
    onGeneratePhoto: (StoryboardFrame) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { bundle.frames.size })
    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
        val frame = bundle.frames[page]
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "Frame ${frame.frameNumber} of ${bundle.frames.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                GenerationStatusBadge(frame.imageStatus, frame.imageApproved, frame.videoClipPath != null)
            }
            LocalMediaImage(
                filePath = frame.approvedImagePath ?: frame.candidateImagePaths.firstOrNull(),
                contentDescription = frame.shotTitle,
                aspectRatio = frame.aspectRatio.ratioFloat
            )
            Text(frame.shotTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(frame.shotDescription, style = MaterialTheme.typography.bodyMedium)
            if (frame.dialogueOrNarration.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "\"${frame.dialogueOrNarration}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            Text(
                text = "Camera: ${frame.shotType.label} • ${frame.cameraAngle.label} • ${frame.cameraMovement.label}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
            Text(
                text = "Lighting: ${frame.lighting} | Composition: ${frame.composition}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onEditFrame(frame.id) },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Edit Shot")
                }
                Button(
                    onClick = { onGeneratePhoto(frame) },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Generate Photo")
                }
            }
        }
    }
}

@Composable
private fun ScriptSynchronizedView(
    bundle: ProjectBundle,
    onEditFrame: (String) -> Unit
) {
    val sceneMap = remember(bundle.scenes) { bundle.scenes.associateBy { it.id } }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Original Script Reference", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = bundle.project.rawStoryText.ifBlank { "No raw story text saved." },
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 10,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        items(bundle.frames, key = { it.id }) { frame ->
            val scene = sceneMap[frame.sceneId]
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEditFrame(frame.id) }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "SC ${scene?.sceneNumber ?: 1} / SHOT ${frame.frameNumber}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(frame.shotTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(frame.actionDescription.ifBlank { frame.shotDescription }, style = MaterialTheme.typography.bodySmall)
                        if (frame.dialogueOrNarration.isNotBlank()) {
                            Text(
                                text = frame.dialogueOrNarration,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    LocalMediaImage(
                        filePath = frame.approvedImagePath ?: frame.candidateImagePaths.firstOrNull(),
                        contentDescription = frame.shotTitle,
                        aspectRatio = 16f / 9f,
                        modifier = Modifier.width(126.dp)
                    )
                }
            }
        }
    }
}
