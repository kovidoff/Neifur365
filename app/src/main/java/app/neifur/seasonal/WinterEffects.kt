package app.neifur.seasonal

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.neifur.ui.Nf
import app.neifur.ui.NfMotion
import app.neifur.ui.Type
import app.neifur.ui.pressable
import app.neifur.ui.rememberNfHaptics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
private fun rememberAnimationsEnabled(): Boolean {
    val ctx = LocalContext.current
    return remember(ctx) {
        val scale = runCatching {
            Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        scale > 0f
    }
}

/**
 * Lightweight pre-allocated particle snowfall driven by [withFrameNanos] with zero per-frame allocations.
 */
@Composable
fun SnowfallOverlay(
    modifier: Modifier = Modifier,
    count: Int = 24,
    maxAlpha: Float = 0.62f,
    fadeOutBottom: Boolean = true,
    active: Boolean = true,
) {
    val animEnabled = rememberAnimationsEnabled()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val x = remember(count) { FloatArray(count) }
    val y = remember(count) { FloatArray(count) }
    val radiusDp = remember(count) { FloatArray(count) }
    val speed = remember(count) { FloatArray(count) }
    val phase = remember(count) { FloatArray(count) }
    val alpha = remember(count) { FloatArray(count) }
    val driftAmp = remember(count) { FloatArray(count) }
    val isCrystal = remember(count) { BooleanArray(count) }

    remember(count, maxAlpha) {
        val rng = Random(202612)
        for (i in 0 until count) {
            x[i] = rng.nextFloat()
            y[i] = rng.nextFloat()
            val depth = 0.35f + rng.nextFloat() * 0.65f
            radiusDp[i] = 1.1f + depth * 2.0f
            speed[i] = 0.032f + depth * 0.052f
            phase[i] = rng.nextFloat() * (2f * PI.toFloat())
            alpha[i] = (0.25f + depth * 0.75f) * maxAlpha
            driftAmp[i] = 0.008f + rng.nextFloat() * 0.016f
            isCrystal[i] = depth > 0.80f && i % 2 == 0
        }
        true
    }

    var frameTick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(animEnabled, active, count, lifecycle) {
        if (!animEnabled || !active) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNs = 0L
            while (true) {
                withFrameNanos { now ->
                    if (lastNs != 0L) {
                        val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        for (i in 0 until count) {
                            var ny = y[i] + speed[i] * dt
                            if (ny > 1.04f) ny -= 1.08f
                            y[i] = ny
                            phase[i] += dt * 1.35f
                        }
                        frameTick = now
                    }
                    lastNs = now
                }
            }
        }
    }

    val snowTint = Color(0xFFEAF4FF)
    Canvas(modifier) {
        if (!active) return@Canvas
        @Suppress("UNUSED_EXPRESSION")
        frameTick
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        for (i in 0 until count) {
            val py = y[i]
            val bottomFade = if (fadeOutBottom && py > 0.70f) ((1f - py) / 0.30f).coerceIn(0f, 1f) else 1f
            val topFade = if (py < 0.08f) (py / 0.08f).coerceIn(0f, 1f) else 1f
            val a = (alpha[i] * bottomFade * topFade).coerceIn(0f, 0.9f)
            if (a > 0.01f) {
                val px = ((x[i] + sin(phase[i]) * driftAmp[i]) * w).coerceIn(0f, w)
                val cy = py * h
                val r = radiusDp[i].dp.toPx()
                if (isCrystal[i]) {
                    val cr = r * 1.45f
                    drawCircle(snowTint.copy(alpha = a * 0.28f), cr * 1.15f, Offset(px, cy))
                    val strokeW = 1.dp.toPx()
                    for (k in 0 until 3) {
                        val ang = phase[i] * 0.25f + k * (PI.toFloat() / 3f)
                        val dx = cos(ang) * cr
                        val dy = sin(ang) * cr
                        drawLine(
                            color = snowTint.copy(alpha = a),
                            start = Offset(px - dx, cy - dy),
                            end = Offset(px + dx, cy + dy),
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round,
                        )
                    }
                } else {
                    drawCircle(
                        color = snowTint.copy(alpha = a),
                        radius = r,
                        center = Offset(px, cy),
                    )
                }
            }
        }
    }
}

/**
 * Delicate hairline garland with 7 soft breathing bulbs along the top of the Account card.
 */
