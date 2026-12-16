@file:OptIn(ExperimentalSharedTransitionApi::class)

package app.neifur.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Refresh
import app.neifur.seasonal.LocalWinterActive
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import kotlinx.coroutines.delay
import app.neifur.AnimeStub
import app.neifur.core.normalizePosterDiskKey
import app.neifur.data.a365.ListStatus
import app.neifur.data.shikimori.kindLabel
import app.neifur.ui.screens.statusColor
import app.neifur.ui.screens.statusIcon
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.launch
import java.util.Locale

val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalNavAnimScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

val PosterShape: Shape @Composable get() = RoundedCornerShape(LocalAppearance.current.posterCorners.radiusDp.dp)

val FluidEasing = NfMotion.EaseFluid

/** Shared-element hook for posters; a no-op outside a navigation transition. */
@Composable
fun Modifier.sharedPoster(key: String, shape: Shape? = null): Modifier {
    val resolvedShape = shape ?: PosterShape
    val shared = LocalSharedScope.current ?: return this
    val anim = LocalNavAnimScope.current ?: return this
    return with(shared) {
        this@sharedPoster.sharedElement(
            rememberSharedContentState(key), anim,
            boundsTransform = { _, _ -> tween(320, easing = NfMotion.EaseEmphasized) },
            clipInOverlayDuringTransition = OverlayClip(resolvedShape),
        )
    }
}

/** Tactile press feedback: the element sinks slightly under the finger and springs back. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pressable(
    scale: Float = 0.96f,
    enabled: Boolean = true,
    dimDisabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val upstream = this
    return Modifier.composed {
        val source = remember { MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val haptic = LocalHapticFeedback.current
        val s by animateFloatAsState(
            if (pressed && enabled) scale else 1f,
            NfMotion.SpringPress, label = "press",
        )
        Modifier
            .graphicsLayer { scaleX = s; scaleY = s }
            .then(if (!enabled && dimDisabled) Modifier.alpha(0.45f) else Modifier)
            .then(upstream)
            .then(
                if (onLongClick != null) Modifier.combinedClickable(
                    interactionSource = source, indication = null, enabled = enabled, role = Role.Button,
                    onClick = onClick,
                    onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() },
                ) else Modifier.clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            )
    }
}

/** Loading placeholder synced to the global shimmer phase and scaled to container width. */
fun Modifier.shimmer(): Modifier = composed {
    val phase = LocalShimmerPhase.current
    val surface = Nf.Surface
    val surfaceHi = Nf.SurfaceHi
    drawBehind {
        val p = phase.value
        val band = (size.width * 0.75f).coerceAtLeast(160f)
        val startX = -band + (size.width + 2f * band) * p
        drawRect(
            Brush.linearGradient(
                listOf(surface, surfaceHi, surface),
                start = Offset(startX, 0f),
                end = Offset(startX + band, size.height.coerceAtLeast(1f) * 0.35f),
            )
        )
    }
}

@Composable
fun PosterImage(url: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val ctx = LocalContext.current
    val source = app.neifur.data.shikimori.usablePoster(url)
    var failed by remember(source) { mutableStateOf(false) }
    if (source == null || failed) {
        Box(modifier.background(Nf.SurfaceHi), contentAlignment = Alignment.Center) {
            Text("365", style = Type.Label, color = Nf.Violet)
        }
        return
    }
    AsyncImage(
        model = remember(source, ctx) {
            ImageRequest.Builder(ctx).data(source).diskCacheKey(normalizePosterDiskKey(source))
                .crossfade(180).build()
        },
        onError = { failed = true },
        contentDescription = null,
        contentScale = contentScale,
        modifier = modifier.background(Nf.Surface),
    )
}
fun formatScore(score: Double?): String? = score?.takeIf { it > 0 }?.let { String.format(Locale.US, "%.1f", it) }

@Composable
fun ScoreBadge(score: Double?, modifier: Modifier = Modifier) {
    val text = formatScore(score) ?: return
    Row(
        modifier.clip(RoundedCornerShape(9.dp)).background(Nf.ScrimBadge).padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Star, null, tint = Nf.Amber, modifier = Modifier.size(11.dp))
        Spacer(Modifier.width(3.dp))
        Text(text, style = Type.Caption, color = Nf.Text)
    }
}

