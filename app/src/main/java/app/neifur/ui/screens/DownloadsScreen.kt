package app.neifur.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.neifur.OpenAnime
import app.neifur.container
import app.neifur.data.WatchEntry
import app.neifur.data.findForEpisode
import app.neifur.downloads.DownloadStatus
import app.neifur.downloads.DownloadedAnime
import app.neifur.downloads.DownloadedEpisode
import app.neifur.downloads.formatBytes
import app.neifur.player.PlayerActivity
import app.neifur.ui.*

/** Launches [PlayerActivity] straight from locally downloaded episodes — works with zero internet. */
fun playDownloaded(ctx: Context, anime: DownloadedAnime, startEpisodeId: Long? = null, history: List<WatchEntry> = emptyList()) {
    if (anime.episodes.isEmpty()) return
    val idx = when {
        startEpisodeId != null -> anime.episodes.indexOfFirst { it.episodeId == startEpisodeId }.coerceAtLeast(0)
        else -> {
            val h = history.filter { it.animeId == anime.animeId }
            val numberCounts = anime.episodes.groupingBy { it.episodeNumber }.eachCount()
            val unfinished = anime.episodes.indexOfFirst { ep ->
                val e = h.findForEpisode(anime.animeId, ep.episodeId, ep.episodeNumber, (numberCounts[ep.episodeNumber] ?: 0) > 1)
                e == null || !e.finished
            }
            if (unfinished >= 0) unfinished else 0
        }
    }
    val chosen = anime.episodes[idx]
    ctx.container.session = ctx.container.playback(
        anime = anime.stub(),
        episodes = anime.episodes.map { it.toEpisode() },
        index = idx,
        pick = chosen.studioKey,
        pickName = chosen.studioName,
    )
    ctx.startActivity(Intent(ctx, PlayerActivity::class.java))
}

