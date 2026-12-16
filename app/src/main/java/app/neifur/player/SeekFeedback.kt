package app.neifur.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.layout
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
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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

private class FlowWave(val id: Long, val progress: Animatable<Float, AnimationVector1D> = Animatable(0f))

/**
 * YouTube-style "Поток" seek feedback:
 * First double-tap glides in a single crisp chevron beside the counter (`+10  >`).
 * Each consecutive double-tap spawns a trailing chevron that glides smoothly into the lead chevron (`+30  >>`),
 * with zero idle pulsing or overlapping stroke vertex dots.
 */
@Composable
private fun FlowSeekOverlay(burst: SeekBurst?) {
    var last by remember { mutableStateOf<SeekBurst?>(null) }
    var lastTapAt by remember { mutableStateOf(0L) }
    var lastSide by remember { mutableIntStateOf(0) }
    val leadProgress = remember { Animatable(0f) }
    val waves = remember { mutableStateListOf<FlowWave>() }

    LaunchedEffect(burst?.at, burst?.side) {
        if (burst == null) return@LaunchedEffect
        val sameBurst = last != null && lastSide == burst.side && burst.at != lastTapAt && burst.seconds > (last?.seconds ?: 0)
        last = burst
        lastTapAt = burst.at
        lastSide = burst.side
        if (!sameBurst) {
            waves.clear()
            leadProgress.snapTo(0f)
            leadProgress.animateTo(1f, tween(210, easing = FastOutSlowInEasing))
        } else {
            if (leadProgress.value < 1f) leadProgress.snapTo(1f)
            val wave = FlowWave(burst.at)
            waves.add(wave)
            if (waves.size > 3) waves.removeAt(0)
            launch {
                wave.progress.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
                waves.remove(wave)
            }
        }
    }

    LaunchedEffect(burst == null) {
        if (burst == null) {
            delay(250)
            waves.clear()
            last = null
            lastSide = 0
        }
    }

    val shown = burst ?: last ?: return
    AnimatedVisibility(
        visible = burst != null,
        enter = fadeIn(tween(100)),
        exit = fadeOut(tween(240)),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = shown.side
            val anchor = seekAnchor(SeekStyle.Flow, side, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
            val label = (if (side < 0) "−" else "+") + shown.seconds

            Box(
                Modifier
                    .layout { measurable, bounds ->
                        val item = measurable.measure(bounds.copy(minWidth = 0, minHeight = 0))
                        layout(bounds.maxWidth, bounds.maxHeight) {
                            item.place((anchor.x - item.width / 2f).roundToInt(), (anchor.y - item.height / 2f).roundToInt())
                        }
                    }
                    .drawBehind {
                        val r = maxOf(size.width, size.height) * 0.8f
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color.Black.copy(alpha = 0.32f), Color.Transparent),
                                center = center,
                                radius = r,
                            ),
                            radius = r,
                            center = center,
                        )
                    }
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    if (side < 0) FlowChevronCanvas(side, Color.White, leadProgress.value, waves.map { it.progress.value }, Modifier.size(30.dp, 22.dp))
                    Text(
                        text = label,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        style = Type.Title.copy(
                            fontSize = 24.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                            shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 2f), 10f),
                        ),
                    )
                    if (side > 0) FlowChevronCanvas(side, Color.White, leadProgress.value, waves.map { it.progress.value }, Modifier.size(30.dp, 22.dp))
                }
            }
        }
    }
}

@Composable
private fun FlowChevronCanvas(
    side: Int,
    color: Color,
    leadProgress: Float,
    waveProgresses: List<Float>,
    modifier: Modifier,
) {
    val path = remember { Path() }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val strokeWidth = (h * 0.145f).coerceAtLeast(1.8.dp.toPx())
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val chevronW = h * 0.44f
        val topY = h * 0.14f
        val botY = h * 0.86f
        val midY = h * 0.5f
        val restX = w - chevronW - strokeWidth
        val travel = w * 0.44f
        val shadowDy = (h * 0.06f).coerceAtMost(1.6.dp.toPx())

        scale(side.toFloat(), 1f) {
            // Trailing chevrons gliding smoothly into the lead chevron on consecutive taps.
            for (p in waveProgresses) {
                val alpha = when {
                    p < 0.25f -> (p / 0.25f) * 0.62f
                    p < 0.82f -> 0.62f + ((p - 0.25f) / 0.57f) * 0.33f
                    else -> ((1f - p) / 0.18f).coerceIn(0f, 1f) * 0.95f
                }
                val x = restX - travel * (1f - p)
                drawSingleChevron(path, x, topY, midY, botY, chevronW, shadowDy, color, alpha, stroke)
            }
            // Lead chevron glides smoothly into place on first tap and rests crisp white.
            val leadX = restX - travel * 0.55f * (1f - leadProgress)
            drawSingleChevron(path, leadX, topY, midY, botY, chevronW, shadowDy, color, leadProgress.coerceIn(0f, 1f), stroke)
        }
    }
}

private fun DrawScope.drawSingleChevron(
    path: Path,
    x: Float,
    topY: Float,
    midY: Float,
    botY: Float,
    chevronW: Float,
    shadowDy: Float,
    color: Color,
    alpha: Float,
    stroke: Stroke,
) {
    if (alpha <= 0.01f) return
    path.reset()
    path.moveTo(x, topY + shadowDy)
    path.lineTo(x + chevronW, midY + shadowDy)
    path.lineTo(x, botY + shadowDy)
    drawPath(path, Color.Black.copy(alpha = 0.26f * alpha), style = stroke)

    path.reset()
    path.moveTo(x, topY)
    path.lineTo(x + chevronW, midY)
    path.lineTo(x, botY)
    drawPath(path, color.copy(alpha = alpha), style = stroke)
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
            val flowLead = remember { Animatable(1f) }
            val flowWave = remember { Animatable(1f) }
            val arcFade = remember { Animatable(1f) }

            LaunchedEffect(active, seconds, previewTick) {
                if (!active) {
                    flowLead.snapTo(1f)
                    flowWave.snapTo(1f)
                    arcFade.snapTo(1f)
                    return@LaunchedEffect
                }
                if (style == SeekStyle.Flow) {
                    flowWave.snapTo(1f)
                    flowLead.snapTo(0f)
                    flowLead.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
                    delay(140)
                    flowWave.snapTo(0f)
                    flowWave.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
                } else {
                    arcFade.snapTo(0.45f)
                    arcFade.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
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
                // Mini dark player frame preview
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
                        // True curved half-moon side arc matching the real 1.8.0 player ripple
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
                        // Clean YouTube "Поток" preview on the right half of the mini frame
                        Row(
                            Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "+$seconds",
                                style = Type.Label.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                color = if (active) Color.White else Nf.TextDim,
                            )
                            val waveList = if (flowWave.value < 0.99f) listOf(flowWave.value) else emptyList()
                            FlowChevronCanvas(
                                side = 1,
                                color = if (active) Color.White else Nf.TextDim,
                                leadProgress = flowLead.value,
                                waveProgresses = waveList,
                                modifier = Modifier.size(18.dp, 13.dp),
                            )
                        }
                    }

                    // Tiny subtle player timeline at bottom of the mini frame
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
                    if (style == SeekStyle.Arc) "Классическая" else "Как в YouTube",
                    style = Type.Caption,
                    color = if (active) accent else Nf.TextMute,
                    maxLines = 1,
                )
            }
        }
    }
}
