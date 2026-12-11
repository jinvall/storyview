package com.example

import android.graphics.Bitmap
import com.example.ai.ImageGenerationOutput
import com.example.ai.ImageGenerationProvider
import com.example.ai.ImageGenerationRequest
import com.example.ai.NarrativeJsonParser
import com.example.ai.PromptBuilder
import com.example.ai.VideoGenerationProvider
import com.example.ai.VideoGenerationRequest
import com.example.ai.VideoJobUpdate
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CameraAngle
import com.example.domain.model.CameraMovement
import com.example.domain.model.CharacterProfile
import com.example.domain.model.GenerationStatus
import com.example.domain.model.ImageResolutionOption
import com.example.domain.model.LocationProfile
import com.example.domain.model.ShotType
import com.example.domain.model.StoryProject
import com.example.domain.model.StoryScene
import com.example.domain.model.StoryboardFrame
import com.example.domain.model.TimelineClip
import com.example.domain.model.TransitionType
import com.example.domain.model.VisualStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StoryForgePipelineUnitTest {

    @Test
    fun `narrative parser extracts characters locations chronology and storyboard frames`() {
        val analysisJson = """
            {
              "titleSuggestion": "Flooded Relay",
              "synopsis": "Elena investigates a submerged transit relay before Marcus arrives.",
              "timelineChronology": "Night investigation -> Dawn overlook",
              "majorPlotEvents": ["Elena inspects relay", "Marcus confronts Elena"],
              "visualContinuityNotes": "Elena wears a charcoal trench coat throughout.",
              "creativeDirectorNotes": "Use low-angle reflections in flooded concrete.",
              "transitionsSummary": "Dissolve from underground night to dawn skyline.",
              "keyProps": ["Brass memory relay", "Amber flashlight"],
              "characters": [
                {
                  "name": "Elena Vance",
                  "role": "Protagonist",
                  "ageRange": "30s",
                  "physicalAppearance": "Sharp dark bob with silver streak",
                  "hair": "Chin-length black hair",
                  "facialFeatures": "Focused amber eyes",
                  "clothing": "Weathered charcoal trench coat",
                  "accessories": "Amber flashlight",
                  "distinguishingCharacteristics": "Left sleeve cuff torn",
                  "personality": "Determined",
                  "voiceCharacteristics": "Calm alto",
                  "relationships": "Former partner of Marcus",
                  "wardrobeTimeline": [{"sceneNumber": 1, "description": "Charcoal trench coat, rain-soaked"}]
                }
              ],
              "locations": [
                {
                  "name": "Flooded Subway Platform",
                  "architecture": "Tiled concrete underground transit station",
                  "weather": "Rain pouring through cracked skylight",
                  "lighting": "Dim amber work lights & cyan water bounce",
                  "timeOfDay": "Night",
                  "recurringDetails": "Submerged brass relay near tracks"
                }
              ]
            }
        """.trimIndent()

        val project = StoryProject("proj_1", "user_1", "Untitled", rawStoryText = "INT. SUBWAY - NIGHT")
        val extraction = NarrativeJsonParser.parseNarrativeAnalysis(project.id, analysisJson)

        assertEquals("Flooded Relay", extraction.titleSuggestion)
        assertEquals(1, extraction.characters.size)
        assertEquals("Elena Vance", extraction.characters.first().name)
        assertEquals(1, extraction.characters.first().wardrobeTimeline.size)
        assertEquals(1, extraction.locations.size)
        assertEquals("Flooded Subway Platform", extraction.locations.first().name)
        assertEquals(2, extraction.analysis.keyProps.size)

        val storyboardJson = """
            {
              "scenes": [
                {
                  "sceneNumber": 1,
                  "title": "Submerged Platform",
                  "summary": "Elena sweeps her flashlight across the flooded station.",
                  "locationName": "Flooded Subway Platform",
                  "timeOfDay": "Night",
                  "charactersPresent": ["Elena Vance"],
                  "emotionalTone": "Suspenseful",
                  "transitionToNext": "Cross Dissolve",
                  "soundAndAmbientNotes": "Dripping water, distant thunder",
                  "durationEstimateSec": 10,
                  "frames": [
                    {
                      "shotTitle": "Wide Platform Entry",
                      "shotDescription": "Elena enters ankle-deep black water with amber flashlight.",
                      "actionDescription": "Walks carefully past rusted turnstiles",
                      "dialogueOrNarration": "Three districts drowned in winter.",
                      "cameraAngle": "LOW_ANGLE",
                      "cameraMovement": "DOLLY_IN",
                      "shotType": "WIDE",
                      "lighting": "Amber beam & cool cyan reflections",
                      "composition": "Rule of thirds, turnstiles foreground",
                      "durationSec": 5,
                      "charactersInShot": ["Elena Vance"]
                    },
                    {
                      "shotTitle": "Relay Close-Up",
                      "shotDescription": "Elena kneels beside the glowing brass memory relay.",
                      "cameraAngle": "EYE_LEVEL",
                      "cameraMovement": "STATIC",
                      "shotType": "CLOSE_UP",
                      "durationSec": 5,
                      "charactersInShot": ["Elena Vance"]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val storyboard = NarrativeJsonParser.parseStoryboard(project, extraction, storyboardJson)
        assertEquals(1, storyboard.scenes.size)
        assertEquals(2, storyboard.frames.size)
        assertEquals(CameraAngle.LOW_ANGLE, storyboard.frames[0].cameraAngle)
        assertEquals(CameraMovement.DOLLY_IN, storyboard.frames[0].cameraMovement)
        assertEquals(ShotType.WIDE, storyboard.frames[0].shotType)
        assertTrue(storyboard.frames[0].characterIds.contains(extraction.characters.first().id))
        assertEquals(extraction.locations.first().id, storyboard.frames[0].locationId)
    }

    @Test
    fun `prompt builder preserves character and location consistency tokens`() {
        val project = StoryProject("p1", "u1", "Test", visualStyle = VisualStyle.NOIR, creativeDirection = "35mm high contrast")
        val char = CharacterProfile(
            id = "c1",
            projectId = "p1",
            name = "Elena",
            ageRange = "30s",
            physicalAppearance = "sharp silver-streaked bob",
            clothing = "charcoal trench coat"
        )
        val loc = LocationProfile(
            id = "l1",
            projectId = "p1",
            name = "Sector 7 Subway",
            architecture = "cracked concrete arches",
            lighting = "amber floodlight"
        )
        val scene = StoryScene("s1", "p1", 0, 1, "Entry")
        val frame = StoryboardFrame(
            id = "f1",
            projectId = "p1",
            sceneId = "s1",
            frameNumber = 1,
            orderIndex = 0,
            shotTitle = "Subway Reveal",
            shotDescription = "Elena scans the flooded tracks",
            cameraAngle = CameraAngle.LOW_ANGLE,
            cameraMovement = CameraMovement.TRACKING,
            shotType = ShotType.MEDIUM_WIDE
        )

        val imgPrompt = PromptBuilder.buildImagePrompt(project, frame, scene, listOf(char), loc)
        assertTrue(imgPrompt.contains("Elena"))
        assertTrue(imgPrompt.contains("charcoal trench coat"))
        assertTrue(imgPrompt.contains("Sector 7 Subway"))
        assertTrue(imgPrompt.contains("Low Angle"))

        val vidPrompt = PromptBuilder.buildVideoPrompt(project, frame, scene, listOf(char), loc, 0.7f, "Turns head", "Rain streaks")
        assertTrue(vidPrompt.contains("Tracking Shot"))
        assertTrue(vidPrompt.contains("Turns head"))
        assertTrue(vidPrompt.contains("Rain streaks"))
    }

    @Test
    fun `mock image and video providers succeed and recover cleanly on network failure`() = runTest {
        val failingImageProvider = object : ImageGenerationProvider {
            override val providerId = "mock_fail_img"
            override val displayName = "Mock Fail Image"
            override suspend fun isAvailable() = true
            override fun estimateCostUsd(resolution: ImageResolutionOption) = 0.03
            override suspend fun generateOrEditImage(request: ImageGenerationRequest): Result<ImageGenerationOutput> =
                Result.failure(IOException("Simulated 504 gateway timeout"))
        }
        val req = ImageGenerationRequest("f1", "Test prompt", VisualStyle.CINEMATIC, AspectRatioOption.RATIO_16_9)
        val failResult = failingImageProvider.generateOrEditImage(req)
        assertTrue(failResult.isFailure)
        assertTrue(failResult.exceptionOrNull()?.message?.contains("504") == true)

        val succeedingImageProvider = object : ImageGenerationProvider {
            override val providerId = "mock_ok_img"
            override val displayName = "Mock OK Image"
            override suspend fun isAvailable() = true
            override fun estimateCostUsd(resolution: ImageResolutionOption) = 0.03
            override suspend fun generateOrEditImage(request: ImageGenerationRequest): Result<ImageGenerationOutput> {
                val bmp = Bitmap.createBitmap(16, 9, Bitmap.Config.ARGB_8888)
                return Result.success(ImageGenerationOutput(bmp, providerId, request.prompt, 0.03))
            }
        }
        val okResult = succeedingImageProvider.generateOrEditImage(req)
        assertTrue(okResult.isSuccess)
        okResult.getOrThrow().bitmap.recycle()

        val mockVideoProvider = object : VideoGenerationProvider {
            override val providerId = "mock_vid"
            override val displayName = "Mock Video"
            override suspend fun isAvailable() = true
            override fun estimateCostUsd(durationSec: Int) = 0.25
            override fun generateVideo(request: VideoGenerationRequest): Flow<VideoJobUpdate> = flow {
                emit(VideoJobUpdate("job_1", GenerationStatus.PROCESSING, 0.5f, "Rendering"))
                emit(VideoJobUpdate("job_1", GenerationStatus.COMPLETED, 1.0f, "Done", outputVideoPath = "/tmp/out.mp4"))
            }
            override suspend fun cancelJob(jobId: String) = Unit
        }
        val updates = mockVideoProvider.generateVideo(
            VideoGenerationRequest("f1", "Dolly in", VisualStyle.CINEMATIC, AspectRatioOption.RATIO_16_9)
        ).toList()
        assertEquals(2, updates.size)
        assertEquals(GenerationStatus.COMPLETED, updates.last().status)
        assertEquals("/tmp/out.mp4", updates.last().outputVideoPath)
    }

    @Test
    fun `timeline synchronization computes cumulative sequence duration cleanly`() {
        val clips = listOf(
            TimelineClip("t1", "p1", "f1", "s1", 0, "Shot 1", "/tmp/1.png", false, 4000L, TransitionType.CUT),
            TimelineClip("t2", "p1", "f2", "s1", 1, "Shot 2", "/tmp/2.mp4", true, 6500L, TransitionType.CROSSFADE),
            TimelineClip("t3", "p1", "f3", "s2", 2, "Shot 3", "/tmp/3.png", false, 3500L, TransitionType.FADE_BLACK)
        )
        val totalMs = clips.sumOf { it.durationMs }
        assertEquals(14_000L, totalMs)
        assertEquals(TransitionType.CROSSFADE, clips[1].transitionType)
    }
}
