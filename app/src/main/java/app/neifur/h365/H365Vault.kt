package app.neifur.h365

import android.app.Application
import android.content.Context
import android.webkit.WebSettings
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.neifur.AnimeStub
import app.neifur.core.ApiError
import app.neifur.core.AppJson
import app.neifur.core.CoalescedCache
import app.neifur.core.HttpError
import app.neifur.core.await
import app.neifur.core.runCatchingCancellable
import app.neifur.data.SavedAnime
import app.neifur.data.WatchEntry
import app.neifur.data.a365.AccessTokenData
import app.neifur.data.a365.AccountState
import app.neifur.data.a365.Anime365
import app.neifur.data.a365.AnimeListEntry
import app.neifur.data.a365.ApiHttpError
import app.neifur.data.a365.ApiUser
import app.neifur.data.a365.Embed
import app.neifur.data.a365.Episode
import app.neifur.data.a365.InvalidCredentials
import app.neifur.data.a365.ListEntry
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.a365.ListsState
import app.neifur.data.a365.MAX_STREAM_HEIGHT
import app.neifur.data.a365.MirrorHealth
import app.neifur.data.a365.MirrorStatus
import app.neifur.data.a365.Profile
import app.neifur.data.a365.Series
import app.neifur.data.a365.SitePages
import app.neifur.data.a365.Studio
import app.neifur.data.a365.SubscriptionRequired
import app.neifur.data.a365.Translation
import app.neifur.data.a365.TranslationKind
import app.neifur.data.a365.WatchedResult
import app.neifur.data.a365.countAiredEpisodes
import app.neifur.data.a365.hostMatchesDomain
import app.neifur.data.a365.isHtmlResponse
import app.neifur.data.a365.isMirrorBlockedBody
import app.neifur.data.a365.mergeRefreshedLists
import app.neifur.data.pushRecentSearch
import app.neifur.data.sameEpisodeAs
import coil3.ImageLoader
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.crossfade
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

val H365_BUILTIN_MIRRORS = listOf("hentai365.org", "h365-art.org")
internal val H365_DEPRECATED_HOSTS = setOf("hentai365.ru", "www.hentai365.ru", "smotret-hentai.ru")
internal val H365_EXTRA_HOSTS = listOf("www.hentai365.org", "www.h365-art.org", "hentai365.ru", "www.hentai365.ru", "smotret-hentai.ru")

private val DEPRECATED_POSTER_URL_RE =
    Regex("""^https?://(?:www\.)?(?:hentai365\.ru|smotret-hentai\.ru)(/.*)$""", RegexOption.IGNORE_CASE)
private val UNCENSORED_RE = Regex("""без\s+цензуры|uncensored|decensored""", RegexOption.IGNORE_CASE)
private val CENSORED_RE = Regex("""с\s+цензурой|\bcensored\b""", RegexOption.IGNORE_CASE)
private val SPOILER_RE = Regex("""\[spoiler[^]]*].*?\[/spoiler]""", RegexOption.DOT_MATCHES_ALL)
private val WIKILINK_RE = Regex("""\[\[(.*?)]]""")
private val BBCODE_TAG_RE = Regex("""\[/?[a-zA-Z_*]+(?:=[^]]*)?]""")
private val MULTI_NL_RE = Regex("""\n{3,}""")

internal fun isDeprecatedH365Host(host: String): Boolean =
    H365_DEPRECATED_HOSTS.any { hostMatchesDomain(host, it) }

internal fun isMovedH365Body(body: String): Boolean =
    body.contains("Адрес сайта изменился", ignoreCase = true)

internal fun normalizeH365PosterUrl(url: String?): String? {
    if (url.isNullOrBlank()) return url
    val trimmed = url.trim()
    val m = DEPRECATED_POSTER_URL_RE.matchEntire(trimmed) ?: return trimmed
    return "https://hentai365.org${m.groupValues[1]}"
}

internal fun cleanH365Description(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return raw
        .replace(WIKILINK_RE, "$1")
        .replace(SPOILER_RE, "")
        .replace(BBCODE_TAG_RE, "")
        .replace(Regex("""\r\n?"""), "\n")
        .replace(MULTI_NL_RE, "\n\n")
        .trim()
}

internal val Translation.isUncensored: Boolean
    get() = qualityType.equals("uncensored", ignoreCase = true) ||
        UNCENSORED_RE.containsMatchIn(authorsSummary) ||
        UNCENSORED_RE.containsMatchIn(title)

internal val Translation.isCensored: Boolean
    get() = !isUncensored && (CENSORED_RE.containsMatchIn(authorsSummary) || CENSORED_RE.containsMatchIn(title))

/** Computes median/representative episode duration in minutes from translation durations (seconds). */
internal fun computeH365DurationMinutes(translations: List<Translation>): Int? {
    val mins = translations.mapNotNull { tr ->
        val d = tr.duration
        if (d >= 60.0) (d / 60.0).roundToInt().coerceAtLeast(1) else null
    }.sorted()
    if (mins.isEmpty()) return null
    val mid = mins.size / 2
    return if (mins.size % 2 == 1) mins[mid] else ((mins[mid - 1] + mins[mid]) / 2.0).roundToInt()
}

// --- H365 Studios (uncensored-aware) ------------------------------------------------------------------

data class H365Studio(
    val key: String,
    val kind: TranslationKind,
    val author: String,
    val details: String,
    val byEpisode: Map<Long, List<Translation>>,
    val bestHeight: Int,
    val hasBd: Boolean,
    val priority: Long,
    val uncensored: Boolean = false,
    val censored: Boolean = false,
) {
    fun has(episodeId: Long): Boolean = byEpisode.containsKey(episodeId)
    fun coverage(episodes: List<Episode>): Int = episodes.count { has(it.id) }

    val qualityLabel: String
        get() = listOfNotNull(
            bestHeight.takeIf { it > 0 }?.let { "${minOf(it, MAX_STREAM_HEIGHT)}p" },
            "BD".takeIf { hasBd },
        ).joinToString(" · ")

    fun toBaseStudio(): Studio = Studio(
        key = key,
        kind = kind,
        author = author,
        details = details,
        byEpisode = byEpisode,
        bestHeight = bestHeight,
        hasBd = hasBd,
        priority = priority,
    )
}

object H365Studios {
    fun build(translations: List<Translation>): List<H365Studio> =
        translations.filter { it.shown }.groupBy { it.pickKey }.map { (key, list) ->
            val first = list.maxBy { it.priority }
            val hasUnc = list.any { it.isUncensored }
            H365Studio(
                key = key,
                kind = first.kind,
                author = first.author,
                details = list.map { it.details }.filter { it.isNotEmpty() }
                    .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty(),
                byEpisode = list.groupBy { it.episodeId },
                bestHeight = list.maxOf { it.height },
                hasBd = list.any { it.qualityType == "bd" },
                priority = list.maxOf { it.priority },
                uncensored = hasUnc,
                censored = !hasUnc && list.all { it.isCensored },
            )
        }

    fun grouped(studios: List<H365Studio>, episodes: List<Episode>): Map<TranslationKind, List<H365Studio>> =
        studios.groupBy { it.kind }
            .mapValues { (_, v) ->
                v.sortedWith(
                    compareByDescending<H365Studio> { it.coverage(episodes) }
                        .thenByDescending { it.uncensored }
                        .thenBy { it.censored }
                        .thenByDescending { it.priority },
                )
            }
            .toSortedMap(compareBy { it.ordinal })

    fun choose(
        studios: List<H365Studio>,
        pick: String?,
        preferred: TranslationKind,
        favourites: Set<String>,
        episodes: List<Episode>,
        from: Int,
    ): H365Studio? {
        if (studios.isEmpty()) return null
        studios.firstOrNull { it.key == pick }?.let { return it }
        val ahead = episodes.drop(from.coerceAtLeast(0)).ifEmpty { episodes }
        favourites.sortedByDescending { it.startsWith(preferred.name + "|") }
            .firstNotNullOfOrNull { f -> studios.firstOrNull { it.key == f && it.coverage(ahead) > 0 } }
            ?.let { return it }
        val order = listOf(preferred) + TranslationKind.shown.filter { it != preferred }
        for (k in order) {
            val best = studios.filter { it.kind == k }
                .maxWithOrNull(
                    compareBy<H365Studio> { it.coverage(ahead) }
                        .thenBy { it.uncensored }
                        .thenBy { !it.censored }
                        .thenBy { it.priority },
                )
            if (best != null) return best
        }
        return null
    }
}

// --- H365 Releases Helpers ----------------------------------------------------------------------------

enum class H365ReleaseFilter(val label: String, val apiType: String?) {
    All("Все", null),
    Voice("Озвучка", "voiceRu"),
    Sub("Субтитры", "subRu"),
    Raw("RAW", "raw"),
}

data class H365ReleaseEntry(
    val id: Long,
    val series: Series,
    val episodeId: Long,
    val episodeLabel: String,
    val kind: TranslationKind,
    val studioName: String,
    val uncensored: Boolean,
    val qualityLabel: String,
    val addedAt: ZonedDateTime?,
    val status: ListStatus?,
) {
    val isMine: Boolean get() = status == ListStatus.Watching || status == ListStatus.Planned
}

private val H365_DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
private val H365_RU_LOCALE = Locale.forLanguageTag("ru")
private val H365_DAY_MONTH_FMT = DateTimeFormatter.ofPattern("d MMMM", H365_RU_LOCALE)
private val H365_DAY_TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")

internal fun parseH365DateTime(
    raw: String?,
    siteZone: ZoneId = ZoneId.of("Europe/Moscow"),
    targetZone: ZoneId = ZoneId.systemDefault(),
): ZonedDateTime? {
    val s = raw?.trim()?.takeIf { it.length >= 19 }?.take(19) ?: return null
    return runCatching {
        LocalDateTime.parse(s, H365_DT_FMT).atZone(siteZone).withZoneSameInstant(targetZone)
    }.getOrNull()
}

