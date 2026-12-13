package app.neifur

import app.neifur.data.a365.ListEntry
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.a365.ListsState
import app.neifur.data.a365.Series
import app.neifur.data.a365.SeriesGenre
import app.neifur.data.pushRecentSearch
import app.neifur.data.shikimori.parseShikimoriSimilar
import app.neifur.downloads.QueuedDownloadDto
import app.neifur.downloads.decodeDownloadQueue
import app.neifur.downloads.encodeDownloadQueue
import app.neifur.ui.screens.CatalogQuery
import app.neifur.ui.screens.catalogFilterSummary
import app.neifur.ui.screens.computeWatchStats
import app.neifur.ui.screens.formatWatchTime
import app.neifur.ui.screens.pickRandomSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.random.Random

class CatalogAndStatsTest {
    @Test
    fun recentSearchNormalisesDeduplicatesAndCaps() {
        val initial = listOf("Фрирен", "Наруто", "Блич")
        assertEquals(initial, pushRecentSearch(initial, " "))
        assertEquals(initial, pushRecentSearch(initial, "а"))
        assertEquals(
            listOf("наруто", "Фрирен", "Блич"),
            pushRecentSearch(initial, "  наруто  "),
        )
        assertEquals(
            listOf("Магическая битва", "Фрирен", "Наруто"),
            pushRecentSearch(initial, "Магическая   битва", limit = 3),
        )
    }

    @Test
    fun pickRandomRespectsExcludedAndListedFallback() {
        val pool = listOf(Series(id = 1), Series(id = 2), Series(id = 3))
        val rng = Random(42)

        // Excludes 1 (seen) and 2 (listed), leaving only 3.
        val picked = pickRandomSeries(pool, excludeIds = setOf(1), listedIds = setOf(2), hideListed = true, random = rng)
        assertEquals(3L, picked?.id)

        // When every unseen title is listed, falls back to unseen listed titles instead of returning null.
        val fallback = pickRandomSeries(pool, excludeIds = setOf(1), listedIds = setOf(2, 3), hideListed = true, random = rng)
        assertEquals(true, fallback?.id in setOf(2L, 3L))

        // When everything is excluded, returns null so caller can start a new cycle.
        assertNull(pickRandomSeries(pool, excludeIds = setOf(1, 2, 3), listedIds = emptySet(), hideListed = false, random = rng))

        // Strictly hiding listed titles returns null when all unseen items in pool are already listed.
        assertNull(pickRandomSeries(pool, excludeIds = setOf(1), listedIds = setOf(2, 3), hideListed = true, random = rng, strictHideListed = true))
    }

    @Test
    fun catalogFilterSummaryReflectsActiveFilters() {
        assertEquals("По всему каталогу", catalogFilterSummary(CatalogQuery()))
        assertEquals(
            "«Фрирен» · TV сериал · Онгоинг · 2024",
            catalogFilterSummary(CatalogQuery(search = "Фрирен", kind = "tv", airing = true, year = 2024)),
        )
    }

    @Test
    fun computeWatchStatsCalculatesTimeScoresAndGenres() {
        val titles = mapOf(
            1L to ListedTitle(
                ListEntry(1, "Frieren", watched = 28, total = 28, score = 10, status = ListStatus.Completed),
                Series(id = 1, type = "tv", genres = listOf(SeriesGenre(1, "Фэнтези"), SeriesGenre(2, "Драма"), SeriesGenre(1, "Фэнтези"))),
            ),
            2L to ListedTitle(
                ListEntry(2, "Your Name", watched = 1, total = 1, score = 9, status = ListStatus.Completed),
                Series(id = 2, type = "movie", genres = listOf(SeriesGenre(2, "Драма"), SeriesGenre(3, "Романтика"))),
            ),
            3L to ListedTitle(
                ListEntry(3, "Watching Show", watched = 6, total = 12, score = 8, status = ListStatus.Watching),
                Series(id = 3, type = "tv", genres = listOf(SeriesGenre(1, "Фэнтези"))),
            ),
            4L to ListedTitle(
                ListEntry(4, "Planned Show", watched = 0, total = 12, score = null, status = ListStatus.Planned),
                Series(id = 4, type = "tv", genres = listOf(SeriesGenre(4, "Комедия"))),
            ),
        )
        val stats = computeWatchStats(ListsState(loaded = true, titles = titles))
        assertEquals(4, stats.totalTitles)
        assertEquals(3, stats.touchedTitles)
        assertEquals(2, stats.completedTitles)
        assertEquals(35, stats.totalEpisodes)
        // (28 + 6) * 24 + 1 * 95 = 816 + 95 = 911 min
        assertEquals(911, stats.estimatedMinutes)
        assertEquals(9.0, stats.meanScore!!, 0.001)
        assertEquals(3, stats.ratedCount)
        assertEquals(1, stats.scoreHistogram[10])
        assertEquals(1, stats.scoreHistogram[9])
        assertEquals(1, stats.scoreHistogram[8])
        assertEquals(0, stats.scoreHistogram[7])
        // Planned genres are excluded when active genres exist; Фэнтези (2) and Драма (2) tie alphabetically -> Драма, Фэнтези
        assertEquals(listOf("Драма" to 2, "Фэнтези" to 2, "Романтика" to 1), stats.topGenres)
        assertEquals(mapOf("Фэнтези" to 1, "Драма" to 2, "Романтика" to 3), stats.topGenreIds)
    }