@Composable
fun FestiveGarlandBar(modifier: Modifier = Modifier) {
    val animEnabled = rememberAnimationsEnabled()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animEnabled, lifecycle) {
        if (!animEnabled) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNs = 0L
            while (true) {
                withFrameNanos { now ->
                    if (lastNs != 0L) {
                        val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        phase = (phase + dt * (2f * PI.toFloat() / 4.2f)) % (2f * PI.toFloat())
                    }
                    lastNs = now
                }
            }
        }
    }

    val line = Nf.Line
    val bulbs = remember {
        listOf(
            Color(0xFFFFD166),
            Color(0xFF7CE8FF),
            Color(0xFFFF6B9A),
            Color(0xFF5CF2B0),
            Color(0xFFFFD166),
            Color(0xFF9B7BFF),
            Color(0xFF7CE8FF),
        )
    }
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val w = size.width
        val h = size.height
        val wire = Path().apply {
            moveTo(0f, 2f)
            val segments = bulbs.size + 1
            val step = w / segments
            for (i in 0 until segments) {
                val x1 = i * step
                val x2 = (i + 1) * step
                val mx = (x1 + x2) * 0.5f
                quadraticTo(mx, h * 0.55f, x2, 2f)
            }
        }
        drawPath(wire, line.copy(alpha = 0.55f), style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round))
        val step = w / (bulbs.size + 1)
        bulbs.forEachIndexed { idx, color ->
            val bx = (idx + 1) * step
            val by = h * 0.34f
            val pulse = 0.55f + 0.45f * sin(phase + idx * 0.95f)
            drawCircle(color.copy(alpha = 0.22f * pulse), 6.5.dp.toPx(), Offset(bx, by))
            drawCircle(color.copy(alpha = 0.88f * pulse), 2.3.dp.toPx(), Offset(bx, by))
        }
    }
}

/**
 * Crisp vector mini Santa hat perched over the 'n' in Wordmark.
 */
@Composable
fun WinterWordmarkHat(big: Boolean, modifier: Modifier = Modifier) {
    val hatRed = Color(0xFFE63956)
    val hatShadow = Color(0xFFB7243D)
    val furWhite = Color(0xFFF6F8FF)
    val w = if (big) 32.dp else 16.dp
    val h = if (big) 24.dp else 12.dp
    Canvas(modifier.size(w, h)) {
        val sw = size.width
        val sh = size.height
        val body = Path().apply {
            moveTo(sw * 0.14f, sh * 0.72f)
            quadraticTo(sw * 0.32f, sh * 0.08f, sw * 0.78f, sh * 0.22f)
            quadraticTo(sw * 0.62f, sh * 0.52f, sw * 0.76f, sh * 0.74f)
            close()
        }
        drawPath(body, Brush.linearGradient(listOf(hatRed, hatShadow), Offset(0f, 0f), Offset(sw, sh)))
        // Fluffy cuff
        drawLine(
            color = furWhite,
            start = Offset(sw * 0.12f, sh * 0.76f),
            end = Offset(sw * 0.78f, sh * 0.76f),
            strokeWidth = sh * 0.28f,
            cap = StrokeCap.Round,
        )
        // Pom-pom
        drawCircle(
            color = furWhite,
            radius = sh * 0.19f,
            center = Offset(sw * 0.84f, sh * 0.26f),
        )
    }
}

/**
 * Celebration modal for New Year's Eve / Jan 1–3 (or manual preview from Labs).
 */