internal fun buildH365ReleaseEntries(
    translations: List<Translation>,
    listed: Map<Long, ListedTitle>,
    onlyMine: Boolean = false,
    onlyUncensored: Boolean = false,
    targetZone: ZoneId = ZoneId.systemDefault(),
): List<H365ReleaseEntry> {
    val siteZone = ZoneId.of("Europe/Moscow")
    val seen = HashSet<String>()
    val out = ArrayList<H365ReleaseEntry>(translations.size)
    for (tr in translations) {
        if (!tr.shown) continue
        val s = tr.series ?: continue
        val epId = tr.episode?.id ?: tr.episodeId
        val unc = tr.isUncensored
        val key = "${s.id}|$epId|${tr.kind.name}|${tr.author.lowercase()}|$unc"
        if (!seen.add(key)) continue
        val status = listed[s.id]?.status
        val entry = H365ReleaseEntry(
            id = tr.id,
            series = s,
            episodeId = epId,
            episodeLabel = tr.episode?.label?.takeIf { it.isNotBlank() } ?: "Серия",
            kind = tr.kind,
            studioName = tr.author,
            uncensored = unc,
            qualityLabel = tr.qualityLabel,
            addedAt = parseH365DateTime(tr.addedDateTime, siteZone, targetZone),
            status = status,
        )
        if (onlyMine && !entry.isMine) continue
        if (onlyUncensored && !entry.uncensored) continue
        out += entry
    }
    return out
}

internal fun groupH365ReleasesByDay(entries: List<H365ReleaseEntry>): List<Pair<LocalDate?, List<H365ReleaseEntry>>> {
    if (entries.isEmpty()) return emptyList()
    val grouped = LinkedHashMap<LocalDate?, MutableList<H365ReleaseEntry>>()
    entries.forEach { e -> grouped.getOrPut(e.addedAt?.toLocalDate()) { mutableListOf() }.add(e) }
    return grouped.entries.map { it.key to it.value }
}

internal fun formatH365ReleaseDay(day: LocalDate?, today: LocalDate): String = when (day) {
    null -> "Недавно"
    today -> "Сегодня"
    today.minusDays(1) -> "Вчера"
    else -> day.format(H365_DAY_MONTH_FMT)
}

internal fun formatH365RelativeRelease(at: ZonedDateTime, now: ZonedDateTime): String {
    val mins = Duration.between(at, now).toMinutes()
    return when {
        mins < 2 -> "только что"
        mins < 60 -> "$mins мин назад"
        mins < 24 * 60 -> "${mins / 60} ч назад"
        else -> at.format(H365_DAY_TIME_FMT)
    }
}

val H365Genres: List<Pair<Int, String>> = listOf(
    51 to "Антропоморфизм",
    32 to "Вампиры",
    50 to "Взрослые персонажи",
    38 to "Военное",
    35 to "Гарем",
    82 to "Городское фэнтези",
    6 to "Демоны",
    8 to "Драма",
    62 to "Исекай",
    13 to "Исторический",
    4 to "Комедия",
    58 to "Кровь",
    19 to "Музыка",
    68 to "Организованная преступность",
    20 to "Пародия",
    2 to "Приключения",
    48 to "Работа",
    21 to "Самураи",
    37 to "Сверхъестественное",
    30 to "Спорт",
    31 to "Супер сила",
    14 to "Ужасы",
    24 to "Фантастика",
    10 to "Фэнтези",
    12 to "Хентай",
    23 to "Школа",
    75 to "Шоу-бизнес",
    1 to "Экшен",
    49 to "Эротика",
)

internal fun Series.normalizedH365(): Series = copy(
    posterUrl = normalizeH365PosterUrl(posterUrl),
    posterUrlSmall = normalizeH365PosterUrl(posterUrlSmall),
)

internal fun Series.h365Stub(): AnimeStub = AnimeStub(
    id = id.toString(),
    title = title,
    poster = normalizeH365PosterUrl(posterUrl ?: posterUrlSmall),
    kind = type,
    year = year.takeIf { it > 0 },
    score = score,
    malId = myAnimeListId,
)

