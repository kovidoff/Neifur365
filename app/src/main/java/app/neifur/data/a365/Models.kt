package app.neifur.data.a365

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Titles(val ru: String? = null, val romaji: String? = null, val en: String? = null, val ja: String? = null)

@Serializable
data class SeriesGenre(val id: Int = 0, val title: String = "")

@Serializable
data class SeriesDescription(val source: String? = null, val value: String? = null)

/** One title on Anime 365. List endpoints return a trimmed copy (see [Anime365Api.CARD_FIELDS]). */
@Serializable
data class Series(
    val id: Long,
    val myAnimeListId: Long = 0,
    val myAnimeListScore: Double? = null,
    val numberOfEpisodes: Int = 0,
    val season: String? = null,
    val year: Int = 0,
    val type: String? = null,
    val typeTitle: String? = null,
    val isAiring: Int = 0,
    val titles: Titles = Titles(),
    val posterUrl: String? = null,
    val posterUrlSmall: String? = null,
    val genres: List<SeriesGenre>? = null,
    val descriptions: List<SeriesDescription>? = null,
    val episodes: List<Episode>? = null,
) {
    val title: String get() = titles.ru?.takeIf { it.isNotBlank() } ?: titles.romaji ?: titles.en ?: "Без названия"
    val original: String? get() = titles.romaji?.takeIf { it != title }
    val score: Double? get() = myAnimeListScore?.takeIf { it > 0 }
    val airing: Boolean get() = isAiring == 1
    val isMovie: Boolean get() = type == "movie"

    /** The longest Russian description wins: Anime 365 keeps several sources, some of them one-liners. */
    val description: String? get() = descriptions.orEmpty().mapNotNull { it.value?.trim() }.filter { it.isNotEmpty() }.maxByOrNull { it.length }

    /** Episodes a viewer can play, in order. Trailers and inactive entries are left out. */
    val playable: List<Episode>
        get() = episodes.orEmpty()
            .filter { it.isActive == 1 && it.episodeType != "preview" }
            .sortedWith(compareBy({ it.episodeInt ?: Double.MAX_VALUE }, { it.id }))
}

@Serializable
data class Episode(
    val id: Long,
    val episodeFull: String = "",
    val episodeInt: Double? = null,
    val episodeTitle: String? = null,
    val episodeType: String? = null,
    val firstUploadedDateTime: String? = null,
    val isActive: Int = 1,
    val seriesId: Long = 0,
    val translations: List<Translation>? = null,
) {
    val number: Int get() = episodeInt?.toInt() ?: 0
    /** "Серия 5", or the site's own label for specials ("OVA", "Фильм"). */
    val label: String get() {
        val n = episodeInt
        if (n != null && n > 0 && (episodeFull.isBlank() || episodeFull.contains("сери", ignoreCase = true))) {
            return if (n % 1.0 == 0.0) "Серия $number" else "Серия $n"
        }
        return episodeFull.ifBlank { "Спецвыпуск" }
    }
}

private val NON_MAIN_EPISODE_TYPES = setOf("preview", "opening", "ending", "menu", "bonus")

/** Counts main aired episodes (excluding previews/OP/ED/bonuses and fractional recaps when main episodes exist). */
internal fun countAiredEpisodes(episodes: List<Episode>): Int {
    val active = episodes.filter { it.isActive == 1 }
    val regular = active.filter {
        it.episodeType !in NON_MAIN_EPISODE_TYPES &&
            (it.episodeInt == null || (it.episodeInt > 0.0 && it.episodeInt % 1.0 == 0.0))
    }
    return if (regular.isNotEmpty()) regular.size else active.count { it.episodeType != "preview" }
}

private val AUTHOR_NOTES_REGEX = Regex("""\s*[\[(][^\])]*[\])]""")
private val DETAILS_BRACKETS_REGEX = Regex("""[\[(]([^\])]*)[\])]""")

/**
 * One way to watch an episode: a voice-over, a subtitle track, or the raw original.
 * Anime 365 lists every studio separately, often with TV and BD variants of the same one.
 */
