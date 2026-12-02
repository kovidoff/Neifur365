@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.neifur.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import app.neifur.core.userMessage
import app.neifur.data.WatchEntry
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.a365.Series
import app.neifur.data.a365.WatchNextItem
import app.neifur.data.shikimori.Anime
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import app.neifur.downloads.DownloadedAnime
import app.neifur.downloads.formatBytes
import app.neifur.nfViewModel
import app.neifur.stub
import app.neifur.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Error(val message: String) : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
}

/** The Home rows, all from the Anime 365 catalog. */
data class HomeFeed(val ongoing: List<Series>, val popular: List<Series>, val thisYear: List<Series>, val movies: List<Series>)

class HomeVm(private val c: Container) : ViewModel() {
    val feed = MutableStateFlow<Load<HomeFeed>>(Load.Loading)
    val schedule = MutableStateFlow<List<Anime>>(emptyList())
    val hdPosters = MutableStateFlow<Map<Long, String>>(emptyMap())
    var refreshing by mutableStateOf(false)
        private set
    private var posterJob: Job? = null
    /** Rows that already played their entrance: scrolling back to them must not replay it. */
    val appeared = HashSet<String>()
    /** The viewer's Anime 365 lists and watch-next queue, shared across screens. */
    val lists = c.lists.state
    val watchNext = c.lists.watchNext
    val downloads = c.downloads.state
    val history = c.prefs.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        load()
        loadSchedule(force = false)
        // The catalog failed for lack of a network: try again by itself once it's back.
        viewModelScope.launch { c.online.collect { if (it && feed.value is Load.Error) { load(); loadSchedule(force = false) } } }
        viewModelScope.launch {
            c.lists.state.collect { st ->
                if (st.loaded && st.titles.values.any { it.airing && it.status == ListStatus.Watching }) {
                    loadSchedule(force = false)
                }
            }
        }
        viewModelScope.launch {
            combine(c.lists.watchNext, c.lists.state) { next, st ->
                next.mapNotNull { st.titles[it.series.id]?.series?.myAnimeListId?.takeIf { id -> id > 0L } }.distinct()
            }.collectLatest { ids ->
                if (ids.isEmpty()) return@collectLatest
                val cached = c.shikimori.cachedPosters(ids)
                if (cached.isNotEmpty()) hdPosters.update { it + cached }
                val fetched = c.shikimori.posters(ids)
                if (fetched.isNotEmpty()) hdPosters.update { it + fetched }
            }
        }
    }

    private fun enrichPosters(f: HomeFeed) {
        val heroIds = f.ongoing.take(7).map { it.myAnimeListId }
        val restIds = (f.ongoing.drop(7) + f.popular + f.thisYear + f.movies).map { it.myAnimeListId }
        val cached = c.shikimori.cachedPosters(heroIds + restIds)
        if (cached.isNotEmpty()) hdPosters.update { it + cached }
        posterJob?.cancel()
        posterJob = viewModelScope.launch {
            val heroMap = c.shikimori.posters(heroIds)
            if (heroMap.isNotEmpty()) hdPosters.update { it + heroMap }
            val restMap = c.shikimori.posters(restIds)
            if (restMap.isNotEmpty()) hdPosters.update { it + restMap }
        }
    }

    /** New episodes come out while the app sits in the background: reread the lists when Home shows up again. */
    fun refreshLists(force: Boolean = false) {
        if (force) c.lists.refresh() else c.lists.refreshIfStale()
    }

    fun forgetHistory(animeId: String) = viewModelScope.launch { c.prefs.removeFromHistory(animeId) }

    fun loadSchedule(force: Boolean = false) {
        viewModelScope.launch {
            if (!force && schedule.value.isEmpty()) {
                c.shikimori.cachedSchedule()?.takeIf { it.isNotEmpty() }?.let { schedule.value = it }
            }
            val extra = c.lists.state.value.titles.values
                .filter { it.airing && (it.status == ListStatus.Watching || it.status == ListStatus.Planned) }
                .mapNotNull { it.series?.myAnimeListId?.takeIf { id -> id > 0L } }
            runCatching { c.shikimori.ongoingSchedule(extra, forceRefresh = force) }
                .onSuccess { schedule.value = it }
        }
    }

    fun load(pull: Boolean = false) {
        if (pull && feed.value is Load.Ready) refreshing = true else feed.value = Load.Loading
        viewModelScope.launch {
            runCatching {
                coroutineScope {
                    val year = java.time.LocalDate.now().year
                    val ongoing = async { c.a365.catalog(airing = true, limit = 30) }
                    val popular = async { c.a365.catalog(limit = 24) }
                    val thisYear = async { c.a365.catalog(year = year, limit = 24) }
                    val movies = async { c.a365.catalog(type = "movie", limit = 24) }
                    HomeFeed(ongoing.await(), popular.await(), thisYear.await().filterNot { it.airing }, movies.await())
                }
            }.fold(
                { feed.value = Load.Ready(it); enrichPosters(it) },
                { if (!pull || feed.value !is Load.Ready) feed.value = Load.Error(it.userMessage()) },
            )
            refreshing = false
        }
    }
}

