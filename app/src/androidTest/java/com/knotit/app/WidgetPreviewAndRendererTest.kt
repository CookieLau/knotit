package com.knotit.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.knotit.app.core.canvas.WidgetBitmapRenderer
import com.knotit.app.core.canvas.WidgetDayKnot
import com.knotit.app.core.canvas.WidgetMonthCell
import com.knotit.app.data.local.KnotDatabase
import com.knotit.app.data.local.UserPreferencesRepository
import com.knotit.app.data.repository.KnotRepository
import com.knotit.app.widget.WidgetPrefs
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth

/**
 * Validates all 3 widget preview RemoteViews XML layouts inflate cleanly,
 * all 3 offscreen Canvas bitmap renderers stay under the 1 MB Binder limit across
 * Light/Dark & 5-row/6-row months, and WidgetPrefs + quick-tie/undo cycle work synchronously.
 */
@RunWith(AndroidJUnit4::class)
class WidgetPreviewAndRendererTest {

    companion object {
        private const val BINDER_SAFE_MAX_BYTES = 950_000
    }

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun allThreeWidgetPreviewLayoutsInflateViaRemoteViewsWithoutException() {
        val layouts = listOf(
            "widget_preview_suishi" to R.layout.widget_preview_suishi,
            "widget_preview_week" to R.layout.widget_preview_week,
            "widget_preview_month" to R.layout.widget_preview_month,
        )

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            for ((name, layoutId) in layouts) {
                val parent = FrameLayout(context)
                val rv = RemoteViews(context.packageName, layoutId)
                val inflated: View = rv.apply(context, parent)
                assertNotNull("$name must inflate to a non-null View", inflated)
                assertTrue("$name root should be a ViewGroup", inflated is ViewGroup)
                assertTrue(
                    "$name ViewGroup must have child views",
                    (inflated as ViewGroup).childCount > 0
                )
            }
        }
    }

    @Test
    fun renderSuiShiSignRope_lightAndDark_allTiersUnderBinderLimit() {
        val density = 3.0f
        val widthPx = (40 * density).toInt()
        val heightPx = (30 * density).toInt()
        val paletteColors = listOf(0xFFB3402D.toInt(), 0xFF3E6B5C.toInt(), 0xFF3C5473.toInt())

        for (isDark in listOf(false, true)) {
            for (count in listOf(0, 1, 2, 3)) {
                for (pending in listOf(false, true)) {
                    val bmp = WidgetBitmapRenderer.renderSuiShiSignRope(
                        widthPx = widthPx,
                        heightPx = heightPx,
                        density = density,
                        knotColorInt = paletteColors.first(),
                        isDark = isDark,
                        count = count,
                        hasPendingSubSelection = pending,
                        knotColorInts = paletteColors,
                    )
                    try {
                        assertBitmapValidAndUnderLimit(bmp, "SuiShi(dark=$isDark,count=$count,pending=$pending)")
                    } finally {
                        bmp.recycle()
                    }
                }
            }
        }
    }

    @Test
    fun renderWeekRopeBitmap_lightAndDark_3TierAndPendingUnderBinderLimit() {
        val density = 2.5f
        val widthPx = (280 * density).toInt()
        val heightPx = (56 * density).toInt()
        val days = listOf(
            WidgetDayKnot("2026-08-03", 3, listOf(0xFFB3402D.toInt()), count = 1, hasPendingSubSelection = false),
            WidgetDayKnot("2026-08-04", 4, listOf(0xFFB3402D.toInt()), count = 1, hasPendingSubSelection = true),
            WidgetDayKnot("2026-08-05", 5, emptyList(), count = 0),
            WidgetDayKnot("2026-08-06", 6, listOf(0xFFB3402D.toInt(), 0xFF3E6B5C.toInt()), count = 2),
            WidgetDayKnot(
                "2026-08-07",
                7,
                listOf(0xFFB3402D.toInt(), 0xFF3E6B5C.toInt(), 0xFF3C5473.toInt()),
                count = 3,
                isToday = true
            ),
            WidgetDayKnot("2026-08-08", 8, emptyList(), count = 0),
            WidgetDayKnot("2026-08-09", 9, emptyList(), count = 0),
        )

        for (isDark in listOf(false, true)) {
            val bmp = WidgetBitmapRenderer.renderWeekRopeBitmap(
                widthPx = widthPx,
                heightPx = heightPx,
                density = density,
                days = days,
                isDark = isDark,
                showHeaders = true,
                weekdayLabels = listOf("一", "二", "三", "四", "五", "六", "日"),
            )
            try {
                assertBitmapValidAndUnderLimit(bmp, "WeekRope(dark=$isDark)")
            } finally {
                bmp.recycle()
            }
        }
    }

    @Test
    fun renderMonthMeanderBitmap_fiveRowAndSixRowMonths_lightAndDark_underBinderLimit() {
        val density = 2.0f
        val widthPx = (280 * density).toInt()
        val heightPx = (176 * density).toInt()

        // 2026-09 starts Tuesday (30 days -> 5 rows); 2026-08 starts Saturday (31 days -> 6 rows)
        val months = listOf(
            "5-row" to YearMonth.of(2026, 9),
            "6-row" to YearMonth.of(2026, 8),
        )

        for ((label, ym) in months) {
            val cells = buildMonthCells(ym)
            for (isDark in listOf(false, true)) {
                val bmp = WidgetBitmapRenderer.renderMonthMeanderBitmap(
                    widthPx = widthPx,
                    heightPx = heightPx,
                    density = density,
                    cells = cells,
                    weekdayLabels = listOf("一", "二", "三", "四", "五", "六", "日"),
                    isDark = isDark,
                )
                try {
                    assertBitmapValidAndUnderLimit(bmp, "MonthMeander($label,dark=$isDark)")
                } finally {
                    bmp.recycle()
                }
            }
        }
    }

    @Test
    fun widgetPrefsTieFeedback_andQuickTieUndoCycle() = runTest {
        val testWidgetId = 987_654
        WidgetPrefs.remove(context, testWidgetId)
        try {
            WidgetPrefs.setEventId(context, testWidgetId, "evt_1")
            assertEquals("evt_1", WidgetPrefs.getEventId(context, testWidgetId))

            val now = 1_750_000_000_000L
            WidgetPrefs.saveTieFeedback(
                context = context,
                appWidgetId = testWidgetId,
                logId = "log_42",
                eventName = "晨间阅读",
                expiresAtMillis = now + 10_000L
            )
            val active = WidgetPrefs.getActiveTieFeedback(context, testWidgetId, nowMillis = now + 1_000L)
            assertNotNull("Active tie feedback must be returned before expiry", active)
            assertEquals("log_42", active!!.logId)
            assertEquals("晨间阅读", active.eventName)

            // Expired query must return null and clear stored feedback
            val expired = WidgetPrefs.getActiveTieFeedback(context, testWidgetId, nowMillis = now + 15_000L)
            assertNull("Expired tie feedback must return null", expired)
            assertNull(WidgetPrefs.getActiveTieFeedback(context, testWidgetId, nowMillis = now))

            // Explicit clearTieFeedback
            WidgetPrefs.saveTieFeedback(context, testWidgetId, "log_99", "喝茶", now + 10_000L)
            WidgetPrefs.clearTieFeedback(context, testWidgetId)
            assertNull(WidgetPrefs.getActiveTieFeedback(context, testWidgetId, nowMillis = now))

            // Full quick-tie + undo cycle against real Room in-memory DB
            val db = Room.inMemoryDatabaseBuilder(context, KnotDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                val repo = KnotRepository(db, UserPreferencesRepository(context))
                val event = repo.createEvent(name = "冥想", colorKey = "indigo")
                val logId = repo.widgetQuickTie(event.id)
                WidgetPrefs.saveTieFeedback(
                    context,
                    testWidgetId,
                    logId,
                    event.name,
                    System.currentTimeMillis() + 10_000L
                )

                assertEquals(1, repo.getAllActiveLogs().size)
                assertNotNull(WidgetPrefs.getActiveTieFeedback(context, testWidgetId))

                // Simulate tapping 「撤销」
                repo.untieKnot(logId)
                WidgetPrefs.clearTieFeedback(context, testWidgetId)

                assertTrue("Log must be untied after undo", repo.getAllActiveLogs().isEmpty())
                assertNull("Feedback must be cleared after undo", WidgetPrefs.getActiveTieFeedback(context, testWidgetId))
            } finally {
                db.close()
            }
        } finally {
            WidgetPrefs.remove(context, testWidgetId)
        }
    }

    private fun buildMonthCells(ym: YearMonth): List<WidgetMonthCell> {
        val colors = listOf(0xFFB3402D.toInt(), 0xFF3E6B5C.toInt(), 0xFF3C5473.toInt())
        return (1..ym.lengthOfMonth()).map { day ->
            val date = LocalDate.of(ym.year, ym.month, day)
            val dowIndex = date.dayOfWeek.value - 1 // Mon=0..Sun=6
            val knot = when (day) {
                2 -> WidgetDayKnot(date.toString(), day, listOf(colors[0]), count = 1, hasPendingSubSelection = false)
                5 -> WidgetDayKnot(date.toString(), day, listOf(colors[0]), count = 1, hasPendingSubSelection = true)
                9 -> WidgetDayKnot(date.toString(), day, listOf(colors[0], colors[1]), count = 2)
                15 -> WidgetDayKnot(date.toString(), day, colors, count = 3, isToday = true)
                21 -> WidgetDayKnot(date.toString(), day, emptyList(), count = 0, isToday = false)
                else -> null
            }
            WidgetMonthCell(
                localDate = date.toString(),
                dayOfMonth = day,
                dayOfWeekIndex = dowIndex,
                knot = knot
            )
        }
    }

    private fun assertBitmapValidAndUnderLimit(bitmap: Bitmap, tag: String) {
        assertTrue("$tag width must be > 0", bitmap.width > 0)
        assertTrue("$tag height must be > 0", bitmap.height > 0)
        assertTrue(
            "$tag byteCount=${bitmap.byteCount} must be strictly < $BINDER_SAFE_MAX_BYTES (1 MB Binder limit)",
            bitmap.byteCount < BINDER_SAFE_MAX_BYTES
        )

        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val nonEmptyCount = pixels.count { Color.alpha(it) > 0 }
        assertTrue("$tag must render non-empty pixels (found $nonEmptyCount)", nonEmptyCount > 0)
    }
}
