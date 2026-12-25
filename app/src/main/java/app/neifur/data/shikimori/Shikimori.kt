package app.neifur.data.shikimori

import app.neifur.core.ApiError
import app.neifur.core.AppJson
import app.neifur.core.CoalescedCache
import app.neifur.core.awaitText
import app.neifur.core.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.ConcurrentHashMap

internal fun usablePoster(url: String?): String? = url?.trim()?.takeIf {
    val path = it.substringBefore('?').lowercase()
    path.isNotBlank() && "/missing" !in path && "/404/" !in path && "/images/404." !in path &&
        "not_found" !in path && "no_image" !in path && "placeholder" !in path
}

@Serializable
data class Poster(val originalUrl: String? = null, val mainUrl: String? = null, val main2xUrl: String? = null) {
    val card: String? get() = usablePoster(main2xUrl) ?: usablePoster(mainUrl) ?: usablePoster(originalUrl)
    val full: String? get() = usablePoster(originalUrl) ?: card
}

@Serializable
data class ScoreStat(val score: Int = 0, val count: Int = 0)

@Serializable
data class StatusStat(val status: String = "", val count: Int = 0)

@Serializable
data class Video(val kind: String? = null, val name: String? = null, val url: String? = null, val imageUrl: String? = null)

@Serializable
data class CharacterRef(val id: String = "", val name: String = "", val russian: String? = null, val poster: Poster? = null) {
    val label: String get() = russian?.takeIf { it.isNotBlank() } ?: name
}

@Serializable
data class CharacterRole(val rolesRu: List<String> = emptyList(), val rolesEn: List<String> = emptyList(), val character: CharacterRef? = null) {
    val isMain: Boolean get() = rolesEn.any { it.equals("Main", true) } || rolesRu.any { it.equals("Main", true) || it.startsWith("Главн") }
}

@Serializable
data class PersonRef(val id: String = "", val name: String = "", val russian: String? = null) {
    val label: String get() = russian?.takeIf { it.isNotBlank() } ?: name
}

@Serializable
data class PersonRole(val rolesRu: List<String> = emptyList(), val rolesEn: List<String> = emptyList(), val person: PersonRef? = null)

/** The heavy part of a title page, fetched separately so the page itself opens at once. */
data class AnimeCast(val characters: List<CharacterRole>, val staff: List<PersonRole>)

@Serializable
data class IncDate(val year: Int? = null, val month: Int? = null, val day: Int? = null) {
    fun format(): String? {
        val y = year ?: return null
        val months = listOf("янв.", "февр.", "марта", "апр.", "мая", "июня", "июля", "авг.", "сент.", "окт.", "нояб.", "дек.")
        val m = month?.let { months.getOrNull(it - 1) }
        return when {
            day != null && m != null -> "$day $m $y"
            m != null -> "${listOf("янв.", "февр.", "март", "апр.", "май", "июнь", "июль", "авг.", "сент.", "окт.", "нояб.", "дек.")[month!! - 1]} $y"
            else -> "$y"
        }
    }
}

@Serializable
data class Genre(val id: String = "", val russian: String? = null, val name: String? = null, val kind: String? = null) {
    val label: String get() = russian ?: name ?: ""
}

@Serializable
data class Studio(val id: String = "", val name: String = "")

@Serializable
data class Screenshot(val originalUrl: String? = null, val x332Url: String? = null)

@Serializable
data class RelatedRef(val id: String, val name: String = "", val russian: String? = null, val kind: String? = null,
                      val score: Double? = null, val status: String? = null, val episodes: Int = 0,
                      val episodesAired: Int = 0, val airedOn: IncDate? = null, val poster: Poster? = null)

@Serializable
data class Related(val relationKind: String? = null, val relationText: String? = null, val anime: RelatedRef? = null)

