package app.neifur

import app.neifur.core.await
import app.neifur.data.SettingsBackup
import app.neifur.data.WatchEntry
import app.neifur.data.a365.ListEntry
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.a365.ListsState
import app.neifur.data.a365.Series
import app.neifur.data.a365.Titles
import app.neifur.data.a365.mergeRefreshedLists
import app.neifur.data.decodeSettingsBackup
import app.neifur.data.encodeSettingsBackup
import app.neifur.data.findForEpisode
import app.neifur.data.sameEpisodeAs
import app.neifur.downloads.DownloadResponseCheck
import app.neifur.downloads.OwnershipLostException
import app.neifur.downloads.commitDownloadedFile
import app.neifur.downloads.validateDownloadResponse
import app.neifur.seasonal.WrappedScopeChoice
import app.neifur.seasonal.computeWrappedReport
import app.neifur.ui.screens.ContinuePlayTarget
import app.neifur.ui.screens.continueTargetFor
import app.neifur.ui.screens.readUtf8Bounded
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.Job
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.nio.file.Files
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.startCoroutine

class AuditFixesTest {

    @Test
    fun ui10CancelledAwaitClosesLateResponseBody() {
        class FakeCall : Call {
            var cb: Callback? = null
            var cancelled = false
            override fun request(): Request = Request.Builder().url("https://example.invalid").build()
            override fun enqueue(responseCallback: Callback) { cb = responseCallback }
            override fun execute(): Response = throw AssertionError()
            override fun cancel() { cancelled = true }
            override fun isExecuted(): Boolean = cb != null
            override fun isCanceled(): Boolean = cancelled
            override fun timeout(): Timeout = Timeout.NONE
            override fun clone(): Call = FakeCall()
        }

        for (cancelBeforeResponse in listOf(false, true)) {
            val call = FakeCall()
            val job: CompletableJob = Job()
            val closed = AtomicBoolean(false)
            val delivered = AtomicBoolean(false)
            val body = object : ResponseBody() {
                val src: BufferedSource = object : ForwardingSource(Buffer().writeUtf8("ok")) {
                    override fun close() {
                        closed.set(true)
                        super.close()
                    }
                }.buffer()
                override fun contentType(): MediaType? = null
                override fun contentLength(): Long = 2L
                override fun source(): BufferedSource = src
            }
            val resp = Response.Builder()
                .request(call.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body)
                .build()

            val block: suspend () -> Response = { call.await() }
            block.startCoroutine(object : Continuation<Response> {
                override val context: CoroutineContext = job
                override fun resumeWith(result: Result<Response>) {
                    result.getOrNull()?.let { r ->
                        delivered.set(true)
                        r.close()
                    }
                }
            })

            if (cancelBeforeResponse) job.cancel(null)
            call.cb!!.onResponse(call, resp)

            if (cancelBeforeResponse) {
                assertTrue(call.cancelled)
                assertFalse(delivered.get())
                assertTrue("ResponseBody must be closed when await() was cancelled before onResponse", closed.get())
            } else {
                assertFalse(call.cancelled)
                assertTrue(delivered.get())
                assertTrue(closed.get())
            }
        }
    }

    @Test
    fun bk01AndBk02RejectEmptyJsonAndOversizedStream() {
        for (invalidRaw in listOf("{}", """{"unrelated":123}""", """{"app":"Neifur365"}""", """{"version":1}""")) {
            val failed = runCatching { decodeSettingsBackup(invalidRaw) }.isFailure
            assertTrue("Expected failure for backup payload: $invalidRaw", failed)
        }
        val valid = SettingsBackup(quality = 720, aniSkip = true)
        assertEquals(valid, decodeSettingsBackup(encodeSettingsBackup(valid)))

        val small = readUtf8Bounded(ByteArrayInputStream("hello".toByteArray()), maxBytes = 10)
        assertEquals("hello", small)
        val tooBig = runCatching {
            readUtf8Bounded(ByteArrayInputStream(ByteArray(32)), maxBytes = 16)
        }.isFailure
        assertTrue(tooBig)
    }

