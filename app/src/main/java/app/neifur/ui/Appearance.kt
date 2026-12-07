package app.neifur.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import app.neifur.core.AppJson
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.Series
import kotlinx.serialization.Serializable
import kotlin.math.abs

const val HOME_HERO_COUNT = 7

enum class ThemeSurface(val key: String, val title: String, val subtitle: String) {
    Midnight("midnight", "Ночной", "Фирменный чернильный"),
    Amoled("amoled", "AMOLED", "Чистый чёрный"),
    Graphite("graphite", "Графит", "Мягкий тёмный"),
    ;

    companion object {
        fun of(key: String?): ThemeSurface = entries.firstOrNull { it.key == key } ?: Midnight
    }
}

enum class AccentPreset(
    val key: String,
    val title: String,
    val primary: Color,
    val secondary: Color,
    val seasonal: Boolean = false,
) {
    Violet("violet", "Фиолетовый", Color(0xFF9B7BFF), Color(0xFFFF6B9A)),
    Sakura("sakura", "Сакура", Color(0xFFFF6B9A), Color(0xFFC084FC)),
    Mint("mint", "Мята", Color(0xFF52E5A8), Color(0xFF5CC8FF)),
    Amber("amber", "Закат", Color(0xFFFFB85C), Color(0xFFFF6B8A)),
    Ocean("ocean", "Океан", Color(0xFF63B3FF), Color(0xFF9B7BFF)),
    Aurora("aurora", "Сияние", Color(0xFF7CE8FF), Color(0xFF5EEAD4), seasonal = true),
    Festive("festive", "Рубин", Color(0xFFFF6B81), Color(0xFFFFD166), seasonal = true),
    System("system", "Системный", Color(0xFF9B7BFF), Color(0xFFFF6B9A)),
    ;

    companion object {
        fun of(key: String?): AccentPreset = entries.firstOrNull { it.key == key } ?: Violet
    }
}

enum class HomeHeroStyle(val key: String, val title: String, val subtitle: String) {
    Poster("poster", "Афиша", "Большой постер сверху"),
    Showcase("showcase", "Витрина", "Чёткая карточка с фоном"),
    None("none", "Без баннера", "Сразу к просмотру"),
    ;

    companion object {
        fun of(key: String?): HomeHeroStyle = entries.firstOrNull { it.key == key } ?: Poster
    }
}

enum class NavBarStyle(val key: String, val title: String, val subtitle: String) {
    Floating("floating", "Капсула", "Плавающая панель"),
    Classic("classic", "Классика", "Закреплена внизу"),
    ;

    companion object {
        fun of(key: String?): NavBarStyle = entries.firstOrNull { it.key == key } ?: Floating
    }
}

enum class GridDensity(val key: String, val title: String) {
    Standard("standard", "3 колонки"),
    Large("large", "2 колонки"),
    ;

    companion object {
        fun of(key: String?): GridDensity = entries.firstOrNull { it.key == key } ?: Standard
    }
}

enum class LibraryLayout(val key: String, val title: String) {
    Auto("auto", "Авто"),
    Grid("grid", "Сетка"),
    List("list", "Список"),
    ;

    companion object {
        fun of(key: String?): LibraryLayout = entries.firstOrNull { it.key == key } ?: Auto
    }
}

enum class PosterCorners(val key: String, val title: String, val radiusDp: Int) {
    Soft("soft", "Мягкие", 18),
    Medium("medium", "Средние", 12),
    Sharp("sharp", "Строгие", 6),
    ;

    companion object {
        fun of(key: String?): PosterCorners = entries.firstOrNull { it.key == key } ?: Soft
    }
}

@Immutable
data class AppearanceSettings(
    val surface: ThemeSurface = ThemeSurface.Midnight,
    val dynamicSurface: Boolean = false,
    val accent: AccentPreset = AccentPreset.Violet,
    val dynamicDetailAccent: Boolean = true,
    val homeHero: HomeHeroStyle = HomeHeroStyle.Poster,
    val navBar: NavBarStyle = NavBarStyle.Floating,
    val gridDensity: GridDensity = GridDensity.Standard,
    val libraryLayout: LibraryLayout = LibraryLayout.Auto,
    val posterCorners: PosterCorners = PosterCorners.Soft,
    val showPosterScore: Boolean = true,
)

@Serializable
internal data class AppearanceRecord(
    val surface: String = ThemeSurface.Midnight.key,
    val dynamicSurface: Boolean = false,
    val accent: String = AccentPreset.Violet.key,
    val dynamicDetailAccent: Boolean = true,
    val homeHero: String = HomeHeroStyle.Poster.key,
    val navBar: String = NavBarStyle.Floating.key,
    val gridDensity: String = GridDensity.Standard.key,
    val libraryLayout: String = LibraryLayout.Auto.key,
    val posterCorners: String = PosterCorners.Soft.key,
    val showPosterScore: Boolean = true,
) {
    fun toSettings() = AppearanceSettings(
        surface = ThemeSurface.of(surface),
        dynamicSurface = dynamicSurface,
        accent = AccentPreset.of(accent),
        dynamicDetailAccent = dynamicDetailAccent,
        homeHero = HomeHeroStyle.of(homeHero),
        navBar = NavBarStyle.of(navBar),
        gridDensity = GridDensity.of(gridDensity),
        libraryLayout = LibraryLayout.of(libraryLayout),
        posterCorners = PosterCorners.of(posterCorners),
        showPosterScore = showPosterScore,
    )
}

