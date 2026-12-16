package app.neifur.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Fixed, symmetric anchor point for each seek feedback style so the indicator never jumps around the video.
 */
internal fun seekAnchor(style: SeekStyle, side: Int, width: Float, height: Float): Offset = when (style) {
    SeekStyle.Pill -> Offset(width * 0.5f, height * 0.27f)
    SeekStyle.Arc -> Offset(width * (0.5f + side * 0.32f), height * 0.5f)
    SeekStyle.Flow -> Offset(width * (0.5f + side * 0.25f), height * 0.5f)
}

@Composable
internal fun SeekFeedback(burst: SeekBurst?, style: SeekStyle) {
    var last by remember { mutableStateOf<SeekBurst?>(null) }
    LaunchedEffect(burst) { if (burst != null) last = burst }
    val shown = burst ?: last ?: return
    AnimatedVisibility(
        visible = burst != null,
        enter = fadeIn(tween(110)),
        exit = fadeOut(tween(240)),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = shown.side
            val anchor = seekAnchor(style, side, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
            if (style == SeekStyle.Arc) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.36f)
                        .align(if (side < 0) Alignment.CenterStart else Alignment.CenterEnd)
                        .graphicsLayer { scaleX = -side.toFloat() }
                        .clipToBounds()
                        .drawWithCache {
                            val radius = maxOf(size.width * 1.65f, size.height * 0.95f)
                            val center = Offset(size.width - radius, size.height * 0.5f)
                            val brush = Brush.radialGradient(
                                listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f)),
                                center,
                                radius,
                            )
                            onDrawBehind {
                                drawCircle(brush, radius, center)
                                drawCircle(Color.White.copy(alpha = 0.10f), radius, center, style = Stroke(1.dp.toPx()))
                            }
                        },
                )
            }

            val pop = remember { Animatable(1f) }
            LaunchedEffect(shown.at) {
                pop.snapTo(1.08f)
                pop.animateTo(1f, tween(160, easing = FastOutSlowInEasing))
            }
            val clock = rememberInfiniteTransition(label = "seek")
            val phase by clock.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(640, easing = LinearEasing)),
                label = "seek-arrows",
            )
            val label = (if (side < 0) "−" else "+") + shown.seconds
            val capsule = style == SeekStyle.Pill
            val flow = style == SeekStyle.Flow
            val containerMod = when {
                capsule -> Modifier
                    .clip(CircleShape)
                    .background(Color(0xE611121A))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 9.dp)
                flow -> Modifier
                    .drawBehind {
                        // Subtle radial scrim keeps white YouTube-style label legible over bright anime scenes.
                        val r = maxOf(size.width, size.height) * 0.82f
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color.Black.copy(alpha = 0.34f), Color.Transparent),
                                center = center,
                                radius = r,
                            ),
                            radius = r,
                            center = center,
                        )
                    }
                    .padding(horizontal = 18.dp, vertical = 12.dp)
                else -> Modifier
            }
            val accent = if (capsule) Nf.Violet else Color.White

            Box(
                Modifier
                    .layout { measurable, bounds ->
                        val item = measurable.measure(bounds.copy(minWidth = 0, minHeight = 0))
                        layout(bounds.maxWidth, bounds.maxHeight) {
                            item.place((anchor.x - item.width / 2f).roundToInt(), (anchor.y - item.height / 2f).roundToInt())
                        }
                    }
                    .then(containerMod),
            ) {
                @Composable
                fun number() {
                    Text(
                        text = if (flow) label else "$label с",
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        style = Type.Title.copy(
                            fontSize = if (capsule) 17.sp else if (flow) 24.sp else 22.sp,
                            lineHeight = if (capsule) 22.sp else 28.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                            shadow = Shadow(Color.Black.copy(alpha = 0.65f), Offset(0f, 2f), 10f),
                        ),
                        modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                    )
                }

                @Composable
                fun arrows() {
                    SeekArrows(
                        side = side,
                        color = accent,
                        modifier = Modifier.size(
                            width = if (capsule) 26.dp else if (flow) 36.dp else 38.dp,
                            height = if (capsule) 15.dp else if (flow) 18.dp else 20.dp,
                        ),
                        phase = { phase },
                    )
                }

                if (style == SeekStyle.Arc) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        arrows()
                        number()
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (capsule) 8.dp else 12.dp),
                    ) {
                        if (side < 0) arrows()
                        number()
                        if (side > 0) arrows()
                    }
                }
            }
        }
    }
}

