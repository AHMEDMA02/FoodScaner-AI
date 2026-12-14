package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val isFull: Boolean get() = left <= 0.01f && top <= 0.01f && right >= 0.99f && bottom >= 0.99f
}

object ImageEncodingUtil {

    suspend fun encodeUriToBase64Jpeg(
        context: Context,
        uri: Uri,
        cropRect: NormalizedCropRect = NormalizedCropRect(),
        rotationDegrees: Int = 0,
        maxDimensionPx: Int = 1024,
        jpegQuality: Int = 82
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to open selected image")
            if (rawBytes.isEmpty()) {
                error("Selected image file is empty")
            }

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)

            var sampleSize = 1
            val longest = max(boundsOpts.outWidth, boundsOpts.outHeight)
            if (longest > 0) {
                while (longest / sampleSize > maxDimensionPx * 2) {
                    sampleSize *= 2
                }
            }

            var bitmap: Bitmap? = null
            var exifAlreadyApplied = false

            if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            }

            if (bitmap == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ImageDecoder.createSource(rawBytes)
                } else {
                    @Suppress("DEPRECATION")
                    ImageDecoder.createSource(ByteBuffer.wrap(rawBytes))
                }
                bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val srcMax = max(info.size.width, info.size.height)
                    if (srcMax > maxDimensionPx * 2 && srcMax > 0) {
                        val scale = (maxDimensionPx * 2).toFloat() / srcMax.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * scale).roundToInt().coerceAtLeast(1),
                            (info.size.height * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
                exifAlreadyApplied = true
            }

            var workingBitmap = bitmap ?: error("Unable to decode selected image")

            val exifRotation = if (exifAlreadyApplied) {
                0
            } else {
                ByteArrayInputStream(rawBytes).use { stream ->
                    runCatching {
                        val exif = ExifInterface(stream)
                        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                            ExifInterface.ORIENTATION_ROTATE_90 -> 90
                            ExifInterface.ORIENTATION_ROTATE_180 -> 180
                            ExifInterface.ORIENTATION_ROTATE_270 -> 270
                            else -> 0
                        }
                    }.getOrDefault(0)
                }
            }

            val totalRotation = ((exifRotation + rotationDegrees) % 360 + 360) % 360
            if (totalRotation != 0) {
                val matrix = Matrix().apply { postRotate(totalRotation.toFloat()) }
                val rotated = Bitmap.createBitmap(
                    workingBitmap,
                    0,
                    0,
                    workingBitmap.width,
                    workingBitmap.height,
                    matrix,
                    true
                )
                if (rotated != workingBitmap) workingBitmap.recycle()
                workingBitmap = rotated
            }

            if (!cropRect.isFull) {
                val x = (cropRect.left.coerceIn(0f, 0.95f) * workingBitmap.width).roundToInt()
                    .coerceIn(0, (workingBitmap.width - 1).coerceAtLeast(0))
                val y = (cropRect.top.coerceIn(0f, 0.95f) * workingBitmap.height).roundToInt()
                    .coerceIn(0, (workingBitmap.height - 1).coerceAtLeast(0))
                val w = ((cropRect.right.coerceIn(cropRect.left + 0.05f, 1f) - cropRect.left) * workingBitmap.width)
                    .roundToInt().coerceIn(1, (workingBitmap.width - x).coerceAtLeast(1))
                val h = ((cropRect.bottom.coerceIn(cropRect.top + 0.05f, 1f) - cropRect.top) * workingBitmap.height)
                    .roundToInt().coerceIn(1, (workingBitmap.height - y).coerceAtLeast(1))
                val cropped = Bitmap.createBitmap(workingBitmap, x, y, w, h)
                if (cropped != workingBitmap) workingBitmap.recycle()
                workingBitmap = cropped
            }

            val maxSide = max(workingBitmap.width, workingBitmap.height)
            if (maxSide > maxDimensionPx) {
                val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
                val targetW = (workingBitmap.width * scale).roundToInt().coerceAtLeast(1)
                val targetH = (workingBitmap.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(workingBitmap, targetW, targetH, true)
                if (scaled != workingBitmap) workingBitmap.recycle()
                workingBitmap = scaled
            }

            val output = ByteArrayOutputStream()
            val compressed = workingBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, output)
            workingBitmap.recycle()
            if (!compressed || output.size() == 0) {
                error("Failed to compress image for analysis")
            }
            Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        }
    }
}
