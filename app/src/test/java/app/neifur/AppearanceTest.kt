package app.neifur

import androidx.compose.ui.graphics.Color
import app.neifur.data.SettingsBackup
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.Series
import app.neifur.data.decodeSettingsBackup
import app.neifur.data.encodeSettingsBackup
import app.neifur.ui.AccentPreset
import app.neifur.ui.AppearanceSettings
import app.neifur.ui.GridDensity
import app.neifur.ui.HOME_HERO_COUNT
import app.neifur.ui.HomeHeroStyle
import app.neifur.ui.LibraryLayout
import app.neifur.ui.NavBarStyle
import app.neifur.ui.PosterCorners
import app.neifur.ui.ScreenSize
import app.neifur.ui.ThemeSurface
import app.neifur.ui.appearanceSummary
import app.neifur.ui.decodeAppearance
import app.neifur.ui.encodeAppearance
import app.neifur.ui.homeHeroItems
import app.neifur.ui.homeOngoingRow
import app.neifur.ui.isLibraryWide
import app.neifur.ui.layoutFor
import app.neifur.ui.normalizeDarkAccent
import app.neifur.ui.pullRefreshProgress
import app.neifur.ui.resolvePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AppearanceTest {

    private fun sampleOngoing(count: Int = 15): List<Series> =
        (1L..count).map { id -> Series(id = id, isAiring = 1) }

    @Test
    fun homeHeroAndOngoingRowPreserveAllTitlesWithoutDuplicates() {
        val ongoing = sampleOngoing(20)

        for (style in listOf(HomeHeroStyle.Poster, HomeHeroStyle.Showcase)) {
            val hero = homeHeroItems(ongoing, style)
            val row = homeOngoingRow(ongoing, style)
            assertEquals(HOME_HERO_COUNT, hero.size)
            assertEquals(20 - HOME_HERO_COUNT, row.size)
            val combined = (hero + row).map { it.id }
            assertEquals(ongoing.map { it.id }, combined)
            assertEquals(20, combined.toSet().size)
        }

        val noHero = homeHeroItems(ongoing, HomeHeroStyle.None)
        val fullRow = homeOngoingRow(ongoing, HomeHeroStyle.None)
        assertTrue(noHero.isEmpty())
        assertEquals(ongoing.map { it.id }, fullRow.map { it.id })
    }

    @Test
    fun libraryWideRespectsAllLayoutModes() {
        val statuses = ListStatus.entries

        // Auto keeps Watching / OnHold / Dropped wide, and Planned / Completed as grid
        assertTrue(isLibraryWide(ListStatus.Watching, LibraryLayout.Auto))
        assertTrue(isLibraryWide(ListStatus.OnHold, LibraryLayout.Auto))
        assertTrue(isLibraryWide(ListStatus.Dropped, LibraryLayout.Auto))
        assertFalse(isLibraryWide(ListStatus.Planned, LibraryLayout.Auto))
        assertFalse(isLibraryWide(ListStatus.Completed, LibraryLayout.Auto))

        // Explicit Grid and List override every status
        statuses.forEach { st ->
            assertFalse(isLibraryWide(st, LibraryLayout.Grid))
            assertTrue(isLibraryWide(st, LibraryLayout.List))
        }
    }

    @Test
    fun gridDensityScalesColumnsCleanlyAndKeepsExactSpan() {
        val phoneLarge = layoutFor(411, 915, GridDensity.Large)
        assertEquals(ScreenSize.Compact, phoneLarge.size)
        assertEquals(2, phoneLarge.posterColumns)
        assertEquals(1, phoneLarge.wideColumns)
        assertEquals(2, phoneLarge.wideSpan)

        val tabletMedLarge = layoutFor(706, 1000, GridDensity.Large)
        assertEquals(ScreenSize.Medium, tabletMedLarge.size)
        assertEquals(3, tabletMedLarge.posterColumns)
        assertEquals(1, tabletMedLarge.wideColumns)
        assertEquals(3, tabletMedLarge.wideSpan)

        val tabletExpLarge = layoutFor(1000, 706, GridDensity.Large)
        assertEquals(ScreenSize.Expanded, tabletExpLarge.size)
        assertEquals(4, tabletExpLarge.posterColumns)
        assertEquals(2, tabletExpLarge.wideColumns)
        assertEquals(2, tabletExpLarge.wideSpan)

        val ultraLarge = layoutFor(1280, 800, GridDensity.Large)
        assertEquals(6, ultraLarge.posterColumns)
        assertEquals(2, ultraLarge.wideColumns)
        assertEquals(3, ultraLarge.wideSpan)
    }

    @Test
    fun appearanceSerializationRoundTripsAndFallsBackSafely() {
        val custom = AppearanceSettings(
            surface = ThemeSurface.Amoled,
            accent = AccentPreset.Mint,
            dynamicDetailAccent = false,
            homeHero = HomeHeroStyle.Showcase,
            navBar = NavBarStyle.Classic,
            gridDensity = GridDensity.Large,
            libraryLayout = LibraryLayout.Grid,
            posterCorners = PosterCorners.Medium,
            showPosterScore = false,
        )
        val encoded = encodeAppearance(custom)
        assertEquals(custom, decodeAppearance(encoded))

        assertEquals(AppearanceSettings(), decodeAppearance(null))
        assertEquals(AppearanceSettings(), decodeAppearance(""))
        assertEquals(AppearanceSettings(), decodeAppearance("{not-valid-json"))
        assertEquals(
            AppearanceSettings(),
            decodeAppearance("""{"surface":"unknown","accent":"nope","homeHero":"weird"}"""),
        )
    }

    @Test
    fun backupRoundTripAndLegacyDefaultsWork() {
        val backup = SettingsBackup(
            themeSurface = ThemeSurface.Graphite.key,
            accentPreset = AccentPreset.Ocean.key,
            dynamicDetailAccent = false,
            homeHeroStyle = HomeHeroStyle.None.key,
            navBarStyle = NavBarStyle.Classic.key,
            gridDensity = GridDensity.Large.key,
            libraryLayout = LibraryLayout.List.key,
            posterCorners = PosterCorners.Sharp.key,
            showPosterScore = false,
        )
        val decoded = decodeSettingsBackup(encodeSettingsBackup(backup))
        assertEquals(backup.themeSurface, decoded.themeSurface)
        assertEquals(backup.accentPreset, decoded.accentPreset)
        assertEquals(backup.dynamicDetailAccent, decoded.dynamicDetailAccent)
        assertEquals(backup.homeHeroStyle, decoded.homeHeroStyle)
        assertEquals(backup.navBarStyle, decoded.navBarStyle)
        assertEquals(backup.gridDensity, decoded.gridDensity)
        assertEquals(backup.libraryLayout, decoded.libraryLayout)
        assertEquals(backup.posterCorners, decoded.posterCorners)
        assertEquals(backup.showPosterScore, decoded.showPosterScore)

        // Legacy v1 JSON backup without any appearance keys must decode with defaults
        val legacyJson = """{"app":"Neifur365","version":1,"quality":720}"""
        val legacyDecoded = decodeSettingsBackup(legacyJson)
        assertEquals(720, legacyDecoded.quality)
        assertEquals(ThemeSurface.Midnight.key, legacyDecoded.themeSurface)
        assertEquals(AccentPreset.Violet.key, legacyDecoded.accentPreset)
        assertTrue(legacyDecoded.dynamicDetailAccent)
        assertEquals(HomeHeroStyle.Poster.key, legacyDecoded.homeHeroStyle)
        assertEquals(NavBarStyle.Floating.key, legacyDecoded.navBarStyle)
        assertEquals(GridDensity.Standard.key, legacyDecoded.gridDensity)
        assertEquals(LibraryLayout.Auto.key, legacyDecoded.libraryLayout)
        assertEquals(PosterCorners.Soft.key, legacyDecoded.posterCorners)
        assertTrue(legacyDecoded.showPosterScore)
    }

    @Test
    fun pullRefreshDeadzoneSuppressesLightTopTouches() {
        assertEquals(0f, pullRefreshProgress(0f), 0.001f)
        assertEquals(0f, pullRefreshProgress(0.10f), 0.001f)
        assertEquals(0f, pullRefreshProgress(0.18f), 0.001f)
        assertEquals(0.5f, pullRefreshProgress(0.59f), 0.01f)
        assertEquals(1f, pullRefreshProgress(1.0f), 0.001f)
        assertEquals(1f, pullRefreshProgress(1.45f), 0.001f)
    }

    @Test
    fun normalizeDarkAccentKeepsReadableLightnessAndSaturation() {
        val inputs = listOf(
            Color(0xFF0A0A14), // very dark
            Color(0xFFFFFFFF), // pure white / zero saturation
            Color(0xFF00FF00), // neon green
            Color(0xFF3A5FCD), // royal blue
        )
        for (c in inputs) {
            val out = normalizeDarkAccent(c)
            val l = (maxOf(out.red, out.green, out.blue) + minOf(out.red, out.green, out.blue)) * 0.5f
            assertTrue("Expected bright accent lightness >= 0.62, got $l", l >= 0.62f)
            assertTrue("Expected non-washed accent lightness <= 0.82, got $l", l <= 0.82f)
            assertTrue(abs(out.alpha - 1f) < 0.001f)
        }

        val amoledSystem = resolvePalette(
            surface = ThemeSurface.Amoled,
            accent = AccentPreset.System,
            systemPrimary = Color(0xFF204080),
            systemSecondary = Color(0xFF804020),
        )
        assertEquals(Color(0xFF000000), amoledSystem.ink)
    }

    @Test
    fun appearanceSummaryFormatsConciseSubtitle() {
        assertEquals(
            "Ночной · Фиолетовый · Афиша",
            appearanceSummary(AppearanceSettings()),
        )
        assertEquals(
            "AMOLED · Мята · Витрина",
            appearanceSummary(
                AppearanceSettings(
                    surface = ThemeSurface.Amoled,
                    accent = AccentPreset.Mint,
                    homeHero = HomeHeroStyle.Showcase,
                )
            ),
        )
    }
}
