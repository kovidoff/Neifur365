package app.neifur

import app.neifur.core.CoalescedCache
import app.neifur.core.isRecognizedTelegramChannelHtml
import app.neifur.data.a365.Episode
import app.neifur.data.a365.Series
import app.neifur.downloads.decodeDownloadQueueStrict
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
