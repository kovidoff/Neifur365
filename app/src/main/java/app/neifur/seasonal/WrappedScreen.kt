@file:OptIn(ExperimentalLayoutApi::class)

package app.neifur.seasonal

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.absoluteValue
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

    val account by container.account.state.collectAsStateWithLifecycle()
    val lists by container.lists.state.collectAsStateWithLifecycle()
    val history by container.historyState.collectAsStateWithLifecycle()
    val studios by container.prefs.favouriteStudios.collectAsStateWithLifecycle(initialValue = emptyList())
    val picks by container.picksState.collectAsStateWithLifecycle()
    val preferredKind by container.preferredKindState.collectAsStateWithLifecycle()

    var scopeChoice by remember { mutableStateOf(WrappedScopeChoice.Auto) }
    val profile = (account as? AccountState.SignedIn)?.profile

    val report = remember(demoMode, profile, lists.titles, history, studios, picks, preferredKind, scopeChoice) {
        if (demoMode || profile == null || lists.titles.isEmpty()) {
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
                scopeChoice = scopeChoice,
            )
        }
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
            if (report.quizOptions.size == 3) add(WrappedSlide.Quiz)
            if (report.topTitles.isNotEmpty()) add(WrappedSlide.TopTitles)
            add(WrappedSlide.TasteAndWorld)
            if (report.eraStats != null || report.paceStats != null) add(WrappedSlide.EraAndPace)
            if (report.favoriteStudio != null || report.peakTimeOfDay != null || report.peakDayOfWeek != null || report.hasMonthlyChart) {
                add(WrappedSlide.RhythmAndMonthly)
            }
            if (report.loyaltyStats != null) add(WrappedSlide.LoyaltyAnd2027)
            add(WrappedSlide.ShareCard)
        }
    }

    val pager = rememberPagerState(pageCount = { slides.size })
    var paused by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var quizPickedId by remember(report.scope, report.isDemo) { mutableStateOf<Long?>(null) }
    var pickedCardTheme by remember { mutableStateOf(WrappedCardTheme.Aurora) }
    var pickedCardFormat by remember { mutableStateOf(WrappedCardFormat.Feed4x5) }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(3200)
            notice = null
        }
    }

    val currentSlide = slides.getOrElse(pager.currentPage) { WrappedSlide.Intro }
    val isInteractiveSlide = currentSlide == WrappedSlide.Quiz ||
        currentSlide == WrappedSlide.LoyaltyAnd2027 ||
        currentSlide == WrappedSlide.ShareCard

    val storyProgress = remember { Animatable(0f) }
    LaunchedEffect(pager.currentPage, slides.size, isInteractiveSlide) {
        storyProgress.snapTo(0f)
        val isLast = pager.currentPage >= slides.lastIndex
        if (isLast || isInteractiveSlide) {
            storyProgress.snapTo(1f)
            return@LaunchedEffect
        }
        val durationMs = 7000L
        var elapsed = 0L
        var lastTime = System.nanoTime()
        while (isActive && elapsed < durationMs) {
            delay(16)
            val now = System.nanoTime()
            if (!paused && !sharing && !saving) {
                elapsed += (now - lastTime) / 1_000_000L
                storyProgress.snapTo((elapsed.toFloat() / durationMs).coerceIn(0f, 1f))
            }
            lastTime = now
        }
        if (elapsed >= durationMs && pager.currentPage < slides.lastIndex) {
            pager.animateScrollToPage(pager.currentPage + 1)
        }
    }

    BackHandler(onBack = onClose)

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

    Box(
        Modifier
            .fillMaxSize()
            .background(Nf.Ink)
            .drawBehind {
                val p = pager.currentPage.toFloat() / (slides.size - 1).coerceAtLeast(1)
                drawCircle(
                    Brush.radialGradient(
                        listOf(glowA.copy(alpha = 0.28f), Color.Transparent),
                        Offset(size.width * (0.2f + 0.6f * p), size.height * 0.22f),
                        size.maxDimension * 0.74f,
                    ),
                    radius = size.maxDimension * 0.74f,
                    center = Offset(size.width * (0.2f + 0.6f * p), size.height * 0.22f),
                )
                drawCircle(
                    Brush.radialGradient(
                        listOf(glowB.copy(alpha = 0.16f), Color.Transparent),
                        Offset(size.width * (0.85f - 0.6f * p), size.height * 0.75f),
                        size.maxDimension * 0.68f,
                    ),
                    radius = size.maxDimension * 0.68f,
                    center = Offset(size.width * (0.85f - 0.6f * p), size.height * 0.75f),
                )
            }
            .systemBarsPadding(),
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
            count = 20,
            maxAlpha = 0.42f,
            fadeOutBottom = true,
        )

        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (!isInteractiveSlide) {
                        Modifier.pointerInput(slides.size) {
                            detectTapGestures(
                                onPress = {
                                    paused = true
                                    tryAwaitRelease()
                                    paused = false
                                },
                                onTap = { offset ->
                                    if (offset.x < size.width * 0.30f) {
                                        if (pager.currentPage > 0) {
                                            haptics.tick()
                                            scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
                                        }
                                    } else {
                                        if (pager.currentPage < slides.lastIndex) {
                                            haptics.tick()
                                            scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                                        }
                                    }
                                },
                            )
                        }
                    } else Modifier
                ),
        ) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
            ) { pageIndex ->
                val active = pager.currentPage == pageIndex
                val pageOffset = ((pager.currentPage - pageIndex) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = 1f - pageOffset * 0.35f
                            val sc = 1f - pageOffset * 0.04f
                            scaleX = sc
                            scaleY = sc
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxSize()
                            .padding(top = 64.dp, bottom = 24.dp, start = 20.dp, end = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        when (slides[pageIndex]) {
                            WrappedSlide.Intro -> IntroSlide(
                                report = report,
                                active = active,
                                onSelectScope = { ch ->
                                    if (scopeChoice != ch) {
                                        haptics.tick()
                                        scopeChoice = ch
                                    }
                                },
                            )
                            WrappedSlide.Scale -> ScaleSlide(report, active)
                            WrappedSlide.Quiz -> QuizSlide(
                                report = report,
                                active = active,
                                pickedId = quizPickedId,
                                onPick = { picked ->
                                    if (quizPickedId == null) {
                                        quizPickedId = picked.id
                                        val right = picked.id == report.topTitles.firstOrNull()?.id
                                        if (right) haptics.confirm() else haptics.tick()
                                    }
                                },
                                onNext = {
                                    haptics.tick()
                                    scope.launch {
                                        val nextIdx = (pageIndex + 1).coerceAtMost(slides.lastIndex)
                                        pager.animateScrollToPage(nextIdx)
                                    }
                                },
                            )
                            WrappedSlide.TopTitles -> TopTitlesSlide(
                                report = report,
                                active = active,
                                posterAccent = topPosterColor ?: Nf.Violet,
                                onOpenAnime = onOpenAnime,
                            )
                            WrappedSlide.TasteAndWorld -> TasteAndWorldSlide(report, active)
                            WrappedSlide.EraAndPace -> EraAndPaceSlide(report, active)
                            WrappedSlide.RhythmAndMonthly -> RhythmAndMonthlySlide(report, active)
                            WrappedSlide.LoyaltyAnd2027 -> LoyaltyAnd2027Slide(
                                report = report,
                                active = active,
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
                                            runCatching { exportWrappedCardPng(ctx, report, pickedCardTheme, pickedCardFormat, aInt, bInt) }
                                                .onSuccess { file -> shareWrappedCard(ctx, file) }
                                                .onFailure { notice = "Не получилось собрать открытку" to true }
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

        // Top Story bars + Header row
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                slides.indices.forEach { idx ->
                    val fill = when {
                        idx < pager.currentPage -> 1f
                        idx == pager.currentPage -> storyProgress.value
                        else -> 0f
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fill.coerceIn(0f, 1f))
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.92f)),
                        )
                    }
                }
            }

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
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp, vertical = 20.dp),
        )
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
        animationSpec = tween(durationMillis = 420, delayMillis = delayMs, easing = NfMotion.EaseEmphasized),
        label = "wr-rev-$delayMs",
    )
    Box(
        Modifier.graphicsLayer {
            alpha = t
            translationY = (1f - t) * 18.dp.toPx()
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
        Text(text, style = Type.Overline, color = accent)
    }
}