@Composable
fun PosterCard(
    stub: AnimeStub, origin: String, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp? = 128.dp,
    listStatus: ListStatus? = null, onLongClick: (() -> Unit)? = null,
) {
    Column(
        (if (width != null) modifier.width(width) else modifier).pressable(onLongClick = onLongClick, onClick = onClick)
    ) {
        // Badges sit inside the shared poster: they fly with it to and from the title page instead of being
        // covered by it and popping back in when the transition ends.
        Box(Modifier.sharedPoster("poster/$origin/${stub.id}").fillMaxWidth().aspectRatio(0.7f).clip(PosterShape)) {
            PosterImage(stub.poster, Modifier.fillMaxSize())
            if (LocalAppearance.current.showPosterScore) {
                ScoreBadge(stub.score, Modifier.align(Alignment.TopStart).padding(7.dp))
            }
            if (listStatus != null) ListMark(listStatus, Modifier.align(Alignment.TopEnd).padding(7.dp))
        }
        Spacer(Modifier.height(9.dp))
        Text(stub.title, style = Type.Label, color = Nf.Text, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val meta = listOfNotNull(stub.year?.toString(), kindLabel(stub.kind).takeIf { it.isNotBlank() }).joinToString(" · ")
        Text(meta.ifBlank { " " }, style = Type.Caption, color = Nf.TextMute, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
    }
}

/** A small round mark on a poster: the title is in one of the viewer's lists (coloured by which). */
@Composable
fun ListMark(status: ListStatus, modifier: Modifier = Modifier) {
    Box(
        modifier.size(22.dp).clip(CircleShape).background(Nf.ScrimChip),
        contentAlignment = Alignment.Center,
    ) { Icon(statusIcon(status), status.title, tint = statusColor(status), modifier = Modifier.size(14.dp)) }
}

@Composable
fun PosterCardSkeleton(modifier: Modifier = Modifier, width: Dp? = 128.dp) {
    Column(if (width != null) modifier.width(width) else modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.7f).clip(PosterShape).shimmer())
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth(0.85f).height(11.dp).clip(CircleShape).shimmer())
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth(0.5f).height(9.dp).clip(CircleShape).shimmer())
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, horizontalPadding: Dp = 20.dp, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = horizontalPadding), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = Type.Section, color = Nf.Text, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun Pill(
    text: String, modifier: Modifier = Modifier, selected: Boolean = false, icon: ImageVector? = null,
    tint: Color = LocalAccent.current, onClick: (() -> Unit)? = null,
) {
    val bg = if (selected) tint.copy(alpha = 0.18f) else Nf.Surface
    val fg = if (selected) tint else Nf.TextDim
    Row(
        modifier
            .then(if (onClick != null) Modifier.pressable(0.94f, onClick = onClick) else Modifier)
            .clip(CircleShape).background(bg)
            .border(1.dp, if (selected) tint.copy(alpha = 0.45f) else Nf.Line, CircleShape)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(15.dp))
        Text(text, style = Type.Label, color = fg, maxLines = 1)
    }
}

@Composable
fun Tag(text: String, color: Color = Nf.TextDim, modifier: Modifier = Modifier) {
    Text(
        text, style = Type.Caption, color = color,
        modifier = modifier.clip(RoundedCornerShape(7.dp)).background(color.copy(alpha = 0.12f)).padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@Composable
fun EmptyState(
    title: String, subtitle: String? = null, icon: ImageVector = Icons.Rounded.CloudOff,
    modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(PaddingValues(horizontal = 36.dp, vertical = 28.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(58.dp).clip(CircleShape).background(Nf.Surface), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Nf.TextDim, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = Type.Title, color = Nf.Text, textAlign = TextAlign.Center)
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(subtitle, style = Type.Body, color = Nf.TextDim, textAlign = TextAlign.Center)
        }
        if (action != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.clip(CircleShape).background(Nf.Text).pressable(onClick = onAction).padding(horizontal = 20.dp, vertical = 11.dp)
            ) { Text(action, style = Type.Label, color = Nf.Ink) }
        }
    }
}

private val FLOATING_BAR_CLEARANCE = 84.dp
private val CLASSIC_BAR_CLEARANCE = 64.dp

@Composable
fun bottomBarContentPadding(extra: Dp = 16.dp): Dp {
    val barHeight = when (LocalAppearance.current.navBar) {
        NavBarStyle.Floating -> FLOATING_BAR_CLEARANCE
        NavBarStyle.Classic -> CLASSIC_BAR_CLEARANCE
    }
    return WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + barHeight + extra
}

