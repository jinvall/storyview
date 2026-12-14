package com.example.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.ImageResolutionOption
import com.example.domain.model.VisualStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Explicit, 100% free ($0.00) on-device Storyboard Pre-Viz Slate renderer.
 * Generates aspect-ratio-accurate framing slates, character turnaround cards, and location plates
 * so the full storyboard-to-MP4-to-export pipeline works out of the box without cloud billing.
 */
class LocalPreVizSlateProvider : ImageGenerationProvider {

    override val providerId: String = PROVIDER_ID
    override val displayName: String = "On-Device Pre-Viz Slate (100% Free)"

    override suspend fun isAvailable(): Boolean = true

    override fun estimateCostUsd(resolution: ImageResolutionOption): Double = 0.0

    override suspend fun generateOrEditImage(
        request: ImageGenerationRequest
    ): Result<ImageGenerationOutput> = withContext(Dispatchers.Default) {
        runCatching {
            val (width, height) = dimensionsFor(request.aspectRatio)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            val palette = paletteFor(request.style)
            drawBackdrop(canvas, width, height, palette, request.baseImageForEdit)

            val kind = classifyRequest(request)
            drawCompositionGuides(canvas, width, height, palette.accent, kind)
            drawHeaderBar(canvas, width, palette, kind, request.style, request.aspectRatio)
            drawPromptSlateBox(canvas, width, height, palette, request.prompt, request.referenceNotes)
            drawReferenceSwatches(canvas, width, height, palette, request.referenceBitmaps)
            drawFooterBar(canvas, width, height, palette, request.referenceBitmaps.size)

            ImageGenerationOutput(
                bitmap = bitmap,
                providerId = providerId,
                resolvedPrompt = request.prompt,
                estimatedCostUsd = 0.0
            )
        }
    }

    private enum class SlateKind(val badge: String) {
        CHARACTER("CHARACTER TURNAROUND"),
        LOCATION("ENVIRONMENT PLATE"),
        STORYBOARD("STORYBOARD SHOT SLATE")
    }

    private data class SlatePalette(
        val bgTop: Int,
        val bgBottom: Int,
        val accent: Int,
        val secondary: Int,
        val panelBg: Int,
        val textPrimary: Int,
        val textMuted: Int
    )

    private fun classifyRequest(request: ImageGenerationRequest): SlateKind {
        val lower = request.prompt.lowercase()
        return when {
            request.frameId.startsWith("char_") || lower.startsWith("character design") -> SlateKind.CHARACTER
            request.frameId.startsWith("loc_") || lower.startsWith("architectural environment") -> SlateKind.LOCATION
            else -> SlateKind.STORYBOARD
        }
    }

    private fun dimensionsFor(aspectRatio: AspectRatioOption): Pair<Int, Int> = when (aspectRatio) {
        AspectRatioOption.RATIO_16_9 -> 1280 to 720
        AspectRatioOption.RATIO_21_9 -> 1280 to 548
        AspectRatioOption.RATIO_4_3 -> 960 to 720
        AspectRatioOption.RATIO_1_1 -> 1024 to 1024
        AspectRatioOption.RATIO_9_16 -> 720 to 1280
        AspectRatioOption.RATIO_3_4 -> 768 to 1024
    }

