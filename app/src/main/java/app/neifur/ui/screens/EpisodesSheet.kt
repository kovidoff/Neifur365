package app.neifur.ui.screens

import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import app.neifur.data.WatchEntry
import app.neifur.data.a365.Episode
import app.neifur.data.a365.Studio
import app.neifur.data.a365.Studios
import app.neifur.data.a365.TranslationKind
import app.neifur.downloads.DownloadStatus
import app.neifur.downloads.DownloadedEpisode
import app.neifur.downloads.DownloadsState
import app.neifur.downloads.formatBytes
import app.neifur.ui.EmptyState
import app.neifur.ui.FavouriteDot
import app.neifur.ui.FavouriteStar
import app.neifur.ui.FavouriteStudios
import app.neifur.ui.FavouriteTint
import app.neifur.ui.ListOverline
import app.neifur.ui.NfDialog
import app.neifur.ui.NfMotion
import app.neifur.ui.NfToast
import app.neifur.ui.rememberFavouriteStudios
import app.neifur.ui.rememberNfHaptics
import app.neifur.ui.Nf
import app.neifur.ui.Tag
import app.neifur.ui.Type
import app.neifur.ui.pressable
import app.neifur.ui.shimmer
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class SheetPage { Episodes, Translations }

fun kindIcon(k: TranslationKind): ImageVector = when {
    k == TranslationKind.Raw -> Icons.Rounded.MovieFilter
    k.isSubs -> Icons.Rounded.ClosedCaption
    else -> Icons.Rounded.Mic
}

/** The episodes a studio has, one mark per episode (a solid bar when there are too many to tell apart). */
@Composable
fun CoverageBar(studio: Studio, episodes: List<Episode>, accent: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val lineColor = Nf.Line
    Canvas(modifier.fillMaxWidth().height(height)) {
        val n = episodes.size
        if (n == 0) return@Canvas
        val r = CornerRadius(size.height / 2)
        if (n > 60) {
            val share = episodes.count { studio.has(it.id) } / n.toFloat()
            drawRoundRect(lineColor, cornerRadius = r)
            drawRoundRect(accent, size = Size(size.width * share, size.height), cornerRadius = r)
            return@Canvas
        }
        val gap = if (n > 30) 1.5.dp.toPx() else 3.dp.toPx()
        val w = (size.width - gap * (n - 1)) / n
        episodes.forEachIndexed { i, e ->
            drawRoundRect(
                if (studio.has(e.id)) accent else lineColor,
                topLeft = Offset(i * (w + gap), 0f), size = Size(w, size.height), cornerRadius = r,
            )
        }
    }
}

/**
 * Episodes and translations of a title, in a sheet over its page. The episode list follows the chosen studio:
 * episodes it hasn't uploaded are marked, with what plays instead. The translation page picks a studio for the
 * whole title, showing how many episodes each one has.
 */
/** Small 8px tolerance so a 1–2px thumb jitter on Episode 1 never blocks an intentional pull-to-dismiss. */
internal fun isListAtTop(firstVisibleIndex: Int, firstVisibleOffset: Int): Boolean =
    firstVisibleIndex == 0 && firstVisibleOffset <= 8

internal enum class SheetReleaseAction { None, SnapOpen, Dismiss }

internal fun decideRelease(offsetY: Float, velocityY: Float, sheetHeight: Float): SheetReleaseAction {
    if (offsetY <= 0f) return SheetReleaseAction.None
    val threshold = (sheetHeight * 0.22f).coerceIn(140f, 360f)
    return if (offsetY > threshold || velocityY > 950f) SheetReleaseAction.Dismiss else SheetReleaseAction.SnapOpen
}

/**
 * Deterministic nested-scroll controller for the bottom sheet:
 * scrolling inside a list NEVER moves the sheet; only pulling down when the gesture begins cleanly at the
 * top of the list drags the sheet down and commits either SnapOpen or Dismiss on release.
 */
