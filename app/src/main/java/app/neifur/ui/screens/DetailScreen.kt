@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.neifur.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.StarHalf
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.palette.graphics.Palette
import app.neifur.AnimeStub
import app.neifur.Container
import app.neifur.OpenAnime
import app.neifur.PlaySession
import app.neifur.container
import app.neifur.core.ApiError
import app.neifur.core.normalizePosterDiskKey
import app.neifur.core.runCatchingCancellable
import app.neifur.core.userMessage
import app.neifur.data.WatchEntry
import app.neifur.data.a365.A365Genres
import app.neifur.data.a365.AccountState
import app.neifur.data.a365.Episode
import app.neifur.data.a365.ListRecord
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.a365.Studio
import app.neifur.data.a365.Studios
import app.neifur.data.a365.Series
import app.neifur.data.a365.Translation
import app.neifur.data.a365.TranslationKind
import app.neifur.data.shikimori.Anime
import app.neifur.data.shikimori.Genre
import app.neifur.data.shikimori.IncDate
import app.neifur.data.shikimori.Poster
import app.neifur.data.shikimori.RelatedRef
import app.neifur.data.shikimori.Screenshot
import app.neifur.data.shikimori.Studio as AnimeStudio
import androidx.compose.material.icons.automirrored.rounded.Login
import kotlinx.coroutines.Job
import app.neifur.data.shikimori.AnimeCast
import app.neifur.data.shikimori.CharacterRole
import app.neifur.data.shikimori.Video
import app.neifur.data.shikimori.cleanDescription
import app.neifur.data.shikimori.kindLabel
import app.neifur.data.shikimori.statusLabel
import app.neifur.nfViewModel
import app.neifur.player.PlayerActivity
import app.neifur.stub
import app.neifur.ui.*
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * Episodes of the title and the studio that plays them. [studios] (grouped by kind) is null while they load;
 * [scope] is the episodes they were counted over: all of them, or the loaded ranges of a very long show.
 */
sealed interface PlayState {
    data object Loading : PlayState
    data class Error(val message: String) : PlayState
    data class Ready(
        val episodes: List<Episode>,
        val target: Int,
        /** Episodes marked watched in the viewer's Anime 365 list. */
        val watchedOnSite: Int,
        val studios: Map<TranslationKind, List<Studio>>?,
        val studio: Studio?,
        val scope: List<Episode> = episodes,
        val trError: String? = null,
        /**
         * The viewer has a studio for this title (picked, or watched it before). Until then nothing is chosen for
         * them: the first play asks what to watch in.
         */
        val started: Boolean = false,
        /** Number of studios per kind, for the "what's here" line of a title not started yet. */
        val kinds: Map<TranslationKind, Int> = emptyMap(),
    ) : PlayState {
        val all: List<Studio> get() = studios?.values?.flatten().orEmpty()

        /** What plays an episode the chosen studio doesn't have: the closest other studio, same kind first. */
        fun fallbackFor(ep: Episode): Studio? {
            val have = all.filter { it.has(ep.id) }
            return have.filter { it.kind == studio?.kind }.maxByOrNull { it.priority } ?: have.maxByOrNull { it.priority }
        }
    }
}

/** Title page data when Shikimori has nothing (or isn't reachable): built from Anime 365 alone. */
fun Series.asAnime() = Anime(
    id = myAnimeListId.toString(), name = titles.romaji ?: title, russian = title, english = titles.en, japanese = titles.ja,
    kind = type, score = score, status = if (airing) "ongoing" else "released",
    episodes = numberOfEpisodes, episodesAired = playable.size, airedOn = IncDate(year.takeIf { it > 0 }),
    poster = Poster(originalUrl = posterUrl, mainUrl = posterUrlSmall),
    genres = genres.orEmpty().map { Genre(it.id.toString(), russian = it.title, kind = "genre") },
    description = description,
)

/**
 * [requestedId] is an Anime 365 id, or "mal:<id>" for titles reached from Shikimori data (related seasons),
 * which is resolved to the Anime 365 one first.
 */
private const val LONG_SHOW = 120
private const val RANGE = 50

class DetailVm(private val c: Container, private val requestedId: String) : ViewModel() {
    val stub: AnimeStub? = c.stubs[requestedId]
    private val seriesIdFlow = MutableStateFlow(requestedId.takeIf { !it.startsWith("mal:") })
    var seriesId by mutableStateOf(requestedId.takeIf { !it.startsWith("mal:") })
        private set
    var offlineFallback by mutableStateOf(false)
        private set
    var offlineStub by mutableStateOf<AnimeStub?>(null)
        private set
    var series by mutableStateOf<Series?>(null)
        private set
    var anime by mutableStateOf<Anime?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var play by mutableStateOf<PlayState>(PlayState.Loading)
        private set
    var cast by mutableStateOf<AnimeCast?>(null)
        private set
    var franchise by mutableStateOf<List<RelatedRef>>(emptyList())
        private set
    var similar by mutableStateOf<List<Anime>>(emptyList())
        private set
    /** The viewer's Anime 365 list record for this title (signed in only). */
    var record by mutableStateOf<ListRecord?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
    var askSignIn by mutableStateOf(false)
    /**
     * Whether this title is under way, known from the phone alone (a saved studio, or history) before anything
     * loads, so the page reserves the right block from the first frame. Null until checked.
     */
    var startedHint by mutableStateOf<Boolean?>(null)
        private set
    /** Shikimori's details (duration, age rating, next episode) are still on their way. */
    var extrasPending by mutableStateOf(true)
        private set

    private var pickKey: String? = null
    private var trJob: Job? = null
    private var loadJob: Job? = null
    private val trLock = Any()
    private val loaded = HashSet<Long>()
    private val translations = ArrayList<Translation>()

    val signedIn: Boolean get() = c.account.state.value is AccountState.SignedIn
    val account = c.account.state
    val lists = c.lists.state
    /** The kind a new title's picker opens on: the viewer's setting. */
    val preferredKind = c.prefs.preferredKind
    val downloads = c.downloads.state

    /** Maps a Shikimori genre to an Anime 365 catalog genre ID when a matching filter exists. */
    fun resolveGenreId(g: Genre): Int? {
        val label = g.label.trim()
        val numId = g.id.toIntOrNull()
        series?.genres?.firstOrNull {
            (numId != null && it.id == numId) || (label.isNotEmpty() && it.title.equals(label, ignoreCase = true))
        }?.let { sg -> if (A365Genres.any { it.first == sg.id }) return sg.id }
        if (label.isNotEmpty()) A365Genres.firstOrNull { it.second.equals(label, ignoreCase = true) }?.let { return it.first }
        if (numId != null && A365Genres.any { it.first == numId }) return numId
        return null
    }

    val isFavorite = combine(c.favoritesState, seriesIdFlow) { l, sid -> sid != null && l.any { it.id == sid } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, c.favoritesState.value.any { it.id == seriesId })

    init {
        hydrateFromCaches()
        load()
        viewModelScope.launch { c.account.state.drop(1).collect { if (it is AccountState.SignedIn) loadRecord() else record = null } }
        // The bookmark follows the shared lists: a change made anywhere (here, the list tab, the player) shows here.
        viewModelScope.launch {
            c.lists.state.collect { s ->
                val sid = seriesId?.toLongOrNull() ?: return@collect
                if (!s.loaded) return@collect
                val t = s.titles[sid]
                val r = ListRecord(t?.status, t?.entry?.watched ?: 0, t?.entry?.score, t?.entry?.comment.orEmpty())
                if (r != record) {
                    record = r
                    (play as? PlayState.Ready)?.let { p ->
                        play = p.copy(watchedOnSite = r.watched)
                        // The counter moved: start from the right episode, and a title back at zero with no studio
                        // of its own is new again.
                        retarget()
                        if (p.studios != null) applyStudios(keepChoice = true)
                    }
                }
            }
        }
        // Back from the player: the next episode becomes the target.
        // Also re-read the studio choice: forgetting the title (the cross in "Продолжить просмотр") drops it, and a
        // page kept alive in another tab's back stack must turn back into a new title instead of keeping the studio.
        viewModelScope.launch {
            c.historyState.drop(1).collect {
                val id = seriesId ?: return@collect
                pickKey = c.picksState.value[id]
                startedHint = localStarted(id)
                retarget()
                if ((play as? PlayState.Ready)?.studios != null) applyStudios(keepChoice = pickKey != null)
            }
        }
        viewModelScope.launch {
            c.picksState.drop(1).collect { picks ->
                val id = seriesId ?: return@collect
                val nextPick = picks[id]
                if (nextPick != pickKey) {
                    pickKey = nextPick
                    if ((play as? PlayState.Ready)?.studios != null) {
                        applyStudios(keepChoice = false)
                    }
                }
            }
        }
    }

    private fun hydrateFromCaches() {
        val reqMal = requestedId.removePrefix("mal:").toLongOrNull()?.takeIf { requestedId.startsWith("mal:") }
        val resolvedSid = requestedId.toLongOrNull()
            ?: reqMal?.let { c.a365.peekByMal(it)?.id }
            ?: reqMal?.let { mid -> c.lists.state.value.titles.values.firstOrNull { it.series?.myAnimeListId == mid }?.entry?.seriesId }
        if (resolvedSid != null) {
            val sidStr = resolvedSid.toString()
            seriesId = sidStr
            seriesIdFlow.value = sidStr
            val hist = c.historyState.value
            startedHint = hist.any { it.animeId == sidStr }
            pickKey = c.picksState.value[sidStr]
            val ls = c.lists.state.value
            if (ls.loaded) {
                val t = ls.titles[resolvedSid]
                record = t?.let { ListRecord(it.status, it.entry.watched, it.entry.score, it.entry.comment) } ?: ListRecord(null, 0, null)
            }
            series = c.a365.peekSeries(resolvedSid)
        }
        val malId = series?.myAnimeListId?.takeIf { it > 0L } ?: reqMal ?: stub?.malId ?: 0L
        val cachedDetail = malId.takeIf { it > 0L }?.let { c.shikimori.peekDetail(it.toString()) }
        if (cachedDetail != null) {
            anime = if (series != null) cachedDetail.copy(russian = series!!.title) else cachedDetail
            extrasPending = false
        } else if (series != null) {
            anime = series!!.asAnime()
            extrasPending = series!!.myAnimeListId > 0L
        }
        if (malId > 0L) {
            cast = c.shikimori.peekCast(malId.toString())
            franchise = cachedDetail?.franchise?.takeIf { it.isNotBlank() }?.let { c.shikimori.peekFranchise(it) }.orEmpty()
            similar = c.shikimori.peekSimilar(malId).orEmpty()
        }
        val cachedSeries = series
        if (cachedSeries != null) {
            val eps = cachedSeries.playable
            val cachedTr = c.a365.peekTranslations(cachedSeries.id)
            val siteWatched = record?.watched ?: 0
            val hist = c.historyState.value
            val started = (startedHint == true) || siteWatched > 0
            val target = buildTargetIndex(eps, hist, cachedSeries.id.toString(), siteWatched)
            if (eps.isEmpty() || cachedTr != null) {
                if (cachedTr != null) {
                    synchronized(trLock) {
                        translations.clear()
                        translations += cachedTr
                        loaded.clear()
                        loaded += eps.map { it.id }
                    }
                    val studios = Studios.build(cachedTr)
                    val kind = runCatching { TranslationKind.valueOf(c.preferredKindState.value) }.getOrDefault(TranslationKind.VoiceRu)
                    val chosen = if (!started) null else Studios.choose(
                        studios, pickKey, kind, emptyList(), eps,
                        eps.indexOfFirst { it.id == eps.getOrNull(target)?.id },
                    )
                    val grouped = Studios.grouped(studios, eps)
                    play = PlayState.Ready(
                        episodes = eps,
                        target = target,
                        watchedOnSite = siteWatched,
                        studios = grouped,
                        studio = chosen,
                        scope = eps,
                        trError = null,
                        started = started,
                        kinds = grouped.mapValues { it.value.size },
                    )
                } else {
                    play = PlayState.Ready(
                        episodes = eps,
                        target = target,
                        watchedOnSite = siteWatched,
                        studios = emptyMap(),
                        studio = null,
                        started = started,
                    )
                }
            }
        }
    }