    @Test
    fun pl02EpisodeIdSeparatesFractionalAndUnnumberedEpisodes() {
        val ep12 = WatchEntry("1", "Show", null, episode = 12, positionSec = 100.0, durationSec = 1400.0, updatedAt = 10L, episodeId = 1012L)
        val ep12Half = WatchEntry("1", "Show", null, episode = 12, positionSec = 250.0, durationSec = 1400.0, updatedAt = 20L, episodeId = 1013L)
        assertFalse(ep12.sameEpisodeAs(ep12Half))

        val specA = WatchEntry("1", "Show", null, episode = 0, positionSec = 50.0, durationSec = 500.0, updatedAt = 30L, episodeId = 2001L)
        val specB = WatchEntry("1", "Show", null, episode = 0, positionSec = 150.0, durationSec = 500.0, updatedAt = 40L, episodeId = 2002L)
        val legacy5 = WatchEntry("1", "Show", null, episode = 5, positionSec = 300.0, durationSec = 1400.0, updatedAt = 50L, episodeId = null)
        val entries = listOf(ep12, ep12Half, specA, specB, legacy5)

        assertEquals(100.0, entries.findForEpisode("1", 1012L, 12, ambiguousNumber = true)!!.positionSec, 0.01)
        assertEquals(250.0, entries.findForEpisode("1", 1013L, 12, ambiguousNumber = true)!!.positionSec, 0.01)
        assertEquals(50.0, entries.findForEpisode("1", 2001L, 0, ambiguousNumber = true)!!.positionSec, 0.01)
        assertEquals(150.0, entries.findForEpisode("1", 2002L, 0, ambiguousNumber = true)!!.positionSec, 0.01)
        // Legacy episodeId == null resolves unambiguously when number is unique
        assertEquals(300.0, entries.findForEpisode("1", 9999L, 5, ambiguousNumber = false)!!.positionSec, 0.01)
        assertNull(entries.findForEpisode("1", 9999L, 5, ambiguousNumber = true))
    }

    @Test
    fun dl02ValidatesHtmlAndContentRangeStrictly() {
        assertTrue(validateDownloadResponse(200, "text/html; charset=utf-8", null, 512L, 0L) is DownloadResponseCheck.Invalid)
        assertTrue(validateDownloadResponse(206, "video/mp4", null, 1000L, 0L) is DownloadResponseCheck.Invalid)
        assertTrue(validateDownloadResponse(206, "video/mp4", null, 1000L, 500L) is DownloadResponseCheck.RestartFromZero)
        assertTrue(validateDownloadResponse(206, "video/mp4", "bytes 100-999/5000", 900L, 500L) is DownloadResponseCheck.RestartFromZero)

        val chunkFromZero = validateDownloadResponse(206, "video/mp4", "bytes 0-999/5000", 1000L, 0L)
        assertEquals(DownloadResponseCheck.Valid(isPartial = false, totalBytes = 5000L, endExclusive = 1000L), chunkFromZero)

        val chunkResume = validateDownloadResponse(206, "video/mp4", "bytes 500-4999/5000", 4500L, 500L)
        assertEquals(DownloadResponseCheck.Valid(isPartial = true, totalBytes = 5000L), chunkResume)

        val full200 = validateDownloadResponse(200, "video/mp4", null, 123456L, 0L)
        assertEquals(DownloadResponseCheck.Valid(isPartial = false, totalBytes = 123456L), full200)
    }

    @Test
    fun wr02AndWr05MinutesStayConsistentWithTotalAndEmptyListHasNoActivity() {
        val singleRewatched = mapOf(
            1L to ListedTitle(
                entry = ListEntry(1L, "Тайтл", watched = 12, total = 12, score = 9, status = ListStatus.Completed, endedAt = "2026-11-01", rewatches = 1),
                series = Series(1L, titles = Titles(ru = "Тайтл"), numberOfEpisodes = 12, type = "tv"),
            )
        )
        val singleReport = computeWrappedReport(
            profileName = "Viewer",
            avatarUrl = null,
            lists = ListsState(loaded = true, titles = singleRewatched),
            history = emptyList(),
            favouriteStudios = emptyList(),
            picks = emptyMap(),
            preferredKind = "VoiceRu",
            targetYear = 2026,
            scopeChoice = WrappedScopeChoice.Year2026,
            zoneId = ZoneId.of("Europe/Moscow"),
        )
        assertEquals(288, singleReport.estimatedMinutes)
        assertTrue(singleReport.topTitles.first().minutesTotal <= singleReport.estimatedMinutes)

        val emptyReport = computeWrappedReport(
            profileName = "Empty",
            avatarUrl = null,
            lists = ListsState(loaded = true, titles = emptyMap()),
            history = emptyList(),
            favouriteStudios = emptyList(),
            picks = emptyMap(),
            preferredKind = "VoiceRu",
            targetYear = 2026,
        )
        assertFalse(emptyReport.hasActivity)
        assertTrue(emptyReport.topTitles.isEmpty())
        assertNull(emptyReport.quiz)
    }

