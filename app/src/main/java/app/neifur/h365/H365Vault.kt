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
import app.neifur.core.HttpError
import app.neifur.core.await
import app.neifur.core.runCatchingCancellable
import app.neifur.data.WatchEntry
import app.neifur.data.a365.AccessTokenData
import app.neifur.data.a365.AccountState
import app.neifur.data.a365.Anime365
import app.neifur.data.a365.AnimeListEntry
import app.neifur.data.a365.ApiUser
import app.neifur.data.a365.Embed
import app.neifur.data.a365.Episode
import app.neifur.data.a365.InvalidCredentials
import app.neifur.data.a365.ListEntry
import app.neifur.data.a365.ListRecord
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.MirrorHealth
import app.neifur.data.a365.MirrorStatus
import app.neifur.data.a365.Profile
import app.neifur.data.a365.Series
import app.neifur.data.a365.SitePages
import app.neifur.data.a365.SubscriptionRequired
import app.neifur.data.a365.Translation
import app.neifur.data.a365.hostMatchesDomain
import app.neifur.data.a365.isHtmlResponse
import app.neifur.data.a365.isMirrorBlockedBody
import app.neifur.data.pushRecentSearch
import app.neifur.data.sameEpisodeAs
import coil3.ImageLoader
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.crossfade
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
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
import org.jsoup.Jsoup
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

val H365_BUILTIN_MIRRORS = listOf("hentai365.org", "h365-art.org")
internal val H365_DEPRECATED_HOSTS = setOf("hentai365.ru", "www.hentai365.ru", "smotret-hentai.ru")
private val H365_EXTRA_HOSTS = listOf("www.hentai365.org", "www.h365-art.org", "hentai365.ru", "www.hentai365.ru", "smotret-hentai.ru")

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

class H365Prefs(private val context: Context) {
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
    private val historySer = ListSerializer(WatchEntry.serializer())

    val unlocked: Flow<Boolean> = context.h365Store.data.map { it[KEY_UNLOCKED] == "1" }.distinctUntilChanged()
    suspend fun setUnlocked(on: Boolean) = context.h365Store.edit { if (on) it[KEY_UNLOCKED] = "1" else it.remove(KEY_UNLOCKED) }

    val flagSecure: Flow<Boolean> = context.h365Store.data.map { it[KEY_FLAG_SECURE] != "0" }.distinctUntilChanged()
    suspend fun setFlagSecure(on: Boolean) = context.h365Store.edit { if (on) it.remove(KEY_FLAG_SECURE) else it[KEY_FLAG_SECURE] = "0" }

    val blurPosters: Flow<Boolean> = context.h365Store.data.map { it[KEY_BLUR] == "1" }.distinctUntilChanged()
    suspend fun setBlurPosters(on: Boolean) = context.h365Store.edit { if (on) it[KEY_BLUR] = "1" else it.remove(KEY_BLUR) }

    val autoLockOnBackground: Flow<Boolean> = context.h365Store.data.map { it[KEY_AUTO_LOCK] != "0" }.distinctUntilChanged()
    suspend fun setAutoLockOnBackground(on: Boolean) = context.h365Store.edit { if (on) it.remove(KEY_AUTO_LOCK) else it[KEY_AUTO_LOCK] = "0" }

    val quickEntry: Flow<Boolean> = context.h365Store.data.map { it[KEY_QUICK_ENTRY] == "1" }.distinctUntilChanged()
    suspend fun setQuickEntry(on: Boolean) = context.h365Store.edit { if (on) it[KEY_QUICK_ENTRY] = "1" else it.remove(KEY_QUICK_ENTRY) }

    val mirror: Flow<String?> = context.h365Store.data.map { it[KEY_MIRROR] }.distinctUntilChanged()
    suspend fun setMirror(host: String?) = context.h365Store.edit { if (host == null) it.remove(KEY_MIRROR) else it[KEY_MIRROR] = host }

    val mirrorAuto: Flow<Boolean> = context.h365Store.data.map { it[KEY_MIRROR_AUTO] != "0" }.distinctUntilChanged()
    suspend fun setMirrorAuto(auto: Boolean) = context.h365Store.edit { if (auto) it.remove(KEY_MIRROR_AUTO) else it[KEY_MIRROR_AUTO] = "0" }