    /**
     * Started means watched: an episode played on this phone. A studio remembered for the title doesn't count on
     * its own (it's saved as soon as one is tapped), so a title taken out of the lists and forgotten in
     * "Продолжить просмотр" reads as new again.
     */
    private suspend fun localStarted(id: String): Boolean =
        c.historyState.value.any { it.animeId == id } || c.prefs.history.first().any { it.animeId == id }

    fun retryPlay() {
        val s = series
        if (s != null) viewModelScope.launch { setupEpisodes(s) } else load()
    }

    fun load() {
        loadJob?.cancel()
        error = null
        offlineFallback = false
        val wasCold = series == null
        if (wasCold) {
            synchronized(trLock) {
                loaded.clear()
                translations.clear()
            }
        }
        loadJob = viewModelScope.launch {
            val reqMal = requestedId.removePrefix("mal:").toLongOrNull()?.takeIf { requestedId.startsWith("mal:") }
            val earlyDetailDef = if (reqMal != null && reqMal > 0L && anime == null) {
                async { runCatchingCancellable { c.shikimori.detail(reqMal.toString()) }.getOrNull() }
            } else null

            runCatchingCancellable {
                val sid = seriesId?.toLongOrNull()
                    ?: c.a365.byMyAnimeList(reqMal!!)?.id
                    ?: throw ApiError("Этого тайтла нет на Anime 365")
                seriesId = sid.toString()
                seriesIdFlow.value = sid.toString()
                if (startedHint == null) startedHint = localStarted(sid.toString())
                c.a365.series(sid)
            }.onSuccess { s ->
                series = s
                if (s.myAnimeListId <= 0L) {
                    if (anime == null) anime = s.asAnime()
                    extrasPending = false
                } else {
                    val malStr = s.myAnimeListId.toString()
                    val alreadyDetail = c.shikimori.peekDetail(malStr)
                    if (alreadyDetail != null) {
                        anime = alreadyDetail.copy(russian = s.title)
                        extrasPending = false
                        val slug = alreadyDetail.franchise?.takeIf { it.isNotBlank() }
                        if (slug != null && franchise.isEmpty()) {
                            launch { franchise = runCatchingCancellable { c.shikimori.franchise(slug) }.getOrDefault(emptyList()) }
                        }
                        if (cast == null) launch { cast = runCatchingCancellable { c.shikimori.cast(malStr) }.getOrNull() }
                        if (similar.isEmpty()) launch { similar = runCatchingCancellable { c.shikimori.similar(s.myAnimeListId) }.getOrDefault(emptyList()) }
                    } else {
                        val detailDef = earlyDetailDef
                            ?: async { runCatchingCancellable { c.shikimori.detail(malStr) }.getOrNull() }
                        val fastDetail = if (anime == null) withTimeoutOrNull(350) { detailDef.await() } else detailDef.await()
                        if (fastDetail != null) {
                            anime = fastDetail.copy(russian = s.title)
                            extrasPending = false
                            val slug = fastDetail.franchise?.takeIf { it.isNotBlank() }
                            if (slug != null) {
                                launch { franchise = runCatchingCancellable { c.shikimori.franchise(slug) }.getOrDefault(emptyList()) }
                            }
                            if (cast == null) launch { cast = runCatchingCancellable { c.shikimori.cast(malStr) }.getOrNull() }
                            if (similar.isEmpty()) launch { similar = runCatchingCancellable { c.shikimori.similar(s.myAnimeListId) }.getOrDefault(emptyList()) }
                        } else {
                            if (anime == null) anime = s.asAnime()
                            launch {
                                val detail = detailDef.await()
                                if (detail != null) {
                                    anime = detail.copy(russian = s.title)
                                    val slug = detail.franchise?.takeIf { it.isNotBlank() }
                                    if (slug != null) {
                                        launch { franchise = runCatchingCancellable { c.shikimori.franchise(slug) }.getOrDefault(emptyList()) }
                                    }
                                }
                                extrasPending = false
                                if (cast == null) launch { cast = runCatchingCancellable { c.shikimori.cast(malStr) }.getOrNull() }
                                if (similar.isEmpty()) launch { similar = runCatchingCancellable { c.shikimori.similar(s.myAnimeListId) }.getOrDefault(emptyList()) }
                            }
                        }
                    }
                }
                pickKey = c.picksState.value[s.id.toString()] ?: c.prefs.pick(s.id.toString())
                loadRecord()
                val curReady = play as? PlayState.Ready
                if (curReady == null || curReady.studios == null) {
                    setupEpisodes(s)
                }
            }.onFailure { err ->
                earlyDetailDef?.cancel()
                val sid = seriesId
                val local = sid?.let { id -> c.downloads.state.value.items.filter { it.animeId == id }.sortedBy { it.episodeNumber } }.orEmpty()
                if (local.isNotEmpty()) {
                    val eps = local.map { it.toEpisode() }
                    val studios = Studios.grouped(Studios.build(local.map { it.toTranslation() }), eps)
                    extrasPending = false
                    offlineFallback = true
                    offlineStub = local.first().stub()
                    play = PlayState.Ready(
                        episodes = eps,
                        target = targetIndex(eps),
                        watchedOnSite = 0,
                        studios = studios,
                        studio = studios.values.flatten().firstOrNull(),
                        scope = eps,
                        started = true,
                    )
                } else {
                    error = err.userMessage(); play = PlayState.Error(err.userMessage())
                }
            }
        }
    }

    private suspend fun setupEpisodes(s: Series) {
        val eps = s.playable
        val cachedTr = if (eps.isNotEmpty() && eps.size <= LONG_SHOW) c.a365.peekTranslations(s.id) else null
        if (cachedTr != null) {
            synchronized(trLock) {
                translations.clear()
                translations += cachedTr
                loaded.clear()
                loaded += eps.map { it.id }
            }
        }
        play = PlayState.Ready(
            eps, targetIndex(eps), record?.watched ?: 0, if (eps.isEmpty()) emptyMap() else null, null,
            started = startedHint == true || (record?.watched ?: 0) > 0,
        )
        if (cachedTr != null) applyStudios(keepChoice = false)
        else if (eps.isNotEmpty()) loadTranslations()
    }

    private fun buildTargetIndex(eps: List<Episode>, allHistory: List<WatchEntry>, sid: String?, site: Int): Int {
        if (eps.isEmpty()) return -1
        val last = sid?.let { id -> allHistory.filter { it.animeId == id }.maxByOrNull { it.updatedAt } }
        val local = when {
            last == null -> -1
            !last.finished -> {
                val byId = last.episodeId?.let { eid -> eps.indexOfFirst { it.id == eid }.takeIf { it >= 0 } }
                byId ?: eps.indexOfFirst { it.number == last.episode }
            }
            else -> {
                val byIdNext = last.episodeId?.let { eid ->
                    eps.indexOfFirst { it.id == eid }.takeIf { it >= 0 }?.let { idx -> (idx + 1).takeIf { it < eps.size } }
                }
                byIdNext ?: eps.indexOfFirst { it.number > last.episode }.takeIf { it >= 0 } ?: eps.lastIndex
            }
        }
        val fromSite = if (site > 0) eps.indexOfFirst { it.number > site }.takeIf { it >= 0 } ?: eps.lastIndex else -1
        return maxOf(local, fromSite, 0)
    }

    /**
     * Where to resume: the unfinished episode or the one after the last finished, unless the site's counter is
     * further along (episodes marked by hand in the list, or watched elsewhere): then the one after it.
     */
    private suspend fun targetIndex(eps: List<Episode>): Int {
        if (eps.isEmpty()) return -1
        val h = c.historyState.value.ifEmpty { c.prefs.history.first() }
        return buildTargetIndex(eps, h, seriesId, record?.watched ?: 0)
    }

    private suspend fun retarget() {
        val r = play as? PlayState.Ready ?: return
        val t = targetIndex(r.episodes)
        if (t == r.target) return
        play = r.copy(target = t)
        // A long show may have moved into a range that isn't counted yet.
        if (r.episodes.size > LONG_SHOW) ensureRange(rangeOf(r.episodes, t))
    }

    /** Studios of the whole title (or of the loaded ranges of a long one): they fill the picker and the card. */
    fun loadTranslations() {
        val r = play as? PlayState.Ready ?: return
        if (r.episodes.isEmpty()) return
        trJob?.cancel()
        play = r.copy(studios = null, trError = null)
        trJob = viewModelScope.launch {
            runCatchingCancellable {
                // A long show (One Piece) is counted around the episode you're at; other ranges load on demand.
                val wanted = if (r.episodes.size <= LONG_SHOW) r.episodes else rangeOf(r.episodes, r.target)
                fetch(wanted)
            }.onSuccess { applyStudios(keepChoice = false) }
                .onFailure { e ->
                    (play as? PlayState.Ready)?.let { play = it.copy(studios = emptyMap(), trError = e.userMessage()) }
                }
        }
    }

    /** Brings in the translations of another range of a long show (the sheet asks when you open that range). */
    fun ensureRange(range: List<Episode>) {
        val already = synchronized(trLock) { range.all { it.id in loaded } }
        if (already) return
        viewModelScope.launch {
            runCatchingCancellable { fetch(range) }.onSuccess { applyStudios(keepChoice = true) }
        }
    }

    private suspend fun fetch(eps: List<Episode>) {
        val (missing, isFirstShortFetch) = synchronized(trLock) {
            eps.map { it.id }.filterNot { it in loaded } to loaded.isEmpty()
        }
        if (missing.isEmpty()) return
        val sid = seriesId?.toLongOrNull()
        val allEpisodesCount = (play as? PlayState.Ready)?.episodes?.size ?: eps.size
        val got = if (sid != null && allEpisodesCount <= LONG_SHOW && isFirstShortFetch) {
            c.a365.translationsBySeries(sid)
        } else {
            c.a365.translations(missing)
        }
        synchronized(trLock) {
            translations += got
            if (sid != null && allEpisodesCount <= LONG_SHOW && loaded.isEmpty()) {
                loaded += eps.map { it.id }
            } else {
                loaded += missing
            }
        }
    }

