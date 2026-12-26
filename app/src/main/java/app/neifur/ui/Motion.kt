package app.neifur.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView

/** Unified motion language for Neifur 365 transitions, state changes, and micro-interactions. */
object NfMotion {
    const val Fast = 160
    const val Medium = 260
    const val Slow = 340

    val EaseStandard = FastOutSlowInEasing
    val EaseEmphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EaseFluid = CubicBezierEasing(0.22f, 0.68f, 0.18f, 1.0f)

    val SpringSnappy = spring<Float>(dampingRatio = 0.82f, stiffness = 520f)
    val SpringGentle = spring<Float>(dampingRatio = 0.86f, stiffness = 380f)
    /** Sinks at once under the finger, then springs back a little past its size. */
    val SpringPress = spring<Float>(dampingRatio = 0.9f, stiffness = 1400f)
    val SpringRelease = spring<Float>(dampingRatio = 0.48f, stiffness = 420f)

    fun <T> colorSpec() = tween<T>(durationMillis = 220, easing = EaseStandard)
    fun <T> sizeSpec() = spring<T>(dampingRatio = 0.86f, stiffness = 420f)
    fun <T> quickSpec() = tween<T>(durationMillis = Fast, easing = EaseStandard)
    fun <T> mediumSpec() = tween<T>(durationMillis = Medium, easing = EaseEmphasized)
}

/** Shared phase (0f..1f) driven once at the theme root so all shimmers stay synchronized. */
val LocalShimmerPhase = compositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

@Stable
class NfHaptics(
    private val view: android.view.View,
    private val haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    fun tick() {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun confirm() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun longPress() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

@Composable
fun rememberNfHaptics(): NfHaptics {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    return remember(view, haptic) { NfHaptics(view, haptic) }
}