    val preferredKind: Flow<String> = context.h365Store.data.map { it[KEY_KIND] ?: "VoiceRu" }.distinctUntilChanged()
    suspend fun setPreferredKind(k: String) = context.h365Store.edit { it[KEY_KIND] = k }

    @Serializable
    private data class SavedProfile(
        val id: Long,
        val name: String,
        val avatarUrl: String? = null,
        val subscribed: Boolean? = null,
        val subscribedUntil: String? = null,
    )

    val profile: Flow<Profile?> = context.h365Store.data
        .map { raw ->
            raw[KEY_PROFILE]?.let {
                runCatching { AppJson.decodeFromString(SavedProfile.serializer(), it) }.getOrNull()
                    ?.let { sp -> Profile(sp.id, sp.name, sp.avatarUrl, sp.subscribed, sp.subscribedUntil) }
            }
        }
        .distinctUntilChanged()
    suspend fun setProfile(p: Profile?) = context.h365Store.edit {
        if (p == null) it.remove(KEY_PROFILE)
        else it[KEY_PROFILE] = AppJson.encodeToString(
            SavedProfile.serializer(),
            SavedProfile(p.id, p.name, p.avatarUrl, p.subscribed, p.subscribedUntil),
        )
    }

    val history: Flow<List<WatchEntry>> = context.h365Store.data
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

    val picks: Flow<Map<String, String>> = context.h365Store.data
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

    val recentSearches: Flow<List<String>> = context.h365Store.data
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

class H365Api(
    context: Context,
    baseHttp: OkHttpClient,
    private val prefs: H365Prefs,
) {
    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private const val BROWSER_UA =
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/144.0.0.0 Mobile Safari/537.36"
        private const val RELEASE_FIELDS =
            "id,episodeId,seriesId,type,typeKind,typeLang,authorsSummary,qualityType,addedDateTime,isActive,title,series,episode"
    }

    private val authStore = context.getSharedPreferences("h365_auth", Context.MODE_PRIVATE)
    @Volatile private var accessToken: String? = authStore.getString("access_token", null)?.takeIf { it.isNotBlank() }
    @Volatile private var activeHost: String = H365_BUILTIN_MIRRORS.first()
    private val tokenLock = Mutex()
    private val resolveLock = Mutex()

    private val seriesCache = ConcurrentHashMap<Long, Series>()
    private val listSer = ListSerializer(Series.serializer())
    private val trListSer = ListSerializer(Translation.serializer())
    private val apiListEntries = ListSerializer(AnimeListEntry.serializer())

    fun isSiteHost(host: String?): Boolean =
        host != null && (H365_BUILTIN_MIRRORS.any { hostMatchesDomain(host, it) } ||
            H365_EXTRA_HOSTS.any { hostMatchesDomain(host, it) })

    private val cookies = H365Cookies(context, ::isSiteHost)

    val userAgent: String by lazy {
        runCatching { WebSettings.getDefaultUserAgent(context).replace("; wv", "") }.getOrDefault(BROWSER_UA)
    }

