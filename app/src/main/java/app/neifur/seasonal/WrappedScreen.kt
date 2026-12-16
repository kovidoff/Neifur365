@file:OptIn(ExperimentalLayoutApi::class)

package app.neifur.seasonal

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.palette.graphics.Palette
import app.neifur.AnimeStub
import app.neifur.container
import app.neifur.data.a365.AccountState
import app.neifur.ui.Nf
import app.neifur.ui.NfMotion
import app.neifur.ui.NfToast
import app.neifur.ui.PosterImage
import app.neifur.ui.PosterShape
import app.neifur.ui.Type
import app.neifur.ui.normalizeDarkAccent
import app.neifur.ui.pressable
import app.neifur.ui.rememberNfHaptics
import app.neifur.ui.screens.Wordmark
import app.neifur.ui.screens.formatWatchTime
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.absoluteValue
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class WrappedSlide {
    Intro,
    Scale,
    Quiz,
    TopTitles,
    TasteAndWorld,
    EraAndPace,
    RhythmAndMonthly,
    LoyaltyAnd2027,
    ShareCard,
}

private val MONTHS_RU = listOf("Я", "Ф", "М", "А", "М", "И", "И", "А", "С", "О", "Н", "Д")
private val PEAK_MONTH_NAMES = listOf(
    "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
    "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь",
)

