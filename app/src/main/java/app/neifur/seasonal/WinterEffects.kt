package app.neifur.seasonal

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.neifur.ui.Nf
import app.neifur.ui.NfMotion
import app.neifur.ui.Type
import app.neifur.ui.pressable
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
    blizzardBoost: Boolean = false,
) {
    val animEnabled = rememberAnimationsEnabled()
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
    LaunchedEffect(animEnabled, count, blizzardBoost) {
        if (!animEnabled) return@LaunchedEffect
        var lastNs = 0L
        val mult = if (blizzardBoost) 2.7f else 1f
        while (true) {
            withFrameNanos { now ->
                if (lastNs != 0L) {
                    val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    for (i in 0 until count) {
                        var ny = y[i] + speed[i] * mult * dt
                        if (ny > 1.04f) ny -= 1.08f
                        y[i] = ny
                        phase[i] += dt * 1.35f * mult
                    }
                    frameTick = now
                }
                lastNs = now
            }
        }
    }

    val snowTint = Color(0xFFEAF4FF)
    Canvas(modifier) {
        @Suppress("UNUSED_EXPRESSION")
        frameTick
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val boostA = if (blizzardBoost) 1.25f else 1f
        for (i in 0 until count) {
            val py = y[i]
            val bottomFade = if (fadeOutBottom && py > 0.70f) ((1f - py) / 0.30f).coerceIn(0f, 1f) else 1f
            val topFade = if (py < 0.08f) (py / 0.08f).coerceIn(0f, 1f) else 1f
            val a = (alpha[i] * bottomFade * topFade * boostA).coerceIn(0f, 0.9f)
            if (a > 0.01f) {
                val drift = if (blizzardBoost) driftAmp[i] * 2.2f else driftAmp[i]
                val px = ((x[i] + sin(phase[i]) * drift) * w).coerceIn(0f, w)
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
 * Playful outward burst of frosty flakes when tapping the Winter Wordmark on Home.
 */
@Composable
fun SnowBurstOverlay(
    trigger: Int,
    originXFraction: Float = 0.18f,
    originYFraction: Float = 0.08f,
    modifier: Modifier = Modifier,
) {
    if (trigger <= 0) return
    val animEnabled = rememberAnimationsEnabled()
    if (!animEnabled) return

    val count = 18
    val angles = remember { FloatArray(count) }
    val speeds = remember { FloatArray(count) }
    val radii = remember { FloatArray(count) }
    val colors = remember { IntArray(count) }

    var progress by remember { mutableLongStateOf(-1L) }
    var elapsedSec = remember { FloatArray(1) }

    LaunchedEffect(trigger) {
        val rng = Random(trigger * 9973)
        for (i in 0 until count) {
            angles[i] = (i.toFloat() / count) * (2f * PI.toFloat()) + (rng.nextFloat() - 0.5f) * 0.35f
            speeds[i] = 90f + rng.nextFloat() * 170f
            radii[i] = 1.6f + rng.nextFloat() * 2.2f
            colors[i] = i % 3
        }
        elapsedSec[0] = 0f
        var lastNs = 0L
        while (elapsedSec[0] < 1.1f) {
            withFrameNanos { now ->
                if (lastNs != 0L) {
                    elapsedSec[0] += ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                }
                lastNs = now
                progress = now
            }
        }
        progress = -1L
    }

    if (progress < 0L) return

    val accent = Nf.Violet
    val accentEnd = Nf.AccentEnd
    val ice = Color(0xFFE7F5FF)

    Canvas(modifier) {
        @Suppress("UNUSED_EXPRESSION")
        progress
        val t = (elapsedSec[0] / 1.1f).coerceIn(0f, 1f)
        val alpha = if (t < 0.2f) t / 0.2f else ((1f - t) / 0.8f).coerceIn(0f, 1f)
        if (alpha <= 0.01f) return@Canvas
        val ox = size.width * originXFraction
        val oy = size.height * originYFraction
        val easeOut = 1f - (1f - t) * (1f - t)
        for (i in 0 until count) {
            val dist = speeds[i].dp.toPx() * easeOut * 0.72f
            val gravity = 46.dp.toPx() * t * t
            val cx = ox + cos(angles[i]) * dist
            val cy = oy + sin(angles[i]) * dist + gravity
            val c = when (colors[i]) {
                0 -> ice
                1 -> accent
                else -> accentEnd
            }
            drawCircle(c.copy(alpha = alpha * 0.9f), radii[i].dp.toPx(), Offset(cx, cy))
        }
    }
}

/**
 * Delicate hairline garland with 7 soft breathing bulbs along the top of the Account card.
 */
@Composable
fun FestiveGarlandBar(modifier: Modifier = Modifier) {
    val animEnabled = rememberAnimationsEnabled()
    val phase = if (animEnabled) {
        val tr = rememberInfiniteTransition(label = "garland")
        tr.animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
            label = "garland-phase",
        ).value
    } else {
        0f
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
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(NfMotion.Medium)) + scaleIn(tween(NfMotion.Medium, easing = NfMotion.EaseEmphasized), initialScale = 0.94f),
        exit = fadeOut(tween(NfMotion.Fast)) + scaleOut(tween(NfMotion.Fast), targetScale = 0.96f),
    ) {
        val animEnabled = rememberAnimationsEnabled()
        val burstCount = 4
        val sparksPerBurst = 18
        val burstX = remember { floatArrayOf(0.20f, 0.80f, 0.32f, 0.72f) }
        val burstY = remember { floatArrayOf(0.22f, 0.26f, 0.74f, 0.72f) }
        val burstPhase = remember { floatArrayOf(0.0f, 0.35f, 0.68f, 0.18f) }
        val sparkAngle = remember { FloatArray(burstCount * sparksPerBurst) }
        val sparkSpeed = remember { FloatArray(burstCount * sparksPerBurst) }
        val sparkRadius = remember { FloatArray(burstCount * sparksPerBurst) }
        val sparkColorIdx = remember { IntArray(burstCount * sparksPerBurst) }

        remember {
            val rng = Random(2027)
            for (b in 0 until burstCount) {
                for (s in 0 until sparksPerBurst) {
                    val idx = b * sparksPerBurst + s
                    sparkAngle[idx] = (s.toFloat() / sparksPerBurst) * (2f * PI.toFloat()) + (rng.nextFloat() - 0.5f) * 0.25f
                    sparkSpeed[idx] = 65f + rng.nextFloat() * 85f
                    sparkRadius[idx] = 1.5f + rng.nextFloat() * 2.0f
                    sparkColorIdx[idx] = (b + s) % 4
                }
            }
            true
        }

        val elapsedSec = remember { FloatArray(1) }
        var tick by remember { mutableLongStateOf(0L) }
        var shownYear by remember(visible, year) { androidx.compose.runtime.mutableIntStateOf(year - 1) }

        LaunchedEffect(visible, year) {
            if (visible) {
                shownYear = year - 1
                delay(420)
                shownYear = year
            }
        }

        LaunchedEffect(visible, animEnabled) {
            if (!visible || !animEnabled) return@LaunchedEffect
            elapsedSec[0] = 0f
            var lastNs = 0L
            while (true) {
                withFrameNanos { now ->
                    if (lastNs != 0L) {
                        val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        elapsedSec[0] += dt
                        tick = now
                    }
                    lastNs = now
                }
            }
        }

        val accent = Nf.Violet
        val accentEnd = Nf.AccentEnd
        val gold = Nf.Amber
        val mint = Nf.Mint
        val ice = Color(0xFFEAF4FF)
        val firstName = profileName?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() }

        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xD405050A))
                .clickable(remember { MutableInteractionSource() }, indication = null) { onDismiss() }
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                @Suppress("UNUSED_EXPRESSION")
                tick
                val tGlobal = elapsedSec[0]
                val cycle = 2.4f
                for (b in 0 until burstCount) {
                    val local = ((tGlobal / cycle + burstPhase[b]) % 1f)
                    val easeOut = 1f - (1f - local) * (1f - local)
                    val alpha = if (local < 0.15f) local / 0.15f else ((1f - local) / 0.85f).coerceIn(0f, 1f)
                    if (alpha <= 0.02f) continue
                    val ox = burstX[b] * size.width
                    val oy = burstY[b] * size.height
                    for (s in 0 until sparksPerBurst) {
                        val idx = b * sparksPerBurst + s
                        val dist = sparkSpeed[idx].dp.toPx() * easeOut
                        val grav = 28.dp.toPx() * local * local
                        val px = ox + cos(sparkAngle[idx]) * dist
                        val py = oy + sin(sparkAngle[idx]) * dist + grav
                        val col = when (sparkColorIdx[idx]) {
                            0 -> gold
                            1 -> accent
                            2 -> accentEnd
                            else -> if (idx % 2 == 0) mint else ice
                        }
                        drawCircle(col.copy(alpha = alpha * 0.72f), sparkRadius[idx].dp.toPx(), Offset(px, py))
                    }
                }
            }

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
                AnimatedContent(
                    targetState = shownYear,
                    transitionSpec = {
                        (slideInVertically(tween(420, easing = NfMotion.EaseEmphasized)) { it / 2 } + fadeIn(tween(300))) togetherWith
                            (slideOutVertically(tween(260)) { -it / 2 } + fadeOut(tween(200)))
                    },
                    label = "ny-year",
                ) { yVal ->
                    Text(
                        "$yVal",
                        style = Type.Hero.copy(fontSize = 36.sp),
                        color = gold,
                    )
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    if (firstName != null) "С Новым годом, $firstName!" else "С Новым $year годом!",
                    style = Type.Display.copy(fontSize = 22.sp),
                    color = Nf.Text,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Пусть в новом году будет больше уютных вечеров, любимых озвучек и тайтлов на 10 из 10.",
                    style = Type.Body,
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
                        Text("Открыть Итоги 2026", style = Type.Title.copy(fontSize = 15.sp), color = Nf.Ink)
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
