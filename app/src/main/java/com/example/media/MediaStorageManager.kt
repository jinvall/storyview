package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class MediaStorageManager(private val context: Context) {

    val rootDir: File by lazy {
        File(context.filesDir, "storyforge").apply { mkdirs() }
    }

    val imagesDir: File by lazy {
        File(rootDir, "images").apply { mkdirs() }
    }

    val thumbnailsDir: File by lazy {
        File(rootDir, "thumbnails").apply { mkdirs() }
    }

    val videosDir: File by lazy {
        File(rootDir, "videos").apply { mkdirs() }
    }

    val audioDir: File by lazy {
        File(rootDir, "audio").apply { mkdirs() }
    }

    val exportsDir: File by lazy {
        File(rootDir, "exports").apply { mkdirs() }
    }

    suspend fun saveGeneratedBitmap(
        bitmap: Bitmap,
        prefix: String
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val id = "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        val fullFile = File(imagesDir, "$id.png")
        FileOutputStream(fullFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }

        val thumb = createThumbnailBitmap(bitmap, maxWidth = 420)
        val thumbFile = File(thumbnailsDir, "${id}_thumb.jpg")
        FileOutputStream(thumbFile).use { out ->
            thumb.compress(Bitmap.CompressFormat.JPEG, 85, out)
        }
        fullFile.absolutePath to thumbFile.absolutePath
    }

    suspend fun importImageFromUri(uri: Uri, prefix: String): Pair<String, String>? =
        withContext(Dispatchers.IO) {
            runCatching {
                val input = context.contentResolver.openInputStream(uri) ?: return@withContext null
                val rawBytes = input.use { it.readBytes() }
                val decoded = decodeSampledBitmap(rawBytes, reqWidth = 1440, reqHeight = 1440)
                    ?: return@withContext null
                saveGeneratedBitmap(decoded, prefix)
            }.getOrNull()
        }

    fun loadSampledBitmap(path: String?, maxEdge: Int = 768): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val inSample = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxEdge, maxEdge)
        val opts = BitmapFactory.Options().apply { inSampleSize = inSample }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun decodeSampledBitmap(bytes: ByteArray, reqWidth: Int, reqHeight: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, reqWidth, reqHeight)
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun createThumbnailBitmap(source: Bitmap, maxWidth: Int): Bitmap {
        if (source.width <= maxWidth) return source
        val ratio = maxWidth.toFloat() / source.width.toFloat()
        val targetH = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, maxWidth, targetH, true)
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfH = height / 2
            val halfW = width / 2
            while ((halfH / inSampleSize) >= reqHeight && (halfW / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
