package app.neifur.seasonal

import app.neifur.AnimeStub
import app.neifur.data.WatchEntry
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.a365.ListsState
import app.neifur.data.a365.TranslationKind
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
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
)

data class WrappedPaceStats(
    val fastestBinge: WrappedPaceItem?,
    val longestJourney: WrappedPaceItem?,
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
    val rewatchesCount: Int,
    val meanScore: Double?,
    val ratedCount: Int,
    val topTitles: List<WrappedTitle>,
    val quizOptions: List<WrappedTitle>,
    val marathonTitle: WrappedTitle?,
    val formatBreakdown: WrappedFormatBreakdown,
    val scaleHeadline: String,
    val scaleComparison: String,
    val topGenres: List<WrappedGenre>,
    val genreInsight: String,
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
    val eraStats: WrappedEraStats?,
    val paceStats: WrappedPaceStats?,
    val loyaltyStats: WrappedLoyaltyStats?,
    val archetype: WrappedArchetype,
    val isDemo: Boolean = false,
) {
    val hasMonthlyChart: Boolean
        get() = scope == WrappedScope.Year2026 && monthlyCounts.count { it > 0 } >= 2
}

private val YEAR_MONTH_REGEX = Regex("""^\s*(\d{4})-(\d{2})""")
private val A365_SPACE_DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

/** Parses `yyyy-MM` prefix from ISO timestamps such as `2026-11-24T19:10:00Z` or `2026-11-24 19:10:00`. */
internal fun parseYearMonth(iso: String?): Pair<Int, Int>? {
    if (iso.isNullOrBlank()) return null
    val match = YEAR_MONTH_REGEX.find(iso) ?: return null
    val year = match.groupValues[1].toIntOrNull() ?: return null
    val month = match.groupValues[2].toIntOrNull() ?: return null
    if (month !in 1..12) return null
    return year to month
}

internal fun parseDateTime(iso: String?, zoneId: ZoneId = ZoneId.systemDefault()): ZonedDateTime? {
    val raw = iso?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    runCatching { return OffsetDateTime.parse(raw).atZoneSameInstant(zoneId) }
    runCatching { return ZonedDateTime.parse(raw).withZoneSameInstant(zoneId) }
    runCatching { return LocalDateTime.parse(raw).atZone(zoneId) }
    runCatching { return LocalDateTime.parse(raw, A365_SPACE_DT).atZone(zoneId) }
    runCatching { return LocalDate.parse(raw.take(10)).atTime(18, 0).atZone(zoneId) }
    return null
}

internal fun minutesPerEpisode(type: String?): Int = when (type?.lowercase()) {
    "movie" -> 95
    "music" -> 4
    "ova", "special", "tv_special" -> 26
    "ona" -> 20
    else -> 24
}

private fun formatKindLabel(preferredKind: String): String = when (preferredKind) {
    TranslationKind.SubRu.name -> "Русские субтитры"
    TranslationKind.Raw.name -> "Оригинал (RAW)"
    TranslationKind.VoiceEn.name -> "Английская озвучка"
    TranslationKind.SubEn.name -> "Английские субтитры"
    else -> "Русская озвучка"
}

private fun studioNameFromPick(pickKey: String): String? {
    val raw = pickKey.substringAfter('|', "").trim()
    return raw.takeIf { it.isNotEmpty() }?.replaceFirstChar { it.uppercase() }
}

