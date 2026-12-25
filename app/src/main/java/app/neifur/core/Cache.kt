package app.neifur.core

import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

/** Runs [block], rethrowing [CancellationException] so structured concurrency is never broken. */
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (c: CancellationException) {
    throw c
} catch (t: Throwable) {
    Result.failure(t)
}

/**
 * Thread-safe bounded LRU cache with TTL expiration and per-key in-flight request coalescing.
 * When multiple coroutines ask for the same uncached key concurrently, only one executes [fetch]
 * while the rest wait and reuse its result; if the active fetcher is cancelled, its lock releases
 * cleanly so the next waiter proceeds.
 */
class CoalescedCache<K : Any, V>(
    private val maxSize: Int,
    private val ttlMs: Long,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private data class Entry<V>(val atMs: Long, val value: V)

    class Hit<out V>(val value: V)

    private val map = object : LinkedHashMap<K, Entry<V>>(maxSize.coerceAtLeast(16), 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Entry<V>>?): Boolean = size > maxSize
    }
    private val locks = ConcurrentHashMap<K, Mutex>()
    private var clearGen = 0L

    fun peekEntry(key: K): Hit<V>? {
        val now = clock()
        synchronized(map) {
            val e = map[key] ?: return null
            if (now - e.atMs >= ttlMs) {
                map.remove(key)
                return null
            }
            return Hit(e.value)
        }
    }

    fun peek(key: K): V? = peekEntry(key)?.value

    fun put(key: K, value: V) {
        val now = clock()
        synchronized(map) {
            map[key] = Entry(now, value)
        }
    }

    fun invalidate(key: K) {
        synchronized(map) { map.remove(key) }
    }

    fun clear() {
        synchronized(map) {
            clearGen++
            map.clear()
        }
    }

    suspend fun getOrFetch(key: K, force: Boolean = false, fetch: suspend () -> V): V {
        val gen = synchronized(map) { clearGen }
        if (!force) peekEntry(key)?.let { return it.value }
        if (locks.size > 256) {
            locks.entries.removeAll { !it.value.isLocked }
        }
        val lock = locks.getOrPut(key) { Mutex() }
        return lock.withLock {
            if (!force) peekEntry(key)?.let { return@withLock it.value }
            val value = fetch()
            synchronized(map) {
                if (clearGen == gen) map[key] = Entry(clock(), value)
            }
            value
        }
    }
}

private val A365_POSTER_DOMAINS = listOf(
    "anime365.ru",
    "smotret-anime.app",
    "smotret-anime.co",
    "smotretanime.co",
    "smotret-anime.com",
    "smotret-anime.org",
    "smotret-anime.ru",
)

/** Strips mirror host from Anime 365 poster URLs so switching mirrors preserves Coil's disk cache. */
fun normalizePosterDiskKey(url: String): String {
    val uri = try {
        URI(url)
    } catch (_: Throwable) {
        return url
    }
    val host = uri.host?.lowercase() ?: return url
    val isA365 = A365_POSTER_DOMAINS.any { d -> host == d || host.endsWith(".$d") }
    if (!isA365) return url
    val path = uri.rawPath.orEmpty()
    val query = uri.rawQuery?.takeIf { it.isNotEmpty() }?.let { "?$it" }.orEmpty()
    return "a365:$path$query"
}

/** True on Xiaomi / Redmi / POCO devices where HyperOS can misplace the portrait gesture bar after landscape video. */
fun isXiaomiDevice(): Boolean {
    val maker = Build.MANUFACTURER.orEmpty()
    val brand = Build.BRAND.orEmpty()
    return maker.equals("xiaomi", ignoreCase = true) ||
        brand.equals("xiaomi", ignoreCase = true) ||
        brand.equals("redmi", ignoreCase = true) ||
        brand.equals("poco", ignoreCase = true)
}