    private val http: OkHttpClient = baseHttp.newBuilder()
        .cookieJar(cookies)
        .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build()) }
        .build()

    internal val imageHttp: OkHttpClient by lazy {
        http.newBuilder()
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

    private val probeHttp = http.newBuilder().callTimeout(9, TimeUnit.SECONDS).build()

    private fun saveToken(token: String?) {
        val clean = token?.takeIf { it.isNotBlank() }
        accessToken = clean
        authStore.edit().apply {
            if (clean == null) remove("access_token") else putString("access_token", clean)
        }.apply()
    }

    fun hasSession(): Boolean = !accessToken.isNullOrBlank() || cookies.header().isNotEmpty()

    fun adoptCookies(header: String) {
        cookies.import(header)
        saveToken(null)
    }

    fun clearCaches() {
        seriesCache.clear()
    }

    fun logout() {
        cookies.clear()
        saveToken(null)
        clearCaches()
    }

    suspend fun probe(host: String): MirrorStatus = withContext(Dispatchers.IO) {
        if (isDeprecatedH365Host(host)) return@withContext MirrorStatus(host, MirrorHealth.Down, 0L)
        val t0 = System.currentTimeMillis()
        runCatchingCancellable {
            probeHttp.newCall(Request.Builder().url("https://$host/api/series?limit=1&fields=id").build()).await().use { r ->
                val body = r.body?.string().orEmpty()
                val ms = System.currentTimeMillis() - t0
                val health = when {
                    isMirrorBlockedBody(body) -> MirrorHealth.Blocked
                    isMovedH365Body(body) -> MirrorHealth.Down
                    r.isSuccessful && body.startsWith("{\"data\"") -> if (ms > 2500) MirrorHealth.Slow else MirrorHealth.Ok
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

    suspend fun text(req: Request, allow4xx: Boolean = false): String = withContext(Dispatchers.IO) {
        http.newCall(req).await().use { r ->
            val body = r.body?.string().orEmpty()
            if (isHtmlResponse(body) && (isMirrorBlockedBody(body) || isMovedH365Body(body))) {
                throw H365MirrorBlockedException("Mirror unavailable")
            }
            if (!r.isSuccessful && !(allow4xx && r.code in 400..499)) throw HttpError(r.code, body.take(200))
            body
        }
    }

    suspend fun subtitles(url: String): String = text(Request.Builder().url(url).build())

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
            if (cookies.header().isEmpty()) throw ApiError("Войдите в аккаунт H365")
            val data = apiRequest(
                "/accessToken",
                AccessTokenData.serializer(),
                queryParams = mapOf("app" to Anime365.APP_ID),
            )
            val tok = data.accessToken.takeIf { it.isNotBlank() } ?: throw ApiError("Не удалось получить токен")
            saveToken(tok)
            tok
        }
    }

    private suspend fun <T> apiRequest(
        path: String,
        ser: kotlinx.serialization.KSerializer<T>,
        method: String = "GET",
        requireToken: Boolean = false,
        optionalToken: Boolean = false,
        queryParams: Map<String, String> = emptyMap(),
        jsonBody: String? = null,
    ): T {
        var retriedToken = false
        while (true) {
            val token = when {
                requireToken -> ensureAccessToken(forceRefresh = retriedToken)
                optionalToken -> accessToken?.takeIf { it.isNotBlank() }
                else -> null
            }
            val result = runCatching {
                mirrored { base ->
                    val urlBuilder = "$base/api$path".toHttpUrl().newBuilder()
                    if (token != null) urlBuilder.addQueryParameter("access_token", token)
                    queryParams.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
                    val rb = Request.Builder().url(urlBuilder.build())
                    when (method) {
                        "GET" -> rb.get()
                        "POST" -> rb.post((jsonBody ?: "").toRequestBody(if (jsonBody != null) JSON_MEDIA else null))
                        "PATCH" -> rb.patch((jsonBody ?: "{}").toRequestBody(JSON_MEDIA))
                        else -> rb.method(method, jsonBody?.toRequestBody(JSON_MEDIA))
                    }
                    val raw = text(rb.build(), allow4xx = true)
                    if (isHtmlResponse(raw)) throw H365MirrorBlockedException("HTML response")
                    val root = runCatching { AppJson.parseToJsonElement(raw).jsonObject }.getOrNull()
                        ?: throw ApiError("Некорректный ответ сервера")
                    root["error"]?.jsonObject?.let { err ->
                        val code = err["code"]?.jsonPrimitive?.intOrNull ?: 0
                        val msg = runCatching { err["message"]!!.jsonPrimitive.content }.getOrNull().orEmpty()
                        when {
                            msg.contains("subscription", true) || msg.contains("premium", true) || msg.contains("подписк", true) ->
                                throw SubscriptionRequired()
                            path != "/login" && code == 403 && (requireToken || msg.contains("login", true) || msg.contains("authorization", true)) ->
                                throw IOException("TOKEN_REJECTED:$msg")
                            else -> throw ApiError(msg.ifBlank { "Ошибка сервера ($code)" })
                        }
                    }
                    AppJson.decodeFromJsonElement(ser, root["data"] ?: throw ApiError("Пустой ответ сервера"))
                }
            }
            val err = result.exceptionOrNull()
            if (err is IOException && err.message?.startsWith("TOKEN_REJECTED:") == true &&
                (requireToken || optionalToken) && !retriedToken && cookies.header().isNotEmpty()
            ) {
                retriedToken = true
                saveToken(null)
                continue
            }
            if (err is IOException && err.message?.startsWith("TOKEN_REJECTED:") == true) {
                saveToken(null)
                throw ApiError("Войдите в аккаунт H365 заново")
            }
            return result.getOrThrow()
        }
    }

    suspend fun login(email: String, password: String): Profile {
        val clean = email.trim()
        val data = try {
            apiRequest(
                "/login",
                AccessTokenData.serializer(),
                queryParams = mapOf("app" to Anime365.APP_ID, "email" to clean, "password" to password),
            )
        } catch (e: ApiError) {
            if (e.message?.contains("Wrong E-mail", true) == true || e.message?.contains("Неверн", true) == true) {
                throw InvalidCredentials()
            }
            throw e
        }
        val token = data.accessToken.takeIf { it.isNotBlank() } ?: throw ApiError("Не удалось войти")
        cookies.clear()
        saveToken(token)
        runCatchingCancellable {
            post("/users/login", mapOf("LoginForm[username]" to clean, "LoginForm[password]" to password, "dynpage" to "1", "yt0" to ""))
        }
        return profile() ?: throw ApiError("Не получилось получить профиль")
    }

    suspend fun profile(): Profile? {
        if (!hasSession()) return null
        if (accessToken.isNullOrBlank() && cookies.header().isNotEmpty()) {
            runCatchingCancellable { ensureAccessToken() }
        }
        val u = runCatchingCancellable { apiRequest("/me", ApiUser.serializer(), optionalToken = true) }.getOrNull() ?: return null
        if (!u.isLogined || u.id <= 0L) return null
        val subUntil = if (u.isPremium) u.premiumUntil?.let { SitePages.parseSubscriptionUntil(it) } else null
        val avatar = (u.avatarUrl ?: u.avatar)?.takeIf { it.isNotBlank() }?.let { raw ->
            mirrored { base -> normalizeH365PosterUrl(SitePages.resolve(base, raw)) }
        } ?: runCatchingCancellable {
            mirrored { base ->
                normalizeH365PosterUrl(SitePages.publicAvatar(text(Request.Builder().url("$base/users/${u.id}?dynpage=1").build()), base))
            }
        }.getOrNull()
        return Profile(u.id, u.name.ifBlank { "Профиль" }, avatar, u.isPremium, subUntil)
    }

    suspend fun catalog(
        search: String? = null,
        genreId: Int? = null,
        sort: String = "popularity",
        offset: Int = 0,
        limit: Int = 24,
    ): List<Series> {
        val q = buildMap {
            put("fields", Anime365.CARD_FIELDS)
            put("limit", limit.toString())
            put("offset", offset.toString())
            if (!search.isNullOrBlank()) put("query", search.trim())
            if (genreId != null) put("genres", genreId.toString())
            when (sort) {
                "score" -> put("sort", "myAnimeListScore")
                "new" -> put("sort", "year")
                else -> put("sort", "myAnimeListScore")
            }
        }
        return apiRequest("/series", listSer, queryParams = q).map { it.normalizedH365() }
    }

    suspend fun series(id: Long): Series {
        seriesCache[id]?.let { return it }
        val s = apiRequest("/series/$id", Series.serializer()).normalizedH365()
        seriesCache[id] = s
        return s
    }

    suspend fun episode(id: Long): Episode = apiRequest("/episodes/$id", Episode.serializer())

    suspend fun recentTranslations(type: String? = null, limit: Int = 30, offset: Int = 0): List<Translation> {
        val q = buildMap {
            put("limit", limit.toString())
            put("offset", offset.toString())
            put("fields", RELEASE_FIELDS)
            if (!type.isNullOrBlank()) put("type", type)
        }
        return apiRequest("/translations", trListSer, queryParams = q)
            .map { tr -> tr.copy(series = tr.series?.normalizedH365()) }
            .filter { it.series != null && it.isActive == 1 }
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

    suspend fun setListRecord(seriesId: Long, status: ListStatus?, watched: Int, score: Int?): ListEntry? {
        if (status == null) {
            apiRequest("/me/anime-list/$seriesId", JsonElement.serializer(), method = "DELETE", requireToken = true)
            return null
        }
        val body = buildJsonObject {
            put("status", status.apiName)
            put("episodes", watched.coerceAtLeast(0))
            if (score != null && score in 1..10) put("score", score) else put("score", JsonNull)
        }.toString()
        return apiRequest(
            "/me/anime-list/$seriesId",
            AnimeListEntry.serializer(),
            method = "PATCH",
            requireToken = true,
            jsonBody = body,
        ).toListEntry()
    }

    suspend fun markWatched(translationId: Long): ListEntry? =
        runCatching {
            apiRequest("/translations/$translationId/watched", AnimeListEntry.serializer(), method = "POST", requireToken = true).toListEntry()
        }.getOrNull()
}

class H365Vault(
    private val app: Application,
    http: OkHttpClient,
    private val scope: CoroutineScope,
) {
    val prefs = H365Prefs(app)
    val api = H365Api(app, http, prefs)

    val unlocked: StateFlow<Boolean> = prefs.unlocked.stateIn(scope, SharingStarted.Eagerly, false)
    val flagSecure: StateFlow<Boolean> = prefs.flagSecure.stateIn(scope, SharingStarted.Eagerly, true)
    val blurPosters: StateFlow<Boolean> = prefs.blurPosters.stateIn(scope, SharingStarted.Eagerly, false)
    val autoLockOnBackground: StateFlow<Boolean> = prefs.autoLockOnBackground.stateIn(scope, SharingStarted.Eagerly, true)
    val quickEntry: StateFlow<Boolean> = prefs.quickEntry.stateIn(scope, SharingStarted.Eagerly, false)
    val history: StateFlow<List<WatchEntry>> = prefs.history.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val picks: StateFlow<Map<String, String>> = prefs.picks.stateIn(scope, SharingStarted.Eagerly, emptyMap())
    val recentSearches: StateFlow<List<String>> = prefs.recentSearches.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _account = MutableStateFlow<AccountState>(AccountState.Unknown)
    val account: StateFlow<AccountState> = _account

    private val _lists = MutableStateFlow<Map<Long, ListEntry>>(emptyMap())
    val lists: StateFlow<Map<Long, ListEntry>> = _lists

    /** Prevents auto-lock from closing H365 when handing off directly into PlayerActivity. */
    @Volatile var launchingPlayer: Boolean = false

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

    fun refreshAccount() {
        scope.launch {
            if (!api.hasSession()) {
                _account.value = AccountState.SignedOut
                _lists.value = emptyMap()
                return@launch
            }
            prefs.profile.first()?.let { _account.value = AccountState.SignedIn(it) }
            val p = runCatchingCancellable { api.profile() }.getOrNull()
            if (p != null) {
                prefs.setProfile(p)
                _account.value = AccountState.SignedIn(p)
                refreshLists()
            } else {
                _account.value = AccountState.SignedOut
            }
        }
    }

    suspend fun login(email: String, password: String): Profile {
        val p = api.login(email, password)
        prefs.setProfile(p)
        _account.value = AccountState.SignedIn(p)
        refreshLists()
        return p
    }

    suspend fun adoptWebCookies(cookieHeader: String): Profile? {
        api.adoptCookies(cookieHeader)
        val p = api.profile()
        if (p != null) {
            prefs.setProfile(p)
            _account.value = AccountState.SignedIn(p)
            refreshLists()
        }
        return p
    }

    fun logout() {
        api.logout()
        _account.value = AccountState.SignedOut
        _lists.value = emptyMap()
        scope.launch { prefs.setProfile(null) }
    }

    fun refreshLists() {
        scope.launch {
            if (!api.hasSession()) return@launch
            runCatchingCancellable { api.allLists() }.onSuccess { entries ->
                _lists.value = entries.associateBy { it.seriesId }
            }
        }
    }

    suspend fun updateList(seriesId: Long, status: ListStatus?, watched: Int, score: Int?) {
        val saved = api.setListRecord(seriesId, status, watched, score)
        _lists.value = if (status == null) _lists.value - seriesId
        else if (saved != null) _lists.value + (seriesId to saved)
        else _lists.value
    }

    suspend fun wipeAll() {
        api.logout()
        prefs.clearAll()
        _account.value = AccountState.SignedOut
        _lists.value = emptyMap()
        clearImageMemoryCache()
        runCatching { app.cacheDir.resolve("h365_subs").deleteRecursively() }
    }
}