internal class SheetDragController(
    private val isListAtTop: () -> Boolean,
    private val getOffset: () -> Float,
    private val setOffset: (Float) -> Unit,
    private val getSheetHeight: () -> Float,
    private val onRelease: (SheetReleaseAction) -> Unit,
) : NestedScrollConnection {
    private var gestureStartedScrolled = false

    fun onNewTouchDown() {
        gestureStartedScrolled = !isListAtTop()
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val cur = getOffset()
        if (cur > 0f) {
            return if (source == NestedScrollSource.UserInput) {
                val next = (cur + available.y).coerceAtLeast(0f)
                setOffset(next)
                Offset(0f, next - cur)
            } else {
                Offset(0f, available.y)
            }
        }
        if (source == NestedScrollSource.UserInput) {
            if (gestureStartedScrolled) return Offset.Zero
            if (!isListAtTop() || available.y < 0f) {
                gestureStartedScrolled = true
                return Offset.Zero
            }
            if (available.y > 0f) {
                setOffset(available.y)
                return Offset(0f, available.y)
            }
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity {
        val cur = getOffset()
        if (cur > 0f) {
            onRelease(decideRelease(cur, available.y, getSheetHeight()))
            return available
        }
        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val cur = getOffset()
        if (cur > 0f) {
            onRelease(decideRelease(cur, available.y, getSheetHeight()))
            return available
        }
        return Velocity.Zero
    }

    fun resetGesture() { gestureStartedScrolled = false }
}

@Composable
fun EpisodesSheet(
    state: PlayState, history: List<WatchEntry>, isMovie: Boolean, accent: Color, startPage: SheetPage,
    onDismiss: () -> Unit, onPlay: (Int) -> Unit, onPick: (Studio) -> Unit, onRetry: () -> Unit,
    onRange: (List<Episode>) -> Unit,
    /** Opened by the first play of a title: the picker starts this episode in the studio chosen. */
    startFor: Int? = null, preferred: TranslationKind = TranslationKind.VoiceRu,
    onStart: (Studio, Int) -> Unit = { _, _ -> },
    downloads: DownloadsState = DownloadsState(),
    onDownload: (Episode) -> Unit = {},
    onDownloadBatch: (List<Episode>) -> Unit = {},
    onCancelDownload: (Long) -> Unit = {},
    onResumeDownload: (Long) -> Unit = {},
    onRetryDownload: (Long) -> Unit = {},
    onDeleteDownload: (Long) -> Unit = {},
    notice: String? = null,
) {
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    var page by remember { mutableStateOf(startPage) }
    // Which episode the picker is choosing for, when the title has no studio yet.
    var choosingFor by remember { mutableStateOf(startFor) }
    var pendingDownloadEps by remember { mutableStateOf<List<Episode>?>(null) }
    var episodesAtTop by remember { mutableStateOf<() -> Boolean>({ true }) }
    var translationsAtTop by remember { mutableStateOf<() -> Boolean>({ true }) }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    var entered by remember { mutableStateOf(false) }
    var dismissing by remember { mutableStateOf(false) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var animJob by remember { mutableStateOf<Job?>(null) }
    var pointersDown by remember { mutableStateOf(false) }
    val episodesListState = rememberLazyListState()
    val initialRange = remember(state) {
        val ready = state as? PlayState.Ready ?: return@remember 0
        if (ready.episodes.size > 60 && ready.target >= 0) ready.target / 50 else 0
    }
    var selectedRange by remember { mutableIntStateOf(initialRange) }
    var scrolledToInitialTarget by remember { mutableStateOf(false) }

    fun setDragOffset(v: Float) {
        if (dismissing) return
        animJob?.cancel()
        animJob = null
        offsetY = v.coerceAtLeast(0f)
    }

    fun animateOffsetTo(target: Float, spec: AnimationSpec<Float>, onEnd: (() -> Unit)? = null) {
        animJob?.cancel()
        val job = scope.launch {
            try {
                animate(initialValue = offsetY, targetValue = target, animationSpec = spec) { v, _ ->
                    offsetY = v
                }
                offsetY = target
                onEnd?.invoke()
            } finally {
                animJob = null
            }
        }
        animJob = job
    }

    fun dismissAnimated() {
        if (dismissing) return
        dismissing = true
        animJob?.cancel()
        val target = sheetHeightPx.takeIf { it > 0f } ?: 1200f
        animJob = scope.launch {
            try {
                animate(
                    initialValue = offsetY,
                    targetValue = target,
                    animationSpec = tween(210, easing = NfMotion.EaseStandard),
                ) { v, _ -> offsetY = v }
            } finally {
                animJob = null
                currentOnDismiss()
            }
        }
    }

    fun snapOpen() {
        if (dismissing) return
        animateOffsetTo(0f, NfMotion.SpringGentle)
    }

    fun handleRelease(action: SheetReleaseAction) {
        when (action) {
            SheetReleaseAction.Dismiss -> dismissAnimated()
            SheetReleaseAction.SnapOpen -> snapOpen()
            SheetReleaseAction.None -> {}
        }
    }

    val dragController = remember(scope) {
        SheetDragController(
            isListAtTop = {
                when (page) {
                    SheetPage.Episodes -> episodesAtTop()
                    SheetPage.Translations -> translationsAtTop()
                }
            },
            getOffset = { offsetY },
            setOffset = ::setDragOffset,
            getSheetHeight = { sheetHeightPx },
            onRelease = ::handleRelease,
        )
    }

    LaunchedEffect(page) { dragController.resetGesture() }
    LaunchedEffect(sheetHeightPx) {
        if (!entered && sheetHeightPx > 0f) {
            offsetY = sheetHeightPx
            entered = true
            animateOffsetTo(0f, NfMotion.SpringGentle)
        }
    }

    val openedOnPicker = startPage == SheetPage.Translations
    val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.88f).dp

    Dialog(
        onDismissRequest = ::dismissAnimated,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.setDimAmount(0f)
            dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val frac = if (!entered || sheetHeightPx <= 0f) 0f else (1f - offsetY / sheetHeightPx).coerceIn(0f, 1f)
                        drawRect(Color.Black.copy(alpha = 0.62f * frac))
                    }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { dismissAnimated() }
            )
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .wrapContentHeight()
                    .onSizeChanged { if (it.height > 0) sheetHeightPx = it.height.toFloat() }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            pointersDown = true
                            dragController.onNewTouchDown()
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Final)
                            } while (event.changes.any { it.pressed })
                            pointersDown = false
                            scope.launch {
                                withFrameNanos { }
                                if (!pointersDown && offsetY > 0f && !dismissing && animJob == null) {
                                    handleRelease(decideRelease(offsetY, 0f, sheetHeightPx))
                                }
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        val tracker = VelocityTracker()
                        var totalDrag = 0f
                        detectVerticalDragGestures(
                            onDragStart = {
                                totalDrag = 0f
                                tracker.resetTracking()
                            },
                            onDragEnd = {
                                val v = tracker.calculateVelocity().y
                                handleRelease(decideRelease(offsetY, v, sheetHeightPx))
                            },
                            onDragCancel = {
                                handleRelease(decideRelease(offsetY, 0f, sheetHeightPx))
                            },
                            onVerticalDrag = { change, dragAmount ->
                                if (offsetY > 0f || dragAmount > 0f) {
                                    change.consume()
                                    totalDrag += dragAmount
                                    tracker.addPosition(change.uptimeMillis, Offset(0f, totalDrag))
                                    setDragOffset(offsetY + dragAmount)
                                }
                            },
                        )
                    }
                    .graphicsLayer {
                        translationY = if (!entered) sheetHeightPx.takeIf { it > 0f } ?: 2000f else offsetY
                        alpha = if (entered) 1f else 0f
                    }
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(Nf.Surface)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding()
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(40.dp, 4.dp).clip(CircleShape).background(Nf.Line))
                }
                Box(Modifier.fillMaxWidth().weight(1f, fill = false).nestedScroll(dragController)) {
                    AnimatedContent(
                        page, label = "page",
                        transitionSpec = {
                            val dir = if (targetState == SheetPage.Translations) 1 else -1
                            (slideInHorizontally(tween(260, easing = NfMotion.EaseEmphasized)) { it / 4 * dir } + fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(200, easing = NfMotion.EaseStandard)) { -it / 4 * dir } + fadeOut(tween(140)))
                        },
                    ) { p ->
                        when (p) {
                            SheetPage.Episodes -> EpisodesPage(
                                state, history, isMovie, accent, downloads,
                                listState = episodesListState,
                                range = selectedRange,
                                onRangeSelect = { selectedRange = it },
                                scrolledToInitial = scrolledToInitialTarget,
                                onScrolledToInitial = { scrolledToInitialTarget = true },
                                onPlay = { i ->
                                    if ((state as? PlayState.Ready)?.started == false) { choosingFor = i; page = SheetPage.Translations } else onPlay(i)
                                },
                                onRetry = onRetry, onRange = onRange,
                                onDownload = { ep ->
                                    val r = state as? PlayState.Ready
                                    if (r != null && !r.started && r.all.size > 1) {
                                        pendingDownloadEps = listOf(ep)
                                        choosingFor = null
                                        page = SheetPage.Translations
                                    } else onDownload(ep)
                                },
                                onDownloadBatch = { eps ->
                                    val r = state as? PlayState.Ready
                                    if (r != null && !r.started && r.all.size > 1) {
                                        pendingDownloadEps = eps
                                        choosingFor = null
                                        page = SheetPage.Translations
                                    } else onDownloadBatch(eps)
                                },
                                onCancelDownload = onCancelDownload,
                                onResumeDownload = onResumeDownload,
                                onRetryDownload = onRetryDownload, onDeleteDownload = onDeleteDownload,
                                onBindAtTop = { episodesAtTop = it },
                            ) { pendingDownloadEps = null; choosingFor = null; page = SheetPage.Translations }
                            SheetPage.Translations -> TranslationsPage(
                                state as? PlayState.Ready, accent, choosingFor, preferred,
                                showBack = !(openedOnPicker && choosingFor == startFor && pendingDownloadEps == null),
                                downloadPrompt = pendingDownloadEps?.let { list ->
                                    if (list.size == 1) "${list.first().label} · выберите озвучку для загрузки"
                                    else "Выбрано серий: ${list.size} · выберите озвучку для загрузки"
                                },
                                onBindAtTop = { translationsAtTop = it },
                                onBack = { pendingDownloadEps = null; choosingFor = null; page = SheetPage.Episodes },
                                onPick = { s ->
                                    val dl = pendingDownloadEps
                                    val i = choosingFor
                                    when {
                                        dl != null -> {
                                            pendingDownloadEps = null
                                            onPick(s)
                                            page = SheetPage.Episodes
                                            if (dl.size == 1) onDownload(dl.first()) else onDownloadBatch(dl)
                                        }
                                        i != null -> onStart(s, i)
                                        else -> {
                                            onPick(s)
                                            page = SheetPage.Episodes
                                        }
                                    }
                                },
                            )
                        }
                    }

                    NfToast(
                        message = notice,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp, vertical = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodesPage(
    state: PlayState, history: List<WatchEntry>, isMovie: Boolean, accent: Color, downloads: DownloadsState,
    listState: LazyListState,
    range: Int,
    onRangeSelect: (Int) -> Unit,
    scrolledToInitial: Boolean,
    onScrolledToInitial: () -> Unit,
    onPlay: (Int) -> Unit, onRetry: () -> Unit, onRange: (List<Episode>) -> Unit,
    onDownload: (Episode) -> Unit, onDownloadBatch: (List<Episode>) -> Unit, onCancelDownload: (Long) -> Unit,
    onResumeDownload: (Long) -> Unit, onRetryDownload: (Long) -> Unit, onDeleteDownload: (Long) -> Unit,
    onBindAtTop: (() -> Boolean) -> Unit,
    onTranslations: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().wrapContentHeight()) {
        Row(Modifier.padding(horizontal = 22.dp).padding(top = 4.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (isMovie) "Просмотр" else "Серии", style = Type.Display, color = Nf.Text, modifier = Modifier.weight(1f))
            (state as? PlayState.Ready)?.let { ready ->
                val remaining = remember(ready.episodes, ready.target, downloads) {
                    if (isMovie || ready.episodes.size <= 1) emptyList()
                    else nextBatchToDownload(ready.episodes, ready.target, downloads, count = ready.episodes.size)
                }
                if (remaining.isNotEmpty()) {
                    var batchMenu by remember { mutableStateOf(false) }
                    val quick3 = remaining.take(3)
                    Box {
                        Row(
                            Modifier.clip(CircleShape).background(Nf.SurfaceHi).border(1.dp, Nf.Line, CircleShape)
                                .pressable(0.93f) {
                                    if (remaining.size <= 3) onDownloadBatch(remaining) else batchMenu = true
                                }
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Download, null, tint = accent, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                if (remaining.size <= 3) "+${remaining.size} ${plural(remaining.size, "серия", "серии", "серий")}"
                                else "Скачать",
                                style = Type.Label, color = Nf.Text,
                            )
                            if (remaining.size > 3) {
                                Spacer(Modifier.width(2.dp))
                                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Nf.TextMute, modifier = Modifier.size(15.dp))
                            }
                        }
                        DropdownMenu(
                            expanded = batchMenu,
                            onDismissRequest = { batchMenu = false },
                            containerColor = Nf.SurfaceHi,
                        ) {
                            DropdownMenuItem(
                                text = { Text("+${quick3.size} ${plural(quick3.size, "серия", "серии", "серий")}", style = Type.Label, color = Nf.Text) },
                                onClick = { batchMenu = false; onDownloadBatch(quick3) },
                            )
                            if (remaining.size >= 5) {
                                val quick5 = remaining.take(5)
                                DropdownMenuItem(
                                    text = { Text("+5 серий", style = Type.Label, color = Nf.Text) },
                                    onClick = { batchMenu = false; onDownloadBatch(quick5) },
                                )
                            }
                            if (remaining.size > 3 && remaining.size != 5) {
                                DropdownMenuItem(
                                    text = { Text("Все оставшиеся (${remaining.size})", style = Type.Label, color = Nf.Mint) },
                                    onClick = { batchMenu = false; onDownloadBatch(remaining) },
                                )
                            } else if (remaining.size == 5) {
                                DropdownMenuItem(
                                    text = { Text("Весь сезон (5)", style = Type.Label, color = Nf.Mint) },
                                    onClick = { batchMenu = false; onDownloadBatch(remaining) },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Text("${ready.episodes.size} ${plural(ready.episodes.size, "серия", "серии", "серий")}", style = Type.Label, color = Nf.TextMute)
            }
        }
        when (state) {
            PlayState.Loading -> {
                SideEffect { onBindAtTop { true } }
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(20.dp)).shimmer())
                    repeat(5) { Box(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(16.dp)).shimmer()) }
                }
            }
            is PlayState.Error -> {
                SideEffect { onBindAtTop { true } }
                EmptyState("Не получилось загрузить серии", state.message, action = "Повторить", onAction = onRetry)
            }
            is PlayState.Ready ->
                if (state.episodes.isEmpty()) {
                    SideEffect { onBindAtTop { true } }
                    EmptyState("Серий пока нет", "На Anime 365 ещё не загрузили ни одной серии этого тайтла")
                } else Episodes(
                    state, history, isMovie, accent, downloads,
                    listState, range, onRangeSelect, scrolledToInitial, onScrolledToInitial,
                    onPlay, onRange, onTranslations, onDownload, onCancelDownload, onResumeDownload, onRetryDownload, onDeleteDownload,
                    onBindAtTop,
                )
        }
    }
}

