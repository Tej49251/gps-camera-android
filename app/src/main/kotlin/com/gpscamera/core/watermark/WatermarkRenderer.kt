package com.gpscamera.core.watermark

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.exifinterface.media.ExifInterface
import com.gpscamera.core.common.WatermarkConfig
import com.gpscamera.core.common.WatermarkPosition
import com.gpscamera.core.common.WatermarkStyle
import java.io.File
import java.io.FileOutputStream

object WatermarkRenderer {

    /**
     * Renders [content] onto [sourceJpegFile] in a single decode -> Canvas draw -> JPEG encode pass,
     * writing the upright watermarked image to [destJpegFile]. Returns false on decode/OOM failure.
     */
    fun renderToFile(
        context: Context,
        sourceJpegFile: File,
        destJpegFile: File,
        content: WatermarkContent,
        config: WatermarkConfig,
        jpegQuality: Int
    ): Boolean {
        if (!config.enabled || content.isEmpty) return false

        var bitmap: Bitmap? = null
        return try {
            bitmap = decodeMutableUprightBitmap(sourceJpegFile) ?: return false
            drawWatermark(context, bitmap, content, config)
            FileOutputStream(destJpegFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(50, 100), out)
            }
            true
        } catch (_: OutOfMemoryError) {
            runCatching { destJpegFile.delete() }
            false
        } catch (_: Throwable) {
            runCatching { destJpegFile.delete() }
            false
        } finally {
            bitmap?.recycle()
        }
    }

    private fun decodeMutableUprightBitmap(sourceFile: File): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(sourceFile)
            return ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = true
            }
        }

        val options = BitmapFactory.Options().apply {
            inMutable = true
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(sourceFile.absolutePath, options) ?: return null
        val rotationDegrees = readExifRotationDegrees(sourceFile)
        if (rotationDegrees == 0) {
            return if (decoded.isMutable) {
                decoded
            } else {
                decoded.copy(Bitmap.Config.ARGB_8888, true).also { decoded.recycle() }
            }
        }

        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        val rotated = Bitmap.createBitmap(
            decoded,
            0,
            0,
            decoded.width,
            decoded.height,
            matrix,
            true
        )
        if (rotated !== decoded) {
            decoded.recycle()
        }
        return if (rotated.isMutable) {
            rotated
        } else {
            rotated.copy(Bitmap.Config.ARGB_8888, true).also { rotated.recycle() }
        }
    }

    private fun drawWatermark(
        context: Context,
        bitmap: Bitmap,
        content: WatermarkContent,
        config: WatermarkConfig
    ) {
        val canvas = Canvas(bitmap)
        val metrics = WatermarkFormatter.computeMetrics(
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
            headingScale = config.headingScale
        )

        val headingBaseTypeface = WatermarkFontProvider.headingTypeface(context, config.fontFamily)
        val bodyBaseTypeface = WatermarkFontProvider.bodyTypeface(context, config.fontFamily)
        val isRight = config.position.isRight
        val textAlign = if (isRight) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL

        val headingPaint = createTextPaint(
            baseTypeface = headingBaseTypeface,
            weight = 700,
            sizePx = metrics.headingSizePx,
            color = Color.rgb(250, 251, 253),
            shadowEnabled = config.textShadowEnabled,
            shadowRadius = metrics.bodySizePx * 0.16f
        ).apply {
            if (content.style == WatermarkStyle.TravelStamp) {
                letterSpacing = 0.02f
            }
        }

        val subheadingPaint = createTextPaint(
            baseTypeface = if (content.style == WatermarkStyle.CameraInfo) Typeface.MONOSPACE else bodyBaseTypeface,
            weight = 600,
            sizePx = metrics.subheadingSizePx,
            color = if (content.style == WatermarkStyle.TravelStamp) {
                Color.rgb(148, 240, 224)
            } else {
                Color.rgb(236, 241, 248)
            },
            shadowEnabled = config.textShadowEnabled,
            shadowRadius = metrics.bodySizePx * 0.12f
        ).apply {
            if (content.style == WatermarkStyle.TravelStamp) {
                letterSpacing = 0.08f
            }
        }

        val bodyPaint = createTextPaint(
            baseTypeface = if (content.style == WatermarkStyle.CameraInfo) Typeface.MONOSPACE else bodyBaseTypeface,
            weight = 500,
            sizePx = metrics.bodySizePx,
            color = Color.rgb(220, 226, 235),
            shadowEnabled = config.textShadowEnabled,
            shadowRadius = metrics.bodySizePx * 0.12f
        )

        val extraMinimalLeftAccent = if (content.style == WatermarkStyle.MinimalPhotographer) {
            metrics.separatorThicknessPx * 2.5f + metrics.padHPx * 0.45f
        } else {
            0f
        }
        val padH = if (content.style == WatermarkStyle.MinimalPhotographer) {
            metrics.padHPx * 0.45f
        } else {
            metrics.padHPx
        }
        val padV = if (content.style == WatermarkStyle.MinimalPhotographer) {
            metrics.padVPx * 0.45f
        } else {
            metrics.padVPx
        }

        val maxLayoutWidth = (metrics.maxBoxWidthPx - padH * 2f - extraMinimalLeftAccent)
            .toInt()
            .coerceAtLeast(120)

        val headingLayout = content.heading?.let {
            buildWrappedLayout(it, headingPaint, maxLayoutWidth, textAlign, maxLines = 2)
        }
        val subheadingLayout = content.subheading?.let {
            buildWrappedLayout(it, subheadingPaint, maxLayoutWidth, textAlign, maxLines = 1)
        }
        val detailLayouts = content.detailLines.map { line ->
            buildWrappedLayout(line, bodyPaint, maxLayoutWidth, textAlign, maxLines = 2)
        }

        val layouts = listOfNotNull(headingLayout, subheadingLayout) + detailLayouts
        if (layouts.isEmpty()) return

        var contentMaxWidth = 0f
        layouts.forEach { layout ->
            for (i in 0 until layout.lineCount) {
                val w = layout.getLineWidth(i)
                if (w > contentMaxWidth) contentMaxWidth = w
            }
        }
        contentMaxWidth = contentMaxWidth.coerceAtMost(maxLayoutWidth.toFloat())

        val showSeparator = content.style == WatermarkStyle.MinimalPhotographer ||
            (content.style == WatermarkStyle.CameraInfo && headingLayout != null && detailLayouts.isNotEmpty())
        val separatorGap = if (showSeparator) metrics.lineSpacingPx * 1.3f else 0f

        var totalContentHeight = 0f
        if (headingLayout != null) totalContentHeight += headingLayout.height
        if (showSeparator) totalContentHeight += separatorGap
        if (subheadingLayout != null) {
            if (headingLayout != null && !showSeparator) totalContentHeight += metrics.lineSpacingPx * 0.6f
            totalContentHeight += subheadingLayout.height
        }
        detailLayouts.forEachIndexed { idx, layout ->
            if (idx > 0 || headingLayout != null || subheadingLayout != null) {
                totalContentHeight += metrics.lineSpacingPx
            }
            totalContentHeight += layout.height
        }

        val boxWidth = (contentMaxWidth + padH * 2f + extraMinimalLeftAccent)
            .coerceAtMost(bitmap.width - metrics.marginPx * 2f)
        val boxHeight = (totalContentHeight + padV * 2f)
            .coerceAtMost(bitmap.height - metrics.marginPx * 2f)

        val left = if (isRight) {
            (bitmap.width - metrics.marginPx - boxWidth).coerceAtLeast(metrics.marginPx)
        } else {
            metrics.marginPx
        }
        val top = if (config.position.isTop) {
            metrics.marginPx
        } else {
            (bitmap.height - metrics.marginPx - boxHeight).coerceAtLeast(metrics.marginPx)
        }
        val right = left + boxWidth
        val bottom = top + boxHeight

        // Background rendering per style
        val effectiveAlpha = when (content.style) {
            WatermarkStyle.MinimalPhotographer -> (config.backgroundOpacity * 0.25f).coerceIn(0f, 0.3f)
            WatermarkStyle.TravelStamp -> (config.backgroundOpacity * 0.88f).coerceIn(0f, 0.90f)
            WatermarkStyle.PremiumCard,
            WatermarkStyle.CameraInfo -> config.backgroundOpacity.coerceIn(0f, 0.90f)
        }
        if (effectiveAlpha > 0.01f) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((effectiveAlpha * 255).toInt(), 9, 10, 14)
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(
                RectF(left, top, right, bottom),
                metrics.cornerRadiusPx,
                metrics.cornerRadiusPx,
                bgPaint
            )
        }

        if (content.style == WatermarkStyle.CameraInfo) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(72, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = (metrics.separatorThicknessPx * 0.65f).coerceAtLeast(1.5f)
            }
            canvas.drawRoundRect(
                RectF(left, top, right, bottom),
                metrics.cornerRadiusPx,
                metrics.cornerRadiusPx,
                borderPaint
            )
        }

        if (content.style == WatermarkStyle.MinimalPhotographer) {
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(94, 234, 212)
                style = Paint.Style.FILL
            }
            val barLeft = if (isRight) right - padH - metrics.separatorThicknessPx * 1.4f else left + padH
            canvas.drawRoundRect(
                RectF(
                    barLeft,
                    top + padV,
                    barLeft + metrics.separatorThicknessPx * 1.4f,
                    bottom - padV
                ),
                metrics.separatorThicknessPx,
                metrics.separatorThicknessPx,
                accentPaint
            )
        }

        val textOriginX = if (isRight) {
            right - padH - contentMaxWidth - if (content.style == WatermarkStyle.MinimalPhotographer) extraMinimalLeftAccent else 0f
        } else {
            left + padH + extraMinimalLeftAccent
        }

        // Shift layout drawing start so narrow lines inside maxLayoutWidth align cleanly inside box.
        val layoutOffsetX = if (isRight) {
            (right - padH - (if (content.style == WatermarkStyle.MinimalPhotographer) extraMinimalLeftAccent else 0f)) - maxLayoutWidth
        } else {
            textOriginX
        }

        var cursorY = top + padV
        headingLayout?.let { layout ->
            drawStaticLayout(canvas, layout, layoutOffsetX, cursorY)
            cursorY += layout.height
        }

        if (showSeparator && content.style == WatermarkStyle.CameraInfo) {
            cursorY += separatorGap * 0.45f
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(80, 255, 255, 255)
                strokeWidth = (metrics.separatorThicknessPx * 0.6f).coerceAtLeast(1f)
            }
            canvas.drawLine(left + padH, cursorY, right - padH, cursorY, linePaint)
            cursorY += separatorGap * 0.55f
        } else if (showSeparator) {
            cursorY += separatorGap * 0.35f
        }

        subheadingLayout?.let { layout ->
            if (headingLayout != null && !showSeparator) cursorY += metrics.lineSpacingPx * 0.6f
            drawStaticLayout(canvas, layout, layoutOffsetX, cursorY)
            cursorY += layout.height
        }

        detailLayouts.forEachIndexed { idx, layout ->
            if (idx > 0 || headingLayout != null || subheadingLayout != null) {
                cursorY += metrics.lineSpacingPx
            }
            drawStaticLayout(canvas, layout, layoutOffsetX, cursorY)
            cursorY += layout.height
        }
    }

    private fun createTextPaint(
        baseTypeface: Typeface,
        weight: Int,
        sizePx: Float,
        color: Int,
        shadowEnabled: Boolean,
        shadowRadius: Float
    ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(baseTypeface, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
        fontVariationSettings = "'wght' $weight"
        textSize = sizePx
        this.color = color
        if (shadowEnabled) {
            setShadowLayer(
                shadowRadius.coerceAtLeast(1.5f),
                0f,
                (shadowRadius * 0.45f).coerceAtLeast(1f),
                Color.argb(165, 0, 0, 0)
            )
        }
    }

    private fun buildWrappedLayout(
        text: String,
        paint: TextPaint,
        maxWidthPx: Int,
        alignment: Layout.Alignment,
        maxLines: Int
    ): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidthPx)
            .setAlignment(alignment)
            .setLineSpacing(0f, 1.05f)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

    private fun drawStaticLayout(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun readExifRotationDegrees(file: File): Int {
        val orientation = runCatching {
            ExifInterface(file).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        return when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }
}