@Serializable
data class Anime(
    val id: String,
    val name: String = "",
    val russian: String? = null,
    val english: String? = null,
    val japanese: String? = null,
    val synonyms: List<String> = emptyList(),
    val kind: String? = null,
    val rating: String? = null,
    val score: Double? = null,
    val status: String? = null,
    val episodes: Int = 0,
    val episodesAired: Int = 0,
    val duration: Int? = null,
    val airedOn: IncDate? = null,
    val nextEpisodeAt: String? = null,
    val poster: Poster? = null,
    val genres: List<Genre> = emptyList(),
    val studios: List<Studio> = emptyList(),
    val franchise: String? = null,
    val description: String? = null,
    val related: List<Related> = emptyList(),
    val screenshots: List<Screenshot> = emptyList(),
    val origin: String? = null,
    val releasedOn: IncDate? = null,
    val scoresStats: List<ScoreStat> = emptyList(),
    val statusesStats: List<StatusStat> = emptyList(),
    val videos: List<Video> = emptyList(),
) {
    val title: String get() = russian?.takeIf { it.isNotBlank() } ?: name
    val year: Int? get() = airedOn?.year

    /** Episodes a viewer can expect to exist right now. */
    val availableEpisodes: Int
        get() = when (status) {
            "released" -> if (episodes > 0) episodes else episodesAired
            else -> episodesAired
        }
}

fun kindLabel(kind: String?): String = when (kind) {
    "tv" -> "TV сериал"; "movie" -> "Фильм"; "ova" -> "OVA"; "ona" -> "ONA"
    "special" -> "Спешл"; "tv_special" -> "TV спешл"; "music" -> "Клип"; "pv" -> "Промо"; "cm" -> "Реклама"
    null -> ""; else -> kind.uppercase()
}

fun statusLabel(status: String?): String = when (status) {
    "ongoing" -> "Онгоинг"; "released" -> "Вышло"; "anons" -> "Анонс"; else -> ""
}

private val DESC_LINK_REGEX = Regex("""\[\[(.*?)]]""")
private val DESC_SPOILER_REGEX = Regex("""\[spoiler[^]]*].*?\[/spoiler]""", RegexOption.DOT_MATCHES_ALL)
private val DESC_TAG_REGEX = Regex("""\[/?[a-zA-Z_*]+(?:=[^]]*)?]""")
private val DESC_CRLF_REGEX = Regex("""\r\n?""")
private val DESC_NL_REGEX = Regex("""\n{3,}""")

/** Shikimori descriptions use a BBCode dialect: `[character=1]Name[/character]`, `[[link]]`, `[i]`. */
fun cleanDescription(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return raw
        .replace(DESC_LINK_REGEX, "$1")
        .replace(DESC_SPOILER_REGEX, "")
        .replace(DESC_TAG_REGEX, "")
        .replace(DESC_CRLF_REGEX, "\n")
        .replace(DESC_NL_REGEX, "\n\n")
        .trim()
}

private val FRANCHISE_SKIP_KINDS = setOf("music", "cm", "pv")

/** Filters out music videos/ads and puts a franchise in chronological release order (unannounced/undated last). */
internal fun sortFranchiseEntries(raw: List<RelatedRef>): List<RelatedRef> = raw
    .filterNot { it.kind in FRANCHISE_SKIP_KINDS }
    .distinctBy { it.id }
    .sortedWith(
        compareBy<RelatedRef>(
            { it.airedOn?.year ?: Int.MAX_VALUE },
            { it.airedOn?.month ?: Int.MAX_VALUE },
            { it.airedOn?.day ?: Int.MAX_VALUE },
            { it.id.toLongOrNull() ?: Long.MAX_VALUE },
        )
    )

private fun shikimoriAbsoluteUrl(raw: String?): String? =
    raw?.trim()?.takeIf { it.isNotEmpty() }?.let { if (it.startsWith("/")) "https://shikimori.io$it" else it }

private fun JsonObject.str(key: String): String? =
    (get(key) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content

/** Parses Shikimori REST `/api/animes/{id}/similar` JSON into [Anime] cards, skipping music/CM/PV items. */
internal fun parseShikimoriSimilar(body: String, limit: Int = 12): List<Anime> {
    if (limit <= 0 || body.isBlank()) return emptyList()
    val arr = runCatching { AppJson.parseToJsonElement(body).jsonArray }.getOrNull() ?: return emptyList()
    return arr.mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        val id = obj.str("id")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val kind = obj.str("kind")
        if (kind in FRANCHISE_SKIP_KINDS) return@mapNotNull null
        val img = obj["image"] as? JsonObject
        val orig = shikimoriAbsoluteUrl(img?.str("original"))
        val prev = shikimoriAbsoluteUrl(img?.str("preview"))
        val airedYear = obj.str("aired_on")?.take(4)?.toIntOrNull()?.takeIf { it > 1900 }
        Anime(
            id = id,
            name = obj.str("name").orEmpty(),
            russian = obj.str("russian"),
            kind = kind,
            score = obj.str("score")?.toDoubleOrNull()?.takeIf { it > 0.0 },
            status = obj.str("status"),
            episodes = obj.str("episodes")?.toIntOrNull() ?: 0,
            episodesAired = obj.str("episodes_aired")?.toIntOrNull() ?: 0,
            airedOn = airedYear?.let { IncDate(year = it) },
            poster = if (orig != null || prev != null) Poster(originalUrl = orig, mainUrl = prev, main2xUrl = orig) else null,
        )
    }.distinctBy { it.id }.take(limit)
}

