package app.neifur.seasonal

import app.neifur.AnimeStub
import app.neifur.data.WatchEntry
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.a365.ListsState
import app.neifur.data.a365.TranslationKind
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class WrappedScope { Year2026, AllTime }

enum class WrappedScopeChoice { Auto, Year2026, AllTime }

enum class WrappedStudioKind { Voice, Subtitles, Raw }

data class WrappedTitle(
    val id: Long,
    val title: String,
    val posterUrl: String?,
    val watched: Int,
    val score: Int?,
    val rewatches: Int,
    val malScore: Double?,
    val year: Int = 0,
    val season: String? = null,
    val type: String? = null,
    val topOneCaption: String = "",
    val minutesTotal: Int = 0,
) {
    fun toStub() = AnimeStub(
        id = id.toString(),
        title = title,
        poster = posterUrl,
        kind = type,
        year = year.takeIf { it > 0 },
        score = malScore,
    )
}

data class WrappedQuiz(
    val question: String,
    val subtitle: String,
    val options: List<WrappedTitle>,
    val winnerId: Long,
    val revealCaption: String,
)

data class WrappedGenre(
    val name: String,
    val count: Int,
    val share: Float,
)

data class WrappedArchetype(
    val title: String,
    val tagline: String,
    val badge: String = "ТВОЙ ПРОФИЛЬ",
)

data class WrappedTimeOfDay(
    val title: String,
    val subtitle: String,
)

data class WrappedDayOfWeek(
    val dayLabel: String,
    val caption: String,
)

data class WrappedFormatBreakdown(
    val tvCount: Int,
    val movieCount: Int,
    val otherCount: Int,
)

data class WrappedOpinion(
    val title: String,
    val posterUrl: String?,
    val userScore: Int,
    val worldScore: Double,
    val delta: Double,
    val caption: String,
)

data class WrappedWorldComparison(
    val avgDelta: Double,
    val verdictTitle: String,
    val verdictSubtitle: String,
    val tensCount: Int,
    val tensCaption: String,
    val hiddenGem: WrappedOpinion?,
    val unpopularDrop: WrappedOpinion?,
)

data class WrappedCommentQuote(
    val title: String,
    val score: Int?,
    val text: String,
    val totalComments: Int,
)

data class WrappedSeasonPeak(
    val seasonKey: String,
    val label: String,
    val count: Int,
    val avgScore: Double?,
    val caption: String,
)

data class WrappedEraStats(
    val meanYear: Int,
    val minYear: Int,
    val maxYear: Int,
    val oldestTitle: String?,
    val newestTitle: String?,
    val fresh2026Count: Int,
    val fresh2026Percent: Int,
    val eraTitle: String,
    val eraCaption: String,
    val bestSeason2026: WrappedSeasonPeak?,
)

data class WrappedPaceItem(
    val title: String,
    val posterUrl: String?,
    val watched: Int,
    val days: Int,
    val caption: String,
    val badge: String = "ЗАКРЫТЫЙ ДОЛГОСТРОЙ",
    val seriesId: Long? = null,
)

data class WrappedPaceStats(
    val fastestBinge: WrappedPaceItem?,
    val longestJourney: WrappedPaceItem?,
    val bingeDaysBySeriesId: Map<Long, Int> = emptyMap(),
)

data class WrappedLoyaltyStats(
    val loyaltyPercent: Int?,
    val loyaltyTitle: String,
    val loyaltyCaption: String,
    val plannedCount: Int,
    val plannedHours: Int,
    val plannedCaption: String,
    val plannedCandidates: List<WrappedTitle>,
)

data class WrappedAnimationStudio(
    val name: String,
    val titlesCount: Int,
    val hours: Int,
    val meanScore: Double?,
    val topTitle: String?,
    val caption: String,
)

data class WrappedOriginStat(
    val label: String,
    val count: Int,
    val share: Float,
)

data class WrappedFranchiseStat(
    val name: String,
    val partsCount: Int,
    val episodesCount: Int,
    val hours: Int,
    val caption: String,
)

data class WrappedReport(
    val profileName: String,
    val avatarUrl: String?,
    val scope: WrappedScope,
    val canToggleScope: Boolean,
    val targetYear: Int,
    val titlesCount: Int,
    val completedCount: Int,
    val carriedOverCount: Int,
    val episodesCount: Int,
    val estimatedMinutes: Int,
    val exactDurationCount: Int = 0,
    val watchSubtitle: String? = null,
    val rewatchesCount: Int,
    val meanScore: Double?,
    val ratedCount: Int,
    val topTitles: List<WrappedTitle>,
    val topTitlesByScore: Boolean = true,
    val quiz: WrappedQuiz? = null,
    val marathonTitle: WrappedTitle?,
    val formatBreakdown: WrappedFormatBreakdown,
    val scaleHeadline: String,
    val scaleComparison: String,
    val bestDayRecord: String? = null,
    val topGenres: List<WrappedGenre>,
    val genreInsight: String,
    val genreContrast: String? = null,
    val topGenrePair: String? = null,
    val topOrigins: List<WrappedOriginStat> = emptyList(),
    val originInsight: String? = null,
    val topFranchise: WrappedFranchiseStat? = null,
    val topAnimationStudio: WrappedAnimationStudio? = null,
    val favoriteStudio: String?,
    val favoriteStudioKind: WrappedStudioKind = WrappedStudioKind.Voice,
    val favoriteStudioHeader: String = "Любимая студия озвучки",
    val rhythmOverline: String = "ОЗВУЧКА И РИТМ",
    val preferredFormatLabel: String,
    val studioCaption: String,
    val peakTimeOfDay: WrappedTimeOfDay?,
    val peakDayOfWeek: WrappedDayOfWeek?,
    val monthlyCounts: List<Int>,
    val monthlyCaption: String,
    val worldComparison: WrappedWorldComparison?,
    val favoriteComment: WrappedCommentQuote? = null,
    val eraStats: WrappedEraStats?,
    val paceStats: WrappedPaceStats?,
    val loyaltyStats: WrappedLoyaltyStats?,
    val ongoingCarryOverCount: Int = 0,
    val archetype: WrappedArchetype,
    val hasActivity: Boolean = true,
    val isDemo: Boolean = false,
) {
    val quizOptions: List<WrappedTitle>
        get() = quiz?.options.orEmpty()

    val hasMonthlyChart: Boolean
        get() = scope == WrappedScope.Year2026 && monthlyCounts.count { it > 0 } >= 2
}

private val YEAR_MONTH_REGEX = Regex("""^\s*(\d{4})-(\d{2})""")
private val A365_SPACE_DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
private val A365_SERVER_ZONE = ZoneId.of("Europe/Moscow")

private data class ParsedDateTime(val zdt: ZonedDateTime, val hasExplicitTime: Boolean)

/** Parses `yyyy-MM` prefix from ISO or space-separated timestamps. */
internal fun parseYearMonth(iso: String?): Pair<Int, Int>? {
    if (iso.isNullOrBlank()) return null
    val match = YEAR_MONTH_REGEX.find(iso) ?: return null
    val year = match.groupValues[1].toIntOrNull() ?: return null
    val month = match.groupValues[2].toIntOrNull() ?: return null
    if (month !in 1..12) return null
    return year to month
}

internal fun isListedInTargetYear(item: ListedTitle, targetYear: Int): Boolean {
    val e = item.entry
    val activeEntry = e.watched > 0 || e.status == ListStatus.Completed || e.status == ListStatus.Watching
    if (!activeEntry) return false
    val endedYm = parseYearMonth(e.endedAt)
    val startedYm = parseYearMonth(e.startedAt)
    val updatedYm = parseYearMonth(e.updatedAt)
    return if (e.status == ListStatus.Completed && endedYm != null) {
        // Do not pull old completed anime into targetYear just because updatedAt changed on rating edit.
        endedYm.first == targetYear || startedYm?.first == targetYear
    } else {
        listOfNotNull(endedYm, startedYm, updatedYm).any { it.first == targetYear }
    }
}

private fun parseDateTimeMeta(iso: String?, zoneId: ZoneId = ZoneId.systemDefault()): ParsedDateTime? {
    val raw = iso?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    runCatching {
        val odt = OffsetDateTime.parse(raw)
        val hasTime = odt.toLocalTime() != LocalTime.MIDNIGHT
        return ParsedDateTime(odt.atZoneSameInstant(zoneId), hasTime)
    }
    runCatching {
        val zdt = ZonedDateTime.parse(raw)
        val hasTime = zdt.toLocalTime() != LocalTime.MIDNIGHT
        return ParsedDateTime(zdt.withZoneSameInstant(zoneId), hasTime)
    }
    runCatching {
        val ldt = LocalDateTime.parse(raw)
        val hasTime = ldt.toLocalTime() != LocalTime.MIDNIGHT
        return ParsedDateTime(ldt.atZone(A365_SERVER_ZONE).withZoneSameInstant(zoneId), hasTime)
    }
    runCatching {
        val ldt = LocalDateTime.parse(raw, A365_SPACE_DT)
        val hasTime = ldt.toLocalTime() != LocalTime.MIDNIGHT
        return ParsedDateTime(ldt.atZone(A365_SERVER_ZONE).withZoneSameInstant(zoneId), hasTime)
    }
    runCatching {
        val ld = LocalDate.parse(raw.take(10))
        return ParsedDateTime(ld.atTime(18, 0).atZone(A365_SERVER_ZONE).withZoneSameInstant(zoneId), hasExplicitTime = false)
    }
    return null
}

internal fun parseDateTime(iso: String?, zoneId: ZoneId = ZoneId.systemDefault()): ZonedDateTime? =
    parseDateTimeMeta(iso, zoneId)?.zdt

internal fun minutesPerEpisode(type: String?): Int = when (type?.lowercase()) {
    "movie" -> 95
    "music" -> 4
    "short" -> 5
    "pv", "cm" -> 3
    "ova", "special", "tv_special" -> 24
    "ona" -> 14
    else -> 24
}

private fun formatKindLabel(preferredKind: String): String =
    TranslationKind.entries.firstOrNull { it.name.equals(preferredKind, ignoreCase = true) }?.title
        ?: "Русская озвучка"

private fun studioNameFromPick(pickKey: String): String? {
    val raw = pickKey.substringAfter('|', "").trim()
    return raw.takeIf { it.isNotEmpty() }?.replaceFirstChar { it.uppercase() }
}