@Composable
private fun Episodes(
    state: PlayState.Ready, history: List<WatchEntry>, isMovie: Boolean, accent: Color, downloads: DownloadsState,
    list: LazyListState,
    range: Int,
    onRangeSelect: (Int) -> Unit,
    scrolledToInitial: Boolean,
    onScrolledToInitial: () -> Unit,
    onPlay: (Int) -> Unit, onRange: (List<Episode>) -> Unit, onTranslations: () -> Unit,
    onDownload: (Episode) -> Unit, onCancelDownload: (Long) -> Unit, onResumeDownload: (Long) -> Unit, onRetryDownload: (Long) -> Unit, onDeleteDownload: (Long) -> Unit,
    onBindAtTop: (() -> Boolean) -> Unit,
) {
    val eps = state.episodes
    val haptics = rememberNfHaptics()
    // Long shows are split into ranges of 50; the sheet opens on the range you're watching.
    val chunk = 50
    val ranges = remember(eps.size) { if (eps.size > 60) eps.indices.chunked(chunk) else listOf(eps.indices.toList()) }
    val safeRange = range.coerceIn(0, (ranges.size - 1).coerceAtLeast(0))
    val resume = state.target
    val scopeIdSet = remember(state.scope) { state.scope.mapTo(HashSet()) { it.id } }
    val historyById = remember(history) { history.mapNotNull { e -> e.episodeId?.let { id -> id to e } }.toMap() }
    val legacyByEp = remember(history) { history.filter { it.episodeId == null }.associateBy { it.episode } }
    val numberCounts = remember(eps) { eps.groupingBy { it.number }.eachCount() }
    SideEffect { onBindAtTop { isListAtTop(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset) } }
    LaunchedEffect(safeRange) {
        if (ranges.size > 1) onRange(ranges[safeRange].map { eps[it] })
        if (!scrolledToInitial) {
            onScrolledToInitial()
            val pos = ranges.getOrNull(safeRange).orEmpty().indexOf(resume)
            if (pos > 2) list.scrollToItem(pos - 2)
        }
    }
    val studio = state.studio
    var confirmDelete by remember { mutableStateOf<DownloadedEpisode?>(null) }

    Column(Modifier.fillMaxWidth().wrapContentHeight()) {
        if (state.started) StudioSummary(state, accent, Modifier.padding(horizontal = 20.dp), onTranslations)
        else ChooseHint(accent, Modifier.padding(horizontal = 20.dp), onTranslations)
        if (ranges.size > 1) LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 14.dp),
        ) {
            itemsIndexed(ranges) { i, r ->
                val on = i == safeRange
                val bg by animateColorAsState(if (on) accent.copy(alpha = 0.2f) else Nf.SurfaceHi, NfMotion.colorSpec(), label = "rg")
                Text(
                    "${eps[r.first()].number}–${eps[r.last()].number}", style = Type.Label, color = if (on) accent else Nf.TextDim,
                    modifier = Modifier.clip(CircleShape).background(bg)
                        .border(1.dp, if (on) accent.copy(alpha = 0.5f) else Color.Transparent, CircleShape)
                        .pressable(0.94f) {
                            if (!on) haptics.tick()
                            onRangeSelect(i)
                        }.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            items(ranges.getOrNull(safeRange).orEmpty(), key = { eps[it].id }) { i ->
                val ep = eps[i]
                // Unknown until this range's translations are in (long shows): don't call it missing yet.
                val counted = state.studios != null && ep.id in scopeIdSet
                val missing = studio != null && counted && !studio.has(ep.id)
                val epHistory = historyById[ep.id] ?: if ((numberCounts[ep.number] ?: 0) <= 1 && ep.number > 0) legacyByEp[ep.number] else null
                EpisodeRow(
                    ep, isMovie, epHistory, ep.number in 1..state.watchedOnSite, accent, i == resume,
                    missingNote = if (missing) "Нет у ${studio!!.author}" + (state.fallbackFor(ep)?.let { " · включится ${it.author}" } ?: "") else null,
                    downloaded = downloads.find(ep.id),
                    downloadStatus = downloads.active[ep.id],
                    onDownload = { onDownload(ep) },
                    onCancelDownload = { onCancelDownload(ep.id) },
                    onResumeDownload = { onResumeDownload(ep.id) },
                    onRetryDownload = { onRetryDownload(ep.id) },
                    onDeleteDownload = { downloads.find(ep.id)?.let { confirmDelete = it } },
                ) { onPlay(i) }
            }
        }
    }

    confirmDelete?.let { dl ->
        NfDialog(
            title = "Удалить загрузку?",
            message = "${dl.episodeLabel} (${formatBytes(dl.sizeBytes)}) будет удалена с телефона.",
            confirmText = "Удалить",
            destructive = true,
            onConfirm = { onDeleteDownload(dl.episodeId); confirmDelete = null },
            onDismiss = { confirmDelete = null },
        )
    }
}

