package app.neifur.data.a365

import app.neifur.core.runCatchingCancellable
import app.neifur.core.userMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** A title in the viewer's lists, with what the list screen needs to show about it. */
@Serializable
data class ListedTitle(
    val entry: ListEntry,
    val series: Series?,
    /** Episodes out so far, for airing titles (null when not known yet or not airing). */
    val aired: Int? = null,
) {
    val status: ListStatus? get() = entry.status
    val airing: Boolean get() = series?.airing == true
    /** The full count: the site's, or the catalog's when the site writes "?". */
    val total: Int? get() = entry.total ?: series?.numberOfEpisodes?.takeIf { it > 0 }
    /** New episodes out that the viewer hasn't marked yet (airing titles). */
    val behind: Int get() = ((aired ?: 0) - entry.watched).coerceAtLeast(0)
}

/** Ways to order a list in the Library tab. */
enum class ListSort(val label: String, val chip: String) {
    Default("По умолчанию", "Обычная"),
    NewEpisodes("Сначала новые серии", "Новые"),
    Score("По оценке", "Оценка"),
    Year("По году (сначала новые)", "Год"),
    Title("По названию (А–Я)", "А–Я"),
    Progress("По просмотренным сериям", "Серии"),
}

data class ListsState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val titles: Map<Long, ListedTitle> = emptyMap(),
    val updatedAt: Long = 0,
    val queueError: String? = null,
) {
    fun of(status: ListStatus): List<ListedTitle> = titles.values.filter { it.status == status }

    /**
     * "Смотрю" the way people use it: what they watched last on this phone on top, then titles with new
     * episodes out, then the ones still airing. The site hands the list out alphabetically, which stays as the
     * tie-break, so a long list doesn't reshuffle itself on every refresh.
     */
    fun watching(history: List<app.neifur.data.WatchEntry>): List<ListedTitle> {
        val last = HashMap<Long, Long>()
        history.forEach { e -> e.animeId.toLongOrNull()?.let { id -> if (e.updatedAt > (last[id] ?: 0)) last[id] = e.updatedAt } }
        return of(ListStatus.Watching).sortedWith(
            compareByDescending<ListedTitle> { last[it.entry.seriesId] ?: 0L }
                .thenByDescending { it.behind > 0 }
                .thenByDescending { it.airing }
                .thenByDescending { it.entry.updatedAt.orEmpty() }
        )
    }

    fun matches(t: ListedTitle, query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        val s = t.series
        return t.entry.title.contains(q, ignoreCase = true) ||
            s?.title?.contains(q, ignoreCase = true) == true ||
            s?.titles?.romaji?.contains(q, ignoreCase = true) == true ||
            s?.titles?.en?.contains(q, ignoreCase = true) == true
    }

    /** Titles of [status], filtered by [query] and ordered according to [sort]. */
    fun display(
        status: ListStatus,
        history: List<app.neifur.data.WatchEntry>,
        query: String = "",
        sort: ListSort = ListSort.Default,
    ): List<ListedTitle> {
        val base = if (status == ListStatus.Watching) watching(history) else of(status)
        val filtered = if (query.isBlank()) base else base.filter { matches(it, query) }
        return when (sort) {
            ListSort.Default -> filtered
            ListSort.NewEpisodes -> filtered.sortedWith(
                compareByDescending<ListedTitle> { it.behind > 0 }
                    .thenByDescending { it.behind }
                    .thenByDescending { it.airing }
            )
            ListSort.Score -> filtered.sortedWith(
                compareByDescending<ListedTitle> { it.entry.score ?: 0 }
                    .thenByDescending { it.series?.score ?: 0.0 }
            )
            ListSort.Year -> filtered.sortedByDescending { it.series?.year ?: 0 }
            ListSort.Title -> filtered.sortedBy { (it.series?.title ?: it.entry.title).lowercase() }
            ListSort.Progress -> filtered.sortedWith(
                compareByDescending<ListedTitle> { it.entry.watched }
                    .thenByDescending { it.behind }
            )
        }
    }

    /** Other tabs that contain matches for [query], so an empty tab can offer a one-tap jump. */
    fun matchesInOtherTabs(current: ListStatus, query: String): List<Pair<ListStatus, Int>> {
        if (query.isBlank()) return emptyList()
        return ListStatus.entries.filter { it != current }.mapNotNull { s ->
            val n = of(s).count { matches(it, query) }
            if (n > 0) s to n else null
        }
    }

    fun count(status: ListStatus): Int = titles.values.count { it.status == status }
}