@Composable
fun WrappedScreen(
    demoMode: Boolean = false,
    onOpenAnime: (AnimeStub) -> Unit = {},
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val container = ctx.container
    val haptics = rememberNfHaptics()
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val today = LocalTodayDate.current
    val targetYear = remember(today) { wrappedTargetYear(today) }

    val account by container.account.state.collectAsStateWithLifecycle()
    val lists by container.lists.state.collectAsStateWithLifecycle()
    val history by container.historyState.collectAsStateWithLifecycle()
    val studios by container.prefs.favouriteStudios.collectAsStateWithLifecycle(initialValue = emptyList())
    val picks by container.picksState.collectAsStateWithLifecycle()
    val preferredKind by container.preferredKindState.collectAsStateWithLifecycle()

    var scopeChoice by remember { mutableStateOf(WrappedScopeChoice.Auto) }
    var localDemo by remember(demoMode) { mutableStateOf(demoMode) }
    val profile = (account as? AccountState.SignedIn)?.profile

    var metaByMalId by remember { mutableStateOf<Map<Long, WrappedTitleMeta>>(emptyMap()) }
    var metaReady by remember(localDemo) { mutableStateOf(localDemo) }
    var prepProgress by remember {
        mutableStateOf(WrappedLoadProgress(0.16f, "Читаем списки Anime\u00A0365…"))
    }
    var listsTimedOut by remember { mutableStateOf(false) }
    var retryTick by remember { mutableIntStateOf(0) }
    var canSkipMeta by remember { mutableStateOf(false) }

    LaunchedEffect(localDemo, profile?.id, lists.loaded, retryTick) {
        if (localDemo || profile == null) {
            metaReady = true
            return@LaunchedEffect
        }
        if (!lists.loaded) {
            listsTimedOut = false
            prepProgress = WrappedLoadProgress(0.20f, "Читаем списки Anime\u00A0365…")
            if (retryTick > 0) container.lists.refresh() else container.lists.refreshIfStale()
            return@LaunchedEffect
        }
        listsTimedOut = false
        if (lists.titles.isEmpty()) {
            metaReady = true
            return@LaunchedEffect
        }
        metaByMalId = loadWrappedMetadata(ctx, container.shikimori, lists.titles, targetYear = targetYear) { p ->
            prepProgress = p
        }
        metaReady = true
    }

    LaunchedEffect(localDemo, profile?.id, lists.loaded, retryTick) {
        if (!localDemo && profile != null && !lists.loaded) {
            delay(7000L)
            if (!lists.loaded) listsTimedOut = true
        }
    }

    LaunchedEffect(localDemo, lists.loaded, metaReady) {
        if (!localDemo && lists.loaded && !metaReady) {
            canSkipMeta = false
            delay(4000L)
            canSkipMeta = true
        }
    }

    BackHandler(onBack = onClose)

    // Atmospheric preparation screen while Anime 365 lists and lightweight Shikimori metadata load (cached on disk).
    if (!localDemo && profile != null && (!lists.loaded || !metaReady)) {
        PreparingWrappedView(
            progress = prepProgress,
            targetYear = targetYear,
            listsTimedOut = listsTimedOut,
            canSkip = lists.loaded && !metaReady && canSkipMeta,
            onRetry = {
                haptics.tick()
                retryTick++
            },
            onSkip = {
                haptics.tick()
                metaReady = true
            },
            onOpenDemo = {
                haptics.tick()
                localDemo = true
                metaReady = true
            },
            onClose = onClose,
        )
        return
    }

    val report = remember(localDemo, profile, lists.titles, history, studios, picks, preferredKind, targetYear, scopeChoice, metaByMalId) {
        if (localDemo || profile == null) {
            demoWrappedReport(profile?.name ?: "Зритель", profile?.avatarUrl)
        } else {
            computeWrappedReport(
                profileName = profile.name,
                avatarUrl = profile.avatarUrl,
                lists = lists,
                history = history,
                favouriteStudios = studios,
                picks = picks,
                preferredKind = preferredKind,
                targetYear = targetYear,
                scopeChoice = scopeChoice,
                metaByMalId = metaByMalId,
            )
        }
    }

    if (!localDemo && profile != null && lists.loaded && !report.hasActivity) {
        EmptyWrappedView(
            targetYear = targetYear,
            onOpenDemo = {
                haptics.confirm()
                localDemo = true
            },
            onClose = onClose,
        )
        return
    }

    val topPosterUrl = report.topTitles.firstOrNull()?.posterUrl
    var topPosterColor by remember(topPosterUrl) { mutableStateOf<Color?>(null) }
    LaunchedEffect(topPosterUrl) {
        topPosterColor = null
        if (topPosterUrl.isNullOrBlank()) return@LaunchedEffect
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val req = ImageRequest.Builder(ctx).data(topPosterUrl).allowHardware(false).size(200, 280).build()
                val bmp = SingletonImageLoader.get(ctx).execute(req).image?.toBitmap() ?: return@runCatching null
                val pal = Palette.from(bmp).generate()
                val rgb = pal.vibrantSwatch?.rgb
                    ?: pal.lightVibrantSwatch?.rgb
                    ?: pal.dominantSwatch?.rgb
                    ?: return@runCatching null
                normalizeDarkAccent(Color(rgb))
            }.getOrNull()
        }
        topPosterColor = extracted
    }

    val slides = remember(report) {
        buildList {
            add(WrappedSlide.Intro)
            add(WrappedSlide.Scale)
            if (report.quiz != null) add(WrappedSlide.Quiz)
            if (report.topTitles.isNotEmpty()) add(WrappedSlide.TopTitles)
            add(WrappedSlide.TasteAndWorld)
            if (report.eraStats != null || report.paceStats != null) add(WrappedSlide.EraAndPace)
            if (report.favoriteStudio != null || report.topAnimationStudio != null || report.peakTimeOfDay != null || report.peakDayOfWeek != null || report.hasMonthlyChart) {
                add(WrappedSlide.RhythmAndMonthly)
            }
            if (report.loyaltyStats != null) add(WrappedSlide.LoyaltyAnd2027)
            add(WrappedSlide.ShareCard)
        }
    }

    val pager = rememberPagerState(pageCount = { slides.size })
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    var paused by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var quizPickedId by remember(report.scope, report.isDemo) { mutableStateOf<Long?>(null) }
    var pickedCardTheme by remember { mutableStateOf(WrappedCardTheme.Aurora) }
    var pickedCardFormat by remember { mutableStateOf(WrappedCardFormat.Feed4x5) }
    var navJob by remember { mutableStateOf<Job?>(null) }

    // Owned by page index so fast swipes and auto-advance never flash a full 1.0 bar onto the next segment.
    var progressPage by remember { mutableIntStateOf(0) }
    var progressValue by remember { mutableFloatStateOf(0f) }

    fun animateToPage(target: Int) {
        val clamped = target.coerceIn(0, slides.lastIndex)
        if (clamped == pager.currentPage && pager.currentPageOffsetFraction == 0f) return
        navJob?.cancel()
        navJob = scope.launch {
            pager.animateScrollToPage(
                clamped,
                animationSpec = tween(durationMillis = 400, easing = NfMotion.EaseEmphasized),
            )
        }
    }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(3200)
            notice = null
        }
    }

    // Safety snap-back: if a swipe or system gesture ends slightly off-center, snap crisply to currentPage.
    LaunchedEffect(dragged, pager.isScrollInProgress) {
        if (!dragged && !pager.isScrollInProgress && pager.currentPageOffsetFraction != 0f) {
            pager.scrollToPage(pager.currentPage)
        }
    }

    val currentSlide = slides.getOrElse(pager.currentPage) { WrappedSlide.Intro }
    val isInteractiveSlide = currentSlide == WrappedSlide.Quiz ||
        currentSlide == WrappedSlide.LoyaltyAnd2027 ||
        currentSlide == WrappedSlide.ShareCard

    LaunchedEffect(pager, pager.currentPage, slides.size, isInteractiveSlide, lifecycle) {
        val page = pager.currentPage
        val isLast = page >= slides.lastIndex
        progressPage = page
        if (isLast || isInteractiveSlide) {
            progressValue = 1f
            return@LaunchedEffect
        }
        progressValue = 0f
        val durationMs = when (currentSlide) {
            WrappedSlide.TasteAndWorld, WrappedSlide.RhythmAndMonthly, WrappedSlide.EraAndPace -> 8800f
            else -> 6800f
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!pager.isScrollInProgress && pager.currentPageOffsetFraction != 0f) {
                pager.scrollToPage(page)
            }
            var elapsedMs = 0f
            var lastNs = 0L
            while (isActive && elapsedMs < durationMs) {
                withFrameNanos { now ->
                    if (lastNs != 0L && !paused && !dragged && !pager.isScrollInProgress && !sharing && !saving) {
                        val dtMs = ((now - lastNs) / 1_000_000f).coerceIn(0f, 50f)
                        elapsedMs += dtMs
                    }
                    lastNs = now
                }
                progressValue = (elapsedMs / durationMs).coerceIn(0f, 1f)
            }
            if (elapsedMs >= durationMs && !paused && !dragged && !pager.isScrollInProgress && page < slides.lastIndex) {
                animateToPage(page + 1)
            }
        }
    }

    val appAccent = Nf.Violet
    val appAccentEnd = Nf.AccentEnd
    val targetGlowA = when (currentSlide) {
        WrappedSlide.Intro -> Color(0xFF7CE8FF)
        WrappedSlide.Scale -> appAccent
        WrappedSlide.Quiz -> Nf.Amber
        WrappedSlide.TopTitles -> topPosterColor ?: appAccent
        WrappedSlide.TasteAndWorld -> appAccent
        WrappedSlide.EraAndPace -> Color(0xFF63B3FF)
        WrappedSlide.RhythmAndMonthly -> Nf.Mint
        WrappedSlide.LoyaltyAnd2027 -> Color(0xFF52E5A8)
        WrappedSlide.ShareCard -> pickedCardTheme.fixedAccent?.let(::Color) ?: appAccent
    }
    val targetGlowB = when (currentSlide) {
        WrappedSlide.Intro -> Color(0xFF5EEAD4)
        WrappedSlide.Scale -> appAccentEnd
        WrappedSlide.Quiz -> Color(0xFFFF6B9A)
        WrappedSlide.TopTitles -> appAccentEnd
        WrappedSlide.TasteAndWorld -> Color(0xFFFFB85C)
        WrappedSlide.EraAndPace -> appAccent
        WrappedSlide.RhythmAndMonthly -> appAccent
        WrappedSlide.LoyaltyAnd2027 -> Color(0xFF63B3FF)
        WrappedSlide.ShareCard -> pickedCardTheme.fixedAccentEnd?.let(::Color) ?: appAccentEnd
    }
    val glowA by animateColorAsState(targetGlowA, tween(450), label = "glowA")
    val glowB by animateColorAsState(targetGlowB, tween(450), label = "glowB")

    // Outer root has NO systemBarsPadding so ink, glow, poster backdrop, and snow extend seamlessly behind system bars.
    Box(
        Modifier
            .fillMaxSize()
            .background(Nf.Ink)
            .drawBehind {
                val p = ((pager.currentPage + pager.currentPageOffsetFraction) / (slides.size - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
                val centerA = Offset(size.width * (0.2f + 0.6f * p), size.height * 0.22f)
                val rA = size.maxDimension * 0.74f
                drawCircle(
                    Brush.radialGradient(
                        listOf(glowA.copy(alpha = 0.26f), Color.Transparent),
                        centerA,
                        rA,
                    ),
                    radius = rA,
                    center = centerA,
                )
                val centerB = Offset(size.width * (0.85f - 0.6f * p), size.height * 0.76f)
                val rB = size.maxDimension * 0.68f
                drawCircle(
                    Brush.radialGradient(
                        listOf(glowB.copy(alpha = 0.16f), Color.Transparent),
                        centerB,
                        rB,
                    ),
                    radius = rB,
                    center = centerB,
                )
            },
    ) {
        // Blurred #1 poster ambient backdrop on the Podium slide
        val podiumVisible = currentSlide == WrappedSlide.TopTitles && !topPosterUrl.isNullOrBlank()
        val podiumBgAlpha by animateFloatAsState(if (podiumVisible) 1f else 0f, tween(420), label = "podium-bg")
        if (podiumBgAlpha > 0.01f && !topPosterUrl.isNullOrBlank()) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = podiumBgAlpha }) {
                PosterImage(
                    topPosterUrl,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { scaleX = 1.25f; scaleY = 1.25f }
                        .let { m ->
                            if (Build.VERSION.SDK_INT >= 31) m.blur(48.dp, BlurredEdgeTreatment.Unbounded).alpha(0.32f)
                            else m.alpha(0.11f)
                        },
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Nf.Ink.copy(alpha = 0.72f),
                            0.45f to Nf.Ink.copy(alpha = 0.52f),
                            1f to Nf.Ink.copy(alpha = 0.94f),
                        )
                    )
                )
            }
        }

        SnowfallOverlay(
            modifier = Modifier.fillMaxSize(),
            count = 16,
            maxAlpha = 0.30f,
            fadeOutBottom = true,
        )

        // Edge-only tap navigation (left 20% / right 20%) + non-consuming hold-to-pause in the middle 60%
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(pager, slides.size, isInteractiveSlide) {
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downX = down.position.x
                        val downY = down.position.y
                        val downTime = down.uptimeMillis
                        val holdJob = if (!isInteractiveSlide) {
                            scope.launch {
                                delay(140)
                                paused = true
                            }
                        } else null
                        var moved = false
                        var wasConsumed = down.isConsumed
                        var lastUpTime = downTime
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Final)
                                if (event.changes.any { it.isConsumed }) {
                                    wasConsumed = true
                                }
                                val active = event.changes.firstOrNull { it.id == down.id }
                                if (active != null) {
                                    if (hypot(active.position.x - downX, active.position.y - downY) > slop) {
                                        moved = true
                                        holdJob?.cancel()
                                        paused = false
                                    }
                                    lastUpTime = active.uptimeMillis
                                }
                                if (event.changes.none { it.pressed }) break
                            }
                        } finally {
                            holdJob?.cancel()
                            paused = false
                        }
                        val elapsed = lastUpTime - downTime
                        if (!moved && !wasConsumed && elapsed < 280L && !pager.isScrollInProgress) {
                            when {
                                downX < size.width * 0.20f && pager.currentPage > 0 -> {
                                    haptics.tick()
                                    animateToPage(pager.currentPage - 1)
                                }
                                downX > size.width * 0.80f && pager.currentPage < slides.lastIndex -> {
                                    haptics.tick()
                                    animateToPage(pager.currentPage + 1)
                                }
                            }
                        }
                    }
                },
        ) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
                flingBehavior = PagerDefaults.flingBehavior(state = pager, snapPositionalThreshold = 0.28f),
            ) { pageIndex ->
                // Hold reveal state while swiping out; only reset once the page is settled offscreen.
                var revealed by remember(slides.size, report.scope, pageIndex) {
                    mutableStateOf(pager.currentPage == pageIndex)
                }
                LaunchedEffect(pager.currentPage, pager.settledPage, pager.isScrollInProgress, pageIndex) {
                    if (pager.currentPage == pageIndex) {
                        revealed = true
                    } else if (!pager.isScrollInProgress && pager.settledPage != pageIndex) {
                        revealed = false
                    }
                }

                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val pageOffset = ((pager.currentPage - pageIndex) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                            alpha = 1f - pageOffset * 0.28f
                            val sc = 1f - pageOffset * 0.032f
                            scaleX = sc
                            scaleY = sc
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        Modifier
                            .systemBarsPadding()
                            .widthIn(max = 560.dp)
                            .fillMaxSize()
                            .padding(top = 68.dp, bottom = 20.dp, start = 20.dp, end = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        when (slides[pageIndex]) {
                            WrappedSlide.Intro -> IntroSlide(
                                report = report,
                                active = revealed,
                                onSelectScope = { ch ->
                                    if (scopeChoice != ch) {
                                        haptics.tick()
                                        scopeChoice = ch
                                    }
                                },
                            )
                            WrappedSlide.Scale -> ScaleSlide(report, revealed)
                            WrappedSlide.Quiz -> report.quiz?.let { q ->
                                QuizSlide(
                                    quiz = q,
                                    active = revealed,
                                    pickedId = quizPickedId,
                                    onPick = { picked ->
                                        if (quizPickedId == null) {
                                            quizPickedId = picked.id
                                            if (picked.id == q.winnerId) haptics.confirm() else haptics.tick()
                                        }
                                    },
                                    onNext = {
                                        haptics.tick()
                                        animateToPage(pageIndex + 1)
                                    },
                                )
                            }
                            WrappedSlide.TopTitles -> TopTitlesSlide(
                                report = report,
                                active = revealed,
                                posterAccent = topPosterColor ?: Nf.Violet,
                                onOpenAnime = onOpenAnime,
                            )
                            WrappedSlide.TasteAndWorld -> TasteAndWorldSlide(report, revealed)
                            WrappedSlide.EraAndPace -> EraAndPaceSlide(report, revealed)
                            WrappedSlide.RhythmAndMonthly -> RhythmAndMonthlySlide(report, revealed)
                            WrappedSlide.LoyaltyAnd2027 -> LoyaltyAnd2027Slide(
                                report = report,
                                active = revealed,
                                onOpenAnime = onOpenAnime,
                            )
                            WrappedSlide.ShareCard -> ShareCardSlide(
                                report = report,
                                theme = pickedCardTheme,
                                format = pickedCardFormat,
                                sharing = sharing,
                                saving = saving,
                                onSelectTheme = { pickedCardTheme = it },
                                onSelectFormat = { pickedCardFormat = it },
                                onShare = {
                                    if (!sharing && !saving) {
                                        sharing = true
                                        haptics.confirm()
                                        val aInt = appAccent.toArgb()
                                        val bInt = appAccentEnd.toArgb()
                                        scope.launch {
                                            runCatching {
                                                val file = exportWrappedCardPng(ctx, report, pickedCardTheme, pickedCardFormat, aInt, bInt)
                                                shareWrappedCard(ctx, file)
                                            }.onFailure {
                                                notice = "Не получилось отправить открытку" to true
                                            }
                                            sharing = false
                                        }
                                    }
                                },
                                onSaveGallery = {
                                    if (!sharing && !saving) {
                                        saving = true
                                        haptics.confirm()
                                        val aInt = appAccent.toArgb()
                                        val bInt = appAccentEnd.toArgb()
                                        scope.launch {
                                            val ok = runCatching {
                                                val file = exportWrappedCardPng(ctx, report, pickedCardTheme, pickedCardFormat, aInt, bInt)
                                                saveWrappedCardToGallery(ctx, file)
                                            }.getOrDefault(false)
                                            notice = if (ok) {
                                                "Открытка сохранена в Галерею" to false
                                            } else {
                                                "Нажмите «Поделиться», чтобы сохранить открытку" to true
                                            }
                                            saving = false
                                        }
                                    }
                                },
                                onClose = onClose,
                            )
                        }
                    }
                }
            }
        }

        // Top Story bars + Header row (safely inset only from status bar)
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            StoryProgressBars(
                count = slides.size,
                currentPage = pager.currentPage,
                isStaticFull = isInteractiveSlide || pager.currentPage >= slides.lastIndex,
                progressPageProvider = { progressPage },
                progressProvider = { progressValue },
                modifier = Modifier.fillMaxWidth().height(3.dp),
            )

            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Wordmark()
                if (report.isDemo) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "ДЕМО",
                        style = Type.Overline.copy(fontSize = 9.5.sp),
                        color = Nf.Amber,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Nf.Amber.copy(alpha = 0.14f))
                            .border(1.dp, Nf.Amber.copy(alpha = 0.35f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                AnimatedVisibility(
                    visible = paused,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(150)),
                ) {
                    Text(
                        "Пауза",
                        style = Type.Caption.copy(fontSize = 11.sp),
                        color = Nf.Text,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(CircleShape)
                            .background(Nf.Surface.copy(alpha = 0.85f))
                            .border(1.dp, Nf.Line, CircleShape)
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
                Text(
                    "${pager.currentPage + 1} / ${slides.size}",
                    style = Type.Caption.copy(fontSize = 11.5.sp),
                    color = Nf.TextMute,
                    modifier = Modifier.padding(end = 10.dp),
                )
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Nf.Surface.copy(alpha = 0.85f))
                        .border(1.dp, Nf.Line, CircleShape)
                        .pressable(0.9f, onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, "Закрыть", tint = Nf.Text, modifier = Modifier.size(18.dp))
                }
            }
        }

        NfToast(
            message = notice?.first,
            isError = notice?.second == true,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
        )
    }
}

