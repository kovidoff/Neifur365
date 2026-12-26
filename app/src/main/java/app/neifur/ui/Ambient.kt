package app.neifur.ui

import android.content.Context
import android.os.Build
import android.util.LruCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// "Living light": artwork tints the interface around it, and floating chrome is glass that shows what's behind.

// --- colour of the artwork -------------------------------------------------------------------------

private val AccentCache = LruCache<String, Color>(256)

internal fun cachedPosterAccent(url: String?): Color? = url?.let { AccentCache.get(it) }

/** Pulls a readable accent out of the artwork: vivid enough to tint, light enough for dark surfaces. */
internal suspend fun posterAccent(ctx: Context, url: String): Color? = cachedPosterAccent(url)
    ?: withContext(Dispatchers.Default) {
        app.neifur.core.runCatchingCancellable {
            val res = SingletonImageLoader.get(ctx).execute(ImageRequest.Builder(ctx).data(url).size(112).allowHardware(false).build())
            val p = Palette.from(res.image!!.toBitmap()).generate()
            val sw = p.vibrantSwatch ?: p.lightVibrantSwatch ?: p.darkVibrantSwatch ?: p.dominantSwatch
                ?: return@runCatchingCancellable null
            val hsl = FloatArray(3).also { ColorUtils.colorToHSL(sw.rgb, it) }
            hsl[1] = hsl[1].coerceIn(0.5f, 0.92f); hsl[2] = hsl[2].coerceIn(0.66f, 0.76f)
            Color(ColorUtils.HSLToColor(hsl))
        }.getOrNull()
    }?.also { AccentCache.put(url, it) }

/** The poster's accent, animated in once known. A cached colour is there from the first frame. */
@Composable
fun rememberPosterAccent(url: String?, enabled: Boolean = true): Color {
    val fallback = Nf.Violet
    if (!enabled) return fallback
    val ctx = LocalContext.current
    val cached = cachedPosterAccent(url)
    var picked by remember(url) { mutableStateOf(cached) }
    LaunchedEffect(url) { if (url != null && picked == null) picked = posterAccent(ctx, url) }
    val anim = remember(url) { androidx.compose.animation.Animatable(cached ?: fallback) }
    LaunchedEffect(picked, fallback) {
        val target = picked ?: fallback
        if (anim.value != target) anim.animateTo(target, tween(700))
    }
    return anim.value
}

/** The colour at a fractional [position] of a looping row of slides, so light follows the finger. */
internal fun blendSlides(colors: List<Color>, position: Float): Color? {
    if (colors.isEmpty()) return null
    val base = kotlin.math.floor(position).toInt()
    return lerp(colors[base.mod(colors.size)], colors[(base + 1).mod(colors.size)], position - base)
}

/** Colour cast by the artwork on screen. Read it while drawing only: it changes on every frame of a swipe. */
@androidx.compose.runtime.Stable
class AmbientLight {
    var color by mutableStateOf<Color?>(null)
}

/** Soft light spilling from artwork whose lower edge sits [edge] px from the top of the screen. */
internal fun DrawScope.drawAmbient(color: Color, edge: Float, strength: Float = 1f) {
    val radius = size.width * 1.15f
    if (edge > -radius) {
        val center = Offset(size.width * 0.22f, edge)
        drawRect(
            Brush.radialGradient(
                0f to color.copy(alpha = 0.30f * strength), 0.45f to color.copy(alpha = 0.11f * strength), 1f to Color.Transparent,
                center = center, radius = radius,
            ),
        )
    }
    // What stays once the artwork has scrolled away: a faint tint in the corner of the page.
    drawRect(
        Brush.radialGradient(
            listOf(color.copy(alpha = 0.10f * strength), Color.Transparent),
            center = Offset(size.width * 0.95f, 0f), radius = size.width * 1.1f,
        ),
    )
}

/** A page without artwork of its own, lit softly from the top by [color]. */
fun Modifier.pageLight(color: Color): Modifier = composed {
    background(Nf.Ink).drawBehind { drawAmbient(color, 0f, strength = 0.5f) }
}