@Composable
fun navBarBottomPadding(extra: Dp = 24.dp): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + extra

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NfBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor: Color = Nf.Surface,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var dismissed by remember { mutableStateOf(false) }
    fun finishDismiss() {
        if (!dismissed) {
            dismissed = true
            onDismissRequest()
        }
    }
    val dismiss: () -> Unit = {
        scope.launch {
            try {
                sheetState.hide()
            } finally {
                finishDismiss()
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = ::finishDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = containerColor,
        contentColor = Nf.Text,
        scrimColor = Color(0x9905050A),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(40.dp, 4.dp).clip(CircleShape).background(Nf.Line))
        },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            content(dismiss)
        }
    }
}

@Composable
fun NfTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    horizontalPadding: Dp = rememberScreenLayout().horizontalPadding,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = horizontalPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(Nf.Surface).border(1.dp, Nf.Line, CircleShape)
                .pressable(0.92f, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", tint = Nf.Text, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.Display, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = Type.Caption, color = Nf.TextMute, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun NfDialog(
    title: String,
    message: String,
    confirmText: String,
    dismissText: String = "Отмена",
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(horizontal = 24.dp).widthIn(max = 420.dp).fillMaxWidth()
                .clip(RoundedCornerShape(22.dp)).background(Nf.Surface).border(1.dp, Nf.Line, RoundedCornerShape(22.dp))
                .padding(22.dp),
        ) {
            Text(title, style = Type.Title, color = Nf.Text)
            Spacer(Modifier.height(8.dp))
            Text(message, style = Type.Body, color = Nf.TextDim)
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                Box(
                    Modifier.clip(CircleShape).background(Nf.SurfaceHi).border(1.dp, Nf.Line, CircleShape)
                        .pressable(0.95f, onClick = onDismiss)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text(dismissText, style = Type.Label, color = Nf.TextDim)
                }
                val confirmBg = if (destructive) Nf.Red else Nf.Violet
                Box(
                    Modifier.clip(CircleShape).background(confirmBg)
                        .pressable(0.95f, onClick = onConfirm)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text(confirmText, style = Type.Label, color = Nf.Ink)
                }
            }
        }
    }
}

internal fun pullRefreshProgress(distanceFraction: Float, deadzone: Float = 0.18f): Float =
    ((distanceFraction - deadzone) / (1f - deadzone)).coerceIn(0f, 1f)

