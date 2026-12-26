@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.neifur.ui.screens

import androidx.compose.foundation.pager.PagerState
import androidx.compose.animation.core.animate
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import app.neifur.AnimeStub
import app.neifur.Container
import app.neifur.OpenAnime
import app.neifur.data.a365.Episode
import app.neifur.core.UpdateCheckState
import app.neifur.core.UpdateInfo
import app.neifur.core.runCatchingCancellable
import app.neifur.core.userMessage
import app.neifur.data.CachedHomeFeed
import app.neifur.data.WatchEntry
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.a365.Series
import app.neifur.data.a365.WatchNextItem
import app.neifur.data.shikimori.Anime
import app.neifur.player.PlayerActivity
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import app.neifur.downloads.DownloadedAnime
import app.neifur.downloads.formatBytes
import app.neifur.nfViewModel
import app.neifur.seasonal.LocalWinterActive
import app.neifur.seasonal.SnowfallOverlay
import app.neifur.seasonal.WINTER_VIBE_MAL_IDS
import app.neifur.seasonal.WinterEvent
import app.neifur.seasonal.isWinterUiActive
import app.neifur.seasonal.wrappedTargetYear
import app.neifur.stub
import app.neifur.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Error(val message: String) : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
}

/** The Home rows, all from the Anime 365 catalog. */
data class HomeFeed(
    val ongoing: List<Series>,
    val popular: List<Series>,
    val thisYear: List<Series>,
    val movies: List<Series>,
    val winter: List<Series> = emptyList(),
)

abstract class PlaybackVm(protected val c: Container) : ViewModel() {
    val lists = c.lists.state
    val watchNext = c.lists.watchNext
    val downloads = c.downloads.state
    val history = c.historyState
    val picks = c.picksState
    var quickPlayBusyId by mutableStateOf<String?>(null)
        private set
    private var quickPlayJob: Job? = null

    fun quickPlay(
        ctx: Context,
        stub: AnimeStub,
        targetEpisodeNumber: Int? = null,
        targetEpisodeId: Long? = null,
        openFallback: () -> Unit,
    ) {
        if (quickPlayBusyId == stub.id) return
        quickPlayJob?.cancel()
        val offlineGroup = downloads.value.byAnime().firstOrNull { it.animeId == stub.id }
        val offlineMatch = offlineGroup?.episodes?.firstOrNull { ep ->
            if (targetEpisodeId != null) ep.episodeId == targetEpisodeId
            else targetEpisodeNumber != null && ep.episodeNumber == targetEpisodeNumber
        }
        val allowOfflineFallback = !c.online.value && targetEpisodeId == null && targetEpisodeNumber == null
        if (offlineGroup != null && (offlineMatch != null || allowOfflineFallback)) {
            playDownloaded(ctx, offlineGroup, startEpisodeId = offlineMatch?.episodeId, history = history.value)
            return
        }
        val pick = picks.value[stub.id]
        val seriesId = stub.id.toLongOrNull()
        if (seriesId == null || !c.online.value || (pick.isNullOrBlank() && targetEpisodeId == null)) {
            openFallback()
            return
        }
        val ownerGen = c.account.generation
        quickPlayBusyId = stub.id
        quickPlayJob = viewModelScope.launch {
            try {
                val series = runCatchingCancellable { c.a365.series(seriesId) }.getOrNull()
                if (!currentCoroutineContext().isActive || c.account.generation != ownerGen) return@launch
                val eps = series?.playable.orEmpty()
                if (eps.isEmpty() || (targetEpisodeId != null && eps.none { it.id == targetEpisodeId })) {
                    openFallback()
                    return@launch
                }
                val index = ContinuePlayTarget(targetEpisodeNumber ?: 0, targetEpisodeId).indexIn(eps)
                if (!currentCoroutineContext().isActive || c.account.generation != ownerGen) return@launch
                c.session = c.playback(series?.stub() ?: stub, eps, index, pick, null)
                ctx.startActivity(Intent(ctx, PlayerActivity::class.java))
            } finally {
                if (quickPlayBusyId == stub.id) quickPlayBusyId = null
            }
        }
    }
}

class HomeVm(c: Container) : PlaybackVm(c) {
    var refreshError by mutableStateOf<String?>(null)
        private set
    val feed = MutableStateFlow<Load<HomeFeed>>(Load.Loading)
    val schedule = MutableStateFlow<List<Anime>>(emptyList())
    var refreshing by mutableStateOf(false)
        private set
    /** Rows that already played their entrance: scrolling back to them must not replay it. */
    val appeared = HashSet<String>()
    val wrappedDismissed = c.wrappedDismissedState
    val updateState = c.updateState
    val dismissedUpdate = c.dismissedUpdateVersionState
    private var scheduleJob: Job? = null
    private var feedJob: Job? = null
    private var winterJob: Job? = null
    private var refreshedFromNetwork = false

    init {
        viewModelScope.launch {
            c.offlineCache.readHomeFeed()?.let { cached ->
                if (feed.value is Load.Loading) {
                    feed.value = Load.Ready(HomeFeed(cached.ongoing, cached.popular, cached.thisYear, cached.movies, cached.winter))
                }
            }
            load()
        }
        loadSchedule(force = false)
        // The catalog failed for lack of a network (or we only showed offline snapshot): reload once connected.
        viewModelScope.launch {
            c.online.collect {
                if (it && (feed.value is Load.Error || !refreshedFromNetwork)) {
                    load()
                    loadSchedule(force = false)
                }
            }
        }
        viewModelScope.launch {
            c.lists.state
                .filter { it.loaded }
                .map { st ->
                    st.titles.values
                        .filter { it.airing && (it.status == ListStatus.Watching || it.status == ListStatus.Planned) }
                        .mapNotNull { it.series?.myAnimeListId?.takeIf { id -> id > 0L } }
                        .distinct()
                        .sorted()
                }
                .distinctUntilChanged()
                .collect { malIds ->
                    if (malIds.isNotEmpty()) loadSchedule(force = false)
                }
        }
    }

    /** New episodes come out while the app sits in the background: reread the lists when Home shows up again. */
    fun refreshLists(force: Boolean = false) {
        if (force) c.lists.refresh() else c.lists.refreshIfStale()
    }

    fun forgetHistory(animeId: String) = viewModelScope.launch { c.prefs.removeFromHistory(animeId) }
    fun dismissWrapped() = viewModelScope.launch { c.prefs.setWrappedDismissed(true) }
    fun dismissUpdate(version: String) = viewModelScope.launch { c.prefs.setDismissedUpdateVersion(version) }

    fun loadSchedule(force: Boolean = false) {
        scheduleJob?.cancel()
        scheduleJob = viewModelScope.launch {
            if (!force && schedule.value.isEmpty()) {
                c.shikimori.cachedSchedule()?.takeIf { it.isNotEmpty() }?.let { schedule.value = it }
            }
            val extra = c.lists.state.value.titles.values
                .filter { it.airing && (it.status == ListStatus.Watching || it.status == ListStatus.Planned) }
                .mapNotNull { it.series?.myAnimeListId?.takeIf { id -> id > 0L } }
            app.neifur.core.runCatchingCancellable { c.shikimori.ongoingSchedule(extra, forceRefresh = force) }
                .onSuccess { schedule.value = it }
        }
    }

    fun ensureWinterLoaded() {
        val ready = (feed.value as? Load.Ready)?.value ?: return
        if (ready.winter.isNotEmpty() || winterJob?.isActive == true) return
        val today = LocalDate.now()
        if (!isWinterUiActive(c.winterEnabledState.value, c.labsState.value.winterOverride, today = today)) return
        winterJob = viewModelScope.launch {
            val loadedWinter = runCatchingCancellable { c.a365.byMyAnimeListIds(WINTER_VIBE_MAL_IDS) }
                .getOrDefault(emptyList())
            if (loadedWinter.isEmpty()) return@launch
            val current = (feed.value as? Load.Ready)?.value ?: return@launch
            val updated = current.copy(winter = loadedWinter)
            feed.value = Load.Ready(updated)
            c.offlineCache.writeHomeFeed(
                CachedHomeFeed(
                    updatedAt = System.currentTimeMillis(),
                    ongoing = updated.ongoing,
                    popular = updated.popular,
                    thisYear = updated.thisYear,
                    movies = updated.movies,
                    winter = updated.winter,
                )
            )
        }
    }

