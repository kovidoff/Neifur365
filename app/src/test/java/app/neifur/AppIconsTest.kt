package app.neifur

import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIconsTest {
    @Test
    fun appIconMetadataIsUniqueAndPreservesMainActivityDefault() {
        assertEquals(9, AppIcon.entries.size)
        assertEquals(9, AppIcon.entries.map { it.id }.toSet().size)
        assertEquals(9, AppIcon.entries.map { it.aliasName }.toSet().size)

        val defaults = AppIcon.entries.filter { it.isDefault }
        assertEquals(listOf(AppIcon.Violet), defaults)
        assertEquals("app.neifur.MainActivity", AppIcon.Violet.aliasName)
    }

    @Test
    fun resolveActiveIconFallsBackToDefaultAndDetectsEnabledAlias() {
        assertEquals(AppIcon.Violet, resolveActiveIcon(emptyMap()))
        assertEquals(
            AppIcon.Violet,
            resolveActiveIcon(
                AppIcon.entries.associateWith {
                    if (it.isDefault) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                },
            ),
        )
        assertEquals(
            AppIcon.Wave,
            resolveActiveIcon(
                mapOf(
                    AppIcon.Violet to PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    AppIcon.Wave to PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                ),
            ),
        )
    }

    @Test
    fun iconTransitionPlanEnablesTargetFirstThenDisablesOthers() {
        val plan = iconTransitionPlan(AppIcon.Sunset)
        assertEquals(AppIcon.entries.size, plan.size)
        assertEquals(AppIcon.Sunset to true, plan.first())
        val rest = plan.drop(1)
        assertTrue(rest.all { !it.second })
        assertFalse(rest.any { it.first == AppIcon.Sunset })
        assertEquals(AppIcon.entries.toSet(), plan.map { it.first }.toSet())
    }
}