internal fun pluralRu(n: Int, one: String, few: String, many: String): String {
    val m10 = abs(n) % 10
    val m100 = abs(n) % 100
    return when {
        m10 == 1 && m100 != 11 -> one
        m10 in 2..4 && m100 !in 12..14 -> few
        else -> many
    }
}

private fun formatNumRu(v: Double): String =
    String.format(Locale.forLanguageTag("ru"), "%.1f", v).replace('.', ',')

private fun monthGenitiveRu(month: Int): String = when (month) {
    1 -> "января"
    2 -> "февраля"
    3 -> "марта"
    4 -> "апреля"
    5 -> "мая"
    6 -> "июня"
    7 -> "июля"
    8 -> "августа"
    9 -> "сентября"
    10 -> "октября"
    11 -> "ноября"
    else -> "декабря"
}

private fun effectiveWatchedFor(t: ListedTitle): Int {
    val w = t.entry.watched.coerceAtLeast(0)
    return if (w == 0 && t.status == ListStatus.Completed) {
        (t.total ?: 1).coerceAtLeast(1)
    } else {
        w
    }
}

/**
 * Prevents multi-year long-runners (e.g. 500 eps started in 2022 and updated in 2026) from inflating 2026 totals.
 */
private fun isCarriedOverLongRunner(t: ListedTitle, scope: WrappedScope, targetYear: Int): Boolean {
    if (scope != WrappedScope.Year2026) return false
    val startYear = parseYearMonth(t.entry.startedAt)?.first ?: return false
    return startYear < targetYear && effectiveWatchedFor(t) > 36
}

private fun filterHistoryForScope(
    history: List<WatchEntry>,
    scope: WrappedScope,
    targetYear: Int,
    zoneId: ZoneId,
): List<Pair<WatchEntry, ZonedDateTime>> = history.mapNotNull { entry ->
    if (entry.updatedAt <= 0L) return@mapNotNull null
    val zdt = Instant.ofEpochMilli(entry.updatedAt).atZone(zoneId)
    if (scope == WrappedScope.Year2026 && zdt.year != targetYear) return@mapNotNull null
    entry to zdt
}

private fun collectActivityTimestamps(
    titles: List<ListedTitle>,
    historyEntries: List<Pair<WatchEntry, ZonedDateTime>>,
    zoneId: ZoneId,
    requireExplicitTime: Boolean,
): List<ZonedDateTime> {
    val out = ArrayList<ZonedDateTime>()
    historyEntries.forEach { (_, zdt) -> out += zdt }
    titles.forEach { item ->
        val parsed = parseDateTimeMeta(item.entry.endedAt, zoneId)
            ?: parseDateTimeMeta(item.entry.updatedAt, zoneId)
            ?: parseDateTimeMeta(item.entry.startedAt, zoneId)
        if (parsed != null && (!requireExplicitTime || parsed.hasExplicitTime)) {
            out += parsed.zdt
        }
    }
    return out
}

private fun detectTimeOfDay(
    titles: List<ListedTitle>,
    historyEntries: List<Pair<WatchEntry, ZonedDateTime>>,
    zoneId: ZoneId,
): WrappedTimeOfDay? {
    val historyTimes = historyEntries.map { it.second }
    val allTimes = if (historyTimes.size >= 3) {
        historyTimes
    } else {
        collectActivityTimestamps(titles, historyEntries, zoneId, requireExplicitTime = true)
    }
    if (allTimes.size < 3) return null

    val buckets = IntArray(4) // 0=night(22..4), 1=evening(17..21), 2=day(11..16), 3=morning(5..10)
    allTimes.forEach { dt ->
        when (dt.hour) {
            in 22..23, in 0..4 -> buckets[0]++
            in 17..21 -> buckets[1]++
            in 11..16 -> buckets[2]++
            else -> buckets[3]++
        }
    }
    val best = buckets.indices.maxByOrNull { buckets[it] } ?: return null
    val total = buckets.sum().coerceAtLeast(1)
    val share = (buckets[best] * 100 / total)
    return when (best) {
        0 -> WrappedTimeOfDay("Ночной зритель", "С\u00A022:00 до\u00A004:00 — $share% всех отметок и\u00A0серий")
        1 -> WrappedTimeOfDay("Вечерний уют", "Главное время с\u00A017:00 до\u00A022:00 ($share% активности)")
        2 -> WrappedTimeOfDay("Дневной ритм", "Основной просмотр днём с\u00A011:00 до\u00A017:00 ($share%)")
        else -> WrappedTimeOfDay("Утренний старт", "Запускаешь серии с\u00A005:00 до\u00A011:00 ($share%)")
    }
}

private fun detectDayOfWeek(
    titles: List<ListedTitle>,
    historyEntries: List<Pair<WatchEntry, ZonedDateTime>>,
    zoneId: ZoneId,
): WrappedDayOfWeek? {
    val allTimes = collectActivityTimestamps(titles, historyEntries, zoneId, requireExplicitTime = false)
    if (allTimes.size < 4) return null
    val counts = IntArray(7)
    allTimes.forEach { dt -> counts[dt.dayOfWeek.value - 1]++ }
    val peakIdx = counts.indices.maxByOrNull { counts[it] } ?: return null
    if (counts[peakIdx] == 0) return null
    val day = DayOfWeek.of(peakIdx + 1)
    val label = when (day) {
        DayOfWeek.MONDAY -> "Понедельник"
        DayOfWeek.TUESDAY -> "Вторник"
        DayOfWeek.WEDNESDAY -> "Среда"
        DayOfWeek.THURSDAY -> "Четверг"
        DayOfWeek.FRIDAY -> "Пятница"
        DayOfWeek.SATURDAY -> "Суббота"
        DayOfWeek.SUNDAY -> "Воскресенье"
    }
    val accusative = when (day) {
        DayOfWeek.MONDAY -> "понедельник"
        DayOfWeek.TUESDAY -> "вторник"
        DayOfWeek.WEDNESDAY -> "среду"
        DayOfWeek.THURSDAY -> "четверг"
        DayOfWeek.FRIDAY -> "пятницу"
        DayOfWeek.SATURDAY -> "субботу"
        DayOfWeek.SUNDAY -> "воскресенье"
    }
    val weekendHits = counts[4] + counts[5] + counts[6]
    val caption = when {
        day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY ->
            "Выходные созданы для аниме-марафонов без будильника"
        day == DayOfWeek.FRIDAY ->
            "Идеальное завершение рабочей недели за любимым аниме"
        weekendHits * 2 >= counts.sum() ->
            "Пик пришёлся на $accusative, но к выходным ты стабильно набираешь обороты"
        else ->
            "Самый активный аниме-день в твоём календаре"
    }
    return WrappedDayOfWeek(label, caption)
}

private fun detectBestDayRecord(historyEntries: List<Pair<WatchEntry, ZonedDateTime>>): String? {
    val genuine = historyEntries.filter { (e, _) -> e.finished || e.positionSec >= 180L }
    if (genuine.size < 3) return null
    val byDay = genuine
        .groupBy { (_, zdt) -> zdt.toLocalDate() }
        .maxByOrNull { (_, list) -> list.distinctBy { it.first.animeId to it.first.episode }.size }
        ?: return null
    val count = byDay.value.distinctBy { it.first.animeId to it.first.episode }.size
    if (count < 3) return null
    val d = byDay.key
    return "Рекорд дня: ${d.dayOfMonth}\u00A0${monthGenitiveRu(d.monthValue)} — $count\u00A0${pluralRu(count, "серия", "серии", "серий")}"
}

private fun buildScaleCopy(
    episodesCount: Int,
    estimatedMinutes: Int,
    completedCount: Int,
    carriedOverCount: Int,
    targetYear: Int,
    scope: WrappedScope,
): Pair<String, String> {
    val hours = estimatedMinutes / 60
    val isYear = scope == WrappedScope.Year2026
    val period = if (isYear) "за\u00A0$targetYear\u00A0год" else "в\u00A0коллекции"
    val headline = when {
        hours >= 300 -> "Кинематографический размах $period"
        hours >= 140 -> if (isYear) "Полный год больших историй и\u00A0финалов" else "Большая коллекция историй и\u00A0финалов"
        hours >= 60 -> "Уверенный ритм без\u00A0лишней спешки"
        hours >= 18 -> "Уютные вечера, сложившиеся в\u00A0сезоны"
        else -> "Тёплое начало большой аниме-истории"
    }
    val moviesEquiv = (estimatedMinutes / 120).coerceAtLeast(1)
    val lotrCount = (hours / 11).coerceAtLeast(1)
    val baseComp = when {
        hours >= 200 -> "Это как пересмотреть «Властелина колец» больше $lotrCount\u00A0${pluralRu(lotrCount, "раза", "раз", "раз")} подряд"
        hours >= 80 -> "Столько же длится около $moviesEquiv\u00A0полнометражных фильмов в\u00A0кинотеатре"
        hours >= 20 -> "Около $hours\u00A0${pluralRu(hours, "часа", "часов", "часов")} в\u00A0историях, к\u00A0которым хочется возвращаться"
        else -> "$episodesCount\u00A0${pluralRu(episodesCount, "серия", "серии", "серий")} и\u00A0$completedCount\u00A0${pluralRu(completedCount, "завершённый финал", "завершённых финала", "завершённых финалов")}"
    }
    val suffix = if (carriedOverCount > 0) {
        " · ещё $carriedOverCount\u00A0${pluralRu(carriedOverCount, "долгострой", "долгостроя", "долгостроев")} тянутся с\u00A0прошлых лет"
    } else ""
    return headline to (baseComp + suffix)
}

