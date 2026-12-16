package app.neifur.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.abs
import kotlin.math.min

/**
 * Pure Kotlin port of the YouTube-matched SeekMotion vector glyph & unfolding chevron engine.
 * Reference coordinate space: 2400 × 1080 (optical center at 0, 0).
 */
internal object FlowFigures {
    val WIDTH = floatArrayOf(25.8f, 14.6f, 23.7f, 23.6f, 26f, 23.3f, 24f, 22.7f, 24f, 24f, 21.2f, 21.2f)
    const val PLUS = 10
    const val MINUS = 11

    private val PATH_DATA = arrayOf(
        // 0
        "M12.9 -20.7 C3.1 -20.7 0 -14.6 0 -2.6 L0 .6 C0 12.6 3.1 18.7 12.9 18.7 C22.7 18.7 25.8 12.6 25.8 .6 L25.8 -2.6 C25.8 -14.6 22.7 -20.7 12.9 -20.7 Z " +
            "M12.9 -14.6 C17.5 -14.6 18.6 -11.2 18.6 -2.4 L18.6 .4 C18.6 9.2 17.5 12.6 12.9 12.6 C8.3 12.6 7.2 9.2 7.2 .4 L7.2 -2.4 C7.2 -11.2 8.3 -14.6 12.9 -14.6 Z",
        // 1
        "M0 -14.6 C3.8 -14.6 6.3 -16.3 8.2 -20 L14.6 -20 L14.6 18 L7.2 18 L7.2 -7.7 L7.6 -12.4 C5.8 -10.2 3.4 -8.8 0 -8.5 Z",
        // 2
        "M0 12.4 C11.3 .2 15.8 -4.7 15.8 -10.2 C15.8 -13.2 14.5 -14.8 11.6 -14.8 C8.1 -14.8 7.1 -12.8 7 -8.7 L0 -9.1 C.1 -16.7 3.7 -20.7 11.9 -20.7 C19.2 -20.7 23 -16.9 23 -10.7 C23 -3.4 17.9 2.4 8.8 12.1 L23.7 12.1 L23.7 18 L0 18 Z",
        // 3
        "M.6 -9.4 C.9 -17.3 4.7 -20.7 11.9 -20.7 C19.5 -20.7 22.9 -17 22.9 -10.6 C22.9 -5.7 21 -3.2 17.4 -2.1 C21.4 -1 23.6 1.8 23.6 7 C23.6 14.8 19.5 18.7 11.9 18.7 C3.8 18.7 .3 15 0 7.4 L7.1 6.9 C7.2 11.1 8.4 12.8 11.9 12.8 C15.4 12.8 16.4 11.1 16.4 6.9 C16.4 3 14.7 1.6 10.9 1.6 L6.2 1.6 L6.2 -4.2 L10.7 -4.2 C14.2 -4.2 15.7 -5.8 15.7 -9.9 C15.7 -13.3 14.4 -14.8 11.7 -14.8 C8.8 -14.8 7.7 -13.3 7.6 -8.9 Z",
        // 4
        "M0 4.6 L12.2 -20 L21.9 -20 L21.9 4.6 L26 4.6 L26 10.8 L21.9 10.8 L21.9 18 L14.7 18 L14.7 10.8 L0 10.8 Z M7.1 4.6 L14.8 4.6 L14.8 -9.1 L15.2 -15.1 L14.8 -15.1 L12.9 -9.4 Z",
        // 5
        "M1.3 -20 L22 -20 L22 -13.9 L8 -13.9 L7.6 -4.8 C9 -6.2 11.1 -7 13.5 -7 C20.3 -7 23.3 -2.8 23.3 5.3 C23.3 14.5 19.5 18.7 11.5 18.7 C4 18.7 .4 15.4 0 8.5 L7 8 C7.3 11.5 8.6 12.8 11.5 12.8 C14.9 12.8 16 10.9 16 5.3 C16 .6 14.7 -1.3 11.5 -1.3 C9.5 -1.3 8.1 -.4 7.3 1.2 L.6 .1 Z",
        // 6
        "M23.1 -10 L16.2 -9.5 C16 -13.1 14.9 -14.8 12 -14.8 C8.5 -14.8 7.2 -12.4 7.2 -5.7 L7.2 -3.4 C9 -4.9 11.5 -5.7 14 -5.7 C20.6 -5.7 24 -2 24 6 C24 14.1 20.1 18.7 12 18.7 C2.1 18.7 0 12.6 0 1.4 L0 -3.8 C0 -15.1 3.2 -20.7 12.2 -20.7 C19.8 -20.7 22.9 -17 23.1 -10 Z M7.2 1.9 C7.2 9.8 8 12.8 12 12.8 C15.4 12.8 16.8 10.8 16.8 6.1 C16.8 1.9 15.3 .1 12.1 .1 C10.2 .1 8.6 .8 7.2 1.9 Z",
        // 7
        "M0 -20 L22.7 -20 L22.7 -14.5 C15.5 -2.9 13.9 4.7 13.6 18 L6.1 18 C6.4 5 9 -4.2 15 -13.8 L0 -13.8 Z",
        // 8
        "M12 -20.7 C19.9 -20.7 23.1 -16.9 23.1 -10.7 C23.1 -6.7 21.5 -3.8 18.3 -2.3 C22 -1 24 2.1 24 7.1 C24 14.4 20.1 18.7 12 18.7 C3.9 18.7 0 14.4 0 7.1 C0 2.1 2 -1 5.7 -2.3 C2.5 -3.8 .9 -6.7 .9 -10.7 C.9 -16.9 4.1 -20.7 12 -20.7 Z " +
            "M12 -14.8 C9 -14.8 7.9 -13.2 7.9 -9.8 C7.9 -6.3 9.2 -4.6 12 -4.6 C14.8 -4.6 16.1 -6.3 16.1 -9.8 C16.1 -13.2 15 -14.8 12 -14.8 Z M12 1 C8.7 1 7.2 3 7.2 6.9 C7.2 10.9 8.6 12.8 12 12.8 C15.4 12.8 16.8 10.9 16.8 6.9 C16.8 3 15.3 1 12 1 Z",
        // 9
        "M.9 8 L7.8 7.5 C8 11.1 9.1 12.8 12 12.8 C15.5 12.8 16.8 10.4 16.8 3.7 L16.8 1.4 C15 2.9 12.5 3.7 10 3.7 C3.4 3.7 0 0 0 -8 C0 -16.1 3.9 -20.7 12 -20.7 C21.9 -20.7 24 -14.6 24 -3.4 L24 1.8 C24 13.1 20.8 18.7 11.8 18.7 C4.2 18.7 1.1 15 .9 8 Z M16.8 -3.9 C16.8 -11.8 16 -14.8 12 -14.8 C8.6 -14.8 7.2 -12.8 7.2 -8.1 C7.2 -3.9 8.7 -2.1 11.9 -2.1 C13.8 -2.1 15.4 -2.8 16.8 -3.9 Z",
        // +
        "M0 -1.4 L7.1 -1.4 L7.1 -9 L14.1 -9 L14.1 -1.4 L21.2 -1.4 L21.2 4.4 L14.1 4.4 L14.1 12 L7.1 12 L7.1 4.4 L0 4.4 Z",
        // -
        "M0 -1.4 L21.2 -1.4 L21.2 4.4 L0 4.4 Z",
    )

