package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.StoryForgeRepository
import com.example.data.local.StoryForgeDatabase
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CharacterProfile
import com.example.domain.model.LocationProfile
import com.example.domain.model.ProjectBundle
import com.example.domain.model.StoryProject
import com.example.domain.model.StoryScene
import com.example.domain.model.StoryboardFrame
import com.example.domain.model.VisualStyle
import com.example.media.DocumentImporter
import com.example.media.MediaStorageManager
import com.example.media.ProjectArchiveManager
import com.example.media.StoryboardPdfExporter
import com.example.ui.auth.AuthScreen
import com.example.ui.theme.StoryForgeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: StoryForgeDatabase
    private lateinit var repository: StoryForgeRepository
    private lateinit var storage: MediaStorageManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, StoryForgeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = StoryForgeRepository(db.dao(), cloudSync = null)
        storage = MediaStorageManager(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app_name matches StoryForge`() {
        assertEquals("StoryForge", context.getString(R.string.app_name))
    }

    @Test
    fun `room persistence saves project storyboard and reorders scenes and frames`() = runTest {
        val project = repository.createProject(
            userId = "user_test",
            title = "Neon Rain",
            rawStoryText = "INT. STATION - NIGHT",
            visualStyle = VisualStyle.CINEMATIC,
            aspectRatio = AspectRatioOption.RATIO_16_9
        )
        val scene1 = StoryScene("s1", project.id, 0, 1, "Platform", locationName = "Subway")
        val scene2 = StoryScene("s2", project.id, 1, 2, "Rooftop", locationName = "Tower")
        val f1 = StoryboardFrame("f1", project.id, "s1", 1, 0, "Wide Entry", "Elena steps onto the platform.")
        val f2 = StoryboardFrame("f2", project.id, "s2", 2, 1, "Skyline Reveal", "Distant towers glow through mist.")

        repository.saveGeneratedStoryboard(
            project = project,
            characters = listOf(CharacterProfile("c1", project.id, "Elena")),
            locations = listOf(LocationProfile("l1", project.id, "Subway")),
            scenes = listOf(scene1, scene2),
            frames = listOf(f1, f2)
        )

        repository.moveFrame(project.id, 0, 1)
        val bundle = repository.observeProjectBundle(project.id).first()
        assertNotNull(bundle)
        assertEquals(2, bundle!!.frames.size)
        assertEquals("f2", bundle.frames[0].id)
        assertEquals(1, bundle.frames[0].frameNumber)
        assertEquals("f1", bundle.frames[1].id)
        assertEquals(2, bundle.frames[1].frameNumber)

        val duplicated = repository.duplicateProject(project.id, "user_test")
        assertNotNull(duplicated)
        assertTrue(duplicated!!.title.contains("Copy"))
    }

    @Test
    fun `pdf exporter and project archive manager export and reimport bundle`() = runTest {
        val bmp = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888)
        val (imgPath, _) = storage.saveGeneratedBitmap(bmp, "unit_frame")
        bmp.recycle()

        val project = StoryProject("p_exp", "user_test", "Export Test", synopsis = "A lone watchman guards the beacon.")
        val frame = StoryboardFrame(
            id = "f_exp",
            projectId = project.id,
            sceneId = "s_exp",
            frameNumber = 1,
            orderIndex = 0,
            shotTitle = "Beacon Establishing",
            shotDescription = "Wide shot of timber watchtower",
            approvedImagePath = imgPath
        )
        val bundle = ProjectBundle(
            project = project,
            characters = listOf(CharacterProfile("c_exp", project.id, "Tomas", physicalAppearance = "Weathered hiker")),
            locations = listOf(LocationProfile("l_exp", project.id, "Watchtower", architecture = "Timber lookout")),
            scenes = listOf(StoryScene("s_exp", project.id, 0, 1, "Dusk Watch")),
            frames = listOf(frame)
        )

        val pdfResult = StoryboardPdfExporter(storage).exportStoryboardPdf(bundle)
        assertTrue("PDF export failed: ${pdfResult.exceptionOrNull()}", pdfResult.isSuccess)
        val pdfFile = pdfResult.getOrThrow()
        assertTrue(pdfFile.exists() && pdfFile.length() > 200L)

        val archiveMgr = ProjectArchiveManager(context, storage)
        val zipRes = archiveMgr.exportProjectArchiveZip(bundle)
        assertTrue(zipRes.isSuccess)
        val zipFile = zipRes.getOrThrow()
        assertTrue(zipFile.exists() && zipFile.length() > 200L)

        val reimported = archiveMgr.importProjectArchive(Uri.fromFile(zipFile))
        assertTrue(reimported.isSuccess)
        assertEquals("Export Test", reimported.getOrThrow().project.title)
        assertNotNull(reimported.getOrThrow().frames.first().approvedImagePath)
        assertTrue(File(reimported.getOrThrow().frames.first().approvedImagePath!!).exists())
    }

    @Test
    fun `document importer extracts docx fdx and pdf text`() {
        // DOCX
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(
                """<w:document><w:body><w:p><w:r><w:t>INT. LAB - NIGHT</w:t></w:r></w:p><w:p><w:r><w:t>Elena activates the console.</w:t></w:r></w:p></w:body></w:document>"""
                    .toByteArray()
            )
            zip.closeEntry()
        }
        val docxText = DocumentImporter.extractDocxText(ByteArrayInputStream(baos.toByteArray()))
        assertTrue(docxText.contains("INT. LAB - NIGHT"))
        assertTrue(docxText.contains("Elena activates the console."))

        // FDX
        val fdxXml = """<FinalDraft><Content><Paragraph><Text>EXT. HARBOR - DAWN</Text></Paragraph></Content></FinalDraft>"""
        val fdxText = DocumentImporter.extractFdxText(ByteArrayInputStream(fdxXml.toByteArray()))
        assertTrue(fdxText.contains("EXT. HARBOR - DAWN"))

        // PDF content stream
        val pdfRaw = "%PDF-1.4\nBT /F1 12 Tf (INT. SUBWAY PLATFORM - NIGHT) Tj ET\n"
        val pdfText = DocumentImporter.extractPdfText(ByteArrayInputStream(pdfRaw.toByteArray()))
        assertTrue(pdfText.contains("INT. SUBWAY PLATFORM - NIGHT"))
    }

    @Test
    fun `auth screen renders interactive google sign in button`() {
        composeRule.setContent {
            StoryForgeTheme(darkTheme = true) {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()
    }
}