    @Test
    fun formatWatchTimeCoversMinutesHoursAndDays() {
        assertEquals("0\u00A0ч" to "пока без\u00A0серий", formatWatchTime(0))
        assertEquals("48\u00A0мин" to "меньше часа", formatWatchTime(48))
        assertEquals("15\u00A0ч" to "примерно по\u00A024\u00A0мин", formatWatchTime(911))
        assertEquals("48\u00A0ч" to "≈\u00A02,0\u00A0дн.", formatWatchTime(48 * 60))
    }

    @Test
    fun libraryQuickFiltersFilterWatchingAndCompleted() {
        val watchingOngoingWithNew = ListedTitle(
            ListEntry(1, "Airing", watched = 4, total = 12, score = null, status = ListStatus.Watching),
            Series(id = 1, isAiring = 1),
            aired = 6,
        )
        val watchingFinishedCaughtUp = ListedTitle(
            ListEntry(2, "Done", watched = 12, total = 12, score = null, status = ListStatus.Watching),
            Series(id = 2, isAiring = 0),
            aired = 12,
        )
        val completedRated = ListedTitle(
            ListEntry(3, "Rated", watched = 12, total = 12, score = 9, status = ListStatus.Completed),
            Series(id = 3),
        )
        val completedUnrated = ListedTitle(
            ListEntry(4, "Unrated", watched = 12, total = 12, score = null, status = ListStatus.Completed),
            Series(id = 4),
        )

        val watching = listOf(watchingOngoingWithNew, watchingFinishedCaughtUp)
        assertEquals(listOf(watchingOngoingWithNew), app.neifur.ui.screens.applyListQuickFilter(watching, ListStatus.Watching, app.neifur.ui.screens.ListQuickFilter.Ongoing))
        assertEquals(listOf(watchingOngoingWithNew), app.neifur.ui.screens.applyListQuickFilter(watching, ListStatus.Watching, app.neifur.ui.screens.ListQuickFilter.NewEpisodes))
        assertEquals(watching, app.neifur.ui.screens.applyListQuickFilter(watching, ListStatus.Watching, app.neifur.ui.screens.ListQuickFilter.All))

        val completed = listOf(completedRated, completedUnrated)
        assertEquals(listOf(completedUnrated), app.neifur.ui.screens.applyListQuickFilter(completed, ListStatus.Completed, app.neifur.ui.screens.ListQuickFilter.Unrated))
    }

    @Test
    fun catalogSummaryIncludesSeasonAndMultipleGenresAndRandomChecksMalIds() {
        val summary = catalogFilterSummary(
            CatalogQuery(kind = "tv", genreIds = setOf(2, 8), season = "Весна 2026")
        )
        assertEquals("TV сериал · Приключения, Драма · Весна 2026", summary)

        // Studio mode creates negative synthetic series ids with real myAnimeListId; hideListed checks listedMalIds too.
        val studioItems = listOf(
            Series(id = -101, myAnimeListId = 101),
            Series(id = -202, myAnimeListId = 202),
        )
        val picked = pickRandomSeries(
            pool = studioItems,
            excludeIds = emptySet(),
            listedIds = setOf(999L),
            hideListed = true,
            random = Random(0),
            listedMalIds = setOf(101L),
        )
        assertEquals(-202L, picked?.id)
    }

    @Test
    fun parseShikimoriSimilarResolvesRelativePostersAndSkipsMusic() {
        val raw = """
            [
              {"id":52991,"name":"Sousou no Frieren","russian":"Провожающая в последний путь Фрирен","kind":"tv","score":"9.30","status":"released","episodes":28,"aired_on":"2023-09-29","image":{"original":"/system/animes/original/52991.jpg?1","preview":"/system/animes/preview/52991.jpg?1"}},
              {"id":99999,"name":"OP Video","kind":"music","score":"7.0","episodes":1,"image":{"original":"https://cdn.example/op.jpg"}}
            ]
        """.trimIndent()
        val parsed = parseShikimoriSimilar(raw)
        assertEquals(1, parsed.size)
        val a = parsed.first()
        assertEquals("52991", a.id)
        assertEquals("Провожающая в последний путь Фрирен", a.title)
        assertEquals(2023, a.airedOn?.year)
        assertEquals(28, a.episodes)
        assertEquals("https://shikimori.io/system/animes/original/52991.jpg?1", a.poster?.full)
        assertEquals("https://shikimori.io/system/animes/preview/52991.jpg?1", a.poster?.mainUrl)
    }

    @Test
    fun downloadQueueJsonRoundTrips() {
        val items = listOf(
            QueuedDownloadDto(
                episodeId = 1001L,
                animeId = "30414",
                animeTitle = "Фрирен",
                animePoster = "https://cdn.example/p.jpg",
                episodeNumber = 5,
                episodeLabel = "Серия 5",
                pickKey = "voice|AniLibria",
                pickName = "AniLibria",
                bytes = 12_345_678L,
                totalBytes = 100_000_000L,
            )
        )
        val encoded = encodeDownloadQueue(items)
        val decoded = decodeDownloadQueue(encoded)
        assertEquals(items, decoded)
    }
}