@Serializable
data class Translation(
    val id: Long,
    val authorsSummary: String = "",
    val authorsList: List<String> = emptyList(),
    val type: String = "",
    val typeKind: String = "",
    val typeLang: String = "",
    val qualityType: String = "",
    val height: Int = 0,
    val priority: Long = 0,
    val isActive: Int = 1,
    val episodeId: Long = 0,
    val duration: Double = 0.0,
    val title: String = "",
    val addedDateTime: String? = null,
    val seriesId: Long = 0,
    val episode: Episode? = null,
    val series: Series? = null,
) {
    val kind: TranslationKind get() = TranslationKind.of(type, typeKind, typeLang)

    /** Translations the site itself lists (it hides its "other languages" dubs). */
    val shown: Boolean get() = isActive == 1 && kind != TranslationKind.Hidden

    /** Studio name without release notes: "Freedub Studio [ТВ] (BD)" → "Freedub Studio". */
    val author: String
        get() = authorsSummary.replace(AUTHOR_NOTES_REGEX, "")
            .trim().trimStart('-', '–', '—', '·', ' ').trim()
            .ifBlank { authorsSummary.trim() }.ifBlank { "Без названия" }

    /**
     * The rest of the site's own label, after the studio: the cast in brackets and tags such as [Дубляж] or (BD).
     * "Sanae (Gryogor & Shinrai Hikaro & yHdra)" → "Gryogor & Shinrai Hikaro & yHdra". The summary is what the
     * authors and the site chose to show; the separate authors list flattens it (and turns "(BD)" into a name).
     */
    val details: String
        get() = DETAILS_BRACKETS_REGEX.findAll(authorsSummary)
            .map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" · ")

    /** Identifies "the same translation" across episodes, so a pick made once follows the viewer. */
    val pickKey: String get() = "${kind.name}|${author.lowercase()}"

    /** What can actually be watched: Anime 365 streams up to [MAX_STREAM_HEIGHT], whatever the source file was. */
    val streamHeight: Int get() = minOf(height, MAX_STREAM_HEIGHT)

    val qualityLabel: String
        get() = buildString {
            if (height > 0) append(streamHeight).append('p')
            when (qualityType) { "bd" -> append(if (isEmpty()) "BD" else " · BD"); "dvd" -> append(if (isEmpty()) "DVD" else " · DVD") }
        }
}

/**
 * The kinds of translation Anime 365 shows, named as the site names them, ordered for a Russian-speaking viewer.
 * [Hidden] holds what the site itself doesn't list (its "voiceOther": French, Hindi, Spanish… dubs).
 * [short] fits a chip, [inline] goes after a studio name ("AniLibria · озвучка").
 */
enum class TranslationKind(val title: String, val short: String, val inline: String, val isSubs: Boolean = false) {
    VoiceRu("Озвучка", "Озвучка", "озвучка"),
    SubRu("Русские субтитры", "Субтитры", "русские субтитры", isSubs = true),
    Raw("RAW", "RAW", "RAW, без перевода"),
    VoiceEn("Английская озвучка", "EN озвучка", "англ. озвучка"),
    SubEn("Английские субтитры", "EN субтитры", "англ. субтитры", isSubs = true),
    VoiceUk("Украинская озвучка", "UA озвучка", "укр. озвучка"),
    SubUk("Украинские субтитры", "UA субтитры", "укр. субтитры", isSubs = true),
    SubJa("Японские субтитры", "JP субтитры", "япон. субтитры", isSubs = true),
    Hidden("", "", "");

    companion object {
        /** The kinds a viewer can pick from, in display order. */
        val shown: List<TranslationKind> = entries.filter { it != Hidden }

        fun of(type: String, kind: String, lang: String): TranslationKind = when (type) {
            "voiceRu" -> VoiceRu
            "subRu" -> SubRu
            "raw" -> Raw
            "voiceEn" -> VoiceEn
            "subEn" -> SubEn
            "voiceUk", "voiceUa" -> VoiceUk
            "subUk", "subUa" -> SubUk
            "subJa" -> SubJa
            "" -> when {
                kind == "raw" -> Raw
                kind == "voice" && lang == "ru" -> VoiceRu
                kind == "sub" && lang == "ru" -> SubRu
                kind == "voice" && lang == "en" -> VoiceEn
                kind == "sub" && lang == "en" -> SubEn
                kind == "voice" && (lang == "uk" || lang == "ua") -> VoiceUk
                kind == "sub" && (lang == "uk" || lang == "ua") -> SubUk
                kind == "sub" && lang == "ja" -> SubJa
                else -> Hidden
            }
            else -> Hidden
        }
    }
}

/**
 * The highest picture Anime 365 streams. Its catalog lists the source file's height (2160 for 4K releases), but
 * the player is only ever given 1080p, 720p and 360p, so labels never promise more than this.
 */
const val MAX_STREAM_HEIGHT = 1080

@Serializable
data class EmbedStream(val height: Int = 0, val urls: List<String> = emptyList())

/** What the player needs for one translation: direct video links per quality, plus subtitles when it's a sub. */
@Serializable
data class Embed(
    val stream: List<EmbedStream> = emptyList(),
    val subtitlesUrl: String? = null,
    val subtitlesVttUrl: String? = null,
)