/** Dissolves the lower part of artwork into whatever is behind it, instead of painting a dark band over it. */
fun Modifier.dissolveBottom(from: Float): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(
                from to Color.Black, from + (1f - from) * 0.5f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

// --- glass -----------------------------------------------------------------------------------------

/** The screen content recorded for glass surfaces above it; null where live blur isn't available. */
val LocalBackdrop = staticCompositionLocalOf<GraphicsLayer?> { null }

/** Nested render nodes refresh reliably from Android 13 on; older versions keep the near-opaque panel. */
private val LiveBlur = Build.VERSION.SDK_INT >= 33

@Composable
fun rememberBackdrop(): GraphicsLayer? = if (LiveBlur) rememberGraphicsLayer() else null

fun Modifier.recordBackdrop(layer: GraphicsLayer?): Modifier = if (layer == null) this else drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

/** Frosted panel: the content behind, blurred and tinted with the theme's glass colour. */
fun Modifier.glass(shape: Shape): Modifier = composed {
    val backdrop = LocalBackdrop.current
    val tint = Nf.Glass
    // Without blur the panel must hide what scrolls below, or text shows through it.
    if (backdrop == null) return@composed clip(shape).background(Nf.Ink.copy(alpha = 0.85f)).background(tint)
    val ink = Nf.Ink
    val blur = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { origin = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            val r = 26.dp.toPx()
            blur.renderEffect = BlurEffect(r, r, TileMode.Clamp)
            blur.clip = true
            blur.record {
                drawRect(ink)
                translate(-origin.x, -origin.y) { drawLayer(backdrop) }
            }
            drawLayer(blur)
            drawRect(tint.copy(alpha = 0.68f))
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent)))
        }
}

/** Hairline that catches light along the top edge; separates dark artwork from the dark page. */
fun Modifier.litEdge(shape: Shape): Modifier =
    border(1.dp, LitEdge, shape)

private val LitEdge = Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x0DFFFFFF)))

// --- shared motion pieces --------------------------------------------------------------------------

/**
 * One-shot entrance: sections rise into place with a small stagger, once per screen. A row scrolled away and
 * back (the list disposes it) shows up already in place, instead of fading in again under the finger.
 */
@Composable
fun Reveal(key: String, index: Int, played: MutableSet<String>, ready: Boolean = true, content: @Composable () -> Unit) {
    val a = remember(key) { Animatable(if (key in played) 1f else 0f) }
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        // Interrupted halfway (the data was reloading): finish at once rather than stay dimmed.
        if (!played.add(key)) { a.snapTo(1f); return@LaunchedEffect }
        delay(45L * index.coerceAtMost(4))
        a.animateTo(1f, tween(460, easing = NfMotion.EaseFluid))
    }
    // Placeholders stay fully visible; only real content travels.
    Box(
        Modifier.graphicsLayer {
            if (ready) {
                alpha = 0.35f + 0.65f * a.value
                translationY = (1f - a.value) * 26.dp.toPx()
            }
        },
    ) { content() }
}

/** A top bar's backing with a soft lower edge, so it doesn't cut a hard line through the light behind the page. */
fun DrawScope.drawTopBar(ink: Color, alpha: Float) {
    if (alpha <= 0f) return
    val solid = ink.copy(alpha = alpha * 0.96f)
    val tail = 20.dp.toPx()
    drawRect(solid)
    drawRect(
        Brush.verticalGradient(listOf(solid, ink.copy(alpha = 0f)), startY = size.height, endY = size.height + tail),
        topLeft = Offset(0f, size.height), size = Size(size.width, tail),
    )
}

/** Progress that fills up when it appears and glides when it changes. */
@Composable
fun NfProgress(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val f by animateFloatAsState(if (shown) fraction.coerceIn(0f, 1f) else 0f, tween(620, easing = NfMotion.EaseEmphasized), label = "progress")
    val track = Nf.Line
    Box(
        modifier.fillMaxWidth().height(height).drawBehind {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = round)
            if (f > 0f) {
                val w = (size.width * f).coerceAtLeast(size.height)
                drawRoundRect(Brush.horizontalGradient(listOf(color.copy(alpha = 0.55f), color), endX = w), size = Size(w, size.height), cornerRadius = round)
            }
        },
    )
}

/** Text whose old value rolls up and out as the new one arrives, e.g. an episode counter after "+1". */
@Composable
fun RollingText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    AnimatedContent(
        text, modifier, label = "roll",
        transitionSpec = {
            (slideInVertically(NfMotion.mediumSpec()) { it } + fadeIn(NfMotion.mediumSpec())) togetherWith
                (slideOutVertically(NfMotion.mediumSpec()) { -it } + fadeOut(NfMotion.quickSpec()))
        },
    ) { Text(it, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}