/**
 * The viewer's Anime 365 lists, shared by every screen: the list tab, the title page's bookmark, the player.
 * Changes show everywhere at once (applied locally first) and are sent to the site; a failed send puts the old
 * entry back.
 */
class Lists(
    private val api: Anime365,
    private val account: Account,
    private val scope: CoroutineScope,
    private val offlineCache: app.neifur.data.OfflineCache? = null,
) {
    private val _state = MutableStateFlow(ListsState())
    val state: StateFlow<ListsState> = _state
    private val _watchNext = MutableStateFlow<List<WatchNextItem>>(emptyList())
    val watchNext: StateFlow<List<WatchNextItem>> = _watchNext
    private var cardsJob: Job? = null
    private var countAfterRefresh = false
    private var job: Job? = null
    private var airedJob: Job? = null
    private var watchNextJob: Job? = null
    private var persistJob: Job? = null
    private var loadedUserId: Long? = null
    @Volatile private var airedCountedAt: Long = 0L
    private val gate = Semaphore(3)
    private val mutationGen = AtomicLong(0L)
    private val mutatedAtGen = ConcurrentHashMap<Long, Long>()
    private val pendingMutations = ConcurrentHashMap<Long, Int>()
    private val seriesLocks = ConcurrentHashMap<Long, Mutex>()

    private fun lockFor(seriesId: Long): Mutex = seriesLocks.getOrPut(seriesId) { Mutex() }
    private fun adjustPending(seriesId: Long, delta: Int) {
        pendingMutations.compute(seriesId) { _, cur ->
            val next = (cur ?: 0) + delta
            if (next <= 0) null else next
        }
    }
    private fun isStillOwner(ownerId: Long, startGen: Long): Boolean =
        account.profile?.id == ownerId && account.generation == startGen

    init {
        scope.launch {
            account.state.collect { s ->
                when (s) {
                    is AccountState.SignedIn -> {
                        val sameUser = loadedUserId == s.profile.id
                        if (!sameUser) {
                            loadedUserId = s.profile.id
                            job?.cancel()
                            cardsJob?.cancel()
                            airedJob?.cancel()
                            watchNextJob?.cancel()
                            persistJob?.cancel()
                            airedCountedAt = 0L
                            mutatedAtGen.clear()
                            pendingMutations.clear()
                            _state.value = ListsState()
                            _watchNext.value = emptyList()
                        }
                        if (_state.value.titles.isEmpty()) {
                            offlineCache?.readLists(s.profile.id)?.let { cached ->
                                _state.value = ListsState(
                                    loaded = true,
                                    titles = cached.titles.associateBy { it.entry.seriesId },
                                    updatedAt = cached.updatedAt,
                                )
                            }
                            offlineCache?.readWatchNext(s.profile.id)?.let { cached ->
                                _watchNext.value = cached.items
                            }
                        }
                        val fresh = System.currentTimeMillis() - _state.value.updatedAt < 10_000L
                        if (!(sameUser && (job?.isActive == true || fresh))) {
                            refresh()
                        }
                    }
                    AccountState.SignedOut -> {
                        loadedUserId = null
                        job?.cancel()
                        cardsJob?.cancel()
                        airedJob?.cancel()
                        watchNextJob?.cancel()
                        persistJob?.cancel()
                        airedCountedAt = 0L
                        mutatedAtGen.clear()
                        pendingMutations.clear()
                        _state.value = ListsState()
                        _watchNext.value = emptyList()
                    }
                    AccountState.Unknown -> {}
                }
            }
        }
    }

    private fun persistSnapshot() {
        val userId = account.profile?.id ?: return
        val startGen = account.generation
        if (!_state.value.loaded) return
        persistJob?.cancel()
        persistJob = scope.launch {
            delay(350)
            val cur = _state.value
            if (cur.loaded && isStillOwner(userId, startGen)) offlineCache?.writeLists(userId, cur.titles, cur.updatedAt)
        }
    }

    private fun persistWatchNext(userId: Long, items: List<WatchNextItem>, now: Long) {
        scope.launch { offlineCache?.writeWatchNext(userId, items, now) }
    }

    /** Status and queue refreshes share a pull. Poster hydration never holds either one up. */
    fun refresh(countAiredNow: Boolean = false) {
        val user = account.profile ?: return
        val ownerGen = account.generation
        if (job?.isActive == true && loadedUserId == user.id) {
            countAfterRefresh = countAfterRefresh || countAiredNow
            return
        }
        countAfterRefresh = countAiredNow
        airedJob?.cancel()
        _state.update { it.copy(loading = true, error = null, queueError = null) }
        val startGen = mutationGen.get()
        val next = refreshWatchNext()
        job = scope.launch {
            runCatchingCancellable { api.allLists() }.onSuccess { entries ->
                if (!isStillOwner(user.id, ownerGen)) return@launch
                val known = _state.value.titles
                val fetched = entries.associate { e ->
                    val old = known[e.seriesId]
                    val card = old?.series ?: api.peekSeries(e.seriesId)?.copy(episodes = null, descriptions = null)
                    e.seriesId to ListedTitle(e, card, old?.aired)
                }
                val merged = mergeRefreshedLists(
                    fetched, known, startGen, mutationGen.get(), mutatedAtGen, pendingMutations.keys,
                )
                _state.update { it.copy(loaded = true, titles = merged, updatedAt = System.currentTimeMillis()) }
                persistSnapshot()
                hydrateCards(user.id, ownerGen)
            }.onFailure { error ->
                if (isStillOwner(user.id, ownerGen)) _state.update { it.copy(error = error.userMessage()) }
            }
            next?.join()
            if (!isStillOwner(user.id, ownerGen)) return@launch
            _state.update { it.copy(loading = false) }
            airedCountedAt = 0L
            if (countAfterRefresh) ensureAiredCounts()
        }
    }

    private fun hydrateCards(ownerId: Long, ownerGen: Long) {
        if (cardsJob?.isActive == true) return
        cardsJob = scope.launch {
            val tried = hashSetOf<Long>()
            while (isStillOwner(ownerId, ownerGen)) {
                val ids = missingCardIds(_state.value.titles).filterNot { it in tried }.take(120)
                if (ids.isEmpty()) break
                tried.addAll(ids)
                val cards = api.cards(ids)
                if (!isStillOwner(ownerId, ownerGen)) break
                _state.update { state ->
                    val updated = LinkedHashMap(state.titles)
                    cards.forEach { card ->
                        val title = updated[card.id] ?: return@forEach
                        if (title.series == null) updated[card.id] = title.copy(series = card)
                    }
                    state.copy(titles = updated)
                }
                persistSnapshot()
            }
        }
    }

    /** Refreshes when the lists are older than [maxAgeMs] (opening the tab doesn't hit the site every time). */
    fun refreshIfStale(maxAgeMs: Long = 120_000) {
        val s = _state.value
        if (!s.loading && System.currentTimeMillis() - s.updatedAt > maxAgeMs) refresh()
    }

    /** Lazily counts aired episodes for airing Watching & Planned titles (used by Library "+N серий" badges). */
    fun ensureAiredCounts(force: Boolean = false) {
        if (account.profile == null || !_state.value.loaded) return
        if (!force && airedJob?.isActive == true) return
        val cur = _state.value.titles.values
        val stale = force || System.currentTimeMillis() - airedCountedAt > 120_000L ||
            cur.any { it.airing && it.status == ListStatus.Watching && it.aired == null }
        if (!stale) return
        airedJob?.cancel()
        airedJob = scope.launch { runAiredCounts() }
    }

    private suspend fun runAiredCounts() {
        val list = _state.value.titles.values
        // Count aired episodes for "Смотрю" first so huge "Запланировано" lists never delay fresh badges.
        countAired(list.filter { it.airing && it.status == ListStatus.Watching })
        countAired(list.filter { it.airing && it.status == ListStatus.Planned })
        airedCountedAt = System.currentTimeMillis()
        persistSnapshot()
    }

    private fun refreshWatchNext(): Job? {
        val userId = account.profile?.id ?: return null
        val gen = account.generation
        watchNextJob?.cancel()
        return scope.launch {
            runCatchingCancellable { api.watchNext(limit = WATCH_NEXT_PAGE) }.onSuccess { next ->
                if (!isStillOwner(userId, gen)) return@launch
                _watchNext.value = next
                _state.update { it.copy(queueError = null) }
                persistWatchNext(userId, next, System.currentTimeMillis())
            }.onFailure { error ->
                if (isStillOwner(userId, gen)) _state.update { it.copy(queueError = error.userMessage()) }
            }
        }.also { watchNextJob = it }
    }

    private suspend fun countAired(list: List<ListedTitle>) {
        if (list.isEmpty()) return
        val results = ConcurrentHashMap<Long, Int>()
        list.chunked(6).forEach { chunk ->
            coroutineScope {
                chunk.map { t ->
                    async {
                        gate.withPermit {
                            runCatchingCancellable { api.airedEpisodeCount(t.entry.seriesId) }.getOrNull()
                        }?.let { n -> results[t.entry.seriesId] = n }
                    }
                }.awaitAll()
            }
            if (results.isNotEmpty()) {
                val batch = HashMap(results)
                results.clear()
                _state.update { s ->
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

    fun get(seriesId: Long): ListedTitle? = _state.value.titles[seriesId]

    /**
     * Puts a title in a list (or out of all of them with [status] null), with [watched] episodes and [score].
     * [series] fills the card when the title wasn't listed before.
     */
    suspend fun set(
        seriesId: Long,
        status: ListStatus?,
        watched: Int,
        score: Int?,
        series: Series? = null,
        title: String = "",
        comment: String? = null,
    ): Result<Unit> {
        val ownerId = account.profile?.id ?: return Result.failure(IllegalStateException("signed out"))
        val startGen = account.generation
        return scope.async {
            lockFor(seriesId).withLock {
                setLocked(seriesId, status, watched, score, series, title, comment, ownerId, startGen)
            }
        }.await()
    }

    private suspend fun setLocked(
        seriesId: Long,
        status: ListStatus?,
        watched: Int,
        score: Int?,
        series: Series? = null,
        title: String = "",
        comment: String? = null,
        ownerId: Long = account.profile?.id ?: 0L,
        startGen: Long = account.generation,
    ): Result<Unit> {
        if (ownerId == 0L || !isStillOwner(ownerId, startGen)) {
            return Result.failure(IllegalStateException("account changed"))
        }
        val before = _state.value.titles[seriesId]
        val prevComment = before?.entry?.comment.orEmpty()
        val nextComment = comment?.trim() ?: prevComment
        val sendComment = if (comment != null && nextComment != prevComment) nextComment else null
        val gen = mutationGen.incrementAndGet()
        mutatedAtGen[seriesId] = gen
        adjustPending(seriesId, +1)
        _state.update { s ->
            val titles = if (status == null) s.titles - seriesId else {
                val prev = s.titles[seriesId]
                val entry = (prev?.entry ?: ListEntry(seriesId, series?.title ?: title, 0, series?.numberOfEpisodes?.takeIf { it > 0 }, null))
                    .copy(status = status, watched = watched, score = score, comment = nextComment)
                s.titles + (seriesId to ListedTitle(entry, prev?.series ?: series, prev?.aired))
            }
            s.copy(titles = titles)
        }
        if (status != null && (before?.series == null || (series?.airing == true && before.aired == null))) {
            fill(seriesId, ownerId, startGen)
        }
        return try {
            runCatchingCancellable { api.setListRecord(seriesId, status, watched, score, comment = sendComment, existsHint = before != null) }
                .onSuccess { saved ->
                    if (!isStillOwner(ownerId, startGen)) return@onSuccess
                    mutatedAtGen[seriesId] = mutationGen.incrementAndGet()
                    _state.update { s ->
                        when {
                            status == null -> s.copy(titles = s.titles - seriesId)
                            saved != null -> {
                                val prev = s.titles[seriesId]
                                val merged = saved.copy(total = prev?.entry?.total ?: saved.total)
                                s.copy(titles = s.titles + (seriesId to ListedTitle(merged, prev?.series ?: series, prev?.aired)))
                            }
                            else -> s
                        }
                    }
                    persistSnapshot()
                    refreshWatchNext()
                }
                .onFailure {
                    if (!isStillOwner(ownerId, startGen)) return@onFailure
                    mutatedAtGen[seriesId] = mutationGen.incrementAndGet()
                    _state.update { s -> s.copy(titles = if (before == null) s.titles - seriesId else s.titles + (seriesId to before)) }
                }
                .map { }
        } finally {
            adjustPending(seriesId, -1)
        }
    }

    /**
     * Loads the card (poster, title, episode count) and, for airing titles, how many episodes are out, for a title
     * that got into the lists without them: added from the title page, or by the site itself when the player marked
     * an episode. Without it the row would show up blank.
     */
    private fun fill(
        seriesId: Long,
        ownerId: Long = account.profile?.id ?: 0L,
        startGen: Long = account.generation,
    ) = scope.launch {
        if (ownerId == 0L || !isStillOwner(ownerId, startGen)) return@launch
        val full = gate.withPermit { runCatchingCancellable { api.series(seriesId) }.getOrNull() } ?: return@launch
        if (!isStillOwner(ownerId, startGen)) return@launch
        val aired = if (full.airing) countAiredEpisodes(full.episodes.orEmpty()) else null
        _state.update { s ->
            if (!isStillOwner(ownerId, startGen)) return@update s
            val t = s.titles[seriesId] ?: return@update s
            val entry = if (t.entry.title.isBlank()) t.entry.copy(title = full.title) else t.entry
            s.copy(titles = s.titles + (seriesId to t.copy(entry = entry, series = full, aired = aired ?: t.aired)))
        }
        if (isStillOwner(ownerId, startGen)) persistSnapshot()
    }

    /** One more episode watched; reaching the last one of a finished title moves it to "Просмотрено". */
    suspend fun bump(seriesId: Long): Result<Unit> {
        val ownerId = account.profile?.id ?: return Result.failure(IllegalStateException("signed out"))
        val startGen = account.generation
        return scope.async {
            lockFor(seriesId).withLock {
                if (!isStillOwner(ownerId, startGen)) return@withLock Result.failure(IllegalStateException("account changed"))
                val t = get(seriesId) ?: return@withLock Result.failure(IllegalStateException("not listed"))
                val next = t.entry.watched + 1
                val total = t.total
                val done = total != null && !t.airing && next >= total
                setLocked(seriesId, if (done) ListStatus.Completed else t.status ?: ListStatus.Watching, if (total != null) minOf(next, total) else next, t.entry.score, ownerId = ownerId, startGen = startGen)
            }
        }.await()
    }

    /** Applies the updated entry returned by `POST /api/translations/{id}/watched` without an extra GET. */
    fun applyEntry(
        entry: ListEntry,
        series: Series? = null,
        expectedOwnerId: Long? = null,
        expectedGen: Long? = null,
    ) = applyEntries(listOf(entry), series, expectedOwnerId = expectedOwnerId, expectedGen = expectedGen)

    /** Batch-applies updated list entries (e.g. from offline watched sync), refreshing watch-next once. */
    fun applyEntries(
        entries: List<ListEntry>,
        series: Series? = null,
        expectedOwnerId: Long? = null,
        expectedGen: Long? = null,
    ) {
        if (entries.isEmpty()) return
        val ownerId = expectedOwnerId ?: account.profile?.id ?: return
        val startGen = expectedGen ?: account.generation
        if (!isStillOwner(ownerId, startGen)) return
        val g = mutationGen.incrementAndGet()
        val missingSeries = ArrayList<Long>()
        _state.update { s ->
            val updated = LinkedHashMap(s.titles)
            for (entry in entries) {
                mutatedAtGen[entry.seriesId] = g
                val prev = updated[entry.seriesId]
                val merged = entry.copy(total = prev?.entry?.total ?: entry.total)
                val next = ListedTitle(merged, prev?.series ?: series, prev?.aired)
                updated[entry.seriesId] = next
                if (next.series == null || (next.airing && next.aired == null)) missingSeries += entry.seriesId
            }
            s.copy(titles = updated)
        }
        missingSeries.distinct().forEach { fill(it, ownerId, startGen) }
        persistSnapshot()
        refreshWatchNext()
    }

    /** After the site marked an episode, read the title's record back (fallback if userRate wasn't returned). */
    fun reload(
        seriesId: Long,
        series: Series? = null,
        expectedOwnerId: Long? = null,
        expectedGen: Long? = null,
    ) = scope.launch {
        val ownerId = expectedOwnerId ?: account.profile?.id ?: return@launch
        val startGen = expectedGen ?: account.generation
        lockFor(seriesId).withLock {
            if (!isStillOwner(ownerId, startGen)) return@withLock
            val r = runCatchingCancellable { api.listRecord(seriesId) }.getOrNull() ?: return@withLock
            if (!isStillOwner(ownerId, startGen)) return@withLock
            mutatedAtGen[seriesId] = mutationGen.incrementAndGet()
            _state.update { s ->
                val prev = s.titles[seriesId]
                val titles = if (r.status == null) s.titles - seriesId else {
                    val entry = (prev?.entry ?: ListEntry(seriesId, series?.title.orEmpty(), 0, series?.numberOfEpisodes?.takeIf { it > 0 }, null))
                        .copy(status = r.status, watched = r.watched, score = r.score, comment = r.comment)
                    s.titles + (seriesId to ListedTitle(entry, prev?.series ?: series, prev?.aired))
                }
                s.copy(titles = titles)
            }
            val now = _state.value.titles[seriesId]
            if (now != null && (now.series == null || (now.airing && now.aired == null))) fill(seriesId, ownerId, startGen)
            persistSnapshot()
            refreshWatchNext()
        }
    }

    /** The title's record: from the loaded lists, or asked from the site when they aren't loaded yet. */
    suspend fun record(seriesId: Long): ListRecord? {
        val s = _state.value
        if (s.loaded) return s.titles[seriesId]?.let { ListRecord(it.status, it.entry.watched, it.entry.score, it.entry.comment) } ?: ListRecord(null, 0, null)
        return runCatchingCancellable { api.listRecord(seriesId) }.getOrNull()
    }
}

internal const val WATCH_NEXT_PAGE = 50

internal fun missingCardIds(titles: Map<Long, ListedTitle>): List<Long> =
    titles.values.mapNotNull { if (it.series == null) it.entry.seriesId else null }

/** How far along a title is, in words that suit its list. */
object ListProgress {
    fun line(t: ListedTitle): String {
        val w = t.entry.watched
        val total = t.total
        val aired = t.aired
        val isMovie = t.series?.isMovie == true || total == 1
        return when (t.status) {
            ListStatus.Planned -> when {
                isMovie -> "Фильм"
                t.airing && aired != null -> "Вышло $aired из ${total ?: "?"}"
                t.airing -> "Выходит" + (total?.let { " · $it ${plural(it)}" } ?: "")
                total != null -> "$total ${plural(total)}"
                else -> ""
            }
            ListStatus.Completed -> when {
                isMovie -> "Фильм"
                total != null -> "$total ${plural(total)}"
                else -> "$w ${plural(w)}"
            }
            ListStatus.OnHold, ListStatus.Dropped -> if (isMovie) "Не досмотрен" else "Остановились на $w из ${total ?: "?"}"
            else -> when {
                isMovie -> if (w > 0) "Просмотрен" else "Фильм"
                t.airing && aired != null -> "Просмотрено $w из $aired" + if (total != null && total != aired) " · всего $total" else " · выходит"
                else -> "Просмотрено $w из ${total ?: "?"}"
            }
        }
    }

    /** Compact progress caption tailored for narrow 2/3-column grid cards so lines never truncate on a trailing dot. */
    fun compactLine(t: ListedTitle): String {
        val w = t.entry.watched
        val total = t.total
        val aired = t.aired
        val isMovie = t.series?.isMovie == true || total == 1
        return when (t.status) {
            ListStatus.Planned -> when {
                isMovie -> "Фильм"
                t.airing && aired != null -> "Вышло $aired эп."
                total != null -> "$total ${plural(total)}"
                t.airing -> "Выходит"
                else -> ""
            }
            ListStatus.Completed -> when {
                isMovie -> "Фильм"
                total != null -> "$total ${plural(total)}"
                else -> "$w ${plural(w)}"
            }
            ListStatus.OnHold, ListStatus.Dropped -> if (isMovie) "Не досмотрен" else "$w из ${total ?: "?"} эп."
            else -> when {
                isMovie -> if (w > 0) "Просмотрен" else "Фильм"
                t.airing && aired != null -> "$w из $aired эп."
                else -> "$w из ${total ?: "?"} эп."
            }
        }
    }

    /** Fill of the progress bar, or null where a bar means nothing (planned, completed, unknown totals). */
    fun fraction(t: ListedTitle): Float? {
        if (t.status == ListStatus.Planned || t.status == ListStatus.Completed) return null
        val of = (if (t.airing) t.aired else null) ?: t.total ?: return null
        return if (of <= 0) null else (t.entry.watched / of.toFloat()).coerceIn(0f, 1f)
    }

    fun plural(n: Int): String {
        val m10 = n % 10; val m100 = n % 100
        return when { m10 == 1 && m100 != 11 -> "серия"; m10 in 2..4 && m100 !in 12..14 -> "серии"; else -> "серий" }
    }
}

/**
 * Merges a server list refresh started at [startGen] against concurrent local mutations.
 * Any title with an active in-flight mutation or a mutation recorded at `gen > startGen` keeps its
 * local state (including removal when absent from [current]).
 */
internal fun <T> mergeRefreshedLists(
    fetched: Map<Long, T>,
    current: Map<Long, T>,
    startGen: Long,
    currentMutationGen: Long,
    mutatedAtGen: Map<Long, Long>,
    pendingSeriesIds: Set<Long>,
): Map<Long, T> {
    if (currentMutationGen == startGen && pendingSeriesIds.isEmpty()) return fetched
    val protectedIds = HashSet<Long>(pendingSeriesIds)
    mutatedAtGen.forEach { (id, g) ->
        if (g > startGen) protectedIds.add(id)
    }
    if (protectedIds.isEmpty()) return fetched
    val out = LinkedHashMap(fetched)
    protectedIds.forEach { id ->
        val local = current[id]
        if (local == null) out.remove(id) else out[id] = local
    }
    return out
}
