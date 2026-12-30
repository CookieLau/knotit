package com.knotit.app.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class CompressedPhotoResult(
    val id: String,
    val localUri: String,
    val sizeBytes: Int,
    val width: Int,
    val height: Int
)

class PhotoCompressor(private val context: Context) {

    companion object {
        const val MAX_SIZE_BYTES = 100 * 1024 // 100 KB
        const val PRIMARY_MAX_DIMENSION = 1280
        const val FALLBACK_MAX_DIMENSION = 960
        const val PHOTOS_DIR = "photos"
    }

    fun photosDir(): File = File(context.filesDir, PHOTOS_DIR).apply { mkdirs() }

    fun resolvePhotoFile(localUri: String): File = File(context.filesDir, localUri)

    suspend fun compressFromUri(
        sourceUri: Uri,
        photoId: String = UUID.randomUUID().toString()
    ): CompressedPhotoResult = withContext(Dispatchers.IO) {
        val orientation = readExifOrientation(sourceUri)
        val decoded = decodeSampledBitmap(sourceUri, PRIMARY_MAX_DIMENSION)
            ?: throw IllegalArgumentException("Unable to decode image from URI: $sourceUri")

        val oriented = applyExifOrientation(decoded, orientation)
        if (oriented !== decoded) {
            decoded.recycle()
        }

        val scaledPrimary = scaleDownIfNeeded(oriented, PRIMARY_MAX_DIMENSION)
        if (scaledPrimary !== oriented) {
            oriented.recycle()
        }

        var workingBitmap = scaledPrimary
        var encodedBytes = encodeAdaptivePrimary(workingBitmap)

        if (encodedBytes.size > MAX_SIZE_BYTES) {
            val fallbackBitmap = scaleDownIfNeeded(workingBitmap, FALLBACK_MAX_DIMENSION)
            if (fallbackBitmap !== workingBitmap) {
                workingBitmap.recycle()
                workingBitmap = fallbackBitmap
            }
            encodedBytes = encodeFallback(workingBitmap)
        }

        val finalWidth = workingBitmap.width
        val finalHeight = workingBitmap.height
        workingBitmap.recycle()

        val relativePath = "$PHOTOS_DIR/$photoId.webp"
        val outFile = File(context.filesDir, relativePath)
        outFile.parentFile?.mkdirs()
        FileOutputStream(outFile).use { fos ->
            fos.write(encodedBytes)
            fos.flush()
        }

        CompressedPhotoResult(
            id = photoId,
            localUri = relativePath,
            sizeBytes = encodedBytes.size,
            width = finalWidth,
            height = finalHeight
        )
    }

    private fun readExifOrientation(uri: Uri): Int {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }

    private fun decodeSampledBitmap(uri: Uri, targetMaxDimension: Int): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }

        val srcWidth = boundsOptions.outWidth
        val srcHeight = boundsOptions.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) return null

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(srcWidth, srcHeight, targetMaxDimension)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        val longest = max(width, height)
        if (longest > maxDim) {
            while ((longest / (inSampleSize * 2)) >= maxDim) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / longest.toFloat()
        val newWidth = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val newHeight = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    private fun encodeAdaptivePrimary(bitmap: Bitmap): ByteArray {
        val qualitySteps = intArrayOf(80, 70, 60, 50, 45)
        var latest = ByteArray(0)
        for (q in qualitySteps) {
            latest = encodeWebP(bitmap, q)
            if (latest.size <= MAX_SIZE_BYTES) {
                return latest
            }
        }
        return latest
    }

    private fun encodeFallback(bitmap: Bitmap): ByteArray {
        val qualitySteps = intArrayOf(65, 55, 45, 35, 25)
        var latest = ByteArray(0)
        for (q in qualitySteps) {
            latest = encodeWebP(bitmap, q)
            if (latest.size <= MAX_SIZE_BYTES) {
                return latest
            }
        }
        return latest
    }

    @Suppress("DEPRECATION")
    private fun encodeWebP(bitmap: Bitmap, quality: Int): ByteArray {
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        val out = ByteArrayOutputStream()
        bitmap.compress(format, quality, out)
        return out.toByteArray()
    }
}
