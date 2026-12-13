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
import app.neifur.seasonal.WrappedScopeChoice
import app.neifur.seasonal.WrappedStudioKind
import app.neifur.seasonal.WrappedTitleMeta
import app.neifur.seasonal.celebrationTargetYear
import app.neifur.seasonal.computeWrappedReport
import app.neifur.seasonal.demoWrappedReport
import app.neifur.seasonal.isInWinterWindow
import app.neifur.seasonal.isNewYearCelebration
import app.neifur.seasonal.isWinterUiActive
import app.neifur.seasonal.minutesPerEpisode
import app.neifur.seasonal.parseYearMonth
import app.neifur.seasonal.selectWrappedMetaCandidates
import app.neifur.seasonal.winterCountdownText
import app.neifur.seasonal.wrappedTargetYear
import app.neifur.ui.AccentPreset
import app.neifur.ui.screens.catalogSeasonOptions
import app.neifur.ui.screens.filterWinterSeasonRow
import app.neifur.ui.screens.homeNewReleasesYear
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
        )
        assertEquals(custom, decodeLabs(encodeLabs(custom)))
        assertEquals(LabsSettings(), decodeLabs(null))
        assertEquals(LabsSettings(), decodeLabs("{invalid"))

        assertEquals("по умолчанию", labsSummary(LabsSettings()))
        val sum = labsSummary(custom)
        assertTrue(sum.contains("Всегда вкл"))
        assertTrue(sum.contains("1–3 января"))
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

        // New Year celebration window & countdown (Jan 1..3 local device date)
        assertFalse(isNewYearCelebration(NewYearNightOverride.Auto, LocalDate.of(2026, 12, 7), winterActive = true))
        assertFalse(isNewYearCelebration(NewYearNightOverride.Auto, LocalDate.of(2026, 12, 31), winterActive = true))
        assertTrue(isNewYearCelebration(NewYearNightOverride.Auto, LocalDate.of(2027, 1, 1), winterActive = true))
        assertTrue(isNewYearCelebration(NewYearNightOverride.Auto, LocalDate.of(2027, 1, 3), winterActive = true))
        assertFalse(isNewYearCelebration(NewYearNightOverride.Auto, LocalDate.of(2027, 1, 4), winterActive = true))
        assertTrue(isNewYearCelebration(NewYearNightOverride.ForceOn, LocalDate.of(2026, 12, 7), winterActive = true))
        assertFalse(isNewYearCelebration(NewYearNightOverride.ForceOn, LocalDate.of(2026, 12, 31), winterActive = false))

        assertEquals(2027, celebrationTargetYear(LocalDate.of(2026, 12, 31)))
        assertEquals(2027, celebrationTargetYear(LocalDate.of(2027, 1, 1)))

        assertEquals("До 2027 · 25 дней", winterCountdownText(LocalDate.of(2026, 12, 7)))
        assertEquals("До 2027 · 2 дня", winterCountdownText(LocalDate.of(2026, 12, 30)))
        assertEquals("С наступающим 2027!", winterCountdownText(LocalDate.of(2026, 12, 31)))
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
        assertTrue(demo.topTitles.size >= 4)
        assertTrue(demo.quizOptions.size == 3)
    }

    @Test
    fun wrappedWave2LongRunnerScopeComparisonEraPaceLoyaltyAndFilterWork() {
        assertEquals(95, minutesPerEpisode("movie"))
        assertEquals(4, minutesPerEpisode("music"))
        assertEquals(5, minutesPerEpisode("short"))
        assertEquals(24, minutesPerEpisode("ova"))
        assertEquals(14, minutesPerEpisode("ona"))
        assertEquals(24, minutesPerEpisode("tv"))

        val s1 = Series(id = 10, titles = Titles(ru = "Зимний"), year = 2026, season = "winter")
        val s2 = Series(id = 20, titles = Titles(ru = "Онгоинг"), year = 2026, season = "winter")
        val filtered = filterWinterSeasonRow(listOf(s1, s2, s1), listOf(s2))
        assertEquals(listOf(10L), filtered.map { it.id })

        val titles = mapOf(
            1L to ListedTitle(
                entry = ListEntry(
                    seriesId = 1,
                    title = "Фрирен",
                    watched = 28,
                    total = 28,
                    score = 10,
                    status = ListStatus.Completed,
                    startedAt = "2026-01-03T18:00:00Z", // Saturday
                    endedAt = "2026-02-12T22:00:00Z",
                    updatedAt = "2026-02-12T22:00:00Z",
                ),
                series = Series(
                    id = 1,
                    titles = Titles(ru = "Фрирен"),
                    numberOfEpisodes = 28,
                    year = 2023,
                    season = "autumn",
                    type = "tv",
                    myAnimeListScore = 9.3,
                    genres = listOf(SeriesGenre(1, "Фэнтези")),
                ),
            ),
            2L to ListedTitle(
                entry = ListEntry(
                    seriesId = 2,
                    title = "Скрытый бриллиант",
                    watched = 12,
                    total = 12,
                    score = 10,
                    status = ListStatus.Completed,
                    startedAt = "2026-02-01T10:00:00Z",
                    endedAt = "2026-02-01T20:00:00Z",
                    updatedAt = "2026-02-01T20:00:00Z",
                ),
                series = Series(
                    id = 2,
                    titles = Titles(ru = "Скрытый бриллиант"),
                    numberOfEpisodes = 12,
                    year = 2026,
                    season = "winter",
                    type = "tv",
                    myAnimeListScore = 7.2,
                    genres = listOf(SeriesGenre(2, "Драма")),
                ),
            ),
            3L to ListedTitle(
                entry = ListEntry(
                    seriesId = 3,
                    title = "Переоценённый дроп",
                    watched = 3,
                    total = 12,
                    score = 5,
                    status = ListStatus.Dropped,
                    startedAt = "2026-03-07T23:00:00Z",
                    updatedAt = "2026-03-07T23:00:00Z",
                ),
                series = Series(
                    id = 3,
                    titles = Titles(ru = "Переоценённый дроп"),
                    numberOfEpisodes = 12,
                    year = 2026,
                    season = "spring",
                    type = "tv",
                    myAnimeListScore = 8.8,
                    genres = listOf(SeriesGenre(3, "Экшен")),
                ),
            ),
            4L to ListedTitle(
                entry = ListEntry(
                    seriesId = 4,
                    title = "Ван Пис",
                    watched = 1100,
                    total = 1120,
                    score = 9,
                    status = ListStatus.Watching,
                    startedAt = "2021-01-01T12:00:00Z",
                    updatedAt = "2026-04-04T20:00:00Z",
                ),
                series = Series(
                    id = 4,
                    titles = Titles(ru = "Ван Пис"),
                    numberOfEpisodes = 1120,
                    year = 1999,
                    type = "tv",
                    myAnimeListScore = 8.7,
                    genres = listOf(SeriesGenre(4, "Приключения")),
                ),
            ),
            5L to ListedTitle(
                entry = ListEntry(
                    seriesId = 5,
                    title = "Старый фильм",
                    watched = 1,
                    total = 1,
                    score = 8,
                    status = ListStatus.Completed,
                    endedAt = "2024-05-05T15:00:00Z",
                ),
                series = Series(
                    id = 5,
                    titles = Titles(ru = "Старый фильм"),
                    numberOfEpisodes = 1,
                    year = 2019,
                    type = "movie",
                    myAnimeListScore = 8.0,
                ),
            ),
            6L to ListedTitle(
                entry = ListEntry(
                    seriesId = 6,
                    title = "Будущий план 2027",
                    watched = 0,
                    total = 12,
                    score = null,
                    status = ListStatus.Planned,
                    updatedAt = "2026-11-10T12:00:00Z",
                ),
                series = Series(
                    id = 6,
                    titles = Titles(ru = "Будущий план 2027"),
                    numberOfEpisodes = 12,
                    year = 2026,
                    type = "tv",
                    myAnimeListScore = 8.9,
                ),
            ),
        )

        val zone = ZoneId.of("Europe/Moscow")
        val report2026 = computeWrappedReport(
            profileName = "Tester",
            avatarUrl = null,
            lists = ListsState(loaded = true, titles = titles),
            history = emptyList(),
            favouriteStudios = emptyList(),
            picks = emptyMap(),
            preferredKind = "VoiceRu",
            targetYear = 2026,
            scopeChoice = WrappedScopeChoice.Year2026,
            zoneId = zone,
        )

        assertEquals(WrappedScope.Year2026, report2026.scope)
        assertTrue(report2026.canToggleScope)
        assertEquals(4, report2026.titlesCount)
        assertEquals(1, report2026.carriedOverCount)
        assertEquals(28 + 12 + 3, report2026.episodesCount)
        assertEquals(2, report2026.worldComparison?.tensCount)
        assertEquals("Скрытый бриллиант", report2026.worldComparison?.hiddenGem?.title)
        assertEquals("Переоценённый дроп", report2026.worldComparison?.unpopularDrop?.title)
        assertEquals(2, report2026.eraStats?.fresh2026Count)
        assertEquals(1999, report2026.eraStats?.minYear)
        assertEquals("Скрытый бриллиант", report2026.paceStats?.fastestBinge?.title)
        assertEquals("Фрирен", report2026.paceStats?.longestJourney?.title)
        assertEquals(1, report2026.loyaltyStats?.plannedCount)
        assertTrue(report2026.loyaltyStats?.plannedCandidates?.any { it.title == "Будущий план 2027" } == true)
        assertTrue(report2026.peakDayOfWeek != null)
        assertTrue(report2026.peakTimeOfDay != null)
        assertEquals(0, report2026.quizOptions.size) // Only 2 podium candidates after excluding Dropped & carried-over long-runner

        val reportAll = computeWrappedReport(
            profileName = "Tester",
            avatarUrl = null,
            lists = ListsState(loaded = true, titles = titles),
            history = emptyList(),
            favouriteStudios = emptyList(),
            picks = emptyMap(),
            preferredKind = "VoiceRu",
            targetYear = 2026,
            scopeChoice = WrappedScopeChoice.AllTime,
            zoneId = zone,
        )
        assertEquals(WrappedScope.AllTime, reportAll.scope)
        assertEquals(5, reportAll.titlesCount)
        assertEquals(1999, reportAll.eraStats?.minYear)
        assertEquals(3, reportAll.quizOptions.size)
        assertTrue(reportAll.episodesCount > report2026.episodesCount)
    }

    @Test
    fun wrappedDetectsSubtitleRawAndVoiceStudioKindsCorrectly() {
        val sampleTitles = mapOf(
            1L to titled(1, "Тайтл 1", 12, 9, ListStatus.Completed, endedAt = "2026-12-01T12:00:00Z"),
            2L to titled(2, "Тайтл 2", 12, 8, ListStatus.Completed, endedAt = "2026-12-02T12:00:00Z"),
            3L to titled(3, "Тайтл 3", 12, 10, ListStatus.Completed, endedAt = "2026-12-03T12:00:00Z"),
        )
        val lists = ListsState(loaded = true, titles = sampleTitles)

        val subReport = computeWrappedReport(
            profileName = "SubViewer",
            avatarUrl = null,
            lists = lists,
            history = emptyList(),
            favouriteStudios = listOf("SubRu|anislovo" to "AniSlovo"),
            picks = mapOf("1" to "SubRu|anislovo", "2" to "SubRu|anislovo", "3" to "VoiceRu|anilibria"),
            preferredKind = "SubRu",
        )
        assertEquals("AniSlovo", subReport.favoriteStudio)
        assertEquals(WrappedStudioKind.Subtitles, subReport.favoriteStudioKind)
        assertEquals("Любимые субтитры", subReport.favoriteStudioHeader)
        assertEquals("ПЕРЕВОД И РИТМ", subReport.rhythmOverline)

        val voiceReport = computeWrappedReport(
            profileName = "DubViewer",
            avatarUrl = null,
            lists = lists,
            history = emptyList(),
            favouriteStudios = listOf("VoiceRu|anilibria" to "AniLibria"),
            picks = mapOf("1" to "VoiceRu|anilibria"),
            preferredKind = "VoiceRu",
        )
        assertEquals("AniLibria", voiceReport.favoriteStudio)
        assertEquals(WrappedStudioKind.Voice, voiceReport.favoriteStudioKind)
        assertEquals("Любимая студия озвучки", voiceReport.favoriteStudioHeader)
        assertEquals("ОЗВУЧКА И РИТМ", voiceReport.rhythmOverline)

        val rawReport = computeWrappedReport(
            profileName = "RawViewer",
            avatarUrl = null,
            lists = lists,
            history = emptyList(),
            favouriteStudios = emptyList(),
            picks = mapOf("1" to "Raw|ohys"),
            preferredKind = "Raw",
        )
        assertEquals("Ohys", rawReport.favoriteStudio)
        assertEquals(WrappedStudioKind.Raw, rawReport.favoriteStudioKind)
        assertEquals("Любимый релиз (RAW)", rawReport.favoriteStudioHeader)
        assertEquals("ОРИГИНАЛ И РИТМ", rawReport.rhythmOverline)
    }

    @Test
    fun wrappedWave4FixesPodiumQuizSeasonsPaceLoyaltyAndStudioPriority() {
        val zone = ZoneId.of("Europe/Moscow")

        // 1. Weak manual pick (Crunchyroll) on 1 title must NOT override favouriteStudios (AniSlovo)
        val pickConflictTitles = mapOf(
            1L to ListedTitle(
                entry = ListEntry(1, "Тайтл 1", watched = 12, total = 12, score = null, status = ListStatus.Completed, endedAt = "2026-05-01 20:00:00"),
                series = Series(1, titles = Titles(ru = "Полноценный ТВ"), numberOfEpisodes = 12, year = 2026, season = "Лето 2026", type = "tv"),
            ),
            2L to ListedTitle(
                entry = ListEntry(2, "Чиби ONA", watched = 25, total = 25, score = null, status = ListStatus.Completed, endedAt = "2026-06-01 21:00:00"),
                series = Series(2, titles = Titles(ru = "Чиби ONA"), numberOfEpisodes = 25, year = 2026, season = "Лето 2026", type = "short"),
            ),
            3L to ListedTitle(
                entry = ListEntry(3, "Дроп 3/10", watched = 12, total = 12, score = 3, status = ListStatus.Dropped, endedAt = "2026-07-01 22:00:00"),
                series = Series(3, titles = Titles(ru = "Дроп 3/10"), numberOfEpisodes = 12, year = 2026, season = "Лето 2026", type = "tv"),
            ),
            4L to ListedTitle(
                entry = ListEntry(4, "Второй ТВ", watched = 12, total = 12, score = null, status = ListStatus.Completed, endedAt = "2026-08-01 19:00:00"),
                series = Series(4, titles = Titles(ru = "Второй ТВ"), numberOfEpisodes = 12, year = 2026, season = "Лето 2026", type = "tv"),
            ),
            5L to ListedTitle(
                entry = ListEntry(5, "Редактированный из 2023", watched = 24, total = 24, score = 10, status = ListStatus.Completed, startedAt = "2023-01-01 12:00:00", endedAt = "2023-03-01 12:00:00", updatedAt = "2026-11-01 12:00:00"),
                series = Series(5, titles = Titles(ru = "Редактированный из 2023"), numberOfEpisodes = 24, year = 2022, season = "Зима 2022", type = "tv"),
            ),
            // One-click mark (< 10 min) must be rejected as fastest binge
            6L to ListedTitle(
                entry = ListEntry(6, "Фейк запой", watched = 12, total = 12, score = null, status = ListStatus.Completed, startedAt = "2026-09-01 12:00:00", endedAt = "2026-09-01 12:00:02"),
                series = Series(6, titles = Titles(ru = "Фейк запой"), numberOfEpisodes = 12, year = 2026, season = "Осень 2026", type = "tv"),
            ),
            // Ongoing split-cour (> 45 days, same release year) gets friendly seasonal badge
            7L to ListedTitle(
                entry = ListEntry(7, "Онгоинг года", watched = 20, total = 20, score = null, status = ListStatus.Completed, startedAt = "2026-01-10 20:00:00", endedAt = "2026-06-20 20:00:00"),
                series = Series(7, titles = Titles(ru = "Онгоинг года"), numberOfEpisodes = 20, year = 2026, season = "Зима 2026", type = "tv"),
            ),
        )

        val report = computeWrappedReport(
            profileName = "SubFriend",
            avatarUrl = null,
            lists = ListsState(loaded = true, titles = pickConflictTitles),
            history = emptyList(),
            favouriteStudios = listOf("SubRu|anislovo" to "AniSlovo"),
            picks = mapOf("1" to "SubRu|crunchyroll"), // only 1 manual pick
            preferredKind = "SubRu",
            targetYear = 2026,
            scopeChoice = WrappedScopeChoice.Year2026,
            zoneId = zone,
        )

        // AniSlovo wins over 1-title fallback Crunchyroll
        assertEquals("AniSlovo", report.favoriteStudio)
        assertEquals(WrappedStudioKind.Subtitles, report.favoriteStudioKind)
        // Old 2023 Completed title updated in 2026 was NOT pulled into 2026
        assertFalse(report.topTitles.any { it.id == 5L })
        // Dropped & short chibi never win #1 over unrated full TV
        assertFalse(report.topTitlesByScore)
        assertFalse(report.topTitles.first().id == 2L || report.topTitles.first().id == 3L)
        assertEquals("Онгоинг года", report.topTitles.first().title)
        // Russian season "Лето 2026" parsed properly with neuter verb "подарило"
        assertEquals("Лето 2026", report.eraStats?.bestSeason2026?.label)
        assertTrue(report.eraStats?.bestSeason2026?.caption?.contains("подарило") == true)
        // 1-click fake binge rejected, same-year long season gets seasonal badge
        assertNull(report.paceStats?.fastestBinge)
        assertEquals("САМЫЙ ДОЛГИЙ СЕЗОН ВМЕСТЕ", report.paceStats?.longestJourney?.badge)
        // Loyal when dropped == 0 shows no fake 100% / "брошено лишь 0" — dropped is actually 1 here so pct is present; test 0-drop separately
        assertTrue(report.loyaltyStats?.loyaltyPercent != null)

        // 0-drop LoyaltyStats test
        val noDropLists = ListsState(
            loaded = true,
            titles = mapOf(
                1L to titled(1, "Один", 12, 9, ListStatus.Completed, endedAt = "2026-10-01 20:00:00"),
                2L to titled(2, "Два", 12, 8, ListStatus.Completed, endedAt = "2026-10-10 20:00:00"),
                3L to titled(3, "Три", 12, 9, ListStatus.Completed, endedAt = "2026-10-20 20:00:00"),
                4L to titled(4, "Четыре", 12, 8, ListStatus.Completed, endedAt = "2026-10-25 20:00:00"),
            ),
        )
        val noDropReport = computeWrappedReport(
            profileName = "NoDrops",
            avatarUrl = null,
            lists = noDropLists,
            history = emptyList(),
            favouriteStudios = emptyList(),
            picks = emptyMap(),
            preferredKind = "VoiceRu",
        )
        assertNull(noDropReport.loyaltyStats?.loyaltyPercent)
        assertEquals("Без единого дропа", noDropReport.loyaltyStats?.loyaltyTitle)
    }

    @Test
    fun wrappedUsesShikimoriDurationStudiosOriginsFranchiseAndHandlesMissingDuration() {
        val titles = mapOf(
            1L to ListedTitle(
                entry = ListEntry(1, "Re:Zero. Перерыв с нуля 4", watched = 19, total = 19, score = null, status = ListStatus.Completed, endedAt = "2026-11-01 20:00:00"),
                series = Series(1, myAnimeListId = 60001L, titles = Titles(ru = "Re:Zero. Перерыв с нуля 4"), numberOfEpisodes = 19, year = 2026, season = "Осень 2026", type = "special"),
            ),
            2L to ListedTitle(
                entry = ListEntry(2, "Re:Zero. Жизнь с нуля 3", watched = 16, total = 16, score = null, status = ListStatus.Completed, endedAt = "2026-10-01 20:00:00"),
                series = Series(2, myAnimeListId = 54857L, titles = Titles(ru = "Re:Zero 3"), numberOfEpisodes = 16, year = 2024, season = "Осень 2024", type = "tv"),
            ),
            3L to ListedTitle(
                entry = ListEntry(3, "Цикады: Спецвыпуски", watched = 6, total = 24, score = null, status = ListStatus.Completed, endedAt = "2026-09-01 20:00:00"),
                series = Series(3, myAnimeListId = 3652L, titles = Titles(ru = "Цикады: Спецвыпуски"), numberOfEpisodes = 24, year = 2007, type = "special"),
            ),
            4L to ListedTitle(
                entry = ListEntry(4, "Короткий сериал", watched = 10, total = 10, score = null, status = ListStatus.Completed, endedAt = "2026-08-01 20:00:00"),
                series = Series(4, myAnimeListId = 90001L, titles = Titles(ru = "Короткий сериал"), numberOfEpisodes = 10, year = 2025, type = "tv"),
            ),
        )

        val meta = mapOf(
            60001L to WrappedTitleMeta(malId = 60001L, durationMin = 2, studios = listOf("Studio Puyukai"), origin = "original", franchise = "re_zero"),
            54857L to WrappedTitleMeta(malId = 54857L, durationMin = 25, studios = listOf("WHITE FOX"), origin = "light_novel", franchise = "re_zero"),
            // Unset duration on Shikimori (null) falls back cleanly to minutesPerEpisode("special") = 24 without crashing
            3652L to WrappedTitleMeta(malId = 3652L, durationMin = null, studios = listOf("Studio DEEN"), origin = "visual_novel", franchise = "higurashi"),
            90001L to WrappedTitleMeta(malId = 90001L, durationMin = 24, studios = listOf("Studio DEEN"), origin = "light_novel", franchise = "other_show"),
        )

        val report = computeWrappedReport(
            profileName = "ExactMinutesUser",
            avatarUrl = null,
            lists = ListsState(loaded = true, titles = titles),
            history = emptyList(),
            favouriteStudios = emptyList(),
            picks = emptyMap(),
            preferredKind = "SubRu",
            metaByMalId = meta,
        )

        // 19*2 + 16*25 + 6*24(fallback) + 10*24 = 38 + 400 + 144 + 240 = 822 min
        assertEquals(822, report.estimatedMinutes)
        assertEquals(3, report.exactDurationCount)
        assertEquals("по\u00A0длительности серий", report.watchSubtitle)

        // Watch-time quiz winner is Re:Zero 3 (400 min), NOT Re:Zero Break Time 4 (38 min)!
        assertEquals(2L, report.quiz?.winnerId)

        // Studios, origin breakdown & franchise stats
        assertEquals("Studio DEEN", report.topAnimationStudio?.name)
        assertEquals(2, report.topAnimationStudio?.titlesCount)
        assertEquals("Ранобэ", report.topOrigins.first().label)
        assertEquals("Re:Zero 3", report.topFranchise?.name)
        assertEquals(2, report.topFranchise?.partsCount)
        assertEquals(19 + 16, report.topFranchise?.episodesCount)
    }

    @Test
    fun v181YearTransitionCatalogMetaPrioritizationAndEmptyWrappedWork() {
        // 1. wrappedTargetYear & homeNewReleasesYear across Dec 2026 -> Q1/Q2 2027
        assertEquals(2026, wrappedTargetYear(LocalDate.of(2026, 12, 13)))
        assertEquals(2026, wrappedTargetYear(LocalDate.of(2027, 1, 1)))
        assertEquals(2026, wrappedTargetYear(LocalDate.of(2027, 1, 15)))

        assertEquals(2026, homeNewReleasesYear(LocalDate.of(2026, 12, 31)))
        assertEquals(2026, homeNewReleasesYear(LocalDate.of(2027, 1, 1)))
        assertEquals(2026, homeNewReleasesYear(LocalDate.of(2027, 3, 31)))
        assertEquals(2027, homeNewReleasesYear(LocalDate.of(2027, 4, 1)))

        // 2. Catalog season options include upcoming "Зима 2027" in Dec 2026
        val decSeasons = catalogSeasonOptions(LocalDate.of(2026, 12, 13))
        assertEquals(null, decSeasons[0].first)
        assertEquals("Зима 2027", decSeasons[1].first)
        assertEquals("Осень 2026", decSeasons[2].first)

        // 3. WrappedMetaLoader candidate prioritization: 2026 12-ep title beats old 500-ep backlog when capped
        val oldBacklog = ListedTitle(
            entry = ListEntry(1, "Старый длинный", watched = 500, total = 500, score = null, status = ListStatus.Completed, endedAt = "2022-05-01"),
            series = Series(1, myAnimeListId = 1001L, titles = Titles(ru = "Старый длинный"), numberOfEpisodes = 500),
        )
        val fresh2026 = ListedTitle(
            entry = ListEntry(2, "Свежий 2026", watched = 12, total = 12, score = null, status = ListStatus.Completed, endedAt = "2026-11-15"),
            series = Series(2, myAnimeListId = 2002L, titles = Titles(ru = "Свежий 2026"), numberOfEpisodes = 12),
        )
        val picked = selectWrappedMetaCandidates(
            titles = listOf(oldBacklog, fresh2026),
            cached = emptyMap(),
            now = 1_000_000_000L,
            targetYear = 2026,
            maxCount = 1,
        )
        assertEquals(listOf(2002L), picked)

        // Missing-metadata cache entry expires after 24h while valid payload stays cached for 30 days
        val baseNow = 100_000_000_000L
        val twoDaysLater = baseNow + 2L * 86_400_000L
        val cache = mapOf(
            1001L to WrappedTitleMeta(malId = 1001L, durationMin = 24, cachedAt = baseNow),
            2002L to WrappedTitleMeta(malId = 2002L, durationMin = null, studios = emptyList(), origin = null, franchise = null, cachedAt = baseNow),
        )
        val expiredOnly = selectWrappedMetaCandidates(
            titles = listOf(oldBacklog, fresh2026),
            cached = cache,
            now = twoDaysLater,
            targetYear = 2026,
            maxCount = 10,
        )
        assertEquals(listOf(2002L), expiredOnly)

        // 4. Planned-only profile (0 watched) must produce hasActivity = false and empty podium/quiz
        val plannedOnly = mapOf(
            10L to titled(10, "План 1", watched = 0, score = null, status = ListStatus.Planned, updatedAt = "2026-12-01"),
            11L to titled(11, "План 2", watched = 0, score = null, status = ListStatus.Planned, updatedAt = "2026-12-02"),
        )
        val emptyReport = computeWrappedReport(
            profileName = "Planner",
            avatarUrl = null,
            lists = ListsState(loaded = true, titles = plannedOnly),
            history = emptyList(),
            favouriteStudios = emptyList(),
            picks = emptyMap(),
            preferredKind = "VoiceRu",
        )
        assertFalse(emptyReport.hasActivity)
        assertTrue(emptyReport.topTitles.isEmpty())
        assertNull(emptyReport.quiz)

        // 5. AllTime scope avoids "года" wording in podium & studio captions
        val oldHits = mapOf(
            1L to titled(1, "Шедевр", 24, 10, ListStatus.Completed, endedAt = "2023-05-01", rewatches = 1),
            2L to titled(2, "Ещё хит", 12, 9, ListStatus.Completed, endedAt = "2024-06-01"),
        )
        val allTime = computeWrappedReport(
            profileName = "AllTimer",
            avatarUrl = null,
            lists = ListsState(loaded = true, titles = oldHits),
            history = emptyList(),
            favouriteStudios = listOf("VoiceRu|anilibria" to "AniLibria"),
            picks = mapOf("1" to "VoiceRu|anilibria", "2" to "VoiceRu|anilibria"),
            preferredKind = "VoiceRu",
            targetYear = 2026,
            scopeChoice = WrappedScopeChoice.AllTime,
        )
        assertEquals(WrappedScope.AllTime, allTime.scope)
        assertFalse(allTime.topTitles.first().topOneCaption.contains("года"))
        assertFalse(allTime.studioCaption.contains("года"))

        // 6. Winter carousel filters out top hero ongoing items too (first 7 ongoing items)
        val winterList = listOf(1L, 8L, 99L).map { Series(it, titles = Titles(ru = "Тайтл $it")) }
        val ongoingFull = (1L..10L).map { Series(it, titles = Titles(ru = "Онгоинг $it")) } // 1 in hero (1..7), 8 in ongoing row
        val winterFiltered = filterWinterSeasonRow(winterList, ongoingFull)
        assertEquals(listOf(99L), winterFiltered.map { it.id })
    }
}
