package app.neifur.core

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.neifur.BuildConfig
import app.neifur.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.concurrent.TimeUnit

const val TELEGRAM_CHANNEL = "neifur365"
const val TELEGRAM_CHANNEL_URL = "https://t.me/neifur365"
const val TELEGRAM_WEB_PREVIEW_URL = "https://t.me/s/neifur365"
const val GITHUB_REPO_URL = "https://github.com/kovidoff/Neifur365"
const val GITHUB_RELEASES_URL = "https://github.com/kovidoff/Neifur365/releases/latest"
const val GITHUB_LATEST_API_URL = "https://api.github.com/repos/kovidoff/Neifur365/releases/latest"

private val APK_VERSION_RE = Regex("""Neifur365-v?(\d+(?:\.\d+){1,3})\.apk""", RegexOption.IGNORE_CASE)
private val TAG_VERSION_RE = Regex("""^v?(\d+(?:\.\d+){1,3})""", RegexOption.IGNORE_CASE)
private val MULTI_NEWLINE_RE = Regex("""\n{3,}""")

@Serializable
enum class UpdateSource { Telegram, GitHub }

@Serializable
data class UpdateInfo(
    val version: String,
    val notes: String = "",
    val telegramPostId: Int? = null,
    val webUrl: String = TELEGRAM_CHANNEL_URL,
    val githubUrl: String? = GITHUB_RELEASES_URL,
    val source: UpdateSource = UpdateSource.Telegram,
) {
    val telegramDeepLink: String
        get() = if (telegramPostId != null) {
            "tg://resolve?domain=$TELEGRAM_CHANNEL&post=$telegramPostId"
        } else {
            "tg://resolve?domain=$TELEGRAM_CHANNEL"
        }

    val telegramWebUrl: String
        get() = if (telegramPostId != null) {
            "https://t.me/$TELEGRAM_CHANNEL/$telegramPostId"
        } else {
            TELEGRAM_CHANNEL_URL
        }
}

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val checkedAt: Long) : UpdateCheckState
    data class Available(val info: UpdateInfo, val checkedAt: Long) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

internal fun compareSemVer(a: String, b: String): Int {
    fun parts(raw: String): List<Int> {
        val core = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')
        if (core.isBlank()) return listOf(0)
        return core.split('.').map { it.toIntOrNull() ?: 0 }
    }
    val pa = parts(a)
    val pb = parts(b)
    val n = maxOf(pa.size, pb.size)
    for (i in 0 until n) {
        val da = pa.getOrElse(i) { 0 }
        val db = pb.getOrElse(i) { 0 }
        if (da != db) return da.compareTo(db)
    }
    return 0
}

internal fun isNewerVersion(candidate: String, current: String): Boolean =
    compareSemVer(candidate, current) > 0

private fun extractPostText(el: Element?): String {
    if (el == null) return ""
    val clone = el.clone()
    clone.select("br").after("\n")
    clone.select("p").after("\n\n")
    return clone.wholeText()
        .lines()
        .joinToString("\n") { it.trimEnd() }
        .replace(MULTI_NEWLINE_RE, "\n\n")
        .trim()
}

internal fun isRecognizedTelegramChannelHtml(html: String): Boolean =
    html.contains("tgme_widget_message") || html.contains("tgme_channel_info")

internal fun parseTelegramChannelUpdates(html: String): UpdateInfo? {
    if (html.isBlank()) return null
    val doc: Document = Jsoup.parse(html, "https://t.me/")
    val messages = doc.select(".tgme_widget_message")
    if (messages.isEmpty()) return null

    data class ParsedPost(val postId: Int?, val apkVersion: String?, val text: String)

    val parsed = messages.map { msg ->
        val rawPost = msg.attr("data-post").trim()
        val postId = rawPost.substringAfterLast('/', "").toIntOrNull()
        val apkVersion = msg.select(".tgme_widget_message_document_title")
            .firstNotNullOfOrNull { titleEl ->
                APK_VERSION_RE.find(titleEl.text())?.groupValues?.get(1)
            }
        val text = extractPostText(msg.selectFirst(".tgme_widget_message_text"))
        ParsedPost(postId, apkVersion, text)
    }

    var best: UpdateInfo? = null
    parsed.forEachIndexed { idx, post ->
        val ver = post.apkVersion ?: return@forEachIndexed
        var notes = post.text
        if (notes.isBlank() && idx > 0) {
            val prev = parsed[idx - 1]
            if (prev.apkVersion == null && prev.text.contains(ver, ignoreCase = true)) {
                notes = prev.text
            }
        }
        val postUrl = if (post.postId != null) "https://t.me/$TELEGRAM_CHANNEL/${post.postId}" else TELEGRAM_CHANNEL_URL
        val candidate = UpdateInfo(
            version = ver,
            notes = notes.trim(),
            telegramPostId = post.postId,
            webUrl = postUrl,
            githubUrl = GITHUB_RELEASES_URL,
            source = UpdateSource.Telegram,
        )
        val cur = best
        if (cur == null) {
            best = candidate
        } else {
            val cmp = compareSemVer(candidate.version, cur.version)
            if (cmp > 0 || (cmp == 0 && (candidate.telegramPostId ?: -1) > (cur.telegramPostId ?: -1))) {
                best = candidate
            }
        }
    }
    return best
}

