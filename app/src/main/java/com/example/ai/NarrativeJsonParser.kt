package com.example.ai

import com.example.domain.model.CameraAngle
import com.example.domain.model.CameraMovement
import com.example.domain.model.CharacterProfile
import com.example.domain.model.LocationProfile
import com.example.domain.model.ShotType
import com.example.domain.model.StoryAnalysis
import com.example.domain.model.StoryProject
import com.example.domain.model.StoryScene
import com.example.domain.model.StoryboardFrame
import com.example.domain.model.WardrobeChange
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Pure JSON-to-Domain parser for structured Gemini narrative analysis, storyboard generation,
 * and creative director responses. Isolated for deterministic JVM unit testing.
 */
object NarrativeJsonParser {

    fun parseNarrativeAnalysis(projectId: String, jsonString: String): NarrativeExtractionResult {
        val root = JSONObject(jsonString)
        val titleSuggestion = root.optString("titleSuggestion", "").trim()
        val synopsis = root.optString("synopsis", "").trim()
        val chronology = root.optString("timelineChronology", "").trim()
        val continuityNotes = root.optString("visualContinuityNotes", "").trim()
        val directorNotes = root.optString("creativeDirectorNotes", "").trim()
        val transitionsSummary = root.optString("transitionsSummary", "").trim()

        val majorPlotEvents = root.optJSONArray("majorPlotEvents").toStringList()
        val keyProps = root.optJSONArray("keyProps").toStringList()

        val charsArray = root.optJSONArray("characters") ?: JSONArray()
        val characters = (0 until charsArray.length()).mapNotNull { idx ->
            val obj = charsArray.optJSONObject(idx) ?: return@mapNotNull null
            val name = obj.optString("name", "").trim()
            if (name.isBlank()) return@mapNotNull null
            val wardrobeArr = obj.optJSONArray("wardrobeTimeline") ?: JSONArray()
            val wardrobe = (0 until wardrobeArr.length()).mapNotNull { wIdx ->
                val wObj = wardrobeArr.optJSONObject(wIdx) ?: return@mapNotNull null
                val desc = wObj.optString("description", "").trim()
                if (desc.isBlank()) null else WardrobeChange(wObj.optInt("sceneNumber", 1), desc)
            }
            CharacterProfile(
                id = "char_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                projectId = projectId,
                name = name,
                role = obj.optString("role", "Principal"),
                physicalAppearance = obj.optString("physicalAppearance", ""),
                ageRange = obj.optString("ageRange", ""),
                hair = obj.optString("hair", ""),
                facialFeatures = obj.optString("facialFeatures", ""),
                clothing = obj.optString("clothing", ""),
                accessories = obj.optString("accessories", ""),
                distinguishingCharacteristics = obj.optString("distinguishingCharacteristics", ""),
                personality = obj.optString("personality", ""),
                voiceCharacteristics = obj.optString("voiceCharacteristics", ""),
                relationships = obj.optString("relationships", ""),
                wardrobeTimeline = wardrobe
            )
        }

        val locsArray = root.optJSONArray("locations") ?: JSONArray()
        val locations = (0 until locsArray.length()).mapNotNull { idx ->
            val obj = locsArray.optJSONObject(idx) ?: return@mapNotNull null
            val name = obj.optString("name", "").trim()
            if (name.isBlank()) return@mapNotNull null
            LocationProfile(
                id = "loc_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                projectId = projectId,
                name = name,
                architecture = obj.optString("architecture", ""),
                interiorDesign = obj.optString("interiorDesign", ""),
                geography = obj.optString("geography", ""),
                weather = obj.optString("weather", ""),
                lighting = obj.optString("lighting", ""),
                timeOfDay = obj.optString("timeOfDay", "Day"),
                environmentalObjects = obj.optString("environmentalObjects", ""),
                spatialRelationships = obj.optString("spatialRelationships", ""),
                recurringDetails = obj.optString("recurringDetails", "")
            )
        }

        return NarrativeExtractionResult(
            titleSuggestion = titleSuggestion,
            synopsis = synopsis,
            analysis = StoryAnalysis(
                timelineChronology = chronology,
                majorPlotEvents = majorPlotEvents,
                visualContinuityNotes = continuityNotes,
                creativeDirectorNotes = directorNotes,
                transitionsSummary = transitionsSummary,
                keyProps = keyProps,
                analyzedAtMillis = System.currentTimeMillis()
            ),
            characters = characters,
            locations = locations
        )
    }