    private suspend fun applyStudios(keepChoice: Boolean) {
        val snapshotReady = play as? PlayState.Ready ?: return
        val (loadedSnap, trSnap) = synchronized(trLock) { HashSet(loaded) to ArrayList(translations) }
        val scope = snapshotReady.episodes.filter { it.id in loadedSnap }
        val studios = Studios.build(trSnap)
        val kind = runCatching { TranslationKind.valueOf(c.preferredKindState.value) }.getOrDefault(TranslationKind.VoiceRu)
        val keep = snapshotReady.studio?.key?.takeIf { keepChoice }
        val favAuthors = c.prefs.favouriteAuthors()
        val hist = c.historyState.value
        // Re-read the latest PlayState after suspend calls so watchedOnSite / target updates aren't overwritten.
        val r = play as? PlayState.Ready ?: return
        val started = r.watchedOnSite > 0 || hist.any { it.animeId == seriesId }
        val chosen = if (!started) null else studios.firstOrNull { it.key == keep }
            ?: Studios.choose(studios, pickKey, kind, favAuthors, scope, scope.indexOfFirst { it.id == r.episodes.getOrNull(r.target)?.id })
        val grouped = Studios.grouped(studios, scope)
        play = r.copy(
            studios = grouped, studio = chosen, scope = scope, trError = null, started = started,
            kinds = grouped.mapValues { it.value.size },
        )
    }

    private fun rangeOf(eps: List<Episode>, index: Int): List<Episode> {
        val start = (index.coerceAtLeast(0) / RANGE) * RANGE
        return eps.subList(start, minOf(eps.size, start + RANGE))
    }

    fun select(s: Studio) {
        pickKey = s.key
        val r = play as? PlayState.Ready ?: return
        play = r.copy(studio = s, started = true)
        viewModelScope.launch { c.prefs.setPick(seriesId ?: return@launch, s.key) }
    }

    private suspend fun loadRecord() {
        val sid = seriesId?.toLongOrNull() ?: return
        if (!signedIn) return
        record = c.lists.record(sid)
        (play as? PlayState.Ready)?.let { r ->
            play = r.copy(watchedOnSite = record?.watched ?: 0)
            retarget()
            if (r.studios != null && !r.started && (record?.watched ?: 0) > 0) applyStudios(keepChoice = true)
        }
    }

    /** Changes the title's place in the viewer's Anime 365 lists ([status] null takes it out). */
    fun setList(
        status: ListStatus?,
        watched: Int = record?.watched ?: 0,
        score: Int? = record?.score,
        comment: String? = null,
    ) {
        val sid = seriesId?.toLongOrNull() ?: return
        val wasIn = record?.status != null
        viewModelScope.launch {
            c.lists.set(sid, status, watched, score, series, comment = comment).onSuccess {
                if (status == null) notice = "Убрано из списков"
                else if (!wasIn) notice = "Добавлено в «${status.title}»"
            }.onFailure { notice = it.userMessage() }
        }
    }

    fun toggleFavorite() {
        val s = series?.stub() ?: stub ?: return
        viewModelScope.launch { c.prefs.toggleFavorite(s.saved()) }
    }

    /** First play of a title: the studio chosen in the picker becomes the title's, and episode [index] starts. */
    fun start(context: Context, s: Studio, index: Int) {
        select(s)
        play(context, index)
    }

    fun play(context: Context, index: Int) {
        val r = play as? PlayState.Ready ?: return
        val ep = r.episodes.getOrNull(index)
        // Locally downloaded episode can play right away even if signed out or offline.
        if (!signedIn && (ep == null || c.downloads.localFile(ep.id) == null)) { askSignIn = true; return }
        val s = series?.stub() ?: stub ?: offlineStub ?: return
        c.session = PlaySession(s, r.episodes, index, pickKey ?: r.studio?.key, r.studio?.author)
        context.startActivity(Intent(context, PlayerActivity::class.java))
    }

    fun download(ep: Episode) {
        if (!signedIn) { askSignIn = true; return }
        val r = play as? PlayState.Ready ?: return
        val s = series?.stub() ?: stub ?: offlineStub ?: return
        c.downloads.enqueue(s, ep, pickKey ?: r.studio?.key, r.studio?.author)
        notice = "Загрузка: ${ep.label}"
    }

    fun downloadBatch(eps: List<Episode>) {
        if (eps.isEmpty()) return
        if (!signedIn) { askSignIn = true; return }
        val r = play as? PlayState.Ready ?: return
        val s = series?.stub() ?: stub ?: offlineStub ?: return
        val pk = pickKey ?: r.studio?.key
        val pn = r.studio?.author
        eps.forEach { c.downloads.enqueue(s, it, pk, pn) }
        notice = "В очереди: ${eps.size} ${plural(eps.size, "серия", "серии", "серий")}"
    }

    fun cancelDownload(episodeId: Long) = c.downloads.cancel(episodeId)

    fun pauseDownload(episodeId: Long) = c.downloads.pause(episodeId)

    fun resumeDownload(episodeId: Long) = c.downloads.resume(episodeId)

    fun retryDownload(episodeId: Long) = c.downloads.retry(episodeId)

    fun deleteDownload(episodeId: Long) {
        c.downloads.delete(episodeId)
        notice = "Загрузка удалена"
    }
}

/** Pulls a readable accent out of the artwork: vivid enough to tint, light enough for dark surfaces. */
@Composable
fun rememberPosterAccent(url: String?, enabled: Boolean = true): Color {
    val defaultAccent = Nf.Violet
    val ctx = LocalContext.current
    // Cached per poster for the whole process: a rotation (which recreates the screen) must not replay the
    // fade from the default violet while the colour is extracted again.
    val cached = if (enabled) url?.let { synchronized(AccentCache) { AccentCache.get(it) } } else null
    var picked by remember(url, enabled) { mutableStateOf(cached) }
    LaunchedEffect(url, enabled) {
        if (!enabled || url == null || picked != null) return@LaunchedEffect
        picked = withContext(Dispatchers.Default) {
            runCatching {
                val res = SingletonImageLoader.get(ctx).execute(ImageRequest.Builder(ctx).data(url).size(112).allowHardware(false).build())
                val p = Palette.from(res.image!!.toBitmap()).generate()
                val sw = p.vibrantSwatch ?: p.lightVibrantSwatch ?: p.darkVibrantSwatch ?: p.dominantSwatch ?: return@runCatching null
                val hsl = FloatArray(3).also { ColorUtils.colorToHSL(sw.rgb, it) }
                hsl[1] = hsl[1].coerceIn(0.5f, 0.92f); hsl[2] = hsl[2].coerceIn(0.66f, 0.76f)
                Color(ColorUtils.HSLToColor(hsl))
            }.getOrNull()
        }?.also { synchronized(AccentCache) { AccentCache.put(url, it) } }
    }
    if (!enabled) return defaultAccent
    // Already known -> start on it; only a freshly extracted colour animates in.
    val anim = remember(url) { Animatable(cached ?: defaultAccent) }
    LaunchedEffect(picked, defaultAccent) {
        val target = picked ?: defaultAccent
        if (anim.value != target) anim.animateTo(target, tween(700))
    }
    return anim.value
}

private val AccentCache = android.util.LruCache<String, Color>(128)

// ===================================================================================================
// Title page
// ===================================================================================================

private val PosterW = 124.dp
private val PosterH = 178.dp
private val HeroShape = RoundedCornerShape(20.dp)

