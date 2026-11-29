package com.miniphoto.viewer.widget

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.miniphoto.viewer.data.Photo
import kotlin.math.max
import kotlin.math.min

internal object CollageRenderer {
    private const val MAX_BITMAP_EDGE_PX = 512
    private const val FRAME_GAP_DP = 2f
    private const val OUTER_CORNER_RADIUS_DP = 16f
    private val backgroundColor = Color.parseColor("#FF151515")
    private val placeholderColor = Color.parseColor("#FF2A2A2A")

    fun render(
        context: Context,
        photos: List<Photo>,
        layout: CollageLayoutSpec,
        framePhotoIds: List<Long>,
        targetWidthPx: Int,
        targetHeightPx: Int,
    ): Bitmap? {
        if (targetWidthPx <= 0 || targetHeightPx <= 0) return null

        val maxEdge = max(targetWidthPx, targetHeightPx)
        val resolutionScale = min(1f, MAX_BITMAP_EDGE_PX.toFloat() / maxEdge)
        val width = (targetWidthPx * resolutionScale).toInt().coerceAtLeast(1)
        val height = (targetHeightPx * resolutionScale).toInt().coerceAtLeast(1)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        val canvas = Canvas(bitmap)
        canvas.drawColor(backgroundColor)

        val density = context.resources.displayMetrics.density
        val outputScale = width.toFloat() / targetWidthPx
        val gap = (FRAME_GAP_DP * density * outputScale).coerceAtLeast(1f)
        val corner = (OUTER_CORNER_RADIUS_DP * density * outputScale)
            .coerceIn(0f, min(width, height) / 2f)

        val outerPath = Path().apply {
            addRoundRect(
                RectF(0f, 0f, width.toFloat(), height.toFloat()),
                corner,
                corner,
                Path.Direction.CW,
            )
        }
        val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = placeholderColor
        }
        val photoIds = photos.map { it.id }

        canvas.save()
        canvas.clipPath(outerPath)
        layout.frames.forEachIndexed { index, frame ->
            val path = frame.toPath(width, height)
            val bounds = RectF()
            path.computeBounds(bounds, true)
            val photoIndex = resolveFramePhotoIndex(
                photoIds = photoIds,
                frameIndex = index,
                selectedId = framePhotoIds.getOrElse(index) { PhotoWidgetStateStore.NO_PHOTO_ID },
            )
            val photo = photos.getOrNull(photoIndex)
            val photoBitmap = photo?.let {
                loadFrameBitmap(
                    resolver = context.contentResolver,
                    uri = it.uri,
                    targetWidth = bounds.width().toInt().coerceAtLeast(1),
                    targetHeight = bounds.height().toInt().coerceAtLeast(1),
                )
            }
            if (photoBitmap != null) {
                canvas.save()
                canvas.clipPath(path)
                drawCover(canvas, photoBitmap, bounds, photoPaint)
                canvas.restore()
                photoBitmap.recycle()
            } else {
                canvas.drawPath(path, placeholderPaint)
            }
        }

        val gapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = gap
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            color = backgroundColor
        }
        layout.frames.forEach { canvas.drawPath(it.toPath(width, height), gapPaint) }
        canvas.restore()

        return bitmap
    }

    private fun CollageFrame.toPath(width: Int, height: Int): Path {
        val path = Path()
        points.forEachIndexed { index, point ->
            val x = point.x * width
            val y = point.y * height
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    private fun drawCover(canvas: Canvas, bitmap: Bitmap, destination: RectF, paint: Paint) {
        if (bitmap.width <= 0 || bitmap.height <= 0) return
        val scale = max(
            destination.width() / bitmap.width,
            destination.height() / bitmap.height,
        )
        val dx = destination.left + (destination.width() - bitmap.width * scale) / 2f
        val dy = destination.top + (destination.height() - bitmap.height * scale) / 2f
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        canvas.drawBitmap(bitmap, matrix, paint)
    }

    private fun loadFrameBitmap(
        resolver: ContentResolver,
        uri: Uri,
        targetWidth: Int,
        targetHeight: Int,
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val hasBounds = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
                bounds.outWidth > 0 && bounds.outHeight > 0
            } ?: false
        }.getOrDefault(false)
        if (!hasBounds) return null

        val targetEdge = max(targetWidth, targetHeight).coerceAtLeast(1)
        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, targetEdge)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        }.getOrNull() ?: return null

        return applyExifOrientation(resolver, uri, decoded)
    }

    private fun applyExifOrientation(
        resolver: ContentResolver,
        uri: Uri,
        bitmap: Bitmap,
    ): Bitmap {
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }

        val rotated = runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrNull() ?: return bitmap
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }
}