internal fun scheduleBatches(wanted: Set<Long>, have: Set<String>) =
    wanted.filter { it > 0 && it.toString() !in have }.chunked(50)

class ShikimoriApi(
    private val http: OkHttpClient,
    private val offlineCache: app.neifur.data.OfflineCache? = null,
) {
    private val endpoint = "https://shikimori.io/api/graphql"
    private val media = "application/json".toMediaType()
    private val detailCache = CoalescedCache<String, Anime>(64, 5 * 60_000L)
    private val castCache = CoalescedCache<String, AnimeCast>(64, 5 * 60_000L)
    private val franchiseCache = CoalescedCache<String, List<RelatedRef>>(64, 10 * 60_000L)
    private val studioCache = CoalescedCache<String, List<Anime>>(64, 10 * 60_000L)
    private val similarCache = CoalescedCache<String, List<Anime>>(64, 15 * 60_000L)
    @Volatile private var scheduleCache: Triple<Long, Set<Long>, List<Anime>>? = null
    private val scheduleLock = Mutex()

    // Shikimori allows 5 rps / 90 rpm. A small gate keeps bursts (home + detail + franchise) polite.
    private val gate = Mutex()
    private var lastCall = 0L
    @Volatile private var rateLimitUntilMs = 0L

    private suspend fun paceGate() {
        gate.withLock {
            val now = System.currentTimeMillis()
            val until = maxOf(lastCall + 230L, rateLimitUntilMs)
            val wait = until - now
            if (wait > 0L) delay(wait)
            lastCall = System.currentTimeMillis()
        }
    }

    private fun noteRateLimit(attempt: Int): Long {
        app.neifur.core.DebugLog.w("Shiki", "429 rate-limit (attempt $attempt)")
        val backoff = 900L * attempt
        rateLimitUntilMs = maxOf(rateLimitUntilMs, System.currentTimeMillis() + backoff)
        return backoff
    }

    private suspend fun query(q: String, vars: JsonObject? = null): JsonObject = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("query", q)
            if (vars != null) put("variables", vars)
        }.toString()
        var attempt = 0
        while (true) {
            paceGate()
            try {
                val text = http.newCall(
                    Request.Builder().url(endpoint).post(payload.toRequestBody(media)).build()
                ).awaitText()
                val root = runCatching { AppJson.parseToJsonElement(text) as? JsonObject }.getOrNull()
                    ?: throw ApiError("Shikimori ответил некорректно")
                root["errors"]?.let { errs ->
                    val msg = runCatching { (errs as? JsonArray)?.firstOrNull()?.jsonObject?.get("message")?.toString()?.trim('"') }.getOrNull()
                    throw ApiError("Shikimori: ${msg ?: "ошибка запроса"}")
                }
                return@withContext (root["data"] as? JsonObject) ?: throw ApiError("Shikimori вернул пустой ответ")
            } catch (e: app.neifur.core.HttpError) {
                if (e.code == 429 && attempt++ < 3) delay(noteRateLimit(attempt)) else throw e
            }
        }
        @Suppress("UNREACHABLE_CODE") error("unreachable")
    }

    private inline fun <reified T> JsonElement?.decodeList(): List<T> {
        val el = this ?: return emptyList()
        if (el is JsonNull) return emptyList()
        return runCatching { AppJson.decodeFromJsonElement<List<T>>(el) }.getOrDefault(emptyList())
    }

    fun peekDetail(id: String): Anime? = detailCache.peek(id)
    fun peekCast(id: String): AnimeCast? = castCache.peek(id)
    fun peekFranchise(name: String): List<RelatedRef>? =
        name.trim().replace("\"", "").takeIf { it.isNotEmpty() }?.let { franchiseCache.peek(it) }
    fun peekSimilar(malId: Long, limit: Int = 12): List<Anime>? =
        if (malId <= 0L || limit <= 0) emptyList() else similarCache.peek("$malId:$limit")

    suspend fun detail(id: String): Anime = detailCache.getOrFetch(id) {
        val d = query(
            """
            { animes(ids: "$id", limit: 1, censored: false) {
                id name russian english japanese synonyms kind rating score status episodes episodesAired duration
                airedOn { year month day } releasedOn { year month day } nextEpisodeAt franchise description origin
                scoresStats { score count } statusesStats { status count }
                videos { kind name url imageUrl }
                poster { originalUrl mainUrl main2xUrl }
                genres { id russian kind } studios { id name }
                screenshots { originalUrl x332Url }
                related { relationKind relationText anime { id name russian kind score status episodes episodesAired
                  airedOn { year } poster { originalUrl mainUrl main2xUrl } } }
            } }
            """.trimIndent()
        )
        d["animes"].decodeList<Anime>().firstOrNull() ?: throw ApiError("Тайтл не найден")
    }

    /** Batch-fetches light duration, studios, origin, and franchise metadata for up to 50 MAL IDs per call. */
    suspend fun wrappedBatch(malIds: List<Long>): List<Anime> {
        val clean = malIds.filter { it > 0L }.distinct().take(50)
        if (clean.isEmpty()) return emptyList()
        val ids = clean.joinToString(",")
        val d = query(
            """
            { animes(ids: "$ids", limit: ${clean.size}, censored: false) {
                id duration kind origin franchise
                studios { id name }
            } }
            """.trimIndent()
        )
        return d["animes"].decodeList<Anime>()
    }

    suspend fun cast(id: String): AnimeCast = castCache.getOrFetch(id) {
        val d = query(
            """
            { animes(ids: "$id", limit: 1, censored: false) {
                characterRoles { rolesRu rolesEn character { id name russian poster { mainUrl main2xUrl } } }
                personRoles { rolesRu rolesEn person { id name russian } }
            } }
            """.trimIndent()
        )
        val a = (d["animes"] as? JsonArray)?.firstOrNull() as? JsonObject
            ?: return@getOrFetch AnimeCast(emptyList(), emptyList())
        val chars = a["characterRoles"].decodeList<CharacterRole>().filter { it.character != null }
            .sortedByDescending { it.isMain }.take(24)
        val staff = a["personRoles"].decodeList<PersonRole>().filter { it.person != null }
        AnimeCast(chars, staff)
    }

    /** Chronological list of anime entries belonging to a Shikimori franchise slug (excluding music/CM/PV). */
    suspend fun franchise(name: String): List<RelatedRef> {
        val clean = name.trim().replace("\"", "")
        if (clean.isEmpty()) return emptyList()
        return franchiseCache.getOrFetch(clean) {
            val d = query(
                """
                { animes(franchise: "$clean", limit: 30, censored: false) {
                    id name russian kind score status episodes episodesAired
                    airedOn { year month day } poster { originalUrl mainUrl main2xUrl }
                } }
                """.trimIndent()
            )
            sortFranchiseEntries(d["animes"].decodeList<RelatedRef>())
        }
    }

    /** Popular anime by a Shikimori studio ID (excluding music/CM/PV). */
    suspend fun byStudio(studioId: String, limit: Int = 40): List<Anime> {
        val clean = studioId.trim().replace("\"", "")
        if (clean.isEmpty()) return emptyList()
        return studioCache.getOrFetch("$clean:$limit") {
            val d = query(
                """
                { animes(studio: "$clean", order: popularity, limit: $limit, censored: false) {
                    id name russian kind score status episodes episodesAired
                    airedOn { year } poster { originalUrl mainUrl main2xUrl }
                } }
                """.trimIndent()
            )
            d["animes"].decodeList<Anime>()
                .filterNot { it.kind in FRANCHISE_SKIP_KINDS }
                .distinctBy { it.id }
        }
    }

    suspend fun cachedSchedule(): List<Anime>? =
        scheduleCache?.third ?: offlineCache?.readSchedule()?.animes

    /** Currently airing anime with their next episode timestamps; merges any extra MAL IDs from the user's lists. */
    suspend fun ongoingSchedule(
        extraMalIds: List<Long> = emptyList(),
        forceRefresh: Boolean = false,
        onPartial: () -> Unit = {},
    ): List<Anime> {
        val wanted = extraMalIds.filter { it > 0L }.toSet()
        if (!forceRefresh) {
            val now = System.currentTimeMillis()
            scheduleCache?.takeIf { now - it.first < 15 * 60_000L && wanted.all { id -> id in it.second } }
                ?.let { return it.third }
        }
        return scheduleLock.withLock {
            if (!forceRefresh) {
                val now = System.currentTimeMillis()
                scheduleCache?.takeIf { now - it.first < 15 * 60_000L && wanted.all { id -> id in it.second } }
                    ?.let { return@withLock it.third }
            }
            val fields = """
                id name russian kind rating score status episodes episodesAired nextEpisodeAt
                airedOn { year } poster { originalUrl mainUrl main2xUrl }
            """.trimIndent()
            runCatchingCancellable {
                val popularRows = query("""{ animes(status: "ongoing", order: popularity, limit: 50, censored: false) { $fields } }""")["animes"]
                    ?: error("Нет данных расписания")
                val popular = AppJson.decodeFromJsonElement<List<Anime>>(popularRows)
                    .filterNot { it.rating.equals("rx", ignoreCase = true) }
                val have = popular.mapTo(HashSet()) { it.id }
                val extra = mutableListOf<Anime>()
                val processed = wanted.filterTo(mutableSetOf()) { it.toString() in have }
                for (batch in scheduleBatches(wanted, have)) {
                    val page = runCatchingCancellable {
                        val ids = batch.joinToString(",")
                        val rows = query("""{ animes(ids: "$ids", limit: ${batch.size}, censored: false) { $fields } }""")["animes"]
                            ?: error("Нет данных расписания")
                        AppJson.decodeFromJsonElement<List<Anime>>(rows)
                    }.getOrNull() ?: break
                    extra += page.filterNot { it.rating.equals("rx", ignoreCase = true) }
                    processed += page.mapNotNull { it.id.toLongOrNull() }.filter { it in batch }
                }
                if (processed.size < wanted.size) {
                    onPartial()
                    val previous = cachedSchedule().orEmpty()
                    val missing = wanted - processed
                    extra += previous.filter { it.id.toLongOrNull() in missing }
                }
                (popular + extra).distinctBy { it.id }.also { merged ->
                    val ts = System.currentTimeMillis()
                    scheduleCache = Triple(ts, processed, merged)
                    if (processed.size == wanted.size) offlineCache?.writeSchedule(merged, ts)
                }
            }.getOrElse { err ->
                onPartial()
                val previous = cachedSchedule()
                scheduleCache = null
                previous?.takeIf { it.isNotEmpty() } ?: throw err
            }
        }
    }

    /** Similar anime from Shikimori REST `/api/animes/{id}/similar` (no auth required), cached for 15 minutes. */
    suspend fun similar(malId: Long, limit: Int = 12): List<Anime> {
        if (malId <= 0L || limit <= 0) return emptyList()
        return similarCache.getOrFetch("$malId:$limit") {
            val text = withContext(Dispatchers.IO) {
                var attempt = 0
                while (true) {
                    paceGate()
                    try {
                        return@withContext http.newCall(
                            Request.Builder().url("https://shikimori.io/api/animes/$malId/similar").build()
                        ).awaitText()
                    } catch (e: app.neifur.core.HttpError) {
                        if (e.code == 429 && attempt++ < 3) delay(noteRateLimit(attempt)) else throw e
                    }
                }
                @Suppress("UNREACHABLE_CODE") ""
            }
            val similar = parseShikimoriSimilar(text, limit)
            val ids = similar.mapNotNull { it.id.toLongOrNull() }.distinct().take(50)
            if (ids.isEmpty()) return@getOrFetch similar
            // REST determines order. GraphQL provides current images for the entire row in one request.
            val posters = runCatchingCancellable {
                val data = query("""{ animes(ids: "${ids.joinToString(",")}", limit: ${ids.size}, censored: false) {
                    id poster { originalUrl mainUrl main2xUrl }
                } }""")
                data["animes"].decodeList<Anime>().associateBy { it.id }
            }.getOrDefault(emptyMap())
            similar.map { item ->
                val better = posters[item.id]?.poster ?: peekDetail(item.id)?.poster
                if (better?.card != null) item.copy(poster = better) else item
            }
        }
    }
}