private fun buildWorldComparison(source: List<ListedTitle>): WrappedWorldComparison? {
    val userRated = source.mapNotNull { t -> t.entry.score?.takeIf { it in 1..10 } }
    if (userRated.size < 2) return null

    val tensCount = userRated.count { it == 10 }
    val tensCaption = when {
        tensCount == 0 -> "Десятку в этом периоде не получил никто — держишь планку высоко"
        tensCount == 1 -> "Всего одна идеальная «десятка» — тем ценнее награда"
        tensCount in 2..4 -> "$tensCount ${pluralRu(tensCount, "безупречный шедевр", "безупречных шедевра", "безупречных шедевров")} на 10/10"
        else -> "$tensCount ${pluralRu(tensCount, "десятка", "десятки", "десяток")} — когда история попадает в сердце, оценок не жалеешь"
    }

    val pairs = source.mapNotNull { t ->
        val us = t.entry.score?.takeIf { it in 1..10 } ?: return@mapNotNull null
        val ws = t.series?.score?.takeIf { it > 0.0 } ?: return@mapNotNull null
        Triple(t, us, ws)
    }
    if (pairs.size < 3) {
        val avg = userRated.average()
        return WrappedWorldComparison(
            avgDelta = 0.0,
            verdictTitle = "Личная шкала",
            verdictSubtitle = "Средняя оценка ${formatNumRu(avg)} по ${userRated.size} ${pluralRu(userRated.size, "тайтлу", "тайтлам", "тайтлам")}",
            tensCount = tensCount,
            tensCaption = tensCaption,
            hiddenGem = null,
            unpopularDrop = null,
        )
    }

    val avgDelta = pairs.map { (_, us, ws) -> us - ws }.average()
    val (verdictTitle, verdictSubtitle) = when {
        avgDelta >= 0.7 -> "Щедрая душа" to "Твои оценки в среднем на +${formatNumRu(avgDelta)} выше мирового рейтинга"
        avgDelta <= -0.7 -> "Строгий критик" to "Ты оцениваешь на −${formatNumRu(abs(avgDelta))} строже среднего зрителя"
        avgDelta >= 0.2 -> "На тёплой волне" to "Чуть добрее мирового рейтинга (+${formatNumRu(avgDelta)})"
        avgDelta <= -0.2 -> "Придирчивый взгляд" to "Требовательнее большинства на −${formatNumRu(abs(avgDelta))}"
        else -> "Точный барометр" to "Твой вкус почти один в один совпадает с мировым рейтингом"
    }

    val hiddenGem = pairs
        .filter { (_, us, ws) -> us >= 8 && (us - ws) >= 0.9 }
        .maxByOrNull { (_, us, ws) -> us - ws }
        ?.let { (t, us, ws) ->
            WrappedOpinion(
                title = t.series?.title ?: t.entry.title,
                posterUrl = t.series?.posterUrl ?: t.series?.posterUrlSmall ?: t.entry.posterUrl,
                userScore = us,
                worldScore = ws,
                delta = us - ws,
                caption = "Твоя оценка $us против мировых ${formatNumRu(ws)} — разглядел алмаз там, где другие прошли мимо",
            )
        }

    val unpopularDrop = pairs
        .filter { (_, us, ws) -> ws >= 7.6 && (ws - us) >= 1.2 }
        .maxByOrNull { (_, us, ws) -> ws - us }
        ?.let { (t, us, ws) ->
            WrappedOpinion(
                title = t.series?.title ?: t.entry.title,
                posterUrl = t.series?.posterUrl ?: t.series?.posterUrlSmall ?: t.entry.posterUrl,
                userScore = us,
                worldScore = ws,
                delta = us - ws,
                caption = "Мир поставил ${formatNumRu(ws)}, но у тебя всего $us — громкий хит тебя не зацепил",
            )
        }

    return WrappedWorldComparison(
        avgDelta = avgDelta,
        verdictTitle = verdictTitle,
        verdictSubtitle = verdictSubtitle,
        tensCount = tensCount,
        tensCaption = tensCaption,
        hiddenGem = hiddenGem,
        unpopularDrop = unpopularDrop,
    )
}

/**
 * Normalizes both Russian ("Осень 2026", "Лето") and English ("fall", "winter") season strings from Anime 365.
 */
internal fun normalizeSeasonKey(season: String?): String? {
    val raw = season?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    return when {
        raw.contains("зима") || raw.contains("winter") -> "winter"
        raw.contains("весна") || raw.contains("spring") -> "spring"
        raw.contains("лето") || raw.contains("summer") -> "summer"
        raw.contains("осень") || raw.contains("fall") || raw.contains("autumn") -> "fall"
        else -> null
    }
}

private fun seasonTitleRu(canonicalKey: String?): String? = when (canonicalKey) {
    "winter" -> "Зима"
    "spring" -> "Весна"
    "summer" -> "Лето"
    "fall" -> "Осень"
    else -> null
}

private fun buildEraStats(
    source: List<ListedTitle>,
    scope: WrappedScope,
    targetYear: Int,
): WrappedEraStats? {
    val withYear = source.filter { (it.series?.year ?: 0) > 1960 }
    if (withYear.isEmpty()) return null

    val tieBreaker = compareByDescending<ListedTitle> { it.entry.score ?: 0 }
        .thenByDescending { effectiveWatchedFor(it) }
        .thenByDescending { it.series?.score ?: 0.0 }
        .thenBy { (it.series?.title ?: it.entry.title).lowercase() }

    val meanYear = withYear.map { it.series!!.year }.average().roundToInt()
    val oldest = withYear.minWithOrNull(compareBy<ListedTitle> { it.series!!.year }.then(tieBreaker))
    val newest = withYear.maxWithOrNull(compareBy<ListedTitle> { it.series!!.year }.thenDescending(tieBreaker))
    val minYear = oldest?.series?.year ?: meanYear
    val maxYear = newest?.series?.year ?: meanYear

    val freshCount = withYear.count { it.series!!.year == targetYear }
    val freshPct = (freshCount * 100 / withYear.size)

    val (eraTitle, eraCaption) = when {
        freshPct >= 65 -> "В ногу с сезоном" to "$freshPct% твоих тайтлов вышли прямо в $targetYear году"
        meanYear <= 2012 -> "Ценитель классики" to "Средний год релизов — $meanYear: время проверенных временем легенд"
        meanYear <= 2019 -> "Золотое десятилетие" to "Опираешься на хиты 2010-х и точечно добавляешь свежее ($meanYear ср.)"
        else -> "Свежая волна" to "Средний год твоих историй — $meanYear, от релизов $minYear до $maxYear"
    }

    val seasonBest = if (scope == WrappedScope.Year2026) {
        withYear
            .mapNotNull { item ->
                if (item.series?.year != targetYear) return@mapNotNull null
                val key = normalizeSeasonKey(item.series.season) ?: return@mapNotNull null
                key to item
            }
            .groupBy({ it.first }, { it.second })
            .entries
            .maxWithOrNull(
                compareBy<Map.Entry<String, List<ListedTitle>>> { it.value.size }
                    .thenBy { it.value.mapNotNull { t -> t.entry.score?.takeIf { s -> s in 1..10 } }.averageOrZero() }
            )
            ?.let { (key, group) ->
                val lbl = "${seasonTitleRu(key)} $targetYear"
                val avg = group.mapNotNull { it.entry.score?.takeIf { s -> s in 1..10 } }.takeIf { it.isNotEmpty() }?.average()
                val verbGave = if (key == "summer") "подарило" else "подарила"
                val verbBecame = if (key == "summer") "стало" else "стала"
                val cap = if (avg != null) {
                    "$lbl $verbGave ${group.size} ${pluralRu(group.size, "тайтл", "тайтла", "тайтлов")} со средней ${formatNumRu(avg)}"
                } else {
                    "$lbl $verbBecame самым плотным сезоном новинок ($targetYear)"
                }
                WrappedSeasonPeak(key, lbl, group.size, avg, cap)
            }
    } else null

    return WrappedEraStats(
        meanYear = meanYear,
        minYear = minYear,
        maxYear = maxYear,
        oldestTitle = oldest?.series?.title ?: oldest?.entry?.title,
        newestTitle = newest?.series?.title ?: newest?.entry?.title,
        fresh2026Count = freshCount,
        fresh2026Percent = freshPct,
        eraTitle = eraTitle,
        eraCaption = eraCaption,
        bestSeason2026 = seasonBest,
    )
}

private fun List<Int>.averageOrZero(): Double = if (isEmpty()) 0.0 else average()

private data class PaceEntry(
    val title: ListedTitle,
    val watched: Int,
    val days: Int,
    val estimatedMinutes: Int,
    val startYear: Int,
    val exactMinutesBetween: Long?,
)