/**
 * Draws 3 cascading chevrons using a single continuous [Path] per chevron (StrokeJoin.Round + StrokeCap.Round),
 * completely eliminating alpha-blending vertex dots while gliding smoothly in the seek direction.
 */
@Composable
private fun SeekArrows(side: Int, color: Color, modifier: Modifier, phase: () -> Float) {
    val path = remember { Path() }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val strokeWidth = (h * 0.16f).coerceAtLeast(1.6.dp.toPx())
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val shadowOffsetY = (h * 0.07f).coerceAtMost(1.8.dp.toPx())
        val p = phase()
        val chevronW = w * 0.21f
        val topY = h * 0.16f
        val botY = h * 0.84f
        val midY = h * 0.5f

        scale(side.toFloat(), 1f) {
            repeat(3) { i ->
                // Smooth traveling wave from arrow 0 -> 1 -> 2 in the seek direction.
                val shifted = ((p - i * 0.22f) % 1f + 1f) % 1f
                val wave = if (shifted < 0.65f) sin((shifted / 0.65f) * PI).toFloat() else 0f
                val alpha = 0.22f + 0.78f * wave
                val glideX = w * 0.055f * wave
                val x = w * (0.08f + i * 0.29f) + glideX

                path.reset()
                path.moveTo(x, topY + shadowOffsetY)
                path.lineTo(x + chevronW, midY + shadowOffsetY)
                path.lineTo(x, botY + shadowOffsetY)
                drawPath(path, Color.Black.copy(alpha = 0.28f * alpha), style = stroke)

                path.reset()
                path.moveTo(x, topY)
                path.lineTo(x + chevronW, midY)
                path.lineTo(x, botY)
                drawPath(path, color.copy(alpha = alpha), style = stroke)
            }
        }
    }
}

@Composable
internal fun SeekStylePicker(current: SeekStyle, seconds: Int, onPick: (SeekStyle) -> Unit) {
    var preview by remember { mutableIntStateOf(0) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SeekStyle.entries.forEach { style ->
            val active = style == current
            val accent = Nf.Violet
            val shape = RoundedCornerShape(15.dp)
            val border by animateColorAsState(if (active) accent else Nf.Line, label = "seek-border")
            val pulse = remember { Animatable(0f) }
            LaunchedEffect(active, seconds, preview) {
                pulse.snapTo(0f)
                if (active) pulse.animateTo(2f, tween(1280, easing = LinearEasing))
            }
            Column(
                Modifier
                    .weight(1f)
                    .semantics { selected = active }
                    .pressable(0.96f) { preview++; onPick(style) }
                    .clip(shape)
                    .background(Nf.Ink)
                    .background(if (active) accent.copy(alpha = 0.12f) else Color.Transparent)
                    .border(1.dp, border, shape)
                    .padding(vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val ink = if (active) accent else Nf.TextDim
                Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
                    val pill = style == SeekStyle.Pill
                    val arc = style == SeekStyle.Arc
                    if (arc) {
                        Box(
                            Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .fillMaxWidth(0.72f)
                                .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
                                .background(ink.copy(alpha = 0.13f)),
                        )
                    }
                    val chip = if (pill) {
                        Modifier
                            .clip(CircleShape)
                            .background(Nf.SurfaceHi)
                            .border(1.dp, Nf.Line, CircleShape)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    } else {
                        Modifier
                    }
                    Row(
                        chip.then(if (arc) Modifier.padding(start = 16.dp) else Modifier),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (arc) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                SeekArrows(1, ink, Modifier.size(19.dp, 10.dp)) { pulse.value % 1f }
                                Text("+$seconds с", style = Type.Caption, color = Nf.Text)
                            }
                        } else {
                            Text(if (pill) "+$seconds с" else "+$seconds", style = Type.Caption, color = Nf.Text)
                            SeekArrows(1, ink, Modifier.size(18.dp, 10.dp)) { pulse.value % 1f }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(style.title, style = Type.Caption, color = ink, maxLines = 1)
            }
        }
    }
}
