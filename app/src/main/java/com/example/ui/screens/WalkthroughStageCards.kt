package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.DirectorSuggestion
import com.example.ai.LocalPreVizSlateProvider
import com.example.ai.ProviderCapability
import com.example.ai.ProviderCategory
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CharacterProfile
import com.example.domain.model.ExportFormat
import com.example.domain.model.ExportRecord
import com.example.domain.model.LocationProfile
import com.example.domain.model.ProjectBundle
import com.example.domain.model.StoryProject
import com.example.domain.model.StoryboardFrame
import com.example.domain.model.VisualStyle
import com.example.ui.components.AudioPlaybackBar
import com.example.ui.components.ExoVideoPlayerBox
import com.example.ui.components.GenerationStatusBadge
import com.example.ui.components.LocalMediaImage
import com.example.ui.walkthrough.WALKTHROUGH_SAMPLE_CONCEPTS
import com.example.ui.walkthrough.WalkthroughConfig
import com.example.ui.walkthrough.WalkthroughSampleConcept
import com.example.ui.walkthrough.WalkthroughStage
import com.example.ui.walkthrough.WalkthroughUiState
import java.io.File
import kotlin.math.roundToInt

@Composable
fun WalkthroughStageBody(
    stage: WalkthroughStage,
    bundle: ProjectBundle,
    state: WalkthroughUiState,
    directorSuggestions: List<DirectorSuggestion>,
    selectedImageProviderId: String,
    imageCapabilities: List<ProviderCapability>,
    onSelectImageProvider: (String) -> Unit,
    onConceptChange: (String) -> Unit,
    onApplySample: (WalkthroughSampleConcept) -> Unit,
    onSaveProject: (StoryProject) -> Unit,
    onUpdateConfig: ((WalkthroughConfig) -> WalkthroughConfig) -> Unit,
    onRunStage: (WalkthroughStage) -> Unit,
    onOpenStudioRoute: (WalkthroughStage) -> Unit,
    onUploadCharacterPhoto: (CharacterProfile) -> Unit,
    onUploadLocationPhoto: (LocationProfile) -> Unit,
    onUploadFramePhoto: (StoryboardFrame) -> Unit,
    onSaveExportAs: (ExportRecord) -> Unit,
    onShareExport: (ExportRecord) -> Unit
) {
    when (stage) {
        WalkthroughStage.CONCEPT -> ConceptStageBody(
            project = bundle.project,
            conceptInput = state.conceptInput,
            config = state.config,
            isRunning = state.isRunning,
            selectedImageProviderId = selectedImageProviderId,
            imageCapabilities = imageCapabilities,
            onSelectImageProvider = onSelectImageProvider,
            onConceptChange = onConceptChange,
            onApplySample = onApplySample,
            onSaveProject = onSaveProject,
            onUpdateConfig = onUpdateConfig,
            onValidateStage = { onRunStage(WalkthroughStage.CONCEPT) }
        )
        WalkthroughStage.STORY_EXPANSION -> StoryExpansionStageBody(
            project = bundle.project,
            isRunning = state.isRunning,
            onSaveProject = onSaveProject,
            onRunExpansion = { onRunStage(WalkthroughStage.STORY_EXPANSION) },
            onOpenStoryEditor = { onOpenStudioRoute(WalkthroughStage.STORY_EXPANSION) }
        )
        WalkthroughStage.STORYBOARD_BREAKDOWN -> BreakdownStageBody(
            bundle = bundle,
            suggestions = directorSuggestions,
            isRunning = state.isRunning,
            onRunBreakdown = { onRunStage(WalkthroughStage.STORYBOARD_BREAKDOWN) },
            onOpenBoard = { onOpenStudioRoute(WalkthroughStage.STORYBOARD_BREAKDOWN) }
        )
        WalkthroughStage.CAST_AND_WORLD_REFS -> CastAndWorldStageBody(
            bundle = bundle,
            isRunning = state.isRunning,
            onGenerateRefs = { onRunStage(WalkthroughStage.CAST_AND_WORLD_REFS) },
            onOpenCast = { onOpenStudioRoute(WalkthroughStage.CAST_AND_WORLD_REFS) },
            onUploadCharacterPhoto = onUploadCharacterPhoto,
            onUploadLocationPhoto = onUploadLocationPhoto
        )
        WalkthroughStage.FRAME_PHOTOGRAPHY -> FramePhotographyStageBody(
            bundle = bundle,
            isRunning = state.isRunning,
            onRunPhotos = { onRunStage(WalkthroughStage.FRAME_PHOTOGRAPHY) },
            onOpenBoard = { onOpenStudioRoute(WalkthroughStage.FRAME_PHOTOGRAPHY) },
            onUploadFramePhoto = onUploadFramePhoto
        )
        WalkthroughStage.AUDIO_AND_MOTION -> AudioAndMotionStageBody(
            bundle = bundle,
            isRunning = state.isRunning,
            onRunAudioAndMotion = { onRunStage(WalkthroughStage.AUDIO_AND_MOTION) },
            onOpenTimeline = { onOpenStudioRoute(WalkthroughStage.AUDIO_AND_MOTION) }
        )
        WalkthroughStage.TIMELINE_COMPILATION -> TimelineCompilationStageBody(
            bundle = bundle,
            isRunning = state.isRunning,
            onCompileMp4 = { onRunStage(WalkthroughStage.TIMELINE_COMPILATION) },
            onOpenTimeline = { onOpenStudioRoute(WalkthroughStage.TIMELINE_COMPILATION) }
        )
        WalkthroughStage.FINAL_EXPORT -> FinalExportStageBody(
            bundle = bundle,
            isRunning = state.isRunning,
            onRunExport = { onRunStage(WalkthroughStage.FINAL_EXPORT) },
            onOpenExportCenter = { onOpenStudioRoute(WalkthroughStage.FINAL_EXPORT) },
            onSaveExportAs = onSaveExportAs,
            onShareExport = onShareExport
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConceptStageBody(
    project: StoryProject,
    conceptInput: String,
    config: WalkthroughConfig,
    isRunning: Boolean,
    selectedImageProviderId: String,
    imageCapabilities: List<ProviderCapability>,
    onSelectImageProvider: (String) -> Unit,
    onConceptChange: (String) -> Unit,
    onApplySample: (WalkthroughSampleConcept) -> Unit,
    onSaveProject: (StoryProject) -> Unit,
    onUpdateConfig: ((WalkthroughConfig) -> WalkthroughConfig) -> Unit,
    onValidateStage: () -> Unit
) {
    var title by remember(project.id, project.title) { mutableStateOf(project.title) }
    var genre by remember(project.id, project.genre) { mutableStateOf(project.genre) }
    var direction by remember(project.id, project.creativeDirection) { mutableStateOf(project.creativeDirection) }
    var style by remember(project.id, project.visualStyle) { mutableStateOf(project.visualStyle) }
    var aspect by remember(project.id, project.aspectRatio) { mutableStateOf(project.aspectRatio) }
    var duration by remember(project.id, project.targetDurationSec) { mutableFloatStateOf(project.targetDurationSec.toFloat()) }
    var granularity by remember(project.id, project.frameGranularity) { mutableFloatStateOf(project.frameGranularity.toFloat()) }

    fun persistDraft() {
        onSaveProject(
            project.copy(
                title = title.ifBlank { "Untitled Production" },
                genre = genre.ifBlank { "Drama" },
                creativeDirection = direction,
                visualStyle = style,
                aspectRatio = aspect,
                targetDurationSec = duration.roundToInt().coerceIn(15, 300),
                frameGranularity = granularity.roundToInt().coerceIn(1, 8)
            )
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Quick Sample Concepts", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            WALKTHROUGH_SAMPLE_CONCEPTS.forEach { sample ->
                FilterChip(
                    selected = conceptInput.trim() == sample.concept.trim(),
                    onClick = { onApplySample(sample) },
                    label = { Text(sample.label) },
                    modifier = Modifier.testTag("walkthrough_sample_${sample.id}")
                )
            }
        }

        OutlinedTextField(
            value = conceptInput,
            onValueChange = onConceptChange,
            label = { Text("Story Concept / Logline") },
            placeholder = { Text("Describe the premise, characters, setting, and central conflict...") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("walkthrough_concept_input")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.weight(1.2f)
            )
            OutlinedTextField(
                value = genre,
                onValueChange = { genre = it },
                label = { Text("Genre") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = direction,
            onValueChange = { direction = it },
            label = { Text("Visual & Camera Direction") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Text("Visual Style", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            VisualStyle.entries.forEach { option ->
                FilterChip(
                    selected = style == option,
                    onClick = {
                        style = option
                        onSaveProject(project.copy(visualStyle = option))
                    },
                    label = { Text(option.displayName) }
                )
            }
        }

        Text("Aspect Ratio", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AspectRatioOption.entries.take(4).forEach { option ->
                FilterChip(
                    selected = aspect == option,
                    onClick = {
                        aspect = option
                        onSaveProject(project.copy(aspectRatio = option))
                    },
                    label = { Text(option.label) }
                )
            }
        }

        Text("Target Duration: ${duration.roundToInt()}s • Shots/Scene: ${granularity.roundToInt()}", style = MaterialTheme.typography.labelMedium)
        Slider(value = duration, onValueChange = { duration = it }, valueRange = 15f..180f)
        Slider(value = granularity, onValueChange = { granularity = it }, valueRange = 1f..6f, steps = 4)

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Storyboard Visuals Engine", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                val options = imageCapabilities.filter { it.category == ProviderCategory.IMAGE_GENERATION }
                if (options.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        options.filter { it.isConfigured }.forEach { cap ->
                            val shortName = when (cap.id) {
                                LocalPreVizSlateProvider.PROVIDER_ID -> "On-Device Pre-Viz (\$0 Free)"
                                "firebase_gemini_nano_banana" -> "Gemini Nano Banana (Blaze)"
                                "firebase_gemini_pro_image" -> "Gemini 3 Pro (Blaze)"
                                else -> "Custom HTTP Image"
                            }
                            FilterChip(
                                selected = selectedImageProviderId == cap.id,
                                onClick = { onSelectImageProvider(cap.id) },
                                label = { Text(shortName) },
                                modifier = Modifier.testTag("walkthrough_img_engine_${cap.id}")
                            )
                        }
                    }
                } else {
                    Text(
                        text = "On-Device Pre-Viz Slate (\$0 Free) active out of the box",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Spacer(Modifier.height(2.dp))
                Text("Live Pipeline Options", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                ConfigToggleRow("Generate Cast & Set References", config.generateCastAndLocationRefs) { checked ->
                    onUpdateConfig { it.copy(generateCastAndLocationRefs = checked) }
                }
                ConfigToggleRow("Shoot Storyboard Photographs", config.generateShotPhotos) { checked ->
                    onUpdateConfig { it.copy(generateShotPhotos = checked) }
                }
                if (config.generateShotPhotos) {
                    ConfigToggleRow("Cap Auto-Run at First 4 Key Shots", config.limitShotPhotosToFour) { checked ->
                        onUpdateConfig { it.copy(limitShotPhotosToFour = checked) }
                    }
                }
                ConfigToggleRow("Synthesize TTS Narration Audio", config.generateNarrationAudio) { checked ->
                    onUpdateConfig { it.copy(generateNarrationAudio = checked) }
                }
                ConfigToggleRow("Render Media3 Motion Animatics", config.generateMotionClips) { checked ->
                    onUpdateConfig { it.copy(generateMotionClips = checked) }
                }
                ConfigToggleRow("Compile Master MP4 & Export Pack", config.compileMasterMp4 && config.exportPdf) { checked ->
                    onUpdateConfig {
                        it.copy(
                            compileMasterMp4 = checked,
                            exportPdf = checked,
                            exportImageSequenceZip = checked,
                            exportProjectArchiveZip = checked
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = {
                persistDraft()
                onValidateStage()
            },
            enabled = !isRunning,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("walkthrough_save_spec_button")
        ) {
            Icon(Icons.Default.Save, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Save Production Spec")
        }
    }
}

@Composable
private fun ConfigToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StoryExpansionStageBody(
    project: StoryProject,
    isRunning: Boolean,
    onSaveProject: (StoryProject) -> Unit,
    onRunExpansion: () -> Unit,
    onOpenStoryEditor: () -> Unit
) {
    var scriptText by remember(project.id) { mutableStateOf(project.rawStoryText) }
    LaunchedEffect(project.rawStoryText) {
        if (project.rawStoryText != scriptText) scriptText = project.rawStoryText
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = scriptText,
            onValueChange = { scriptText = it },
            label = { Text("Screenplay / Story Script") },
            placeholder = { Text("Tap Expand Screenplay to generate formatted scenes from your concept, or write directly here...") },
            minLines = 6,
            maxLines = 12,
            modifier = Modifier.fillMaxWidth().testTag("walkthrough_script_preview")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (scriptText != project.rawStoryText) onSaveProject(project.copy(rawStoryText = scriptText))
                    onRunExpansion()
                },
                enabled = !isRunning,
                modifier = Modifier.weight(1f).height(48.dp).testTag("walkthrough_run_expand_button")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (project.rawStoryText.isBlank()) "Expand Script" else "Re-Expand")
            }
            OutlinedButton(
                onClick = {
                    if (scriptText != project.rawStoryText) onSaveProject(project.copy(rawStoryText = scriptText))
                    onOpenStoryEditor()
                },
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Story Tab")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BreakdownStageBody(
    bundle: ProjectBundle,
    suggestions: List<DirectorSuggestion>,
    isRunning: Boolean,
    onRunBreakdown: () -> Unit,
    onOpenBoard: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (bundle.project.synopsis.isNotBlank()) {
            Text(bundle.project.synopsis, style = MaterialTheme.typography.bodySmall)
        }
        bundle.project.analysis?.let { analysis ->
            if (analysis.timelineChronology.isNotBlank()) {
                Text("Chronology: ${analysis.timelineChronology}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            }
        }
        if (bundle.characters.isNotEmpty() || bundle.locations.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                bundle.characters.forEach { c ->
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small) {
                        Text(c.name, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                }
                bundle.locations.forEach { l ->
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
                        Text(l.name, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                }
            }
        }
        if (suggestions.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Director Continuity Audit (${suggestions.size} notes)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    suggestions.take(2).forEach { s ->
                        Text("• ${s.title}: ${s.description}", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onRunBreakdown,
                enabled = !isRunning,
                modifier = Modifier.weight(1f).height(48.dp).testTag("walkthrough_run_breakdown_button")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (bundle.frames.isEmpty()) "Analyze & Shot List" else "Re-Analyze")
            }
            OutlinedButton(onClick = onOpenBoard, modifier = Modifier.height(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Board Tab")
            }
        }
    }
}

@Composable
private fun CastAndWorldStageBody(
    bundle: ProjectBundle,
    isRunning: Boolean,
    onGenerateRefs: () -> Unit,
    onOpenCast: () -> Unit,
    onUploadCharacterPhoto: (CharacterProfile) -> Unit,
    onUploadLocationPhoto: (LocationProfile) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (bundle.characters.isNotEmpty() || bundle.locations.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(bundle.characters, key = { "c_${it.id}" }) { c ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh), modifier = Modifier.width(142.dp)) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LocalMediaImage(filePath = c.canonicalReferencePath, contentDescription = c.name, aspectRatio = 3f / 4f)
                            Text(c.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Character", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            OutlinedButton(
                                onClick = { onUploadCharacterPhoto(c) },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Photo")
                            }
                        }
                    }
                }
                items(bundle.locations, key = { "l_${it.id}" }) { l ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh), modifier = Modifier.width(164.dp)) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LocalMediaImage(filePath = l.referenceImagePath, contentDescription = l.name, aspectRatio = 16f / 9f)
                            Text(l.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Location Plate", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            OutlinedButton(
                                onClick = { onUploadLocationPhoto(l) },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Photo")
                            }
                        }
                    }
                }
            }
        } else {
            Text("Run Narrative Breakdown first to extract characters and locations.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onGenerateRefs,
                enabled = !isRunning && (bundle.characters.isNotEmpty() || bundle.locations.isNotEmpty()),
                modifier = Modifier.weight(1f).height(48.dp).testTag("walkthrough_run_refs_button")
            ) {
                Text("Generate Refs")
            }
            OutlinedButton(onClick = onOpenCast, modifier = Modifier.height(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Cast Tab")
            }
        }
    }
}

@Composable
private fun FramePhotographyStageBody(
    bundle: ProjectBundle,
    isRunning: Boolean,
    onRunPhotos: () -> Unit,
    onOpenBoard: () -> Unit,
    onUploadFramePhoto: (StoryboardFrame) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (bundle.frames.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(bundle.frames, key = { it.id }) { frame ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh), modifier = Modifier.width(172.dp)) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LocalMediaImage(
                                filePath = frame.approvedImagePath ?: frame.candidateImagePaths.firstOrNull(),
                                contentDescription = frame.shotTitle,
                                aspectRatio = frame.aspectRatio.ratioFloat
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Shot ${frame.frameNumber}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                GenerationStatusBadge(frame.imageStatus, frame.imageApproved, frame.videoClipPath != null)
                            }
                            Text(frame.shotTitle, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            OutlinedButton(
                                onClick = { onUploadFramePhoto(frame) },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Device Photo")
                            }
                        }
                    }
                }
            }
        } else {
            Text("No storyboard frames yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onRunPhotos,
                enabled = !isRunning && bundle.frames.isNotEmpty(),
                modifier = Modifier.weight(1f).height(48.dp).testTag("walkthrough_run_photos_button")
            ) {
                Text("Shoot Frames")
            }
            OutlinedButton(onClick = onOpenBoard, modifier = Modifier.height(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Board Tab")
            }
        }
    }
}

