@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.neifur.h365

import android.content.Intent
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.neifur.AnimeStub
import app.neifur.container
import app.neifur.core.runCatchingCancellable
import app.neifur.core.userMessage
import app.neifur.data.WatchEntry
import app.neifur.data.a365.AccountState
import app.neifur.data.a365.Episode
import app.neifur.data.a365.ListRecord
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.Series
import app.neifur.data.a365.Studios
import app.neifur.data.a365.Translation
import app.neifur.data.a365.TranslationKind
import app.neifur.data.findForEpisode
import app.neifur.data.shikimori.kindLabel
import app.neifur.data.shikimori.statusLabel
import app.neifur.player.PlayerActivity
import app.neifur.ui.EmptyState
import app.neifur.ui.FavouriteDot
import app.neifur.ui.FavouriteStar
import app.neifur.ui.FavouriteTint
import app.neifur.ui.ListOverline
import app.neifur.ui.Nf
import app.neifur.ui.NfBottomSheet
import app.neifur.ui.NfMotion
import app.neifur.ui.Pill
import app.neifur.ui.SectionTitle
import app.neifur.ui.Tag
import app.neifur.ui.Type
import app.neifur.ui.formatScore
import app.neifur.ui.pressable
import app.neifur.ui.rememberNfHaptics
import app.neifur.ui.rememberScreenLayout
import app.neifur.ui.screens.CoverageBar
import app.neifur.ui.screens.ListEditor
import app.neifur.ui.screens.SheetPage
import app.neifur.ui.screens.continueTargetFor
import app.neifur.ui.screens.ContinuePlayTarget
import app.neifur.ui.screens.indexIn
import app.neifur.ui.screens.kindIcon
import app.neifur.ui.screens.remaining
import app.neifur.ui.screens.statusColor
import app.neifur.ui.shimmer
import kotlinx.coroutines.launch

private val HeroShape = RoundedCornerShape(20.dp)