private fun buildPaceStats(
    source: List<ListedTitle>,
    zoneId: ZoneId,
    metaByMalId: Map<Long, WrappedTitleMeta> = emptyMap(),
): WrappedPaceStats? {
    val ignoredTypes = setOf("music", "short", "pv", "cm")
    val intervals = source.mapNotNull { item ->
        if (item.status != ListStatus.Completed || item.airing) return@mapNotNull null
        val type = item.series?.type?.lowercase()
        if (type in ignoredTypes) return@mapNotNull null
        val startMeta = parseDateTimeMeta(item.entry.startedAt, zoneId) ?: return@mapNotNull null
        val endMeta = parseDateTimeMeta(item.entry.endedAt, zoneId) ?: return@mapNotNull null
        val startDate = startMeta.zdt.toLocalDate()
        val endDate = endMeta.zdt.toLocalDate()
        if (endDate.isBefore(startDate)) return@mapNotNull null
        val days = (ChronoUnit.DAYS.between(startDate, endDate).toInt() + 1).coerceAtLeast(1)
        val watched = effectiveWatchedFor(item)
        if (watched <= 0) return@mapNotNull null
        val meta = item.series?.myAnimeListId?.let(metaByMalId::get)
        val epMin = episodeMinutesFor(item, meta)
        val exactMins = if (startMeta.hasExplicitTime && endMeta.hasExplicitTime) {
            Duration.between(startMeta.zdt, endMeta.zdt).toMinutes()
        } else null
        PaceEntry(
            title = item,
            watched = watched,
            days = days,
            estimatedMinutes = watched * epMin,
            startYear = startDate.year,
            exactMinutesBetween = exactMins,
        )
    }
    if (intervals.isEmpty()) return null

    val fastest = intervals
        .filter { entry ->
            val bulkClick = entry.exactMinutesBetween != null && entry.exactMinutesBetween < 10L && entry.watched >= 6
            val unrealisticDay = entry.days == 1 && entry.watched > 36
            entry.watched >= 6 && entry.days <= 14 && !bulkClick && !unrealisticDay
        }
        .maxWithOrNull(
            compareBy<PaceEntry> { it.estimatedMinutes.toFloat() / it.days }
                .thenBy { it.watched }
        )
        ?.let { entry ->
            val t = entry.title
            val cap = when {
                entry.days == 1 -> "${entry.watched}\u00A0${pluralRu(entry.watched, "серия", "серии", "серий")} за\u00A0один присест — оторваться было невозможно"
                else -> "${entry.watched}\u00A0${pluralRu(entry.watched, "серия", "серии", "серий")} всего за\u00A0${entry.days}\u00A0${pluralRu(entry.days, "день", "дня", "дней")}"
            }
            WrappedPaceItem(
                title = t.series?.title ?: t.entry.title,
                posterUrl = t.series?.posterUrl ?: t.series?.posterUrlSmall ?: t.entry.posterUrl,
                watched = entry.watched,
                days = entry.days,
                caption = cap,
                badge = "ГЛАВНЫЙ ЗАПОЙ",
                seriesId = t.entry.seriesId,
            )
        }

    val longest = intervals
        .mapNotNull { entry ->
            val relYear = entry.title.series?.year ?: 0
            val finishedCatalogBeforeStart = relYear in 1961 until entry.startYear
            val qualifies = if (finishedCatalogBeforeStart) entry.days >= 35 else entry.days >= 45
            if (!qualifies) null else entry to finishedCatalogBeforeStart
        }
        .maxByOrNull { (entry, _) -> entry.days }
        ?.let { (entry, isOldCatalogBacklog) ->
            val t = entry.title
            val d = entry.days
            val badge = if (isOldCatalogBacklog) "ЗАКРЫТЫЙ ДОЛГОСТРОЙ" else "САМЫЙ ДОЛГИЙ СЕЗОН ВМЕСТЕ"
            val cap = if (isOldCatalogBacklog) {
                "Путь длиной в\u00A0$d\u00A0${pluralRu(d, "день", "дня", "дней")} — и\u00A0всё-таки дошёл до\u00A0финальных титров"
            } else {
                "Шёл с\u00A0тобой $d\u00A0${pluralRu(d, "день", "дня", "дней")} от\u00A0первой серии до\u00A0финала"
            }
            WrappedPaceItem(
                title = t.series?.title ?: t.entry.title,
                posterUrl = t.series?.posterUrl ?: t.series?.posterUrlSmall ?: t.entry.posterUrl,
                watched = entry.watched,
                days = d,
                caption = cap,
                badge = badge,
                seriesId = t.entry.seriesId,
            )
        }

    if (fastest == null && longest == null) return null
    val paceDays = intervals.associate { it.title.entry.seriesId to it.days }
    return WrappedPaceStats(fastestBinge = fastest, longestJourney = longest, bingeDaysBySeriesId = paceDays)
}

private fun buildLoyaltyStats(all: List<ListedTitle>): WrappedLoyaltyStats? {
    val completed = all.count { it.status == ListStatus.Completed }
    val dropped = all.count { it.status == ListStatus.Dropped }
    val onHold = all.count { it.status == ListStatus.OnHold }
    val watching = all.count { it.status == ListStatus.Watching }
    val decided = completed + dropped

    val loyaltyPercent: Int?
    val loyaltyTitle: String
    val loyaltyCaption: String

    when {
        completed == 0 && dropped == 0 -> {
            loyaltyPercent = null
            loyaltyTitle = "Финалы в процессе"
            loyaltyCaption = "Твои главные развязки и оценки ещё впереди"
        }
        dropped == 0 -> {
            loyaltyPercent = null
            if (onHold == 0) {
                loyaltyTitle = "Без единого дропа"
                val base = "$completed ${pluralRu(completed, "тайтл доведён", "тайтла доведены", "тайтлов доведены")} до финальных титров"
                loyaltyCaption = if (watching > 0) "$base · ещё $watching сейчас в процессе" else base
            } else {
                loyaltyTitle = "Без дропов, но на паузе"
                loyaltyCaption = "$completed завершено и ни одного в «Брошено», но $onHold ${pluralRu(onHold, "тайтл ждёт", "тайтла ждут", "тайтлов ждут")} возвращения в «Отложено»"
            }
        }
        decided < 3 -> {
            loyaltyPercent = null
            loyaltyTitle = "Финалы в процессе"
            loyaltyCaption = "Твои главные развязки и оценки ещё впереди"
        }
        else -> {
            val pct = (completed * 100 / decided).coerceIn(0, 100)
            loyaltyPercent = pct
            val compVsDrop = "$completed до финала против $dropped ${pluralRu(dropped, "брошенного", "брошенных", "брошенных")}"
            val (t, c) = when {
                pct >= 90 -> "До конца с каждой историей" to "$compVsDrop — почти всё начатое досматриваешь до титров"
                pct >= 72 -> "Уверенная верность сюжету" to "$compVsDrop — знаешь, какие истории стоит довести до конца"
                pct >= 50 -> "Честный отбор" to "$compVsDrop — без сожалений закрываешь то, что не зацепило"
                else -> "Безжалостный фильтр" to "$compVsDrop — до финала доходят только избранные"
            }
            loyaltyTitle = t
            loyaltyCaption = if (onHold >= 4) {
                "$c · ещё $onHold ${pluralRu(onHold, "тайтл ждёт", "тайтла ждут", "тайтлов ждут")} в «Отложено»"
            } else c
        }
    }

    val planned = all.filter { it.status == ListStatus.Planned }
    if (completed == 0 && dropped == 0 && planned.isEmpty()) return null

    val plannedHours = (planned.sumOf { t ->
        val eps = (t.total ?: 12).coerceIn(1, 100)
        eps * minutesPerEpisode(t.series?.type)
    } / 60).coerceAtLeast(if (planned.isNotEmpty()) 1 else 0)

    val pCountWord = pluralRu(planned.size, "тайтл", "тайтла", "тайтлов")
    val pHistWord = pluralRu(planned.size, "история", "истории", "историй")
    val pHoursWord = pluralRu(plannedHours, "час", "часа", "часов")
    val plannedCaption = when {
        planned.isEmpty() -> "Список планов чист — полный простор для новых открытий"
        planned.size <= 5 -> "Аккуратный задел на старт: ${planned.size} $pCountWord (~$plannedHours ч)"
        planned.size <= 20 -> "В очереди ждёт ${planned.size} $pHistWord — хватит примерно на $plannedHours $pHoursWord"
        else -> "Целый сугроб планов: ${planned.size} $pCountWord примерно на $plannedHours $pHoursWord вперёд"
    }

    val candidates = planned
        .sortedWith(
            compareByDescending<ListedTitle> { it.series?.score ?: 0.0 }
                .thenByDescending { it.series?.year ?: 0 }
        )
        .take(12)
        .map { t ->
            val s = t.series
            WrappedTitle(
                id = t.entry.seriesId,
                title = s?.title ?: t.entry.title,
                posterUrl = s?.posterUrl ?: s?.posterUrlSmall ?: t.entry.posterUrl,
                watched = t.total ?: s?.numberOfEpisodes ?: 0,
                score = null,
                rewatches = 0,
                malScore = s?.score,
                year = s?.year ?: 0,
                season = s?.season,
                type = s?.type,
            )
        }

    return WrappedLoyaltyStats(
        loyaltyPercent = loyaltyPercent,
        loyaltyTitle = loyaltyTitle,
        loyaltyCaption = loyaltyCaption,
        plannedCount = planned.size,
        plannedHours = plannedHours,
        plannedCaption = plannedCaption,
        plannedCandidates = candidates,
    )
}

private fun pickArchetype(
    titles: List<ListedTitle>,
    all: List<ListedTitle>,
    episodesCount: Int,
    worldComparison: WrappedWorldComparison?,
    eraStats: WrappedEraStats?,
    loyaltyStats: WrappedLoyaltyStats?,
    timeOfDay: WrappedTimeOfDay?,
    topGenres: List<WrappedGenre>,
    rewatchesCount: Int,
    scope: WrappedScope,
    targetYear: Int,
): WrappedArchetype {
    val active = titles.filter { it.entry.watched > 0 || it.status == ListStatus.Completed }
    val movieShare = if (active.isNotEmpty()) active.count { it.series?.isMovie == true }.toFloat() / active.size else 0f
    val ongoingCount = titles.count { it.airing && it.status == ListStatus.Watching }
    val topGenre = topGenres.firstOrNull()?.name.orEmpty().lowercase()
    val completedAll = all.count { it.status == ListStatus.Completed }
    val onHoldAll = all.count { it.status == ListStatus.OnHold }
    val droppedAll = all.count { it.status == ListStatus.Dropped }

    return when {
        rewatchesCount >= 3 -> WrappedArchetype(
            title = "Хранитель классики",
            tagline = "Не боишься пересматривать любимые миры снова и снова ($rewatchesCount ${pluralRu(rewatchesCount, "пересмотр", "пересмотра", "пересмотров")})",
            badge = "ПЕРЕСМОТРЫ",
        )
        movieShare >= 0.45f && active.size >= 3 -> WrappedArchetype(
            title = "Мастер кинозала",
            tagline = "Цельные полнометражные картины вместо бесконечных сериалов",
            badge = "ПОЛНЫЙ МЕТР",
        )
        worldComparison != null && worldComparison.avgDelta <= -0.7 -> WrappedArchetype(
            title = "Строгий критик",
            tagline = "Высокую оценку от тебя ещё нужно заслужить — и 10/10 у тебя на вес золота",
            badge = "ЭКСПЕРТ",
        )
        worldComparison != null && worldComparison.avgDelta >= 0.7 -> WrappedArchetype(
            title = "Щедрый ценитель",
            tagline = "Умеешь находить магию в каждом хорошем тайтле и щедро благодарить оценкой",
            badge = "ЦЕНИТЕЛЬ",
        )
        ongoingCount >= 4 && ongoingCount * 2 >= titles.size -> WrappedArchetype(
            title = "Охотник за онгоингами",
            tagline = "Всегда в первом ряду в день выхода свежей серии сезона",
            badge = "ОНГОИНГИ",
        )
        eraStats != null && eraStats.meanYear <= 2012 -> WrappedArchetype(
            title = "Архитектор ретро",
            tagline = "Золотая классика прошлых десятилетий звучит для тебя громче трендов",
            badge = "КЛАССИКА",
        )
        scope == WrappedScope.Year2026 && eraStats != null && eraStats.fresh2026Percent >= 65 -> WrappedArchetype(
            title = "Пульс $targetYear года",
            tagline = "Живёшь исключительно свежими премьерами этого года",
            badge = "НОВИНКИ",
        )
        timeOfDay?.title == "Ночной зритель" -> WrappedArchetype(
            title = "Полуночный отаку",
            tagline = "«Ещё одна серия перед сном» стабильно превращается в целый сезон",
            badge = "НОЧНАЯ СМЕНА",
        )
        (loyaltyStats?.loyaltyPercent ?: 0) >= 90 && completedAll >= 10 && onHoldAll * 3 <= completedAll && droppedAll * 10 <= completedAll -> WrappedArchetype(
            title = "Человек финала",
            tagline = "Если уж нажал Play — обязательно дойдёшь до финальных титров",
            badge = "ВЕРНОСТЬ",
        )
        topGenre.contains("романт") || topGenre.contains("повседнев") || topGenre.contains("драм") -> WrappedArchetype(
            title = "Хранитель тёплых историй",
            tagline = "Ценишь атмосферу, тихие диалоги и живых персонажей",
            badge = "АТМОСФЕРА",
        )
        episodesCount >= 220 -> WrappedArchetype(
            title = "Марафонец",
            tagline = "Длинные арки и многосезонные саги проходятся на одном дыхании",
            badge = "МАРАФОН",
        )
        else -> WrappedArchetype(
            title = "Коллекционер историй",
            tagline = "Тонкий баланс между громкими хитами, онгоингами и личными открытиями",
            badge = "БАЛАНС",
        )
    }
}