/** Shown above the episodes of a title with no studio yet: what happens when you tap one. */
@Composable
private fun ChooseHint(accent: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nf.SurfaceHi).pressable(0.98f, onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.SwapHoriz, null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Перевод ещё не выбран", style = Type.Title, color = Nf.Text)
            Text("Нажмите на серию — предложим, в чём её смотреть", style = Type.Caption, color = Nf.TextMute)
        }
    }
}

/** The chosen studio for the whole title, its episode coverage, and the way to another one. */
@Composable
fun StudioSummary(state: PlayState.Ready, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val s = state.studio
    val count = state.all.size
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nf.SurfaceHi)
            .pressable(0.98f, enabled = state.studios != null && count > 0, onClick = onClick).padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(kindIcon(s?.kind ?: TranslationKind.VoiceRu), null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                when {
                    state.studios == null -> {
                        Box(Modifier.width(140.dp).height(12.dp).clip(CircleShape).shimmer())
                        Spacer(Modifier.height(7.dp))
                        Box(Modifier.width(90.dp).height(9.dp).clip(CircleShape).shimmer())
                    }
                    s == null -> {
                        Text("Переводов пока нет", style = Type.Title, color = Nf.Text)
                        Text(state.trError ?: "На Anime 365 ещё ничего не загрузили", style = Type.Caption, color = Nf.TextMute, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    else -> {
                        Text(s.author, style = Type.Title, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOf(s.kind.title, s.qualityLabel).filter { it.isNotBlank() }.joinToString(" · "), style = Type.Caption, color = Nf.TextMute, maxLines = 1)
                    }
                }
            }
            if (count > 1) Row(
                Modifier.clip(CircleShape).background(accent.copy(alpha = 0.14f)).padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.SwapHoriz, null, tint = accent, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(5.dp))
                Text("Сменить", style = Type.Label, color = accent)
            }
        }
        if (state.studios == null && state.episodes.size > 1) {
            Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(6.dp).clip(CircleShape).shimmer())
            Box(Modifier.padding(top = 7.dp).width(150.dp).height(10.dp).clip(CircleShape).shimmer())
        } else if (s != null && state.scope.size > 1) {
            CoverageBar(s, state.scope, accent, Modifier.padding(top = 12.dp))
            Text(Studios.coverageText(s, state.scope), style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 7.dp))
        }
    }
}

