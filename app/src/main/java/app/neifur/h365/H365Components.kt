@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.neifur.h365

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HistoryToggleOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.neifur.AnimeStub
import app.neifur.container
import app.neifur.core.runCatchingCancellable
import app.neifur.core.userMessage
import app.neifur.data.a365.AccountState
import app.neifur.data.a365.ListRecord
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.MirrorHealth
import app.neifur.data.a365.MirrorStatus
import app.neifur.data.a365.Series
import app.neifur.data.shikimori.kindLabel
import app.neifur.ui.LocalAccent
import app.neifur.ui.LocalAppearance
import app.neifur.ui.LocalNfColors
import app.neifur.ui.NavBarStyle
import app.neifur.ui.Nf
import app.neifur.ui.NfBottomSheet
import app.neifur.ui.NfMotion
import app.neifur.ui.NfPalette
import app.neifur.ui.PosterShape
import app.neifur.ui.ScoreBadge
import app.neifur.ui.Type
import app.neifur.ui.formatScore
import app.neifur.ui.pressable
import app.neifur.ui.rememberNfHaptics
import app.neifur.ui.rememberScreenLayout
import app.neifur.ui.screens.ListEditorContent
import app.neifur.ui.screens.StatusTileGrid
import app.neifur.ui.screens.quickWatchedFor
import app.neifur.ui.screens.statusColor
import app.neifur.ui.screens.statusIcon
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal val H365Rose = Color(0xFFFF4D8D)
internal val H365Pink = Color(0xFFFF85B3)

internal val H365Palette = NfPalette(
    ink = Color(0xFF0A080C),
    surface = Color(0xFF131018),
    surfaceHi = Color(0xFF1D1824),
    line = Color(0xFF2E2536),
    text = Color(0xFFFAF1F5),
    textDim = Color(0xFFBCA6B2),
    textMute = Color(0xFF7D6B77),
    accent = H365Rose,
    accentEnd = H365Pink,
    glass = Color(0xE6140F1A),
    glassBorder = Color(0x28FF85B3),
    borderLight = Color(0x18FFFFFF),
    scrimBadge = Color(0xCC0A080C),
    scrimChip = Color(0xBF131018),
)

private val H365ColorScheme = darkColorScheme(
    primary = H365Rose,
    onPrimary = Color(0xFF14090F),
    secondary = H365Pink,
    tertiary = Nf.Mint,
    background = H365Palette.ink,
    onBackground = H365Palette.text,
    surface = H365Palette.surface,
    onSurface = H365Palette.text,
    surfaceVariant = H365Palette.surfaceHi,
    onSurfaceVariant = H365Palette.textDim,
    outline = H365Palette.line,
    error = Nf.Red,
    surfaceContainer = H365Palette.surface,
    surfaceContainerHigh = H365Palette.surfaceHi,
    surfaceContainerLow = H365Palette.surface,
    surfaceContainerHighest = H365Palette.surfaceHi,
)

val LocalH365BlurPosters = compositionLocalOf { false }

@Composable
internal fun H365Theme(blurPosters: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = H365ColorScheme) {
        CompositionLocalProvider(
            LocalNfColors provides H365Palette,
            LocalAccent provides H365Rose,
            LocalH365BlurPosters provides blurPosters,
            content = content,
        )
    }
}

internal enum class H365Tab(val label: String, val icon: ImageVector) {
    Home("Главная", Icons.Rounded.Home),
    Catalog("Каталог", Icons.Rounded.Explore),
    Releases("Новинки", Icons.Rounded.Bolt),
    Lists("Списки", Icons.Rounded.Bookmark),
}

@Composable
internal fun H365Wordmark(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text("neifur", style = Type.Display.copy(fontSize = 20.sp), color = Nf.Text)
        Spacer(Modifier.width(7.dp))
        Row(
            Modifier.clip(RoundedCornerShape(8.dp))
                .background(Brush.horizontalGradient(listOf(H365Rose, H365Pink)))
                .padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(Icons.Rounded.Favorite, null, tint = Nf.Ink, modifier = Modifier.size(11.dp))
            Text("H365", style = Type.Caption.copy(fontWeight = FontWeight.ExtraBold, fontSize = 11.sp), color = Nf.Ink)
        }
    }
}

