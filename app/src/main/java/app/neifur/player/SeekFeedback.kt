package app.neifur.player

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowLeft
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.neifur.data.SeekStyle
import app.neifur.ui.Nf
import app.neifur.ui.Type
import app.neifur.ui.pressable
import kotlinx.coroutines.delay
import kotlin.math.min

/** Fixed, symmetric anchor point for each seek feedback style so the indicator never jumps around the video. */
internal fun seekAnchor(style: SeekStyle, side: Int, width: Float, height: Float): Offset = when (style) {
    SeekStyle.Arc -> Offset(width * (0.5f + side * 0.32f), height * 0.5f)
    SeekStyle.Flow -> Offset(width * (0.5f + side * 0.25f), height * 0.5f)
}

@Composable
internal fun SeekFeedback(burst: SeekBurst?, style: SeekStyle) {
    when (style) {
        SeekStyle.Arc -> Box(Modifier.fillMaxSize()) {
            ArcSeekRipple(burst, -1, Modifier.align(Alignment.CenterStart))
            ArcSeekRipple(burst, 1, Modifier.align(Alignment.CenterEnd))
        }
        SeekStyle.Flow -> FlowSeekOverlay(burst)
    }
}

/** Exact Neifur 1.8.0 classic side half-moon seek ripple. */
@Composable
private fun ArcSeekRipple(burst: SeekBurst?, side: Int, modifier: Modifier) {
    val active = burst?.side == side
    val secs = remember { mutableIntStateOf(10) }
    if (active) secs.intValue = burst!!.seconds
    AnimatedVisibility(active, modifier, enter = fadeIn(tween(120)), exit = fadeOut(tween(340))) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.36f)
                .drawWithCache {
                    val r = size.height * 0.95f
                    val cx = if (side < 0) -r * 0.45f else size.width + r * 0.45f
                    val center = Offset(cx, size.height / 2)
                    val brush = Brush.radialGradient(listOf(Color(0x4DFFFFFF), Color(0x1AFFFFFF)), center, r)
                    onDrawBehind { drawCircle(brush, r, center) }
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    if (side < 0) Icons.Rounded.KeyboardDoubleArrowLeft else Icons.Rounded.KeyboardDoubleArrowRight,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(40.dp),
                )
                AnimatedContent(
                    targetState = secs.intValue,
                    label = "secs",
                    transitionSpec = { (slideInVertically { it / 2 } + fadeIn()) togetherWith fadeOut(tween(80)) },
                ) { s ->
                    Text((if (side < 0) "−" else "+") + "$s с", style = Type.Display, color = Color.White)
                }
            }
        }
    }
}

/**
 * YouTube-style "Поток" seek overlay powered by [FlowSeekMotion]:
 * - Unfolding chevrons that glide and layer smoothly on consecutive double-taps
 * - Custom vector digits with optical-center squeeze/release
 * - Runs on [withFrameMillis] (60/90/120 Hz) only while visible, 0% CPU when idle.
 */
@Composable
private fun FlowSeekOverlay(burst: SeekBurst?) {
    val motion = remember { FlowSeekMotion(groupMs = 850L) }
    val chevronPath = remember { Path() }
    var lastBurstAt by remember { mutableLongStateOf(0L) }
    var lastBurstSide by remember { mutableIntStateOf(0) }
    var lastBurstSecs by remember { mutableIntStateOf(0) }
    var frameNow by remember { mutableLongStateOf(0L) }

    LaunchedEffect(burst?.at) {
        if (burst != null && burst.at != lastBurstAt) {
            val now = SystemClock.uptimeMillis()
            val continued = motion.visible(now) && burst.side == lastBurstSide && burst.seconds > lastBurstSecs
            val step = if (continued) burst.seconds - lastBurstSecs else burst.seconds
            if (!continued) motion.reset()
            motion.add(burst.side * step, now)
            lastBurstAt = burst.at
            lastBurstSide = burst.side
            lastBurstSecs = burst.seconds
            frameNow = now
        }
    }

    LaunchedEffect(lastBurstAt) {
        if (lastBurstAt == 0L) return@LaunchedEffect
        while (true) {
            val now = withFrameMillis { SystemClock.uptimeMillis() }
            frameNow = now
            if (!motion.visible(now)) break
        }
    }

    val now = frameNow
    if (now == 0L || !motion.visible(now)) return

    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val unit = min(w, h) / 1080f
        val scale = min(unit * 1.05f, w / 810f)
        val anchor = seekAnchor(SeekStyle.Flow, motion.direction, w, h)
        // Subtle radial scrim keeps white vector glyphs legible over bright anime scenes.
        val scrimRadius = 220f * scale
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent),
                center = anchor,
                radius = scrimRadius,
            ),
            radius = scrimRadius,
            center = anchor,
        )
        withTransform({
            translate(left = anchor.x, top = anchor.y)
            scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
        }) {
            motion.draw(
                scope = this,
                now = now,
                animate = true,
                chevronPath = chevronPath,
                color = Color.White,
                shadow = true,
            )
        }
    }
}