@Composable
private fun AudioAndMotionStageBody(
    bundle: ProjectBundle,
    isRunning: Boolean,
    onRunAudioAndMotion: () -> Unit,
    onOpenTimeline: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val framesWithAudio = bundle.frames.filter { !it.audioPath.isNullOrBlank() && File(it.audioPath).exists() }
        val videoCount = bundle.frames.count { !it.videoClipPath.isNullOrBlank() && File(it.videoClipPath).exists() }
        Text(
            text = "${framesWithAudio.size}/${bundle.frames.size} TTS cues • $videoCount/${bundle.frames.size} Media3 motion clips",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        framesWithAudio.take(3).forEach { frame ->
            AudioPlaybackBar(audioPath = frame.audioPath, label = "Shot ${frame.frameNumber}: ${frame.shotTitle}")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onRunAudioAndMotion,
                enabled = !isRunning && bundle.frames.isNotEmpty(),
                modifier = Modifier.weight(1f).height(48.dp).testTag("walkthrough_run_audio_motion_button")
            ) {
                Text("Render Audio & Motion")
            }
            OutlinedButton(onClick = onOpenTimeline, modifier = Modifier.height(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Timeline")
            }
        }
    }
}

@Composable
private fun TimelineCompilationStageBody(
    bundle: ProjectBundle,
    isRunning: Boolean,
    onCompileMp4: () -> Unit,
    onOpenTimeline: () -> Unit
) {
    val compiled = bundle.exportHistory.firstOrNull { it.format == ExportFormat.COMPILED_MP4 && File(it.filePath).exists() }
    val playlist = remember(bundle.timelineClips) { bundle.timelineClips.filter { it.isVideoClip }.map { it.mediaPath } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ExoVideoPlayerBox(
            videoPath = compiled?.filePath ?: playlist.firstOrNull(),
            playlistPaths = if (compiled != null) emptyList() else playlist
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onCompileMp4,
                enabled = !isRunning && bundle.timelineClips.isNotEmpty(),
                modifier = Modifier.weight(1f).height(48.dp).testTag("walkthrough_compile_mp4_button")
            ) {
                Text(if (compiled == null) "Compile Master MP4" else "Re-Compile MP4")
            }
            OutlinedButton(onClick = onOpenTimeline, modifier = Modifier.height(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Timeline")
            }
        }
    }
}

@Composable
private fun FinalExportStageBody(
    bundle: ProjectBundle,
    isRunning: Boolean,
    onRunExport: () -> Unit,
    onOpenExportCenter: () -> Unit,
    onSaveExportAs: (ExportRecord) -> Unit,
    onShareExport: (ExportRecord) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val validExports = bundle.exportHistory.filter { File(it.filePath).exists() }
        if (validExports.isEmpty()) {
            Text(
                text = "Package your Storyboard PDF, Image Sequence ZIP, and full portable StoryForge Archive.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            validExports.forEach { record ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(record.format.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(record.fileName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${(record.fileSizeBytes / 1024).coerceAtLeast(1)} KB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onSaveExportAs(record) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Download, contentDescription = "Save export")
                        }
                        IconButton(onClick = { onShareExport(record) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Share, contentDescription = "Share export")
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onRunExport,
                enabled = !isRunning,
                modifier = Modifier.weight(1f).height(48.dp).testTag("walkthrough_run_export_button")
            ) {
                Text("Package Exports")
            }
            OutlinedButton(onClick = onOpenExportCenter, modifier = Modifier.height(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Export Tab")
            }
        }
    }
}
