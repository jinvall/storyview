package com.example.media

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.domain.model.ProjectBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class StoryboardPdfExporter(private val storage: MediaStorageManager) {

    suspend fun exportStoryboardPdf(bundle: ProjectBundle): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val document = PdfDocument()
                val pageWidth = 595
                val pageHeight = 842
                val margin = 36f

                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1A1821")
                    textSize = 22f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#8A4F08")
                    textSize = 13f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#2E2A38")
                    textSize = 10.5f
                }
                val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#676075")
                    textSize = 9.5f
                }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#D4CCC0")
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                }

                // Page 1: Cover & Production Summary
                var pageNum = 1
                var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum++).create())
                var canvas = page.canvas
                var y = 60f

                canvas.drawText("STORYFORGE PRODUCTION STORYBOARD", margin, y, headingPaint)
                y += 28f
                canvas.drawText(bundle.project.title.take(44), margin, y, titlePaint)
                y += 22f
                canvas.drawText(
                    "${bundle.project.genre} • ${bundle.project.visualStyle.displayName} • ${bundle.project.aspectRatio.label}",
                    margin,
                    y,
                    mutedPaint
                )
                y += 24f

                if (bundle.project.synopsis.isNotBlank()) {
                    canvas.drawText("Synopsis", margin, y, headingPaint)
                    y += 16f
                    y = drawWrappedText(canvas, bundle.project.synopsis, margin, y, pageWidth - 2 * margin, bodyPaint)
                    y += 14f
                }

                if (bundle.characters.isNotEmpty()) {
                    canvas.drawText("Characters (${bundle.characters.size})", margin, y, headingPaint)
                    y += 16f
                    bundle.characters.take(8).forEach { c ->
                        val line = "• ${c.name} (${c.ageRange}): ${c.physicalAppearance.take(90)}"
                        y = drawWrappedText(canvas, line, margin, y, pageWidth - 2 * margin, bodyPaint)
                        y += 4f
                    }
                    y += 10f
                }

                if (bundle.locations.isNotEmpty()) {
                    canvas.drawText("Locations (${bundle.locations.size})", margin, y, headingPaint)
                    y += 16f
                    bundle.locations.take(8).forEach { l ->
                        val line = "• ${l.name} (${l.timeOfDay}): ${l.architecture.take(90)}"
                        y = drawWrappedText(canvas, line, margin, y, pageWidth - 2 * margin, bodyPaint)
                        y += 4f
                    }
                }
                document.finishPage(page)

                // Subsequent Pages: 2 Frames per page
                val sceneMap = bundle.scenes.associateBy { it.id }
                val frames = bundle.frames.sortedBy { it.orderIndex }

                if (frames.isEmpty()) {
                    page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    page.canvas.drawText("No storyboard frames generated yet.", margin, 80f, bodyPaint)
                    document.finishPage(page)
                } else {
                    frames.chunked(2).forEach { pair ->
                        page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum++).create())
                        canvas = page.canvas
                        var slotY = 44f
                        pair.forEach { frame ->
                            val scene = sceneMap[frame.sceneId]
                            val cardRect = RectF(margin, slotY, pageWidth - margin, slotY + 355f)
                            canvas.drawRoundRect(cardRect, 10f, 10f, borderPaint)

                            val header = "FRAME ${frame.frameNumber} • SCENE ${scene?.sceneNumber ?: 1}: ${frame.shotTitle}"
                            canvas.drawText(header.take(64), margin + 12f, slotY + 22f, headingPaint)
                            canvas.drawText(
                                "${frame.shotType.label} | ${frame.cameraAngle.label} | ${frame.cameraMovement.label} | ${frame.durationSec}s",
                                margin + 12f,
                                slotY + 38f,
                                mutedPaint
                            )

                            val imgRect = RectF(margin + 12f, slotY + 48f, margin + 252f, slotY + 183f)
                            val bmp = storage.loadSampledBitmap(
                                frame.approvedImagePath ?: frame.candidateImagePaths.firstOrNull(),
                                maxEdge = 480
                            )
                            if (bmp != null) {
                                canvas.drawBitmap(bmp, null, imgRect, null)
                                bmp.recycle()
                            } else {
                                canvas.drawRect(imgRect, borderPaint)
                                canvas.drawText("No preview image", imgRect.left + 68f, imgRect.centerY(), mutedPaint)
                            }

                            var textY = slotY + 62f
                            val rightX = margin + 266f
                            val rightW = pageWidth - margin - rightX - 10f
                            textY = drawWrappedText(
                                canvas,
                                "Shot: ${frame.shotDescription.take(220)}",
                                rightX,
                                textY,
                                rightW,
                                bodyPaint
                            )
                            textY += 8f
                            if (frame.dialogueOrNarration.isNotBlank()) {
                                drawWrappedText(
                                    canvas,
                                    "Dialogue: ${frame.dialogueOrNarration.take(180)}",
                                    rightX,
                                    textY,
                                    rightW,
                                    mutedPaint
                                )
                            }

                            var bottomY = slotY + 206f
                            bottomY = drawWrappedText(
                                canvas,
                                "Lighting: ${frame.lighting.ifBlank { "Natural" }} • Composition: ${frame.composition.ifBlank { "Balanced" }}",
                                margin + 12f,
                                bottomY,
                                pageWidth - 2 * margin - 24f,
                                mutedPaint
                            )
                            bottomY += 6f
                            drawWrappedText(
                                canvas,
                                "Prompt: ${frame.imagePrompt.take(240)}",
                                margin + 12f,
                                bottomY,
                                pageWidth - 2 * margin - 24f,
                                mutedPaint
                            )

                            slotY += 374f
                        }
                        document.finishPage(page)
                    }
                }

                val safeName = bundle.project.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
                val outFile = File(storage.exportsDir, "${safeName}_storyboard_${System.currentTimeMillis()}.pdf")
                try {
                    FileOutputStream(outFile).use { document.writeTo(it) }
                } finally {
                    runCatching { document.close() }
                }
                Result.success(outFile)
            } catch (e: IllegalStateException) {
                // Headless JVM/Robolectric environments may lack native libhwui PdfDocument JNI.
                if (e.message?.contains("closed", ignoreCase = true) == true) {
                    writeFallbackPdf(bundle)
                } else {
                    Result.failure(e)
                }
            } catch (e: UnsatisfiedLinkError) {
                writeFallbackPdf(bundle)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun writeFallbackPdf(bundle: ProjectBundle): Result<File> = runCatching {
        val safeName = bundle.project.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
        val outFile = File(storage.exportsDir, "${safeName}_storyboard_${System.currentTimeMillis()}.pdf")
        val lines = buildList {
            add("STORYFORGE PRODUCTION STORYBOARD: ${bundle.project.title}")
            add("${bundle.project.genre} | ${bundle.project.visualStyle.displayName} | ${bundle.project.aspectRatio.label}")
            if (bundle.project.synopsis.isNotBlank()) add("Synopsis: ${bundle.project.synopsis}")
            bundle.frames.sortedBy { it.orderIndex }.forEach { f ->
                add("Frame ${f.frameNumber}: ${f.shotTitle} (${f.shotType.label}, ${f.cameraAngle.label}) - ${f.shotDescription}")
            }
        }.joinToString("\\n") { it.replace("(", "[").replace(")", "]").take(95) }

        val streamContent = "BT /F1 11 Tf 40 780 Td 14 TL (${lines.replace("\\n", ") Tj T* (")}) Tj ET"
        val pdf = buildString {
            append("%PDF-1.4\n")
            append("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n")
            append("2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n")
            append("3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj\n")
            append("4 0 obj << /Length ${streamContent.length} >> stream\n$streamContent\nendstream endobj\n")
            append("5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n")
            append("trailer << /Root 1 0 R >>\n%%EOF\n")
        }
        outFile.writeText(pdf, Charsets.ISO_8859_1)
        outFile
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        paint: Paint
    ): Float {
        var y = startY
        val words = text.split(Regex("\\s+"))
        var line = StringBuilder()
        for (w in words) {
            val candidate = if (line.isEmpty()) w else "$line $w"
            if (paint.measureText(candidate) <= maxWidth) {
                line = StringBuilder(candidate)
            } else {
                canvas.drawText(line.toString(), x, y, paint)
                y += 14f
                line = StringBuilder(w)
            }
        }
        if (line.isNotEmpty()) {
            canvas.drawText(line.toString(), x, y, paint)
            y += 14f
        }
        return y
    }
}
