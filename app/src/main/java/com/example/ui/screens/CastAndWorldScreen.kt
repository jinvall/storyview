package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.CharacterProfile
import com.example.domain.model.LocationProfile
import com.example.domain.model.WardrobeChange
import com.example.ui.StudioViewModel
import com.example.ui.components.LocalMediaImage
import com.example.ui.components.StudioActionBanner
import com.example.ui.components.rememberDeviceImagePicker

@Composable
fun CastAndWorldScreen(viewModel: StudioViewModel) {
    val bundle by viewModel.bundle.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val currentBundle = bundle ?: return

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddCharacter by remember { mutableStateOf(false) }
    var showAddLocation by remember { mutableStateOf(false) }

    var pendingUploadChar by remember { mutableStateOf<CharacterProfile?>(null) }
    var pendingUploadLoc by remember { mutableStateOf<LocationProfile?>(null) }
    val imagePicker = rememberDeviceImagePicker { uri ->
        pendingUploadChar?.let { viewModel.uploadCharacterReference(it, uri) }
        pendingUploadLoc?.let { viewModel.uploadLocationReference(it, uri) }
        pendingUploadChar = null
        pendingUploadLoc = null
    }

    Column(modifier = Modifier.fillMaxSize()) {
        StudioActionBanner(
            state = actionState,
            onDismiss = viewModel::clearActionState,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                icon = { Icon(Icons.Default.Person, contentDescription = null) },
                modifier = Modifier.testTag("tab_characters")
            ) {
                Text("Characters (${currentBundle.characters.size})")
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                icon = { Icon(Icons.Default.LocationCity, contentDescription = null) },
                modifier = Modifier.testTag("tab_locations")
            ) {
                Text("Locations (${currentBundle.locations.size})")
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                OutlinedButton(
                    onClick = {
                        if (selectedTab == 0) showAddCharacter = true else showAddLocation = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag(if (selectedTab == 0) "add_character_button" else "add_location_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (selectedTab == 0) "Add Character Profile" else "Add Location Profile")
                }
            }

            if (selectedTab == 0) {
                items(currentBundle.characters, key = { it.id }) { char ->
                    CharacterProfileCard(
                        character = char,
                        onSave = viewModel::saveCharacter,
                        onGenerateRef = { viewModel.generateCharacterReference(it) },
                        onUploadRef = {
                            pendingUploadLoc = null
                            pendingUploadChar = it
                            imagePicker.launch()
                        }
                    )
                }
            } else {
                items(currentBundle.locations, key = { it.id }) { loc ->
                    LocationProfileCard(
                        location = loc,
                        onSave = viewModel::saveLocation,
                        onGenerateRef = { viewModel.generateLocationReference(it) },
                        onUploadRef = {
                            pendingUploadChar = null
                            pendingUploadLoc = it
                            imagePicker.launch()
                        }
                    )
                }
            }
        }
    }

    if (showAddCharacter) {
        var name by remember { mutableStateOf("") }
        var appearance by remember { mutableStateOf("") }
        var clothing by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCharacter = false },
            title = { Text("New Character") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = appearance, onValueChange = { appearance = it }, label = { Text("Appearance") }, minLines = 2)
                    OutlinedTextField(value = clothing, onValueChange = { clothing = it }, label = { Text("Signature Wardrobe") }, minLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addNewCharacter(name, appearance, clothing)
                    showAddCharacter = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddCharacter = false }) { Text("Cancel") } }
        )
    }

    if (showAddLocation) {
        var name by remember { mutableStateOf("") }
        var arch by remember { mutableStateOf("") }
        var light by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddLocation = false },
            title = { Text("New Location") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Location Name") }, singleLine = true)
                    OutlinedTextField(value = arch, onValueChange = { arch = it }, label = { Text("Architecture / Environment") }, minLines = 2)
                    OutlinedTextField(value = light, onValueChange = { light = it }, label = { Text("Lighting & Atmosphere") }, minLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addNewLocation(name, arch, light)
                    showAddLocation = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddLocation = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun CharacterProfileCard(
    character: CharacterProfile,
    onSave: (CharacterProfile) -> Unit,
    onGenerateRef: (CharacterProfile) -> Unit,
    onUploadRef: (CharacterProfile) -> Unit
) {
    var expanded by remember(character.id) { mutableStateOf(false) }
    var name by remember(character.id) { mutableStateOf(character.name) }
    var role by remember(character.id) { mutableStateOf(character.role) }
    var ageRange by remember(character.id) { mutableStateOf(character.ageRange) }
    var appearance by remember(character.id) { mutableStateOf(character.physicalAppearance) }
    var hair by remember(character.id) { mutableStateOf(character.hair) }
    var face by remember(character.id) { mutableStateOf(character.facialFeatures) }
    var clothing by remember(character.id) { mutableStateOf(character.clothing) }
    var accessories by remember(character.id) { mutableStateOf(character.accessories) }
    var distinguishing by remember(character.id) { mutableStateOf(character.distinguishingCharacteristics) }
    var personality by remember(character.id) { mutableStateOf(character.personality) }
    var voice by remember(character.id) { mutableStateOf(character.voiceCharacteristics) }
    var relationships by remember(character.id) { mutableStateOf(character.relationships) }
    var approved by remember(character.id, character.approved) { mutableStateOf(character.approved) }
    var wardrobeNote by remember(character.id) { mutableStateOf("") }

    fun currentEdited() = character.copy(
        name = name.ifBlank { character.name },
        role = role,
        ageRange = ageRange,
        physicalAppearance = appearance,
        hair = hair,
        facialFeatures = face,
        clothing = clothing,
        accessories = accessories,
        distinguishingCharacteristics = distinguishing,
        personality = personality,
        voiceCharacteristics = voice,
        relationships = relationships,
        approved = approved
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LocalMediaImage(
                    filePath = character.canonicalReferencePath,
                    contentDescription = character.name,
                    aspectRatio = 3f / 4f,
                    modifier = Modifier.width(84.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(character.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${character.role} • ${character.ageRange.ifBlank { "Age N/A" }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text(character.physicalAppearance, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    Text("Clothing: ${character.clothing}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val updated = currentEdited()
                        onSave(updated)
                        onGenerateRef(updated)
                    },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Gen Reference")
                }
                OutlinedButton(
                    onClick = { onUploadRef(currentEdited()) },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Default.Image, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Upload")
                }
                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.height(48.dp)) {
                    Text(if (expanded) "Hide" else "Edit")
                }
            }

            if (expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Lock Canonical Reference", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = approved, onCheckedChange = {
                        approved = it
                        onSave(currentEdited().copy(approved = it))
                    })
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Role") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = ageRange, onValueChange = { ageRange = it }, label = { Text("Age Range") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = appearance, onValueChange = { appearance = it }, label = { Text("Physical Appearance") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = hair, onValueChange = { hair = it }, label = { Text("Hair") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = face, onValueChange = { face = it }, label = { Text("Facial Features") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = clothing, onValueChange = { clothing = it }, label = { Text("Clothing / Signature Wardrobe") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = accessories, onValueChange = { accessories = it }, label = { Text("Accessories & Props") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = distinguishing, onValueChange = { distinguishing = it }, label = { Text("Distinguishing Characteristics") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = personality, onValueChange = { personality = it }, label = { Text("Personality") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = voice, onValueChange = { voice = it }, label = { Text("Voice Characteristics") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = relationships, onValueChange = { relationships = it }, label = { Text("Relationships") }, modifier = Modifier.fillMaxWidth())

                if (character.wardrobeTimeline.isNotEmpty()) {
                    Text("Wardrobe Timeline", style = MaterialTheme.typography.labelLarge)
                    character.wardrobeTimeline.forEach { wc ->
                        Text("Scene ${wc.sceneNumber}: ${wc.description}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = wardrobeNote,
                        onValueChange = { wardrobeNote = it },
                        label = { Text("Add Wardrobe Change") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            if (wardrobeNote.isNotBlank()) {
                                val nextScene = (character.wardrobeTimeline.maxOfOrNull { it.sceneNumber } ?: 0) + 1
                                val updated = currentEdited().copy(
                                    wardrobeTimeline = character.wardrobeTimeline + WardrobeChange(nextScene, wardrobeNote)
                                )
                                wardrobeNote = ""
                                onSave(updated)
                            }
                        },
                        modifier = Modifier.height(48.dp)
                    ) { Text("Add") }
                }

                Button(
                    onClick = { onSave(currentEdited()) },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Save Character Profile")
                }
            }
        }
    }
}

@Composable
private fun LocationProfileCard(
    location: LocationProfile,
    onSave: (LocationProfile) -> Unit,
    onGenerateRef: (LocationProfile) -> Unit,
    onUploadRef: (LocationProfile) -> Unit
) {
    var expanded by remember(location.id) { mutableStateOf(false) }
    var name by remember(location.id) { mutableStateOf(location.name) }
    var architecture by remember(location.id) { mutableStateOf(location.architecture) }
    var interior by remember(location.id) { mutableStateOf(location.interiorDesign) }
    var weather by remember(location.id) { mutableStateOf(location.weather) }
    var lighting by remember(location.id) { mutableStateOf(location.lighting) }
    var objects by remember(location.id) { mutableStateOf(location.environmentalObjects) }
    var recurring by remember(location.id) { mutableStateOf(location.recurringDetails) }
    var approved by remember(location.id, location.approved) { mutableStateOf(location.approved) }

    fun currentEdited() = location.copy(
        name = name.ifBlank { location.name },
        architecture = architecture,
        interiorDesign = interior,
        weather = weather,
        lighting = lighting,
        environmentalObjects = objects,
        recurringDetails = recurring,
        approved = approved
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LocalMediaImage(
                filePath = location.referenceImagePath,
                contentDescription = location.name,
                aspectRatio = 16f / 9f
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(location.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${location.timeOfDay} • ${location.lighting}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                if (approved) {
                    Icon(Icons.Default.CheckCircle, contentDescription = "Approved", tint = MaterialTheme.colorScheme.secondary)
                }
            }
            Text(location.architecture, style = MaterialTheme.typography.bodySmall)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val updated = currentEdited()
                        onSave(updated)
                        onGenerateRef(updated)
                    },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Gen Set Plate")
                }
                OutlinedButton(
                    onClick = { onUploadRef(currentEdited()) },
                    modifier = Modifier.height(48.dp).testTag("upload_location_ref_${location.id}")
                ) {
                    Icon(Icons.Default.Image, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Upload")
                }
                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.height(48.dp)) {
                    Text(if (expanded) "Hide" else "Edit")
                }
            }

            if (expanded) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Location Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = architecture, onValueChange = { architecture = it }, label = { Text("Architecture") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = interior, onValueChange = { interior = it }, label = { Text("Interior Design") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = weather, onValueChange = { weather = it }, label = { Text("Weather") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = lighting, onValueChange = { lighting = it }, label = { Text("Lighting") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = objects, onValueChange = { objects = it }, label = { Text("Environmental Objects") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = recurring, onValueChange = { recurring = it }, label = { Text("Recurring Continuity Details") }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = { onSave(currentEdited()) },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save Location Profile")
                }
            }
        }
    }
}
