package com.example.media

import android.content.Context
import android.net.Uri
import com.example.domain.model.ProjectBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ProjectArchiveManager(
    private val context: Context,
    private val storage: MediaStorageManager
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun exportProjectArchiveZip(bundle: ProjectBundle): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val safeName = bundle.project.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
                val outFile = File(storage.exportsDir, "${safeName}_archive_${System.currentTimeMillis()}.zip")
                ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zip ->
                    zip.putNextEntry(ZipEntry("project_bundle.json"))
                    zip.write(json.encodeToString(bundle).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()

                    val referencedPaths = buildSet {
                        bundle.frames.forEach { f ->
                            f.approvedImagePath?.let { add(it) }
                            f.videoClipPath?.let { add(it) }
                            f.audioPath?.let { add(it) }
                        }
                        bundle.characters.forEach { it.canonicalReferencePath?.let { p -> add(p) } }
                        bundle.locations.forEach { it.referenceImagePath?.let { p -> add(p) } }
                    }
                    referencedPaths.forEach { path ->
                        val f = File(path)
                        if (f.exists() && f.isFile) {
                            zip.putNextEntry(ZipEntry("media/${f.name}"))
                            f.inputStream().use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                }
                Result.success(outFile)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun exportImageSequenceZip(bundle: ProjectBundle): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val framesWithImages = bundle.frames.sortedBy { it.orderIndex }
                    .mapNotNull { f ->
                        val p = f.approvedImagePath ?: f.candidateImagePaths.firstOrNull()
                        p?.let { File(it) }?.takeIf { it.exists() }?.let { f to it }
                    }
                if (framesWithImages.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("No generated frame images available to export."))
                }
                val safeName = bundle.project.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
                val outFile = File(storage.exportsDir, "${safeName}_image_sequence_${System.currentTimeMillis()}.zip")
                ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zip ->
                    framesWithImages.forEach { (frame, file) ->
                        val num = frame.frameNumber.toString().padStart(3, '0')
                        val ext = file.extension.ifBlank { "png" }
                        zip.putNextEntry(ZipEntry("frame_${num}_${frame.shotTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(20)}.$ext"))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
                Result.success(outFile)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun importProjectArchive(uri: Uri): Result<ProjectBundle> =
        withContext(Dispatchers.IO) {
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure(IllegalStateException("Unable to read selected archive."))

                var bundleJson: String? = null
                val importedMediaMap = mutableMapOf<String, String>()
                val rawBytes = input.use { it.readBytes() }
                val asText = rawBytes.toString(Charsets.UTF_8).trimStart()

                if (asText.startsWith("{")) {
                    bundleJson = asText
                } else {
                    ZipInputStream(rawBytes.inputStream()).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            if (entry.name == "project_bundle.json") {
                                bundleJson = zip.readBytes().toString(Charsets.UTF_8)
                            } else if (entry.name.startsWith("media/") && !entry.isDirectory) {
                                val safeLeaf = File(entry.name).name
                                val destDir = when {
                                    safeLeaf.endsWith(".mp4") -> storage.videosDir
                                    safeLeaf.endsWith(".wav") || safeLeaf.endsWith(".mp3") -> storage.audioDir
                                    else -> storage.imagesDir
                                }
                                val destFile = File(destDir, "imp_${System.currentTimeMillis()}_$safeLeaf")
                                destFile.writeBytes(zip.readBytes())
                                importedMediaMap[safeLeaf] = destFile.absolutePath
                            }
                            entry = zip.nextEntry
                        }
                    }
                }

                val parsed = json.decodeFromString<ProjectBundle>(
                    bundleJson ?: return@withContext Result.failure(
                        IllegalStateException("Archive does not contain project_bundle.json")
                    )
                )

                fun remap(oldPath: String?): String? {
                    if (oldPath.isNullOrBlank()) return null
                    val leaf = File(oldPath).name
                    return importedMediaMap[leaf] ?: oldPath.takeIf { File(it).exists() }
                }

                val remapped = parsed.copy(
                    characters = parsed.characters.map { c ->
                        c.copy(
                            canonicalReferencePath = remap(c.canonicalReferencePath),
                            referenceImagePaths = c.referenceImagePaths.mapNotNull(::remap)
                        )
                    },
                    locations = parsed.locations.map { l ->
                        l.copy(referenceImagePath = remap(l.referenceImagePath))
                    },
                    frames = parsed.frames.map { f ->
                        f.copy(
                            approvedImagePath = remap(f.approvedImagePath),
                            candidateImagePaths = f.candidateImagePaths.mapNotNull(::remap),
                            videoClipPath = remap(f.videoClipPath),
                            audioPath = remap(f.audioPath)
                        )
                    },
                    timelineClips = parsed.timelineClips.map { t ->
                        t.copy(
                            mediaPath = remap(t.mediaPath).orEmpty(),
                            narrationPath = remap(t.narrationPath)
                        )
                    }
                )
                Result.success(remapped)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
