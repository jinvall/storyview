package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Stable
class DeviceImagePickerController internal constructor(
    private val openChooser: () -> Unit
) {
    fun launch() = openChooser()
}

/**
 * Play-compliant zero-permission photo picker offering BOTH:
 * 1) On-device file/folder browser via Storage Access Framework (`OpenDocument`),
 *    which surfaces local Camera/DCIM, Pictures, Downloads, Internal Storage, and SD cards.
 * 2) Android system Photo Picker (`PickVisualMedia(ImageOnly)`), which includes Gallery / Google Photos.
 */
@Composable
fun rememberDeviceImagePicker(
    onImageSelected: (Uri) -> Unit
): DeviceImagePickerController {
    var showSourceDialog by remember { mutableStateOf(false) }

    val deviceDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImageSelected(uri)
    }

    val photoGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImageSelected(uri)
    }

    if (showSourceDialog) {
        ImageSourcePickerDialog(
            onBrowseDeviceFiles = {
                showSourceDialog = false
                deviceDocumentLauncher.launch(arrayOf("image/*"))
            },
            onOpenPhotoGallery = {
                showSourceDialog = false
                photoGalleryLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onDismiss = { showSourceDialog = false }
        )
    }

    return remember {
        DeviceImagePickerController(openChooser = { showSourceDialog = true })
    }
}

@Composable
fun ImageSourcePickerDialog(
    onBrowseDeviceFiles: () -> Unit,
    onOpenPhotoGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Photo Source") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Choose where to pick a reference photo from. Works with local device folders and gallery apps without extra storage permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SourceOptionCard(
                    icon = Icons.Default.FolderOpen,
                    title = "On-Device Photos & Folders",
                    subtitle = "Browse DCIM, Camera, Pictures, Downloads & local storage",
                    tag = "device_picker_files_option",
                    onClick = onBrowseDeviceFiles
                )
                SourceOptionCard(
                    icon = Icons.Default.PhotoLibrary,
                    title = "Gallery & Cloud Photos",
                    subtitle = "System Photo Picker (Gallery, Albums & Google Photos)",
                    tag = "device_picker_gallery_option",
                    onClick = onOpenPhotoGallery
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp).testTag("device_picker_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SourceOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
