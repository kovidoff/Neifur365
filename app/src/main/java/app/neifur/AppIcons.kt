package app.neifur

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes

/**
 * Curated adaptive launcher icon variants bundled with the app.
 *
 * Notice that [Violet] keeps the historical `.MainActivity` alias name so existing home-screen
 * shortcuts survive app upgrades intact when the underlying activity class moves to [AppActivity].
 */
enum class AppIcon(
    val id: String,
    val aliasName: String,
    val title: String,
    val shortTitle: String,
    val tagline: String,
    @param:DrawableRes val bgRes: Int,
    @param:DrawableRes val fgRes: Int,
    val isDefault: Boolean = false,
) {
    Violet(
        id = "violet",
        aliasName = "app.neifur.MainActivity",
        title = "Фиолетовое свечение",
        shortTitle = "Фиолетовая",
        tagline = "Фирменная палитра Neifur 365",
        bgRes = R.drawable.ic_app_violet_bg,
        fgRes = R.drawable.ic_app_violet_fg,
        isDefault = true,
    ),
    Classic(
        id = "classic",
        aliasName = "app.neifur.LauncherClassic",
        title = "Классика",
        shortTitle = "Классика",
        tagline = "Знакомый мятный градиент",
        bgRes = R.drawable.ic_app_classic_bg,
        fgRes = R.drawable.ic_app_classic_fg,
    ),
    Gradient(
        id = "gradient",
        aliasName = "app.neifur.LauncherGradient",
        title = "Градиент",
        shortTitle = "Градиент",
        tagline = "Мята, кобальт и фиолет",
        bgRes = R.drawable.ic_app_gradient_bg,
        fgRes = R.drawable.ic_app_gradient_fg,
    ),
    Wave(
        id = "wave",
        aliasName = "app.neifur.LauncherWave",
        title = "Японская волна",
        shortTitle = "Волна",
        tagline = "Большая волна и силуэт Фудзи",
        bgRes = R.drawable.ic_app_wave_bg,
        fgRes = R.drawable.ic_app_wave_fg,
    ),
    Sunset(
        id = "sunset",
        aliasName = "app.neifur.LauncherSunset",
        title = "Неоновый закат",
        shortTitle = "Закат",
        tagline = "Синтвейв-солнце и горизонт",
        bgRes = R.drawable.ic_app_sunset_bg,
        fgRes = R.drawable.ic_app_sunset_fg,
    ),
    Pixel(
        id = "pixel",
        aliasName = "app.neifur.LauncherPixel",
        title = "Пиксельная",
        shortTitle = "Пиксель",
        tagline = "8-битный ретро-стиль",
        bgRes = R.drawable.ic_app_pixel_bg,
        fgRes = R.drawable.ic_app_pixel_fg,
    ),
    Neon(
        id = "neon",
        aliasName = "app.neifur.LauncherNeon",
        title = "Неон",
        shortTitle = "Неон",
        tagline = "Тёмный фон и мятное свечение",
        bgRes = R.drawable.ic_app_neon_bg,
        fgRes = R.drawable.ic_app_neon_fg,
    ),
    Minimal(
        id = "minimal",
        aliasName = "app.neifur.LauncherMinimal",
        title = "Минимализм",
        shortTitle = "Минимал",
        tagline = "Глубокий графит и чистый акцент",
        bgRes = R.drawable.ic_app_minimal_bg,
        fgRes = R.drawable.ic_app_minimal_fg,
    ),
    Layered(
        id = "layered",
        aliasName = "app.neifur.LauncherLayered",
        title = "Многослойная",
        shortTitle = "Слои",
        tagline = "Чистый объёмный знак без цифр",
        bgRes = R.drawable.ic_app_layered_bg,
        fgRes = R.drawable.ic_app_layered_fg,
    ),
}

/** Picks the active icon from PackageManager component states, preferring explicit non-default enables. */
internal fun resolveActiveIcon(states: Map<AppIcon, Int>): AppIcon =
    AppIcon.entries.firstOrNull { !it.isDefault && states[it] == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }
        ?: AppIcon.entries.firstOrNull { it.isDefault }
        ?: AppIcon.Violet

/** Orders PackageManager updates so [target] is enabled before disabling previous launcher aliases. */
internal fun iconTransitionPlan(target: AppIcon, all: List<AppIcon> = AppIcon.entries): List<Pair<AppIcon, Boolean>> =
    buildList {
        add(target to true)
        all.forEach { if (it != target) add(it to false) }
    }

object AppIconManager {
    fun current(ctx: Context): AppIcon {
        val pm = ctx.packageManager
        val states = AppIcon.entries.associateWith { icon ->
            runCatching { pm.getComponentEnabledSetting(ComponentName(ctx, icon.aliasName)) }
                .getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        }
        return resolveActiveIcon(states)
    }

    fun apply(ctx: Context, target: AppIcon): Boolean {
        val pm = ctx.packageManager
        app.neifur.core.DebugLog.i("Icons", "Apply launcher icon -> ${target.id}")
        return runCatching {
            iconTransitionPlan(target).forEach { (icon, enable) ->
                val desired = if (enable) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                val component = ComponentName(ctx, icon.aliasName)
                if (pm.getComponentEnabledSetting(component) != desired) {
                    pm.setComponentEnabledSetting(component, desired, PackageManager.DONT_KILL_APP)
                }
            }
            true
        }.getOrDefault(false)
    }
}
