package com.knotit.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.knotit.app.data.local.BackupManager
import com.knotit.app.data.local.KnotDatabase
import com.knotit.app.data.local.PhotoCompressor
import com.knotit.app.data.local.UserPreferencesRepository
import com.knotit.app.data.repository.KnotRepository
import com.knotit.app.domain.CadenceType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Verifies 100% lossless ZIP backup export -> wipe DB & photo files -> ZIP import round-trip,
 * covering parent+child events, logs with endedAt & notes, and real compressed .webp photo bytes.
 */
@RunWith(AndroidJUnit4::class)
class BackupRoundTripInstrumentedTest {

    private lateinit var context: Context
    private lateinit var db: KnotDatabase
    private lateinit var repository: KnotRepository
    private lateinit var compressor: PhotoCompressor
    private lateinit var backupManager: BackupManager
    private val cleanupFiles = mutableListOf<File>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, KnotDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = KnotRepository(db, UserPreferencesRepository(context))
        compressor = PhotoCompressor(context)
        backupManager = BackupManager(context, db)
    }

    @After
    fun tearDown() {
        db.close()
        cleanupFiles.forEach { runCatching { it.delete() } }
        cleanupFiles.clear()
    }

    @Test
    fun exportAndImportBackupZip_restoresEventsLogsAndPhotoBytesLosslessly() = runTest {
        // 1. Populate parent + child events
        val parent = repository.createEvent(
            name = "阅读时光",
            colorKey = "cinnabar",
            cadenceType = CadenceType.CONTINUOUS,
            reminderEnabled = true
        )
        val child = repository.createEvent(
            name = "古籍摘抄",
            parentId = parent.id,
            colorKey = "indigo",
            cadenceType = CadenceType.INHERIT
        )

        // 2. Populate logs with endedAt, notes, and pendingSubSelection
        val startMs = 1_735_603_200_000L
        val endMs = startMs + 2_700_000L
        val childLogId = repository.quickTieKnot(
            eventId = child.id,
            occurredAt = startMs,
            endedAt = endMs,
            localDate = "2024-12-31",
            note = "读《世说新语》三则，附手写笔记照片"
        )
        val pendingLogId = repository.widgetQuickTie(
            eventId = parent.id,
            occurredAt = startMs + 7_200_000L
        )

        // 3. Create & compress a real .webp photo and attach it to childLogId
        val srcPng = createSampleImageFile()
        val photoId = "qa_backup_${UUID.randomUUID()}"
        val compressed = compressor.compressFromUri(Uri.fromFile(srcPng), photoId = photoId)
        val originalPhotoFile = compressor.resolvePhotoFile(compressed.localUri)
        cleanupFiles.add(originalPhotoFile)
        val originalPhotoBytes = originalPhotoFile.readBytes()
        assertTrue(originalPhotoBytes.isNotEmpty())

        val photoEntity = repository.addPhotoToLog(childLogId, compressed)
        assertNotNull(photoEntity)

        // 4. Export backup ZIP
        val zipOut = ByteArrayOutputStream()
        backupManager.exportBackupZip(zipOut)
        val zipBytes = zipOut.toByteArray()
        assertTrue("Exported ZIP must be non-empty", zipBytes.isNotEmpty())

        // 5. Completely wipe Room tables AND delete local photo file
        db.knotPhotoDao().deleteAll()
        db.knotLogDao().deleteAll()
        db.eventDao().deleteAll()
        assertTrue(originalPhotoFile.delete())
        assertFalse(originalPhotoFile.exists())
        assertTrue(repository.getAllActiveEvents().isEmpty())
        assertTrue(repository.getAllActiveLogs().isEmpty())

        // 6. Import backup ZIP
        val importResult = backupManager.importBackupZipOrJson(
            inputStream = ByteArrayInputStream(zipBytes),
            isZip = true
        )
        assertEquals(2, importResult.eventsImported)
        assertEquals(2, importResult.logsImported)
        assertEquals(1, importResult.photosImported)

        // 7. Assert 100% lossless restoration of events, logs, and exact photo bytes
        val restoredParent = repository.getEventById(parent.id)
        val restoredChild = repository.getEventById(child.id)
        assertNotNull(restoredParent)
        assertNotNull(restoredChild)
        assertEquals("阅读时光", restoredParent!!.name)
        assertEquals("cinnabar", restoredParent.colorKey)
        assertEquals(parent.id, restoredChild!!.parentId)
        assertEquals("古籍摘抄", restoredChild.name)

        val restoredChildLog = repository.getLogById(childLogId)
        assertNotNull(restoredChildLog)
        assertEquals(child.id, restoredChildLog!!.eventId)
        assertEquals(startMs, restoredChildLog.occurredAt)
        assertEquals(endMs, restoredChildLog.endedAt)
        assertEquals("2024-12-31", restoredChildLog.localDate)
        assertEquals("读《世说新语》三则，附手写笔记照片", restoredChildLog.note)
        assertFalse(restoredChildLog.pendingSubSelection)

        val restoredPendingLog = repository.getLogById(pendingLogId)
        assertNotNull(restoredPendingLog)
        assertTrue(restoredPendingLog!!.pendingSubSelection)

        val restoredPhotos = repository.getPhotosForLog(childLogId)
        assertEquals(1, restoredPhotos.size)
        assertEquals(photoEntity!!.id, restoredPhotos.first().id)
        assertEquals(photoEntity.localUri, restoredPhotos.first().localUri)
        assertEquals(photoEntity.sizeBytes, restoredPhotos.first().sizeBytes)

        val restoredPhotoFile = compressor.resolvePhotoFile(restoredPhotos.first().localUri)
        assertTrue("Restored .webp file must exist on disk", restoredPhotoFile.exists())
        assertArrayEquals(
            "Restored .webp photo bytes must match original byte-for-byte",
            originalPhotoBytes,
            restoredPhotoFile.readBytes()
        )
    }

    private fun createSampleImageFile(): File {
        val bmp = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(245, 241, 232))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(179, 64, 45) }
        canvas.drawCircle(200f, 150f, 90f, paint)

        val file = File(context.cacheDir, "qa_backup_src_${UUID.randomUUID()}.png")
        cleanupFiles.add(file)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
        return file
    }
}