@Composable
internal fun H365PosterImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    allowBlur: Boolean = true,
) {
    val ctx = LocalContext.current
    val loader = remember(ctx) { ctx.container.h365.imageLoader }
    val resolved = remember(url) { normalizeH365PosterUrl(url)?.takeIf { it.isNotBlank() } }
    val blur = allowBlur && LocalH365BlurPosters.current
    var failed by remember(resolved) { mutableStateOf(false) }

    val privacyMod = when {
        !blur -> Modifier
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> Modifier.blur(22.dp)
        else -> Modifier.alpha(0.14f)
    }

    if (resolved == null || failed) {
        Box(modifier.background(Nf.SurfaceHi), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Favorite, null, tint = H365Rose.copy(alpha = 0.5f), modifier = Modifier.size(22.dp))
        }
        return
    }
    AsyncImage(
        model = remember(resolved, ctx) {
            ImageRequest.Builder(ctx).data(resolved).crossfade(180).build()
        },
        imageLoader = loader,
        onError = { failed = true },
        contentDescription = null,
        contentScale = contentScale,
        modifier = modifier.background(Nf.Surface).then(privacyMod),
    )
}

@Composable
internal fun H365AvatarImage(
    url: String?,
    name: String?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
) {
    val ctx = LocalContext.current
    val loader = remember(ctx) { ctx.container.h365.imageLoader }
    val resolved = remember(url) { normalizeH365PosterUrl(url)?.takeIf { it.isNotBlank() } }
    var failed by remember(resolved) { mutableStateOf(false) }
    if (resolved == null || failed) {
        val initial = remember(name) {
            name?.trim()?.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString()
        }
        Box(modifier.background(Nf.SurfaceHi), contentAlignment = Alignment.Center) {
            if (initial != null) {
                Text(initial, style = Type.Title.copy(fontSize = (iconSize.value * 0.85f).sp), color = H365Rose)
            } else {
                Icon(Icons.Rounded.Person, null, tint = Nf.TextDim, modifier = Modifier.size(iconSize))
            }
        }
        return
    }
    AsyncImage(
        model = remember(resolved, ctx) {
            ImageRequest.Builder(ctx).data(resolved).crossfade(180).build()
        },
        imageLoader = loader,
        onError = { failed = true },
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.background(Nf.Surface),
    )
}