// --- site pages ----------------------------------------------------------------------------------------

/** [subscribed]: whether the account has a paid Anime 365 subscription (null: not known, e.g. started offline). */
data class Profile(
    val id: Long,
    val name: String,
    val avatarUrl: String?,
    val subscribed: Boolean? = null,
    /** Subscription end date in ISO `yyyy-MM-dd` when parsed from the profile page. */
    val subscribedUntil: String? = null,
)

@Serializable
enum class ListStatus(val id: Int, val path: String, val apiName: String, val title: String) {
    Watching(1, "watching", "watching", "Смотрю"),
    Planned(0, "planned", "planned", "Запланировано"),
    Completed(2, "completed", "completed", "Просмотрено"),
    OnHold(3, "onhold", "on_hold", "Отложено"),
    Dropped(4, "dropped", "dropped", "Брошено");

    companion object {
        fun of(id: Int) = entries.firstOrNull { it.id == id }
        fun fromApi(raw: String?): ListStatus? = when (raw) {
            "rewatching" -> Watching
            else -> entries.firstOrNull { it.apiName == raw }
        }
    }
}

/** The site's own words for each score. */
fun scoreLabel(score: Int): String = when (score) {
    10 -> "Шедевр"; 9 -> "Великолепно"; 8 -> "Очень хорошо"; 7 -> "Хорошо"; 6 -> "Неплохо"
    5 -> "Средне"; 4 -> "Плохо"; 3 -> "Очень плохо"; 2 -> "Ужасно"; 1 -> "Отвратительно"; else -> "Без оценки"
}

/** One row of the viewer's Anime 365 lists. [total] is null while the site doesn't know it ("3 / ?"). */
@Serializable
data class ListEntry(
    val seriesId: Long, val title: String, val watched: Int, val total: Int?, val score: Int?,
    val status: ListStatus? = null,
    val updatedAt: String? = null,
    val posterUrl: String? = null,
    val comment: String = "",
    val startedAt: String? = null,
    val endedAt: String? = null,
    val rewatches: Int = 0,
)

/** The viewer's own record for one title; [status] null means "not in the list". */
data class ListRecord(val status: ListStatus?, val watched: Int, val score: Int?, val comment: String = "")

@Serializable
data class ApiUser(
    val isLogined: Boolean = false,
    val id: Long = 0,
    val name: String = "",
    val isPremium: Boolean = false,
    val premiumUntil: String? = null,
    val avatar: String? = null,
    val avatarUrl: String? = null,
)

@Serializable
data class AccessTokenData(
    @SerialName("access_token") val accessToken: String = "",
)

@Serializable
data class AnimeListSeries(
    val id: Long = 0,
    val title: String = "",
    val posterUrl: String? = null,
)

@Serializable
data class AnimeListEntry(
    val id: Long = 0,
    val seriesId: Long = 0,
    val status: String = "",
    val episodes: Int = 0,
    val score: Int = 0,
    val comment: String? = null,
    val rewatches: Int = 0,
    val startedDateTime: String? = null,
    val endedDateTime: String? = null,
    val updatedDateTime: String? = null,
    val series: AnimeListSeries = AnimeListSeries(),
) {
    fun toListEntry(): ListEntry = ListEntry(
        seriesId = seriesId,
        title = series.title,
        watched = episodes,
        total = null,
        score = score.takeIf { it > 0 },
        status = ListStatus.fromApi(status),
        updatedAt = updatedDateTime,
        posterUrl = series.posterUrl,
        comment = comment.orEmpty(),
        startedAt = startedDateTime,
        endedAt = endedDateTime,
        rewatches = rewatches,
    )

    fun toListRecord(): ListRecord = ListRecord(
        status = ListStatus.fromApi(status),
        watched = episodes,
        score = score.takeIf { it > 0 },
        comment = comment.orEmpty(),
    )
}

@Serializable
data class WatchedResult(
    val translationId: Long = 0,
    val episodeId: Long = 0,
    val userRate: AnimeListEntry? = null,
)

@Serializable
data class WatchNextDisplayDate(
    val kind: String = "",
    val date: String = "",
    val text: String = "",
)

@Serializable
data class WatchNextItem(
    val episode: Episode,
    val series: AnimeListSeries,
    val status: String = "",
    val displayDate: WatchNextDisplayDate = WatchNextDisplayDate(),
) {
    val listStatus: ListStatus? get() = ListStatus.fromApi(status)
    val isNewRelease: Boolean get() = displayDate.kind == "episode_uploaded"
}

