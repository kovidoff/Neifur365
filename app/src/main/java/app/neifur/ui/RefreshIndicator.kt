package app.neifur.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.neifur.seasonal.LocalWinterActive

internal fun refreshSweep(distance: Float) = 360f * pullRefreshProgress(distance)

@Composable
internal fun RefreshIndicator(distance: Float, busy: Boolean, modifier: Modifier) {
    val haptics = rememberNfHaptics()
    var armed by remember { mutableStateOf(false) }
    var exiting by remember { mutableStateOf(false) }
    LaunchedEffect(busy, distance >= 1f, distance < .85f, distance <= .01f) {
        when {
            busy -> { armed = false; exiting = true }
            distance <= .01f -> { armed = false; exiting = false }
            distance < .85f -> armed = false
            distance >= 1f && !armed && !exiting -> { armed = true; haptics.tick() }
        }
    }
    val progress = if (busy) 1f else pullRefreshProgress(distance)
    if (progress <= 0f) return
    val accent = Nf.Violet
    val winter = LocalWinterActive.current
    val turning = busy || exiting
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(turning) {
        if (turning) {
            rotation.snapTo(0f)
            rotation.animateTo(360f, infiniteRepeatable(tween(950, easing = LinearEasing)))
        } else {
            rotation.snapTo(0f)
        }
    }
    val spin by animateFloatAsState(if (turning) 1f else 0f, tween(190), label = "refresh-ring")
    Box(
        modifier.size(44.dp).graphicsLayer {
            alpha = (progress * 2f).coerceAtMost(1f)
            scaleX = .76f + .24f * progress
            scaleY = scaleX
            translationY = -18.dp.toPx() * (1f - progress)
        }.shadow(8.dp, CircleShape).background(Nf.SurfaceHi, CircleShape)
            .border(1.dp, accent.copy(.15f + .25f * progress), CircleShape)
            .semantics { contentDescription = if (turning) "Обновление" else "Потяните для обновления" },
        contentAlignment = Alignment.Center,
    ) {
        // Both glyphs and the ring share the exact same pixel centre, including on fractional densities.
        Canvas(Modifier.size(33.dp)) {
            val r = size.minDimension / 2
            val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(accent.copy(.15f), r, style = stroke)
            val sweep = if (turning) 360f - 242f * spin else refreshSweep(distance)
            if (sweep >= 359.9f) drawCircle(accent, r, style = stroke)
            else drawArc(accent, -90f + rotation.value, sweep, false, style = stroke)
            rotate(if (turning) 180f + rotation.value else 180f * progress) {
                if (winter) snowGlyph(accent, r * .55f) else refreshGlyph(accent, r * .46f)
            }
        }
    }
}

private fun DrawScope.snowGlyph(tint: Color, radius: Float) {
    repeat(6) { arm ->
        rotate(arm * 60f) {
            val end = center - Offset(0f, radius)
            val joint = center - Offset(0f, radius * .53f)
            drawLine(tint, center, end, 1.55.dp.toPx(), StrokeCap.Round)
            for (sign in -1..1 step 2) {
                drawLine(tint, joint, joint + Offset(sign * .24f, -.21f) * radius, 1.35.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

private fun DrawScope.refreshGlyph(tint: Color, radius: Float) {
    val stroke = 1.9.dp.toPx()
    drawArc(tint, 45f, 315f, false, center - Offset(radius, radius),
        Size(radius * 2, radius * 2), style = Stroke(stroke, cap = StrokeCap.Round))
    val end = center + Offset(radius, 0f)
    for (sign in -1..1 step 2) {
        drawLine(tint, end, end + Offset(sign * .36f, -.34f) * radius, stroke, StrokeCap.Round)
    }
}