/**
 * Draws all top story progress segments in a single draw-phase pass so 60fps timer ticks never trigger recomposition
 * and an outgoing full value cannot flash on the next slide.
 */
@Composable
private fun StoryProgressBars(
    count: Int,
    currentPage: Int,
    isStaticFull: Boolean,
    progressPageProvider: () -> Int,
    progressProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val trackColor = Color.White.copy(alpha = 0.18f)
    val fillColor = Color.White.copy(alpha = 0.94f)
    Canvas(modifier) {
        if (count <= 0) return@Canvas
        val gap = 5.dp.toPx()
        val segW = (size.width - gap * (count - 1)) / count
        if (segW <= 0f) return@Canvas
        val h = size.height
        val r = CornerRadius(h * 0.5f, h * 0.5f)
        val activeFill = when {
            isStaticFull -> 1f
            progressPageProvider() == currentPage -> progressProvider().coerceIn(0f, 1f)
            else -> 0f
        }
        for (i in 0 until count) {
            val left = i * (segW + gap)
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(left, 0f),
                size = Size(segW, h),
                cornerRadius = r,
            )
            val fill = when {
                i < currentPage -> 1f
                i == currentPage -> activeFill
                else -> 0f
            }
            if (fill > 0.002f) {
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(left, 0f),
                    size = Size(segW * fill, h),
                    cornerRadius = r,
                )
            }
        }
    }
}

@Composable
private fun WrappedReveal(
    active: Boolean,
    delayMs: Int = 0,
    content: @Composable () -> Unit,
) {
    val t by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = 400, delayMillis = delayMs, easing = NfMotion.EaseEmphasized),
        label = "wr-rev-$delayMs",
    )
    Box(
        Modifier.graphicsLayer {
            alpha = t
            translationY = (1f - t) * 16.dp.toPx()
        }
    ) {
        content()
    }
}

