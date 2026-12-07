package app.neifur.core

import android.app.Application
import android.content.Context
import android.os.Build
import app.neifur.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DebugLevel(val code: String) {
    Info("I"),
    Warn("W"),
    Error("E"),
}

data class DebugEvent(
    val id: Long,
    val timeMs: Long,
    val level: DebugLevel,
    val tag: String,
    val message: String,
)

data class SavedCrash(
    val timeMs: Long,
    val summary: String,
    val trace: String,
)

data class DebugSummary(
    val versionName: String,
    val versionCode: Int,
    val buildType: String,
    val device: String,
    val androidVersion: String,
    val apiLevel: Int,
    val mirror: String,
    val channel: String,
    val iconTitle: String,
    val online: Boolean,
    val cacheSize: String,
    val downloadsSize: String,
    val labs: String = "по умолчанию",
)

private val URL_QUERY_RE = Regex("""(https?://[^\s?#"<>()\[\]]+)\?[^\s"'<>)\]]+""")
private val BEARER_RE = Regex("""(?i)\b(Bearer|Basic)\s+[A-Za-z0-9\-._~+/]+=*""")
private val JSON_SECRET_RE = Regex(
    """(?i)"(access_token|refresh_token|token|authorization|cookie|set-cookie|phpsessid|csrf|csrf_token|password|passwd|secret|api_key|apikey|email|session)"\s*:\s*"[^"]*""""
)
private val KV_SECRET_RE = Regex(
    """(?i)\b(access_token|refresh_token|token|authorization|cookie|set-cookie|phpsessid|csrf|csrf_token|password|passwd|secret|api_key|apikey|email|session)\s*([=:])\s*(?!Bearer\b|Basic\b|<redacted>)([^\s,;'"&]+)"""
)
private val EMAIL_RE = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")

/** Redacts query strings, tokens, cookies, passwords, and emails before logging or exporting reports. */
internal fun sanitizeDebugText(raw: String, maxLen: Int = 600): String {
    if (raw.isBlank()) return ""
    var s = raw.replace('\r', ' ').replace('\n', ' ').trim()
    s = URL_QUERY_RE.replace(s) { "${it.groupValues[1]}?<redacted>" }
    s = BEARER_RE.replace(s) { "${it.groupValues[1]} <redacted>" }
    s = JSON_SECRET_RE.replace(s) { "\"${it.groupValues[1]}\":\"<redacted>\"" }
    s = KV_SECRET_RE.replace(s) { m ->
        val sep = m.groupValues[2]
        "${m.groupValues[1]}$sep<redacted>"
    }
    s = EMAIL_RE.replace(s, "<redacted>")
    return if (maxLen in 1 until s.length) s.take(maxLen).trimEnd() + "..." else s
}

internal fun sanitizeTrace(raw: String, maxChars: Int = 6000): String {
    if (raw.isBlank()) return ""
    val cleaned = raw.lines()
        .joinToString("\n") { line -> sanitizeDebugText(line, maxLen = 400) }
        .trim()
    return if (cleaned.length > maxChars) cleaned.take(maxChars).trimEnd() + "\n... (truncated)" else cleaned
}

internal fun formatDebugTime(timeMs: Long, withDate: Boolean = false): String {
    val pattern = if (withDate) "yyyy-MM-dd HH:mm:ss" else "HH:mm:ss"
    return SimpleDateFormat(pattern, Locale.US).format(Date(timeMs))
}

/** Maps exceptions into readable text that stays immune to R8 class-name minification. */
internal fun describeDebugError(err: Throwable): String {
    val msg = err.message?.takeIf { it.isNotBlank() }?.let { sanitizeDebugText(it, 180) }
    val core = when (err) {
        is HttpError -> "HTTP ${err.code}"
        is ApiError -> if (msg != null) "ApiError: $msg" else "ApiError"
        is java.net.SocketTimeoutException -> "Timeout"
        is java.net.UnknownHostException -> "DNS / no internet"
        is java.net.ConnectException -> "Connection failed"
        is javax.net.ssl.SSLException -> "SSL error"
        is java.io.InterruptedIOException -> "IO timeout"
        is java.io.IOException -> if (msg != null) "IO error: $msg" else "IO error"
        else -> {
            val cls = err.javaClass.simpleName.takeIf { it.length > 3 } ?: "Error"
            if (msg != null) "$cls: $msg" else cls
        }
    }
    return sanitizeDebugText(core, 240)
}

