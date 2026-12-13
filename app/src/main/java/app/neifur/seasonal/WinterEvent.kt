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
val LocalTodayDate = compositionLocalOf { LocalDate.now() }

/**
 * Curated list of winter- and New-Year-vibe anime (verified on Anime 365) shown on Home during winter.
 */
val WINTER_VIBE_MAL_IDS: List<Long> = listOf(
    34798L, // Лагерь на свежем воздухе
    759L,   // Однажды в Токио
    35839L, // Дальше, чем космос
    31043L, // Город, в котором меня нет
    7311L,  // Исчезновение Харухи Судзумии
    4224L,  // Торадора!
    1530L,  // Канон (2006)
    18245L, // Белый альбом 2
    4181L,  // Кланнад: Продолжение истории
    1689L,  // Пять сантиметров в секунду
    35838L, // Девушки в последнем путешествии
    31646L, // Мартовский лев
    36028L, // Золотое божество
    4081L,  // Тетрадь дружбы Нацумэ
    50739L, // Ангел по соседству
    53421L, // Досанко-гяру чудо как милы
)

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
        NewYearNightOverride.Auto -> today.monthValue == 1 && today.dayOfMonth <= 3
    }
}

fun celebrationTargetYear(today: LocalDate = LocalDate.now()): Int =
    if (today.monthValue == 1) today.year else today.year + 1

fun wrappedTargetYear(today: LocalDate = LocalDate.now()): Int =
    celebrationTargetYear(today) - 1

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
    if (override == NewYearNightOverride.ForceOn || (today.monthValue == 1 && today.dayOfMonth <= 3)) {
        return "С Новым $targetYear годом!"
    }
    if (today.monthValue == 12 && today.dayOfMonth == 31) {
        return "С наступающим $targetYear!"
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
