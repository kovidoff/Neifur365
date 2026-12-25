package app.neifur

import app.neifur.alerts.EpisodeAlerts
import app.neifur.alerts.confirmedAccount
import app.neifur.alerts.mergeSeenMarks
import app.neifur.data.AlertCursor
import app.neifur.data.PreferenceReads
import app.neifur.data.a365.AccountState
import app.neifur.data.a365.Profile
import app.neifur.data.a365.mergeRefreshedLists
import app.neifur.data.decodeAlertCursors
import app.neifur.data.encodeAlertCursors
import app.neifur.data.shikimori.scheduleBatches
import app.neifur.h365.PendingH365Watch
import app.neifur.h365.AiredPasses
import app.neifur.h365.decodeH365Watches
import app.neifur.h365.encodeH365Watches
import app.neifur.h365.privateWebHosts
import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class Release200RecoveryTest {
    @Test fun lateCardsTriggerOneFollowUpAndFullRefreshHasPriority() = runBlocking {
        val queue = AiredPasses()
        val passes = mutableListOf<Boolean>()
        queue.request(false)
        queue.drain { missing ->
            passes += missing
            if (passes.size == 1) {
                queue.request(true)
                queue.request(true)
            } else if (passes.size == 2) {
                queue.request(false)
                queue.request(true)
            }
        }
        assertEquals(listOf(false, true, false), passes)
    }

    @Test fun startupWaitsForRetryWithoutEmittingFactoryDefaults() = runBlocking {
        var attempts = 0
        val prefs = PreferenceReads(flow {
            if (++attempts < 4) throw IOException("temporary")
            emit("saved")
        })
        withTimeout(5_000) {
            val read = async { prefs.data.first() }
            prefs.failed.first { it }
            assertFalse(read.isCompleted)
            prefs.retry()
            assertEquals("saved", read.await())
            assertFalse(prefs.failed.value)
        }
    }

    @Test fun onlyConfirmedProfileCanRunAlerts() {
        val owner = AccountState.SignedIn(Profile(5L, "Test", null))
        assertNull(confirmedAccount(AccountState.Unknown, false))
        assertNull(confirmedAccount(owner, true))
        assertNull(confirmedAccount(AccountState.SignedOut, true))
        assertEquals(false, confirmedAccount(AccountState.SignedOut, false))
        assertEquals(true, confirmedAccount(owner, false))
    }

    @Test fun lateTranslationSurvivesRestartAndPostsOnlyOnce() {
        val old = decodeAlertCursors("10\t10").getValue(10L)
        val next = old.advance(listOf(12), 10)
        val restored = decodeAlertCursors(encodeAlertCursors(mapOf(10L to next))).getValue(10L)
        assertTrue(restored.needs(11, 10))
        assertFalse(restored.needs(12, 10))
        val done = restored.advance(listOf(11), 10)
        assertFalse(done.needs(11, 10))
        assertEquals(12, done.high)
        assertFalse(restored.needs(11, 11))
    }

    @Test fun failedPostDoesNotConsumeGapsOrAdvanceMaximum() {
        val old = mapOf(1L to AlertCursor(10))
        val next = mapOf(1L to AlertCursor(10).advance(listOf(12), 10))
        assertEquals(old, mergeSeenMarks(old, next, emptySet(), setOf(1L)))
        assertEquals(next, mergeSeenMarks(old, next, setOf(1L), setOf(1L)))
        assertTrue(AlertCursor(0).advance(listOf(500), 0).missing.size <= 50)
    }

    @Test fun headlineDoesNotInventMissingEpisodes() {
        assertEquals("Вышли серии 1, 3, 7", EpisodeAlerts.headline(listOf(1, 3, 7)))
        assertEquals("Вышли серии 2–4", EpisodeAlerts.headline(listOf(2, 3, 4)))
    }

    @Test fun scheduleFetchesAllPagesAndCanRetryOnlyMissingIds() {
        val wanted = (0L..103L).toSet()
        val pages = scheduleBatches(wanted, setOf("1", "2"))
        assertEquals(listOf(50, 50, 1), pages.map { it.size })
        assertEquals((3L..103L).toList(), pages.flatten())
        assertEquals(pages.drop(1), scheduleBatches(wanted, (1..52).map { it.toString() }.toSet()))
    }

    @Test fun privateCleanupNeverIncludesMainOrUnrelatedHosts() {
        val hosts = privateWebHosts(listOf("www.hentai365.org", "a.h365-art.org", "anime365.ru", "fakehentai365.org", "hentai365.org.invalid"))
        assertTrue("a.h365-art.org" in hosts)
        assertTrue("hentai365.org" in hosts)
        assertFalse("anime365.ru" in hosts)
        assertFalse("fakehentai365.org" in hosts)
        assertFalse("hentai365.org.invalid" in hosts)
    }

    @Test fun refreshStartedDuringWriteRetainsJustCommittedEditsAndDeletions() {
        val active = mutableSetOf(1L, 2L)
        val atStart = active.toSet()
        active.clear()
        val merged = mergeRefreshedLists(
            mapOf(1L to "old", 2L to "removed", 3L to "new"),
            mapOf(1L to "edited"), 2, 2, emptyMap(), atStart + active,
        )
        assertEquals(mapOf(1L to "edited", 3L to "new"), merged)
    }

    @Test fun pendingMarksRoundTripAndStaySeparatedByOwner() {
        val mark = PendingH365Watch(5, 6, 9)
        val other = mark.copy(owner = 7)
        val raw = encodeH365Watches(listOf(mark, other, mark))
        val restored = decodeH365Watches("$raw\nmalformed\n0:2:3")
        assertEquals(listOf(mark), restored.filter { it.owner == 5L })
        assertEquals(listOf(other), restored - mark)
    }
}
