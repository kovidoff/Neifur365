package app.neifur.seasonal

import android.content.Context
import app.neifur.core.AppJson
import app.neifur.core.runCatchingCancellable
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.shikimori.ShikimoriApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
data class WrappedTitleMeta(
    val malId: Long,
    /** Real episode duration in minutes from Shikimori; null when Shikimori leaves duration unset. */
    val durationMin: Int? = null,
    val studios: List<String> = emptyList(),
    val origin: String? = null,
    val franchise: String? = null,
    val cachedAt: Long = 0L,
)

@Serializable
private data class WrappedMetaSnapshot(
    val entries: Map<Long, WrappedTitleMeta> = emptyMap(),
)

data class WrappedLoadProgress(
    val fraction: Float,
    val stage: String,
    val checked: Int = 0,
    val total: Int = 0,
)

private const val WRAPPED_META_TTL_MS = 30L * 86_400_000L
private const val WRAPPED_MISSING_TTL_MS = 86_400_000L
private const val WRAPPED_LOAD_TIMEOUT_MS = 12_000L
private const val WRAPPED_MAX_BATCHES = 4
private const val WRAPPED_BATCH_SIZE = 50

private fun WrappedTitleMeta.hasPayload(): Boolean =
    durationMin != null || studios.isNotEmpty() || origin != null || franchise != null

private fun WrappedTitleMeta.isFresh(now: Long): Boolean {
    val ttl = if (hasPayload()) WRAPPED_META_TTL_MS else WRAPPED_MISSING_TTL_MS
    return (now - cachedAt) <= ttl
}

internal object WrappedMetaCache {
    private val fileLock = Mutex()

    private fun cacheFile(ctx: Context): File =
        File(File(ctx.applicationContext.filesDir, "offline_cache").apply { mkdirs() }, "wrapped_shiki_meta.json")

    private fun readUnsafe(ctx: Context): Map<Long, WrappedTitleMeta> {
        val f = cacheFile(ctx)
        if (!f.exists()) return emptyMap()
        return runCatching { AppJson.decodeFromString(WrappedMetaSnapshot.serializer(), f.readText()).entries }
            .getOrDefault(emptyMap())
    }

    private fun writeUnsafe(ctx: Context, entries: Map<Long, WrappedTitleMeta>) {
        val target = cacheFile(ctx)
        val payload = AppJson.encodeToString(WrappedMetaSnapshot.serializer(), WrappedMetaSnapshot(entries))
        val tmp = File(target.parentFile, "${target.name}.${System.nanoTime()}.tmp")
        tmp.writeText(payload)
        if (!tmp.renameTo(target)) {
            target.writeText(payload)
            tmp.delete()
        }
    }

    suspend fun read(ctx: Context): Map<Long, WrappedTitleMeta> = withContext(Dispatchers.IO) {
        fileLock.withLock { readUnsafe(ctx) }
    }

    suspend fun mergeAndWrite(
        ctx: Context,
        updates: Map<Long, WrappedTitleMeta>,
        now: Long = System.currentTimeMillis(),
    ) = withContext(Dispatchers.IO) {
        runCatching {
            fileLock.withLock {
                val merged = buildMap {
                    readUnsafe(ctx).forEach { (id, meta) ->
                        if (meta.isFresh(now)) put(id, meta)
                    }
                    putAll(updates)
                }
                writeUnsafe(ctx, merged)
            }
        }
    }
}

internal fun selectWrappedMetaCandidates(
    titles: Collection<ListedTitle>,
    cached: Map<Long, WrappedTitleMeta>,
    now: Long,
    targetYear: Int,
    maxCount: Int = WRAPPED_MAX_BATCHES * WRAPPED_BATCH_SIZE,
): List<Long> = titles
    .asSequence()
    .filter { it.entry.watched > 0 || it.status == ListStatus.Completed || it.status == ListStatus.Watching }
    .sortedWith(
        compareByDescending<ListedTitle> { if (isListedInTargetYear(it, targetYear)) 1 else 0 }
            .thenByDescending { it.entry.watched }
    )
    .mapNotNull { it.series?.myAnimeListId?.takeIf { id -> id > 0L } }
    .distinct()
    .filter { id ->
        val hit = cached[id]
        hit == null || !hit.isFresh(now)
    }
    .take(maxCount)
    .toList()

/**
 * Fetches lightweight Shikimori metadata (duration, studios, origin, franchise) in batches of 50 with disk cache
 * so Wrapped gets minute-accurate watch times and studio stats without risking rate limits.
 */
suspend fun loadWrappedMetadata(
    ctx: Context,
    shiki: ShikimoriApi,
    titles: Map<Long, ListedTitle>,
    targetYear: Int = wrappedTargetYear(),
    onProgress: (WrappedLoadProgress) -> Unit = {},
): Map<Long, WrappedTitleMeta> {
    val now = System.currentTimeMillis()
    val cached = WrappedMetaCache.read(ctx).toMutableMap()
    val missing = selectWrappedMetaCandidates(titles.values, cached, now, targetYear)

    if (missing.isEmpty()) {
        onProgress(WrappedLoadProgress(1f, "Готово", 0, 0))
        return cached
    }

    val chunks = missing.chunked(WRAPPED_BATCH_SIZE)
    val updates = LinkedHashMap<Long, WrappedTitleMeta>()
    var done = 0
    try {
        withTimeoutOrNull(WRAPPED_LOAD_TIMEOUT_MS) {
            chunks.forEachIndexed { idx, chunk ->
                onProgress(
                    WrappedLoadProgress(
                        fraction = 0.25f + 0.65f * (idx.toFloat() / chunks.size.coerceAtLeast(1)),
                        stage = "Уточняем хронометраж и\u00A0студии…",
                        checked = done,
                        total = missing.size,
                    )
                )
                val fetched = runCatchingCancellable { shiki.wrappedBatch(chunk) }.getOrNull()
                if (fetched != null) {
                    val byId = fetched.associateBy { it.id.toLongOrNull() }
                    chunk.forEach { malId ->
                        val a = byId[malId] ?: return@forEach
                        val meta = WrappedTitleMeta(
                            malId = malId,
                            durationMin = a.duration?.takeIf { it > 0 },
                            studios = a.studios.mapNotNull { it.name.trim().takeIf(String::isNotEmpty) }.distinct(),
                            origin = a.origin?.trim()?.takeIf { it.isNotEmpty() },
                            franchise = a.franchise?.trim()?.takeIf { it.isNotEmpty() },
                            cachedAt = now,
                        )
                        updates[malId] = meta
                        cached[malId] = meta
                    }
                    done += chunk.size
                }
            }
        }
    } finally {
        if (updates.isNotEmpty()) {
            withContext(NonCancellable) {
                WrappedMetaCache.mergeAndWrite(ctx, updates, now)
            }
        }
    }

    onProgress(WrappedLoadProgress(0.95f, "Собираем твои карточки…", done, missing.size))
    return cached
}
