package app.neifur.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.neifur.data.SeekStyle
import app.neifur.ui.Nf
import app.neifur.ui.Type
import app.neifur.ui.pressable
import kotlin.math.abs
import kotlin.math.roundToInt

// Keep the anchor fixed throughout a burst. Move away from a thumb resting over the label.
internal fun seekAnchor(style: SeekStyle, side: Int, touch: Offset, width: Float, height: Float, density: Float): Offset {
    if (style == SeekStyle.Pill) return Offset(width / 2, height * 0.32f)
    val x = width * (0.5f + side * if (style == SeekStyle.Arc) 0.29f else 0.25f)
    val y = height / 2
    if (!touch.isSpecified || abs(touch.x - x) > 84 * density || abs(touch.y - y) > 68 * density) return Offset(x, y)
    val clearance = minOf(height * 0.22f, 90 * density)
    return Offset(x, y + if (touch.y < y) clearance else -clearance)
}

@Composable
internal fun SeekFeedback(burst: SeekBurst?, style: SeekStyle, touch: Offset) {
    var last by remember { mutableStateOf<SeekBurst?>(null) }
    LaunchedEffect(burst) { if (burst != null) last = burst }
    val shown = burst ?: last ?: return
    AnimatedVisibility(burst != null, enter = fadeIn(tween(100)), exit = fadeOut(tween(210))) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = shown.side
            val anchor = seekAnchor(style, side, touch, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), LocalDensity.current.density)
            if (style == SeekStyle.Arc) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(.37f)
                    .align(if (side < 0) Alignment.CenterStart else Alignment.CenterEnd)
                    .graphicsLayer { scaleX = -side.toFloat() }
                    .clipToBounds()
                    .drawWithCache {
                        val radius = maxOf(size.width * 1.65f, size.height * .95f)
                        val center = Offset(size.width - radius, size.height * .5f)
                        val brush = Brush.radialGradient(listOf(Color.White.copy(.34f), Color.White.copy(.13f)), center, radius)
                        onDrawBehind {
                            drawCircle(brush, radius, center)
                            drawCircle(Color.White.copy(.12f), radius, center, style = Stroke(1.dp.toPx()))
                        }
                    })
            }
            val pop = remember { Animatable(1f) }
            LaunchedEffect(shown.at) {
                pop.snapTo(1.09f)
                pop.animateTo(1f, tween(170, easing = FastOutSlowInEasing))
            }
            val clock = rememberInfiniteTransition(label = "seek")
            val phase by clock.animateFloat(0f, 1f, infiniteRepeatable(tween(530, easing = LinearEasing)), label = "arrows")
            val label = (if (side < 0) "−" else "+") + shown.seconds
            val capsule = style == SeekStyle.Pill
            val plate = if (capsule) Modifier.clip(CircleShape).background(Color(0xE613131C))
                .border(1.dp, Color.White.copy(.22f), CircleShape).padding(horizontal = 17.dp, vertical = 10.dp)
            else Modifier
            val accent = if (capsule) Nf.Violet else Color.White
            Box(Modifier.layout { measurable, bounds ->
                val item = measurable.measure(bounds.copy(minWidth = 0, minHeight = 0))
                layout(bounds.maxWidth, bounds.maxHeight) {
                    item.place((anchor.x - item.width / 2f).roundToInt(), (anchor.y - item.height / 2f).roundToInt())
                }
            }.then(plate)) {
                @Composable fun number() {
                    Text(if (style == SeekStyle.Flow) label else "$label с",
                        color = Color.White, maxLines = 1, softWrap = false,
                        style = Type.Title.copy(fontSize = if (capsule) 18.sp else 23.sp, lineHeight = 29.sp,
                            fontFeatureSettings = "tnum", shadow = Shadow(Color.Black, Offset(0f, 2f), 8f)),
                        modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value })
                }
                @Composable fun arrows() {
                    SeekArrows(side, accent, Modifier.size(if (capsule) 27.dp else 39.dp, if (capsule) 17.dp else 23.dp)) { phase }
                }
                if (style == SeekStyle.Arc) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        arrows()
                        number()
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (capsule) 8.dp else 15.dp)) {
                        if (side < 0) arrows()
                        number()
                        if (side > 0) arrows()
                    }
                }
            }
        }
    }
}

@Composable
private fun SeekArrows(side: Int, color: Color, modifier: Modifier, phase: () -> Float) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = h * .14f
        val p = phase()
        scale(side.toFloat(), 1f) {
            repeat(3) { i ->
                val light = (1f - abs((p * 4 - i + 6) % 4 - 2) / 1.45f).coerceIn(0f, 1f)
                val x = w * (.08f + i * .29f + .035f * light)
                val tip = Offset(x + .22f * w, center.y)
                repeat(2) { half ->
                    val tail = Offset(x, h * if (half == 0) .15f else .85f)
                    drawLine(Color.Black.copy(.35f), tail, tip, stroke * 1.55f, StrokeCap.Round)
                    drawLine(color.copy(alpha = .33f + .67f * light), tail, tip, stroke, StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
internal fun SeekStylePicker(current: SeekStyle, seconds: Int, onPick: (SeekStyle) -> Unit) {
    var preview by remember { mutableIntStateOf(0) }
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        SeekStyle.entries.forEach { style ->
            val active = style == current
            val accent = Nf.Violet
            val shape = RoundedCornerShape(15.dp)
            val border by animateColorAsState(if (active) accent else Nf.Line, label = "seek-border")
            val pulse = remember { Animatable(0f) }
            LaunchedEffect(active, seconds, preview) {
                pulse.snapTo(0f)
                if (active) pulse.animateTo(2f, tween(1050, easing = LinearEasing))
            }
            Column(Modifier.weight(1f).semantics { selected = active }.pressable(.96f) { preview++; onPick(style) }
                .clip(shape).background(Nf.Ink).background(if (active) accent.copy(.12f) else Color.Transparent)
                .border(1.dp, border, shape).padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val ink = if (active) accent else Nf.TextDim
                Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
                    val pill = style == SeekStyle.Pill
                    val arc = style == SeekStyle.Arc
                    if (arc) Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.72f)
                        .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)).background(ink.copy(.13f)))
                    val chip = if (pill) Modifier.clip(CircleShape).background(Nf.SurfaceHi)
                        .border(1.dp, Nf.Line, CircleShape).padding(horizontal = 7.dp, vertical = 3.dp) else Modifier
                    Row(chip.then(if (arc) Modifier.padding(start = 16.dp) else Modifier),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (arc) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            SeekArrows(1, ink, Modifier.size(19.dp, 11.dp)) { pulse.value % 1f }
                            Text("+$seconds с", style = Type.Caption, color = Nf.Text)
                        } else {
                            Text("+$seconds", style = Type.Caption, color = Nf.Text)
                            SeekArrows(1, ink, Modifier.size(18.dp, 11.dp)) { pulse.value % 1f }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(style.title, style = Type.Caption, color = ink, maxLines = 1)
            }
        }
    }
}
