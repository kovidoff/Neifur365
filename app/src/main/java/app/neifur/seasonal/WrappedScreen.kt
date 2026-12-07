@file:OptIn(ExperimentalLayoutApi::class)

package app.neifur.seasonal

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.neifur.container
import app.neifur.data.a365.AccountState
import app.neifur.ui.Nf
import app.neifur.ui.NfMotion
import app.neifur.ui.NfToast
import app.neifur.ui.PosterImage
import app.neifur.ui.PosterShape
import app.neifur.ui.Type
import app.neifur.ui.pressable
import app.neifur.ui.rememberNfHaptics
import app.neifur.ui.screens.Wordmark
import app.neifur.ui.screens.formatWatchTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private enum class WrappedSlide {
    Intro,
    Scale,
    TopTitles,
    Taste,
    Rhythm,
    Monthly,
    ShareCard,
}

private val MONTHS_RU = listOf("Я", "Ф", "М", "А", "М", "И", "И", "А", "С", "О", "Н", "Д")

@Composable
fun WrappedScreen(
    demoMode: Boolean = false,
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

    val profile = (account as? AccountState.SignedIn)?.profile
    val report = remember(demoMode, profile, lists.titles, history, studios, picks, preferredKind) {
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
            )
        }
    }

    val slides = remember(report) {
        buildList {
            add(WrappedSlide.Intro)
            add(WrappedSlide.Scale)
            if (report.topTitles.isNotEmpty()) add(WrappedSlide.TopTitles)
            add(WrappedSlide.Taste)
            if (report.favoriteStudio != null || report.peakTimeOfDay != null) add(WrappedSlide.Rhythm)
            if (report.hasMonthlyChart) add(WrappedSlide.Monthly)
            add(WrappedSlide.ShareCard)
        }
    }

    val pager = rememberPagerState(pageCount = { slides.size })
    var paused by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(3200)
            notice = null
        }
    }

    val storyProgress = remember { Animatable(0f) }
    LaunchedEffect(pager.currentPage, slides.size) {
        storyProgress.snapTo(0f)
        val isLast = pager.currentPage >= slides.lastIndex
        if (isLast) {
            storyProgress.snapTo(1f)
            return@LaunchedEffect
        }
        val durationMs = 6500L
        var elapsed = 0L
        var lastTime = System.nanoTime()
        while (isActive && elapsed < durationMs) {
            delay(16)
            val now = System.nanoTime()
            if (!paused && !sharing) {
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

    val accent = Nf.Violet
    val accentEnd = Nf.AccentEnd

    Box(
        Modifier
            .fillMaxSize()
            .background(Nf.Ink)
            .drawBehind {
                val p = pager.currentPage.toFloat() / (slides.size - 1).coerceAtLeast(1)
                drawCircle(
                    Brush.radialGradient(
                        listOf(accent.copy(alpha = 0.28f), Color.Transparent),
                        Offset(size.width * (0.2f + 0.6f * p), size.height * 0.22f),
                        size.maxDimension * 0.72f,
                    ),
                    radius = size.maxDimension * 0.72f,
                    center = Offset(size.width * (0.2f + 0.6f * p), size.height * 0.22f),
                )
                drawCircle(
                    Brush.radialGradient(
                        listOf(accentEnd.copy(alpha = 0.16f), Color.Transparent),
                        Offset(size.width * (0.85f - 0.6f * p), size.height * 0.75f),
                        size.maxDimension * 0.65f,
                    ),
                    radius = size.maxDimension * 0.65f,
                    center = Offset(size.width * (0.85f - 0.6f * p), size.height * 0.75f),
                )
            }
            .systemBarsPadding(),
    ) {
        SnowfallOverlay(
            modifier = Modifier.fillMaxSize(),
            count = 20,
            maxAlpha = 0.42f,
            fadeOutBottom = true,
        )

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(slides.size) {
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
                },
        ) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
            ) { pageIndex ->
                val active = pager.currentPage == pageIndex
                Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxSize()
                            .padding(top = 64.dp, bottom = 28.dp, start = 22.dp, end = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        when (slides[pageIndex]) {
                            WrappedSlide.Intro -> IntroSlide(report)
                            WrappedSlide.Scale -> ScaleSlide(report, active)
                            WrappedSlide.TopTitles -> TopTitlesSlide(report)
                            WrappedSlide.Taste -> TasteSlide(report, active)
                            WrappedSlide.Rhythm -> RhythmSlide(report)
                            WrappedSlide.Monthly -> MonthlySlide(report, active)
                            WrappedSlide.ShareCard -> ShareCardSlide(
                                report = report,
                                sharing = sharing,
                                onShare = {
                                    if (!sharing) {
                                        sharing = true
                                        haptics.confirm()
                                        val aInt = accent.toArgb()
                                        val bInt = accentEnd.toArgb()
                                        scope.launch {
                                            runCatching { exportWrappedCardPng(ctx, report, aInt, bInt) }
                                                .onSuccess { file -> shareWrappedCard(ctx, file) }
                                                .onFailure { notice = "Не получилось сохранить открытку" }
                                            sharing = false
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
            message = notice,
            isError = true,
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp, vertical = 20.dp),
        )
    }
}

@Composable
private fun SlideOverline(text: String) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Nf.Violet.copy(alpha = 0.14f))
            .border(1.dp, Nf.Violet.copy(alpha = 0.34f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Rounded.AcUnit, null, tint = Nf.Violet, modifier = Modifier.size(13.dp))
        Text(text, style = Type.Overline, color = Nf.Violet)
    }
}

@Composable
private fun IntroSlide(report: WrappedReport) {
    val heading = if (report.scope == WrappedScope.Year2026) {
        "Твой ${report.targetYear} в аниме"
    } else {
        "Твои аниме-итоги"
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SlideOverline(if (report.scope == WrappedScope.Year2026) "NEIFUR WRAPPED · ${report.targetYear}" else "ИТОГИ ПРОФИЛЯ")
        Spacer(Modifier.height(28.dp))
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
        Spacer(Modifier.height(22.dp))
        Text(
            report.profileName,
            style = Type.Title.copy(fontSize = 18.sp),
            color = Nf.TextDim,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            heading,
            style = Type.Hero.copy(fontSize = 31.sp, lineHeight = 37.sp),
            color = Nf.Text,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "Собрали всё, что ты смотрел, оценивал и досматривал до последней серии в Neifur 365.",
            style = Type.Body,
            color = Nf.TextDim,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Spacer(Modifier.height(34.dp))
        Text("Нажми справа, чтобы продолжить →", style = Type.Caption, color = Nf.TextMute)
    }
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
        SlideOverline("МАСШТАБ ПРОСМОТРА")
        Spacer(Modifier.height(18.dp))
        Text(
            "$animEp",
            style = Type.Hero.copy(fontSize = 58.sp, lineHeight = 62.sp),
            color = Nf.Text,
        )
        Text(
            "серий просмотрено",
            style = Type.Title,
            color = Nf.Violet,
        )
        Spacer(Modifier.height(26.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCard(
                label = "ВРЕМЯ",
                value = watchValue,
                sub = watchSub,
                accent = Nf.Violet,
                modifier = Modifier.weight(1f),
            )
            KpiCard(
                label = "ТАЙТЛОВ",
                value = "$animTitles",
                sub = "до конца: $animCompleted",
                accent = Nf.Mint,
                modifier = Modifier.weight(1f),
            )
        }
        if (report.rewatchesCount > 0) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Nf.Surface)
                    .border(1.dp, Nf.Line, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = Nf.Amber, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Пересмотров за период: ${report.rewatchesCount}", style = Type.Label, color = Nf.Text)
            }
        }
    }
}

@Composable
private fun TopTitlesSlide(report: WrappedReport) {
    val top = report.topTitles
    val main = top.firstOrNull() ?: return
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SlideOverline("ГЛАВНЫЕ ВПЕЧАТЛЕНИЯ")
        Spacer(Modifier.height(18.dp))
        // Fanned stack of top 3 posters
        Box(Modifier.height(214.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
            top.take(3).reversed().forEachIndexed { revIdx, item ->
                val idx = minOf(2, top.size - 1) - revIdx
                val offsetX = when (idx) {
                    1 -> (-56).dp
                    2 -> 56.dp
                    else -> 0.dp
                }
                val rot = when (idx) {
                    1 -> -7f
                    2 -> 7f
                    else -> 0f
                }
                val sc = if (idx == 0) 1f else 0.86f
                Box(
                    Modifier
                        .graphicsLayer {
                            translationX = offsetX.toPx()
                            rotationZ = rot
                            scaleX = sc
                            scaleY = sc
                        }
                        .width(136.dp)
                        .aspectRatio(0.7f)
                        .clip(PosterShape)
                        .background(Nf.SurfaceHi)
                        .border(1.5.dp, if (idx == 0) Nf.Violet.copy(alpha = 0.65f) else Nf.Line, PosterShape),
                ) {
                    PosterImage(item.posterUrl, Modifier.fillMaxSize())
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("#1 В ЛИЧНОМ РЕЙТИНГЕ", style = Type.Overline, color = Nf.Amber)
        Spacer(Modifier.height(4.dp))
        Text(
            main.title,
            style = Type.Display.copy(fontSize = 20.sp),
            color = Nf.Text,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val details = buildList {
            main.score?.let { add("★ $it/10") }
            if (main.watched > 0) add("${main.watched} эп.")
        }.joinToString(" · ")
        if (details.isNotEmpty()) {
            Text(details, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 4.dp))
        }

        val marathon = report.marathonTitle
        if (marathon != null && marathon.id != main.id && marathon.watched >= 6) {
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Nf.Surface)
                    .border(1.dp, Nf.Line, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = Nf.Amber, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Главный марафон", style = Type.Caption, color = Nf.TextMute)
                    Text(marathon.title, style = Type.Label, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("${marathon.watched} эп.", style = Type.Caption, color = Nf.Violet)
            }
        }
    }
}

@Composable
private fun TasteSlide(report: WrappedReport, active: Boolean) {
    val barProgress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(680, easing = NfMotion.EaseEmphasized),
        label = "genre-bars",
    )
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SlideOverline("ТВОЙ АНИМЕ-АРХЕТИП")
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(Nf.Violet.copy(alpha = 0.18f), Nf.AccentEnd.copy(alpha = 0.10f), Nf.Surface)))
                .border(1.dp, Nf.Violet.copy(alpha = 0.34f), RoundedCornerShape(24.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(report.archetype.title, style = Type.Display.copy(fontSize = 22.sp), color = Nf.Text, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(report.archetype.tagline, style = Type.Body, color = Nf.TextDim, textAlign = TextAlign.Center)
            report.meanScore?.let { avg ->
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(Nf.Ink.copy(alpha = 0.65f))
                        .border(1.dp, Nf.Line, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Star, null, tint = Nf.Amber, modifier = Modifier.size(15.dp))
                    val formatted = String.format(Locale.forLanguageTag("ru"), "%.2f", avg).trimEnd('0').trimEnd(',', '.')
                    Text("Средняя оценка: $formatted", style = Type.Label, color = Nf.Text)
                }
            }
        }

        if (report.topGenres.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Nf.Surface)
                    .border(1.dp, Nf.Line, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("ЛЮБИМЫЕ ЖАНРЫ", style = Type.Overline, color = Nf.TextMute)
                report.topGenres.forEachIndexed { idx, genre ->
                    val tint = if (idx == 0) Nf.Violet else if (idx == 1) Nf.AccentEnd else Nf.TextDim
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(genre.name, style = Type.Label, color = Nf.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${genre.count}", style = Type.Caption, color = tint)
                        }
                        Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(Nf.Ink)) {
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
}

@Composable
private fun RhythmSlide(report: WrappedReport) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SlideOverline("ЗВУК И РИТМ")
        Spacer(Modifier.height(20.dp))
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Nf.Surface)
                    .border(1.dp, Nf.Line, RoundedCornerShape(22.dp))
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Nf.Violet.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Mic, null, tint = Nf.Violet, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (report.favoriteStudio != null) "Любимая студия" else "Основной формат", style = Type.Caption, color = Nf.TextMute)
                    Text(report.favoriteStudio ?: report.preferredFormatLabel, style = Type.Display.copy(fontSize = 19.sp), color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (report.favoriteStudio != null) {
                        Text(report.preferredFormatLabel, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }

            report.peakTimeOfDay?.let { peak ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Nf.Surface)
                        .border(1.dp, Nf.Line, RoundedCornerShape(22.dp))
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Nf.Mint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.NightlightRound, null, tint = Nf.Mint, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Ритм дня", style = Type.Caption, color = Nf.TextMute)
                        Text(peak.title, style = Type.Display.copy(fontSize = 19.sp), color = Nf.Text)
                        Text(peak.subtitle, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlySlide(report: WrappedReport, active: Boolean) {
    val maxMonth = (report.monthlyCounts.maxOrNull() ?: 1).coerceAtLeast(1)
    val peakIndex = report.monthlyCounts.indices.maxByOrNull { report.monthlyCounts[it] } ?: 0
    val barProgress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(720, easing = NfMotion.EaseEmphasized),
        label = "monthly-bars",
    )
    val peakMonthNames = listOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь",
    )

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SlideOverline("МЕСЯЦ-РЕКОРДСМЕН")
        Spacer(Modifier.height(16.dp))
        Text(peakMonthNames.getOrElse(peakIndex) { "Декабрь" }, style = Type.Hero.copy(fontSize = 32.sp), color = Nf.Text)
        Text("${report.monthlyCounts[peakIndex]} тайтлов отмечено", style = Type.Title, color = Nf.Violet)
        Spacer(Modifier.height(22.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Nf.Surface)
                .border(1.dp, Nf.Line, RoundedCornerShape(22.dp))
                .padding(18.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().height(150.dp),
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
                                        .background(if (isPeak) Nf.Violet else Nf.Violet.copy(alpha = 0.42f)),
                                )
                            } else {
                                Box(Modifier.fillMaxWidth(0.76f).height(3.dp).clip(CircleShape).background(Nf.Line))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(MONTHS_RU[idx], style = Type.Caption.copy(fontSize = 10.sp), color = if (isPeak) Nf.Text else Nf.TextMute)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareCardSlide(
    report: WrappedReport,
    sharing: Boolean,
    onShare: () -> Unit,
    onClose: () -> Unit,
) {
    val (watchValue, _) = formatWatchTime(report.estimatedMinutes)
    val scoreValue = report.meanScore?.let {
        String.format(Locale.forLanguageTag("ru"), "%.2f", it).trimEnd('0').trimEnd(',', '.')
    } ?: "—"

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SlideOverline("ОТКРЫТКА ДЛЯ TELEGRAM")
        Spacer(Modifier.height(14.dp))

        // Mini preview of the exported PNG card
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(Nf.Violet.copy(alpha = 0.22f), Nf.Surface, Nf.AccentEnd.copy(alpha = 0.14f))))
                .border(1.dp, Nf.Violet.copy(alpha = 0.35f), RoundedCornerShape(26.dp))
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!report.avatarUrl.isNullOrBlank()) {
                    PosterImage(report.avatarUrl, Modifier.size(44.dp).clip(CircleShape))
                } else {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(Nf.SurfaceHi), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Person, null, tint = Nf.TextDim, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(report.profileName, style = Type.Title, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(report.archetype.title, style = Type.Caption, color = Nf.Violet)
                }
                Text(
                    if (report.scope == WrappedScope.Year2026) "${report.targetYear}" else "ИТОГИ",
                    style = Type.Overline,
                    color = Nf.TextDim,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniCardKpi("${report.episodesCount}", "серий", Modifier.weight(1f))
                MiniCardKpi(watchValue, "времени", Modifier.weight(1f))
                MiniCardKpi(scoreValue, "средняя", Modifier.weight(1f))
            }
            if (report.topTitles.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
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
            if (report.topGenres.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    report.topGenres.take(3).forEach { g ->
                        Text(
                            g.name,
                            style = Type.Caption.copy(fontSize = 11.sp),
                            color = Nf.TextDim,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Nf.Ink.copy(alpha = 0.6f))
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(Nf.Violet, Nf.AccentEnd)))
                .pressable(0.96f, enabled = !sharing, onClick = onShare)
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sharing) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Nf.Ink, strokeWidth = 2.4.dp)
            } else {
                Icon(Icons.Rounded.Share, null, tint = Nf.Ink, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text("Поделиться открыткой", style = Type.Title.copy(fontSize = 15.5.sp), color = Nf.Ink)
            }
        }

        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(CircleShape)
                .background(Nf.Surface)
                .border(1.dp, Nf.Line, CircleShape)
                .pressable(0.96f, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Text("Закрыть", style = Type.Label, color = Nf.TextDim)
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
            .clip(RoundedCornerShape(22.dp))
            .background(Nf.Surface)
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
            .padding(16.dp),
    ) {
        Text(label, style = Type.Overline, color = Nf.TextMute)
        Spacer(Modifier.height(8.dp))
        Text(value, style = Type.Display.copy(fontSize = 24.sp), color = Nf.Text, maxLines = 1)
        Text(sub, style = Type.Caption, color = Nf.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun MiniCardKpi(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Nf.Ink.copy(alpha = 0.62f))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = Type.Title.copy(fontSize = 16.sp), color = Nf.Text, maxLines = 1)
        Text(label, style = Type.Caption.copy(fontSize = 10.5.sp), color = Nf.TextMute, maxLines = 1)
    }
}