@Composable
internal fun SeekStylePicker(current: SeekStyle, seconds: Int, onPick: (SeekStyle) -> Unit) {
    var previewTick by remember { mutableIntStateOf(0) }
    val accent = Nf.Violet
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SeekStyle.entries.forEach { style ->
            val active = style == current
            val shape = RoundedCornerShape(16.dp)
            val border by animateColorAsState(if (active) accent else Nf.Line, label = "seek-border")
            val bg by animateColorAsState(if (active) accent.copy(alpha = 0.10f) else Nf.Ink, label = "seek-bg")
            val arcFade = remember { Animatable(1f) }
            val previewMotion = remember { FlowSeekMotion(groupMs = 680L) }
            val previewChevron = remember { Path() }
            var previewNow by remember { mutableLongStateOf(0L) }
            var previewAnimated by remember { mutableIntStateOf(0) }

            LaunchedEffect(active, seconds, previewTick) {
                if (style == SeekStyle.Arc) {
                    if (active) {
                        arcFade.snapTo(0.45f)
                        arcFade.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
                    } else {
                        arcFade.snapTo(1f)
                    }
                } else {
                    previewMotion.reset()
                    if (!active) {
                        val t = SystemClock.uptimeMillis()
                        previewMotion.add(seconds, t)
                        previewNow = t
                        previewAnimated = 0
                    } else {
                        previewAnimated = 1
                        val tapTimes = longArrayOf(0L, 270L, 540L, 810L)
                        while (true) {
                            previewMotion.reset()
                            val start = SystemClock.uptimeMillis()
                            previewMotion.add(seconds, start)
                            var nextTap = 1
                            while (true) {
                                val now = withFrameMillis { SystemClock.uptimeMillis() }
                                while (nextTap < tapTimes.size && now - start >= tapTimes[nextTap]) {
                                    previewMotion.add(seconds, now)
                                    nextTap++
                                }
                                previewNow = now
                                if (!previewMotion.visible(now)) break
                            }
                            // Brief calm pause at alpha = 0 before smoothly fading in the next loop.
                            delay(420L)
                        }
                    }
                }
            }

            Column(
                Modifier
                    .weight(1f)
                    .semantics { selected = active }
                    .pressable(0.97f) { previewTick++; onPick(style) }
                    .clip(shape)
                    .background(bg)
                    .border(1.dp, border, shape)
                    .padding(10.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Nf.Surface)
                        .border(1.dp, Nf.Line.copy(alpha = 0.7f), RoundedCornerShape(11.dp))
                        .clipToBounds(),
                ) {
                    if (style == SeekStyle.Arc) {
                        Box(
                            Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .fillMaxWidth(0.50f)
                                .drawWithCache {
                                    val r = size.height * 0.95f
                                    val c = Offset(size.width + r * 0.42f, size.height / 2f)
                                    val tint = if (active) accent else Color.White
                                    val brush = Brush.radialGradient(
                                        listOf(tint.copy(alpha = 0.36f), tint.copy(alpha = 0.10f)),
                                        c,
                                        r,
                                    )
                                    onDrawBehind { drawCircle(brush, r, c, alpha = arcFade.value) }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Rounded.KeyboardDoubleArrowRight,
                                    contentDescription = null,
                                    tint = if (active) Color.White else Nf.TextDim,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    "+$seconds с",
                                    style = Type.Caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                    color = if (active) Color.White else Nf.TextDim,
                                )
                            }
                        }
                    } else {
                        val tint = if (active) Color.White else Nf.TextDim
                        val anim = previewAnimated == 1
                        val now = previewNow
                        Canvas(Modifier.fillMaxSize()) {
                            if (now == 0L) return@Canvas
                            val scale = min(size.height / 245f, size.width / 540f)
                            withTransform({
                                translate(left = size.width * 0.62f, top = size.height * 0.44f)
                                scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                            }) {
                                previewMotion.draw(
                                    scope = this,
                                    now = now,
                                    animate = anim,
                                    chevronPath = previewChevron,
                                    color = tint,
                                    shadow = false,
                                )
                            }
                        }
                    }

                    // Subtle mini player timeline at bottom of the preview frame
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(0.42f)
                                .clip(CircleShape)
                                .background(if (active) accent else Nf.TextMute),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    style.title,
                    style = Type.Label,
                    color = if (active) Nf.Text else Nf.TextDim,
                    maxLines = 1,
                )
                Text(
                    if (style == SeekStyle.Arc) "Классическая" else "Минималистичная",
                    style = Type.Caption,
                    color = if (active) accent else Nf.TextMute,
                    maxLines = 1,
                )
            }
        }
    }
}
