package app.neifur.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.neifur.container
import app.neifur.ui.*

internal fun titleLinks(base: String, seriesId: Long?, malId: Long?): Map<String, String> = buildMap {
    if (seriesId != null && seriesId > 0) put("Anime 365", "${base.trimEnd('/')}/catalog/$seriesId")
    if (malId != null && malId > 0) {
        put("Shikimori", "https://shikimori.io/animes/$malId")
        put("MyAnimeList", "https://myanimelist.net/anime/$malId")
    }
}

private fun Context.copyText(value: String, label: String) {
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(this, label, Toast.LENGTH_SHORT).show()
}

@Composable
internal fun Modifier.copyTitleOnHold(title: String): Modifier {
    if (title.isBlank()) return this
    val ctx = LocalContext.current
    val haptics = rememberNfHaptics()
    val copy = { haptics.tick(); ctx.copyText(title, "Название скопировано") }
    return semantics { onLongClick("Копировать название") { copy(); true } }
        .pointerInput(title) { detectTapGestures(onLongPress = { copy() }) }
}

internal fun browserPackages(candidates: List<String>, self: String) =
    candidates.distinct().filterNot { it == self || it == "app.neifur365" || it == "app.neifur365.dev" }

private fun Context.openBrowser(url: String) {
    // Resolve a generic web address first, then restrict each real intent to a browser.
    fun web(address: String) = Intent(Intent.ACTION_VIEW, Uri.parse(address)).addCategory(Intent.CATEGORY_BROWSABLE)
    val matches = packageManager.queryIntentActivities(web("https://example.org/"), PackageManager.MATCH_DEFAULT_ONLY)
    val browsers = browserPackages(matches.map { it.activityInfo.packageName }, packageName)
    val intents = browsers.map { web(url).setPackage(it) }
    val chosen = when (intents.size) {
        0 -> null
        1 -> intents.first()
        else -> Intent.createChooser(intents.first(), "Открыть в браузере")
            .putExtra(Intent.EXTRA_INITIAL_INTENTS, intents.drop(1).toTypedArray())
    }
    if (chosen == null || runCatching { startActivity(chosen) }.isFailure) {
        Toast.makeText(this, "Не удалось открыть браузер", Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TitleActions(title: String, seriesId: Long?, malId: Long?, close: () -> Unit) {
    val ctx = LocalContext.current
    val haptics = rememberNfHaptics()
    var external by remember { mutableStateOf(false) }
    var base by remember { mutableStateOf("https://anime365.ru") }
    LaunchedEffect(seriesId) {
        if (seriesId != null) base = runCatching { ctx.container.a365.baseUrl() }.getOrDefault(base)
    }
    val links = titleLinks(base, seriesId, malId)
    val url = links.values.firstOrNull()
    NfBottomSheet(onDismissRequest = close) { dismiss ->
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (external) "Внешние ссылки" else title, style = Type.Title, color = Nf.Text,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
            if (external) {
                links.forEach { (name, link) ->
                    QuickActionRow(Icons.AutoMirrored.Rounded.OpenInNew, LocalAccent.current, name) {
                        dismiss()
                        ctx.openBrowser(link)
                    }
                }
            } else {
                if (url != null) QuickActionRow(Icons.Rounded.Share, LocalAccent.current, "Поделиться") {
                    dismiss()
                    shareTitle(ctx, title, url)
                }
                QuickActionRow(Icons.Rounded.ContentCopy, Nf.TextDim, "Копировать название") {
                    haptics.tick()
                    ctx.copyText(title, "Название скопировано")
                    dismiss()
                }
                if (url != null) {
                    QuickActionRow(Icons.Rounded.Link, Nf.TextDim, "Копировать ссылку") {
                        haptics.tick()
                        ctx.copyText(url, "Ссылка скопирована")
                        dismiss()
                    }
                    QuickActionRow(Icons.AutoMirrored.Rounded.OpenInNew, Nf.TextDim, "Открыть в браузере") {
                        dismiss()
                        ctx.openBrowser(url)
                    }
                    QuickActionRow(Icons.Rounded.Language, Nf.TextDim, "Внешние ссылки") { external = true }
                }
            }
        }
    }
}