@Composable
fun NewYearCelebrationOverlay(
    visible: Boolean,
    year: Int,
    profileName: String? = null,
    canOpenWrapped: Boolean,
    onOpenWrapped: () -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = visible, onBack = onDismiss)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(NfMotion.Medium)) + scaleIn(tween(NfMotion.Medium, easing = NfMotion.EaseEmphasized), initialScale = 0.94f),
        exit = fadeOut(tween(NfMotion.Fast)) + scaleOut(tween(NfMotion.Fast), targetScale = 0.96f),
    ) {
        val animEnabled = rememberAnimationsEnabled()
        val haptics = rememberNfHaptics()
        val roll = remember(visible, year) { Animatable(if (animEnabled) 0f else 1f) }
        val glowPulse = remember(visible, year) { Animatable(if (animEnabled) 0f else 0.25f) }

        LaunchedEffect(visible, year, animEnabled) {
            if (!visible) return@LaunchedEffect
            if (!animEnabled) {
                roll.snapTo(1f)
                glowPulse.snapTo(0.25f)
                return@LaunchedEffect
            }
            roll.snapTo(0f)
            glowPulse.snapTo(0f)
            delay(620)
            haptics.tick()
            roll.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 220f))
            haptics.confirm()
            glowPulse.animateTo(1f, tween(220))
            glowPulse.animateTo(0.25f, tween(520))
        }

        val prevStr = remember(year) { (year - 1).toString() }
        val nextStr = remember(year) { year.toString() }
        val commonPrefixLen = remember(prevStr, nextStr) {
            val lim = minOf(prevStr.length, nextStr.length)
            var idx = 0
            while (idx < lim && prevStr[idx] == nextStr[idx]) idx++
            idx
        }
        val fixedPrefix = nextStr.substring(0, commonPrefixLen)
        val oldSuffix = prevStr.substring(commonPrefixLen)
        val newSuffix = nextStr.substring(commonPrefixLen)

        val accent = Nf.Violet
        val accentEnd = Nf.AccentEnd
        val gold = Nf.Amber
        val neutralText = Nf.Text
        val yearColor = lerp(neutralText, gold, roll.value.coerceIn(0f, 1f))
        val firstName = profileName?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() }
        val density = LocalDensity.current

        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xD805050A))
                .clickable(remember { MutableInteractionSource() }, indication = null) { onDismiss() }
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            SnowfallOverlay(
                modifier = Modifier.fillMaxSize(),
                count = 16,
                maxAlpha = 0.34f,
                fadeOutBottom = true,
            )

            Column(
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Nf.Surface)
                    .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(28.dp))
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.25f), accentEnd.copy(alpha = 0.2f))))
                        .border(1.dp, accent.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = gold, modifier = Modifier.size(28.dp))
                }

                Spacer(Modifier.height(14.dp))
                val yearStyle = Type.Hero.copy(fontSize = 38.sp, lineHeight = 44.sp, fontFeatureSettings = "tnum")
                val glowA = gold
                Box(
                    Modifier
                        .drawBehind {
                            val g = glowPulse.value.coerceIn(0f, 1f)
                            if (g > 0.01f) {
                                val r = size.maxDimension * (0.65f + 0.25f * g)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        0f to glowA.copy(alpha = 0.28f * g),
                                        0.55f to accent.copy(alpha = 0.10f * g),
                                        1f to Color.Transparent,
                                        center = center,
                                        radius = r,
                                    ),
                                    radius = r,
                                    center = center,
                                )
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (fixedPrefix.isNotEmpty()) {
                            Text(fixedPrefix, style = yearStyle, color = yearColor)
                        }
                        Box(Modifier.clipToBounds(), contentAlignment = Alignment.Center) {
                            val rollPx = with(density) { 42.dp.toPx() }
                            val cam = 12f * density.density
                            val r = roll.value
                            if (oldSuffix.isNotEmpty() && r < 0.99f) {
                                Text(
                                    oldSuffix,
                                    style = yearStyle,
                                    color = yearColor,
                                    modifier = Modifier.graphicsLayer {
                                        translationY = -r * rollPx
                                        rotationX = r * 70f
                                        alpha = (1f - r * 1.25f).coerceIn(0f, 1f)
                                        cameraDistance = cam
                                    },
                                )
                            }
                            if (newSuffix.isNotEmpty()) {
                                Text(
                                    newSuffix,
                                    style = yearStyle,
                                    color = yearColor,
                                    modifier = Modifier.graphicsLayer {
                                        translationY = (1f - r) * rollPx
                                        rotationX = -(1f - r) * 70f
                                        alpha = ((r - 0.10f) / 0.90f).coerceIn(0f, 1f)
                                        cameraDistance = cam
                                    },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    if (firstName != null) "С\u00A0Новым годом, $firstName!" else "С\u00A0Новым\u00A0$year\u00A0годом!",
                    style = Type.Display.copy(fontSize = 22.sp, lineBreak = LineBreak.Heading),
                    color = neutralText,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Пусть в\u00A0новом году будет больше уютных вечеров, любимых историй и\u00A0тайтлов на\u00A010\u00A0из\u00A010.",
                    style = Type.Body.copy(lineBreak = LineBreak.Paragraph),
                    color = Nf.TextDim,
                    textAlign = TextAlign.Center,
                )

                if (canOpenWrapped) {
                    Spacer(Modifier.height(20.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(accent, accentEnd)))
                            .pressable(0.96f, onClick = onOpenWrapped)
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.AcUnit, null, tint = Nf.Ink, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Открыть Итоги\u00A0${year - 1}",
                            style = Type.Title.copy(fontSize = 15.sp),
                            color = Nf.Ink,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(CircleShape)
                        .background(Nf.Ink.copy(alpha = 0.6f))
                        .border(1.dp, Nf.Line, CircleShape)
                        .pressable(0.96f, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Продолжить", style = Type.Label, color = Nf.Text)
                }
            }
        }
    }
}