@Composable
internal fun H365PosterCard(
    s: Series,
    modifier: Modifier = Modifier,
    width: Dp? = 128.dp,
    listStatus: ListStatus? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val showScore = LocalAppearance.current.showPosterScore
    Column(
        (if (width != null) modifier.width(width) else modifier).pressable(onLongClick = onLongClick, onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.7f).clip(PosterShape)) {
            H365PosterImage(s.posterUrl ?: s.posterUrlSmall, Modifier.fillMaxSize())
            if (showScore) {
                ScoreBadge(s.score, Modifier.align(Alignment.TopStart).padding(7.dp))
            }
            if (listStatus != null) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(7.dp).size(22.dp).clip(CircleShape).background(Nf.ScrimChip),
                    contentAlignment = Alignment.Center,
                ) { Icon(statusIcon(listStatus), listStatus.title, tint = statusColor(listStatus), modifier = Modifier.size(14.dp)) }
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(s.title, style = Type.Label, color = Nf.Text, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val meta = listOfNotNull(s.year.takeIf { it > 0 }?.toString(), kindLabel(s.type).takeIf { it.isNotBlank() }).joinToString(" · ")
        Text(meta.ifBlank { " " }, style = Type.Caption, color = Nf.TextMute, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
internal fun H365Chip(
    label: String,
    selected: Boolean,
    tint: Color = H365Rose,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val progress by animateFloatAsState(if (selected) 1f else 0f, NfMotion.quickSpec(), label = "hc-p")
    val bg = lerp(Nf.Surface, tint.copy(alpha = 0.2f).compositeOver(Nf.Surface), progress)
    val br = lerp(Nf.Line, tint.copy(alpha = 0.55f).compositeOver(Nf.Surface), progress)
    val fg = lerp(Nf.TextDim, Nf.Text, progress)
    Row(
        Modifier.height(36.dp).clip(CircleShape).background(bg).border(1.dp, br, CircleShape)
            .pressable(0.94f, onClick = onClick).padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = if (selected) tint else Nf.TextMute, modifier = Modifier.size(15.dp))
        Text(label, style = Type.Label, color = fg, maxLines = 1)
    }
}

@Composable
internal fun H365BottomBar(
    current: H365Tab,
    onSelect: (H365Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (LocalAppearance.current.navBar) {
        NavBarStyle.Floating -> H365FloatingBar(current, onSelect, modifier)
        NavBarStyle.Classic -> H365ClassicBar(current, onSelect, modifier)
    }
}

@Composable
private fun H365FloatingBar(current: H365Tab, onSelect: (H365Tab) -> Unit, modifier: Modifier = Modifier) {
    val tabs = H365Tab.entries
    val sel = tabs.indexOf(current).coerceAtLeast(0)
    val haptics = rememberNfHaptics()
    val layout = rememberScreenLayout()
    val weights = tabs.indices.map { i ->
        animateFloatAsState(if (i == sel) 2.1f else 1f, NfMotion.SpringGentle, label = "hw$i").value
    }
    val pos by animateFloatAsState(sel.toFloat(), NfMotion.SpringGentle, label = "hpos")
    BoxWithConstraints(
        modifier.navigationBarsPadding()
            .padding(start = layout.horizontalPadding, end = layout.horizontalPadding, bottom = 14.dp)
            .widthIn(max = 460.dp).fillMaxWidth().height(62.dp)
            .shadow(28.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape).background(Nf.Glass).border(1.dp, Nf.GlassBorder, CircleShape)
            .padding(6.dp),
    ) {
        val total = constraints.maxWidth.toFloat()
        val sum = weights.sum()
        fun left(i: Int) = weights.take(i).sum() / sum * total
        fun width(i: Int) = weights[i] / sum * total
        val i0 = pos.toInt().coerceIn(0, tabs.lastIndex)
        val i1 = (i0 + 1).coerceAtMost(tabs.lastIndex)
        val f = (pos - i0).coerceIn(0f, 1f)
        val x = left(i0) + (left(i1) - left(i0)) * f
        val w = width(i0) + (width(i1) - width(i0)) * f
        val density = LocalDensity.current
        Box(
            Modifier.offset { IntOffset(x.roundToInt(), 0) }.width(with(density) { w.toDp() }).fillMaxHeight()
                .clip(CircleShape).background(H365Rose.copy(alpha = 0.2f)),
        )
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { i, tab ->
                val selected = i == sel
                val tint by animateColorAsState(if (selected) H365Rose else Nf.TextMute, NfMotion.colorSpec(), label = "htint")
                val iconScale by animateFloatAsState(if (selected) 1f else 0.92f, NfMotion.SpringSnappy, label = "his")
                Row(
                    Modifier.weight(weights[i]).fillMaxHeight().clip(CircleShape)
                        .clickable(remember { MutableInteractionSource() }, indication = null) {
                            if (!selected) haptics.tick()
                            onSelect(tab)
                        }
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(tab.icon, tab.label, tint = tint, modifier = Modifier.size(22.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale })
                    AnimatedVisibility(
                        selected,
                        enter = expandHorizontally(tween(240, easing = NfMotion.EaseEmphasized)) + fadeIn(tween(180, 60)),
                        exit = shrinkHorizontally(tween(180, easing = NfMotion.EaseStandard)) + fadeOut(tween(100)),
                    ) {
                        Row {
                            Spacer(Modifier.width(8.dp))
                            Text(tab.label, style = Type.Label, color = Nf.Text, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun H365ClassicBar(current: H365Tab, onSelect: (H365Tab) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberNfHaptics()
    Column(
        modifier.fillMaxWidth()
            .background(Nf.Surface)
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nf.Line.copy(alpha = 0.75f)))
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            H365Tab.entries.forEach { t ->
                val selected = t == current
                val tint by animateColorAsState(if (selected) H365Rose else Nf.TextMute, NfMotion.colorSpec(), label = "hc-t")
                val pillBg by animateColorAsState(if (selected) H365Rose.copy(alpha = 0.18f) else Color.Transparent, NfMotion.colorSpec(), label = "hc-p")
                val iconScale by animateFloatAsState(if (selected) 1.04f else 0.94f, NfMotion.SpringSnappy, label = "hc-s")
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp))
                        .clickable(remember { MutableInteractionSource() }, indication = null) {
                            if (!selected) haptics.tick()
                            onSelect(t)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.width(52.dp).height(30.dp).clip(CircleShape).background(pillBg), contentAlignment = Alignment.Center) {
                        Icon(t.icon, t.label, tint = tint, modifier = Modifier.size(21.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale })
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(t.label, style = Type.Caption.copy(fontSize = 11.sp), color = if (selected) Nf.Text else Nf.TextMute, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun H365QuickSheet(
    stub: AnimeStub,
    series: Series? = null,
    vault: H365Vault,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onSignIn: () -> Unit,
    onNotice: (String) -> Unit,
    onForgetHistory: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val haptics = rememberNfHaptics()
    val scope = rememberCoroutineScope()
    val account by vault.account.collectAsStateWithLifecycle()
    val listsState by vault.listsState.collectAsStateWithLifecycle()
    val favorites by vault.favorites.collectAsStateWithLifecycle()
    val signedIn = account is AccountState.SignedIn
    val sid = stub.id.toLongOrNull()?.takeIf { it > 0L }
    val listed = sid?.let { listsState.titles[it] }
    val currentStatus = listed?.status
    val currentWatched = listed?.entry?.watched ?: 0
    val currentScore = listed?.entry?.score
    val total = listed?.total ?: series?.numberOfEpisodes?.takeIf { it > 0 }
    val isMovie = series?.isMovie == true || listed?.series?.isMovie == true || stub.kind.equals("movie", true)
    val isFav = remember(favorites, stub.id) { favorites.any { it.id == stub.id } }

    var openFullEditor by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var shownStatus by remember { mutableStateOf(currentStatus) }
    var shownFav by remember { mutableStateOf(isFav) }
    if (!closing) {
        shownStatus = currentStatus
        shownFav = isFav
    }

    fun closeThen(after: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheetState.hide()
            } finally {
                onDismiss()
                after()
            }
        }
    }

    NfBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) { dismiss ->
        AnimatedContent(
            targetState = openFullEditor && sid != null,
            contentAlignment = Alignment.BottomCenter,
            transitionSpec = {
                val dir = if (targetState) 1 else -1
                ((slideInHorizontally(tween(NfMotion.Medium, easing = NfMotion.EaseEmphasized)) { dir * it / 4 } + fadeIn(tween(NfMotion.Fast))) togetherWith
                    (slideOutHorizontally(tween(NfMotion.Fast)) { -dir * it / 4 } + fadeOut(tween(120))))
                    .using(SizeTransform(clip = false) { _, _ -> NfMotion.sizeSpec() })
            },
            label = "h365-quick-ed",
        ) { full ->
            if (full && sid != null) {
                ListEditorContent(
                    title = stub.title,
                    record = listed?.let { ListRecord(it.status, it.entry.watched, it.entry.score) } ?: ListRecord(null, 0, null),
                    total = total,
                    aired = listed?.aired,
                    isMovie = isMovie,
                    airing = (series ?: listed?.series)?.airing == true,
                    onDismissAnimated = dismiss,
                    onChange = { st, w, sc ->
                        scope.launch {
                            vault.updateList(sid, st, w, sc, series = series ?: listed?.series, title = stub.title)
                                .onFailure { onNotice(it.userMessage()) }
                        }
                    },
                )
            } else {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 18.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        H365PosterImage(stub.poster, Modifier.width(54.dp).aspectRatio(0.7f).clip(RoundedCornerShape(12.dp)))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stub.title, style = Type.Title.copy(fontSize = 16.sp), color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                formatScore(stub.score)?.let { s ->
                                    Icon(Icons.Rounded.Star, null, tint = Nf.Amber, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text(s, style = Type.Label, color = Nf.Text)
                                    Spacer(Modifier.width(8.dp))
                                }
                                val meta = listOfNotNull(stub.year?.toString(), kindLabel(stub.kind).takeIf { it.isNotBlank() }).joinToString(" · ")
                                if (meta.isNotBlank()) Text(meta, style = Type.Caption, color = Nf.TextMute, maxLines = 1)
                            }
                            shownStatus?.let { st ->
                                val sc = statusColor(st)
                                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(7.dp).clip(CircleShape).background(sc))
                                    Spacer(Modifier.width(6.dp))
                                    Text("В списке «${st.title}»", style = Type.Caption, color = sc, maxLines = 1)
                                }
                            }
                        }
                    }

                    if (signedIn && sid != null) {
                        Column(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusTileGrid(selected = shownStatus) { st ->
                                if (closing) return@StatusTileGrid
                                haptics.tick()
                                if (st == shownStatus) {
                                    closeThen()
                                } else {
                                    val w = quickWatchedFor(st, currentWatched, total, listed?.aired, isMovie)
                                    closeThen { onNotice("В «${st.title}» · ${stub.title}") }
                                    scope.launch {
                                        vault.updateList(sid, st, w, currentScore, series = series ?: listed?.series, title = stub.title)
                                            .onFailure { onNotice(it.userMessage()) }
                                    }
                                }
                            }
                            if (shownStatus != null) {
                                Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(Nf.SurfaceHi)
                                            .border(1.dp, Nf.Line, RoundedCornerShape(14.dp))
                                            .pressable(0.96f) {
                                                if (closing) return@pressable
                                                haptics.tick()
                                                openFullEditor = true
                                            }.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(Icons.Rounded.Tune, null, tint = H365Rose, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Серии и оценка", style = Type.Label, color = Nf.Text, maxLines = 1)
                                    }
                                    Row(
                                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(Nf.Red.copy(alpha = 0.12f))
                                            .border(1.dp, Nf.Red.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                                            .pressable(0.96f) {
                                                if (closing) return@pressable
                                                haptics.confirm()
                                                closeThen { onNotice("Убрано из списка · ${stub.title}") }
                                                scope.launch {
                                                    vault.updateList(sid, null, 0, null).onFailure { onNotice(it.userMessage()) }
                                                }
                                            }.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, null, tint = Nf.Red, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Убрать", style = Type.Label, color = Nf.Red, maxLines = 1)
                                    }
                                }
                            }
                        }
                    } else if (!signedIn) {
                        Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            H365QuickActionRow(
                                icon = if (shownFav) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                tint = if (shownFav) H365Rose else Nf.TextDim,
                                title = if (shownFav) "Убрать из избранного" else "В избранное на телефоне",
                            ) {
                                if (closing) return@H365QuickActionRow
                                haptics.confirm()
                                val msg = if (shownFav) "Убрано из избранного" else "Добавлено в избранное"
                                closeThen { onNotice(msg) }
                                scope.launch { vault.prefs.toggleFavorite(stub.saved()) }
                            }
                            H365QuickActionRow(Icons.Rounded.Lock, H365Rose, "Войти в Hentai 365") {
                                if (closing) return@H365QuickActionRow
                                closeThen(onSignIn)
                            }
                        }
                    }

                    Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (onForgetHistory != null) {
                            H365QuickActionRow(Icons.Rounded.HistoryToggleOff, Nf.Amber, "Убрать из истории просмотра") {
                                if (closing) return@H365QuickActionRow
                                haptics.confirm()
                                closeThen {
                                    onForgetHistory()
                                    onNotice("Убрано из «Продолжить просмотр»")
                                }
                            }
                        }
                        if (sid != null) {
                            H365QuickActionRow(Icons.Rounded.Share, Nf.TextDim, "Поделиться ссылкой") {
                                if (closing) return@H365QuickActionRow
                                haptics.tick()
                                closeThen {
                                    scope.launch {
                                        val base = runCatching { vault.api.baseUrl() }.getOrDefault("https://hentai365.org")
                                        val intent = Intent.createChooser(
                                            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${stub.title}\n$base/catalog/$sid"),
                                            "Поделиться",
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        runCatching { ctx.startActivity(intent) }
                                    }
                                }
                            }
                        }
                        H365QuickActionRow(Icons.AutoMirrored.Rounded.OpenInNew, Nf.TextDim, "Открыть страницу") {
                            if (closing) return@H365QuickActionRow
                            closeThen(onOpen)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun H365QuickActionRow(icon: ImageVector, tint: Color, title: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pressable(0.98f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(12.dp))
        Text(title, style = Type.Label.copy(fontSize = 14.sp), color = Nf.Text, modifier = Modifier.weight(1f))
    }
}

@SuppressLint("SetJavaScriptEnabled")
internal fun privateWebHosts(visited: Collection<String>): Set<String> {
    val hosts = (H365_BUILTIN_MIRRORS + H365_EXTRA_HOSTS).toSet()
    return hosts + visited.filter { host -> hosts.any { host == it || host.endsWith(".$it") } }
}

/** WebView storage is process-wide. Only expire cookies for the private site's own origins. */
internal fun clearH365WebData(visited: Collection<String> = emptyList()) {
    runCatching {
        val cm = CookieManager.getInstance()
        val storage = android.webkit.WebStorage.getInstance()
        val hosts = privateWebHosts(visited)
        hosts.forEach { host ->
            val origin = "https://$host"
            storage.deleteOrigin(origin)
            val domains = hosts.filter { host == it || host.endsWith(".$it") }
            for (path in listOf("/", "/users", "/users/", "/users/login")) {
                val url = origin + path
                val names = cm.getCookie(url).orEmpty().split(';').map { it.substringBefore('=').trim() }
                for (name in names.filter { it.isNotBlank() }) {
                    val expired = "$name=; Max-Age=0; Path=$path; Secure; HttpOnly"
                    cm.setCookie(url, expired)
                    domains.forEach { cm.setCookie(url, "$expired; Domain=$it") }
                }
            }
        }
        cm.flush()
    }
}

@Composable
internal fun H365SignInSheet(vault: H365Vault, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val mainAccount by vault.mainAccount.collectAsStateWithLifecycle()
    val mainProfile = (mainAccount as? AccountState.SignedIn)?.profile

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var linkingMain by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showWeb by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun doLinkMain() {
        if (busy || linkingMain) return
        linkingMain = true
        error = null
        scope.launch {
            vault.linkMainAccount()
                .onSuccess { onDismiss() }
                .onFailure { error = it.userMessage() }
            linkingMain = false
        }
    }

    fun doLogin() {
        if (busy || linkingMain || email.isBlank() || password.isBlank()) return
        busy = true
        error = null
        scope.launch {
            runCatchingCancellable { vault.login(email, password) }
                .onSuccess { onDismiss() }
                .onFailure { error = it.userMessage() }
            busy = false
        }
    }

    NfBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
                        .background(H365Rose.copy(alpha = 0.16f))
                        .border(1.dp, H365Rose.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Favorite, null, tint = H365Rose, modifier = Modifier.size(19.dp)) }
                Column {
                    Text("Вход в Hentai 365", style = Type.Display, color = Nf.Text)
                    Text("Аккаунт Anime 365 подходит к обоим сайтам", style = Type.Caption, color = Nf.TextMute)
                }
            }

            if (mainProfile != null) {
                Column(
                    Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(18.dp))
                        .background(Brush.horizontalGradient(listOf(H365Rose.copy(alpha = 0.16f), Nf.SurfaceHi)))
                        .border(1.dp, H365Rose.copy(alpha = 0.38f), RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        H365AvatarImage(mainProfile.avatarUrl, mainProfile.name, Modifier.size(40.dp).clip(CircleShape), iconSize = 18.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(mainProfile.name, style = Type.Title, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Основной аккаунт Neifur 365", style = Type.Caption, color = Nf.TextDim)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp))
                            .background(Brush.horizontalGradient(listOf(H365Rose, H365Pink)))
                            .pressable(0.97f, enabled = !linkingMain && !busy) { doLinkMain() },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        if (linkingMain) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Nf.Ink)
                        else Text("Войти как ${mainProfile.name}", style = Type.Title.copy(fontSize = 14.5.sp), color = Nf.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(1.dp).background(Nf.Line))
                    Text("или другой аккаунт", style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(horizontal = 10.dp))
                    Box(Modifier.weight(1f).height(1.dp).background(Nf.Line))
                }
            }

            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nf.SurfaceHi).border(1.dp, Nf.Line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 13.dp)) {
                if (email.isEmpty()) Text("E-mail", style = Type.Body, color = Nf.TextMute)
                BasicTextField(
                    value = email, onValueChange = { email = it; error = null }, singleLine = true,
                    textStyle = Type.Body.copy(color = Nf.Text), cursorBrush = SolidColor(H365Rose),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nf.SurfaceHi).border(1.dp, Nf.Line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (password.isEmpty()) Text("Пароль", style = Type.Body, color = Nf.TextMute)
                    BasicTextField(
                        value = password, onValueChange = { password = it; error = null }, singleLine = true,
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        textStyle = Type.Body.copy(color = Nf.Text), cursorBrush = SolidColor(H365Rose),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { doLogin() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Icon(
                    if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null,
                    tint = Nf.TextMute,
                    modifier = Modifier.size(28.dp).clip(CircleShape).pressable(0.88f) { showPass = !showPass }.padding(4.dp),
                )
            }
            AnimatedVisibility(error != null) { Text(error.orEmpty(), style = Type.Caption, color = Nf.Red) }
            Row(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (mainProfile != null) Nf.SurfaceHi else H365Rose)
                    .then(if (mainProfile != null) Modifier.border(1.dp, H365Rose.copy(alpha = 0.45f), RoundedCornerShape(14.dp)) else Modifier)
                    .pressable(0.97f, enabled = !busy && !linkingMain) { doLogin() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = if (mainProfile != null) H365Rose else Nf.Ink)
                else Text("Войти", style = Type.Title.copy(fontSize = 15.sp), color = if (mainProfile != null) Nf.Text else Nf.Ink)
            }
            Row(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).background(Nf.SurfaceHi)
                    .border(1.dp, Nf.Line, RoundedCornerShape(14.dp)).pressable(0.97f) { showWeb = true },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.Language, null, tint = Nf.TextDim, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text("Войти через сайт", style = Type.Label, color = Nf.TextDim)
            }
        }
    }

    if (showWeb) {
        val webScope = rememberCoroutineScope()
        val visited = remember { mutableSetOf<String>() }
        var progress by remember { mutableIntStateOf(0) }
        var importing by remember { mutableStateOf(false) }
        var disposed by remember { mutableStateOf(false) }
        var webViewRef by remember { mutableStateOf<WebView?>(null) }
        DisposableEffect(Unit) {
            onDispose {
                disposed = true
                webViewRef?.let { wv ->
                    wv.stopLoading()
                    wv.webViewClient = WebViewClient()
                    wv.clearHistory()
                    wv.destroy()
                }
                clearH365WebData(visited)
                webViewRef = null
            }
        }
        Dialog(onDismissRequest = { showWeb = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(Nf.Ink).statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Close, "Закрыть", tint = Nf.Text, modifier = Modifier.size(36.dp).clip(CircleShape).pressable(0.9f) { showWeb = false }.padding(6.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Вход на Hentai 365", style = Type.Title, color = Nf.Text)
                }
                if (progress in 1..99 || importing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = H365Rose)
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { c ->
                        WebView(c).apply {
                            webViewRef = this
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.userAgentString = vault.api.userAgent
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                    url?.let { android.net.Uri.parse(it).host }?.let { visited.add(it) }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (disposed) return
                                    progress = 100
                                    if (url == null || importing) return
                                    val host = android.net.Uri.parse(url).host
                                    if (vault.api.isSiteHost(host) && !url.contains("/users/login")) {
                                        val cookie = cm.getCookie(url).orEmpty()
                                        if (cookie.isNotBlank()) {
                                            importing = true
                                            webScope.launch {
                                                val p = runCatchingCancellable { vault.adoptWebCookies(cookie) }.getOrNull()
                                                if (disposed) return@launch
                                                importing = false
                                                if (p != null) {
                                                    showWeb = false
                                                    onDismiss()
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            webScope.launch {
                                val base = runCatching { vault.api.baseUrl() }.getOrDefault("https://hentai365.org")
                                if (!disposed) loadUrl("$base/users/login")
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal fun H365SettingsSheet(
    vault: H365Vault,
    onWipeRequest: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val flagSecure by vault.flagSecure.collectAsStateWithLifecycle()
    val blur by vault.blurPosters.collectAsStateWithLifecycle()
    val autoLock by vault.autoLockOnBackground.collectAsStateWithLifecycle()
    val quickEntry by vault.quickEntry.collectAsStateWithLifecycle()
    val activeMirror by vault.prefs.mirror.collectAsStateWithLifecycle(H365_BUILTIN_MIRRORS.first())

    var mirrors by remember { mutableStateOf<List<MirrorStatus>?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun probeMirrors() {
        if (busy) return
        busy = true
        scope.launch {
            mirrors = runCatchingCancellable { vault.api.probeAll() }.getOrDefault(emptyList())
            busy = false
        }
    }

    LaunchedEffect(Unit) { probeMirrors() }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    NfBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) { dismiss ->
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(13.dp))
                        .background(H365Rose.copy(alpha = 0.16f))
                        .border(1.dp, H365Rose.copy(alpha = 0.35f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Favorite, null, tint = H365Rose, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Настройки H365", style = Type.Display.copy(fontSize = 19.sp), color = Nf.Text)
                    Text("Адреса, приватность и очистка", style = Type.Caption, color = Nf.TextMute)
                }
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Nf.SurfaceHi)
                        .pressable(0.88f, enabled = !busy) { probeMirrors() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = H365Rose)
                    else Icon(Icons.Rounded.Refresh, "Проверить адреса", tint = Nf.TextDim, modifier = Modifier.size(18.dp))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                H365_BUILTIN_MIRRORS.forEach { host ->
                    val st = mirrors?.firstOrNull { it.host == host }
                    val on = activeMirror == host || (activeMirror == null && host == H365_BUILTIN_MIRRORS.first())
                    val progress by animateFloatAsState(if (on) 1f else 0f, NfMotion.quickSpec(), label = "hs-m-$host")
                    val bg = lerp(Nf.SurfaceHi, H365Rose.copy(alpha = 0.16f).compositeOver(Nf.SurfaceHi), progress)
                    val br = lerp(Nf.Line, H365Rose.copy(alpha = 0.55f).compositeOver(Nf.SurfaceHi), progress)
                    val statusLabel = when (st?.health) {
                        MirrorHealth.Ok, MirrorHealth.Slow -> "${st.millis} мс"
                        MirrorHealth.Blocked -> "блок"
                        MirrorHealth.Down -> "оффлайн"
                        null -> "…"
                    }
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(bg)
                            .border(1.dp, br, RoundedCornerShape(14.dp))
                            .pressable(0.95f) { scope.launch { vault.api.pick(host) } }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(host, style = Type.Caption, color = lerp(Nf.TextDim, Nf.Text, progress), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            statusLabel,
                            style = Type.Caption.copy(fontSize = 10.5.sp),
                            color = when (st?.health) {
                                MirrorHealth.Ok -> Nf.Mint
                                MirrorHealth.Slow -> Nf.Amber
                                MirrorHealth.Blocked, MirrorHealth.Down -> Nf.Red
                                null -> Nf.TextMute
                            },
                        )
                    }
                }
            }

            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nf.SurfaceHi)
                    .border(1.dp, Nf.Line, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                H365SwitchRow(Icons.Rounded.Lock, "Защита от скриншотов", "Скрывает экран в «Недавних»", flagSecure) {
                    scope.launch { vault.prefs.setFlagSecure(it) }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Nf.Line.copy(alpha = 0.5f)))
                H365SwitchRow(Icons.Rounded.Visibility, "Размывать обложки", "Мягкий блюр всех постеров", blur) {
                    scope.launch { vault.prefs.setBlurPosters(it) }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Nf.Line.copy(alpha = 0.5f)))
                H365SwitchRow(Icons.AutoMirrored.Rounded.Logout, "Выходить при сворачивании", "Закрывает H365 при уходе в фон", autoLock) {
                    scope.launch { vault.prefs.setAutoLockOnBackground(it) }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Nf.Line.copy(alpha = 0.5f)))
                H365SwitchRow(Icons.Rounded.Bolt, "Быстрый вход", "Удержание вкладки «Настройки»", quickEntry) {
                    scope.launch { vault.prefs.setQuickEntry(it) }
                }
            }

            Row(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp))
                    .background(Nf.Red.copy(alpha = 0.12f))
                    .border(1.dp, Nf.Red.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .pressable(0.97f) {
                        dismiss()
                        onWipeRequest()
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.DeleteOutline, null, tint = Nf.Red, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(7.dp))
                Text("Скрыть и очистить всё", style = Type.Label, color = Nf.Red)
            }
        }
    }
}

@Composable
private fun H365SwitchRow(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (checked) H365Rose else Nf.TextMute, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.Label.copy(fontSize = 13.5.sp), color = Nf.Text)
            Text(subtitle, style = Type.Caption, color = Nf.TextMute, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Nf.Ink,
                checkedTrackColor = H365Rose,
                uncheckedThumbColor = Nf.TextDim,
                uncheckedTrackColor = Nf.Ink,
                uncheckedBorderColor = Nf.Line,
            ),
        )
    }
}

internal fun copyToClipboard(ctx: android.content.Context, label: String, text: String) {
    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text))
}
