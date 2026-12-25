package app.neifur.data.a365

import android.content.Context
import app.neifur.core.ApiError
import app.neifur.core.AppJson
import app.neifur.core.CoalescedCache
import app.neifur.core.HttpError
import app.neifur.core.await
import app.neifur.core.runCatchingCancellable
import app.neifur.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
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
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** Watching needs an account: the site only hands out video links to signed-in viewers. */
class SignInRequired : ApiError("Войдите в аккаунт Anime 365, чтобы смотреть")

/** The site plays video only with a paid subscription, and this account has none. */
class SubscriptionRequired : ApiError(MESSAGE) {
    companion object { const val MESSAGE = "Для просмотра нужна подписка Anime 365" }
}

class InvalidCredentials : ApiError("Неверный e-mail или пароль")

class ApiHttpError(val code: Int, message: String) : ApiError(message)

private class MirrorBlockedException(msg: String) : IOException(msg)

internal fun isMirrorBlockedBody(body: String): Boolean =
    body.contains("Just a moment", ignoreCase = true) ||
        body.contains("cf-chl", ignoreCase = true) ||
        body.contains("Checking your browser", ignoreCase = true)

internal fun isHtmlResponse(body: String): Boolean {
    val t = body.trimStart()
    return t.startsWith("<!DOCTYPE", ignoreCase = true) || t.startsWith("<html", ignoreCase = true)
}

internal fun hostMatchesDomain(host: String, domain: String): Boolean {
    val h = host.lowercase()
    val d = domain.lowercase()
    return h == d || h.endsWith(".$d")
}

internal val ADULT_MIRROR_HOSTS = listOf("hentai365.org", "h365-art.org", "hentai365.ru", "smotret-hentai.ru")

internal fun isAdultMirrorHost(host: String): Boolean = ADULT_MIRROR_HOSTS.any { hostMatchesDomain(host, it) }

internal fun isHardMirrorFailure(e: Throwable): Boolean =
    e is MirrorBlockedException ||
        e is java.net.UnknownHostException ||
        e is java.net.ConnectException ||
        e is java.net.SocketTimeoutException ||
        e is javax.net.ssl.SSLHandshakeException

enum class MirrorHealth { Ok, Slow, Blocked, Down }
enum class MirrorOrigin { Builtin, Custom }

data class MirrorStatus(
    val host: String, val health: MirrorHealth, val millis: Long,
    val active: Boolean = false, val origin: MirrorOrigin = MirrorOrigin.Builtin,
) {
    val ok: Boolean get() = health == MirrorHealth.Ok || health == MirrorHealth.Slow
}

/**
 * The session cookies, shared by every mirror: all domains are one site behind the scenes, so signing in on
 * one keeps you signed in when the app switches to another. Persisted, so the session survives restarts.
 */