@Composable
fun DetailScreen(
    id: String,
    origin: String,
    open: OpenAnime,
    onOpenGenre: (Int) -> Unit = {},
    onOpenStudio: (AnimeStudio) -> Unit = {},
    onBack: () -> Unit,
) {
    val vm = nfViewModel(key = "detail-$id") { DetailVm(it, id) }
    val ctx = LocalContext.current
    val container = ctx.container
    val anime = vm.anime
    val stub = vm.series?.stub()?.copy(poster = vm.stub?.poster ?: vm.series?.posterUrl) ?: vm.stub ?: vm.offlineStub
    val favorite by vm.isFavorite.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val signedIn = account is AccountState.SignedIn
    val listsState by vm.lists.collectAsStateWithLifecycle()
    val listedByMal = remember(listsState.titles) {
        listsState.titles.values.mapNotNull { t -> t.series?.myAnimeListId?.takeIf { it > 0L }?.let { it to t } }.toMap()
    }
    val allHistory by container.historyState.collectAsStateWithLifecycle()
    val history = remember(allHistory, vm.seriesId) { allHistory.filter { it.animeId == vm.seriesId } }
    val accent = rememberPosterAccent(stub?.poster, enabled = LocalAppearance.current.dynamicDetailAccent)
    var sheet by remember { mutableStateOf<SheetPage?>(null) }
    var shotViewerIndex by remember { mutableStateOf<Int?>(null) }
    /** Episode the "В чём смотреть?" picker starts, when a title not started yet is played. */
    var startFor by remember { mutableStateOf<Int?>(null) }
    val preferred by container.preferredKindState.collectAsStateWithLifecycle()
    var listSheet by remember { mutableStateOf(false) }
    var quickTarget by remember { mutableStateOf<Pair<AnimeStub, String>?>(null) }
    val play = vm.play
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val targetEpId = (play as? PlayState.Ready)?.let { it.episodes.getOrNull(it.target)?.id }
    val isTargetDownloaded = targetEpId != null && downloads.isDownloaded(targetEpId)
    val listState = rememberLazyListState()
    val isMovie = vm.series?.isMovie == true ||
        stub?.kind.equals("movie", ignoreCase = true) ||
        (vm.series?.airing != true && vm.series?.numberOfEpisodes == 1) ||
        (vm.series == null && (play as? PlayState.Ready)?.episodes?.size == 1)

    LaunchedEffect(vm.notice) { if (vm.notice != null) { delay(3800); vm.notice = null } }

    val layout = rememberScreenLayout()

    CompositionLocalProvider(LocalAccent provides accent) {
        Box(Modifier.fillMaxSize().background(Nf.Ink)) {
            val desc = remember(anime?.description) { anime?.description?.let(::cleanDescription).orEmpty() }
            val genres = remember(anime?.genres) { anime?.genres?.filter { it.kind != "theme" || anime.genres.size < 6 }.orEmpty() }
            val bottomPad = navBarBottomPadding(32.dp)
            if (layout.isExpanded) {
                // Wide tablet layout: full-width cinematic Hero, balanced 2-column Bento body, full-width media carousels.
                val padH = 36.dp
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = bottomPad),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(key = "hero") {
                        TabletHero(
                            stub = stub, anime = anime, origin = origin, sharedId = id, accent = accent,
                            listState = listState, pending = vm.extrasPending,
                            play = play, history = history, isMovie = isMovie, signedIn = signedIn,
                            isTargetDownloaded = isTargetDownloaded, favorite = favorite, vm = vm, padH = padH,
                            onPlay = { idx ->
                                if ((play as? PlayState.Ready)?.started == false) { startFor = idx; sheet = SheetPage.Translations } else vm.play(ctx, idx)
                            },
                            onEpisodes = { sheet = SheetPage.Episodes },
                            onList = { listSheet = true },
                        )
                    }

                    if (vm.error != null && anime == null) item(key = "error") {
                        EmptyState("Не получилось загрузить тайтл", vm.error, modifier = Modifier.padding(top = 24.dp), action = "Повторить", onAction = vm::load)
                    }

                    if (vm.offlineFallback && anime == null) item(key = "offline-downloads") {
                        EmptyState(
                            "Нет сети — доступны скачанные серии",
                            "Подключите интернет, чтобы загрузить описание и остальные серии",
                            modifier = Modifier.padding(top = 24.dp),
                            action = "Повторить",
                            onAction = vm::load,
                        )
                    }

                    if (anime == null && vm.error == null && !vm.offlineFallback) item(key = "skeleton") {
                        SectionsSkeleton(Modifier, padH = padH)
                    }

                    if (anime != null) {
                        item(key = "bento") {
                            val hasScores = remember(anime.scoresStats) { anime.scoresStats.sumOf { it.count } > 20 }
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = padH).padding(top = 22.dp),
                                horizontalArrangement = Arrangement.spacedBy(28.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(Modifier.weight(1.18f).animateContentSize(NfMotion.sizeSpec())) {
                                    vm.record?.takeIf { signedIn && it.status != null }?.let { rec ->
                                        ListSummaryPill(
                                            record = rec,
                                            total = vm.series?.numberOfEpisodes?.takeIf { it > 0 },
                                            isMovie = isMovie,
                                            onClick = { listSheet = true },
                                        )
                                    }
                                    StudioCard(play, vm.startedHint, accent, onRetry = vm::retryPlay) { startFor = null; sheet = SheetPage.Translations }
                                    if ((account as? AccountState.SignedIn)?.profile?.subscribed == false) NoSubscriptionHint()
                                    if (desc.isNotBlank()) Description(desc, Modifier, padH = 0.dp, topPad = 18.dp)
                                    if (genres.isNotEmpty()) FlowRow(
                                        Modifier.padding(top = 18.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        genres.forEach { g ->
                                            val gid = vm.resolveGenreId(g)
                                            Pill(g.label, onClick = gid?.let { { onOpenGenre(it) } })
                                        }
                                    }
                                    if (hasScores) Scores(anime, accent, Modifier, padH = 0.dp, topPad = 26.dp)
                                }
                                Column(Modifier.weight(0.82f)) {
                                    Facts(anime, vm.cast, Modifier, padH = 0.dp, topPad = 0.dp, accent = accent, onOpenStudio = onOpenStudio)
                                }
                            }
                        }

                        detailMediaItems(
                            vm, anime, id, accent, listedByMal, open, ctx,
                            onOpenShot = { shotViewerIndex = it },
                            onQuickAnime = { qs, qOrigin -> quickTarget = qs to qOrigin },
                            padH = padH, shotHeight = 148.dp, relatedWidth = 136.dp,
                        )
                    }
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = bottomPad),
                        modifier = (if (layout.isTablet) Modifier.widthIn(max = 720.dp) else Modifier).fillMaxSize(),
                    ) {
                        item(key = "hero") { Hero(stub, anime, origin, id, accent, listState) }

                        item(key = "meta") { MetaChips(anime, vm.extrasPending, Modifier) }

                        item(key = "actions") {
                            DetailActionsBlock(
                                play = play, history = history, anime = anime, isMovie = isMovie, accent = accent,
                                signedIn = signedIn, isTargetDownloaded = isTargetDownloaded, favorite = favorite, vm = vm, account = account,
                                onPlay = { idx ->
                                    if ((play as? PlayState.Ready)?.started == false) { startFor = idx; sheet = SheetPage.Translations } else vm.play(ctx, idx)
                                },
                                onEpisodes = { sheet = SheetPage.Episodes },
                                onList = { listSheet = true },
                                onStudio = { startFor = null; sheet = SheetPage.Translations },
                                modifier = Modifier.padding(horizontal = 20.dp).padding(top = 18.dp),
                            )
                        }

                        detailInfoItems(
                            vm, anime, id, desc, genres, accent, listedByMal, open, ctx,
                            onOpenGenre = onOpenGenre,
                            onOpenStudio = onOpenStudio,
                            onOpenShot = { shotViewerIndex = it },
                            onQuickAnime = { qs, qOrigin -> quickTarget = qs to qOrigin },
                            includeMeta = false,
                        )
                    }
                }
            }

            val shareScope = rememberCoroutineScope()
            val canShare = vm.seriesId != null && stub != null
            CollapsingBar(
                stub?.title.orEmpty(),
                listState,
                onBack = onBack,
                onShare = if (canShare) ({
                    val sid = vm.seriesId!!
                    val title = stub!!.title
                    shareScope.launch {
                        val base = runCatching { ctx.container.a365.baseUrl() }.getOrDefault("https://anime365.ru")
                        val shareText = "$title\n$base/catalog/$sid"
                        runCatching {
                            ctx.startActivity(
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText),
                                    "Поделиться",
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                }) else null,
            )

            NfToast(
                message = if (sheet == null) vm.notice else null,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 20.dp),
            )
        }

        sheet?.let { page ->
            EpisodesSheet(
                state = play, history = history, isMovie = isMovie, accent = accent, startPage = page,
                onDismiss = { sheet = null; startFor = null }, onPlay = { idx -> vm.play(ctx, idx) },
                onPick = vm::select, onRetry = vm::retryPlay, onRange = vm::ensureRange,
                startFor = startFor,
                preferred = runCatching { TranslationKind.valueOf(preferred) }.getOrDefault(TranslationKind.VoiceRu),
                onStart = { s, i -> sheet = null; startFor = null; vm.start(ctx, s, i) },
                downloads = downloads,
                notice = vm.notice,
                onDownload = vm::download,
                onDownloadBatch = vm::downloadBatch,
                onCancelDownload = vm::cancelDownload,
                onResumeDownload = vm::resumeDownload,
                onRetryDownload = vm::retryDownload,
                onDeleteDownload = vm::deleteDownload,
            )
        }
        if (listSheet) ListEditor(
            title = stub?.title.orEmpty(), record = vm.record, total = vm.series?.numberOfEpisodes?.takeIf { it > 0 },
            aired = (play as? PlayState.Ready)?.episodes?.size, isMovie = isMovie, airing = vm.series?.airing == true,
            onDismiss = { listSheet = false },
            onChange = { st, w, sc -> vm.setList(st, w, sc) },
        )
        shotViewerIndex?.let { startIdx ->
            val shots = anime?.screenshots.orEmpty()
            if (shots.isNotEmpty()) {
                ScreenshotViewerDialog(
                    screenshots = shots,
                    initialIndex = startIdx.coerceIn(0, shots.lastIndex),
                    onDismiss = { shotViewerIndex = null },
                )
            }
        }
        if (vm.askSignIn) SignInSheet(onDismiss = { vm.askSignIn = false }, onDone = { vm.askSignIn = false })
        quickTarget?.let { (qs, qOrigin) ->
            QuickAnimeSheet(
                stub = qs,
                onDismiss = { quickTarget = null },
                onOpen = { open(qs, qOrigin) },
                onNotice = { vm.notice = it },
            )
        }
    }
}

private fun relationOrder(kind: String?) = when (kind) {
    "prequel" -> 0; "sequel" -> 1; "parent_story" -> 2; "side_story" -> 3; "spin_off" -> 4; "alternative_version" -> 5
    "summary" -> 6; "full_story" -> 7; else -> 8
}

private fun openUrl(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

// --- hero ------------------------------------------------------------------------------------------

@Composable
private fun DetailActionsBlock(
    play: PlayState, history: List<WatchEntry>, anime: Anime?, isMovie: Boolean, accent: Color,
    signedIn: Boolean, isTargetDownloaded: Boolean, favorite: Boolean, vm: DetailVm, account: AccountState,
    onPlay: (Int) -> Unit, onEpisodes: () -> Unit, onList: () -> Unit, onStudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.animateContentSize(NfMotion.sizeSpec())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WatchButton(play, history, anime, isMovie, accent, signedIn, isTargetDownloaded, Modifier.weight(1f), { vm.askSignIn = true }, vm::retryPlay, onPlay)
            // An announcement has nothing to list yet: the button would open an empty sheet.
            if (!isMovie && (play as? PlayState.Ready)?.episodes?.isEmpty() != true) {
                Spacer(Modifier.width(10.dp))
                SquareAction(Icons.AutoMirrored.Rounded.FormatListBulleted, "Серии", onClick = onEpisodes)
            }
            Spacer(Modifier.width(10.dp))
            // Signed in, the bookmark is the title's place in the Anime 365 lists; otherwise a local favourite.
            if (signedIn) {
                val inList = vm.record?.status != null
                SquareAction(if (inList) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "Список", tint = if (inList) statusColor(vm.record?.status) else Nf.Text, onClick = onList)
            } else {
                SquareAction(if (favorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "Избранное", tint = if (favorite) accent else Nf.Text, onClick = vm::toggleFavorite)
            }
        }
        val rec = vm.record
        if (signedIn && rec?.status != null) {
            ListSummaryPill(
                record = rec,
                total = vm.series?.numberOfEpisodes?.takeIf { it > 0 },
                isMovie = isMovie,
                onClick = onList,
            )
        }
        StudioCard(play, vm.startedHint, accent, onRetry = vm::retryPlay, onClick = onStudio)
        // Known up front: the player would only say the same after a tap.
        if ((account as? AccountState.SignedIn)?.profile?.subscribed == false) NoSubscriptionHint()
    }
}

private fun LazyListScope.detailInfoItems(
    vm: DetailVm, anime: Anime?, id: String, desc: String, genres: List<Genre>, accent: Color,
    listedByMal: Map<Long, ListedTitle>, open: OpenAnime, ctx: Context,
    onOpenGenre: (Int) -> Unit,
    onOpenStudio: (AnimeStudio) -> Unit,
    onOpenShot: (Int) -> Unit,
    onQuickAnime: (AnimeStub, String) -> Unit = { _, _ -> },
    includeMeta: Boolean = true,
) {
    if (includeMeta) item(key = "meta") { MetaChips(anime, vm.extrasPending, Modifier) }

    if (vm.error != null && anime == null) item {
        EmptyState("Не получилось загрузить тайтл", vm.error, modifier = Modifier.padding(top = 20.dp), action = "Повторить", onAction = vm::load)
    }

    if (vm.offlineFallback && anime == null) item(key = "offline-downloads") {
        EmptyState(
            "Нет сети — доступны скачанные серии",
            "Подключите интернет, чтобы загрузить описание и остальные серии",
            modifier = Modifier.padding(top = 20.dp),
            action = "Повторить",
            onAction = vm::load,
        )
    }

    if (anime == null && vm.error == null && !vm.offlineFallback) item(key = "skeleton") { SectionsSkeleton(Modifier) }

    if (anime != null) {
        if (desc.isNotBlank()) item(key = "desc") { Description(desc, Modifier.animateItem()) }

        if (genres.isNotEmpty()) item(key = "genres") {
            FlowRow(
                Modifier.animateItem().padding(horizontal = 20.dp).padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                genres.forEach { g ->
                    val gid = vm.resolveGenreId(g)
                    Pill(g.label, onClick = gid?.let { { onOpenGenre(it) } })
                }
            }
        }

        item(key = "facts") { Facts(anime, vm.cast, Modifier.animateItem(), accent = accent, onOpenStudio = onOpenStudio) }

        if (anime.scoresStats.sumOf { it.count } > 20) item(key = "scores") { Scores(anime, accent, Modifier.animateItem()) }

        detailMediaItems(vm, anime, id, accent, listedByMal, open, ctx, onOpenShot = onOpenShot, onQuickAnime = onQuickAnime)
    }
}