@Composable
private fun IntroSlide(
    report: WrappedReport,
    active: Boolean,
    onSelectScope: (WrappedScopeChoice) -> Unit,
) {
    val heading = if (report.scope == WrappedScope.Year2026) {
        "Твой ${report.targetYear} в Anime 365"
    } else {
        "Твои итоги в Anime 365"
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        WrappedReveal(active, 0) {
            SlideOverline(if (report.scope == WrappedScope.Year2026) "ИТОГИ ${report.targetYear} · ANIME 365" else "ИТОГИ ПРОФИЛЯ · ANIME 365")
        }
        Spacer(Modifier.height(24.dp))
        WrappedReveal(active, 90) {
            Box(
                Modifier
                    .size(116.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Nf.Violet, Nf.AccentEnd)))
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
        Spacer(Modifier.height(20.dp))
        WrappedReveal(active, 160) {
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
                    style = Type.Hero.copy(fontSize = 30.sp, lineHeight = 36.sp),
                    color = Nf.Text,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Собрали всё, что ты смотрел, оценивал и доводил до финальных титров по истории Anime 365 и Neifur.",
                    style = Type.Body,
                    color = Nf.TextDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
        }

        if (report.canToggleScope) {
            Spacer(Modifier.height(22.dp))
            WrappedReveal(active, 240) {
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(Nf.Surface)
                        .border(1.dp, Nf.Line, CircleShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val is2026 = report.scope == WrappedScope.Year2026
                    ScopePill("${report.targetYear} год", is2026) { onSelectScope(WrappedScopeChoice.Year2026) }
                    ScopePill("Всё время", !is2026) { onSelectScope(WrappedScopeChoice.AllTime) }
                }
            }
        }

        Spacer(Modifier.height(28.dp))
        Text("Свайпай или нажимай справа →", style = Type.Caption, color = Nf.TextMute)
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
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun ScaleSlide(report: WrappedReport, active: Boolean) {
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

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        WrappedReveal(active, 0) { SlideOverline("МАСШТАБ ПРОСМОТРА") }
        Spacer(Modifier.height(16.dp))
        WrappedReveal(active, 80) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$animEp", style = Type.Hero.copy(fontSize = 56.sp, lineHeight = 60.sp), color = Nf.Text)
                Text("серий за период", style = Type.Title, color = Nf.Violet)
                Spacer(Modifier.height(6.dp))
                Text(report.scaleHeadline, style = Type.Label, color = Nf.Text, textAlign = TextAlign.Center)
                Text(
                    report.scaleComparison,
                    style = Type.Caption,
                    color = Nf.TextDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp, start = 8.dp, end = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        WrappedReveal(active, 180) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard("ВРЕМЯ", watchValue, watchSub, Nf.Violet, Modifier.weight(1f))
                    KpiCard("ТАЙТЛОВ", "$animTitles", "до конца: $animCompleted", Nf.Mint, Modifier.weight(1f))
                }
                val fb = report.formatBreakdown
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
            }
        }
    }
}

