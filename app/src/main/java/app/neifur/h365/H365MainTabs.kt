@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.neifur.h365

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.neifur.AnimeStub
import app.neifur.container
import app.neifur.core.runCatchingCancellable
import app.neifur.core.userMessage
import app.neifur.data.WatchEntry
import app.neifur.data.a365.AccountState
import app.neifur.data.a365.ListRecord
import app.neifur.data.a365.ListSort
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.a365.Series
import app.neifur.data.a365.Translation
import app.neifur.data.a365.TranslationKind
import app.neifur.data.shikimori.kindLabel
import app.neifur.player.PlayerActivity
import app.neifur.ui.EmptyState
import app.neifur.ui.HomeHeroStyle
import app.neifur.ui.LocalAppearance
import app.neifur.ui.Nf
import app.neifur.ui.NfBottomSheet
import app.neifur.ui.NfMotion
import app.neifur.ui.PosterCardSkeleton
import app.neifur.ui.PosterShape
import app.neifur.ui.ScreenLayout
import app.neifur.ui.SectionTitle
import app.neifur.ui.Tag
import app.neifur.ui.Type
import app.neifur.ui.bottomBarContentPadding
import app.neifur.ui.formatScore
import app.neifur.ui.pressable
import app.neifur.ui.rememberNfHaptics
import app.neifur.ui.rememberScreenLayout
import app.neifur.ui.screens.ContinuePlayTarget
import app.neifur.ui.screens.ListEditor
import app.neifur.ui.screens.ListOrder
import app.neifur.ui.screens.ListQuickFilter
import app.neifur.ui.screens.applyListQuickFilter
import app.neifur.ui.screens.continueLine
import app.neifur.ui.screens.filterContinueWatching
import app.neifur.ui.screens.formatSubscriptionBadge
import app.neifur.ui.screens.indexIn
import app.neifur.ui.isLibraryWide
import app.neifur.ui.screens.plural
import app.neifur.ui.screens.quickFiltersFor
import app.neifur.ui.screens.quickWatchedFor
import app.neifur.ui.screens.statusColor
import app.neifur.ui.screens.statusIcon
import app.neifur.ui.shimmer
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.absoluteValue
import kotlin.random.Random

private data class H365HomeFeed(
    val ongoing: List<Series>,
    val thisYear: List<Series>,
    val popular: List<Series>,
    val harem: List<Series>,
    val fantasy: List<Series>,
    val school: List<Series>,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun H365HomeTab(
    vault: H365Vault,
    account: AccountState,
    blurPosters: Boolean,
    onToggleBlur: () -> Unit,
    onExit: () -> Unit,
    onSearch: () -> Unit,
    onReleases: () -> Unit,
    onSignIn: () -> Unit,
    onOpen: (Series) -> Unit,
    onOpenStub: (Long, AnimeStub) -> Unit,
    onLongPress: (AnimeStub, Series?, Boolean) -> Unit,
    onNotice: (String, (() -> Unit)?) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val layout = rememberScreenLayout()
    val padH = layout.horizontalPadding
    val heroStyle = LocalAppearance.current.homeHero
    val history by vault.history.collectAsStateWithLifecycle()
    val picks by vault.picks.collectAsStateWithLifecycle()
    val listsState by vault.listsState.collectAsStateWithLifecycle()
    val mainAccount by vault.mainAccount.collectAsStateWithLifecycle()
    val mainProfile = (mainAccount as? AccountState.SignedIn)?.profile

    val cont = remember(history, listsState.titles) { filterContinueWatching(history, listsState.titles) }
    val fresh = remember(listsState, history) { listsState.watching(history).filter { it.behind > 0 && it.series != null } }
    val marks = remember(listsState.titles) { listsState.titles.mapValues { it.value.status } }

    var feed by remember { mutableStateOf<H365HomeFeed?>(null) }
    var releasesRaw by remember { mutableStateOf<List<Translation>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshError by remember { mutableStateOf<String?>(null) }
    var quickPlayBusyId by remember { mutableStateOf<String?>(null) }

    val releases = remember(releasesRaw, listsState.titles) {
        buildH365ReleaseEntries(releasesRaw, listsState.titles).distinctBy { it.series.id }.take(10)
    }

    fun load(pull: Boolean = false) {
        if (pull && feed != null) refreshing = true else if (feed == null) loading = true
        error = null
        refreshError = null
        val prev = feed
        scope.launch {
            runCatchingCancellable {
                coroutineScope {
                    val year = LocalDate.now().year
                    val ongoingDef = async { runCatchingCancellable { vault.api.catalog(airing = true, limit = 30) } }
                    val thisYearDef = async { runCatchingCancellable { vault.api.catalog(year = year, limit = 24) } }
                    val popularDef = async { runCatchingCancellable { vault.api.catalog(limit = 24) } }
                    val haremDef = async { runCatchingCancellable { vault.api.catalog(genre = 35, limit = 24) } }
                    val fantasyDef = async { runCatchingCancellable { vault.api.catalog(genre = 10, limit = 24) } }
                    val schoolDef = async { runCatchingCancellable { vault.api.catalog(genre = 23, limit = 24) } }
                    val relDef = async { runCatchingCancellable { vault.api.recentTranslations(limit = 30) }.getOrDefault(emptyList()) }
                    val ongoingRes = ongoingDef.await()
                    val thisYearRes = thisYearDef.await()
                    val popularRes = popularDef.await()
                    val haremRes = haremDef.await()
                    val fantasyRes = fantasyDef.await()
                    val schoolRes = schoolDef.await()
                    val rel = relDef.await()
                    val anyOk = ongoingRes.isSuccess || thisYearRes.isSuccess || popularRes.isSuccess ||
                        haremRes.isSuccess || fantasyRes.isSuccess || schoolRes.isSuccess
                    if (!anyOk) {
                        throw (ongoingRes.exceptionOrNull()
                            ?: popularRes.exceptionOrNull()
                            ?: thisYearRes.exceptionOrNull()
                            ?: IllegalStateException("Не удалось загрузить H365"))
                    }
                    H365HomeFeed(
                        ongoing = ongoingRes.getOrNull() ?: prev?.ongoing.orEmpty(),
                        thisYear = thisYearRes.getOrNull()?.filterNot { it.airing } ?: prev?.thisYear.orEmpty(),
                        popular = popularRes.getOrNull() ?: prev?.popular.orEmpty(),
                        harem = haremRes.getOrNull() ?: prev?.harem.orEmpty(),
                        fantasy = fantasyRes.getOrNull() ?: prev?.fantasy.orEmpty(),
                        school = schoolRes.getOrNull() ?: prev?.school.orEmpty(),
                    ) to rel
                }
            }.onSuccess { (f, rel) ->
                feed = f
                if (rel.isNotEmpty()) releasesRaw = rel
            }.onFailure {
                if (pull && feed != null) refreshError = it.userMessage()
                else error = it.userMessage()
            }
            loading = false
            refreshing = false
        }
    }

    fun quickPlay(e: WatchEntry, target: ContinuePlayTarget) {
        if (quickPlayBusyId == e.animeId) return
        val sid = e.animeId.toLongOrNull() ?: return
        val pick = picks[e.animeId]
        val stub = AnimeStub(e.animeId, e.title, e.poster)
        if (pick.isNullOrBlank() || account !is AccountState.SignedIn) {
            onOpenStub(sid, stub)
            return
        }
        quickPlayBusyId = e.animeId
        scope.launch {
            try {
                val s = runCatchingCancellable { vault.api.series(sid) }.getOrNull()
                val eps = s?.playable.orEmpty()
                if (s == null || eps.isEmpty()) {
                    onOpenStub(sid, stub)
                    return@launch
                }
                val idx = target.indexIn(eps)
                vault.launchingPlayer = true
                ctx.container.session = ctx.container.playbackPrivate(s.h365Stub(), eps, idx, pick, null)
                ctx.startActivity(Intent(ctx, PlayerActivity::class.java))
            } finally {
                if (quickPlayBusyId == e.animeId) quickPlayBusyId = null
            }
        }
    }

    LaunchedEffect(Unit) { load() }
    LifecycleResumeEffect(Unit) {
        vault.refreshListsIfStale()
        onPauseOrDispose {}
    }

    val listState = rememberLazyListState()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val year = remember { LocalDate.now().year }

    Box(Modifier.fillMaxSize().background(Nf.Ink)) {
        app.neifur.ui.NfPullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { load(pull = true); vault.refreshLists(countAiredNow = true, forceAired = true) },
            indicatorTopPadding = statusTop + 62.dp,
            refreshError = refreshError,
            modifier = Modifier.fillMaxSize(),
        ) {
            if (error != null && feed == null && cont.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    EmptyState(
                        "Не получилось загрузить H365",
                        error,
                        Icons.Rounded.WifiOff,
                        Modifier.padding(bottom = bottomBarContentPadding(24.dp)),
                        action = "Повторить",
                        onAction = { load() },
                    )
                }
            } else {
                val data = feed
                val heroItems = remember(data?.ongoing, data?.thisYear, heroStyle) {
                    if (heroStyle == HomeHeroStyle.None) emptyList()
                    else data?.ongoing?.take(7)?.ifEmpty { data.thisYear.take(7) }.orEmpty()
                }
                val ongoingRow = remember(data?.ongoing, heroStyle) {
                    if (heroStyle == HomeHeroStyle.None) data?.ongoing else data?.ongoing?.drop(7)
                }
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = bottomBarContentPadding()),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when (heroStyle) {
                        HomeHeroStyle.Poster -> item(key = "hero") {
                            val visible by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
                            if (data == null) H365HeroSkeleton(layout)
                            else H365Hero(heroItems, visible, layout, onOpen) { s -> onLongPress(s.h365Stub(), s, false) }
                        }
                        HomeHeroStyle.Showcase -> {
                            item(key = "hero-gap") { Spacer(Modifier.statusBarsPadding().height(64.dp)) }
                            item(key = "hero") {
                                val visible by remember { derivedStateOf { listState.firstVisibleItemIndex <= 1 } }
                                if (data == null) Box(
                                    Modifier.padding(horizontal = padH).fillMaxWidth().height(168.dp).clip(RoundedCornerShape(24.dp)).shimmer(),
                                ) else H365ShowcaseHero(heroItems, visible, layout, onOpen) { s -> onLongPress(s.h365Stub(), s, false) }
                            }
                        }
                        HomeHeroStyle.None -> item(key = "hero-gap") { Spacer(Modifier.statusBarsPadding().height(62.dp)) }
                    }

                    if (account is AccountState.SignedOut) {
                        item(key = "signin") {
                            H365HomeSignInBanner(
                                mainName = mainProfile?.name,
                                padH = padH,
                                onLinkMain = {
                                    scope.launch {
                                        vault.linkMainAccount().onFailure { onNotice(it.userMessage(), null) }
                                    }
                                },
                                onSignIn = onSignIn,
                            )
                        }
                    }

                    if (cont.isNotEmpty()) {
                        item(key = "continue") {
                            H365ContinueRow(
                                entries = cont,
                                listed = listsState.titles,
                                picks = picks,
                                busyId = quickPlayBusyId,
                                padH = padH,
                                onOpen = onOpenStub,
                                onQuickPlay = ::quickPlay,
                                onLongPress = { e -> onLongPress(AnimeStub(e.animeId, e.title, e.poster), null, true) },
                            )
                        }
                    }

                    if (fresh.isNotEmpty()) {
                        item(key = "fresh") {
                            H365FreshRow(fresh, layout, onOpen) { s -> onLongPress(s.h365Stub(), s, false) }
                        }
                    }

                    if (releases.isNotEmpty()) {
                        item(key = "releases") {
                            H365RecentReleasesRow(releases, padH, onOpen, onReleases) { s -> onLongPress(s.h365Stub(), s, false) }
                        }
                    }

                    val rows = listOf(
                        "ongoing" to "Сейчас выходит",
                        "year" to "Новинки $year года",
                        "popular" to "Топ по рейтингу",
                        "harem" to "Гарем",
                        "fantasy" to "Фэнтези",
                        "school" to "Школа",
                    )
                    rows.forEach { (key, title) ->
                        item(key = key) {
                            val list = when (key) {
                                "ongoing" -> ongoingRow
                                "year" -> data?.thisYear
                                "popular" -> data?.popular
                                "harem" -> data?.harem
                                "fantasy" -> data?.fantasy
                                else -> data?.school
                            }
                            if (loading && list == null || (list != null && list.isNotEmpty())) {
                                H365AnimeRow(title, list, marks, layout, onOpen) { s -> onLongPress(s.h365Stub(), s, false) }
                            }
                        }
                    }
                }
            }
        }

        // Translucent floating top bar fading smoothly on scroll
        val density = LocalDensity.current
        val barStartPx = remember(density) { with(density) { 80.dp.toPx() } }
        val barSpanPx = remember(density) { with(density) { 180.dp.toPx() } }
        val barAlpha by remember(barStartPx, barSpanPx, heroStyle) {
            derivedStateOf {
                if (heroStyle != HomeHeroStyle.Poster || listState.firstVisibleItemIndex > 0) 1f
                else ((listState.firstVisibleItemScrollOffset - barStartPx) / barSpanPx).coerceIn(0f, 1f)
            }
        }
        val inkColor = Nf.Ink
        val effectiveBarAlpha = if (feed == null && error != null) 1f else barAlpha
        val actionBg = if (heroStyle == HomeHeroStyle.Poster) lerp(Color(0x3D0A080C), Nf.Surface, effectiveBarAlpha) else Nf.Surface
        val actionBorder = if (heroStyle == HomeHeroStyle.Poster) lerp(Color(0x18FFFFFF), Nf.Line, effectiveBarAlpha) else Nf.Line
        Box(
            Modifier.fillMaxWidth()
                .then(
                    if (heroStyle == HomeHeroStyle.Poster) Modifier.background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent)))
                    else Modifier,
                )
                .drawBehind { drawRect(inkColor.copy(alpha = effectiveBarAlpha * 0.96f)) }
                .statusBarsPadding().padding(horizontal = padH, vertical = 10.dp),
        ) {
            H365Wordmark(Modifier.align(Alignment.CenterStart))
            Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape)
                        .background(if (blurPosters) H365Rose.copy(alpha = 0.22f) else actionBg)
                        .border(1.dp, if (blurPosters) H365Rose.copy(alpha = 0.5f) else actionBorder, CircleShape)
                        .pressable(0.9f, onClick = onToggleBlur),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (blurPosters) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        "Размытие обложек",
                        tint = if (blurPosters) H365Rose else Nf.Text,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(actionBg).border(1.dp, actionBorder, CircleShape)
                        .pressable(0.9f, onClick = onSearch),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Search, "Поиск", tint = Nf.Text, modifier = Modifier.size(20.dp)) }
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(actionBg).border(1.dp, actionBorder, CircleShape)
                        .pressable(0.9f, onClick = onExit),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, "Выйти из H365", tint = Nf.Text, modifier = Modifier.size(19.dp)) }
            }
        }
    }
}