internal fun AppearanceSettings.toRecord() = AppearanceRecord(
    surface = surface.key,
    dynamicSurface = dynamicSurface,
    accent = accent.key,
    dynamicDetailAccent = dynamicDetailAccent,
    homeHero = homeHero.key,
    navBar = navBar.key,
    gridDensity = gridDensity.key,
    libraryLayout = libraryLayout.key,
    posterCorners = posterCorners.key,
    showPosterScore = showPosterScore,
)

internal fun encodeAppearance(settings: AppearanceSettings): String =
    AppJson.encodeToString(AppearanceRecord.serializer(), settings.toRecord())

internal fun decodeAppearance(raw: String?): AppearanceSettings {
    if (raw.isNullOrBlank()) return AppearanceSettings()
    return runCatching { AppJson.decodeFromString(AppearanceRecord.serializer(), raw).toSettings() }
        .getOrDefault(AppearanceSettings())
}

@Immutable
data class NfPalette(
    val ink: Color,
    val surface: Color,
    val surfaceHi: Color,
    val line: Color,
    val text: Color,
    val textDim: Color,
    val textMute: Color,
    val accent: Color,
    val accentEnd: Color,
    val glass: Color,
    val glassBorder: Color,
    val borderLight: Color,
    val scrimBadge: Color,
    val scrimChip: Color,
)

@Immutable
data class DynamicGraphiteSurfaces(
    val ink: Color,
    val surface: Color,
    val surfaceHi: Color,
    val line: Color,
    val glass: Color,
)