internal fun buildDebugReport(
    summary: DebugSummary,
    crash: SavedCrash?,
    events: List<DebugEvent>,
): String = buildString {
    appendLine("=== Neifur 365 Debug Report ===")
    appendLine("Generated: ${formatDebugTime(System.currentTimeMillis(), withDate = true)}")
    appendLine()
    appendLine("[Device & App]")
    appendLine("Version: ${summary.versionName} (${summary.versionCode}) [${summary.buildType}]")
    appendLine("Device: ${sanitizeDebugText(summary.device, 120)}")
    appendLine("Android: ${summary.androidVersion} (API ${summary.apiLevel})")
    appendLine("Network: ${if (summary.online) "Online" else "Offline"}")
    appendLine("Mirror: ${sanitizeDebugText(summary.mirror, 120)}")
    appendLine("Channel: ${sanitizeDebugText(summary.channel, 120)}")
    appendLine("Launcher Icon: ${sanitizeDebugText(summary.iconTitle, 80)}")
    appendLine("Labs: ${sanitizeDebugText(summary.labs, 120)}")
    appendLine("Cache: ${summary.cacheSize} | Downloads: ${summary.downloadsSize}")
    appendLine()
    if (crash != null) {
        appendLine("[Last Crash]")
        appendLine("Time: ${formatDebugTime(crash.timeMs, withDate = true)}")
        appendLine("Summary: ${sanitizeDebugText(crash.summary, 300)}")
        appendLine(sanitizeTrace(crash.trace))
        appendLine()
    }
    appendLine("[Events (${events.size})]")
    if (events.isEmpty()) {
        appendLine("(no events recorded)")
    } else {
        events.forEach { ev ->
            appendLine("${formatDebugTime(ev.timeMs)} [${ev.level.code}/${sanitizeDebugText(ev.tag, 32)}] ${sanitizeDebugText(ev.message)}")
        }
    }
}.trimEnd() + "\n"

/** Lightweight in-memory ring buffer and crash file capture with zero disk writes during normal use. */
object DebugLog {
    internal const val MAX_EVENTS = 200
    private const val CRASH_FILE = "last_crash.txt"

    private val lock = Any()
    private val buffer = ArrayDeque<DebugEvent>(MAX_EVENTS)
    private var nextId = 1L
    private var crashDir: File? = null
    private var installed = false

    private val _events = MutableStateFlow<List<DebugEvent>>(emptyList())
    val events: StateFlow<List<DebugEvent>> = _events.asStateFlow()

    private val _lastCrash = MutableStateFlow<SavedCrash?>(null)
    val lastCrash: StateFlow<SavedCrash?> = _lastCrash.asStateFlow()

    fun install(app: Application) {
        synchronized(lock) {
            if (installed) return
            installed = true
            val dir = File(app.filesDir, "debug").apply { mkdirs() }
            crashDir = dir
            _lastCrash.value = readCrashFile(File(dir, CRASH_FILE))
            val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching { recordCrash(dir, thread.name, throwable) }
                prevHandler?.uncaughtException(thread, throwable)
            }
        }
        i("App", "Start v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) on Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    }

    fun i(tag: String, msg: String) = append(DebugLevel.Info, tag, msg)

    fun w(tag: String, msg: String) = append(DebugLevel.Warn, tag, msg)

    fun e(tag: String, msg: String, err: Throwable? = null) {
        val full = if (err != null) "$msg (${describeDebugError(err)})" else msg
        append(DebugLevel.Error, tag, full)
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _events.value = emptyList()
            crashDir?.let { runCatching { File(it, CRASH_FILE).delete() } }
            _lastCrash.value = null
        }
    }

    fun writeReportFile(ctx: Context, report: String): File {
        val dir = File(ctx.cacheDir, "debug").apply { mkdirs() }
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.name.startsWith("neifur365-debug-")) {
                runCatching { f.delete() }
            }
        }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        return File(dir, "neifur365-debug-$stamp.txt").apply {
            writeText(report, Charsets.UTF_8)
        }
    }

    internal fun resetForTest() {
        synchronized(lock) {
            buffer.clear()
            nextId = 1L
            _events.value = emptyList()
            _lastCrash.value = null
        }
    }

    private fun append(level: DebugLevel, tag: String, msg: String) {
        val cleanTag = sanitizeDebugText(tag, 32).ifEmpty { "App" }
        val cleanMsg = sanitizeDebugText(msg)
        if (cleanMsg.isEmpty()) return
        synchronized(lock) {
            if (buffer.size >= MAX_EVENTS) buffer.removeFirst()
            buffer.addLast(DebugEvent(nextId++, System.currentTimeMillis(), level, cleanTag, cleanMsg))
            _events.value = buffer.toList()
        }
    }

    private fun recordCrash(dir: File, threadName: String, err: Throwable) {
        val now = System.currentTimeMillis()
        val summary = sanitizeDebugText(
            "[$threadName] ${err.javaClass.simpleName}${err.message?.let { ": $it" }.orEmpty()}",
            300,
        )
        val trace = sanitizeTrace(err.stackTraceToString())
        File(dir, CRASH_FILE).writeText("$now\n$summary\n$trace", Charsets.UTF_8)
        _lastCrash.value = SavedCrash(now, summary, trace)
    }

    private fun readCrashFile(file: File): SavedCrash? {
        if (!file.isFile) return null
        val lines = runCatching { file.readLines(Charsets.UTF_8) }.getOrNull() ?: return null
        if (lines.size < 2) return null
        val ts = lines[0].toLongOrNull() ?: return null
        val summary = lines[1]
        val trace = lines.drop(2).joinToString("\n")
        return SavedCrash(ts, summary, trace)
    }
}
