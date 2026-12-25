package app.neifur.downloads

import android.app.Application
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import app.neifur.AnimeStub
import app.neifur.core.ApiError
import app.neifur.core.AppJson
import app.neifur.core.DebugLog
import app.neifur.core.userMessage
import app.neifur.data.Prefs
import app.neifur.data.a365.Anime365
import app.neifur.data.a365.Episode
import app.neifur.data.a365.Picker
import app.neifur.data.a365.Translation
import app.neifur.data.a365.TranslationKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** One episode saved on this phone for offline playback (MP4 + optional ASS subtitles). */
@Serializable
data class DownloadedEpisode(
    val episodeId: Long,
    val animeId: String,
    val animeTitle: String,
    val animePoster: String? = null,
    val episodeNumber: Int,
    val episodeLabel: String,
    val translationId: Long,
    val translationKind: String,
    val studioKey: String,
    val studioName: String,
    val subLang: String = "ru",
    val height: Int,
    val videoFile: String,
    val subFile: String? = null,
    val sizeBytes: Long,
    val downloadedAt: Long,
) {
    fun toEpisode(): Episode = Episode(
        id = episodeId,
        episodeFull = episodeLabel,
        episodeInt = episodeNumber.toDouble(),
        seriesId = animeId.toLongOrNull() ?: 0L,
    )

    fun toTranslation(): Translation {
        val kind = runCatching { TranslationKind.valueOf(translationKind) }.getOrDefault(TranslationKind.VoiceRu)
        val (typeStr, typeKind, typeLang) = when (kind) {
            TranslationKind.VoiceRu -> Triple("voiceRu", "voice", "ru")
            TranslationKind.SubRu -> Triple("subRu", "sub", "ru")
            TranslationKind.VoiceEn -> Triple("voiceEn", "voice", "en")
            TranslationKind.SubEn -> Triple("subEn", "sub", "en")
            TranslationKind.VoiceUk -> Triple("voiceUk", "voice", "uk")
            TranslationKind.SubUk -> Triple("subUk", "sub", "uk")
            TranslationKind.SubJa -> Triple("subJa", "sub", "ja")
            TranslationKind.Raw -> Triple("raw", "raw", "ja")
            TranslationKind.Hidden -> Triple("voiceRu", "voice", "ru")
        }
        return Translation(
            id = translationId,
            authorsSummary = studioName,
            type = typeStr,
            typeKind = typeKind,
            typeLang = typeLang,
            episodeId = episodeId,
            height = height,
        )
    }

    fun stub(): AnimeStub = AnimeStub(animeId, animeTitle, animePoster)
}

/** One anime's downloaded episodes grouped together for the Downloads screen and offline Home. */
data class DownloadedAnime(
    val animeId: String,
    val title: String,
    val poster: String?,
    val episodes: List<DownloadedEpisode>,
) {
    val totalBytes: Long get() = episodes.sumOf { it.sizeBytes }
    val latestAt: Long get() = episodes.maxOfOrNull { it.downloadedAt } ?: 0L
    fun stub(): AnimeStub = AnimeStub(animeId, title, poster)
}

/** Live state of an in-flight or failed download. */
sealed interface DownloadStatus {
    val episodeId: Long
    val animeId: String
    val animeTitle: String
    val animePoster: String?
    val episodeNumber: Int
    val episodeLabel: String

    data class Queued(
        override val episodeId: Long,
        override val animeId: String,
        override val animeTitle: String,
        override val animePoster: String?,
        override val episodeNumber: Int,
        override val episodeLabel: String,
    ) : DownloadStatus

    data class Running(
        override val episodeId: Long,
        override val animeId: String,
        override val animeTitle: String,
        override val animePoster: String?,
        override val episodeNumber: Int,
        override val episodeLabel: String,
        val progress: Float,
        val bytes: Long,
        val totalBytes: Long,
    ) : DownloadStatus

    data class WaitingWifi(
        override val episodeId: Long,
        override val animeId: String,
        override val animeTitle: String,
        override val animePoster: String?,
        override val episodeNumber: Int,
        override val episodeLabel: String,
    ) : DownloadStatus