private fun episodeMinutesFor(t: ListedTitle, meta: WrappedTitleMeta?): Int =
    meta?.durationMin?.takeIf { it > 0 } ?: minutesPerEpisode(t.series?.type)

private fun originLabelRu(raw: String?): String? = when (raw?.trim()?.lowercase()) {
    "manga" -> "Манга"
    "light_novel" -> "Ранобэ"
    "original" -> "Оригинал"
    "visual_novel" -> "Визуальная новелла"
    "web_manga" -> "Веб-манга"
    "web_novel" -> "Веб-новелла"
    "game", "video_game" -> "Игры"
    "novel" -> "Новелла"
    "4_koma_manga", "four_koma_manga" -> "4-кома"
    "music" -> "Музыка"
    "mixed_media" -> "Мультимедиа"
    "other" -> "Другое"
    else -> null
}

private fun titlePodiumOrderIndex(type: String?): Int = when (type?.lowercase()) {
    "movie", "tv", null -> 3
    "ova" -> 2
    "ona", "special", "tv_special" -> 1
    else -> 0 // short, music, pv, cm
}

private fun watchWeightFor(t: ListedTitle, meta: WrappedTitleMeta? = null): Int {
    val w = effectiveWatchedFor(t)
    val epMin = episodeMinutesFor(t, meta)
    val base = w * epMin + t.entry.rewatches.coerceAtLeast(0) * 10 * epMin
    val mult = if (epMin <= 5 || t.series?.type?.lowercase() in setOf("short", "music", "pv", "cm")) 0.45 else 1.0
    return (base * mult).roundToInt()
}

private fun buildObjectiveQuiz(
    podiumMapped: List<WrappedTitle>,
    paceStats: WrappedPaceStats?,
    profileName: String,
    sourceSize: Int,
): WrappedQuiz? {
    if (podiumMapped.size < 3) return null
    val shift = abs(profileName.hashCode() + sourceSize) % 3
    fun shuffledThree(winner: WrappedTitle, d1: WrappedTitle, d2: WrappedTitle): List<WrappedTitle> {
        val list = listOf(winner, d1, d2)
        return listOf(list[shift], list[(shift + 1) % 3], list[(shift + 2) % 3])
    }

    // 1. Score winner with clear margin
    val top1 = podiumMapped.first()
    val s1 = top1.score
    if (s1 != null && s1 >= 8) {
        val distractors = podiumMapped.drop(1).filter { (it.score ?: 0) <= s1 - 1 }.take(2)
        if (distractors.size == 2) {
            return WrappedQuiz(
                question = "Угадай свой главный хит по оценке",
                subtitle = "Все три из твоей коллекции — кто получил высший балл?",
                options = shuffledThree(top1, distractors[0], distractors[1]),
                winnerId = top1.id,
                revealCaption = "Твоя оценка $s1/10 — безоговорочный лидер периода",
            )
        }
    }

    // 2. Watch time leader with >= 30% lead (works cleanly when viewer leaves scores unset)
    fun titleMins(t: WrappedTitle): Int =
        t.minutesTotal.takeIf { it > 0 } ?: (t.watched * minutesPerEpisode(t.type) + t.rewatches * 240)

    val byMinutes = podiumMapped.sortedByDescending(::titleMins)
    val timeWin = byMinutes.first()
    val winMins = titleMins(timeWin)
    if (winMins >= 120) {
        val distractors = byMinutes.drop(1).filter { cand ->
            val m = titleMins(cand)
            m > 0 && m * 1.3 <= winMins
        }.take(2)
        if (distractors.size == 2) {
            val hrs = (winMins / 60).coerceAtLeast(1)
            return WrappedQuiz(
                question = "На какое аниме ушло больше всего часов?",
                subtitle = "Посчитали по длительности серий и просмотрам",
                options = shuffledThree(timeWin, distractors[0], distractors[1]),
                winnerId = timeWin.id,
                revealCaption = "${timeWin.watched} ${pluralRu(timeWin.watched, "серия", "серии", "серий")} — около $hrs ${pluralRu(hrs, "часа", "часов", "часов")} просмотра",
            )
        }
    }

    // 3. Earliest release year (>= 3 year gap)
    val withYear = podiumMapped.filter { it.year > 1960 }.sortedBy { it.year }
    if (withYear.size >= 3) {
        val oldest = withYear.first()
        val others = withYear.filter { it.year >= oldest.year + 3 }.take(2)
        if (others.size == 2) {
            return WrappedQuiz(
                question = "Какой из этих тайтлов вышел раньше всех?",
                subtitle = "Проверим интуицию на возраст твоих находок",
                options = shuffledThree(oldest, others[0], others[1]),
                winnerId = oldest.id,
                revealCaption = "Релиз ${oldest.year} года — самый ранний в этой тройке",
            )
        }
    }

    // 4. Fastest binge from PaceStats
    val fast = paceStats?.fastestBinge
    if (fast != null) {
        val fastTitle = podiumMapped.firstOrNull {
            (fast.seriesId != null && it.id == fast.seriesId) || it.title == fast.title
        }
        if (fastTitle != null) {
            val others = podiumMapped.filter { cand ->
                cand.id != fastTitle.id &&
                    (paceStats.bingeDaysBySeriesId[cand.id]?.let { it > fast.days } ?: true)
            }.take(2)
            if (others.size == 2) {
                return WrappedQuiz(
                    question = "Какой тайтл ты посмотрел быстрее всего?",
                    subtitle = "Рекордсмен по\u00A0темпу от\u00A0первой серии до\u00A0финала",
                    options = shuffledThree(fastTitle, others[0], others[1]),
                    winnerId = fastTitle.id,
                    revealCaption = fast.caption,
                )
            }
        }
    }

    return null
}