internal fun parseGitHubReleaseUpdate(json: String): UpdateInfo? {
    if (json.isBlank()) return null
    val root = runCatching { AppJson.parseToJsonElement(json).jsonObject }.getOrNull() ?: return null
    if (root["draft"]?.jsonPrimitive?.booleanOrNull == true) return null
    if (root["prerelease"]?.jsonPrimitive?.booleanOrNull == true) return null
    val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val ver = TAG_VERSION_RE.find(tag)?.groupValues?.get(1) ?: return null
    val body = root["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") } ?: GITHUB_RELEASES_URL
    return UpdateInfo(
        version = ver,
        notes = body,
        telegramPostId = null,
        webUrl = htmlUrl,
        githubUrl = htmlUrl,
        source = UpdateSource.GitHub,
    )
}

fun openTelegramChannel(ctx: Context, postId: Int? = null) {
    val deep = if (postId != null) {
        "tg://resolve?domain=$TELEGRAM_CHANNEL&post=$postId"
    } else {
        "tg://resolve?domain=$TELEGRAM_CHANNEL"
    }
    val web = if (postId != null) {
        "https://t.me/$TELEGRAM_CHANNEL/$postId"
    } else {
        TELEGRAM_CHANNEL_URL
    }
    val tried = runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(deep)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    if (tried.isFailure || tried.exceptionOrNull() is ActivityNotFoundException) {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(web)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

class AppUpdater(
    http: OkHttpClient,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
) {
    private val checkHttp = http.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
    private val checkMutex = Mutex()
    private val _state = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val state: StateFlow<UpdateCheckState> = _state

    init {
        scope.launch {
            val lastAt = prefs.lastUpdateCheckAt()
            val cached = prefs.cachedUpdate()
            if (cached != null) {
                if (isNewerVersion(cached.version, BuildConfig.VERSION_NAME)) {
                    _state.value = UpdateCheckState.Available(cached, lastAt)
                } else {
                    prefs.setCachedUpdate(null)
                    if (lastAt > 0L) _state.value = UpdateCheckState.UpToDate(lastAt)
                }
            }
        }
    }

    fun checkInBackgroundIfDue() {
        scope.launch {
            if (!prefs.autoCheckUpdates.first()) return@launch
            val lastAt = prefs.lastUpdateCheckAt()
            val now = System.currentTimeMillis()
            if (lastAt > 0L && now - lastAt < 12 * 3600_000L) return@launch
            checkNow(manual = false)
        }
    }

    suspend fun checkNow(manual: Boolean = false) = checkMutex.withLock {
        val prevState = _state.value
        if (manual) _state.value = UpdateCheckState.Checking
        val fetched: Result<UpdateInfo?> = try {
            withContext(Dispatchers.IO) {
                var tgRecognized = false
                val tgResult = runCatchingCancellable {
                    val req = Request.Builder()
                        .url(TELEGRAM_WEB_PREVIEW_URL)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/144.0.0.0 Mobile Safari/537.36")
                        .header("Cache-Control", "no-cache")
                        .build()
                    checkHttp.newCall(req).await().use { r ->
                        if (!r.isSuccessful) error("HTTP ${r.code}")
                        val body = r.body?.string().orEmpty()
                        tgRecognized = isRecognizedTelegramChannelHtml(body)
                        parseTelegramChannelUpdates(body)
                    }
                }
                val tgInfo = tgResult.getOrNull()
                if (tgInfo != null) {
                    Result.success(tgInfo)
                } else {
                    val ghResult = runCatchingCancellable {
                        val req = Request.Builder()
                            .url(GITHUB_LATEST_API_URL)
                            .header("Accept", "application/vnd.github+json")
                            .header("User-Agent", "Neifur365/${BuildConfig.VERSION_NAME}")
                            .header("Cache-Control", "no-cache")
                            .build()
                        checkHttp.newCall(req).await().use { r ->
                            if (!r.isSuccessful) error("HTTP ${r.code}")
                            parseGitHubReleaseUpdate(r.body?.string().orEmpty())
                        }
                    }
                    when {
                        ghResult.isSuccess -> ghResult
                        tgResult.isSuccess && tgRecognized -> Result.success(null)
                        else -> if (ghResult.isFailure) ghResult else Result.failure(IllegalStateException("Не удалось распознать страницу обновлений"))
                    }
                }
            }
        } catch (c: kotlinx.coroutines.CancellationException) {
            if (_state.value is UpdateCheckState.Checking) _state.value = prevState
            throw c
        }

        try {
            fetched.fold(
                onSuccess = { info ->
                    val now = System.currentTimeMillis()
                    prefs.setLastUpdateCheckAt(now)
                    if (info != null && isNewerVersion(info.version, BuildConfig.VERSION_NAME)) {
                        prefs.setCachedUpdate(info)
                        _state.value = UpdateCheckState.Available(info, now)
                    } else {
                        prefs.setCachedUpdate(null)
                        _state.value = UpdateCheckState.UpToDate(now)
                    }
                },
                onFailure = {
                    if (manual) {
                        _state.value = UpdateCheckState.Error("Не удалось проверить обновления. Проверьте интернет")
                    } else if (_state.value is UpdateCheckState.Checking) {
                        _state.value = prevState
                    }
                },
            )
        } finally {
            if (_state.value is UpdateCheckState.Checking) _state.value = prevState
        }
    }
}