/**
 * Pull-to-refresh wrapper tailored for Neifur 365:
 * - Absorbs downward leftover scroll above the list so Android's top StretchOverscroll never jitters on light pulls,
 *   while leaving bottom rubber-band overscroll completely intact.
 * - Positions the floating spinner cleanly under screen headers via [indicatorTopPadding].
 * - Enforces a brief minimum spin so refreshes always animate smoothly instead of snapping back frozen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NfPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    indicatorTopPadding: Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    val haptics = rememberNfHaptics()
    val density = LocalDensity.current
    var triggeredAt by remember { mutableLongStateOf(0L) }
    var latched by remember { mutableStateOf(false) }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            latched = true
        } else if (latched) {
            val elapsed = System.currentTimeMillis() - triggeredAt
            if (elapsed < 550L) delay(550L - elapsed)
            latched = false
        }
    }

    LaunchedEffect(latched, isRefreshing) {
        if (latched && !isRefreshing) {
            delay(1200L)
            latched = false
        }
    }

    val visualRefreshing = isRefreshing || latched
    val raw = state.distanceFraction
    var wasRefreshing by remember { mutableStateOf(false) }
    var settling by remember { mutableStateOf(false) }
    if (visualRefreshing) {
        if (!wasRefreshing) wasRefreshing = true
        if (settling) settling = false
    } else {
        if (wasRefreshing) {
            wasRefreshing = false
            settling = raw > 0.02f
        } else if (settling && raw <= 0.02f) {
            settling = false
        }
    }
    var armedHaptic by remember { mutableStateOf(false) }
    LaunchedEffect(raw, visualRefreshing) {
        if (visualRefreshing) {
            armedHaptic = false
        } else if (raw >= 1f && !armedHaptic) {
            armedHaptic = true
            haptics.tick()
        } else if (raw < 0.85f) {
            armedHaptic = false
        }
    }

    val topOverscrollGuard = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (available.y > 0f) Offset(0f, available.y) else Offset.Zero
        }
    }

    Box(modifier.nestedScroll(topOverscrollGuard)) {
        PullToRefreshBox(
            isRefreshing = visualRefreshing,
            onRefresh = {
                triggeredAt = System.currentTimeMillis()
                latched = true
                onRefresh()
            },
            state = state,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                val pullProgress = pullRefreshProgress(raw)
                val showSpinner = visualRefreshing || settling
                val visible = visualRefreshing || settling || pullProgress > 0.01f
                if (visible) {
                    val scale = if (visualRefreshing) 1f else if (settling) 0.68f + 0.32f * pullProgress else 0.72f + 0.28f * pullProgress
                    val alpha = if (visualRefreshing) 1f else pullProgress
                    val shiftPx = when {
                        visualRefreshing -> 0f
                        settling -> with(density) { (-18.dp * (1f - pullProgress)).toPx() }
                        else -> with(density) { (-16.dp * (1f - pullProgress)).toPx() }
                    }
                    val accent = Nf.Violet
                    val ready = visualRefreshing || settling || raw >= 1f
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = indicatorTopPadding)
                            .size(42.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                this.alpha = alpha
                                translationY = shiftPx
                            }
                            .shadow(12.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                            .clip(CircleShape)
                            .background(Nf.SurfaceHi)
                            .border(
                                1.dp,
                                if (ready) accent.copy(alpha = 0.55f) else Nf.Line,
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = showSpinner,
                            transitionSpec = {
                                (fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.8f)) togetherWith
                                    (fadeOut(tween(110)) + scaleOut(tween(110), targetScale = 0.85f))
                            },
                            label = "ptr-icon",
                        ) { spinner ->
                            if (spinner) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = accent,
                                    trackColor = accent.copy(alpha = 0.18f),
                                    strokeWidth = 2.4.dp,
                                )
                            } else {
                                Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                                    Canvas(Modifier.fillMaxSize()) {
                                        drawArc(
                                            color = accent,
                                            startAngle = -90f,
                                            sweepAngle = 300f * pullProgress,
                                            useCenter = false,
                                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                                        )
                                    }
                                    val winter = LocalWinterActive.current
                                    Icon(
                                        if (winter) Icons.Rounded.AcUnit else Icons.Rounded.Refresh,
                                        contentDescription = "Обновление",
                                        tint = if (raw >= 1f) accent else Nf.TextDim,
                                        modifier = Modifier
                                            .size(19.dp)
                                            .graphicsLayer { rotationZ = pullProgress * 220f },
                                    )
                                }
                            }
                        }
                    }
                }
            },
            content = content,
        )
    }
}

private data class ToastSnapshot(
    val message: String,
    val actionLabel: String?,
    val onAction: (() -> Unit)?,
    val isError: Boolean,
)

@Composable
fun NfToast(
    message: String?,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    isError: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var snapshot by remember { mutableStateOf<ToastSnapshot?>(null) }
    if (message != null) {
        snapshot = ToastSnapshot(message, actionLabel, onAction, isError)
    }
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn(tween(NfMotion.Fast, easing = NfMotion.EaseStandard)) +
            slideInVertically(tween(NfMotion.Medium, easing = NfMotion.EaseEmphasized)) { it / 2 } +
            scaleIn(tween(NfMotion.Medium, easing = NfMotion.EaseEmphasized), initialScale = 0.94f),
        exit = fadeOut(tween(NfMotion.Fast, easing = NfMotion.EaseStandard)) +
            slideOutVertically(tween(NfMotion.Fast, easing = NfMotion.EaseStandard)) { it / 3 } +
            scaleOut(tween(NfMotion.Fast, easing = NfMotion.EaseStandard), targetScale = 0.96f),
        modifier = modifier,
    ) {
        val current = snapshot ?: return@AnimatedVisibility
        val borderTint = if (current.isError) Nf.Red.copy(alpha = 0.5f) else Nf.Line
        val shape = RoundedCornerShape(18.dp)
        Row(
            Modifier
                .shadow(16.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape)
                .background(Nf.SurfaceHi)
                .border(1.dp, borderTint, shape)
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                if (current.isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                null,
                tint = if (current.isError) Nf.Red else Nf.Mint,
                modifier = Modifier.size(17.dp),
            )
            Text(
                current.message,
                style = Type.Label,
                color = Nf.Text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            val actLabel = current.actionLabel
            val act = current.onAction
            if (actLabel != null && act != null) {
                Text(
                    actLabel,
                    style = Type.Label,
                    color = Nf.Violet,
                    modifier = Modifier.clip(CircleShape).pressable(0.94f, enabled = message != null, dimDisabled = false, onClick = act).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}
