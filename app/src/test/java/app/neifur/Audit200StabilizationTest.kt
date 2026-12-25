package app.neifur

import app.neifur.alerts.mergeSeenMarks
import app.neifur.core.CoalescedCache
import app.neifur.core.isRecognizedTelegramChannelHtml
import app.neifur.data.WatchEntry
import app.neifur.data.a365.Episode
import app.neifur.data.a365.Series
import app.neifur.downloads.SnapshotReadStatus
import app.neifur.downloads.decodeDownloadQueueStrict
import app.neifur.downloads.readQueueSnapshot
import app.neifur.downloads.shouldCleanupOrphanParts
import app.neifur.player.buildWatchedEpisodeIds
import app.neifur.player.resolvePreservePaused
import app.neifur.player.resolveResumePosition
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class Audit200StabilizationTest {
    @Test fun coalescedCacheClearPreventsInFlightRepopulation() = runBlocking {
        val cache = CoalescedCache<String, String>(maxSize = 8, ttlMs = 60_000L)
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()

        val inFlight = async {
            cache.getOrFetch("k") {
                entered.complete(Unit)
                release.await()
                "stale"
            }
        }

        entered.await()
        cache.clear()
        release.complete(Unit)

        assertEquals("stale", inFlight.await())
        assertNull(cache.peek("k"))
    }

    @Test fun decodeDownloadQueueStrictRejectsTruncatedJson() {
        val emptyResult = decodeDownloadQueueStrict("[]")
        assertTrue(emptyResult.isSuccess)
        assertTrue(emptyResult.getOrThrow().isEmpty())

        val truncatedResult = decodeDownloadQueueStrict("[{\"episodeId\": 123, \"animeId\":")
        assertTrue(truncatedResult.isFailure)

        val garbageResult = decodeDownloadQueueStrict("not json")
        assertTrue(garbageResult.isFailure)
    }

    @Test fun seriesPlayableSortsFractionalEpisodesByDoubleEvenWithInvertedIds() {
        val series = Series(
            id = 1L,
            episodes = listOf(
                Episode(id = 100L, episodeInt = 3.0, isActive = 1),
                Episode(id = 300L, episodeInt = 2.5, isActive = 1),
                Episode(id = 200L, episodeInt = 2.0, isActive = 1),
                Episode(id = 50L, episodeInt = 2.5, isActive = 1),
            ),
        )

        assertEquals(
            listOf(200L, 50L, 300L, 100L),
            series.playable.map { it.id },
        )
    }

    @Test fun recognizesOnlyRealTelegramChannelMarkup() {
        assertFalse(isRecognizedTelegramChannelHtml(""))
        assertFalse(isRecognizedTelegramChannelHtml("<html><body>502 Bad Gateway</body></html>"))
        assertFalse(isRecognizedTelegramChannelHtml("<html><head><title>Captcha</title></head></html>"))
        assertTrue(isRecognizedTelegramChannelHtml("<div class=\"tgme_widget_message\">hello</div>"))
        assertTrue(isRecognizedTelegramChannelHtml("<div class=\"tgme_channel_info\">Neifur 365</div>"))
    }

    @Test fun readQueueSnapshotHandlesRecoveryAndReadErrorsWithoutDeletingParts() {
        val dir = Files.createTempDirectory("nf-queue-test").toFile()
        try {
            val missing = File(dir, "missing.json")
            val missingBak = File(dir, "missing.json.bak")
            val missingRead = readQueueSnapshot(missing, missingBak)
            assertEquals(SnapshotReadStatus.PrimaryOk, missingRead.status)
            assertTrue(missingRead.items.isEmpty())

            val validJson = "[{\"episodeId\":42,\"animeId\":\"7\",\"animeTitle\":\"Demo\",\"episodeNumber\":1,\"episodeLabel\":\"Серия 1\"}]"
            val corrupt = File(dir, "queue.json").apply { writeText("{broken") }
            val bak = File(dir, "queue.json.bak").apply { writeText(validJson) }
            val recovered = readQueueSnapshot(corrupt, bak)
            assertEquals(SnapshotReadStatus.BackupRecovered, recovered.status)
            assertEquals(listOf(42L), recovered.items.map { it.episodeId })
            assertFalse(shouldCleanupOrphanParts(SnapshotReadStatus.PrimaryOk, recovered.status))
            assertTrue(shouldCleanupOrphanParts(SnapshotReadStatus.PrimaryOk, SnapshotReadStatus.PrimaryOk))
            assertFalse(shouldCleanupOrphanParts(SnapshotReadStatus.BackupRecovered, SnapshotReadStatus.PrimaryOk))

            val badBak = File(dir, "bad.json.bak").apply { writeText("still broken") }
            assertEquals(SnapshotReadStatus.Failed, readQueueSnapshot(corrupt, badBak).status)

            // Passing a directory triggers IOException on readText(); must return Failed rather than throwing.
            val unreadableDir = File(dir, "as-dir").apply { mkdirs() }
            assertEquals(SnapshotReadStatus.Failed, readQueueSnapshot(unreadableDir, File(dir, "none.bak")).status)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun mergeSeenMarksAdvancesOnlyPostedAlertsAndDropsUnfollowed() {
        val baseline = mapOf(1L to 3, 2L to 4, 3L to 5, 4L to 6, 5L to 7, 99L to 1)
        val alertSeen = mapOf(1L to 4, 2L to 5, 3L to 6, 4L to 7, 5L to 8)
        val posted = setOf(2L)
        val followed = setOf(1L, 2L, 3L, 4L, 5L)

        val merged = mergeSeenMarks(baseline, alertSeen, posted, followed)

        assertEquals(mapOf(1L to 3, 2L to 5, 3L to 5, 4L to 6, 5L to 7), merged)
        assertNull(merged[99L])
    }

    @Test fun buildWatchedEpisodeIdsMatchesLegacyAndFractionalRules() {
        val episodes = listOf(
            Episode(id = 10L, episodeInt = 1.0, isActive = 1),
            Episode(id = 11L, episodeInt = 2.0, isActive = 1),
            Episode(id = 12L, episodeInt = 12.0, isActive = 1),
            Episode(id = 125L, episodeInt = 12.5, isActive = 1),
            Episode(id = 20L, episodeInt = 3.0, isActive = 1),
            Episode(id = 21L, episodeInt = 3.0, isActive = 1), // ambiguous duplicate number 3
        )
        val history = listOf(
            // Entry with explicit episodeId=999 must NOT mark episodeId=10 just because episode==1
            WatchEntry("a", "Title", null, episode = 1, positionSec = 100.0, durationSec = 100.0, updatedAt = 10L, episodeId = 999L),
            // Legacy entry without episodeId marks unambiguous episode 2
            WatchEntry("a", "Title", null, episode = 2, positionSec = 100.0, durationSec = 100.0, updatedAt = 9L, episodeId = null),
            // Legacy entry without episodeId must NOT mark ambiguous number 3
            WatchEntry("a", "Title", null, episode = 3, positionSec = 100.0, durationSec = 100.0, updatedAt = 8L, episodeId = null),
            // Another anime must be ignored completely
            WatchEntry("b", "Other", null, episode = 1, positionSec = 100.0, durationSec = 100.0, updatedAt = 20L, episodeId = 10L),
        )

        val watchedLocalOnly = buildWatchedEpisodeIds("a", episodes, history, watchedOnSite = 0)
        assertFalse(10L in watchedLocalOnly) // explicit episodeId=999 must not bleed to id=10
        assertTrue(11L in watchedLocalOnly)  // legacy unambiguous match
        assertFalse(12L in watchedLocalOnly)
        assertFalse(125L in watchedLocalOnly)
        assertFalse(20L in watchedLocalOnly)
        assertFalse(21L in watchedLocalOnly)

        val watchedWithSite = buildWatchedEpisodeIds("a", episodes, history, watchedOnSite = 12)
        assertTrue(10L in watchedWithSite)
        assertTrue(11L in watchedWithSite)
        assertFalse(12L in watchedWithSite)  // number 12 is shared with fractional 12.5 -> ambiguous
        assertFalse(125L in watchedWithSite) // fractional 12.5 must not be marked by watchedOnSite=12
        assertFalse(20L in watchedWithSite)  // ambiguous duplicate number 3
        assertFalse(21L in watchedWithSite)
    }

    @Test fun resolveResumePositionAndPausePreservePlaybackState() {
        assertEquals(185.5, resolveResumePosition(loaded = true, currentPos = 185.5, pendingPos = 42.0, streamStart = 10.0), 0.001)
        assertEquals(42.0, resolveResumePosition(loaded = false, currentPos = 0.0, pendingPos = 42.0, streamStart = 10.0), 0.001)
        assertEquals(10.0, resolveResumePosition(loaded = false, currentPos = 0.0, pendingPos = null, streamStart = 10.0), 0.001)
        assertEquals(0.0, resolveResumePosition(loaded = false, currentPos = 0.0, pendingPos = null, streamStart = 0.0), 0.001)

        assertTrue(resolvePreservePaused(loaded = true, playerPaused = true, streamPaused = false))
        assertFalse(resolvePreservePaused(loaded = true, playerPaused = false, streamPaused = true))
        assertTrue(resolvePreservePaused(loaded = false, playerPaused = false, streamPaused = true))
        assertFalse(resolvePreservePaused(loaded = false, playerPaused = true, streamPaused = false))
    }
}