    data class Paused(
        override val episodeId: Long,
        override val animeId: String,
        override val animeTitle: String,
        override val animePoster: String?,
        override val episodeNumber: Int,
        override val episodeLabel: String,
        val bytes: Long = 0L,
        val totalBytes: Long = 0L,
    ) : DownloadStatus {
        val progress: Float get() = if (totalBytes > 0L) (bytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    }

    data class Failed(
        override val episodeId: Long,
        override val animeId: String,
        override val animeTitle: String,
        override val animePoster: String?,
        override val episodeNumber: Int,
        override val episodeLabel: String,
        val message: String,
    ) : DownloadStatus
}

data class DownloadsState(
    val items: List<DownloadedEpisode> = emptyList(),
    val active: Map<Long, DownloadStatus> = emptyMap(),
    val loaded: Boolean = false,
) {
    val totalBytes: Long get() = items.sumOf { it.sizeBytes }
    val runningCount: Int get() = active.values.count { it is DownloadStatus.Queued || it is DownloadStatus.Running }
    val pausedCount: Int get() = active.values.count { it is DownloadStatus.Paused }
    val hasPausable: Boolean get() = runningCount > 0 || active.values.any { it is DownloadStatus.WaitingWifi }
    val currentRunning: DownloadStatus.Running? get() = active.values.filterIsInstance<DownloadStatus.Running>().firstOrNull()

    fun find(episodeId: Long): DownloadedEpisode? = items.firstOrNull { it.episodeId == episodeId }
    fun isDownloaded(episodeId: Long): Boolean = items.any { it.episodeId == episodeId }

    fun byAnime(): List<DownloadedAnime> = items
        .groupBy { it.animeId }
        .map { (id, list) ->
            val newest = list.maxBy { it.downloadedAt }
            DownloadedAnime(id, newest.animeTitle, newest.animePoster, list.sortedBy { it.episodeNumber })
        }
        .sortedByDescending { it.latestAt }
}

@Serializable
internal data class QueuedDownloadDto(
    val episodeId: Long,
    val animeId: String,
    val animeTitle: String,
    val animePoster: String? = null,
    val episodeNumber: Int,
    val episodeLabel: String,
    val pickKey: String? = null,
    val pickName: String? = null,
    val bytes: Long = 0L,
    val totalBytes: Long = 0L,
)

internal fun encodeDownloadQueue(items: List<QueuedDownloadDto>): String =
    AppJson.encodeToString(ListSerializer(QueuedDownloadDto.serializer()), items)

internal enum class SnapshotReadStatus { PrimaryOk, BackupRecovered, Failed }

internal data class SnapshotRead<T>(val items: List<T>, val status: SnapshotReadStatus)

internal fun shouldCleanupOrphanParts(
    indexStatus: SnapshotReadStatus,
    queueStatus: SnapshotReadStatus,
): Boolean = indexStatus == SnapshotReadStatus.PrimaryOk && queueStatus == SnapshotReadStatus.PrimaryOk

private fun <T> readSnapshot(primary: File, backup: File, decode: (String) -> List<T>): SnapshotRead<T> {
    if (!primary.exists() && !backup.exists()) return SnapshotRead(emptyList(), SnapshotReadStatus.PrimaryOk)
    runCatching { decode(primary.readText()) }
        .onSuccess { return SnapshotRead(it, SnapshotReadStatus.PrimaryOk) }
    runCatching { decode(backup.readText()) }
        .onSuccess { return SnapshotRead(it, SnapshotReadStatus.BackupRecovered) }
    return SnapshotRead(emptyList(), SnapshotReadStatus.Failed)
}

internal fun readQueueSnapshot(queueFile: File, backupFile: File) =
    readSnapshot(queueFile, backupFile) { decodeDownloadQueueStrict(it).getOrThrow() }

// Keep a valid backup until the next complete primary is ready. Both renames stay on the same volume.
internal fun writeDownloadSnapshot(target: File, text: String, valid: (String) -> Boolean): Result<Unit> = runCatching {
    fun replace(file: File, content: String) {
        val tmp = File.createTempFile(file.name, ".tmp", file.parentFile)
        try {
            tmp.outputStream().use { out ->
                out.write(content.toByteArray())
                out.fd.sync()
            }
            Files.move(tmp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
    }
    if (target.exists()) {
        val previous = target.readText()
        if (valid(previous)) replace(File(target.parentFile, "${target.name}.bak"), previous)
    }
    replace(target, text)
}

internal fun decodeDownloadQueueStrict(raw: String): Result<List<QueuedDownloadDto>> =
    runCatching { AppJson.decodeFromString(ListSerializer(QueuedDownloadDto.serializer()), raw) }

internal fun decodeDownloadQueue(raw: String): List<QueuedDownloadDto> =
    decodeDownloadQueueStrict(raw).getOrDefault(emptyList())

/** Resolved local video and optional subtitle file ready for libmpv. */
data class LocalEpisode(val meta: DownloadedEpisode, val video: File, val sub: File?)

/** Human-readable size in Russian ("148 МБ", "1,4 ГБ", "< 1 МБ"). */
fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 МБ"
    bytes < 1L shl 20 -> "< 1 МБ"
    bytes < 1L shl 30 -> "${bytes / (1L shl 20)} МБ"
    else -> String.format(Locale.forLanguageTag("ru"), "%.1f ГБ", bytes / (1024.0 * 1024.0 * 1024.0))
}

/** Parses total entity length from an HTTP `Content-Range` header (e.g. `"bytes 100-199/500"` → `500L`). */
internal fun parseContentRangeTotal(header: String?): Long? {
    val totalStr = header?.substringAfter('/', "")?.trim()?.takeIf { it.isNotEmpty() && it != "*" } ?: return null
    return totalStr.toLongOrNull()?.takeIf { it > 0L }
}

private val STRICT_CONTENT_RANGE_REGEX = Regex("""bytes\s+(\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE)

internal sealed interface DownloadResponseCheck {
    data class Valid(val isPartial: Boolean, val totalBytes: Long, val endExclusive: Long = totalBytes) : DownloadResponseCheck {
        fun accepts(written: Long, count: Int): Boolean =
            endExclusive == 0L || written <= endExclusive - count
    }
    data object RestartFromZero : DownloadResponseCheck
    data class Invalid(val reason: String) : DownloadResponseCheck
}

internal fun validateDownloadResponse(
    code: Int,
    contentType: String?,
    contentRange: String?,
    contentLength: Long,
    existing: Long,
): DownloadResponseCheck {
    val ct = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    if (ct.startsWith("text/") || "html" in ct || "json" in ct || "xml" in ct) {
        return DownloadResponseCheck.Invalid("Сервер вернул страницу ошибки вместо видео")
    }
    return when (code) {
        206 -> {
            val match = contentRange?.trim()?.let { STRICT_CONTENT_RANGE_REGEX.matchEntire(it) }
                ?: return if (existing > 0L) DownloadResponseCheck.RestartFromZero
                else DownloadResponseCheck.Invalid("Некорректный диапазон ответа видеосервера")
            val start = match.groupValues[1].toLongOrNull()
            val end = match.groupValues[2].toLongOrNull()
            val total = match.groupValues[3].toLongOrNull()
            if (start == null || end == null || total == null || start < 0L || end < start || total <= end) {
                return if (existing > 0L) DownloadResponseCheck.RestartFromZero
                else DownloadResponseCheck.Invalid("Некорректный диапазон ответа видеосервера")
            }
            if (start != existing) {
                return if (existing > 0L) DownloadResponseCheck.RestartFromZero
                else DownloadResponseCheck.Invalid("Сервер отдал смещённый фрагмент видео")
            }
            if (contentLength >= 0 && contentLength != end - start + 1) {
                return DownloadResponseCheck.Invalid("Размер фрагмента не совпадает с диапазоном")
            }
            DownloadResponseCheck.Valid(isPartial = existing > 0L, totalBytes = total, endExclusive = end + 1)
        }
        in 200..299 -> DownloadResponseCheck.Valid(isPartial = false, totalBytes = contentLength.coerceAtLeast(0L))
        else -> DownloadResponseCheck.Invalid("Сервер видео ответил $code")
    }
}

internal fun keepDownloadPart(paused: Boolean, replacementToken: Long?, oldToken: Long) =
    paused || (replacementToken != null && replacementToken != oldToken)

internal fun cleanupCancelledParts(dir: File, ids: Set<Long>, isClaimed: (Long) -> Boolean) {
    dir.listFiles()?.forEach { file ->
        val name = file.name
        if (!name.startsWith("ep_") || !(name.endsWith(".part") || name.endsWith(".ass") || name.endsWith(".vtt"))) return@forEach
        val id = name.substringAfter("ep_").substringBefore('_').substringBefore('.').toLongOrNull() ?: return@forEach
        if (id in ids && !isClaimed(id)) file.delete()
    }
}

private data class PendingDownload(
    val anime: AnimeStub,
    val episode: Episode,
    val pickKey: String?,
    val pickName: String?,
    val token: Long,
)

/**
 * Offline episode downloader and local library. Stores files in app-private external storage with `.nomedia`
 * so downloaded anime never pollutes the system gallery, and drives [DownloadService] while work is active.
 */
class DownloadManager(
    private val app: Application,
    private val a365: Anime365,
    private val prefs: Prefs,
    baseHttp: OkHttpClient,
    private val scope: CoroutineScope,
    private val networkKey: StateFlow<String> = MutableStateFlow(""),
) {
    private val dir: File by lazy {
        (app.getExternalFilesDir("downloads") ?: File(app.filesDir, "downloads")).apply {
            mkdirs()
            runCatching { File(this, ".nomedia").createNewFile() }
        }
    }
    private val indexFile: File by lazy { File(dir, "index.json") }
    private val queueFile: File by lazy { File(dir, "queue.json") }
    private val listSer = ListSerializer(DownloadedEpisode.serializer())
    private val indexMutex = Mutex()
    private val queueWriteMutex = Mutex()
    private val cleanupMutex = Mutex()
    private val queueVersion = AtomicLong()
    private val tokenGen = AtomicLong(0)
    private val activeTokens = ConcurrentHashMap<Long, Long>()

    // Dedicated client with generous read timeout and no total call timeout for multi-hundred-MB MP4 streams.
    private val http: OkHttpClient = baseHttp.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(DownloadsState())
    val state: StateFlow<DownloadsState> = _state

    private val queue = ArrayDeque<PendingDownload>()
    private val waitingWifi = LinkedHashMap<Long, PendingDownload>()
    private val requests = HashMap<Long, PendingDownload>()
    private val pausedBytes = HashMap<Long, Pair<Long, Long>>()
    private val pausedByUserIds = ConcurrentHashMap.newKeySet<Long>()
    @Volatile private var currentId: Long? = null
    @Volatile private var pauseForWifiId: Long? = null
    @Volatile private var wifiOnlyCached: Boolean = false
    @Volatile private var indexLoadFailed: Boolean = false
    @Volatile private var activeCall: Call? = null
    private var currentJob: Job? = null
    private var pumpJob: Job? = null

    private fun isOnWifi(): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun waitingStatus(req: PendingDownload) = DownloadStatus.WaitingWifi(
        req.episode.id, req.anime.id, req.anime.title, req.anime.poster, req.episode.number, req.episode.label,
    )

    private fun queuedStatus(req: PendingDownload) = DownloadStatus.Queued(
        req.episode.id, req.anime.id, req.anime.title, req.anime.poster, req.episode.number, req.episode.label,
    )

    private fun pausedStatus(req: PendingDownload, bytes: Long = 0L, totalBytes: Long = 0L) = DownloadStatus.Paused(
        req.episode.id, req.anime.id, req.anime.title, req.anime.poster, req.episode.number, req.episode.label,
        bytes = bytes, totalBytes = totalBytes,
    )

    private fun persistQueueAsync() {
        val version = queueVersion.incrementAndGet()
        val snap: List<QueuedDownloadDto> = synchronized(queue) {
            val activeMap = _state.value.active
            requests.values.map { req ->
                val st = activeMap[req.episode.id]
                val (b, t) = when (st) {
                    is DownloadStatus.Running -> st.bytes to st.totalBytes
                    is DownloadStatus.Paused -> st.bytes to st.totalBytes
                    else -> pausedBytes[req.episode.id] ?: (0L to 0L)
                }
                QueuedDownloadDto(
                    episodeId = req.episode.id,
                    animeId = req.anime.id,
                    animeTitle = req.anime.title,
                    animePoster = req.anime.poster,
                    episodeNumber = req.episode.number,
                    episodeLabel = req.episode.label,
                    pickKey = req.pickKey,
                    pickName = req.pickName,
                    bytes = b,
                    totalBytes = t,
                )
            }
        }
        scope.launch(Dispatchers.IO) {
            queueWriteMutex.withLock { if (queueVersion.get() == version) writeQueue(snap) }
        }
    }

    init {
        scope.launch(Dispatchers.IO) {
            indexMutex.withLock {
                val indexRead = readIndexSafe()
                val raw = indexRead.items
                val indexOk = indexRead.status != SnapshotReadStatus.Failed
                if (!indexOk) {
                    indexLoadFailed = true
                    runCatching {
                        val corrupt = File(dir, "index.json.corrupt")
                        if (indexFile.exists() && !corrupt.exists()) indexFile.copyTo(corrupt)
                    }
                    DebugLog.e("Downloads", "index.json failed to parse; keeping files untouched")
                }
                val loaded = raw.filter { File(dir, it.videoFile).exists() }
                val loadedIds = loaded.mapTo(HashSet()) { it.episodeId }

                val queueRead = readQueueSafe()
                val rawQueue = queueRead.items
                if (queueRead.status != SnapshotReadStatus.PrimaryOk && queueFile.exists()) {
                    runCatching {
                        val corrupt = File(dir, "queue.json.corrupt")
                        if (!corrupt.exists()) queueFile.copyTo(corrupt)
                    }
                    DebugLog.e("Downloads", "queue.json read status=${queueRead.status}; keeping .part files untouched")
                }
                val restoredDtos = rawQueue.filter { it.episodeId !in loadedIds }
                val restoredIds = restoredDtos.mapTo(HashSet()) { it.episodeId }
                val restoredActive = LinkedHashMap<Long, DownloadStatus>()
                synchronized(queue) {
                    for (dto in restoredDtos) {
                        if (dto.episodeId in requests) continue
                        val stub = AnimeStub(dto.animeId, dto.animeTitle, dto.animePoster)
                        val ep = Episode(
                            id = dto.episodeId,
                            episodeFull = dto.episodeLabel,
                            episodeInt = dto.episodeNumber.toDouble(),
                            seriesId = dto.animeId.toLongOrNull() ?: 0L,
                        )
                        val req = PendingDownload(stub, ep, dto.pickKey, dto.pickName, tokenGen.incrementAndGet())
                        requests[dto.episodeId] = req
                        pausedBytes[dto.episodeId] = dto.bytes to dto.totalBytes
                        restoredActive[dto.episodeId] = pausedStatus(req, dto.bytes, dto.totalBytes)
                    }
                }
                if (shouldCleanupOrphanParts(indexRead.status, queueRead.status)) {
                    val keepCurrent = currentId
                    // Only clean up orphaned .part files when both primary index and queue snapshots parsed intact (DL-04/D1).
                    dir.listFiles()?.filter { f ->
                        if (!f.name.endsWith(".part")) return@filter false
                        val epId = f.name.removePrefix("ep_").substringBefore('_').substringBefore('.').toLongOrNull()
                        // A recovered backup can lack recent tasks even after a later successful save.
                        // Keep resumable bytes until explicit cancellation or a verified completed download.
                        epId != keepCurrent && epId !in restoredIds && (f.length() == 0L || epId in loadedIds)
                    }?.forEach { runCatching { it.delete() } }
                }
                if (indexRead.status == SnapshotReadStatus.PrimaryOk && loaded.size != raw.size) writeIndex(loaded)
                if (queueRead.status == SnapshotReadStatus.PrimaryOk && restoredDtos.size != rawQueue.size) {
                    queueWriteMutex.withLock { writeQueue(restoredDtos) }
                }
                val existing = _state.value.items
                val merged = if (existing.isEmpty()) loaded else (existing + loaded).distinctBy { it.episodeId }
                _state.update { it.copy(items = merged, active = restoredActive + it.active, loaded = true) }
            }
        }
        // Automatically pause active/queued downloads on cellular when Wi-Fi-only is on, and resume on Wi-Fi.
        scope.launch {
            combine(networkKey, prefs.wifiOnlyDownloads) { _, wifiOnly -> wifiOnly }.collect { wifiOnly ->
                wifiOnlyCached = wifiOnly
                if (wifiOnly && !isOnWifi()) {
                    val moved = synchronized(queue) {
                        val list = queue.toList()
                        queue.clear()
                        list.forEach { waitingWifi[it.episode.id] = it }
                        list
                    }
                    if (moved.isNotEmpty()) {
                        _state.update { st ->
                            st.copy(active = st.active + moved.associate { it.episode.id to waitingStatus(it) })
                        }
                    }
                    val activeId = currentId
                    if (activeId != null) {
                        pauseForWifiId = activeId
                        activeCall?.cancel()
                    }
                } else {
                    val resume = synchronized(queue) {
                        val list = waitingWifi.values.toList()
                        waitingWifi.clear()
                        list.forEach { req ->
                            queue.removeAll { it.episode.id == req.episode.id }
                            queue.addLast(req)
                        }
                        list
                    }
                    if (resume.isNotEmpty()) {
                        _state.update { st ->
                            st.copy(active = st.active + resume.associate { it.episode.id to queuedStatus(it) })
                        }
                        startService()
                        pump()
                    }
                }
            }
        }
    }

    /** Returns the verified local file pair if [episodeId] is saved on disk, or null otherwise. */
    fun localFile(episodeId: Long): LocalEpisode? {
        val meta = _state.value.find(episodeId) ?: return null
        val video = File(dir, meta.videoFile).takeIf { it.exists() && it.length() > 0L } ?: return null
        val sub = meta.subFile?.let { File(dir, it) }?.takeIf { it.exists() && it.length() > 0L }
        return LocalEpisode(meta, video, sub)
    }

    /** Queues [episode] for download using the chosen studio (or preferred defaults) and current download quality. */
    fun enqueue(anime: AnimeStub, episode: Episode, pickKey: String?, pickName: String?) {
        val s = _state.value
        if (s.isDownloaded(episode.id)) return
        val existing = s.active[episode.id]
        if (existing is DownloadStatus.Queued || existing is DownloadStatus.Running || existing is DownloadStatus.WaitingWifi) return

        val token = tokenGen.incrementAndGet()
        val req = PendingDownload(anime, episode, pickKey, pickName, token)
        val waiting = synchronized(queue) {
            pausedByUserIds.remove(episode.id)
            activeTokens[episode.id] = token
            requests[episode.id] = req
            if (wifiOnlyCached && !isOnWifi()) {
                waitingWifi[episode.id] = req
                true
            } else {
                waitingWifi.remove(episode.id)
                queue.removeAll { it.episode.id == episode.id }
                queue.addLast(req)
                false
            }
        }
        if (waiting) {
            _state.update { st -> st.copy(active = st.active + (episode.id to waitingStatus(req))) }
            persistQueueAsync()
            return
        }
        _state.update { st -> st.copy(active = st.active + (episode.id to queuedStatus(req))) }
        persistQueueAsync()
        startService()
        pump()
    }

    fun pause(episodeId: Long) {
        val cur = _state.value.active[episodeId]
        if (cur is DownloadStatus.Paused || cur is DownloadStatus.Failed) return
        val req = synchronized(queue) {
            val found = requests[episodeId] ?: return
            queue.removeAll { it.episode.id == episodeId }
            waitingWifi.remove(episodeId)
            val (b, t) = (cur as? DownloadStatus.Running)?.let { it.bytes to it.totalBytes }
                ?: pausedBytes[episodeId] ?: (0L to 0L)
            pausedBytes[episodeId] = b to t
            pausedByUserIds.add(episodeId)
            activeTokens.remove(episodeId)
            Triple(found, b, t)
        }
        if (currentId == episodeId) {
            activeCall?.cancel()
            currentJob?.cancel()
        }
        _state.update { it.copy(active = it.active + (episodeId to pausedStatus(req.first, req.second, req.third))) }
        persistQueueAsync()
    }

    fun resume(episodeId: Long) {
        if (_state.value.isDownloaded(episodeId)) {
            cancel(episodeId)
            return
        }
        val (nextReq, waiting) = synchronized(queue) {
            val req = requests[episodeId] ?: return
            pausedByUserIds.remove(episodeId)
            val token = tokenGen.incrementAndGet()
            activeTokens[episodeId] = token
            val next = req.copy(token = token)
            requests[episodeId] = next
            queue.removeAll { it.episode.id == episodeId }
            waitingWifi.remove(episodeId)
            val waitWifi = wifiOnlyCached && !isOnWifi()
            if (waitWifi) waitingWifi[episodeId] = next else queue.addLast(next)
            next to waitWifi
        }
        val status = if (waiting) waitingStatus(nextReq) else queuedStatus(nextReq)
        _state.update { it.copy(active = it.active + (episodeId to status)) }
        persistQueueAsync()
        if (status is DownloadStatus.Queued) {
            startService()
            pump()
        }
    }

    fun pauseAll() {
        val ids = _state.value.active.filterValues {
            it is DownloadStatus.Running || it is DownloadStatus.Queued || it is DownloadStatus.WaitingWifi
        }.keys.toList()
        ids.forEach(::pause)
    }

    fun resumeAll() {
        val ids = _state.value.active.filterValues { it is DownloadStatus.Paused }.keys.toList()
        ids.forEach(::resume)
    }

    fun retry(episodeId: Long) {
        val req = synchronized(queue) { requests[episodeId] } ?: return
        enqueue(req.anime, req.episode, req.pickKey, req.pickName)
    }

    fun cancel(episodeId: Long) {
        synchronized(queue) {
            pausedByUserIds.remove(episodeId)
            activeTokens.remove(episodeId)
            if (pauseForWifiId == episodeId) pauseForWifiId = null
            queue.removeAll { it.episode.id == episodeId }
            waitingWifi.remove(episodeId)
            requests.remove(episodeId)
            pausedBytes.remove(episodeId)
        }
        if (currentId == episodeId) {
            activeCall?.cancel()
            currentJob?.cancel()
        }
        _state.update { it.copy(active = it.active - episodeId) }
        persistQueueAsync()
        cleanupCancelled(setOf(episodeId))
    }

    private fun cleanupCancelled(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val previous = currentJob?.takeIf { currentId in ids }
        scope.launch(Dispatchers.IO) {
            previous?.join()
            cleanupMutex.withLock {
                cleanupCancelledParts(dir, ids) { id ->
                    synchronized(queue) { id in requests || _state.value.isDownloaded(id) }
                }
            }
        }
    }

    fun cancelAll() {
        val ids = synchronized(queue) {
            val cancelled = requests.keys.toSet()
            pausedByUserIds.clear()
            activeTokens.clear()
            pauseForWifiId = null
            queue.clear(); waitingWifi.clear(); requests.clear(); pausedBytes.clear()
            cancelled
        }
        activeCall?.cancel()
        currentJob?.cancel()
        _state.update { it.copy(active = emptyMap()) }
        persistQueueAsync()
        cleanupCancelled(ids)
    }

    fun delete(episodeId: Long) {
        scope.launch(Dispatchers.IO) {
            indexMutex.withLock {
                val removed = _state.value.find(episodeId) ?: return@withLock
                runCatching { File(dir, removed.videoFile).delete() }
                removed.subFile?.let { runCatching { File(dir, it).delete() } }
                var snapshot: List<DownloadedEpisode> = emptyList()
                _state.update { st ->
                    snapshot = st.items.filterNot { d -> d.episodeId == episodeId }
                    st.copy(items = snapshot)
                }
                if (!indexLoadFailed) writeIndex(snapshot)
            }
        }
    }

    fun deleteAnime(animeId: String) {
        scope.launch(Dispatchers.IO) {
            indexMutex.withLock {
                val toRemove = _state.value.items.filter { it.animeId == animeId }
                if (toRemove.isEmpty()) return@withLock
                val removeIds = toRemove.mapTo(HashSet()) { it.episodeId }
                toRemove.forEach { d ->
                    runCatching { File(dir, d.videoFile).delete() }
                    d.subFile?.let { runCatching { File(dir, it).delete() } }
                }
                var snapshot: List<DownloadedEpisode> = emptyList()
                _state.update { st ->
                    snapshot = st.items.filterNot { d -> d.episodeId in removeIds }
                    st.copy(items = snapshot)
                }
                if (!indexLoadFailed) writeIndex(snapshot)
            }
        }
    }

    fun clearAll() {
        scope.launch(Dispatchers.IO) {
            indexMutex.withLock {
                val all = _state.value.items
                val removeIds = all.mapTo(HashSet()) { it.episodeId }
                all.forEach { d ->
                    runCatching { File(dir, d.videoFile).delete() }
                    d.subFile?.let { runCatching { File(dir, it).delete() } }
                }
                var snapshot: List<DownloadedEpisode> = emptyList()
                _state.update { st ->
                    snapshot = st.items.filterNot { d -> d.episodeId in removeIds }
                    st.copy(items = snapshot)
                }
                if (!indexLoadFailed) writeIndex(snapshot)
            }
        }
    }

    private fun startService() {
        val intent = Intent(app, DownloadService::class.java)
        runCatching {
            if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(intent) else app.startService(intent)
        }.onFailure { serviceStartFailed(it) }
    }

    internal fun serviceStartFailed(error: Throwable) {
        DebugLog.e("Downloads", "Foreground service unavailable", error)
        val message = "Не удалось запустить загрузку. Откройте приложение и повторите"
        val affected = synchronized(queue) {
            val pending = requests.values.filter { activeTokens[it.episode.id] == it.token && it.episode.id !in waitingWifi }
            queue.clear()
            pending.forEach { activeTokens.remove(it.episode.id, it.token) }
            pending.associate { req ->
                val ep = req.episode
                ep.id to DownloadStatus.Failed(ep.id, req.anime.id, req.anime.title, req.anime.poster, ep.number, ep.label, message)
            }
        }
        activeCall?.cancel()
        currentJob?.cancel()
        _state.update { it.copy(active = it.active + affected) }
        persistQueueAsync()
    }

    private fun pump() {
        if (pumpJob?.isActive == true) return
        pumpJob = scope.launch {
            while (true) {
                val req = synchronized(queue) { queue.removeFirstOrNull() } ?: break
                currentId = req.episode.id
                val job = launch(Dispatchers.IO) {
                    // A cleanup that already passed the ownership check must finish before we open the file.
                    val owned = cleanupMutex.withLock { activeTokens[req.episode.id] == req.token }
                    if (owned) runDownload(req)
                }
                currentJob = job
                job.join()
                currentId = null
                currentJob = null
            }
        }
    }

    private suspend fun runDownload(req: PendingDownload) {
        val ep = req.episode
        val videoName = "ep_${ep.id}.mp4"
        val videoPart = File(dir, "$videoName.part")
        val videoFinal = File(dir, videoName)
        var subName: String? = null
        var subFinal: File? = null

        fun setRunning(progress: Float, bytes: Long, total: Long) {
            _state.update { st ->
                if (activeTokens[ep.id] != req.token || ep.id !in st.active) st
                else st.copy(
                    active = st.active + (ep.id to DownloadStatus.Running(
                        ep.id, req.anime.id, req.anime.title, req.anime.poster, ep.number, ep.label,
                        progress, bytes, total,
                    ))
                )
            }
        }

        fun handleWifiPause(): Boolean {
            if (pauseForWifiId != ep.id) return false
            pauseForWifiId = null
            if (activeTokens[ep.id] != req.token) return false
            val cur = _state.value.active[ep.id]
            val (b, t) = (cur as? DownloadStatus.Running)?.let { it.bytes to it.totalBytes }
                ?: pausedBytes[ep.id] ?: (0L to 0L)
            synchronized(queue) { pausedBytes[ep.id] = b to t }
            if (!wifiOnlyCached || isOnWifi()) {
                synchronized(queue) {
                    queue.removeAll { it.episode.id == ep.id }
                    queue.addLast(req)
                }
                _state.update { st ->
                    if (ep.id !in st.active) st else st.copy(active = st.active + (ep.id to queuedStatus(req)))
                }
                persistQueueAsync()
                pump()
                return true
            }
            synchronized(queue) { waitingWifi[ep.id] = req }
            _state.update { st ->
                if (ep.id !in st.active) st else st.copy(active = st.active + (ep.id to waitingStatus(req)))
            }
            persistQueueAsync()
            return true
        }

        try {
            if (activeTokens[ep.id] != req.token) return
            if (prefs.wifiOnlyDownloads.first() && !isOnWifi()) {
                synchronized(queue) { waitingWifi[ep.id] = req }
                _state.update { st ->
                    if (activeTokens[ep.id] != req.token || ep.id !in st.active) st
                    else st.copy(active = st.active + (ep.id to waitingStatus(req)))
                }
                return
            }
            val prevPaused = synchronized(queue) { pausedBytes[ep.id] }
            if (prevPaused != null && prevPaused.first > 0L) {
                val p = if (prevPaused.second > 0L) (prevPaused.first.toFloat() / prevPaused.second).coerceIn(0f, 1f) else 0f
                setRunning(p, prevPaused.first, prevPaused.second)
            } else {
                setRunning(0f, 0L, 0L)
            }
            val dlQuality = prefs.downloadQuality.first().takeIf { it > 0 } ?: prefs.quality.first()
            val list = a365.episode(ep.id).translations.orEmpty()
            val kind = runCatching { TranslationKind.valueOf(prefs.preferredKind.first()) }.getOrDefault(TranslationKind.VoiceRu)
            val tr = Picker.choose(list, req.pickKey, kind, prefs.favouriteAuthors(), dlQuality)
                ?: throw ApiError("Для этой серии пока нет перевода")
            val embed = a365.embed(tr.id)
            val streams = embed.stream.filter { it.urls.isNotEmpty() }.sortedByDescending { it.height }
            if (streams.isEmpty()) throw ApiError("Anime 365 не отдал видео для скачивания")
            val chosenStream = streams.firstOrNull { it.height <= dlQuality } ?: streams.last()

            // Optional external ASS subtitles (with VTT fallback when provided).
            val subCandidates = listOfNotNull(
                embed.subtitlesUrl?.takeIf { it.isNotBlank() }?.let { it to "ass" },
                embed.subtitlesVttUrl?.takeIf { it.isNotBlank() }?.let { it to "vtt" },
            )
            if (subCandidates.isNotEmpty()) {
                var subErr: Throwable? = null
                for ((url, ext) in subCandidates) {
                    val text = runCatching { a365.subtitles(url) }.onFailure { subErr = it }.getOrNull()
                    if (!text.isNullOrBlank()) {
                        val name = "ep_${ep.id}.$ext"
                        val file = File(dir, name)
                        file.writeText(text)
                        subName = name
                        subFinal = file
                        break
                    }
                }
                if (subFinal == null && tr.kind.isSubs) {
                    throw (subErr as? ApiError ?: ApiError("Не удалось скачать субтитры"))
                }
            }

            if (dir.usableSpace < 120L shl 20) throw ApiError("Недостаточно свободного места на телефоне")

            val referer = a365.baseUrl() + "/"
            val urls = chosenStream.urls.distinct()
            val partKey = "${tr.id}_${chosenStream.height}"
            val scopedVideoPart = File(dir, "ep_${ep.id}_$partKey.mp4.part")
            if (videoPart.exists() && !scopedVideoPart.exists()) runCatching { videoPart.delete() }
            var lastErr: Throwable? = null
            var completed = false
            var reconnects = 0
            for (url in urls) {
                if (!currentCoroutineContext().isActive || ep.id in pausedByUserIds) throw CancellationException("user-pause")
                if (pauseForWifiId == ep.id || (wifiOnlyCached && !isOnWifi())) {
                    pauseForWifiId = ep.id
                    break
                }
                var restarted416 = false
                var rangeSteps = 0
                while (true) {
                    val existing = if (scopedVideoPart.exists()) scopedVideoPart.length() else 0L
                    val reqBuilder = Request.Builder()
                        .url(url)
                        .header("Referer", referer)
                        .header("User-Agent", a365.userAgent)
                    if (existing > 0L) reqBuilder.header("Range", "bytes=$existing-")
                    val call = http.newCall(reqBuilder.build())
                    activeCall = call
                    var needContinueRange = false
                    try {
                        call.execute().use { resp ->
                            if (resp.code == 416 && existing > 0L) {
                                // A paused finalization can return an already complete file to .part.
                                if (resp.header("Content-Range")?.trim() == "bytes */$existing") {
                                    completed = true
                                    return@use
                                }
                                runCatching { scopedVideoPart.delete() }
                                if (!restarted416) {
                                    restarted416 = true
                                    needContinueRange = true
                                    return@use
                                }
                                throw ApiError("Сервер сбросил позицию докачки")
                            }
                            val body = resp.body ?: throw ApiError("Пустой ответ видеосервера")
                            val check = validateDownloadResponse(
                                code = resp.code,
                                contentType = resp.header("Content-Type"),
                                contentRange = resp.header("Content-Range"),
                                contentLength = body.contentLength(),
                                existing = existing,
                            )
                            val valid = when (check) {
                                is DownloadResponseCheck.Invalid -> throw ApiError(check.reason)
                                DownloadResponseCheck.RestartFromZero -> {
                                    runCatching { scopedVideoPart.delete() }
                                    if (!restarted416) {
                                        restarted416 = true
                                        needContinueRange = true
                                        return@use
                                    }
                                    throw ApiError("Сервер сбросил позицию докачки")
                                }
                                is DownloadResponseCheck.Valid -> check
                            }
                            val isPartial = valid.isPartial
                            val total = valid.totalBytes
                            val remainingNeed = if (total > 0L) (total - if (isPartial) existing else 0L).coerceAtLeast(0L) else 0L
                            if (remainingNeed > 0L && dir.usableSpace < remainingNeed + (40L shl 20)) {
                                throw ApiError("Не хватает места: нужно ${formatBytes(remainingNeed)}")
                            }
                            var written = if (isPartial) existing else 0L
                            var lastEmit = 0L

                            body.byteStream().use { input ->
                                java.io.FileOutputStream(scopedVideoPart, isPartial).use { out ->
                                    val buf = ByteArray(64 * 1024)
                                    while (true) {
                                        if (!currentCoroutineContext().isActive || ep.id in pausedByUserIds) throw CancellationException("user-pause")
                                        if (pauseForWifiId == ep.id || (wifiOnlyCached && !isOnWifi())) {
                                            pauseForWifiId = ep.id
                                            throw CancellationException("wifi-pause")
                                        }
                                        val n = input.read(buf)
                                        if (n < 0) break
                                        if (!valid.accepts(written, n)) {
                                            out.channel.truncate(if (isPartial) existing else 0L)
                                            throw ApiError("Видеосервер передал лишние данные")
                                        }
                                        out.write(buf, 0, n)
                                        written += n
                                        val now = System.currentTimeMillis()
                                        if (now - lastEmit >= 350L) {
                                            lastEmit = now
                                            val p = if (total > 0L) (written.toFloat() / total).coerceIn(0f, 1f) else 0f
                                            setRunning(p, written, total)
                                        }
                                    }
                                    out.flush()
                                }
                            }
                            if (written <= 0L) {
                                runCatching { scopedVideoPart.delete() }
                                throw ApiError("Скачан пустой файл")
                            }
                            if (valid.endExclusive > 0 && written != valid.endExclusive) {
                                throw ApiError("Размер загруженного фрагмента не совпадает с ожидаемым")
                            }
                            if (total > 0L && written < total) {
                                if (resp.code == 206 && written > existing && rangeSteps < 32) {
                                    rangeSteps++
                                    needContinueRange = true
                                    return@use
                                }
                                throw ApiError("Загрузка оборвалась раньше времени")
                            }
                            completed = true
                        }
                        if (completed || !needContinueRange) break
                    } catch (e: CancellationException) {
                        if (ep.id in pausedByUserIds || pauseForWifiId == ep.id || (wifiOnlyCached && !isOnWifi())) {
                            lastErr = e
                            break
                        }
                        throw e
                    } catch (e: Throwable) {
                        if (ep.id in pausedByUserIds) {
                            lastErr = e
                            break
                        }
                        lastErr = e
                        if (pauseForWifiId == ep.id || (wifiOnlyCached && !isOnWifi())) {
                            pauseForWifiId = ep.id
                        } else if (e is java.io.IOException && reconnects < 2 &&
                            currentCoroutineContext().isActive && activeTokens[ep.id] == req.token
                        ) {
                            kotlinx.coroutines.delay(1000L shl reconnects++)
                            continue
                        }
                        break
                    } finally {
                        if (activeCall === call) activeCall = null
                    }
                }
                if (completed || pauseForWifiId == ep.id || ep.id in pausedByUserIds) break
            }
            if (ep.id in pausedByUserIds) throw CancellationException("user-pause")
            if (pauseForWifiId == ep.id) throw CancellationException("wifi-pause")
            if (!completed) throw (lastErr ?: ApiError("Не удалось скачать видео"))

            val subLang = if (tr.kind == TranslationKind.SubEn) "en" else if (tr.typeLang.isNotBlank()) tr.typeLang else "ru"
            indexMutex.withLock {
                val owned = synchronized(queue) {
                    activeTokens[ep.id] == req.token && ep.id !in pausedByUserIds
                }
                if (!owned) {
                    if (synchronized(queue) { activeTokens[ep.id] == null }) {
                        subFinal?.let { runCatching { it.delete() } }
                    }
                    return
                }

                val previousItems = _state.value.items
                val savedBase = DownloadedEpisode(
                    episodeId = ep.id,
                    animeId = req.anime.id,
                    animeTitle = req.anime.title,
                    animePoster = req.anime.poster,
                    episodeNumber = ep.number,
                    episodeLabel = ep.label,
                    translationId = tr.id,
                    translationKind = tr.kind.name,
                    studioKey = tr.pickKey,
                    studioName = tr.author,
                    subLang = subLang,
                    height = chosenStream.height,
                    videoFile = videoName,
                    subFile = subName,
                    sizeBytes = 0L,
                    downloadedAt = System.currentTimeMillis(),
                )
                var committedItems = previousItems
                commitDownloadedFile(
                    partFile = scopedVideoPart,
                    finalFile = videoFinal,
                    restorePartOnOwnershipLoss = {
                        synchronized(queue) {
                            keepDownloadPart(ep.id in pausedByUserIds, requests[ep.id]?.token, req.token)
                        }
                    },
                    writeIndex = { finalVideoBytes ->
                        val updated = listOf(savedBase.copy(sizeBytes = finalVideoBytes + (subFinal?.length() ?: 0L))) +
                            previousItems.filterNot { it.episodeId == ep.id }
                        committedItems = updated
                        writeIndex(updated)
                    },
                    rollbackIndex = {
                        writeIndex(previousItems).getOrThrow()
                    },
                    commitOwnership = {
                        synchronized(queue) {
                            val currentOwned = activeTokens[ep.id] == req.token && ep.id !in pausedByUserIds
                            if (currentOwned) {
                                if (requests[ep.id]?.token == req.token) {
                                    requests.remove(ep.id)
                                    pausedBytes.remove(ep.id)
                                }
                                activeTokens.remove(ep.id, req.token)
                                _state.update { st -> st.copy(items = committedItems, active = st.active - ep.id) }
                            }
                            currentOwned
                        }
                    },
                ).getOrThrow()
            }
            persistQueueAsync()
        } catch (_: OwnershipLostException) {
            if (synchronized(queue) { activeTokens[ep.id] == null }) {
                subFinal?.let { runCatching { it.delete() } }
            }
            return
        } catch (e: CancellationException) {
            if (synchronized(queue) { pausedByUserIds.remove(ep.id) }) return
            if (handleWifiPause()) return
            val (stillCurrent, noReplacement) = synchronized(queue) {
                val removed = activeTokens.remove(ep.id, req.token)
                removed to (removed || requests[ep.id] == null)
            }
            if (noReplacement) {
                dir.listFiles { _, name -> name.startsWith("ep_${ep.id}_") && name.endsWith(".mp4.part") }?.forEach { runCatching { it.delete() } }
                runCatching { videoPart.delete() }
                subFinal?.let { runCatching { it.delete() } }
            }
            if (stillCurrent) _state.update { st -> st.copy(active = st.active - ep.id) }
            persistQueueAsync()
            throw e
        } catch (e: Throwable) {
            if (synchronized(queue) { pausedByUserIds.remove(ep.id) }) return
            if (handleWifiPause()) return
            val (stillCurrent, noReplacement) = synchronized(queue) {
                val removed = activeTokens.remove(ep.id, req.token)
                removed to (removed || activeTokens[ep.id] == null)
            }
            if (noReplacement) {
                dir.listFiles { f -> f.name.startsWith("ep_${ep.id}_") && f.name.endsWith(".mp4.part") && f.length() == 0L }
                    ?.forEach { runCatching { it.delete() } }
                subFinal?.let { runCatching { it.delete() } }
            }
            if (stillCurrent) {
                DebugLog.e("Downloads", "Download failed (ep=${ep.id})", e)
                _state.update { st ->
                    if (ep.id !in st.active) st
                    else st.copy(
                        active = st.active + (ep.id to DownloadStatus.Failed(
                            ep.id, req.anime.id, req.anime.title, req.anime.poster, ep.number, ep.label, e.userMessage(),
                        ))
                    )
                }
                persistQueueAsync()
            }
        }
    }

    private fun readIndexSafe(): SnapshotRead<DownloadedEpisode> =
        readSnapshot(indexFile, File(dir, "${indexFile.name}.bak")) { AppJson.decodeFromString(listSer, it) }

    private fun writeIndex(items: List<DownloadedEpisode>): Result<Unit> {
        if (indexLoadFailed) return Result.failure(IllegalStateException("Индекс загрузок повреждён"))
        return writeDownloadSnapshot(indexFile, AppJson.encodeToString(listSer, items)) { raw ->
            runCatching { AppJson.decodeFromString(listSer, raw) }.isSuccess
        }
    }

    private fun readQueueSafe(): SnapshotRead<QueuedDownloadDto> =
        readQueueSnapshot(queueFile, File(dir, "${queueFile.name}.bak"))

    private fun writeQueue(items: List<QueuedDownloadDto>): Result<Unit> =
        writeDownloadSnapshot(queueFile, encodeDownloadQueue(items)) { decodeDownloadQueueStrict(it).isSuccess }
}

internal class OwnershipLostException : Exception("Download task lost ownership before commit")

/**
 * Atomically promotes [partFile] to [finalFile], persists the download index via [writeIndex],
 * and finalizes task ownership via [commitOwnership] (executed under the queue lock).
 *
 * Rolls back both [finalFile] (restoring any prior file backup or returning the part file) and
 * the download index whenever [writeIndex] fails or task ownership was lost concurrently (DL-03 / DL-04).
 */
internal fun commitDownloadedFile(
    partFile: File,
    finalFile: File,
    restorePartOnOwnershipLoss: () -> Boolean,
    writeIndex: (Long) -> Result<Unit>,
    rollbackIndex: () -> Unit,
    commitOwnership: () -> Boolean,
): Result<Long> {
    val backupFile = File(finalFile.parentFile, "${finalFile.name}.${System.nanoTime()}.bak")
    var backedUp = false
    var installedFinal = false

    fun restoreFinalFile(restorePart: Boolean) {
        if (installedFinal) {
            if (restorePart && !partFile.exists()) {
                if (!finalFile.renameTo(partFile)) {
                    finalFile.copyTo(partFile, overwrite = true)
                    finalFile.delete()
                }
            } else {
                runCatching { finalFile.delete() }
            }
        }
        if (backedUp && backupFile.exists()) {
            if (!backupFile.renameTo(finalFile)) {
                backupFile.copyTo(finalFile, overwrite = true)
                backupFile.delete()
            }
        }
    }

    return runCatching {
        if (finalFile.exists()) {
            if (!finalFile.renameTo(backupFile)) {
                finalFile.copyTo(backupFile, overwrite = true)
                finalFile.delete()
            }
            backedUp = true
        }
        if (!partFile.renameTo(finalFile)) {
            try {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            } catch (e: Throwable) {
                runCatching { finalFile.delete() }
                restoreFinalFile(restorePart = false)
                throw e
            }
        }
        installedFinal = true
        val finalSize = finalFile.length()

        writeIndex(finalSize).onFailure { err ->
            restoreFinalFile(restorePart = true)
            throw err
        }

        if (!commitOwnership()) {
            try {
                rollbackIndex()
            } finally {
                restoreFinalFile(restorePart = restorePartOnOwnershipLoss())
            }
            throw OwnershipLostException()
        }

        if (backedUp) runCatching { backupFile.delete() }
        finalSize
    }
}