    @Test
    fun sy04RefreshMergePreservesPendingAndConfirmedMutations() {
        val staleServer = mapOf(
            1L to "score8-server",
            2L to "deleted-item-still-on-server",
            3L to "untouched-updated-on-server",
        )
        val localCurrent = mapOf(
            1L to "score10-confirmed",
            3L to "old-local-3",
            4L to "new-pending-addition",
        )
        val merged = mergeRefreshedLists(
            fetched = staleServer,
            current = localCurrent,
            startGen = 5L,
            currentMutationGen = 7L,
            mutatedAtGen = mapOf(
                1L to 6L, // confirmed mutation after refresh started
                2L to 7L, // confirmed deletion (absent from localCurrent) after refresh started
                3L to 3L, // older mutation before refresh started -> server should win
            ),
            pendingSeriesIds = setOf(4L), // in-flight optimistic addition
        )
        assertEquals("score10-confirmed", merged[1L])
        assertFalse(merged.containsKey(2L))
        assertEquals("untouched-updated-on-server", merged[3L])
        assertEquals("new-pending-addition", merged[4L])
    }

    @Test
    fun pl02ContinueTargetUsesEpisodeIdForUnfinishedAndAdvancesOnlyWhenFinished() {
        val midSpecial = WatchEntry(
            animeId = "42",
            title = "Show",
            episode = 12,
            positionSec = 300.0,
            durationSec = 1400.0,
            episodeId = 900125L,
            episodeLabel = "12.5",
        )
        assertEquals(ContinuePlayTarget(12, 900125L), continueTargetFor(midSpecial, listWatched = 0))
        assertEquals(ContinuePlayTarget(12, 900125L), continueTargetFor(midSpecial, listWatched = 12))
        assertEquals(ContinuePlayTarget(16, null), continueTargetFor(midSpecial, listWatched = 15))

        val finishedEp = midSpecial.copy(positionSec = 1350.0)
        assertEquals(ContinuePlayTarget(13, null), continueTargetFor(finishedEp, listWatched = 12))
    }

    @Test
    fun dl03AndDl04CommitDownloadedFileRollsBackOnIndexErrorAndOwnershipLoss() {
        val dir = Files.createTempDirectory("neifur-dl-commit").toFile()
        try {
            // DL-04: writeIndex fails -> no orphan final file, prior backup restored, part preserved.
            val partA = dir.resolve("ep_1_part.mp4.part").apply { writeText("new-bytes") }
            val finalA = dir.resolve("ep_1.mp4").apply { writeText("old-valid") }
            var ownershipCalled = false
            val indexFail = commitDownloadedFile(
                partFile = partA,
                finalFile = finalA,
                restorePartOnOwnershipLoss = { false },
                writeIndex = { Result.failure(IOException("ENOSPC")) },
                rollbackIndex = {},
                commitOwnership = { ownershipCalled = true; true },
            )
            assertTrue(indexFail.isFailure)
            assertFalse(ownershipCalled)
            assertEquals("old-valid", finalA.readText())
            assertEquals("new-bytes", partA.readText())

            // DL-03: ownership lost after writeIndex -> rollbackIndex called, final deleted on cancel, part restored on pause.
            val partB = dir.resolve("ep_2_part.mp4.part").apply { writeText("paused-bytes") }
            val finalB = dir.resolve("ep_2.mp4")
            var indexRolledBack = false
            val pauseRace = commitDownloadedFile(
                partFile = partB,
                finalFile = finalB,
                restorePartOnOwnershipLoss = { true },
                writeIndex = { Result.success(Unit) },
                rollbackIndex = { indexRolledBack = true },
                commitOwnership = { false },
            )
            assertTrue(pauseRace.exceptionOrNull() is OwnershipLostException)
            assertTrue(indexRolledBack)
            assertFalse(finalB.exists())
            assertEquals("paused-bytes", partB.readText())

            // Happy path succeeds and removes backup.
            val happy = commitDownloadedFile(
                partFile = partB,
                finalFile = finalB,
                restorePartOnOwnershipLoss = { false },
                writeIndex = { size ->
                    assertEquals("paused-bytes".length.toLong(), size)
                    Result.success(Unit)
                },
                rollbackIndex = { throw AssertionError("unexpected rollback") },
                commitOwnership = { true },
            )
            assertEquals("paused-bytes".length.toLong(), happy.getOrThrow())
            assertEquals("paused-bytes", finalB.readText())
            assertFalse(partB.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
