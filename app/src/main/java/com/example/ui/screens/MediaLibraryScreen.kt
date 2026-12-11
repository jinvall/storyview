package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.MediaAssetType
import com.example.ui.StudioViewModel
import com.example.ui.components.AudioPlaybackBar
import com.example.ui.components.ExoVideoPlayerBox
import com.example.ui.components.LocalMediaImage

@Composable
fun MediaLibraryScreen(viewModel: StudioViewModel) {
    val bundle by viewModel.bundle.collectAsStateWithLifecycle()
    val currentBundle = bundle ?: return

    var filterType by remember { mutableStateOf<MediaAssetType?>(null) }
    var visibleLimit by remember { mutableIntStateOf(24) }

    val filtered = remember(currentBundle.mediaAssets, filterType) {
        val list = if (filterType == null) currentBundle.mediaAssets
        else currentBundle.mediaAssets.filter { it.assetType == filterType }
        list
    }
    val paged = remember(filtered, visibleLimit) { filtered.take(visibleLimit) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Media Library (${filtered.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = filterType == null,
                        onClick = { filterType = null; visibleLimit = 24 },
                        label = { Text("All") },
                        modifier = Modifier.testTag("media_filter_all")
                    )
                }
                items(MediaAssetType.entries) { type ->
                    FilterChip(
                        selected = filterType == type,
                        onClick = { filterType = type; visibleLimit = 24 },
                        label = { Text(type.name) },
                        modifier = Modifier.testTag("media_filter_${type.name.lowercase()}")
                    )
                }
            }
        }

        if (paged.isEmpty()) {
            item {
                Text(
                    text = "No generated or uploaded media assets match this filter yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(paged, key = { it.id }) { asset ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "${asset.assetType.name} • ${asset.providerId}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = listOf(asset.aspectRatio, asset.resolution).filter { it.isNotBlank() }.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        when (asset.assetType) {
                            MediaAssetType.PHOTO, MediaAssetType.REFERENCE -> {
                                LocalMediaImage(
                                    filePath = asset.filePath,
                                    contentDescription = asset.promptUsed,
                                    aspectRatio = 16f / 9f
                                )
                            }
                            MediaAssetType.VIDEO -> ExoVideoPlayerBox(videoPath = asset.filePath)
                            MediaAssetType.AUDIO -> AudioPlaybackBar(audioPath = asset.filePath, label = asset.promptUsed.ifBlank { "Studio Audio" })
                        }
                        if (asset.promptUsed.isNotBlank()) {
                            Text(
                                text = asset.promptUsed,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (filtered.size > paged.size) {
            item {
                OutlinedButton(
                    onClick = { visibleLimit += 24 },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Load More (${filtered.size - paged.size} remaining)")
                }
            }
        }
    }
}