@Composable
fun DownloadsScreen(open: OpenAnime = { _, _ -> }, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val state by c.downloads.state.collectAsStateWithLifecycle()
    val history by c.historyState.collectAsStateWithLifecycle()
    val groups = remember(state.items) { state.byAnime() }
    val activeList = remember(state.active) {
        state.active.values.sortedBy {
            when (it) {
                is DownloadStatus.Running -> 0
                is DownloadStatus.Queued -> 1
                is DownloadStatus.WaitingWifi -> 2
                is DownloadStatus.Paused -> 3
                is DownloadStatus.Failed -> 4
            }
        }
    }
    var confirmClearAll by remember { mutableStateOf(false) }
    var confirmCancelAll by remember { mutableStateOf(false) }
    var confirmDeleteAnime by remember { mutableStateOf<DownloadedAnime?>(null) }
    var confirmDeleteEp by remember { mutableStateOf<DownloadedEpisode?>(null) }
    val padH = rememberScreenLayout().horizontalPadding

    Box(Modifier.fillMaxSize().background(Nf.Ink).statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
            val sub = if (state.items.isNotEmpty()) {
                val n = state.items.size
                "$n ${plural(n, "серия", "серии", "серий")} · ${formatBytes(state.totalBytes)}"
            } else "Офлайн-просмотр без интернета"
            NfTopBar(
                title = "Загрузки",
                subtitle = sub,
                onBack = onBack,
                horizontalPadding = padH,
                trailing = {
                    AnimatedVisibility(
                        state.items.isNotEmpty(),
                        enter = fadeIn(NfMotion.quickSpec()),
                        exit = fadeOut(NfMotion.quickSpec()),
                    ) {
                        Text(
                            "Очистить", style = Type.Label, color = Nf.Red,
                            modifier = Modifier.clip(CircleShape).background(Nf.Red.copy(alpha = 0.12f))
                                .pressable(0.92f) { confirmClearAll = true }
                                .padding(horizontal = 13.dp, vertical = 8.dp),
                        )
                    }
                },
            )
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 6.dp, bottom = navBarBottomPadding(24.dp)),
            ) {
                if (!state.loaded && activeList.isEmpty() && groups.isEmpty()) {
                    items(3, key = { "dl-sk-$it" }) {
                        Box(
                            Modifier.padding(horizontal = padH, vertical = 6.dp).fillMaxWidth().height(92.dp)
                                .clip(RoundedCornerShape(22.dp)).shimmer(),
                        )
                    }
                } else {
                    if (activeList.isNotEmpty()) {
                        item(key = "h-active") {
                            val failedIds = activeList.filterIsInstance<DownloadStatus.Failed>().map { it.episodeId }
                            Row(
                                Modifier.fillMaxWidth().padding(start = padH + 6.dp, end = padH, top = 4.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("СКАЧИВАЮТСЯ", style = Type.Overline, color = Nf.TextMute, modifier = Modifier.weight(1f))
                                if (failedIds.isNotEmpty()) Text(
                                    "Повторить",
                                    style = Type.Caption,
                                    color = Nf.Violet,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Nf.Violet.copy(alpha = 0.14f))
                                        .border(1.dp, Nf.Violet.copy(alpha = 0.35f), CircleShape)
                                        .pressable(0.93f) { failedIds.forEach { c.downloads.retry(it) } }
                                        .padding(horizontal = 11.dp, vertical = 4.dp),
                                )
                                when {
                                    state.hasPausable -> Text(
                                        "Пауза",
                                        style = Type.Caption,
                                        color = Nf.TextDim,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Nf.Surface)
                                            .border(1.dp, Nf.Line, CircleShape)
                                            .pressable(0.93f) { c.downloads.pauseAll() }
                                            .padding(horizontal = 11.dp, vertical = 4.dp),
                                    )
                                    state.pausedCount > 0 -> Text(
                                        "Продолжить",
                                        style = Type.Caption,
                                        color = Nf.Ink,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Nf.Mint)
                                            .pressable(0.93f) { c.downloads.resumeAll() }
                                            .padding(horizontal = 11.dp, vertical = 4.dp),
                                    )
                                }
                                Text(
                                    "Отменить все",
                                    style = Type.Caption,
                                    color = Nf.Red,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Nf.Red.copy(alpha = 0.12f))
                                        .pressable(0.93f) { confirmCancelAll = true }
                                        .padding(horizontal = 11.dp, vertical = 4.dp),
                                )
                            }
                        }
                        items(activeList, key = { "act-${it.episodeId}" }) { st ->
                            ActiveDownloadCard(
                                status = st,
                                padH = padH,
                                modifier = Modifier.animateItem(),
                                onPause = { c.downloads.pause(st.episodeId) },
                                onResume = { c.downloads.resume(st.episodeId) },
                                onRetry = { c.downloads.retry(st.episodeId) },
                                onCancel = { c.downloads.cancel(st.episodeId) },
                            )
                        }
                    }

                    if (groups.isNotEmpty()) {
                        item(key = "h-saved") {
                            Text(
                                "СКАЧАНО", style = Type.Overline, color = Nf.TextMute,
                                modifier = Modifier.padding(start = padH + 6.dp, end = padH, top = if (activeList.isNotEmpty()) 18.dp else 4.dp, bottom = 10.dp),
                            )
                        }
                        items(groups, key = { "grp-${it.animeId}" }) { anime ->
                            DownloadedAnimeCard(
                                anime = anime,
                                history = history,
                                padH = padH,
                                modifier = Modifier.animateItem(),
                                onOpenAnime = { open(anime.stub(), "downloads") },
                                onQuickPlay = { playDownloaded(ctx, anime, startEpisodeId = null, history = history) },
                                onPlay = { ep -> playDownloaded(ctx, anime, ep.episodeId, history) },
                                onDeleteEpisode = { ep -> confirmDeleteEp = ep },
                                onDeleteAnime = { confirmDeleteAnime = anime },
                            )
                        }
                    } else if (activeList.isEmpty()) {
                        item(key = "empty") {
                            Column(
                                Modifier.fillMaxWidth().padding(top = 72.dp, start = padH + 12.dp, end = padH + 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(Modifier.size(68.dp).clip(CircleShape).background(Nf.Violet.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.CloudDownload, null, tint = Nf.Violet, modifier = Modifier.size(32.dp))
                                }
                                Text("Пока ничего не скачано", style = Type.Title, color = Nf.Text, modifier = Modifier.padding(top = 18.dp))
                                Text(
                                    "Нажмите значок загрузки рядом с серией на странице тайтла — видео и субтитры сохранятся для просмотра без интернета",
                                    style = Type.Body, color = Nf.TextDim, textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClearAll) NfDialog(
        title = "Удалить все загрузки?",
        message = "Освободится ${formatBytes(state.totalBytes)}. История просмотра и списки Anime 365 сохранятся.",
        confirmText = "Удалить",
        destructive = true,
        onConfirm = { c.downloads.clearAll(); confirmClearAll = false },
        onDismiss = { confirmClearAll = false },
    )

    if (confirmCancelAll) NfDialog(
        title = "Отменить все загрузки в очереди?",
        message = "Недокачанные файлы будут удалены, уже готовые серии сохранятся.",
        confirmText = "Отменить все",
        destructive = true,
        onConfirm = { c.downloads.cancelAll(); confirmCancelAll = false },
        onDismiss = { confirmCancelAll = false },
    )

    confirmDeleteAnime?.let { anime ->
        NfDialog(
            title = "Удалить «${anime.title}»?",
            message = "Будут удалены все скачанные серии этого тайтла (${formatBytes(anime.totalBytes)}).",
            confirmText = "Удалить",
            destructive = true,
            onConfirm = { c.downloads.deleteAnime(anime.animeId); confirmDeleteAnime = null },
            onDismiss = { confirmDeleteAnime = null },
        )
    }

    confirmDeleteEp?.let { ep ->
        NfDialog(
            title = "Удалить ${ep.episodeLabel.lowercase()}?",
            message = "Освободится ${formatBytes(ep.sizeBytes)}.",
            confirmText = "Удалить",
            destructive = true,
            onConfirm = { c.downloads.delete(ep.episodeId); confirmDeleteEp = null },
            onDismiss = { confirmDeleteEp = null },
        )
    }
}

@Composable
private fun ActiveDownloadCard(
    status: DownloadStatus,
    padH: Dp,
    modifier: Modifier,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        modifier.padding(horizontal = padH, vertical = 5.dp).fillMaxWidth()
            .clip(RoundedCornerShape(20.dp)).background(Nf.Surface)
            .border(1.dp, Color(0x0DFFFFFF), RoundedCornerShape(20.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PosterImage(status.animePoster, Modifier.width(44.dp).aspectRatio(0.7f).clip(RoundedCornerShape(10.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(status.animeTitle, style = Type.Title.copy(fontSize = 14.5.sp), color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            when (status) {
                is DownloadStatus.Queued -> Text(
                    "${status.episodeLabel} · в очереди", style = Type.Caption, color = Nf.TextMute,
                    modifier = Modifier.padding(top = 2.dp),
                )
                is DownloadStatus.Running -> {
                    val pct = (status.progress * 100).toInt().coerceIn(0, 100)
                    val resolving = status.totalBytes == 0L && status.bytes == 0L
                    val sizeText = when {
                        status.totalBytes > 0L -> "$pct% · ${formatBytes(status.bytes)} из ${formatBytes(status.totalBytes)}"
                        status.bytes > 0L -> formatBytes(status.bytes)
                        else -> "получаю ссылку…"
                    }
                    Text("${status.episodeLabel} · $sizeText", style = Type.Caption, color = Nf.Violet, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                    if (resolving) {
                        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(4.dp).clip(CircleShape).shimmer())
                    } else {
                        val animProgress by animateFloatAsState(status.progress.coerceIn(0.03f, 1f), NfMotion.quickSpec(), label = "dl-prog")
                        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Nf.Line)) {
                            Box(Modifier.fillMaxWidth(animProgress).fillMaxHeight().clip(CircleShape).background(Nf.Violet))
                        }
                    }
                }
                is DownloadStatus.WaitingWifi -> Row(
                    Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Wifi, null, tint = Nf.Amber, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("${status.episodeLabel} · ждёт Wi-Fi", style = Type.Caption, color = Nf.Amber, maxLines = 1)
                }
                is DownloadStatus.Paused -> {
                    val pct = (status.progress * 100).toInt().coerceIn(0, 100)
                    val pctText = if (status.totalBytes > 0L) " · $pct%" else ""
                    Text(
                        "${status.episodeLabel} · на паузе$pctText",
                        style = Type.Caption,
                        color = Nf.TextDim,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    if (status.totalBytes > 0L) {
                        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Nf.Line)) {
                            Box(Modifier.fillMaxWidth(status.progress.coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(Nf.TextMute.copy(alpha = 0.65f)))
                        }
                    }
                }
                is DownloadStatus.Failed -> Text(
                    "${status.episodeLabel} · ${status.message}", style = Type.Caption, color = Nf.Red, maxLines = 2,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        when (status) {
            is DownloadStatus.Running, is DownloadStatus.Queued, is DownloadStatus.WaitingWifi -> {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Nf.SurfaceHi).pressable(0.88f, onClick = onPause),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Pause, "Пауза", tint = Nf.TextDim, modifier = Modifier.size(17.dp)) }
                Spacer(Modifier.width(6.dp))
            }
            is DownloadStatus.Paused -> {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Nf.Mint.copy(alpha = 0.16f)).pressable(0.88f, onClick = onResume),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.PlayArrow, "Продолжить", tint = Nf.Mint, modifier = Modifier.size(18.dp)) }
                Spacer(Modifier.width(6.dp))
            }
            is DownloadStatus.Failed -> {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Nf.Violet.copy(alpha = 0.16f)).pressable(0.88f, onClick = onRetry),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Refresh, "Повторить", tint = Nf.Violet, modifier = Modifier.size(18.dp)) }
                Spacer(Modifier.width(6.dp))
            }
        }
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(Nf.Ink).pressable(0.88f, onClick = onCancel),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Close, "Отменить", tint = Nf.TextDim, modifier = Modifier.size(17.dp)) }
    }
}