fun computeWrappedReport(
    profileName: String,
    avatarUrl: String?,
    lists: ListsState,
    history: List<WatchEntry>,
    favouriteStudios: List<Pair<String, String>>,
    picks: Map<String, String>,
    preferredKind: String,
    targetYear: Int = wrappedTargetYear(),
    scopeChoice: WrappedScopeChoice = WrappedScopeChoice.Auto,
    zoneId: ZoneId = ZoneId.systemDefault(),
    metaByMalId: Map<Long, WrappedTitleMeta> = emptyMap(),
): WrappedReport {
    fun metaOf(t: ListedTitle): WrappedTitleMeta? =
        t.series?.myAnimeListId?.takeIf { it > 0L }?.let(metaByMalId::get)
    val all = lists.titles.values.toList()
    val year2026 = all.filter { isListedInTargetYear(it, targetYear) }
    val allActive = all.filter {
        it.entry.watched > 0 || it.status == ListStatus.Completed || it.status == ListStatus.Watching
    }

    if (allActive.isEmpty()) {
        val prefLabel = formatKindLabel(preferredKind)
        val ongoingCarry = all.count { it.status == ListStatus.Watching && it.airing }
        return WrappedReport(
            profileName = profileName,
            avatarUrl = avatarUrl,
            scope = WrappedScope.Year2026,
            canToggleScope = false,
            targetYear = targetYear,
            titlesCount = 0,
            completedCount = 0,
            carriedOverCount = 0,
            episodesCount = 0,
            estimatedMinutes = 0,
            rewatchesCount = 0,
            meanScore = null,
            ratedCount = 0,
            topTitles = emptyList(),
            topTitlesByScore = false,
            quiz = null,
            marathonTitle = null,
            formatBreakdown = WrappedFormatBreakdown(0, 0, 0),
            scaleHeadline = "Тёплое начало большой аниме-истории",
            scaleComparison = "Как только начнёшь смотреть серии, здесь появятся твои часы и\u00A0главные тайтлы",
            topGenres = emptyList(),
            genreInsight = "Твои любимые жанры сложатся после первых просмотренных серий",
            favoriteStudio = null,
            preferredFormatLabel = prefLabel,
            studioCaption = "Ставишь на\u00A0$prefLabel в\u00A0качестве основного выбора",
            peakTimeOfDay = null,
            peakDayOfWeek = null,
            monthlyCounts = List(12) { 0 },
            monthlyCaption = "График появится после первых просмотренных тайтлов",
            worldComparison = null,
            eraStats = null,
            paceStats = null,
            loyaltyStats = buildLoyaltyStats(all),
            ongoingCarryOverCount = ongoingCarry,
            archetype = WrappedArchetype(
                title = "Коллекционер планов",
                tagline = "Список на\u00A0старт уже собран — осталось нажать Play на\u00A0первой серии",
                badge = "СТАРТ",
            ),
            hasActivity = false,
            isDemo = false,
        )
    }

    val scope = when (scopeChoice) {
        WrappedScopeChoice.Year2026 -> if (year2026.isNotEmpty()) WrappedScope.Year2026 else WrappedScope.AllTime
        WrappedScopeChoice.AllTime -> WrappedScope.AllTime
        WrappedScopeChoice.Auto -> if (year2026.size >= 3) WrappedScope.Year2026 else WrappedScope.AllTime
    }
    val isYearScope = scope == WrappedScope.Year2026
    val canToggleScope = year2026.isNotEmpty() && allActive.size > year2026.size
    val source = if (isYearScope) year2026 else allActive

    val completedCount = source.count { it.status == ListStatus.Completed }
    val carriedOverCount = source.count { isCarriedOverLongRunner(it, scope, targetYear) }
    val regularSource = source.filterNot { isCarriedOverLongRunner(it, scope, targetYear) }

    val episodesCount = regularSource.sumOf(::effectiveWatchedFor)
    val exactDurationCount = regularSource.count { metaOf(it)?.durationMin != null }
    val estimatedMinutes = regularSource.sumOf { t ->
        effectiveWatchedFor(t) * episodeMinutesFor(t, metaOf(t))
    }
    val watchSubtitle = if (estimatedMinutes in 60 until 24 * 60 && exactDurationCount * 2 >= regularSource.size.coerceAtLeast(1)) {
        "по\u00A0длительности серий"
    } else null
    val rewatchesCount = source.sumOf { it.entry.rewatches.coerceAtLeast(0) }

    val scores = source.mapNotNull { it.entry.score?.takeIf { s -> s in 1..10 } }
    val meanScore = if (scores.isEmpty()) null else scores.average()

    val podiumCandidates = regularSource.filter {
        it.status != ListStatus.Dropped && it.status != ListStatus.Planned
    }.ifEmpty { regularSource }

    val topTitlesByScore = podiumCandidates.count { (it.entry.score ?: 0) >= 7 } >= 3

    val podiumMapped = podiumCandidates.map { t ->
        val s = t.series
        val m = metaOf(t)
        val epMin = episodeMinutesFor(t, m)
        val userScore = t.entry.score?.takeIf { sc -> sc in 1..10 }
        val watched = effectiveWatchedFor(t)
        val minsTotal = watched * epMin + t.entry.rewatches.coerceAtLeast(0) * 10 * epMin
        val caption = when {
            userScore == 10 && t.entry.rewatches > 0 ->
                "Твоя безоговорочная 10/10 и\u00A0пересмотр — главный хит\u00A0${if (isYearScope) "года" else "коллекции"}"
            userScore == 10 -> "Безоговорочная десятка — лучший тайтл в\u00A0твоём личном рейтинге"
            userScore != null && userScore >= 9 -> "Высокая оценка $userScore/10 и\u00A0$watched\u00A0${pluralRu(watched, "серия", "серии", "серий")} на\u00A0одном дыхании"
            !topTitlesByScore && watched > 0 -> {
                if (minsTotal >= 60) {
                    val hrs = (minsTotal / 60).coerceAtLeast(1)
                    "$watched\u00A0${pluralRu(watched, "серия", "серии", "серий")} (≈\u00A0$hrs\u00A0ч) — главный тайтл периода по\u00A0времени"
                } else {
                    "$watched\u00A0${pluralRu(watched, "серия", "серии", "серий")} (≈\u00A0$minsTotal\u00A0мин) — главный тайтл периода"
                }
            }
            watched > 0 -> "$watched\u00A0${pluralRu(watched, "серия", "серии", "серий")} — самая сильная история этого периода"
            else -> "Главный выбор в\u00A0твоей коллекции Anime\u00A0365"
        }
        val wt = WrappedTitle(
            id = t.entry.seriesId,
            title = s?.title ?: t.entry.title,
            posterUrl = s?.posterUrl ?: s?.posterUrlSmall ?: t.entry.posterUrl,
            watched = watched,
            score = userScore,
            rewatches = t.entry.rewatches.coerceAtLeast(0),
            malScore = s?.score,
            year = s?.year ?: 0,
            season = s?.season,
            type = s?.type,
            topOneCaption = caption,
            minutesTotal = minsTotal,
        )
        t to wt
    }.sortedWith(
        if (topTitlesByScore) {
            compareByDescending<Pair<ListedTitle, WrappedTitle>> { it.second.score?.takeIf { s -> s >= 7 } ?: 0 }
                .thenByDescending { if (it.first.status == ListStatus.Completed) 1 else 0 }
                .thenByDescending { titlePodiumOrderIndex(it.second.type) }
                .thenByDescending { watchWeightFor(it.first, metaOf(it.first)) }
                .thenByDescending { it.second.malScore ?: 0.0 }
                .thenBy { it.second.title.lowercase() }
        } else {
            compareByDescending<Pair<ListedTitle, WrappedTitle>> { if (it.first.status == ListStatus.Completed) 1 else 0 }
                .thenByDescending { titlePodiumOrderIndex(it.second.type) }
                .thenByDescending { watchWeightFor(it.first, metaOf(it.first)) }
                .thenByDescending { it.second.score?.takeIf { s -> s >= 7 } ?: 0 }
                .thenByDescending { it.second.malScore ?: 0.0 }
                .thenBy { it.second.title.lowercase() }
        }
    ).map { it.second }

    val topTitles = podiumMapped.take(5)

    val marathonTitle = regularSource
        .filter { it.entry.watched > 0 || it.entry.rewatches > 0 }
        .maxWithOrNull(
            compareBy<ListedTitle> { watchWeightFor(it, metaOf(it)) }
                .thenBy { it.entry.score ?: 0 }
        )
        ?.let { t -> podiumMapped.firstOrNull { it.id == t.entry.seriesId } ?: topTitles.firstOrNull() }

    val tvCount = source.count { val tp = it.series?.type?.lowercase(); tp == null || tp == "tv" || tp == "ona" }
    val movieCount = source.count { it.series?.type?.lowercase() == "movie" }
    val otherCount = (source.size - tvCount - movieCount).coerceAtLeast(0)
    val formatBreakdown = WrappedFormatBreakdown(tvCount, movieCount, otherCount)
    val (scaleHeadline, scaleComparison) = buildScaleCopy(
        episodesCount = episodesCount,
        estimatedMinutes = estimatedMinutes,
        completedCount = completedCount,
        carriedOverCount = carriedOverCount,
        targetYear = targetYear,
        scope = scope,
    )

    // Genre share out of titles that carry genres (plus top pair & watch-vs-love contrast)
    val genreCounts = HashMap<String, Int>()
    val genreScores = HashMap<String, MutableList<Int>>()
    val pairCounts = HashMap<Pair<String, String>, Int>()
    var titlesWithGenres = 0
    source.forEach { t ->
        val gs = t.series?.genres.orEmpty()
            .mapNotNull { it.title.trim().takeIf(String::isNotEmpty) }
            .distinct()
        if (gs.isNotEmpty()) {
            titlesWithGenres++
            gs.forEach { name ->
                genreCounts[name] = (genreCounts[name] ?: 0) + 1
                t.entry.score?.takeIf { it in 1..10 }?.let { sc ->
                    genreScores.getOrPut(name) { mutableListOf() }.add(sc)
                }
            }
            for (i in gs.indices) {
                for (j in i + 1 until gs.size) {
                    val a = gs[i]
                    val b = gs[j]
                    val pair = if (a <= b) a to b else b to a
                    pairCounts[pair] = (pairCounts[pair] ?: 0) + 1
                }
            }
        }
    }
    val genreDenom = titlesWithGenres.coerceAtLeast(1)
    val topGenres = genreCounts.entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
        .take(4)
        .map { (name, count) -> WrappedGenre(name, count, (count.toFloat() / genreDenom).coerceIn(0f, 1f)) }

    val topG = topGenres.firstOrNull()
    val genreInsight = when {
        topG == null -> "Твоя коллекция охватывает самые разные жанры без рамок"
        topG.share >= 0.45f -> "«${topG.name}» — твоя главная вселенная (в ${(topG.share * 100).roundToInt()}% тайтлов)"
        topGenres.size >= 2 -> "В основе — «${topG.name}» и «${topGenres[1].name}», идеальный тандем"
        else -> "Разносторонний вкус с фокусом на «${topG.name}»"
    }

    val topGenrePair = pairCounts.entries
        .filter { it.value >= 2 }
        .maxWithOrNull(compareBy<Map.Entry<Pair<String, String>, Int>> { it.value }.thenBy { it.key.first })
        ?.let { (pair, cnt) ->
            "Любимый микс: ${pair.first} + ${pair.second} ($cnt ${pluralRu(cnt, "тайтл", "тайтла", "тайтлов")})"
        }

    val genreContrast = if (topG != null) {
        val topGList = genreScores[topG.name]
        val topGAvg = if (topGList != null && topGList.size >= 3) topGList.average() else null
        val bestRated = genreScores.entries
            .filter { it.key != topG.name && it.value.size >= 3 }
            .maxByOrNull { it.value.average() }
        if (topGAvg != null && bestRated != null && bestRated.value.average() - topGAvg >= 0.5) {
            "Чаще всего включаешь «${topG.name}» (ср. ${formatNumRu(topGAvg)}), но выше всех оцениваешь «${bestRated.key}» (${formatNumRu(bestRated.value.average())})"
        } else null
    } else null

    // Studio / Subtitles detection: scope-aware + episode-weighted picks, deferring to favouriteStudios when < 3 manual picks
    val prettyByKey = HashMap<String, String>()
    val prettyByName = HashMap<String, String>()
    favouriteStudios.forEach { (rawKey, label) ->
        val clean = label.trim()
        if (clean.isNotEmpty()) {
            prettyByKey[rawKey.trim().lowercase()] = clean
            val studioPart = rawKey.substringAfter('|', "").trim().lowercase()
            if (studioPart.isNotEmpty() && studioPart !in prettyByName) {
                prettyByName[studioPart] = clean
            }
        }
    }

    val sourceById = source.associateBy { it.entry.seriesId.toString() }
    val allById = lists.titles.mapKeys { it.key.toString() }
    val scopedPicks = picks.entries.filter { it.key in sourceById }.ifEmpty {
        picks.entries.filter { it.key in allById }.ifEmpty { picks.entries.toList() }
    }

    data class PickAgg(val normKey: String, var titleCount: Int, var episodeWeight: Int)
    val agg = HashMap<String, PickAgg>()
    scopedPicks.forEach { (idStr, rawVal) ->
        val studioPart = rawVal.substringAfter('|', "").trim()
        if (studioPart.isEmpty()) return@forEach
        val norm = rawVal.trim().lowercase()
        val weight = (sourceById[idStr] ?: allById[idStr])?.let(::effectiveWatchedFor)?.coerceAtLeast(1) ?: 1
        val item = agg.getOrPut(norm) { PickAgg(norm, 0, 0) }
        item.titleCount++
        item.episodeWeight += weight
    }
    val topPick = agg.values.maxWithOrNull(compareBy<PickAgg> { it.episodeWeight }.thenBy { it.titleCount })

    val favMatchingKind = favouriteStudios.firstOrNull { (k, lbl) ->
        lbl.isNotBlank() && k.substringBefore('|', "").equals(preferredKind, ignoreCase = true)
    } ?: favouriteStudios.firstOrNull { it.second.isNotBlank() }

    val usedFavOverWeakPicks = favMatchingKind != null && (topPick == null || topPick.titleCount < 3)
    val (favoriteStudio, rawStudioKindPrefix) = when {
        usedFavOverWeakPicks -> favMatchingKind!!.second.trim() to favMatchingKind.first.substringBefore('|', "").trim().lowercase()
        topPick != null -> {
            val studioPart = topPick.normKey.substringAfter('|', "").trim()
            val name = prettyByKey[topPick.normKey]
                ?: prettyByName[studioPart]
                ?: studioNameFromPick(topPick.normKey)
            name to topPick.normKey.substringBefore('|', "")
        }
        else -> null to preferredKind.trim().lowercase()
    }

    val favoriteStudioKind = when {
        rawStudioKindPrefix.startsWith("sub") -> WrappedStudioKind.Subtitles
        rawStudioKindPrefix == "raw" -> WrappedStudioKind.Raw
        else -> WrappedStudioKind.Voice
    }

    val prefLabel = formatKindLabel(preferredKind)
    val studioPeriod = if (isYearScope) "этого\u00A0года" else "в\u00A0коллекции"
    val (rhythmOverline, favoriteStudioHeader, studioCaption) = when (favoriteStudioKind) {
        WrappedStudioKind.Subtitles -> Triple(
            "ПЕРЕВОД И РИТМ",
            if (favoriteStudio != null) "Любимые субтитры" else "Основной формат",
            when {
                favoriteStudio == null -> "Предпочитаешь смотреть в\u00A0оригинале с\u00A0субтитрами"
                usedFavOverWeakPicks -> "Твой главный выбор субтитров для\u00A0новых серий"
                else -> "Перевод и\u00A0субтитры, с\u00A0которыми чаще всего проходили серии $studioPeriod"
            },
        )
        WrappedStudioKind.Raw -> Triple(
            "ОРИГИНАЛ И РИТМ",
            if (favoriteStudio != null) "Любимый релиз (RAW)" else "Основной формат",
            if (favoriteStudio != null) {
                "Чистый оригинал без\u00A0перевода — максимальное погружение"
            } else {
                "Смотришь в\u00A0оригинале без\u00A0перевода"
            },
        )
        WrappedStudioKind.Voice -> Triple(
            "ОЗВУЧКА И РИТМ",
            if (favoriteStudio != null) "Любимая студия озвучки" else "Основной формат",
            when {
                favoriteStudio == null -> "Ставишь на\u00A0$prefLabel в\u00A0качестве основного выбора"
                usedFavOverWeakPicks -> "Твой главный выбор озвучки для\u00A0новых серий"
                else -> "Голоса и\u00A0интонации, с\u00A0которыми чаще всего звучали серии $studioPeriod"
            },
        )
    }

    val scopedHistory = filterHistoryForScope(history, scope, targetYear, zoneId)
    val peakTimeOfDay = detectTimeOfDay(source, scopedHistory, zoneId)
    val peakDayOfWeek = detectDayOfWeek(source, scopedHistory, zoneId)
    val bestDayRecord = detectBestDayRecord(scopedHistory)

    val monthly = IntArray(12)
    if (scope == WrappedScope.Year2026) {
        year2026.forEach { item ->
            val ym = listOf(item.entry.endedAt, item.entry.updatedAt, item.entry.startedAt)
                .mapNotNull(::parseYearMonth)
                .firstOrNull { it.first == targetYear }
            if (ym != null) {
                monthly[ym.second - 1]++
            }
        }
    }
    val monthPeakIdx = monthly.indices.maxByOrNull { monthly[it] } ?: 11
    val peakCount = monthly[monthPeakIdx]
    val monthlyCaption = when {
        peakCount >= 6 -> "Настоящий всплеск просмотра — сразу $peakCount ${pluralRu(peakCount, "тайтл", "тайтла", "тайтлов")} в одном месяце!"
        peakCount >= 3 -> "Самый насыщенный отрезок твоего аниме-календаря"
        else -> "Ровный и спокойный темп на протяжении всего года"
    }

    val worldComparison = buildWorldComparison(source)
    val eraStats = buildEraStats(source, scope, targetYear)
    val paceStats = buildPaceStats(regularSource, zoneId, metaByMalId)
    val loyaltyStats = buildLoyaltyStats(all)
    val quiz = buildObjectiveQuiz(podiumMapped, paceStats, profileName, source.size)
    val ongoingCarryOverCount = all.count { it.airing && it.status == ListStatus.Watching }

    // Shikimori-powered animation studio, origin breakdown, and franchise stats
    data class StudioAgg(val name: String, var titles: Int = 0, var minutes: Int = 0, val scores: MutableList<Int> = mutableListOf(), var topTitle: String? = null, var topScore: Int = -1)
    val studioMap = HashMap<String, StudioAgg>()
    val originMap = HashMap<String, Int>()
    var originTotal = 0
    val franchiseMap = HashMap<String, MutableList<ListedTitle>>()

    regularSource.forEach { t ->
        val m = metaOf(t) ?: return@forEach
        val mins = effectiveWatchedFor(t) * episodeMinutesFor(t, m)
        val titleStr = t.series?.title ?: t.entry.title
        val sc = t.entry.score?.takeIf { it in 1..10 }
        m.studios.distinct().forEach { st ->
            val a = studioMap.getOrPut(st) { StudioAgg(st) }
            a.titles++
            a.minutes += mins
            if (sc != null) a.scores += sc
            if ((sc ?: 0) > a.topScore || a.topTitle == null) {
                a.topScore = sc ?: 0
                a.topTitle = titleStr
            }
        }
        originLabelRu(m.origin)?.let { lbl ->
            originMap[lbl] = (originMap[lbl] ?: 0) + 1
            originTotal++
        }
        m.franchise?.takeIf { it.isNotBlank() }?.let { slug ->
            franchiseMap.getOrPut(slug) { mutableListOf() }.add(t)
        }
    }

    val minStudioTitles = if (regularSource.size <= 5) 1 else 2
    val topAnimationStudio = studioMap.values
        .filter { it.titles >= minStudioTitles }
        .maxWithOrNull(
            compareBy<StudioAgg> { it.titles }
                .thenBy { it.minutes }
                .thenBy { it.scores.averageOrZero() }
        )
        ?.let { st ->
            val hrs = (st.minutes / 60).coerceAtLeast(1)
            val mean = st.scores.takeIf { it.isNotEmpty() }?.average()
            val meanPart = mean?.let { " · ср. ${formatNumRu(it)}" }.orEmpty()
            val exPart = st.topTitle?.let { " (включая «$it»)" }.orEmpty()
            WrappedAnimationStudio(
                name = st.name,
                titlesCount = st.titles,
                hours = hrs,
                meanScore = mean,
                topTitle = st.topTitle,
                caption = "${st.titles} ${pluralRu(st.titles, "тайтл", "тайтла", "тайтлов")} · ~$hrs ч$meanPart$exPart",
            )
        }

    val topOrigins = if (originTotal >= 3) {
        originMap.entries
            .sortedByDescending { it.value }
            .take(4)
            .map { (lbl, cnt) -> WrappedOriginStat(lbl, cnt, (cnt.toFloat() / originTotal).coerceIn(0f, 1f)) }
    } else emptyList()

    val originInsight = topOrigins.firstOrNull()?.let { lead ->
        val pct = (lead.share * 100).roundToInt()
        when (lead.label) {
            "Манга" -> "$pct% твоих аниме выросли из манги"
            "Ранобэ" -> "$pct% твоих историй — экранизации ранобэ"
            "Оригинал" -> "$pct% коллекции — оригинальные сценарии без первоисточника"
            else -> "Главный источник сюжетов — ${lead.label.lowercase()} ($pct%)"
        }
    }

    val topFranchise = franchiseMap.entries
        .filter { it.value.size >= 2 }
        .maxWithOrNull(
            compareBy<Map.Entry<String, MutableList<ListedTitle>>> { e ->
                e.value.sumOf { effectiveWatchedFor(it) * episodeMinutesFor(it, metaOf(it)) }
            }.thenBy { it.value.size }
        )
        ?.let { (_, group) ->
            val rep = group.minWithOrNull(
                compareBy<ListedTitle> { if ((it.series?.year ?: 0) > 0) it.series!!.year else 9999 }
                    .thenBy { (it.series?.title ?: it.entry.title).length }
            )
            val name = rep?.series?.title ?: rep?.entry?.title ?: return@let null
            val eps = group.sumOf(::effectiveWatchedFor)
            val mins = group.sumOf { effectiveWatchedFor(it) * episodeMinutesFor(it, metaOf(it)) }
            val hrs = (mins / 60).coerceAtLeast(1)
            val parts = group.size
            WrappedFranchiseStat(
                name = name,
                partsCount = parts,
                episodesCount = eps,
                hours = hrs,
                caption = "$parts ${pluralRu(parts, "часть", "части", "частей")} · $eps ${pluralRu(eps, "серия", "серии", "серий")} (~$hrs ч)",
            )
        }

    val commentEntries = source.filter { !it.entry.comment.isNullOrBlank() }
    val favoriteComment = commentEntries
        .maxWithOrNull(
            compareBy<ListedTitle> { it.entry.score ?: 0 }
                .thenBy { it.entry.comment!!.trim().length }
        )
        ?.let { t ->
            val raw = t.entry.comment!!.trim()
            val clipped = if (raw.length > 150) raw.take(147).trimEnd() + "…" else raw
            WrappedCommentQuote(
                title = t.series?.title ?: t.entry.title,
                score = t.entry.score?.takeIf { it in 1..10 },
                text = clipped,
                totalComments = commentEntries.size,
            )
        }

    val archetype = pickArchetype(
        titles = source,
        all = all,
        episodesCount = episodesCount,
        worldComparison = worldComparison,
        eraStats = eraStats,
        loyaltyStats = loyaltyStats,
        timeOfDay = peakTimeOfDay,
        topGenres = topGenres,
        rewatchesCount = rewatchesCount,
        scope = scope,
        targetYear = targetYear,
    )

    return WrappedReport(
        profileName = profileName.ifBlank { "Зритель" },
        avatarUrl = avatarUrl,
        scope = scope,
        canToggleScope = canToggleScope,
        targetYear = targetYear,
        titlesCount = source.size,
        completedCount = completedCount,
        carriedOverCount = carriedOverCount,
        episodesCount = episodesCount,
        estimatedMinutes = estimatedMinutes,
        exactDurationCount = exactDurationCount,
        watchSubtitle = watchSubtitle,
        rewatchesCount = rewatchesCount,
        meanScore = meanScore,
        ratedCount = scores.size,
        topTitles = topTitles,
        topTitlesByScore = topTitlesByScore,
        quiz = quiz,
        marathonTitle = marathonTitle,
        formatBreakdown = formatBreakdown,
        scaleHeadline = scaleHeadline,
        scaleComparison = scaleComparison,
        bestDayRecord = bestDayRecord,
        topGenres = topGenres,
        genreInsight = genreInsight,
        genreContrast = genreContrast,
        topGenrePair = topGenrePair,
        topOrigins = topOrigins,
        originInsight = originInsight,
        topFranchise = topFranchise,
        topAnimationStudio = topAnimationStudio,
        favoriteStudio = favoriteStudio,
        favoriteStudioKind = favoriteStudioKind,
        favoriteStudioHeader = favoriteStudioHeader,
        rhythmOverline = rhythmOverline,
        preferredFormatLabel = prefLabel,
        studioCaption = studioCaption,
        peakTimeOfDay = peakTimeOfDay,
        peakDayOfWeek = peakDayOfWeek,
        monthlyCounts = monthly.toList(),
        monthlyCaption = monthlyCaption,
        worldComparison = worldComparison,
        favoriteComment = favoriteComment,
        eraStats = eraStats,
        paceStats = paceStats,
        loyaltyStats = loyaltyStats,
        ongoingCarryOverCount = ongoingCarryOverCount,
        archetype = archetype,
        isDemo = false,
    )
}