    fun load(pull: Boolean = false) {
        if (refreshing) return
        refreshError = null
        feedJob?.cancel()
        val hasReady = feed.value is Load.Ready
        refreshing = (pull && hasReady) || feed.value is Load.Error
        feedJob = viewModelScope.launch {
            runCatchingCancellable {
                coroutineScope {
                    val today = LocalDate.now()
                    val releasesYear = homeNewReleasesYear(today)
                    val winterOn = isWinterUiActive(
                        c.winterEnabledState.value,
                        c.labsState.value.winterOverride,
                        today = today,
                    )
                    val prevFeed = (feed.value as? Load.Ready)?.value
                    val ongoingDef = async { runCatchingCancellable { c.a365.catalog(airing = true, limit = 30) } }
                    val popularDef = async { runCatchingCancellable { c.a365.catalog(limit = 24) } }
                    val thisYearDef = async { runCatchingCancellable { c.a365.catalog(year = releasesYear, limit = 24) } }
                    val moviesDef = async { runCatchingCancellable { c.a365.catalog(type = "movie", limit = 24) } }
                    val winterDef = async {
                        if (winterOn) {
                            runCatchingCancellable { c.a365.byMyAnimeListIds(WINTER_VIBE_MAL_IDS) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    val ongoingRes = ongoingDef.await()
                    val popularRes = popularDef.await()
                    val thisYearRes = thisYearDef.await()
                    val moviesRes = moviesDef.await()
                    val winterList = winterDef.await()
                    val anySucceeded = ongoingRes.isSuccess || popularRes.isSuccess || thisYearRes.isSuccess || moviesRes.isSuccess
                    if (!anySucceeded) {
                        throw (ongoingRes.exceptionOrNull()
                            ?: popularRes.exceptionOrNull()
                            ?: thisYearRes.exceptionOrNull()
                            ?: moviesRes.exceptionOrNull()
                            ?: IllegalStateException("Не удалось загрузить главную"))
                    }
                    HomeFeed(
                        ongoing = ongoingRes.getOrNull() ?: prevFeed?.ongoing.orEmpty(),
                        popular = popularRes.getOrNull() ?: prevFeed?.popular.orEmpty(),
                        thisYear = thisYearRes.getOrNull()?.filterNot { it.airing } ?: prevFeed?.thisYear.orEmpty(),
                        movies = moviesRes.getOrNull() ?: prevFeed?.movies.orEmpty(),
                        winter = if (winterList.isNotEmpty()) winterList else prevFeed?.winter.orEmpty(),
                    )
                }
            }.fold(
                { loaded ->
                    refreshedFromNetwork = true
                    feed.value = Load.Ready(loaded)
                    viewModelScope.launch {
                        c.offlineCache.writeHomeFeed(
                            CachedHomeFeed(
                                updatedAt = System.currentTimeMillis(),
                                ongoing = loaded.ongoing,
                                popular = loaded.popular,
                                thisYear = loaded.thisYear,
                                movies = loaded.movies,
                                winter = loaded.winter,
                            )
                        )
                    }
                },
                { if (hasReady) refreshError = it.userMessage() else feed.value = Load.Error(it.userMessage()) },
            )
            refreshing = false
        }
    }
}

internal fun homeNewReleasesYear(today: LocalDate): Int =
    if (today.monthValue <= 3) today.year - 1 else today.year

internal fun filterWatchNextForHome(
    items: List<WatchNextItem>,
    listed: Map<Long, ListedTitle> = emptyMap(),
    listsLoaded: Boolean = false,
): List<WatchNextItem> = items.filter { item ->
    item.listStatus == ListStatus.Watching && (!listsLoaded || listed[item.series.id]?.status == ListStatus.Watching)
}

/** Filters out fully finished / dropped titles from "Продолжить просмотр" while keeping full watch history intact. */
internal fun filterContinueWatching(history: List<WatchEntry>, listed: Map<Long, ListedTitle>): List<WatchEntry> =
    history.distinctBy { it.animeId }
        .filterNot { e ->
            val t = e.animeId.toLongOrNull()?.let { listed[it] } ?: return@filterNot false
            if (t.status == ListStatus.Completed || t.status == ListStatus.Dropped) return@filterNot true
            val total = t.total
            !t.airing && total != null && total > 0 && (t.entry.watched >= total || (e.finished && e.episode >= total))
        }
        .take(12)

@Composable
fun HomeScreen(
    open: OpenAnime,
    scrollTopSignal: Int = 0,
    onSearch: () -> Unit,
    onDownloads: () -> Unit = {},
    onSchedule: () -> Unit = {},
    onWatchNext: () -> Unit = {},
    onOpenWrapped: () -> Unit = {},
) {
    val vm = nfViewModel { HomeVm(it) }
    val ctx = LocalContext.current
    val haptics = rememberNfHaptics()
    val winterActive = LocalWinterActive.current
    val feed by vm.feed.collectAsStateWithLifecycle()
    val scheduleRaw by vm.schedule.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val picks by vm.picks.collectAsStateWithLifecycle()
    val lists by vm.lists.collectAsStateWithLifecycle()
    val watchNext by vm.watchNext.collectAsStateWithLifecycle()
    val wrappedDismissed by vm.wrappedDismissed.collectAsStateWithLifecycle()
    val updateState by vm.updateState.collectAsStateWithLifecycle()
    val dismissedUpdate by vm.dismissedUpdate.collectAsStateWithLifecycle()
    val pendingUpdate = (updateState as? UpdateCheckState.Available)?.info?.takeIf { it.version != dismissedUpdate }
    var showUpdateSheet by remember { mutableStateOf<UpdateInfo?>(null) }
    val cont = remember(history, lists.titles) { filterContinueWatching(history, lists.titles) }
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val offlineGroups = remember(downloads.items) { downloads.byAnime() }
    val offlineAnimeIds = remember(offlineGroups) { offlineGroups.mapTo(HashSet()) { it.animeId } }
    val watchNextItems = remember(watchNext, lists.titles, lists.loaded) {
        filterWatchNextForHome(watchNext, lists.titles, lists.loaded)
    }
    val marks = remember(lists.titles) { lists.titles.mapValues { it.value.status } }
    val zone = remember { ZoneId.systemDefault() }
    var now by remember { mutableStateOf(ZonedDateTime.now(zone)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            now = ZonedDateTime.now(zone)
        }
    }
    val today = remember(now) { now.toLocalDate() }
    val wrappedYear = remember(today) { wrappedTargetYear(today) }
    val hasWatchedActivity = remember(lists.titles) {
        lists.titles.values.any {
            it.entry.watched > 0 || it.status == ListStatus.Completed || it.status == ListStatus.Watching
        }
    }
    LaunchedEffect(winterActive, feed is Load.Ready) {
        if (winterActive && feed is Load.Ready) {
            vm.ensureWinterLoaded()
        }
    }
    val todayAiring = remember(scheduleRaw, lists.titles, today) {
        if (scheduleRaw.isEmpty()) emptyList()
        else {
            val byMal = lists.titles.values.mapNotNull { t ->
                t.series?.myAnimeListId?.takeIf { it > 0L }?.let { it to t }
            }.toMap()
            buildWeeklySchedule(scheduleRaw, byMal, zone, today)[today].orEmpty()
                .filter { it.status == ListStatus.Watching }
        }
    }
    val todayUpcoming = remember(todayAiring, now) {
        todayAiring.filter { it.airAt.isAfter(now) }
    }
    LifecycleResumeEffect(Unit) {
        now = ZonedDateTime.now(zone)
        vm.refreshLists()
        onPauseOrDispose {}
    }
    val listState = rememberLazyListState()
    var handledScrollTop by rememberSaveable { mutableIntStateOf(scrollTopSignal) }
    LaunchedEffect(scrollTopSignal) {
        if (handledScrollTop != scrollTopSignal) {
            handledScrollTop = scrollTopSignal
            listState.returnToTop()
        }
    }
    val layout = rememberScreenLayout()
    val heroStyle = LocalAppearance.current.homeHero
    val padH = layout.horizontalPadding
    var quick by remember { mutableStateOf<Triple<AnimeStub, Series?, Boolean>?>(null) }
    var quickOrigin by remember { mutableStateOf("home") }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) { if (notice != null) { delay(2800); notice = null } }
    var hatBounceTrigger by remember { mutableIntStateOf(0) }
    val showQuick: (AnimeStub, Series?, String, Boolean) -> Unit = { stub, series, origin, fromHistory ->
        quickOrigin = origin
        quick = Triple(stub, series, fromHistory)
    }

    val light = remember(heroStyle) { AmbientLight() }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(
        Modifier.fillMaxSize().background(Nf.Ink).drawBehind {
            // Light from the open slide spills over the rows below it and leaves together with the banner.
            val color = light.color ?: return@drawBehind
            val spacer = (statusTop + 64.dp).toPx()
            val scrolled = when (listState.firstVisibleItemIndex) {
                0 -> listState.firstVisibleItemScrollOffset.toFloat()
                1 -> if (heroStyle == HomeHeroStyle.Showcase) spacer + listState.firstVisibleItemScrollOffset else Float.MAX_VALUE
                else -> Float.MAX_VALUE
            }
            val edge = if (heroStyle == HomeHeroStyle.Showcase) spacer + 150.dp.toPx() else heroHeight(layout).toPx() * 0.94f
            drawAmbient(color, edge - scrolled)
        },
    ) {
        val f = feed
        NfPullToRefreshBox(
            isRefreshing = vm.refreshing || (lists.loading && lists.loaded),
            onRefresh = { vm.load(pull = true); vm.refreshLists(force = true); vm.loadSchedule(force = true) },
            indicatorTopPadding = statusTop + 66.dp,
            refreshError = if (f is Load.Ready) lists.error ?: lists.queueError ?: vm.refreshError else null,
            modifier = Modifier.fillMaxSize(),
        ) {
            when (f) {
                // Nothing to show at all: the full message. With downloaded episodes or watch history, keep them reachable.
                is Load.Error -> if (cont.isEmpty() && offlineGroups.isEmpty()) Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    EmptyState(
                        "Не получилось загрузить каталог", f.message, Icons.Rounded.WifiOff,
                        Modifier.padding(bottom = bottomBarContentPadding(24.dp)), action = "Повторить", onAction = vm::load,
                    )
                } else LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = bottomBarContentPadding()),
                    modifier = Modifier.fillMaxSize().statusBarsPadding().padding(top = 60.dp),
                ) {
                    item(key = "offline") { OfflineCard(f.message, padH, vm::load) }
                    if (offlineGroups.isNotEmpty()) item(key = "offline-downloads") {
                        OfflineDownloadsRow(
                            groups = offlineGroups,
                            padH = padH,
                            onPlay = { playDownloaded(ctx, it, history = history) },
                            onAll = onDownloads,
                        )
                    }
                    if (cont.isNotEmpty()) item(key = "continue") {
                        ContinueRow(
                            entries = cont,
                            listed = lists.titles,
                            picks = picks,
                            offlineAnimeIds = offlineAnimeIds,
                            busyId = vm.quickPlayBusyId,
                            padH = padH,
                            open = open,
                            onQuickPlay = { e, target ->
                                val stub = AnimeStub(e.animeId, e.title, e.poster)
                                vm.quickPlay(
                                    ctx, stub,
                                    targetEpisodeNumber = target.episodeNumber,
                                    targetEpisodeId = target.episodeId,
                                ) { open(stub, "continue") }
                            },
                            onLongPress = { s -> showQuick(s, null, "continue", true) },
                        )
                    }
                }
                else -> {
                    val data = (f as? Load.Ready)?.value
                    val heroItems = remember(data?.ongoing, heroStyle) { data?.let { homeHeroItems(it.ongoing, heroStyle) } }
                    val ongoingRow = remember(data?.ongoing, heroStyle) { data?.let { homeOngoingRow(it.ongoing, heroStyle) } }
                    val winterRow = remember(winterActive, data?.winter, data?.ongoing) {
                        if (winterActive) filterWinterSeasonRow(data?.winter, data?.ongoing) else emptyList()
                    }
                    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = bottomBarContentPadding())) {
                        when (heroStyle) {
                            HomeHeroStyle.Poster -> item(key = "hero", contentType = "hero") {
                                val heroVisible by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
                                if (data == null) HeroSkeleton(layout) else Hero(
                                    heroItems.orEmpty(), visible = heroVisible, layout = layout, light = light,
                                    scroll = { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 0f },
                                    open = open,
                                ) { a -> showQuick(a.stub(), a, "hero", false) }
                            }
                            HomeHeroStyle.Showcase -> {
                                item(key = "hero-clearance", contentType = "spacer") {
                                    Spacer(Modifier.statusBarsPadding().height(64.dp))
                                }
                                item(key = "hero", contentType = "hero") {
                                    val heroVisible by remember { derivedStateOf { listState.firstVisibleItemIndex <= 1 } }
                                    if (data == null) ShowcaseHeroSkeleton(layout) else ShowcaseHero(heroItems.orEmpty(), visible = heroVisible, layout = layout, light = light, open = open) { a -> showQuick(a.stub(), a, "hero", false) }
                                }
                            }
                            HomeHeroStyle.None -> item(key = "hero-clearance", contentType = "spacer") {
                                Spacer(Modifier.statusBarsPadding().height(60.dp))
                            }
                        }

                        if (cont.isNotEmpty()) item(key = "continue", contentType = "continue") {
                            Reveal("continue", 0, vm.appeared) {
                                ContinueRow(
                                    entries = cont,
                                    listed = lists.titles,
                                    picks = picks,
                                    offlineAnimeIds = offlineAnimeIds,
                                    busyId = vm.quickPlayBusyId,
                                    padH = padH,
                                    open = open,
                                    onQuickPlay = { e, target ->
                                        val stub = AnimeStub(e.animeId, e.title, e.poster)
                                        vm.quickPlay(
                                            ctx, stub,
                                            targetEpisodeNumber = target.episodeNumber,
                                            targetEpisodeId = target.episodeId,
                                        ) { open(stub, "continue") }
                                    },
                                    onLongPress = { s -> showQuick(s, null, "continue", true) },
                                )
                            }
                        }
                        if (pendingUpdate != null) {
                            item(key = "app-update", contentType = "app-update") {
                                Box(Modifier.animateItem().padding(top = 12.dp)) {
                                    UpdateBannerCard(
                                        info = pendingUpdate,
                                        padH = padH,
                                        onOpen = { showUpdateSheet = pendingUpdate },
                                        onDismiss = {
                                            haptics.tick()
                                            vm.dismissUpdate(pendingUpdate.version)
                                        },
                                    )
                                }
                            }
                        }
                        if (winterActive && lists.loaded && !wrappedDismissed && hasWatchedActivity) {
                            item(key = "wrapped-invite", contentType = "wrapped-invite") {
                                Box(Modifier.animateItem()) {
                                    WrappedInviteCard(
                                        year = wrappedYear,
                                        padH = padH,
                                        onOpen = onOpenWrapped,
                                        onDismiss = {
                                            haptics.tick()
                                            vm.dismissWrapped()
                                        },
                                    )
                                }
                            }
                        }
                        if (todayUpcoming.isNotEmpty()) item(key = "today", contentType = "today") {
                            Reveal("today", 1, vm.appeared) {
                                TodayTickerCard(todayUpcoming, now, padH, open, onSchedule) { s -> showQuick(s, null, "today", false) }
                            }
                        }
                        if (watchNext.isNotEmpty()) item(key = "watch-next", contentType = "watch-next") {
                            Reveal("watch-next", 2, vm.appeared) {
                                WatchNextRow(
                                    onAll = onWatchNext,
                                    items = watchNextItems,
                                    listed = lists.titles,
                                    picks = picks,
                                    offlineAnimeIds = offlineAnimeIds,
                                    busyId = vm.quickPlayBusyId,
                                    layout = layout,
                                    open = open,
                                    onQuickPlay = { item, stub ->
                                        vm.quickPlay(
                                            ctx = ctx,
                                            stub = stub,
                                            targetEpisodeNumber = item.episode.number.takeIf { it > 0 },
                                            targetEpisodeId = item.episode.id,
                                        ) { open(stub, "watch-next") }
                                    },
                                    onLongPress = { stub, series -> showQuick(stub, series, "watch-next", false) },
                                )
                            }
                        }
                        val rows = buildList {
                            add("ongoing" to "Сейчас выходит")
                            if (winterRow.isNotEmpty()) {
                                add("winter" to "Зимнее настроение")
                            }
                            add("year" to "Новинки года")
                            add("popular" to "Самое популярное")
                            add("movies" to "Полнометражные")
                        }
                        rows.forEachIndexed { i, (key, title) ->
                            item(key = key, contentType = "row") {
                                val list = when (key) {
                                    "ongoing" -> ongoingRow
                                    "winter" -> winterRow
                                    "year" -> data?.thisYear
                                    "popular" -> data?.popular
                                    else -> data?.movies
                                }
                                Reveal(key, i + 3, vm.appeared, ready = list != null) {
                                    AnimeRow(
                                        title = title,
                                        key = key,
                                        list = list,
                                        marks = marks,
                                        layout = layout,
                                        open = open,
                                        seasonalBadge = key == "winter",
                                    ) { a -> showQuick(a.stub(), a, key, false) }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top bar: clear while the page is at the top, solid once content scrolls under it.
        val density = LocalDensity.current
        val barStartPx = remember(density, heroStyle) { if (heroStyle == HomeHeroStyle.Poster) with(density) { 80.dp.toPx() } else 0f }
        val barSpanPx = remember(density) { with(density) { 180.dp.toPx() } }
        val barFadePx = remember(density, heroStyle) { if (heroStyle == HomeHeroStyle.Poster) barSpanPx else with(density) { 32.dp.toPx() } }
        val topSpacerPx = remember(density) { with(density) { 88.dp.toPx() } }
        val barAlpha by remember(barStartPx, barFadePx) {
            derivedStateOf {
                if (listState.firstVisibleItemIndex > 0) 1f
                else ((listState.firstVisibleItemScrollOffset - barStartPx) / barFadePx).coerceIn(0f, 1f)
            }
        }
        val snowAlpha by remember(barSpanPx, topSpacerPx, heroStyle) {
            derivedStateOf {
                val approxScroll = when {
                    listState.firstVisibleItemIndex == 0 -> listState.firstVisibleItemScrollOffset.toFloat()
                    heroStyle != HomeHeroStyle.Poster && listState.firstVisibleItemIndex == 1 ->
                        topSpacerPx + listState.firstVisibleItemScrollOffset.toFloat()
                    else -> barSpanPx
                }
                (1f - approxScroll / barSpanPx).coerceIn(0f, 1f)
            }
        }
        val inkColor = Nf.Ink
        val effectiveBarAlpha = if (f !is Load.Ready) 1f else barAlpha
        val actionBg = if (heroStyle == HomeHeroStyle.Poster) lerp(Color(0x33000000), Nf.Surface, effectiveBarAlpha) else Nf.Surface
        val actionBorder = if (heroStyle == HomeHeroStyle.Poster) lerp(Color.Transparent, Nf.Line, effectiveBarAlpha) else Nf.Line
        Box(
            Modifier.fillMaxWidth()
                .then(
                    if (heroStyle == HomeHeroStyle.Poster) Modifier.background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent)))
                    else Modifier
                )
                // Read while drawing: the bar's fade follows the scroll without recomposing on every frame.
                .drawBehind { drawTopBar(inkColor, barAlpha) }
                .clipToBounds(),
        ) {
            if (winterActive) {
                SnowfallOverlay(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = snowAlpha },
                    count = 14,
                    maxAlpha = 0.44f,
                    fadeOutBottom = true,
                    active = snowAlpha > 0.01f,
                )
            }
            Box(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = padH, vertical = 10.dp),
            ) {
                Wordmark(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .then(
                            if (winterActive) Modifier.clickable(remember { MutableInteractionSource() }, indication = null) {
                                hatBounceTrigger++
                                haptics.tick()
                            } else Modifier
                        ),
                    hatBounceTrigger = hatBounceTrigger,
                )
                Row(
                    Modifier.align(Alignment.CenterEnd),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(actionBg)
                            .border(1.dp, actionBorder, CircleShape)
                            .pressable(0.9f, onClick = onSchedule),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, "Расписание", tint = Nf.Text, modifier = Modifier.size(20.dp))
                        if (todayAiring.isNotEmpty()) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(7.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Nf.Mint),
                            )
                        }
                    }
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(actionBg)
                            .border(1.dp, actionBorder, CircleShape)
                            .pressable(0.9f, onClick = onSearch),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Search, "Поиск", tint = Nf.Text, modifier = Modifier.size(22.dp)) }
                }
            }
        }

        NfToast(
            message = notice,
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp).padding(bottom = bottomBarContentPadding(6.dp)),
        )
    }

    quick?.let { (stub, series, fromHistory) ->
        QuickAnimeSheet(
            stub = stub,
            series = series,
            onDismiss = { quick = null },
            onOpen = { open(stub, quickOrigin) },
            onNotice = { notice = it },
            onForgetHistory = if (fromHistory) ({ vm.forgetHistory(stub.id) }) else null,
        )
    }
    showUpdateSheet?.let { info ->
        UpdateDetailsSheet(info = info, onDismiss = { showUpdateSheet = null })
    }
}