    private fun paletteFor(style: VisualStyle): SlatePalette = when (style) {
        VisualStyle.NOIR -> SlatePalette(
            bgTop = Color.rgb(16, 20, 28),
            bgBottom = Color.rgb(8, 10, 15),
            accent = Color.rgb(198, 212, 232),
            secondary = Color.rgb(245, 194, 107),
            panelBg = Color.argb(205, 14, 18, 26),
            textPrimary = Color.rgb(240, 244, 250),
            textMuted = Color.rgb(166, 178, 196)
        )
        VisualStyle.ILLUSTRATED, VisualStyle.COMIC -> SlatePalette(
            bgTop = Color.rgb(24, 18, 48),
            bgBottom = Color.rgb(10, 18, 34),
            accent = Color.rgb(0, 224, 216),
            secondary = Color.rgb(255, 118, 166),
            panelBg = Color.argb(205, 15, 14, 34),
            textPrimary = Color.rgb(242, 248, 255),
            textMuted = Color.rgb(174, 196, 220)
        )
        VisualStyle.WATERCOLOR -> SlatePalette(
            bgTop = Color.rgb(44, 34, 28),
            bgBottom = Color.rgb(24, 18, 14),
            accent = Color.rgb(235, 186, 120),
            secondary = Color.rgb(144, 209, 188),
            panelBg = Color.argb(205, 32, 24, 18),
            textPrimary = Color.rgb(250, 240, 224),
            textMuted = Color.rgb(212, 188, 158)
        )
        VisualStyle.ANIME -> SlatePalette(
            bgTop = Color.rgb(22, 42, 58),
            bgBottom = Color.rgb(16, 24, 36),
            accent = Color.rgb(118, 224, 192),
            secondary = Color.rgb(255, 199, 115),
            panelBg = Color.argb(205, 16, 28, 40),
            textPrimary = Color.rgb(244, 250, 248),
            textMuted = Color.rgb(180, 206, 214)
        )
        VisualStyle.DOCUMENTARY -> SlatePalette(
            bgTop = Color.rgb(30, 34, 38),
            bgBottom = Color.rgb(18, 20, 24),
            accent = Color.rgb(226, 232, 240),
            secondary = Color.rgb(156, 196, 255),
            panelBg = Color.argb(205, 22, 24, 28),
            textPrimary = Color.rgb(246, 247, 249),
            textMuted = Color.rgb(186, 192, 200)
        )
        VisualStyle.CINEMATIC, VisualStyle.PHOTOREALISTIC -> SlatePalette(
            bgTop = Color.rgb(20, 28, 44),
            bgBottom = Color.rgb(10, 14, 22),
            accent = Color.rgb(245, 184, 65),
            secondary = Color.rgb(96, 206, 250),
            panelBg = Color.argb(205, 14, 18, 28),
            textPrimary = Color.rgb(244, 247, 252),
            textMuted = Color.rgb(176, 188, 208)
        )
    }

