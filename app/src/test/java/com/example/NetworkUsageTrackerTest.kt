package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.NetworkUsageCategory
import com.example.data.NetworkUsageTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NetworkUsageTrackerTest {

    private fun createTracker(prefsName: String = "test_network_usage"): NetworkUsageTracker {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        return NetworkUsageTracker(prefs)
    }

    @Test
    fun startsAtZeroWithoutFabricatedData() {
        val tracker = createTracker("test_net_zero")
        val snap = tracker.snapshot.value
        assertEquals(0L, snap.totalSentBytes)
        assertEquals(0L, snap.totalReceivedBytes)
        assertEquals(0L, snap.totalBytes)
        assertEquals(0, snap.totalRequests)
        assertEquals(0, snap.failedRequests)
        assertEquals(0L, snap.sinceTimestampMs)
        assertTrue(snap.recentEntries.isEmpty())
    }

    @Test
    fun recordsAggregatesAndPersistsAcrossReload() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_net_persist", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val tracker = NetworkUsageTracker(prefs)
        tracker.record(
            category = NetworkUsageCategory.GEMINI_AI,
            label = "Chat (gemini-2.5-flash)",
            bytesSent = 420L,
            bytesReceived = 880L,
            durationMs = 1350L,
            succeeded = true,
            timestampMs = 1_700_000_000_000L
        )
        tracker.record(
            category = NetworkUsageCategory.WEB_SEARCH,
            label = "Consulta news.google.com",
            bytesSent = 110L,
            bytesReceived = 15_000L,
            durationMs = 640L,
            succeeded = true,
            timestampMs = 1_700_000_005_000L
        )
        tracker.record(
            category = NetworkUsageCategory.IMAGE_GEN,
            label = "Imagem (Pollinations)",
            bytesSent = 180L,
            bytesReceived = 0L,
            durationMs = 4200L,
            succeeded = false,
            timestampMs = 1_700_000_010_000L
        )

        val reloaded = NetworkUsageTracker(prefs).snapshot.value
        assertEquals(710L, reloaded.totalSentBytes)
        assertEquals(15_880L, reloaded.totalReceivedBytes)
        assertEquals(16_590L, reloaded.totalBytes)
        assertEquals(3, reloaded.totalRequests)
        assertEquals(1, reloaded.failedRequests)
        assertEquals(1_700_000_000_000L, reloaded.sinceTimestampMs)
        assertEquals(3, reloaded.recentEntries.size)
        // Most recent first
        assertEquals(NetworkUsageCategory.IMAGE_GEN, reloaded.recentEntries.first().category)
        assertFalse(reloaded.recentEntries.first().succeeded)
        assertFalse(reloaded.recentEntries.first().isEstimatedPayload)
        assertTrue(reloaded.recentEntries.last().isEstimatedPayload)
        assertEquals(1_300L, reloaded.categoryTotals[NetworkUsageCategory.GEMINI_AI]?.totalBytes)
        assertEquals(15_110L, reloaded.categoryTotals[NetworkUsageCategory.WEB_SEARCH]?.totalBytes)
        assertEquals(1, reloaded.categoryTotals[NetworkUsageCategory.IMAGE_GEN]?.failedRequests)
    }

    @Test
    fun capsRecentEntriesAndClearsCleanly() {
        val tracker = createTracker("test_net_cap_clear")
        repeat(75) { i ->
            tracker.record(
                category = NetworkUsageCategory.UPDATES,
                label = "Check $i",
                bytesSent = 50L,
                bytesReceived = 100L,
                durationMs = 120L,
                succeeded = true,
                timestampMs = 1_700_000_000_000L + i
            )
        }
        val beforeClear = tracker.snapshot.value
        assertEquals(75, beforeClear.totalRequests)
        assertEquals(60, beforeClear.recentEntries.size)
        assertEquals("Check 74", beforeClear.recentEntries.first().label)

        tracker.clear()
        val afterClear = tracker.snapshot.value
        assertEquals(0, afterClear.totalRequests)
        assertEquals(0L, afterClear.totalBytes)
        assertTrue(afterClear.recentEntries.isEmpty())
        assertTrue(afterClear.categoryTotals.isEmpty())
    }

    @Test
    fun formatsBytesInPtBr() {
        assertEquals("0 B", NetworkUsageTracker.formatBytes(0L))
        assertEquals("512 B", NetworkUsageTracker.formatBytes(512L))
        assertEquals("1,5 KB", NetworkUsageTracker.formatBytes(1536L))
        assertEquals("2,00 MB", NetworkUsageTracker.formatBytes(2L * 1024L * 1024L))
        assertEquals("1,00 GB", NetworkUsageTracker.formatBytes(1024L * 1024L * 1024L))
    }
}