@Composable
internal fun H365DetailScreen(
    seriesId: Long,
    stub: AnimeStub,
    vault: H365Vault,
    onSignIn: () -> Unit,
    onOpenSeries: (Series) -> Unit,
    onOpenGenre: (Int) -> Unit,
    onLongPress: (Series) -> Unit,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val account by vault.account.collectAsStateWithLifecycle()
    val listsState by vault.listsState.collectAsStateWithLifecycle()
    val allHistory by vault.history.collectAsStateWithLifecycle()
    val picks by vault.picks.collectAsStateWithLifecycle()
    val favorites by vault.favorites.collectAsStateWithLifecycle()
    val favStudios by vault.favouriteStudios.collectAsStateWithLifecycle()
    val preferredKindStr by vault.prefs.preferredKind.collectAsStateWithLifecycle("VoiceRu")
    val preferredKind = remember(preferredKindStr) { runCatching { TranslationKind.valueOf(preferredKindStr) }.getOrDefault(TranslationKind.VoiceRu) }

    val signedIn = account is AccountState.SignedIn
    val listed = listsState.titles[seriesId]
    val record = listed?.let { ListRecord(it.status, it.entry.watched, it.entry.score) } ?: ListRecord(null, 0, null)
    val history = remember(allHistory, seriesId) { allHistory.filter { it.animeId == seriesId.toString() } }
    val isFav = remember(favorites, seriesId) { favorites.any { it.id == seriesId.toString() } }
    val marks = remember(listsState.titles) { listsState.titles.mapValues { it.value.status } }

    var series by remember(seriesId) { mutableStateOf(vault.api.peekSeries(seriesId)) }
    var translations by remember(seriesId) { mutableStateOf<List<Translation>?>(vault.api.peekTranslations(seriesId)) }
    var trError by remember(seriesId) { mutableStateOf<String?>(null) }
    var error by remember(seriesId) { mutableStateOf<String?>(null) }
    var similar by remember(seriesId) { mutableStateOf<List<Series>>(emptyList()) }
    var similarGenreName by remember(seriesId) { mutableStateOf<String?>(null) }
    var chosenPick by remember(seriesId) { mutableStateOf(picks[seriesId.toString()]) }

    var sheet by remember { mutableStateOf<SheetPage?>(null) }
    var startFor by remember { mutableStateOf<Int?>(null) }
    var listSheet by remember { mutableStateOf(false) }
    var actionsSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val layout = rememberScreenLayout()

    LaunchedEffect(seriesId) {
        error = null
        trError = null
        runCatchingCancellable { vault.api.series(seriesId) }
            .onSuccess { s ->
                series = s
                val primaryGenre = s.genres.orEmpty().firstOrNull { it.id > 0 && it.id != 12 } ?: s.genres.orEmpty().firstOrNull { it.id > 0 }
                if (primaryGenre != null) {
                    similarGenreName = primaryGenre.title.takeIf { it.isNotBlank() }
                    launch {
                        runCatchingCancellable { vault.api.catalog(genre = primaryGenre.id, limit = 16) }
                            .onSuccess { list -> similar = list.filter { it.id != seriesId }.take(12) }
                    }
                }
            }
            .onFailure { if (series == null) error = it.userMessage() }
        launch {
            runCatchingCancellable { vault.api.translationsBySeries(seriesId) }
                .onSuccess { translations = it }
                .onFailure { trError = it.userMessage() }
        }
    }

    val eps = remember(series) { series?.playable.orEmpty() }
    val isMovie = series?.isMovie == true || eps.size == 1
    val durationMin = remember(translations) { translations?.let(::computeH365DurationMinutes) }
    val studiosList = remember(translations) { translations?.let(H365Studios::build).orEmpty() }
    val groupedStudios = remember(studiosList, eps) { H365Studios.grouped(studiosList, eps) }
    val hasUncensored = remember(studiosList) { studiosList.any { it.uncensored } }
    val targetIdx = remember(eps, history, record.watched) {
        if (eps.isEmpty()) -1
        else {
            val last = history.maxByOrNull { it.updatedAt }
            val target = last?.let { continueTargetFor(it, record.watched) }
                ?: ContinuePlayTarget(if (record.watched > 0) record.watched + 1 else 0)
            target.indexIn(eps)
        }
    }
    val started = history.isNotEmpty() || record.watched > 0
    val activeStudio = remember(studiosList, chosenPick, preferredKind, favStudios, eps, targetIdx, started) {
        if (!started && chosenPick == null) null
        else H365Studios.choose(studiosList, chosenPick, preferredKind, favStudios, eps, targetIdx.coerceAtLeast(0))
    }

    val displayStub = remember(series, stub) { series?.h365Stub() ?: stub }
    val desc = remember(series?.descriptions) { cleanH365Description(series?.description) }
    val genres = remember(series?.genres) { series?.genres.orEmpty().filter { it.title.isNotBlank() } }

    fun launchPlayer(epIndex: Int, overridePick: String? = null, overrideName: String? = null) {
        if (!signedIn) { onSignIn(); return }
        val s = series ?: return
        val pk = overridePick ?: chosenPick ?: activeStudio?.key
        val pn = overrideName ?: activeStudio?.author
        vault.launchingPlayer = true
        ctx.container.session = ctx.container.playbackPrivate(s.h365Stub(), eps, epIndex.coerceIn(0, eps.lastIndex), pk, pn)
        ctx.startActivity(Intent(ctx, PlayerActivity::class.java))
    }

    fun pickStudio(st: H365Studio, startEpisode: Int? = null) {
        chosenPick = st.key
        scope.launch { vault.prefs.setPick(seriesId.toString(), st.key) }
        if (startEpisode != null) {
            sheet = null
            startFor = null
            launchPlayer(startEpisode, st.key, st.author)
        }
    }

    Box(Modifier.fillMaxSize().background(Nf.Ink)) {
        if (layout.isExpanded) {
            val padH = 36.dp
            LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 56.dp), modifier = Modifier.fillMaxSize()) {
                item(key = "hero") {
                    H365TabletHero(
                        stub = displayStub, series = series, listState = listState,
                        durationMin = durationMin, hasUncensored = hasUncensored,
                        eps = eps, targetIdx = targetIdx, started = started, history = history,
                        isMovie = isMovie, signedIn = signedIn, inList = record.status != null,
                        listStatus = record.status, isFav = isFav, loading = series == null && error == null,
                        padH = padH,
                        onPlay = { idx -> if (!signedIn) onSignIn() else if (!started && activeStudio == null && studiosList.isNotEmpty()) { startFor = idx; sheet = SheetPage.Translations } else launchPlayer(idx) },
                        onEpisodes = { sheet = SheetPage.Episodes },
                        onList = { if (signedIn) listSheet = true else scope.launch { val added = vault.prefs.toggleFavorite(displayStub.saved()); onNotice(if (added) "Добавлено в избранное" else "Убрано из избранного") } },
                    )
                }
                if (error != null && series == null) item { EmptyState("Не получилось загрузить", error, action = "Повторить") { onBack() } }
                if (series != null) {
                    item(key = "bento") {
                        Row(Modifier.fillMaxWidth().padding(horizontal = padH).padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1.18f)) {
                                if (signedIn && record.status != null) H365ListSummaryPill(record, series!!.numberOfEpisodes.takeIf { it > 0 }, isMovie) { listSheet = true }
                                H365StudioCard(eps, targetIdx, translations != null, trError, started || activeStudio != null, activeStudio, groupedStudios, favStudios) { startFor = null; sheet = SheetPage.Translations }
                                if ((account as? AccountState.SignedIn)?.profile?.subscribed == false) H365NoSubscriptionHint()
                                if (desc.isNotBlank()) H365Description(desc, padH = 0.dp, topPad = 18.dp)
                                if (genres.isNotEmpty()) FlowRow(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    genres.forEach { g -> Pill(g.title, onClick = if (g.id > 0) ({ onOpenGenre(g.id) }) else null) }
                                }
                            }
                            Column(Modifier.weight(0.82f)) {
                                H365Facts(series!!, groupedStudios, durationMin, padH = 0.dp, topPad = 0.dp)
                            }
                        }
                    }
                    h365SimilarFooter(similar, similarGenreName, marks, onOpenSeries, onLongPress, padH)
                }
            }
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 56.dp),
                    modifier = (if (layout.isTablet) Modifier.widthIn(max = 720.dp) else Modifier).fillMaxSize(),
                ) {
                    item(key = "hero") { H365DetailHero(displayStub, series, listState) }
                    item(key = "meta") { H365MetaChips(series, durationMin, hasUncensored) }
                    item(key = "actions") {
                        Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                H365WatchButton(
                                    loading = series == null && error == null,
                                    eps = eps, targetIdx = targetIdx, started = started,
                                    history = history, isMovie = isMovie, signedIn = signedIn,
                                    modifier = Modifier.weight(1f),
                                    onSignIn = onSignIn,
                                    onPlay = { idx ->
                                        if (!started && activeStudio == null && studiosList.isNotEmpty()) { startFor = idx; sheet = SheetPage.Translations }
                                        else launchPlayer(idx)
                                    },
                                )
                                if (!isMovie && eps.isNotEmpty()) {
                                    Spacer(Modifier.width(10.dp))
                                    H365SquareAction(Icons.AutoMirrored.Rounded.FormatListBulleted, "Серии") { sheet = SheetPage.Episodes }
                                }
                                Spacer(Modifier.width(10.dp))
                                if (signedIn) {
                                    val inList = record.status != null
                                    H365SquareAction(
                                        if (inList) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        "Список",
                                        tint = if (inList) statusColor(record.status) else Nf.Text,
                                    ) { listSheet = true }
                                } else {
                                    H365SquareAction(
                                        if (isFav) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        "Избранное",
                                        tint = if (isFav) H365Rose else Nf.Text,
                                    ) {
                                        scope.launch {
                                            val added = vault.prefs.toggleFavorite(displayStub.saved())
                                            onNotice(if (added) "Добавлено в избранное" else "Убрано из избранного")
                                        }
                                    }
                                }
                            }
                            if (signedIn && record.status != null) {
                                H365ListSummaryPill(record, series?.numberOfEpisodes?.takeIf { it > 0 }, isMovie) { listSheet = true }
                            }
                            H365StudioCard(
                                eps, targetIdx, translations != null, trError,
                                started || activeStudio != null, activeStudio, groupedStudios, favStudios,
                            ) { startFor = null; sheet = SheetPage.Translations }
                            if ((account as? AccountState.SignedIn)?.profile?.subscribed == false) H365NoSubscriptionHint()
                        }
                    }
                    if (error != null && series == null) item { EmptyState("Не получилось загрузить", error) }
                    if (series == null && error == null) item(key = "sk") {
                        Column(Modifier.padding(horizontal = 20.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            repeat(4) { i -> Box(Modifier.fillMaxWidth(if (i == 3) 0.6f else 1f).height(12.dp).clip(CircleShape).shimmer()) }
                        }
                    }
                    if (series != null) {
                        if (desc.isNotBlank()) item(key = "desc") { H365Description(desc) }
                        if (genres.isNotEmpty()) item(key = "genres") {
                            FlowRow(
                                Modifier.padding(horizontal = 20.dp).padding(top = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                genres.forEach { g -> Pill(g.title, onClick = if (g.id > 0) ({ onOpenGenre(g.id) }) else null) }
                            }
                        }
                        item(key = "facts") { H365Facts(series!!, groupedStudios, durationMin) }
                        h365SimilarFooter(similar, similarGenreName, marks, onOpenSeries, onLongPress)
                    }
                }
            }
        }

        H365CollapsingBar(displayStub.title, listState, onBack) { actionsSheet = true }
    }

    sheet?.let { startPage ->
        H365EpisodesSheet(
            episodes = eps,
            targetIdx = targetIdx,
            watchedOnSite = record.watched,
            history = history,
            isMovie = isMovie,
            grouped = groupedStudios,
            activeStudio = activeStudio,
            trLoaded = translations != null,
            trError = trError,
            favStudios = favStudios,
            preferred = preferredKind,
            startPage = startPage,
            startFor = startFor,
            onToggleFav = { key, name ->
                scope.launch {
                    val added = vault.prefs.toggleFavouriteStudio(key)
                    onNotice(if (added) "«$name» в любимых" else "Убрано из любимых")
                }
            },
            onPlay = { idx -> sheet = null; launchPlayer(idx) },
            onPick = { st -> pickStudio(st, startEpisode = startFor) },
            onDismiss = { sheet = null; startFor = null },
        )
    }

    if (listSheet) {
        ListEditor(
            title = displayStub.title,
            record = record,
            total = series?.numberOfEpisodes?.takeIf { it > 0 },
            aired = eps.size.takeIf { it > 0 },
            isMovie = isMovie,
            airing = series?.airing == true,
            onDismiss = { listSheet = false },
            onChange = { st, w, sc ->
                scope.launch {
                    vault.updateList(seriesId, st, w, sc, series = series, title = displayStub.title)
                        .onFailure { onNotice(it.userMessage()) }
                }
            },
        )
    }

    if (actionsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        NfBottomSheet(onDismissRequest = { actionsSheet = false }, sheetState = sheetState) { dismiss ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(displayStub.title, style = Type.Title, color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                H365QuickActionRow(Icons.Rounded.ContentCopy, H365Rose, "Скопировать название") {
                    copyToClipboard(ctx, "Название", displayStub.title)
                    onNotice("Название скопировано")
                    dismiss()
                }
                H365QuickActionRow(Icons.Rounded.Share, Nf.TextDim, "Поделиться ссылкой") {
                    dismiss()
                    scope.launch {
                        val base = runCatching { vault.api.baseUrl() }.getOrDefault("https://hentai365.org")
                        val intent = Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${displayStub.title}\n$base/catalog/$seriesId"),
                            "Поделиться",
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { ctx.startActivity(intent) }
                    }
                }
                H365QuickActionRow(Icons.AutoMirrored.Rounded.OpenInNew, Nf.TextDim, "Открыть в браузере") {
                    dismiss()
                    scope.launch {
                        val base = runCatching { vault.api.baseUrl() }.getOrDefault("https://hentai365.org")
                        runCatching {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("$base/catalog/$seriesId")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.h365SimilarFooter(
    similar: List<Series>,
    genreName: String?,
    marks: Map<Long, ListStatus?>,
    onOpenSeries: (Series) -> Unit,
    onLongPress: (Series) -> Unit,
    padH: Dp = 20.dp,
) {
    if (similar.isNotEmpty()) item(key = "similar") {
        Column(Modifier.padding(top = 28.dp)) {
            SectionTitle(genreName?.let { "Ещё в жанре «$it»" } ?: "Похожее", horizontalPadding = padH)
            Spacer(Modifier.height(14.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(similar, key = { it.id }) { s ->
                    H365PosterCard(s, width = 122.dp, listStatus = marks[s.id], onLongClick = { onLongPress(s) }) { onOpenSeries(s) }
                }
            }
        }
    }
    item(key = "credit") {
        Text("Каталог и видео — Hentai 365", style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(horizontal = padH, vertical = 28.dp))
    }
}

@Composable
private fun H365DetailBackdrop(stub: AnimeStub, height: Dp, listState: LazyListState, strongerScrim: Boolean = false) {
    Box(Modifier.fillMaxWidth().height(height).clipToBounds()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                translationY = if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset * 0.42f else 0f
            },
        ) {
            Box(
                Modifier.fillMaxSize().drawBehind {
                    drawRect(
                        Brush.radialGradient(
                            listOf(H365Rose.copy(alpha = 0.28f), H365Pink.copy(alpha = 0.08f), Color.Transparent),
                            center = Offset(size.width * 0.35f, size.height * 0.36f),
                            radius = size.maxDimension * 0.85f,
                        ),
                    )
                },
            )
            val mod = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.3f; scaleY = 1.3f }.let {
                if (Build.VERSION.SDK_INT >= 31) it.blur(38.dp, BlurredEdgeTreatment.Unbounded).alpha(0.56f)
                else it.alpha(0.22f)
            }
            H365PosterImage(stub.poster, mod)
        }
        Box(
            Modifier.fillMaxSize().background(
                if (strongerScrim) Brush.verticalGradient(0f to Nf.Ink.copy(0.58f), 0.3f to Nf.Ink.copy(0.26f), 0.62f to Nf.Ink.copy(0.76f), 1f to Nf.Ink)
                else Brush.verticalGradient(0f to Nf.Ink.copy(0.5f), 0.32f to Nf.Ink.copy(0.12f), 0.65f to Nf.Ink.copy(0.62f), 1f to Nf.Ink),
            ),
        )
    }
}

@Composable
private fun H365DetailHero(stub: AnimeStub, series: Series?, listState: LazyListState) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val backdropH = 248.dp + top
    Box(Modifier.fillMaxWidth()) {
        H365DetailBackdrop(stub, backdropH, listState)
        Row(
            Modifier.fillMaxWidth().padding(top = backdropH - 102.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            H365PosterImage(
                stub.poster,
                Modifier.size(124.dp, 178.dp).shadow(24.dp, HeroShape, ambientColor = H365Rose, spotColor = H365Rose)
                    .clip(HeroShape).border(1.dp, Color(0x26FFFFFF), HeroShape),
            )
            Spacer(Modifier.width(16.dp))
            H365DetailTitleBlock(stub, series, 20.sp, Modifier.weight(1f))
        }
    }
}

@Composable
private fun H365TabletHero(
    stub: AnimeStub, series: Series?, listState: LazyListState,
    durationMin: Int?, hasUncensored: Boolean,
    eps: List<Episode>, targetIdx: Int, started: Boolean, history: List<WatchEntry>,
    isMovie: Boolean, signedIn: Boolean, inList: Boolean, listStatus: ListStatus?, isFav: Boolean,
    loading: Boolean, padH: Dp,
    onPlay: (Int) -> Unit, onEpisodes: () -> Unit, onList: () -> Unit,
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val backdropH = 286.dp + top
    Box(Modifier.fillMaxWidth()) {
        H365DetailBackdrop(stub, backdropH, listState, strongerScrim = true)
        Row(Modifier.fillMaxWidth().padding(top = backdropH - 150.dp).padding(horizontal = padH), verticalAlignment = Alignment.Bottom) {
            H365PosterImage(stub.poster, Modifier.size(164.dp, 234.dp).shadow(24.dp, HeroShape, ambientColor = H365Rose, spotColor = H365Rose).clip(HeroShape).border(1.dp, Color(0x26FFFFFF), HeroShape))
            Spacer(Modifier.width(26.dp))
            Column(Modifier.weight(1f)) {
                H365DetailTitleBlock(stub, series, 26.sp, Modifier.fillMaxWidth())
                H365MetaChips(series, durationMin, hasUncensored, padH = 0.dp, topPad = 14.dp)
                Spacer(Modifier.height(16.dp))
                Row(Modifier.widthIn(max = 460.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    H365WatchButton(loading, eps, targetIdx, started, history, isMovie, signedIn, Modifier.weight(1f), {}, onPlay)
                    if (!isMovie && eps.isNotEmpty()) {
                        Spacer(Modifier.width(10.dp))
                        H365SquareAction(Icons.AutoMirrored.Rounded.FormatListBulleted, "Серии", onClick = onEpisodes)
                    }
                    Spacer(Modifier.width(10.dp))
                    H365SquareAction(
                        if ((signedIn && inList) || (!signedIn && isFav)) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        "Список",
                        tint = if (signedIn && inList) statusColor(listStatus) else if (!signedIn && isFav) H365Rose else Nf.Text,
                        onClick = onList,
                    )
                }
            }
        }
    }
}

@Composable
private fun H365DetailTitleBlock(stub: AnimeStub, series: Series?, titleSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier) {
    Column(modifier.padding(bottom = 2.dp)) {
        if (series?.airing == true) Text("ВЫХОДИТ", style = Type.Overline, color = Nf.Mint, modifier = Modifier.padding(bottom = 5.dp))
        Text(stub.title, style = Type.Display.copy(fontSize = titleSize, lineHeight = titleSize * 1.24f), color = Nf.Text, maxLines = 4, overflow = TextOverflow.Ellipsis)
        series?.original?.let { Text(it, style = Type.Caption, color = Nf.TextMute, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp)) }
        val score = formatScore(series?.score ?: stub.score)
        val yr = series?.year?.takeIf { it > 0 } ?: stub.year
        val kind = kindLabel(series?.type ?: stub.kind).takeIf { it.isNotBlank() }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (score != null) {
                Icon(Icons.Rounded.Star, null, tint = Nf.Amber, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(score, style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text)
                Spacer(Modifier.width(10.dp))
            }
            Text(listOfNotNull(yr?.toString(), kind).joinToString(" · "), style = Type.Label, color = Nf.TextDim, maxLines = 1)
        }
    }
}

@Composable
private fun H365MetaChips(series: Series?, durationMin: Int?, hasUncensored: Boolean, padH: Dp = 20.dp, topPad: Dp = 18.dp) {
    if (series == null) { Spacer(Modifier.height(48.dp)); return }
    val airedCount = series.playable.size
    val totalCount = series.numberOfEpisodes
    val chips = buildList {
        when {
            series.airing -> add(Triple(Icons.Rounded.LiveTv, if (totalCount > 0) "$airedCount из $totalCount эп." else "$airedCount эп.", Nf.Mint))
            totalCount > 1 -> add(Triple(Icons.Rounded.LiveTv, "$totalCount эп.", null))
            airedCount > 1 -> add(Triple(Icons.Rounded.LiveTv, "$airedCount эп.", null))
        }
        series.season?.takeIf { it.isNotBlank() }?.let { add(Triple(Icons.Rounded.CalendarMonth, it, null)) }
        durationMin?.let { add(Triple(Icons.Rounded.Timer, "~$it мин", null)) }
        if (hasUncensored) add(Triple(Icons.Rounded.Verified, "Без цензуры", Nf.Mint))
    }
    if (chips.isEmpty()) { Spacer(Modifier.height(topPad)); return }
    LazyRow(Modifier.padding(top = topPad), contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(chips) { (icon, text, tint) ->
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).background(Nf.Surface)
                    .border(1.dp, if (tint == Nf.Mint) Nf.Mint.copy(alpha = 0.3f) else Nf.Line, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, tint = tint ?: Nf.TextDim, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text(text, style = Type.Label, color = tint ?: Nf.Text, maxLines = 1)
            }
        }
    }
}

@Composable
private fun H365SquareAction(icon: ImageVector, label: String, tint: Color = Nf.Text, onClick: () -> Unit) {
    Box(
        Modifier.size(54.dp).clip(RoundedCornerShape(18.dp)).background(Nf.Surface).border(1.dp, Nf.Line, RoundedCornerShape(18.dp))
            .pressable(0.9f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(icon, label = "hsq", transitionSpec = { (scaleIn(initialScale = 0.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut()) }) { i ->
            Icon(i, label, tint = tint, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun H365WatchButton(
    loading: Boolean, eps: List<Episode>, targetIdx: Int, started: Boolean,
    history: List<WatchEntry>, isMovie: Boolean, signedIn: Boolean,
    modifier: Modifier, onSignIn: () -> Unit, onPlay: (Int) -> Unit,
) {
    val target = eps.getOrNull(targetIdx)
    val last = history.maxByOrNull { it.updatedAt }
    val resuming = last != null && !last.finished && target != null && target.number == last.episode
    val active = target != null
    val label = when {
        loading -> "Загрузка…"
        !active -> "Серий пока нет"
        !signedIn -> "Войти и смотреть"
        !started -> if (isMovie || eps.size == 1) "Смотреть" else "Начать просмотр"
        isMovie || eps.size == 1 -> if (resuming) "Продолжить" else "Смотреть"
        resuming -> "Продолжить · ${target!!.label}"
        else -> "Смотреть · ${target!!.label}"
    }
    val progress = if (resuming) last!!.progress else 0f
    val bg by animateColorAsState(if (active) H365Rose else Nf.Surface, tween(320), label = "hwb")
    Box(
        modifier.height(54.dp).clip(RoundedCornerShape(18.dp)).background(bg)
            .pressable(0.97f, enabled = active) { if (!signedIn) onSignIn() else onPlay(targetIdx) },
    ) {
        if (progress > 0.01f) Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Color.White.copy(alpha = 0.18f)))
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            when {
                loading -> CircularProgressIndicator(Modifier.size(18.dp), color = Nf.TextDim, strokeWidth = 2.dp)
                active -> Icon(if (signedIn) Icons.Rounded.PlayArrow else Icons.AutoMirrored.Rounded.Login, null, tint = Nf.Ink, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(label, style = Type.Title, color = if (active) Nf.Ink else Nf.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun H365ListSummaryPill(record: ListRecord, total: Int?, isMovie: Boolean, onClick: () -> Unit) {
    val st = record.status ?: return
    val color = statusColor(st)
    val prog = if (!isMovie && (record.watched > 0 || total != null)) total?.let { "${record.watched}/$it" } ?: "${record.watched} эп." else null
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nf.Surface)
            .border(1.dp, color.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
            .pressable(0.97f, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(st.title, style = Type.Label, color = color)
        if (prog != null) Text(" · $prog", style = Type.Label, color = Nf.TextDim)
        record.score?.let { Text(" · ★ $it", style = Type.Label, color = Nf.Amber) }
        Spacer(Modifier.weight(1f))
        Icon(Icons.Rounded.ChevronRight, null, tint = Nf.TextMute, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun H365StudioCard(
    eps: List<Episode>,
    targetIdx: Int,
    trLoaded: Boolean,
    trError: String?,
    started: Boolean,
    studio: H365Studio?,
    grouped: Map<TranslationKind, List<H365Studio>>,
    favStudios: Set<String>,
    onClick: () -> Unit,
) {
    if (eps.isEmpty()) return
    Column(Modifier.padding(top = 14.dp)) {
        when {
            !trLoaded -> Box(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(20.dp)).shimmer())
            grouped.isEmpty() -> Text(trError ?: "Переводов пока нет", style = Type.Label, color = Nf.TextMute, modifier = Modifier.padding(start = 4.dp))
            !started || studio == null -> {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        grouped.entries.take(4).forEach { (k, list) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(kindIcon(k), null, tint = H365Rose, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (k == TranslationKind.Raw) k.short else "${k.short} · ${list.size}", style = Type.Label, color = Nf.TextDim)
                            }
                        }
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = Nf.TextMute, modifier = Modifier.size(18.dp))
                }
            }
            else -> {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nf.Surface)
                        .border(1.dp, Nf.Line.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                        .pressable(0.98f, onClick = onClick).padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(H365Rose.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Icon(kindIcon(studio.kind), null, tint = H365Rose, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(studio.author, style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                if (studio.key in favStudios) Icon(Icons.Rounded.Star, null, tint = FavouriteTint, modifier = Modifier.size(14.dp))
                            }
                            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(studio.kind.short, style = Type.Caption, color = Nf.TextDim)
                                if (studio.uncensored) Tag("Без цензуры", Nf.Mint)
                                if (studio.qualityLabel.isNotBlank()) Text(studio.qualityLabel, style = Type.Caption, color = Nf.TextMute)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(
                            Modifier.clip(CircleShape).background(Nf.SurfaceHi).padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, null, tint = H365Rose, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Сменить", style = Type.Caption, color = Nf.Text)
                        }
                    }
                    if (eps.size > 1) {
                        CoverageBar(studio.toBaseStudio(), eps, H365Rose, Modifier.padding(top = 10.dp), height = 5.dp)
                        Text(Studios.coverageText(studio.toBaseStudio(), eps), style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 5.dp))
                    }
                    val target = eps.getOrNull(targetIdx)
                    if (target != null && !studio.has(target.id)) {
                        Text(
                            "${target.label} у ${studio.author} отсутствует — включится другой перевод",
                            style = Type.Caption, color = Nf.Amber, modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun H365Description(text: String, padH: Dp = 20.dp, topPad: Dp = 22.dp) {
    var expanded by remember { mutableStateOf(false) }
    val long = text.length > 240
    Column(
        Modifier.padding(horizontal = padH).padding(top = topPad)
            .animateContentSize(spring(dampingRatio = 0.9f, stiffness = 300f))
            .clickable(remember { MutableInteractionSource() }, null, enabled = long) { expanded = !expanded },
    ) {
        Box {
            Text(text, style = Type.Body, color = Nf.TextDim, maxLines = if (expanded || !long) Int.MAX_VALUE else 5, overflow = TextOverflow.Clip)
            if (long && !expanded) Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Nf.Ink)))
        }
        if (long) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (expanded) "Свернуть" else "Читать полностью", style = Type.Label, color = H365Rose)
            Icon(if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null, tint = H365Rose, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun H365Facts(
    series: Series,
    grouped: Map<TranslationKind, List<H365Studio>>,
    durationMin: Int?,
    padH: Dp = 20.dp,
    topPad: Dp = 28.dp,
) {
    val airedCount = series.playable.size
    val totalCount = series.numberOfEpisodes
    val trSummary = grouped.entries.filter { it.value.isNotEmpty() }.take(3)
        .joinToString(" · ") { "${it.key.short}: ${it.value.size}" }.takeIf { it.isNotBlank() }

    val rows = buildList<Pair<String, String?>> {
        add("Тип" to kindLabel(series.type).ifBlank { null })
        add("Статус" to statusLabel(if (series.airing) "ongoing" else "released").ifBlank { null })
        add("Эпизоды" to when {
            series.isMovie -> null
            series.airing -> if (totalCount > 0) "$airedCount из $totalCount" else if (airedCount > 0) "$airedCount, выходит" else null
            totalCount > 0 -> "$totalCount"
            airedCount > 0 -> "$airedCount"
            else -> null
        })
        add("Сезон" to series.season?.takeIf { it.isNotBlank() })
        add("Год" to series.year.takeIf { it > 0 }?.toString())
        add("Длительность" to durationMin?.let { if (series.isMovie) "$it мин" else "~$it мин на серию" })
        add("Переводы" to trSummary)
        add("Оригинал" to series.original)
    }.filter { it.second != null }

    if (rows.isEmpty()) return
    Column(Modifier.padding(horizontal = padH).padding(top = topPad)) {
        Text("О тайтле", style = Type.Section, color = Nf.Text, modifier = Modifier.padding(bottom = 14.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Nf.Surface).border(1.dp, Nf.Line.copy(0.6f), RoundedCornerShape(22.dp)).padding(vertical = 6.dp)) {
            rows.forEachIndexed { i, (k, v) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(k, style = Type.Label, color = Nf.TextMute, modifier = Modifier.width(126.dp))
                    Text(v!!, style = Type.Label.copy(fontSize = 14.sp), color = Nf.Text, modifier = Modifier.weight(1f))
                }
                if (i != rows.lastIndex) Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(Nf.Line.copy(alpha = 0.6f)))
            }
        }
    }
}

@Composable
private fun H365CollapsingBar(title: String, listState: LazyListState, onBack: () -> Unit, onMore: () -> Unit) {
    val collapsed by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 480 } }
    val barAlpha by animateFloatAsState(if (collapsed) 1f else 0f, tween(220), label = "hbar")
    Box(
        Modifier.fillMaxWidth().graphicsLayer { alpha = barAlpha }.background(Nf.Ink.copy(alpha = 0.96f))
            .then(if (collapsed) Modifier.clickable(remember { MutableInteractionSource() }, null) {} else Modifier)
            .statusBarsPadding().height(58.dp).padding(horizontal = 70.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(title, style = Type.Title, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Box(
            Modifier.align(Alignment.CenterStart).size(42.dp).clip(CircleShape)
                .background(Color(0x990A080C)).border(1.dp, Color(0x18FFFFFF), CircleShape).pressable(0.88f, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", tint = Nf.Text, modifier = Modifier.size(22.dp)) }
        Box(
            Modifier.align(Alignment.CenterEnd).size(42.dp).clip(CircleShape)
                .background(Color(0x990A080C)).border(1.dp, Color(0x18FFFFFF), CircleShape).pressable(0.88f, onClick = onMore),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.MoreVert, "Ещё", tint = Nf.Text, modifier = Modifier.size(20.dp)) }
    }
}

@Composable
private fun H365NoSubscriptionHint() {
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nf.Amber.copy(alpha = 0.09f))
            .border(1.dp, Nf.Amber.copy(alpha = 0.22f), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Lock, null, tint = Nf.Amber, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text("Для просмотра видео нужна подписка на Hentai 365 / Anime 365", style = Type.Caption, color = Nf.Amber)
    }
}

// --- H365 Episodes & Translations Sheet ---------------------------------------------------------------

@Composable
private fun H365EpisodesSheet(
    episodes: List<Episode>,
    targetIdx: Int,
    watchedOnSite: Int,
    history: List<WatchEntry>,
    isMovie: Boolean,
    grouped: Map<TranslationKind, List<H365Studio>>,
    activeStudio: H365Studio?,
    trLoaded: Boolean,
    trError: String?,
    favStudios: Set<String>,
    preferred: TranslationKind,
    startPage: SheetPage,
    startFor: Int?,
    onToggleFav: (String, String) -> Unit,
    onPlay: (Int) -> Unit,
    onPick: (H365Studio) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = rememberNfHaptics()
    var page by remember { mutableStateOf(startPage) }
    var selectedRange by remember { mutableIntStateOf(if (episodes.size > 60 && targetIdx >= 0) targetIdx / 50 else 0) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    NfBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val dir = if (targetState == SheetPage.Translations) 1 else -1
                (slideInHorizontally(tween(240, easing = NfMotion.EaseEmphasized)) { dir * it / 4 } + fadeIn(tween(180))) togetherWith
                    (slideOutHorizontally(tween(180)) { -dir * it / 4 } + fadeOut(tween(120)))
            },
            label = "h365-ep-sheet",
        ) { cur ->
            if (cur == SheetPage.Episodes) {
                Column(Modifier.fillMaxWidth().heightIn(max = 580.dp).padding(bottom = 18.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Серии", style = Type.Display, color = Nf.Text)
                            Text("${episodes.size} эп.", style = Type.Caption, color = Nf.TextMute)
                        }
                        if (grouped.isNotEmpty()) {
                            Row(
                                Modifier.clip(CircleShape).background(Nf.SurfaceHi).border(1.dp, Nf.Line, CircleShape)
                                    .pressable(0.94f) { page = SheetPage.Translations }.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, null, tint = H365Rose, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(activeStudio?.author ?: "Перевод", style = Type.Label, color = Nf.Text, maxLines = 1)
                            }
                        }
                    }

                    if (episodes.size > 60) {
                        val rangeCount = (episodes.size + 49) / 50
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(rangeCount) { r ->
                                val from = r * 50 + 1
                                val to = minOf((r + 1) * 50, episodes.size)
                                H365Chip("$from–$to", selectedRange == r) { selectedRange = r }
                            }
                        }
                    } else Spacer(Modifier.height(10.dp))

                    val startIndex = if (episodes.size > 60) selectedRange * 50 else 0
                    val visibleEps = if (episodes.size > 60) episodes.drop(startIndex).take(50) else episodes
                    val numberCounts = remember(episodes) { episodes.groupingBy { it.number }.eachCount() }

                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f, fill = false),
                    ) {
                        itemsIndexed(visibleEps, key = { _, e -> e.id }) { localIdx, ep ->
                            val absIdx = startIndex + localIdx
                            val entry = history.findForEpisode(ep.seriesId.toString(), ep.id, ep.number, (numberCounts[ep.number] ?: 0) > 1)
                            val watched = entry?.finished == true || (ep.number in 1..watchedOnSite)
                            val isCurrent = absIdx == targetIdx
                            val lacks = activeStudio != null && !activeStudio.has(ep.id)
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                    .background(if (isCurrent) H365Rose.copy(alpha = 0.12f) else Nf.SurfaceHi)
                                    .border(1.dp, if (isCurrent) H365Rose.copy(alpha = 0.4f) else Nf.Line.copy(0.6f), RoundedCornerShape(16.dp))
                                    .pressable(0.98f) { haptics.tick(); onPlay(absIdx) },
                            ) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier.size(36.dp).clip(RoundedCornerShape(11.dp))
                                            .background(if (watched) Nf.Mint.copy(0.16f) else if (isCurrent) H365Rose.copy(0.22f) else Nf.Ink),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (watched) Icon(Icons.Rounded.Check, null, tint = Nf.Mint, modifier = Modifier.size(18.dp))
                                        else Text(if (isMovie || ep.number <= 0) "▶" else ep.number.toString(), style = Type.Label, color = if (isCurrent) H365Rose else Nf.Text)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(if (isMovie) "Фильм" else ep.label, style = Type.Title.copy(fontSize = 14.5.sp), color = if (lacks) Nf.TextDim else Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val sub = when {
                                            lacks -> "Нет у ${activeStudio!!.author} — другой перевод"
                                            entry != null && !entry.finished && entry.positionSec > 30 -> remaining(entry)
                                            watched -> "Просмотрено"
                                            else -> ep.episodeTitle?.takeIf { it.isNotBlank() }
                                        }
                                        if (sub != null) Text(sub, style = Type.Caption, color = if (lacks) Nf.Amber else Nf.TextMute, maxLines = 1)
                                    }
                                    Icon(Icons.Rounded.PlayArrow, null, tint = if (lacks) Nf.TextMute else H365Rose, modifier = Modifier.size(21.dp))
                                }
                                if (entry != null && !watched && entry.progress > 0.01f) {
                                    Box(Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(Nf.Line)) {
                                        Box(Modifier.fillMaxWidth(entry.progress).fillMaxHeight().background(H365Rose))
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val kinds = remember(grouped) { grouped.keys.toList() }
                val ep = startFor?.let { episodes.getOrNull(it) }
                var kind by remember(kinds) { mutableStateOf(activeStudio?.kind?.takeIf { it in kinds } ?: preferred.takeIf { it in kinds } ?: kinds.firstOrNull()) }

                Column(Modifier.fillMaxWidth().heightIn(max = 580.dp).padding(bottom = 18.dp)) {
                    Row(Modifier.padding(start = if (startPage == SheetPage.Episodes) 12.dp else 20.dp, end = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (startPage == SheetPage.Episodes) {
                            Box(Modifier.size(38.dp).clip(CircleShape).pressable(0.86f) { page = SheetPage.Episodes }, contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "К сериям", tint = Nf.Text)
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        Column {
                            Text(if (ep != null) "В чём смотреть?" else "Перевод", style = Type.Display, color = Nf.Text)
                            Text(ep?.let { "${it.label} · выбор запомнится для тайтла" } ?: "Озвучки без цензуры идут выше", style = Type.Caption, color = Nf.TextMute)
                        }
                    }
                    when {
                        !trLoaded -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            repeat(4) { Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp)).shimmer()) }
                        }
                        kinds.isEmpty() -> EmptyState("Переводов пока нет", trError ?: "На Hentai 365 ещё ничего не загружено")
                        else -> {
                            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                                items(kinds) { k ->
                                    val on = k == kind
                                    Row(
                                        Modifier.clip(CircleShape)
                                            .background(if (on) H365Rose.copy(alpha = 0.2f) else Nf.SurfaceHi)
                                            .border(1.dp, if (on) H365Rose.copy(alpha = 0.55f) else Color.Transparent, CircleShape)
                                            .pressable(0.94f) { if (!on) haptics.tick(); kind = k }
                                            .padding(horizontal = 13.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(kindIcon(k), null, tint = if (on) H365Rose else Nf.TextMute, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("${k.short} · ${grouped[k]?.size ?: 0}", style = Type.Label, color = if (on) H365Rose else Nf.TextDim)
                                        if (grouped[k].orEmpty().any { it.key in favStudios }) FavouriteDot()
                                    }
                                }
                            }
                            val list = grouped[kind].orEmpty().let { l -> if (ep != null) l.sortedByDescending { it.has(ep.id) } else l }
                            val favs = list.filter { it.key in favStudios }
                            val rest = list.filterNot { it.key in favStudios }
                            LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp), modifier = Modifier.weight(1f, fill = false)) {
                                if (favs.isNotEmpty()) {
                                    item { ListOverline("Любимые", FavouriteTint, star = true, modifier = Modifier.padding(start = 24.dp, top = 6.dp, bottom = 6.dp)) }
                                    items(favs, key = { it.key }) { st ->
                                        H365StudioRow(st, activeStudio?.key == st.key, ep, episodes, true, { onToggleFav(st.key, st.author) }) { haptics.confirm(); onPick(st) }
                                    }
                                    if (rest.isNotEmpty()) item { ListOverline("Остальные", Nf.TextMute, modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 6.dp)) }
                                }
                                items(rest, key = { it.key }) { st ->
                                    H365StudioRow(st, activeStudio?.key == st.key, ep, episodes, false, { onToggleFav(st.key, st.author) }) { haptics.confirm(); onPick(st) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun H365StudioRow(
    s: H365Studio,
    on: Boolean,
    ep: Episode?,
    episodes: List<Episode>,
    isFav: Boolean,
    onToggleFav: () -> Unit,
    onPick: () -> Unit,
) {
    val lacks = ep != null && !s.has(ep.id)
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.padding(horizontal = 12.dp, vertical = 2.dp).fillMaxWidth().clip(shape)
            .background(
                when {
                    on -> H365Rose.copy(alpha = 0.12f)
                    isFav -> Nf.Amber.copy(alpha = if (lacks) 0.03f else 0.06f)
                    else -> Color.Transparent
                },
            )
            .then(if (isFav) Modifier.border(1.dp, Nf.Amber.copy(alpha = if (on) 0.4f else 0.18f), shape) else Modifier)
            .pressable(0.98f, enabled = !lacks, onClick = onPick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(s.author, style = Type.Title, color = if (on) H365Rose else if (lacks) Nf.TextMute else Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (s.uncensored) Tag("Без цензуры", Nf.Mint)
                }
                when {
                    lacks -> Text("Нет ${ep!!.label.lowercase()}", style = Type.Caption, color = Nf.Amber.copy(alpha = 0.85f), modifier = Modifier.padding(top = 2.dp))
                    s.details.isNotEmpty() -> Text(s.details, style = Type.Caption, color = Nf.TextMute, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
            }
            FavouriteStar(isFav, onToggleFav)
            Spacer(Modifier.width(4.dp))
            if (s.qualityLabel.isNotBlank()) Tag(s.qualityLabel, if (s.bestHeight >= 1080 && !lacks) Nf.Mint else Nf.TextDim)
            when {
                on -> Icon(Icons.Rounded.Check, null, tint = H365Rose, modifier = Modifier.padding(start = 8.dp).size(20.dp))
                ep != null && !lacks -> Box(
                    Modifier.padding(start = 8.dp).size(30.dp).clip(CircleShape).background(H365Rose.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.PlayArrow, "Смотреть", tint = H365Rose, modifier = Modifier.size(18.dp)) }
            }
        }
        if (episodes.size > 1) {
            CoverageBar(s.toBaseStudio(), episodes, if (lacks) Nf.TextMute else if (on) H365Rose else H365Rose.copy(alpha = 0.65f), Modifier.padding(top = 8.dp), height = 5.dp)
            Text(Studios.coverageText(s.toBaseStudio(), episodes), style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 5.dp))
        }
    }
}