private val Context.h365Store by preferencesDataStore(
    name = "neifur_h365",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

internal data class PendingH365Watch(val owner: Long, val series: Long, val translation: Long)

internal fun decodeH365Watches(raw: String) = raw.lineSequence().mapNotNull { line ->
    val parts = line.split(':')
    if (parts.size != 3) return@mapNotNull null
    val ids = parts.map { it.toLongOrNull()?.takeIf { id -> id > 0 } ?: return@mapNotNull null }
    PendingH365Watch(ids[0], ids[1], ids[2])
}.distinct().toList()

internal fun encodeH365Watches(items: List<PendingH365Watch>) =
    items.distinct().joinToString("\n") { "${it.owner}:${it.series}:${it.translation}" }

class H365Prefs(private val context: Context) {
    internal val reads = app.neifur.data.PreferenceReads(context.h365Store.data)
    private val KEY_UNLOCKED = stringPreferencesKey("unlocked")
    private val KEY_FLAG_SECURE = stringPreferencesKey("flag_secure")
    private val KEY_BLUR = stringPreferencesKey("blur_posters")
    private val KEY_AUTO_LOCK = stringPreferencesKey("auto_lock")
    private val KEY_QUICK_ENTRY = stringPreferencesKey("quick_entry")
    private val KEY_MIRROR = stringPreferencesKey("mirror")
    private val KEY_MIRROR_AUTO = stringPreferencesKey("mirror_auto")
    private val KEY_HISTORY = stringPreferencesKey("history")
    private val KEY_PICKS = stringPreferencesKey("picks")
    private val KEY_SEARCHES = stringPreferencesKey("searches")
    private val KEY_KIND = stringPreferencesKey("preferred_kind")
    private val KEY_PROFILE = stringPreferencesKey("profile")
    private val KEY_MANUAL_LOGOUT = stringPreferencesKey("manual_logout")
    private val KEY_FAVORITES = stringPreferencesKey("favorites")
    private val KEY_FAV_STUDIOS = stringPreferencesKey("fav_studios")
    private val KEY_WATCH_QUEUE = stringPreferencesKey("watch_queue")

    internal suspend fun pendingWatches() = decodeH365Watches(reads.data.first()[KEY_WATCH_QUEUE].orEmpty())

    internal suspend fun editWatches(current: () -> Boolean, change: (List<PendingH365Watch>) -> List<PendingH365Watch>) {
        context.h365Store.edit { p ->
            if (!current()) return@edit
            val items = change(decodeH365Watches(p[KEY_WATCH_QUEUE].orEmpty()))
            if (items.isEmpty()) p.remove(KEY_WATCH_QUEUE) else p[KEY_WATCH_QUEUE] = encodeH365Watches(items)
        }
    }

    private val historySer = ListSerializer(WatchEntry.serializer())
    private val favSer = ListSerializer(SavedAnime.serializer())

    val unlocked: Flow<Boolean> = reads.data.map { it[KEY_UNLOCKED] == "1" }.distinctUntilChanged()
    suspend fun setUnlocked(on: Boolean) = context.h365Store.edit { if (on) it[KEY_UNLOCKED] = "1" else it.remove(KEY_UNLOCKED) }

    val flagSecure: Flow<Boolean> = reads.data.map { it[KEY_FLAG_SECURE] != "0" }.distinctUntilChanged()
    suspend fun setFlagSecure(on: Boolean) = context.h365Store.edit { if (on) it.remove(KEY_FLAG_SECURE) else it[KEY_FLAG_SECURE] = "0" }

    val blurPosters: Flow<Boolean> = reads.data.map { it[KEY_BLUR] == "1" }.distinctUntilChanged()
    suspend fun setBlurPosters(on: Boolean) = context.h365Store.edit { if (on) it[KEY_BLUR] = "1" else it.remove(KEY_BLUR) }

    val autoLockOnBackground: Flow<Boolean> = reads.data.map { it[KEY_AUTO_LOCK] != "0" }.distinctUntilChanged()
    suspend fun setAutoLockOnBackground(on: Boolean) = context.h365Store.edit { if (on) it.remove(KEY_AUTO_LOCK) else it[KEY_AUTO_LOCK] = "0" }

    val quickEntry: Flow<Boolean> = reads.data.map { it[KEY_QUICK_ENTRY] == "1" }.distinctUntilChanged()
    suspend fun setQuickEntry(on: Boolean) = context.h365Store.edit { if (on) it[KEY_QUICK_ENTRY] = "1" else it.remove(KEY_QUICK_ENTRY) }

    val manualLogout: Flow<Boolean> = reads.data.map { it[KEY_MANUAL_LOGOUT] == "1" }.distinctUntilChanged()

    val mirror: Flow<String?> = reads.data.map { it[KEY_MIRROR] }.distinctUntilChanged()
    suspend fun setMirror(host: String?) = context.h365Store.edit { if (host == null) it.remove(KEY_MIRROR) else it[KEY_MIRROR] = host }

    val mirrorAuto: Flow<Boolean> = reads.data.map { it[KEY_MIRROR_AUTO] != "0" }.distinctUntilChanged()
    suspend fun setMirrorAuto(auto: Boolean) = context.h365Store.edit { if (auto) it.remove(KEY_MIRROR_AUTO) else it[KEY_MIRROR_AUTO] = "0" }

    val preferredKind: Flow<String> = reads.data.map { it[KEY_KIND] ?: "VoiceRu" }.distinctUntilChanged()
    suspend fun setPreferredKind(k: String) = context.h365Store.edit { it[KEY_KIND] = k }

    @Serializable
    private data class SavedProfile(
        val id: Long,
        val name: String,
        val avatarUrl: String? = null,
        val subscribed: Boolean? = null,
        val subscribedUntil: String? = null,
    )

    val profile: Flow<Profile?> = reads.data
        .map { raw ->
            raw[KEY_PROFILE]?.let {
                runCatching { AppJson.decodeFromString(SavedProfile.serializer(), it) }.getOrNull()
                    ?.let { sp -> Profile(sp.id, sp.name, sp.avatarUrl, sp.subscribed, sp.subscribedUntil) }
            }
        }
        .distinctUntilChanged()
    suspend fun saveAccount(p: Profile?, current: () -> Boolean) = context.h365Store.edit {
        if (!current()) return@edit
        if (p == null) it.remove(KEY_WATCH_QUEUE)
        if (p == null) it[KEY_MANUAL_LOGOUT] = "1" else it.remove(KEY_MANUAL_LOGOUT)
        if (p == null) it.remove(KEY_PROFILE)
        else it[KEY_PROFILE] = AppJson.encodeToString(
            SavedProfile.serializer(),
            SavedProfile(p.id, p.name, p.avatarUrl, p.subscribed, p.subscribedUntil),
        )
    }

    val history: Flow<List<WatchEntry>> = reads.data
        .map { raw -> raw[KEY_HISTORY]?.let { runCatching { AppJson.decodeFromString(historySer, it) }.getOrNull() } ?: emptyList() }
        .distinctUntilChanged()

    suspend fun saveProgress(entry: WatchEntry) = context.h365Store.edit { p ->
        val cur = p[KEY_HISTORY]?.let { runCatching { AppJson.decodeFromString(historySer, it) }.getOrNull() } ?: emptyList()
        val next = (listOf(entry) + cur.filterNot { it.sameEpisodeAs(entry) }).take(150)
        p[KEY_HISTORY] = AppJson.encodeToString(historySer, next)
    }

    suspend fun removeFromHistory(animeId: String) = context.h365Store.edit { p ->
        val cur = p[KEY_HISTORY]?.let { runCatching { AppJson.decodeFromString(historySer, it) }.getOrNull() } ?: emptyList()
        val next = cur.filterNot { it.animeId == animeId }
        if (next.isEmpty()) p.remove(KEY_HISTORY) else p[KEY_HISTORY] = AppJson.encodeToString(historySer, next)
    }

    suspend fun restoreHistoryEntries(entries: List<WatchEntry>, pick: String?) = context.h365Store.edit { p ->
        if (entries.isNotEmpty()) {
            val cur = p[KEY_HISTORY]?.let { runCatching { AppJson.decodeFromString(historySer, it) }.getOrNull() } ?: emptyList()
            val merged = (entries + cur.filterNot { old -> entries.any { it.sameEpisodeAs(old) } })
                .sortedByDescending { it.updatedAt }
                .take(150)
            p[KEY_HISTORY] = AppJson.encodeToString(historySer, merged)
        }
        val animeId = entries.firstOrNull()?.animeId
        if (!pick.isNullOrBlank() && !animeId.isNullOrBlank()) {
            val curPicks = p[KEY_PICKS]?.lines().orEmpty().filter { '\t' in it }
                .associate { it.substringBefore('\t') to it.substringAfter('\t') }
            p[KEY_PICKS] = (curPicks + (animeId to pick)).entries.toList().takeLast(300)
                .joinToString("\n") { "${it.key}\t${it.value}" }
        }
    }

    val picks: Flow<Map<String, String>> = reads.data
        .map { raw ->
            raw[KEY_PICKS]?.lines().orEmpty().filter { '\t' in it }
                .associate { it.substringBefore('\t') to it.substringAfter('\t') }
        }
        .distinctUntilChanged()

    suspend fun pick(animeId: String): String? = picks.first()[animeId]
    suspend fun setPick(animeId: String, key: String) = context.h365Store.edit { p ->
        val cur = p[KEY_PICKS]?.lines().orEmpty().filter { '\t' in it }
            .associate { it.substringBefore('\t') to it.substringAfter('\t') }
        val next = cur + (animeId to key)
        p[KEY_PICKS] = next.entries.toList().takeLast(300).joinToString("\n") { "${it.key}\t${it.value}" }
    }

    val favorites: Flow<List<SavedAnime>> = reads.data
        .map { raw -> raw[KEY_FAVORITES]?.let { runCatching { AppJson.decodeFromString(favSer, it) }.getOrNull() } ?: emptyList() }
        .distinctUntilChanged()

    suspend fun toggleFavorite(item: SavedAnime): Boolean {
        var added = false
        context.h365Store.edit { p ->
            val cur = p[KEY_FAVORITES]?.let { runCatching { AppJson.decodeFromString(favSer, it) }.getOrNull() } ?: emptyList()
            val exists = cur.any { it.id == item.id }
            val next = if (exists) cur.filterNot { it.id == item.id } else { added = true; listOf(item) + cur }
            if (next.isEmpty()) p.remove(KEY_FAVORITES) else p[KEY_FAVORITES] = AppJson.encodeToString(favSer, next)
        }
        return added
    }

    val favouriteStudios: Flow<Set<String>> = reads.data
        .map { raw -> raw[KEY_FAV_STUDIOS]?.lines()?.filter(String::isNotBlank)?.toSet() ?: emptySet() }
        .distinctUntilChanged()

    suspend fun toggleFavouriteStudio(key: String): Boolean {
        var added = false
        context.h365Store.edit { p ->
            val cur = p[KEY_FAV_STUDIOS]?.lines()?.filter(String::isNotBlank)?.toMutableSet() ?: LinkedHashSet()
            if (!cur.remove(key)) {
                cur.add(key)
                added = true
            }
            if (cur.isEmpty()) p.remove(KEY_FAV_STUDIOS) else p[KEY_FAV_STUDIOS] = cur.joinToString("\n")
        }
        return added
    }

    val recentSearches: Flow<List<String>> = reads.data
        .map { it[KEY_SEARCHES]?.lines()?.filter(String::isNotBlank) ?: emptyList() }
        .distinctUntilChanged()

    suspend fun addRecentSearch(raw: String) = context.h365Store.edit { p ->
        val cur = p[KEY_SEARCHES]?.lines()?.filter(String::isNotBlank) ?: emptyList()
        val next = pushRecentSearch(cur, raw)
        if (next != cur) p[KEY_SEARCHES] = next.joinToString("\n")
    }

    suspend fun removeRecentSearch(q: String) = context.h365Store.edit { p ->
        val next = p[KEY_SEARCHES]?.lines()?.filter(String::isNotBlank)?.filterNot { it.equals(q, true) }.orEmpty()
        if (next.isEmpty()) p.remove(KEY_SEARCHES) else p[KEY_SEARCHES] = next.joinToString("\n")
    }

    suspend fun clearRecentSearches() = context.h365Store.edit { it.remove(KEY_SEARCHES) }

    suspend fun clearAll() = context.h365Store.edit { it.clear() }
}

// Bind requests (including redirects) to the account that started them. Logout uses the same lock.
internal class SessionCookieJar(
    private val store: CookieJar,
    private val generation: AtomicLong,
    private val lock: Any,
    private val owner: Long,
) : CookieJar {
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) = synchronized(lock) {
        if (generation.get() == owner) store.saveFromResponse(url, cookies)
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
        if (generation.get() == owner) store.loadForRequest(url) else emptyList()
    }
}

private class H365Cookies(context: Context, private val isOurs: (String) -> Boolean) : CookieJar {
    private val store = context.getSharedPreferences("h365_session", Context.MODE_PRIVATE)
    private val jar = ConcurrentHashMap<String, String>().apply {
        store.all.forEach { (k, v) -> if (v is String) put(k, v) }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!isOurs(url.host)) return
        val now = System.currentTimeMillis()
        cookies.forEach { c ->
            if (c.expiresAt < now || c.value.isEmpty() || c.value == "deleted") jar.remove(c.name)
            else jar[c.name] = c.value
        }
        persist()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!isOurs(url.host)) return emptyList()
        return jar.mapNotNull { (k, v) ->
            runCatching { Cookie.Builder().name(k).value(v).domain(url.host).path("/").build() }.getOrNull()
        }
    }

    operator fun get(name: String): String? = jar[name]
    fun remove(name: String) { jar.remove(name); persist() }

    fun import(header: String) {
        header.split(';').map { it.trim() }.filter { '=' in it }.forEach {
            jar[it.substringBefore('=')] = it.substringAfter('=')
        }
        persist()
    }

    fun header(): String = jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
    fun clear() { jar.clear(); persist() }

    @Synchronized
    private fun persist() {
        val snap = jar.toMap()
        store.edit().clear().apply { snap.forEach { (k, v) -> putString(k, v) } }.apply()
    }
}

private class H365MirrorBlockedException(msg: String) : IOException(msg)
private class H365TokenRejectedException(msg: String) : ApiError(msg)

