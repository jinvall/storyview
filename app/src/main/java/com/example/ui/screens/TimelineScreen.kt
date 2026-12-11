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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MovieCreation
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.domain.model.TimelineClip
import com.example.domain.model.TransitionType
import com.example.ui.StudioViewModel
import com.example.ui.components.AudioPlaybackBar
import com.example.ui.components.ExoVideoPlayerBox
import com.example.ui.components.LocalMediaImage
import com.example.ui.components.ReorderControls
import com.example.ui.components.StudioActionBanner
import kotlin.math.roundToInt

@Composable
fun TimelineScreen(viewModel: StudioViewModel) {
    val bundle by viewModel.bundle.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val currentBundle = bundle ?: return

    val playableVideoPlaylist = remember(currentBundle.timelineClips) {
        currentBundle.timelineClips.filter { it.isVideoClip }.map { it.mediaPath }
    }
    val totalDurationSec = remember(currentBundle.timelineClips) {
        (currentBundle.timelineClips.sumOf { it.durationMs } / 1000L).toInt()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            StudioActionBanner(state = actionState, onDismiss = viewModel::clearActionState)
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sequence Preview", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${currentBundle.timelineClips.size} shots • ${totalDurationSec}s",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    ExoVideoPlayerBox(
                        videoPath = playableVideoPlaylist.firstOrNull(),
                        playlistPaths = playableVideoPlaylist
                    )
                    Button(
                        onClick = { viewModel.compileTimelineMp4() },
                        enabled = currentBundle.timelineClips.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("compile_mp4_button")
                    ) {
                        Icon(Icons.Default.MovieCreation, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Compile Sequence MP4 (Media3)")
                    }
                }
            }
        }

        item {
            Text(
                text = "Timeline Clips & Transitions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (currentBundle.timelineClips.isEmpty()) {
            item {
                Text(
                    text = "Generate storyboard scenes first to populate your sequence timeline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            itemsIndexed(currentBundle.timelineClips, key = { _, c -> c.id }) { idx, clip ->
                val matchingFrame = currentBundle.frames.firstOrNull { it.id == clip.frameId }
                TimelineClipCard(
                    clip = clip,
                    canMoveUp = idx > 0,
                    canMoveDown = idx < currentBundle.timelineClips.lastIndex,
                    onMoveUp = { viewModel.moveTimelineClip(idx, idx - 1) },
                    onMoveDown = { viewModel.moveTimelineClip(idx, idx + 1) },
                    onSaveClip = viewModel::updateTimelineClip,
                    onSynthesizeAudio = {
                        if (matchingFrame != null) {
                            viewModel.synthesizeFrameNarration(matchingFrame, clip.captionText.ifBlank { matchingFrame.dialogueOrNarration })
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimelineClipCard(
    clip: TimelineClip,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onSaveClip: (TimelineClip) -> Unit,
    onSynthesizeAudio: () -> Unit
) {
    var caption by remember(clip.id, clip.captionText) { mutableStateOf(clip.captionText) }
    var durationSec by remember(clip.id, clip.durationMs) { mutableFloatStateOf((clip.durationMs / 1000f).coerceIn(2f, 20f)) }
    var transition by remember(clip.id, clip.transitionType) { mutableStateOf(clip.transitionType) }
    var showEditor by remember(clip.id) { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LocalMediaImage(
                    filePath = if (!clip.isVideoClip) clip.mediaPath else null,
                    contentDescription = clip.title,
                    aspectRatio = 16f / 9f,
                    modifier = Modifier.width(100.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${clip.orderIndex + 1}. ${clip.title}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${(clip.durationMs / 1000)}s • ${clip.transitionType.label} • ${if (clip.isVideoClip) "MP4" else "Still"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                ReorderControls(
                    canMoveUp = canMoveUp,
                    canMoveDown = canMoveDown,
                    onMoveUp = onMoveUp,
                    onMoveDown = onMoveDown,
                    testTagPrefix = "timeline_clip_${clip.orderIndex}"
                )
            }

            AudioPlaybackBar(audioPath = clip.narrationPath, label = "${clip.title} Audio")

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showEditor = !showEditor },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text(if (showEditor) "Collapse" else "Edit Timing & Caption")
                }
                OutlinedButton(
                    onClick = onSynthesizeAudio,
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("TTS")
                }
            }

            if (showEditor) {
                Text("Duration: ${durationSec.roundToInt()}s", style = MaterialTheme.typography.labelMedium)
                Slider(value = durationSec, onValueChange = { durationSec = it }, valueRange = 2f..20f)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TransitionType.entries.forEach { t ->
                        FilterChip(
                            selected = transition == t,
                            onClick = { transition = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    label = { Text("Subtitle / Narration Cue") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onSaveClip(
                            clip.copy(
                                durationMs = durationSec.roundToInt() * 1000L,
                                transitionType = transition,
                                captionText = caption
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Save Clip Settings")
                }
            }
        }
    }
}
