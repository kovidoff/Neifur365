package app.neifur

import app.neifur.core.CoalescedCache
import app.neifur.core.normalizePosterDiskKey
import app.neifur.core.runCatchingCancellable
import app.neifur.ui.screens.normalizeMirrorHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class CacheAndStabilityTest {

    @Test
    fun coalescedCacheEvictsLruAndExpiresTtl() = runBlocking {
        var now = 1000L
        val cache = CoalescedCache<String, Int>(maxSize = 2, ttlMs = 500L, clock = { now })

        cache.put("a", 1)
        cache.put("b", 2)
        // Touch "a" so "b" becomes least-recently-used.
        assertEquals(1, cache.peek("a"))
        cache.put("c", 3)

        assertEquals(1, cache.peek("a"))
        assertNull(cache.peek("b"))
        assertEquals(3, cache.peek("c"))

        // Advance past TTL.
        now = 1500L
        assertNull(cache.peek("a"))
        assertNull(cache.peek("c"))
    }

    @Test
    fun coalescedCacheSharesSingleInFlightFetchAndSupportsNullValues() = runBlocking {
        val calls = AtomicInteger(0)
        val cache = CoalescedCache<Long, String?>(maxSize = 16, ttlMs = 10_000L)

        val results = (1..8).map {
            async {
                cache.getOrFetch(42L) {
                    calls.incrementAndGet()
                    delay(40)
                    null
                }
            }
        }.awaitAll()

        assertEquals(1, calls.get())
        assertTrue(results.all { it == null })
        assertTrue(cache.peekEntry(42L) != null)
        // Force refresh re-fetches even with cached hit.
        val refreshed = cache.getOrFetch(42L, force = true) {
            calls.incrementAndGet()
            "ok"
        }
        assertEquals("ok", refreshed)
        assertEquals(2, calls.get())
    }

    @Test
    fun coalescedCacheReleasesLockWhenFirstWaiterCancels() = runBlocking {
        val cache = CoalescedCache<String, String>(maxSize = 8, ttlMs = 10_000L)
        val first = async {
            cache.getOrFetch("k") {
                delay(5_000)
                "first"
            }
        }
        delay(20)
        first.cancel()

        val second = cache.getOrFetch("k") { "recovered" }
        assertEquals("recovered", second)
        assertEquals("recovered", cache.peek("k"))
    }

    @Test
    fun normalizePosterDiskKeyUnifiesAnime365Mirrors() {
        val a = normalizePosterDiskKey("https://smotret-anime.app/posters/12345.jpg?v=2")
        val b = normalizePosterDiskKey("https://anime365.ru/posters/12345.jpg?v=2")
        val c = normalizePosterDiskKey("https://cdn.smotret-anime.co/posters/12345.jpg?v=2")
        val shiki = normalizePosterDiskKey("https://shikimori.io/uploads/poster/1.jpg")

        assertEquals("a365:/posters/12345.jpg?v=2", a)
        assertEquals(a, b)
        assertEquals(a, c)
        assertEquals("https://shikimori.io/uploads/poster/1.jpg", shiki)
    }

    @Test
    fun runCatchingCancellableRethrowsCancellationButWrapsOtherErrors() {
        var rethrown = false
        try {
            runCatchingCancellable { throw CancellationException("stop") }
        } catch (_: CancellationException) {
            rethrown = true
        }
        assertTrue(rethrown)

        val err = runCatchingCancellable { throw IllegalStateException("boom") }
        assertFalse(err.isSuccess)
        assertEquals("boom", err.exceptionOrNull()?.message)
    }

    @Test
    fun normalizeMirrorHostStripsSchemePathAndRejectsInvalidInput() {
        assertEquals("smotret-anime.app", normalizeMirrorHost(" https://Smotret-Anime.APP/catalog/ "))
        assertEquals("anime365.ru", normalizeMirrorHost("http://anime365.ru."))
        assertNull(normalizeMirrorHost(""))
        assertNull(normalizeMirrorHost("localhost"))
        assertNull(normalizeMirrorHost("bad host.ru"))
    }
}
