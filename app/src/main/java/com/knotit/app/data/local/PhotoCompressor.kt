package com.knotit.app.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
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
        private const val TAG = "PhotoCompressor"
        const val MAX_SIZE_BYTES = 100 * 1024 // 100 KB
        const val PRIMARY_MAX_DIMENSION = 1280
        const val FALLBACK_MAX_DIMENSION = 960
        const val PHOTOS_DIR = "photos"
    }

    fun photosDir(): File = File(context.filesDir, PHOTOS_DIR).apply { mkdirs() }

    fun resolvePhotoFile(localUri: String): File = when {
        localUri.startsWith("file://") -> File(Uri.parse(localUri).path ?: localUri)
        localUri.startsWith("/") -> File(localUri)
        else -> File(context.filesDir, localUri)
    }

    fun deletePhotoFile(localUri: String) {
        runCatching {
            val file = resolvePhotoFile(localUri)
            if (file.exists()) file.delete()
        }
    }

    suspend fun compressFromUri(
        sourceUri: Uri,
        photoId: String = UUID.randomUUID().toString()
    ): CompressedPhotoResult = withContext(Dispatchers.IO) {
        val decoded = decodeOrientedBitmap(sourceUri, PRIMARY_MAX_DIMENSION)
            ?: throw IllegalArgumentException("Unable to decode image from URI: $sourceUri")

        var workingBitmap = decoded
        val encodedBytes: ByteArray
        val finalWidth: Int
        val finalHeight: Int
        try {
            val scaledPrimary = scaleDownIfNeeded(workingBitmap, PRIMARY_MAX_DIMENSION)
            if (scaledPrimary !== workingBitmap) {
                workingBitmap.recycle()
                workingBitmap = scaledPrimary
            }

            var bytes = encodeAdaptivePrimary(workingBitmap)

            if (bytes.size > MAX_SIZE_BYTES) {
                val fallbackBitmap = scaleDownIfNeeded(workingBitmap, FALLBACK_MAX_DIMENSION)
                if (fallbackBitmap !== workingBitmap) {
                    workingBitmap.recycle()
                    workingBitmap = fallbackBitmap
                }
                bytes = encodeFallback(workingBitmap)
            }

            // Guarantee <= 100 KB even for extreme high-frequency / noisy photos
            var extraDim = (FALLBACK_MAX_DIMENSION * 0.75f).roundToInt()
            while (bytes.size > MAX_SIZE_BYTES && extraDim >= 320) {
                val smaller = scaleDownIfNeeded(workingBitmap, extraDim)
                if (smaller !== workingBitmap) {
                    workingBitmap.recycle()
                    workingBitmap = smaller
                }
                bytes = encodeFallback(workingBitmap)
                extraDim = (extraDim * 0.75f).roundToInt()
            }

            if (bytes.isEmpty()) {
                throw IllegalStateException("WebP compression produced 0 bytes for URI: $sourceUri")
            }

            encodedBytes = bytes
            finalWidth = workingBitmap.width
            finalHeight = workingBitmap.height
        } finally {
            if (!workingBitmap.isRecycled) {
                workingBitmap.recycle()
            }
        }

        val relativePath = "$PHOTOS_DIR/$photoId.webp"
        val outFile = File(context.filesDir, relativePath)
        outFile.parentFile?.mkdirs()

        val tempOut = File(outFile.parentFile, "$photoId.webp.tmp")
        FileOutputStream(tempOut).use { fos ->
            fos.write(encodedBytes)
            fos.flush()
        }
        if (!tempOut.renameTo(outFile)) {
            tempOut.copyTo(outFile, overwrite = true)
            tempOut.delete()
        }

        CompressedPhotoResult(
            id = photoId,
            localUri = relativePath,
            sizeBytes = encodedBytes.size,
            width = finalWidth,
            height = finalHeight
        )
    }

    /**
     * Decodes [sourceUri] into a software ARGB_8888 [Bitmap] with EXIF orientation applied.
     *
     * On Android P (API 28)+, uses [ImageDecoder] in a single pass (handles Photo Picker URIs,
     * HEIC/AVIF/WebP/JPEG/PNG, and EXIF rotation automatically). Falls back to copying the
     * content stream ONCE to a temporary cache file and decoding via [BitmapFactory] +
     * [ExifInterface], avoiding multiple `openInputStream` calls on single-read content URIs.
     */
    private fun decodeOrientedBitmap(uri: Uri, targetMaxDimension: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val viaDecoder = runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val srcW = info.size.width
                    val srcH = info.size.height
                    val longest = max(srcW, srcH)
                    if (longest > targetMaxDimension && srcW > 0 && srcH > 0) {
                        val ratio = targetMaxDimension.toFloat() / longest.toFloat()
                        val targetW = (srcW * ratio).roundToInt().coerceAtLeast(1)
                        val targetH = (srcH * ratio).roundToInt().coerceAtLeast(1)
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            }.onFailure { e ->
                Log.w(TAG, "ImageDecoder failed for $uri, falling back to stream copy", e)
            }.getOrNull()
            if (viaDecoder != null) return viaDecoder
        }

        return decodeViaTempFile(uri, targetMaxDimension)
    }

    private fun decodeViaTempFile(uri: Uri, targetMaxDimension: Int): Bitmap? {
        val tempFile = File.createTempFile("knot_src_", ".tmp", context.cacheDir)
        try {
            val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
                true
            } ?: false
            if (!copied || tempFile.length() == 0L) return null

            val orientation = runCatching {
                ExifInterface(tempFile.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(tempFile.absolutePath, boundsOptions)
            val srcWidth = boundsOptions.outWidth
            val srcHeight = boundsOptions.outHeight
            if (srcWidth <= 0 || srcHeight <= 0) return null

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(srcWidth, srcHeight, targetMaxDimension)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOptions) ?: return null
            val oriented = applyExifOrientation(decoded, orientation)
            if (oriented !== decoded) {
                decoded.recycle()
            }
            return oriented
        } finally {
            runCatching { tempFile.delete() }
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