class SessionCookies(context: Context, private val isOurs: (String) -> Boolean) : CookieJar {
    private val store = context.getSharedPreferences("a365_session", Context.MODE_PRIVATE)
    private val jar = ConcurrentHashMap<String, String>().apply {
        store.all.forEach { (k, v) -> if (v is String) put(k, v) }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!isOurs(url.host)) return
        val now = System.currentTimeMillis()
        cookies.forEach { c -> if (c.expiresAt < now || c.value.isEmpty() || c.value == "deleted") jar.remove(c.name) else jar[c.name] = c.value }
        persist()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!isOurs(url.host)) return emptyList()
        return jar.mapNotNull { (k, v) -> runCatching { Cookie.Builder().name(k).value(v).domain(url.host).path("/").build() }.getOrNull() }
    }

    operator fun get(name: String): String? = jar[name]
    operator fun set(name: String, value: String) { jar[name] = value; persist() }
    fun remove(name: String) { jar.remove(name); persist() }

    /** Takes over cookies from a sign-in made in the in-app browser ("a=1; b=2"). */
    fun import(header: String) {
        header.split(';').map { it.trim() }.filter { '=' in it }.forEach { jar[it.substringBefore('=')] = it.substringAfter('=') }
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

class Anime365(context: Context, base: OkHttpClient, private val prefs: Prefs) {
    companion object {
        /** Official addresses. smotret-anime.app is the one the site recommends for Russia (no VPN needed). */
        val BUILTIN = listOf("smotret-anime.app", "smotret-anime.co", "smotretanime.co", "smotret-anime.com", "smotret-anime.org")
        private val EXTRA_SITE_HOSTS = listOf("anime365.ru", "smotret-anime.ru")
        const val CARD_FIELDS = "id,myAnimeListId,myAnimeListScore,numberOfEpisodes,season,year,type,typeTitle,isAiring,titles,posterUrl,posterUrlSmall,genres"
        const val APP_ID = "app-85e37e1bdf5dd0c0e569d041"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/144.0.0.0 Mobile Safari/537.36"
    }

    private class TokenRejectedException(msg: String) : ApiError(msg)

    private val authStore = context.getSharedPreferences("a365_auth", Context.MODE_PRIVATE)
    @Volatile private var accessToken: String? = authStore.getString("access_token", null)?.takeIf { it.isNotBlank() }
    private val tokenLock = Mutex()

    private fun saveToken(token: String?) {
        val clean = token?.takeIf { it.isNotBlank() }
        accessToken = clean
        authStore.edit().apply {
            if (clean == null) remove("access_token") else putString("access_token", clean)
        }.apply()
    }

    fun hasSession(): Boolean = !accessToken.isNullOrBlank() || cookies.header().isNotEmpty()

    internal suspend fun currentAccessToken(): String? =
        accessToken?.takeIf { it.isNotBlank() }
            ?: if (cookies.header().isNotEmpty()) runCatchingCancellable { ensureAccessToken() }.getOrNull()
            else null

    fun adoptCookies(cookieHeader: String) {
        cookies.import(cookieHeader)
        saveToken(null)
    }

    suspend fun ensureAccessToken(forceRefresh: Boolean = false): String {
        if (!forceRefresh) accessToken?.takeIf { it.isNotBlank() }?.let { return it }
        return tokenLock.withLock {
            if (!forceRefresh) accessToken?.takeIf { it.isNotBlank() }?.let { return@withLock it }
            if (cookies.header().isEmpty()) throw sessionLost()
            val data = try {
                apiRequest(
                    "/accessToken",
                    AccessTokenData.serializer(),
                    queryParams = mapOf("app" to APP_ID),
                )
            } catch (e: ApiHttpError) {
                if (e.code == 403) throw sessionLost() else throw e
            }
            val token = data.accessToken.takeIf { it.isNotBlank() }
                ?: throw ApiError("Anime 365 не выдал access_token")
            saveToken(token)
            token
        }
    }

    @Volatile private var known: Set<String> = BUILTIN.toSet()

    /** Whether [host] is one of the site's addresses (built-in or added by the viewer). */
    fun isSiteHost(host: String?): Boolean =
        host != null && (known.any { hostMatchesDomain(host, it) } || EXTRA_SITE_HOSTS.any { hostMatchesDomain(host, it) })
    val cookies = SessionCookies(context) { h ->
        known.any { hostMatchesDomain(h, it) } || EXTRA_SITE_HOSTS.any { hostMatchesDomain(h, it) }
    }

    /**
     * The phone's own browser identity (WebView's, without the "wv" mark). The in-app site page uses the same one,
     * so a session signed in there is the same browser to the site when the app carries it on.
     */
    val userAgent: String by lazy {
        runCatching { android.webkit.WebSettings.getDefaultUserAgent(context).replace("; wv", "") }.getOrDefault(BROWSER_UA)
    }

    private val http = base.newBuilder()
        .cookieJar(cookies)
        .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build()) }
        .build()
    private val probeHttp = http.newBuilder().callTimeout(9, TimeUnit.SECONDS).build()

    // --- mirrors ---------------------------------------------------------------------------------------
    private val resolveLock = Mutex()
    @Volatile private var lastProbe: List<MirrorStatus> = emptyList()
    @Volatile private var sessionFailoverHost: String? = null

    fun clearFailoverHost() {
        sessionFailoverHost = null
    }

    suspend fun mirrorList(): List<Pair<String, MirrorOrigin>> {
        val custom = prefs.customMirrors.first().filterNot { it in BUILTIN || isAdultMirrorHost(it) }
        known = (BUILTIN + custom).toSet()
        return BUILTIN.map { it to MirrorOrigin.Builtin } + custom.map { it to MirrorOrigin.Custom }
    }

    suspend fun probe(host: String, origin: MirrorOrigin = MirrorOrigin.Builtin): MirrorStatus = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        runCatchingCancellable {
            probeHttp.newCall(Request.Builder().url("https://$host/api/series?limit=1&fields=id").build()).await().use { r ->
                val body = r.body?.string().orEmpty()
                val ms = System.currentTimeMillis() - t0
                val health = when {
                    body.contains("Just a moment") || body.contains("cf-chl") -> MirrorHealth.Blocked
                    r.isSuccessful && body.startsWith("{\"data\"") -> if (ms > 2500) MirrorHealth.Slow else MirrorHealth.Ok
                    else -> MirrorHealth.Down
                }
                MirrorStatus(host, health, ms, origin = origin)
            }
        }.getOrElse { MirrorStatus(host, MirrorHealth.Down, System.currentTimeMillis() - t0, origin = origin) }
    }

    suspend fun probeAll(): List<MirrorStatus> = coroutineScope {
        mirrorList().map { (h, o) -> async { probe(h, o) } }.awaitAll().also { lastProbe = it }
    }

    /** The address requests go to: the saved one, an active session failover, or the fastest live one. */
    suspend fun host(): String {
        val failover = sessionFailoverHost?.takeUnless(::isAdultMirrorHost)
        val saved = prefs.mirror.first()
        if (saved != null && isAdultMirrorHost(saved)) {
            prefs.setMirror(null)
        }
        val chosen = failover ?: saved?.takeUnless(::isAdultMirrorHost)
        if (chosen != null) {
            if (chosen !in known) known = known + chosen
            return chosen
        }
        return resolveMirror()
    }

    suspend fun resolveMirror(exclude: String? = null, forceReprobe: Boolean = false): String = resolveLock.withLock {
        if (!forceReprobe) {
            val existing = sessionFailoverHost?.takeIf { it != exclude && !isAdultMirrorHost(it) }
                ?: prefs.mirror.first()?.takeIf { it != exclude && !isAdultMirrorHost(it) }
            if (existing != null) return existing
        }
        val live = probeAll().filter { it.ok && it.host != exclude && !isAdultMirrorHost(it.host) }
        val manual = !prefs.mirrorAuto.first()
        val cur = prefs.mirror.first()
        val pick = live.firstOrNull { manual && exclude == null && !forceReprobe && it.host == cur }
            ?: live.filter { it.health == MirrorHealth.Ok }.minByOrNull { it.millis }
            ?: live.minByOrNull { it.millis }
            ?: throw ApiError("Не удалось связаться с Anime 365. Проверьте интернет или VPN")
        if (manual && exclude != null) {
            // Keep user's manual preference in Prefs, but reuse the working mirror for this session.
            sessionFailoverHost = pick.host
        } else {
            sessionFailoverHost = null
            prefs.setMirror(pick.host)
        }
        pick.host
    }

    /** Re-checks the active mirror (e.g. after a network switch) and replaces it quietly if blocked, down, or degraded. */
    suspend fun ensureMirrorWorking() {
        val auto = prefs.mirrorAuto.first()
        val cur = prefs.mirror.first()
        if (!auto) {
            sessionFailoverHost = null
            if (cur == null) runCatchingCancellable { resolveMirror() }
            return
        }
        sessionFailoverHost = null
        if (cur == null) {
            runCatchingCancellable { resolveMirror() }
            return
        }
        val st = probe(cur)
        if (st.health == MirrorHealth.Ok) return
        runCatchingCancellable { resolveMirror(exclude = if (!st.ok) cur else null, forceReprobe = true) }
    }

    suspend fun pick(host: String) {
        if (host !in known) known = known + host
        sessionFailoverHost = null
        prefs.setMirrorAuto(false)
        prefs.setMirror(host)
    }

    suspend fun removeCustom(host: String) {
        prefs.setCustomMirrors(prefs.customMirrors.first() - host)
        if (sessionFailoverHost == host) sessionFailoverHost = null
        if (prefs.mirror.first() == host) prefs.setMirror(null)
    }

    /** Runs [block] against the current mirror; a dead or Cloudflare-blocked mirror is swapped for a live one and retried. */
    private suspend fun <T> mirrored(block: suspend (base: String) -> T): T {
        val first = host()
        try {
            return block("https://$first")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val mirrorDown = e is MirrorBlockedException || (e is IOException && (e !is HttpError || e.code >= 500))
            if (!mirrorDown) throw e
            // Transient socket drop: retry once quickly; hard failures (DNS/connect/timeout/SSL/Cloudflare) fail over immediately.
            if (!isHardMirrorFailure(e)) {
                try {
                    return block("https://$first")
                } catch (c: kotlinx.coroutines.CancellationException) {
                    throw c
                } catch (_: Exception) {
                }
            }
            val next = resolveMirror(exclude = first, forceReprobe = false)
            app.neifur.core.DebugLog.i("A365", "Mirror failover: $first -> $next")
            return block("https://$next")
        }
    }

    suspend fun baseUrl(): String = "https://${host()}"

    // --- transport -------------------------------------------------------------------------------------
    private suspend fun text(req: Request, allow4xx: Boolean = false): String = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        val call = runCatching { http.newCall(req).await() }
            .onFailure {
                if (it !is kotlinx.coroutines.CancellationException) {
                    app.neifur.core.DebugLog.w(
                        "A365",
                        "${req.method} ${req.url.host}${req.url.encodedPath} failed: ${app.neifur.core.describeDebugError(it)}",
                    )
                }
                if (dumpDir != null) android.util.Log.w("A365", "${req.method} ${req.url.encodedPath} failed: $it")
            }
            .getOrThrow()
        call.use { r ->
            val body = r.body?.string().orEmpty()
            if (dumpDir != null) android.util.Log.d("A365", "${req.method} ${req.url.encodedPath} → ${r.code} in ${System.currentTimeMillis() - t0} ms")
            if (isHtmlResponse(body) && isMirrorBlockedBody(body)) {
                app.neifur.core.DebugLog.w("A365", "Cloudflare challenge on ${req.url.host}")
                throw MirrorBlockedException("Cloudflare challenge on ${req.url.host}")
            }
            if (!r.isSuccessful && !(allow4xx && r.code in 400..499)) {
                app.neifur.core.DebugLog.w("A365", "${req.method} ${req.url.host}${req.url.encodedPath} -> HTTP ${r.code} (${System.currentTimeMillis() - t0} ms)")
                throw HttpError(r.code, body.take(300))
            }
            // Debug builds keep the last copy of each site page, to check the parsers against real markup.
            if (dumpDir != null && !req.url.encodedPath.startsWith("/api")) runCatching {
                val name = (req.url.encodedPath.trim('/').ifEmpty { "index" } + "_" + req.url.query.orEmpty()).replace(Regex("[^\\w.-]"), "_").take(80)
                java.io.File(dumpDir, "$name.html").writeText(body)
            }
            body
        }
    }

    private val dumpDir: java.io.File? =
        if (app.neifur.BuildConfig.DEBUG) java.io.File(context.filesDir, "pages").apply { mkdirs() } else null

    private suspend fun <T> api(path: String, ser: KSerializer<T>): T = apiRequest(path, ser)

    private suspend fun <T> apiRequest(
        path: String,
        ser: KSerializer<T>,
        method: String = "GET",
        jsonBody: String? = null,
        requireToken: Boolean = false,
        optionalToken: Boolean = false,
        queryParams: Map<String, String> = emptyMap(),
    ): T {
        var retriedToken = false
        while (true) {
            val token = when {
                requireToken -> ensureAccessToken()
                optionalToken -> accessToken?.takeIf { it.isNotBlank() }
                    ?: if (cookies.header().isNotEmpty()) runCatchingCancellable { ensureAccessToken() }.getOrNull() else null
                else -> null
            }
            try {
                return mirrored { base ->
                    val urlBuilder = "$base/api$path".toHttpUrl().newBuilder()
                    queryParams.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
                    if (!token.isNullOrBlank()) urlBuilder.addQueryParameter("access_token", token)
                    val reqBuilder = Request.Builder()
                        .url(urlBuilder.build())
                        .header("Accept", "application/json")
                    when (method) {
                        "GET" -> reqBuilder.get()
                        "DELETE" -> if (jsonBody != null) reqBuilder.delete(jsonBody.toRequestBody(JSON_MEDIA)) else reqBuilder.delete()
                        "POST" -> reqBuilder.post((jsonBody ?: "").toRequestBody(if (jsonBody != null) JSON_MEDIA else null))
                        "PATCH" -> reqBuilder.patch((jsonBody ?: "{}").toRequestBody(JSON_MEDIA))
                        else -> reqBuilder.method(method, jsonBody?.toRequestBody(JSON_MEDIA))
                    }
                    val raw = text(reqBuilder.build(), allow4xx = true)
                    if (isHtmlResponse(raw)) throw MirrorBlockedException("HTML response instead of JSON on $base")
                    val root = runCatching { AppJson.parseToJsonElement(raw).jsonObject }.getOrNull()
                        ?: throw ApiError("Anime 365 ответил что-то непонятное")
                    root["error"]?.jsonObject?.let { err ->
                        val code = err["code"]?.jsonPrimitive?.intOrNull ?: 0
                        val msg = runCatching { err["message"]!!.jsonPrimitive.content }.getOrNull().orEmpty()
                        when {
                            msg.contains("subscription", true) ||
                                msg.contains("premium", true) ||
                                msg.contains("подписк", true) -> throw SubscriptionRequired()
                            path != "/login" && code == 403 && (requireToken || msg.contains("login", true) || msg.contains("authorization", true)) ->
                                throw TokenRejectedException(msg)
                            code == 404 -> throw ApiHttpError(404, "Не найдено на Anime 365")
                            else -> throw ApiHttpError(code, msg.ifBlank { "Ошибка Anime 365 ($code)" })
                        }
                    }
                    AppJson.decodeFromJsonElement(ser, root["data"] ?: throw ApiError("Пустой ответ Anime 365"))
                }
            } catch (e: TokenRejectedException) {
                if ((requireToken || optionalToken) && !retriedToken && cookies.header().isNotEmpty()) {
                    retriedToken = true
                    saveToken(null)
                    continue
                }
                val hadSession = hasSession()
                if (requireToken || optionalToken) saveToken(null)
                throw sessionLost(hadSession)
            }
        }
    }

    private suspend fun page(path: String): String = mirrored { base -> text(Request.Builder().url(base + path).build()) }

    /**
     * Site forms check a signed token the server issues in the `csrf` cookie. The cookie holds it URL-encoded
     * ("…%3D%3D"); the form field must carry the decoded value, or the site answers 400. Without a token yet,
     * the login page is opened first to get one; a rejected (stale) token is replaced once and the form resent.
     */
    private suspend fun post(path: String, form: Map<String, String>): String = mirrored { base ->
        suspend fun send(): String {
            if (cookies["csrf"] == null) text(Request.Builder().url("$base/users/login").build())
            val raw = cookies["csrf"] ?: throw ApiError("Anime 365 не выдал ключ формы, попробуйте вход через сайт")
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

    // --- catalog ---------------------------------------------------------------------------------------
    private val seriesList = ListSerializer(Series.serializer())

    suspend fun catalog(
        query: String = "", offset: Int = 0, limit: Int = 30, type: String? = null,
        airing: Boolean = false, year: Int? = null, genre: Int? = null,
        genreIds: Set<Int> = emptySet(), season: String? = null,
    ): List<Series> {
        val q = buildList {
            add("fields=$CARD_FIELDS"); add("limit=$limit"); add("offset=$offset")
            if (query.isNotBlank()) add("query=" + java.net.URLEncoder.encode(query.trim(), "UTF-8"))
            type?.let { add("type=$it") }
            if (airing) add("isAiring=1")
            year?.let { add("year=$it") }
            season?.takeIf { it.isNotBlank() }?.let { add("season=" + java.net.URLEncoder.encode(it.trim(), "UTF-8")) }
            val genres = genreIds.filter { it > 0 }.sorted().ifEmpty { listOfNotNull(genre?.takeIf { it > 0 }) }
            when {
                genres.size == 1 -> add("chips=" + java.net.URLEncoder.encode("genre=${genres.first()}", "UTF-8"))
                genres.size > 1 -> add("chips=" + java.net.URLEncoder.encode("genre@=${genres.joinToString(",")};genre_op=and", "UTF-8"))
            }
        }.joinToString("&")
        return api("/series?$q", seriesList)
    }

    private val seriesCache = CoalescedCache<Long, Series>(maxSize = 64, ttlMs = 5 * 60_000L)
    private val malToSeriesCache = CoalescedCache<Long, Series?>(maxSize = 128, ttlMs = 15 * 60_000L)
    private val translationsCache = CoalescedCache<Long, List<Translation>>(maxSize = 32, ttlMs = 5 * 60_000L)
    private val airedCountCache = CoalescedCache<Long, Int>(maxSize = 128, ttlMs = 5 * 60_000L)

    fun peekSeries(id: Long): Series? = seriesCache.peek(id)
    fun peekByMal(malId: Long): Series? = malToSeriesCache.peek(malId)
    fun peekTranslations(seriesId: Long): List<Translation>? = translationsCache.peek(seriesId)

    /** Full title with its episode list. Cached briefly: going back and forth between pages stays instant. */
    suspend fun series(id: Long, force: Boolean = false): Series = seriesCache.getOrFetch(id, force) {
        api("/series/$id", Series.serializer()).also { s ->
            if (s.myAnimeListId > 0L) malToSeriesCache.put(s.myAnimeListId, s)
        }
    }

    suspend fun byMyAnimeList(malId: Long): Series? = malToSeriesCache.getOrFetch(malId) {
        api("/series?myAnimeListId=$malId&fields=$CARD_FIELDS&limit=1", seriesList).firstOrNull()
    }

    /** Cards for a curated list of MAL IDs in one batch request, preserving input order. */
    suspend fun byMyAnimeListIds(malIds: List<Long>): List<Series> {
        val unique = malIds.distinct().filter { it > 0L }
        if (unique.isEmpty()) return emptyList()
        val fetched = coroutineScope {
            unique.chunked(30).map { chunk ->
                async {
                    translationGate.withPermit {
                        runCatchingCancellable {
                            api("/series?fields=$CARD_FIELDS&limit=${chunk.size}&" + chunk.joinToString("&") { "myAnimeListId[]=$it" }, seriesList)
                        }.getOrDefault(emptyList())
                    }
                }
            }.awaitAll().flatten()
        }
        fetched.forEach { s -> if (s.myAnimeListId > 0L) malToSeriesCache.put(s.myAnimeListId, s) }
        val byMal = fetched.associateBy { it.myAnimeListId }
        return unique.mapNotNull { byMal[it] }
    }

    /** Cards for many titles in one request (lists from the site carry only ids and names). */
    suspend fun cards(ids: List<Long>): List<Series> = coroutineScope {
        ids.distinct().chunked(40).map { chunk ->
            async {
                translationGate.withPermit {
                    runCatchingCancellable {
                        api("/series?fields=$CARD_FIELDS&limit=${chunk.size}&" + chunk.joinToString("&") { "id[]=$it" }, seriesList)
                    }.getOrDefault(emptyList())
                }
            }
        }.awaitAll().flatten()
    }

    suspend fun episode(id: Long): Episode = api("/episodes/$id", Episode.serializer())

    private val translationList = ListSerializer(Translation.serializer())
    private val episodeList = ListSerializer(Episode.serializer())
    private val translationGate = kotlinx.coroutines.sync.Semaphore(3)
    private val translationFields = "id,episodeId,type,typeKind,typeLang,authorsSummary,height,priority,isActive,qualityType"

    /**
     * Every active translation of a whole series in 1 request (or paged via `afterId` above 1000 rows),
     * cached briefly with request coalescing so reopening a title doesn't flicker studios.
     */
    suspend fun translationsBySeries(seriesId: Long, force: Boolean = false): List<Translation> =
        translationsCache.getOrFetch(seriesId, force) {
            val out = ArrayList<Translation>()
            var afterId = 0L
            while (true) {
                val afterParam = if (afterId > 0L) "&afterId=$afterId" else ""
                val page = api(
                    "/translations?seriesId=$seriesId&isActive=1&limit=1000&fields=$translationFields$afterParam",
                    translationList,
                )
                out += page
                val lastId = page.maxOfOrNull { it.id } ?: break
                if (page.size < 1000 || lastId <= afterId) break
                afterId = lastId
            }
            out
        }

    /** Lightweight aired episode count for Library "+N серий" badges, excluding OP/ED/preview/bonuses. */
    suspend fun airedEpisodeCount(seriesId: Long): Int {
        peekSeries(seriesId)?.episodes?.let { return countAiredEpisodes(it) }
        return airedCountCache.getOrFetch(seriesId) {
            val fields = "id,episodeType,episodeInt,isActive"
            val out = ArrayList<Episode>()
            var offset = 0
            while (offset < 5000) {
                val page = api("/episodes?seriesId=$seriesId&isActive=1&limit=1000&offset=$offset&fields=$fields", episodeList)
                out += page
                if (page.size < 1000) break
                offset += page.size
            }
            countAiredEpisodes(out)
        }
    }

    /**
     * Every active translation of these episodes, trimmed to what the studio picker needs. Asked in batches of episodes
     * (the site answers at most 1000 rows per request, so each batch is paged), three batches at a time.
     */
    suspend fun translations(episodeIds: List<Long>): List<Translation> = coroutineScope {
        episodeIds.distinct().chunked(20).map { chunk ->
            async {
                translationGate.withPermit {
                    val ids = chunk.joinToString("&") { "episodeId[]=$it" }
                    val out = ArrayList<Translation>()
                    var offset = 0
                    while (true) {
                        val page = api("/translations?isActive=1&limit=1000&offset=$offset&fields=$translationFields&$ids", translationList)
                        out += page
                        if (page.size < 1000) break
                        offset += page.size
                    }
                    out
                }
            }
        }.awaitAll().flatten()
    }

    // --- playback --------------------------------------------------------------------------------------
    suspend fun embed(translationId: Long): Embed =
        apiRequest("/translations/embed/$translationId", Embed.serializer(), requireToken = true).also { e ->
            if (dumpDir != null) android.util.Log.d("A365", "embed $translationId: " + e.stream.joinToString { "${it.height}p×${it.urls.size}" })
        }

    /** Subtitle files are served to the signed-in session only, so they're fetched here rather than by the player. */
    suspend fun subtitles(url: String): String = mirrored { base ->
        val rawUrl = SitePages.resolve(base, url).toHttpUrl()
        val token = if (isSiteHost(rawUrl.host) && rawUrl.queryParameter("access_token").isNullOrBlank()) {
            accessToken?.takeIf { it.isNotBlank() }
                ?: if (cookies.header().isNotEmpty()) runCatchingCancellable { ensureAccessToken() }.getOrNull() else null
        } else null
        val reqUrl = if (!token.isNullOrBlank()) {
            rawUrl.newBuilder().addQueryParameter("access_token", token).build()
        } else {
            rawUrl
        }
        val body = text(Request.Builder().url(reqUrl).build())
        if (isHtmlResponse(body)) throw ApiError("Сервер вернул HTML вместо субтитров")
        body
    }

    // --- account ---------------------------------------------------------------------------------------

    suspend fun login(email: String, password: String): Profile {
        val cleanEmail = email.trim()
        val data = try {
            apiRequest(
                "/login",
                AccessTokenData.serializer(),
                queryParams = mapOf("app" to APP_ID, "email" to cleanEmail, "password" to password),
            )
        } catch (e: ApiHttpError) {
            if (e.code == 403) throw InvalidCredentials() else throw e
        }
        val token = data.accessToken.takeIf { it.isNotBlank() }
            ?: throw ApiError("Anime 365 не выдал access_token")
        // Wipe any prior account/guest cookies before storing the new session and signing in for /diagnostic.
        cookies.clear()
        saveToken(token)
        // Best-effort site login so /diagnostic video channel switching also has web cookies.
        runCatchingCancellable {
            post(
                "/users/login",
                mapOf("LoginForm[username]" to cleanEmail, "LoginForm[password]" to password, "dynpage" to "1", "yt0" to ""),
            )
        }
        return profile() ?: throw ApiError("Не получилось войти. Попробуйте вход через сайт")
    }

    /** The signed-in viewer, or null when the session is missing or expired. */
    suspend fun profile(cachedAvatarFor: ((Long) -> String?)? = null): Profile? {
        if (!hasSession()) return null
        if (accessToken.isNullOrBlank() && cookies.header().isNotEmpty()) {
            runCatchingCancellable { ensureAccessToken() }
        }
        var u = try {
            apiRequest("/me", ApiUser.serializer(), optionalToken = true)
        } catch (_: SignInRequired) {
            return null
        }
        // If a saved token was revoked (e.g. password reset) while site cookies remain valid, refresh the token once.
        if (!u.isLogined && !accessToken.isNullOrBlank() && cookies.header().isNotEmpty()) {
            saveToken(null)
            runCatchingCancellable { ensureAccessToken(forceRefresh = true) }
            u = try {
                apiRequest("/me", ApiUser.serializer(), optionalToken = true)
            } catch (_: SignInRequired) {
                return null
            }
        }
        if (!u.isLogined || u.id <= 0L) return null
        val subscribedUntil = if (u.isPremium) u.premiumUntil?.let { SitePages.parseSubscriptionUntil(it) } else null
        val apiAvatar = (u.avatarUrl ?: u.avatar)?.takeIf { it.isNotBlank() }?.let { raw ->
            mirrored { base -> SitePages.resolve(base, raw) }
        }
        val avatar = apiAvatar
            ?: cachedAvatarFor?.invoke(u.id)
            ?: (if (cookies.header().isNotEmpty()) {
                runCatchingCancellable {
                    mirrored { base -> SitePages.profile(text(Request.Builder().url("$base/users/profile?dynpage=1").build()), base)?.avatarUrl }
                }.getOrNull()
            } else null)
            ?: runCatchingCancellable {
                mirrored { base ->
                    SitePages.publicAvatar(text(Request.Builder().url("$base/users/${u.id}?dynpage=1").build()), base)
                }
            }.getOrNull()
        return Profile(u.id, u.name.ifBlank { "Профиль" }, avatar, u.isPremium, subscribedUntil)
    }

    fun logout() {
        cookies.clear()
        saveToken(null)
    }

    /** Called when the site turns out to have ended a session the app still holds (password changed, expired). */
    @Volatile var onSessionLost: (() -> Unit)? = null

    private fun sessionLost(hadSession: Boolean = hasSession()): SignInRequired {
        if (hadSession) onSessionLost?.invoke()
        return SignInRequired()
    }

    private val apiListEntries = ListSerializer(AnimeListEntry.serializer())
    private val watchNextList = ListSerializer(WatchNextItem.serializer())

    /** Every list of the viewer (or only [status] when specified), ordered by recently updated first. */
    suspend fun allLists(status: ListStatus? = null): List<ListEntry> {
        val out = ArrayList<ListEntry>()
        var offset = 0
        val pageLimit = 100
        while (offset < 10_000) {
            val q = buildMap {
                put("limit", pageLimit.toString())
                put("offset", offset.toString())
                if (status != null) put("status", status.apiName)
            }
            val page = apiRequest(
                "/me/anime-list",
                apiListEntries,
                requireToken = true,
                queryParams = q,
            )
            page.forEach { out += it.toListEntry() }
            if (page.size < pageLimit) break
            offset += page.size
        }
        return out
    }

    suspend fun listRecord(seriesId: Long): ListRecord = try {
        apiRequest("/me/anime-list/$seriesId", AnimeListEntry.serializer(), requireToken = true).toListRecord()
    } catch (e: ApiHttpError) {
        if (e.code == 404) ListRecord(null, 0, null) else throw e
    }

    private fun listJsonBody(
        seriesId: Long? = null,
        status: ListStatus? = null,
        watched: Int? = null,
        score: Int? = null,
        clearScore: Boolean = false,
        comment: String? = null,
        clearComment: Boolean = false,
    ): String = buildJsonObject {
        if (seriesId != null) put("seriesId", seriesId)
        if (status != null) put("status", status.apiName)
        if (watched != null) put("episodes", watched.coerceAtLeast(0))
        when {
            clearScore -> put("score", 0)
            score != null -> put("score", score.coerceIn(0, 10))
        }
        when {
            clearComment -> put("comment", JsonNull)
            comment != null -> put("comment", comment)
        }
    }.toString()

    suspend fun deleteListRecord(seriesId: Long) {
        try {
            apiRequest("/me/anime-list/$seriesId", JsonElement.serializer(), method = "DELETE", requireToken = true)
        } catch (e: ApiHttpError) {
            if (e.code != 404) throw e
        }
    }

    /** Sends only specified fields via PATCH (falling back to POST on 404), or POST when [existsHint] is false. */
    suspend fun patchListRecord(
        seriesId: Long,
        status: ListStatus? = null,
        watched: Int? = null,
        score: Int? = null,
        clearScore: Boolean = false,
        comment: String? = null,
        clearComment: Boolean = false,
        existsHint: Boolean = true,
        fallbackStatus: ListStatus = ListStatus.Watching,
        fallbackWatched: Int = 0,
        fallbackScore: Int? = null,
    ): ListEntry {
        val patchBody = listJsonBody(null, status, watched, score, clearScore, comment, clearComment)
        val postBody = listJsonBody(
            seriesId = seriesId,
            status = status ?: fallbackStatus,
            watched = watched ?: fallbackWatched,
            score = if (clearScore) 0 else (score ?: fallbackScore),
            clearScore = clearScore,
            comment = comment,
            clearComment = clearComment,
        )
        val saved = if (existsHint) {
            try {
                apiRequest("/me/anime-list/$seriesId", AnimeListEntry.serializer(), method = "PATCH", jsonBody = patchBody, requireToken = true)
            } catch (e: ApiHttpError) {
                if (e.code != 404) throw e
                apiRequest("/me/anime-list", AnimeListEntry.serializer(), method = "POST", jsonBody = postBody, requireToken = true)
            }
        } else {
            try {
                apiRequest("/me/anime-list", AnimeListEntry.serializer(), method = "POST", jsonBody = postBody, requireToken = true)
            } catch (e: ApiHttpError) {
                if (e.code != 409) throw e
                apiRequest("/me/anime-list/$seriesId", AnimeListEntry.serializer(), method = "PATCH", jsonBody = patchBody, requireToken = true)
            }
        }
        return saved.toListEntry()
    }

    /** [status] null removes the title from the list. Returns the saved entry, or null when deleted. */
    suspend fun setListRecord(
        seriesId: Long,
        status: ListStatus?,
        watched: Int,
        score: Int?,
        comment: String? = null,
        existsHint: Boolean = true,
    ): ListEntry? {
        if (status == null) {
            deleteListRecord(seriesId)
            return null
        }
        return patchListRecord(
            seriesId = seriesId,
            status = status,
            watched = watched,
            score = score,
            clearScore = score == null,
            comment = comment?.takeIf { it.isNotEmpty() },
            clearComment = comment?.isEmpty() == true,
            existsHint = existsHint,
            fallbackStatus = status,
            fallbackWatched = watched,
            fallbackScore = score,
        )
    }

    /** Marks the episode of this translation as watched; the site returns the updated list entry. */
    suspend fun markWatched(translationId: Long): ListEntry? =
        apiRequest(
            "/translations/$translationId/watched",
            WatchedResult.serializer(),
            method = "POST",
            requireToken = true,
        ).userRate?.toListEntry()

    /** Next unwatched episodes from "Смотрю" and "Запланировано", ordered as on the site. */
    suspend fun watchNext(limit: Int = 50, offset: Int = 0): List<WatchNextItem> =
        apiRequest(
            "/me/watch-next",
            watchNextList,
            requireToken = true,
            queryParams = mapOf("limit" to limit.coerceIn(1, 100).toString(), "offset" to offset.coerceAtLeast(0).toString()),
        )

    // --- video channels ----------------------------------------------------------------------------------

    /** The account's video channels and which one it uses, from the site's connection test page. */
    suspend fun channels(): ChannelSetup {
        val html = page("/diagnostic")
        if (SitePages.isSignedOut(html)) throw ApiError("Войдите через сайт, чтобы переключать видеоканалы")
        return ChannelPage.parse(html) ?: throw ApiError("Не получилось узнать каналы Anime 365")
    }

    /** Switches the account to channel [id]: every video link after this comes from it. */
    suspend fun setChannel(id: Int) {
        val raw = post("/diagnostic/setChannel", mapOf("channel" to id.toString()))
        val ok = runCatching { AppJson.parseToJsonElement(raw).jsonObject["ok"]?.jsonPrimitive?.content == "true" }.getOrDefault(false)
        if (!ok) throw ApiError("Anime 365 не переключил канал")
    }

    private val channelHttp by lazy {
        http.newBuilder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(4, TimeUnit.SECONDS).callTimeout(14, TimeUnit.SECONDS).build()
    }

    /**
     * Downloads [seconds] of the channel's test file (after the first byte, so a slow handshake doesn't count
     * against it) and returns the speed. A channel the network blocks answers, sends ~20 KB and goes silent, so it
     * comes out at a few KB/s rather than failing outright.
     */
    suspend fun measure(channel: VideoChannel, seconds: Int = 5, maxBytes: Long = 8_000_000): ChannelSpeed = withContext(Dispatchers.IO) {
        suspend fun one(url: String): Double {
            val t0 = System.nanoTime()
            var first = 0L
            var got = 0L
            var code = 0
            val bust = url + (if ('?' in url) "&" else "?") + "_=" + System.nanoTime().toString(36)
            val err = runCatchingCancellable {
                channelHttp.newCall(Request.Builder().url(bust).header("Range", "bytes=0-${maxBytes - 1}").build()).await().use { r ->
                    code = r.code
                    if (!r.isSuccessful) return@use
                    val src = r.body?.source() ?: return@use
                    val buf = okio.Buffer()
                    while (got < maxBytes) {
                        currentCoroutineContext().ensureActive()
                        val n = src.read(buf, 64 * 1024)
                        if (n < 0) break
                        if (first == 0L) first = System.nanoTime()
                        got += n; buf.clear()
                        if (System.nanoTime() - first > seconds * 1_000_000_000L) break
                    }
                }
            }.exceptionOrNull()
            val end = System.nanoTime()
            val sec = if (first > 0) (end - first) / 1e9 else (end - t0) / 1e9
            val speed = if (sec > 0.05) got / sec else if (got > 0) got / 0.05 else 0.0
            if (dumpDir != null) android.util.Log.d(
                "A365", "channel ${channel.id} ${java.net.URI(url).host}: $code, ${got / 1024} KB, ttfb ${if (first > 0) (first - t0) / 1_000_000 else -1} ms, " +
                    "${(speed / 1024).toInt()} KB/s" + (err?.let { " ($it)" } ?: ""),
            )
            return speed
        }
        val main = one(channel.testUrl)
        val best = if (main < ChannelSpeed.WORKS && channel.fallbackUrl != null) maxOf(main, one(channel.fallbackUrl)) else main
        ChannelSpeed(best)
    }

}