@Composable
private fun QuizSlide(
    report: WrappedReport,
    active: Boolean,
    pickedId: Long?,
    onPick: (WrappedTitle) -> Unit,
    onNext: () -> Unit,
) {
    val winnerId = report.topTitles.firstOrNull()?.id
    val answered = pickedId != null
    val guessedRight = pickedId != null && pickedId == winnerId

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        WrappedReveal(active, 0) { SlideOverline("ИНТЕРАКТИВ", Nf.Amber) }
        Spacer(Modifier.height(14.dp))
        WrappedReveal(active, 80) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Угадай свой #1 тайтл",
                    style = Type.Display.copy(fontSize = 24.sp),
                    color = Nf.Text,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "Все три из твоего списка — кто занял первое место?",
                    style = Type.Caption,
                    color = Nf.TextDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            report.quizOptions.forEach { option ->
                val isWinner = option.id == winnerId
                val isSelected = option.id == pickedId
                val borderTint = when {
                    !answered -> Nf.Line
                    isWinner -> Nf.Mint
                    isSelected -> Nf.Red
                    else -> Nf.Line.copy(alpha = 0.5f)
                }
                val bgTint = when {
                    !answered -> Nf.Surface
                    isWinner -> Nf.Mint.copy(alpha = 0.14f)
                    isSelected -> Nf.Red.copy(alpha = 0.12f)
                    else -> Nf.Surface.copy(alpha = 0.6f)
                }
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
                    PosterImage(
                        option.posterUrl,
                        Modifier.width(46.dp).aspectRatio(0.7f).clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(option.title, style = Type.Title.copy(fontSize = 14.5.sp), color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val meta = buildList {
                            option.score?.let { add("★ $it/10") }
                            if (option.watched > 0) add("${option.watched} эп.")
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

        Spacer(Modifier.height(16.dp))
        AnimatedContent(
            targetState = answered,
            transitionSpec = { (fadeIn(tween(220)) + scaleIn(initialScale = 0.94f)) togetherWith fadeOut(tween(140)) },
            label = "quiz-res",
        ) { done ->
            if (done) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (guessedRight) "В точку! Интуиция не подвела ✨" else "Почти! На первом месте оказался другой тайтл",
                        style = Type.Label,
                        color = if (guessedRight) Nf.Mint else Nf.Amber,
                        textAlign = TextAlign.Center,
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
                Text("Нажми на обложку выше, чтобы проверить догадку", style = Type.Caption, color = Nf.TextMute)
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
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WrappedReveal(active, 0) { SlideOverline("ПЬЕДЕСТАЛ ГОДА", posterAccent) }
        Spacer(Modifier.height(14.dp))
        WrappedReveal(active, 90) {
            Box(Modifier.height(166.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                top.take(3).reversed().forEachIndexed { revIdx, item ->
                    val idx = minOf(2, top.size - 1) - revIdx
                    val offsetX = when (idx) { 1 -> (-52).dp; 2 -> 52.dp; else -> 0.dp }
                    val rot = when (idx) { 1 -> -7f; 2 -> 7f; else -> 0f }
                    val sc = if (idx == 0) 1f else 0.84f
                    Box(
                        Modifier
                            .graphicsLayer {
                                translationX = offsetX.toPx()
                                rotationZ = rot
                                scaleX = sc
                                scaleY = sc
                            }
                            .width(108.dp)
                            .aspectRatio(0.7f)
                            .clip(PosterShape)
                            .background(Nf.SurfaceHi)
                            .border(1.5.dp, if (idx == 0) posterAccent.copy(alpha = 0.8f) else Nf.Line, PosterShape),
                    ) {
                        PosterImage(item.posterUrl, Modifier.fillMaxSize())
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        WrappedReveal(active, 160) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("#1 В ЛИЧНОМ РЕЙТИНГЕ", style = Type.Overline, color = Nf.Amber)
                Spacer(Modifier.height(4.dp))
                Text(
                    main.title,
                    style = Type.Display.copy(fontSize = 19.sp),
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
                    .background(Nf.Surface.copy(alpha = 0.88f))
                    .border(1.dp, Nf.Line, RoundedCornerShape(20.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                top.take(5).forEachIndexed { idx, item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .pressable(0.98f) { onOpenAnime(item.toStub()) }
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
                            Text("★ $sc", style = Type.Caption, color = Nf.Amber)
                        } ?: Text("${item.watched} эп.", style = Type.Caption, color = Nf.TextMute)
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
                    .background(Brush.linearGradient(listOf(Nf.Violet.copy(alpha = 0.18f), Nf.AccentEnd.copy(alpha = 0.10f), Nf.Surface)))
                    .border(1.dp, Nf.Violet.copy(alpha = 0.34f), RoundedCornerShape(24.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(report.archetype.badge, style = Type.Overline, color = Nf.Violet)
                Spacer(Modifier.height(6.dp))
                Text(report.archetype.title, style = Type.Display.copy(fontSize = 21.sp), color = Nf.Text, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text(report.archetype.tagline, style = Type.Caption, color = Nf.TextDim, textAlign = TextAlign.Center)
            }
        }

        if (report.topGenres.isNotEmpty()) {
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
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(genre.name, style = Type.Caption, color = Nf.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${genre.count}", style = Type.Caption, color = tint)
                            }
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Nf.Ink)) {
                                Box(
                                    Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth((genre.share * barProgress * 1.45f).coerceIn(0.08f, 1f))
                                        .clip(CircleShape)
                                        .background(tint),
                                )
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
                    val highlight = wc.hiddenGem ?: wc.unpopularDrop
                    if (highlight != null) {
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
                            Icon(Icons.Rounded.Diamond, null, tint = Nf.Violet, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(highlight.title, style = Type.Label, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(highlight.caption, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EraAndPaceSlide(report: WrappedReport, active: Boolean) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        WrappedReveal(active, 0) { SlideOverline("ЭПОХА И ТЕМП", Color(0xFF63B3FF)) }
        Spacer(Modifier.height(16.dp))

        report.eraStats?.let { era ->
            WrappedReveal(active, 90) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Nf.Surface)
                        .border(1.dp, Color(0xFF63B3FF).copy(alpha = 0.30f), RoundedCornerShape(24.dp))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("СРЕДНИЙ ГОД РЕЛИЗОВ", style = Type.Overline, color = Nf.TextMute)
                    Spacer(Modifier.height(6.dp))
                    Text("${era.meanYear}", style = Type.Hero.copy(fontSize = 44.sp), color = Nf.Text)
                    Text(era.eraTitle, style = Type.Title, color = Color(0xFF63B3FF))
                    Spacer(Modifier.height(6.dp))
                    Text(era.eraCaption, style = Type.Caption, color = Nf.TextDim, textAlign = TextAlign.Center)
                    if (era.maxYear > era.minYear) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            Modifier
                                .clip(CircleShape)
                                .background(Nf.Ink.copy(alpha = 0.65f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${era.minYear} — ${era.maxYear}", style = Type.Caption, color = Nf.Text)
                            era.oldestTitle?.let { old ->
                                Text(" · от «$old»", style = Type.Caption, color = Nf.TextMute, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            badge = "ГЛАВНЫЙ ЗАПОЙ",
                            item = fast,
                        )
                    }
                    pace.longestJourney?.let { slow ->
                        PaceCard(
                            icon = Icons.Rounded.HourglassBottom,
                            tint = Nf.Mint,
                            badge = "ЗАКРЫТЫЙ ДОЛГОСТРОЙ",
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
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(badge, style = Type.Overline.copy(fontSize = 9.5.sp), color = tint)
            Text(item.title, style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.caption, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun RhythmAndMonthlySlide(report: WrappedReport, active: Boolean) {
    val barProgress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(720, easing = NfMotion.EaseEmphasized),
        label = "monthly-bars",
    )

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        WrappedReveal(active, 0) { SlideOverline("ОЗВУЧКА И РИТМ", Nf.Mint) }
        Spacer(Modifier.height(14.dp))

        WrappedReveal(active, 80) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Nf.Surface)
                        .border(1.dp, Nf.Line, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Nf.Violet.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Mic, null, tint = Nf.Violet, modifier = Modifier.size(21.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (report.favoriteStudio != null) "Любимая студия" else "Основной формат", style = Type.Caption, color = Nf.TextMute)
                        Text(report.favoriteStudio ?: report.preferredFormatLabel, style = Type.Title.copy(fontSize = 17.sp), color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(report.studioCaption, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 2.dp))
                    }
                }

                if (report.peakDayOfWeek != null || report.peakTimeOfDay != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        report.peakDayOfWeek?.let { day ->
                            KpiCard("ГЛАВНЫЙ ДЕНЬ", day.dayLabel, day.caption, Nf.Mint, Modifier.weight(1f))
                        }
                        report.peakTimeOfDay?.let { peak ->
                            KpiCard("ВРЕМЯ СУТОК", peak.title, peak.subtitle, Color(0xFF63B3FF), Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (report.hasMonthlyChart) {
            val maxMonth = (report.monthlyCounts.maxOrNull() ?: 1).coerceAtLeast(1)
            val peakIndex = report.monthlyCounts.indices.maxByOrNull { report.monthlyCounts[it] } ?: 0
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
                        Text("ПИК: ${PEAK_MONTH_NAMES.getOrElse(peakIndex) { "Декабрь" }.uppercase()}", style = Type.Overline, color = Nf.Violet, modifier = Modifier.weight(1f))
                        Text("${report.monthlyCounts[peakIndex]} тайтл.", style = Type.Caption, color = Nf.TextDim)
                    }
                    Text(report.monthlyCaption, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 3.dp, bottom = 12.dp))
                    Row(
                        Modifier.fillMaxWidth().height(112.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        report.monthlyCounts.forEachIndexed { idx, value ->
                            val frac = if (value == 0) 0f else (value.toFloat() / maxMonth).coerceIn(0.14f, 1f)
                            val isPeak = idx == peakIndex && value > 0
                            Column(
                                Modifier.weight(1f).fillMaxHeight(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.BottomCenter) {
                                    if (value > 0) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth(0.76f)
                                                .fillMaxHeight((frac * barProgress).coerceAtLeast(0.08f))
                                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                                .background(if (isPeak) Nf.Mint else Nf.Violet.copy(alpha = 0.45f)),
                                        )
                                    } else {
                                        Box(Modifier.fillMaxWidth(0.76f).height(3.dp).clip(CircleShape).background(Nf.Line))
                                    }
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(MONTHS_RU[idx], style = Type.Caption.copy(fontSize = 10.sp), color = if (isPeak) Nf.Text else Nf.TextMute)
                            }
                        }
                    }
                }
            }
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
    val haptics = rememberNfHaptics()
    var pickIdx by remember(loyalty.plannedCandidates) { mutableIntStateOf(0) }
    val shuffleScale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        WrappedReveal(active, 0) { SlideOverline("ИТОГ ХАРАКТЕРА И 2027", Nf.Mint) }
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
                Text(loyalty.loyaltyCaption, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(10.dp))
                Text(loyalty.plannedCaption, style = Type.Caption, color = Nf.Violet)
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
                    Text("С ЧЕГО НАЧАТЬ 2027 ГОД?", style = Type.Overline, color = Nf.Amber)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PosterImage(
                            picked.posterUrl,
                            Modifier.width(66.dp).aspectRatio(0.7f).clip(RoundedCornerShape(12.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(picked.title, style = Type.Title, color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val sub = buildList {
                                if (picked.year > 0) add("${picked.year}")
                                picked.malScore?.let { add("★ ${String.format(Locale.forLanguageTag("ru"), "%.1f", it)}") }
                                if (picked.watched > 0) add("${picked.watched} эп.")
                            }.joinToString(" · ")
                            if (sub.isNotEmpty()) {
                                Text(sub, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 4.dp))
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
                                Text("Другой", style = Type.Label, color = Nf.Text)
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
                                Text("Открыть", style = Type.Label, color = Nf.Ink)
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
        SlideOverline("ОТКРЫТКА ДЛЯ TELEGRAM", cardAccent)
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
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (sel) chipCol else Nf.Surface)
                        .border(1.dp, if (sel) chipCol else Nf.Line, CircleShape)
                        .pressable(0.95f) { haptics.tick(); onSelectTheme(t) }
                        .padding(vertical = 7.dp),
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        // Format selector pills
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WrappedCardFormat.entries.forEach { f ->
                val sel = f == format
                Text(
                    f.label,
                    style = Type.Caption,
                    color = if (sel) Nf.Text else Nf.TextMute,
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
        // Live miniature preview matching selected theme & format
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
                    PosterImage(report.avatarUrl, Modifier.size(40.dp).clip(CircleShape))
                } else {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Nf.SurfaceHi), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Person, null, tint = Nf.TextDim, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(report.profileName, style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(report.archetype.title, style = Type.Caption, color = cardAccent)
                }
                Text(
                    if (report.scope == WrappedScope.Year2026) "${report.targetYear}" else "ИТОГИ",
                    style = Type.Overline,
                    color = Nf.TextDim,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniCardKpi("${report.episodesCount}", "серий", Modifier.weight(1f))
                MiniCardKpi(watchValue, "времени", Modifier.weight(1f))
                MiniCardKpi(scoreValue, "средняя", Modifier.weight(1f))
            }
            if (report.topTitles.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    report.topTitles.take(3).forEach { title ->
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(0.7f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Nf.SurfaceHi),
                        ) {
                            PosterImage(title.posterUrl, Modifier.fillMaxSize())
                        }
                    }
                }
            }
            if (format == WrappedCardFormat.Story9x16) {
                Spacer(Modifier.height(10.dp))
                Text(
                    report.eraStats?.eraCaption ?: report.scaleComparison,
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
                    .weight(1.3f)
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(cardAccent, cardAccentEnd)))
                    .pressable(0.96f, enabled = !sharing && !saving, onClick = onShare)
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (sharing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Nf.Ink, strokeWidth = 2.2.dp)
                } else {
                    Icon(Icons.Rounded.Share, null, tint = Nf.Ink, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Поделиться", style = Type.Label, color = Nf.Ink, maxLines = 1)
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
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (saving) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = cardAccent, strokeWidth = 2.2.dp)
                    } else {
                        Icon(Icons.Rounded.SaveAlt, null, tint = Nf.Text, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("В галерею", style = Type.Label, color = Nf.Text, maxLines = 1)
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
        Text(value, style = Type.Display.copy(fontSize = 21.sp), color = Nf.Text, maxLines = 1)
        Text(sub, style = Type.Caption, color = Nf.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun MiniCardKpi(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Nf.Ink.copy(alpha = 0.62f))
            .padding(vertical = 9.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text, maxLines = 1)
        Text(label, style = Type.Caption.copy(fontSize = 10.sp), color = Nf.TextMute, maxLines = 1)
    }
}