class H365Api(
    context: Context,
    baseHttp: OkHttpClient,
    private val prefs: H365Prefs,
    private val sessionGen: AtomicLong = AtomicLong(0L),
) {
    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private const val BROWSER_UA =
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/144.0.0.0 Mobile Safari/537.36"
        private const val RELEASE_FIELDS =
            "id,episodeId,seriesId,type,typeKind,typeLang,authorsSummary,qualityType,addedDateTime,isActive,title,series,episode,duration,height"
        private const val TRANSLATION_FIELDS =
            "id,episodeId,type,typeKind,typeLang,authorsSummary,height,priority,isActive,qualityType,duration,title"
    }

    private val authStore = context.getSharedPreferences("h365_auth", Context.MODE_PRIVATE)
    private val authStateLock = Any()
    @Volatile private var accessToken: String? = authStore.getString("access_token", null)?.takeIf { it.isNotBlank() }
    @Volatile private var activeHost: String = H365_BUILTIN_MIRRORS.first()
    private val tokenLock = Mutex()
    private val resolveLock = Mutex()
    private val reqGate = Semaphore(3)

    private val seriesCache = CoalescedCache<Long, Series>(maxSize = 64, ttlMs = 5 * 60_000L)
    private val translationsCache = CoalescedCache<Long, List<Translation>>(maxSize = 32, ttlMs = 5 * 60_000L)
    private val airedCountCache = CoalescedCache<Long, Int>(maxSize = 128, ttlMs = 5 * 60_000L)

    private val listSer = ListSerializer(Series.serializer())
    private val trListSer = ListSerializer(Translation.serializer())
    private val epListSer = ListSerializer(Episode.serializer())
    private val apiListEntries = ListSerializer(AnimeListEntry.serializer())

    fun isSiteHost(host: String?): Boolean =
        host != null && (H365_BUILTIN_MIRRORS.any { hostMatchesDomain(host, it) } ||
            H365_EXTRA_HOSTS.any { hostMatchesDomain(host, it) })

    private val cookies = H365Cookies(context, ::isSiteHost)

    val userAgent: String by lazy {
        runCatching { WebSettings.getDefaultUserAgent(context).replace("; wv", "") }.getOrDefault(BROWSER_UA)
    }

    private val noCookieHttp: OkHttpClient = baseHttp.newBuilder()
        .cookieJar(CookieJar.NO_COOKIES)
        .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build()) }
        .build()

    private var sessionHttp: Pair<Long, OkHttpClient>? = null

    private fun sessionClient(owner: Long): OkHttpClient = synchronized(authStateLock) {
        if (owner != sessionGen.get()) throw ApiError("Сессия изменена")
        sessionHttp?.takeIf { it.first == owner }?.second ?: noCookieHttp.newBuilder()
            .cookieJar(SessionCookieJar(cookies, sessionGen, authStateLock, owner))
            .build().also { sessionHttp = owner to it }
    }

    // Coil keeps its factory across logins. Select the cookie jar at newCall, not at loader creation.
    internal val imageHttp = object : okhttp3.Call.Factory {
        private var cached: Pair<Long, OkHttpClient>? = null
        override fun newCall(request: Request): okhttp3.Call = synchronized(authStateLock) {
            val owner = sessionGen.get()
            val client = cached?.takeIf { it.first == owner }?.second ?: imageBase.newBuilder()
                .cookieJar(SessionCookieJar(cookies, sessionGen, authStateLock, owner))
                .build().also { cached = owner to it }
            client.newCall(request)
        }
    }

    private val imageBase: OkHttpClient by lazy {
        noCookieHttp.newBuilder()
            .addInterceptor { chain ->
                var req = chain.request()
                if (isDeprecatedH365Host(req.url.host)) {
                    val target = activeHost.takeUnless(::isDeprecatedH365Host) ?: H365_BUILTIN_MIRRORS.first()
                    req = req.newBuilder().url(req.url.newBuilder().host(target).build()).build()
                }
                val resp = chain.proceed(req)
                if (req.url.encodedPath.startsWith("/posters/") &&
                    resp.header("Content-Type")?.startsWith("text/html", ignoreCase = true) == true &&
                    req.url.host != H365_BUILTIN_MIRRORS.first()
                ) {
                    resp.close()
                    chain.proceed(req.newBuilder().url(req.url.newBuilder().host(H365_BUILTIN_MIRRORS.first()).build()).build())
                } else {
                    resp
                }
            }
            .build()
    }

    private val probeHttp = noCookieHttp.newBuilder().callTimeout(9, TimeUnit.SECONDS).build()

    private fun saveTokenLocked(token: String?) {
        val clean = token?.takeIf { it.isNotBlank() }
        accessToken = clean
        authStore.edit().apply {
            if (clean == null) remove("access_token") else putString("access_token", clean)
        }.apply()
    }

    fun hasSession(): Boolean = !accessToken.isNullOrBlank() || cookies.header().isNotEmpty()

    fun commitTokenIfCurrent(token: String, expectedGen: Long): Boolean = synchronized(authStateLock) {
        if (sessionGen.get() != expectedGen) return false
        val clean = token.trim().takeIf { it.isNotBlank() } ?: return false
        saveTokenLocked(clean)
        true
    }

    fun commitCookiesAndTokenIfCurrent(cookieHeader: String, token: String?, expectedGen: Long): Boolean =
        synchronized(authStateLock) {
            if (sessionGen.get() != expectedGen) return false
            cookies.clear()
            cookies.import(cookieHeader)
            saveTokenLocked(token)
            true
        }

    private fun clearTokenIfMatches(token: String?, owner: Long) = synchronized(authStateLock) {
        if (owner == sessionGen.get() && accessToken == token) saveTokenLocked(null)
    }

    fun beginLogin(): Long = synchronized(authStateLock) { sessionGen.incrementAndGet() }

    fun invalidateSession(): Long = synchronized(authStateLock) {
        val next = sessionGen.incrementAndGet()
        cookies.clear()
        saveTokenLocked(null)
        clearCaches()
        next
    }

    fun peekSeries(id: Long): Series? = seriesCache.peek(id)
    fun peekTranslations(seriesId: Long): List<Translation>? = translationsCache.peek(seriesId)

    fun clearCaches() {
        seriesCache.clear()
        translationsCache.clear()
        airedCountCache.clear()
    }

    fun logout() {
        invalidateSession()
    }

    suspend fun probe(host: String): MirrorStatus = withContext(Dispatchers.IO) {
        if (isDeprecatedH365Host(host)) return@withContext MirrorStatus(host, MirrorHealth.Down, 0L)
        val t0 = System.currentTimeMillis()
        runCatchingCancellable {
            probeHttp.newCall(
                Request.Builder().url("https://$host/api/series?limit=1&fields=id,posterUrlSmall,posterUrl").build(),
            ).await().use { r ->
                val body = r.body?.string().orEmpty()
                val ms = System.currentTimeMillis() - t0
                val health = when {
                    isMirrorBlockedBody(body) -> MirrorHealth.Blocked
                    isMovedH365Body(body) -> MirrorHealth.Down
                    r.isSuccessful && body.startsWith("{\"data\"") -> {
                        val posterUrl = runCatching {
                            val item = AppJson.parseToJsonElement(body).jsonObject["data"]?.jsonArray?.firstOrNull()?.jsonObject
                            item?.get("posterUrlSmall")?.jsonPrimitive?.contentOrNull
                                ?: item?.get("posterUrl")?.jsonPrimitive?.contentOrNull
                        }.getOrNull()
                        val posterOk = if (posterUrl.isNullOrBlank()) true else runCatching {
                            probeHttp.newCall(Request.Builder().url(normalizeH365PosterUrl(posterUrl) ?: posterUrl).head().build()).await().use { pr ->
                                pr.isSuccessful && pr.header("Content-Type")?.startsWith("image/", ignoreCase = true) == true
                            }
                        }.getOrDefault(false)
                        if (!posterOk) MirrorHealth.Down else if (ms > 2500) MirrorHealth.Slow else MirrorHealth.Ok
                    }
                    else -> MirrorHealth.Down
                }
                MirrorStatus(host, health, ms)
            }
        }.getOrElse { MirrorStatus(host, MirrorHealth.Down, System.currentTimeMillis() - t0) }
    }

    suspend fun probeAll(): List<MirrorStatus> = coroutineScope {
        H365_BUILTIN_MIRRORS.map { async { probe(it) } }.awaitAll()
    }

    suspend fun host(): String {
        val saved = prefs.mirror.first()?.takeUnless(::isDeprecatedH365Host)
        if (saved != null) {
            activeHost = saved
            return saved
        }
        return resolveMirror()
    }

    suspend fun baseUrl(): String = "https://${host()}"

    suspend fun pick(host: String) {
        if (isDeprecatedH365Host(host)) return
        activeHost = host
        prefs.setMirrorAuto(false)
        prefs.setMirror(host)
    }

    private suspend fun resolveMirror(exclude: String? = null): String = resolveLock.withLock {
        val saved = prefs.mirror.first()?.takeUnless { isDeprecatedH365Host(it) || it == exclude }
        if (saved != null && exclude == null) {
            activeHost = saved
            return saved
        }
        val live = probeAll().filter { it.ok && it.host != exclude }
        val chosen = live.filter { it.health == MirrorHealth.Ok }.minByOrNull { it.millis }?.host
            ?: live.minByOrNull { it.millis }?.host
            ?: H365_BUILTIN_MIRRORS.firstOrNull { it != exclude }
            ?: H365_BUILTIN_MIRRORS.first()
        activeHost = chosen
        prefs.setMirror(chosen)
        chosen
    }

    private suspend fun <T> mirrored(block: suspend (String) -> T): T {
        val first = host()
        return try {
            block("https://$first")
        } catch (e: H365MirrorBlockedException) {
            val next = resolveMirror(exclude = first)
            if (next == first) throw e
            block("https://$next")
        } catch (e: IOException) {
            val next = resolveMirror(exclude = first)
            if (next == first) throw e
            block("https://$next")
        }
    }

    suspend fun text(req: Request, allow4xx: Boolean = false): String =
        requestText(sessionClient(sessionGen.get()), req, allow4xx)

    private suspend fun requestText(client: OkHttpClient, req: Request, allow4xx: Boolean): String = withContext(Dispatchers.IO) {
        client.newCall(req).await().use { r ->
            val body = r.body?.string().orEmpty()
            if (isHtmlResponse(body) && (isMirrorBlockedBody(body) || isMovedH365Body(body))) {
                throw H365MirrorBlockedException("Mirror unavailable")
            }
            if (!r.isSuccessful && !(allow4xx && r.code in 400..499)) throw HttpError(r.code, body.take(200))
            body
        }
    }

    suspend fun subtitles(url: String): String = mirrored { base ->
        val rawUrl = SitePages.resolve(base, url).toHttpUrl()
        val token = if (isSiteHost(rawUrl.host) && rawUrl.queryParameter("access_token").isNullOrBlank()) {
            accessToken?.takeIf { it.isNotBlank() }
                ?: if (cookies.header().isNotEmpty()) runCatchingCancellable { ensureAccessToken() }.getOrNull() else null
        } else null
        val reqUrl = if (!token.isNullOrBlank()) {
            rawUrl.newBuilder().addQueryParameter("access_token", token).build()
        } else rawUrl
        val body = text(Request.Builder().url(reqUrl).build())
        if (isHtmlResponse(body)) throw ApiError("Сервер вернул HTML вместо субтитров")
        body
    }

    private suspend fun post(path: String, form: Map<String, String>): String = mirrored { base ->
        suspend fun send(): String {
            if (cookies["csrf"] == null) text(Request.Builder().url("$base/users/login").build())
            val raw = cookies["csrf"] ?: throw ApiError("Не удалось получить ключ формы")
            val csrf = java.net.URLDecoder.decode(raw, "UTF-8")
            val body = FormBody.Builder().apply { form.forEach { (k, v) -> add(k, v) }; add("csrf", csrf) }.build()
            return text(Request.Builder().url(base + path).post(body).build())
        }
        try {
            send()
        } catch (e: HttpError) {
            if (e.code != 400) throw e
            cookies.remove("csrf")
            send()
        }
    }

    private suspend fun ensureAccessToken(forceRefresh: Boolean = false): String {
        if (!forceRefresh) accessToken?.takeIf { it.isNotBlank() }?.let { return it }
        return tokenLock.withLock {
            if (!forceRefresh) accessToken?.takeIf { it.isNotBlank() }?.let { return@withLock it }
            val startGen = sessionGen.get()
            if (cookies.header().isEmpty()) throw ApiError("Войдите в аккаунт H365")
            val data = apiRequest(
                "/accessToken",
                AccessTokenData.serializer(),
                queryParams = mapOf("app" to Anime365.APP_ID),
            )
            val tok = data.accessToken.takeIf { it.isNotBlank() } ?: throw ApiError("Не удалось получить токен")
            if (!commitTokenIfCurrent(tok, startGen)) throw ApiError("Сессия изменена")
            tok
        }
    }

    private suspend fun <T> apiRequest(
        path: String,
        ser: KSerializer<T>,
        method: String = "GET",
        requireToken: Boolean = false,
        optionalToken: Boolean = false,
        explicitToken: String? = null,
        queryParams: Map<String, String> = emptyMap(),
        jsonBody: String? = null,
    ): T {
        val owner = sessionGen.get()
        val client = if (explicitToken != null || path == "/login") noCookieHttp else sessionClient(owner)
        var retriedToken = false
        while (true) {
            if (sessionGen.get() != owner) throw ApiError("Сессия изменена")
            val token = when {
                explicitToken != null -> explicitToken
                requireToken -> ensureAccessToken(forceRefresh = retriedToken)
                optionalToken -> if (retriedToken) {
                    runCatchingCancellable { ensureAccessToken(forceRefresh = true) }.getOrNull()
                } else {
                    accessToken?.takeIf { it.isNotBlank() }
                        ?: if (cookies.header().isNotEmpty()) runCatchingCancellable { ensureAccessToken() }.getOrNull() else null
                }
                else -> null
            }
            val result = runCatchingCancellable {
                mirrored { base ->
                    val urlBuilder = "$base/api$path".toHttpUrl().newBuilder()
                    if (token != null) urlBuilder.addQueryParameter("access_token", token)
                    queryParams.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
                    val rb = Request.Builder().url(urlBuilder.build()).header("Accept", "application/json")
                    when (method) {
                        "GET" -> rb.get()
                        "DELETE" -> if (jsonBody != null) rb.delete(jsonBody.toRequestBody(JSON_MEDIA)) else rb.delete()
                        "POST" -> rb.post((jsonBody ?: "").toRequestBody(if (jsonBody != null) JSON_MEDIA else null))
                        "PATCH" -> rb.patch((jsonBody ?: "{}").toRequestBody(JSON_MEDIA))
                        else -> rb.method(method, jsonBody?.toRequestBody(JSON_MEDIA))
                    }
                    if (sessionGen.get() != owner) throw ApiError("Сессия изменена")
                    val raw = requestText(client, rb.build(), allow4xx = true)
                    if (isHtmlResponse(raw)) throw H365MirrorBlockedException("HTML response")
                    withContext(Dispatchers.Default) {
                        val root = runCatching { AppJson.parseToJsonElement(raw).jsonObject }.getOrNull()
                            ?: throw ApiError("Некорректный ответ сервера")
                        root["error"]?.jsonObject?.let { err ->
                            val code = err["code"]?.jsonPrimitive?.intOrNull ?: 0
                            val msg = runCatching { err["message"]!!.jsonPrimitive.content }.getOrNull().orEmpty()
                            when {
                                msg.contains("subscription", true) || msg.contains("premium", true) || msg.contains("подписк", true) ->
                                    throw SubscriptionRequired()
                                path != "/login" && code == 403 && (requireToken || msg.contains("login", true) || msg.contains("authorization", true)) ->
                                    throw H365TokenRejectedException(msg.ifBlank { "Authorization required" })
                                code == 404 -> throw ApiHttpError(404, "Не найдено на Hentai 365")
                                code == 409 -> throw ApiHttpError(409, msg.ifBlank { "Конфликт данных ($code)" })
                                else -> throw ApiHttpError(code, msg.ifBlank { "Ошибка сервера ($code)" })
                            }
                        }
                        AppJson.decodeFromJsonElement(ser, root["data"] ?: throw ApiError("Пустой ответ сервера"))
                    }
                }
            }
            if (sessionGen.get() != owner) throw ApiError("Сессия изменена")
            val err = result.exceptionOrNull()
            if (explicitToken == null && err is H365TokenRejectedException &&
                (requireToken || optionalToken) && !retriedToken && cookies.header().isNotEmpty()
            ) {
                retriedToken = true
                clearTokenIfMatches(token, owner)
                continue
            }
            if (explicitToken == null && err is H365TokenRejectedException) {
                clearTokenIfMatches(token, owner)
                throw ApiError("Войдите в аккаунт H365 заново")
            }
            return result.getOrThrow()
        }
    }

    /** Verifies a token from the main Anime 365 account against H365 without persisting it yet. */
    suspend fun fetchProfileForToken(token: String): Profile? {
        val clean = token.trim().takeIf { it.isNotBlank() } ?: return null
        val u = apiRequest("/me", ApiUser.serializer(), explicitToken = clean)
        if (!u.isLogined || u.id <= 0L) return null
        return resolveProfile(u)
    }

    /** Exchanges web login cookies for an API token + profile without mutating H365's stored cookies/token. */
    suspend fun fetchTokenAndProfileForCookies(cookieHeader: String): Pair<String, Profile>? {
        val clean = cookieHeader.trim().takeIf { it.isNotBlank() } ?: return null
        val tok = runCatchingCancellable {
            mirrored { base ->
                val url = "$base/api/accessToken".toHttpUrl().newBuilder()
                    .addQueryParameter("app", Anime365.APP_ID)
                    .build()
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("Cookie", clean)
                    .build()
                withContext(Dispatchers.IO) {
                    noCookieHttp.newCall(req).await().use { r ->
                        val raw = r.body?.string().orEmpty()
                        if (isHtmlResponse(raw)) throw H365MirrorBlockedException("HTML response")
                        if (!r.isSuccessful) return@use null
                        val root = runCatching { AppJson.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return@use null
                        val data = root["data"] ?: return@use null
                        AppJson.decodeFromJsonElement(AccessTokenData.serializer(), data).accessToken.takeIf { it.isNotBlank() }
                    }
                }
            }
        }.getOrNull() ?: return null
        val profile = runCatchingCancellable { fetchProfileForToken(tok) }.getOrNull() ?: return null
        return tok to profile
    }

    private fun parseSetCookies(headers: List<String>, into: MutableMap<String, String>) {
        headers.forEach { raw ->
            val pair = raw.substringBefore(';').trim()
            if ('=' !in pair) return@forEach
            val name = pair.substringBefore('=').trim()
            val value = pair.substringAfter('=').trim()
            if (name.isEmpty()) return@forEach
            if (value.isEmpty() || value == "deleted") into.remove(name) else into[name] = value
        }
    }

    private suspend fun loginWebCookiesIsolated(email: String, password: String): String = mirrored { base ->
        withContext(Dispatchers.IO) {
            val jar = LinkedHashMap<String, String>()
            noCookieHttp.newCall(Request.Builder().url("$base/users/login").build()).await().use { r ->
                parseSetCookies(r.headers("Set-Cookie"), jar)
                r.body?.string()
            }
            val rawCsrf = jar["csrf"] ?: return@withContext ""
            val csrf = java.net.URLDecoder.decode(rawCsrf, "UTF-8")
            val body = FormBody.Builder()
                .add("LoginForm[username]", email)
                .add("LoginForm[password]", password)
                .add("dynpage", "1")
                .add("yt0", "")
                .add("csrf", csrf)
                .build()
            val cookieHdr = jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
            noCookieHttp.newCall(
                Request.Builder().url("$base/users/login").header("Cookie", cookieHdr).post(body).build(),
            ).await().use { r ->
                parseSetCookies(r.headers("Set-Cookie"), jar)
                r.body?.string()
            }
            jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
        }
    }

    suspend fun login(email: String, password: String, expectedGen: Long = sessionGen.get()): Profile {
        val clean = email.trim()
        val data = try {
            apiRequest(
                "/login",
                AccessTokenData.serializer(),
                queryParams = mapOf("app" to Anime365.APP_ID, "email" to clean, "password" to password),
            )
        } catch (e: ApiHttpError) {
            if (e.code == 403 || e.message?.contains("Wrong E-mail", true) == true || e.message?.contains("Неверн", true) == true) {
                throw InvalidCredentials()
            }
            throw e
        } catch (e: ApiError) {
            if (e.message?.contains("Wrong E-mail", true) == true || e.message?.contains("Неверн", true) == true) {
                throw InvalidCredentials()
            }
            throw e
        }
        val token = data.accessToken.takeIf { it.isNotBlank() } ?: throw ApiError("Не удалось войти")
        if (sessionGen.get() != expectedGen) throw ApiError("Операция отменена")
        val profile = fetchProfileForToken(token) ?: throw ApiError("Не получилось получить профиль")
        val committed = synchronized(authStateLock) {
            if (sessionGen.get() != expectedGen) false
            else {
                cookies.clear()
                saveTokenLocked(token)
                true
            }
        }
        if (!committed) throw ApiError("Операция отменена")
        runCatchingCancellable { loginWebCookiesIsolated(clean, password) }
            .onSuccess { header ->
                if (header.isNotEmpty()) {
                    synchronized(authStateLock) {
                        if (sessionGen.get() == expectedGen) cookies.import(header)
                    }
                }
            }
        return profile
    }

    private suspend fun resolveProfile(u: ApiUser): Profile {
        val subUntil = if (u.isPremium) u.premiumUntil?.let { SitePages.parseSubscriptionUntil(it) } else null
        val avatar = (u.avatarUrl ?: u.avatar)?.takeIf { it.isNotBlank() }?.let { raw ->
            mirrored { base -> normalizeH365PosterUrl(SitePages.resolve(base, raw)) }
        } ?: runCatchingCancellable {
            mirrored { base ->
                val req = Request.Builder().url("$base/users/${u.id}?dynpage=1").build()
                normalizeH365PosterUrl(SitePages.publicAvatar(requestText(noCookieHttp, req, allow4xx = false), base))
            }
        }.getOrNull()
        return Profile(u.id, u.name.ifBlank { "Профиль" }, avatar, u.isPremium, subUntil)
    }

    /** Returns profile or null when confirmed signed out; propagates transient network/server failures. */
    suspend fun fetchProfile(): Profile? {
        if (!hasSession()) return null
        if (accessToken.isNullOrBlank() && cookies.header().isNotEmpty()) {
            runCatchingCancellable { ensureAccessToken() }
        }
        val u = try {
            apiRequest("/me", ApiUser.serializer(), optionalToken = true)
        } catch (e: H365TokenRejectedException) {
            return null
        } catch (e: ApiHttpError) {
            if (e.code == 401 || e.code == 403) return null
            throw e
        }
        if (!u.isLogined || u.id <= 0L) return null
        return resolveProfile(u)
    }

    suspend fun profile(): Profile? = runCatchingCancellable { fetchProfile() }.getOrNull()

    suspend fun catalog(
        query: String = "",
        offset: Int = 0,
        limit: Int = 30,
        type: String? = null,
        airing: Boolean = false,
        year: Int? = null,
        genre: Int? = null,
        genreIds: Set<Int> = emptySet(),
    ): List<Series> {
        val q = buildMap {
            put("fields", Anime365.CARD_FIELDS)
            put("limit", limit.toString())
            put("offset", offset.toString())
            if (query.isNotBlank()) put("query", query.trim())
            type?.takeIf { it.isNotBlank() }?.let { put("type", it) }
            if (airing) put("isAiring", "1")
            year?.let { put("year", it.toString()) }
            val genres = genreIds.filter { it > 0 }.sorted().ifEmpty { listOfNotNull(genre?.takeIf { it > 0 }) }
            when {
                genres.size == 1 -> put("chips", "genre=${genres.first()}")
                genres.size > 1 -> put("chips", "genre@=${genres.joinToString(",")};genre_op=and")
            }
        }
        return apiRequest("/series", listSer, queryParams = q).map { it.normalizedH365() }
    }

    suspend fun cards(ids: List<Long>): List<Series> = coroutineScope {
        ids.distinct().chunked(40).map { chunk ->
            async {
                reqGate.withPermit {
                    runCatchingCancellable {
                        val qs = buildString {
                            append("fields=").append(Anime365.CARD_FIELDS)
                            append("&limit=").append(chunk.size)
                            chunk.forEach { append("&id[]=").append(it) }
                        }
                        apiRequest("/series?$qs", listSer).map { it.normalizedH365() }
                    }.getOrDefault(emptyList())
                }
            }
        }.awaitAll().flatten()
    }

    suspend fun series(id: Long, force: Boolean = false): Series = seriesCache.getOrFetch(id, force) {
        apiRequest("/series/$id", Series.serializer()).normalizedH365()
    }

    suspend fun episode(id: Long): Episode = apiRequest("/episodes/$id", Episode.serializer())

    suspend fun translationsBySeries(seriesId: Long, force: Boolean = false): List<Translation> =
        translationsCache.getOrFetch(seriesId, force) {
            val out = ArrayList<Translation>()
            val seen = HashSet<Long>()
            var afterId = 0L
            var pages = 0
            while (pages < 25) {
                pages++
                val q = buildMap {
                    put("seriesId", seriesId.toString())
                    put("isActive", "1")
                    put("limit", "1000")
                    put("fields", TRANSLATION_FIELDS)
                    if (afterId > 0L) put("afterId", afterId.toString())
                }
                val page = apiRequest("/translations", trListSer, queryParams = q)
                val fresh = page.filter { it.id > afterId && seen.add(it.id) }
                if (fresh.isEmpty()) break
                out += fresh
                val lastId = fresh.maxOf { it.id }
                if (page.size < 1000 || lastId <= afterId) break
                afterId = lastId
            }
            out
        }

    suspend fun airedEpisodeCount(seriesId: Long, force: Boolean = false): Int {
        if (!force) {
            peekSeries(seriesId)?.episodes?.let { return countAiredEpisodes(it) }
        }
        return airedCountCache.getOrFetch(seriesId, force = force) {
            val fields = "id,episodeType,episodeInt,isActive"
            val out = ArrayList<Episode>()
            var offset = 0
            while (offset < 5000) {
                val q = mapOf(
                    "seriesId" to seriesId.toString(),
                    "isActive" to "1",
                    "limit" to "1000",
                    "offset" to offset.toString(),
                    "fields" to fields,
                )
                val page = apiRequest("/episodes", epListSer, queryParams = q)
                out += page
                if (page.size < 1000) break
                offset += page.size
            }
            countAiredEpisodes(out)
        }
    }

    suspend fun recentTranslations(type: String? = null, limit: Int = 30, offset: Int = 0): List<Translation> {
        val q = buildMap {
            put("limit", limit.toString())
            put("offset", offset.toString())
            put("fields", RELEASE_FIELDS)
            if (!type.isNullOrBlank()) put("type", type)
        }
        return apiRequest("/translations", trListSer, queryParams = q)
            .map { tr -> tr.copy(series = tr.series?.normalizedH365()) }
            .filter { it.shown && it.series != null }
    }

    suspend fun embed(translationId: Long): Embed =
        apiRequest("/translations/embed/$translationId", Embed.serializer(), requireToken = true)

    suspend fun allLists(status: ListStatus? = null): List<ListEntry> {
        val out = ArrayList<ListEntry>()
        var offset = 0
        val pageLimit = 100
        while (offset < 2000) {
            val q = buildMap {
                put("limit", pageLimit.toString())
                put("offset", offset.toString())
                if (status != null) put("status", status.apiName)
            }
            val page = apiRequest("/me/anime-list", apiListEntries, requireToken = true, queryParams = q)
            page.forEach { out += it.toListEntry() }
            if (page.size < pageLimit) break
            offset += page.size
        }
        return out
    }

    suspend fun setListRecord(
        seriesId: Long,
        status: ListStatus?,
        watched: Int,
        score: Int?,
        existsHint: Boolean = true,
    ): ListEntry? {
        if (status == null) {
            try {
                apiRequest("/me/anime-list/$seriesId", JsonElement.serializer(), method = "DELETE", requireToken = true)
            } catch (e: ApiHttpError) {
                if (e.code != 404) throw e
            }
            return null
        }
        val patchBody = buildJsonObject {
            put("status", status.apiName)
            put("episodes", watched.coerceAtLeast(0))
            if (score != null && score in 1..10) put("score", score) else put("score", 0)
        }.toString()
        val postBody = buildJsonObject {
            put("seriesId", seriesId)
            put("status", status.apiName)
            put("episodes", watched.coerceAtLeast(0))
            if (score != null && score in 1..10) put("score", score) else put("score", 0)
        }.toString()
        val saved = if (existsHint) {
            try {
                apiRequest("/me/anime-list/$seriesId", AnimeListEntry.serializer(), method = "PATCH", requireToken = true, jsonBody = patchBody)
            } catch (e: ApiHttpError) {
                if (e.code != 404) throw e
                apiRequest("/me/anime-list", AnimeListEntry.serializer(), method = "POST", requireToken = true, jsonBody = postBody)
            }
        } else {
            try {
                apiRequest("/me/anime-list", AnimeListEntry.serializer(), method = "POST", requireToken = true, jsonBody = postBody)
            } catch (e: ApiHttpError) {
                if (e.code != 409) throw e
                apiRequest("/me/anime-list/$seriesId", AnimeListEntry.serializer(), method = "PATCH", requireToken = true, jsonBody = patchBody)
            }
        }
        return saved.toListEntry()
    }

    suspend fun markWatched(translationId: Long): ListEntry? =
        apiRequest(
            "/translations/$translationId/watched",
            WatchedResult.serializer(),
            method = "POST",
            requireToken = true,
        ).userRate?.toListEntry()
}