@Composable
private fun H365HomeSignInBanner(
    mainName: String?,
    padH: Dp,
    onLinkMain: () -> Unit,
    onSignIn: () -> Unit,
) {
    Row(
        Modifier.padding(horizontal = padH, vertical = 10.dp).fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(H365Rose.copy(alpha = 0.16f), Nf.Surface)))
            .border(1.dp, H365Rose.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .pressable(0.98f) { if (mainName != null) onLinkMain() else onSignIn() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(H365Rose.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(if (mainName != null) Icons.Rounded.Favorite else Icons.Rounded.Lock, null, tint = H365Rose, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (mainName != null) "Войти как $mainName" else "Войти в Hentai 365",
                style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (mainName != null) "В один тап с вашего основного аккаунта" else "Для просмотра видео и ваших списков",
                style = Type.Caption, color = Nf.TextDim, maxLines = 1,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Rounded.ChevronRight, null, tint = H365Rose, modifier = Modifier.size(20.dp))
    }
}

private fun h365HeroHeight(layout: ScreenLayout) = if (layout.isTablet) {
    (layout.heightDp * 0.54f).coerceIn(380f, 470f).dp
} else {
    (layout.heightDp * 0.62f).coerceIn(420f, 560f).dp
}

@Composable
private fun H365HeroSkeleton(layout: ScreenLayout) {
    Box(Modifier.fillMaxWidth().height(h365HeroHeight(layout))) {
        Box(Modifier.fillMaxSize().shimmer())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Nf.Ink)))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun H365Hero(
    items: List<Series>,
    visible: Boolean,
    layout: ScreenLayout,
    open: (Series) -> Unit,
    onLongPress: (Series) -> Unit,
) {
    if (items.isEmpty()) return
    val height = h365HeroHeight(layout)
    val padH = layout.horizontalPadding
    val cyclic = items.size > 1
    val pageCount = if (cyclic) Int.MAX_VALUE else items.size
    val initialPage = remember(items.size) { if (cyclic) (Int.MAX_VALUE / 2).let { it - (it % items.size) } else 0 }
    val pager = rememberPagerState(initialPage = initialPage) { pageCount }
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(pager, items.size, visible, dragged, lifecycle) {
        if (!cyclic || !visible || dragged) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!pager.isScrollInProgress && pager.currentPageOffsetFraction != 0f) pager.scrollToPage(pager.currentPage)
            while (true) {
                delay(6500)
                if (!pager.isScrollInProgress) {
                    pager.animateScrollToPage(pager.currentPage + 1, animationSpec = tween(720, easing = NfMotion.EaseEmphasized))
                }
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(height)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
            val a = items[page % items.size]
            Box(Modifier.fillMaxSize().clipToBounds().pressable(0.985f, onLongClick = { onLongPress(a) }) { open(a) }) {
                if (layout.isTablet) {
                    H365PosterImage(
                        a.posterUrl,
                        Modifier.fillMaxSize().graphicsLayer {
                            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                            translationX = offset * size.width * 0.24f
                            scaleX = 1.28f; scaleY = 1.28f
                        }.blur(38.dp).alpha(0.5f),
                    )
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Nf.Ink.copy(0.88f), 0.55f to Nf.Ink.copy(0.52f), 1f to Nf.Ink.copy(0.22f))))
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Nf.Ink.copy(0.45f), 0.35f to Color.Transparent, 0.78f to Nf.Ink.copy(0.78f), 1f to Nf.Ink)))
                    val posterH = (height - 122.dp).coerceIn(220.dp, 320.dp)
                    Row(
                        Modifier.fillMaxSize().statusBarsPadding().padding(start = padH, end = padH + 8.dp, top = 54.dp, bottom = 46.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        H365HeroMeta(a, open, 28.sp, Modifier.weight(1f).padding(end = 36.dp).widthIn(max = 560.dp))
                        H365PosterImage(
                            a.posterUrl,
                            Modifier.height(posterH).aspectRatio(0.7f).shadow(24.dp, PosterShape, ambientColor = H365Rose, spotColor = Color.Black)
                                .clip(PosterShape).border(1.dp, Color(0x26FFFFFF), PosterShape),
                        )
                    }
                } else {
                    H365PosterImage(
                        a.posterUrl,
                        Modifier.fillMaxSize().graphicsLayer {
                            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                            translationX = offset * size.width * 0.32f
                            val s = 1.08f + offset.absoluteValue * 0.06f
                            scaleX = s; scaleY = s
                        },
                    )
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.38f to Color.Transparent, 0.72f to Nf.Ink.copy(0.78f), 1f to Nf.Ink)))
                    H365HeroMeta(
                        a, open, Type.Hero.fontSize,
                        Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp).padding(bottom = 44.dp).graphicsLayer {
                            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                            alpha = 1f - (offset.absoluteValue * 1.6f).coerceIn(0f, 1f)
                            translationX = -offset * 60.dp.toPx()
                        },
                    )
                }
            }
        }
        val activeIdx = pager.currentPage % items.size
        Row(Modifier.align(Alignment.BottomStart).padding(start = padH, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(items.size) { i ->
                val w by animateDpAsState(if (i == activeIdx) 22.dp else 6.dp, label = "hdot")
                Box(Modifier.height(4.dp).width(w).clip(CircleShape).background(if (i == activeIdx) H365Rose else Color(0x4DFFFFFF)))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun H365ShowcaseHero(
    items: List<Series>,
    visible: Boolean,
    layout: ScreenLayout,
    open: (Series) -> Unit,
    onLongPress: (Series) -> Unit,
) {
    if (items.isEmpty()) return
    val padH = layout.horizontalPadding
    val pager = rememberPagerState { items.size }
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(pager, items.size, visible, dragged, lifecycle) {
        if (items.size <= 1 || !visible || dragged) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(6500)
                if (!pager.isScrollInProgress) {
                    pager.animateScrollToPage((pager.currentPage + 1) % items.size, animationSpec = tween(700, easing = NfMotion.EaseEmphasized))
                }
            }
        }
    }
    Column(Modifier.padding(top = 8.dp)) {
        HorizontalPager(pager, contentPadding = PaddingValues(horizontal = padH), pageSpacing = 12.dp) { page ->
            val a = items[page]
            Row(
                Modifier.fillMaxWidth().height(172.dp).clip(RoundedCornerShape(24.dp))
                    .background(Brush.horizontalGradient(listOf(H365Rose.copy(alpha = 0.22f), Nf.Surface)))
                    .border(1.dp, H365Rose.copy(alpha = 0.3f), RoundedCornerShape(24.dp))
                    .pressable(0.985f, onLongClick = { onLongPress(a) }) { open(a) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                H365PosterImage(a.posterUrl, Modifier.fillMaxHeight().aspectRatio(0.7f).clip(RoundedCornerShape(14.dp)))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (a.airing) "СЕЙЧАС ВЫХОДИТ" else "НОВИНКА", style = Type.Overline, color = H365Rose)
                    Spacer(Modifier.height(5.dp))
                    Text(a.title, style = Type.Title.copy(fontSize = 16.5.sp), color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val g = a.genres.orEmpty().filterNot { it.id == 12 }.ifEmpty { a.genres.orEmpty() }.take(2).joinToString(" · ") { it.title }
                    if (g.isNotBlank()) Text(g, style = Type.Caption, color = Nf.TextDim, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.clip(CircleShape).background(Nf.Text).padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Nf.Ink, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Смотреть", style = Type.Label, color = Nf.Ink)
                        }
                        formatScore(a.score)?.let { sc ->
                            Spacer(Modifier.width(10.dp))
                            Icon(Icons.Rounded.Star, null, tint = Nf.Amber, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(sc, style = Type.Label, color = Nf.Text)
                        }
                    }
                }
            }
        }
        if (items.size > 1) {
            Row(Modifier.padding(start = padH, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(items.size) { i ->
                    val w by animateDpAsState(if (i == pager.currentPage) 20.dp else 6.dp, label = "hsd")
                    Box(Modifier.height(4.dp).width(w).clip(CircleShape).background(if (i == pager.currentPage) H365Rose else Nf.Line))
                }
            }
        }
    }
}

@Composable
private fun H365HeroMeta(a: Series, open: (Series) -> Unit, titleSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier) {
    Column(modifier) {
        Text(if (a.airing) "СЕЙЧАС ВЫХОДИТ" else "НОВИНКА", style = Type.Overline, color = H365Rose)
        Spacer(Modifier.height(8.dp))
        Text(a.title, style = Type.Hero.copy(fontSize = titleSize, lineHeight = titleSize * 1.18f), color = Nf.Text, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        val rawGenres = a.genres.orEmpty()
        val picked = rawGenres.filterNot { it.id == 12 }.ifEmpty { rawGenres }
        val genres = picked.take(3).joinToString(" · ") { it.title }
        val eps = if (a.numberOfEpisodes > 0) "${a.numberOfEpisodes} эп." else null
        Text(listOfNotNull(genres.takeIf { it.isNotBlank() }, eps).joinToString("  •  "), style = Type.Label, color = Nf.TextDim, maxLines = 1)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(CircleShape).background(Nf.Text).pressable { open(a) }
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
private fun H365AnimeRow(
    title: String,
    list: List<Series>?,
    marks: Map<Long, ListStatus?>,
    layout: ScreenLayout,
    open: (Series) -> Unit,
    onLongPress: (Series) -> Unit,
) {
    Column(Modifier.padding(top = 26.dp)) {
        SectionTitle(title, horizontalPadding = layout.horizontalPadding)
        Spacer(Modifier.height(14.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = layout.horizontalPadding), horizontalArrangement = Arrangement.spacedBy(if (layout.isTablet) 14.dp else 12.dp)) {
            if (list == null) items(if (layout.isTablet) 8 else 6) { PosterCardSkeleton(width = layout.posterCardWidth) }
            else items(list, key = { it.id }) { a ->
                H365PosterCard(
                    s = a,
                    width = layout.posterCardWidth,
                    listStatus = marks[a.id],
                    onLongClick = { onLongPress(a) },
                    onClick = { open(a) },
                )
            }
        }
    }
}

@Composable
private fun H365ContinueRow(
    entries: List<WatchEntry>,
    listed: Map<Long, ListedTitle>,
    picks: Map<String, String>,
    busyId: String?,
    padH: Dp,
    onOpen: (Long, AnimeStub) -> Unit,
    onQuickPlay: (WatchEntry, ContinuePlayTarget) -> Unit,
    onLongPress: (WatchEntry) -> Unit,
) {
    Column(Modifier.padding(top = 22.dp)) {
        SectionTitle("Продолжить просмотр", horizontalPadding = padH)
        Spacer(Modifier.height(14.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(entries, key = { it.animeId }) { e ->
                val sid = e.animeId.toLongOrNull() ?: return@items
                val (line, progress) = continueLine(e, listed[sid])
                val canQuickPlay = !picks[e.animeId].isNullOrBlank()
                val busy = busyId == e.animeId
                Row(
                    Modifier.width(280.dp).clip(RoundedCornerShape(20.dp)).background(Nf.Surface)
                        .border(1.dp, Nf.Line.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                        .pressable(onLongClick = { onLongPress(e) }) { onOpen(sid, AnimeStub(e.animeId, e.title, e.poster)) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    H365PosterImage(e.poster, Modifier.width(56.dp).aspectRatio(0.7f).clip(RoundedCornerShape(12.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.title, style = Type.Label, color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text(line, style = Type.Caption, color = Nf.TextMute, maxLines = 1)
                        Spacer(Modifier.height(9.dp))
                        Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Nf.Line)) {
                            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().clip(CircleShape).background(H365Rose))
                        }
                    }
                    if (canQuickPlay) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(H365Rose.copy(alpha = 0.16f))
                                .pressable(0.88f, enabled = !busy) { onQuickPlay(e, ContinuePlayTarget(e.episode, e.episodeId)) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = H365Rose)
                            else Icon(Icons.Rounded.PlayArrow, "Продолжить", tint = H365Rose, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun H365FreshRow(items: List<ListedTitle>, layout: ScreenLayout, open: (Series) -> Unit, onLongPress: (Series) -> Unit) {
    Column(Modifier.padding(top = 22.dp)) {
        SectionTitle("Новые серии", horizontalPadding = layout.horizontalPadding)
        Spacer(Modifier.height(14.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = layout.horizontalPadding), horizontalArrangement = Arrangement.spacedBy(if (layout.isTablet) 14.dp else 12.dp)) {
            items(items, key = { it.entry.seriesId }) { t ->
                val s = t.series ?: return@items
                Column(Modifier.width(layout.posterCardWidth).pressable(onLongClick = { onLongPress(s) }) { open(s) }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.7f).clip(PosterShape)) {
                        H365PosterImage(s.posterUrl ?: s.posterUrlSmall, Modifier.fillMaxSize())
                        Text(
                            if (t.behind == 1) "Новая" else "+${t.behind}",
                            style = Type.Caption, color = Nf.Ink,
                            modifier = Modifier.align(Alignment.BottomStart).padding(7.dp).clip(RoundedCornerShape(8.dp))
                                .background(Nf.Mint).padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                    Spacer(Modifier.height(9.dp))
                    Text(s.title, style = Type.Label, color = Nf.Text, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("Дальше ${t.entry.watched + 1} серия", style = Type.Caption, color = Nf.Mint, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun H365RecentReleasesRow(
    items: List<H365ReleaseEntry>,
    padH: Dp,
    open: (Series) -> Unit,
    onAll: () -> Unit,
    onLongPress: (Series) -> Unit,
) {
    val now = remember(items) { ZonedDateTime.now(ZoneId.systemDefault()) }
    Column(Modifier.padding(top = 22.dp)) {
        SectionTitle(
            text = "Свежие релизы",
            horizontalPadding = padH,
            trailing = {
                Row(
                    Modifier.pressable(0.93f, onClick = onAll).clip(CircleShape).background(Nf.Surface)
                        .border(1.dp, Nf.Line, CircleShape).padding(start = 11.dp, end = 7.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Bolt, null, tint = H365Rose, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Все релизы", style = Type.Caption, color = Nf.Text)
                    Icon(Icons.Rounded.ChevronRight, null, tint = Nf.TextMute, modifier = Modifier.size(16.dp))
                }
            },
        )
        Spacer(Modifier.height(14.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.id }) { item ->
                val kindColor = when {
                    item.kind == TranslationKind.Raw -> Nf.Mint
                    item.kind.isSubs -> Nf.Purple
                    else -> H365Rose
                }
                Row(
                    Modifier.width(272.dp).pressable(0.96f, onLongClick = { onLongPress(item.series) }) { open(item.series) }
                        .clip(RoundedCornerShape(20.dp)).background(Nf.Surface)
                        .border(1.dp, if (item.uncensored) Nf.Mint.copy(alpha = 0.25f) else Color(0x0DFFFFFF), RoundedCornerShape(20.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    H365PosterImage(item.series.posterUrlSmall ?: item.series.posterUrl, Modifier.width(48.dp).height(68.dp).clip(RoundedCornerShape(12.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.series.title, style = Type.Label, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(item.episodeLabel, style = Type.Caption, color = Nf.TextDim, maxLines = 1)
                            if (item.uncensored) Tag("Без цензуры", Nf.Mint)
                        }
                        Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(kindColor))
                            Text(
                                buildString {
                                    append(item.kind.short)
                                    if (item.studioName.isNotBlank() && item.studioName != "Без названия") append(" · ").append(item.studioName)
                                },
                                style = Type.Caption, color = kindColor, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            item.addedAt?.let { at ->
                                Text("· ${formatH365RelativeRelease(at, now)}", style = Type.Caption, color = Nf.TextMute, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- Catalog Tab --------------------------------------------------------------------------------------

private val h365Kinds = listOf(null to "Любой тип", "ova" to "OVA", "ona" to "ONA", "special" to "Спешл", "movie" to "Фильм")
private val h365Statuses = listOf(false to "Любой статус", true to "Онгоинг")

@Composable
internal fun H365CatalogTab(
    vault: H365Vault,
    pendingGenreId: Int?,
    onPendingGenreConsumed: () -> Unit,
    focusSearch: Boolean,
    onFocusSearchConsumed: () -> Unit,
    onOpen: (Series) -> Unit,
    onLongPress: (Series) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberNfHaptics()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val searchRequester = remember { FocusRequester() }
    val layout = rememberScreenLayout()
    val padH = layout.horizontalPadding
    val recent by vault.recentSearches.collectAsStateWithLifecycle()
    val listsState by vault.listsState.collectAsStateWithLifecycle()
    val marks = remember(listsState.titles) { listsState.titles.mapValues { it.value.status } }
    val years = remember { listOf<Pair<Int?, String>>(null to "Любой год") + (LocalDate.now().year + 1 downTo 1980).map { it to it.toString() } }

    var search by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    var airing by rememberSaveable { mutableStateOf(false) }
    var genreIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var year by rememberSaveable { mutableStateOf<Int?>(null) }
    var searchFocused by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<String?>(null) }

    var items by remember { mutableStateOf<List<Series>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var reloading by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var end by remember { mutableStateOf(false) }
    var serverOffset by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshError by remember { mutableStateOf<String?>(null) }
    var moreError by remember { mutableStateOf<String?>(null) }
    var catalogJob by remember { mutableStateOf<Job?>(null) }
    var catalogGen by remember { mutableIntStateOf(0) }

    // Random roulette
    var randomOpen by remember { mutableStateOf(false) }
    var randomPick by remember { mutableStateOf<Series?>(null) }
    var randomLoading by remember { mutableStateOf(false) }
    var randomHideListed by remember { mutableStateOf(true) }
    val randomSeen = remember { HashSet<Long>() }

    val grid = rememberLazyGridState()
    val hasFilters = kind != null || airing || genreIds.isNotEmpty() || year != null

    LaunchedEffect(pendingGenreId) {
        if (pendingGenreId != null) {
            genreIds = setOf(pendingGenreId)
            onPendingGenreConsumed()
        }
    }
    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            withFrameNanos { }
            delay(160)
            runCatching { searchRequester.requestFocus() }
            keyboard?.show()
            onFocusSearchConsumed()
        }
    }

    fun load(reset: Boolean, pull: Boolean = false) {
        if (!reset && (loading || reloading || catalogJob?.isActive == true)) return
        val reqQuery = search
        val reqKind = kind
        val reqAiring = airing
        val reqYear = year
        val reqGenres = genreIds
        val offset = if (reset) 0 else serverOffset
        val gen = if (reset) {
            catalogJob?.cancel()
            catalogGen + 1
        } else catalogGen
        if (reset) catalogGen = gen

        if (pull && items.isNotEmpty()) refreshing = true
        else if (reset && items.isNotEmpty()) reloading = true
        else loading = true
        if (reset) {
            error = null
            refreshError = null
            moreError = null
            if (!pull) {
                end = false
                serverOffset = 0
            }
        } else {
            moreError = null
        }
        catalogJob = scope.launch {
            runCatchingCancellable {
                vault.api.catalog(
                    query = reqQuery,
                    offset = offset,
                    limit = 30,
                    type = reqKind,
                    airing = reqAiring,
                    year = reqYear,
                    genreIds = reqGenres,
                )
            }.onSuccess { page ->
                if (gen != catalogGen) return@launch
                if (reset) {
                    val deduped = page.distinctBy { it.id }
                    items = deduped
                    serverOffset = page.size
                    end = page.size < 30
                } else {
                    val known = items.mapTo(HashSet()) { it.id }
                    val fresh = page.distinctBy { it.id }.filter { it.id !in known }
                    items = items + fresh
                    serverOffset += page.size
                    end = page.size < 30 || fresh.isEmpty()
                }
            }.onFailure {
                if (gen != catalogGen) return@launch
                when {
                    reset && pull -> refreshError = it.userMessage()
                    reset -> {
                        error = it.userMessage()
                        items = emptyList()
                    }
                    else -> moreError = it.userMessage()
                }
            }
            if (gen == catalogGen) {
                loading = false
                reloading = false
                refreshing = false
            }
        }
    }

    fun rollRandom() {
        randomOpen = true
        randomLoading = true
        scope.launch {
            val pool = ArrayList<Series>(items)
            if (pool.size <= 30 && !end) {
                val off = Random.nextInt(1, 8) * 30
                runCatchingCancellable {
                    vault.api.catalog(query = search, offset = off, limit = 30, type = kind, airing = airing, year = year, genreIds = genreIds)
                }.onSuccess { pool += it }
            }
            if (pool.isEmpty()) {
                runCatchingCancellable {
                    vault.api.catalog(query = search, offset = 0, limit = 30, type = kind, airing = airing, year = year, genreIds = genreIds)
                }.onSuccess { pool += it }
            }
            val listedIds = listsState.titles.keys
            val candidates = pool.distinctBy { it.id }.filterNot { it.id in randomSeen }.let { unseen ->
                val filtered = if (randomHideListed) unseen.filterNot { it.id in listedIds } else unseen
                filtered.ifEmpty { unseen }.ifEmpty { pool.distinctBy { it.id } }
            }
            val picked = candidates.randomOrNull()
            if (picked != null) {
                randomSeen.add(picked.id)
                randomPick = picked
            }
            randomLoading = false
        }
    }

    LaunchedEffect(search, kind, airing, genreIds, year) {
        delay(if (search.isBlank()) 0L else 350L)
        grid.scrollToItem(0)
        load(reset = true)
    }

    val nearEnd by remember(items.size) {
        derivedStateOf { items.isNotEmpty() && (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) >= items.size - 6 }
    }
    LaunchedEffect(nearEnd, end, loading, reloading, moreError) {
        if (nearEnd && !end && !loading && !reloading && moreError == null) load(reset = false)
    }

    val showRecent = searchFocused && search.isEmpty() && recent.isNotEmpty()
    val gridAlpha by animateFloatAsState(if (reloading) 0.45f else 1f, NfMotion.quickSpec(), label = "hg-a")

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = padH, end = padH, top = 14.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Каталог", style = Type.Display, color = Nf.Text, modifier = Modifier.weight(1f))
            Row(
                Modifier.height(36.dp).clip(CircleShape)
                    .background(H365Rose.copy(alpha = 0.14f))
                    .border(1.dp, H365Rose.copy(alpha = 0.42f), CircleShape)
                    .pressable(0.92f) { haptics.tick(); focus.clearFocus(); rollRandom() }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Casino, "Случайное", tint = H365Rose, modifier = Modifier.size(17.dp))
                Text("Случайное", style = Type.Label, color = Nf.Text)
            }
        }

        val borderCol by animateColorAsState(if (searchFocused || search.isNotEmpty()) H365Rose.copy(alpha = 0.55f) else Nf.Line, NfMotion.colorSpec(), label = "hsb")
        Row(
            Modifier.padding(horizontal = padH).fillMaxWidth().height(48.dp)
                .clip(CircleShape).background(Nf.Surface).border(1.dp, borderCol, CircleShape)
                .padding(horizontal = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = if (searchFocused || search.isNotEmpty()) H365Rose else Nf.TextMute, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
            Box(Modifier.weight(1f)) {
                if (search.isEmpty()) Text("Поиск по каталогу H365", style = Type.Body, color = Nf.TextMute, maxLines = 1)
                BasicTextField(
                    value = search,
                    onValueChange = { search = it },
                    singleLine = true,
                    textStyle = Type.Body.copy(color = Nf.Text),
                    cursorBrush = SolidColor(H365Rose),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (search.isNotBlank()) scope.launch { vault.prefs.addRecentSearch(search) }
                        focus.clearFocus()
                    }),
                    modifier = Modifier.fillMaxWidth().focusRequester(searchRequester).onFocusChanged { searchFocused = it.isFocused },
                )
            }
            if (search.isNotEmpty()) {
                Icon(
                    Icons.Rounded.Close, "Очистить", tint = Nf.TextDim,
                    modifier = Modifier.size(28.dp).clip(CircleShape).pressable(0.88f) { search = "" }.padding(4.dp),
                )
            }
        }

        AnimatedVisibility(showRecent, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(top = 10.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = padH), verticalAlignment = Alignment.CenterVertically) {
                    Text("НЕДАВНИЕ ЗАПРОСЫ", style = Type.Overline, color = Nf.TextMute, modifier = Modifier.weight(1f))
                    Text(
                        "Очистить", style = Type.Caption, color = Nf.TextDim,
                        modifier = Modifier.clip(CircleShape).pressable(0.92f) { scope.launch { vault.prefs.clearRecentSearches() } }.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recent, key = { it.lowercase() }) { term ->
                        Row(
                            Modifier.clip(CircleShape).background(Nf.Surface).border(1.dp, Nf.Line, CircleShape)
                                .pressable(0.95f) {
                                    search = term
                                    scope.launch { vault.prefs.addRecentSearch(term) }
                                    focus.clearFocus()
                                }.padding(start = 11.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.History, null, tint = H365Rose.copy(alpha = 0.85f), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(term, style = Type.Label, color = Nf.Text, maxLines = 1, modifier = Modifier.widthIn(max = 170.dp))
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Rounded.Close, "Удалить", tint = Nf.TextMute,
                                modifier = Modifier.size(20.dp).clip(CircleShape)
                                    .pressable(0.85f) { scope.launch { vault.prefs.removeRecentSearch(term) } }.padding(3.dp),
                            )
                        }
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = padH, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (hasFilters) {
                H365Chip("Сбросить", false, tint = Nf.Red, icon = Icons.Rounded.Close) {
                    kind = null; airing = false; genreIds = emptySet(); year = null
                }
            }
            H365Chip(h365Kinds.first { it.first == kind }.second, kind != null) { sheet = "kind" }
            H365Chip(h365Statuses.first { it.first == airing }.second, airing) { sheet = "status" }
            val gLabel = when {
                genreIds.isEmpty() -> "Жанр"
                genreIds.size == 1 -> H365Genres.firstOrNull { it.first == genreIds.first() }?.second ?: "1 жанр"
                else -> "Жанры (${genreIds.size})"
            }
            H365Chip(gLabel, genreIds.isNotEmpty()) { sheet = "genre" }
            H365Chip(year?.toString() ?: "Год", year != null) { sheet = "year" }
        }

        Box(Modifier.weight(1f).imePadding()) {
            app.neifur.ui.NfPullToRefreshBox(
                isRefreshing = refreshing,
                refreshError = refreshError,
                onRefresh = { load(reset = true, pull = true) },
                indicatorTopPadding = 8.dp,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    error != null && items.isEmpty() -> EmptyState("Не получилось загрузить", error, Icons.Rounded.WifiOff, action = "Повторить") { load(reset = true) }
                    !loading && !reloading && items.isEmpty() -> EmptyState(
                        "Ничего не нашлось",
                        "Попробуйте другое название или уберите фильтры",
                        Icons.Rounded.SearchOff,
                        action = if (hasFilters || search.isNotBlank()) "Сбросить фильтры" else null,
                        onAction = { search = ""; kind = null; airing = false; genreIds = emptySet(); year = null },
                    )
                    else -> Box(Modifier.fillMaxSize()) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(layout.posterColumns),
                            state = grid,
                            horizontalArrangement = Arrangement.spacedBy(if (layout.isTablet) 14.dp else 12.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(start = padH, end = padH, top = 4.dp, bottom = bottomBarContentPadding()),
                            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = gridAlpha },
                        ) {
                            if (items.isEmpty()) items(layout.posterColumns * 4) { PosterCardSkeleton(width = null) }
                            else {
                                items(items, key = { it.id }) { s ->
                                    H365PosterCard(
                                        s = s,
                                        width = null,
                                        listStatus = marks[s.id],
                                        onLongClick = {
                                            if (search.isNotBlank()) scope.launch { vault.prefs.addRecentSearch(search) }
                                            focus.clearFocus()
                                            onLongPress(s)
                                        },
                                        onClick = {
                                            if (search.isNotBlank()) scope.launch { vault.prefs.addRecentSearch(search) }
                                            focus.clearFocus()
                                            onOpen(s)
                                        },
                                    )
                                }
                                if (loading) item(span = { GridItemSpan(maxLineSpan) }) {
                                    Box(Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp, color = H365Rose)
                                    }
                                } else if (moreError != null) item(span = { GridItemSpan(maxLineSpan) }) {
                                    Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                                        H365Chip("Повторить загрузку", true) { load(reset = false) }
                                    }
                                }
                            }
                        }
                        if (reloading) {
                            LinearProgressIndicator(
                                color = H365Rose,
                                trackColor = Nf.Line.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth().height(2.dp).align(Alignment.TopCenter),
                            )
                        }
                    }
                }
            }
        }
    }

    when (sheet) {
        "kind" -> H365OptionSheet("Тип", h365Kinds, kind, { sheet = null }) { kind = it }
        "status" -> H365OptionSheet("Статус", h365Statuses, airing, { sheet = null }) { airing = it }
        "year" -> H365OptionSheet("Год", years, year, { sheet = null }) { year = it }
        "genre" -> {
            var draft by remember { mutableStateOf(genreIds) }
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            NfBottomSheet(onDismissRequest = { sheet = null }, sheetState = sheetState) { dismiss ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Жанры Hentai 365", style = Type.Display, color = Nf.Text, modifier = Modifier.weight(1f))
                        if (draft.isNotEmpty()) {
                            Text(
                                "Сбросить", style = Type.Label, color = Nf.Red,
                                modifier = Modifier.clip(CircleShape).pressable(0.92f) { draft = emptySet() }.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        H365Genres.forEach { (id, name) ->
                            val on = id in draft
                            H365Chip(name, on) { draft = if (on) draft - id else draft + id }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp))
                            .background(Brush.horizontalGradient(listOf(H365Rose, H365Pink)))
                            .pressable(0.97f) {
                                genreIds = draft
                                dismiss()
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            if (draft.isEmpty()) "Показать все" else "Применить (${draft.size})",
                            style = Type.Title.copy(fontSize = 15.sp), color = Nf.Ink,
                        )
                    }
                }
            }
        }
    }

    if (randomOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        NfBottomSheet(onDismissRequest = { randomOpen = false }, sheetState = sheetState) { dismiss ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Случайный тайтл", style = Type.Display, color = Nf.Text)
                Spacer(Modifier.height(16.dp))
                val picked = randomPick
                when {
                    randomLoading -> Box(Modifier.size(width = 160.dp, height = 228.dp).clip(PosterShape).shimmer())
                    picked != null -> {
                        H365PosterImage(picked.posterUrl ?: picked.posterUrlSmall, Modifier.size(width = 160.dp, height = 228.dp).clip(PosterShape))
                        Spacer(Modifier.height(14.dp))
                        Text(picked.title, style = Type.Title, color = Nf.Text, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val meta = listOfNotNull(
                            picked.score?.let { "★ ${formatScore(it)}" },
                            picked.year.takeIf { it > 0 }?.toString(),
                            kindLabel(picked.type).takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                        if (meta.isNotBlank()) Text(meta, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 4.dp))
                    }
                    else -> Text("По выбранным фильтрам ничего не нашлось", style = Type.Body, color = Nf.TextMute)
                }
                Spacer(Modifier.height(18.dp))
                if (listsState.titles.isNotEmpty()) {
                    H365Chip(
                        if (randomHideListed) "Скрыты из моих списков" else "Включая мои списки",
                        selected = randomHideListed,
                        icon = Icons.Rounded.Bookmark,
                    ) { randomHideListed = !randomHideListed }
                    Spacer(Modifier.height(14.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp))
                            .background(Nf.SurfaceHi).border(1.dp, Nf.Line, RoundedCornerShape(14.dp))
                            .pressable(0.96f, enabled = !randomLoading) { haptics.tick(); rollRandom() },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Rounded.Casino, null, tint = H365Rose, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Ещё раз", style = Type.Label, color = Nf.Text)
                    }
                    if (picked != null) {
                        Row(
                            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp))
                                .background(Brush.horizontalGradient(listOf(H365Rose, H365Pink)))
                                .pressable(0.96f) { dismiss(); onOpen(picked) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Nf.Ink, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Открыть", style = Type.Title.copy(fontSize = 15.sp), color = Nf.Ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> H365OptionSheet(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onDismiss: () -> Unit,
    onPick: (T) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    NfBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) { dismiss ->
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text(title, style = Type.Display, color = Nf.Text, modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp))
            Spacer(Modifier.height(6.dp))
            LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(options.size) { i ->
                    val (value, label) = options[i]
                    val on = value == selected
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(if (on) H365Rose.copy(alpha = 0.16f) else Color.Transparent)
                            .pressable(0.98f) { onPick(value); dismiss() }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, style = Type.Title.copy(fontSize = 15.sp), color = if (on) H365Rose else Nf.Text, modifier = Modifier.weight(1f))
                        if (on) Icon(Icons.Rounded.Check, null, tint = H365Rose, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}

// --- Releases Tab -------------------------------------------------------------------------------------

private const val H365_RELEASES_PAGE = 50

@Composable
internal fun H365ReleasesTab(
    vault: H365Vault,
    onOpen: (Series) -> Unit,
    onLongPress: (Series) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val padH = rememberScreenLayout().horizontalPadding
    val listsState by vault.listsState.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }

    var filter by rememberSaveable { mutableStateOf(H365ReleaseFilter.All) }
    var onlyMine by rememberSaveable { mutableStateOf(false) }
    var onlyUncensored by rememberSaveable { mutableStateOf(false) }
    var raw by remember { mutableStateOf<List<Translation>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var end by remember { mutableStateOf(false) }
    var serverOffset by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshError by remember { mutableStateOf<String?>(null) }
    var moreError by remember { mutableStateOf<String?>(null) }
    var releasesJob by remember { mutableStateOf<Job?>(null) }
    var releasesGen by remember { mutableIntStateOf(0) }

    val entries = remember(raw, listsState.titles, onlyMine, onlyUncensored) {
        buildH365ReleaseEntries(raw, listsState.titles, onlyMine, onlyUncensored, zone)
    }
    val groups = remember(entries) { groupH365ReleasesByDay(entries) }
    val now = remember(raw) { ZonedDateTime.now(zone) }
    val listState = rememberLazyListState()

    fun load(reset: Boolean, pull: Boolean = false) {
        if (!reset && (loading || loadingMore || releasesJob?.isActive == true)) return
        val reqType = filter.apiType
        val offset = if (reset) 0 else serverOffset
        val gen = if (reset) {
            releasesJob?.cancel()
            releasesGen + 1
        } else releasesGen
        if (reset) releasesGen = gen

        if (pull && raw.isNotEmpty()) refreshing = true
        else if (reset) loading = true
        else loadingMore = true
        if (reset) {
            refreshError = null
            moreError = null
            if (!pull) {
                error = null
                end = false
                serverOffset = 0
            }
        } else {
            moreError = null
        }
        releasesJob = scope.launch {
            runCatchingCancellable {
                vault.api.recentTranslations(type = reqType, limit = H365_RELEASES_PAGE, offset = offset)
            }.onSuccess { list ->
                if (gen != releasesGen) return@launch
                if (reset) {
                    val deduped = list.distinctBy { it.id }
                    raw = deduped
                    serverOffset = list.size
                    end = list.size < H365_RELEASES_PAGE
                } else {
                    val known = raw.mapTo(HashSet()) { it.id }
                    val fresh = list.distinctBy { it.id }.filter { it.id !in known }
                    raw = raw + fresh
                    serverOffset += list.size
                    end = list.size < H365_RELEASES_PAGE || fresh.isEmpty()
                }
            }.onFailure {
                if (gen != releasesGen) return@launch
                when {
                    reset && pull -> refreshError = it.userMessage()
                    reset -> {
                        error = it.userMessage()
                        raw = emptyList()
                    }
                    else -> moreError = it.userMessage()
                }
            }
            if (gen == releasesGen) {
                loading = false
                refreshing = false
                loadingMore = false
            }
        }
    }

    LaunchedEffect(filter) { load(reset = true) }

    val nearEnd by remember(entries.size) {
        derivedStateOf {
            val info = listState.layoutInfo
            info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 6
        }
    }
    LaunchedEffect(nearEnd, end, loading, loadingMore, moreError) {
        if (nearEnd && !end && !loading && !loadingMore && moreError == null && raw.isNotEmpty()) load(reset = false)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.fillMaxWidth().padding(start = padH, end = padH, top = 14.dp, bottom = 10.dp)) {
            Text("Свежие релизы", style = Type.Display, color = Nf.Text)
            Text("Последние переводы и серии Hentai 365", style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 2.dp))
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = padH),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 10.dp),
        ) {
            items(H365ReleaseFilter.entries) { f ->
                H365Chip(f.label, selected = filter == f) { filter = f }
            }
            item {
                H365Chip("Без цензуры", selected = onlyUncensored, tint = Nf.Mint, icon = Icons.Rounded.Verified) {
                    onlyUncensored = !onlyUncensored
                }
            }
            if (listsState.loaded && listsState.titles.isNotEmpty()) {
                item {
                    H365Chip("Мои", selected = onlyMine, tint = Nf.Purple, icon = Icons.Rounded.Bookmark) {
                        onlyMine = !onlyMine
                    }
                }
            }
        }
        Box(Modifier.weight(1f)) {
            app.neifur.ui.NfPullToRefreshBox(
                isRefreshing = refreshing,
                refreshError = refreshError,
                onRefresh = { load(reset = true, pull = true) },
                indicatorTopPadding = 8.dp,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    loading && raw.isEmpty() -> Column(Modifier.padding(horizontal = padH), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(6) { Box(Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(20.dp)).shimmer()) }
                    }
                    error != null && raw.isEmpty() -> EmptyState("Не получилось загрузить релизы", error, Icons.Rounded.WifiOff, action = "Повторить") { load(reset = true) }
                    entries.isEmpty() -> EmptyState(
                        "Ничего не нашлось",
                        if (onlyUncensored || onlyMine) "Попробуйте снять фильтр «Без цензуры» или «Мои»" else "Свежих переводов пока нет",
                        Icons.Rounded.Bolt,
                    )
                    else -> LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(start = padH, end = padH, bottom = bottomBarContentPadding()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        groups.forEach { (day, list) ->
                            item(key = "day-${day ?: "recent"}") {
                                Text(
                                    formatH365ReleaseDay(day, today).uppercase(),
                                    style = Type.Overline,
                                    color = Nf.TextMute,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp),
                                )
                            }
                            items(list, key = { it.id }) { item ->
                                H365ReleaseCard(item, now, onLongClick = { onLongPress(item.series) }) { onOpen(item.series) }
                            }
                        }
                        if (loadingMore) item(key = "more") {
                            Box(Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(22.dp), color = H365Rose, strokeWidth = 2.5.dp)
                            }
                        } else if (moreError != null) item(key = "more-err") {
                            Box(Modifier.fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
                                H365Chip("Повторить загрузку", true) { load(reset = false) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun H365ReleaseCard(item: H365ReleaseEntry, now: ZonedDateTime, onLongClick: () -> Unit, onClick: () -> Unit) {
    val border = when (item.status) {
        ListStatus.Watching -> Nf.Mint.copy(alpha = 0.35f)
        ListStatus.Planned -> Nf.Purple.copy(alpha = 0.30f)
        else -> Color(0x0DFFFFFF)
    }
    val kindTint = when {
        item.kind == TranslationKind.Raw -> Nf.Mint
        item.kind.isSubs -> Nf.Purple
        else -> H365Rose
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nf.Surface)
            .border(1.dp, border, RoundedCornerShape(20.dp))
            .pressable(0.98f, onLongClick = onLongClick, onClick = onClick)
            .padding(11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            H365PosterImage(item.series.posterUrlSmall ?: item.series.posterUrl, Modifier.width(56.dp).aspectRatio(0.7f).clip(RoundedCornerShape(12.dp)))
            item.status?.let { st ->
                Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp).clip(CircleShape).background(Nf.ScrimChip), contentAlignment = Alignment.Center) {
                    Icon(statusIcon(st), st.title, tint = statusColor(st), modifier = Modifier.size(12.dp))
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.series.title, style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(item.episodeLabel, style = Type.Caption, color = Nf.TextDim, maxLines = 1)
                if (item.uncensored) Tag("Без цензуры", Nf.Mint)
                if (item.qualityLabel.isNotBlank()) Text(item.qualityLabel, style = Type.Caption, color = Nf.TextMute, maxLines = 1)
            }
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    buildString {
                        append(item.kind.short)
                        if (item.studioName.isNotBlank() && item.studioName != "Без названия") append(" · ").append(item.studioName)
                    },
                    style = Type.Caption, color = kindTint, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                item.addedAt?.let { at ->
                    Text("·", style = Type.Caption, color = Nf.TextMute)
                    Text(formatH365RelativeRelease(at, now), style = Type.Caption, color = Nf.TextMute, maxLines = 1)
                }
            }
        }
    }
}

// --- Lists Tab ----------------------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun H365ListsTab(
    vault: H365Vault,
    account: AccountState,
    onSignIn: () -> Unit,
    onSettings: () -> Unit,
    onOpen: (Long, AnimeStub) -> Unit,
    onNotice: (String, (() -> Unit)?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val layout = rememberScreenLayout()
    val cols = layout.posterColumns
    val wideSpan = layout.wideSpan
    val padH = layout.horizontalPadding
    val listsState by vault.listsState.collectAsStateWithLifecycle()
    val history by vault.history.collectAsStateWithLifecycle()
    val favorites by vault.favorites.collectAsStateWithLifecycle()
    val mainAccount by vault.mainAccount.collectAsStateWithLifecycle()
    val mainProfile = (mainAccount as? AccountState.SignedIn)?.profile

    var status by rememberSaveable { mutableStateOf(ListStatus.Watching) }
    var quickFilter by rememberSaveable { mutableStateOf(ListQuickFilter.All) }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(ListSort.Default) }
    var sortSheet by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ListedTitle?>(null) }
    var undoGen by remember { mutableIntStateOf(0) }

    val signedIn = account is AccountState.SignedIn
    LaunchedEffect(signedIn) { if (signedIn) vault.refreshListsIfStale() }

    val baseItems = remember(listsState, status, history, query, sort) {
        listsState.display(status, history, query, sort)
    }
    val quickOptions = remember(status) { quickFiltersFor(status) }
    val items = remember(baseItems, status, quickFilter) {
        applyListQuickFilter(baseItems, status, quickFilter)
    }
    val otherMatches = remember(listsState, status, query, baseItems.isEmpty()) {
        if (baseItems.isEmpty() && query.isNotBlank()) listsState.matchesInOtherTabs(status, query) else emptyList()
    }
    val wide = isLibraryWide(status, LocalAppearance.current.libraryLayout)

    fun restore(t: ListedTitle, prevStatus: ListStatus?, prevWatched: Int, prevScore: Int?) {
        undoGen++
        scope.launch {
            vault.updateList(t.entry.seriesId, prevStatus, prevWatched, prevScore, series = t.series, title = t.entry.title)
                .onFailure { onNotice(it.userMessage(), null) }
        }
    }

    fun bump(t: ListedTitle) {
        val prevStatus = t.status
        val prevWatched = t.entry.watched
        val prevScore = t.entry.score
        val next = prevWatched + 1
        val total = t.total
        val completed = total != null && !t.airing && next >= total
        val msg = if (completed) "Перенесено в «Просмотрено»" else "Отмечена ${if (total != null) minOf(next, total) else next} серия"
        scope.launch {
            vault.bump(t.entry.seriesId)
                .onSuccess { onNotice(msg) { restore(t, prevStatus, prevWatched, prevScore) } }
                .onFailure { onNotice(it.userMessage(), null) }
        }
    }

    fun quickComplete(t: ListedTitle) {
        val ps = t.status; val pw = t.entry.watched; val psc = t.entry.score
        val nw = quickWatchedFor(ListStatus.Completed, pw, t.total, t.aired, t.series?.isMovie == true)
        onNotice("Перенесено в «Просмотрено»") { restore(t, ps, pw, psc) }
        scope.launch {
            vault.updateList(t.entry.seriesId, ListStatus.Completed, nw, psc, series = t.series, title = t.entry.title)
                .onFailure { undoGen++; onNotice(it.userMessage(), null) }
        }
    }

    fun quickRemove(t: ListedTitle) {
        val ps = t.status; val pw = t.entry.watched; val psc = t.entry.score
        onNotice("Убрано из списка") { restore(t, ps, pw, psc) }
        scope.launch {
            vault.updateList(t.entry.seriesId, null, 0, null)
                .onFailure { undoGen++; onNotice(it.userMessage(), null) }
        }
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    app.neifur.ui.NfPullToRefreshBox(
        isRefreshing = signedIn && listsState.loading && listsState.loaded,
        refreshError = if (signedIn && listsState.loaded) listsState.error else null,
        onRefresh = { if (signedIn) vault.refreshLists(countAiredNow = true, forceAired = true) },
        indicatorTopPadding = statusTop + 8.dp,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyVerticalGrid(
            GridCells.Fixed(cols),
            contentPadding = PaddingValues(start = padH, end = padH, bottom = bottomBarContentPadding()),
            horizontalArrangement = Arrangement.spacedBy(if (layout.isTablet) 14.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().statusBarsPadding().imePadding(),
        ) {
            item(span = { GridItemSpan(cols) }, key = "head") {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Списки", style = Type.Display, color = Nf.Text, modifier = Modifier.weight(1f))
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(Nf.Surface).border(1.dp, Nf.Line, CircleShape)
                            .pressable(0.9f, onClick = onSettings),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Settings, "Настройки H365", tint = Nf.TextDim, modifier = Modifier.size(20.dp)) }
                }
            }

            item(span = { GridItemSpan(cols) }, key = "acc") {
                when (account) {
                    is AccountState.SignedIn -> {
                        val sub = formatSubscriptionBadge(account.profile.subscribed, account.profile.subscribedUntil)
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                                .background(Brush.horizontalGradient(listOf(H365Rose.copy(alpha = 0.14f), Nf.Surface)))
                                .border(1.dp, H365Rose.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                H365AvatarImage(account.profile.avatarUrl, account.profile.name, Modifier.size(44.dp).clip(CircleShape))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(account.profile.name, style = Type.Title, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Hentai 365 · ID ${account.profile.id}", style = Type.Caption, color = Nf.TextMute)
                                }
                                Box(
                                    Modifier.size(36.dp).clip(CircleShape).background(Nf.Ink).border(1.dp, Nf.Line, CircleShape)
                                        .pressable(0.88f) { vault.logout() },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.AutoMirrored.Rounded.Logout, "Выйти", tint = Nf.TextDim, modifier = Modifier.size(18.dp)) }
                            }
                            if (sub != null) {
                                val tint = if (sub.warning) Nf.Amber else Nf.Mint
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.10f))
                                        .border(1.dp, tint.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(sub.title, style = Type.Caption, color = tint, modifier = Modifier.weight(1f))
                                    sub.detail?.let { Text(it, style = Type.Caption, color = Nf.TextDim) }
                                }
                            }
                        }
                    }
                    else -> Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                            .background(Brush.horizontalGradient(listOf(H365Rose.copy(alpha = 0.16f), Nf.Surface)))
                            .border(1.dp, H365Rose.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Войдите, чтобы видеть списки", style = Type.Title, color = Nf.Text)
                        Text("Смотрю, запланировано и просмотрено синхронизируются с Hentai 365.", style = Type.Caption, color = Nf.TextDim)
                        if (mainProfile != null) {
                            Row(
                                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp))
                                    .background(Brush.horizontalGradient(listOf(H365Rose, H365Pink)))
                                    .pressable(0.97f) {
                                        scope.launch { vault.linkMainAccount().onFailure { onNotice(it.userMessage(), null) } }
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Text("Войти как ${mainProfile.name}", style = Type.Title.copy(fontSize = 14.5.sp), color = Nf.Ink)
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (mainProfile != null) Nf.Ink else H365Rose)
                                .border(1.dp, if (mainProfile != null) Nf.Line else Color.Transparent, RoundedCornerShape(14.dp))
                                .pressable(0.97f, onClick = onSignIn),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.Rounded.Lock, null, tint = if (mainProfile != null) Nf.TextDim else Nf.Ink, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(if (mainProfile != null) "Другой аккаунт" else "Войти в Hentai 365", style = Type.Label, color = if (mainProfile != null) Nf.Text else Nf.Ink)
                        }
                    }
                }
            }

            if (signedIn) {
                item(span = { GridItemSpan(cols) }, key = "tabs") {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ListOrder.forEach { st ->
                            val cnt = listsState.count(st)
                            H365Chip(if (listsState.loaded) "${st.title} · $cnt" else st.title, status == st, tint = statusColor(st)) {
                                if (st != status) { status = st; quickFilter = ListQuickFilter.All }
                            }
                        }
                    }
                }
                if (listsState.loaded && (listsState.count(status) > 0 || query.isNotBlank())) {
                    item(span = { GridItemSpan(cols) }, key = "tools") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                Modifier.weight(1f).height(42.dp).clip(CircleShape).background(Nf.Surface)
                                    .border(1.dp, if (query.isNotBlank()) H365Rose.copy(0.5f) else Nf.Line, CircleShape)
                                    .padding(horizontal = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Search, null, tint = if (query.isNotBlank()) H365Rose else Nf.TextMute, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.weight(1f)) {
                                    if (query.isEmpty()) Text("Поиск в «${status.title}»", style = Type.Body.copy(fontSize = 13.5.sp), color = Nf.TextMute, maxLines = 1)
                                    BasicTextField(
                                        value = query, onValueChange = { query = it }, singleLine = true,
                                        textStyle = Type.Body.copy(fontSize = 13.5.sp, color = Nf.Text),
                                        cursorBrush = SolidColor(H365Rose),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (query.isNotEmpty()) {
                                    Icon(Icons.Rounded.Close, "Очистить", tint = Nf.TextDim, modifier = Modifier.size(20.dp).pressable(0.85f) { query = "" })
                                }
                            }
                            Row(
                                Modifier.height(42.dp).clip(CircleShape)
                                    .background(if (sort != ListSort.Default) H365Rose.copy(0.16f) else Nf.Surface)
                                    .border(1.dp, if (sort != ListSort.Default) H365Rose.copy(0.5f) else Nf.Line, CircleShape)
                                    .pressable(0.93f) { focus.clearFocus(); sortSheet = true }.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, null, tint = if (sort != ListSort.Default) H365Rose else Nf.TextDim, modifier = Modifier.size(18.dp))
                                Text(sort.chip, style = Type.Caption, color = Nf.Text)
                            }
                        }
                    }
                }
                if (listsState.loaded && quickOptions.isNotEmpty() && listsState.count(status) > 0) {
                    item(span = { GridItemSpan(cols) }, key = "qf") {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            quickOptions.forEach { qf -> H365Chip(qf.label, quickFilter == qf) { quickFilter = qf } }
                        }
                    }
                }
                when {
                    !listsState.loaded && listsState.error != null -> item(span = { GridItemSpan(cols) }) {
                        EmptyState("Не получилось загрузить списки", listsState.error, Icons.Rounded.WifiOff, action = "Повторить") { vault.refreshLists(countAiredNow = true) }
                    }
                    !listsState.loaded -> items(if (wide) 5 else cols * 3, span = { GridItemSpan(if (wide) wideSpan else 1) }) {
                        if (wide) Box(Modifier.fillMaxWidth().height(98.dp).clip(RoundedCornerShape(20.dp)).shimmer())
                        else PosterCardSkeleton(width = null)
                    }
                    items.isEmpty() && baseItems.isNotEmpty() && quickFilter != ListQuickFilter.All -> item(span = { GridItemSpan(cols) }) {
                        EmptyState("Нет подходящих тайтлов", "По фильтру «${quickFilter.label}» пусто", Icons.Rounded.FilterList, action = "Показать все") { quickFilter = ListQuickFilter.All }
                    }
                    items.isEmpty() && query.isNotBlank() -> item(span = { GridItemSpan(cols) }) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("В «${status.title}» ничего не нашлось", style = Type.Body, color = Nf.TextDim)
                            if (otherMatches.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    otherMatches.forEach { (st, n) ->
                                        H365Chip("${st.title} ($n)", false, tint = statusColor(st)) { status = st; quickFilter = ListQuickFilter.All }
                                    }
                                }
                            }
                        }
                    }
                    items.isEmpty() -> item(span = { GridItemSpan(cols) }) {
                        Text("В этом списке пока пусто", style = Type.Body, color = Nf.TextMute, modifier = Modifier.padding(vertical = 24.dp))
                    }
                    wide -> items(items, key = { "hw${it.entry.seriesId}" }, span = { GridItemSpan(wideSpan) }) { t ->
                        H365SwipeWideRow(
                            t = t,
                            undoGen = undoGen,
                            onOpen = { onOpen(t.entry.seriesId, AnimeStub(t.entry.seriesId.toString(), t.series?.title ?: t.entry.title, normalizeH365PosterUrl(t.series?.posterUrl ?: t.entry.posterUrl))) },
                            onEdit = { editing = t },
                            onBump = { bump(t) },
                            onComplete = { quickComplete(t) },
                            onRemove = { quickRemove(t) },
                        )
                    }
                    else -> items(items, key = { "hg${it.entry.seriesId}" }) { t ->
                        H365ListGridCard(
                            t = t,
                            onOpen = { onOpen(t.entry.seriesId, AnimeStub(t.entry.seriesId.toString(), t.series?.title ?: t.entry.title, normalizeH365PosterUrl(t.series?.posterUrl ?: t.entry.posterUrl))) },
                            onEdit = { editing = t },
                        )
                    }
                }
            } else if (favorites.isNotEmpty()) {
                item(span = { GridItemSpan(cols) }, key = "fav-h") {
                    Text("Избранное на этом телефоне", style = Type.Section, color = Nf.Text, modifier = Modifier.padding(top = 8.dp))
                }
                items(favorites, key = { "hf-${it.id}" }) { f ->
                    val id = f.id.toLongOrNull() ?: return@items
                    Column(Modifier.pressable { onOpen(id, AnimeStub(f.id, f.title, f.poster, f.kind, f.year, f.score)) }) {
                        Box(Modifier.fillMaxWidth().aspectRatio(0.7f).clip(PosterShape)) {
                            H365PosterImage(f.poster, Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(f.title, style = Type.Label, color = Nf.Text, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    editing?.let { t ->
        val live = listsState.titles[t.entry.seriesId] ?: t
        ListEditor(
            title = live.series?.title ?: live.entry.title,
            record = if (listsState.titles.containsKey(t.entry.seriesId)) ListRecord(live.status, live.entry.watched, live.entry.score) else ListRecord(null, 0, null),
            total = live.total,
            aired = live.aired,
            isMovie = live.series?.isMovie == true,
            airing = live.airing,
            onDismiss = { editing = null },
            onChange = { st, w, sc ->
                scope.launch {
                    vault.updateList(live.entry.seriesId, st, w, sc, series = live.series, title = live.entry.title)
                        .onFailure { onNotice(it.userMessage(), null) }
                }
            },
        )
    }

    if (sortSheet) {
        H365OptionSheet(
            title = "Сортировка",
            options = ListSort.entries.map { it to it.label },
            selected = sort,
            onDismiss = { sortSheet = false },
            onPick = { sort = it },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun H365SwipeWideRow(
    t: ListedTitle,
    undoGen: Int,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onBump: () -> Unit,
    onComplete: () -> Unit,
    onRemove: () -> Unit,
) {
    val haptics = rememberNfHaptics()
    val canComplete = t.status != ListStatus.Completed
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            when (v) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (canComplete) { haptics.confirm(); onComplete(); true } else false
                }
                SwipeToDismissBoxValue.EndToStart -> { haptics.confirm(); onRemove(); true }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
        positionalThreshold = { it * 0.4f },
    )
    LaunchedEffect(undoGen) { if (state.currentValue != SwipeToDismissBoxValue.Settled) state.snapTo(SwipeToDismissBoxValue.Settled) }

    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = canComplete,
        backgroundContent = {
            val dir = state.dismissDirection
            val bg = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> Nf.Mint.copy(alpha = 0.2f)
                SwipeToDismissBoxValue.EndToStart -> Nf.Red.copy(alpha = 0.2f)
                else -> Color.Transparent
            }
            Row(
                Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(bg).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (dir == SwipeToDismissBoxValue.EndToStart) Arrangement.End else Arrangement.Start,
            ) {
                if (dir == SwipeToDismissBoxValue.StartToEnd && canComplete) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Nf.Mint)
                    Spacer(Modifier.width(8.dp))
                    Text("Просмотрено", style = Type.Label, color = Nf.Mint)
                } else if (dir == SwipeToDismissBoxValue.EndToStart) {
                    Text("Убрать", style = Type.Label, color = Nf.Red)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Rounded.DeleteOutline, null, tint = Nf.Red)
                }
            }
        },
    ) {
        val total = t.total
        val watched = t.entry.watched
        val frac = if (total != null && total > 0) (watched.toFloat() / total).coerceIn(0f, 1f) else 0f
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nf.Surface)
                .border(1.dp, Nf.Line.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                .combinedClickable(onClick = onOpen, onLongClick = { haptics.tick(); onEdit() })
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            H365PosterImage(t.series?.posterUrlSmall ?: t.series?.posterUrl ?: t.entry.posterUrl, Modifier.width(54.dp).aspectRatio(0.7f).clip(RoundedCornerShape(12.dp)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t.series?.title ?: t.entry.title, style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(total?.let { "$watched из $it" } ?: "$watched сер.", style = Type.Caption, color = Nf.TextDim)
                    if (t.behind > 0) Tag(if (t.behind == 1) "Новая" else "+${t.behind}", Nf.Mint)
                    t.entry.score?.let { Text("★ $it", style = Type.Caption, color = Nf.Amber) }
                }
                if (total != null && total > 0) {
                    Spacer(Modifier.height(7.dp))
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Nf.Line)) {
                        Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(CircleShape).background(statusColor(t.status)))
                    }
                }
            }
            if (t.status == ListStatus.Watching && (total == null || watched < total)) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(H365Rose.copy(alpha = 0.16f))
                        .border(1.dp, H365Rose.copy(alpha = 0.35f), CircleShape)
                        .pressable(0.88f) { haptics.tick(); onBump() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Add, "+1 серия", tint = H365Rose, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun H365ListGridCard(t: ListedTitle, onOpen: () -> Unit, onEdit: () -> Unit) {
    val total = t.total
    val frac = if (total != null && total > 0) (t.entry.watched.toFloat() / total).coerceIn(0f, 1f) else 0f
    Column(Modifier.pressable(onLongClick = onEdit, onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.7f).clip(PosterShape)) {
            H365PosterImage(t.series?.posterUrl ?: t.series?.posterUrlSmall ?: t.entry.posterUrl, Modifier.fillMaxSize())
            t.entry.score?.let { sc ->
                Row(
                    Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(8.dp)).background(Nf.ScrimBadge)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Star, null, tint = Nf.Amber, modifier = Modifier.size(11.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(sc.toString(), style = Type.Caption, color = Nf.Text)
                }
            }
            if (t.entry.watched > 0 && total != null && total > 0) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(Color(0x66000000))) {
                    Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(statusColor(t.status)))
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(t.series?.title ?: t.entry.title, style = Type.Label, color = Nf.Text, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val prog = total?.let { "${t.entry.watched}/$it" } ?: if (t.entry.watched > 0) "${t.entry.watched} сер." else " "
        Text(prog, style = Type.Caption, color = Nf.TextMute, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
    }
}