@Composable
private fun EpisodeRow(
    ep: Episode, isMovie: Boolean, entry: WatchEntry?, siteWatched: Boolean, accent: Color, current: Boolean,
    missingNote: String?, downloaded: DownloadedEpisode?, downloadStatus: DownloadStatus?,
    onDownload: () -> Unit, onCancelDownload: () -> Unit, onResumeDownload: () -> Unit, onRetryDownload: () -> Unit, onDeleteDownload: () -> Unit,
    onClick: () -> Unit,
) {
    val watched = entry?.finished == true || (siteWatched && entry == null)
    val dim = missingNote != null
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 3.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (current) accent.copy(alpha = 0.10f) else Color.Transparent)
            .pressable(0.98f, onClick = onClick)
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(13.dp))
                    .background(if (watched) Nf.Mint.copy(alpha = 0.14f) else if (current) accent.copy(alpha = 0.2f) else Nf.SurfaceHi)
                    .then(if (dim) Modifier.border(1.dp, Nf.Line, RoundedCornerShape(13.dp)) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (watched) Icon(Icons.Rounded.Check, null, tint = Nf.Mint, modifier = Modifier.size(20.dp))
                else Text(
                    if (isMovie || ep.number <= 0) "▶" else ep.number.toString(),
                    style = Type.Title.copy(fontSize = if (ep.number >= 1000) 13.sp else 16.sp),
                    color = if (dim) Nf.TextMute else if (current) accent else Nf.Text,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (isMovie) "Фильм" else ep.label, style = Type.Title.copy(fontSize = 15.sp), color = if (dim) Nf.TextDim else Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val (sub, subColor) = when {
                    downloadStatus is DownloadStatus.Running -> {
                        val pct = (downloadStatus.progress * 100).toInt().coerceIn(0, 100)
                        (if (downloadStatus.totalBytes > 0L) "Загрузка $pct%" else "Загрузка…") to Nf.Violet
                    }
                    downloadStatus is DownloadStatus.Queued -> "В очереди на загрузку" to Nf.Violet
                    downloadStatus is DownloadStatus.WaitingWifi -> "Ожидание Wi-Fi" to Nf.Amber
                    downloadStatus is DownloadStatus.Paused -> {
                        val pct = (downloadStatus.progress * 100).toInt().coerceIn(0, 100)
                        (if (downloadStatus.totalBytes > 0L) "На паузе · $pct%" else "На паузе") to Nf.TextDim
                    }
                    downloadStatus is DownloadStatus.Failed -> "Ошибка загрузки" to Nf.Red
                    downloaded != null -> ("Офлайн · ${formatBytes(downloaded.sizeBytes)}") to Nf.Mint
                    missingNote != null -> missingNote to Nf.Amber.copy(alpha = 0.85f)
                    entry != null && !entry.finished && entry.positionSec > 30 -> remaining(entry) to (if (current && !watched) accent else Nf.TextMute)
                    watched -> "Просмотрено" to Nf.TextMute
                    else -> (ep.episodeTitle?.takeIf { it.isNotBlank() } ?: uploaded(ep.firstUploadedDateTime)) to (if (current && !watched) accent else Nf.TextMute)
                }
                if (sub != null) Text(sub, style = Type.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis, color = subColor)
            }
            Spacer(Modifier.width(8.dp))
            EpisodeDownloadButton(downloaded, downloadStatus, onDownload, onCancelDownload, onResumeDownload, onRetryDownload, onDeleteDownload)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(34.dp).clip(CircleShape)
                    .background(if (dim) Color.Transparent else accent.copy(alpha = if (current) 0.9f else 0.16f))
                    .then(if (dim) Modifier.border(1.dp, Nf.Line, CircleShape) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, "Смотреть", tint = if (dim) Nf.TextMute else if (current) Nf.Ink else accent, modifier = Modifier.size(20.dp))
            }
        }
        if (entry != null && !watched && entry.progress > 0.01f) Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(Nf.Line)) {
            Box(Modifier.fillMaxWidth(entry.progress).fillMaxHeight().background(accent))
        }
    }
}

