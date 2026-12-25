@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.neifur.h365

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.neifur.AnimeStub
import app.neifur.container
import app.neifur.core.runCatchingCancellable
import app.neifur.core.userMessage
import app.neifur.data.WatchEntry
import app.neifur.data.a365.AccountState
import app.neifur.data.a365.Episode
import app.neifur.data.a365.ListEntry
import app.neifur.data.a365.ListStatus
import app.neifur.ui.screens.ListOrder
import app.neifur.data.a365.Series
import app.neifur.data.a365.Translation
import app.neifur.data.a365.TranslationKind
import app.neifur.data.findForEpisode
import app.neifur.data.shikimori.kindLabel
import app.neifur.player.PlayerActivity
import app.neifur.ui.LocalAccent
import app.neifur.ui.LocalNfColors
import app.neifur.ui.Nf
import app.neifur.ui.NfBottomSheet
import app.neifur.ui.NfDialog
import app.neifur.ui.NfMotion
import app.neifur.ui.NfPalette
import app.neifur.ui.PosterShape
import app.neifur.ui.Type
import app.neifur.ui.pressable
import app.neifur.ui.rememberScreenLayout
import app.neifur.ui.screens.statusColor
import app.neifur.ui.shimmer
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private val H365Rose = Color(0xFFFF4D8D)
private val H365Pink = Color(0xFFFF85B3)

private val H365Palette = NfPalette(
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

val LocalH365BlurPosters = compositionLocalOf { false }

@Composable
private fun H365Theme(blurPosters: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalNfColors provides H365Palette,
        LocalAccent provides H365Rose,
        LocalH365BlurPosters provides blurPosters,
        content = content,
    )
}