    fun parseStoryboard(
        project: StoryProject,
        extraction: NarrativeExtractionResult,
        jsonString: String
    ): StoryboardGenerationResult {
        val root = JSONObject(jsonString)
        val scenesArray = root.optJSONArray("scenes") ?: JSONArray()

        val locationByName = extraction.locations.associateBy { it.name.lowercase() }
        val charByName = extraction.characters.associateBy { it.name.lowercase() }

        val scenes = mutableListOf<StoryScene>()
        val frames = mutableListOf<StoryboardFrame>()
        var globalFrameIdx = 0

        for (sIdx in 0 until scenesArray.length()) {
            val sObj = scenesArray.optJSONObject(sIdx) ?: continue
            val sceneId = "scene_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            val sceneNum = sObj.optInt("sceneNumber", sIdx + 1).coerceAtLeast(1)
            val locName = sObj.optString("locationName", "")
            val matchedLoc = locationByName[locName.lowercase()]
                ?: extraction.locations.firstOrNull {
                    locName.isNotBlank() && (it.name.contains(locName, true) || locName.contains(it.name, true))
                }

            val charsPresent = sObj.optJSONArray("charactersPresent").toStringList()
            val scene = StoryScene(
                id = sceneId,
                projectId = project.id,
                orderIndex = sIdx,
                sceneNumber = sceneNum,
                title = sObj.optString("title", "Scene $sceneNum").ifBlank { "Scene $sceneNum" },
                summary = sObj.optString("summary", ""),
                locationId = matchedLoc?.id,
                locationName = locName.ifBlank { matchedLoc?.name ?: "Unspecified Location" },
                timeOfDay = sObj.optString("timeOfDay", matchedLoc?.timeOfDay ?: "Day"),
                charactersPresent = charsPresent,
                emotionalTone = sObj.optString("emotionalTone", ""),
                transitionToNext = sObj.optString("transitionToNext", "Cut"),
                soundAndAmbientNotes = sObj.optString("soundAndAmbientNotes", ""),
                durationEstimateSec = sObj.optInt("durationEstimateSec", 12).coerceIn(2, 600)
            )
            scenes.add(scene)

            val framesArray = sObj.optJSONArray("frames") ?: JSONArray()
            for (fIdx in 0 until framesArray.length()) {
                val fObj = framesArray.optJSONObject(fIdx) ?: continue
                val frameCharNames = fObj.optJSONArray("charactersInShot").toStringList()
                    .ifEmpty { charsPresent }
                val matchedCharIds = frameCharNames.mapNotNull { cname ->
                    charByName[cname.lowercase()]?.id
                        ?: extraction.characters.firstOrNull {
                            it.name.contains(cname, true) || cname.contains(it.name, true)
                        }?.id
                }.distinct()

                val matchedChars = extraction.characters.filter { it.id in matchedCharIds }
                val angle = parseCameraAngle(fObj.optString("cameraAngle", "EYE_LEVEL"))
                val movement = parseCameraMovement(fObj.optString("cameraMovement", "STATIC"))
                val shotType = parseShotType(fObj.optString("shotType", "MEDIUM"))

                val rawFrame = StoryboardFrame(
                    id = "frame_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                    projectId = project.id,
                    sceneId = sceneId,
                    frameNumber = globalFrameIdx + 1,
                    orderIndex = globalFrameIdx,
                    shotTitle = fObj.optString("shotTitle", "Shot ${globalFrameIdx + 1}")
                        .ifBlank { "Shot ${globalFrameIdx + 1}" },
                    shotDescription = fObj.optString("shotDescription", ""),
                    actionDescription = fObj.optString("actionDescription", ""),
                    dialogueOrNarration = fObj.optString("dialogueOrNarration", ""),
                    cameraAngle = angle,
                    cameraMovement = movement,
                    shotType = shotType,
                    lighting = fObj.optString("lighting", matchedLoc?.lighting.orEmpty()),
                    composition = fObj.optString("composition", ""),
                    environmentDetails = fObj.optString("environmentDetails", matchedLoc?.recurringDetails.orEmpty()),
                    soundCue = fObj.optString("soundCue", scene.soundAndAmbientNotes),
                    durationSec = fObj.optInt("durationSec", 4).coerceIn(1, 120),
                    imagePrompt = fObj.optString("imagePrompt", ""),
                    videoPrompt = fObj.optString("videoPrompt", ""),
                    aspectRatio = project.aspectRatio,
                    visualStyle = project.visualStyle,
                    characterIds = matchedCharIds,
                    locationId = matchedLoc?.id
                )

                val enrichedImagePrompt = if (rawFrame.imagePrompt.isBlank()) {
                    PromptBuilder.buildImagePrompt(project, rawFrame, scene, matchedChars, matchedLoc)
                } else {
                    rawFrame.imagePrompt
                }
                val enrichedVideoPrompt = if (rawFrame.videoPrompt.isBlank()) {
                    PromptBuilder.buildVideoPrompt(project, rawFrame, scene, matchedChars, matchedLoc)
                } else {
                    rawFrame.videoPrompt
                }

                frames.add(
                    rawFrame.copy(
                        imagePrompt = enrichedImagePrompt,
                        videoPrompt = enrichedVideoPrompt
                    )
                )
                globalFrameIdx++
            }
        }
        return StoryboardGenerationResult(scenes = scenes, frames = frames)
    }