/** The catalog didn't load, but what's watched here is still below: a compact note instead of a full-screen error. */
@Composable
private fun OfflineCard(message: String, padH: androidx.compose.ui.unit.Dp, retry: () -> Unit) {
    Row(
        Modifier.padding(horizontal = padH).padding(top = 12.dp, bottom = 8.dp).widthIn(max = 680.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Nf.Surface).border(1.dp, Nf.Line, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Nf.Ink), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.WifiOff, null, tint = Nf.TextDim, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Каталог не загрузился", style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text)
            Text(message, style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            "Повторить", style = Type.Label, color = Nf.Text,
            modifier = Modifier.clip(CircleShape).background(Nf.SurfaceHi).pressable(0.95f, onClick = retry).padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}

/** Shown right under OfflineCard when the network is down: one tap launches any downloaded anime straight in the player. */
@Composable
private fun OfflineDownloadsRow(groups: List<DownloadedAnime>, padH: androidx.compose.ui.unit.Dp, onPlay: (DownloadedAnime) -> Unit, onAll: () -> Unit) {
    Column(Modifier.padding(top = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = padH), verticalAlignment = Alignment.CenterVertically) {
            Text("Доступно офлайн", style = Type.Section, color = Nf.Text, modifier = Modifier.weight(1f))
            Text(
                "Все загрузки", style = Type.Label, color = Nf.Violet,
                modifier = Modifier.clip(CircleShape).pressable(0.94f, onClick = onAll).padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(groups, key = { it.animeId }) { anime ->
                val n = anime.episodes.size
                Row(
                    Modifier.width(268.dp).clip(RoundedCornerShape(20.dp)).background(Nf.Surface)
                        .border(1.dp, Nf.Mint.copy(alpha = 0.22f), RoundedCornerShape(20.dp))
                        .pressable { onPlay(anime) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PosterImage(anime.poster, Modifier.width(54.dp).aspectRatio(0.7f).clip(RoundedCornerShape(12.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(anime.title, style = Type.Label, color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.DownloadDone, null, tint = Nf.Mint, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "$n ${plural(n, "серия", "серии", "серий")} · ${formatBytes(anime.totalBytes)}",
                                style = Type.Caption, color = Nf.Mint, maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Nf.Mint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, "Смотреть офлайн", tint = Nf.Mint, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}

private fun heroHeight(layout: ScreenLayout) = if (layout.isTablet) {
    (layout.heightDp * 0.54f).coerceIn(380f, 470f).dp
} else {
    (layout.heightDp * 0.66f).dp
}

private const val HeroHoldMs = 6500

@Composable
private fun rememberHeroPager(count: Int): PagerState {
    val start = remember(count) { if (count > 1) (Int.MAX_VALUE / 2).let { it - (it % count) } else 0 }
    return rememberPagerState(initialPage = start) { if (count > 1) Int.MAX_VALUE else count }
}

/**
 * Turns the slides while Home is resumed, the banner is on screen and nobody is dragging it. Returns how much of
 * the current slide's time has passed. It moves in small steps on purpose: that looks continuous on a short
 * indicator without redrawing the screen at the display's full rate.
 */
@Composable
private fun rememberHeroAutoplay(pager: PagerState, count: Int, visible: Boolean, turnMs: Int): FloatState {
    val progress = remember { mutableFloatStateOf(0f) }
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(pager, count, visible, dragged, lifecycle) {
        progress.floatValue = 0f
        if (count <= 1 || !visible || dragged) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // If a previous transition was cut short mid-flight (tab switch or scroll away), snap cleanly at once.
            if (!pager.isScrollInProgress && pager.currentPageOffsetFraction != 0f) pager.scrollToPage(pager.currentPage)
            while (true) {
                for (step in 0 until HeroHoldMs / 100) {
                    progress.floatValue = step * 100f / HeroHoldMs
                    delay(100)
                }
                progress.floatValue = 0f
                if (!pager.isScrollInProgress) {
                    pager.animateScrollToPage(pager.currentPage + 1, animationSpec = tween(turnMs, easing = NfMotion.EaseEmphasized))
                }
            }
        }
    }
    return progress
}

/** Each slide's own colour; [light] gets the blend for wherever the pager is, mid-swipe included. */
@Composable
private fun rememberSlideColors(items: List<Series>, pager: PagerState, light: AmbientLight): List<Color> {
    val ctx = LocalContext.current
    val fallback = Nf.Violet
    val enabled = LocalAppearance.current.dynamicDetailAccent
    val urls = remember(items) { items.map { app.neifur.data.shikimori.usablePoster(it.posterUrl ?: it.posterUrlSmall) } }
    val colors = remember(urls, enabled, fallback) {
        urls.map { (if (enabled) cachedPosterAccent(it) else null) ?: fallback }.toMutableStateList()
    }
    LaunchedEffect(colors) {
        if (enabled) urls.forEachIndexed { i, url ->
            // Asked of the list, not the cache: another card may have found the colour a moment ago.
            if (url != null && colors[i] == fallback) launch {
                val found = posterAccent(ctx, url) ?: return@launch
                animate(0f, 1f, animationSpec = tween(700)) { t, _ -> colors[i] = lerp(fallback, found, t) }
            }
        }
    }
    LaunchedEffect(colors, pager) {
        // Page numbers of the endless pager are far beyond Float precision, so wrap them before adding the fraction.
        snapshotFlow { blendSlides(colors.toList(), pager.currentPage % items.size + pager.currentPageOffsetFraction) }
            .collect { light.color = it }
    }
    return colors
}

/** Slide marks; the open one is a small timer that fills until the next slide. */
@Composable
private fun HeroDots(count: Int, active: Int, progress: FloatState, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        val on = Nf.Text
        repeat(count) { i ->
            val open = i == active
            val w by animateDpAsState(if (open) 30.dp else 6.dp, tween(NfMotion.Slow, easing = NfMotion.EaseEmphasized), label = "dot")
            Box(
                Modifier.height(4.dp).width(w).clip(CircleShape).background(on.copy(alpha = 0.26f)).drawBehind {
                    if (open) drawRoundRect(
                        on, size = androidx.compose.ui.geometry.Size(size.height + (size.width - size.height) * progress.floatValue, size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2),
                    )
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Hero(
    items: List<Series>, visible: Boolean, layout: ScreenLayout, light: AmbientLight, scroll: () -> Float,
    open: OpenAnime, onLongPress: (Series) -> Unit = {},
) {
    if (items.isEmpty()) return
    val height = heroHeight(layout)
    val padH = layout.horizontalPadding
    val pager = rememberHeroPager(items.size)
    val progress = rememberHeroAutoplay(pager, items.size, visible, turnMs = 720)
    val colors = rememberSlideColors(items, pager, light)
    Box(Modifier.fillMaxWidth().height(height)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
            val a = items[page % items.size]
            val isCurrent = page == pager.currentPage
            Box(Modifier.fillMaxSize().clipToBounds().pressable(0.985f, onLongClick = { onLongPress(a) }) { open(a.stub(), "hero") }) {
                if (layout.isTablet) {
                    // Wide screens: ambient blurred backdrop + crisp full vertical poster on the right, so characters are never brutally cropped.
                    Box(Modifier.fillMaxSize().dissolveBottom(0.55f)) {
                        PosterImage(
                            a.posterUrl,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                                translationX = offset * size.width * 0.24f
                                scaleX = 1.28f; scaleY = 1.28f
                            }.blur(38.dp).alpha(0.52f),
                        )
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.horizontalGradient(
                                    0f to Nf.Ink.copy(alpha = 0.88f),
                                    0.55f to Nf.Ink.copy(alpha = 0.52f),
                                    1f to Nf.Ink.copy(alpha = 0.22f),
                                )
                            )
                        )
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.verticalGradient(
                                    0f to Nf.Ink.copy(alpha = 0.45f), 0.35f to Color.Transparent,
                                    0.78f to Nf.Ink.copy(alpha = 0.78f), 1f to Nf.Ink,
                                )
                            )
                        )
                    }
                    val posterShape = RoundedCornerShape(22.dp)
                    val posterH = (height - 122.dp).coerceIn(220.dp, 320.dp)
                    Row(
                        Modifier.fillMaxSize().statusBarsPadding()
                            .padding(start = padH, end = padH + 8.dp, top = 54.dp, bottom = 46.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        HeroMeta(
                            a = a,
                            accent = colors[page % items.size],
                            open = open,
                            titleSize = 30.sp,
                            modifier = Modifier.weight(1f).padding(end = 36.dp).widthIn(max = 560.dp)
                                .graphicsLayer {
                                    val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                                    alpha = 1f - (offset.absoluteValue * 1.6f).coerceIn(0f, 1f)
                                    translationX = -offset * 52.dp.toPx()
                                },
                        )
                        PosterImage(
                            a.posterUrl,
                            modifier = Modifier
                                .graphicsLayer {
                                    val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                                    alpha = 1f - (offset.absoluteValue * 1.2f).coerceIn(0f, 1f)
                                    translationX = offset * 48.dp.toPx()
                                }
                                .then(if (isCurrent) Modifier.sharedPoster("poster/hero/${a.id}", posterShape) else Modifier)
                                .height(posterH).aspectRatio(0.7f)
                                .shadow(28.dp, posterShape, ambientColor = Nf.Violet, spotColor = Color.Black)
                                .clip(posterShape).border(1.dp, Color(0x26FFFFFF), posterShape),
                        )
                    }
                } else {
                    // The artwork dissolves into the light it casts instead of ending in a black band.
                    Box(Modifier.fillMaxSize().dissolveBottom(0.58f)) {
                        PosterImage(
                            a.posterUrl,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                                // Parallax in both directions while staying sharp at 1.0x scale when at rest.
                                translationX = offset * size.width * 0.28f
                                translationY = scroll() * 0.32f
                                val s = 1f + offset.absoluteValue * 0.04f
                                scaleX = s; scaleY = s
                            },
                        )
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent, 0.36f to Color.Transparent,
                                    0.70f to Nf.Ink.copy(alpha = 0.72f), 1f to Nf.Ink.copy(alpha = 0.86f),
                                )
                            )
                        )
                    }
                    HeroMeta(
                        a = a,
                        accent = colors[page % items.size],
                        open = open,
                        titleSize = Type.Hero.fontSize,
                        modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp).padding(bottom = 44.dp)
                            .graphicsLayer {
                                val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                                val away = (scroll() / (height.toPx() * 0.6f)).coerceIn(0f, 1f)
                                alpha = (1f - (offset.absoluteValue * 1.6f).coerceIn(0f, 1f)) * (1f - away)
                                translationX = -offset * 60.dp.toPx()
                            },
                    )
                }
            }
        }
        if (items.size > 1) HeroDots(items.size, pager.currentPage % items.size, progress, Modifier.align(Alignment.BottomStart).padding(start = padH, bottom = 18.dp))
    }
}

@Composable
private fun HeroMeta(a: Series, accent: Color, open: OpenAnime, titleSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier) {
    Column(modifier) {
        Text("СЕЙЧАС ВЫХОДИТ", style = Type.Overline, color = accent)
        Spacer(Modifier.height(8.dp))
        Text(
            a.title,
            style = Type.Hero.copy(fontSize = titleSize, lineHeight = titleSize * 1.18f),
            color = Nf.Text, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        val genres = a.genres.orEmpty().take(3).joinToString(" · ") { it.title }
        val eps = if (a.numberOfEpisodes > 0) "${a.numberOfEpisodes} эп." else null
        Text(
            listOfNotNull(genres.takeIf { it.isNotBlank() }, eps).joinToString("  •  "),
            style = Type.Label, color = Nf.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(CircleShape).background(Nf.Text).pressable { open(a.stub(), "hero") }
                    .padding(start = 14.dp, end = 20.dp, top = 11.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Nf.Ink, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(6.dp))
                Text("Смотреть", style = Type.Title.copy(fontSize = 15.sp), color = Nf.Ink)
            }
            formatScore(a.score)?.let { s ->
                Spacer(Modifier.width(14.dp))
                Icon(Icons.Rounded.Star, null, tint = Nf.Amber, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text(s, style = Type.Title, color = Nf.Text)
            }
        }
    }
}

@Composable
private fun HeroSkeleton(layout: ScreenLayout) {
    Box(Modifier.fillMaxWidth().height(heroHeight(layout))) {
        Box(Modifier.fillMaxSize().shimmer())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Nf.Ink)))
    }
}

/**
 * Compact showcase carousel: crisp vertical poster paired with an ambient blurred backdrop so low-res covers stay sharp
 * while leaving "Continue watching" visible above the fold.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShowcaseHero(
    items: List<Series>,
    visible: Boolean,
    layout: ScreenLayout,
    light: AmbientLight,
    open: OpenAnime,
    onLongPress: (Series) -> Unit = {},
) {
    if (items.isEmpty()) return
    val padH = layout.horizontalPadding
    val cardHeight = if (layout.isTablet) 220.dp else 198.dp
    val posterWidth = if (layout.isTablet) 122.dp else 108.dp
    val cardShape = RoundedCornerShape(26.dp)
    val posterShape = RoundedCornerShape(16.dp)
    val pager = rememberHeroPager(items.size)
    val progress = rememberHeroAutoplay(pager, items.size, visible, turnMs = 680)
    val colors = rememberSlideColors(items, pager, light)
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        HorizontalPager(
            state = pager,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val a = items[page % items.size]
            val isCurrent = page == pager.currentPage
            val rawOffset = (pager.currentPage - page) + pager.currentPageOffsetFraction
            val absOffset = rawOffset.absoluteValue.coerceIn(0f, 1f)
            val accent = colors[page % items.size]
            val accentEnd = Nf.AccentEnd
            val surface = Nf.Surface
            Box(
                Modifier
                    .padding(horizontal = padH)
                    .fillMaxWidth()
                    .height(cardHeight)
                    .graphicsLayer {
                        val s = 1f - 0.035f * absOffset
                        scaleX = s
                        scaleY = s
                        alpha = 1f - 0.22f * absOffset
                    }
                    .clip(cardShape)
                    .background(surface)
                    .border(
                        1.dp,
                        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Nf.Line.copy(alpha = 0.55f))),
                        cardShape,
                    )
                    .pressable(0.985f, onLongClick = { onLongPress(a) }) { open(a.stub(), "hero") },
            ) {
                // Dual ambient accent glow + subtle blurred artwork on API 31+.
                Box(
                    Modifier.fillMaxSize().drawBehind {
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(accent.copy(alpha = 0.24f), Color.Transparent),
                                center = Offset(size.width * 0.18f, size.height * 0.28f),
                                radius = size.maxDimension * 0.72f,
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(accentEnd.copy(alpha = 0.10f), Color.Transparent),
                                center = Offset(size.width * 0.92f, size.height * 0.88f),
                                radius = size.maxDimension * 0.65f,
                            )
                        )
                    }
                )
                PosterImage(
                    a.posterUrl ?: a.posterUrlSmall,
                    modifier = Modifier.fillMaxSize()
                        .graphicsLayer {
                            translationX = rawOffset * 28.dp.toPx()
                            scaleX = 1.32f
                            scaleY = 1.32f
                        }
                        .let { m ->
                            if (Build.VERSION.SDK_INT >= 31) m.blur(42.dp, BlurredEdgeTreatment.Unbounded).alpha(0.46f)
                            else m.alpha(0.14f)
                        },
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.horizontalGradient(
                            0f to surface.copy(alpha = 0.38f),
                            0.40f to surface.copy(alpha = 0.76f),
                            1f to surface.copy(alpha = 0.92f),
                        )
                    )
                )
                Row(
                    Modifier.fillMaxSize().padding(15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PosterImage(
                        a.posterUrl ?: a.posterUrlSmall,
                        modifier = Modifier
                            .then(if (isCurrent) Modifier.sharedPoster("poster/hero/${a.id}", posterShape) else Modifier)
                            .width(posterWidth)
                            .aspectRatio(0.7f)
                            .shadow(20.dp, posterShape, ambientColor = accent, spotColor = Color.Black)
                            .clip(posterShape)
                            .border(1.dp, Color(0x30FFFFFF), posterShape),
                    )
                    Spacer(Modifier.width(15.dp))
                    Column(
                        Modifier.weight(1f).height(posterWidth / 0.7f),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    Modifier.clip(CircleShape)
                                        .background(accent.copy(alpha = 0.16f))
                                        .border(1.dp, accent.copy(alpha = 0.28f), CircleShape)
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.size(5.dp).clip(CircleShape).background(accent))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        "СЕЙЧАС ВЫХОДИТ",
                                        style = Type.Overline.copy(fontSize = 9.sp, letterSpacing = 0.08.em),
                                        color = accent,
                                        maxLines = 1,
                                    )
                                }
                                if (a.numberOfEpisodes > 0) {
                                    Text(
                                        "${a.numberOfEpisodes} эп.",
                                        style = Type.Caption.copy(fontSize = 11.sp),
                                        color = Nf.TextMute,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                a.title,
                                style = Type.Title.copy(
                                    fontSize = if (layout.isTablet) 19.sp else 16.5.sp,
                                    lineHeight = if (layout.isTablet) 24.sp else 21.sp,
                                ),
                                color = Nf.Text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val genres = a.genres.orEmpty().take(2).joinToString(" · ") { it.title }
                            if (genres.isNotBlank()) {
                                Spacer(Modifier.height(5.dp))
                                Text(genres, style = Type.Caption, color = Nf.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                Modifier.height(36.dp).clip(CircleShape).background(Nf.Text)
                                    .pressable(0.95f) { open(a.stub(), "hero") }
                                    .padding(start = 11.dp, end = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Nf.Ink, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Смотреть", style = Type.Label, color = Nf.Ink)
                            }
                            formatScore(a.score)?.let { s ->
                                Row(
                                    Modifier.height(36.dp).clip(CircleShape)
                                        .background(Nf.Ink.copy(alpha = 0.55f))
                                        .border(1.dp, Nf.Line, CircleShape)
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Star, null, tint = Nf.Amber, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(s, style = Type.Label, color = Nf.Text)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (items.size > 1) {
            HeroDots(items.size, pager.currentPage % items.size, progress, Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp))
        }
    }
}

@Composable
private fun ShowcaseHeroSkeleton(layout: ScreenLayout) {
    val padH = layout.horizontalPadding
    val cardHeight = if (layout.isTablet) 220.dp else 198.dp
    val shape = RoundedCornerShape(26.dp)
    Box(
        Modifier.padding(horizontal = padH).padding(top = 6.dp)
            .fillMaxWidth().height(cardHeight).clip(shape).shimmer().border(1.dp, Nf.Line, shape)
    )
}

@Composable
private fun AnimeRow(
    title: String,
    key: String,
    list: List<Series>?,
    marks: Map<Long, ListStatus?>,
    layout: ScreenLayout,
    open: OpenAnime,
    seasonalBadge: Boolean = false,
    onLongPress: (Series) -> Unit = {},
) {
    if (list != null && list.isEmpty()) return
    Column(Modifier.padding(top = 26.dp)) {
        SectionTitle(
            title,
            horizontalPadding = layout.horizontalPadding,
            trailing = if (seasonalBadge) ({
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(Nf.Violet.copy(alpha = 0.14f))
                        .border(1.dp, Nf.Violet.copy(alpha = 0.30f), CircleShape)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.AcUnit, null, tint = Nf.Violet, modifier = Modifier.size(12.dp))
                    Text("Зима", style = Type.Caption.copy(fontSize = 11.sp), color = Nf.Violet)
                }
            }) else null,
        )
        Spacer(Modifier.height(14.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = layout.horizontalPadding), horizontalArrangement = Arrangement.spacedBy(if (layout.isTablet) 14.dp else 12.dp)) {
            if (list == null) items(if (layout.isTablet) 8 else 6) { PosterCardSkeleton(width = layout.posterCardWidth) }
            else items(list, key = { it.id }) { a ->
                PosterCard(
                    a.stub(), key,
                    onClick = { open(a.stub(), key) },
                    width = layout.posterCardWidth, listStatus = marks[a.id],
                    onLongClick = { onLongPress(a) },
                )
            }
        }
    }
}

@Composable
private fun ContinueRow(
    entries: List<WatchEntry>,
    listed: Map<Long, ListedTitle>,
    picks: Map<String, String>,
    offlineAnimeIds: Set<String>,
    busyId: String?,
    padH: androidx.compose.ui.unit.Dp,
    open: OpenAnime,
    onQuickPlay: (WatchEntry, ContinuePlayTarget) -> Unit,
    onLongPress: (AnimeStub) -> Unit = {},
) {
    Column(Modifier.padding(top = 22.dp)) {
        SectionTitle("Продолжить просмотр", horizontalPadding = padH)
        Spacer(Modifier.height(14.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(entries, key = { it.animeId }) { e ->
                val stub = AnimeStub(e.animeId, e.title, e.poster)
                val listedTitle = listed[e.animeId.toLongOrNull()]
                val w = listedTitle?.entry?.watched ?: 0
                val target = continueTargetFor(e, w)
                val canQuickPlay = picks.containsKey(e.animeId) || offlineAnimeIds.contains(e.animeId)
                val isBusy = busyId == e.animeId
                ContinueCard(
                    e, listedTitle, "continue", Modifier.width(306.dp),
                    onLongClick = { onLongPress(stub) }, onClick = { open(stub, "continue") },
                ) { accent ->
                    if (canQuickPlay) Box(
                        Modifier.padding(start = 12.dp).size(46.dp).clip(CircleShape).background(accent)
                            .pressable(0.88f) { onQuickPlay(e, target) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp, color = Nf.Ink)
                        else Icon(Icons.Rounded.PlayArrow, "Продолжить серию", tint = Nf.Ink, modifier = Modifier.size(26.dp))
                    }
                }
            }
        }
    }
}

/** A title under way, lit by its own poster: where it stopped, how much is left, and what the caller adds at the end. */
@Composable
internal fun ContinueCard(
    e: WatchEntry, listed: ListedTitle?, origin: String, modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null, onClick: () -> Unit, trailing: @Composable (accent: Color) -> Unit = {},
) {
    val accent = rememberPosterAccent(app.neifur.data.shikimori.usablePoster(e.poster), LocalAppearance.current.dynamicDetailAccent)
    val shape = RoundedCornerShape(24.dp)
    val posterShape = RoundedCornerShape(15.dp)
    val (line, progress) = continueLine(e, listed)
    Row(
        modifier.clip(shape).background(Nf.Surface)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(accent.copy(alpha = 0.26f), accent.copy(alpha = 0.07f), Color.Transparent),
                        center = Offset(size.width * 0.10f, size.height * 0.35f), radius = size.width * 0.85f,
                    ),
                )
            }
            .litEdge(shape)
            .pressable(0.97f, onLongClick = onLongClick, onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PosterImage(e.poster, Modifier.sharedPoster("poster/$origin/${e.animeId}", posterShape).width(70.dp).aspectRatio(0.7f).clip(posterShape))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title, style = Type.Title.copy(fontSize = 15.sp, lineHeight = 19.sp), color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(line, style = Type.Caption, color = Nf.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            NfProgress(progress, accent, Modifier.padding(top = 11.dp))
        }
        trailing(accent)
    }
}

