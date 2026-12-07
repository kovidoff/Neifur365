package app.neifur

import app.neifur.data.LabsSettings
import app.neifur.data.NewYearNightOverride
import app.neifur.data.WatchEntry
import app.neifur.data.WinterOverride
import app.neifur.data.a365.ListEntry
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.a365.ListsState
import app.neifur.data.a365.Series
import app.neifur.data.a365.SeriesGenre
import app.neifur.data.a365.Titles
import app.neifur.data.decodeLabs
import app.neifur.data.encodeLabs
import app.neifur.data.labsSummary
import app.neifur.seasonal.WrappedScope
import app.neifur.seasonal.celebrationTargetYear
import app.neifur.seasonal.computeWrappedReport
import app.neifur.seasonal.demoWrappedReport
import app.neifur.seasonal.isInWinterWindow
import app.neifur.seasonal.isNewYearCelebration
import app.neifur.seasonal.isWinterUiActive
import app.neifur.seasonal.parseYearMonth
import app.neifur.seasonal.winterCountdownText
import app.neifur.ui.AccentPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SeasonalAndWrappedTest {

    @Test
    fun labsSettingsRoundTripsAndFormatsSummary() {
        val custom = LabsSettings(
            winterOverride = WinterOverride.ForceOn,
            newYearNightOverride = NewYearNightOverride.ForceOn,
            wrappedDemo = true,
        )
        assertEquals(custom, decodeLabs(encodeLabs(custom)))
        assertEquals(LabsSettings(), decodeLabs(null))
        assertEquals(LabsSettings(), decodeLabs("{invalid"))

        assertEquals("по умолчанию", labsSummary(LabsSettings()))
        val sum = labsSummary(custom)
        assertTrue(sum.contains("Всегда вкл"))
        assertTrue(sum.contains("31 дек / 1 янв"))
        assertTrue(sum.contains("демо"))
    }

    @Test
    fun winterEventDatesAndOverridesWorkCleanly() {
        assertTrue(isInWinterWindow(LocalDate.of(2026, 12, 7)))
        assertTrue(isInWinterWindow(LocalDate.of(2027, 1, 15)))
        assertFalse(isInWinterWindow(LocalDate.of(2027, 1, 16)))
        assertFalse(isInWinterWindow(LocalDate.of(2026, 11, 16)))

        // Auto obeys both eventActive, userEnabled, and date window
        assertTrue(isWinterUiActive(userEnabled = true, override = WinterOverride.Auto, today = LocalDate.of(2026, 12, 7), eventActive = true))
        assertFalse(isWinterUiActive(userEnabled = false, override = WinterOverride.Auto, today = LocalDate.of(2026, 12, 7), eventActive = true))
        assertFalse(isWinterUiActive(userEnabled = true, override = WinterOverride.Auto, today = LocalDate.of(2027, 2, 1), eventActive = true))
        assertFalse(isWinterUiActive(userEnabled = true, override = WinterOverride.Auto, today = LocalDate.of(2026, 12, 7), eventActive = false))

        // Labs ForceOn / ForceOff override everything
        assertTrue(isWinterUiActive(userEnabled = false, override = WinterOverride.ForceOn, today = LocalDate.of(2027, 2, 1), eventActive = false))
        assertFalse(isWinterUiActive(userEnabled = true, override = WinterOverride.ForceOff, today = LocalDate.of(2026, 12, 31), eventActive = true))

        // New Year celebration window & countdown
        assertFalse(isNewYearCelebration(NewYearNightOverride.Auto, LocalDate.of(2026, 12, 7), winterActive = true))
        assertTrue(isNewYearCelebration(NewYearNightOverride.Auto, LocalDate.of(2026, 12, 31), winterActive = true))
        assertTrue(isNewYearCelebration(NewYearNightOverride.Auto, LocalDate.of(2027, 1, 1), winterActive = true))
        assertTrue(isNewYearCelebration(NewYearNightOverride.Auto, LocalDate.of(2027, 1, 3), winterActive = true))
        assertFalse(isNewYearCelebration(NewYearNightOverride.Auto, LocalDate.of(2027, 1, 4), winterActive = true))
        assertTrue(isNewYearCelebration(NewYearNightOverride.ForceOn, LocalDate.of(2026, 12, 7), winterActive = true))
        assertFalse(isNewYearCelebration(NewYearNightOverride.ForceOn, LocalDate.of(2026, 12, 31), winterActive = false))

        assertEquals(2027, celebrationTargetYear(LocalDate.of(2026, 12, 31)))
        assertEquals(2027, celebrationTargetYear(LocalDate.of(2027, 1, 1)))

        assertEquals("До 2027 · 25 дней", winterCountdownText(LocalDate.of(2026, 12, 7)))
        assertEquals("До 2027 · 2 дня", winterCountdownText(LocalDate.of(2026, 12, 30)))
        assertEquals("С Новым 2027 годом!", winterCountdownText(LocalDate.of(2026, 12, 31)))
        assertEquals("С Новым 2027 годом!", winterCountdownText(LocalDate.of(2027, 1, 1)))
        assertEquals("Зимний сезон · 2027", winterCountdownText(LocalDate.of(2027, 1, 10)))
        assertNull(winterCountdownText(LocalDate.of(2027, 2, 1)))
        assertEquals("С Новым 2027 годом!", winterCountdownText(LocalDate.of(2026, 12, 7), NewYearNightOverride.ForceOn))
    }

    @Test
    fun parseYearMonthAndSeasonalAccentPresetsWork() {
        assertEquals(2026 to 11, parseYearMonth("2026-11-24T19:10:00Z"))
        assertEquals(2026 to 2, parseYearMonth(" 2026-02-01 00:00:00"))
        assertNull(parseYearMonth(null))
        assertNull(parseYearMonth("2026-13-01"))
        assertNull(parseYearMonth("bad-date"))

        assertEquals(AccentPreset.Aurora, AccentPreset.of("aurora"))
        assertEquals(AccentPreset.Festive, AccentPreset.of("festive"))
        assertTrue(AccentPreset.Aurora.seasonal)
        assertTrue(AccentPreset.Festive.seasonal)
        assertFalse(AccentPreset.Violet.seasonal)
    }

    private fun titled(
        id: Long,
        title: String,
        watched: Int,
        score: Int?,
        status: ListStatus,
        startedAt: String? = null,
        endedAt: String? = null,
        updatedAt: String? = null,
        rewatches: Int = 0,
        genres: List<String> = emptyList(),
    ): ListedTitle = ListedTitle(
        entry = ListEntry(
            seriesId = id,
            title = title,
            watched = watched,
            total = 24,
            score = score,
            status = status,
            updatedAt = updatedAt,
            startedAt = startedAt,
            endedAt = endedAt,
            rewatches = rewatches,
        ),
        series = Series(
            id = id,
            titles = Titles(ru = title),
            numberOfEpisodes = 24,
            genres = genres.mapIndexed { idx, g -> SeriesGenre(idx + 1, g) },
        ),
    )

    @Test
    fun wrappedReportFilters2026AndComputesStatsAndFallback() {
        val zone = ZoneId.of("Europe/Moscow")
        val titles2026 = mapOf(
            1L to titled(1, "Фрирен", 28, 10, ListStatus.Completed, endedAt = "2026-11-20T12:00:00Z", genres = listOf("Фэнтези", "Драма")),
            2L to titled(2, "Врата Штейна", 24, 9, ListStatus.Completed, updatedAt = "2026-12-01T18:00:00Z", rewatches = 1, genres = listOf("Фэнтези")),
            3L to titled(3, "Резеро", 12, 9, ListStatus.Watching, startedAt = "2026-12-03T20:00:00Z", genres = listOf("Фэнтези", "Экшен")),
            4L to titled(4, "Старый тайтл", 50, 8, ListStatus.Completed, endedAt = "2024-05-01T10:00:00Z", genres = listOf("Комедия")),
        )
        val nightHistory = listOf(
            WatchEntry("1", "Фрирен", episode = 1, updatedAt = 1795125600_000L), // 23:00 UTC+3
            WatchEntry("2", "Врата Штейна", episode = 2, updatedAt = 1795129200_000L),
            WatchEntry("3", "Резеро", episode = 3, updatedAt = 1795212000_000L),
        )
        val report2026 = computeWrappedReport(
            profileName = "Nikodim",
            avatarUrl = null,
            lists = ListsState(loaded = true, titles = titles2026),
            history = nightHistory,
            favouriteStudios = listOf("VoiceRu|anilibria" to "AniLibria"),
            picks = emptyMap(),
            preferredKind = "VoiceRu",
            targetYear = 2026,
            zoneId = zone,
        )

        assertEquals(WrappedScope.Year2026, report2026.scope)
        assertEquals(3, report2026.titlesCount)
        assertEquals(2, report2026.completedCount)
        assertEquals(28 + 24 + 12, report2026.episodesCount)
        assertEquals("Фрирен", report2026.topTitles.first().title)
        assertEquals("Врата Штейна", report2026.marathonTitle?.title) // 24 + 1*12 = 36 > 28
        assertEquals("Фэнтези", report2026.topGenres.first().name)
        assertEquals("AniLibria", report2026.favoriteStudio)
        assertEquals("Ночной зритель", report2026.peakTimeOfDay?.title)
        assertTrue(report2026.hasMonthlyChart)
        assertEquals(1, report2026.monthlyCounts[10]) // Nov (0-based 10)
        assertEquals(2, report2026.monthlyCounts[11]) // Dec (0-based 11)

        // Fallback to AllTime when fewer than 3 titles have 2026 dates
        val fallbackTitles = mapOf(
            1L to titled(1, "Старый 1", 12, 10, ListStatus.Completed, endedAt = "2024-01-01"),
            2L to titled(2, "Старый 2", 24, 9, ListStatus.Completed, endedAt = "2024-02-01"),
            3L to titled(3, "2026 один", 6, 8, ListStatus.Watching, updatedAt = "2026-12-01"),
        )
        val reportAll = computeWrappedReport(
            profileName = "Nikodim",
            avatarUrl = null,
            lists = ListsState(loaded = true, titles = fallbackTitles),
            history = emptyList(),
            favouriteStudios = emptyList(),
            picks = mapOf("1" to "VoiceRu|sovetromantica"),
            preferredKind = "SubRu",
        )
        assertEquals(WrappedScope.AllTime, reportAll.scope)
        assertEquals(3, reportAll.titlesCount)
        assertEquals("Sovetromantica", reportAll.favoriteStudio)
        assertEquals("Русские субтитры", reportAll.preferredFormatLabel)

        val demo = demoWrappedReport("Tester", null)
        assertTrue(demo.isDemo)
        assertTrue(demo.hasMonthlyChart)
        assertEquals(4, demo.topTitles.size)
    }
}
