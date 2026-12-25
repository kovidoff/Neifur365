package app.neifur

import app.neifur.data.a365.Episode
import app.neifur.data.a365.ListEntry
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.a365.Series
import app.neifur.data.a365.Titles
import app.neifur.data.a365.Translation
import app.neifur.data.a365.TranslationKind
import app.neifur.h365.H365Genres
import app.neifur.h365.H365Studios
import app.neifur.h365.buildH365ReleaseEntries
import app.neifur.h365.cleanH365Description
import app.neifur.h365.computeH365DurationMinutes
import app.neifur.h365.formatH365RelativeRelease
import app.neifur.h365.formatH365ReleaseDay
import app.neifur.h365.groupH365ReleasesByDay
import app.neifur.h365.h365ExitHandler
import app.neifur.h365.isCensored
import app.neifur.h365.isDeprecatedH365Host
import app.neifur.h365.isUncensored
import app.neifur.h365.normalizeH365PosterUrl
import app.neifur.h365.parseH365DateTime
import app.neifur.player.canAutoEnterPip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class Wave3H365Test {
    @Test fun closeAndStopCannotPopTheScreenUnderH365() {
        for (origin in listOf("home", "settings/h365")) {
            val stack = mutableListOf(origin, "h365")
            lateinit var exit: () -> Unit
            var pops = 0
            exit = h365ExitHandler(isCurrent = { stack.lastOrNull() == "h365" }) {
                if (++pops == 1) exit() // synchronous stop while navigation is still in progress
                stack.removeAt(stack.lastIndex)
            }
            exit()
            exit() // another tap while the exit animation is running
            assertEquals(1, pops)
            assertEquals(listOf(origin), stack)
        }
    }

    @Test fun staleH365ExitCannotCloseAnotherEntryAfterReopening() {
        val first = Any()
        val second = Any()
        var current: Any? = first
        val oldExit = h365ExitHandler({ current === first }) { current = null }
        current = second
        val newExit = h365ExitHandler({ current === second }) { current = null }
        oldExit()
        assertTrue(current === second)
        newExit()
        assertNull(current)
    }

    @Test fun normalizesDeprecatedH365PosterUrlsAndHosts() {
        assertTrue(isDeprecatedH365Host("hentai365.ru"))
        assertTrue(isDeprecatedH365Host("www.hentai365.ru"))
        assertTrue(isDeprecatedH365Host("smotret-hentai.ru"))
        assertFalse(isDeprecatedH365Host("hentai365.org"))
        assertFalse(isDeprecatedH365Host("h365-art.org"))

        assertEquals(
            "https://hentai365.org/posters/24504.jpg",
            normalizeH365PosterUrl("https://hentai365.ru/posters/24504.jpg"),
        )
        assertEquals(
            "https://hentai365.org/posters/1.200x600.0.jpg?v=2",
            normalizeH365PosterUrl("http://www.smotret-hentai.ru/posters/1.200x600.0.jpg?v=2"),
        )
        assertEquals(
            "https://h365-art.org/posters/24504.jpg",
            normalizeH365PosterUrl("https://h365-art.org/posters/24504.jpg"),
        )
        assertNull(normalizeH365PosterUrl(null))
    }

    @Test fun cleansBbCodeAndSpoilersFromDescriptions() {
        val raw = "Начало [character=12]Герой[/character] и [[ссылка]]\r\n[spoiler=скрыть]секрет[/spoiler]\n\n\n\nФинал"
        assertEquals("Начало Герой и ссылка\n\nФинал", cleanH365Description(raw))
        assertEquals("", cleanH365Description(null))
    }

    @Test fun detectsUncensoredAndCensoredTranslations() {
        val uncQuality = Translation(id = 1, qualityType = "uncensored", authorsSummary = "Studio")
        assertTrue(uncQuality.isUncensored)
        assertFalse(uncQuality.isCensored)

        val uncText = Translation(id = 2, authorsSummary = "Studio [Без цензуры]")
        assertTrue(uncText.isUncensored)
        assertFalse(uncText.isCensored)

        val cens = Translation(id = 3, authorsSummary = "Studio [С цензурой]")
        assertFalse(cens.isUncensored)
        assertTrue(cens.isCensored)
    }

    @Test fun privateSessionBlocksAutoPip() {
        assertTrue(canAutoEnterPip(loaded = true, paused = false, ended = false, isPrivate = false))
        assertFalse(canAutoEnterPip(loaded = true, paused = false, ended = false, isPrivate = true))
        assertFalse(canAutoEnterPip(loaded = true, paused = true, ended = false, isPrivate = false))
    }

    @Test fun h365GenresAreUniqueAndContainCoreEntries() {
        assertTrue(H365Genres.isNotEmpty())
        assertEquals(H365Genres.size, H365Genres.map { it.first }.distinct().size)
        val ids = H365Genres.map { it.first }.toSet()
        assertTrue(12 in ids)
        assertTrue(49 in ids)
    }

    @Test fun computesRepresentativeDurationMinutes() {
        val trs = listOf(
            Translation(id = 1, duration = 0.0),
            Translation(id = 2, duration = 1200.0),
            Translation(id = 3, duration = 1500.0),
            Translation(id = 4, duration = 1800.0),
        )
        assertEquals(25, computeH365DurationMinutes(trs))
        assertNull(computeH365DurationMinutes(listOf(Translation(id = 1, duration = 15.0))))
        assertNull(computeH365DurationMinutes(emptyList()))
    }

    @Test fun h365StudiosPrioritizeUncensoredAndFavourites() {
        val eps = listOf(Episode(id = 10, episodeInt = 1.0), Episode(id = 11, episodeInt = 2.0))
        val trs = listOf(
            Translation(id = 1, episodeId = 10, type = "voiceRu", authorsSummary = "CensTeam [С цензурой]", priority = 100),
            Translation(id = 2, episodeId = 11, type = "voiceRu", authorsSummary = "CensTeam [С цензурой]", priority = 100),
            Translation(id = 3, episodeId = 10, type = "voiceRu", authorsSummary = "UncTeam [Без цензуры]", priority = 50),
            Translation(id = 4, episodeId = 11, type = "voiceRu", authorsSummary = "UncTeam [Без цензуры]", priority = 50),
            Translation(id = 5, episodeId = 10, type = "voiceRu", authorsSummary = "FavTeam", priority = 10),
            Translation(id = 6, episodeId = 11, type = "voiceRu", authorsSummary = "FavTeam", priority = 10),
        )
        val studios = H365Studios.build(trs)
        val grouped = H365Studios.grouped(studios, eps)[TranslationKind.VoiceRu].orEmpty()
        assertEquals("UncTeam", grouped.first().author)
        assertTrue(grouped.first().uncensored)
        assertEquals("CensTeam", grouped.last().author)
        assertTrue(grouped.last().censored)

        val autoChosen = H365Studios.choose(studios, pick = null, TranslationKind.VoiceRu, emptySet(), eps, 0)
        assertEquals("UncTeam", autoChosen?.author)

        val favChosen = H365Studios.choose(studios, pick = null, TranslationKind.VoiceRu, setOf("VoiceRu|favteam"), eps, 0)
        assertEquals("FavTeam", favChosen?.author)
    }

    @Test fun parsesDedupsGroupsAndFormatsH365Releases() {
        val moscow = ZoneId.of("Europe/Moscow")
        val s1 = Series(id = 100, titles = Titles(ru = "Тайтл 1"))
        val s2 = Series(id = 200, titles = Titles(ru = "Тайтл 2"))
        val e1 = Episode(id = 1001, episodeInt = 1.0)
        val e2 = Episode(id = 2001, episodeInt = 2.0)
        val trs = listOf(
            Translation(
                id = 1, episodeId = 1001, seriesId = 100, type = "voiceRu",
                authorsSummary = "StudioA [Без цензуры]", addedDateTime = "2026-12-25 14:00:00",
                series = s1, episode = e1,
            ),
            // Duplicate of #1
            Translation(
                id = 2, episodeId = 1001, seriesId = 100, type = "voiceRu",
                authorsSummary = "StudioA [Без цензуры]", addedDateTime = "2026-12-25 14:05:00",
                series = s1, episode = e1,
            ),
            Translation(
                id = 3, episodeId = 2001, seriesId = 200, type = "subRu",
                authorsSummary = "SubTeam", addedDateTime = "2026-12-24 10:00:00",
                series = s2, episode = e2,
            ),
        )
        val listed = mapOf(
            100L to ListedTitle(ListEntry(100L, "Тайтл 1", 0, 2, null, ListStatus.Watching), s1),
        )

        val all = buildH365ReleaseEntries(trs, listed, targetZone = moscow)
        assertEquals(2, all.size)

        val uncOnly = buildH365ReleaseEntries(trs, listed, onlyUncensored = true, targetZone = moscow)
        assertEquals(1, uncOnly.size)
        assertEquals(100L, uncOnly.first().series.id)

        val mineOnly = buildH365ReleaseEntries(trs, listed, onlyMine = true, targetZone = moscow)
        assertEquals(1, mineOnly.size)

        val groups = groupH365ReleasesByDay(all)
        assertEquals(2, groups.size)
        assertEquals("Сегодня", formatH365ReleaseDay(groups[0].first, LocalDate.of(2026, 12, 25)))
        assertEquals("Вчера", formatH365ReleaseDay(groups[1].first, LocalDate.of(2026, 12, 25)))

        val at = parseH365DateTime("2026-12-25 14:00:00", moscow, moscow)!!
        assertEquals("только что", formatH365RelativeRelease(at, ZonedDateTime.of(2026, 12, 25, 14, 1, 0, 0, moscow)))
        assertEquals("30 мин назад", formatH365RelativeRelease(at, ZonedDateTime.of(2026, 12, 25, 14, 30, 0, 0, moscow)))
        assertEquals("3 ч назад", formatH365RelativeRelease(at, ZonedDateTime.of(2026, 12, 25, 17, 0, 0, 0, moscow)))
    }
}
