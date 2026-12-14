package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.VisualStyle
import com.example.ui.StudioActionState
import com.example.ui.StudioViewModel
import com.example.ui.components.StudioActionBanner
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoryEditorScreen(
    viewModel: StudioViewModel,
    onStoryboardReady: () -> Unit,
    onOpenWalkthrough: () -> Unit = {}
) {
    val context = LocalContext.current
    val bundle by viewModel.bundle.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val project = bundle?.project ?: return

    var title by remember(project.id) { mutableStateOf(project.title) }
    var rawStory by remember(project.id) { mutableStateOf(project.rawStoryText) }
    var creativeDirection by remember(project.id) { mutableStateOf(project.creativeDirection) }
    var genre by remember(project.id) { mutableStateOf(project.genre) }
    var audience by remember(project.id) { mutableStateOf(project.audience) }
    var visualStyle by remember(project.id) { mutableStateOf(project.visualStyle) }
    var aspectRatio by remember(project.id) { mutableStateOf(project.aspectRatio) }
    var durationSec by remember(project.id) { mutableFloatStateOf(project.targetDurationSec.toFloat()) }
    var granularity by remember(project.id) { mutableFloatStateOf(project.frameGranularity.toFloat()) }

    LaunchedEffect(project.rawStoryText) {
        if (project.rawStoryText.isNotBlank() && project.rawStoryText != rawStory) {
            rawStory = project.rawStoryText
        }
    }

    var showExpandDialog by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importStoryIntoProject(context, uri)
        }
    }

    fun currentEditedProject() = project.copy(
        title = title.ifBlank { "Untitled Production" },
        rawStoryText = rawStory,
        creativeDirection = creativeDirection,
        genre = genre,
        audience = audience,
        visualStyle = visualStyle,
        aspectRatio = aspectRatio,
        targetDurationSec = durationSec.roundToInt().coerceIn(15, 600),
        frameGranularity = granularity.roundToInt().coerceIn(1, 10)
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        viewModel.updateProject(currentEditedProject())
                        onOpenWalkthrough()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("story_open_walkthrough_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Live Walkthrough (Concept -> Export)")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showExpandDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("expand_concept_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Expand Concept")
                    }
                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(arrayOf("text/plain", "application/pdf", "*/*"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("import_into_editor_button")
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Import File")
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Production Title") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("story_title_input")
            )
        }

        item {
            OutlinedTextField(
                value = rawStory,
                onValueChange = { rawStory = it },
                label = { Text("Story, Screenplay, or Scene Script") },
                placeholder = { Text("Paste or write your story, screenplay (Fountain/FDX/plain text), or narrative beats...") },
                minLines = 9,
                maxLines = 18,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("story_body_input")
            )
        }

        item {
            OutlinedTextField(
                value = creativeDirection,
                onValueChange = { creativeDirection = it },
                label = { Text("Creative Direction & Cinematography Notes") },
                placeholder = { Text("e.g. Anamorphic 35mm, moody tungsten lighting, slow tracking shots") },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("creative_direction_input")
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = genre,
                    onValueChange = { genre = it },
                    label = { Text("Genre") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = audience,
                    onValueChange = { audience = it },
                    label = { Text("Target Audience") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Visual Style",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        VisualStyle.entries.forEach { style ->
                            FilterChip(
                                selected = visualStyle == style,
                                onClick = { visualStyle = style },
                                label = { Text(style.displayName) }
                            )
                        }
                    }

                    Text(
                        text = "Aspect Ratio",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AspectRatioOption.entries.forEach { ratio ->
                            FilterChip(
                                selected = aspectRatio == ratio,
                                onClick = { aspectRatio = ratio },
                                label = { Text(ratio.label) }
                            )
                        }
                    }

                    Text(
                        text = "Target Duration: ${durationSec.roundToInt()} sec",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = durationSec,
                        onValueChange = { durationSec = it },
                        valueRange = 15f..300f
                    )

                    Text(
                        text = "Frames Per Scene (Granularity): ${granularity.roundToInt()}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = granularity,
                        onValueChange = { granularity = it },
                        valueRange = 1f..8f,
                        steps = 6
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { viewModel.updateProject(currentEditedProject()) },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("save_story_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Save Draft")
                }
                Button(
                    onClick = {
                        viewModel.analyzeAndGenerateStoryboard(currentEditedProject())
                        onStoryboardReady()
                    },
                    enabled = actionState !is StudioActionState.Working,
                    modifier = Modifier
                        .weight(1.5f)
                        .height(52.dp)
                        .testTag("analyze_generate_storyboard_button")
                ) {
                    Icon(Icons.Default.MovieCreation, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Analyze & Storyboard")
                }
            }
        }

        project.analysis?.let { analysis ->
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Extracted Narrative Analysis",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        if (project.synopsis.isNotBlank()) {
                            Text("Synopsis: ${project.synopsis}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (analysis.timelineChronology.isNotBlank()) {
                            Text("Chronology: ${analysis.timelineChronology}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (analysis.majorPlotEvents.isNotEmpty()) {
                            Text(
                                text = "Plot Events: ${analysis.majorPlotEvents.joinToString(" -> ")}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (analysis.keyProps.isNotEmpty()) {
                            Text(
                                text = "Key Props: ${analysis.keyProps.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (analysis.visualContinuityNotes.isNotBlank()) {
                            Text(
                                text = "Continuity: ${analysis.visualContinuityNotes}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showExpandDialog) {
        var concept by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showExpandDialog = false },
            title = { Text("Expand Concept Into Story") },
            text = {
                OutlinedTextField(
                    value = concept,
                    onValueChange = { concept = it },
                    label = { Text("One-line logline or concept") },
                    placeholder = { Text("e.g. Two rival clockmakers discover a lantern that freezes storm clouds") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("concept_expand_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExpandDialog = false
                        viewModel.updateProject(currentEditedProject())
                        viewModel.expandConcept(concept)
                    },
                    modifier = Modifier.testTag("confirm_expand_concept_button")
                ) {
                    Text("Expand")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExpandDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