    fun parseDirectorSuggestions(jsonString: String): List<DirectorSuggestion> {
        val root = JSONObject(jsonString)
        val arr = root.optJSONArray("suggestions") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { idx ->
            val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
            val title = obj.optString("title", "").trim()
            val desc = obj.optString("description", "").trim()
            if (title.isBlank() && desc.isBlank()) return@mapNotNull null
            DirectorSuggestion(
                category = obj.optString("category", "Continuity"),
                title = title,
                description = desc,
                targetSceneNumber = obj.optInt("targetSceneNumber", -1).takeIf { it > 0 },
                suggestedCameraAngle = obj.optString("suggestedCameraAngle", "")
                    .takeIf { it.isNotBlank() }?.let { parseCameraAngle(it) },
                suggestedShotType = obj.optString("suggestedShotType", "")
                    .takeIf { it.isNotBlank() }?.let { parseShotType(it) }
            )
        }
    }

    private fun parseCameraAngle(raw: String): CameraAngle {
        val norm = raw.trim().uppercase().replace(" ", "_").replace("-", "_")
        return CameraAngle.entries.firstOrNull { it.name == norm || it.label.equals(raw, true) }
            ?: CameraAngle.EYE_LEVEL
    }

    private fun parseCameraMovement(raw: String): CameraMovement {
        val norm = raw.trim().uppercase().replace(" ", "_").replace("-", "_")
        return CameraMovement.entries.firstOrNull { it.name == norm || it.label.equals(raw, true) }
            ?: CameraMovement.STATIC
    }

    private fun parseShotType(raw: String): ShotType {
        val norm = raw.trim().uppercase().replace(" ", "_").replace("-", "_")
        return ShotType.entries.firstOrNull { it.name == norm || it.label.equals(raw, true) }
            ?: ShotType.MEDIUM
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it, "").trim().takeIf { s -> s.isNotEmpty() } }
    }
}
