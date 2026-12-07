package app.neifur.seasonal

import app.neifur.data.WatchEntry
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.a365.ListsState
import app.neifur.data.a365.TranslationKind
import java.time.Instant
import java.time.ZoneId

enum class WrappedScope { Year2026, AllTime }

data class WrappedTitle(
    val id: Long,
    val title: String,
    val posterUrl: String?,
    val watched: Int,
    val score: Int?,
    val rewatches: Int,
    val malScore: Double?,
)

data class WrappedGenre(
    val name: String,
    val count: Int,
    val share: Float,
)

data class WrappedArchetype(
    val title: String,
    val tagline: String,
)

data class WrappedTimeOfDay(
    val title: String,
    val subtitle: String,
)

data class WrappedReport(
    val profileName: String,
    val avatarUrl: String?,
    val scope: WrappedScope,
    val targetYear: Int,
    val titlesCount: Int,
    val completedCount: Int,
    val episodesCount: Int,
    val estimatedMinutes: Int,
    val rewatchesCount: Int,
    val meanScore: Double?,
    val ratedCount: Int,
    val topTitles: List<WrappedTitle>,
    val marathonTitle: WrappedTitle?,
    val topGenres: List<WrappedGenre>,
    val favoriteStudio: String?,
    val preferredFormatLabel: String,
    val peakTimeOfDay: WrappedTimeOfDay?,
    val monthlyCounts: List<Int>,
    val archetype: WrappedArchetype,
    val isDemo: Boolean = false,
) {
    val hasMonthlyChart: Boolean
        get() = scope == WrappedScope.Year2026 && monthlyCounts.count { it > 0 } >= 2
}

private val YEAR_MONTH_REGEX = Regex("""^\s*(\d{4})-(\d{2})""")

