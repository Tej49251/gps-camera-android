package com.gpscamera.core.watermark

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
import androidx.exifinterface.media.ExifInterface
import com.gpscamera.core.common.WatermarkPosition
import java.io.File
import java.io.FileOutputStream

object WatermarkRenderer {

    /**
     * Renders [lines] onto [sourceJpegFile] in a single decode -> Canvas draw -> JPEG encode pass,
     * writing the upright watermarked image to [destJpegFile]. Returns false on decode/OOM failure.
     */
    fun renderToFile(
        sourceJpegFile: File,
        destJpegFile: File,
        lines: List<WatermarkLine>,
        position: WatermarkPosition,
        textScale: Float,
        jpegQuality: Int
    ): Boolean {
        if (lines.isEmpty()) return false

        var bitmap: Bitmap? = null
        return try {
            bitmap = decodeMutableUprightBitmap(sourceJpegFile) ?: return false
            drawWatermark(bitmap, lines, position, textScale)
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
        bitmap: Bitmap,
        lines: List<WatermarkLine>,
        position: WatermarkPosition,
        textScale: Float
    ) {
        val canvas = Canvas(bitmap)
        val metrics = WatermarkFormatter.computeMetrics(
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
            textScale = textScale
        )

        val defaultTypeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val boldTypeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        val monoTypeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = metrics.textSizePx
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(148, 0, 0, 0)
            style = Paint.Style.FILL
        }

        val maxBoxWidth = bitmap.width * 0.78f
        val maxContentWidth = (maxBoxWidth - metrics.padHPx * 2f).coerceAtLeast(100f)

        var measuredMaxWidth = 0f
        val lineHeights = FloatArray(lines.size)
        val lineAscents = FloatArray(lines.size)
        val ellipsizedLines = ArrayList<String>(lines.size)

        lines.forEachIndexed { index, line ->
            applyPaintForLine(textPaint, line, metrics.textSizePx, defaultTypeface, boldTypeface, monoTypeface)
            val ellipsized = ellipsizeToWidth(line.text, textPaint, maxContentWidth)
            ellipsizedLines.add(ellipsized)
            val width = textPaint.measureText(ellipsized)
            if (width > measuredMaxWidth) measuredMaxWidth = width
            val fm = textPaint.fontMetrics
            lineAscents[index] = -fm.ascent
            lineHeights[index] = fm.descent - fm.ascent
        }

        val boxWidth = (measuredMaxWidth + metrics.padHPx * 2f).coerceAtMost(maxBoxWidth)
        val totalTextHeight = lineHeights.sum() + metrics.lineSpacingPx * (lines.size - 1).coerceAtLeast(0)
        val boxHeight = totalTextHeight + metrics.padVPx * 2f

        val left = if (position == WatermarkPosition.BottomRight) {
            (bitmap.width - metrics.marginPx - boxWidth).coerceAtLeast(metrics.marginPx)
        } else {
            metrics.marginPx
        }
        val bottom = (bitmap.height - metrics.marginPx).coerceAtLeast(boxHeight + metrics.marginPx)
        val top = bottom - boxHeight
        val right = left + boxWidth

        canvas.drawRoundRect(
            RectF(left, top, right, bottom),
            metrics.cornerRadiusPx,
            metrics.cornerRadiusPx,
            bgPaint
        )

        var cursorY = top + metrics.padVPx
        lines.forEachIndexed { index, line ->
            applyPaintForLine(textPaint, line, metrics.textSizePx, defaultTypeface, boldTypeface, monoTypeface)
            val text = ellipsizedLines[index]
            val baseline = cursorY + lineAscents[index]
            val x = if (position == WatermarkPosition.BottomRight) {
                right - metrics.padHPx - textPaint.measureText(text)
            } else {
                left + metrics.padHPx
            }
            canvas.drawText(text, x, baseline, textPaint)
            cursorY += lineHeights[index] + metrics.lineSpacingPx
        }
    }

    private fun applyPaintForLine(
        paint: Paint,
        line: WatermarkLine,
        baseSizePx: Float,
        defaultTypeface: Typeface,
        boldTypeface: Typeface,
        monoTypeface: Typeface
    ) {
        paint.typeface = when {
            line.isMonospace -> monoTypeface
            line.isPrimary -> boldTypeface
            else -> defaultTypeface
        }
        paint.textSize = if (line.isPrimary) baseSizePx * 1.04f else baseSizePx * 0.94f
        paint.color = if (line.isPrimary) {
            Color.rgb(245, 247, 250)
        } else {
            Color.rgb(218, 224, 232)
        }
    }

    private fun ellipsizeToWidth(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "..."
        val count = paint.breakText(
            text,
            true,
            (maxWidth - paint.measureText(ellipsis)).coerceAtLeast(10f),
            null
        )
        return if (count <= 0) ellipsis else text.substring(0, count).trimEnd() + ellipsis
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
