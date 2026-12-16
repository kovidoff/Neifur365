package app.neifur

import app.neifur.data.SettingsBackup
import app.neifur.data.WatchEntry
import app.neifur.data.a365.*
import app.neifur.data.shikimori.Poster
import app.neifur.data.shikimori.usablePoster
import app.neifur.downloads.*
import app.neifur.player.*
import app.neifur.ui.screens.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class Release190Test {
    private val episodes = listOf(Episode(100, episodeInt = 12.0), Episode(102, "12.5 серия", 12.5), Episode(103, episodeInt = 13.0))
    private fun listed(id: Long, card: Series? = null) =
        ListedTitle(ListEntry(id, "Тест", 12, 24, null, ListStatus.Watching), card)

    @Test fun sessionCannotFollowAccountChangesOrRelogin() {
        val session = PlaySession(AnimeStub("1", "Тест", null), episodes, 1, null, null, 31L, 7L)
        assertTrue(session.copy(index = 2).matches(31L, 7L))
        assertFalse(session.matches(32L, 7L))
        assertFalse(session.matches(31L, 9L))
        assertFalse(session.matches(null, 7L))
        val guest = session.copy(ownerId = null)
        assertTrue(guest.matches(null, 7L))
        assertFalse(guest.matches(31L, 7L))
    }

    @Test fun homeAndDetailAgreeAtBothProgressThresholds() {
        for ((i, ep) in episodes.take(2).withIndex()) {
            for (position in listOf(85.0, 87.0, 92.0, 93.0)) {
                val entry = WatchEntry("1", "Тест", episode = 12, episodeId = ep.id, episodeLabel = ep.label,
                    positionSec = position, durationSec = 100.0)
                val target = continueTargetFor(entry, 12)
                val line = continueLine(entry, listed(1))
                if (position <= 92) {
                    assertEquals(i, target.indexIn(episodes))
                    assertTrue(line.first.startsWith(ep.label))
                    assertEquals(entry.progress, line.second)
                } else {
                    assertEquals(2, target.indexIn(episodes))
                    assertEquals("Дальше серия 13" to 0f, line)
                }
            }
        }
        assertEquals("Серия 12.5", episodes[1].label)
    }

    @Test fun unnamedSpecialUsesIdentityEvenWithNonzeroSiteCounter() {
        val e = WatchEntry("1", "Тест", episode = 0, episodeId = 2, positionSec = 50.0, durationSec = 100.0)
        val target = continueTargetFor(e, 12)
        assertEquals(1, target.indexIn(listOf(Episode(1), Episode(2))))
        assertEquals(-1, target.indexIn(emptyList()))
    }

    @Test fun responseRejectsConflictingLengthAndActualOverflow() {
        fun range(size: Long) = validateDownloadResponse(206, "video/mp4", "bytes 500-999/1000", size, 500)
        assertTrue(range(600) is DownloadResponseCheck.Invalid)
        assertTrue(range(499) is DownloadResponseCheck.Invalid)
        for (size in listOf(500L, -1L)) {
            val check = range(size) as DownloadResponseCheck.Valid
            assertTrue(check.accepts(500, 500))
            assertFalse(check.accepts(500, 501))
            assertFalse(check.accepts(1000, 1))
        }
        val first = validateDownloadResponse(206, "video/mp4", "bytes 0-499/1000", -1, 0) as DownloadResponseCheck.Valid
        assertEquals(500L, first.endExclusive)
        assertFalse(first.accepts(0, 501))
    }

    @Test fun newTokenDuringCommitKeepsPartAndRollsBackIndex() {
        val dir = Files.createTempDirectory("download-resume").toFile()
        try {
            val part = dir.resolve("ep_3_77_720.mp4.part").apply { writeText("bytes") }
            val video = dir.resolve("ep_3.mp4")
            var newToken: Long? = 1L
            var indexed = false
            val result = commitDownloadedFile(part, video,
                restorePartOnOwnershipLoss = { keepDownloadPart(false, newToken, 1L) },
                writeIndex = { newToken = 2L; indexed = true; Result.success(Unit) },
                rollbackIndex = { indexed = false },
                commitOwnership = { newToken == 1L })
            assertTrue(result.exceptionOrNull() is OwnershipLostException)
            assertFalse(indexed)
            assertEquals("bytes", part.readText())
            assertFalse(video.exists())
            assertTrue(keepDownloadPart(true, null, 1L))
            assertFalse(keepDownloadPart(false, null, 1L))
        } finally { dir.deleteRecursively() }
    }

    @Test fun delayedCancelOnlyCleansUnclaimedFilesOfCancelledEpisodes() {
        val dir = Files.createTempDirectory("download-cleanup").toFile()
        try {
            val names = listOf("ep_1_10_720.mp4.part", "ep_1.ass", "ep_2.mp4.part", "ep_2.vtt", "ep_2.mp4", "ep_21.mp4.part")
            names.forEach { dir.resolve(it).writeText("data") }
            cleanupCancelledParts(dir, setOf(1L, 2L)) { it == 1L }
            assertEquals(setOf(names[0], names[1], names[4], names[5]), dir.list()!!.toSet())
        } finally { dir.deleteRecursively() }
    }

    @Test fun warmLibraryOnlyRequestsMissingMetadata() {
        val titles = (1L..2420L).associateWith { listed(it, Series(it)) }
        assertTrue(missingCardIds(titles).isEmpty())
        assertEquals(listOf(8L, 2421L), missingCardIds(titles + (8L to listed(8)) + (2421L to listed(2421))))
    }

    private fun item(id: Long, planned: Boolean = false) =
        WatchNextItem(Episode(id), AnimeListSeries(id), if (planned) "planned" else "watching")

    @Test fun paginationUsesRawOffsetAndStopsAtPlannedBoundary() {
        val first = WatchPages().append((1L..50L).map { item(it) })
        assertTrue(first.canLoad(false))
        val second = first.append((50L..99L).map { item(it, it >= 81L) })
        assertEquals(100, second.offset)
        assertEquals(99, second.rows.size)
        assertFalse(second.canLoad(false))
        assertTrue(second.canLoad(true))
        assertFalse(second.append(listOf(item(100, true))).canLoad(true))
        assertTrue(WatchPages().append(emptyList()).end)
        assertTrue(first.append(first.rows).end)
    }

    @Test fun plannedQueueItemDoesNotLeakThroughStaleWatchingCache() {
        assertTrue(filterWatchNextForHome(listOf(item(1, true)), mapOf(1L to listed(1)), true).isEmpty())
    }

    @Test fun posterSkipsExplicitMissingImagesWithoutDroppingRealId404() {
        val good = "https://cdn.invalid/anime/404.jpg?real"
        assertNull(usablePoster("https://cdn.invalid/missing_original.jpg"))
        assertNull(usablePoster("https://cdn.invalid/images/not_found.png"))
        assertEquals(good, Poster(main2xUrl = "/missing.png", mainUrl = good).card)
    }

    @Test fun adaptivePlayerDoesNotHoldPortraitOnTabletOrSplitScreen() {
        assertFalse(adaptPortraitWindow(599, false, false))
        for (adaptive in listOf(adaptPortraitWindow(600, false, false), adaptPortraitWindow(360, true, false),
            adaptPortraitWindow(360, false, true))) {
            assertTrue(adaptive)
            assertEquals(900 to 1440, resolvePlayerWindowSize(900, 1440, adaptive))
        }
        assertFalse(shouldFinishOnStop(false, true))
        assertFalse(shouldAutoAdvance(true, false, false, false, false, true, false))
    }

    @Test fun disabledSwipeAndMultiplePointersCannotSeek() {
        assertTrue(SettingsBackup().swipeSeek)
        assertTrue(canSwipeSeek(true, 1))
        assertFalse(canSwipeSeek(false, 1))
        assertFalse(canSwipeSeek(true, 3))
        assertEquals("0.25×", speedLabel(0.25))
        assertEquals("3×", speedLabel(3.0))
    }

    @Test fun linksAreBasedOnKnownIdsAndNeverReopenNeifur() {
        val base = "https://anime365.ru/"
        assertTrue(titleLinks(base, null, 0).isEmpty())
        assertEquals(mapOf("Anime 365" to "https://anime365.ru/catalog/42"), titleLinks(base, 42, null))
        assertEquals("https://myanimelist.net/anime/7", titleLinks(base, 42, 7)["MyAnimeList"])
        assertEquals(listOf("browser"), browserPackages(listOf("app.neifur365", "test", "browser", "browser"), "test"))
    }
}