private fun pluralRu(n: Int, one: String, few: String, many: String): String {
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

private fun collectActivityTimestamps(
    titles: List<ListedTitle>,
    history: List<WatchEntry>,
    zoneId: ZoneId,
): List<ZonedDateTime> {
    val out = ArrayList<ZonedDateTime>()
    history.forEach { e ->
        if (e.updatedAt > 0L) {
            out += Instant.ofEpochMilli(e.updatedAt).atZone(zoneId)
        }
    }
    titles.forEach { item ->
        val dt = parseDateTime(item.entry.endedAt, zoneId)
            ?: parseDateTime(item.entry.updatedAt, zoneId)
            ?: parseDateTime(item.entry.startedAt, zoneId)
        if (dt != null) out += dt
    }
    return out
}

private fun detectTimeOfDay(
    titles: List<ListedTitle>,
    history: List<WatchEntry>,
    zoneId: ZoneId,
): WrappedTimeOfDay? {
    // Prefer local WatchEntry timestamps when available; fall back or enrich with Anime 365 entry timestamps.
    val historyTimes = history.filter { it.updatedAt > 0L }.map { Instant.ofEpochMilli(it.updatedAt).atZone(zoneId) }
    val allTimes = if (historyTimes.size >= 3) historyTimes else collectActivityTimestamps(titles, history, zoneId)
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
        0 -> WrappedTimeOfDay("Ночной зритель", "С 22:00 до 04:00 — $share% всех отметок и серий")
        1 -> WrappedTimeOfDay("Вечерний уют", "Главное время с 17:00 до 22:00 ($share% активности)")
        2 -> WrappedTimeOfDay("Дневной ритм", "Основной просмотр днём с 11:00 до 17:00 ($share%)")
        else -> WrappedTimeOfDay("Утренний старт", "Запускаешь серии с 05:00 до 11:00 ($share%)")
    }
}

private fun detectDayOfWeek(
    titles: List<ListedTitle>,
    history: List<WatchEntry>,
    zoneId: ZoneId,
): WrappedDayOfWeek? {
    val allTimes = collectActivityTimestamps(titles, history, zoneId)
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
    val weekendHits = counts[4] + counts[5] + counts[6]
    val caption = when {
        day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY ->
            "Выходные созданы для аниме-марафонов без будильника"
        day == DayOfWeek.FRIDAY ->
            "Идеальное завершение рабочей недели за любимым аниме"
        weekendHits * 2 >= counts.sum() ->
            "Пик пришёлся на $label, но к выходным ты стабильно набираешь обороты"
        else ->
            "Самый активный аниме-день в твоём календаре"
    }
    return WrappedDayOfWeek(label, caption)
}

