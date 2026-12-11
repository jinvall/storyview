package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.PromptBuilder
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CameraAngle
import com.example.domain.model.CameraMovement
import com.example.domain.model.GenerationStatus
import com.example.domain.model.ImageResolutionOption
import com.example.domain.model.ShotType
import com.example.domain.model.VisualStyle
import com.example.ui.StudioViewModel
import com.example.ui.components.AudioPlaybackBar
import com.example.ui.components.ConfirmOverwriteDialog
import com.example.ui.components.CostWarningDialog
import com.example.ui.components.ExoVideoPlayerBox
import com.example.ui.components.GenerationStatusBadge
import com.example.ui.components.LocalMediaImage
import com.example.ui.components.StudioActionBanner
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SceneFrameEditorScreen(
    frameId: String,
    viewModel: StudioViewModel
) {
    val bundle by viewModel.bundle.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()

    val currentBundle = bundle ?: return
    val frame = currentBundle.frames.firstOrNull { it.id == frameId } ?: return
    val scene = currentBundle.scenes.firstOrNull { it.id == frame.sceneId }
    val chars = currentBundle.characters.filter { it.id in frame.characterIds }
    val loc = currentBundle.locations.firstOrNull { it.id == frame.locationId }

    var shotTitle by remember(frame.id) { mutableStateOf(frame.shotTitle) }
    var shotDesc by remember(frame.id) { mutableStateOf(frame.shotDescription) }
    var actionDesc by remember(frame.id) { mutableStateOf(frame.actionDescription) }
    var dialogue by remember(frame.id) { mutableStateOf(frame.dialogueOrNarration) }
    var lighting by remember(frame.id) { mutableStateOf(frame.lighting) }
    var composition by remember(frame.id) { mutableStateOf(frame.composition) }
    var soundCue by remember(frame.id) { mutableStateOf(frame.soundCue) }
    var shotType by remember(frame.id) { mutableStateOf(frame.shotType) }
    var cameraAngle by remember(frame.id) { mutableStateOf(frame.cameraAngle) }
    var cameraMovement by remember(frame.id) { mutableStateOf(frame.cameraMovement) }
    var visualStyle by remember(frame.id) { mutableStateOf(frame.visualStyle) }
    var aspectRatio by remember(frame.id) { mutableStateOf(frame.aspectRatio) }
    var durationSec by remember(frame.id) { mutableFloatStateOf(frame.durationSec.toFloat()) }
    var imagePrompt by remember(frame.id) {
        mutableStateOf(
            frame.imagePrompt.ifBlank {
                PromptBuilder.buildImagePrompt(currentBundle.project, frame, scene, chars, loc)
            }
        )
    }
    var videoPrompt by remember(frame.id) {
        mutableStateOf(
            frame.videoPrompt.ifBlank {
                PromptBuilder.buildVideoPrompt(currentBundle.project, frame, scene, chars, loc)
            }
        )
    }

    LaunchedEffect(frame.imagePrompt, frame.videoPrompt) {
        if (frame.imagePrompt.isNotBlank()) imagePrompt = frame.imagePrompt
        if (frame.videoPrompt.isNotBlank()) videoPrompt = frame.videoPrompt
    }

    var resolution by remember { mutableStateOf(ImageResolutionOption.RES_1K) }
    var useReferences by remember { mutableStateOf(true) }
    var motionIntensity by remember { mutableFloatStateOf(0.55f) }
    var characterMotion by remember { mutableStateOf("") }
    var environmentMotion by remember { mutableStateOf("") }
    var selectedVideoProviderId by remember(settings.selectedVideoProviderId) {
        mutableStateOf(settings.selectedVideoProviderId)
    }

    var pendingCandidateApproval by remember { mutableStateOf<String?>(null) }
    var showPhotoCostDialog by remember { mutableStateOf(false) }

    val refPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachReferencePhotoToFrame(frame, uri)
        }
    }

    fun editedFrame() = frame.copy(
        shotTitle = shotTitle.ifBlank { "Shot ${frame.frameNumber}" },
        shotDescription = shotDesc,
        actionDescription = actionDesc,
        dialogueOrNarration = dialogue,
        lighting = lighting,
        composition = composition,
        soundCue = soundCue,
        shotType = shotType,
        cameraAngle = cameraAngle,
        cameraMovement = cameraMovement,
        visualStyle = visualStyle,
        aspectRatio = aspectRatio,
        durationSec = durationSec.roundToInt().coerceIn(2, 30),
        imagePrompt = imagePrompt,
        videoPrompt = videoPrompt
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            StudioActionBanner(state = actionState, onDismiss = viewModel::clearActionState)
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Frame ${frame.frameNumber} • ${scene?.title ?: "Scene"}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                GenerationStatusBadge(frame.imageStatus, frame.imageApproved, frame.videoClipPath != null)
            }
        }

        // Primary Frame Preview & Candidate Gallery
        item {
            LocalMediaImage(
                filePath = frame.approvedImagePath ?: frame.candidateImagePaths.firstOrNull(),
                contentDescription = frame.shotTitle,
                aspectRatio = aspectRatio.ratioFloat
            )
            if (frame.candidateImagePaths.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("Generated & Uploaded Candidates (tap to approve)", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(frame.candidateImagePaths) { path ->
                        val isPrimary = path == frame.approvedImagePath
                        LocalMediaImage(
                            filePath = path,
                            contentDescription = "Candidate frame",
                            aspectRatio = 16f / 9f,
                            modifier = Modifier
                                .width(120.dp)
                                .border(
                                    width = if (isPrimary) 2.dp else 0.dp,
                                    color = if (isPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = MaterialTheme.shapes.medium
                                )
                                .clickable {
                                    if (frame.imageApproved && frame.approvedImagePath != null && frame.approvedImagePath != path) {
                                        pendingCandidateApproval = path
                                    } else {
                                        viewModel.approveFrameCandidate(editedFrame(), path)
                                    }
                                }
                        )
                    }
                }
            }
        }

        // Photo Generation Controls
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Photo Generation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Character & Location Conditioning", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "Passes ${chars.count { it.canonicalReferencePath != null }} char & ${if (loc?.referenceImagePath != null) 1 else 0} location ref(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = useReferences, onCheckedChange = { useReferences = it })
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ImageResolutionOption.entries.forEach { res ->
                            FilterChip(
                                selected = resolution == res,
                                onClick = { resolution = res },
                                label = { Text(res.label) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val updated = editedFrame()
                                viewModel.saveFrame(updated)
                                if (settings.warnOnPaidGeneration) showPhotoCostDialog = true
                                else viewModel.generateFramePhoto(updated, resolution, useReferences)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("frame_generate_photo_button")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (frame.imageApproved) "Generate Alternative" else "Generate Photo")
                        }
                        OutlinedButton(
                            onClick = {
                                refPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("frame_upload_ref_button")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Upload Ref")
                        }
                    }

                    if (frame.approvedImagePath != null && !frame.imageApproved) {
                        OutlinedButton(
                            onClick = { viewModel.approveFrameCandidate(editedFrame(), frame.approvedImagePath) },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("approve_frame_photo_button")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Approve Current Photograph")
                        }
                    }
                }
            }
        }

        // Video Generation Controls
        item {
            val videoCaps = capabilities.filter { it.category == com.example.ai.ProviderCategory.VIDEO_GENERATION }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Video Clip Generation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

                    ExoVideoPlayerBox(videoPath = frame.videoClipPath)

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        videoCaps.forEach { cap ->
                            FilterChip(
                                selected = selectedVideoProviderId == cap.id,
                                onClick = { selectedVideoProviderId = cap.id },
                                label = {
                                    Text(if (cap.isConfigured) cap.displayName else "${cap.displayName} (Needs Key)")
                                }
                            )
                        }
                    }

                    Text("Motion Intensity: ${(motionIntensity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(value = motionIntensity, onValueChange = { motionIntensity = it }, valueRange = 0.1f..1.0f)

                    OutlinedTextField(
                        value = characterMotion,
                        onValueChange = { characterMotion = it },
                        label = { Text("Character Movement") },
                        placeholder = { Text("e.g. Slowly turns head toward doorway") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = environmentMotion,
                        onValueChange = { environmentMotion = it },
                        label = { Text("Environment Movement") },
                        placeholder = { Text("e.g. Rain streaks, drifting neon steam") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val updated = editedFrame()
                                viewModel.saveFrame(updated)
                                viewModel.generateFrameVideo(
                                    frame = updated,
                                    providerIdOverride = selectedVideoProviderId,
                                    durationSec = durationSec.roundToInt(),
                                    motionIntensity = motionIntensity,
                                    characterMotion = characterMotion,
                                    environmentMotion = environmentMotion
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("frame_generate_video_button")
                        ) {
                            Icon(Icons.Default.Movie, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Generate Video")
                        }
                        if (frame.videoStatus == GenerationStatus.PROCESSING || frame.videoStatus == GenerationStatus.QUEUED) {
                            OutlinedButton(
                                onClick = { viewModel.cancelVideoGeneration(frame) },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null)
                                Text("Cancel")
                            }
                        }
                    }
                }
            }
        }

        // Audio / TTS Narration Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Narration & Dialogue Audio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    AudioPlaybackBar(audioPath = frame.audioPath, label = "Frame ${frame.frameNumber} Narration")
                    OutlinedButton(
                        onClick = { viewModel.synthesizeFrameNarration(editedFrame(), dialogue.ifBlank { shotDesc }) },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("synthesize_audio_button")
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Synthesize Studio Narration (WAV)")
                    }
                }
            }
        }

        // Shot Details & Prompts
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Shot Specification & Prompts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(value = shotTitle, onValueChange = { shotTitle = it }, label = { Text("Shot Title") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = shotDesc, onValueChange = { shotDesc = it }, label = { Text("Visual Shot Description") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = actionDesc, onValueChange = { actionDesc = it }, label = { Text("Character Action") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dialogue, onValueChange = { dialogue = it }, label = { Text("Dialogue / Narration") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = lighting, onValueChange = { lighting = it }, label = { Text("Lighting") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = composition, onValueChange = { composition = it }, label = { Text("Composition") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = soundCue, onValueChange = { soundCue = it }, label = { Text("Ambient & SFX Suggestion") }, modifier = Modifier.fillMaxWidth())

                    Text("Shot Type", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ShotType.entries.forEach { st ->
                            FilterChip(selected = shotType == st, onClick = { shotType = st }, label = { Text(st.label) })
                        }
                    }

                    Text("Camera Angle", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CameraAngle.entries.forEach { ca ->
                            FilterChip(selected = cameraAngle == ca, onClick = { cameraAngle = ca }, label = { Text(ca.label) })
                        }
                    }

                    Text("Camera Movement", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CameraMovement.entries.forEach { cm ->
                            FilterChip(selected = cameraMovement == cm, onClick = { cameraMovement = cm }, label = { Text(cm.label) })
                        }
                    }

                    Text("Style Override", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VisualStyle.entries.forEach { vs ->
                            FilterChip(selected = visualStyle == vs, onClick = { visualStyle = vs }, label = { Text(vs.displayName) })
                        }
                    }

                    Text("Aspect Ratio", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AspectRatioOption.entries.forEach { ar ->
                            FilterChip(selected = aspectRatio == ar, onClick = { aspectRatio = ar }, label = { Text(ar.label) })
                        }
                    }

                    Text("Shot Duration: ${durationSec.roundToInt()}s", style = MaterialTheme.typography.labelLarge)
                    Slider(value = durationSec, onValueChange = { durationSec = it }, valueRange = 2f..20f)

                    OutlinedTextField(
                        value = imagePrompt,
                        onValueChange = { imagePrompt = it },
                        label = { Text("Image Generation Prompt (Editable)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = videoPrompt,
                        onValueChange = { videoPrompt = it },
                        label = { Text("Video Generation Prompt (Editable)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.refinePromptsWithDirector(editedFrame()) },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Director Refine")
                        }
                        Button(
                            onClick = { viewModel.saveFrame(editedFrame()) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("save_frame_changes_button")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Save Shot")
                        }
                    }
                }
            }
        }
    }

    pendingCandidateApproval?.let { candidatePath ->
        ConfirmOverwriteDialog(
            frameNumber = frame.frameNumber,
            onConfirm = {
                viewModel.approveFrameCandidate(editedFrame(), candidatePath)
                pendingCandidateApproval = null
            },
            onDismiss = { pendingCandidateApproval = null }
        )
    }

    if (showPhotoCostDialog) {
        val cap = capabilities.firstOrNull { it.id == settings.selectedImageProviderId }
        CostWarningDialog(
            title = "Generate Frame Photograph",
            providerName = cap?.displayName ?: settings.selectedImageProviderId,
            estimatedUsd = cap?.estimatedCostPerUnitUsd ?: 0.03,
            itemCount = 1,
            onConfirm = {
                showPhotoCostDialog = false
                viewModel.generateFramePhoto(editedFrame(), resolution, useReferences)
            },
            onDismiss = { showPhotoCostDialog = false }
        )
    }
}