@Composable
private fun H365PosterImage(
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
            Text("H365", style = Type.Label, color = H365Rose.copy(alpha = 0.85f))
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

private enum class H365Tab(val label: String, val icon: ImageVector) {
    Home("Главная", Icons.Rounded.Home),
    Catalog("Каталог", Icons.Rounded.Explore),
    Releases("Новинки", Icons.Rounded.Bolt),
    Lists("Списки", Icons.Rounded.Bookmark),
}

@Composable
fun H365RootScreen(onExit: () -> Unit) {
    val ctx = LocalContext.current
    val vault = remember(ctx) { ctx.container.h365 }
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    val flagSecure by vault.flagSecure.collectAsStateWithLifecycle()
    val blurPosters by vault.blurPosters.collectAsStateWithLifecycle()
    val autoLock by vault.autoLockOnBackground.collectAsStateWithLifecycle()
    val account by vault.account.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(H365Tab.Home) }
    var detail by remember { mutableStateOf<Pair<Long, AnimeStub>?>(null) }
    var showSignIn by remember { mutableStateOf(false) }
    var showWipeConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vault.refreshAccount() }

    DisposableEffect(flagSecure, ctx) {
        val window = (ctx as? Activity)?.window
        if (window != null) {
            if (flagSecure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    DisposableEffect(lifecycle, autoLock) {
        val obs = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> vault.launchingPlayer = false
                Lifecycle.Event.ON_STOP -> {
                    if (autoLock && !vault.launchingPlayer) {
                        vault.clearImageMemoryCache()
                        onExit()
                    }
                }
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            vault.clearImageMemoryCache()
        }
    }

    BackHandler {
        if (detail != null) detail = null else onExit()
    }

    val openSeries: (Series) -> Unit = { s -> detail = s.id to s.h365Stub() }
    val openEntry: (Long, AnimeStub) -> Unit = { id, stub -> detail = id to stub }

    H365Theme(blurPosters = blurPosters) {
        Box(Modifier.fillMaxSize().background(Nf.Ink)) {
            val activeDetail = detail
            if (activeDetail != null) {
                H365DetailScreen(
                    seriesId = activeDetail.first,
                    stub = activeDetail.second,
                    vault = vault,
                    onSignIn = { showSignIn = true },
                    onBack = { detail = null },
                )
            } else {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    // Top bar
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("neifur", style = Type.Display.copy(fontSize = 20.sp), color = Nf.Text)
                        Spacer(Modifier.width(7.dp))
                        Text(
                            "H365",
                            style = Type.Caption.copy(fontWeight = FontWeight.ExtraBold),
                            color = Nf.Ink,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                .background(Brush.horizontalGradient(listOf(H365Rose, H365Pink)))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier.size(38.dp).clip(CircleShape)
                                .background(if (blurPosters) H365Rose.copy(alpha = 0.2f) else Nf.Surface)
                                .border(1.dp, if (blurPosters) H365Rose.copy(alpha = 0.45f) else Nf.Line, CircleShape)
                                .pressable(0.9f) { scope.launch { vault.prefs.setBlurPosters(!blurPosters) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (blurPosters) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                "Размытие обложек",
                                tint = if (blurPosters) H365Rose else Nf.TextDim,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.size(38.dp).clip(CircleShape).background(Nf.Surface)
                                .border(1.dp, Nf.Line, CircleShape)
                                .pressable(0.9f) {
                                    vault.clearImageMemoryCache()
                                    onExit()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Close, "Выйти из H365", tint = Nf.TextDim, modifier = Modifier.size(19.dp))
                        }
                    }

                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        AnimatedContent(
                            targetState = tab,
                            transitionSpec = { fadeIn(NfMotion.quickSpec()) togetherWith fadeOut(NfMotion.quickSpec()) },
                            label = "h365-tab",
                        ) { cur ->
                            when (cur) {
                                H365Tab.Home -> H365HomeTab(vault, account, onSignIn = { showSignIn = true }, onOpen = openSeries, onOpenStub = openEntry)
                                H365Tab.Catalog -> H365CatalogTab(vault, onOpen = openSeries)
                                H365Tab.Releases -> H365ReleasesTab(vault, onOpen = openSeries)
                                H365Tab.Lists -> H365ListsTab(
                                    vault = vault,
                                    account = account,
                                    onSignIn = { showSignIn = true },
                                    onOpen = openEntry,
                                    onWipe = { showWipeConfirm = true },
                                )
                            }
                        }
                    }

                    // Bottom bar (matching ClassicBottomBar inset rule)
                    Column(
                        Modifier.fillMaxWidth()
                            .background(Nf.Surface)
                            .clickable(remember { MutableInteractionSource() }, indication = null) {}
                            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
                    ) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Nf.Line.copy(alpha = 0.75f)))
                        Row(
                            Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            H365Tab.entries.forEach { t ->
                                val selected = t == tab
                                val tint by animateColorAsState(if (selected) H365Rose else Nf.TextMute, NfMotion.colorSpec(), label = "h-t")
                                val pillBg by animateColorAsState(
                                    if (selected) H365Rose.copy(alpha = 0.18f) else Color.Transparent,
                                    NfMotion.colorSpec(),
                                    label = "h-p",
                                )
                                Column(
                                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp))
                                        .clickable(remember { MutableInteractionSource() }, indication = null) { tab = t },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Box(
                                        Modifier.width(52.dp).height(30.dp).clip(CircleShape).background(pillBg),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(t.icon, t.label, tint = tint, modifier = Modifier.size(21.dp))
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(t.label, style = Type.Caption.copy(fontSize = 11.sp), color = if (selected) Nf.Text else Nf.TextMute, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showSignIn) {
            H365SignInSheet(vault = vault, onDismiss = { showSignIn = false })
        }
        if (showWipeConfirm) {
            NfDialog(
                title = "Скрыть и очистить H365?",
                message = "Выйдет из аккаунта H365, удалит историю, привязки озвучек, кэш и скроет режим из Настроек. Обычный Neifur 365 не пострадает.",
                confirmText = "Очистить и скрыть",
                destructive = true,
                onConfirm = {
                    showWipeConfirm = false
                    scope.launch {
                        vault.wipeAll()
                        onExit()
                    }
                },
                onDismiss = { showWipeConfirm = false },
            )
        }
    }
}

@Composable
private fun H365HomeTab(
    vault: H365Vault,
    account: AccountState,
    onSignIn: () -> Unit,
    onOpen: (Series) -> Unit,
    onOpenStub: (Long, AnimeStub) -> Unit,
) {
    val history by vault.history.collectAsStateWithLifecycle()
    val cont = remember(history) { history.distinctBy { it.animeId }.take(12) }
    var popular by remember { mutableStateOf<List<Series>>(emptyList()) }
    var fresh by remember { mutableStateOf<List<Series>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        runCatchingCancellable {
            val p = vault.api.catalog(sort = "score", limit = 18)
            val n = vault.api.catalog(sort = "new", limit = 18)
            p to n
        }.onSuccess { (p, n) ->
            popular = p
            fresh = n
        }.onFailure {
            error = it.userMessage()
        }
        loading = false
    }

    val padH = rememberScreenLayout().horizontalPadding
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (account is AccountState.SignedOut) {
            item(key = "signin") {
                Row(
                    Modifier.padding(horizontal = padH, vertical = 6.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.horizontalGradient(listOf(H365Rose.copy(alpha = 0.14f), Nf.Surface)))
                        .border(1.dp, H365Rose.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                        .pressable(0.98f, onClick = onSignIn)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(H365Rose.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Lock, null, tint = H365Rose, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Войти в Hentai 365", style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text)
                        Text("Для просмотра видео и ваших списков", style = Type.Caption, color = Nf.TextDim)
                    }
                }
            }
        }

        if (cont.isNotEmpty()) {
            item(key = "cont") {
                Text("Продолжить просмотр", style = Type.Section, color = Nf.Text, modifier = Modifier.padding(start = padH, end = padH, top = 16.dp, bottom = 10.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(cont, key = { it.animeId }) { entry ->
                        val id = entry.animeId.toLongOrNull() ?: return@items
                        Column(
                            Modifier.width(126.dp).pressable {
                                onOpenStub(id, AnimeStub(entry.animeId, entry.title, entry.poster))
                            },
                        ) {
                            Box(Modifier.fillMaxWidth().aspectRatio(0.7f).clip(PosterShape)) {
                                H365PosterImage(entry.poster, Modifier.fillMaxSize())
                                Text(
                                    entry.episodeLabel ?: "Серия ${entry.episode}",
                                    style = Type.Caption, color = Nf.Text,
                                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                                        .clip(RoundedCornerShape(8.dp)).background(Color(0xCC0A080C))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(entry.title, style = Type.Label, color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        if (loading && popular.isEmpty()) {
            item(key = "sk") {
                Box(Modifier.padding(padH).fillMaxWidth().height(180.dp).clip(RoundedCornerShape(18.dp)).shimmer())
            }
        } else if (error != null && popular.isEmpty()) {
            item(key = "err") {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.WifiOff, null, tint = Nf.TextMute, modifier = Modifier.size(34.dp))
                    Text(error.orEmpty(), style = Type.Body, color = Nf.TextDim, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Повторить", style = Type.Label, color = Nf.Ink,
                        modifier = Modifier.clip(CircleShape).background(H365Rose).pressable(0.95f) { reloadKey++ }
                            .padding(horizontal = 18.dp, vertical = 9.dp),
                    )
                }
            }
        } else {
            if (popular.isNotEmpty()) {
                item(key = "pop") {
                    Text("Высокий рейтинг", style = Type.Section, color = Nf.Text, modifier = Modifier.padding(start = padH, end = padH, top = 18.dp, bottom = 10.dp))
                    H365PosterRow(popular, padH, onOpen)
                }
            }
            if (fresh.isNotEmpty()) {
                item(key = "new") {
                    Text("Свежие релизы", style = Type.Section, color = Nf.Text, modifier = Modifier.padding(start = padH, end = padH, top = 22.dp, bottom = 10.dp))
                    H365PosterRow(fresh, padH, onOpen)
                }
            }
        }
    }
}

@Composable
private fun H365PosterRow(items: List<Series>, padH: androidx.compose.ui.unit.Dp, onOpen: (Series) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = padH), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(items, key = { it.id }) { s ->
            H365PosterCard(s, Modifier.width(128.dp)) { onOpen(s) }
        }
    }
}

@Composable
private fun H365PosterCard(s: Series, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.pressable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.7f).clip(PosterShape)) {
            H365PosterImage(s.posterUrl ?: s.posterUrlSmall, Modifier.fillMaxSize())
            s.score?.takeIf { it > 0.0 }?.let { sc ->
                Row(
                    Modifier.align(Alignment.TopEnd).padding(6.dp)
                        .clip(RoundedCornerShape(8.dp)).background(Color(0xCC0A080C))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Star, null, tint = Nf.Amber, modifier = Modifier.size(11.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(String.format(Locale.US, "%.1f", sc), style = Type.Caption, color = Nf.Text)
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(s.title, style = Type.Label, color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val meta = listOfNotNull(s.year.takeIf { it > 0 }?.toString(), kindLabel(s.type).takeIf { it.isNotBlank() }).joinToString(" · ")
        if (meta.isNotEmpty()) Text(meta, style = Type.Caption, color = Nf.TextMute, maxLines = 1)
    }
}

@Composable
private fun H365CatalogTab(vault: H365Vault, onOpen: (Series) -> Unit) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val layout = rememberScreenLayout()
    val padH = layout.horizontalPadding
    val recent by vault.recentSearches.collectAsStateWithLifecycle()

    var search by rememberSaveable { mutableStateOf("") }
    var genreId by rememberSaveable { mutableStateOf<Int?>(null) }
    var sort by rememberSaveable { mutableStateOf("score") }
    var items by remember { mutableStateOf<List<Series>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var end by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showGenres by remember { mutableStateOf(false) }
    val grid = rememberLazyGridState()

    fun load(reset: Boolean) {
        if (loading && !reset) return
        val offset = if (reset) 0 else items.size
        loading = true
        error = null
        scope.launch {
            runCatchingCancellable {
                vault.api.catalog(search = search.ifBlank { null }, genreId = genreId, sort = sort, offset = offset, limit = 24)
            }.onSuccess { page ->
                if (reset) {
                    items = page
                    end = page.size < 24
                } else {
                    val merged = (items + page).distinctBy { it.id }
                    end = page.size < 24 || merged.size == items.size
                    items = merged
                }
            }.onFailure { error = it.userMessage() }
            loading = false
        }
    }

    LaunchedEffect(search, genreId, sort) {
        delay(if (search.isBlank()) 0L else 350L)
        load(reset = true)
    }

    val nearEnd by remember(items.size) {
        derivedStateOf { items.isNotEmpty() && (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) >= items.size - 6 }
    }
    LaunchedEffect(nearEnd, end, loading) {
        if (nearEnd && !end && !loading) load(reset = false)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(horizontal = padH).fillMaxWidth().height(48.dp)
                .clip(CircleShape).background(Nf.Surface).border(1.dp, Nf.Line, CircleShape)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = Nf.TextMute, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (search.isEmpty()) Text("Поиск по каталогу H365", style = Type.Body, color = Nf.TextMute, maxLines = 1)
                BasicTextField(
                    value = search,
                    onValueChange = { search = it },
                    singleLine = true,
                    textStyle = Type.Body.copy(color = Nf.Text),
                    cursorBrush = SolidColor(H365Rose),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (search.isNotBlank()) scope.launch { vault.prefs.addRecentSearch(search) }
                        focus.clearFocus()
                    }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (search.isNotEmpty()) {
                Icon(
                    Icons.Rounded.Close, "Очистить", tint = Nf.TextDim,
                    modifier = Modifier.size(28.dp).clip(CircleShape).pressable(0.88f) { search = "" }.padding(4.dp),
                )
            }
        }

        if (search.isEmpty() && recent.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = padH, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                recent.forEach { term ->
                    Row(
                        Modifier.clip(CircleShape).background(Nf.SurfaceHi).border(1.dp, Nf.Line, CircleShape)
                            .pressable(0.95f) { search = term }.padding(start = 11.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(term, style = Type.Caption, color = Nf.TextDim)
                        Icon(
                            Icons.Rounded.Close, "Удалить", tint = Nf.TextMute,
                            modifier = Modifier.size(18.dp).clip(CircleShape)
                                .pressable(0.85f) { scope.launch { vault.prefs.removeRecentSearch(term) } }.padding(2.dp),
                        )
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = padH, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            H365Chip("По рейтингу", sort == "score") { sort = "score" }
            H365Chip("Новые", sort == "new") { sort = "new" }
            val genreName = genreId?.let { id -> H365Genres.firstOrNull { it.first == id }?.second } ?: "Жанр"
            H365Chip(genreName, genreId != null) { showGenres = true }
            if (genreId != null) {
                H365Chip("Сбросить", false) { genreId = null }
            }
        }

        if (items.isEmpty() && loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = H365Rose)
            }
        } else if (items.isEmpty() && error != null) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(error.orEmpty(), style = Type.Body, color = Nf.TextDim, textAlign = TextAlign.Center)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(layout.posterColumns),
                state = grid,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(start = padH, end = padH, top = 4.dp, bottom = 24.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(items, key = { it.id }) { s ->
                    H365PosterCard(s, Modifier.fillMaxWidth()) { onOpen(s) }
                }
                if (loading) item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = H365Rose)
                    }
                }
            }
        }
    }

    if (showGenres) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        NfBottomSheet(onDismissRequest = { showGenres = false }, sheetState = sheetState) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Text("Жанры Hentai 365", style = Type.Display, color = Nf.Text)
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    H365Chip("Все жанры", genreId == null) { genreId = null; showGenres = false }
                    H365Genres.forEach { (id, name) ->
                        H365Chip(name, genreId == id) { genreId = id; showGenres = false }
                    }
                }
            }
        }
    }
}

@Composable
private fun H365ReleasesTab(vault: H365Vault, onOpen: (Series) -> Unit) {
    val padH = rememberScreenLayout().horizontalPadding
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var items by remember { mutableStateOf<List<Translation>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(filter, reload) {
        loading = true
        error = null
        runCatchingCancellable { vault.api.recentTranslations(type = filter, limit = 40) }
            .onSuccess { items = it }
            .onFailure { error = it.userMessage() }
        loading = false
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = padH, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            H365Chip("Все", filter == null) { filter = null }
            H365Chip("Озвучка", filter == "voiceRu") { filter = "voiceRu" }
            H365Chip("Субтитры", filter == "subRu") { filter = "subRu" }
            H365Chip("RAW", filter == "raw") { filter = "raw" }
        }
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = H365Rose) }
            error != null -> Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(error.orEmpty(), style = Type.Body, color = Nf.TextDim, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                H365Chip("Повторить", true) { reload++ }
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(horizontal = padH, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(items, key = { it.id }) { tr ->
                    val s = tr.series ?: return@items
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nf.Surface)
                            .border(1.dp, Nf.Line.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                            .pressable(0.98f) { onOpen(s) }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        H365PosterImage(s.posterUrl ?: s.posterUrlSmall, Modifier.width(52.dp).aspectRatio(0.7f).clip(RoundedCornerShape(10.dp)))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, style = Type.Title.copy(fontSize = 14.5.sp), color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val epLabel = tr.episode?.label ?: "Новая серия"
                            Text("$epLabel · ${tr.author}", style = Type.Caption, color = Nf.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                            Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(tr.kind.short, style = Type.Caption.copy(fontSize = 10.5.sp), color = H365Rose,
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(H365Rose.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 2.dp))
                                if (tr.isUncensored) {
                                    Text("Без цензуры", style = Type.Caption.copy(fontSize = 10.5.sp), color = Nf.Ink,
                                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Nf.Mint).padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun H365ListsTab(
    vault: H365Vault,
    account: AccountState,
    onSignIn: () -> Unit,
    onOpen: (Long, AnimeStub) -> Unit,
    onWipe: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val padH = rememberScreenLayout().horizontalPadding
    val lists by vault.lists.collectAsStateWithLifecycle()
    val flagSecure by vault.flagSecure.collectAsStateWithLifecycle()
    val blur by vault.blurPosters.collectAsStateWithLifecycle()
    val autoLock by vault.autoLockOnBackground.collectAsStateWithLifecycle()
    val quickEntry by vault.quickEntry.collectAsStateWithLifecycle()
    var status by rememberSaveable { mutableStateOf(ListStatus.Watching) }

    val filtered = remember(lists, status) {
        lists.values.filter { it.status == status }.sortedByDescending { it.updatedAt.orEmpty() }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = padH, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "acc") {
            when (account) {
                is AccountState.SignedIn -> Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nf.Surface)
                        .border(1.dp, Nf.Line, RoundedCornerShape(20.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(account.profile.name, style = Type.Title, color = Nf.Text, maxLines = 1)
                        Text("Hentai 365 · ID ${account.profile.id}", style = Type.Caption, color = Nf.TextMute)
                    }
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(Nf.Ink).pressable(0.88f) { vault.logout() },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.AutoMirrored.Rounded.Logout, "Выйти", tint = Nf.TextDim, modifier = Modifier.size(18.dp)) }
                }
                else -> Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(H365Rose.copy(alpha = 0.14f))
                        .border(1.dp, H365Rose.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                        .pressable(0.98f, onClick = onSignIn).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Rounded.Lock, null, tint = H365Rose, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Войти в Hentai 365", style = Type.Label, color = Nf.Text)
                }
            }
        }

        if (account is AccountState.SignedIn) {
            item(key = "tabs") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ListOrder.forEach { st ->
                        val cnt = lists.values.count { it.status == st }
                        H365Chip("${st.title} · $cnt", status == st) { status = st }
                    }
                }
            }
            if (filtered.isEmpty()) {
                item(key = "empty") {
                    Text("В этом списке пока пусто", style = Type.Body, color = Nf.TextMute, modifier = Modifier.padding(vertical = 20.dp))
                }
            } else {
                items(filtered, key = { it.seriesId }) { entry ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nf.Surface)
                            .border(1.dp, Nf.Line.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                            .pressable(0.98f) {
                                onOpen(entry.seriesId, AnimeStub(entry.seriesId.toString(), entry.title, normalizeH365PosterUrl(entry.posterUrl)))
                            }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        H365PosterImage(entry.posterUrl, Modifier.width(46.dp).aspectRatio(0.7f).clip(RoundedCornerShape(9.dp)))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(entry.title.ifBlank { "ID ${entry.seriesId}" }, style = Type.Title.copy(fontSize = 14.5.sp), color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val prog = entry.total?.let { "${entry.watched} из $it" } ?: "${entry.watched} сер."
                            val sc = entry.score?.let { " · ★ $it" }.orEmpty()
                            Text(prog + sc, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
        }

        item(key = "privacy") {
            Spacer(Modifier.height(6.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nf.Surface)
                    .border(1.dp, Nf.Line, RoundedCornerShape(20.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shield, null, tint = H365Rose, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Приватность H365", style = Type.Title, color = Nf.Text)
                }
                H365SwitchRow("Защита от скриншотов (FLAG_SECURE)", flagSecure) { scope.launch { vault.prefs.setFlagSecure(it) } }
                H365SwitchRow("Размывать обложки", blur) { scope.launch { vault.prefs.setBlurPosters(it) } }
                H365SwitchRow("Выходить при сворачивании", autoLock) { scope.launch { vault.prefs.setAutoLockOnBackground(it) } }
                H365SwitchRow("Быстрый вход (удержание «Настройки»)", quickEntry) { scope.launch { vault.prefs.setQuickEntry(it) } }
                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp))
                        .background(Nf.Red.copy(alpha = 0.14f)).border(1.dp, Nf.Red.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .pressable(0.97f, onClick = onWipe),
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
}

@Composable
private fun H365SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = Type.Body.copy(fontSize = 13.5.sp), color = Nf.TextDim, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Nf.Ink, checkedTrackColor = H365Rose),
        )
    }
}

@Composable
private fun H365Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) H365Rose.copy(alpha = 0.2f) else Nf.Surface, NfMotion.colorSpec(), label = "hc")
    val br by animateColorAsState(if (selected) H365Rose.copy(alpha = 0.55f) else Nf.Line, NfMotion.colorSpec(), label = "hcb")
    Text(
        label,
        style = Type.Label,
        color = if (selected) Nf.Text else Nf.TextDim,
        maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(bg).border(1.dp, br, CircleShape)
            .pressable(0.94f, onClick = onClick).padding(horizontal = 13.dp, vertical = 7.dp),
    )
}

@Composable
private fun H365DetailScreen(
    seriesId: Long,
    stub: AnimeStub,
    vault: H365Vault,
    onSignIn: () -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val account by vault.account.collectAsStateWithLifecycle()
    val lists by vault.lists.collectAsStateWithLifecycle()
    val history by vault.history.collectAsStateWithLifecycle()
    val picks by vault.picks.collectAsStateWithLifecycle()

    var series by remember { mutableStateOf<Series?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var chosenPick by remember(seriesId) { mutableStateOf(picks[seriesId.toString()]) }
    var trList by remember { mutableStateOf<List<Translation>>(emptyList()) }
    var showStatusSheet by remember { mutableStateOf(false) }

    val entry: ListEntry? = lists[seriesId]

    LaunchedEffect(seriesId) {
        loading = true
        error = null
        runCatchingCancellable { vault.api.series(seriesId) }
            .onSuccess { s ->
                series = s
                val firstEp = s.episodes.orEmpty().firstOrNull()
                if (firstEp != null) {
                    runCatchingCancellable { vault.api.episode(firstEp.id).translations.orEmpty().filter { it.shown } }
                        .onSuccess { trList = it }
                }
            }
            .onFailure { error = it.userMessage() }
        loading = false
    }

    val eps = remember(series) { series?.episodes.orEmpty().filter { it.isActive == 1 } }
    val pickName = remember(chosenPick, trList) { trList.firstOrNull { it.pickKey == chosenPick }?.author }

    fun playEpisode(epIndex: Int) {
        if (account !is AccountState.SignedIn) {
            onSignIn()
            return
        }
        val s = series ?: return
        vault.launchingPlayer = true
        ctx.container.session = ctx.container.playbackPrivate(
            anime = s.h365Stub(),
            episodes = eps,
            index = epIndex,
            pick = chosenPick,
            pickName = pickName,
        )
        ctx.startActivity(Intent(ctx, PlayerActivity::class.java))
    }

    Column(Modifier.fillMaxSize().background(Nf.Ink).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Nf.Surface).pressable(0.9f, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", tint = Nf.Text) }
            Spacer(Modifier.width(10.dp))
            Text(series?.title ?: stub.title, style = Type.Title, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(key = "head") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    H365PosterImage(series?.posterUrl ?: stub.poster, Modifier.width(114.dp).aspectRatio(0.7f).clip(PosterShape))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(series?.title ?: stub.title, style = Type.Display.copy(fontSize = 18.sp), color = Nf.Text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        val meta = listOfNotNull(
                            (series?.year ?: stub.year)?.takeIf { it > 0 }?.toString(),
                            kindLabel(series?.type ?: stub.kind).takeIf { it.isNotBlank() },
                            (series?.score ?: stub.score)?.takeIf { it > 0.0 }?.let { "★ ${String.format(Locale.US, "%.1f", it)}" },
                        ).joinToString(" · ")
                        if (meta.isNotEmpty()) Text(meta, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 6.dp))
                        val genres = series?.genres.orEmpty().map { it.title }.filter { it.isNotBlank() }.take(4)
                        if (genres.isNotEmpty()) {
                            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                genres.forEach { g ->
                                    Text(g, style = Type.Caption.copy(fontSize = 10.5.sp), color = Nf.TextDim,
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Nf.SurfaceHi).padding(horizontal = 7.dp, vertical = 3.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (eps.isNotEmpty()) {
                item(key = "actions") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp))
                                .background(H365Rose).pressable(0.97f) { playEpisode(0) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Nf.Ink, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Смотреть", style = Type.Title.copy(fontSize = 15.sp), color = Nf.Ink)
                        }
                        val st = entry?.status
                        val stColor = if (st != null) statusColor(st) else Nf.TextDim
                        Box(
                            Modifier.height(48.dp).clip(RoundedCornerShape(16.dp))
                                .background(if (st != null) stColor.copy(alpha = 0.16f) else Nf.Surface)
                                .border(1.dp, if (st != null) stColor.copy(alpha = 0.45f) else Nf.Line, RoundedCornerShape(16.dp))
                                .pressable(0.95f) {
                                    if (account !is AccountState.SignedIn) onSignIn() else showStatusSheet = true
                                }.padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(st?.title ?: "В список", style = Type.Label, color = if (st != null) stColor else Nf.Text)
                        }
                    }
                }
            }

            val desc = cleanH365Description(series?.description)
            if (desc.isNotBlank()) {
                item(key = "desc") {
                    Text(desc, style = Type.Body, color = Nf.TextDim)
                }
            }

            if (trList.isNotEmpty()) {
                item(key = "tr") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Озвучка и субтитры", style = Type.Section, color = Nf.Text)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(trList.distinctBy { it.pickKey }, key = { it.pickKey }) { tr ->
                                val on = chosenPick == tr.pickKey
                                Row(
                                    Modifier.clip(RoundedCornerShape(14.dp))
                                        .background(if (on) H365Rose.copy(alpha = 0.2f) else Nf.Surface)
                                        .border(1.dp, if (on) H365Rose.copy(alpha = 0.55f) else Nf.Line, RoundedCornerShape(14.dp))
                                        .pressable(0.95f) {
                                            chosenPick = tr.pickKey
                                            scope.launch { vault.prefs.setPick(seriesId.toString(), tr.pickKey) }
                                        }.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(tr.author, style = Type.Label, color = if (on) Nf.Text else Nf.TextDim, maxLines = 1)
                                    if (tr.isUncensored) {
                                        Text("UNC", style = Type.Caption.copy(fontSize = 9.5.sp), color = Nf.Ink,
                                            modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Nf.Mint).padding(horizontal = 5.dp, vertical = 1.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (loading && series == null) {
                item(key = "ld") { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = H365Rose) } }
            } else if (error != null && series == null) {
                item(key = "err") { Text(error.orEmpty(), style = Type.Body, color = Nf.TextDim) }
            } else if (eps.isNotEmpty()) {
                item(key = "ep-h") { Text("Серии (${eps.size})", style = Type.Section, color = Nf.Text) }
                val numberCounts = eps.groupingBy { it.number }.eachCount()
                items(eps.size, key = { eps[it].id }) { i ->
                    val ep = eps[i]
                    val local = history.findForEpisode(seriesId.toString(), ep.id, ep.number, (numberCounts[ep.number] ?: 0) > 1)
                    val done = local?.finished == true || (entry != null && ep.number in 1..entry.watched)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nf.Surface)
                            .border(1.dp, Nf.Line.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                            .pressable(0.98f) { playEpisode(i) }.padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (done) Nf.Mint.copy(alpha = 0.16f) else H365Rose.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (done) Icon(Icons.Rounded.Check, null, tint = Nf.Mint, modifier = Modifier.size(18.dp))
                            else Text(if (ep.number > 0) ep.number.toString() else "▶", style = Type.Label, color = H365Rose)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(ep.label, style = Type.Title.copy(fontSize = 14.5.sp), color = Nf.Text, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.PlayArrow, null, tint = H365Rose, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }

    if (showStatusSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        NfBottomSheet(onDismissRequest = { showStatusSheet = false }, sheetState = sheetState) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Статус в H365", style = Type.Display, color = Nf.Text)
                ListOrder.forEach { st ->
                    val on = entry?.status == st
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(if (on) statusColor(st).copy(alpha = 0.18f) else Nf.SurfaceHi)
                            .pressable(0.97f) {
                                showStatusSheet = false
                                scope.launch {
                                    runCatchingCancellable { vault.updateList(seriesId, st, entry?.watched ?: 0, entry?.score) }
                                }
                            }.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(st.title, style = Type.Title.copy(fontSize = 15.sp), color = if (on) statusColor(st) else Nf.Text, modifier = Modifier.weight(1f))
                        if (on) Icon(Icons.Rounded.Check, null, tint = statusColor(st))
                    }
                }
                if (entry != null) {
                    Text(
                        "Убрать из списка", style = Type.Label, color = Nf.Red,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nf.Red.copy(alpha = 0.12f))
                            .pressable(0.97f) {
                                showStatusSheet = false
                                scope.launch { runCatchingCancellable { vault.updateList(seriesId, null, 0, null) } }
                            }.padding(vertical = 12.dp),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun H365SignInSheet(vault: H365Vault, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showWeb by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun doLogin() {
        if (busy || email.isBlank() || password.isBlank()) return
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
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Вход в Hentai 365", style = Type.Display, color = Nf.Text)
            Text("Сессия хранится отдельно от основного Anime 365.", style = Type.Caption, color = Nf.TextMute)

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
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(H365Rose)
                    .pressable(0.97f, enabled = !busy) { doLogin() },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Nf.Ink)
                else Text("Войти", style = Type.Title.copy(fontSize = 15.sp), color = Nf.Ink)
            }
            Row(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).background(Nf.SurfaceHi)
                    .border(1.dp, Nf.Line, RoundedCornerShape(14.dp)).pressable(0.97f) { showWeb = true },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.Language, null, tint = Nf.TextDim, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text("Войти через сайт", style = Type.Label, color = Nf.TextDim)
            }
        }
    }

    if (showWeb) {
        var progress by remember { mutableStateOf(0) }
        var importing by remember { mutableStateOf(false) }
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
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.userAgentString = vault.api.userAgent
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    progress = 100
                                    if (url == null || importing) return
                                    val host = android.net.Uri.parse(url).host
                                    if (vault.api.isSiteHost(host) && !url.contains("/users/login")) {
                                        val cookie = cm.getCookie(url).orEmpty()
                                        if (cookie.isNotBlank()) {
                                            importing = true
                                            scope.launch {
                                                val p = runCatchingCancellable { vault.adoptWebCookies(cookie) }.getOrNull()
                                                cm.removeAllCookies(null)
                                                cm.flush()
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
                            scope.launch {
                                val base = runCatching { vault.api.baseUrl() }.getOrDefault("https://hentai365.org")
                                loadUrl("$base/users/login")
                            }
                        }
                    },
                )
            }
        }
    }
}