/** Main-thread requests arriving during a batch are folded into one follow-up pass. */
internal class AiredPasses {
    private var next: Boolean? = null

    fun request(onlyMissing: Boolean) {
        next = (next ?: true) && onlyMissing
    }

    suspend fun drain(count: suspend (onlyMissing: Boolean) -> Unit) {
        while (true) {
            val missing = next ?: return
            next = null
            count(missing)
        }
    }
}

class H365Vault(
    private val app: Application,
    http: OkHttpClient,
    private val scope: CoroutineScope,
    private val mainTokenProvider: suspend () -> String? = { null },
    val mainAccount: StateFlow<AccountState> = MutableStateFlow(AccountState.SignedOut),
    private val online: StateFlow<Boolean> = MutableStateFlow(true),
) {
    private val sessionGen = AtomicLong(0L)
    val generation: Long get() = sessionGen.get()
    val prefs = H365Prefs(app)
    val api = H365Api(app, http, prefs, sessionGen)

    val unlocked: StateFlow<Boolean> = prefs.unlocked.stateIn(scope, SharingStarted.Eagerly, false)
    val flagSecure: StateFlow<Boolean> = prefs.flagSecure.stateIn(scope, SharingStarted.Eagerly, true)
    val blurPosters: StateFlow<Boolean> = prefs.blurPosters.stateIn(scope, SharingStarted.Eagerly, false)
    val autoLockOnBackground: StateFlow<Boolean> = prefs.autoLockOnBackground.stateIn(scope, SharingStarted.Eagerly, true)
    val quickEntry: StateFlow<Boolean> = prefs.quickEntry.stateIn(scope, SharingStarted.Eagerly, false)
    val history: StateFlow<List<WatchEntry>> = prefs.history.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val picks: StateFlow<Map<String, String>> = prefs.picks.stateIn(scope, SharingStarted.Eagerly, emptyMap())
    val recentSearches: StateFlow<List<String>> = prefs.recentSearches.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val favorites: StateFlow<List<SavedAnime>> = prefs.favorites.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val favouriteStudios: StateFlow<Set<String>> = prefs.favouriteStudios.stateIn(scope, SharingStarted.Eagerly, emptySet())

    private val _account = MutableStateFlow<AccountState>(AccountState.Unknown)
    val account: StateFlow<AccountState> = _account

    private val _listsState = MutableStateFlow(ListsState())
    val listsState: StateFlow<ListsState> = _listsState

    private val _lists = MutableStateFlow<Map<Long, ListEntry>>(emptyMap())
    val lists: StateFlow<Map<Long, ListEntry>> = _lists

    private val mutationGen = AtomicLong(0L)
    private val mutatedAtGen = ConcurrentHashMap<Long, Long>()
    private val pendingMutations = ConcurrentHashMap<Long, Int>()
    private val seriesLocks = ConcurrentHashMap<Long, Mutex>()

    private var accountJob: Job? = null
    private var listsJob: Job? = null
    private var cardsJob: Job? = null
    private var airedJob: Job? = null
    private var watchJob: Job? = null
    private var confirmedOwner: Long? = null
    private val reqGate = Semaphore(3)

    private fun lockFor(seriesId: Long): Mutex = seriesLocks.getOrPut(seriesId) { Mutex() }
    init {
        scope.launch {
            online.collect { connected ->
                if (!connected) return@collect
                if (confirmedOwner == null && _account.value is AccountState.SignedIn && accountJob?.isActive != true) {
                    refreshAccount()
                } else syncWatches()
            }
        }
    }
    private fun adjustPending(seriesId: Long, delta: Int) {
        pendingMutations.compute(seriesId) { _, cur ->
            val next = (cur ?: 0) + delta
            if (next <= 0) null else next
        }
    }

    /** Prevents auto-lock from closing H365 when handing off directly into PlayerActivity. */
    @Volatile var launchingPlayer: Boolean = false
    /** Set by private PlayerActivity when auto-locking on background so H365RootScreen exits on resume. */
    @Volatile var autoLockedFromPlayer: Boolean = false

    val imageLoader: ImageLoader by lazy {
        ImageLoader.Builder(app)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { api.imageHttp })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(app, 0.10).build() }
            .diskCachePolicy(CachePolicy.DISABLED)
            .crossfade(160)
            .build()
    }

    fun clearImageMemoryCache() {
        runCatching { imageLoader.memoryCache?.clear() }
    }

    suspend fun unlock() {
        prefs.setUnlocked(true)
    }

    private suspend fun publishProfile(profile: Profile, owner: Long): Boolean {
        prefs.saveAccount(profile) { sessionGen.get() == owner }
        if (sessionGen.get() != owner) return false
        if (confirmedOwner != null && confirmedOwner != profile.id) clearListsState()
        _account.value = AccountState.SignedIn(profile)
        confirmedOwner = profile.id
        refreshLists(countAiredNow = true)
        syncWatches()
        return true
    }

    fun refreshAccount() {
        accountJob?.cancel()
        val startGen = sessionGen.get()
        accountJob = scope.launch {
            if (!api.hasSession()) {
                if (!prefs.manualLogout.first()) {
                    val token = runCatchingCancellable { mainTokenProvider() }.getOrNull()
                    if (!token.isNullOrBlank()) {
                        val adopted = runCatchingCancellable { api.fetchProfileForToken(token) }.getOrNull()
                        if (sessionGen.get() != startGen) return@launch
                        if (adopted != null) {
                            if (!api.commitTokenIfCurrent(token, startGen)) return@launch
                            publishProfile(adopted, startGen)
                            return@launch
                        }
                    }
                }
                if (sessionGen.get() != startGen) return@launch
                _account.value = AccountState.SignedOut
                clearListsState()
                return@launch
            }
            val saved = prefs.profile.first()
            if (sessionGen.get() != startGen) return@launch
            saved?.let { _account.value = AccountState.SignedIn(it) }
            runCatchingCancellable { api.fetchProfile() }
                .onSuccess { p ->
                    if (sessionGen.get() != startGen) return@launch
                    if (p != null) {
                        publishProfile(p, startGen)
                    } else {
                        _account.value = AccountState.SignedOut
                        clearListsState()
                    }
                }
                .onFailure {
                    // Transient network failure: keep cached profile if available instead of signing out (S5).
                    if (sessionGen.get() != startGen) return@launch
                    if (saved == null) _account.value = AccountState.SignedOut
                }
        }
    }

    suspend fun linkMainAccount(): Result<Profile> {
        val startGen = api.beginLogin()
        accountJob?.cancel()
        val token = runCatchingCancellable { mainTokenProvider() }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: return Result.failure(ApiError("Основной аккаунт Anime 365 не авторизован"))
        val p = runCatchingCancellable { api.fetchProfileForToken(token) }.getOrNull()
            ?: return Result.failure(ApiError("Не удалось подтвердить сессию на Hentai 365"))
        if (!api.commitTokenIfCurrent(token, startGen)) return Result.failure(ApiError("Операция отменена"))
        if (!publishProfile(p, startGen)) return Result.failure(ApiError("Операция отменена"))
        return Result.success(p)
    }

    suspend fun login(email: String, password: String): Profile {
        val startGen = api.beginLogin()
        accountJob?.cancel()
        val p = api.login(email, password, expectedGen = startGen)
        if (!publishProfile(p, startGen)) throw ApiError("Операция отменена")
        return p
    }

    suspend fun adoptWebCookies(cookieHeader: String): Profile? {
        val startGen = api.beginLogin()
        accountJob?.cancel()
        val pair = api.fetchTokenAndProfileForCookies(cookieHeader) ?: return null
        val (tok, p) = pair
        if (!api.commitCookiesAndTokenIfCurrent(cookieHeader, tok, startGen)) return null
        if (!publishProfile(p, startGen)) return null
        return p
    }

    fun logout() {
        val owner = api.invalidateSession()
        clearH365WebData()
        accountJob?.cancel()
        _account.value = AccountState.SignedOut
        clearListsState()
        scope.launch {
            prefs.saveAccount(null) { sessionGen.get() == owner }
        }
    }

    private fun clearListsState() {
        confirmedOwner = null
        watchJob?.cancel()
        listsJob?.cancel()
        cardsJob?.cancel()
        airedJob?.cancel()
        mutatedAtGen.clear()
        pendingMutations.clear()
        _lists.value = emptyMap()
        _listsState.value = ListsState()
    }

    fun refreshLists(countAiredNow: Boolean = false, forceAired: Boolean = false) {
        if (!api.hasSession()) return
        if (listsJob?.isActive == true) return
        val ownerGen = sessionGen.get()
        val startMutGen = mutationGen.get()
        val pendingAtStart = pendingMutations.keys.toSet()
        _listsState.update { it.copy(loading = true) }
        listsJob = scope.launch {
            runCatchingCancellable { api.allLists() }
                .onSuccess { entries ->
                    if (sessionGen.get() != ownerGen) return@launch
                    val known = _listsState.value.titles
                    val fetched = LinkedHashMap<Long, ListedTitle>(entries.size)
                    entries.forEach { e ->
                        val old = known[e.seriesId]
                        val card = old?.series ?: api.peekSeries(e.seriesId)?.copy(episodes = null, descriptions = null)
                        fetched[e.seriesId] = ListedTitle(e, card, old?.aired)
                    }
                    val merged = mergeRefreshedLists(
                        fetched, known, startMutGen, mutationGen.get(), mutatedAtGen, pendingAtStart + pendingMutations.keys,
                    )
                    _lists.value = merged.mapValues { it.value.entry }
                    _listsState.update {
                        it.copy(loading = false, loaded = true, error = null, titles = merged, updatedAt = System.currentTimeMillis())
                    }
                    hydrateCards(ownerGen)
                    if (countAiredNow) countWatchingAired(ownerGen, onlyMissing = false, force = forceAired)
                }
                .onFailure { err ->
                    if (sessionGen.get() != ownerGen) return@launch
                    _listsState.update { it.copy(loading = false, error = err.message) }
                }
        }
    }

    fun refreshListsIfStale(maxAgeMs: Long = 120_000L) {
        val st = _listsState.value
        if (!st.loading && System.currentTimeMillis() - st.updatedAt > maxAgeMs) refreshLists(countAiredNow = true)
    }

    private fun hydrateCards(ownerGen: Long) {
        if (cardsJob?.isActive == true) return
        cardsJob = scope.launch {
            val tried = HashSet<Long>()
            while (api.hasSession() && sessionGen.get() == ownerGen) {
                val ids = _listsState.value.titles.values
                    .filter { it.series == null && it.entry.seriesId !in tried }
                    .map { it.entry.seriesId }
                    .take(120)
                if (ids.isEmpty()) break
                tried.addAll(ids)
                val cards = api.cards(ids)
                if (sessionGen.get() != ownerGen || cards.isEmpty()) break
                var needsAired = false
                _listsState.update { s ->
                    val updated = LinkedHashMap(s.titles)
                    cards.forEach { card ->
                        val t = updated[card.id] ?: return@forEach
                        if (t.series == null) {
                            updated[card.id] = t.copy(series = card)
                            if (card.airing && t.status == ListStatus.Watching && t.aired == null) {
                                needsAired = true
                            }
                        }
                    }
                    s.copy(titles = updated)
                }
                if (needsAired) countWatchingAired(ownerGen, onlyMissing = true, force = false)
            }
        }
    }

    private val airedPasses = AiredPasses()
    private fun countWatchingAired(ownerGen: Long, onlyMissing: Boolean = false, force: Boolean = false) {
        airedPasses.request(onlyMissing)
        if (force) airedJob?.cancel()
        else if (airedJob?.isActive == true) return
        airedJob = scope.launch {
            airedPasses.drain { missingOnly ->
                if (generation != ownerGen) return@drain
                val targets = _listsState.value.titles.values.filter {
                    it.airing && it.status == ListStatus.Watching && (!missingOnly || it.aired == null)
                }
                countBatch(targets, ownerGen, force)
            }
        }
    }

    private suspend fun countBatch(targets: List<ListedTitle>, ownerGen: Long, force: Boolean) {
        targets.chunked(6).forEach { chunk ->
            if (sessionGen.get() != ownerGen) return
            val batch = ConcurrentHashMap<Long, Int>()
            coroutineScope {
                chunk.map { t ->
                    async {
                        reqGate.withPermit {
                            runCatchingCancellable { api.airedEpisodeCount(t.entry.seriesId, force = force) }.getOrNull()
                        }?.let { n -> batch[t.entry.seriesId] = n }
                    }
                }.awaitAll()
            }
            if (sessionGen.get() != ownerGen) return
            if (batch.isNotEmpty()) {
                _listsState.update { s ->
                    val updated = LinkedHashMap(s.titles)
                    batch.forEach { (id, n) ->
                        val cur = updated[id] ?: return@forEach
                        updated[id] = cur.copy(aired = n)
                    }
                    s.copy(titles = updated)
                }
            }
        }
    }

    suspend fun updateList(
        seriesId: Long,
        status: ListStatus?,
        watched: Int,
        score: Int?,
        series: Series? = null,
        title: String = "",
    ): Result<Unit> = writeList(seriesId, status, watched, score, series, title, increment = false)

    suspend fun bump(seriesId: Long) = writeList(seriesId, null, 0, null, null, "", increment = true)

    private suspend fun writeList(
        seriesId: Long, requested: ListStatus?, episodes: Int, rating: Int?, series: Series?, title: String, increment: Boolean,
    ): Result<Unit> {
        val ownerGen = sessionGen.get()
        return scope.async {
            lockFor(seriesId).withLock {
                if (sessionGen.get() != ownerGen) return@withLock Result.failure(ApiError("Сессия изменена"))
                val before = _listsState.value.titles[seriesId]
                if (increment && before == null) return@withLock Result.failure(ApiError("Тайтл не в списке"))
                val watched = if (increment && before != null) minOf(before.entry.watched + 1, before.total ?: Int.MAX_VALUE) else episodes
                val status = if (increment && before != null) {
                    if (!before.airing && before.total == watched) ListStatus.Completed else before.status
                } else requested
                val score = if (increment) before?.entry?.score else rating
                val beforeEntry = _lists.value[seriesId]
                val existsHint = before != null
                val gen = mutationGen.incrementAndGet()
                mutatedAtGen[seriesId] = gen
                adjustPending(seriesId, +1)

                // Optimistic local update
                if (status == null) {
                    _lists.value = _lists.value - seriesId
                    _listsState.update { it.copy(titles = it.titles - seriesId) }
                } else {
                    val optEntry = (before?.entry ?: ListEntry(seriesId, series?.title ?: title, 0, series?.numberOfEpisodes?.takeIf { it > 0 }, null))
                        .copy(status = status, watched = watched, score = score)
                    val optSeries = before?.series ?: series?.copy(episodes = null, descriptions = null)
                    _lists.value = _lists.value + (seriesId to optEntry)
                    _listsState.update {
                        it.copy(titles = it.titles + (seriesId to ListedTitle(optEntry, optSeries, before?.aired)))
                    }
                }

                try {
                    val saved = api.setListRecord(seriesId, status, watched, score, existsHint = existsHint)
                    if (sessionGen.get() != ownerGen) return@withLock Result.failure(ApiError("Сессия изменена"))
                    if (status == null) {
                        _lists.value = _lists.value - seriesId
                        _listsState.update { it.copy(titles = it.titles - seriesId) }
                    } else if (saved != null) {
                        val cur = _listsState.value.titles[seriesId]
                        _lists.value = _lists.value + (seriesId to saved)
                        _listsState.update {
                            it.copy(titles = it.titles + (seriesId to ListedTitle(saved, cur?.series ?: series, cur?.aired)))
                        }
                    }
                    // A queued mark from before a manual delete or rewind must not undo the newer choice.
                    if (status == null || watched < (beforeEntry?.watched ?: 0)) {
                        val owner = confirmedOwner
                        runCatchingCancellable {
                            prefs.editWatches({ generation == ownerGen }) { queue ->
                                queue.filterNot { it.owner == owner && it.series == seriesId }
                            }
                        }
                    }
                    Result.success(Unit)
                } catch (c: kotlinx.coroutines.CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    if (sessionGen.get() == ownerGen) {
                        if (before != null) _listsState.update { s -> s.copy(titles = s.titles + (seriesId to before)) }
                        else _listsState.update { s -> s.copy(titles = s.titles - seriesId) }
                        if (beforeEntry != null) _lists.value = _lists.value + (seriesId to beforeEntry)
                        else _lists.value = _lists.value - seriesId
                    }
                    Result.failure(t)
                } finally {
                    if (generation == ownerGen) adjustPending(seriesId, -1)
                }
            }
        }.await()
    }

    private fun ownsWatch(owner: Long, gen: Long) = generation == gen &&
        (_account.value as? AccountState.SignedIn)?.profile?.id == owner && api.hasSession()

    suspend fun queueWatched(owner: Long, gen: Long, series: Long, translation: Long): Boolean {
        if (!ownsWatch(owner, gen)) return false
        val mark = PendingH365Watch(owner, series, translation)
        return runCatchingCancellable {
            prefs.editWatches({ ownsWatch(owner, gen) }) { it + mark }
            syncWatches()
            true
        }.getOrDefault(false)
    }

    /** Persist first. A player closing or a temporary loss of connectivity must not drop a mark. */
    private fun syncWatches() {
        val owner = confirmedOwner ?: return
        val gen = generation
        if (!online.value || !ownsWatch(owner, gen) || watchJob?.isActive == true) return
        watchJob = scope.launch {
            var backoff = 5_000L
            while (online.value && ownsWatch(owner, gen)) {
                val pending = prefs.pendingWatches().filter { it.owner == owner }
                if (pending.isEmpty()) break
                var needsRefresh = false
                for (mark in pending) {
                    if (!online.value || !ownsWatch(owner, gen)) return@launch
                    lockFor(mark.series).withLock {
                        if (!ownsWatch(owner, gen) || mark !in prefs.pendingWatches()) return@withLock
                        if (!ownsWatch(owner, gen)) return@withLock
                        val id = mark.series
                        mutatedAtGen[id] = mutationGen.incrementAndGet()
                        adjustPending(id, +1)
                        try {
                            val sent = runCatchingCancellable { api.markWatched(mark.translation) }
                            if (!ownsWatch(owner, gen)) return@launch
                            val error = sent.exceptionOrNull()
                            if (error != null && !(error is ApiHttpError && error.code in listOf(404, 422))) return@withLock
                            val entry = sent.getOrNull()
                            if (entry != null && entry.seriesId == id) {
                                val cur = _listsState.value.titles[id]
                                _lists.value = _lists.value + (id to entry)
                                _listsState.update {
                                    it.copy(titles = it.titles + (id to ListedTitle(entry, cur?.series, cur?.aired)))
                                }
                            } else if (error == null) needsRefresh = true
                            runCatchingCancellable {
                                prefs.editWatches({ ownsWatch(owner, gen) }) { it - mark }
                            }
                        } finally {
                            if (generation == gen) adjustPending(id, -1)
                        }
                    }
                }
                if (!ownsWatch(owner, gen)) break
                if (needsRefresh) {
                    listsJob?.join()
                    if (ownsWatch(owner, gen)) refreshLists()
                }
                if (prefs.pendingWatches().none { it.owner == owner }) break
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(300_000L)
            }
        }
    }

    suspend fun wipeAll() {
        api.invalidateSession()
        accountJob?.cancel()
        _account.value = AccountState.SignedOut
        clearListsState()
        clearH365WebData()
        prefs.clearAll()
        clearImageMemoryCache()
        runCatching { app.cacheDir.resolve("h365_subs").deleteRecursively() }
    }
}
