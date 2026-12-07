package app.neifur.seasonal

import androidx.compose.runtime.compositionLocalOf
import app.neifur.data.NewYearNightOverride
import app.neifur.data.WinterOverride
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Master switch for the temporary Winter / New Year seasonal module.
 * Set [ACTIVE] = false after the holidays to disable all seasonal UI without side effects.
 */
object WinterEvent {
    const val ACTIVE: Boolean = true
}

val LocalWinterActive = compositionLocalOf { false }
val LocalNewYearMode = compositionLocalOf { false }

fun isInWinterWindow(today: LocalDate): Boolean =
    today.monthValue == 12 || (today.monthValue == 1 && today.dayOfMonth <= 15)

fun isWinterUiActive(
    userEnabled: Boolean,
    override: WinterOverride,
    today: LocalDate = LocalDate.now(),
    eventActive: Boolean = WinterEvent.ACTIVE,
): Boolean = when (override) {
    WinterOverride.ForceOff -> false
    WinterOverride.ForceOn -> true
    WinterOverride.Auto -> eventActive && userEnabled && isInWinterWindow(today)
}

fun isNewYearCelebration(
    override: NewYearNightOverride,
    today: LocalDate = LocalDate.now(),
    winterActive: Boolean,
): Boolean {
    if (!winterActive) return false
    return when (override) {
        NewYearNightOverride.ForceOn -> true
        NewYearNightOverride.Auto ->
            (today.monthValue == 12 && today.dayOfMonth == 31) ||
                (today.monthValue == 1 && today.dayOfMonth <= 3)
    }
}

fun celebrationTargetYear(today: LocalDate = LocalDate.now()): Int =
    if (today.monthValue == 12) today.year + 1 else today.year

private fun pluralDays(n: Long): String {
    val m10 = (n % 10).toInt()
    val m100 = (n % 100).toInt()
    return when {
        m10 == 1 && m100 != 11 -> "день"
        m10 in 2..4 && m100 !in 12..14 -> "дня"
        else -> "дней"
    }
}

fun winterCountdownText(
    today: LocalDate = LocalDate.now(),
    override: NewYearNightOverride = NewYearNightOverride.Auto,
): String? {
    val targetYear = celebrationTargetYear(today)
    if (override == NewYearNightOverride.ForceOn ||
        (today.monthValue == 12 && today.dayOfMonth == 31) ||
        (today.monthValue == 1 && today.dayOfMonth <= 3)
    ) {
        return "С Новым $targetYear годом!"
    }
    if (today.monthValue == 12 && today.dayOfMonth in 1..30) {
        val nextJan1 = LocalDate.of(today.year + 1, 1, 1)
        val days = ChronoUnit.DAYS.between(today, nextJan1).coerceAtLeast(1L)
        return "До ${today.year + 1} · $days ${pluralDays(days)}"
    }
    if (today.monthValue == 1 && today.dayOfMonth in 4..15) {
        return "Зимний сезон · ${today.year}"
    }
    return null
}