    val glyphs: Array<Path> by lazy {
        Array(PATH_DATA.size) { id -> buildGlyphPath(PATH_DATA[id]) }
    }

    fun gap(left: Int, right: Int): Float = when {
        left >= PLUS -> if (right == 1) 2f else if (right == 7) 1.8f else 2.9f
        left == 1 -> if (right == 1) 2.8f else 5f
        left == 2 -> if (right == 4) 0.5f else 2.3f
        left == 7 -> 2.3f
        left == 4 -> 3f
        else -> 3.7f
    }

    private fun buildGlyphPath(data: String): Path {
        val path = Path().apply { fillType = PathFillType.EvenOdd }
        val parts = data.replace("M", "M ").replace("L", "L ").replace("C", "C ").split(' ')
        var i = 0
        while (i < parts.size) {
            val token = parts[i++]
            if (token.isEmpty()) continue
            when (token[0]) {
                'M' -> path.moveTo(parts[i++].toFloat(), parts[i++].toFloat())
                'L' -> path.lineTo(parts[i++].toFloat(), parts[i++].toFloat())
                'C' -> path.cubicTo(
                    parts[i++].toFloat(), parts[i++].toFloat(),
                    parts[i++].toFloat(), parts[i++].toFloat(),
                    parts[i++].toFloat(), parts[i++].toFloat(),
                )
                'Z' -> path.close()
            }
        }
        return path
    }
}