/** Parses `yyyy-MM` prefix from ISO timestamps such as `2026-11-24T19:10:00Z` or `2026-11-24 19:10:00`. */
internal fun parseYearMonth(iso: String?): Pair<Int, Int>? {
    if (iso.isNullOrBlank()) return null
    val match = YEAR_MONTH_REGEX.find(iso) ?: return null
    val year = match.groupValues[1].toIntOrNull() ?: return null
    val month = match.groupValues[2].toIntOrNull() ?: return null
    if (month !in 1..12) return null
    return year to month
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

private fun detectTimeOfDay(
    history: List<WatchEntry>,
    zoneId: ZoneId,
): WrappedTimeOfDay? {
    val valid = history.filter { it.updatedAt > 0L }
    if (valid.size < 3) return null
    val buckets = IntArray(4) // 0=night(22..4), 1=evening(17..21), 2=day(11..16), 3=morning(5..10)
    valid.forEach { entry ->
        val hour = Instant.ofEpochMilli(entry.updatedAt).atZone(zoneId).hour
        when (hour) {
            in 22..23, in 0..4 -> buckets[0]++
            in 17..21 -> buckets[1]++
            in 11..16 -> buckets[2]++
            else -> buckets[3]++
        }
    }
    val best = buckets.indices.maxByOrNull { buckets[it] } ?: return null
    if (buckets[best] == 0) return null
    return when (best) {
        0 -> WrappedTimeOfDay("Ночной зритель", "Пик просмотров с 22:00 до 04:00")
        1 -> WrappedTimeOfDay("Вечерний уют", "Чаще всего серии включаются с 17:00 до 22:00")
        2 -> WrappedTimeOfDay("Дневной ритм", "Основной просмотр днём с 11:00 до 17:00")
        else -> WrappedTimeOfDay("Ранний старт", "Утренние серии с 05:00 до 11:00")
    }
}

private fun pickArchetype(
    titles: List<ListedTitle>,
    episodesCount: Int,
    meanScore: Double?,
    ratedCount: Int,
    timeOfDay: WrappedTimeOfDay?,
    topGenres: List<WrappedGenre>,
): WrappedArchetype {
    val active = titles.filter { it.entry.watched > 0 || it.status == ListStatus.Completed }
    val movieShare = if (active.isNotEmpty()) active.count { it.series?.isMovie == true }.toFloat() / active.size else 0f
    val ongoingCount = titles.count { it.airing && it.status == ListStatus.Watching }
    val topGenre = topGenres.firstOrNull()?.name.orEmpty().lowercase()

    return when {
        movieShare >= 0.45f && active.size >= 3 -> WrappedArchetype(
            title = "Мастер кинозала",
            tagline = "Цельные истории и полнометражные картины на одном дыхании",
        )
        ratedCount >= 4 && meanScore != null && meanScore <= 6.8 -> WrappedArchetype(
            title = "Строгий критик",
            tagline = "Высокую оценку от тебя ещё нужно заслужить",
        )
        ratedCount >= 4 && meanScore != null && meanScore >= 8.7 -> WrappedArchetype(
            title = "Щедрый ценитель",
            tagline = "Умеешь находить тайтлы, которые попадают точно в сердце",
        )
        ongoingCount >= 4 && ongoingCount * 2 >= titles.size -> WrappedArchetype(
            title = "Охотник за онгоингами",
            tagline = "Всегда в первом ряду на выходе свежих серий сезона",
        )
        timeOfDay?.title == "Ночной зритель" -> WrappedArchetype(
            title = "Полуночный отаку",
            tagline = "«Ещё одна серия перед сном» превращается в целый сезон",
        )
        topGenre.contains("романт") || topGenre.contains("повседнев") -> WrappedArchetype(
            title = "Хранитель тёплых историй",
            tagline = "Ценишь атмосферу, чувства и живых персонажей",
        )
        episodesCount >= 180 -> WrappedArchetype(
            title = "Марафонец",
            tagline = "Огромные арки и длинные сезоны проходятся без пауз",
        )
        else -> WrappedArchetype(
            title = "Коллекционер историй",
            tagline = "Уверенный баланс между хитами, новинками и классикой",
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
    zoneId: ZoneId = ZoneId.systemDefault(),
): WrappedReport {
    val all = lists.titles.values.toList()
    val year2026 = all.filter { item ->
        val e = item.entry
        val dates = listOf(e.endedAt, e.startedAt, e.updatedAt).mapNotNull(::parseYearMonth)
        dates.any { it.first == targetYear } &&
            (e.watched > 0 || e.status == ListStatus.Completed || e.status == ListStatus.Watching)
    }

    val useYearScope = year2026.size >= 3
    val scope = if (useYearScope) WrappedScope.Year2026 else WrappedScope.AllTime
    val source = if (useYearScope) {
        year2026
    } else {
        all.filter { it.entry.watched > 0 || it.status == ListStatus.Completed || it.status == ListStatus.Watching }
            .ifEmpty { all }
    }

    val completedCount = source.count { it.status == ListStatus.Completed }
    val episodesCount = source.sumOf { t ->
        val w = t.entry.watched.coerceAtLeast(0)
        if (w == 0 && t.status == ListStatus.Completed) (t.total ?: 1).coerceAtLeast(1) else w
    }
    val estimatedMinutes = source.sumOf { t ->
        val w = t.entry.watched.coerceAtLeast(0).let {
            if (it == 0 && t.status == ListStatus.Completed) (t.total ?: 1).coerceAtLeast(1) else it
        }
        if (t.series?.isMovie == true) w * 95 else w * 24
    }
    val rewatchesCount = source.sumOf { it.entry.rewatches.coerceAtLeast(0) }

    val scores = source.mapNotNull { it.entry.score?.takeIf { s -> s in 1..10 } }
    val meanScore = if (scores.isEmpty()) null else scores.average()

    val mappedTitles = source.map { t ->
        val s = t.series
        WrappedTitle(
            id = t.entry.seriesId,
            title = s?.title ?: t.entry.title,
            posterUrl = s?.posterUrl ?: s?.posterUrlSmall ?: t.entry.posterUrl,
            watched = t.entry.watched.coerceAtLeast(0),
            score = t.entry.score?.takeIf { sc -> sc in 1..10 },
            rewatches = t.entry.rewatches.coerceAtLeast(0),
            malScore = s?.score,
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

    val marathonTitle = mappedTitles
        .filter { it.watched > 0 || it.rewatches > 0 }
        .maxWithOrNull(
            compareBy<WrappedTitle> { it.watched + it.rewatches * 12 }
                .thenBy { it.score ?: 0 }
        )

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

    val favoriteStudio = favouriteStudios.firstOrNull()?.second?.takeIf { it.isNotBlank() }
        ?: picks.values
            .mapNotNull(::studioNameFromPick)
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key

    val peakTimeOfDay = detectTimeOfDay(history, zoneId)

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

    val archetype = pickArchetype(
        titles = source,
        episodesCount = episodesCount,
        meanScore = meanScore,
        ratedCount = scores.size,
        timeOfDay = peakTimeOfDay,
        topGenres = topGenres,
    )

    return WrappedReport(
        profileName = profileName.ifBlank { "Зритель" },
        avatarUrl = avatarUrl,
        scope = scope,
        targetYear = targetYear,
        titlesCount = source.size,
        completedCount = completedCount,
        episodesCount = episodesCount,
        estimatedMinutes = estimatedMinutes,
        rewatchesCount = rewatchesCount,
        meanScore = meanScore,
        ratedCount = scores.size,
        topTitles = topTitles,
        marathonTitle = marathonTitle,
        topGenres = topGenres,
        favoriteStudio = favoriteStudio,
        preferredFormatLabel = formatKindLabel(preferredKind),
        peakTimeOfDay = peakTimeOfDay,
        monthlyCounts = monthly.toList(),
        archetype = archetype,
        isDemo = false,
    )
}

fun demoWrappedReport(profileName: String, avatarUrl: String?): WrappedReport = WrappedReport(
    profileName = profileName.ifBlank { "Nikodim Kovidov" },
    avatarUrl = avatarUrl,
    scope = WrappedScope.Year2026,
    targetYear = 2026,
    titlesCount = 28,
    completedCount = 19,
    episodesCount = 342,
    estimatedMinutes = 342 * 24,
    rewatchesCount = 2,
    meanScore = 8.74,
    ratedCount = 21,
    topTitles = listOf(
        WrappedTitle(1, "Провожающая в последний путь Фрирен", null, 28, 10, 1, 9.3),
        WrappedTitle(2, "Врата Штейна", null, 24, 10, 0, 9.1),
        WrappedTitle(3, "Re:Zero. Жизнь с нуля в альтернативном мире", null, 25, 9, 0, 8.7),
        WrappedTitle(4, "Монолог фармацевта", null, 24, 9, 0, 8.9),
    ),
    marathonTitle = WrappedTitle(1, "Провожающая в последний путь Фрирен", null, 28, 10, 1, 9.3),
    topGenres = listOf(
        WrappedGenre("Фэнтези", 12, 0.36f),
        WrappedGenre("Приключения", 9, 0.27f),
        WrappedGenre("Драма", 7, 0.21f),
        WrappedGenre("Экшен", 5, 0.16f),
    ),
    favoriteStudio = "AniLibria",
    preferredFormatLabel = "Русская озвучка",
    peakTimeOfDay = WrappedTimeOfDay("Вечерний уют", "Чаще всего серии включаются с 17:00 до 22:00"),
    monthlyCounts = listOf(2, 1, 3, 2, 1, 2, 3, 2, 3, 4, 3, 2),
    archetype = WrappedArchetype(
        title = "Щедрый ценитель",
        tagline = "Умеешь находить тайтлы, которые попадают точно в сердце",
    ),
    isDemo = true,
)
