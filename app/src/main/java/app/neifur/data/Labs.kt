package app.neifur.data

import androidx.compose.runtime.Immutable
import app.neifur.core.AppJson
import kotlinx.serialization.Serializable

enum class WinterOverride(val key: String, val title: String) {
    Auto("auto", "Авто"),
    ForceOn("on", "Всегда вкл"),
    ForceOff("off", "Выкл"),
    ;

    companion object {
        fun of(key: String?): WinterOverride = entries.firstOrNull { it.key == key } ?: Auto
    }
}

enum class NewYearNightOverride(val key: String, val title: String) {
    Auto("auto", "По дате"),
    ForceOn("on", "31 дек / 1 янв"),
    ;

    companion object {
        fun of(key: String?): NewYearNightOverride = entries.firstOrNull { it.key == key } ?: Auto
    }
}

/**
 * Local experimental switches stored separately from user SettingsBackup.
 */
@Immutable
data class LabsSettings(
    val winterOverride: WinterOverride = WinterOverride.Auto,
    val newYearNightOverride: NewYearNightOverride = NewYearNightOverride.Auto,
    val wrappedDemo: Boolean = false,
)

@Serializable
internal data class LabsRecord(
    val winterOverride: String = WinterOverride.Auto.key,
    val newYearNightOverride: String = NewYearNightOverride.Auto.key,
    val wrappedDemo: Boolean = false,
) {
    fun toSettings() = LabsSettings(
        winterOverride = WinterOverride.of(winterOverride),
        newYearNightOverride = NewYearNightOverride.of(newYearNightOverride),
        wrappedDemo = wrappedDemo,
    )
}

internal fun LabsSettings.toRecord() = LabsRecord(
    winterOverride = winterOverride.key,
    newYearNightOverride = newYearNightOverride.key,
    wrappedDemo = wrappedDemo,
)

internal fun encodeLabs(settings: LabsSettings): String =
    AppJson.encodeToString(LabsRecord.serializer(), settings.toRecord())

internal fun decodeLabs(raw: String?): LabsSettings {
    if (raw.isNullOrBlank()) return LabsSettings()
    return runCatching { AppJson.decodeFromString(LabsRecord.serializer(), raw).toSettings() }
        .getOrDefault(LabsSettings())
}

fun labsSummary(settings: LabsSettings): String {
    val active = buildList {
        if (settings.winterOverride != WinterOverride.Auto) add("Зима: ${settings.winterOverride.title}")
        if (settings.newYearNightOverride != NewYearNightOverride.Auto) add("НГ ночь: ${settings.newYearNightOverride.title}")
        if (settings.wrappedDemo) add("Итоги: демо")
    }
    return if (active.isEmpty()) "по умолчанию" else active.joinToString(", ")
}
