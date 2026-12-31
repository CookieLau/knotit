package com.knotit.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.knotit.app.data.local.CompressedPhotoResult
import com.knotit.app.data.local.KnotDatabase
import com.knotit.app.data.local.UserPreferencesRepository
import com.knotit.app.data.repository.ChildEventInput
import com.knotit.app.data.repository.KnotRepository
import com.knotit.app.domain.CadenceType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * Verifies Room @Upsert does NOT trigger SQLite ON DELETE CASCADE (unlike INSERT OR REPLACE),
 * keeping child events, knot logs, and knot photos 100% intact across edits & restores.
 */
@RunWith(AndroidJUnit4::class)
class KnotDatabaseUpsertTest {

    private lateinit var context: Context
    private lateinit var db: KnotDatabase
    private lateinit var repository: KnotRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, KnotDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = KnotRepository(
            database = db,
            preferencesRepository = UserPreferencesRepository(context)
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun foreignKeysAreEnabledInSqlite() {
        val fkEnabled = db.openHelper.writableDatabase.query("PRAGMA foreign_keys").use { cursor ->
            cursor.moveToFirst() && cursor.getInt(0) == 1
        }
        assertTrue("SQLite foreign_keys PRAGMA must be enabled to validate FK cascade safety", fkEnabled)
    }

    @Test
    fun updateLogDetails_preservesAttachedPhotos() = runTest {
        val parent = repository.createEvent(
            name = "阅读",
            colorKey = "cinnabar",
            cadenceType = CadenceType.CONTINUOUS
        )
        val child = repository.createEvent(
            name = "精读纸书",
            parentId = parent.id,
            colorKey = "indigo",
            cadenceType = CadenceType.INHERIT
        )

        val originalTime = 1_735_600_000_000L
        val logId = repository.quickTieKnot(
            eventId = child.id,
            occurredAt = originalTime,
            localDate = "2024-12-31",
            note = "初稿备注"
        )

        val photo1 = repository.addPhotoToLog(
            logId = logId,
            compressed = CompressedPhotoResult(
                id = UUID.randomUUID().toString(),
                localUri = "photos/test_p1.webp",
                sizeBytes = 12_345,
                width = 800,
                height = 600
            )
        )
        val photo2 = repository.addPhotoToLog(
            logId = logId,
            compressed = CompressedPhotoResult(
                id = UUID.randomUUID().toString(),
                localUri = "photos/test_p2.webp",
                sizeBytes = 23_456,
                width = 1024,
                height = 768
            )
        )
        assertNotNull(photo1)
        assertNotNull(photo2)
        assertEquals(2, repository.getPhotosForLog(logId).size)

        // Update ONLY note & time — must use @Upsert (UPDATE in place), never DELETE+INSERT cascade
        val updatedTime = originalTime + 3_600_000L
        val updated = repository.updateLogDetails(
            logId = logId,
            occurredAt = updatedTime,
            note = "已修改备注，保留原图"
        )
        assertNotNull(updated)
        assertEquals("已修改备注，保留原图", updated!!.note)
        assertEquals(updatedTime, updated.occurredAt)

        val survivingPhotos = repository.getPhotosForLog(logId)
        assertEquals(
            "Both photos must still exist in knot_photos after updateLogDetails",
            2,
            survivingPhotos.size
        )
        assertEquals(
            setOf(photo1!!.id, photo2!!.id),
            survivingPhotos.map { it.id }.toSet()
        )
    }

    @Test
    fun updateEvent_preservesChildEventLogsAndPhotos() = runTest {
        val parent = repository.createEvent(
            name = "运动健身",
            colorKey = "celadon",
            cadenceType = CadenceType.CONTINUOUS
        )
        val child = repository.createEvent(
            name = "晨跑",
            parentId = parent.id,
            colorKey = "pine",
            cadenceType = CadenceType.INHERIT
        )
        val logId = repository.quickTieKnot(
            eventId = child.id,
            localDate = "2024-12-31",
            note = "5 公里配速 5'30"
        )
        val photo1 = repository.addPhotoToLog(
            logId,
            CompressedPhotoResult(UUID.randomUUID().toString(), "photos/run1.webp", 15_000, 960, 720)
        )!!
        val photo2 = repository.addPhotoToLog(
            logId,
            CompressedPhotoResult(UUID.randomUUID().toString(), "photos/run2.webp", 18_000, 960, 720)
        )!!

        // Rename parent & change color
        val renamedParent = repository.updateEvent(
            parent.copy(name = "每日体能", colorKey = "ochre")
        )
        assertEquals("每日体能", renamedParent.name)
        assertEquals("ochre", renamedParent.colorKey)

        // Also update via updateEventWithChildren renaming both parent and child
        repository.updateEventWithChildren(
            event = renamedParent.copy(name = "体能训练"),
            children = listOf(
                ChildEventInput(existingId = child.id, name = "公园晨跑", colorKey = "cinnabar")
            )
        )

        val survivingChildren = repository.getChildEvents(parent.id)
        assertEquals("Child event must survive parent update", 1, survivingChildren.size)
        assertEquals("公园晨跑", survivingChildren.first().name)

        val survivingLog = repository.getLogById(logId)
        assertNotNull("Knot log must survive parent & child updates", survivingLog)
        assertEquals("5 公里配速 5'30", survivingLog!!.note)

        val survivingPhotos = repository.getPhotosForLog(logId)
        assertEquals("Both photos must survive event updates", 2, survivingPhotos.size)
        assertEquals(setOf(photo1.id, photo2.id), survivingPhotos.map { it.id }.toSet())
    }

    @Test
    fun untieKnotAndRestoreKnot_preservesPhotos() = runTest {
        val event = repository.createEvent(name = "练字", colorKey = "ink")
        val logId = repository.quickTieKnot(eventId = event.id, note = "临摹兰亭序")
        val p1 = repository.addPhotoToLog(
            logId,
            CompressedPhotoResult(UUID.randomUUID().toString(), "photos/calli1.webp", 10_000, 800, 600)
        )!!
        val p2 = repository.addPhotoToLog(
            logId,
            CompressedPhotoResult(UUID.randomUUID().toString(), "photos/calli2.webp", 11_000, 800, 600)
        )!!

        val deletedAt = repository.untieKnot(logId)
        assertTrue(repository.getAllActiveLogs().none { it.id == logId })
        assertTrue(repository.getPhotosForLog(logId).isEmpty())

        repository.restoreKnot(logId, deletedAt)

        assertTrue(repository.getAllActiveLogs().any { it.id == logId })
        val restoredPhotos = repository.getPhotosForLog(logId)
        assertEquals("Both photos must be restored with knot", 2, restoredPhotos.size)
        assertEquals(setOf(p1.id, p2.id), restoredPhotos.map { it.id }.toSet())
    }

    @Test
    fun widgetQuickTieOnParentWithChildren_setsPendingAndResolveKeepsPhotos() = runTest {
        val parent = repository.createEvent(name = "饮茶", colorKey = "celadon")
        val child = repository.createEvent(
            name = "岩茶",
            parentId = parent.id,
            colorKey = "ochre",
            cadenceType = CadenceType.INHERIT
        )

        val logId = repository.widgetQuickTie(parent.id)
        val pendingLog = repository.getLogById(logId)
        assertNotNull(pendingLog)
        assertTrue(
            "widgetQuickTie on parent-with-children must set pendingSubSelection = true",
            pendingLog!!.pendingSubSelection
        )
        assertEquals(parent.id, pendingLog.eventId)

        val photo = repository.addPhotoToLog(
            logId,
            CompressedPhotoResult(UUID.randomUUID().toString(), "photos/tea1.webp", 9_500, 800, 600)
        )!!

        repository.resolvePendingSubSelection(logId, child.id)

        val resolved = repository.getLogById(logId)
        assertNotNull(resolved)
        assertFalse("pendingSubSelection must be cleared after resolve", resolved!!.pendingSubSelection)
        assertEquals(child.id, resolved.eventId)

        val photosAfterResolve = repository.getPhotosForLog(logId)
        assertEquals("Photo must stay intact after resolvePendingSubSelection", 1, photosAfterResolve.size)
        assertEquals(photo.id, photosAfterResolve.first().id)
    }

    @Test
    fun seedInitialDemoDataIfNeeded_isIdempotentAndNeverReseedsAfterDelete() = runTest {
        val prefs = UserPreferencesRepository(context)
        prefs.setInitialDemoSeeded(false)

        // 1st call on empty DB seeds 2 top-level demo events + 2 children + 4 logs
        assertTrue(repository.seedInitialDemoDataIfNeeded())
        assertTrue(prefs.getPreferences().hasSeededInitialDemo)
        assertEquals(4, repository.getAllActiveEvents().size)
        assertEquals(4, repository.getAllActiveLogs().size)

        // 2nd call is a no-op
        assertFalse(repository.seedInitialDemoDataIfNeeded())
        assertEquals(4, repository.getAllActiveEvents().size)
        assertEquals(4, repository.getAllActiveLogs().size)

        // User deletes all events -> subsequent calls must NEVER re-seed
        repository.getAllActiveEvents()
            .filter { it.parentId == null }
            .forEach { repository.deleteEvent(it.id) }
        assertTrue(repository.getAllActiveEvents().isEmpty())
        assertFalse(repository.seedInitialDemoDataIfNeeded())
        assertTrue(repository.getAllActiveEvents().isEmpty())

        // Existing user data + flag false -> must not add demo items and must set flag true
        prefs.setInitialDemoSeeded(false)
        repository.createEvent(name = "自定义事项", colorKey = "07")
        assertFalse(repository.seedInitialDemoDataIfNeeded())
        assertTrue(prefs.getPreferences().hasSeededInitialDemo)
        assertEquals(listOf("自定义事项"), repository.getAllActiveEvents().map { it.name })
    }
}