private fun buildScaleCopy(
    episodesCount: Int,
    estimatedMinutes: Int,
    completedCount: Int,
    carriedOverCount: Int,
    scope: WrappedScope,
): Pair<String, String> {
    val hours = estimatedMinutes / 60
    val period = if (scope == WrappedScope.Year2026) "за 2026 год" else "в коллекции"
    val headline = when {
        hours >= 300 -> "Кинематографический размах $period"
        hours >= 140 -> "Полный год больших историй и финалов"
        hours >= 60 -> "Уверенный ритм без лишней спешки"
        hours >= 18 -> "Уютные вечера, сложившиеся в сезоны"
        else -> "Тёплое начало большой аниме-истории"
    }
    val moviesEquiv = (estimatedMinutes / 120).coerceAtLeast(1)
    val baseComp = when {
        hours >= 200 -> "Это как пересмотреть «Властелина колец» больше ${hours / 11} раз подряд"
        hours >= 80 -> "Столько же длится около $moviesEquiv полнометражных фильмов в кинотеатре"
        hours >= 20 -> "Около $hours ${pluralRu(hours, "часа", "часов", "часов")} в историях, к которым хочется возвращаться"
        else -> "$episodesCount ${pluralRu(episodesCount, "серия", "серии", "серий")} и $completedCount ${pluralRu(completedCount, "завершённый финал", "завершённых финала", "завершённых финалов")}"
    }
    val suffix = if (carriedOverCount > 0) {
        " · ещё $carriedOverCount ${pluralRu(carriedOverCount, "долгострой", "долгостроя", "долгостроев")} тянутся с прошлых лет"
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
        else -> "$tensCount десяток — когда история попадает в сердце, оценок не жалеешь"
    }

    val pairs = source.mapNotNull { t ->
        val us = t.entry.score?.takeIf { it in 1..10 } ?: return@mapNotNull null
        val ws = t.series?.score?.takeIf { it > 0.0 } ?: return@mapNotNull null
        Triple(t, us, ws)
    }
    if (pairs.isEmpty()) {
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

private fun seasonTitleRu(season: String?): String? = when (season?.lowercase()) {
    "winter" -> "Зима"
    "spring" -> "Весна"
    "summer" -> "Лето"
    "fall", "autumn" -> "Осень"
    else -> null
}

private fun buildEraStats(
    source: List<ListedTitle>,
    scope: WrappedScope,
    targetYear: Int,
): WrappedEraStats? {
    val withYear = source.filter { (it.series?.year ?: 0) > 1960 }
    if (withYear.isEmpty()) return null

    val meanYear = withYear.map { it.series!!.year }.average().roundToInt()
    val oldest = withYear.minByOrNull { it.series!!.year }
    val newest = withYear.maxByOrNull { it.series!!.year }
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
            .filter { it.series?.year == targetYear && seasonTitleRu(it.series.season) != null }
            .groupBy { it.series!!.season!!.lowercase() }
            .entries
            .maxWithOrNull(compareBy<Map.Entry<String, List<ListedTitle>>> { it.value.size }.thenBy { it.value.mapNotNull { t -> t.entry.score }.averageOrZero() })
            ?.let { (key, group) ->
                val lbl = "${seasonTitleRu(key)} $targetYear"
                val avg = group.mapNotNull { it.entry.score?.takeIf { s -> s in 1..10 } }.takeIf { it.isNotEmpty() }?.average()
                val cap = if (avg != null) "$lbl подарила ${group.size} ${pluralRu(group.size, "тайтл", "тайтла", "тайтлов")} со средней ${formatNumRu(avg)}"
                else "$lbl стала самым плотным сезоном новинок ($targetYear)"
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

private fun buildPaceStats(
    source: List<ListedTitle>,
    zoneId: ZoneId,
): WrappedPaceStats? {
    val intervals = source.mapNotNull { item ->
        val start = parseDateTime(item.entry.startedAt, zoneId)?.toLocalDate() ?: return@mapNotNull null
        val end = parseDateTime(item.entry.endedAt, zoneId)?.toLocalDate() ?: return@mapNotNull null
        if (end.isBefore(start)) return@mapNotNull null
        val days = (ChronoUnit.DAYS.between(start, end).toInt() + 1).coerceAtLeast(1)
        val watched = effectiveWatchedFor(item)
        Triple(item, watched, days)
    }
    if (intervals.isEmpty()) return null

    val fastest = intervals
        .filter { (_, w, d) -> w >= 6 && d <= 14 }
        .maxWithOrNull(compareBy<Triple<ListedTitle, Int, Int>> { it.second.toFloat() / it.third }.thenBy { it.second })
        ?.let { (t, w, d) ->
            val cap = when {
                d == 1 -> "$w ${pluralRu(w, "серия", "серии", "серий")} за один присест — оторваться было невозможно"
                else -> "$w ${pluralRu(w, "серия", "серии", "серий")} всего за $d ${pluralRu(d, "день", "дня", "дней")}"
            }
            WrappedPaceItem(
                title = t.series?.title ?: t.entry.title,
                posterUrl = t.series?.posterUrl ?: t.series?.posterUrlSmall ?: t.entry.posterUrl,
                watched = w,
                days = d,
                caption = cap,
            )
        }

    val longest = intervals
        .filter { (_, _, d) -> d >= 21 }
        .maxByOrNull { it.third }
        ?.let { (t, w, d) ->
            val cap = "Путь длиной в $d ${pluralRu(d, "день", "дня", "дней")} — и всё-таки дошёл до финальных титров"
            WrappedPaceItem(
                title = t.series?.title ?: t.entry.title,
                posterUrl = t.series?.posterUrl ?: t.series?.posterUrlSmall ?: t.entry.posterUrl,
                watched = w,
                days = d,
                caption = cap,
            )
        }

    if (fastest == null && longest == null) return null
    return WrappedPaceStats(fastestBinge = fastest, longestJourney = longest)
}

private fun buildLoyaltyStats(all: List<ListedTitle>): WrappedLoyaltyStats? {
    val completed = all.count { it.status == ListStatus.Completed }
    val dropped = all.count { it.status == ListStatus.Dropped }
    val onHold = all.count { it.status == ListStatus.OnHold }
    val decided = completed + dropped
    val loyaltyPercent = if (decided >= 3) (completed * 100 / decided).coerceIn(0, 100) else null

    val (loyaltyTitle, loyaltyCaption) = when {
        loyaltyPercent == null -> "Финалы в процессе" to "Твои главные развязки и оценки ещё впереди"
        loyaltyPercent >= 92 -> "До конца с каждой историей" to "$loyaltyPercent% начатых тайтлов ты доводишь до финала · брошено лишь $dropped"
        loyaltyPercent >= 75 -> "Уверенная верность сюжету" to "$loyaltyPercent% досмотрены до титров · время на паузе и дропах не тратишь ($dropped)"
        loyaltyPercent >= 50 -> "Честный отбор" to "Досматриваешь $loyaltyPercent%, но без сожалений закрываешь то, что не зацепило ($dropped)"
        else -> "Безжалостный фильтр" to "Даёшь шанс многим, но до финала доходят только избранные ($loyaltyPercent%)"
    }.let { (t, c) ->
        if (onHold >= 5 && loyaltyPercent != null) t to "$c · ещё $onHold ждут своего момента в «Отложено»" else t to c
    }

    val planned = all.filter { it.status == ListStatus.Planned }
    if (loyaltyPercent == null && planned.isEmpty()) return null

    val plannedHours = (planned.sumOf { t ->
        val eps = (t.total ?: 12).coerceIn(1, 24)
        eps * minutesPerEpisode(t.series?.type)
    } / 60).coerceAtLeast(if (planned.isNotEmpty()) 1 else 0)

    val plannedCaption = when {
        planned.isEmpty() -> "Список планов чист — полный простор для открытий 2027 года"
        planned.size <= 5 -> "Аккуратный задел на январь: ${planned.size} ${pluralRu(planned.size, "тайтл", "тайтла", "тайтлов")} (~$plannedHours ч)"
        planned.size <= 20 -> "В очереди ждёт ${planned.size} ${pluralRu(planned.size, "история", "истории", "историй")} — хватит примерно на $plannedHours часов"
        else -> "Целый сугроб планов: ${planned.size} тайтлов на ~$plannedHours часов вперёд"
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
    episodesCount: Int,
    worldComparison: WrappedWorldComparison?,
    eraStats: WrappedEraStats?,
    loyaltyStats: WrappedLoyaltyStats?,
    timeOfDay: WrappedTimeOfDay?,
    topGenres: List<WrappedGenre>,
    rewatchesCount: Int,
): WrappedArchetype {
    val active = titles.filter { it.entry.watched > 0 || it.status == ListStatus.Completed }
    val movieShare = if (active.isNotEmpty()) active.count { it.series?.isMovie == true }.toFloat() / active.size else 0f
    val ongoingCount = titles.count { it.airing && it.status == ListStatus.Watching }
    val topGenre = topGenres.firstOrNull()?.name.orEmpty().lowercase()

    return when {
        rewatchesCount >= 3 -> WrappedArchetype(
            title = "Хранитель классики",
            tagline = "Не боишься пересматривать любимые миры снова и снова ($rewatchesCount повтор.)",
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
        eraStats != null && eraStats.fresh2026Percent >= 65 -> WrappedArchetype(
            title = "Пульс 2026 года",
            tagline = "Живёшь исключительно свежими премьерами этого года",
            badge = "НОВИНКИ",
        )
        timeOfDay?.title == "Ночной зритель" -> WrappedArchetype(
            title = "Полуночный отаку",
            tagline = "«Ещё одна серия перед сном» стабильно превращается в целый сезон",
            badge = "НОЧНАЯ СМЕНА",
        )
        loyaltyStats?.loyaltyPercent != null && loyaltyStats.loyaltyPercent >= 93 && titles.size >= 8 -> WrappedArchetype(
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

fun computeWrappedReport(
    profileName: String,
    avatarUrl: String?,
    lists: ListsState,
    history: List<WatchEntry>,
    favouriteStudios: List<Pair<String, String>>,
    picks: Map<String, String>,
    preferredKind: String,
    targetYear: Int = 2026,
    scopeChoice: WrappedScopeChoice = WrappedScopeChoice.Auto,
    zoneId: ZoneId = ZoneId.systemDefault(),
): WrappedReport {
    val all = lists.titles.values.toList()
    val year2026 = all.filter { item ->
        val e = item.entry
        val dates = listOf(e.endedAt, e.startedAt, e.updatedAt).mapNotNull(::parseYearMonth)
        dates.any { it.first == targetYear } &&
            (e.watched > 0 || e.status == ListStatus.Completed || e.status == ListStatus.Watching)
    }
    val allActive = all.filter {
        it.entry.watched > 0 || it.status == ListStatus.Completed || it.status == ListStatus.Watching
    }.ifEmpty { all }

    val scope = when (scopeChoice) {
        WrappedScopeChoice.Year2026 -> if (year2026.isNotEmpty()) WrappedScope.Year2026 else WrappedScope.AllTime
        WrappedScopeChoice.AllTime -> WrappedScope.AllTime
        WrappedScopeChoice.Auto -> if (year2026.size >= 3) WrappedScope.Year2026 else WrappedScope.AllTime
    }
    val canToggleScope = year2026.isNotEmpty() && allActive.size > year2026.size
    val source = if (scope == WrappedScope.Year2026) year2026 else allActive

    val completedCount = source.count { it.status == ListStatus.Completed }
    val carriedOverCount = source.count { isCarriedOverLongRunner(it, scope, targetYear) }
    val regularSource = source.filterNot { isCarriedOverLongRunner(it, scope, targetYear) }

    val episodesCount = regularSource.sumOf(::effectiveWatchedFor)
    val estimatedMinutes = regularSource.sumOf { t ->
        effectiveWatchedFor(t) * minutesPerEpisode(t.series?.type)
    }
    val rewatchesCount = source.sumOf { it.entry.rewatches.coerceAtLeast(0) }

    val scores = source.mapNotNull { it.entry.score?.takeIf { s -> s in 1..10 } }
    val meanScore = if (scores.isEmpty()) null else scores.average()

    val mappedTitles = source.map { t ->
        val s = t.series
        val userScore = t.entry.score?.takeIf { sc -> sc in 1..10 }
        val watched = effectiveWatchedFor(t)
        val caption = when {
            userScore == 10 && t.entry.rewatches > 0 -> "Твоя безоговорочная 10/10 и пересмотр — главный хит года"
            userScore == 10 -> "Безоговорочная десятка — лучший тайтл в твоём личном рейтинге"
            userScore != null && userScore >= 9 -> "Высокая оценка $userScore/10 и $watched ${pluralRu(watched, "серия", "серии", "серий")} на одном дыхании"
            watched > 0 -> "$watched ${pluralRu(watched, "серия", "серии", "серий")} — самая сильная история этого периода"
            else -> "Главный выбор в твоей коллекции Anime 365"
        }
        WrappedTitle(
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
        )
    }

    val topTitles = mappedTitles
        .sortedWith(
            compareByDescending<WrappedTitle> { it.score ?: 0 }
                .thenByDescending { it.watched + it.rewatches * 12 }
                .thenByDescending { it.malScore ?: 0.0 }
                .thenBy { it.title.lowercase() }
        )
        .take(5)

    val quizOptions = if (topTitles.size >= 3) {
        val trio = listOf(topTitles[0], topTitles[1], topTitles[2])
        val shift = abs(profileName.hashCode() + source.size) % 3
        listOf(trio[shift], trio[(shift + 1) % 3], trio[(shift + 2) % 3])
    } else emptyList()

    val marathonTitle = mappedTitles
        .filter { (it.watched > 0 || it.rewatches > 0) && !isCarriedOverLongRunner(source.first { s -> s.entry.seriesId == it.id }, scope, targetYear) }
        .maxWithOrNull(
            compareBy<WrappedTitle> { it.watched + it.rewatches * 12 }
                .thenBy { it.score ?: 0 }
        )

    val tvCount = source.count { val tp = it.series?.type?.lowercase(); tp == null || tp == "tv" || tp == "ona" }
    val movieCount = source.count { it.series?.type?.lowercase() == "movie" }
    val otherCount = (source.size - tvCount - movieCount).coerceAtLeast(0)
    val formatBreakdown = WrappedFormatBreakdown(tvCount, movieCount, otherCount)
    val (scaleHeadline, scaleComparison) = buildScaleCopy(episodesCount, estimatedMinutes, completedCount, carriedOverCount, scope)

    val genreCounts = HashMap<String, Int>()
    source.forEach { t ->
        t.series?.genres.orEmpty()
            .mapNotNull { it.title.trim().takeIf(String::isNotEmpty) }
            .distinct()
            .forEach { name -> genreCounts[name] = (genreCounts[name] ?: 0) + 1 }
    }
    val genreTotal = genreCounts.values.sum().coerceAtLeast(1)
    val topGenres = genreCounts.entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
        .take(4)
        .map { (name, count) -> WrappedGenre(name, count, count.toFloat() / genreTotal) }

    val topG = topGenres.firstOrNull()
    val genreInsight = when {
        topG == null -> "Твоя коллекция охватывает самые разные жанры без рамок"
        topG.share >= 0.34f -> "«${topG.name}» — твоя главная вселенная (${(topG.share * 100).roundToInt()}% от всех тегов)"
        topGenres.size >= 2 -> "В основе — «${topG.name}» и «${topGenres[1].name}», идеальный тандем"
        else -> "Разносторонний вкус с фокусом на «${topG.name}»"
    }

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

    val topPick = picks.values
        .mapNotNull { raw ->
            val studioPart = raw.substringAfter('|', "").trim()
            if (studioPart.isEmpty()) null else raw.trim().lowercase() to raw.trim()
        }
        .groupingBy { it.first }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key

    val favFirst = favouriteStudios.firstOrNull { it.second.isNotBlank() }
    val (favoriteStudio, rawStudioKindPrefix) = when {
        topPick != null -> {
            val studioPart = topPick.substringAfter('|', "").trim()
            val name = prettyByKey[topPick]
                ?: prettyByName[studioPart]
                ?: studioNameFromPick(topPick)
            val kindPrefix = topPick.substringBefore('|', "")
            name to kindPrefix
        }
        favFirst != null -> {
            favFirst.second.trim() to favFirst.first.substringBefore('|', "").trim().lowercase()
        }
        else -> null to preferredKind.trim().lowercase()
    }

    val favoriteStudioKind = when {
        rawStudioKindPrefix.startsWith("sub") -> WrappedStudioKind.Subtitles
        rawStudioKindPrefix == "raw" -> WrappedStudioKind.Raw
        else -> WrappedStudioKind.Voice
    }

    val prefLabel = formatKindLabel(preferredKind)
    val (rhythmOverline, favoriteStudioHeader, studioCaption) = when (favoriteStudioKind) {
        WrappedStudioKind.Subtitles -> Triple(
            "ПЕРЕВОД И РИТМ",
            if (favoriteStudio != null) "Любимые субтитры" else "Основной формат",
            if (favoriteStudio != null) {
                "Перевод и субтитры, с которыми чаще всего проходили серии этого года"
            } else {
                "Предпочитаешь смотреть в оригинале с субтитрами"
            },
        )
        WrappedStudioKind.Raw -> Triple(
            "ОРИГИНАЛ И РИТМ",
            if (favoriteStudio != null) "Любимый релиз (RAW)" else "Основной формат",
            if (favoriteStudio != null) {
                "Чистый оригинал без перевода — максимальное погружение"
            } else {
                "Смотришь в оригинале без перевода"
            },
        )
        WrappedStudioKind.Voice -> Triple(
            "ОЗВУЧКА И РИТМ",
            if (favoriteStudio != null) "Любимая студия озвучки" else "Основной формат",
            if (favoriteStudio != null) {
                "Голоса и интонации, с которыми чаще всего звучали серии этого года"
            } else {
                "Ставишь на $prefLabel в качестве основного выбора"
            },
        )
    }

    val peakTimeOfDay = detectTimeOfDay(source, history, zoneId)
    val peakDayOfWeek = detectDayOfWeek(source, history, zoneId)

    val monthly = IntArray(12)
    if (scope == WrappedScope.Year2026) {
        year2026.forEach { item ->
            val ym = parseYearMonth(item.entry.endedAt)
                ?: parseYearMonth(item.entry.updatedAt)
                ?: parseYearMonth(item.entry.startedAt)
            if (ym != null && ym.first == targetYear) {
                monthly[ym.second - 1]++
            }
        }
    }
    val monthPeakIdx = monthly.indices.maxByOrNull { monthly[it] } ?: 11
    val peakCount = monthly[monthPeakIdx]
    val monthlyCaption = when {
        peakCount >= 6 -> "Настоящий всплеск просмотра — сразу $peakCount тайтлов в одном месяце!"
        peakCount >= 3 -> "Самый насыщенный отрезок твоего аниме-календаря"
        else -> "Ровный и спокойный темп на протяжении всего года"
    }

    val worldComparison = buildWorldComparison(source)
    val eraStats = buildEraStats(source, scope, targetYear)
    val paceStats = buildPaceStats(source, zoneId)
    val loyaltyStats = buildLoyaltyStats(all)

    val archetype = pickArchetype(
        titles = source,
        episodesCount = episodesCount,
        worldComparison = worldComparison,
        eraStats = eraStats,
        loyaltyStats = loyaltyStats,
        timeOfDay = peakTimeOfDay,
        topGenres = topGenres,
        rewatchesCount = rewatchesCount,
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
        rewatchesCount = rewatchesCount,
        meanScore = meanScore,
        ratedCount = scores.size,
        topTitles = topTitles,
        quizOptions = quizOptions,
        marathonTitle = marathonTitle,
        formatBreakdown = formatBreakdown,
        scaleHeadline = scaleHeadline,
        scaleComparison = scaleComparison,
        topGenres = topGenres,
        genreInsight = genreInsight,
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
        eraStats = eraStats,
        paceStats = paceStats,
        loyaltyStats = loyaltyStats,
        archetype = archetype,
        isDemo = false,
    )
}

fun demoWrappedReport(profileName: String, avatarUrl: String?): WrappedReport {
    val top = listOf(
        WrappedTitle(1, "Провожающая в последний путь Фрирен", null, 28, 10, 1, 9.3, 2024, "fall", "tv", "Твоя безоговорочная 10/10 и пересмотр — главный хит года"),
        WrappedTitle(2, "Врата Штейна", null, 24, 10, 0, 9.1, 2011, "spring", "tv"),
        WrappedTitle(3, "Re:Zero. Жизнь с нуля в альтернативном мире", null, 25, 9, 0, 8.7, 2024, "fall", "tv"),
        WrappedTitle(4, "Монолог фармацевта", null, 24, 9, 0, 8.9, 2025, "winter", "tv"),
        WrappedTitle(5, "Даже у студсовета есть косяки!", null, 13, 8, 0, 7.1, 2010, "summer", "tv"),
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
        rewatchesCount = 2,
        meanScore = 8.74,
        ratedCount = 21,
        topTitles = top,
        quizOptions = listOf(top[1], top[0], top[2]),
        marathonTitle = top[0],
        formatBreakdown = WrappedFormatBreakdown(tvCount = 23, movieCount = 3, otherCount = 2),
        scaleHeadline = "Полноценный год больших историй и финалов",
        scaleComparison = "Столько же длится около 68 полнометражных фильмов в кинотеатре",
        topGenres = listOf(
            WrappedGenre("Фэнтези", 12, 0.36f),
            WrappedGenre("Приключения", 9, 0.27f),
            WrappedGenre("Драма", 7, 0.21f),
            WrappedGenre("Экшен", 5, 0.16f),
        ),
        genreInsight = "«Фэнтези» — твоя главная вселенная (36% от всех тегов)",
        favoriteStudio = "AniLibria",
        favoriteStudioKind = WrappedStudioKind.Voice,
        favoriteStudioHeader = "Любимая студия озвучки",
        rhythmOverline = "ОЗВУЧКА И РИТМ",
        preferredFormatLabel = "Русская озвучка",
        studioCaption = "Голос и интонация, с которыми чаще всего звучали серии этого года",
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
            hiddenGem = WrappedOpinion("Даже у студсовета есть косяки!", null, 9, 7.1, 1.9, "Твоя оценка 9 против мировых 7,1 — разглядел алмаз там, где другие прошли мимо"),
            unpopularDrop = null,
        ),
        eraStats = WrappedEraStats(
            meanYear = 2019,
            minYear = 2009,
            maxYear = 2026,
            oldestTitle = "Стальной алхимик: Братство",
            newestTitle = "Магическая битва 3",
            fresh2026Count = 11,
            fresh2026Percent = 39,
            eraTitle = "Золотое десятилетие",
            eraCaption = "Опираешься на хиты прошлых лет и точечно добавляешь новинки (2019 ср.)",
            bestSeason2026 = WrappedSeasonPeak("fall", "Осень 2026", 5, 8.9, "Осень 2026 подарила 5 тайтлов со средней 8,9"),
        ),
        paceStats = WrappedPaceStats(
            fastestBinge = WrappedPaceItem("Врата Штейна", null, 24, 2, "24 серии всего за 2 дня — оторваться было невозможно"),
            longestJourney = WrappedPaceItem("Провожающая в последний путь Фрирен", null, 28, 64, "Путь длиной в 64 дня — и всё-таки дошёл до финальных титров"),
        ),
        loyaltyStats = WrappedLoyaltyStats(
            loyaltyPercent = 90,
            loyaltyTitle = "Уверенная верность сюжету",
            loyaltyCaption = "90% начатых тайтлов досмотрены до титров · брошено лишь 2",
            plannedCount = 18,
            plannedHours = 86,
            plannedCaption = "В очереди ждёт 18 историй — хватит примерно на 86 часов",
            plannedCandidates = listOf(
                WrappedTitle(101, "Стальной алхимик: Братство", null, 64, null, 0, 9.1, 2009, "spring", "tv"),
                WrappedTitle(102, "Твоё имя", null, 1, null, 0, 8.9, 2016, "summer", "movie"),
                WrappedTitle(103, "Атака титанов: Финал", null, 28, null, 0, 8.8, 2023, "fall", "tv"),
            ),
        ),
        archetype = WrappedArchetype(
            title = "Щедрый ценитель",
            tagline = "Умеешь находить тайтлы, которые попадают точно в сердце",
            badge = "ЦЕНИТЕЛЬ",
        ),
        isDemo = true,
    )
}