private fun LazyListScope.detailMediaItems(
    vm: DetailVm, anime: Anime, id: String, accent: Color,
    listedByMal: Map<Long, ListedTitle>, open: OpenAnime, ctx: Context,
    onOpenShot: (Int) -> Unit,
    onQuickAnime: (AnimeStub, String) -> Unit = { _, _ -> },
    padH: androidx.compose.ui.unit.Dp = 20.dp,
    shotHeight: androidx.compose.ui.unit.Dp = 124.dp,
    relatedWidth: androidx.compose.ui.unit.Dp = 118.dp,
) {
    val chars = vm.cast?.characters.orEmpty()
    if (chars.isNotEmpty()) item(key = "chars") { Characters(chars, Modifier.animateItem(), padH = padH) }

    val videos = anime.videos.filter { it.url != null && it.kind != "episode_preview" }
        .sortedBy { listOf("pv", "op", "ed", "op_ed_clip", "character_trailer").indexOf(it.kind).let { i -> if (i < 0) 9 else i } }
    if (videos.isNotEmpty()) item(key = "videos") { Videos(videos, Modifier.animateItem(), padH = padH) { url -> openUrl(ctx, url) } }

    if (anime.screenshots.isNotEmpty()) item(key = "shots") {
        val shots = anime.screenshots.take(14)
        Column(Modifier.animateItem()) {
            SectionTitle("Кадры", Modifier.padding(top = 30.dp, bottom = 14.dp), horizontalPadding = padH)
            LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(shots) { idx, s ->
                    Box(
                        Modifier.height(shotHeight).aspectRatio(16f / 9f)
                            .pressable(0.96f) { onOpenShot(idx) }
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(16.dp)),
                    ) {
                        PosterImage(s.x332Url ?: s.originalUrl, Modifier.fillMaxSize())
                    }
                }
            }
        }
    }

    if (vm.franchise.size >= 2) item(key = "franchise") {
        FranchiseSection(
            entries = vm.franchise,
            currentMalId = vm.series?.myAnimeListId?.takeIf { it > 0L }?.toString() ?: anime.id,
            detailId = id,
            accent = accent,
            listedByMal = listedByMal,
            padH = padH,
            open = open,
            modifier = Modifier.animateItem(),
        )
    }

    // Related seasons come from Shikimori; opening one finds its Anime 365 page by the shared MyAnimeList id.
    val related = anime.related.filter { it.anime != null && it.anime.kind != "music" }
        .sortedWith(compareBy({ relationOrder(it.relationKind) }, { it.anime?.airedOn?.year ?: 9999 }))
    if (related.isNotEmpty()) item(key = "related") {
        Column(Modifier.animateItem()) {
            SectionTitle("Связанное", Modifier.padding(top = 30.dp, bottom = 14.dp), horizontalPadding = padH)
            LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(related, key = { it.anime!!.id }) { r ->
                    val ra = r.anime!!
                    val s = AnimeStub("mal:${ra.id}", ra.russian?.takeIf { it.isNotBlank() } ?: ra.name, ra.poster?.card, ra.kind, ra.airedOn?.year, ra.score, ra.id.toLongOrNull() ?: 0L)
                    Column(Modifier.width(relatedWidth)) {
                        PosterCard(
                            s,
                            "rel-$id",
                            { open(s, "rel-$id") },
                            width = relatedWidth,
                            listStatus = ra.id.toLongOrNull()?.let { listedByMal[it]?.status },
                            onLongClick = { onQuickAnime(s, "rel-$id") },
                        )
                        r.relationText?.let {
                            Text(
                                it,
                                style = Type.Caption,
                                color = accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (vm.similar.isNotEmpty()) item(key = "similar") {
        Column(Modifier.animateItem()) {
            SectionTitle("Похожие аниме", Modifier.padding(top = 30.dp, bottom = 14.dp), horizontalPadding = padH)
            LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(vm.similar, key = { it.id }) { sa ->
                    val s = AnimeStub("mal:${sa.id}", sa.title, sa.poster?.card, sa.kind, sa.airedOn?.year, sa.score, sa.id.toLongOrNull() ?: 0L)
                    PosterCard(
                        s,
                        "sim-$id",
                        { open(s, "sim-$id") },
                        width = relatedWidth,
                        listStatus = sa.id.toLongOrNull()?.let { listedByMal[it]?.status },
                        onLongClick = { onQuickAnime(s, "sim-$id") },
                    )
                }
            }
        }
    }

    item(key = "credit") {
        Text(
            "Каталог и видео — Anime 365" + if (vm.series?.myAnimeListId?.let { it > 0 } == true) " · Описание и персонажи — Shikimori" else "",
            style = Type.Caption, color = Nf.TextMute, modifier = Modifier.animateItem().padding(horizontal = padH).padding(top = 30.dp),
        )
    }
}

@Composable
private fun TabletHero(
    stub: AnimeStub?, anime: Anime?, origin: String, sharedId: String, accent: Color,
    listState: LazyListState, pending: Boolean,
    play: PlayState, history: List<WatchEntry>, isMovie: Boolean, signedIn: Boolean, isTargetDownloaded: Boolean,
    favorite: Boolean, vm: DetailVm, padH: androidx.compose.ui.unit.Dp,
    onPlay: (Int) -> Unit, onEpisodes: () -> Unit, onList: () -> Unit,
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val backdropH = 290.dp + top
    val heroVisible = listState.firstVisibleItemIndex == 0
    Box(Modifier.fillMaxWidth()) {
        DetailBackdrop(stub, anime, accent, backdropH, listState, strongerScrim = true)
        Row(
            Modifier.fillMaxWidth().padding(top = backdropH - 156.dp).padding(horizontal = padH),
            verticalAlignment = Alignment.Bottom,
        ) {
            PosterImage(
                stub?.poster,
                Modifier
                    .then(if (heroVisible) Modifier.sharedPoster("poster/$origin/$sharedId", HeroShape) else Modifier)
                    .size(164.dp, 234.dp)
                    .clip(HeroShape)
                    .border(1.dp, Nf.BorderLight, HeroShape),
            )
            Spacer(Modifier.width(26.dp))
            Column(Modifier.weight(1f)) {
                DetailTitleBlock(stub, anime, 28.sp, Modifier.fillMaxWidth())
                MetaChips(anime, pending, Modifier, padH = 0.dp, topPad = 14.dp)
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WatchButton(play, history, anime, isMovie, accent, signedIn, isTargetDownloaded, Modifier.weight(1f), { vm.askSignIn = true }, vm::retryPlay, onPlay)
                    if (!isMovie && (play as? PlayState.Ready)?.episodes?.isEmpty() != true) {
                        Spacer(Modifier.width(10.dp))
                        SquareAction(Icons.AutoMirrored.Rounded.FormatListBulleted, "Серии", onClick = onEpisodes)
                    }
                    Spacer(Modifier.width(10.dp))
                    if (signedIn) {
                        val inList = vm.record?.status != null
                        SquareAction(if (inList) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "Список", tint = if (inList) statusColor(vm.record?.status) else Nf.Text, onClick = onList)
                    } else {
                        SquareAction(if (favorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "Избранное", tint = if (favorite) accent else Nf.Text, onClick = vm::toggleFavorite)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailBackdrop(
    stub: AnimeStub?,
    anime: Anime?,
    accent: Color,
    height: androidx.compose.ui.unit.Dp,
    listState: LazyListState,
    strongerScrim: Boolean = false,
) {
    val ctx = LocalContext.current
    val shot = anime?.screenshots?.firstOrNull()?.let { it.x332Url ?: it.originalUrl }
    val posterUrl = stub?.poster
    Box(Modifier.fillMaxWidth().height(height).clipToBounds()) {
        // Parallax media layer; the scrim stays pinned outside it so scrolling never exposes a cut edge.
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val first = listState.firstVisibleItemIndex == 0
                translationY = if (first) listState.firstVisibleItemScrollOffset * 0.4f else 0f
            }
        ) {
            // Immediate ambient glow from the poster palette on all Android versions (including API 26–30).
            Box(
                Modifier.fillMaxSize().drawBehind {
                    drawRect(
                        Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.08f), Color.Transparent),
                            center = Offset(size.width * 0.35f, size.height * 0.36f),
                            radius = size.maxDimension * 0.85f,
                        )
                    )
                }
            )
            if (!posterUrl.isNullOrBlank()) {
                val posterMod = Modifier.fillMaxSize()
                    .graphicsLayer { scaleX = 1.3f; scaleY = 1.3f }
                    .let { m ->
                        if (Build.VERSION.SDK_INT >= 31) m.blur(36.dp, BlurredEdgeTreatment.Unbounded).alpha(0.48f)
                        else m.alpha(0.20f)
                    }
                AsyncImage(
                    model = remember(posterUrl, ctx) {
                        ImageRequest.Builder(ctx)
                            .data(posterUrl)
                            .diskCacheKey(normalizePosterDiskKey(posterUrl))
                            .crossfade(180)
                            .build()
                    },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = posterMod,
                )
            }
            if (!shot.isNullOrBlank()) {
                val shotMod = Modifier.fillMaxSize()
                    .let { m ->
                        if (Build.VERSION.SDK_INT >= 31) m.blur(4.dp, BlurredEdgeTreatment.Unbounded)
                        else m
                    }
                    .alpha(if (strongerScrim) 0.38f else 0.44f)
                AsyncImage(
                    model = remember(shot, ctx) {
                        ImageRequest.Builder(ctx)
                            .data(shot)
                            .size(720, 405)
                            .crossfade(240)
                            .build()
                    },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = shotMod,
                )
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Nf.Ink.copy(alpha = 0.58f),
                    0.30f to Nf.Ink.copy(alpha = if (strongerScrim) 0.26f else 0.20f),
                    0.60f to Nf.Ink.copy(alpha = 0.68f),
                    0.86f to Nf.Ink.copy(alpha = 0.94f),
                    1f to Nf.Ink,
                )
            )
        )
    }
}

@Composable
private fun DetailTitleBlock(stub: AnimeStub?, anime: Anime?, titleSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier) {
    Column(modifier.animateContentSize(NfMotion.sizeSpec()).padding(bottom = 2.dp)) {
        anime?.status?.takeIf { it == "ongoing" || it == "anons" }?.let {
            Text(
                statusLabel(it).uppercase(), style = Type.Overline, color = if (it == "ongoing") Nf.Mint else Nf.Amber,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Text(
            stub?.title.orEmpty(), style = Type.Display.copy(fontSize = titleSize, lineHeight = titleSize * 1.24f), color = Nf.Text,
            maxLines = 4, overflow = TextOverflow.Ellipsis,
        )
        anime?.name?.takeIf { it != stub?.title }?.let {
            Text(it, style = Type.Caption, color = Nf.TextMute, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        }
        val score = formatScore(anime?.score ?: stub?.score)
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (score != null) {
                Icon(Icons.Rounded.Star, null, tint = Nf.Amber, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(score, style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text)
                Spacer(Modifier.width(10.dp))
            }
            Text(
                listOfNotNull((anime?.year ?: stub?.year)?.toString(), kindLabel(anime?.kind ?: stub?.kind).takeIf { it.isNotBlank() }).joinToString(" · "),
                style = Type.Label, color = Nf.TextDim, maxLines = 1,
            )
        }
    }
}

@Composable
private fun Hero(stub: AnimeStub?, anime: Anime?, origin: String, sharedId: String, accent: Color, listState: LazyListState) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val backdropH = 250.dp + top
    val heroVisible = listState.firstVisibleItemIndex == 0
    Box(Modifier.fillMaxWidth()) {
        DetailBackdrop(stub, anime, accent, backdropH, listState)

        Row(
            Modifier.fillMaxWidth().padding(top = backdropH - 104.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            PosterImage(
                stub?.poster,
                Modifier
                    .then(if (heroVisible) Modifier.sharedPoster("poster/$origin/$sharedId", HeroShape) else Modifier)
                    .size(PosterW, PosterH)
                    .clip(HeroShape)
                    .border(1.dp, Nf.BorderLight, HeroShape),
            )
            Spacer(Modifier.width(16.dp))
            // Late data (status, original name) grows the block smoothly instead of jolting the title upwards.
            DetailTitleBlock(stub, anime, 20.sp, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MetaChips(
    anime: Anime?, pending: Boolean, modifier: Modifier,
    padH: androidx.compose.ui.unit.Dp = 20.dp,
    topPad: androidx.compose.ui.unit.Dp = 18.dp,
) {
    Column(modifier.fillMaxWidth().animateContentSize(NfMotion.sizeSpec())) {
        if (anime == null && pending) {
            Row(
                Modifier.padding(top = topPad, start = padH, end = padH),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(78.dp, 68.dp, 50.dp).forEach { w ->
                    Box(Modifier.width(w).height(34.dp).clip(RoundedCornerShape(10.dp)).shimmer())
                }
            }
            return@Column
        }
        if (anime == null) {
            Spacer(Modifier.height(topPad))
            return@Column
        }
        val chips = buildList {
            when {
                anime.status == "ongoing" -> add(Triple(Icons.Rounded.LiveTv, "${anime.episodesAired}${if (anime.episodes > 0) " из ${anime.episodes}" else ""} эп.", Nf.Mint))
                anime.episodes > 1 -> add(Triple(Icons.Rounded.LiveTv, "${anime.episodes} эп.", null))
            }
            nextEpisodeLabel(anime.nextEpisodeAt)?.let { add(Triple(Icons.Rounded.Schedule, it, null)) }
            durationLabel(anime)?.let { add(Triple(Icons.Rounded.Timer, it, null)) }
            ageLabel(anime.rating)?.let { add(Triple(null, it, null)) }
        }
        if (chips.isEmpty()) {
            Spacer(Modifier.height(if (pending) topPad + 34.dp else topPad))
            return@Column
        }
        LazyRow(
            Modifier.padding(top = topPad),
            contentPadding = PaddingValues(horizontal = padH),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(chips, key = { it.second }) { (icon, text, tint) ->
                Row(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(Nf.Surface).border(1.dp, Nf.Line, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (icon != null) {
                        Icon(icon, null, tint = tint ?: Nf.TextDim, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(text, style = Type.Label, color = tint ?: Nf.Text, maxLines = 1)
                }
            }
        }
    }
}

private fun ageLabel(r: String?) = when (r) { "g" -> "0+"; "pg" -> "6+"; "pg_13" -> "13+"; "r" -> "17+"; "r_plus", "rx" -> "18+"; else -> null }

private fun durationLabel(a: Anime): String? {
    val d = a.duration?.takeIf { it > 0 } ?: return null
    return if (d >= 60) "${d / 60} ч ${d % 60} мин" else "$d мин"
}

private fun nextEpisodeLabel(iso: String?): String? {
    iso ?: return null
    return runCatching {
        val t = java.time.OffsetDateTime.parse(iso).atZoneSameInstant(java.time.ZoneId.systemDefault())
        val today = java.time.LocalDate.now()
        val day = when (t.toLocalDate()) {
            today -> "сегодня"
            today.plusDays(1) -> "завтра"
            else -> t.format(java.time.format.DateTimeFormatter.ofPattern("EE, d MMM", Locale.forLanguageTag("ru"))).trimEnd('.')
        }
        "Серия $day в ${t.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))}"
    }.getOrNull()
}

private fun originLabel(o: String?) = when (o) {
    "manga" -> "Манга"; "light_novel" -> "Ранобэ"; "web_manga" -> "Веб-манга"; "four_koma_manga" -> "Ёнкома"
    "novel" -> "Роман"; "web_novel" -> "Веб-новелла"; "visual_novel" -> "Визуальная новелла"; "game" -> "Игра"
    "card_game" -> "Карточная игра"; "music" -> "Музыка"; "original" -> "Оригинал"; "book" -> "Книга"; "picture_book" -> "Книжка с картинками"
    "radio" -> "Радио"; "mixed_media" -> "Медиамикс"; null, "" -> null; else -> o.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

// --- actions ---------------------------------------------------------------------------------------

@Composable
private fun SquareAction(icon: ImageVector, label: String, tint: Color = Nf.Text, onClick: () -> Unit) {
    Box(
        Modifier.size(54.dp).clip(RoundedCornerShape(18.dp)).background(Nf.Surface).border(1.dp, Nf.Line, RoundedCornerShape(18.dp))
            .pressable(0.9f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(icon, label = "sq", transitionSpec = { (scaleIn(initialScale = 0.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut()) }) { i ->
            Icon(i, label, tint = tint, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun WatchButton(
    state: PlayState, history: List<WatchEntry>, anime: Anime?, isMovie: Boolean, accent: Color, signedIn: Boolean,
    isTargetDownloaded: Boolean, modifier: Modifier, onSignIn: () -> Unit, onRetry: () -> Unit = {}, onPlay: (Int) -> Unit,
) {
    val ready = state as? PlayState.Ready
    val eps = ready?.episodes.orEmpty()
    val targetIdx = ready?.target ?: -1
    val target = eps.getOrNull(targetIdx)
    val last = history.maxByOrNull { it.updatedAt }
    val matchedById = last?.episodeId != null && target != null && target.id == last.episodeId
    val matchedByLegacyNum = last?.episodeId == null && target != null && target.number == last?.episode
    val resuming = last != null && !last.finished && (matchedById || matchedByLegacyNum)
    val loading = state is PlayState.Loading || (anime == null && !isTargetDownloaded && state !is PlayState.Ready && state !is PlayState.Error)
    val isError = state is PlayState.Error
    val needSignIn = !signedIn && !isTargetDownloaded
    val label = when {
        loading -> "Загрузка…"
        isError -> "Ошибка · Повторить"
        target == null -> if (anime?.status == "anons") "Ещё не вышло" else "Серий пока нет"
        needSignIn -> "Войти и смотреть"
        ready?.started == false -> if (isMovie || eps.size == 1) "Смотреть" else "Начать просмотр"
        isMovie || eps.size == 1 -> if (resuming) "Продолжить" else "Смотреть"
        resuming -> "Продолжить · серия ${target.number}"
        else -> "Смотреть · серия ${target.number}"
    }
    val progress = if (resuming) last!!.progress else 0f
    val active = target != null
    val clickable = active || isError
    val bg by animateColorAsState(if (active) accent else Nf.Surface, tween(400), label = "btn")
    Box(modifier.height(54.dp).clip(RoundedCornerShape(18.dp)).background(bg)
        .pressable(0.97f, enabled = clickable) {
            when {
                isError -> onRetry()
                needSignIn -> onSignIn()
                else -> onPlay(targetIdx)
            }
        }
    ) {
        // A resume button shows how far into the episode you are.
        if (progress > 0.01f) Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Color.White.copy(alpha = 0.18f)))
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            AnimatedContent(Triple(loading, active, Pair(!needSignIn, isError)), label = "wbi") { (l, act, flags) ->
                val (canPlay, err) = flags
                when {
                    l -> CircularProgressIndicator(Modifier.size(18.dp), color = Nf.TextDim, strokeWidth = 2.dp)
                    err -> Icon(Icons.Rounded.Refresh, null, tint = Nf.TextDim, modifier = Modifier.size(20.dp))
                    act -> Icon(if (canPlay) Icons.Rounded.PlayArrow else Icons.AutoMirrored.Rounded.Login, null, tint = Nf.Ink, modifier = Modifier.size(24.dp))
                    else -> Spacer(Modifier.size(0.dp))
                }
            }
            if (loading || isError || active) {
                Spacer(Modifier.width(8.dp))
            }
            AnimatedContent(label, label = "wbl", transitionSpec = { (fadeIn(tween(220)) + slideInVertically { it / 2 }) togetherWith (fadeOut(tween(120)) + slideOutVertically { -it / 2 }) }) { l ->
                Text(l, style = Type.Title, color = if (active) Nf.Ink else Nf.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * For a title not started yet: what Anime 365 has for it, by kind ("Озвучка · 12  Субтитры · 3  RAW").
 * Nothing is chosen here; tapping opens the picker to look around.
 */
@Composable
private fun Available(r: PlayState.Ready, accent: Color, onRetry: () -> Unit = {}, onClick: () -> Unit) {
    if (r.kinds.isEmpty()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(r.trError ?: "Переводов пока нет", style = Type.Label, color = Nf.TextMute, modifier = Modifier.weight(1f))
            if (r.trError != null) {
                Spacer(Modifier.width(10.dp))
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(Nf.SurfaceHi)
                        .border(1.dp, Nf.Line, CircleShape)
                        .pressable(0.94f, onClick = onRetry)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Refresh, null, tint = Nf.TextDim, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Повторить", style = Type.Caption, color = Nf.Text)
                }
            }
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            r.kinds.entries.take(4).forEach { (k, n) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(kindIcon(k), null, tint = accent, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (k == TranslationKind.Raw) k.short else "${k.short} · $n", style = Type.Label, color = Nf.TextDim, maxLines = 1)
                }
            }
            if (r.kinds.size > 4) Text("ещё ${r.kinds.size - 4}", style = Type.Label, color = Nf.TextMute)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Nf.TextMute, modifier = Modifier.size(18.dp))
    }
    // The viewer's starred studios that have this title: the first thing worth knowing before choosing.
    val fav = rememberFavouriteStudios()
    val here = r.studios.orEmpty().values.flatten().filter { it.key in fav }.map { it.author }.distinct()
    if (here.isNotEmpty()) Row(
        Modifier.padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).background(FavouriteTint.copy(alpha = 0.08f))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Star, null, tint = FavouriteTint, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            (if (here.size == 1) "Есть ваша любимая: " else "Есть ваши любимые: ") + here.take(3).joinToString(", ") + if (here.size > 3) " и ещё ${here.size - 3}" else "",
            style = Type.Label, color = FavouriteTint, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The translation the title plays in, right under the buttons: studio, kind, quality, which episodes it has, and
 * a plain warning when the next episode isn't among them (with what plays instead). Tapping opens the picker.
 */
@Composable
private fun ListSummaryPill(
    record: ListRecord,
    total: Int?,
    isMovie: Boolean,
    onClick: () -> Unit,
) {
    val st = record.status ?: return
    val color = statusColor(st)
    val shape = RoundedCornerShape(16.dp)
    val progressText = if (!isMovie && (record.watched > 0 || total != null)) {
        total?.let { "${record.watched}/$it" } ?: "${record.watched} эп."
    } else null
    Column(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(Nf.Surface)
            .border(1.dp, color.copy(alpha = 0.28f), shape)
            .pressable(0.97f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(8.dp))
            Text(st.title, style = Type.Label, color = color)
            if (progressText != null) {
                Text(
                    " · $progressText",
                    style = Type.Label.copy(fontFeatureSettings = "tnum"),
                    color = Nf.TextDim,
                )
            }
            record.score?.let { sc ->
                Text(
                    " · ★ $sc",
                    style = Type.Label.copy(fontFeatureSettings = "tnum"),
                    color = Nf.Amber,
                )
            }
            Spacer(Modifier.weight(1f))
            Icon(Icons.Rounded.ChevronRight, null, tint = Nf.TextMute, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun StudioCard(state: PlayState, startedHint: Boolean?, accent: Color, onRetry: () -> Unit = {}, onClick: () -> Unit) {
    val r = state as? PlayState.Ready
    // While loading, the placeholder has the shape of what will come: the studio card for a title under way,
    // the slim "what's here" line for a new one. Not known yet (a moment at most): an empty gap of that line's size.
    val started = r?.started ?: (startedHint == true)
    val loading = state is PlayState.Loading || (r != null && r.studios == null && r.episodes.isNotEmpty())
    Column(Modifier.padding(top = 14.dp).animateContentSize(NfMotion.sizeSpec())) {
        when {
            loading && started -> Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(20.dp)).shimmer())
            loading && startedHint != null -> Row(
                Modifier.padding(vertical = 8.dp, horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) { listOf(96.dp, 110.dp, 50.dp).forEach { w -> Box(Modifier.width(w).height(14.dp).clip(CircleShape).shimmer()) } }
            loading -> Spacer(Modifier.height(30.dp))
            r != null && r.episodes.isNotEmpty() && r.studios != null && !r.started -> Available(r, accent, onRetry = onRetry, onClick = onClick)
            r != null && r.episodes.isNotEmpty() -> {
                StudioSummary(r, accent, onClick = onClick)
                val target = r.episodes.getOrNull(r.target)
                val studio = r.studio
                if (target != null && studio != null && r.scope.any { it.id == target.id } && !studio.has(target.id)) {
                    val instead = r.fallbackFor(target)
                    Row(
                        Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nf.Amber.copy(alpha = 0.10f))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Info, null, tint = Nf.Amber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${target.label} у ${studio.author} нет" + (instead?.let { " — включится ${it.author}" } ?: ""),
                            style = Type.Caption.copy(fontSize = 12.5.sp), color = Nf.TextDim,
                        )
                    }
                }
            }
        }
    }
}

// --- sections --------------------------------------------------------------------------------------

@Composable
private fun SectionsSkeleton(modifier: Modifier, padH: androidx.compose.ui.unit.Dp = 20.dp) {
    Column(modifier.padding(horizontal = padH).padding(top = 26.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(4) { i -> Box(Modifier.fillMaxWidth(if (i == 3) 0.6f else 1f).height(12.dp).clip(CircleShape).shimmer()) }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(22.dp)).shimmer())
    }
}

@Composable
private fun Description(
    text: String, modifier: Modifier,
    padH: androidx.compose.ui.unit.Dp = 20.dp,
    topPad: androidx.compose.ui.unit.Dp = 22.dp,
) {
    var expanded by remember { mutableStateOf(false) }
    val long = text.length > 240
    Column(
        modifier.padding(horizontal = padH).padding(top = topPad).animateContentSize(spring(dampingRatio = 0.9f, stiffness = 300f))
            .clickable(remember { MutableInteractionSource() }, null, enabled = long) { expanded = !expanded }
    ) {
        Box {
            Text(text, style = Type.Body, color = Nf.TextDim, maxLines = if (expanded || !long) Int.MAX_VALUE else 5, overflow = TextOverflow.Clip)
            if (long && !expanded) Box(
                Modifier.matchParentSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Nf.Ink))
            )
        }
        if (long) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (expanded) "Свернуть" else "Читать полностью", style = Type.Label, color = LocalAccent.current)
            Icon(if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null, tint = LocalAccent.current, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun Facts(
    anime: Anime, cast: AnimeCast?, modifier: Modifier,
    padH: androidx.compose.ui.unit.Dp = 20.dp,
    topPad: androidx.compose.ui.unit.Dp = 30.dp,
    accent: Color = LocalAccent.current,
    onOpenStudio: (AnimeStudio) -> Unit = {},
) {
    fun staff(vararg roles: String) = cast?.staff.orEmpty()
        .filter { p -> p.rolesRu.any { it in roles } }.mapNotNull { it.person?.label }.distinct().take(2).joinToString(", ").ifBlank { null }
    val aired = anime.airedOn?.format()
    val released = anime.releasedOn?.format()
    val dates = when {
        aired == null -> null
        anime.status == "ongoing" -> "с $aired"
        released != null && released != aired && anime.kind != "movie" -> "$aired — $released"
        else -> aired
    }
    val studios = anime.studios.filter { it.name.isNotBlank() }
    val rows = buildList<Pair<String, String?>> {
        add("Тип" to kindLabel(anime.kind).ifBlank { null })
        add(
            "Эпизоды" to when {
                anime.kind == "movie" -> null
                anime.status == "ongoing" -> if (anime.episodes > 0) "${anime.episodesAired} из ${anime.episodes}" else "${anime.episodesAired}, выходит"
                anime.episodes > 0 -> "${anime.episodes}"
                else -> null
            }
        )
        add("Длительность" to durationLabel(anime)?.let { if (anime.kind == "movie") it else "$it на серию" })
        add("Выход" to dates)
        if (studios.isNotEmpty()) add("Студия" to "__studios__")
        add("Первоисточник" to originLabel(anime.origin))
        add("Режиссёр" to staff("Режиссёр"))
        add("Автор оригинала" to staff("Автор оригинала", "Оригинальное создание"))
        add("Музыка" to staff("Композитор", "Музыка"))
        add("Возраст" to ageLabel(anime.rating))
    }.filter { it.second != null }
    Column(modifier.padding(horizontal = padH).padding(top = topPad).animateContentSize(NfMotion.sizeSpec())) {
        Text("О тайтле", style = Type.Section, color = Nf.Text, modifier = Modifier.padding(bottom = 14.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Nf.Surface).padding(vertical = 6.dp)) {
            rows.forEachIndexed { i, (k, v) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(k, style = Type.Label, color = Nf.TextMute, modifier = Modifier.width(126.dp))
                    if (v == "__studios__") {
                        FlowRow(
                            Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            studios.forEach { st ->
                                val clickable = st.id.isNotBlank()
                                Row(
                                    Modifier
                                        .then(if (clickable) Modifier.pressable(0.93f) { onOpenStudio(st) } else Modifier)
                                        .clip(CircleShape)
                                        .background(if (clickable) accent.copy(alpha = 0.13f) else Nf.SurfaceHi)
                                        .border(1.dp, if (clickable) accent.copy(alpha = 0.32f) else Nf.Line, CircleShape)
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(st.name, style = Type.Label.copy(fontSize = 13.sp), color = if (clickable) Nf.Text else Nf.TextDim, maxLines = 1)
                                    if (clickable) {
                                        Spacer(Modifier.width(2.dp))
                                        Icon(Icons.Rounded.ChevronRight, null, tint = accent, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        Text(v!!, style = Type.Label.copy(fontSize = 14.sp), color = Nf.Text, modifier = Modifier.weight(1f))
                    }
                }
                if (i != rows.lastIndex) Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(Nf.Line.copy(alpha = 0.6f)))
            }
        }
    }
}

@Composable
private fun FranchiseSection(
    entries: List<RelatedRef>,
    currentMalId: String,
    detailId: String,
    accent: Color,
    listedByMal: Map<Long, ListedTitle>,
    padH: androidx.compose.ui.unit.Dp,
    open: OpenAnime,
    modifier: Modifier = Modifier,
) {
    var expanded by remember(detailId, entries.size) { mutableStateOf(entries.size <= 6) }
    val currentIdx = remember(entries, currentMalId) { entries.indexOfFirst { it.id == currentMalId } }
    val window = remember(entries, expanded, currentIdx) {
        if (expanded || entries.size <= 6) 0..entries.lastIndex
        else {
            val center = if (currentIdx >= 0) currentIdx else 0
            val start = (center - 2).coerceIn(0, (entries.size - 5).coerceAtLeast(0))
            start..(start + 4).coerceAtMost(entries.lastIndex)
        }
    }
    val visible = remember(entries, window) { entries.subList(window.first, window.last + 1) }

    Column(modifier.padding(top = 30.dp)) {
        SectionTitle(
            text = "Хронология франшизы",
            horizontalPadding = padH,
            trailing = {
                Text(
                    "${entries.size} ${plural(entries.size, "тайтл", "тайтла", "тайтлов")}",
                    style = Type.Caption.copy(fontFeatureSettings = "tnum"),
                    color = Nf.TextMute,
                )
            },
        )
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier
                .padding(horizontal = padH)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Nf.Surface)
                .border(1.dp, Color(0x0DFFFFFF), RoundedCornerShape(24.dp))
                .animateContentSize(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            visible.forEachIndexed { localIdx, entry ->
                val globalIdx = window.first + localIdx
                val isCurrent = entry.id == currentMalId
                val listed = entry.id.toLongOrNull()?.let { listedByMal[it] }
                val listStatus = listed?.status
                val nodeColor = when {
                    isCurrent -> accent
                    listStatus != null -> statusColor(listStatus)
                    else -> Nf.Line
                }
                val title = entry.russian?.takeIf { it.isNotBlank() } ?: entry.name
                val stub = AnimeStub("mal:${entry.id}", title, entry.poster?.card, entry.kind, entry.airedOn?.year, entry.score, entry.id.toLongOrNull() ?: 0L)
                val meta = buildList {
                    entry.airedOn?.year?.let { add(it.toString()) }
                    kindLabel(entry.kind).takeIf { it.isNotBlank() }?.let { add(it) }
                    if (entry.kind != "movie" && entry.episodes > 0) add("${entry.episodes} эп.")
                    entry.score?.takeIf { it > 0.0 }?.let { add("★ ${String.format(Locale.forLanguageTag("ru"), "%.1f", it)}") }
                }.joinToString(" · ")

                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .then(
                            if (isCurrent) Modifier
                            else Modifier.pressable(0.97f) { open(stub, "franchise-$detailId") }
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isCurrent) accent.copy(alpha = 0.09f) else Color.Transparent)
                        .then(if (isCurrent) Modifier.border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(16.dp)) else Modifier)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Vertical timeline rail + node
                    Box(Modifier.width(24.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.width(2.dp).weight(1f).background(
                                    when {
                                        globalIdx == 0 -> Color.Transparent
                                        localIdx == 0 -> Nf.Line.copy(alpha = 0.35f)
                                        else -> Nf.Line.copy(alpha = 0.75f)
                                    }
                                )
                            )
                            Box(
                                Modifier.width(2.dp).weight(1f).background(
                                    when {
                                        globalIdx == entries.lastIndex -> Color.Transparent
                                        localIdx == visible.lastIndex -> Nf.Line.copy(alpha = 0.35f)
                                        else -> Nf.Line.copy(alpha = 0.75f)
                                    }
                                )
                            )
                        }
                        if (isCurrent) {
                            Box(Modifier.size(18.dp).clip(CircleShape).background(accent.copy(alpha = 0.24f)), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(9.dp).clip(CircleShape).background(accent))
                            }
                        } else if (listStatus != null) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(nodeColor))
                        } else {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(Nf.Surface).border(2.dp, Nf.TextMute.copy(alpha = 0.7f), CircleShape))
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    Row(
                        Modifier.weight(1f).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PosterImage(
                            entry.poster?.card,
                            Modifier
                                .sharedPoster("poster/franchise-$detailId/${stub.id}", RoundedCornerShape(10.dp))
                                .width(42.dp).height(60.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(10.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "${globalIdx + 1}.",
                                    style = Type.Caption.copy(fontFeatureSettings = "tnum"),
                                    color = if (isCurrent) accent else Nf.TextMute,
                                )
                                Text(
                                    title,
                                    style = Type.Label.copy(fontSize = 14.sp),
                                    color = Nf.Text,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (meta.isNotEmpty()) {
                                Text(
                                    meta,
                                    style = Type.Caption.copy(fontFeatureSettings = "tnum"),
                                    color = Nf.TextMute,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 3.dp),
                                )
                            }
                            val badge: Pair<String, Color>? = when {
                                isCurrent -> "Сейчас открыто" to accent
                                listStatus != null -> listStatus.title to statusColor(listStatus)
                                entry.status == "anons" -> "Анонс" to Nf.Amber
                                entry.status == "ongoing" -> "Онгоинг" to Nf.Mint
                                else -> null
                            }
                            if (badge != null) {
                                Tag(badge.first, badge.second, Modifier.padding(top = 5.dp))
                            }
                        }
                        if (!isCurrent) {
                            Icon(Icons.Rounded.ChevronRight, null, tint = Nf.TextMute, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            if (entries.size > 6) {
                Row(
                    Modifier
                        .padding(top = 6.dp, bottom = 2.dp)
                        .fillMaxWidth()
                        .pressable(0.97f) { expanded = !expanded }
                        .clip(RoundedCornerShape(14.dp))
                        .background(Nf.SurfaceHi)
                        .border(1.dp, Nf.Line, RoundedCornerShape(14.dp))
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (expanded) "Свернуть хронологию" else "Показать всю хронологию (${entries.size})",
                        style = Type.Label,
                        color = Nf.Text,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        null, tint = Nf.TextDim, modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ScreenshotViewerDialog(
    screenshots: List<Screenshot>,
    initialIndex: Int,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val pager = rememberPagerState(initialPage = initialIndex) { screenshots.size }
        var showBar by remember { mutableStateOf(true) }
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }

        LaunchedEffect(pager.currentPage) {
            scale = 1f
            offset = Offset.Zero
        }

        val transformState = rememberTransformableState { zoomChange, panChange, _ ->
            val nextScale = (scale * zoomChange).coerceIn(1f, 3.5f)
            scale = nextScale
            offset = if (nextScale <= 1.02f) Offset.Zero else offset + panChange
        }

        Box(Modifier.fillMaxSize().background(Color(0xF507080D))) {
            HorizontalPager(
                state = pager,
                userScrollEnabled = scale <= 1.05f,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val shot = screenshots[page]
                val isCurrent = page == pager.currentPage
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(if (isCurrent) Modifier.transformable(state = transformState, canPan = { scale > 1.02f }) else Modifier)
                        .pointerInput(page) {
                            detectTapGestures(
                                onTap = { showBar = !showBar },
                                onDoubleTap = {
                                    if (scale > 1.05f) {
                                        scale = 1f; offset = Offset.Zero
                                    } else {
                                        scale = 2.4f
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = shot.originalUrl ?: shot.x332Url,
                        contentDescription = "Кадр ${page + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val s = if (isCurrent) scale else 1f
                                val o = if (isCurrent) offset else Offset.Zero
                                scaleX = s
                                scaleY = s
                                translationX = o.x
                                translationY = o.y
                            },
                    )
                }
            }

            AnimatedVisibility(
                visible = showBar,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "${pager.currentPage + 1} / ${screenshots.size}",
                        style = Type.Label.copy(fontFeatureSettings = "tnum"),
                        color = Color.White,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xB312121A))
                            .border(1.dp, Color(0x1FFFFFFF), CircleShape)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                    Box(
                        Modifier
                            .size(40.dp)
                            .pressable(0.88f, onClick = onDismiss)
                            .clip(CircleShape)
                            .background(Color(0xB312121A))
                            .border(1.dp, Color(0x1FFFFFFF), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Close, "Закрыть", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

private fun compact(n: Int): String {
    val ru = Locale.forLanguageTag("ru")
    return when {
        n >= 1_000_000 -> String.format(ru, "%.1f млн", n / 1_000_000.0)
        n >= 10_000 -> "${n / 1000} тыс."
        n >= 1000 -> String.format(ru, "%.1f тыс.", n / 1000.0)
        else -> n.toString()
    }
}

@Composable
private fun Scores(
    anime: Anime, accent: Color, modifier: Modifier,
    padH: androidx.compose.ui.unit.Dp = 20.dp,
    topPad: androidx.compose.ui.unit.Dp = 30.dp,
) {
    val stats = anime.scoresStats.sortedByDescending { it.score }
    val total = stats.sumOf { it.count }
    val max = stats.maxOf { it.count }.coerceAtLeast(1)
    val st = anime.statusesStats.associate { it.status to it.count }
    Column(modifier.padding(horizontal = padH).padding(top = topPad).animateContentSize(NfMotion.sizeSpec())) {
        Text("Оценки", style = Type.Section, color = Nf.Text, modifier = Modifier.padding(bottom = 14.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Nf.Surface).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(formatScore(anime.score) ?: "—", style = Type.Hero.copy(fontSize = 38.sp, lineHeight = 42.sp), color = Nf.Text)
                    Row(Modifier.padding(top = 4.dp)) {
                        val full = ((anime.score ?: 0.0) / 2).toFloat()
                        repeat(5) { i ->
                            val f = (full - i).coerceIn(0f, 1f)
                            Icon(if (f >= 0.75f) Icons.Rounded.Star else if (f >= 0.25f) Icons.AutoMirrored.Rounded.StarHalf else Icons.Rounded.StarOutline, null, tint = Nf.Amber, modifier = Modifier.size(13.dp))
                        }
                    }
                    Text("${compact(total)} оценок", style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    stats.filter { it.score >= 1 }.forEach { s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${s.score}", style = Type.Caption, color = Nf.TextMute, modifier = Modifier.width(18.dp))
                            Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(Nf.Line)) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth(s.count / max.toFloat()).clip(CircleShape).background(if (s.score >= 7) accent else Nf.TextMute))
                            }
                        }
                    }
                }
            }
            val lists = listOfNotNull(
                st["watching"]?.let { "Смотрят" to it }, st["completed"]?.let { "Посмотрели" to it },
                st["planned"]?.let { "В планах" to it }, st["dropped"]?.let { "Бросили" to it },
            )
            if (lists.isNotEmpty()) {
                Box(Modifier.padding(vertical = 16.dp).fillMaxWidth().height(1.dp).background(Nf.Line.copy(alpha = 0.6f)))
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    lists.forEach { (k, v) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(compact(v), style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text)
                            Text(k, style = Type.Caption, color = Nf.TextMute)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Characters(chars: List<CharacterRole>, modifier: Modifier, padH: androidx.compose.ui.unit.Dp = 20.dp) {
    Column(modifier) {
        SectionTitle("Персонажи", Modifier.padding(top = 30.dp, bottom = 14.dp), horizontalPadding = padH)
        LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(chars, key = { it.character!!.id }) { r ->
                val c = r.character!!
                Column(Modifier.width(76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    PosterImage(c.poster?.main2xUrl ?: c.poster?.mainUrl, Modifier.size(72.dp).clip(CircleShape).border(2.dp, if (r.isMain) LocalAccent.current.copy(alpha = 0.7f) else Nf.Line, CircleShape))
                    Text(c.label, style = Type.Caption.copy(fontSize = 12.sp), color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                    Text(if (r.isMain) "Главный" else "Второстеп.", style = Type.Caption.copy(fontSize = 10.5.sp), color = Nf.TextMute, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Videos(videos: List<Video>, modifier: Modifier, padH: androidx.compose.ui.unit.Dp = 20.dp, onOpen: (String) -> Unit) {
    Column(modifier) {
        SectionTitle("Трейлеры и музыка", Modifier.padding(top = 30.dp, bottom = 14.dp), horizontalPadding = padH)
        LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(videos.take(12)) { v ->
                Column(Modifier.width(212.dp).pressable(0.97f) { v.url?.let(onOpen) }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)).background(Nf.Surface), contentAlignment = Alignment.Center) {
                        PosterImage(thumb(v), Modifier.fillMaxSize())
                        Box(Modifier.fillMaxSize().background(Color(0x33000000)))
                        Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0xCC0E0E15)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.PlayArrow, "Открыть", tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                        Text(
                            when (v.kind) { "pv" -> "Трейлер"; "op" -> "Опенинг"; "ed" -> "Эндинг"; "op_ed_clip" -> "Клип"; "character_trailer" -> "Персонаж"; else -> "Видео" },
                            style = Type.Caption.copy(fontSize = 10.5.sp), color = Color.White,
                            modifier = Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xB30E0E15)).padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Text(v.name?.trim().orEmpty().ifBlank { "Видео" }, style = Type.Label, color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

private val YT_REGEX = Regex("""(?:youtu\.be/|youtube\.com/(?:watch\?v=|embed/))([\w-]{11})""")

/** Shikimori gives scheme-less thumbnail URLs ("//img.youtube.com/..."); YouTube ones get a sharper variant. */
private fun thumb(v: Video): String? {
    val yt = YT_REGEX.find(v.url.orEmpty())?.groupValues?.get(1)
    if (yt != null) return "https://i.ytimg.com/vi/$yt/hqdefault.jpg"
    val u = v.imageUrl ?: return null
    return when { u.startsWith("//") -> "https:$u"; u.startsWith("http://") -> "https://" + u.removePrefix("http://"); else -> u }
}

@Composable
private fun CollapsingBar(title: String, listState: LazyListState, onBack: () -> Unit, onShare: (() -> Unit)? = null) {
    val collapsed by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 520 } }
    val barAlpha by animateFloatAsState(if (collapsed) 1f else 0f, tween(220), label = "bar")
    Box(
        Modifier.fillMaxWidth().graphicsLayer { alpha = barAlpha }.background(Nf.Ink.copy(alpha = 0.96f))
            .then(if (collapsed) Modifier.clickable(remember { MutableInteractionSource() }, null) {} else Modifier)
            .statusBarsPadding().height(58.dp).padding(start = 70.dp, end = if (onShare != null) 70.dp else 20.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(title, style = Type.Title, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    Box(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Box(
            Modifier.align(Alignment.CenterStart).size(42.dp).clip(CircleShape)
                .background(Color(0x99090910)).border(1.dp, Color(0x14FFFFFF), CircleShape).pressable(0.88f, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", tint = Nf.Text, modifier = Modifier.size(22.dp)) }
        if (onShare != null) Box(
            Modifier.align(Alignment.CenterEnd).size(42.dp).clip(CircleShape)
                .background(Color(0x99090910)).border(1.dp, Color(0x14FFFFFF), CircleShape).pressable(0.88f, onClick = onShare),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Share, "Поделиться", tint = Nf.Text, modifier = Modifier.size(20.dp)) }
    }
}


/** Under the watch button, for an account without a subscription: video won't play until it's paid. */
@Composable
private fun NoSubscriptionHint() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nf.Amber.copy(alpha = 0.09f))
            .border(1.dp, Nf.Amber.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
            .pressable(0.98f) { scope.launch { app.neifur.player.openSubscription(ctx) } }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Lock, null, tint = Nf.Amber, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text("Видео по подписке Anime 365 — у аккаунта её нет", style = Type.Caption, color = Nf.Amber, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text("Оформить", style = Type.Label, color = Nf.Amber)
    }
}
