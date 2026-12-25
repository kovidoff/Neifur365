package app.neifur

import app.neifur.core.CoalescedCache
import app.neifur.downloads.SnapshotReadStatus
import app.neifur.downloads.decodeDownloadQueueStrict
import app.neifur.downloads.readQueueSnapshot
import app.neifur.downloads.shouldCleanupOrphanParts
import app.neifur.downloads.writeDownloadSnapshot
import app.neifur.h365.SessionCookieJar
import app.neifur.player.resolveResumePosition
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicLong

class Recovery200Test {
    @Test fun queuedFetchBeforeLogoutDoesNotRefillClearedCache() = runBlocking {
        val cache = CoalescedCache<String, String>(2, 60_000)
        val release = CompletableDeferred<Unit>()
        val first = async(start = CoroutineStart.UNDISPATCHED) {
            cache.getOrFetch("series") { release.await(); "old" }
        }
        val queued = async(start = CoroutineStart.UNDISPATCHED) {
            cache.getOrFetch("series", force = true) { "also old" }
        }
        cache.clear()
        release.complete(Unit)
        first.await()
        queued.await()
        assertNull(cache.peek("series"))
        assertEquals("new", cache.getOrFetch("series") { "new" })
    }

    @Test fun endFileRetainsLastPositionEvenAfterLoadedWasCleared() {
        assertEquals(1080.0, resolveResumePosition(false, 1080.0, null, 0.0), 0.0)
        assertEquals(1080.0, resolveResumePosition(false, 1080.0, 40.0, 10.0), 0.0)
        assertEquals(0.0, resolveResumePosition(true, 0.0, 40.0, 10.0), 0.0)
        assertEquals(0.0, resolveResumePosition(false, 0.0, 0.0, 10.0), 0.0)
        assertEquals(40.0, resolveResumePosition(false, Double.NaN, 40.0, 10.0), 0.0)
    }

    private fun withQueue(block: (File, File) -> Unit) {
        val dir = Files.createTempDirectory("nf-recovery").toFile()
        try {
            block(File(dir, "queue.json"), File(dir, "queue.json.bak"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun missingPrimaryDoesNotHideBackupOrAuthorizeCleanup() = withQueue { file, bak ->
        bak.writeText("[]")
        val status = readQueueSnapshot(file, bak).status
        assertEquals(SnapshotReadStatus.BackupRecovered, status)
        assertFalse(shouldCleanupOrphanParts(SnapshotReadStatus.PrimaryOk, status))
        bak.writeText("broken")
        assertEquals(SnapshotReadStatus.Failed, readQueueSnapshot(file, bak).status)
    }

    @Test fun rotationKeepsLastDecodableBackupDuringRecovery() = withQueue { file, bak ->
        val good = """[{"episodeId":42,"animeId":"7","animeTitle":"Demo","episodeNumber":1,"episodeLabel":"1"}]"""
        bak.writeText(good)
        file.writeText("[")
        fun write(raw: String) = writeDownloadSnapshot(file, raw) { decodeDownloadQueueStrict(it).isSuccess }.getOrThrow()
        write("[]")
        assertEquals(good, bak.readText())
        assertEquals("[]", file.readText())
        write(good)
        assertEquals("[]", bak.readText())
        assertEquals(42L, readQueueSnapshot(file, bak).items.single().episodeId)
    }

    @Test fun lateCookieResponseCannotRepopulateOrOverwriteAnotherSession() {
        val gen = AtomicLong()
        val lock = Any()
        val url = "https://example.test/".toHttpUrl()
        val store = object : CookieJar {
            var value = emptyList<Cookie>()
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) { value = cookies }
            override fun loadForRequest(url: HttpUrl) = value
        }
        fun jar() = SessionCookieJar(store, gen, lock, gen.get())
        fun sample(value: String) = listOf(Cookie.Builder().domain(url.host).name("session").value(value).build())
        val first = jar()
        first.saveFromResponse(url, sample("first"))
        assertEquals(sample("first"), first.loadForRequest(url))
        synchronized(lock) { gen.incrementAndGet(); store.value = emptyList() }
        first.saveFromResponse(url, sample("late"))
        assertTrue(store.value.isEmpty())
        val second = jar()
        second.saveFromResponse(url, sample("second"))
        first.saveFromResponse(url, emptyList())
        assertTrue(first.loadForRequest(url).isEmpty())
        assertEquals(sample("second"), second.loadForRequest(url))
    }
}