@Composable
private fun DownloadedAnimeCard(
    anime: DownloadedAnime,
    history: List<WatchEntry>,
    padH: Dp,
    modifier: Modifier,
    onOpenAnime: () -> Unit,
    onQuickPlay: () -> Unit,
    onPlay: (DownloadedEpisode) -> Unit,
    onDeleteEpisode: (DownloadedEpisode) -> Unit,
    onDeleteAnime: () -> Unit,
) {
    var expanded by rememberSaveable(anime.animeId) { mutableStateOf(anime.episodes.size <= 4) }
    val chevronAngle by animateFloatAsState(if (expanded) 180f else 0f, NfMotion.quickSpec(), label = "dl-exp")
    Column(
        modifier.padding(horizontal = padH, vertical = 6.dp).fillMaxWidth()
            .clip(RoundedCornerShape(22.dp)).background(Nf.Surface)
            .border(1.dp, Color(0x0DFFFFFF), RoundedCornerShape(22.dp))
            .animateContentSize(NfMotion.sizeSpec())
            .padding(14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pressable(0.985f) { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PosterImage(
                anime.poster,
                Modifier.width(50.dp).aspectRatio(0.7f).clip(RoundedCornerShape(12.dp))
                    .pressable(0.92f, onClick = onOpenAnime),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(anime.title, style = Type.Title.copy(fontSize = 15.5.sp), color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val n = anime.episodes.size
                Text(
                    "$n ${plural(n, "серия", "серии", "серий")} · ${formatBytes(anime.totalBytes)}",
                    style = Type.Caption, color = Nf.Mint, modifier = Modifier.padding(top = 3.dp),
                )
            }
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Nf.Violet.copy(alpha = 0.16f)).pressable(0.88f, onClick = onQuickPlay),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.PlayArrow, "Смотреть", tint = Nf.Violet, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Nf.Ink).pressable(0.88f, onClick = onDeleteAnime),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.DeleteOutline, "Удалить тайтл", tint = Nf.TextDim, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Rounded.ExpandMore, if (expanded) "Свернуть" else "Развернуть",
                tint = Nf.TextMute,
                modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = chevronAngle },
            )
        }
        if (expanded) {
            Box(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(1.dp).background(Nf.Line.copy(alpha = 0.55f)))
            val numberCounts = remember(anime.episodes) { anime.episodes.groupingBy { it.episodeNumber }.eachCount() }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                anime.episodes.forEach { ep ->
                    val watch = history.findForEpisode(anime.animeId, ep.episodeId, ep.episodeNumber, (numberCounts[ep.episodeNumber] ?: 0) > 1)
                    val finished = watch?.finished == true
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nf.Ink.copy(alpha = 0.55f))
                            .pressable(0.98f) { onPlay(ep) }.padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(36.dp).clip(RoundedCornerShape(11.dp))
                                    .background(if (finished) Nf.Mint.copy(alpha = 0.14f) else Nf.Violet.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (finished) Icon(Icons.Rounded.Check, null, tint = Nf.Mint, modifier = Modifier.size(18.dp))
                                else Text(
                                    if (ep.episodeNumber > 0) ep.episodeNumber.toString() else "▶",
                                    style = Type.Title.copy(fontSize = 14.sp), color = Nf.Violet,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(ep.episodeLabel, style = Type.Title.copy(fontSize = 14.5.sp), color = Nf.Text, maxLines = 1)
                                val sub = listOfNotNull(
                                    ep.studioName.takeIf { it.isNotBlank() },
                                    "${ep.height}p",
                                    formatBytes(ep.sizeBytes),
                                    watch?.takeIf { !it.finished && it.positionSec > 30 }?.let { remaining(it) },
                                ).joinToString(" · ")
                                Text(sub, style = Type.Caption, color = Nf.TextMute, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
                            }
                            Box(
                                Modifier.size(32.dp).clip(CircleShape).background(Nf.Violet.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.PlayArrow, "Смотреть", tint = Nf.Violet, modifier = Modifier.size(18.dp)) }
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).pressable(0.88f) { onDeleteEpisode(ep) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, "Удалить серию", tint = Nf.TextMute, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (watch != null && !finished && watch.progress > 0.01f) {
                            Box(Modifier.padding(top = 8.dp, end = 6.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(Nf.Line)) {
                                Box(Modifier.fillMaxWidth(watch.progress).fillMaxHeight().clip(CircleShape).background(Nf.Violet))
                            }
                        }
                    }
                }
            }
        }
    }
}