    private fun drawBackdrop(
        canvas: Canvas,
        width: Int,
        height: Int,
        palette: SlatePalette,
        baseImage: Bitmap?
    ) {
        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f,
                0f,
                width.toFloat(),
                height.toFloat(),
                palette.bgTop,
                palette.bgBottom,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        if (baseImage != null && !baseImage.isRecycled) {
            val dst = Rect(0, 0, width, height)
            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = 115
            }
            canvas.drawBitmap(baseImage, null, dst, bmpPaint)
            val veil = Paint().apply { color = Color.argb(120, 8, 10, 16) }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), veil)
        }
    }

    private fun drawCompositionGuides(
        canvas: Canvas,
        width: Int,
        height: Int,
        accent: Int,
        kind: SlateKind
    ) {
        val margin = minOf(width, height) * 0.055f
        val left = margin
        val top = margin
        val right = width - margin
        val bottom = height - margin

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(55, Color.red(accent), Color.green(accent), Color.blue(accent))
            strokeWidth = 2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }

        when (kind) {
            SlateKind.CHARACTER -> {
                val cx = width / 2f
                val cy = height * 0.44f
                val rHead = minOf(width, height) * 0.11f
                canvas.drawCircle(cx, cy - rHead * 1.15f, rHead, gridPaint)
                val bodyRect = RectF(cx - rHead * 1.9f, cy - rHead * 0.05f, cx + rHead * 1.9f, cy + rHead * 2.4f)
                canvas.drawArc(bodyRect, 180f, 180f, false, gridPaint)
                canvas.drawLine(cx, top, cx, bottom, gridPaint)
            }
            SlateKind.LOCATION -> {
                val horizonY = height * 0.45f
                canvas.drawLine(left, horizonY, right, horizonY, gridPaint)
                canvas.drawLine(width / 2f, horizonY, left, top, gridPaint)
                canvas.drawLine(width / 2f, horizonY, right, top, gridPaint)
                canvas.drawLine(width / 2f, horizonY, left, bottom, gridPaint)
                canvas.drawLine(width / 2f, horizonY, right, bottom, gridPaint)
            }
            SlateKind.STORYBOARD -> {
                val thirdW = (right - left) / 3f
                val thirdH = (bottom - top) / 3f
                canvas.drawLine(left + thirdW, top, left + thirdW, bottom, gridPaint)
                canvas.drawLine(left + thirdW * 2f, top, left + thirdW * 2f, bottom, gridPaint)
                canvas.drawLine(left, top + thirdH, right, top + thirdH, gridPaint)
                canvas.drawLine(left, top + thirdH * 2f, right, top + thirdH * 2f, gridPaint)
                canvas.drawCircle(width / 2f, height / 2f, minOf(width, height) * 0.08f, gridPaint)
            }
        }

        val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            strokeWidth = 4f
            style = Paint.Style.STROKE
        }
        val arm = minOf(width, height) * 0.04f
        // Top-left, top-right, bottom-left, bottom-right reticle brackets
        canvas.drawLine(left, top, left + arm, top, cornerPaint)
        canvas.drawLine(left, top, left, top + arm, cornerPaint)
        canvas.drawLine(right - arm, top, right, top, cornerPaint)
        canvas.drawLine(right, top, right, top + arm, cornerPaint)
        canvas.drawLine(left, bottom, left + arm, bottom, cornerPaint)
        canvas.drawLine(left, bottom - arm, left, bottom, cornerPaint)
        canvas.drawLine(right - arm, bottom, right, bottom, cornerPaint)
        canvas.drawLine(right, bottom - arm, right, bottom, cornerPaint)
    }

    private fun drawHeaderBar(
        canvas: Canvas,
        width: Int,
        palette: SlatePalette,
        kind: SlateKind,
        style: VisualStyle,
        aspectRatio: AspectRatioOption
    ) {
        val scale = (width / 1000f).coerceIn(0.75f, 1.3f)
        val pad = 34f * scale
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(12, 16, 22)
            textSize = 22f * scale
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val label = " ${kind.badge} "
        val labelWidth = textPaint.measureText(label) + 22f * scale
        val badgeRect = RectF(pad, pad, pad + labelWidth, pad + 38f * scale)
        canvas.drawRoundRect(badgeRect, 10f * scale, 10f * scale, badgePaint)
        canvas.drawText(label, badgeRect.left + 10f * scale, badgeRect.bottom - 11f * scale, textPaint)

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textMuted
            textSize = 22f * scale
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(
            "${style.displayName} • ${aspectRatio.label}",
            width - pad,
            pad + 27f * scale,
            metaPaint
        )
    }

    private fun drawPromptSlateBox(
        canvas: Canvas,
        width: Int,
        height: Int,
        palette: SlatePalette,
        prompt: String,
        referenceNotes: String
    ) {
        val scale = (width / 1000f).coerceIn(0.72f, 1.3f)
        val horizontalPad = width * 0.08f
        val boxTop = height * 0.24f
        val boxBottom = height * 0.77f
        val boxRect = RectF(horizontalPad, boxTop, width - horizontalPad, boxBottom)

        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.panelBg }
        canvas.drawRoundRect(boxRect, 20f * scale, 20f * scale, boxPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, Color.red(palette.secondary), Color.green(palette.secondary), Color.blue(palette.secondary))
            strokeWidth = 2.5f
            style = Paint.Style.STROKE
        }
        canvas.drawRoundRect(boxRect, 20f * scale, 20f * scale, borderPaint)

        val innerPad = 28f * scale
        val contentWidth = (boxRect.width() - innerPad * 2).toInt().coerceAtLeast(120)
        val combinedText = buildString {
            append(prompt.trim().take(360))
            if (referenceNotes.isNotBlank()) {
                append("\n\nRefs: ")
                append(referenceNotes.trim().take(120))
            }
        }.ifBlank { "Storyboard framing slate" }

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary
            textSize = (minOf(width, height) * 0.035f).coerceIn(20f, 32f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val layout = StaticLayout.Builder
            .obtain(combinedText, 0, combinedText.length, textPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(6f * scale, 1.15f)
            .setMaxLines(((boxRect.height() - innerPad * 2) / (textPaint.textSize * 1.35f)).toInt().coerceIn(3, 12))
            .build()

        canvas.save()
        canvas.translate(boxRect.left + innerPad, boxRect.top + innerPad)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawReferenceSwatches(
        canvas: Canvas,
        width: Int,
        height: Int,
        palette: SlatePalette,
        references: List<Bitmap>
    ) {
        if (references.isEmpty()) return
        val thumbSize = (minOf(width, height) * 0.11f).toInt().coerceIn(48, 110)
        val gap = 12
        val marginRight = (width * 0.055f).toInt()
        val bottomY = (height * 0.90f).toInt()
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accent
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        references.take(3).forEachIndexed { idx, bmp ->
            if (!bmp.isRecycled) {
                val x = marginRight + idx * (thumbSize + gap)
                val dst = Rect(x, bottomY - thumbSize, x + thumbSize, bottomY)
                canvas.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.drawRect(dst, borderPaint)
            }
        }
    }

    private fun drawFooterBar(
        canvas: Canvas,
        width: Int,
        height: Int,
        palette: SlatePalette,
        refCount: Int
    ) {
        val scale = (width / 1000f).coerceIn(0.75f, 1.3f)
        val pad = 34f * scale
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.secondary
            textSize = 20f * scale
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val refNote = if (refCount > 0) " • $refCount REF(S) ATTACHED" else ""
        canvas.drawText(
            "PRE-VIZ SLATE • \$0 ON-DEVICE$refNote",
            width - pad,
            height - pad,
            footerPaint
        )
    }

    companion object {
        const val PROVIDER_ID = "local_previz_slate"
    }
}
