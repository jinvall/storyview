package com.example.ai

import android.util.Log
import com.example.domain.model.CharacterProfile
import com.example.domain.model.LocationProfile
import com.example.domain.model.StoryProject
import com.example.domain.model.StoryScene
import com.example.domain.model.StoryboardFrame
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiNarrativeProvider"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class FirebaseGeminiNarrativeProvider :
    NarrativeAnalysisProvider,
    StoryboardGenerationProvider,
    CreativeDirectorProvider {

    override val providerId: String = "firebase_gemini_narrative"
    override val displayName: String = "Gemini 4 Hydrogen (Firebase AI Logic)"

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "titleSuggestion" to Schema.string(description = "Concise title preserving the story's identity"),
            "synopsis" to Schema.string(description = "2-3 sentence faithful summary"),
            "timelineChronology" to Schema.string(description = "Chronological progression of events"),
            "majorPlotEvents" to Schema.array(items = Schema.string(), description = "Ordered key plot beats"),
            "visualContinuityNotes" to Schema.string(description = "Critical visual continuity rules across scenes"),
            "creativeDirectorNotes" to Schema.string(description = "Visual tone, pacing, and cinematography strategy"),
            "transitionsSummary" to Schema.string(description = "How scenes bridge visually and aurally"),
            "keyProps" to Schema.array(items = Schema.string(), description = "Important recurring props and objects"),
            "characters" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(),
                        "role" to Schema.string(),
                        "physicalAppearance" to Schema.string(),
                        "ageRange" to Schema.string(),
                        "hair" to Schema.string(),
                        "facialFeatures" to Schema.string(),
                        "clothing" to Schema.string(),
                        "accessories" to Schema.string(),
                        "distinguishingCharacteristics" to Schema.string(),
                        "personality" to Schema.string(),
                        "voiceCharacteristics" to Schema.string(),
                        "relationships" to Schema.string(),
                        "wardrobeTimeline" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "sceneNumber" to Schema.integer(),
                                    "description" to Schema.string()
                                )
                            )
                        )
                    ),
                    optionalProperties = listOf(
                        "hair", "facialFeatures", "accessories",
                        "distinguishingCharacteristics", "voiceCharacteristics", "wardrobeTimeline"
                    )
                )
            ),
            "locations" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(),
                        "architecture" to Schema.string(),
                        "interiorDesign" to Schema.string(),
                        "geography" to Schema.string(),
                        "weather" to Schema.string(),
                        "lighting" to Schema.string(),
                        "timeOfDay" to Schema.string(),
                        "environmentalObjects" to Schema.string(),
                        "spatialRelationships" to Schema.string(),
                        "recurringDetails" to Schema.string()
                    ),
                    optionalProperties = listOf(
                        "interiorDesign", "geography", "weather",
                        "environmentalObjects", "spatialRelationships"
                    )
                )
            )
        ),
        optionalProperties = listOf("transitionsSummary", "keyProps")
    )

    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sceneNumber" to Schema.integer(),
                        "title" to Schema.string(),
                        "summary" to Schema.string(),
                        "locationName" to Schema.string(),
                        "timeOfDay" to Schema.string(),
                        "charactersPresent" to Schema.array(items = Schema.string()),
                        "emotionalTone" to Schema.string(),
                        "transitionToNext" to Schema.string(),
                        "soundAndAmbientNotes" to Schema.string(),
                        "durationEstimateSec" to Schema.integer(),
                        "frames" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "shotTitle" to Schema.string(),
                                    "shotDescription" to Schema.string(),
                                    "actionDescription" to Schema.string(),
                                    "dialogueOrNarration" to Schema.string(),
                                    "charactersInShot" to Schema.array(items = Schema.string()),
                                    "cameraAngle" to Schema.enumeration(
                                        values = listOf(
                                            "EYE_LEVEL", "LOW_ANGLE", "HIGH_ANGLE",
                                            "DUTCH_TILT", "BIRDS_EYE", "OVER_THE_SHOULDER", "POV"
                                        )
                                    ),
                                    "cameraMovement" to Schema.enumeration(
                                        values = listOf(
                                            "STATIC", "PAN_LEFT", "PAN_RIGHT", "TILT_UP", "TILT_DOWN",
                                            "DOLLY_IN", "DOLLY_OUT", "TRACKING", "CRANE_UP", "HANDHELD"
                                        )
                                    ),
                                    "shotType" to Schema.enumeration(
                                        values = listOf(
                                            "ESTABLISHING", "EXTREME_WIDE", "WIDE", "MEDIUM_WIDE",
                                            "MEDIUM", "MEDIUM_CLOSE", "CLOSE_UP", "EXTREME_CLOSE_UP", "INSERT"
                                        )
                                    ),
                                    "lighting" to Schema.string(),
                                    "composition" to Schema.string(),
                                    "environmentDetails" to Schema.string(),
                                    "soundCue" to Schema.string(),
                                    "durationSec" to Schema.integer(),
                                    "imagePrompt" to Schema.string(),
                                    "videoPrompt" to Schema.string()
                                ),
                                optionalProperties = listOf("dialogueOrNarration", "environmentDetails", "soundCue")
                            )
                        )
                    )
                )
            )
        )
    )

    private val directorSchema = Schema.obj(
        properties = mapOf(
            "suggestions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "category" to Schema.string(),
                        "title" to Schema.string(),
                        "description" to Schema.string(),
                        "targetSceneNumber" to Schema.integer(nullable = true),
                        "suggestedCameraAngle" to Schema.string(nullable = true),
                        "suggestedShotType" to Schema.string(nullable = true)
                    ),
                    optionalProperties = listOf("targetSceneNumber", "suggestedCameraAngle", "suggestedShotType")
                )
            )
        )
    )

    private val promptRefineSchema = Schema.obj(
        properties = mapOf(
            "imagePrompt" to Schema.string(),
            "videoPrompt" to Schema.string()
        )
    )

    private val primaryTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val fallbackTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private val primaryAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = analysisSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            systemInstruction = content {
                text(
                    "You are StoryForge's narrative analyst. Extract faithful characters, relationships, " +
                        "locations, timeline chronology, props, and continuity requirements. " +
                        "Preserve the author's original story meaning, dialogue, and event sequence."
                )
            }
        )
    }

    private val fallbackAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = analysisSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            systemInstruction = content {
                text(
                    "You are StoryForge's narrative analyst. Extract faithful characters, relationships, " +
                        "locations, timeline chronology, props, and continuity requirements. " +
                        "Preserve the author's original story meaning, dialogue, and event sequence."
                )
            }
        )
    }

    private val primaryStoryboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = storyboardSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            systemInstruction = content {
                text(
                    "You are StoryForge's cinematographer and storyboard director. Divide the story into scenes " +
                        "and visual storyboard shots preserving all original plot events and dialogue. " +
                        "Write detailed imagePrompt and videoPrompt strings including character and location continuity."
                )
            }
        )
    }

    private val fallbackStoryboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = storyboardSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            systemInstruction = content {
                text(
                    "You are StoryForge's cinematographer and storyboard director. Divide the story into scenes " +
                        "and visual storyboard shots preserving all original plot events and dialogue. " +
                        "Write detailed imagePrompt and videoPrompt strings including character and location continuity."
                )
            }
        )
    }

    private val primaryDirectorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = directorSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val fallbackDirectorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = directorSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private val primaryRefineModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = promptRefineSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val fallbackRefineModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = promptRefineSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun streamWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String {
        suspend fun collectStream(model: GenerativeModel): String {
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            return buffer.toString()
        }

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { collectStream(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { collectStream(fallback) }
    }

    override suspend fun expandConceptToStory(
        concept: String,
        genre: String,
        audience: String,
        targetDurationSec: Int,
        creativeDirection: String
    ): Result<String> = try {
        val prompt = """
            Expand this creative concept into a vivid, visual screenplay-ready short story (~${targetDurationSec}s runtime).
            Genre: $genre
            Target Audience: $audience
            Creative Direction: ${creativeDirection.ifBlank { "Cinematic visual storytelling" }}
            Concept:
            $concept

            Include clear scene headings (INT./EXT. LOCATION - TIME), distinct named characters with physical and wardrobe details, concise visual action, and natural dialogue. Return only the story/script text.
        """.trimIndent()
        val text = streamWithFallback(primaryTextModel, fallbackTextModel, prompt).trim()
        if (text.isBlank()) Result.failure(IllegalStateException("Model returned an empty story expansion."))
        else Result.success(text)
    } catch (e: CancellationException) {
        throw e
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Story expansion timed out", e)
        Result.failure(IllegalStateException("Story expansion timed out. Please try again."))
    } catch (e: Exception) {
        Log.e(TAG, "Story expansion failed", e)
        Result.failure(e)
    }

    override suspend fun analyzeStory(project: StoryProject): Result<NarrativeExtractionResult> = try {
        val prompt = """
            Analyze the following story without altering its plot, dialogue, or character relationships.
            Project Title: ${project.title}
            Genre: ${project.genre}
            Audience: ${project.audience}
            Visual Style: ${project.visualStyle.displayName}
            Creative Direction: ${project.creativeDirection}

            STORY:
            ${project.rawStoryText}
        """.trimIndent()

        val json = streamWithFallback(primaryAnalysisModel, fallbackAnalysisModel, prompt)
        if (json.isBlank()) {
            Result.failure(IllegalStateException("Narrative analysis returned empty output."))
        } else {
            Result.success(NarrativeJsonParser.parseNarrativeAnalysis(project.id, json))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Narrative analysis timed out", e)
        Result.failure(IllegalStateException("Narrative analysis timed out. Try a shorter excerpt or retry."))
    } catch (e: Exception) {
        Log.e(TAG, "Narrative analysis failed", e)
        Result.failure(e)
    }

    override suspend fun generateStoryboard(
        project: StoryProject,
        extraction: NarrativeExtractionResult
    ): Result<StoryboardGenerationResult> = try {
        val charSummary = extraction.characters.joinToString("\n") {
            "- ${it.name} (${it.ageRange}): ${it.physicalAppearance}; hair: ${it.hair}; clothing: ${it.clothing}"
        }
        val locSummary = extraction.locations.joinToString("\n") {
            "- ${it.name}: ${it.architecture}; lighting: ${it.lighting}; time: ${it.timeOfDay}; weather: ${it.weather}"
        }
        val prompt = """
            Generate a complete visual storyboard in strict chronological order matching the original story.
            Target Duration: ${project.targetDurationSec}s
            Frames per Scene Granularity Target: ${project.frameGranularity} (generate multiple distinct camera shots per scene according to this granularity).
            Visual Style: ${project.visualStyle.displayName} (${project.visualStyle.promptDirective})
            Aspect Ratio: ${project.aspectRatio.label}
            Creative Direction: ${project.creativeDirection}

            EXTRACTED CHARACTERS (maintain exact visual continuity in imagePrompt/videoPrompt):
            $charSummary

            EXTRACTED LOCATIONS (maintain spatial/lighting continuity):
            $locSummary

            ORIGINAL STORY:
            ${project.rawStoryText}
        """.trimIndent()

        val json = streamWithFallback(primaryStoryboardModel, fallbackStoryboardModel, prompt)
        if (json.isBlank()) {
            Result.failure(IllegalStateException("Storyboard generation returned empty output."))
        } else {
            val result = NarrativeJsonParser.parseStoryboard(project, extraction, json)
            if (result.scenes.isEmpty() || result.frames.isEmpty()) {
                Result.failure(IllegalStateException("No storyboard scenes or frames could be extracted."))
            } else {
                Result.success(result)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Storyboard generation timed out", e)
        Result.failure(IllegalStateException("Storyboard generation timed out. Please retry."))
    } catch (e: Exception) {
        Log.e(TAG, "Storyboard generation failed", e)
        Result.failure(e)
    }

    override suspend fun auditContinuityAndDirect(
        project: StoryProject,
        characters: List<CharacterProfile>,
        locations: List<LocationProfile>,
        scenes: List<StoryScene>,
        frames: List<StoryboardFrame>
    ): Result<List<DirectorSuggestion>> = try {
        val sceneText = scenes.joinToString("\n") { s ->
            val sFrames = frames.filter { it.sceneId == s.id }
            "Scene ${s.sceneNumber} (${s.title}) @ ${s.locationName} [${s.timeOfDay}]: ${s.summary}\n" +
                sFrames.joinToString("\n") { "  - Shot ${it.frameNumber}: ${it.shotType.label}, ${it.cameraAngle.label}, ${it.cameraMovement.label} - ${it.shotDescription}" }
        }
        val prompt = """
            As AI Creative Director for "${project.title}" (${project.genre}, ${project.visualStyle.displayName}),
            audit continuity, pacing, camera variety, transitions, and missing visual beats without changing story meaning.
            Characters: ${characters.joinToString { "${it.name}: ${it.clothing}" }}
            Locations: ${locations.joinToString { "${it.name}: ${it.lighting}, ${it.timeOfDay}" }}
            Storyboard:
            $sceneText
            Provide 4-6 concise, actionable creative suggestions.
        """.trimIndent()

        val json = streamWithFallback(primaryDirectorModel, fallbackDirectorModel, prompt)
        Result.success(NarrativeJsonParser.parseDirectorSuggestions(json))
    } catch (e: CancellationException) {
        throw e
    } catch (e: TimeoutCancellationException) {
        Result.failure(IllegalStateException("Creative director audit timed out. Please try again."))
    } catch (e: Exception) {
        Log.e(TAG, "Creative director audit failed", e)
        Result.failure(e)
    }

    override suspend fun refineFramePrompts(
        project: StoryProject,
        frame: StoryboardFrame,
        characters: List<CharacterProfile>,
        location: LocationProfile?
    ): Result<Pair<String, String>> = try {
        val charBlock = PromptBuilder.buildCharacterConsistencyBlock(characters)
        val locBlock = PromptBuilder.buildLocationConsistencyBlock(location)
        val prompt = """
            Refine the imagePrompt and videoPrompt for this single shot while keeping full visual continuity.
            Shot: ${frame.shotTitle} (${frame.shotType.label}, ${frame.cameraAngle.label}, ${frame.cameraMovement.label})
            Description: ${frame.shotDescription}
            Action: ${frame.actionDescription}
            Lighting: ${frame.lighting}
            Composition: ${frame.composition}
            Style: ${frame.visualStyle.promptDirective}
            Characters: $charBlock
            Location: $locBlock
            Current imagePrompt: ${frame.imagePrompt}
            Current videoPrompt: ${frame.videoPrompt}
        """.trimIndent()
        val json = streamWithFallback(primaryRefineModel, fallbackRefineModel, prompt)
        val obj = JSONObject(json)
        val imgP = obj.optString("imagePrompt", frame.imagePrompt).ifBlank { frame.imagePrompt }
        val vidP = obj.optString("videoPrompt", frame.videoPrompt).ifBlank { frame.videoPrompt }
        Result.success(imgP to vidP)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Prompt refinement failed", e)
        Result.failure(e)
    }
}