@Composable
private fun SlideOverline(text: String, accent: Color = Nf.Violet) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.34f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Rounded.AcUnit, null, tint = accent, modifier = Modifier.size(13.dp))
        Text(
            text,
            style = Type.Overline,
            color = accent,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun IntroSlide(
    report: WrappedReport,
    active: Boolean,
    onSelectScope: (WrappedScopeChoice) -> Unit,
) {
    val accent = Nf.Violet
    val accentEnd = Nf.AccentEnd
    val heading = if (report.scope == WrappedScope.Year2026) {
        "Твой\u00A0${report.targetYear} в\u00A0Anime\u00A0365"
    } else {
        "Твои итоги в\u00A0Anime\u00A0365"
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WrappedReveal(active, 0) {
            SlideOverline(
                if (report.scope == WrappedScope.Year2026) "ИТОГИ\u00A0${report.targetYear} · ANIME\u00A0365"
                else "ИТОГИ ПРОФИЛЯ · ANIME\u00A0365"
            )
        }
        Spacer(Modifier.height(22.dp))
        WrappedReveal(active, 80) {
            Box(
                Modifier
                    .size(152.dp)
                    .drawBehind {
                        val r = size.minDimension * 0.50f
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to accent.copy(alpha = 0.32f),
                                0.55f to accentEnd.copy(alpha = 0.12f),
                                1f to Color.Transparent,
                                center = center,
                                radius = r,
                            ),
                            radius = r,
                            center = center,
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(116.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(accent, accentEnd)))
                        .padding(3.5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!report.avatarUrl.isNullOrBlank()) {
                        PosterImage(report.avatarUrl, Modifier.fillMaxSize().clip(CircleShape))
                    } else {
                        Box(Modifier.fillMaxSize().clip(CircleShape).background(Nf.Surface), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Person, null, tint = Nf.TextDim, modifier = Modifier.size(44.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        WrappedReveal(active, 150) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    report.profileName,
                    style = Type.Title.copy(fontSize = 18.sp),
                    color = Nf.TextDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    heading,
                    style = Type.Hero.copy(fontSize = 30.sp, lineHeight = 36.sp, lineBreak = LineBreak.Heading),
                    color = Nf.Text,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Собрали всё, что ты смотрел, оценивал и\u00A0доводил до\u00A0финальных титров по\u00A0истории Anime\u00A0365 и\u00A0Neifur.",
                    style = Type.Body.copy(lineBreak = LineBreak.Paragraph),
                    color = Nf.TextDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
        }

        if (report.canToggleScope) {
            Spacer(Modifier.height(22.dp))
            WrappedReveal(active, 220) {
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(Nf.Surface)
                        .border(1.dp, Nf.Line, CircleShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val is2026 = report.scope == WrappedScope.Year2026
                    ScopePill("${report.targetYear}\u00A0год", is2026) { onSelectScope(WrappedScopeChoice.Year2026) }
                    ScopePill("Всё\u00A0время", !is2026) { onSelectScope(WrappedScopeChoice.AllTime) }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("Свайпай или нажимай по\u00A0краям", style = Type.Caption, color = Nf.TextMute)
    }
}

@Composable
private fun ScopePill(label: String, selected: Boolean, onClick: () -> Unit) {
    val p by animateFloatAsState(if (selected) 1f else 0f, NfMotion.quickSpec(), label = "scp")
    val bg = lerp(Color.Transparent, Nf.Violet.copy(alpha = 0.22f), p)
    val fg = lerp(Nf.TextMute, Nf.Text, p)
    Text(
        label,
        style = Type.Label.copy(fontSize = 12.5.sp),
        color = fg,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun ScaleSlide(report: WrappedReport, active: Boolean) {
    val accent = Nf.Violet
    val accentEnd = Nf.AccentEnd
    val factor by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(720, easing = NfMotion.EaseEmphasized),
        label = "scale-cnt",
    )
    val animEp = (report.episodesCount * factor).roundToInt()
    val animMin = (report.estimatedMinutes * factor).roundToInt()
    val animTitles = (report.titlesCount * factor).roundToInt()
    val animCompleted = (report.completedCount * factor).roundToInt()
    val (watchValue, watchSub) = formatWatchTime(animMin)
    val epSubLabel = if (report.scope == WrappedScope.Year2026) {
        "${pluralRu(animEp, "серия", "серии", "серий")} в\u00A0${report.targetYear}\u00A0году"
    } else {
        "${pluralRu(animEp, "серия", "серии", "серий")} в\u00A0коллекции"
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WrappedReveal(active, 0) { SlideOverline("МАСШТАБ ПРОСМОТРА") }
        Spacer(Modifier.height(16.dp))
        WrappedReveal(active, 80) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "$animEp",
                    style = Type.Hero.copy(fontSize = 62.sp, lineHeight = 66.sp, fontFeatureSettings = "tnum"),
                    color = Nf.Text,
                )
                Text(epSubLabel, style = Type.Title, color = accent)
                Spacer(Modifier.height(10.dp))
                Text(report.scaleHeadline, style = Type.Label.copy(lineBreak = LineBreak.Heading), color = Nf.Text, textAlign = TextAlign.Center)
                Text(
                    report.scaleComparison,
                    style = Type.Caption.copy(lineBreak = LineBreak.Paragraph),
                    color = Nf.TextDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        WrappedReveal(active, 180) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val effectiveWatchSub = if (animMin in 60 until 24 * 60 && report.watchSubtitle != null) {
                    report.watchSubtitle
                } else watchSub
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KpiCard("ВРЕМЯ", watchValue, effectiveWatchSub, accent, Modifier.weight(1f).fillMaxHeight())
                    KpiCard("ТАЙТЛОВ", "$animTitles", "до\u00A0конца:\u00A0$animCompleted", Nf.Mint, Modifier.weight(1f).fillMaxHeight())
                }
                val fb = report.formatBreakdown
                val totalFmt = (fb.tvCount + fb.movieCount + fb.otherCount).coerceAtLeast(1)
                if (fb.tvCount + fb.movieCount + fb.otherCount > 0) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Nf.Surface),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (fb.tvCount > 0) {
                            Box(Modifier.weight(fb.tvCount.toFloat() / totalFmt).fillMaxHeight().clip(CircleShape).background(accent))
                        }
                        if (fb.movieCount > 0) {
                            Box(Modifier.weight(fb.movieCount.toFloat() / totalFmt).fillMaxHeight().clip(CircleShape).background(Nf.Amber))
                        }
                        if (fb.otherCount > 0) {
                            Box(Modifier.weight(fb.otherCount.toFloat() / totalFmt).fillMaxHeight().clip(CircleShape).background(accentEnd))
                        }
                    }
                }
                val parts = buildList {
                    if (fb.tvCount > 0) add("Сериалы · ${fb.tvCount}")
                    if (fb.movieCount > 0) add("Фильмы · ${fb.movieCount}")
                    if (fb.otherCount > 0) add("OVA / Спец. · ${fb.otherCount}")
                    if (report.rewatchesCount > 0) add("Пересмотры · ${report.rewatchesCount}")
                }
                if (parts.isNotEmpty()) {
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        parts.forEach { label ->
                            Text(
                                label,
                                style = Type.Caption,
                                color = Nf.TextDim,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Nf.Surface)
                                    .border(1.dp, Nf.Line, CircleShape)
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                report.bestDayRecord?.let { rec ->
                    Text(
                        rec,
                        style = Type.Caption,
                        color = Nf.Amber,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Nf.Amber.copy(alpha = 0.12f))
                            .border(1.dp, Nf.Amber.copy(alpha = 0.28f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuizSlide(
    quiz: WrappedQuiz,
    active: Boolean,
    pickedId: Long?,
    onPick: (WrappedTitle) -> Unit,
    onNext: () -> Unit,
) {
    val answered = pickedId != null
    val guessedRight = pickedId != null && pickedId == quiz.winnerId
    val optionLetters = remember { listOf("A", "B", "C") }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        WrappedReveal(active, 0) { SlideOverline("ИНТЕРАКТИВ", Nf.Amber) }
        Spacer(Modifier.height(14.dp))
        WrappedReveal(active, 70) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    quiz.question,
                    style = Type.Display.copy(fontSize = 23.sp, lineBreak = LineBreak.Heading),
                    color = Nf.Text,
                    textAlign = TextAlign.Center,
                )
                Text(
                    quiz.subtitle,
                    style = Type.Caption,
                    color = Nf.TextDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            quiz.options.forEachIndexed { idx, option ->
                val isWinner = option.id == quiz.winnerId
                val isSelected = option.id == pickedId
                val borderTarget = when {
                    !answered -> Nf.Line
                    isWinner -> Nf.Mint
                    isSelected -> Nf.Red
                    else -> Nf.Line.copy(alpha = 0.5f)
                }
                val bgTarget = when {
                    !answered -> Nf.Surface
                    isWinner -> Nf.Mint.copy(alpha = 0.14f)
                    isSelected -> Nf.Red.copy(alpha = 0.12f)
                    else -> Nf.Surface.copy(alpha = 0.6f)
                }
                val letterTarget = when {
                    !answered -> Nf.TextDim
                    isWinner -> Nf.Mint
                    isSelected -> Nf.Red
                    else -> Nf.TextMute
                }
                val borderTint by animateColorAsState(borderTarget, tween(240), label = "qb-$idx")
                val bgTint by animateColorAsState(bgTarget, tween(240), label = "qbg-$idx")
                val letterCol by animateColorAsState(letterTarget, tween(240), label = "ql-$idx")

                WrappedReveal(active, 110 + idx * 55) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(bgTint)
                            .border(1.2.dp, borderTint, RoundedCornerShape(18.dp))
                            .pressable(0.97f, enabled = !answered) { onPick(option) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(letterCol.copy(alpha = 0.14f))
                                .border(1.dp, letterCol.copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(optionLetters.getOrElse(idx) { "${idx + 1}" }, style = Type.Caption, color = letterCol)
                        }
                        Spacer(Modifier.width(10.dp))
                        PosterImage(
                            option.posterUrl,
                            Modifier.width(46.dp).aspectRatio(0.7f).clip(RoundedCornerShape(10.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(option.title, style = Type.Title.copy(fontSize = 14.5.sp), color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val meta = buildList {
                                option.score?.let { add("★\u00A0$it/10") }
                                if (quiz.question.contains("часов") && option.minutesTotal > 0) {
                                    add("≈\u00A0${formatWatchTime(option.minutesTotal).first}")
                                }
                                if (option.watched > 0) add("${option.watched}\u00A0эп.")
                                if (option.year > 0) add("${option.year}")
                            }.joinToString(" · ")
                            if (meta.isNotEmpty() && answered) {
                                Text(meta, style = Type.Caption, color = if (isWinner) Nf.Mint else Nf.TextMute, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                        if (answered && isWinner) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = Nf.Mint, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        AnimatedContent(
            targetState = answered,
            transitionSpec = { (fadeIn(tween(220)) + scaleIn(initialScale = 0.94f)) togetherWith fadeOut(tween(140)) },
            label = "quiz-res",
        ) { done ->
            if (done) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (guessedRight) "В точку! Интуиция не подвела ✨" else "Почти! Вот правильный ответ",
                        style = Type.Label,
                        color = if (guessedRight) Nf.Mint else Nf.Amber,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        quiz.revealCaption,
                        style = Type.Caption,
                        color = Nf.TextDim,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(Nf.Violet, Nf.AccentEnd)))
                            .pressable(0.95f, onClick = onNext)
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Открыть пьедестал", style = Type.Label, color = Nf.Ink)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Nf.Ink, modifier = Modifier.size(16.dp))
                    }
                }
            } else {
                Text(
                    "Нажми на\u00A0карточку выше, чтобы проверить догадку",
                    style = Type.Caption,
                    color = Nf.TextMute,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun TopTitlesSlide(
    report: WrappedReport,
    active: Boolean,
    posterAccent: Color,
    onOpenAnime: (AnimeStub) -> Unit,
) {
    val top = report.topTitles
    val main = top.firstOrNull() ?: return
    val fanProgress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(560, easing = NfMotion.EaseEmphasized),
        label = "podium-fan",
    )

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WrappedReveal(active, 0) {
            SlideOverline(
                if (report.scope == WrappedScope.Year2026) "ПЬЕДЕСТАЛ ГОДА" else "ПЬЕДЕСТАЛ КОЛЛЕКЦИИ",
                posterAccent,
            )
        }
        Spacer(Modifier.height(14.dp))
        WrappedReveal(active, 90) {
            Box(
                Modifier
                    .height(172.dp)
                    .fillMaxWidth()
                    .drawBehind {
                        val r = size.height * 0.50f
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to posterAccent.copy(alpha = 0.28f),
                                0.55f to posterAccent.copy(alpha = 0.09f),
                                1f to Color.Transparent,
                                center = center,
                                radius = r,
                            ),
                            radius = r,
                            center = center,
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                top.take(3).reversed().forEachIndexed { revIdx, item ->
                    val idx = minOf(2, top.size - 1) - revIdx
                    val targetX = when (idx) { 1 -> -54f; 2 -> 54f; else -> 0f }
                    val targetRot = when (idx) { 1 -> -7f; 2 -> 7f; else -> 0f }
                    val sc = if (idx == 0) 1f else 0.84f
                    Box(
                        Modifier
                            .graphicsLayer {
                                translationX = (targetX * fanProgress).dp.toPx()
                                rotationZ = targetRot * fanProgress
                                scaleX = sc
                                scaleY = sc
                            }
                            .width(108.dp)
                            .aspectRatio(0.7f)
                            .clip(PosterShape)
                            .background(Nf.SurfaceHi)
                            .border(1.5.dp, if (idx == 0) posterAccent.copy(alpha = 0.85f) else Nf.Line, PosterShape),
                    ) {
                        PosterImage(item.posterUrl, Modifier.fillMaxSize())
                        if (idx == 0) {
                            Text(
                                "#1",
                                style = Type.Overline.copy(fontSize = 10.sp),
                                color = Nf.Ink,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Nf.Amber)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        WrappedReveal(active, 160) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (report.topTitlesByScore) "#1 В ЛИЧНОМ РЕЙТИНГЕ" else "ГЛАВНЫЙ ТАЙТЛ ПО ВРЕМЕНИ",
                    style = Type.Overline,
                    color = Nf.Amber,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    main.title,
                    style = Type.Display.copy(fontSize = 19.sp, lineBreak = LineBreak.Heading),
                    color = Nf.Text,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (main.topOneCaption.isNotEmpty()) {
                    Text(
                        main.topOneCaption,
                        style = Type.Caption,
                        color = Nf.TextDim,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp, start = 8.dp, end = 8.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        WrappedReveal(active, 230) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Nf.Surface.copy(alpha = 0.90f))
                    .border(1.dp, Nf.Line, RoundedCornerShape(20.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                top.take(5).forEachIndexed { idx, item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .pressable(0.98f, enabled = !report.isDemo) { onOpenAnime(item.toStub()) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "#${idx + 1}",
                            style = Type.Label,
                            color = if (idx == 0) posterAccent else Nf.TextMute,
                            modifier = Modifier.width(28.dp),
                        )
                        PosterImage(item.posterUrl, Modifier.width(30.dp).aspectRatio(0.7f).clip(RoundedCornerShape(7.dp)))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            item.title,
                            style = Type.Label,
                            color = Nf.Text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        item.score?.let { sc ->
                            Text("★\u00A0$sc", style = Type.Caption, color = Nf.Amber, maxLines = 1, softWrap = false)
                        } ?: Text("${item.watched}\u00A0эп.", style = Type.Caption, color = Nf.TextMute, maxLines = 1, softWrap = false)
                        if (!report.isDemo) {
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Rounded.ChevronRight, null, tint = Nf.TextMute, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TasteAndWorldSlide(report: WrappedReport, active: Boolean) {
    val barProgress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(680, easing = NfMotion.EaseEmphasized),
        label = "genre-bars",
    )
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        WrappedReveal(active, 0) { SlideOverline("ВКУС И СПОР С МИРОМ") }
        Spacer(Modifier.height(14.dp))
        WrappedReveal(active, 80) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Nf.Violet.copy(alpha = 0.20f), Nf.AccentEnd.copy(alpha = 0.10f), Nf.Surface)))
                    .border(1.dp, Nf.Violet.copy(alpha = 0.36f), RoundedCornerShape(24.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(report.archetype.badge, style = Type.Overline, color = Nf.Violet)
                Spacer(Modifier.height(6.dp))
                Text(report.archetype.title, style = Type.Display.copy(fontSize = 21.sp, lineBreak = LineBreak.Heading), color = Nf.Text, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text(report.archetype.tagline, style = Type.Caption.copy(lineBreak = LineBreak.Paragraph), color = Nf.TextDim, textAlign = TextAlign.Center)
            }
        }

        if (report.topGenres.isNotEmpty()) {
            val maxCount = report.topGenres.maxOf { it.count }.coerceAtLeast(1)
            Spacer(Modifier.height(12.dp))
            WrappedReveal(active, 160) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Nf.Surface)
                        .border(1.dp, Nf.Line, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Text(report.genreInsight, style = Type.Label, color = Nf.Text)
                    report.topGenres.forEachIndexed { idx, genre ->
                        val tint = if (idx == 0) Nf.Violet else if (idx == 1) Nf.AccentEnd else Nf.TextDim
                        val rel = (genre.count.toFloat() / maxCount).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(genre.name, style = Type.Caption, color = Nf.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${(genre.share * 100).roundToInt()}% · ${genre.count}", style = Type.Caption, color = tint)
                            }
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Nf.Ink)) {
                                Box(
                                    Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth((rel * barProgress).coerceIn(0f, 1f))
                                        .clip(CircleShape)
                                        .background(tint),
                                )
                            }
                        }
                    }
                    report.genreContrast?.let { contrast ->
                        Text(contrast, style = Type.Caption, color = Nf.Amber, modifier = Modifier.padding(top = 2.dp))
                    }
                    report.topGenrePair?.let { pair ->
                        Text(pair, style = Type.Caption, color = Nf.TextMute)
                    }
                }
            }
        }

        if (report.topOrigins.isNotEmpty() || report.topFranchise != null) {
            Spacer(Modifier.height(12.dp))
            WrappedReveal(active, 210) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    report.topFranchise?.let { fr ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(Nf.Surface)
                                .border(1.dp, Nf.Violet.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Nf.Violet.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = Nf.Violet, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (report.scope == WrappedScope.Year2026) "ГЛАВНАЯ ВСЕЛЕННАЯ ГОДА" else "ГЛАВНАЯ ВСЕЛЕННАЯ",
                                    style = Type.Overline.copy(fontSize = 9.5.sp),
                                    color = Nf.Violet,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(fr.name, style = Type.Label, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(fr.caption, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                    }
                    if (report.topOrigins.isNotEmpty()) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(Nf.Surface)
                                .border(1.dp, Nf.Line, RoundedCornerShape(20.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(report.originInsight ?: "Первоисточники", style = Type.Label, color = Nf.Text)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                report.topOrigins.forEachIndexed { idx, o ->
                                    val c = if (idx == 0) Nf.Violet else Nf.TextDim
                                    Text(
                                        "${o.label} · ${(o.share * 100).roundToInt()}%",
                                        style = Type.Caption,
                                        color = c,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Nf.Ink.copy(alpha = 0.7f))
                                            .border(1.dp, if (idx == 0) Nf.Violet.copy(alpha = 0.35f) else Nf.Line, CircleShape)
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        report.worldComparison?.let { wc ->
            Spacer(Modifier.height(12.dp))
            WrappedReveal(active, 240) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Nf.Surface)
                        .border(1.dp, Nf.Line, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Star, null, tint = Nf.Amber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(wc.verdictTitle, style = Type.Title.copy(fontSize = 15.5.sp), color = Nf.Text)
                    }
                    Text(wc.verdictSubtitle, style = Type.Caption, color = Nf.TextDim)
                    Text(wc.tensCaption, style = Type.Caption, color = Nf.Amber)
                    wc.hiddenGem?.let { OpinionHighlightCard(it, Nf.Violet) }
                    wc.unpopularDrop?.let { OpinionHighlightCard(it, Nf.Red) }
                }
            }
        }

        report.favoriteComment?.let { comment ->
            Spacer(Modifier.height(12.dp))
            WrappedReveal(active, 280) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Nf.Surface)
                        .border(1.dp, Nf.Line, RoundedCornerShape(20.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(Icons.Rounded.FormatQuote, null, tint = Nf.Violet, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Твоя заметка к «${comment.title}»",
                            style = Type.Caption,
                            color = Nf.TextMute,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(comment.text, style = Type.Caption, color = Nf.Text, modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun OpinionHighlightCard(item: WrappedOpinion, tint: Color) {
    val wFmt = remember(item.worldScore) { String.format(Locale.forLanguageTag("ru"), "%.1f", item.worldScore) }
    Row(
        Modifier
            .padding(top = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Nf.Ink.copy(alpha = 0.65f))
            .border(1.dp, Nf.Line, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Diamond, null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.title,
                    style = Type.Label,
                    color = Nf.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "★\u00A0${item.userScore} · мир\u00A0$wFmt",
                    style = Type.Caption.copy(fontSize = 10.5.sp),
                    color = tint,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tint.copy(alpha = 0.14f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
            Text(item.caption, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 3.dp))
        }
    }
}

@Composable
private fun EraAndPaceSlide(report: WrappedReport, active: Boolean) {
    val eraColor = Color(0xFF63B3FF)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        WrappedReveal(active, 0) { SlideOverline("ЭПОХА И ТЕМП", eraColor) }
        Spacer(Modifier.height(16.dp))

        report.eraStats?.let { era ->
            WrappedReveal(active, 90) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Nf.Surface)
                        .border(1.dp, eraColor.copy(alpha = 0.30f), RoundedCornerShape(24.dp))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("СРЕДНИЙ ГОД РЕЛИЗОВ", style = Type.Overline, color = Nf.TextMute)
                    Spacer(Modifier.height(6.dp))
                    Text("${era.meanYear}", style = Type.Hero.copy(fontSize = 44.sp, fontFeatureSettings = "tnum"), color = Nf.Text)
                    Text(era.eraTitle, style = Type.Title, color = eraColor)
                    Spacer(Modifier.height(6.dp))
                    Text(era.eraCaption, style = Type.Caption, color = Nf.TextDim, textAlign = TextAlign.Center)
                    if (era.maxYear > era.minYear) {
                        Spacer(Modifier.height(14.dp))
                        val span = (era.maxYear - era.minYear).coerceAtLeast(1)
                        val targetDot = ((era.meanYear - era.minYear).toFloat() / span).coerceIn(0.06f, 0.94f)
                        val dotAnim by animateFloatAsState(
                            targetValue = if (active) targetDot else 0.06f,
                            animationSpec = tween(700, easing = NfMotion.EaseEmphasized),
                            label = "era-dot",
                        )
                        val lineCol = Nf.Line
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Nf.Ink.copy(alpha = 0.60f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${era.minYear}", style = Type.Caption, color = Nf.TextMute)
                                Spacer(Modifier.weight(1f))
                                era.oldestTitle?.let { old ->
                                    Text("от «$old»", style = Type.Caption, color = Nf.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
                                    Spacer(Modifier.weight(1f))
                                }
                                Text("${era.maxYear}", style = Type.Caption, color = Nf.Text)
                            }
                            Spacer(Modifier.height(7.dp))
                            Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                                val cy = size.height * 0.5f
                                val pad = 5.dp.toPx()
                                val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                                drawLine(
                                    color = lineCol,
                                    start = Offset(pad, cy),
                                    end = Offset(pad + usable, cy),
                                    strokeWidth = 3.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                                drawLine(
                                    brush = Brush.horizontalGradient(listOf(eraColor.copy(alpha = 0.35f), eraColor)),
                                    start = Offset(pad, cy),
                                    end = Offset(pad + usable * dotAnim, cy),
                                    strokeWidth = 3.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                                drawCircle(
                                    color = eraColor,
                                    radius = 5.dp.toPx(),
                                    center = Offset(pad + usable * dotAnim, cy),
                                )
                            }
                        }
                    }
                    era.bestSeason2026?.let { best ->
                        Spacer(Modifier.height(12.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Nf.Ink.copy(alpha = 0.65f))
                                .border(1.dp, Nf.Line, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, null, tint = Nf.Violet, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(best.caption, style = Type.Caption, color = Nf.Text)
                        }
                    }
                }
            }
        }

        report.paceStats?.let { pace ->
            Spacer(Modifier.height(12.dp))
            WrappedReveal(active, 190) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    pace.fastestBinge?.let { fast ->
                        PaceCard(
                            icon = Icons.Rounded.Bolt,
                            tint = Nf.Amber,
                            badge = fast.badge,
                            item = fast,
                        )
                    }
                    pace.longestJourney?.let { slow ->
                        PaceCard(
                            icon = Icons.Rounded.HourglassBottom,
                            tint = Nf.Mint,
                            badge = slow.badge,
                            item = slow,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaceCard(
    icon: ImageVector,
    tint: Color,
    badge: String,
    item: WrappedPaceItem,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Nf.Surface)
            .border(1.dp, Nf.Line, RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!item.posterUrl.isNullOrBlank()) {
            PosterImage(
                item.posterUrl,
                Modifier
                    .width(38.dp)
                    .aspectRatio(0.7f)
                    .clip(RoundedCornerShape(9.dp))
                    .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(9.dp)),
            )
        } else {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(12.dp))
                Text(badge, style = Type.Overline.copy(fontSize = 9.5.sp), color = tint)
            }
            Text(item.title, style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.caption, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun RhythmAndMonthlySlide(report: WrappedReport, active: Boolean) {
    val haptics = rememberNfHaptics()
    val barProgress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(720, easing = NfMotion.EaseEmphasized),
        label = "monthly-bars",
    )
    val studioIcon = when (report.favoriteStudioKind) {
        WrappedStudioKind.Subtitles -> Icons.Rounded.ClosedCaption
        WrappedStudioKind.Raw -> Icons.Rounded.Translate
        WrappedStudioKind.Voice -> Icons.Rounded.Mic
    }
    val timeIcon = when {
        report.peakTimeOfDay?.title?.contains("Утрен", ignoreCase = true) == true ||
            report.peakTimeOfDay?.title?.contains("Днев", ignoreCase = true) == true -> Icons.Rounded.LightMode
        else -> Icons.Rounded.NightlightRound
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        WrappedReveal(active, 0) { SlideOverline(report.rhythmOverline, Nf.Mint) }
        Spacer(Modifier.height(14.dp))

        WrappedReveal(active, 80) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RhythmInsightRow(
                    icon = studioIcon,
                    tint = Nf.Violet,
                    overline = report.favoriteStudioHeader,
                    title = report.favoriteStudio ?: report.preferredFormatLabel,
                    caption = report.studioCaption,
                )
                report.topAnimationStudio?.let { animStudio ->
                    RhythmInsightRow(
                        icon = Icons.Rounded.AutoAwesome,
                        tint = Nf.Amber,
                        overline = "Любимая аниме-студия",
                        title = animStudio.name,
                        caption = animStudio.caption,
                    )
                }
                report.peakDayOfWeek?.let { day ->
                    RhythmInsightRow(
                        icon = Icons.Rounded.CalendarMonth,
                        tint = Nf.Mint,
                        overline = "Главный день недели",
                        title = day.dayLabel,
                        caption = day.caption,
                    )
                }
                report.peakTimeOfDay?.let { peak ->
                    RhythmInsightRow(
                        icon = timeIcon,
                        tint = Color(0xFF63B3FF),
                        overline = "Любимое время суток",
                        title = peak.title,
                        caption = peak.subtitle,
                    )
                }
            }
        }

        if (report.hasMonthlyChart) {
            val maxMonth = (report.monthlyCounts.maxOrNull() ?: 1).coerceAtLeast(1)
            val peakIndex = report.monthlyCounts.indices.maxByOrNull { report.monthlyCounts[it] } ?: 0
            var selectedMonth by remember(report.monthlyCounts) { mutableIntStateOf(peakIndex) }
            val selValue = report.monthlyCounts.getOrElse(selectedMonth) { 0 }
            val selTitle = PEAK_MONTH_NAMES.getOrElse(selectedMonth) { "Декабрь" }.uppercase()
            val headerPrefix = if (selectedMonth == peakIndex) "ПИК: $selTitle" else selTitle

            Spacer(Modifier.height(12.dp))
            WrappedReveal(active, 180) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Nf.Surface)
                        .border(1.dp, Nf.Line, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(headerPrefix, style = Type.Overline, color = Nf.Mint, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(
                            "$selValue\u00A0${pluralRu(selValue, "тайтл", "тайтла", "тайтлов")}",
                            style = Type.Caption,
                            color = Nf.TextDim,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Text(report.monthlyCaption, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 3.dp, bottom = 10.dp))

                    // Uniform top value slot (16.dp) + uniform bar track (76.dp) across all 12 columns prevents peak inversion.
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        report.monthlyCounts.forEachIndexed { idx, value ->
                            val frac = if (value == 0) 0f else (value.toFloat() / maxMonth).coerceIn(0.10f, 1f)
                            val isSelected = idx == selectedMonth
                            val isPeak = idx == peakIndex && value > 0
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(remember { MutableInteractionSource() }, indication = null) {
                                        selectedMonth = idx
                                        haptics.tick()
                                    }
                                    .padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(Modifier.height(16.dp), contentAlignment = Alignment.BottomCenter) {
                                    if (isSelected && value > 0) {
                                        Text(
                                            "$value",
                                            style = Type.Caption.copy(fontSize = 9.5.sp),
                                            color = if (isPeak) Nf.Mint else Nf.Violet,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Box(Modifier.fillMaxWidth().height(76.dp), contentAlignment = Alignment.BottomCenter) {
                                    if (value > 0) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth(0.76f)
                                                .fillMaxHeight((frac * barProgress).coerceIn(0f, 1f))
                                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                                .background(
                                                    if (isSelected || isPeak) {
                                                        Brush.verticalGradient(listOf(Nf.Mint, Nf.Violet.copy(alpha = 0.85f)))
                                                    } else {
                                                        Brush.verticalGradient(listOf(Nf.Violet.copy(alpha = 0.55f), Nf.Violet.copy(alpha = 0.28f)))
                                                    }
                                                ),
                                        )
                                    } else {
                                        Box(Modifier.fillMaxWidth(0.76f).height(3.dp).clip(CircleShape).background(Nf.Line))
                                    }
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    MONTHS_RU[idx],
                                    style = Type.Caption.copy(fontSize = 10.sp),
                                    color = if (isSelected) Nf.Text else Nf.TextMute,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RhythmInsightRow(
    icon: ImageVector,
    tint: Color,
    overline: String,
    title: String,
    caption: String,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Nf.Surface)
            .border(1.dp, tint.copy(alpha = 0.24f), RoundedCornerShape(20.dp))
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(overline, style = Type.Caption, color = Nf.TextMute, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(title, style = Type.Title.copy(fontSize = 16.5.sp), color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(caption, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun LoyaltyAnd2027Slide(
    report: WrappedReport,
    active: Boolean,
    onOpenAnime: (AnimeStub) -> Unit,
) {
    val loyalty = report.loyaltyStats ?: return
    val nextYear = report.targetYear + 1
    val haptics = rememberNfHaptics()
    var pickIdx by remember(loyalty.plannedCandidates) { mutableIntStateOf(0) }
    val shuffleScale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val loyaltyBar by animateFloatAsState(
        targetValue = if (active) ((loyalty.loyaltyPercent ?: 0) / 100f).coerceIn(0f, 1f) else 0f,
        animationSpec = tween(720, easing = NfMotion.EaseEmphasized),
        label = "loyalty-bar",
    )

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        WrappedReveal(active, 0) { SlideOverline("ИТОГ ХАРАКТЕРА И $nextYear", Nf.Mint) }
        Spacer(Modifier.height(14.dp))

        WrappedReveal(active, 80) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Nf.Surface)
                    .border(1.dp, Nf.Mint.copy(alpha = 0.30f), RoundedCornerShape(22.dp))
                    .padding(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Verified, null, tint = Nf.Mint, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        loyalty.loyaltyPercent?.let { "Верность финалам · $it%" } ?: loyalty.loyaltyTitle,
                        style = Type.Title,
                        color = Nf.Text,
                    )
                }
                if (loyalty.loyaltyPercent != null) {
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(Nf.Ink)) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(loyaltyBar.coerceAtLeast(0.06f))
                                .clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(Nf.Mint, Nf.Violet))),
                        )
                    }
                }
                Text(loyalty.loyaltyCaption, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(8.dp))
                Text(loyalty.plannedCaption, style = Type.Caption, color = Nf.Violet)
                if (report.ongoingCarryOverCount > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Встречаешь $nextYear с ${report.ongoingCarryOverCount} ${pluralRu(report.ongoingCarryOverCount, "онгоингом", "онгоингами", "онгоингами")}",
                        style = Type.Caption,
                        color = Nf.Mint,
                    )
                }
            }
        }

        if (loyalty.plannedCandidates.isNotEmpty()) {
            val picked = loyalty.plannedCandidates[pickIdx % loyalty.plannedCandidates.size]
            Spacer(Modifier.height(14.dp))
            WrappedReveal(active, 170) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = shuffleScale.value
                            scaleY = shuffleScale.value
                        }
                        .clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(listOf(Nf.Violet.copy(alpha = 0.16f), Nf.Surface)))
                        .border(1.dp, Nf.Violet.copy(alpha = 0.34f), RoundedCornerShape(24.dp))
                        .padding(16.dp),
                ) {
                    Text("С\u00A0ЧЕГО НАЧАТЬ $nextYear\u00A0ГОД?", style = Type.Overline, color = Nf.Amber)
                    Spacer(Modifier.height(10.dp))
                    AnimatedContent(
                        targetState = picked,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                        label = "pick-next-year",
                    ) { item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PosterImage(
                                item.posterUrl,
                                Modifier.width(66.dp).aspectRatio(0.7f).clip(RoundedCornerShape(12.dp)),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.title, style = Type.Title, color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                val sub = buildList {
                                    if (item.year > 0) add("${item.year}")
                                    item.malScore?.let { add("★ ${String.format(Locale.forLanguageTag("ru"), "%.1f", it)}") }
                                    if (item.type?.equals("movie", ignoreCase = true) == true) {
                                        add("Фильм")
                                    } else if (item.watched > 0) {
                                        add("${item.watched} эп.")
                                    }
                                }.joinToString(" · ")
                                if (sub.isNotEmpty()) {
                                    Text(sub, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 4.dp))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (loyalty.plannedCandidates.size > 1) {
                            Row(
                                Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .background(Nf.Ink.copy(alpha = 0.65f))
                                    .border(1.dp, Nf.Line, CircleShape)
                                    .pressable(0.95f) {
                                        haptics.tick()
                                        pickIdx = (pickIdx + 1) % loyalty.plannedCandidates.size
                                        scope.launch {
                                            shuffleScale.snapTo(0.96f)
                                            shuffleScale.animateTo(1f, NfMotion.SpringSnappy)
                                        }
                                    },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Shuffle, null, tint = Nf.TextDim, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Другой", style = Type.Label, color = Nf.Text, maxLines = 1, softWrap = false)
                            }
                        }
                        if (!report.isDemo) {
                            Row(
                                Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .background(Brush.horizontalGradient(listOf(Nf.Violet, Nf.AccentEnd)))
                                    .pressable(0.95f) {
                                        haptics.confirm()
                                        onOpenAnime(picked.toStub())
                                    },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Открыть", style = Type.Label, color = Nf.Ink, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareCardSlide(
    report: WrappedReport,
    theme: WrappedCardTheme,
    format: WrappedCardFormat,
    sharing: Boolean,
    saving: Boolean,
    onSelectTheme: (WrappedCardTheme) -> Unit,
    onSelectFormat: (WrappedCardFormat) -> Unit,
    onShare: () -> Unit,
    onSaveGallery: () -> Unit,
    onClose: () -> Unit,
) {
    val haptics = rememberNfHaptics()
    val (watchValue, _) = formatWatchTime(report.estimatedMinutes)
    val scoreValue = report.meanScore?.let {
        String.format(Locale.forLanguageTag("ru"), "%.2f", it).trimEnd('0').trimEnd(',', '.')
    } ?: "—"

    val cardAccent = theme.fixedAccent?.let(::Color) ?: Nf.Violet
    val cardAccentEnd = theme.fixedAccentEnd?.let(::Color) ?: Nf.AccentEnd
    val cardBg = if (theme.pureBlack) Color.Black else Color(theme.bgBottom)

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SlideOverline("ОТКРЫТКА ИТОГОВ", cardAccent)
        Spacer(Modifier.height(10.dp))

        // Theme selector pills
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WrappedCardTheme.entries.forEach { t ->
                val sel = t == theme
                val chipCol = t.fixedAccent?.let(::Color) ?: Nf.Violet
                Text(
                    t.title,
                    style = Type.Caption,
                    color = if (sel) Nf.Ink else Nf.TextDim,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (sel) chipCol else Nf.Surface)
                        .border(1.dp, if (sel) chipCol else Nf.Line, CircleShape)
                        .pressable(0.95f) { haptics.tick(); onSelectTheme(t) }
                        .padding(horizontal = 4.dp, vertical = 7.dp),
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        // Format selector pills
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WrappedCardFormat.entries.forEach { f ->
                val sel = f == format
                Text(
                    f.label.replace(' ', '\u00A0'),
                    style = Type.Caption,
                    color = if (sel) Nf.Text else Nf.TextMute,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (sel) Nf.SurfaceHi else Nf.Ink.copy(alpha = 0.5f))
                        .border(1.dp, if (sel) cardAccent.copy(alpha = 0.6f) else Nf.Line, CircleShape)
                        .pressable(0.95f) { haptics.tick(); onSelectFormat(f) }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        // Live miniature preview matching selected theme & 2x2 PNG layout
        Column(
            Modifier
                .fillMaxWidth(if (format == WrappedCardFormat.Story9x16) 0.84f else 1f)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    if (theme.pureBlack) Brush.verticalGradient(listOf(Color.Black, Color.Black))
                    else Brush.linearGradient(listOf(cardAccent.copy(alpha = 0.22f), cardBg, cardAccentEnd.copy(alpha = 0.14f)))
                )
                .border(1.dp, cardAccent.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!report.avatarUrl.isNullOrBlank()) {
                    PosterImage(report.avatarUrl, Modifier.size(38.dp).clip(CircleShape))
                } else {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(Nf.SurfaceHi), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Person, null, tint = Nf.TextDim, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(report.profileName, style = Type.Title.copy(fontSize = 14.5.sp), color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(report.archetype.title, style = Type.Caption, color = cardAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    if (report.scope == WrappedScope.Year2026) "${report.targetYear}" else "ИТОГИ",
                    style = Type.Overline,
                    color = Nf.TextDim,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniCardKpi("${report.episodesCount}", "серий", Modifier.weight(1f))
                MiniCardKpi(watchValue, "времени", Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniCardKpi(scoreValue, "средняя", Modifier.weight(1f))
                MiniCardKpi("${report.completedCount}", "завершено", Modifier.weight(1f))
            }
            if (report.topTitles.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    report.topTitles.take(3).forEach { title ->
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(0.75f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Nf.SurfaceHi),
                        ) {
                            PosterImage(title.posterUrl, Modifier.fillMaxSize())
                        }
                    }
                }
            }
            if (format == WrappedCardFormat.Story9x16) {
                val highlight = report.worldComparison?.hiddenGem?.caption
                    ?: report.topAnimationStudio?.let { "${it.name} · ${it.caption}" }
                    ?: report.worldComparison?.unpopularDrop?.caption
                    ?: report.eraStats?.eraCaption
                    ?: report.scaleComparison
                Spacer(Modifier.height(8.dp))
                Text(
                    highlight,
                    style = Type.Caption.copy(fontSize = 10.5.sp),
                    color = Nf.TextDim,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier
                    .weight(1.12f)
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(cardAccent, cardAccentEnd)))
                    .pressable(0.96f, enabled = !sharing && !saving, onClick = onShare)
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (sharing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Nf.Ink, strokeWidth = 2.2.dp)
                } else {
                    Icon(Icons.Rounded.Share, null, tint = Nf.Ink, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Поделиться",
                        style = Type.Label,
                        color = Nf.Ink,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Row(
                    Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(CircleShape)
                        .background(Nf.Surface)
                        .border(1.dp, Nf.Line, CircleShape)
                        .pressable(0.96f, enabled = !sharing && !saving, onClick = onSaveGallery)
                        .padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (saving) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = cardAccent, strokeWidth = 2.2.dp)
                    } else {
                        Icon(Icons.Rounded.SaveAlt, null, tint = Nf.Text, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "В\u00A0галерею",
                            style = Type.Label,
                            color = Nf.Text,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(CircleShape)
                .pressable(0.96f, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Text("Закрыть", style = Type.Label, color = Nf.TextMute)
        }
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Nf.Surface)
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
            .padding(14.dp),
    ) {
        Text(label, style = Type.Overline.copy(fontSize = 9.5.sp), color = Nf.TextMute)
        Spacer(Modifier.height(6.dp))
        Text(
            value,
            style = Type.Display.copy(fontSize = if (value.length > 9) 17.sp else 21.sp),
            color = Nf.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(sub, style = Type.Caption, color = Nf.TextDim, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun MiniCardKpi(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Nf.Ink.copy(alpha = 0.62f))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = Type.Title.copy(fontSize = 14.5.sp), color = Nf.Text, maxLines = 1)
        Text(label, style = Type.Caption.copy(fontSize = 10.sp), color = Nf.TextMute, maxLines = 1)
    }
}

@Composable
private fun PreparingWrappedView(
    progress: WrappedLoadProgress,
    targetYear: Int,
    listsTimedOut: Boolean,
    canSkip: Boolean,
    onRetry: () -> Unit,
    onSkip: () -> Unit,
    onOpenDemo: () -> Unit,
    onClose: () -> Unit,
) {
    val accent = Nf.Violet
    val accentEnd = Nf.AccentEnd
    val inf = rememberInfiniteTransition(label = "prep-spin")
    val spin by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "prep-rot",
    )
    val pulse by inf.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(1400, easing = NfMotion.EaseEmphasized), RepeatMode.Reverse),
        label = "prep-pulse",
    )
    val smoothFrac by animateFloatAsState(
        targetValue = progress.fraction.coerceIn(0.08f, 1f),
        animationSpec = tween(380, easing = NfMotion.EaseEmphasized),
        label = "prep-bar",
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(Nf.Ink)
            .drawBehind {
                val cA = Offset(size.width * 0.28f, size.height * 0.34f)
                val rA = size.maxDimension * 0.65f
                drawCircle(
                    Brush.radialGradient(listOf(accent.copy(alpha = 0.24f), Color.Transparent), cA, rA),
                    radius = rA,
                    center = cA,
                )
                val cB = Offset(size.width * 0.76f, size.height * 0.68f)
                val rB = size.maxDimension * 0.58f
                drawCircle(
                    Brush.radialGradient(listOf(accentEnd.copy(alpha = 0.16f), Color.Transparent), cB, rB),
                    radius = rB,
                    center = cB,
                )
            },
    ) {
        SnowfallOverlay(
            modifier = Modifier.fillMaxSize(),
            count = 16,
            maxAlpha = 0.30f,
            fadeOutBottom = true,
        )

        Box(
            Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(18.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(Nf.Surface.copy(alpha = 0.85f))
                .border(1.dp, Nf.Line, CircleShape)
                .pressable(0.9f, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Close, "Закрыть", tint = Nf.Text, modifier = Modifier.size(18.dp))
        }

        Column(
            Modifier
                .align(Alignment.Center)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(92.dp)
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                    }
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.24f), accentEnd.copy(alpha = 0.16f))))
                    .border(1.5.dp, Brush.linearGradient(listOf(accent.copy(alpha = 0.6f), accentEnd.copy(alpha = 0.5f))), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.AcUnit,
                    null,
                    tint = accent,
                    modifier = Modifier
                        .size(38.dp)
                        .graphicsLayer { rotationZ = spin },
                )
            }

            Spacer(Modifier.height(22.dp))
            Text(
                if (listsTimedOut) "Не\u00A0удалось загрузить списки" else "Готовим твои итоги\u00A0$targetYear",
                style = Type.Display.copy(fontSize = 23.sp, lineBreak = LineBreak.Heading),
                color = Nf.Text,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            AnimatedContent(
                targetState = if (listsTimedOut) "Проверь интернет или\u00A0зеркало Anime\u00A0365" else progress.stage,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                label = "prep-stage",
            ) { st ->
                Text(
                    st,
                    style = Type.Body.copy(lineBreak = LineBreak.Paragraph),
                    color = Nf.TextDim,
                    textAlign = TextAlign.Center,
                )
            }

            if (listsTimedOut) {
                Spacer(Modifier.height(22.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(accent, accentEnd)))
                        .pressable(0.96f, onClick = onRetry)
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Повторить", style = Type.Label, color = Nf.Ink, maxLines = 1)
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(Nf.Surface)
                        .border(1.dp, Nf.Line, CircleShape)
                        .pressable(0.96f, onClick = onOpenDemo),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Посмотреть демо", style = Type.Label, color = Nf.Text, maxLines = 1)
                }
            } else {
                Spacer(Modifier.height(22.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(Nf.Surface),
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(smoothFrac)
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(accent, accentEnd))),
                    )
                }
                if (progress.total > 0) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Обработано ${progress.checked}\u00A0из\u00A0${progress.total}",
                        style = Type.Caption,
                        color = Nf.TextMute,
                    )
                }
                AnimatedVisibility(visible = canSkip, enter = fadeIn(tween(220)), exit = fadeOut(tween(150))) {
                    Box(
                        Modifier
                            .padding(top = 18.dp)
                            .clip(CircleShape)
                            .background(Nf.Surface.copy(alpha = 0.85f))
                            .border(1.dp, Nf.Line, CircleShape)
                            .pressable(0.95f, onClick = onSkip)
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    ) {
                        Text("Пропустить и\u00A0открыть сразу", style = Type.Caption, color = Nf.TextDim, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyWrappedView(
    targetYear: Int,
    onOpenDemo: () -> Unit,
    onClose: () -> Unit,
) {
    val accent = Nf.Violet
    val accentEnd = Nf.AccentEnd
    Box(
        Modifier
            .fillMaxSize()
            .background(Nf.Ink)
            .drawBehind {
                val cA = Offset(size.width * 0.25f, size.height * 0.30f)
                val rA = size.maxDimension * 0.65f
                drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.22f), Color.Transparent), cA, rA), radius = rA, center = cA)
            },
    ) {
        SnowfallOverlay(modifier = Modifier.fillMaxSize(), count = 14, maxAlpha = 0.26f, fadeOutBottom = true)
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(18.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(Nf.Surface.copy(alpha = 0.85f))
                .border(1.dp, Nf.Line, CircleShape)
                .pressable(0.9f, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Close, "Закрыть", tint = Nf.Text, modifier = Modifier.size(18.dp))
        }
        Column(
            Modifier
                .align(Alignment.Center)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SlideOverline("ИТОГИ\u00A0$targetYear · ANIME\u00A0365")
            Spacer(Modifier.height(20.dp))
            Text(
                "Твоя история только начинается",
                style = Type.Display.copy(fontSize = 24.sp, lineBreak = LineBreak.Heading),
                color = Nf.Text,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "В\u00A0твоих списках пока нет просмотренных серий — начни первый тайтл, и\u00A0здесь появятся персональные итоги.",
                style = Type.Body.copy(lineBreak = LineBreak.Paragraph),
                color = Nf.TextDim,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(accent, accentEnd)))
                    .pressable(0.96f, onClick = onOpenDemo)
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = Nf.Ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Посмотреть демо", style = Type.Label, color = Nf.Ink, maxLines = 1)
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(Nf.Surface)
                    .border(1.dp, Nf.Line, CircleShape)
                    .pressable(0.96f, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Text("Закрыть", style = Type.Label, color = Nf.TextDim, maxLines = 1)
            }
        }
    }
}