/**
 * "Серии к просмотру": next unwatched episodes from "Смотрю" via `GET /api/me/watch-next`,
 * showing the episode badge, Quick-Play shortcut when a studio pick is known, and Anime 365's localized date line.
 */
@Composable
private fun WatchNextRow(
    items: List<WatchNextItem>,
    listed: Map<Long, ListedTitle>,
    picks: Map<String, String>,
    offlineAnimeIds: Set<String>,
    busyId: String?,
    layout: ScreenLayout,
    open: OpenAnime,
    onAll: () -> Unit,
    onQuickPlay: (WatchNextItem, AnimeStub) -> Unit,
    onLongPress: (AnimeStub, Series?) -> Unit = { _, _ -> },
) {
    Column(Modifier.padding(top = 22.dp)) {
        SectionTitle("Серии к просмотру", horizontalPadding = layout.horizontalPadding) {
            Row(Modifier.clip(CircleShape).pressable(onClick = onAll).padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Все", style = Type.Label, color = LocalAccent.current)
                Icon(Icons.Rounded.ChevronRight, null, tint = LocalAccent.current, modifier = Modifier.size(18.dp))
            }
        }
        if (items.isEmpty()) {
            Text("Нет новых серий в «Смотрю»", style = Type.Caption, color = Nf.TextMute,
                modifier = Modifier.padding(horizontal = layout.horizontalPadding))
            return@Column
        }
        Spacer(Modifier.height(14.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = layout.horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(if (layout.isTablet) 14.dp else 12.dp),
        ) {
            items(items, key = { "${it.series.id}-${it.episode.id}" }) { item ->
                WatchNextCard(item, listed[item.series.id]?.series, picks, offlineAnimeIds, busyId, open,
                    Modifier.width(layout.posterCardWidth), "watch-next", onQuickPlay, onLongPress)
            }
        }
    }
}

@Composable
internal fun WatchNextCard(
    item: WatchNextItem, series: Series?, picks: Map<String, String>, offlineAnimeIds: Set<String>,
    busyId: String?, open: OpenAnime, modifier: Modifier, origin: String,
    onQuickPlay: (WatchNextItem, AnimeStub) -> Unit, onLongPress: ((AnimeStub, Series?) -> Unit)? = null,
) {
    val stub = series?.stub() ?: AnimeStub(item.series.id.toString(), item.series.title, item.series.posterUrl)
    val badgeBg = if (item.isNewRelease) Nf.Mint else Color(0xCC0B0C10)
    val badgeFg = if (item.isNewRelease) Nf.Ink else Nf.Text
    val grid = origin == "watch-all"
    val canQuickPlay = picks.containsKey(stub.id) || offlineAnimeIds.contains(stub.id)
    val isBusy = busyId == stub.id
    Column(
        modifier.pressable(onLongClick = onLongPress?.let { action -> { action(stub, series) } }) { open(stub, origin) },
    ) {
        // The badge lives inside the shared poster, so it travels with it instead of popping in after.
        Box(Modifier.sharedPoster("poster/$origin/${stub.id}").fillMaxWidth().aspectRatio(0.7f).clip(PosterShape)) {
            PosterImage(item.series.posterUrl ?: series?.posterUrl ?: series?.posterUrlSmall, Modifier.fillMaxSize())
            Box(Modifier.matchParentSize().litEdge(PosterShape))
            val badgeShape = RoundedCornerShape(8.dp)
            Text(
                item.episode.label,
                style = Type.Caption,
                color = badgeFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 7.dp, bottom = 7.dp, end = if (canQuickPlay && !grid) 44.dp else 7.dp)
                    .clip(badgeShape)
                    .background(badgeBg)
                    .then(if (item.isNewRelease) Modifier else Modifier.border(1.dp, Nf.Line, badgeShape))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
            if (canQuickPlay) {
                Box(
                    Modifier
                        .align(if (grid) Alignment.TopEnd else Alignment.BottomEnd)
                        .padding(7.dp)
                        .size(if (grid) 38.dp else 32.dp)
                        .clip(CircleShape)
                        .background(Color(0xD90B0C10))
                        .border(1.dp, Nf.Line, CircleShape)
                        .pressable(0.9f) { onQuickPlay(item, stub) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp, color = Nf.Mint)
                    } else {
                        Icon(Icons.Rounded.PlayArrow, "Смотреть серию", tint = Nf.Text, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(item.series.title, style = Type.Label, color = Nf.Text, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            item.displayDate.text.ifBlank { if (item.listStatus == ListStatus.Planned) "В планах" else "Смотрю" },
            style = Type.Caption,
            color = if (item.isNewRelease) Nf.Mint else Nf.TextMute,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** Compact live ticker card for upcoming episodes from "Смотрю" airing later today. */
@Composable
private fun TodayTickerCard(
    items: List<ScheduleItem>,
    now: ZonedDateTime,
    padH: androidx.compose.ui.unit.Dp,
    open: OpenAnime,
    onSchedule: () -> Unit,
    onLongPress: (AnimeStub) -> Unit = {},
) {
    val cardShape = RoundedCornerShape(20.dp)
    val chipShape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .padding(horizontal = padH)
            .padding(top = 18.dp)
            .fillMaxWidth()
            .clip(cardShape)
            .background(Nf.Surface)
            .border(1.dp, Nf.Line, cardShape)
            .padding(vertical = 12.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .pressable(0.98f, onClick = onSchedule)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Nf.Violet))
            Spacer(Modifier.width(8.dp))
            Text("СЕГОДНЯ ВЫХОДИТ", style = Type.Overline, color = Nf.TextDim)
            Spacer(Modifier.width(8.dp))
            Text(
                items.size.toString(),
                style = Type.Caption.copy(fontFeatureSettings = "tnum"),
                color = Nf.Violet,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Nf.Violet.copy(alpha = 0.14f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
            Spacer(Modifier.weight(1f))
            Text("Расписание", style = Type.Caption, color = Nf.TextMute)
            Spacer(Modifier.width(2.dp))
            Icon(Icons.Rounded.ChevronRight, null, tint = Nf.TextMute, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.height(10.dp))
        if (items.size == 1) {
            val item = items.first()
            val stub = item.stub()
            val (rel, _) = formatRelativeAir(item.airAt, now)
            Row(
                Modifier
                    .padding(horizontal = 14.dp)
                    .fillMaxWidth()
                    .clip(chipShape)
                    .background(Nf.SurfaceHi)
                    .pressable(0.97f, onLongClick = { onLongPress(stub) }) { open(stub, "today") }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PosterImage(
                    item.poster,
                    Modifier
                        .sharedPoster("poster/today/${stub.id}", RoundedCornerShape(10.dp))
                        .width(36.dp).height(50.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = Type.Label, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "Серия ${item.nextEpisode}",
                        style = Type.Caption.copy(fontFeatureSettings = "tnum"),
                        color = Nf.TextMute,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    rel,
                    style = Type.Caption.copy(fontFeatureSettings = "tnum"),
                    color = Nf.Violet,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Nf.Violet.copy(alpha = 0.14f))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items, key = { it.malId }) { item ->
                    val stub = item.stub()
                    val (rel, _) = formatRelativeAir(item.airAt, now)
                    Row(
                        Modifier
                            .width(222.dp)
                            .clip(chipShape)
                            .background(Nf.SurfaceHi)
                            .pressable(0.97f, onLongClick = { onLongPress(stub) }) { open(stub, "today") }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PosterImage(
                            item.poster,
                            Modifier
                                .sharedPoster("poster/today/${stub.id}", RoundedCornerShape(10.dp))
                                .width(34.dp).height(48.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = Type.Label, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Эп. ${item.nextEpisode} · $rel",
                                style = Type.Caption.copy(fontFeatureSettings = "tnum"),
                                color = Nf.Violet,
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
}

/**
 * What a "Продолжить просмотр" card says, and its bar. The phone remembers where playback stopped; the list on the
 * site may be further along (episodes marked by hand, or watched elsewhere), and then it wins.
 */
fun continueLine(e: WatchEntry, listed: ListedTitle?): Pair<String, Float> {
    val w = listed?.entry?.watched ?: 0
    val target = continueTargetFor(e, w)
    if (target.episodeNumber != e.episode) {
        val total = listed?.total
        return if (total != null && target.episodeNumber > total) "Все серии просмотрены" to 1f
        else "Дальше серия ${target.episodeNumber}" to 0f
    }
    val label = e.episodeLabel?.takeIf { it.isNotBlank() } ?: "Серия ${e.episode}"
    return "$label · ${remaining(e)}" to e.progress
}

fun remaining(e: WatchEntry): String {
    val left = ((e.durationSec - e.positionSec) / 60).toInt().coerceAtLeast(0)
    return if (left <= 0) "почти досмотрено" else "осталось $left мин"
}

internal fun filterWinterSeasonRow(winter: List<Series>?, ongoing: List<Series>?): List<Series> {
    val raw = winter.orEmpty()
    if (raw.isEmpty()) return emptyList()
    val ongoingIds = ongoing.orEmpty().mapTo(HashSet()) { it.id }
    return raw.filter { it.id !in ongoingIds }.distinctBy { it.id }
}

@Composable
private fun WrappedInviteCard(
    year: Int,
    padH: androidx.compose.ui.unit.Dp,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = Nf.Violet
    val accentEnd = Nf.AccentEnd
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .padding(horizontal = padH)
            .padding(top = 18.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(Nf.Surface)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.20f), accentEnd.copy(alpha = 0.08f), Color.Transparent),
                        center = Offset(size.width * 0.14f, size.height * 0.30f),
                        radius = size.maxDimension * 0.80f,
                    )
                )
            }
            .border(1.dp, accent.copy(alpha = 0.32f), shape)
            .pressable(0.98f, onClick = onOpen)
            .padding(horizontal = 15.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.26f), accentEnd.copy(alpha = 0.18f))))
                    .border(1.dp, accent.copy(alpha = 0.38f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.AcUnit, null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Твои итоги\u00A0$year", style = Type.Title.copy(fontSize = 15.5.sp), color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "Посмотри свой аниме-год",
                    style = Type.Caption,
                    color = Nf.TextDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Nf.Ink.copy(alpha = 0.55f))
                    .pressable(0.88f, onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, "Скрыть", tint = Nf.TextMute, modifier = Modifier.size(16.dp))
            }
        }
    }
}

internal data class ContinuePlayTarget(
    val episodeNumber: Int,
    val episodeId: Long? = null,
)

/**
 * Resolves which episode "Продолжить просмотр" should launch: list progress strictly ahead of
 * history advances to `listWatched + 1`, finished episodes advance past the higher episode number,
 * and unfinished episodes resume the exact tracked [WatchEntry.episodeId] (including 12.5).
 */
internal fun continueTargetFor(e: WatchEntry, listWatched: Int): ContinuePlayTarget = when {
    e.episode > 0 && listWatched > e.episode -> ContinuePlayTarget(episodeNumber = listWatched + 1)
    e.finished -> ContinuePlayTarget(episodeNumber = maxOf(e.episode, listWatched) + 1)
    else -> ContinuePlayTarget(episodeNumber = e.episode, episodeId = e.episodeId)
}

internal fun ContinuePlayTarget.indexIn(episodes: List<Episode>): Int {
    if (episodes.isEmpty()) return -1
    episodeId?.let { id ->
        episodes.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { return it }
    }
    return episodes.indexOfFirst { it.number >= episodeNumber }.takeIf { it >= 0 } ?: episodes.lastIndex
}
