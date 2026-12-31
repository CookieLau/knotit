package com.knotit.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.knotit.app.data.local.PhotoCompressor
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.Random
import java.util.UUID
import kotlin.math.max

/**
 * Verifies real-device / emulator WebP compression of a noisy 2000×1500 JPEG
 * enforces <= 100 KB file size, <= 1280px longest edge, and valid decodable output.
 */
@RunWith(AndroidJUnit4::class)
class PhotoCompressorInstrumentedTest {

    private lateinit var context: Context
    private lateinit var compressor: PhotoCompressor
    private val cleanupFiles = mutableListOf<File>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        compressor = PhotoCompressor(context)
    }

    @After
    fun tearDown() {
        cleanupFiles.forEach { runCatching { it.delete() } }
        cleanupFiles.clear()
    }

    @Test
    fun compressNoisy2000x1500Jpeg_producesValidWebpUnder100KbAnd1280Px() = runTest {
        val width = 2000
        val height = 1500
        val pixels = IntArray(width * height)
        val rng = Random(42L)
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                // Combine high-frequency color noise with soft gradients so JPEG is large & realistic
                val r = ((x * 255 / width) + rng.nextInt(140)) and 0xFF
                val g = ((y * 255 / height) + rng.nextInt(140)) and 0xFF
                val b = (((x + y) * 128 / (width + height)) + rng.nextInt(160)) and 0xFF
                pixels[rowOffset + x] = Color.rgb(r, g, b)
            }
        }

        val srcBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        srcBitmap.setPixels(pixels, 0, width, 0, 0, width, height)

        val srcFile = File(context.cacheDir, "qa_noisy_${UUID.randomUUID()}.jpg")
        cleanupFiles.add(srcFile)
        FileOutputStream(srcFile).use { out ->
            assertTrue(srcBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out))
        }
        srcBitmap.recycle()
        assertTrue("Source JPEG must be non-empty", srcFile.exists() && srcFile.length() > 100_000L)

        val photoId = "qa_comp_${UUID.randomUUID()}"
        val result = compressor.compressFromUri(Uri.fromFile(srcFile), photoId = photoId)

        val outFile = compressor.resolvePhotoFile(result.localUri)
        cleanupFiles.add(outFile)

        assertTrue("Output .webp file must exist: ${outFile.absolutePath}", outFile.exists())
        assertTrue("Output path must end with .webp", result.localUri.endsWith(".webp"))
        assertTrue(
            "Compressed size must be in 1..102400 bytes, got ${result.sizeBytes}",
            result.sizeBytes in 1..PhotoCompressor.MAX_SIZE_BYTES
        )
        assertEquals(outFile.length().toInt(), result.sizeBytes)
        assertTrue(
            "Longest edge must be <= 1280px, got ${result.width}x${result.height}",
            max(result.width, result.height) <= PhotoCompressor.PRIMARY_MAX_DIMENSION
        )

        val decoded = BitmapFactory.decodeFile(outFile.absolutePath)
        assertNotNull("Decoded WebP bitmap must not be null", decoded)
        try {
            assertEquals(result.width, decoded!!.width)
            assertEquals(result.height, decoded.height)
            assertTrue(decoded.width > 0 && decoded.height > 0)
        } finally {
            decoded?.recycle()
        }
    }
}