internal class FlowSeekMotion(
    private val groupMs: Long = 850L,
) {
    private val endMs: Long = groupMs + 320L
    private val launches = LongArray(MAX_ARROWS)
    private val followUps = BooleanArray(MAX_ARROWS)
    private val digits = IntArray(12)
    private var count = 0
    private var length = 0
    var direction: Int = 0
        private set
    var seconds: Int = 0
        private set
    private var textWidth = 0f
    private var last = 0L
    private var repeated = false

    fun reset() {
        count = 0
        seconds = 0
        direction = 0
        length = 0
    }

    fun add(delta: Int, now: Long): Int {
        if (delta == 0) return 0
        val sign = if (delta < 0) -1 else 1
        repeated = sign == direction && now >= last && now - last <= groupMs
        if (!repeated) reset()
        direction = sign
        seconds = min(Int.MAX_VALUE.toLong(), seconds.toLong() + abs(delta.toLong())).toInt()
        last = now
        val keep = min(count, MAX_ARROWS - 1)
        System.arraycopy(launches, 0, launches, 1, keep)
        System.arraycopy(followUps, 0, followUps, 1, keep)
        followUps[0] = repeated
        launches[0] = now
        count = keep + 1

        var n = seconds
        length = 0
        textWidth = 0f
        while (n > 0) {
            digits[length++] = n % 10
            n /= 10
        }
        digits[length++] = if (sign > 0) FlowFigures.PLUS else FlowFigures.MINUS
        for (i in length - 1 downTo 0) {
            textWidth += FlowFigures.WIDTH[digits[i]]
            if (i > 0) textWidth += FlowFigures.gap(digits[i], digits[i - 1])
        }
        return seconds * sign
    }

    fun visible(now: Long): Boolean = count > 0 && now - last < endMs

    private fun unit(n: Float): Float = n.coerceIn(0f, 1f)
    private fun sq(n: Float): Float = n * n
    private fun out(n: Float): Float = 1f - sq(1f - unit(n))
    private fun opacity(age: Long): Float = sq(1f - unit((age - groupMs) / 320f))

    fun draw(
        scope: DrawScope,
        now: Long,
        animate: Boolean,
        chevronPath: Path,
        color: Color = Color.White,
        shadow: Boolean = true,
    ) {
        if (!visible(now)) return
        val age = (now - last).coerceAtLeast(0L)
        val alpha = if (animate) opacity(age) else 1f
        var scale = 1f
        if (animate && repeated) {
            // Compress around optical center and quickly release on consecutive taps.
            scale -= 0.1f * out((age - 32f) / 176f) * sq(1f - unit((age - 212f) / 67f))
        }
        val textAlpha = alpha * if (repeated || !animate) 1f else sq(unit(age / 222f))
        scale *= min(1f, 150f / textWidth.coerceAtLeast(1f))

        // Vector digits centered at x = 0.
        var x = -textWidth / 2f
        val glyphs = FlowFigures.glyphs
        for (i in length - 1 downTo 0) {
            val id = digits[i]
            val offsetX = x * scale
            scope.withTransform({
                translate(left = offsetX, top = 0f)
                scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
            }) {
                drawInkedFill(glyphs[id], color, textAlpha, shadow)
            }
            x += FlowFigures.WIDTH[id]
            if (i > 0) x += FlowFigures.gap(id, digits[i - 1])
        }

        // Unfolding & gliding chevrons, keeping the preceding head until the next arrives.
        val arrowStroke = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Miter, miter = 4f)
        val startIndex = if (animate) count - 1 else 0
        for (i in startIndex downTo 0) {
            val t = if (animate) (now - launches[i]).coerceAtLeast(0L) else FLIGHT_MS
            if (i > 0 && now - launches[i - 1] >= FLIGHT_MS) continue
            val a = sq(unit(t / if (followUps[i]) 300f else 310f)) * opacity(t)
            if (a < 0.002f) continue
            val reveal = unit((t - if (followUps[i]) 36f else 60f) / 290f)
            val bend = 16.2f * reveal * reveal * (3f - 2f * reveal)
            val tail = 80f + 86.5f * out(t / 400f)
            val tailX = direction * tail
            val halfH = 15f + reveal
            val bendX = direction * bend

            chevronPath.reset()
            chevronPath.moveTo(tailX, 0.5f - halfH)
            chevronPath.lineTo(tailX + bendX, 0.5f)
            chevronPath.lineTo(tailX, 0.5f + halfH)
            scope.drawInkedStroke(chevronPath, color, a, arrowStroke, shadow)
        }
    }

    private fun DrawScope.drawInkedFill(path: Path, color: Color, alpha: Float, shadow: Boolean) {
        if (alpha <= 0.002f) return
        if (shadow) {
            withTransform({ translate(0f, 1.8f) }) {
                drawPath(path, Color.Black.copy(alpha = (alpha * 0.42f).coerceIn(0f, 1f)))
            }
        }
        drawPath(path, color.copy(alpha = alpha.coerceIn(0f, 1f)))
    }

    private fun DrawScope.drawInkedStroke(path: Path, color: Color, alpha: Float, stroke: Stroke, shadow: Boolean) {
        if (alpha <= 0.002f) return
        if (shadow) {
            withTransform({ translate(0f, 1.8f) }) {
                drawPath(path, Color.Black.copy(alpha = (alpha * 0.42f).coerceIn(0f, 1f)), style = stroke)
            }
        }
        drawPath(path, color.copy(alpha = alpha.coerceIn(0f, 1f)), style = stroke)
    }

    companion object {
        private const val FLIGHT_MS = 400L
        private const val MAX_ARROWS = 8
    }
}
