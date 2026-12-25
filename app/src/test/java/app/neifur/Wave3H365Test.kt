package app.neifur

import app.neifur.data.a365.Translation
import app.neifur.h365.H365Genres
import app.neifur.h365.cleanH365Description
import app.neifur.h365.isCensored
import app.neifur.h365.isDeprecatedH365Host
import app.neifur.h365.isUncensored
import app.neifur.h365.normalizeH365PosterUrl
import app.neifur.player.canAutoEnterPip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Wave3H365Test {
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
}
