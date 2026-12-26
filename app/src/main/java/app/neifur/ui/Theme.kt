package app.neifur.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.neifur.R
import app.neifur.seasonal.LocalNewYearMode
import app.neifur.seasonal.LocalTodayDate
import app.neifur.seasonal.LocalWinterActive
import java.time.LocalDate

val LocalNfColors = compositionLocalOf { resolvePalette(ThemeSurface.Midnight, AccentPreset.Violet) }
val LocalAppearance = compositionLocalOf { AppearanceSettings() }

/** Neifur palette: reactive surface & accent palette via [LocalNfColors], plus fixed semantic status tints. */
object Nf {
    val Purple = Color(0xFF9B7BFF)
    val Pink = Color(0xFFFF6B9A)
    val Mint = Color(0xFF5CF2B0)
    val Amber = Color(0xFFFFC56B)
    val Red = Color(0xFFFF6B6B)
    val DefaultTextDim = Color(0xFFA9A6BC)
    val DefaultTextMute = Color(0xFF827F98)

    val Ink: Color @Composable get() = LocalNfColors.current.ink
    val Surface: Color @Composable get() = LocalNfColors.current.surface
    val SurfaceHi: Color @Composable get() = LocalNfColors.current.surfaceHi
    val Line: Color @Composable get() = LocalNfColors.current.line
    val Text: Color @Composable get() = LocalNfColors.current.text
    val TextDim: Color @Composable get() = LocalNfColors.current.textDim
    val TextMute: Color @Composable get() = LocalNfColors.current.textMute
    val Violet: Color @Composable get() = LocalNfColors.current.accent
    val AccentEnd: Color @Composable get() = LocalNfColors.current.accentEnd
    val Glass: Color @Composable get() = LocalNfColors.current.glass
    val GlassBorder: Color @Composable get() = LocalNfColors.current.glassBorder
    val BorderLight: Color @Composable get() = LocalNfColors.current.borderLight
    val ScrimBadge: Color @Composable get() = LocalNfColors.current.scrimBadge
    val ScrimChip: Color @Composable get() = LocalNfColors.current.scrimChip
}

/** The accent of the current screen; a title page tints it with the poster's colour. */
val LocalAccent = compositionLocalOf { Nf.Purple }

@OptIn(ExperimentalTextApi::class)
private fun vf(res: Int, w: Int) =
    Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

val Manrope = FontFamily(vf(R.font.manrope, 400), vf(R.font.manrope, 500), vf(R.font.manrope, 600), vf(R.font.manrope, 700), vf(R.font.manrope, 800))
val Unbounded = FontFamily(vf(R.font.unbounded, 500), vf(R.font.unbounded, 600), vf(R.font.unbounded, 700))

object Type {
    val Hero = TextStyle(fontFamily = Unbounded, fontWeight = FontWeight(600), fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.01).em)
    val Display = TextStyle(fontFamily = Unbounded, fontWeight = FontWeight(600), fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.01).em)
    val Section = TextStyle(fontFamily = Unbounded, fontWeight = FontWeight(600), fontSize = 16.5.sp, lineHeight = 22.sp, letterSpacing = (-0.01).em)
    val Title = TextStyle(fontFamily = Manrope, fontWeight = FontWeight(700), fontSize = 16.sp, lineHeight = 21.sp)
    val Body = TextStyle(fontFamily = Manrope, fontWeight = FontWeight(500), fontSize = 14.5.sp, lineHeight = 22.sp)
    val Label = TextStyle(fontFamily = Manrope, fontWeight = FontWeight(600), fontSize = 13.sp, lineHeight = 17.sp)
    val Caption = TextStyle(fontFamily = Manrope, fontWeight = FontWeight(600), fontSize = 11.5.sp, lineHeight = 15.sp)
    val Overline = TextStyle(fontFamily = Manrope, fontWeight = FontWeight(800), fontSize = 10.5.sp, lineHeight = 14.sp, letterSpacing = 0.14.em)
}

private val NeifurTypography = Typography().let { base ->
    Typography(
        bodyLarge = Type.Body, bodyMedium = Type.Body, bodySmall = Type.Caption,
        titleLarge = Type.Display, titleMedium = Type.Title, titleSmall = Type.Label,
        labelLarge = Type.Label, labelMedium = Type.Caption, labelSmall = Type.Caption,
        headlineSmall = Type.Display, headlineMedium = Type.Hero,
        displaySmall = base.displaySmall.copy(fontFamily = Unbounded),
    )
}

@Composable
fun NeifurTheme(
    appearance: AppearanceSettings = AppearanceSettings(),
    winterActive: Boolean = false,
    newYearMode: Boolean = false,
    today: LocalDate = LocalDate.now(),
    content: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val needDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (
        appearance.accent == AccentPreset.System ||
            (appearance.surface == ThemeSurface.Graphite && appearance.dynamicSurface)
        )
    val dyn = if (needDynamic) dynamicDarkColorScheme(ctx) else null
    val target = resolvePalette(
        surface = appearance.surface,
        accent = appearance.accent,
        systemPrimary = dyn?.primary,
        systemSecondary = dyn?.tertiary,
        dynamicSurface = appearance.dynamicSurface,
        systemBg = dyn?.background,
        systemSurface = dyn?.surfaceContainer,
        systemSurfaceHi = dyn?.surfaceContainerHigh,
        systemOutline = dyn?.outlineVariant,
    )
    val animSpec = tween<Color>(240)
    val ink by animateColorAsState(target.ink, animSpec, label = "nf-ink")
    val surface by animateColorAsState(target.surface, animSpec, label = "nf-surface")
    val surfaceHi by animateColorAsState(target.surfaceHi, animSpec, label = "nf-surface-hi")
    val line by animateColorAsState(target.line, animSpec, label = "nf-line")
    val accent by animateColorAsState(target.accent, animSpec, label = "nf-accent")
    val accentEnd by animateColorAsState(target.accentEnd, animSpec, label = "nf-accent-end")
    val glass by animateColorAsState(target.glass, animSpec, label = "nf-glass")

    val animatedPalette = target.copy(
        ink = ink,
        surface = surface,
        surfaceHi = surfaceHi,
        line = line,
        accent = accent,
        accentEnd = accentEnd,
        glass = glass,
    )
    val colorScheme = darkColorScheme(
        primary = accent,
        onPrimary = Color(0xFF14102A),
        secondary = accentEnd,
        tertiary = Nf.Mint,
        background = ink,
        onBackground = target.text,
        surface = surface,
        onSurface = target.text,
        surfaceVariant = surfaceHi,
        onSurfaceVariant = target.textDim,
        outline = line,
        error = Nf.Red,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceHi,
        surfaceContainerLow = surface,
        surfaceContainerHighest = surfaceHi,
    )

    val shimmerTransition = rememberInfiniteTransition(label = "global-shimmer")
    val shimmerPhase = shimmerTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1250, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmer-phase",
    )
    MaterialTheme(colorScheme = colorScheme, typography = NeifurTypography) {
        CompositionLocalProvider(
            LocalNfColors provides animatedPalette,
            LocalAppearance provides appearance,
            LocalAccent provides accent,
            LocalShimmerPhase provides shimmerPhase,
            LocalWinterActive provides winterActive,
            LocalNewYearMode provides newYearMode,
            LocalTodayDate provides today,
            content = content,
        )
    }
}