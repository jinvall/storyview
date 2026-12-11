package com.example.ai

import com.example.domain.model.CharacterProfile
import com.example.domain.model.LocationProfile
import com.example.domain.model.StoryProject
import com.example.domain.model.StoryScene
import com.example.domain.model.StoryboardFrame

/**
 * Pure deterministic prompt assembly engine that injects character physical/wardrobe continuity,
 * location architecture/lighting continuity, camera specs, and project style directives.
 */
object PromptBuilder {

    fun buildCharacterConsistencyBlock(
        characters: List<CharacterProfile>,
        sceneNumber: Int? = null
    ): String {
        if (characters.isEmpty()) return ""
        return characters.joinToString("; ") { c ->
            val wardrobe = sceneNumber?.let { num ->
                c.wardrobeTimeline.lastOrNull { it.sceneNumber <= num }?.description
            } ?: c.clothing
            val details = listOfNotNull(
                c.ageRange.takeIf { it.isNotBlank() },
                c.physicalAppearance.takeIf { it.isNotBlank() },
                c.hair.takeIf { it.isNotBlank() }?.let { "hair: $it" },
                c.facialFeatures.takeIf { it.isNotBlank() },
                wardrobe.takeIf { it.isNotBlank() }?.let { "wearing $it" },
                c.accessories.takeIf { it.isNotBlank() }?.let { "with $it" },
                c.distinguishingCharacteristics.takeIf { it.isNotBlank() }
            ).joinToString(", ")
            "${c.name} ($details)"
        }
    }

    fun buildLocationConsistencyBlock(location: LocationProfile?): String {
        if (location == null) return ""
        val parts = listOfNotNull(
            location.name.takeIf { it.isNotBlank() },
            location.architecture.takeIf { it.isNotBlank() },
            location.interiorDesign.takeIf { it.isNotBlank() },
            location.weather.takeIf { it.isNotBlank() },
            location.lighting.takeIf { it.isNotBlank() }?.let { "lighting: $it" },
            location.timeOfDay.takeIf { it.isNotBlank() },
            location.recurringDetails.takeIf { it.isNotBlank() }?.let { "recurring details: $it" }
        )
        return parts.joinToString(", ")
    }

    fun buildImagePrompt(
        project: StoryProject,
        frame: StoryboardFrame,
        scene: StoryScene?,
        characters: List<CharacterProfile>,
        location: LocationProfile?
    ): String {
        val basePrompt = frame.imagePrompt.ifBlank { frame.shotDescription }
        val sections = mutableListOf<String>()
        sections.add("${frame.shotType.label}, ${frame.cameraAngle.label}")
        sections.add(basePrompt)

        if (frame.actionDescription.isNotBlank()) {
            sections.add("Action: ${frame.actionDescription}")
        }

        val charBlock = buildCharacterConsistencyBlock(characters, scene?.sceneNumber)
        if (charBlock.isNotBlank()) {
            sections.add("Characters (maintain exact visual continuity): $charBlock")
        }

        val locBlock = buildLocationConsistencyBlock(location)
        if (locBlock.isNotBlank()) {
            sections.add("Setting: $locBlock")
        } else if (frame.environmentDetails.isNotBlank()) {
            sections.add("Environment: ${frame.environmentDetails}")
        }

        if (frame.lighting.isNotBlank()) {
            sections.add("Lighting: ${frame.lighting}")
        }
        if (frame.composition.isNotBlank()) {
            sections.add("Composition: ${frame.composition}")
        }
        sections.add("Style: ${frame.visualStyle.promptDirective}")
        if (project.creativeDirection.isNotBlank()) {
            sections.add("Direction: ${project.creativeDirection}")
        }
        sections.add("Aspect ratio ${frame.aspectRatio.label}, no text overlays, no watermarks")
        return sections.joinToString(". ")
    }

    fun buildVideoPrompt(
        project: StoryProject,
        frame: StoryboardFrame,
        scene: StoryScene?,
        characters: List<CharacterProfile>,
        location: LocationProfile?,
        motionIntensity: Float = 0.5f,
        characterMotion: String = "",
        environmentMotion: String = ""
    ): String {
        val sections = mutableListOf<String>()
        sections.add("${frame.shotType.label}, ${frame.cameraAngle.label}, Camera motion: ${frame.cameraMovement.label}")
        sections.add(frame.videoPrompt.ifBlank { frame.shotDescription })

        val motionLevel = when {
            motionIntensity < 0.35f -> "subtle gentle motion"
            motionIntensity < 0.7f -> "natural cinematic motion"
            else -> "dynamic high-energy motion"
        }
        sections.add("Motion intensity: $motionLevel")

        if (characterMotion.isNotBlank()) {
            sections.add("Character movement: $characterMotion")
        } else if (frame.actionDescription.isNotBlank()) {
            sections.add("Subject action: ${frame.actionDescription}")
        }
        if (environmentMotion.isNotBlank()) {
            sections.add("Environmental movement: $environmentMotion")
        }

        val charBlock = buildCharacterConsistencyBlock(characters, scene?.sceneNumber)
        if (charBlock.isNotBlank()) {
            sections.add("Characters: $charBlock")
        }
        val locBlock = buildLocationConsistencyBlock(location)
        if (locBlock.isNotBlank()) {
            sections.add("Location: $locBlock")
        }
        sections.add("Visual style: ${frame.visualStyle.promptDirective}")
        if (project.creativeDirection.isNotBlank()) {
            sections.add(project.creativeDirection)
        }
        return sections.joinToString(". ")
    }
}