private fun clampDarkTone(
    color: Color,
    maxSat: Float,
    minL: Float,
    maxL: Float,
): Color {
    val r = color.red.coerceIn(0f, 1f)
    val g = color.green.coerceIn(0f, 1f)
    val b = color.blue.coerceIn(0f, 1f)
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val d = max - min
    var l = (max + min) * 0.5f
    var s = if (d == 0f) 0f else d / (1f - abs(2f * l - 1f))
    val h = when {
        d == 0f -> 0f
        max == r -> ((g - b) / d + (if (g < b) 6f else 0f)) / 6f
        max == g -> ((b - r) / d + 2f) / 6f
        else -> ((r - g) / d + 4f) / 6f
    }
    s = s.coerceIn(0f, maxSat)
    l = l.coerceIn(minL, maxL)
    val c = (1f - abs(2f * l - 1f)) * s
    val h6 = h * 6f
    val x = c * (1f - abs((h6 % 2f) - 1f))
    val (r1, g1, b1) = when {
        h6 < 1f -> Triple(c, x, 0f)
        h6 < 2f -> Triple(x, c, 0f)
        h6 < 3f -> Triple(0f, c, x)
        h6 < 4f -> Triple(0f, x, c)
        h6 < 5f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val m = l - c * 0.5f
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

/**
 * Pure JVM HSL tonal clamping for Material You Graphite mode: keeps wallpaper hue subtle while preserving
 * strict elevation contrast and legible typography.
 */
fun resolveDynamicGraphiteColors(
    ink: Color,
    surface: Color,
    surfaceHi: Color,
    line: Color,
): DynamicGraphiteSurfaces {
    val cInk = clampDarkTone(ink, maxSat = 0.28f, minL = 0.065f, maxL = 0.095f)
    val cSurface = clampDarkTone(surface, maxSat = 0.28f, minL = 0.105f, maxL = 0.138f)
    val cSurfaceHi = clampDarkTone(surfaceHi, maxSat = 0.30f, minL = 0.155f, maxL = 0.195f)
    val cLine = clampDarkTone(line, maxSat = 0.26f, minL = 0.22f, maxL = 0.28f)
    return DynamicGraphiteSurfaces(
        ink = cInk,
        surface = cSurface,
        surfaceHi = cSurfaceHi,
        line = cLine,
        glass = cSurface.copy(alpha = 0.95f),
    )
}

/**
 * Pure JVM RGB->HSL->RGB adjustment keeping Material You accents bright and legible against dark ink surfaces.
 */
fun normalizeDarkAccent(color: Color): Color {
    val r = color.red.coerceIn(0f, 1f)
    val g = color.green.coerceIn(0f, 1f)
    val b = color.blue.coerceIn(0f, 1f)
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val d = max - min
    var l = (max + min) * 0.5f
    var s = if (d == 0f) 0f else d / (1f - abs(2f * l - 1f))
    val h = when {
        d == 0f -> 0f
        max == r -> ((g - b) / d + (if (g < b) 6f else 0f)) / 6f
        max == g -> ((b - r) / d + 2f) / 6f
        else -> ((r - g) / d + 4f) / 6f
    }
    s = s.coerceIn(0.45f, 0.90f)
    l = l.coerceIn(0.66f, 0.78f)
    val c = (1f - abs(2f * l - 1f)) * s
    val h6 = h * 6f
    val x = c * (1f - abs((h6 % 2f) - 1f))
    val (r1, g1, b1) = when {
        h6 < 1f -> Triple(c, x, 0f)
        h6 < 2f -> Triple(x, c, 0f)
        h6 < 3f -> Triple(0f, c, x)
        h6 < 4f -> Triple(0f, x, c)
        h6 < 5f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val m = l - c * 0.5f
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

fun resolvePalette(
    surface: ThemeSurface,
    accent: AccentPreset,
    systemPrimary: Color? = null,
    systemSecondary: Color? = null,
    dynamicSurface: Boolean = false,
    systemBg: Color? = null,
    systemSurface: Color? = null,
    systemSurfaceHi: Color? = null,
    systemOutline: Color? = null,
): NfPalette {
    val resolvedAccent = if (accent == AccentPreset.System && systemPrimary != null) {
        normalizeDarkAccent(systemPrimary)
    } else {
        accent.primary
    }
    val resolvedAccentEnd = if (accent == AccentPreset.System) {
        (systemSecondary ?: systemPrimary)?.let(::normalizeDarkAccent) ?: accent.secondary
    } else {
        accent.secondary
    }
    return when (surface) {
        ThemeSurface.Midnight -> NfPalette(
            ink = Color(0xFF08080C),
            surface = Color(0xFF111119),
            surfaceHi = Color(0xFF1A1A25),
            line = Color(0xFF282836),
            text = Color(0xFFF3F1FA),
            textDim = Color(0xFFA9A6BC),
            textMute = Color(0xFF6F6C84),
            accent = resolvedAccent,
            accentEnd = resolvedAccentEnd,
            glass = Color(0xF2151520),
            glassBorder = Color(0x14FFFFFF),
            borderLight = Color(0x1FFFFFFF),
            scrimBadge = Color(0xB8090910),
            scrimChip = Color(0xD9090910),
        )
        ThemeSurface.Amoled -> NfPalette(
            ink = Color(0xFF000000),
            surface = Color(0xFF0C0C11),
            surfaceHi = Color(0xFF16161F),
            line = Color(0xFF242430),
            text = Color(0xFFF5F4FA),
            textDim = Color(0xFFA8A6B8),
            textMute = Color(0xFF6E6C80),
            accent = resolvedAccent,
            accentEnd = resolvedAccentEnd,
            glass = Color(0xF50B0B10),
            glassBorder = Color(0x16FFFFFF),
            borderLight = Color(0x21FFFFFF),
            scrimBadge = Color(0xCC040408),
            scrimChip = Color(0xE0040408),
        )
        ThemeSurface.Graphite -> {
            val dyn = if (dynamicSurface && systemBg != null) {
                resolveDynamicGraphiteColors(
                    ink = systemBg,
                    surface = systemSurface ?: systemBg,
                    surfaceHi = systemSurfaceHi ?: systemSurface ?: systemBg,
                    line = systemOutline ?: systemSurfaceHi ?: systemBg,
                )
            } else {
                null
            }
            NfPalette(
                ink = dyn?.ink ?: Color(0xFF111218),
                surface = dyn?.surface ?: Color(0xFF1A1C25),
                surfaceHi = dyn?.surfaceHi ?: Color(0xFF242734),
                line = dyn?.line ?: Color(0xFF333748),
                text = Color(0xFFF3F2F8),
                textDim = Color(0xFFB0AFC2),
                textMute = Color(0xFF79788E),
                accent = resolvedAccent,
                accentEnd = resolvedAccentEnd,
                glass = dyn?.glass ?: Color(0xF21E202B),
                glassBorder = Color(0x18FFFFFF),
                borderLight = Color(0x24FFFFFF),
                scrimBadge = Color(0xB80F1016),
                scrimChip = Color(0xD90F1016),
            )
        }
    }
}

fun homeHeroItems(ongoing: List<Series>, style: HomeHeroStyle): List<Series> =
    if (style == HomeHeroStyle.None) emptyList() else ongoing.take(HOME_HERO_COUNT)

fun homeOngoingRow(ongoing: List<Series>, style: HomeHeroStyle): List<Series> =
    if (style == HomeHeroStyle.None) ongoing else ongoing.drop(HOME_HERO_COUNT)

fun isLibraryWide(status: ListStatus, layout: LibraryLayout): Boolean = when (layout) {
    LibraryLayout.Auto -> status != ListStatus.Planned && status != ListStatus.Completed
    LibraryLayout.Grid -> false
    LibraryLayout.List -> true
}

fun appearanceSummary(a: AppearanceSettings): String {
    val surfaceTitle = if (a.surface == ThemeSurface.Graphite && a.dynamicSurface) "Графит (You)" else a.surface.title
    return "$surfaceTitle · ${a.accent.title} · ${a.homeHero.title}"
}