@Composable
private fun EpisodeDownloadButton(
    downloaded: DownloadedEpisode?,
    status: DownloadStatus?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
) {
    val (action, bg, content) = when {
        status is DownloadStatus.Running -> Triple(
            onCancel,
            Nf.Violet.copy(alpha = 0.14f),
            @Composable {
                if (status.totalBytes > 0L) CircularProgressIndicator(
                    progress = { status.progress.coerceIn(0.05f, 1f) },
                    modifier = Modifier.size(32.dp), color = Nf.Violet, trackColor = Nf.Line, strokeWidth = 2.5.dp,
                ) else CircularProgressIndicator(modifier = Modifier.size(28.dp), color = Nf.Violet, strokeWidth = 2.5.dp)
                Icon(Icons.Rounded.Close, "Отменить загрузку", tint = Nf.Violet, modifier = Modifier.size(14.dp))
            },
        )
        status is DownloadStatus.Queued -> Triple(
            onCancel,
            Nf.Violet.copy(alpha = 0.14f),
            @Composable {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), color = Nf.Violet.copy(alpha = 0.7f), strokeWidth = 2.dp)
                Icon(Icons.Rounded.Close, "Отменить загрузку", tint = Nf.Violet, modifier = Modifier.size(14.dp))
            },
        )
        status is DownloadStatus.WaitingWifi -> Triple(
            onCancel,
            Nf.Amber.copy(alpha = 0.16f),
            @Composable { Icon(Icons.Rounded.Wifi, "Ожидание Wi-Fi (нажмите для отмены)", tint = Nf.Amber, modifier = Modifier.size(17.dp)) },
        )
        status is DownloadStatus.Paused -> Triple(
            onResume,
            Nf.SurfaceHi,
            @Composable { Icon(Icons.Rounded.PlayArrow, "Продолжить загрузку", tint = Nf.Mint, modifier = Modifier.size(18.dp)) },
        )
        status is DownloadStatus.Failed -> Triple(
            onRetry,
            Nf.Red.copy(alpha = 0.14f),
            @Composable { Icon(Icons.Rounded.Refresh, "Повторить загрузку", tint = Nf.Red, modifier = Modifier.size(18.dp)) },
        )
        downloaded != null -> Triple(
            onDelete,
            Nf.Mint.copy(alpha = 0.14f),
            @Composable { Icon(Icons.Rounded.DownloadDone, "Удалить загрузку", tint = Nf.Mint, modifier = Modifier.size(18.dp)) },
        )
        else -> Triple(
            onDownload,
            Nf.SurfaceHi,
            @Composable { Icon(Icons.Rounded.Download, "Скачать серию", tint = Nf.TextDim, modifier = Modifier.size(18.dp)) },
        )
    }
    Box(
        Modifier.size(44.dp).clip(CircleShape).pressable(0.88f, onClick = action),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(bg)
                .then(if (status is DownloadStatus.Paused) Modifier.border(1.dp, Nf.Line, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

/** Next up to [count] episodes starting from [startIndex] that aren't already saved or queued. */
internal fun nextBatchToDownload(
    episodes: List<Episode>,
    startIndex: Int,
    downloads: DownloadsState,
    count: Int = 3,
): List<Episode> {
    if (episodes.isEmpty() || count <= 0) return emptyList()
    val from = startIndex.coerceIn(0, episodes.lastIndex)
    return episodes.drop(from)
        .filter { ep ->
            !downloads.isDownloaded(ep.id) &&
                downloads.active[ep.id].let { it == null || it is DownloadStatus.Failed }
        }
        .take(count)
}

private val UPLOADED_DATE_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("ru"))

/** "2023-09-29 18:05:57" → "Вышла 29 сент. 2023". */
private fun uploaded(s: String?): String? = runCatching {
    val d = java.time.LocalDate.parse(s!!.take(10))
    "Вышла " + d.format(UPLOADED_DATE_FORMAT)
}.getOrNull()

/**
 * The studio picker: kinds as Anime 365 names them, and in each the studios with the most episodes first.
 * Every row shows which episodes that studio has. With [startFor] it is the first-play question "В чём смотреть?":
 * studios that have that episode come first, the rest are shown but can't start it, and a tap starts playback.
 */
@Composable
private fun TranslationsPage(
    state: PlayState.Ready?, accent: Color, startFor: Int?, preferred: TranslationKind, showBack: Boolean,
    downloadPrompt: String? = null,
    onBindAtTop: (() -> Boolean) -> Unit,
    onBack: () -> Unit, onPick: (Studio) -> Unit,
) {
    val haptics = rememberNfHaptics()
    val groups = state?.studios.orEmpty()
    val kinds = groups.keys.toList()
    val ep = startFor?.let { state?.episodes?.getOrNull(it) }
    var kind by remember(kinds) {
        mutableStateOf(state?.studio?.kind?.takeIf { it in kinds } ?: preferred.takeIf { it in kinds } ?: kinds.firstOrNull())
    }
    val scope = state?.scope.orEmpty()
    val fav = rememberFavouriteStudios()
    Column(Modifier.fillMaxWidth().wrapContentHeight()) {
        Row(Modifier.padding(start = if (showBack) 12.dp else 22.dp, end = 22.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showBack) {
                Box(Modifier.size(40.dp).clip(CircleShape).pressable(0.85f, onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "К сериям", tint = Nf.Text, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(6.dp))
            }
            Column {
                Text(
                    when {
                        downloadPrompt != null -> "Озвучка для загрузки"
                        ep != null -> "В чём смотреть?"
                        else -> "Перевод"
                    },
                    style = Type.Display, color = Nf.Text,
                )
                Text(
                    when {
                        downloadPrompt != null -> downloadPrompt
                        ep != null && (state?.episodes?.size ?: 0) > 1 -> "${ep.label} · выбор запомнится для следующих серий"
                        ep != null -> "Выбор запомнится для этого тайтла"
                        state != null && state.episodes.size > scope.size -> "Серии посчитаны для ${Studios.ranges(scope)} · выбор запомнится для тайтла"
                        else -> "Выбор запомнится для этого тайтла"
                    },
                    style = Type.Caption, color = Nf.TextMute,
                )
            }
        }
        if (state?.studios == null) {
            SideEffect { onBindAtTop { true } }
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(4) { Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp)).shimmer()) }
            }
            return@Column
        }
        if (kinds.isEmpty()) {
            SideEffect { onBindAtTop { true } }
            EmptyState("Переводов пока нет", state.trError ?: "На Anime 365 для этого тайтла ещё ничего не загрузили")
            return@Column
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
        ) {
            items(kinds) { k ->
                val on = k == kind
                val bg by animateColorAsState(if (on) accent.copy(alpha = 0.2f) else Nf.SurfaceHi, NfMotion.colorSpec(), label = "kd")
                Row(
                    Modifier.clip(CircleShape).background(bg).border(1.dp, if (on) accent.copy(alpha = 0.5f) else Color.Transparent, CircleShape)
                        .pressable(0.94f) {
                            if (!on) haptics.tick()
                            kind = k
                        }.padding(horizontal = 13.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(kindIcon(k), null, tint = if (on) accent else Nf.TextMute, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${k.title} · ${groups[k]?.size ?: 0}", style = Type.Label, color = if (on) accent else Nf.TextDim)
                    if (groups[k].orEmpty().any { it.key in fav }) FavouriteDot()
                }
            }
        }
        if (kind == TranslationKind.Raw) Text(
            "Серия как в оригинале: японский звук, без озвучки и субтитров",
            style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp),
        )
        val list = groups[kind].orEmpty().let { l -> if (ep != null) l.sortedByDescending { it.has(ep.id) } else l }
        // Starred studios lead, in a block of their own; the rest follow in the site's order.
        val favs = list.filter { it.key in fav }
        val rest = list.filterNot { it.key in fav }
        // A newly starred studio moves into "Любимые" at the top: follow it there instead of leaving it off screen.
        val listState = rememberLazyListState()
        SideEffect { onBindAtTop { isListAtTop(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) } }
        val favKeys = favs.map { it.key }
        var seenFavs by remember(kind) { mutableStateOf(favKeys) }
        LaunchedEffect(favKeys) {
            if (favKeys.size > seenFavs.size && listState.firstVisibleItemIndex < 8) listState.animateScrollToItem(0)
            seenFavs = favKeys
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            if (favs.isNotEmpty()) {
                item(key = "h-fav") {
                    ListOverline("Любимые", FavouriteTint, star = true, modifier = Modifier.animateItem().padding(start = 24.dp, top = 8.dp, bottom = 6.dp))
                }
                items(favs, key = { it.key }) { s -> StudioRow(s, state, ep, accent, scope, true, fav, onPick, Modifier.animateItem()) }
                if (rest.isNotEmpty()) item(key = "h-rest") {
                    ListOverline("Остальные", Nf.TextMute, modifier = Modifier.animateItem().padding(start = 24.dp, top = 18.dp, bottom = 6.dp))
                }
            }
            items(rest, key = { it.key }) { s -> StudioRow(s, state, ep, accent, scope, false, fav, onPick, Modifier.animateItem()) }
        }
    }
}