internal fun filterWatchNextForHome(items: List<WatchNextItem>): List<WatchNextItem> =
    items.filter { it.listStatus == ListStatus.Watching }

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
) {
    val vm = nfViewModel { HomeVm(it) }
    val ctx = LocalContext.current
    val feed by vm.feed.collectAsStateWithLifecycle()
    val scheduleRaw by vm.schedule.collectAsStateWithLifecycle()
    val hdPosters by vm.hdPosters.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val lists by vm.lists.collectAsStateWithLifecycle()
    val watchNext by vm.watchNext.collectAsStateWithLifecycle()
    val cont = remember(history, lists.titles) { filterContinueWatching(history, lists.titles) }
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val offlineGroups = remember(downloads.items) { downloads.byAnime() }
    val watchNextItems = remember(watchNext) { filterWatchNextForHome(watchNext) }
    val marks = remember(lists) { lists.titles.mapValues { it.value.status } }
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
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
    LifecycleResumeEffect(Unit) { vm.refreshLists(); onPauseOrDispose {} }
    val listState = rememberLazyListState()
    LaunchedEffect(scrollTopSignal) { if (scrollTopSignal > 0) listState.animateScrollToItem(0) }
    val layout = rememberScreenLayout()
    val padH = layout.horizontalPadding
    var quick by remember { mutableStateOf<Triple<AnimeStub, Series?, Boolean>?>(null) }
    var quickOrigin by remember { mutableStateOf("home") }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) { if (notice != null) { delay(2800); notice = null } }
    val showQuick: (AnimeStub, Series?, String, Boolean) -> Unit = { stub, series, origin, fromHistory ->
        quickOrigin = origin
        quick = Triple(stub, series, fromHistory)
    }

    Box(Modifier.fillMaxSize()) {
        when (val f = feed) {
            // Nothing to show at all: the full message. With downloaded episodes or watch history, keep them reachable.
            is Load.Error -> if (cont.isEmpty() && offlineGroups.isEmpty()) EmptyState(
                "Не получилось загрузить каталог", f.message, Icons.Rounded.WifiOff,
                Modifier.align(Alignment.Center), action = "Повторить", onAction = vm::load,
            ) else LazyColumn(contentPadding = PaddingValues(bottom = 120.dp), modifier = Modifier.statusBarsPadding().padding(top = 60.dp)) {
                item(key = "offline") { OfflineCard(f.message, padH, vm::load) }
                if (offlineGroups.isNotEmpty()) item(key = "offline-downloads") {
                    OfflineDownloadsRow(
                        groups = offlineGroups,
                        padH = padH,
                        onPlay = { playDownloaded(ctx, it, history = history) },
                        onAll = onDownloads,
                    )
                }
                if (cont.isNotEmpty()) item(key = "continue") { ContinueRow(cont, lists.titles, padH, open) { s -> showQuick(s, null, "continue", true) } }
            }
            else -> {
                val data = (f as? Load.Ready)?.value
                PullToRefreshBox(
                    isRefreshing = vm.refreshing,
                    onRefresh = { vm.load(pull = true); vm.refreshLists(force = true); vm.loadSchedule(force = true) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 120.dp)) {
                        item(key = "hero", contentType = "hero") {
                            val heroVisible by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
                            if (data == null) HeroSkeleton(layout) else Hero(
                                data.ongoing.take(7), visible = heroVisible, hdPosters = hdPosters, layout = layout, open = open,
                            ) { a, hd -> showQuick(a.stub(hd), a, "hero", false) }
                        }
                        if (cont.isNotEmpty()) item(key = "continue", contentType = "continue") {
                            Appear("continue", 0, vm.appeared) { ContinueRow(cont, lists.titles, padH, open) { s -> showQuick(s, null, "continue", true) } }
                        }
                        if (watchNextItems.isNotEmpty()) item(key = "watch-next", contentType = "watch-next") {
                            Appear("watch-next", 1, vm.appeared) {
                                WatchNextRow(watchNextItems, lists.titles, hdPosters, layout, open) { stub, series ->
                                    showQuick(stub, series, "watch-next", false)
                                }
                            }
                        }
                        if (todayAiring.isNotEmpty()) item(key = "today", contentType = "today") {
                            Appear("today", 2, vm.appeared) { TodayAiringRow(todayAiring, padH, open, onSchedule) }
                        }
                        val rows = listOf(
                            "ongoing" to "Сейчас выходит", "year" to "Новинки года", "popular" to "Самое популярное", "movies" to "Полнометражные",
                        )
                        rows.forEachIndexed { i, (key, title) ->
                            item(key = key, contentType = "row") {
                                val list = when (key) {
                                    "ongoing" -> data?.ongoing?.drop(7); "year" -> data?.thisYear; "popular" -> data?.popular
                                    else -> data?.movies
                                }
                                Appear(key, i + 2, vm.appeared, ready = list != null) {
                                    AnimeRow(title, key, list, marks, hdPosters, layout, open) { a, hd ->
                                        showQuick(a.stub(hd), a, key, false)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top bar: fades to a solid backdrop once the hero scrolls away.
        val barAlpha by remember {
            derivedStateOf {
                if (listState.firstVisibleItemIndex > 0) 1f
                else ((listState.firstVisibleItemScrollOffset - 250f) / 500f).coerceIn(0f, 1f)
            }
        }
        Box(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent)))
                // Read while drawing: the bar's fade follows the scroll without recomposing on every frame.
                .drawBehind { drawRect(Nf.Ink.copy(alpha = barAlpha * 0.96f)) }
                .statusBarsPadding().padding(horizontal = padH, vertical = 10.dp)
        ) {
            Wordmark(Modifier.align(Alignment.CenterStart))
            Box(
                Modifier.align(Alignment.CenterEnd).size(40.dp).clip(CircleShape).background(Color(0x33000000))
                    .pressable(0.9f, onClick = onSearch),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Search, "Поиск", tint = Nf.Text, modifier = Modifier.size(22.dp)) }
        }

        var lastNotice by remember { mutableStateOf("") }
        if (notice != null) lastNotice = notice!!
        AnimatedVisibility(
            notice != null, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 96.dp),
            enter = fadeIn(), exit = fadeOut(),
        ) {
            Text(
                lastNotice, style = Type.Label, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Nf.SurfaceHi).border(1.dp, Nf.Line, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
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

/**
 * One-shot entrance: sections rise into place with a small stagger, once per screen. A row scrolled away and
 * back (the list disposes it) shows up already in place, instead of fading in again under the finger.
 */
@Composable
private fun Appear(key: String, index: Int, played: MutableSet<String>, ready: Boolean = true, content: @Composable () -> Unit) {
    if (!ready) {
        content()
        return
    }
    val a = remember(key) { Animatable(if (key in played) 1f else 0f) }
    LaunchedEffect(ready) {
        if (!ready || key in played) return@LaunchedEffect
        played += key
        delay(60L * index.coerceAtMost(5))
        a.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
    }
    Box(Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 36.dp.toPx() }) { content() }
}

private fun heroHeight(layout: ScreenLayout) = if (layout.isTablet) {
    (layout.heightDp * 0.54f).coerceIn(380f, 470f).dp
} else {
    (layout.heightDp * 0.66f).dp
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Hero(
    items: List<Series>,
    visible: Boolean,
    hdPosters: Map<Long, String>,
    layout: ScreenLayout,
    open: OpenAnime,
    onLongPress: (Series, String?) -> Unit = { _, _ -> },
) {
    if (items.isEmpty()) return
    val height = heroHeight(layout)
    val padH = layout.horizontalPadding
    val pager = rememberPagerState { items.size }
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Auto-scroll only while Home is resumed, Hero is on screen, and the user isn't dragging.
    // If a previous transition was cut short mid-flight (tab switch or scroll away), snap cleanly at once.
    LaunchedEffect(pager, items.size, visible, dragged, lifecycle) {
        if (items.size <= 1 || !visible || dragged) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!pager.isScrollInProgress && pager.currentPageOffsetFraction != 0f) {
                pager.scrollToPage(pager.currentPage)
            }
            while (true) {
                delay(6500)
                if (!pager.isScrollInProgress) {
                    pager.animateScrollToPage(
                        (pager.currentPage + 1) % items.size,
                        animationSpec = tween(900, easing = FastOutSlowInEasing),
                    )
                }
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(height)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
            val a = items[page]
            val fallback = a.posterUrl ?: a.posterUrlSmall
            val hd = hdPosters[a.myAnimeListId]
            val poster = hd ?: fallback
            val heroStub = a.stub(poster)
            Box(Modifier.fillMaxSize().clipToBounds().pressable(0.985f, onLongClick = { onLongPress(a, hd) }) { open(heroStub, "hero") }) {
                if (layout.isTablet) {
                    // Wide screens: ambient blurred backdrop + crisp full vertical poster on the right, so characters are never brutally cropped.
                    PosterImage(
                        poster, cacheKey = poster, fallbackUrl = fallback,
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
                    val posterShape = RoundedCornerShape(22.dp)
                    val posterH = (height - 122.dp).coerceIn(220.dp, 320.dp)
                    Row(
                        Modifier.fillMaxSize().statusBarsPadding()
                            .padding(start = padH, end = padH + 8.dp, top = 54.dp, bottom = 46.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        HeroMeta(
                            a = a,
                            stub = heroStub,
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
                            poster, cacheKey = poster, fallbackUrl = fallback,
                            modifier = Modifier
                                .graphicsLayer {
                                    val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                                    alpha = 1f - (offset.absoluteValue * 1.2f).coerceIn(0f, 1f)
                                    translationX = offset * 48.dp.toPx()
                                }
                                .sharedPoster("poster/hero/${a.id}", posterShape)
                                .height(posterH).aspectRatio(0.7f)
                                .shadow(28.dp, posterShape, ambientColor = Nf.Violet, spotColor = Color.Black)
                                .clip(posterShape).border(1.dp, Color(0x26FFFFFF), posterShape),
                        )
                    }
                } else {
                    PosterImage(
                        poster, cacheKey = poster, fallbackUrl = fallback,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                            // Parallax: subtle offset during swipe while staying sharp at 1.0x scale when at rest.
                            translationX = offset * size.width * 0.28f
                            val s = 1f + offset.absoluteValue * 0.04f
                            scaleX = s; scaleY = s
                        },
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                0f to Color.Transparent, 0.38f to Color.Transparent,
                                0.72f to Nf.Ink.copy(alpha = 0.78f), 1f to Nf.Ink,
                            )
                        )
                    )
                    HeroMeta(
                        a = a,
                        stub = heroStub,
                        open = open,
                        titleSize = Type.Hero.fontSize,
                        modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp).padding(bottom = 44.dp)
                            .graphicsLayer {
                                val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                                alpha = 1f - (offset.absoluteValue * 1.6f).coerceIn(0f, 1f)
                                translationX = -offset * 60.dp.toPx()
                            },
                    )
                }
            }
        }
        Row(Modifier.align(Alignment.BottomStart).padding(start = padH, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(items.size) { i ->
                val w by animateDpAsState(if (i == pager.currentPage) 22.dp else 6.dp, label = "dot")
                Box(Modifier.height(4.dp).width(w).clip(CircleShape).background(if (i == pager.currentPage) Nf.Text else Color(0x4DFFFFFF)))
            }
        }
    }
}

@Composable
private fun HeroMeta(a: Series, stub: AnimeStub, open: OpenAnime, titleSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier) {
    Column(modifier) {
        Text("СЕЙЧАС ВЫХОДИТ", style = Type.Overline, color = Nf.Violet)
        Spacer(Modifier.height(8.dp))
        Text(
            a.title,
            style = Type.Hero.copy(fontSize = titleSize, lineHeight = titleSize * 1.18f),
            color = Nf.Text, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        val genres = a.genres.orEmpty().take(3).joinToString(" · ") { it.title }
        val eps = if (a.numberOfEpisodes > 0) "${a.numberOfEpisodes} эп." else null
        Text(listOfNotNull(genres.takeIf { it.isNotBlank() }, eps).joinToString("  •  "), style = Type.Label, color = Nf.TextDim, maxLines = 1)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(CircleShape).background(Nf.Text).pressable { open(stub, "hero") }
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

@Composable
private fun AnimeRow(
    title: String,
    key: String,
    list: List<Series>?,
    marks: Map<Long, ListStatus?>,
    hdPosters: Map<Long, String>,
    layout: ScreenLayout,
    open: OpenAnime,
    onLongPress: (Series, String?) -> Unit = { _, _ -> },
) {
    if (list != null && list.isEmpty()) return
    Column(Modifier.padding(top = 26.dp)) {
        SectionTitle(title, horizontalPadding = layout.horizontalPadding)
        Spacer(Modifier.height(14.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = layout.horizontalPadding), horizontalArrangement = Arrangement.spacedBy(if (layout.isTablet) 14.dp else 12.dp)) {
            if (list == null) items(if (layout.isTablet) 8 else 6) { PosterCardSkeleton(width = layout.posterCardWidth) }
            else items(list, key = { it.id }) { a ->
                val fallback = a.posterUrl ?: a.posterUrlSmall
                val hd = hdPosters[a.myAnimeListId]
                val stub = a.stub(hd)
                PosterCard(
                    stub, key,
                    onClick = { open(stub, key) },
                    width = layout.posterCardWidth, listStatus = marks[a.id],
                    onLongClick = { onLongPress(a, hd) },
                    fallbackPoster = fallback,
                )
            }
        }
    }
}

@Composable
private fun ContinueRow(entries: List<WatchEntry>, listed: Map<Long, ListedTitle>, padH: androidx.compose.ui.unit.Dp, open: OpenAnime, onLongPress: (AnimeStub) -> Unit = {}) {
    Column(Modifier.padding(top = 22.dp)) {
        SectionTitle("Продолжить просмотр", horizontalPadding = padH)
        Spacer(Modifier.height(14.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(entries, key = { it.animeId }) { e ->
                val stub = AnimeStub(e.animeId, e.title, e.poster)
                Row(
                    Modifier.width(272.dp).clip(RoundedCornerShape(20.dp)).background(Nf.Surface)
                        .pressable(onLongClick = { onLongPress(stub) }) { open(stub, "continue") }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PosterImage(e.poster, Modifier.sharedPoster("poster/continue/${e.animeId}", RoundedCornerShape(12.dp)).width(58.dp).aspectRatio(0.7f).clip(RoundedCornerShape(12.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.title, style = Type.Label, color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        val (line, progress) = continueLine(e, listed[e.animeId.toLongOrNull()])
                        Text(line, style = Type.Caption, color = Nf.TextMute)
                        Spacer(Modifier.height(9.dp))
                        Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Nf.Line)) {
                            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().clip(CircleShape).background(Nf.Violet))
                        }
                    }
                }
            }
        }
    }
}

/**
 * "Серии к просмотру": next unwatched episodes from "Смотрю" via `GET /api/me/watch-next`,
 * showing the episode badge and Anime 365's localized release/list date line.
 */
@Composable
private fun WatchNextRow(
    items: List<WatchNextItem>,
    listed: Map<Long, ListedTitle>,
    hdPosters: Map<Long, String>,
    layout: ScreenLayout,
    open: OpenAnime,
    onLongPress: (AnimeStub, Series?) -> Unit = { _, _ -> },
) {
    Column(Modifier.padding(top = 22.dp)) {
        SectionTitle("Серии к просмотру", horizontalPadding = layout.horizontalPadding)
        Spacer(Modifier.height(14.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = layout.horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(if (layout.isTablet) 14.dp else 12.dp),
        ) {
            items(items, key = { it.series.id }) { item ->
                val series = listed[item.series.id]?.series
                val fallback = item.series.posterUrl ?: series?.posterUrl ?: series?.posterUrlSmall
                val hd = series?.myAnimeListId?.let { hdPosters[it] }
                val poster = hd ?: fallback
                val stub = series?.stub(poster) ?: AnimeStub(item.series.id.toString(), item.series.title, poster)
                val badgeBg = if (item.isNewRelease) Nf.Mint else Color(0xCC0B0C10)
                val badgeFg = if (item.isNewRelease) Nf.Ink else Nf.Text
                Column(
                    Modifier.width(layout.posterCardWidth).pressable(onLongClick = { onLongPress(stub, series) }) { open(stub, "watch-next") },
                ) {
                    // The badge lives inside the shared poster, so it travels with it instead of popping in after.
                    Box(Modifier.sharedPoster("poster/watch-next/${stub.id}").fillMaxWidth().aspectRatio(0.7f).clip(PosterShape)) {
                        PosterImage(poster, Modifier.fillMaxSize(), fallbackUrl = fallback)
                        val badgeShape = RoundedCornerShape(8.dp)
                        Text(
                            item.episode.label,
                            style = Type.Caption,
                            color = badgeFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(7.dp)
                                .clip(badgeShape)
                                .background(badgeBg)
                                .then(if (item.isNewRelease) Modifier else Modifier.border(1.dp, Nf.Line, badgeShape))
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                    Spacer(Modifier.height(9.dp))
                    Text(item.series.title, style = Type.Label, color = Nf.Text, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        item.displayDate.text.ifBlank { item.episode.label },
                        style = Type.Caption,
                        color = if (item.isNewRelease) Nf.Mint else Nf.TextMute,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

/** Compact strip of titles from "Смотрю" airing today, with live countdown badges and a jump to full Schedule. */
@Composable
private fun TodayAiringRow(
    items: List<ScheduleItem>,
    padH: androidx.compose.ui.unit.Dp,
    open: OpenAnime,
    onSchedule: () -> Unit,
) {
    val now = remember(items) { ZonedDateTime.now(ZoneId.systemDefault()) }
    Column(Modifier.padding(top = 22.dp)) {
        SectionTitle(
            text = "Сегодня выходит",
            horizontalPadding = padH,
            trailing = {
                Row(
                    Modifier
                        .pressable(0.93f, onClick = onSchedule)
                        .clip(CircleShape)
                        .background(Nf.Surface)
                        .border(1.dp, Nf.Line, CircleShape)
                        .padding(start = 11.dp, end = 7.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CalendarMonth, null, tint = Nf.Violet, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Расписание", style = Type.Caption, color = Nf.Text)
                    Icon(Icons.Rounded.ChevronRight, null, tint = Nf.TextMute, modifier = Modifier.size(16.dp))
                }
            },
        )
        Spacer(Modifier.height(14.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.malId }) { item ->
                val stub = item.stub()
                val (rel, aired) = formatRelativeAir(item.airAt, now)
                Row(
                    Modifier
                        .width(256.dp)
                        .pressable(0.96f) { open(stub, "today") }
                        .clip(RoundedCornerShape(20.dp))
                        .background(Nf.Surface)
                        .border(1.dp, if (aired) Nf.Mint.copy(alpha = 0.25f) else Color(0x0DFFFFFF), RoundedCornerShape(20.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PosterImage(
                        item.poster,
                        Modifier
                            .sharedPoster("poster/today/${stub.id}", RoundedCornerShape(12.dp))
                            .width(46.dp).height(64.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = Type.Label, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "Серия ${item.nextEpisode}",
                            style = Type.Caption.copy(fontFeatureSettings = "tnum"),
                            color = Nf.TextMute,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                        Row(
                            Modifier.padding(top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                Modifier.size(6.dp).clip(CircleShape).background(if (aired) Nf.Mint else Nf.Violet)
                            )
                            Text(
                                rel,
                                style = Type.Caption.copy(fontFeatureSettings = "tnum"),
                                color = if (aired) Nf.Mint else Nf.Violet,
                                maxLines = 1,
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
    if (w >= e.episode && w > 0) {
        val total = listed?.total
        return if (total != null && w >= total) "Все серии просмотрены" to 1f else "Дальше серия ${w + 1}" to 0f
    }
    return if (e.finished) "Серия ${e.episode} просмотрена" to 1f else "Серия ${e.episode} · ${remaining(e)}" to e.progress
}

fun remaining(e: WatchEntry): String {
    val left = ((e.durationSec - e.positionSec) / 60).toInt().coerceAtLeast(0)
    return if (left <= 0) "почти досмотрено" else "осталось $left мин"
}