fun demoWrappedReport(profileName: String, avatarUrl: String?): WrappedReport {
    val top = listOf(
        WrappedTitle(1, "Провожающая в последний путь Фрирен", null, 28, 10, 1, 9.3, 2024, "Осень 2023", "tv", "Твоя безоговорочная 10/10 и пересмотр — главный хит года"),
        WrappedTitle(2, "Врата Штейна", null, 24, 10, 0, 9.1, 2011, "Весна 2011", "tv"),
        WrappedTitle(3, "Re:Zero. Жизнь с нуля в альтернативном мире", null, 25, 9, 0, 8.7, 2024, "Осень 2024", "tv"),
        WrappedTitle(4, "Монолог фармацевта", null, 24, 9, 0, 8.9, 2025, "Зима 2025", "tv"),
        WrappedTitle(5, "Даже у студсовета есть косяки!", null, 13, 8, 0, 7.1, 2010, "Лето 2010", "tv"),
    )
    return WrappedReport(
        profileName = profileName.ifBlank { "Nikodim Kovidov" },
        avatarUrl = avatarUrl,
        scope = WrappedScope.Year2026,
        canToggleScope = true,
        targetYear = 2026,
        titlesCount = 28,
        completedCount = 19,
        carriedOverCount = 1,
        episodesCount = 342,
        estimatedMinutes = 342 * 24,
        exactDurationCount = 26,
        watchSubtitle = "по длительности серий",
        rewatchesCount = 2,
        meanScore = 8.74,
        ratedCount = 21,
        topTitles = top,
        topTitlesByScore = true,
        quiz = WrappedQuiz(
            question = "Угадай свой главный хит по оценке",
            subtitle = "Все три из твоей коллекции — кто получил высший балл?",
            options = listOf(top[2], top[0], top[4]),
            winnerId = top[0].id,
            revealCaption = "Твоя оценка 10/10 — безоговорочный лидер периода",
        ),
        marathonTitle = top[0],
        formatBreakdown = WrappedFormatBreakdown(tvCount = 23, movieCount = 3, otherCount = 2),
        scaleHeadline = "Полноценный год больших историй и\u00A0финалов",
        scaleComparison = "Столько же длится около 68\u00A0полнометражных фильмов в\u00A0кинотеатре",
        bestDayRecord = "Рекорд дня: 14\u00A0ноября — 7\u00A0серий",
        topGenres = listOf(
            WrappedGenre("Фэнтези", 12, 0.43f),
            WrappedGenre("Приключения", 9, 0.32f),
            WrappedGenre("Драма", 7, 0.25f),
            WrappedGenre("Экшен", 5, 0.18f),
        ),
        genreInsight = "В основе — «Фэнтези» и «Приключения», идеальный тандем",
        genreContrast = "Чаще всего включаешь «Фэнтези» (ср. 8,4), но выше всех оцениваешь «Драму» (9,2)",
        topGenrePair = "Любимый микс: Драма + Фэнтези (6 тайтлов)",
        topOrigins = listOf(
            WrappedOriginStat("Манга", 15, 0.54f),
            WrappedOriginStat("Ранобэ", 8, 0.29f),
            WrappedOriginStat("Оригинал", 5, 0.17f),
        ),
        originInsight = "54% твоих аниме выросли из манги",
        topFranchise = WrappedFranchiseStat(
            name = "Re:Zero. Жизнь с нуля в альтернативном мире",
            partsCount = 3,
            episodesCount = 44,
            hours = 14,
            caption = "3 части · 44 серии (~14 ч)",
        ),
        topAnimationStudio = WrappedAnimationStudio(
            name = "Madhouse",
            titlesCount = 4,
            hours = 32,
            meanScore = 9.2,
            topTitle = "Провожающая в последний путь Фрирен",
            caption = "4 тайтла · ~32 ч · ср. 9,2 (включая «Провожающая в последний путь Фрирен»)",
        ),
        favoriteStudio = "AniLibria",
        favoriteStudioKind = WrappedStudioKind.Voice,
        favoriteStudioHeader = "Любимая студия озвучки",
        rhythmOverline = "ОЗВУЧКА И РИТМ",
        preferredFormatLabel = "Русская озвучка",
        studioCaption = "Голоса и интонации, с которыми чаще всего звучали серии этого года",
        peakTimeOfDay = WrappedTimeOfDay("Вечерний уют", "Главное время с 17:00 до 22:00 (54% активности)"),
        peakDayOfWeek = WrappedDayOfWeek("Суббота", "Выходные созданы для аниме-марафонов без будильника"),
        monthlyCounts = listOf(2, 1, 3, 2, 1, 2, 3, 2, 3, 4, 3, 2),
        monthlyCaption = "Самый насыщенный отрезок твоего аниме-календаря",
        worldComparison = WrappedWorldComparison(
            avgDelta = 0.55,
            verdictTitle = "На тёплой волне",
            verdictSubtitle = "Твои оценки в среднем на +0,6 выше мирового рейтинга",
            tensCount = 4,
            tensCaption = "4 безупречных шедевра на 10/10",
            hiddenGem = WrappedOpinion(
                title = "Даже у студсовета есть косяки!",
                posterUrl = null,
                userScore = 9,
                worldScore = 7.1,
                delta = 1.9,
                caption = "Твоя оценка 9 против мировых 7,1 — разглядел алмаз там, где другие прошли мимо",
            ),
            unpopularDrop = null,
        ),
        favoriteComment = null,
        eraStats = WrappedEraStats(
            meanYear = 2019,
            minYear = 2009,
            maxYear = 2026,
            oldestTitle = "Стальной алхимик: Братство",
            newestTitle = "Магическая битва 3",
            fresh2026Count = 11,
            fresh2026Percent = 39,
            eraTitle = "Золотое десятилетие",
            eraCaption = "Опираешься на хиты 2010-х и точечно добавляешь свежее (2019 ср.)",
            bestSeason2026 = WrappedSeasonPeak("fall", "Осень 2026", 5, 8.9, "Осень 2026 подарила 5 тайтлов со средней 8,9"),
        ),
        paceStats = WrappedPaceStats(
            fastestBinge = WrappedPaceItem("Врата Штейна", null, 24, 2, "24 серии всего за 2 дня — оторваться было невозможно", "ГЛАВНЫЙ ЗАПОЙ"),
            longestJourney = WrappedPaceItem("Провожающая в последний путь Фрирен", null, 28, 64, "Путь длиной в 64 дня — и всё-таки дошёл до финальных титров", "ЗАКРЫТЫЙ ДОЛГОСТРОЙ"),
        ),
        loyaltyStats = WrappedLoyaltyStats(
            loyaltyPercent = 90,
            loyaltyTitle = "До конца с каждой историей",
            loyaltyCaption = "19 до финала против 2 брошенных — почти всё начатое досматриваешь до титров",
            plannedCount = 18,
            plannedHours = 86,
            plannedCaption = "В очереди ждёт 18 историй — хватит примерно на 86 часов",
            plannedCandidates = listOf(
                WrappedTitle(101, "Стальной алхимик: Братство", null, 64, null, 0, 9.1, 2009, "Весна 2009", "tv"),
                WrappedTitle(102, "Твоё имя", null, 1, null, 0, 8.9, 2016, "Лето 2016", "movie"),
                WrappedTitle(103, "Атака титанов: Финал", null, 28, null, 0, 8.8, 2023, "Осень 2023", "tv"),
            ),
        ),
        ongoingCarryOverCount = 3,
        archetype = WrappedArchetype(
            title = "Щедрый ценитель",
            tagline = "Умеешь находить магию в каждом хорошем тайтле и щедро благодарить оценкой",
            badge = "ЦЕНИТЕЛЬ",
        ),
        isDemo = true,
    )
}