/**
 * One studio of the picker. A favourite sits on a faint gold wash with a gold star; any row can be starred or
 * unstarred from its star without picking it.
 */
@Composable
private fun StudioRow(
    s: Studio, state: PlayState.Ready, ep: Episode?, accent: Color, scope: List<Episode>, isFav: Boolean,
    fav: FavouriteStudios, onPick: (Studio) -> Unit, modifier: Modifier,
) {
    val haptics = rememberNfHaptics()
    val on = s.key == state.studio?.key
    val lacks = ep != null && !s.has(ep.id)
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.padding(horizontal = 12.dp, vertical = 2.dp).fillMaxWidth().clip(shape)
            .background(
                when {
                    on -> accent.copy(alpha = 0.10f)
                    isFav -> Nf.Amber.copy(alpha = if (lacks) 0.03f else 0.06f)
                    else -> Color.Transparent
                }
            )
            .then(if (isFav) Modifier.border(1.dp, Nf.Amber.copy(alpha = if (on) 0.4f else 0.16f), shape) else Modifier)
            .pressable(0.98f, enabled = !lacks) {
                haptics.confirm()
                onPick(s)
            }.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.author, style = Type.Title, color = if (on) accent else if (lacks) Nf.TextMute else Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                when {
                    lacks -> Text("Нет ${ep!!.label.lowercase()}", style = Type.Caption, color = Nf.Amber.copy(alpha = 0.8f), modifier = Modifier.padding(top = 2.dp))
                    s.details.isNotEmpty() -> Text(
                        s.details, style = Type.Caption, color = Nf.TextMute, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            FavouriteStar(isFav, { fav.toggle(s.key, s.author) })
            Spacer(Modifier.width(4.dp))
            if (s.qualityLabel.isNotBlank()) Tag(s.qualityLabel, if (s.bestHeight >= 1080 && !lacks) Nf.Mint else Nf.TextDim)
            when {
                on -> Icon(Icons.Rounded.Check, null, tint = accent, modifier = Modifier.padding(start = 10.dp).size(20.dp))
                ep != null && !lacks -> Box(
                    Modifier.padding(start = 10.dp).size(30.dp).clip(CircleShape).background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.PlayArrow, "Смотреть", tint = accent, modifier = Modifier.size(18.dp)) }
            }
        }
        if (scope.size > 1) {
            CoverageBar(s, scope, if (lacks) Nf.TextMute else if (on) accent else accent.copy(alpha = 0.6f), Modifier.padding(top = 8.dp), height = 5.dp)
            Text(Studios.coverageText(s, scope), style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 5.dp))
        }
    }
}

internal fun plural(n: Int, one: String, few: String, many: String): String {
    val m10 = n % 10; val m100 = n % 100
    return when { m10 == 1 && m100 != 11 -> one; m10 in 2..4 && m100 !in 12..14 -> few; else -> many }
}
