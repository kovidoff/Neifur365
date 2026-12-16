package app.neifur.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyLayoutScrollScope as listScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyLayoutScrollScope as gridScope
import androidx.compose.foundation.lazy.layout.LazyLayoutScrollScope
import kotlin.math.roundToInt

internal suspend fun LazyListState.returnToTop() = scroll {
    listScope(this@returnToTop, this).toStart(layoutInfo.viewportSize.height)
}

internal suspend fun LazyGridState.returnToTop() = scroll {
    gridScope(this@returnToTop, this).toStart(layoutInfo.viewportSize.height)
}

internal fun topScrollDuration(screens: Float): Int =
    (220 + 85 * screens.coerceIn(0f, 3.5f)).roundToInt()

/** One continuous curve. At peak speed, skip distant rows instead of composing hundreds of posters. */
private suspend fun LazyLayoutScrollScope.toStart(viewport: Int) {
    if (viewport <= 0 || itemCount == 0) return
    fun distance(): Float {
        if (firstVisibleItemIndex == 0) return firstVisibleItemScrollOffset.toFloat()
        // Count visible items rather than columns. A wide library row can span the whole grid.
        val visible = (lastVisibleItemIndex - firstVisibleItemIndex).coerceAtLeast(1)
        return viewport.toFloat() * firstVisibleItemIndex / visible + firstVisibleItemScrollOffset
    }
    val start = distance()
    if (start <= 0f) return
    val far = start > viewport * 3.5f
    var remaining = minOf(start, viewport * 3f)
    var previous = 0f
    var skipped = false
    animate(0f, 1f, animationSpec = tween(topScrollDuration(start / viewport), easing = CubicBezierEasing(.29f, 0f, .22f, 1f))) { t, _ ->
        if (previous >= 1f) return@animate
        if (far && !skipped && t >= .32f) {
            remaining = viewport * 3f * (1f - t)
            snapToItem(0, remaining.roundToInt())
            skipped = true
        } else {
            if (firstVisibleItemIndex == 0) remaining = firstVisibleItemScrollOffset.toFloat()
            else if (!far) remaining += (distance() - remaining) * .16f
            val fraction = ((t - previous) / (1f - previous)).coerceIn(0f, 1f)
            remaining += scrollBy(-remaining * fraction)
        }
        previous = t
    }
    if (firstVisibleItemIndex != 0 || firstVisibleItemScrollOffset != 0) snapToItem(0)
}
