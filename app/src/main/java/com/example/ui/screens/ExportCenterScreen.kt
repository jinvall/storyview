package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.ExportFormat
import com.example.domain.model.ExportRecord
import com.example.ui.StudioViewModel
import com.example.ui.components.StudioActionBanner
import java.io.File

@Composable
fun ExportCenterScreen(viewModel: StudioViewModel) {
    val context = LocalContext.current
    val bundle by viewModel.bundle.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val currentBundle = bundle ?: return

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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            StudioActionBanner(state = actionState, onDismiss = viewModel::clearActionState)
        }

        item {
            Text("Export & Delivery Center", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                text = "Generate print-ready storyboards, image packages, compiled sequences, or portable archives.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { viewModel.exportStoryboardPdf() },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_pdf_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Export Storyboard PDF")
                    }
                    FilledTonalButton(
                        onClick = { viewModel.exportImageSequence() },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_images_zip_button")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Export Image Sequence (ZIP)")
                    }
                    FilledTonalButton(
                        onClick = { viewModel.compileTimelineMp4() },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_compiled_mp4_button")
                    ) {
                        Icon(Icons.Default.MovieCreation, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Compile Sequence Video (MP4)")
                    }
                    OutlinedButton(
                        onClick = { viewModel.exportProjectArchive() },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_archive_button")
                    ) {
                        Icon(Icons.Default.Archive, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Export Full Project Archive (.zip)")
                    }
                    OutlinedButton(
                        onClick = { viewModel.syncToCloud() },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sync_project_cloud_button")
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sync Project Backup to Firestore")
                    }
                }
            }
        }

        item {
            Text(
                text = "Export History (${currentBundle.exportHistory.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (currentBundle.exportHistory.isEmpty()) {
            item {
                Text(
                    text = "No exports created yet for this project.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(currentBundle.exportHistory, key = { it.id }) { record ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(record.format.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(record.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${(record.fileSizeBytes / 1024).coerceAtLeast(1)} KB • ${record.statusMessage}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(
                            onClick = {
                                pendingSaveSource = record
                                saveAsLauncher.launch(record.fileName)
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = "Save to device")
                        }
                        IconButton(
                            onClick = {
                                val f = File(record.filePath)
                                if (f.exists()) {
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                    val mime = when (record.format) {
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
                                    context.startActivity(Intent.createChooser(intent, "Share ${record.fileName}"))
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share export")
                        }
                    }
                }
            }
        }
    }
}
